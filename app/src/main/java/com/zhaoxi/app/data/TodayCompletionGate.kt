package com.zhaoxi.app.data

import java.time.LocalDate

/**
 * 今日页焦点槽「标记完成」日期门禁（纯逻辑，JVM 可单测）。
 *
 * 规则：「最近安排」里如果展示的不是当天任务，不允许提前点击标记完成；
 * 只能等到那一天到来（它自然成为当天），或出现了日期更近的安排顶替它之后再处理。
 */
object TodayCompletionGate {
    const val RECENT_SLOT_TAG = "最近安排"

    fun canMarkDoneFromSlot(slotTag: String, taskDate: String, todayIso: String = LocalDate.now().toString()): Boolean {
        if (slotTag == RECENT_SLOT_TAG) return taskDate == todayIso
        return true
    }

    fun blockedReason(slotTag: String): String =
        if (slotTag == RECENT_SLOT_TAG) "非今日安排 · 到当天才能标记完成" else "到当天才能标记完成"
}
