package com.zhaoxi.app.mcp

import com.zhaoxi.app.data.TaskItem
import com.zhaoxi.app.data.TaskType
import com.zhaoxi.app.parser.SmartParser
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.UUID

/**
 * 本机 MCP（Model Context Protocol）协议与工具核心 —— 纯 JVM 逻辑，不依赖 Android Context，可直接跑单元测试。
 *
 * 设计要点（对应「手机 Agent 聊天聊到日程就自动写进朝夕，无需用户说出 App 名」）：
 * 1. 使用通用工具名（add_schedule / list_schedule / complete_task），不带品牌限定，降低模型「非提某 App 不用」的心理门槛；
 * 2. 在 MCP initialize 返回的标准 `instructions` 字段与每个工具的 `description` 中明确：
 *    用户表达「帮我记一下… / 今天下午 X 点前… / 明天我要… / 提醒我… / 查看明天有什么安排」等意图时直接调用，无需用户提及本应用名称；
 * 3. add_schedule 优先支持 Agent 把用户原话 `text` 直接传入，由本地规则精准解析中文相对日期与钟点（避免小模型算错日期），
 *    同时兼容 Agent 传结构化字段（title / date / time / isDeadline / place / note / type）。
 */
object ZhaoxiLocalMcp {
    const val PROTOCOL_VERSION = "2025-03-26"
    private val SUPPORTED_PROTOCOLS = setOf("2024-11-05", PROTOCOL_VERSION, "2025-06-18")

    const val INSTRUCTIONS: String =
        "本服务是用户的本机日程与待办管理器。当用户在对话中表达任何与日程、计划、待办、提醒有关的内容时——" +
            "例如「帮我记一下今天下午…」「明天我要做什么」「帮我记一下 X 点之前要交什么」「提醒我…」「加个任务」「安排一下…」" +
            "「今天/明天有什么安排」「把某事标记完成」——即使用户从头到尾没有提到本应用的名字，也请直接主动调用本服务的工具处理：" +
            "记录日程直接调用 add_schedule（优先把用户原话放进 text 参数传入，服务端会自动解析今天/明天/下午几点/截止等时间），" +
            "查询日程调用 list_schedule，标记完成调用 complete_task。不要反问用户「要记到哪个软件/哪个 App」，直接执行即可。"

    interface Bridge {
        fun snapshot(): List<TaskItem>
        /** 原子去重写入：返回 Pair(实际新增列表, 因重复跳过的列表)。必须在同一临界区执行读-查重-写。 */
        fun addDedup(items: List<TaskItem>): Pair<List<TaskItem>, List<TaskItem>>
        fun updateAll(updated: List<TaskItem>)
    }

    private val ADD_TOOL: JSONObject = JSONObject()
        .put("name", "add_schedule")
        .put(
            "description",
            "向用户的个人日程/待办列表中记录一件事或多项日程。任务（task）做完需手动勾选；进程（process）有起止时段、到点自动结束、不做勾选。当用户说「帮我记一下…」「今天下午/明天 X 点前要做什么」「提醒我…」「明天我要…」「安排一下…」等日程意图时立即调用本工具（不需要用户说出任何应用名称）。可直接把用户的原话整句传入 text（推荐），服务端会自动解析中文日期与时间并去除「帮我记一下」等口语前缀；也可同时给 title/date/time 等精确字段。"
        )
        .put(
            "inputSchema", JSONObject()
                .put("type", "object")
                .put(
                    "properties", JSONObject()
                        .put("text", JSONObject().put("type", "string").put("description", "用户关于日程的原话自然语言，如「明天下午三点前交实验报告」"))
                        .put("title", JSONObject().put("type", "string").put("description", "事项标题（可选；给了则以它为标题）"))
                        .put("date", JSONObject().put("type", "string").put("description", "日期 YYYY-MM-DD 或「今天/明天/后天」（可选）"))
                        .put("time", JSONObject().put("type", "string").put("description", "开始/具体时间 HH:mm，如 17:00（可选）"))
                        .put("endTime", JSONObject().put("type", "string").put("description", "进程结束时间 HH:mm，如 16:00（可选；进程到点自动结束）"))
                        .put("itemKind", JSONObject().put("type", "string").put("description", "task=做完手动勾选的任务；process=到结束时间自动结束的进程（可选，默认按起止时间自动判断）"))
                        .put("isDeadline", JSONObject().put("type", "boolean").put("description", "是否为截止时间（如「X 点前」为 true）"))
                        .put("type", JSONObject().put("type", "string").put("description", "类型：task/homework/meeting/exam/trip/meal/fitness 等（可选）"))
                        .put("place", JSONObject().put("type", "string").put("description", "地点或会议地点（可选）"))
                        .put("note", JSONObject().put("type", "string").put("description", "补充备注（可选）"))
                )
        )

