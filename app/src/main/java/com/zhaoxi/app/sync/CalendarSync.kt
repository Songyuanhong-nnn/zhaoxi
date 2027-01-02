package com.zhaoxi.app.sync

import com.zhaoxi.app.data.CalendarSyncMode

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import com.zhaoxi.app.data.TaskItem
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.util.TimeZone

/**
 * v2.5.4：把朝夕事项直接写进手机系统日历（CalendarContract），不再靠导出 .ics 文件。
 * 每个事项在本机 prefs 记一份 taskId → eventId 映射：改时间/标题会更新对应事件，删掉事项或已过期则移除事件。
 */
object CalendarSync {
    private const val PREFS = "zhaoxi_calendar_sync"
    private const val KEY_UNLINKED = "unlinked_keep_cal_event_ids"
    const val READ = Manifest.permission.READ_CALENDAR
    const val WRITE = Manifest.permission.WRITE_CALENDAR
    val PERMISSIONS = arrayOf(READ, WRITE)

    fun hasPermission(ctx: Context): Boolean =
        ctx.checkSelfPermission(READ) == PackageManager.PERMISSION_GRANTED &&
            ctx.checkSelfPermission(WRITE) == PackageManager.PERMISSION_GRANTED

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** 朝夕自己写入手机日历的事件 ID 集合：从手机日历反向导入正式任务时必须排除，防止双向同步复制成两份。 */
    fun ownedEventIds(ctx: Context): Set<Long> {
        val map = runCatching { JSONObject(prefs(ctx).getString("map", "{}") ?: "{}") }.getOrElse { JSONObject() }
        val out = HashSet<Long>()
        for (k in map.keys()) {
            val id = map.optJSONObject(k)?.optLong("eventId", -1L) ?: -1L
            if (id > 0) out.add(id)
        }
        // 已被用户在「仅 App 删除」中解除绑定的系统日历事件：同样禁止当作外部事件反向导回 App
        out.addAll(unlinkedEventIds(ctx))
        return out
    }

    /** 用户「仅从 App 删除」后留在手机日历里的放手保护事件 ID 集合（App 不再读写、不再复用、不再导入）。 */
    fun unlinkedEventIds(ctx: Context): Set<Long> {
        val raw = prefs(ctx).getStringSet(KEY_UNLINKED, emptySet()) ?: emptySet()
        return raw.mapNotNull { it.toLongOrNull() }.filter { it > 0L }.toSet()
    }

    fun mappedEventId(ctx: Context, taskId: String): Long {
        val map = runCatching { JSONObject(prefs(ctx).getString("map", "{}") ?: "{}") }.getOrElse { JSONObject() }
        return map.optJSONObject(taskId)?.optLong("eventId", -1L) ?: -1L
    }

    /** 除本任务外其它 App 任务的映射事件与放手保护事件集合（删除日历事件时绝不误删）。 */
    @Synchronized
    fun protectedEventIdsExcluding(ctx: Context, excludeTaskId: String): Set<Long> {
        val map = runCatching { JSONObject(prefs(ctx).getString("map", "{}") ?: "{}") }.getOrElse { JSONObject() }
        val out = HashSet<Long>(unlinkedEventIds(ctx))
        for (k in map.keys()) {
            if (k == excludeTaskId) continue
            val id = map.optJSONObject(k)?.optLong("eventId", -1L) ?: -1L
            if (id > 0L) out.add(id)
        }
        return out
    }

    /** 「仅从 App 删除」：解除映射但绝不删除系统日历事件，并把系统事件 ID 记入放手保护集，防止后续同步再写回或清理它。 */
    @Synchronized
    fun unlinkKeepSystemEvent(ctx: Context, taskId: String) {
        val p = prefs(ctx)
        val map = runCatching { JSONObject(p.getString("map", "{}") ?: "{}") }.getOrElse { JSONObject() }
        val evId = map.optJSONObject(taskId)?.optLong("eventId", -1L) ?: -1L
        map.remove(taskId)
        val nextUnlinked = HashSet(unlinkedEventIds(ctx))
        if (evId > 0L) nextUnlinked.add(evId)
        p.edit()
            .putString("map", map.toString())
            .putStringSet(KEY_UNLINKED, nextUnlinked.map { it.toString() }.toSet())
            .apply()
    }

