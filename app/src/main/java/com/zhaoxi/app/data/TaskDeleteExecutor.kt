package com.zhaoxi.app.data

import android.content.Context
import com.zhaoxi.app.state.ZhaoxiState
import com.zhaoxi.app.sync.CalendarSync
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * 日历任务删除双模式执行器：CalendarContract 查询/删除放到 IO 线程，App 状态与持久化提交在调用方（主）线程收尾。
 */
object TaskDeleteExecutor {

    suspend fun execute(ctx: Context, state: ZhaoxiState, task: TaskItem, mode: TaskDeleteMode): String {
        return when (mode) {
            TaskDeleteMode.APP_ONLY_KEEP_CALENDAR -> {
                state.deleteTaskAppOnlyNoResync(task.id)
                "已从 App 删除「${task.title}」并不再读写（手机日历原事件已保留，不会再同步拉回）"
            }
            TaskDeleteMode.BOTH_APP_AND_CALENDAR -> {
                val res = withContext(Dispatchers.IO) {
                    val perm = CalendarSync.hasPermission(ctx)
                    val mappedId = CalendarSync.mappedEventId(ctx, task.id)
                    val protectedIds = CalendarSync.protectedEventIdsExcluding(ctx, task.id)
                    val startMs = LocalDateTime.of(task.localDate(), task.localTime() ?: LocalTime.of(9, 0))
                        .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                    val candidates = if (perm) CalendarSync.queryCandidateEventsForDelete(ctx, task) else emptyList()
                    val ids = TaskDeletePolicy.matchingSystemEventIds(candidates, task, startMs, mappedId, protectedIds)
                    val deletedRows = CalendarSync.deleteSystemEventsByIds(ctx, ids)
                    Triple(perm, ids.size, deletedRows)
                }
                state.completeBothDeletedInApp(task.id)
                val (perm, matchedEvents, deletedRows) = res
                when {
                    matchedEvents == 0 -> "手机日历和 App 均已处理：App 已删除「${task.title}」（手机日历未找到同标题同时间的对应事件，已写防复活标记）"
                    !perm -> "已从 App 删除「${task.title}」，但日历权限未授予，手机日历里的 $matchedEvents 个候选事件未能删除"
                    deletedRows > 0 -> "已从手机日历和 App 都删除「${task.title}」（已删除 $deletedRows 条日历事件行，且不会再同步回来）"
                    else -> "已从 App 删除「${task.title}」，手机日历对应事件删除未生效（可能已被系统日历移除；已写防复活标记）"
                }
            }
        }
    }
}
