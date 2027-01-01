package com.zhaoxi.app.ui.screens

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.zhaoxi.app.town.TownWeatherFx
import com.zhaoxi.app.town.TownWeatherSim
import com.zhaoxi.app.town.TownWeatherVisual
import kotlin.math.cos
import kotlin.math.sin

/**
 * 小镇天气具象化绘制（全部直接画在画布层上，位于 Compose HUD 按钮之下，因此不会遮挡任何按钮与名牌框）。
 * - NPC 装备在 chibi 之后、名牌之前绘制：伞、厚羽绒服围巾毛线帽与呼出白气、冰雹护头动作与「!」、风吹飘带；
 * - 屏幕空间天景（雨雪冰雹风雾）用真实屏幕坐标绘制，不随镜头世界坐标漂移穿模。
 */
object TownWeatherView {
    /** 节日专属天气视觉强度系数：特定节日布置已很丰富，雨雪风雾缩减到 0.22 倍，保证节日物件与活动看得清。 */
    fun festivalWeatherScale(theme: com.zhaoxi.app.data.TownTheme): Float =
        if (theme != com.zhaoxi.app.data.TownTheme.NONE) 0.22f else 1f

    fun weatherFromContext(ctx: android.content.Context): TownWeatherVisual {
        // 优先使用模拟测试覆盖（纯内存，adb 广播切换雨/雪/冰雹/大风/雾实测；不设置时走真实天气缓存）
        TownWeatherSim.overrideVisual?.let { return it }
        val b = runCatching { com.zhaoxi.app.weather.WeatherService.cachedAny(ctx) }.getOrNull() ?: return TownWeatherVisual()
        return TownWeatherFx.from(b.now.code, b.now.text, b.now.wind)
    }

    private val umbrellaColors = listOf(
        Color(0xFFD63A2F), Color(0xFF2D6CDF), Color(0xFFF2B63D), Color(0xFF2FAE8B),
        Color(0xFF9B5DE5), Color(0xFFFF6B8B), Color(0xFF3B82F6), Color(0xFFE67E22)
    )
    private val coatColors = listOf(
        Color(0xFFB03A2E), Color(0xFF2C4A7C), Color(0xFF6D4C41), Color(0xFF2E6B5E),
        Color(0xFF7B5EA7), Color(0xFFC7742C), Color(0xFF4B6584), Color(0xFFA63D40)
    )
    private val hatColors = listOf(
        Color(0xFFD63A2F), Color(0xFFFFD86B), Color(0xFF3D9970), Color(0xFF5B8DEF),
        Color(0xFFF28C38), Color(0xFF7ED6DF), Color(0xFFE66B8D), Color(0xFFB28DFF)
    )

