package com.zhaoxi.app

import com.zhaoxi.app.ai.KbOcr
import com.zhaoxi.app.parser.SmartParser
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate

/** v2.9.1：口语拆解时间归属 / 标题清洗 / 置信度分级 / 准考证表格 OCR / 自动去敏。 */
class V291Test {
    private val day = LocalDate.of(2026, 12, 28) // 周一

    private fun parse(s: String) = SmartParser.parse(s, day, 20)

    // ---------------- 时间归属 ----------------

    @Test fun idleAfternoonDoesNotStealTodayTask() {
        val t = parse("今天下午没有什么事，但是今天我需要把论文投出去")
        assertEquals(1, t.size)
        assertEquals("2026-12-28", t[0].date)
        assertTrue("标题应含论文，实际 ${t[0].title}", t[0].title.contains("论文"))
        assertFalse("标题不应含空闲陈述，实际 ${t[0].title}", t[0].title.contains("没有"))
        assertTrue("该句应低置信度，实际 ${t[0].confidence}", t[0].confidence < 70)
        assertFalse(t[0].note.contains("核对")) // 过程话术不在 note 展示
    }

    @Test fun idleClauseDoesNotOverrideTomorrowTask() {
        val a = parse("今天下午没有什么事，但是明天我需要把论文投出去")
        assertEquals(1, a.size)
        assertEquals("2026-12-29", a[0].date)
        assertTrue(a[0].title.contains("论文"))
        assertTrue(a[0].confidence < 70)

        val b = parse("今天下午没什么事，明天我得把论文投出去")
        assertEquals(1, b.size)
        assertEquals("2026-12-29", b[0].date)
        assertTrue(b[0].title.contains("论文"))

        val c = parse("明天没啥安排，不过后天上午九点要考线性代数")
        assertEquals(1, c.size)
        assertEquals("2026-12-30", c[0].date)
        assertEquals("09:00", c[0].time)
        assertTrue(c[0].title.contains("线性代数"))
    }

    // ---------------- 标题清洗 ----------------

    @Test fun labMeetingTitleKeepsLabAndDropsFiller() {
        val t = parse("1月10号的时候需要开一下实验室大组会")
        assertEquals(1, t.size)
        assertEquals("2027-01-10", t[0].date)
        assertEquals("实验室大组会", t[0].title)
        assertTrue("没写时刻应为全天：${t[0].time}", t[0].time == null)
        assertEquals(null, t[0].time) // 不展示补充时刻过程提示
    }

    @Test fun titleCleaningCorpusCases() {
        assertEquals("英语演讲PPT", parse("帮我把英语演讲的PPT改一下")[0].title)
        assertTrue(parse("明天记得提醒我给导师发周报")[0].title.contains("周报"))
        val run = parse("下周三晚上七点跟室友去操场跑步")[0]
        assertEquals("2027-01-06", run.date)
        assertEquals("19:00", run.time)
        assertTrue(run.title.contains("跑步"))
        assertFalse(run.title.contains("室友"))
        val clean = parse("这周末把宿舍大扫除搞一下")[0]
        assertEquals("2027-01-03", clean.date)
        assertFalse(clean.title.contains("搞一下"))
        assertFalse(clean.title.startsWith("把"))
    }

    // ---------------- 模糊时间 / 周末 ----------------

    @Test fun weekendMeansSundayAndIsFlaggedAmbiguous() {
        val t = parse("这周末去超市")
        assertEquals("2027-01-03", t[0].date)
        assertEquals(java.time.DayOfWeek.SUNDAY, LocalDate.parse(t[0].date).dayOfWeek)
        assertTrue("应提示周末口径与核对：${t[0].note}", t[0].note.contains("周日") || t[0].note.contains("核对"))
        val next = parse("下周末回老家")
        assertEquals("2027-01-10", next[0].date)

        // 周日当天说「这周末」= 今天
        val onSunday = SmartParser.parse("这周末去超市", LocalDate.of(2027, 1, 3), 10)
        assertEquals("2027-01-03", onSunday[0].date)
    }

