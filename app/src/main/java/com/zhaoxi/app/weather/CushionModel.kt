package com.zhaoxi.app.weather

import java.time.LocalDateTime
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 露天坐垫潮湿 / 露水 / 结霜 / 残雪物理估算模型（纯 Kotlin，可 JVM 单测）。
 *
 * 核心物理思路：
 * 1. 不能只看相对湿度 %：-3°C 的冷空气 RH=85% 时露点只有 -5°C，水滴根本凝不出来；真正决定液态水析出的是「座面温度 Ts 是否低于露点 Td」。
 * 2. 无遮挡坐垫/石凳的表面温度 Ts ≠ 百叶箱气温 T：
 *    - 夜间晴朗少云 + 风小时，座面通过长波辐射向天空散热，Ts 往往比气温低 1～4°C（所以气温高于露点 2°C 时坐垫照样结露水）；
 *    - 多云/有风时辐射冷却弱，Ts 接近气温；
 *    - 白天太阳直晒时 Ts 高于气温，坐垫容易晒干。
 * 3. 结霜 vs 露水：Ts ≤ 0°C 且 Ts ≤ 霜点 Tf（按冰面饱和水汽压计算）时水蒸气直接凝华成白霜。
 *    白霜本身不是液态水，但坐上去用体温把它融化，或早上气温回升后霜化成水，一样会把坐垫和裤子弄湿。
 * 4. 夜间小雪与早晨残雪：统计夜间降雪量（cm 雪深 / 雪天气现象码 / 高德预报夜间小雪）与清晨气温：
 *    - 清晨仍 <1°C → 雪不化，坐垫上有残雪/薄冰，先掸雪再用抹布吸水；
 *    - 清晨回升到 ≥1°C → 雪化成雪水，干纸巾容易擦透，建议带小抹布。
 */
object CushionModel {

    private const val NO_DEW = 999.0

    /** 水面 Magnus 露点（℃），保留 1 位小数精度用于地表判定。 */
    fun dewPointExact(tempC: Double, humidityPct: Double): Double {
        val rh = humidityPct.coerceIn(1.0, 100.0)
        val a = 17.62; val b = 243.12
        val g = ln(rh / 100.0) + (a * tempC) / (b + tempC)
        return (b * g) / (a - g)
    }

    /** 冰面霜点 Tf（℃）：由实际水汽压 e 反解冰面饱和水汽压公式（Magnus over ice）。 */
    fun frostPointExact(tempC: Double, humidityPct: Double): Double {
        val rh = humidityPct.coerceIn(1.0, 100.0)
        // e / es(0) = RH * exp(17.62*T / (243.12+T))（Magnus 无量纲形式）
        val eRatio = (rh / 100.0) * exp(17.62 * tempC / (243.12 + tempC))
        val l = ln(eRatio)
        // 冰面 Magnus 常数 a=22.46, b=272.62
        return (272.62 * l) / (22.46 - l)
    }

    /** 估算露天无遮挡座面温度 Ts。 */
    fun surfaceTemp(hourOfDay: Int, airTemp: Double, cloudPct: Int, windKmh: Double): Double {
        val clearFactor = (1.0 - cloudPct.coerceIn(0, 100) / 100.0).coerceIn(0.0, 1.0)
        return when (hourOfDay) {
            in 21..23, in 0..5 -> {
                val radCool = (0.4 + clearFactor * 3.6) / (1.0 + max(0.0, windKmh - 5.0) / 18.0)
                airTemp - radCool
            }
            in 6..8, in 18..20 -> {
                val radCool = (0.4 + clearFactor * 3.6) / (1.0 + max(0.0, windKmh - 5.0) / 18.0)
                airTemp - radCool * 0.35 + clearFactor * 0.8
            }
            else -> {
                // 9..17 白天太阳加热座面，利于蒸发干燥
                airTemp + clearFactor * 4.5 - 0.4
            }
        }
    }

    private fun ptTime(h: HourlyPoint): LocalDateTime? = runCatching {
        LocalDateTime.parse(h.time.take(16).replace(' ', 'T'))
    }.getOrNull()

    private fun fmt1(v: Double): String = String.format(java.util.Locale.US, "%.1f", v)

    fun evaluate(b: WeatherBundle, now: LocalDateTime = LocalDateTime.now()): CushionAdvice =
        if (b.hourly.isNotEmpty()) evaluateHourly(b, now) else evaluateSummary(b)

