package com.zhaoxi.app.town

/**
 * v2.14.2 纯看漂提杆钓鱼模型（纯 Kotlin、可单测，无任何连点稳线逻辑）。
 * - 不同品质鱼的提竿区间宽度不同：品质越高，漂相越华丽、区间越窄、奖励越高；
 * - 浮漂先轻点试探（假动作），真正猛地下沉进入咬钩窗口后才允许提竿；
 * - 提竿瞬间指针在亮区里 → 命中，正中甜心区 → 完美提竿额外奖励工分。
 */
enum class FishQuality(
    val zh: String,
    val en: String,
    val badgeBg: Long,
    val badgeFg: Long,
    val zoneColor: Long,
    val zoneWidth: Float,
    val biteWindowMs: Long,
    val sweepCycleMs: Long
) {
    COMMON("普通", "Common", 0xFF2C4A57L, 0xFFFFFFFFL, 0xFF8FD3E8L, 36f, 2400L, 1900L),
    FINE("优良", "Fine", 0xFF1F5C36L, 0xFFFFFFFFL, 0xFF5CE08AL, 27f, 2000L, 1600L),
    RARE("稀有", "Rare", 0xFF4A2B7AL, 0xFFFFFFFFL, 0xFFC49BFFL, 19f, 1600L, 1350L),
    LEGENDARY("传说", "Legendary", 0xFF7A4500L, 0xFFFFF3C4L, 0xFFFFC93CL, 12f, 1250L, 1100L)
}

data class FishSpecies(
    val itemId: String,
    val zh: String,
    val en: String,
    val glyph: String,
    val quality: FishQuality,
    val price: Int,
    val fullness: Int,
    val exp: Int,
    val habitats: Set<String>, // "pond" 西池 / "lake" 镜湖
    val minCm: Int,
    val maxCm: Int,
    val flavorZh: String,
    val eatLineZh: String,
    val eatLineEn: String
)

object FishingGame {
    const val POND = "pond"
    const val LAKE = "lake"

