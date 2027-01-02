package com.zhaoxi.app.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import java.time.Instant
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit

/** 手机系统日历（含每年重复生日）的只读事件。 */
data class DeviceEvent(
    val date: String,
    val title: String,
    val time: String? = null,
    val allDay: Boolean = false,
    val birthday: Boolean = false,
    val calendarName: String = "",
    val personName: String = "",
    val endTime: String? = null,
    val eventId: Long = 0L,
    val description: String = "",
    val place: String = "",
    val holiday: Boolean = false,
    val anniversary: Boolean = false
)

data class BirthdayPerson(val name: String, val date: String, val calendarName: String = "")

object DeviceCalendar {
    @Volatile var lastError: String = ""
        private set

    /** 纯逻辑：提醒事项/待办清单类虚拟账户（非真正日历日程）不纳入手机日历日程导入。 */
    fun isNonScheduleCalendarAccount(accountType: String): Boolean {
        val a = accountType.trim().lowercase(java.util.Locale.US)
        if (a.isEmpty() || a.contains("contacts") || a.contains("local")) return false
        return a.contains("tasks") || a.contains("reminder") || a.contains("notes_account")
    }

    fun hasPermission(ctx: Context): Boolean =
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    private data class CalMeta(val name: String, val accountType: String, val visible: Boolean)

