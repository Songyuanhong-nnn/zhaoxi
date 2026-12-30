package com.zhaoxi.app.data

import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * 职场人员工作时间表纯逻辑（与课表、准考证并列的第三类作息来源）：
 * - 内置行政班 / 拆午休班 / 早晚轮班 / 三班倒 / 跨夜值守 / 大小周模板，展开为未来 N 天的「进程」（到点自动结束）；
 * - 支持用户自定义班次时间并粘贴排班文字（如「1月5日 早班 08:00-16:00」「周二 夜班 20:00-次日04:00」）批量解析。
 * 全部生成 itemKind=process 的 TaskItem，不显示手动勾选，到结束时间自动结束。
 */
object WorkSchedule {

    data class ShiftTemplate(
        val id: String,
        val name: String,
        val desc: String,
        val defaultWeekdays: Set<Int> = setOf(1, 2, 3, 4, 5)
    )

    val TEMPLATES = listOf(
        ShiftTemplate("std_lunch", "行政班 · 拆午休（09–12 / 13–18）", "朝九晚六午休 1 小时拆成两段进程，按周一至周五执行"),
        ShiftTemplate("std_full", "标准整段班（09:00–18:00）", "朝九晚六一整段进程，适合连续在岗与弹性午休"),
        ShiftTemplate("internet", "弹性互联网班（10:00–19:30）", "上午 10 点弹性到岗、晚上 19:30 下班，周一到周五"),
        ShiftTemplate("two_shift", "早晚轮班（单周早班 8–16 / 双周晚班 14–22）", "以起始日所在周为单周，奇偶周轮换早晚班"),
        ShiftTemplate("three_shift", "三班倒循环（早 8–16 / 中 16–24 / 夜 0–8）", "每天固定轮转早、中、夜班，适合医护/制造/客服排班"),
        ShiftTemplate("night", "夜班值守（20:00–次日 04:00）", "跨夜班次，结束时间自动顺延到第二天凌晨"),
        ShiftTemplate("size_week", "大小周（周一至五 09–18 + 单周周六 09:30–18）", "单周休一天、双周双休，自动识别单周周六")
    )

    private val hmFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

    private fun cleanWeekdays(wd: Set<Int>): Set<Int> = wd.filter { it in 1..7 }.toSet()

    /** 计算某一天按模板应上的班次（start, end）列表；休息日为 null 或空列表。 */
    private fun slotsForDay(tid: String, d: LocalDate, startDate: LocalDate, weekdays: Set<Int>): List<Triple<String, String, String>> {
        val daysSince = java.time.temporal.ChronoUnit.DAYS.between(startDate, d)
        if (daysSince < 0) return emptyList()
        val wd = d.dayOfWeek.value
        val weekIndex = (daysSince / 7L).toInt() // 0 = 起始周（单周），1 = 下一周（双周）
        return when (tid) {
            "std_lunch" -> if (wd in weekdays) listOf(
                Triple("工作时段（上午）", "09:00", "12:00"),
                Triple("工作时段（下午）", "13:00", "18:00")
            ) else emptyList()
            "std_full" -> if (wd in weekdays) listOf(Triple("标准工作时段", "09:00", "18:00")) else emptyList()
            "internet" -> if (wd in weekdays) listOf(Triple("弹性工作时段", "10:00", "19:30")) else emptyList()
            "two_shift" -> if (wd in weekdays) {
                if (weekIndex % 2 == 0) listOf(Triple("早班", "08:00", "16:00")) else listOf(Triple("晚班", "14:00", "22:00"))
            } else emptyList()
            "three_shift" -> when ((daysSince % 3L).toInt()) {
                0 -> listOf(Triple("三班倒·早班", "08:00", "16:00"))
                1 -> listOf(Triple("三班倒·中班", "16:00", "00:00"))
                else -> listOf(Triple("三班倒·夜班", "00:00", "08:00"))
            }
            "night" -> if (wd in weekdays) listOf(Triple("夜班值守", "20:00", "04:00")) else emptyList()
            "size_week" -> when {
                wd in setOf(1, 2, 3, 4, 5) -> listOf(Triple("大小周工作日", "09:00", "18:00"))
                wd == 6 && weekIndex % 2 == 0 -> listOf(Triple("大小周·单周周六班", "09:30", "18:00"))
                else -> emptyList()
            }
            else -> if (wd in weekdays) listOf(Triple("工作班次", "09:00", "18:00")) else emptyList()
        }
    }

