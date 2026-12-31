package com.zhaoxi.app.clue

import com.zhaoxi.app.data.TaskItem
import com.zhaoxi.app.parser.SmartParser
import java.time.LocalDate

/**
 * 本地行程线索抽取（纯 Kotlin、可单测；不联网、不上传原文）。
 * 用于用户主动授权的短信扫描与通知栏监听：只挑出「像行程/约会/会议/出行安排」的文本，最终是否载入必须经用户确认。
 */
object ScheduleClue {
    private val TIME_HINT = Regex(
        "(今天|今晚|明天|明晚|后天|大后天|周[一二三四五六日天]|星期[一二三四五六日天]|\\d{1,2}月\\d{1,2}[日号]?|\\d{1,2}:\\d{2}|\\d{1,2}[点时](?:半|\\d+分?)?|下周[一二三四五六日天]?|20\\d{2}[-/.]\\d{1,2}[-/.]\\d{1,2}|(?i:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]*\\s+\\d{1,2})"
    )

    /** 一票否决的营销/活动推广词：命中即不弹行程确认，避免广告活动打扰。 */
    private val AD_BLOCK_HINT = Regex(
        "优惠|折扣|促销|秒杀|限时|开抢|抢购|抢券|领券|满减|立减|红包|福利|拼团|砍价|返利|清仓|特卖|大促|狂欢|礼包|免费领|免费领取|0元|9\\.9|特价|爆款|直播|带货|种草|签到领|加速包|助力|邀请好友|赢大奖|抽奖|返券|好物|推荐买|到手价|券后价|新品首发|会员日|活动来袭|周年庆|店庆|年货节|618|双11|双12|盲盒|礼品|领好礼"
    )

    private val NOISE_HINT = Regex(
        "验证码|校验码|动态码|登录码|取款密码|支付密码|退订回T|回T退订| TD退订|退订|余额变动|消费人民币|扣款成功|还款提醒|账单已出|信用卡账单|营销|中奖"
    )

    /** 车次正则：G/D/C 高铁城际，Z/T/K/Y 普速列车。 */
    private val TRAIN_NO = Regex("(?<![A-Z0-9])[GDCZTKY]\\d{1,5}(?![0-9A-Z])")
    /** 航班号正则（两位航司代码 + 3~4 位数字，如 CA1831 / MU5123 / CZ3101）。 */
    private val FLIGHT_NO = Regex("\\b[A-Z]{2}\\d{3,4}\\b")
    /** 强时间要素：明确日期或具体时刻 HH:mm。 */
    private val CLOCK_TIME = Regex("(?<!\\d)(\\d{1,2}):(\\d{2})(?!\\d)|\\d{1,2}[点时](?:半|\\d+分?)?")

    /**
     * 严格版行程/计划识别：只认「已出票/预订确认的车票航班酒店」与「正式会议/医疗预约」，
     * 不再把「活动、演出、诚邀、讲座」等泛活动词当作行程；广告促销词一票否决。
     */
    /** 统一广告促销与验证码/账单噪声硬拦截（邮件与普通通知都绝不放行此类文本）。 */
    fun isAdOrNoise(rawText: String): Boolean {
        val text = rawText.replace(Regex("\\s+"), " ").trim()
        if (AD_BLOCK_HINT.containsMatchIn(text)) return true
        if (NOISE_HINT.containsMatchIn(text)) {
            val hardTicket = ("已出票" in text || "出票成功" in text) && TRAIN_NO.containsMatchIn(text)
            if (!hardTicket) return true
        }
        // v2.21.1：强广告营销与新闻资讯特征一票否决（含调图/加开列车/首航/早报/快讯/热搜等带车次的假行程）
        if (ClueNoiseFilter.isAdOrNews(text)) return true
        return false
    }

