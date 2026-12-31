package com.zhaoxi.app

import com.zhaoxi.app.data.TownTheme
import com.zhaoxi.app.town.FestivalEggCatalog
import com.zhaoxi.app.town.HandSlots
import com.zhaoxi.app.town.HeldProp
import com.zhaoxi.app.town.TownCrowdControl
import com.zhaoxi.app.town.TownDayAmbienceProp
import com.zhaoxi.app.town.TownWeatherFx
import com.zhaoxi.app.update.PackageHandoffLogic
import com.zhaoxi.app.update.PackageHandoffLogic.HandoffMeta
import com.zhaoxi.app.widget.DdlWidgetProvider
import com.zhaoxi.app.widget.TaskListWidgetProvider
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.time.ZoneId
import kotlin.math.hypot
import kotlin.math.pow

class V2240FeaturesTest {

    private fun relLum(hex: String): Double {
        val h = hex.removePrefix("#").removePrefix("0x").let { if (it.length == 8) it.substring(2) else it }
        val r = h.substring(0, 2).toInt(16) / 255.0
        val g = h.substring(2, 4).toInt(16) / 255.0
        val b = h.substring(4, 6).toInt(16) / 255.0
        fun lin(c: Double) = if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        return 0.2126 * lin(r) + 0.7152 * lin(g) + 0.0722 * lin(b)
    }

