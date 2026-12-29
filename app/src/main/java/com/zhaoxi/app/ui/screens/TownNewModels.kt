package com.zhaoxi.app.ui.screens

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.zhaoxi.app.town.TownMotionPace
import com.zhaoxi.app.town.TownRegions
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** 小镇采集/互动触发的实机特效事件（只在触发时写入，Canvas 按 wallMs 计算进度播放，不逐帧改列表）。 */
data class ActionEffect(
    val kind: String, // pick, mine, pet, wish, water, music, fish, gift, relax, spark
    val tx: Float,
    val ty: Float,
    val startMs: Long,
    val glyph: String,
    val label: String,
    val color: Long
)

/** 4 块新开发区域的地标热区、采集热区与专属立体动画模型。 */
object TownExtraContent {
    val hotspots: List<Hotspot> = listOf(
        // —— 花海风车谷（二境解锁）——
        Hotspot("landmark_ferris", 262f, 392f, 28f, "坐摩天轮看山谷", "Ride the Ferris wheel"),
        Hotspot("landmark_carousel", 104f, 414f, 26f, "骑旋转木马", "Ride the carousel"),
        Hotspot("landmark_music_fountain", 356f, 338f, 24f, "听音乐喷泉许愿", "Musical fountain wish"),
        Hotspot("landmark_flower_stall", 196f, 334f, 22f, "逛花市大棚", "Browse flower market"),
        Hotspot("g_strawberry", 72f, 446f, 15f, "采一篮甜草莓", "Pick strawberries"),
        Hotspot("g_sunflower", 156f, 446f, 15f, "收向日葵花盘", "Harvest sunflowers"),
        Hotspot("g_dew", 394f, 442f, 15f, "采花瓣晨露", "Collect petal dew"),

        // —— 星砂竹林秘境（三境解锁）——
        Hotspot("landmark_swings", 572f, 350f, 26f, "坐竹林旋转飞椅", "Bamboo swing ride"),
        Hotspot("landmark_bamboo_pavilion", 704f, 396f, 24f, "去竹林茶亭品茗", "Tea in bamboo pavilion"),
        Hotspot("g_starore", 520f, 424f, 16f, "凿星砂矿脉", "Mine star-sand ore"),
        Hotspot("g_bamboo", 624f, 448f, 16f, "挖鲜嫩春笋", "Dig spring bamboo shoots"),
        Hotspot("g_herb", 746f, 346f, 15f, "采幽谷灵草", "Gather valley herbs"),

        // —— 樱花湖岸灯道（二境解锁）——
        Hotspot("landmark_sakura_arch_w", 984f, 448f, 15f, "在樱花灯拱下留影", "Photo under sakura arch"),
        Hotspot("landmark_sakura_arch_e", 1104f, 448f, 14f, "挂一盏祈愿灯", "Hang a wish lantern"),
        Hotspot("landmark_lighthouse", 1148f, 452f, 16f, "登湖岸灯塔望远", "Climb the lake lighthouse"),
        Hotspot("g_lotus", 962f, 446f, 13f, "剥湖岸鲜莲蓬", "Pick fresh lotus pods"),

        // —— 云杉温泉幽谷（四境解锁）——
        Hotspot("landmark_hot_spring", 116f, 594f, 28f, "泡云杉温泉解乏", "Soak in spruce hot spring"),
        Hotspot("landmark_spring_lodge", 300f, 566f, 26f, "温泉旅馆喝热茶", "Warm tea at hot spring lodge"),
        Hotspot("landmark_balloon_station", 368f, 652f, 24f, "乘系留热气球升空", "Tethered balloon flight"),
        Hotspot("landmark_ice_rink", 168f, 672f, 28f, "去冰晶场滑冰", "Skate on crystal rink"),
        Hotspot("g_onsen_egg", 58f, 664f, 15f, "捡温泉竹篮蛋", "Collect onsen eggs"),
        Hotspot("g_ginseng", 244f, 622f, 15f, "挖雪参灵根", "Dig snow ginseng"),
        Hotspot("g_ice_crystal", 252f, 686f, 15f, "凿冰晶簇", "Mine ice crystals"),

        // —— 四个区域门口的结界路障互动点（点击看解锁条件/区域导览）——
        Hotspot("gate_garden_valley", 232f, 476f, 22f, "查看花海风车谷结界", "Flower valley gate"),
        Hotspot("gate_star_bamboo", 784f, 392f, 22f, "查看星砂竹林结界", "Star-bamboo gate"),
        Hotspot("gate_lake_lanterns", 1056f, 482f, 20f, "查看樱花灯道结界", "Lantern promenade gate"),
        Hotspot("gate_cloud_spring", 234f, 514f, 22f, "查看温泉幽谷结界", "Hot spring valley gate")
    )
}

private fun lineS(env: TownDrawEnv, x1: Float, y1: Float, x2: Float, y2: Float, c: Color, w: Float = 1.6f) {
    env.ds.drawLine(c, Offset(env.sx(x1), env.sy(y1)), Offset(env.sx(x2), env.sy(y2)), strokeWidth = w * env.s)
}

/** 单段木栅栏（含地面阴影、双横杆与间隔立柱），按 sortY 进入纵深排序。 */
fun drawFenceSegment(env: TownDrawEnv, r: com.zhaoxi.app.ui.screens.MapObstacleSpec) {
    with(env) {
        val darkWood = Color(0xFF6E4526)
        val midWood = Color(0xFF9E6B3E)
        val topWood = Color(0xFFC28E58)
        if (r.w >= r.h) {
            O(r.x + r.w / 2f, r.y + r.h + 1.5f, r.w * 0.5f, 2.4f, Color(0x3318281C))
            R(r.x, r.y - 11f, r.w, 2.2f, midWood)
            R(r.x, r.y - 5.5f, r.w, 2.0f, midWood)
            R(r.x, r.y - 11f, r.w, 0.8f, topWood)
            var px = r.x + 1.5f
            while (px <= r.x + r.w - 1f) {
                R(px - 1.6f, r.y - 14f, 3.2f, 15f, darkWood)
                R(px - 2.2f, r.y - 15.2f, 4.4f, 2f, topWood)
                px += 11f
            }
        } else {
            O(r.x + r.w / 2f + 1f, r.y + r.h, 4.2f, r.h * 0.45f, Color(0x2218281C))
            R(r.x - 3.2f, r.y, 2.2f, r.h, midWood)
            R(r.x + 1.2f, r.y, 2.2f, r.h, midWood)
            var py = r.y + 2f
            while (py <= r.y + r.h - 1f) {
                R(r.x - 3.8f, py - 1.6f, 11.2f, 3.4f, darkWood)
                R(r.x - 2.4f, py - 12f, 7.2f, 12f, midWood)
                R(r.x - 3f, py - 13.6f, 8.4f, 2.4f, topWood)
                py += 11f
            }
        }
    }
}

