package com.zhaoxi.app.town

import androidx.compose.ui.geometry.Offset
import com.zhaoxi.app.ui.screens.MapObstacleSpec

/**
 * 小镇区域开发与境界结界（纯 Kotlin，可 JVM 单测）。
 * 4 块原先闲置的大空地开发为独立秘境，按小镇档位（tier，对应器物境界）解锁：
 *  - tier 2（二境·匠心）：花海风车谷、樱花湖岸灯道
 *  - tier 3（三境·织云）：星砂竹林秘境
 *  - tier 4（四境·巧工）：云杉温泉幽谷
 * 围栏与地标底座为静态碰撞（进 TownWorldGeometry.walkable，不随档位变化，保证网格缓存稳定）；
 * 区域门口的结界动态锁通过 TownNav.extraBlocker 与移动/传送二次拦截实现。
 */
data class RegionSpec(
    val id: String,
    val zh: String,
    val en: String,
    val glyph: String,
    val minTier: Int,
    val x0: Float,
    val y0: Float,
    val x1: Float,
    val y1: Float,
    val gateX: Float,
    val gateY: Float,
    val gateLockRect: MapObstacleSpec,
    val outsideX: Float,
    val outsideY: Float,
    val centerX: Float,
    val centerY: Float,
    val color: Long,
    val descZh: String
)

object TownRegions {
    val ALL: List<RegionSpec> = listOf(
        RegionSpec(
            id = "garden_valley", zh = "花海风车谷", en = "Windmill Flower Valley", glyph = "🌷", minTier = 2,
            x0 = 28f, y0 = 306f, x1 = 452f, y1 = 476f,
            gateX = 232f, gateY = 476f,
            gateLockRect = MapObstacleSpec(208f, 464f, 48f, 23f),
            outsideX = 232f, outsideY = 494f, centerX = 232f, centerY = 396f,
            color = 0xFFFF8A6E, descZh = "摩天轮、旋转木马、音乐喷泉与花市大棚，草莓与向日葵四季采撷。"
        ),
        RegionSpec(
            id = "star_bamboo", zh = "星砂竹林秘境", en = "Star-bamboo Grove", glyph = "🎋", minTier = 3,
            x0 = 492f, y0 = 282f, x1 = 784f, y1 = 476f,
            gateX = 784f, gateY = 392f,
            gateLockRect = MapObstacleSpec(762f, 370f, 27f, 44f),
            outsideX = 796f, outsideY = 392f, centerX = 636f, centerY = 388f,
            color = 0xFF4CC9F0, descZh = "旋转飞椅、竹林茶亭与星砂矿脉，萤火虫与竹叶在风里闪着微光。"
        ),
        RegionSpec(
            id = "lake_lanterns", zh = "樱花湖岸灯道", en = "Sakura Lantern Promenade", glyph = "🏮", minTier = 2,
            x0 = 948f, y0 = 432f, x1 = 1176f, y1 = 482f,
            gateX = 1056f, gateY = 482f,
            gateLockRect = MapObstacleSpec(1034f, 468f, 44f, 19f),
            outsideX = 1056f, outsideY = 495f, centerX = 1056f, centerY = 456f,
            color = 0xFFF06292, descZh = "镜湖南岸的樱花灯拱与旋转灯塔，夜色里光束扫过湖面。"
        ),
        RegionSpec(
            id = "cloud_spring", zh = "云杉温泉幽谷", en = "Cloud-spruce Hot Spring", glyph = "♨️", minTier = 4,
            x0 = 32f, y0 = 514f, x1 = 452f, y1 = 724f,
            gateX = 234f, gateY = 514f,
            gateLockRect = MapObstacleSpec(210f, 505f, 48f, 22f),
            outsideX = 234f, outsideY = 495f, centerX = 236f, centerY = 620f,
            color = 0xFFFFB74D, descZh = "白雾缭绕的云杉温泉、温泉旅馆、冰晶溜冰场与升降热气球塔。"
        )
    )

    fun realmTitle(tier: Int): String = when (tier.coerceIn(1, 5)) {
        1 -> "一境·初啼"
        2 -> "二境·匠心"
        3 -> "三境·织云"
        4 -> "四境·巧工"
        else -> "五境·星穹"
    }

    fun realmEn(tier: Int): String = when (tier.coerceIn(1, 5)) {
        1 -> "Realm I · First Cry"
        2 -> "Realm II · Artisan"
        3 -> "Realm III · Weaver"
        4 -> "Realm IV · Smith"
        else -> "Realm V · Astral"
    }

    fun byId(id: String): RegionSpec? = ALL.firstOrNull { it.id == id }

    fun canEnter(region: RegionSpec, tier: Int): Boolean = tier >= region.minTier

    fun regionAt(x: Float, y: Float): RegionSpec? =
        ALL.firstOrNull { x >= it.x0 && x <= it.x1 && y >= it.y0 && y <= it.y1 }

    private fun inRect(x: Float, y: Float, r: MapObstacleSpec): Boolean =
        x >= r.x && x <= r.x + r.w && y >= r.y && y <= r.y + r.h

