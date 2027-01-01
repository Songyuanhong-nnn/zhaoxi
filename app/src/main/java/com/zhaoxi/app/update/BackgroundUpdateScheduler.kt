package com.zhaoxi.app.update

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.content.FileProvider
import java.io.File
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * 后台自动更新（v2.28.1）：
 * - 基于系统原生 JobScheduler 周期调度（无需新增第三方库依赖，离线可编译）；
 * - 每 24 小时一次、仅非计量网络（Wi-Fi）下执行，持久化重启保留，失败按 30 分钟线性退避；
 * - 后台静默检查最新 Release，发现新版本自动在后台下载安装包（走直连 + akams 加速回退 + PK 头/大小/SHA-256 校验），
 *   下载完成后发送「点击立即安装」系统通知（点击直接拉起系统安装器），不弹窗打断用户当前操作；
 * - 设置页提供开关、状态显示与「已下载就绪包一键安装」。
 */
object BackgroundUpdateScheduler {
    const val JOB_ID = 318100
    const val PERIOD_MS = 24L * 60L * 60L * 1000L
    const val MIN_AUTO_GAP_MS = 4L * 60L * 60L * 1000L   // 4 小时内重复启动不重复打接口
    const val CHANNEL_ID = "zhaoxi_app_updates"
    const val NOTIF_ID = 318101

    private const val PREFS = "zhaoxi_bg_update"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_LAST_CHECK = "last_check_ms"
    private const val KEY_LAST_MSG = "last_msg"
    private const val KEY_READY_TAG = "ready_tag"
    private const val KEY_READY_PATH = "ready_path"

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isEnabled(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_ENABLED, true)
    fun lastCheckMs(ctx: Context): Long = prefs(ctx).getLong(KEY_LAST_CHECK, 0L)
    fun lastMessage(ctx: Context): String = prefs(ctx).getString(KEY_LAST_MSG, "").orEmpty()
    fun readyTag(ctx: Context): String = prefs(ctx).getString(KEY_READY_TAG, "").orEmpty()

    /** 纯逻辑：距上次后台自动检查是否超过最小间隔（含首次、时钟回拨保护）。 */
    fun isAutoCheckDue(enabled: Boolean, lastCheckMs: Long, nowMs: Long, minGapMs: Long = MIN_AUTO_GAP_MS): Boolean {
        if (!enabled) return false
        return lastCheckMs <= 0L || nowMs < lastCheckMs || nowMs - lastCheckMs >= minGapMs
    }

    fun ensureScheduled(ctx: Context) {
        if (!isEnabled(ctx)) return
        schedule(ctx)
    }