/** 区域门口牌坊、路障与动态发光结界（锁定时有呼吸光幕与魔法纹路，解锁后光幕消失牌坊亮起）。 */
fun drawRegionGate(env: TownDrawEnv, regionId: String, tier: Int, t: Float) {
    val r = TownRegions.byId(regionId) ?: return
    val unlocked = TownRegions.canEnter(r, tier)
    val c = Color(r.color)
    with(env) {
        val verticalGate = regionId == "star_bamboo" // 东门开在竖向栅栏上
        if (unlocked) {
            // 已解锁：门柱挂花与暖灯，敞开可通行
            if (!verticalGate) {
                R(r.gateX - 24f, r.gateY - 30f, 4.5f, 31f, Color(0xFF7D4E28))
                R(r.gateX + 19.5f, r.gateY - 30f, 4.5f, 31f, Color(0xFF7D4E28))
                R(r.gateX - 28f, r.gateY - 32f, 56f, 5f, Color(0xFFB03A2E))
                R(r.gateX - 30f, r.gateY - 34f, 60f, 2.6f, Color(0xFFFFD86B))
                C(r.gateX - 21f, r.gateY - 20f, 3.6f, Color(0xFFFFC94A))
                C(r.gateX + 21f, r.gateY - 20f, 3.6f, Color(0xFFFFC94A))
            } else {
                R(r.gateX - 2f, r.gateY - 23f, 4.5f, 23f, Color(0xFF7D4E28))
                R(r.gateX - 2f, r.gateY + 0f, 4.5f, 23f, Color(0xFF7D4E28))
                R(r.gateX - 5f, r.gateY - 25f, 10f, 50f, Color(0x33885533))
                C(r.gateX, r.gateY - 14f, 3.4f, Color(0xFFFFC94A))
                C(r.gateX, r.gateY + 14f, 3.4f, Color(0xFFFFC94A))
            }
            pill("✓ ${r.zh}", r.gateX, r.gateY - 37f, 6.2f, Color(0xE61B3A2E), Color(0xFFB8F5C8), bold = true)
        } else {
            // 未解锁：光幕呼吸 + 六芒/菱形魔法阵纹路 + 红白木路障
            val pulse = 0.5f + 0.5f * sin(t * 1.5f)
            val barrierAlpha = 0.22f + 0.16f * pulse
            if (!verticalGate) {
                R(r.gateX - 21f, r.gateY - 27f, 42f, 28f, c.copy(alpha = barrierAlpha))
                R(r.gateX - 21f, r.gateY - 27f, 42f, 1.4f, c.copy(alpha = 0.75f))
                for (k in 0..4) {
                    val xx = r.gateX - 17f + k * 8.5f
                    line(xx, r.gateY - 26f, xx + 3f * sin(t * 2f + k), r.gateY - 1f, Color.White.copy(alpha = 0.28f + 0.2f * pulse), 0.9f)
                }
                C(r.gateX, r.gateY - 13f, 8f + pulse * 1.8f, Color.White.copy(alpha = 0.26f))
                line(r.gateX - 6f, r.gateY - 13f, r.gateX + 6f, r.gateY - 13f, c.copy(alpha = 0.9f), 1.2f)
                line(r.gateX, r.gateY - 19f, r.gateX, r.gateY - 7f, c.copy(alpha = 0.9f), 1.2f)
            } else {
                R(r.gateX - 12f, r.gateY - 20f, 24f, 40f, c.copy(alpha = barrierAlpha))
                R(r.gateX - 12f, r.gateY - 20f, 2f, 40f, c.copy(alpha = 0.8f))
                for (k in 0..3) {
                    val yy = r.gateY - 15f + k * 10f
                    line(r.gateX - 11f, yy, r.gateX + 11f, yy + 4f * sin(t * 3f + k), Color.White.copy(alpha = 0.32f), 1f)
                }
                C(r.gateX, r.gateY, 8f + pulse * 1.5f, Color.White.copy(alpha = 0.26f))
            }
            // 两侧发光结界柱
            if (!verticalGate) {
                for (sx2 in listOf(r.gateX - 22f, r.gateX + 22f)) {
                    R(sx2 - 2.4f, r.gateY - 28f, 4.8f, 29f, Color(0xFF3E2C59))
                    C(sx2, r.gateY - 30f, 3.6f + pulse * 1.2f, c.copy(alpha = 0.85f))
                    C(sx2, r.gateY - 30f, 6.8f, c.copy(alpha = 0.22f))
                }
            } else {
                for (sy2 in listOf(r.gateY - 20f, r.gateY + 20f)) {
                    R(r.gateX - 2.4f, sy2 - 22f, 4.8f, 24f, Color(0xFF3E2C59))
                    C(r.gateX, sy2 - 23f, 3.4f + pulse * 1.2f, c.copy(alpha = 0.85f))
                }
            }
            // 路障架（可碰撞的视觉主体）
            val by = if (verticalGate) r.gateY - 5f else r.gateY - 5f
            val bx = if (verticalGate) r.gateX - 16f else r.gateX - 19f
            R(bx - 1f, by + 5f, 38f, 3f, Color(0x22000000))
            R(bx, by, 38f, 6f, Color(0xFFFFF4DC))
            for (k in 0..4) R(bx + 1.5f + k * 7.4f, by, 3.6f, 6f, Color(0xFFE0453A))
            R(bx + 3f, by + 6f, 3f, 5f, Color(0xFF6E4526)); R(bx + 32f, by + 6f, 3f, 5f, Color(0xFF6E4526))
            pill("🔒 ${r.zh}", r.gateX, r.gateY - 37f, 6.4f, Color(0xEE2A1828), Color(0xFFFFD86B), bold = true)
            tag("需 ${TownRegions.realmTitle(r.minTier)}", r.gateX, r.gateY + 15f, 5.6f)
        }
    }
}

