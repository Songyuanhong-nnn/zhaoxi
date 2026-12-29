package com.zhaoxi.app.parser

import com.zhaoxi.app.ai.KbOcr
import com.zhaoxi.app.ai.OcrBoxLine
import com.zhaoxi.app.data.ExamTicket
import kotlin.math.abs
import kotlin.math.max

/**
 * 整页 OCR 结果的版面分析（不依赖联网模型，全部在端上用坐标 + 规则完成）：
 *  - XY-Cut 递归投影切分：先看横向空白（左右两栏 / 两张准考证并排），再看纵向空白（标题 / 表格 / 页脚 / 两张上下堆叠的准考证）；
 *    PaddleOCR PP-StructureV3、Tesseract 版面分析、传统 XY-Cut 做法都是这一思路（见文档说明）。
 *  - splitDocuments：把一页里的多份材料（多张准考证、考试安排等）切成独立文档，各自解析，不再假设「一张图 = 一条记录」。
 *  - parseExamTable：识别「第一行是列名（科目 / 时间 / 地点 / 座位）」的表格型考试安排，按列坐标把每行还原成一场考试。
 *
 * 课表网格由 TimetableParser 负责（它会按表头关键词只取表格区域，标题/页脚不会混入）。
 */
object DocumentLayout {

    data class Region(val lines: List<OcrBoxLine>) {
        val text: String get() = lines.sortedWith(compareBy({ it.top / 8 }, { it.left })).joinToString("\n") { it.text }
        val left: Int get() = lines.minOfOrNull { it.left } ?: 0
        val top: Int get() = lines.minOfOrNull { it.top } ?: 0
        val right: Int get() = lines.maxOfOrNull { it.right } ?: 0
        val bottom: Int get() = lines.maxOfOrNull { it.bottom } ?: 0
    }

    private fun medianHeight(lines: List<OcrBoxLine>): Float {
        if (lines.isEmpty()) return 20f
        val hs = lines.map { (it.bottom - it.top).coerceAtLeast(8) }.sorted()
        return hs[hs.size / 2].toFloat()
    }

    /** 一维投影：返回（最大空白间隙, 切分坐标）——把每个框在该轴上的投影合并后找最大空档。 */
    private fun maxGap(lines: List<OcrBoxLine>, xAxis: Boolean): Pair<Float, Float> {
        if (lines.size < 2) return 0f to 0f
        val ivs = lines.map {
            if (xAxis) it.left.toFloat() to it.right.toFloat() else it.top.toFloat() to it.bottom.toFloat()
        }.sortedBy { it.first }
        var curEnd = ivs[0].second
        var best = 0f; var bestCut = 0f
        for (i in 1 until ivs.size) {
            val (a, b) = ivs[i]
            if (a - curEnd > best) { best = a - curEnd; bestCut = (a + curEnd) / 2f }
            if (b > curEnd) curEnd = b
        }
        return best to bestCut
    }

    /** 递归 XY-Cut：在空白间隙最大的方向切，直到没有足够大的空白。 */
    fun xyCut(lines: List<OcrBoxLine>, depth: Int = 0): List<Region> {
        if (lines.size <= 1 || depth >= 8) return if (lines.isEmpty()) emptyList() else listOf(Region(lines))
        val h = medianHeight(lines)
        val (xGap, xCut) = maxGap(lines, xAxis = true)
        val (yGap, yCut) = maxGap(lines, xAxis = false)
        val tx = h * 2.2f; val ty = h * 1.5f
        val canX = xGap >= tx; val canY = yGap >= ty
        if (!canX && !canY) return listOf(Region(lines))
        val cutX = if (canX && canY) (xGap / tx) >= (yGap / ty) else canX
        return if (cutX) {
            val a = lines.filter { (it.left + it.right) / 2f < xCut }
            val b = lines.filter { (it.left + it.right) / 2f >= xCut }
            if (a.isEmpty() || b.isEmpty()) listOf(Region(lines))
            else xyCut(a, depth + 1) + xyCut(b, depth + 1)
        } else {
            val a = lines.filter { (it.top + it.bottom) / 2f < yCut }
            val b = lines.filter { (it.top + it.bottom) / 2f >= yCut }
            if (a.isEmpty() || b.isEmpty()) listOf(Region(lines))
            else xyCut(a, depth + 1) + xyCut(b, depth + 1)
        }
    }

