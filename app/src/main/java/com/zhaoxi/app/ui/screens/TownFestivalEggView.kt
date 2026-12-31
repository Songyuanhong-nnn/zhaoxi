package com.zhaoxi.app.ui.screens

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp
import com.zhaoxi.app.data.TownTheme
import com.zhaoxi.app.town.FestivalEggCatalog
import com.zhaoxi.app.town.FireworkStyle
import com.zhaoxi.app.town.HandSlots
import com.zhaoxi.app.town.HeldProp
import com.zhaoxi.app.town.SkyMotif
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 小镇节庆彩蛋与灯雾自绘视图（全部 Canvas 矢量绘制，零外部贴图）：
 * - 手持道具严格左右手各一（最多两件，伞由天气层绘制）；
 * - 路灯与手提灯在雾层之后绘制暖光弥散光晕，使灯下周围清晰透亮；
 * - 全年节庆烟花多形态绽放与民俗天景（孔明灯、金龙云游、驯鹿雪橇、满月玉兔、喜鹊银河、花瓣雨等）；
 * - 天空元素统一放在排序队列 sortY=1f 天空早层，建筑与人物自然遮挡下半部，绝不穿模压框。
 */
object TownFestivalEggView {

    /** 计算左右手非伞道具的屏幕侧向（+1 右外侧、-1 左外侧）；严格与 HandSlots 双槽一致。 */
    fun renderHandSide(hands: Pair<HeldProp?, HeldProp?>): List<Pair<HeldProp, Int>> {
        val hasUmb = hands.first == HeldProp.UMBRELLA || hands.second == HeldProp.UMBRELLA
        val rest = listOfNotNull(hands.first, hands.second).filter { it != HeldProp.UMBRELLA }
        if (rest.isEmpty()) return emptyList()
        return if (hasUmb) {
            listOf(rest.first() to -1)
        } else {
            if (rest.size == 1) listOf(rest.first() to 1) else listOf(rest[0] to -1, rest[1] to 1)
        }
    }

    private fun floorMod(a: Int, b: Int): Int = ((a % b) + b) % b