/** 各区域环境绿化与地表装饰（花海/竹影/樱花瓣/雪松石），放在排序层防穿模。 */
fun drawRegionAmbientProps(env: TownDrawEnv, t: Float) {
    with(env) {
        // 花海风车谷：成片花毯（多色花点随风轻摆）与粉蝶
        val flowerCols = listOf(Color(0xFFFF5D8F), Color(0xFFFFD166), Color(0xFFB892FF), Color(0xFFFFFFFF), Color(0xFFFF8C42))
        val patches = listOf(
            40f to 318f, 64f to 316f, 112f to 318f, 150f to 316f, 236f to 316f, 292f to 318f,
            40f to 386f, 182f to 386f, 312f to 380f, 424f to 350f, 412f to 376f, 168f to 410f, 312f to 456f
        )
        patches.forEachIndexed { i, (px, py) ->
            R(px - 11f, py - 4f, 22f, 9f, Color(0x332D8A4E))
            for (k in 0..5) {
                val fx = px - 8f + (k % 3) * 7.5f + sin(t * TownMotionPace.GENTLE_SWAY_RAD_PER_SEC + i * 0.3f + k) * 0.55f
                val fy = py - 2f + (k / 3) * 4.5f
                C(fx, fy, 1.9f, flowerCols[(i + k) % flowerCols.size])
                C(fx - 0.4f, fy - 0.4f, 0.7f, Color(0xFFFFF3B0))
            }
        }

        // 星砂竹林秘境：随风摇曳的翠竹丛与漂浮萤光孢子
        val bamboos = listOf(
            502f to 310f, 512f to 316f, 540f to 296f, 590f to 296f, 650f to 298f, 700f to 300f, 756f to 302f, 768f to 322f,
            502f to 356f, 508f to 388f, 766f to 440f, 748f to 464f, 674f to 462f, 590f to 432f
        )
        bamboos.forEachIndexed { i, (bx, by) ->
            val sway = sin(t * 1.5f + i) * 1.6f
            O(bx, by + 1f, 6f, 2f, Color(0x33122E1E))
            for (sIdx in 0..2) {
                val ox = (sIdx - 1) * 3.2f
                val h = 26f + (sIdx % 2) * 7f
                R(bx + ox - 1f + sway * 0.4f, by - h, 2.1f, h, Color(0xFF3F8E4D))
                R(bx + ox - 1f + sway * 0.4f, by - h * 0.55f, 2.2f, 0.9f, Color(0xFF9AD17B))
                R(bx + ox - 1f + sway * 0.4f, by - h * 0.82f, 2.2f, 0.9f, Color(0xFF9AD17B))
                O(bx + ox - 3.4f + sway, by - h + 3f, 3.4f, 1.5f, Color(0xFF6CC46E))
                O(bx + ox + 3f + sway, by - h + 6f, 3.4f, 1.5f, Color(0xFF58B45C))
            }
        }
        for (k in 0..15) {
            val fx = 500f + ((k * 53f + t * 6f) % 275f)
            val fy = 292f + ((k * 37f + sin(t * 0.7f + k) * 14f) % 175f)
            C(fx, fy, 1.5f, Color(0xFFB8FF6E).copy(alpha = 0.45f + 0.4f * abs(sin(t * 1.1f + k * 0.7f))))
        }

        // 樱花湖岸灯道：石灯笼小桩（岸边点缀，避开南门 x 1036..1076）
        listOf(952f, 1018f, 1094f, 1166f).forEachIndexed { i, lx ->
            val ly = 436f
            R(lx - 2.2f, ly - 10f, 4.4f, 10f, Color(0xFF8A8F99))
            R(lx - 4f, ly - 14f, 8f, 4.5f, Color(0xFFFFF0B8).copy(alpha = 0.86f + 0.08f * sin(t * 1.2f + i * 0.6f)))
            pathTri(lx - 6f, ly - 14f, lx + 6f, ly - 14f, lx, ly - 18f, Color(0xFF6D737D))
        }
        // 飘落樱花瓣
        for (k in 0..11) {
            val px = 950f + ((k * 31f + t * 9f) % 224f)
            val py = 424f + ((k * 17f + t * 11f) % 62f)
            O(px, py, 1.8f, 1.2f, Color(0xFFFFC2D4).copy(alpha = 0.88f))
        }

        // 云杉温泉幽谷：雪堆、小云杉与暖色地灯
        val snowPiles = listOf(46f to 536f, 180f to 530f, 390f to 530f, 430f to 610f, 48f to 622f, 326f to 702f, 430f to 704f, 90f to 712f)
        snowPiles.forEach { (sx2, sy2) ->
            O(sx2, sy2, 10f, 3.8f, Color(0xFFE8F4FF))
            O(sx2 - 2f, sy2 - 1.4f, 6.5f, 2.4f, Color.White)
        }
        listOf(58f to 548f, 418f to 556f, 48f to 704f, 418f to 686f).forEach { (tx, ty) ->
            R(tx - 2f, ty - 4f, 4f, 7f, Color(0xFF5D3A1E))
            pathTri(tx - 10f, ty - 3f, tx + 10f, ty - 3f, tx, ty - 20f, Color(0xFF2D6A4F))
            pathTri(tx - 8f, ty - 11f, tx + 8f, ty - 11f, tx, ty - 25f, Color(0xFF40916C))
            pathTri(tx - 7f, ty - 12f, tx + 7f, ty - 12f, tx, ty - 24f, Color(0xFFE8F4FF))
        }
    }
}

