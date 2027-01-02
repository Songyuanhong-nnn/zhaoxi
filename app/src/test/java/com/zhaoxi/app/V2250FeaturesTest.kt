package com.zhaoxi.app

import com.zhaoxi.app.data.DeviceCalendarImportPlan
import com.zhaoxi.app.data.DeviceEvent
import com.zhaoxi.app.data.HolidayExperience
import com.zhaoxi.app.data.ProcessSchedule
import com.zhaoxi.app.data.ScheduleDedup
import com.zhaoxi.app.data.ScheduleEmoji
import com.zhaoxi.app.data.TaskDateCopy
import com.zhaoxi.app.data.TaskItem
import com.zhaoxi.app.data.TaskType
import com.zhaoxi.app.data.astro.AstroCatalog
import com.zhaoxi.app.rocket.RocketFlightLogic
import com.zhaoxi.app.rocket.StarshipInviteLogic
import com.zhaoxi.app.sync.CalendarSync
import com.zhaoxi.app.util.LinkResolver
import com.zhaoxi.app.util.VaultTokens
import com.zhaoxi.app.update.DirectProjectDownloader
import com.zhaoxi.app.data.ReminderClassifier
import com.zhaoxi.app.focus.FocusTaskPicker
import java.time.LocalTime
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.time.LocalDate

class V2250FeaturesTest {

    private fun readSrc(rel: String): String {
        val p = if (rel.startsWith("app/")) rel.removePrefix("app/") else rel
        return File(p).readText(Charsets.UTF_8).replace("\r\n", "\n")
    }

    // 1) 任务详情「指定日期再次提醒」：复制到未来那一天并跳转（原任务保留，副本未完成）
    @Test
    fun copyTaskToFutureDateParsesFormatsAndKeepsOriginal() {
        val base = LocalDate.of(2027, 1, 1)
        assertEquals(LocalDate.of(2027, 1, 15), TaskDateCopy.parseTargetDate("2027-01-15", base))
        assertEquals(LocalDate.of(2027, 1, 5), TaskDateCopy.parseTargetDate("2027/1/5", base))
        assertEquals(LocalDate.of(2027, 1, 20), TaskDateCopy.parseTargetDate("1月20日", base))
        assertEquals(LocalDate.of(2027, 12, 31), TaskDateCopy.parseTargetDate("12月31日", LocalDate.of(2027, 6, 1)))
        assertEquals("当基期已在 1 月时输入去年 12 月 31 日顺延到本年/明年下一个 12 月 31 日", LocalDate.of(2028, 12, 31), TaskDateCopy.parseTargetDate("12月31日", LocalDate.of(2028, 1, 2)))
        assertNull(TaskDateCopy.parseTargetDate("2027-02-30", base))
        assertNull(TaskDateCopy.parseTargetDate("abc", base))

        val opts = TaskDateCopy.quickOptions(base)
        assertEquals(4, opts.size)
        assertTrue(opts.all { it.second.isAfter(base) })

        val src = TaskItem(
            id = "orig_1", title = "做实验记录", type = TaskType.HOMEWORK, date = "2027-01-01", time = "19:00", endTime = "20:00",
            itemKind = ProcessSchedule.KIND_PROCESS, place = "实验楼", note = "备注", done = true, remindMinutes = 15
        )
        val target = LocalDate.of(2027, 1, 8)
        val copy = TaskDateCopy.copyForDate(src, target, nowMs = 999L, newId = "copy_fixed_1")
        assertEquals("copy_fixed_1", copy.id)
        assertEquals("2027-01-08", copy.date)
        assertFalse("复制过去的副本是未完成状态", copy.done)
        assertEquals("2027-01-01", src.date)
        assertTrue(src.done)
        assertEquals("做实验记录", copy.title)
        assertEquals("19:00", copy.time)
        assertEquals("20:00", copy.endTime)
        assertEquals("实验楼", copy.place)
        assertTrue(copy.isProcessItem)
    }

    // 2) 今日页/日程卡左侧对应 emoji（生日🎂、节日专属、日历📅，不再用绿勾 Check）
    @Test
    fun scheduleEmojiMapsBirthdayFestivalCalendarAndNoCheckIconLeft() {
        val bday = TaskItem(id = "b1", title = "妈妈生日", type = TaskType.ANNIVERSARY, date = "2027-01-02")
        assertEquals("🎂", ScheduleEmoji.forTask(bday))

        val xmas = TaskItem(id = "x1", title = "圣诞节", type = TaskType.TASK, date = "2027-12-25", source = "festival")
        assertEquals(HolidayExperience.matchByTitle("圣诞节")!!.emoji, ScheduleEmoji.forTask(xmas))

        val calItem = TaskItem(id = "dc_1", title = "带沐浴露", type = TaskType.TASK, date = "2027-01-01", source = DeviceCalendarImportPlan.SOURCE_DEVICE)
        assertEquals("📅", ScheduleEmoji.forTask(calItem))

        val manual = TaskItem(id = "m1", title = "买本子", type = TaskType.TASK, date = "2027-01-01", itemKind = ProcessSchedule.KIND_TASK)
        assertEquals("📌", ScheduleEmoji.forTask(manual))
        assertNotEquals("✓", ScheduleEmoji.forTask(manual))

        val flight = TaskItem(id = "f1", title = "乘坐航班出行", type = TaskType.TRIP, date = "2027-01-01", time = "09:00")
        assertEquals("✈️", ScheduleEmoji.forTask(flight))

        val cardSrc = readSrc("app/src/main/java/com/zhaoxi/app/ui/components/TaskComponents.kt")
        val cardBody = cardSrc.substring(cardSrc.indexOf("fun TaskCard("), cardSrc.indexOf("fun TaskDetailSheet("))
        assertTrue(cardBody.contains("ScheduleEmoji.forTask(task)"))
        assertFalse("任务卡左侧不再使用打钩 Check 图标", cardBody.contains("task.type.icon()"))

        val todaySrc = readSrc("app/src/main/java/com/zhaoxi/app/ui/screens/TodayScreen.kt")
        assertTrue("今日页最近进程/最近安排槽左侧已接入 emoji", todaySrc.contains("ScheduleEmoji.forHighlight(item, tasks)"))
    }

