package com.zhaoxi.app.clue

import android.app.PendingIntent
import android.content.Intent
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

/**
 * 通知栏行程线索监听（须用户在系统「通知使用权」授权且在设置里开启开关）。
 * v2.15.2 已建立：只认真实行程/票据、广告活动过滤、sbn.key 生命周期去重、原通知消失同步清理记录。
 * v2.17.0 邮件增强（非邮件 App 筛选规则与去重规则保持不变）：
 * - 邮件通知同时提取主题（android.title/subText）、展开正文（bigText/text）与 MessagingStyle 会话消息；
 * - 标题空泛（如「出来玩」）时只要正文有具体时间/地点/邀约信息也进入确认弹窗，由弹窗结合正文与可选 IMAP 做智能拆解；
 * - 通过 ClueHandoff 持久化完整标题与正文（不再被 Intent 400 字截断丢细节），点击确认弹窗仍由用户拍板才写入。
 */
class ZhaoxiNotificationListener : NotificationListenerService() {
    companion object {
        const val ACTION_CLUE_CONFIRM = "com.zhaoxi.app.action.CLUE_CONFIRM"
        const val ACTION_CLUE_LIVE = "com.zhaoxi.app.action.CLUE_LIVE"
        const val EXTRA_CLUE_TEXT = "clue_text"
        const val EXTRA_CLUE_SOURCE = "clue_source"
        const val EXTRA_CLUE_SOURCE_LABEL = "clue_source_label"
        const val EXTRA_CLUE_ID = "clue_handoff_id"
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

    private fun extractMessages(extras: android.os.Bundle): List<String> {
        val arr = runCatching { extras.getParcelableArray("android.messages") }.getOrNull() ?: return emptyList()
        val out = ArrayList<String>()
        for (item in arr) {
            val b = item as? android.os.Bundle ?: continue
            val t = b.getCharSequence("text")?.toString()?.trim()
            if (!t.isNullOrBlank()) out.add(t)
        }
        return out
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val info = sbn ?: return
        runCatching {
            val prefs = getSharedPreferences("zhaoxi_clue_prefs", MODE_PRIVATE)
            if (!prefs.getBoolean("notif_clue_enabled", false)) return
            if (info.packageName == packageName) return
            if (info.isOngoing) return
            // 新闻/资讯/短视频/热榜类 App 推送不读入行程线索弹窗
            if (ClueNoiseFilter.isBlockedNotificationPackage(info.packageName)) return
            val n = info.notification ?: return
            if ((n.flags and android.app.Notification.FLAG_GROUP_SUMMARY) != 0) return
            val extras = n.extras ?: return
            val title = extras.getCharSequence("android.title")?.toString().orEmpty().trim()
            val subText = extras.getCharSequence("android.subText")?.toString().orEmpty().trim()
            val text = extras.getCharSequence("android.text")?.toString().orEmpty()
            val bigText = extras.getCharSequence("android.bigText")?.toString().orEmpty()
            val ticker = info.notification.tickerText?.toString().orEmpty()
            val msgs = extractMessages(extras)

            val isMail = EmailClueHelper.isMailPackage(info.packageName)
            val combined: String
            val mailInput: EmailClueHelper.EmailClueInput?
            val passFilter: Boolean
            if (isMail) {
                val mi = EmailClueHelper.buildMailInput(info.packageName, title, subText, text, bigText, msgs, ticker)
                mailInput = mi
                combined = mi.combined
                // 广告与验证码噪声一票否决；其余非广告邮件按「标准行程 + 私人邀约/正文细节」规则判断
                passFilter = !ScheduleClue.isAdOrNoise(combined) &&
                    (ScheduleClue.looksLikeScheduleClue(info.packageName, combined) || EmailClueHelper.looksLikeEmailSchedule(mi))
            } else {
                mailInput = null
                val b = EmailClueHelper.stripHtmlToPlain(bigText).ifBlank { text }
                combined = (title + "\n" + b).trim()
                passFilter = ScheduleClue.looksLikeScheduleClue(info.packageName, combined)
            }
            if (!passFilter || combined.isBlank()) return

            // 核心去重：同一条通知（sbn.key）只要没从通知栏消失，哪怕文本刷新也只放行第一次
            val contentHash = ClueNotificationTracker.hashOf(title + "|" + (mailInput?.bodyText ?: text).take(160))
            if (!tracker.onPosted(info.key, contentHash)) return

            val srcLabel = ScheduleClue.sourceLabelFor(info.packageName)
            val notifId = info.key.hashCode()
            val handoffId = info.key.hashCode().toString()
            val bodyForSave = if (isMail) mailInput?.bodyText.orEmpty() else combined
            val titleForSave = if (isMail) mailInput?.subjectTitle.orEmpty() else title

            // 完整标题与正文落盘交接（不受 Intent 字节截断影响，冷启动点开通知同样可用）
            ClueHandoff.put(this, handoffId, titleForSave, bodyForSave, mailInput?.senderHint.orEmpty(), srcLabel)

            if (appInForeground) {
                val liveIntent = Intent(ACTION_CLUE_LIVE).apply {
                    setPackage(packageName)
                    putExtra(EXTRA_CLUE_TEXT, combined.take(12000))
                    putExtra(EXTRA_CLUE_SOURCE, info.packageName)
                    putExtra(EXTRA_CLUE_SOURCE_LABEL, srcLabel)
                    putExtra(EXTRA_CLUE_ID, handoffId)
                    putExtra(EXTRA_NOTIFICATION_KEY, info.key)
                }
                runCatching { sendBroadcast(liveIntent) }
                return
            }

            val appIntent = Intent(this, Class.forName("com.zhaoxi.app.MainActivity")).apply {
                putExtra(EXTRA_CLUE_SOURCE_LABEL, srcLabel)
                action = ACTION_CLUE_CONFIRM
                putExtra(EXTRA_CLUE_TEXT, combined.take(12000))
                putExtra(EXTRA_CLUE_SOURCE, info.packageName)
                putExtra(EXTRA_CLUE_ID, handoffId)
                putExtra(EXTRA_NOTIFICATION_KEY, info.key)
                addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val pi = PendingIntent.getActivity(
                this, notifId, appIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notif = NotificationCompat.Builder(this, "zhaoxi_reminders")
                .setSmallIcon(com.zhaoxi.app.R.mipmap.ic_launcher)
                .setContentTitle("行程线索 · $srcLabel")
                .setContentText(title.ifBlank { bodyForSave }.take(60))
                .setStyle(NotificationCompat.BigTextStyle().bigText("发现可能的时间安排（正文细节将在确认页智能拆解）：\n${combined.take(180)}\n\n点我查看智能拆解结果，确认后再决定是否加入日程。"))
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
            val had = tracker.onRemoved(info.key)
            NotificationManagerCompat.from(this).cancel(info.key.hashCode())
            android.util.Log.d("ZhaoxiClue", "source notification removed key=${info.key.take(40)} cleared=$had")
        }
    }
}
