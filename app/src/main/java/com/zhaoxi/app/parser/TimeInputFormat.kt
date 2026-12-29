package com.zhaoxi.app.parser

import java.time.LocalDate
import java.time.LocalTime

/**
 * 考试/日程表单里的日期与时间输入格式化（纯 Kotlin，可 JVM 单测）：
 * - 时间免冒号输入：数字键盘输入 1020 → 10:20、930 → 09:30；手动打冒号或粘贴「14：00」同样兼容；
 * - 日期免连字符输入：数字键盘输入 20261221 → 2026-12-21；手动打横线或粘贴「2026年12月21日」同样兼容。
 */
object TimeInputFormat {

    /** 输入过程中的时间格式化（输入框 onValueChange 直接调用）。 */
    fun formatTimeTyping(raw: String): String {
        val fullWidthFixed = raw.replace('：', ':').replace('．', '.').replace('。', '.')
        if (fullWidthFixed.contains(':')) {
            val hPart = fullWidthFixed.substringBefore(':').filter { it.isDigit() }.take(2)
            val mPart = fullWidthFixed.substringAfter(':').filter { it.isDigit() }.take(2)
            return hPart + ":" + mPart
        }
        val digits = fullWidthFixed.filter { it.isDigit() }.take(4)
        return when (digits.length) {
            0 -> ""
            1 -> digits
            2 -> if (digits.toInt() in 0..23) digits else digits // 两位先展示，继续输第 3 位自动补冒号
            3 -> {
                val h = digits.substring(0, 1).toInt().coerceAtMost(23)
                val m = digits.substring(1).toInt().coerceAtMost(59)
                "%02d:%02d".format(h, m)
            }
            else -> {
                val h = digits.substring(0, 2).toInt().coerceIn(0, 23)
                val m = digits.substring(2, 4).toInt().coerceIn(0, 59)
                "%02d:%02d".format(h, m)
            }
        }
    }

    /** 归一为合法 24 小时制 HH:mm（保存时用）；无法解析返回空串。 */
    fun toHmOrBlank(raw: String): String {
        val s = raw.trim().replace('：', ':')
        if (s.isBlank()) return ""
        val digits = s.filter { it.isDigit() }
        val (h, m) = when {
            ':' in s -> {
                val a = s.substringBefore(':').filter { it.isDigit() }.toIntOrNull() ?: return ""
                val b = s.substringAfter(':').takeWhile { it.isDigit() }.toIntOrNull() ?: 0
                a to b
            }
            digits.length == 4 -> (digits.take(2).toIntOrNull() ?: -1) to (digits.takeLast(2).toIntOrNull() ?: -1)
            digits.length == 3 -> (digits.take(1).toIntOrNull() ?: -1) to (digits.takeLast(2).toIntOrNull() ?: -1)
            digits.length in 1..2 -> (digits.toIntOrNull() ?: -1) to 0
            else -> return ""
        }
        if (h !in 0..23 || m !in 0..59) return ""
        return "%02d:%02d".format(h, m)
    }

    /** 日期输入过程格式化：8 位数字自动补 -；已带 - 或中文日期直接规整。 */
    fun formatDateTyping(raw: String): String {
        val s = raw.replace('／', '/').replace('—', '-').replace('－', '-')
        if (s.contains('-')) {
            val parts = s.split('-')
            return parts.joinToString("-") { p -> p.filter { it.isDigit() }.take(4) }.take(10)
        }
        val digits = s.filter { it.isDigit() }.take(8)
        return when {
            digits.length <= 4 -> digits
            digits.length <= 6 -> digits.substring(0, 4) + "-" + digits.substring(4)
            else -> digits.substring(0, 4) + "-" + digits.substring(4, 6) + "-" + digits.substring(6)
        }
    }

    fun toIsoDateOrBlank(raw: String): String {
        val s = raw.trim().replace('年', '-').replace('月', '-').replace("日", "").replace('.', '-').replace('/', '-')
        val m = Regex("(\\d{4})\\D{0,2}(\\d{1,2})\\D{0,2}(\\d{1,2})").find(s) ?: return ""
        return runCatching {
            val d = LocalDate.of(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt())
            "%04d-%02d-%02d".format(d.year, d.monthValue, d.dayOfMonth)
        }.getOrDefault("")
    }
}
