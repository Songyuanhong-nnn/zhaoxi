package com.zhaoxi.app.data

import java.security.MessageDigest
import java.time.LocalDate

/**
 * 手机日历 → 朝夕正式任务/进程 的纯逻辑导入规划器（不依赖 Android Context，JVM 可全量单测）。
 *
 * 能力边界（与用户要求一一对应）：
 * 1. 普通日程按规则进入正式「任务」或「进程」：有起止时段 / 命中强制行程关键词 → process（到点自动结束）；只有开始时刻或全天 → task（手动勾选）。
 * 2. 生日、纪念日、公共节假日也进入正式日程（生日/纪念日用 ANNIVERSARY 类型，节假日用 TASK 全天，并带节日专属 emoji/徽标）。
 * 3. 公共节假日双保险：手机节假日日历有就同步手机条目，同时用内置准确节日日期兜底（未订阅节假日日历的手机也能有元旦/春节/重阳/圣诞等）。
 * 4. 排除朝夕自己写进手机日历的事件（selfEventIds），杜绝「朝夕→手机→朝夕」双向回环复制。
 * 5. 幂等去重与墓碑：按系统事件实例 key 记录映射；手机端改时间/标题只更新我们托管的条目；用户在朝夕手动删除后不再自动复活；
 *    与用户已手动录入的同时间近似标题事项合并挂接（不覆盖用户原条目）。
 */
object DeviceCalendarImportPlan {
    const val SOURCE_DEVICE = "device_calendar"
    const val SOURCE_FESTIVAL = "festival"

    data class ImportedRecord(val taskId: String, val sig: String, val managed: Boolean = true)

    data class ImportState(
        val records: Map<String, ImportedRecord> = emptyMap(),
        val removedKeys: List<String> = emptyList(),
        val removedFingerprints: List<String> = emptyList()
    )

    data class PlanResult(
        val toAdd: List<TaskItem>,
        val toUpdate: List<TaskItem>,
        val nextState: ImportState,
        val addedOrdinary: Int,
        val addedSpecial: Int,
        val skippedSelfCount: Int,
        val removedTaskIds: Set<String> = emptySet()
    )

    private data class Draft(
        val key: String,
        val item: TaskItem,
        val sig: String,
        val special: Boolean,
        val specialRank: Int,
        val holidayKey: String? = null,
        val personKey: String? = null
    )

    data class DedupResult(val tasks: List<TaskItem>, val removedCount: Int, val remappedTaskIds: Map<String, String>)

    private fun birthdayPersonKey(title: String): String =
        title.replace(" ", "").replace("生日快乐", "").replace("生日", "").replace("寿星", "").trim()

    /** 特殊事项（节假日/生日/纪念日）身份去重键：同日期 + 同节日 key / 同寿星 / 同纪念日标题，绝不受 00:00 或全天时间差影响。 */
    private fun specialGroupOf(t: TaskItem): String? {
        if (t.source !in listOf(SOURCE_DEVICE, SOURCE_FESTIVAL)) return null
        run {
            val hk = HolidayExperience.matchByTitle(t.title)?.key
            // 内置节日与日历节日即使已完成也纳入同组折叠（避免「已完成 1 条 + 又同步出 1 条未完成」并存）
            if (t.source == SOURCE_FESTIVAL || (hk != null && t.title.length <= 14)) {
                return if (hk != null) "H|${t.date}|$hk" else "H|${t.date}|${cleanTitle(t.title)}"
            }
        }
        if (t.type == TaskType.ANNIVERSARY && t.title.contains("生日")) {
            return "B|${t.date}|${birthdayPersonKey(t.title)}"
        }
        if (t.type == TaskType.ANNIVERSARY) {
            return "A|${t.date}|${cleanTitle(t.title)}"
        }
        return null
    }

