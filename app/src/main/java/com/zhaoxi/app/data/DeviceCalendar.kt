package com.zhaoxi.app.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import java.time.Instant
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
    val personName: String = ""
)

data class BirthdayPerson(val name: String, val date: String, val calendarName: String = "")

object DeviceCalendar {
    @Volatile var lastError: String = ""
        private set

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
                CalendarContract.Instances.CALENDAR_ID
            )
            val cursor = CalendarContract.Instances.query(ctx.contentResolver, proj, begin, finish)
            cursor?.use { c ->
                val iTitle = c.getColumnIndexOrThrow(CalendarContract.Instances.TITLE)
                val iBegin = c.getColumnIndexOrThrow(CalendarContract.Instances.BEGIN)
                val iAll = c.getColumnIndexOrThrow(CalendarContract.Instances.ALL_DAY)
                val iCal = c.getColumnIndexOrThrow(CalendarContract.Instances.CALENDAR_ID)
                while (c.moveToNext()) {
                    val title = c.getString(iTitle)?.trim().orEmpty()
                    val meta = metas[c.getLong(iCal)]
                    val bday = isBirthdayEvent(title, meta?.name.orEmpty(), meta?.accountType.orEmpty())
                    // 隐藏日历的普通提醒不混入；生日日历即使被默认隐藏也允许同步生日。
                    if (meta != null && !meta.visible && !bday) continue
                    if (title.isEmpty() && !bday) continue
                    val ms = c.getLong(iBegin)
                    val allDay = c.getInt(iAll) == 1
                    val d = dateForMillis(ms, allDay, zone)
                    if (d.isBefore(start) || d.isAfter(endInclusive)) continue
                    val person = if (bday) birthdayPersonName(title, meta?.name.orEmpty()) else ""
                    val time = if (allDay) null else Instant.ofEpochMilli(ms).atZone(zone).toLocalTime().toString().take(5)
                    out.add(DeviceEvent(d.toString(), title.ifBlank { "$person 生日" }.take(40), time, allDay, bday, meta?.name.orEmpty(), person))
                }
            }
        } catch (se: SecurityException) {
            lastError = "no_permission"
        } catch (e: Exception) {
            lastError = e.message.orEmpty().take(120).ifBlank { "query_failed" }
            android.util.Log.e("ZhaoxiCal", "eventsBetween failed $start..$endInclusive lastError=$lastError", e)
        }
        return out.distinctBy { "${it.date}|${it.title}|${it.time}|${it.birthday}" }
            .sortedWith(compareBy({ it.birthday.not() }, { it.date }, { it.time ?: "00:00" }))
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

