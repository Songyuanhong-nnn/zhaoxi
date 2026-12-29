package com.zhaoxi.app.ui.screens

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import com.zhaoxi.app.town.LifeSceneKind
import com.zhaoxi.app.town.TownLifeConnect
import com.zhaoxi.app.town.TownLifeScene
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * 小镇 × 真实行程联动场景绘制（v2.14.9）：
 *  - 露天电影院：镜湖北岸草坪 (1030, 226) 一带。动态银幕（山景落日 / 星空星球 / 海浪帆船三镜头轮播）、
 *    放映机柔光束、爆米花桶、红座椅与慢呼吸暖光灯泡（不闪跳）；观影互动开启 12 秒进度条与飘星动画。
 *  - 旅行出发站：东侧大道旁 (832, 196)。站牌显示真实旅行标题与时间、贴贴纸行李箱堆；
 *    南北大道 (x≈796) 上有循环接驳小巴士（车轮缓动、车头柔光）；旅行互动开启 6.5 秒纸飞机航迹与飘车票。
 *  - 行李箱小跟班：今日有旅行行程时，一只小行李箱跟在主角身后走（在帧循环里平滑 lerp 坐标）。
 */
object TownLifeSceneModels {
    private const val CX = 1030f
    private val SC_CHAIR = Color(0xFFC0392B)
    private val SC_CHAIR_HI = Color(0xFFE74C3C)

    /** 地面层：影院地毯与站台石板垫（画在地面，不挡人）。 */
    fun drawGroundPads(env: TownDrawEnv, scenes: List<TownLifeScene>, t: Float) {
        with(env) {
            if (scenes.any { it.kind == LifeSceneKind.MOVIE }) {
                O(CX, 238f, 46f, 14f, Color(0x2218281C))
                R(1000f, 230f, 60f, 16f, Color(0x55283A56))
                // 地面暖光小地灯（1.1 rad/s 慢呼吸，振幅小）
                listOf(1002f, 1018f, 1042f, 1058f).forEachIndexed { i, gx ->
                    val a = 0.45f + 0.12f * sin(t * 1.1f + i * 0.5f)
                    C(gx, 247f, 1.4f, Color(0xFFFFD86B).copy(alpha = a))
                }
            }
            if (scenes.any { it.kind == LifeSceneKind.TRAVEL }) {
                R(812f, 191f, 48f, 10f, Color(0x668C7B64))
                R(812f, 191f, 48f, 1.4f, Color(0x88B8A88E))
            }
        }
    }

