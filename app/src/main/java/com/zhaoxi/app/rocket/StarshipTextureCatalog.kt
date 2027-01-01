package com.zhaoxi.app.rocket

import com.zhaoxi.app.data.astro.AstroCatalog

/**
 * 星舰贴图（texture）素材路径目录：所有贴图统一存放在独立目录 `app/src/main/assets/textures/starship/`。
 * 本对象只做路径映射，不含 Android API，方便 JVM 单元测试逐一核对磁盘上的真实 PNG 文件。
 */
object StarshipTextureCatalog {
    const val ROOT = "textures/starship/"
    const val EXPECTED_FILE_COUNT = 63

    val ROCKET_IDS: List<String> = listOf("liuying", "qingluan", "chixiao", "yaoguang")
    val BOOSTER_IDS: List<String> = listOf("b_solo", "b_dual", "b_quad", "b_heavy")

    const val TICKET_BG: String = "${ROOT}ui/ticket_bg.png"
    const val SEAT_BUSINESS: String = "${ROOT}ui/seat_business.png"
    const val SEAT_ECONOMY: String = "${ROOT}ui/seat_economy.png"
    const val PLUME_FLAME: String = "${ROOT}ui/plume_flame.png"
    const val PARACHUTE_CANOPY: String = "${ROOT}ui/parachute_canopy.png"
    const val ARRIVED_BADGE: String = "${ROOT}ui/arrived_badge.png"

    /** 火箭本体贴图（不含侧助推器；未知 id 回退到流萤）。 */
    fun rocketHull(rocketId: String): String {
        val id = if (rocketId in ROCKET_IDS) rocketId else "liuying"
        return "${ROOT}rockets/$id.png"
    }

    /** 按助推构型 id 返回侧挂单体助推器贴图。 */
    fun boosterUnit(boosterId: String): String {
        val id = if (boosterId in BOOSTER_IDS) boosterId else "b_solo"
        return "${ROOT}boosters/unit_$id.png"
    }

    /** 按火箭当前侧挂助推器数量挑选对应配色的助推器单体贴图（0/2/4/6）。 */
    fun boosterUnitForCount(boosterCount: Int): String = when (boosterCount) {
        2 -> "${ROOT}boosters/unit_b_dual.png"
        4 -> "${ROOT}boosters/unit_b_quad.png"
        6 -> "${ROOT}boosters/unit_b_heavy.png"
        else -> "${ROOT}boosters/unit_b_solo.png"
    }

    fun boosterUnitForModel(model: AstroCatalog.RocketModel): String = boosterUnitForCount(model.boosterCount)

    /** 第一步助推选项卡上的构型示意贴图（0/2/4/6 台侧助推剪影）。 */
    fun boosterOptionIcon(boosterId: String): String {
        val id = if (boosterId in BOOSTER_IDS) boosterId else "b_solo"
        return "${ROOT}boosters/option_$id.png"
    }

    /** 目的地专属天体/空间站贴图路径（按目的地 id 命名）。 */
    fun body(destId: String): String = "${ROOT}bodies/$destId.png"

    /** 类型兜底贴图（当未来新增目的地暂无专属贴图时使用）。 */
    fun kindFallback(kind: AstroCatalog.DestKind): String = "${ROOT}bodies/" + when (kind) {
        AstroCatalog.DestKind.SPACE_STATION -> "kind_station.png"
        AstroCatalog.DestKind.MOON -> "kind_moon.png"
        AstroCatalog.DestKind.PLANET -> "kind_planet.png"
        AstroCatalog.DestKind.STAR_SYSTEM -> "kind_star.png"
        AstroCatalog.DestKind.GALACTIC_CORE -> "kind_core.png"
    }

    fun seat(isBusiness: Boolean): String = if (isBusiness) SEAT_BUSINESS else SEAT_ECONOMY

    fun safety(stepIdx: Int): String {
        val name = when (stepIdx) {
            0 -> "safety_suit.png"
            1 -> "safety_helmet.png"
            2 -> "safety_belt.png"
            else -> "safety_pressure.png"
        }
        return "${ROOT}ui/$name"
    }

    /** 期望在 assets 下存在的全部贴图相对路径（与 manifest.json 一一对应）。 */
    fun expectedTexturePaths(): Set<String> {
        val out = LinkedHashSet<String>()
        ROCKET_IDS.forEach { out.add(rocketHull(it)) }
        BOOSTER_IDS.forEach { out.add(boosterUnit(it)); out.add(boosterOptionIcon(it)) }
        AstroCatalog.destinations.forEach { out.add(body(it.id)) }
        AstroCatalog.DestKind.values().forEach { out.add(kindFallback(it)) }
        out.addAll(
            listOf(
                TICKET_BG, SEAT_BUSINESS, SEAT_ECONOMY, PLUME_FLAME, PARACHUTE_CANOPY, ARRIVED_BADGE,
                safety(0), safety(1), safety(2), safety(3)
            )
        )
        return out
    }
}
