package com.zhaoxi.app.sync

import android.content.Context
import com.zhaoxi.app.data.TaskItem
import com.zhaoxi.app.data.TaskStore
import com.zhaoxi.app.data.TaskType
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate

/**
 * v2.5.3 · 朝夕 MCP 日程同步。
 *
 * 同一份日程数据存在 MCP 服务上：
 *  - 手机 AI Agent（小爱同学等）通过 MCP 工具（add_schedule / list_schedule / complete_task …）读写；
 *  - 手机 App / 网页版通过 REST（GET/PUT /api/state）拉取与合并推送。
 * 地址填 MCP 地址（…/mcp…），请求时自动换成 …/api/state…，保留 sharecode 等查询参数。
 */
object McpSync {
    const val DEFAULT_URL = "https://zhaoxi-mcp.app.workbuddy.host/mcp"
    private const val PREFS = "zhaoxi_mcp_sync"

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun url(ctx: Context): String = prefs(ctx).getString("url", "")?.trim().orEmpty().ifBlank { DEFAULT_URL }
    fun token(ctx: Context): String = prefs(ctx).getString("token", "").orEmpty()
    fun auto(ctx: Context): Boolean = prefs(ctx).getBoolean("auto", false)
    fun hasCustomUrl(ctx: Context): Boolean = prefs(ctx).getString("url", "")?.trim().isNullOrBlank().not()
    fun lastAt(ctx: Context): Long = prefs(ctx).getLong("lastAt", 0L)

    fun setConfig(ctx: Context, url: String, token: String) {
        val u = url.trim().ifBlank { DEFAULT_URL }
        prefs(ctx).edit().putString("url", u).putString("token", token.trim()).apply()
    }
    fun setAuto(ctx: Context, on: Boolean) { prefs(ctx).edit().putBoolean("auto", on).apply() }
    fun markSynced(ctx: Context) { prefs(ctx).edit().putLong("lastAt", System.currentTimeMillis()).apply() }

    /** v2.7：只把本次新增 / 修改的事项推到服务器，不重传全部历史。 */
    fun dirtyIds(ctx: Context): Set<String> = prefs(ctx).getStringSet("dirty_ids", emptySet())?.toSet() ?: emptySet()
    fun addDirty(ctx: Context, id: String) { prefs(ctx).edit().putStringSet("dirty_ids", dirtyIds(ctx) + id).apply() }
    fun clearDirty(ctx: Context, ids: Set<String>) { prefs(ctx).edit().putStringSet("dirty_ids", dirtyIds(ctx) - ids).apply() }
    fun clearAllDirty(ctx: Context) { prefs(ctx).edit().remove("dirty_ids").apply() }
    fun clearDeleted(ctx: Context) { prefs(ctx).edit().remove("deleted").apply() }

    /** 已删除但尚未被服务器确认的墓碑：id → 删除时间。 */
    fun deleted(ctx: Context): JSONObject {
        val raw = prefs(ctx).getString("deleted", null)
        return runCatching { JSONObject(raw ?: "{}") }.getOrElse { JSONObject() }
    }
    fun rememberDeleted(ctx: Context, id: String, ts: Long) {
        val o = deleted(ctx)
        o.put(id, ts)
        prefs(ctx).edit().putString("deleted", o.toString()).apply()
    }

    /** 把 …/mcp… 换成 …/api/state…；裸域名则补 /api/state。 */
    fun apiUrl(raw: String): String {
        val u = URL(raw.trim())
        var path = u.path.orEmpty().trimEnd('/')
        path = when {
            path.endsWith("/mcp") -> path.dropLast(4) + "/api/state"
            path.endsWith("/api/state") -> path
            else -> path + "/api/state"
        }
        if (!path.startsWith("/")) path = "/$path"
        val port = if (u.port > 0) ":${u.port}" else ""
        val q = if (u.query.isNullOrEmpty()) "" else "?${u.query}"
        return "${u.protocol}://${u.host}$port$path$q"
    }

    /** 发一次 JSON 请求，返回解析后的 JSONObject；非 2xx 抛异常。 */
    fun request(ctx: Context, method: String, body: String? = null): JSONObject {
        val conn = (URL(apiUrl(url(ctx))).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 8000
            readTimeout = 15000
            setRequestProperty("Accept", "application/json")
            token(ctx).takeIf { it.isNotBlank() }?.let { setRequestProperty("X-Auth-Token", it) }
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
        }
        try {
            if (body != null) conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val text = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) throw IllegalStateException("HTTP $code")
            return JSONObject(text)
        } finally {
            conn.disconnect()
        }
    }

    fun taskToJson(t: TaskItem): JSONObject = JSONObject().apply {
        put("id", t.id); put("title", t.title); put("type", t.type.name); put("date", t.date)
        put("time", t.time ?: JSONObject.NULL)
        put("important", t.important); put("isDeadline", t.isDeadline)
        put("note", t.note); put("done", t.done); put("createdAt", t.createdAt)
        put("remindMinutes", t.remindMinutes); put("source", t.source)
        put("updatedAt", t.updatedAt)
        put("advanceRemindMins", t.advanceRemindMins.joinToString(","))
        put("memoryPhoto", t.memoryPhoto)
        put("endTime", t.endTime ?: JSONObject.NULL)
        put("itemKind", t.itemKind)
    }

    fun taskFromJson(o: JSONObject): TaskItem = TaskItem(
        id = o.optString("id", TaskStore.newId()),
        title = o.optString("title", "未命名事项"),
        type = TaskType.fromName(o.optString("type", "TASK")),
        date = o.optString("date", LocalDate.now().toString()).take(10),
        time = o.optString("time", "").takeIf { it.isNotBlank() && it != "null" },
        important = o.optBoolean("important", false),
        isDeadline = o.optBoolean("isDeadline", false),
        done = o.optBoolean("done", false),
        createdAt = o.optLong("createdAt", System.currentTimeMillis()),
        remindMinutes = o.optInt("remindMinutes", 30),
        note = o.optString("note", ""),
        source = o.optString("source", "mcp"),
        updatedAt = o.optLong("updatedAt", 0L),
        advanceRemindMins = o.optString("advanceRemindMins", "").split(",").mapNotNull { it.trim().toIntOrNull() }.filter { it in 1..10080 }.distinct().sorted(),
        memoryPhoto = o.optString("memoryPhoto", ""),
        endTime = if (o.has("endTime") && !o.isNull("endTime")) o.optString("endTime").trim().takeIf { it.isNotBlank() } else null,
        itemKind = o.optString("itemKind", "")
    )

    fun tasksToArray(list: List<TaskItem>): JSONArray = JSONArray().apply { list.forEach { put(taskToJson(it)) } }

    /** 对自测 / 单测暴露：把两份任务按 id + updatedAt 合并。 */
    fun mergeById(local: List<TaskItem>, remote: JSONArray, deleted: Map<String, Long>): List<TaskItem> {
        val map = LinkedHashMap<String, TaskItem>()
        local.forEach { map[it.id] = it }
        deleted.forEach { (id, ts) -> val cur = map[id]; if (cur != null && ts > cur.updatedAt) map.remove(id) }
        for (i in 0 until remote.length()) {
            val o = remote.optJSONObject(i) ?: continue
            val rt = taskFromJson(o)
            val d = deleted[rt.id]
            if (d != null && d > rt.updatedAt) continue
            val cur = map[rt.id]
            if (cur == null) map[rt.id] = rt else if (rt.updatedAt > cur.updatedAt) map[rt.id] = rt
        }
        return map.values.toList()
    }
}
