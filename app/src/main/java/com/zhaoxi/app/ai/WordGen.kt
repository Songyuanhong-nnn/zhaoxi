package com.zhaoxi.app.ai

import com.zhaoxi.app.data.WordCard
import org.json.JSONArray

/**
 * 英语背诵 · AI 关卡生成：用户给一个主题（如「酶学」「考研核心词」），
 * 让用户自己配置的模型输出 JSON 数组，直接变成一套默写词卡。
 */
object WordGen {

    private const val SYSTEM = """你是一名为中国大学生设计英语词汇关卡的老师。只输出 JSON 数组，不要解释，不要 Markdown 代码块。每个元素格式：
{"w":"英文单词或短语","ipa":"音标，可空","pos":"词性，如 n. / v. / adj. / phr.","cn":"中文释义"}
要求：1. 单词不重复、拼写正确；2. 中文释义简洁准确，贴合给定主题；3. 若主题是专业课，优先给该领域高频学术词。"""

    suspend fun generate(config: AiConfig, topic: String, count: Int): Result<List<WordCard>> =
        AiClient.completeText(
            config = config,
            systemPrompt = SYSTEM,
            userPrompt = "主题：${topic.trim()}。请生成 $count 个词，按 JSON 数组返回。",
            maxTokens = 1800
        ).mapCatching { raw -> parse(raw, "AI · ${topic.trim().take(10)}") }

    internal fun parse(raw: String, deck: String): List<WordCard> {
        val a = raw.indexOf('[')
        val b = raw.lastIndexOf(']')
        require(a >= 0 && b > a) { "模型没有返回 JSON 数组" }
        val arr = JSONArray(raw.substring(a, b + 1))
        val out = mutableListOf<WordCard>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val w = o.optString("w", "").trim().ifBlank { o.optString("word", "").trim() }
            val cn = o.optString("cn", "").trim().ifBlank { o.optString("meaning", "").trim() }
            if (w.isNotBlank() && cn.isNotBlank()) {
                out.add(WordCard(u = 0, deck = deck, w = w, ipa = o.optString("ipa", "").trim(), pos = o.optString("pos", "").trim(), cn = cn))
            }
        }
        require(out.isNotEmpty()) { "模型没有返回可用词条" }
        return out
    }
}
