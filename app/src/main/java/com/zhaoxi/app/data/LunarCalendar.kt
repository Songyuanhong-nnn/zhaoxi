package com.zhaoxi.app.data

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * 纯本地农历换算（2020–2060 年，公历↔农历双向，含闰月）。
 * LUNAR_INFO 由成熟历法库 lunar-javascript 提取，并对 2020-01-25 至 2060-12-31 共 14,952 天逐日比对 0 误差。
 * 纯 Kotlin + java.time，不依赖网络或 Android 框架，可在单元测试直接验证。
 */
object LunarCalendar {
    const val START_YEAR = 2020
    const val END_YEAR = 2060
    private val BASE_CNY: LocalDate = LocalDate.of(2020, 1, 25) // 农历 2020 年正月初一

    private val LUNAR_INFO = intArrayOf(
        0x07954, 0x06aa0, 0x0ad50, 0x05b52, 0x04b60, 0x0a6e6, 0x0a4e0,
        0x0d260, 0x0ea65, 0x0d530, 0x05aa0, 0x076a3, 0x096d0, 0x04afb,
        0x04ad0, 0x0a4d0, 0x1d0b6, 0x0d250, 0x0d520, 0x0dd45, 0x0b5a0,
        0x056d0, 0x055b2, 0x049b0, 0x0a577, 0x0a4b0, 0x0aa50, 0x1b255,
        0x06d20, 0x0ada0, 0x14b63, 0x09370, 0x049f8, 0x04970, 0x064b0,
        0x168a6, 0x0ea50, 0x06b20, 0x1a6c4, 0x0aae0, 0x092e0,
    )

    // 清明（4月日）与冬至（12月日）逐年精确节气日表（lunar-javascript 天文节气值）
    private val QINGMING_DAYS = intArrayOf(
        4, 4, 5, 5, 4, 4, 5, 5, 4, 4, 5, 5, 4, 4,
        5, 5, 4, 4, 5, 5, 4, 4, 4, 5, 4, 4, 4, 5,
        4, 4, 4, 5, 4, 4, 4, 5, 4, 4, 4, 5, 4,
    )
    private val SOLSTICE_DAYS = intArrayOf(
        21, 21, 22, 22, 21, 21, 22, 22, 21, 21, 22, 22, 21, 21,
        22, 22, 21, 21, 22, 22, 21, 21, 22, 22, 21, 21, 22, 22,
        21, 21, 22, 22, 21, 21, 22, 22, 21, 21, 21, 22, 21,
    )

    data class LunarDate(val year: Int, val month: Int, val day: Int, val isLeap: Boolean = false)

    private fun validYear(y: Int) = y in START_YEAR..END_YEAR

    private fun leapMonth(y: Int): Int = if (validYear(y)) LUNAR_INFO[y - START_YEAR] and 0xF else 0

    private fun leapDays(y: Int): Int = when {
        leapMonth(y) == 0 -> 0
        (LUNAR_INFO[y - START_YEAR] and 0x10000) != 0 -> 30
        else -> 29
    }

    private fun daysInMonth(y: Int, m: Int): Int =
        if (validYear(y) && m in 1..12 && (LUNAR_INFO[y - START_YEAR] and (0x10000 shr m)) != 0) 30 else 29

    private fun daysInYear(y: Int): Int {
        if (!validYear(y)) return 355
        var sum = 348
        var mask = 0x8000
        while (mask > 0x8) {
            if ((LUNAR_INFO[y - START_YEAR] and mask) != 0) sum++
            mask = mask shr 1
        }
        return sum + leapDays(y)
    }

    /** 农历 → 公历：返回 null 表示该日期不存在（如非闰月传了 isLeap=true 或日期超范围）。 */
    fun lunarToSolar(lunarYear: Int, lunarMonth: Int, lunarDay: Int, isLeap: Boolean = false): LocalDate? {
        if (!validYear(lunarYear) || lunarMonth !in 1..12) return null
        val lmp = leapMonth(lunarYear)
        if (isLeap && lmp != lunarMonth) return null
        val normalMonthDays = daysInMonth(lunarYear, lunarMonth)
        val maxDayOfThisMonth = if (isLeap) leapDays(lunarYear) else normalMonthDays
        if (lunarDay < 1 || lunarDay > maxDayOfThisMonth) return null
        var offsetDays = 0L
        for (y in START_YEAR until lunarYear) offsetDays += daysInYear(y)
        for (m in 1 until lunarMonth) {
            offsetDays += daysInMonth(lunarYear, m)
            if (lmp == m) offsetDays += leapDays(lunarYear)
        }
        // 闰月在普通月之后：跳到闰月初一需先跨过普通月整月
        if (isLeap) offsetDays += normalMonthDays
        offsetDays += (lunarDay - 1).toLong()
        val result = BASE_CNY.plusDays(offsetDays)
        // 回验一次，确保换算严格自洽
        val back = solarToLunar(result)
        return if (back != null && back.year == lunarYear && back.month == lunarMonth && back.day == lunarDay && back.isLeap == isLeap) result else null
    }

    /** 公历 → 农历。 */
    fun solarToLunar(date: LocalDate): LunarDate? {
        var offsetDays = ChronoUnit.DAYS.between(BASE_CNY, date)
        if (offsetDays < 0) return null
        var y = START_YEAR
        while (y <= END_YEAR) {
            val yd = daysInYear(y)
            if (offsetDays < yd) break
            offsetDays -= yd
            y++
        }
        if (y > END_YEAR) return null
        val lmp = leapMonth(y)
        var m = 1
        var rem = offsetDays.toInt()
        var isLeap = false
        while (m <= 12) {
            val dm = daysInMonth(y, m)
            if (rem < dm) { isLeap = false; break }
            rem -= dm
            if (lmp == m) {
                val ld = leapDays(y)
                if (rem < ld) { isLeap = true; break }
                rem -= ld
            }
            m++
        }
        if (m > 12) return null
        return LunarDate(y, m, rem + 1, isLeap)
    }

    fun qingmingDate(year: Int): LocalDate =
        LocalDate.of(year, 4, if (validYear(year)) QINGMING_DAYS[year - START_YEAR] else 5)

    fun winterSolsticeDate(year: Int): LocalDate =
        LocalDate.of(year, 12, if (validYear(year)) SOLSTICE_DAYS[year - START_YEAR] else 22)
}