    /**
     * 绘制手持道具实体（不含伞，伞由 TownWeatherView.drawNpcGear 画）。
     * @return 若该道具本身是发光提灯，返回其灯芯世界坐标用于雾后光晕，否则 null。
     */
    fun drawHandPropItem(
        env: TownDrawEnv,
        prop: HeldProp,
        hx: Float,
        hy: Float,
        dir: Int,
        seed: Float,
        accent: Color,
        t: Float
    ): Pair<Float, Float>? {
        with(env) {
            when (prop) {
                HeldProp.UMBRELLA -> return null
                HeldProp.LANTERN -> {
                    val lx = hx + dir * 2.5f
                    val ly = hy + 6f
                    line(hx, hy, lx, hy - 1f, Color(0xFF5D4037), 1.2f)
                    line(lx, hy - 1f, lx, ly - 4f, Color(0xFF4E342E), 0.9f)
                    R(lx - 4.2f, ly - 4.2f, 8.4f, 1.8f, Color(0xFFD4A017))
                    R(lx - 3.8f, ly - 2.4f, 7.6f, 7.8f, Color(0xFFE53935))
                    R(lx - 2.5f, ly - 1.6f, 5f, 6.2f, Color(0xFFFFF3B0))
                    C(lx, ly + 1.8f, 1.6f, Color(0xFFFFFFFF))
                    R(lx - 4.2f, ly + 5.4f, 8.4f, 1.5f, Color(0xFFD4A017))
                    line(lx, ly + 6.8f, lx + sin(t * 4f + seed) * 0.8f, ly + 10.5f, Color(0xFFD32F2F), 1.2f)
                    return lx to ly
                }
                HeldProp.RABBIT_LANTERN -> {
                    val lx = hx + dir * 2f; val ly = hy + 5f
                    line(hx, hy, lx, ly - 6f, Color(0xFFB03A2E), 0.9f)
                    O(lx - 2.3f, ly - 7.5f, 1.3f, 3.6f, Color(0xFFFFF8F0))
                    O(lx + 2.3f, ly - 7.5f, 1.3f, 3.6f, Color(0xFFFFF8F0))
                    O(lx - 2.3f, ly - 7.3f, 0.6f, 2.4f, Color(0xFFFFB6C1))
                    O(lx + 2.3f, ly - 7.3f, 0.6f, 2.4f, Color(0xFFFFB6C1))
                    O(lx, ly, 4.8f, 4.2f, Color(0xFFFFFDF7))
                    C(lx - 1.7f, ly - 0.6f, 0.6f, Color(0xFFD32F2F))
                    C(lx + 1.7f, ly - 0.6f, 0.6f, Color(0xFFD32F2F))
                    C(lx, ly + 0.9f, 0.7f, Color(0xFFFF7043))
                    return lx to ly
                }
                HeldProp.PALACE_LANTERN -> {
                    val lx = hx + dir * 2f; val ly = hy + 4.5f
                    line(hx, hy, lx, ly - 6f, Color(0xFF4E342E), 1f)
                    pathTri(lx - 5.5f, ly - 3.5f, lx + 5.5f, ly - 3.5f, lx, ly - 6.5f, Color(0xFFD4A017))
                    R(lx - 4.6f, ly - 3.5f, 9.2f, 7.5f, Color(0xFFC62828))
                    R(lx - 1.6f, ly - 3.5f, 3.2f, 7.5f, Color(0xFFFFD54F).copy(alpha = 0.85f))
                    R(lx - 5f, ly + 4f, 10f, 1.6f, Color(0xFFD4A017))
                    line(lx, ly + 5.6f, lx + sin(t * 4f) * 0.9f, ly + 9.5f, Color(0xFFFFB300), 1.2f)
                    return lx to ly
                }
                HeldProp.PUMPKIN_LANTERN -> {
                    val lx = hx + dir * 2f; val ly = hy + 5f
                    line(hx, hy - 1f, lx, ly - 5f, Color(0xFF5D4037), 1f)
                    line(lx, ly - 5f, lx, ly - 3.5f, Color(0xFF2E7D32), 1.4f)
                    O(lx, ly, 5.2f, 4.4f, Color(0xFFFF7043))
                    O(lx - 2.5f, ly, 2.2f, 4.2f, Color(0xFFE64A19))
                    O(lx + 2.5f, ly, 2.2f, 4.2f, Color(0xFFFF8F00))
                    pathTri(lx - 2.8f, ly - 1f, lx - 1f, ly - 1f, lx - 1.9f, ly - 2.4f, Color(0xFFFFF59D))
                    pathTri(lx + 1f, ly - 1f, lx + 2.8f, ly - 1f, lx + 1.9f, ly - 2.4f, Color(0xFFFFF59D))
                    R(lx - 2.2f, ly + 1.2f, 4.4f, 1.3f, Color(0xFFFFF59D))
                    return lx to ly
                }
                HeldProp.SPARKLER -> {
                    val tipX = hx + dir * 4.5f; val tipY = hy - 9f
                    line(hx, hy, tipX, tipY, Color(0xFF90A4AE), 1.1f)
                    C(tipX, tipY, 2.4f, Color(0xFFFFF59D))
                    for (k in 0 until 8) {
                        val a = k * 0.7854f + t * 6f + seed
                        val r1 = 2.2f + (k % 2) * 1.2f
                        val r2 = 5.2f + sin(t * 18f + k * 2f) * 1.6f
                        line(tipX + cos(a) * r1, tipY + sin(a) * r1, tipX + cos(a) * r2, tipY + sin(a) * r2, if (k % 2 == 0) Color(0xFFFFD54F) else Color(0xFFFFFFFF), 1f)
                    }
                    return tipX to tipY
                }
                HeldProp.FU_CARD -> {
                    val cx = hx + dir * 1f; val cy = hy - 4f
                    pathTri(cx, cy - 5.2f, cx + 4.6f, cy, cx, cy + 5.2f, Color(0xFFD32F2F))
                    pathTri(cx, cy - 5.2f, cx - 4.6f, cy, cx, cy + 5.2f, Color(0xFFE53935))
                    T("福", cx, cy + 1.2f, 4.8f, Color(0xFFFFE082), bold = true)
                }
                HeldProp.RED_PACKET -> {
                    R(hx - 3f, hy - 6.5f, 6f, 7.5f, Color(0xFFE53935))
                    R(hx - 3f, hy - 6.5f, 6f, 2.4f, Color(0xFFC62828))
                    C(hx, hy - 4.2f, 1.3f, Color(0xFFFFD54F))
                }
                HeldProp.ZONGZI -> {
                    pathTri(hx - 4.5f, hy + 1f, hx + 4.5f, hy + 1f, hx, hy - 7f, Color(0xFF2E7D32))
                    pathTri(hx - 4.5f, hy + 1f, hx, hy - 7f, hx - 1f, hy + 1f, Color(0xFF43A047))
                    line(hx - 3.4f, hy - 1.5f, hx + 3.4f, hy - 1.5f, Color(0xFFD32F2F), 0.9f)
                    line(hx, hy - 6.4f, hx, hy + 1f, Color(0xFFD32F2F), 0.9f)
                }
                HeldProp.MUGWORT -> {
                    O(hx - 2f, hy - 4f, 1.5f, 4.5f, Color(0xFF388E3C))
                    O(hx + 1.8f, hy - 4.8f, 1.5f, 4.8f, Color(0xFF66BB6A))
                    O(hx, hy - 6f, 1.3f, 4.5f, Color(0xFF81C784))
                    R(hx - 3.2f, hy + 0.5f, 6.4f, 1.6f, Color(0xFFE53935))
                }
                HeldProp.MOONCAKE -> {
                    O(hx, hy - 3f, 4.6f, 3.4f, Color(0xFFE65100))
                    O(hx, hy - 3.4f, 4.3f, 3.1f, Color(0xFFFFB74D))
                    C(hx, hy - 3.4f, 1.4f, Color(0xFFD4A017))
                }
                HeldProp.OSMANTHUS -> {
                    line(hx, hy, hx - dir * 3f, hy - 9f, Color(0xFF5D4037), 1f)
                    O(hx - dir * 1f, hy - 4f, 2f, 1f, Color(0xFF43A047))
                    for (k in 0..5) C(hx - dir * (2f + (k % 3)) , hy - 8f + (k / 3) * 2.2f, 1.1f, Color(0xFFFFC107))
                }
                HeldProp.FLOWER -> {
                    line(hx, hy + 1f, hx + dir * 1.5f, hy - 8f, Color(0xFF2E7D32), 1.1f)
                    O(hx - dir * 1.5f, hy - 3f, 1.8f, 0.9f, Color(0xFF43A047))
                    val fc = if (accent != Color.Unspecified) accent else Color(0xFFE91E63)
                    for (k in 0 until 5) {
                        val a = k * 1.2566f + t * 0.4f
                        C(hx + dir * 1.5f + cos(a) * 2f, hy - 8f + sin(a) * 2f, 1.6f, fc)
                    }
                    C(hx + dir * 1.5f, hy - 8f, 1.3f, Color(0xFFFFEB3B))
                }
                HeldProp.BOUQUET -> {
                    pathTri(hx - 4f, hy - 5f, hx + 4f, hy - 5f, hx, hy + 4f, Color(0xFFD7A86E))
                    C(hx - 2.5f, hy - 6f, 2.2f, accent)
                    C(hx + 2.5f, hy - 6f, 2.2f, Color(0xFFFFD54F))
                    C(hx, hy - 8.5f, 2.3f, Color(0xFFE91E63))
                    line(hx - 2f, hy - 1f, hx + 2f, hy - 1f, Color(0xFF43A047), 1.1f)
                }
                HeldProp.QINGTUAN -> {
                    O(hx, hy, 5.2f, 1.6f, Color(0xFFD7A86E))
                    C(hx - 2f, hy - 1.8f, 2.3f, Color(0xFF2E7D32))
                    C(hx + 2f, hy - 1.8f, 2.3f, Color(0xFF43A047))
                }
                HeldProp.CANDY_CANE -> {
                    line(hx, hy + 1f, hx, hy - 6f, Color.White, 2f)
                    for (k in 0 until 4) line(hx, hy - k * 2f, hx, hy - k * 2f - 0.8f, Color(0xFFE53935), 2.1f)
                    O(hx + 1.8f, hy - 6f, 1.8f, 1.8f, Color.White)
                }
                HeldProp.GIFT_BOX -> {
                    R(hx - 4f, hy - 6.5f, 8f, 7f, accent)
                    R(hx - 0.9f, hy - 6.5f, 1.8f, 7f, Color(0xFFFFD54F))
                    R(hx - 4f, hy - 3.8f, 8f, 1.4f, Color(0xFFFFD54F))
                    O(hx - 1.8f, hy - 7.5f, 1.6f, 1.2f, Color(0xFFFFD54F))
                    O(hx + 1.8f, hy - 7.5f, 1.6f, 1.2f, Color(0xFFFFD54F))
                }
                HeldProp.CANDY_PAIL -> {
                    R(hx - 3.6f, hy - 5f, 7.2f, 6f, Color(0xFFFF7043))
                    O(hx, hy - 5f, 3.6f, 1.2f, Color(0xFFE64A19))
                    C(hx - 2f, hy - 6.8f, 1.4f, Color(0xFFFFD54F)); C(hx + 1.8f, hy - 6.6f, 1.4f, Color(0xFF66BB6A))
                    C(hx, hy - 2.5f, 1.2f, Color(0xFFFFE082))
                }
                HeldProp.BALLOON -> {
                    val sway = sin(t * 2.2f + seed) * 1.5f
                    line(hx, hy, hx + sway, hy - 16f, Color(0xFFECEFF1), 0.8f)
                    O(hx + sway, hy - 20f, 4.4f, 5.2f, accent)
                    C(hx + sway - 1.3f, hy - 21.5f, 1.1f, Color.White.copy(alpha = 0.6f))
                }
                HeldProp.MINI_FLAG -> {
                    line(hx, hy + 1f, hx, hy - 15f, Color(0xFFD7A86E), 1.2f)
                    val wv = sin(t * 6f) * 0.9f
                    pathTri(hx, hy - 15f, hx + dir * 9f, hy - 12.5f + wv, hx, hy - 9f, Color(0xFFE53935))
                }
                HeldProp.BOOK -> {
                    R(hx - 5f, hy - 5.5f, 10f, 6f, Color(0xFF5D4037))
                    R(hx - 4.4f, hy - 5f, 4.2f, 4.8f, Color(0xFFFFF8E1))
                    R(hx + 0.2f, hy - 5f, 4.2f, 4.8f, Color(0xFFFFF8E1))
                    line(hx - 3.5f, hy - 3f, hx - 1.2f, hy - 3f, Color(0xFF8D6E63), 0.7f)
                    line(hx + 1.2f, hy - 3f, hx + 3.5f, hy - 3f, Color(0xFF8D6E63), 0.7f)
                }
                HeldProp.HOT_BOWL -> {
                    pathTri(hx - 4.5f, hy - 3f, hx + 4.5f, hy - 3f, hx + 2.8f, hy + 1.5f, Color(0xFF3F51B5))
                    pathTri(hx + 4.5f, hy - 3f, hx - 4.5f, hy - 3f, hx - 2.8f, hy + 1.5f, Color(0xFF5C6BC0))
                    O(hx, hy - 3f, 4.5f, 1.3f, Color(0xFFFFF8E1))
                    for (k in 0..1) {
                        val ph = (t * 0.7f + k * 0.5f) % 1f
                        C(hx - 1.5f + k * 3f + sin(t * 3f + k) * 0.8f, hy - 5f - ph * 6f, 1.1f + ph, Color(0xCCFFFFFF).copy(alpha = 0.55f * (1f - ph)))
                    }
                }
                HeldProp.TEA_CUP -> {
                    R(hx - 3f, hy - 4.5f, 6f, 4.5f, Color(0xFFFFFFFF))
                    O(hx, hy, 4.2f, 1.1f, Color(0xFFD7CCC8))
                    val ph = (t * 0.9f) % 1f
                    C(hx + sin(t * 4f) * 0.6f, hy - 6f - ph * 4f, 1f + ph * 0.8f, Color(0xBBFFFFFF).copy(alpha = 0.5f * (1f - ph)))
                }
            }
        }
        return null
    }

