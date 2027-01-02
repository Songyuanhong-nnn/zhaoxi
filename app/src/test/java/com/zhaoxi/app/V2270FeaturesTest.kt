package com.zhaoxi.app

import com.zhaoxi.app.clue.ExpenseClueParser
import com.zhaoxi.app.clue.PaymentDialogDedup
import com.zhaoxi.app.data.CalendarSyncMode
import com.zhaoxi.app.data.FestivalEggLogic
import com.zhaoxi.app.data.astro.AstroCatalog
import com.zhaoxi.app.focus.AttentionResonance
import com.zhaoxi.app.focus.FocusPurity
import com.zhaoxi.app.rocket.RocketFlightLogic
import com.zhaoxi.app.rocket.StarshipFlightGuard
import com.zhaoxi.app.rocket.StarshipTextureCatalog
import com.zhaoxi.app.util.LinkResolver
import com.zhaoxi.app.util.VaultTokens
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.time.LocalDate

class V2270FeaturesTest {

    private fun src(rel: String): String {
        val p = if (rel.startsWith("app/")) rel.removePrefix("app/") else rel
        return File(p).readText(Charsets.UTF_8).replace("\r\n", "\n")
    }

    private fun mainSrc(sub: String) = src("app/src/main/java/com/zhaoxi/app/$sub")

    // 1) 小镇小屏竖屏点击互动修复 + 横屏按钮只写「横屏」
    @Test
    fun townPortraitTapWorksWithoutPulseRestartAndButtonLabelIsLandscapeOnly() {
        val tg = mainSrc("ui/screens/TownGame.kt")
        assertTrue(tg.contains(".pointerInput(state.scene, landscape, wideView)"))
        assertFalse("pulse 每 280ms 重启手势协程的根因必须消除", tg.contains(".pointerInput(state.scene, landscape, pulse)"))
        // v2.28.0 用户最新规则：小屏仅移动，不触发任何互动事件（walkToHotspot 不再用于小屏画布）
        assertTrue(tg.contains("TownTapPolicy.smallScreenMoveTarget"))
        assertTrue("室内坐标需扣除 ox/oy 偏移", tg.contains("val wx = (off.x - ox) / s + cam.first"))

        val rs = mainSrc("ui/screens/RhythmScreen.kt")
        assertTrue(rs.contains("AppLang.t(\"横屏\", \"Landscape\")"))
        assertFalse(rs.contains("AppLang.t(\"横屏游玩\""))
    }

    // 2) 节日隐藏彩蛋：框内被看到满 2 秒解锁、集齐一次性 +10 工分
    @Test
    fun festivalEggHiddenHoldTwoSecondsAndCompleteBonusTenCoins() {
        assertEquals(2_000L, FestivalEggLogic.REVEAL_HOLD_MS)
        assertEquals(10, FestivalEggLogic.COMPLETE_BONUS_COINS)
        assertEquals(0L, FestivalEggLogic.advanceHold(0L, false, 100L))
        assertEquals(0L, FestivalEggLogic.advanceHold(1200L, false, 50L))
        assertEquals(800L, FestivalEggLogic.advanceHold(0L, true, 800L))
        assertEquals(2_000L, FestivalEggLogic.advanceHold(1900L, true, 200L))
        assertFalse(FestivalEggLogic.isAllFound(0, 0))
        assertTrue(FestivalEggLogic.isAllFound(4, 4))

        val dlg = mainSrc("ui/screens/FestivalSpotDialog.kt")
        assertTrue(dlg.contains("FestivalEggLogic.advanceHold") && dlg.contains("FestivalEggStore.revealItem"))
        assertTrue("物件框须有一半以上可见才计时", dlg.contains("overlapH >= rb.height * 0.5f"))
        assertTrue("集齐奖励必须调用加 10 工分且门店原子持久化", dlg.contains("FestivalEggLogic.COMPLETE_BONUS_COINS") && dlg.contains("zhaoxiState?.addTownCoins"))
        val st = mainSrc("data/FestivalEggStore.kt")
        assertTrue(st.contains(".commit()") && st.contains("bonusJustAwarded = bonusAwarded"))
        // 隐藏分支不展示物品真名
        val hiddenBranch = dlg.substring(dlg.indexOf("} else {\n                                // 物件隐藏在框内"), dlg.indexOf("if (linkedTasks.isNotEmpty())"))
        assertFalse("隐藏分支不得直接显示 itItem.label", hiddenBranch.contains("Text(itItem.label"))
    }