    private fun evaluateHourly(b: WeatherBundle, now: LocalDateTime): CushionAdvice {
        val pts = b.hourly.mapNotNull { h -> ptTime(h)?.let { t -> Triple(h, t, java.time.Duration.between(now, t).toMinutes()) } }
            .filter { it.third >= -30 && it.third <= 36 * 60 }
            .sortedBy { it.third }
        if (pts.isEmpty()) return evaluateSummary(b)

        data class P(val h: HourlyPoint, val t: LocalDateTime, val ts: Double, val td: Double, val tf: Double)
        val enriched = pts.map { (h, t) ->
            val td = if (h.dew in -80.0..60.0) h.dew else dewPointExact(h.temp, h.hum.toDouble())
            val ts = surfaceTemp(t.hour, h.temp, h.cloud, h.windKmh)
            P(h, t, ts, td, frostPointExact(h.temp, h.hum.toDouble()))
        }
        val next24 = enriched.filter { it.t.isAfter(now.minusMinutes(1)) }
            .let { l -> if (l.isEmpty()) enriched.take(10) else l.filter { java.time.Duration.between(now, it.t).toHours() <= 24 } }

        // 夜间/清晨窗口：今晚到明早（21~23 点、0~9 点），取未来 18 小时以内
        val nightPts = next24.filter { java.time.Duration.between(now, it.t).toHours() <= 18 && (it.t.hour >= 21 || it.t.hour <= 9) }
            .let { l -> if (l.isEmpty()) next24.take(8) else l }
        val mornPts = nightPts.filter { it.t.hour in 5..9 }.let { l -> if (l.isEmpty()) next24.take(6) else l }

        val dewHours = nightPts.count { it.ts <= it.td + 0.3 }
        val minSpread = (mornPts.ifEmpty { nightPts }).minOf { it.ts - it.td }
        val frostHours = nightPts.count { it.tf <= 0.0 && it.ts <= -0.05 && it.ts <= it.tf + 0.2 }
        val minSurf = nightPts.minOf { it.ts }
        val mornTemp = mornPts.map { it.h.temp }.average().let { if (it.isNaN()) b.now.temp.toDouble() else it }

        val nightSnowCm = nightPts.sumOf { it.h.snow.coerceAtLeast(0.0) }
        val amapSnow = b.amapNightText.contains("雪") || b.amapNightText.contains("霰") ||
            (b.amapLiveText.contains("雪") && (now.hour >= 18 || now.hour <= 8))
        val snowCodeNight = nightPts.any { it.h.code in 71..77 || it.h.code in 85..86 } ||
            (b.now.code in 71..77 || b.now.code in 85..86) && now.hour >= 16

        fun isSnowCode(c: Int) = c in 71..77 || c in 85..86
        val liquidRain12 = next24.take(12).filter { !isSnowCode(it.h.code) && it.h.snow <= 0.01 }.sumOf { it.h.precip.coerceAtLeast(0.0) }
        val rainyNow = b.now.code in 51..67 || b.now.code in 80..84 || b.now.code in 95..99
        val hum = maxOf(b.now.humidity, b.todayMaxHumidity.takeIf { it in 1..100 } ?: b.now.humidity)
        val windNow = b.now.wind
        val humPart = "湿度 ${b.now.humidity}%"

        // 1) 夜间小雪 / 残雪 / 雪后化水
        val snowRelevant = nightSnowCm >= 0.05 || snowCodeNight || amapSnow
        if (snowRelevant && (mornTemp <= 2.5 || minSurf <= 0.5 || b.today.min <= 0)) {
            return if (mornTemp < 1.0) {
                CushionAdvice(
                    CushionLevel.DAMP, 84, "坐垫或有残雪",
                    "$humPart · 夜间雪量约 ${fmt1(nightSnowCm)} cm · 明早约 ${mornTemp.roundToInt()}°（雪难化）",
                    "夜里小雪到早上还没化，坐垫上可能堆着雪或薄冰：先用手/纸巾把雪掸掉，再用小抹布把残水擦干。光带纸巾不够吸水，最好带块干抹布（或先用塑料袋垫着隔离）",
                    kind = "snow", gear = "掸雪+抹布", windowLabel = "今晚至明早"
                )
            } else {
                CushionAdvice(
                    CushionLevel.DAMP, 77, "雪融坐垫会湿",
                    "$humPart · 夜间有降雪 · 明早回升到 ${mornTemp.roundToInt()}°，积雪融化成水",
                    "夜间小雪在早上融化，座面会留一层雪水：纸巾擦容易湿透，带一块干抹布擦一遍再坐最稳妥",
                    kind = "snowmelt", gear = "带小抹布", windowLabel = "明早"
                )
            }
        }

        // 2) 降雨 / 冻雨 / 明水
        if (rainyNow || liquidRain12 >= 1.2 || b.todayPrecipMm >= 2.0 || (b.today.rainProb >= 70 && hum >= 78)) {
            val amt = if (liquidRain12 >= 0.1) "未来12h降水约 ${fmt1(liquidRain12)} mm" else "今天降水约 ${fmt1(b.todayPrecipMm)} mm"
            return CushionAdvice(
                CushionLevel.DAMP, 80, "坐垫会返潮有明水",
                "$humPart · $amt · 露点 ${b.dewPoint}°",
                "下雨或刚停雨时座面会有明水，纸巾一擦就破：带一块干抹布擦一遍最干净，再用纸巾吸干；雨大时骑车前先擦后座的雨水",
                kind = "rain", gear = "带小抹布", windowLabel = "未来 12 小时"
            )
        }

        // 3) 结霜（含早晨霜化水）
        if (frostHours >= 2) {
            val melt = mornTemp >= 1.0
            return CushionAdvice(
                if (melt || frostHours >= 4) CushionLevel.DAMP else CushionLevel.SLIGHT,
                if (melt || frostHours >= 4) 68 else 44,
                if (melt) "结霜后早上化水" else "清晨坐垫会结霜",
                "$humPart · 夜间座面估算最低 ${fmt1(minSurf)}°（低于霜点）· 结霜约 $frostHours 小时",
                if (melt) "夜间水汽在 0° 以下坐垫上凝成白霜，早上回温后霜会化成一摊水：带块干抹布或厚纸巾把霜水擦掉再坐"
                else "夜间少云低温且水汽达到霜点，座面会结一层白霜：早上先用干纸巾/干抹布把白霜掸掉再坐，别让体温把霜化在裤子上",
                kind = "frost", gear = if (melt) "带抹布擦霜" else "带干纸掸霜", windowLabel = "今夜至明早"
            )
        }

        // 4) 露水凝结（座面温度 ≤ 露点）
        if (dewHours >= 2 || minSpread <= 0.25) {
            val heavy = dewHours >= 4 || minSpread <= -0.4
            return CushionAdvice(
                if (heavy) CushionLevel.DAMP else CushionLevel.SLIGHT,
                if (heavy) 64 else 40,
                if (heavy) "清晨坐垫有露水" else "坐垫清晨微潮",
                "$humPart · 夜间露点接近座面温度（最小差 ${fmt1(minSpread)}°，共约 $dewHours 小时凝露）",
                "夜间辐射降温使坐垫表面降到露点以下，空气中的水汽会凝成一层细露水：不用抹布，出门塞一包纸巾，坐下前擦一圈就干",
                kind = "dew", gear = "带纸巾", windowLabel = "清晨"
            )
        }

        // 5) 其他（白天太阳好/干爽，或一般湿度偏高）
        val legacyScore = summaryScore(b.now.temp, hum, b.dewPoint, b.today.rainProb, b.todayPrecipMm, rainyNow, false)
        return when {
            legacyScore >= 30 -> CushionAdvice(
                CushionLevel.SLIGHT, legacyScore, "坐垫有点潮", "$humPart · 露点 ${b.dewPoint}° · 室内阴干较慢",
                "室外表面暂无露水/霜/雪，但空气湿度偏高、擦干后干得慢：可带一小包纸巾备用，离开座位把坐垫立起来", kind = "humid", gear = "可带纸巾"
            )
            else -> CushionAdvice(
                CushionLevel.DRY, legacyScore, "坐垫干爽",
                "$humPart · 露点 ${b.dewPoint}° · 未来 12h 液态雨约 ${fmt1(liquidRain12)} mm（风速 ${windNow} km/h）",
                "座面干爽，不用特意带纸巾或抹布；如座位露天落在树阴下可随手拍一下灰", kind = "dry", gear = "不用带"
            )
        }
    }