    fun drawNpcGear(env: TownDrawEnv, x: Float, by: Float, dir: Int, index: Int, seed: Float, visual: TownWeatherVisual, t: Float) {
        with(env) {
            // 1) 厚羽绒服 + 围巾 + 毛线帽（下雪穿厚）
            if (visual.snowing) {
                val coat = coatColors[floorMod(index, coatColors.size)]
                // 蓬松羽绒服身（比原身宽 2px，盖住普通薄上衣）
                R(x - 7.2f, by - 17.5f, 14.4f, 12f, coat)
                O(x, by - 12f, 7.2f, 5.8f, coat)
                for (k in 0 until 3) {
                    line(x - 6.4f, by - 15f + k * 3.2f, x + 6.4f, by - 15f + k * 3.2f, Color.White.copy(alpha = 0.32f), 0.8f)
                }
                // 围巾与飘垂围巾尾
                R(x - 5.8f, by - 18.2f, 11.6f, 2.8f, Color(0xFFE03A3A))
                R(x + dir * 2f - 1f, by - 15.6f, 2.6f, 5.4f, Color(0xFFE03A3A))
                // 针织帽 + 毛球
                val hatC = hatColors[floorMod(index, hatColors.size)]
                O(x, by - 29f, 6.8f, 3.8f, hatC)
                R(x - 6.6f, by - 27.2f, 13.2f, 2.2f, hatC)
                C(x, by - 32.8f, 2.2f, Color(0xFFFFF6E5))
                // 呼出白气团
                val ph = (t * 0.7f + index * 0.31f) % 1f
                O(x + dir * (5.5f + ph * 7f), by - 20.5f - ph * 5.5f, 1.8f + ph * 2.6f, 1.3f + ph * 2f, Color(0xFFF6FBFF).copy(alpha = 0.5f * (1f - ph)))
            }

            // 2) 雨伞（下雨/雷雨/雪天，且非冰雹逃命时；2/3 居民打伞）
            if (visual.umbrellaFor(index)) {
                val uc = umbrellaColors[floorMod(index, umbrellaColors.size)]
                val ux = x + dir * 1.5f
                // 伞柄与伞杆
                line(ux, by - 16f, ux, by - 37.5f, Color(0xFF4A3B32), 1.1f)
                // 伞面弧形三段（两片弧瓣 + 顶三角，圆拱形）
                O(ux - 6.2f, by - 32.6f, 4.8f, 2.4f, uc)
                O(ux + 6.2f, by - 32.6f, 4.8f, 2.4f, uc)
                pathTri(ux - 14.5f, by - 32.6f, ux + 14.5f, by - 32.6f, ux, by - 40.5f, uc)
                O(ux, by - 32.8f, 5.5f, 2f, uc)
                // 伞骨高光与伞尖
                line(ux, by - 39.8f, ux - 6.5f, by - 32.8f, Color.White.copy(alpha = 0.45f), 0.8f)
                line(ux, by - 39.8f, ux + 6.5f, by - 32.8f, Color.White.copy(alpha = 0.45f), 0.8f)
                C(ux, by - 40.8f, 1.2f, Color(0xFFFFE27A))
            }

            // 3) 冰雹：双手抱头护住头顶 + 感叹号与汗滴
            if (visual.hailing) {
                line(x - 5.5f, by - 14f, x - 7f, by - 25.5f, Color(0xFFF5CDA6), 2.4f)
                line(x + 5.5f, by - 14f, x + 7f, by - 25.5f, Color(0xFFF5CDA6), 2.4f)
                R(x - 7.2f, by - 27f, 14.4f, 2.4f, Color(0xFFF5CDA6))
                T("!", x + 10.5f, by - 30f, 8.5f, Color(0xFFFF3B30), bold = true)
                O(x - 9.5f, by - 29f, 1.3f, 2f, Color(0xFF4CC9F0))
            }

            // 4) 大风：衣角/飘带统一向右吹起，配身后风速短线
            if (visual.windLevel >= 1 && !visual.hailing) {
                val w = visual.windLevel
                val len = 8f + w * 4.5f
                val flap = sin(t * 14f + seed * 2f) * (1.5f + w)
                line(x + 3f, by - 14.5f, x + len, by - 14f + flap, Color(0xFFFF7A59), (1.8f + w * 0.4f))
                line(x - len - 6f, by - 22f, x - len + 1f, by - 22f + sin(t * 12f + seed), Color.White.copy(alpha = 0.5f + w * 0.1f), 1f)
            }
        }
    }

