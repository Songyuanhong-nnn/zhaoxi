package com.zhaoxi.app.town

/**
 * 小镇浮动交互标签（黑色小胶囊 tag）屏幕级防碰撞排布（纯 Kotlin，可 JVM 单测）。
 *
 * 规则：
 * - 高优先级（离玩家最近）优先占位；
 * - 后续标签若与已放置标签的外扩矩形相交（外扩 gapPx/2，保证任意方向净间距 ≥ gapPx），
 *   按整框高度 + gapPx 逐层向上（再尝试向下）让位，让不开的直接不显示，绝不让两个标签重叠或挤在一起。
 */
object TownTagLayout {
    data class Candidate(val key: String, val preferredLeft: Float, val preferredTop: Float, val w: Float, val h: Float, val priority: Int)
    data class Placed(val key: String, val left: Float, val top: Float, val w: Float, val h: Float)
    private data class Box(val l: Float, val t: Float, val r: Float, val b: Float)

    fun minClearance(a: Placed, b: Placed): Float {
        val hGap = maxOf(0f, maxOf(a.left - (b.left + b.w), b.left - (a.left + a.w)))
        val vGap = maxOf(0f, maxOf(a.top - (b.top + b.h), b.top - (a.top + a.h)))
        // 矩形间最短欧氏距离（水平与垂直都不重叠时为斜角距离）
        return if (hGap == 0f || vGap == 0f) hGap + vGap else kotlin.math.hypot(hGap.toDouble(), vGap.toDouble()).toFloat()
    }

    fun layoutLabels(candidates: List<Candidate>, screenW: Float, screenH: Float, gapPx: Float): List<Placed> {
        if (candidates.isEmpty()) return emptyList()
        val sorted = candidates.sortedBy { it.priority }
        val placedBoxes = ArrayList<Box>()
        val out = ArrayList<Placed>()
        for (c in sorted) {
            if (c.w <= 0f || c.h <= 0f) continue
            val left = c.preferredLeft.coerceIn(4f, (screenW - c.w - 4f).coerceAtLeast(4f))
            val step = c.h + gapPx
            val candidatesTops = ArrayList<Float>()
            for (k in 0..5) candidatesTops.add(c.preferredTop - k * step)
            candidatesTops.add(c.preferredTop + step)
            candidatesTops.add(c.preferredTop + 2f * step)
            var chosenTop: Float? = null
            for (rawTop in candidatesTops) {
                val top = rawTop.coerceIn(4f, (screenH - c.h - 4f).coerceAtLeast(4f))
                // 与已有标签外扩 gapPx/2 检查矩形相交（保证四周含斜向净间距 ≥ gapPx）
                val box = Box(left - gapPx / 2f, top - gapPx / 2f, left + c.w + gapPx / 2f, top + c.h + gapPx / 2f)
                val conflict = placedBoxes.any { p -> box.l < p.r && box.r > p.l && box.t < p.b && box.b > p.t }
                if (!conflict) { chosenTop = top; break }
            }
            if (chosenTop != null) {
                // 已放置框同样记录外扩 gapPx/2 后的边界：双方各外扩一半，相交判定才能保证净间距 ≥ gapPx
                placedBoxes.add(Box(left - gapPx / 2f, chosenTop - gapPx / 2f, left + c.w + gapPx / 2f, chosenTop + c.h + gapPx / 2f))
                out.add(Placed(c.key, left, chosenTop, c.w, c.h))
            }
        }
        return out
    }
}
