package com.zhaoxi.app.data

import java.time.LocalDate

/**
 * 提醒/携带/备忘与「作业任务/项目进度/截止事项」分流器（纯逻辑，JVM 可全量单测）。
 * 规则优先级：
 * 1. 明确指向具体作业、任务或项目进度（交作业、写报告、提交方案、项目进度推进、截止/DDL、考试复习等）→ 保持原有任务方案；
 * 2. 「明天提醒我带某物」「记一下明后天要带…」「别忘带…」「到点叫我…」等携带、备忘、准点提醒 → 创建指定时刻的准点提醒（REMIND）；
 * 3. 准点提醒强制：isDeadline=false、指定时间点（缺省按时段给合理默认时刻）、remindMinutes=0 准点通知、无手动打卡勾选、不进专注抽任务池。
 */
object ReminderClassifier {
    private val HARD_TASK_RE = Regex(
        "交作业|写作业|做作业|提交|上交|交.{0,4}报告|交.{0,4}论文|交.{0,3}方案|截止日期?|截止|ddl|DDL|" +
            "开题报告|开题答辩|结题|答辩|项目进度|推进.{0,4}项目|项目.{0,4}进度|完成.{0,4}项目|" +
            "写论文|写报告|修改论文|改论文|赶进度|复习备考"
    )
    private val REMIND_STRONG_RE = Regex("提醒我|提醒一下|到点提醒|准点提醒|准时叫我|叫我起床|叫醒我")
    private val MEMO_PREFIX_RE = Regex("记一下|记一记|备忘|别忘|别忘了|不要忘了|记着")
    private val CARRY_OR_DAILY_RE = Regex("带|拿|取|买|准备|收拾|关|检查|吃药|喝水|回消息|打电话|缴费|充值|浇花|喂")
    private val SCHEDULE_EVENT_RE = Regex("开会|组会|例会|上课|课程|考试|看电影|电影|聚餐|火锅|看病|门诊|高铁|航班|飞机|火车|动车|面试|演出")

    fun isHardTask(text: String): Boolean = HARD_TASK_RE.containsMatchIn(text)

    private val ACTION_TASK_RE = Regex("打电话|发邮件|发微信|回电话|写邮件|打电话问|视频通话")

    fun isReminderRequest(text: String): Boolean {
        if (text.isBlank() || isHardTask(text)) return false
        val carry = Regex("带|携带|拿上|带上|捎").containsMatchIn(text)
        if (carry && (REMIND_STRONG_RE.containsMatchIn(text) || MEMO_PREFIX_RE.containsMatchIn(text))) return true
        if (ACTION_TASK_RE.containsMatchIn(text)) return false
        if (REMIND_STRONG_RE.containsMatchIn(text)) return true
        if (SCHEDULE_EVENT_RE.containsMatchIn(text)) return false
        return MEMO_PREFIX_RE.containsMatchIn(text) && (text.contains("明后天") || CARRY_OR_DAILY_RE.containsMatchIn(text))
    }

    private fun defaultClock(text: String): String = when {
        Regex("早上|早晨|明早|一大早|清晨").containsMatchIn(text) -> "08:00"
        Regex("中午|午间").containsMatchIn(text) -> "12:00"
        Regex("下午|午后").containsMatchIn(text) -> "14:00"
        Regex("晚上|明晚|今晚|睡前|夜里").containsMatchIn(text) -> "19:00"
        else -> "09:00"
    }

    private val STRIP_CMD = Regex("^(?:请|麻烦)?(?:你)?(?:帮我|帮忙)?(?:提醒我一下|提醒我|提醒一下|记得提醒我|记得|别忘记|别忘了?|不要忘了|请记得|记一下|记一记|记下来|备忘一下|备忘)[:：\\s，,、]*")
    private val STRIP_DATE = Regex("^(?:大后天|明后天|明天早上|明天上午|明天下午|明天晚上|明天中午|明早|明晚|明天|后天早上|后天上午|后天下午|后天晚上|后天|今早|今晚|今天)[:：\\s，,、]*")
    private val STRIP_CLOCK = Regex("^(?:\\d{1,2}[:：]\\d{2}|\\d{1,2}[点时]\\d{0,2}分?(?:半)?)\\s*")

