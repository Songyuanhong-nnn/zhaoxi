package com.zhaoxi.app

import com.zhaoxi.app.clue.BankNoticeParser
import com.zhaoxi.app.clue.ExpenseClueParser
import com.zhaoxi.app.data.LedgerEntry
import com.zhaoxi.app.data.ProcessSchedule
import com.zhaoxi.app.data.TaskType
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.time.LocalDate

class V2251BankNoticeTest {
    private fun readSrc(rel: String): String = File(rel.removePrefix("app/")).readText(Charsets.UTF_8)

    @Test
    fun majorBankPackagesRecognizedWithChineseLabels() {
        val expectedPkgs = mapOf(
            "com.icbc" to "工商银行",
            "com.chinamworld.main" to "建设银行",
            "com.android.bankabc" to "农业银行",
            "com.chinamworld.bocmbci" to "中国银行",
            "com.bankcomm.BankComm" to "交通银行",
            "com.yitong.mbank.psbc" to "邮储银行",
            "cmb.pb" to "招商银行",
            "com.spdbccc.app" to "浦发银行",
            "com.citicbank.mobilebank" to "中信银行",
            "cn.com.cmbc.newmbank" to "民生银行",
            "com.cib.cibmb" to "兴业银行",
            "com.cebbank.mobile.cemb" to "光大银行",
            "com.pingan.paces.ccms" to "平安银行",
            "com.hxb.mobileclient" to "华夏银行",
            "com.cgbchina.xpt" to "广发银行"
        )
        for ((pkg, name) in expectedPkgs) {
            assertTrue("$name 包名 $pkg 必须被识别为银行来源", BankNoticeParser.isBankSource(pkg))
            assertEquals(name, BankNoticeParser.bankNameForPackage(pkg))
            assertTrue(BankNoticeParser.BANK_PACKAGES.containsKey(pkg))
        }
        assertTrue(BankNoticeParser.BANK_PACKAGES.size >= 25)
        // 标题带银行名的城商行/农商行通用兜底
        assertTrue(BankNoticeParser.isBankSource("com.example.bankapp", "江苏紫金农村商业银行 入账通知"))
        assertEquals("江苏紫金农村商业银行", BankNoticeParser.bankNameForPackage("com.example.bankapp", "江苏紫金农村商业银行 入账通知"))
        // 普通短信包名且标题无银行名不认（与 ExpenseClueParser 对 com.android.mms 的拦截保持一致）
        assertFalse(BankNoticeParser.isBankSource("com.android.mms", "扣款", "账户消费人民币50元"))
        assertNull(BankNoticeParser.parse("com.android.mms", "扣款", "账户消费人民币50元"))
        assertNull(ExpenseClueParser.parse("com.android.mms", "扣款", "账户消费人民币50元"))
    }

    @Test
    fun bankExpenseNotificationsParseAmountMerchantAndCategorySkippingBalance() {
        val d1 = BankNoticeParser.parse("com.icbc", "工商银行", "您尾号1234卡于1月1日快捷支付支出人民币1,234.56元，交易商户：虚构鲜丰水果店。账户余额：56,789.00元", nowDate = LocalDate.of(2027, 1, 1))!!
        assertEquals("expense", d1.direction)
        assertEquals(1234.56, d1.amount, 0.001)
        assertEquals("工商银行", d1.bankName)
        assertFalse("备注/对方名不得含卡号尾号数字串", d1.counterparty.contains("1234"))
        assertEquals("日用", d1.category) // 水果店按账本既有 categoryOf 规则归日用
        assertEquals("餐饮", ExpenseClueParser.categoryOf("虚构小厨面馆"))

        val d2 = BankNoticeParser.parse("cmb.pb", "招商银行", "交易金额：¥45.80\n交易类型：快捷支付\n商户名称：虚构城市地铁\n可用余额 3,120.55 元", nowDate = LocalDate.of(2027, 1, 1))!!
        assertEquals(45.80, d2.amount, 0.001)
        assertEquals("交通", d2.category)

        val d3 = BankNoticeParser.parse("com.chinamworld.main", "建设银行", "您尾号8888账户还款扣款 CNY 3,680.00 元，摘要：个人住房贷款", nowDate = LocalDate.of(2027, 1, 1))!!
        assertEquals("expense", d3.direction)
        assertEquals(3680.0, d3.amount, 0.001)
        assertTrue(d3.isMonthlyPattern)

        // 银行 App 通知即使带「账户余额」巨大数字，也优先取扣款金额而非余额
        val d4 = BankNoticeParser.parse("com.android.bankabc", "农业银行", "【农业银行】您账户尾号6666于01月01日10:30完成消费支出28.50元，当前账户余额88,888.88元。", nowDate = LocalDate.of(2027, 1, 1))!!
        assertEquals(28.50, d4.amount, 0.001)
    }

