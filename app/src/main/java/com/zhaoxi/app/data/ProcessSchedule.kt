package com.zhaoxi.app.data

import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * v2.20.1：「任务」与「进程」的统一判定、结束时间与到点自动结束规则（纯 Kotlin，可单测）。
 * - 任务（task）：做完一件事、需要用户手动确认完成（如交作业、买材料、提交材料）。到点不自动完成。
 * - 进程（process）：占一段明确时间、到点自然结束的事（如 14:00–16:00 组会、上课、考试、电影、车程）。
 *   不提供「标记完成 / 取消完成」勾选与二次确认，到结束时刻自动结束并撤掉后续提醒。
 */
object ProcessSchedule {
    const val KIND_TASK = "task"
    const val KIND_PROCESS = "process"

    private val NOTE_RANGE_RE = Regex("""时段\s*(\d{1,2}:\d{2})\s*[–—\-~～]\s*(\d{1,2}:\d{2})""")
    private val PROCESS_KEYWORD_RE = Regex("会议|组会|开会|上课|课程|考试|讲座|培训|演出|看电影|电影|值班|排练|门诊|答辩|面试|通勤|乘车|车程")

    fun normalizeHm(raw: String?): String? {
        val s = raw?.trim()?.takeIf { it.isNotBlank() } ?: return null
        val m = Regex("""^(\d{1,2}):(\d{2})""").find(s) ?: return null
        val h = m.groupValues[1].toIntOrNull() ?: return null
        val mm = m.groupValues[2].toIntOrNull() ?: return null
        if (h !in 0..23 || mm !in 0..59) return null
        return "%02d:%02d".format(h, mm)
    }

    fun noteEndTime(note: String): String? =
        NOTE_RANGE_RE.find(note)?.groupValues?.get(2)?.let { normalizeHm(it) }

    fun defaultDurationMinutes(type: TaskType): Int = when (type) {
        TaskType.EXAM -> 120
        TaskType.MOVIE -> 120
        TaskType.TRIP -> 120
        TaskType.MEETING -> 60
        TaskType.COMMUTE -> 60
        else -> 60
    }

    /** 智能拆解 / AI 拆解新产生事项时的默认归类（用户仍可在结果卡或编辑页手动切换）。 */
    fun classifyKind(
        type: TaskType,
        startTime: String?,
        endTime: String?,
        hasRangeOrDuration: Boolean,
        isDeadline: Boolean,
        text: String
    ): String {
        if (isDeadline || normalizeHm(startTime) == null) return KIND_TASK
        if (type == TaskType.MEETING || type == TaskType.EXAM) return KIND_PROCESS
        if (normalizeHm(endTime) != null || hasRangeOrDuration) return KIND_PROCESS
        if (PROCESS_KEYWORD_RE.containsMatchIn(text)) return KIND_PROCESS
        return KIND_TASK
    }

    fun isProcess(t: TaskItem): Boolean {
        if (t.itemKind == KIND_PROCESS) return true
        if (t.itemKind == KIND_TASK) return false
        // 兼容旧版本保存的数据（没有 itemKind 字段）：有开始时间的会议/考试或已写明时段区间的视为进程
        if (t.isDeadline || t.time == null) return false
        if (t.type == TaskType.MEETING || t.type == TaskType.EXAM) return true
        if (normalizeHm(t.endTime) != null) return true
        return noteEndTime(t.note) != null
    }

    /** 进程或显式填写了结束时间的事项返回真实结束时刻（支持跨午夜顺延到次日）。 */
    fun endDateTime(t: TaskItem): LocalDateTime? {
        val start = ScheduleOrdering.startDateTime(t) ?: return null
        val enStr = normalizeHm(t.endTime) ?: noteEndTime(t.note)
        if (enStr != null) {
            var end = LocalDateTime.of(start.toLocalDate(), LocalTime.parse(enStr))
            if (!end.isAfter(start)) end = end.plusDays(1)
            return end
        }
        if (!isProcess(t)) return null
        return start.plusMinutes(defaultDurationMinutes(t.type).toLong())
    }

    fun spanMinutes(t: TaskItem): Int? {
        val s = ScheduleOrdering.startDateTime(t) ?: return null
        val e = endDateTime(t) ?: return null
        return Duration.between(s, e).toMinutes().coerceIn(5L, 1440L).toInt()
    }

    /** 结束时刻短标签，如 "11:00" 或跨天的 "次日 02:00"。 */
    fun endShortLabel(t: TaskItem): String? {
        val s = ScheduleOrdering.startDateTime(t) ?: return null
        val e = endDateTime(t) ?: return null
        val hm = String.format("%02d:%02d", e.hour, e.minute)
        return if (e.toLocalDate().isAfter(s.toLocalDate())) "次日 $hm" else hm
    }

    fun timeRangeLabelOrNull(t: TaskItem): String? {
        val st = normalizeHm(t.time) ?: return null
        val endLbl = endShortLabel(t) ?: return null
        return "$st–$endLbl"
    }

    /** 到点应自动结束的进程 id（到点判定：now >= 结束时刻；无具体时刻的全天项不算进程）。 */
    fun expiredProcessIds(tasks: List<TaskItem>, now: LocalDateTime = LocalDateTime.now()): List<String> =
        tasks.filter { t ->
            !t.done && isProcess(t) && endDateTime(t)?.let { end -> !now.isBefore(end) } == true
        }.map { it.id }

    /** 面向用户的短规则说明，三处入口共用同一口径。 */
    const val KIND_GUIDE_SHORT =
        "任务：做完要手动勾选确认（如交作业、交材料），到点不自动完成。\n" +
        "进程：从几点到几点的一段时间（如组会、上课、考试时段），不用勾选，到结束时间自动结束并取消后续提醒。\n" +
        "准考证考试：拍照识别考场座位与「从几点到几点」，存进课表考试并按进程到点结束。"
}

/** 准考证考试时间的统一显示格式：明确写出「从几点到几点」。 */
object ExamTimeText {
    fun compact(start: String, end: String): String = when {
        start.isBlank() && end.isBlank() -> "时间待补"
        start.isNotBlank() && end.isNotBlank() -> "$start–$end"
        start.isNotBlank() -> "$start–待补"
        else -> "至 $end"
    }

    fun spoken(start: String, end: String): String = when {
        start.isNotBlank() && end.isNotBlank() -> "从 $start 到 $end"
        start.isNotBlank() -> "从 $start 起（结束时间待补）"
        else -> "开始与结束时间待补"
    }

    fun of(e: ExamTicket): String = spoken(e.startTime.trim(), e.endTime.trim())

    fun spokenWithDate(date: String, start: String, end: String): String {
        val d = if (date.isBlank()) "日期待补" else date
        return "$d · ${spoken(start, end)}"
    }
}
