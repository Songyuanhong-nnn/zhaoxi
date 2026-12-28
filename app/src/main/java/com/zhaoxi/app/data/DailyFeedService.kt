package com.zhaoxi.app.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate

data class FeedItem(
    val title: String,
    val summary: String,
    val source: String,
    val url: String = "",
    val tagLabel: String = "资讯"
)

/**
 * v2.14：按档案（学段/专业/性别/兴趣方向）推荐的「每日新闻 + 实用知识」。
 * 数据源（实测免 Key 直连）：
 *  - 每天 60s 读懂世界：https://60s.viki.moe/v2/60s（data.news 中文每日新闻数组）
 *  - 知乎热榜：https://60s.viki.moe/v2/zhihu（data 数组 title/detail/link）
 * 防限流：同一来源 6 小时本地缓存 + 一次只拉一个接口 + 30 秒手动刷新冷却；离线兜底内置实用知识卡。
 */
object DailyFeedService {
    private const val PREFS = "zhaoxi_daily_feed"
    private const val TTL_MS = 6 * 60 * 60 * 1000L

    val INTEREST_TABS = listOf(
        "auto" to "按档案",
        "news" to "今日要闻",
        "tech" to "科技数码",
        "finance" to "财经职场",
        "life" to "生活实用",
        "study" to "校园学习"
    )

    private val KEYWORDS = mapOf(
        "tech" to listOf("AI", "人工智能", "模型", "芯片", "手机", "软件", "代码", "开源", "数码", "机器人", "编程", "互联网", "华为", "苹果", "英伟达", "电动车"),
        "finance" to listOf("经济", "市场", "消费", "基金", "股", "房", "就业", "工资", "企业", "公司", "金融", "裁员", "薪资", "商业", "成本"),
        "life" to listOf("健康", "睡眠", "饮食", "运动", "天气", "出行", "旅游", "交通", "生活", "医保", "假期", "安全", "食品", "消费"),
        "study" to listOf("大学", "考试", "教育", "考研", "学习", "毕业", "论文", "招生", "专业", "校园", "技能", "阅读", "英语")
    )

    private val OFFLINE_KNOWLEDGE = listOf(
        Triple("番茄工作法的正确用法", "25 分钟专注不是铁律。刚进入状态如果被打断最可惜，可用 25+5 起步，心流来了再延到 45 分钟。", "方法"),
        Triple("DDL 为什么会让人焦虑", "大脑对模糊截止日期会不断后台占用注意力。把任务拆成「下一步只要 5 分钟就能动手」的动作会明显减压。", "心理"),
        Triple("记忆留存：间隔重复", "背完单词第 1 天、第 3 天、第 7 天各复习一次，比同一天连背三遍记得更牢，这就是艾宾浩斯间隔效应。", "学习"),
        Triple("久坐 45 分钟动一动", "每坐 45 分钟起身 2 分钟倒水、伸肩，可以促进下肢血液循环，比久坐后一次猛练更有效。", "健康"),
        Triple("散步对发散思维的帮助", " Stanford 相关研究提示：散步时人的创造性联想能力会提升。想不通的问题可以下楼走一圈再回来。", "方法"),
        Triple("学生证与图书馆权益", "学期内记得关注学校图书馆的数据库权限与暑期借阅规则，很多付费期刊与电子书用校园账号可免费下载。", "校园"),
        Triple("复利与记账的最小动作", "记账不必追求记满每一笔，先固定记「非日常大额」和「冲动消费」两类，两周就能看出钱主要漏在哪。", "理财"),
        Triple("如何向别人高效请教问题", "把「我不会」换成「我已经试了 A 和 B，卡在 C 这一步」，对方能立刻定位问题，你也更容易得到具体答案。", "沟通"),
        Triple("睡前屏幕亮度与入睡", "睡前半小时把屏幕调暗并关掉强光通知提醒，比单纯强迫自己早睡更容易让身体进入困意。", "睡眠"),
        Triple("面试/汇报的黄金结构", "先给结论（1 句话），再给 3 个支撑点，最后说需要的资源或下一步。听众在 30 秒内就能抓住重点。", "表达"),
        Triple("地铁/高铁换乘留余量", "节假日跨站换乘建议至少预留 20–30 分钟步行与安检余量，导航软件给的是理想步行时间。", "出行"),
        Triple("文件命名三件套", "「日期_项目_版本」命名（如 20261228_开题报告_v2），一周后也能一眼找到最终版，不再叫 final_真的最终版。", "效率")
    )

    fun interestKeyFor(profile: Profile, overrideKey: String): Pair<String, String> {
        if (overrideKey != "auto") {
            val label = INTEREST_TABS.firstOrNull { it.first == overrideKey }?.second ?: "今日要闻"
            return overrideKey to label
        }
        val hay = (profile.major + " " + profile.interests.joinToString(" ")).lowercase()
        return when {
            listOf("计算机", "软件", "编程", "人工智能", "ai", "数据", "电子", "通信", "互联网", "代码").any { hay.contains(it) } -> "tech" to "科技数码（按专业）"
            listOf("金融", "经济", "会计", "商科", "管理", "市场", "国贸", "工商").any { hay.contains(it) } -> "finance" to "财经职场（按专业）"
            listOf("英语", "外语", "文学", "教育", "汉语言", "新闻", "传播", "法学").any { hay.contains(it) } -> "study" to "校园学习（按专业）"
            listOf("数学", "物理", "化学", "生物", "医学", "机械", "材料", "电气", "土木", "理工", "工程").any { hay.contains(it) } -> "tech" to "科技前沿（按专业）"
            else -> {
                // 按学段做轻微偏好：大一偏校园/生活适应，高年级偏资讯与职场
                if (profile.stage in listOf("大一", "大二")) "life" to "校园与生活（按学段）" else "news" to "今日要闻"
            }
        }
    }

