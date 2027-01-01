package com.zhaoxi.app.focus

import com.zhaoxi.app.data.TaskItem
import com.zhaoxi.app.data.TaskType
import java.time.LocalDate

/**
 * 专注「从今天任务里挑一件」的纯逻辑候选与已绑定任务有效性判定（JVM 可单测）。
 * 规则：
 * 1. 只取「今天日期」的任务（以前 overdue 的旧任务不再挤占今天列表）；
 * 2. 只取未完成 `!done` 的任务（已完成 / 已取消 / 已自动结束的进程全部排除）；
 * 3. 排除会议、考试与固定时段进程（不可作为作业/任务自由专注抽签）。
 */
object FocusTaskPicker {
    fun candidates(tasks: List<TaskItem>, today: LocalDate): List<TaskItem> {
        val iso = today.toString()
        return tasks.filter {
            it.date == iso && !it.done && !it.isProcessItem &&
                it.type != TaskType.MEETING && it.type != TaskType.EXAM && it.type != TaskType.REMIND &&
                !(it.time != null && !it.isDeadline)
        }.sortedWith(compareBy({ !it.isDeadline }, { it.time ?: "99:99" }, { it.createdAt }))
            .let { com.zhaoxi.app.data.ScheduleDedup.partitionDuplicates(emptyList(), it).first }
    }

    /** 已带入的锚点任务是否仍是「今天未完成」候选；若已完成/不在今天/已删除则返回 false，界面据此清掉旧选择。 */
    fun isBoundTaskStillOpen(boundTitle: String, tasks: List<TaskItem>, today: LocalDate): Boolean {
        if (boundTitle.isBlank()) return true
        return candidates(tasks, today).any { it.title == boundTitle }
    }
}