    /**
     * 一页多份材料 → 多份文档：
     *  1) 先按「左右大空白」切成竖栏（并排的两张准考证 / 两张通知）；
     *  2) 每栏内按「纵向大空白」或重复出现的「准考证 / 考生信息 / 姓名 + 考试科目」标题切成上下多份。
     */
    fun splitDocuments(lines: List<OcrBoxLine>): List<Region> {
        if (lines.isEmpty()) return emptyList()
        // 1) 只做竖切（x 轴投影）
        val columns = mutableListOf<MutableList<OcrBoxLine>>()
        fun cutColumns(part: List<OcrBoxLine>, depth: Int) {
            if (part.isEmpty()) return
            val h = medianHeight(part)
            val (gap, cut) = maxGap(part, xAxis = true)
            if (gap >= h * 2.4f && depth < 4) {
                val a = part.filter { (it.left + it.right) / 2f < cut }
                val b = part.filter { (it.left + it.right) / 2f >= cut }
                if (a.isNotEmpty() && b.isNotEmpty()) { cutColumns(a, depth + 1); cutColumns(b, depth + 1); return }
            }
            columns.add(part.toMutableList())
        }
        cutColumns(lines, 0)

        val docs = mutableListOf<Region>()
        for (col in columns) {
            val h = medianHeight(col)
            val sorted = col.sortedWith(compareBy({ it.top }, { it.left }))
            val cur = mutableListOf<OcrBoxLine>()
            var lastBottom = Int.MIN_VALUE
            for (l in sorted) {
                val gapY = l.top - lastBottom
                val isTitleStart = Regex("^(?:准考证|考生信息|考试安排|考试通知|考试科目一览)").containsMatchIn(l.text.trim())
                val startNew = cur.isNotEmpty() && (gapY > h * 3.0f || (isTitleStart && cur.any { it.text.contains("科目") || it.text.contains("时间") }))
                if (startNew) { docs.add(Region(cur.toList())); cur.clear(); lastBottom = Int.MIN_VALUE }
                cur.add(l); lastBottom = max(lastBottom, l.bottom)
            }
            if (cur.isNotEmpty()) docs.add(Region(cur.toList()))
        }
        // 丢掉只有标点/一两个字的碎片
        return docs.filter { it.lines.isNotEmpty() && it.text.replace(Regex("\\s+"), "").length >= 4 }
    }

    // ------------------------------------------------------------ 表格式考试安排

    private enum class Col { SUBJECT, TIME, PLACE, SEAT }

    private val ROLE_PATTERNS: List<Pair<Col, Regex>> = listOf(
        Col.SUBJECT to Regex("考试科目|科目名称|科目|课程名称|课程"),
        Col.TIME to Regex("考试时间|考试日期|时间|日期"),
        Col.PLACE to Regex("考试地点|考试地点|考场|地点|教室"),
        Col.SEAT to Regex("座位号|座位|座号")
    )

    private fun roleTokens(text: String): List<Pair<Col, IntRange>> {
        val out = mutableListOf<Pair<Col, IntRange>>()
        for ((col, re) in ROLE_PATTERNS) {
            val m = re.find(text) ?: continue
            // 避免同一段文字同时被「课程」等短词重复匹配
            if (out.none { it.second.first <= m.range.last && m.range.first <= it.second.last }) out.add(col to m.range)
        }
        return out
    }

