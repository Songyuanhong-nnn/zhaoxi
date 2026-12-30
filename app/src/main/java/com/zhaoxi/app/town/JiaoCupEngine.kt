package com.zhaoxi.app.town

import kotlin.random.Random

/**
 * 抛掷圣杯（掷筊 / 圣筊）纯逻辑引擎——中国传统民俗问卜，两片月牙形木筊杯。
 *
 * 民俗规则：
 * - 平面为阳（字面/平面朝上），凸面为阴（隆起背面朝上）；
 * - 一阴一阳（一正一反）= 「圣杯」（圣筊），大吉顺遂；
 * - 两面皆阳（两平面朝上）= 「笑杯」（笑筊），神明一笑，问题尚不清晰；
 * - 两面皆阴（两凸面朝上）= 「阴杯」（无杯/怒筊），时机未到，稍安勿躁。
 * 两片独立各 50% 概率：圣杯 50%，笑杯 25%，阴杯 25%。
 */
object JiaoCupEngine {

    const val COOLDOWN_MS = 15_000L
    const val BONUS_PER_SHENG = 3
    const val DAILY_BONUS_CAP = 9 // 每日最多通过圣杯获得 9 工分（前 3 次圣杯），防止刷分

    enum class JiaoOutcome(val code: String, val zh: String, val badge: String, val advice: String) {
        SHENG("sheng", "圣杯", "一阴一阳 · 诸事顺遂", "请示的事方向对路，大胆去推进就好；记得先把眼前第一步落地。"),
        XIAO("xiao", "笑杯", "双阳面 · 一笑而过", "现在信息还不太够，神明也在笑你着急。把事情再拆小一点，换个角度再问。"),
        YIN("yin", "阴杯", "双阴面 · 稍安勿躁", "时机还没成熟，先别急着手头硬冲。喝口水缓一缓，整理清楚再出发。")
    }

    data class CastResult(
        val accepted: Boolean,
        val reason: String,
        val outcome: JiaoOutcome?,
        val faceA: Boolean, // true = 平面(阳)朝上
        val faceB: Boolean,
        val coinBonus: Int,
        val dailyBonusAfter: Int,
        val remainingCooldownMs: Long
    )

    fun judge(flatUpA: Boolean, flatUpB: Boolean): JiaoOutcome = when {
        flatUpA != flatUpB -> JiaoOutcome.SHENG
        flatUpA && flatUpB -> JiaoOutcome.XIAO
        else -> JiaoOutcome.YIN
    }

    fun cooldownLeft(lastCastMs: Long, nowMs: Long): Long =
        (COOLDOWN_MS - (nowMs - lastCastMs)).coerceAtLeast(0L)

    fun cast(
        nowMs: Long,
        lastCastMs: Long,
        todayBonusEarned: Int,
        random: Random = Random.Default
    ): Pair<CastResult, Long> {
        val left = cooldownLeft(lastCastMs, nowMs)
        if (left > 0L) {
            return Pair(CastResult(false, "cooldown", null, true, true, 0, todayBonusEarned, left), lastCastMs)
        }
        val a = random.nextBoolean()
        val b = random.nextBoolean()
        val outcome = judge(a, b)
        val bonus = if (outcome == JiaoOutcome.SHENG && todayBonusEarned < DAILY_BONUS_CAP) BONUS_PER_SHENG else 0
        val after = (todayBonusEarned + bonus).coerceAtMost(DAILY_BONUS_CAP)
        return Pair(CastResult(true, "ok", outcome, a, b, bonus, after, COOLDOWN_MS), nowMs)
    }
}
