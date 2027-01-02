package com.zhaoxi.app.data

/**
 * 日历任务详情「删除」双模式纯策略（JVM 可单测）。
 *
 * - APP_ONLY_KEEP_CALENDAR：只在 App 内删除并确认不再读写——从 App 任务表移除、写入持久防复活指纹黑名单与云端删除墓碑，
 *   同时解除 CalendarSync 对该任务镜像事件的映射并把手日历事件 ID 列入「放手保护集」（不再更新、不再清理、不再复用回写、不再导入回 App），
 *   手机系统日历里的原事件保留不动。
 * - BOTH_APP_AND_CALENDAR：手机日历和 App 都删除——除上述 App 删除与防复活保护外，主动查询并删除系统日历中属于本任务的对应事件。
 */
enum class TaskDeleteMode {
    APP_ONLY_KEEP_CALENDAR,
    BOTH_APP_AND_CALENDAR
}

data class CalEventLite(
    val eventId: Long,
    val title: String,
    val startMs: Long,
    val calendarId: Long = 0L,
    val allDay: Boolean = false,
    val writable: Boolean = true,
    val deleted: Boolean = false
)

object TaskDeletePolicy {
    const val TITLE_TOLERANCE_MS = 120_000L

    /** 纯匹配：映射记录的事件 ID + 同标题（trim 后相同）且开始时刻相差不超过 2 分钟的系统事件，排除其它任务受保护的事件。 */
    fun matchingSystemEventIds(
        candidates: List<CalEventLite>,
        task: TaskItem,
        taskStartMs: Long,
        mappedEventId: Long,
        protectedEventIds: Set<Long>
    ): Set<Long> {
        val out = LinkedHashSet<Long>()
        if (mappedEventId > 0L && mappedEventId !in protectedEventIds) out.add(mappedEventId)
        for (ev in candidates) {
            if (ev.eventId <= 0L || ev.eventId in protectedEventIds) continue
            if (ev.title.trim() != task.title.trim()) continue
            if (kotlin.math.abs(ev.startMs - taskStartMs) <= TITLE_TOLERANCE_MS) out.add(ev.eventId)
        }
        return out
    }

    fun optionTitle(mode: TaskDeleteMode): String = when (mode) {
        TaskDeleteMode.APP_ONLY_KEEP_CALENDAR -> "仅从 App 删除（不再读写）"
        TaskDeleteMode.BOTH_APP_AND_CALENDAR -> "手机日历和 App 都删除"
    }

    fun optionDetail(mode: TaskDeleteMode): String = when (mode) {
        TaskDeleteMode.APP_ONLY_KEEP_CALENDAR -> "只删除朝夕里的这条日程，之后不再读取、不再写入、不再被同步拉回；手机系统日历里的原事件保留不动。"
        TaskDeleteMode.BOTH_APP_AND_CALENDAR -> "同时删除手机系统日历中已核实的这条对应事件（仅限存在且账户可写），核实删除后再移除 App 内日程并写入防同步复活标记。"
    }

    /** 规范化标题：去首尾空白、合并连续空白与零宽字符，避免导入清洗导致细微差异。 */
    fun normTitle(s: String): String =
        s.replace("\u200B", "").replace("\uFEFF", "").trim().replace(Regex("\\s+"), " ")

    /**
     * 纯逻辑：为「手机日历和 App 都删除」筛选真正可删的系统日历 eventId。
     * 规则：
     * 1) 已知精确映射 ID（CalendarSync.map 或导入表 sys:<eventId> 键）优先且权威，只要存在于可写日历且未被删即选中（允许本机改过标题）；
     * 2) 未在映射表里的候选才回退「同标题 + 同日 + 时刻相差 ≤ 2 分钟（或本任务为全天）」保守匹配；
     * 3) 排除其它任务已映射的事件、已删除行与只读日历账户（CALENDAR_ACCESS_LEVEL < CONTRIBUTOR 的 writable=false）；
     * 4) 不拿 unlinked（放手保护集）一刀切拦截——用户本次明确点击「都删除」即代表解除本事件的放手保护。
     */
    fun selectDeletableBothIds(
        task: TaskItem,
        taskStartMs: Long,
        knownSystemEventIds: Set<Long>,
        otherTasksMappedIds: Set<Long>,
        candidates: List<CalEventLite>
    ): Set<Long> {
        val out = LinkedHashSet<Long>()
        val targetTitle = normTitle(task.title)
        val zone = java.time.ZoneId.systemDefault()
        val taskDay = task.localDate()
        for (ev in candidates) {
            if (ev.eventId <= 0L || ev.eventId in otherTasksMappedIds || ev.deleted || !ev.writable) continue
            if (ev.eventId in knownSystemEventIds) {
                out.add(ev.eventId)
                continue
            }
            if (targetTitle.isBlank() || normTitle(ev.title) != targetTitle) continue
            val evDay = java.time.Instant.ofEpochMilli(ev.startMs).atZone(zone).toLocalDate()
            if (evDay != taskDay) continue
            val timeOk = if (task.time == null) true else kotlin.math.abs(ev.startMs - taskStartMs) <= TITLE_TOLERANCE_MS
            if (timeOk) out.add(ev.eventId)
        }
        return out
    }
}