    @Test fun specificWeekdayIsNotFlaggedAsVague() {
        val t = parse("这周六要开一个会议")[0]
        assertEquals("2027-01-02", t.date)
        assertFalse("具体星期几不应提示模糊：${t.note}", t.note.contains("模糊"))
        assertEquals(null, t.time) // 字段为全天，界面不展示过程话术
    }

    @Test fun vagueDateGetsReviewNote() {
        val t = parse("月底前交实验报告")[0]
        assertTrue("模糊月份/月底应有核对或截止说明：${t.note}", t.note.contains("核对") || t.isDeadline)
        val nextWeek = parse("下周三晚上七点开会")[0]
        assertEquals("2027-01-06", nextWeek.date)
        assertTrue("具体星期几+具体时刻应高置信：${nextWeek.confidence}", nextWeek.confidence >= 85)
    }

    // ---------------- 置信度分级 ----------------

    @Test fun confidenceIsCalibratedNotAllHigh() {
        val high = parse("明天下午三点线性代数考试")[0]
        assertTrue(parse("把那个弄一下").isEmpty()) // 无具体宾语的指代句不生成垃圾任务
        val mid = parse("周末去超市")[0]
        assertTrue("明确时间+类型应高置信：${high.confidence}", high.confidence >= 85)
        assertTrue("模糊时间不应 90+：${mid.confidence}", mid.confidence < 88)
        val all = listOf(
            parse("明天下午三点线性代数考试")[0],
            parse("周末去超市")[0],
            parse("这周末去超市")[0],
            parse("今天下午没有什么事，但是今天我需要把论文投出去")[0]
        ).map { it.confidence }
        assertTrue("置信度应拉开档位：$all", all.toSet().size >= 3)
        assertTrue("应存在 85 以下档位：$all", all.any { it < 85 })
    }

    // ---------------- 准考证 OCR ----------------

    private val ticketText = """
        某某师范学院2026-2027学年第一学期期末考试准考证
        学号：2024999999 姓名：张示例 性别：男
        班级：生工2506
        序号 考试时间 考试科目 教室名称 座号 备注
        1 2026-12-21 10:20-12:20 大学物理C 崇文3-305 53
        2 2026-12-22 10:20-12:20 生物化学（1） 弘文1-319 22
        3 2026-12-23 14:00-16:00 微生物学 崇文3-203 11
        4 2026-12-26 08:00-10:00 大学英语III 崇文2-307 27
        5 2026-12-27 16:20-18:20 中国近现代史纲要 崇文3-304 39
        6 2026-12-30 14:00-16:00 线性代数 弘文2-103 11
    """.trimIndent()

    @Test fun examTableRowsParseSubjectPlaceAndSeat() {
        val exams = KbOcr.parseExams(ticketText)
        assertEquals(6, exams.size)
        val first = exams[0]
        assertEquals("大学物理C", first.subject)
        assertEquals("崇文3-305", first.place)
        assertEquals("53", first.seatNo)
        assertEquals("2026-12-21", first.date)
        assertEquals("10:20", first.startTime)
        assertEquals("12:20", first.endTime)
        val bio = exams[1]
        assertEquals("生物化学（1）", bio.subject)
        assertEquals("弘文1-319", bio.place)
        assertEquals("22", bio.seatNo)
        val last = exams[5]
        assertEquals("线性代数", last.subject)
        assertEquals("弘文2-103", last.place)
        assertEquals("11", last.seatNo)
        assertEquals("14:00", last.startTime)
        assertEquals("16:00", last.endTime)
        assertEquals("中国近现代史纲要", exams[4].subject)
        assertEquals("大学英语III", exams[3].subject)
        // 每场都不应带出学号 / 姓名
        exams.forEach { e ->
            assertFalse(e.rawText.contains("2024999999"))
            assertFalse(e.rawText.contains("张示例"))
        }
    }

