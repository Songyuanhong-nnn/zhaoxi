package com.zhaoxi.app.data

import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** v2.9.0：重要日程优先卡用的纯逻辑（可单测）。 */
data class PrioritySlot(
    val task: TaskItem,
    val start: LocalDateTime,
    val end: LocalDateTime,
    val ongoing: Boolean,
    val total: Int
)

object SchedulePriority {
    /** 参与优先卡的日程：重要、未完成、不是截止日期。全天事项按 09:00 起算，默认持续 60 分钟。 */
    fun candidates(tasks: List<TaskItem>, now: LocalDateTime): List<Pair<TaskItem, Pair<LocalDateTime, LocalDateTime>>> {
        val today = now.toLocalDate()
        return tasks.filter { it.important && !it.done && !it.isDeadline }
            .mapNotNull { t ->
                val d = runCatching { LocalDate.parse(t.date) }.getOrNull() ?: return@mapNotNull null
                // 往期事项统一归入「历史」，不再挤进今日重点。
                if (d.isBefore(today)) return@mapNotNull null
                val tm = t.time?.let { runCatching { LocalTime.parse(it) }.getOrNull() } ?: LocalTime.of(9, 0)
                val start = LocalDateTime.of(d, tm)
                val end = start.plusHours(1)
                // 未完成且已超过结束时间超过 24 小时的不再置顶（过期太久，留在下面列表里）
                if (now.isAfter(end.plusDays(1))) null else t to (start to end)
            }
            .sortedBy { it.second.first }
    }

    /** 只取一个：优先「进行中」，否则最近的「未开始」；没有则 null。 */
    fun current(tasks: List<TaskItem>, now: LocalDateTime): PrioritySlot? {
        val list = candidates(tasks, now)
        if (list.isEmpty()) return null
        val ongoing = list.firstOrNull { !now.isBefore(it.second.first) && now.isBefore(it.second.second) }
        val pick = ongoing ?: list.firstOrNull { it.second.first.isAfter(now) } ?: return null
        return PrioritySlot(
            task = pick.first, start = pick.second.first, end = pick.second.second,
            ongoing = ongoing != null, total = list.size
        )
    }

    /** 倒计时文案（供 UI 与单测共用）。 */
    fun countdown(now: LocalDateTime, start: LocalDateTime): String {
        val minutes = Duration.between(now, start).toMinutes()
        return when {
            minutes >= 24 * 60 -> "还有 ${minutes / (24 * 60)} 天"
            minutes >= 60 -> "还有 ${minutes / 60} 小时"
            else -> "还有 ${maxOf(1L, minutes)} 分钟"
        }
    }

    /** 进行中进度 0..1（默认 60 分钟）。 */
    fun ongoingFraction(now: LocalDateTime, start: LocalDateTime, end: LocalDateTime): Float {
        val total = Duration.between(start, end).toMinutes().coerceAtLeast(1)
        val done = Duration.between(start, now).toMinutes().coerceIn(0, total)
        return done.toFloat() / total.toFloat()
    }
}
