package com.zhaoxi.app.clue

import java.time.DayOfWeek
import java.time.LocalDate

/**
 * 各大银行 App 动账通知弹窗识别器（纯 Kotlin，JVM 可单测）。
 * 覆盖主流银行 App 通知包名与标题含银行名的通用银行弹窗（不读取任何用户真实姓名或完整卡号，卡号只取尾号后也不再写入备注）。
 * 收支方向严格区分：支出（消费/快捷扣款/转出/还款）与入账（工资代发/打款/转入/转账入账，含周末打款与每月固定打款）。
 * 广告营销（贷款额度/理财推广/立减优惠/积分兑换）、纯验证码、预约/预授权/失败冲正一律一票否决。
 */
object BankNoticeParser {
    const val DIR_EXPENSE = "expense"
    const val DIR_INCOME = "income"

    data class BankDraft(
        val amount: Double,
        val counterparty: String,
        val direction: String,
        val category: String,
        val bankName: String,
        val isWeekendPayout: Boolean = false,
        val isMonthlyPattern: Boolean = false,
        val monthlyDay: Int? = null,
        val sourceLabel: String = bankName
    )

    /** 主流银行官方 App 包名 → 展示名称（均为公开服务提供方名称，不含任何个人信息）。 */
    val BANK_PACKAGES: Map<String, String> = mapOf(
        "com.icbc" to "工商银行",
        "com.icbc.elife" to "工商银行",
        "com.chinamworld.main" to "建设银行",
        "com.android.bankabc" to "农业银行",
        "com.chinamworld.bocmbci" to "中国银行",
        "com.bankcomm.BankComm" to "交通银行",
        "com.yitong.mbank.psbc" to "邮储银行",
        "cmb.pb" to "招商银行",
        "com.cmbc.cc" to "民生银行",
        "cn.com.cmbc.newmbank" to "民生银行",
        "com.cib.cibmb" to "兴业银行",
        "com.spdbccc.app" to "浦发银行",
        "com.spdbank.mobilebank" to "浦发银行",
        "com.citicbank.mobilebank" to "中信银行",
        "com.cebbank.mobile.cemb" to "光大银行",
        "com.pingan.paces.ccms" to "平安银行",
        "com.hxb.mobileclient" to "华夏银行",
        "com.cgbchina.xpt" to "广发银行",
        "com.czbank.mbank" to "浙商银行",
        "com.bankofbeijing.mobilebanking" to "北京银行",
        "cn.com.shbank.mbank" to "上海银行",
        "com.jsbchina.bankapp" to "江苏银行",
        "com.nbcb.mobile" to "宁波银行",
        "com.njcb.bankapp" to "南京银行",
        "com.hccb.mbank" to "杭州银行",
        "com.hsbank.mbank" to "徽商银行",
        "com.qdccb.bankapp" to "青岛银行",
        "com.xib.xibank" to "厦门国际银行",
        "com.citicsf.mobilebank" to "村镇农商银行"
    )

    /** 标题/来源里的银行名称模式（用于非白名单包名的城商行/农商行 App 或聚合通知栏来源）。 */
    private val BANK_NAME_IN_TITLE_RE = Regex("([\\u4e00-\\u9fa5]{2,10}(?:农商银行|农商行|商业银行|银行))")

    private val MARKETING_BLOCK = Regex(
        "贷款额度|测.*额度|授信额度|额度已.*调整|预授信|利率优惠|年化利率|日利率|理财产品|基金净值|基金收益|代销基金|股票|贵金属|积存金|积存金|黄金.*涨|信用卡申请|办卡有礼|秒批|免息分期活动|刷卡金|返现活动|立减金|优惠券|满\\d+减|领红包|抽大奖|抽奖|积分兑换|积分到期|会员日|专属礼遇|尊享权益|加息券|理财券|体验金|工资理财计划|朝朝宝.*活动"
    )

    private val OTP_BLOCK = Regex("验证码|校验码|动态密码|短信密码|登录密码|支付密码已|挂失成功|解挂|证件有效期|安全证书|预留手机号.*变更")