    @Synchronized
    fun removeMappingOnly(ctx: Context, taskId: String) {
        val p = prefs(ctx)
        val map = runCatching { JSONObject(p.getString("map", "{}") ?: "{}") }.getOrElse { JSONObject() }
        if (map.has(taskId)) {
            map.remove(taskId)
            p.edit().putString("map", map.toString()).apply()
        }
    }

    /** 查询与任务同日相近时刻的系统日历实例（含重复规则展开实例），供「手机日历和 App 都删除」匹配。 */
    fun queryCandidateEventsForDelete(ctx: Context, task: TaskItem): List<com.zhaoxi.app.data.CalEventLite> {
        if (!hasPermission(ctx)) return emptyList()
        val startMs = startMillis(task)
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon()
            .appendPath((startMs - 3 * 3600_000L).toString())
            .appendPath((startMs + 3 * 3600_000L).toString())
            .build()
        val proj = arrayOf(CalendarContract.Instances.EVENT_ID, CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN)
        val out = ArrayList<com.zhaoxi.app.data.CalEventLite>()
        runCatching {
            ctx.contentResolver.query(uri, proj, null, null, null)?.use { c ->
                while (c.moveToNext()) {
                    out.add(com.zhaoxi.app.data.CalEventLite(c.getLong(0), c.getString(1).orEmpty(), c.getLong(2)))
                }
            }
        }
        return out
    }

