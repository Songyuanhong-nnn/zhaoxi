package com.zhaoxi.app.ui.screens

import androidx.compose.ui.geometry.Offset

/** 纯几何判定：小镇/室内落脚点与可行走碰撞（与绘制使用同一张地图规格，便于 JUnit 遍历所有热区验证）。 */
object TownWorldGeometry {
    private const val TOWN_W = TownMapSpec.WIDTH
    private const val TOWN_H = TownMapSpec.HEIGHT

    fun approachPoint(h: Hotspot): Offset = when {
        h.id == "arcade" -> Offset(318f, 236f) // 南排游戏厅门朝北，站在门口外而不是墙内
        h.id.startsWith("plot_") -> Offset(h.x, h.y + 19f)
    h.id == "pier" -> Offset(906f, 350f)
    h.id == "boat" -> Offset(904f, 408f)
    h.id == "birthday_cake" -> Offset(180f, 220f)
    h.id.startsWith("bdayNpc:") || h.id.startsWith("local:") -> Offset(h.x, h.y + 15f)
    h.id == "pond" -> Offset(152f, 208f)
    h.id == "garden" -> Offset(444f, 254f)
    h.id == "cafe_buy" -> Offset(118f, 244f)
    h.id == "bench" -> Offset(364f, 212f)
    h.id == "notice" -> Offset(134f, 192f)
    h.id == "library" -> Offset(400f, 114f)
    h.id == "cafe" -> Offset(84f, 240f)
    h.id == "canteen" -> Offset(238f, 240f)
    h.id == "dorm" -> Offset(396f, 240f)
    h.id == "cat" -> Offset(112f, 246f)
    h.id == "veggie" -> Offset(452f, 280f)
    h.id == "fountain" -> Offset(256f, 204f)
    h.id == "market_veg" -> Offset(224f, 206f)
    h.id == "market_store" -> Offset(240f, 222f)
    h.id == "pick_mush" -> Offset(182f, 162f)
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
    h.id.startsWith("door_") || h.id.endsWith("_door") -> Offset(h.x, 114f)
    h.id.startsWith("agent:") -> Offset(h.x.coerceIn(12f, TOWN_W - 12f), (h.y + 15f).coerceIn(108f, 785f))
    else -> Offset(h.x, h.y + 18f)
}


fun walkable(scene: TownScene, x: Float, y: Float): Boolean = when (scene) {
    TownScene.TOWN -> {
        if (x < 10f || x > TOWN_W - 10f || y < 42f || y > TOWN_H - 8f) false
        else if (x in 895f..934f && y in 338f..366f) true // 镜湖木栈桥桥面可站
        else if (TownMapSpec.waters.any { w -> val dx = (x - w.x) / (w.rx + 3f); val dy = (y - w.y) / (w.ry + 3f); dx * dx + dy * dy < 1f }) false
        else if (x in 45f..123f && y in 250f..298f) false
        else if (x in 196f..280f && y in 250f..298f) false
        else if (x in 357f..435f && y in 250f..298f) false
        else if (x in 290f..346f && y in 248f..298f) false
        else if (TownMapSpec.obstacles.any { o -> x >= o.x && x <= o.x + o.w && y >= o.y && y <= o.y + o.h }) false
        else true
    }
    TownScene.WORKSHOP -> x in 26f..334f && y in 74f..226f && !(x in 120f..240f && y in 86f..136f)
    TownScene.KILN -> x in 26f..334f && y in 74f..226f && !(x in 60f..166f && y in 84f..150f) && !(x in 212f..304f && y in 88f..132f)
    TownScene.WEAVING -> x in 26f..334f && y in 74f..226f && !(x in 66f..172f && y in 84f..150f) && !(x in 214f..306f && y in 90f..134f)
    TownScene.SHOP -> x in 26f..334f && y in 74f..226f && !(x in 62f..166f && y in 86f..150f) && !(x in 214f..306f && y in 90f..134f)
    TownScene.STAR -> x in 26f..334f && y in 74f..226f && !(x in 68f..170f && y in 84f..150f) && !(x in 214f..306f && y in 92f..134f)
    TownScene.CAFE_IN, TownScene.CANTEEN_IN -> x in 26f..334f && y in 74f..226f && !(x in 60f..166f && y in 84f..152f) && !(x in 212f..306f && y in 90f..140f)
}

}
