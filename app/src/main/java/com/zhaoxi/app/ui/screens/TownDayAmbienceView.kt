package com.zhaoxi.app.ui.screens

import androidx.compose.ui.graphics.Color
import com.zhaoxi.app.town.DayPropKind
import com.zhaoxi.app.town.TownDayAmbienceProp
import kotlin.math.sin

/** 行程氛围物件的像素立体绘制（参与小镇深度排序，人物走到后面自然被遮挡），带可点击热区与标签。 */
object TownDayAmbienceView {

    fun hotspotOf(p: TownDayAmbienceProp): Hotspot =
        Hotspot(p.key, p.x, p.y, 22f, "${p.label}（${p.taskTitle.take(6)}）", p.label)

    fun drawSorted(env: TownDrawEnv, props: List<TownDayAmbienceProp>, t: Float, add: (Float, () -> Unit) -> Unit) {
        for (p in props) {
            add(p.y + 4f) {
                with(env) {
                    val x = p.x; val y = p.y
                    O(x, y + 2f, 24f, 5f, Color(0x330F1F1A))
                    when (p.kind) {
                        DayPropKind.PARTY_TABLE -> {
                            // 餐桌台布与桌腿
                            R(x - 20f, y - 8f, 3f, 9f, Color(0xFF6E4A2E)); R(x + 17f, y - 8f, 3f, 9f, Color(0xFF6E4A2E))
                            R(x - 22f, y - 13f, 44f, 6f, Color(0xFFC84B3C))
                            R(x - 23f, y - 14f, 46f, 3f, Color(0xFFFFF2DC))
                            // 菜肴与蛋糕
                            O(x - 12f, y - 14f, 5f, 1.8f, Color(0xFFE8F5E9)); C(x - 12f, y - 15f, 2.5f, Color(0xFF66BB6A))
                            O(x + 2f, y - 14f, 5f, 1.8f, Color(0xFFE8F5E9)); C(x + 2f, y - 15f, 2.4f, Color(0xFFFFA726))
                            R(x + 9f, y - 19f, 9f, 5f, Color(0xFFFFF3E0)); R(x + 10f, y - 20f, 7f, 2f, Color(0xFFE91E63))
                            line(x + 13.5f, y - 20f, x + 13.5f, y - 24f, Color(0xFFFFD54F), 0.9f)
                            C(x + 13.5f, y - 25f, 1f, Color(0xFFFFEB3B))
                            // 两侧气球束轻轻飘动
                            val bob = sin(t * 2f) * 1.4f
                            line(x - 22f, y - 14f, x - 26f, y - 32f + bob, Color(0xFFDDD6C3), 0.6f)
                            C(x - 27f, y - 35f + bob, 4.2f, Color(0xFFFF6B6B))
                            C(x - 21f, y - 34f - bob, 4f, Color(0xFF4ECDC4))
                        }
                        DayPropKind.CAMP_TENT -> {
                            // 三角帐篷主体（暖橙 + 暗色内帐）
                            pathTri(x - 21f, y, x - 6f, y - 25f, x + 6f, y, Color(0xFFF2994A))
                            pathTri(x - 6f, y - 25f, x + 18f, y, x + 6f, y, Color(0xFFD97B2B))
                            pathTri(x - 11f, y, x - 4f, y - 18f, x + 3f, y, Color(0xFF4A2E1E))
                            line(x - 6f, y - 25f, x - 6f, y - 29f, Color(0xFFE0C097), 1f)
                            // 小篝火与背包
                            line(x + 16f, y + 2f, x + 26f, y - 1f, Color(0xFF6D4C41), 1.6f)
                            line(x + 17f, y - 1f, x + 25f, y + 2f, Color(0xFF5D4037), 1.6f)
                            val fl = 1f + sin(t * 9f) * 0.2f
                            pathTri(x + 17f, y, x + 21f, y - 9f * fl, x + 25f, y, Color(0xFFFF7043))
                            pathTri(x + 19f, y, x + 21f, y - 5.5f * fl, x + 23f, y, Color(0xFFFFEE58))
                            R(x - 26f, y - 8f, 6f, 8f, Color(0xFF3D6E63))
                        }
                        DayPropKind.LUGGAGE_TRIP -> {
                            // 旅行箱堆与路牌
                            R(x - 22f, y - 14f, 17f, 14f, Color(0xFF3D6E63))
                            R(x - 20f, y - 14f, 2f, 14f, Color(0xFF9FD8C8)); R(x - 10f, y - 14f, 2f, 14f, Color(0xFF9FD8C8))
                            R(x - 16f, y - 17f, 5f, 3f, Color(0xFF2B4F46))
                            R(x - 5f, y - 9f, 14f, 9f, Color(0xFFE8A31C))
                            R(x - 2f, y - 12f, 6f, 3f, Color(0xFFB87C10))
                            // 方向路牌
                            R(x + 12f, y - 28f, 2.2f, 28f, Color(0xFF8D6E63))
                            R(x + 5f, y - 28f, 20f, 5.5f, Color(0xFF2F8F83))
                            pathTri(x + 25f, y - 28f, x + 29f, y - 25.2f, x + 25f, y - 22.5f, Color(0xFF2F8F83))
                            T("出发", x + 15f, y - 23.6f, 3.6f, Color(0xFFFFFFFF), bold = true)
                        }
                        DayPropKind.CINEMA_SCREEN -> {
                            R(x - 22f, y - 32f, 2f, 32f, Color(0xFF5D4E45)); R(x + 20f, y - 32f, 2f, 32f, Color(0xFF5D4E45))
                            R(x - 21f, y - 31f, 42f, 25f, Color(0xFF263238))
                            R(x - 18f, y - 28f, 36f, 19f, Color(0xFFF7F5EE))
                            R(x - 18f, y - 28f, 36f, 4f, Color(0xFFB0BEC5))
                            T("映", x, y - 15f, 8f, Color(0xFF78909C), bold = true)
                            // 两侧暖色灯串
                            for (k in 0..4) C(x - 22f + k * 11f, y - 34f + sin(t * 2f + k) * 0.6f, 1.2f, Color(0xFFFFE082))
                        }
                        DayPropKind.STUDY_DESK -> {
                            R(x - 18f, y - 12f, 3f, 13f, Color(0xFF7D5636)); R(x + 15f, y - 12f, 3f, 13f, Color(0xFF7D5636))
                            R(x - 21f, y - 14f, 42f, 3.5f, Color(0xFFC89B6D))
                            // 书堆与纸卷
                            R(x - 16f, y - 18f, 12f, 3.5f, Color(0xFF4E79A7)); R(x - 15f, y - 21f, 11f, 3f, Color(0xFFE15759))
                            R(x + 2f, y - 15f, 10f, 1.5f, Color(0xFFFFFDF5))
                            // 暖光小台灯
                            line(x + 13f, y - 14f, x + 14f, y - 25f, Color(0xFF546E7A), 1.4f)
                            pathTri(x + 9f, y - 21f, x + 14f, y - 27f, x + 19f, y - 21f, Color(0xFFFFD166))
                            val glow = 0.14f + 0.06f * sin(t * 3f)
                            C(x + 13f, y - 17f, 9f, Color(0xFFFFE082).copy(alpha = glow))
                        }
                        DayPropKind.WORK_DESK -> {
                            R(x - 17f, y - 12f, 3f, 13f, Color(0xFF455A64)); R(x + 14f, y - 12f, 3f, 13f, Color(0xFF455A64))
                            R(x - 20f, y - 14f, 40f, 3f, Color(0xFFECEFF1))
                            // 笔记本电脑
                            R(x - 9f, y - 24f, 15f, 10f, Color(0xFF37474F)); R(x - 7.5f, y - 22.5f, 12f, 7f, Color(0xFF80CBC4))
                            R(x - 11f, y - 14.5f, 19f, 2f, Color(0xFF546E7A))
                            // 公文包与咖啡
                            R(x + 11f, y - 11f, 11f, 10f, Color(0xFF8D5B3D)); R(x + 14f, y - 14f, 5f, 3f, Color(0xFF6D452B))
                            R(x - 17f, y - 19f, 4.5f, 5f, Color(0xFFFFFFFF))
                        }
                    }
                    T(p.label, x, y + 12f, 4.8f, Color(0xFFFFF6D6), bold = true)
                    T("今日行程", x, y + 17.5f, 3.6f, Color(0xFFDDF4FA))
                }
            }
        }
    }
}
