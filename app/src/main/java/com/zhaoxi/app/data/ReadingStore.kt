package com.zhaoxi.app.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.zhaoxi.app.state.ZhaoxiState
import java.time.LocalDate

/** v2.7.2 每日英语：内置短文数据 + 点词查词典（与网页端 news_seed.js 同源）。 */
data class NewsPara(val en: String, val zh: String)
data class NewsWord(val w: String, val ipa: String = "", val pos: String = "", val cn: String = "", val base: String = "", val miss: Boolean = false)
data class NewsArticle(
    val id: String,
    val level: String,
    val minutes: Int,
    val title: String,
    val titleZh: String,
    val paras: List<NewsPara>,
    val vocab: List<NewsWord>
)
data class NewsPiece(val text: String, val word: Boolean)

object NewsStore {
    private var cached: List<NewsArticle>? = null
    private var cachedSource: String = ""
    private var dict: Map<String, NewsWord>? = null
    private val wordRe = Regex("[A-Za-z]+(?:['’\\-][A-Za-z]+)*")

    fun source(ctx: Context): String { load(ctx); return cachedSource }

    fun articles(ctx: Context): List<NewsArticle> { load(ctx); return cached ?: emptyList() }

    fun todayIndex(ctx: Context): Int {
        val n = articles(ctx).size
        if (n == 0) return 0
        return ((LocalDate.now().toEpochDay() % n + n) % n).toInt()
    }

    fun today(ctx: Context): NewsArticle? = articles(ctx).getOrNull(todayIndex(ctx))

    fun normalize(raw: String): String = raw.lowercase().replace(Regex("[^a-z]"), "")

    /** 把一段英文拆成「可点的单词」与「普通文本」片段，供 ClickableText 渲染。 */
    fun pieces(en: String): List<NewsPiece> {
        val out = ArrayList<NewsPiece>()
        var last = 0
        for (m in wordRe.findAll(en)) {
            if (m.range.first > last) out.add(NewsPiece(en.substring(last, m.range.first), false))
            out.add(NewsPiece(m.value, true))
            last = m.range.last + 1
        }
        if (last < en.length) out.add(NewsPiece(en.substring(last), false))
        return out
    }

    fun lookup(ctx: Context, raw: String, art: NewsArticle?): NewsWord {
        val key = normalize(raw)
        if (key.isEmpty()) return NewsWord(raw, miss = true)
        art?.vocab?.firstOrNull { normalize(it.w) == key }?.let { return it }
        val map = dictMap(ctx)
        val tries = ArrayList<String>()
        tries.add(key)
        if (key.endsWith("'s")) tries.add(key.dropLast(2))
        if (key.endsWith("ies")) tries.add(key.dropLast(3) + "y")
        if (key.endsWith("es")) tries.add(key.dropLast(2))
        if (key.endsWith("s")) tries.add(key.dropLast(1))
        if (key.endsWith("ed")) { tries.add(key.dropLast(2)); tries.add(key.dropLast(1)) }
        if (key.endsWith("ing")) { tries.add(key.dropLast(3)); tries.add(key.dropLast(3) + "e") }
        if (key.endsWith("ly")) tries.add(key.dropLast(2))
        if (key.endsWith("er")) tries.add(key.dropLast(2))
        if (key.endsWith("est")) tries.add(key.dropLast(3))
        for (t in tries) {
            if (t.isNotEmpty() && map.containsKey(t)) {
                val v = map.getValue(t)
                return v.copy(base = if (t != key) t else "")
            }
        }
        return NewsWord(raw, miss = true)
    }

    private fun load(ctx: Context) {
        if (cached != null) return
        val list = ArrayList<NewsArticle>()
        runCatching {
            val text = ctx.assets.open("news_seed.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
            val root = org.json.JSONObject(text)
            cachedSource = root.optString("source", "")
            val arr = root.optJSONArray("articles") ?: org.json.JSONArray()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val paras = ArrayList<NewsPara>()
                val pa = o.optJSONArray("paras") ?: org.json.JSONArray()
                for (j in 0 until pa.length()) {
                    val p = pa.getJSONArray(j)
                    paras.add(NewsPara(p.optString(0, ""), p.optString(1, "")))
                }
                val vocab = ArrayList<NewsWord>()
                val va = o.optJSONArray("vocab") ?: org.json.JSONArray()
                for (j in 0 until va.length()) {
                    val v = va.getJSONArray(j)
                    vocab.add(NewsWord(v.optString(0, ""), v.optString(1, ""), v.optString(2, ""), v.optString(3, "")))
                }
                list.add(
                    NewsArticle(
                        id = o.optString("id", "a$i"),
                        level = o.optString("level", "CET-4"),
                        minutes = o.optInt("minutes", 3),
                        title = o.optString("title", ""),
                        titleZh = o.optString("titleZh", ""),
                        paras = paras,
                        vocab = vocab
                    )
                )
            }
        }
        if (list.isNotEmpty()) cached = list
    }

    private fun dictMap(ctx: Context): Map<String, NewsWord> {
        dict?.let { return it }
        val m = HashMap<String, NewsWord>(8192)
        runCatching {
            val text = ctx.assets.open("vocab_seed.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
            val arr = org.json.JSONArray(text)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val w = o.optString("w", "")
                if (w.isNotBlank()) m[w.lowercase()] = NewsWord(w, o.optString("ipa", ""), o.optString("pos", ""), o.optString("cn", ""))
            }
        }
        dict = m
        return m
    }
}

/**
 * v2.7.2 每日英语阅读记录（共享 Preferences「zhaoxi_reading」）：
 * 读完并点词查义自动打卡 +5（每日 1 次）；复习一轮自动 +2（每日 3 次）；答对单词 +1（每日 20 次）。
 * 不再暴露任何「手动打卡」入口。version 用于让界面在自动打卡后自动重组。
 */
object ReadingStore {
    private const val PREFS = "zhaoxi_reading"
    var version by mutableIntStateOf(0)
        private set

    data class Day(val news: Boolean, val reviews: Int, val words: Int)

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun day(ctx: Context): Day {
        val p = prefs(ctx)
        val today = LocalDate.now().toString()
        if (p.getString("date", "") != today) {
            p.edit().putString("date", today).putInt("news", 0).putInt("reviews", 0).putInt("words", 0).apply()
        }
        return Day(p.getInt("news", 0) > 0, p.getInt("reviews", 0), p.getInt("words", 0))
    }

    /** 读完并查过至少一个生词 → 自动打卡 +5；今天已打卡返回 false。 */
    fun autoNewsCheckin(ctx: Context, state: ZhaoxiState): Boolean {
        val d = day(ctx)
        if (d.news) return false
        prefs(ctx).edit().putInt("news", 1).apply()
        state.addTownCoins(5)
        version++
        return true
    }

    /** 完成一轮背词 → 自动复习打卡 +2（每日 3 次）。 */
    fun autoReviewCheckin(ctx: Context, state: ZhaoxiState): Boolean {
        val d = day(ctx)
        if (d.reviews >= 3) return false
        prefs(ctx).edit().putInt("reviews", d.reviews + 1).apply()
        state.addTownCoins(2)
        version++
        return true
    }

    /** 答对/掌握一个词 → +1 工分（每日上限 20）。 */
    fun awardWord(ctx: Context, state: ZhaoxiState) {
        val d = day(ctx)
        if (d.words >= 20) return
        prefs(ctx).edit().putInt("words", d.words + 1).apply()
        state.addTownCoins(1)
        version++
    }
}