    /** 屏幕空间风雨雪冰雹雾天景（直接作用于画布像素坐标，下雨下雪冰雹在场景上方飘落，雾为柔和多层渐变漂移）。 */
    fun drawScreenWeather(scope: DrawScope, visual: TownWeatherVisual, t: Float, intensityScale: Float = 1f) {
        val scaleK = intensityScale.coerceIn(0f, 1f)
        if (!visual.hasAny || scaleK <= 0.01f) return
        with(scope) {
            val W = size.width
            val H = size.height
            if (W <= 0f || H <= 0f) return

            // 雾：v2.25.0 改为「局部贴地/天际淡雾丝」，不再整屏铺白纱覆盖全场景；主角活动的中央 0.24–0.76 区域完全无雾遮挡
            if (visual.foggy) {
                val mistWisps = listOf(
                    floatArrayOf(0.14f, 0.86f, 0.20f),
                    floatArrayOf(0.46f, 0.91f, 0.26f),
                    floatArrayOf(0.82f, 0.84f, 0.21f),
                    floatArrayOf(0.28f, 0.19f, 0.17f),
                    floatArrayOf(0.74f, 0.16f, 0.15f)
                )
                val mistPeakAlpha = 0.075f * scaleK
                for ((idx, w) in mistWisps.withIndex()) {
                    val cx = (w[0] * W + sin(t * 0.22f + idx * 1.7f) * W * 0.06f)
                    val cy = w[1] * H + cos(t * 0.3f + idx) * H * 0.008f
                    val rad = W * w[2]
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0xFFF4F8F6).copy(alpha = mistPeakAlpha), Color(0x88EAF0EE).copy(alpha = mistPeakAlpha * 0.45f), Color(0x00EAF0EE)),
                            center = Offset(cx, cy), radius = rad
                        ),
                        radius = rad, center = Offset(cx, cy)
                    )
                }
            }

            // 风：具象弯曲风流线（半透明浅青白长弧线）+ 旋转落叶/碎纸片卷
            if (visual.windLevel >= 1) {
                val lines = ((7 + visual.windLevel * 4) * scaleK).toInt().coerceAtLeast(1)
                for (k in 0 until lines) {
                    val speed = 260f + visual.windLevel * 130f + (k % 4) * 35f
                    val x0 = ((k * 211f + t * speed) % (W + 260f)) - 200f
                    val y0 = H * (0.14f + ((k * 37) % 70) / 100f) + sin(t * 1.8f + k) * 10f
                    val len = 110f + (k % 4) * 40f + visual.windLevel * 20f
                    val p = Path()
                    p.moveTo(x0, y0)
                    p.cubicTo(x0 + len * 0.3f, y0 - 14f - (k % 3) * 6f, x0 + len * 0.7f, y0 + 12f, x0 + len, y0 - 4f)
                    drawPath(p, color = Color(0xE8F8FFFF).copy(alpha = (0.30f + visual.windLevel * 0.1f) * scaleK), style = Stroke(width = 1.6f + visual.windLevel * 0.6f, cap = StrokeCap.Round))
                }
                // 落叶与纸屑卷着往前跑
                val leafCols = listOf(Color(0xFF7CB342), Color(0xFFD4A017), Color(0xFFE67E22), Color(0xFFA1887F))
                val leafCount = ((8 + visual.windLevel * 5) * scaleK).toInt()
                for (k in 0 until leafCount) {
                    val lx = ((k * 149f + t * (220f + visual.windLevel * 110f)) % (W + 120f)) - 60f
                    val ly = H * (0.35f + ((k * 53) % 50) / 100f) + sin(t * 5f + k * 2f) * 24f
                    val r = 4.5f + (k % 3)
                    drawOval(
                        color = leafCols[k % leafCols.size].copy(alpha = 0.9f * scaleK),
                        topLeft = Offset(lx - r, ly - r * 0.55f),
                        size = Size(r * 2f, r * 1.1f)
                    )
                }
            }

            // 下雨 / 雷雨：斜线雨丝 + 雷云压顶暗色渐变，雷雨偶发闪电
            if (visual.raining || visual.storm) {
                if (scaleK >= 0.5f) {
                    drawRect(
                        brush = Brush.verticalGradient(listOf(Color(0x55223344), Color(0x00000000)), startY = 0f, endY = H * 0.25f),
                        topLeft = Offset.Zero, size = Size(W, H)
                    )
                }
                val drops = (110 * scaleK).toInt().coerceAtLeast(6)
                val slant = -16f - visual.windLevel * 8f
                for (k in 0 until drops) {
                    val rx = ((k * 83f + (t * -110f)) % (W + 80f) + (W + 80f)) % (W + 80f) - 40f
                    val ry = (k * 127f + t * (880f + (k % 5) * 50f)) % (H + 100f) - 50f
                    drawLine(
                        color = Color(0xFF9ED8FF).copy(alpha = 0.58f * scaleK),
                        start = Offset(rx, ry), end = Offset(rx + slant, ry + 22f + (k % 3) * 6f),
                        strokeWidth = 1.8f, cap = StrokeCap.Round
                    )
                }
                if (scaleK >= 0.5f && visual.storm && (t * 0.31f) % 1f < 0.045f) {
                    drawRect(Color.White.copy(alpha = 0.35f))
                }
            }

            // 下雪：大小错落的雪花缓慢飘落摇摆
            if (visual.snowing) {
                for (k in 0 until (85 * scaleK).toInt().coerceAtLeast(5)) {
                    val sx = (k * 113f + sin(t * 0.8f + k) * 26f + (t * 16f)) % (W + 40f) - 20f
                    val sy = (k * 157f + t * (65f + (k % 5) * 14f)) % (H + 40f) - 20f
                    val r = 2.4f + (k % 4) * 0.9f
                    drawCircle(Color(0xFFF8FDFF).copy(alpha = 0.88f * scaleK), radius = r, center = Offset(sx, sy))
                }
            }

            // 下冰雹：密集冰青色冰粒快速斜落 + 地面弹跳扩散环
            if (visual.hailing) {
                if (scaleK >= 0.5f) {
                    drawRect(
                        brush = Brush.verticalGradient(listOf(Color(0x443B4F5C), Color(0x00000000)), startY = 0f, endY = H * 0.22f),
                        topLeft = Offset.Zero, size = Size(W, H)
                    )
                }
                for (k in 0 until (70 * scaleK).toInt().coerceAtLeast(6)) {
                    val hx = (k * 97f + t * 90f) % (W + 60f) - 30f
                    val hy = (k * 131f + t * 1650f) % (H + 60f) - 30f
                    drawCircle(Color(0xFFDFF6FF), radius = 4.2f, center = Offset(hx, hy))
                    drawCircle(Color.White, radius = 1.6f, center = Offset(hx - 1f, hy - 1.2f))
                }
                for (k in 0 until (18 * scaleK).toInt().coerceAtLeast(2)) {
                    val ph = (t * 2.4f + k * 0.41f) % 1f
                    val bx = (k * 163f) % W
                    val by = H * (0.55f + (k % 6) * 0.07f)
                    drawCircle(
                        color = Color(0xCCBCEEFF).copy(alpha = 0.65f * (1f - ph)),
                        radius = 2f + ph * 11f, center = Offset(bx, by), style = Stroke(width = 1.8f)
                    )
                }
            }
        }
    }

    private fun floorMod(a: Int, b: Int): Int = ((a % b) + b) % b
}