    fun looksLikeScheduleClue(sourceLabel: String, rawText: String): Boolean {
        val text = rawText.replace(Regex("\\s+"), " ").trim()
        if (text.length < 8 || text.length > 2000) return false
        // 纯资讯/新闻/短视频/热榜类 App 的通知推送不作为个人行程线索
        if (ClueNoiseFilter.isBlockedNotificationPackage(sourceLabel)) return false
        if (ClueNoiseFilter.isAdOrNews(text)) return false
        // 营销广告/推广活动一律排除（即使带“明天10点活动”等时间也绝不弹）
        if (AD_BLOCK_HINT.containsMatchIn(text)) return false
        if (NOISE_HINT.containsMatchIn(text)) {
            val hardTicket = ("已出票" in text || "出票成功" in text) && TRAIN_NO.containsMatchIn(text)
            if (!hardTicket) return false
        }
        val hasTime = TIME_HINT.containsMatchIn(text)
        val hasStrongTime = CLOCK_TIME.containsMatchIn(text)
        if (!hasTime) return false
        val lower = text.lowercase()

        // 1) 火车/高铁/动车/车票：必须有具体车次号 + 列车/车次/发车语境（或明确出票凭证 + 车次号）
        val trainContext = listOf("列车", "车次", "高铁", "动车", "火车", "铁路", "车站", "检票", "发车").any { it in text }
        if (TRAIN_NO.containsMatchIn(text) && trainContext && hasStrongTime) return true
        if (("车票" in text || "火车票" in text) && ("已出票" in text || "出票成功" in text || "购票成功" in text || "电子客票" in text || "行程单" in text)) return true

        // 2) 机票/航班：航班号 + 出行语境，或明确机票出票确认
        val flightContext = listOf("航班", "起飞", "登机", "机场", "值机", "机舱", "flight", "boarding").any { it in lower }
        val flightConfirm = listOf("已出票", "出票成功", "购票成功", "登机牌", "值机成功", "电子行程单", "booking confirmation", "booking confirmed", "itinerary").any { it in lower }
        if ((FLIGHT_NO.containsMatchIn(text) || "航班" in text) && (flightContext || flightConfirm) && hasStrongTime) return true

        // 3) 酒店/住宿：明确预订成功/入住确认 + 酒店语境 + 时间
        val hotelCtx = listOf("酒店", "宾馆", "民宿", "旅馆", "hotel").any { it in lower }
        val hotelConfirm = listOf("入住确认", "预订成功", "预订确认", "预定成功", "已确认", "确认单", "预订号", "入住凭证", "booking confirmation", "reservation confirmed").any { it in lower }
        if (hotelCtx && hotelConfirm) return true

        // 4) 正式会议邀请（含会议号/会议室/邀请词，需有明确日期或时刻；排除泛活动推广）
        val formalMeeting = listOf("会议邀请", "日程邀请", "meeting invitation", "meeting request", "calendar invite").any { it in lower }
        if (formalMeeting && hasTime && "活动" !in text) return true
        val meetingWord = listOf("会议", "组会", "例会", "周会", "评审会", "研讨会", "晨会").any { it in text }
        val meetDetail = listOf("召开", "会议室", "会议地点", "会议号", "会议时间", "请准时参加", "准时参加").any { it in text }
        if (meetingWord && meetDetail && hasTime && "活动" !in text) return true

        // 5) 明确医疗/政务预约成功（需要预约结果确认词 + 场所语境，排除“名医活动预约优惠”等推广）
        val bookResult = listOf("预约成功", "挂号成功", "已预约", "预约确认", "复诊提醒").any { it in text }
        val medCtx = listOf("医院", "门诊", "科室", "挂号", "就诊", "体检", "复诊").any { it in text }
        if (bookResult && medCtx && hasStrongTime) return true

        return false
    }

    data class ClueCandidate(
        val sourceLabel: String,
        val rawSummary: String,
        val task: TaskItem
    )

    /** 从一批 (来源标签, 文本) 中抽取候选任务；按 标题+日期+时刻 去重，排除与现有日程高度重复项。 */
    fun extractCandidates(
        items: List<Pair<String, String>>,
        existing: List<TaskItem>,
        today: LocalDate = LocalDate.now()
    ): List<ClueCandidate> {
        val out = ArrayList<ClueCandidate>()
        val seen = HashSet<String>()
        val existingKeys = existing.filter { !it.done }.map { "${it.title.take(8)}|${it.date}|${it.time}" }.toHashSet()

        for ((label, raw) in items) {
            if (!looksLikeScheduleClue(label, raw)) continue
            val clean = raw.replace(Regex("[\\r\\n]+"), " ").replace(Regex("\\s{2,}"), " ").trim().take(160)
            val best = parseBest(clean, today) ?: continue
            val key = "${best.title.take(8)}|${best.date}|${best.time}"
            if (key in seen || key in existingKeys) continue
            seen.add(key)
            out.add(
                ClueCandidate(
                    sourceLabel = label.take(16).ifBlank { "本地消息" },
                    rawSummary = clean.take(90),
                    task = best.copy(
                        source = "clue_local",
                        note = best.note
                    )
                )
            )
            if (out.size >= 20) break
        }
        return out
    }

    /** 来源包名转人类可读标签（区分邮件客户端与普通 App 通知）。 */
    fun sourceLabelFor(pkg: String): String = when (pkg) {
        "com.tencent.androidqqmail" -> "邮件 · QQ邮箱"
        "com.netease.mobimail" -> "邮件 · 网易邮箱大师"
        "com.netease.mail" -> "邮件 · 网易邮箱"
        "com.google.android.gm" -> "邮件 · Gmail"
        "com.microsoft.office.outlook" -> "邮件 · Outlook"
        "com.android.email", "com.samsung.android.email.provider", "com.huawei.email", "com.xiaomi.email" -> "邮件 · 系统邮箱"
        "com.tencent.mm" -> "通知 · 微信"
        "com.tencent.mobileqq" -> "通知 · QQ"
        "com.12306", "com.china.railway.railsre" -> "通知 · 12306"
        else -> if (pkg.contains("mail", true)) "邮件通知" else "App 通知"
    }

