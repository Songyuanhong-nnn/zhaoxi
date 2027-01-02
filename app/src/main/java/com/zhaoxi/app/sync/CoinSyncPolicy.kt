package com.zhaoxi.app.sync

/**
 * 工分与云端信息同步策略（v2.29.2，纯函数可单测）：
 * - 工分口径统一为专注 section 显示的钱包可用工分 focus.coins（不再用累计获得 earned 充当排行榜工分）；
 * - 同步时比较本机钱包工分、云端排行榜 rank_scores.points 与云端资料 focus_coins，取最大值后把本地与云端全部写成同一个数；
 * - 所有云端同步（手动立即同步、自动定时同步、工分对账、排行榜上传、资料保存同步）统一限制每 3 小时最多 1 次。
 */
object CoinSyncPolicy {
    const val DAILY_SYNC_HOUR = 21
    const val SYNC_INTERVAL_MS = 3L * 60L * 60L * 1000L
    const val MANUAL_FULL_SYNC_INTERVAL_MS = SYNC_INTERVAL_MS

    fun mergeCoinsMax(localCoins: Int, remoteCoins: Int): Int =
        maxOf(localCoins.coerceAtLeast(0), remoteCoins.coerceAtLeast(0))

    /** 三处云端/本地工分候选取最大值（负值视为无记录不参与）。 */
    fun mergeWalletCandidates(localCoins: Int, rankPoints: Int, profileCoins: Int, snapCoins: Int = -1): Int {
        var m = localCoins.coerceAtLeast(0)
        if (rankPoints >= 0) m = maxOf(m, rankPoints)
        if (profileCoins >= 0) m = maxOf(m, profileCoins)
        if (snapCoins >= 0) m = maxOf(m, snapCoins)
        return m
    }

    fun canDoFullManualSync(nowMs: Long, lastFullSyncMs: Long): Boolean =
        lastFullSyncMs <= 0L || nowMs - lastFullSyncMs >= MANUAL_FULL_SYNC_INTERVAL_MS || nowMs < lastFullSyncMs

    fun remainingCooldownMs(nowMs: Long, lastFullSyncMs: Long): Long {
        if (lastFullSyncMs <= 0L) return 0L
        return (MANUAL_FULL_SYNC_INTERVAL_MS - (nowMs - lastFullSyncMs)).coerceAtLeast(0L)
    }

    fun formatCooldownZh(remainMs: Long): String {
        val totalMin = ((remainMs + 59_999L) / 60_000L).coerceAtLeast(1L)
        val h = totalMin / 60L
        val m = totalMin % 60L
        return when {
            h > 0L && m > 0L -> "${h} 小时 ${m} 分钟"
            h > 0L -> "${h} 小时"
            else -> "${m} 分钟"
        }
    }

    fun nextFullSyncHint(nowMs: Long, lastFullSyncMs: Long, formatter: (Long) -> String): String {
        if (canDoFullManualSync(nowMs, lastFullSyncMs)) return "现在即可同步（所有云端同步每 3 小时最多 1 次）"
        val nextMs = lastFullSyncMs + MANUAL_FULL_SYNC_INTERVAL_MS
        return "下次可同步时间约 ${formatter(nextMs)}（所有云端同步每 3 小时最多 1 次）"
    }
}