    private fun calendarMeta(ctx: Context): Map<Long, CalMeta> {
        val out = HashMap<Long, CalMeta>()
        val proj = arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
            CalendarContract.Calendars.ACCOUNT_TYPE,
            CalendarContract.Calendars.VISIBLE
        )
        runCatching {
            ctx.contentResolver.query(CalendarContract.Calendars.CONTENT_URI, proj, null, null, null)?.use { c ->
                val iId = c.getColumnIndexOrThrow(CalendarContract.Calendars._ID)
                val iName = c.getColumnIndexOrThrow(CalendarContract.Calendars.CALENDAR_DISPLAY_NAME)
                val iType = c.getColumnIndexOrThrow(CalendarContract.Calendars.ACCOUNT_TYPE)
                val iVis = c.getColumnIndexOrThrow(CalendarContract.Calendars.VISIBLE)
                while (c.moveToNext()) {
                    out[c.getLong(iId)] = CalMeta(c.getString(iName).orEmpty(), c.getString(iType).orEmpty(), c.getInt(iVis) == 1)
                }
            }
        }
        return out
    }

    /** 纯逻辑：标题 / 联系人生日日历 / 生日专用日历三种来源都识别为生日。 */
    fun isBirthdayEvent(title: String, calendarName: String = "", accountType: String = ""): Boolean {
        val t = title.trim()
        return t.contains("生日") || t.contains("birthday", true) || t.contains("诞辰") || t.contains("寿辰") ||
            calendarName.contains("生日") || calendarName.contains("birthday", true) ||
            accountType.equals("com.android.contacts", ignoreCase = true) || accountType.contains("contacts", true)
    }

    /** 纪念日识别：标题含纪念/周年/恋爱结婚等词，或所在日历为纪念日历（小米/华为/vivo/Outlook 常见）。 */
    fun isAnniversaryEvent(title: String, calendarName: String = ""): Boolean {
        val t = title.trim()
        val c = calendarName.trim()
        if (isBirthdayEvent(title, calendarName)) return false
        if (c.contains("纪念") || c.contains("anniversar", true)) return true
        return Regex("纪念日|纪念|周年|结婚|恋爱纪念|相恋|交往|相识纪念|订婚|金婚|银婚|anniversary", RegexOption.IGNORE_CASE).containsMatchIn(t)
    }

    /** 公共节假日识别：节假日订阅日历（中国节假日/放假日历/Public holidays 等）或全天且标题命中特色节日。 */
    fun isHolidayEvent(title: String, calendarName: String = "", accountType: String = "", allDay: Boolean = false): Boolean {
        val t = title.trim()
        if (t.isEmpty() || isBirthdayEvent(title, calendarName)) return false
        val c = calendarName.trim()
        val byCal = c.contains("节假日") || c.contains("放假") || c.contains("假期安排") || c.contains("holiday", true) || accountType.contains("holiday", true)
        if (byCal) return true
        return allDay && HolidayExperience.matchByTitle(t) != null && t.length <= 20
    }

    /** 把「妈妈的生日」「Birthday · Tom」「XX生日会」整理成过生日人的名字。 */
    fun birthdayPersonName(title: String, calendarName: String = ""): String {
        var s = title.trim()
            .replace(Regex("(?i)happy\\s+birthday\\s*(to\\s*)?"), "")
            .replace(Regex("(?i)birthday"), "")
            .replace("的生日", "").replace("生日会", "").replace("生日", "").replace("寿辰", "").replace("诞辰", "")
            .trim().trim(' ', '-', '·', '|', '：', ':').replace("🎂", "").replace("🎉", "").replace("❤", "").trim()
        if (s.isBlank() || s in listOf("庆祝", "快乐")) {
            val c = calendarName.replace("生日日历", "").replace("生日", "").replace("Birthdays", "", true).trim()
            if (c.isNotBlank() && c !in listOf("Contacts", "联系人")) s = c
        }
        return (s.ifBlank { "寿星" }).take(12)
    }

    /** 全天事件的时间戳是 UTC 零点，必须按 UTC 取日期；普通事件按本机时区。 */
    fun dateForMillis(ms: Long, allDay: Boolean, zone: ZoneId = ZoneId.systemDefault()): LocalDate =
        Instant.ofEpochMilli(ms).atZone(if (allDay) ZoneOffset.UTC else zone).toLocalDate()

    /**
     * 使用 Instances 视图而不是 Events 表：Instances 会自动展开 RRULE 每年重复的生日、每周例会等，
     * 并返回每次发生对应的实例开始时间。旧的 Events.DTSTART 落在往年，永远查不到今年生日。
     */
    fun eventsBetween(ctx: Context, start: LocalDate, endInclusive: LocalDate): List<DeviceEvent> {
        lastError = ""
        if (!hasPermission(ctx)) { lastError = "no_permission"; return emptyList() }
        if (endInclusive.isBefore(start)) return emptyList()
        val out = ArrayList<DeviceEvent>()
        val zone = ZoneId.systemDefault()
        val begin = start.atStartOfDay(zone).toInstant().toEpochMilli()
        val finish = endInclusive.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        try {
            val metas = calendarMeta(ctx)
            val proj = arrayOf(
                CalendarContract.Instances.TITLE,
                CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.ALL_DAY,
                CalendarContract.Instances.CALENDAR_ID,
                CalendarContract.Instances.EVENT_ID,
                CalendarContract.Instances.END,
                CalendarContract.Events.DESCRIPTION,
                CalendarContract.Events.EVENT_LOCATION
            )
            val cursor = CalendarContract.Instances.query(ctx.contentResolver, proj, begin, finish)
            cursor?.use { c ->
                val iTitle = c.getColumnIndexOrThrow(CalendarContract.Instances.TITLE)
                val iBegin = c.getColumnIndexOrThrow(CalendarContract.Instances.BEGIN)
                val iAll = c.getColumnIndexOrThrow(CalendarContract.Instances.ALL_DAY)
                val iCal = c.getColumnIndexOrThrow(CalendarContract.Instances.CALENDAR_ID)
                val iEventId = c.getColumnIndex(CalendarContract.Instances.EVENT_ID)
                val iEnd = c.getColumnIndex(CalendarContract.Instances.END)
                val iDesc = c.getColumnIndex(CalendarContract.Events.DESCRIPTION)
                val iLoc = c.getColumnIndex(CalendarContract.Events.EVENT_LOCATION)
                while (c.moveToNext()) {
                    val title = c.getString(iTitle)?.trim().orEmpty()
                    val meta = metas[c.getLong(iCal)]
                    val calName = meta?.name.orEmpty()
                    val calType = meta?.accountType.orEmpty()
                    val ms = c.getLong(iBegin)
                    val allDay = c.getInt(iAll) == 1
                    val bday = isBirthdayEvent(title, calName, calType)
                    val ann = !bday && isAnniversaryEvent(title, calName)
                    val hol = !bday && !ann && isHolidayEvent(title, calName, calType, allDay)
                    // 严格尊重用户在手机日历 App 的显示勾选：任何隐藏日历（含生日/纪念日/节假日）一律不导入，
                    // 保证凡显示「来自手机日历」的条目都一定能在用户手机日历里看到；非日程类提醒/待办账户不当作日历日程。
                    if (meta == null || !meta.visible) continue
                    if (isNonScheduleCalendarAccount(calType)) continue
                    if (title.isEmpty() && !bday) continue
                    val d = dateForMillis(ms, allDay, zone)
                    if (d.isBefore(start) || d.isAfter(endInclusive)) continue
                    val person = if (bday) birthdayPersonName(title, calName) else ""
                    val time = if (allDay) null else Instant.ofEpochMilli(ms).atZone(zone).toLocalTime().toString().take(5)
                    val endTime = if (allDay || iEnd < 0) null else runCatching {
                        val endMs = c.getLong(iEnd)
                        if (endMs > ms) Instant.ofEpochMilli(endMs).atZone(zone).toLocalTime().toString().take(5) else null
                    }.getOrNull()
                    val eventId = if (iEventId >= 0) c.getLong(iEventId) else 0L
                    val desc = if (iDesc >= 0) c.getString(iDesc).orEmpty().take(200) else ""
                    val loc = if (iLoc >= 0) c.getString(iLoc).orEmpty().take(80) else ""
                    out.add(
                        DeviceEvent(
                            d.toString(), title.ifBlank { "$person 生日" }.take(40), time, allDay, bday, calName, person,
                            endTime = endTime, eventId = eventId, description = desc, place = loc, holiday = hol, anniversary = ann
                        )
                    )
                }
            }
        } catch (se: SecurityException) {
            lastError = "no_permission"
        } catch (e: Exception) {
            lastError = e.message.orEmpty().take(120).ifBlank { "query_failed" }
            android.util.Log.e("ZhaoxiCal", "eventsBetween failed $start..$endInclusive lastError=$lastError", e)
        }
        return out.distinctBy { "${it.date}|${it.title}|${it.time}|${it.birthday}|${it.eventId}" }
            .sortedWith(compareBy({ it.birthday.not() }, { it.date }, { it.time ?: "00:00" }))
    }

    /**
     * 供自动同步使用的严格读取：只要发生权限异常/Provider 异常（lastError 非空）就返回 null，
     * 绝不让半截列表或空列表触发「系统日历全删了」的误孤儿清理。
     */
    fun eventsBetweenOrNull(ctx: Context, start: LocalDate, endInclusive: LocalDate): List<DeviceEvent>? {
        val list = eventsBetween(ctx, start, endInclusive)
        return if (lastError.isNotBlank()) null else list
    }

    fun eventsOn(ctx: Context, date: LocalDate): List<DeviceEvent> = eventsBetween(ctx, date, date)

    fun birthdaysOn(ctx: Context, date: LocalDate): List<BirthdayPerson> =
        eventsOn(ctx, date).filter { it.birthday }.map { BirthdayPerson(it.personName.ifBlank { birthdayPersonName(it.title, it.calendarName) }, it.date, it.calendarName) }

    /** 从 today 起 days 天内所有生日（按日期升序，同名同日去重）。 */
    fun birthdaysWithin(ctx: Context, days: Int = 60, today: LocalDate = LocalDate.now()): List<BirthdayPerson> =
        eventsBetween(ctx, today, today.plusDays(days.toLong().coerceAtLeast(0)))
            .filter { it.birthday }
            .map { BirthdayPerson(it.personName.ifBlank { birthdayPersonName(it.title, it.calendarName) }, it.date, it.calendarName) }
            .distinctBy { "${it.date}|${it.name}" }
            .sortedBy { it.date }

    fun hasBirthdayWithin(ctx: Context, days: Int = 2): Boolean = birthdaysWithin(ctx, days).isNotEmpty()

    /** 当前可读日历源数量（供「已连接 N 个日历源」诊断展示）。 */
    fun calendarSourceCount(ctx: Context): Int = if (!hasPermission(ctx)) 0 else calendarMeta(ctx).size
}

