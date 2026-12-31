package com.zhaoxi.app.town

import kotlin.math.cos
import kotlin.math.sin

/**
 * 小镇真实天气具象化映射与冰雹逃窜运动向量（纯 Kotlin，JVM 可单测）。
 * 输入：WMO 天气 code、中文天气描述、风速 km/h（来自 WeatherService.WeatherNow）。
 * 表现映射：
 * - 下雨/雷雨：2/3 居民撑各色雨伞出行；
 * - 下雪：居民穿厚羽绒服、围围巾戴毛线帽、呼出白气；
 * - 下冰雹：居民双手护头惊慌到处逃跑，空中冰粒坠落、地面冰粒弹跳；
 * - 刮风：具象弯曲风流线、卷起的落叶碎屑、人物飘带被吹向同一风向；
 * - 起雾：多层径向渐变白雾团缓慢漂移叠加，整体远景朦胧。
 */
data class TownWeatherVisual(
    val raining: Boolean = false,
    val storm: Boolean = false,
    val snowing: Boolean = false,
    val hailing: Boolean = false,
    val foggy: Boolean = false,
    val windLevel: Int = 0
) {
    val hasAny: Boolean get() = raining || storm || snowing || hailing || foggy || windLevel >= 1
    val needsUmbrella: Boolean get() = (raining || storm || snowing) && !hailing
    fun umbrellaFor(index: Int): Boolean = needsUmbrella && (index % 3 != 2)
}

object TownWeatherFx {
    fun from(code: Int, text: String, windKmh: Int): TownWeatherVisual {
        val hailing = code == 96 || code == 99 || text.contains("冰雹")
        val snowing = !hailing && (code in 71..77 || code in 85..86 || (text.contains("雪") && !text.contains("冰雹")))
        val raining = !hailing && (code in 51..57 || code in 61..67 || code in 80..82 || code in 95..99 || text.contains("雨"))
        val storm = !hailing && (code in 95..99 || text.contains("雷"))
        val foggy = code == 45 || code == 48 || text.contains("雾") || text.contains("霾")
        var wind = when {
            windKmh >= 62 -> 3
            windKmh >= 39 -> 2
            windKmh >= 20 -> 1
            else -> 0
        }
        if (Regex("狂风|暴风|大风|飓风").containsMatchIn(text)) wind = maxOf(wind, 2)
        return TownWeatherVisual(raining, storm, snowing, hailing, foggy, wind)
    }

    fun weatherTag(v: TownWeatherVisual): String = when {
        v.hailing -> "🧊 冰雹 · 居民护头逃跑"
        v.snowing && v.raining -> "🌨 雨夹雪 · 添衣打伞"
        v.snowing -> "❄️ 下雪 · 穿厚戴帽"
        v.storm -> "⛈ 雷雨 · 撑伞避雨"
        v.raining && v.foggy -> "🌧🌫 雨雾 · 打伞慢行"
        v.raining -> "🌧 下雨 · 居民打伞"
        v.foggy -> "🌫 薄雾 · 路灯提灯照明"
        v.windLevel >= 3 -> "🌪 狂风 · 强风吹卷"
        v.windLevel == 2 -> "💨 大风 · 风吹落叶"
        v.windLevel == 1 -> "🍃 起风 · 风流线吹拂"
        else -> ""
    }

    /**
     * 冰雹下惊慌逃窜方向（单位向量）：方向高频往复变化，让角色朝不同方向乱窜但能留在广场安全范围内。
     */
    fun hailFleeVector(index: Int, nowMs: Long): Pair<Float, Float> {
        val angle = sin(nowMs / 230.0 + index * 2.3) * 2.6 + cos(nowMs / 115.0 + index * 0.7) * 1.4
        return Pair(cos(angle).toFloat(), sin(angle).toFloat())
    }
}