    fun deleteSystemEventsByIds(ctx: Context, eventIds: Set<Long>): Int {
        if (!hasPermission(ctx) || eventIds.isEmpty()) return 0
        var n = 0
        for (id in eventIds) {
            if (id <= 0L || id in unlinkedEventIds(ctx)) continue
            val deleted = runCatching {
                ctx.contentResolver.delete(ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, id), null, null)
            }.getOrDefault(0)
            if (deleted > 0) n += deleted
        }
        return n
    }

    /** 优先本地日历 / 主日历，其次任意可写（CAL_ACCESS_CONTRIBUTOR 及以上）的日历。 */
    private fun pickCalendarId(ctx: Context): Long? {
        val proj = arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.ACCOUNT_TYPE,
            CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL,
            CalendarContract.Calendars.IS_PRIMARY,
            CalendarContract.Calendars.VISIBLE
        )
        var best: Long? = null
        var bestScore = Int.MIN_VALUE
        runCatching {
            ctx.contentResolver.query(CalendarContract.Calendars.CONTENT_URI, proj, null, null, null)?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getLong(0)
                    val type = c.getString(1) ?: ""
                    val access = c.getInt(2)
                    val primary = c.getInt(3)
                    val visible = c.getInt(4)
                    if (access < CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR) continue
                    var score = 0
                    if (type == CalendarContract.ACCOUNT_TYPE_LOCAL) score += 50
                    if (primary == 1) score += 30
                    if (visible == 1) score += 10
                    if (type.contains("google", true)) score += 15
                    if (score > bestScore) { bestScore = score; best = id }
                }
            }
        }
        return best
    }

    private fun zonedMillis(date: LocalDate, time: LocalTime): Long =
        LocalDateTime.of(date, time).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun startMillis(t: TaskItem): Long = zonedMillis(t.localDate(), t.localTime() ?: LocalTime.of(9, 0))

    private fun endMillis(t: TaskItem): Long {
        val endDt = com.zhaoxi.app.data.ProcessSchedule.endDateTime(t)
        if (endDt != null) return java.time.LocalDateTime.of(endDt.toLocalDate(), endDt.toLocalTime())
            .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        return zonedMillis(t.localDate(), t.localTime()?.plusMinutes(60) ?: LocalTime.of(9, 45))
    }

    private fun eventExists(ctx: Context, id: Long): Boolean {
        if (id <= 0) return false
        var ok = false
        runCatching {
            ctx.contentResolver.query(
                ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, id),
                arrayOf(CalendarContract.Events._ID), null, null, null
            )?.use { ok = it.moveToFirst() }
        }
        return ok
    }

    private fun addReminder(ctx: Context, eventId: Long) {
        runCatching {
            val cv = ContentValues().apply {
                put(CalendarContract.Reminders.EVENT_ID, eventId)
                put(CalendarContract.Reminders.MINUTES, 30)
                put(CalendarContract.Reminders.METHOD, CalendarContract.Reminders.METHOD_ALERT)
            }
            ctx.contentResolver.insert(CalendarContract.Reminders.CONTENT_URI, cv)
        }
    }

    /** 只把用户在朝夕自己创建的日程镜像进手机日历；手机日历导入项/MCP 同步项绝不回写（否则手机日历里会出现两份并回灌成双份）。 */
    fun shouldMirrorToSystemCalendar(t: TaskItem): Boolean {
        // MOCK 模拟任务：不论日历同步方向如何设置（双向/只推/只读/关），一律只在 App 内，绝不写入手机日历
        if (com.zhaoxi.app.data.MockTaskLogic.isMock(t)) return false
        // 手机日历导入项、内置节日与内置触发生成项、MCP / 云端 Agent 来源项绝不回写手机日历（防双写回灌与节日进系统日历）
        val nonMirrorSources = setOf("device_calendar", "festival", "holiday", "builtin_festival", "work_schedule")
        if (t.source in nonMirrorSources) return false
        if (t.source.startsWith("mcp") || t.source.startsWith("festival")) return false
        if (t.id.startsWith("dc_") || t.id.startsWith("mcp") || t.id.startsWith("mock_")) return false
        if (t.id.startsWith("t-") || t.id.startsWith("fest") || t.id.startsWith("holiday_")) return false
        return true
    }

    private fun findSameTitleEvents(ctx: Context, calId: Long, title: String, startMs: Long): List<Long> {
        val out = ArrayList<Long>()
        val handsOff = unlinkedEventIds(ctx)
        runCatching {
            val proj = arrayOf(CalendarContract.Events._ID, CalendarContract.Events.TITLE)
            val sel = "${CalendarContract.Events.CALENDAR_ID}=? AND ${CalendarContract.Events.DTSTART}>=? AND ${CalendarContract.Events.DTSTART}<=?"
            val args = arrayOf(calId.toString(), (startMs - 60_000L).toString(), (startMs + 60_000L).toString())
            ctx.contentResolver.query(CalendarContract.Events.CONTENT_URI, proj, sel, args, null)?.use { c ->
                while (c.moveToNext()) {
                    val eid = c.getLong(0)
                    if (eid !in handsOff && c.getString(1).orEmpty().trim() == title.trim()) out.add(eid)
                }
            }
        }
        return out
    }

    /** 清理此前历史版本误写进手机日历的「日历导入项 / MCP 同步项」镜像，以及已删除任务的残留事件。 */
    @Synchronized
    fun cleanupStaleMirrors(ctx: Context, currentTasks: List<TaskItem>) {
        if (!CalendarSyncMode.allowsWrite(com.zhaoxi.app.data.CalendarSyncDirectionStore.mode(ctx))) return
        if (!hasPermission(ctx)) return
        val p = prefs(ctx)
        val map = runCatching { JSONObject(p.getString("map", "{}") ?: "{}") }.getOrElse { JSONObject() }
        val byId = currentTasks.associateBy { it.id }
        var changed = false
        for (k in map.keys().asSequence().toList()) {
            val t = byId[k]
            val evId = map.optJSONObject(k)?.optLong("eventId", -1L) ?: -1L
            if (t == null || !shouldMirrorToSystemCalendar(t)) {
                val handsOff = evId in unlinkedEventIds(ctx)
                if (evId > 0 && !handsOff) runCatching { ctx.contentResolver.delete(ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, evId), null, null) }
                map.remove(k)
                changed = true
            }
        }
        if (changed) p.edit().putString("map", map.toString()).apply()
    }

    /** 同步一次：新增 / 更新 / 删除镜像事件；返回给界面的一句话。 */
    fun sync(ctx: Context, tasks: List<TaskItem>): String {
        if (!CalendarSyncMode.allowsWrite(com.zhaoxi.app.data.CalendarSyncDirectionStore.mode(ctx))) return "当前日历同步方向为「只读取/关闭」，不会写入手机日历（可在日历右上角设置中切换方向）"
        if (!hasPermission(ctx)) return "还没有日历权限，无法写入手机日历"
        val calId = pickCalendarId(ctx) ?: return "手机里没有可写入的日历账户（请先在系统日历里登录账户或新建本地日历）"
        val map = runCatching { JSONObject(prefs(ctx).getString("map", "{}") ?: "{}") }.getOrElse { JSONObject() }
        val tz = TimeZone.getDefault().id
        val today = LocalDate.now().minusDays(1).toString()
        val future = tasks.filter { it.date >= today && shouldMirrorToSystemCalendar(it) }
        val keep = HashSet<String>()
        var added = 0; var updated = 0; var removed = 0
        for (t in future) {
            keep.add(t.id)
            val sig = "v2|${t.title}|${t.date}|${t.time ?: ""}|${t.endTime ?: ""}|${t.note}|${t.done}"
            val prev = map.optJSONObject(t.id)
            val cv = ContentValues().apply {
                put(CalendarContract.Events.CALENDAR_ID, calId)
                put(CalendarContract.Events.TITLE, t.title)
                put(CalendarContract.Events.DESCRIPTION, "zhaoxi-owned:" + t.id + "\n" + t.note)
                put(CalendarContract.Events.DTSTART, startMillis(t))
                put(CalendarContract.Events.DTEND, endMillis(t))
                put(CalendarContract.Events.EVENT_TIMEZONE, tz)
                put(CalendarContract.Events.HAS_ALARM, if (t.done) 0 else 1)
            }
            val existId = prev?.optLong("eventId", -1L) ?: -1L
            if (prev != null && prev.optString("sig") == sig && eventExists(ctx, existId)) continue
            try {
                if (existId > 0 && eventExists(ctx, existId)) {
                    val n = ctx.contentResolver.update(
                        ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, existId), cv, null, null
                    )
                    if (n > 0) {
                        updated++
                        map.put(t.id, JSONObject().put("eventId", existId).put("sig", sig))
                        if (!t.done) addReminder(ctx, existId)
                        continue
                    }
                }
                // 插入前先查手机日历是否已有同日同标题同开始时刻事件（如云同步换过 eventId 或旧版漏记 map），有则复用更新并清理多余重复行
                val startMsNow = startMillis(t)
                val existingSame = findSameTitleEvents(ctx, calId, t.title, startMsNow)
                val reusedId = existingSame.firstOrNull { it == existId } ?: existingSame.firstOrNull() ?: -1L
                if (reusedId > 0) {
                    ctx.contentResolver.update(ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, reusedId), cv, null, null)
                    updated++
                    map.put(t.id, JSONObject().put("eventId", reusedId).put("sig", sig))
                    if (!t.done) addReminder(ctx, reusedId)
                } else {
                    val uri = ctx.contentResolver.insert(CalendarContract.Events.CONTENT_URI, cv)
                    val id = uri?.lastPathSegment?.toLongOrNull() ?: -1L
                if (id > 0) {
                    added++
                    map.put(t.id, JSONObject().put("eventId", id).put("sig", sig))
                    if (!t.done) addReminder(ctx, id)
                }
                }
                // 清理同一事件在同一日历下重复出现的孪生行（保留 map 里记录的那一个）
                val keepEv = map.optJSONObject(t.id)?.optLong("eventId", -1L) ?: -1L
                for (dupEv in findSameTitleEvents(ctx, calId, t.title, startMillis(t))) {
                    if (dupEv > 0 && dupEv != keepEv) runCatching {
                        ctx.contentResolver.delete(ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, dupEv), null, null)
                    }
                }
            } catch (e: Exception) {
                // 单条失败不影响其它事项
            }
        }
        // 映射里有、但事项已不存在（或已过期）→ 删掉手机日历里的事件
        val mapped = map.keys().asSequence().toList()
        for (k in mapped) {
            if (keep.contains(k)) continue
            val evId = map.optJSONObject(k)?.optLong("eventId", -1L) ?: -1L
            if (evId > 0 && evId !in unlinkedEventIds(ctx)) runCatching {
                ctx.contentResolver.delete(ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, evId), null, null)
            }
            removed++
            map.remove(k)
        }
        prefs(ctx).edit().putString("map", map.toString()).apply()
        val parts = mutableListOf<String>()
        if (added > 0) parts.add("新增 $added")
        if (updated > 0) parts.add("更新 $updated")
        if (removed > 0) parts.add("移除 $removed")
        return if (parts.isEmpty()) "手机日历已是最新（共 ${future.size} 项）" else "已同步到手机日历：${parts.joinToString("，")}"
    }

    /** 同步删除可用性实时核查结果：仅当 hasPermission 且 eventIds 非空时 UI 才展示「手机日历和 App 都删除」。 */
    data class BothDeleteCheck(
        val hasPermission: Boolean,
        val eventIds: Set<Long>,
        val matchedButReadOnly: Boolean,
        val reason: String
    )

    private fun otherTaskMappedEventIds(ctx: Context, selfTaskId: String): Set<Long> {
        val map = runCatching { JSONObject(prefs(ctx).getString("map", "{}") ?: "{}") }.getOrElse { JSONObject() }
        val out = HashSet<Long>()
        for (k in map.keys()) {
            if (k == selfTaskId) continue
            val id = map.optJSONObject(k)?.optLong("eventId", -1L) ?: -1L
            if (id > 0L) out.add(id)
        }
        return out
    }

    /** 在系统日历里实时核查该任务是否真实含有「可写」事件（必须在 IO 线程调用）。 */
    fun checkBothDelete(ctx: Context, task: TaskItem): BothDeleteCheck {
        if (!hasPermission(ctx)) return BothDeleteCheck(false, emptySet(), false, "未授予日历读写权限")
        val knownIds = LinkedHashSet<Long>()
        val mid = mappedEventId(ctx, task.id)
        if (mid > 0L) knownIds.add(mid)
        knownIds.addAll(com.zhaoxi.app.data.DeviceCalendarAutoSync.importedSystemEventIdsForTask(ctx, task.id))
        val otherMapped = otherTaskMappedEventIds(ctx, task.id)

        val zone = ZoneId.systemDefault()
        val tStart = task.localTime() ?: LocalTime.of(0, 0)
        val baseStartMs = LocalDateTime.of(task.localDate(), tStart).atZone(zone).toInstant().toEpochMilli()
        val winStart = baseStartMs - 24L * 3600_000L
        val winEnd = baseStartMs + 36L * 3600_000L

        // 1) Instances 窗口候选
        val base = LinkedHashMap<Long, com.zhaoxi.app.data.CalEventLite>()
        runCatching {
            val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().appendPath(winStart.toString()).appendPath(winEnd.toString()).build()
            val proj = arrayOf(
                CalendarContract.Instances.EVENT_ID,
                CalendarContract.Instances.TITLE,
                CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.ALL_DAY,
                CalendarContract.Instances.CALENDAR_ID
            )
            ctx.contentResolver.query(uri, proj, null, null, null)?.use { c ->
                while (c.moveToNext()) {
                    val eid = c.getLong(0)
                    if (eid <= 0L) continue
                    val calId = c.getLong(4)
                    base[eid] = com.zhaoxi.app.data.CalEventLite(eid, c.getString(1).orEmpty(), c.getLong(2), calId, c.getInt(3) == 1)
                }
            }
        }

        // 2) 已知精确映射 eventId 若不在窗口候选内，直接从 Events 表按 _id 精确补查（跨天/全天/重复规则也能命中）
        val missingKnown = knownIds.filter { it !in base }
        if (missingKnown.isNotEmpty()) {
            val placeholders = missingKnown.joinToString(",") { "?" }
            runCatching {
                ctx.contentResolver.query(
                    CalendarContract.Events.CONTENT_URI,
                    arrayOf(CalendarContract.Events._ID, CalendarContract.Events.TITLE, CalendarContract.Events.DTSTART, CalendarContract.Events.ALL_DAY, CalendarContract.Events.CALENDAR_ID),
                    "${CalendarContract.Events._ID} IN ($placeholders)",
                    missingKnown.map { it.toString() }.toTypedArray(),
                    null
                )?.use { c ->
                    while (c.moveToNext()) {
                        val eid = c.getLong(0)
                        if (eid > 0L) base[eid] = com.zhaoxi.app.data.CalEventLite(eid, c.getString(1).orEmpty(), c.getLong(2), c.getLong(4), c.getInt(3) == 1)
                    }
                }
            }
        }
        if (base.isEmpty()) return BothDeleteCheck(true, emptySet(), false, "手机日历中未找到对应事件")

        // 3) 查询日历账户可写级别（CAL_ACCESS_CONTRIBUTOR 及以上才允许第三方删除）
        val accessByCal = HashMap<Long, Int>()
        runCatching {
            ctx.contentResolver.query(
                CalendarContract.Calendars.CONTENT_URI,
                arrayOf(CalendarContract.Calendars._ID, CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL),
                null, null, null
            )?.use { c ->
                while (c.moveToNext()) accessByCal[c.getLong(0)] = c.getInt(1)
            }
        }

        // 4) 核对 Events.DELETED 标志，过滤已被标记软删除的行
        val idsAll = base.keys.toList()
        val deletedIds = HashSet<Long>()
        val placeholders = idsAll.joinToString(",") { "?" }
        runCatching {
            ctx.contentResolver.query(
                CalendarContract.Events.CONTENT_URI,
                arrayOf(CalendarContract.Events._ID),
                "${CalendarContract.Events._ID} IN ($placeholders) AND ${CalendarContract.Events.DELETED}=1",
                idsAll.map { it.toString() }.toTypedArray(),
                null
            )?.use { c ->
                while (c.moveToNext()) deletedIds.add(c.getLong(0))
            }
        }

        val enriched = base.values.map { ev ->
            val access = accessByCal[ev.calendarId] ?: Int.MIN_VALUE
            val writable = access >= CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR
            ev.copy(writable = writable, deleted = ev.eventId in deletedIds)
        }
        val writableIds = com.zhaoxi.app.data.TaskDeletePolicy.selectDeletableBothIds(task, baseStartMs, knownIds, otherMapped, enriched)
        if (writableIds.isNotEmpty()) {
            return BothDeleteCheck(true, writableIds, false, "手机日历已找到 ${writableIds.size} 条可同步删除事件")
        }
        val matchedNonWritable = com.zhaoxi.app.data.TaskDeletePolicy.selectDeletableBothIds(
            task, baseStartMs, knownIds, otherMapped, enriched.map { it.copy(writable = true) }
        )
        if (matchedNonWritable.isNotEmpty()) {
            return BothDeleteCheck(true, emptySet(), true, "对应事件位于只读日历账户中")
        }
        return BothDeleteCheck(true, emptySet(), false, "手机日历中未找到可删除的对应事件")
    }

    private fun systemEventPresentNotDeleted(ctx: Context, eventId: Long): Boolean {
        var present = false
        runCatching {
            ctx.contentResolver.query(
                ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, eventId),
                arrayOf(CalendarContract.Events._ID, CalendarContract.Events.DELETED),
                null, null, null
            )?.use { c ->
                if (c.moveToFirst()) {
                    present = c.getInt(1) != 1
                }
            }
        }
        return present
    }

    /**
     * 执行显式「都删除」：先从放手保护集移除本次用户明确要删的 ID 解除静默跳过，再删除并逐个回查 Events 确认消失（DELETED=1 视为已删）。
     * 返回 Pair(确认已删除的 eventIds, 未删除成功的 eventIds)。
     */
    @Synchronized
    fun deleteSystemEventsVerified(ctx: Context, eventIds: Set<Long>): Pair<Set<Long>, Set<Long>> {
        if (!hasPermission(ctx) || eventIds.isEmpty()) return Pair(emptySet(), eventIds)
        val p = prefs(ctx)
        val restUnlinked = HashSet(unlinkedEventIds(ctx)).apply { removeAll(eventIds) }
        p.edit().putStringSet(KEY_UNLINKED, restUnlinked.map { it.toString() }.toSet()).commit()

        val gone = LinkedHashSet<Long>()
        val failed = LinkedHashSet<Long>()
        for (id in eventIds) {
            if (id <= 0L) continue
            runCatching { ctx.contentResolver.delete(ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, id), null, null) }
            if (!systemEventPresentNotDeleted(ctx, id)) { gone.add(id); continue }
            runCatching {
                ctx.contentResolver.delete(
                    CalendarContract.Events.CONTENT_URI,
                    "${CalendarContract.Events._ID}=?",
                    arrayOf(id.toString())
                )
            }
            if (!systemEventPresentNotDeleted(ctx, id)) gone.add(id) else failed.add(id)
        }
        return Pair(gone, failed)
    }

    /** BOTH 真删除收尾：清理映射并把已删系统 eventId 纳入 ownedEventIds 排除集，即使云端日历延迟恢复也不导回 App。 */
    @Synchronized
    fun markBothDeletedGuard(ctx: Context, taskId: String, deletedSystemIds: Set<Long>) {
        removeMappingOnly(ctx, taskId)
        val merged = (unlinkedEventIds(ctx) + deletedSystemIds.filter { it > 0L }).distinct().takeLast(2500)
        prefs(ctx).edit().putStringSet(KEY_UNLINKED, merged.map { it.toString() }.toSet()).commit()
    }
}
