package com.zhaoxi.app.parser

import com.zhaoxi.app.ai.KbOcr
import com.zhaoxi.app.ai.OcrBoxLine
import com.zhaoxi.app.data.Course
import com.zhaoxi.app.data.TaskStore
import kotlin.math.abs

/**
 * 拗口课程文字本地解析器（纯 Kotlin，可 JVM 单测）：
 * 支持「周一、周三 第3-4节」「星期一下午 1-2节 高等数学A（1-16周单周，大学路校区崇文2-308，王老师）」
 * 「(1-2节) 合成生物学实验 双周 弘文1-319」「第3,4节 无机化学」等多星期、中文数字节次、单双周区间、校区教室写法。
 */
object CourseTextParser {

    private val ICON_CHARS = Regex("[★☆●○◎◉▪▫◆◇√✓✔※→←↑↓♦♠♣♥▶◀■□▲△▽▼●]")
    private val WD_CHAR = mapOf('一' to 1, '二' to 2, '三' to 3, '四' to 4, '五' to 5, '六' to 6, '日' to 7, '天' to 7)
    private val WD_RE = Regex("(?:星期|周|礼拜)\\s*([一二三四五六日天1-7])")

    fun cnNumToInt(s: String): Int? {
        if (s.isEmpty()) return null
        s.toIntOrNull()?.let { return it }
        val map = mapOf('一' to 1, '二' to 2, '两' to 2, '三' to 3, '四' to 4, '五' to 5, '六' to 6, '七' to 7, '八' to 8, '九' to 9)
        if (s.length == 1) return map[s[0]]
        if (s == "十") return 10
        if (s.startsWith("十")) return 10 + (map[s.getOrNull(1)] ?: return null)
        if (s.endsWith("十")) return (map[s.first()] ?: return null) * 10
        if (s.length == 3 && s[1] == '十') return (map[s.first()] ?: return null) * 10 + (map[s.last()] ?: return null)
        return null
    }

    fun periodsOfAny(text: String): Pair<Int, Int>? {
        val t = TimetableParser.normalizeText(text)
        Regex("(\\d{1,2})\\s*[-~—–－至到,，、]\\s*(\\d{1,2})\\s*节?").find(t)?.let { m ->
            val a = m.groupValues[1].toIntOrNull() ?: return@let
            val b = m.groupValues[2].toIntOrNull() ?: a
            if (a in 1..14 && b in a..14) return a to b
        }
        Regex("第\\s*(\\d{1,2})\\s*节").find(t)?.let { m ->
            val a = m.groupValues[1].toIntOrNull()
            if (a != null && a in 1..14) return a to a
        }
        Regex("第\\s*([一二两三四五六七八九十]{1,3})(?:\\s*[-~—–至到、]\\s*([一二两三四五六七八九十]{1,3}))?\\s*节").find(text)?.let { m ->
            val a = cnNumToInt(m.groupValues[1])
            val b = cnNumToInt(m.groupValues[2]) ?: a
            if (a != null && b != null && a in 1..14 && b in a..14) return a to b
        }
        Regex("第\\s*(\\d{1,2})\\s*[,，、]\\s*(\\d{1,2})\\s*节").find(t)?.let { m ->
            val a = m.groupValues[1].toIntOrNull(); val b = m.groupValues[2].toIntOrNull()
            if (a != null && b != null && a in 1..14 && b in a..14) return a to b
        }
        // 「周一 1-2 无'节'字」兜底（排除周次/年份）
        val afterWd = t.replace(WD_RE, " ")
        Regex("(?<![\\d-])(\\d{1,2})\\s*[-~]\\s*(\\d{1,2})(?![\\d周])").find(afterWd)?.let { m ->
            val a = m.groupValues[1].toIntOrNull(); val b = m.groupValues[2].toIntOrNull()
            if (a != null && b != null && a in 1..14 && b in a..14 && !afterWd.substring(maxOf(0, m.range.first - 6), m.range.first).contains("周")) {
                return a to b
            }
        }
        return null
    }