    /** 清理已在库里存在的托管来源重复节日/生日/纪念日（绝不动用户手动录入的条目），并返回 删除ID -> 保留ID 映射供同步记录重定向。 */
    fun pruneManagedDuplicates(existing: List<TaskItem>): DedupResult {
        val groups = LinkedHashMap<String, MutableList<TaskItem>>()
        val passThrough = ArrayList<TaskItem>()
        for (t in existing) {
            val gk = specialGroupOf(t)
            if (gk == null) passThrough.add(t) else groups.getOrPut(gk) { ArrayList() }.add(t)
        }
        val removed = HashMap<String, String>()
        val result = ArrayList<TaskItem>()
        for (t in passThrough) result.add(t)
        for ((_, list) in groups) {
            if (list.size == 1) { result.add(list[0]); continue }
            val sorted = list.sortedWith(compareByDescending<TaskItem> { it.done }.thenBy { if (it.source == SOURCE_FESTIVAL) 0 else 1 }.thenBy { it.createdAt })
            val keep = sorted[0]
            result.add(keep)
            for (i in 1 until sorted.size) removed[sorted[i].id] = keep.id
        }
        val ordered = existing.mapNotNull { orig -> result.firstOrNull { it.id == orig.id } }
        return DedupResult(ordered, removed.size, removed)
    }

