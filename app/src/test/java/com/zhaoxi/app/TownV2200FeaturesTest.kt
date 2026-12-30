package com.zhaoxi.app

import com.zhaoxi.app.data.TaskItem
import com.zhaoxi.app.data.TaskType
import com.zhaoxi.app.town.ImmersiveSceneSpec
import com.zhaoxi.app.town.JiaoCupEngine
import com.zhaoxi.app.town.RingTossEngine
import com.zhaoxi.app.town.TownInteractGate
import com.zhaoxi.app.town.TownLifeConnect
import com.zhaoxi.app.ui.screens.TownMapSpec
import com.zhaoxi.app.ui.screens.TownScene
import com.zhaoxi.app.ui.screens.TownWorldGeometry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import kotlin.math.abs
import kotlin.random.Random

class TownV2200FeaturesTest {

    private fun readRel(paths: List<String>): String {
        for (p in paths) {
            val f = File(p)
            if (f.exists()) return f.readText(Charsets.UTF_8)
        }
        throw AssertionError("file not found among $paths")
    }

    @Test
    fun interactGateBlocksRapidTapsAndOverlappingShows() {
        val t0 = 1_000_000L
        val ok = TownInteractGate.evaluate("fountain", t0, 0L, 0L, 0L, 0L, "", 0L)
        assertTrue(ok.allow)
        // global debounce within 650ms
        assertFalse(TownInteractGate.evaluate("boat", t0 + 200, t0, 0L, 0L, 0L, "", 0L).allow)
        // same-spot debounce within 1400ms
        assertFalse(TownInteractGate.evaluate("fountain", t0 + 700, t0, t0, 0L, 0L, "", 0L).allow)
        // show in progress blocks cinema / travel hotspots
        val sKind = "TRAVEL"
        assertFalse(TownInteractGate.evaluate(TownLifeConnect.TRAVEL_HOTSPOT_ID, t0 + 3000, t0, 0L, 0L, 0L, sKind, t0).allow)
        assertTrue(TownInteractGate.isShowPlaying(sKind, t0, t0 + 15_999))
        assertFalse(TownInteractGate.isShowPlaying(sKind, t0, t0 + 16_000))
        // business cooldown enforced
        val bc = TownInteractGate.businessCooldownMs("party_ball")
        assertTrue(bc >= 60_000L)
        assertEquals("business_cooldown", TownInteractGate.evaluate("party_ball", t0 + 3000, t0, 0L, t0, bc, "", 0L).reason)
    }

    @Test
    fun jiaoCupEngineFairProbabilitiesCooldownAndDailyCap() {
        assertEquals(JiaoCupEngine.JiaoOutcome.SHENG, JiaoCupEngine.judge(true, false))
        assertEquals(JiaoCupEngine.JiaoOutcome.SHENG, JiaoCupEngine.judge(false, true))
        assertEquals(JiaoCupEngine.JiaoOutcome.XIAO, JiaoCupEngine.judge(true, true))
        assertEquals(JiaoCupEngine.JiaoOutcome.YIN, JiaoCupEngine.judge(false, false))

        val rng = Random(20261230)
        var sheng = 0; var xiao = 0; var yin = 0
        val n = 50_000
        repeat(n) {
            when (JiaoCupEngine.judge(rng.nextBoolean(), rng.nextBoolean())) {
                JiaoCupEngine.JiaoOutcome.SHENG -> sheng++
                JiaoCupEngine.JiaoOutcome.XIAO -> xiao++
                JiaoCupEngine.JiaoOutcome.YIN -> yin++
            }
        }
        assertTrue(abs(sheng.toDouble() / n - 0.5) < 0.015)
        assertTrue(abs(xiao.toDouble() / n - 0.25) < 0.015)
        assertTrue(abs(yin.toDouble() / n - 0.25) < 0.015)

        // cooldown & bonus cap via forced SHENG judge loop using seeded random until SHENG
        var lastCast = 0L
        var earned = 0
        var now = 10_000_000L
        repeat(10) {
            // advance past cooldown each iteration
            now += 20_000L
            val (res, newLast) = JiaoCupEngine.cast(now, lastCast, earned, rng)
            assertTrue(res.accepted)
            lastCast = newLast
            earned = res.dailyBonusAfter
            // immediate repeat is rejected by cooldown
            val (blocked, _) = JiaoCupEngine.cast(now + 500L, lastCast, earned, rng)
            assertFalse(blocked.accepted)
            assertTrue(blocked.remainingCooldownMs > 0)
        }
        assertTrue(earned <= JiaoCupEngine.DAILY_BONUS_CAP)
    }

