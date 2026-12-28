package com.zhaoxi.app.data

/** v2.14：额外提前提醒（提前 15 分钟 / 半小时 / 1 小时 / 提前 1 天 等）的解析与文案。 */
object AdvanceReminders {
    private val PRESETS = listOf(10, 15, 30, 60, 120, 720, 1440, 2880)

    private fun cnInt(s: String): Int? {
        val t = s.trim()
        t.toIntOrNull()?.let { return it }
        return when (t) {
            "一" -> 1; "二", "两" -> 2; "三" -> 3; "四" -> 4; "五" -> 5
            "六" -> 6; "七" -> 7; "八" -> 8; "九" -> 9; "十" -> 10
            else -> null
        }
    }

    /** 从原句里提取「提前 X 提醒我」类表达（用于 NLP 拆解），排除主提醒本身。 */
    fun parseFromText(raw: String): List<Int> {
        val out = mutableSetOf<Int>()
        // 提前半小时 / 提前一个半小时
        Regex("""提前\s*(一|1)?\s*个?半小时""").findAll(raw).forEach { m ->
            out.add(if (m.groupValues[1].isEmpty()) 30 else 90)
        }
        // 提前 N 天
        Regex("""提前\s*([0-9]+|一|二|两|三|四|五|六|七)\s*[天日]""").findAll(raw).forEach { m ->
            cnInt(m.groupValues[1])?.let { out.add(it * 1440) }
        }
        // 提前 N 小时（不带半）
        Regex("""提前\s*([0-9]+|一|二|两|三|四|五|六|七|八|九|十)\s*个?(小时|钟头)(?!半)""").findAll(raw).forEach { m ->
            cnInt(m.groupValues[1])?.let { out.add(it * 60) }
        }
        // 提前 N 分钟
        Regex("""提前\s*([0-9]+|十)\s*分钟""").findAll(raw).forEach { m ->
            cnInt(m.groupValues[1])?.let { out.add(it) }
        }
        return out.filter { it in 5..10080 }.distinct().sorted()
    }

    fun labelOf(min: Int): String = when {
        min == 1440 -> "1 天"
        min > 0 && min % 1440 == 0 -> "${min / 1440} 天"
        min >= 60 && min % 60 == 0 -> "${min / 60} 小时"
        min > 60 -> "${min / 60} 小时 ${min % 60} 分"
        else -> "$min 分钟"
    }

    fun shortLabel(min: Int): String = "提前" + labelOf(min).replace(" ", "")

    fun presets(): List<Int> = PRESETS
}
