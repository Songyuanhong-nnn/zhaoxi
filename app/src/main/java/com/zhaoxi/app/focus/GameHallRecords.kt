package com.zhaoxi.app.focus

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * v2.14：游戏厅「纪录榜」—— 纯本机的「工分记录前三」与「时长记录前三」。
 * 不再连云端公共工分总榜（避免看到一堆陌生测试账号的莫名大数字），只记本机真实得到的奖励与专注分钟。
 */
object GameHallRecords {
    private const val PREFS = "zhaoxi_hall_records"

    data class Entry(val value: Int, val label: String, val time: String, val dedupeKey: String)

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun parseEntries(raw: String): List<Entry> {
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        val out = mutableListOf<Entry>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            out.add(Entry(o.optInt("value", 0), o.optString("label", ""), o.optString("time", ""), o.optString("key", "")))
        }
        return out
    }

    fun insertTop3(current: List<Entry>, entry: Entry): List<Entry> =
        (current.filterNot { it.dedupeKey == entry.dedupeKey } + entry)
            .sortedWith(compareByDescending<Entry> { it.value }.thenByDescending { it.time })
            .take(3)

    private fun read(ctx: Context, key: String): List<Entry> = parseEntries(prefs(ctx).getString(key, "[]") ?: "[]")

    private fun write(ctx: Context, key: String, list: List<Entry>) {
        val arr = JSONArray()
        list.forEach { e -> arr.put(JSONObject().apply { put("value", e.value); put("label", e.label); put("time", e.time); put("key", e.dedupeKey) }) }
        prefs(ctx).edit().putString(key, arr.toString()).apply()
    }

    fun recordCoins(ctx: Context, amount: Int, label: String, dedupeKey: String = "") {
        if (amount <= 0) return
        val now = System.currentTimeMillis()
        val stamp = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(now))
        val dk = dedupeKey.ifBlank { "${label}_${now / 60_000L}" }
        write(ctx, "coins", insertTop3(read(ctx, "coins"), Entry(amount, label.take(18), stamp, dk)))
    }

    fun recordFocus(ctx: Context, minutes: Int, dedupeKey: String = "") {
        if (minutes <= 0) return
        val now = System.currentTimeMillis()
        val stamp = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(now))
        write(ctx, "focus", insertTop3(read(ctx, "focus"), Entry(minutes, "${minutes} 分钟专注", stamp, dedupeKey.ifBlank { "focus_$now" })))
    }

    fun topCoins(ctx: Context): List<Entry> = read(ctx, "coins")
    fun topFocus(ctx: Context): List<Entry> = read(ctx, "focus")
}
