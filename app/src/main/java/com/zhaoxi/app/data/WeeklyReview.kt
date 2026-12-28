package com.zhaoxi.app.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** v2.10：一周复盘数据（纯计算，便于单测与导出）。 */
data class WeeklySummary(
    val weekStart: LocalDate,
    val weekEnd: LocalDate,
    val doneTasks: Int,
    val totalTasks: Int,
    val focusMinutes: Int,
    val checkinDays: Int,
    val habitChecks: Int,
    val memoriesCount: Int,
    val focusByDay: List<Int>,
    val nextWeek: List<TaskItem>,
    val topMemoryTags: List<Pair<String, Int>>,
    val overdue: Int
) {
    val completionRate: Int get() = if (totalTasks == 0) 0 else (doneTasks * 100 / totalTasks)
}

object WeeklyReview {
    fun build(data: AppData, today: LocalDate, offsetWeeks: Int = 0): WeeklySummary {
        val base = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val start = base.plusWeeks(offsetWeeks.toLong())
        val end = start.plusDays(6)
        val s = start.toString(); val e = end.toString()
        val weekTasks = data.tasks.filter { it.date in s..e }
        val done = weekTasks.count { it.done }
        val focusByDay = (0..6).map { i -> data.focus.dayMinutes[start.plusDays(i.toLong()).toString()] ?: 0 }
        val checkinDays = data.checkins.count { it in s..e }
        val habitChecks = data.habits.sumOf { h -> h.records.count { it in s..e } }
        val weekMemories = data.memories.filter { it.date in s..e }
        val nextStart = end.plusDays(1).toString(); val nextEnd = end.plusDays(7).toString()
        val next = data.tasks.filter { !it.done && it.date in nextStart..nextEnd }
            .sortedWith(compareBy<TaskItem>({ !it.important }, { it.isDeadline }, { it.date }, { it.time ?: "99:99" }))
            .take(6)
        return WeeklySummary(
            weekStart = start, weekEnd = end,
            doneTasks = done, totalTasks = weekTasks.size,
            focusMinutes = focusByDay.sum(), checkinDays = checkinDays, habitChecks = habitChecks,
            memoriesCount = weekMemories.size, focusByDay = focusByDay, nextWeek = next,
            topMemoryTags = weekMemories.groupingBy { it.tag }.eachCount().toList().sortedByDescending { it.second }.take(3),
            overdue = data.tasks.count { !it.done && it.date < today.toString() && !it.isDeadline }
        )
    }

    fun toShareText(s: WeeklySummary, en: Boolean = false): String = buildString {
        if (!en) {
            append("朝夕 · 一周复盘（${s.weekStart} ~ ${s.weekEnd}）\n")
            append("完成事项：${s.doneTasks}/${s.totalTasks}（${s.completionRate}%）\n")
            append("专注时长：${s.focusMinutes} 分钟\n")
            append("签到：${s.checkinDays}/7 天 · 习惯打卡 ${s.habitChecks} 次\n")
            append("记录回忆：${s.memoriesCount} 段")
            if (s.topMemoryTags.isNotEmpty()) append("（" + s.topMemoryTags.joinToString("、") { "${it.first}×${it.second}" } + "）")
            append("\n")
            val activeDays = s.focusByDay.count { it > 0 }
            append("专注天数：$activeDays 天，日均 ${if (activeDays == 0) 0 else s.focusMinutes / activeDays} 分钟\n")
            if (s.overdue > 0) append("待处理过期事项：${s.overdue} 项（建议移到今天或重新排期）\n")
            if (s.nextWeek.isNotEmpty()) {
                append("\n下周重点：\n")
                s.nextWeek.forEach { t -> append("· ${t.date.substring(5)} ${t.time ?: "全天"} ${t.title}${if (t.important) " ★" else ""}\n") }
            }
        } else {
            append("Zhaoxi · Weekly Review (${s.weekStart} ~ ${s.weekEnd})\n")
            append("Tasks done: ${s.doneTasks}/${s.totalTasks} (${s.completionRate}%)\n")
            append("Focus: ${s.focusMinutes} min\n")
            append("Check-ins: ${s.checkinDays}/7 days · habit logs ${s.habitChecks}\n")
            append("Memories: ${s.memoriesCount}")
            if (s.topMemoryTags.isNotEmpty()) append(" (" + s.topMemoryTags.joinToString(", ") { "${it.first} x${it.second}" } + ")")
            append("\n")
            if (s.overdue > 0) append("Overdue open items: ${s.overdue} — reschedule them.\n")
            if (s.nextWeek.isNotEmpty()) {
                append("\nNext week:/n")
                s.nextWeek.forEach { t -> append("- ${t.date.substring(5)} ${t.time ?: "All day"} ${t.title}${if (t.important) " *" else ""}\n") }
            }
        }
    }
}