    private val NON_FINAL_TX = Regex("交易失败|扣款失败|支付失败|已撤销|交易取消|冲正|预授权(?!完成)|预约.*成功|预约购买|待入账|处理中.*未扣款|余额不足|已超过.*限额.*未")

    /** 强支出动作证据（对本账户而言资金流出）。 */
    private val EXPENSE_EVIDENCE = Regex("支出|消费|扣款|扣费|转出|汇出|划款|快捷支付|网上支付|手机支付|银联.*支付|POS.*消费|消费交易|代扣|自动还款|还款扣款|贷款扣款|还贷扣款|保费扣款|电费代扣|水费代扣|燃气费代扣|缴存扣款")

    /** 强入账动作证据（对本账户而言资金流入）。 */
    private val INCOME_EVIDENCE = Regex("工资|代发工资|薪资|薪水|奖金入账|打款|入账|收入|存入|转入|到账|汇入|汇划|报销款|补贴.*发放|津贴.*发放|转账存入|款项已转")

    private val PERIODIC_HINT = Regex("工资|代发工资|月薪|薪资|年终奖|每月|按月|月度|月供|房贷|车贷|贷款本息|还贷|房租|租金|定投|定期扣款|固定扣款|保险续费|保费.*代扣")

    private val AMOUNT_LABEL_RE = Regex(
        "(?:交易金额|消费金额|扣款金额|支出金额|支出|收入金额|收入|入账金额|转入金额|转出金额|汇款金额|金额|实付金额|扣款|转账金额)\\s*[:：]?\\s*(?:人民币|RMB|CNY)?\\s*[¥￥]?\\s*([0-9]{1,3}(?:,[0-9]{3})+(?:\\.[0-9]{1,2})?|[0-9]+(?:\\.[0-9]{1,2})?)\\s*元?"
    )
    private val AMOUNT_CURRENCY_RE = Regex("(?:人民币|RMB|CNY)\\s*([0-9]{1,3}(?:,[0-9]{3})+(?:\\.[0-9]{1,2})?|[0-9]+(?:\\.[0-9]{1,2})?)|[¥￥]\\s*([0-9]{1,3}(?:,[0-9]{3})+(?:\\.[0-9]{1,2})?|[0-9]+(?:\\.[0-9]{1,2})?)|([0-9]{1,3}(?:,[0-9]{3})+(?:\\.[0-9]{1,2})?)\\s*元")

    private val COUNTERPARTY_RES = listOf(
        Regex("(?:对方户名|收款人名称|付款人名称|商户名称|交易商户|收款商户|收款方|商户|对方名称|交易对手|付款人|收款人|户名)\\s*[:：]\\s*([^\\s，。,;；\\n]{2,24})"),
        Regex("(?:向|给)\\s*([^\\s，。,;；\\n]{2,20})\\s*(?:转账|汇款|支付|转出|转入)"),
        Regex("摘要\\s*[:：]\\s*([^\\s，。,;；\\n]{2,20})"),
        Regex("用途\\s*[:：]\\s*([^\\s，。,;；\\n]{2,20})")
    )

    private val MONTH_DAY_RE = Regex("每月\\s*(\\d{1,2})\\s*[日号]")

    fun isSmsPackage(pkg: String): Boolean {
        val p = pkg.trim().lowercase(java.util.Locale.US)
        return p in setOf("com.android.mms", "com.google.android.apps.messaging", "com.samsung.android.messaging", "com.miui.mms", "com.huawei.message", "com.coloros.mms", "com.oplus.mms", "com.bbk.messaging", "com.vivo.mms", "com.meizu.mms") || p.endsWith(".mms")
    }

    private val BANK_SMS_SHORT_RE = Regex("^955(88|33|99|55|68|59|61|28|27|95|66|80|11|07|56)$")