    /**
     * 解析「表头列名 + 每行一场考试」的表格：
     *   考试科目 | 考试时间 | 考试地点 | 座位号
     *   大学英语 | 2026年12月26日 上午9:00-11:00 | 教A302 | 12
     * 返回每行一场考试；没有识别到列名表头时返回空列表（由标签式解析兜底）。
     */
    fun parseExamTable(rawLines: List<OcrBoxLine>): List<ExamTicket> {
        val lines = rawLines.filter { it.text.isNotBlank() }
        if (lines.size < 3) return emptyList()
        data class Tok(val col: Col, val cx: Float, val top: Int)
        val toks = mutableListOf<Tok>()
        for (l in lines) {
            if (l.text.length > 50) continue
            for ((col, range) in roleTokens(l.text)) {
                val ratio = (range.first + range.last + 1) / 2f / l.text.length
                toks.add(Tok(col, l.left + (l.right - l.left) * ratio, l.top))
            }
        }
        if (toks.isEmpty()) return emptyList()
        // 找同一横排（top 差 ≤ 26）包含最多不同列名的组
        var best: List<Tok> = emptyList()
        for (seed in toks) {
            val grp = toks.filter { abs(it.top - seed.top) <= 26 }.distinctBy { it.col }
            if (grp.size > best.size || (grp.size == best.size && grp.isNotEmpty() && (best.isEmpty() || grp.minOf { it.top } < best.minOf { it.top }))) best = grp
        }
        if (best.size < 2 || best.none { it.col == Col.SUBJECT }) return emptyList()
        val headerTop = best.minOf { it.top }
        val colCx = best.associate { it.col to it.cx }
        val cols = colCx.entries.sortedBy { it.value }
        if (cols.size < 2) return emptyList()
        val gap = (1 until cols.size).map { cols[it].value - cols[it - 1].value }.sorted()[0].coerceAtLeast(40f)
        val headerMaxBottom = lines.filter { abs(it.top - headerTop) <= 26 }.maxOfOrNull { it.bottom } ?: headerTop

        // 表头以下：按 y 聚成行，每行按 x 归到最近的列
        val body = lines.filter { it.top > headerMaxBottom - 2 }.sortedBy { it.top }
        if (body.isEmpty()) return emptyList()
        val h = medianHeight(body)
        val rows = mutableListOf<MutableList<OcrBoxLine>>()
        for (l in body) {
            val cur = rows.lastOrNull()
            val curCy = cur?.map { (it.top + it.bottom) / 2f }?.average() ?: -1e9
            val cy = (l.top + l.bottom) / 2f
            if (cur != null && abs(cy - curCy) <= h * 0.65f) cur.add(l) else rows.add(mutableListOf(l))
        }
        val out = mutableListOf<ExamTicket>()
        for (row in rows) {
            // 若 ML Kit 把整行合并成一条 line，先按行内「日期 时间 科目 教室 座号」正则整体解析
            val rowJoined = row.sortedBy { it.left }.joinToString(" ") { it.text }
            val rowRegexParsed = KbOcr.parseExamRows(rowJoined)
            if (rowRegexParsed.size == 1 && rowRegexParsed[0].subject.isNotBlank() &&
                (rowRegexParsed[0].date.isNotBlank() || rowRegexParsed[0].startTime.isNotBlank())) {
                val e0 = rowRegexParsed[0]
                out.add(e0.copy(rawText = row.joinToString("\n") { it.text }, id = com.zhaoxi.app.data.TaskStore.newId("e")))
                continue
            }
            val cells = mutableMapOf<Col, MutableList<String>>()
            for (l in row) {
                val cx = (l.left + l.right) / 2f
                val nearest = cols.minByOrNull { abs(it.value - cx) } ?: continue
                if (abs(nearest.value - cx) > gap * 0.85f) continue
                cells.getOrPut(nearest.key) { mutableListOf() }.add(l.text.trim())
            }
            val subject = cells[Col.SUBJECT]?.joinToString(" ").orEmpty().trim()
            val timeText = cells[Col.TIME]?.joinToString(" ").orEmpty().trim()
            val place = cells[Col.PLACE]?.joinToString(" ").orEmpty().trim()
            val seat = cells[Col.SEAT]?.joinToString(" ").orEmpty().trim()
            if (subject.isBlank() || (timeText.isBlank() && place.isBlank())) continue
            // 表头文字可能被再次读进数据行：跳过
            if (Regex("^(?:考试)?(?:科目|课程)$").matches(subject)) continue
            val synth = buildString {
                append("考试科目：").append(subject).append('\n')
                if (timeText.isNotBlank()) append("考试时间：").append(timeText).append('\n')
                if (place.isNotBlank()) append("考试地点：").append(place).append('\n')
                if (seat.isNotBlank()) append("座位号：").append(seat).append('\n')
            }
            val t = KbOcr.parseExamFromKeywords(synth)
            if (t != null) {
                out.add(t.copy(rawText = row.joinToString("\n") { it.text }, id = com.zhaoxi.app.data.TaskStore.newId("e")))
            }
        }
        return out.distinctBy { "${it.subject}|${it.date}|${it.startTime}|${it.place}|${it.seatNo}" }
    }
}