    private fun weeksOfBlock(block: String): String {
        val pre = Regex("前\\s*(\\d{1,2})\\s*周").find(block)?.groupValues?.get(1)?.toIntOrNull()
        if (pre != null && pre in 1..25) return "1-$pre"
        return KbOcr.weeksOf(block)
    }

    private val PLACE_CODE_RE = Regex(
        "([\\u4e00-\\u9fa5]{0,6}校区\\s*[\\u4e00-\\u9fa5A-Za-z]{0,6}\\d{0,2}\\s*[-－—–]\\s*\\d{1,4}" +
            "|[\\u4e00-\\u9fa5]{1,7}\\d{1,2}\\s*[-－—–]\\s*\\d{1,4}" +
            "|[A-Za-z]\\d{2,4}(?:[-－]\\d{1,3})?" +
            "|[\\u4e00-\\u9fa5]{1,8}(?:教学楼|楼|馆|室|中心|机房|操场|体育场)\\s*[A-Za-z0-9-]{0,8})"
    )

    private fun extractPlace(block: String): String {
        val label = Regex("(?:上课地点|教室名称|考试地点|地点|教室)\\s*[:：]\\s*([^\\s，,；;]+)").find(block)?.groupValues?.get(1)?.trim().orEmpty()
        val raw = if (label.isNotBlank()) label else (PLACE_CODE_RE.find(block)?.groupValues?.get(1).orEmpty())
        return raw.replace(Regex("\\s*[-－—–]\\s*"), "-").replace(Regex("\\s+"), "").take(20)
    }

    private fun extractTeacher(block: String): String {
        Regex("(?:任课教师|授课教师|教师|老师)\\s*[:：]\\s*([\\u4e00-\\u9fa5]{2,4})").find(block)?.let { return it.groupValues[1] }
        Regex("([\\u4e00-\\u9fa5]{2,3})(?:老师|教授|讲师)").find(block)?.let { return it.groupValues[1] }
        return ""
    }

    fun cleanCourseName(rawName: String): String {
        var s = ICON_CHARS.replace(rawName, " ")
        // 取第一段连续课程名文字（遇到残留逗号/分隔说明则截断说明尾巴）
        s = s.replace(Regex("\\s+"), "")
        s = s.split(',', '，', ';', '；')[0].orEmpty()
        s = s.trim(',', '，', '、', ':', '：', '.', '。', '-', '—', ' ')
        while (s.startsWith('(') || s.startsWith('（')) {
            val open = s[0]
            val close = if (open == '(') ')' else '）'
            if (s.count { it == open } > s.count { it == close }) s = s.drop(1).trimStart() else break
        }
        while (s.endsWith(')') || s.endsWith('）')) {
            val close = s.last()
            val open = if (close == ')') '(' else '（'
            if (s.count { it == close } > s.count { it == open }) s = s.dropLast(1).trimEnd() else break
        }
        return s.take(20).trim()
    }

