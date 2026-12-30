package com.zhaoxi.app.ui.screens

import com.zhaoxi.app.town.TownMotionPace
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import com.zhaoxi.app.data.FestivalCatalog
import com.zhaoxi.app.data.FestivalPropKind
import com.zhaoxi.app.data.FestivalSkyKind
import com.zhaoxi.app.data.TownTheme
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * 53 个新增中外节日与节气的地面立体模型与天空特效。
 * 仅在 FestivalCatalog.item(theme) != null 时绘制，不影响原有 22 个旧主题与圣诞专属陈设。
 * 主展台位于旧有节庆空地 (412, 196)，副展台位于 (216, 166)（新主题下旧展台均空置），旗阵在广场两侧。
 */
object TownFestivalModels {
    val altarHotspot = Hotspot("festival_altar", 412f, 204f, 24f, "看节日物品与庆典", "Festival items & celebration")

    fun drawGroundProps(env: TownDrawEnv, theme: TownTheme, t: Float) {
        val item = FestivalCatalog.item(theme) ?: return
        val c1 = Color(item.c1); val c2 = Color(item.c2)
        with(env) {
            // 主展台：圆形主题绒毯 + 主题道具模型 + 大招牌旗杆
            val mx = 412f; val my = 196f
            O(mx, my + 4f, 31f, 8f, Color(0x3D182A1C))
            O(mx, my + 2f, 29f, 7.2f, c1.copy(alpha = 0.35f))
            O(mx, my + 1f, 24f, 5.8f, c2.copy(alpha = 0.45f))

            // 广场两侧主题旗帜（列队感，随风摆动）
            listOf(168f to 164f, 304f to 164f).forEachIndexed { i, (fx, fy) ->
                val wave = sin(t * 1.3f + i * 0.8f) * 1.5f
                O(fx, fy + 2f, 5f, 2f, Color(0x3318281C))
                R(fx - 1f, fy - 36f, 2f, 38f, Color(0xFFC9A24B))
                pathTri(fx + 1f, fy - 36f, fx + 18f + wave, fy - 31f, fx + 1f, fy - 25f, if (i == 0) c1 else c2)
                C(fx, fy - 36.5f, 2f, Color(0xFFFFD86B))
            }

            drawPropByKind(this, item.prop, mx, my, c1, c2, t)

            // 副展台 (216, 166)：花篮礼盒与主题大字小摆件组合
            val sx2 = 216f; val sy2 = 166f
            O(sx2, sy2 + 3f, 22f, 5f, Color(0x3318281C))
            R(sx2 - 18f, sy2 - 4f, 36f, 7f, Color(0xFFB98A55))
            O(sx2, sy2 - 4f, 18f, 4.2f, Color(0xFFE8C88A))
            // 三个主题色礼物篮/果盘
            for (k in -1..1) {
                val bx = sx2 + k * 11f
                O(bx, sy2 - 5f, 5f, 3.2f, c1)
                C(bx - 1.5f, sy2 - 8f, 2.4f, c2); C(bx + 1.5f, sy2 - 8.5f, 2.4f, c1)
                line(bx - 3f, sy2 - 7f, bx, sy2 - 12f - abs(k), c2, 1f)
                line(bx + 3f, sy2 - 7f, bx, sy2 - 12f - abs(k), c2, 1f)
            }
            tag("${item.glyph} ${item.zh}", sx2, sy2 + 18f, 6.2f)
            tag("${item.zh} · ${item.tagZh.take(8)}", mx, my + 24f, 6.2f)
        }
    }

