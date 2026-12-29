package com.zhaoxi.app.clue

import android.app.PendingIntent
import android.content.Intent
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import java.util.concurrent.ConcurrentHashMap

/**
 * 通知栏行程线索监听（必须用户在系统「通知使用权」里主动授权，且在朝夕里打开监听开关后才工作）。
 * 全程只在本机内存做关键词与时间模式匹配，绝不上传通知内容、绝不自动写入日程：
 * 命中线索时只发一条本地「可能行程」确认通知，用户点进去在弹窗里确认「加入日程」才会入库。
 */
class ZhaoxiNotificationListener : NotificationListenerService() {
    companion object {
        const val ACTION_CLUE_CONFIRM = "com.zhaoxi.app.action.CLUE_CONFIRM"
        const val ACTION_CLUE_LIVE = "com.zhaoxi.app.action.CLUE_LIVE"
        const val EXTRA_CLUE_TEXT = "clue_text"
        const val EXTRA_CLUE_SOURCE = "clue_source"
        const val EXTRA_CLUE_SOURCE_LABEL = "clue_source_label"
        private val recentHashes = ConcurrentHashMap<String, Long>()
        @Volatile var appInForeground: Boolean = false
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val info = sbn ?: return
        runCatching {
            val prefs = getSharedPreferences("zhaoxi_clue_prefs", MODE_PRIVATE)
            if (!prefs.getBoolean("notif_clue_enabled", false)) return
            if (info.packageName == packageName) return
            if (info.isOngoing) return
            val n = info.notification ?: return
            val extras = n.extras ?: return
            val title = extras.getCharSequence("android.title")?.toString().orEmpty().trim()
            val body = extras.getCharSequence("android.bigText")?.toString().orEmpty()
                .ifBlank { extras.getCharSequence("android.text")?.toString().orEmpty() }.trim()
            val combined = (title + "\n" + body).trim()
            if (!ScheduleClue.looksLikeScheduleClue(info.packageName, combined)) return

            // 本地 30 分钟同文去重，防止同一条消息反复弹通知
            val hash = (title + "|" + body.take(60)).hashCode().toString()
            val now = System.currentTimeMillis()
            val last = recentHashes[hash] ?: 0L
            if (now - last < 30 * 60_000L) return
            recentHashes[hash] = now

            val srcLabel = ScheduleClue.sourceLabelFor(info.packageName)
            val liveIntent = Intent(ACTION_CLUE_LIVE).apply {
                setPackage(packageName)
                putExtra(EXTRA_CLUE_TEXT, combined.take(400))
                putExtra(EXTRA_CLUE_SOURCE, info.packageName)
                putExtra(EXTRA_CLUE_SOURCE_LABEL, srcLabel)
            }
            runCatching { sendBroadcast(liveIntent) }
            if (appInForeground) return // 应用在前台已立即弹确认窗，不再重复发通知栏消息

            val appIntent = Intent(this, Class.forName("com.zhaoxi.app.MainActivity")).apply {
                putExtra(EXTRA_CLUE_SOURCE_LABEL, srcLabel)
                action = ACTION_CLUE_CONFIRM
                putExtra(EXTRA_CLUE_TEXT, combined.take(400))
                putExtra(EXTRA_CLUE_SOURCE, info.packageName)
                addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val pi = PendingIntent.getActivity(
                this, hash.hashCode(), appIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notif = NotificationCompat.Builder(this, "zhaoxi_reminders")
                .setSmallIcon(com.zhaoxi.app.R.mipmap.ic_launcher)
                .setContentTitle("发现一条行程线索（$srcLabel）")
                .setContentText(title.ifBlank { body }.take(60))
                .setStyle(NotificationCompat.BigTextStyle().bigText("像是有安排：\n${combined.take(160)}\n\n点我查看解析结果，确认后再决定要不要加入日程（全程本机处理）。"))
                .setAutoCancel(true)
                .setContentIntent(pi)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .build()
            runCatching { NotificationManagerCompat.from(this).notify(hash.hashCode(), notif) }
        }
    }
}
