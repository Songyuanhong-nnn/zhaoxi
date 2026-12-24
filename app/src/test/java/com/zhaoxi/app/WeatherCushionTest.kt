package com.zhaoxi.app

import com.zhaoxi.app.weather.CushionLevel
import com.zhaoxi.app.weather.WeatherBundle
import com.zhaoxi.app.weather.WeatherDay
import com.zhaoxi.app.weather.WeatherNow
import com.zhaoxi.app.weather.WeatherService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** 坐垫返潮判断：露点计算与四档场景。 */
class WeatherCushionTest {

    private fun bundle(
        temp: Int, hum: Int, code: Int, rainProb: Int, precip: Double,
        maxHum: Int = hum, dew: Int? = null
    ): WeatherBundle = WeatherBundle(
        city = "北京",
        now = WeatherNow(temp, temp, hum, 8, code, WeatherService.codeText(code), WeatherService.codeIcon(code)),
        today = WeatherDay(LocalDate.of(2026, 12, 23), temp + 3, temp - 3, code, WeatherService.codeText(code), rainProb, 2),
        tomorrow = null,
        hours = emptyList(),
        rainWindow = null,
        todayMaxHumidity = maxHum,
        todayPrecipMm = precip,
        dewPoint = dew ?: WeatherService.dewPointOf(temp, hum)
    )

    @Test fun dewPointBasics() {
        assertEquals(20, WeatherService.dewPointOf(20, 100))
        val d = WeatherService.dewPointOf(20, 50)
        assertTrue("20°C 50% 露点应约 9°C，实际 $d", d in 8..10)
    }

    @Test fun rainyHighHumidityIsDamp() {
        val c = WeatherService.cushion(bundle(temp = 22, hum = 92, code = 63, rainProb = 85, precip = 6.5))
        assertEquals(CushionLevel.DAMP, c.level)
        assertTrue(c.title.contains("返潮"))
        assertTrue(c.detail.contains("湿度"))
    }

    @Test fun sunnyDryDayIsDry() {
        val c = WeatherService.cushion(bundle(temp = 28, hum = 40, code = 0, rainProb = 5, precip = 0.0))
        assertEquals(CushionLevel.DRY, c.level)
    }

    @Test fun moderateHumidityIsSlight() {
        val c = WeatherService.cushion(bundle(temp = 22, hum = 76, code = 3, rainProb = 40, precip = 0.0))
        assertEquals(CushionLevel.SLIGHT, c.level)
    }

    @Test fun maxHumidityCountsEvenIfNowIsLow() {
        // 现在 60% 但今天最高 95% 且有雨 → 仍判潮
        val c = WeatherService.cushion(bundle(temp = 20, hum = 60, code = 61, rainProb = 80, precip = 3.0, maxHum = 95))
        assertEquals(CushionLevel.DAMP, c.level)
    }
}
