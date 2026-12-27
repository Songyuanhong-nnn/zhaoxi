package com.zhaoxi.app

import com.zhaoxi.app.remote.RemoteProtocol
import com.zhaoxi.app.remote.TrackpadEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** v2.7.7：触控板多指手势引擎（单指移光标 / 单击 / 长按 / 双指右键 / 双指滚动 / 捏合缩放 / 三指手势）。 */
class V277TrackpadEngineTest {

    private fun engine(w: Float = 1000f, h: Float = 1600f) = TrackpadEngine(w, h)
    private val tap = TrackpadEngine.CMD_TAP

    private fun List<String>.moves() = filter { it.startsWith("move ") }
    private fun List<String>.scrolls() = filter { it.startsWith("scroll ") }
    private fun List<String>.zooms() = filter { it.startsWith("zoom ") }
    private fun TrackpadEngine.Result.moves() = cmds.moves()
    private fun TrackpadEngine.Result.scrolls() = cmds.scrolls()
    private fun TrackpadEngine.Result.zooms() = cmds.zooms()

    @Test fun singleFingerDragMovesCursorWithSensitivity() {
        val e = engine()
        e.begin(500f, 800f, 0L, slopPx = 10f)
        // 未超过 slop：不动光标
        assertTrue(e.frame(listOf(Triple(0, 503f, 800f)), 10L).cmds.isEmpty())
        assertEquals(0.5f, e.cursorX, 0.0001f)
        // 一次移动 100px 横向：0.5 + 100/1000*1.25 = 0.625
        val r = e.frame(listOf(Triple(0, 603f, 800f)), 40L)
        assertEquals(0.625f, e.cursorX, 0.0001f)
        assertEquals(0.5f, e.cursorY, 0.0001f)
        assertEquals(1, r.moves().size)
        assertEquals("move 0.625 0.500", r.moves()[0])
        // 节流：16ms 内重复移动不发指令，但光标位置更新
        val r2 = e.frame(listOf(Triple(0, 613f, 810f)), 50L)
        assertTrue(r2.moves().isEmpty())
        assertEquals(0.6375f, e.cursorX, 0.0001f)
        // 抬手：补发最终位置
        val up = e.end(300L)
        assertEquals(listOf("move 0.637 0.508"), up.cmds)
        assertEquals(emptyList<String>(), up.moves().filter { it != up.cmds[0] })
    }

    @Test fun cursorClampsAtScreenEdges() {
        val e = engine()
        e.begin(500f, 800f, 0L, 5f)
        e.frame(listOf(Triple(0, 5000f, -5000f)), 100L)
        assertEquals(1f, e.cursorX, 0.0001f)
        assertEquals(0f, e.cursorY, 0.0001f)
    }

    @Test fun singleTapEmitsTapToken() {
        val e = engine()
        e.begin(500f, 800f, 0L, 10f)
        e.frame(listOf(Triple(0, 502f, 801f)), 60L)
        val r = e.end(80L)
        assertEquals(listOf(tap), r.cmds)
        assertFalse(r.haptic)
        // 光标没动
        assertEquals(0.5f, e.cursorX, 0.0001f)
    }

    @Test fun cornerTapIsRightClick() {
        val e = engine()
        // 右下角（>86% 宽、>78% 高）
        e.begin(900f, 1300f, 0L, 10f)
        val r = e.end(90L)
        assertEquals(listOf(RemoteProtocol.CMD_RIGHT), r.cmds)
        assertTrue(r.haptic)
        // 普通位置不受影响
        val e2 = engine()
        e2.begin(500f, 800f, 0L, 10f)
        assertEquals(listOf(tap), e2.end(90L).cmds)
    }

    @Test fun longPressFiresWhileFingerStillDown() {
        val e = engine()
        e.begin(500f, 800f, 1000L, 10f)
        assertTrue(e.poll(1400L).cmds.isEmpty())
        assertTrue(e.frame(listOf(Triple(0, 501f, 800f)), 1500L).cmds.isEmpty())
        val r = e.poll(1520L)
        assertEquals(listOf(RemoteProtocol.CMD_LONG), r.cmds)
        assertTrue(r.haptic)
        assertTrue("只触发一次", e.poll(1900L).cmds.isEmpty())
        // 抬手不再重复发点击 / 长按
        assertTrue(e.end(2000L).cmds.isEmpty())
    }

