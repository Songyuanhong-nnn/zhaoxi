package com.zhaoxi.app.ai

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Agnes AI 免费模型标题润色（OpenAI 兼容 Chat Completions）。
 * 官方文档确认：Base URL 国内 https://api.agnes-ai.cn/v1、国际 https://apihub.agnes-ai.com/v1；
 * 免费体验模型 agnes-3.0-flash、agnes-2.5-flash；Authorization: Bearer <API Key>。
 * 密钥只保存在本机私有 SharedPreferences，不硬编码、不写日志、不进日程备份导出。
 */
object AgnesPolisher {
    const val CN_BASE = "https://api.agnes-ai.cn/v1"
    const val INTL_BASE = "https://apihub.agnes-ai.com/v1"
    const val DEFAULT_MODEL = "agnes-3.0-flash"
    const val ALT_MODEL = "agnes-2.5-flash"
    const val KEY_CONSOLE_CN = "https://platform.agnes-ai.cn/"
    private const val PREFS = "zhaoxi_agnes_prefs"

    class AgnesException(val code: Int, msg: String) : Exception(msg)

    data class Config(val key: String, val model: String, val baseUrl: String, val autoPolish: Boolean)

    fun config(ctx: Context): Config {
        val p = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return Config(
            key = p.getString("key", "").orEmpty().trim(),
            model = p.getString("model", DEFAULT_MODEL).orEmpty().ifBlank { DEFAULT_MODEL },
            baseUrl = p.getString("base", CN_BASE).orEmpty().ifBlank { CN_BASE },
            autoPolish = p.getBoolean("auto", true)
        )
    }

    fun saveConfig(ctx: Context, key: String, model: String, baseUrl: String, autoPolish: Boolean) {
        val cleanBase = baseUrl.trim().trimEnd('/').let { if (it.endsWith("/chat/completions")) it.removeSuffix("/chat/completions") else it }
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("key", key.trim())
            .putString("model", model.trim().ifBlank { DEFAULT_MODEL })
            .putString("base", cleanBase)
            .putBoolean("auto", autoPolish)
            .apply()
    }

    fun buildRequestBody(model: String, titles: List<String>): String {
        val sb = StringBuilder()
        titles.forEachIndexed { i, t -> sb.append(i).append(". ").append(t.take(60).replace("\n", " ")).append('\n') }
        return JSONObject().apply {
            put("model", model)
            put("temperature", 0.2)
            put("max_tokens", 600)
            put("stream", false)
            put("messages", JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "system")
                    put("content", "你是日程标题编辑。把每条口语化事项改写成简短的中文名词短语（一般 2 到 10 个字，如：论文投稿、实验室组会、高数作业、实验报告、苏州旅行），保留必要的科目、对象或专名限定，不要丢主语对象，不要解释。只输出 JSON 数组，格式严格为 [{\"i\":0,\"t\":\"标题\"}]。")
                })
                put(JSONObject().apply { put("role", "user"); put("content", sb.toString().trim()) })
            })
        }.toString()
    }

    /** 纯函数：从 OpenAI 兼容响应中解析 [{i, t}] 标题映射；容错剥离代码块围栏。 */
    fun parseResponseTitles(body: String): Map<Int, String> {
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return emptyMap()
        val choices = root.optJSONArray("choices") ?: return emptyMap()
        val content = choices.optJSONObject(0)?.optJSONObject("message")?.optString("content").orEmpty()
        val start = content.indexOf('[')
        val end = content.lastIndexOf(']')
        if (start < 0 || end <= start) return emptyMap()
        val arr = runCatching { JSONArray(content.substring(start, end + 1)) }.getOrNull() ?: return emptyMap()
        val out = HashMap<Int, String>()
        for (k in 0 until arr.length()) {
            val o = arr.optJSONObject(k) ?: continue
            val i = o.optInt("i", -1)
            val t = o.optString("t", "").trim().trim('"', '「', '」', '，', '。').take(24)
            if (i >= 0 && t.length in 1..24) out[i] = t
        }
        return out
    }

    private fun postOnce(baseUrl: String, apiKey: String, bodyJson: String): String {
        val conn = (URL(baseUrl.trimEnd('/') + "/chat/completions").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 8_000
            readTimeout = 16_000
            setRequestProperty("Authorization", "Bearer " + apiKey.trim())
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Accept", "application/json")
        }
        try {
            conn.outputStream.use { it.write(bodyJson.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val text = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                val msg = when (code) {
                    401, 403 -> "Agnes Key 无效或未填对（401）：请到 platform.agnes-ai.cn 重新复制 sk- 开头的 Key"
                    402 -> "Agnes 免费额度/体验资格校验未通过（402），可稍后再试或换 agnes-2.5-flash"
                    429 -> "Agnes 免费模型当前调用较忙（429 限流），已先用本地标题精简"
                    400, 404 -> "Agnes 模型参数或模型名不可用（HTTP $code）"
                    else -> "Agnes 服务暂时不可用（HTTP $code）"
                }
                throw AgnesException(code, msg)
            }
            return text
        } finally { conn.disconnect() }
    }

    /** 批量润色一组标题，返回 index -> 新标题；默认模型失败时若像模型不支持，自动尝试 agnes-2.5-flash 一次。 */
    suspend fun polishTitles(
        titles: List<String>,
        apiKey: String,
        baseUrl: String = CN_BASE,
        model: String = DEFAULT_MODEL
    ): Result<Map<Int, String>> = withContext(Dispatchers.IO) {
        runCatching {
            val key = apiKey.trim().removePrefix("Bearer ").trim()
            require(key.length >= 12) { "请填入 Agnes 免费 API Key（sk- 开头）" }
            if (titles.isEmpty()) return@runCatching emptyMap()
            try {
                val resp = postOnce(baseUrl, key, buildRequestBody(model, titles))
                parseResponseTitles(resp)
            } catch (e: AgnesException) {
                if (model != ALT_MODEL && e.code in listOf(400, 404)) {
                    val resp = postOnce(baseUrl, key, buildRequestBody(ALT_MODEL, titles))
                    parseResponseTitles(resp)
                } else throw e
            }
        }
    }
}