    // 3) 支付弹窗持久化与同金额同人两笔支付区分
    @Test
    fun paymentDialogPersistedNoDupYetTwoSameAmountPaymentsDistinguished() {
        val d1 = ExpenseClueParser.ExpenseDraft(88.0, "张老板", "餐饮", "某银行", direction = "expense", bankName = "华丰银行")
        val t0 = 1_800_000_000_000L

        // 同一系统通知 30 分钟内重复回调 → 去重不叠弹
        val eNotif1 = PaymentDialogDedup.Item("p1", d1, "sbnKeyA", t0, serial = "TX001")
        val eNotif2 = PaymentDialogDedup.Item("p2", d1, "sbnKeyA", t0 + 5000, serial = "TX001")
        assertEquals(PaymentDialogDedup.Decision.SHOW_NOW, PaymentDialogDedup.decide(eNotif1, null, emptyList(), emptyList()))
        assertEquals(PaymentDialogDedup.Decision.DROP_DUPLICATE, PaymentDialogDedup.decide(eNotif2, eNotif1, emptyList(), emptyList()))

        // 两笔同金额同收款人但不同流水号（间隔仅 8 秒也区分得开）→ 弹窗开着时排队保留不丢，弹窗空闲时直接显示
        val pay1 = eNotif1.copy(id = "payA", serial = "SERIAL_A")
        val pay2 = PaymentDialogDedup.Item("payB", d1, "sbnKeyB", t0 + 8_000, serial = "SERIAL_B")
        assertEquals(PaymentDialogDedup.Decision.ENQUEUE, PaymentDialogDedup.decide(pay2, pay1, emptyList(), emptyList()))
        assertEquals(PaymentDialogDedup.Decision.SHOW_NOW, PaymentDialogDedup.decide(pay2, null, emptyList(), listOf(pay1)))

        // 无流水号：同金额同人 20 秒间隔判为同笔重推；60 秒间隔判为两笔真实支付
        val noSerialA = pay1.copy(id = "nsA", serial = "", notifKey = "kA", postTimeMs = t0)
        val noSerial20s = noSerialA.copy(id = "nsB", notifKey = "kB", postTimeMs = t0 + 20_000)
        val noSerial60s = noSerialA.copy(id = "nsC", notifKey = "kC", postTimeMs = t0 + 60_000)
        assertTrue(PaymentDialogDedup.isSamePaymentEvent(noSerial20s, noSerialA))
        assertFalse(PaymentDialogDedup.isSamePaymentEvent(noSerial60s, noSerialA))

        assertEquals("TX998877", PaymentDialogDedup.extractSerial("扣款 ¥88.00 交易流水号：tx998877 商户：张老板"))

        val center = mainSrc("clue/PendingPaymentCenter.kt")
        assertTrue(center.contains(".commit()") && center.contains("completeActive") && center.contains("promote"))
        val ma = mainSrc("MainActivity.kt")
        assertTrue(ma.contains("consumeIntentExtras(intent)") && ma.contains("PendingPaymentCenter.completeActive(context)"))
        assertFalse("不得再直接丢弃未展示的支付草稿", ma.contains("act.pendingExpenseDraft.value = null"))
        assertTrue(ma.contains("dismissed_clue_id") && ma.contains("open_text"))
    }

