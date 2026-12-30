package com.zhaoxi.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.floor

data class FarmCrop(val id: String, val zh: String, val itemId: String, val glyph: String, val price: Int, val leafColor: String)

val FARM_CROPS: List<FarmCrop> = listOf(
    FarmCrop("greens", "小青菜", "greens", "🥬", 5, "#57B85E"),
    FarmCrop("carrot", "胡萝卜", "carrot", "🥕", 6, "#F28C38"),
    FarmCrop("tomato", "番茄", "tomato", "🍅", 6, "#E8563F"),
    FarmCrop("potato", "土豆", "potato", "🥔", 7, "#C69B5A"),
    FarmCrop("pumpkin", "南瓜", "pumpkin", "🎃", 9, "#F09B2D"),
    FarmCrop("strawberry", "草莓", "strawberry", "🍓", 10, "#E84855")
)

fun farmCropOf(id: String): FarmCrop = FARM_CROPS.firstOrNull { it.id == id } ?: FARM_CROPS.first()

/**
 * v2.21.0 农场地块：在原有 5 阶段成长上加入土壤湿度（浇水补满、随时间确定性衰减）、
 * 长草护理点与累计护理分（决定品质星级补贴，告别「全靠随机/随心所欲」）。
 */
data class FarmPlot(
    val index: Int,
    val cropId: String = "",
    val growth: Float = 0f,
    val updatedAt: Long = 0L,
    val watered: Boolean = false,
    val lastWaterAt: Long = 0L,
    val moisture: Float = 0f,
    val weeds: Boolean = false,
    val careScore: Int = 0,
    val nextWeedAt: Long = 0L
)

data class FarmState(val seeds: Int = 8, val plots: List<FarmPlot> = List(12) { FarmPlot(it) })

data class FarmOrder(val index: Int, val crop: FarmCrop, val targetCount: Int, val bonusCoins: Int) {
    val baseValue: Int get() = crop.price * targetCount
    val totalReward: Int get() = baseValue + bonusCoins
}

object TownFarmLogic {
    const val WATER_COOLDOWN_MS = 8_000L
    /** 一次浇透水可维持 5 分钟有效湿润（100 -> 0），缺水后成长大幅减慢，规则固定可预期。 */
    const val MOIST_FULL_MS = 300_000L
    const val MIN_MOIST_FOR_FULL_GROW = 20f

    fun settle(p: FarmPlot, nowMs: Long): FarmPlot {
        if (p.cropId.isBlank()) return p.copy(growth = 0f, moisture = 0f, watered = false, weeds = false, updatedAt = nowMs)
        val dtMs = (nowMs - p.updatedAt).coerceAtLeast(0L)
        val dtSec = dtMs / 1000f
        val m0 = if (p.moisture <= 0f && p.watered) 100f else p.moisture
        val m1 = (m0 - dtMs.toFloat() / MOIST_FULL_MS * 100f).coerceIn(0f, 100f)
        val avgMoist = (m0 + m1) / 2f
        val rate = if (avgMoist >= MIN_MOIST_FOR_FULL_GROW) 1f / 65f else 1f / 300f
        val g1 = (p.growth + dtSec * rate).coerceIn(0f, 4f)
        val weedNow = p.weeds || (p.nextWeedAt > 0L && nowMs >= p.nextWeedAt && g1 in 0.3f..3.9f)
        return p.copy(growth = g1, moisture = m1, watered = m1 > 0f, weeds = weedNow, updatedAt = nowMs)
    }

    fun stageOf(p: FarmPlot, nowMs: Long = System.currentTimeMillis()): Int {
        if (p.cropId.isBlank()) return -1
        return floor(settle(p, nowMs).growth).toInt().coerceIn(0, 4)
    }

    fun plant(p: FarmPlot, cropId: String, nowMs: Long): FarmPlot =
        FarmPlot(p.index, farmCropOf(cropId).id, growth = 0.08f, updatedAt = nowMs, watered = false, lastWaterAt = 0L, moisture = 40f, weeds = false, careScore = 0, nextWeedAt = nowMs + 35_000L)

    fun water(p: FarmPlot, nowMs: Long): Pair<FarmPlot, Boolean> {
        if (p.cropId.isBlank()) return p to false
        if (p.lastWaterAt > 0L && nowMs - p.lastWaterAt < WATER_COOLDOWN_MS) return settle(p, nowMs) to false
        val s = settle(p, nowMs)
        // 首次浇水立刻破土并补满湿度；重复浇水累加护理分（品质），规则固定
        return s.copy(
            growth = (s.growth + 0.98f).coerceAtMost(4f),
            moisture = 100f, watered = true, lastWaterAt = nowMs, updatedAt = nowMs,
            careScore = (s.careScore + 1).coerceAtMost(99)
        ) to true
    }