/** 小镇节日主题。装饰只在真实节期出现；中国节日优先，具体日期和倒计时在公告栏与节庆面板说明。 */
enum class TownTheme {
    NONE,
    // 中国传统与公共节日（14 个经典）
    LUNAR_NEW_YEAR, LANTERN, DRAGON_HEAD, QINGMING, DRAGON_BOAT, QIXI, MID_AUTUMN, DOUBLE_NINTH,
    LABA, WINTER_SOLSTICE, NEW_YEAR, LABOR_DAY, CHILDRENS_DAY, NATIONAL_DAY,
    // 世界与国际大节（8 个经典）
    VALENTINE, APRIL_FOOLS, EASTER, MOTHERS_DAY, FATHERS_DAY, HALLOWEEN, THANKSGIVING, CHRISTMAS,
    // v2.14.8 新增中国传统与公共节日（12 个）
    XIAONIAN, REN_DAY, FLOWER_DAY, SHANGSI, COLD_FOOD, SUN_BATH, ZHONGYUAN, HANYI, XIAYUAN,
    ARBOR_DAY, YOUTH_DAY, TEACHERS_DAY,
    // v2.14.8 中国民族特色节庆（5 个）
    SAN_YUE_SAN, SISTERS_FEST, WATER_SPLASH, TORCH_FEST, NAADAM,
    // v2.14.8 世界与民俗节日新增（14 个）
    ADULT_DAY, WOMENS_DAY, WHITE_VALENTINE, ST_PATRICK, CARNIVAL, SAKURA, EARTH_DAY, WORLD_BOOK_DAY,
    NURSES_DAY, CAT_DAY, OBON, ICE_CREAM_DAY, BEER_FEST, DAY_OF_DEAD,
    // v2.14.8 二十四节气（22 个，清明与冬至复用上方主题）
    LICHUN, YUSHUI, JINGZHE, CHUNFEN, GUAYU, LIXIA, XIAOMAN, MANGZHONG, XIAZHI, XIAOSHU, DASHU,
    LIQIU, CHUSHU, BAILU, QIUFEN, HANLU, SHUANGJIANG, LIDONG, XIAOXUE, DAXUE, XIAOHAN, DAHAN
}

