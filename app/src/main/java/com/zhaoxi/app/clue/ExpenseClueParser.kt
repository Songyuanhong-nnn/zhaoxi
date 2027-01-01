package com.zhaoxi.app.clue

/**
 * 微信 / 支付宝 消费支付通知识别器（纯 Kotlin，JVM 可单测）。
 * 只提取「实际消费支出」：金额、商户、记账分类（严格对应账本 LEDGER_CATS 的 餐饮/交通/学习/日用/娱乐/其他）。
 * 明确排除：收款/退款/红包领取/理财收益/支付有礼营销/消费券广告/新闻，且绝不提取用户姓名学号等个人信息写进备注。
 */
object ExpenseClueParser {
    data class ExpenseDraft(
        val amount: Double,
        val merchant: String,
        val category: String,
        val sourceLabel: String,
        val rawSummary: String = "",
        val direction: String = "expense",
        val isWeekendPayout: Boolean = false,
        val isMonthlyPattern: Boolean = false,
        val monthlyDay: Int? = null,
        val bankName: String = ""
    )

    val CATEGORIES = listOf("餐饮", "交通", "学习", "日用", "娱乐", "其他")

    private val WECHAT_PKG = "com.tencent.mm"
    private val ALIPAY_PKG = "com.eg.android.AlipayGphone"

    fun isExpenseSource(pkg: String): Boolean = pkg == WECHAT_PKG || pkg == ALIPAY_PKG

    private val PROMO_BLOCK = Regex("领红包|支付有礼|收款有礼|提现免费|立减金|消费券|优惠券包|免费提现额度|奖励金|笔笔返|随机立减|满减活动|薅羊毛|邀好友|瓜分.*亿")

    private val NON_EXPENSE = Regex(
        "退款成功|退款到账|已退款|退款已到账|转账到账|已收款|收款成功|收款到账|收款入账|收到.{1,8}转账|转入余额宝|余额宝收益|基金收益|理财收益|红利发放|结息|红包.{0,6}(已领取|领取成功)|领取了.{1,6}红包"
    )

    private val PAY_EVIDENCE = Regex("微信支付|支付凭证|付款成功|支付成功|商户消费|扫码付款|被扫支付|支出|扣款成功|消费|买单|向.{1,16}支付|付给")

    private val AMOUNT_RES = listOf(
        Regex("[¥￥]\\s*(\\d+(?:\\.\\d{1,2})?)"),
        Regex("(?:金额|实付金额|实付|支付金额|付款金额|扣款金额|消费金额|支出金额|支出)\\s*[:：]?\\s*(?:人民币\\s*)?(\\d+(?:\\.\\d{1,2})?)\\s*元?"),
        Regex("(\\d+(?:\\.\\d{1,2})?)\\s*元")
    )

    private val MERCHANT_RES = listOf(
        Regex("(?:收款方|商户全称|商户名称|商户|商家|店铺|收款商户)\\s*[:：]\\s*([^\\s，。,;；\\n]{2,24})"),
        Regex("(?:向|给)\\s*([^\\s，。,;；\\n]{2,20})\\s*(?:支付|付款)"),
        Regex("在\\s*([^\\s，。,;；\\n]{2,20})\\s*(?:消费|付款|买单)")
    )

    fun parse(pkg: String, title: String, text: String, ticker: String = ""): ExpenseDraft? {
        if (!isExpenseSource(pkg)) return null
        val t = (title + " " + text + " " + ticker).replace(Regex("\\s+"), " ").trim()
        if (t.length < 6 || t.length > 2500) return null
        if (PROMO_BLOCK.containsMatchIn(t)) return null
        if (NON_EXPENSE.containsMatchIn(t)) return null
        if (ClueNoiseFilter.isNewsLike(t)) return null
        if (!PAY_EVIDENCE.containsMatchIn(t)) return null

        var amount: Double? = null
        for (re in AMOUNT_RES) {
            val m = re.find(t) ?: continue
            val v = m.groupValues[1].toDoubleOrNull()
            if (v != null && v >= 0.01 && v <= 100_000.0) { amount = v; break }
        }
        val amt = amount ?: return null

        var merchant = ""
        for (re in MERCHANT_RES) {
            val m = re.find(t) ?: continue
            val raw = m.groupValues[1].trim().trim('「', '」', '"', '\'', '【', '】')
            if (raw.isNotBlank() && raw.toDoubleOrNull() == null && raw !in listOf("微信", "支付宝", "商户", "本人", "成功")) {
                merchant = raw.take(16)
                break
            }
        }
        val src = if (pkg == WECHAT_PKG) "微信支付" else "支付宝"
        if (merchant.isBlank()) merchant = src + "消费"
        val cat = categoryOf(merchant + " " + t)
        val summary = "${merchant} · ¥%.2f".format(amt).take(60)
        return ExpenseDraft(amt, merchant, cat, src, summary)
    }

    fun categoryOf(text: String): String = when {
        Regex("餐饮|饭|面|粉|奶茶|咖啡|外卖|肯德基|麦当劳|汉堡|食堂|火锅|烧烤|小吃|早点|早餐|午餐|晚餐|美团|饿了么|星巴克|瑞幸|必胜客|茶姬|茶饮").containsMatchIn(text) -> "餐饮"
        Regex("地铁|公交|打车|滴滴|出租|网约车|高铁|火车|12306|机票|航班|加油|停车|高速|ETC|单车|哈啰|航旅|铁路|客运|船票").containsMatchIn(text) -> "交通"
        Regex("图书|书店|文具|课程|学费|教材|资料|打印|复印|知网|教务|考试报名|学习用品").containsMatchIn(text) -> "学习"
        Regex("电影|影院|演出|KTV|游戏|剧本杀|密室|游乐|景区|门票|视频会员|音乐会员|爱奇艺|优酷|哔哩|Steam|唱吧|桌游").containsMatchIn(text) -> "娱乐"
        Regex("超市|便利|全家|罗森|7-?11|京东|淘宝|天猫|拼多多|商超|日用|纸巾|洗发|洗衣|水果|生鲜|蔬菜|百货|药房|药店|永辉|盒马|华润万家|大润发").containsMatchIn(text) -> "日用"
        else -> "其他"
    }
}
