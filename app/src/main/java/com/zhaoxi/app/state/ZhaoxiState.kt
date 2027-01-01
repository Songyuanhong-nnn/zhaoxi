package com.zhaoxi.app.state
import com.zhaoxi.app.data.MemoryItem

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.zhaoxi.app.ai.AiConfigStore
import com.zhaoxi.app.data.AppData
import com.zhaoxi.app.data.Course
import com.zhaoxi.app.data.DataExporter
import com.zhaoxi.app.data.DiaryEntry
import com.zhaoxi.app.data.ExamTicket
import com.zhaoxi.app.data.ExportResult
import com.zhaoxi.app.data.HealthData
import com.zhaoxi.app.data.Habit
import com.zhaoxi.app.data.LedgerEntry
import com.zhaoxi.app.data.WordCard
import com.zhaoxi.app.data.Profile
import com.zhaoxi.app.data.TaskItem
import com.zhaoxi.app.data.TaskStore
import com.zhaoxi.app.data.iso
import com.zhaoxi.app.notify.ReminderScheduler
import com.zhaoxi.app.parser.AdaptivePlanner
import com.zhaoxi.app.widget.TodayWidgetProvider
import com.zhaoxi.app.sync.McpSync
import com.zhaoxi.app.world.WorldState
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime

data class CheckInOutcome(val success: Boolean, val streak: Int, val best: Int)

class ZhaoxiState(private val appContext: Context) {

    var data by mutableStateOf(TaskStore.load(appContext))
        private set
    @Volatile private var suppressDirty = false
    @Volatile private var pendingServerCleanup = false

    init {
        ReminderScheduler.rescheduleAll(appContext, data)
        finishExpiredProcesses()
        // v2.7：打开 App 自动拉取最新日程；本机有新改动时只把改动推上去（双向、增量）
        if (McpSync.auto(appContext) && McpSync.hasCustomUrl(appContext)) {
            Thread {
                runCatching {
                    applyRemote(McpSync.request(appContext, "GET"))
                    val dirty = McpSync.dirtyIds(appContext)
                    if (dirty.isNotEmpty() || pendingServerCleanup) {
                        pendingServerCleanup = false
                        val remote = McpSync.request(appContext, "PUT", pushBody(true))
                        applyRemote(remote)
                        McpSync.clearDirty(appContext, dirty)
                    }
                    McpSync.clearDeleted(appContext)
                    McpSync.markSynced(appContext)
                }
            }.apply { isDaemon = true; start() }
        }
    }

    fun reload() {
        data = TaskStore.load(appContext)
    }

    // ------------------------------------------------------------ v2.6 日记本
    fun saveDiary(
        date: String, text: String, mood: String,
        tags: List<String> = emptyList(), photos: List<String> = emptyList(),
        gratitude: String = "", weather: String = ""
    ) {
        val entry = DiaryEntry(
            date = date, text = text.trim(), mood = mood.trim(), tags = tags, photos = photos,
            gratitude = gratitude.trim(), weather = weather, updatedAt = System.currentTimeMillis()
        )
        val rest = data.diary.filterNot { it.date == date }
        commit(data.copy(diary = (rest + entry).sortedByDescending { it.date }))
    }

    /** v2.10：新增或更新一条回忆录。 */
    fun saveMemory(item: MemoryItem) {
        val next = if (item.id.isBlank()) item.copy(id = "mem_${System.currentTimeMillis()}_${(100..999).random()}") else item
        val rest = data.memories.filterNot { it.id == next.id }
        commit(data.copy(memories = (rest + next).sortedByDescending { it.date }))
    }

    fun deleteMemory(id: String) {
        commit(data.copy(memories = data.memories.filterNot { it.id == id }))
    }

    fun deleteDiary(date: String) {
        commit(data.copy(diary = data.diary.filterNot { it.date == date }))
    }

    // 副作用（闹钟重排 + 5 个桌面组件刷新）放到后台串行线程执行并做代次合并：
    // 防止批量写入考试/课程时在主线程反复 IPC 导致 ANR/闪退（此前「采用本地 OCR 结果后闪退，重启后数据已写入」的根因之一）。
    private val sideEffectExecutor = java.util.concurrent.Executors.newSingleThreadExecutor { r ->
        Thread(r, "zhaoxi-commit-effects").apply { isDaemon = true }
    }
    @Volatile private var commitGen: Long = 0L

    private fun commit(newData: AppData) {
        if (!suppressDirty) {
            val old = data.tasks.associateBy { it.id }
            newData.tasks.forEach { t ->
                val p = old[t.id]
                if (p == null || p.updatedAt != t.updatedAt || p.done != t.done || p.title != t.title) runCatching { McpSync.addDirty(appContext, t.id) }
            }
        }
        data = newData
        runCatching { TaskStore.save(appContext, newData) }
        val gen = ++commitGen
        val appCtx = appContext.applicationContext
        sideEffectExecutor.execute {
            if (gen != commitGen) return@execute
            runCatching { ReminderScheduler.rescheduleAll(appCtx, newData) }
            runCatching { TodayWidgetProvider.refreshAll(appCtx) }
            runCatching { com.zhaoxi.app.widget.PetWidgetProvider.refreshAll(appCtx) }
            runCatching { com.zhaoxi.app.widget.TaskListWidgetProvider.refreshAll(appCtx) }
            runCatching { com.zhaoxi.app.widget.CheckInWidgetProvider.refreshAll(appCtx) }
            runCatching { com.zhaoxi.app.widget.DdlWidgetProvider.refreshAll(appCtx) }
            runCatching { com.zhaoxi.app.widget.FocusHeatmapWidgetProvider.refreshAll(appCtx) }
        }
    }

