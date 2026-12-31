package com.zhaoxi.app.rocket

import android.content.Context

/** 星舰航空日志本机持久化（只存本机 SharedPreferences，不上传任何云端）。 */
object StarshipLogStore {
    private const val PREFS = "zhaoxi_starship_logs"
    private const val KEY_ITEMS = "items_v1"

    fun load(ctx: Context): List<RocketFlightLogic.VoyageLog> = runCatching {
        val raw = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_ITEMS, "") ?: ""
        raw.split("\n").mapNotNull { line -> if (line.isBlank()) null else RocketFlightLogic.decodeLogLine(line) }.take(40)
    }.getOrDefault(emptyList())

    fun add(ctx: Context, entry: RocketFlightLogic.VoyageLog) {
        val cur = load(ctx)
        val next = (listOf(entry) + cur.filterNot { it.ticketNo == entry.ticketNo }).take(40)
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_ITEMS, next.joinToString("\n") { RocketFlightLogic.encodeLogLine(it) }).apply()
    }
}
