package com.zhaoxi.app.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.util.UUID

/**
 * 「复制到未来某一天再次提醒并跳转查看」纯逻辑（不依赖 Android Context，可直接 JVM 单测）。
 * 语义是复制而非移动：原任务保持不变，目标日期生成一条全新未完成副本（新 id、完成态清零、保留原提醒提前量/时段/地点/备注）。
 */
object TaskDateCopy {
    /** 快捷目标日期：明天、3 天后、一周后、下周一（若今天就是下周一则顺延到下下周一）。 */
    fun quickOptions(base: LocalDate = LocalDate.now()): List<Pair<String, LocalDate>> {
        var nextMon = base.with(DayOfWeek.MONDAY)
        if (!nextMon.isAfter(base)) nextMon = nextMon.plusWeeks(1)
        return listOf(
            "明天" to base.plusDays(1),
            "3 天后" to base.plusDays(3),
            "一周后" to base.plusWeeks(1),
            "下周一" to nextMon
        )
    }

    fun defaultSuggestedDate(base: LocalDate = LocalDate.now(), taskDate: LocalDate? = null): LocalDate {
        val anchor = if (taskDate != null && taskDate.isAfter(base)) taskDate else base
        return anchor.plusWeeks(1)
    }

    /** 解析用户输入的目标日期：支持 2027-01-10 / 2027/1/10 / 1-10 / 1月10日 / 1月10号。 */
    fun parseTargetDate(raw: String, base: LocalDate = LocalDate.now()): LocalDate? {
        val s = raw.trim().replace("年", "-").replace("月", "-").replace("日", "").replace("号", "").replace("/", "-").replace(" ", "")
        if (s.isBlank()) return null
        val parts = s.split("-").filter { it.isNotBlank() }
        return runCatching {
            when (parts.size) {
                3 -> LocalDate.of(parts[0].toInt(), parts[1].toInt(), parts[2].toInt())
                2 -> {
                    var d = LocalDate.of(base.year, parts[0].toInt(), parts[1].toInt())
                    if (d.isBefore(base.minusDays(1))) d = d.plusYears(1)
                    d
                }
                else -> null
            }
        }.getOrNull()
    }

    fun copyForDate(
        src: TaskItem,
        target: LocalDate,
        nowMs: Long = System.currentTimeMillis(),
        newId: String = "t" + UUID.randomUUID().toString().replace("-", "").take(10)
    ): TaskItem {
        val cleanNote = src.note.lineSequence()
            .filterNot { it.trim().startsWith("zhaoxi-owned:") || it.trim().startsWith("zhaoxi-mcp-id:") }
            .joinToString("\n").trim()
        val kind = if (src.isProcessItem) ProcessSchedule.KIND_PROCESS else ProcessSchedule.KIND_TASK
        return ProcessSchedule.normalizeItem(
            src.copy(
                id = newId,
                date = target.toString(),
                done = false,
                itemKind = kind,
                isDeadline = if (kind == ProcessSchedule.KIND_PROCESS) false else src.isDeadline,
                source = "manual",
                note = cleanNote,
                explicitDate = true,
                createdAt = nowMs,
                updatedAt = nowMs
            )
        )
    }
}
