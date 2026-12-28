package com.zhaoxi.app.notify

import android.app.AlarmManager
import android.app.AppOpsManager
import android.app.PendingIntent
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.os.Build
import android.os.Process
import java.util.Calendar

/**
 * v2.7：屏幕使用提醒。
 * - 用户开启并授予「使用情况访问」后，每 15 分钟检查最近 1 小时；
 * - 游戏 / 视频 / 社交 / 图片类应用合计超过 30 分钟，就发一条通知提醒休息；
 * - 同一应用 2 小时内只提醒一次，不打扰。
 */
object UsageGuard {
    private const val PREFS = "zhaoxi_usage_guard"
    const val THRESHOLD_MIN = 30
    private const val REPEAT_MS = 10 * 60_000L

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    fun isEnabled(ctx: Context): Boolean = prefs(ctx).getBoolean("on", false)
    fun setEnabled(ctx: Context, on: Boolean) { prefs(ctx).edit().putBoolean("on", on).apply() }

    // v2.11：可配置 —— 每段娱乐阈值（分钟）/ 两次提醒冷却（分钟）/ 每日娱乐上限（分钟，0=关闭）
    fun thresholdMin(ctx: Context): Int = prefs(ctx).getInt("threshold_min", 30).coerceIn(5, 240)
    fun setThresholdMin(ctx: Context, v: Int) { prefs(ctx).edit().putInt("threshold_min", v.coerceIn(5, 240)).apply() }
    fun cooldownMin(ctx: Context): Int = prefs(ctx).getInt("cooldown_min", 120).coerceIn(15, 480)
    fun setCooldownMin(ctx: Context, v: Int) { prefs(ctx).edit().putInt("cooldown_min", v.coerceIn(15, 480)).apply() }
    fun dailyLimitMin(ctx: Context): Int = prefs(ctx).getInt("daily_limit_min", 0).coerceIn(0, 720)
    fun setDailyLimitMin(ctx: Context, v: Int) { prefs(ctx).edit().putInt("daily_limit_min", v.coerceIn(0, 720)).apply() }
    fun summary(ctx: Context): String {
        val th = thresholdMin(ctx); val cd = cooldownMin(ctx); val dl = dailyLimitMin(ctx)
        return "阈值 ${th} 分钟 · 冷却 ${cd} 分钟" + if (dl > 0) " · 每日上限 ${dl} 分钟" else " · 每日上限关闭"
    }

    fun hasPermission(ctx: Context): Boolean = runCatching {
        val ops = ctx.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
            ops.unsafeCheckOpNoThrow("android:get_usage_stats", Process.myUid(), ctx.packageName)
        else @Suppress("DEPRECATION") ops.checkOpNoThrow("android:get_usage_stats", Process.myUid(), ctx.packageName)
        mode == AppOpsManager.MODE_ALLOWED
    }.getOrDefault(false)

    fun schedule(ctx: Context) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(ctx, UsageGuardReceiver::class.java)
        val pi = PendingIntent.getBroadcast(ctx, 7301, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        if (!isEnabled(ctx) || !hasPermission(ctx)) { am.cancel(pi); return }
        am.setInexactRepeating(AlarmManager.ELAPSED_REALTIME_WAKEUP, android.os.SystemClock.elapsedRealtime() + REPEAT_MS, REPEAT_MS, pi)
    }

    /** 返回需要提醒的文案；不需要提醒时返回 null。 */
    fun check(ctx: Context): String? {
        if (!isEnabled(ctx) || !hasPermission(ctx)) return null
        val usm = ctx.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val end = System.currentTimeMillis()
        val thMin = thresholdMin(ctx)
        val windowMin = maxOf(60, thMin)
        val start = end - windowMin * 60_000L
        val events = runCatching { usm.queryEvents(start, end) }.getOrNull() ?: return null
        val perPkg = HashMap<String, Long>()
        var lastPkg: String? = null
        var lastTs = start
        val ev = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(ev)
            val resumed = ev.eventType == UsageEvents.Event.ACTIVITY_RESUMED ||
                (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q && ev.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND)
            val paused = ev.eventType == UsageEvents.Event.ACTIVITY_PAUSED ||
                (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q && ev.eventType == UsageEvents.Event.MOVE_TO_BACKGROUND)
            if (resumed) {
                lastPkg?.let { p -> perPkg[p] = (perPkg[p] ?: 0L) + (ev.timeStamp - lastTs).coerceAtLeast(0L) }
                lastPkg = ev.packageName; lastTs = ev.timeStamp
            } else if (paused) {
                if (ev.packageName == lastPkg) {
                    perPkg[lastPkg!!] = (perPkg[lastPkg] ?: 0L) + (ev.timeStamp - lastTs).coerceAtLeast(0L)
                    lastPkg = null
                }
            }
        }
        lastPkg?.let { p -> perPkg[p] = (perPkg[p] ?: 0L) + (end - lastTs).coerceAtLeast(0L) }
        // 过滤自己 / 桌面，并按应用类别挑出娱乐类
        val pm = ctx.packageManager
        var total = 0L; var topPkg = ""; var topMs = 0L
        perPkg.forEach { (pkg, ms) ->
            if (pkg == ctx.packageName || ms < 60_000L) return@forEach
            val ai = runCatching { pm.getApplicationInfo(pkg, 0) }.getOrNull() ?: return@forEach
            val cat = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) ai.category else ApplicationInfo.CATEGORY_UNDEFINED
            val entertainment = cat == ApplicationInfo.CATEGORY_GAME || cat == ApplicationInfo.CATEGORY_VIDEO ||
                cat == ApplicationInfo.CATEGORY_SOCIAL || cat == ApplicationInfo.CATEGORY_IMAGE || cat == ApplicationInfo.CATEGORY_AUDIO
            if (!entertainment) return@forEach
            total += ms
            if (ms > topMs) { topMs = ms; topPkg = pkg }
        }
        if (total < thMin * 60_000L || topPkg.isBlank()) return null
        val lastNotify = prefs(ctx).getLong("last_notify_$topPkg", 0L)
        if (end - lastNotify < cooldownMin(ctx) * 60_000L) return null
        val appName = runCatching { pm.getApplicationLabel(pm.getApplicationInfo(topPkg, 0)).toString() }.getOrNull() ?: "娱乐应用"
        prefs(ctx).edit().putLong("last_notify_$topPkg", end).apply()
        val mins = (total / 60_000L).toInt()
        val dl = dailyLimitMin(ctx)
        return "过去 $windowMin 分钟里，你在「${appName}」等娱乐类应用上花了 $mins 分钟（阈值 $thMin 分钟）。起来走两步、喝口水，把注意力拉回来。" +
            if (dl > 0) "今日娱乐上限：$dl 分钟。" else ""
    }
}

class UsageGuardReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        runCatching { UsageGuard.check(context) }.getOrNull()?.let { NotificationHelper.showUsageGuard(context, it) }
    }
}