    /** 纵深排序层：银幕架、座椅、站牌、行李箱、大道巴士与主角身后的行李箱小跟班。 */
    fun drawSortedModels(
        env: TownDrawEnv,
        scenes: List<TownLifeScene>,
        t: Float,
        wallMs: Long,
        sessionKind: String,
        sessionStartWallMs: Long,
        moving: Boolean,
        luggageX: Float,
        luggageY: Float,
        add: (Float, () -> Unit) -> Unit
    ) {
        val movie = scenes.firstOrNull { it.kind == LifeSceneKind.MOVIE }
        if (movie != null) {
            val movieProg = if (sessionKind == "MOVIE" && sessionStartWallMs > 0L) {
                ((wallMs - sessionStartWallMs) / 12000f).coerceIn(0f, 1f)
            } else -1f

            // 银幕与支架（底座在 y=226）
            add(226f) {
                with(env) {
                    O(CX, 226f, 38f, 4.2f, Color(0x3318281C))
                    R(997f, 184f, 3.2f, 42f, Color(0xFF5B3A22))
                    R(1059.8f, 184f, 3.2f, 42f, Color(0xFF5B3A22))
                    R(994f, 188f, 72f, 35f, Color(0xFF2B1F3A))
                    R(995.5f, 189.5f, 69f, 32f, Color(0xFF4A3563))
                    // 银幕内动态镜头（用 nativeCanvas clip 限制在银幕画面内）
                    val sx0 = sx(999f); val sy0 = sy(192f)
                    val sw = 62f * s; val sh = 28f * s
                    val nc = ds.drawContext.canvas.nativeCanvas
                    nc.save()
                    nc.clipRect(sx0, sy0, sx0 + sw, sy0 + sh)
                    drawScreenMovie(this, t)
                    nc.restore()
                    // 银幕下沿进度条
                    if (movieProg >= 0f) {
                        R(1001f, 217.5f, 58f, 1.8f, Color(0x44000000))
                        R(1001f, 217.5f, 58f * movieProg, 1.8f, Color(0xFFFFD86B))
                    }
                    // 顶部灯箱招牌 + 慢呼吸暖光灯泡（绝不频闪）
                    R(993f, 178f, 74f, 9f, Color(0xFF241A36))
                    val label = movie.title.take(9)
                    T(label, CX, 184.6f, 5.4f, Color(0xFFFFE7A3), bold = true)
                    for (k in 0..10) {
                        val bx = 996f + k * 6.8f
                        val glow = 0.72f + 0.2f * sin(t * 1.15f + k * 0.42f)
                        C(bx, 177.5f, 1.25f, Color(0xFFFFD86B).copy(alpha = glow))
                    }
                    // 侧边幕布
                    R(995f, 190f, 3.2f, 32f, Color(0xFF8E2C3C))
                    R(1061.8f, 190f, 3.2f, 32f, Color(0xFF8E2C3C))
                }
            }

            // 红座椅三把 + 爆米花桶
            add(244f) {
                with(env) {
                    listOf(1012f, 1030f, 1048f).forEach { x ->
                        O(x, 244f, 6f, 1.8f, Color(0x3318281C))
                        R(x - 4.4f, 229f, 8.8f, 10f, SC_CHAIR)
                        R(x - 4.4f, 229f, 8.8f, 2f, SC_CHAIR_HI)
                        R(x - 4.8f, 238f, 9.6f, 4.2f, Color(0xFF9C2B22))
                        R(x - 5.6f, 235f, 1.8f, 7f, Color(0xFF5B3A22))
                        R(x + 3.8f, 235f, 1.8f, 7f, Color(0xFF5B3A22))
                        R(x - 3.6f, 242f, 1.4f, 2.2f, Color(0xFF3D2818))
                        R(x + 2.2f, 242f, 1.4f, 2.2f, Color(0xFF3D2818))
                    }
                    // 爆米花桶（红白条纹 + 爆米花）
                    val px = 1062f; val py = 246f
                    R(px - 3.5f, py - 8f, 7f, 8f, Color(0xFFE53935))
                    R(px - 2f, py - 8f, 1.3f, 8f, Color.White); R(px + 0.9f, py - 8f, 1.3f, 8f, Color.White)
                    R(px - 3.8f, py - 9f, 7.6f, 1.4f, Color(0xFFFFD86B))
                    C(px - 2f, py - 9.4f, 1.4f, Color(0xFFFFF3C4)); C(px, py - 10f, 1.5f, Color(0xFFFFF3C4)); C(px + 2f, py - 9.4f, 1.4f, Color(0xFFFFF3C4))
                }
            }

            // 放映机（在座椅后方 y=256）
            add(256f) {
                with(env) {
                    val px = 1030f; val py = 256f
                    R(px - 0.8f, py - 4f, 1.6f, 6f, Color(0xFF455A64))
                    R(px - 5f, py - 9f, 10f, 5.5f, Color(0xFF546E7A))
                    R(px - 5f, py - 9f, 10f, 1.2f, Color(0xFF78909C))
                    C(px, py - 9.5f, 2.2f, Color(0xFF37474F))
                    C(px, py - 9.5f, 1.2f, Color(0xFFFFE082))
                    C(px, py - 8f, 1.6f, Color(0xFFFFF3C4))
                }
            }

            // 场景标题标签（深色底浅字，统一规范）
            add(265f) {
                env.tag("🎬 露天影院 · 点我放映", CX, 269f, 5.8f)
            }
        }

        val travel = scenes.firstOrNull { it.kind == LifeSceneKind.TRAVEL }
        if (travel != null) {
            val travelElapsed = if (sessionKind == "TRAVEL" && sessionStartWallMs > 0L) wallMs - sessionStartWallMs else -1L

            // 出发站牌 + 行李箱堆（底座 y=198）
            add(198f) {
                with(env) {
                    val sx0 = 820f; val sy0 = 198f
                    O(sx0, sy0 + 1f, 12f, 2.6f, Color(0x3318281C))
                    R(sx0 - 1.4f, sy0 - 28f, 2.8f, 28f, Color(0xFF6E4526))
                    // 箭头站牌
                    R(808f, 168f, 33f, 12.5f, Color(0xFF2A7F8E))
                    pathTri(841f, 168f, 848f, 174.2f, 841f, 180.5f, Color(0xFF2A7F8E))
                    R(808f, 168f, 33f, 1.4f, Color(0xFFFFFFFF).copy(alpha = 0.3f))
                    T("去旅行出发", 825f, 176.6f, 5.3f, Color.White, bold = true)
                    R(808f, 183f, 33f, 7.5f, Color(0xFFFFF6DC))
                    T(travel.time ?: "今天出发", 824.5f, 188.6f, 4.8f, Color(0xFF5B3A22), bold = true)

                    // 贴贴纸行李箱堆
                    val lx = 837f
                    O(lx + 6f, 198f, 9f, 2.2f, Color(0x3318281C))
                    R(lx, 184f, 13f, 14f, Color(0xFFD99B3E))
                    R(lx, 184f, 13f, 1.6f, Color(0xFFFFE08A))
                    R(lx + 2.8f, 184f, 1.8f, 14f, Color(0xFF7A4B22)); R(lx + 8.4f, 184f, 1.8f, 14f, Color(0xFF7A4B22))
                    C(lx + 6f, 191f, 1.7f, Color(0xFF4CC9F0))
                    R(lx + 3.5f, 181.5f, 6f, 2.5f, Color(0xFF5B3A22))
                    R(lx + 2f, 173f, 9f, 8.5f, Color(0xFFE05A47))
                    R(lx + 2f, 173f, 9f, 1.4f, Color(0xFFFF9B8A))
                    C(lx + 6.5f, 177f, 1.3f, Color(0xFFFFF3C4))

                    // 旅行互动中的飘车票
                    if (travelElapsed in 0..6500L) {
                        for (k in 0..4) {
                            val ph = ((t * 0.45f + k * 0.2f) % 1f)
                            val tx2 = 830f + k * 4f + sin(t * 1.2f + k) * 2f
                            val ty2 = 176f - ph * 28f
                            R(tx2 - 2.4f, ty2 - 1.4f, 4.8f, 2.8f, Color(0xFFFFF6DC).copy(alpha = 1f - ph * 0.8f))
                            line(tx2 - 1f, ty2, tx2 + 1f, ty2, Color(0xFFE05A47).copy(alpha = 1f - ph))
                        }
                    }
                }
            }
            add(210f) { env.tag("🧳 出发站台", 842f, 226f, 5.8f) }

            // 南北大道接驳小巴士（x=796 大道中央，平滑往返行驶）
            val busY = 204f + sin(t * 0.36f) * 40f
            val goingDown = cos(t * 0.36f) >= 0f
            add(busY + 10f) {
                with(env) {
                    val bx = 796f
                    O(bx + 1.5f, busY + 9.5f, 7.5f, 2.6f, Color(0x3D18281C))
                    // 车轮（上下两组，滚动亮纹轻移）
                    val spin = sin(t * 7f) * 0.8f
                    R(bx - 6.2f, busY - 6.5f, 2.2f, 4.6f, Color(0xFF263238))
                    R(bx + 4f, busY - 6.5f, 2.2f, 4.6f, Color(0xFF263238))
                    R(bx - 6.2f, busY + 2f + spin * 0.3f, 2.2f, 4.6f, Color(0xFF263238))
                    R(bx + 4f, busY + 2f + spin * 0.3f, 2.2f, 4.6f, Color(0xFF263238))
                    // 车身
                    R(bx - 5.2f, busY - 11f, 10.4f, 22f, Color(0xFFF4B63F))
                    R(bx - 5.2f, busY - 11f, 10.4f, 2.2f, Color(0xFFFFE08A))
                    R(bx - 5.2f, busY + 8.8f, 10.4f, 2.2f, Color(0xFFD98E2B))
                    // 车顶天窗与侧窗
                    R(bx - 3f, busY - 3.5f, 6f, 7f, Color(0xFFFFF3D1))
                    R(bx - 5.5f, busY - 5f, 1.2f, 3f, Color(0xFF90CAF9)); R(bx + 4.3f, busY - 5f, 1.2f, 3f, Color(0xFF90CAF9))
                    R(bx - 5.5f, busY + 1f, 1.2f, 3f, Color(0xFF90CAF9)); R(bx + 4.3f, busY + 1f, 1.2f, 3f, Color(0xFF90CAF9))
                    // 前后风挡（按行驶方向区分车头车尾）
                    if (goingDown) {
                        R(bx - 3.8f, busY + 6.2f, 7.6f, 2.8f, Color(0xFF64B5F6))
                        C(bx - 3f, busY + 11.2f, 1.1f, Color(0xFFFFF9C4))
                        C(bx + 3f, busY + 11.2f, 1.1f, Color(0xFFFFF9C4))
                    } else {
                        R(bx - 3.8f, busY - 9f, 7.6f, 2.8f, Color(0xFF64B5F6))
                        C(bx - 3f, busY - 11.2f, 1.1f, Color(0xFFFFF9C4))
                        C(bx + 3f, busY - 11.2f, 1.1f, Color(0xFFFFF9C4))
                    }
                    // 车顶小旅行旗
                    R(bx - 0.5f, busY - 15f, 1f, 5f, Color(0xFF6E4526))
                    pathTri(bx, busY - 15f, bx + 4.5f, busY - 13.5f + sin(t * 1.3f) * 0.3f, bx, busY - 12f, Color(0xFFE05A47))
                }
            }

            // 行李箱小跟班：跟随主角身后
            add(luggageY + 1f) {
                drawLuggageFollower(env, luggageX, luggageY, t, moving, travelElapsed in 0..6500L)
            }
        }
    }

