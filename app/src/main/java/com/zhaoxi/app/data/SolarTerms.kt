package com.zhaoxi.app.data

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.cos

/**
 * 二十四节气天文时刻计算（Meeus 低精度太阳视黄经 + 牛顿迭代，精度约 ±15 分钟，按东八区取日期）。
 * 纯 Kotlin / java.time，可在 JVM 单测中与权威节气表逐年对照验证。
 */
object SolarTerms {
    /** 24 节气按一年顺序：0=立春(黄经 315°), 1=雨水(330°), ..., 3=春分(0°), 4=清明(15°), ..., 21=冬至(270°), 22=小寒(285°), 23=大寒(300°)。 */
    val NAMES_ZH: List<String> = listOf(
        "立春", "雨水", "惊蛰", "春分", "清明", "谷雨",
        "立夏", "小满", "芒种", "夏至", "小暑", "大暑",
        "立秋", "处暑", "白露", "秋分", "寒露", "霜降",
        "立冬", "小雪", "大雪", "冬至", "小寒", "大寒"
    )

    /** 每个节气的大致公历（月, 日），作为牛顿迭代初值。 */
    private val APPROX_MD = listOf(
        2 to 4, 2 to 19, 3 to 6, 3 to 21, 4 to 5, 4 to 20,
        5 to 6, 5 to 21, 6 to 6, 6 to 21, 7 to 7, 7 to 23,
        8 to 8, 8 to 23, 9 to 8, 9 to 23, 10 to 8, 10 to 23,
        11 to 7, 11 to 22, 12 to 7, 12 to 22, 1 to 6, 1 to 20
    )

    private val cache = java.util.concurrent.ConcurrentHashMap<Int, List<LocalDate>>()

    fun datesForYear(year: Int): List<LocalDate> = cache.getOrPut(year) {
        NAMES_ZH.indices.map { idx ->
            val (m, d) = APPROX_MD[idx]
            val targetLon = ((idx * 15 + 315) % 360).toDouble()
            // 大寒、小寒落在当年 1 月；立春到冬至也在公历 year 年内
            var jd = julianDayOfEpochMillis(LocalDate.of(year, m, d).atTime(12, 0).atZone(ZoneId.of("Asia/Shanghai")).toInstant().toEpochMilli())
            repeat(5) {
                val lon = apparentSolarLongitude(jd)
                val diff = ((targetLon - lon + 540.0) % 360.0) - 180.0
                jd += diff / 0.98564736
            }
            val epochMs = ((jd - 2440587.5) * 86400000.0).toLong()
            java.time.Instant.ofEpochMilli(epochMs).atZone(ZoneId.of("Asia/Shanghai")).toLocalDate()
        }
    }

    fun dateOfIndex(year: Int, index: Int): LocalDate = datesForYear(year)[index.mod(24)]

    private fun julianDayOfEpochMillis(ms: Long): Double = ms / 86400000.0 + 2440587.5

    private fun norm360(x: Double): Double = ((x % 360.0) + 360.0) % 360.0

    /** 太阳视黄经（度，0..360）。 */
    fun apparentSolarLongitude(jd: Double): Double {
        val t = (jd - 2451545.0) / 36525.0
        val l0 = norm360(280.46646 + 36000.76983 * t + 0.0003032 * t * t)
        val mDeg = norm360(357.52911 + 35999.05029 * t - 0.0001537 * t * t)
        val m = Math.toRadians(mDeg)
        val c = (1.914602 - 0.004817 * t - 0.000014 * t * t) * sin(m) +
            (0.019993 - 0.000101 * t) * sin(2 * m) + 0.000289 * sin(3 * m)
        val trueLon = l0 + c
        val omega = Math.toRadians(125.04 - 1934.136 * t)
        return norm360(trueLon - 0.00569 - 0.00478 * sin(omega))
    }
}
