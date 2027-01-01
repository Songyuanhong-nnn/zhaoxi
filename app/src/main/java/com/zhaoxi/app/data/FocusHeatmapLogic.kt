package com.zhaoxi.app.data

import com.zhaoxi.app.focus.AttentionResonance
import com.zhaoxi.app.focus.SpectrumShard
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * 一周复盘专注热力图纯计算（不依赖 Compose / Android Graphics，JVM 单测可直接验证数值与色阶）。
 *
 * 两张热力视图的数据来源：
 * 1) 星期 × 时段 热力矩阵：由本周心流晶片（SpectrumShard.epochMs + minutes）落到 5 个时段 × 7 天格子累加；
 * 2) 每日晶石色阶热力带：每天专注总分钟映射到 AttentionResonance 9 档晶石色相（0 分钟显示浅灰空色）。
 */
object FocusHeatmapLogic {
    const val SLOT_COUNT = 5
    const val DAY_COUNT = 7

    val slotShortLabels: List<String> = listOf("早晨", "上午", "午后", "傍晚", "夜晚")
    val slotRangeLabels: List<String> = listOf("5–9时", "9–12时", "12–17时", "17–20时", "20–5时")
    val dayShortLabels: List<String> = listOf("一", "二", "三", "四", "五", "六", "日")

    fun slotIndexForHour(hour: Int): Int = when (hour) {
        in 5..8 -> 0
        in 9..11 -> 1
        in 12..16 -> 2
        in 17..19 -> 3
        else -> 4 // 20–23 与 0–4 归为夜晚
    }

    data class HeatmapData(
        val weekStart: LocalDate,
        val slotMinutes: List<List<Int>>,   // SLOT_COUNT 行 × DAY_COUNT 列
        val dayTotals: List<Int>,           // 7 天每日分钟（优先 dayMinutes 官方记录，缺失时用 shards 汇总）
        val dayHues: List<Float>,           // 7 天对应晶石色相（当日为 0 时仅为占位）
        val maxSlotMinutes: Int,            // 单格最大分钟（至少为 1 防止除零）
        val peakLabel: String?,             // 如「周四 · 午后 最热（75 分钟）」
        val totalMinutes: Int,              // 本周总分钟
        val activeDays: Int,                // 有专注天数
        val tierShardCounts: List<Int>      // 9 档晶石各自的晶片颗数
    )

    fun build(
        shards: List<SpectrumShard>,
        dayMinutes: Map<String, Int>,
        weekStart: LocalDate,
        zone: ZoneId = ZoneId.systemDefault()
    ): HeatmapData {
        val grid = Array(SLOT_COUNT) { IntArray(DAY_COUNT) }
        val shardDaySum = IntArray(DAY_COUNT)
        val tierCounts = IntArray(AttentionResonance.CRYSTAL_TIER_COUNT)
        val weekEnd = weekStart.plusDays(6)
        for (s in shards) {
            val zdt = Instant.ofEpochMilli(s.epochMs).atZone(zone)
            val d = zdt.toLocalDate()
            if (d.isBefore(weekStart) || d.isAfter(weekEnd)) continue
            val col = (d.toEpochDay() - weekStart.toEpochDay()).toInt().coerceIn(0, DAY_COUNT - 1)
            val row = slotIndexForHour(zdt.hour)
            val m = s.minutes.coerceAtLeast(0)
            grid[row][col] += m
            shardDaySum[col] += m
            val tierIdx = AttentionResonance.crystalTierIndexForMinutes(m)
            if (tierIdx in tierCounts.indices) tierCounts[tierIdx]++
        }
        val totals = (0 until DAY_COUNT).map { i ->
            val ds = weekStart.plusDays(i.toLong()).toString()
            dayMinutes[ds]?.takeIf { it > 0 } ?: shardDaySum[i]
        }
        val hues = totals.map { if (it > 0) AttentionResonance.crystalHueForMinutes(it) else 0f }
        val maxSlot = grid.maxOf { row -> row.max() }.coerceAtLeast(1)
        var peakText: String? = null
        var peakVal = 0
        for (r in 0 until SLOT_COUNT) {
            for (c in 0 until DAY_COUNT) {
                if (grid[r][c] > peakVal) {
                    peakVal = grid[r][c]
                    peakText = "${dayShortLabels[c]} · ${slotShortLabels[r]} 最热（${peakVal} 分钟）"
                }
            }
        }
        val rowLists = (0 until SLOT_COUNT).map { r -> (0 until DAY_COUNT).map { c -> grid[r][c] } }
        return HeatmapData(
            weekStart = weekStart,
            slotMinutes = rowLists,
            dayTotals = totals,
            dayHues = hues,
            maxSlotMinutes = maxSlot,
            peakLabel = peakText,
            totalMinutes = maxOf(totals.sum(), shardDaySum.sum()),
            activeDays = totals.count { it > 0 },
            tierShardCounts = tierCounts.toList()
        )
    }

    /** 热力格底色（ARGB Int，纯位运算无 Android 依赖）：0 为浅灰，非 0 按 浅青 → 湖蓝 → 深紫 递进。 */
    fun heatColorArgb(value: Int, maxValue: Int): Int {
        if (value <= 0) return 0xFFF1F5F9.toInt()
        val t = (value.toFloat() / maxValue.coerceAtLeast(1)).coerceIn(0.08f, 1f)
        return when {
            t < 0.5f -> lerpArgb(0xFFB8F0DE.toInt(), 0xFF4FB3E8.toInt(), t / 0.5f)
            else -> lerpArgb(0xFF4FB3E8.toInt(), 0xFF6B2CA8.toInt(), (t - 0.5f) / 0.5f)
        }
    }

    /** 热力格文字色：深底色上用白字，浅底色上用深 slate 字，保证高对比。 */
    fun heatTextColorArgb(value: Int, maxValue: Int): Int {
        if (value <= 0) return 0xFF94A3B8.toInt()
        val t = value.toFloat() / maxValue.coerceAtLeast(1)
        return if (t >= 0.55f) 0xFFFFFFFF.toInt() else 0xFF102A43.toInt()
    }

    private fun lerpArgb(a: Int, b: Int, f: Float): Int {
        val u = f.coerceIn(0f, 1f)
        val ar = (a shr 16) and 0xFF; val ag = (a shr 8) and 0xFF; val ab = a and 0xFF
        val br = (b shr 16) and 0xFF; val bg = (b shr 8) and 0xFF; val bb = b and 0xFF
        val r = (ar + (br - ar) * u).toInt()
        val g = (ag + (bg - ag) * u).toInt()
        val bl = (ab + (bb - ab) * u).toInt()
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or bl
    }

    /** 色相角（度）转不透明 ARGB（S=0.62, V=0.88 纯公式计算，便于 JVM 单测）。 */
    fun hsvToArgb(hueDeg: Float, s: Float = 0.62f, v: Float = 0.88f): Int {
        val h = ((hueDeg % 360f) + 360f) % 360f
        val c = v * s
        val x = c * (1f - kotlin.math.abs(((h / 60f) % 2f) - 1f))
        val m = v - c
        val (r1, g1, b1) = when {
            h < 60f -> Triple(c, x, 0f)
            h < 120f -> Triple(x, c, 0f)
            h < 180f -> Triple(0f, c, x)
            h < 240f -> Triple(0f, x, c)
            h < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        return (0xFF shl 24) or (((r1 + m) * 255f).toInt().coerceIn(0, 255) shl 16) or
            (((g1 + m) * 255f).toInt().coerceIn(0, 255) shl 8) or (((b1 + m) * 255f).toInt().coerceIn(0, 255))
    }
}