/** 区域地标立体模型（全部带持续动画：转轮旋转、座舱竖直公转、木马起伏、水花节拍、蒸汽上升、光束扫湖等）。 */
fun drawNewLandmark(env: TownDrawEnv, id: String, t: Float, px: Float, py: Float, playerInScene: Boolean) {
    with(env) {
        when (id) {
            "landmark_ferris" -> {
                val cx = 262f; val hubY = 350f; val R0 = 34f
                O(cx, 394f, 26f, 4.5f, Color(0x4018281C))
                // A 字支架
                line(cx - 19f, 391f, cx, hubY, Color(0xFF7B4B27), 3.4f)
                line(cx + 19f, 391f, cx, hubY, Color(0xFF7B4B27), 3.4f)
                line(cx - 14f, 378f, cx + 14f, 378f, Color(0xFF9C6236), 2.4f)
                // 大转轮（双圈 + 8 根轮辐持续旋转）
                val rot = t * TownMotionPace.FERRIS_RAD_PER_SEC
                ds.drawCircle(Color(0xFFFFF3D6), R0 * s, Offset(sx(cx), sy(hubY)), style = Stroke(2.6f * s))
                ds.drawCircle(Color(0xFFFFB84D), (R0 - 3f) * s, Offset(sx(cx), sy(hubY)), style = Stroke(1.2f * s))
                val gondolaCols = listOf(0xFFFF5D73, 0xFF4CC9F0, 0xFFFFC93C, 0xFF7BD66F, 0xFFB892FF, 0xFFFF8C42, 0xFF5CE1E6, 0xFFF472B6)
                for (k in 0 until 8) {
                    val a = rot + k * (6.2831855f / 8f)
                    val rx = cx + cos(a) * R0; val ry = hubY + sin(a) * R0
                    line(cx, hubY, rx, ry, Color(0xFFF4E2C6), 1.3f)
                    // 座舱保持竖直悬挂（只平移不翻转）
                    val sway = sin(t * TownMotionPace.CABIN_SWAY_RAD_PER_SEC + k * 0.5f) * 0.75f
                    line(rx, ry, rx + sway * 0.4f, ry + 4f, Color(0xFF4A3A2A), 1.1f)
                    val col = Color(gondolaCols[k])
                    R(rx - 4.2f + sway * 0.4f, ry + 3.5f, 8.4f, 6.8f, col)
                    R(rx - 4.2f + sway * 0.4f, ry + 3.5f, 8.4f, 2f, col.copy(alpha = 0.7f))
                    R(rx - 2.4f + sway * 0.4f, ry + 5.8f, 4.8f, 2.8f, Color(0xFFFFF4D6).copy(alpha = 0.9f))
                }
                C(cx, hubY, 4.6f, Color(0xFFFFD86B))
                C(cx, hubY, 2.2f, Color(0xFFE0453A))
                tag("花海摩天轮", cx, 408f)
            }

            "landmark_carousel" -> {
                val cx = 104f; val baseY = 414f
                O(cx, baseY + 1f, 23f, 5f, Color(0x4018281C))
                O(cx, baseY, 21f, 5.4f, Color(0xFFC9A24B))
                O(cx, baseY - 1.4f, 19f, 4.4f, Color(0xFFF6E4BA))
                // 中心柱与条纹顶棚
                R(cx - 2f, baseY - 28f, 4f, 27f, Color(0xFFFFD166))
                val rot = t * TownMotionPace.CAROUSEL_RAD_PER_SEC
                val horseCols = listOf(Color(0xFFFFFFFF), Color(0xFFFFD6E0), Color(0xFFD8F3DC), Color(0xFFEDE4FF))
                // 后排木马先画
                val horses = (0 until 8).map { k ->
                    val a = rot + k * (6.2831855f / 8f)
                    val hx = cx + cos(a) * 14f
                    val depth = sin(a) // 前后深度
                    Triple(hx, depth, k)
                }.sortedBy { it.second }
                // 顶棚圆锥（分色扇面）
                for (k in 0 until 10) {
                    val a1 = (k * 0.6283f) + rot
                    val xTop = cx + cos(a1) * 8f; val xBot = cx + cos(a1) * 22f
                    if (sin(a1) > -0.3f) {
                        line(xTop, baseY - 32f, xBot, baseY - 25f, if (k % 2 == 0) Color(0xFFE0453A) else Color(0xFFFFF3D6), 4.5f)
                    }
                }
                O(cx, baseY - 25f, 22f, 4f, Color(0xFFE0453A))
                O(cx, baseY - 26f, 21f, 3f, Color(0xFFFFD86B))
                for (k in 0..9) C(cx - 19f + k * 4.2f, baseY - 24.5f + sin(k * 0.6f) * 0.4f, 1.3f, if (k % 2 == 0) Color(0xFFFFD86B) else Color(0xFFFF7A8A))
                horses.forEach { (hx, depth, k) ->
                    val bob = sin(t * TownMotionPace.CAROUSEL_BOB_RAD_PER_SEC + k * 1.1f) * 1.8f
                    val hy = baseY - 7f + depth * 3.5f + bob
                    line(hx, baseY - 25f, hx, hy + 2f, Color(0xFFD4AF37), 1.1f)
                    val hc = horseCols[k % 4]
                    O(hx, hy, 5.2f, 2.6f, hc)
                    R(hx + 3f, hy - 4.6f, 3f, 4.5f, hc)
                    C(hx + 5f, hy - 4.8f, 1.8f, hc)
                    R(hx - 3.4f, hy + 1.8f, 1.3f, 3.2f, Color(0xFF6B4226)); R(hx + 2f, hy + 1.8f, 1.3f, 3.2f, Color(0xFF6B4226))
                    R(hx - 2f, hy - 2.8f, 3f, 1.8f, Color(0xFFE0453A))
                }
                tag("旋转木马", cx, baseY + 11f)
            }

            "landmark_music_fountain" -> {
                val cx = 356f; val cy = 338f
                O(cx, cy + 4f, 22f, 6f, Color(0xFF9AA5B1))
                O(cx, cy + 2.5f, 19f, 5f, Color(0xFF64D2FF))
                O(cx, cy + 1.5f, 12f, 3f, Color(0xFF9EE6FF))
                // 8 道随节拍起伏的喷泉弧线 + 彩虹水雾
                val cols = listOf(0xFFFF5D73, 0xFFFFC93C, 0xFF7BD66F, 0xFF4CC9F0, 0xFFB892FF, 0xFFFF8C42, 0xFFF472B6, 0xFFFFFFFF)
                for (k in 0 until 8) {
                    val a = k * 0.7854f
                    val h = 14f + 8f * (0.5f + 0.5f * sin(t * TownMotionPace.FOUNTAIN_RAD_PER_SEC + k * 0.7f))
                    val x0 = cx + cos(a) * 11f; val y0 = cy + 1.5f + sin(a) * 2.8f
                    val steps = 6
                    var lx = x0; var ly = y0
                    for (st in 1..steps) {
                        val u = st / steps.toFloat()
                        val nx = x0 + (cx - x0) * u * 0.82f
                        val ny = y0 - sin(u * 3.14159f) * h
                        line(lx, ly, nx, ny, Color(0xD9D8F6FF), 1.5f)
                        lx = nx; ly = ny
                    }
                    C(cx + cos(a) * 7f, cy - 4f - h * 0.55f, 1.3f, Color(cols[k]).copy(alpha = 0.75f))
                }
                R(cx - 1.6f, cy - 8f, 3.2f, 10f, Color(0xFFE9EEF2))
                C(cx, cy - 10f, 3.4f, Color(0xFFB8F0FF).copy(alpha = 0.62f + 0.18f * sin(t * 1.2f)))
                tag("音乐喷泉", cx, cy + 15f)
            }

            "landmark_flower_stall" -> {
                val cx = 196f; val by = 334f
                O(cx, by + 2f, 20f, 4f, Color(0x3318281C))
                // 木台与四根支杆
                R(cx - 17f, by - 10f, 34f, 10f, Color(0xFF9C6B3C))
                R(cx - 16f, by - 12f, 32f, 3f, Color(0xFFD9A45B))
                R(cx - 18f, by - 28f, 2f, 18f, Color(0xFF6E4526)); R(cx + 16f, by - 28f, 2f, 18f, Color(0xFF6E4526))
                // 条纹遮阳布棚（布边随微风起伏）
                for (k in 0 until 8) {
                    val sway = sin(t * TownMotionPace.GENTLE_SWAY_RAD_PER_SEC + k * 0.4f) * 0.7f
                    R(cx - 21f + k * 5.25f, by - 31f, 5.25f, 6f, if (k % 2 == 0) Color(0xFFFF8A6E) else Color(0xFFFFF4E0))
                    C(cx - 18.4f + k * 5.25f, by - 25f + sway, 2.6f, if (k % 2 == 0) Color(0xFFFF8A6E) else Color(0xFFFFF4E0))
                }
                pathTri(cx - 21f, by - 31f, cx + 21f, by - 31f, cx, by - 38f, Color(0xFFFFB59E))
                // 花桶里缤纷鲜花轻轻摇摆
                val flowerC = listOf(Color(0xFFFF4D6D), Color(0xFFFFD166), Color(0xFFB892FF), Color(0xFF4CC9F0), Color(0xFFFF8C42))
                for (k in 0..7) {
                    val fx = cx - 14f + k * 4f
                    val sway = sin(t * TownMotionPace.GENTLE_SWAY_RAD_PER_SEC + k * 0.6f) * 0.65f
                    R(fx - 1.8f, by - 15f, 3.6f, 5f, Color(0xFF5C8D89))
                    line(fx, by - 14f, fx + sway, by - 18.5f, Color(0xFF3F8E4D), 1.1f)
                    C(fx + sway, by - 19.5f, 2.5f, flowerC[k % 5])
                    C(fx + sway, by - 19.5f, 1f, Color(0xFFFFF3B0))
                }
                tag("花市大棚", cx, by + 12f)
            }

            "landmark_swings" -> {
                val cx = 572f; val topY = 332f; val baseY = 350f
                O(cx, baseY + 2f, 20f, 4.5f, Color(0x3318281C))
                O(cx, baseY, 15f, 3.8f, Color(0xFF3E8E6E))
                R(cx - 2f, topY, 4f, baseY - topY, Color(0xFFD4AF37))
                val rot = t * TownMotionPace.SWING_RIDE_RAD_PER_SEC
                // 顶棚旋转条纹
                for (k in 0 until 8) {
                    val a = rot + k * 0.7854f
                    if (sin(a) > -0.4f) {
                        pathTri(cx - 4f, topY - 12f, cx + 4f, topY - 12f, cx + cos(a) * 20f, topY - 3f + sin(a) * 4f, if (k % 2 == 0) Color(0xFF2EC4B6) else Color(0xFFFFF4D6))
                    }
                }
                O(cx, topY - 3f, 20f, 4.2f, Color(0xFFFF6B6B))
                O(cx, topY - 5f, 18f, 3.2f, Color(0xFF2EC4B6))
                C(cx, topY - 13f, 2.6f, Color(0xFFFFD86B))
                // 旋转外抛的吊椅（离心力使吊椅向外甩）
                // 修复：按深度排序绘制后仍须用原始座位号 k 计算吊绳顶锚点与座椅颜色，否则前后两椅互换时瞬间跳位变色
                val seats = (0 until 8).map { k ->
                    val a = rot + k * 0.7854f
                    val hangR = 23f
                    val sx2 = cx + cos(a) * hangR
                    val sy2 = topY - 1f + sin(a) * 5.5f + 17f
                    listOf(sx2, sin(a), sy2, k.toFloat())
                }.sortedBy { it[1] }
                seats.forEach { s ->
                    val sx2 = s[0]; val depth = s[1]; val sy2 = s[2]; val k = s[3].toInt()
                    val topAnchorX = cx + cos(rot + k * 0.7854f) * 17f
                    val topAnchorY = topY - 2f + sin(rot + k * 0.7854f) * 4f
                    line(topAnchorX, topAnchorY, sx2, sy2 - 2f, Color(0xFFE8E8E8), 1f)
                    val sc = listOf(Color(0xFFFF5D73), Color(0xFFFFD166), Color(0xFF4CC9F0), Color(0xFFB892FF))[k % 4]
                    R(sx2 - 2.8f, sy2 - 2.5f, 5.6f, 4.2f, sc)
                }
                tag("星竹飞椅", cx, baseY + 12f)
            }

            "landmark_bamboo_pavilion" -> {
                val cx = 704f; val by = 396f
                O(cx, by + 2f, 21f, 4.5f, Color(0x3318281C))
                // 六角竹台与竹柱
                R(cx - 17f, by - 5f, 34f, 6f, Color(0xFFC9B37E))
                R(cx - 14f, by - 25f, 2.6f, 21f, Color(0xFF7A9E4E)); R(cx + 11.4f, by - 25f, 2.6f, 21f, Color(0xFF7A9E4E))
                R(cx - 1.2f, by - 26f, 2.4f, 22f, Color(0xFF8BB35B))
                // 竹编攒尖顶
                pathTri(cx - 25f, by - 24f, cx + 25f, by - 24f, cx, by - 43f, Color(0xFF3F704D))
                pathTri(cx - 18f, by - 26f, cx + 18f, by - 26f, cx, by - 42f, Color(0xFF5B9E68))
                R(cx - 26f, by - 25.5f, 52f, 2.4f, Color(0xFF2E5238))
                C(cx, by - 43f, 2.4f, Color(0xFFFFD166))
                // 悬挂红灯笼轻晃
                val sway = sin(t * TownMotionPace.LANTERN_SWAY_RAD_PER_SEC) * 1.4f
                line(cx - 14f, by - 24f, cx - 14f + sway, by - 18f, Color(0xFF332211), 0.9f)
                O(cx - 14f + sway, by - 15.5f, 3.2f, 3.8f, Color(0xFFE8483F))
                C(cx - 14f + sway, by - 15.5f, 5.6f, Color(0xFFFFB74D).copy(alpha = 0.18f))
                // 石桌茶烟袅袅
                O(cx, by - 4f, 5.5f, 2.4f, Color(0xFFB8B2A6))
                for (k in 0..3) {
                    val ph = ((t * 0.55f + k * 0.25f) % 1f)
                    C(cx + sin(ph * 6f + k) * 2.4f, by - 7f - ph * 14f, 1.6f + ph * 2.4f, Color.White.copy(alpha = 0.45f * (1f - ph)))
                }
                tag("竹林茶亭", cx, by + 11f)
            }

            "landmark_sakura_arch_w", "landmark_sakura_arch_e" -> {
                val cx = if (id.endsWith("_w")) 984f else 1104f
                val by = 448f
                val sway = sin(t * TownMotionPace.LANTERN_SWAY_RAD_PER_SEC + if (id.endsWith("_w")) 0f else 1.5f)
                // 两根粉木拱门立柱
                R(cx - 14f, by - 22f, 3.4f, 22f, Color(0xFFE57373))
                R(cx + 10.6f, by - 22f, 3.4f, 22f, Color(0xFFE57373))
                R(cx - 17f, by - 23f, 34f, 3.4f, Color(0xFFB94A5A))
                // 拱顶粉白樱花团簇（微晃）
                for (k in 0 until 9) {
                    val u = k / 8f
                    val ax = cx - 17f + u * 34f + sway * 0.5f
                    val ay = by - 25f - sin(u * 3.14159f) * 9f + sin(t * TownMotionPace.GENTLE_SWAY_RAD_PER_SEC + k * 0.5f) * 0.4f
                    C(ax, ay, 4.6f, if (k % 2 == 0) Color(0xFFFFB7C5) else Color(0xFFFFE3EB))
                    C(ax - 1f, ay - 1f, 2f, Color(0xFFFFF0F4))
                }
                // 悬挂和风纸灯笼（暖光呼吸）
                listOf(-9f, 0f, 9f).forEachIndexed { i, ox ->
                    val ph = sin(t * 1.05f + i * 0.4f) * 0.9f
                    line(cx + ox, by - 22f, cx + ox + ph, by - 16f, Color(0xFF5D4037), 0.8f)
                    O(cx + ox + ph, by - 12.5f, 3f, 4f, if (i == 1) Color(0xFFFF5D73) else Color(0xFFFFD166))
                    C(cx + ox + ph, by - 12.5f, 6f, Color(0xFFFFD166).copy(alpha = 0.16f))
                }
                tag(if (id.endsWith("_w")) "樱花灯拱" else "祈愿灯廊", cx, by + 10f)
            }

            "landmark_lighthouse" -> {
                val cx = 1148f; val baseY = 452f; val topY = baseY - 42f
                // 旋转光束扫过湖面与灯道（双层半透明梯形光束）
                val beamA = t * 0.75f
                val dirX = cos(beamA)
                val dirY = sin(beamA) * 0.42f - 0.12f
                for (layer in 0..1) {
                    val reach = if (layer == 0) 68f else -54f
                    val ex = cx + dirX * reach
                    val ey = topY + 3f + dirY * reach
                    val px1 = ex - dirY * 11f; val py1 = ey + abs(dirX) * 11f
                    val px2 = ex + dirY * 11f; val py2 = ey - abs(dirX) * 11f
                    pathTri(cx, topY + 3f, px1, py1, px2, py2, Color(0xFFFFF59D).copy(alpha = if (layer == 0) 0.24f else 0.14f))
                }
                O(cx, baseY + 2f, 13f, 3.8f, Color(0x3318281C))
                R(cx - 11f, baseY - 5f, 22f, 5f, Color(0xFF78909C))
                // 红白条纹塔身（三段收窄）
                R(cx - 8.5f, baseY - 15f, 17f, 10f, Color(0xFFF5F5F5))
                R(cx - 7.5f, baseY - 25f, 15f, 10f, Color(0xFFE53935))
                R(cx - 6.5f, baseY - 35f, 13f, 10f, Color(0xFFF5F5F5))
                R(cx - 6.5f, baseY - 35f, 3f, 30f, Color(0x15000000))
                // 灯室发光玻璃与穹顶
                R(cx - 6f, topY, 12f, 8f, Color(0xFFFFEE58))
                C(cx, topY + 4f, 6f, Color(0xFFFFF59D).copy(alpha = 0.55f + 0.18f * sin(t * 1.2f)))
                pathTri(cx - 8.5f, topY, cx + 8.5f, topY, cx, topY - 9f, Color(0xFFC62828))
                C(cx, topY - 9.5f, 1.6f, Color(0xFFFFD166))
                tag("湖岸灯塔", cx, baseY + 11f)
            }

            "landmark_hot_spring" -> {
                val cx = 116f; val cy = 594f
                O(cx, cy + 4f, 35f, 12f, Color(0x3318281C))
                // 青石温泉池沿
                O(cx, cy + 2f, 33f, 12.5f, Color(0xFF7F8C8D))
                for (k in 0..11) {
                    val a = k * 0.5236f
                    O(cx + cos(a) * 30f, cy + 1.5f + sin(a) * 10.5f, 5.4f, 3.4f, if (k % 2 == 0) Color(0xFF95A5A6) else Color(0xFFB2BEC3))
                }
                O(cx, cy + 1.5f, 26f, 9f, Color(0xFF4DD0E1))
                O(cx - 4f, cy, 17f, 5.5f, Color(0xFF80DEEA))
                // 水面气泡与水波纹
                for (k in 0..5) {
                    val ph = ((t * 0.8f + k * 0.17f) % 1f)
                    O(cx - 14f + k * 5.5f, cy + 2f - ph * 5f, 2.2f * (1f - ph) + 0.6f, 1.2f, Color.White.copy(alpha = 0.6f * (1f - ph)))
                }
                // 循环上升的白色蒸汽团
                for (k in 0..7) {
                    val ph = ((t * 0.32f + k * 0.125f) % 1f)
                    val sx2 = cx - 20f + (k * 7f) + sin(ph * 5f + k) * 4f
                    val sy2 = cy - 2f - ph * 38f
                    val r0 = 3.5f + ph * 6.5f
                    C(sx2, sy2, r0, Color.White.copy(alpha = 0.34f * (1f - ph)))
                }
                // 竹篱笆小屏风与毛巾木桶
                R(cx - 38f, cy - 16f, 2f, 18f, Color(0xFFA1887F)); R(cx + 36f, cy - 16f, 2f, 18f, Color(0xFFA1887F))
                R(cx - 42f, cy - 13f, 7f, 6f, Color(0xFFBCAAA4))
                O(cx + 31f, cy + 5f, 3.6f, 2.6f, Color(0xFFD7CCC8))
                tag("云杉温泉", cx, cy + 20f)
            }

            "landmark_spring_lodge" -> {
                val cx = 300f; val baseY = 568f
                // 烟囱袅袅炊烟（循环上升扩散）
                for (k in 0..5) {
                    val ph = ((t * 0.28f + k * 0.2f) % 1f)
                    C(cx + 16f + ph * 14f + sin(ph * 6f + k) * 2f, baseY - 46f - ph * 26f, 2.6f + ph * 5f, Color.White.copy(alpha = 0.5f * (1f - ph)))
                }
                house(
                    cx = cx, baseY = baseY, w = 50f, h = 38f,
                    roof = Color(0xFF8D4C32), wall = Color(0xFFF0DDB8),
                    signZh = "温泉旅馆", signEn = "Onsen Lodge",
                    lit = true, accent = Color(0xFFFFB74D), doorLit = true, glow = true
                )
                // 厚雪盖顶
                R(cx - 27f, baseY - 11f, 54f, 3.4f, Color.White.copy(alpha = 0.92f))
                R(cx - 20f, baseY - 16f, 40f, 3f, Color(0xFFE8F4FF))
                // 门口红灯笼暖光
                O(cx - 14f, baseY - 12f, 2.4f, 3.2f, Color(0xFFFF7043))
                O(cx + 14f, baseY - 12f, 2.4f, 3.2f, Color(0xFFFF7043))
            }

            "landmark_balloon_station" -> {
                val cx = 368f; val baseY = 656f
                val lift = sin(t * 0.9f) * 9f
                val by = baseY - 36f + lift // 热气球整体缓慢升降
                O(cx, baseY + 2f, 16f, 4f, Color(0x3318281C))
                R(cx - 12f, baseY - 5f, 24f, 5f, Color(0xFF8D6E63))
                // 燃烧器喷火动画
                val flameH = 6f + 3f * abs(sin(t * TownMotionPace.FLAME_BREATH_RAD_PER_SEC))
                pathTri(cx - 3f, by + 21f, cx + 3f, by + 21f, cx, by + 21f + flameH, Color(0xFFFF9800))
                C(cx, by + 21f + flameH * 0.6f, 2f, Color(0xFFFFEE58))
                // 吊篮与拉绳
                line(cx - 6f, by + 18f, cx - 4f, by + 25f, Color(0xFF5D4037), 1f)
                line(cx + 6f, by + 18f, cx + 4f, by + 25f, Color(0xFF5D4037), 1f)
                R(cx - 5.5f, by + 24f, 11f, 8f, Color(0xFF9C6236))
                R(cx - 5.5f, by + 24f, 11f, 2f, Color(0xFFD4A373))
                // 彩色竖条球皮（多条椭圆叠加出条纹体积）
                val cols = listOf(Color(0xFFE53935), Color(0xFFFFF3E0), Color(0xFF1E88E5), Color(0xFFFFB300), Color(0xFF43A047))
                O(cx, by, 15f, 19f, cols[0])
                O(cx - 6f, by, 7f, 18f, cols[1]); O(cx + 6f, by, 7f, 18f, cols[2])
                O(cx, by, 5f, 18.5f, cols[3])
                O(cx - 4f, by - 7f, 2.4f, 5f, Color.White.copy(alpha = 0.45f))
                // 系留缆绳连到地面塔架（随升降伸缩）
                line(cx - 9f, by + 14f, cx - 9f, baseY - 4f, Color(0x66FFFFFF), 0.9f)
                line(cx + 9f, by + 14f, cx + 9f, baseY - 4f, Color(0x66FFFFFF), 0.9f)
                tag("热气球塔", cx, baseY + 11f)
            }

            "landmark_ice_rink" -> {
                val cx = 168f; val cy = 670f
                O(cx, cy + 2f, 46f, 22f, Color(0xFFB0BEC5))
                O(cx, cy + 1f, 43f, 19.5f, Color(0xFFD6F5FF))
                O(cx - 10f, cy - 3f, 24f, 8f, Color(0xFFFFFFFF).copy(alpha = 0.42f))
                // 冰面刮痕弧线
                for (k in 0..3) {
                    val a0 = t * 0.2f + k * 1.5f
                    line(cx + cos(a0) * 24f, cy + sin(a0) * 10f, cx + cos(a0 + 0.5f) * 28f, cy + sin(a0 + 0.5f) * 12f, Color.White.copy(alpha = 0.7f), 1f)
                }
                // 两个绕椭圆持续滑行的滑冰小人
                for (k in 0..1) {
                    val a = t * (if (k == 0) TownMotionPace.SKATE_ANGULAR_SPEED_1 else -TownMotionPace.SKATE_ANGULAR_SPEED_2) + k * 2.4f
                    val sx2 = cx + cos(a) * 30f
                    val sy2 = cy + sin(a) * 13f
                    val dir = if (k == 0) 1 else -1
                    chibi(sx2, sy2, dir, false, t, k * 3f, if (k == 0) Color(0xFFFF5D8F) else Color(0xFF4CC9F0), Color(0xFF2C3E55), Color(0xFFF5CDA6), Color(0xFF3E2723))
                }
                tag("冰晶溜冰场", cx, cy + 25f)
            }
        }
    }
}

