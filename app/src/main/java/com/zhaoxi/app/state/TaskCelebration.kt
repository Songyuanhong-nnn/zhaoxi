package com.zhaoxi.app.state

import android.content.Context
import androidx.compose.runtime.mutableIntStateOf

/** 任意入口完成任务时触发的全局庆祝事件（驱动彩带与音效），开关持久化在设置中。 */
object TaskCelebration {
    val pulse = mutableIntStateOf(0)
    @Volatile var lastTitle: String = ""
        private set

    fun enabled(ctx: Context): Boolean =
        ctx.getSharedPreferences("zhaoxi_settings", Context.MODE_PRIVATE).getBoolean("task_celebration", true)

    fun setEnabled(ctx: Context, on: Boolean) {
        ctx.getSharedPreferences("zhaoxi_settings", Context.MODE_PRIVATE).edit().putBoolean("task_celebration", on).apply()
    }

    fun fire(title: String) {
        lastTitle = title
        pulse.intValue++
    }
}
