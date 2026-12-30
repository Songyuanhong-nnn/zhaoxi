package com.zhaoxi.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.view.View
import android.widget.RemoteViews
import com.zhaoxi.app.MainActivity
import com.zhaoxi.app.R
import com.zhaoxi.app.data.TaskStore
import com.zhaoxi.app.notify.ReminderScheduler
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * 桌面组件扩充（v2.14.8）：
 * 1) 每日任务一览：与今日页「任务一览」相同样式（圆形勾选 + 标题 + 时间标签），可直接在桌面勾选完成任务、一键签到；
 * 2) 快捷签到组件：大字显示今日签到状态与连续天数，点按钮即签到。
 */
class TaskListWidgetProvider : AppWidgetProvider() {
    companion object {
        const val ACTION_TOGGLE_TASK = "com.zhaoxi.app.widget.ACTION_TOGGLE_TASK"
        const val ACTION_WIDGET_CHECKIN = "com.zhaoxi.app.widget.ACTION_WIDGET_CHECKIN"
        const val EXTRA_TASK_ID = "task_id"

        fun refreshAll(context: Context) {
            runCatching {
                val manager = AppWidgetManager.getInstance(context) ?: return
                val ids = manager.getAppWidgetIds(ComponentName(context, TaskListWidgetProvider::class.java))
                ids.forEach { runCatching { updateOne(context, manager, it) } }
            }
        }

        private fun updateOne(context: Context, manager: AppWidgetManager, id: Int) {
            val data = TaskStore.load(context)
            val today = LocalDate.now()
            val todayIso = today.toString()
            val todayTasks = data.tasks.filter { it.date == todayIso }
                .sortedWith(compareBy({ it.done }, { it.time ?: "99:99" }))
            val doneCount = todayTasks.count { it.done }
            val pct = if (todayTasks.isEmpty()) 0 else doneCount * 100 / todayTasks.size
            val checked = todayIso in data.checkins

            val rv = RemoteViews(context.packageName, R.layout.widget_tasks)
            rv.setTextViewText(R.id.tasks_title, "今日任务一览 · $todayIso")
            rv.setTextViewText(R.id.tasks_progress, "$doneCount/${todayTasks.size} ($pct%)")
            rv.setTextViewText(R.id.tasks_checkin, if (checked) "✓ 已签到" else "签到")
            rv.setInt(R.id.tasks_checkin, "setBackgroundResource", if (checked) R.drawable.widget_btn_mint_round else R.drawable.widget_btn_dark_round)
            rv.setTextColor(R.id.tasks_checkin, if (checked) Color.parseColor("#FF0E9B82") else Color.parseColor("#FFD7F26B"))

            val boxIds = intArrayOf(R.id.task_box_1, R.id.task_box_2, R.id.task_box_3, R.id.task_box_4, R.id.task_box_5, R.id.task_box_6)
            val textIds = intArrayOf(R.id.task_row_1, R.id.task_row_2, R.id.task_row_3, R.id.task_row_4, R.id.task_row_5, R.id.task_row_6)
            val wrapIds = intArrayOf(R.id.task_wrap_1, R.id.task_wrap_2, R.id.task_wrap_3, R.id.task_wrap_4, R.id.task_wrap_5, R.id.task_wrap_6)

            val openPi = PendingIntent.getActivity(context, 11, Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            if (todayTasks.isEmpty()) {
                wrapIds.forEachIndexed { i, wid -> rv.setViewVisibility(wid, if (i == 0) View.VISIBLE else View.GONE) }
                rv.setViewVisibility(R.id.task_box_1, View.GONE)
                rv.setTextViewText(R.id.task_row_1, "今天还没有安排 · 点我记录一件")
            } else {
                wrapIds.forEachIndexed { i, wid ->
                    if (i < todayTasks.size) {
                        val t = todayTasks[i]
                        rv.setViewVisibility(wid, View.VISIBLE)
                        rv.setViewVisibility(boxIds[i], View.VISIBLE)
                        rv.setTextViewText(boxIds[i], if (t.isProcessItem) (if (t.done) "✓" else "⏱") else (if (t.done) "✔" else "○"))
                        rv.setTextColor(boxIds[i], if (t.done) Color.parseColor("#FF0E9B82") else Color.parseColor("#FF9AA5A0"))
                        val prefix = if (t.done) (if (t.isProcessItem) "（已结束） " else "（已完成） ") else ""
                        rv.setTextViewText(textIds[i], "$prefix${t.timeLabel()}  ${t.title}")
                        rv.setTextColor(textIds[i], if (t.done) Color.parseColor("#FF7C8781") else Color.parseColor("#FF14231D"))
                        if (t.isProcessItem) {
                            rv.setOnClickPendingIntent(boxIds[i], openPi)
                        } else {
                            val ti = Intent(context, TaskListWidgetProvider::class.java).apply {
                                action = ACTION_TOGGLE_TASK
                                putExtra(EXTRA_TASK_ID, t.id)
                            }
                            rv.setOnClickPendingIntent(boxIds[i], PendingIntent.getBroadcast(context, t.id.hashCode(), ti, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
                        }
                    } else rv.setViewVisibility(wid, View.GONE)
                }
            }

            rv.setOnClickPendingIntent(R.id.tasks_root, openPi)
            rv.setOnClickPendingIntent(R.id.tasks_title, openPi)
            rv.setOnClickPendingIntent(R.id.task_row_1, openPi)

            val ciIntent = Intent(context, TaskListWidgetProvider::class.java).apply { action = ACTION_WIDGET_CHECKIN }
            rv.setOnClickPendingIntent(R.id.tasks_checkin, PendingIntent.getBroadcast(context, 21, ciIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            manager.updateAppWidget(id, rv)
        }
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { runCatching { updateOne(context, appWidgetManager, it) } }
        CheckInWidgetProvider.refreshAll(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_TOGGLE_TASK -> {
                val tid = intent.getStringExtra(EXTRA_TASK_ID) ?: return
                val data = TaskStore.load(context)
                val target = data.tasks.firstOrNull { it.id == tid } ?: return
                if (target.isProcessItem) return
                val nextDone = !target.done
                val next = data.copy(tasks = data.tasks.map { if (it.id == tid) it.copy(done = nextDone, updatedAt = System.currentTimeMillis()) else it })
                TaskStore.save(context, next)
                runCatching { ReminderScheduler.rescheduleAll(context, next) }
                refreshAll(context)
                CheckInWidgetProvider.refreshAll(context)
                TodayWidgetProvider.refreshAll(context)
            }
            ACTION_WIDGET_CHECKIN -> {
                val data = TaskStore.load(context)
                val todayIso = LocalDate.now().toString()
                if (todayIso !in data.checkins) {
                    val next = data.copy(checkins = data.checkins + todayIso)
                    TaskStore.save(context, next)
                    runCatching { ReminderScheduler.rescheduleAll(context, next) }
                }
                refreshAll(context)
                CheckInWidgetProvider.refreshAll(context)
            }
        }
    }
}

/** 快捷签到独立小组件（窄条尺寸 4×1 / 2×1 可缩放）。 */
class CheckInWidgetProvider : AppWidgetProvider() {
    companion object {
        fun refreshAll(context: Context) {
            runCatching {
                val manager = AppWidgetManager.getInstance(context) ?: return
                val ids = manager.getAppWidgetIds(ComponentName(context, CheckInWidgetProvider::class.java))
                ids.forEach { runCatching { updateOne(context, manager, it) } }
            }
        }

        private fun updateOne(context: Context, manager: AppWidgetManager, id: Int) {
            val data = TaskStore.load(context)
            val today = LocalDate.now()
            val todayIso = today.toString()
            val checked = todayIso in data.checkins
            val streak = TaskStore.streak(data.checkins, today)
            val list = data.tasks.filter { it.date == todayIso }
            val done = list.count { it.done }

            val rv = RemoteViews(context.packageName, R.layout.widget_checkin)
            rv.setTextViewText(R.id.ci_title, if (checked) "✓ 今日已签到" else "今日签到")
            rv.setTextViewText(R.id.ci_sub, "连续 $streak 天 · 任务 $done/${list.size}")
            rv.setTextViewText(R.id.ci_btn, if (checked) "已签 ✓" else "签到")
            rv.setInt(R.id.ci_btn, "setBackgroundResource", if (checked) R.drawable.widget_btn_mint_round else R.drawable.widget_btn_dark_round)
            rv.setTextColor(R.id.ci_btn, if (checked) Color.parseColor("#FF0E9B82") else Color.parseColor("#FFD7F26B"))

            val ciIntent = Intent(context, TaskListWidgetProvider::class.java).apply { action = TaskListWidgetProvider.ACTION_WIDGET_CHECKIN }
            rv.setOnClickPendingIntent(R.id.ci_btn, PendingIntent.getBroadcast(context, 31, ciIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            val openPi = PendingIntent.getActivity(context, 32, Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            rv.setOnClickPendingIntent(R.id.ci_root, openPi)
            manager.updateAppWidget(id, rv)
        }
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { runCatching { updateOne(context, appWidgetManager, it) } }
    }
}