    fun parse(raw: String): List<Course> {
        if (raw.isBlank()) return emptyList()
        KbOcr.parseCourses(raw).let { if (it.isNotEmpty()) return it }
        val norm = TimetableParser.normalizeText(raw.replace("\r", "\n"))
        // 把挤在一行的多个「周X ...」拆成独立块
        val blocks = norm.split(Regex("[\\n；;]+")).flatMap { line ->
            // 仅在「空白后接周X且周X后不是顿号」处切分：既支持「周一、周三」多星期同课不拆，也支持一句话两门课拆开
            line.split(Regex("\\s+(?=周[一二三四五六日天1-7](?!、))"))
        }.map { it.trim('，', ',', '；', ';', '。', '、', ' ', '\t') }.filter { it.length >= 3 }

        val out = mutableListOf<Course>()
        for (b in blocks) {
            val wds = WD_RE.findAll(b).map { m ->
                val ch = m.groupValues[1].first()
                WD_CHAR[ch] ?: ch.digitToIntOrNull()
            }.filterNotNull().filter { it in 1..7 }.distinct().toList()
            if (wds.isEmpty()) continue
            val (sp, ep) = periodsOfAny(b) ?: continue
            val weeks = weeksOfBlock(b)
            val place = extractPlace(b)
            val teacher = extractTeacher(b)

            var namePart = b
            // 1) 去掉带元数据的外层括号说明（含周次/校区/楼室/老师/手机号等的括号），保留课程自己的编号括号如（1）
            namePart = namePart.replace(Regex("""[（(【\[][^（）()【】\[\]]*(?:周|校区|楼|室|馆|老师|教授|讲师|考)[[^（）()【】\[\]]]*[）)】\]]""")) { m ->
                val body = m.value
                // 含元数据关键词才删；纯课程编号（如 （1））保留
                if (Regex("周|校区|楼|室|馆|老师|教授|讲师").containsMatchIn(body)) " " else body
            }
            namePart = WD_RE.replace(namePart, " ")
            namePart = namePart.replace(Regex("""[（(]?\s*第?\s*\d{1,2}(?:\s*[-~—–至到,，、]\s*\d{1,2})?\s*节\s*[)）]?"""), " ")
            namePart = namePart.replace(Regex("""第\s*[一二两三四五六七八九十]{1,3}(?:\s*[-~—–至到、]\s*[一二两三四五六七八九十]{1,3})?\s*节"""), " ")
            namePart = namePart.replace(Regex("""[（(\[【]?\s*第?\s*\d{1,2}(?:\s*[-~—–]\s*\d{1,2})?(?:\s*[,，、]\s*\d{1,2})*\s*周\s*(?:单周|双周|单|双)?\s*[）)\]】]?"""), " ")
            namePart = namePart.replace(Regex("""前\s*\d{1,2}\s*周|单周|双周|单双周"""), " ")
            namePart = namePart.replace(Regex("""(?:上课地点|教室名称|考试地点|地点|教室|课程名称|课程|科目|任课教师|授课教师|教师|老师)\s*[:：]?"""), " ")
            if (place.isNotBlank()) namePart = namePart.replace(place, " ")
            namePart = namePart.replace(PLACE_CODE_RE, " ")
            if (teacher.isNotBlank()) namePart = namePart.replace(teacher, " ")
            namePart = namePart.replace(Regex("""[\u4e00-\u9fa5]{2,6}校区"""), " ")
            namePart = namePart.replace(Regex("""^(?:在|于)\s*"""), " ")
            // 清掉残留的周字/孤立括号与标点
            namePart = namePart.replace("周", " ")
            val name = cleanCourseName(namePart)
            if (name.length < 2 || name.matches(Regex("[\\d\\s\\-~.%]+"))) continue
            for (wd in wds) {
                out.add(
                    Course(
                        id = TaskStore.newId("c"), name = name, weekday = wd,
                        startPeriod = sp, endPeriod = ep, weeks = weeks, place = place, teacher = teacher,
                        kind = if (Regex("实验|上机|实训|实习|实践").containsMatchIn(name)) "实验" else "讲课"
                    )
                )
            }
        }
        val dedup = out.distinctBy { "${it.name}|${it.weekday}|${it.startPeriod}|${it.endPeriod}|${it.weeks}" }
        return dedup.ifEmpty { KbOcr.coursesFrom(raw) }
    }
}

/**
 * 正方教务系统「表格」视图列锚点解析（适配 381×1920 这类超窄超长截图分片 OCR 的结果，也适配正常课表图）：
 *  - 表头「星期一 … 星期日」确定星期列 x 区间；
 *  - 每列内以「(1-2节) / 1-2节」节次行为锚点：上方紧邻的非图标文字为课程名（自动跨行拼接），下方紧跟的「周次」与「校区+教室」行还原 weeks 与 place；
 *  - 纯图标/教学班号/学分数字行自动剔除；完全在本地 JVM 运算、不依赖 Android 类，可直接单测。
 */
object JwcColumnParser {

    private val ICON_LINE = Regex("^[^\\u4e00-\\u9fa5A-Za-z0-9]+$")
    private val DAY_RE = Regex("(?:星期|周|礼拜)\\s*([一二三四五六日天])")
    private val PERIOD_ANCHOR = Regex("[（(\\s]\\s*(\\d{1,2})\\s*[-~—–－]\\s*(\\d{1,2})\\s*节\\s*[)）]?|(?:第)?\\s*(\\d{1,2})\\s*节")
    private val WEEK_LINE_RE = Regex("\\d{1,2}\\s*(?:[-~—–－]\\s*\\d{1,2})?\\s*周|\\b\\d{1,2}\\s*周")
    private val ROOM_HINT = Regex("(\\d+\\s*-\\s*\\d+|\\d{3,4}|楼|馆|室|崇文|弘文|理工|校区|教一|教二|机房|中心|体育场|操场)")

