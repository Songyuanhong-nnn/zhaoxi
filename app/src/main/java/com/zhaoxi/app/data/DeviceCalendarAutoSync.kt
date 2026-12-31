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

    fun isDeviceCalendarTask(task: TaskItem): Boolean =
        task.source == DeviceCalendarImportPlan.SOURCE_DEVICE || task.id.startsWith("dc_")

    /**
     * 用户在朝夕删除一条手机日历导入日程时立即写入持久防复活黑名单（不等下次同步才发现缺失）。
     * 同时记录映射 key 与内容指纹：即使手机云端重建日历事件换了新 eventId，相同日程也不会再被读回朝夕。
     */
    @Synchronized
    fun recordManualDeletion(ctx: Context, task: TaskItem) {
        if (!isDeviceCalendarTask(task)) return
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
        if (!DeviceCalendar.hasPermission(appCtx)) {
            return "未授权读取手机日历（授权后普通日程、生日、纪念日和公共节假日会自动进入正式日程）"
        }
        if (!force && !isEnabled(appCtx)) return "手机日历自动导入已关闭，可在日历小工具里开启"

        return mutex.withLock {
            val nowMs = System.currentTimeMillis()
            val lastMs = prefs(appCtx).getLong(KEY_LAST_RUN, 0L)
            if (!force && nowMs - lastMs < 60_000L) {
                return@withLock lastSummary(appCtx).ifBlank { "手机日历刚刚已同步过（1 分钟内自动节流）" }
            }

            val planResult = withContext(Dispatchers.IO) {
                val today = LocalDate.now()
                val events = runCatching { DeviceCalendar.eventsBetween(appCtx, today, today.plusDays(180)) }.getOrDefault(emptyList())
                val selfIds = runCatching { CalendarSync.ownedEventIds(appCtx) }.getOrDefault(emptySet())
                val builtins = HolidayExperience.builtinForYear(today.year) + HolidayExperience.builtinForYear(today.year + 1)
                val prev = loadState(appCtx)
                DeviceCalendarImportPlan.plan(
                    events = events,
                    builtinHolidays = builtins,
                    existingTasks = state.data.tasks,
                    selfEventIds = selfIds,
                    prevState = prev,
                    today = today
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
                for (t in latest) merged.add(updatedMap[t.id] ?: t)
                for (a in planResult.toAdd) {
                    if (a.id !in existingIds) merged.add(a)
                }
                val dd = DeviceCalendarImportPlan.pruneManagedDuplicates(merged)
                val applied = updatedMap.size + (merged.size - latest.size) + dd.removedCount
                if (applied > 0) {
                    state.replaceTasks(dd.tasks)
                }
                val remappedRecords = HashMap(planResult.nextState.records.mapValues { (_, r) ->
                    val target = dd.remappedTaskIds[r.taskId]
                    if (target != null) r.copy(taskId = target) else r
                })
                val cleanedNextState = DeviceCalendarImportPlan.ImportState(remappedRecords, planResult.nextState.removedKeys, planResult.nextState.removedFingerprints)
                val summary = if (planResult.toAdd.isEmpty() && planResult.toUpdate.isEmpty()) {
                    "手机日历已同步：普通日程、生日、纪念日与公共节假日均已是最新（无新增变化）"
                } else {
                    val parts = ArrayList<String>()
                    if (planResult.addedSpecial > 0) parts.add("生日/纪念日/节日 +${planResult.addedSpecial}")
                    if (planResult.addedOrdinary > 0) parts.add("普通日程 +${planResult.addedOrdinary}")
                    if (planResult.toUpdate.isNotEmpty()) parts.add("更新 ${planResult.toUpdate.size}")
                    "已从手机日历同步到朝夕正式日程：${parts.joinToString("，")}"
                }
                saveState(appCtx, cleanedNextState, summary)
                summary
            }
        }
    }
}
