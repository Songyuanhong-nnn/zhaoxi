package com.zhaoxi.app.data

import android.content.Context
import androidx.compose.runtime.mutableIntStateOf

/** 主页架构模块目录（基础信息 + 小工具卡片，全部支持在设置中开关与排序）。 */
object HomeLayout {
    const val WEATHER = "weather"           // 日期与天气预报卡
    const val WEEK = "week"                 // 周一至周天周历条
    const val CHECKIN = "checkin"           // 日历下面的签到与今日进度
    const val AGENDA = "agenda"             // 今日安排 + 任务一览列表
    const val LIFE_ENGLISH = "lifeEnglish"  // 生活与英语三合一折叠
    const val DAILY_FEED = "dailyFeed"      // 每日推荐
    const val TOOLS_QUICK = "toolsQuick"    // 小工具快捷宫格
    const val COURSES_CARD = "coursesCard"  // 今日课程与考试卡
    const val HABITS_CARD = "habitsCard"    // 习惯打卡摘要卡
    const val ENGLISH_CARD = "englishCard"  // 英语阅读打卡卡
    const val TOWN_CARD = "townCard"        // 小镇与专注快捷卡
    const val CLUE_CARD = "clueCard"        // 行程线索扫描卡
    const val WIDGET_CARD = "widgetCard"    // 桌面组件入口卡

    data class Spec(val key: String, val zh: String, val en: String, val isTool: Boolean, val descZh: String)

    val SPECS: List<Spec> = listOf(
        Spec(WEATHER, "日期与天气", "Weather", false, "实时温度、穿搭建议与今日目标进度"),
        Spec(WEEK, "周历（周一至周天）", "Week strip", false, "横向一周日期切换与任务圆点"),
        Spec(CHECKIN, "签到与今日进度（日历下）", "Check-in", false, "放在周历条正下方的签到按钮与进度条"),
        Spec(AGENDA, "今日安排与任务列表", "Agenda", false, "今日安排标题、可勾选任务一览与最近安排"),
        Spec(LIFE_ENGLISH, "生活与英语", "Life & English", false, "每日英语、今晚吃什么、健康折叠卡"),
        Spec(DAILY_FEED, "每日推荐", "Daily feed", false, "按个人档案推荐的新闻与实用知识"),
        Spec(TOOLS_QUICK, "小工具宫格", "Tools grid", true, "行程扫描、课表、习惯、组件、日程本（日历内）、复盘直达"),
        Spec(COURSES_CARD, "今日课程与考试", "Today's classes", true, "今天正在上的课与近期考试一览"),
        Spec(HABITS_CARD, "习惯打卡摘要", "Habits summary", true, "今日习惯完成数与一键去打卡"),
        Spec(ENGLISH_CARD, "英语阅读频次卡", "Reading count", true, "按自己的频率手动记录今日阅读次数"),
        Spec(TOWN_CARD, "小镇与专注快捷", "Town & Focus", true, "一键进入小镇、专注计时与白噪音"),
        Spec(CLUE_CARD, "行程线索扫描", "Trip clue scan", true, "扫描重要邮件/短信通知，确认后加入行程"),
        Spec(WIDGET_CARD, "桌面组件快捷", "Widgets shortcut", true, "每日任务一览等桌面组件预览与添加")
    )

    private val VALID = SPECS.map { it.key }.toSet()
    private val DEFAULT_ORDER = listOf(WEATHER, WEEK, CHECKIN, AGENDA, LIFE_ENGLISH, DAILY_FEED)

    fun defaultOrder(): List<String> = DEFAULT_ORDER

    fun encode(keys: List<String>): String = keys.distinct().filter { it in VALID }.joinToString(",")

    /** 解析偏好串；null（从未设置过）返回默认架构，空串返回空列表（用户主动全隐藏时尊重用户）。 */
    fun parseOrder(raw: String?): List<String> {
        if (raw == null) return DEFAULT_ORDER
        if (raw.isBlank()) return emptyList()
        return raw.split(',').map { it.trim() }.filter { it in VALID }.distinct()
    }

    fun move(list: List<String>, key: String, delta: Int): List<String> {
        val i = list.indexOf(key)
        val j = i + delta
        if (i < 0 || j < 0 || j >= list.size) return list
        val next = ArrayList(list)
        val tmp = next[i]; next[i] = next[j]; next[j] = tmp
        return next
    }

    /** 开关模块；开启新模块时插到合适位置（默认追加到末尾或跟在关联基础模块后）。 */
    fun setEnabled(list: List<String>, key: String, enabled: Boolean): List<String> {
        if (key !in VALID) return list
        if (!enabled) return list.filter { it != key }
        if (key in list) return list
        if (key == CHECKIN && key !in list) {
            val wi = list.indexOf(WEEK)
            if (wi >= 0) {
                val n = ArrayList(list); n.add(wi + 1, key); return n
            }
        }
        return list + key
    }
}

object HomeLayoutStore {
    private const val PREFS = "zhaoxi_home_layout"
    private const val KEY_ORDER = "order_csv"

    val version = mutableIntStateOf(0)

    fun enabled(ctx: Context): List<String> =
        HomeLayout.parseOrder(ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_ORDER, null))

    fun save(ctx: Context, keys: List<String>) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_ORDER, HomeLayout.encode(keys)).apply()
        version.intValue++
    }

    fun reset(ctx: Context) = save(ctx, HomeLayout.defaultOrder())
}
