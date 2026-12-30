package com.zhaoxi.app.ai

import com.zhaoxi.app.data.Course
import com.zhaoxi.app.data.ExamTicket
import com.zhaoxi.app.data.TaskStore
import org.json.JSONArray
import org.json.JSONObject

/**
 * 课表 / 准考证的关键词识别：模型负责「看图→出文字或 JSON」，这里负责把文字稳定地落成结构化课程与考试。
 *
 * 设计原则：
 *  - 敏感信息本地处理：图片在本机先被用户涂抹遮罩（姓名、准考证号、身份证号），只上传遮罩后的位图；
 *  - 关键词兜底：即使模型只返回了纯文本（而不是 JSON），也能按「周次 / 星期 / 节次 / 地点」等关键词拆出来；
 *  - 识别结果可复核：草稿先展示给用户确认，再写入数据层。
 */
object KbOcr {

    /** 课表识别的提示词：只要求输出 JSON 数组。 */
    const val COURSE_PROMPT = """
请从这张课程表图片中提取每一门课程，只输出一个 JSON 数组，不要任何解释或 Markdown 代码块。每个元素格式：
{"name":"课程名","weekday":1,"startPeriod":1,"endPeriod":2,"weeks":"1-16","place":"教室","teacher":""}
要求：
1. weekday 为 1-7（周一=1，周日=7）；startPeriod / endPeriod 为第几节课（1 起，如"1-2节"写作 1 和 2）。
2. 周次写成 "1-16" 或 "1,3,5,7-9"；图中没写周次则留空字符串（表示每周）。
3. 地点、教师若无法辨认留空字符串，不要编造。
4. 同一个格子里的多门课要分别输出。
"""

    /** 准考证关键词提示词（纯文本兜底 + JSON 一起要，避免小模型只吐自然语言）。 */
    const val EXAM_PROMPT = """
请从这张准考证图片中提取考试信息。优先输出一个 JSON 对象：
{"subject":"科目名称","date":"YYYY-MM-DD","startTime":"HH:mm","endTime":"HH:mm","place":"考场","seatNo":"座位号","ticketNo":""}
要求：
1. 日期统一 YYYY-MM-DD；时间 24 小时制 HH:mm；无法确定的字段留空字符串，不要编造。
2. 准考证号（ticketNo）一律留空：本应用不保存、不上传准考证号。
3. 如果无法输出 JSON，就按「科目：… 时间：… 地点：… 座位：…」四行纯文本给出。
"""

    private val WEEKDAY_NAMES = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

    /** 把 "周一" / "星期一" / "礼拜天" / "Mon" 等归一为 1..7。 */
    fun weekdayOf(text: String): Int? {
        val t = text.trim().lowercase()
        WEEKDAY_NAMES.forEachIndexed { i, n -> if (t.contains(n)) return i + 1 }
        val m = Regex("(?:星期|周|礼拜)([一二三四五六日天])").find(text) ?: return null
        val ch = m.groupValues[1]
        return when (ch) {
            "一" -> 1; "二" -> 2; "三" -> 3; "四" -> 4; "五" -> 5; "六" -> 6; else -> 7
        }
    }

    /** 节次：支持 "1-2节"、"3~4"、"第5,6节"、"1-4节"、"7-8" 等写法。 */
    fun periodsOf(text: String): Pair<Int, Int>? {
        val m = Regex("(?:第)?\\s*(\\d{1,2})\\s*(?:[-~—至到,，、]\\s*(\\d{1,2}))?\\s*节").find(text)
        if (m != null) {
            val a = m.groupValues[1].toIntOrNull() ?: return null
            val b = m.groupValues[2].toIntOrNull() ?: a
            if (a in 1..14 && b in a..14) return a to b
        }
        val m2 = Regex("(\\d{1,2})\\s*[-~—]\\s*(\\d{1,2})").find(text)
        if (m2 != null) {
            val a = m2.groupValues[1].toIntOrNull() ?: return null
            val b = m2.groupValues[2].toIntOrNull() ?: return null
            if (a in 1..14 && b in a..14) return a to b
        }
        return null
    }