    private val EN_MONTHS = mapOf("jan" to 1, "feb" to 2, "mar" to 3, "apr" to 4, "may" to 5, "jun" to 6, "jul" to 7, "aug" to 8, "sep" to 9, "oct" to 10, "nov" to 11, "dec" to 12)

    /** 行程线索类型与进程归一：标题清洗后常丢失「车次/航班」上下文，这里按完整原文兜底为 TRIP 进程。 */
    private fun finalizeClueTask(t: TaskItem, clean: String): TaskItem {
        val trainHit = TRAIN_NO.containsMatchIn(clean) && listOf("列车", "车次", "火车", "高铁", "动车", "车站", "发车", "检票", "铁路", "12306").any { it in clean }
        val flightRe = Regex("""(?<![A-Z])(?:CA|MU|CZ|MF|HU|ZH|3U|KN|SC|GS|TV|HO|FM)\d{3,4}(?![0-9A-Z])""")
        val flightHit = listOf("机票", "登机口", "航班号").any { it in clean } || "航班" in clean ||
            ((flightRe.containsMatchIn(clean)) && ("Flight" in clean || "航空" in clean || "起飞" in clean || clean.contains("Booking", true)))
        val typed = if (trainHit || flightHit) t.copy(type = com.zhaoxi.app.data.TaskType.TRIP) else t
        return com.zhaoxi.app.data.ProcessSchedule.normalizeItem(typed)
    }

    /** 先走 SmartParser，未识别出日期/时间时再用正则兜底中英文日期（如 2026-12-30 / 12月30日 / Dec 30 14:30）。 */
    fun parseBest(raw: String, today: LocalDate = LocalDate.now()): TaskItem? {
        val clean = raw.replace(Regex("""[\r\n]+"""), " ").replace(Regex("""\s{2,}"""), " ").trim().take(180)
        val parsed = runCatching { SmartParser.parse(clean, today, 12) }.getOrDefault(emptyList())
        val best = parsed.firstOrNull { it.explicitDate && it.time != null }
            ?: parsed.firstOrNull { it.explicitDate }
            ?: parsed.firstOrNull { it.time != null && !it.date.isNullOrBlank() }

        var date: LocalDate? = null
        val isoM = Regex("""20(\d{2})[-/.](\d{1,2})[-/.](\d{1,2})""").find(clean)
        val cnM = Regex("""(\d{1,2})月(\d{1,2})[日号]?""").find(clean)
        val enM = Regex("""(?i)\b(Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]*\s+(\d{1,2})""").find(clean)
        when {
            isoM != null -> date = runCatching { LocalDate.of("20${isoM.groupValues[1]}".toInt(), isoM.groupValues[2].toInt(), isoM.groupValues[3].toInt()) }.getOrNull()
            cnM != null -> {
                val m = cnM.groupValues[1].toInt(); val d = cnM.groupValues[2].toInt()
                date = runCatching { LocalDate.of(today.year, m, d).let { if (it.isBefore(today.minusDays(2))) it.plusYears(1) else it } }.getOrNull()
            }
            enM != null -> {
                val m = EN_MONTHS[enM.groupValues[1].lowercase().take(3)]
                if (m != null) date = runCatching { LocalDate.of(today.year, m, enM.groupValues[2].toInt()).let { if (it.isBefore(today.minusDays(2))) it.plusYears(1) else it } }.getOrNull()
            }
        }
        val tm = Regex("""(?<!\d)(\d{1,2}):(\d{2})(?!\d)""").find(clean)
        var timeStr = tm?.let { "${it.groupValues[1].padStart(2, '0')}:${it.groupValues[2]}" }
        if (timeStr != null && clean.contains(Regex("""(?i)\bpm\b|下午|晚上""")) && tm != null && tm.groupValues[1].toInt() < 12) {
            timeStr = "${(tm.groupValues[1].toInt() + 12).toString().padStart(2, '0')}:${tm.groupValues[2]}"
        }

        if (best != null) {
            val bestDateMissing = (best.date == null || best.date.isBlank())
            val useDate = date != null && (bestDateMissing || !best.explicitDate || best.localDate() != date)
            val useTime = timeStr != null && best.time == null
            if (useDate || useTime) {
                return finalizeClueTask(
                    best.copy(
                        time = if (useTime) timeStr else best.time,
                        date = if (useDate) date.toString() else best.date,
                        explicitDate = best.explicitDate || useDate
                    ),
                    clean
                )
            }
            return finalizeClueTask(best, clean)
        }
        if (date == null && timeStr == null) return null
        val niceTitle = clean.replace(Regex("""【[^】]+】"""), "").replace("已出票成功", "").replace("购票成功", "").trim().take(20)
        return finalizeClueTask(
            TaskItem(
                id = com.zhaoxi.app.data.TaskStore.newId("c"),
                title = niceTitle.ifBlank { "行程线索" },
                type = com.zhaoxi.app.data.TaskType.TASK,
                date = (date ?: today).toString(),
                time = timeStr,
                source = "clue_local",
                explicitDate = date != null
            ),
            clean
        )
    }
}
