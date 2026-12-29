package com.zhaoxi.app.parser

import com.zhaoxi.app.ai.KbOcr
import com.zhaoxi.app.ai.OcrBoxLine
import com.zhaoxi.app.data.ExamTicket
import com.zhaoxi.app.data.TaskStore
import kotlin.math.abs

/**
 * 考试安排表「视觉行重建」解析器（纯 Kotlin，可 JVM 单测）：
 *
 * 为什么不用 ML Kit 的 text.text 直接正则匹配？
 * ML Kit 在有边框的表格里会按「列块」而不是「横行」组织 textBlocks（例如把所有考试时间归成一个块、把所有科目归成一个块），
 * text.text 串起来的顺序会跨行穿插，导致「上一场的时间」配上「下一行的座位号」产生串行垃圾行。
 *
 * 这里的做法：
 * 1. 只信每个文字框的像素坐标（cy 相近归同一视觉行，行内按 left 从左到右排）；
 * 2. 若识别到表头（考试时间/考试科目/教室名称/座号等），按表头中心算列边界，把每一视觉行内的框分配到对应列，
 *    时间与日期即使在同一列里分成上下两行也只在同一行内拼合，绝不跨行串联；
 * 3. 每场考试只来自这一个视觉行（或紧邻的上下两子行同一列拼接）；过滤纯数字「科目」（其实是座号/序号误入）；
 * 4. 无表头时退化为逐视觉行独立调用 KbOcr.parseExamRows(rowString)，行与行之间绝不共享尾串。
 */
object ExamVisualParser {

    private enum class Col { IDX, TIME, SUBJECT, PLACE, SEAT, OTHER }

    private val ROLE_RES: List<Pair<Col, Regex>> = listOf(
        Col.SEAT to Regex("座位号|座号|座位"),
        Col.TIME to Regex("考试时[间闻问]|考试日期|日期|时间|时闻"),
        Col.SUBJECT to Regex("""考[试式]科.{0,2}目|科.{1,2}目|科目名称|课程名称"""),
        Col.PLACE to Regex("考试地点|教室名称|考场|地点|教室"),
        Col.IDX to Regex("^(?:序号|编号)$")
    )

    private val DATE_TIME_RE = Regex(
        """20\d{2}\s*[-/.年]\s*\d{1,2}\s*[-/.月]\s*\d{1,2}\s*[日号]?|\d{1,2}\s*[:：.]\s*\d{2}\s*[-~—–至到]\s*\d{1,2}\s*[:：.]\s*\d{2}"""
    )


    private fun looksValidSubject(s: String): Boolean {
        val t = s.trim()
        if (t.length < 2) return false
        // 纯数字/符号（如 222）是座号或序号，不能当科目
        if (t.matches(Regex("""[\d\s.,，:：\-—–/]+"""))) return false
        // 必须包含中文字符（大学课程名均含中文；纯英文课程代码不含中文时允许带字母+数字但排除房间样式 A3-205）
        val hasHan = t.any { it in '\u4e00'..'\u9fa5' }
        if (!hasHan) return t.any { it.isLetter() } && !t.contains('-') && t.length in 2..20
        // 含超长数字串（座位/考号混入）或带 4 位年份残片
        if (Regex("""\d{4,}""").containsMatchIn(t)) return false
        return true
    }

    /** 按视觉行从左到右重排文字（供 AI 文字复核/日志使用，避免 ML Kit textBlocks 列块串行）。 */
    fun visualRowsText(lines: List<OcrBoxLine>): String {
        if (lines.isEmpty()) return ""
        val sorted = lines.filter { it.text.isNotBlank() }.sortedBy { (it.top + it.bottom) / 2f }
        val rows = mutableListOf<MutableList<OcrBoxLine>>()
        val hs = sorted.map { (it.bottom - it.top).coerceAtLeast(8) }.sorted()
        val medH = if (hs.isNotEmpty()) hs[hs.size / 2].toFloat() else 20f
        for (l in sorted) {
            val cy = (l.top + l.bottom) / 2f
            val last = rows.lastOrNull()
            val lastCy = last?.map { (it.top + it.bottom) / 2f }?.average() ?: -1e9
            if (last != null && abs(cy - lastCy) <= medH * 0.62f) last.add(l) else rows.add(mutableListOf(l))
        }
        return rows.joinToString("\n") { r -> r.sortedBy { it.left }.joinToString(" ") { it.text } }
    }