    /** 玩家当前档位能否站在 (x, y)：不能站在未解锁区域内部或结界门口封锁矩形内。 */
    fun canStand(x: Float, y: Float, tier: Int): Boolean {
        for (r in ALL) {
            if (canEnter(r, tier)) continue
            if (x >= r.x0 - 1f && x <= r.x1 + 1f && y >= r.y0 - 1f && y <= r.y1 + 1f) return false
            if (inRect(x, y, r.gateLockRect)) return false
        }
        return true
    }

    /** 供 A* 寻路绕开未解锁区域及门口结界（含少量外扩，避免贴栅栏卡角）。 */
    fun isBlockedByGate(x: Float, y: Float, tier: Int): Boolean {
        for (r in ALL) {
            if (canEnter(r, tier)) continue
            if (x >= r.x0 - 2f && x <= r.x1 + 2f && y >= r.y0 - 2f && y <= r.y1 + 2f) return true
            val l = r.gateLockRect
            if (x >= l.x - 2f && x <= l.x + l.w + 2f && y >= l.y - 2f && y <= l.y + l.h + 2f) return true
        }
        return false
    }

    /** 静态围栏矩形：四条边在各自门口位置留出缺口。 */
    fun fenceRects(): List<MapObstacleSpec> {
        val t = 3.5f
        val out = ArrayList<MapObstacleSpec>()
        // 花海风车谷：南门缺口 x 210..254（底边 y=476）
        out.add(MapObstacleSpec(28f, 306f, 424f, t)) // top
        out.add(MapObstacleSpec(28f, 306f, t, 170f)) // left
        out.add(MapObstacleSpec(448.5f, 306f, t, 170f)) // right
        out.add(MapObstacleSpec(28f, 472.5f, 182f, t)) // bottom-left (28..210)
        out.add(MapObstacleSpec(254f, 472.5f, 198f, t)) // bottom-right (254..452)

        // 星砂竹林秘境：东门缺口 y 372..412（右边 x=784）
        out.add(MapObstacleSpec(492f, 282f, 292f, t)) // top
        out.add(MapObstacleSpec(492f, 282f, t, 194f)) // left
        out.add(MapObstacleSpec(492f, 472.5f, 292f, t)) // bottom
        out.add(MapObstacleSpec(780.5f, 282f, t, 90f)) // right-upper (282..372)
        out.add(MapObstacleSpec(780.5f, 412f, t, 64f)) // right-lower (412..476)

        // 樱花湖岸灯道：南门缺口 x 1036..1076（底边 y=482）
        out.add(MapObstacleSpec(948f, 432f, 228f, t)) // top
        out.add(MapObstacleSpec(948f, 432f, t, 50f)) // left
        out.add(MapObstacleSpec(1172.5f, 432f, t, 50f)) // right
        out.add(MapObstacleSpec(948f, 478.5f, 88f, t)) // bottom-left (948..1036)
        out.add(MapObstacleSpec(1076f, 478.5f, 100f, t)) // bottom-right (1076..1176)

        // 云杉温泉幽谷：北门缺口 x 212..256（顶边 y=514）
        out.add(MapObstacleSpec(32f, 514f, 180f, t)) // top-left (32..212)
        out.add(MapObstacleSpec(256f, 514f, 196f, t)) // top-right (256..452)
        out.add(MapObstacleSpec(32f, 514f, t, 210f)) // left
        out.add(MapObstacleSpec(448.5f, 514f, t, 210f)) // right
        out.add(MapObstacleSpec(32f, 720.5f, 420f, t)) // bottom
        return out
    }

    /** 新地标底座静态碰撞（仅圈底座，上层轮盘/顶棚/蒸汽不挡路）。 */
    fun buildingFootprints(): List<MapObstacleSpec> = listOf(
        // 花海风车谷
        MapObstacleSpec(244f, 384f, 36f, 10f), // 摩天轮 A 字支架底座
        MapObstacleSpec(84f, 410f, 40f, 8f),   // 旋转木马底座
        MapObstacleSpec(338f, 334f, 36f, 10f), // 音乐喷泉池座
        MapObstacleSpec(180f, 330f, 32f, 8f),  // 花市大棚台
        // 星砂竹林秘境
        MapObstacleSpec(556f, 346f, 32f, 9f),  // 旋转飞椅底座
        MapObstacleSpec(688f, 392f, 32f, 9f),  // 竹林茶亭基座
        // 樱花湖岸灯道
        MapObstacleSpec(1138f, 448f, 20f, 8f), // 灯塔基座
        // 云杉温泉幽谷
        MapObstacleSpec(84f, 586f, 64f, 18f),  // 温泉池水面石沿
        MapObstacleSpec(272f, 552f, 56f, 18f), // 温泉旅馆屋身
        MapObstacleSpec(356f, 650f, 24f, 8f)   // 热气球塔基座
    )

    /** 未解锁区域被点击时的门外引导点（保证在静态碰撞之外且 tier 可达）。 */
    fun gateOutsideOffset(region: RegionSpec): Offset = Offset(region.outsideX, region.outsideY)
}