    private fun cleanIconNoise(s: String): String =
        s.replace(Regex("[★☆●○◎◉▪▫◆◇√✓✔※→←↑↓♦♠♣♥▶◀■□▲△▽▼⊙⊕]"), "")
            .replace(Regex("^[\\s:：、,，;；]+|[\\s:：、,，;；]+$"), "")
            .trim()

    fun parse(lines: List<OcrBoxLine>): List<Course> {
        val clean = lines.filter { it.text.isNotBlank() }.map { it.copy(text = TimetableParser.normalizeText(it.text)) }
        if (clean.size < 8) return emptyList()

        data class DTok(val wd: Int, val cx: Float, val top: Int, val left: Int, val right: Int)
        val cnMap = mapOf('一' to 1, '二' to 2, '三' to 3, '四' to 4, '五' to 5, '六' to 6, '日' to 7, '天' to 7)
        val toks = mutableListOf<DTok>()
        for (l in clean) {
            if (l.text.length > 24) continue
            for (m in DAY_RE.findAll(l.text)) {
                val wd = cnMap[m.groupValues[1].first()] ?: continue
                val ratio = (m.range.first + m.value.length / 2f) / l.text.length.coerceAtLeast(1)
                toks.add(DTok(wd, l.left + l.width() * ratio, l.top, l.left, l.right))
            }
        }
        if (toks.isEmpty()) return emptyList()
        var best: List<DTok> = emptyList()
        for (seed in toks) {
            val grp = toks.filter { abs(it.top - seed.top) <= 30 }.distinctBy { it.wd }
            if (grp.size > best.size) best = grp
        }
        if (best.size < 3) return emptyList()
        val headerBottom = clean.filter { abs(it.top - best.first().top) <= 30 }.maxOf { it.bottom }
        val sortedCols = best.sortedBy { it.cx }
        val xs = sortedCols.map { it.cx }
        val gapMedian = (1 until xs.size).map { xs[it] - xs[it - 1] }.sorted().let { it[it.size / 2] }.coerceAtLeast(30f)

        val bounds = mutableListOf<Triple<Int, Float, Float>>()
        for (i in sortedCols.indices) {
            val lB = if (i == 0) sortedCols[i].cx - gapMedian * 0.55f else (sortedCols[i - 1].cx + sortedCols[i].cx) / 2f
            val rB = if (i == sortedCols.lastIndex) sortedCols[i].cx + gapMedian * 0.65f else (sortedCols[i].cx + sortedCols[i + 1].cx) / 2f
            bounds.add(Triple(sortedCols[i].wd, lB, rB))
        }
        val out = mutableListOf<Course>()
        for ((wd, lB, rB) in bounds) {
            val sub = clean.filter { l ->
                val cx = (l.left + l.right) / 2f
                l.top >= headerBottom - 4 && cx >= lB && cx < rB
            }
            out.addAll(parseColumn(sub, wd, headerBottom))
        }
        return out.distinctBy { "${it.name}|${it.weekday}|${it.startPeriod}|${it.endPeriod}|${it.weeks}" }
            .sortedWith(compareBy({ it.weekday }, { it.startPeriod }, { it.name }))
    }