/** 小镇节日主题。装饰只在真实节期出现；具体日期和倒计时在公告栏说明。 */
enum class TownTheme { NONE, NEW_YEAR, LUNAR_NEW_YEAR, CHRISTMAS, EASTER, NATIONAL_DAY, HALLOWEEN, VALENTINE }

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
    private data class LunarFest(val start: LocalDate, val end: LocalDate, val newYearDay: LocalDate)
    private val LUNAR = listOf(
        LunarFest(LocalDate.of(2026, 2, 16), LocalDate.of(2026, 2, 22), LocalDate.of(2026, 2, 17)),
        LunarFest(LocalDate.of(2027, 2, 5), LocalDate.of(2027, 2, 11), LocalDate.of(2027, 2, 6)),
        LunarFest(LocalDate.of(2028, 1, 25), LocalDate.of(2028, 1, 31), LocalDate.of(2028, 1, 26))
    )

    /** 格里高利历复活节算法（纯函数，避免原来 3/22–4/25 整整一个月都挂着复活节的问题）。 */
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

    fun infoFor(d: LocalDate): FestivalInfo? {
        LUNAR.firstOrNull { d in it.start..it.end }?.let { r ->
            return FestivalInfo(TownTheme.LUNAR_NEW_YEAR, "春节", "Lunar New Year",
                "${r.start.monthValue}月${r.start.dayOfMonth}日–${r.end.monthValue}月${r.end.dayOfMonth}日（${r.newYearDay.monthValue}月${r.newYearDay.dayOfMonth}日初一）",
                "除夕到初六挂灯笼、贴春联、放烟花；今晚镇口有团圆宴。", "Lanterns, couplets and fireworks from New Year's Eve through the sixth day.", r.start, r.end)
        }
        return when {
            // 圣诞只在平安夜到 12 月 26 日出现，12 月 28 日不再挂圣诞字样。
            d.monthValue == 12 && d.dayOfMonth in 24..26 -> FestivalInfo(
                TownTheme.CHRISTMAS, "圣诞节", "Christmas", "12月24日–12月26日（圣诞日 12月25日）",
                "广场与北门挂圣诞花环，圣诞树亮灯、落雪，面包房有限定姜饼。", "Wreaths and Christmas lights from Dec 24 to Dec 26, with gingerbread at the bakery.", d, d
            )
            (d.monthValue == 12 && d.dayOfMonth in 31..31) || (d.monthValue == 1 && d.dayOfMonth in 1..2) -> FestivalInfo(
                TownTheme.NEW_YEAR, "元旦新年", "New Year", "12月31日–1月2日（元旦 1月1日）",
                "跨年夜到元旦放烟花、挂彩灯，广场钟楼零点倒数。", "Fireworks and lights from New Year's Eve to Jan 2.", d, d
            )
            d.monthValue == 10 && d.dayOfMonth in 1..7 -> FestivalInfo(
                TownTheme.NATIONAL_DAY, "国庆假期", "National Day Holiday", "10月1日–10月7日",
                "东门挂国旗与红花，东操场每晚有露天音乐会。", "National Day holiday decorations from Oct 1 to Oct 7.", LocalDate.of(d.year, 10, 1), LocalDate.of(d.year, 10, 7)
            )
            d.monthValue == 10 && d.dayOfMonth == 31 -> FestivalInfo(
                TownTheme.HALLOWEEN, "万圣夜", "Halloween", "10月31日",
                "南瓜灯摆在广场，居民会发糖果。", "Pumpkin lanterns and candy on Oct 31 only.", d, d
            )
            d.monthValue == 2 && d.dayOfMonth == 14 -> FestivalInfo(
                TownTheme.VALENTINE, "情人节", "Valentine's Day", "2月14日",
                "花坛开出双色玫瑰，适合给好友送花。", "Two-tone roses bloom on Feb 14.", d, d
            )
            d == easterDate(d.year) || d == easterDate(d.year).plusDays(1) -> FestivalInfo(
                TownTheme.EASTER, "复活节", "Easter", "${d.monthValue}月${easterDate(d.year).dayOfMonth}日（复活节主日）",
                "草坪藏彩蛋，小兔在广场出没；找到彩蛋可到花房换礼物。", "Egg hunt and bunnies on Easter weekend.", easterDate(d.year), easterDate(d.year).plusDays(1)
            )
            else -> null
        }
    }

    fun themeFor(d: LocalDate): TownTheme = infoFor(d)?.theme ?: TownTheme.NONE
    fun label(theme: TownTheme): Pair<String, String>? = when (theme) {
        TownTheme.NEW_YEAR -> "元旦新年" to "New Year"
        TownTheme.LUNAR_NEW_YEAR -> "春节" to "Lunar New Year"
        TownTheme.CHRISTMAS -> "圣诞节" to "Christmas"
        TownTheme.EASTER -> "复活节" to "Easter"
        TownTheme.NATIONAL_DAY -> "国庆假期" to "National Day"
        TownTheme.HALLOWEEN -> "万圣夜" to "Halloween"
        TownTheme.VALENTINE -> "情人节" to "Valentine's"
        TownTheme.NONE -> null
    }

    data class Upcoming(val info: FestivalInfo, val firstDay: LocalDate, val daysLeft: Long, val ongoing: Boolean)

    /** 公告栏用的未来节日清单：明确标注日期与倒计时。 */
    fun upcoming(today: LocalDate = LocalDate.now(), limit: Int = 5): List<Upcoming> {
        val candidates = ArrayList<Upcoming>()
        infoFor(today)?.let { active ->
            candidates.add(Upcoming(active, active.start, 0L, true))
        }
        for (year in today.year..(today.year + 2)) {
            fun add(theme: TownTheme, start: LocalDate, end: LocalDate, zh: String, en: String, dateText: String, act: String) {
                val ref = when {
                    today in start..end -> start
                    today.isBefore(start) -> start
                    else -> return
                }
                val info = FestivalInfo(theme, zh, en, dateText, act, act, start, end)
                if (candidates.none { it.info.theme == theme && it.firstDay == ref } && ref != today) {
                    candidates.add(Upcoming(info, ref, ChronoUnit.DAYS.between(today, ref), false))
                }
            }
            add(TownTheme.CHRISTMAS, LocalDate.of(year, 12, 24), LocalDate.of(year, 12, 26), "圣诞节", "Christmas",
                "${year}年12月24日–26日（圣诞日 12月25日）", "圣诞树、花环、落雪与限定姜饼")
            add(TownTheme.NEW_YEAR, LocalDate.of(year, 12, 31), LocalDate.of(year + 1, 1, 2), "元旦新年", "New Year",
                "${year}年12月31日–${year + 1}年1月2日", "跨年夜烟花与元旦灯笼")
            add(TownTheme.EASTER, easterDate(year), easterDate(year).plusDays(1), "复活节", "Easter",
                "${year}年${easterDate(year).monthValue}月${easterDate(year).dayOfMonth}日", "草坪藏彩蛋与小兔巡游")
            add(TownTheme.HALLOWEEN, LocalDate.of(year, 10, 31), LocalDate.of(year, 10, 31), "万圣夜", "Halloween",
                "${year}年10月31日", "南瓜灯与糖果")
        }
        for (l in LUNAR) {
            if (!today.isAfter(l.end) && l.start != today) {
                val info = infoFor(l.start) ?: continue
                candidates.add(Upcoming(info, l.start, ChronoUnit.DAYS.between(today, l.start), false))
            }
        }
        return candidates.distinctBy { "${it.info.theme}|${it.firstDay}" }
            .sortedBy { if (it.ongoing) LocalDate.MIN else it.firstDay }
            .take(limit)
    }
}
