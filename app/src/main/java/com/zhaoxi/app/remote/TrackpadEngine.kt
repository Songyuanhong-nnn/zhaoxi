package com.zhaoxi.app.remote

import kotlin.math.abs
import kotlin.math.hypot

/**
 * 远控 · 触控板多指手势引擎（纯逻辑，不依赖 Android / Compose，便于 JVM 单测）。
 *
 * 把控制端触控板上的多指触摸帧翻译成远控指令，行为对齐笔记本触控板：
 * - 单指滑动：移动被控端光标（灵敏度 1.25，按板宽高归一化）；
 * - 单指轻点：左键单击（[CMD_TAP]，由界面做 270ms 单击 / 双击判定）；
 *   按住 ≥ 450ms：按住左键（press），此后移动 = 按住拖动（drag，光标跟着走、被按住的内容一起拖），抬手 = 松开（drop），
 *   等价于鼠标「按下左键 → 拖动 → 松开」；按住期间再加手指不改变模式；
 * - 单指右下角轻点：右键；
 * - 双指轻点：右键；双指滑动：滚动（方向与手指移动一致，自然滚动）；双指捏合（间距变化 > 18%）：缩放；
 * - 三指轻点 / 上滑：最近任务，下滑：桌面，左滑：返回，右滑：通知栏。
 * 手指在 1↔2↔3 之间变化时按当下按下的手指数重新分流：单指移光标途中落下第二指 → 立即改滚动 / 缩放，不会误移光标。
 *
 * 所有时间由调用方传入（毫秒），不在内部读时钟，测试可以精确控制节流与长按阈值。
 */
class TrackpadEngine(var padW: Float = 1f, var padH: Float = 1f) {
    /**
     * 平板横屏 / 大屏适配：默认按触控板宽高分别归一化（对齐笔记本触控板）；
     * 当控制端是横屏平板（padW 远大于 padH）时由界面置 true，改用较短边作为统一基准，
     * 使横向与竖向相同物理距离得到相同光标 / 滚动位移，避免纵向过敏感。
     */
    var uniformScale: Boolean = false
    private fun scaleX(): Float = (if (uniformScale) minOf(padW, padH) else padW).coerceAtLeast(1f)
    private fun scaleY(): Float = (if (uniformScale) minOf(padW, padH) else padH).coerceAtLeast(1f)

    data class Result(val cmds: List<String> = emptyList(), val haptic: Boolean = false)

    companion object {
        /** 单指轻点（单击 / 双击交给界面判定）。 */
        const val CMD_TAP = "tap"
        const val SENSITIVITY = 1.25f
        const val SCROLL_GAIN = 0.9f
        const val LONG_PRESS_MS = 450L
        const val TAP_MAX_MS = 480L
        const val MOVE_THROTTLE_MS = 16L
        const val DRAG_THROTTLE_MS = 30L
        /** 按住拖动模式（长按触发 press 后进入，抬手发 drop）。 */
        const val MODE_DRAG = 4
        const val SCROLL_FLUSH_MS = 60L
        const val SCROLL_MIN = 0.045f
        const val SCROLL_CAP = 0.22f
        const val ZOOM_THROTTLE_MS = 180L
        const val ZOOM_STEP = 0.16f
        const val PINCH_RATIO = 0.18f
        const val TWO_TAP_MAX_MS = 420L
    }

    /** 光标位置（归一化 0..1，按屏幕）。 */
    var cursorX = 0.5f
        private set
    var cursorY = 0.5f
        private set

    /** 当前是否处于「按住左键」状态（用于异常中断时补发 drop，防止被控端手指一直按着）。 */
    val isHolding: Boolean get() = mode == MODE_DRAG

    /** 调试用状态串（写 logcat）。 */
    fun debugState(): String = "fingers=$maxFingers mode=$mode pinch=$pinch scrollSent=$scrollSent"

    private var active = false
    private var slop = 12f
    private var downX = 0f
    private var downY = 0f
    private var downAt = 0L
    private var maxFingers = 0
    private var mode = 0            // 0 未定 · 1 移动光标 · 2 双指（滚动 / 缩放）· 3 三指
    private var longFired = false
    private var accumX = 0f
    private var accumY = 0f
    private var prevPoints: Map<Int, Pair<Float, Float>> = emptyMap()
    private var scrollX = 0f
    private var scrollY = 0f
    private var scrollSent = false
    private var pinch = false
    private var firstSpan = 0f
    private var lastSpan = 0f
    private var zoomAcc = 0f
    private var lastScrollAt = Long.MIN_VALUE / 4
    private var lastZoomAt = Long.MIN_VALUE / 4
    private var lastMoveAt = Long.MIN_VALUE / 4
    private var lastDragAt = Long.MIN_VALUE / 4
    private var threeX = 0f
    private var threeY = 0f