    @Test
    fun ringTossEngineExactArcIdempotentFlightAndDailyCap() {
        val (x0, y0) = RingTossEngine.arcPoint(0f, 100f, 300f, 200f, 180f, 120f)
        assertEquals(100f, x0, 0.001f); assertEquals(300f, y0, 0.001f)
        val (x1, y1) = RingTossEngine.arcPoint(1f, 100f, 300f, 200f, 180f, 120f)
        assertEquals(200f, x1, 0.001f); assertEquals(180f, y1, 0.001f) // lands exactly on target, no fake drift

        var s = RingTossEngine.ThrowSession()
        val (s1, ok1) = s.beginThrow(); assertTrue(ok1); s = s1
        // double-tap while flying must NOT consume another ring
        val (sDup, okDup) = s.beginThrow()
        assertFalse(okDup)
        assertEquals(RingTossEngine.THROWS_PER_ROUND, sDup.throwsLeft)

        // non-overlapping hit intervals across all staggered prizes
        val sortedP = RingTossEngine.prizes.sortedBy { it.xFrac }
        for (i in 0 until sortedP.size - 1) {
            val a = sortedP[i]; val b = sortedP[i + 1]
            assertTrue("prize hit zones must not overlap", (b.xFrac - a.xFrac) > (a.radiusFrac + b.radiusFrac))
        }
        // exact hit on front-row pinwheel at its own staggered x
        val pinX = RingTossEngine.prizes.first { it.id == "pinwheel" }.xFrac
        val (s2, r2) = s.settleLanding(pinX, 0)
        assertNotNull(r2.prize)
        assertEquals("pinwheel", r2.prize!!.id)
        assertEquals(6, r2.coinsGiven)
        assertTrue("pinwheel" in s2.wonIds)
        assertFalse(s2.flying)
        assertEquals(RingTossEngine.THROWS_PER_ROUND - 1, s2.throwsLeft)

        // same position again in same round cannot re-win already-won prize (plant at 0.18 also not near 0.50)
        val (s3, r3) = s2.beginThrow().first.settleLanding(pinX, r2.coinsGiven)
        assertNull(r3.prize)
        assertEquals(0, r3.coinsGiven)
        assertEquals(RingTossEngine.THROWS_PER_ROUND - 2, s3.throwsLeft)

        // back-row prize at its own xFrac is also independently reachable
        val boxX = RingTossEngine.prizes.first { it.id == "music_box" }.xFrac
        val (_, rBox) = RingTossEngine.ThrowSession().beginThrow().first.settleLanding(boxX, 0)
        assertEquals("music_box", rBox.prize?.id)

        // daily cap test
        assertEquals(2, RingTossEngine.coinRewardCapped(RingTossEngine.prizes[3], 22)) // plant 5 -> capped at 24-22=2
        assertEquals(0, RingTossEngine.coinRewardCapped(RingTossEngine.prizes[3], 24))
        assertEquals(0, RingTossEngine.coinRewardCapped(null, 0))
    }

    @Test
    fun immersiveSceneSpecDetectsTrainFlightAndOtherLifeKinds() {
        fun task(title: String, type: TaskType = TaskType.TRIP, place: String = "") =
            TaskItem(id = title.hashCode().toString(), title = title, type = type, date = "2026-12-30", time = "09:00", place = place, note = "")

        assertEquals(ImmersiveSceneSpec.Kind.TRAIN, ImmersiveSceneSpec.transportKindOf(task("乘 G137 去南京", place = "南京南站")))
        assertEquals(ImmersiveSceneSpec.Kind.TRAIN, ImmersiveSceneSpec.transportKindOf(task("坐高铁去上海")))
        assertEquals(ImmersiveSceneSpec.Kind.FLIGHT, ImmersiveSceneSpec.transportKindOf(task("MU5101 航班出发", place = "禄口机场")))
        assertEquals(ImmersiveSceneSpec.Kind.FLIGHT, ImmersiveSceneSpec.transportKindOf(task("去机场坐飞机去成都")))
        assertEquals(ImmersiveSceneSpec.Kind.TRAIN, ImmersiveSceneSpec.transportKindOf(task("周末去旅行"))) // 默认高铁，支持手动切换
        assertEquals(ImmersiveSceneSpec.Kind.COACH, ImmersiveSceneSpec.switchTransport(ImmersiveSceneSpec.Kind.TRAIN, ImmersiveSceneSpec.Kind.COACH))

        val tasks = listOf(
            task("乘 MU233 飞机出差", TaskType.TRIP),
            task("晚上看《星际漫游》电影", TaskType.MOVIE),
            task("去听演唱会", TaskType.DATE),
            task("项目组周会", TaskType.MEETING),
            task("去医院复查", TaskType.MEDICAL),
            task("和家人聚餐", TaskType.MEAL),
            task("行前收拾行李（行前准备）", TaskType.TASK).copy(source = "travel_prep:x")
        )
        val entries = ImmersiveSceneSpec.entriesForToday(tasks, LocalDate.parse("2026-12-30"))
        assertTrue(entries.isNotEmpty())
        assertEquals(ImmersiveSceneSpec.Kind.FLIGHT, entries[0].kind)
        assertTrue(entries.any { it.kind == ImmersiveSceneSpec.Kind.CINEMA })
        assertTrue(entries.any { it.kind == ImmersiveSceneSpec.Kind.STAGE })
        assertTrue(entries.none { it.taskTitle.contains("行前收拾行李") })
        assertTrue(entries.map { it.id }.toSet().size == entries.size)
    }