    // 3) 截图双胞胎场景根治：MCP + 日历自动导入 / 定时 + 全天 不再生成 2 条或 4 条
    @Test
    fun calendarImportNeverCreatesAllDayTwinBesideTimedProcessOrIcsTwin() {
        val today = LocalDate.of(2027, 1, 1)
        // 场景 A：MCP 已同步一条 09:00–09:45 进程进库，手机日历里有同名「定时 + 全天」两个事件（含 ICS 订阅日历改名导致名称过滤漏过的情形）
        val existingMcp = listOf(
            TaskItem(id = "mcp_x1", title = "带沐浴露和洗发水", type = TaskType.TASK, date = "2027-01-01", time = "09:00", endTime = "09:45", itemKind = ProcessSchedule.KIND_PROCESS, source = "manual")
        )
        val evTimed = DeviceEvent("2027-01-01", "带沐浴露和洗发水", time = "09:00", endTime = "09:45", eventId = 1001, calendarName = "个人日历")
        val evAllDay = DeviceEvent("2027-01-01", "带沐浴露和洗发水", time = null, allDay = true, eventId = 1002, calendarName = "日历订阅A")
        val rA = DeviceCalendarImportPlan.plan(listOf(evTimed, evAllDay), emptyList(), existingMcp, emptySet(), DeviceCalendarImportPlan.ImportState(), today)
        assertTrue("已有同槽 MCP 任务时，手机日历的定时和全天两个来源都不许再新增 App 日程", rA.toAdd.isEmpty())

        // 场景 B：库内暂空，但手机日历本身同时被写入了 09:00 事件和全天同名事件 → 只导入成 1 条（保留 09:00）
        val rB = DeviceCalendarImportPlan.plan(listOf(evTimed, evAllDay), emptyList(), emptyList(), emptySet(), DeviceCalendarImportPlan.ImportState(), today)
        assertEquals("手机日历里同名定时+全天事件只允许导入成一条", 1, rB.toAdd.size)
        assertEquals("09:00", rB.toAdd[0].time)
        assertTrue(rB.toAdd[0].isProcessItem)

        // 场景 C：用户手机里已经存在的 4 条历史残留双胞胎，被跨源折叠器合并到带具体时间的进程
        val legacy = listOf(
            TaskItem(id = "mcp_1", title = "带沐浴露", type = TaskType.TASK, date = "2027-01-01", time = "09:00", endTime = "09:45", itemKind = "process", source = "mcp"),
            TaskItem(id = "dc_1", title = "带沐浴露", type = TaskType.TASK, date = "2027-01-01", time = "09:00", endTime = "09:45", itemKind = "process", source = DeviceCalendarImportPlan.SOURCE_DEVICE),
            TaskItem(id = "dc_2", title = "带沐浴露", type = TaskType.TASK, date = "2027-01-01", time = null, itemKind = "task", source = DeviceCalendarImportPlan.SOURCE_DEVICE)
        )
        val (collapsed, remap) = ScheduleDedup.collapseAutoSourceDuplicates(legacy)
        assertEquals(1, collapsed.size)
        assertEquals("09:00", collapsed[0].time)
        assertTrue(collapsed[0].isProcessItem)
        assertEquals(collapsed[0].id, ScheduleDedup.resolveKeptId("dc_2", remap))

        // 场景 D：纯手动录入的两条相近任务不被自动合并器动刀
        val manualPair = listOf(
            TaskItem(id = "man1", title = "交报告", type = TaskType.TASK, date = "2027-01-02", time = "10:00", source = "manual"),
            TaskItem(id = "man2", title = "交报告", type = TaskType.TASK, date = "2027-01-02", time = "10:00", source = "manual")
        )
        assertEquals(2, ScheduleDedup.collapseAutoSourceDuplicates(manualPair).first.size)

        // 场景 E：App 写回手机日历的带标记事件或 ICS 订阅日历事件不回灌
        val selfMarked = evTimed.copy(eventId = 1003, description = "zhaoxi-owned:mcp_x1\n备注")
        val renamedIcs = evTimed.copy(eventId = 1004, calendarName = "朝夕日程（订阅）", description = "无 id 标记")
        val rE = DeviceCalendarImportPlan.plan(listOf(selfMarked, renamedIcs), emptyList(), emptyList(), emptySet(), DeviceCalendarImportPlan.ImportState(), today)
        assertTrue(rE.toAdd.isEmpty())
        assertEquals(2, rE.skippedSelfCount)
    }