    /** 纯函数：对候选条目按兴趣关键词打分排序（同分保持原顺序稳定）。 */
    fun rankByKeywords(items: List<FeedItem>, key: String): List<FeedItem> {
        val kws = KEYWORDS[key].orEmpty()
        if (kws.isEmpty()) return items
        return items.mapIndexed { idx, it ->
            val text = it.title + " " + it.summary
            val score = kws.count { k -> text.contains(k, ignoreCase = true) } * 10 - idx.coerceAtMost(9) * 0.05
            (score to (idx to it))
        }.sortedByDescending { it.first }.map { it.second.second }
    }

    private fun httpGet(url: String): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 7_000; readTimeout = 10_000
            setRequestProperty("User-Agent", "Zhaoxi-Android-Feed/2.14")
            setRequestProperty("Accept", "application/json")
        }
        try {
            val code = conn.responseCode
            val text = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) throw IllegalStateException("HTTP $code")
            return text
        } finally { conn.disconnect() }
    }

    private fun parse60s(json: String): Pair<List<FeedItem>, String> {
        val d = JSONObject(json).optJSONObject("data") ?: return emptyList<FeedItem>() to ""
        val arr = d.optJSONArray("news") ?: return emptyList<FeedItem>() to ""
        val link = d.optString("link", "")
        val tip = d.optString("tip", "")
        val list = (0 until arr.length()).mapNotNull { i ->
            val s = arr.optString(i).trim()
            if (s.isBlank()) null else FeedItem(s, if (tip.isNotBlank() && i == 0) "每日提示：$tip" else "今日要闻 ${i + 1}", "每天 60s", link, "要闻")
        }
        return list to tip
    }

    private fun parseZhihu(json: String): List<FeedItem> {
        val arr = JSONObject(json).optJSONArray("data") ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val title = o.optString("title").trim()
            if (title.isBlank()) null else FeedItem(title, o.optString("detail").trim().take(120), "知乎热榜", o.optString("link", ""), o.optString("hot_value_desc", "热榜"))
        }
    }

    private fun fallbackKnowledge(): List<FeedItem> {
        val daySeed = (LocalDate.now().toEpochDay() % 1000).toInt()
        return OFFLINE_KNOWLEDGE.mapIndexed { idx, t ->
            val k = (idx + daySeed) % OFFLINE_KNOWLEDGE.size
            OFFLINE_KNOWLEDGE[k]
        }.take(6).map { (title, body, tag) -> FeedItem(title, body, "朝夕实用知识卡", "", tag) }
    }

    fun cached(ctx: Context): List<FeedItem> {
        val raw = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("cache_json", "").orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                FeedItem(o.optString("title"), o.optString("summary"), o.optString("source"), o.optString("url"), o.optString("tag"))
            }
        }.getOrDefault(emptyList())
    }

    private fun saveCache(ctx: Context, items: List<FeedItem>, sourceKey: String) {
        val arr = JSONArray()
        items.forEach { it ->
            arr.put(JSONObject().apply {
                put("title", it.title); put("summary", it.summary); put("source", it.source); put("url", it.url); put("tag", it.tagLabel)
            })
        }
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("cache_json", arr.toString())
            .putLong("cache_at", System.currentTimeMillis())
            .putString("cache_src", sourceKey)
            .apply()
    }

    suspend fun load(ctx: Context, profile: Profile, overrideKey: String, forceRefresh: Boolean = false): Pair<List<FeedItem>, String> =
        withContext(Dispatchers.IO) {
            val p = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val now = System.currentTimeMillis()
            val (key, label) = interestKeyFor(profile, overrideKey)
            // 非强制刷新：有未过期缓存直接返回（调用方再做关键词排序与换一批偏移）
            if (!forceRefresh && now - p.getLong("cache_at", 0L) < TTL_MS && p.getString("cache_key", "") == key) {
                val c = cached(ctx)
                if (c.isNotEmpty()) return@withContext rankByKeywords(c, key) to label
            }
            if (forceRefresh && now - p.getLong("last_fetch_attempt", 0L) < 30_000L) {
                val c = cached(ctx)
                if (c.isNotEmpty()) return@withContext rankByKeywords(c, key) to (label + " · 已用缓存") 
            }
            p.edit().putLong("last_fetch_attempt", now).apply()

            val result = runCatching {
                val items: List<FeedItem> = if (key == "news") {
                    parse60s(httpGet("https://60s.viki.moe/v2/60s")).first
                } else {
                    // 知乎热榜一次拉 30 条后按兴趣本地筛选，只打 1 个接口避免 60s 接口限流
                    parseZhihu(httpGet("https://60s.viki.moe/v2/zhihu"))
                }
                if (items.isEmpty()) throw IllegalStateException("接口返回空")
                val merged = rankByKeywords(items, key).take(14) + fallbackKnowledge().take(3)
                saveCache(ctx, merged, key)
                p.edit().putString("cache_key", key).apply()
                merged
            }.getOrElse {
                val c = cached(ctx)
                if (c.isNotEmpty()) rankByKeywords(c, key) else fallbackKnowledge()
            }
            rankByKeywords(result, key) to label
        }
}