data class FestivalInfo(
    val theme: TownTheme,
    val zh: String,
    val en: String,
    val dateText: String,
    val activityZh: String,
    val activityEn: String,
    val start: LocalDate,
    val end: LocalDate
)

object TownFestival {
    private val LEGACY_CHINESE: List<TownTheme> = listOf(
        TownTheme.LUNAR_NEW_YEAR, TownTheme.LANTERN, TownTheme.DRAGON_HEAD, TownTheme.QINGMING,
        TownTheme.DRAGON_BOAT, TownTheme.QIXI, TownTheme.MID_AUTUMN, TownTheme.DOUBLE_NINTH,
        TownTheme.LABA, TownTheme.WINTER_SOLSTICE, TownTheme.NEW_YEAR, TownTheme.LABOR_DAY,
        TownTheme.CHILDRENS_DAY, TownTheme.NATIONAL_DAY
    )
    private val LEGACY_WORLD: List<TownTheme> = listOf(
        TownTheme.VALENTINE, TownTheme.APRIL_FOOLS, TownTheme.EASTER, TownTheme.MOTHERS_DAY,
        TownTheme.FATHERS_DAY, TownTheme.HALLOWEEN, TownTheme.THANKSGIVING, TownTheme.CHRISTMAS
    )
    val CHINESE_THEMES: List<TownTheme> = LEGACY_CHINESE + FestivalCatalog.CHINESE_NEW
    val WORLD_THEMES: List<TownTheme> = LEGACY_WORLD + FestivalCatalog.WORLD_NEW
    val SOLAR_TERM_THEMES: List<TownTheme> = FestivalCatalog.SOLAR_TERM_THEMES
    val ALL_THEMES: List<TownTheme> = CHINESE_THEMES + WORLD_THEMES + SOLAR_TERM_THEMES
    private val rangeCache = java.util.concurrent.ConcurrentHashMap<Int, List<FestivalInfo>>()

