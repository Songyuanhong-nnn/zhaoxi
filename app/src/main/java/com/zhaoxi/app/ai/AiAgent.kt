package com.zhaoxi.app.ai

import android.content.Context
import com.zhaoxi.app.data.TaskItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.net.HttpURLConnection
import java.net.URL
import java.time.format.DateTimeFormatter

data class AiConfig(
    val baseUrl: String = "https://api.openai.com/v1",
    val apiKey: String = "",
    val model: String = "gpt-4o-mini"
) {
    val configured: Boolean get() = apiKey.isNotBlank() && baseUrl.isNotBlank() && model.isNotBlank()
}

object AiConfigStore {
    private const val PREFS = "zhaoxi_ai_prefs"
    private const val KEY_URL = "base_url"
    private const val KEY_API = "api_key"
    private const val KEY_MODEL = "model"

    fun load(context: Context): AiConfig {
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return AiConfig(
            baseUrl = p.getString(KEY_URL, null)?.takeIf { it.isNotBlank() } ?: "https://api.openai.com/v1",
            apiKey = p.getString(KEY_API, "") ?: "",
            model = p.getString(KEY_MODEL, null)?.takeIf { it.isNotBlank() } ?: "gpt-4o-mini"
        )
    }

    fun save(context: Context, config: AiConfig) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_URL, config.baseUrl.trim())
            .putString(KEY_API, config.apiKey.trim())
            .putString(KEY_MODEL, config.model.trim())
            .commit()
    }

    fun clear(context: Context) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().commit()
    }
}

enum class AiMode(val label: String, val hint: String, val systemPrompt: String) {
    BREAKDOWN(
        label = "详细拆解",
        hint = "把事项拆成可以立刻动手的步骤",
        systemPrompt = "你是「朝夕」App 的任务规划助手。请用简洁、具体、可执行的中文，把用户交给你的事项拆解为：1）一句话目标；2）3–6 个按顺序排列的行动步骤（每步尽量控制在 30 分钟内可开始）；3）建议的时间安排；4）两个容易踩的坑与对应提醒。不要空话和套话，使用短段落与编号列表。"
    ),
    TEACH(
        label = "作业教学",
        hint = "讲清概念与思路，再给出分步解法",
        systemPrompt = "你是耐心、严谨的一线学科助教。请用简洁中文帮助用户理解这项作业：1）先说明题目在考什么核心概念；2）给出解题思路与关键公式/方法；3）分步骤演示如何得到答案；4）最后给出 2 个自检问题，帮助用户确认真的学会了。如果题目信息不足，请先列出需要补充的条件，不要编造题目。"
    ),
    PLAN(
        label = "设计计划",
        hint = "从目标到阶段里程碑、每周行动与复盘",
        systemPrompt = "你是目标与时间管理教练。请根据用户的事项，用简洁中文设计一份可执行计划：1）清晰的目标与完成标准；2）拆成 3–5 个阶段里程碑，并估算每个阶段所需时间；3）每周或每次的具体行动清单；4）复盘节点与两个风险预案。输出务实、可衡量，避免空泛口号。"
    )
}

object AiClient {
    private val dateFmt = DateTimeFormatter.ofPattern("M月d日 HH:mm")

    fun isAllowedBaseUrl(url: String): Boolean {
        val u = url.trim().lowercase()
        return u.startsWith("https://") || u.startsWith("http://10.0.2.2") || u.startsWith("http://localhost") || u.startsWith("http://127.0.0.1")
    }

    fun endpoint(baseUrl: String): String {
        val b = baseUrl.trim().trimEnd('/')
        return if (b.endsWith("/chat/completions")) b else "$b/chat/completions"
    }

    fun buildUserPrompt(task: TaskItem, mode: AiMode): String {
        val sb = StringBuilder()
        sb.append("请处理下面这项事项：\n")
        sb.append("标题：").append(task.title).append("\n")
        sb.append("类型：").append(task.type.label).append("\n")
        sb.append("时间：").append(task.localDate().format(DateTimeFormatter.ofPattern("yyyy年M月d日"))).append(" ").append(task.timeLabel()).append("\n")
        task.objectName?.let { sb.append("对象：").append(it).append("\n") }
        if (task.note.isNotBlank()) sb.append("备注：").append(task.note).append("\n")
        if (task.rawSegment.isNotBlank()) sb.append("原始表达：").append(task.rawSegment).append("\n")
        sb.append("\n请按「").append(mode.label).append("」模式输出。")
        return sb.toString()
    }

