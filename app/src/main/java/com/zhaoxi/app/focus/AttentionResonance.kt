package com.zhaoxi.app.focus

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

/**
 * 「心流调律 · 共鸣晶谱」纯逻辑内核（全部纯函数 / 可 JSON 往返，便于 JVM 单测）。
 *
 * 设计理念（与“种树—拿金币—买树/解锁地块”的养成循环完全不同）：
 * 1. 认知卸载（杂念暂存舱）：把脑子里挂着的未完成小事先外置存放，减少工作记忆占用；
 * 2. 三阶段心流调律：TUNING 调谐入静（呼吸节律） → RESONANCE 深度共鸣 → INTEGRATION 收束整合；
 * 3. 走神自察与回神：走神被主动觉察并拉回视为注意力训练的正向事件（selfReturns），不按惩罚叙事处理；
 * 4. 生成式「心流晶片」：每枚晶体的切面数、柱高、色相与光谱带完全由本次专注数据确定性生成，
 *    不来自商店购买，也不随时间自动长大。
 */

enum class ResonancePhase(val zh: String, val en: String, val hintZh: String, val hintEn: String) {
    TUNING("调谐入静", "Tuning", "跟随呼吸节律，把外界噪声先放一放", "Follow the breathing rhythm to settle in"),
    RESONANCE("深度共鸣", "Resonance", "只推进当前锚点，其他事先寄存在杂念舱", "Only move the anchor forward; leave stray thoughts parked"),
    INTEGRATION("收束整合", "Integration", "接近尾声，在心里预演一下接下来的收尾动作", "Wrapping up — rehearse your closing step")
}

enum class FocusPurity(val code: String, val zh: String, val factor: Double) {
    DEEP("deep", "沉浸", 1.0),
    STEADY("steady", "平稳", 0.86),
    STRUGGLE("struggle", "吃力", 0.68);

    companion object {
        fun fromCode(code: String?): FocusPurity = entries.firstOrNull { it.code == code } ?: STEADY
    }
}

data class BreathCue(
    val stageZh: String,
    val cycleProgress: Float,
    val secondsLeftInStage: Int,
    val scale: Float
)

data class SpectrumShard(
    val id: String,
    val epochMs: Long,
    val minutes: Int,
    val plannedMinutes: Int,
    val score: Int,
    val facets: Int,
    val heightRatio: Float,
    val hue: Float,
    val bandHues: List<Int>,
    val purityCode: String,
    val selfReturns: Int,
    val anchor: String,
    val outcome: String,
    val notes: List<String>
) {
    val purity: FocusPurity get() = FocusPurity.fromCode(purityCode)

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("epochMs", epochMs)
        put("minutes", minutes)
        put("plannedMinutes", plannedMinutes)
        put("score", score)
        put("facets", facets)
        put("heightRatio", heightRatio.toDouble())
        put("hue", hue.toDouble())
        put("bandHues", JSONArray(bandHues))
        put("purity", purityCode)
        put("selfReturns", selfReturns)
        put("anchor", anchor)
        put("outcome", outcome)
        put("notes", JSONArray(notes))
    }

    fun encode(): String = toJson().toString()

    companion object {
        fun fromJson(o: JSONObject): SpectrumShard? = runCatching {
            val bands = mutableListOf<Int>()
            val arr = o.optJSONArray("bandHues")
            if (arr != null) {
                for (i in 0 until arr.length()) bands.add(arr.optInt(i, 180))
            }
            val notes = mutableListOf<String>()
            val na = o.optJSONArray("notes")
            if (na != null) {
                for (i in 0 until na.length()) {
                    val s = na.optString(i, "").trim()
                    if (s.isNotEmpty()) notes.add(s)
                }
            }
            val rawHue = o.optDouble("hue", 180.0).toFloat()
            val hue = if (rawHue < 0f || rawHue >= 360f) ((rawHue % 360f) + 360f) % 360f else rawHue
            val bandsFixed = when {
                bands.size == AttentionResonance.CRYSTAL_TIER_COUNT -> bands
                bands.isNotEmpty() -> List(AttentionResonance.CRYSTAL_TIER_COUNT) { idx -> bands[(idx * bands.size / AttentionResonance.CRYSTAL_TIER_COUNT).coerceIn(bands.indices)] }
                else -> List(AttentionResonance.CRYSTAL_TIER_COUNT) { idx -> ((hue.toInt() + (idx - 3) * 12) % 360 + 360) % 360 }
            }
            SpectrumShard(
                id = o.optString("id", "s_${o.optLong("epochMs", 0L)}").ifBlank { "s_${o.optLong("epochMs", 0L)}" },
                epochMs = o.optLong("epochMs", System.currentTimeMillis()),
                minutes = o.optInt("minutes", 0).coerceAtLeast(0),
                plannedMinutes = o.optInt("plannedMinutes", o.optInt("minutes", 0)).coerceAtLeast(1),
                score = o.optInt("score", 0).coerceIn(0, 100),
                facets = o.optInt("facets", 8).coerceIn(4, 12),
                heightRatio = o.optDouble("heightRatio", 0.6).toFloat().coerceIn(0.2f, 1f),
                hue = hue,
                bandHues = bandsFixed,
                purityCode = o.optString("purity", "steady"),
                selfReturns = o.optInt("selfReturns", 0).coerceAtLeast(0),
                anchor = o.optString("anchor", "").take(120),
                outcome = o.optString("outcome", "").take(200),
                notes = notes.take(30)
            )
        }.getOrNull()

        fun decode(raw: String): SpectrumShard? =
            runCatching { fromJson(JSONObject(raw)) }.getOrNull()

        fun decodeList(rawList: List<String>): List<SpectrumShard> =
            rawList.mapNotNull { decode(it) }
    }
}

