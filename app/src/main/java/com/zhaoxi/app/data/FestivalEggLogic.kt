package com.zhaoxi.app.data

/** 节日物件隐藏彩蛋纯逻辑（JVM 可单测）：框内真实可见满 2 秒解锁新物件，全部找齐一次性奖励 +10 工分。 */
object FestivalEggLogic {
    const val REVEAL_HOLD_MS = 2_000L
    const val COMPLETE_BONUS_COINS = 10

    fun groupKeyOf(festivalKey: String, dateIso: String): String = "$festivalKey@$dateIso"

    fun isAllFound(totalItems: Int, foundCount: Int): Boolean = totalItems > 0 && foundCount >= totalItems

    /** 可见停留推进：仅当物件框至少一半进入可视区域时累加，离开视野归零（保证连续存在/被看到满 2 秒）。 */
    fun advanceHold(currentMs: Long, visibleEnough: Boolean, frameMs: Long, holdMs: Long = REVEAL_HOLD_MS): Long {
        if (!visibleEnough || frameMs <= 0L) return 0L
        return (currentMs + frameMs).coerceAtMost(holdMs)
    }

    data class RevealOutcome(
        val isNewlyFound: Boolean,
        val foundCount: Int,
        val totalItems: Int,
        val bonusJustAwarded: Boolean,
        val allFound: Boolean
    )
}
