package com.zhaoxi.app.ai

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * PDF 原生文字坐标 → 视觉单元框（纯 Kotlin，可直接 JVM 单测）。
 * 自适应阈值：统计一页内相邻非空字形之间的油墨间距中位数（PDF 字符间插空格时间距集中在 1.8pt 左右），
 * 以中位间距的 2.1 倍为切分阈值——既能把「2 0 2 6」拼回一个完整年份，又能把「日期」与「时间」、「教室」与「座号」分成独立框。
 */
object PdfGlyphParser {

    data class Glyph(val text: String, val x0: Float, val y0: Float, val x1: Float, val y1: Float, val page: Int)

    fun toBoxLines(glyphs: List<Glyph>, gapFactor: Float = 2.1f): List<OcrBoxLine> {
        val nonSpace = glyphs.filter { it.text.isNotBlank() && it.text.trim().isNotEmpty() }
        val out = mutableListOf<OcrBoxLine>()
        for (page in nonSpace.map { it.page }.distinct().sorted()) {
            val pg = nonSpace.filter { it.page == page }.sortedWith(compareBy({ (it.y0 + it.y1) / 2f }, { it.x0 }))
            if (pg.isEmpty()) continue
            val hs = pg.map { (it.y1 - it.y0).coerceAtLeast(3f) }.sorted()
            val medH = hs[hs.size / 2].coerceAtLeast(4f)

            // 1. 按 cy 聚行
            data class Row(val items: MutableList<Glyph>, var sumCy: Float)
            val rows = mutableListOf<Row>()
            for (g in pg) {
                val cy = (g.y0 + g.y1) / 2f
                val last = rows.lastOrNull()
                val lastCy = last?.let { it.sumCy / it.items.size } ?: -1e9f
                if (last != null && abs(cy - lastCy) <= medH * 0.55f) {
                    last.items.add(g); last.sumCy += cy
                } else rows.add(Row(mutableListOf(g), cy))
            }

            // 2. 全页相邻字形正间距统计（取小于 2 倍字高的间距，排除跨列大间距），算中位数
            val smallGaps = mutableListOf<Float>()
            for (r in rows) {
                val it = r.items.sortedBy { g -> g.x0 }
                for (i in 1 until it.size) {
                    val g = it[i].x0 - it[i - 1].x1
                    if (g > 0.05f && g < medH * 2.2f) smallGaps.add(g)
                }
            }
            smallGaps.sort()
            val baseGap = if (smallGaps.isNotEmpty()) smallGaps[smallGaps.size / 2] else medH * 0.12f
            // 阈值：介于「字内间距中位数 × factor」与「最小合理字距」之间，防止把列间距也吃掉
            val splitGap = (baseGap * gapFactor).coerceIn(medH * 0.20f, medH * 1.2f)

            for (r in rows) {
                val items = r.items.sortedBy { it.x0 }
                val sb = StringBuilder()
                var curL = 0f; var curT = 0f; var curR = 0f; var curB = 0f
                fun flush() {
                    val s = sb.toString().trim()
                    if (s.isNotEmpty()) {
                        val l = (curL * 3f).roundToInt()
                        val t = (curT * 3f).roundToInt()
                        out.add(OcrBoxLine(s, l, t, maxOf(l + 1, (curR * 3f).roundToInt()), maxOf(t + 1, (curB * 3f).roundToInt())))
                    }
                    sb.setLength(0)
                }
                for (g in items) {
                    if (sb.isEmpty()) {
                        sb.append(g.text); curL = g.x0; curT = g.y0; curR = g.x1; curB = g.y1
                        continue
                    }
                    val gap = g.x0 - curR
                    if (gap > splitGap || gap < -medH * 0.6f) {
                        flush()
                        sb.append(g.text); curL = g.x0; curT = g.y0; curR = g.x1; curB = g.y1
                    } else {
                        sb.append(g.text)
                        curT = minOf(curT, g.y0); curB = maxOf(curB, g.y1)
                        if (g.x1 > curR) curR = g.x1
                    }
                }
                flush()
            }
        }
        return out
    }
}
