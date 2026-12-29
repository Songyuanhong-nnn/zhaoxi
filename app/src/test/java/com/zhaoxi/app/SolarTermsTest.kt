package com.zhaoxi.app

import com.zhaoxi.app.data.LunarCalendar
import com.zhaoxi.app.data.SolarTerms
import org.junit.Assert.assertEquals
import org.junit.Test

class SolarTermsTest {
    @Test
    fun qingmingAndWinterSolsticeMatchAuthoritativeTables2020To2060() {
        for (y in 2020..2060) {
            val dates = SolarTerms.datesForYear(y)
            assertEquals(24, dates.size)
            assertEquals("清明 $y 不一致", LunarCalendar.qingmingDate(y), SolarTerms.dateOfIndex(y, 4))
            assertEquals("冬至 $y 不一致", LunarCalendar.winterSolsticeDate(y), SolarTerms.dateOfIndex(y, 21))
            // 小寒大寒在 1 月，立春在 2 月，顺序严格递增
            val gregOrder = listOf(22, 23) + (0..21).toList() // 小寒(1月初)→大寒→立春…→冬至(12月)
            for (i in 1 until gregOrder.size) {
                assertEquals(true, dates[gregOrder[i]].isAfter(dates[gregOrder[i - 1]]))
            }
        }
    }
}