    fun deterministicId(key: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(key.toByteArray(Charsets.UTF_8))
        val hex = bytes.take(7).joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }
        return "dc_$hex"
    }

    fun inferOrdinaryType(title: String): TaskType = when {
        Regex("考试|期末|期中|测验|四六级|考研|考证|答辩").containsMatchIn(title) -> TaskType.EXAM
        Regex("会议|组会|例会|开会|周会|评审|面谈|meeting", RegexOption.IGNORE_CASE).containsMatchIn(title) -> TaskType.MEETING
        Regex("出差|旅行|旅游|度假|出游|机票|高铁票|车票|去.*玩").containsMatchIn(title) -> TaskType.TRIP
        Regex("通勤|接送|接孩子|班车").containsMatchIn(title) -> TaskType.COMMUTE
        Regex("聚餐|吃饭|午饭|晚饭|早餐|火锅|宴席|饭局|约饭").containsMatchIn(title) -> TaskType.MEAL
        Regex("电影|观影|演出|音乐会|演唱会|话剧").containsMatchIn(title) -> TaskType.MOVIE
        Regex("看病|门诊|复诊|体检|医院|牙科|挂号").containsMatchIn(title) -> TaskType.MEDICAL
        Regex("健身|跑步|运动|游泳|瑜伽|打球|训练").containsMatchIn(title) -> TaskType.FITNESS
        Regex("购物|采购|买菜|买年货").containsMatchIn(title) -> TaskType.SHOPPING
        else -> TaskType.TASK
    }

    private fun sigOf(item: TaskItem): String =
        "${item.title}|${item.date}|${item.time.orEmpty()}|${item.endTime.orEmpty()}|${item.type.name}|${item.itemKind}|${item.place}"

    private fun cleanTitle(s: String): String =
        s.replace(Regex("[\\p{So}\\p{Sk}\\s\\p{Punct}（）()【】\\[\\]·:：,，。]+"), "").trim()

    internal fun titlesOverlap(a: String, b: String): Boolean {
        val na = cleanTitle(a); val nb = cleanTitle(b)
        if (na.length < 2 || nb.length < 2) return na.isNotEmpty() && na == nb
        return na == nb || na.contains(nb) || nb.contains(na)
    }

    private fun timesClose(t1: String?, t2: String?): Boolean {
        val a = ProcessSchedule.normalizeHm(t1); val b = ProcessSchedule.normalizeHm(t2)
        if (a == null && b == null) return true
        if (a == null || b == null) return false
        return a == b
    }

    fun plan(
        events: List<DeviceEvent>,
        builtinHolidays: List<BuiltinHoliday>,
        existingTasks: List<TaskItem>,
        selfEventIds: Set<Long>,
        prevState: ImportState,
        today: LocalDate,
        ordinaryDaysAhead: Long = 60L,
        specialDaysAhead: Long = 180L,
        maxAddsPerRun: Int = 320,
        trustMissingRecordAsDeletion: Boolean = true
    ): PlanResult {
        val drafts = ArrayList<Draft>()
        val draftKeys = HashSet<String>()
        var skippedSelf = 0

        for (ev in events) {
            if (ev.eventId > 0 && ev.eventId in selfEventIds) { skippedSelf++; continue }
            // 朝夕 MCP 自身的 ICS 订阅日历（X-WR-CALNAME: 朝夕日程）或带 MCP UID 标记的事件：
            // 它们已经由 McpSync 直接同步进朝夕，再从手机日历反向导回会形成第二条不同 id 的日程，必须排除。
            val calName = ev.calendarName.trim()
            if (calName.contains("朝夕日程") || ev.description.contains("zhaoxi-mcp-id:") || ev.description.contains("zhaoxi-owned:")) {
                skippedSelf++
                continue
            }
            val d = runCatching { LocalDate.parse(ev.date) }.getOrNull() ?: continue
            val isSpecial = ev.birthday || ev.anniversary || ev.holiday
            val inWindow = if (isSpecial) {
                !d.isBefore(today) && !d.isAfter(today.plusDays(specialDaysAhead))
            } else {
                !d.isBefore(today) && !d.isAfter(today.plusDays(ordinaryDaysAhead))
            }
            if (!inWindow) continue

            val titleClean = ev.title.trim()
            val title: String
            val type: TaskType
            val itemKind: String
            val time: String?
            val endTime: String?
            val source: String
            val note: String

            when {
                ev.birthday -> {
                    title = if (titleClean.contains("生日")) titleClean else "${ev.personName.ifBlank { titleClean.ifBlank { "亲友" } }}生日"
                    type = TaskType.ANNIVERSARY
                    itemKind = ProcessSchedule.KIND_TASK
                    time = ev.time
                    endTime = null
                    source = SOURCE_DEVICE
                    note = buildString {
                        append("来自手机日历生日")
                        if (ev.calendarName.isNotBlank()) append("（${ev.calendarName}）")
                        append(" · 小镇广场生日蛋糕与气球已就位")
                    }
                }
                ev.anniversary -> {
                    title = titleClean
                    type = TaskType.ANNIVERSARY
                    itemKind = ProcessSchedule.KIND_TASK
                    time = ev.time
                    endTime = null
                    source = SOURCE_DEVICE
                    note = "来自手机日历纪念日" + if (ev.calendarName.isNotBlank()) "（${ev.calendarName}）" else ""
                }
                ev.holiday -> {
                    title = titleClean
                    type = TaskType.TASK
                    itemKind = ProcessSchedule.KIND_PROCESS
                    time = null
                    endTime = null
                    source = SOURCE_DEVICE
                    val def = HolidayExperience.matchByTitle(title)
                    note = "🎉 公共节假日" + (def?.let { " · ${it.tip}" } ?: "") + " · 小镇已布置节日物件，可点左上角节日小牌查看导览"
                }
                else -> {
                    title = titleClean
                    type = inferOrdinaryType(title)
                    val normStart = ProcessSchedule.normalizeHm(ev.time)
                    itemKind = if (normStart == null) ProcessSchedule.KIND_PROCESS
                        else ProcessSchedule.classifyKind(type, ev.time, ev.endTime, !ev.time.isNullOrBlank() && !ev.endTime.isNullOrBlank(), false, title)
                    time = normStart
                    endTime = if (itemKind == ProcessSchedule.KIND_PROCESS) ProcessSchedule.normalizeHm(ev.endTime) else null
                    source = SOURCE_DEVICE
                    note = buildString {
                        append("手机日历自动同步")
                        if (ev.calendarName.isNotBlank()) append(" · ${ev.calendarName}")
                        if (ev.description.isNotBlank()) append("\n" + ev.description.replace(Regex("\\s+"), " ").trim().take(80))
                    }
                }
            }

            val item = TaskItem(
                id = "", // 下方分配确定性 ID
                title = title.take(40),
                type = type,
                date = ev.date,
                time = time,
                isDeadline = false,
                note = note,
                place = ev.place,
                source = source,
                itemKind = itemKind,
                endTime = endTime,
                remindMinutes = if (itemKind == ProcessSchedule.KIND_PROCESS) 15 else 30,
                explicitDate = true
            )
            val key = if (ev.eventId > 0) "sys:${ev.eventId}:${ev.date}" else "sysx:${ev.date}|$titleClean|${ev.time.orEmpty()}"
            if (draftKeys.add(key)) {
                val rank = when { ev.birthday -> 0; ev.anniversary -> 1; ev.holiday -> 2; else -> 3 }
                val hk = if (ev.holiday) HolidayExperience.matchByTitle(title)?.key else null
                val pk = if (ev.birthday) birthdayPersonKey(title) else null
                drafts.add(Draft(key, item, sigOf(item), isSpecial, rank, hk, pk))
            }
        }

        for (b in builtinHolidays) {
            if (b.date.isBefore(today) || b.date.isAfter(today.plusDays(specialDaysAhead))) continue
            val key = "fest:${b.def.key}:${b.date}"
            if (draftKeys.contains(key)) continue
            val title = b.def.name
            val note = "🎉 ${b.def.name} · ${b.def.tip}。小镇已布置：${b.def.items.joinToString("、")}（进小镇点左上角节日小牌可看物件导览）"
            val item = TaskItem(
                id = "",
                title = title,
                type = TaskType.TASK,
                date = b.date.toString(),
                time = null,
                isDeadline = false,
                note = note,
                source = SOURCE_FESTIVAL,
                itemKind = ProcessSchedule.KIND_PROCESS,
                endTime = null,
                explicitDate = true
            )
            draftKeys.add(key)
            drafts.add(Draft(key, item, sigOf(item), true, 2, holidayKey = b.def.key))
        }

        val sortedDrafts = drafts.sortedWith(compareBy({ it.item.date }, { it.specialRank }, { it.item.time ?: "99:99" }, { it.key }))
        val nextRecords = prevState.records.toMutableMap()
        val removedList = ArrayList(prevState.removedKeys)
        val removedSet = LinkedHashSet(prevState.removedKeys)
        val removedFps = ArrayList(prevState.removedFingerprints)
        val existingById = existingTasks.associateBy { it.id }
        val toAdd = ArrayList<TaskItem>()
        val toUpdate = ArrayList<TaskItem>()
        var addedSpecialCount = 0

        // 候选池含现有全部条目（含已完成自动源与节日）：已有同槽事项即挂接/跳过新增，杜绝一完成一未完成双份并存
        val activePool = ArrayList<TaskItem>(existingTasks)

        for (d in sortedDrafts) {
            val key = d.key
            if (key in removedSet) continue
            if (ScheduleDedup.isBlockedByFingerprints(d.item, removedFps)) continue
            val prevRec = nextRecords[key]
            val missingFromListRefresh = prevRec != null && existingById[prevRec.taskId] == null && !trustMissingRecordAsDeletion
            if (missingFromListRefresh) {
                // 非用户主动删除导致的列表变化（如云端覆盖/批量清理）：仅解除失效映射，不写墓碑黑名单，允许下方补回
                nextRecords.remove(key)
            }
            if (prevRec != null && !missingFromListRefresh) {
                val current = existingById[prevRec.taskId]
                if (current == null) {
                    // 用户在朝夕手动删除了这条导入项：记 key 墓碑 + 内容指纹防复活黑名单，换 eventId 也不再复活
                    nextRecords.remove(key)
                    if (removedSet.add(key)) removedList.add(key)
                    val fp = ScheduleDedup.fingerprintOf(d.item)
                    if (fp !in removedFps) removedFps.add(fp)
                    continue
                }
                if (prevRec.managed) {
                    val sig = d.sig
                    if (prevRec.sig != sig) {
                        val refreshed = d.item.copy(
                            id = current.id,
                            done = current.done,
                            createdAt = current.createdAt,
                            updatedAt = System.currentTimeMillis(),
                            important = current.important
                        )
                        toUpdate.add(refreshed)
                        nextRecords[key] = prevRec.copy(sig = sig)
                        activePool.removeAll { it.id == current.id }
                        activePool.add(refreshed)
                    }
                }
                continue
            }

            // 未记录过的新草稿：先与现有/本次新增的同槽事项去重挂接
            val dup = activePool.firstOrNull { ex ->
                if (ex.date != d.item.date) return@firstOrNull false
                when {
                    d.holidayKey != null -> {
                        val exHk = HolidayExperience.matchByTitle(ex.title)?.key
                        val exIsHolidayish = ex.source in listOf(SOURCE_DEVICE, SOURCE_FESTIVAL) || (ex.time == null && ex.title.length <= 14)
                        exIsHolidayish && exHk == d.holidayKey
                    }
                    d.personKey != null -> {
                        (ex.type == TaskType.ANNIVERSARY || ex.title.contains("生日")) && birthdayPersonKey(ex.title) == d.personKey
                    }
                    d.special -> titlesOverlap(ex.title, d.item.title)
                    else -> {
                        // 跨来源同槽强判重（含已完成同槽项拦截复活，以及 MCP 解析微差容差）
                        (ScheduleDedup.timesCompatible(ex.time, d.item.time) &&
                            ScheduleDedup.titlesOverlap(ex.title, d.item.title)) ||
                            ScheduleDedup.crossSourceDuplicate(ex, d.item)
                    }
                }
            }
            if (dup != null) {
                // 若 dup 是本次刚生成的草稿，则更新 records 指向 dup 的确定性 ID；若是用户原有任务则 managed=false 不覆盖其内容
                val alreadyPlanned = toAdd.firstOrNull { it.id == dup.id }
                var effectiveDup = alreadyPlanned ?: dup
                // 若原有的是含糊的全天日历托管项，而本次拿到了更精确的开始/结束时间，则把保留项升级为准确时段进程（避免留下全天+09:00 两条）
                if (alreadyPlanned == null && dup.source in listOf(SOURCE_DEVICE, SOURCE_FESTIVAL) && ProcessSchedule.normalizeHm(dup.time) == null && ProcessSchedule.normalizeHm(d.item.time) != null) {
                    val upgraded = dup.copy(
                        time = d.item.time,
                        endTime = d.item.endTime ?: dup.endTime,
                        itemKind = ProcessSchedule.KIND_PROCESS,
                        isDeadline = false,
                        updatedAt = System.currentTimeMillis()
                    )
                    if (toUpdate.none { it.id == upgraded.id }) toUpdate.add(upgraded)
                    activePool.removeAll { it.id == upgraded.id }
                    activePool.add(upgraded)
                    effectiveDup = upgraded
                }
                val targetId = effectiveDup.id
                val isManagedNew = alreadyPlanned != null
                nextRecords[key] = ImportedRecord(targetId, sigOf(effectiveDup), managed = isManagedNew)
                continue
            }

            if (toAdd.size >= maxAddsPerRun) continue
            val id = deterministicId(key)
            val created = d.item.copy(id = id)
            toAdd.add(created)
            if (d.special) addedSpecialCount++
            activePool.add(created)
            nextRecords[key] = ImportedRecord(id, d.sig, managed = true)
        }

        // 孤儿手机日历镜像回收（v2.29.0）：仅当本次确实读取了系统日历（trustMissingRecordAsDeletion=true）时执行。
        // 系统日历里已被用户删除或取消显示的事件，绝不允许继续留在 App 并显示「📅 手机日历」来源。
        val orphanRemoveIds = LinkedHashSet<String>()
        if (trustMissingRecordAsDeletion) {
            val validKeys = HashSet<String>()
            for (d in sortedDrafts) validKeys.add(d.key)
            for ((k, rec) in prevState.records.toMap().entries) {
                if (!k.startsWith("sys:") && !k.startsWith("sysx:")) continue
                if (k in validKeys) continue
                nextRecords.remove(k)
                val cur = existingById[rec.taskId] ?: continue
                if (cur.source != SOURCE_DEVICE) continue
                if (rec.managed && sigOf(cur) == rec.sig) {
                    // 系统日历侧该事件已消失：只移除 App 内纯镜像副本与失效映射，不写墓碑/指纹黑名单（用户重新勾选显示日历或新建同槽事件仍可正常导入）
                    orphanRemoveIds.add(cur.id)
                } else {
                    // 用户手动改过内容或已合并到非日历条目：保护用户内容不删，仅降级来源，摘掉「手机日历」标签
                    if (toUpdate.none { it.id == cur.id }) {
                        val cleanNote = cur.note.lines().filterNot { it.contains("手机日历自动同步") || it.contains("来自手机日历") }.joinToString("\n").trim()
                        toUpdate.add(cur.copy(source = "smart", note = cleanNote, updatedAt = System.currentTimeMillis()))
                    }
                }
            }
        }

        // 清理已不在本次窗口且不存在的记录中的多余墓碑长度（控制 prefs 体积，保序保留最新 1500 条）
        while (removedList.size > 1500) removedList.removeAt(0)
        val cleanFps = removedFps.takeLast(1500).distinct()

        val cleanNext = ImportState(nextRecords, removedList.distinct(), cleanFps)
        return PlanResult(
            toAdd = toAdd,
            toUpdate = toUpdate,
            nextState = cleanNext,
            addedOrdinary = toAdd.size - addedSpecialCount,
            addedSpecial = addedSpecialCount,
            skippedSelfCount = skippedSelf,
            removedTaskIds = orphanRemoveIds
        )
    }

    /** 方便外部直接按 key 获取确定性 ID。 */
    fun idForKey(key: String): String = deterministicId(key)
}