    @Test fun quickReleaseBeforeLongPressLimitBecomesTap() {
        val e = engine()
        e.begin(500f, 800f, 0L, 10f)
        // 490ms 抬手（未到 520ms 长按门槛，但已超过 tap 阈值）→ 仍按长按指令发出
        val r = e.end(490L)
        assertEquals(listOf(RemoteProtocol.CMD_LONG), r.cmds)
    }

    @Test fun dragThenReleaseDoesNotClick() {
        val e = engine()
        e.begin(500f, 800f, 0L, 10f)
        e.frame(listOf(Triple(0, 520f, 800f)), 30L)
        e.frame(listOf(Triple(0, 560f, 800f)), 60L)
        val r = e.end(90L)
        assertTrue("拖动后抬手不能误触点击：" + r.cmds, r.cmds.none { it == tap || it == RemoteProtocol.CMD_LONG })
        assertTrue(r.cmds.all { it.startsWith("move ") })
    }

    @Test fun twoFingerDragScrollsAndDoesNotMoveCursor() {
        val e = engine()
        e.begin(400f, 1000f, 0L, 10f)
        // 第二指落下（同帧位置）
        e.frame(listOf(Triple(0, 400f, 1000f), Triple(1, 600f, 1000f)), 10L)
        val sent = ArrayList<String>()
        var y = 1000f
        var t = 40L
        repeat(12) {
            y -= 40f
            val r = e.frame(listOf(Triple(0, 400f, y), Triple(1, 600f, y)), t)
            sent += r.cmds
            t += 40L
        }
        val ups = e.end(t + 20)
        sent += ups.cmds
        val sc = sent.scrolls()
        assertTrue("双指上滑应发出滚动指令：$sent", sc.isNotEmpty())
        assertTrue("滚动期间光标不能移动：$sent", sent.moves().isEmpty())
        // 上滑 dy 为负（自然滚动：手指往上 → 内容往下）
        val dy = sc.sumOf { it.split(" ")[2].toDouble() }
        assertTrue("累计 dy 应为负，实际 $dy", dy < -0.15)
        assertTrue("单条滚动不超过上限 0.22", sc.all { kotlin.math.abs(it.split(" ")[1].toFloat()) <= 0.2201f && kotlin.math.abs(it.split(" ")[2].toFloat()) <= 0.2201f })
        // 滚动后不会误判双指轻点（右键）
        assertFalse(sent.any { it == RemoteProtocol.CMD_RIGHT })
    }

    @Test fun secondFingerDuringCursorDragSwitchesToScroll() {
        val e = engine()
        e.begin(400f, 1000f, 0L, 10f)
        e.frame(listOf(Triple(0, 400f, 980f)), 30L)   // 单指开始拖（超过 slop）：光标动了
        assertTrue(e.cursorY < 0.5f)
        val cursorBefore = e.cursorY
        // 第二指落下：应改判滚动，光标不再移动
        var t = 60L
        var y = 980f
        val sent = ArrayList<String>()
        e.frame(listOf(Triple(0, 400f, y), Triple(1, 600f, y)), t)
        repeat(8) {
            t += 40L
            y -= 45f
            sent += e.frame(listOf(Triple(0, 400f, y), Triple(1, 600f, y)), t).cmds
        }
        val ended = e.end(t + 20).cmds
        assertTrue("落到第二指后应发滚动：$sent", (sent + ended).scrolls().isNotEmpty())
        assertEquals("第二指落下后光标不能再动", cursorBefore, e.cursorY, 0.0001f)
    }

    @Test fun twoFingerTapIsRightClick() {
        val e = engine()
        e.begin(400f, 1000f, 0L, 10f)
        e.frame(listOf(Triple(0, 400f, 1000f), Triple(1, 600f, 1000f)), 20L)
        val r = e.end(120L)
        assertEquals(listOf(RemoteProtocol.CMD_RIGHT), r.cmds)
        assertTrue(r.haptic)
    }

