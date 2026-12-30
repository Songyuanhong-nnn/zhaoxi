package com.zhaoxi.app.ui.screens

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.zhaoxi.app.data.TownTheme
import kotlin.math.sin

/**
 * 节日配套物品（Items）与场景实体（Entity）补充模型（v2.21.1）：
 * 在原有圣诞树/赏菊茱萸/春联灯串基础上，为圣诞、新年/春节、重阳补齐一眼可辨的实体道具，
 * 全部按底座深度 `add(sortY)` 参与纵排序，避免遮挡人物，也不占用道路。
 */
object TownHolidayCompanions {
    fun drawCompanionEntities(
        env: TownDrawEnv,
        theme: TownTheme,
        t: Float,
        add: (Float, () -> Unit) -> Unit
    ) {
        when (theme) {
            TownTheme.CHRISTMAS -> {
                // 雪人实体（圣诞树右侧净地，sortY 随底座）
                val sx = 448f; val sy = 198f
                add(sy + 4f) {
                    with(env) {
                        O(sx, sy + 3.5f, 9f, 2.5f, Color(0x3D182A1C))
                        O(sx, sy - 1f, 7.6f, 7.2f, Color(0xFFF9FCFF))
                        C(sx, sy - 10.5f, 5f, Color(0xFFFFFFFF))
                        pathTri(sx, sy - 10.5f, sx + 5.4f, sy - 9.4f, sx, sy - 9.0f, Color(0xFFF28C28))
                        C(sx - 1.6f, sy - 11.8f, 0.75f, Color(0xFF263238))
                        C(sx + 1.6f, sy - 11.8f, 0.75f, Color(0xFF263238))
                        // 红围巾 + 围巾尾
                        R(sx - 4.8f, sy - 7f, 9.6f, 2.2f, Color(0xFFD63A2F))
                        R(sx + 1.4f, sy - 5f, 2.3f, 5f, Color(0xFFD63A2F))
                        // 黑礼帽
                        R(sx - 5.6f, sy - 15.5f, 11.2f, 1.7f, Color(0xFF2C333A))
                        R(sx - 3.8f, sy - 20.5f, 7.6f, 5.2f, Color(0xFF37474F))
                        R(sx - 3.8f, sy - 16.4f, 7.6f, 1.2f, Color(0xFFD63A2F))
                        // 树枝手
                        line(sx - 6.5f, sy - 3.5f, sx - 12.5f, sy - 7.5f, Color(0xFF6D4C41), 1.2f)
                        line(sx + 6.5f, sy - 3.5f, sx + 12.5f, sy - 8.5f, Color(0xFF6D4C41), 1.2f)
                        tag("雪人", sx, sy + 14f, 5.6f)
                    }
                }
                // 圣诞雪橇与礼物袋（圣诞树左侧净地）
                val gx = 376f; val gy = 200f
                add(gy + 4f) {
                    with(env) {
                        O(gx, gy + 3f, 15f, 3f, Color(0x3D182A1C))
                        // 金色滑板
                        line(gx - 14f, gy + 2.5f, gx + 14f, gy + 2.5f, Color(0xFFD4A94E), 1.6f)
                        line(gx - 12f, gy - 3f, gx - 12f, gy + 2.5f, Color(0xFFD4A94E), 1.2f)
                        line(gx + 11f, gy - 3f, gx + 11f, gy + 2.5f, Color(0xFFD4A94E), 1.2f)
                        // 雪橇车身与翘头
                        R(gx - 12f, gy - 6f, 24f, 7f, Color(0xFFC62828))
                        pathTri(gx + 8f, gy - 6f, gx + 16f, gy - 13f, gx + 13f, gy + 1f, Color(0xFFD63A2F))
                        line(gx - 11f, gy - 4f, gx + 11f, gy - 4f, Color(0xFFFFD86B), 1f)
                        // 礼物袋与礼盒
                        O(gx - 4f, gy - 10f, 5.6f, 5f, Color(0xFF2E8B57))
                        O(gx + 4f, gy - 10.5f, 5.2f, 4.8f, Color(0xFFE8483F))
                        C(gx - 4f, gy - 14.5f, 1.6f, Color(0xFFFFD86B))
                        R(gx - 1f, gy - 14f, 5f, 4.5f, Color(0xFF4CC9F0))
                        tag("礼物雪橇", gx, gy + 14f, 5.6f)
                    }
                }
            }

            TownTheme.NEW_YEAR, TownTheme.LUNAR_NEW_YEAR -> {
                // 副展台灯笼福字架 + 中国结（Stand B 空地）
                val lx = 216f; val ly = 166f
                add(ly + 6f) {
                    with(env) {
                        O(lx, ly + 4f, 20f, 4f, Color(0x3318281C))
                        R(lx - 18f, ly - 36f, 2.6f, 40f, Color(0xFF8D5B3D))
                        R(lx + 15.4f, ly - 36f, 2.6f, 40f, Color(0xFF8D5B3D))
                        R(lx - 21f, ly - 38f, 42f, 3f, Color(0xFFB03A2E))
                        for (k in 0 until 3) {
                            val xk = lx - 11f + k * 11f
                            val sway = sin(t * 1.2f + k * 0.6f) * 1.2f
                            line(xk, ly - 35f, xk + sway, ly - 30f, Color(0xFF5D4037), 0.9f)
                            O(xk + sway, ly - 25f, 4.2f, 5f, Color(0xFFD62828))
                            R(xk + sway - 2.2f, ly - 30.2f, 4.4f, 1.2f, Color(0xFFFFD86B))
                            R(xk + sway - 2.2f, ly - 20.2f, 4.4f, 1.2f, Color(0xFFFFD86B))
                            line(xk + sway, ly - 19f, xk + sway, ly - 15f, Color(0xFFFFD86B), 1f)
                        }
                        // 红菱形福字牌（中心）
                        pathTri(lx, ly - 34f, lx - 7f, ly - 26f, lx + 7f, ly - 26f, Color(0xFFB71C1C))
                        pathTri(lx, ly - 18f, lx - 7f, ly - 26f, lx + 7f, ly - 26f, Color(0xFFC62828))
                        pill("福", lx, ly - 22f, 6f, Color(0xFFC62828), Color(0xFFFFE27A), bold = true)
                        tag("新年福灯架", lx, ly + 22f, 6f)
                    }
                }
                // 舞狮头与彩球（主展台右侧净地 x=454，远离主展台地毯边缘 441）
                val wx = 456f; val wy = 200f
                add(wy + 6f) {
                    with(env) {
                        O(wx, wy + 5f, 15f, 4f, Color(0x3D182A1C))
                        // 狮被红金布
                        O(wx, wy + 1f, 11f, 5.5f, Color(0xFFC62828))
                        // 狮头主体
                        O(wx, wy - 7f, 11.5f, 9.5f, Color(0xFFD63A2F))
                        O(wx, wy - 7f, 9.8f, 8f, Color(0xFFFFD86B))
                        O(wx, wy - 6f, 8.6f, 6.8f, Color(0xFFD63A2F))
                        // 大眼睛
                        C(wx - 4.6f, wy - 8f, 3.2f, Color.White); C(wx + 4.6f, wy - 8f, 3.2f, Color.White)
                        C(wx - 4.6f, wy - 8f, 1.4f, Color(0xFF263238)); C(wx + 4.6f, wy - 8f, 1.4f, Color(0xFF263238))
                        // 金鼻与彩球顶
                        O(wx, wy - 4f, 3.2f, 2.2f, Color(0xFFFFD86B))
                        C(wx, wy - 17.5f, 4f, Color(0xFF2FAE6E))
                        C(wx, wy - 18f, 2.8f, Color(0xFFFFD86B))
                        // 两侧彩绣球
                        C(wx - 14f, wy - 2f, 3.4f, Color(0xFF4CC9F0))
                        C(wx + 14f, wy - 2f, 3.4f, Color(0xFFFFD86B))
                        tag("舞狮", wx, wy + 16f, 6f)
                    }
                }
            }

            TownTheme.DOUBLE_NINTH -> {
                // 菊花酒坛（主展台右侧）
                val jx = 448f; val jy = 200f
                add(jy + 4f) {
                    with(env) {
                        O(jx, jy + 4f, 8f, 2.2f, Color(0x3D182A1C))
                        O(jx, jy - 3f, 7.5f, 7.5f, Color(0xFF8D5B3D))
                        O(jx, jy - 5f, 6f, 5f, Color(0xFFA97148))
                        R(jx - 4f, jy - 12.5f, 8f, 4f, Color(0xFFB03A2E))
                        line(jx - 5f, jy - 8.5f, jx + 5f, jy - 8.5f, Color(0xFFFFD86B), 1.2f)
                        pill("酒", jx, jy - 1f, 5.2f, Color(0xFFF5E1B8), Color(0xFF6D3B1E), bold = true)
                        tag("菊花酒", jx, jy + 14f, 5.6f)
                    }
                }
                // 重阳糕碟（主展台左侧）
                val kx = 378f; val ky = 202f
                add(ky + 3f) {
                    with(env) {
                        O(kx, ky + 2f, 11f, 3f, Color(0x3D182A1C))
                        O(kx, ky, 10f, 3.2f, Color(0xFFF7F4EC))
                        R(kx - 7f, ky - 4.5f, 14f, 4.5f, Color(0xFFFFF4D6))
                        R(kx - 5.5f, ky - 8f, 11f, 3.6f, Color(0xFFFBE8B5))
                        R(kx - 4f, ky - 10.8f, 8f, 2.8f, Color(0xFFFFF4D6))
                        C(kx, ky - 10.8f, 1.5f, Color(0xFFD63A2F))
                        tag("重阳糕", kx, ky + 13f, 5.6f)
                    }
                }
                // 登高祈福小旗与茱萸香囊（副展台空地）
                val fx = 216f; val fy = 166f
                add(fy + 6f) {
                    with(env) {
                        O(fx, fy + 4f, 14f, 3.5f, Color(0x3318281C))
                        R(fx - 12f, fy - 38f, 2f, 42f, Color(0xFF7D5A3C))
                        pathTri(fx - 10f, fy - 38f, fx + 10f, fy - 33f, fx - 10f, fy - 26f, Color(0xFFD63A2F))
                        pill("登高", fx - 2f, fy - 31f, 4.8f, Color(0xFFD63A2F), Color(0xFFFFE27A), bold = true)
                        // 香囊小桌与茱萸枝
                        R(fx - 12f, fy - 4f, 28f, 6f, Color(0xFFB98A55))
                        O(fx - 4f, fy - 5f, 5f, 3.5f, Color(0xFFE8566B))
                        O(fx + 7f, fy - 5f, 5f, 3.5f, Color(0xFFF2B84B))
                        line(fx + 12f, fy - 4f, fx + 17f, fy - 16f, Color(0xFF4E8F4A), 1.2f)
                        C(fx + 16f, fy - 13f, 1.4f, Color(0xFFD63A2F))
                        C(fx + 13f, fy - 10f, 1.4f, Color(0xFFD63A2F))
                        tag("茱萸香囊 · 登高旗", fx + 2f, fy + 20f, 5.8f)
                    }
                }
            }

            else -> Unit
        }
    }
}