    /** 判断道具是否为发光体（用于雾后与夜间弥散光晕收集）。 */
    fun isGlowingProp(prop: HeldProp?): Boolean = prop in setOf(
        HeldProp.LANTERN, HeldProp.RABBIT_LANTERN, HeldProp.PALACE_LANTERN, HeldProp.PUMPKIN_LANTERN, HeldProp.SPARKLER
    )

    /**
     * 天空层节庆主题烟花（sortY=1f 早层调用，配合颜色与绽放形态绘制，确定性种子不闪烁）。
     * @param burstStartWallMs 手动触发的庆典烟花起始时刻（>0 时在此后 14 秒内密集连放 18 发）
     * @param wallMs 当前现实毫秒
     */
    fun drawFireworksLayer(
        env: TownDrawEnv,
        theme: TownTheme,
        t: Float,
        wallMs: Long,
        burstStartWallMs: Long
    ) {
        val spec = FestivalEggCatalog.specFor(theme) ?: return
        val cols = spec.colors.map { Color(it) }
        // 1) 自动烟花：每个 5 分钟周期的前 9 秒绽放一轮 6 发；午夜 23:59 最后 10 秒也自动触发
        val periodMs = 5 * 60 * 1000L
        val intoPeriod = wallMs % periodMs
        val autoActive = intoPeriod < 9000L
        val manualInto = if (burstStartWallMs > 0L) wallMs - burstStartWallMs else -1L
        val manualActive = manualInto in 0L..16_000L

        with(env) {
            val totalBursts = if (manualActive) 18 else if (autoActive) 7 else 0
            for (b in 0 until totalBursts) {
                val offsetMs = if (manualActive) b * 780L else b * 1050L
                val localMs = if (manualActive) manualInto - offsetMs else intoPeriod - offsetMs
                if (localMs < 0L) continue
                val ph = (localMs / 1900.0).toFloat() // 0..1 单发烟花生命周期约 1.9s
                if (ph >= 1f) continue
                val seed = b * 37 + (wallMs / periodMs).toInt() * 11 + 5
                val fx = 70f + floorMod(seed * 97, 1020).toFloat()
                val peakY = 36f + floorMod(seed * 53, 74).toFloat()
                val col = cols[b % cols.size]
                val col2 = cols[(b + 1) % cols.size]

                if (ph < 0.18f) {
                    // 上升阶段：金色升空曳光与细烟尾
                    val up = ph / 0.18f
                    val cy = 175f + (peakY - 175f) * up
                    line(fx, cy + 16f, fx, cy, Color(0xFFFFE082).copy(alpha = 0.85f), 1.4f)
                    C(fx, cy, 2f, Color(0xFFFFFFFF))
                    continue
                }
                val bp = ((ph - 0.18f) / 0.82f).coerceIn(0f, 1f)
                val alpha = (1f - bp).coerceIn(0f, 1f)
                val ease = 1f - (1f - bp) * (1f - bp)
                drawSingleBurst(env.ds, env, spec.fireworkStyle, fx, peakY, ease, bp, alpha, col, col2, t + b)
            }
        }
    }