    fun toggleTask(id: String) {
        val current = data.tasks.firstOrNull { it.id == id } ?: return
        // v2.20.1：进程不走「勾选完成 / 取消完成」，由结束时刻自动结束
        if (current.isProcessItem) return
        val nextDone = !current.done
        commit(data.copy(tasks = data.tasks.map {
            if (it.id == id) it.copy(done = nextDone, updatedAt = System.currentTimeMillis()) else it
        }))
        if (nextDone) TaskCelebration.fire(current.title)
    }

    var lastSkippedDuplicateCount: Int = 0
        private set

    /** 写入任务并自动拦截与现有未完成事项同槽的重复项（返回实际新增条数）。 */
    fun addTasks(items: List<TaskItem>): Int = addTasksReplacing(emptyList(), items)

    /** v2.14：冲突确认后原子「替换/删除旧项 + 写入新项」，只落盘一次并同步维护 MCP 删除墓碑。 */
    fun addTasksReplacing(removeIds: Collection<String>, items: List<TaskItem>, forceKeepIds: Set<String> = emptySet()): Int {
        if (removeIds.isEmpty() && items.isEmpty()) { lastSkippedDuplicateCount = 0; return 0 }
        val now = System.currentTimeMillis()
        val rmSet = removeIds.toSet()
        data.tasks.filter { it.id in rmSet && com.zhaoxi.app.data.DeviceCalendarAutoSync.isManualDeleteTrackedTask(it) }
            .forEach { com.zhaoxi.app.data.DeviceCalendarAutoSync.recordManualDeletion(appContext, it) }
        removeIds.forEach { McpSync.rememberDeleted(appContext, it, now) }
        val rm = removeIds.toSet()
        val kept = data.tasks.filterNot { it.id in rm }
        val incoming = items.filter { it.id !in rm }.distinctBy { it.id }.map { com.zhaoxi.app.data.ProcessSchedule.normalizeItem(it).copy(updatedAt = now) }
        if (forceKeepIds.isNotEmpty()) rememberManualKeepIds(forceKeepIds)
        val (accepted, skipped) = com.zhaoxi.app.data.ScheduleDedup.partitionDuplicates(kept, incoming, forceKeepIds)
        lastSkippedDuplicateCount = skipped.size
        if (accepted.isNotEmpty() || removeIds.isNotEmpty()) commit(data.copy(tasks = kept + accepted))
        finishExpiredProcesses()
        return accepted.size
    }

    /** v2.20.1：把结束时间已到且未结束的进程自动置为结束（不触发任务彩带庆祝，同步取消提醒与桌面组件）。 */
    fun finishExpiredProcesses(now: java.time.LocalDateTime = java.time.LocalDateTime.now()): Int {
        val expired = com.zhaoxi.app.data.ProcessSchedule.expiredProcessIds(data.tasks, now)
        if (expired.isEmpty()) return 0
        val idSet = expired.toSet()
        val nowMs = System.currentTimeMillis()
        commit(data.copy(tasks = data.tasks.map { if (it.id in idSet) it.copy(done = true, updatedAt = nowMs) else it }))
        expired.forEach { runCatching { ReminderScheduler.cancelNotificationsForTask(appContext, it) } }
        return expired.size
    }

    private val manualKeepPrefs by lazy { appContext.getSharedPreferences("zhaoxi_manual_keep_ids", Context.MODE_PRIVATE) }

    private fun rememberManualKeepIds(ids: Set<String>) {
        val cur = manualKeepPrefs.getStringSet("ids", emptySet())?.toMutableSet() ?: mutableSetOf()
        cur.addAll(ids)
        val list = cur.toList().takeLast(200)
        manualKeepPrefs.edit().putStringSet("ids", list.toSet()).apply()
    }

    fun manualKeepIds(): Set<String> = manualKeepPrefs.getStringSet("ids", emptySet())?.toSet() ?: emptySet()

    /** 模拟录入：把拆解草稿打上 MOCK 标识写入 App（独立追加，不进冲突替换，绝不同步到日历/云端）。 */
    fun addMockTasks(items: List<TaskItem>): Int {
        if (items.isEmpty()) return 0
        val mocks = com.zhaoxi.app.data.MockTaskLogic.markMockAll(items, avoidIds = data.tasks.map { it.id }.toSet())
        commit(data.copy(tasks = data.tasks + mocks))
        return mocks.size
    }

    /** 一键删除全部 MOCK 模拟任务：写删除墓碑与取消提醒，绝不误删任何真实任务。 */
    fun clearAllMockTasks(): Int {
        val mockIds = data.tasks.filter { com.zhaoxi.app.data.MockTaskLogic.isMock(it) }.map { it.id }
        if (mockIds.isEmpty()) return 0
        val idSet = mockIds.toSet()
        val now = System.currentTimeMillis()
        mockIds.forEach { McpSync.rememberDeleted(appContext, it, now) }
        data.tasks.filter { it.id in idSet }.forEach { runCatching { ReminderScheduler.cancelNotificationsForTask(appContext, it.id) } }
        commit(data.copy(tasks = data.tasks.filterNot { it.id in idSet }))
        runCatching { ReminderScheduler.rescheduleAll(appContext, data) }
        return mockIds.size
    }

    fun removeTasks(ids: Collection<String>) {
        if (ids.isEmpty()) return
        addTasksReplacing(ids, emptyList())
    }

    fun updateTask(task: TaskItem) {
        val safeTask = com.zhaoxi.app.data.ProcessSchedule.normalizeItem(task)
        commit(data.copy(tasks = data.tasks.map { if (it.id == task.id) safeTask.copy(updatedAt = System.currentTimeMillis()) else it }))
    }

