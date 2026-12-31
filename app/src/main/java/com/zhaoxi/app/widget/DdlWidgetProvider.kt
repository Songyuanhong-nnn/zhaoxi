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
                ids.forEach { runCatching { updateOne(context, manager, it) } }
            }
        }

        /** 按小组件最小高度计算可显示完整行数（单测可验证小尺寸不重叠溢出）。 */
        fun maxRowsForHeightDp(heightDp: Int): Int = when {
            heightDp < 115 -> 3
            heightDp < 155 -> 4
            else -> 5
        }

        private fun updateOne(context: Context, appWidgetManager: AppWidgetManager, id: Int) {
            val rv = RemoteViews(context.packageName, R.layout.widget_ddl)
            val now = LocalDateTime.now()
            val list = ScheduleTools.ddlFunnel(TaskStore.load(context).tasks, LocalDate.now(), 5)
            val heightDp = appWidgetManager.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 180)
            val maxRows = maxRowsForHeightDp(heightDp)
            val rowIds = intArrayOf(R.id.ddl_row_1, R.id.ddl_row_2, R.id.ddl_row_3, R.id.ddl_row_4, R.id.ddl_row_5)
            val shown = minOf(maxRows, list.size)
            for (i in rowIds.indices) {
                if (i < shown) {
                    val t = list[i]
                    rv.setTextViewText(rowIds[i], "${t.date.takeLast(5)} ${t.title.take(9)} · ${ScheduleTools.ddlRemainText(now, t.date, t.time)}")
                    rv.setTextColor(rowIds[i], Color.parseColor("#FF14231D"))
                    rv.setViewVisibility(rowIds[i], View.VISIBLE)
                } else {
                    rv.setViewVisibility(rowIds[i], View.GONE)
                }
            }
            if (list.isEmpty()) {
                rv.setTextViewText(R.id.ddl_row_1, "未来 30 天暂无临近任务")
                rv.setTextColor(R.id.ddl_row_1, Color.parseColor("#FF3D5A4E"))
                rv.setViewVisibility(R.id.ddl_row_1, View.VISIBLE)
            }
            val pi = PendingIntent.getActivity(context, id, Intent(context, MainActivity::class.java).apply {
                data = android.net.Uri.parse("zhaoxi://widget/ddl/open/$id")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val remain = list.size - shown
            if (remain > 0) {
                rv.setViewVisibility(R.id.ddl_more, View.VISIBLE)
                rv.setTextViewText(R.id.ddl_more, "还有 $remain 项临近任务 · 点开查看 ›")
            } else {
                rv.setViewVisibility(R.id.ddl_more, View.GONE)
            }
            rv.setOnClickPendingIntent(R.id.ddl_more, pi)
            rv.setOnClickPendingIntent(R.id.ddl_root, pi)
            appWidgetManager.updateAppWidget(id, rv)
        }
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { runCatching { updateOne(context, appWidgetManager, it) } }
    }

    override fun onAppWidgetOptionsChanged(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int, newOptions: android.os.Bundle?) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        runCatching { updateOne(context, appWidgetManager, appWidgetId) }
    }
}