    /** 按各自底座接地深度拆队绘制（修复原主展台/副展台/两侧旗杆共用一个 sortY 导致挡住更靠下人物的穿模）。 */
    fun drawGroundPropsSorted(env: TownDrawEnv, theme: TownTheme, t: Float, add: (Float, () -> Unit) -> Unit) {
        val item = FestivalCatalog.item(theme) ?: return
        val c1 = Color(item.c1); val c2 = Color(item.c2)
        // 两侧旗帜（底座 fy+2 = 166）
        add(166f) {
            env.run {
                listOf(168f to 164f, 304f to 164f).forEachIndexed { i, (fx, fy) ->
                    val wave = sin(t * 1.3f + i * 0.8f) * 1.5f
                    O(fx, fy + 2f, 5f, 2f, Color(0x3318281C))
                    R(fx - 1f, fy - 36f, 2f, 38f, Color(0xFFC9A24B))
                    pathTri(fx + 1f, fy - 36f, fx + 18f + wave, fy - 31f, fx + 1f, fy - 25f, if (i == 0) c1 else c2)
                    C(fx, fy - 36.5f, 2f, Color(0xFFFFD86B))
                }
            }
        }
        // 副展台（底座 sy2+5 ≈ 171）
        add(171f) {
            env.run {
                val sx2 = 216f; val sy2 = 166f
                O(sx2, sy2 + 3f, 22f, 5f, Color(0x3318281C))
                R(sx2 - 18f, sy2 - 4f, 36f, 7f, Color(0xFFB98A55))
                O(sx2, sy2 - 4f, 18f, 4.2f, Color(0xFFE8C88A))
                for (k in -1..1) {
                    val bx = sx2 + k * 11f
                    O(bx, sy2 - 5f, 5f, 3.2f, c1)
                    C(bx - 1.5f, sy2 - 8f, 2.4f, c2); C(bx + 1.5f, sy2 - 8.5f, 2.4f, c1)
                    line(bx - 3f, sy2 - 7f, bx, sy2 - 12f - abs(k), c2, 1f)
                    line(bx + 3f, sy2 - 7f, bx, sy2 - 12f - abs(k), c2, 1f)
                }
                tag("${item.glyph} ${item.zh}", sx2, sy2 + 18f, 6.2f)
            }
        }
        // 主展台（底座 my+4 = 200）
        add(200f) {
            env.run {
                val mx = 412f; val my = 196f
                O(mx, my + 4f, 31f, 8f, Color(0x3D182A1C))
                O(mx, my + 2f, 29f, 7.2f, c1.copy(alpha = 0.35f))
                O(mx, my + 1f, 24f, 5.8f, c2.copy(alpha = 0.45f))
                drawPropByKind(env, item.prop, mx, my, c1, c2, t)
                tag("${item.zh} · ${item.tagZh.take(8)}", mx, my + 24f, 6.2f)
            }
        }
    }

