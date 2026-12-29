package com.zhaoxi.app.clue

import android.app.PendingIntent
import android.content.Intent
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

/**
 * 通知栏行程线索监听（须用户在系统「通知使用权」授权且在设置里开启开关）。
 * v2.15.2：
 * - 只认车票/高铁/航班/酒店确认/正式会议与医疗预约，广告活动一律过滤；
 * - 以 sbn.key 跟踪通知生命周期：弹窗/通知未消失期间只提示一次，内容刷新绝不重复弹；
 * - 原通知移除（onNotificationRemoved）时同步删除对应后台记录、清掉本应用发的对应提醒卡，下次新通知不误判；
 * - 确认提醒通知 ID 直接使用源通知 key 哈希，一一对应不堆积。
 */
class ZhaoxiNotificationListener : NotificationListenerService() {
    companion object {
        const val ACTION_CLUE_CONFIRM = "com.zhaoxi.app.action.CLUE_CONFIRM"
        const val ACTION_CLUE_LIVE = "com.zhaoxi.app.action.CLUE_LIVE"
        const val EXTRA_CLUE_TEXT = "clue_text"
        const val EXTRA_CLUE_SOURCE = "clue_source"
        const val EXTRA_CLUE_SOURCE_LABEL = "clue_source_label"
        const val EXTRA_NOTIFICATION_KEY = "clue_notification_key"
        private val tracker = ClueNotificationTracker()
        @Volatile var appInForeground: Boolean = false
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        runCatching {
            val cur = activeNotifications?.mapNotNull { it.key } ?: emptyList()
            tracker.reconcileBaseline(cur)
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val info = sbn ?: return
        runCatching {
            val prefs = getSharedPreferences("zhaoxi_clue_prefs", MODE_PRIVATE)
            if (!prefs.getBoolean("notif_clue_enabled", false)) return
            if (info.packageName == packageName) return
            if (info.isOngoing) return
            val n = info.notification ?: return
            // 忽略分组汇总摘要通知，避免主通知与汇总重复识别
            if ((n.flags and android.app.Notification.FLAG_GROUP_SUMMARY) != 0) return
            val extras = n.extras ?: return
            val title = extras.getCharSequence("android.title")?.toString().orEmpty().trim()
            val body = extras.getCharSequence("android.bigText")?.toString().orEmpty()
                .ifBlank { extras.getCharSequence("android.text")?.toString().orEmpty() }.trim()
            val combined = (title + "\n" + body).trim()
            if (!ScheduleClue.looksLikeScheduleClue(info.packageName, combined)) return

            // 核心去重：同一条通知（sbn.key）只要没从通知栏消失，哪怕文本刷新也只放行第一次
            val contentHash = ClueNotificationTracker.hashOf(title + "|" + body.take(120))
            if (!tracker.onPosted(info.key, contentHash)) return

            val srcLabel = ScheduleClue.sourceLabelFor(info.packageName)
            val notifId = info.key.hashCode()

            if (appInForeground) {
                val liveIntent = Intent(ACTION_CLUE_LIVE).apply {
                    setPackage(packageName)
                    putExtra(EXTRA_CLUE_TEXT, combined.take(400))
                    putExtra(EXTRA_CLUE_SOURCE, info.packageName)
                    putExtra(EXTRA_CLUE_SOURCE_LABEL, srcLabel)
                    putExtra(EXTRA_NOTIFICATION_KEY, info.key)
                }
                runCatching { sendBroadcast(liveIntent) }
                return
            }

            val appIntent = Intent(this, Class.forName("com.zhaoxi.app.MainActivity")).apply {
                putExtra(EXTRA_CLUE_SOURCE_LABEL, srcLabel)
                action = ACTION_CLUE_CONFIRM
                putExtra(EXTRA_CLUE_TEXT, combined.take(400))
                putExtra(EXTRA_CLUE_SOURCE, info.packageName)
                putExtra(EXTRA_NOTIFICATION_KEY, info.key)
                addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val pi = PendingIntent.getActivity(
                this, notifId, appIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notif = NotificationCompat.Builder(this, "zhaoxi_reminders")
                .setSmallIcon(com.zhaoxi.app.R.mipmap.ic_launcher)
                .setContentTitle("行程提醒：$srcLabel")
                .setContentText(title.ifBlank { body }.take(60))
                .setStyle(NotificationCompat.BigTextStyle().bigText("识别到行程/票据信息：\n${combined.take(160)}\n\n点我查看解析结果，确认后再决定是否加入日程（本机处理）。原通知消失时本条提醒也会自动移除。"))
                .setAutoCancel(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(pi)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .build()
            runCatching { NotificationManagerCompat.from(this).notify(notifId, notif) }
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        val info = sbn ?: return
        runCatching {
            // 原通知消失 -> 删除对应后台去重/占用记录，下次出现类似的新通知按新通知处理
            val had = tracker.onRemoved(info.key)
            // 同步撤掉本应用为这条通知发出的提醒卡，避免用户点开过期的旧行程
            NotificationManagerCompat.from(this).cancel(info.key.hashCode())
            android.util.Log.d("ZhaoxiClue", "source notification removed key=${info.key.take(40)} cleared=$had")
        }
    }
}