    /** v2.12：批量替换任务（请假调休平移用）。 */
    fun replaceTasks(updated: List<TaskItem>) { commit(data.copy(tasks = updated)) }

    /** v2.9.0：切换「重要日程」标记（今日优先卡 / 日历星标用）。 */
    fun toggleImportant(id: String) {
        commit(data.copy(tasks = data.tasks.map {
            if (it.id == id) it.copy(important = !it.important, updatedAt = System.currentTimeMillis()) else it
        }))
    }

    fun deleteTask(id: String) {
        data.tasks.firstOrNull { it.id == id && com.zhaoxi.app.data.DeviceCalendarAutoSync.isManualDeleteTrackedTask(it) }
            ?.let { com.zhaoxi.app.data.DeviceCalendarAutoSync.recordManualDeletion(appContext, it) }
        McpSync.rememberDeleted(appContext, id, System.currentTimeMillis())
        commit(data.copy(tasks = data.tasks.filterNot { it.id == id }))
    }

    /** 「仅从 App 删除（不再读写）」：退订系统日历映射且保留手机原事件，写指纹黑名单+云端删除墓碑防回读。 */
    fun deleteTaskAppOnlyNoResync(id: String) {
        val t = data.tasks.firstOrNull { it.id == id } ?: return
        com.zhaoxi.app.sync.CalendarSync.unlinkKeepSystemEvent(appContext, id)
        com.zhaoxi.app.data.DeviceCalendarAutoSync.recordAppDeletionNoResync(appContext, t)
        McpSync.rememberDeleted(appContext, id, System.currentTimeMillis())
        commit(data.copy(tasks = data.tasks.filterNot { it.id == id }))
    }

    /** 「手机日历和 App 都删除」的状态收尾：清理镜像映射、写指纹黑名单与云端墓碑并移除本机任务。 */
    fun completeBothDeletedInApp(id: String) {
        val t = data.tasks.firstOrNull { it.id == id }
        com.zhaoxi.app.sync.CalendarSync.removeMappingOnly(appContext, id)
        if (t != null) com.zhaoxi.app.data.DeviceCalendarAutoSync.recordAppDeletionNoResync(appContext, t)
        McpSync.rememberDeleted(appContext, id, System.currentTimeMillis())
        commit(data.copy(tasks = data.tasks.filterNot { it.id == id }))
    }

    // ------------------------------------------------------------ v2.5.3 MCP 日程同步

    private fun pushBody(dirtyOnly: Boolean = true): String {
        val root = JSONObject()
        val dirty = McpSync.dirtyIds(appContext)
        val list = (if (dirtyOnly) data.tasks.filter { it.id in dirty } else data.tasks)
            .filterNot { com.zhaoxi.app.data.DeviceCalendarAutoSync.isDeviceCalendarTask(it) || it.source == com.zhaoxi.app.data.DeviceCalendarImportPlan.SOURCE_FESTIVAL || com.zhaoxi.app.data.MockTaskLogic.isMock(it) }
        root.put("tasks", McpSync.tasksToArray(list))
        root.put("deleted", McpSync.deleted(appContext))
        return root.toString()
    }