    fun bankNameForPackage(pkg: String, title: String = "", text: String = ""): String? {
        BANK_PACKAGES[pkg]?.let { return it }
        if (isSmsPackage(pkg)) {
            val bodyHead = text.take(40)
            BANK_NAME_IN_TITLE_RE.find(bodyHead)?.let { m ->
                if (!m.groupValues[1].contains("非银行") && m.groupValues[1].length >= 4) return m.groupValues[1]
            }
            if (BANK_SMS_SHORT_RE.matches(title.trim())) return "银行短信"
        }
        val probe = (title + " " + text).take(80)
        val m = BANK_NAME_IN_TITLE_RE.find(probe) ?: return null
        val raw = m.groupValues[1]
        // 排除「非银行」类诱导短语（确保是正经银行名称）
        if (raw.contains("非银行") || raw.length < 4) return null
        return raw
    }

    fun isBankSource(pkg: String, title: String = "", text: String = ""): Boolean {
        if (BANK_PACKAGES.containsKey(pkg)) return true
        if (isSmsPackage(pkg)) {
            val probe = (title + " " + text.take(40))
            if (BANK_NAME_IN_TITLE_RE.containsMatchIn(probe)) return true
            return BANK_SMS_SHORT_RE.matches(title.trim()) && text.contains("银行")
        }
        // 非已知包名只在标题里明确出现银行名时才允许（普通 com.android.mms 标题「扣款」无银行名不认）
        val m = BANK_NAME_IN_TITLE_RE.find(title) ?: return false
        return m.groupValues[1].length >= 4 && !title.contains("非银行")
    }

    /** 从文本解析金额，跳过「余额 / 可用余额 / 账户余额」字段，避免把余额当交易额。 */
    fun parseTransactionAmount(t: String): Double? {
        val clean = t.replace(Regex("\\s+"), " ")
        val candidates = ArrayList<Double>()
        for (m in AMOUNT_LABEL_RE.findAll(clean)) {
            val label = m.value
            if (Regex("余额").containsMatchIn(label)) continue
            val v = m.groupValues[1].replace(",", "").toDoubleOrNull()
            if (v != null && v in 0.01..5_000_000.0) candidates.add(v)
        }
        if (candidates.isNotEmpty()) return candidates.first()
        // 去除「余额 12,345.67 元」片段后找货币/元金额，避免先抓到余额
        val noBalance = clean.replace(Regex("(?:账户余额|可用余额|当前余额|活期余额|余额)\\s*[:：]?\\s*(?:人民币|RMB|CNY)?\\s*[¥￥]?\\s*[0-9.,]+\\s*元?"), " ")
        for (m in AMOUNT_CURRENCY_RE.findAll(noBalance)) {
            val raw = listOf(m.groupValues[1], m.groupValues[2], m.groupValues[3]).firstOrNull { it.isNotBlank() } ?: continue
            val v = raw.replace(",", "").toDoubleOrNull()
            if (v != null && v in 0.01..5_000_000.0) return v
        }
        return null
    }

    private fun cleanCounterparty(raw: String): String {
        val s = raw.trim().trim('「', '」', '"', '\'', '【', '】')
            .replace(Regex("(?:卡号|账号|尾号)\\s*[*\\dXx]{4,}.*"), "")
            .replace(Regex("[*•]{2,}\\d+"), "")
            .trim()
        if (s.isBlank() || s.toDoubleOrNull() != null || s.length < 2) return ""
        // 排除纯金额/日期/通用词
        if (s in listOf("本人", "账户", "本行", "我行", "银行", "对方", "成功", "人民币")) return ""
        return s.take(20)
    }

    private fun extractCounterparty(t: String, direction: String): String {
        for (re in COUNTERPARTY_RES) {
            val m = re.find(t) ?: continue
            val v = cleanCounterparty(m.groupValues[1])
            if (v.isNotBlank()) return v
        }
        return when {
            Regex("工资|代发工资|月薪|薪资").containsMatchIn(t) -> "工资代发"
            Regex("房贷|车贷|贷款").containsMatchIn(t) && direction == DIR_EXPENSE -> "贷款还款"
            direction == DIR_INCOME -> "银行打款入账"
            Regex("还款").containsMatchIn(t) -> "还款支出"
            else -> "银行快捷消费/扣款"
        }
    }