    @Test
    fun weekendPayoutAndMonthlyPayrollDetectedSeparatelyFromExpenseTotal() {
        // 2027-01-02 是周六（周末打款）
        val sat = LocalDate.of(2027, 1, 2)
        assertEquals(java.time.DayOfWeek.SATURDAY, sat.dayOfWeek)
        val w = BankNoticeParser.parse("com.icbc", "工商银行", "您尾号1234账户于周六收到代发工资转入人民币8,650.00元，交易金额8,650.00元，账户余额20,000.00元", nowDate = sat)!!
        assertEquals("income", w.direction)
        assertEquals(8650.0, w.amount, 0.001)
        assertTrue("周六打款必须标记周末打款", w.isWeekendPayout)
        assertTrue("代发工资必须识别为每月规律打款", w.isMonthlyPattern)
        assertEquals("收入", w.category)

        // 工作日打款不标周末，但仍标月度规律与明确「每月10日」日期
        val workday = LocalDate.of(2027, 1, 8) // 周五
        assertEquals(java.time.DayOfWeek.FRIDAY, workday.dayOfWeek)
        val m = BankNoticeParser.parse("cmb.pb", "招商银行", "代发工资入账 ¥12,800.00，附言：每月10日固定发薪", nowDate = workday)!!
        assertEquals("income", m.direction)
        assertFalse(m.isWeekendPayout)
        assertTrue(m.isMonthlyPattern)
        assertEquals(10, m.monthlyDay)

        // 普通转账入账（非月度规律）
        val t = BankNoticeParser.parse("com.chinamworld.bocmbci", "中国银行", "您尾号2222账户转账收入人民币520.00元，对方户名：虚构同事小林", nowDate = LocalDate.of(2027, 1, 4))!!
        assertEquals("income", t.direction)
        assertEquals(520.0, t.amount, 0.001)
        assertFalse(t.isMonthlyPattern)
        assertTrue(t.counterparty.contains("小林"))
    }

    @Test
    fun nextMonthlyDateHandlesMonthEndAndCarryOver() {
        assertEquals(LocalDate.of(2027, 1, 15), BankNoticeParser.nextMonthlyDate(LocalDate.of(2027, 1, 2), 15))
        // 1 月 20 日找每月 15 日 → 下月 2 月 15 日
        assertEquals(LocalDate.of(2027, 2, 15), BankNoticeParser.nextMonthlyDate(LocalDate.of(2027, 1, 20), 15))
        // 1 月 10 日找每月 31 日 → 当月 1 月 31 日（尚未到打款日）
        assertEquals(LocalDate.of(2027, 1, 31), BankNoticeParser.nextMonthlyDate(LocalDate.of(2027, 1, 10), 31))
        // 2 月 10 日找每月 31 日 → 2 月只有 28 天（2027 非闰年）→ 2 月 28 日
        assertEquals(LocalDate.of(2027, 2, 28), BankNoticeParser.nextMonthlyDate(LocalDate.of(2027, 2, 10), 31))
        // 月末当天已到期则顺延下月月末
        assertEquals(LocalDate.of(2027, 2, 28), BankNoticeParser.nextMonthlyDate(LocalDate.of(2027, 1, 31), 31))
        // 2028 闰年 2 月 29 日
        assertEquals(LocalDate.of(2028, 2, 29), BankNoticeParser.nextMonthlyDate(LocalDate.of(2028, 1, 31), 31))
    }