    private fun drawSingleBurst(
        scope: DrawScope, env: TownDrawEnv, style: FireworkStyle,
        cx: Float, cy: Float, ease: Float, bp: Float, alpha: Float, col: Color, col2: Color, t: Float
    ) {
        with(env) {
            when (style) {
                FireworkStyle.PEONY -> {
                    // 重彩牡丹：大圆球花团 + 金色花心与亮白星点
                    for (k in 0 until 30) {
                        val a = k * (6.28318f / 30f)
                        val rr = (32f + (k % 3) * 5f) * ease
                        val py = cy + sin(a) * rr + bp * bp * 16f
                        val px = cx + cos(a) * rr
                        C(px, py, 2.4f * (1f - bp * 0.6f), col.copy(alpha = alpha))
                        if (k % 2 == 0) C(px * 0.85f + cx * 0.15f, py * 0.85f + cy * 0.15f, 1.3f, col2.copy(alpha = alpha * 0.85f))
                    }
                    C(cx, cy, 8f * (1f - bp), Color(0xFFFFF59D).copy(alpha = alpha * 0.6f))
                }
                FireworkStyle.CHRYSANTHEMUM -> {
                    // 金菊：细长放射丝线 + 末端亮珠
                    for (k in 0 until 26) {
                        val a = k * (6.28318f / 26f)
                        val rOuter = 40f * ease
                        val rInner = rOuter * 0.55f
                        val drop = bp * bp * 18f
                        line(cx + cos(a) * rInner, cy + sin(a) * rInner + drop * 0.4f, cx + cos(a) * rOuter, cy + sin(a) * rOuter + drop,
                            if (k % 2 == 0) col.copy(alpha = alpha) else col2.copy(alpha = alpha), 1.2f)
                        C(cx + cos(a) * rOuter, cy + sin(a) * rOuter + drop, 1.2f, Color(0xFFFFF8E1).copy(alpha = alpha))
                    }
                }
                FireworkStyle.RING -> {
                    // 双环彩圈：内外两圈整齐圆珠
                    for (ring in 0..1) {
                        val count = if (ring == 0) 20 else 12
                        val rad = (if (ring == 0) 40f else 24f) * ease
                        val c = if (ring == 0) col else col2
                        for (k in 0 until count) {
                            val a = k * (6.28318f / count) + ring * 0.26f
                            C(cx + cos(a) * rad, cy + sin(a) * rad + bp * bp * 12f, 2f * (1f - bp * 0.5f), c.copy(alpha = alpha))
                        }
                    }
                }
                FireworkStyle.HEART -> {
                    // 爱心烟花：心形参数方程定位粒子
                    for (k in 0 until 28) {
                        val a = k * (6.28318f / 28f)
                        val hx = 16 * Math.pow(sin(a).toDouble(), 3.0).toFloat()
                        val hy = -(13 * cos(a) - 5 * cos(2 * a) - 2 * cos(3 * a) - cos(4 * a)).toFloat()
                        val scale = 1.45f * ease
                        C(cx + hx * scale, cy + hy * scale + bp * bp * 10f, 1.9f * (1f - bp * 0.4f), if (k % 4 == 0) col2.copy(alpha = alpha) else col.copy(alpha = alpha))
                    }
                }
                FireworkStyle.STAR -> {
                    // 五角星芒烟花：沿五角星轮廓闪烁星点 + 内星连线
                    for (k in 0 until 25) {
                        val a = -1.5708f + k * (6.28318f / 25f)
                        val isTip = k % 5 == 0
                        val r = (if (isTip) 42f else 24f) * ease
                        val px = cx + cos(a) * r; val py = cy + sin(a) * r + bp * bp * 10f
                        C(px, py, if (isTip) 2.5f else 1.6f, (if (isTip) Color(0xFFFFF59D) else col).copy(alpha = alpha))
                    }
                    for (k in 0 until 5) {
                        val a1 = -1.5708f + k * 2.5133f
                        val a2 = a1 + 2.5133f * 2f
                        line(cx + cos(a1) * 28f * ease, cy + sin(a1) * 28f * ease, cx + cos(a2) * 28f * ease, cy + sin(a2) * 28f * ease, col2.copy(alpha = alpha * 0.65f), 1f)
                    }
                }
                FireworkStyle.WILLOW -> {
                    // 垂柳金丝：金色长弧线向下垂落
                    for (k in 0 until 24) {
                        val a = k * (6.28318f / 24f)
                        val x0 = cx + cos(a) * 8f * ease
                        val y0 = cy + sin(a) * 8f * ease
                        val x1 = cx + cos(a) * 38f * ease * 1.2f
                        val y1 = cy + sin(a) * 22f * ease + bp * bp * 34f
                        line(x0, y0, x1, y1, col.copy(alpha = alpha), 1.2f)
                        C(x1, y1, 1.2f, Color(0xFFFFFDE7).copy(alpha = alpha))
                    }
                }
                FireworkStyle.BROCADE -> {
                    // 锦冠连环：三颗错位绽放的重彩球
                    for (sub in -1..1) {
                        val subBp = ((bp * 1.3f) - (sub + 1) * 0.08f).coerceIn(0f, 1f)
                        val sx = cx + sub * 26f * ease
                        val sy = cy + kotlin.math.abs(sub) * 10f + subBp * subBp * 14f
                        val cc = colsSafe(col, col2, sub)
                        for (k in 0 until 14) {
                            val a = k * (6.28318f / 14f)
                            C(sx + cos(a) * 22f * (1f - (1f - subBp) * (1f - subBp)), sy + sin(a) * 22f * (1f - (1f - subBp) * (1f - subBp)),
                                1.8f, cc.copy(alpha = alpha))
                        }
                    }
                }
            }
        }
    }

