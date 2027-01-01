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

data class CalEventLite(val eventId: Long, val title: String, val startMs: Long)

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
        TaskDeleteMode.BOTH_APP_AND_CALENDAR -> "同时删除手机系统日历中对应的这条事件（同标题同时间），并删除 App 内日程、写入防复活标记不再同步回来。"
    }
}
