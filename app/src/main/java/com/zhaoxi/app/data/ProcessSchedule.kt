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
    private val PROCESS_KEYWORD_RE = Regex("会议|组会|开会|上课|课程|考试|讲座|培训|演出|看电影|电影|值班|排练|门诊|答辩|面试|通勤|乘车|车程|出差|差旅|旅行|旅游|登机|候机|候车|换乘|中转")

    /** 固定属于「一段时间进程」的事项类型：考试、会议、旅游/旅行、通勤接送。即便存成了 task 也不允许手动勾选。 */
    val FORCED_PROCESS_TYPES = setOf(TaskType.EXAM, TaskType.MEETING, TaskType.TRIP, TaskType.COMMUTE)

    /** 强行程关键词：出差、旅游、会议、车次航班等行程类安排，即使没有写具体几点也属于时间段进程。 */
    private val HARD_ITINERARY_RE = Regex(
        "出差|差旅|旅行|旅游|出游|航班|机票|车票|高铁|动车|登机|中转|换乘|候车|候机|" +
        "组会|开会|例会|上课|讲座|培训|演出|看电影|影院|排练|门诊|答辩|面试|" +
        "上班|下班|早班|中班|晚班|夜班|排班|乘车|车程"
    )

    fun isForcedProcess(type: TaskType, text: String = ""): Boolean =
        type in FORCED_PROCESS_TYPES || HARD_ITINERARY_RE.containsMatchIn(text)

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
        TaskType.REMIND -> 15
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
        if (isDeadline) return KIND_TASK
        if (isForcedProcess(type, text)) return KIND_PROCESS
        if (normalizeHm(startTime) == null) return KIND_TASK
        if (normalizeHm(endTime) != null || hasRangeOrDuration) return KIND_PROCESS
        if (PROCESS_KEYWORD_RE.containsMatchIn(text)) return KIND_PROCESS
        return KIND_TASK
    }

    fun isProcess(t: TaskItem): Boolean {
        // 1) 明确截止日期任务永远是可手动完成的待办（如课程论文、会议材料提交）
        if (t.isDeadline) return false
        if (t.type == TaskType.REMIND) return true
        // 1b) 节日事项与「全天」手机日历并入项（非生日纪念日）：到当天结束时刻自动结束，不做成让用户勾选的任务
        if (t.source == "festival") return true
        if (t.source == "device_calendar" && t.type != TaskType.ANNIVERSARY && normalizeHm(t.time) == null) return true
        // 2) 会议、考试、旅游、通勤类型本身是时间段进程
        if (t.type in FORCED_PROCESS_TYPES) return true
        // 3) 标题含出差/旅行/通勤/排班等强行程词的非截止事项按时间段进程处理（兼容旧数据）
        if (HARD_ITINERARY_RE.containsMatchIn(t.title)) return true
        // 4) 显式进程或手动指定任务的其余事项
        if (t.itemKind == KIND_PROCESS) return true
        if (t.itemKind == KIND_TASK) return false
        // 5) 兼容旧数据（itemKind 为空）：写明时段区间或含时段关键词且有开始时间
        if (t.time == null) return false
        if (normalizeHm(t.endTime) != null) return true
        return noteEndTime(t.note) != null || PROCESS_KEYWORD_RE.containsMatchIn(t.title)
    }

    /** 统一写入/编辑时兜底归一化 itemKind，保证行程类在存储层也不会退化为可手动勾选任务。 */
    fun normalizeItem(t: TaskItem): TaskItem {
        if (t.type == TaskType.REMIND) {
            return t.copy(itemKind = KIND_PROCESS, isDeadline = false, time = normalizeHm(t.time) ?: "09:00", remindMinutes = 0, endTime = null)
        }
        if (t.isDeadline) {
            return if (t.itemKind != KIND_TASK) t.copy(itemKind = KIND_TASK) else t
        }
        val proc = isProcess(t)
        val k = if (proc) KIND_PROCESS else t.itemKind.ifBlank { KIND_TASK }
        val dl = if (k == KIND_PROCESS) false else t.isDeadline
        return if (t.itemKind != k || t.isDeadline != dl) t.copy(itemKind = k, isDeadline = dl) else t
    }

    /** 进程或显式填写了结束时间的事项返回真实结束时刻（支持跨午夜顺延到次日）。 */
    fun endDateTime(t: TaskItem): LocalDateTime? {
        if (isProcess(t) && normalizeHm(t.time) == null) {
            val d = runCatching { java.time.LocalDate.parse(t.date) }.getOrNull() ?: return null
            val enAllDay = normalizeHm(t.endTime) ?: noteEndTime(t.note)
            return if (enAllDay != null) LocalDateTime.of(d, LocalTime.parse(enAllDay)) else LocalDateTime.of(d, LocalTime.of(23, 59))
        }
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
        "只有任务、作业、工作类事项（如交作业、做报表、买材料）可以手动勾选完成，到点不自动结束。\n" +
        "旅游/旅行、出差、会议、考试、通勤等行程类事项都属于一段时间进程：不显示勾选与二次确认，从几点到几点清楚展示，到结束时间自动结束并取消后续提醒（全天行程当天 23:59 自动结束）。\n" +
        "准考证考试：拍照识别考场座位与「从几点到几点」，存进课表考试并按进程到点结束；上班族工作时间表也可在工作作息里一键按进程写入。"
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