    /** 展开模板为 [startDate, startDate + days) 的工作进程（带 itemKind=process 与 endTime）。 */
    fun expandTemplate(
        templateId: String,
        startDate: LocalDate,
        days: Int,
        weekdays: Set<Int> = TEMPLATES.firstOrNull { it.id == templateId }?.defaultWeekdays ?: setOf(1, 2, 3, 4, 5)
    ): List<TaskItem> {
        val wd = cleanWeekdays(weekdays)
        val n = days.coerceIn(1, 60)
        val out = ArrayList<TaskItem>()
        for (i in 0 until n) {
            val d = startDate.plusDays(i.toLong())
            for ((title, st, en) in slotsForDay(templateId, d, startDate, wd)) {
                val cross = isCrossMidnight(st, en)
                val note = if (cross) "工作作息班次；跨夜至次日 $en；时段 $st–$en" else "工作作息班次；时段 $st–$en"
                out.add(
                    TaskItem(
                        id = "work_${d}_$st" .hashCode().toString(16) + "_" + title.hashCode().toString(16),
                        title = title,
                        type = TaskType.TASK,
                        date = d.toString(),
                        time = st,
                        endTime = en,
                        itemKind = ProcessSchedule.KIND_PROCESS,
                        isDeadline = false,
                        remindMinutes = 30,
                        note = note,
                        source = "work_schedule",
                        confidence = 100
                    )
                )
            }
        }
        return out
    }

    fun isCrossMidnight(start: String, end: String): Boolean {
        val s = ProcessSchedule.normalizeHm(start) ?: return false
        val e = ProcessSchedule.normalizeHm(end) ?: return false
        val st = LocalTime.parse(s); val en = LocalTime.parse(e)
        return !en.isAfter(st)
    }

    /** 用户自填一条每日班次（可指定星期集合），展开为未来 days 天的进程。 */
    fun expandCustom(title: String, start: String, end: String, startDate: LocalDate, days: Int, weekdays: Set<Int>): List<TaskItem> {
        val st = ProcessSchedule.normalizeHm(start) ?: return emptyList()
        val en = ProcessSchedule.normalizeHm(end) ?: return emptyList()
        val wd = cleanWeekdays(weekdays).ifEmpty { setOf(1, 2, 3, 4, 5) }
        val t = title.trim().ifBlank { "工作班次" }.take(20)
        val cross = isCrossMidnight(st, en)
        val out = ArrayList<TaskItem>()
        for (i in 0 until days.coerceIn(1, 60)) {
            val d = startDate.plusDays(i.toLong())
            if (d.dayOfWeek.value !in wd) continue
            out.add(
                TaskItem(
                    id = "wkc_${d}_$st".hashCode().toString(16) + "_" + i,
                    title = t,
                    type = TaskType.TASK,
                    date = d.toString(),
                    time = st,
                    endTime = en,
                    itemKind = ProcessSchedule.KIND_PROCESS,
                    isDeadline = false,
                    remindMinutes = 30,
                    note = (if (cross) "自定义班次（跨夜至次日 $en）；" else "自定义班次；") + "时段 $st–$en",
                    source = "work_schedule",
                    confidence = 100
                )
            )
        }
        return out
    }

    private val DATE_FULL_RE = Regex("(\\d{4})[-/.年](\\d{1,2})[-/.月](\\d{1,2})")
    private val DATE_MD_RE = Regex("(?<!\\d)(\\d{1,2})月(\\d{1,2})[日号]")
    private val WD_RE = Regex("(?:周|星期|礼拜)([一二三四五六日天1-7])")
    private val RANGE_RE = Regex("(\\d{1,2}):(\\d{2})\\s*(?:[-–—~～]|到|至)\\s*(?:次日\\s*)?(\\d{1,2}):(\\d{2})")

