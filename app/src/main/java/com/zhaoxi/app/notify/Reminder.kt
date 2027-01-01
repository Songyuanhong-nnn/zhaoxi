package com.zhaoxi.app.notify

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.zhaoxi.app.MainActivity
import com.zhaoxi.app.R
import com.zhaoxi.app.data.AppData
import com.zhaoxi.app.data.TaskItem
import com.zhaoxi.app.data.TaskStore
import com.zhaoxi.app.data.TaskType
import com.zhaoxi.app.data.iso
import com.zhaoxi.app.data.zhShort
import com.zhaoxi.app.widget.TodayWidgetProvider
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

object ReminderScheduler {
    const val ACTION_FIRE = "com.zhaoxi.app.action.FIRE_REMINDER"
    const val ACTION_DONE = "com.zhaoxi.app.action.DONE_REMINDER"
    const val ACTION_DAILY = "com.zhaoxi.app.action.DAILY_CHECKIN"
    const val ACTION_HABIT = "com.zhaoxi.app.action.HABIT_REMIND"
    const val ACTION_PROCESS_END = "com.zhaoxi.app.action.PROCESS_AUTO_END"
    const val EXTRA_TASK_ID = "task_id"
    const val EXTRA_LEAD_MIN = "lead_min"
    private val EXTRA_LEAD_CANDIDATES = listOf(5, 10, 15, 30, 45, 60, 90, 120, 180, 240, 360, 720, 1440, 2880, 10080)

    fun taskPendingIntent(context: Context, taskId: String, action: String): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            this.action = action
            putExtra(EXTRA_TASK_ID, taskId)
        }
        return PendingIntent.getBroadcast(
            context,
            (taskId + action).hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun advancePendingIntent(context: Context, taskId: String, leadMin: Int, action: String = ACTION_FIRE): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            this.action = action
            putExtra(EXTRA_TASK_ID, taskId)
            putExtra(EXTRA_LEAD_MIN, leadMin)
        }
        return PendingIntent.getBroadcast(
            context, (taskId + "@adv" + leadMin).hashCode(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun processEndPendingIntent(context: Context, taskId: String): PendingIntent =
        taskPendingIntent(context, taskId, ACTION_PROCESS_END)

    fun cancelNotificationsForTask(context: Context, taskId: String) {
        val nm = NotificationManagerCompat.from(context)
        nm.cancel(taskId.hashCode())
        (EXTRA_LEAD_CANDIDATES + com.zhaoxi.app.data.AdvanceReminders.presets()).toSet().forEach { m ->
            nm.cancel((taskId + "@adv" + m).hashCode())
        }
    }

    fun rescheduleAll(context: Context, data: AppData = TaskStore.load(context)) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val now = LocalDateTime.now()
        data.tasks.forEach { task ->
            val fire = taskPendingIntent(context, task.id, ACTION_FIRE)
            val remindAt = task.remindDateTime()
            if (!task.done && remindAt.isAfter(now)) {
                setAlarm(am, remindAt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), fire)
            } else {
                am.cancel(fire)
            }
            // v2.20.1：进程结束时刻的精确闹钟（到点自动结束并撤掉后续提醒，App 不在前台也生效）
            val endPi = processEndPendingIntent(context, task.id)
            val endAt = if (task.isProcessItem) com.zhaoxi.app.data.ProcessSchedule.endDateTime(task) else null
            if (!task.done && endAt != null && endAt.isAfter(now)) {
                setAlarm(am, endAt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), endPi)
            } else {
                am.cancel(endPi)
            }
            // v2.14：额外提前提醒（提前 15 分钟 / 1 小时 / 1 天等），每个时间点独立 Alarm，互不覆盖
            val advSet = (EXTRA_LEAD_CANDIDATES + com.zhaoxi.app.data.AdvanceReminders.presets() + task.advanceRemindMins).toSet()
            advSet.forEach { m ->
                val pi = advancePendingIntent(context, task.id, m)
                val at = remindAt.minusMinutes(m.toLong())
                if (!task.done && m in task.advanceRemindMins && at.isAfter(now)) {
                    setAlarm(am, at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), pi)
                } else {
                    am.cancel(pi)
                }
            }
        }
        scheduleDaily(context, data)
        scheduleHabits(context, data)
    }

    /** 习惯提醒：按「提醒依据」找下一次符合的日期，触发后由接收器重新排下一次。 */
    fun scheduleHabits(context: Context, data: AppData = TaskStore.load(context)) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        data.habits.forEach { habit ->
            val intent = Intent(context, HabitReminderReceiver::class.java).apply {
                action = ACTION_HABIT
                putExtra("habit_id", habit.id)
            }
            val pi = PendingIntent.getBroadcast(
                context, 9100 + (habit.id.hashCode() and 0x0FFF), intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            am.cancel(pi)
            if (habit.remindTime.isBlank()) return@forEach
            val time = runCatching { LocalTime.parse(habit.remindTime) }.getOrNull() ?: return@forEach
            var next = LocalDateTime.of(LocalDate.now(), time)
            if (!next.isAfter(LocalDateTime.now())) next = next.plusDays(1)
            var guard = 0
            while (!basisAllows(habit.remindBasis, next.dayOfWeek.value) && guard < 14) {
                next = next.plusDays(1); guard++
            }
            setAlarm(am, next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), pi)
        }
    }

    private fun basisAllows(basis: String, isoWeekday: Int): Boolean = when (basis) {
        "工作日" -> isoWeekday in 1..5
        "周末" -> isoWeekday >= 6
        else -> true
    }

    fun scheduleDaily(context: Context, data: AppData) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, DailyReminderReceiver::class.java).apply { action = ACTION_DAILY }
        val pi = PendingIntent.getBroadcast(
            context, 9001, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        am.cancel(pi)
        if (!data.dailyReminderEnabled) return
        val time = runCatching { LocalTime.parse(data.dailyReminderTime) }.getOrDefault(LocalTime.of(21, 0))
        var next = LocalDateTime.of(LocalDate.now(), time)
        if (!next.isAfter(LocalDateTime.now())) next = next.plusDays(1)
        setAlarm(am, next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), pi)
    }

    private fun setAlarm(am: AlarmManager, triggerAtMillis: Long, pi: PendingIntent) {
        val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
        if (exact) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
        }
    }
}

