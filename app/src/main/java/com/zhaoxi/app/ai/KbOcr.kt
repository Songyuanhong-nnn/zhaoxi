package com.zhaoxi.app.ai

import com.zhaoxi.app.data.Course
import com.zhaoxi.app.data.ExamTicket
import com.zhaoxi.app.data.TaskStore
import org.json.JSONArray
import org.json.JSONObject

/**
 * 课表 / 准考证的关键词识别：模型负责「看图→出文字或 JSON」，这里负责把文字稳定地落成结构化课程与考试。
 *
 * 设计原则：
 *  - 敏感信息本地处理：图片在本机先被用户涂抹遮罩（姓名、准考证号、身份证号），只上传遮罩后的位图；
 *  - 关键词兜底：即使模型只返回了纯文本（而不是 JSON），也能按「周次 / 星期 / 节次 / 地点」等关键词拆出来；
 *  - 识别结果可复核：草稿先展示给用户确认，再写入数据层。
 */
object KbOcr {

    /** 课表识别的提示词：只要求输出 JSON 数组。 */
    const val COURSE_PROMPT = """
请从这张课程表图片中提取每一门课程，只输出一个 JSON 数组，不要任何解释或 Markdown 代码块。每个元素格式：
{"name":"课程名","weekday":1,"startPeriod":1,"endPeriod":2,"weeks":"1-16","place":"教室","teacher":""}
要求：
1. weekday 为 1-7（周一=1，周日=7）；startPeriod / endPeriod 为第几节课（1 起，如"1-2节"写作 1 和 2）。
2. 周次写成 "1-16" 或 "1,3,5,7-9"；图中没写周次则留空字符串（表示每周）。
3. 地点、教师若无法辨认留空字符串，不要编造。
4. 同一个格子里的多门课要分别输出。
"""

    /** 准考证关键词提示词（纯文本兜底 + JSON 一起要，避免小模型只吐自然语言）。 */
    const val EXAM_PROMPT = """
请从这张准考证图片中提取考试信息。优先输出一个 JSON 对象：
{"subject":"科目名称","date":"YYYY-MM-DD","startTime":"HH:mm","endTime":"HH:mm","place":"考场","seatNo":"座位号","ticketNo":""}
要求：
1. 日期统一 YYYY-MM-DD；时间 24 小时制 HH:mm；无法确定的字段留空字符串，不要编造。
2. 准考证号（ticketNo）一律留空：本应用不保存、不上传准考证号。
3. 如果无法输出 JSON，就按「科目：… 时间：… 地点：… 座位：…」四行纯文本给出。
"""

    private val WEEKDAY_NAMES = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

    /** 把 "周一" / "星期一" / "礼拜天" / "Mon" 等归一为 1..7。 */
    fun weekdayOf(text: String): Int? {
        val t = text.trim().lowercase()
        WEEKDAY_NAMES.forEachIndexed { i, n -> if (t.contains(n)) return i + 1 }
        val m = Regex("(?:星期|周|礼拜)([一二三四五六日天])").find(text) ?: return null
        val ch = m.groupValues[1]
        return when (ch) {
            "一" -> 1; "二" -> 2; "三" -> 3; "四" -> 4; "五" -> 5; "六" -> 6; else -> 7
        }
    }

    /** 节次：支持 "1-2节"、"3~4"、"第5,6节"、"1-4节"、"7-8" 等写法。 */
    fun periodsOf(text: String): Pair<Int, Int>? {
        val m = Regex("(?:第)?\\s*(\\d{1,2})\\s*(?:[-~—至到,，、]\\s*(\\d{1,2}))?\\s*节").find(text)
        if (m != null) {
            val a = m.groupValues[1].toIntOrNull() ?: return null
            val b = m.groupValues[2].toIntOrNull() ?: a
            if (a in 1..14 && b in a..14) return a to b
        }
        val m2 = Regex("(\\d{1,2})\\s*[-~—]\\s*(\\d{1,2})").find(text)
        if (m2 != null) {
            val a = m2.groupValues[1].toIntOrNull() ?: return null
            val b = m2.groupValues[2].toIntOrNull() ?: return null
            if (a in 1..14 && b in a..14) return a to b
        }
        return null
    }

    /** 周次：支持 "1-16周"、"1,3,5周"、"单周"、"双周"、"1-8周,10-16周"。 */
    fun weeksOf(text: String): String {
        val parts = mutableListOf<String>()
        Regex("(\\d{1,2})\\s*[-~—]\\s*(\\d{1,2})\\s*周").findAll(text).forEach { parts.add("${it.groupValues[1]}-${it.groupValues[2]}") }
        Regex("(\\d{1,2}(?:\\s*[,，、]\\s*\\d{1,2})+)\\s*周").findAll(text).forEach { m ->
            m.groupValues[1].split(',', '，', '、').map { it.trim() }.filter { it.isNotEmpty() }.forEach { parts.add(it) }
        }
        if (parts.isEmpty()) {
            Regex("第?\\s*(\\d{1,2})\\s*周").findAll(text).forEach { parts.add(it.groupValues[1]) }
        }
        if (parts.isEmpty() && text.contains("单周")) return "1,3,5,7,9,11,13,15"
        if (parts.isEmpty() && text.contains("双周")) return "2,4,6,8,10,12,14,16"
        return parts.distinct().joinToString(",")
    }


    /** JSON 里的周次可能是 "1-16" 也可能是 "单周 / 1-16周"：统一归一。 */
    private fun normalizeWeeks(raw: String): String {
        if (raw.isBlank()) return ""
        if (raw.contains("单周") || raw.contains("双周") || raw.contains("周")) return weeksOf(raw)
        return raw
    }