    private fun colsSafe(a: Color, b: Color, idx: Int) = when (idx) {
        -1 -> a
        0 -> b
        else -> Color(0xFFFFF59D)
    }

    /** 民俗天景动效（sortY=1f 天空层）：孔明灯、金龙云游、驯鹿雪橇、满月玉兔、银河喜鹊等浓墨细节。 */
    fun drawSkyMotif(env: TownDrawEnv, theme: TownTheme, t: Float, wallMs: Long) {
        val spec = FestivalEggCatalog.specFor(theme) ?: return
        with(env) {
            when (spec.motif) {
                SkyMotif.KONGMING -> {
                    for (k in 0 until 12) {
                        val ph = ((t * 0.035f + k * 0.083f) % 1f)
                        val kx = 80f + (k * 137f) % (TownMapSpec.WIDTH - 160f) + sin(t * 0.8f + k) * 6f
                        val ky = 260f - ph * 220f
                        val sz = (3.4f - ph * 1.6f).coerceAtLeast(1.4f)
                        O(kx, ky, sz * 1.5f, sz * 1.9f, Color(0xFFFF9E40).copy(alpha = 0.22f * (1f - ph * 0.7f)))
                        pathTri(kx - sz, ky - sz, kx + sz, ky - sz, kx, ky - sz * 1.8f, Color(0xFFFFB74D).copy(alpha = 0.9f * (1f - ph * 0.6f)))
                        R(kx - sz, ky - sz, sz * 2f, sz * 1.9f, Color(0xFFFF8A65).copy(alpha = 0.85f * (1f - ph * 0.5f)))
                        C(kx, ky + sz * 0.2f, sz * 0.45f, Color(0xFFFFF59D))
                    }
                }
                SkyMotif.GALAXY_MAGPIE -> {
                    // 银河星带斜贯 + 牵牛织女星 + 喜鹊拱桥飞行队列
                    for (k in 0 until 55) {
                        val u = k / 54f
                        val gx = 40f + u * (TownMapSpec.WIDTH - 80f)
                        val gy = 38f + u * 70f + sin(k * 1.7f) * 10f
                        C(gx, gy, 0.9f + (k % 3) * 0.4f, listOf(Color(0xFFB3E5FC), Color(0xFFE1BEE7), Color(0xFFFFF9C4))[k % 3].copy(alpha = 0.65f))
                    }
                    // 牵牛（左上亮星）织女（右下亮星）十字光
                    for ((bx, by, ph) in listOf(Triple(150f, 46f, 0f), Triple(TownMapSpec.WIDTH - 150f, 110f, 1f))) {
                        val glow = 6f + sin(t * 3f + ph) * 2f
                        C(bx, by, glow, Color(0x33FFF59D))
                        C(bx, by, 3.2f, Color(0xFFFFFDE7))
                        line(bx - 9f, by, bx + 9f, by, Color(0xCCFFF59D), 1.1f)
                        line(bx, by - 9f, bx, by + 9f, Color(0xCCFFF59D), 1.1f)
                    }
                    for (k in 0 until 9) {
                        val ph = ((t * 0.06f + k * 0.03f) % 1f)
                        val ax = 170f + ph * (TownMapSpec.WIDTH - 340f) + k * 4f
                        val arch = sin(ph * 3.14159f) * 26f
                        val ay = 92f - arch + (k % 3) * 3.5f
                        val flap = sin(t * 12f + k) * 2.4f
                        line(ax - 3.4f, ay - 2f - flap, ax, ay, Color(0xFF263238), 1.2f)
                        line(ax, ay, ax + 3.4f, ay - 2f + flap, Color(0xFF263238), 1.2f)
                    }
                }
                SkyMotif.FULL_MOON -> {
                    val mx = TownMapSpec.WIDTH * 0.76f; val my = 52f
                    O(mx, my, 34f, 34f, Color(0x33FFE082))
                    C(mx, my, 25f, Color(0xFFFFE082))
                    C(mx - 2f, my - 2f, 21f, Color(0xFFFFF8E1))
                    // 月桂树影与小玉兔剪影
                    line(mx - 6f, my + 8f, mx - 4f, my - 7f, Color(0xFFD7CCC8), 1.6f)
                    O(mx - 8f, my - 8f, 6f, 3.2f, Color(0xFFD7CCC8))
                    O(mx + 7f, my + 8f, 4f, 2.6f, Color(0xFFBCAAA4))
                    O(mx + 5.6f, my + 4.5f, 1f, 2.4f, Color(0xFFBCAAA4))
                    O(mx + 8f, my + 4.5f, 1f, 2.4f, Color(0xFFBCAAA4))
                    // 飘洒桂花
                    for (k in 0 until 26) {
                        val gx = (k * 97f + t * 9f) % TownMapSpec.WIDTH
                        val gy = (k * 61f + t * 14f) % 240f
                        O(gx + sin(t + k) * 5f, gy, 1.4f, 0.8f, Color(0xFFFFC107).copy(alpha = 0.9f))
                    }
                }
                SkyMotif.REINDEER_SLEIGH -> {
                    // 驯鹿雪橇每 14 秒横跨夜空一趟，尾撒金星尘
                    val ph = ((t * (1f / 14f)) % 1f)
                    if (ph < 0.85f) {
                        val sx0 = TownMapSpec.WIDTH + 80f - ph * (TownMapSpec.WIDTH + 160f) / 0.85f
                        val sy0 = 56f + sin(ph * 9f) * 10f
                        for (k in 0 until 18) {
                            val tailX = sx0 + 26f + k * 7f
                            C(tailX, sy0 + sin(t * 6f + k) * 4f + k * 0.35f, 1.2f, Color(0xFFFFE082).copy(alpha = (1f - k / 18f) * 0.8f))
                        }
                        // 两头驯鹿
                        for (d in 0..1) {
                            val dx = sx0 - 16f - d * 24f; val dy = sy0 - 2f - d * 4f
                            O(dx, dy, 6f, 3f, Color(0xFF6D4C41))
                            C(dx - 5f, dy - 3.5f, 2.4f, Color(0xFF5D4037))
                            line(dx - 6f, dy - 5f, dx - 8f, dy - 9f, Color(0xFFD7CCC8), 1f)
                            line(dx - 5f, dy - 5f, dx - 3f, dy - 9f, Color(0xFFD7CCC8), 1f)
                            line(dx - 3f, dy + 2f, dx - 5f + sin(t * 14f + d) * 2f, dy + 7f, Color(0xFF5D4037), 1f)
                            line(dx + 3f, dy + 2f, dx + 5f - sin(t * 14f + d) * 2f, dy + 7f, Color(0xFF5D4037), 1f)
                        }
                        // 雪橇与礼物、圣诞老人
                        R(sx0, sy0 - 3f, 16f, 6f, Color(0xFFC62828))
                        line(sx0 - 2f, sy0 + 4.5f, sx0 + 18f, sy0 + 4.5f, Color(0xFFFFD54F), 1.4f)
                        C(sx0 + 5f, sy0 - 5f, 3.2f, Color(0xFFB71C1C))
                        C(sx0 + 5f, sy0 - 8.5f, 2.4f, Color(0xFFFFCCBC))
                        R(sx0 + 11f, sy0 - 9f, 4f, 5f, Color(0xFF43A047))
                        R(sx0 + 11f, sy0 - 7f, 4f, 1f, Color(0xFFFFD54F))
                    }
                }
                SkyMotif.HALLOWEEN_NIGHT -> {
                    // 紫色冷月与漂浮南瓜幽光 + 蝙蝠群
                    C(TownMapSpec.WIDTH * 0.8f, 52f, 20f, Color(0xFFB388FF).copy(alpha = 0.35f))
                    C(TownMapSpec.WIDTH * 0.8f, 52f, 14f, Color(0xFFD1C4E9))
                    for (k in 0 until 8) {
                        val gx = (k * 153f + sin(t * 0.6f + k) * 26f) % (TownMapSpec.WIDTH - 120f) + 60f
                        val gy = 65f + (k % 4) * 28f + sin(t * 1.3f + k) * 7f
                        C(gx, gy, 7f, Color(0x44FF6D00))
                        O(gx, gy, 4.4f, 3.8f, Color(0xFFFF7043))
                        R(gx - 2f, gy - 1f, 4f, 1.4f, Color(0xFF4A148C))
                    }
                    for (k in 0 until 7) {
                        val bx = ((t * 45f + k * 120f) % (TownMapSpec.WIDTH + 80f)) - 40f
                        val by = 70f + (k % 4) * 14f + sin(t * 3f + k) * 6f
                        val f = sin(t * 16f + k) * 2.5f
                        line(bx - 4f, by - 2f - f, bx, by, Color(0xFF311B92), 1.3f)
                        line(bx, by, bx + 4f, by - 2f - f, Color(0xFF311B92), 1.3f)
                    }
                }
                SkyMotif.ROSE_PETALS -> {
                    for (k in 0 until 32) {
                        val px = ((k * 113f + t * 12f) % TownMapSpec.WIDTH)
                        val py = ((k * 79f + t * 22f) % (TownMapSpec.HEIGHT - 80f))
                        val ang = t * 2f + k
                        O(px + sin(ang) * 6f, py, 2.6f, 1.3f, if (k % 3 == 0) Color(0xFFFF80AB).copy(alpha = 0.85f) else Color(0xFFE91E63).copy(alpha = 0.8f))
                    }
                }
                SkyMotif.GOLDEN_FALL -> {
                    for (k in 0 until 28) {
                        val gx = ((k * 131f + t * 14f) % TownMapSpec.WIDTH)
                        val gy = ((k * 67f + t * 18f) % (TownMapSpec.HEIGHT - 100f))
                        val a = sin(t * 2f + k) * 3f
                        O(gx + a, gy, 2.4f, 1.3f, if (k % 2 == 0) Color(0xFFFFB300) else Color(0xFFE65100))
                    }
                }
                SkyMotif.CANDY_RAIN -> {
                    val cc = listOf(Color(0xFFFF5D8F), Color(0xFF42A5F5), Color(0xFFFFD54F), Color(0xFF66BB6A), Color(0xFFB388FF))
                    for (k in 0 until 26) {
                        val cx2 = ((k * 107f + t * 8f) % TownMapSpec.WIDTH)
                        val cy2 = ((k * 71f + t * 26f) % (TownMapSpec.HEIGHT - 100f))
                        R(cx2 - 2f, cy2 - 1.4f, 4f, 2.8f, cc[k % 5])
                    }
                }
                SkyMotif.FESTIVE_CONFETTI -> {
                    val cols = spec.colors.map { Color(it) }
                    for (k in 0 until 36) {
                        val cx2 = ((k * 97f + t * (10f + (k % 4) * 3f)) % TownMapSpec.WIDTH)
                        val cy2 = ((k * 59f + t * 20f) % (TownMapSpec.HEIGHT - 80f))
                        val s = sin(t * 5f + k)
                        R(cx2, cy2, 2.8f, 1.2f + s, cols[k % cols.size].copy(alpha = 0.88f))
                    }
                }
                SkyMotif.DRAGON_CLOUD -> {
                    // 金色祥云 + 蜿蜒金龙灯影遨游（26 节龙身正弦摆尾，龙首金角红眼）
                    for (k in 0 until 6) {
                        val cxk = ((k * 230f + t * 10f) % (TownMapSpec.WIDTH + 120f)) - 60f
                        val cyk = 45f + (k % 3) * 24f
                        O(cxk, cyk, 16f, 5f, Color(0x33FFD54F))
                        O(cxk - 8f, cyk + 2f, 9f, 4f, Color(0x2AFFD54F))
                    }
                    val ph = ((t * 0.04f) % 1f)
                    val headX = TownMapSpec.WIDTH + 80f - ph * (TownMapSpec.WIDTH + 160f)
                    for (seg in 24 downTo 0) {
                        val sxk = headX + seg * 7.2f
                        val syk = 72f + sin(seg * 0.42f - t * 4f) * 13f
                        val rr = if (seg == 0) 5.4f else (4.4f - seg * 0.06f)
                        C(sxk, syk, rr, if (seg % 2 == 0) Color(0xFFFFD54F) else Color(0xFFFFB300))
                    }
                    // 龙角与红眼
                    line(headX - 1f, 72f - 5f, headX - 5f, 72f - 11f, Color(0xFFFFF59D), 1.5f)
                    line(headX + 2f, 72f - 5f, headX + 4f, 72f - 10f, Color(0xFFFFF59D), 1.5f)
                    C(headX - 3f, 70f, 1.2f, Color(0xFFD32F2F))
                }
                SkyMotif.RIVER_LIGHTS -> {
                    // 暖光许愿灯漂满水面河道（画在水岸 y 区间）
                    for (k in 0 until 18) {
                        val lx = ((k * 67f + t * 5f) % (TownMapSpec.WIDTH - 100f)) + 40f
                        val ly = 336f + (k % 5) * 16f
                        O(lx, ly, 4.5f, 2f, Color(0x66FFB300))
                        R(lx - 2.4f, ly - 2.4f, 4.8f, 3f, Color(0xFFFF8F00))
                        C(lx, ly - 2.4f, 1.1f, Color(0xFFFFF59D))
                    }
                }
                SkyMotif.BOOK_PAGES -> {
                    for (k in 0 until 18) {
                        val bx = ((k * 137f + t * 11f) % TownMapSpec.WIDTH)
                        val by = 40f + ((k * 31f + sin(t + k) * 12f) % 120f)
                        val wv = 1.2f + kotlin.math.abs(sin(t * 5f + k)) * 1.6f
                        pathTri(bx - 3f, by, bx, by - wv, bx, by + wv, Color(0xFFFFF8E1).copy(alpha = 0.9f))
                        pathTri(bx, by - wv, bx + 3f, by, bx, by + wv, Color(0xFFFFE0B2).copy(alpha = 0.9f))
                    }
                }
                SkyMotif.NONE_EXTRA -> {}
            }
        }
    }

