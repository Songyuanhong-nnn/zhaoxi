package com.zhaoxi.app.parser

import com.zhaoxi.app.ai.KbOcr
import com.zhaoxi.app.data.Course
import com.zhaoxi.app.data.TaskStore
import kotlin.math.abs

/**
 * 课表图片的网格重建：离线 OCR 只给出「文字 + 像素框」，这里按坐标还原
 * 「周一~周日（列）× 第 1~12 节（行）」的表格结构，再把每格文字拆成 课程名 / 周次 / 地点 / 教师。
 *
 * 兜底：识别不到表头（不是网格课表）时返回空列表，由 KbOcr.coursesFrom(text) 按纯文本行解析。
 */
object TimetableParser {

    data class BoxLine(val text: String, val left: Int, val top: Int, val right: Int, val bottom: Int) {
        val cx: Float get() = (left + right) / 2f
        val cy: Float get() = (top + bottom) / 2f
        val width: Int get() = right - left
        val height: Int get() = bottom - top
    }

    private data class DayCol(val weekday: Int, val cx: Float)
    private data class Band(val sp: Int, val ep: Int, val top: Int, val bottom: Int) {
        val cy: Float get() = (top + bottom) / 2f
    }

    private val cnDays = mapOf(
        '一' to 1, '二' to 2, '三' to 3, '四' to 4, '五' to 5, '六' to 6, '日' to 7, '天' to 7
    )
    private val WEEK_RE = Regex("(?:周|星期|礼拜)\\s*([一二三四五六日天])|\\b(Mon|Tue|Wed|Thu|Fri|Sat|Sun)\\b", RegexOption.IGNORE_CASE)
    private val PERIOD_RE = Regex("^(?:第)?\\s*(\\d{1,2})\\s*(?:[-~—–－至到]\\s*(\\d{1,2}))?\\s*节$")
    private val PERIOD_IN_CELL_RE = Regex("(?:第)?\\s*(\\d{1,2})\\s*[-~—–－至到]\\s*(\\d{1,2})\\s*节")
    private val WEEK_TOKEN_RE = Regex("(?:第)?\\s*([0-9]{1,2}(?:\\s*[-~—–－,，、]\\s*[0-9]{1,2})*)\\s*周\\s*(?:[（(\\[【]?\\s*(单|双)\\s*[）)\\]】]?)?")

