package com.zhaoxi.app.ui.screens

import androidx.compose.ui.geometry.Offset
import kotlin.math.cos
import kotlin.math.sin

/** 纯几何判定：小镇/室内落脚点与可行走碰撞（与绘制使用同一张地图规格，便于 JUnit 遍历所有热区验证）。 */
object TownWorldGeometry {
    private const val TOWN_W = TownMapSpec.WIDTH
    private const val TOWN_H = TownMapSpec.HEIGHT

    fun approachPoint(h: Hotspot): Offset = when {
        h.id == "arcade" -> Offset(318f, 236f) // 南排游戏厅门朝广场，站在雨棚外净地处
        h.id.startsWith("plot_") -> Offset(h.x, h.y + 19f)
        h.id == "pier" -> Offset(906f, 350f)
        h.id == "boat" -> Offset(904f, 408f)
        h.id == "birthday_cake" -> Offset(180f, 218f)
        h.id == "party_ball" -> Offset(312f, 224f)
        h.id.startsWith("bdayNpc:") || h.id.startsWith("local:") -> Offset(h.x, h.y + 15f)
        h.id == "pond" -> Offset(136f, 206f)
        h.id == "cat" -> Offset(132f, 242f)
        h.id == "garden" -> Offset(452f, 238f)
        h.id == "cafe_buy" -> Offset(118f, 238f)
        h.id == "market_veg" -> Offset(158f, 274f)
        h.id == "market_store" -> Offset(444f, 228f)
        h.id == "bench" -> Offset(364f, 212f)
        h.id == "notice" -> Offset(134f, 192f)
        h.id == "library" -> Offset(400f, 120f)
        h.id == "cafe" -> Offset(84f, 239f)
        h.id == "canteen" -> Offset(238f, 239f)
        h.id == "dorm" -> Offset(396f, 239f)
        h.id == "veggie" -> Offset(452f, 290f)
        h.id == "fountain" -> Offset(256f, 204f)
        h.id == "pick_mush" -> Offset(182f, 166f)
        h.id == "pick_flower" -> Offset(300f, 176f)
        h.id == "lumber" -> Offset(262f, 112f)
        h.id == "clay_pile" -> Offset(88f, 166f)
        h.id == "yarn_basket" -> Offset(92f, 172f)
        h.id == "drawer" -> Offset(268f, 118f)
        h.id == "cafe_bar" -> Offset(118f, 160f)
        h.id == "cafe_buy_in" -> Offset(140f, 160f)
        h.id == "cafe_table" -> Offset(258f, 152f)
        h.id == "canteen_window" -> Offset(118f, 160f)
        h.id == "canteen_meal" -> Offset(258f, 152f)
        h.id == "workbench" -> Offset(180f, 146f)
        h.id == "kiln" || h.id == "loom" || h.id == "shopkeeper" || h.id == "telescope" -> Offset(h.x, 164f)
        h.id == "pottery" || h.id == "dye" || h.id == "shelf" || h.id == "chart" -> Offset(h.x, 148f)
        h.id == "toolwall" -> Offset(h.x, 108f)
        h.id == "back" -> Offset(180f, 220f)
        // 北门与北排店门：站在主街（y=120），既在墙基之外，也在房屋深度排序前方
        h.id.startsWith("door_") || h.id.endsWith("_door") -> Offset(h.x, 120f)
        h.id.startsWith("agent:") -> Offset(h.x.coerceIn(12f, TOWN_W - 12f), (h.y + 15f).coerceIn(108f, 785f))
        h.id == "festival_altar" -> Offset(412f, 232f)
        h.id == "life_cinema" -> Offset(1030f, 248f)
        h.id == "life_travel" -> Offset(832f, 206f)
        h.id.startsWith("gate_") -> com.zhaoxi.app.town.TownRegions.byId(h.id.removePrefix("gate_"))
            ?.let { Offset(it.outsideX, it.outsideY) } ?: Offset(h.x, h.y + 18f)
        h.id == "landmark_hot_spring" -> Offset(h.x, h.y + 18f)
        h.id == "landmark_lighthouse" || h.id.startsWith("landmark_sakura_arch") -> Offset(h.x, h.y + 18f)
        else -> Offset(h.x, h.y + 18f)
    }

    /** 北排房屋墙基深度线（与 house(baseY=112...) 一致）。 */
    fun northHouseFootprints(): List<MapRoadSpec> = listOf(
        MapRoadSpec(46f - 23f, 112f - 46f, 46f, 46f),
        MapRoadSpec(112f - 21f, 112f - 42f, 42f, 42f),
        MapRoadSpec(178f - 22f, 112f - 44f, 44f, 44f),
        MapRoadSpec(244f - 22f, 112f - 44f, 44f, 44f),
        MapRoadSpec(310f - 22f, 112f - 46f, 44f, 46f),
        MapRoadSpec(400f - 44f, 112f - 68f, 88f, 68f)
    )