    /** 周次：支持 "1-16周"、"1,3,5周"、"单周"、"双周"、"1-8周,10-16周"。 */
    fun weeksOf(text: String): String {
        val parts = mutableListOf<String>()
        Regex("(\\d{1,2})\\s*[-~—–－]\\s*(\\d{1,2})\\s*周").findAll(text).forEach { parts.add("${it.groupValues[1]}-${it.groupValues[2]}") }
        Regex("(\\d{1,2}(?:\\s*[,，、]\\s*\\d{1,2})+)\\s*周").findAll(text).forEach { m ->
            m.groupValues[1].split(',', '，', '、').map { it.trim() }.filter { it.isNotEmpty() }.forEach { parts.add(it) }
        }
        if (parts.isEmpty()) {
            Regex("第?\\s*(\\d{1,2})\\s*周").findAll(text).forEach { parts.add(it.groupValues[1]) }
        }
        val odd = text.contains("单周") || Regex("[（(\\s]\\s*单\\s*[）)]").containsMatchIn(text)
        val even = text.contains("双周") || Regex("[（(\\s]\\s*双\\s*[）)]").containsMatchIn(text)
        if (parts.isEmpty() && odd) return "1,3,5,7,9,11,13,15"
        if (parts.isEmpty() && even) return "2,4,6,8,10,12,14,16"
        if (parts.isEmpty()) return ""
        if (odd || even) {
            val nums = sortedSetOf<Int>()
            parts.forEach { part ->
                val r = Regex("^(\\d{1,2})-(\\d{1,2})$").matchEntire(part)
                if (r != null) {
                    val a = r.groupValues[1].toInt(); val b = r.groupValues[2].toInt()
                    for (i in a..b) if (i in 1..30) nums.add(i)
                } else part.toIntOrNull()?.let { if (it in 1..30) nums.add(it) }
            }
            val filtered = nums.filter { if (odd) it % 2 == 1 else it % 2 == 0 }
            return filtered.joinToString(",")
        }
        return parts.distinct().joinToString(",")
    }


    /** JSON 里的周次可能是 "1-16" 也可能是 "单周 / 1-16周"：统一归一。 */
    private fun normalizeWeeks(raw: String): String {
        if (raw.isBlank()) return ""
        if (raw.contains("单周") || raw.contains("双周") || raw.contains("周")) return weeksOf(raw)
        return raw
    }

