package com.zhaoxi.app.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/**
 * 节日体验统一目录（纯 Kotlin，JVM 可单测）：
 * - 为有特色的节日（圣诞节、新年/元旦、春节、重阳节等）定义：专属 Emoji、习俗短句、小镇里的特色物品 Items 清单与实体坐标；
 * - 提供内置公共/传统节日的「准确公历日期」（不依赖手机是否订阅节假日日历，且修正腊月节日跨公历年的偏移）；
 * - 给正式日程 TaskItem 提供节日 Emoji 图标与一眼可辨的节日徽标，实现现实与手机里都能感受到节日、更快更清楚识别。
 */
data class HolidayFeatureDef(
    val key: String,
    val name: String,
    val emoji: String,
    val tip: String,
    val items: List<String>,
    val theme: TownTheme? = null
)

data class BuiltinHoliday(
    val def: HolidayFeatureDef,
    val date: LocalDate
)

/** 小镇节日物件导览里的一个可定位物品/实体。 */
data class FestivalTownItem(
    val emoji: String,
    val label: String,
    val x: Float,
    val y: Float,
    val note: String
)

object HolidayExperience {
    val FEATURES: List<HolidayFeatureDef> = listOf(
        HolidayFeatureDef("christmas", "圣诞节", "🎄", "装饰圣诞树、交换礼物", listOf("圣诞树", "树下礼物盒", "雪人实体", "圣诞雪橇", "圣诞彩灯"), TownTheme.CHRISTMAS),
        HolidayFeatureDef("new_year", "元旦", "🎆", "新年平安", listOf("小福字"), TownTheme.NEW_YEAR),
        HolidayFeatureDef("spring_festival", "春节", "🏮", "贴春联、吃年夜饭、拜年", listOf("红灯笼阵", "春联福字", "舞狮头彩台", "年货礼盒"), TownTheme.LUNAR_NEW_YEAR),
        HolidayFeatureDef("new_year_eve", "除夕", "🧧", "团圆守岁、年夜饭", listOf("春联福字", "团圆饭桌", "红灯笼")),
        HolidayFeatureDef("lantern", "元宵节", "🏮", "赏花灯、猜灯谜、吃元宵", listOf("宫灯串架", "汤圆花灯"), TownTheme.LANTERN),
        HolidayFeatureDef("valentine", "情人节", "💝", "玫瑰心意、浪漫约会", listOf("玫瑰拱门", "爱心气球", "花礼篮"), TownTheme.VALENTINE),
        HolidayFeatureDef("qingming", "清明节", "🌿", "踏青扫墓、青团柳枝", listOf("青团竹屉", "柳枝春盘"), TownTheme.QINGMING),
        HolidayFeatureDef("labor_day", "劳动节", "🌷", "致敬劳动、踏青出游", listOf("鲜花礼篮", "节日旗阵"), TownTheme.LABOR_DAY),
        HolidayFeatureDef("children_day", "儿童节", "🎈", "童心游园、风车气球", listOf("彩色风车", "气球花环"), TownTheme.CHILDRENS_DAY),
        HolidayFeatureDef("dragon_boat", "端午节", "🐉", "赛龙舟、吃粽子、挂艾草", listOf("粽子艾草摊", "龙舟水景", "艾草香囊"), TownTheme.DRAGON_BOAT),
        HolidayFeatureDef("qixi", "七夕", "🎋", "乞巧祈愿、鹊桥花灯", listOf("鹊桥花灯", "祈愿笺树"), TownTheme.QIXI),
        HolidayFeatureDef("mid_autumn", "中秋节", "🥮", "赏月团圆、月饼玉兔", listOf("月饼蒸笼", "玉兔摆件", "桂花灯串"), TownTheme.MID_AUTUMN),
        HolidayFeatureDef("national_day", "国庆节", "🎊", "家国同庆、红旗花坛", listOf("红旗花坛", "金色礼花"), TownTheme.NATIONAL_DAY),
        HolidayFeatureDef("double_ninth", "重阳节", "🌼", "登高赏菊、插茱萸敬老", listOf("菊花盆栽", "茱萸枝", "菊花酒坛", "重阳糕碟", "登高旗"), TownTheme.DOUBLE_NINTH),
        HolidayFeatureDef("halloween", "万圣节", "🎃", "南瓜灯、变装讨糖", listOf("南瓜灯阵", "糖果篮", "蝙蝠南瓜车"), TownTheme.HALLOWEEN),
        HolidayFeatureDef("thanksgiving", "感恩节", "🦃", "感恩相聚、丰收花环", listOf("丰收花环", "感恩长桌"), TownTheme.THANKSGIVING),
        HolidayFeatureDef("mothers_day", "母亲节", "💐", "康乃馨与感恩陪伴", listOf("康乃馨花墙", "鲜花礼盒"), TownTheme.MOTHERS_DAY),
        HolidayFeatureDef("fathers_day", "父亲节", "👔", "蓝金丝带与平安祝愿", listOf("蓝金礼物盒", "丝带花束"), TownTheme.FATHERS_DAY),
        HolidayFeatureDef("laba", "腊八节", "🥣", "喝腊八粥、迎年味", listOf("腊八粥锅", "腊八蒜坛"), TownTheme.LABA),
        HolidayFeatureDef("winter_solstice", "冬至", "🥟", "吃饺子汤圆、数九消寒", listOf("饺子汤圆桌", "暖冬汤锅"), TownTheme.WINTER_SOLSTICE),
        HolidayFeatureDef("xiaonian", "小年", "🧨", "掸尘扫房、吃灶糖", listOf("灯笼糖瓜架", "年货篮"), TownTheme.XIAONIAN),
        HolidayFeatureDef("teachers_day", "教师节", "📚", "尊师重教、献花寄语", listOf("书卷花束", "感恩贺卡摊"), TownTheme.TEACHERS_DAY)
    )