    /** 解析模型返回的课程 JSON 数组；容忍 ```json 包裹与前后说明文字。 */
    fun parseCourses(raw: String): List<Course> {
        val a = raw.indexOf('[')
        val b = raw.lastIndexOf(']')
        if (a < 0 || b <= a) return emptyList()
        val out = mutableListOf<Course>()
        runCatching {
            val arr = JSONArray(raw.substring(a, b + 1))
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val name = o.optString("name", "").trim()
                if (name.isBlank()) continue
                val wd = o.optInt("weekday", 0).let { if (it in 1..7) it else weekdayOf(o.optString("weekday", "")) ?: 1 }
                // 模型可能把节次写成数字，也可能写成 "5-6节"：两种都接住
                val spRaw = o.opt("startPeriod")
                val epRaw = o.opt("endPeriod")
                val pair: Pair<Int, Int> = if (spRaw is Number) {
                    val a = spRaw.toInt()
                    a to ((epRaw as? Number)?.toInt() ?: a)
                } else {
                    periodsOf("${spRaw}节") ?: periodsOf("${epRaw}") ?: (1 to 2)
                }
                val sp = pair.first.coerceIn(1, 12)
                val ep = pair.second.coerceIn(sp, 12)
                out.add(
                    Course(
                        id = TaskStore.newId("c"), name = name.take(20), weekday = wd,
                        startPeriod = sp, endPeriod = ep,
                        weeks = normalizeWeeks(o.optString("weeks", "").trim()),
                        place = o.optString("place", "").trim().take(20),
                        teacher = o.optString("teacher", "").trim().take(12),
                        kind = if (name.contains("实验")) "实验" else "讲课"
                    )
                )
            }
        }
        return out
    }

    /**
     * 纯文本行兜底：一行里同时出现「星期信息」和「节次」时，按关键词切出课程名与地点。
     * 例：「高等数学 周一 1-2节 1-16周 理工楼302 张老师」。
     */
    fun parseCoursesFromLines(raw: String): List<Course> {
        val out = mutableListOf<Course>()
        raw.lines().map { it.trim() }.filter { it.length in 4..80 }.forEach { line ->
            val wd = weekdayOf(line) ?: return@forEach
            val (sp, ep) = periodsOf(line) ?: return@forEach
            val weeks = weeksOf(line)
            val place = Regex("(?:地点|教室|教室[:：]?)?\\s*([\\u4e00-\\u9fa5A-Za-z0-9]+(?:楼|教室|馆|室|中心)[A-Za-z0-9-]*)").find(line)?.groupValues?.get(1).orEmpty()
            val name = line
                .replace(Regex("(?:星期|周|礼拜)[一二三四五六日天]"), " ")
                .replace(Regex("(?:第)?\\s*\\d{1,2}\\s*(?:[-~—至到,，、]\\s*\\d{1,2})?\\s*节"), " ")
                .replace(Regex("\\d{1,2}(?:\\s*[-~—]\\s*\\d{1,2})?(?:\\s*[,，、]\\s*\\d{1,2})*\\s*周"), " ")
                .replace(Regex("(?:单周|双周)"), " ")
                .replace(Regex("\\s+"), " ").trim()
                .substringBefore(place).trim().ifBlank { line.take(10) }
            if (name.isNotBlank()) {
                out.add(
                    Course(
                        id = TaskStore.newId("c"), name = name.take(20), weekday = wd,
                        startPeriod = sp, endPeriod = ep, weeks = weeks, place = place.take(20)
                    )
                )
            }
        }
        return out
    }

    /** 统一入口：先 JSON 后行兜底。 */
    fun coursesFrom(raw: String): List<Course> =
        parseCourses(raw).ifEmpty { parseCoursesFromLines(raw) }

    /**
     * 考试纯文本兜底：从含「科目 / 时间 / 地点 / 座位」关键词的多行文本里抽取。
     * 准考证号与身份证号一律清空，避免把敏感信息写进本地库。
     */
    fun parseExamFromKeywords(raw: String): ExamTicket? {
        fun field(vararg keys: String): String {
            for (k in keys) {
                val m = Regex("(?:$k)\\s*[:：]\\s*([^\\n，,；;]+)").find(raw)
                if (m != null) return m.groupValues[1].trim()
            }
            return ""
        }
        val subject = field("科目", "考试科目", "课程名称", "名称").ifBlank { "" }
        val time = field("时间", "考试时间", "日期")
        val place = field("地点", "考场", "考试地点")
        val seat = field("座位", "座位号", "座号")
        val start = Regex("(\\d{1,2})\\s*[:：]\\s*(\\d{2})").find(time)?.let {
            "%02d:%02d".format(it.groupValues[1].toInt(), it.groupValues[2].toInt())
        }.orEmpty()
        val end = Regex("(\\d{1,2})\\s*[:：]\\s*(\\d{2})").findAll(time).map {
            "%02d:%02d".format(it.groupValues[1].toInt(), it.groupValues[2].toInt())
        }.toList().getOrNull(1).orEmpty()
        val date = Regex("(\\d{4})\\D{0,2}(\\d{1,2})\\D{0,2}(\\d{1,2})").find(time)?.let {
            "%04d-%02d-%02d".format(it.groupValues[1].toInt(), it.groupValues[2].toInt(), it.groupValues[3].toInt())
        }.orEmpty()
        if (subject.isBlank() && place.isBlank() && date.isBlank()) return null
        return ExamTicket(
            id = TaskStore.newId("e"), subject = subject.take(20), date = date,
            startTime = start, endTime = end, place = place.take(20), seatNo = seat.take(12), ticketNo = ""
        )
    }
}