    fun parse(pkg: String, title: String, text: String, ticker: String = "", nowDate: LocalDate = LocalDate.now()): BankDraft? {
        if (!isBankSource(pkg, title, text)) return null
        val bank = bankNameForPackage(pkg, title, text) ?: return null
        val t = (title + " " + text + " " + ticker).replace(Regex("\\s+"), " ").trim()
        if (t.length < 8 || t.length > 3000) return null

        // 一票否决：广告营销、验证码、非终态失败/预约
        if (MARKETING_BLOCK.containsMatchIn(t)) return null
        if (OTP_BLOCK.containsMatchIn(t)) return null
        if (NON_FINAL_TX.containsMatchIn(t)) return null
        if (ClueNoiseFilter.isNewsLike(t)) return null

        val isIncome = INCOME_EVIDENCE.containsMatchIn(t)
        val isExpense = EXPENSE_EVIDENCE.containsMatchIn(t)
        if (!isIncome && !isExpense) return null
        // 双向词同时出现时，看更明确的优先词：代发工资/工资入账/转入/入账 优先判收入，支出/消费/扣款优先判支出
        val direction = when {
            Regex("工资|代发工资|薪资|入账|收入金额|已入账").containsMatchIn(t) -> DIR_INCOME
            Regex("支出金额|消费金额|扣款|支出|消费").containsMatchIn(t) && !Regex("转入|汇入|存入").containsMatchIn(t) -> DIR_EXPENSE
            isIncome && !isExpense -> DIR_INCOME
            isExpense && !isIncome -> DIR_EXPENSE
            isIncome && Regex("转入|汇入|存入").containsMatchIn(t) -> DIR_INCOME
            else -> DIR_EXPENSE
        }

        val amount = parseTransactionAmount(t) ?: return null
        val counterparty = extractCounterparty(t, direction)
        val category = if (direction == DIR_INCOME) "收入" else ExpenseClueParser.categoryOf(counterparty + " " + t)

        val dayOfWeek = nowDate.dayOfWeek
        val isWeekend = direction == DIR_INCOME && (dayOfWeek == DayOfWeek.SATURDAY || dayOfWeek == DayOfWeek.SUNDAY || Regex("周末打款|周末发放|节假日顺延").containsMatchIn(t))

        val monthlyPattern = PERIODIC_HINT.containsMatchIn(counterparty + " " + title + " " + text)
        val explicitDay = MONTH_DAY_RE.find(t)?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it in 1..31 }
        val monthlyDay = if (monthlyPattern) (explicitDay ?: nowDate.dayOfMonth) else explicitDay

        return BankDraft(
            amount = Math.round(amount * 100) / 100.0,
            counterparty = counterparty.take(20),
            direction = direction,
            category = category,
            bankName = bank,
            isWeekendPayout = isWeekend,
            isMonthlyPattern = monthlyPattern,
            monthlyDay = monthlyDay,
            sourceLabel = bank
        )
    }

    fun toExpenseDraft(b: BankDraft): ExpenseClueParser.ExpenseDraft = ExpenseClueParser.ExpenseDraft(
        amount = b.amount,
        merchant = b.counterparty,
        category = b.category,
        sourceLabel = b.sourceLabel,
        rawSummary = "${b.bankName} · ${if (b.direction == DIR_INCOME) "入账" else "支出"} ¥%.2f".format(b.amount),
        direction = b.direction,
        isWeekendPayout = b.isWeekendPayout,
        isMonthlyPattern = b.isMonthlyPattern,
        monthlyDay = b.monthlyDay,
        bankName = b.bankName
    )

    /** 下一次月度打款提醒日期：优先取当月 day（夹取月末天数），若已过今天或当天则顺延到下月同日（月末自动夹取到月末最后一天）。 */
    fun nextMonthlyDate(today: LocalDate, day: Int): LocalDate {
        val d = day.coerceIn(1, 31)
        fun clamped(base: LocalDate): LocalDate = base.withDayOfMonth(minOf(d, base.lengthOfMonth()))
        val thisMonth = clamped(today)
        return if (thisMonth.isAfter(today)) thisMonth else clamped(today.plusMonths(1))
    }

    fun nextMonthlyDateIso(today: LocalDate, day: Int): String = nextMonthlyDate(today, day).toString()
}