    fun parse(lines: List<OcrBoxLine>): List<ExamTicket> {
        val clean = lines.filter { it.text.isNotBlank() }.map {
            val t = KbOcr.normalizeOcrChars(KbOcr.collapseDigitSpaces(it.text)).replace("|", "").replace("丨", "").trim()
            it.copy(text = t)
        }.filter { it.text.isNotBlank() }
        if (clean.size < 4) return emptyList()
        val heights = clean.map { (it.bottom - it.top).coerceAtLeast(8) }.sorted()
        val medH = heights[heights.size / 2].toFloat().coerceAtLeast(12f)

        // 1. 按 cy 聚成视觉行
        val sorted = clean.sortedWith(compareBy({ (it.top + it.bottom) / 2f }, { it.left }))
        val rows = mutableListOf<MutableList<OcrBoxLine>>()
        for (l in sorted) {
            val cy = (l.top + l.bottom) / 2f
            val last = rows.lastOrNull()
            val lastCy = last?.map { (it.top + it.bottom) / 2f }?.average() ?: -1e9
            if (last != null && abs(cy - lastCy) <= medH * 0.62f) last.add(l) else rows.add(mutableListOf(l))
        }
        val sortedRows = rows.map { r -> r.sortedBy { it.left } }

        // 2. 识别表头列角色与中心
        data class RoleTok(val col: Col, val cx: Float, val rowIdx: Int, val text: String)
        val roleToks = mutableListOf<RoleTok>()
        sortedRows.forEachIndexed { ri, r ->
            for (l in r) {
                val t = l.text.replace(" ", "")
                if (t.length > 12) continue
                for ((col, re) in ROLE_RES) {
                    if (re.containsMatchIn(t)) {
                        roleToks.add(RoleTok(col, (l.left + l.right) / 2f, ri, t))
                        break
                    }
                }
            }
        }
        // 选包含角色最多的一行表头
        var bestRow = -1
        var bestRoles: List<RoleTok> = emptyList()
        for (ri in sortedRows.indices) {
            val grp = roleToks.filter { it.rowIdx == ri }.distinctBy { it.col }
            if (grp.size > bestRoles.size) { bestRow = ri; bestRoles = grp }
        }

        val out = mutableListOf<ExamTicket>()

        if (bestRow >= 0 && bestRoles.size >= 3 && bestRoles.any { it.col == Col.TIME }) {
            val cols = bestRoles.sortedBy { it.cx }
            val colBounds = mutableListOf<Triple<Col, Float, Float>>()
            for (i in cols.indices) {
                val lB = if (i == 0) -1e9f else (cols[i - 1].cx + cols[i].cx) / 2f
                val rB = if (i == cols.lastIndex) 1e9f else (cols[i].cx + cols[i + 1].cx) / 2f
                colBounds.add(Triple(cols[i].col, lB, rB))
            }
            val bodyRows = sortedRows.drop(bestRow + 1)
            for (r in bodyRows) {
                val rowJoined = r.joinToString(" ") { it.text }
                // 页脚/备注行（没有日期时间）跳过
                val hasDateOrTime = DATE_TIME_RE.containsMatchIn(r.joinToString(" ") { it.text })
                if (!hasDateOrTime) continue
                val timeBoxes = mutableListOf<OcrBoxLine>()
                val subBoxes = mutableListOf<OcrBoxLine>()
                val placeBoxes = mutableListOf<OcrBoxLine>()
                val seatBoxes = mutableListOf<OcrBoxLine>()
                for (l in r) {
                    val cx = (l.left + l.right) / 2f
                    val col = colBounds.firstOrNull { cx >= it.second && cx < it.third }?.first ?: continue
                    when (col) {
                        Col.TIME -> timeBoxes.add(l)
                        Col.SUBJECT -> subBoxes.add(l)
                        Col.PLACE -> placeBoxes.add(l)
                        Col.SEAT -> seatBoxes.add(l)
                        else -> {}
                    }
                }
                val timeText = timeBoxes.sortedWith(compareBy({ it.top }, { it.left })).joinToString(" ") { it.text }.replace("  ", " ")
                val subjectRaw = subBoxes.sortedBy { it.left }.joinToString("") { it.text.replace(" ", "") }
                    .replace("|", "").replace("丨", "")
                    .replace(Regex("""^\d{1,2}(?=[\u4e00-\u9fa5])"""), "")
                val placeRaw = placeBoxes.sortedBy { it.left }.joinToString("") { it.text.replace(" ", "") }
                    .replace(Regex("""(?<=\d)-?(?=\s)"""), "-")
                    .replace(Regex("""(?<=\d)\s*-\s*(?=\d)"""), "-")
                val seatRaw = seatBoxes.sortedBy { it.left }.map { it.text.replace(" ", "") }
                    .firstOrNull { it.matches(Regex("""^\d{1,4}$""")) }.orEmpty()

                val dt = KbOcr.dateTimeOf(timeText)
                // 如果列坐标分配把科目丢了但整行文本很规整，按整行正则兜底一次（仍只限当前视觉行）
                if (dt.first.isNotBlank() && looksValidSubject(subjectRaw) && (subjectRaw.isNotBlank())) {
                    out.add(
                        ExamTicket(
                            id = TaskStore.newId("e"), subject = subjectRaw.take(24), date = dt.first,
                            startTime = dt.second, endTime = dt.third, place = cleanPlace(placeRaw),
                            seatNo = seatRaw, ticketNo = "", rawText = r.joinToString(" ") { it.text }
                        )
                    )
                } else {
                    KbOcr.parseExamRows(rowJoined).firstOrNull()?.let { e ->
                        if (looksValidSubject(e.subject) && e.date.isNotBlank()) out.add(e.copy(ticketNo = ""))
                    }
                }
            }
        }

        if (out.isNotEmpty()) return dedup(out)

        // 无表头兜底：逐视觉行独立解析（绝不跨行拼尾串）
        for (r in sortedRows) {
            val rowJoined = r.joinToString(" ") { it.text }
            val fromRow = KbOcr.parseExamRows(rowJoined)
            for (e in fromRow) {
                if (e.date.isNotBlank() && (looksValidSubject(e.subject) || e.place.isNotBlank())) {
                    out.add(e.copy(subject = if (looksValidSubject(e.subject)) e.subject else "", ticketNo = ""))
                }
            }
        }
        if (out.isNotEmpty()) return dedup(out)

        // 非表格单张准考证（如只有 1 个日期时间且非多行表）：走关键词全文兜底，但同样过滤纯数字科目
        val fullText = sortedRows.joinToString("\n") { r -> r.joinToString(" ") { it.text } }
        val kw = KbOcr.parseExamFromKeywords(fullText)
        if (kw != null && kw.date.isNotBlank() && looksValidSubject(kw.subject)) {
            return listOf(kw.copy(ticketNo = ""))
        }
        return emptyList()
    }