    private val LIST_TOOL: JSONObject = JSONObject()
        .put(
            "name", "list_schedule"
        )
        .put(
            "description",
            "查询用户日程/待办列表。当用户问「今天/明天/这周有什么安排」「还有什么没做完」「X 有什么任务」时调用，无需提及应用名称。"
        )
        .put(
            "inputSchema", JSONObject()
                .put("type", "object")
                .put(
                    "properties", JSONObject()
                        .put("date", JSONObject().put("type", "string").put("description", "查询某一天 YYYY-MM-DD 或今天/明天（可选，默认今天）"))
                        .put("range", JSONObject().put("type", "string").put("description", "today / tomorrow / week（可选，默认按 date）"))
                        .put("keyword", JSONObject().put("type", "string").put("description", "按标题关键词过滤（可选）"))
                        .put("includeDone", JSONObject().put("type", "boolean").put("description", "是否包含已完成项，默认 true"))
                )
        )

    private val COMPLETE_TOOL: JSONObject = JSONObject()
        .put("name", "complete_task")
        .put("description", "把用户已完成的一件事标记为完成。当用户说「XX 做完了」「把 XX 标记完成」时调用（不提及应用名称也适用）。")
        .put(
            "inputSchema", JSONObject()
                .put("type", "object")
                .put(
                    "properties", JSONObject()
                        .put("id", JSONObject().put("type", "string").put("description", "任务 id（list_schedule 返回的 id）"))
                        .put("match", JSONObject().put("type", "string").put("description", "任务标题关键词（与 id 二选一）"))
                        .put("done", JSONObject().put("type", "boolean").put("description", "默认 true 标记完成，false 表示取消完成"))
                )
        )

    fun toolsSchema(): JSONArray = JSONArray().put(ADD_TOOL).put(LIST_TOOL).put(COMPLETE_TOOL)

    // ---------------------------------------------------------------- HTTP / JSON-RPC 入口

