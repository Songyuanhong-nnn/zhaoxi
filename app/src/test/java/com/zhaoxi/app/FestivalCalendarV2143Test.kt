package com.zhaoxi.app

import com.zhaoxi.app.data.LunarCalendar
import com.zhaoxi.app.data.TownFestival
import com.zhaoxi.app.data.TownParty
import com.zhaoxi.app.data.TownTheme
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import kotlin.random.Random

/** v2.14.3：22 个中外节日（中国节日 14 个优先）与 2020–2060 精确农历换算。 */
class FestivalCalendarV2143Test {

    @Test fun lunarCalendarMatchesAuthoritativeFestivalDates() {
        val cases = listOf(
            Triple(2024, 1, 1) to "2024-02-10",
            Triple(2025, 1, 1) to "2025-01-29",
            Triple(2026, 1, 1) to "2026-02-17",
            Triple(2027, 1, 1) to "2027-02-06",
            Triple(2028, 1, 1) to "2028-01-26",
            Triple(2029, 1, 1) to "2029-02-13",
            Triple(2030, 1, 1) to "2030-02-03",
            Triple(2026, 1, 15) to "2026-03-03",
            Triple(2027, 1, 15) to "2027-02-20",
            Triple(2026, 5, 5) to "2026-06-19",
            Triple(2027, 5, 5) to "2027-06-09",
            Triple(2026, 7, 7) to "2026-08-19",
            Triple(2026, 8, 15) to "2026-09-25",
            Triple(2025, 8, 15) to "2025-10-06",
            Triple(2027, 8, 15) to "2027-09-15",
            Triple(2026, 9, 9) to "2026-10-18",
            Triple(2025, 12, 8) to "2026-01-26",
            Triple(2026, 12, 8) to "2027-01-15"
        )
        for ((lunar, iso) in cases) {
            val s = LunarCalendar.lunarToSolar(lunar.first, lunar.second, lunar.third)
            assertEquals("农历 ${lunar.first}-${lunar.second}-${lunar.third} 公历不一致", LocalDate.parse(iso), s)
        }
        // 2027 除夕必须是 2月5日（腊月廿九），与国务院放假通知一致
        assertEquals(LocalDate.of(2027, 2, 5), LunarCalendar.lunarToSolar(2027, 1, 1)!!.minusDays(1))
    }

    @Test fun lunarToSolarAndBackRoundTripThousandsOfDays() {
        val start = LocalDate.of(2020, 1, 25)
        val end = LocalDate.of(2061, 1, 1)
        var date = start
        while (date.isBefore(end)) {
            val lunar = LunarCalendar.solarToLunar(date)
            assertNotNull("solarToLunar null for $date", lunar)
            val back = LunarCalendar.lunarToSolar(lunar!!.year, lunar.month, lunar.day, lunar.isLeap)
            assertEquals(date, back)
            date = date.plusDays(1)
        }
    }

    @Test fun invalidLunarDatesReturnNull() {
        assertNull(LunarCalendar.lunarToSolar(2026, 2, 1, isLeap = true)) // 2026 无闰月
        assertNull(LunarCalendar.lunarToSolar(2026, 1, 31)) // 农历每月最多 30 天，第 31 天必返回 null
        assertNull(LunarCalendar.lunarToSolar(2010, 1, 1)) // 超出 2020–2060 范围
        assertNull(LunarCalendar.lunarToSolar(2026, 13, 1))
    }

