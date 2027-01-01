package com.zhaoxi.app.data

import android.content.Context

/** 手机日历同步方向（用户自选）：控制朝夕读取与写入两个方向分别是否开放。 */
enum class CalendarSyncMode(val key: String, val title: String, val desc: String) {
    READ_ONLY("read_only", "只读取手机日历到朝夕", "只把手机日历的日程导入朝夕，绝不向手机日历写入或删除任何事件"),
    PUSH_ONLY("push_only", "只推送朝夕日程到手机日历", "只把朝夕自建日程写入手机日历，不读取手机日历原有日程"),
    TWO_WAY("two_way", "双向同步（读取 + 推送）", "既读取手机日历到朝夕，也把朝夕自建日程推送到手机日历"),
    OFF("off", "关闭手机日历同步", "不读取也不推送手机日历（内置公共与传统节日仍照常显示）");

    companion object {
        fun allowsRead(m: CalendarSyncMode): Boolean = m == READ_ONLY || m == TWO_WAY
        fun allowsWrite(m: CalendarSyncMode): Boolean = m == PUSH_ONLY || m == TWO_WAY
        fun fromKey(key: String?): CalendarSyncMode = entries.firstOrNull { it.key == key } ?: TWO_WAY
    }
}

object CalendarSyncDirectionStore {
    private const val PREFS = "zhaoxi_calendar_sync_direction_v1"
    private const val KEY_MODE = "mode"

    fun mode(ctx: Context): CalendarSyncMode = CalendarSyncMode.fromKey(
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_MODE, null)
    )

    fun setMode(ctx: Context, mode: CalendarSyncMode) {
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_MODE, mode.key).commit()
        // 只读/仅推/关闭模式下若未开自动导入开关，切到允许读取时同步打开本地自动导入标记以便用户立即生效
        if (CalendarSyncMode.allowsRead(mode)) {
            DeviceCalendarAutoSync.setEnabled(ctx.applicationContext, true)
        }
    }
}