    // 4) 日历并入节日/全天项自动结束不勾选；回写手机日历只限用户自建事项
    @Test
    fun deviceCalendarAndFestivalItemsAutoEndWithoutCheckboxAndNeverMirrorBack() {
        val today = LocalDate.of(2027, 1, 1)
        val evHol = DeviceEvent("2027-01-01", "元旦", eventId = 11, holiday = true, allDay = true, calendarName = "节假日")
        val evAllOrd = DeviceEvent("2027-01-02", "取快递包裹", time = null, allDay = true, eventId = 12, calendarName = "个人")
        val evStartOnly = DeviceEvent("2027-01-03", "给妈妈打电话", time = "20:00", eventId = 13, calendarName = "个人")
        val r = DeviceCalendarImportPlan.plan(listOf(evHol, evAllOrd, evStartOnly), emptyList(), emptyList(), emptySet(), DeviceCalendarImportPlan.ImportState(), today)
        assertTrue(r.toAdd.first { it.title == "元旦" }.isProcessItem)
        assertTrue(r.toAdd.first { it.title == "取快递包裹" }.isProcessItem)
        assertFalse("仅开始时刻普通日历任务按既有契约可手动勾选", r.toAdd.first { it.title == "给妈妈打电话" }.isProcessItem)

        assertFalse(CalendarSync.shouldMirrorToSystemCalendar(r.toAdd.first { it.title == "元旦" }))
        assertFalse(CalendarSync.shouldMirrorToSystemCalendar(TaskItem(id = "m9", title = "MCP 任务", type = TaskType.TASK, date = "2027-01-01", source = "mcp")))
        assertTrue(CalendarSync.shouldMirrorToSystemCalendar(TaskItem(id = "t1", title = "自己建的", type = TaskType.TASK, date = "2027-01-01", source = "manual")))

        val cs = readSrc("app/src/main/java/com/zhaoxi/app/sync/CalendarSync.kt")
        assertTrue(cs.contains("zhaoxi-owned:") && cs.contains("findSameTitleEvents") && cs.contains("cleanupStaleMirrors"))
        val zs = readSrc("app/src/main/java/com/zhaoxi/app/state/ZhaoxiState.kt")
        assertTrue(zs.contains("filterNot { com.zhaoxi.app.data.DeviceCalendarAutoSync.isDeviceCalendarTask(it)"))
    }

    // 5) 火箭 Rank 分级：助推越多射程越远押金越贵；不同火箭座位数量与布局不同
    @Test
    fun rocketRankRangePricingAndDistinctSeatLayouts() {
        val models = AstroCatalog.rocketModels
        assertEquals(listOf(1, 2, 3, 4), models.map { it.rank })
        assertEquals(models.map { it.rank }.sorted(), models.map { it.rank })

        val liuying = AstroCatalog.rocketModel("liuying")
        val chixiao = AstroCatalog.rocketModel("chixiao")
        val yaoguang = AstroCatalog.rocketModel("yaoguang")
        val tianhe = AstroCatalog.destination("tianhe")
        val mars = AstroCatalog.destination("mars_utyopia")
        val gc = AstroCatalog.destination("galactic_center")

        assertFalse("v2.26.0 四款火箭常规航程均需抵押，流萤不再是 0 押金试用箭", liuying.isTrialRocket)
        assertTrue(AstroCatalog.canReach(liuying, tianhe))
        assertFalse("流萤小火箭只能飞近地轨道到不了火星", AstroCatalog.canReach(liuying, mars))
        assertTrue(AstroCatalog.canReach(chixiao, mars))
        assertFalse(AstroCatalog.canReach(chixiao, gc))
        assertTrue(AstroCatalog.destinations.all { AstroCatalog.canReach(yaoguang, it) })

        // 座位数量各不相同，且每个座舱内部 id 唯一、格子坐标不重叠
        val counts = models.map { AstroCatalog.cabinSeatsForRocket(it.id).size }
        assertEquals(listOf(6, 10, 18, 24), counts)
        for (m in models) {
            val list = AstroCatalog.cabinSeatsForRocket(m.id)
            assertEquals(list.size, list.map { it.id }.toSet().size)
            assertEquals(list.size, list.map { "${it.seatClass}|${it.gridRow}|${it.gridCol}" }.toSet().size)
            assertTrue(AstroCatalog.cabinSeatsForRocket(m.id).contains(AstroCatalog.defaultSeatForRocket(m.id)))
        }
        assertTrue(AstroCatalog.defaultSeatForRocket("liuying").id != AstroCatalog.defaultSeatForRocket("chixiao").id)
    }