    @Test fun examRowsHandleNoIndexAndMergedSubjectRoom() {
        val text = "2027-01-08 09:00-11:00 大学英语III崇文2-307 27\n2027-01-09 14:00-16:00 线性代数 弘文2-103 11"
        val exams = KbOcr.parseExamRows(text)
        assertEquals(2, exams.size)
        assertEquals("大学英语III", exams[0].subject)
        assertEquals("崇文2-307", exams[0].place)
        assertEquals("27", exams[0].seatNo)
        assertEquals("线性代数", exams[1].subject)
        assertEquals("弘文2-103", exams[1].place)
        assertEquals("11", exams[1].seatNo)
    }

    @Test fun desensitizeMasksStudentAndPersonalInfo() {
        val masked = KbOcr.desensitize(ticketText)
        assertFalse(masked.contains("2024999999"))
        assertFalse(masked.contains("张示例"))
        assertTrue(masked.contains("学号：[已隐藏]"))
        assertTrue(masked.contains("姓名：[已隐藏]"))
        assertFalse(KbOcr.desensitize("身份证号 320804200001011234").contains("320804200001011234"))
    }

    // ---------------- 口语回归语料（子 Agent 生成） ----------------

    @Test fun colloquialCorpusExpectations() {
        val f = listOf(
            File("src/test/resources/colloquial_corpus.json"),
            File("app/src/test/resources/colloquial_corpus.json")
        ).firstOrNull { it.exists() }
        assertNotNull("colloquial_corpus.json missing", f)
        val arr = JSONArray(f!!.readText(Charsets.UTF_8))
        assertTrue(arr.length() >= 36)
        val failures = mutableListOf<String>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val id = o.optString("id")
            val u = o.optString("utterance")
            val exp = o.optJSONObject("expected") ?: continue
            val today = runCatching { LocalDate.parse(o.optString("today", "2026-12-28")) }.getOrDefault(day)
            val tasks = SmartParser.parse(u, today, 20)
            if (tasks.isEmpty()) { if (!exp.optBoolean("allowEmpty", false)) failures.add("$id 无结果：$u"); continue }
            val title = tasks.joinToString(" / ") { it.title }
            val dates = tasks.map { it.date }.toSet()
            val conf = tasks.minOf { it.confidence }
            if (!exp.isNull("date") && exp.optString("date", "").isNotBlank()) {
                val want = exp.optString("date")
                if (want !in dates) failures.add("$id 日期期望 $want 实际 $dates | $u | title=$title")
            }
            val must = exp.optJSONArray("titleContains")
            if (must != null && must.length() > 0) {
                var hit = false
                for (j in 0 until must.length()) if (title.contains(must.optString(j))) hit = true
                if (!hit) failures.add("$id 标题应含 ${must} 实际 $title | $u")
            }
            val not = exp.optJSONArray("titleMustNotContain")
            if (not != null) for (j in 0 until not.length()) {
                if (title.contains(not.optString(j))) failures.add("$id 标题不应含 ${not.optString(j)} 实际 $title | $u")
            }
            if (exp.optBoolean("hasTime", false) && tasks.all { it.time == null }) failures.add("$id 应有具体时刻，实际全天 | $u")
            if (exp.optBoolean("lowConfidence", false) && conf >= 70) failures.add("$id 期望低置信，实际 $conf | $u | $title")
            if (exp.optBoolean("ambiguous", false)) {
                val flagged = tasks.any { Regex("核对|模糊|补充|请确认|周日").containsMatchIn(it.note) } || tasks.any { it.confidence < 85 }
                if (!flagged) failures.add("$id 模糊时间未提示核对：note=${tasks.map { it.note }} conf=$conf | $u")
            }
        }
        if (failures.isNotEmpty()) {
            throw AssertionError("口语语料 ${failures.size} 处不达预期：\n" + failures.joinToString("\n") { "  - $it" })
        }
    }
}
