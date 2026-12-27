package com.zhaoxi.app

import com.zhaoxi.app.remote.RemoteProtocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** v2.7.7：手机远控 · 多指触控板手势 + 回执错误码 + 滚动向量。 */
class V277RemoteGestureTest {

    @Test fun newCommandsParse() {
        assertEquals(RemoteProtocol.CMD_RIGHT to emptyList<String>(), RemoteProtocol.parseCommand("right"))
        assertEquals(RemoteProtocol.CMD_NOTIF to emptyList<String>(), RemoteProtocol.parseCommand("notif"))
        assertEquals(RemoteProtocol.CMD_PRESS to emptyList<String>(), RemoteProtocol.parseCommand("press"))
        assertEquals(RemoteProtocol.CMD_DROP to emptyList<String>(), RemoteProtocol.parseCommand("drop"))
        assertEquals("drag" to listOf("0.600", "0.563"), RemoteProtocol.parseCommand("drag 0.600 0.563"))
        assertNull(RemoteProtocol.parseCommand("drag 0.1"))
        assertNull(RemoteProtocol.parseCommand("drag x y"))
        assertEquals("scroll" to listOf("0.080", "-0.120"), RemoteProtocol.parseCommand("scroll 0.080 -0.120"))
        assertEquals("zoom" to listOf("in"), RemoteProtocol.parseCommand("zoom in"))
        assertEquals("zoom" to listOf("out"), RemoteProtocol.parseCommand("zoom out"))
        assertEquals("zoom" to listOf("IN"), RemoteProtocol.parseCommand("  zoom   IN "))
        assertNull("zoom 参数只能是 in / out", RemoteProtocol.parseCommand("zoom sideways"))
        assertNull(RemoteProtocol.parseCommand("scroll 0.1"))
        assertNull(RemoteProtocol.parseCommand("scroll a b"))
    }

    @Test fun ackErrorCodes() {
        assertEquals("", RemoteProtocol.errCode("OK"))
        assertEquals("", RemoteProtocol.errCode("OK PONG"))
        assertEquals("LOCKED", RemoteProtocol.errCode("ERR LOCKED"))
        assertEquals("NO_ACCESSIBILITY", RemoteProtocol.errCode("ERR NO_ACCESSIBILITY"))
        assertEquals("CANCELLED", RemoteProtocol.errCode("ERR CANCELLED"))
        assertEquals("GESTURE", RemoteProtocol.errCode("ERR GESTURE"))
        assertEquals("", RemoteProtocol.errCode("something"))
    }

    @Test fun scrollVectorClampsLengthKeepsDirection() {
        // 过小不滑
        assertNull(RemoteProtocol.scrollVector(0f, 0f))
        assertNull(RemoteProtocol.scrollVector(0.002f, 0.002f))
        assertNull(RemoteProtocol.scrollVector(Float.NaN, 0.1f))
        // 太小 → 补到最小长度 0.06，方向不变
        val (sx, sy) = RemoteProtocol.scrollVector(0.01f, 0f)!!
        assertEquals(0.06f, sx, 0.0005f)
        assertEquals(0f, sy, 0.0005f)
        // 太大 → 钳到 0.30，方向保持（3-4-5 比例）
        val (lx, ly) = RemoteProtocol.scrollVector(0.9f, 1.2f)!!
        assertEquals(0.30f, kotlin.math.sqrt(lx * lx + ly * ly), 0.001f)
        assertEquals(0.75f, lx / ly, 0.001f)
        // 正常范围内原样返回
        val (nx, ny) = RemoteProtocol.scrollVector(0.1f, -0.1f)!!
        assertEquals(0.1f, nx, 0.0001f)
        assertEquals(-0.1f, ny, 0.0001f)
    }

    @Test fun threeFingerActions() {
        assertEquals("轻点 = 多任务", RemoteProtocol.CMD_RECENTS, RemoteProtocol.threeFingerAction(0.01f, 0.02f))
        assertEquals("上滑 = 多任务", RemoteProtocol.CMD_RECENTS, RemoteProtocol.threeFingerAction(0.01f, -0.2f))
        assertEquals("下滑 = 桌面", RemoteProtocol.CMD_HOME, RemoteProtocol.threeFingerAction(-0.02f, 0.25f))
        assertEquals("左滑 = 返回", RemoteProtocol.CMD_BACK, RemoteProtocol.threeFingerAction(-0.3f, 0.05f))
        assertEquals("右滑 = 通知栏", RemoteProtocol.CMD_NOTIF, RemoteProtocol.threeFingerAction(0.3f, -0.04f))
        // 斜向按主轴判定
        assertEquals(RemoteProtocol.CMD_NOTIF, RemoteProtocol.threeFingerAction(0.3f, 0.1f))
        assertEquals(RemoteProtocol.CMD_HOME, RemoteProtocol.threeFingerAction(0.1f, 0.3f))
    }

    @Test fun commandFormatting() {
        assertEquals("scroll 0.100 -0.200", RemoteProtocol.scrollCmd(0.1f, -0.2f))
        assertEquals("scroll 0.300 0.300", RemoteProtocol.scrollCmd(5f, 5f))
        assertEquals("scroll -0.300 -0.300", RemoteProtocol.scrollCmd(-9f, -9f))
        assertEquals("drag 0.600 0.563", RemoteProtocol.dragCmd(0.6f, 0.5625f))
        assertEquals("drag 1.000 0.000", RemoteProtocol.dragCmd(3f, -2f))
        assertEquals("zoom in", RemoteProtocol.zoomCmd(true))
        assertEquals("zoom out", RemoteProtocol.zoomCmd(false))
        assertTrue(RemoteProtocol.scrollCmd(0.1f, 0.1f).startsWith("scroll "))
    }
}