    private fun contrast(a: String, b: String): Double {
        val la = relLum(a); val lb = relLum(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    private fun readSrc(rel: String): String = File(rel.removePrefix("app/")).readText(Charsets.UTF_8).replace("\r\n", "\n")

    @Test
    fun contrastTokensAndFixedPairsMeetWcagStandards() {
        // 新增高对比 token 数值验证
        assertTrue(contrast("0A6E5C", "DFF5EE") >= 4.5) // TealStrong light on TealSoft light
        assertTrue(contrast("3AD7B8", "11332D") >= 4.5)  // TealStrong dark on TealSoft dark
        assertTrue(contrast("B82E16", "FFE8E0") >= 4.5)  // CoralStrong light on CoralSoft light
        assertTrue(contrast("FF9B85", "3D241E") >= 4.5)  // CoralStrong dark on CoralSoft dark
        assertTrue(contrast("FFFFFF", "0B7D6A") >= 4.5)  // TealBtn with white
        assertTrue(contrast("FFFFFF", "C93B22") >= 4.5)  // CoralBtn with white
        assertTrue(contrast("14231D", "DDF26B") >= 10.0) // OnLime on Lime

        val theme = readSrc("app/src/main/java/com/zhaoxi/app/ui/theme/Theme.kt")
        for (k in listOf("val TealBtn", "val CoralBtn", "val TealStrong", "val CoralStrong")) assertTrue(theme.contains(k))

        assertFalse(readSrc("app/src/main/java/com/zhaoxi/app/ui/screens/AccountFeedbackScreens.kt").contains("background(Color(0xFFFFE9E5))"))
        assertTrue(readSrc("app/src/main/java/com/zhaoxi/app/ui/screens/AmapGuideDialog.kt").contains("Text(\"← 选这个！\", fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.OnLime)"))
        assertTrue(readSrc("app/src/main/java/com/zhaoxi/app/ui/screens/TownWorldDialogs.kt").contains("田婶小贴士：种子不用花钱买也能循环") &&
            readSrc("app/src/main/java/com/zhaoxi/app/ui/screens/TownWorldDialogs.kt").contains("color = com.zhaoxi.app.ui.theme.OnLime)"))
        assertTrue(readSrc("app/src/main/java/com/zhaoxi/app/ui/screens/AmapGuideDialog.kt").contains("background(CardWhite).border(1.dp, Line, RoundedCornerShape(12.dp))"))
    }

    @Test
    fun widgetContrastSizingAndPendingIntentFixesPresent() {
        val tasksXml = readSrc("app/src/main/res/layout/widget_tasks.xml")
        for (i in 1..6) {
            val seg = tasksXml.substring(tasksXml.indexOf("@+id/task_row_$i"))
            val tag = seg.substring(0, seg.indexOf("/>"))
            assertTrue("task_row_$i must have explicit textColor", tag.contains("android:textColor=\"#FF14231D\""))
        }
        assertTrue(tasksXml.contains("@+id/tasks_footer"))
        assertTrue(readSrc("app/src/main/res/layout/widget_ddl.xml").contains("@+id/ddl_more"))

        assertEquals(2, TaskListWidgetProvider.maxRowsForHeightDp(100))
        assertEquals(4, TaskListWidgetProvider.maxRowsForHeightDp(150))
        assertEquals(6, TaskListWidgetProvider.maxRowsForHeightDp(220))
        assertEquals(3, DdlWidgetProvider.maxRowsForHeightDp(100))
        assertEquals(4, DdlWidgetProvider.maxRowsForHeightDp(140))
        assertEquals(5, DdlWidgetProvider.maxRowsForHeightDp(200))

        val tl = readSrc("app/src/main/java/com/zhaoxi/app/widget/TaskListWidgetProvider.kt")
        assertTrue(tl.contains("onAppWidgetOptionsChanged"))
        assertTrue(tl.contains("zhaoxi://widget/toggle/"))
        assertFalse("父容器不应再绑整卡点击吞子按钮", tl.contains("rv.setOnClickPendingIntent(R.id.tasks_root, openPi)"))

        val tw = readSrc("app/src/main/java/com/zhaoxi/app/widget/TodayWidgetProvider.kt")
        assertTrue(tw.contains("checked -> onThemeFg") && tw.contains("isSelected -> onThemeFg"))
        // 7 个习惯色板按自适应公式选字后对比度全部 >= 4.3
        val palette = listOf("0E9B82", "FF6B4A", "6C63FF", "E89A1C", "2F6FED", "D65DB1", "3B7A57")
        for (c in palette) {
            val crInk = contrast(c, "14231D")
            val crWhite = contrast(c, "FFFFFF")
            assertTrue("palette $c contrast too low", maxOf(crInk, crWhite) >= 4.3)
        }
        val rem = readSrc("app/src/main/java/com/zhaoxi/app/notify/Reminder.kt")
        assertTrue(rem.contains("TaskListWidgetProvider.refreshAll(context)"))
        assertTrue(rem.contains("DdlWidgetProvider.refreshAll(context)"))
    }

    @Test
    fun npcTwoHandsNeverExceedTwoItems() {
        val props = listOf<HeldProp?>(null, HeldProp.BOOK, HeldProp.PALACE_LANTERN, HeldProp.ZONGZI, HeldProp.SPARKLER)
        for (u in listOf(false, true)) for (l in listOf(false, true)) for (hail in listOf(false, true)) for (fp in props) {
            val h = HandSlots.assignTwoHands(u, l, fp, hail)
            assertTrue(HandSlots.nonNullCount(h) <= 2)
            if (hail) assertEquals(Pair(null, null), h)
        }
        val both = HandSlots.assignTwoHands(true, true, HeldProp.MOONCAKE, false)
        assertEquals(Pair(HeldProp.UMBRELLA, HeldProp.LANTERN), both)
        // 宫灯本身是灯：wantsLantern=true 不重复塞普通手提灯
        val pal = HandSlots.assignTwoHands(false, true, HeldProp.PALACE_LANTERN, false)
        assertTrue(pal.second == HeldProp.PALACE_LANTERN || pal.first == HeldProp.PALACE_LANTERN)
        assertTrue(pal.first != HeldProp.LANTERN && pal.second != HeldProp.LANTERN)
    }

    @Test
    fun crowdSeparationAndDensityControlWork() {
        // 两两重叠在完全同一点的 5 个对象，分离向量非 NaN 且限幅
        val same = List(5) { 100f to 100f }
        val pushes = TownCrowdControl.separationVectors(same, minDist = 12f, maxPush = 2f)
        assertEquals(5, pushes.size)
        for (p in pushes) {
            assertFalse(p.first.isNaN() || p.second.isNaN())
            assertTrue(hypot(p.first, p.second) <= 2.01f)
        }
        // 玩家避让：目标点在 NPC 半径内时移出重叠区
        val av = TownCrowdControl.resolvePlayerNpcAvoidance(10f, 10f, 10.2f, 10.2f, listOf(10f to 10f), innerR = 5.5f)
        assertTrue(hypot(av.first - 10f, av.second - 10f) >= 5.0f)
        val far = TownCrowdControl.resolvePlayerNpcAvoidance(0f, 0f, 3f, 3f, listOf(50f to 50f))
        assertEquals(Pair(3f, 3f), far)

        // 主城摆件密度上限：节日最多 2 件、普通最多 3 件，间距 ≥ 48
        val sample = listOf(
            TownDayAmbienceProp("a", com.zhaoxi.app.town.DayPropKind.PARTY_TABLE, "餐桌", "t1", "12:00", 100f, 100f, "1", null, "h"),
            TownDayAmbienceProp("b", com.zhaoxi.app.town.DayPropKind.CAMP_TENT, "帐篷", "t2", "13:00", 110f, 105f, "2", null, "h"),
            TownDayAmbienceProp("c", com.zhaoxi.app.town.DayPropKind.LUGGAGE_TRIP, "行装", "t3", "14:00", 200f, 100f, "3", null, "h"),
            TownDayAmbienceProp("d", com.zhaoxi.app.town.DayPropKind.WORK_DESK, "办公", "t4", "15:00", 300f, 100f, "4", null, "h")
        )
        val f = TownCrowdControl.limitDayProps(sample, true)
        assertTrue(f.size <= 2 && f.size == 2)
        val n = TownCrowdControl.limitDayProps(sample, false)
        assertEquals(3, n.size) // 第 2 件离第 1 件仅 11px 被跳过，第 3、4 件入选凑满 3 件
        assertEquals(listOf("a", "c", "d"), n.map { it.key })

        // 8 个观赏槽位互不重叠
        val slots = (0 until 8).map { TownCrowdControl.gatherSlot(it) }
        for (i in slots.indices) for (j in i + 1 until slots.size) {
            assertTrue(hypot(slots[i].first - slots[j].first, slots[i].second - slots[j].second) >= 18f)
        }
    }

    @Test
    fun everyTownFestivalThemeHasDetailedOriginalEgg() {
        val nonNone = TownTheme.values().filter { it != TownTheme.NONE }
        assertTrue(nonNone.size >= 60)
        for (t in nonNone) {
            val spec = FestivalEggCatalog.specFor(t) ?: error("missing egg spec for $t")
            assertTrue(spec.nameZh.isNotBlank())
            assertTrue(spec.colors.size >= 3)
            assertTrue(spec.handProps.isNotEmpty())
            assertTrue(spec.lines.size >= 3)
            assertTrue(spec.detailZh.length >= 20)
        }
        // 重点节日民俗道具核对
        assertTrue(FestivalEggCatalog.specFor(TownTheme.DRAGON_BOAT)!!.handProps.contains(HeldProp.ZONGZI))
        assertTrue(FestivalEggCatalog.specFor(TownTheme.MID_AUTUMN)!!.handProps.contains(HeldProp.RABBIT_LANTERN))
        assertTrue(FestivalEggCatalog.specFor(TownTheme.CHRISTMAS)!!.handProps.contains(HeldProp.CANDY_CANE))
        assertTrue(FestivalEggCatalog.specFor(TownTheme.NEW_YEAR)!!.midnightCountdown)
        assertFalse(FestivalEggCatalog.specFor(TownTheme.LABOR_DAY)!!.midnightCountdown)
        assertEquals("02:05", FestivalEggCatalog.formatMmSs(125))
        val (sec, _) = FestivalEggCatalog.nextFireworkShow(System.currentTimeMillis())
        assertTrue(sec in 1..300)

        // 跨年午夜倒计时在 12 月 31 日 22:00 应剩 2 小时整
        val zone = ZoneId.of("Asia/Shanghai")
        val testMs = java.time.LocalDateTime.of(2026, 12, 31, 22, 0)
            .atZone(zone).toInstant().toEpochMilli()
        assertEquals(2 * 3600 * 1000L, FestivalEggCatalog.midnightCountdownRemainingMs(testMs, TownTheme.NEW_YEAR, zone))
    }

    @Test
    fun simulatedWeatherMappingsAndFogReductionAreCorrect() {
        val rain = TownWeatherFx.from(61, "小雨", 8)
        assertTrue(rain.raining && !rain.hailing && rain.needsUmbrella)
        val snow = TownWeatherFx.from(71, "小雪", 10)
        assertTrue(snow.snowing && snow.needsUmbrella)
        val hail = TownWeatherFx.from(96, "冰雹", 25)
        assertTrue(hail.hailing && !hail.umbrellaFor(0) && !hail.umbrellaFor(2))
        val wind = TownWeatherFx.from(1, "大风", 70)
        assertTrue(wind.windLevel >= 3 && wind.hasAny)
        val fog = TownWeatherFx.from(45, "雾", 5)
        assertTrue(fog.foggy && !fog.needsUmbrella)

        val wv = readSrc("app/src/main/java/com/zhaoxi/app/ui/screens/TownWeatherView.kt")
        assertTrue("雾白纱已调小", wv.contains("drawRect(Color(0x14EAF0EE))"))
        assertTrue("天气模拟开关已接入", wv.contains("TownWeatherSim.overrideVisual"))
        val manifest = readSrc("app/src/main/AndroidManifest.xml")
        assertTrue(manifest.contains("TownWeatherSimReceiver"))
    }

    @Test
    fun packageHandoffSortingAbiSecurityAndZeroCloudDb() {
        fun m(id: String, vc: Long) = HandoffMeta(id, "dev-$id", "2.2", vc, 100L, "a".repeat(64), "b".repeat(64), listOf("arm64-v8a"), 48741, "192.168.1.8", 1000L)
        val sorted = PackageHandoffLogic.sortPeers(listOf(m("low", 310), m("same", 312), m("hi1", 315), m("hi2", 320)), 312)
        assertEquals(listOf("hi2", "hi1", "same", "low"), sorted.map { it.deviceId })
        assertTrue(PackageHandoffLogic.isHigherVersion(320, 312))
        assertFalse(PackageHandoffLogic.isHigherVersion(312, 312))

        assertFalse(PackageHandoffLogic.isAbiCompatible(listOf("arm64-v8a"), listOf("x86_64")))
        assertTrue(PackageHandoffLogic.isAbiCompatible(listOf("arm64-v8a"), listOf("arm64-v8a", "x86_64")))
        assertTrue(PackageHandoffLogic.isAbiCompatible(emptyList(), listOf("x86_64")))

        assertTrue(PackageHandoffLogic.isPrivateOrLanIp("192.168.1.23"))
        assertTrue(PackageHandoffLogic.isPrivateOrLanIp("10.0.2.15"))
        assertTrue(PackageHandoffLogic.isPrivateOrLanIp("172.20.1.4"))
        assertTrue(PackageHandoffLogic.isPrivateOrLanIp("127.0.0.1"))
        assertFalse(PackageHandoffLogic.isPrivateOrLanIp("8.8.8.8"))
        assertFalse(PackageHandoffLogic.isPrivateOrLanIp("1.2.3.4"))

        val fields = mapOf("name" to "小米 14 Pro & 测试", "note" to "含等号=与换行\n分隔符&百分号%")
        val encoded = PackageHandoffLogic.encodeKv(fields)
        assertFalse(encoded.contains("\n") || encoded.contains("\r"))
        val decoded = PackageHandoffLogic.decodeKv(encoded)
        assertEquals("小米 14 Pro & 测试", decoded["name"])
        assertEquals("含等号=与换行 分隔符&百分号%", decoded["note"])

        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", PackageHandoffLogic.sha256BytesHex("abc".toByteArray()))

        val cert = "c".repeat(64); val sha = "d".repeat(64)
        assertNull(PackageHandoffLogic.verifyEligibility(29_000_000L, 29_000_000L, sha, sha, "com.zhaoxi.app", cert, cert, 320L, 312L))
        assertNotNull(PackageHandoffLogic.verifyEligibility(28_000_000L, 29_000_000L, sha, sha, "com.zhaoxi.app", cert, cert, 320L, 312L))
        assertNotNull(PackageHandoffLogic.verifyEligibility(29_000_000L, 29_000_000L, "e".repeat(64), sha, "com.zhaoxi.app", cert, cert, 320L, 312L))
        assertNotNull(PackageHandoffLogic.verifyEligibility(29_000_000L, 29_000_000L, sha, sha, "com.evil", cert, cert, 320L, 312L))
        assertNotNull("签名不同必须拒绝", PackageHandoffLogic.verifyEligibility(29_000_000L, 29_000_000L, sha, sha, "com.zhaoxi.app", "f".repeat(64), cert, 320L, 312L))
        assertNotNull(PackageHandoffLogic.verifyEligibility(29_000_000L, 29_000_000L, sha, sha, "com.zhaoxi.app", cert, cert, 311L, 312L))
        assertNull(PackageHandoffLogic.verifyEligibility(29_000_000L, 29_000_000L, sha, sha, "com.zhaoxi.app", cert, cert, 312L, 312L, allowSameVersion = true))
        assertNotNull(PackageHandoffLogic.verifyEligibility(29_000_000L, 29_000_000L, sha, sha, "com.zhaoxi.app", cert, cert, 311L, 312L, allowSameVersion = true))

        // 云资源保护：互传引擎绝不引用云数据库、云函数或云端上传端点
        val eng = readSrc("app/src/main/java/com/zhaoxi/app/update/PackageHandoffEngine.kt")
        assertFalse(eng.contains("CloudService") || eng.contains("execSQL") || eng.contains("supabase.co"))
        assertTrue(eng.contains("isPrivateOrLanIp(remoteIp)"))
        assertTrue(readSrc("app/src/main/java/com/zhaoxi/app/ui/screens/UpdateSheet.kt").contains("附近高版本手机互传安装包"))
        assertTrue(readSrc("app/src/main/java/com/zhaoxi/app/ui/screens/NearbyShareScreen.kt").contains("\"📦 版本互传\" to 2"))
    }
}
