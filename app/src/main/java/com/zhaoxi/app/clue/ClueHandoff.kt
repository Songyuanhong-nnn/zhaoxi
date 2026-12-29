package com.zhaoxi.app.clue

import android.content.Context
import org.json.JSONObject

/**
 * 通知服务 → 确认弹窗的结构化线索交接（写入应用私有 SharedPreferences，防跨进程冷启动 Intent 截断正文）。
 * 只保留最新一条，读取后校验 clueKey 匹配且在 10 分钟有效期内，避免「行程扫描测试弹窗」误读旧邮件。
 */
object ClueHandoff {
    private const val PREFS = "zhaoxi_clue_handoff"
    @Volatile var latestIntentId: String = ""

    data class Entry(val key: String, val title: String, val body: String, val sender: String, val sourceLabel: String, val ts: Long)

    fun put(ctx: Context, key: String, title: String, body: String, sender: String, sourceLabel: String) {
        val j = JSONObject().apply {
            put("key", key.take(200)); put("title", title.take(600)); put("body", body.take(12000))
            put("sender", sender.take(80)); put("sourceLabel", sourceLabel.take(24)); put("ts", System.currentTimeMillis())
        }
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("latest", j.toString()).commit()
    }

    fun find(ctx: Context, key: String, maxAgeMs: Long = 10 * 60 * 1000L): Entry? {
        val raw = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("latest", null) ?: return null
        val j = runCatching { JSONObject(raw) }.getOrNull() ?: return null
        val k = j.optString("key")
        if (key.isNotBlank() && k != key) return null
        val ts = j.optLong("ts", 0L)
        if (System.currentTimeMillis() - ts > maxAgeMs) return null
        return Entry(k, j.optString("title"), j.optString("body"), j.optString("sender"), j.optString("sourceLabel"), ts)
    }
}
