package com.zhaoxi.app.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** v2.12：读取手机系统日历（含生日）—— 与朝夕日历同步展示，只读不改系统数据。 */
data class DeviceEvent(
    val date: String,
    val title: String,
    val time: String? = null,
    val allDay: Boolean = false,
    val birthday: Boolean = false
)

object DeviceCalendar {
    private fun hasPerm(ctx: Context) = ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    fun eventsBetween(ctx: Context, start: LocalDate, endInclusive: LocalDate): List<DeviceEvent> {
        if (!hasPerm(ctx)) return emptyList()
        val out = mutableListOf<DeviceEvent>()
        val zone = ZoneId.systemDefault()
        val begin = start.atStartOfDay(zone).toInstant().toEpochMilli()
        val finish = endInclusive.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        runCatching {
            val uri = CalendarContract.Events.CONTENT_URI.buildUpon().appendQueryParameter("caller_is_syncadapter", "true").build()
            val proj = arrayOf(
                CalendarContract.Events.TITLE, CalendarContract.Events.DTSTART, CalendarContract.Events.ALL_DAY,
                CalendarContract.Events.EVENT_LOCATION
            )
            val sel = "(${CalendarContract.Events.DTSTART} >= ? AND ${CalendarContract.Events.DTSTART} < ?) OR " +
                "(${CalendarContract.Events.DTSTART} < ? AND ${CalendarContract.Events.DTEND} > ?)"
            ctx.contentResolver.query(uri, proj, sel, arrayOf(begin.toString(), finish.toString(), begin.toString(), begin.toString()), null)?.use { c ->
                val iTitle = c.getColumnIndexOrThrow(CalendarContract.Events.TITLE)
                val iStart = c.getColumnIndexOrThrow(CalendarContract.Events.DTSTART)
                val iAll = c.getColumnIndexOrThrow(CalendarContract.Events.ALL_DAY)
                while (c.moveToNext()) {
                    val title = c.getString(iTitle)?.trim().orEmpty()
                    if (title.isEmpty()) continue
                    val ms = c.getLong(iStart)
                    val allDay = c.getInt(iAll) == 1
                    val d = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
                    if (d.isBefore(start) || d.isAfter(endInclusive)) continue
                    val birthday = title.contains("生日") || title.contains("birthday", true) || title.contains("寿辰")
                    val time = if (allDay) null else Instant.ofEpochMilli(ms).atZone(zone).toLocalTime().toString().take(5)
                    out.add(DeviceEvent(d.toString(), title.take(40), time, allDay, birthday))
                }
            }
        }
        return out.distinctBy { "${it.date}|${it.title}|${it.time}" }.sortedWith(compareBy({ it.date }, { it.time ?: "00:00" }))
    }

    fun eventsOn(ctx: Context, date: LocalDate): List<DeviceEvent> = eventsBetween(ctx, date, date)

    /** 今天起 7 天内是否有生日（用于小镇摆蛋糕）。 */
    fun hasBirthdayWithin(ctx: Context, days: Int = 3): Boolean {
        val today = LocalDate.now()
        return eventsBetween(ctx, today.minusDays(0), today.plusDays(days.toLong())).any { it.birthday }
    }
}

/** v2.12：节日主题（日期预置，镇里按当天自动换装饰）。 */
enum class TownTheme { NONE, NEW_YEAR, LUNAR_NEW_YEAR, CHRISTMAS, EASTER, NATIONAL_DAY, HALLOWEEN, VALENTINE }

object TownFestival {
    private val LUNAR_RANGES = listOf(
        LocalDate.of(2026, 2, 16)..LocalDate.of(2026, 2, 22),  // 2026 春节
        LocalDate.of(2027, 2, 5)..LocalDate.of(2027, 2, 11)    // 2027 春节（除夕 2/5，初一 2/6）
    )
    fun themeFor(d: LocalDate): TownTheme {
        if (LUNAR_RANGES.any { d in it }) return TownTheme.LUNAR_NEW_YEAR
        return when {
            (d.monthValue == 12 && d.dayOfMonth >= 30) || (d.monthValue == 1 && d.dayOfMonth <= 2) -> TownTheme.NEW_YEAR
            d.monthValue == 12 && d.dayOfMonth >= 23 -> TownTheme.CHRISTMAS
            (d.monthValue == 3 && d.dayOfMonth >= 22) || (d.monthValue == 4 && d.dayOfMonth <= 25) -> TownTheme.EASTER
            d.monthValue == 10 && d.dayOfMonth <= 7 -> TownTheme.NATIONAL_DAY
            d.monthValue == 10 && d.dayOfMonth == 31 -> TownTheme.HALLOWEEN
            d.monthValue == 2 && d.dayOfMonth == 14 -> TownTheme.VALENTINE
            else -> TownTheme.NONE
        }
    }
    fun label(theme: TownTheme): Pair<String, String>? = when (theme) {
        TownTheme.NEW_YEAR -> "元旦" to "New Year"
        TownTheme.LUNAR_NEW_YEAR -> "春节" to "Lunar New Year"
        TownTheme.CHRISTMAS -> "圣诞" to "Christmas"
        TownTheme.EASTER -> "复活节" to "Easter"
        TownTheme.NATIONAL_DAY -> "国庆" to "National Day"
        TownTheme.HALLOWEEN -> "万圣夜" to "Halloween"
        TownTheme.VALENTINE -> "情人节" to "Valentine's"
        TownTheme.NONE -> null
    }
}
