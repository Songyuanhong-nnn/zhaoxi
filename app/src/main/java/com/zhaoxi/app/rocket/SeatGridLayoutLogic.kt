package com.zhaoxi.app.rocket

/**
 * 星舰选座俯视图纯几何布局规划器（JVM 可单测）。
 *
 * 把每个座位拆成三个互不相交的矩形：
 * - cell：座位独占网格单元（用于点击命中，格子互不重叠）；
 * - tex：按贴图原始宽高比 Fit 后的真实贴图绘制框（严格居中、贴图绝不被标签胶囊压住、上下排贴图零重叠）；
 * - label：座位号+标价合并胶囊框（位于贴图下方专属标签带内，严格低于 tex.bottom）。
 * 同时规划商务舱框、独立配餐间条与经济舱框：三者按顺序首尾相接互不重叠，底部喷管区单独留空。
 */
object SeatGridLayoutLogic {

    data class RectF(val l: Float, val t: Float, val r: Float, val b: Float) {
        val w: Float get() = r - l
        val h: Float get() = b - t
        fun overlaps(o: RectF, eps: Float = 0.5f): Boolean =
            (minOf(r, o.r) - maxOf(l, o.l)) > eps && (minOf(b, o.b) - maxOf(t, o.t)) > eps
        fun contains(x: Float, y: Float): Boolean = x in l..r && y in t..b
    }

    data class Slot(
        val seatIndex: Int,
        val isBusiness: Boolean,
        val cell: RectF,
        val tex: RectF,
        val label: RectF
    )

    data class Plan(
        val slots: List<Slot>,
        val bizBox: RectF?,
        val galley: RectF?,
        val ecoBox: RectF,
        val bizHeaderBottom: Float,
        val ecoHeaderBottom: Float,
        val ecoColCenters: List<Float>,
        val yBot: Float
    )

    fun plan(
        w: Float, h: Float, density: Float,
        bizPositions: List<Pair<Int, Int>>, // (gridRow, gridCol)
        ecoPositions: List<Pair<Int, Int>>, // (gridRow, gridCol)
        cols: Int,
        texAspect: Float = 1.6f
    ): Plan {
        fun d(dp: Float) = dp * density
        val cx = w * 0.5f
        val yTop = h * 0.098f
        val yBot = h * 0.865f
        val totalSpan = yBot - yTop

        val bizRows = (bizPositions.maxOfOrNull { it.first } ?: -1) + 1
        val ecoRows = maxOf(1, (ecoPositions.maxOfOrNull { it.first } ?: -1) + 1)
        val safeCols = maxOf(3, cols).coerceAtMost(4)

        val slots = ArrayList<Slot>()
        var bizBox: RectF? = null
        var galley: RectF? = null
        var bizHeaderBottom = yTop
        var ecoBoxTop = yTop

        if (bizRows > 0) {
            val galleyGap = d(6f)
            val galleyH = d(21f)
            val rowsSpan = (totalSpan - galleyGap * 2 - galleyH).coerceAtLeast(d(80f))
            val bizWeight = bizRows * 1.30f
            val bizBoxH = rowsSpan * (bizWeight / (bizWeight + ecoRows.toFloat()))
            val bizBoxW = w * 0.80f
            bizBox = RectF(cx - bizBoxW / 2f, yTop, cx + bizBoxW / 2f, yTop + bizBoxH)

            val bizHeadH = d(16f)
            bizHeaderBottom = yTop + bizHeadH
            val bizGridH = (bizBoxH - bizHeadH - d(3f)).coerceAtLeast(d(30f))
            val bizPitch = bizGridH / bizRows
            val bizColGap = w * 0.10f
            val bizCellW = minOf(w * 0.21f, d(78f))

            val galleyTop = yTop + bizBoxH + galleyGap
            galley = RectF(w * 0.17f, galleyTop, w * 0.83f, galleyTop + galleyH)
            ecoBoxTop = galleyTop + galleyH + galleyGap

            bizPositions.forEachIndexed { idx, (gr, gc) ->
                val cellCenterX = if (gc == 0) cx - bizColGap / 2f - bizCellW / 2f else cx + bizColGap / 2f + bizCellW / 2f
                val rowTop = bizHeaderBottom + gr * bizPitch
                val cell = RectF(cellCenterX - bizCellW / 2f, rowTop, cellCenterX + bizCellW / 2f, rowTop + bizPitch)
                slots.add(makeSlot(idx, true, cell, texAspect, density))
            }
        }

        val ecoBoxH = (yBot - ecoBoxTop).coerceAtLeast(d(60f))
        val ecoBox = RectF(cx - w * 0.42f, ecoBoxTop, cx + w * 0.42f, ecoBoxTop + ecoBoxH)
        val ecoHeaderBottom = ecoBoxTop + d(31f)
        val ecoAreaH = (yBot - d(4f) - ecoHeaderBottom).coerceAtLeast(d(40f))
        val ecoPitch = ecoAreaH / ecoRows
        val colSpacing = w * (if (safeCols == 3) 0.235f else 0.19f)
        val ecoCellW = colSpacing * 0.98f
        val ecoColCenters = (0 until safeCols).map { cx + (it - (safeCols - 1) / 2f) * colSpacing }

        ecoPositions.forEachIndexed { eIdx, (gr, gc) ->
            val cellCenterX = cx + (gc - (safeCols - 1) / 2f) * colSpacing
            val rowTop = ecoHeaderBottom + gr * ecoPitch
            val cell = RectF(cellCenterX - ecoCellW / 2f, rowTop, cellCenterX + ecoCellW / 2f, rowTop + ecoPitch)
            slots.add(makeSlot(bizPositions.size + eIdx, false, cell, texAspect, density))
        }

        return Plan(slots, bizBox, galley, ecoBox, bizHeaderBottom, ecoHeaderBottom, ecoColCenters, yBot)
    }

    private fun makeSlot(seatIndex: Int, isBiz: Boolean, cell: RectF, texAspect: Float, density: Float): Slot {
        fun d(dp: Float) = dp * density
        val texCx = cell.l + cell.w / 2f
        val pillH = d(12f)
        val gap = d(1.8f)
        val maxW = cell.w * 0.98f
        val maxH = (cell.h - pillH - gap - d(2f)).coerceAtLeast(d(12f))
        var dw = maxW
        var dh = dw / texAspect
        if (dh > maxH) { dh = maxH; dw = dh * texAspect }
        // 「贴图 + 下方紧贴标签胶囊」作为整体在格内垂直居中，标签与椅子绝不分离
        val groupH = dh + gap + pillH
        val groupTop = cell.t + ((cell.h - groupH) / 2f).coerceAtLeast(0f)
        val tex = RectF(texCx - dw / 2f, groupTop, texCx + dw / 2f, groupTop + dh)
        val pillW = cell.w * 0.96f
        val lblTop = groupTop + dh + gap
        val label = RectF(texCx - pillW / 2f, lblTop, texCx + pillW / 2f, lblTop + pillH)
        return Slot(seatIndex, isBiz, cell, tex, label)
    }
}