    /** 天空/氛围层：放映机柔光束、观影飘星与纸飞机航迹（画在人物与模型之上）。 */
    fun drawSkyEffects(
        env: TownDrawEnv,
        scenes: List<TownLifeScene>,
        t: Float,
        wallMs: Long,
        sessionKind: String,
        sessionStartWallMs: Long
    ) {
        with(env) {
            if (scenes.any { it.kind == LifeSceneKind.MOVIE }) {
                val active = sessionKind == "MOVIE" && sessionStartWallMs > 0L && wallMs - sessionStartWallMs in 0..12000L
                val beamA = (if (active) 0.11f else 0.045f) + 0.018f * sin(t * 1.05f)
                // 放映机镜头 (1030, 248) 投向银幕下沿的柔光锥（低透明度不刺眼）
                pathTri(1030f, 248f, 1001f, 196f, 1059f, 196f, Color(0xFFFFE9A8).copy(alpha = beamA))
                pathTri(1030f, 248f, 1004f, 220f, 1056f, 220f, Color(0xFFFFE9A8).copy(alpha = beamA * 0.65f))

                if (active) {
                    val glyphs = listOf("♪", "★", "♥", "✦", "♪", "★")
                    for (k in 0..5) {
                        val ph = ((t * 0.32f + k * 0.167f) % 1f)
                        val gx = 1002f + k * 11f + sin(t * 0.9f + k) * 3f
                        val gy = 240f - ph * 44f
                        val a = (1f - ph) * 0.95f
                        T(glyphs[k], gx, gy, 7f, listOf(Color(0xFFFFD86B), Color(0xFFFF8A6E), Color(0xFF67E8F9))[k % 3].copy(alpha = a), bold = true)
                    }
                }
            }

            if (scenes.any { it.kind == LifeSceneKind.TRAVEL } && sessionKind == "TRAVEL" && sessionStartWallMs > 0L) {
                val el = wallMs - sessionStartWallMs
                if (el in 0..6500L) {
                    val ph = el / 6500f
                    // 纸飞机从站台后方掠向东北天空
                    fun posAt(p: Float): Pair<Float, Float> = Pair(780f + p * 210f, 188f - sin(p * PI.toFloat()) * 34f - p * 24f)
                    for (k in 8 downTo 1) {
                        val pp = (ph - k * 0.014f).coerceAtLeast(0f)
                        val (tx2, ty2) = posAt(pp)
                        C(tx2, ty2, 1.2f, Color.White.copy(alpha = (1f - k / 9f) * 0.75f))
                    }
                    val (ax, ay) = posAt(ph)
                    pathTri(ax + 5f, ay - 3f, ax - 5f, ay - 6f, ax - 2.5f, ay, Color(0xFFFFFFFF))
                    pathTri(ax + 5f, ay - 3f, ax - 3f, ay + 3f, ax - 2.5f, ay, Color(0xFFD8ECF8))
                    pathTri(ax + 5f, ay - 3f, ax - 2.5f, ay, ax - 4.5f, ay - 1f, Color(0xFF64B5F6))
                }
            }
        }
    }

