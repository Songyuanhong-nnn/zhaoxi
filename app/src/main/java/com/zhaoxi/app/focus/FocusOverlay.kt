package com.zhaoxi.app.focus

import android.annotation.SuppressLint
import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.graphics.Color as AColor
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.zhaoxi.app.MainActivity
import com.zhaoxi.app.data.Workshop

/**
 * 强制模式全屏拦截窗。
 *
 * - 离开朝夕进入其他 App（不在白名单内）时，铺满整屏遮住下方的应用，不允许继续操作：
 *   显示剩余时间 + 「回到朝夕」+「放弃本次（扣 X 工分）」；
 * - 白名单：白名单里的应用在前台时不拦截（需要「使用情况访问」权限才能判断前台是谁；
 *   未授权时保守起见一律拦截）；
 * - 回到底层 App 或专注结束 / 被放弃时立即隐藏；
 * - 无前台服务：在应用仍前台时把全屏视图预挂进 WindowManager，离屏时只切可见性 + updateViewLayout。
 */
object FocusOverlay {

    private var root: FrameLayout? = null
    private var remainView: TextView? = null
    private var subView: TextView? = null
    private var noteInput: EditText? = null
    private var giveUpBtn: TextView? = null
    @Volatile private var giveUpConfirmPending: Boolean = false
    private val giveUpConfirmReset = Runnable {
        giveUpConfirmPending = false
        giveUpBtn?.text = "放弃本次（扣 ${Workshop.abandonPenalty(FocusEngine.enforced)} 工分）"
    }
    private var wm: WindowManager? = null
    private var appCtx: Context? = null
    private var monitored: Set<String> = emptySet()
    private var monitorRunning = false
    private var tickRunning = false
    private val handler = Handler(Looper.getMainLooper())
    var lastError: String? = null
        private set

    fun canDraw(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(context)

    /** 是否有「使用情况访问」权限：只有拿到它，白名单判断才成立。 */
    fun hasUsageAccess(context: Context): Boolean = runCatching {
        val ops = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
            ops.unsafeCheckOpNoThrow("android:get_usage_stats", android.os.Process.myUid(), context.packageName)
        else @Suppress("DEPRECATION")
            ops.checkOpNoThrow("android:get_usage_stats", android.os.Process.myUid(), context.packageName)
        mode == AppOpsManager.MODE_ALLOWED
    }.getOrDefault(false)

    /** 当前前台应用的包名；无使用情况访问权限时通常返回 null。 */
    fun foregroundPackage(context: Context): String? = runCatching {
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val end = System.currentTimeMillis()
        val stats = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, end - 15_000, end)
        stats?.filter { it.lastTimeUsed > 0 }?.maxByOrNull { it.lastTimeUsed }?.packageName
            ?.takeIf { it.isNotBlank() && it != "android" && it != "com.android.systemui" }
    }.getOrNull()

    private fun dp(ctx: Context, v: Int): Int = (v * ctx.resources.displayMetrics.density).toInt()