    private fun drawPropByKind(
        env: TownDrawEnv, prop: FestivalPropKind, x: Float, y: Float, c1: Color, c2: Color, t: Float
    ) = with(env) {
        when (prop) {
            FestivalPropKind.LANTERN_FAIR -> {
                // 宫灯串架：两根立柱 + 横杆挂 5 盏随微风摇晃的彩绘宫灯
                R(x - 24f, y - 42f, 2.4f, 44f, Color(0xFF7D4E28)); R(x + 21.6f, y - 42f, 2.4f, 44f, Color(0xFF7D4E28))
                R(x - 27f, y - 44f, 54f, 3f, Color(0xFFB03A2E))
                for (k in 0 until 5) {
                    val lx = x - 18f + k * 9f
                    val sway = sin(t * TownMotionPace.LANTERN_SWAY_RAD_PER_SEC + k * 0.5f) * 1.4f
                    line(lx, y - 41f, lx + sway, y - 35f, Color(0xFF5D4037), 0.9f)
                    O(lx + sway, y - 29f, 4.4f, 5.4f, if (k % 2 == 0) c1 else c2)
                    R(lx + sway - 2.4f, y - 35f, 4.8f, 1.4f, Color(0xFFFFD86B))
                    line(lx + sway, y - 23.6f, lx + sway, y - 19.5f, Color(0xFFFFD86B), 1f)
                }
            }
            FestivalPropKind.FLOWER_ARCH -> {
                // 花艺拱门：双弯柱 + 繁茂花球 + 飘落花瓣
                R(x - 22f, y - 26f, 3.4f, 28f, Color(0xFF8D6E63)); R(x + 18.6f, y - 26f, 3.4f, 28f, Color(0xFF8D6E63))
                for (k in 0 until 13) {
                    val u = k / 12f
                    val ax = x - 22f + u * 44f
                    val ay = y - 26f - sin(u * 3.14159f) * 18f
                    C(ax, ay, 5f, if (k % 2 == 0) c1 else c2)
                    C(ax - 1f, ay - 1.4f, 2.2f, Color(0xFFFFF8E7))
                }
                for (k in 0..5) {
                    val ph = ((t * 0.3f + k * 0.17f) % 1f)
                    C(x - 22f + ph * 44f, y - 40f + ph * 38f, 1.6f, c1.copy(alpha = 0.8f))
                }
            }
            FestivalPropKind.BUNTING_STAGE -> {
                // 小舞台 + 三角彩旗拉花 + 舞台射灯
                R(x - 26f, y - 8f, 52f, 9f, Color(0xFF7E57C2))
                R(x - 28f, y + 1f, 56f, 3f, Color(0xFF5E35B1))
                for (k in 0 until 6) {
                    pathTri(x - 26f + k * 9f, y - 4f, x - 21f + k * 9f, y - 4f, x - 23.5f + k * 9f, y + 1f, if (k % 2 == 0) c1 else c2)
                }
                line(x - 26f, y - 36f, x + 26f, y - 32f, Color.White, 1f)
                for (k in 0 until 8) {
                    val bx = x - 23f + k * 7f; val by = y - 35f + k * 0.5f
                    pathTri(bx, by, bx + 5f, by, bx + 2.5f, by + 7f, if (k % 2 == 0) c1 else c2)
                }
                R(x - 26f, y - 38f, 2.4f, 32f, Color(0xFF5D4037)); R(x + 24f, y - 38f, 2.4f, 32f, Color(0xFF5D4037))
            }
            FestivalPropKind.GIFT_STALL -> {
                // 礼物摊：条纹遮阳伞 + 大小礼盒堆叠
                R(x - 1.2f, y - 38f, 2.4f, 38f, Color(0xFF7D4E28))
                O(x, y - 36f, 26f, 7f, c1); O(x, y - 37.5f, 20f, 5f, c2)
                for (k in -1..1) {
                    val gx = x + k * 13f; val h = if (k == 0) 14f else 10f
                    R(gx - 5.5f, y - h, 11f, h, if (k % 2 == 0) c2 else c1)
                    R(gx - 1f, y - h, 2f, h, Color(0xFFFFD86B))
                    O(gx - 2.4f, y - h - 1.5f, 2.4f, 1.6f, Color(0xFFFFD86B)); O(gx + 2.4f, y - h - 1.5f, 2.4f, 1.6f, Color(0xFFFFD86B))
                }
            }
            FestivalPropKind.FOOD_FEAST -> {
                // 丰盛长桌 + 蒸笼热气 + 果盘
                R(x - 26f, y - 9f, 52f, 9f, Color(0xFF9C6B3C))
                R(x - 26f, y - 10f, 52f, 3f, Color(0xFFD7A86E))
                for (k in -1..1) {
                    val px = x + k * 15f
                    O(px, y - 11f, 7f, 3f, Color(0xFFFFF8E7))
                    C(px - 2f, y - 12.5f, 2.6f, c1); C(px + 2f, y - 12f, 2.6f, c2); C(px, y - 14f, 2.4f, Color(0xFFFF8C42))
                }
                R(x - 6f, y - 18f, 12f, 6f, Color(0xFFB9834C))
                for (k in 0..2) { val ph = ((t * 0.5f + k * 0.33f) % 1f); C(x - 3f + k * 3f, y - 20f - ph * 15f, 2f + ph * 2f, Color.White.copy(alpha = 0.5f * (1f - ph))) }
            }
            FestivalPropKind.TEA_TABLE -> {
                O(x, y - 6f, 18f, 6f, Color(0xFF8D6E63)); R(x - 15f, y - 6f, 30f, 6f, Color(0xFFA1887F))
                for (k in -1..1) { O(x + k * 10f, y - 7f, 3f, 2f, Color(0xFFF7F4EC)) }
                O(x, y - 10f, 5f, 4f, c1); R(x - 3f, y - 15f, 6f, 2f, c2)
                for (k in 0..2) { val ph = ((t * 0.4f + k * 0.33f) % 1f); C(x + sin(ph * 6f + k) * 2f, y - 16f - ph * 16f, 1.8f + ph * 2f, Color.White.copy(alpha = 0.5f * (1f - ph))) }
            }
            FestivalPropKind.PLANT_TREE -> {
                // 祈福树：主干 + 三层树冠 + 树上挂满红丝带与花灯
                R(x - 3f, y - 20f, 6f, 22f, Color(0xFF6D4C41))
                C(x, y - 26f, 14f, c1); C(x - 11f, y - 20f, 9f, c2); C(x + 11f, y - 20f, 9f, c1)
                for (k in 0..7) {
                    val a = k * 0.8f + t * 0.4f
                    O(x + cos(a) * 11f, y - 24f + sin(a) * 6f, 1.8f, 3f, Color(0xFFFF5252))
                }
            }
            FestivalPropKind.BOOK_STALL -> {
                R(x - 22f, y - 30f, 44f, 32f, Color(0xFF8D5B36))
                for (sIdx in 0..2) {
                    R(x - 20f, y - 26f + sIdx * 9f, 40f, 1.6f, Color(0xFFD7A86E))
                    for (b in 0 until 7) {
                        R(x - 18f + b * 5.4f, y - 25f + sIdx * 9f, 4.2f, 7.5f, if ((b + sIdx) % 2 == 0) c1 else c2)
                    }
                }
                O(x, y - 1f, 14f, 3.5f, Color(0xFFFFF8E7))
            }
            FestivalPropKind.MUSIC_STAGE -> {
                // 音乐台 + 架子鼓/琴弦竖琴 + 跳动音符
                R(x - 24f, y - 6f, 48f, 7f, Color(0xFF37474F))
                R(x - 22f, y - 4f, 44f, 3f, c1)
                // 竖琴/弦琴模型
                pathTri(x - 10f, y - 8f, x - 10f, y - 32f, x + 12f, y - 8f, c2)
                pathTri(x - 7f, y - 10f, x - 7f, y - 26f, x + 8f, y - 10f, Color(0xFFFFF8E7))
                for (k in 0..4) {
                    val ph = ((t * 0.8f + k * 0.2f) % 1f)
                    T(if (k % 2 == 0) "♪" else "♫", x - 16f + k * 8f, y - 30f - ph * 20f, 9f, if (k % 2 == 0) c1 else c2, bold = true)
                }
            }
            FestivalPropKind.CAT_HOUSE -> {
                // 猫爬架 + 猫窝 + 摇尾巴小猫
                R(x - 12f, y - 2f, 24f, 4f, Color(0xFFD7A86E))
                R(x - 2f, y - 28f, 4f, 26f, Color(0xFFB98A55))
                R(x - 13f, y - 30f, 26f, 4f, c1)
                R(x - 11f, y - 18f, 22f, 12f, c2)
                O(x - 2f, y - 13f, 5f, 5f, Color(0xFF4A3728))
                C(x + 5f, y - 5f, 4.2f, Color(0xFFFFD166)); pathTri(x + 2f, y - 8f, x + 4f, y - 12f, x + 6f, y - 8f, Color(0xFFFFD166))
                pathTri(x + 6f, y - 8f, x + 8f, y - 12f, x + 9f, y - 7f, Color(0xFFFFD166))
            }
            FestivalPropKind.ICE_CREAM_TRUCK -> {
                // 冰淇淋小车：车身 + 车窗 + 顶上的巨型冰淇淋甜筒 + 车轮
                R(x - 24f, y - 20f, 48f, 18f, Color(0xFFFFF4F8))
                R(x - 24f, y - 20f, 48f, 6f, c1)
                R(x - 19f, y - 13f, 14f, 8f, Color(0xFF81D4FA)); R(x + 2f, y - 13f, 18f, 8f, Color(0xFF81D4FA))
                C(x - 14f, y - 1f, 5f, Color(0xFF37474F)); C(x + 14f, y - 1f, 5f, Color(0xFF37474F))
                C(x - 14f, y - 1f, 2f, Color(0xFFB0BEC5)); C(x + 14f, y - 1f, 2f, Color(0xFFB0BEC5))
                // 巨型甜筒
                pathTri(x - 7f, y - 26f, x + 7f, y - 26f, x, y - 12f, Color(0xFFD7A86E))
                C(x, y - 29f, 8f, c1); C(x, y - 35f, 5f, c2)
            }
            FestivalPropKind.BEER_GARDEN -> {
                // 啤酒节木酒桶 + 长桌与麦酒杯
                for (k in -1..0) {
                    val bx = x + k * 22f - 2f
                    O(bx, y - 9f, 9f, 11f, Color(0xFFB9803F)); R(bx - 9f, y - 12f, 18f, 2f, Color(0xFF616161)); R(bx - 9f, y - 4f, 18f, 2f, Color(0xFF616161))
                }
                R(x + 4f, y - 12f, 24f, 4f, Color(0xFFD7A86E)); R(x + 6f, y - 8f, 2f, 8f, Color(0xFF8D6E63)); R(x + 24f, y - 8f, 2f, 8f, Color(0xFF8D6E63))
                for (k in 0..2) {
                    R(x + 8f + k * 7f, y - 17f, 4.5f, 5.5f, Color(0xFFFFC93C)); C(x + 10f + k * 7f, y - 18f, 3f, Color.White)
                }
            }
            FestivalPropKind.MASK_PARADE -> {
                // 狂欢节面具立架与彩羽
                R(x - 22f, y - 34f, 44f, 3f, c1); R(x - 21f, y - 32f, 3f, 32f, Color(0xFF7D4E28)); R(x + 18f, y - 32f, 3f, 32f, Color(0xFF7D4E28))
                for (k in 0..2) {
                    val mx = x - 14f + k * 14f
                    val wave = sin(t * 1.4f + k * 0.7f) * 1.4f
                    pathTri(mx - 3f, y - 34f, mx - 8f + wave, y - 48f, mx + 1f, y - 36f, c2)
                    pathTri(mx + 1f, y - 34f, mx + 6f + wave, y - 47f, mx + 4f, y - 33f, c1)
                    O(mx, y - 24f, 7f, 5f, if (k % 2 == 0) c1 else c2)
                    C(mx - 2.4f, y - 24.5f, 1.5f, Color(0xFF1B263B)); C(mx + 2.4f, y - 24.5f, 1.5f, Color(0xFF1B263B))
                }
            }
            FestivalPropKind.SKY_LANTERN_RACK -> {
                // 孔明灯架 + 升空的暖橙孔明灯
                R(x - 20f, y - 26f, 2.4f, 27f, Color(0xFF7D4E28)); R(x + 17.6f, y - 26f, 2.4f, 27f, Color(0xFF7D4E28))
                R(x - 22f, y - 28f, 44f, 3f, Color(0xFFB03A2E))
                for (k in 0..3) {
                    val ph = ((t * 0.18f + k * 0.25f) % 1f)
                    val lx = x - 14f + k * 9f + sin(ph * 5f + k) * 4f
                    val ly = y - 20f - ph * 62f
                    val a = (1f - ph).coerceIn(0.15f, 0.95f)
                    C(lx, ly, 7f, Color(0xFFFF9800).copy(alpha = 0.18f * a))
                    R(lx - 3.5f, ly - 5f, 7f, 9f, Color(0xFFFFB74D).copy(alpha = a))
                    pathTri(lx - 3.5f, ly - 5f, lx + 3.5f, ly - 5f, lx, ly - 9f, Color(0xFFFFCC80).copy(alpha = a))
                }
            }
            FestivalPropKind.BAMBOO_GROVE -> {
                for (k in 0..5) {
                    val bx = x - 18f + k * 7f
                    val h = 34f + (k % 3) * 7f
                    val sway = sin(t * TownMotionPace.GENTLE_SWAY_RAD_PER_SEC + k * 0.5f) * 1.5f
                    R(bx - 1.4f + sway * 0.4f, y - h, 2.8f, h, if (k % 2 == 0) c1 else c2)
                    O(bx - 4f + sway, y - h + 4f, 4.5f, 1.8f, c1); O(bx + 4f + sway, y - h + 8f, 4.5f, 1.8f, c2)
                }
            }
            FestivalPropKind.WATER_DRUM -> {
                // 泼水节大铜鼓/水缸 + 四溅水花
                O(x, y - 8f, 17f, 12f, c1); O(x, y - 17f, 15f, 5f, c2)
                for (k in 0..9) {
                    val ph = ((t * 0.9f + k * 0.1f) % 1f)
                    val a = k * 0.628f
                    val px = x + cos(a) * (10f + ph * 22f); val py = y - 20f - sin(ph * 3.14f) * 18f + ph * 18f
                    C(px, py, 2f, Color(0xFF4CC9F0).copy(alpha = 0.85f * (1f - ph)))
                }
            }
            FestivalPropKind.HORSE_STATUE -> {
                // 奔马石雕：底座 + 扬蹄奔马轮廓
                R(x - 20f, y - 6f, 40f, 8f, Color(0xFFB0BEC5)); O(x, y - 6f, 20f, 3f, Color(0xFFCFD8DC))
                val stone = if (c1.red > 0.5f) c1 else Color(0xFFECEFF1)
                O(x - 2f, y - 20f, 13f, 7f, stone)
                R(x + 7f, y - 31f, 7f, 14f, stone); O(x + 12f, y - 32f, 5.5f, 3.4f, stone)
                line(x - 10f, y - 16f, x - 18f, y - 7f, stone, 3f); line(x + 7f, y - 16f, x + 16f, y - 24f, stone, 3f)
                line(x + 4f, y - 16f, x + 4f, y - 7f, stone, 3f)
                pathTri(x - 13f, y - 23f, x - 23f, y - 28f, x - 14f, y - 15f, stone)
            }
            FestivalPropKind.MILK_POT -> {
                // 牛奶罐与奶白圆桶
                R(x - 14f, y - 22f, 18f, 22f, Color(0xFFCFD8DC)); O(x - 5f, y - 22f, 9f, 3f, Color(0xFFFAFAFA))
                R(x - 8f, y - 28f, 6f, 7f, Color(0xFFECEFF1))
                O(x + 12f, y - 8f, 10f, 8f, c2); O(x + 12f, y - 15f, 9f, 3f, Color.White)
            }
            FestivalPropKind.SNOW_MAN -> {
                // 冬日小雪人（非圣诞模型：围巾与毛线帽随主题色）
                O(x, y - 9f, 12f, 11f, Color.White); O(x, y - 23f, 8.5f, 8f, Color.White)
                R(x - 9f, y - 16f, 18f, 3.4f, c1)
                R(x - 7f, y - 33f, 14f, 6f, c2); O(x, y - 26.5f, 8.5f, 2.2f, c2)
                C(x - 3f, y - 24f, 1f, Color(0xFF263238)); C(x + 3f, y - 24f, 1f, Color(0xFF263238))
                pathTri(x, y - 23f, x + 6f, y - 21.5f, x, y - 21f, Color(0xFFFF9800))
            }
            FestivalPropKind.EGG_NEST -> {
                // 彩蛋窝/万寿菊供台（配色随主题）
                O(x, y - 4f, 22f, 7f, Color(0xFFB98A55)); O(x, y - 6f, 19f, 5.5f, Color(0xFFD7A86E))
                for (k in 0..5) {
                    val ex = x - 12f + (k % 3) * 11f; val ey = y - 10f - (k / 3) * 6f
                    O(ex, ey, 5f, 6.5f, if (k % 2 == 0) c1 else c2)
                    C(ex - 1.4f, ey - 2f, 1.1f, Color(0xAAFFFFFF))
                }
            }
            FestivalPropKind.HEART_BALLOON -> {
                for (k in 0..4) {
                    val hover = sin(t * TownMotionPace.GENTLE_SWAY_RAD_PER_SEC + k * 0.6f) * 2f
                    val hx = x - 18f + k * 9f; val hy = y - 28f - (k % 2) * 9f + hover
                    line(hx, hy + 5f, x, y - 2f, Color(0xAAFFFFFF), 0.9f)
                    heart(hx, hy, 7f, if (k % 2 == 0) c1 else c2)
                }
            }
            FestivalPropKind.FARM_HARVEST -> {
                // 丰收麦垛与南瓜筐
                O(x - 12f, y - 10f, 13f, 12f, Color(0xFFFFD166)); C(x - 12f, y - 21f, 7f, Color(0xFFFFE082))
                for (k in 0..2) O(x + 8f + k * 7f, y - 4f, 5f, 4.5f, if (k % 2 == 0) c1 else Color(0xFFFF8F00))
            }
            FestivalPropKind.RICE_SHOOT -> {
                for (row in 0..1) for (k in 0..5) {
                    val rx = x - 22f + k * 8.5f; val ry = y - 2f + row * 6f
                    R(rx - 4f, ry - 2f, 8f, 4f, Color(0xFF8D6E63))
                    line(rx, ry - 1f, rx - 3f, ry - 12f, c1, 1.5f); line(rx, ry - 1f, rx + 3f, ry - 12f, c2, 1.5f)
                }
            }
            FestivalPropKind.LOTUS_RIVER -> {
                // 荷花水盆与荷叶灯
                O(x, y - 2f, 26f, 8f, Color(0xFF4FC3F7)); O(x, y - 3f, 23f, 6.5f, Color(0xFF81D4FA))
                for (k in 0..4) {
                    val lx = x - 14f + k * 7f; val ly = y - 4f + sin(t * TownMotionPace.GENTLE_SWAY_RAD_PER_SEC + k) * 0.8f
                    O(lx, ly, 5f, 2.4f, Color(0xFF43A047))
                    C(lx, ly - 3.5f, 3f, if (k % 2 == 0) c1 else c2)
                }
            }
            FestivalPropKind.SEEDLING_POT -> {
                for (k in -1..1) {
                    val px = x + k * 14f
                    pathTri(px - 7f, y - 14f, px + 7f, y - 14f, px + 5f, y - 1f, Color(0xFFD9774B))
                    R(px - 7.5f, y - 16f, 15f, 3f, Color(0xFFB85A32))
                    line(px, y - 16f, px, y - 26f, Color(0xFF43A047), 1.8f)
                    O(px - 4f, y - 25f, 4.5f, 2.2f, c1); O(px + 4f, y - 27f, 4.5f, 2.2f, c2)
                }
            }
            FestivalPropKind.RAIN_UMBRELLA -> {
                for (k in -1..1) {
                    val ux = x + k * 15f
                    line(ux, y - 1f, ux, y - 30f, Color(0xFF546E7A), 1.4f)
                    pathTri(ux - 15f, y - 26f, ux + 15f, y - 26f, ux, y - 36f, if (k % 2 == 0) c1 else c2)
                    O(ux, y - 25f, 15f, 3f, if (k % 2 == 0) c1 else c2)
                }
            }
            FestivalPropKind.SUNFLOWER_FIELD -> {
                for (k in 0..5) {
                    val sx2 = x - 20f + k * 8f
                    val sway = sin(t * TownMotionPace.GENTLE_SWAY_RAD_PER_SEC + k * 0.6f) * 1.3f
                    line(sx2, y, sx2 + sway, y - 24f, Color(0xFF43A047), 1.8f)
                    C(sx2 + sway, y - 26f, 5.5f, c1); C(sx2 + sway, y - 26f, 2.8f, Color(0xFF5D4037))
                }
            }
            FestivalPropKind.MAPLE_BONFIRE -> {
                // 枫叶篝火晚会：木柴堆 + 跳动火焰 + 红叶环
                for (k in 0..3) {
                    val a = k * 0.78f
                    line(x + cos(a) * 12f, y - 2f + sin(a) * 3f, x - cos(a) * 12f, y - 4f - sin(a) * 3f, Color(0xFF6D4C41), 3.6f)
                }
                val flick = sin(t * TownMotionPace.FLAME_BREATH_RAD_PER_SEC) * 1.8f
                pathTri(x - 11f, y - 4f, x + 11f, y - 4f, x + flick, y - 30f, c1)
                pathTri(x - 7f, y - 4f, x + 7f, y - 4f, x - flick * 0.5f, y - 23f, Color(0xFFFFC93C))
                for (k in 0..4) { val ph = ((t * 0.6f + k * 0.2f) % 1f); C(x - 10f + k * 5f, y - 30f - ph * 18f, 2.4f, c2.copy(alpha = 1f - ph)) }
            }
            FestivalPropKind.CHILI_BRAID -> {
                R(x - 24f, y - 36f, 2.4f, 36f, Color(0xFF8D6E63)); R(x + 21.6f, y - 36f, 2.4f, 36f, Color(0xFF8D6E63))
                R(x - 25f, y - 38f, 50f, 3f, Color(0xFFB98A55))
                for (k in 0..5) {
                    val bx = x - 18f + k * 7.2f
                    for (j in 0..4) O(bx + sin(j * 2f) * 1.2f, y - 32f + j * 5.5f, 2.3f, 3.6f, c1)
                }
            }
            FestivalPropKind.OSMANTHUS_POT, FestivalPropKind.CHRYSANTHEMUM_BED -> {
                for (k in -1..1) {
                    val px = x + k * 15f
                    pathTri(px - 8f, y - 11f, px + 8f, y - 11f, px + 6f, y, Color(0xFFB85A32))
                    C(px, y - 17f, 9f, if (prop == FestivalPropKind.OSMANTHUS_POT) Color(0xFF2E7D32) else c1)
                    for (b in 0 until 7) {
                        val a = b * 0.9f + t * 0.3f
                        C(px + cos(a) * 5.5f, y - 17f + sin(a) * 4.5f, 2.6f, if (prop == FestivalPropKind.OSMANTHUS_POT) Color(0xFFFFD54F) else c2)
                    }
                }
            }
        }
    }