    /** 一根手指按下：开始一次新手势。points 坐标单位是触控板 px。 */
    fun begin(x: Float, y: Float, nowMs: Long, slopPx: Float = 12f) {
        active = true
        slop = if (slopPx > 0f) slopPx else 12f
        downX = x
        downY = y
        downAt = nowMs
        maxFingers = 1
        mode = 0
        longFired = false
        accumX = 0f
        accumY = 0f
        prevPoints = mapOf(0 to (x to y))
        scrollX = 0f
        scrollY = 0f
        scrollSent = false
        pinch = false
        firstSpan = 0f
        lastSpan = 0f
        zoomAcc = 0f
        threeX = 0f
        threeY = 0f
        lastDragAt = Long.MIN_VALUE / 4
    }

    /** 一帧触摸事件：points = 当前所有按下的手指（id → 触控板 px 坐标）。 */
    fun frame(points: List<Triple<Int, Float, Float>>, nowMs: Long): Result {
        if (!active || points.isEmpty()) return Result()
        val out = ArrayList<String>(2)
        var haptic = false
        val n = points.size
        if (n > maxFingers) maxFingers = n

        // 上一帧与这一帧都按着的手指取平均位移：中途加 / 减手指时不会跳
        var dx = 0f
        var dy = 0f
        var k = 0
        for ((id, x, y) in points) {
            val p = prevPoints[id]
            if (p != null) {
                dx += x - p.first
                dy += y - p.second
                k++
            } else {
                // 新落下的手指记为基准位置，这一帧位移为 0
                prevPoints = prevPoints + (id to (x to y))
            }
        }
        if (k > 0) {
            dx /= k
            dy /= k
        } else {
            dx = 0f
            dy = 0f
        }
        val nextPrev = HashMap<Int, Pair<Float, Float>>(n * 2)
        for ((id, x, y) in points) nextPrev[id] = x to y
        prevPoints = nextPrev

        if (mode == MODE_DRAG) {
            // 按住拖动：单指滑动 → 光标跟随 + drag 指令；多指误碰不切换模式
            if (n == 1) {
                val nx = (cursorX + dx / scaleX() * SENSITIVITY).coerceIn(0f, 1f)
                val ny = (cursorY + dy / scaleY() * SENSITIVITY).coerceIn(0f, 1f)
                val moved = nx != cursorX || ny != cursorY
                cursorX = nx
                cursorY = ny
                if (moved && nowMs - lastDragAt >= DRAG_THROTTLE_MS) {
                    lastDragAt = nowMs
                    out.add(RemoteProtocol.dragCmd(nx, ny))
                }
            }
            return Result(out, false)
        }

        when {
            n >= 3 -> {
                threeX += dx
                threeY += dy
                if (mode < 3) mode = 3
            }
            n == 2 -> {
                if (mode != 2) {
                    // 第二根手指落下（无论之前在移光标还是三指）：从这一帧起改判滚动 / 缩放
                    mode = 2
                    scrollX = 0f
                    scrollY = 0f
                    scrollSent = false
                    pinch = false
                    firstSpan = 0f
                    zoomAcc = 0f
                }
                val p0 = points[0]
                val p1 = points[1]
                val span = hypot(p1.second - p0.second, p1.third - p0.third)
                if (firstSpan <= 0f) firstSpan = span.coerceAtLeast(1f)
                if (!pinch && firstSpan > 1f && abs(span - firstSpan) / firstSpan > PINCH_RATIO) {
                    // 两指间距变化超过 18%：进入缩放，不再滚动
                    pinch = true
                    scrollX = 0f
                    scrollY = 0f
                    zoomAcc = 0f
                }
                if (pinch) {
                    if (lastSpan > 1f && span > 1f) zoomAcc += (span / lastSpan) - 1f
                    if (nowMs - lastZoomAt >= ZOOM_THROTTLE_MS && abs(zoomAcc) >= ZOOM_STEP) {
                        out.add(RemoteProtocol.zoomCmd(zoomAcc > 0f))
                        zoomAcc = 0f
                        lastZoomAt = nowMs
                        haptic = true
                    }
                } else {
                    scrollX += dx / scaleX() * SCROLL_GAIN
                    scrollY += dy / scaleY() * SCROLL_GAIN
                    flushScroll(out, false, nowMs)
                }
                lastSpan = span
            }
            n == 1 && maxFingers == 1 -> {
                accumX += dx
                accumY += dy
                if (mode == 0 && hypot(accumX, accumY) > slop) mode = 1
                if (mode == 1) {
                    val nx = (cursorX + dx / scaleX() * SENSITIVITY).coerceIn(0f, 1f)
                    val ny = (cursorY + dy / scaleY() * SENSITIVITY).coerceIn(0f, 1f)
                    val moved = nx != cursorX || ny != cursorY
                    cursorX = nx
                    cursorY = ny
                    if (moved && nowMs - lastMoveAt > MOVE_THROTTLE_MS) {
                        lastMoveAt = nowMs
                        out.add(RemoteProtocol.moveCmd(nx, ny))
                    }
                }
            }
        }
        return Result(out, haptic)
    }

