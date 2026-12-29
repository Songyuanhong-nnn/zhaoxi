package com.zhaoxi.app.ai

/**
 * OCR 离线结果置信度评估（纯 Kotlin、可单测）。
 * ML Kit 中文离线模型部分设备不直接吐字符置信度，因此综合：字段是否齐全/合法 + 关键表单词命中 + 乱码与形近字噪声比例。
 * 规则：score >= THRESHOLD 视为可信，直接用本地结果、绝不消耗 AI 复核次数；
 *       score < THRESHOLD 才允许走「AI 复核」（每用户每月免费 4 次，云端也会强校验这个阈值）。
 */
object OcrConfidence {
    const val THRESHOLD = 0.85f

    private fun isIsoDate(s: String): Boolean {
        if (!s.matches(Regex("^\\d{4}-\\d{2}-\\d{2}$"))) return false
        val y = s.take(4).toIntOrNull() ?: return false
        val m = s.substring(5, 7).toIntOrNull() ?: return false
        val d = s.substring(8, 10).toIntOrNull() ?: return false
        return y in 2020..2100 && m in 1..12 && d in 1..31
    }

    private fun isHm(s: String): Boolean {
        if (!s.matches(Regex("^\\d{2}:\\d{2}$"))) return false
        val h = s.take(2).toIntOrNull() ?: return false
        val m = s.substring(3, 5).toIntOrNull() ?: return false
        return h in 0..23 && m in 0..59
    }

    private fun noiseRatio(text: String): Float {
        val t = text.replace(Regex("\\s+"), "")
        if (t.isEmpty()) return 1f
        // 连续生僻符号/方块替代符 / 数字字母混杂形近噪声（如 1O:3O、2O26 年）
        val weird = t.count { ch -> ch == '�' || ch == '□' || ch == '|' || ch == '~' } * 1.5f
        val confusing = Regex("\\d[Oo][\\dOo:]").findAll(t).count() * 2f
        return ((weird + confusing) / t.length).coerceIn(0f, 1f)
    }

    fun examScore(text: String, subject: String, date: String, startTime: String, place: String, seatNo: String): Float {
        val compact = text.replace(Regex("\\s+"), "")
        if (compact.length < 8) return 0.08f
        var s = 0.10f // 有基础文本量
        val sub = subject.trim()
        if (sub.length in 2..24 && !sub.contains("待补")) s += 0.25f
        if (isIsoDate(date)) s += 0.22f
        if (isHm(startTime)) s += 0.18f
        if (place.isNotBlank() && place.length >= 2) s += 0.10f
        if (seatNo.isNotBlank()) s += 0.05f
        if (listOf("考试", "准考证", "科目", "考场").any { compact.contains(it) }) s += 0.08f
        val nr = noiseRatio(text)
        s -= (nr * 1.5f).coerceAtMost(0.35f)
        // 学号/手机号等超长纯数字混入时间字段会拉低可信度的已由 isHm 保证
        return s.coerceIn(0.03f, 0.99f)
    }

    fun meetingScore(
        text: String,
        hasMeetingNo: Boolean,
        hasTime: Boolean,
        hasLink: Boolean,
        hasTopic: Boolean
    ): Float {
        val compact = text.replace(Regex("\\s+"), "")
        if (compact.length < 6) return 0.06f
        var s = 0.08f
        if (hasMeetingNo) s += 0.30f
        if (hasTime) s += 0.22f
        if (hasLink) s += 0.12f
        if (hasTopic) s += 0.14f
        if (listOf("腾讯会议", "钉钉", "飞书", "Zoom", "会议号", "meeting").any { compact.contains(it, ignoreCase = true) }) s += 0.10f
        s -= (noiseRatio(text) * 1.4f).coerceAtMost(0.35f)
        return s.coerceIn(0.03f, 0.99f)
    }

    fun courseScore(rawText: String, parsedCourseCount: Int): Float {
        if (rawText.isBlank()) return 0.06f
        var s = 0.10f
        when {
            parsedCourseCount >= 5 -> s += 0.45f
            parsedCourseCount >= 3 -> s += 0.36f
            parsedCourseCount >= 1 -> s += 0.22f
        }
        if (Regex("周[一二三四五六日天]|星期[一二三四五六日天]").containsMatchIn(rawText)) s += 0.15f
        if (Regex("第?\\d+\\s*[-~—–]\\s*\\d+\\s*节|\\d+节").containsMatchIn(rawText)) s += 0.15f
        if (listOf("课程", "教室", "老师", "教师", "上课").any { rawText.contains(it) }) s += 0.10f
        s -= (noiseRatio(rawText) * 1.3f).coerceAtMost(0.3f)
        return s.coerceIn(0.03f, 0.99f)
    }

    fun percent(score: Float): Int = (score.coerceIn(0f, 1f) * 100f).toInt()

    /** 发送给云端 AI 复核前的去敏：复用 KbOcr.desensitize 遮姓名/学号/身份证/准考证号标签（保留会议号数字）。 */
    fun sanitizeForAi(rawText: String): String = KbOcr.desensitize(rawText).take(6500)
}