    // 6) 门票策略（v2.26.0 用户新要求）：四款火箭均需工分抵押、第二步抵押越多回报越多；邀请码改为显式勾选；免费体验只走设置页 1 分钟
    @Test
    fun ticketModesAllDepositStakeProfitAndInviteOptIn() {
        val liuying = AstroCatalog.rocketModel("liuying")
        val chixiao = AstroCatalog.rocketModel("chixiao")
        val trialSeat = AstroCatalog.defaultSeatForRocket("liuying")
        val stdSeat = AstroCatalog.defaultSeatForRocket("chixiao") // 100 工分

        val poorForLiuying = RocketFlightLogic.quoteRide(trialSeat, liuying, userCoins = 0, totalFocusMinutes = 0, inviteCredits = 0)
        assertEquals(RocketFlightLogic.TicketMode.NORMAL_DEPOSIT, poorForLiuying.mode)
        assertTrue(poorForLiuying.depositCoins >= 10)
        assertFalse(poorForLiuying.canIssue)
        assertTrue(poorForLiuying.insufficient)

        val richLiuying = RocketFlightLogic.quoteRide(trialSeat, liuying, userCoins = 500, totalFocusMinutes = 60, inviteCredits = 0)
        assertEquals(RocketFlightLogic.TicketMode.NORMAL_DEPOSIT, richLiuying.mode)
        assertTrue(richLiuying.canIssue && richLiuying.depositCoins >= 10)

        val focusGate = RocketFlightLogic.quoteRide(stdSeat, chixiao, userCoins = 1000, totalFocusMinutes = 0, inviteCredits = 0)
        assertFalse("正式票需累计专注满 60 分钟", focusGate.canIssue)
        val withFocus = RocketFlightLogic.quoteRide(stdSeat, chixiao, userCoins = 1000, totalFocusMinutes = 60, inviteCredits = 0)
        assertTrue(withFocus.canIssue && withFocus.mode == RocketFlightLogic.TicketMode.NORMAL_DEPOSIT)

        val poor = RocketFlightLogic.quoteRide(stdSeat, chixiao, userCoins = 30, totalFocusMinutes = 120, inviteCredits = 0)
        assertTrue(poor.insufficient && !poor.canIssue)
        assertTrue(poor.explainZh.contains("免费"))

        // 邀请码有额度但默认不自动抵扣（默认交工分抵押），显式勾选后才走 INVITE_FREE
        val inviteDefault = RocketFlightLogic.quoteRide(stdSeat, chixiao, userCoins = 500, totalFocusMinutes = 60, inviteCredits = 1)
        assertEquals(RocketFlightLogic.TicketMode.NORMAL_DEPOSIT, inviteDefault.mode)
        val byInvite = RocketFlightLogic.quoteRide(stdSeat, chixiao, userCoins = 0, totalFocusMinutes = 60, inviteCredits = 1, useInviteCredit = true)
        assertEquals(RocketFlightLogic.TicketMode.INVITE_FREE, byInvite.mode)
        assertTrue(byInvite.canIssue && byInvite.depositCoins == 0)

        val panel = readSrc("app/src/main/java/com/zhaoxi/app/ui/screens/StarshipFocusPanel.kt")
        val preMap = readSrc("app/src/main/java/com/zhaoxi/app/ui/screens/StarshipPreFlightViews.kt")
        assertFalse("面板已彻底去掉助学金开关", panel.contains("allowScholarship") || preMap.contains("allowScholarship"))
        assertFalse("底部星舰邀请码免费体验兑换卡已按用户要求删除", preMap.contains("星舰邀请码免费体验"))
        assertTrue(panel.contains("refundCredit(ctx)"))
    }

    // 7) 邀请码：20 个哈希白名单、代码零明文、每码只能核销一次
    @Test
    fun inviteCodeHashes20AndSingleUseRedeemLogic() {
        val inviteSrc = readSrc("app/src/main/java/com/zhaoxi/app/rocket/StarshipInviteCodes.kt")
        val hashes = Regex("\"([0-9a-f]{64})\"").findAll(inviteSrc).map { it.groupValues[1] }.toList()
        assertEquals("内置 20 份邀请码的 SHA-256 哈希", 20, hashes.toSet().size)
        assertFalse("源码中绝不存邀请码明文", Regex("ZXS-[A-Z2-9]{4}-[A-Z2-9]{4}").containsMatchIn(inviteSrc.replace("\"ZXS-XXXX-XXXX\"", "")))

        val rawCode = "ZXS-ABCD-2345"
        val h = StarshipInviteLogic.sha256Hex(StarshipInviteLogic.normalize(rawCode))
        val validPool = setOf(h)
        val (res1, used1) = StarshipInviteLogic.checkRedeem("zxs abcd 2345", validPool, emptySet())
        assertEquals(StarshipInviteLogic.RedeemStatus.SUCCESS, res1.status)
        assertEquals(1, used1.size)

        val (res2, used2) = StarshipInviteLogic.checkRedeem(rawCode, validPool, used1)
        assertEquals("同一个邀请码第二次使用必须被拒", StarshipInviteLogic.RedeemStatus.ALREADY_USED, res2.status)
        assertEquals(1, used2.size)

        val (res3, _) = StarshipInviteLogic.checkRedeem("ZXS-WRONG-9999", validPool, emptySet())
        assertEquals(StarshipInviteLogic.RedeemStatus.INVALID, res3.status)
    }