    private val BY_KEY: Map<String, HolidayFeatureDef> = FEATURES.associateBy { it.key }

    private val TITLE_RULES: List<Pair<HolidayFeatureDef, Regex>> = listOf(
        BY_KEY.getValue("christmas") to Regex("圣诞节|圣诞|Christmas", RegexOption.IGNORE_CASE),
        BY_KEY.getValue("new_year_eve") to Regex("除夕|年夜"),
        BY_KEY.getValue("spring_festival") to Regex("春节|农历新年|新春佳节"),
        BY_KEY.getValue("new_year") to Regex("元旦|新年|跨年|New Year", RegexOption.IGNORE_CASE),
        BY_KEY.getValue("lantern") to Regex("元宵"),
        BY_KEY.getValue("double_ninth") to Regex("重阳"),
        BY_KEY.getValue("dragon_boat") to Regex("端午"),
        BY_KEY.getValue("mid_autumn") to Regex("中秋"),
        BY_KEY.getValue("valentine") to Regex("情人节|Valentine", RegexOption.IGNORE_CASE),
        BY_KEY.getValue("qingming") to Regex("清明"),
        BY_KEY.getValue("labor_day") to Regex("劳动节|五一劳动|国际劳动"),
        BY_KEY.getValue("national_day") to Regex("国庆|祖国生日"),
        BY_KEY.getValue("halloween") to Regex("万圣|Halloween", RegexOption.IGNORE_CASE),
        BY_KEY.getValue("thanksgiving") to Regex("感恩|Thanksgiving", RegexOption.IGNORE_CASE),
        BY_KEY.getValue("qixi") to Regex("七夕|乞巧"),
        BY_KEY.getValue("children_day") to Regex("儿童节|六一"),
        BY_KEY.getValue("mothers_day") to Regex("母亲节"),
        BY_KEY.getValue("fathers_day") to Regex("父亲节"),
        BY_KEY.getValue("laba") to Regex("腊八"),
        BY_KEY.getValue("winter_solstice") to Regex("冬至"),
        BY_KEY.getValue("xiaonian") to Regex("小年"),
        BY_KEY.getValue("teachers_day") to Regex("教师节")
    )

