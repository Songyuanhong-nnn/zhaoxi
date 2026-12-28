package com.zhaoxi.app

import com.zhaoxi.app.data.TownParty
import com.zhaoxi.app.data.TownTheme
import com.zhaoxi.app.town.FishQuality
import com.zhaoxi.app.town.FishingGame
import com.zhaoxi.app.town.TOWN_EAT
import com.zhaoxi.app.town.TOWN_ITEMS
import com.zhaoxi.app.town.TownAgents
import com.zhaoxi.app.town.TownMemoryStore
import com.zhaoxi.app.town.spotOf
import com.zhaoxi.app.ui.screens.MapRoadSpec
import com.zhaoxi.app.ui.screens.TownMapSpec
import com.zhaoxi.app.ui.screens.TownScene
import com.zhaoxi.app.ui.screens.TownWorldGeometry
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs

class V2142TownFishTest {
    private class MemStore : TownMemoryStore {
        private var data: String? = null
        override fun load(): String? = data
        override fun save(data: String) { this.data = data }
    }

    private fun overlap(a: MapRoadSpec, b: MapRoadSpec): Boolean =
        a.x < b.x + b.w && b.x < a.x + a.w && a.y < b.y + b.h && b.y < a.y + a.h

    // ---------------- 钓鱼品质区间与看漂提竿 ----------------

    @Test fun higherQualityHasNarrowerZone() {
        val widths = FishQuality.values().map { it.zoneWidth }
        assertEquals(listOf(36f, 27f, 19f, 12f), widths)
        for (i in 0 until widths.size - 1) assertTrue(widths[i] > widths[i + 1])
        val qs = FishQuality.values(); for (i in 0 until qs.size - 1) assertTrue(qs[i].biteWindowMs > qs[i + 1].biteWindowMs)
    }

    @Test fun zoneAlwaysInsideBarAndWidthMatchesQuality() {
        for (q in FishQuality.values()) {
            for (k in 0..50) {
                val z = FishingGame.zoneFor(q, FishingGame.zoneCenter(q, k / 50f))
                assertTrue(z.first >= 1.9f && z.second <= 98.1f)
                assertEquals(q.zoneWidth.toDouble(), (z.second - z.first).toDouble(), 0.01)
            }
        }
    }

    @Test fun markerSweepStaysWithinBarAndJudgementIsSingleTapTiming() {
        for (q in FishQuality.values()) {
            for (t in 0L until q.sweepCycleMs * 3 step 13) {
                val m = FishingGame.markerAt(t, q)
                assertTrue(m in 0f..100f)
            }
        }
        val z = FishingGame.zoneFor(FishQuality.RARE, 50f) // width 19 -> 40.5..59.5
        assertEquals(FishingGame.ReelOutcome.MISS, FishingGame.judgeReel(20f, z))
        assertEquals(FishingGame.ReelOutcome.MISS, FishingGame.judgeReel(80f, z))
        assertEquals(FishingGame.ReelOutcome.PERFECT, FishingGame.judgeReel(50f, z))
        assertEquals(FishingGame.ReelOutcome.HIT, FishingGame.judgeReel(42f, z))
        assertTrue(FishingGame.perfectBonusCoins(40) >= 1)
    }

    @Test fun speciesCatalogIsRichAcrossQualitiesAndHabitats() {
        assertTrue(FishingGame.SPECIES.size >= 16)
        assertEquals(FishingGame.SPECIES.size, FishingGame.SPECIES.map { it.itemId }.distinct().size)
        assertEquals("TOWN_ITEMS 不能出现重复 id", TOWN_ITEMS.size, TOWN_ITEMS.map { it.id }.distinct().size)
        FishQuality.values().forEach { q ->
            assertTrue(FishingGame.SPECIES.any { it.quality == q })
        }
        assertTrue(FishingGame.SPECIES.count { FishingGame.POND in it.habitats } >= 8)
        assertTrue(FishingGame.SPECIES.count { FishingGame.LAKE in it.habitats } >= 8)
        for (sp in FishingGame.SPECIES) {
            assertNotNull(TOWN_ITEMS.firstOrNull { it.id == sp.itemId })
            assertNotNull(TOWN_EAT[sp.itemId])
            assertTrue(TOWN_EAT[sp.itemId]!!.full > 0)
            assertTrue(sp.price > 0)
        }
        val avgByQ = FishQuality.values().map { q -> FishingGame.SPECIES.filter { it.quality == q }.map { it.price }.average() }
        for (i in 0 until avgByQ.size - 1) assertTrue(avgByQ[i] < avgByQ[i + 1])

        for (q in FishQuality.values()) {
            for (k in 0..20) {
                val sp = FishingGame.pickSpecies(q, FishingGame.POND, k / 21f)
                assertEquals(q, sp.quality)
                assertTrue(FishingGame.POND in sp.habitats || FishingGame.SPECIES.none { it.quality == q && FishingGame.POND in it.habitats })
            }
        }
    }

