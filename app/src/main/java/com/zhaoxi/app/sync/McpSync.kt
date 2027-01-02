package com.zhaoxi.app.sync

import android.content.Context
import com.zhaoxi.app.data.TaskItem
import com.zhaoxi.app.data.ProcessSchedule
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
    // 云端中转默认完全关闭、无任何预置地址常量；只有用户亲自填写保存（user_configured=true）才生效
    private const val PREFS = "zhaoxi_mcp_sync"

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    // v2.29.0：彻底取消云端 MCP 中转（云端站点已下线）。MCP 只允许本机 Agent ↔ 本机 App（127.0.0.1）直连，不读写任何云端中转。
    private fun clearLegacyCloudConfig(ctx: Context) {
        val p = prefs(ctx)
        if (p.contains("url") || p.getBoolean("auto", false)) {
            p.edit().remove("url").remove("token").putBoolean("user_configured", false).putBoolean("auto", false).apply()
        }
    }
    fun hasCustomUrl(ctx: Context): Boolean = false
    fun url(ctx: Context): String { clearLegacyCloudConfig(ctx); return "" }
    fun token(ctx: Context): String = ""
    fun auto(ctx: Context): Boolean { clearLegacyCloudConfig(ctx); return false }
    fun lastAt(ctx: Context): Long = prefs(ctx).getLong("lastAt", 0L)

    fun setConfig(ctx: Context, url: String, token: String) { clearLegacyCloudConfig(ctx) }
    fun setAuto(ctx: Context, on: Boolean) { clearLegacyCloudConfig(ctx) }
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
        if (id.isBlank() || ts <= 0L) return
        val o = deleted(ctx)
        if (o.optLong(id, 0L) > ts) return
        o.put(id, ts)
        prefs(ctx).edit().putString("deleted", pruneJsonTsMap(o, 1500).toString()).apply()
    }

    /** 已删除内容指纹（date|cleanTitle|time）→ 删除时间：防云端换 id 或折叠合并后的孪生条目复活。 */
    fun deletedFingerprints(ctx: Context): Map<String, Long> {
        val raw = prefs(ctx).getString("deleted_fp", null)
        val o = runCatching { JSONObject(raw ?: "{}") }.getOrElse { JSONObject() }
        val out = LinkedHashMap<String, Long>()
        val keys = o.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            out[k] = o.optLong(k, 0L)
        }
        return out
    }

    fun rememberDeletedFingerprint(ctx: Context, fp: String, ts: Long) {
        if (fp.isBlank() || ts <= 0L) return
        val o = runCatching { JSONObject(prefs(ctx).getString("deleted_fp", "{}") ?: "{}") }.getOrElse { JSONObject() }
        if (o.optLong(fp, 0L) > ts) return
        o.put(fp, ts)
        prefs(ctx).edit().putString("deleted_fp", pruneJsonTsMap(o, 800).toString()).apply()
    }

    private fun pruneJsonTsMap(o: JSONObject, maxEntries: Int): JSONObject {
        val entries = ArrayList<Pair<String, Long>>()
        val keys = o.keys()
        while (keys.hasNext()) { val k = keys.next(); entries.add(k to o.optLong(k, 0L)) }
        val keep = entries.sortedByDescending { it.second }.take(maxEntries)
        val out = JSONObject()
        for ((k, v) in keep) out.put(k, v)
        return out
    }

    fun isFingerprintBlocked(t: TaskItem, blockedMap: Map<String, Long>): Boolean {
        if (blockedMap.isEmpty()) return false
        return com.zhaoxi.app.data.ScheduleDedup.fingerprintOf(t) in blockedMap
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
        clearLegacyCloudConfig(ctx)
        throw IllegalStateException("云端 MCP 中转已停用（不再使用云端服务器），请改用本机直连地址 127.0.0.1 连接手机本地 Agent")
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

    fun taskFromJson(o: JSONObject): TaskItem {
        val rawTime = o.optString("time", "").takeIf { it.isNotBlank() && it != "null" }
        val normTime = ProcessSchedule.normalizeHm(rawTime) ?: rawTime?.let { s ->
            Regex("(\\d{1,2})\\s*[:点时]\\s*(\\d{1,2})?").find(s)?.let { m ->
                val hh = m.groupValues[1].toIntOrNull(); val mm = m.groupValues[2].ifBlank { "0" }.toIntOrNull()
                if (hh != null && mm != null && hh in 0..23 && mm in 0..59) "%02d:%02d".format(hh, mm) else null
            }
        }
        val endRaw = when {
            o.has("endTime") && !o.isNull("endTime") -> o.optString("endTime").trim()
            o.has("timeEnd") && !o.isNull("timeEnd") -> o.optString("timeEnd").trim()
            else -> ""
        }
        val note = o.optString("note", "")
        val resolvedEnd = ProcessSchedule.normalizeHm(endRaw) ?: Regex("(\\d{1,2}:\\d{2})\\s*[–\\-~—]\\s*(\\d{1,2}:\\d{2})").find(note)?.let {
            ProcessSchedule.normalizeHm(it.groupValues[2])
        }
        val kindRaw = o.optString("itemKind", "")
        val rawSource = o.optString("source", "").trim()
        // 凡从云端 MCP 拉下来的任务统一保留/规范为 mcp 来源（即便远端误写 manual 或空串，也不回写本机日历且纳入自动源判重）
        val normSource = if (rawSource.startsWith("mcp")) rawSource else "mcp"
        val baseItem = TaskItem(
            id = o.optString("id", TaskStore.newId()),
            title = o.optString("title", "未命名事项"),
            type = TaskType.fromName(o.optString("type", "TASK")),
            date = o.optString("date", LocalDate.now().toString()).take(10),
            time = normTime,
            important = o.optBoolean("important", false),
            isDeadline = o.optBoolean("isDeadline", false),
            done = o.optBoolean("done", false),
            createdAt = o.optLong("createdAt", System.currentTimeMillis()),
            remindMinutes = o.optInt("remindMinutes", 30),
            note = note,
            source = normSource,
            updatedAt = o.optLong("updatedAt", 0L),
            advanceRemindMins = o.optString("advanceRemindMins", "").split(",").mapNotNull { it.trim().toIntOrNull() }.filter { it in 1..10080 }.distinct().sorted(),
            memoryPhoto = o.optString("memoryPhoto", ""),
            endTime = resolvedEnd,
            itemKind = kindRaw
        )
        return ProcessSchedule.normalizeItem(baseItem)
    }

    fun tasksToArray(list: List<TaskItem>): JSONArray = JSONArray().apply { list.forEach { put(taskToJson(it)) } }

    /** 对自测 / 单测暴露：把两份任务按 id + updatedAt 合并，并额外按内容槽位折叠不同 id 的重复日程。 */
    fun mergeById(local: List<TaskItem>, remote: JSONArray, deleted: Map<String, Long>): List<TaskItem> =
        mergeDetailed(local, remote, deleted).merged

    data class MergeDetail(val merged: List<TaskItem>, val droppedIds: Set<String>)

    /**
     * 除按 id 合并外，再做一层内容级幂等：
     * 同日期 + 清洗标题重叠 + 时间相容的两条未完成事项（例如本机 MCP 写的 mcp_xxx 与云端 MCP 写的 t-xxx），
     * 只保留一条（优先保留本地已有 id 以避免闹钟/组件键抖动；若远端 updatedAt 明显更新则吸收其字段内容到保留项）。
     */
    fun mergeDetailed(local: List<TaskItem>, remote: JSONArray, deleted: Map<String, Long>): MergeDetail {
        val map = LinkedHashMap<String, TaskItem>()
        local.forEach { map[it.id] = it }
        deleted.forEach { (id, ts) -> val cur = map[id]; if (cur != null && ts > cur.updatedAt) map.remove(id) }
        val droppedIds = LinkedHashSet<String>()
        val remoteList = ArrayList<TaskItem>()
        for (i in 0 until remote.length()) {
            val o = remote.optJSONObject(i) ?: continue
            val rt = taskFromJson(o)
            if (com.zhaoxi.app.data.MockTaskLogic.isMock(rt)) continue  // mock 测试任务绝不从云端回流
            val d = deleted[rt.id]
            if (d != null && d > rt.updatedAt) continue
            remoteList.add(rt)
        }
        for (rt in remoteList) {
            val cur = map[rt.id]
            if (cur != null) {
                if (rt.updatedAt > cur.updatedAt) map[rt.id] = rt.copy(done = cur.done || rt.done)
                continue
            }
            // 跨 id 内容级判重（含一方已完成但属自动来源的情形：已完成同槽项同样拦截未完成副本复活）
            val sameSlotKey = map.entries.firstOrNull { (_, ex) ->
                com.zhaoxi.app.data.ScheduleDedup.crossSourceDuplicate(ex, rt) ||
                    (!ex.done && !rt.done && com.zhaoxi.app.data.ScheduleDedup.sameSlot(ex, rt) && ex.id != rt.id)
            }?.key
            if (sameSlotKey != null) {
                val keep = map[sameSlotKey]!!
                if (!keep.done && rt.done && rt.updatedAt >= keep.updatedAt) {
                    map[sameSlotKey] = keep.copy(done = true, updatedAt = rt.updatedAt)
                } else if (!keep.done && !rt.done && rt.updatedAt > keep.updatedAt) {
                    // 吸收远端较新的修改到本地保留 id 上（保留本地来源与 id 稳定）
                    map[sameSlotKey] = rt.copy(id = keep.id, createdAt = keep.createdAt, source = keep.source, done = false)
                }
                droppedIds.add(rt.id)
                continue
            }
            map[rt.id] = rt
        }
        // 若本地自身已经存在跨 id 重复（历史版本残留），也折叠一次（保留完成状态）
        val finalList = ArrayList<TaskItem>()
        for (t in map.values) {
            val idx = finalList.indices.firstOrNull { i ->
                val k = finalList[i]
                com.zhaoxi.app.data.ScheduleDedup.crossSourceDuplicate(k, t) ||
                    (!k.done && !t.done && k.id != t.id && com.zhaoxi.app.data.ScheduleDedup.sameSlot(k, t))
            }
            if (idx != null) {
                val k = finalList[idx]
                if (!k.done && t.done) finalList[idx] = k.copy(done = true)
                droppedIds.add(t.id)
                continue
            }
            finalList.add(t)
        }
        return MergeDetail(finalList, droppedIds)
    }
}