object AttentionResonance {

    // ------------------------------------------------------------ 小镇晶石台晶体档次（7 档宽区间 + 越长越偏紫）

    const val CRYSTAL_TIER_COUNT = 7

    data class CrystalTier(
        val index: Int,          // 1..7
        val nameZh: String,
        val rangeLabel: String,
        val minMinutes: Int,     // 含下界
        val maxMinutes: Int,     // 含上界（最后一档为 180+）
        val baseHue: Float
    )

    /** 7 个档次（原 5 档扩充 2 档）：低档时间切分更密，整体覆盖 1–180 分钟更宽区间，色相从青绿一路递进至深紫。 */
    val crystalTiers: List<CrystalTier> = listOf(
        CrystalTier(1, "微光青晶", "1–14 分钟", 1, 14, 166f),
        CrystalTier(2, "浅青晶", "15–21 分钟", 15, 21, 188f),
        CrystalTier(3, "湖蓝晶", "22–27 分钟", 22, 27, 213f),   // 25 分钟落此档（20 分钟在第 2 档，不再同档）
        CrystalTier(4, "星蓝晶", "28–39 分钟", 28, 39, 239f),
        CrystalTier(5, "靛紫晶", "40–59 分钟", 40, 59, 265f),
        CrystalTier(6, "紫晶", "60–89 分钟", 60, 89, 287f),
        CrystalTier(7, "深紫星晶", "90–180 分钟", 90, 180, 312f)
    )

    fun crystalTierIndexForMinutes(minutes: Int): Int = when {
        minutes < 15 -> 0
        minutes < 22 -> 1
        minutes < 28 -> 2
        minutes < 40 -> 3
        minutes < 60 -> 4
        minutes < 90 -> 5
        else -> 6
    }

    fun crystalTierForMinutes(minutes: Int): CrystalTier = crystalTiers[crystalTierIndexForMinutes(minutes)]

    /** 随时间严格单调递增的晶体色相（164° 青绿 → 316° 深紫，时间越长越偏紫，区间跨度拉大）。 */
    fun crystalHueForMinutes(minutes: Int): Float {
        val m = minutes.coerceAtLeast(1)
        return when {
            m < 15 -> 164f + (m - 1) * (6f / 14f)
            m < 22 -> 184f + (m - 15) * (6f / 7f)
            m < 28 -> 210f + (m - 22) * 1.0f
            m < 40 -> 236f + (m - 28) * 0.5f
            m < 60 -> 262f + (m - 40) * 0.3f
            m < 90 -> 284f + (m - 60) * 0.2f
            else -> 306f + (m - 90).coerceIn(0, 120) * 0.1f
        }
    }

    /** 三阶段比例：调谐 0–12%，共鸣 12%–85%，收束 85%–100%。 */
    fun phaseFor(elapsedSec: Int, totalSec: Int): ResonancePhase {
        if (totalSec <= 0 || elapsedSec >= totalSec) return ResonancePhase.INTEGRATION
        val e = elapsedSec.coerceAtLeast(0)
        return when {
            e < totalSec * 0.12 -> ResonancePhase.TUNING
            e < totalSec * 0.85 -> ResonancePhase.RESONANCE
            else -> ResonancePhase.INTEGRATION
        }
    }