    /** 用服务器合并后的状态更新本机：墓碑生效 + 同 id 取 updatedAt 更新的一方。 */
    private fun applyRemote(remote: JSONObject) {
        val delObj = remote.optJSONObject("deleted") ?: JSONObject()
        val delMap = LinkedHashMap<String, Long>()
        val keys = delObj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val ts = delObj.optLong(k, 0L)
            delMap[k] = ts
            McpSync.rememberDeleted(appContext, k, ts)
        }
        val remoteArr = remote.optJSONArray("tasks") ?: org.json.JSONArray()
        val detail = McpSync.mergeDetailed(data.tasks, remoteArr, delMap)
        val nowMs = System.currentTimeMillis()
        // 被内容级去重折叠掉的重复 id（无论本机还是远端产生）写入删除墓碑，下一次 PUT 同步到服务器一并清理
        if (detail.droppedIds.isNotEmpty()) {
            detail.droppedIds.forEach { id -> if (id !in delMap || nowMs > (delMap[id] ?: 0L)) McpSync.rememberDeleted(appContext, id, nowMs) }
            pendingServerCleanup = true
        }
        val merged = detail.merged.map { com.zhaoxi.app.data.ProcessSchedule.normalizeItem(it) }
        if (merged.size != data.tasks.size || merged.indices.any { merged[it] != data.tasks[it] }) {
            suppressDirty = true
            try { commit(data.copy(tasks = merged)) } finally { suppressDirty = false }
        }
    }

    fun mcpUrl(): String = McpSync.url(appContext)
    fun mcpToken(): String = McpSync.token(appContext)
    fun mcpAuto(): Boolean = McpSync.auto(appContext)
    fun mcpLastAt(): Long = McpSync.lastAt(appContext)

    fun setSfx(on: Boolean) { commit(data.copy(sfx = on)) }

    fun setMcpSync(url: String, token: String, auto: Boolean) {
        val cleanUrl = url.trim()
        McpSync.setConfig(appContext, cleanUrl, token)
        McpSync.setAuto(appContext, auto && cleanUrl.isNotEmpty())
    }

    /** 拉取：GET /api/state → 合并进本机。返回给界面提示的一句话。 */
    fun mcpPull(): String {
        if (McpSync.url(appContext).isBlank()) return "云端中转默认关闭且未填写地址，本次未联网拉取（本机直连 MCP 无需云端中转）"
        return runCatching {
        val remote = McpSync.request(appContext, "GET")
        applyRemote(remote)
        val dirty = McpSync.dirtyIds(appContext)
        if (dirty.isNotEmpty() || pendingServerCleanup) {
            pendingServerCleanup = false
            val r2 = McpSync.request(appContext, "PUT", pushBody(true))
            applyRemote(r2); McpSync.clearDirty(appContext, dirty); McpSync.clearDeleted(appContext)
        }
        McpSync.markSynced(appContext)
        "已自动拉取 · 本次推送 ${dirty.size} 项改动 · 共 ${data.tasks.size} 条事项"
        }.getOrElse { "拉取失败：${com.zhaoxi.app.sync.McpPrivacyLogic.redactForLogOrMessage(it.message ?: "网络错误")}" }
    }

    /** 推送：PUT /api/state（顺带把服务器的合并结果带回来）。 */
    fun mcpPush(): String {
        if (McpSync.url(appContext).isBlank()) return "云端中转默认关闭且未填写地址，本次未联网推送（本机直连 MCP 无需云端中转）"
        return runCatching {
        val dirty = McpSync.dirtyIds(appContext)
        val remote = McpSync.request(appContext, "PUT", pushBody(true))
        applyRemote(remote)
        McpSync.clearDirty(appContext, dirty); McpSync.clearDeleted(appContext)
        McpSync.markSynced(appContext)
        if (dirty.isEmpty()) "没有新的改动需要推送（只同步本次新增 / 修改）" else "已推送本次 ${dirty.size} 项改动 · 共 ${data.tasks.size} 条事项"
        }.getOrElse { "同步失败：${com.zhaoxi.app.sync.McpPrivacyLogic.redactForLogOrMessage(it.message ?: "网络错误")}" }
    }

    fun checkIn(): CheckInOutcome {
        val today = LocalDate.now()
        val todayIso = today.iso()
        if (todayIso in data.checkins) {
            return CheckInOutcome(false, TaskStore.streak(data.checkins, today), TaskStore.bestStreak(data.checkins))
        }
        val updated = data.copy(checkins = data.checkins + todayIso)
        commit(updated)
        return CheckInOutcome(true, TaskStore.streak(updated.checkins, today), TaskStore.bestStreak(updated.checkins))
    }

    /** 补签昨天：需要今天已专注 ≥ 10 分钟，并消耗 8 工分。返回 ok / done / focus / coins。 */
    fun makeupCheckin(): String {
        val today = LocalDate.now(); val todayIso = today.iso(); val y = today.minusDays(1).iso()
        if (y in data.checkins) return "done"
        if ((data.focus.dayMinutes[todayIso] ?: 0) < 10) return "focus"
        if (data.focus.coins < 8) return "coins"
        commit(data.copy(checkins = data.checkins + y, focus = data.focus.copy(coins = data.focus.coins - 8)))
        return "ok"
    }

    // ------------------------------------------------------------ 习惯项目

    fun selectHabit(id: String) {
        if (data.habits.none { it.id == id } || data.activeHabitId == id) return
        commit(data.copy(activeHabitId = id))
    }

    fun addHabit(
        name: String, iconKey: String, colorHex: String, note: String = "",
        remindTime: String = "", remindBasis: String = "每天"
    ): Habit {
        val habit = Habit(
            id = "habit-" + TaskStore.newId(),
            name = name.trim().ifBlank { "新习惯" }.take(8),
            iconKey = iconKey,
            colorHex = colorHex,
            note = note.trim().take(40),
            createdAt = System.currentTimeMillis(),
            remindTime = remindTime.trim(),
            remindBasis = remindBasis.ifBlank { "每天" }
        )
        commit(data.copy(habits = data.habits + habit, activeHabitId = habit.id))
        return habit
    }

    fun updateHabit(habit: Habit) {
        val clean = habit.copy(name = habit.name.trim().ifBlank { "习惯" }.take(8), note = habit.note.trim().take(40))
        commit(data.copy(habits = data.habits.map { if (it.id == clean.id) clean else it }))
    }

    fun deleteHabit(id: String) {
        val remaining = data.habits.filterNot { it.id == id }
        val active = if (data.activeHabitId == id) remaining.firstOrNull()?.id else data.activeHabitId
        commit(data.copy(habits = remaining, activeHabitId = active))
    }

    /** 习惯打卡：只允许今天及过去日期；返回操作后该日是否为已打卡。 */
    fun toggleHabitDate(habitId: String, dateIso: String): Boolean {
        val date = runCatching { LocalDate.parse(dateIso) }.getOrNull() ?: return false
        if (date.isAfter(LocalDate.now())) return false
        val habit = data.habits.firstOrNull { it.id == habitId } ?: return false
        val nowChecked = dateIso !in habit.records
        val newRecords = if (nowChecked) habit.records + dateIso else habit.records - dateIso
        commit(data.copy(habits = data.habits.map { if (it.id == habitId) it.copy(records = newRecords) else it }))
        return nowChecked
    }

    // ------------------------------------------------------------ 偏好

    fun setName(name: String) {
        val clean = name.trim().take(8)
        if (clean.isBlank()) return
        commit(data.copy(name = clean))
    }

    fun setDailyReminder(enabled: Boolean, time: String = data.dailyReminderTime) {
        commit(data.copy(dailyReminderEnabled = enabled, dailyReminderTime = time))
    }

    private var lastPlanBackup: List<TaskItem>? = null

    fun previewPlan(): AdaptivePlanner.PlanResult =
        AdaptivePlanner.plan(data.tasks, LocalDate.now(), LocalTime.now(), data.courses, data.termStart, data.periodTimes)

    fun applyPlanResult(result: AdaptivePlanner.PlanResult) {
        if (result.movedCount > 0 || result.extraTasks.isNotEmpty()) {
            lastPlanBackup = data.tasks
            commit(data.copy(tasks = result.tasks + result.extraTasks))
        }
    }

    fun undoLastPlan(): Boolean {
        val snap = lastPlanBackup ?: return false
        lastPlanBackup = null
        commit(data.copy(tasks = snap))
        return true
    }

    fun applyPlan(): AdaptivePlanner.PlanResult {
        val result = previewPlan()
        applyPlanResult(result)
        return result
    }

    /** 开启自动同步后：回前台或前台每 60 秒静默拉取一次云端 MCP 变更（合并落盘，失败静默）。 */
    fun mcpAutoSyncQuiet() {
        if (!McpSync.auto(appContext) || !McpSync.hasCustomUrl(appContext)) return
        Thread {
            runCatching { mcpPull() }
        }.apply { isDaemon = true; name = "zhaoxi-mcp-quiet-pull"; start() }
    }

    private val localMcpBridge by lazy {
        object : com.zhaoxi.app.mcp.ZhaoxiLocalMcp.Bridge {
            override fun snapshot(): List<TaskItem> = data.tasks

            override fun addDedup(items: List<TaskItem>): Pair<List<TaskItem>, List<TaskItem>> =
                synchronized(this@ZhaoxiState) {
                    val (added, skipped) = com.zhaoxi.app.mcp.ZhaoxiLocalMcpServer.computeDedup(data.tasks, items)
                    if (added.isNotEmpty()) {
                        val now = System.currentTimeMillis()
                        val stamped = added.map { it.copy(createdAt = now, updatedAt = now) }
                        commit(data.copy(tasks = data.tasks + stamped))
                    }
                    added to skipped
                }

            override fun updateAll(updated: List<TaskItem>) {
                synchronized(this@ZhaoxiState) {
                    val now = System.currentTimeMillis()
                    val map = updated.associateBy { it.id }
                    commit(data.copy(tasks = data.tasks.map { t -> map[t.id]?.copy(updatedAt = now) ?: t }))
                }
            }
        }
    }

    fun mcpBridge(): com.zhaoxi.app.mcp.ZhaoxiLocalMcp.Bridge = localMcpBridge

    fun exportData(): ExportResult = DataExporter.export(appContext, data)

    /** 导入备份：按 id 合并，同 id 覆盖，新 id 追加；不删除现有数据。 */
    fun importData(incoming: AppData): Pair<Int, Int> {
        val taskMap = data.tasks.associateBy { it.id }.toMutableMap()
        var added = 0
        var updated = 0
        incoming.tasks.forEach { t ->
            if (taskMap.containsKey(t.id)) updated++ else added++
            taskMap[t.id] = t
        }
        val habitMap = data.habits.associateBy { it.id }.toMutableMap()
        incoming.habits.forEach { habitMap[it.id] = it }
        val courseMap = data.courses.associateBy { it.id }.toMutableMap()
        incoming.courses.forEach { courseMap[it.id] = it }
        val examMap = data.exams.associateBy { it.id }.toMutableMap()
        incoming.exams.forEach { examMap[it.id] = it }

        commit(
            data.copy(
                tasks = taskMap.values.toList(),
                checkins = data.checkins + incoming.checkins,
                habits = habitMap.values.toList(),
                courses = courseMap.values.toList(),
                exams = examMap.values.toList(),
                profile = if (incoming.profile.filled) incoming.profile else data.profile,
                termStart = data.termStart.ifBlank { incoming.termStart },
                activeHabitId = data.activeHabitId ?: habitMap.values.firstOrNull()?.id
            )
        )
        return added to updated
    }

    // ------------------------------------------------------------ 课程 / 考试

    fun saveCourse(course: Course) {
        val exists = data.courses.any { it.id == course.id }
        val list = if (exists) data.courses.map { if (it.id == course.id) course else it }
        else data.courses + course
        commit(data.copy(courses = list))
    }

    /** 批量导入课程：只提交一次，按「星期+节次+课名+周次」去重；返回 (新增门数, 跳过重复门数)。 */
    fun saveCoursesBatch(courses: List<Course>): Pair<Int, Int> {
        if (courses.isEmpty()) return 0 to 0
        fun keyOf(c: Course) = "${c.weekday}|${c.startPeriod}|${c.endPeriod}|${c.name.trim()}|${c.weeks.trim()}"
        val existingKeys = data.courses.map { keyOf(it) }.toMutableSet()
        val existingIds = data.courses.map { it.id }.toSet()
        val byId = courses.filter { it.id in existingIds }.associateBy { it.id }
        var skipped = 0
        val added = mutableListOf<Course>()
        courses.distinctBy { keyOf(it) }.forEach { c ->
            if (c.id in existingIds) return@forEach
            if (existingKeys.add(keyOf(c))) added.add(c) else skipped++
        }
        val merged = data.courses.map { old -> byId[old.id] ?: old } + added
        commit(data.copy(courses = merged))
        return added.size to skipped
    }

    /** 批量保存考试：只提交一次并去除同内容重复项，强制清空准考证号；返回新增场数。 */
    fun saveExamsBatch(tickets: List<ExamTicket>): Int {
        if (tickets.isEmpty()) return 0
        fun keyOf(e: ExamTicket) = "${e.subject.trim()}|${e.date.trim()}|${e.startTime.trim()}|${e.place.trim()}|${e.seatNo.trim()}"
        val cleaned = tickets.map { it.copy(ticketNo = "") }.distinctBy { keyOf(it) }
        val oldKeys = data.exams.map { keyOf(it) }.toMutableSet()
        val newOnes = mutableListOf<ExamTicket>()
        cleaned.forEach { e ->
            if (data.exams.any { it.id == e.id }) return@forEach
            if (oldKeys.add(keyOf(e))) newOnes.add(e)
        }
        val updates = cleaned.filter { c -> data.exams.any { it.id == c.id } }
        val next = data.exams.map { old -> updates.firstOrNull { it.id == old.id } ?: old } + newOnes
        commit(data.copy(exams = next))
        return newOnes.size
    }

    fun deleteCourse(id: String) {
        commit(data.copy(courses = data.courses.filterNot { it.id == id }))
    }

    fun setTermStart(iso: String) {
        commit(data.copy(termStart = iso))
    }

    fun saveExam(ticket: ExamTicket) {
        val exists = data.exams.any { it.id == ticket.id }
        val list = if (exists) data.exams.map { if (it.id == ticket.id) ticket else it }
        else data.exams + ticket
        commit(data.copy(exams = list))
    }

    fun deleteExam(id: String) {
        commit(data.copy(exams = data.exams.filterNot { it.id == id }))
    }

    fun setPeriodTimes(times: List<String>) {
        if (times.size != 11) return
        commit(data.copy(periodTimes = times))
    }

    // ------------------------------------------------------------ 身份画像

    fun saveProfile(profile: Profile) {
        commit(data.copy(profile = profile))
    }

    /** v2.15：多设备云端合并结果写回（走正式 commit 持久化与桌面组件/提醒刷新）。 */
    fun applyCloudMergedData(next: AppData) {
        commit(next)
    }

    // ------------------------------------------------------------ 专注与成长

    /**
     * 完成一次专注：记录分钟数并结算经验与工分。
     * 经验：每分钟 2 点，满 25 分钟额外 10 点；工分：税务规则见 [Workshop.rewardCoins]。
     * @return 本次获得的工分（放弃/中断为 0）。
     */
    fun finishFocus(minutes: Int, abandoned: Boolean = false, enforced: Boolean = false): Int {
        val today = LocalDate.now().iso()
        val dayMap = data.focus.dayMinutes.toMutableMap()
        val gained = if (abandoned) 0 else minutes * 2 + if (minutes >= 25) 10 else 0
        // 完成发工分；中断 / 放弃按规则扣工分（余额不足只扣到 0，不会变负）
        val delta: Int
        val penalty: Int
        if (abandoned) {
            penalty = Math.min(data.focus.coins, com.zhaoxi.app.data.Workshop.abandonPenalty(enforced))
            delta = -penalty
        } else {
            penalty = 0
            delta = com.zhaoxi.app.data.Workshop.rewardCoins(minutes, enforced)
        }
        val focus = data.focus.copy(
            exp = data.focus.exp + gained,
            minutes = data.focus.minutes + if (abandoned) 0 else minutes,
            sessions = data.focus.sessions + if (abandoned) 0 else 1,
            abandoned = data.focus.abandoned + if (abandoned) 1 else 0,
            dayMinutes = dayMap.apply { put(today, (this[today] ?: 0) + (if (abandoned) 0 else minutes)) },
            coins = (data.focus.coins + delta).coerceAtLeast(0),
            earned = data.focus.earned + if (delta > 0) delta else 0
        )
        commit(data.copy(focus = focus))
        return delta
    }

    /** 今日已专注分钟（按本地日期）。 */
    fun todayFocusMinutes(): Int = data.focus.dayMinutes[LocalDate.now().iso()] ?: 0

    /** 领取每日订单奖励；未达标或已领取返回 0。 */
    fun claimQuest(id: String): Int {
        val today = LocalDate.now().iso()
        val quest = com.zhaoxi.app.data.Workshop.quests.firstOrNull { it.id == id } ?: return 0
        val key = "$today|$id"
        if (key in data.focus.questClaims) return 0
        if (todayFocusMinutes() < quest.targetMinutes) return 0
        commit(data.copy(focus = data.focus.copy(
            coins = data.focus.coins + quest.reward,
            earned = data.focus.earned + quest.reward,
            questClaims = data.focus.questClaims + key
        )))
        return quest.reward
    }

    /** 小镇委托 / 居民回礼等发放的工分（可为负，用于买咖啡等小额消费）。 */
    fun addTownCoins(delta: Int) {
        if (delta == 0) return
        commit(data.copy(focus = data.focus.copy(
            coins = (data.focus.coins + delta).coerceAtLeast(0),
            earned = data.focus.earned + if (delta > 0) delta else 0
        )))
    }

    /** 尝试花费工分：余额足够才扣。 */
    fun spendTownCoins(cost: Int): Boolean {
        if (cost <= 0) return true
        if (data.focus.coins < cost) return false
        commit(data.copy(focus = data.focus.copy(coins = data.focus.coins - cost)))
        return true
    }

    /** 星舰航程船票押金退还（仅退回已收押金，不改 Workshop 计分数值）。 */
    fun refundFocusCoins(amount: Int) {
        if (amount <= 0) return
        commit(data.copy(focus = data.focus.copy(coins = data.focus.coins + amount)))
    }

    /** 星舰航程阶梯抵押净回报发放：计入当前工分与累计赚取工分（失败航程绝不调用）。 */
    fun awardStakeProfit(amount: Int) {
        if (amount <= 0) return
        commit(data.copy(focus = data.focus.copy(coins = data.focus.coins + amount, earned = data.focus.earned + amount)))
    }

    fun setFocusWhitelist(packages: Set<String>) {
        commit(data.copy(focusWhitelist = packages))
    }

    /** 记一条英语背诵成绩（最多留 30 条）。 */
    fun addWordRecord(deck: String, mode: String, correct: Int, total: Int) {
        val line = "${LocalDate.now().iso()}|${deck.take(18)}|$mode|$correct/$total"
        commit(data.copy(wordHistory = (listOf(line) + data.wordHistory).take(30)))
    }

    /** 用工分兑换一件作坊器物；工分不足或已拥有时返回 false。 */
    fun buyWorkshopItem(itemId: String): Boolean {
        val item = com.zhaoxi.app.data.Workshop.item(itemId) ?: return false
        if (itemId in data.focus.owned || data.focus.coins < item.cost) return false
        commit(data.copy(focus = data.focus.copy(
            coins = data.focus.coins - item.cost,
            owned = data.focus.owned + itemId
        )))
        return true
    }

    fun setFocusEnforced(enforced: Boolean) {
        commit(data.copy(focus = data.focus.copy(enforced = enforced)))
    }

    /** 收入一枚心流光谱晶片（按 id 去重，最新放最前，最多保留 80 枚）。 */
    fun addFocusShard(encoded: String) {
        val id = runCatching { org.json.JSONObject(encoded).optString("id") }.getOrDefault("")
        if (id.isBlank()) return
        val filtered = data.focus.shards.filterNot {
            runCatching { org.json.JSONObject(it).optString("id") == id }.getOrDefault(false)
        }
        commit(data.copy(focus = data.focus.copy(shards = (listOf(encoded) + filtered).take(80))))
    }

    fun removeFocusShard(id: String) {
        commit(data.copy(focus = data.focus.copy(shards = data.focus.shards.filterNot {
            runCatching { org.json.JSONObject(it).optString("id") == id }.getOrDefault(false)
        })))
    }

    // ------------------------------------------------------------ 英语背诵

    /** 标记一个词：认识 / 不认识（不认识进错词本）。 */
    fun markWord(word: String, known: Boolean) {
        val w = word.trim().lowercase()
        if (w.isBlank()) return
        val knownSet = if (known) data.wordKnown + w else data.wordKnown - w
        val wrongSet = if (known) data.wordWrong - w else data.wordWrong + w
        commit(data.copy(wordKnown = knownSet, wordWrong = wrongSet))
    }

    fun clearWrongWords() {
        commit(data.copy(wordWrong = emptySet()))
    }

    /** 添加一批自定义 / AI 词卡；按英文去重，返回实际新增数量。 */
    fun addWordCards(cards: List<WordCard>): Int {
        val existing = data.wordCards.map { it.w.lowercase() }.toSet()
        var added = 0
        val merged = data.wordCards.toMutableList()
        cards.forEach { c ->
            val w = c.w.trim()
            if (w.isNotBlank() && c.cn.isNotBlank() && w.lowercase() !in existing) {
                merged.add(c.copy(w = w, cn = c.cn.trim(), deck = c.deck.trim().ifBlank { "自定义关卡" }))
                added++
            }
        }
        if (added > 0) commit(data.copy(wordCards = merged))
        return added
    }

    fun deleteWordDeck(deck: String) {
        if (deck.isBlank()) return
        commit(data.copy(wordCards = data.wordCards.filterNot { it.deck == deck }))
    }

    // ------------------------------------------------------------ 记账

    fun addLedger(date: String, amount: Double, category: String, note: String = "", direction: String = "expense") {
        if (amount <= 0 || !amount.isFinite()) return
        val isInc = direction == "income"
        val entry = LedgerEntry(
            id = "lg-" + TaskStore.newId(), date = date,
            amount = Math.round(amount * 100) / 100.0,
            category = if (isInc) "收入" else category.ifBlank { "其他" }, note = note.trim().take(24),
            direction = if (isInc) "income" else "expense"
        )
        commit(data.copy(ledger = data.ledger + entry))
    }

    fun deleteLedger(id: String) {
        commit(data.copy(ledger = data.ledger.filterNot { it.id == id }))
    }

    // ------------------------------------------------------------ 跳端世界状态（小镇皮肤 / 小朝 / 互动记录）

    /** 解析当前世界状态；解析失败时返回空白（不影响主数据）。 */
    fun world(): WorldState = WorldState.fromJson(data.worldJson) ?: WorldState.blank()

    private fun commitWorld(next: WorldState) {
        commit(data.copy(worldJson = next.toJson().toString()))
    }

    private fun stamp(): String = data.name.ifBlank { "app" }.take(12)

    /** 小镇换肤：meadow / sakura / dusk / snow，同步到所有端。 */
    fun setTownSkin(skinId: String) {
        val id = if (skinId in WorldState.SKINS) skinId else "meadow"
        val w = world()
        commitWorld(w.withTown(w.town.copy(skin = id), stamp(), System.currentTimeMillis()))
    }

    /** 记录一次进入小镇（用于「互动记录」）。 */
    fun noteTownVisit(scene: String) {
        val w = world()
        val next = w.withTown(w.town.copy(scene = scene, visits = w.town.visits + 1), stamp(), System.currentTimeMillis())
        commitWorld(next.note("visit", "", stamp(), System.currentTimeMillis()))
    }

    /** 小朝改名（最多 8 字）。 */
    fun renamePet(name: String) {
        val n = name.trim().take(8)
        if (n.isBlank()) return
        val w = world()
        commitWorld(w.withPet(w.pet.copy(name = n), stamp(), System.currentTimeMillis()))
    }

    /** 小朝换形象：bun / cat / chick / puppy / fox。v2.3 起形象一次性认定，注册后再调用无效。 */
    fun setPetForm(form: String) {
        if (data.petLocked) return
        val f = if (form in WorldState.FORMS) form else "bun"
        val w = world()
        commitWorld(w.withPet(w.pet.copy(form = f), stamp(), System.currentTimeMillis()))
    }

    /** 首次设置时认定小朝形象：只能调用一次，之后锁定。 */
    fun pickInitialPet(form: String) {
        val w = world()
        val f = if (form in WorldState.FORMS) form else "bun"
        commitWorld(w.withPet(w.pet.copy(form = f), stamp(), System.currentTimeMillis()))
        commit(data.copy(petLocked = true, petChosen = true))
    }

    /** v2.5：老数据允许补选一次形象（只给从没亲自选过的人）。 */
    fun pickPetOnce(form: String): Boolean {
        if (data.petChosen) return false
        val w = world()
        val f = if (form in WorldState.FORMS) form else "bun"
        commitWorld(w.withPet(w.pet.copy(form = f), stamp(), System.currentTimeMillis()))
        commit(data.copy(petLocked = true, petChosen = true))
        return true
    }

    /** 是否还能补选小朝形象（第一次由用户亲自选）。 */
    fun canPickPetOnce(): Boolean = !data.petChosen

    // ------------------------------------------------------------ 健康与饮水（v2.4）

    /** 喝一杯水 +250 ml；跨天自动清零。 */
    fun drinkWater() {
        val today = LocalDate.now().iso()
        val h = data.health
        val base = if (h.waterDate == today) h.water else 0
        commit(data.copy(health = h.copy(water = base + 250, waterDate = today, lastWaterAt = System.currentTimeMillis())))
    }

    /** 保存今日体征（手动记录 / 蓝牙设备回填）。 */
    fun saveHealth(steps: Int, sleepH: Double, hr: Int, weight: Double, watch: String? = null) {
        val h = data.health
        commit(
            data.copy(
                health = h.copy(
                    steps = steps.coerceAtLeast(0),
                    sleepH = sleepH.coerceIn(0.0, 24.0),
                    hr = hr.coerceIn(0, 260),
                    weight = weight.coerceIn(0.0, 400.0),
                    watch = watch ?: h.watch,
                    lastSync = LocalDate.now().iso()
                )
            )
        )
    }

    fun setWatch(name: String) {
        val h = data.health
        commit(data.copy(health = h.copy(watch = name.trim().take(24), lastSync = LocalDate.now().iso())))
    }

    fun toggleWaterReminder() {
        val h = data.health
        commit(data.copy(health = h.copy(remindWater = !h.remindWater, lastWaterAt = System.currentTimeMillis())))
    }

    fun setWaterEvery(minutes: Int) {
        val h = data.health
        commit(data.copy(health = h.copy(waterEvery = minutes.coerceIn(15, 240))))
    }

    /** 喝水提醒节拍：页面在前台时周期性调用；到点返回 true（由界面弹通知/提示）。 */
    fun waterTick(): Boolean {
        val h = data.health
        if (!h.remindWater) return false
        val now = System.currentTimeMillis()
        val gap = h.waterEvery.coerceIn(15, 240) * 60000L
        if (h.lastWaterAt > 0L && now - h.lastWaterAt < gap) return false
        commit(data.copy(health = h.copy(lastWaterAt = now)))
        return true
    }

    /** 小朝成长值：签到 +15、专注按分钟、喂食 +20、抚摸 +8。 */
    fun addPetExp(n: Int) {
        if (n <= 0) return
        val w = world()
        commitWorld(w.withPet(w.pet.copy(exp = w.pet.exp + n), stamp(), System.currentTimeMillis()))
    }

    /** 喂食：消耗 5 工分，每日 3 次，成长 +20。返回 ok / coins / limit。 */
    fun feedPet(): String {
        val today = LocalDate.now().iso()
        val w = world()
        val meals = if (w.pet.lastFeed == today) w.pet.meals else 0
        if (meals >= 3) return "limit"
        if (data.focus.coins < 5) return "coins"
        val next = w.withPet(
            w.pet.copy(meals = meals + 1, fedTotal = w.pet.fedTotal + 1, lastFeed = today, exp = w.pet.exp + 20),
            stamp(), System.currentTimeMillis()
        )
        commitWorld(next)
        commit(data.copy(focus = data.focus.copy(coins = data.focus.coins - 5)))
        return "ok"
    }

    /** 抚摸：每日首次 +8 成长。 */
    fun petPet(): Boolean {
        val today = LocalDate.now().iso()
        val w = world()
        if (w.pet.lastPetDate == today) return false
        commitWorld(w.withPet(w.pet.copy(lastPetDate = today, exp = w.pet.exp + 8), stamp(), System.currentTimeMillis()))
        return true
    }

    /** 记录互动（送礼 / 钓鱼 / 采花 / 好感）。 */
    fun noteWorld(kind: String, target: String = "", value: Int = 0) {
        val w = world()
        val now = System.currentTimeMillis()
        val base = if (kind == "affinity" && target.isNotBlank()) {
            val m = w.record.affinity.toMutableMap()
            m[target] = maxOf(m[target] ?: 0, value)
            w.withRecord(w.record.copy(affinity = m), stamp(), now)
        } else w
        commitWorld(base.note(kind, target, stamp(), now))
    }

    /** 合并远端世界状态（网页 / 其他设备），返回是否有变化。 */
    fun applyRemoteWorld(remote: WorldState): Boolean {
        val cur = world()
        val merged = WorldState.merge(cur, remote)
        if (merged.toJson().toString() == cur.toJson().toString()) return false
        commitWorld(merged)
        return true
    }

    /** 清空全部数据：事项、签到、习惯打卡、昵称、提醒与 AI 配置全部回到初始状态。 */
    fun clearAllData() {
        AiConfigStore.clear(appContext)
        commit(TaskStore.freshData())
    }
}
