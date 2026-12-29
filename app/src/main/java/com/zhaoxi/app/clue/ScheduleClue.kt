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

    private val EVENT_HINT = listOf(
        "会议", "组会", "例会", "开会", "上课", "课程", "考试", "测验", "答辩", "面试", "报到",
        "航班", "起飞", "登机", "高铁", "动车", "火车", "车次", "列车", "车票", "机票", "乘车",
        "出发", "出行", "行程", "酒店", "入住", "预约", "挂号", "体检", "复诊", "就诊", "门诊",
        "聚餐", "饭局", "约饭", "电影", "演出", "音乐会", "比赛", "活动", "聚会", "讲座", "培训",
        "会议号", "腾讯会议", "钉钉会议", "飞书会议", "邀请你参加", "诚邀", "请准时", "请按时", "请携带",
        "出票成功", "订票成功", "购票成功", "已出票", "电子客票", "行程单", "登机牌", "值机", "登机口",
        "入住确认", "预订成功", "预定成功", "预订确认", "酒店确认单", "会议邀请", "日程邀请", "上课通知",
        "挂号成功", "预约成功", "改签成功", "列车运行", "参团通知", "行程确认",
        "itinerary", "booking confirmation", "booking confirmed", "flight", "check-in", "boarding pass",
        "meeting invitation", "meeting request", "calendar invite", "reservation", "ticket confirmation"
    )

    private val NOISE_HINT = Regex(
        "验证码|校验码|动态码|登录码|取款密码|支付密码|退订回T|回T退订| TD退订|余额变动|消费人民币|扣款成功|还款提醒|账单已出|信用卡账单|营销|中奖|免费领取|点击领取"
    )

    fun looksLikeScheduleClue(sourceLabel: String, rawText: String): Boolean {
        val text = rawText.replace(Regex("\\s+"), " ").trim()
        if (text.length < 8 || text.length > 2000) return false
        if (NOISE_HINT.containsMatchIn(text)) {
            // 若同时有明确行程要素（车次/航班/会议）则保留，否则排除营销与验证码
            val strongTravel = listOf("航班", "车次", "车次号", "列车", "高铁", "会议号", "登机口").any { text.contains(it) }
            if (!strongTravel) return false
        }
        val hasTime = TIME_HINT.containsMatchIn(text)
        val lower = text.lowercase()
        val hasEvent = EVENT_HINT.any { text.contains(it) || lower.contains(it.lowercase()) }
        return hasTime && hasEvent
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
                return best.copy(
                    time = if (useTime) timeStr else best.time,
                    date = if (useDate) date.toString() else best.date,
                    explicitDate = best.explicitDate || useDate
                )
            }
            return best
        }
        if (date == null && timeStr == null) return null
        val niceTitle = clean.replace(Regex("""【[^】]+】"""), "").replace("已出票成功", "").replace("购票成功", "").trim().take(20)
        return TaskItem(
            id = com.zhaoxi.app.data.TaskStore.newId("c"),
            title = niceTitle.ifBlank { "行程线索" },
            type = com.zhaoxi.app.data.TaskType.TASK,
            date = (date ?: today).toString(),
            time = timeStr,
            source = "clue_local",
            explicitDate = date != null
        )
    }
}