/** 新区域采集物模型（即使没有热点交互，看起来也是田里/山里真实长着的东西）。 */
fun drawNewGatherModel(env: TownDrawEnv, id: String, t: Float) {
    with(env) {
        when (id) {
            "g_strawberry" -> {
                for (r in 0..1) {
                    val y = 442f + r * 6f
                    R(60f, y - 2f, 24f, 5f, Color(0xFF6D4C41))
                    for (k in 0..3) {
                        val x = 63f + k * 6f + sin(t * 2f + k + r) * 0.4f
                        O(x, y - 2f, 3f, 2.4f, Color(0xFF43A047))
                        C(x - 1f, y - 1f, 1.5f, Color(0xFFE53935)); C(x + 1.6f, y - 0.6f, 1.3f, Color(0xFFD32F2F))
                        C(x - 1.3f, y - 1.4f, 0.4f, Color.White)
                    }
                }
            }
            "g_sunflower" -> {
                for (k in 0..5) {
                    val x = 144f + (k % 3) * 11f
                    val y = 442f + (k / 3) * 7f
                    val sway = sin(t * TownMotionPace.GENTLE_SWAY_RAD_PER_SEC + k * 0.5f) * 0.9f
                    line(x, y, x + sway, y - 13f, Color(0xFF43A047), 1.6f)
                    C(x + sway, y - 14f, 4f, Color(0xFFFFCA28))
                    C(x + sway, y - 14f, 2.1f, Color(0xFF5D4037))
                }
            }
            "g_dew" -> {
                for (k in 0..6) {
                    val x = 384f + (k % 4) * 6.5f
                    val y = 438f + (k / 4) * 6f
                    C(x, y, 3.2f, listOf(Color(0xFFF48FB1), Color(0xFFCE93D8), Color(0xFFFFF59D))[k % 3])
                    C(x, y, 1.1f, Color(0xFFFFE082))
                }
                for (k in 0..2) {
                    val ph = ((t * 0.6f + k * 0.33f) % 1f)
                    C(388f + k * 6f, 434f - ph * 10f, 1.3f, Color(0xB3E1F5FF).copy(alpha = 0.8f * (1f - ph)))
                }
            }
            "g_starore" -> {
                O(520f, 426f, 13f, 5f, Color(0xFF546E7A))
                R(509f, 416f, 22f, 10f, Color(0xFF607D8B))
                // 紫色星砂晶簇闪点
                pathTri(512f, 417f, 517f, 401f, 521f, 417f, Color(0xFF9575CD))
                pathTri(518f, 417f, 524f, 404f, 529f, 417f, Color(0xFF7E57C2))
                pathTri(523f, 417f, 528f, 408f, 532f, 418f, Color(0xFFB39DDB))
                for (k in 0..3) {
                    val tw = 0.6f + 0.3f * sin(t * 1.4f + k * 0.8f)
                    C(515f + k * 4f, 409f + (k % 2) * 4f, 1.3f * tw + 0.4f, Color(0xFFFFF9C4).copy(alpha = tw))
                }
            }
            "g_bamboo" -> {
                for (k in 0..4) {
                    val x = 614f + k * 5f
                    val y = 450f + (k % 2) * 3f
                    val sway = sin(t * TownMotionPace.GENTLE_SWAY_RAD_PER_SEC + k * 0.5f) * 0.5f
                    pathTri(x - 3f, y, x + 3f, y, x + sway, y - 14f, Color(0xFF8D6E63))
                    line(x - 2f, y - 5f, x + 2f, y - 5f, Color(0xFFD7CCC8), 1f)
                    line(x - 1.2f, y - 9f, x + 1.2f, y - 9f, Color(0xFFD7CCC8), 1f)
                }
            }
            "g_herb" -> {
                for (k in 0..5) {
                    val x = 737f + (k % 3) * 8f
                    val y = 344f + (k / 3) * 6f
                    val sway = sin(t * TownMotionPace.GENTLE_SWAY_RAD_PER_SEC + k * 0.6f) * 0.85f
                    O(x + sway * 0.5f, y - 3f, 3.6f, 2.4f, Color(0xFF66BB6A))
                    C(x + sway, y - 7f, 2.3f, Color(0xFFB2FF59))
                }
                C(745f, 338f, 7f, Color(0xFFB2FF59).copy(alpha = 0.14f + 0.12f * sin(t * 3f)))
            }
            "g_lotus" -> {
                O(962f, 449f, 11f, 3.6f, Color(0xFF4DB6AC))
                O(957f, 448f, 5f, 2.6f, Color(0xFF80CBC4))
                line(963f, 449f, 964f, 441f, Color(0xFF388E3C), 1.4f)
                O(964f, 440f, 3.2f, 2.6f, Color(0xFFAED581))
                C(956f, 445f, 2.8f, Color(0xFFF48FB1)); C(956f, 445f, 1.2f, Color(0xFFFFF9C4))
            }
            "g_onsen_egg" -> {
                // 温泉竹篮 + 白胖胖温泉蛋冒热气
                R(50f, 664f, 16f, 9f, Color(0xFFC8A165))
                for (k in 0..4) line(50f, 665.5f + k * 1.6f, 66f, 665.5f + k * 1.6f, Color(0xFFA47E48), 0.7f)
                O(54f, 663f, 3f, 3.6f, Color(0xFFFFFBEB)); O(60f, 662f, 3f, 3.8f, Color(0xFFFFF8E1)); O(63f, 664f, 2.8f, 3.2f, Color(0xFFFFFFFF))
                for (k in 0..2) {
                    val ph = ((t * 0.5f + k * 0.33f) % 1f)
                    C(55f + k * 5f + sin(ph * 5f) * 1.5f, 658f - ph * 14f, 2.2f + ph * 2f, Color.White.copy(alpha = 0.45f * (1f - ph)))
                }
            }
            "g_ginseng" -> {
                O(244f, 624f, 12f, 3.6f, Color(0xFFECEFF1))
                for (k in 0..4) {
                    val x = 236f + k * 4f
                    line(x, 623f, x + sin(t * TownMotionPace.GENTLE_SWAY_RAD_PER_SEC + k) * 0.9f, 615f, Color(0xFF66BB6A), 1.4f)
                    C(x, 614f, 2.2f, Color(0xFF81C784))
                    C(x + 0.6f, 613.4f, 0.8f, Color(0xFFE53935))
                }
            }
            "g_ice_crystal" -> {
                pathTri(241f, 690f, 246f, 671f, 250f, 690f, Color(0xFF80DEEA))
                pathTri(248f, 690f, 253f, 666f, 258f, 690f, Color(0xFF4DD0E1))
                pathTri(255f, 690f, 260f, 675f, 264f, 690f, Color(0xFFB2EBF2))
                O(252f, 690f, 13f, 3.2f, Color(0xFFD6F5FF))
                val tw = 0.55f + 0.35f * sin(t * 1.3f)
                C(253f, 673f, 2.4f * tw, Color.White.copy(alpha = tw))
            }
        }
    }
}


