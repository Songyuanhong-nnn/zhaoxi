package com.zhaoxi.app.data

import android.content.Context
import com.zhaoxi.app.state.ZhaoxiState
import com.zhaoxi.app.sync.CalendarSync
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/**
 * 手机日历 → 朝夕正式任务/进程 的自动同步执行器（v2.21.1）。
 * 默认开启自动导入；App 回到前台、进入日历页或点击手动同步时触发。
 */
object DeviceCalendarAutoSync {
    private const val PREFS = "zhaoxi_device_cal_autosync"
    private const val KEY_ENABLED = "auto_import_enabled"
    private const val KEY_STATE = "import_state_v1"
    private const val KEY_LAST_RUN = "last_run_ms"
    private const val KEY_SUMMARY = "last_summary"

    private val mutex = Mutex()

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isEnabled(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_ENABLED, true)

    fun setEnabled(ctx: Context, value: Boolean) {
        prefs(ctx).edit().putBoolean(KEY_ENABLED, value).apply()
    }

    fun lastSummary(ctx: Context): String = prefs(ctx).getString(KEY_SUMMARY, "").orEmpty()

    private fun loadState(ctx: Context): DeviceCalendarImportPlan.ImportState {
        val p = prefs(ctx)
        val jsonStr = p.getString(KEY_STATE, null) ?: return DeviceCalendarImportPlan.ImportState()
        return runCatching {
            val root = JSONObject(jsonStr)
            val recObj = root.optJSONObject("records") ?: JSONObject()
            val recs = LinkedHashMap<String, DeviceCalendarImportPlan.ImportedRecord>()
            for (k in recObj.keys()) {
                val o = recObj.optJSONObject(k) ?: continue
                val tid = o.optString("taskId", "")
                if (tid.isBlank()) continue
                recs[k] = DeviceCalendarImportPlan.ImportedRecord(tid, o.optString("sig", ""), o.optBoolean("managed", true))
            }
            val arr = root.optJSONArray("removed") ?: JSONArray()
            val removed = ArrayList<String>()
            for (i in 0 until arr.length()) {
                val s = arr.optString(i, "")
                if (s.isNotBlank()) removed.add(s)
            }
            val fpArr = root.optJSONArray("removedFp") ?: JSONArray()
            val removedFps = ArrayList<String>()
            for (i in 0 until fpArr.length()) {
                val s = fpArr.optString(i, "")
                if (s.isNotBlank()) removedFps.add(s)
            }
            DeviceCalendarImportPlan.ImportState(recs, removed, removedFps)
        }.getOrElse { DeviceCalendarImportPlan.ImportState() }
    }

    private fun saveState(ctx: Context, st: DeviceCalendarImportPlan.ImportState, summary: String) {
        val recObj = JSONObject()
        for ((k, r) in st.records) {
            recObj.put(k, JSONObject().put("taskId", r.taskId).put("sig", r.sig).put("managed", r.managed))
        }
        val arr = JSONArray()
        st.removedKeys.takeLast(1500).forEach { arr.put(it) }
        val fpArr = JSONArray()
        st.removedFingerprints.takeLast(1500).forEach { fpArr.put(it) }
        val root = JSONObject().put("records", recObj).put("removed", arr).put("removedFp", fpArr)
        prefs(ctx).edit()
            .putString(KEY_STATE, root.toString())
            .putLong(KEY_LAST_RUN, System.currentTimeMillis())
            .putString(KEY_SUMMARY, summary)
            .apply()
    }

    /** 读取导入映射表中本任务对应的系统日历真实 eventId（来自 "sys:<eventId>:<date>" 键，精确不歧义）。 */
    @Synchronized
    fun importedSystemEventIdsForTask(ctx: Context, taskId: String): Set<Long> {
        val st = loadState(ctx)
        val out = LinkedHashSet<Long>()
        for ((key, rec) in st.records) {
            if (rec.taskId != taskId) continue
            if (key.startsWith("sys:")) {
                val id = key.removePrefix("sys:").substringBefore(":").toLongOrNull()
                if (id != null && id > 0L) out.add(id)
            }
        }
        return out
    }

    fun isDeviceCalendarTask(task: TaskItem): Boolean =
        task.source == DeviceCalendarImportPlan.SOURCE_DEVICE || task.id.startsWith("dc_")

    /** 用户手动删除时需要写入防复活黑名单的自动来源：手机日历导入项 + 内置公共节日项。 */
    fun isManualDeleteTrackedTask(task: TaskItem): Boolean =
        isDeviceCalendarTask(task) || task.source == DeviceCalendarImportPlan.SOURCE_FESTIVAL

