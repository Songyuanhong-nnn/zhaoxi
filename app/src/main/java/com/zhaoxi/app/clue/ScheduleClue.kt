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
        "(今天|今晚|明天|明晚|后天|大后天|周[一二三四五六日天]|星期[一二三四五六日天]|\\d{1,2}月\\d{1,2}[日号]|\\d{1,2}:\\d{2}|\\d{1,2}[点时](?:半|\\d+分?)?|下周[一二三四五六日天]?)"
    )

    private val EVENT_HINT = listOf(
        "会议", "组会", "例会", "开会", "上课", "课程", "考试", "测验", "答辩", "面试", "报到",
        "航班", "起飞", "登机", "高铁", "动车", "火车", "车次", "列车", "车票", "机票", "乘车",
        "出发", "出行", "行程", "酒店", "入住", "预约", "挂号", "体检", "复诊", "就诊", "门诊",
        "聚餐", "饭局", "约饭", "电影", "演出", "音乐会", "比赛", "活动", "聚会", "讲座", "培训",
        "会议号", "腾讯会议", "钉钉会议", "飞书会议", "邀请你参加", "诚邀", "请准时", "请按时", "请携带"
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
        val hasEvent = EVENT_HINT.any { text.contains(it) }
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
            val parsed = runCatching { SmartParser.parse(clean, today, 12) }.getOrDefault(emptyList())
            val best = parsed.firstOrNull { it.explicitDate || it.time != null } ?: parsed.firstOrNull() ?: continue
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
}