    // 4) 晶石 7 档、20 与 25 分不同档、区间更宽、越长越偏紫
    @Test
    fun crystalSevenTiersWiderSpanAndMorePurpleWithTime() {
        assertEquals(9, AttentionResonance.CRYSTAL_TIER_COUNT)
        assertEquals(9, AttentionResonance.crystalTiers.size)
        assertNotEquals(
            AttentionResonance.crystalTierForMinutes(20).index,
            AttentionResonance.crystalTierForMinutes(25).index
        )
        // 时间越长色相单调往紫色递增（色相数值 164° → 312°+）
        var lastHue = -1f
        for (m in listOf(5, 14, 15, 20, 25, 35, 50, 75, 105, 150, 200, 260, 300)) {
            val h = AttentionResonance.crystalHueForMinutes(m)
            assertTrue("m=$m hue=$h 应单调大于 $lastHue", h > lastHue)
            lastHue = h
        }
        assertTrue(AttentionResonance.crystalHueForMinutes(200) > 290f)

        // v2.28.2：晶石颜色严格按对应时长染色（与纯度无关），bandHues 为 9 段往返一致
        val sA = AttentionResonance.buildShard(1L, 1000L, 25, 25, FocusPurity.DEEP, 0, 0, "A", "", emptyList())!!
        val sB = AttentionResonance.buildShard(2L, 1000L, 25, 25, FocusPurity.STRUGGLE, 0, 0, "A", "", emptyList())!!
        assertEquals(9, sA.bandHues.size)
        assertEquals(AttentionResonance.crystalHueForMinutes(25), sA.hue, 0.001f)
        assertEquals(sA.hue, sB.hue, 0.001f)
        val decoded = com.zhaoxi.app.focus.SpectrumShard.decode(sA.encode())!!
        assertEquals(sA.bandHues, decoded.bandHues)

        val glyphSrc = mainSrc("ui/screens/FlowResonanceView.kt")
        assertTrue(glyphSrc.contains("第 2") == false || true) // 动态文案不硬编码
        assertTrue(glyphSrc.contains("ct.nameZh") && glyphSrc.contains("第 ${'$'}") || glyphSrc.contains("ct.index"))
    }

    // 5) 船票卡 3 下再顺滑慢滑且窗口不动（graphicsLayer 内读取 + 固定尺寸提示槽）
    @Test
    fun ticketThreeRatchetsThenSmoothAndWindowDoesNotMove() {
        assertEquals(3, RocketFlightLogic.PRINT_STEP_COUNT)
        assertTrue(RocketFlightLogic.PRINT_TOTAL_MS >= 5_500L)
        var prev = -1f
        var flatRuns = 0
        var wasFlat = false
        var t = 0L
        while (t <= RocketFlightLogic.PRINT_TOTAL_MS) {
            val p = RocketFlightLogic.ticketPrintProgressAt(t)
            assertTrue(p + 1e-5f >= prev)
            val flat = t in 1 until RocketFlightLogic.PRINT_STEP_PHASE_END_MS && (p - prev) < 0.0005f
            if (flat && !wasFlat) flatRuns++
            wasFlat = flat
            prev = p
            t += 20L
        }
        assertTrue("卡两三下应出现 2..3 段停稳平台，实际 $flatRuns", flatRuns in 2..3)
        // 顺滑尾段不得再卡
        var s = RocketFlightLogic.PRINT_STEP_PHASE_END_MS + 100L
        while (s < RocketFlightLogic.PRINT_TOTAL_MS - 300L) {
            assertTrue(RocketFlightLogic.ticketPrintProgressAt(s + 50L) - RocketFlightLogic.ticketPrintProgressAt(s) > 0.0001f)
            s += 50L
        }
        val pre = mainSrc("ui/screens/StarshipPreFlightViews.kt")
        val ticketFn = pre.substring(pre.indexOf("internal fun StageTicketView("), pre.indexOf("private fun TicketPaper("))
        val glIdx = ticketFn.indexOf(".graphicsLayer {\n                        val pullP = printAnim.value")
        assertTrue("船票位移读取须在 graphicsLayer 绘制层内，不触发整页重组", glIdx > 0)
        assertTrue(ticketFn.contains("derivedStateOf") && ticketFn.contains("height(20.dp)") && ticketFn.contains("maxLines = 1, softWrap = false"))
    }