    /**
     * 用户在朝夕删除一条手机日历导入日程时立即写入持久防复活黑名单（不等下次同步才发现缺失）。
     * 同时记录映射 key 与内容指纹：即使手机云端重建日历事件换了新 eventId，相同日程也不会再被读回朝夕。
     */
    /** 用户在删除确认框选择「仅从 App 删除（不再读写）」：对任何来源写入持久指纹黑名单，手机日历/系统同步绝不再拉回。 */
    @Synchronized
    fun recordAppDeletionNoResync(ctx: Context, task: TaskItem) {
        val st = loadState(ctx)
        val keysToRemove = st.records.filterValues { it.taskId == task.id }.keys
        val nextRecords = st.records.filterKeys { it !in keysToRemove }
        val nextRemovedKeys = (st.removedKeys + keysToRemove).distinct().takeLast(1500)
        val fp = ScheduleDedup.fingerprintOf(task)
        val nextFps = (st.removedFingerprints + fp).distinct().takeLast(1500)
        saveState(ctx, DeviceCalendarImportPlan.ImportState(nextRecords, nextRemovedKeys, nextFps), lastSummary(ctx))
    }

    @Synchronized
    fun recordManualDeletion(ctx: Context, task: TaskItem) {
        if (!isManualDeleteTrackedTask(task)) return
        val st = loadState(ctx)
        val keysToRemove = st.records.filterValues { it.taskId == task.id }.keys
        val nextRecords = st.records.filterKeys { it !in keysToRemove }
        val nextRemovedKeys = (st.removedKeys + keysToRemove).distinct().takeLast(1500)
        val fp = ScheduleDedup.fingerprintOf(task)
        val nextFps = (st.removedFingerprints + fp).distinct().takeLast(1500)
        saveState(ctx, DeviceCalendarImportPlan.ImportState(nextRecords, nextRemovedKeys, nextFps), lastSummary(ctx))
    }

