package com.zhaoxi.app.focus

/**
 * 晶石「按时长染色 + 每日磨损、约 7 天消散」纯逻辑策略（JVM 可单测）。
 *
 * - 颜色：晶石色相严格等于产生它的专注时长对应档位色相（crystalHueForMinutes(minutes)），不受纯度/锚点哈希偏移；
 *   读取旧数据时也按时长重染，保证「颜色就是那次时长的颜色」。
 * - 寿命与磨损：从凝成时刻 epochMs 起连续磨损，寿命 LIFESPAN_MS = 7 天；每天肉眼可见透明度降低、体积微缩、饱和度略降并出现风化裂纹，
 *   满 7 天（age >= 7 * 24h）自然消散不再出现在晶石台/晶石架/数量统计中。
 * - 非破坏性：只过滤展示层晶石列表，不清除底层专注分钟与热力图统计记录。
 */
object CrystalWearPolicy {
    const val LIFESPAN_DAYS = 7L
    const val DAY_MS = 24L * 3600L * 1000L
    const val LIFESPAN_MS = LIFESPAN_DAYS * DAY_MS

    fun ageMs(epochMs: Long, nowMs: Long): Long = (nowMs - epochMs).coerceAtLeast(0L)

    fun isExpired(epochMs: Long, nowMs: Long): Boolean = ageMs(epochMs, nowMs) >= LIFESPAN_MS

    /** 0.0（刚凝成）→ 1.0（满 7 天消散）连续磨损度。 */
    fun wearFraction(epochMs: Long, nowMs: Long): Float =
        (ageMs(epochMs, nowMs).toDouble() / LIFESPAN_MS.toDouble()).coerceIn(0.0, 1.0).toFloat()

    /** 已磨损经过的完整天数（存活期间 0..6）。 */
    fun completedDays(epochMs: Long, nowMs: Long): Int = (ageMs(epochMs, nowMs) / DAY_MS).toInt().coerceIn(0, 6)

    /** 剩余可摆放天数（向上取整，1..7；过期为 0）。 */
    fun remainingDays(epochMs: Long, nowMs: Long): Int {
        if (isExpired(epochMs, nowMs)) return 0
        return (LIFESPAN_DAYS - completedDays(epochMs, nowMs)).toInt().coerceIn(1, 7)
    }

    /** 随磨损递减的显示不透明度（1.0 → 0.30）。 */
    fun alphaFactor(wear: Float): Float = (1f - 0.70f * wear.coerceIn(0f, 1f)).coerceIn(0.25f, 1f)

    /** 随磨损微缩的缩放比（1.0 → 0.84）。 */
    fun scaleFactor(wear: Float): Float = (1f - 0.16f * wear.coerceIn(0f, 1f)).coerceIn(0.8f, 1f)

    /** 风化裂纹条数（第 1 天 0 条、约第 2 天起逐渐出现，临消散前最多 5 条）。 */
    fun crackCount(wear: Float): Int = (wear.coerceIn(0f, 1f) * 5.8f).toInt().coerceIn(0, 5)

    fun wearStatusLabel(epochMs: Long, nowMs: Long): String {
        if (isExpired(epochMs, nowMs)) return "已消散"
        val rem = remainingDays(epochMs, nowMs)
        val pct = (wearFraction(epochMs, nowMs) * 100f).toInt()
        return if (pct < 2) "崭新 · 可存约 7 天" else "第 ${completedDays(epochMs, nowMs) + 1}/7 天 · 剩约 $rem 天消散"
    }

    /** 按时长重染晶石色相与色带（纯函数，不改 facets/heightRatio 等其它数据维度）。 */
    fun recolorByDuration(shard: SpectrumShard): SpectrumShard {
        val h = AttentionResonance.crystalHueForMinutes(shard.minutes)
        val bands = AttentionResonance.bandHuesForDuration(shard.minutes)
        return if (kotlin.math.abs(shard.hue - h) < 0.001f && shard.bandHues == bands) shard
        else shard.copy(hue = h, bandHues = bands)
    }

    /** 从持久化原始 JSON 列表取出当前仍存活的晶石（过滤满 7 天消散者）并统一按时长染色。 */
    fun visibleShards(rawList: List<String>, nowMs: Long): List<SpectrumShard> =
        SpectrumShard.decodeList(rawList)
            .filterNot { isExpired(it.epochMs, nowMs) }
            .map { recolorByDuration(it) }
}