    @Test fun catchSellEatAndGiftFlowWorksWithBag() {
        val agents = TownAgents(MemStore())
        val now = System.currentTimeMillis()
        val g = agents.catchFish("fish_bass", now, 33)
        assertEquals("fish_bass", g.itemId)
        assertEquals(1, agents.bagCount("fish_bass"))
        val s = agents.sell("fish_bass", now)
        assertTrue(s.ok)
        assertEquals(18, s.coins)
        assertEquals(0, agents.bagCount("fish_bass"))

        agents.catchFish("fish_trout", now, 30)
        val eat = agents.eatItem("fish_trout")
        assertNotNull(eat)
        assertTrue(eat!!.full > 0)
        assertEquals(0, agents.bagCount("fish_trout"))

        agents.catchFish("fish_carp", now, 20)
        val beforeAff = agents.person("man")!!.affinity
        val reply = agents.give("man", "fish_carp", now)
        assertTrue(reply.zh.isNotBlank())
        assertTrue(agents.person("man")!!.affinity > beforeAff)
        assertEquals(0, agents.bagCount("fish_carp"))
    }

    // ---------------- 道路不穿建筑 / 障碍 / 农田 / 树干（修复「路穿过第四档」） ----------------

    @Test fun roadsNeverCrossBuildingsObstaclesPlotsOrTreeTrunks() {
        val buildings = TownWorldGeometry.allBuildingFootprints()
        // 第四档巧工阁在房屋列表内，单独断言其不被任何路穿过
        val gadgetShop = MapRoadSpec(244f - 22f, 112f - 44f, 44f, 44f)
        for (rd in TownMapSpec.roads) {
            val r = MapRoadSpec(rd.x, rd.y, rd.w, rd.h)
            assertFalse("道路 $r 穿过了第四档巧工阁", overlap(r, gadgetShop))
            buildings.forEach { b -> assertFalse("道路 $r 穿过建筑 $b", overlap(r, b)) }
            TownMapSpec.obstacles.forEach { o ->
                assertFalse("道路 $r 穿过障碍 $o", overlap(r, MapRoadSpec(o.x, o.y, o.w, o.h)))
            }
            TownMapSpec.plots.forEach { p ->
                assertFalse("道路 $r 穿过农田 ${p.i}", overlap(r, MapRoadSpec(p.x - 36f, p.y - 15f, 72f, 30f)))
            }
            TownMapSpec.trees.forEach { tr ->
                val trunk = MapRoadSpec(tr.x - 2.2f * tr.scale, tr.y - 1f, 4.4f * tr.scale, 12f * tr.scale)
                assertFalse("道路 $r 穿过树干 (${tr.x},${tr.y})", overlap(r, trunk))
            }
        }
    }

    // ---------------- 热区落脚点、NPC 站位与最近可走点（防穿模） ----------------

    @Test fun allHotspotApproachPointsAreWalkableAndWithinInteractRange() {
        val bad = mutableListOf<String>()
        val far = mutableListOf<String>()
        for (h in TownMapSpec.hotspots) {
            val p = TownWorldGeometry.approachPoint(h)
            if (!TownWorldGeometry.walkable(TownScene.TOWN, p.x, p.y)) bad.add("${h.id}->(${p.x},${p.y})")
            val d2 = (h.x - p.x) * (h.x - p.x) + (h.y - p.y) * (h.y - p.y)
            if (d2 > (h.radius + 12f) * (h.radius + 12f)) far.add("${h.id} dist=${d2}")
        }
        assertTrue("落脚点不可走：$bad", bad.isEmpty())
        assertTrue("落脚点超出互动半径：$far", far.isEmpty())
        for (q in TownMapSpec.quickJumps) {
            assertTrue("快速传送点不可走：${q.id}", TownWorldGeometry.walkable(TownScene.TOWN, q.x, q.y))
        }
    }