    val SPECIES: List<FishSpecies> = listOf(
        // ---- 普通（区间最宽 36%）
        FishSpecies("fish_carp", "鲫鱼", "Crucian carp", "🐟", FishQuality.COMMON, 8, 18, 8, setOf(POND, LAKE), 12, 28,
            "银灰鳞片，最爱在苇草边拱泥觅食", "鲫鱼清蒸最鲜，肉质细嫩。", "Steamed carp — delicate and fresh."),
        FishSpecies("fish_bleak", "白条鱼", "Silver bleak", "🐟", FishQuality.COMMON, 6, 12, 6, setOf(POND, LAKE), 8, 18,
            "一身银光，成群在水面追着浮游生物", "白条油炸酥香，连刺都能嚼碎。", "Crispy fried bleak — crunchy to the bone."),
        FishSpecies("fish_bream", "鳊鱼", "Bream", "🐠", FishQuality.COMMON, 10, 20, 9, setOf(POND, LAKE), 18, 34,
            "菱形身子扁扁的，咬钩时喜欢拖着漂横走", "鳊鱼腹脂厚，红烧最下饭。", "Braised bream — rich belly fat, perfect with rice."),
        FishSpecies("fish_tilapia", "罗非鱼", "Tilapia", "🐠", FishQuality.COMMON, 9, 19, 8, setOf(LAKE), 15, 30,
            "背鳍带硬刺，力气不小，淡水湖里很常见", "罗非鱼肉厚少刺，香煎两面金黄。", "Pan-fried tilapia — golden and boneless."),
        FishSpecies("fish_bitterling", "鳑鲏鱼", "Bitterling", "🐟", FishQuality.COMMON, 7, 12, 7, setOf(POND), 5, 11,
            "侧线闪着淡彩，虽小却机灵得很", "小鳑鲏煮汤鲜甜，撒点葱花正好。", "Bitterling soup — sweet and light."),
        // ---- 优良（区间 27%）
        FishSpecies("fish_grass", "草鱼", "Grass carp", "🐟", FishQuality.FINE, 15, 28, 12, setOf(POND, LAKE), 30, 55,
            "青背白肚，拽着鱼线直冲水草深处", "草鱼切片滑炒，嫩滑弹牙。", "Stir-fried grass carp — silky and springy."),
        FishSpecies("fish_bass", "鲈鱼", "Perch", "🐟", FishQuality.FINE, 18, 32, 14, setOf(LAKE, POND), 25, 48,
            "大嘴阔鳍，提竿瞬间猛甩尾巴溅起水花", "清蒸鲈鱼浇一勺豉油，鲜掉眉毛。", "Steamed perch with soy — restaurant-grade freshness."),
        FishSpecies("fish_mandarin", "鳜鱼", "Mandarin fish", "🐠", FishQuality.FINE, 22, 34, 15, setOf(POND), 22, 40,
            "斑纹像水墨画，肉食性猛鱼，咬钩又狠又突然", "松鼠鳜鱼外酥里嫩，酸甜开胃。", "Sweet-sour mandarin fish — crisp outside, tender inside."),
        FishSpecies("fish_trout", "虹鳟", "Rainbow trout", "🐟", FishQuality.FINE, 20, 32, 14, setOf(LAKE), 25, 50,
            "身侧一道彩虹纵带，是镜湖冷水里的精灵", "虹鳟香煎带皮最香，油脂丰润。", "Crispy-skin rainbow trout — rich and buttery."),
        FishSpecies("fish_blackcarp", "青鱼", "Black carp", "🐟", FishQuality.FINE, 17, 30, 13, setOf(LAKE), 35, 68,
            "乌青脊背大个子，沉得住气，咬钩前先试探", "青鱼红烧酱香味浓，鱼肚肉最肥。", "Braised black carp — deep savoury glaze."),
        // ---- 稀有（区间 19%）
        FishSpecies("fish_koi", "锦鲤", "Koi", "🎏", FishQuality.RARE, 36, 26, 18, setOf(POND, LAKE), 28, 52,
            "红白斑纹流转，老人说见到锦鲤就有好运", "舍不得吃也是福气——鳞片像打翻的胭脂与雪。", "Koi — vermilion and snow patterns."),
        FishSpecies("fish_redcarp", "红鲤", "Red carp", "🎏", FishQuality.RARE, 32, 28, 17, setOf(POND), 25, 46,
            "通体朱红，跃出水面时像一团小火苗", "红鲤煨豆腐汤色红亮，寓意年年有余。", "Red carp stew — a symbol of abundance."),
        FishSpecies("fish_salmon", "镜湖银鲑", "Mirror salmon", "🐟", FishQuality.RARE, 40, 38, 20, setOf(LAKE), 40, 70,
            "从外河洄游进镜湖的银白色大鱼，冲劲十足", "银鲑鱼排粉嫩紧实，只有淡淡海盐香。", "Silver salmon steak — firm, rosy and sweet."),
        FishSpecies("fish_pompano", "金鲳鱼", "Golden pompano", "🐠", FishQuality.RARE, 42, 38, 21, setOf(LAKE), 26, 42,
            "鱼身像一枚金币，在波光里一闪而过", "金鲳干煎滴点柠檬汁，酥脆鲜香。", "Pan-seared golden pompano with a squeeze of lemon."),
        // ---- 传说（区间最窄 12%）
        FishSpecies("fish_star_koi", "星辉龙鲤", "Starlit dragon koi", "🐉", FishQuality.LEGENDARY, 88, 50, 36, setOf(POND, LAKE), 58, 88,
            "鳞片缀着星点金芒，游动时水面浮起细碎星辉", "传说吃了星辉龙鲤的人，接下来一周都会心想事成。", "Legend says a week of good fortune follows."),
        FishSpecies("fish_moon_sturgeon", "月白巨鲟", "Moonlit sturgeon", "🐋", FishQuality.LEGENDARY, 108, 56, 40, setOf(LAKE), 80, 130,
            "古老而优雅的巨鱼，只有在月光洒满湖心时才肯露面", "月白鲟鱼子酱拌米饭，鲜得说不出话。", "Sturgeon roe over warm rice — unforgettable umami."),
        FishSpecies("fish_golden_arowana", "金辉龙鱼", "Golden arowana", "🌟", FishQuality.LEGENDARY, 118, 58, 45, setOf(POND, LAKE), 45, 75,
            "金鳞如铠甲般闪闪发亮，跃水时宛若金龙摆尾", "金辉入汤满室生香，喝完浑身暖洋洋。", "Golden broth fills the room with warmth.")
    )

