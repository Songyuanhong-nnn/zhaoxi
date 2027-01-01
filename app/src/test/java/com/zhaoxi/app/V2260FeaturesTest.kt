package com.zhaoxi.app

import com.zhaoxi.app.data.ProcessSchedule
import com.zhaoxi.app.data.ScheduleDedup
import com.zhaoxi.app.data.TaskItem
import com.zhaoxi.app.data.TaskType
import com.zhaoxi.app.data.astro.AstroCatalog
import com.zhaoxi.app.focus.FocusResult
import com.zhaoxi.app.focus.FocusTaskPicker
import com.zhaoxi.app.rocket.RocketFlightLogic
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.pow

class V2260FeaturesTest {
    private fun readSrc(rel: String): String {
        val p = if (rel.startsWith("app/")) rel.removePrefix("app/") else rel
        return File(p).readText(Charsets.UTF_8).replace("\r\n", "\n")
    }

    // 1) 圆角船票：先一卡一卡机械步进（有明显停顿平台），再顺滑吐出，且整体放慢
    @Test
    fun roundedTicketPrintsStepByStepThenSmoothlyAndSlower() {
        assertTrue("打印总时长需明显放慢（>3.6s）", RocketFlightLogic.PRINT_TOTAL_MS >= 3_600L)
        assertEquals(0f, RocketFlightLogic.ticketPrintProgressAt(0L), 0.0001f)
        assertEquals(1f, RocketFlightLogic.ticketPrintProgressAt(RocketFlightLogic.PRINT_TOTAL_MS), 0.0001f)
        assertEquals(1f, RocketFlightLogic.ticketPrintProgressAt(99_999L), 0.0001f)

        var prev = -1f
        var t = 0L
        var flatCount = 0
        var prevFlat = false
        while (t <= RocketFlightLogic.PRINT_TOTAL_MS) {
            val p = RocketFlightLogic.ticketPrintProgressAt(t)
            assertTrue("走纸进度必须单调不减（t=$t p=$p prev=$prev）", p + 1e-5f >= prev)
            val flat = t < RocketFlightLogic.PRINT_STEP_PHASE_END_MS && (p - prev) < 0.0005f && t > 0L
            if (flat && !prevFlat) flatCount++
            prevFlat = flat
            prev = p
            t += 20L
        }
        assertTrue("步进段必须出现卡 3 下的机械停稳平台（实测 $flatCount 段，期望 2..3）", flatCount in 2..3)

        // 后段顺滑连续：每隔 40ms 都应前进，没有停格平台
        var st = RocketFlightLogic.PRINT_STEP_PHASE_END_MS + 80L
        while (st < RocketFlightLogic.PRINT_TOTAL_MS - 200L) {
            val a = RocketFlightLogic.ticketPrintProgressAt(st)
            val b = RocketFlightLogic.ticketPrintProgressAt(st + 40L)
            assertTrue("顺滑段不得一卡一卡（st=$st）", b - a > 0.0002f)
            st += 40L
        }
        assertTrue(RocketFlightLogic.printerKickAt(500L) >= 0f)

        val pre = readSrc("app/src/main/java/com/zhaoxi/app/ui/screens/StarshipPreFlightViews.kt")
        val paperFn = pre.substring(pre.indexOf("private fun TicketPaper("))
        assertTrue("船票纸本体必须有圆角裁剪与圆角边框", paperFn.contains("clip(RoundedCornerShape(16.dp))") && paperFn.contains("RoundedCornerShape(16.dp)"))
        assertTrue(pre.contains("ticketPrintProgressAt(elapsed)") && pre.contains("translationY = -(size.height * (1f - pullP))"))
        assertTrue(paperFn.indexOf("乘客代号") in 1 until paperFn.indexOf("dest.nameZh"))
    }

