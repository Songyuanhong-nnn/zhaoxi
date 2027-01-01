package com.zhaoxi.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.util.UUID

object TaskStore {
    const val PREFS = "zhaoxi_store_v1"
    private const val KEY_DATA = "app_data_json"

    /** v2.13 Pure 初始版本：不预置任何示例任务、习惯或签到；老用户已存数据不受影响。 */
    fun freshData(now: Long = System.currentTimeMillis()): AppData = AppData(
        tasks = emptyList(),
        checkins = emptySet(),
        name = "",
        dailyReminderEnabled = true,
        dailyReminderTime = "21:00",
        habits = emptyList(),
        activeHabitId = null
    )
    fun starterHabits(now: Long = System.currentTimeMillis()): List<Habit> = listOf(
        Habit(id = "habit-study", name = "签到学习", iconKey = "study", colorHex = "#0E9B82", createdAt = now),
        Habit(id = "habit-exercise", name = "运动锻炼", iconKey = "fitness", colorHex = "#FF6B4A", createdAt = now + 1),
        Habit(id = "habit-quit", name = "戒烟戒酒", iconKey = "quit", colorHex = "#6C63FF", createdAt = now + 2)
    )

    fun load(context: Context): AppData {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_DATA, null)
        if (raw.isNullOrBlank()) {
            val fresh = freshData()
            save(context, fresh)
            return fresh
        }
        return runCatching { decode(raw) }.getOrElse {
            val fresh = freshData()
            save(context, fresh)
            fresh
        }
    }

    fun save(context: Context, data: AppData) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_DATA, encode(data)).commit()
    }

    /** 兼容保留：桌面组件的每日签到直接写入本地。 */
    fun widgetCheckIn(context: Context): Boolean {
        val data = load(context)
        val today = LocalDate.now().iso()
        if (today in data.checkins) return false
        save(context, data.copy(checkins = data.checkins + today))
        return true
    }

    fun streak(checkins: Set<String>, today: LocalDate = LocalDate.now()): Int {
        val start = if (today.iso() in checkins) today else today.minusDays(1)
        var count = 0
        var cursor = start
        while (cursor.iso() in checkins) {
            count++
            cursor = cursor.minusDays(1)
        }
        return count
    }

    fun bestStreak(checkins: Set<String>): Int = bestStreakOf(checkins)

    fun habitStreak(records: Set<String>, today: LocalDate = LocalDate.now()): Int {
        val start = if (today.iso() in records) today else today.minusDays(1)
        var count = 0
        var cursor = start
        while (cursor.iso() in records) {
            count++
            cursor = cursor.minusDays(1)
        }
        return count
    }

    fun habitBestStreak(records: Set<String>): Int = bestStreakOf(records)

    private fun bestStreakOf(records: Set<String>): Int {
        val dates = records.mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }.sorted()
        if (dates.isEmpty()) return 0
        var best = 1
        var current = 1
        for (i in 1 until dates.size) {
            if (dates[i] == dates[i - 1].plusDays(1)) {
                current++
                if (current > best) best = current
            } else {
                current = 1
            }
        }
        return best
    }

    fun newId(prefix: String = "t"): String = prefix + UUID.randomUUID().toString().replace("-", "").take(8)

    /** 本地存储与导出共用的 JSON 编码。 */
    fun encode(data: AppData): String {
        val root = JSONObject()
        val arr = JSONArray()
        data.tasks.forEach { t ->
            arr.put(JSONObject().apply {
                put("id", t.id)
                put("title", t.title)
                put("type", t.type.name)
                put("date", t.date)
                put("time", t.time ?: JSONObject.NULL)
                put("isDeadline", t.isDeadline)
                put("important", t.important)
                put("place", t.place)
                put("objectName", t.objectName ?: JSONObject.NULL)
                put("raw", t.raw)
                put("rawSegment", t.rawSegment)
                put("timePhrase", t.timePhrase ?: JSONObject.NULL)
                put("datePhrase", t.datePhrase ?: JSONObject.NULL)
                put("typePhrase", t.typePhrase ?: JSONObject.NULL)
                put("typeReason", t.typeReason ?: JSONObject.NULL)
                put("confidence", t.confidence)
                put("done", t.done)
                put("createdAt", t.createdAt)
                put("remindMinutes", t.remindMinutes)
                put("note", t.note)
                put("source", t.source)
                put("explicitDate", t.explicitDate)
                put("updatedAt", t.updatedAt)
                put("attachments", JSONArray().apply { t.attachments.forEach { put(it) } })
                put("advanceRemindMins", JSONArray().apply { t.advanceRemindMins.forEach { put(it) } })
                put("memoryPhoto", t.memoryPhoto)
                put("itemKind", t.itemKind)
                put("endTime", t.endTime ?: JSONObject.NULL)
            })
        }
        root.put("tasks", arr)
        root.put("checkins", JSONArray(data.checkins.sorted()))
        root.put("name", data.name)
        root.put("petLocked", data.petLocked)
        root.put("petChosen", data.petChosen)
        root.put("health", JSONObject().apply {
            put("watch", data.health.watch); put("steps", data.health.steps); put("sleepH", data.health.sleepH)
            put("hr", data.health.hr); put("weight", data.health.weight); put("water", data.health.water)
            put("waterDate", data.health.waterDate); put("remindWater", data.health.remindWater)
            put("waterEvery", data.health.waterEvery); put("lastWaterAt", data.health.lastWaterAt)
            put("lastSync", data.health.lastSync)
        })
        root.put("dailyReminderEnabled", data.dailyReminderEnabled)
        root.put("dailyReminderTime", data.dailyReminderTime)
        val hArr = JSONArray()
        data.habits.forEach { h ->
            hArr.put(JSONObject().apply {
                put("id", h.id)
                put("name", h.name)
                put("iconKey", h.iconKey)
                put("colorHex", h.colorHex)
                put("records", JSONArray(h.records.sorted()))
                put("note", h.note)
                put("createdAt", h.createdAt)
                put("remindTime", h.remindTime)
                put("remindBasis", h.remindBasis)
            })
        }
        root.put("habits", hArr)
        root.put("activeHabitId", data.activeHabitId ?: JSONObject.NULL)

        // 课程
        val cArr = JSONArray()
        data.courses.forEach { c ->
            cArr.put(JSONObject().apply {
                put("id", c.id); put("name", c.name); put("weekday", c.weekday)
                put("startPeriod", c.startPeriod); put("endPeriod", c.endPeriod)
                put("weeks", c.weeks); put("place", c.place); put("teacher", c.teacher)
                put("kind", c.kind); put("createdAt", c.createdAt)
            })
        }
        root.put("courses", cArr)

        // 准考证
        val eArr = JSONArray()
        data.exams.forEach { e ->
            eArr.put(JSONObject().apply {
                put("id", e.id); put("subject", e.subject); put("date", e.date)
                put("startTime", e.startTime); put("endTime", e.endTime)
                put("place", e.place); put("seatNo", e.seatNo); put("ticketNo", e.ticketNo)
                put("note", e.note); put("rawText", e.rawText); put("createdAt", e.createdAt)
            })
        }
        root.put("exams", eArr)

        // 身份画像
        root.put("profile", JSONObject().apply {
            put("stage", data.profile.stage); put("age", data.profile.age)
            put("gender", data.profile.gender); put("major", data.profile.major)
            put("interests", JSONArray(data.profile.interests.sorted()))
        })

        // 专注与成长
        root.put("focus", JSONObject().apply {
            put("exp", data.focus.exp); put("minutes", data.focus.minutes)
            put("sessions", data.focus.sessions); put("abandoned", data.focus.abandoned)
            put("bestStreakDays", data.focus.bestStreakDays); put("enforced", data.focus.enforced)
            put("coins", data.focus.coins)
            put("earned", data.focus.earned)
            put("owned", JSONArray(data.focus.owned.sorted()))
            put("questClaims", JSONArray(data.focus.questClaims.sorted()))
            put("shards", JSONArray(data.focus.shards.take(80)))
            put("dayMinutes", JSONObject().apply {
                data.focus.dayMinutes.forEach { (k, v) -> put(k, v) }
            })
        })

        root.put("termStart", data.termStart)
        root.put("periodTimes", JSONArray(data.periodTimes))

        // 英语词卡（仅自定义 / AI 关卡）与掌握情况
        root.put("wordCards", JSONArray().apply {
            data.wordCards.forEach { w ->
                put(JSONObject().apply {
                    put("u", w.u); put("deck", w.deck); put("w", w.w)
                    put("ipa", w.ipa); put("pos", w.pos); put("cn", w.cn)
                })
            }
        })
        root.put("wordKnown", JSONArray(data.wordKnown.sorted()))
        root.put("wordWrong", JSONArray(data.wordWrong.sorted()))

        root.put("focusWhitelist", JSONArray(data.focusWhitelist.sorted()))
        root.put("wordHistory", JSONArray(data.wordHistory))
        if (data.worldJson.isNotBlank()) root.put("world", JSONObject(data.worldJson))

        // 记账
        root.put("ledger", JSONArray().apply {
            data.ledger.forEach { e ->
                put(JSONObject().apply {
                    put("id", e.id); put("date", e.date); put("amount", e.amount)
                    put("category", e.category); put("note", e.note); put("createdAt", e.createdAt); put("direction", e.direction)
                })
            }
        })
        root.put("sfx", data.sfx)
        // v2.6 日记
        root.put("diary", JSONArray().apply {
            data.diary.forEach { d ->
                put(JSONObject().apply {
                    put("date", d.date); put("text", d.text); put("mood", d.mood); put("updatedAt", d.updatedAt)
                    put("tags", JSONArray(d.tags)); put("photos", JSONArray(d.photos))
                    put("gratitude", d.gratitude); put("weather", d.weather)
                })
            }
        })
        // v2.10 回忆录
        root.put("memories", JSONArray().apply {
            data.memories.forEach { m ->
                put(JSONObject().apply {
                    put("id", m.id); put("title", m.title); put("tag", m.tag); put("date", m.date)
                    put("text", m.text); put("mood", m.mood); put("photos", JSONArray(m.photos)); put("createdAt", m.createdAt)
                })
            }
        })
        return root.toString()
    }

    fun decode(raw: String): AppData {
        val root = JSONObject(raw)
        val tasks = mutableListOf<TaskItem>()
        val arr = root.optJSONArray("tasks") ?: JSONArray()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            tasks.add(
                TaskItem(
                    id = o.optString("id", newId()),
                    title = o.optString("title", "未命名事项"),
                    type = TaskType.fromName(o.optString("type", "TASK")),
                    date = o.optString("date", LocalDate.now().iso()),
                    time = o.optStringOrNull("time"),
                    isDeadline = o.optBoolean("isDeadline", false),
                    important = o.optBoolean("important", false),
                    place = o.optString("place", ""),
                    objectName = o.optStringOrNull("objectName"),
                    raw = o.optString("raw", ""),
                    rawSegment = o.optString("rawSegment", ""),
                    timePhrase = o.optStringOrNull("timePhrase"),
                    datePhrase = o.optStringOrNull("datePhrase"),
                    typePhrase = o.optStringOrNull("typePhrase"),
                    typeReason = o.optStringOrNull("typeReason"),
                    confidence = o.optInt("confidence", 90),
                    done = o.optBoolean("done", false),
                    createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                    remindMinutes = o.optInt("remindMinutes", 30),
                    note = o.optString("note", ""),
                    source = o.optString("source", "manual"),
                    explicitDate = o.optBoolean("explicitDate", true),
                    updatedAt = o.optLong("updatedAt", 0L),
                    attachments = run {
                        val out = mutableListOf<String>()
                        o.optJSONArray("attachments")?.let { arr -> for (k in 0 until arr.length()) out.add(arr.getString(k)) }
                        out
                    },
                    advanceRemindMins = run {
                        val out = mutableListOf<Int>()
                        o.optJSONArray("advanceRemindMins")?.let { arr -> for (k in 0 until arr.length()) out.add(arr.optInt(k)) }
                        out.filter { it in 1..10080 }.distinct().sorted()
                    },
                    memoryPhoto = o.optString("memoryPhoto", ""),
                    itemKind = o.optString("itemKind", ""),
                    endTime = if (o.has("endTime") && !o.isNull("endTime")) o.optString("endTime").trim().takeIf { it.isNotBlank() } else null
                )
            )
        }
        val checkins = mutableSetOf<String>()
        val cArr = root.optJSONArray("checkins") ?: JSONArray()
        for (i in 0 until cArr.length()) checkins.add(cArr.getString(i))

        val habits = mutableListOf<Habit>()
        if (root.has("habits")) {
            val hArr = root.optJSONArray("habits") ?: JSONArray()
            for (i in 0 until hArr.length()) {
                val o = hArr.getJSONObject(i)
                val records = mutableSetOf<String>()
                val rArr = o.optJSONArray("records") ?: JSONArray()
                for (j in 0 until rArr.length()) records.add(rArr.getString(j))
                habits.add(
                    Habit(
                        id = o.optString("id", newId("habit")),
                        name = o.optString("name", "习惯"),
                        iconKey = o.optString("iconKey", "study"),
                        colorHex = o.optString("colorHex", "#0E9B82"),
                        records = records,
                        note = o.optString("note", ""),
                        createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                        remindTime = o.optString("remindTime", ""),
                        remindBasis = o.optString("remindBasis", "每天")
                    )
                )
            }
        } else {
            habits.addAll(starterHabits())
        }
        val storedActive = root.optStringOrNull("activeHabitId")
        val active = if (storedActive != null && habits.any { it.id == storedActive }) storedActive else habits.firstOrNull()?.id

        val courses = mutableListOf<Course>()
        root.optJSONArray("courses")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                courses.add(
                    Course(
                        id = o.optString("id", newId("c")),
                        name = o.optString("name", "课程"),
                        weekday = o.optInt("weekday", 1).coerceIn(1, 7),
                        startPeriod = o.optInt("startPeriod", 1).coerceIn(1, 11),
                        endPeriod = o.optInt("endPeriod", 2).coerceIn(1, 11),
                        weeks = o.optString("weeks", ""),
                        place = o.optString("place", ""),
                        teacher = o.optString("teacher", ""),
                        kind = o.optString("kind", "讲课"),
                        createdAt = o.optLong("createdAt", System.currentTimeMillis())
                    )
                )
            }
        }

        val exams = mutableListOf<ExamTicket>()
        root.optJSONArray("exams")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                exams.add(
                    ExamTicket(
                        id = o.optString("id", newId("e")),
                        subject = o.optString("subject", "考试"),
                        date = o.optString("date", ""),
                        startTime = o.optString("startTime", ""),
                        endTime = o.optString("endTime", ""),
                        place = o.optString("place", ""),
                        seatNo = o.optString("seatNo", ""),
                        ticketNo = o.optString("ticketNo", ""),
                        note = o.optString("note", ""),
                        rawText = o.optString("rawText", ""),
                        createdAt = o.optLong("createdAt", System.currentTimeMillis())
                    )
                )
            }
        }

        val profileObj = root.optJSONObject("profile")
        val interests = mutableSetOf<String>()
        profileObj?.optJSONArray("interests")?.let { arr ->
            for (i in 0 until arr.length()) interests.add(arr.getString(i))
        }
        val profile = Profile(
            stage = profileObj?.optString("stage", "") ?: "",
            age = profileObj?.optInt("age", 0) ?: 0,
            gender = profileObj?.optString("gender", "") ?: "",
            major = profileObj?.optString("major", "") ?: "",
            interests = interests
        )

        val focusObj = root.optJSONObject("focus")
        val dayMinutes = mutableMapOf<String, Int>()
        focusObj?.optJSONObject("dayMinutes")?.let { o ->
            o.keys().forEach { k -> dayMinutes[k] = o.optInt(k, 0) }
        }
        val owned = mutableSetOf<String>()
        focusObj?.optJSONArray("owned")?.let { arr ->
            for (i in 0 until arr.length()) owned.add(arr.getString(i))
        }
        val questClaims = mutableSetOf<String>()
        focusObj?.optJSONArray("questClaims")?.let { arr ->
            for (i in 0 until arr.length()) questClaims.add(arr.getString(i))
        }
        val focus = FocusProgress(
            exp = focusObj?.optInt("exp", 0) ?: 0,
            minutes = focusObj?.optInt("minutes", 0) ?: 0,
            sessions = focusObj?.optInt("sessions", 0) ?: 0,
            abandoned = focusObj?.optInt("abandoned", 0) ?: 0,
            bestStreakDays = focusObj?.optInt("bestStreakDays", 0) ?: 0,
            dayMinutes = dayMinutes,
            enforced = focusObj?.optBoolean("enforced", false) ?: false,
            coins = focusObj?.optInt("coins", 0) ?: 0,
            earned = focusObj?.optInt("earned", focusObj?.optInt("coins", 0) ?: 0) ?: 0,
            owned = owned,
            questClaims = questClaims,
            shards = run {
                val arr = focusObj?.optJSONArray("shards")
                if (arr == null) emptyList()
                else (0 until arr.length()).mapNotNull { i -> arr.optString(i, "").takeIf { s -> s.isNotBlank() } }.take(80)
            }
        )

        val periodTimes = mutableListOf<String>()
        root.optJSONArray("periodTimes")?.let { arr ->
            for (i in 0 until arr.length()) periodTimes.add(arr.getString(i))
        }

        val wordCards = mutableListOf<WordCard>()
        root.optJSONArray("wordCards")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val w = o.optString("w", "").trim()
                if (w.isNotBlank()) wordCards.add(
                    WordCard(
                        u = o.optInt("u", 0), deck = o.optString("deck", ""), w = w,
                        ipa = o.optString("ipa", ""), pos = o.optString("pos", ""),
                        cn = o.optString("cn", "")
                    )
                )
            }
        }
        fun strSet(key: String): Set<String> {
            val out = mutableSetOf<String>()
            root.optJSONArray(key)?.let { arr -> for (i in 0 until arr.length()) out.add(arr.getString(i)) }
            return out
        }
        val ledger = mutableListOf<LedgerEntry>()
        root.optJSONArray("ledger")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                ledger.add(
                    LedgerEntry(
                        id = o.optString("id", newId("lg")), date = o.optString("date", ""),
                        amount = o.optDouble("amount", 0.0), category = o.optString("category", "其他"),
                        note = o.optString("note", ""), createdAt = o.optLong("createdAt", 0L), direction = o.optString("direction", "expense")
                    )
                )
            }
        }

        val healthObj = root.optJSONObject("health")
        val health = HealthData(
            watch = healthObj?.optString("watch", "") ?: "",
            steps = healthObj?.optInt("steps", 0) ?: 0,
            sleepH = healthObj?.optDouble("sleepH", 0.0) ?: 0.0,
            hr = healthObj?.optInt("hr", 0) ?: 0,
            weight = healthObj?.optDouble("weight", 0.0) ?: 0.0,
            water = healthObj?.optInt("water", 0) ?: 0,
            waterDate = healthObj?.optString("waterDate", "") ?: "",
            remindWater = healthObj?.optBoolean("remindWater", false) ?: false,
            waterEvery = healthObj?.optInt("waterEvery", 60) ?: 60,
            lastWaterAt = healthObj?.optLong("lastWaterAt", 0L) ?: 0L,
            lastSync = healthObj?.optString("lastSync", "") ?: ""
        )

        val diary = mutableListOf<DiaryEntry>()
        root.optJSONArray("diary")?.let { dArr ->
            for (i in 0 until dArr.length()) {
                val o = dArr.optJSONObject(i) ?: continue
                fun strList(key: String): List<String> {
                    val a = o.optJSONArray(key) ?: return emptyList()
                    return (0 until a.length()).mapNotNull { i -> a.optString(i, "").takeIf { it.isNotBlank() } }
                }
                diary.add(DiaryEntry(
                    date = o.optString("date", ""),
                    text = o.optString("text", ""),
                    mood = o.optString("mood", ""),
                    tags = strList("tags"),
                    photos = strList("photos"),
                    gratitude = o.optString("gratitude", ""),
                    weather = o.optString("weather", ""),
                    updatedAt = o.optLong("updatedAt", 0L)
                ))
            }
        }
        val memories = mutableListOf<com.zhaoxi.app.data.MemoryItem>()
        root.optJSONArray("memories")?.let { mArr ->
            for (i in 0 until mArr.length()) {
                val o = mArr.optJSONObject(i) ?: continue
                fun pl(key: String): List<String> {
                    val a = o.optJSONArray(key) ?: return emptyList()
                    return (0 until a.length()).mapNotNull { j -> a.optString(j, "").takeIf { it.isNotBlank() } }
                }
                memories.add(com.zhaoxi.app.data.MemoryItem(
                    id = o.optString("id", "").ifBlank { "m_$i" },
                    title = o.optString("title", ""),
                    tag = o.optString("tag", "日常").ifBlank { "日常" },
                    date = o.optString("date", ""),
                    text = o.optString("text", ""),
                    mood = o.optString("mood", ""),
                    photos = pl("photos"),
                    createdAt = o.optLong("createdAt", 0L)
                ))
            }
        }
        return AppData(
            tasks = tasks,
            checkins = checkins,
            name = root.optString("name", ""),
            petLocked = root.optBoolean("petLocked", true),
            petChosen = root.optBoolean("petChosen", false),
            health = health,
            dailyReminderEnabled = root.optBoolean("dailyReminderEnabled", true),
            dailyReminderTime = root.optString("dailyReminderTime", "21:00"),
            habits = habits,
            activeHabitId = active,
            courses = courses,
            exams = exams,
            profile = profile,
            focus = focus,
            termStart = root.optString("termStart", ""),
            periodTimes = if (periodTimes.size == 11) periodTimes else defaultPeriodTimes(),
            wordCards = wordCards,
            wordKnown = strSet("wordKnown"),
            wordWrong = strSet("wordWrong"),
            ledger = ledger,
            focusWhitelist = strSet("focusWhitelist"),
            wordHistory = run {
                val out = mutableListOf<String>()
                root.optJSONArray("wordHistory")?.let { arr -> for (i in 0 until arr.length()) out.add(arr.getString(i)) }
                out
            },
            worldJson = root.optJSONObject("world")?.toString() ?: "",
            diary = diary,
            memories = memories,
            sfx = root.optBoolean("sfx", true)
        )
    }

    private fun JSONObject.optStringOrNull(key: String): String? {
        if (!has(key) || isNull(key)) return null
        val v = optString(key, "")
        return v.ifBlank { null }
    }
}
