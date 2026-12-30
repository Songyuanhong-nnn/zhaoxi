package com.zhaoxi.app.clue

/**
 * 行程线索「广告 & 新闻弹窗」强过滤器（纯 Kotlin，JVM 可单测）。
 * 解决两类典型误报：
 * 1. 广告弹窗带「明天 10:00」「会议室」「航班号样式字母数字」也弹行程确认；
 * 2. 新闻客户端或群/公众号/邮件转发的新闻（「调图加开 Gxxxx 次列车」「航班 MUxxxx 明日首航」「早报复盘」）被当成个人车票/行程。
 *
 * 注意：只拦截非个人化噪声；有明确个人出票/预订/挂号/会议邀请凭证的文本不会被误杀（包名黑名单仅用于通知来源 App 拦截，不用于短信发信号码一刀切，避免 106 通知通道误伤 12306/航司短信）。
 */
object ClueNoiseFilter {
    /** 资讯/新闻/热榜/短视频/内容社区/资讯浏览器类 App 包名：这类 App 的推送不做行程线索。 */
    private val BLOCKED_NOTIFY_PACKAGES = setOf(
        "com.ss.android.article.news", "com.ss.android.article.lite", "com.ss.android.article.hd",
        "com.tencent.news", "com.tencent.news.lite", "com.netease.newsreader.activity",
        "com.sina.news", "com.sina.weibo", "com.sohu.newsclient", "com.ifeng.news2",
        "com.wondertek.paper", "com.cctv.news", "com.xinhua.news", "com.peopledaily.news",
        "com.guancha.app", "com.guancha.sy", "com.jiemian.news", "com.caixin",
        "com.thirtysixkr.news", "com.lanjinger.news", "com.huxiu", "com.tmtpost",
        "com.zhihu.android", "com.xingin.xhs", "com.ss.android.ugc.aweme", "com.ss.android.ugc.aweme.lite",
        "com.smile.gifmaker", "com.kuaishou.nebula", "tv.danmaku.bili", "com.bilibili.app",
        "com.UCMobile", "com.quark.browser", "com.tencent.mtt", "com.sogou.browser",
        "com.ss.android.auto", "com.autohome.main", "com.bitauto.yiche", "com.dongqiudi.news",
        "com.hupu.games", "com.oupeng.browser", "mobi.sohu.browser"
    )

    private val NEWS_TITLE_HINT = Regex(
        "早报|晚报|晨报|午报|日报|新闻|要闻|头条|热搜|快讯|突发|重磅|刚刚|速看|资讯|热点|网传|通报|辟谣|" +
        "记者获悉|记者了解到|据悉|报道称|本报讯|原标题|责任编辑|阅读全文|查看全文|点击阅读|阅读原文|" +
        "首航|首飞|调图|运行图调整|加开列车|正式通车|全线贯通|开通运营|首趟列车|" +
        "开售倒计时|预售开启|定档|上映倒计时|点映开启|票房|收官|开播|新剧|综艺定档|追剧|" +
        "收盘价|涨停|跌停|大盘|股市|股指|A股|港股|美股|债市|汇率走势|油价调整|金价突破|纪念币预约公告|" +
        "局势|战事|冲突升级|停火|关税|制裁|选举|峰会闭幕|公报发布|首发仪式|试运行|新线开通|列车运行图|动车组试运行|专家解读|评论文章|深度分析|盘点|" +
        "(?i:breaking news|top stories|daily brief|morning brief|newsletter|live updates)"
    )

    /** 强个人出票/订单/预约凭证：命中才允许在含「新闻标题敏感词」时做有限豁免（例如正文引用一句政策仍带个人车票？不，含新闻词直接拦截更稳，凭证只豁免软促销词）。 */
    private val STRONG_PERSONAL_PROOF = Regex(
        "已出票|出票成功|购票成功|电子客票|乘车人|旅客姓名|取票号|登机牌|值机成功|值机柜台|乘机人|" +
        "入住人|入住凭证|预订号|酒店确认号|挂号成功|就诊人|预约成功|订单已支付|出票通知|电子行程单|" +
        "booking confirmation|booking confirmed|reservation confirmed|passenger name"
    )