    /**
     * 单指按住不动时由界面每 ~30ms 轮询一次：到 450ms 触发「按住左键」（press，不等抬手），
     * 之后进入按住拖动模式：继续移动发 drag，抬手发 drop。按住不动后抬手，被控端补足长按时长。
     */
    fun poll(nowMs: Long): Result {
        if (!active || mode != 0 || maxFingers != 1 || longFired) return Result()
        if (nowMs - downAt >= LONG_PRESS_MS) {
            longFired = true
            mode = MODE_DRAG
            return Result(listOf(RemoteProtocol.CMD_PRESS), haptic = true)
        }
        return Result()
    }

    /** 全部手指抬起：按最多同时按下的手指数判定手势。 */
    fun end(nowMs: Long): Result {
        if (!active) return Result()
        active = false
        val dur = nowMs - downAt
        val out = ArrayList<String>(2)
        var haptic = false
        when {
            mode == MODE_DRAG -> {
                // 松开按住的手指（长按 / 拖动结束）
                out.add(RemoteProtocol.CMD_DROP)
            }
            maxFingers >= 3 -> {
                out.add(RemoteProtocol.threeFingerAction(threeX / scaleX(), threeY / scaleY()))
                haptic = true
            }
            maxFingers == 2 -> {
                if (mode == 2 && !pinch) flushScroll(out, true, nowMs)
                if (mode == 2 && !pinch && !scrollSent && hypot(scrollX, scrollY) < 0.02f && dur < TWO_TAP_MAX_MS) {
                    // 双指轻点 = 右键
                    out.add(RemoteProtocol.CMD_RIGHT)
                    haptic = true
                }
            }
            maxFingers == 1 -> {
                when {
                    mode == 1 -> {
                        // 拖动结束：补发最终光标位置（节流可能漏掉最后一帧）
                        out.add(RemoteProtocol.moveCmd(cursorX, cursorY))
                    }
                    longFired -> {}
                    dur >= TAP_MAX_MS -> {
                        out.add(RemoteProtocol.CMD_LONG)
                        haptic = true
                    }
                    downX > padW * 0.86f && downY > padH * 0.78f -> {
                        // 右下角轻点 = 右键（同笔记本触控板）
                        out.add(RemoteProtocol.CMD_RIGHT)
                        haptic = true
                    }
                    else -> out.add(CMD_TAP)
                }
            }
        }
        return Result(out, haptic)
    }

    private fun flushScroll(out: MutableList<String>, force: Boolean, nowMs: Long) {
        val len = hypot(scrollX, scrollY)
        if (len < 0.004f) return
        if (!force && (len < SCROLL_MIN || nowMs - lastScrollAt < SCROLL_FLUSH_MS)) return
        val dx: Float
        val dy: Float
        if (len > SCROLL_CAP) {
            dx = scrollX / len * SCROLL_CAP
            dy = scrollY / len * SCROLL_CAP
            scrollX -= dx
            scrollY -= dy
        } else {
            dx = scrollX
            dy = scrollY
            scrollX = 0f
            scrollY = 0f
        }
        out.add(RemoteProtocol.scrollCmd(dx, dy))
        scrollSent = true
        lastScrollAt = nowMs
    }
}