    // 2) 四款火箭、四种助推任选，都需要工分抵押；第二步押越多赚越多、失败全没
    @Test
    fun fourRocketsFourBoostersAndProgressiveStakeReturns() {
        val rockets = AstroCatalog.rocketModels
        assertEquals(4, rockets.size)
        assertTrue(rockets.none { it.isTrialRocket })
        assertTrue(rockets.all { AstroCatalog.minSeatDepositForRocket(it) >= 10 })

        val boosters = AstroCatalog.boosterOptions
        assertEquals(4, boosters.size)
        assertEquals(listOf(0, 2, 4, 6), boosters.map { it.boosterCount })
        assertEquals(boosters.map { it.id }.toSet().size, boosters.size)
        // applyTo 后外观助推数、尾焰与射程随助推变化，上限不突破 12 档
        val r0 = rockets[0]
        val applied = boosters[3].applyTo(r0)
        assertEquals(6, applied.boosterCount)
        assertTrue(applied.maxRangeBand >= r0.maxRangeBand)

        // 四款火箭默认报价全部为 NORMAL_DEPOSIT 且押金 >0（含原流萤），工分够即可出票
        for (r in rockets) {
            val seat = AstroCatalog.defaultSeatForRocket(r.id)
            val q = RocketFlightLogic.quoteRide(seat, r, userCoins = 10_000, totalFocusMinutes = 60, inviteCredits = 0)
            assertEquals(r.id, RocketFlightLogic.TicketMode.NORMAL_DEPOSIT, q.mode)
            assertTrue(r.id, q.depositCoins >= 10 && q.canIssue)
            assertTrue(q.minDepositCoins >= 10)
            assertTrue(q.stakeProfitCoins > 0)
            assertEquals(q.depositCoins + q.stakeProfitCoins + q.focusRewardCoins, q.totalArriveGainCoins)
        }

        // 第二步抵押越多，回报与总回账严格越多（全单调区间）
        val b = AstroCatalog.boosterOption("b_dual")
        val samples = listOf(10, 40, 100, 200, 300, 500, 800, 1200, 2000, 3000)
        var lastProfit = -1
        for (d in samples) {
            val p = RocketFlightLogic.stakeProfitFor(d, b)
            assertTrue("d=$d profit=$p last=$lastProfit", p > lastProfit)
            lastProfit = p
        }
        // 边际收益率递增（重仓比底押更划算）
        val lowRate = RocketFlightLogic.stakeProfitFor(100, b).toDouble() / 100
        val highRate = RocketFlightLogic.stakeProfitFor(2000, b).toDouble() / 2000
        assertTrue(highRate > lowRate)

        val seat = AstroCatalog.defaultSeatForRocket("chixiao")
        val r = AstroCatalog.rocketModel("chixiao")
        val small = RocketFlightLogic.quoteRide(seat, r, 10_000, 60, 0, customDeposit = 100)
        val big = RocketFlightLogic.quoteRide(seat, r, 10_000, 60, 0, customDeposit = 1500)
        assertTrue(big.totalArriveGainCoins - big.depositCoins > small.totalArriveGainCoins - small.depositCoins)
        assertTrue(big.depositCoins > small.depositCoins)
        assertTrue(small.explainZh.contains("失败"))

        // 低于底押自动按底押
        val belowMin = RocketFlightLogic.quoteRide(seat, r, 10_000, 60, 0, customDeposit = 1)
        assertEquals(belowMin.minDepositCoins, belowMin.depositCoins)
        // 工分不够不能出真票
        val tooPoor = RocketFlightLogic.quoteRide(seat, r, userCoins = belowMin.minDepositCoins - 1, totalFocusMinutes = 60, inviteCredits = 0)
        assertTrue(tooPoor.insufficient && !tooPoor.canIssue)
    }