    @Test fun npcAnchorsAndSimulatedPositionsAreNeverOnWaterOrInsideBuildings() {
        val agents = TownAgents(MemStore())
        for (loc in listOf("workshop", "kiln", "weaving", "shop", "star", "library", "cafe", "canteen", "dorm", "plaza", "pond")) {
            for (idx in 0..7) {
                val p = agents.anchorOf(loc, idx)
                assertTrue("锚点 ($loc,$idx) 落在不可走区域 (${p.first},${p.second})", TownWorldGeometry.walkable(TownScene.TOWN, p.first, p.second))
            }
        }
        // 模拟一天多个整点居民生活走动后仍不在水里或建筑里
        val dayStart = java.time.LocalDate.of(2026, 12, 28).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        for (hour in listOf(8, 11, 14, 17, 20)) {
            var t = dayStart + hour * 3600_000L
            for (k in 0..20) {
                t += 250L
                agents.tick(t, 236f, 182f, false, false)
            }
            for (p in agents.people.filter { it.locId != "dorm" }) {
                assertTrue("${p.def.zh} 在 ${hour} 点穿模站进了水/建筑 (${p.x},${p.y})", TownWorldGeometry.walkable(TownScene.TOWN, p.x, p.y))
            }
        }
    }

    @Test fun nearestWalkableRescuesWaterAndBuildingTargets() {
        val targets = listOf(
            72f to 193f, 1045f to 355f, 256f to 187f, 244f to 88f, 84f to 270f, 318f to 270f, 745f to 660f
        )
        for ((x, y) in targets) {
            val p = TownWorldGeometry.nearestWalkable(TownScene.TOWN, x, y)
            assertTrue("($x,$y) 修正后仍不可走 (${p.x},${p.y})", TownWorldGeometry.walkable(TownScene.TOWN, p.x, p.y))
        }
    }

    // ---------------- 对比色与节日装饰完整性 ----------------

    private fun blend(bg: Long, over: Long): Long {
        val a = ((bg shr 24) and 0xFF) / 255.0
        val r = (((bg shr 16) and 0xFF) * a + ((over shr 16) and 0xFF) * (1 - a)).toLong()
        val g = (((bg shr 8) and 0xFF) * a + ((over shr 8) and 0xFF) * (1 - a)).toLong()
        val b = (((bg and 0xFF)) * a + ((over and 0xFF)) * (1 - a)).toLong()
        return (0xFFL shl 24) or (r shl 16) or (g shl 8) or b
    }

    @Test fun labelAndBadgeContrastMeetsWcag45() {
        val grounds = listOf(0xFF86C365L, 0xFFE6D3A3L, 0xFFDCCFA8L, 0xFF58B7DAL, 0xFF203828L)
        for (g in grounds) {
            val bg = blend(TownParty.LABEL_BG, g)
            val ratio = TownParty.contrastRatio(TownParty.LABEL_FG, bg)
            assertTrue("地图标签对比度 $ratio 不足 4.5（底色 $g）", ratio >= 4.5)
        }
        assertTrue(TownParty.contrastRatio(TownParty.LIGHT_LABEL_FG, TownParty.LIGHT_LABEL_BG) >= 4.5)
        assertTrue(TownParty.contrastRatio(TownParty.SIGN_LIT_FG, TownParty.SIGN_BG) >= 4.5)
        assertTrue(TownParty.contrastRatio(TownParty.SIGN_LOCKED_FG, TownParty.SIGN_BG) >= 4.5)
        for (q in FishQuality.values()) {
            assertTrue("品质徽章 ${q.zh} 对比度不足", TownParty.contrastRatio(q.badgeFg, q.badgeBg) >= 4.5)
        }
        assertTrue(abs(TownParty.contrastRatio(0xFFFFFFFFL, 0xFF14231DL) - 15.0) < 2.0)
    }

    @Test fun everyFestivalHasDecorAndBlessings() {
        TownTheme.values().filter { it != TownTheme.NONE }.forEach { th ->
            assertTrue(TownParty.hasFestivalDecor(th))
            assertNotNull(TownParty.festivalBlessing(th))
            assertNotNull(TownParty.festivalGreetingTag(th))
            assertTrue(TownParty.labelShort(th).isNotBlank())
        }
    }
}
