package com.zhaoxi.app.data

import android.content.Context
import com.zhaoxi.app.state.ZhaoxiState
import com.zhaoxi.app.sync.CalendarSync
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 日历任务删除双模式执行器：CalendarContract 查询/删除放到 IO 线程，App 状态与持久化提交在调用方（主）线程收尾。
 * BOTH（手机日历和 App 都删除）铁律：
 * - 只有手机日历里真实含有可写对应事件才执行，否则保留 App 条目并说明；
 * - 系统日历事件逐条删除并回查确认移除后才删除 App 内条目，绝不假报同步删除成功。
 */
object TaskDeleteExecutor {

    suspend fun execute(ctx: Context, state: ZhaoxiState, task: TaskItem, mode: TaskDeleteMode): String {
        return when (mode) {
            TaskDeleteMode.APP_ONLY_KEEP_CALENDAR -> {
                state.deleteTaskAppOnlyNoResync(task.id)
                "已从 App 删除「${task.title}」并不再读写（手机日历原事件已保留，不会再同步拉回）"
            }
            TaskDeleteMode.BOTH_APP_AND_CALENDAR -> {
                val outcome: Pair<Boolean, String> = withContext(Dispatchers.IO) {
                    val check = CalendarSync.checkBothDelete(ctx, task)
                    if (check.eventIds.isEmpty()) {
                        Pair(
                            false,
                            when {
                                !check.hasPermission -> "尚未授予日历读写权限，无法同步删除手机日历事件；App 内条目已保留。请授予权限后重试，或改用「仅从 App 删除」"
                                check.matchedButReadOnly -> "对应事件位于只读日历账户中（系统禁止删除），未执行同步删除；App 内条目已保留"
                                else -> "手机日历中未找到这条对应事件，同步删除不适用；App 内条目已保留，请使用「仅从 App 删除」"
                            }
                        )
                    } else {
                        val delPair = CalendarSync.deleteSystemEventsVerified(ctx, check.eventIds)
                        val gone = delPair.first
                        val failed = delPair.second
                        if (failed.isNotEmpty()) {
                            Pair(false, "手机日历中有 ${failed.size} 条事件删除未生效（可能被账户同步锁定），App 内条目已保留以便重试；已移除 ${gone.size} 条")
                        } else {
                            CalendarSync.markBothDeletedGuard(ctx, task.id, gone)
                            Pair(true, gone.size.toString())
                        }
                    }
                }
                if (outcome.first) {
                    state.completeBothDeletedInApp(task.id)
                    "已从手机日历和 App 同步删除「${task.title}」（已逐条回查确认手机日历 ${outcome.second} 条对应事件移除，且不会再同步回来）"
                } else {
                    outcome.second
                }
            }
        }
    }
}
