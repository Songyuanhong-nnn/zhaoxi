package com.zhaoxi.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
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

/** growth 0..4 对应五个形态：0 种子、1 嫩芽、2 幼苗、3 开花长叶、4 成熟可收；空地 stage=-1。 */
data class FarmPlot(
    val index: Int,
    val cropId: String = "",
    val growth: Float = 0f,
    val updatedAt: Long = 0L,
    val watered: Boolean = false,
    val lastWaterAt: Long = 0L
)

data class FarmState(val seeds: Int = 8, val plots: List<FarmPlot> = List(12) { FarmPlot(it) })

object TownFarmLogic {
    const val WATER_COOLDOWN_MS = 8_000L

    fun settle(p: FarmPlot, nowMs: Long): FarmPlot {
        if (p.cropId.isBlank()) return p.copy(growth = 0f, watered = false, updatedAt = nowMs)
        val dtSec = ((nowMs - p.updatedAt).coerceAtLeast(0L)) / 1000f
        val rate = if (p.watered) 1f / 38f else 1f / 70f // 浇水后约 2.5 分钟成熟，干土约 4.5 分钟
        return p.copy(growth = (p.growth + dtSec * rate).coerceIn(0f, 4f), updatedAt = nowMs)
    }

    fun stageOf(p: FarmPlot, nowMs: Long = System.currentTimeMillis()): Int {
        if (p.cropId.isBlank()) return -1
        return floor(settle(p, nowMs).growth).toInt().coerceIn(0, 4)
    }

    fun plant(p: FarmPlot, cropId: String, nowMs: Long): FarmPlot =
        FarmPlot(p.index, farmCropOf(cropId).id, growth = 0.08f, updatedAt = nowMs, watered = false, lastWaterAt = 0L)

    fun water(p: FarmPlot, nowMs: Long): Pair<FarmPlot, Boolean> {
        if (p.cropId.isBlank()) return p to false
        if (p.lastWaterAt > 0L && nowMs - p.lastWaterAt < WATER_COOLDOWN_MS) return settle(p, nowMs) to false
        val s = settle(p, nowMs)
        // 第一次浇水直接让种子破土（0.08 → 1.05），立刻看见发芽反馈
        return s.copy(growth = (s.growth + 0.98f).coerceAtMost(4f), watered = true, lastWaterAt = nowMs, updatedAt = nowMs) to true
    }

    fun fertilize(p: FarmPlot, nowMs: Long): FarmPlot {
        val s = settle(p, nowMs)
        return s.copy(growth = (s.growth + 1.85f).coerceAtMost(4f), updatedAt = nowMs)
    }

    fun yieldCount(index: Int, cropId: String, nowMs: Long): Int =
        3 + (kotlin.math.abs((index * 31 + cropId.hashCode() + nowMs / 60000L).toInt()) % 2)

    fun toJson(state: FarmState): String {
        val root = JSONObject().put("seeds", state.seeds.coerceIn(0, 999))
        val arr = JSONArray()
        state.plots.forEach { p ->
            arr.put(JSONObject().put("i", p.index).put("c", p.cropId).put("g", p.growth.toDouble())
                .put("u", p.updatedAt).put("w", p.watered).put("lw", p.lastWaterAt))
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
                map[idx] = FarmPlot(
                    idx, if (FARM_CROPS.any { it.id == crop }) crop else "",
                    p.optDouble("g", 0.0).toFloat().coerceIn(0f, 4f), p.optLong("u", System.currentTimeMillis()),
                    p.optBoolean("w", false), p.optLong("lw", 0L)
                )
            }
            FarmState(o.optInt("seeds", 8).coerceIn(0, 999), List(12) { map[it] ?: FarmPlot(it) })
        }.getOrDefault(base)
    }
}

/** 本地持久化的农场仓库；所有成长计算走 TownFarmLogic（可单测）。 */
class TownFarmStore(ctx: Context) {
    private val prefs = ctx.applicationContext.getSharedPreferences("zhaoxi_town_farm", Context.MODE_PRIVATE)
    var state: FarmState = TownFarmLogic.fromJson(prefs.getString("state", null))
        private set

    private fun persist() { prefs.edit().putString("state", TownFarmLogic.toJson(state)).apply() }

    /** 先结算自然时间流逝再落盘，保证下次打开不丢成长进度。 */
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

    fun fertilize(i: Int, nowMs: Long = System.currentTimeMillis()) {
        state = state.copy(plots = state.plots.map { if (it.index == i) TownFarmLogic.fertilize(it, nowMs) else it })
        persist()
    }

    fun clear(i: Int) {
        state = state.copy(plots = state.plots.map { if (it.index == i) FarmPlot(i) else it })
        persist()
    }

    /** 收获返回 (物品 id, 数量)；成熟才给。 */
    fun harvest(i: Int, nowMs: Long = System.currentTimeMillis()): Pair<String, Int>? {
        val p = plot(i)
        if (TownFarmLogic.stageOf(p, nowMs) < 4 || p.cropId.isBlank()) return null
        val crop = farmCropOf(p.cropId)
        val n = TownFarmLogic.yieldCount(i, p.cropId, nowMs)
        state = state.copy(seeds = (state.seeds + 2).coerceAtMost(999), plots = state.plots.map { if (it.index == i) FarmPlot(i) else it })
        persist()
        return crop.itemId to n
    }

    fun buySeeds(count: Int, cost: Int, spend: (Int) -> Boolean): Boolean {
        if (!spend(cost)) return false
        state = state.copy(seeds = (state.seeds + count).coerceAtMost(999))
        persist(); return true
    }
}