    /** 格里高利历复活节算法（纯函数）。 */
    fun easterDate(year: Int): LocalDate {
        val a = year % 19
        val b = year / 100
        val c = year % 100
        val d = b / 4
        val e = b % 4
        val f = (b + 8) / 25
        val g = (b - f + 1) / 3
        val h = (19 * a + b - d - g + 15) % 30
        val i = c / 4
        val k = c % 4
        val l = (32 + 2 * e + 2 * i - h - k) % 7
        val m = (a + 11 * h + 22 * l) / 451
        val month = (h + l - 7 * m + 114) / 31
        val day = ((h + l - 7 * m + 114) % 31) + 1
        return LocalDate.of(year, month, day)
    }

    private fun nthWeekday(year: Int, month: Int, dow: DayOfWeek, nth: Int): LocalDate {
        val first = LocalDate.of(year, month, 1)
        val offset = (dow.value - first.dayOfWeek.value + 7) % 7
        return first.plusDays((offset + (nth - 1) * 7).toLong())
    }

    /**
     * 生成某一公历年内所有节日区间（农历节日取相邻两个农历年防跨年漏算）。
     * 列表顺序即冲突优先级：中国节日在前、国际节日在后（例如清明与复活节同日时清明优先，复活节仍有次日窗口）。
     */
    fun rangesForYear(year: Int): List<FestivalInfo> = rangeCache.getOrPut(year) {
        rangesForYearUncached(year)
    }