    @Test
    fun bankMarketingLoanOtpAndFailedTxAreStrictlyRejected() {
        val bad = listOf(
            Triple("com.icbc", "工商银行", "您的贷款额度已提升至500,000元，年化利率3.2%起，立即借款"),
            Triple("cmb.pb", "招商银行", "您尾号1234的信用卡消费满100元立减10元优惠券已发放，单笔最高88元"),
            Triple("com.chinamworld.main", "建设银行", "【建设银行】您的短信验证码为 883291，交易金额 1200.00 元请妥善保管，切勿泄露"),
            Triple("com.android.bankabc", "农业银行", "您尾号6666账户快捷支付扣款失败，金额 500.00 元，原因：余额不足"),
            Triple("com.chinamworld.bocmbci", "中国银行", "您预约的理财产品已申购成功，金额 10,000.00 元"),
            Triple("com.icbc", "工商银行", "尊敬的客户，您尾号8888账户预授权交易 600.00 元待入账，仅供参考"),
            Triple("cmb.pb", "招商银行", "贵金属积存金价上涨，账户金收益 ¥320.00 点击了解详情"),
            Triple("com.ss.android.article.news", "工商银行消费新闻", "工商银行消费贷款额度政策调整金额 1000 元")
        )
        for ((pkg, t, b) in bad) {
            assertNull("不应识别为银行动账线索：$t / $b", BankNoticeParser.parse(pkg, t, b))
        }
    }

    @Test
    fun ledgerDirectionDefaultsAndIncomeNotMixedIntoExpenseTotals() {
        val old = LedgerEntry(id = "1", date = "2027-01-02", amount = 50.0, category = "餐饮", note = "旧支出")
        assertFalse(old.isIncome)
        assertEquals("expense", old.direction)
        val inc = LedgerEntry(id = "2", date = "2027-01-02", amount = 5000.0, category = "收入", direction = "income")
        assertTrue(inc.isIncome)
        val entries = listOf(old, inc)
        val expenseSum = entries.filter { !it.isIncome }.sumOf { it.amount }
        val incomeSum = entries.filter { it.isIncome }.sumOf { it.amount }
        assertEquals(50.0, expenseSum, 0.001)
        assertEquals(5000.0, incomeSum, 0.001)

        val ts = readSrc("app/src/main/java/com/zhaoxi/app/data/TaskStore.kt")
        assertTrue(ts.contains("put(\"direction\", e.direction)") && ts.contains("o.optString(\"direction\", \"expense\")"))
        val cal = readSrc("app/src/main/java/com/zhaoxi/app/ui/screens/CalendarScreen.kt")
        assertTrue(cal.contains("monthList.filter { !it.isIncome }.sumOf { it.amount }") && cal.contains("monthIncome"))
        val ma = readSrc("app/src/main/java/com/zhaoxi/app/MainActivity.kt")
        assertTrue("原支出记账确认调用契约保持", ma.contains("state.addLedger(dateIso, amt, cat, note = merchant)"))
        assertTrue(ma.contains("state.addLedger(dateIso, amt, \"收入\", note = merchant, direction = \"income\")") && ma.contains("银行月度打款核对提醒"))
        val ls = readSrc("app/src/main/java/com/zhaoxi/app/clue/ZhaoxiNotificationListener.kt")
        assertTrue(ls.contains("BankNoticeParser.parse") && ls.contains("EXTRA_EXP_DIRECTION"))

        // 验证生成的打款核对提醒确实是 REMIND 准点非截止提醒（无手动勾选）
        val norm = ProcessSchedule.normalizeItem(
            com.zhaoxi.app.data.TaskItem(
                id = "b1", title = "银行月度打款核对提醒", type = TaskType.REMIND,
                date = "2027-01-10", time = "09:00", isDeadline = false, remindMinutes = 0
            )
        )
        assertFalse(norm.isDeadline)
        assertEquals(0, norm.remindMinutes)
        assertTrue(norm.isProcessItem)
    }

    @Test
    fun expenseDraftOldPositionalConstructionStillWorks() {
        val d = ExpenseClueParser.ExpenseDraft(28.5, "星巴克", "餐饮", "微信支付", "summary")
        assertEquals("expense", d.direction)
        assertFalse(d.isWeekendPayout)
        assertNull(d.monthlyDay)
        assertEquals("", d.bankName)
    }
}