    suspend fun test(config: AiConfig): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            chat(config, "你是连接测试助手。", "请只回复四个字：连接成功", maxTokens = 24)
        }
    }

    /** 通用文字补全：供英语关卡生成等场景复用。 */
    suspend fun completeText(
        config: AiConfig, systemPrompt: String, userPrompt: String, maxTokens: Int = 1200
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val cfg = config.copy(baseUrl = config.baseUrl.trim(), apiKey = config.apiKey.trim(), model = config.model.trim())
            require(cfg.configured) { "请先在「我的 → 设置 → AI 助手」配置模型" }
            chat(cfg, systemPrompt, userPrompt, maxTokens)
        }
    }

    suspend fun complete(config: AiConfig, task: TaskItem, mode: AiMode): Result<String> = withContext(Dispatchers.IO) {
        runCatching { chat(config, mode.systemPrompt, buildUserPrompt(task, mode), maxTokens = 1200) }
    }

    /**
     * 视觉识别：把图片（base64 JPEG）与提示词发给多模态模型。
     * 需要用户配置的模型支持 image_url 输入（如 gpt-4o / qwen-vl / glm-4v）。
     */
    suspend fun visionExtract(config: AiConfig, base64Jpeg: String, prompt: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val cfg = config.copy(
                    baseUrl = config.baseUrl.trim(), apiKey = config.apiKey.trim(), model = config.model.trim()
                )
                require(cfg.configured) { "请先填写 API Base URL、API Key 与模型名称" }
                require(isAllowedBaseUrl(cfg.baseUrl)) { "Base URL 需使用 https://" }
                val url = URL(endpoint(cfg.baseUrl))
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 20_000
                    readTimeout = 120_000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("Authorization", "Bearer ${cfg.apiKey}")
                }
                val body = JSONObject().apply {
                    put("model", cfg.model)
                    put("temperature", 0.1)
                    put("max_tokens", 800)
                    put("messages", JSONArray().apply {
                        put(JSONObject().apply {
                            put("role", "user")
                            put("content", JSONArray().apply {
                                put(JSONObject().apply { put("type", "text"); put("text", prompt) })
                                put(JSONObject().apply {
                                    put("type", "image_url")
                                    put("image_url", JSONObject().apply {
                                        put("url", "data:image/jpeg;base64,$base64Jpeg")
                                    })
                                })
                            })
                        })
                    })
                }
                try {
                    conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                    val code = conn.responseCode
                    val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                    val text = stream?.bufferedReader(Charsets.UTF_8)?.use(BufferedReader::readText).orEmpty()
                    if (code !in 200..299) {
                        val detail = runCatching {
                            JSONObject(text).optJSONObject("error")?.optString("message").orEmpty()
                        }.getOrDefault("").ifBlank { text.take(180) }
                        error("HTTP $code：$detail")
                    }
                    val content = JSONObject(text).optJSONArray("choices")?.optJSONObject(0)
                        ?.optJSONObject("message")?.optString("content").orEmpty().trim()
                    if (content.isBlank()) error("模型没有返回内容，可能不支持图片输入")
                    content
                } catch (e: java.net.SocketTimeoutException) {
                    error("识别超时，请检查网络")
                } catch (e: java.net.UnknownHostException) {
                    error("无法连接该 API 地址")
                } finally {
                    conn.disconnect()
                }
            }
        }

    private fun chat(config: AiConfig, systemPrompt: String, userPrompt: String, maxTokens: Int): String {
        val cfg = config.copy(baseUrl = config.baseUrl.trim(), apiKey = config.apiKey.trim(), model = config.model.trim())
        require(cfg.configured) { "请先填写 API Base URL、API Key 与模型名称" }
        require(isAllowedBaseUrl(cfg.baseUrl)) { "Base URL 需使用 https://；仅本机调试允许 http://localhost 或 http://10.0.2.2" }
        val url = URL(endpoint(cfg.baseUrl))
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20_000
            readTimeout = 90_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Authorization", "Bearer ${cfg.apiKey}")
        }
        val body = JSONObject().apply {
            put("model", cfg.model)
            put("temperature", 0.4)
            put("max_tokens", maxTokens)
            put("messages", JSONArray().apply {
                put(JSONObject().apply { put("role", "system"); put("content", systemPrompt) })
                put(JSONObject().apply { put("role", "user"); put("content", userPrompt) })
            })
        }
        try {
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use(BufferedReader::readText).orEmpty()
            if (code !in 200..299) {
                val detail = runCatching {
                    JSONObject(text).optJSONObject("error")?.optString("message").orEmpty()
                }.getOrDefault("").ifBlank { text.take(180) }
                error("HTTP $code：$detail")
            }
            val json = JSONObject(text)
            val content = json.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")?.optString("content").orEmpty().trim()
            if (content.isBlank()) error("接口返回成功，但没有可显示的内容")
            return content
        } catch (e: java.net.SocketTimeoutException) {
            error("请求超时，请检查网络或稍后再试")
        } catch (e: java.net.UnknownHostException) {
            error("无法连接该 API 地址，请检查 Base URL 与网络")
        } catch (e: javax.net.ssl.SSLException) {
            error("HTTPS 连接失败：${e.message ?: "证书或网络异常"}")
        } finally {
            conn.disconnect()
        }
    }
}