    private fun rangesForYearUncached(year: Int): List<FestivalInfo> {
        val out = ArrayList<FestivalInfo>(90)
        fun add(theme: TownTheme, zh: String, en: String, s: LocalDate, e: LocalDate, dateText: String, actZh: String, actEn: String) {
            out.add(FestivalInfo(theme, zh, en, dateText, actZh, actEn, s, e))
        }
        fun lunarInYear(ly: Int, m: Int, d: Int, fn: (LocalDate) -> Unit) {
            val dt = LunarCalendar.lunarToSolar(ly, m, d)
            if (dt != null && dt.year == year) fn(dt)
        }

        // ---------------- 中国节日（农历系） ----------------
        for (ly in listOf(year - 1, year)) {
            LunarCalendar.lunarToSolar(ly, 1, 1)?.let { cny ->
                val st = cny.minusDays(1); val en = cny.plusDays(6)
                if (en.year == year || st.year == year) {
                    add(TownTheme.LUNAR_NEW_YEAR, "春节", "Spring Festival", st, en,
                        "${st.monthValue}月${st.dayOfMonth}日除夕–${en.monthValue}月${en.dayOfMonth}日初六（初一${cny.monthValue}月${cny.dayOfMonth}日）",
                        "红灯笼高挂、贴春联、烟花绽放，广场贴上金色福字，居民互道「新春大吉」。",
                        "Red lanterns, couplets, fireworks and New Year blessings from Eve to day six.")
                }
            }
            lunarInYear(ly, 1, 15) { d ->
                add(TownTheme.LANTERN, "元宵节", "Lantern Festival", d, d.plusDays(1), "农历正月十五（${d.monthValue}月${d.dayOfMonth}日–${d.plusDays(1).dayOfMonth}日灯会）",
                    "池塘漂起荷花灯、广场挂满五彩花灯，居民共祝团团圆圆。", "Lotus lanterns on the pond and glowing palace lanterns.")
            }
            lunarInYear(ly, 2, 2) { d ->
                add(TownTheme.DRAGON_HEAD, "龙抬头", "Dragon Head Raising Day", d, d.plusDays(1), "农历二月初二（${d.monthValue}月${d.dayOfMonth}日–${d.plusDays(1).dayOfMonth}日）",
                    "金色长龙风筝盘旋在广场上空，春回大地、抬头见喜。", "A golden dragon kite winds across the spring sky.")
            }
            lunarInYear(ly, 5, 5) { d ->
                add(TownTheme.DRAGON_BOAT, "端午节", "Dragon Boat Festival", d, d.plusDays(1), "农历五月初五（${d.monthValue}月${d.dayOfMonth}日–${d.plusDays(1).dayOfMonth}日）",
                    "镜湖上龙舟竞渡、鼓声桨影齐飞，屋檐挂艾草，送你粽子与安康。", "Dragon boat racing on Mirror Lake and zongzi gifts.")
            }
            lunarInYear(ly, 7, 7) { d ->
                add(TownTheme.QIXI, "七夕节", "Qixi Festival", d, d.plusDays(1), "农历七月初七（${d.monthValue}月${d.dayOfMonth}日–${d.plusDays(1).dayOfMonth}日）",
                    "西池架起鹊桥、天灯缓缓升空，愿有人相伴也懂得爱自己。", "A magpie bridge across West Pond and rising sky lanterns.")
            }
            lunarInYear(ly, 8, 15) { d ->
                add(TownTheme.MID_AUTUMN, "中秋节", "Mid-Autumn Festival", d, d.plusDays(2), "农历八月十五（${d.monthValue}月${d.dayOfMonth}日–${d.plusDays(2).dayOfMonth}日）",
                    "金圆月与玉兔相伴、月饼飘香、桂花飘落，祝阖家团圆。", "A bright full moon, mooncakes, jade rabbit and osmanthus petals.")
            }
            lunarInYear(ly, 9, 9) { d ->
                add(TownTheme.DOUBLE_NINTH, "重阳节", "Double Ninth Festival", d, d.plusDays(1), "农历九月初九（${d.monthValue}月${d.dayOfMonth}日–${d.plusDays(1).dayOfMonth}日）",
                    "广场摆起金黄紫艳的菊花，秋叶飘落，愿长辈安康、步步登高。", "Golden chrysanthemums and falling autumn leaves.")
            }
            lunarInYear(ly, 12, 8) { d ->
                add(TownTheme.LABA, "腊八节", "Laba Festival", d, d.plusDays(1), "农历腊月初八（${d.monthValue}月${d.dayOfMonth}日–${d.plusDays(1).dayOfMonth}日）",
                    "腊八粥在大锅里咕嘟冒热气，红枣莲子甜糯，祝你暖暖过冬。", "A steaming pot of Laba congee with red dates and lotus seeds.")
            }
        }

        // ---------------- 中国节气与公共节日 ----------------
        LunarCalendar.qingmingDate(year).let { d ->
            add(TownTheme.QINGMING, "清明节", "Qingming Festival", d, d, "${d.monthValue}月${d.dayOfMonth}日（清明节气）",
                "柳枝新绿、春雨淅淅、青团上桌，踏青赏春、珍惜当下。", "Fresh willow twigs, gentle spring rain and green qingtuan.")
        }
        LunarCalendar.winterSolsticeDate(year).let { d ->
            add(TownTheme.WINTER_SOLSTICE, "冬至", "Winter Solstice", d, d, "${d.monthValue}月${d.dayOfMonth}日（冬至节气）",
                "热腾腾的饺子与汤圆端上桌、雪花轻飘，冬至大如年、人间小团圆。", "Dumplings and tangyuan under gentle snowfall.")
        }
        add(TownTheme.NEW_YEAR, "元旦新年", "New Year's Day", LocalDate.of(year, 12, 31), LocalDate.of(year + 1, 1, 2),
            "${year}年12月31日–${year + 1}年1月2日（元旦 1月1日）", "元旦当日广场少量灯笼点缀。", "New Year fireworks and lanterns.")
        add(TownTheme.LABOR_DAY, "劳动节", "Labour Day", LocalDate.of(year, 5, 1), LocalDate.of(year, 5, 3),
            "5月1日–5月3日（劳动节小长假主题展）", "红旗与光荣花环飘扬，向每一位认真生活的人道声辛苦。", "Red banners and honour wreaths for hard work.")
        add(TownTheme.CHILDRENS_DAY, "儿童节", "Children's Day", LocalDate.of(year, 6, 1), LocalDate.of(year, 6, 2),
            "6月1日–6月2日（六一儿童节）", "彩色风车呼呼转、糖果气球满广场，愿童心常在。", "Spinning pinwheels, balloons and sweets everywhere.")
        add(TownTheme.NATIONAL_DAY, "国庆假期", "National Day Holiday", LocalDate.of(year, 10, 1), LocalDate.of(year, 10, 7),
            "${year}年10月1日–10月7日", "路灯挂满五星红旗与红花，假期好好放松、欢度国庆。", "National flags and red flowers from Oct 1 to Oct 7.")

        // ---------------- 世界与国际大节 ----------------
        add(TownTheme.VALENTINE, "情人节", "Valentine's Day", LocalDate.of(year, 2, 14), LocalDate.of(year, 2, 14),
            "2月14日", "玫瑰拱门与爱心气球飘在广场，花瓣飘落，祝你有人惦记。", "Rose arch, heart balloons and falling petals.")
        add(TownTheme.APRIL_FOOLS, "愚人节", "April Fools' Day", LocalDate.of(year, 4, 1), LocalDate.of(year, 4, 1),
            "4月1日", "彩花球与整蛊彩旗就位，今天来点幽默，开心最重要（玩笑要善意哦）。", "Confetti poppers and good-natured pranks.")
        val ea = easterDate(year)
        add(TownTheme.EASTER, "复活节", "Easter", ea, ea.plusDays(1),
            "${ea.monthValue}月${ea.dayOfMonth}日–${ea.plusDays(1).dayOfMonth}日（复活节主日 ${ea.dayOfMonth} 日）",
            "草坪藏彩蛋，小兔在广场出没，祝新生活新气象。", "Easter eggs and bunnies on the lawn.")
        val md = nthWeekday(year, 5, DayOfWeek.SUNDAY, 2)
        add(TownTheme.MOTHERS_DAY, "母亲节", "Mother's Day", md, md,
            "5月第2个星期日（${md.monthValue}月${md.dayOfMonth}日）", "粉色康乃馨与爱心花墙盛开，祝妈妈平安喜乐。", "Pink carnations and warm hearts for mothers.")
        val fd = nthWeekday(year, 6, DayOfWeek.SUNDAY, 3)
        add(TownTheme.FATHERS_DAY, "父亲节", "Father's Day", fd, fd,
            "6月第3个星期日（${fd.monthValue}月${fd.dayOfMonth}日）", "蓝金丝带与星章挂起，祝爸爸们健康从容。", "Blue and gold ribbons to honour fathers.")
        add(TownTheme.HALLOWEEN, "万圣夜", "Halloween", LocalDate.of(year, 10, 31), LocalDate.of(year, 10, 31),
            "10月31日", "南瓜灯亮起火苗，小幽灵与蝙蝠出没，居民会发糖果。", "Pumpkin lanterns, ghosts and bats.")
        val tg = nthWeekday(year, 11, DayOfWeek.THURSDAY, 4)
        add(TownTheme.THANKSGIVING, "感恩节", "Thanksgiving", tg, tg,
            "11月第4个星期四（${tg.monthValue}月${tg.dayOfMonth}日）", "丰收火鸡、南瓜与金红枫叶落满广场，感恩每一份陪伴与努力。", "Harvest turkey, pumpkins and golden maple leaves.")
        add(TownTheme.CHRISTMAS, "圣诞节", "Christmas", LocalDate.of(year, 12, 24), LocalDate.of(year, 12, 26),
            "12月24日–12月26日（圣诞日 12月25日）", "圣诞树亮灯、门窗挂花环、落雪与圣诞帽，面包房有限定姜饼。", "Lit Christmas tree, wreaths, snow and gingerbread.")

        val legacy = out.toList()
        val cat = FestivalCatalog.rangesForYear(year)
        val ordered = (
            legacy.filter { it.theme in LEGACY_CHINESE } + cat.filter { it.theme in CHINESE_THEMES } +
                legacy.filter { it.theme !in LEGACY_CHINESE } + cat.filter { it.theme in WORLD_THEMES } +
                cat.filter { it.theme in SOLAR_TERM_THEMES }
            ).distinctBy { "${it.theme}|${it.start}" }
        return ordered
    }

