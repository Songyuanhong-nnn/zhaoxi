package com.zhaoxi.app.remote

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * 远控 · 被控端执行器（无障碍服务）。
 *
 * 为什么用无障碍服务：普通应用不能往别的 App（WPS / 抖音 / 文档）里注入触摸，
 * 而无障碍服务的 `dispatchGesture` 可以在整个屏幕上做点击 / 滑动 / 长按 / 双指缩放，`performGlobalAction` 可以返回 / 回桌面。
 * 另外用 `TYPE_ACCESSIBILITY_OVERLAY` 画一个光标浮层：控制端拖动触控板 → 光标移动 → 点击时按光标坐标注入一次点按，
 * 等价于「先移动鼠标，再点击」。
 *
 * v2.7.7 修复真机「控制端操作了但被控端没反应」：
 * - 连接期间保持亮屏（浮层窗口 FLAG_KEEP_SCREEN_ON + 会话 WakeLock），避免被控端放着不动 30 秒自动息屏 / 锁屏；
 * - 每条手势指令都用 GestureResultCallback 等真实结果：OK / ERR CANCELLED（被用户手指打断或被系统取消）/ ERR TIMEOUT；
 * - 执行前检查屏幕与锁屏：息屏时主动唤醒；滑动锁（无密码）自动上滑解锁；密码锁屏返回 ERR LOCKED 让控制端提示。
 *
 * 线程注意：addView / updateViewLayout / removeView 都只能在主线程调用（指令来自 TCP 线程），统一 post 到主线程。
 */
class RemoteAccessibilityService : AccessibilityService() {

    companion object {
        private const val TAG = "ZhaoxiRemote"

        @Volatile
        var instance: RemoteAccessibilityService? = null
            private set

        fun connected(): Boolean = instance != null
    }