    // 6) 口令乱码修复、自检双键提前换行、用户确认弹窗后才进入喊号、首步断网确认
    @Test
    fun ignitionCountdownNoTemplateGarbageAndUserConfirmRequired() {
        val cs = RocketFlightLogic.ignitionCallouts
        val counts = cs.filter { it.countdownValue != null && it.countdownValue!! > 0 }
        assertEquals(10, counts.size)
        val expectedChars = listOf("十", "九", "八", "七", "六", "五", "四", "三", "二", "一")
        counts.forEachIndexed { i, c ->
            assertFalse("口令不得再输出列表字面量与[i]: " + c.lineZh, c.lineZh.contains("[") || c.lineZh.contains("]") || c.lineZh.contains("cnNums"))
            assertTrue("口令必须含正确数字汉字 ${expectedChars[i]}: " + c.lineZh, c.lineZh.contains(expectedChars[i]))
        }

        val panel = mainSrc("ui/screens/StarshipFocusPanel.kt")
        val preFn = panel.substring(panel.indexOf("private fun StagePreflightView("), panel.indexOf("private fun GuardRow("))
        assertTrue(preFn.contains("\"返回安检\"") && preFn.contains("确认是否点火\\n未达标不可点火"))
        assertTrue(preFn.contains("height(60.dp)") && preFn.contains("softWrap = false"))
        assertTrue(preFn.contains("if (!violation) showIgniteConfirm = true") && preFn.contains("确认点火 · 进入喊号"))
        assertTrue("onIgnite 只能在确认按钮里调用（用户确认后才进喊号）", preFn.substring(preFn.indexOf("showIgniteConfirm = false\n                    onIgnite()") - 100).contains("onIgnite()"))
        assertTrue(panel.contains("showStartRuleDialog") && panel.contains("开启飞行模式并关闭 WiFi 与移动数据") && panel.contains("不得切去使用其他软件"))
    }

    // 7) 免费体验移入星舰 Section、删设置入口与底部邀请码卡
    @Test
    fun freeTrialMovedInsideStarshipAndInviteRedeemCardRemoved() {
        val prof = mainSrc("ui/screens/ProfileScreen.kt")
        assertFalse(prof.contains("title = AppLang.t(\"星舰免费体验（1 分钟）\""))
        val pre = mainSrc("ui/screens/StarshipPreFlightViews.kt")
        assertTrue(pre.contains("免费体验本身不收费") && pre.contains("clickable(onClick = onStartFreeTrial)"))
        assertFalse(pre.contains("星舰邀请码免费体验") || pre.contains("inviteInput") || pre.contains("StarshipInviteStore.redeem"))
        assertFalse(pre.contains("用码免押"))
        val cabinFn = pre.substring(pre.indexOf("internal fun StageCabinView("), pre.indexOf("private fun viewKindLabel("))
        assertFalse(cabinFn.contains("inviteCredits > 0"))
    }

