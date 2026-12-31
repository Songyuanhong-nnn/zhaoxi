package com.zhaoxi.app

import com.zhaoxi.app.clue.ExpenseClueParser
import com.zhaoxi.app.data.DeviceCalendarImportPlan
import com.zhaoxi.app.data.DeviceEvent
import com.zhaoxi.app.data.EnglishReadingJudge
import com.zhaoxi.app.data.TaskItem
import com.zhaoxi.app.data.TaskType
import com.zhaoxi.app.town.TownWeatherFx
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.time.LocalDate
import kotlin.math.hypot

class V2220FeaturesTest {
    private fun task(id: String, title: String, date: LocalDate, source: String = "manual", type: TaskType = TaskType.TASK, time: String? = null) =
        TaskItem(id = id, title = title, type = type, date = date.toString(), time = time, source = source, itemKind = "task")

    @Test
    fun englishReadingAutoJudgeRequiresDurationProgressAndUnderstanding() {
        val words = 300
        val req = EnglishReadingJudge.requiredSeconds(words)
        assertTrue(req in 40..120)

        // 只有时长和滑到底、没有任何理解核验 → 不算完成（防直接滑看中文翻译）
        val r1 = EnglishReadingJudge.evaluate(EnglishReadingJudge.JudgeInput(req + 10, 0.95f, 0, false), words)
        assertFalse(r1.completed)
        assertFalse(r1.understandingOk)

        // 理解核验过了但有效时长不足（挂机切后台不计时） → 不算完成
        val r2 = EnglishReadingJudge.evaluate(EnglishReadingJudge.JudgeInput(req - 5, 1.0f, 0, true), words)
        assertFalse(r2.completed)
        assertFalse(r2.durationOk)

        // 滑到底比例不足 → 不算完成
        val r3 = EnglishReadingJudge.evaluate(EnglishReadingJudge.JudgeInput(req + 20, 0.70f, 3, false), words)
        assertFalse(r3.completed)

        // 三条件齐全（答对自测 或 查满3个生词） → 自动判定完成
        assertTrue(EnglishReadingJudge.evaluate(EnglishReadingJudge.JudgeInput(req, 0.85f, 0, true), words).completed)
        assertTrue(EnglishReadingJudge.evaluate(EnglishReadingJudge.JudgeInput(req, 0.9f, 3, false), words).completed)

        val today = LocalDate.of(2026, 12, 31)
        val tasks = listOf(
            task("hw_en", "英语阅读理解练习", today),
            task("hw_cn", "语文阅读笔记", today),
            task("done", "背单词30个", today).copy(done = true)
        )
        assertEquals("hw_en", EnglishReadingJudge.matchEnglishTask(tasks, today)?.id)

        val q = EnglishReadingJudge.buildQuiz(listOf("apple" to "苹果", "river" to "河流", "stone" to "石头", "light" to "光", "wind" to "风"), 3)!!
        assertEquals(4, q.options.size)
        assertEquals(4, q.options.distinct().size)
        assertTrue(q.correctCn in q.options)
        assertTrue(EnglishReadingJudge.isQuizAnswerCorrect(q, q.correctCn))
        assertFalse(EnglishReadingJudge.isQuizAnswerCorrect(q, q.options.first { it != q.correctCn }))

        val nr = File("src/main/java/com/zhaoxi/app/ui/screens/NewsReaderScreen.kt").readText()
        assertFalse("阅读页不得再保留手动打卡按钮", nr.contains("我读完了一次"))
        assertTrue(nr.contains("recordAutoJudgedSession"))
    }

    @Test
    fun wechatAndAlipayExpenseParserOnlyAcceptsRealExpense() {
        val wx = ExpenseClueParser.parse("com.tencent.mm", "微信支付凭证", "收款方：星巴克咖啡\n支付金额：¥28.50\n支付成功")!!
        assertEquals(28.50, wx.amount, 0.001)
        assertEquals("餐饮", wx.category)
        assertEquals("微信支付", wx.sourceLabel)
        assertTrue(wx.merchant.contains("星巴克"))

        val ali = ExpenseClueParser.parse("com.eg.android.AlipayGphone", "支付宝支出通知", "支出 ¥46.00\n商户：地铁乘车码\n支付成功")!!
        assertEquals(46.0, ali.amount, 0.001)
        assertEquals("交通", ali.category)

        // 学习 / 日用 / 娱乐 / 其他分类映射正确
        assertEquals("学习", ExpenseClueParser.parse("com.tencent.mm", "微信支付", "商户：新华书店 支付 ¥35.00 支付成功")!!.category)
        assertEquals("娱乐", ExpenseClueParser.parse("com.eg.android.AlipayGphone", "支出", "支付宝支付成功 ¥59.0 万达影城电影票")!!.category)
        assertEquals("日用", ExpenseClueParser.parse("com.tencent.mm", "微信支付", "收款方：永辉超市 金额¥88.00 支付成功")!!.category)

        // 广告、收款、退款、红包领取、收益、非指定 App 全部拒绝
        val rejected = listOf(
            Triple("com.tencent.mm", "微信支付", "支付有礼！领红包最高88元，明天10:00开抢 ¥18.00"),
            Triple("com.tencent.mm", "收款到账", "微信支付收款到账 ¥50.00"),
            Triple("com.eg.android.AlipayGphone", "退款成功", "支付宝退款成功 ¥18.00"),
            Triple("com.tencent.mm", "红包", "你领取了一个红包 ¥6.66"),
            Triple("com.ss.android.article.news", "消费新闻", "微信支付消费趋势 ¥99.00"),
            Triple("com.android.mms", "扣款", "账户消费人民币50元")
        )
        for ((pkg, t, b) in rejected) {
            assertNull("不应识别为消费线索：$b", ExpenseClueParser.parse(pkg, t, b))
        }

        // 弹窗与账本确认接线存在
        val ls = File("src/main/java/com/zhaoxi/app/clue/ZhaoxiNotificationListener.kt").readText()
        assertTrue(ls.contains("ACTION_EXPENSE_CONFIRM") && ls.contains("ExpenseClueParser.parse"))
        val ma = File("src/main/java/com/zhaoxi/app/MainActivity.kt").readText()
        assertTrue(ma.contains("state.addLedger(dateIso, amt, cat, note = merchant)"))
    }

