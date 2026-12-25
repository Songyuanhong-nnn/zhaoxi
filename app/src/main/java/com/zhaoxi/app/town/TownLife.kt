package com.zhaoxi.app.town

import android.content.Context

/** v2.6：小镇生活本地状态 —— 饱腹度（每小时掉 5%）与拾取冷却。 */
object TownLife {
    private const val PREFS = "zhaoxi_town_life"
    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun fullnessNow(ctx: Context): Int {
        val p = prefs(ctx); val now = System.currentTimeMillis()
        val at = p.getLong("fullnessAt", 0L)
        if (at <= 0L) { p.edit().putFloat("fullness", 100f).putLong("fullnessAt", now).apply(); return 100 }
        val last = p.getFloat("fullness", 100f)
        return (last - ((now - at) / 3600000f) * 5f).coerceIn(0f, 100f).toInt()
    }

    fun addFullness(ctx: Context, n: Int) {
        val cur = fullnessNow(ctx).toFloat()
        prefs(ctx).edit().putFloat("fullness", (cur + n).coerceIn(0f, 100f)).putLong("fullnessAt", System.currentTimeMillis()).apply()
    }

    fun pickCooldownLeft(ctx: Context, key: String): Long {
        val until = prefs(ctx).getLong("pick_$key", 0L)
        return (until - System.currentTimeMillis()).coerceAtLeast(0L)
    }

    fun markPicked(ctx: Context, key: String, mins: Int = 8) {
        prefs(ctx).edit().putLong("pick_$key", System.currentTimeMillis() + mins * 60_000L).apply()
    }
}
