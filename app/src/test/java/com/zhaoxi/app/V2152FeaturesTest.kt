package com.zhaoxi.app

import com.zhaoxi.app.clue.ClueNotificationTracker
import com.zhaoxi.app.clue.ScheduleClue
import com.zhaoxi.app.transfer.NearbyCore
import com.zhaoxi.app.town.TownNav
import com.zhaoxi.app.ui.screens.TownScene
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.time.LocalDate

/** v2.15.2 六项改动回归测试：日历历史收纳、签到进度并入天气卡、远控跳转/授权/发现、接收逻辑、小镇预加载与遮罩、线索严格去重。 */
class V2152FeaturesTest {

    @Test
    fun calendarHistoryRemovedFromSegmentsAndShownInDialog() {
        val src = File("src/main/java/com/zhaoxi/app/ui/screens/CalendarScreen.kt").readText(Charsets.UTF_8)
        val listIdx = src.indexOf("Triple(0, Icons.Rounded.EventAvailable")
        assertTrue(listIdx > 0)
        val forEachIdx = src.indexOf(").forEach { (idx, icon, labels) ->", listIdx)
        assertTrue(forEachIdx > listIdx)
        val segBlock = src.substring(listIdx, forEachIdx)
        assertFalse(segBlock.contains("History"))
        val tripleCount = Regex("""Triple\(""").findAll(segBlock).count()
        assertEquals("日历分段应只剩 3 项（日历/记账/日程本），不再含历史", 3, tripleCount)
        assertTrue(src.contains("var showHistoryDialog by rememberSaveable { mutableStateOf(false) }"))
        val dlgIdx = src.indexOf("if (showHistoryDialog) {")
        assertTrue(dlgIdx > 0)
        val dlgBlock = src.substring(dlgIdx, src.indexOf("showCalSyncSettings", dlgIdx).let { if (it > dlgIdx) it else src.length })
        assertTrue(dlgBlock.contains("PastHistoryPage(state = state, today = today)"))
    }

    @Test
    fun todayCheckinAndProgressMergedIntoWeatherCard() {
        val src = File("src/main/java/com/zhaoxi/app/ui/screens/TodayScreen.kt").readText(Charsets.UTF_8)
        assertFalse("不应再渲染独立标题「签到与今日进度」", src.contains("\"签到与今日进度\""))
        assertTrue(src.contains("com.zhaoxi.app.data.HomeLayout.CHECKIN -> Unit"))
        assertTrue(src.contains("签到与今日进度直接合并进天气卡底部横条"))
        // HomeLayout 数据层原兼容逻辑未被破坏
        val base = com.zhaoxi.app.data.HomeLayout.defaultOrder()
        val withCheck = com.zhaoxi.app.data.HomeLayout.setEnabled(base, com.zhaoxi.app.data.HomeLayout.CHECKIN, true)
        assertTrue(com.zhaoxi.app.data.HomeLayout.CHECKIN in withCheck)
    }

    @Test
    fun clueRulesAcceptTicketsPlansAndRejectAdsActivities() {
        val trueCases = listOf(
            "【12306】您购买的12月30日G123次列车已出票成功，08:15开，上海虹桥站发车。",
            "您预订的G123次列车明天15:00从南京南站发车，请提前到站候车",
            "Flight Booking confirmation: CA1831 on Dec 30 at 14:30 pm, Shanghai to Beijing.",
            "【携程】您预订的酒店入住确认：12月30日入住，1晚，酒店确认单已生成",
            "【市一院】挂号成功：您已预约明天 09:30 心内科门诊，请按时就诊",
            "Meeting invitation: 2026-12-31 19:00 年度总结会，会议室 A 座 3 楼"
        )
        for (s in trueCases) assertTrue("应识别为行程/计划：$s", ScheduleClue.looksLikeScheduleClue("test", s))

        val falseAds = listOf(
            "【活动】限时优惠！明天10:00 活动开抢，诚邀参加领红包福利",
            "精彩演出活动诚邀您参加，今晚19:30 开场，领券立减50元",
            "【商场】周年庆活动明天10:00开启，签到领好礼",
            "【平台】机票大促特价9.9起！明天10:00秒杀抢购",
            "明天下午14:00 有活动，请准时参加",
            "【讲座培训】诚邀您明天 19:00 参加亲子训练营活动，报名立减优惠",
            "【快递】您的验证码是 482910，5分钟内有效"
        )
        for (s in falseAds) assertFalse("广告或泛活动不应弹行程：$s", ScheduleClue.looksLikeScheduleClue("test", s))
    }

    @Test
    fun clueTrackerNeverRePopsAliveNotificationAndClearsRecordOnRemove() {
        val tr = ClueNotificationTracker()
        val h = ClueNotificationTracker.hashOf("G123 明天 15:00")

        // 同一条通知 key 第一次放行，弹窗/通知未消失期间即使内容刷新也绝不重复放行
        assertTrue(tr.onPosted("k1", h))
        assertFalse(tr.onPosted("k1", h))
        assertFalse(tr.onPosted("k1", ClueNotificationTracker.hashOf("刷新后的倒计时文本")))
        assertEquals(1, tr.activeCount())

        // 另一条新 key 但内容完全相同的通知同时存活：占位拦截不重复打扰；当旧 key 被移除后仍不误删新 key 归属
        assertFalse(tr.onPosted("k2", h))
        assertTrue(tr.onRemoved("k1"))
        assertFalse("移除 k1 不应误删仍存活的 k2 占位归属", tr.onPosted("k3", h))
        assertTrue(tr.onRemoved("k2"))
        assertTrue("k2 移除后归属转移到仍存活的 k3，移除 k3 后后台记录全部清空", tr.onRemoved("k3"))
        assertEquals(0, tr.activeCount())

        // 原通知全部移除后，下一次再弹出相同/相似内容的新 key 必须能正常识别为全新通知
        assertTrue("k1 与 k2 都消失后新弹出的类似通知应正常提示", tr.onPosted("k_new", h))

        // 服务重连基线：当前栏里已有通知标记为已见，不补弹
        tr.reconcileBaseline(listOf("k_new", "k_existing_bar"))
        assertFalse(tr.onPosted("k_existing_bar", ClueNotificationTracker.hashOf("其它")))
        assertFalse(tr.onPosted("k_new", h))
    }