    /** 预挂全屏遮罩（不可见）。成功返回 true。 */
    fun attach(context: Context): Boolean {
        if (root != null) return true
        if (!canDraw(context)) {
            lastError = "未授予「显示在其他应用上层」权限"
            return false
        }
        val app = context.applicationContext
        val manager = app.getSystemService(Context.WINDOW_SERVICE) as WindowManager

        val layer = FrameLayout(app).apply {
            setBackgroundColor(AColor.parseColor("#F2121F1D"))
            isClickable = true
            isFocusable = true
            // 吃掉所有触摸，避免穿透到底下的应用
            setOnClickListener { }
        }
        val col = LinearLayout(app).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(app, 28), dp(app, 24), dp(app, 28), dp(app, 24))
        }
        val badge = TextView(app).apply {
            text = "◉  ZHAOXI · FOCUS LOCK"
            setTextColor(AColor.parseColor("#DDF26B"))
            textSize = 12f
            letterSpacing = 0.12f
            gravity = Gravity.CENTER
        }
        remainView = TextView(app).apply {
            setTextColor(AColor.WHITE)
            textSize = 64f
            paint.isFakeBoldText = true
            gravity = Gravity.CENTER
            text = "25:00"
        }
        subView = TextView(app).apply {
            setTextColor(AColor.parseColor("#C7D6D0"))
            textSize = 13.5f
            gravity = Gravity.CENTER
            setLineSpacing(dp(app, 3).toFloat(), 1f)
            text = "脑中冒出的事可以先写在下面再回去\n主动拉回算「自察回神」；放弃会扣工分"
        }
        val btnBack = TextView(app).apply {
            text = "回到朝夕"
            setTextColor(AColor.parseColor("#14231D"))
            textSize = 16f
            paint.isFakeBoldText = true
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(app, 26).toFloat()
                setColor(AColor.parseColor("#DDF26B"))
            }
            isClickable = true
            setPadding(dp(app, 12), dp(app, 14), dp(app, 12), dp(app, 14))
            setOnClickListener {
                FocusEngine.markSelfReturn()
                hide()
                bringBack(app)
            }
        }
        giveUpBtn = TextView(app).apply {
            text = "放弃本次（扣 15 工分）"
            setTextColor(AColor.parseColor("#FF8A70"))
            textSize = 13.5f
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(app, 24).toFloat()
                setColor(AColor.TRANSPARENT)
                setStroke(dp(app, 1), AColor.parseColor("#8CFF6B4A"))
            }
            isClickable = true
            setPadding(dp(app, 10), dp(app, 12), dp(app, 10), dp(app, 12))
            giveUpConfirmPending = false
            setOnClickListener {
                if (!giveUpConfirmPending) {
                    giveUpConfirmPending = true
                    text = "再次点击确认放弃（扣工分）"
                    this@FocusOverlay.handler.postDelayed(giveUpConfirmReset, 3500L)
                } else {
                    this@FocusOverlay.handler.removeCallbacks(giveUpConfirmReset)
                    giveUpConfirmPending = false
                    FocusEngine.abandon()
                    hide()
                    bringBack(app)
                }
            }
        }
        val lpBack = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(app, 26) }
        noteInput = EditText(app).apply {
            hint = "脑子里冒出的念头（写一句即可，可留空）…"
            setTextColor(AColor.WHITE)
            setHintTextColor(AColor.parseColor("#8FB3A8"))
            textSize = 13f
            isSingleLine = true
            setPadding(dp(app, 14), dp(app, 10), dp(app, 14), dp(app, 10))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(app, 14).toFloat()
                setColor(AColor.parseColor("#17362F"))
                setStroke(dp(app, 1), AColor.parseColor("#3B665B"))
            }
        }
        val btnNote = TextView(app).apply {
            text = "存下杂念并回朝夕（记一次回神）"
            setTextColor(AColor.parseColor("#DDF26B"))
            textSize = 14f
            paint.isFakeBoldText = true
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(app, 24).toFloat()
                setColor(AColor.parseColor("#1E4F43"))
                setStroke(dp(app, 1), AColor.parseColor("#5CE0B8"))
            }
            isClickable = true
            setPadding(dp(app, 10), dp(app, 12), dp(app, 10), dp(app, 12))
            setOnClickListener {
                val t = noteInput?.text?.toString()?.trim().orEmpty()
                if (t.isNotEmpty()) FocusEngine.recordDistraction(t) else FocusEngine.markSelfReturn()
                noteInput?.setText("")
                hide()
                bringBack(app)
            }
        }
        val lpNote = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(app, 14) }
        val lpNoteBtn = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(app, 10) }
        val lpGive = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(app, 12); gravity = Gravity.CENTER_HORIZONTAL }

        col.addView(badge)
        col.addView(remainView, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(app, 10) })
        col.addView(subView, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(app, 8); bottomMargin = dp(app, 4) })
        col.addView(btnBack, lpBack)
        col.addView(noteInput, lpNote)
        col.addView(btnNote, lpNoteBtn)
        col.addView(giveUpBtn, lpGive)
        layer.addView(col, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER
        ))

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_FULLSCREEN,
            PixelFormat.OPAQUE
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 0; y = 0
        }
        return runCatching {
            layer.visibility = View.GONE
            manager.addView(layer, lp)
            root = layer
            wm = manager
            appCtx = app
            lastError = null
            true
        }.getOrElse { e ->
            lastError = e.javaClass.simpleName + "：" + (e.message ?: "addView 失败")
            root = null
            wm = null
            false
        }
    }

    private val ticker = object : Runnable {
        override fun run() {
            if (!tickRunning) return
            val box = remainView ?: return
            box.text = FocusEngine.clock()
            if (!giveUpConfirmPending) giveUpBtn?.text = "放弃本次（扣 ${Workshop.abandonPenalty(FocusEngine.enforced)} 工分）"
            handler.postDelayed(this, 500)
        }
    }

    private fun startTicker() {
        if (tickRunning) return
        tickRunning = true
        handler.post(ticker)
    }

    private fun stopTicker() {
        tickRunning = false
        handler.removeCallbacks(ticker)
    }

    /** 显示全屏拦截。 */
    fun showBlock(context: Context): Boolean {
        if (!attach(context)) return false
        val box = root ?: return false
        box.visibility = View.VISIBLE
        runCatching { wm?.updateViewLayout(box, box.layoutParams) }
        startTicker()
        return true
    }

    /** 仅更新文案 / 保持显示（兼容旧调用）。 */
    fun show(context: Context, title: String, subtitle: String): Boolean = showBlock(context)

    fun hide() {
        val box = root ?: return
        if (box.visibility == View.GONE) return
        box.visibility = View.GONE
        runCatching { wm?.updateViewLayout(box, box.layoutParams) }
        stopTicker()
    }

    fun detach() {
        stopMonitor()
        runCatching { wm?.removeView(root) }
        root = null; wm = null
    }

    // ------------------------------------------------------------ 离屏轮询（白名单判断）

    private val monitor = object : Runnable {
        override fun run() {
            if (!monitorRunning) return
            val ctx = appCtx
            if (ctx == null || !FocusEngine.running || !FocusEngine.enforced) {
                hide(); monitorRunning = false; return
            }
            val pkg = foregroundPackage(ctx)
            val allowed = pkg == ctx.packageName ||
                (pkg != null && pkg in monitored && hasUsageAccess(ctx))
            if (allowed) hide() else showBlock(ctx)
            handler.postDelayed(this, 650)
        }
    }

    /** App 退到后台时开始监控：前台应用不在白名单里就铺全屏拦截。 */
    fun startMonitor(context: Context, whitelist: Set<String>) {
        appCtx = context.applicationContext
        monitored = whitelist
        if (monitorRunning) return
        monitorRunning = true
        handler.post(monitor)
    }

    fun stopMonitor() {
        monitorRunning = false
        handler.removeCallbacks(monitor)
        hide()
    }

    private fun bringBack(app: Context) {
        runCatching {
            val intent = Intent(app, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra("open", "rhythm")
            }
            app.startActivity(intent)
        }
    }
}