    fun fertilize(p: FarmPlot, nowMs: Long): FarmPlot {
        val s = settle(p, nowMs)
        return s.copy(growth = (s.growth + 1.5f).coerceAtMost(4f), updatedAt = nowMs, careScore = (s.careScore + 1).coerceAtMost(99))
    }

    fun clearWeed(p: FarmPlot, nowMs: Long): Pair<FarmPlot, Boolean> {
        if (!p.weeds || p.cropId.isBlank()) return p to false
        val s = settle(p, nowMs)
        return s.copy(weeds = false, nextWeedAt = nowMs + 45_000L, growth = (s.growth + 0.15f).coerceAtMost(4f), careScore = (s.careScore + 2).coerceAtMost(99), updatedAt = nowMs) to true
    }

    /** 确定性产量：同一块地种同一种作物产量固定为 3 或 4（不再随时间哈希乱跳）。 */
    fun yieldCount(index: Int, cropId: String, nowMs: Long): Int =
        3 + (abs(index + cropId.hashCode()) % 2)

    /** 品质星级 1–3 星：由护理分（按时浇水 +1、除草 +2、施肥 +1）决定。 */
    fun qualityStars(careScore: Int): Int = when {
        careScore >= 8 -> 3
        careScore >= 4 -> 2
        else -> 1
    }

    /** 星级精品补贴：2 星每份 +1 工分、3 星每份 +2 工分（收获时直接发放并写清）。 */
    fun qualityBonusPerItem(stars: Int): Int = (stars - 1).coerceIn(0, 2)

    /** 每日 3 张谷仓收购订单：按日期种子确定性生成，同天固定、次日更新，目标明确不随心所欲。 */
    fun dailyOrders(dateIso: String): List<FarmOrder> {
        val seed = dateIso.hashCode().toLong()
        val orderCrops = FARM_CROPS.shuffled(kotlin.random.Random(seed)).take(3)
        return orderCrops.mapIndexed { i, crop ->
            val target = 3 + (abs((seed + i * 17).toInt()) % 4) // 3..6
            val bonus = 5 + crop.price * target / 3 // 约为货值的 1/3 额外补贴
            FarmOrder(i, crop, target, bonus)
        }
    }

    fun toJson(state: FarmState): String {
        val root = JSONObject().put("seeds", state.seeds.coerceIn(0, 999))
        val arr = JSONArray()
        state.plots.forEach { p ->
            arr.put(
                JSONObject().put("i", p.index).put("c", p.cropId).put("g", p.growth.toDouble())
                    .put("u", p.updatedAt).put("w", p.watered).put("lw", p.lastWaterAt)
                    .put("m", p.moisture.toDouble()).put("wd", p.weeds).put("cs", p.careScore).put("nw", p.nextWeedAt)
            )
        }
        root.put("plots", arr)
        return root.toString()
    }

    fun fromJson(raw: String?): FarmState {
        val base = FarmState()
        if (raw.isNullOrBlank()) return base
        return runCatching {
            val o = JSONObject(raw)
            val arr = o.optJSONArray("plots") ?: JSONArray()
            val map = HashMap<Int, FarmPlot>()
            for (i in 0 until arr.length()) {
                val p = arr.optJSONObject(i) ?: continue
                val idx = p.optInt("i", -1)
                if (idx !in 0..11) continue
                val crop = p.optString("c", "")
                val now = System.currentTimeMillis()
                val u = p.optLong("u", now)
                map[idx] = FarmPlot(
                    idx, if (FARM_CROPS.any { it.id == crop }) crop else "",
                    p.optDouble("g", 0.0).toFloat().coerceIn(0f, 4f), u,
                    p.optBoolean("w", false), p.optLong("lw", 0L),
                    p.optDouble("m", if (p.optBoolean("w", false)) 100.0 else 20.0).toFloat().coerceIn(0f, 100f),
                    p.optBoolean("wd", false), p.optInt("cs", 0), p.optLong("nw", 0L)
                )
            }
            FarmState(o.optInt("seeds", 8).coerceIn(0, 999), List(12) { map[it] ?: FarmPlot(it) })
        }.getOrDefault(base)
    }
}

/** 本地持久化的农场仓库与订单领取记录；成长与产量规则统一走 TownFarmLogic（可单测）。 */
class TownFarmStore(ctx: Context) {
    private val prefs = ctx.applicationContext.getSharedPreferences("zhaoxi_town_farm", Context.MODE_PRIVATE)
    var state: FarmState = TownFarmLogic.fromJson(prefs.getString("state", null))
        private set

    private fun persist() { prefs.edit().putString("state", TownFarmLogic.toJson(state)).apply() }