    /** 12 秒一个循环：4 秒吸气 → 2 秒屏息 → 6 秒呼气。scale 用于呼吸光球的平滑缩放。 */
    fun breathCue(elapsedSec: Int): BreathCue {
        val pos = ((elapsedSec % 12) + 12) % 12
        val cycleP = pos / 12f
        return when (pos) {
            in 0..3 -> {
                val local = pos / 4f
                BreathCue("吸气", cycleP, 4 - pos, (0.65f + 0.35f * local).toFloat())
            }
            in 4..5 -> {
                val local = (pos - 4) / 2f
                BreathCue("屏息", cycleP, 6 - pos, (0.98f + 0.02f * local).toFloat())
            }
            else -> {
                val local = (pos - 6) / 6f
                BreathCue("呼气", cycleP, 12 - pos, (1f - 0.35f * local).toFloat())
            }
        }
    }

    /**
     * 心流指数（0–100）：
     * - 有效时长基础分（40 分钟拿满基础 56 分）；
     * - 纯度系数（沉浸/平稳/吃力）；
     * - 计划完成度调节（提前收尾按实际有效时长比例折算）；
     * - 自察回神韧性加分：前 4 次每次 +2.5（走神后成功拉回属于注意力训练成果），超过不额外刷分；
     * - 未处理硬切出扣分：每次 -4；主动放弃本次直接记 0 分（不凝结晶片）。
     */
    fun computeFlowScore(
        minutes: Int,
        plannedMinutes: Int,
        purity: FocusPurity,
        selfReturns: Int,
        unresolvedExits: Int = 0,
        abandoned: Boolean = false
    ): Int {
        if (abandoned || minutes <= 0) return 0
        val planned = plannedMinutes.coerceAtLeast(1)
        val completion = (minutes.toFloat() / planned).coerceIn(0f, 1f)
        val timeBase = (minutes * 1.4f).coerceAtMost(56f)
        val purityPart = (purity.factor * 26f).toFloat()
        val completionFactor = 0.7f + 0.3f * completion
        val resilience = (selfReturns.coerceIn(0, 4) * 2.5f)
        val penalty = unresolvedExits.coerceAtLeast(0) * 4f
        val raw = (timeBase + purityPart) * completionFactor + resilience - penalty
        return raw.roundToInt().coerceIn(1, 100)
    }

    fun buildShard(
        sessionId: Long,
        epochMs: Long,
        minutes: Int,
        plannedMinutes: Int,
        purity: FocusPurity,
        selfReturns: Int,
        unresolvedExits: Int = 0,
        anchor: String,
        outcome: String,
        notes: List<String>
    ): SpectrumShard? {
        val cleanMinutes = minutes.coerceAtLeast(0)
        val score = computeFlowScore(cleanMinutes, plannedMinutes, purity, selfReturns, unresolvedExits, abandoned = false)
        if (cleanMinutes <= 0 || score <= 0) return null
        val cleanAnchor = anchor.trim().ifBlank { "自由专注" }.take(120)
        val facets = 4 + score / 12 // 4..12
        val heightRatio = (0.52f + 0.48f * (cleanMinutes.coerceIn(1, 120) / 120f))
        val tierHue = crystalHueForMinutes(cleanMinutes)
        val purityShift = when (purity) {
            FocusPurity.DEEP -> 0f
            FocusPurity.STEADY -> -12f
            FocusPurity.STRUGGLE -> -46f
        }
        val hashShift = ((cleanAnchor.fold(0) { acc, c -> acc * 31 + c.code }) % 7 + 7) % 7 - 3
        val hue = (((tierHue + purityShift + hashShift * 0.5f) % 360f) + 360f) % 360f
        val bands = List(CRYSTAL_TIER_COUNT) { idx -> (((hue.toInt() + (idx - 3) * 12 + notes.size) % 360) + 360) % 360 }
        return SpectrumShard(
            id = "shard_$sessionId",
            epochMs = epochMs,
            minutes = cleanMinutes,
            plannedMinutes = plannedMinutes.coerceAtLeast(1),
            score = score,
            facets = facets,
            heightRatio = heightRatio,
            hue = hue,
            bandHues = bands,
            purityCode = purity.code,
            selfReturns = selfReturns.coerceAtLeast(0),
            anchor = cleanAnchor,
            outcome = outcome.trim().take(200),
            notes = notes.map { it.trim().take(120) }.filter { it.isNotEmpty() }.take(30)
        )
    }

    /** 把杂念清洗为适合放入日程的短标题。 */
    fun sanitizeNoteTitle(raw: String): String {
        val cleaned = raw.trim()
            .replace(Regex("\\s+"), " ")
            .removePrefix("我想").removePrefix("要记得").removePrefix("别忘了")
            .trim('，', '。', '、', ' ')
        return cleaned.take(60).ifBlank { "整理专注中记下的杂念" }
    }
}
