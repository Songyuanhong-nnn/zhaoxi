package com.zhaoxi.app

import com.zhaoxi.app.data.TownFestival
import com.zhaoxi.app.data.TownTheme
import com.zhaoxi.app.parser.SmartParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** v2.12：休息句不并入任务标题 + 节日主题。 */
class V2120Test {
    @Test fun tonightPaperAndTomorrowRestSplitsCorrectly() {
        val tasks = SmartParser.parse("今天晚上我需要把论文投稿上去，明天休息一天", LocalDate.of(2026, 12, 28), 19)
        assertEquals(1, tasks.size)
        assertEquals("2026-12-28", tasks[0].date)
        assertEquals("论文投稿", tasks[0].title) // v2.14 标题名词化精简
        assertFalse(tasks[0].title.contains("休息"))
        assertFalse(tasks[0].title.contains("明天"))
    }

    @Test fun restVariantsAreDropped() {
        val tasks = SmartParser.parse("明天上午九点开会，后天休息两天，大后天可以歇一天", LocalDate.of(2026, 12, 28), 19)
        assertTrue(tasks.none { it.title.contains("休息") || it.title.contains("歇") })
        assertEquals(1, tasks.size)
    }

    @Test fun festivalThemes() {
        assertEquals(TownTheme.LUNAR_NEW_YEAR, TownFestival.themeFor(LocalDate.of(2027, 2, 6)))
        assertEquals(TownTheme.CHRISTMAS, TownFestival.themeFor(LocalDate.of(2026, 12, 25)))
        assertEquals(TownTheme.EASTER, TownFestival.themeFor(LocalDate.of(2027, 3, 28)))
        assertEquals(TownTheme.NEW_YEAR, TownFestival.themeFor(LocalDate.of(2026, 12, 31)))
        assertEquals(TownTheme.NAADAM, TownFestival.themeFor(LocalDate.of(2026, 7, 15)))
        assertEquals(TownTheme.NONE, TownFestival.themeFor(LocalDate.of(2026, 7, 9)))
        assertEquals(TownTheme.NEW_YEAR, TownFestival.themeFor(LocalDate.of(2026, 1, 1)))
        assertEquals("春节", TownFestival.label(TownTheme.LUNAR_NEW_YEAR)?.first)
    }
}
