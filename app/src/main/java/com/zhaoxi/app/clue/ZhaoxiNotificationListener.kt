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
        const val ACTION_EXPENSE_OPEN_SAVED = "com.zhaoxi.app.action.EXPENSE_OPEN_SAVED"
        const val EXTRA_PAY_EVENT_ID = "pay_event_id"
        const val ACTION_EXPENSE_CONFIRM = "com.zhaoxi.app.action.EXPENSE_CONFIRM"
        const val ACTION_EXPENSE_LIVE = "com.zhaoxi.app.action.EXPENSE_LIVE"
        const val EXTRA_EXP_AMOUNT = "exp_amount"
        const val EXTRA_EXP_MERCHANT = "exp_merchant"
        const val EXTRA_EXP_CATEGORY = "exp_category"
        const val EXTRA_EXP_SOURCE = "exp_source"
        const val EXTRA_EXP_SIM = "exp_sim"
        const val EXTRA_EXP_DIRECTION = "exp_direction"
        const val EXTRA_EXP_WEEKEND = "exp_weekend"
        const val EXTRA_EXP_MONTHLY = "exp_monthly"
        const val EXTRA_EXP_MONTHLY_DAY = "exp_monthly_day"
        const val EXTRA_EXP_BANK = "exp_bank"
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

            // 微信 / 支付宝 消费支付线索：识别实际支出金额，用户确认后才写入记账；广告、收款、退款由解析器排除
            if (prefs.getBoolean("expense_clue_enabled", true) && ExpenseClueParser.isExpenseSource(info.packageName)) {
                val expDraft = ExpenseClueParser.parse(info.packageName, title, bigText.ifBlank { text }, ticker)
                if (expDraft != null) {
                    val serial = PaymentDialogDedup.extractSerial(title + "\n" + bigText + "\n" + text)
                    val (decision, recId) = PendingPaymentCenter.submit(
                        this, expDraft, info.key, if (info.postTime > 0L) info.postTime else System.currentTimeMillis(),
                        serial, isSimulation = false
                    )
                    if (decision == PaymentDialogDedup.Decision.DROP_DUPLICATE) return
                    // App 前台时 Compose 直接观察 PendingPaymentCenter.version 立即弹出；后台时发一条不叠重复的系统通知供点击唤出持久化弹窗
                    if (!appInForeground) notifySavedPayment(recId, expDraft, expDraft.sourceLabel)
                    return
                }
            }

            // 各大银行 App 动账弹窗（支出扣款 + 工资/周末/每月打款入账）：严格过滤广告与验证码，用户确认后入账
            if (prefs.getBoolean("expense_clue_enabled", true) && BankNoticeParser.isBankSource(info.packageName, title, text)) {
                val bd = BankNoticeParser.parse(info.packageName, title, bigText.ifBlank { text }, ticker, java.time.LocalDate.now())
                if (bd != null) {
                    val expDraft = BankNoticeParser.toExpenseDraft(bd)
                    val serial = PaymentDialogDedup.extractSerial(title + "\n" + bigText + "\n" + text)
                    val (decision, recId) = PendingPaymentCenter.submit(
                        this, expDraft, info.key, if (info.postTime > 0L) info.postTime else System.currentTimeMillis(),
                        serial, isSimulation = false
                    )
                    if (decision == PaymentDialogDedup.Decision.DROP_DUPLICATE) return
                    if (!appInForeground) notifySavedPayment(recId, expDraft, expDraft.sourceLabel)
                    return
                }
            }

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

    private fun notifySavedPayment(recordId: String, draft: ExpenseClueParser.ExpenseDraft, srcLabel: String) {
        val appIntent = Intent(this, Class.forName("com.zhaoxi.app.MainActivity")).apply {
            action = ACTION_EXPENSE_OPEN_SAVED
            putExtra(EXTRA_PAY_EVENT_ID, recordId)
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val pi = PendingIntent.getActivity(
            this, recordId.hashCode(), appIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val isInc = draft.direction == "income"
        val preview = if (isInc) "${draft.merchant} · 入账 ¥%.2f".format(draft.amount) else "${draft.merchant} · ¥%.2f".format(draft.amount)
        val notif = NotificationCompat.Builder(this, "zhaoxi_reminders")
            .setSmallIcon(com.zhaoxi.app.R.mipmap.ic_launcher)
            .setContentTitle(if (isInc) "🏦 银行打款线索 · $srcLabel" else "💰 消费线索 · $srcLabel")
            .setContentText(preview.take(60))
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(pi)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        runCatching { NotificationManagerCompat.from(this).notify(recordId.hashCode(), notif) }
    }

    private fun emitExpense(draft: ExpenseClueParser.ExpenseDraft, srcLabel: String, infoKey: String, notifId: Int, sim: Boolean) {
        fun fillIntent(i: Intent) {
            i.putExtra(EXTRA_EXP_AMOUNT, draft.amount)
            i.putExtra(EXTRA_EXP_MERCHANT, draft.merchant)
            i.putExtra(EXTRA_EXP_CATEGORY, draft.category)
            i.putExtra(EXTRA_EXP_SOURCE, srcLabel)
            i.putExtra(EXTRA_EXP_SIM, sim)
            i.putExtra(EXTRA_EXP_DIRECTION, draft.direction)
            i.putExtra(EXTRA_EXP_WEEKEND, draft.isWeekendPayout)
            i.putExtra(EXTRA_EXP_MONTHLY, draft.isMonthlyPattern)
            i.putExtra(EXTRA_EXP_MONTHLY_DAY, draft.monthlyDay ?: -1)
            i.putExtra(EXTRA_EXP_BANK, draft.bankName)
            i.putExtra(EXTRA_NOTIFICATION_KEY, infoKey)
        }

        // 模拟演示或 App 正在前台：直接发内部广播弹朝夕自家确认弹窗
        if (sim || appInForeground) {
            val live = Intent(ACTION_EXPENSE_LIVE).apply {
                setPackage(packageName)
                fillIntent(this)
            }
            runCatching { sendBroadcast(live) }
            return
        }

        val appIntent = Intent(this, Class.forName("com.zhaoxi.app.MainActivity")).apply {
            action = ACTION_EXPENSE_CONFIRM
            fillIntent(this)
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val pi = PendingIntent.getActivity(
            this, notifId, appIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val isIncDraft = draft.direction == "income"
        val bodyPreview = if (isIncDraft) "${draft.merchant} · 入账 ¥%.2f${if (draft.isWeekendPayout) "（周末打款）" else ""}".format(draft.amount) else "${draft.merchant} · ¥%.2f · 分类建议：${draft.category}".format(draft.amount)
        val notif = NotificationCompat.Builder(this, "zhaoxi_reminders")
            .setSmallIcon(com.zhaoxi.app.R.mipmap.ic_launcher)
            .setContentTitle(if (isIncDraft) "🏦 银行打款线索 · $srcLabel" else "💰 消费线索 · $srcLabel")
            .setContentText(bodyPreview.take(60))
            .setStyle(NotificationCompat.BigTextStyle().bigText((if (isIncDraft) "识别到一笔银行入账：$bodyPreview\n\n点我打开确认窗，核对后可记入收入账本（不计入支出）。" else "识别到一笔消费支出：$bodyPreview\n\n点我打开朝夕确认窗，核对金额与分类后再决定是否记入记账。")))
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(pi)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        runCatching { NotificationManagerCompat.from(this).notify(notifId, notif) }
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
