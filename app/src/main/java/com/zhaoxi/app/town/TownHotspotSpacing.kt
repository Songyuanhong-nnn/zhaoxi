package com.zhaoxi.app.town

import com.zhaoxi.app.ui.screens.Hotspot
import kotlin.math.sqrt

/**
 * 小镇交互热区与视觉光圈间距优化（纯 Kotlin，无 Android 依赖，可单测）。
 *
 * 背景：旧版室内交互圈统一画在 y+20 位置（与相邻热区重叠，例如咖啡馆吧台画在 y=140 正好压住 y=140 的买咖啡热区），
 * 且绘制光圈与点击/寻路热区使用了两套不同坐标，导致「看着圈点，触发的却是隔壁点」。
 *
 * 间距目标：按用户要求「所有场景分散一点点，大概隔一个气球的大小」。
 * 场景里气球半径为 4.4 世界单位（直径 8.8），我们取相邻静态交互圈边缘的净间距目标 ≥ 11 单位（略大于一个气球直径），
 * 并对参与排斥的圆圈画在热区自身 (x, y) 圆心（所见即所点）。
 */
object TownHotspotSpacing {
    const val BALLOON_RADIUS = 4.4f
    const val BALLOON_DIAMETER = BALLOON_RADIUS * 2f // 8.8
    const val TARGET_CLEAR_GAP = 11f // 净间距目标：大于 1 个气球直径

    /** 光圈圆心相对热区原点的纵向偏移：统一为 0（画在热区圆心，与点击判定中心完全一致）。 */
    const val RING_Y_OFFSET = 0f

    fun ringRadius(h: Hotspot, near: Boolean): Float =
        if (near) (h.radius * 0.44f).coerceIn(10f, 14.5f)
        else (h.radius * 0.32f).coerceIn(7.5f, 10.5f)

    private fun isDynamic(id: String): Boolean =
        id.startsWith("agent:") || id.startsWith("peer:") || id.startsWith("bdayNpc:") || id.startsWith("local:")

    private fun mobility(h: Hotspot): Float = when {
        isDynamic(h.id) -> 0f // 活动 NPC 位置不推，也不让它们把建筑热区推得每秒乱晃
        h.id == "back" -> 0f  // 出口位置钉死不动
        h.id.startsWith("door_") || h.id.endsWith("_door") -> 0.2f // 门口只做小幅微调
        else -> 1f
    }

    private fun maxShift(h: Hotspot, indoor: Boolean): Float = when {
        mobility(h) == 0f -> 0f
        mobility(h) < 1f -> 10f
        indoor -> 22f
        else -> 28f
    }

    /**
     * 确定性松弛分散：只调整静态交互点，返回新列表（顺序与原列表一致，id/文案/半径保持不变，只微调 x, y）。
     * 对任意两点要求视觉光圈圆心距 ≥ 两圈半径之和 + minGap（通过多轮成对推开逼近该目标，并受最大位移约束避免飘离建筑）。
     */
    fun relax(spots: List<Hotspot>, indoor: Boolean, minGap: Float = TARGET_CLEAR_GAP): List<Hotspot> {
        if (spots.size < 2) return spots
        val orig = spots.map { it.x to it.y }
        val xs = FloatArray(spots.size) { spots[it].x }
        val ys = FloatArray(spots.size) { spots[it].y }
        val radii = FloatArray(spots.size) { ringRadius(spots[it], near = false) }

        repeat(36) {
            var anyMoved = false
            for (i in spots.indices) {
                if (mobility(spots[i]) == 0f) continue
                for (j in i + 1 until spots.size) {
                    if (mobility(spots[j]) == 0f && spots[j].id != "back") continue
                    val dx = xs[j] - xs[i]
                    val dy = ys[j] - ys[i]
                    val need = radii[i] + radii[j] + minGap
                    val d2 = dx * dx + dy * dy
                    if (d2 >= need * need) continue
                    val d = if (d2 < 1e-4f) 0.01f else sqrt(d2)
                    // 重合或几乎重合时给确定性的方向（按索引奇偶错开），避免除零
                    val ux = if (d2 < 1e-4f) (if (i % 2 == 0) 1f else -1f) else dx / d
                    val uy = if (d2 < 1e-4f) 0.3f else dy / d
                    val overlap = need - d
                    val wi = mobility(spots[i])
                    val wj = mobility(spots[j])
                    val wSum = wi + wj
                    if (wSum <= 0f) continue
                    val shareI = wj / wSum
                    val shareJ = wi / wSum
                    val push = overlap * 0.62f // 阻尼步长，平滑收敛不震荡
                    xs[i] -= ux * push * shareI; ys[i] -= uy * push * shareI
                    xs[j] += ux * push * shareJ; ys[j] += uy * push * shareJ
                    anyMoved = true
                }
            }
            // 约束单点位移上限与边界（防止推离原建筑太远）
            for (i in spots.indices) {
                val (ox, oy) = orig[i]
                val ms = maxShift(spots[i], indoor)
                val dx = xs[i] - ox; val dy = ys[i] - oy
                val dist = sqrt(dx * dx + dy * dy)
                if (dist > ms && dist > 1e-4f) {
                    xs[i] = ox + dx / dist * ms
                    ys[i] = oy + dy / dist * ms
                }
                if (mobility(spots[i]) > 0f) {
                    if (indoor) {
                        xs[i] = xs[i].coerceIn(44f, 316f)
                        ys[i] = ys[i].coerceIn(78f, 206f)
                    } else {
                        xs[i] = xs[i].coerceIn(20f, 1260f)
                        ys[i] = ys[i].coerceIn(92f, 784f)
                    }
                } else {
                    xs[i] = ox; ys[i] = oy
                }
            }
            if (!anyMoved) return@repeat
        }
        return spots.mapIndexed { idx, h -> h.copy(x = xs[idx], y = ys[idx]) }
    }
}
