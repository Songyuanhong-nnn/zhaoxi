package com.zhaoxi.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.widget.RemoteViews
import com.zhaoxi.app.MainActivity
import com.zhaoxi.app.R
import com.zhaoxi.app.data.FocusHeatmapLogic
import com.zhaoxi.app.data.TaskStore
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/**
 * 专注热力图桌面小组件（v2.28.0）：
 * - 用 Canvas 把本周 5 时段 × 7 天热力矩阵与每日晶石色阶渲染为 Bitmap，通过 setImageViewBitmap 显示，
 *   兼容所有 Launcher（不依赖复杂 RemoteViews 子 View 或自定义绘制）；
 * - 点击组件打开 App 并直达「一周复盘」热力图页。
 */
class FocusHeatmapWidgetProvider : AppWidgetProvider() {
    companion object {
        fun refreshAll(context: Context) {
            runCatching {
                val manager = AppWidgetManager.getInstance(context) ?: return
                val ids = manager.getAppWidgetIds(ComponentName(context, FocusHeatmapWidgetProvider::class.java))
                ids.forEach { runCatching { updateOne(context, manager, it) } }
            }
        }

        private fun updateOne(context: Context, manager: AppWidgetManager, id: Int) {
            val data = TaskStore.load(context)
            val today = LocalDate.now()
            val weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            val hm = FocusHeatmapLogic.build(data.focus.shards.let { raw ->
                com.zhaoxi.app.focus.SpectrumShard.decodeList(raw)
            }, data.focus.dayMinutes, weekStart)

            val rv = RemoteViews(context.packageName, R.layout.widget_heatmap)
            rv.setTextViewText(R.id.heatmap_title, "本周专注热力图")
            rv.setTextViewText(R.id.heatmap_total, "共 ${hm.totalMinutes} 分钟")

            val bmp = renderHeatmapBitmap(hm)
            rv.setImageViewBitmap(R.id.heatmap_bitmap, bmp)

            val peak = hm.peakLabel
            rv.setTextViewText(R.id.heatmap_footer, if (peak != null) "$peak · 点我看复盘 ›" else "点我看一周复盘详情 ›")

            val pi = PendingIntent.getActivity(
                context, id,
                Intent(context, MainActivity::class.java).apply {
                    this.data = android.net.Uri.parse("zhaoxi://widget/heatmap/review/$id")
                    putExtra("open", "review")
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            rv.setOnClickPendingIntent(R.id.heatmap_root, pi)
            manager.updateAppWidget(id, rv)
        }

        internal fun renderHeatmapBitmap(hm: FocusHeatmapLogic.HeatmapData): Bitmap {
            val w = 760
            val h = 400
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            canvas.drawColor(Color.TRANSPARENT)

            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FF334155"); textSize = 24f }
            val smallPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FF64748B"); textSize = 20f }
            val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#FF0F172A"); textSize = 23f
                typeface = android.graphics.Typeface.DEFAULT_BOLD
            }

            // 顶部：7 天晶石色阶热力条
            canvas.drawText("每日晶石色阶", 8f, 30f, boldPaint)
            val barLeft = 176f
            val barW = (w - barLeft - 8f) / 7f
            for (i in 0 until 7) {
                val left = barLeft + i * barW
                val bgColor = if (hm.dayTotals[i] > 0) hm.dayHues[i] else -1f
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = if (bgColor < 0f) Color.parseColor("#FFE2E8F0") else FocusHeatmapLogic.hsvToArgb(bgColor)
                }
                canvas.drawRoundRect(RectF(left + 3f, 8f, left + barW - 3f, 42f), 10f, 10f, paint)
                textPaint.color = if (bgColor < 0f) Color.parseColor("#FF64748B") else Color.WHITE
                textPaint.textAlign = Paint.Align.CENTER
                canvas.drawText(if (hm.dayTotals[i] > 0) "${hm.dayTotals[i]}" else "—", left + barW / 2f, 34f, textPaint)
            }

            // 中部：星期标签
            val labelW = 130f
            val cellW = (w - labelW - 8f) / 7f
            textPaint.color = Color.parseColor("#FF334155")
            textPaint.textAlign = Paint.Align.CENTER
            for (d in 0 until 7) {
                canvas.drawText("周" + FocusHeatmapLogic.dayShortLabels[d], labelW + d * cellW + cellW / 2f, 74f, textPaint)
            }

            // 主体：5 行时段 × 7 列星期热力格
            val gridTop = 88f
            val cellH = 52f
            for (r in 0 until FocusHeatmapLogic.SLOT_COUNT) {
                val top = gridTop + r * cellH
                textPaint.textAlign = Paint.Align.LEFT
                textPaint.color = Color.parseColor("#FF334155")
                canvas.drawText(FocusHeatmapLogic.slotShortLabels[r], 8f, top + 27f, boldPaint)
                textPaint.textSize = 17f
                textPaint.color = Color.parseColor("#FF64748B")
                canvas.drawText(FocusHeatmapLogic.slotRangeLabels[r], 62f, top + 26f, textPaint)
                textPaint.textSize = 23f
                for (c in 0 until 7) {
                    val v = hm.slotMinutes[r][c]
                    val left = labelW + c * cellW
                    val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = FocusHeatmapLogic.heatColorArgb(v, hm.maxSlotMinutes) }
                    canvas.drawRoundRect(RectF(left + 4f, top + 3f, left + cellW - 4f, top + cellH - 3f), 10f, 10f, fill)
                    textPaint.textAlign = Paint.Align.CENTER
                    textPaint.color = FocusHeatmapLogic.heatTextColorArgb(v, hm.maxSlotMinutes)
                    canvas.drawText(if (v > 0) "$v" else "·", left + cellW / 2f, top + 34f, textPaint)
                }
            }

            // 底部色阶图例
            val legTop = gridTop + FocusHeatmapLogic.SLOT_COUNT * cellH + 14f
            smallPaint.textAlign = Paint.Align.LEFT
            canvas.drawText("时段热力（分钟）：少", 8f, legTop + 22f, smallPaint)
            val segX = 222f
            for (k in 0 until 8) {
                val c = FocusHeatmapLogic.heatColorArgb(((k + 1) * 10), 80)
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c }
                canvas.drawRoundRect(RectF(segX + k * 42f, legTop + 4f, segX + k * 42f + 38f, legTop + 28f), 6f, 6f, p)
            }
            canvas.drawText("多（越紫越久）", segX + 348f, legTop + 22f, smallPaint)
            return bmp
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