    private fun drawBrightStar(x: Float, y: Float, t: Float) {
        // 需要 env 上下文，在外层调用处用 env 画更简单
    }

    /** 星愿小庙前祖师祈福灯龛（春节/跨年/元宵出现）：红柱重檐金顶、「祖师」金匾、长明灯、双红烛与袅袅青烟。 */
    fun drawAncestorShrine(env: TownDrawEnv, theme: TownTheme, t: Float) {
        if (theme != TownTheme.NEW_YEAR && theme != TownTheme.LUNAR_NEW_YEAR && theme != TownTheme.LANTERN) return
        val sx = 1166f; val sy = 134f
        with(env) {
            O(sx, sy + 2f, 13f, 3.4f, Color(0x3D102018))
            // 石阶底座与供案
            R(sx - 10f, sy - 3f, 20f, 4.5f, Color(0xFF8D9490))
            R(sx - 11.5f, sy - 4.5f, 23f, 2.2f, Color(0xFFB0BEC5))
            // 四根朱红立柱
            R(sx - 8f, sy - 24f, 2f, 19.5f, Color(0xFFB71C1C))
            R(sx + 6f, sy - 24f, 2f, 19.5f, Color(0xFFB71C1C))
            // 龛内暖金背景与长明灯
            R(sx - 6f, sy - 23f, 12f, 18f, Color(0xFF5D1414))
            C(sx, sy - 13f, 4.5f, Color(0x66FFD54F))
            R(sx - 2.2f, sy - 13f, 4.4f, 5.5f, Color(0xFFFFC107))
            C(sx, sy - 10.5f, 1.4f, Color(0xFFFFFFFF))
            // 两侧红烛一对
            R(sx - 8.5f, sy - 10f, 1.4f, 6f, Color(0xFFE53935))
            R(sx + 7.1f, sy - 10f, 1.4f, 6f, Color(0xFFE53935))
            C(sx - 7.8f, sy - 10.8f, 1f, Color(0xFFFFE082))
            C(sx + 7.8f, sy - 10.8f, 1f, Color(0xFFFFE082))
            // 金匾「祖师」
            R(sx - 6.5f, sy - 27f, 13f, 4.2f, Color(0xFF6A1B1A))
            R(sx - 6.5f, sy - 27f, 13f, 0.8f, Color(0xFFFFD54F))
            T("祖师", sx, sy - 23.4f, 3.4f, Color(0xFFFFE082), bold = true)
            // 重檐金顶（双层飞檐）
            pathTri(sx - 13f, sy - 27f, sx + 13f, sy - 27f, sx, sy - 35f, Color(0xFFD4A017))
            pathTri(sx - 10f, sy - 30f, sx + 10f, sy - 30f, sx, sy - 38f, Color(0xFFFFCA28))
            C(sx, sy - 38.8f, 1.4f, Color(0xFFFFD54F))
            // 前方小香炉与袅袅青烟
            R(sx - 3f, sy - 7f, 6f, 3.2f, Color(0xFF6D4C41))
            for (k in 0 until 3) {
                val ph = (t * 0.45f + k * 0.33f) % 1f
                C(sx - 1f + k + sin(t * 2f + k) * 1.2f, sy - 9f - ph * 12f, 1f + ph * 1.8f, Color(0xB0ECEFF1).copy(alpha = 0.5f * (1f - ph)))
            }
        }
    }

