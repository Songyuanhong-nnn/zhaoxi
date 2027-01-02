package com.zhaoxi.app

import com.zhaoxi.app.data.SyncMerge
import com.zhaoxi.app.data.TaskItem
import com.zhaoxi.app.data.TaskType
import com.zhaoxi.app.rocket.DockingGeometry
import com.zhaoxi.app.rocket.FormationLogic
import com.zhaoxi.app.rocket.RocketFlightLogic
import com.zhaoxi.app.update.PackageHandoffLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V2291FeaturesTest {
    private fun pkgLogicSrc(): String = readSrc("app/src/main/java/com/zhaoxi/app/update/PackageHandoffLogic.kt")

private fun readSrc(rel: String): String {
        val candidates = listOf(File(rel), File("app/$rel"), File("../$rel"))
        val f = candidates.firstOrNull { it.exists() } ?: error("source not found: $rel")
        return f.readText(Charsets.UTF_8)
    }

    private fun task(id: String, title: String = "标题$id", updatedAt: Long = 100L) =
        TaskItem(id = id, title = title, type = TaskType.TASK, date = "2027-01-10", time = "10:00", source = "smart", updatedAt = updatedAt)

    // ---------------------------------------------------------------- 版本互传纯逻辑
    @Test
    fun handoffSubnetBroadcastAndLanScanTargetsAreCorrect() {
        assertEquals("192.168.43.255", PackageHandoffLogic.ipv4DirectedBroadcast("192.168.43.17", 24))
        assertEquals("10.0.255.255", PackageHandoffLogic.ipv4DirectedBroadcast("10.0.2.15", 16))
        assertNull(PackageHandoffLogic.ipv4DirectedBroadcast("10.0.2.15", 32))
        assertNull(PackageHandoffLogic.ipv4DirectedBroadcast("999.1.1.1", 24))

        val hosts = PackageHandoffLogic.lanScanHosts(listOf("192.168.1.10", "10.0.2.15", "8.8.8.8", "169.254.1.1"), maxSubnets = 3)
        assertFalse("扫描目标不得包含公网 8.8.8.8", hosts.any { it.startsWith("8.8.") })
        assertFalse(hosts.contains("192.168.1.10"))
        assertFalse(hosts.contains("10.0.2.15"))
        assertTrue(hosts.contains("192.168.1.11") && hosts.contains("10.0.2.2"))
    }

    @Test
    fun bluetoothCandidateFilteringAndInfoHeaderRoundTrip() {
        assertFalse(PackageHandoffLogic.isLikelyHandoffPhone(1024, "Sony Speaker", false))
        assertFalse(PackageHandoffLogic.isLikelyHandoffPhone(0, "AirPods Pro", false))
        assertFalse(PackageHandoffLogic.isLikelyHandoffPhone(1792, "Watch GT", false))
        assertFalse(PackageHandoffLogic.isLikelyHandoffPhone(0, "蓝牙鼠标", false))
        assertTrue(PackageHandoffLogic.isLikelyHandoffPhone(512, "Xiaomi 15", false))
        assertTrue(PackageHandoffLogic.isLikelyHandoffPhone(256, "MatePad", true))
        assertTrue(PackageHandoffLogic.isLikelyHandoffPhone(0, "UnknownPhone", true))

        val sha = "a".repeat(64)
        val cert = "b".repeat(64)
        val meta = PackageHandoffLogic.HandoffMeta(
            deviceId = "dev1", deviceName = "测试手机甲", versionName = "2.30.0", versionCode = 330L,
            sizeBytes = 31_558_118L, sha256 = sha, certSha256 = cert, apkAbis = listOf("arm64-v8a"), httpPort = 0
        )
        val line = PackageHandoffLogic.encodeKv(PackageHandoffLogic.btHeaderFields(meta))
        val parsed = PackageHandoffLogic.parseBtHeader(line, "bt_AA")
        assertNotNull(parsed)
        assertEquals(330L, parsed!!.versionCode)
        assertEquals("2.30.0", parsed.versionName)
        assertEquals(listOf("arm64-v8a"), parsed.apkAbis)
        assertEquals("测试手机甲", parsed.deviceName)
        assertEquals("bluetooth", parsed.via)

        // 伪造 hash、非本协议、过小包体一律拒绝预检解析
        val badSha = PackageHandoffLogic.encodeKv(PackageHandoffLogic.btHeaderFields(meta).toMutableMap().apply { put("sha", "zz") })
        assertNull(PackageHandoffLogic.parseBtHeader(badSha, "bt_AA"))
        assertNull(PackageHandoffLogic.parseBtHeader("p=other&vc=330", "bt_AA"))
        assertNull(PackageHandoffLogic.parseBtHeader("", "bt_AA"))
    }

    @Test
    fun btPrecheckStopsWastingThirtyMegabytesOnSameOrLowerVersion() {
        assertNotNull(PackageHandoffLogic.precheckBtPeer(321, "2.29.0", 322, "2.29.1", listOf("arm64-v8a"), listOf("arm64-v8a")))
        assertNotNull(PackageHandoffLogic.precheckBtPeer(322, "2.29.1", 322, "2.29.1", listOf("arm64-v8a"), listOf("arm64-v8a")))
        assertNotNull(PackageHandoffLogic.precheckBtPeer(325, "2.30.0", 322, "2.29.1", listOf("arm64-v8a"), listOf("x86_64")))
        assertNull(PackageHandoffLogic.precheckBtPeer(325, "2.30.0", 322, "2.29.1", listOf("arm64-v8a"), listOf("arm64-v8a", "x86_64")))
    }

    @Test
    fun handoffEngineSharedLifecycleAndDirectProfileEntryWired() {
        val eng = readSrc("app/src/main/java/com/zhaoxi/app/update/PackageHandoffEngine.kt")
        assertFalse(eng.contains("supabase.co") || eng.contains("CloudService"))
        assertTrue(eng.contains("fun retain(ctx: Context)") && eng.contains("fun release()"))
        assertTrue(eng.contains("PackageHandoffLogic.BT_CMD_INFO") && eng.contains("PackageHandoffLogic.BT_CMD_GET"))
        assertTrue(eng.contains("isPrivateOrLanIp(remoteIp)"))
        assertFalse("BluetoothServerSocket 没有 isClosed() 属性，必须用自维护 btServerRunning", eng.contains("btServerSocket?.let { !it.isClosed }"))
        assertTrue("局域网版本互传请求必须绕过系统代理直连，防 VPN/代理劫持", eng.contains("Proxy.NO_PROXY") && eng.split("Proxy.NO_PROXY").size >= 5)
        assertTrue("设备 ID 生成与本地元数据缓存必须加锁同步，防并发双 UUID 自发现", eng.contains("private fun prefsDeviceId(ctx: Context): String = synchronized(lock)") && eng.contains("cachedLocalMetaLocked"))
        assertTrue("纯 TCP 兜底发现的伙伴必须 9s 轮询 + 35s 在线窗口，防止两轮扫描间隙闪没", eng.contains("35_000L") && eng.contains("ticks % 3 == 0"))
        assertTrue("HTTP 大文件响应结束必须先 shutdownOutput 发 FIN 再 close，防 RST 截断流", eng.contains("client.shutdownOutput()"))
        assertTrue("客户端按 Content-Length 精确读满即停且断流必删 .part 半成品", eng.contains("while (totalBytes <= 0L || read < totalBytes)") && eng.contains("安装包未传完整（收到"))
        // 签名解析与临时文件后缀铁律
        assertFalse("临时下载文件必须以 .apk 结尾，严禁用 .apk.part 解析签名", eng.contains(".apk.part"))
        assertTrue("互传拉包必须以本机证书为校验基准而非对方自报证书", eng.contains("peer.sha256, localCertForPull") && eng.contains("myCert = expectedCert") || eng.contains("myCert = localCert"))
        assertTrue("安装包证书读取失败与本机非官方包须给出区分提示", pkgLogicSrc().contains("安装包签名证书信息读取失败") && pkgLogicSrc().contains("本机安装的不是官方正式签名包"))
        assertTrue("互传 UI 必须二次过滤本机 IP 自发现", readSrc("app/src/main/java/com/zhaoxi/app/ui/screens/PackageHandoffDialog.kt").let { uiSrc -> uiSrc.contains(".filter { it.hostIp !in ownIpsNow }") && uiSrc.contains("width(78.dp)") })

        val dlg = readSrc("app/src/main/java/com/zhaoxi/app/ui/screens/PackageHandoffDialog.kt")
        assertTrue(dlg.contains("PackageHandoffEngine.retain(ctx)") && dlg.contains("PackageHandoffEngine.release()"))
        assertTrue(dlg.contains("ActivityResultContracts.StartActivityForResult()"))
        assertTrue(dlg.contains("开启蓝牙共享监听") && dlg.contains("关闭蓝牙共享监听"))
        assertFalse(dlg.contains("btPermLauncherHolder"))

        val prof = readSrc("app/src/main/java/com/zhaoxi/app/ui/screens/ProfileScreen.kt")
        assertTrue(prof.contains("title = \"附近版本互传\"") && prof.contains("PackageHandoffDialog("))
    }

    // ---------------------------------------------------------------- 云端删除墓碑与防复活
    @Test
    fun cloudMergeRespectsDeletionTombstonesAndPrunesOldOnes() {
        val a = task("a1", updatedAt = 100L)
        val b = task("b1", updatedAt = 300L)

        // 本地删过 a1（删除时间 200），云端还留着旧副本 a1（updatedAt=100）：合并不允许拉回
        val merged = SyncMerge.mergeTasks(local = emptyList(), remote = listOf(a), deletedIds = mapOf("a1" to 200L))
        assertTrue("墓碑时间晚于任务 updatedAt 时云端副本绝不能复活", merged.isEmpty())

        // 本机还残留 a1 副本，另一台设备删除后墓碑同步下来：本机副本也应被清理
        val localClean = SyncMerge.mergeTasks(local = listOf(a), remote = listOf(a), deletedIds = mapOf("a1" to 200L))
        assertTrue(localClean.isEmpty())

        // 删除之后又有人真正编辑更新到 300（晚于删除时间 200）：正常新改动保留
        val newer = task("a1", title = "编辑后的新标题", updatedAt = 300L)
        assertEquals(1, SyncMerge.mergeTasks(emptyList(), listOf(newer), mapOf("a1" to 200L)).size)

        // updatedAt=0 的历史旧数据一律视为早于任何有效删除时间，被墓碑挡住
        val zeroTs = task("z1", updatedAt = 0L)
        assertTrue(SyncMerge.mergeTasks(emptyList(), listOf(zeroTs), mapOf("z1" to 200L)).isEmpty())

        // 默认无墓碑旧接口行为不变
        assertEquals(2, SyncMerge.mergeTasks(listOf(a), listOf(b)).size)

        val now = 1_000_000_000L
        val oldTs = now - 91L * 24 * 3600 * 1000
        val pruned = SyncMerge.pruneTombstones(mapOf("old" to oldTs, "fresh" to (now - 1000L)), now, maxEntries = 1)
        assertEquals(mapOf("fresh" to (now - 1000L)), pruned)

        // 云快照上传/合并代码确认接入墓碑与指纹过滤
        val syncSrc = readSrc("app/src/main/java/com/zhaoxi/app/sync/CloudSyncExtras.kt")
        assertTrue(syncSrc.contains(".put(\"deleted\", deletedJsonForUpload)"))
        assertTrue(syncSrc.contains("isFingerprintBlocked"))
        val stateSrc = readSrc("app/src/main/java/com/zhaoxi/app/state/ZhaoxiState.kt")
        assertTrue(stateSrc.contains("rememberDeletedFingerprint"))
    }

    // ---------------------------------------------------------------- 好友组队（单次交换、本机独立运行）
    @Test
    fun formationManifestSingleExchangeRoundTripAndMemberLimits() {
        val m = FormationLogic.Manifest(
            teamId = "t123abc", teamName = "周末一起冲", destId = "tianhe", destName = "中国空间站 · 天宫",
            durationMin = 30, members = listOf("小朝", "阿明"), port = 48831
        )
        val beaconTxt = FormationLogic.encodeBeacon(m)
        assertTrue("信标体积须小于 400 字节，尽量节省设备间传输", beaconTxt.toByteArray(Charsets.UTF_8).size < 400)
        val b = FormationLogic.parseBeacon(beaconTxt, "192.168.43.12", 1234L)
        assertNotNull(b)
        assertEquals("周末一起冲", b!!.teamName)
        assertEquals(48831, b.port)
        // 公网来源或非本协议信标丢弃
        assertNull(FormationLogic.parseBeacon(beaconTxt, "8.8.8.8"))

        var members = listOf("发起人")
        for (i in 1..30) members = FormationLogic.addMember(members, "伙伴$i")
        assertEquals(FormationLogic.MAX_MEMBERS, members.size)
        assertEquals(FormationLogic.addMember(listOf("甲"), "甲").size, 1)

        val big = m.copy(members = (0 until 20).map { "伙伴$it" })
        val parsed = FormationLogic.parseManifest(FormationLogic.encodeManifest(big))
        assertNotNull(parsed)
        assertEquals(FormationLogic.MAX_MEMBERS, parsed!!.members.size)

        val card = FormationLogic.toCard(m, 9999L)
        val card2 = FormationLogic.parseCard(FormationLogic.encodeCard(card))
        assertEquals(card, card2)
        assertTrue(FormationLogic.summaryLine(card).contains("各自本机独立航行"))

        val lanSrc = readSrc("app/src/main/java/com/zhaoxi/app/rocket/FormationLan.kt")
        assertFalse(lanSrc.contains("supabase") || lanSrc.contains("CloudService") || lanSrc.contains("user_sync_snapshots"))
        assertTrue("客人拿到任务卡后必须立刻停止本机发现与扫描", lanSrc.contains("stopDiscovery()\n            m"))
        val dlgSrc = readSrc("app/src/main/java/com/zhaoxi/app/ui/screens/FormationDialog.kt")
        assertTrue(dlgSrc.contains("onDispose { FormationLan.stopAll() }"))
    }

    // ---------------------------------------------------------------- 星舰 UX、文字零动画、安检与文案
    @Test
    fun starshipNoCabinBluetoothDirectTextAndCleanProductCopy() {
        val logic = readSrc("app/src/main/java/com/zhaoxi/app/rocket/RocketFlightLogic.kt")
        assertEquals(320L, RocketFlightLogic.SAFETY_STEP_MS)
        assertEquals(4, RocketFlightLogic.safetyStepAt(RocketFlightLogic.SAFETY_STEP_MS * 4).first)
        assertEquals("出票完成", RocketFlightLogic.ticketPrintStatusZh(RocketFlightLogic.PRINT_TOTAL_MS))
        assertFalse(RocketFlightLogic.ticketPrintStatusZh(100L).contains("卡") || RocketFlightLogic.ticketPrintStatusZh(100L).contains("格"))

        val appText = readSrc("app/src/main/java/com/zhaoxi/app/ui/components/AppText.kt")
        assertFalse(appText.contains("textPopOnChange") || appText.contains("Animatable") || appText.contains("graphicsLayer"))

        val panel = readSrc("app/src/main/java/com/zhaoxi/app/ui/screens/StarshipFocusPanel.kt")
        assertFalse(panel.contains("BluetoothCabinBridge") || panel.contains("Crossfade(") || panel.contains("舱内蓝牙通信"))
        val flightFn = panel.substring(panel.indexOf("private fun StageInFlightView"), panel.indexOf("private fun phaseExplain("))
        assertFalse("飞行中遥测文字不得再做 1.5 秒节流延迟或 Crossfade", flightFn.contains("1500L") || flightFn.contains("smoothP") || flightFn.contains("Crossfade"))
        assertTrue(flightFn.contains("showAbortConfirm = true"))
        assertFalse("用户界面不得出现 silent 参数术语", panel.contains("免费体验专用 silent"))
        assertFalse(panel.contains("口令{{"))

        val pre = readSrc("app/src/main/java/com/zhaoxi/app/ui/screens/StarshipPreFlightViews.kt")
        assertFalse(pre.contains("卡 3 下") || pre.contains("一卡一卡"))
        val safety = readSrc("app/src/main/java/com/zhaoxi/app/ui/screens/StarshipSafetyAnimView.kt")
        assertFalse(safety.contains("安检动画完成"))

        val overlay = readSrc("app/src/main/java/com/zhaoxi/app/focus/FocusOverlay.kt")
        assertTrue(overlay.contains("giveUpConfirmPending") && overlay.contains("再次点击确认放弃"))

        val bridgeFile = File("app/src/main/java/com/zhaoxi/app/rocket/BluetoothCabinBridge.kt")
        val bridgeAlt = File("../app/src/main/java/com/zhaoxi/app/rocket/BluetoothCabinBridge.kt")
        assertFalse("BluetoothCabinBridge.kt 源文件必须删除", bridgeFile.exists() || bridgeAlt.exists())
    }

    // ---------------------------------------------------------------- 对接几何精确对齐与非空间站分流
    @Test
    fun dockingGeometryAlignsNoseToRealPortAndSeparatesOrbitalBerths() {
        assertTrue(DockingGeometry.isPhysicalStation("tianhe") && DockingGeometry.isPhysicalStation("iss"))
        for (nonStation in listOf("sun_sync_orbit", "beidou_meo", "geo_station", "em_l1", "em_l2_sun", "moon_mare")) {
            assertFalse(DockingGeometry.isPhysicalStation(nonStation))
        }

        for (id in listOf("tianhe", "iss")) {
            val prof = DockingGeometry.stationProfile(id)
            assertTrue(prof.portYInCrop in 0.6f..0.95f)
            // 对接环直径必须小于绘制宽度的 20%（严禁再回到占宽 26% 的悬空巨环）
            assertTrue(prof.ringRadiusOverDrawW < 0.095f)
            assertTrue(prof.portYFull < prof.cropBottom && prof.portYFull > prof.cropTop)
        }

        for (rk in listOf("liuying", "chixiao", "qingluan", "yaoguang")) {
            val m = DockingGeometry.rocketMetrics(rk)
            val (dw, dh) = DockingGeometry.drawSizeForVisibleLength(130f, m)
            assertTrue(dw > 10f && dh > 50f)
            val targetNose = 88f
            val cy = DockingGeometry.centerYForNoseTarget(targetNose, dh, m)
            assertEquals(targetNose, DockingGeometry.noseTipY(cy, dh, m), 0.001f)
            assertTrue(DockingGeometry.nozzleBottomY(cy, dh, m) > cy)
        }

        // 舱外跟拍终点（p=1）：目标居中偏上，飞船居中下方，二者垂直中心间距 >= 0.3h，目标绘制框不超大
        assertEquals(0.5f, DockingGeometry.voyageExternalRocketXFrac(1f), 0.0001f)
        assertTrue(DockingGeometry.voyageExternalRocketYFrac(1f) - DockingGeometry.voyageExternalDestCenterYFrac(1f) >= 0.39f)
        assertTrue(DockingGeometry.voyageExternalDestBoxFrac(1f) <= 0.38f)

        val voy = readSrc("app/src/main/java/com/zhaoxi/app/ui/screens/StarshipVoyageView.kt")
        assertFalse("舷窗伴飞线稿轮廓与舱外切换须彻底移除", voy.contains("ocX") || readSrc("app/src/main/java/com/zhaoxi/app/ui/screens/StarshipFocusPanel.kt").contains("舱外跟拍"))
        val land = readSrc("app/src/main/java/com/zhaoxi/app/ui/screens/StarshipLandingView.kt")
        assertTrue(land.contains("DockingGeometry") && land.contains("physicalStation"))
        assertFalse(land.contains("armBase") || land.contains("口令{{"))
    }
}
