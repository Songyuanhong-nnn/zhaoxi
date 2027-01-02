package com.zhaoxi.app.data

/**
 * 日程左侧专属 Emoji 映射（纯逻辑，可单测）：
 * - 生日 🎂、特色节日用节日专属 Emoji（元旦 🎆、圣诞 🎄、中秋 🥮 等由 HolidayExperience 提供）；
 * - 手机日历并入项用 📅（具体标题为行程时优先给 ✈️/🚄 等更直观的出行符号）；
 * - 类型对应 emoji，进程兜底 ⏰，普通任务用 📌（绝不在左侧放打钩 Check，避免与右侧勾选框混淆）。
 */
object ScheduleEmoji {
    fun forTask(t: TaskItem): String {
        if (t.type == TaskType.REMIND) return "🔔"
        if (t.type == TaskType.ANNIVERSARY && t.title.contains("生日")) return "🎂"
        HolidayExperience.matchByTitle(t.title)?.let { return it.emoji }
        if (t.type == TaskType.ANNIVERSARY) return "💞"

        val title = t.title
        when {
            t.type == TaskType.TRIP || Regex("航班|飞机|机票|登机").containsMatchIn(title) ->
                return if (Regex("高铁|火车|动车|车票|列车").containsMatchIn(title)) "🚄" else if (Regex("飞机|航班|机票|登机").containsMatchIn(title)) "✈️" else "🧳"
            t.type == TaskType.COMMUTE || Regex("高铁|火车|动车").containsMatchIn(title) -> return "🚄"
            Regex("看电影|电影|演出|演唱会").containsMatchIn(title) -> return "🎬"
        }

        if (t.source == DeviceCalendarImportPlan.SOURCE_DEVICE && DeviceCalendarPresenceRegistry.isVerifiedMirror(t.id)) return "📅"

        return when (t.type) {
            TaskType.EXAM -> "📝"
            TaskType.MEETING -> "💼"
            TaskType.HOMEWORK -> "📚"
            TaskType.MEAL -> "🍽️"
            TaskType.MOVIE -> "🎬"
            TaskType.MEDICAL -> "🏥"
            TaskType.FITNESS -> "🏃"
            TaskType.SHOPPING -> "🛒"
            TaskType.COMMUTE -> "🚌"
            TaskType.COOK -> "🍳"
            TaskType.PET -> "🐾"
            TaskType.DATE -> "💗"
            TaskType.MOVE -> "📦"
            else -> if (t.isProcessItem) "⏰" else "📌"
        }
    }

    fun forHighlight(item: HighlightItem?, tasks: List<TaskItem>): String {
        if (item == null) return "🗓️"
        item.taskId?.let { id -> tasks.firstOrNull { it.id == id }?.let { return forTask(it) } }
        if (item.typeLabel.contains("课程") || item.key.startsWith("c_")) return "📚"
        if (item.typeLabel.contains("考试") || item.key.startsWith("e_")) return "📝"
        return if (item.isProcess == true) "⏰" else "📌"
    }
}