/** 让用户配置的模型把一段口语做「结构化拆解」，作为本地逻辑门的精修。 */
object AiDecompose {

    private val systemPrompt = """
你是「朝夕」的任务拆解引擎。用户会给你一段口语（可能来自语音转写，带有「嗯」「然后呢」「那个」等语气词），
请你把它拆成若干条独立的待办，每条只输出必要字段。规则：
1. 只输出 JSON 数组，不要解释，不要 Markdown 代码块。
2. 每条格式：{"title":"简短标题","type":"会议|考试|作业|任务","itemKind":"process|task","date":"YYYY-MM-DD","time":"HH:mm 或空","endTime":"HH:mm 或空","object":"对象或空","note":"补充说明或空"}
2.1 itemKind 规则：process=占据一段时间、到点自然结束的进程（旅游/旅行、出差、会议、考试、通勤、上班班次、明确写出几点到几点的行程），行程类一律 process 不用勾选；task=只有任务、作业、工作类需要做完手动勾选确认的事项（交作业、做报表、买东西、办手续）。
3. 标题去掉时间词、语气词、连接词，只留事情本身（如「把物理作业写完」→「做完物理作业」或「物理作业」）。
4. 纯陈述（如「后天放假」「明天没课」）不是待办，输出到 note 字段里给相邻条目，或者忽略。
5. 「为时两个小时」「持续 90 分钟」这类时长写成 endTime。
6. 日期必须结合今天换算：今天 / 明天 / 后天 / 大后天 / 大大后天、这周末（周六）、下周X、X 月 X 日等。
7. type 判定：会议=有明确开始时间的会面/考试/讲座/组会；作业=学习任务/作业/论文/考试复习；任务=生活杂事。
8. 无法确定的字段写空字符串，不要编造。
""".trimIndent()