    @Test
    fun noToriiOrShrineJapanCopyRemainsAndDepthAndGateGuardsPresent() {
        val tg = readRel(listOf("src/main/java/com/zhaoxi/app/ui/screens/TownGame.kt", "app/src/main/java/com/zhaoxi/app/ui/screens/TownGame.kt"))
        assertFalse("bird torii label in TownGame", tg.contains("鸟居"))
        assertFalse("old ring delay(30) recomposition loop", readRel(listOf("src/main/java/com/zhaoxi/app/ui/screens/TownWorldDialogs.kt", "app/src/main/java/com/zhaoxi/app/ui/screens/TownWorldDialogs.kt")).contains("delay(30)"))
        assertTrue(tg.contains("TownInteractGate.evaluate"))
        assertTrue(tg.contains("indoorItems.sortedBy { it.first }"))
        assertTrue(tg.contains("TownFestivalModels.drawGroundPropsSorted"))
        assertTrue(tg.contains("JiaoCupDialog"))
        assertTrue(tg.contains("ImmersiveSceneCard"))

        for (p in listOf(
            listOf("src/main/assets/online_town.js", "app/src/main/assets/online_town.js"),
            listOf("../docs/webapp/online_town.js", "docs/webapp/online_town.js"),
            listOf("../ios/Zhaoxi/Web/online_town.js", "ios/Zhaoxi/Web/online_town.js")
        )) {
            val js = readRel(p)
            assertFalse("鸟居 residue in $p", js.contains("鸟居"))
            assertFalse("神社 residue in $p", js.contains("神社"))
            assertTrue(js.contains("openJiaoCup"))
            assertTrue(js.contains("playImmersiveScene"))
            assertTrue(js.contains("SPOT_CD_MS"))
            assertTrue(js.contains("星愿坊"))
        }
        val ws = readRel(listOf("src/main/java/com/zhaoxi/app/world/WorldService.kt", "app/src/main/java/com/zhaoxi/app/world/WorldService.kt"))
        assertTrue(ws.contains("cachedBirthdaysAtMs") && ws.contains("cachedHostBriefAtMs"))

        // iOS web bundle and PWA web share the exact same app.js
        val appWeb = File("../docs/webapp/app.js").readBytes()
        val appIos = File("../ios/Zhaoxi/Web/app.js").readBytes()
        assertTrue(appWeb.contentEquals(appIos))
    }

    @Test
    fun crystalAltarHotspotWalkableAndNonOverlapping() {
        val h = TownMapSpec.hotspots.firstOrNull { it.id == "crystal_altar" }
        assertNotNull(h)
        h!!
        val p = TownWorldGeometry.approachPoint(h)
        assertTrue("approach point walkable: ($p)", TownWorldGeometry.walkable(TownScene.TOWN, p.x, p.y))
        val d2 = (h.x - p.x) * (h.x - p.x) + (h.y - p.y) * (h.y - p.y)
        assertTrue(d2 <= (h.radius + 12f) * (h.radius + 12f))
        for (o in TownMapSpec.hotspots) {
            if (o.id == h.id) continue
            val d = kotlin.math.hypot((o.x - h.x).toDouble(), (o.y - h.y).toDouble())
            assertTrue("crystal_altar overlaps ${o.id}: d=$d", d >= (o.radius + h.radius))
        }
        assertTrue(TownMapSpec.hotspots.first { it.id == "shrine" }.zh.contains("抛掷圣杯"))
    }
}
