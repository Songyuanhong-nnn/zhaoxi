package com.zhaoxi.app.guide

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.zhaoxi.app.MainActivity
import com.zhaoxi.app.R
import com.zhaoxi.app.remote.RemoteAccessibilityService
import com.zhaoxi.app.ui.AppLang

/**
 * 配置向导 · 屏幕上的悬浮引导卡（跨 App 浮在系统设置 / 本 App 页面之上）。
 *
 * - 打开后先识别机型 / 系统（[GuideChecks.deviceRom]），卡片标题写明「第几步 / 已识别某某系统」，
 *   正文是该系统对应的具体点法（来自 [RomGuide.tip]）；
 * - 卡片可按住拖动（默认在状态栏下方，避开要点的开关）；
 * - 每 550ms 自动检测这一步是否已就绪（权限已授权 / 无障碍已开 / AI 已配好 / MCP 已同步）：
 *   就绪后卡片变「✓ 已开启，正在返回朝夕…」、振动一下、0.9s 后自动收起并把朝夕带回前台；
 * - 自启动无法自动检测：卡片上给「我已开启」按钮手动确认；
 * - 另给「回到朝夕」「结束引导」；5 分钟无操作自动收起。
 *
 * 以 foreground service（specialUse）运行，避免切去系统设置后被系统清理。
 */
class GuideOverlayService : Service() {

