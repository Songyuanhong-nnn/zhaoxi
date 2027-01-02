package com.zhaoxi.app

import com.zhaoxi.app.data.astro.AstroCatalog
import com.zhaoxi.app.data.astro.StarMapMath
import com.zhaoxi.app.rocket.RocketFlightLogic
import com.zhaoxi.app.world.PeerMotionSmoother
import com.zhaoxi.app.world.TownDiscovery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sqrt

/** v2.23.0：星舰航程强制专注（天文/流程/守卫）+ 小镇局域网互传与帧级平滑修复。 */
class V2230StarshipAndLanTest {

    private fun readSource(rel: String): String {
        val candidates = listOf(File(rel), File("app/$rel"), File("../$rel"))
        return candidates.firstOrNull { it.exists() }!!.readText(Charsets.UTF_8)
    }

    // ---------------- 联机平滑与发现 ----------------

    @Test
    fun peerSmootherIsFrameRateIndependentAndStopsCleanly() {
        val start = PeerMotionSmoother.Pose(0f, 0f)
        val target = PeerMotionSmoother.Pose(100f, 0f)
        var a = start
        var b = start
        repeat(30) { a = PeerMotionSmoother.smooth(a, target, 1f / 60f) } // 0.5s at 60fps
        repeat(15) { b = PeerMotionSmoother.smooth(b, target, 1f / 30f) } // 0.5s at 30fps
        assertTrue("60fps 与 30fps 在相同真实时间后位置应接近", abs(a.x - b.x) < 2.0f)
        assertTrue("插值必须朝目标推进且不超调", a.x > 20f && a.x < 100f)

        // 持续推 2 秒后收敛到 1px 以内
        var c = start
        repeat(125) { c = PeerMotionSmoother.smooth(c, target, 0.016f) }
        assertTrue(abs(c.x - target.x) < 1f)
    }

    @Test
    fun peerSmootherSnapsTeleportAndPrunesLeftPeers() {
        val far = PeerMotionSmoother.smooth(PeerMotionSmoother.Pose(0f, 0f), PeerMotionSmoother.Pose(800f, 0f), 0.016f)
        assertEquals(800f, far.x, 0.01f)
        val map = hashMapOf("stay" to PeerMotionSmoother.Pose(0f, 0f), "left" to PeerMotionSmoother.Pose(10f, 10f))
        PeerMotionSmoother.advance(map, mapOf("stay" to PeerMotionSmoother.Pose(10f, 0f), "new" to PeerMotionSmoother.Pose(50f, 60f)), 0.016f)
        assertFalse(map.containsKey("left"))
        assertEquals(50f, map["new"]!!.x, 0.01f)
    }

    @Test
    fun lanSecurityConfigAllowsPrivateCleartextAndDiscoveryCoversPorts() {
        val nsc = readSource("src/main/res/xml/network_security_config.xml")
        assertTrue(nsc.contains("cleartextTrafficPermitted=\"true\""))
        assertFalse("不应再配置只放行少数域名的 domain 白名单", nsc.contains("<domain"))

        val beacon = TownDiscovery.beaconPayload(8767, "小米服主")
        val parsed = TownDiscovery.parseBeacon(beacon)
        assertNotNull(parsed)
        assertEquals(8767, parsed!!.first)
        assertEquals("小米服主", parsed.second)
        assertNull(TownDiscovery.parseBeacon("{\"magic\":\"other-app\",\"port\":8765}"))
        assertNull(TownDiscovery.parseBeacon("{\"magic\":\"zx-town-beacon/1\",\"port\":80}"))

        val cands = TownDiscovery.httpCandidates(listOf("192.168.1"), ports = 8765..8775, excludeIps = setOf("192.168.1.10"))
        assertTrue(cands.contains("192.168.1.21" to 8767))
        assertFalse(cands.any { it.first == "192.168.1.10" })
    }