    fun infoFor(d: LocalDate): FestivalInfo? {
        rangesForYear(d.year).firstOrNull { d in it.start..it.end }?.let { return it }
        // 跨年区间（如元旦 12月31日–次年1月2日、腊月小年夜跨公历年）也要在次年 1 月初正确命中
        return rangesForYear(d.year - 1).firstOrNull { it.end.year == d.year && d in it.start..it.end }
    }

    fun themeFor(d: LocalDate): TownTheme = infoFor(d)?.theme ?: TownTheme.NONE

    fun label(theme: TownTheme): Pair<String, String>? = when (theme) {
        TownTheme.LUNAR_NEW_YEAR -> "春节" to "Spring Festival"
        TownTheme.LANTERN -> "元宵节" to "Lantern Festival"
        TownTheme.DRAGON_HEAD -> "龙抬头" to "Dragon Head Festival"
        TownTheme.QINGMING -> "清明节" to "Qingming"
        TownTheme.DRAGON_BOAT -> "端午节" to "Dragon Boat Festival"
        TownTheme.QIXI -> "七夕节" to "Qixi Festival"
        TownTheme.MID_AUTUMN -> "中秋节" to "Mid-Autumn Festival"
        TownTheme.DOUBLE_NINTH -> "重阳节" to "Double Ninth"
        TownTheme.LABA -> "腊八节" to "Laba Festival"
        TownTheme.WINTER_SOLSTICE -> "冬至" to "Winter Solstice"
        TownTheme.NEW_YEAR -> "元旦新年" to "New Year"
        TownTheme.LABOR_DAY -> "劳动节" to "Labour Day"
        TownTheme.CHILDRENS_DAY -> "儿童节" to "Children's Day"
        TownTheme.NATIONAL_DAY -> "国庆假期" to "National Day"
        TownTheme.VALENTINE -> "情人节" to "Valentine's"
        TownTheme.APRIL_FOOLS -> "愚人节" to "April Fools'"
        TownTheme.EASTER -> "复活节" to "Easter"
        TownTheme.MOTHERS_DAY -> "母亲节" to "Mother's Day"
        TownTheme.FATHERS_DAY -> "父亲节" to "Father's Day"
        TownTheme.HALLOWEEN -> "万圣夜" to "Halloween"
        TownTheme.THANKSGIVING -> "感恩节" to "Thanksgiving"
        TownTheme.CHRISTMAS -> "圣诞节" to "Christmas"
        TownTheme.NONE -> null
        else -> FestivalCatalog.item(theme)?.let { Pair(it.zh, it.en) }
    }

    data class Upcoming(val info: FestivalInfo, val firstDay: LocalDate, val daysLeft: Long, val ongoing: Boolean)

    /** 未来节日清单（含今天正在进行的排最前），默认保留足够多条目供检索。 */
    fun upcoming(today: LocalDate = LocalDate.now(), limit: Int = 160): List<Upcoming> {
        val all = ArrayList<FestivalInfo>()
        for (y in (today.year - 1)..(today.year + 3)) all.addAll(rangesForYear(y))
        return all.filter { !it.end.isBefore(today) }
            .distinctBy { "${it.theme}|${it.start}" }
            .map { info ->
                val ongoing = !today.isBefore(info.start) && !today.isAfter(info.end)
                Upcoming(info, info.start, if (ongoing) 0L else ChronoUnit.DAYS.between(today, info.start), ongoing)
            }
            .sortedWith(compareByDescending<Upcoming> { it.ongoing }.thenBy { it.daysLeft })
            .take(limit)
    }
}
