package com.zhaoxi.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.zhaoxi.app.MainActivity
import com.zhaoxi.app.R
import com.zhaoxi.app.data.ScheduleTools
import com.zhaoxi.app.data.TaskStore
import java.time.LocalDate
import java.time.LocalDateTime

/** DDL 截止日期漏斗桌面小组件：今天 / 3 天 / 7 天 / 30 天内的未完成事项 + 剩余时间，随任务变动实时刷新。 */
class DdlWidgetProvider : AppWidgetProvider() {
    companion object {
        fun refreshAll(context: Context) {
            runCatching {
                val manager = AppWidgetManager.getInstance(context) ?: return
                val ids = manager.getAppWidgetIds(ComponentName(context, DdlWidgetProvider::class.java))
                val p = DdlWidgetProvider()
                ids.forEach { runCatching { p.updateOne(context, manager, it) } }
            }
        }
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { runCatching { updateOne(context, appWidgetManager, it) } }
    }

    private fun updateOne(context: Context, appWidgetManager: AppWidgetManager, id: Int) {
        val rv = RemoteViews(context.packageName, R.layout.widget_ddl)
        val now = LocalDateTime.now()
        val list = ScheduleTools.ddlFunnel(TaskStore.load(context).tasks, LocalDate.now(), 5)
        val ids = listOf(R.id.ddl_row_1, R.id.ddl_row_2, R.id.ddl_row_3, R.id.ddl_row_4, R.id.ddl_row_5)
        ids.forEachIndexed { i, viewId ->
            if (i < list.size) {
                val t = list[i]
                rv.setTextViewText(viewId, "${t.date.takeLast(5)} ${t.title.take(9)} · ${ScheduleTools.ddlRemainText(now, t.date, t.time)}")
                rv.setViewVisibility(viewId, android.view.View.VISIBLE)
            } else rv.setViewVisibility(viewId, android.view.View.GONE)
        }
        if (list.isEmpty()) {
            rv.setTextViewText(R.id.ddl_row_1, "未来 30 天暂无临近任务")
            rv.setViewVisibility(R.id.ddl_row_1, android.view.View.VISIBLE)
        }
        val pi = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        rv.setOnClickPendingIntent(R.id.ddl_root, pi)
        appWidgetManager.updateAppWidget(id, rv)
    }
}