    private val AD_KEYWORDS = listOf(
        "优惠", "折扣", "促销", "秒杀", "限时抢", "限时优惠", "开抢", "抢购", "抢券", "领券", "大额券", "神券", "无门槛", "满减", "立减", "直降",
        "立省", "省￥", "省¥", "低至", "折起", "半价", "买一送一", "第2件", "第二件半价", "到手价", "券后", "清仓", "特卖", "特价", "特惠",
        "大促", "狂欢", "红包", "福利", "拼团", "砍价", "返利", "返现", "礼包", "免费领", "免费领取", "0元领", "0元购", "1元购", "1元秒",
        "9.9", "19.9", "29.9", "好物", "推荐买", "新品首发", "爆款", "种草", "带货", "直播间", "直播带货", "签到领", "助力领", "邀请好友得",
        "赢大奖", "抽奖", "中奖", "返券", "会员日", "活动来袭", "周年庆", "店庆", "年货节", "618", "双11", "双12", "双十一", "双十二", "盲盒",
        "礼品", "领好礼", "国补", "政府补贴", "以旧换新", "免息分期", "分期免息", "点击领取", "立即领取", "去领取", "立即抢", "马上抢", "点击抢",
        "去抢购", "立即购买", "点击购买", "马上下单", "下单立减", "仅剩最后", "库存告急", "仅限今日", "随时结束", "扫码领", "加微信领",
        "额度提升", "提额", "备用金", "信用贷", "借款额度", "贷款额度", "授信额度", "日利率", "年化利率", "免抵押", "极速放款", "秒到账",
        "开户领", "理财收益", "稳赚", "荐股", "牛股", "涨停票", "重疾险", "百万医疗险", "车险报价", "车险续保优惠", "退保", "0元体验课",
        "免费试听", "训练营招生", "名师大招", "保过班", "内部名额", "最后3个名额"
    )

    private val UNSUBSCRIBE_RE = Regex(
        "(?i)(退订|回\\s*T\\b|回T退订|回复TD|回TD|TD退订|T退订|退订回T|退订请回|拒收请回|拒收请回复|退订请回复|回N退|回R退订|unsubscribe)"
    )

    private val STRONG_AD_MARKER = Regex("(^|\\s|【|\\[)(广告|推广|赞助|商业推广|广告推广)(\\s|】|\\]|$)")

    private val NEWS_DIGEST_RULE_HINT = Regex(
        "「新闻」|《.+报》|【.{1,6}(早报|晚报|快讯|头条|新闻|晨报)】|新闻早报|每日早报|今日要闻|每日新闻|一周新闻|新闻早餐"
    )

    /** 通知来源包名是否属于纯资讯/内容社区/新闻 App（只对通知弹窗生效，不误杀邮箱里的 12306 邮件）。 */
    fun isBlockedNotificationPackage(pkg: String): Boolean {
        val p = pkg.trim().lowercase()
        if (p.isBlank()) return false
        if (BLOCKED_NOTIFY_PACKAGES.any { it.lowercase() == p }) return true
        // 常见新闻资讯衍生包（lite / express / hd 后缀同源）
        return p.startsWith("com.ss.android.article.") || p.startsWith("com.netease.newsreader")
    }

    /** 是否有强个人行程凭证（用于豁免文案底部附带的「优惠券不退」等边缘促销词，但不豁免广告/新闻标题）。 */
    fun hasStrongPersonalProof(text: String): Boolean = STRONG_PERSONAL_PROOF.containsMatchIn(text)

    /** 广告营销判定：命中营销词或退订标识即拦截；仅对带强个人凭证的正文豁免「优惠券/红包/福利」等附带说明。 */
    fun isAdvertisement(text: String): Boolean {
        val t = text.replace(Regex("\\s+"), " ").trim()
        if (t.isEmpty()) return false
        if (UNSUBSCRIBE_RE.containsMatchIn(t)) return true
        if (STRONG_AD_MARKER.containsMatchIn(t)) return true
        val strongProof = hasStrongPersonalProof(t)
        val softAllowWhenTicket = setOf("优惠", "福利", "红包", "礼品", "会员日", "9.9")
        for (kw in AD_KEYWORDS) {
            if (t.contains(kw)) {
                if (strongProof && kw in softAllowWhenTicket) continue
                return true
            }
        }
        // 正则补充「满xxx减」「领xxx元券」「限时xxx折」
        if (Regex("满\\s*\\d+\\s*减\\s*\\d+|领\\s*\\d+\\s*元.{0,3}券|\\d+\\.?\\d*\\s*折起|限时.{0,6}折扣").containsMatchIn(t)) {
            if (!strongProof) return true
        }
        return false
    }

    /** 新闻/资讯判定：标题或正文特征命中即视为新闻（即使里面写了 G 字头车次、航班号、几点几分，也不是你的车票）。 */
    fun isNewsLike(text: String): Boolean {
        val t = text.replace(Regex("\\s+"), " ").trim()
        if (t.isEmpty()) return false
        if (NEWS_DIGEST_RULE_HINT.containsMatchIn(t)) return true
        // 「新闻/早报/快讯/热搜/头条/记者获悉/据悉/首航/调图」等强新闻特征：个人票据正文不会出现，直接拦截
        return NEWS_TITLE_HINT.containsMatchIn(t)
    }

    fun isAdOrNews(text: String): Boolean = isAdvertisement(text) || isNewsLike(text)
}
