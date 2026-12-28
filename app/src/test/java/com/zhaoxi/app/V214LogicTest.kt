package com.zhaoxi.app

import com.zhaoxi.app.data.AdvanceReminders
import com.zhaoxi.app.data.ConflictKind
import com.zhaoxi.app.data.ScheduleOrdering
import com.zhaoxi.app.data.TaskConflictDetector
import com.zhaoxi.app.data.TaskItem
import com.zhaoxi.app.data.TaskStore
import com.zhaoxi.app.data.TaskType
import com.zhaoxi.app.data.TitleRefiner
import com.zhaoxi.app.data.DailyFeedService
import com.zhaoxi.app.data.FeedItem
import com.zhaoxi.app.data.HighlightItem
import com.zhaoxi.app.data.Profile
import com.zhaoxi.app.ai.AgnesPolisher
import com.zhaoxi.app.focus.GameHallRecords
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class V214LogicTest {
    private val today = LocalDate.of(2026, 12, 28)
    private val now = LocalDateTime.of(2026, 12, 28, 17, 50)

    private fun task(
        id: String, title: String, time: String?, date: String = today.toString(),
        done: Boolean = false, type: TaskType = TaskType.TASK, important: Boolean = false
    ) = TaskItem(id = id, title = title, type = type, date = date, time = time, done = done, important = important, createdAt = 100L)

    @Test
    fun pendingFirstAndNearestTimeWins() {
        val list = listOf(
            task("done1", "已完成早会", "08:00", done = true),
            task("old08", "早上过时未做", "08:30"),
            task("night21", "晚上任务", "21:00"),
            task("next18", "最近要做", "18:30"),
            task("allday", "全天交表", null),
            task("missed17", "刚错过", "17:20", important = true)
        )
        val sorted = ScheduleOrdering.sortAgenda(list, now).map { it.id }
        // 未完成一律在已完成前面
        assertEquals("done1", sorted.last())
        // 接下来最近的任务排最前（18:30 在 21:00 前，早上的 08:30 老任务不能压住新加的 18:30）
        assertTrue(sorted.indexOf("next18") < sorted.indexOf("night21"))
        assertTrue(sorted.indexOf("next18") < sorted.indexOf("old08"))
        assertTrue(sorted.indexOf("night21") < sorted.indexOf("old08"))
        assertTrue(sorted.indexOf("old08") < sorted.indexOf("done1"))
    }

    @Test
    fun sortAgendaTiesAndImportantStarDoesNotOverrideNearTime() {
        val near = task("near", "20:00", "20:00")
        val farStar = task("star", "23:00", "23:00", important = true)
        val sorted = ScheduleOrdering.sortAgenda(listOf(farStar, near), now)
        assertEquals("near", sorted.first().id)
    }

    @Test
    fun staleTasksAndRecentOverdueIgnoreAncientJunk() {
        val list = listOf(
            task("s1", "上周欠的", "10:00", date = "2026-12-20"),
            task("s2", "去年欠的", "10:00", date = "2026-12-01", done = true),
            task("recent", "今天早些未做", "15:00")
        )
        assertEquals(listOf("s1"), ScheduleOrdering.stalePendingTasks(list, today).map { it.id })
        assertEquals(1, ScheduleOrdering.overdueWithinDays(list, now))
    }

    @Test
    fun advanceReminderPhraseParsingAndLabels() {
        assertEquals(listOf(30), AdvanceReminders.parseFromText("明天下午三点开会，提前半小时提醒我"))
        assertEquals(listOf(90), AdvanceReminders.parseFromText("开会提前一个半小时提醒"))
        assertEquals(listOf(1440), AdvanceReminders.parseFromText("论文截止，提前一天提醒我"))
        assertEquals(listOf(2880), AdvanceReminders.parseFromText("考试提前两天提醒"))
        assertEquals(listOf(30, 60), AdvanceReminders.parseFromText("提前30分钟和提前1小时都提醒").let { it.sorted() })
        assertTrue(AdvanceReminders.parseFromText("下午三点普通开会").isEmpty())
        assertEquals("1 天", AdvanceReminders.labelOf(1440))
        assertEquals("提前1小时", AdvanceReminders.shortLabel(60))
    }

    @Test
    fun taskStoreRoundTripsAdvanceRemindersAndMemoryPhoto() {
        val base = TaskStore.freshData()
        val t = task("t9", "旅行纪念", "10:00").copy(advanceRemindMins = listOf(30, 1440), memoryPhoto = "p_test_1.jpg", place = "苏州")
        val raw = TaskStore.encode(base.copy(tasks = listOf(t)))
        val back = TaskStore.decode(raw).tasks.first()
        assertEquals(listOf(30, 1440), back.advanceRemindMins)
        assertEquals("p_test_1.jpg", back.memoryPhoto)
        assertEquals("苏州", back.place)
    }

    @Test
    fun conflictTimeOverlapDetected() {
        val exist = listOf(task("e1", "产品评审会议", "15:00", type = TaskType.MEETING))
        val inc = listOf(task("n1", "和老师约谈", "15:30", type = TaskType.MEETING))
        val cf = TaskConflictDetector.findConflicts(inc, exist)
        assertEquals(1, cf.size)
        assertEquals(ConflictKind.TIME_OVERLAP, cf[0].kind)
    }

    @Test
    fun conflictSemanticDuplicateButDifferentSubjectsNotFalsePositive() {
        assertTrue(TaskConflictDetector.isSemanticallyDuplicate("交论文", "提交毕业论文"))
        assertFalse(TaskConflictDetector.isSemanticallyDuplicate("交数学作业", "交语文作业"))
        val exist = listOf(task("e1", "提交毕业论文初稿", "10:00"))
        val inc = listOf(task("n1", "交论文初稿", "19:00"))
        val cf = TaskConflictDetector.findConflicts(inc, exist)
        assertTrue(cf.any { it.kind == ConflictKind.DUPLICATE_SEMANTIC })
    }

    @Test
    fun conflictContradictionRestVersusMeetingAndIgnoreCompletedOld() {
        val exist = listOf(task("e1", "实验室组会", "14:00", type = TaskType.MEETING))
        val rest = listOf(task("n1", "下午休息一天", null))
        assertTrue(TaskConflictDetector.findConflicts(rest, exist).any { it.kind == ConflictKind.CONTRADICTION })
        // 旧任务已完成时不再算时间冲突
        val doneOld = exist.map { it.copy(done = true) }
        assertTrue(TaskConflictDetector.findConflicts(rest, doneOld).isEmpty())
        // 跨天不算冲突
        assertTrue(TaskConflictDetector.findConflicts(listOf(task("n2", "实验室组会", "14:00", date = "2026-12-29")), exist).isEmpty())
    }

    @Test
    fun clipboardScheduleTextClassifier() {
        assertTrue(ScheduleOrdering.looksLikeScheduleText("明天 15:00 实验室组会\n后天 全天 交课程论文"))
        assertFalse(ScheduleOrdering.looksLikeScheduleText("哈哈哈哈今天天气真好我们聊聊天吧"))
        assertFalse(ScheduleOrdering.looksLikeScheduleText("https://example.com/meeting"))
        assertFalse(ScheduleOrdering.looksLikeScheduleText("   "))
    }

    @Test
    fun titleRefinerNounPhrasesKeepQualifiers() {
        assertEquals("论文投稿", TitleRefiner.refine("我需要把论文投稿上去"))
        assertEquals("毕业论文提交", TitleRefiner.refine("今天下午把毕业论文提交上去"))
        assertEquals("实验报告", TitleRefiner.refine("写实验报告"))
        assertEquals("高数作业", TitleRefiner.refine("高数作业"))
        assertEquals("高数作业提交", TitleRefiner.refine("交高数作业"))
        assertEquals("实验室大组会", TitleRefiner.refine("开实验室大组会"))
        assertEquals("学费缴纳", TitleRefiner.refine("交学费"))
        assertEquals("项目评审", com.zhaoxi.app.parser.SmartParser.parse("明天上午十点整项目评审", today).first().title)
        assertEquals("整理周报", TitleRefiner.refine("整理周报"))
    }

    @Test
    fun agnesRequestAndResponseParsingWorksWithFencesAndNoise() {
        val body = AgnesPolisher.buildRequestBody("agnes-3.0-flash", listOf("把论文交一下", "开组会"))
        assertTrue(body.contains("agnes-3.0-flash"))
        assertFalse(body.contains("chat/completions"))
        val resp = """{"choices":[{"message":{"content":"```json\n[{\"i\":0,\"t\":\"论文投稿\"},{\"i\":1,\"t\":\"组会\"},{\"i\":99,\"t\":\"超范围忽略\"}]\n```"}}]}"""
        val m = AgnesPolisher.parseResponseTitles(resp)
        assertEquals("论文投稿", m[0])
        assertEquals("组会", m[1])
        assertTrue(AgnesPolisher.parseResponseTitles("not json").isEmpty())
    }

    @Test
    fun hallRecordsKeepOnlyTopThreeByValueAndDedupe() {
        var list = listOf<GameHallRecords.Entry>()
        list = GameHallRecords.insertTop3(list, GameHallRecords.Entry(10, "a", "01", "k1"))
        list = GameHallRecords.insertTop3(list, GameHallRecords.Entry(50, "b", "02", "k2"))
        list = GameHallRecords.insertTop3(list, GameHallRecords.Entry(30, "c", "03", "k3"))
        list = GameHallRecords.insertTop3(list, GameHallRecords.Entry(20, "d", "04", "k4"))
        assertEquals(listOf(50, 30, 20), list.map { it.value })
        list = GameHallRecords.insertTop3(list, GameHallRecords.Entry(60, "b2", "05", "k2"))
        assertEquals(listOf(60, 30, 20), list.map { it.value })
        assertEquals(3, list.size)
    }

    @Test
    fun todayHighlightTwoSlotsAreDistinctAndNearest() {
        val now = LocalDateTime.of(2026, 12, 28, 17, 50)
        val zone = java.time.ZoneId.systemDefault()
        fun ms(d: LocalDate, hm: String) = LocalDateTime.of(d, java.time.LocalTime.parse(hm)).atZone(zone).toInstant().toEpochMilli()
        val cands = listOf(
            HighlightItem("ongoing", "产品会议", "", "会议", ms(today, "17:30"), ms(today, "18:30")),
            HighlightItem("farNight", "背单词", "", "任务", ms(today, "22:00"), ms(today, "22:30")),
            HighlightItem("tomorrowMorning", "明天考试", "", "考试", ms(today.plusDays(1), "09:00"), ms(today.plusDays(1), "11:00")),
            HighlightItem("near19", "晚饭聚餐", "", "聚餐", ms(today, "19:00"), ms(today, "20:00"))
        )
        val (p, t) = com.zhaoxi.app.data.TodayHighlightPicker.pick(cands, now)
        assertEquals("ongoing", p?.key)
        assertEquals("near19", t?.key)
        assertNotEquals(p?.key, t?.key)
        assertTrue(com.zhaoxi.app.data.TodayHighlightPicker.isBirthdayOrMemorial("妈妈生日"))
    }

    @Test
    fun dailyFeedInterestMatchesMajorAndOverride() {
        val p = Profile(stage = "大二", major = "计算机科学与技术", interests = setOf("编程"))
        assertEquals("tech", DailyFeedService.interestKeyFor(p, "auto").first)
        assertEquals("finance", DailyFeedService.interestKeyFor(p, "finance").first)
        val items = listOf(FeedItem("某地旅游政策调整", "", "s", tagLabel = "a"), FeedItem("人工智能大模型与开源芯片新进展", "", "s", tagLabel = "b"))
        assertEquals("人工智能大模型与开源芯片新进展", DailyFeedService.rankByKeywords(items, "tech").first().title)
    }

    @Test
    fun noiseDspImmediatelySilencesDeselectedTimbres() {
        val dsp = com.zhaoxi.app.focus.NoiseDsp(22050)
        val full = (0 until 512).map { dsp.nextSample(setOf("rain", "fire"), 0.8f) }
        assertTrue(full.any { kotlin.math.abs(it) > 1e-6 })
        // 取消全部勾选 → 混音输出立刻全为 0（不留尾音）
        val afterAllOff = (0 until 512).map { dsp.nextSample(emptySet(), 0.8f) }
        assertTrue(afterAllOff.all { it == 0.0 })
        // 取消 rain 只剩 fire → 输出只含 fire 分量
        val onlyFire = (0 until 512).map { dsp.nextSample(setOf("fire"), 0.8f) }
        assertTrue(onlyFire.any { kotlin.math.abs(it) > 1e-6 })
        assertTrue(afterAllOff.none { it != 0.0 })
    }

    @Test
    fun ocrConfidenceSeparatesHighFromLowQuality() {
        val clearExamText = "2026-2027学年第一学期期末考试准考证 科目：线性代数 日期：2026-12-29 考试时间：09:00-11:00 考场：教一205 座位号：18"
        val hi = com.zhaoxi.app.ai.OcrConfidence.examScore(clearExamText, "线性代数", "2026-12-29", "09:00", "教一205", "18")
        assertTrue("clear exam should be >=0.85: $hi", hi >= com.zhaoxi.app.ai.OcrConfidence.THRESHOLD)
        val fuzzyText = "考诋 | 数學 1O:3O □□ ~  2026 ？"
        val lo = com.zhaoxi.app.ai.OcrConfidence.examScore(fuzzyText, "数學", "", "", "", "")
        assertTrue("fuzzy exam should be <0.85: $lo", lo < com.zhaoxi.app.ai.OcrConfidence.THRESHOLD)

        val goodMeeting = "腾讯会议通知 会议主题：实验室大组会 明天下午三点 会议号：123-456-789 https://meeting.tencent.com/dm/abc"
        val mh = com.zhaoxi.app.ai.OcrConfidence.meetingScore(goodMeeting, hasMeetingNo = true, hasTime = true, hasLink = true, hasTopic = true)
        assertTrue("good meeting >=0.85: $mh", mh >= com.zhaoxi.app.ai.OcrConfidence.THRESHOLD)
        val ml = com.zhaoxi.app.ai.OcrConfidence.meetingScore("会 □ □ 3o", hasMeetingNo = false, hasTime = false, hasLink = false, hasTopic = false)
        assertTrue("garbled meeting <0.85: $ml", ml < com.zhaoxi.app.ai.OcrConfidence.THRESHOLD)

        // 去敏：遮姓名/学号/身份证，但保留会议号（9位）不被误杀
        val raw = "姓名：张三 学号：202312345678 身份证 11010519491231002X 会议号：123-456-789"
        val sanitized = com.zhaoxi.app.ai.OcrConfidence.sanitizeForAi(raw)
        assertFalse(sanitized.contains("张三"))
        assertFalse(sanitized.contains("11010519491231002X"))
        assertTrue(sanitized.contains("123-456-789"))
    }

    @Test
    fun aiQuotaJsonAndItemMappingAreRobust() {
        val qObj = org.json.JSONObject("""{"ok":true,"parseLimit":2,"parseUsed":1,"parseFreeLeft":1,"parseExtraLeft":5,"ocrLimit":4,"ocrUsed":4,"ocrFreeLeft":0,"ocrExtraLeft":2}""")
        val q = com.zhaoxi.app.ai.AiQuotaClient.parseQuotaJson(qObj, loggedIn = true, providerReady = true)
        assertEquals(1, q.parseFreeLeft)
        assertEquals(6, q.parseTotalLeft)
        assertEquals(0, q.ocrFreeLeft)
        assertEquals(2, q.ocrTotalLeft)
        assertEquals(2, q.ocrFreeLeft + q.ocrExtraLeft)

        val itemsJson = """[{"title":"论文投稿","date":"2026-12-30","time":"15:00","type":"任务","place":""},{"title":"组会","date":"bad-date","time":"bad-time","type":"会议"},{"title":""}]"""
        val items = com.zhaoxi.app.ai.AiQuotaClient.mapAiItemsJson(itemsJson, "2026-12-28", "原文")
        assertEquals(2, items.size)
        assertEquals("论文投稿", items[0].title)
        assertEquals("15:00", items[0].time)
        assertEquals("2026-12-28", items[1].date) // invalid date falls back to todayIso
        assertEquals(null, items[1].time)
        assertEquals(com.zhaoxi.app.data.TaskType.MEETING, items[1].type)
        assertEquals("agnes_ai", items[0].source)
    }

    @Test
    fun timeFrameNlpUserSentenceNeverGluesRestOrOrphanTimeIntoTitle() {
        val d = LocalDate.of(2026, 12, 28)
        for (input in listOf(
            "今天晚上需要把论文上传上去，明天放假一天，后天的下午1点~4点",
            "今天晚上需要把论文上传上去明天放假一天后天的下午1点~4点"
        )) {
            val tasks = com.zhaoxi.app.parser.SmartParser.parse(input, d, 19)
            assertEquals("只有论文上传一件事，放假与悬空时段不单独成任务：$tasks", 1, tasks.size)
            val t = tasks[0]
            assertEquals(LocalDate.parse("2026-12-28"), t.localDate())
            assertFalse("标题不能含放假或时间词：" + t.title, t.title.contains("放假") || t.title.contains("明天") || t.title.contains("后天") || t.title.contains("下午"))
            assertEquals("标题精确为论文上传，不含天的需要等残渣", "论文上传", t.title)
            assertEquals("不能被悬空的后天13:00抢时间，日期必须是今天", "2026-12-28", t.date)
            assertTrue("时刻不能错成后天的13:00", t.time != "13:00")
            assertTrue("大概时间是晚上/今晚", t.timePhrase.orEmpty().let { it.contains("晚上") || it.contains("今晚") })
            assertFalse("note 不写过程话术", t.note.contains("核对") || t.note.contains("置信") || t.note.contains("未说明"))
            assertTrue("框架内有大概时间标签 timePhrase 非空", !t.timePhrase.isNullOrBlank())
        }
        val examSlot = com.zhaoxi.app.parser.SmartParser.parse("后天的下午1点~4点 开项目评审会", d, 12)
        assertEquals(1, examSlot.size)
        assertEquals("2026-12-30", examSlot[0].date)
        assertEquals("13:00", examSlot[0].time)
        assertTrue(examSlot[0].note.contains("13:00–16:00"))
        assertTrue(examSlot[0].timePhrase.orEmpty().contains("下午"))
    }

    @Test
    fun scheduleClueFiltersOtpAdsAndKeepsRealTravelAndMeeting() {
        val today = LocalDate.of(2026, 12, 28)
        assertFalse(com.zhaoxi.app.clue.ScheduleClue.looksLikeScheduleClue("1069", "【京东】您的验证码是 839201，5分钟内有效，请勿泄露。明天会议可忽略"))
        assertFalse(com.zhaoxi.app.clue.ScheduleClue.looksLikeScheduleClue("1060", "尊敬的用户，您的套餐余量充足，回复TD退订"))
        assertTrue(com.zhaoxi.app.clue.ScheduleClue.looksLikeScheduleClue("短信", "您预订的G123次列车明天15:00从南京南站发车，请提前到站候车"))
        val list = com.zhaoxi.app.clue.ScheduleClue.extractCandidates(
            listOf(
                "短信" to "验证码 998877 勿泄露",
                "短信" to "【行程提醒】G123次列车明天15:00从南京南站发车",
                "微信" to "通知：明天下午三点在教一302召开项目评审会议，请准时参加"
            ), emptyList(), today
        )
        assertEquals(2, list.size)
        assertTrue(list.all { it.task.title.isNotBlank() && !it.task.title.contains("验证码") })
    }

    @Test
    fun adaptivePlannerNeverPullsWeeksOldTasksIntoToday() {
        val today = LocalDate.of(2026, 12, 28)
        val ancient = TaskItem(id = "old1", title = "上古遗留任务", type = TaskType.TASK, date = "2026-12-01", done = false)
        val recentOverdue = TaskItem(id = "recent1", title = "昨天未完成作业", type = TaskType.HOMEWORK, date = "2026-12-27", done = false)
        val res = com.zhaoxi.app.parser.AdaptivePlanner.plan(listOf(ancient, recentOverdue), today, java.time.LocalTime.of(10, 0))
        val ancAfter = res.tasks.first { it.id == "old1" }
        assertEquals("2026-12-01", ancAfter.date) // 超 3 天前老旧任务留在历史，不被拉进今天
        assertTrue(res.tasks.first { it.id == "recent1" }.date >= today.toString())
    }

    @Test
    fun noiseTimbresAreDistinctAndCricketsSitInHighBand() {
        // 同一 seed 下各音色频谱/包络特征显著不同（虫鸣高频能量占比显著高于棕噪，火车节奏起伏方差大于粉噪）
        fun run(id: String): DoubleArray {
            val d = com.zhaoxi.app.focus.NoiseDsp(22050, seed = 42L)
            return DoubleArray(22050) { d.nextSample(setOf(id), 1f) }
        }
        val cricket = run("night")
        val brown = run("brown")
        val train = run("train")
        val pink = run("pink")
        fun rms(a: DoubleArray) = kotlin.math.sqrt(a.sumOf { it * it } / a.size)
        fun roughness(a: DoubleArray) = rms(a.indices.drop(1).map { a[it] - a[it - 1] }.toDoubleArray()) / rms(a).coerceAtLeast(1e-6)
        assertTrue("虫鸣高频变化率应显著高于棕噪", roughness(cricket) > roughness(brown) * 3)
        fun blockRmsVariance(a: DoubleArray): Double {
            val b = a.toList().chunked(1102).map { rms(it.toDoubleArray()) }
            val m = b.average()
            return b.sumOf { (it - m) * (it - m) } / m * b.size * 0 + b.map { (it - m) * (it - m) }.average() / (m * m)
        }
        assertTrue("列车节奏包络起伏应大于均匀粉噪", blockRmsVariance(train) > blockRmsVariance(pink))
    }

    @Test
    fun weatherChineseProvinceAndCityNormalizationWorks() {
        assertEquals("江苏", com.zhaoxi.app.weather.WeatherService.normalizeChineseProvince("Jiangsu Sheng"))
        assertEquals("江苏", com.zhaoxi.app.weather.WeatherService.normalizeChineseProvince("Jiangsu Province"))
        assertEquals("北京", com.zhaoxi.app.weather.WeatherService.normalizeChineseProvince("Beijing"))
        assertEquals("南京", com.zhaoxi.app.weather.WeatherService.normalizeChineseCity("Nanjing"))
        assertEquals("江苏", com.zhaoxi.app.weather.WeatherService.normalizeChineseProvince("江苏"))
    }
}