    // 3) 设置页免费体验 1 分钟按钮：简版模型走全流程，对正式结果零影响（silent 全链路隔离）
    @Test
    fun settingsOneMinuteFreeTrialHasZeroImpactOnFormalStats() {
        val freeQ = RocketFlightLogic.quoteFreeTrial()
        assertEquals(RocketFlightLogic.TicketMode.FREE_TRIAL, freeQ.mode)
        assertEquals(0, freeQ.depositCoins)
        assertEquals(0, freeQ.stakeProfitCoins)
        assertEquals(0, freeQ.focusRewardCoins)
        assertEquals(0, freeQ.totalArriveGainCoins)
        assertTrue(freeQ.canIssue)

        val viaQuote = RocketFlightLogic.quoteRide(
            AstroCatalog.defaultSeatForRocket("liuying"), AstroCatalog.rocketModel("liuying"),
            userCoins = 0, totalFocusMinutes = 0, inviteCredits = 0, freeTrial = true, durationMin = 1
        )
        assertEquals(RocketFlightLogic.TicketMode.FREE_TRIAL, viaQuote.mode)
        assertEquals(0, viaQuote.depositCoins)
        assertEquals(1, RocketFlightLogic.FREE_TRIAL_DURATION_MIN)

        val fr = FocusResult(1, true, abandoned = true, silent = true)
        assertTrue(fr.silent && fr.abandoned)
        assertFalse(FocusResult(25, true, false).silent)

        val prof = readSrc("app/src/main/java/com/zhaoxi/app/ui/screens/ProfileScreen.kt")
        assertFalse("设置页里的星舰免费体验 SettingRow 已移除", prof.contains("title = AppLang.t(\"星舰免费体验（1 分钟）\""))
        val preViews = readSrc("app/src/main/java/com/zhaoxi/app/ui/screens/StarshipPreFlightViews.kt")
        assertTrue("免费体验入口移到星舰 Section 内部小卡直接触发", preViews.contains("星舰免费体验（1 分钟）") && preViews.contains("clickable(onClick = onStartFreeTrial)"))

        val fe = readSrc("app/src/main/java/com/zhaoxi/app/focus/FocusEngine.kt")
        assertTrue(fe.contains("sessionSilent") && fe.contains("silent: Boolean = false"))
        val ma = readSrc("app/src/main/java/com/zhaoxi/app/MainActivity.kt")
        assertTrue("主结算器遇到 silent 结果必须直接跳过 finishFocus", ma.contains("if (r.silent) return@LaunchedEffect"))
        val rs = readSrc("app/src/main/java/com/zhaoxi/app/ui/screens/RhythmScreen.kt")
        assertTrue("silent 不加宠物成长与委托", rs.contains("!r.abandoned && !r.silent") && rs.contains("StarshipTrialEntry.isPending"))
        val flow = readSrc("app/src/main/java/com/zhaoxi/app/ui/screens/FlowResonanceView.kt")
        assertFalse("silent 不弹晶石结算卡", flow.contains("if (session != null && !session.abandoned) {"))

        val panel = readSrc("app/src/main/java/com/zhaoxi/app/ui/screens/StarshipFocusPanel.kt")
        assertTrue(panel.contains("if (freeTrialMode) return") && panel.contains("silent = freeTrialMode") && panel.contains("StarshipTrialEntry.consume(ctx)"))
        assertTrue("体验前记录工分余额用于结果卡核对", panel.contains("trialStartCoins = state.data.focus.coins"))
    }

    // 4) 点火喊号程序：五战位口令 → 10..1 倒计时 → 点火轰鸣蓄力 → 然后才起飞
    @Test
    fun ignitionCalloutSequenceRunsBeforeLiftoff() {
        val cs = RocketFlightLogic.ignitionCallouts
        assertEquals(16, cs.size) // 5 口令 + 10 倒计时 + 1 点火
        assertTrue(cs.subList(0, 5).all { it.countdownValue == null && !it.isIgnite })
        assertEquals((10 downTo 1).toList(), cs.subList(5, 15).map { it.countdownValue })
        assertTrue(cs.last().isIgnite && cs.last().countdownValue == 0 && cs.last().lineZh.contains("点火"))
        for (i in 1 until cs.size) assertTrue(cs[i].startMs > cs[i - 1].startMs)
        assertTrue("点火喊完后需留轰鸣蓄力再起飞", RocketFlightLogic.IGNITION_TOTAL_MS > RocketFlightLogic.IGNITION_FIRE_MS)

        assertEquals(10, RocketFlightLogic.ignitionCountdownValueAt(RocketFlightLogic.IGNITION_COUNT_START_MS))
        assertEquals(1, RocketFlightLogic.ignitionCountdownValueAt(RocketFlightLogic.IGNITION_FIRE_MS - RocketFlightLogic.IGNITION_COUNT_STEP_MS))
        assertEquals(0, RocketFlightLogic.ignitionCountdownValueAt(RocketFlightLogic.IGNITION_FIRE_MS))
        assertNull(RocketFlightLogic.ignitionCountdownValueAt(RocketFlightLogic.IGNITION_TOTAL_MS))
        assertNull(RocketFlightLogic.ignitionCountdownValueAt(100L))

        val panel = readSrc("app/src/main/java/com/zhaoxi/app/ui/screens/StarshipFocusPanel.kt")
        val onIgniteIdx = panel.indexOf("onIgnite = {")
        val preEnd = panel.indexOf("StageIgnitionCalloutView(", onIgniteIdx)
        assertTrue(onIgniteIdx > 0 && preEnd > onIgniteIdx)
        val preOnIgniteBlock = panel.substring(onIgniteIdx, preEnd)
        assertFalse("preflight 点击点火按钮不能立即启动 FocusEngine，必须先喊号", preOnIgniteBlock.contains("FocusEngine.start("))
        assertTrue(preOnIgniteBlock.contains("stage = \"ignition\""))
        val ignIdx = panel.indexOf("\"ignition\" -> StageIgnitionCalloutView(")
        val ignToFlight = panel.substring(ignIdx, panel.indexOf("\"in_flight\" ->", ignIdx))
        assertTrue(ignToFlight.contains("onLiftoff = liftoff@{") && ignToFlight.contains("FocusEngine.start(effectiveDurationMin, true"))

        val ignView = readSrc("app/src/main/java/com/zhaoxi/app/ui/screens/StarshipIgnitionView.kt")
        assertTrue(ignView.contains("TextToSpeech") && ignView.contains("rememberUpdatedState(onLiftoff)") && !ignView.contains("1_000_000"))
    }

