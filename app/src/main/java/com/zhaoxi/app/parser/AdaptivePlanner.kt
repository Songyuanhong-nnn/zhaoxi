package com.zhaoxi.app.parser

import com.zhaoxi.app.data.Course
import com.zhaoxi.app.data.TaskItem
import com.zhaoxi.app.data.TaskType
import com.zhaoxi.app.data.defaultPeriodTimes
import com.zhaoxi.app.data.iso
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import kotlin.math.abs

/**
 * 智能排期（v2.18.0 重设计）：
 * - 只动两类未完成任务：① 近 3 天「已逾期未做」；② 今天起 3 天内「还没定具体时间的全天任务」。
 * - 明确不动：已排好具体时刻且未逾期的任务（不提前、不乱挪）、考试（EXAM，日期由考试安排决定）、旅行活动本体、超 3 天的陈旧旧项。
 * - 未定时任务优先留在它原定日期补时间（原日期满了才往后找），逾期任务从今天起就近找空档。
 * - 从今天当前时刻 + 20 分钟余量往后找，绝不把今天的任务排进已过去的时间；自动避开课程表（含教学周）、已有日程、午休 12:00–13:00。
 */
object AdaptivePlanner {

    data class PlanChange(val before: TaskItem, val after: TaskItem, val reason: String)

    data class PlanResult(
        val tasks: List<TaskItem>,
        val movedCount: Int,
        val message: String,
        val extraTasks: List<TaskItem> = emptyList(),
        val travelCount: Int = 0,
        val changes: List<PlanChange> = emptyList(),
        val overdueMoved: Int = 0,
        val untimedMoved: Int = 0,
        val unscheduledCount: Int = 0
    )

    private val eveningSlots = listOf("19:00", "20:30", "15:30", "10:30", "09:00")
    private val daytimeSlots = listOf("09:00", "10:30", "14:00", "15:30", "19:00", "20:30")
    private const val MAX_PER_DAY = 8

    private fun minutes(t: String): Int {
        val parts = t.split(":")
        return parts[0].toInt() * 60 + parts[1].toInt()
    }

    private fun fmtMin(m: Int): String = "%02d:%02d".format((m / 60) % 24, m % 60)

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

    private fun estimateDurationMin(t: TaskItem): Int {
        val s = t.title + " " + t.note
        Regex("""(\d{1,2})\s*个?\s*小时""").find(s)?.let { val v = it.groupValues[1].toInt() * 60; if (v in 15..180) return v }
        Regex("""(\d{1,3})\s*分钟""").find(s)?.let { val v = it.groupValues[1].toInt(); if (v in 15..180) return v }
        return 45
    }

    private fun inWeeks(spec: String, week: Int): Boolean {
        if (spec.isBlank()) return true
        return spec.split(',', '，', '、', ' ').filter { it.isNotBlank() }.any { part ->
            val p = part.trim()
            when {
                '-' in p || '~' in p -> {
                    val ends = p.split('-', '~').mapNotNull { it.trim().toIntOrNull() }
                    ends.size == 2 && week in ends[0]..ends[1]
                }
                else -> p.toIntOrNull() == week
            }
        }
    }

    private fun courseBlocks(courses: List<Course>, termStart: String, periodTimes: List<String>, day: LocalDate): List<Pair<Int, Int>> {
        val blocks = mutableListOf<Pair<Int, Int>>()
        val start = runCatching { LocalDate.parse(termStart.trim()) }.getOrNull()
        val week = if (start == null) -1 else {
            val monday = start.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            val days = ChronoUnit.DAYS.between(monday, day)
            if (days < 0) 0 else (days / 7).toInt() + 1
        }
        if (week == 0) return emptyList()
        for (c in courses) {
            if (c.weekday != day.dayOfWeek.value) continue
            if (week > 0 && !inWeeks(c.weeks, week)) continue
            val sp = periodTimes.getOrNull(c.startPeriod - 1) ?: continue
            val ep = periodTimes.getOrNull((c.endPeriod - 1).coerceAtMost(periodTimes.size - 1)) ?: sp
            val sMin = runCatching { minutes(sp) }.getOrNull() ?: continue
            val eMin = (runCatching { minutes(ep) }.getOrDefault(sMin) + 45).coerceAtMost(23 * 60 + 59)
            // 课间缓冲前后各 10 分钟
            blocks.add((sMin - 10).coerceAtLeast(0) to (eMin + 10).coerceAtMost(23 * 60))
        }
        return blocks
    }