    // 8) 抽纸动画与全局输入框文字对比度回归
    @Test
    fun ticketPullPaperRigidBodyAndAllInputFieldsHaveTextColor() {
        val preMap = readSrc("app/src/main/java/com/zhaoxi/app/ui/screens/StarshipPreFlightViews.kt")
        assertTrue("抽纸应为整张票纸刚体平移，底部条码先出", preMap.contains("translationY = -(size.height * (1f - pullP))"))
        assertFalse("禁止再用外框高度增长裁切逐行显示票纸内容", preMap.contains("height(revealedH)"))
        val paperFn = preMap.substring(preMap.indexOf("private fun TicketPaper("))
        assertTrue(paperFn.indexOf("乘客代号") < paperFn.indexOf("dest.nameZh") && paperFn.indexOf("乘客代号") > 0)

        // 全工程所有 OutlinedTextFieldDefaults.colors 调用都必须显式给 focusedTextColor（杜绝深底黑字输入框）
        val root = File("src/main/java")
        val missing = ArrayList<String>()
        root.walkTopDown().filter { it.isFile && it.extension == "kt" }.forEach { f ->
            val text = f.readText(Charsets.UTF_8)
            var pos = 0
            val marker = "OutlinedTextFieldDefaults.colors("
            while (true) {
                val idx = text.indexOf(marker, pos)
                if (idx < 0) break
                var i = idx + marker.length - 1
                var d = 0
                while (i < text.length) {
                    if (text[i] == '(') d++
                    else if (text[i] == ')') { d--; if (d == 0) break }
                    i++
                }
                val inner = text.substring(idx, minOf(text.length, i + 1))
                if (!inner.contains("focusedTextColor")) missing.add(f.name)
                pos = i + 1
            }
        }
        assertTrue("以下文件仍有未指定 focusedTextColor 的输入框：$missing", missing.isEmpty())
    }

    // 9) 小镇跨年倒计时与烟花爆发彻底删除、雾不做整场景白纱覆盖
    @Test
    fun townCountdownAndFireworksRemovedAndFogLocalized() {
        val tg = readSrc("app/src/main/java/com/zhaoxi/app/ui/screens/TownGame.kt")
        for (bad in listOf("守岁跨年", "倒数迎福", "eggClockMs", "drawFireworksLayer", "eggBurstStartWallMs", "烟花彩蛋")) {
            assertFalse("小镇不应再出现跨年/倒计时/烟花彩蛋残留：$bad", tg.contains(bad))
        }
        val eggView = readSrc("app/src/main/java/com/zhaoxi/app/ui/screens/TownFestivalEggView.kt")
        assertFalse(eggView.contains("fun drawFireworksLayer"))

        val wv = readSrc("app/src/main/java/com/zhaoxi/app/ui/screens/TownWeatherView.kt")
        assertFalse(wv.contains("drawRect(Color(0x14EAF0EE))"))
        assertTrue(wv.contains("mistWisps") && wv.contains("mistPeakAlpha"))
    }


    @Test
    fun appSourceHasZeroPersonalOrHometownInfo() {
        val forbiddenEverywhere = listOf("宋沅鸿", "1912250058", "淮阴师范", "淮安", "第一人民医院", "Banana")
        val root = File("src/main")
        root.walkTopDown().filter { it.isFile && it.extension in setOf("kt", "xml", "json", "js", "html") }.forEach { f ->
            val t = f.readText(Charsets.UTF_8)
            for (w in forbiddenEverywhere) {
                assertFalse("${f.name} 包含个人信息/所在地词：$w", t.contains(w))
            }
            assertFalse("${f.name} 含姓名全拼或个人 GitHub 用户名", t.contains("songyuanhong", ignoreCase = true))
        }
        // UI 可见文案文件里也不出现用户学校教学楼名与个人专业示例
        for (ui in listOf("ui/screens/CourseScreen.kt", "ui/components/TaskComponents.kt", "ui/EnDict.kt", "ui/screens/FoodPickerScreen.kt")) {
            val p = File("src/main/java/com/zhaoxi/app/" + ui)
            val t = p.readText(Charsets.UTF_8)
            for (w in listOf("崇文", "弘文", "合成生物学")) assertFalse("$ui 含个人特征词 $w", t.contains(w))
        }
    }

    // 10) 自研组合编码：Python 密文向量在 Kotlin 还原端精确解出，静态源码零明文
    @Test
    fun linkVaultCrossLanguageDecodeAndTokensWork() {
        assertEquals("https://example.com/a?x=1&y=2", LinkResolver.open("-ffvTIAhluA__EPPPQJFhcqcB85ieG9tdL7MzwKeBMQc"))
        assertEquals("中文向量测试123", LinkResolver.open("-9oDsHoMK7apNZGvSaOXADikB7gm4I_KNQ"))
        assertTrue(LinkResolver.open(VaultTokens.A1).startsWith("https://api.github.com/repos/"))
        assertTrue(LinkResolver.open(VaultTokens.B1).endsWith("/MatrixReducer/releases/latest"))
        assertTrue(LinkResolver.open(VaultTokens.C1).endsWith("/BatteryLink/releases/latest"))
        val vaultSrc = readSrc("app/src/main/java/com/zhaoxi/app/util/LinkResolver.kt")
        assertFalse(vaultSrc.contains("songyuanhong", ignoreCase = true))
        assertFalse("LinkResolver.kt 不应直接出现明文个人 github 链接", Regex("https://(api\\.)?github\\.com/[A-Za-z0-9]").containsMatchIn(vaultSrc))
        assertFalse("App 内只放解码端不放加密接口", vaultSrc.contains("fun seal("))
    }

