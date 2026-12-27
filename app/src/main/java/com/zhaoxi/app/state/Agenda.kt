package com.zhaoxi.app.state

import com.zhaoxi.app.data.AppData
import com.zhaoxi.app.data.Course
import com.zhaoxi.app.data.ExamTicket
import com.zhaoxi.app.data.iso
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/** 某一天课表里的一节课：由课程（星期 / 节次 / 周次）+ 作息表 + 学期开始日换算出来的具体时段。 */
data class CourseSlot(
    val course: Course,
    val date: LocalDate,
    /** 教学周；-1 表示未设置学期开始日（不按周次过滤）。 */
    val week: Int,
    val startTime: String,
    val endTime: String,
    val periodLabel: String
) {
    val startKey: String get() = startTime.ifBlank { "99:99" }
}

/** 某一天的一场考试（准考证 OCR / 手填），已经换算好时间。 */
data class ExamSlot(
    val exam: ExamTicket,
    val date: LocalDate,
    val startTime: String,
    val endTime: String
) {
    val startKey: String get() = startTime.ifBlank { "99:99" }
}

/**
 * 日程投影层：课表与考试不复制成任务，而是按日期实时推导，
 * 让「日历」「今天」和「课表与考试」共用同一份数据——修改课程或考试后，日历 / 今天立刻跟着变。
 */
object Agenda {
    private val TIME_RE = Regex("^(\\d{1,2})\\s*[:：.点时]\\s*(\\d{1,2})?$")

    /** 容忍 "8:00" / "08：00" / "8点30"；无法识别返回空串。 */
    fun normalizeTime(raw: String?): String {
        val s = raw?.trim().orEmpty()
        if (s.isEmpty()) return ""
        val m = TIME_RE.matchEntire(s) ?: return ""
        val h = m.groupValues[1].toIntOrNull() ?: return ""
        val mi = m.groupValues[2].ifBlank { "0" }.toIntOrNull() ?: return ""
        if (h !in 0..23 || mi !in 0..59) return ""
        return "%02d:%02d".format(h, mi)
    }

    /** "hh:mm" 加分钟（跨天回绕）；无法解析返回空串。 */
    fun addMinutes(hhmm: String, minutes: Int): String {
        val t = normalizeTime(hhmm)
        if (t.isEmpty()) return ""
        val h = t.substring(0, 2).toInt()
        val m = t.substring(3, 5).toInt()
        val total = ((h * 60 + m + minutes) % 1440 + 1440) % 1440
        return "%02d:%02d".format(total / 60, total % 60)
    }

    /**
     * 这一天是第几教学周：
     * - 未设置学期开始日（或格式不对）→ -1（不按周次过滤，按星期显示全部课程）
     * - 在开学之前 → 0（不在学期内，没有课）
     * - 正常 → 1 起
     */
    fun weekOf(data: AppData, date: LocalDate): Int {
        val start = runCatching { LocalDate.parse(data.termStart.trim()) }.getOrNull() ?: return -1
        val monday = start.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val days = ChronoUnit.DAYS.between(monday, date)
        if (days < 0) return 0
        return (days / 7).toInt() + 1
    }

    /** 课程周次判定：支持「1-16」「1,3,5」「1-8,10-16」，空串表示每周。 */
    fun inWeeks(spec: String, week: Int): Boolean {
        if (spec.isBlank()) return true
        return spec.split(',', '，', '、', ' ').filter { it.isNotBlank() }.any { part ->
            val p = part.trim()
            when {
                p.contains('-') || p.contains('~') -> {
                    val ends = p.split('-', '~').mapNotNull { it.trim().toIntOrNull() }
                    ends.size == 2 && week in ends[0]..ends[1]
                }
                else -> p.toIntOrNull() == week
            }
        }
    }

    /** 某一门课在指定日期是否要上；要上则返回换算好起止时间的 [CourseSlot]。 */
    fun courseOn(data: AppData, course: Course, date: LocalDate): CourseSlot? {
        if (course.weekday != date.dayOfWeek.value) return null
        val week = weekOf(data, date)
        if (week == 0) return null
        if (week > 0 && !inWeeks(course.weeks, week)) return null
        val sp = course.startPeriod.coerceAtLeast(1)
        val ep = course.endPeriod.coerceAtLeast(sp)
        val start = normalizeTime(data.periodStart(sp))
        val end = normalizeTime(data.periodEnd(ep))
        val label = if (sp == ep) "第${sp}节" else "第${sp}-${ep}节"
        return CourseSlot(course, date, week, start, end, label)
    }

    fun coursesOn(data: AppData, date: LocalDate): List<CourseSlot> =
        data.courses.mapNotNull { courseOn(data, it, date) }
            .sortedWith(compareBy<CourseSlot>({ it.startKey }, { it.course.startPeriod }, { it.course.name }))

    fun examsOn(data: AppData, date: LocalDate): List<ExamSlot> {
        val day = date.iso()
        return data.exams.filter { it.date.trim() == day }
            .map { ExamSlot(it, date, normalizeTime(it.startTime), normalizeTime(it.endTime)) }
            .sortedWith(compareBy<ExamSlot>({ it.startKey }, { it.exam.subject }))
    }

    /** 这一天是否有课表或考试（日历 / 周条的圆点用）。 */
    fun hasFixedOn(data: AppData, date: LocalDate): Boolean =
        data.exams.any { it.date.trim() == date.iso() } || data.courses.any { courseOn(data, it, date) != null }
}