    @Test fun seventyFiveThemesAllHaveDecorBlessingsAndOccurrences() {
        assertEquals(75, TownFestival.ALL_THEMES.size)
        assertEquals(31, TownFestival.CHINESE_THEMES.size)
        assertEquals(22, TownFestival.WORLD_THEMES.size)
        assertEquals(22, TownFestival.SOLAR_TERM_THEMES.size)
        assertEquals(75, TownFestival.ALL_THEMES.distinct().size)

        val r2026 = TownFestival.rangesForYear(2026)
        val r2027 = TownFestival.rangesForYear(2027)
        for (th in TownFestival.ALL_THEMES) {
            assertTrue(TownParty.hasFestivalDecor(th))
            assertTrue(TownParty.labelShort(th).isNotBlank())
            assertTrue(TownParty.decorDesc(th).length >= 8)
            assertNotNull(TownParty.festivalBlessing(th))
            assertNotNull(TownParty.festivalGreetingTag(th))
            assertNotNull("label missing for $th", TownFestival.label(th))
            assertTrue("主题 $th 未在 2026/2027 出现区间", r2026.any { it.theme == th } && r2027.any { it.theme == th })
        }
        // 中国节日优先级必须全部排在世界节日之前
        val maxChineseIdx = r2026.indexOfLast { it.theme in TownFestival.CHINESE_THEMES }
        val minWorldIdx = r2026.indexOfFirst { it.theme in TownFestival.WORLD_THEMES }
        assertTrue("中国节日必须全部排在世界节日之前", maxChineseIdx < minWorldIdx)
    }

    @Test fun chineseFestivalExactDatesAndPriority() {
        val expect = mapOf(
            "2026-01-26" to TownTheme.LABA,
            "2026-03-03" to TownTheme.LANTERN,
            "2026-04-05" to TownTheme.QINGMING, // 2026 清明 4/5 与复活节主日重叠，中国清明优先
            "2026-05-01" to TownTheme.LABOR_DAY,
            "2026-06-01" to TownTheme.CHILDRENS_DAY,
            "2026-06-19" to TownTheme.DRAGON_BOAT,
            "2026-08-19" to TownTheme.QIXI,
            "2026-09-25" to TownTheme.MID_AUTUMN,
            "2026-10-18" to TownTheme.DOUBLE_NINTH,
            "2026-12-22" to TownTheme.WINTER_SOLSTICE,
            "2026-03-20" to TownTheme.DRAGON_HEAD
        )
        expect.forEach { (iso, th) ->
            assertEquals("日期 $iso 节日不符", th, TownFestival.themeFor(LocalDate.parse(iso)))
        }
        // 龙抬头 2026 农历二月初二精确公历
        val dh = LunarCalendar.lunarToSolar(2026, 2, 2)!!
        assertEquals(TownTheme.DRAGON_HEAD, TownFestival.themeFor(dh))
        // 2026 复活节次日仍有复活节主题（不被清明遮挡消失）
        assertEquals(TownTheme.EASTER, TownFestival.themeFor(LocalDate.of(2026, 4, 6)))
    }

    @Test fun worldFestivalDatesExact() {
        assertEquals(TownTheme.MOTHERS_DAY, TownFestival.themeFor(LocalDate.of(2026, 5, 10)))
        assertEquals(TownTheme.FATHERS_DAY, TownFestival.themeFor(LocalDate.of(2026, 6, 21)))
        assertEquals(TownTheme.THANKSGIVING, TownFestival.themeFor(LocalDate.of(2026, 11, 26)))
        assertEquals(TownTheme.APRIL_FOOLS, TownFestival.themeFor(LocalDate.of(2026, 4, 1)))
        assertEquals(TownTheme.VALENTINE, TownFestival.themeFor(LocalDate.of(2026, 2, 14)))
    }

    @Test fun lunarFestivalsWorkFarBeyondOldThreeYearLimit() {
        // 2035 年春节与中秋也应正确出现（旧版硬编码表只到 2028）
        val cny2035 = LunarCalendar.lunarToSolar(2035, 1, 1)!!
        assertEquals(TownTheme.LUNAR_NEW_YEAR, TownFestival.themeFor(cny2035))
        assertEquals(TownTheme.LUNAR_NEW_YEAR, TownFestival.themeFor(cny2035.minusDays(1))) // 除夕也在春节装饰期
        val mid2035 = LunarCalendar.lunarToSolar(2035, 8, 15)!!
        assertEquals(TownTheme.MID_AUTUMN, TownFestival.themeFor(mid2035))
    }
}

