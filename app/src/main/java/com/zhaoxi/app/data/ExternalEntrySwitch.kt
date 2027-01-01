package com.zhaoxi.app.data

import android.content.Context

/**
 * 外部推广/赞助/仓库/点 Star 入口的运行期开关（默认关闭）。
 * 注意刻意不使用 const val：避免 R8 常量折叠删除原有功能分支，原代码与原功能在 APK 中完整保留，
 * 后续恢复时只需在偏好中把 external_promo_enabled 设为 true（或调整默认返回值）即可恢复可用。
 */
object ExternalEntrySwitch {
    const val PREF_NAME = "zhaoxi_entry_flags"
    const val KEY_PROMO = "external_promo_enabled"

    fun enabled(ctx: Context): Boolean =
        ctx.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).getBoolean(KEY_PROMO, false)

    fun setEnabled(ctx: Context, on: Boolean) {
        ctx.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit().putBoolean(KEY_PROMO, on).apply()
    }

    fun label(on: Boolean, original: String): String = if (on) original else "敬请期待"
}
