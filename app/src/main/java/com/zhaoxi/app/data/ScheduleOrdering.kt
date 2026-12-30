package com.zhaoxi.app.data

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * v2.14：统一的日程列表排序与旧任务识别（今日页、日历页共用同一规则，保证前后逻辑一致）。
 * 规则（用户明确要求）：未完成优先向上排，时间近的优先向上排。
 *  0 = 接下来要做的有具体时刻任务（开始时间离现在最近的排最前）；
 *  1 = 今天已过时刻但还没完成的任务（刚错过、离现在越近的越靠前）；
 *  2 = 无具体时刻的全天事项（重要星标在前，其余按日期）；
 *  3 = 过去日期的未完成事项（仅历史/日历过去日可见）；
 *  4 = 已完成事项（一律沉底，按时间正序）。
 */
object ScheduleOrdering {
    fun startDateTime(t: TaskItem): LocalDateTime? {
        val d = runCatching { LocalDate.parse(t.date.take(10)) }.getOrNull() ?: return null
        val ts = t.time?.take(5)?.let { runCatching { LocalTime.parse(it) }.getOrNull() } ?: return null
        return LocalDateTime.of(d, ts)
    }

    fun groupOf(t: TaskItem, now: LocalDateTime): Int {
        if (t.done) return 4
        val s = startDateTime(t) ?: return 2
        if (s.toLocalDate().isBefore(now.toLocalDate())) return 3
        return if (!s.isBefore(now)) 0 else 1
    }

    private fun epochMs(dt: LocalDateTime): Long = dt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    fun sortAgenda(tasks: List<TaskItem>, now: LocalDateTime = LocalDateTime.now()): List<TaskItem> =
        tasks.sortedWith(
            compareBy<TaskItem>(
                { groupOf(it, now) },
                { t ->
                    when (groupOf(t, now)) {
                        0 -> epochMs(startDateTime(t)!!)
                        1 -> -epochMs(startDateTime(t)!!)
                        2 -> runCatching { LocalDate.parse(t.date.take(10)).toEpochDay() }.getOrDefault(0L)
                        3 -> epochMs(startDateTime(t) ?: LocalDate.parse(t.date.take(10)).atStartOfDay())
                        else -> startDateTime(t)?.let { epochMs(it) } ?: Long.MAX_VALUE
                    }
                },
                { if (it.important) 0 else 1 },
                { it.createdAt },
                { it.id }
            )
        )

    /** 只统计近 N 天内的逾期未完成（避免很久以前的老旧任务一直顶着大红数字吓人）。 */
    fun overdueWithinDays(tasks: List<TaskItem>, now: LocalDateTime = LocalDateTime.now(), days: Long = 7): Int {
        val startDay = now.toLocalDate().minusDays(days)
        return tasks.count { t ->
            if (t.done) return@count false
            val s = startDateTime(t) ?: return@count false
            s.isBefore(now) && !s.toLocalDate().isBefore(startDay)
        }
    }

    /** 供用户确认清理的旧任务：早于今天的未完成旧任务（排除刚过去的今天）。 */
    fun stalePendingTasks(tasks: List<TaskItem>, today: LocalDate = LocalDate.now()): List<TaskItem> =
        tasks.filter { !it.done && it.localDate().isBefore(today) }.sortedBy { it.date }

    /** 纯逻辑：剪贴板里是否像「AI 助手整理出的日程 / 待办」文本，避免把普通聊天或网址也提示导入。 */
    fun looksLikeScheduleText(raw: String): Boolean {
        val s = raw.trim()
        if (s.contains("方便我直接导入日程") || s.startsWith("请根据你记忆里我的")) return false
        if (s.length !in 6..1800 || s.startsWith("http://") || s.startsWith("https://") && !s.contains('\n')) return false
        if (!s.any { it in '\u4e00'..'\u9fff' }) return false
        val hasDateOrTime = Regex("""(今天|明天|后天|下周|周[一二三四五六日天]|星期[一二三四五六日天]|\d{1,2}\s*[月/-]\s*\d{1,2}|\d{1,2}\s*[:：点]\s*\d{0,2}|早上|上午|下午|晚上|中午|今晚|明晚)""").containsMatchIn(s)
        val hasAction = Regex("""(作业|考试|组会|开会|会议|提交|交|论文|截止|实验|课|复习|面试|汇报|打卡|取|买|体检|预约|聚餐|出发)""").containsMatchIn(s)
        return hasDateOrTime && hasAction
    }
}


data class HighlightItem(
    val key: String,
    val title: String,
    val subtitle: String,
    val typeLabel: String,
    val startMs: Long?,
    val endMs: Long?,
    val taskId: String? = null,
    val place: String = "",
    val note: String = "",
    /** v2.20.1：是否属于「进程」（true=进程，false=任务，null=按 typeLabel 兼容旧构造）。 */
    val isProcess: Boolean? = null
)

/** v2.14：主页「今日安排」只展示两个主体的挑选逻辑（纯函数，可单测）。 */
object TodayHighlightPicker {
    private val PROCESS_LABELS = setOf("会议", "课程", "考试", "进程")

    fun isProcessCandidate(item: HighlightItem): Boolean = item.isProcess ?: (item.typeLabel in PROCESS_LABELS)

    fun isBirthdayOrMemorial(title: String): Boolean =
        listOf("生日", "生辰", "诞辰", "纪念日", "周年", "纪念", "birthday").any { title.contains(it, ignoreCase = true) }

    /**
     * 返回 Pair(最近的进程, 最近的安排任务)，两个槽位不重复同一项，已完成必须在外部滤除（内部也兜底排除 done 不在字段里故不处理）。
     * 进程槽：优先「正在进行中」的会议/课程/考试/带时段事项，其次离现在最近的进程类（会议/课程/考试），再兜底最近的带时段事项。
     * 安排槽：在所有剩余候选里按「开始时刻与当前时刻的时间差绝对值」从小到大选离现在最近的一个（不限今天，课程/电影/旅行/会议都行）。
     */
    fun pick(candidates: List<HighlightItem>, now: LocalDateTime): Pair<HighlightItem?, HighlightItem?> {
        if (candidates.isEmpty()) return null to null
        val nowMs = now.atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        val timed = candidates.filter { it.startMs != null }
        val procCands = timed.filter { isProcessCandidate(it) }
        val ongoing = timed.filter { val st = it.startMs; val en = it.endMs; st != null && en != null && st <= nowMs && nowMs < en }
        val ongoingProc = procCands.filter { val st = it.startMs; val en = it.endMs; st != null && en != null && st <= nowMs && nowMs < en }
        val process: HighlightItem? = when {
            ongoingProc.isNotEmpty() -> ongoingProc.minByOrNull { it.endMs ?: Long.MAX_VALUE }
            ongoing.isNotEmpty() -> ongoing.minByOrNull { it.endMs ?: Long.MAX_VALUE }
            else -> {
                val procLike = procCands.filter { it.startMs!! >= nowMs }.minByOrNull { it.startMs!! }
                procLike ?: procCands.maxByOrNull { it.startMs!! }
                    ?: timed.filter { it.startMs!! >= nowMs }.minByOrNull { it.startMs!! }
            }
        }
        val rest = candidates.filterNot { it.key == process?.key }
        val taskRest = rest.filterNot { isProcessCandidate(it) }.ifEmpty { rest }
        val second = taskRest.filter { it.startMs != null }.minByOrNull { kotlin.math.abs(it.startMs!! - nowMs) }
            ?: taskRest.firstOrNull()
        return process to second
    }
}