    /** 屏幕正上方倒数与祝福横幅（天空高处深色金边托底，雾天与夜晚同样清晰醒目）。 */
    fun drawScreenCountdown(scope: DrawScope, text: String, subText: String) {
        with(scope) {
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFFFE082.toInt(); textSize = 28.dp.toPx(); textAlign = android.graphics.Paint.Align.CENTER
                typeface = android.graphics.Typeface.DEFAULT_BOLD
            }
            val subPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFFFFFFF.toInt(); textSize = 11.dp.toPx(); textAlign = android.graphics.Paint.Align.CENTER
            }
            val cx = size.width * 0.5f
            val centerY = 152.dp.toPx()
            val cardW = 196.dp.toPx()
            val cardH = (if (subText.isNotBlank()) 74.dp else 54.dp).toPx()
            drawRoundRect(
                Color(0xDC0D1B36), topLeft = Offset(cx - cardW / 2f, centerY - cardH / 2f), size = Size(cardW, cardH),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(16.dp.toPx())
            )
            drawRoundRect(
                Color(0xFFFFD54F), topLeft = Offset(cx - cardW / 2f, centerY - cardH / 2f), size = Size(cardW, cardH),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(16.dp.toPx()),
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx())
            )
            drawContext.canvas.nativeCanvas.drawText(text, cx, centerY + (if (subText.isNotBlank()) 2.dp else 10.dp).toPx(), paint)
            if (subText.isNotBlank()) {
                drawContext.canvas.nativeCanvas.drawText(subText, cx, centerY + 24.dp.toPx(), subPaint)
            }
        }
    }

    /** 屏幕空间路灯与手提灯弥散暖光（在雾层 drawScreenWeather 之后画，灯下周围清晰、光向外柔和弥散）。 */
    fun drawLampAndLanternHalos(
        scope: DrawScope,
        lampScreenCenters: List<Pair<Float, Float>>,
        handLanternScreenCenters: List<Pair<Float, Float>>,
        scaleFactor: Float,
        foggy: Boolean,
        dark: Boolean
    ) {
        if (!foggy && !dark) return
        with(scope) {
            val W = size.width; val H = size.height
            val sf = scaleFactor.coerceIn(0.5f, 3f)
            for ((lx, ly) in lampScreenCenters) {
                if (lx < -120f || lx > W + 120f || ly < -120f || ly > H + 120f) continue
                val outerR = 34f * sf
                val midR = 15f * sf
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFFFFD27D).copy(alpha = 0.36f), Color(0xFFFFC966).copy(alpha = 0.15f), Color(0x00FFD27D)),
                        center = Offset(lx, ly), radius = outerR
                    ),
                    radius = outerR, center = Offset(lx, ly)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFFFFF4C9).copy(alpha = 0.55f), Color(0xFFFFE082).copy(alpha = 0.24f), Color(0x00FFE082)),
                        center = Offset(lx, ly), radius = midR
                    ),
                    radius = midR, center = Offset(lx, ly)
                )
                drawCircle(Color(0xFFFFF8E1).copy(alpha = 0.95f), radius = 2.2f * sf, center = Offset(lx, ly))
            }
            for ((hx, hy) in handLanternScreenCenters) {
                if (hx < -80f || hx > W + 80f || hy < -80f || hy > H + 80f) continue
                val haloR = 18f * sf
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFFFFD54F).copy(alpha = 0.34f), Color(0xFFFFB74D).copy(alpha = 0.14f), Color(0x00FFB74D)),
                        center = Offset(hx, hy), radius = haloR
                    ),
                    radius = haloR, center = Offset(hx, hy)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFFFFF3E0).copy(alpha = 0.20f), Color(0x00FFF3E0)),
                        center = Offset(hx, hy - 3f * sf), radius = haloR * 0.58f
                    ),
                    radius = haloR * 0.58f, center = Offset(hx, hy - 3f * sf)
                )
            }
        }
    }

    /** 天空正上方的倒数与祝福大字（在 sortY=2f 层用 env 原生文字绘制，深色金边胶囊托底，不压建筑与名牌框）。 */
    fun drawSkyCountdownText(env: TownDrawEnv, text: String, subText: String) {
        with(env) {
            val cx = 430f
            val topY = 66f
            pill(text, cx, topY, 16f, Color(0xE60D1B36), Color(0xFFFFE082), bold = true)
            if (subText.isNotBlank()) {
                pill(subText, cx, topY + 20f, 6.4f, Color(0xD91B2A24), Color(0xFFFFFFFF), bold = true)
            }
        }
    }
}