    fun matchByTitle(title: String): HolidayFeatureDef? {
        val t = title.trim()
        if (t.isEmpty()) return null
        for ((def, re) in TITLE_RULES) {
            if (re.containsMatchIn(t)) return def
        }
        return null
    }

    fun matchByTheme(theme: TownTheme): HolidayFeatureDef? = FEATURES.firstOrNull { it.theme == theme }

    /** 给定公历年份的所有内置公共/传统节日（日期为准确节日当天，含腊月跨公历年修正），已缓存。 */
    private val yearCache = java.util.concurrent.ConcurrentHashMap<Int, List<BuiltinHoliday>>()

    fun builtinForYear(year: Int): List<BuiltinHoliday> = yearCache.getOrPut(year) {
        fun lunarInYear(m: Int, d: Int): LocalDate? {
            // 农历腊月常落在次年公历 1 月，正月落在 1–2 月；遍历上一与当农历年取落在公历 year 内的结果
            for (ly in listOf(year - 1, year)) {
                val dt = LunarCalendar.lunarToSolar(ly, m, d)
                if (dt != null && dt.year == year) return dt
            }
            return null
        }
        fun nthWeekday(month: Int, dow: DayOfWeek, nth: Int): LocalDate =
            LocalDate.of(year, month, 1).with(TemporalAdjusters.dayOfWeekInMonth(nth, dow))

        val spring = lunarInYear(1, 1)
        val out = ArrayList<BuiltinHoliday>()
        fun put(key: String, date: LocalDate?) {
            val def = BY_KEY[key] ?: return
            if (date != null) out.add(BuiltinHoliday(def, date))
        }
        put("new_year", LocalDate.of(year, 1, 1))
        put("spring_festival", spring)
        put("new_year_eve", spring?.minusDays(1))
        put("lantern", lunarInYear(1, 15))
        put("valentine", LocalDate.of(year, 2, 14))
        put("qingming", LunarCalendar.qingmingDate(year))
        put("labor_day", LocalDate.of(year, 5, 1))
        put("mothers_day", nthWeekday(5, DayOfWeek.SUNDAY, 2))
        put("children_day", LocalDate.of(year, 6, 1))
        put("dragon_boat", lunarInYear(5, 5))
        put("fathers_day", nthWeekday(6, DayOfWeek.SUNDAY, 3))
        put("qixi", lunarInYear(7, 7))
        put("mid_autumn", lunarInYear(8, 15))
        put("teachers_day", LocalDate.of(year, 9, 10))
        put("national_day", LocalDate.of(year, 10, 1))
        put("double_ninth", lunarInYear(9, 9))
        put("halloween", LocalDate.of(year, 10, 31))
        put("thanksgiving", nthWeekday(11, DayOfWeek.THURSDAY, 4))
        // 腊八、小年属于公历 year 春节之前的腊月（即上一农历年腊月，公历日期恒在 year 年 1–2 月）
        put("laba", LunarCalendar.lunarToSolar(year - 1, 12, 8)?.takeIf { it.year == year })
        put("winter_solstice", LunarCalendar.winterSolsticeDate(year))
        put("xiaonian", LunarCalendar.lunarToSolar(year - 1, 12, 23)?.takeIf { it.year == year })
        put("christmas", LocalDate.of(year, 12, 25))
        out.distinctBy { "${it.def.key}|${it.date}" }.sortedBy { it.date }
    }

    fun builtinOn(date: LocalDate): List<BuiltinHoliday> =
        (builtinForYear(date.year) + builtinForYear(date.year - 1)).filter { it.date == date }.distinctBy { it.def.key }

