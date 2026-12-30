package com.zhaoxi.app.town

/**
 * 套圈小游戏纯逻辑引擎（与 UI 动画解耦，便于单测）。
 *
 * 改造要点（针对旧版「摆针靠运气、落点假画、每 30ms 重组整弹窗、免费无限刷工分」）：
 * - 手动拖拽/点按跟手瞄准 + 实时地面落点预览圈（所见即所得）；
 * - 抛物线轨迹终点精确等于判定落点（不再乱飞）；
 * - 两排 6 件立体奖品，不同奖品不同命中半径与纪念价值；
 * - 本局已套中的奖品不会重复中奖；
 * - 每日工分奖励有上限（防无限刷工分），超上限后给纪念贴纸不给工分；
 * - 飞圈未落地前重复触发 throw 直接拒绝（幂等锁）。
 */
object RingTossEngine {

    const val THROWS_PER_ROUND = 5
    const val DAILY_COIN_CAP = 24
    const val FLIGHT_DURATION_MS = 760L

    data class Prize(
        val id: String,
        val name: String,
        val emoji: String,
        val xFrac: Float,
        val row: Int,          // 0 = 后排（远，奖励高），1 = 前排（近，易中）
        val coinScore: Int,
        val radiusFrac: Float, // 命中半宽容忍度（占场地宽度比例）
        val colorHex: Long
    )

    // 前后两排错位摆放（相邻命中区间互不重叠，避免一维瞄准时上下对齐永远只能套到后排）
    val prizes: List<Prize> = listOf(
        Prize("crystal_ball", "星砂水晶球", "🔮", 0.22f, 0, 10, 0.035f, 0xFF6C63FF),
        Prize("music_box", "小八音盒", "🎁", 0.51f, 0, 12, 0.035f, 0xFFE0568F),
        Prize("koi_plush", "锦鲤玩偶", "🐟", 0.80f, 0, 10, 0.035f, 0xFFE8563F),
        Prize("plant", "小盆栽", "🪴", 0.36f, 1, 5, 0.045f, 0xFF3B9C6E),
        Prize("pinwheel", "七彩风车", "🎡", 0.65f, 1, 6, 0.045f, 0xFFE8A31C),
        Prize("cat_cup", "小猫陶杯", "🐱", 0.89f, 1, 5, 0.045f, 0xFFB9803F)
    )

    fun clampAim(xFrac: Float): Float = xFrac.coerceIn(0.08f, 0.92f)

    /** 目标奖品在屏幕高度比例（0 底栏地面线 → 越大越靠近上方后排）。 */
    fun prizeGroundYFrac(p: Prize): Float = if (p.row == 0) 0.52f else 0.74f

    /** 抛物线插值：p=0 起点，p=1 精确到达终点地面，弧线最高点在 mid。 */
    fun arcPoint(p: Float, startX: Float, startY: Float, endX: Float, endY: Float, liftPx: Float): Pair<Float, Float> {
        val t = p.coerceIn(0f, 1f)
        val x = startX + (endX - startX) * t
        val linearY = startY + (endY - startY) * t
        val arc = 4f * t * (1f - t) * liftPx
        return Pair(x, linearY - arc)
    }

    /** 判定落点命中哪个尚未套走的奖品；未命中返回 null。 */
    fun judgeLanding(landingXFrac: Float, wonIds: Set<String>): Prize? {
        val lx = landingXFrac.coerceIn(0f, 1f)
        var best: Prize? = null
        var bestDist = Float.MAX_VALUE
        for (pr in prizes) {
            if (pr.id in wonIds) continue
            val d = kotlin.math.abs(lx - pr.xFrac)
            if (d <= pr.radiusFrac && d < bestDist) {
                best = pr
                bestDist = d
            }
        }
        return best
    }

    /** 每日工分封顶：返回本次实际可发工分。 */
    fun coinRewardCapped(prize: Prize?, dailyCoinsAlready: Int): Int {
        if (prize == null) return 0
        val remain = (DAILY_COIN_CAP - dailyCoinsAlready).coerceAtLeast(0)
        return prize.coinScore.coerceAtMost(remain)
    }

    data class ThrowSession(
        val throwsLeft: Int = THROWS_PER_ROUND,
        val wonIds: Set<String> = emptySet(),
        val earnedCoinsThisRound: Int = 0,
        val flying: Boolean = false
    ) {
        /** 抛出一次：飞行中或没有圈时拒绝（幂等）。 */
        fun beginThrow(): Pair<ThrowSession, Boolean> {
            if (flying || throwsLeft <= 0) return Pair(this, false)
            return Pair(copy(flying = true), true)
        }

        /** 落地结算：减少圈数、记录奖品与工分（受每日封顶约束）。 */
        fun settleLanding(landingXFrac: Float, dailyCoinsAlready: Int): Pair<ThrowSession, SettleResult> {
            if (!flying || throwsLeft <= 0) return Pair(this, SettleResult(null, 0))
            val hit = judgeLanding(landingXFrac, wonIds)
            val coin = coinRewardCapped(hit, dailyCoinsAlready)
            val nextWon = if (hit != null) wonIds + hit.id else wonIds
            val next = copy(
                throwsLeft = throwsLeft - 1,
                wonIds = nextWon,
                earnedCoinsThisRound = earnedCoinsThisRound + coin,
                flying = false
            )
            return Pair(next, SettleResult(hit, coin))
        }

        fun canRestart(): Boolean = !flying && throwsLeft <= 0
        fun restart(): ThrowSession = if (canRestart()) ThrowSession() else this
    }

    data class SettleResult(val prize: Prize?, val coinsGiven: Int)
}