    @Test
    fun lanWiringUsesBeaconFloatCoordsFrameLerpAndHonestErrors() {
        val ws = readSource("src/main/java/com/zhaoxi/app/world/WorldService.kt")
        assertTrue(ws.contains("TownDiscovery.startBeacon(port)"))
        assertTrue(ws.contains("TownDiscovery.stopBeacon()"))
        assertTrue(ws.contains("TownDiscovery.scanCandidates"))
        assertTrue(ws.contains("\"%.1f\", x"))

        val tg = readSource("src/main/java/com/zhaoxi/app/ui/screens/TownGame.kt")
        assertTrue(tg.contains("PeerMotionSmoother.advance(state.peerLerp, targets, dt)"))
        assertTrue(tg.contains("peers = drawnPeers"))
        assertFalse("不得在 Compose 组合阶段只做单次 0.2 lerp", tg.contains("cur.x + (pr.x - cur.x) * 0.2f"))

        val rs = readSource("src/main/java/com/zhaoxi/app/ui/screens/RhythmScreen.kt")
        assertTrue(rs.contains("delay(if (effMode == \"cloud\") 900L else 420L)"))
        assertTrue(rs.contains("if (failStreak < 6 && peers.isNotEmpty())"))
        assertTrue(rs.contains("StarshipFocusPanel("))
        assertTrue(rs.contains("\"rocket\" to \"🚀 星舰\""))
    }

    // ---------------- 天文数据与坐标真实性 ----------------

    @Test
    fun keplerSolverProducesRealisticPerihelionAndAphelion() {
        // 1 月初地球近日点距离 < 0.987 AU，7 月初远日点 > 1.012 AU（真实天文事实）
        val jan = AstroCatalog.planetHeliocentricAu("earth", LocalDate.of(2026, 1, 3)).norm()
        val jul = AstroCatalog.planetHeliocentricAu("earth", LocalDate.of(2026, 7, 4)).norm()
        assertTrue("earth Jan distance=$jan should be < 0.987", jan < 0.987)
        assertTrue("earth Jul distance=$jul should be > 1.012", jul > 1.012)

        for (key in listOf("mercury", "venus", "earth", "mars", "jupiter", "saturn", "uranus", "neptune")) {
            val el = AstroCatalog.planetElements[key]!!
            val r = AstroCatalog.planetHeliocentricAu(key, LocalDate.of(2026, 12, 31)).norm()
            assertTrue("$key radius $r near a=${el.a0}", r > el.a0 * (1 - el.e0) * 0.98 && r < el.a0 * (1 + el.e0) * 1.02)
        }
    }

    @Test
    fun galacticMatrixPlacesSgrAAtGalacticCenterAndCompassDistancesAreReal() {
        val sgra = AstroCatalog.nearbyStars.first { it.id == "sgr_a" }
        val relToSun = AstroCatalog.equatorialToGalacticFromSun(sgra.raHours, sgra.decDeg, sgra.distLy)
        assertEquals(sgra.distLy, relToSun.norm(), 5.0)
        assertTrue("银心应位于太阳 X_gal 正方向（指向银心）", relToSun.x > sgra.distLy * 0.99)
        val fromCenter = AstroCatalog.galacticCenterPlane(sgra)
        assertTrue("银心相对银心平面距离应接近 0: $fromCenter", sqrt(fromCenter.first * fromCenter.first + fromCenter.second * fromCenter.second) < 300.0)

        val proxima = AstroCatalog.nearbyStars.first { it.id == "proxima" }
        assertTrue(proxima.distLy in 4.2..4.3)
        for (s in AstroCatalog.nearbyStars.filter { it.distLy <= 45.0 }) {
            val v = AstroCatalog.equatorialToGalacticFromSun(s.raHours, s.decDeg, s.distLy)
            assertEquals(s.distLy, v.norm(), 0.01)
        }
    }

