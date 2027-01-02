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
 * 云端资源节省调度（v2.28.0）：
 * - 使用时长在本地按天累计记录（纯 SharedPreferences，零网络请求，未登录也记录）；
 * - 排行榜分数/使用时长、自动全量云同步、设备心跳等「自动上传云端的数据」统一收口到
 *   每天晚上 21:00–21:59 这一个时段统一批量同步一次（每天最多成功一次），避免高频请求占用云端资源；
 * - 用户手动点击「立即同步 / 保存资料并同步 / 提交建议」仍即时执行，仍即时执行（工分按两端最大值对账；完整数据全量同步遵循 5 小时间隔）。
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

    /** 纯逻辑：位于 21 点窗口内、今天尚未成功统一上传、且距上次尝试超过节流间隔才触发。 */
    fun isDueForUpload(now: LocalDateTime, lastUploadDateIso: String, lastAttemptEpochMs: Long, nowEpochMs: Long = System.currentTimeMillis()): Boolean {
        if (!isDailyUploadWindow(now)) return false
        if (now.toLocalDate().toString() == lastUploadDateIso) return false
        if (lastAttemptEpochMs > 0L && nowEpochMs - lastAttemptEpochMs in 0 until MIN_RETRY_GAP_MS) return false
        return true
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
        val lastAt = lastUploadAtMs(ctx)
        val lastStr = if (lastAt > 0L) {
            val dt = java.time.Instant.ofEpochMilli(lastAt).atZone(java.time.ZoneId.systemDefault()).toLocalDateTime()
            dt.format(DateTimeFormatter.ofPattern("MM-dd HH:mm"))
        } else "今天尚未上传"
        val todaySec = localUsageSecondsForDay(ctx, now.toLocalDate().toString())
        val localMin = todaySec / 60
        return when {
            isDailyUploadWindow(now) && lastUploadDate(ctx) != now.toLocalDate().toString() -> "正在进入今晚 21:00 统一同步窗口 · 今日已本地记录使用 ${localMin} 分钟"
            lastUploadDate(ctx) == now.toLocalDate().toString() -> "今晚已统一上传过 · 上次 $lastStr · 今日本地使用 ${localMin} 分钟"
            else -> "今晚 21:00 统一同步（当前本地累计使用 ${localMin} 分钟） · 上次 $lastStr"
        }
    }

    /**
     * 执行一次晚间 21:00 统一同步：工分最大值对账/排行榜分数/使用时长 + 云同步（若开启）或设备心跳（若未开全量）。
     * 全部无致命异常后标记当天已上传；若云端吊销设备则同步本地跳过状态。
     */
    suspend fun uploadNow(ctx: Context, state: ZhaoxiState): String = withContext(Dispatchers.IO) {
        val appCtx = ctx.applicationContext
        val nowMs = System.currentTimeMillis()
        prefs(appCtx).edit().putLong(KEY_LAST_ATTEMPT, nowMs).apply()

        val scoreOk = runCatching {
            CloudAuth.syncScore(
                appCtx,
                CloudAuth.boardName(appCtx).ifBlank { state.data.name },
                state.data.focus.earned.toLong(),
                CloudAuth.usageSec(appCtx),
                state.data.focus.minutes.toLong(),
                stage = state.data.profile.stage
            )
        }.getOrDefault(false)

        var syncMsg = ""
        var revoked = false
        if (CloudSyncExtras.autoSyncEnabled(appCtx)) {
            val r = runCatching { CloudSyncExtras.fullSyncNow(appCtx, state, force = false) }.getOrNull()
            if (r != null) {
                syncMsg = r.message
                revoked = r.remoteRevoked
            }
        } else {
            val alive = runCatching { CloudSyncExtras.heartbeatDevice(appCtx) }.getOrDefault(true)
            if (!alive) { revoked = true; syncMsg = "本设备已被远程下线" }
        }

        if (revoked) {
            CloudAuth.setSkipped(appCtx, true)
            prefs(appCtx).edit().putString(KEY_LAST_DATE, LocalDate.now().toString()).putLong(KEY_LAST_AT, System.currentTimeMillis()).apply()
            return@withContext (if (syncMsg.isNotBlank()) syncMsg else "设备已被远程下线")
        }

        // 标记今天已完成 21:00 统一上传（本地数据已全部推送或尝试推送合并，避免 21 点窗口内反复写云端）
        prefs(appCtx).edit()
            .putString(KEY_LAST_DATE, LocalDate.now().toString())
            .putLong(KEY_LAST_AT, System.currentTimeMillis())
            .apply()

        val scorePart = if (scoreOk) "使用时长与排行榜已统一上传" else "排行榜分数已记录待下次同步"
        (if (syncMsg.isNotBlank()) "$scorePart；$syncMsg" else "$scorePart（多设备全量自动同步已按设置跳过，可手动点立即同步）")
    }
}