object NotificationHelper {
    const val CHANNEL_TASK = "zhaoxi_reminders"
    const val CHANNEL_DAILY = "zhaoxi_daily"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val taskChannel = NotificationChannel(
            CHANNEL_TASK, "任务与会议提醒", NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "会议开始前、作业截止前、任务到点时提醒"
            enableVibration(true)
        }
        val dailyChannel = NotificationChannel(
            CHANNEL_DAILY, "每日签到提醒", NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "每天固定时间提醒签到，守住连续天数"
        }
        nm.createNotificationChannel(taskChannel)
        nm.createNotificationChannel(dailyChannel)
    }

    private fun canNotify(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    private fun openAppIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context, 1001, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun showTask(context: Context, task: TaskItem, leadMin: Int = 0) {
        ensureChannels(context)
        if (!canNotify(context)) return
        val title = when {
            task.isProcessItem -> "进程即将开始"
            task.type == TaskType.MEETING -> "会议即将开始"
            else -> when (task.type) {
            TaskType.HOMEWORK -> if (task.isDeadline) "作业截止提醒" else "学习任务提醒"
            TaskType.EXAM -> if (task.isDeadline) "考试截止提醒" else "考试即将开始"
            TaskType.TASK -> "任务提醒"
                else -> task.type.label + "提醒"
            }
        }
        val whenText = buildString {
            val d = task.localDate()
            val today = LocalDate.now()
            append(
                when (d) {
                    today -> "今天"
                    today.plusDays(1) -> "明天"
                    else -> d.zhShort()
                }
            )
            append(" ")
            append(task.timeLabel())
        }
        val body = buildString {
            append(whenText)
            append(" · ")
            append(task.title)
            task.objectName?.let { append("\n对象：").append(it) }
        }
        val doneIntent = ReminderScheduler.taskPendingIntent(context, task.id, ReminderScheduler.ACTION_DONE)
        val builder = NotificationCompat.Builder(context, CHANNEL_TASK)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(0xFFFF6B4A.toInt())
            .setContentTitle(if (leadMin > 0) "提前${com.zhaoxi.app.data.AdvanceReminders.labelOf(leadMin)}提醒 · $title" else "$title · ${task.type.label}")
            .setContentText("$whenText · ${task.title}")
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(openAppIntent(context))
        if (!task.isProcessItem) builder.addAction(0, "标记完成", doneIntent)
        val notification = builder.build()
        val nid = if (leadMin > 0) (task.id + "@adv" + leadMin).hashCode() else task.id.hashCode()
        NotificationManagerCompat.from(context).notify(nid, notification)
    }

    fun showHabitReminder(context: Context, name: String, note: String, colorHex: String) {
        ensureChannels(context)
        if (!canNotify(context)) return
        val body = if (note.isBlank()) "今天的「$name」还没打卡，花一分钟把它记上。" else "今天的「$name」还没打卡 · $note"
        val color = runCatching { android.graphics.Color.parseColor(colorHex) }.getOrDefault(0xFF0E9B82.toInt())
        val notification = NotificationCompat.Builder(context, CHANNEL_DAILY)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(color)
            .setContentTitle("该打卡了 · $name")
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(openAppIntent(context))
            .build()
        NotificationManagerCompat.from(context).notify(("habit-" + name).hashCode(), notification)
    }

    fun showUsageGuard(context: Context, content: String) {
        ensureChannels(context)
        if (!canNotify(context)) return
        val notification = NotificationCompat.Builder(context, CHANNEL_DAILY)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(0xFFFF6B4A.toInt())
            .setContentTitle("休息一下眼睛吧")
            .setContentText(content)
            .setStyle(NotificationCompat.BigTextStyle().bigText(content))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(openAppIntent(context))
            .build()
        NotificationManagerCompat.from(context).notify(9102, notification)
    }

    fun showDailyCheckin(context: Context) {
        ensureChannels(context)
        if (!canNotify(context)) return
        val data = TaskStore.load(context)
        val today = LocalDate.now()
        val streak = TaskStore.streak(data.checkins, today)
        val title = "今天还没签到"
        val body = if (streak > 0) "已连续签到 $streak 天，别让记录断在今天。" else "花三秒签到，给今天一个确定的开始。"
        val notification = NotificationCompat.Builder(context, CHANNEL_DAILY)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(0xFFDDF26B.toInt())
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(openAppIntent(context))
            .build()
        NotificationManagerCompat.from(context).notify(9001, notification)
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // 进程结束广播清扫全部已到期进程，不依赖单个 task_id 存在
        if (intent.action == ReminderScheduler.ACTION_PROCESS_END) {
            ProcessRuntime.endExpiredNow(context)
            ReminderScheduler.rescheduleAll(context)
            return
        }
        val id = intent.getStringExtra(ReminderScheduler.EXTRA_TASK_ID) ?: return
        val data = TaskStore.load(context)
        val task = data.tasks.firstOrNull { it.id == id } ?: return
        when (intent.action) {
            ReminderScheduler.ACTION_DONE -> {
                if (task.isProcessItem) {
                    ReminderScheduler.cancelNotificationsForTask(context, id)
                    return
                }
                val updated = data.copy(tasks = data.tasks.map { if (it.id == id) it.copy(done = true) else it })
                TaskStore.save(context, updated)
                NotificationManagerCompat.from(context).cancel(id.hashCode())
                listOf(5, 10, 15, 30, 45, 60, 90, 120, 180, 240, 360, 720, 1440, 2880, 10080).forEach { m ->
                    NotificationManagerCompat.from(context).cancel((id + "@adv" + m).hashCode())
                }
                TodayWidgetProvider.refreshAll(context)
                ReminderScheduler.rescheduleAll(context, updated)
                Toast.makeText(context, "已完成：${task.title}", Toast.LENGTH_SHORT).show()
            }
            ReminderScheduler.ACTION_FIRE -> {
                val lead = intent.getIntExtra(ReminderScheduler.EXTRA_LEAD_MIN, 0)
                val processNotOver = !task.isProcessItem || com.zhaoxi.app.data.ProcessSchedule.endDateTime(task)?.isAfter(LocalDateTime.now()) != false
                if (!task.done && processNotOver) NotificationHelper.showTask(context, task, lead)
            }
        }
    }
}

class DailyReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val data = TaskStore.load(context)
        val today = LocalDate.now().iso()
        if (data.dailyReminderEnabled && today !in data.checkins) {
            NotificationHelper.showDailyCheckin(context)
        }
        ReminderScheduler.scheduleDaily(context, data)
        TodayWidgetProvider.refreshAll(context)
        com.zhaoxi.app.widget.PetWidgetProvider.refreshAll(context)
        com.zhaoxi.app.widget.TaskListWidgetProvider.refreshAll(context)
        com.zhaoxi.app.widget.CheckInWidgetProvider.refreshAll(context)
        com.zhaoxi.app.widget.DdlWidgetProvider.refreshAll(context)
    }
}

class HabitReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val data = TaskStore.load(context)
        val id = intent.getStringExtra("habit_id") ?: return
        val habit = data.habits.firstOrNull { it.id == id }
        val todayIso = LocalDate.now().iso()
        if (habit != null && habit.remindTime.isNotBlank() && todayIso !in habit.records) {
            NotificationHelper.showHabitReminder(context, habit.name, habit.note, habit.colorHex)
        }
        ReminderScheduler.scheduleHabits(context, data)
    }
}

/** v2.20.1：供广播接收器（进程结束闹钟 / 开机恢复）直接把过期进程落盘为已结束并刷新全部组件。 */
object ProcessRuntime {
    fun endExpiredNow(context: Context, now: LocalDateTime = LocalDateTime.now()): Int {
        val data = TaskStore.load(context)
        val expired = com.zhaoxi.app.data.ProcessSchedule.expiredProcessIds(data.tasks, now)
        if (expired.isEmpty()) return 0
        val idSet = expired.toSet()
        val ts = System.currentTimeMillis()
        val updated = data.copy(tasks = data.tasks.map { if (it.id in idSet) it.copy(done = true, updatedAt = ts) else it })
        TaskStore.save(context, updated)
        expired.forEach { ReminderScheduler.cancelNotificationsForTask(context, it) }
        ReminderScheduler.rescheduleAll(context, updated)
        TodayWidgetProvider.refreshAll(context)
        com.zhaoxi.app.widget.PetWidgetProvider.refreshAll(context)
        com.zhaoxi.app.widget.TaskListWidgetProvider.refreshAll(context)
        com.zhaoxi.app.widget.CheckInWidgetProvider.refreshAll(context)
        com.zhaoxi.app.widget.DdlWidgetProvider.refreshAll(context)
        return expired.size
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        ProcessRuntime.endExpiredNow(context)
        val data = TaskStore.load(context)
        ReminderScheduler.rescheduleAll(context, data)
        TodayWidgetProvider.refreshAll(context)
        com.zhaoxi.app.widget.PetWidgetProvider.refreshAll(context)
        com.zhaoxi.app.widget.TaskListWidgetProvider.refreshAll(context)
        com.zhaoxi.app.widget.CheckInWidgetProvider.refreshAll(context)
        com.zhaoxi.app.widget.DdlWidgetProvider.refreshAll(context)
        UsageGuard.schedule(context)
        runCatching { com.zhaoxi.app.update.BackgroundUpdateScheduler.ensureScheduled(context) }
    }
}