    private fun summaryScore(temp: Int, hum: Int, dew: Int, rainProb: Int, precipMm: Double, raining: Boolean, foggy: Boolean): Int {
        val spread = temp - dew
        var score = 0
        score += when {
            hum >= 88 -> 35; hum >= 80 -> 26; hum >= 72 -> 16; hum >= 65 -> 8; else -> 0
        }
        score += when {
            spread <= 2 -> 30; spread <= 4 -> 20; spread <= 6 -> 10; else -> 0
        }
        score += when {
            rainProb >= 70 -> 25; rainProb >= 45 -> 15; rainProb >= 25 -> 6; else -> 0
        }
        score += when {
            precipMm >= 5.0 -> 20; precipMm >= 0.5 -> 12; precipMm > 0.0 -> 5; else -> 0
        }
        if (raining) score += 10
        if (foggy) score += 10
        return score.coerceIn(0, 100)
    }

    /** 无逐小时数据时的摘要兜底（兼容旧缓存与纯指标测试，并补充雪/霜文本判断与带纸巾/抹布结论）。 */
    private fun evaluateSummary(b: WeatherBundle): CushionAdvice {
        val temp = b.now.temp
        val hum = maxOf(b.now.humidity, b.todayMaxHumidity)
        val dew = if (b.dewPoint != 0) b.dewPoint else dewPointExact(temp.toDouble(), hum.toDouble()).roundToInt()
        val spread = temp - dew
        val raining = b.now.code in 51..67 || b.now.code in 80..99
        val foggy = b.now.code == 45 || b.now.code == 48
        val snowText = b.now.text.contains("雪") || b.amapNightText.contains("雪") || b.now.code in 71..77 || b.now.code in 85..86
        val score = summaryScore(temp, hum, dew, b.today.rainProb, b.todayPrecipMm, raining, foggy)

        if (snowText && temp <= 2) {
            return CushionAdvice(
                CushionLevel.DAMP, maxOf(score, 75), "坐垫或有残雪",
                "湿度 $hum% · ${b.now.text} · 当前 ${temp}°",
                "气温在冰点或附近且有雪，座面可能有残雪或薄冰：带块小抹布先掸雪再擦干，纸巾不够吸水",
                kind = "snow", gear = "掸雪+抹布"
            )
        }
        if (!raining && temp <= 1 && hum >= 60 && b.dewPoint >= temp - 3 && b.todayPrecipMm < 0.5) {
            return CushionAdvice(
                CushionLevel.SLIGHT, maxOf(score, 42), "低温防结霜", "湿度 $hum% · 露点 $dew° · 气温 ${temp}°",
                "气温接近 0°，清晨露天座面可能结白霜：带一包干纸巾，坐下前掸掉霜再坐", kind = "frost", gear = "带干纸掸霜"
            )
        }

        val level = when {
            score >= 55 -> CushionLevel.DAMP
            score >= 30 -> CushionLevel.SLIGHT
            else -> CushionLevel.DRY
        }
        val rainText = when {
            b.todayPrecipMm >= 0.5 -> "今天降水约 ${"%.1f".format(b.todayPrecipMm)} mm"
            raining -> "正在下雨"
            b.today.rainProb >= 45 -> "降水概率 ${b.today.rainProb}%"
            else -> "今天基本无雨"
        }
        val detail = "湿度 $hum% · 露点 $dew°（离气温 $spread°） · $rainText"
        return when (level) {
            CushionLevel.DAMP -> CushionAdvice(
                level, score, "坐垫会返潮", detail,
                "座面容易有积水或返潮水：带块干抹布擦一遍最实用（纸巾一擦就破，可带纸巾最后吸干），坐下前先擦后坐",
                kind = "rain", gear = "带小抹布"
            )
            CushionLevel.SLIGHT -> CushionAdvice(
                level, score, "坐垫有点潮", detail,
                "空气湿度偏大，坐垫可能有潮气：带一小包纸巾擦擦表面就行，不用专门带抹布", kind = "humid", gear = "可带纸巾"
            )
            CushionLevel.DRY -> CushionAdvice(
                level, score, "坐垫干爽", detail,
                "座面干爽，纸巾和抹布都不用特意带", kind = "dry", gear = "不用带"
            )
        }
    }
}