    @Test
    fun nearbyDiscoveryMultiChannelFastScanAndUiLogicClean() {
        assertEquals("192.168.31.255", NearbyCore.subnetBroadcastAddress("192.168.31.45", 24))
        assertEquals("192.168.255.255", NearbyCore.subnetBroadcastAddress("192.168.40.12", 16))
        assertNull(NearbyCore.subnetBroadcastAddress("bad-ip", 24))

        val nc = File("src/main/java/com/zhaoxi/app/transfer/NearbyCore.kt").readText(Charsets.UTF_8)
        assertTrue(nc.contains("scanInProgress.compareAndSet(false, true)"))
        assertTrue(nc.contains("listOf(NearbyProtocol.DEFAULT_PORT)"))
        assertTrue(nc.contains("bcasts.add(\"255.255.255.255\")"))
        assertTrue(nc.contains("unicastTo = fromIp to NearbyProtocol.MULTICAST_PORT"))

        val ns = File("src/main/java/com/zhaoxi/app/ui/screens/NearbyShareScreen.kt").readText(Charsets.UTF_8)
        assertTrue("微信/QQ 跳转按钮必须存在且只在点击时跳转", ns.contains("fun openAppOnce(pkg: String, label: String)"))
        assertTrue(ns.contains("openAppOnce(pkg, label)"))
        assertTrue("目录授权选择器必须带 EXTRA_INITIAL_URI 直达对应包目录", ns.contains("EXTRA_INITIAL_URI"))
        assertTrue(ns.contains("tree_wechat") && ns.contains("tree_qq"))
        assertTrue("授权目录前应弹 App 内说明确认框而非直接拉起系统目录窗口", ns.contains("dirGuideKind = kind") && ns.contains("前往选择目录"))

        // 接收页内不得再放链接分享（发送分享）按钮
        val recvStart = ns.indexOf("val receiveOn = NearbyShareManager.receiveEnabled(ctx)")
        val recvEnd = ns.indexOf("// ---------------- 传输记录", recvStart)
        assertTrue(recvStart > 0 && recvEnd > recvStart)
        val recvBlock = ns.substring(recvStart, recvEnd)
        assertFalse("接收页不应包含链接分享（分享发送）触发按钮", recvBlock.contains("linkDialog = true"))
        val sendStart = ns.indexOf("链接分享属于「分享发送给别人下载」")
        assertTrue("链接分享应位于发送页", sendStart > 0 && sendStart < recvStart)
    }

    @Test
    fun townPrewarmLoadingOverlayAndIdempotentGateBlocker() {
        val tg = File("src/main/java/com/zhaoxi/app/ui/screens/TownGame.kt").readText(Charsets.UTF_8)
        // v2.18.0 非阻塞预热 + 晨雾平滑入场（不再用整块深色遮罩盖死画面）
        assertTrue(tg.contains("townBootDone") && tg.contains("introAnim") && tg.contains("TownNav.warmupForCurrentBlocker(state.scene)"))
        assertFalse("旧的 sceneFade 双层叠加不应残留", tg.contains("sceneFade"))
        assertTrue(tg.contains("worldLayerModifier") && tg.contains("introAnim.value"))
        assertTrue(tg.contains("TownNav.setGateBlockerForTier(tier)"))
        assertFalse("离开小镇不应再清空 extraBlocker 导致下次进入必重建网格", tg.contains("TownNav.extraBlocker = null"))

        val oldB = TownNav.extraBlocker
        val oldV = TownNav.extraBlockerVersion
        try {
            TownNav.extraBlocker = null
            TownNav.extraBlockerVersion = 0
            TownNav.setGateBlockerForTier(1)
            val b1 = TownNav.extraBlocker
            val v1 = TownNav.extraBlockerVersion
            assertNotNull(b1)
            TownNav.warmupForCurrentBlocker(TownScene.TOWN)
            TownNav.warmupForCurrentBlocker(TownScene.TOWN)
            // 重复进入同 tier 不更改 lambda 实例与版本号（缓存稳定命中）
            assertSame(b1, TownNav.extraBlocker)
            assertEquals(v1, TownNav.extraBlockerVersion)
            val path = TownNav.findPath(TownScene.TOWN, 236f, 182f, 300f, 190f)
            assertTrue(path.isNotEmpty())
            val last = path.last()
            assertTrue(kotlin.math.abs(last.first - 300f) < 30f)
            // 预加载与 A* 缓冲预热不抛异常
            TownNav.warmMainThreadAstarBuffers()
            TownNav.warmupBasic()
        } finally {
            TownNav.extraBlocker = oldB
            TownNav.extraBlockerVersion = oldV
        }
    }
}