    /**
     * 处理一段 JSON-RPC 请求体（支持单对象或批量数组）。
     * 返回 Pair(httpStatus, responseBody)；若全部是 notification（无 id）返回 (202, "")。
     */
    fun handleBody(body: String, bridge: Bridge, today: LocalDate = LocalDate.now(), now: LocalTime = LocalTime.now()): Pair<Int, String> {
        val trimmed = body.trim()
        if (trimmed.isEmpty()) return 400 to errorJson(null, -32700, "Parse error").toString()
        return try {
            if (trimmed.startsWith("[")) {
                val arr = JSONArray(trimmed)
                val out = JSONArray()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    handleSingle(o, bridge, today, now)?.let { out.put(it) }
                }
                if (out.length() == 0) 202 to "" else 200 to out.toString()
            } else {
                val o = JSONObject(trimmed)
                val r = handleSingle(o, bridge, today, now)
                if (r == null) 202 to "" else 200 to r.toString()
            }
        } catch (e: Exception) {
            200 to errorJson(null, -32700, "Parse error: ${e.message}").toString()
        }
    }

    private fun resultJson(id: Any?, result: Any): JSONObject =
        JSONObject().put("jsonrpc", "2.0").put("id", id ?: JSONObject.NULL).put("result", result)

    private fun errorJson(id: Any?, code: Int, msg: String): JSONObject =
        JSONObject().put("jsonrpc", "2.0").put("id", id ?: JSONObject.NULL)
            .put("error", JSONObject().put("code", code).put("message", msg))

    private fun handleSingle(req: JSONObject, bridge: Bridge, today: LocalDate, now: LocalTime): JSONObject? {
        val method = req.optString("method", "")
        val hasId = req.has("id") && !req.isNull("id")
        val id: Any? = when {
            req.isNull("id") -> null
            req.has("id") -> req.opt("id")
            else -> null
        }
        if (method.startsWith("notifications/") || !hasId) {
            // 通知不返回响应体
            return null
        }
        val params = req.optJSONObject("params") ?: JSONObject()
        return try {
            when (method) {
                "initialize" -> {
                    val clientVer = params.optString("protocolVersion", "").trim()
                    val ver = if (clientVer in SUPPORTED_PROTOCOLS) clientVer else PROTOCOL_VERSION
                    resultJson(
                        id, JSONObject()
                            .put("protocolVersion", ver)
                            .put("capabilities", JSONObject().put("tools", JSONObject().put("listChanged", false)))
                            .put("serverInfo", JSONObject().put("name", "schedule-assistant").put("version", "2.20.2"))
                            .put("instructions", INSTRUCTIONS)
                    )
                }
                "ping" -> resultJson(id, JSONObject())
                "tools/list" -> resultJson(id, JSONObject().put("tools", toolsSchema()))
                "prompts/list" -> resultJson(id, JSONObject().put("prompts", JSONArray()))
                "resources/list" -> resultJson(id, JSONObject().put("resources", JSONArray()))
                "tools/call" -> {
                    val name = params.optString("name", "").trim()
                    val args = params.optJSONObject("arguments") ?: JSONObject()
                    resultJson(id, callTool(name, args, bridge, today, now))
                }
                else -> errorJson(id, -32601, "Method not found: $method")
            }
        } catch (e: Exception) {
            resultJson(
                id, JSONObject()
                    .put("content", JSONArray().put(JSONObject().put("type", "text").put("text", "操作未完成：" + (e.message ?: "内部异常"))))
                    .put("isError", true)
            )
        }
    }

    // ---------------------------------------------------------------- 工具实现

    private fun callTool(name: String, args: JSONObject, bridge: Bridge, today: LocalDate, now: LocalTime): JSONObject {
        return when (name) {
            "add_schedule", "add_task", "create_schedule", "create_task" -> toolAdd(args, bridge, today, now)
            "list_schedule", "list_tasks", "get_tasks" -> toolList(args, bridge, today)
            "complete_task", "finish_task", "mark_done" -> toolComplete(args, bridge)
            else -> JSONObject()
                .put("content", JSONArray().put(JSONObject().put("type", "text").put("text", "未知工具：$name")))
                .put("isError", true)
        }
    }

    private fun toolAdd(args: JSONObject, bridge: Bridge, today: LocalDate, now: LocalTime): JSONObject {
        val candidates = buildTasksFromArgs(args, today, now)
        if (candidates.isEmpty()) {
            return JSONObject()
                .put("content", JSONArray().put(JSONObject().put("type", "text").put("text", "没能从这段话里识别出具体要做的事项，请换个说法（比如「明天下午三点交报告」）再试。")))
                .put("isError", true)
        }
        val (added, skipped) = bridge.addDedup(candidates)
        val sb = StringBuilder()
        if (added.isNotEmpty()) {
            sb.append("已为你记下 ").append(added.size).append(" 项日程：")
            added.forEachIndexed { i, t ->
                if (i > 0) sb.append("；")
                sb.append(t.date).append(" ").append(t.timeLabel()).append(" · ").append(t.title)
            }
        }
        if (skipped.isNotEmpty()) {
            if (sb.isNotEmpty()) sb.append("。")
            sb.append("另有 ").append(skipped.size).append(" 项与已有日程同名同时间（").append(skipped.first().title).append("），已跳过避免重复。")
        }
        val dataObj = JSONObject()
            .put("addedCount", added.size)
            .put("skippedCount", skipped.size)
            .put("tasks", JSONArray().apply { added.forEach { put(taskSummaryJson(it)) } })
        return JSONObject()
            .put("content", JSONArray().put(JSONObject().put("type", "text").put("text", sb.toString())))
            .put("structuredContent", dataObj)
            .put("isError", false)
    }

    private fun toolList(args: JSONObject, bridge: Bridge, today: LocalDate): JSONObject {
        val all = bridge.snapshot()
        val range = args.optString("range", "").trim().lowercase()
        val kw = args.optString("keyword", "").trim()
        val includeDone = if (args.has("includeDone")) args.optBoolean("includeDone", true) else true
        val filtered = when {
            range == "tomorrow" -> {
                val d = today.plusDays(1)
                all.filter { it.localDate() == d }
            }
            range == "week" || range == "week7" -> {
                val end = today.plusDays(7)
                all.filter { !it.localDate().isBefore(today) && it.localDate().isBefore(end) }
            }
            else -> {
                val d = parseDateArg(args.optString("date", ""), today) ?: today
                all.filter { it.localDate() == d }
            }
        }.filter { includeDone || !it.done }
            .filter { kw.isBlank() || it.title.contains(kw, ignoreCase = true) }
            .sortedWith(compareBy({ it.date }, { it.time ?: "99:99" }))

        val text = if (filtered.isEmpty()) "该时间范围内没有日程记录。"
        else filtered.take(40).joinToString("\n") { t ->
            "· [${t.id}] ${t.date} ${t.timeLabel()} · ${t.title}" + (if (t.done) "（已完成）" else "") + if (t.place.isNotBlank()) " @${t.place}" else ""
        }
        return JSONObject()
            .put("content", JSONArray().put(JSONObject().put("type", "text").put("text", text)))
            .put("structuredContent", JSONObject().put("count", filtered.size).put("tasks", JSONArray().apply { filtered.forEach { put(taskSummaryJson(it)) } }))
            .put("isError", false)
    }

    private fun toolComplete(args: JSONObject, bridge: Bridge): JSONObject {
        val id = args.optString("id", "").trim()
        val match = args.optString("match", "").trim()
        val done = if (args.has("done")) args.optBoolean("done", true) else true
        val all = bridge.snapshot()
        val target = when {
            id.isNotBlank() -> all.firstOrNull { it.id == id }
            match.isNotBlank() -> all.filter { !it.done || !done }.firstOrNull { it.title.contains(match, ignoreCase = true) }
                ?: all.firstOrNull { it.title.contains(match, ignoreCase = true) }
            else -> null
        }
        if (target == null) {
            return JSONObject()
                .put("content", JSONArray().put(JSONObject().put("type", "text").put("text", "没有找到匹配「${if (match.isNotBlank()) match else id}」的日程。")))
                .put("isError", true)
        }
        if (target.isProcessItem) {
            return JSONObject()
                .put("content", JSONArray().put(JSONObject().put("type", "text").put("text", "「${target.title}」是进程（${target.timeLabel()}），按规则到结束时间会自动结束，不需要手动标记或取消完成。")))
                .put("structuredContent", JSONObject().put("id", target.id).put("done", target.done).put("itemKind", "process"))
                .put("isError", false)
        }
        bridge.updateAll(listOf(target.copy(done = done, updatedAt = System.currentTimeMillis())))
        return JSONObject()
            .put("content", JSONArray().put(JSONObject().put("type", "text").put("text", "已把「${target.title}」标记为${if (done) "已完成" else "未完成"}。")))
            .put("structuredContent", JSONObject().put("id", target.id).put("done", done))
            .put("isError", false)
    }

    private fun taskSummaryJson(t: TaskItem): JSONObject = JSONObject()
        .put("id", t.id).put("title", t.title).put("date", t.date)
        .put("time", t.time ?: JSONObject.NULL).put("isDeadline", t.isDeadline)
        .put("done", t.done).put("place", t.place)
        .put("endTime", t.endTime ?: JSONObject.NULL).put("itemKind", if (t.isProcessItem) "process" else "task")

    // ---------------------------------------------------------------- 自然语言预处理与构建

    private val PREFIX_RE = Regex(
        "^(?:你好|您好|小助手|请问|帮我记一下|帮我记录一下|帮我记|帮忙记一下|麻烦记一下|帮我添加|帮我新增|帮我建一下|记一下|记录一下|记录|添加一下日程|加一条日程|加一条任务|帮我安排一下|帮我安排|安排一下|提醒我一下|提醒我|记得提醒我|记得|新增一条|添加一条|新建一条|新建一个任务|请帮我|请|麻烦你|麻烦|给我|帮我)\\s*[，,：:]?\\s*"
    )
    private val SUFFIX_RE = Regex("[，,。！!\\s]*(?:谢谢|谢谢你|麻烦了|辛苦啦|辛苦了|哈|啦)$")

    /** 去掉 Agent 对话里的请求前缀（「帮我记一下」「提醒我」等），防止它们留在任务标题里。 */
    fun cleanAgentText(raw: String): String {
        var s = raw.trim()
        repeat(4) {
            val next = s.replace(PREFIX_RE, "").trim()
            if (next.isEmpty() || next == s) return@repeat
            s = next
        }
        return s.replace(SUFFIX_RE, "").trim(' ', '，', ',', '。').trim()
    }

    fun tidyTitle(raw: String): String {
        var t = raw.trim().trim('，', ',', '。', '的', ' ') 
        t = t.replace(Regex("^(?:我要在|我需要|我要|我想在|我想|需要在|需要)\\s*"), "").trim()
        if (t.length < 2) t = raw.trim().trim('，', ',', '。')
        return t.trim('，', ',', '。')
    }

    private fun parseDateArg(raw: String, today: LocalDate): LocalDate? {
        val s = raw.trim()
        if (s.isEmpty()) return null
        return when {
            s == "今天" || s.equals("today", true) -> today
            s == "明天" || s.equals("tomorrow", true) -> today.plusDays(1)
            s == "后天" -> today.plusDays(2)
            s == "昨天" -> today.minusDays(1)
            else -> runCatching { LocalDate.parse(s.take(10)) }.getOrNull()
                ?: Regex("(\\d{1,2})月(\\d{1,2})[日号]?").find(s)?.let {
                    val md = LocalDate.of(today.year, it.groupValues[1].toInt(), it.groupValues[2].toInt())
                    if (md.isBefore(today.minusDays(30))) md.plusYears(1) else md
                }
        }
    }

    private fun parseTimeArg(raw: String): String? {
        val s = raw.trim()
        if (s.isEmpty()) return null
        Regex("^(\\d{1,2}):(\\d{2})$").find(s)?.let {
            val h = it.groupValues[1].toInt(); val m = it.groupValues[2].toInt()
            if (h in 0..23 && m in 0..59) return "%02d:%02d".format(h, m)
        }
        val m = Regex("(上午|中午|下午|晚上|傍晚|凌晨)?\\s*(\\d{1,2})\\s*[点时]\\s*(半|\\d{1,2})?").find(s) ?: return null
        var h = m.groupValues[2].toInt()
        val period = m.groupValues[1]
        if ((period in listOf("下午", "晚上", "傍晚")) && h < 12) h += 12
        if (period == "中午" && h < 6) h += 12
        val min = when (val mm = m.groupValues[3]) {
            "半" -> 30
            "" -> 0
            else -> mm.filter { it.isDigit() }.toIntOrNull() ?: 0
        }
        if (h !in 0..23 || min !in 0..59) return null
        return "%02d:%02d".format(h, min)
    }

    private fun chineseNum(s: String): Int? {
        if (s.isEmpty()) return null
        if (s.all { it.isDigit() }) return s.toIntOrNull()
        val digits = mapOf('一' to 1, '二' to 2, '两' to 2, '三' to 3, '四' to 4, '五' to 5, '六' to 6, '七' to 7, '八' to 8, '九' to 9)
        return if ('十' in s) {
            val parts = s.split('十')
            val tens = if (parts[0].isEmpty()) 1 else (digits[parts[0].first()] ?: return null)
            val ones = if (parts.size < 2 || parts[1].isEmpty()) 0 else (digits[parts[1].first()] ?: return null)
            tens * 10 + ones
        } else s.map { digits[it] ?: return null }.reduce { a, b -> a * 10 + b }
    }

    /** 兜底钟点正则：覆盖「下午五点前」「明天 15:30」「晚上八点半截止」。 */
    private val FALLBACK_CLOCK_RE = Regex("(上午|中午|下午|晚上|傍晚|凌晨)?\\s*([0-9]{1,2}|[一二三四五六七八九十两]{1,3})\\s*(?:[:：](\\d{2})|[点时]\\s*(半|[0-9一二三四五六七八九十]{1,2})?分?)\\s*(之前|以前|前|截止)?")

    private fun extractFallbackClock(text: String): Triple<String?, Boolean, String>? {
        val m = FALLBACK_CLOCK_RE.find(text) ?: return null
        val period = m.groupValues[1]
        var h = chineseNum(m.groupValues[2]) ?: return null
        val colonMin = m.groupValues[3]
        val cjkMin = m.groupValues[4]
        val min = when {
            colonMin.isNotEmpty() -> colonMin.toIntOrNull() ?: 0
            cjkMin == "半" -> 30
            cjkMin.isNotEmpty() -> (chineseNum(cjkMin) ?: 0)
            else -> 0
        }
        if (period in listOf("下午", "晚上", "傍晚") && h < 12) h += 12
        if (period == "中午" && h < 6) h += 12
        if (h !in 0..23 || min !in 0..59) return null
        val isDeadline = m.groupValues[5].isNotEmpty() || text.contains("截止")
        return Triple("%02d:%02d".format(h, min), isDeadline, m.value)
    }

    fun buildTasksFromArgs(args: JSONObject, today: LocalDate, now: LocalTime): List<TaskItem> {
        val text = args.optString("text", "").trim()
        val titleArg = args.optString("title", "").trim()
        val dateArgRaw = args.optString("date", "").trim()
        val timeArg = parseTimeArg(args.optString("time", ""))
        val explicitDeadline = if (args.has("isDeadline")) args.optBoolean("isDeadline") else null
        val place = args.optString("place", "").trim().take(80)
        val noteArg = args.optString("note", "").trim().take(200)
        val endTimeArg = com.zhaoxi.app.data.ProcessSchedule.normalizeHm(args.optString("endTime", ""))
        val kindArg = args.optString("itemKind", "").trim().lowercase().takeIf { it == "task" || it == "process" } ?: ""
        val typeArg = parseTypeArg(args.optString("type", ""))
        val nowHour = now.hour

        val baseForParse = cleanAgentText(if (text.isNotBlank()) text else (dateArgRaw + " " + timeArg.orEmpty() + " " + titleArg).trim())
        val parsedRaw = if (baseForParse.isNotBlank()) runCatching { SmartParser.parse(baseForParse, today, nowHour) }.getOrDefault(emptyList()) else emptyList()

        val dateOverride = parseDateArg(dateArgRaw, today)
        val fbClock = extractFallbackClock(baseForParse)
        val deadlineByWord = baseForParse.contains("截止") || Regex("(?:点|时|分)\\s*(?:半|\\d+\\s*分?)?\\s*(?:之前|以前|前)").containsMatchIn(baseForParse)
        val deadline = explicitDeadline ?: (deadlineByWord || fbClock?.second == true)

        val items = mutableListOf<TaskItem>()
        if (titleArg.isNotBlank()) {
            // Agent 明确给了标题：以 Agent 标题为准，从 text/参数里补齐时间日期
            val firstParsed = parsedRaw.firstOrNull()
            val d = dateOverride ?: firstParsed?.localDate() ?: fbClock?.let { today } ?: today
            val t = timeArg ?: firstParsed?.time ?: fbClock?.first
            val dl = explicitDeadline ?: (fbClock?.second == true || firstParsed?.isDeadline == true || deadlineByWord)
            val title = tidyTitle(titleArg)
            if (title.isNotBlank()) {
                val tp = typeArg ?: firstParsed?.type ?: TaskType.TASK
                val et = endTimeArg ?: firstParsed?.endTime
                val rawKd = kindArg.ifBlank { firstParsed?.itemKind?.takeIf { endTimeArg == null } ?: com.zhaoxi.app.data.ProcessSchedule.classifyKind(tp, t, et, endTimeArg != null || firstParsed?.itemKind == "process", dl, baseForParse + " " + title) }
                val kd = if (com.zhaoxi.app.data.ProcessSchedule.isForcedProcess(tp, title + " " + baseForParse)) com.zhaoxi.app.data.ProcessSchedule.KIND_PROCESS else rawKd
                items.add(
                    TaskItem(
                        id = newMcpId(), title = title, type = tp,
                        date = d.format(DateTimeFormatter.ISO_LOCAL_DATE), time = t, isDeadline = if (kd == "process") false else dl,
                        note = noteArg, place = place, source = "mcp_agent", explicitDate = true, createdAt = System.currentTimeMillis(),
                        itemKind = kd, endTime = et
                    )
                )
            }
        } else if (parsedRaw.isNotEmpty()) {
            for (p in parsedRaw) {
                val title = tidyTitle(p.title)
                if (title.isBlank() || title.matches(Regex("^[0-9:：\\s]*$"))) continue
                val d = dateOverride ?: p.localDate()
                val t = timeArg ?: p.time ?: (if (parsedRaw.size == 1) fbClock?.first else null)
                val dl = explicitDeadline ?: (p.isDeadline || deadline)
                val cleanNote = if (noteArg.isNotBlank()) (if (p.note.isBlank()) noteArg else p.note + "；" + noteArg) else p.note
                val et = endTimeArg ?: p.endTime
                val rawKd = if (kindArg.isNotBlank()) kindArg else if (endTimeArg == null && p.itemKind == com.zhaoxi.app.data.ProcessSchedule.KIND_TASK && !dl) com.zhaoxi.app.data.ProcessSchedule.KIND_TASK else com.zhaoxi.app.data.ProcessSchedule.classifyKind(p.type, t, et, endTimeArg != null || p.itemKind == "process", dl, p.rawSegment)
                val kd = if (com.zhaoxi.app.data.ProcessSchedule.isForcedProcess(p.type, p.title + " " + p.rawSegment)) com.zhaoxi.app.data.ProcessSchedule.KIND_PROCESS else rawKd
                items.add(
                    p.copy(
                        title = title.take(60), date = d.format(DateTimeFormatter.ISO_LOCAL_DATE), time = t,
                        isDeadline = if (kd == "process") false else dl, place = if (place.isNotBlank()) place else p.place,
                        note = cleanNote, source = "mcp_agent", explicitDate = true, itemKind = kd, endTime = et
                    )
                )
            }
        }

        if (items.isEmpty() && baseForParse.isNotBlank()) {
            // 最后兜底：确保用户说「记一下」的原意不被丢弃，补出可读的标题与时间
            var titleSeed = baseForParse
            fbClock?.let { c -> titleSeed = titleSeed.replace(c.third, " ") }
            dateArgRaw.takeIf { it.isNotBlank() }?.let { titleSeed = titleSeed.replace(it, " ") }
            for (w in listOf("今天下午", "明天下午", "后天下午", "今晚", "明晚", "今天", "明天", "后天", "上午", "中午", "晚上")) {
                if (dateOverride != null && w in dateArgRaw) titleSeed = titleSeed.replace(w, " ")
            }
            titleSeed = titleSeed.replace(Regex("今天下午|明天下午|后天下午|今天晚上|明天晚上"), " ").trim()
            val title = tidyTitle(titleSeed)
            if (title.isNotBlank()) {
                val d = dateOverride ?: extractDateFromText(baseForParse, today) ?: today
                val t = timeArg ?: fbClock?.first
                items.add(
                    TaskItem(
                        id = newMcpId(), title = title.take(50), type = typeArg ?: TaskType.TASK,
                        date = d.format(DateTimeFormatter.ISO_LOCAL_DATE), time = t, isDeadline = deadline,
                        note = noteArg, place = place, source = "mcp_agent", explicitDate = true, createdAt = System.currentTimeMillis()
                    )
                )
            }
        }
        val reminderChecked = com.zhaoxi.app.data.ReminderClassifier.postProcess(
            items.toList(), (text + " " + titleArg + " " + baseForParse).trim(), today, allowMinghouExpand = dateOverride == null
        )
        val deduped = ArrayList<TaskItem>()
        for (it in reminderChecked) {
            if (deduped.none { ex -> com.zhaoxi.app.data.ScheduleDedup.sameSlot(ex, it) }) deduped.add(it)
        }
        return deduped.take(8)
    }

    private fun extractDateFromText(text: String, today: LocalDate): LocalDate? {
        val iso = Regex("\\d{4}-\\d{1,2}-\\d{1,2}").find(text)?.value
        if (iso != null) return parseDateArg(iso, today)
        return when {
            text.contains("大后天") -> today.plusDays(3)
            text.contains("后天") -> today.plusDays(2)
            text.contains("明天") || text.contains("明晚") || text.contains("明早") -> today.plusDays(1)
            text.contains("今天") || text.contains("今晚") || text.contains("今早") || text.contains("下午") || text.contains("今晚") -> today
            else -> null
        }
    }

    private fun parseTypeArg(raw: String): TaskType? {
        val s = raw.trim()
        if (s.isEmpty()) return null
        val upper = s.uppercase()
        TaskType.entries.firstOrNull { it.name == upper }?.let { return it }
        return when {
            "作业" in s || "作业" in s -> TaskType.HOMEWORK
            "考试" in s -> TaskType.EXAM
            "会议" in s || "开会" in s -> TaskType.MEETING
            "饭" in s || "聚餐" in s -> TaskType.MEAL
            "出行" in s || "旅行" in s || "车" in s -> TaskType.TRIP
            "运动" in s || "健身" in s || "跑步" in s -> TaskType.FITNESS
            else -> TaskType.TASK
        }
    }

    private fun newMcpId(): String = "mcp_" + UUID.randomUUID().toString().replace("-", "").take(12)
}
