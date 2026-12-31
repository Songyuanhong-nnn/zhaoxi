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
import com.zhaoxi.app.data.TaskStore
import com.zhaoxi.app.data.iso
import com.zhaoxi.app.world.WorldState
import java.time.LocalDate

/** v2.7：小朝宠物组件 —— 显示名字 / 阶段 / 成长值 / 工分与今日待办；点一下打开 App。 */
class PetWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { update(context, appWidgetManager, it) }
    }

    override fun onAppWidgetOptionsChanged(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int, newOptions: android.os.Bundle?) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        runCatching { update(context, appWidgetManager, appWidgetId) }
    }

    companion object {
        private val STAGE_EXP = intArrayOf(0, 60, 180, 420, 900)
        private val STAGE_NAMES = arrayOf("蛋壳期", "幼崽", "小少年", "大孩子", "守护者")
        private val STAGE_EMOJI = arrayOf("🥚", "🐣", "🌱", "🌳", "🛡")

        fun refreshAll(context: Context) {
            runCatching {
                val mgr = AppWidgetManager.getInstance(context)
                val ids = mgr.getAppWidgetIds(ComponentName(context, PetWidgetProvider::class.java))
                ids.forEach { update(context, mgr, it) }
            }
        }

        private fun update(context: Context, mgr: AppWidgetManager, id: Int) {
            val data = TaskStore.load(context)
            val world = runCatching { WorldState.fromJson(data.worldJson) }.getOrNull() ?: WorldState.blank()
            val pet = world.pet
            val exp = pet.exp
            var stage = 0
            for (i in STAGE_EXP.indices) if (exp >= STAGE_EXP[i]) stage = i
            val next = STAGE_EXP.getOrNull(stage + 1)
            val today = LocalDate.now().iso()
            val pending = data.tasks.count { it.date == today && !it.done }
            val v = RemoteViews(context.packageName, R.layout.widget_pet)
            v.setTextViewText(R.id.pet_widget_name, "${pet.name} · ${STAGE_NAMES[stage]}")
            v.setTextViewText(R.id.pet_widget_stage, "${STAGE_EMOJI[stage]}  Lv.${stage + 1}" + if (next != null) " · 成长 $exp/$next" else " · 已满级 $exp")
            v.setTextViewText(R.id.pet_widget_meta, "💰 工分 ${data.focus.coins}  ·  今日待办 $pending 件")
            val heightDp = mgr.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 120)
            v.setViewVisibility(R.id.pet_widget_tip, if (heightDp < 108) android.view.View.GONE else android.view.View.VISIBLE)
            v.setTextViewText(R.id.pet_widget_tip, when {
                pending > 0 -> "先挑最小的一件开始，小朝陪你专注。"
                exp < 60 -> "喂喂小朝、摸摸它，成长值会慢慢涨。"
                else -> "今天的事都安排好了，去小镇逛一圈吧。"
            })
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            intent.data = android.net.Uri.parse("zhaoxi://widget/pet/open/$id")
            val pi = PendingIntent.getActivity(context, id, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            v.setOnClickPendingIntent(R.id.pet_widget_root, pi)
            mgr.updateAppWidget(id, v)
        }
    }
}