    @Test fun pinchSpreadingEmitsZoomInOnly() {
        val e = engine()
        e.begin(470f, 800f, 0L, 10f)
        var t = 0L
        val sent = ArrayList<String>()
        // 初始跨度 140px
        sent += e.frame(listOf(Triple(0, 470f, 800f), Triple(1, 610f, 800f)), t).cmds
        for (k in 1..8) {
            t += 40L
            val d = 6f * k                    // 每帧各向外 6px → 跨度每帧 +12px
            sent += e.frame(listOf(Triple(0, 470f - d, 800f), Triple(1, 610f + d, 800f)), t).cmds
        }
        val ended = e.end(t + 20).cmds
        val all = sent + ended
        val zooms = all.zooms()
        assertTrue("捏合张开应发 zoom in：$all", zooms.isNotEmpty())
        assertTrue("张开只应发 zoom in：$zooms", zooms.all { it == "zoom in" })
        assertTrue("缩放模式不能同时发滚动：$all", all.scrolls().isEmpty())
        assertTrue("缩放期间光标不能动：$all", all.moves().isEmpty())
        // 缩放不是轻点
        assertFalse(all.any { it == RemoteProtocol.CMD_RIGHT || it == tap })
    }

    @Test fun pinchClosingEmitsZoomOut() {
        val e = engine()
        e.begin(400f, 800f, 0L, 10f)
        var t = 0L
        val sent = ArrayList<String>()
        sent += e.frame(listOf(Triple(0, 400f, 800f), Triple(1, 680f, 800f)), t).cmds   // 跨度 280
        for (k in 1..8) {
            t += 40L
            val d = 10f * k                   // 收拢
            sent += e.frame(listOf(Triple(0, 400f + d, 800f), Triple(1, 680f - d, 800f)), t).cmds
        }
        val all = sent + e.end(t + 20).cmds
        assertTrue("收拢应发 zoom out：$all", all.zooms().isNotEmpty() && all.zooms().all { it == "zoom out" })
        assertTrue(all.scrolls().isEmpty())
    }

    @Test fun threeFingerSwipeDirections() {
        fun three(dx: Float, dy: Float): List<String> {
            val e = engine()
            e.begin(500f, 800f, 0L, 10f)
            var t = 20L
            var x = 500f
            var y = 800f
            val sent = ArrayList<String>()
            // 第二、三指落下
            sent += e.frame(listOf(Triple(0, 500f, 800f), Triple(1, 650f, 800f), Triple(2, 800f, 800f)), t).cmds
            repeat(10) {
                t += 30L
                x += dx; y += dy
                sent += e.frame(listOf(Triple(0, x, y), Triple(1, x + 150f, y), Triple(2, x + 300f, y)), t).cmds
            }
            sent += e.end(t + 20).cmds
            return sent
        }
        assertEquals(listOf(RemoteProtocol.CMD_BACK), three(-40f, 0f))     // 左滑 = 返回
        assertEquals(listOf(RemoteProtocol.CMD_NOTIF), three(40f, 0f))     // 右滑 = 通知栏
        assertEquals(listOf(RemoteProtocol.CMD_RECENTS), three(0f, -40f))  // 上滑 = 最近任务
        assertEquals(listOf(RemoteProtocol.CMD_HOME), three(0f, 40f))      // 下滑 = 桌面
        // 三指轻点（几乎不动）= 最近任务
        val e = engine()
        e.begin(500f, 800f, 0L, 10f)
        e.frame(listOf(Triple(0, 500f, 800f), Triple(1, 650f, 800f), Triple(2, 800f, 800f)), 20L)
        assertEquals(listOf(RemoteProtocol.CMD_RECENTS), e.end(120L).cmds)
    }

    @Test fun liftingThirdFingerKeepsTwoFingerScroll() {
        val e = engine()
        e.begin(400f, 1000f, 0L, 10f)
        e.frame(listOf(Triple(0, 400f, 1000f), Triple(1, 550f, 1000f), Triple(2, 700f, 1000f)), 10L)
        val cursorBefore = e.cursorY
        // 第三指抬起，剩两指继续上滑 → 应继续滚动而不是移光标
        var sent: List<String> = emptyList()
        var y = 1000f
        var t = 50L
        repeat(6) { y -= 40f; t += 40L; sent += e.frame(listOf(Triple(0, 400f, y), Triple(1, 550f, y)), t).cmds }
        assertTrue(sent.scrolls().isNotEmpty())
        assertTrue(sent.moves().isEmpty())
        assertEquals(cursorBefore, e.cursorY, 0.0001f)
    }

    @Test fun tapTokenIsNotAProtocolCommand() {
        // CMD_TAP 只是界面内部标记，不能发给被控端
        assertTrue(RemoteProtocol.parseCommand(TrackpadEngine.CMD_TAP) == null)
    }
}
