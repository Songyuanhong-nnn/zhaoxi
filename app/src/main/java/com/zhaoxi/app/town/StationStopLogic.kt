package com.zhaoxi.app.town

import kotlin.math.abs

/**
 * 朝夕火车站「准点进站」小游戏纯逻辑（替代原来花 8 工分买明信片再返 10 工分的倒赚收集）：
 * 列车进站时玩家在车头进入绿色准点区间按下刹车，按车头与站牌中心偏差给星与工分（有每日上限防刷）。
 */
object StationStopLogic {
    /** 准点停车中心（占站台轨道宽比例 0..1）。 */
    const val TARGET_CENTER = 0.62f
    const val DAILY_COIN_CAP = 30

    data class StopResult(
        val headFrac: Float,
        val deviationMeters: Float,
        val stars: Int,
        val title: String,
        val detail: String,
        val baseCoins: Int,
        val coinsGiven: Int
    )

    /** 把比例偏差换算成「米」展示（站台有效长度按 120 米示意），保证纯函数可单测。 */
    fun deviationMeters(headFrac: Float): Float = abs(headFrac.coerceIn(0f, 1f) - TARGET_CENTER) * 120f

    fun evaluateStop(headFrac: Float, dailyCoinsAlready: Int): StopResult {
        val x = headFrac.coerceIn(0f, 1f)
        val dev = deviationMeters(x)
        val (stars, base, title) = when {
            dev <= 0.8f -> Triple(3, 10, "完美对标停车")
            dev <= 2.4f -> Triple(2, 6, "准点停靠")
            dev <= 4.8f -> Triple(1, 3, "小幅偏差，安全进站")
            else -> Triple(0, 0, if (x < TARGET_CENTER) "停早了，还没到站台标线" else "刹晚了，冲过准点框啦")
        }
        val remainCap = (DAILY_COIN_CAP - dailyCoinsAlready).coerceAtLeast(0)
        val given = base.coerceAtMost(remainCap)
        val detail = when {
            stars == 0 -> "让车头停进绿色准点框（中心标尺 62% 处）就能拿星。"
            given == 0 -> "停得很准！今日站台奖励工分已达 $DAILY_COIN_CAP 上限，纯练手也很棒。"
            else -> "车头距站牌中心偏差 %.1f 米，获得 %d 颗站台星，工分 +%d。".format(dev, stars, given)
        }
        return StopResult(x, dev, stars, title, detail, base, given)
    }
}