    /** 解析模型返回的课程 JSON 数组；容忍 ```json 包裹与前后说明文字。 */
    fun parseCourses(raw: String): List<Course> {
        val a = raw.indexOf('[')
        val b = raw.lastIndexOf(']')
        if (a < 0 || b <= a) return emptyList()
        val out = mutableListOf<Course>()
        runCatching {
            val arr = JSONArray(raw.substring(a, b + 1))
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val name = o.optString("name", "").trim()
                if (name.isBlank()) continue
                val wd = o.optInt("weekday", 0).let { if (it in 1..7) it else weekdayOf(o.optString("weekday", "")) ?: 1 }
                // 模型可能把节次写成数字，也可能写成 "5-6节"：两种都接住
                val spRaw = o.opt("startPeriod")
                val epRaw = o.opt("endPeriod")
                val pair: Pair<Int, Int> = if (spRaw is Number) {
                    val a = spRaw.toInt()
                    a to ((epRaw as? Number)?.toInt() ?: a)
                } else {
                    periodsOf("${spRaw}节") ?: periodsOf("${epRaw}") ?: (1 to 2)
                }
                val sp = pair.first.coerceIn(1, 12)
                val ep = pair.second.coerceIn(sp, 12)
                out.add(
                    Course(
                        id = TaskStore.newId("c"), name = name.take(20), weekday = wd,
                        startPeriod = sp, endPeriod = ep,
                        weeks = normalizeWeeks(o.optString("weeks", "").trim()),
                        place = o.optString("place", "").trim().take(20),
                        teacher = o.optString("teacher", "").trim().take(12),
                        kind = if (name.contains("实验")) "实验" else "讲课"
                    )
                )
            }
        }
        return out
    }

    /**
     * 纯文本行兜底：一行里同时出现「星期信息」和「节次」时，按关键词切出课程名与地点。
     * 例：「高等数学 周一 1-2节 1-16周 理工楼302 张老师」。
     */
    fun parseCoursesFromLines(raw: String): List<Course> {
        val out = mutableListOf<Course>()
        raw.lines().map { it.trim() }.filter { it.length in 4..80 }.forEach { line ->
            val wd = weekdayOf(line) ?: return@forEach
            val (sp, ep) = periodsOf(line) ?: return@forEach
            val weeks = weeksOf(line)
            val place = Regex("(?:地点|教室|教室[:：]?)?\\s*([\\u4e00-\\u9fa5A-Za-z0-9]+(?:楼|教室|馆|室|中心)[A-Za-z0-9-]*)").find(line)?.groupValues?.get(1).orEmpty()
            val name = line
                .replace(Regex("(?:星期|周|礼拜)[一二三四五六日天]"), " ")
                .replace(Regex("(?:第)?\\s*\\d{1,2}\\s*(?:[-~—至到,，、]\\s*\\d{1,2})?\\s*节"), " ")
                .replace(Regex("\\d{1,2}(?:\\s*[-~—]\\s*\\d{1,2})?(?:\\s*[,，、]\\s*\\d{1,2})*\\s*周"), " ")
                .replace(Regex("(?:单周|双周)"), " ")
                .replace(Regex("\\s+"), " ").trim()
                .substringBefore(place).trim().ifBlank { line.take(10) }
            if (name.isNotBlank()) {
                out.add(
                    Course(
                        id = TaskStore.newId("c"), name = name.take(20), weekday = wd,
                        startPeriod = sp, endPeriod = ep, weeks = weeks, place = place.take(20)
                    )
                )
            }
        }
        return out
    }

    /** 统一入口：先 JSON 后行兜底。 */
    fun coursesFrom(raw: String): List<Course> =
        parseCourses(raw).ifEmpty { parseCoursesFromLines(raw) }

    /**
     * 考试 / 准考证解析（离线 OCR 文字 → 结构化考试）。
     * 支持「考试科目：大学英语 / 考试时间：2026年12月26日 上午 9:00-11:00 / 考试地点：教A302 / 座位号：12」
     * 以及折叠成一段的文字；准考证号、身份证号、考生号一律丢弃，不入库。
     */
    /**
     * v2.9.1：准考证 / 考试安排「表格行」解析（解决只认出时间、认不出科目 / 教室 / 座号）。
     * 支持整行文本（ML Kit 把一行表格识别成一条 line）：
     *   1 2026-12-21 10:20-12:20 大学物理C 崇文3-305 53
     *   2026-12-22 10:20-12:20 生物化学（1） 弘文1-319 22
     * 一页多行 / 多场考试一并拆出；自动去掉学号、姓名等个人信息。
     */
    /**
     * PDF 直接复制/提取文字常把每个字符之间插一个空格（如「2 0 2 6 - 1 2 - 2 1  1 0 : 2 0」与「崇文3 - 3 0 5」）。
     * 先把双空格暂存，再删除数字/时间符号之间的单个空格，最后恢复双空格分隔（日期与时间段保留空格分隔）。
     */
    fun collapseDigitSpaces(s: String): String {
        fun isIsolatedDigitAt(idx: Int): Boolean {
            if (idx < 0 || idx >= s.length || s[idx] !in '0'..'9') return false
            val leftOk = idx == 0 || s[idx - 1] !in '0'..'9'
            val rightOk = idx == s.length - 1 || s[idx + 1] !in '0'..'9'
            return leftOk && rightOk
        }
        val sb = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            val ch = s[i]
            if (ch == ' ') {
                // 连续多个空格视为字段分隔，压缩成一个空格并跳过，绝不粘字
                if ((i > 0 && s[i - 1] == ' ') || (i + 1 < s.length && s[i + 1] == ' ')) {
                    sb.append(' '); i++; continue
                }
                val prev = sb.lastOrNull()
                val next = if (i + 1 < s.length) s[i + 1] else ' '
                val skip = when {
                    // 右边是独立单个数字（如 PDF 逐字空格「5 3」「1 0」），且左边是数字或连字符/冒号
                    isIsolatedDigitAt(i + 1) && (prev == null || prev in "0123456789-:") -> true
                    // 连字符/冒号后的空格（「3- 305」「10: 20」）
                    (prev == '-' || prev == ':') && next in '0'..'9' -> true
                    // 数字后紧接连字符/冒号的空格（「3 -305」「10 :20」）
                    (prev != null && prev in '0'..'9') && (next == '-' || next == ':') -> true
                    else -> false
                }
                if (!skip) sb.append(' ')
                i++; continue
            }
            sb.append(ch); i++
        }
        return sb.toString()
            .replace("  ".toRegex(), " ")
            .replace(Regex("""（\s*([\d]+)\s*）"""), "（$1）")
            .replace(Regex("""\(\s*([\d]+)\s*\)"""), "($1)")
    }

    /** 保长度归一：全角数字/冒号/连字符转半角（1 对 1 字符替换，字符串下标完全不变，方便按 range 切原文）。 */
    fun normalizeOcrChars(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            val c = ch.code
            when {
                c in 0xFF10..0xFF19 -> sb.append(('0'.code + (c - 0xFF10)).toChar())
                c in 0xFF21..0xFF3A -> sb.append(('A'.code + (c - 0xFF21)).toChar())
                c == 0xFF1A -> sb.append(':') // ：
                c == 0xFF0E || c == 0x3002 -> sb.append('.') // ． 。
                c == 0xFF0D || c == 0x2014 || c == 0x2015 || c == 0x2013 -> sb.append('-') // － — ― –
                c == 0xFF5E -> sb.append('~') // ～
                else -> sb.append(ch)
            }
        }
        var s = sb.toString()
        s = s.replace(Regex("(?<=[0-9:])[Oo](?=[0-9:])"), "0")
        s = s.replace(Regex("(?<=:)[lI](?=[0-9])"), "1").replace(Regex("(?<=[0-9])[lI](?=:)"), "1")
        s = s.replace(Regex("(?<=[0-9])[lI](?=: )"), "1")
        s = s.replace(Regex("(?<=[:：])\\s+(?=\\d)"), "") // 只用于解析匹配前副本
        return s
    }

    private val EXAM_ROW_RE = Regex(
        "(20\\d{2})\\s*[-/.年]\\s*(\\d{1,2}(?:[lI|]\\d{1,2})?)\\s*[-/.月]\\s*(\\d{1,2})\\s*[日号]?\\s+" +
            "(?:周[一二三四五六日天]\\s*)?(\\d{1,2})\\s*[:：.]\\s*(\\d{2})\\s*(?:[-~～—–－至到]|\\s+到\\s+)\\s*(\\d{1,2})\\s*[:：.]\\s*(\\d{2})"
    )
    private val ROOM_RE = Regex("""^(?:[\u4e00-\u9fa5]{1,5}[A-Za-z]?\d+(?:[-－]\d+)?|[A-Za-z0-9]{1,6}-\d{2,4}|[A-Za-z]\d+[A-Za-z0-9-]*|[\u4e00-\u9fa5]{1,8}(?:楼|室|馆|厅|场|教室)[A-Za-z0-9-]*)$""")

    /** 敏感信息去敏：学号 / 姓名 / 性别 / 班级 / 身份证 / 考生号 / 准考证号一律打码。 */
    fun desensitize(raw: String): String {
        var s = raw.replace("\r", "\n")
        val labelRe = Regex("(学号|考生号|准考证号|考号|身份证号?|姓名|性别|班级)\\s*[:：]?\\s*([^\\s\\n,，;；]+)")
        s = labelRe.replace(s) { m ->
            val value = m.groupValues[2]
            if (value.length <= 2 && m.groupValues[1] == "性别") m.value else "${m.groupValues[1]}：[已隐藏]"
        }
        // 18 位身份证 / 长考生编号（无标签时）
        s = s.replace(Regex("(?<!\\d)\\d{17}[\\dXx](?!\\d)"), "[已隐藏]")
        return s
    }

    fun parseExamRows(raw: String): List<ExamTicket> {
        val rawLines = collapseDigitSpaces(raw.replace("\r", "\n"))
        val norm = normalizeOcrChars(rawLines)
            .replace(Regex("(?<=[:：])\\s+(?=\\d)"), "")
        val text = norm
        val matches = EXAM_ROW_RE.findAll(text).toList()
        if (matches.isEmpty()) return emptyList()
        val out = mutableListOf<ExamTicket>()
        for ((i, m) in matches.withIndex()) {
            val y = m.groupValues[1].toInt(); val mo = m.groupValues[2].replace(Regex("[lI|]"), "").toIntOrNull() ?: -1; val d = m.groupValues[3].toInt()
            if (mo !in 1..12 || d !in 1..31) continue
            val date = "%04d-%02d-%02d".format(y, mo, d)
            val sh = m.groupValues[4].toInt(); val sm = m.groupValues[5].toInt()
            val eh = m.groupValues[6].toInt(); val em = m.groupValues[7].toInt()
            if (sh !in 0..23 || eh !in 0..23 || sm !in 0..59 || em !in 0..59) continue
            val tailEnd = matches.getOrNull(i + 1)?.range?.first ?: text.length
            // 先把「3 - 305」「3- 305」教室号连字符两侧空格合并成「3-305」，避免拆成「崇文3」+「305」导致座号错位成 305
            val tailRaw = text.substring(m.range.last + 1, tailEnd).trim()
            val tail = tailRaw.replace(Regex("(?<=\\d)\\s*[-－—–]\\s*(?=\\d)"), "-")
            val tokensRaw = tail.split(Regex("[\\s|｜,，;；]+")).map { it.trim() }.map { it.replace("|", "").replace("丨", "").trim() }.filter { it.isNotEmpty() && !it.matches(Regex("^[-—–]+$")) }
            // 若教室被拆成「崇文3-」+「305」，把后一个纯数字段并回教室 token
            val mergedTokens = mutableListOf<String>()
            for (tk in tokensRaw) {
                val prev = mergedTokens.lastOrNull()
                if (prev != null && prev.endsWith("-") && tk.matches(Regex("^\\d{1,4}$")) && prev.any { it in '\u4e00'..'\u9fa5' }) {
                    mergedTokens[mergedTokens.lastIndex] = prev + tk
                } else mergedTokens.add(tk)
            }
            val tokens = mergedTokens
            var place = ""
            var seat = ""
            val subjectParts = mutableListOf<String>()
            val roomIdx = tokens.indexOfFirst { ROOM_RE.matches(it) || (it.any { c -> c.isDigit() } && it.any { c -> c in "楼室馆厅场教崇文弘" } && it.length >= 3) }
            if (roomIdx >= 0) {
                val tkRoom = tokens[roomIdx].replace(Regex("\\s+"), "")
                subjectParts.addAll(tokens.subList(0, roomIdx))
                val subRoom = Regex("""([\u4e00-\u9fa5]{1,6}[A-Za-z]{0,3}\d{1,3}(?:-\d{1,4})?(?!-?\d)|[A-Za-z]\d{2,4}(?:-\d+)?)""").find(tkRoom)
                if (subRoom != null) {
                    place = subRoom.groupValues[1]
                    val prefix = tkRoom.substring(0, subRoom.range.first).trim()
                    if (prefix.isNotBlank()) subjectParts.add(0, prefix)
                } else place = tkRoom
                val after = tokens.drop(roomIdx + 1)
                seat = after.firstOrNull { it.matches(Regex("^\\d{1,4}$")) }
                    ?: Regex("(?:座号?|座位号?)[:：]?\\s*(\\d{1,4})").find(tail)?.groupValues?.get(1).orEmpty()
            } else {
                // 没有独立教室 token：在尾串里正则找教室（如「大学物理C崇文3-305 53」）
                val roomInTail = Regex("([\\u4e00-\\u9fa5]{1,5}[A-Za-z]?\\d+(?:[-－]\\d+)?|[\\u4e00-\\u9fa5]{1,8}(?:楼|室|馆|厅|场)[A-Za-z0-9-]*)").find(tail)
                if (roomInTail != null) {
                    place = roomInTail.groupValues[1]
                    val before = tail.substring(0, roomInTail.range.first).trim().replace(Regex("\\s+"), "")
                    val after = tail.substring(roomInTail.range.last + 1).trim()
                    if (before.isNotBlank()) subjectParts.add(before)
                    seat = Regex("(\\d{1,4})").find(after)?.groupValues?.get(1).orEmpty()
                } else {
                    subjectParts.addAll(tokens)
                }
            }
            var subject = subjectParts.joinToString("").replace(Regex("^[\\s:：、,，]+|[\\s:：、,，]+$"), "")
            // 去表头残留 / 序号
            subject = subject.replace(Regex("^(?:序号|考试科目|科目名称|科目)\\s*[:：]?\\s*"), "").trim()
            if (subject.matches(Regex("^(?:序号|考试科目|科目名称|科目|合计)$"))) subject = ""
            if (place.matches(Regex("^(?:教室名称|教室|考场|考试地点|地点)$"))) place = ""
            if (subject.isBlank() && place.isBlank()) continue
            val rawRow = text.substring(m.range.first, tailEnd).trim().replace(Regex("\\s+"), " ")
            out.add(
                ExamTicket(
                    id = TaskStore.newId("e"), subject = subject.take(24), date = date,
                    startTime = "%02d:%02d".format(sh, sm), endTime = "%02d:%02d".format(eh, em),
                    place = place.take(24), seatNo = seat.take(8), ticketNo = "", rawText = rawRow
                )
            )
        }
        return out.distinctBy { "${it.subject}|${it.date}|${it.startTime}|${it.place}|${it.seatNo}" }
    }

    fun parseExams(raw: String): List<ExamTicket> {
        val text = raw.replace("\r", "\n")
        // 一份通知 / 一张安排表里可能连写多场考试：每个「科目：」领起一场，公共抬头（学校/考生信息）拼回去
        // v2.9.1：优先按「日期 + 起止时间 + 科目 + 教室 + 座号」表格行解析
        val rows = parseExamRows(text)
        if (rows.isNotEmpty()) return rows
        val markers = Regex("(?:^|\\n)\\s*(?:考试)?科目\\s*[:：]").findAll(text).toList()
        if (markers.size >= 2) {
            val shared = text.substring(0, markers.first().range.first)
            val out = mutableListOf<ExamTicket>()
            for ((i, m) in markers.withIndex()) {
                val end = markers.getOrNull(i + 1)?.range?.first ?: text.length
                val chunk = text.substring(m.range.first, end).trim()
                val t = parseExamFromKeywords(chunk) ?: parseExamFromKeywords(shared + "\n" + chunk)
                if (t != null) out.add(t)
            }
            if (out.isNotEmpty()) return out.distinctBy { "${it.subject}|${it.date}|${it.startTime}|${it.endTime}|${it.place}" }
        }
        val one = parseExamFromKeywords(text)
        return if (one != null) listOf(one) else emptyList()
    }

    /** 兼容旧入口：返回第一条考试。 */
    fun parseExamFromKeywords(raw: String): ExamTicket? {
        val text = collapseDigitSpaces(raw.replace("\r", "\n"))
        fun field(vararg keys: String): String {
            for (k in keys) {
                // 1) 标签后同行跟值；2) 标签独占一行、值在下一行
                val inline = Regex("(?:^|[\\s，,；;])(?:$k)\\s*[:：]?\\s*([^\\n]+)").find(text)
                if (inline != null) {
                    var v = inline.groupValues[1].trim()
                    v = v.replace(Regex("\\s*(?:考试时间|考试地点|考试科目|科目|地点|座位号?|准考证号?|考生号|姓名|身份证号).*$"), "").trim()
                    if (v.isNotBlank() && !v.matches(Regex("^[:：]+$"))) return v
                }
            }
            for (k in keys) {
                val nextLine = Regex("(?:^|\\n)\\s*(?:$k)\\s*[:：]?\\s*\\n\\s*([^\\n]+)").find(text)
                if (nextLine != null) return nextLine.groupValues[1].trim()
            }
            return ""
        }
        var subject = field("考试科目", "科目名称", "科目", "课程名称")
            .replace(Regex("^(?:考试|统考|校考)[:：]?"), "").trim().take(20)
        if (subject.matches(Regex("[\\d\\s.:：/\\-]+")) || subject.equals("时间", true) || subject.equals("地点", true)) subject = ""
        val timeField = field("考试时间", "笔试时间", "考试日期", "时间", "日期")
        val dateSource = if (timeField.isNotBlank()) timeField else text
        val place = field("考试地点", "考场", "地点", "考点").take(20)
        val seat = field("座位号", "座位", "座号", "考号后").replace(Regex("\\s+"), "").take(12)

        // 日期：2026年12月26日 / 2026-12-26 / 2026.12.26 / 20261226 / 12月26日
        val date: String = run {
            val full = Regex("(\\d{4})\\s*[年./\\-]\\s*(\\d{1,2})\\s*[月./\\-]\\s*(\\d{1,2})\\s*[日号]?").find(dateSource)
            if (full != null) {
                val y = full.groupValues[1].toInt(); val m = full.groupValues[2].toInt(); val d = full.groupValues[3].toInt()
                if (m in 1..12 && d in 1..31) "%04d-%02d-%02d".format(y, m, d) else ""
            } else {
                val compact = Regex("(?<!\\d)(20\\d{2})(\\d{2})(\\d{2})(?!\\d)").find(dateSource)
                val md = Regex("(\\d{1,2})\\s*月\\s*(\\d{1,2})\\s*[日号]").find(dateSource)
                when {
                    compact != null -> "%s-%s-%s".format(compact.groupValues[1], compact.groupValues[2], compact.groupValues[3])
                    md != null -> {
                        val today = java.time.LocalDate.now()
                        val m = md.groupValues[1].toInt(); val d = md.groupValues[2].toInt()
                        val y = if (m < today.monthValue || (m == today.monthValue && d < today.dayOfMonth)) today.year + 1 else today.year
                        "%04d-%02d-%02d".format(y, m, d)
                    }
                    else -> ""
                }
            }
        }

        // 时间区间：上午 9:00-11:00 / 14:00—16:30 / 9：00 至 11：00
        fun hhmm(h: Int, min: Int, period: String?): String? {
            if (h !in 0..24 || min !in 0..59) return null
            var hh = h
            if (h == 24) hh = 0
            if (period != null && (period.startsWith("下午") || period.startsWith("晚上") || period.startsWith("傍晚")) && hh in 1..11) hh += 12
            if (period != null && period.startsWith("中午") && hh in 1..5) hh += 12
            return if (hh in 0..23) "%02d:%02d".format(hh, min) else null
        }
        fun periodOf(p: String?): String? = p?.trim()?.ifBlank { null }
        fun minuteOf(m: String?): Int = when {
            m == null || m.isBlank() -> 0
            m.contains("半") -> 30
            m.contains("一刻") -> 15
            m.contains("三刻") -> 45
            else -> m.filter { it.isDigit() }.toIntOrNull() ?: 0
        }
        val range = Regex("(凌晨|早上|早晨|上午|中午|下午|傍晚|晚上)?\\s*(\\d{1,2})\\s*[:：点时.]\\s*(\\d{2}|半|一刻|三刻)?\\s*(?:分)?\\s*(?:到|至|[-~～—–－]+)\\s*(凌晨|早上|早晨|上午|中午|下午|傍晚|晚上)?\\s*(\\d{1,2})\\s*[:：点时.]\\s*(\\d{2}|半|一刻|三刻)?\\s*(?:分)?").find(timeField.ifBlank { text })
        var startTime = ""; var endTime = ""
        if (range != null) {
            val p1 = periodOf(range.groupValues[1]); val p2 = periodOf(range.groupValues[4]) ?: p1
            val s = hhmm(range.groupValues[2].toIntOrNull() ?: 0, minuteOf(range.groupValues[3]), p1) ?: ""
            var ehh = range.groupValues[5].toIntOrNull() ?: 0
            var emm = minuteOf(range.groupValues[6])
            var end = hhmm(ehh, emm, p2)
            // 同段未写下午、终点小于起点：按同一半天顺延
            if (end != null && s.isNotEmpty() && end < s && range.groupValues[4].isBlank()) {
                end = hhmm(ehh + 12, emm, null) ?: end
            }
            startTime = s; endTime = end ?: ""
        } else {
            val single = Regex("(凌晨|早上|早晨|上午|中午|下午|傍晚|晚上)?\\s*(\\d{1,2})\\s*[:：点时.]\\s*(\\d{2}|半|一刻|三刻)?").find(timeField.ifBlank { text })
            if (single != null) startTime = hhmm(single.groupValues[2].toIntOrNull() ?: 0, minuteOf(single.groupValues[3]), periodOf(single.groupValues[1])).orEmpty()
        }

        if (subject.isBlank() && place.isBlank() && date.isBlank() && startTime.isBlank()) return null
        if (subject.isBlank() && date.isBlank() && place.isNotBlank()) return null
        return ExamTicket(
            id = TaskStore.newId("e"), subject = subject, date = date,
            startTime = startTime, endTime = endTime, place = place, seatNo = seat, ticketNo = "", rawText = desensitize(raw)
        )
    }

    /** 从「考试时间」单元格文字提取 (date, startTime, endTime)。 */
    fun dateTimeOf(timeText: String): Triple<String, String, String> {
        val s = collapseDigitSpaces(timeText).trim()
        if (s.isBlank()) return Triple("", "", "")
        val t = parseExamFromKeywords("考试时间：" + s + "\n科目名称：占位科目")
        return Triple(t?.date.orEmpty(), t?.startTime.orEmpty(), t?.endTime.orEmpty())
    }

    /** 解析云端 AI 返回的考试 JSON（单对象或数组），兼容中文日期与带噪时间。 */
    fun parseExamJsonArray(raw: String): List<ExamTicket> {
        val trimmed = raw.trim()
        val arr = when {
            trimmed.startsWith("[") -> runCatching { JSONArray(trimmed) }.getOrNull()
            trimmed.contains("\"exams\"") -> runCatching {
                val a = trimmed.indexOf('{'); val b = trimmed.lastIndexOf('}')
                if (a < 0 || b <= a) null else JSONObject(trimmed.substring(a, b + 1)).optJSONArray("exams")
            }.getOrNull()
            else -> {
                val one = parseExamTextLikeJson(trimmed)
                if (one != null) return listOf(one)
                null
            }
        } ?: return parseExamRows(raw)
        val out = mutableListOf<ExamTicket>()
        for (i in 0 until arr.length().coerceAtMost(40)) {
            val o = arr.optJSONObject(i) ?: continue
            val one = fromExamJsonObj(o) ?: continue
            if (out.none { it.subject == one.subject && it.date == one.date && it.startTime == one.startTime }) out.add(one)
        }
        return out
    }

    private fun parseExamTextLikeJson(s: String): ExamTicket? {
        val a = s.indexOf('{'); val b = s.lastIndexOf('}')
        if (a < 0 || b <= a) return null
        return runCatching { fromExamJsonObj(JSONObject(s.substring(a, b + 1))) }.getOrNull()
    }

    private fun fromExamJsonObj(o: JSONObject): ExamTicket? {
        val subject = o.optString("subject", "").trim().take(30)
        val dateRaw = o.optString("date", "").trim()
        val dm = Regex("(\\d{4})\\D{0,2}(\\d{1,2})\\D{0,2}(\\d{1,2})").find(dateRaw)
        val date = if (dm != null) {
            val y = dm.groupValues[1].toInt(); val m = dm.groupValues[2].toInt(); val d = dm.groupValues[3].toInt()
            if (m in 1..12 && d in 1..31) "%04d-%02d-%02d".format(y, m, d) else ""
        } else ""
        fun hm(v: String): String {
            val m = Regex("(\\d{1,2})\\D{0,2}(\\d{2})").find(v) ?: return ""
            val h = m.groupValues[1].toInt(); val mm = m.groupValues[2].toInt()
            return if (h in 0..23 && mm in 0..59) "%02d:%02d".format(h, mm) else ""
        }
        val st = hm(o.optString("startTime", ""))
        val et = hm(o.optString("endTime", ""))
        val place = o.optString("place", "").replace(Regex("(?<=\\d)\\s*[-－—–]\\s*(?=\\d)"), "-").trim().take(24)
        val seat = o.optString("seatNo", "").replace(Regex("[^0-9A-Za-z]"), "").take(8)
        if (subject.isBlank() && date.isBlank() && st.isBlank()) return null
        return ExamTicket(id = TaskStore.newId("e"), subject = subject, date = date, startTime = st, endTime = et, place = place, seatNo = seat, ticketNo = "")
    }

    /**
     * 合并多个解析器（表格列坐标法、整行正则法、关键词法、AI 法）的候选考试：
     * - 同一场考试（日期相同且开始时间相同，或科目相同且日期相同）合并缺失字段，优先采用字段完整度高的来源；
     * - 只补齐空缺，绝不把别场的时间串到本场；
     * - 按日期+开始时间排序（缺失日期排最后）。
     */
    fun mergeExamCandidates(lists: List<List<ExamTicket>>): List<ExamTicket> {
        fun completeness(e: ExamTicket): Int = listOf(e.subject, e.date, e.startTime, e.endTime, e.place, e.seatNo).count { it.isNotBlank() }
        val merged = mutableListOf<ExamTicket>()
        for (l in lists) {
            for (cand0 in l) {
                if (cand0.subject.isBlank() && cand0.date.isBlank()) continue
                val cand = cand0.copy(ticketNo = "")
                fun bad(v: String) = v.isBlank() || v.startsWith("序号") || v.matches(Regex("[\\d\\s:：\\-]+"))
                val idx = merged.indexOfFirst { m ->
                    val subjectMatch = cand.subject.isNotBlank() && !bad(cand.subject) && m.subject == cand.subject
                    val timeSame = cand.date.isNotBlank() && cand.date == m.date && cand.startTime.isNotBlank() && m.startTime == cand.startTime
                    val conflict = (cand.date.isNotBlank() && m.date.isNotBlank() && cand.date != m.date) ||
                        (cand.startTime.isNotBlank() && m.startTime.isNotBlank() && cand.startTime != m.startTime) ||
                        (subjectMatch.not() && cand.subject.isNotBlank() && m.subject.isNotBlank() && !bad(cand.subject) && !bad(m.subject) && cand.subject != m.subject)
                    !conflict && (subjectMatch || timeSame)
                }
                if (idx < 0) merged.add(cand)
                else {
                    val old = merged[idx]
                    val hi = if (completeness(cand) >= completeness(old)) cand else old
                    val lo = if (hi === cand) old else cand
                    merged[idx] = hi.copy(
                        subject = hi.subject.ifBlank { lo.subject },
                        date = hi.date.ifBlank { lo.date },
                        startTime = hi.startTime.ifBlank { lo.startTime },
                        endTime = hi.endTime.ifBlank { lo.endTime },
                        place = hi.place.ifBlank { lo.place },
                        seatNo = hi.seatNo.ifBlank { lo.seatNo },
                        ticketNo = ""
                    )
                }
            }
        }
        return merged.sortedWith(compareBy<ExamTicket>({ it.date.ifBlank { "9999-99-99" } }, { it.startTime.ifBlank { "99:99" } }))
    }
}
