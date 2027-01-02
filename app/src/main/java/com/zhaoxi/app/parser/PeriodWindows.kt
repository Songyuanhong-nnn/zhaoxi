package com.zhaoxi.app.parser

import java.time.LocalTime

/**
 * 中文时段词的「常见时段窗口」模型（v2.29.0）：
 * 区分「明确钟点」（如晚上8点半=20:30，clock=true）与「时段窗口」（如晚上=20:00–22:00，非精确钟点）。
 * 窗口内时间仅代表常见时段范围，不作为「进程到点自动结束」的依据（任务仍为可手动勾选的待办）。
 */
object PeriodWindows {

    data class Window(
        val canonicalKey: String,
        val displayLabel: String,
        val start: LocalTime,
        val end: LocalTime,
        /** 兼容历史排期的代表时间（用于 time 字段起点展示） */
        val representative: LocalTime
    )

    private val WINDOWS: Map<String, Window> = mapOf(
        "凌晨" to Window("凌晨", "凌晨", LocalTime.of(1, 0), LocalTime.of(6, 0), LocalTime.of(6, 0)),
        "早上" to Window("早上", "早上", LocalTime.of(6, 0), LocalTime.of(9, 0), LocalTime.of(9, 0)),
        "早晨" to Window("早上", "早上", LocalTime.of(6, 0), LocalTime.of(9, 0), LocalTime.of(9, 0)),
        "清晨" to Window("早上", "早上", LocalTime.of(6, 0), LocalTime.of(9, 0), LocalTime.of(9, 0)),
        "上午" to Window("上午", "上午", LocalTime.of(9, 0), LocalTime.of(11, 30), LocalTime.of(9, 0)),
        "中午" to Window("中午", "中午", LocalTime.of(12, 0), LocalTime.of(13, 30), LocalTime.of(12, 0)),
        "下午" to Window("下午", "下午", LocalTime.of(13, 30), LocalTime.of(17, 30), LocalTime.of(14, 0)),
        "傍晚" to Window("傍晚", "傍晚", LocalTime.of(17, 30), LocalTime.of(19, 0), LocalTime.of(18, 0)),
        "下班前" to Window("傍晚", "傍晚", LocalTime.of(17, 30), LocalTime.of(19, 0), LocalTime.of(18, 0)),
        "放学前" to Window("傍晚", "傍晚", LocalTime.of(17, 0), LocalTime.of(19, 0), LocalTime.of(17, 0)),
        "晚上" to Window("晚上", "晚上", LocalTime.of(20, 0), LocalTime.of(22, 0), LocalTime.of(20, 0)),
        "夜里" to Window("晚上", "晚上", LocalTime.of(20, 0), LocalTime.of(22, 0), LocalTime.of(20, 0)),
        "晚间" to Window("晚上", "晚上", LocalTime.of(20, 0), LocalTime.of(22, 0), LocalTime.of(20, 0)),
        "睡前" to Window("睡前", "睡前", LocalTime.of(21, 30), LocalTime.of(23, 0), LocalTime.of(22, 30))
    )

    private val ALIASES = mapOf("今晚" to "晚上", "明晚" to "晚上", "今晚" to "晚上", "明晚" to "晚上", "今早" to "早上", "明早" to "早上")

    private fun normalizeKey(phrase: String?): String? {
        val p = phrase?.trim().orEmpty()
        if (p.isEmpty()) return null
        if (p in ALIASES) return ALIASES[p]!!
        if (p in WINDOWS) return WINDOWS[p]!!.canonicalKey
        return null
    }

    fun windowForPhrase(phrase: String?): Window? {
        val k = normalizeKey(phrase) ?: return null
        return WINDOWS.values.first { it.canonicalKey == k }
    }

    fun windowForText(text: String): Window? {
        val rx = Regex("今晚|明晚|今早|明早|凌晨|早上|早晨|清晨|上午|中午|下午|傍晚|晚上|夜里|晚间|睡前|下班前|放学前")
        for (m in rx.findAll(text)) {
            val w = windowForPhrase(m.value)
            if (w != null) return w
        }
        return null
    }

    fun rangeLabel(w: Window): String {
        val fmt = java.time.format.DateTimeFormatter.ofPattern("HH:mm")
        return "${w.start.format(fmt)}–${w.end.format(fmt)}"
    }
}