    fun tick(nowMs: Long = System.currentTimeMillis()) {
        val settled = state.plots.map { TownFarmLogic.settle(it, nowMs) }
        if (settled != state.plots) { state = state.copy(plots = settled); persist() }
    }

    fun plot(i: Int): FarmPlot = state.plots.first { it.index == i }

    fun plant(i: Int, cropId: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        if (state.seeds <= 0) return false
        val cur = plot(i)
        if (cur.cropId.isNotBlank()) return false
        state = state.copy(seeds = state.seeds - 1, plots = state.plots.map { if (it.index == i) TownFarmLogic.plant(it, cropId, nowMs) else it })
        persist(); return true
    }

    fun water(i: Int, nowMs: Long = System.currentTimeMillis()): Boolean {
        var ok = false
        state = state.copy(plots = state.plots.map { if (it.index == i) { val r = TownFarmLogic.water(it, nowMs); ok = r.second; r.first } else TownFarmLogic.settle(it, nowMs) })
        if (ok) persist()
        return ok
    }

    /** 一键给所有在种且不在 8 秒冷却内的地块浇水，返回成功块数。 */
    fun waterAll(nowMs: Long = System.currentTimeMillis()): Int {
        var count = 0
        val plots = state.plots.map { p ->
            if (p.cropId.isBlank()) p else {
                val (np, ok) = TownFarmLogic.water(p, nowMs)
                if (ok) { count++; np } else p
            }
        }
        if (count > 0) { state = state.copy(plots = plots); persist() }
        return count
    }

    fun clearWeed(i: Int, nowMs: Long = System.currentTimeMillis()): Boolean {
        var ok = false
        state = state.copy(plots = state.plots.map { if (it.index == i) { val r = TownFarmLogic.clearWeed(it, nowMs); ok = r.second; r.first } else it })
        if (ok) persist()
        return ok
    }

    fun clearAllWeeds(nowMs: Long = System.currentTimeMillis()): Int {
        var count = 0
        val plots = state.plots.map { p ->
            val (np, ok) = TownFarmLogic.clearWeed(p, nowMs)
            if (ok) count++
            np
        }
        if (count > 0) { state = state.copy(plots = plots); persist() }
        return count
    }

    fun fertilize(i: Int, nowMs: Long = System.currentTimeMillis()) {
        state = state.copy(plots = state.plots.map { if (it.index == i) TownFarmLogic.fertilize(it, nowMs) else it })
        persist()
    }

    fun clear(i: Int) {
        state = state.copy(plots = state.plots.map { if (it.index == i) FarmPlot(i) else it })
        persist()
    }

    data class HarvestDetail(val itemId: String, val count: Int, val stars: Int, val bonusCoins: Int)

    /** 成熟收获：返回物品、数量与品质星级；星级补贴已写入 HarvestDetail.bonusCoins 由 UI 发放。 */
    fun harvestDetail(i: Int, nowMs: Long = System.currentTimeMillis()): HarvestDetail? {
        val p = plot(i)
        if (TownFarmLogic.stageOf(p, nowMs) < 4 || p.cropId.isBlank()) return null
        val crop = farmCropOf(p.cropId)
        val n = TownFarmLogic.yieldCount(i, p.cropId, nowMs)
        val stars = TownFarmLogic.qualityStars(p.careScore)
        val bonus = n * TownFarmLogic.qualityBonusPerItem(stars)
        state = state.copy(seeds = (state.seeds + 2).coerceAtMost(999), plots = state.plots.map { if (it.index == i) FarmPlot(i) else it })
        persist()
        return HarvestDetail(crop.itemId, n, stars, bonus)
    }

    /** 兼容旧接口：只返回 (itemId, count)。 */
    fun harvest(i: Int, nowMs: Long = System.currentTimeMillis()): Pair<String, Int>? =
        harvestDetail(i, nowMs)?.let { it.itemId to it.count }

    fun buySeeds(count: Int, cost: Int, spend: (Int) -> Boolean): Boolean {
        if (!spend(cost)) return false
        state = state.copy(seeds = (state.seeds + count).coerceAtMost(999))
        persist(); return true
    }

    private fun orderClaimKey(dateIso: String) = "orders_claimed_$dateIso"

    fun claimedOrders(dateIso: String): Set<Int> =
        prefs.getStringSet(orderClaimKey(dateIso), emptySet())?.mapNotNull { it.toIntOrNull() }?.toSet() ?: emptySet()

    fun markOrderClaimed(dateIso: String, idx: Int) {
        val next = (claimedOrders(dateIso) + idx).map { it.toString() }.toSet()
        prefs.edit().putStringSet(orderClaimKey(dateIso), next).apply()
    }
}