    /**
     * 执行一次导入：内置节日日期始终兜底计算（即便手机无节假日日历）；系统日历读取需 READ_CALENDAR 权限。
     * @param force true 时忽略 60 秒节流（手动点击「立即同步」）
     */
    suspend fun syncNow(ctx: Context, state: ZhaoxiState, force: Boolean = false): String {
        val appCtx = ctx.applicationContext
        val allowReadByMode = CalendarSyncMode.allowsRead(CalendarSyncDirectionStore.mode(appCtx))
        val canReadSystemCalendar = allowReadByMode && DeviceCalendar.hasPermission(appCtx) && (force || isEnabled(appCtx))

        return mutex.withLock {
            val nowMs = System.currentTimeMillis()
            val lastMs = prefs(appCtx).getLong(KEY_LAST_RUN, 0L)
            // 节流只针对读取系统日历（且防止时钟回拨负差永久拦截）；内置节日兜底走下方纯本地 plan 幂等合并、始终执行
            if (!force && canReadSystemCalendar && nowMs - lastMs in 0L until 60_000L) {
                return@withLock lastSummary(appCtx).ifBlank { "手机日历刚刚已同步过（1 分钟内自动节流）" }
            }

            val today = LocalDate.now()
            // 严格区分「读取成功但日历为空」与「读取异常/半截数据」：读取失败本轮绝不清理/改写已有日历镜像
            val eventsOrNull = if (canReadSystemCalendar) withContext(Dispatchers.IO) {
                runCatching { DeviceCalendar.eventsBetweenOrNull(appCtx, today, today.plusDays(180)) }.getOrNull()
            } else null
            if (canReadSystemCalendar && eventsOrNull == null) {
                return@withLock "手机日历本次读取暂不稳定，已保留现有日程不做清理（稍后自动重试）"
            }
            val planResult = withContext(Dispatchers.IO) {
                val readOk = canReadSystemCalendar && eventsOrNull != null
                val events = eventsOrNull ?: emptyList()
                if (readOk) runCatching { CalendarSync.cleanupStaleMirrors(appCtx, state.data.tasks) }
                val selfIds = if (readOk) runCatching { CalendarSync.ownedEventIds(appCtx) }.getOrDefault(emptySet()) else emptySet()
                val builtins = HolidayExperience.builtinForYear(today.year) + HolidayExperience.builtinForYear(today.year + 1)
                val prev = loadState(appCtx)
                DeviceCalendarImportPlan.plan(
                    events = events,
                    builtinHolidays = builtins,
                    existingTasks = state.data.tasks,
                    selfEventIds = selfIds,
                    prevState = prev,
                    today = today,
                    trustMissingRecordAsDeletion = readOk
                )
            }

            withContext(Dispatchers.Main) {
                // 回到主线程后重新取最新 tasks，防止 IO 期间用户刚改了任务被旧快照覆盖
                val latest = state.data.tasks
                val latestById = latest.associateBy { it.id }
                val updatedMap = HashMap<String, TaskItem>()
                for (u in planResult.toUpdate) {
                    val cur = latestById[u.id]
                    if (cur != null && !cur.done) updatedMap[u.id] = u.copy(done = cur.done, important = cur.important)
                }
                val existingIds = latestById.keys
                val merged = ArrayList<TaskItem>(latest.size + planResult.toAdd.size)
                val orphanDrop = planResult.removedTaskIds
                for (t in latest) if (t.id !in orphanDrop) merged.add(updatedMap[t.id] ?: t)
                for (a in planResult.toAdd) {
                    if (a.id !in existingIds) merged.add(a)
                }
                var normalizedCount = 0
                val normalizedMerged = merged.map { t ->
                    val n = ProcessSchedule.normalizeItem(t)
                    if (n != t) normalizedCount++ else 0
                    n
                }
                // 用户冲突弹窗显式选「都保留」的条目永不自动折叠；其余跨源同槽（含已完成拦截复活）折叠
                val manualKeep = appCtx.getSharedPreferences("zhaoxi_manual_keep_ids", Context.MODE_PRIVATE).getStringSet("ids", emptySet())?.toSet() ?: emptySet()
                val (collapsedTasks, collapseRemap) = ScheduleDedup.collapseAutoSourceDuplicates(normalizedMerged, manualKeep)
                val dd = DeviceCalendarImportPlan.pruneManagedDuplicates(collapsedTasks)
                val combinedRemap = HashMap<String, String>()
                for ((k, v) in collapseRemap) combinedRemap[k] = ScheduleDedup.resolveKeptId(v, dd.remappedTaskIds)
                for ((k, v) in dd.remappedTaskIds) combinedRemap[k] = ScheduleDedup.resolveKeptId(v, combinedRemap)
                val applied = updatedMap.size + planResult.toAdd.size + planResult.removedTaskIds.size + dd.removedCount + collapseRemap.size + normalizedCount
                if (applied > 0 || planResult.removedTaskIds.isNotEmpty()) {
                    state.replaceTasks(dd.tasks)
                    // 仅对被折叠掉的非日历确定性 id（如重复 mcp id）写云端删除墓碑；dc_ 项已通过 records 重定向到保留项，不写删除指纹防误杀
                    val nowMs = System.currentTimeMillis()
                    for (dropId in collapseRemap.keys) {
                        runCatching { com.zhaoxi.app.sync.McpSync.rememberDeleted(appCtx, dropId, nowMs) }
                    }
                    // 系统日历已消失而被孤儿回收的镜像 id 同样写云端墓碑：云端即使还存旧镜像也不再拉回
                    for (goneId in planResult.removedTaskIds) {
                        runCatching { com.zhaoxi.app.sync.McpSync.rememberDeleted(appCtx, goneId, nowMs) }
                    }
                }
                val finalById = dd.tasks.associateBy { it.id }
                val remappedRecords = HashMap(planResult.nextState.records.mapValues { (_, r) ->
                    val targetId = ScheduleDedup.resolveKeptId(r.taskId, combinedRemap)
                    val keptTask = finalById[targetId]
                    // 若已合并到非日历来源保留项上，改为 managed=false（不覆盖用户/MCP 原条目内容）
                    val stillManagedSource = keptTask == null || keptTask.source in listOf(DeviceCalendarImportPlan.SOURCE_DEVICE, DeviceCalendarImportPlan.SOURCE_FESTIVAL)
                    r.copy(taskId = targetId, managed = r.managed && stillManagedSource)
                })
                val cleanedNextState = DeviceCalendarImportPlan.ImportState(remappedRecords, planResult.nextState.removedKeys, planResult.nextState.removedFingerprints)
                DeviceCalendarPresenceRegistry.onSyncCompleted(remappedRecords.values.map { it.taskId }.toSet())
                val summary = if (planResult.toAdd.isEmpty() && planResult.toUpdate.isEmpty() && planResult.removedTaskIds.isEmpty()) {
                    "手机日历已同步：普通日程、生日、纪念日与公共节假日均已是最新（无新增变化）"
                } else {
                    val parts = ArrayList<String>()
                    if (planResult.addedSpecial > 0) parts.add("生日/纪念日/节日 +${planResult.addedSpecial}")
                    if (planResult.addedOrdinary > 0) parts.add("普通日程 +${planResult.addedOrdinary}")
                    if (planResult.toUpdate.isNotEmpty()) parts.add("更新 ${planResult.toUpdate.size}")
                    if (planResult.removedTaskIds.isNotEmpty()) parts.add("移除系统日历已不存在镜像 ${planResult.removedTaskIds.size}")
                    "已从手机日历同步到朝夕正式日程：${parts.joinToString("，")}"
                }
                saveState(appCtx, cleanedNextState, summary)
                summary
            }
        }
    }
}
