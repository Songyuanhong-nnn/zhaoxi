package com.zhaoxi.app.rocket

import kotlin.math.abs

/**
 * 火箭模型可视几何规划（纯 Kotlin，JVM 单测可直接验证）：
 * - 贴图 PNG 含透明留白，先按非透明像素包围盒裁剪再绘制，避免箭体被缩成细线；
 * - 侧助推器对称排布在芯级外侧（内侧略微嵌入贴合，芯级在上层遮盖接缝），任意相邻助推器之间保持正间距绝不互相重叠。
 */
object RocketModelViewLogic {

    data class SrcBox(val left: Int, val top: Int, val width: Int, val height: Int)

    /** 由像素 alpha 查询函数求非透明内容包围盒（找不到非透明像素时回退全图）。 */
    fun computeAlphaBounds(width: Int, height: Int, minAlpha: Int = 16, alphaAt: (x: Int, y: Int) -> Int): SrcBox {
        if (width <= 0 || height <= 0) return SrcBox(0, 0, 1, 1)
        var minX = width; var minY = height; var maxX = -1; var maxY = -1
        for (y in 0 until height) {
            for (x in 0 until width) {
                if (alphaAt(x, y) > minAlpha) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        if (maxX < minX || maxY < minY) return SrcBox(0, 0, width, height)
        return SrcBox(minX, minY, maxX - minX + 1, maxY - minY + 1)
    }

    data class BoosterSlot(
        /** 相对整箭中心 X 的水平偏移 */
        val centerOffsetX: Float,
        /** 相对整箭中心 Y 的垂直偏移 */
        val centerOffsetY: Float,
        val w: Float,
        val h: Float,
        val sideSign: Int,
        val indexOnSide: Int
    )

    data class StackPlan(
        val coreW: Float,
        val coreH: Float,
        val totalW: Float,
        val boosters: List<BoosterSlot>
    )

    /**
     * 计算芯级 + 侧助推器的无重叠排布（返回相对整箭中心的坐标偏移）。
     * boosterCount 支持 0/2/4/6（奇数向下取偶对齐成对）。
     */
    fun planStack(maxW: Float, maxH: Float, hullSrcAspect: Float, boosterSrcAspect: Float, boosterCount: Int): StackPlan {
        require(maxW > 0f && maxH > 0f) { "area must be positive" }
        val sidePairs = (boosterCount.coerceIn(0, 6) / 2)
        val safeHullAspect = hullSrcAspect.coerceIn(0.05f, 2f)
        val safeBAspect = boosterSrcAspect.coerceIn(0.05f, 2f)

        fun rawGeometry(coreH: Float): Triple<Float, Float, List<Float>> {
            val coreW = coreH * safeHullAspect
            val bH = coreH * 0.74f
            val bW = bH * safeBAspect
            val gap = maxOf(coreW * 0.16f, bW * 0.08f) // 相邻助推器净间距（>0）
            val innerAttach = bW * 0.36f // 内侧嵌入芯级背后贴合，不悬空
            val firstCx = coreW / 2f - innerAttach + bW / 2f
            val step = bW + gap
            val offsets = (0 until sidePairs).map { i -> firstCx + i * step }
            val outerHalfW = if (sidePairs == 0) coreW / 2f else offsets.last() + bW / 2f
            return Triple(coreW, outerHalfW * 2f, listOf(bW, bH).let { listOf(it[0], it[1]) })
        }

        // 用 coreH=1 求总宽比例因子，直接解出满足 maxW 与 maxH 的最大 coreH
        val unitCoreW = 1f * safeHullAspect
        val unitBw = 0.74f * safeBAspect
        val unitGap = maxOf(unitCoreW * 0.16f, unitBw * 0.08f)
        val unitInnerAttach = unitBw * 0.36f
        val unitFirstCx = unitCoreW / 2f - unitInnerAttach + unitBw / 2f
        val unitOuterHalf = if (sidePairs == 0) unitCoreW / 2f else (unitFirstCx + (sidePairs - 1) * (unitBw + unitGap)) + unitBw / 2f
        val widthPerCoreH = (2f * unitOuterHalf).coerceAtLeast(0.01f)
        val coreH = minOf(maxH, maxW / widthPerCoreH)
        val coreW = coreH * safeHullAspect
        val bH = coreH * 0.74f
        val bW = bH * safeBAspect
        val gap = maxOf(coreW * 0.16f, bW * 0.08f)
        val innerAttach = bW * 0.36f
        val firstCx = coreW / 2f - innerAttach + bW / 2f
        val step = bW + gap

        // 助推器底部对齐芯级底部略上方（约芯高 5% 处），视觉重心自然
        val coreHalfH = coreH / 2f
        val boosterCyOffset = coreHalfH * 0.90f - bH / 2f - coreH * 0.03f

        val slots = ArrayList<BoosterSlot>()
        for (side in listOf(-1, 1)) {
            for (i in 0 until sidePairs) {
                val cxOff = side * (firstCx + i * step)
                slots.add(BoosterSlot(cxOff, boosterCyOffset, bW, bH, side, i))
            }
        }
        val totalW = 2f * (if (sidePairs == 0) coreW / 2f else firstCx + (sidePairs - 1) * step + bW / 2f)
        return StackPlan(coreW = coreW, coreH = coreH, totalW = totalW, boosters = slots)
    }
}