    /** 已知属于某一星期列的 OCR 行（例如按列切条 OCR 的结果），直接按节次/周次锚点还原本列课程。 */
    fun parseColumn(rawColLines: List<OcrBoxLine>, wd: Int, topLimit: Int = 0): List<Course> {
        val clean = rawColLines.filter { it.text.isNotBlank() }.map { it.copy(text = TimetableParser.normalizeText(it.text)) }
        val heights = clean.filter { it.bottom - it.top in 6..120 }.map { (it.bottom - it.top).toFloat() }.sorted()
        val medH = if (heights.isNotEmpty()) heights[heights.size / 2] else 24f

        val colLines = clean.filter { l ->
            l.top >= topLimit && !ICON_LINE.matches(l.text.trim()) &&
                !Regex("^(?:上午|下午|晚上|时间段)$").containsMatchIn(cleanOne(l.text))
        }.sortedBy { it.top }
        if (colLines.size < 3) return emptyList()

        fun periodPairOf(t: String): Pair<Int, Int>? {
            val pm = Regex("""(\d{1,2})\s*[-~—–]\s*(\d{1,2})\s*节?""").find(t)
            val a = pm?.groupValues?.get(1)?.toIntOrNull()
            val b = pm?.groupValues?.get(2)?.toIntOrNull() ?: a
            if (a != null && b != null && a in 1..14 && b in a..14) return a to b
            val single = Regex("""第\s*(\d{1,2})\s*节""").find(t)?.groupValues?.get(1)?.toIntOrNull()
            if (single != null && single in 1..14) return single to single
            return null
        }

        // 节次锚点（兼容 OCR 把「(1-2节)」读成「(1-2)」「l-2节」等，严格校验范围 1..14 防止把教室 2-308 当节次）
        var anchors = colLines.filter { l ->
            val t = cleanOne(l.text).replace("l", "1").replace("I", "1")
            t.length <= 22 && periodPairOf(t) != null && (t.contains("节") || Regex("""^[（(]?[（(]?\s*\d{1,2}\s*[-~—–]\s*\d{1,2}\s*[)）]?$""").matches(t))
        }
        // 若无节次锚点，退化为以周次行为锚点（节次留空兜底 1-1，由预览或 AI 补全）
        val weekAnchorsOnly = anchors.isEmpty()
        if (weekAnchorsOnly) {
            anchors = colLines.filter { WEEK_LINE_RE.containsMatchIn(cleanOne(it.text)) }
        }
        if (anchors.isEmpty()) return emptyList()

        data class AnchorInfo(val line: OcrBoxLine, val sp: Int, val ep: Int, val weeks: String, val place: String, val placeBottom: Int)
        val infos = mutableListOf<AnchorInfo>()
        for (ai in anchors.indices) {
            val a = anchors[ai]
            val nextA = anchors.getOrNull(ai + 1)
            val upperEnd = nextA?.top ?: (a.top + 800)
            val pair = if (!weekAnchorsOnly) periodPairOf(cleanOne(a.text).replace("l", "1").replace("I", "1")) else null
            val sp = (pair?.first ?: 1).coerceIn(1, 14)
            val ep = (pair?.second ?: sp).coerceIn(sp, 14)

            // 周次：若当前锚点本身不是周次行，在它下方 5 倍行高内找最近的周次行（且在下一锚点之上）
            val weekLine = if (weekAnchorsOnly) a else colLines.firstOrNull { l ->
                l.top >= a.top - 2 && l.top < upperEnd && l.top - a.bottom <= medH * 6.0f && WEEK_LINE_RE.containsMatchIn(l.text)
            }
            val weeks = weekLine?.let { KbOcr.weeksOf(cleanOne(it.text)) }.orEmpty()

            val searchStart = (weekLine?.bottom ?: a.bottom) - 2
            val placeCandidates = colLines.filter { l ->
                l.top >= searchStart && l.top < upperEnd && l.top - searchStart <= medH * 12f && !isExcludedTailLine(l.text)
            }
            val roomIdx = placeCandidates.indexOfFirst { l ->
                val t = cleanOne(l.text).replace(" ", "")
                ROOM_HINT.containsMatchIn(t) && Regex("\\d").containsMatchIn(t) && t.length in 2..24
            }
            var place = ""
            var placeBottom = searchStart
            if (roomIdx >= 0) {
                var rt = cleanOne(placeCandidates[roomIdx].text).replace(" ", "").trim('|', '丨')
                val nextL = placeCandidates.getOrNull(roomIdx + 1)
                if (nextL != null && nextL.top - placeCandidates[roomIdx].bottom <= medH * 0.6f) {
                    val nt = cleanOne(nextL.text).replace(" ", "")
                    if ((rt.endsWith("-") && nt.firstOrNull()?.isDigit() == true) || (nt.startsWith("-") && rt.lastOrNull()?.isDigit() == true) ||
                        (Regex("\\d$").containsMatchIn(rt) && Regex("^\\d{1,2}$").matches(nt) && rt.length <= 7)) {
                        rt += nt
                        placeBottom = nextL.bottom
                    }
                }
                placeBottom = maxOf(placeBottom, placeCandidates[roomIdx].bottom)
                place = rt.take(20)
            } else {
                placeBottom = (weekLine?.bottom ?: a.bottom)
            }
            infos.add(AnchorInfo(a, sp, ep, weeks, place, placeBottom))
        }

        val out = mutableListOf<Course>()
        for (idx in infos.indices) {
            val info = infos[idx]
            val lowerNameBound = if (idx == 0) topLimit + 2f else (infos[idx - 1].placeBottom + medH * 0.1f).toFloat()
            // 课程名行：锚点上方紧邻的 1~3 行中文（若周次锚点则额外允许锚点上方一行就是节次行的情况自动跳过）
            val nameLines = colLines.filter { l ->
                val cy = (l.top + l.bottom) / 2f
                l.bottom <= info.line.top + medH * 0.35f && cy >= lowerNameBound && l.top >= info.line.top - medH * 6.5f
            }.filter { l ->
                val t = cleanOne(l.text)
                t.isNotEmpty() && t.any { it in '\u4e00'..'\u9fa5' } && !WEEK_LINE_RE.containsMatchIn(t) &&
                    periodPairOf(t) == null && !isExcludedTailLine(t) && !t.contains("校区")
            }.takeLast(3)
            val name = CourseTextParser.cleanCourseName(nameLines.joinToString("") { cleanOne(it.text) })
                .replace(Regex("""\s*[（(]?\s*(?:单|双)\s*[)）]?\s*$"""), "").trim().take(20)
            if (name.length < 2) continue
            out.add(
                Course(
                    id = TaskStore.newId("c"), name = name, weekday = wd,
                    startPeriod = info.sp, endPeriod = info.ep,
                    weeks = info.weeks, place = info.place, teacher = "",
                    kind = if (Regex("实验|上机|实训|实习|实践").containsMatchIn(name)) "实验" else "讲课"
                )
            )
        }
        return out.distinctBy { "${it.name}|${it.weekday}|${it.startPeriod}|${it.endPeriod}|${it.weeks}" }
            .sortedBy { it.startPeriod }
    }

