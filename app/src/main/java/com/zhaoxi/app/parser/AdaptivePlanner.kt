package com.zhaoxi.app.parser

import com.zhaoxi.app.data.TaskItem
import com.zhaoxi.app.data.TaskType
import com.zhaoxi.app.data.iso
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.abs

/**
 * 自适应排期：把逾期事项与今明两天的「全天」事项，放进未来 7 天的空闲时段。
 * 约束：每天最多 5 项；同一时段前后 60 分钟内不重叠；作业优先晚间，会议/任务优先白天。
 */
object AdaptivePlanner {

    data class PlanResult(
        val tasks: List<TaskItem>,
        val movedCount: Int,
        val message: String,
        val extraTasks: List<TaskItem> = emptyList(),
        val travelCount: Int = 0
    )

    private val eveningSlots = listOf("19:00", "20:30", "15:30", "10:30", "09:00")
    private val daytimeSlots = listOf("09:00", "10:30", "14:00", "15:30", "19:00", "20:30")
    private const val MAX_PER_DAY = 5

    private fun minutes(t: String): Int {
        val parts = t.split(":")
        return parts[0].toInt() * 60 + parts[1].toInt()
    }

    private fun isOverdue(t: TaskItem, today: LocalDate, now: LocalTime): Boolean {
        if (t.done) return false
        val d = t.localDate()
        if (d.isBefore(today)) return true
        if (d == today) {
            val tm = t.localTime()
            if (tm != null && tm.isBefore(now)) return true
        }
        return false
    }

    fun plan(tasks: List<TaskItem>, today: LocalDate, now: LocalTime = LocalTime.now()): PlanResult {
        // 只自动排「近 3 天内」的逾期未完成与今明全天事项，防止几周前的老旧任务被突然拉进今天
        val oldestAllowed = today.minusDays(3)
        val upcomingTrips = tasks.filter { t ->
            !t.done && !t.source.startsWith("travel_prep:") && TravelPrep.isTravelActivity(t.title, t.type) &&
                !t.localDate().isBefore(today) && !t.localDate().isAfter(today.plusDays(21))
        }
        val prepTasks = TravelPrep.plan(tasks, today, now)
        // 旅行活动本身不排进作业/白天时段，仅生成行前准备任务
        val candidates = tasks.filter { t ->
            !t.done && (t.source.startsWith("travel_prep:") || !TravelPrep.isTravelActivity(t.title, t.type)) &&
                !t.localDate().isBefore(oldestAllowed) && (isOverdue(t, today, now) || (t.time == null && !t.localDate().isAfter(today.plusDays(1))))
        }.sortedWith(compareBy({ it.localDate() }, { it.time ?: "00:00" }))
        val travelNote = if (prepTasks.isNotEmpty()) "；旅行不占用学习时段，已准备 ${prepTasks.size} 项行前事项"
            else if (upcomingTrips.isNotEmpty()) "；${upcomingTrips.size} 项旅行已保留原时间" else ""
        if (candidates.isEmpty()) {
            val msg = if (prepTasks.isNotEmpty()) "已为你整理旅行行前准备事项${travelNote}" else "没有逾期或未定时的事项，当前日程很健康"
            return PlanResult(tasks, 0, msg, prepTasks, upcomingTrips.size)
        }
        val candidateIds = candidates.map { it.id }.toSet()
        val working = tasks.associateBy { it.id }.mapValues { it.value }.toMutableMap()

        // date -> mutable list of scheduled slots (including existing timed tasks)
        val slotsByDate = mutableMapOf<String, MutableList<String>>()
        val countByDate = mutableMapOf<String, Int>()
        for (t in tasks) {
            if (t.id in candidateIds) continue
            countByDate[t.date] = (countByDate[t.date] ?: 0) + 1
            t.time?.let { slotsByDate.getOrPut(t.date) { mutableListOf() }.add(it) }
        }

        var moved = 0
        for (c in candidates) {
            val preferred = if (c.type == TaskType.HOMEWORK) eveningSlots else daytimeSlots
            // 今明两天的「全天」事项优先保留原日期；逾期事项从今天起寻找空档
            val canKeepDay = c.time == null && !c.localDate().isBefore(today)
            var chosenDate: LocalDate? = null
            var chosenTime: String? = null

            val firstDate = if (canKeepDay) maxOf(c.localDate(), today) else today
            for (offset in 0..7) {
                val day = firstDate.plusDays(offset.toLong())
                if (day.isAfter(today.plusDays(7))) break
                // 全天事项尽量留在原日期；周末不安排新作业（原日期除外）
                if (day.dayOfWeek == DayOfWeek.SATURDAY || day.dayOfWeek == DayOfWeek.SUNDAY) {
                    if (!(canKeepDay && day == c.localDate())) continue
                }
                val used = countByDate[day.iso()] ?: 0
                val allowOverflow = canKeepDay && day == c.localDate()
                if (used >= MAX_PER_DAY && !allowOverflow) continue
                val busy = slotsByDate[day.iso()] ?: emptyList()
                val slot = preferred.firstOrNull { s ->
                    busy.none { b -> abs(minutes(b) - minutes(s)) < 60 }
                }
                if (slot != null) {
                    chosenDate = day
                    chosenTime = slot
                    break
                }
            }

            if (chosenDate != null && chosenTime != null) {
                val old = working[c.id] ?: c
                val newNote = buildString {
                    if (old.note.isNotBlank()) append(old.note).append("；")
                    append("智能排期：由 ${old.date} ${old.time ?: "全天"} 调整")
                }
                working[c.id] = old.copy(
                    date = chosenDate.iso(),
                    time = chosenTime,
                    isDeadline = false,
                    note = newNote,
                    explicitDate = true
                )
                slotsByDate.getOrPut(chosenDate.iso()) { mutableListOf() }.add(chosenTime)
                countByDate[chosenDate.iso()] = (countByDate[chosenDate.iso()] ?: 0) + 1
                moved++
            }
        }
        val ordered = tasks.map { working[it.id] ?: it }
        val baseMsg = if (moved == 0) "未来 7 天没有合适的空档，请手动调整" else "已为 $moved 项待办找到空闲时段"
        val message = if (prepTasks.isNotEmpty()) baseMsg + travelNote else if (upcomingTrips.isNotEmpty()) baseMsg + "；旅行保持原时间不动" else baseMsg
        return PlanResult(ordered, moved, message, prepTasks, upcomingTrips.size)
    }
}