/** 采集/互动实机动画：地面光环扩散 + 物品沿抛物线飞入主角背包 + 弹跳徽章上浮 + 类型专属粒子（火花/水花/爱心/音符/光柱）。 */
fun drawActionEffects(env: TownDrawEnv, effects: List<ActionEffect>, px: Float, py: Float, wallMs: Long) {
    if (effects.isEmpty()) return
    with(env) {
        for (ef in effects) {
            val dur = if (ef.kind == "tap") 560L else 1750L
            val age = wallMs - ef.startMs
            if (age < 0L || age > dur) continue
            val p = age / dur.toFloat()
            val baseC = Color(ef.color)
            val fade = (1f - p).coerceIn(0f, 1f)

            // 1. 地面扩散光环（tap 只有这个轻量涟漪）
            val ringR = if (ef.kind == "tap") 4f + p * 18f else 7f + p * 34f
            val ringAlpha = (1f - p) * (if (ef.kind == "tap") 0.65f else 0.85f)
            ds.drawCircle(
                (if (ef.kind == "tap") Color.White else baseC).copy(alpha = ringAlpha),
                radius = ringR * s, center = Offset(sx(ef.tx), sy(ef.ty)), style = Stroke(2.2f * s)
            )
            if (ef.kind == "tap") continue

            // 2. 目标处瞬间爆开的小粒子
            if (p < 0.45f) {
                val bp = p / 0.45f
                val cols = listOf(baseC, Color(0xFFFFD86B), Color(0xFFFFFFFF), baseC.copy(alpha = 0.85f))
                for (k in 0..9) {
                    val a = k * 0.6283f
                    val d = 5f + bp * 26f
                    C(ef.tx + cos(a) * d, ef.ty - 8f + sin(a) * d * 0.65f + bp * bp * 12f, 2.4f * (1f - bp) + 0.5f, cols[k % 4])
                }
            }

            // 3. 专属粒子层
            when (ef.kind) {
                "mine" -> for (k in 0..7) {
                    val ph = (p * 2.2f + k * 0.11f) % 1f
                    val a = k * 0.7854f + 0.3f
                    val sx1 = ef.tx + cos(a) * (4f + ph * 24f); val sy1 = ef.ty - 10f + sin(a) * (4f + ph * 20f) - ph * 10f
                    line(sx1, sy1, sx1 + cos(a) * 5f, sy1 + sin(a) * 5f, Color(0xFFFFE082).copy(alpha = 1f - ph), 1.8f)
                }
                "pet" -> for (k in 0..6) {
                    val ph = ((p * 1.6f) + k * 0.13f) % 1f
                    heart(ef.tx - 14f + k * 5f + sin(ph * 6f + k) * 3f, ef.ty - 14f - ph * 36f, 3.8f * (1f - ph * 0.4f), Color(0xFFFF6B8B).copy(alpha = 1f - ph))
                }
                "music" -> for (k in 0..5) {
                    val ph = ((p * 1.5f) + k * 0.16f) % 1f
                    T(if (k % 2 == 0) "♪" else "♫", ef.tx - 16f + k * 6f + sin(ph * 5f + k) * 4f, ef.ty - 18f - ph * 40f, 12f, baseC.copy(alpha = 1f - ph), bold = true)
                }
                "wish", "water" -> {
                    for (k in 0..8) {
                        val ph = ((p * 1.8f + k * 0.11f) % 1f)
                        C(ef.tx + cos(k * 0.785f) * (4f + ph * 20f), ef.ty - 10f - sin(ph * 3.14f) * 20f + ph * 14f, 1.8f, Color(0xFF80DEEA).copy(alpha = 1f - ph))
                    }
                    if (p > 0.25f) {
                        ds.drawArc(Color(0xFFFF5D73).copy(alpha = fade * 0.75f), 180f, 180f, false, Offset(sx(ef.tx - 16f), sy(ef.ty - 28f)), androidx.compose.ui.geometry.Size(32f * s, 22f * s), style = Stroke(1.5f * s))
                        ds.drawArc(Color(0xFFFFD86B).copy(alpha = fade * 0.75f), 180f, 180f, false, Offset(sx(ef.tx - 13f), sy(ef.ty - 26f)), androidx.compose.ui.geometry.Size(26f * s, 18f * s), style = Stroke(1.5f * s))
                        ds.drawArc(Color(0xFF4CC9F0).copy(alpha = fade * 0.75f), 180f, 180f, false, Offset(sx(ef.tx - 10f), sy(ef.ty - 24f)), androidx.compose.ui.geometry.Size(20f * s, 14f * s), style = Stroke(1.5f * s))
                    }
                }
                "fish" -> {
                    // 鱼跃水面 + 涟漪圈
                    if (p in 0.1f..0.8f) {
                        val fp = (p - 0.1f) / 0.7f
                        val fx = ef.tx + (fp - 0.5f) * 34f
                        val fy = ef.ty - sin(fp * 3.14159f) * 26f
                        O(fx, fy, 5.5f, 3.2f, Color(0xFFFF9A4A))
                        pathTri(fx - 5f, fy, fx - 10f, fy - 4f, fx - 10f, fy + 4f, Color(0xFFFF7A2E))
                    }
                    for (k in 0..2) {
                        val rp = (p * 2.4f + k * 0.25f) % 1f
                        ds.drawCircle(Color(0xFFB9F2FF).copy(alpha = (1f - rp) * 0.8f), (5f + rp * 24f) * s, Offset(sx(ef.tx), sy(ef.ty)), style = Stroke(1.3f * s))
                    }
                }
                "gift", "spark" -> {
                    R(ef.tx - 10f, ef.ty - 75f * fade, 20f, 65f * fade, Color(0xFFFFE082).copy(alpha = 0.18f * fade))
                    R(ef.tx - 4f, ef.ty - 75f * fade, 8f, 65f * fade, Color(0xFFFFF9C4).copy(alpha = 0.24f * fade))
                    for (k in 0..7) {
                        val ph = (p * 1.7f + k * 0.12f) % 1f
                        C(ef.tx + cos(k * 0.9f) * (6f + ph * 18f), ef.ty - 14f - ph * 46f, 2.2f, Color(0xFFFFD86B).copy(alpha = 1f - ph))
                    }
                }
                "relax" -> for (k in 0..7) {
                    val ph = ((p * 1.3f + k * 0.12f) % 1f)
                    C(ef.tx - 18f + k * 5.2f + sin(ph * 6f + k) * 3f, ef.ty - 6f - ph * 44f, 3f + ph * 4f, Color.White.copy(alpha = 0.42f * (1f - ph)))
                }
            }

            // 4. 物品抛物线飞入主角头顶背包（前 0.85 秒完成收集飞行）
            val fp = (p / 0.85f).coerceIn(0f, 1f)
            if (fp < 1f) {
                val ease = fp * fp * (3f - 2f * fp)
                for (k in 0..4) {
                    val lag = (k * 0.06f)
                    val lp = ((ease - lag) / (1f - lag)).coerceIn(0f, 1f)
                    val startX = ef.tx + (k - 2) * 5f
                    val startY = ef.ty - 12f - (k % 2) * 4f
                    val ix = startX + (px - startX) * lp
                    val iy = (startY + (py - 26f - startY) * lp) - sin(lp * 3.14159f) * 34f
                    C(ix, iy, 3.4f, baseC)
                    C(ix - 1f, iy - 1f, 1.2f, Color.White.copy(alpha = 0.85f))
                }
                T(ef.glyph, px, py - 28f - sin(fp * 3.14159f) * 30f, 13f, Color.White, bold = true)
            }

            // 5. 弹跳放大的收获徽章（先弹出再上浮淡出）
            val pop = if (p < 0.12f) (p / 0.12f) else if (p < 0.2f) (1f - (p - 0.12f) / 0.08f * 0.12f) else 0.88f + minOf(1f, (p - 0.2f) * 3f) * 0.12f
            val labelY = (if (ef.ty < py - 20f) ef.ty else py - 40f) - 18f - p * 24f
            val labelText = if (ef.kind == "cooldown") ef.label else if (ef.label.startsWith("+")) ef.label else ef.glyph
            if (p > 0.06f) {
                val alpha = if (p > 0.68f) ((1f - p) / 0.32f).coerceIn(0f, 1f) else 1f
                pill(labelText, ef.tx, labelY - 6f, 9.5f * pop + 1.5f, Color(0xEE14231D).copy(alpha = alpha), Color(0xFFFFD86B).copy(alpha = alpha), bold = true)
                if (ef.label.isNotBlank() && ef.label != labelText && ef.kind != "cooldown") {
                    pill(ef.label.take(12), ef.tx, labelY + 10f, 6.6f, Color(0xE6FFFFFF).copy(alpha = alpha), Color(0xFF14231D).copy(alpha = alpha), bold = true)
                }
            }
        }
    }
}
