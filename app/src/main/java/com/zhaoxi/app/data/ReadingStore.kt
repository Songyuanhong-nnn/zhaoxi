package com.zhaoxi.app.data
import kotlinx.coroutines.withContext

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

    /** 官网每日英语新闻地址：与网页版共用同一份 news_seed.json，网站更新后 App 启动自动跟上。 */
    val SITE_NEWS_URL: String get() = com.zhaoxi.app.util.LinkResolver.open(com.zhaoxi.app.util.VaultTokens.D1)
    private const val NEWSPREFS = "zhaoxi_news"

    private fun parsePayload(text: String): List<NewsArticle>? {
        val list = ArrayList<NewsArticle>()
        runCatching {
            val body = text.trim().removePrefix("window.NEWS_SEED=").trim().trimEnd(';')
            val root = org.json.JSONObject(body)
            val src = root.optString("source", "")
            if (src.isNotBlank()) cachedSource = src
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
        return list.ifEmpty { null }
    }

    private fun load(ctx: Context) {
        if (cached != null) return
        val saved = runCatching { ctx.getSharedPreferences(NEWSPREFS, Context.MODE_PRIVATE).getString("remote_json", null) }.getOrNull()
        if (!saved.isNullOrBlank()) {
            parsePayload(saved)?.let { cached = it; return }
        }
        runCatching {
            val text = ctx.assets.open("news_seed.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
            parsePayload(text)?.let { cached = it }
        }
    }

    /** v2.11：从官网拉取最新短文并缓存到本机；成功返回 true。失败保留旧缓存 / 内置短文。 */
    suspend fun refreshFromSite(ctx: Context): Boolean = withContext(kotlinx.coroutines.Dispatchers.IO) {
        runCatching {
            val conn = (java.net.URL(SITE_NEWS_URL).openConnection() as java.net.HttpURLConnection).apply {
                connectTimeout = 7000; readTimeout = 8000
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "Zhaoxi/2.11")
            }
            val code = conn.responseCode
            val text = if (code in 200..299) conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() } else ""
            conn.disconnect()
            if (code !in 200..299 || text.length < 200) return@runCatching false
            val parsed = parsePayload(text) ?: return@runCatching false
            ctx.applicationContext.getSharedPreferences(NEWSPREFS, Context.MODE_PRIVATE).edit()
                .putString("remote_json", text).putLong("synced_at", System.currentTimeMillis()).apply()
            cached = parsed
            true
        }.getOrDefault(false)
    }

    fun syncedAt(ctx: Context): Long = runCatching { ctx.getSharedPreferences(NEWSPREFS, Context.MODE_PRIVATE).getLong("synced_at", 0L) }.getOrDefault(0L)

    /** v2.11：本地词库查不到时，联网查中文释义（MyMemory 免费接口，结果本机缓存）。 */
    suspend fun lookupOnline(ctx: Context, raw: String): NewsWord? = withContext(kotlinx.coroutines.Dispatchers.IO) {
        val word = raw.trim()
        if (!Regex("[A-Za-z][A-Za-z'’-]{1,30}").matches(word)) return@withContext null
        val key = normalize(word)
        val prefs = ctx.applicationContext.getSharedPreferences("zhaoxi_news_dict", Context.MODE_PRIVATE)
        runCatching { prefs.getString(key, null) }.getOrNull()?.let { return@withContext NewsWord(word, cn = it) }
        runCatching {
            val q = java.net.URLEncoder.encode(word.lowercase(), "UTF-8")
            val url = "https://api.mymemory.translated.net/get?q=$q&langpair=en|zh-CN"
            val conn = (java.net.URL(url).openConnection() as java.net.HttpURLConnection).apply {
                connectTimeout = 7000; readTimeout = 8000
                setRequestProperty("User-Agent", "Zhaoxi/2.11")
            }
            val code = conn.responseCode
            val text = if (code in 200..299) conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() } else ""
            conn.disconnect()
            if (code !in 200..299 || text.isBlank()) return@runCatching null
            val o = org.json.JSONObject(text)
            val tr = o.optJSONObject("responseData")?.optString("translatedText", "").orEmpty().trim()
            if (tr.isBlank() || tr.contains("MYMEMORY WARNING", true) || tr.length > 60) return@runCatching null
            val cn = tr.replace(Regex("<[^>]+>"), "")
            prefs.edit().putString(key, cn).apply()
            NewsWord(word, cn = "在线翻译：$cn")
        }.getOrNull()
    }

    private fun dictMap(ctx: Context): Map<String, NewsWord> {
        dict?.let { return it }
        val m = HashMap<String, NewsWord>(8192)
        for (asset in listOf("vocab_seed.json", "vocab_cet4.json", "vocab_cet6.json")) runCatching {
            val text = ctx.assets.open(asset).bufferedReader(Charsets.UTF_8).use { it.readText() }
            val arr = org.json.JSONArray(text)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val w = o.optString("w", "")
                if (w.isNotBlank() && !m.containsKey(w.lowercase())) m[w.lowercase()] = NewsWord(w, o.optString("ipa", ""), o.optString("pos", ""), o.optString("cn", ""))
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

    data class Day(val news: Boolean, val reviews: Int, val words: Int, val newsCount: Int = 0)

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun day(ctx: Context): Day {
        val p = prefs(ctx)
        val today = LocalDate.now().toString()
        if (p.getString("date", "") != today) {
            p.edit().putString("date", today).putInt("news", 0).putInt("reviews", 0).putInt("words", 0).putInt("news_count", 0).apply()
        }
        return Day(p.getInt("news", 0) > 0 || p.getInt("news_count", 0) > 0, p.getInt("reviews", 0), p.getInt("words", 0), p.getInt("news_count", 0))
    }

    /** 按用户自己的频率手动记录一次英语阅读：返回本次奖励工分（前 5 次每次 +3，之后仍可记录次数）。 */
    fun recordNewsSession(ctx: Context, state: ZhaoxiState): Int {
        val d = day(ctx)
        val nextCount = d.newsCount + 1
        val coins = if (nextCount <= 5) 3 else 0
        prefs(ctx).edit().putInt("news_count", nextCount).putInt("news", 1).apply()
        if (coins > 0) state.addTownCoins(coins)
        version++
        return coins
    }

    /**
     * 系统自动判定通过的阅读记录（v2.22.0）：同一日期同一篇文章只记录一次，切换文章再切回不会重复加次数。
     * 今日首次完成给 +5 工分，后续新完成的不同篇目每篇 +2（每日最多前 3 篇给奖励）；news_count 按真实完成篇数累计。
     */
    fun recordAutoJudgedSession(ctx: Context, state: ZhaoxiState, articleId: String): Pair<Boolean, Int> {
        val today = LocalDate.now().toString()
        val p = prefs(ctx)
        if (p.getString("auto_session_date", "") != today) {
            p.edit().putString("auto_session_date", today).putStringSet("auto_session_ids", emptySet()).apply()
        }
        val doneIds = HashSet(p.getStringSet("auto_session_ids", emptySet()) ?: emptySet())
        if (articleId in doneIds) return false to 0
        doneIds.add(articleId)
        val d = day(ctx)
        val firstToday = d.newsCount == 0
        val coins = when { firstToday -> 5; doneIds.size <= 3 -> 2; else -> 0 }
        val nextCount = d.newsCount + 1
        p.edit()
            .putStringSet("auto_session_ids", doneIds)
            .putInt("news", 1)
            .putInt("news_count", nextCount)
            .apply()
        if (coins > 0) state.addTownCoins(coins)
        version++
        return true to coins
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