    /** 把按星期分好的列文字拼成带明确「星期X」标题的文本，供云端 AI 课表整理（星期几由几何切分保证，不让 AI 猜）。 */
    fun columnsToAiText(byCol: Map<Int, List<OcrBoxLine>>): String {
        val names = listOf("", "星期一", "星期二", "星期三", "星期四", "星期五", "星期六", "星期日")
        val sb = StringBuilder()
        for (wd in 1..7) {
            val ls = byCol[wd].orEmpty().sortedBy { it.top }.map { it.text.trim() }.filter { it.isNotBlank() }
            if (ls.isEmpty()) continue
            sb.append(names[wd]).append('\n').append(ls.joinToString("\n")).append("\n\n")
        }
        return sb.toString().trim()
    }

    private fun cleanOne(s: String) = s.replace(Regex("\\s+"), " ").trim()

    private fun isExcludedTailLine(text: String): Boolean {
        val t = text.replace(" ", "")
        if (t.isBlank()) return true
        if (t.matches(Regex("^(考查|考试|学分|课程性质)$"))) return true
        if (Regex("^[\\u4e00-\\u9fa5]{2,3}\\d{4}$").matches(t)) return true // 教师+工号 如 张德3692
        if (t.matches(Regex("^[\\d.,]+$"))) return true // 纯学分数字
        if (t.matches(Regex("^[\\u4e00-\\u9fa5]{2,4}20\\d{2}班?$")) && t.length <= 8) return true // 通用教学班班级号（如 软工2401），不再硬编码特定专业
        return false
    }

    private fun OcrBoxLine.width(): Int = (right - left).coerceAtLeast(1)
}