    private fun drawScreenMovie(env: TownDrawEnv, t: Float) {
        with(env) {
            when ((((t / 5f).toInt() % 3) + 3) % 3) {
                0 -> {
                    // 山景落日镜头
                    R(999f, 192f, 62f, 28f, Color(0xFFF7B27A))
                    R(999f, 192f, 62f, 9f, Color(0xFFEF8E7A))
                    R(999f, 201f, 62f, 8f, Color(0xFFFAD29B))
                    val sunX = 1024f + sin(t * 0.22f) * 7f
                    C(sunX, 205f, 4.6f, Color(0xFFFFE08A))
                    pathTri(998f, 219f, 1012f, 204f, 1028f, 219f, Color(0xFF6D597A))
                    pathTri(1016f, 219f, 1038f, 200f, 1058f, 219f, Color(0xFF5A4B6B))
                    pathTri(1036f, 219f, 1052f, 206f, 1064f, 219f, Color(0xFF6D597A))
                    line(1010f + sin(t) * 1.5f, 198f, 1012f + sin(t) * 1.5f, 197f, Color(0xFF5B3A4A), 0.7f)
                    line(1012f + sin(t) * 1.5f, 197f, 1014f + sin(t) * 1.5f, 198f, Color(0xFF5B3A4A), 0.7f)
                }
                1 -> {
                    // 星空环行星镜头
                    R(999f, 192f, 62f, 28f, Color(0xFF162042))
                    for (k in 0..10) {
                        val stX = 1002f + (k * 17 % 56).toFloat()
                        val stY = 194f + (k * 11 % 23).toFloat()
                        val a = 0.5f + 0.35f * sin(t * 1.1f + k)
                        C(stX, stY, 0.6f, Color.White.copy(alpha = a))
                    }
                    val orbX = 1036f + sin(t * 0.3f) * 2f
                    O(orbX, 205f, 12f, 3.4f, Color(0xFF90CAF9).copy(alpha = 0.55f))
                    C(orbX, 205f, 7.2f, Color(0xFFB39DDB))
                    O(orbX - 2f, 203f, 4f, 3f, Color(0xFFD1C4E9))
                    O(orbX, 205.5f, 13f, 2.2f, Color(0xFFFFE082).copy(alpha = 0.7f))
                }
                else -> {
                    // 海浪帆船镜头
                    R(999f, 192f, 62f, 28f, Color(0xFF9BE2F5))
                    C(1050f, 198f, 3.6f, Color(0xFFFFF59D))
                    R(999f, 207f, 62f, 13f, Color(0xFF3BA7D9))
                    for (k in 0..5) {
                        val wx = 1002f + k * 11f + ((t * 3f) % 11f) * 0.3f
                        val wy = 212f + (k % 2) * 4f + sin(t * 1.4f + k) * 0.8f
                        O(wx, wy, 4.5f, 1.1f, Color(0x99E1F5FE))
                    }
                    val boatY = 208f + sin(t * 1.5f) * 0.9f
                    pathTri(1019f, boatY, 1033f, boatY, 1026f, boatY + 3.5f, Color(0xFF8D5B34))
                    line(1026f, boatY, 1026f, boatY - 10f, Color(0xFF5B3A22), 1f)
                    pathTri(1027f, boatY - 10f, 1027f, boatY - 1f, 1034f, boatY - 1f, Color(0xFFFFFFFF))
                    pathTri(1025f, boatY - 8f, 1025f, boatY - 1f, 1020f, boatY - 1f, Color(0xFFFFF3D6))
                }
            }
        }
    }