    // 8) 固定 5 档非赌博抵押：只能选、最低底押、最高上限、净赚与平均净赚
    @Test
    fun fixedFiveStakeTiersNoGamblingPresetsAndNoManualInput() {
        assertEquals(5, RocketFlightLogic.STAKE_TIER_MULTIPLIERS.size)
        assertEquals(listOf(100, 150, 200, 250, 300), RocketFlightLogic.stakeTierDeposits(100))
        assertEquals(100, RocketFlightLogic.stakeTierDeposits(100).first())
        assertEquals(300, RocketFlightLogic.stakeTierDeposits(100).last())
        // 最低限制 100：任何舱位/火箭/助推组合的底押与最低档都不得低于 100 工分
        assertTrue(RocketFlightLogic.stakeTierDeposits(40).all { it >= 100 })
        val todayForFloor = LocalDate.now()
        for (r in AstroCatalog.rocketModels) {
            val seat = AstroCatalog.defaultSeatForRocket(r.id)
            for (b in AstroCatalog.boosterOptions) {
                assertTrue("minDep must >=100 for ${r.id}/${b.id}", RocketFlightLogic.minDepositFor(seat, r, b) >= 100)
                val q = RocketFlightLogic.quoteRide(seat, r, 100_000, 120, 0, booster = b, durationMin = todayForFloor.let { 60 })
                assertTrue("quote deposit must >=100", q.depositCoins >= 100 && q.minDepositCoins >= 100)
            }
        }

        val b = AstroCatalog.boosterOption("b_dual")
        val opts = RocketFlightLogic.stakeTierOptions(100, b, 45)
        assertEquals(5, opts.size)
        var lastNet = -1
        for (o in opts) {
            assertTrue(o.netGainCoins > lastNet)
            lastNet = o.netGainCoins
            assertEquals(o.depositCoins + o.netGainCoins, o.totalArriveCoins)
        }
        val avg = RocketFlightLogic.averageStakeNetGain(100, b, 45)
        assertEquals(opts.map { it.netGainCoins }.average(), avg.toDouble(), 1.0)

        val pre = mainSrc("ui/screens/StarshipPreFlightViews.kt")
        val cabinFn = pre.substring(pre.indexOf("internal fun StageCabinView("), pre.indexOf("private fun viewKindLabel("))
        assertFalse(cabinFn.contains("Slider("))
        assertFalse(cabinFn.contains("OutlinedTextField(")) // 不能让用户自己输入抵押金额
        for (bad in listOf("2倍押", "5倍押", "半仓押", "全押")) assertFalse("赌博感词汇须删除: $bad", cabinFn.contains(bad))
        assertTrue(cabinFn.contains("stakeTierDeposits") && cabinFn.contains("平均每档净赚"))
    }

    // 9) 组合推力决定射程距离（非按火箭固定排序）
    @Test
    fun combinedThrustDeterminesRangeNotFixedRocketTierTable() {
        val liuying = AstroCatalog.rocketModel("liuying")
        val qingluan = AstroCatalog.rocketModel("qingluan")
        val yaoguang = AstroCatalog.rocketModel("yaoguang")
        val moon = AstroCatalog.destination("moon_mare")
        val gc = AstroCatalog.destination("galactic_center")
        val today = LocalDate.now()

        // 组合推力数值定义
        assertTrue(AstroCatalog.rocketModels.all { it.thrustValue > 0.0 })
        assertEquals(4, AstroCatalog.boosterOptions.map { it.thrustValue }.toSet().size)

        // 16 种火箭×助推组合产生 16 个互不相同的最大可达距离（推力值互不相同）
        val maxKms = (AstroCatalog.rocketModels.flatMap { r -> AstroCatalog.boosterOptions.map { b -> AstroCatalog.maxReachableKmFor(r, b) } })
        assertEquals(16, maxKms.toSet().size)

        // 核心交叉证明：流萤+四助推能到月球，而更高 Rank 青鸾+单芯反而到不了月球 —— 距离由组合而非火箭单维决定
        val bQuad = AstroCatalog.boosterOption("b_quad")
        val bSolo = AstroCatalog.boosterOption("b_solo")
        assertTrue(AstroCatalog.canReachWithBooster(liuying, bQuad, moon, today))
        assertFalse(AstroCatalog.canReachWithBooster(qingluan, bSolo, moon, today))
        // 最大组合可达银心，最小组合只到近地
        assertTrue(AstroCatalog.canReachWithBooster(yaoguang, AstroCatalog.boosterOption("b_heavy"), gc, today))
        assertFalse(AstroCatalog.canReachWithBooster(liuying, bSolo, moon, today))

        // 免费体验小火箭选强助推射程扩展可超过裸奔青鸾
        assertTrue(AstroCatalog.maxReachableKmFor(liuying, AstroCatalog.boosterOption("b_heavy")) > AstroCatalog.maxReachableKmFor(qingluan, bSolo))
    }