    /** 日程卡片的节日/生日 Emoji 图标：节日用专属 Emoji，生日用 🎂，非特殊事项返回 null。 */
    fun emojiForTask(task: TaskItem): String? {
        val title = task.title
        if (task.type == TaskType.ANNIVERSARY && title.contains("生日")) return "🎂"
        matchByTitle(title)?.let { return it.emoji }
        if (task.type == TaskType.ANNIVERSARY) return "💞"
        return null
    }

    /** 日程卡片下方的一眼识别短徽标（如「🎄 圣诞节 · 装饰圣诞树、交换礼物」「📅 手机日历同步」），非特殊来源返回 null。 */
    fun badgeForTask(task: TaskItem): String? {
        val title = task.title
        if (task.type == TaskType.ANNIVERSARY && title.contains("生日")) return "🎂 生日 · 生日快乐"
        matchByTitle(title)?.let { def -> return "${def.emoji} ${def.name} · ${def.tip}" }
        if (task.source == "festival") return "🎉 节日 · ${task.title.take(12)}"
        if (task.type == TaskType.ANNIVERSARY) return "💞 纪念日 · 值得记住的一天"
        if (task.source == "device_calendar" && DeviceCalendarPresenceRegistry.isVerifiedMirror(task.id)) return "📅 手机日历 · 已自动并入"
        return null
    }

    /** 小镇导览里可点去查看的物品实体坐标（与画布模型绘制坐标一致，避开主展台正中心碰撞点）。 */
    fun townItemsForTheme(theme: TownTheme): List<FestivalTownItem> {
        val def = matchByTheme(theme) ?: return emptyList()
        return townItemsForDef(def)
    }

    fun townItemsForDef(def: HolidayFeatureDef): List<FestivalTownItem> {
        return when (def.theme) {
            TownTheme.CHRISTMAS -> listOf(
                FestivalTownItem("🎄", "圣诞树", 412f, 204f, "挂满彩灯与树顶星，树下堆着礼盒"),
                FestivalTownItem("🎁", "树下礼物盒", 400f, 206f, "红蓝丝带礼盒，适合交换心意"),
                FestivalTownItem("⛄", "雪人实体", 444f, 204f, "戴黑礼帽红围巾的雪人立在圣诞树旁"),
                FestivalTownItem("🛷", "圣诞雪橇", 380f, 206f, "装满礼物袋的红色小雪橇")
            )
            TownTheme.NEW_YEAR, TownTheme.LUNAR_NEW_YEAR -> listOf(
                FestivalTownItem("🏮", "红灯笼架", 216f, 174f, "副展台上挂起的红灯笼与中国结"),
                FestivalTownItem("🧧", "福字斗方", 234f, 174f, "红底金字福牌，新年纳福"),
                FestivalTownItem("🦁", "舞狮头", 412f, 208f, "金红配色的舞狮彩头摆在主展台旁"),
                FestivalTownItem("🎆", "夜空烟花", 560f, 300f, "新年夜空绽放的礼花")
            )
            TownTheme.DOUBLE_NINTH -> listOf(
                FestivalTownItem("🌼", "菊花盆栽", 412f, 206f, "三盆金黄菊花与茱萸枝条"),
                FestivalTownItem("🏺", "菊花酒坛", 442f, 206f, "封口红布的酒坛，重阳共饮菊花酒"),
                FestivalTownItem("🍰", "重阳糕碟", 384f, 206f, "叠叠重阳糕，步步登高好意头"),
                FestivalTownItem("🚩", "登高小旗", 220f, 176f, "插在副展台的登高祈福小旗")
            )
            else -> {
                val base = def.items.take(3)
                listOf(
                    FestivalTownItem(def.emoji, "${def.name}主展台", 412f, 206f, base.joinToString("、")),
                    FestivalTownItem("🎁", "副展台花篮礼盒", 216f, 176f, "副展台上的主题礼盒与花盘")
                )
            }
        }
    }
}