    private fun drawLuggageFollower(env: TownDrawEnv, x: Float, y: Float, t: Float, moving: Boolean, celebrating: Boolean) {
        with(env) {
            val hop = if (moving) abs(sin(t * 9f)) * 2f else if (celebrating) abs(sin(t * 5f)) * 2.6f else 0f
            val by = y - hop
            O(x, y + 1.2f, 5.4f, 1.8f, Color(0x44203020))
            // 拉杆
            line(x - 1.6f, by - 10f, x - 2.4f, by - 15.5f, Color(0xFF455A64), 0.9f)
            line(x + 1.6f, by - 10f, x + 0.8f, by - 15.5f, Color(0xFF455A64), 0.9f)
            R(x - 3.2f, by - 16.2f, 4.8f, 1.3f, Color(0xFF263238))
            // 小箱子
            R(x - 5f, by - 10.5f, 10f, 10.5f, Color(0xFFFFB300))
            R(x - 5f, by - 10.5f, 10f, 1.8f, Color(0xFFFFD54F))
            R(x - 2f, by - 10.5f, 1.2f, 10.5f, Color(0xFFE65100))
            R(x + 1.2f, by - 10.5f, 1.2f, 10.5f, Color(0xFFE65100))
            // 贴纸与轮子
            C(x - 0.3f, by - 5f, 1.4f, Color(0xFF4CC9F0))
            R(x - 4f, by + 0.2f, 2f, 1.8f, Color(0xFF263238))
            R(x + 2f, by + 0.2f, 2f, 1.8f, Color(0xFF263238))
            if (celebrating) {
                T("♥", x + 5f, by - 12f - abs(sin(t * 3f)) * 3f, 6f, Color(0xFFFF6B6B), bold = true)
            }
        }
    }
}
