package com.zhaoxi.app

import com.zhaoxi.app.data.AppData
import com.zhaoxi.app.data.FocusProgress
import com.zhaoxi.app.data.TaskStore
import com.zhaoxi.app.focus.AttentionResonance
import com.zhaoxi.app.focus.FocusEngine
import com.zhaoxi.app.focus.FocusPurity
import com.zhaoxi.app.focus.ResonancePhase
import com.zhaoxi.app.focus.SpectrumShard
import com.zhaoxi.app.transfer.NearbyProtocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs

class FocusResonanceOriginalityTest {

    private fun readSrc(rel: String): String {
        val f1 = File("src/main/$rel")
        if (f1.exists()) return f1.readText(Charsets.UTF_8)
        val f2 = File("app/src/main/$rel")
        return f2.readText(Charsets.UTF_8)
    }

    @Test
    fun resonancePhasesAndBreathCycleBoundaries() {
        assertEquals(ResonancePhase.TUNING, AttentionResonance.phaseFor(0, 1500))
        assertEquals(ResonancePhase.TUNING, AttentionResonance.phaseFor(179, 1500))
        assertEquals(ResonancePhase.RESONANCE, AttentionResonance.phaseFor(180, 1500))
        assertEquals(ResonancePhase.RESONANCE, AttentionResonance.phaseFor(1274, 1500))
        assertEquals(ResonancePhase.INTEGRATION, AttentionResonance.phaseFor(1275, 1500))
        assertEquals(ResonancePhase.INTEGRATION, AttentionResonance.phaseFor(1500, 1500))
        assertEquals(ResonancePhase.INTEGRATION, AttentionResonance.phaseFor(0, 0))

        assertEquals("吸气", AttentionResonance.breathCue(0).stageZh)
        assertEquals("屏息", AttentionResonance.breathCue(4).stageZh)
        assertEquals("呼气", AttentionResonance.breathCue(8).stageZh)
        assertEquals(AttentionResonance.breathCue(1).scale, AttentionResonance.breathCue(13).scale, 0.0001f)
    }

    @Test
    fun flowScoreRewardsPurityCompletionAndCapsSelfReturnFarming() {
        assertEquals(0, AttentionResonance.computeFlowScore(25, 25, FocusPurity.DEEP, 0, abandoned = true))
        assertEquals(0, AttentionResonance.computeFlowScore(0, 25, FocusPurity.DEEP, 0))

        val sStruggle = AttentionResonance.computeFlowScore(25, 25, FocusPurity.STRUGGLE, 0)
        val sSteady = AttentionResonance.computeFlowScore(25, 25, FocusPurity.STEADY, 0)
        val sDeep = AttentionResonance.computeFlowScore(25, 25, FocusPurity.DEEP, 0)
        assertTrue(sDeep > sSteady && sSteady > sStruggle)

        val half = AttentionResonance.computeFlowScore(12, 25, FocusPurity.DEEP, 0)
        assertTrue(sDeep > half)

        val withReturns = AttentionResonance.computeFlowScore(25, 25, FocusPurity.STEADY, 3)
        assertTrue(withReturns > sSteady)
        assertEquals(
            AttentionResonance.computeFlowScore(25, 25, FocusPurity.STEADY, 4),
            AttentionResonance.computeFlowScore(25, 25, FocusPurity.STEADY, 40)
        )
        val withExitPenalty = AttentionResonance.computeFlowScore(25, 25, FocusPurity.STEADY, 0, unresolvedExits = 2)
        assertTrue(withExitPenalty < sSteady)
        assertTrue(sDeep in 1..100)
    }