    fun schedule(ctx: Context) {
        val js = ctx.applicationContext.getSystemService(JobScheduler::class.java) ?: return
        val info = JobInfo.Builder(JOB_ID, ComponentName(ctx, BackgroundUpdateJobService::class.java))
            .setPeriodic(PERIOD_MS)
            .setPersisted(true)
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED)
            .setBackoffCriteria(30L * 60L * 1000L, JobInfo.BACKOFF_POLICY_LINEAR)
            .build()
        runCatching { js.schedule(info) }
    }

    fun cancel(ctx: Context) {
        val js = ctx.applicationContext.getSystemService(JobScheduler::class.java) ?: return
        runCatching { js.cancel(JOB_ID) }
    }

    fun setEnabled(ctx: Context, on: Boolean) {
        prefs(ctx).edit().putBoolean(KEY_ENABLED, on).apply()
        if (on) schedule(ctx) else {
            cancel(ctx)
            prefs(ctx).edit().putString(KEY_LAST_MSG, "后台自动更新已关闭").apply()
        }
    }

    /** 已下载并校验通过的待安装 APK（存在且非空才返回）。 */
    fun readyApkFile(ctx: Context): File? {
        val p = prefs(ctx).getString(KEY_READY_PATH, "").orEmpty()
        if (p.isBlank()) return null
        val f = File(p)
        return if (f.exists() && f.length() > 100 * 1024L) f else null
    }

    fun statusLine(ctx: Context): String {
        val enabled = isEnabled(ctx)
        val f = readyApkFile(ctx)
        val tag = readyTag(ctx)
        if (f != null && tag.isNotBlank() && UpdateChecker.isNewer(tag, UpdateChecker.currentVersion(ctx))) {
            return "新版本 v${tag.removePrefix("v")} 安装包已下载校验完成 · 点此立即安装"
        }
        val last = lastCheckMs(ctx)
        val timeStr = if (last > 0L) {
            Instant.ofEpochMilli(last).atZone(ZoneId.systemDefault()).toLocalDateTime().format(DateTimeFormatter.ofPattern("MM-dd HH:mm"))
        } else "尚未自动运行"
        val msg = lastMessage(ctx).ifBlank { "暂无记录" }
        return if (enabled) "已开启 · 仅 Wi-Fi 每 24 小时后台静默检查并下载更新包（上次 $timeStr：$msg）"
        else "已关闭（点右侧开关开启后台静默更新）"
    }

    /**
     * 后台或手动触发执行一次更新检查与静默下载：
     * - 检查最新正式 Release，若已是最新或网络失败只记录本地状态不打扰用户；
     * - 发现新版本时自动后台下载 APK（复用直连 + akams 加速回退、PK 头与 SHA-256 校验），下好后发「立即安装」系统通知。
     */
    suspend fun runOnce(ctx: Context, force: Boolean = false): String {
        val appCtx = ctx.applicationContext
        if (!force && !isAutoCheckDue(isEnabled(appCtx), lastCheckMs(appCtx), System.currentTimeMillis())) {
            return lastMessage(appCtx).ifBlank { "后台自动检查刚刚已运行过（4 小时内自动节流）" }
        }
        prefs(appCtx).edit().putLong(KEY_LAST_CHECK, System.currentTimeMillis()).apply()
        val cur = UpdateChecker.currentVersion(appCtx)
        return when (val r = UpdateChecker.checkAsync(cur, appCtx)) {
            is UpdateCheckResult.UpToDate -> {
                prefs(appCtx).edit().putString(KEY_LAST_MSG, "当前已是最新版 v$cur").apply()
                clearStaleReadyIfMatches(appCtx, "v$cur")
                "当前已是最新版 v$cur"
            }
            is UpdateCheckResult.Failure -> {
                prefs(appCtx).edit().putString(KEY_LAST_MSG, "检查失败（${r.message.take(24)}）").apply()
                "后台检查更新失败：${r.message}"
            }
            is UpdateCheckResult.Available -> {
                val rel = r.release
                prefs(appCtx).edit().putString(KEY_LAST_MSG, "发现新版 v${rel.version}，正在后台下载…").apply()
                val dl = UpdateChecker.downloadApk(appCtx, rel) { _ -> }
                dl.fold(
                    onSuccess = { f ->
                        prefs(appCtx).edit()
                            .putString(KEY_READY_TAG, rel.tag)
                            .putString(KEY_READY_PATH, f.absolutePath)
                            .putString(KEY_LAST_MSG, "v${rel.version} 已下载就绪待安装")
                            .apply()
                        postInstallReadyNotification(appCtx, rel, f)
                        "后台已下载 v${rel.version} 安装包并发送安装通知"
                    },
                    onFailure = { e ->
                        val m = "v${rel.version} 下载未完成（${(e.message ?: "网络错误").take(20)}）"
                        prefs(appCtx).edit().putString(KEY_LAST_MSG, m).apply()
                        m
                    }
                )
            }
        }
    }

    private fun clearStaleReadyIfMatches(ctx: Context, tag: String) {
        if (readyTag(ctx).equals(tag, ignoreCase = true)) {
            prefs(ctx).edit().remove(KEY_READY_TAG).remove(KEY_READY_PATH).apply()
        }
    }

    private fun ensureChannel(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        val ch = NotificationChannel(CHANNEL_ID, "应用更新下载", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "后台自动下载新版本安装包完成后的安装通知"
        }
        nm.createNotificationChannel(ch)
    }

    private fun postInstallReadyNotification(ctx: Context, rel: UpdateRelease, apkFile: File) {
        ensureChannel(ctx)
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", apkFile), "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val pi = PendingIntent.getActivity(
            ctx, NOTIF_ID, installIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(ctx, CHANNEL_ID)
            .setSmallIcon(com.zhaoxi.app.R.drawable.ic_notification)
            .setContentTitle("朝夕新版本 v${rel.version} 已下载")
            .setContentText("后台自动更新包已下载并完成校验，点击立即安装")
            .setStyle(NotificationCompat.BigTextStyle().bigText("朝夕 v${rel.version} 已在后台下载并校验完成，点击下方「立即安装」即可升级到最新版。"))
            .setAutoCancel(true)
            .setContentIntent(pi)
            .addAction(0, "立即安装", pi)
            .build()
        runCatching { ctx.getSystemService(NotificationManager::class.java)?.notify(NOTIF_ID, n) }
    }
}
