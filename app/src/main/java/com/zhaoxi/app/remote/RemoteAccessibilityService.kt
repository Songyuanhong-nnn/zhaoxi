package com.zhaoxi.app.remote

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent

/**
 * 远控 · 被控端执行器（无障碍服务）。
 *
 * 为什么用无障碍服务：普通应用不能往别的 App（WPS / 抖音 / 文档）里注入触摸，
 * 而无障碍服务的 `dispatchGesture` 可以在整个屏幕上做点击 / 滑动 / 长按，`performGlobalAction` 可以返回 / 回桌面。
 * 另外用 `TYPE_ACCESSIBILITY_OVERLAY` 画一个光标浮层：控制端拖动触控板 → 光标移动 → 点击时按光标坐标注入一次点按，
 * 等价于「先移动鼠标，再点击」。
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

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}

    override fun onInterrupt() {}

    override fun onUnbind(intent: Intent?): Boolean {
        hideCursor()
        instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        hideCursor()
        instance = null
        super.onDestroy()
    }

    // ------------------------------------------------------------------ 屏幕尺寸 / 光标浮层（都在主线程）

    private fun screenSize(): Pair<Int, Int> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val b = wm.currentWindowMetrics.bounds
            b.width() to b.height()
        } else {
            val dm = android.util.DisplayMetrics()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(dm)
            dm.widthPixels to dm.heightPixels
        }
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

    private fun positionCursorOnMain() {
        val v = cursor ?: buildCursorView()?.also { cursor = it } ?: return
        val (sw, sh) = screenSize()
        val half = cursorSize / 2f
        val x = (cursorX * sw - half).toInt()
        val y = (cursorY * sh - half).toInt()
        if (cursorAttached) {
            if (x == cursorPosX && y == cursorPosY) return
            val lp = v.layoutParams as? WindowManager.LayoutParams ?: return
            lp.x = x
            lp.y = y
            val ok = runCatching { wm.updateViewLayout(v, lp) }.isSuccess
            if (ok) {
                cursorPosX = x
                cursorPosY = y
            }
            return
        }
        val lp = WindowManager.LayoutParams(
            cursorSize, cursorSize, overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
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
        main.post { positionCursorOnMain() }
    }

    fun hideCursor() {
        main.post {
            val v = cursor
            if (cursorAttached && v != null) runCatching { wm.removeView(v) }
            cursorAttached = false
            cursorPosX = Int.MIN_VALUE
            cursorPosY = Int.MIN_VALUE
        }
    }

    // ------------------------------------------------------------------ 手势注入

    private fun clampPx(x: Float, y: Float): Pair<Float, Float> {
        val (sw, sh) = screenSize()
        return x.coerceIn(1f, (sw - 2).coerceAtLeast(1).toFloat()) to y.coerceIn(1f, (sh - 2).coerceAtLeast(1).toFloat())
    }

    private fun singleTap(x: Float, y: Float, durationMs: Long): Boolean {
        val (px, py) = clampPx(x, y)
        val path = Path().apply { moveTo(px, py) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs.coerceAtLeast(30L))
        val g = GestureDescription.Builder().addStroke(stroke).build()
        return runCatching { dispatchGesture(g, null, null) }.getOrDefault(false)
    }

    /** 在光标当前位置单击。 */
    fun clickAtCursor(): Boolean {
        val (sw, sh) = screenSize()
        return singleTap(cursorX * sw, cursorY * sh, 60L)
    }

    fun doubleClickAtCursor(): Boolean {
        val (sw, sh) = screenSize()
        val (px, py) = clampPx(cursorX * sw, cursorY * sh)
        val path = Path().apply { moveTo(px, py) }
        val g = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 55L))
            .addStroke(GestureDescription.StrokeDescription(path, 210L, 55L))
            .build()
        return runCatching { dispatchGesture(g, null, null) }.getOrDefault(false)
    }

    fun longPressAtCursor(): Boolean {
        val (sw, sh) = screenSize()
        return singleTap(cursorX * sw, cursorY * sh, 650L)
    }

    /** 归一化坐标滑动。 */
    fun swipeNorm(x1: Float, y1: Float, x2: Float, y2: Float, durationMs: Long = 220L): Boolean {
        val (sw, sh) = screenSize()
        val (ax, ay) = clampPx(x1 * sw, y1 * sh)
        val (bx, by) = clampPx(x2 * sw, y2 * sh)
        val path = Path().apply {
            moveTo(ax, ay)
            lineTo(bx, by)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs.coerceAtLeast(60L))
        val g = GestureDescription.Builder().addStroke(stroke).build()
        return runCatching { dispatchGesture(g, null, null) }.getOrDefault(false)
    }

    /** 下一页：手指从下往上滑（PPT / 文档翻下一页，抖音划到下一个视频）。 */
    fun pageNext(): Boolean = swipeNorm(0.5f, 0.76f, 0.5f, 0.24f, 210L)

    /** 上一页：手指从上往下滑（抖音回到上一个视频，文档回上一页）。 */
    fun pagePrev(): Boolean = swipeNorm(0.5f, 0.24f, 0.5f, 0.76f, 210L)

    fun globalBack(): Boolean = runCatching { performGlobalAction(GLOBAL_ACTION_BACK) }.getOrDefault(false)

    fun globalHome(): Boolean = runCatching { performGlobalAction(GLOBAL_ACTION_HOME) }.getOrDefault(false)

    fun globalRecents(): Boolean = runCatching { performGlobalAction(GLOBAL_ACTION_RECENTS) }.getOrDefault(false)
}