    /**
     * 调模型拆解。失败时返回 failure，由界面提示；成功返回 TaskItem 列表。
     */
    suspend fun run(config: AiConfig, text: String, today: java.time.LocalDate): Result<List<TaskItem>> =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                val cfg = config.copy(baseUrl = config.baseUrl.trim(), apiKey = config.apiKey.trim(), model = config.model.trim())
                require(cfg.configured) { "请先在「我的 → AI 助手」配置模型" }
                val weekday = when (today.dayOfWeek.value) { 1 -> "周一"; 2 -> "周二"; 3 -> "周三"; 4 -> "周四"; 5 -> "周五"; 6 -> "周六"; else -> "周日" }
                val userPrompt = "今天是 $today（$weekday）。请拆解下面这段话：\n$text"
                val raw = callChat(cfg, systemPrompt, userPrompt, 1000)
                parseTasks(raw, today)
            }
        }

    private fun callChat(config: AiConfig, systemPrompt: String, userPrompt: String, maxTokens: Int): String {
        val url = java.net.URL(AiClient.endpoint(config.baseUrl))
        val conn = (url.openConnection() as java.net.HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20_000
            readTimeout = 90_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Authorization", "Bearer ${config.apiKey}")
        }
        val body = org.json.JSONObject().apply {
            put("model", config.model)
            put("temperature", 0.1)
            put("max_tokens", maxTokens)
            put("messages", org.json.JSONArray().apply {
                put(org.json.JSONObject().apply { put("role", "system"); put("content", systemPrompt) })
                put(org.json.JSONObject().apply { put("role", "user"); put("content", userPrompt) })
            })
        }
        try {
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) error("HTTP $code：${text.take(160)}")
            return org.json.JSONObject(text).optJSONArray("choices")?.optJSONObject(0)
                ?.optJSONObject("message")?.optString("content").orEmpty().trim()
        } finally {
            conn.disconnect()
        }
    }

    /** 解析模型返回的 JSON（容忍 ```json 包裹、前后多余文字）。 */
    internal fun parseTasks(raw: String, today: java.time.LocalDate): List<TaskItem> {
        val a = raw.indexOf('[')
        val b = raw.lastIndexOf(']')
        require(a >= 0 && b > a) { "模型没有返回 JSON 数组" }
        val arr = org.json.JSONArray(raw.substring(a, b + 1))
        val out = mutableListOf<TaskItem>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val title = o.optString("title", "").trim()
            if (title.isBlank()) continue
            val type = when (o.optString("type", "")) {
                "会议" -> com.zhaoxi.app.data.TaskType.MEETING
                "考试" -> com.zhaoxi.app.data.TaskType.EXAM
                "作业" -> com.zhaoxi.app.data.TaskType.HOMEWORK
                else -> com.zhaoxi.app.data.TaskType.TASK
            }
            val date = o.optString("date", "").trim().ifBlank { today.toString() }
            val safeDate = runCatching { java.time.LocalDate.parse(date) }.getOrNull() ?: today
            val t = o.optString("time", "").trim().takeIf { it.matches(Regex("\\d{1,2}:\\d{2}")) }
            val e = com.zhaoxi.app.data.ProcessSchedule.normalizeHm(o.optString("endTime", ""))
            val kindRaw = o.optString("itemKind", "").trim().lowercase()
            val note0 = o.optString("note", "")
            val kd = when {
                com.zhaoxi.app.data.ProcessSchedule.isForcedProcess(type, title + " " + note0) -> com.zhaoxi.app.data.ProcessSchedule.KIND_PROCESS
                kindRaw == "process" -> com.zhaoxi.app.data.ProcessSchedule.KIND_PROCESS
                kindRaw == "task" -> com.zhaoxi.app.data.ProcessSchedule.KIND_TASK
                else -> com.zhaoxi.app.data.ProcessSchedule.classifyKind(type, t, e, e != null, o.optBoolean("isDeadline", false), title + " " + note0)
            }
            var note = o.optString("note", "").trim()
            if (t != null && e != null) {
                note = if (note.isBlank()) "时段 $t–$e" else "$note；时段 $t–$e"
            }
            out.add(
                TaskItem(
                    id = com.zhaoxi.app.data.TaskStore.newId(),
                    title = title,
                    type = type,
                    date = safeDate.toString(),
                    time = t,
                    isDeadline = if (kd == com.zhaoxi.app.data.ProcessSchedule.KIND_PROCESS) false else o.optBoolean("isDeadline", false),
                    itemKind = kd,
                    endTime = e,
                    objectName = o.optString("object", "").trim().ifBlank { null },
                    raw = raw,
                    rawSegment = title,
                    confidence = 90,
                    remindMinutes = when (type) {
                        com.zhaoxi.app.data.TaskType.MEETING -> 30
                        com.zhaoxi.app.data.TaskType.HOMEWORK -> 60
                        com.zhaoxi.app.data.TaskType.EXAM -> 60
                        com.zhaoxi.app.data.TaskType.TASK -> 30
                        else -> 30
                    },
                    note = note,
                    source = "ai",
                    explicitDate = true
                )
            )
        }
        return out
    }
}
