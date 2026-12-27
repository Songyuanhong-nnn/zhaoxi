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

    @Test fun longPressFiresPressAndReleaseSendsDrop() {
        val e = engine()
        e.begin(500f, 800f, 1000L, 10f)
        assertTrue(e.poll(1400L).cmds.isEmpty())
        assertTrue(e.frame(listOf(Triple(0, 501f, 800f)), 1440L).cmds.isEmpty())
        val r = e.poll(1460L)                       // 1000 + 450 = 1450，已到按住阈值
        assertEquals("按住 = press（鼠标左键按下）", listOf(RemoteProtocol.CMD_PRESS), r.cmds)
        assertTrue(r.haptic)
        assertTrue("只触发一次", e.poll(1900L).cmds.isEmpty())
        // 按住不动后抬手：发 drop（被控端补足长按时长），不再发点击 / 长按
        assertEquals(listOf(RemoteProtocol.CMD_DROP), e.end(2000L).cmds)
    }

    @Test fun holdThenMoveDragsAndReleasesWithDrop() {
        val e = engine()
        e.begin(500f, 800f, 0L, 10f)
        e.poll(300L)
        val press = e.poll(460L)
        assertEquals(listOf(RemoteProtocol.CMD_PRESS), press.cmds)
        // 按住后向右下拖：光标跟着走，发 drag x y（30ms 节流）
        val d1 = e.frame(listOf(Triple(0, 580f, 880f)), 520L)   // +80px x, +80px y
        assertEquals(0.5f + 80f / 1000f * 1.25f, e.cursorX, 0.0001f)
        assertEquals(0.5f + 80f / 1600f * 1.25f, e.cursorY, 0.0001f)
        assertEquals(listOf("drag 0.600 0.563"), d1.cmds)
        assertTrue("拖动中不能再发 move（只发 drag）", d1.moves().isEmpty())
        val d2 = e.frame(listOf(Triple(0, 600f, 900f)), 535L)   // 30ms 内节流
        assertTrue(d2.cmds.isEmpty())
        val d3 = e.frame(listOf(Triple(0, 620f, 920f)), 560L)
        assertTrue(d3.cmds.isNotEmpty() && d3.cmds.all { it.startsWith("drag ") })
        // 抬手：松开
        assertEquals(listOf(RemoteProtocol.CMD_DROP), e.end(600L).cmds)
    }

    @Test fun extraFingerDuringHoldDoesNotSwitchToScroll() {
        val e = engine()
        e.begin(400f, 800f, 0L, 10f)
        assertEquals(listOf(RemoteProtocol.CMD_PRESS), e.poll(460L).cmds)
        // 按住拖动的途中又落下第二指：应继续按住拖动，不能变成滚动 / 缩放
        val r = e.frame(listOf(Triple(0, 450f, 800f), Triple(1, 650f, 800f)), 520L)
        assertTrue(r.scrolls().isEmpty() && r.zooms().isEmpty())
        val r2 = e.frame(listOf(Triple(0, 450f, 840f), Triple(1, 650f, 840f)), 560L)
        assertTrue(r2.scrolls().isEmpty() && r2.zooms().isEmpty())
        // 第二指抬起，只剩第一指继续拖 → 仍是 drag
        val r3 = e.frame(listOf(Triple(0, 450f, 880f)), 600L)
        assertTrue("拖动中只能发 drag：${r3.cmds}", r3.cmds.all { it.startsWith("drag ") })
        assertEquals(listOf(RemoteProtocol.CMD_DROP), e.end(640L).cmds)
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