    @Test
    fun orthographicProjectionAndInclinationMathAreCorrect() {
        val pCenter = StarMapMath.orthographicProject(20.0, 110.0, 20.0, 110.0)
        assertTrue(pCenter.third)
        assertEquals(0.0, pCenter.first, 1e-6)
        assertEquals(0.0, pCenter.second, 1e-6)
        val back = StarMapMath.orthographicProject(-20.0, -70.0, 20.0, 110.0)
        assertFalse("对跖点必须在背面不可见", back.third)

        val lats = (0..360).map { deg -> StarMapMath.circularGroundPoint(41.5, deg * PI / 180.0, 100.0).first }
        assertEquals(41.5, lats.max(), 0.05)
        assertEquals(-41.5, lats.min(), 0.05)

        // 火星今日距离在合理近远日点星地距内（0.36–2.7 AU 内波动）
        val mars = AstroCatalog.destination("mars_utyopia")
        val km = mars.distanceKmOn(LocalDate.now())
        assertTrue(km > 0.3 * AstroCatalog.AU_KM && km < 2.8 * AstroCatalog.AU_KM)
        assertTrue(mars.distanceLabelOn(LocalDate.now()).contains("AU"))
    }

    @Test
    fun ticketSerialAndDestinationsCatalogIntegrity() {
        val d = LocalDate.of(2026, 12, 31)
        val s1 = AstroCatalog.ticketSerial("mars_utyopia", "12A", d, 123456L)
        assertTrue(s1.startsWith("ZXS-20261231-") && s1.length == 19)
        assertEquals(s1, AstroCatalog.ticketSerial("mars_utyopia", "12A", d, 123456L))
        assertTrue(AstroCatalog.destinations.size >= 12)
        assertTrue("座位俯视图应有商务与经济足够座位，当前 ${AstroCatalog.cabinSeats.size}", AstroCatalog.cabinSeats.size >= 18)
        assertTrue(AstroCatalog.cabinSeats.any { it.seatClass == AstroCatalog.SeatClass.BUSINESS })
        assertTrue(AstroCatalog.cabinSeats.any { it.seatClass == AstroCatalog.SeatClass.ECONOMY && it.priceCoins == 100 })
        assertTrue(AstroCatalog.destinations.any { it.id == "tianhe" } && AstroCatalog.destinations.any { it.id == "galactic_center" })
        for (dest in AstroCatalog.destinations) {
            assertTrue(dest.ticketDeposit >= 0)
            assertTrue(dest.defaultMinutes >= dest.minMinutes)
            assertTrue(dest.sourceUrl.startsWith("https://"))
        }
    }

    // ---------------- 强制守卫、船票与安全状态机 ----------------

    @Test
    fun networkGuardRequiresAirplaneModeNoWifiNoCellularButAllowsBluetooth() {
        val okBtOn = RocketFlightLogic.NetworkEnv(true, false, false, true)
        val okBtOff = okBtOn.copy(bluetoothOn = false)
        assertFalse("蓝牙开启绝不能判违规", RocketFlightLogic.isNetworkViolation(okBtOn))
        assertFalse(RocketFlightLogic.isNetworkViolation(okBtOff))

        assertTrue(RocketFlightLogic.isNetworkViolation(okBtOn.copy(airplaneModeOn = false)))
        assertTrue(RocketFlightLogic.isNetworkViolation(okBtOn.copy(wifiEnabled = true)))
        assertTrue(RocketFlightLogic.isNetworkViolation(okBtOn.copy(cellularOn = true)))

        val tr = RocketFlightLogic.ViolationTracker(graceMs = 10_000L)
        val bad = okBtOn.copy(wifiEnabled = true)
        val s0 = tr.update(bad, 0L, true)
        assertTrue(s0.violating && !s0.shouldEject && s0.graceLeftSec == 10)
        val s5 = tr.update(bad, 5_000L, true)
        assertTrue(!s5.shouldEject && s5.graceLeftSec == 5)
        // 宽限内恢复立即清零
        val rec = tr.update(okBtOn, 7_000L, true)
        assertFalse(rec.violating)
        assertFalse(rec.shouldEject)
        // 再次违规重新计满宽限
        tr.update(bad, 10_000L, true)
        assertFalse(tr.update(bad, 19_999L, true).shouldEject)
        assertTrue(tr.update(bad, 20_000L, true).shouldEject)
    }