    // 11) 项目 App 内直接下载资产解析与无外部跳转契约
    @Test
    fun directProjectDownloaderParsesAssetsAndDialogHasNoBrowserJump() {
        val json = """
        {
          "tag_name": "v9.9",
          "draft": false,
          "prerelease": false,
          "assets": [
            {"name":"demo-x86_64.apk","browser_download_url":"https://example.com/x86.apk","size":10000},
            {"name":"demo-arm64.apk","browser_download_url":"https://example.com/arm.apk","size":9000},
            {"name":"demo.html","browser_download_url":"https://example.com/demo.html","size":5000}
          ]
        }
        """.trimIndent()
        val x86 = DirectProjectDownloader.parseReleaseAssets(json, listOf("x86_64"))!!
        assertEquals("demo-x86_64.apk", x86.apk!!.name)
        assertEquals("demo.html", x86.html!!.name)
        val arm = DirectProjectDownloader.parseReleaseAssets(json, listOf("arm64-v8a"))!!
        assertEquals("demo-arm64.apk", arm.apk!!.name)

        val dlg = readSrc("app/src/main/java/com/zhaoxi/app/ui/screens/ProjectDirectDownloadDialog.kt")
        assertFalse("直下载弹窗内不得启动外部浏览器跳转 ACTION_VIEW", dlg.contains("ACTION_VIEW"))
        assertTrue("弹窗保留下载实现但首次打开 retryTick=0 不下载，须用户点确认下载", dlg.contains("LaunchedEffect(retryTick)") && dlg.contains("DirectProjectDownloader.downloadApk") && dlg.contains("if (retryTick == 0) return@LaunchedEffect") && dlg.contains("确认下载并开始"))
        val catSrc = readSrc("app/src/main/java/com/zhaoxi/app/data/ProjectCatalog.kt")
        assertTrue("Battery Link 直下载项目已提供且不改变历史 all 列表", catSrc.contains("val batteryDownload") && catSrc.contains("battery_link"))
        val md = readSrc("app/src/main/java/com/zhaoxi/app/ui/screens/MatrixDownloadDialog.kt")
        assertTrue(md.contains("ProjectDirectDownloadDialog(projectKey = \"matrix\"") && !md.contains("LegacyMatrixDownloadDialogBody") && !md.contains("ACTION_VIEW"))
    }

    // 12) v2.28.2：开源与支持只提示敬请期待且原跳转实现/开关/支持链接密文已从安装包源码物理移除
    @Test
    fun promoEntriesDisabledByDefaultWithOriginalImplementationKept() {
        assertFalse("运行期开关 ExternalEntrySwitch.kt 应已删除", java.io.File("src/main/java/com/zhaoxi/app/data/ExternalEntrySwitch.kt").exists() || java.io.File("app/src/main/java/com/zhaoxi/app/data/ExternalEntrySwitch.kt").exists())
        val star = readSrc("app/src/main/java/com/zhaoxi/app/ui/screens/StarSupportCard.kt")
        assertTrue(star.contains("敬请期待") && !star.contains("openUrl") && !star.contains("ACTION_VIEW") && !star.contains("GitHubStarVerifier"))
        val prof = readSrc("app/src/main/java/com/zhaoxi/app/ui/screens/ProfileScreen.kt")
        assertTrue(prof.contains("\"请我喝一杯咖啡\"") && prof.contains("敬请期待") && prof.contains("onClick = { onOpenSponsor() }"))
        val main = readSrc("app/src/main/java/com/zhaoxi/app/MainActivity.kt")
        assertTrue(main.contains("onOpenSponsor = { banner = \"敬请期待\" }") && !main.contains("sponsorUrl") && !main.contains("repoUrl") && !main.contains("releasesUrl"))
        assertFalse("包内不再保留个人仓库/Release 页/赞助页/owner 密文 token", readSrc("app/src/main/java/com/zhaoxi/app/util/LinkResolver.kt").contains("const val A2") || readSrc("app/src/main/java/com/zhaoxi/app/util/LinkResolver.kt").contains("const val A4"))
    }