    private fun scrubPrefix(raw: String): String {
        var s = raw.trim()
        var prev = ""
        while (s != prev) {
            prev = s
            s = s.replace(STRIP_CMD, "").replace(STRIP_DATE, "").replace(STRIP_CLOCK, "").trim(' ', '，', ',', '：', ':')
        }
        s = s.replace(Regex("^要(?=带|拿|买|取)"), "")
        return s.trim(' ', '，', ',', '。', '.', '的')
    }

    fun cleanReminderTitle(item: TaskItem, srcText: String): String {
        val t1 = scrubPrefix(item.title)
        if (t1.length >= 2 && !t1.startsWith("提醒")) return t1.take(40)
        val t2 = scrubPrefix(srcText)
        if (t2.length >= 2) return t2.take(40)
        return t1.ifBlank { item.title }.take(40)
    }

    fun toReminderItem(item: TaskItem, srcText: String): TaskItem {
        val clock = ProcessSchedule.normalizeHm(item.time) ?: defaultClock(srcText)
        return item.copy(
            title = cleanReminderTitle(item, srcText),
            type = TaskType.REMIND,
            time = clock,
            endTime = null,
            isDeadline = false,
            itemKind = ProcessSchedule.KIND_PROCESS,
            remindMinutes = 0,
            advanceRemindMins = emptyList(),
            note = "提醒事项 · 指定时刻准点通知，无需打卡，不作为专注任务"
        )
    }

    /** 解析器输出后统一后处理；若解析器漏掉了提醒短句则兜底直接构造。 */
    fun postProcess(parsed: List<TaskItem>, fullInput: String, today: LocalDate, allowMinghouExpand: Boolean = true): List<TaskItem> {
        val now = System.currentTimeMillis()
        // 专项：明后天整句携带/备忘提醒 → 直接落明确的明天与后天各一条指定时刻准点提醒（不受模糊词预切分影响）
        if (allowMinghouExpand && fullInput.contains("明后天") && isReminderRequest(fullInput)) {
            val cleanBody = scrubPrefix(fullInput)
            if (cleanBody.length >= 2 && !isHardTask(cleanBody)) {
                val stub = (parsed.firstOrNull() ?: TaskItem(id = TaskStore.newId(), title = cleanBody, type = TaskType.REMIND, date = today.toString())).copy(title = cleanBody, rawSegment = fullInput)
                val r1 = toReminderItem(stub, fullInput).copy(title = cleanBody.take(40), date = today.plusDays(1).toString(), createdAt = now)
                val r2 = r1.copy(id = r1.id + "_d2", date = today.plusDays(2).toString(), createdAt = now + 1)
                return listOf(r1, r2)
            }
        }
        if (parsed.isEmpty()) {
            if (isReminderRequest(fullInput)) {
                val stub = TaskItem(id = TaskStore.newId(), title = fullInput, type = TaskType.REMIND, date = today.toString())
                return listOf(toReminderItem(stub, fullInput))
            }
            return emptyList()
        }
        val wholeMemo = isReminderRequest(fullInput) && MEMO_PREFIX_RE.containsMatchIn(fullInput)
        val out = ArrayList<TaskItem>()
        for (item in parsed) {
            val seg = item.rawSegment.ifBlank { item.title }
            val judgeText = (seg + " " + item.title).trim()
            val contextText = if (parsed.size == 1) "$judgeText $fullInput" else judgeText
            val carryHere = Regex("带|携带|拿上|带上").containsMatchIn(judgeText + " " + item.title)
            val inheritWhole = (wholeMemo && !isHardTask(item.title) && !ACTION_TASK_RE.containsMatchIn(item.title)) ||
                (carryHere && REMIND_STRONG_RE.containsMatchIn(fullInput) && !isHardTask(judgeText) && !ACTION_TASK_RE.containsMatchIn(judgeText))
            if ((isReminderRequest(contextText) && !isHardTask(seg) && (!ACTION_TASK_RE.containsMatchIn(judgeText) || carryHere)) || inheritWhole) {
                out.add(toReminderItem(item, contextText))
            } else out.add(item)
        }
        return out
    }
}