    @Test
    fun ticketQuoteSafetyPhasesAndTelemetryAreCoherent() {
        val d = AstroCatalog.destination("mars_utyopia")
        val poor = RocketFlightLogic.quoteTicket(d, 0)
        assertTrue(poor.scholarship && poor.depositCoins == 0)
        val rich = RocketFlightLogic.quoteTicket(d, 100)
        assertFalse(rich.scholarship)
        assertEquals(d.ticketDeposit, rich.depositCoins)

        assertFalse(RocketFlightLogic.safetyReady(setOf("belt", "back")))
        assertTrue(RocketFlightLogic.safetyReady(RocketFlightLogic.safetyItems.map { it.first }.toSet()))

        assertEquals(RocketFlightLogic.FlightPhase.LIFTOFF, RocketFlightLogic.phaseOf(0.0f))
        assertEquals(RocketFlightLogic.FlightPhase.BOOSTER_SEP, RocketFlightLogic.phaseOf(0.15f))
        assertEquals(RocketFlightLogic.FlightPhase.CRUISE, RocketFlightLogic.phaseOf(0.5f))
        assertEquals(RocketFlightLogic.FlightPhase.DOCKING, RocketFlightLogic.phaseOf(0.98f))

        val leo = AstroCatalog.destination("tianhe")
        val t1 = RocketFlightLogic.telemetryAt(0.02f, leo, LocalDate.now())
        val t2 = RocketFlightLogic.telemetryAt(0.26f, leo, LocalDate.now())
        assertTrue(t2.altitudeKm > t1.altitudeKm)
        assertTrue("入轨速度应接近第一宇宙速度 7.8 km/s", abs(t2.speedKmPerSec - 7.8) < 0.3)
        val tDock = RocketFlightLogic.telemetryAt(0.985f, leo, LocalDate.now())
        assertTrue("末段对接逼近速度应低于 1 m/s", tDock.speedKmPerSec * 1000.0 < 1.0)

        val c1 = RocketFlightLogic.telemetryAt(0.3f, d, LocalDate.now())
        val c2 = RocketFlightLogic.telemetryAt(0.8f, d, LocalDate.now())
        assertTrue(c2.coveredKm > c1.coveredKm && c2.remainingKm < c1.remainingKm)
    }

    @Test
    fun voyageLogEncodingRoundtripAndStarshipWiringPresent() {
        val l = RocketFlightLogic.VoyageLog("ZXS-20261231-ABCDEF", "tianhe", "中国空间站 · 天宫", "01A", 25, 25, "2026-12-31", "COMPLETED", "390 km")
        assertEquals(l, RocketFlightLogic.decodeLogLine(RocketFlightLogic.encodeLogLine(l)))
        assertNull(RocketFlightLogic.decodeLogLine("bad"))

        val stateSrc = readSource("src/main/java/com/zhaoxi/app/state/ZhaoxiState.kt")
        assertTrue(stateSrc.contains("fun refundFocusCoins(amount: Int)"))
        val rs = readSource("src/main/java/com/zhaoxi/app/ui/screens/RhythmScreen.kt")
        assertTrue(rs.contains("} else if (focusMode != \"rocket\") {"))
        val panel = readSource("src/main/java/com/zhaoxi/app/ui/screens/StarshipFocusPanel.kt")
        assertTrue(panel.contains("StarshipEnvMonitor.read(ctx)"))
        assertTrue(panel.contains("FocusEngine.abandon()"))
        assertFalse("舱内蓝牙简报已移除，星舰面板不得再引用舱内蓝牙桥", panel.contains("BluetoothCabinBridge"))
    }
}