    private val wm: WindowManager by lazy { getSystemService(WINDOW_SERVICE) as WindowManager }
    private val main = Handler(Looper.getMainLooper())
    private var cursor: View? = null
    private var cursorAttached = false
    private var cursorFailed = false
    private var cursorSize = 0
    @Volatile private var cursorX = 0.5f
    @Volatile private var cursorY = 0.5f
    private var cursorPosX = Int.MIN_VALUE
    private var cursorPosY = Int.MIN_VALUE
    @Volatile private var keepScreenOn = false
    private var sessionLock: PowerManager.WakeLock? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}

    override fun onInterrupt() {}

    override fun onUnbind(intent: Intent?): Boolean {
        releaseSessionOnMain()
        instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        releaseSessionOnMain()
        instance = null
        super.onDestroy()
    }

    // ------------------------------------------------------------------ 屏幕尺寸 / 光标浮层（都在主线程）

    private fun screenSize(): Pair<Int, Int> {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val b = wm.currentWindowMetrics.bounds
                if (b.width() > 0 && b.height() > 0) return b.width() to b.height()
            } else {
                val dm = android.util.DisplayMetrics()
                @Suppress("DEPRECATION")
                wm.defaultDisplay.getRealMetrics(dm)
                if (dm.widthPixels > 0 && dm.heightPixels > 0) return dm.widthPixels to dm.heightPixels
            }
        } catch (t: Throwable) {
            Log.w(TAG, "screenSize via WindowManager failed", t)
        }
        val d = resources.displayMetrics
        return d.widthPixels to d.heightPixels
    }

    private fun overlayType(): Int = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
    } else {
        @Suppress("DEPRECATION")
        WindowManager.LayoutParams.TYPE_PHONE
    }

    private fun buildCursorView(): View? {
        if (cursorFailed) return null
        val density = resources.displayMetrics.density
        val size = (36 * density).toInt().coerceAtLeast(40)
        cursorSize = size
        return object : View(this) {
            private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#DDF26B"); style = Paint.Style.FILL }
            private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#14231D"); style = Paint.Style.STROKE; strokeWidth = size * 0.075f
            }
            private val core = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#14231D"); style = Paint.Style.FILL }

            override fun onDraw(canvas: Canvas) {
                val cx = width / 2f
                val cy = height / 2f
                val r = width * 0.36f
                canvas.drawCircle(cx, cy, r, fill)
                canvas.drawCircle(cx, cy, r, ring)
                canvas.drawCircle(cx, cy, width * 0.12f, core)
            }
        }
    }

    private fun baseFlags(): Int = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
        WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS

    private fun positionCursorOnMain() {
        val v = cursor ?: buildCursorView()?.also { cursor = it } ?: return
        val (sw, sh) = screenSize()
        val half = cursorSize / 2f
        val x = (cursorX * sw - half).toInt()
        val y = (cursorY * sh - half).toInt()
        val flags = baseFlags() or (if (keepScreenOn) WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON else 0)
        if (cursorAttached) {
            val lp = v.layoutParams as? WindowManager.LayoutParams ?: return
            if (x == cursorPosX && y == cursorPosY && lp.flags == flags) return
            lp.x = x
            lp.y = y
            lp.flags = flags
            val ok = runCatching { wm.updateViewLayout(v, lp) }.isSuccess
            if (ok) {
                cursorPosX = x
                cursorPosY = y
            }
            return
        }
        val lp = WindowManager.LayoutParams(
            cursorSize, cursorSize, overlayType(), flags, PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            this.x = x
            this.y = y
        }
        val res = runCatching { wm.addView(v, lp) }
        if (res.isSuccess) {
            cursorAttached = true
            cursorPosX = x
            cursorPosY = y
        } else {
            cursorFailed = true
            cursor = null
            Log.w(TAG, "cursor overlay addView failed", res.exceptionOrNull())
        }
    }

    /** 把光标移到归一化坐标 (x, y)（0..1，按整屏），首次调用会创建浮层。 */
    fun cursorMove(x: Float, y: Float) {
        cursorX = x.coerceIn(0f, 1f)
        cursorY = y.coerceIn(0f, 1f)
        if (!keepScreenOn) {
            // 握手时无障碍还没开、后来才打开：第一条 move 到达时补上「显示光标 + 保持亮屏」
            beginSession()
            return
        }
        main.post { positionCursorOnMain() }
    }

    fun hideCursor() {
        main.post { hideCursorOnMain() }
    }

    private fun hideCursorOnMain() {
        val v = cursor
        if (cursorAttached && v != null) runCatching { wm.removeView(v) }
        cursorAttached = false
        cursorPosX = Int.MIN_VALUE
        cursorPosY = Int.MIN_VALUE
    }

    // ------------------------------------------------------------------ 会话保活（连接即亮屏，断开恢复）

    /** 控制端握手成功时调用：立刻显示光标并把屏幕保持常亮（浮层 FLAG_KEEP_SCREEN_ON + WakeLock）。 */
    fun beginSession() {
        main.post {
            keepScreenOn = true
            positionCursorOnMain()
            acquireSessionLockOnMain()
        }
    }

    /** 控制端断开时调用：撤掉常亮并隐藏光标。 */
    fun endSession() {
        main.post { releaseSessionOnMain() }
    }

    private fun acquireSessionLockOnMain() {
        if (sessionLock?.isHeld == true) return
        runCatching {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            @Suppress("DEPRECATION")
            val wl = pm.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ON_AFTER_RELEASE, "zhaoxi:rc_session"
            )
            wl.setReferenceCounted(false)
            wl.acquire()
            sessionLock = wl
        }
    }

    private fun releaseSessionOnMain() {
        keepScreenOn = false
        runCatching { sessionLock?.let { if (it.isHeld) it.release() } }
        sessionLock = null
        hideCursorOnMain()
    }

    // ------------------------------------------------------------------ 手势前置检查：亮屏 / 解锁

    /**
     * 手势执行前确认被控端可交互：
     * 息屏 → 尝试唤醒并等屏幕亮起；滑动锁 → 自动上滑解锁；密码 / 指纹锁 → 返回 ERR LOCKED。
     * 可交互返回 null。
     */
    fun prepareInteractive(): String? {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        val km = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        if (!pm.isInteractive) {
            wakeScreen()
            var waited = 0
            while (!pm.isInteractive && waited < 1200) {
                runCatching { Thread.sleep(60) }
                waited += 60
            }
            if (!pm.isInteractive) return RemoteProtocol.ERR_LOCKED
            runCatching { Thread.sleep(150) }
        }
        if (km.isKeyguardLocked) {
            if (km.isDeviceLocked) return RemoteProtocol.ERR_LOCKED
            // 无密码的滑动锁：上滑一次尝试解锁
            runGesture(swipeDesc(0.5f, 0.88f, 0.5f, 0.22f, 260L), 1500L)
            runCatching { Thread.sleep(280) }
            if (km.isKeyguardLocked) return RemoteProtocol.ERR_LOCKED
        }
        return null
    }

    private fun wakeScreen() {
        runCatching {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            @Suppress("DEPRECATION")
            val wl = pm.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP or PowerManager.ON_AFTER_RELEASE,
                "zhaoxi:rc_wake"
            )
            wl.acquire(3500)
        }
    }

    // ------------------------------------------------------------------ 手势注入（统一串行 + 等真实结果）

    private fun clampPx(x: Float, y: Float): Pair<Float, Float> {
        val (sw, sh) = screenSize()
        return x.coerceIn(1f, (sw - 2).coerceAtLeast(1).toFloat()) to y.coerceIn(1f, (sh - 2).coerceAtLeast(1).toFloat())
    }

    private fun tapDesc(px: Float, py: Float, durationMs: Long): GestureDescription {
        val (ax, ay) = clampPx(px, py)
        val path = Path().apply { moveTo(ax, ay) }
        return GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, durationMs.coerceAtLeast(30L)))
            .build()
    }

    private fun swipeDesc(x1: Float, y1: Float, x2: Float, y2: Float, durationMs: Long): GestureDescription {
        val (sw, sh) = screenSize()
        val (ax, ay) = clampPx(x1 * sw, y1 * sh)
        val (bx, by) = clampPx(x2 * sw, y2 * sh)
        val path = Path().apply {
            moveTo(ax, ay)
            lineTo(bx, by)
        }
        return GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, durationMs.coerceAtLeast(60L)))
            .build()
    }

    /** 派发一个手势并等它真正完成：返回 OK / ERR_CANCELLED / ERR_TIMEOUT / ERR_GESTURE。 */
    private fun runGesture(g: GestureDescription, timeoutMs: Long): String {
        val latch = CountDownLatch(1)
        val result = AtomicReference(RemoteProtocol.ERR_TIMEOUT)
        val cb = object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                result.set("OK")
                latch.countDown()
            }

            override fun onCancelled(gestureDescription: GestureDescription?) {
                result.set("ERR " + RemoteProtocol.ERR_CANCELLED)
                latch.countDown()
            }
        }
        val accepted = runCatching { dispatchGesture(g, cb, null) }.getOrDefault(false)
        if (!accepted) return "ERR " + RemoteProtocol.ERR_GESTURE
        return if (latch.await(timeoutMs, TimeUnit.MILLISECONDS)) result.get() else "ERR " + RemoteProtocol.ERR_TIMEOUT
    }

    /** 在光标当前位置单击 / 长按（右键 = 长按调出菜单）。 */
    fun clickAtCursor(): String {
        val (sw, sh) = screenSize()
        return runGesture(tapDesc(cursorX * sw, cursorY * sh, 60L), 1200L)
    }

    fun doubleClickAtCursor(): String {
        val (sw, sh) = screenSize()
        val (px, py) = clampPx(cursorX * sw, cursorY * sh)
        val path = Path().apply { moveTo(px, py) }
        val g = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 55L))
            .addStroke(GestureDescription.StrokeDescription(path, 210L, 55L))
            .build()
        return runGesture(g, 1600L)
    }

    fun longPressAtCursor(): String {
        val (sw, sh) = screenSize()
        return runGesture(tapDesc(cursorX * sw, cursorY * sh, 680L), 2000L)
    }

    /** 归一化坐标滑动（单指）。 */
    fun swipeNorm(x1: Float, y1: Float, x2: Float, y2: Float, durationMs: Long = 220L): String =
        runGesture(swipeDesc(x1, y1, x2, y2, durationMs), durationMs + 1200L)

    /** 下一页：手指从下往上滑（PPT / 文档翻下一页，抖音划到下一个视频）。 */
    fun pageNext(): String = swipeNorm(0.5f, 0.76f, 0.5f, 0.24f, 210L)

    /** 上一页：手指从上往下滑（抖音回到上一个视频，文档回上一页）。 */
    fun pagePrev(): String = swipeNorm(0.5f, 0.24f, 0.5f, 0.76f, 210L)

    /**
     * 双指滚动：dx / dy 是归一化屏幕比例的位移，方向与触控板上双指移动一致（自然滚动）。
     * 被控端从中点按该方向滑一次，长度 0.06..0.30 屏，时长随长度 110..330ms。
     */
    fun scroll(dx: Float, dy: Float): String {
        val v = RemoteProtocol.scrollVector(dx, dy) ?: return "OK"
        val cx = 0.5f
        val cy = 0.5f
        val ax = cx - v.first / 2f
        val ay = cy - v.second / 2f
        val bx = cx + v.first / 2f
        val by = cy + v.second / 2f
        val len = kotlin.math.sqrt(v.first * v.first + v.second * v.second)
        val dur = (110L + (len * 650f).toLong()).coerceIn(110L, 330L)
        return runGesture(swipeDesc(ax, ay, bx, by, dur), dur + 1200L)
    }

    /** 双指捏合缩放：in = 两指分开（放大），out = 两指合拢（缩小）。屏幕中点竖直方向双指手势。 */
    fun zoom(inward: Boolean): String {
        val (sw, sh) = screenSize()
        val cx = sw / 2f
        val cy = sh / 2f
        val d0 = sw * 0.05f
        val d1 = sw * 0.19f
        val (a0, a1) = if (inward) (cy - d0) to (cy - d1) else (cy - d1) to (cy - d0)
        val p1 = Path().apply { moveTo(cx, a0); lineTo(cx, a1) }
        val p2 = Path().apply { moveTo(cx, 2 * cy - a0); lineTo(cx, 2 * cy - a1) }
        val g = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(p1, 0L, 240L))
            .addStroke(GestureDescription.StrokeDescription(p2, 0L, 240L))
            .build()
        return runGesture(g, 1700L)
    }

    fun globalBack(): Boolean = runCatching { performGlobalAction(GLOBAL_ACTION_BACK) }.getOrDefault(false)

    fun globalHome(): Boolean = runCatching { performGlobalAction(GLOBAL_ACTION_HOME) }.getOrDefault(false)

    fun globalRecents(): Boolean = runCatching { performGlobalAction(GLOBAL_ACTION_RECENTS) }.getOrDefault(false)

    fun globalNotif(): Boolean = runCatching { performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS) }.getOrDefault(false)
}