    private fun cleanPlace(p: String): String {
        var s = p.replace("|", "").replace("丨", "").trim()
        s = s.replace(Regex("""(?<=\d)\s*[-－—–]\s*(?=\d)"""), "-")
        s = s.replace(Regex("""\s+"""), "")
        if (s.length > 24) s = s.take(24)
        // 教室一般含数字；纯中文场所（如体育馆）也允许
        if (s.matches(Regex("""^(备注|序号)$"""))) return ""
        return s
    }

    private fun dedup(list: List<ExamTicket>): List<ExamTicket> {
        val out = mutableListOf<ExamTicket>()
        for (e in list) {
            val existing = out.indexOfFirst { m ->
                m.date == e.date && m.startTime == e.startTime &&
                    (m.subject == e.subject || m.subject.contains(e.subject.take(3)) || e.subject.contains(m.subject.take(3)))
            }
            if (existing < 0) out.add(e) else {
                val o = out[existing]
                // 保留字段更完整的版本
                val scoreE = listOf(e.subject, e.place, e.seatNo, e.endTime).count { it.isNotBlank() }
                val scoreO = listOf(o.subject, o.place, o.seatNo, o.endTime).count { it.isNotBlank() }
                val hi = if (scoreE >= scoreO) e else o
                val lo = if (hi === e) o else e
                out[existing] = hi.copy(
                    place = hi.place.ifBlank { lo.place }, seatNo = hi.seatNo.ifBlank { lo.seatNo },
                    endTime = hi.endTime.ifBlank { lo.endTime }
                )
            }
        }
        return out.sortedBy { it.date + " " + it.startTime }
    }
}