    fun plan(
        tasks: List<TaskItem>,
        today: LocalDate,
        now: LocalTime = LocalTime.now(),
        courses: List<Course> = emptyList(),
        termStart: String = "",
        periodTimes: List<String> = defaultPeriodTimes()
    ): PlanResult {
        val oldestAllowed = today.minusDays(3)
        val upcomingTrips = tasks.filter { t ->
            !t.done && !t.source.startsWith("travel_prep:") && TravelPrep.isTravelActivity(t.title, t.type) &&
                !t.localDate().isBefore(today) && !t.localDate().isAfter(today.plusDays(21))
        }
        val prepTasks = TravelPrep.plan(tasks, today, now)

        // reasonById: 逾期顺延 / 未定时补排
        val reasonMap = LinkedHashMap<String, String>()
        for (t in tasks) {
            if (t.done || t.type == TaskType.EXAM) continue
            if (!t.source.startsWith("travel_prep:") && TravelPrep.isTravelActivity(t.title, t.type)) continue
            if (t.localDate().isBefore(oldestAllowed)) continue
            when {
                isOverdue(t, today, now) -> reasonMap[t.id] = "逾期顺延"
                t.time == null && !t.localDate().isBefore(today) && !t.localDate().isAfter(today.plusDays(3)) ->
                    reasonMap[t.id] = "未定时补排"
            }
        }

        val candidates = tasks.filter { reasonMap.containsKey(it.id) }
            .sortedWith(compareBy({ reasonMap[it.id] != "逾期顺延" }, { it.localDate() }, { it.time ?: "00:00" }))

        val travelNote = if (prepTasks.isNotEmpty()) "；已补齐 ${prepTasks.size} 项旅行行前准备"
            else if (upcomingTrips.isNotEmpty()) "；旅行本体时间保持不动" else ""
        if (candidates.isEmpty()) {
            val msg = if (prepTasks.isNotEmpty()) "没有需要调整的逾期或未定时任务${travelNote}" else "没有需要整理的逾期或未定时任务，当前日程很健康${travelNote}"
            return PlanResult(tasks, 0, msg, prepTasks, upcomingTrips.size)
        }

        val candidateIds = reasonMap.keys
        val working = tasks.associateBy { it.id }.toMutableMap()
        val busyTimes = mutableMapOf<String, MutableList<String>>()
        val countByDate = mutableMapOf<String, Int>()
        for (t in tasks) {
            if (t.id in candidateIds) continue
            countByDate[t.date] = (countByDate[t.date] ?: 0) + 1
            t.time?.let { busyTimes.getOrPut(t.date) { mutableListOf() }.add(it) }
        }

        val nowMinutes = now.hour * 60 + now.minute
        val changes = mutableListOf<PlanChange>()
        var overdueMoved = 0
        var untimedMoved = 0
        var unscheduled = 0

        fun fits(day: LocalDate, sMin: Int, dur: Int): Boolean {
            val s = fmtMin(sMin)
            if (sMin < 8 * 60 + 30 || sMin + dur > 22 * 60) return false
            if (day == today && sMin < nowMinutes + 20) return false // 今天绝不排进已过去的时间
            // 午休 12:00-13:00 不排
            if (sMin < 13 * 60 && sMin + dur > 12 * 60) return false
            // 与已有具体任务保持至少 60 分钟中心间隔（与历史规则一致，避免挤在一起）
            for (b in busyTimes[day.iso()].orEmpty()) {
                if (abs(minutes(b) - sMin) < 60) return false
            }
            // 避开课程表上课时段（前后 10 分钟课间）
            for ((bS, bE) in courseBlocks(courses, termStart, periodTimes, day)) {
                if (sMin < bE && sMin + dur > bS) return false
            }
            return true
        }

        for (c in candidates) {
            val reason = reasonMap[c.id]!!
            val dur = estimateDurationMin(c)
            val preferred = if (c.type == TaskType.HOMEWORK) eveningSlots else daytimeSlots
            val canKeepDay = reason == "未定时补排"
            val firstDate = if (canKeepDay) maxOf(c.localDate(), today) else today
            var chosenDate: LocalDate? = null
            var chosenMin: Int? = null

            for (offset in 0..7) {
                val day = firstDate.plusDays(offset.toLong())
                if (day.isAfter(today.plusDays(7))) break
                val used = countByDate[day.iso()] ?: 0
                val allowOverflow = canKeepDay && day == c.localDate()
                if (used >= MAX_PER_DAY && !allowOverflow) continue

                // 1) 优先常用时段槽
                var found: Int? = preferred.map { runCatching { minutes(it) }.getOrDefault(-1) }.firstOrNull { sm -> sm >= 0 && fits(day, sm, dur) }
                // 2) 常用槽都满了，按 15 分钟步长扫描当天真实空档
                if (found == null) {
                    val scanStart = if (day == today) maxOf(8 * 60 + 30, ((nowMinutes + 20 + 14) / 15) * 15) else 8 * 60 + 30
                    var sm = scanStart
                    while (sm + dur <= 21 * 60 + 30) {
                        if (fits(day, sm, dur)) { found = sm; break }
                        sm += 15
                    }
                }
                if (found != null) { chosenDate = day; chosenMin = found; break }
            }

            if (chosenDate != null && chosenMin != null) {
                val old = working[c.id] ?: c
                val newDate = chosenDate.iso()
                val newTime = fmtMin(chosenMin)
                val updated = old.copy(
                    date = newDate,
                    time = newTime,
                    isDeadline = if (reason == "逾期顺延") false else old.isDeadline,
                    explicitDate = true
                )
                working[c.id] = updated
                busyTimes.getOrPut(newDate) { mutableListOf() }.add(newTime)
                countByDate[newDate] = (countByDate[newDate] ?: 0) + 1
                if (old.date != newDate || old.time != newTime) {
                    changes.add(PlanChange(before = c, after = updated, reason = reason))
                    if (reason == "逾期顺延") overdueMoved++ else untimedMoved++
                }
            } else {
                unscheduled++
            }
        }

        val ordered = tasks.map { working[it.id] ?: it }
        val moved = changes.size
        val msg = buildString {
            if (moved > 0) {
                append("已调整 $moved 项：")
                if (overdueMoved > 0) append("逾期顺延 $overdueMoved 项")
                if (overdueMoved > 0 && untimedMoved > 0) append("、")
                if (untimedMoved > 0) append("未定时补排 $untimedMoved 项")
                append("（已定时且未过期的计划未动）")
            } else {
                append("没有可自动安排的时段")
            }
            if (unscheduled > 0) append("；另有 $unscheduled 项近一周空档已满，保留原时间")
            append(travelNote)
        }
        return PlanResult(ordered, moved, msg, prepTasks, upcomingTrips.size, changes, overdueMoved, untimedMoved, unscheduled)
    }
}
