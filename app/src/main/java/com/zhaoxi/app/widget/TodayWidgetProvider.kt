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
import android.widget.Toast
import com.zhaoxi.app.MainActivity
import com.zhaoxi.app.R
import com.zhaoxi.app.data.AppData
import com.zhaoxi.app.data.Habit
import com.zhaoxi.app.data.TaskStore
import com.zhaoxi.app.data.iso
import com.zhaoxi.app.data.zhShort
import com.zhaoxi.app.data.zhWeek
import java.time.LocalDate
import java.time.YearMonth

/**
 * 4×4 习惯日历组件：
 * - 左上角只显示「当前习惯」一个分栏，左右小箭头切换（不再平铺 3 个标签，避免小尺寸挤压）
 * - 月历上点日期只选中、不打卡；未来日期拦截
 * - 右下角按钮确认打卡：今天显示「打卡 / 已打卡」，过去日期显示「补打 / 已打卡」，补卡需二次确认
 * - 默认选中今天，跨天自动跟进；右上角月份与「›」打开 App 习惯页
 */
class TodayWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { runCatching { updateOne(context, appWidgetManager, it) } }
    }

    override fun onAppWidgetOptionsChanged(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int, newOptions: android.os.Bundle?) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        runCatching { updateOne(context, appWidgetManager, appWidgetId) }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val widgetId = intent.getIntExtra(EXTRA_WIDGET_ID, 0)
        when (intent.action) {
            ACTION_TAB -> {
                // 左/右箭头：在当前习惯列表里循环切换
                val step = intent.getIntExtra(EXTRA_STEP, 1)
                val data = TaskStore.load(context)
                val habits = data.habits
                if (habits.isEmpty()) return
                val idx = habits.indexOfFirst { it.id == data.activeHabitId }.let { if (it < 0) 0 else it }
                val next = ((idx + step) % habits.size + habits.size) % habits.size
                TaskStore.save(context, data.copy(activeHabitId = habits[next].id))
                refreshAll(context)
            }
            ACTION_DAY -> {
                // 只选中，不改打卡状态
                val dateIso = intent.getStringExtra(EXTRA_DATE) ?: return
                val date = runCatching { LocalDate.parse(dateIso) }.getOrNull() ?: return
                if (date.isAfter(LocalDate.now())) {
                    Toast.makeText(context, "未来的日期还不能打卡", Toast.LENGTH_SHORT).show()
                    return
                }
                setSelectedDate(context, widgetId, dateIso)
                refreshAll(context)
            }
            ACTION_PRIMARY -> {
                val dateIso = intent.getStringExtra(EXTRA_DATE)
                    ?: selectedDate(context, widgetId).iso()
                commitCheckIn(context, widgetId, dateIso)
            }
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
        appWidgetIds.forEach { prefs.remove("selected_$it") }
        prefs.apply()
    }

    /**
     * 按钮确认打卡：今天直接打卡/取消；过去日期补卡需二次确认（同一日期 8 秒内再点一次生效）。
     * 用 SharedPreferences 记「待确认的补卡」，避免额外 Activity。
     */
    private fun commitCheckIn(context: Context, widgetId: Int, dateIso: String) {
        val date = runCatching { LocalDate.parse(dateIso) }.getOrNull() ?: return
        val today = LocalDate.now()
        if (date.isAfter(today)) {
            Toast.makeText(context, "未来的日期还不能打卡", Toast.LENGTH_SHORT).show()
            return
        }
        val data = TaskStore.load(context)
        val habit = data.habits.firstOrNull { it.id == data.activeHabitId }
            ?: data.habits.firstOrNull() ?: return
        val checked = dateIso in habit.records

        // 补卡（过去日期且未打卡）需要二次确认
        val isBackfill = date.isBefore(today) && !checked
        if (isBackfill) {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val pending = prefs.getString("pending_$widgetId", null)
            val pendingAt = prefs.getLong("pending_at_$widgetId", 0L)
            val fresh = pending == dateIso && System.currentTimeMillis() - pendingAt < 8_000L
            if (!fresh) {
                prefs.edit()
                    .putString("pending_$widgetId", dateIso)
                    .putLong("pending_at_$widgetId", System.currentTimeMillis())
                    .apply()
                Toast.makeText(context, "再点一次确认补卡 ${date.zhShort()}", Toast.LENGTH_SHORT).show()
                refreshAll(context)
                return
            }
            prefs.edit().remove("pending_$widgetId").remove("pending_at_$widgetId").apply()
        }

        val newRecords = if (checked) habit.records - dateIso else habit.records + dateIso
        val newHabits = data.habits.map { if (it.id == habit.id) it.copy(records = newRecords) else it }
        TaskStore.save(context, data.copy(habits = newHabits, activeHabitId = habit.id))
        setSelectedDate(context, widgetId, dateIso)
        refreshAll(context)

        val streak = TaskStore.habitStreak(newRecords, today)
        val msg = when {
            checked -> "已取消「${habit.name}」${if (date == today) "今日" else date.zhShort()}打卡"
            date == today -> "「${habit.name}」已打卡，连续 $streak 天"
            else -> "「${habit.name}」已补卡 ${date.zhShort()}，连续 $streak 天"
        }
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    }

    companion object {
        const val ACTION_TAB = "com.zhaoxi.app.widget.ACTION_TAB"
        const val ACTION_DAY = "com.zhaoxi.app.widget.ACTION_DAY"
        const val ACTION_PRIMARY = "com.zhaoxi.app.widget.ACTION_PRIMARY"
        const val EXTRA_WIDGET_ID = "widget_id"
        const val EXTRA_HABIT_ID = "habit_id"
        const val EXTRA_STEP = "step"
        const val EXTRA_DATE = "date"
        private const val PREFS = "zhaoxi_widget_state"

        private val INK = Color.parseColor("#FF14231D")
        private val LIME = Color.parseColor("#FFDDF26B")
        private val PAPER = Color.parseColor("#FFF7F4EC")
        private val PAPER_DIM = Color.parseColor("#99F7F4EC")
        private val CORAL = Color.parseColor("#FFFF8A6E")
        /** 与 HabitScreen 的 habitPalette 一一对应；组件日期配色统一跟当前习惯主题色走。 */
        private val PALETTE_HEX = listOf("#0E9B82", "#FF6B4A", "#6C63FF", "#E89A1C", "#2F6FED", "#D65DB1", "#3B7A57")
        private fun themeColor(pi: Int): Int = Color.parseColor(PALETTE_HEX[pi.coerceIn(0, PALETTE_HEX.size - 1)])

        /** 按 WCAG 相对亮度计算给定实色底配深墨 INK 与白字的对比度，返回更高者（全部 7 色对比度 ≥ 4.3:1）。 */
        private fun contrastInkForHex(hex: String): Int {
            val h = hex.removePrefix("#")
            val r = Integer.parseInt(h.substring(0, 2), 16) / 255.0
            val g = Integer.parseInt(h.substring(2, 4), 16) / 255.0
            val b = Integer.parseInt(h.substring(4, 6), 16) / 255.0
            fun lin(c: Double) = if (c <= 0.03928) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
            val lum = 0.2126 * lin(r) + 0.7152 * lin(g) + 0.0722 * lin(b)
            fun cr(l1: Double, l2: Double) = (maxOf(l1, l2) + 0.05) / (minOf(l1, l2) + 0.05)
            val inkLum = 0.0155
            return if (cr(lum, inkLum) >= cr(lum, 1.0)) INK else Color.WHITE
        }

        fun refreshAll(context: Context) {
            runCatching {
                val manager = AppWidgetManager.getInstance(context) ?: return
                val ids = manager.getAppWidgetIds(ComponentName(context, TodayWidgetProvider::class.java))
                ids.forEach { runCatching { updateOne(context, manager, it) } }
            }
        }

        /**
         * 选中日期。规则：
         * - 从未选过 → 今天；
         * - 选的是「今天」→ 每次刷新都跟到新的今天（跨天自动前进）；
         * - 选的是具体某天 → 只在同一个月内保留，跨月回到今天，避免停在早已过去的日期。
         */
        /** 习惯主题色 → 组件色板序号（0..6），未命中回退 0。 */
        private fun paletteIndex(hex: String): Int {
            val h = hex.trim().uppercase()
            val i = PALETTE_HEX.indexOf(h)
            return if (i >= 0) i else 0
        }

        /** 运行时按名字取 drawable 资源 id（避免手写大量 when 分支）。 */
        private fun resId(context: Context, name: String): Int =
            context.resources.getIdentifier(name, "drawable", context.packageName)

        private fun selectedDate(context: Context, widgetId: Int): LocalDate {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val raw = prefs.getString("selected_$widgetId", null)
            val follow = prefs.getBoolean("follow_today_$widgetId", true)
            val today = LocalDate.now()
            if (follow) return today
            val parsed = raw?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            if (parsed == null) return today
            return if (YearMonth.from(parsed) != YearMonth.from(today)) today else parsed
        }

        private fun setSelectedDate(context: Context, widgetId: Int, dateIso: String) {
            val today = LocalDate.now().iso()
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString("selected_$widgetId", dateIso)
                .putBoolean("follow_today_$widgetId", dateIso == today)
                .apply()
        }

        private fun updateOne(context: Context, manager: AppWidgetManager, widgetId: Int) {
            val rv = RemoteViews(context.packageName, R.layout.widget_calendar)
            val data = TaskStore.load(context)
            val today = LocalDate.now()
            val todayIso = today.iso()
            val month = YearMonth.from(today)
            val selected = selectedDate(context, widgetId)
            val habits = data.habits

            rv.setOnClickPendingIntent(R.id.widget_month, openApp(context, "habits", 9001))
            rv.setOnClickPendingIntent(R.id.widget_more, openApp(context, "habits", 9002))
            rv.setOnClickPendingIntent(R.id.widget_empty, openApp(context, "habits", 9003))

            if (habits.isEmpty()) {
                rv.setViewVisibility(R.id.widget_calendar, View.GONE)
                rv.setViewVisibility(R.id.widget_footer, View.GONE)
                rv.setViewVisibility(R.id.widget_habit_bar, View.GONE)
                rv.setViewVisibility(R.id.widget_empty, View.VISIBLE)
                rv.setViewVisibility(R.id.widget_more, View.VISIBLE)
                manager.updateAppWidget(widgetId, rv)
                return
            }

            val activeHabit: Habit = data.habits.firstOrNull { it.id == data.activeHabitId } ?: habits.first()
            val habitPi = paletteIndex(activeHabit.colorHex)
            val onThemeFg = contrastInkForHex(PALETTE_HEX[habitPi])

            // 左上角：只显示当前习惯一个分栏 + 左右箭头切换（按色板亮度自动选深墨或白字，避免黄底白字看不清）
            rv.setViewVisibility(R.id.widget_habit_bar, View.VISIBLE)
            rv.setTextViewText(R.id.widget_tab_0, activeHabit.name)
            val tabBg = resId(context, "widget_tab_active_p${habitPi}")
            rv.setInt(R.id.widget_tab_0, "setBackgroundResource", if (tabBg != 0) tabBg else R.drawable.widget_tab_active)
            rv.setTextColor(R.id.widget_tab_0, onThemeFg)
            rv.setOnClickPendingIntent(R.id.widget_tab_0, openApp(context, "habits", 9004))
            val multi = habits.size > 1
            rv.setViewVisibility(R.id.widget_tab_prev, if (multi) View.VISIBLE else View.GONE)
            rv.setViewVisibility(R.id.widget_tab_next, if (multi) View.VISIBLE else View.GONE)
            rv.setOnClickPendingIntent(R.id.widget_tab_prev, broadcast(context, ACTION_TAB, widgetId, step = -1))
            rv.setOnClickPendingIntent(R.id.widget_tab_next, broadcast(context, ACTION_TAB, widgetId, step = 1))

            rv.setTextViewText(R.id.widget_month, "${month.monthValue} 月 · ${month.year}")

            val active = activeHabit
            rv.setViewVisibility(R.id.widget_calendar, View.VISIBLE)
            rv.setViewVisibility(R.id.widget_footer, View.VISIBLE)
            rv.setViewVisibility(R.id.widget_empty, View.GONE)

            // 月历：周一为第一列，固定 6 行；点日期只选中
            val firstOffset = month.atDay(1).dayOfWeek.value - 1
            val length = month.lengthOfMonth()
            for (i in 0 until 42) {
                val cell = DAY_IDS[i]
                val day = i - firstOffset + 1
                if (day !in 1..length) {
                    rv.setTextViewText(cell, "")
                    rv.setInt(cell, "setBackgroundResource", R.drawable.widget_day_clear)
                    rv.setTextColor(cell, PAPER)
                    rv.setOnClickPendingIntent(cell, null)
                    continue
                }
                val date = month.atDay(day)
                val dateIso = date.iso()
                val checked = dateIso in active.records
                val isToday = date == today
                val isSelected = date == selected
                val future = date.isAfter(today)
                rv.setTextViewText(cell, day.toString())
                // 主题色跟随当前习惯：按 colorHex 命中预设色板，未命中回退第一档
                val pi = paletteIndex(activeHabit.colorHex)
                // 关键修复：所有分支都指向一个真实 drawable，不再传 0 清空背景
                // （背景被清空后部分启动器会把文字回退成系统纯黑，看起来像“白字变黑字 / 没背景”）
                val bg = when {
                    checked && isSelected -> resId(context, "widget_day_checked_selected_p$pi").takeIf { it != 0 } ?: R.drawable.widget_day_checked_selected
                    checked -> resId(context, "widget_day_checked_p$pi").takeIf { it != 0 } ?: R.drawable.widget_day_checked
                    // 选中日期 & 周末字色统一跟随当前习惯主题色（不再固定红橙）
                    isSelected -> resId(context, "widget_day_selected_p$pi").takeIf { it != 0 } ?: R.drawable.widget_day_selected
                    isToday -> resId(context, "widget_day_today_p$pi").takeIf { it != 0 } ?: R.drawable.widget_day_today
                    else -> R.drawable.widget_day_clear
                }
                rv.setInt(cell, "setBackgroundResource", bg)
                val color = when {
                    checked -> onThemeFg
                    isSelected -> onThemeFg
                    isToday -> Color.WHITE
                    future -> PAPER_DIM
                    date.dayOfWeek.value >= 6 -> themeColor(pi)
                    else -> PAPER
                }
                rv.setTextColor(cell, color)
                rv.setOnClickPendingIntent(cell, broadcast(context, ACTION_DAY, widgetId, dateIso = dateIso))
            }

            // 底部：选中日期 + 连续天数 + 右下角确认按钮
            val selectedChecked = selected.iso() in active.records
            val selectedLabel = when {
                selected == today -> "今天 · ${selected.zhShort()} ${selected.zhWeek()}"
                selected.isBefore(today) -> "补卡 · ${selected.zhShort()} ${selected.zhWeek()}"
                else -> "${selected.zhShort()} ${selected.zhWeek()}"
            }
            val streak = TaskStore.habitStreak(active.records, today)
            val monthCount = active.records.count { it.startsWith(month.toString()) }
            rv.setTextViewText(R.id.widget_selected, selectedLabel)
            rv.setTextViewText(R.id.widget_hint, "${active.name} · 连续 $streak 天 · 本月 $monthCount 天")

            // 按钮文案：今天「打卡/已打卡」，过去「补打/已打卡」，未来不可点
            val future = selected.isAfter(today)
            val primaryLabel = when {
                future -> "未到日期"
                selectedChecked -> "已打卡"
                selected == today -> "打卡"
                else -> "补打"
            }
            rv.setTextViewText(R.id.widget_action, primaryLabel)
            rv.setInt(R.id.widget_action, "setBackgroundResource",
                if (selectedChecked) R.drawable.widget_action_checked else R.drawable.widget_action_btn)
            rv.setTextColor(R.id.widget_action, if (selectedChecked) LIME else INK)
            rv.setOnClickPendingIntent(
                R.id.widget_action,
                if (future) null else broadcast(context, ACTION_PRIMARY, widgetId, dateIso = selected.iso())
            )

            manager.updateAppWidget(widgetId, rv)
        }

        private val DAY_IDS = intArrayOf(
            R.id.widget_day_0, R.id.widget_day_1, R.id.widget_day_2, R.id.widget_day_3,
            R.id.widget_day_4, R.id.widget_day_5, R.id.widget_day_6, R.id.widget_day_7,
            R.id.widget_day_8, R.id.widget_day_9, R.id.widget_day_10, R.id.widget_day_11,
            R.id.widget_day_12, R.id.widget_day_13, R.id.widget_day_14, R.id.widget_day_15,
            R.id.widget_day_16, R.id.widget_day_17, R.id.widget_day_18, R.id.widget_day_19,
            R.id.widget_day_20, R.id.widget_day_21, R.id.widget_day_22, R.id.widget_day_23,
            R.id.widget_day_24, R.id.widget_day_25, R.id.widget_day_26, R.id.widget_day_27,
            R.id.widget_day_28, R.id.widget_day_29, R.id.widget_day_30, R.id.widget_day_31,
            R.id.widget_day_32, R.id.widget_day_33, R.id.widget_day_34, R.id.widget_day_35,
            R.id.widget_day_36, R.id.widget_day_37, R.id.widget_day_38, R.id.widget_day_39,
            R.id.widget_day_40, R.id.widget_day_41
        )

        private fun broadcast(
            context: Context,
            action: String,
            widgetId: Int,
            habitId: String? = null,
            dateIso: String? = null,
            step: Int = 0
        ): PendingIntent {
            val intent = Intent(context, TodayWidgetProvider::class.java).apply {
                this.action = action
                this.data = android.net.Uri.parse("zhaoxi://widget/habit/$widgetId/$action/${dateIso ?: ""}/$step")
                putExtra(EXTRA_WIDGET_ID, widgetId)
                if (habitId != null) putExtra(EXTRA_HABIT_ID, habitId)
                if (dateIso != null) putExtra(EXTRA_DATE, dateIso)
                if (step != 0) putExtra(EXTRA_STEP, step)
            }
            val request = (action.hashCode() * 31 + widgetId * 97 + step * 13 +
                (dateIso?.hashCode() ?: habitId?.hashCode() ?: 0))
            return PendingIntent.getBroadcast(
                context, request, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        private fun openApp(context: Context, open: String, request: Int): PendingIntent {
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("open", open)
            }
            return PendingIntent.getActivity(
                context, request, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }
}
