package com.zhaoxi.app

import com.zhaoxi.app.town.TownMotionPace
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * v2.15.1：小镇环境机械/摇摆动画节拍压慢测试。
 * 目标：风车、飞椅、旋转木马、摩天轮、纸风车转速与装饰摇摆频率放缓到与 NPC 舒缓步行节奏协调，
 * 不再出现“背景转得飞快、行人慢慢走”的强烈反差；同时不改动用户主动交互的反馈动作。
 */
class V2151TownMotionTest {

    @Test
    fun mechanicalRotationPeriodsAreCalmAndMatchRealWorldOrder() {
        // 风车约 24.2 秒一圈（原 5.7 秒）
        val windmillT = TownMotionPace.periodSeconds(TownMotionPace.WINDMILL_RAD_PER_SEC)
        assertTrue("windmill period should be >=20s, got $windmillT", windmillT in 20f..30f)

        // 旋转飞椅约 22.4 秒一圈（原 5.0 秒）
        val swingRideT = TownMotionPace.periodSeconds(TownMotionPace.SWING_RIDE_RAD_PER_SEC)
        assertTrue("swing ride period should be >=20s, got $swingRideT", swingRideT in 20f..30f)

        // 旋转木马约 28.6 秒一圈（原 7.4 秒），且马匹起伏周期 >=4 秒
        val carouselT = TownMotionPace.periodSeconds(TownMotionPace.CAROUSEL_RAD_PER_SEC)
        assertTrue("carousel period should be >=25s, got $carouselT", carouselT in 25f..35f)
        val horseBobT = TownMotionPace.periodSeconds(TownMotionPace.CAROUSEL_BOB_RAD_PER_SEC)
        assertTrue("carousel horse bob period should be >=4s, got $horseBobT", horseBobT >= 4f)

        // 摩天轮约 84 秒一圈（原 15 秒）
        val ferrisT = TownMotionPace.periodSeconds(TownMotionPace.FERRIS_RAD_PER_SEC)
        assertTrue("ferris wheel period should be >=70s, got $ferrisT", ferrisT >= 70f)

        // 六一纸风车约 6.6 秒一圈（原 1.05 秒）
        val pinwheelT = TownMotionPace.periodSeconds(TownMotionPace.PINWHEEL_RAD_PER_SEC)
        assertTrue("pinwheel period should be >=5.5s, got $pinwheelT", pinwheelT >= 5.5f)
    }

    @Test
    fun swayAndFlickerFrequenciesAreSoftened() {
        val gentleT = TownMotionPace.periodSeconds(TownMotionPace.GENTLE_SWAY_RAD_PER_SEC)
        val lanternT = TownMotionPace.periodSeconds(TownMotionPace.LANTERN_SWAY_RAD_PER_SEC)
        assertTrue("gentle sway period >=5.5s, got $gentleT", gentleT >= 5.5f)
        assertTrue("lantern sway period >=6s, got $lanternT", lanternT >= 6f)
        assertTrue("fountain frequency <=2 rad/s", TownMotionPace.FOUNTAIN_RAD_PER_SEC <= 2f)
        assertTrue("flame breath frequency <=3 rad/s (no strobe)", TownMotionPace.FLAME_BREATH_RAD_PER_SEC <= 3f)
    }

    @Test
    fun npcWalkSpeedUnchangedAndModelsUseSharedPaceConstants() {
        // NPC 步行速度维持原值 42 px/s 不变
        val agentsSrc = File("src/main/java/com/zhaoxi/app/town/TownAgents.kt").readText(Charsets.UTF_8)
        assertTrue(agentsSrc.contains("const val SPEED = 42f"))

        val tg = File("src/main/java/com/zhaoxi/app/ui/screens/TownGame.kt").readText(Charsets.UTF_8)
        assertTrue(tg.contains("val a2 = t * TownMotionPace.WINDMILL_RAD_PER_SEC + k * 1.57f"))
        assertTrue(tg.contains("val a = t * TownMotionPace.PINWHEEL_RAD_PER_SEC"))
        assertFalse(tg.contains("val a2 = t * 1.1f + k * 1.57f"))
        assertFalse(tg.contains("val a = t * 6f + k * 1.57f + i"))

        val nm = File("src/main/java/com/zhaoxi/app/ui/screens/TownNewModels.kt").readText(Charsets.UTF_8)
        assertTrue(nm.contains("val rot = t * TownMotionPace.SWING_RIDE_RAD_PER_SEC"))
        assertTrue(nm.contains("val rot = t * TownMotionPace.CAROUSEL_RAD_PER_SEC"))
        assertTrue(nm.contains("val rot = t * TownMotionPace.FERRIS_RAD_PER_SEC"))
        assertFalse(nm.contains("val rot = t * 1.25f"))
        assertFalse(nm.contains("val rot = t * 0.85f"))
        // 飞椅按原始座位号绑定锚点与颜色的防跳位修复仍然保留
        assertTrue(nm.contains("listOf(sx2, sin(a), sy2, k.toFloat())"))
        assertEquals(0.28f, TownMotionPace.SWING_RIDE_RAD_PER_SEC, 1e-5f)
    }
}