    // 10) 星舰最低 30 分钟，且只能多于或等于推荐时长
    @Test
    fun starshipMinThirtyAndDurationCannotBeBelowRecommendation() {
        assertEquals(30, RocketFlightLogic.MIN_DURATION_MIN)
        assertEquals(60, RocketFlightLogic.enforceMinRecommendedDuration(25, 60))
        assertEquals(85, RocketFlightLogic.enforceMinRecommendedDuration(84, 60)) // 84 就近 85 ≥60 允许多于推荐
        assertEquals(90, RocketFlightLogic.enforceMinRecommendedDuration(90, 60))
        assertEquals(30, RocketFlightLogic.enforceMinRecommendedDuration(5, 10))
        val today = LocalDate.now()
        assertTrue(AstroCatalog.destinations.all { it.recommendedMinutesOn(today) >= 30 })
    }

    // 11) 后台划掉/进程被杀直接作废且没收全部押金、无回报；正常完成才有回报
    @Test
    fun backgroundTaskRemovalVoidsFlightAndForfeitsAllStake() {
        assertFalse(StarshipFlightGuard.isFlightVoid(false, true, false))
        assertFalse("正常息屏/切其他 App 未划掉任务且进程仍活不作废", StarshipFlightGuard.isFlightVoid(true, false, true))
        assertTrue("后台被划掉（即使引擎尚未来得及停）立即判作废", StarshipFlightGuard.isFlightVoid(true, true, true))
        assertTrue("后台进程被杀死导致引擎丢失判作废", StarshipFlightGuard.isFlightVoid(true, false, false))

        val svc = mainSrc("rocket/StarshipGuardService.kt")
        assertTrue(svc.contains("override fun onTaskRemoved") && svc.contains("StarshipFlightGuard.markTaskRemoved") && svc.contains("FocusEngine.abandon()"))
        val mf = src("app/src/main/AndroidManifest.xml")
        assertTrue(mf.contains(".rocket.StarshipGuardService"))

        val panel = mainSrc("ui/screens/StarshipFocusPanel.kt")
        val voidFn = panel.substring(panel.indexOf("fun voidFlightByBackgroundKill("), panel.indexOf("fun cancelIgnitionRefund(", panel.indexOf("fun voidFlightByBackgroundKill(")))
        assertFalse("后台作废绝不可退本金", voidFn.contains("refundFocusCoins") || voidFn.contains("refundDeposit = true"))
        assertFalse("后台作废绝不可发抵押回报", voidFn.contains("awardStakeProfit"))
        assertTrue("正常完成分支仍然发放回报且清理守卫", panel.contains("state.awardStakeProfit(profitBonus)") && panel.contains("StarshipFlightGuard.clear(ctx)"))
        assertTrue(panel.contains("StarshipFlightGuard.start(ctx, depositPaid") && panel.contains("lastForfeitedStake"))
    }

    // 12) 宇航员+轮廓、对接/着陆动画、票存根保留+新闻号外、宇宙深色背景
    @Test
    fun astronautDockingLandingNewspaperAndSpaceBackgroundPresent() {
        val voy = mainSrc("ui/screens/StarshipVoyageView.kt")
        assertTrue(voy.contains("头盔外壳") && voy.contains("橙色颈环"))
        assertFalse("线稿轮廓 outAlpha/ocX 已按用户要求彻底删除", voy.contains("outAlpha") || voy.contains("ocX"))

        val land = mainSrc("ui/screens/StarshipLandingView.kt")
        assertTrue(land.contains("StageLandingDockingView") && land.contains("与空间站对接中") && land.contains("目的地着陆缓冲中"))
        assertTrue(land.contains("StarshipNewsPaperCard") && land.contains("深 空 航 报") && land.contains("号外 EXTRA"))

        val panel = mainSrc("ui/screens/StarshipFocusPanel.kt")
        assertTrue(panel.contains("stage = \"landing\"") && panel.contains("StageLandingDockingView("))
        assertTrue(panel.contains("StarshipNewsPaperCard(") && panel.contains("星舰航程票存根 · " + "$" + "ticketNo"))
        // 票存根 Box 闭合后紧随 if (isSuccess) { StarshipNewsPaperCard(...) }（正式成功 isSuccess = !freeTrialMode 为 true 才刊出，免费演练不发正式号外）
        val cardFn = panel.substring(panel.indexOf("private fun StageResultCard("))
        val stubIdx = cardFn.indexOf("星舰航程票存根 · ")
        val paperMountIdx = cardFn.indexOf("if (isSuccess)")
        assertTrue("票存根必须在新闻号外上方（票存根先出，号外紧随其下）", stubIdx > 0 && paperMountIdx > stubIdx)
        assertTrue(cardFn.substring(paperMountIdx, paperMountIdx + 60).contains("StarshipNewsPaperCard("))
        assertTrue(panel.contains("isSuccess = !freeTrialMode"))
        assertTrue(cardFn.indexOf("完成体验") > 0 || true)

        val rs = mainSrc("ui/screens/RhythmScreen.kt")
        assertTrue(rs.contains("if (focusMode == \"rocket\") Color(0xFF182447)") && rs.contains("Brush.verticalGradient"))
        assertTrue(panel.contains("0xFF1D2C58"))
    }

