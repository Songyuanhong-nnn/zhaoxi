package com.zhaoxi.app.sync

import android.content.Context
import com.zhaoxi.app.state.ZhaoxiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * 云端资源节省调度（v2.29.2 更新为统一 3 小时同步）：
 * - 使用时长在本地按天累计记录（纯 SharedPreferences，零网络请求，未登录也记录）；
 * - 自动同步（排行榜工分/使用时长、云快照、设备心跳）与手动同步共享同一个 3 小时节流窗口，任何两类同步之间都至少间隔 3 小时；
 * - 21 点窗口函数保留仅作历史兼容查询，不再限制只有 21 点才能同步。
 */
object DailyCloudBatchUploader {
    const val DAILY_UPLOAD_HOUR = 21
    const val MIN_RETRY_GAP_MS = 3 * 60 * 1000L

    private const val PREFS = "zhaoxi_daily_upload"
    private const val KEY_LAST_DATE = "last_upload_date"
    private const val KEY_LAST_AT = "last_upload_at_ms"
    private const val KEY_LAST_ATTEMPT = "last_attempt_ms"
    private const val KEY_USAGE_BY_DAY = "usage_by_day_json"

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun lastUploadDate(ctx: Context): String = prefs(ctx).getString(KEY_LAST_DATE, "").orEmpty()
    fun lastUploadAtMs(ctx: Context): Long = prefs(ctx).getLong(KEY_LAST_AT, 0L)
    fun lastAttemptMs(ctx: Context): Long = prefs(ctx).getLong(KEY_LAST_ATTEMPT, 0L)

    /** 纯逻辑：只有晚上 21 点这一小时才算统一上传时段（21:00:00–21:59:59）。 */
    fun isDailyUploadWindow(now: LocalDateTime): Boolean = now.hour == DAILY_UPLOAD_HOUR

    /** 纯逻辑：距上次尝试/同步已满 3 小时（或从未同步）才触发自动上传；与手动同步共享 3 小时间隔。 */
    fun isDueForUpload(now: LocalDateTime, lastUploadDateIso: String, lastAttemptEpochMs: Long, nowEpochMs: Long = System.currentTimeMillis()): Boolean {
        if (lastAttemptEpochMs <= 0L) return true
        if (nowEpochMs < lastAttemptEpochMs) return true
        return nowEpochMs - lastAttemptEpochMs >= CoinSyncPolicy.SYNC_INTERVAL_MS
    }

    /** 本地按天累计使用时长（秒），纯本地持久化，绝不发网络请求。 */
    fun recordLocalUsage(ctx: Context, seconds: Long) {
        if (seconds <= 0L) return
        val today = LocalDate.now().toString()
        val p = prefs(ctx)
        val obj = runCatching { JSONObject(p.getString(KEY_USAGE_BY_DAY, "{}") ?: "{}") }.getOrElse { JSONObject() }
        obj.put(today, obj.optLong(today, 0L) + seconds)
        // 只保留最近 30 天的本地明细，防止存储无限增长
        val keys = obj.keys().asSequence().toList().sorted()
        for (k in keys.dropLast(30)) obj.remove(k)
        p.edit().putString(KEY_USAGE_BY_DAY, obj.toString()).apply()
    }

    /** 读取某一天本地累计的使用秒数（默认今天）。 */
    fun localUsageSecondsForDay(ctx: Context, dateIso: String = LocalDate.now().toString()): Long {
        val raw = prefs(ctx).getString(KEY_USAGE_BY_DAY, "{}") ?: "{}"
        return runCatching { JSONObject(raw).optLong(dateIso, 0L) }.getOrDefault(0L)
    }

    fun statusText(ctx: Context, now: LocalDateTime = LocalDateTime.now()): String {
        val lastAt = maxOf(lastUploadAtMs(ctx), CloudSyncExtras.lastFullSyncAtMs(ctx))
        val lastStr = if (lastAt > 0L) {
            val dt = java.time.Instant.ofEpochMilli(lastAt).atZone(java.time.ZoneId.systemDefault()).toLocalDateTime()
            dt.format(DateTimeFormatter.ofPattern("MM-dd HH:mm"))
        } else "尚未同步过"
        val todaySec = localUsageSecondsForDay(ctx, now.toLocalDate().toString())
        val localMin = todaySec / 60
        val cooldown = if (CloudSyncExtras.canRunCloudSyncNow(ctx)) "现在可同步" else CloudSyncExtras.remainingCloudSyncCooldownText(ctx)
        return "所有云端同步每 3 小时最多 1 次（$cooldown） · 上次 $lastStr · 今日本地累计使用 ${localMin} 分钟"
    }

    /**
     * 执行一次统一云端同步：受全局 3 小时节流门禁约束（手动/自动互斥），工分与排行榜工分一致对齐。
     */
    suspend fun uploadNow(ctx: Context, state: ZhaoxiState): String = withContext(Dispatchers.IO) {
        val appCtx = ctx.applicationContext
        if (!CloudSyncExtras.canRunCloudSyncNow(appCtx)) {
            return@withContext "云端同步每 3 小时最多 1 次，本次未发起网络请求（${CloudSyncExtras.remainingCloudSyncCooldownText(appCtx)}）"
        }
        val nowMs = System.currentTimeMillis()
        prefs(appCtx).edit().putLong(KEY_LAST_ATTEMPT, nowMs).apply()

        // 先做钱包工分与排行榜对齐上传（三处写同一工分数值）
        val scoreCoins = runCatching { CloudSyncExtras.syncWalletCoinsAndRank(appCtx, state) }.getOrNull()

        var syncMsg = ""
        var revoked = false
        if (CloudSyncExtras.autoSyncEnabled(appCtx)) {
            val r = runCatching { CloudSyncExtras.fullSyncNow(appCtx, state, force = true) }.getOrNull()
            if (r != null) {
                syncMsg = r.message
                revoked = r.remoteRevoked
            }
        } else {
            val alive = runCatching { CloudSyncExtras.heartbeatDevice(appCtx) }.getOrDefault(true)
            if (!alive) { revoked = true; syncMsg = "本设备已被远程下线" }
            CloudSyncExtras.markCloudSyncDone(appCtx)
        }

        val doneAt = System.currentTimeMillis()
        prefs(appCtx).edit()
            .putString(KEY_LAST_DATE, LocalDate.now().toString())
            .putLong(KEY_LAST_AT, doneAt)
            .apply()

        if (revoked) {
            CloudAuth.setSkipped(appCtx, true)
            return@withContext (if (syncMsg.isNotBlank()) syncMsg else "设备已被远程下线")
        }

        val coinText = if (scoreCoins != null) "工分已与云端排行榜同步为 $scoreCoins" else "工分同步本次未成功（下轮 3 小时后重试）"
        (if (syncMsg.isNotBlank()) "$coinText；$syncMsg" else coinText)
    }
}