    // 5) 目的地扩充、距离区间均匀分档、时间随距离正比增长（且修复 1000 倍单位 bug）
    @Test
    fun destinationsMoreUniformBandsAndDistanceProportionalDuration() {
        val today = LocalDate.of(2027, 1, 2)
        val dests = AstroCatalog.destinations
        assertTrue("目的地数量需明显扩充（≥30）", dests.size >= 30)
        assertEquals(dests.size, dests.map { it.id }.toSet().size)
        assertTrue(dests.all { it.sourceUrl.startsWith("https://") })

        // 单位 bug 修复验证：天宫 390 km、ISS 420 km、月球 384,400 km，绝非数亿公里
        assertEquals(390.0, AstroCatalog.destination("tianhe").baseDistKm, 0.001)
        assertEquals(420.0, AstroCatalog.destination("iss").baseDistKm, 0.001)
        assertEquals(384_400.0, AstroCatalog.destination("moon_mare").distanceKmOn(today), 1.0)

        // D1–D12 每档都有目的地，且区间下界严格等比（10^1.3 倍），实现「均匀距离分档」
        for (b in 1..12) {
            assertTrue("距离档 D$b 应有目的地", dests.any { it.rangeBandOn(today) == b })
            if (b < 12) {
                val ratio = AstroCatalog.rangeBandLowerKm(b + 1) / AstroCatalog.rangeBandLowerKm(b)
                val expected = 10.0.pow(1.3)
                assertTrue(abs(ratio - expected) < 1e-6)
            }
        }

        // 时长随距离单调不减增长，且不再是清一色 25 分钟
        val sortedByKm = dests.sortedBy { it.distanceKmOn(today) }
        var lastMin = -1
        for (d in sortedByKm) {
            val m = d.recommendedMinutesOn(today)
            assertTrue("${d.nameZh} 推荐时长 $m 应 ≥ 前一个目的地 $lastMin", m >= lastMin)
            assertTrue("最低不少于 30 分钟: $m", m in 30..180)
            lastMin = m
        }
        val distinctRecs = sortedByKm.map { it.recommendedMinutesOn(today) }.toSet()
        assertTrue("推荐时长档位应丰富（≥10 种），实际 $distinctRecs", distinctRecs.size >= 10)
        assertTrue(AstroCatalog.suggestedMinutesForDistanceKm(390.0) >= 30)
        assertTrue(AstroCatalog.suggestedMinutesForDistanceKm(390.0) < AstroCatalog.suggestedMinutesForDistanceKm(384_400.0))
        assertTrue(AstroCatalog.suggestedMinutesForDistanceKm(384_400.0) < AstroCatalog.suggestedMinutesForDistanceKm(1.0e8))
        assertTrue(AstroCatalog.suggestedMinutesForDistanceKm(1.0e8) < AstroCatalog.suggestedMinutesForDistanceKm(4.25 * AstroCatalog.LY_KM))
        assertTrue(AstroCatalog.suggestedMinutesForDistanceKm(26670.0 * AstroCatalog.LY_KM) == 180)

        val panel = readSrc("app/src/main/java/com/zhaoxi/app/ui/screens/StarshipFocusPanel.kt")
        assertTrue("选择目的地时必须自动按距离更新建议时长", panel.contains("durationMin = AstroCatalog.destination(id).recommendedMinutesOn(today)"))
        val pre = readSrc("app/src/main/java/com/zhaoxi/app/ui/screens/StarshipPreFlightViews.kt")
        assertTrue(pre.contains("AstroCatalog.boosterOptions.forEach") && pre.contains("距离区间 D"))
    }