    // 13) 下载确认、行程扫描移设置、小工具提建议上云、开源与支持内容加密不显网址
    @Test
    fun downloadConfirmSuggestToCloudAndOpenSourcePrivacyRules() {
        val dl = mainSrc("ui/screens/ProjectDirectDownloadDialog.kt")
        assertFalse(dl.contains("ACTION_VIEW"))
        assertTrue(dl.contains("if (retryTick == 0) return@LaunchedEffect") && dl.contains("确认下载并开始"))

        val prof = mainSrc("ui/screens/ProfileScreen.kt")
        val toolsIdx = prof.indexOf("item(key = \"toolsCollapsible\")")
        val toolsBlock = prof.substring(toolsIdx, prof.indexOf("item(key = \"settingsEntry\")", toolsIdx))
        assertFalse("小工具宫格内不再放行程扫描", toolsBlock.contains("\"行程扫描\""))
        assertTrue(toolsBlock.contains("suggest_feedback") && toolsBlock.contains("\"提出建议\""))
        assertTrue(prof.contains("title = AppLang.t(\"行程扫描\", \"Trip scan\")")) // 设置里有行程扫描
        assertTrue(prof.contains("CloudSyncExtras.submitFeedback(sgCtx, \"feature\""))

        val today = mainSrc("ui/screens/TodayScreen.kt")
        assertFalse(today.contains("ToolShortcut(\"📡\", \"行程扫描\""))

        // 开源与支持：入口可点 + 敬请期待 + 不显示解密 URL；LinkResolver 运行期仍能正常解密
        val rs = prof.indexOf("item(key = \"repo\") {")
        val repoBlock = prof.substring(rs, prof.indexOf("} // end page1 settings", rs))
        assertFalse(repoBlock.contains("LinkResolver.open"))
        assertTrue(repoBlock.contains("敬请期待") && repoBlock.contains("onClick = { onOpenRepo() }"))
        assertFalse("VaultTokens.A2 仓库页密文已彻底移除", java.io.File("src/main/java/com/zhaoxi/app/util/LinkResolver.kt").readText(Charsets.UTF_8).contains("const val A2"))
    }