    fun speciesOf(itemId: String): FishSpecies? = SPECIES.firstOrNull { it.itemId == itemId }

    /** 品质概率：普通 52% / 优良 29% / 稀有 14% / 传说 5%；镜湖略增稀有概率。 */
    fun rollQuality(roll: Float, habitat: String = POND): FishQuality {
        val r = (roll.coerceIn(0f, 0.99999f) + if (habitat == LAKE) 0.03f else 0f).coerceAtMost(0.99999f)
        return when {
            r < 0.52f -> FishQuality.COMMON
            r < 0.81f -> FishQuality.FINE
            r < 0.95f -> FishQuality.RARE
            else -> FishQuality.LEGENDARY
        }
    }

    /** 浮漂轻点试探次数：品质越高越爱试探，考眼力不考手速。 */
    fun fakeNibbleCount(quality: FishQuality, roll: Float): Int = when (quality) {
        FishQuality.COMMON -> 0
        FishQuality.FINE -> if (roll < 0.45f) 1 else 0
        FishQuality.RARE -> 1 + (if (roll > 0.75f) 1 else 0)
        FishQuality.LEGENDARY -> 2
    }

    fun pickSpecies(quality: FishQuality, habitat: String, roll: Float): FishSpecies {
        val pool = SPECIES.filter { it.quality == quality && habitat in it.habitats }
            .ifEmpty { SPECIES.filter { it.quality == quality } }
        val idx = (roll.coerceIn(0f, 0.99999f) * pool.size).toInt().coerceIn(0, pool.lastIndex)
        return pool[idx]
    }

    /** 提竿区间中心：保证区间完整落在 [6%, 94%] 内。 */
    fun zoneCenter(quality: FishQuality, seed: Float): Float {
        val hw = quality.zoneWidth / 2f
        val minC = hw + 6f
        val maxC = 94f - hw
        return minC + (maxC - minC) * seed.coerceIn(0f, 1f)
    }

    fun zoneFor(quality: FishQuality, center: Float): Pair<Float, Float> {
        val hw = quality.zoneWidth / 2f
        val c = center.coerceIn(hw + 2f, 98f - hw)
        return (c - hw) to (c + hw)
    }

    /** 指针往返位置（0..100），只在咬钩时运动，玩家看漂看准一次提竿即可。 */
    fun markerAt(elapsedMs: Long, quality: FishQuality): Float {
        val ph = (elapsedMs.coerceAtLeast(0L) % quality.sweepCycleMs).toFloat() / quality.sweepCycleMs
        return if (ph < 0.5f) ph * 200f else (1f - ph) * 200f
    }

    enum class ReelOutcome { PERFECT, HIT, MISS }

    fun judgeReel(marker: Float, zone: Pair<Float, Float>): ReelOutcome {
        if (marker < zone.first || marker > zone.second) return ReelOutcome.MISS
        val mid = (zone.first + zone.second) / 2f
        val half = (zone.second - zone.first) / 2f
        return if (kotlin.math.abs(marker - mid) <= half * 0.38f) ReelOutcome.PERFECT else ReelOutcome.HIT
    }

    fun perfectBonusCoins(price: Int): Int = (price * 0.3f).toInt().coerceAtLeast(1)
}