    // 6) 避免「跟你说（AI/输入/复制/提醒）的这个任务重复」
    private fun task(id: String, title: String, date: String = "2027-01-05", time: String? = "15:00", done: Boolean = false, source: String = "manual") =
        TaskItem(id = id, title = title, type = TaskType.TASK, date = date, time = time, done = done, source = source, itemKind = ProcessSchedule.KIND_TASK)

    @Test
    fun manualAndAssistantTasksNeverDuplicateSilentlyWhileExplicitKeepWorks() {
        val existing = listOf(task("e1", "交实验报告", time = "15:00", source = "manual"))

        // 换说法（加前缀、空格标点）的同槽任务被识别为重复
        val (ok1, sk1) = ScheduleDedup.partitionDuplicates(existing, listOf(task("n1", "下午提醒我交实验报告", time = null)))
        assertEquals(0, ok1.size)
        assertEquals(1, sk1.size)

        // 同一批次内部重复也拦截
        val (ok2, sk2) = ScheduleDedup.partitionDuplicates(emptyList(), listOf(task("b1", "带沐浴露"), task("b2", "带沐浴露")))
        assertEquals(1, ok2.size)
        assertEquals(1, sk2.size)

        // 冲突弹窗显式选「都保留」的条目可放行，其余重复仍被拦
        val (ok3, sk3) = ScheduleDedup.partitionDuplicates(
            existing,
            listOf(task("k1", "交实验报告"), task("k2", "交实验报告")),
            forceKeepIds = setOf("k1")
        )
        assertEquals(listOf("k1"), ok3.map { it.id })
        assertEquals(listOf("k2"), sk3.map { it.id })

        // 已完成旧任务不阻止再次创建同名任务；不同具体时间点不判重
        val doneExisting = listOf(task("d1", "交实验报告", done = true))
        assertEquals(1, ScheduleDedup.partitionDuplicates(doneExisting, listOf(task("n2", "交实验报告"))).first.size)
        assertEquals(1, ScheduleDedup.partitionDuplicates(existing, listOf(task("n3", "交实验报告", time = "19:30"))).first.size)

        // 专注抽题池不重复出现同一事项
        val today = LocalDate.of(2027, 1, 5)
        val pickerList = FocusTaskPicker.candidates(
            listOf(task("p1", "做数学卷子", time = "10:00"), task("p2", "做数学卷子", time = null)), today
        )
        assertEquals(1, pickerList.size)

        val zs = readSrc("app/src/main/java/com/zhaoxi/app/state/ZhaoxiState.kt")
        assertTrue(zs.contains("partitionDuplicates(kept, incoming, forceKeepIds)"))
        val cap = readSrc("app/src/main/java/com/zhaoxi/app/ui/screens/CaptureScreen.kt")
        assertTrue(cap.contains("onCommit(toAdd, removeIds, keepIds)"))
        val tcd = readSrc("app/src/main/java/com/zhaoxi/app/ui/screens/TaskConflictDialog.kt")
        assertTrue(tcd.contains("keepBothIds"))
        val ma = readSrc("app/src/main/java/com/zhaoxi/app/MainActivity.kt")
        assertTrue(ma.contains("reminderAdded = state.addTasks(") && ma.contains("未重复添加"))
        val tc = readSrc("app/src/main/java/com/zhaoxi/app/ui/components/TaskComponents.kt")
        assertTrue(tc.contains("未重复添加") && tc.contains("ScheduleDedup.sameSlot"))
    }
}