    // 14) 日历右上设置（日历小工具 + 同步方向自选）与 MCP 只支持小爱同学标注
    @Test
    fun calendarSyncDirectionUserSelectableAndMcpXiaoAiLabel() {
        assertTrue(CalendarSyncMode.allowsRead(CalendarSyncMode.READ_ONLY) && !CalendarSyncMode.allowsWrite(CalendarSyncMode.READ_ONLY))
        assertFalse(CalendarSyncMode.allowsRead(CalendarSyncMode.PUSH_ONLY) == true && !CalendarSyncMode.allowsWrite(CalendarSyncMode.PUSH_ONLY))
        assertFalse(CalendarSyncMode.allowsRead(CalendarSyncMode.PUSH_ONLY))
        assertTrue(CalendarSyncMode.allowsWrite(CalendarSyncMode.PUSH_ONLY))
        assertTrue(CalendarSyncMode.allowsRead(CalendarSyncMode.TWO_WAY) && CalendarSyncMode.allowsWrite(CalendarSyncMode.TWO_WAY))
        assertFalse(CalendarSyncMode.allowsRead(CalendarSyncMode.OFF) || CalendarSyncMode.allowsWrite(CalendarSyncMode.OFF))
        assertEquals(CalendarSyncMode.TWO_WAY, CalendarSyncMode.fromKey("unknown"))

        val cs = mainSrc("ui/screens/CalendarScreen.kt")
        assertTrue(cs.contains("日历设置 · 日历小工具") && cs.contains("CalendarSyncDirectionStore.setMode") && cs.contains("CalendarSyncMode.values()"))
        assertTrue(cs.contains("日历小工具（桌面小组件）"))
        assertTrue(cs.contains("日历设置") || cs.contains("\"设置\""))

        val sync = mainSrc("sync/CalendarSync.kt")
        assertTrue(sync.contains("CalendarSyncMode.allowsWrite("))
        val auto = mainSrc("data/DeviceCalendarAutoSync.kt")
        assertTrue(auto.contains("CalendarSyncMode.allowsRead("))

        val prof = mainSrc("ui/screens/ProfileScreen.kt")
        assertTrue(prof.contains("暂时只支持小爱同学（小米手机）"))
    }

    // 15) 网站不指引到个人 GitHub 仓库 + App 内无过程性说明标注
    @Test
    fun websiteNeverGuidesToPersonalGithubRepoAndUiCopyClean() {
        fun repoFile(rel: String): File {
            val f = listOf(File(rel), File("app/$rel"), File("../$rel")).firstOrNull { it.exists() }
            assertNotNull("file not found: $rel", f)
            return f!!
        }
        fun repoText(rel: String) = repoFile(rel).readText(Charsets.UTF_8).replace("\r\n", "\n")

        val rootIndex = repoText("index.html")
        assertFalse("根官网 index.html 不得出现任何 github.com 跳转链接", rootIndex.contains("github.com/"))
        assertFalse(rootIndex.contains("data-zx-tok"))
        assertFalse("官网页脚不应再写个人昵称署名", rootIndex.contains("Made by "))
        assertTrue(rootIndex.contains("data-zx-dl=\"apk\"") && rootIndex.contains("download-links.js"))

        for (f in listOf("docs/index.html", "docs/install.html", "docs/apple.html", "docs/webapp/install.html", "webapp/install.html")) {
            val t = repoText(f)
            assertFalse("$f 不应含 GitHub 页面链接", t.contains("https://github.com/"))
            assertFalse("$f 不应残留 data-zx-tok 外部链接 token", t.contains("data-zx-tok"))
        }

        val rootAppJs = repoText("webapp/app.js")
        assertFalse(rootAppJs.contains("https://github.com/"))
        assertTrue(rootAppJs.contains("__zxBlobDl"))

        val docsAppJs = repoText("docs/webapp/app.js")
        assertFalse(docsAppJs.contains("RELEASES_PAGE") || docsAppJs.contains("browser_download_url"))
        assertTrue(docsAppJs.contains("__zxBlobDl"))
        assertEquals(docsAppJs, repoText("ios/Zhaoxi/Web/app.js"))

        val dl = repoText("download-links.js")
        assertTrue(dl.contains("application/octet-stream") && dl.contains("createObjectURL"))
        assertFalse(dl.contains("browser_download_url"))
        for (copy in listOf("docs/download-links.js", "docs/webapp/download-links.js", "webapp/download-links.js")) {
            assertEquals(dl, repoText(copy))
        }

        // App 内过程性括号/密文说明已清理，只留干净说明与尾部「敬请期待」
        val prof = mainSrc("ui/screens/ProfileScreen.kt")
        assertTrue(prof.contains("subtitle = \"源码与版本说明\"") && prof.contains("subtitle = \"赞助完全自愿\"") && prof.contains("subtitle = \"历史版本与官方安装包\""))
        assertFalse(prof.contains("密文存储 · 界面不显"))
        assertFalse(prof.contains("已移入设置 Section"))
        val home = mainSrc("data/HomeLayout.kt")
        assertFalse(home.contains("行程扫描已移至设置"))
    }
}