    companion object {
        const val EXTRA_STEP = "step"
        const val ACTION_STOP = "com.zhaoxi.app.guide.STOP"
        private const val ACTION_START = "com.zhaoxi.app.guide.START"
        private const val CHANNEL_ID = "zhaoxi_guide"
        private const val NOTIF_ID = 4790
        private const val TIMEOUT_MS = 5 * 60_000L

        fun start(ctx: Context, id: GuideStepId) {
            val i = Intent(ctx, GuideOverlayService::class.java).setAction(ACTION_START).putExtra(EXTRA_STEP, id.name)
            ContextCompat.startForegroundService(ctx, i)
        }

        /** 收起悬浮卡（不依赖 Activity 存活）。 */
        fun stop(ctx: Context) {
            runCatching { ctx.startService(Intent(ctx, GuideOverlayService::class.java).setAction(ACTION_STOP)) }
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private var wm: WindowManager? = null
    private var card: View? = null
    private var lp: WindowManager.LayoutParams? = null
    private var step: GuideStepId? = null
    private var finished = false
    private var statusView: TextView? = null
    private var actionRow: View? = null
    /** 是否借无障碍服务的浮层（TYPE_ACCESSIBILITY_OVERLAY，系统设置页上也显示）。 */
    private var hostedByAccessibility = false

    private fun accOrNull(): RemoteAccessibilityService? =
        if (RemoteAccessibilityService.connected()) RemoteAccessibilityService.instance else null

    private fun addOverlayView(v: View, p: WindowManager.LayoutParams): Boolean {
        val a = accOrNull()
        if (a != null) {
            hostedByAccessibility = true
            return a.addGuideWindow(v, p)
        }
        hostedByAccessibility = false
        p.type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        return runCatching { wm?.addView(v, p); true }.getOrDefault(false)
    }

    private fun updateOverlayView(v: View, p: WindowManager.LayoutParams) {
        if (hostedByAccessibility) accOrNull()?.updateGuideWindow(v, p)
        else runCatching { wm?.updateViewLayout(v, p) }
    }

    private fun removeOverlayView(v: View) {
        if (hostedByAccessibility) accOrNull()?.removeGuideWindow(v)
        else runCatching { wm?.removeView(v) }
    }

    private val poll = object : Runnable {
        override fun run() {
            if (finished || step == null) return
            if (!checkDone()) handler.postDelayed(this, 550L)
        }
    }

    private val timeout = Runnable {
        if (!finished) shutdown()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            shutdown()
            return START_NOT_STICKY
        }
        val id = intent?.getStringExtra(EXTRA_STEP)?.let { runCatching { GuideStepId.valueOf(it) }.getOrNull() }
        if (id == null) {
            shutdown()
            return START_NOT_STICKY
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !android.provider.Settings.canDrawOverlays(this) &&
            !RemoteAccessibilityService.connected()
        ) {
            // 既没有悬浮窗权限、无障碍服务也没连上：无法浮卡，直接收起（调用方会在应用内说明）
            shutdown()
            return START_NOT_STICKY
        }
        step = id
        finished = false
        ensureChannel()
        startForegroundCompat(buildNotification(id))
        runCatching { showCard(id) }.onFailure { android.util.Log.w("ZhaoxiGuide", "showCard failed", it) }
        handler.removeCallbacks(poll)
        handler.removeCallbacks(timeout)
        handler.postDelayed(poll, 550L)
        handler.postDelayed(timeout, TIMEOUT_MS)
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        removeCard()
        super.onDestroy()
    }

    // ------------------------------------------------------------------ 通知 / 前台

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, AppLang.t("配置引导", "Setup guide"), NotificationManager.IMPORTANCE_LOW).apply {
                description = AppLang.t("在系统设置上显示引导卡片，告诉你这一步点哪里", "Shows a guide card over Settings telling you where to tap")
                setShowBadge(false)
            }
        )
    }

    private fun buildNotification(id: GuideStepId): android.app.Notification {
        val open = PendingIntent.getActivity(
            this, 4790,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stop = PendingIntent.getService(
            this, 4791,
            Intent(this, GuideOverlayService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val zh = AppLang.code != "en"
        val text = GuideCatalog.title(id, zh) + " · " + AppLang.t("照屏幕上的引导卡操作", "follow the card on screen")
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(0xFF0E9B82.toInt())
            .setContentTitle(AppLang.t("朝夕配置引导", "Zhaoxi setup guide"))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(open)
            .addAction(0, AppLang.t("结束引导", "Stop guide"), stop)
            .build()
    }

    private fun startForegroundCompat(n: android.app.Notification) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(NOTIF_ID, n)
            }
        }
    }

    // ------------------------------------------------------------------ 悬浮卡

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun pill(text: String, bg: Int, fg: Int, onClick: () -> Unit): TextView =
        TextView(this).apply {
            this.text = text
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(fg)
            background = GradientDrawable().apply { cornerRadius = 50f * resources.displayMetrics.density; setColor(bg) }
            setPadding(dp(11), dp(6), dp(11), dp(6))
            isClickable = true
            setOnClickListener { onClick() }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = dp(6) }
        }

    private fun showCard(id: GuideStepId) {
        removeCard()
        val wms = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        wm = wms
        val zh = AppLang.code != "en"
        val rom = GuideChecks.deviceRom(this)
        val width = resources.displayMetrics.widthPixels - dp(24)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                cornerRadius = 20f * resources.displayMetrics.density
                setColor(0xFFFFFFFF.toInt())
                setStroke(dp(1.5f.toInt().coerceAtLeast(1)), 0xFFDDF26B.toInt())
            }
            setPadding(dp(14), dp(11), dp(12), dp(10))
            elevation = dp(10).toFloat()
            minimumWidth = width
        }

        // 顶行：说明（第几步 / 已识别机型）+ 收起按钮
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val caption = TextView(this).apply {
            text = GuideCatalog.cardCaption(rom, id, zh)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(0xFF0E9B82.toInt())
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        top.addView(caption)
        val close = pill(AppLang.t("收起", "Hide"), 0xFFEFEADC.toInt(), 0xFF4B5A55.toInt()) {
            bringAppFront()
            shutdown()
        }
        top.addView(close)
        root.addView(top)

        // 标题
        root.addView(TextView(this).apply {
            text = GuideCatalog.title(id, zh)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(0xFF14231D.toInt())
            setPadding(0, dp(4), 0, 0)
        })

        // 正文：这台机器该点哪里
        root.addView(TextView(this).apply {
            text = GuideCatalog.tip(id, rom.rom, zh)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setLineSpacing(dp(2).toFloat(), 1f)
            setTextColor(0xFF4B5A55.toInt())
            setPadding(0, dp(5), 0, dp(8))
        })

        // 底行：状态 + 操作
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val status = TextView(this).apply {
            text = if (GuideChecks.autoDetectable(id)) {
                AppLang.t("● 等待开启…", "● Waiting…")
            } else {
                AppLang.t("● 开启后点右边确认", "● Tap the button once enabled")
            }
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(0xFFE89A1C.toInt())
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        statusView = status
        row.addView(status)
        // 自启动无法自动检测：手动确认
        if (!GuideChecks.autoDetectable(id)) {
            row.addView(pill(AppLang.t("我已开启", "I've enabled it"), 0xFFDDF26B.toInt(), 0xFF14231D.toInt()) {
                GuideChecks.markAutostartDone(this@GuideOverlayService)
                finishAndReturn(zh)
            })
        }
        row.addView(pill(AppLang.t("回到朝夕", "Open Zhaoxi"), 0xFF14231D.toInt(), 0xFFDDF26B.toInt()) {
            bringAppFront()
            shutdown()
        })
        actionRow = row
        root.addView(row)

        val lp = WindowManager.LayoutParams(
            width,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (hostedByAccessibility) WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY else WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(12)
            y = dp(72)
        }
        this.lp = lp

        // 拖动：按住卡片空白处拖动（按钮点击不受影响）
        var downX = 0; var downY = 0; var startRawX = 0f; var startRawY = 0f; var dragging = false
        root.setOnTouchListener { _, ev ->
            val p = this.lp ?: return@setOnTouchListener false
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = p.x; downY = p.y; startRawX = ev.rawX; startRawY = ev.rawY; dragging = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (ev.rawX - startRawX).toInt()
                    val dy = (ev.rawY - startRawY).toInt()
                    if (!dragging && kotlin.math.abs(dx) + kotlin.math.abs(dy) > dp(6)) dragging = true
                    if (dragging) {
                        p.x = (downX + dx).coerceIn(0, (resources.displayMetrics.widthPixels - width).coerceAtLeast(0))
                        p.y = (downY + dy).coerceAtLeast(0)
                        updateOverlayView(root, p)
                    }
                    dragging
                }
                else -> dragging
            }
        }

        val added = runCatching { addOverlayView(root, lp) }.getOrElse {
            android.util.Log.w("ZhaoxiGuide", "addView failed", it)
            false
        }
        if (added) {
            card = root
        } else {
            android.util.Log.w("ZhaoxiGuide", "addView failed: host=${if (hostedByAccessibility) "accessibility" else "application"}")
        }
    }

    private fun removeCard() {
        val v = card
        if (v != null) removeOverlayView(v)
        card = null
        statusView = null
        actionRow = null
    }

    // ------------------------------------------------------------------ 自动检测 / 收尾

    /** 已就绪则切换成完成态、0.9s 后自动收起并回到朝夕。 */
    private fun checkDone(): Boolean {
        val id = step ?: return false
        if (finished) return true
        if (!GuideChecks.autoDetectable(id)) return false
        if (!GuideChecks.isSatisfied(this, id)) return false
        val zh = AppLang.code != "en"
        finished = true
        handler.removeCallbacks(poll)
        runCatching {
            val v = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            v?.vibrate(VibrationEffect.createOneShot(45L, VibrationEffect.DEFAULT_AMPLITUDE))
        }
        finishAndReturn(zh)
        return true
    }

    private fun finishAndReturn(zh: Boolean) {
        finished = true
        handler.removeCallbacks(poll)
        handler.removeCallbacks(timeout)
        statusView?.text = AppLang.t("✓ 已开启，正在返回朝夕…", "✓ Done — returning to Zhaoxi…")
        statusView?.setTextColor(0xFF0E9B82.toInt())
        actionRow?.visibility = View.GONE
        handler.postDelayed({
            bringAppFront()
            shutdown()
        }, 900L)
    }

    private fun bringAppFront() {
        runCatching {
            startActivity(
                Intent(this, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            )
        }
    }

    private fun shutdown() {
        finished = true
        handler.removeCallbacksAndMessages(null)
        removeCard()
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }
}
