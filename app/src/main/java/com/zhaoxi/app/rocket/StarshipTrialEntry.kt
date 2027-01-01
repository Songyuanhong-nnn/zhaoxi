package com.zhaoxi.app.rocket

import android.content.Context

/**
 * 「设置 → 星舰免费体验 1 分钟」入口与本机状态转交（纯本地 SharedPreferences，零云端请求）。
 * 设置页点击后写入一次性 pending 标记并把专注标签切到 rocket；星舰面板读取消费后进入全流程演练。
 */
object StarshipTrialEntry {
    private const val PREFS_UI = "zhaoxi_starship_ui"
    private const val PREFS_FOCUS = "zhaoxi_focus_ui"
    private const val KEY_PENDING = "pending_free_trial_v1"

    fun requestStart(ctx: Context) {
        ctx.applicationContext.getSharedPreferences(PREFS_FOCUS, Context.MODE_PRIVATE)
            .edit().putString("mode_v2", "rocket").apply()
        ctx.applicationContext.getSharedPreferences(PREFS_UI, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_PENDING, true).apply()
    }

    fun isPending(ctx: Context): Boolean =
        ctx.applicationContext.getSharedPreferences(PREFS_UI, Context.MODE_PRIVATE).getBoolean(KEY_PENDING, false)

    fun consume(ctx: Context): Boolean {
        val p = ctx.applicationContext.getSharedPreferences(PREFS_UI, Context.MODE_PRIVATE)
        val v = p.getBoolean(KEY_PENDING, false)
        if (v) p.edit().putBoolean(KEY_PENDING, false).apply()
        return v
    }
}