    fun southShopFootprints(): List<MapRoadSpec> = listOf(
        MapRoadSpec(45f, 244f, 78f, 54f),
        MapRoadSpec(196f, 244f, 84f, 54f),
        MapRoadSpec(357f, 244f, 78f, 54f),
        MapRoadSpec(291f, 250f, 54f, 46f)
    )

    fun specBuildingFootprints(): List<MapRoadSpec> =
        TownMapSpec.buildings.map { MapRoadSpec(it.x - it.w / 2f, it.baseY - it.h, it.w, it.h) }

    fun allBuildingFootprints(): List<MapRoadSpec> = northHouseFootprints() + southShopFootprints() + specBuildingFootprints()

    private fun inRect(x: Float, y: Float, r: MapRoadSpec): Boolean =
        x >= r.x && x <= r.x + r.w && y >= r.y && y <= r.y + r.h

    fun walkable(scene: TownScene, x: Float, y: Float): Boolean = when (scene) {
        TownScene.TOWN -> {
            if (x < 10f || x > TOWN_W - 10f || y < 42f || y > TOWN_H - 8f) false
            else if (x in 895f..934f && y in 338f..366f) true // 镜湖木栈桥桥面可站
            else if (TownMapSpec.waters.any { w -> val dx = (x - w.x) / (w.rx + 3f); val dy = (y - w.y) / (w.ry + 3f); dx * dx + dy * dy < 1f }) false
            else if (run { val dx = (x - 256f) / 15f; val dy = (y - 187f) / 8f; dx * dx + dy * dy < 1f }) false // 喷泉石盆
            else if (x in 45f..123f && y in 242f..299f) false
            else if (x in 196f..280f && y in 242f..299f) false
            else if (x in 357f..435f && y in 242f..299f) false
            else if (x in 290f..346f && y in 242f..297f) false
            else if (TownMapSpec.obstacles.any { o -> x >= o.x && x <= o.x + o.w && y >= o.y && y <= o.y + o.h }) false
            else if (TownMapSpec.trees.any { tr -> val ty = tr.y + 9f * tr.scale; val dx = x - tr.x; val dy = y - ty; dx * dx + dy * dy < 20.25f }) false
            else if (com.zhaoxi.app.town.TownRegions.fenceRects().any { r -> x >= r.x && x <= r.x + r.w && y >= r.y && y <= r.y + r.h }) false
            else if (com.zhaoxi.app.town.TownRegions.buildingFootprints().any { r -> x >= r.x && x <= r.x + r.w && y >= r.y && y <= r.y + r.h }) false
            else true
        }
        TownScene.WORKSHOP -> x in 26f..334f && y in 74f..226f && !(x in 120f..240f && y in 86f..136f)
        TownScene.KILN -> x in 26f..334f && y in 74f..226f && !(x in 60f..166f && y in 84f..150f) && !(x in 212f..304f && y in 88f..132f)
        TownScene.WEAVING -> x in 26f..334f && y in 74f..226f && !(x in 66f..172f && y in 84f..150f) && !(x in 214f..306f && y in 90f..134f)
        TownScene.SHOP -> x in 26f..334f && y in 74f..226f && !(x in 62f..166f && y in 86f..150f) && !(x in 214f..306f && y in 90f..134f)
        TownScene.STAR -> x in 26f..334f && y in 74f..226f && !(x in 68f..170f && y in 84f..150f) && !(x in 214f..306f && y in 92f..134f)
        TownScene.CAFE_IN, TownScene.CANTEEN_IN -> x in 26f..334f && y in 74f..226f && !(x in 60f..166f && y in 84f..152f) && !(x in 212f..306f && y in 90f..140f)
    }

    /** 把任意目标点（点击空地、小地图传送、自动寻路终点）修正到最近可站立点，绝不落在水里或建筑里。 */
    fun nearestWalkable(scene: TownScene, x: Float, y: Float, maxRadius: Float = 120f): Offset {
        val minX = if (scene == TownScene.TOWN) 14f else 28f
        val maxX = if (scene == TownScene.TOWN) TOWN_W - 14f else 332f
        val minY = if (scene == TownScene.TOWN) 44f else 76f
        val maxY = if (scene == TownScene.TOWN) TOWN_H - 10f else 224f
        val cx = x.coerceIn(minX, maxX)
        val cy = y.coerceIn(minY, maxY)
        if (walkable(scene, cx, cy)) return Offset(cx, cy)
        var r = 4f
        while (r <= maxRadius) {
            val steps = (r * 1.8f).toInt().coerceAtLeast(10)
            for (i in 0 until steps) {
                val a = (2.0 * Math.PI * i / steps)
                val px = (cx + cos(a).toFloat() * r).coerceIn(minX, maxX)
                val py = (cy + sin(a).toFloat() * r).coerceIn(minY, maxY)
                if (walkable(scene, px, py)) return Offset(px, py)
            }
            r += 4f
        }
        return if (scene == TownScene.TOWN) Offset(236f, 140f) else Offset(180f, 196f)
    }
}