    /** 53 个新主题的天空粒子与节庆横幅（天空层绘制，不遮挡地面互动标签）。 */
    fun drawSky(env: TownDrawEnv, theme: TownTheme, t: Float) {
        val item = FestivalCatalog.item(theme) ?: return
        val c1 = Color(item.c1); val c2 = Color(item.c2)
        with(env) {
            // 主题横幅放在广场上方净地（与主街彩旗 y=139 错开，颜色随主题变化）
            val bannerBg = if (groupColorIsDark(item.c1)) Color(0xEE2A1F2D) else Color(item.c1).copy(alpha = 0.92f)
            pill("${item.tagZh}", 412f, 128f, 7.2f, Color(0xE6222B35), Color(0xFFFFF6D6), bold = true)
            pill(bannerBg.let { "${item.glyph} ${item.blessZh.take(16)}" }, 1020f, 88f, 6.6f, bannerBg, Color.White, bold = true)

            when (item.sky) {
                FestivalSkyKind.PETALS -> for (k in 0..23) {
                    val px = (k * 61f + t * 14f + sin(t + k) * 10f) % 1240f
                    val py = (k * 37f + t * 22f) % 780f
                    O(px, py, 2.8f, 1.8f, if (k % 2 == 0) c1.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.85f))
                }
                FestivalSkyKind.CONFETTI -> for (k in 0..35) {
                    val px = (k * 47f + sin(t * 2f + k) * 14f) % 1240f
                    val py = (k * 29f + t * 30f) % 780f
                    R(px, py, 3.2f, 2.2f + 0.7f * sin(t * 1.4f + k), if (k % 3 == 0) c1 else if (k % 3 == 1) c2 else Color(0xFFFFD86B))
                }
                FestivalSkyKind.FIREFLIES -> for (k in 0..27) {
                    val fx = (k * 73f + sin(t * 0.9f + k) * 24f) % 1240f
                    val fy = (k * 53f + cos(t * 1.1f + k) * 18f) % 740f + 20f
                    val a = 0.35f + 0.55f * abs(sin(t * 1.2f + k * 0.8f))
                    C(fx, fy, 5f, c2.copy(alpha = 0.16f * a))
                    C(fx, fy, 1.8f, Color(0xFFFFF9C4).copy(alpha = a))
                }
                FestivalSkyKind.RAIN_DROP -> for (k in 0..40) {
                    val rx = (k * 37f + t * 90f) % 1240f
                    val ry = (k * 23f + t * 140f) % 780f
                    line(rx, ry, rx - 2.5f, ry + 8f, Color(0xFF90CAF9).copy(alpha = 0.55f), 1f)
                }
                FestivalSkyKind.LEAVES -> for (k in 0..21) {
                    val lx = (k * 59f + t * 18f + sin(t * 1.5f + k) * 14f) % 1240f
                    val ly = (k * 41f + t * 26f) % 780f
                    O(lx, ly, 3.4f, 2f, if (k % 2 == 0) c1 else Color(0xFFFFB300).let { it })
                }
                FestivalSkyKind.GOLD_SPARK -> for (k in 0..26) {
                    val ph = ((t * 0.35f + k * 0.04f) % 1f)
                    val gx = (k * 67f) % 1240f
                    val gy = 760f - ph * 700f
                    C(gx, gy, 1.8f * (1f - ph * 0.5f), Color(0xFFFFD86B).copy(alpha = (1f - ph) * 0.85f))
                }
                FestivalSkyKind.SNOW -> for (k in 0..30) {
                    val sx2 = (k * 53f + sin(t + k) * 10f) % 1240f
                    val sy2 = (k * 31f + t * 18f) % 780f
                    C(sx2, sy2, 1.8f, Color.White.copy(alpha = 0.88f))
                }
                FestivalSkyKind.HEARTS -> for (k in 0..17) {
                    val hx = (k * 71f + sin(t + k) * 10f) % 1240f
                    val hy = 780f - ((t * 20f + k * 47f) % 740f)
                    heart(hx, hy, 3.6f, if (k % 2 == 0) c1.copy(alpha = 0.85f) else c2.copy(alpha = 0.85f))
                }
                FestivalSkyKind.LANTERN_FLOAT -> for (k in 0..11) {
                    val ph = ((t * 0.06f + k * 0.083f) % 1f)
                    val lx = 60f + k * 104f + sin(t * 0.5f + k) * 10f
                    val ly = 760f - ph * 690f
                    C(lx, ly, 9f, Color(0xFFFF9800).copy(alpha = 0.12f))
                    R(lx - 4f, ly - 5f, 8f, 10f, Color(0xFFFFB74D).copy(alpha = 0.88f))
                    R(lx - 2.4f, ly - 6.5f, 4.8f, 2f, Color(0xFFD84315))
                    C(lx, ly + 1f, 1.6f, Color(0xFFFFF59D))
                }
                FestivalSkyKind.STARS -> for (k in 0..32) {
                    val sx2 = (k * 83f) % 1240f; val sy2 = 20f + (k * 37f) % 280f
                    val tw = 0.3f + 0.7f * abs(sin(t * 3f + k))
                    C(sx2, sy2, 1.8f * tw + 0.5f, Color(0xFFFFF59D).copy(alpha = tw))
                }
                FestivalSkyKind.BALLOONS -> for (k in 0..13) {
                    val ph = ((t * 0.07f + k * 0.07f) % 1f)
                    val bx = 40f + k * 92f + sin(t + k) * 12f
                    val by = 790f - ph * 720f
                    line(bx, by + 5f, bx, by + 14f, Color(0x99FFFFFF), 0.8f)
                    O(bx, by, 4.8f, 5.8f, if (k % 2 == 0) c1 else c2)
                    C(bx - 1.4f, by - 1.6f, 1.2f, Color.White.copy(alpha = 0.7f))
                }
                FestivalSkyKind.BUBBLES -> for (k in 0..20) {
                    val ph = ((t * 0.22f + k * 0.05f) % 1f)
                    val bx = (k * 67f) % 1240f + sin(t * 2f + k) * 5f
                    val by = 760f - ph * 690f
                    ds.drawCircle(c2.copy(alpha = 0.7f), 3.2f * s, Offset(sx(bx), sy(by)), style = androidx.compose.ui.graphics.drawscope.Stroke(1f * s))
                }
                FestivalSkyKind.RAINBOW -> {
                    val cx = 630f; val cy = 380f
                    val cols = listOf(0xFFFF5252, 0xFFFFB300, 0xFFFFEE58, 0xFF69F0AE, 0xFF40C4FF, 0xFFB388FF)
                    for (k in cols.indices) {
                        ds.drawArc(
                            Color(cols[k]).copy(alpha = 0.24f), 180f, 180f, false,
                            topLeft = Offset(sx(cx - 160f + k * 5f), sy(cy - 130f + k * 4f)),
                            size = androidx.compose.ui.geometry.Size((320f - k * 10f) * s, (220f - k * 8f) * s),
                            style = androidx.compose.ui.graphics.drawscope.Stroke(4f * s)
                        )
                    }
                }
                FestivalSkyKind.METEOR -> for (k in 0..5) {
                    val ph = ((t * 0.35f + k * 0.19f) % 1f)
                    val mx = 120f + ((k * 210f) % 900f) + ph * 150f
                    val my = 30f + (k % 3) * 28f + ph * 80f
                    line(mx, my, mx - 26f, my - 14f, Color(0xFFFFF9C4).copy(alpha = (1f - ph) * 0.85f), 1.8f)
                    C(mx, my, 2.4f, Color.White.copy(alpha = 1f - ph))
                }
            }
        }
    }

    private fun groupColorIsDark(c: Long): Boolean = c != 0L
}