    // 13) 提醒与专注任务分类分流：携带/准点提醒 vs 作业/项目/截止
    @Test
    fun reminderRequestsBecomeTimedRemindersNotTasks() {
        val today = LocalDate.of(2027, 1, 10)
        val r1 = com.zhaoxi.app.parser.SmartParser.parse("明天提醒我带充电器", today, 12)
        assertTrue("提醒输入必须产出条目，实际为空", r1.isNotEmpty())
        val t1 = r1.first { it.title.contains("充电器") || it.type == TaskType.REMIND }
        assertEquals("携带提醒应归为 REMIND 类型，实际=" + r1.map { it.type } + " title=" + t1.title, TaskType.REMIND, t1.type)
        assertEquals(today.plusDays(1).toString(), t1.date)
        assertNotNull("提醒必须有指定时间点", t1.time)
        assertEquals(0, t1.remindMinutes)
        assertFalse("提醒绝不按截止期限任务处理", t1.isDeadline)
        assertTrue("提醒不提供手动打卡勾选", t1.isProcessItem)
        assertFalse(t1.title.contains("提醒我"))
        assertTrue("提醒不进入专注抽任务池", FocusTaskPicker.candidates(r1, today.plusDays(1)).isEmpty())
        assertEquals("🔔", ScheduleEmoji.forTask(t1))

        val r2 = com.zhaoxi.app.parser.SmartParser.parse("明早8点提醒我带雨伞", today, 12).first { it.type == TaskType.REMIND }
        assertEquals("08:00", r2.time)

        val r3 = com.zhaoxi.app.parser.SmartParser.parse("记一下明后天要带资料和钥匙", today, 12)
        val dates = r3.filter { it.type == TaskType.REMIND }.map { it.date }.toSet()
        assertTrue("明后天提醒应落到明确的明天与后天日期，实际=" + r3.map { it.date } + " type=" + r3.map { it.type }, dates.contains(today.plusDays(1).toString()) && dates.contains(today.plusDays(2).toString()))

        val hw = com.zhaoxi.app.parser.SmartParser.parse("明天交数学作业", today, 12)
        assertTrue(hw.isNotEmpty() && hw.none { it.type == TaskType.REMIND })
        val proj = com.zhaoxi.app.parser.SmartParser.parse("周五前提交项目开题报告", today, 12)
        assertTrue(proj.isNotEmpty() && proj.none { it.type == TaskType.REMIND })
        val repRemind = com.zhaoxi.app.parser.SmartParser.parse("明天提醒我交实验报告", today, 12)
        assertTrue("明确指向交实验报告的任务即使说提醒我仍按原任务方案", repRemind.none { it.type == TaskType.REMIND })

        // 本地 MCP 入口同样走提醒分流
        val mcpItems = com.zhaoxi.app.mcp.ZhaoxiLocalMcp.buildTasksFromArgs(
            org.json.JSONObject().put("text", "明天提醒我带充电器"), today, LocalTime.of(12, 0)
        )
        assertTrue("本地 MCP 携带提醒应归为 REMIND，实际=" + mcpItems.map { it.type.name + ":" + it.title }, mcpItems.any { it.type == TaskType.REMIND && !it.isDeadline })
        val mcpItems2 = com.zhaoxi.app.mcp.ZhaoxiLocalMcp.buildTasksFromArgs(
            org.json.JSONObject().put("text", "提醒我明天带备用钥匙Q2"), today, LocalTime.of(12, 0)
        )
        assertTrue("句首「提醒我」被指令清洗后仍能识别为携带提醒", mcpItems2.any { it.type == TaskType.REMIND && !it.isDeadline })

        val norm = ProcessSchedule.normalizeItem(TaskItem(id = "x", title = "带东西", type = TaskType.REMIND, date = today.toString(), isDeadline = true, itemKind = "task"))
        assertFalse(norm.isDeadline)
        assertEquals("process", norm.itemKind)
        assertEquals(0, norm.remindMinutes)

        val cardSrc = readSrc("app/src/main/java/com/zhaoxi/app/ui/components/TaskComponents.kt")
        assertTrue(cardSrc.contains("提醒 · 到点准点通知") && cardSrc.contains("准点提醒"))
    }

    // 14) 跨年与新年快乐文案/装饰简单克制
    @Test
    fun newYearPresentationIsSimpleAndRestrained() {
        val party = readSrc("app/src/main/java/com/zhaoxi/app/data/TownParty.kt")
        assertFalse(party.contains("岁岁平安，日日有进步") || party.contains("🎆 新年快乐"))
        val nyDef = HolidayExperience.matchByTitle("元旦")!!
        assertTrue(nyDef.items.size <= 2 && nyDef.tip.length <= 6)
        assertTrue("保留极简小福字兼容民俗导览", nyDef.items.any { it.contains("福") })
        val eggView = readSrc("app/src/main/java/com/zhaoxi/app/ui/screens/TownFestivalEggView.kt")
        assertTrue("元旦不再挂大型祖师祈福灯龛", eggView.contains("if (theme != TownTheme.LUNAR_NEW_YEAR && theme != TownTheme.LANTERN) return"))
    }


    @Test
    fun openSourceSupportEntriesOpenAndMarkedComingSoonWithoutExposingUrls() {
        val main = readSrc("app/src/main/java/com/zhaoxi/app/MainActivity.kt")
        assertTrue(main.contains("onOpenReleases = { banner = \"敬请期待\" }") && main.contains("onOpenRepo = { banner = \"敬请期待\" }") && main.contains("onOpenSponsor = { banner = \"敬请期待\" }"))
        for (key in listOf("releasesUrl", "repoUrl", "sponsorUrl")) {
            assertFalse("MainActivity 不得再引用或解析跳转网址: " + key, main.contains("Uri.parse(" + key + ")") || main.contains("val " + key + " ="))
        }
        val prof = readSrc("app/src/main/java/com/zhaoxi/app/ui/screens/ProfileScreen.kt")
        val rs = prof.indexOf("item(key = \"repo\") {")
        assertTrue(rs > 0)
        val block = prof.substring(rs, prof.indexOf("} // end page1 settings", rs))
        assertFalse("开源与支持界面不得把 LinkResolver.open 明文 URL 放进 subtitle/Text", block.contains("LinkResolver.open"))
        assertTrue(block.contains("onClick = { onOpenRepo() }") && block.contains("onClick = { onOpenReleases() }") && block.contains("onClick = { onOpenSponsor() }"))
        assertTrue(block.contains("敬请期待"))
    }

