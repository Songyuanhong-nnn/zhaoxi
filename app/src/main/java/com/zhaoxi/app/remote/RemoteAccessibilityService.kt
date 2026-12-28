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
    /** v2.10：光标闲置自动隐藏（鼠标不动 2.2 秒淡出，按住时保持可见，移动即恢复）。 */
    private var cursorHideTask: Runnable? = null
    private var pointerDown = false
    private val cursorIdleMs = 2200L
    private var cursorPosX = Int.MIN_VALUE
    private var cursorPosY = Int.MIN_VALUE
    @Volatile private var keepScreenOn = false
    private var sessionLock: PowerManager.WakeLock? = null
    @Volatile private var cachedW = 0
    @Volatile private var cachedH = 0

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        // 横竖屏切换 / 折叠屏展开后重算整屏坐标，避免旧 bounds 导致点击落到错位位置
        cachedW = 0
        cachedH = 0
    }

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
        if (cachedW > 0 && cachedH > 0) return cachedW to cachedH
        var w = 0
        var h = 0
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val b = wm.currentWindowMetrics.bounds
                w = b.width()
                h = b.height()
            } else {
                val dm = android.util.DisplayMetrics()
                @Suppress("DEPRECATION")
                wm.defaultDisplay.getRealMetrics(dm)
                w = dm.widthPixels
                h = dm.heightPixels
            }
        } catch (t: Throwable) {
            Log.w(TAG, "screenSize via WindowManager failed", t)
        }
        if (w <= 0 || h <= 0) {
            val d = resources.displayMetrics
            w = d.widthPixels
            h = d.heightPixels
        }
        if (w > 0 && h > 0) {
            cachedW = w
            cachedH = h
        }
        return w to h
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
    // ---- 配置向导的悬浮引导卡：借无障碍服务挂 TYPE_ACCESSIBILITY_OVERLAY，系统设置页上也能显示
    //     （Android 15/16 上系统设置会用「隐藏非系统悬浮窗」策略藏掉普通 APPLICATION_OVERLAY，
    //       无障碍浮层属于受信任浮层，不受影响。必须在主线程调用。）

    /** 以无障碍浮层挂出引导卡（调用方把 lp.type 设成 ACCESSIBILITY_OVERLAY 之前不用管，这里会强制）。 */
    fun addGuideWindow(v: View, lp: WindowManager.LayoutParams): Boolean {
        lp.type = overlayType()
        return runCatching { wm.addView(v, lp) }.isSuccess
    }

    fun updateGuideWindow(v: View, lp: WindowManager.LayoutParams): Boolean =
        runCatching { wm.updateViewLayout(v, lp) }.isSuccess

    fun removeGuideWindow(v: View) {
        runCatching { wm.removeView(v) }
    }

    fun cursorMove(x: Float, y: Float) {
        cursorX = x.coerceIn(0f, 1f)
        cursorY = y.coerceIn(0f, 1f)
        if (!keepScreenOn) {
            // 握手时无障碍还没开、后来才打开：第一条 move 到达时补上「显示光标 + 保持亮屏」
            beginSession()
            return
        }
        main.post {
            positionCursorOnMain()
            scheduleCursorHideOnMain(cursorIdleMs)
        }
    }

    /** 重设光标自动隐藏定时；pointerDown 期间延后，不抢走按住时的视觉焦点。 */
    private fun scheduleCursorHideOnMain(delayMs: Long = cursorIdleMs) {
        cursorHideTask?.let { main.removeCallbacks(it) }
        val task = Runnable {
            cursorHideTask = null
            if (pointerDown) { scheduleCursorHideOnMain(800L); return@Runnable }
            hideCursorOnMain()
        }
        cursorHideTask = task
        main.postDelayed(task, delayMs)
    }

    private fun cancelCursorHideOnMain() {
        cursorHideTask?.let { main.removeCallbacks(it) }
        cursorHideTask = null
    }

    fun hideCursor() {
        main.post { hideCursorOnMain() }
    }

    private fun hideCursorOnMain() {
        cancelCursorHideOnMain()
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
            scheduleCursorHideOnMain(cursorIdleMs)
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
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP or PowerManager.ON_AFTER_RELEASE,
                "zhaoxi:rc_session"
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
        runCatching { releaseHoldNoWait() }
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
        var accepted = runCatching { dispatchGesture(g, cb, null) }.getOrDefault(false)
        if (!accepted) {
            // 华为 / 鸿蒙等 ROM 在屏幕旋转或前台刚切换时偶发拒绝首次注入，间隔 90ms 重试一次
            runCatching { Thread.sleep(90L) }
            accepted = runCatching { dispatchGesture(g, cb, null) }.getOrDefault(false)
        }
        if (!accepted) {
            Log.w(TAG, "dispatchGesture rejected (retry failed)")
            return "ERR " + RemoteProtocol.ERR_GESTURE
        }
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

    // ------------------------------------------------------------------ 长按按住 + 拖动（触控板按压拖动）
    //
    // 语义对齐文档：willContinue=true 的笔画在「手势结束」时保持手指按住；下一次 dispatchGesture 递交
    // continueStroke 的笔画时接管这根手指。所以这里让每段笔画都很短（20~40ms），段结束后手指仍按着，
    // 收到 drag 再续下一段；不能在上一段还没结束时就发续段（会被取消）。
    // 长按识别由被控端系统照常计时（手指一直按着），到 500ms 自动弹菜单 / 选中。

    private val holdLock = Any()
    private var holdActive = false
    private var holdMoved = false
    private var holdStartAt = 0L
    private var holdX = 0f
    private var holdY = 0f
    private var holdLast: GestureDescription.StrokeDescription? = null
    private var holdBusy = false
    private var holdHasPending = false
    private var holdPendingX = 0f
    private var holdPendingY = 0f
    private var holdDropping = false
    private var holdFinalSent = false
    private var holdDropAt = 0L
    private var holdDropLatch: CountDownLatch? = null
    private var holdDropResult: AtomicReference<String>? = null
    private val holdTimer = Handler(Looper.getMainLooper())

    private val holdCallback = object : GestureResultCallback() {
        override fun onCompleted(gestureDescription: GestureDescription?) { onHoldSegment(true) }
        override fun onCancelled(gestureDescription: GestureDescription?) { onHoldSegment(false) }
    }

    private fun finishHoldLocked(result: String) {
        holdActive = false
        holdBusy = false
        holdHasPending = false
        holdDropping = false
        holdFinalSent = false
        holdLast = null
        val latch = holdDropLatch
        val ref = holdDropResult
        holdDropLatch = null
        holdDropResult = null
        ref?.set(result)
        latch?.countDown()
    }

    private fun onHoldSegment(completed: Boolean) {
        synchronized(holdLock) {
            if (!holdActive) return
            holdBusy = false
            if (!completed) {
                finishHoldLocked("ERR " + RemoteProtocol.ERR_CANCELLED)
                return
            }
            if (holdDropping) {
                if (holdFinalSent) {
                    finishHoldLocked("OK")
                    return
                }
                val remain = holdDropAt - System.currentTimeMillis()
                if (remain > 0L) {
                    holdTimer.postDelayed({
                        synchronized(holdLock) {
                            if (holdActive && holdDropping && !holdBusy && !holdFinalSent) dispatchFinalLocked()
                        }
                    }, remain)
                } else {
                    dispatchFinalLocked()
                }
                return
            }
            if (holdHasPending) {
                val tx = holdPendingX
                val ty = holdPendingY
                holdHasPending = false
                if (kotlin.math.abs(tx - holdX) >= 0.5f || kotlin.math.abs(ty - holdY) >= 0.5f) {
                    if (!dispatchContinueLocked(tx, ty, 36L)) {
                        finishHoldLocked("ERR " + RemoteProtocol.ERR_GESTURE)
                    }
                }
            }
            // 否则：手指继续按着，等下一次 drag（或 drop）再来续段
        }
    }

    /** 必须持有 holdLock。续一段到 (tx, ty)，时间 36ms，段末保持按住。 */
    private fun dispatchContinueLocked(tx: Float, ty: Float, dur: Long): Boolean {
        val prev = holdLast ?: return false
        val oldX = holdX
        val oldY = holdY
        val path = Path().apply { moveTo(oldX, oldY); lineTo(tx, ty) }
        val next = runCatching { prev.continueStroke(path, 0L, dur, true) }.getOrNull() ?: return false
        val ok = runCatching { dispatchGesture(GestureDescription.Builder().addStroke(next).build(), holdCallback, null) }
            .getOrDefault(false)
        if (!ok) return false
        holdLast = next
        holdX = tx
        holdY = ty
        holdBusy = true
        return true
    }

    /** 必须持有 holdLock。发最后一段（willContinue=false），段末抬手。 */
    private fun dispatchFinalLocked() {
        val prev = holdLast
        if (prev == null) {
            finishHoldLocked("OK")
            return
        }
        val path = Path().apply { moveTo(holdX, holdY) }
        val last = runCatching { prev.continueStroke(path, 0L, 16L, false) }.getOrNull()
        if (last == null) {
            finishHoldLocked("ERR " + RemoteProtocol.ERR_GESTURE)
            return
        }
        val ok = runCatching { dispatchGesture(GestureDescription.Builder().addStroke(last).build(), holdCallback, null) }
            .getOrDefault(false)
        if (!ok) {
            finishHoldLocked("ERR " + RemoteProtocol.ERR_GESTURE)
            return
        }
        holdLast = last
        holdBusy = true
        holdFinalSent = true
    }

    /** 在光标处按住左键不放（press）。之后用 [pressDrag] 拖动、[pressEnd] 松开。 */
    fun pressStart(): String {
        pointerDown = true
        main.post { scheduleCursorHideOnMain(cursorIdleMs) }
        synchronized(holdLock) {
            if (holdActive) return "OK"
            val (sw, sh) = screenSize()
            val x = (cursorX * sw).coerceIn(2f, (sw - 2).toFloat())
            val y = (cursorY * sh).coerceIn(2f, (sh - 2).toFloat())
            // 零长度路径 = 原地不动的触摸（单 moveTo）；20ms 后手势结束但手指保持按住
            val path = Path().apply { moveTo(x, y) }
            val stroke = runCatching { GestureDescription.StrokeDescription(path, 0L, 20L, true) }.getOrNull()
                ?: return "ERR " + RemoteProtocol.ERR_GESTURE
            holdActive = true
            holdMoved = false
            holdStartAt = System.currentTimeMillis()
            holdX = x
            holdY = y
            holdLast = stroke
            holdHasPending = false
            holdDropping = false
            holdFinalSent = false
            holdDropLatch = null
            holdDropResult = null
            holdBusy = true
            val ok = runCatching { dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), holdCallback, null) }
                .getOrDefault(false)
            if (!ok) {
                holdActive = false
                holdBusy = false
                holdLast = null
                return "ERR " + RemoteProtocol.ERR_GESTURE
            }
            return "OK"
        }
    }

    /** 按住状态下滑到光标新位置（光标由 [cursorMove] 更新）：把按住的手指拖过去。 */
    fun pressDrag(): String {
        synchronized(holdLock) {
            if (!holdActive) return "OK"
            val (sw, sh) = screenSize()
            val x = (cursorX * sw).coerceIn(2f, (sw - 2).toFloat())
            val y = (cursorY * sh).coerceIn(2f, (sh - 2).toFloat())
            if (kotlin.math.abs(x - holdX) < 0.5f && kotlin.math.abs(y - holdY) < 0.5f) return "OK"
            holdMoved = true
            holdPendingX = x
            holdPendingY = y
            holdHasPending = true
            if (!holdBusy && !holdDropping) {
                holdHasPending = false
                if (!dispatchContinueLocked(x, y, 36L)) return "ERR " + RemoteProtocol.ERR_GESTURE
            }
            return "OK"
        }
    }

    /**
     * 松开按住的手指（drop）。若还没拖动且按住不足 620ms，先补足时间再松手，保证被控端的长按（菜单 / 选中）能触发。
     * 阻塞等最终笔画完成（最长约 3.5s），返回 OK / ERR CANCELLED / ERR TIMEOUT。
     */
    fun pressEnd(): String {
        pointerDown = false
        main.post { scheduleCursorHideOnMain(cursorIdleMs) }
        val latch: CountDownLatch
        val ref: AtomicReference<String>
        synchronized(holdLock) {
            if (!holdActive) return "OK"
            if (holdDropLatch == null) {
                holdDropLatch = CountDownLatch(1)
                holdDropResult = AtomicReference(RemoteProtocol.ERR_TIMEOUT)
            }
            latch = holdDropLatch!!
            ref = holdDropResult!!
            val minTotal = if (holdMoved) 0L else 620L
            holdDropAt = holdStartAt + minTotal
            holdDropping = true
            if (!holdBusy) {
                val remain = holdDropAt - System.currentTimeMillis()
                if (remain <= 0L) {
                    dispatchFinalLocked()
                } else {
                    holdTimer.postDelayed({
                        synchronized(holdLock) {
                            if (holdActive && holdDropping && !holdBusy && !holdFinalSent) dispatchFinalLocked()
                        }
                    }, remain)
                }
            }
        }
        return if (latch.await(3500L, TimeUnit.MILLISECONDS)) ref.get() else "ERR " + RemoteProtocol.ERR_TIMEOUT
    }

    /** 断开 / 停止时用：不等结果地把按住的手指松开（可在主线程调用）。 */
    fun releaseHoldNoWait() {
        pointerDown = false
        synchronized(holdLock) {
            if (!holdActive) return
            holdDropLatch = null
            holdDropResult = null
            holdDropAt = 0L
            holdDropping = true
            if (!holdBusy && !holdFinalSent) dispatchFinalLocked()
        }
    }

    fun globalBack(): Boolean = runCatching { performGlobalAction(GLOBAL_ACTION_BACK) }.getOrDefault(false)

    fun globalHome(): Boolean = runCatching { performGlobalAction(GLOBAL_ACTION_HOME) }.getOrDefault(false)

    fun globalRecents(): Boolean = runCatching { performGlobalAction(GLOBAL_ACTION_RECENTS) }.getOrDefault(false)

    fun globalNotif(): Boolean = runCatching { performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS) }.getOrDefault(false)
}
