package com.zhaoxi.app

import com.zhaoxi.app.data.astro.AstroCatalog
import com.zhaoxi.app.rocket.RocketFlightLogic
import com.zhaoxi.app.rocket.RocketModelViewLogic
import com.zhaoxi.app.rocket.StarshipTextureCatalog
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class V2290RocketModelTest {

    @Test
    fun boosterPositionsNeverOverlapEachOtherAcrossAllConfigs() {
        for (bCount in listOf(0, 2, 4, 6)) {
            for ((w, h) in listOf(100f to 200f, 160f to 300f, 220f to 420f, 300f to 800f)) {
                val plan = RocketModelViewLogic.planStack(w, h, hullSrcAspect = 0.228f, boosterSrcAspect = 0.144f, boosterCount = bCount)
                assertTrue(plan.totalW <= w + 0.5f)
                assertTrue(plan.coreH <= h + 0.5f)
                val bs = plan.boosters.sortedBy { it.centerOffsetX }
                for (i in 0 until bs.size) {
                    for (j in i + 1 until bs.size) {
                        val a = bs[i]; val b = bs[j]
                        val gapX = kotlin.math.abs(a.centerOffsetX - b.centerOffsetX) - (a.w + b.w) / 2f
                        if (gapX < 0f) {
                            // vertical separation check if any
                            val gapY = kotlin.math.abs(a.centerOffsetY - b.centerOffsetY) - (a.h + b.h) / 2f
                            assertTrue("助推器重叠 config=$bCount ($a) ($b)", gapY >= 0f)
                        }
                    }
                    assertTrue(kotlin.math.abs(bs[i].centerOffsetX) + bs[i].w / 2f <= plan.totalW / 2f + 0.5f)
                }
            }
        }
    }

    @Test
    fun alphaBoundsCropTransparentMarginsAccurately() {
        val box = RocketModelViewLogic.computeAlphaBounds(10, 10) { x, y -> if (x in 3..6 && y in 2..8) 255 else 0 }
        assertEquals(RocketModelViewLogic.SrcBox(3, 2, 4, 7), box)
    }

    @Test
    fun allFourRocketTexturesAndCatalogMappingsExistOnDisk() {
        assertEquals(4, AstroCatalog.rocketModels.size)
        for (m in AstroCatalog.rocketModels) {
            val p = "src/main/assets/" + StarshipTextureCatalog.rocketHull(m.id)
            val f = File(p)
            assertTrue("缺少火箭贴图 $p", f.exists() && f.length() > 2000L)
            for (b in AstroCatalog.boosterOptions) {
                val bp = "src/main/assets/" + StarshipTextureCatalog.boosterUnitForModel(b.applyTo(m))
                assertTrue("缺少助推贴图 $bp", File(bp).exists())
            }
        }
    }

    @Test
    fun ignitionCalloutsAreDirectNumbersAndFreeTrialBypassRulesPresentInSource() {
        val cs = RocketFlightLogic.ignitionCallouts
        assertEquals(11, cs.size)
        assertEquals(0L, RocketFlightLogic.IGNITION_COUNT_START_MS)
        assertTrue(cs.first().startMs == 0L && cs[0].countdownValue == 10)
        assertTrue(cs.last().isIgnite && cs.last().lineZh == "点火！")
        assertTrue(RocketFlightLogic.SAFETY_STEP_MS <= 700L)

        fun src(rel: String) = File("src/main/java/com/zhaoxi/app/$rel").readText(Charsets.UTF_8).replace("\r\n", "\n")
        val panel = src("ui/screens/StarshipFocusPanel.kt")
        assertTrue(panel.contains("if (freeTrialMode) stage = \"cabin\" else showStartRuleDialog = true"))
        assertFalse("免费体验不得再跳过断网自检", panel.contains("跳过自检 · 直接点火"))
        assertTrue("起飞后固定舱内视角", panel.contains("externalView = false") && !panel.contains("舱外跟拍"))
        assertTrue("免费体验也纳入飞行中网络违规追踪", !panel.contains("if (!freeTrialMode) {\n                    env = StarshipEnvMonitor.read(ctx)"))
        assertTrue(panel.contains("tracker.update(env"))
        val safety = src("ui/screens/StarshipSafetyAnimView.kt")
        assertTrue(safety.contains("点一下立即完成"))
        val pre = src("ui/screens/StarshipPreFlightViews.kt")
        assertTrue(pre.contains("🚀 星舰航程") && pre.contains("免费体验") && pre.contains("drawFullRocketStack("))
        assertFalse("旧的大免费体验长卡片已合并移除，不再出现大卡长文案", pre.contains("FORMAL_RIDE_CONDITIONS_ZH"))
    }
}
