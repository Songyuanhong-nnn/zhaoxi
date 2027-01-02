package com.zhaoxi.app.sync

/**
 * 工分与云端信息同步策略（v2.29.0，纯函数可单测）：
 * - 工分钱包余额（focus.coins）同步规则：比较本地与云端，两端统一取最大值 max(local, cloud)；
 * - 每次手动点「同步」都立即执行轻量工分 max 对账（小请求、即时生效）；
 * - 完整信息（昵称头像、工分、时间统计、任务日程快照）每晚 21:00–21:59 自动同步一次，
 *   或用户手动每满 5 小时同步一次（5 小时内重复手动点只做工分对账并提示剩余冷却时间）。
 */
object CoinSyncPolicy {
    const val DAILY_SYNC_HOUR = 21
    const val MANUAL_FULL_SYNC_INTERVAL_MS = 5L * 60L * 60L * 1000L

    fun mergeCoinsMax(localCoins: Int, remoteCoins: Int): Int =
        maxOf(localCoins.coerceAtLeast(0), remoteCoins.coerceAtLeast(0))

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
        if (canDoFullManualSync(nowMs, lastFullSyncMs)) return "现在即可手动全量同步，或等今晚 21:00 自动同步"
        val nextMs = lastFullSyncMs + MANUAL_FULL_SYNC_INTERVAL_MS
        return "下次可全量同步时间约 ${formatter(nextMs)}（今晚 21:00 也会自动同步）"
    }
}
