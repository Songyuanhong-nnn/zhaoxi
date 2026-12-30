package com.zhaoxi.app

import com.zhaoxi.app.clue.ClueNoiseFilter
import com.zhaoxi.app.clue.EmailClueHelper
import com.zhaoxi.app.clue.ScheduleClue
import com.zhaoxi.app.data.DeviceCalendar
import com.zhaoxi.app.data.DeviceCalendarImportPlan
import com.zhaoxi.app.data.DeviceEvent
import com.zhaoxi.app.data.HolidayExperience
import com.zhaoxi.app.data.TaskItem
import com.zhaoxi.app.data.TaskType
import com.zhaoxi.app.data.TownTheme
import com.zhaoxi.app.focus.FocusTaskPicker
import com.zhaoxi.app.town.TownDayAmbience
import com.zhaoxi.app.town.TownLifeConnect
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class V2211FeaturesTest {
    private fun t(
        id: String,
        title: String,
        date: LocalDate,
        time: String? = null,
        done: Boolean = false,
        type: TaskType = TaskType.TASK,
        itemKind: String = "task",
        endTime: String? = null,
        isDeadline: Boolean = false,
        source: String = "manual"
    ) = TaskItem(
        id = id, title = title, type = type, date = date.toString(), time = time, done = done,
        itemKind = itemKind, endTime = endTime, source = source, isDeadline = isDeadline
    )

    @Test
    fun focusPickerOnlyTodayUnfinishedTasksAndClearsDoneBinding() {
        val today = LocalDate.of(2026, 12, 31)
        val tasks = listOf(
            t("old", "上周欠的实验报告", today.minusDays(3)),
            t("done1", "已经做完的背单词", today, done = true),
            t("future", "明天才开始的作业", today.plusDays(1)),
            t("proc", "下午的会议进程", today, time = "15:00", type = TaskType.MEETING, itemKind = "process"),
            t("ok1", "今天的数学作业", today),
            t("ok2", "今天的读书任务", today, isDeadline = true)
        )
        val cands = FocusTaskPicker.candidates(tasks, today)
        assertEquals(setOf("今天的数学作业", "今天的读书任务"), cands.map { it.title }.toSet())
        assertTrue(FocusTaskPicker.isBoundTaskStillOpen("今天的数学作业", tasks, today))
        assertFalse("做完的任务不能继续作为专注已选任务", FocusTaskPicker.isBoundTaskStillOpen("已经做完的背单词", tasks, today))
        assertFalse(FocusTaskPicker.isBoundTaskStillOpen("上周欠的实验报告", tasks, today))

        val rs = java.io.File("src/main/java/com/zhaoxi/app/ui/screens/RhythmScreen.kt").readText()
        assertTrue(rs.contains("FocusTaskPicker.candidates"))
        assertTrue(rs.contains("FocusTaskPicker.isBoundTaskStillOpen"))
    }

    @Test
    fun luggageAndTravelScenesDisappearWhenDoneOrPastEndTime() {
        val today = LocalDate.of(2026, 12, 31)
        val now = LocalDateTime.of(2026, 12, 31, 12, 0)
        val activeTrip = t("trip1", "去苏州出差旅行", today, time = "13:00", type = TaskType.TRIP, itemKind = "process", endTime = "16:00")
        val endedTrip = t("trip2", "上午旅行返程", today, time = "07:00", type = TaskType.TRIP, itemKind = "process", endTime = "10:00")
        val doneTrip = t("trip3", "已取消的旅行", today, time = "18:00", done = true, type = TaskType.TRIP, itemKind = "process", endTime = "20:00")

        val props = TownDayAmbience.detectToday(listOf(endedTrip, doneTrip, activeTrip), today, now)
        assertTrue("已结束和已完成的旅行都撤下后，应只剩进行中行程的行装物件", props.none { it.taskId == "trip2" || it.taskId == "trip3" })
        assertTrue(props.any { it.taskId == "trip1" })

        val onlyDoneProps = TownDayAmbience.detectToday(listOf(doneTrip), today, now)
        assertTrue("任务被标记完成/取消后行装物件立即消失", onlyDoneProps.isEmpty())

        val scenesActive = TownLifeConnect.detectToday(listOf(activeTrip), today, now)
        assertTrue(scenesActive.any { it.kind == com.zhaoxi.app.town.LifeSceneKind.TRAVEL })
        assertFalse("旅行完成/取消后旅行出发站台不生成", TownLifeConnect.detectToday(listOf(doneTrip), today, now).any { it.kind == com.zhaoxi.app.town.LifeSceneKind.TRAVEL })
        assertFalse(TownLifeConnect.detectToday(listOf(endedTrip), today, now).any { it.kind == com.zhaoxi.app.town.LifeSceneKind.TRAVEL })
    }

    @Test
    fun holidayCatalogDatesAreExactAndCrossYearLunarHandled() {
        // 2026 春节 2 月 17 日、除夕 2 月 16 日；腊八是上一农历年腊月落在公历 2026-01-26
        val b2026 = HolidayExperience.builtinForYear(2026)
        fun dateOf(key: String) = b2026.first { it.def.key == key }.date
        assertEquals(LocalDate.of(2026, 1, 1), dateOf("new_year"))
        assertEquals(LocalDate.of(2026, 2, 17), dateOf("spring_festival"))
        assertEquals(LocalDate.of(2026, 2, 16), dateOf("new_year_eve"))
        assertEquals(LocalDate.of(2026, 1, 26), dateOf("laba"))
        assertEquals(LocalDate.of(2026, 12, 25), dateOf("christmas"))
        assertEquals(LocalDate.of(2026, 5, 1), dateOf("labor_day"))
        assertEquals(LocalDate.of(2026, 10, 1), dateOf("national_day"))
        val chongyang = HolidayExperience.builtinForYear(2026).first { it.def.key == "double_ninth" }.date
        assertEquals("2026-10-18", chongyang.toString()) // 2026 农历九月初九

        // 2027 年腊八仍应在 2027 年 1 月而非 2026 年 12 月
        val laba2027 = HolidayExperience.builtinForYear(2027).first { it.def.key == "laba" }.date
        assertEquals(2027, laba2027.year)
        assertEquals(1, laba2027.monthValue)

        assertEquals("christmas", HolidayExperience.matchByTitle("圣诞节")?.key)
        assertEquals("christmas", HolidayExperience.matchByTitle("🎄 Christmas Day")?.key)
        assertEquals("new_year", HolidayExperience.matchByTitle("元旦")?.key)
        assertEquals("double_ninth", HolidayExperience.matchByTitle("重阳节")?.key)
        assertEquals("laba", HolidayExperience.matchByTitle("腊八节")?.key)
        assertNull(HolidayExperience.matchByTitle("普通例会"))

        val xmasTask = t("x", "圣诞节", LocalDate.of(2026, 12, 25), source = "festival")
        assertEquals("🎄", HolidayExperience.emojiForTask(xmasTask))
        assertTrue(HolidayExperience.badgeForTask(xmasTask)!!.contains("圣诞节"))
        assertTrue(HolidayExperience.townItemsForTheme(TownTheme.CHRISTMAS).any { it.label.contains("雪人") })
        assertTrue(HolidayExperience.townItemsForTheme(TownTheme.DOUBLE_NINTH).any { it.label.contains("菊花酒") })
        assertTrue(HolidayExperience.townItemsForTheme(TownTheme.NEW_YEAR).any { it.label.contains("舞狮") || it.label.contains("福") })
    }

    @Test
    fun deviceCalendarImportClassifiesDedupsAndRespectsDeletion() {
        val today = LocalDate.of(2026, 9, 1)
        val evOrdRange = DeviceEvent("2026-09-02", "产品周会讨论", time = "14:00", endTime = "15:00", eventId = 101, calendarName = "工作")
        val evStartOnly = DeviceEvent("2026-09-03", "给妈妈打电话", time = "20:00", eventId = 102)
        val evSelfMirror = DeviceEvent("2026-09-02", "朝夕写回的事件", time = "09:00", eventId = 555)
        val evBday = DeviceEvent("2027-01-05", "妈妈", eventId = 201, birthday = true, calendarName = "生日", personName = "妈妈")
        val evAnn = DeviceEvent("2027-02-14", "恋爱三周年纪念日", eventId = 202, anniversary = true)
        val evXmasPhone = DeviceEvent("2026-12-25", "圣诞节", eventId = 301, holiday = true, allDay = true, calendarName = "中国节假日")
        val builtins = HolidayExperience.builtinForYear(2026) + HolidayExperience.builtinForYear(2027)

        val r1 = DeviceCalendarImportPlan.plan(
            events = listOf(evOrdRange, evStartOnly, evSelfMirror, evBday, evAnn, evXmasPhone),
            builtinHolidays = builtins,
            existingTasks = emptyList(),
            selfEventIds = setOf(555L),
            prevState = DeviceCalendarImportPlan.ImportState(),
            today = today
        )
        assertTrue("朝夕自己回写的事件绝不反向导入", r1.toAdd.none { it.title == "朝夕写回的事件" })
        assertTrue(r1.skippedSelfCount >= 1)
        val wk = (r1.toAdd.firstOrNull { it.title == "产品周会讨论" } ?: error("missing 产品周会讨论, got=" + r1.toAdd.map { it.title + "@" + it.date }))
        assertEquals("process", wk.itemKind)
        assertEquals("15:00", wk.endTime)
        assertTrue(wk.isProcessItem)

        val phoneCall = (r1.toAdd.firstOrNull { it.title == "给妈妈打电话" } ?: error("missing 给妈妈打电话, got=" + r1.toAdd.map { it.title + "@" + it.date }))
        assertFalse("只有开始时刻的普通日程应为任务而非进程", phoneCall.isProcessItem)

        val bdayItem = (r1.toAdd.firstOrNull { it.title == "妈妈生日" } ?: error("missing 妈妈生日, got=" + r1.toAdd.map { it.title + "@" + it.date }))
        assertEquals(TaskType.ANNIVERSARY, bdayItem.type)
        assertFalse(bdayItem.isProcessItem)
        assertEquals("🎂", HolidayExperience.emojiForTask(bdayItem))

        val annItem = (r1.toAdd.firstOrNull { it.title == "恋爱三周年纪念日" } ?: error("missing 恋爱三周年纪念日, got=" + r1.toAdd.map { it.title + "@" + it.date }))
        assertEquals(TaskType.ANNIVERSARY, annItem.type)
        assertFalse(annItem.isProcessItem)

        // 手机已有圣诞节条目时，内置圣诞节不得在同日重复生成；但内置元旦/重阳（手机未订阅的）要兜底出现
        val xmasItems = r1.toAdd.filter { it.date == "2026-12-25" }
        assertEquals(1, xmasItems.size)
        assertTrue("内置春节兜底加入正式日程", r1.toAdd.any { it.title == "春节" && it.date == "2027-02-06" })
        assertTrue("内置重阳兜底加入正式日程", r1.toAdd.any { it.title == "重阳节" })

        // 第二次运行幂等：无新增无更新
        val r2 = DeviceCalendarImportPlan.plan(
            events = listOf(evOrdRange, evStartOnly, evSelfMirror, evBday, evAnn, evXmasPhone),
            builtinHolidays = builtins, existingTasks = r1.toAdd, selfEventIds = setOf(555L),
            prevState = r1.nextState, today = today
        )
        assertTrue(r2.toAdd.isEmpty())
        assertTrue(r2.toUpdate.isEmpty())

        // 用户删除「给妈妈打电话」后不再自动复活
        val afterDelete = r1.toAdd.filterNot { it.id == phoneCall.id }
        val r3 = DeviceCalendarImportPlan.plan(
            events = listOf(evOrdRange, evStartOnly, evSelfMirror, evBday, evAnn, evXmasPhone),
            builtinHolidays = builtins, existingTasks = afterDelete, selfEventIds = setOf(555L),
            prevState = r2.nextState, today = today
        )
        assertFalse("用户在朝夕删除后不应被自动加回", r3.toAdd.any { it.title == "给妈妈打电话" })
        val r4 = DeviceCalendarImportPlan.plan(
            events = listOf(evStartOnly), builtinHolidays = emptyList(), existingTasks = r3.toAdd + afterDelete,
            selfEventIds = emptySet(), prevState = r3.nextState, today = today
        )
        assertFalse(r4.toAdd.any { it.title == "给妈妈打电话" })

        // 手机事件改时间后只更新托管项
        val movedEv = evOrdRange.copy(time = "16:00", endTime = "17:00")
        val r5 = DeviceCalendarImportPlan.plan(
            events = listOf(movedEv), builtinHolidays = emptyList(), existingTasks = afterDelete,
            selfEventIds = emptySet(), prevState = r3.nextState, today = today
        )
        assertEquals(1, r5.toUpdate.size)
        assertEquals("16:00", r5.toUpdate[0].time)
        assertEquals(wk.id, r5.toUpdate[0].id)

        // 与用户手动已录入的同时间同标题任务合并挂接而不重复
        val manual = t("manual1", "产品周会讨论", LocalDate.parse(evOrdRange.date), time = "18:00")
        val evManualSame = evOrdRange.copy(time = "18:00", endTime = null, title = "产品周会讨论")
        val r6 = DeviceCalendarImportPlan.plan(
            events = listOf(evManualSame), builtinHolidays = emptyList(), existingTasks = listOf(manual),
            selfEventIds = emptySet(), prevState = DeviceCalendarImportPlan.ImportState(), today = today
        )
        assertTrue(r6.toAdd.isEmpty())
        assertTrue(r6.toUpdate.isEmpty())
    }

    @Test
    fun adsAndNewsAreBlockedWhileRealPersonalItinerariesPass() {
        // 1) 新闻推送包名直接拦截（即便文本像车票）
        val ticketLike = "【12306】明天12月31日15:00 G123次列车发车"
        for (pkg in listOf("com.ss.android.article.news", "com.tencent.news", "com.sina.weibo", "com.zhihu.android", "com.UCMobile")) {
            assertFalse("新闻/资讯包 $pkg 推送不应进线索", ScheduleClue.looksLikeScheduleClue(pkg, ticketLike))
        }

        // 2) 短信/群转发/邮件里的新闻文本（带车次/航班/会议字样）也拦截
        val newsTexts = listOf(
            "【新闻早报】12月31日要闻：明天10:00 G1234次列车加开，旅客出行更便捷",
            "【头条】铁路调图：明天起 G5678 次列车运行时刻调整，08:00 发车",
            "快讯！明天10:00 国产大飞机首航，航班 MU5123 于 10:00 起飞",
            "【热搜】明天上午 9:00 重要会议召开，现场画面曝光",
            "【财经资讯】明天10:00 央行例会召开，A股大盘涨停板块分析",
            "【快讯】明天15:00 召开新闻发布会，记者将现场提问"
        )
        for (s in newsTexts) {
            assertTrue("应识别为新闻噪声：$s", ClueNoiseFilter.isNewsLike(s))
            assertFalse("新闻不应弹行程确认：$s", ScheduleClue.looksLikeScheduleClue("短信", s))
        }

        // 3) 广告营销弹窗（含时间、会议室、折后价、退订）拦截
        val adTexts = listOf(
            "【某商城】明天10:00 会议室旁专柜大促，满300减100，领券立减50，回复TD退订",
            "明晚19:00 限时抢购！0元体验课扫码领取，名师训练营招生",
            "【银行】您有 50000 元借款额度待领取，明天 10:00 前激活免息，速点链接",
            "明天下午15:00 出发去机场前先领机票优惠券！特价9.9秒杀抢购"
        )
        for (s in adTexts) {
            assertFalse("广告不应弹行程确认：$s", ScheduleClue.looksLikeScheduleClue("短信", s))
            assertTrue(ScheduleClue.isAdOrNoise(s))
        }

        // 4) 真实个人出票、行程、预约、会议、朋友邮件邀约保持通过
        val trueCases = listOf(
            "【12306】您购买的12月30日G123次列车已出票成功，08:15开，上海虹桥站发车。",
            "您预订的G123次列车明天15:00从南京南站发车，请提前到站候车",
            "【行程提醒】G123次列车明天15:00从南京南站发车",
            "Flight Booking confirmation: CA1831 on Dec 30 at 14:30 pm, Shanghai to Beijing.",
            "【携程】您预订的酒店入住确认：12月30日入住，1晚，酒店确认单已生成",
            "【市一院】挂号成功：您已预约明天 09:30 心内科门诊，请按时就诊",
            "Meeting invitation: 2026-12-31 19:00 年度总结会，会议室 A 座 3 楼",
            "通知：明天下午三点在教一302召开项目评审会议，请准时参加"
        )
        for (s in trueCases) {
            assertTrue("真实行程应识别：$s", ScheduleClue.looksLikeScheduleClue("短信", s))
        }

        val invite1 = EmailClueHelper.EmailClueInput("com.tencent.androidqqmail", "出来玩", "小王", "明天下午3点去新街口海底捞", "通知展开正文")
        val invite2 = EmailClueHelper.EmailClueInput("com.google.android.gm", "在吗", "小李", "周六晚上一起吃饭，地点新街口", "通知展开正文")
        assertTrue(EmailClueHelper.looksLikeEmailSchedule(invite1))
        assertTrue(EmailClueHelper.looksLikeEmailSchedule(invite2))

        val newsMail = EmailClueHelper.EmailClueInput("com.google.android.gm", "新闻早报 | 今日要闻汇总", "Newsletter", "时间：明天10:00 地点：上海。铁路调图 G123 次列车加开", "通知展开正文")
        assertFalse(EmailClueHelper.looksLikeEmailSchedule(newsMail))
    }

    @Test
    fun deviceEventAnniversaryAndHolidayClassification() {
        assertTrue(DeviceCalendar.isAnniversaryEvent("恋爱三周年", "默认日历"))
        assertTrue(DeviceCalendar.isAnniversaryEvent("Tom", "Anniversaries"))
        assertFalse(DeviceCalendar.isAnniversaryEvent("林晓生日", "生日"))
        assertTrue(DeviceCalendar.isHolidayEvent("元旦", "中国节假日", allDay = true))
        assertTrue(DeviceCalendar.isHolidayEvent("端午节", allDay = true))
        assertFalse(DeviceCalendar.isHolidayEvent("妈妈生日", "生日", allDay = true))
    }
}