    @Test
    fun townWeatherMappingAndHailFleeVectorAreCorrect() {
        assertTrue(TownWeatherFx.from(61, "小雨", 8).raining)
        assertTrue(TownWeatherFx.from(61, "小雨", 8).umbrellaFor(0))
        assertFalse(TownWeatherFx.from(61, "小雨", 8).umbrellaFor(2))

        val snow = TownWeatherFx.from(73, "中雪", 12)
        assertTrue(snow.snowing)
        assertFalse(snow.raining)
        assertTrue(TownWeatherFx.weatherTag(snow).contains("穿厚"))

        val hail = TownWeatherFx.from(96, "冰雹", 20)
        assertTrue(hail.hailing)
        assertFalse(hail.needsUmbrella)
        assertTrue(TownWeatherFx.weatherTag(hail).contains("逃跑"))

        assertEquals(2, TownWeatherFx.from(0, "晴", 45).windLevel)
        assertEquals(3, TownWeatherFx.from(0, "狂风", 70).windLevel)
        assertTrue(TownWeatherFx.from(45, "雾", 5).foggy)
        assertFalse(TownWeatherFx.from(0, "晴", 3).hasAny)

        val v1 = TownWeatherFx.hailFleeVector(1, 10_000L)
        assertEquals(1.0, hypot(v1.first.toDouble(), v1.second.toDouble()), 0.01)
        val angles = (0..20).map { TownWeatherFx.hailFleeVector(1, 10_000L + it * 80L).first }.toSet()
        assertTrue("冰雹逃窜方向应随时间频繁变化", angles.size >= 8)
    }

    @Test
    fun duplicateHolidaysAreDeduplicatedAndManagedDuplicatesPruned() {
        val today = LocalDate.of(2026, 12, 30)
        val evA = DeviceEvent("2027-01-01", "元旦", eventId = 901, holiday = true, allDay = true, calendarName = "中国节假日A")
        val evB = DeviceEvent("2027-01-01", "元旦节", eventId = 902, holiday = true, allDay = false, time = "00:00", calendarName = "节假日日历B")
        val r = DeviceCalendarImportPlan.plan(
            events = listOf(evA, evB), builtinHolidays = com.zhaoxi.app.data.HolidayExperience.builtinForYear(2027),
            existingTasks = emptyList(), selfEventIds = emptySet(),
            prevState = DeviceCalendarImportPlan.ImportState(), today = today
        )
        assertEquals(1, r.toAdd.count { it.date == "2027-01-01" })

        // 存量两个不同来源的托管重复条目被清理为一个，且绝不动用户手动录入的节日任务
        val m1 = task("keep", "元旦", LocalDate.of(2027, 1, 1), source = "festival")
        val m2 = task("dup1", "元旦", LocalDate.of(2027, 1, 1), source = "device_calendar")
        val manual = task("user_manual", "元旦", LocalDate.of(2027, 1, 1), source = "manual")
        val dd = DeviceCalendarImportPlan.pruneManagedDuplicates(listOf(manual, m1, m2))
        assertEquals(1, dd.removedCount)
        assertTrue(dd.remappedTaskIds.containsKey("dup1"))
        assertTrue(dd.tasks.any { it.id == "user_manual" })
        assertEquals(1, dd.tasks.count { it.id in setOf("keep", "dup1") })
    }

    @Test
    fun townLayoutFixesPresentInSource() {
        val mapSpec = File("src/main/java/com/zhaoxi/app/ui/screens/TownMapSpec.kt").readText()
        assertFalse(mapSpec.contains("Hotspot(\"fountain\""))
        val geo = File("src/main/java/com/zhaoxi/app/ui/screens/TownWorldGeometry.kt").readText()
        assertFalse(geo.contains("喷泉石盆"))
        val tg = File("src/main/java/com/zhaoxi/app/ui/screens/TownGame.kt").readText()
        assertFalse("画布中央不再放节日大红胶囊标题", tg.contains("pill(bannerText"))
        assertTrue(tg.contains("TownWeatherView.drawScreenWeather"))
        assertTrue(tg.contains("TownWeatherView.drawNpcGear"))
        assertTrue(tg.contains("panicHail = weatherVisual.hailing"))
        assertFalse(tg.contains("喷泉（三层水花弧线）"))
    }
}