    /** 全角数字/字母转半角 + 常见 OCR 数字混淆（仅数字串内 O→0、l/I→1）。 */
    fun normalizeText(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            val code = ch.code
            when {
                code in 0xFF10..0xFF19 -> sb.append(('0'.code + (code - 0xFF10)).toChar()) // ０-９
                code in 0xFF21..0xFF3A -> sb.append(('A'.code + (code - 0xFF21)).toChar()) // Ａ-Ｚ
                code in 0xFF41..0xFF5A -> sb.append(('a'.code + (code - 0xFF41)).toChar()) // ａ-ｚ
                code == 0xFF0D || code == 0x2013 || code == 0x2014 || code == 0x2015 -> sb.append('-')
                code == 0xFF5E -> sb.append('~')
                ch == '　' -> sb.append(' ')
                else -> sb.append(ch)
            }
        }
        var s = sb.toString().replace(Regex("[ \\t]+"), " ").trim()
        // 「1O2」→「102」：只在数字之间修正常见混淆
        s = Regex("(?<=[0-9])[Oo](?=[0-9])").replace(s, "0")
        s = Regex("(?<=[0-9])[lI|](?=[0-9])").replace(s, "1")
        return s
    }

    /** 统一入口：先按「星期在列、节次在行」解析；不行再交换 x/y 轴按「星期在行、节次在列」（竖表 / 转置课表）解析。 */
    fun parse(rawLines: List<BoxLine>): List<Course> {
        val lines = rawLines.mapNotNull { l ->
            val t = normalizeText(l.text)
            if (t.isBlank()) null else l.copy(text = t)
        }
        val normal = parseOriented(lines)
        if (normal.isNotEmpty()) return normal
        // 交换坐标轴：把「周一 / 周二」竖着列的课程表转回上面那种结构再解析一次
        val swapped = lines.map {
            BoxLine(it.text, left = it.top, top = it.left, right = it.bottom, bottom = it.right)
        }
        return parseOriented(swapped)
    }

    private fun parseOriented(lines: List<BoxLine>): List<Course> {
        if (lines.size < 4) return emptyList()

        val days = detectDayColumns(lines) ?: return emptyList()
        if (days.size < 3) return emptyList()
        val bands = detectPeriodBands(lines, days) ?: return emptyList()
        if (bands.size < 2) return emptyList()

        val sortedDays = days.sortedBy { it.cx }
        val gap = if (sortedDays.size >= 2) {
            (1 until sortedDays.size).map { sortedDays[it].cx - sortedDays[it - 1].cx }.sorted()[sortedDays.size / 2 - 1]
        } else 100f
        val headerBottom = (wkHeaderTop(lines) + 24).toInt()

        // 非表头、非节次标签的候选课程文字行
        data class CourseLine(val line: BoxLine, val col: Int)
        val courseLines = mutableListOf<CourseLine>()
        for (l in lines) {
            if (l.top <= headerBottom) continue
            if (PERIOD_RE.matches(l.text) && l.cx < sortedDays.first().cx - gap * 0.4f) continue
            val nearest = sortedDays.indices.minByOrNull { abs(sortedDays[it].cx - l.cx) } ?: continue
            val dist = abs(sortedDays[nearest].cx - l.cx)
            if (dist > gap * 0.68f) continue
            // 只保留在表格纵向范围内的行（忽略页眉页脚）
            if (l.cy < bands.first().top - 20 || l.cy > bands.last().bottom + 30) continue
            courseLines.add(CourseLine(l, nearest))
        }
        if (courseLines.isEmpty()) return emptyList()

        val lineGap = bands.map { it.bottom - it.top }.average().toFloat().let { maxOf(12f, it * 0.45f) }
        val out = mutableListOf<Course>()

        for (col in sortedDays.indices) {
            val colLines = courseLines.filter { it.col == col }.map { it.line }.sortedBy { it.top }
            if (colLines.isEmpty()) continue
            val blocks = mutableListOf<MutableList<BoxLine>>()
            for (l in colLines) {
                val cur = blocks.lastOrNull()
                if (cur != null && l.top - cur.last().bottom <= lineGap) cur.add(l)
                else blocks.add(mutableListOf(l))
            }
            for (block in blocks) {
                val top = block.minOf { it.top }
                val bottom = block.maxOf { it.bottom }
                // 与节次行求纵向重叠：得到默认起止节次
                val hit = bands.filter { b ->
                    overlap(top, bottom, b.top, b.bottom) >= 0.28f * minOf(bottom - top, b.bottom - b.top).coerceAtLeast(1)
                }.ifEmpty { listOf(bands.minByOrNull { abs(it.cy - (top + bottom) / 2f) }!!) }
                val sp0 = hit.minOf { it.sp }.coerceIn(1, 14)
                val ep0 = hit.maxOf { it.ep }.coerceIn(sp0, 14)
                val c = parseCell(block, sortedDays[col].weekday, sp0, ep0) ?: continue
                out.add(c)
            }
        }
        return out.distinctBy { "${it.name}|${it.weekday}|${it.startPeriod}|${it.endPeriod}|${it.weeks}|${it.place}" }
    }

    private fun overlap(a1: Int, a2: Int, b1: Int, b2: Int): Float {
        val h = minOf(a2, b2) - maxOf(a1, b1)
        return if (h > 0) h.toFloat() else 0f
    }

    private fun wkHeaderTop(lines: List<BoxLine>): Int {
        var top = Int.MAX_VALUE
        for (l in lines) {
            if (l.text.length <= 40 && WEEK_RE.containsMatchIn(l.text)) {
                val n = WEEK_RE.findAll(l.text).count()
                if (n >= 1) top = minOf(top, l.top)
            }
        }
        return if (top == Int.MAX_VALUE) 0 else top
    }

    /** 从表头行（可能是一整行「周一 周二 …」或 7 个独立格子）识别星期列中心。 */
    private fun detectDayColumns(lines: List<BoxLine>): List<DayCol>? {
        data class Tok(val weekday: Int, val cx: Float, val top: Int, val lineTextLen: Int)
        val toks = mutableListOf<Tok>()
        for (l in lines) {
            if (l.text.length > 60) continue
            val ms = WEEK_RE.findAll(l.text).toList()
            if (ms.isEmpty()) continue
            // 单行里出现多个「周X」：按文字比例估算每个词的 x 中心
            for (m in ms) {
                val wd = weekdayOfToken(m)
                if (wd == null) continue
                val ratio = if (l.text.isEmpty()) 0.5f else ((m.range.first + m.value.length / 2f) / l.text.length)
                val cx = l.left + l.width * ratio
                toks.add(Tok(wd, cx, l.top, l.text.length))
            }
        }
        if (toks.isEmpty()) return null
        // 选「覆盖星期最多」且最靠上的那一横排（容忍同一行 OCR 框上下差 20px）
        val sorted = toks.sortedBy { it.top }
        var best: List<Tok> = emptyList()
        for (seed in sorted) {
            val group = sorted.filter { abs(it.top - seed.top) <= 26 }.distinctBy { it.weekday }
            if (group.size > best.size || (group.size == best.size && group.isNotEmpty() && group.minOf { it.top } < best.minOfOrNull { it.top } ?: Int.MAX_VALUE)) {
                best = group
            }
        }
        if (best.size < 3) return null
        val cols = mutableListOf<DayCol>()
        for (wd in 1..7) {
            val same = toks.filter { it.weekday == wd && (best.any { b -> b.weekday == wd }) && abs(it.top - best.first { b -> b.weekday == wd }.top) <= 26 }
            if (same.isEmpty()) continue
            cols.add(DayCol(wd, same.map { it.cx }.average().toFloat()))
        }
        return cols.sortedBy { it.cx }
    }

    private fun weekdayOfToken(m: MatchResult): Int? {
        val cn = m.groupValues[1]
        if (cn.isNotEmpty()) return cnDays[cn.first()]
        return when (m.groupValues[2].lowercase().take(3)) {
            "mon" -> 1; "tue" -> 2; "wed" -> 3; "thu" -> 4; "fri" -> 5; "sat" -> 6; "sun" -> 7; else -> null
        }
    }

    /** 左侧「1-2节 / 3-4节 / 第5节 / 1」等节次标签 → 行的纵向区间。 */
    private fun detectPeriodBands(lines: List<BoxLine>, days: List<DayCol>): List<Band>? {
        val sortedDays = days.sortedBy { it.cx }
        val gap = (1 until sortedDays.size).map { sortedDays[it].cx - sortedDays[it - 1].cx }.sorted().firstOrNull() ?: 100f
        val leftLimit = sortedDays.first().cx - gap * 0.35f
        val out = mutableListOf<Band>()
        for (l in lines) {
            if (l.cx > leftLimit) continue
            if (l.text.length > 16) continue
            val t = l.text.replace(" ", "")
            val m = Regex("(\\d{1,2})(?:[-~—–－至到](\\d{1,2}))?节").find(t)
            val m2 = PERIOD_RE.matchEntire(t)
            val (a, b) = when {
                m != null -> (m.groupValues[1].toIntOrNull() ?: continue) to (m.groupValues[2].toIntOrNull() ?: m.groupValues[1].toIntOrNull() ?: continue)
                m2 != null -> (m2.groupValues[1].toIntOrNull() ?: continue) to (m2.groupValues[2].toIntOrNull() ?: m2.groupValues[1].toIntOrNull() ?: continue)
                t.matches(Regex("\\d{1,2}")) -> t.toInt() to t.toInt()
                else -> continue
            }
            if (a !in 1..14 || b !in a..14) continue
            out.add(Band(a, b, l.top, l.bottom))
        }
        if (out.size < 2) return null
        return out.sortedBy { it.top }
    }

    // ------------------------------------------------------------ 单格解析

    private fun parseCell(block: List<BoxLine>, weekday: Int, spDefault: Int, epDefault: Int): Course? {
        val raw = block.joinToString("\n") { it.text }.trim()
        if (raw.isBlank()) return null
        // 纯节次标签/杂讯
        if (block.all { it.text.trim().matches(Regex("[\\d\\s\\-~—–－节.]+")) }) return null

        var sp = spDefault
        var ep = epDefault
        PERIOD_IN_CELL_RE.find(raw)?.let {
            val a = it.groupValues[1].toIntOrNull()
            val b = it.groupValues[2].toIntOrNull()
            if (a != null && b != null && a in 1..14 && b in a..14) { sp = a; ep = b }
        }

        // 周次
        val weekParts = mutableListOf<String>()
        var parity: String? = null
        WEEK_TOKEN_RE.findAll(raw).forEach { m ->
            val token = m.value
            val w = KbOcr.weeksOf(token)
            if (w.isNotBlank()) weekParts.add(w)
            val p = m.groupValues[2].ifBlank { null }
            if (p != null) parity = p
        }
        if (weekParts.isEmpty()) {
            if (raw.contains("单周")) { weekParts.add(KbOcr.weeksOf("单周")); parity = "单" }
            else if (raw.contains("双周")) { weekParts.add(KbOcr.weeksOf("双周")); parity = "双" }
        }
        val weeks = if (parity != null) filterParity(weekParts.joinToString(","), parity!!) else weekParts.joinToString(",")

        // 地点（先看标签，再看「理工楼302 / A302 / 1教302」这类独立行）
        val placeLabel = Regex("(?:上课地点|地点|教室)\\s*[:：]?\\s*([^\\s\\n]{2,20})").find(raw)?.groupValues?.get(1)?.trim().orEmpty()
        val teacherLabel = Regex("(?:任课教师|授课教师|教师|老师)\\s*[:：]?\\s*([\\u4e00-\\u9fa5]{2,4})").find(raw)?.groupValues?.get(1)?.trim().orEmpty()

        val noiseLines = mutableListOf<String>()
        var place = placeLabel
        var teacher = teacherLabel

        fun looksLikePlace(s0: String): Boolean {
            val s = s0.replace(" ", "")
            if (s.length < 3 || s.length > 18) return false
            if (s.contains("周") || s.contains("节") || s.contains("老师") || s.contains("教师")) return false
            if (Regex("^[A-Za-z]{0,3}\\d{1,4}(?:[-－]\\d{1,4})?$").matches(s)) return true
            if (Regex(".*(?:楼|馆|室|机房|教室|校区|操场|体育场|中心|基地).*").containsMatchIn(s) && Regex("\\d").containsMatchIn(s)) return true
            if (Regex("^\\d{1,2}号?楼.*").matches(s)) return true
            if (Regex("^[\\u4e00-\\u9fa5]{1,6}\\d{2,4}$").matches(s) && !s.contains("学期") && !s.contains("级")) return true
            return false
        }
        fun looksLikeTeacher(s0: String): Boolean {
            val s = s0.replace(" ", "")
            return Regex("^[\\u4e00-\\u9fa5]{1,4}(?:老师|教授|讲师|副教授|助教)$").matches(s)
        }

        val nameParts = mutableListOf<String>()
        for (l in block) {
            var s = l.text.trim()
            if (s.isBlank()) continue
            if (PERIOD_IN_CELL_RE.containsMatchIn(s) && s.replace(PERIOD_IN_CELL_RE, "").isBlank()) continue
            if (WEEK_TOKEN_RE.containsMatchIn(s) && WEEK_TOKEN_RE.findAll(s).sumOf { it.value.length } >= s.replace(" ", "").length - 2) continue
            if (Regex("^(?:单周|双周|单周课|双周课)$").matches(s.replace(" ", ""))) continue
            // 去掉行内标签
            val labPlace = Regex("^(?:上课地点|地点|教室)\\s*[:：]\\s*(.+)$").matchEntire(s)
            if (labPlace != null) { if (place.isBlank()) place = labPlace.groupValues[1].trim(); continue }
            val labTeacher = Regex("^(?:任课教师|授课教师|教师|老师)\\s*[:：]\\s*(.+)$").matchEntire(s)
            if (labTeacher != null) { if (teacher.isBlank()) teacher = labTeacher.groupValues[1].trim(); continue }
            val labName = Regex("^(?:课程名称|课程|科目)\\s*[:：]\\s*(.+)$").matchEntire(s)
            if (labName != null) { s = labName.groupValues[1].trim() }
            if (looksLikeTeacher(s)) { if (teacher.isBlank()) teacher = s.replace(Regex("(老师|教授|讲师|副教授|助教)$"), ""); continue }
            if (place.isBlank() && looksLikePlace(s)) { place = s; continue }
            // 去掉行内周次/节次残留
            var cleaned = WEEK_TOKEN_RE.replace(s, " ")
            cleaned = PERIOD_IN_CELL_RE.replace(cleaned, " ")
            cleaned = cleaned.replace(Regex("[（(【\\[][^）)】\\]]*[）)】\\]]"), " ")
            cleaned = cleaned.replace(Regex("的?(?:单周|双周)课?"), " ")
            cleaned = cleaned.trim().trim(',', '，', '、', ';', '；', ':', '：', '.', '。', '/')
            if (cleaned.isNotBlank() && !cleaned.matches(Regex("[\\d\\s\\-—~.%]+"))) nameParts.add(cleaned)
            else if (cleaned.isNotBlank()) noiseLines.add(cleaned)
        }

        var name = nameParts.joinToString("").replace(Regex("\\s+"), " ").trim()
        // 行内混入了地点/周次：再剔一次
        if (place.isNotBlank() && name.contains(place)) name = name.replace(place, "").trim()
        name = name.trim('，', ',', '、', '的', ' ', '—', '-').take(20)
        if (name.isBlank()) {
            name = raw.lineSequence().firstOrNull { it.isNotBlank() }?.take(20) ?: return null
        }
        val kind = if (Regex("实验|上机|实训|实践|课设").containsMatchIn(name)) "实验" else "讲课"
        return Course(
            id = TaskStore.newId("c"), name = name, weekday = weekday,
            startPeriod = sp, endPeriod = ep, weeks = weeks,
            place = place.take(20), teacher = teacher.take(12), kind = kind
        )
    }

    private fun filterParity(weeksCsv: String, parity: String): String {
        if (weeksCsv.isBlank()) return ""
        val nums = sortedSetOf<Int>()
        for (part in weeksCsv.split(',', '，', '、')) {
            val p = part.trim(); if (p.isEmpty()) continue
            val r = Regex("^(\\d{1,2})\\s*[-~—–－]\\s*(\\d{1,2})$").matchEntire(p)
            if (r != null) {
                val a = r.groupValues[1].toIntOrNull() ?: continue
                val b = r.groupValues[2].toIntOrNull() ?: continue
                for (i in a..b) if (i in 1..30) nums.add(i)
            } else p.toIntOrNull()?.let { if (it in 1..30) nums.add(it) }
        }
        val filtered = nums.filter { if (parity == "单") it % 2 == 1 else it % 2 == 0 }
        return filtered.joinToString(",")
    }
}