    private fun wdOf(ch: Char): Int? = when (ch) {
        '一', '1' -> 1; '二', '2' -> 2; '三', '3' -> 3; '四', '4' -> 4
        '五', '5' -> 5; '六', '6' -> 6; '日', '天', '7' -> 7; else -> null
    }

    /** 解析粘贴的排班文字（每行一条或多行混排），返回去重后的工作进程。 */
    fun parseShiftText(text: String, today: LocalDate = LocalDate.now()): List<TaskItem> {
        val out = LinkedHashMap<String, TaskItem>()
        val lines = text.lines().map { it.trim() }.filter { it.isNotBlank() }
        for (line in lines) {
            val ranges = RANGE_RE.findAll(line).toList()
            if (ranges.isEmpty()) continue
            val date: LocalDate? = when {
                DATE_FULL_RE.containsMatchIn(line) -> {
                    val m = DATE_FULL_RE.find(line)!!
                    runCatching { LocalDate.of(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt()) }.getOrNull()
                }
                DATE_MD_RE.containsMatchIn(line) -> {
                    val m = DATE_MD_RE.find(line)!!
                    runCatching {
                        val cand = LocalDate.of(today.year, m.groupValues[1].toInt(), m.groupValues[2].toInt())
                        if (cand.isBefore(today)) cand.plusYears(1) else cand
                    }.getOrNull()
                }
                line.contains("后天") -> today.plusDays(2)
                line.contains("明天") -> today.plusDays(1)
                line.contains("今天") || line.contains("今日") -> today
                WD_RE.containsMatchIn(line) -> {
                    val w = wdOf(WD_RE.find(line)!!.groupValues[1].first())
                    if (w != null) {
                        val delta = (w - today.dayOfWeek.value).let { if (it <= 0) it + 7 else it }
                        today.plusDays(delta.toLong())
                    } else null
                }
                else -> null
            } ?: continue

            for (r in ranges) {
                val st = ProcessSchedule.normalizeHm("${r.groupValues[1].toInt()}:${r.groupValues[2]}") ?: continue
                val en = ProcessSchedule.normalizeHm("${r.groupValues[3].toInt()}:${r.groupValues[4]}") ?: continue
                val clean = line
                    .replace(DATE_FULL_RE, " ").replace(DATE_MD_RE, " ").replace(WD_RE, " ").replace(RANGE_RE, " ")
                    .replace(Regex("今天|明天|后天|今日|次日|早上|上午|下午|晚上|凌晨"), " ")
                    .replace(Regex("[：:，,。；;、（）()]"), " ")
                    .trim()
                val label = when {
                    clean.contains("早班") -> "早班"
                    clean.contains("中班") -> "中班"
                    clean.contains("晚班") -> "晚班"
                    clean.contains("夜班") -> "夜班"
                    clean.contains("白班") -> "白班"
                    clean.contains("值班") -> "值班班次"
                    clean.isNotBlank() -> clean.take(12)
                    else -> "工作班次"
                }
                val cross = isCrossMidnight(st, en)
                val title = if (label.startsWith("工作") || label.endsWith("班")) label else "$label 工作班"
                val key = "$date|$st|$en|$title"
                out[key] = TaskItem(
                    id = ("wsp_" + key.hashCode().toUInt().toString(16)),
                    title = title.take(20),
                    type = TaskType.TASK,
                    date = date.toString(),
                    time = st,
                    endTime = en,
                    itemKind = ProcessSchedule.KIND_PROCESS,
                    isDeadline = false,
                    remindMinutes = 30,
                    note = (if (cross) "跨夜至次日 $en；" else "排班文字解析；") + "时段 $st–$en",
                    source = "work_schedule",
                    confidence = 96
                )
            }
        }
        return out.values.sortedWith(compareBy({ it.date }, { it.time })).toList()
    }

    /** 工作作息摘要列表（供 UI 展示未来已排工作进程）。 */
    fun summaryLine(t: TaskItem): String {
        val endLbl = ProcessSchedule.endShortLabel(t) ?: (t.endTime ?: "")
        val cross = if (endLbl.startsWith("次日")) "（跨夜次日结束）" else ""
        return "${t.title} · ${t.time ?: "全天"} 至 $endLbl$cross"
    }
}