    @Test
    fun builtinHolidaysAlwaysGeneratedWithoutCalendarPermissionOrReadEvents() {
        val today = LocalDate.of(2027, 1, 1)
        val prev = DeviceCalendarImportPlan.ImportState()
        val r = DeviceCalendarImportPlan.plan(
            events = emptyList(),
            builtinHolidays = HolidayExperience.builtinForYear(2027) + HolidayExperience.builtinForYear(2028),
            existingTasks = listOf(TaskItem(id = "u1", title = "我的私事", type = TaskType.TASK, date = today.toString(), time = "10:00", source = "manual")),
            selfEventIds = emptySet(),
            prevState = prev,
            today = today
        )
        val ny = r.toAdd.firstOrNull { it.title == "元旦" }
        assertTrue("无权限/空 events 也必须生成内置元旦节日任务", ny != null)
        assertEquals(ProcessSchedule.KIND_PROCESS, ny!!.itemKind)
        assertEquals(DeviceCalendarImportPlan.SOURCE_FESTIVAL, ny.source)
        assertEquals("🎆", ScheduleEmoji.forTask(ny))
        val syncSrc = readSrc("app/src/main/java/com/zhaoxi/app/data/DeviceCalendarAutoSync.kt")
        assertTrue(syncSrc.contains("val canReadSystemCalendar = allowReadByMode && DeviceCalendar.hasPermission(appCtx) && (force || isEnabled(appCtx))"))
        assertFalse("权限判断不再提前 return 跳过内置节日", syncSrc.contains("未授权读取手机日历（授权后普通日程"))
        assertTrue("节流只作用于系统日历读取", syncSrc.contains("if (!force && canReadSystemCalendar && nowMs - lastMs in 0L until 60_000L)"))
        val calScr = readSrc("app/src/main/java/com/zhaoxi/app/ui/screens/CalendarScreen.kt")
        assertFalse("日历页外层不得再用权限/开关拦截内置节日同步", calScr.contains("if (calGranted && autoImportOn)"))
        val mainScr = readSrc("app/src/main/java/com/zhaoxi/app/MainActivity.kt")
        assertFalse("前台外层不得再用权限/开关拦截内置节日同步", mainScr.contains("if (com.zhaoxi.app.data.DeviceCalendarAutoSync.isEnabled(context) && com.zhaoxi.app.data.DeviceCalendar.hasPermission(context))"))
    }


    @Test
    fun listRefreshDoesNotMassBlacklistHolidaysWhileRealManualDeleteDoes() {
        val today = LocalDate.of(2027, 1, 1)
        val builtins = HolidayExperience.builtinForYear(2027) + HolidayExperience.builtinForYear(2028)
        // 第一次同步：无权限空 events 导入全部内置节日
        val r1 = DeviceCalendarImportPlan.plan(
            events = emptyList(), builtinHolidays = builtins, existingTasks = emptyList(),
            selfEventIds = emptySet(), prevState = DeviceCalendarImportPlan.ImportState(), today = today
        )
        assertTrue(r1.toAdd.any { it.title == "元旦" })
        // 模拟云端列表覆盖导致 tasks 暂时丢失部分节日：真机自动同步 trustMissingRecordAsDeletion=false 不得写黑名单且应补回
        val r2 = DeviceCalendarImportPlan.plan(
            events = emptyList(), builtinHolidays = builtins, existingTasks = emptyList(),
            selfEventIds = emptySet(), prevState = r1.nextState, today = today,
            trustMissingRecordAsDeletion = false
        )
        assertTrue("列表覆盖造成的缺失不得写入 removedKeys 黑名单", r2.nextState.removedKeys.isEmpty())
        assertTrue("列表覆盖造成的缺失不得写入指纹黑名单", r2.nextState.removedFingerprints.isEmpty())
        assertTrue("丢失的内置节日应被自动补回", r2.toAdd.any { it.title == "元旦" })

        // 用户真删除入口（deleteTask/addTasksReplacing）调用 recordManualDeletion，syncNow 传 trustMissingRecordAsDeletion=false
        val st = readSrc("app/src/main/java/com/zhaoxi/app/state/ZhaoxiState.kt")
        assertEquals(2, Regex("isManualDeleteTrackedTask").findAll(st).count())
        val da = readSrc("app/src/main/java/com/zhaoxi/app/data/DeviceCalendarAutoSync.kt")
        assertTrue(da.contains("trustMissingRecordAsDeletion = readOk") && da.contains("if (!isManualDeleteTrackedTask(task)) return") && da.contains("eventsBetweenOrNull"))
    }

}