    @Test
    fun shardsAreDeterministicDataDrivenAndPersistRoundTrip() {
        val epoch = 1_767_000_000_000L
        val a = AttentionResonance.buildShard(
            sessionId = 111L, epochMs = epoch, minutes = 25, plannedMinutes = 25,
            purity = FocusPurity.DEEP, selfReturns = 2, anchor = "推完公式 3-7", outcome = "完成推导", notes = listOf("回邮件")
        )!!
        val aAgain = AttentionResonance.buildShard(
            sessionId = 111L, epochMs = epoch, minutes = 25, plannedMinutes = 25,
            purity = FocusPurity.DEEP, selfReturns = 2, anchor = "推完公式 3-7", outcome = "完成推导", notes = listOf("回邮件")
        )!!
        assertEquals(a.encode(), aAgain.encode())
        assertEquals(a, SpectrumShard.decode(a.encode()))

        val b = AttentionResonance.buildShard(
            sessionId = 112L, epochMs = epoch, minutes = 25, plannedMinutes = 25,
            purity = FocusPurity.STRUGGLE, selfReturns = 0, anchor = "推完公式 3-7", outcome = "", notes = emptyList()
        )!!
        assertNotEquals(a.facets, b.facets)
        // v2.28.2 用户要求：晶石颜色严格按对应时长染色，纯度只影响切面等维度不改变时长色
        assertEquals(AttentionResonance.crystalHueForMinutes(25), a.hue, 0.001f)
        assertEquals(a.hue, b.hue, 0.001f)

        assertNull(AttentionResonance.buildShard(113L, epoch, 0, 25, FocusPurity.DEEP, 0, 0, "空", "", emptyList()))

        val data = AppData(focus = FocusProgress(shards = listOf(a.encode(), b.encode())))
        val restored = TaskStore.decode(TaskStore.encode(data))
        assertEquals(listOf(a.encode(), b.encode()), restored.focus.shards)
        assertEquals(2, SpectrumShard.decodeList(restored.focus.shards).size)

        assertEquals("回消息", AttentionResonance.sanitizeNoteTitle("我想 回消息。"))
    }

    @Test
    fun focusEngineSelfReturnAndAbandonSummaryLifecycle() {
        FocusEngine.reset()
        FocusEngine.start(25, false, "实验报告", "写完结果段落")
        try {
            assertTrue(FocusEngine.running)
            assertEquals("写完结果段落", FocusEngine.anchor)
            assertEquals(0, FocusEngine.selfReturns)
            FocusEngine.recordDistraction("想查快递")
            FocusEngine.markSelfReturn()
            assertEquals(2, FocusEngine.selfReturns)
            assertEquals(listOf("想查快递"), FocusEngine.distractions)
            // 不足 1 分钟不允许提前收尾结算
            assertFalse(FocusEngine.finishEarly())
            assertTrue(FocusEngine.running)

            FocusEngine.abandon()
            assertFalse(FocusEngine.running)
            val sum = FocusEngine.lastSession
            assertNotNull(sum)
            assertTrue(sum!!.abandoned)
            assertEquals(2, sum.selfReturns)
            assertEquals(listOf("想查快递"), sum.distractions)
            assertEquals("写完结果段落", sum.anchor)
            // consumeResult 不会把 lastSession 吃掉，晶片结算卡仍能读到杂念
            assertTrue(FocusEngine.consumeResult()?.abandoned == true)
            assertNotNull(FocusEngine.lastSession)
        } finally {
            FocusEngine.consumeResult()
            FocusEngine.clearLastSession()
            FocusEngine.reset()
        }
    }

    @Test
    fun selfOwnedProtocolConstantsAndZeroThirdPartyCopyInSoftwareText() {
        assertEquals("/api/zxlink/v1", NearbyProtocol.API)
        assertEquals(48731, NearbyProtocol.DEFAULT_PORT)
        assertEquals(48731, NearbyProtocol.MULTICAST_PORT)
        assertEquals("239.255.73.91", NearbyProtocol.MULTICAST_GROUP)
        assertEquals("1.0", NearbyProtocol.PROTOCOL_VERSION)

        val files = listOf(
            "java/com/zhaoxi/app/transfer/NearbyProtocol.kt",
            "java/com/zhaoxi/app/transfer/NearbyCore.kt",
            "java/com/zhaoxi/app/ui/screens/NearbyShareScreen.kt",
            "java/com/zhaoxi/app/ui/screens/ProfileScreen.kt",
            "java/com/zhaoxi/app/ui/screens/WhiteNoiseDialog.kt",
            "AndroidManifest.xml"
        )
        for (rel in files) {
            val txt = readSrc(rel)
            assertFalse("LocalSend residue in $rel", txt.contains("localsend", ignoreCase = true))
        }
        assertFalse("Freesound brand text residue", readSrc("java/com/zhaoxi/app/ui/screens/WhiteNoiseDialog.kt").contains("Freesound"))
        assertFalse("Profile log Freesound residue", readSrc("java/com/zhaoxi/app/ui/screens/ProfileScreen.kt").contains("Freesound"))
        assertFalse("Forest stream label", readSrc("java/com/zhaoxi/app/focus/NoiseDsp.kt").contains("Forest stream"))

        val rhythm = readSrc("java/com/zhaoxi/app/ui/screens/RhythmScreen.kt")
        assertTrue(rhythm.contains("TownFocusFusionPanel("))
        assertTrue(rhythm.contains("mutableStateOf(\"town\")"))
        val ov = readSrc("java/com/zhaoxi/app/focus/FocusOverlay.kt")
        assertTrue(ov.contains("FocusEngine.recordDistraction"))
    }
}
