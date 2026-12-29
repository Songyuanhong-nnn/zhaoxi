package com.zhaoxi.app

import com.zhaoxi.app.ai.KbOcr
import com.zhaoxi.app.ai.OcrBoxLine
import com.zhaoxi.app.parser.CourseTextParser
import com.zhaoxi.app.parser.JwcColumnParser
import com.zhaoxi.app.parser.TimeInputFormat
import com.zhaoxi.app.weather.CushionLevel
import com.zhaoxi.app.weather.CushionModel
import com.zhaoxi.app.weather.HourlyPoint
import com.zhaoxi.app.weather.WeatherBundle
import com.zhaoxi.app.weather.WeatherDay
import com.zhaoxi.app.weather.WeatherNow
import com.zhaoxi.app.weather.WeatherService
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

/** v2.16.0：高德云端天气 + 坐垫露水/结霜/残雪模型 + PDF 空格数字考试表 + 课表解析与时间输入。 */
class V2160FeaturesTest {

    private fun hourlyBundle(
        now: LocalDateTime,
        amapNight: String = "",
        amapLive: String = "",
        codeAt: (Int) -> Int = { 0 },
        tempAt: (LocalDateTime) -> Double,
        humAt: (LocalDateTime) -> Int,
        cloud: Int,
        wind: Double,
        snowAt: (LocalDateTime) -> Double = { 0.0 }
    ): WeatherBundle {
        val list = (0 until 30).map { i ->
            val t = now.plusHours(i.toLong())
            val tp = tempAt(t)
            val hm = humAt(t)
            HourlyPoint(
                time = t.toString().take(16), temp = tp, hum = hm,
                dew = CushionModel.dewPointExact(tp, hm.toDouble()),
                precip = 0.0, snow = snowAt(t), cloud = cloud, windKmh = wind, code = codeAt(i)
            )
        }
        val t0 = tempAt(now).toInt()
        val h0 = humAt(now)
        return WeatherBundle(
            city = "南京 · 玄武区", now = WeatherNow(t0, t0, h0, wind.toInt(), 0, amapLive.ifBlank { "晴" }, "☀️"),
            today = WeatherDay(LocalDate.of(2026, 12, 20), 6, -3, 0, "晴", 5, 2), tomorrow = null,
            hours = emptyList(), rainWindow = null, todayMaxHumidity = h0, todayPrecipMm = 0.0,
            dewPoint = WeatherService.dewPointOf(t0, h0), hourly = list, amapLiveText = amapLive, amapNightText = amapNight
        )
    }

    @Test fun dewFormsOnClearCalmNightButNotCloudyWindyNight() {
        val now = LocalDateTime.of(2026, 12, 20, 20, 0)
        // 5°C RH90% 露点约 3.4°，晴朗无风时辐射降温约 3.6°，座面降到 1.4° < 露点 → 结露水
        val clear = hourlyBundle(now, tempAt = { t -> if (t.hour in 9..17) 10.0 else 5.0 }, humAt = { 90 }, cloud = 8, wind = 3.0)
        val c1 = WeatherService.cushion(clear, now)
        assertEquals("晴天少风夜晚应判出露水而非雨水/残雪，实际 ${c1.title}/${c1.detail}", "dew", c1.kind)
        assertTrue("露水只需提醒带纸巾即可", c1.gear.contains("纸"))
        assertTrue(c1.level == CushionLevel.DAMP || c1.level == CushionLevel.SLIGHT)

        // 同样的气温湿度，但阴云密布+大风（长波辐射被云盖回）→ 座面温度接近气温高于露点，不结露水
        val cloudyWindy = hourlyBundle(now, tempAt = { 5.0 }, humAt = { 90 }, cloud = 98, wind = 28.0)
        val c2 = WeatherService.cushion(cloudyWindy, now)
        assertNotEquals("厚云大风阻挡辐射降温时不应误判结露水，实际 ${c2.detail}", "dew", c2.kind)
    }

    @Test fun frostDetectedAndMorningMeltHandled() {
        val now = LocalDateTime.of(2026, 12, 20, 20, 0)
        val frostNight = hourlyBundle(now, tempAt = { t -> if (t.hour in 5..9) -1.2 else -2.5 }, humAt = { 86 }, cloud = 5, wind = 2.0)
        val f1 = WeatherService.cushion(frostNight, now)
        assertEquals("夜间低温近饱和应判出结霜，实际 ${f1.title}/${f1.detail}", "frost", f1.kind)
        assertTrue(f1.advice.contains("纸") || f1.advice.contains("抹布"))

        // 同样夜间结霜，但早晨升到 5°C 霜化水 → 明确提醒擦霜水
        val frostMelt = hourlyBundle(now, tempAt = { t -> if (t.hour in 5..9) 5.0 else -2.5 }, humAt = { 86 }, cloud = 5, wind = 2.0)
        val f2 = WeatherService.cushion(frostMelt, now)
        assertEquals("frost", f2.kind)
        assertTrue(f2.title.contains("化水"))
        assertTrue(f2.gear.contains("抹布") || f2.advice.contains("抹布"))
    }

    @Test fun nightLightSnowMorningResidualVsMelt() {
        val now = LocalDateTime.of(2026, 12, 20, 21, 0)
        val snowAt: (LocalDateTime) -> Double = { t -> if (t.hour in listOf(21, 22, 23, 0, 1, 2)) 0.6 else 0.0 }
        val coldMorning = hourlyBundle(
            now, amapNight = "小雪", codeAt = { i -> val t = now.plusHours(i.toLong()); if (t.hour in listOf(21,22,23,0,1,2)) 71 else 2 },
            tempAt = { t -> if (t.hour in 5..9) -1.2 else -3.0 }, humAt = { 88 }, cloud = 75, wind = 6.0, snowAt = snowAt
        )
        val s1 = WeatherService.cushion(coldMorning, now)
        assertEquals("夜间小雪且清晨零下应有残雪，实际 ${s1.title}/${s1.detail}", "snow", s1.kind)
        assertEquals(CushionLevel.DAMP, s1.level)
        assertTrue(s1.gear.contains("抹布"))

        val warmMorning = hourlyBundle(
            now, amapNight = "小雪", codeAt = { i -> val t = now.plusHours(i.toLong()); if (t.hour in listOf(21,22,23,0,1,2)) 71 else 2 },
            tempAt = { t -> if (t.hour in 5..10) 5.0 else -2.0 }, humAt = { 85 }, cloud = 70, wind = 6.0, snowAt = snowAt
        )
        val s2 = WeatherService.cushion(warmMorning, now)
        assertEquals("夜间小雪清晨升温应判为雪融积水，实际 ${s2.title}/${s2.detail}", "snowmelt", s2.kind)
        assertTrue(s2.gear.contains("抹布"))
    }

    @Test fun coldModerateHumidityWithoutCondensationIsDry() {
        val now = LocalDateTime.of(2026, 12, 20, 20, 0)
        val dryCold = hourlyBundle(now, tempAt = { -4.0 }, humAt = { 48 }, cloud = 30, wind = 14.0)
        val c = WeatherService.cushion(dryCold, now)
        assertEquals("低温干燥无露水无霜无雪应判干爽，实际 ${c.title}/${c.detail}", CushionLevel.DRY, c.level)
        assertEquals("不用带", c.gear)
    }

    // ---------------- PDF 带空格数字 + 多行考试表本地识别 ----------------

    @Test fun pdfSpacedCharacterExamTableAllSixRowsParsedWithDateAndTime() {
        // 与用户 PDF 完全一致的逐字空格版式（学号与姓名替换为测试假值，避免个人信息进仓库）
        val pdfText = """
            某市某某学院2 0 2 6 - 2 0 2 7 学年第一学期期末考试准考证
            学号：9 9 9 9 9 9 9 9 9 9
            姓名：张 三
            性别：男
            班级：测 试 2 5 0 6
            序 号 考试时间 考试科目 教室名称 座号 备注
            1
            2 0 2 6 - 1 2 - 2 1  1 0 :2 0 - 1 2 :2 0
            大学物理C
            崇文3 - 3 0 5
            5 3
            2
            2 0 2 6 - 1 2 - 2 2  1 0 :2 0 - 1 2 :2 0
            生物化学（1 ）
            弘文1 - 3 1 9
            2 2
            3
            2 0 2 6 - 1 2 - 2 3  1 4 :0 0 - 1 6 :0 0
            微生物学
            崇文3 - 2 0 3
            1 1
            4
            2 0 2 6 - 1 2 - 2 6  0 8 :0 0 - 1 0 :0 0
            大学英语Ⅲ
            崇文2 - 3 0 7
            2 7
            5
            2 0 2 6 - 1 2 - 2 7  1 6 :2 0 - 1 8 :2 0
            中国近现代史纲要
            崇文3 - 3 0 4
            3 9
            6
            2 0 2 6 - 1 2 - 3 0  1 4 :0 0 - 1 6 :0 0
            线性代数
            弘文2 - 1 0 3
            1 1
        """.trimIndent()
        val exams = KbOcr.mergeExamCandidates(listOf(KbOcr.parseExamRows(pdfText), KbOcr.parseExams(pdfText)))
        assertEquals("6 行考试应全部拆出，实际 $exams", 6, exams.size)
        val first = exams[0]
        assertEquals("大学物理C", first.subject)
        assertEquals("2026-12-21", first.date)
        assertEquals("10:20", first.startTime)
        assertEquals("12:20", first.endTime)
        assertEquals("崇文3-305", first.place)
        assertEquals("53", first.seatNo)
        assertEquals("生物化学（1）", exams[1].subject)
        assertEquals("弘文1-319", exams[1].place)
        assertEquals("22", exams[1].seatNo)
        assertEquals("14:00", exams[2].startTime)
        assertEquals("16:00", exams[2].endTime)
        assertEquals("2026-12-26", exams[3].date)
        assertEquals("08:00", exams[3].startTime)
        assertEquals("10:00", exams[3].endTime)
        assertEquals("27", exams[3].seatNo)
        assertEquals("16:20", exams[4].startTime)
        assertEquals("18:20", exams[4].endTime)
        assertEquals("39", exams[4].seatNo)
        assertEquals("2026-12-30", exams[5].date)
        assertEquals("弘文2-103", exams[5].place)
        assertEquals("11", exams[5].seatNo)
        // 验证无学号混入
        exams.forEach { assertFalse(it.rawText.contains("9999999999")) }
    }

    @Test fun mergeFillsMissingDateTimeWithoutCrossContaminatingOtherRows() {
        val a = listOf(
            com.zhaoxi.app.data.ExamTicket(id = "a1", subject = "大学物理C", date = "", startTime = "", endTime = "", place = "崇文3-305", seatNo = "53"),
            com.zhaoxi.app.data.ExamTicket(id = "a2", subject = "微生物学", date = "", startTime = "", endTime = "", place = "崇文3-203", seatNo = "11")
        )
        val b = listOf(
            com.zhaoxi.app.data.ExamTicket(id = "b1", subject = "大学物理C", date = "2026-12-21", startTime = "10:20", endTime = "12:20", place = "崇文3-305", seatNo = "53"),
            com.zhaoxi.app.data.ExamTicket(id = "b2", subject = "微生物学", date = "2026-12-23", startTime = "14:00", endTime = "16:00", place = "崇文3-203", seatNo = "11")
        )
        val m = KbOcr.mergeExamCandidates(listOf(a, b))
        assertEquals(2, m.size)
        assertEquals("2026-12-21", m[0].date)
        assertEquals("14:00", m[1].startTime)
    }

    @Test fun timeAndDateTypingWithoutColon() {
        assertEquals("10:20", TimeInputFormat.formatTimeTyping("1020"))
        assertEquals("09:30", TimeInputFormat.formatTimeTyping("930"))
        assertEquals("10:", TimeInputFormat.formatTimeTyping("10:"))
        assertEquals("10:2", TimeInputFormat.formatTimeTyping("10:2"))
        assertEquals("10:20", TimeInputFormat.toHmOrBlank("1020"))
        assertEquals("14:00", TimeInputFormat.toHmOrBlank("14.00"))
        assertEquals("2026-12-21", TimeInputFormat.formatDateTyping("20261221"))
        assertEquals("2026-12-21", TimeInputFormat.toIsoDateOrBlank("2026.12.21"))
    }

    @Test fun awkwardCourseTextMultiWeekdayAndParity() {
        val raw = "周一、周三 第3-4节 微生物酶工程（1-16周单周，长江路校区崇文2-308，王老师）\n周二 第(5-6节) 合成生物学实习 1-8周(双) 弘文1-319"
        val list = CourseTextParser.parse(raw)
        // 周一和周三两门微生物酶工程 + 周二一门合成生物学实习 = 3 条
        assertTrue("多星期应拆成多条，实际 ${list.map { it.name + it.weekday }}", list.any { it.weekday == 1 && it.name.contains("微生物酶工程") })
        assertTrue(list.any { it.weekday == 3 && it.name.contains("微生物酶工程") })
        val mi = list.first { it.weekday == 1 }
        assertEquals(3, mi.startPeriod); assertEquals(4, mi.endPeriod)
        assertTrue("单周周次应展开为奇数周，实际 ${mi.weeks}", mi.weeks.split(',').map { it.toInt() }.all { it % 2 == 1 })
        val wt = list.first { it.weekday == 2 }
        assertEquals(5, wt.startPeriod); assertEquals(6, wt.endPeriod)
        assertTrue(wt.weeks.split(',').map { it.toInt() }.all { it % 2 == 0 })
        assertTrue(wt.place.contains("弘文1-319"))
    }

    @Test fun jwcColumnAnchorParserReconstructsWrappedCourses() {
        fun box(t: String, l: Int, top: Int, w: Int = 90, h: Int = 20) = OcrBoxLine(t, l, top, l + w, top + h)
        // 星期一列中心 x≈160，星期二列中心 x≈280，星期三列中心 x≈400
        val lines = mutableListOf<OcrBoxLine>()
        lines += box("时间段", 10, 100); lines += box("节次", 55, 100)
        lines += box("星期一", 140, 100, 40); lines += box("星期二", 260, 100, 40); lines += box("星期三", 380, 100, 40)
        // 星期二列第一个课程：微生物酶工程 跨两行 + (1-2节) + 1-16周 + 校区教室
        lines += box("微生物酶", 240, 180, 80); lines += box("工程★", 245, 204, 70)
        lines += box("◎(1-2节)", 248, 230, 70)
        lines += box("1-16周", 248, 254, 70)
        lines += box("校区 崇文2-308", 235, 278, 95)
        // 隔行后同一星期二列的第二个课程：合成生物学生产实习(1) + (3-4节) + 3-18周(单)
        lines += box("合成生物", 240, 370, 80); lines += box("学生产实", 240, 394, 80); lines += box("习(1)", 240, 418, 60)
        lines += box("◎(3-4节)", 248, 444, 70)
        lines += box("3-18周(单)", 245, 468, 85)
        lines += box("长江路校区", 245, 492, 80); lines += box("理工楼-201", 245, 515, 80)
        val list = JwcColumnParser.parse(lines)
        val tue = list.filter { it.weekday == 2 }
        assertTrue("星期二应解析出两门课，实际 ${list.map { "${it.weekday}:${it.name}" }}", tue.size >= 2)
        assertEquals("微生物酶工程", tue[0].name)
        assertEquals(1, tue[0].startPeriod); assertEquals(2, tue[0].endPeriod)
        assertEquals("1-16", tue[0].weeks)
        assertTrue(tue[0].place.contains("崇文2-308"))
        val c2 = tue.first { it.name.contains("合成生物学") }
        assertEquals(3, c2.startPeriod); assertEquals(4, c2.endPeriod)
        assertTrue(c2.weeks.split(',').all { it.toIntOrNull()?.let { n -> n % 2 == 1 } == true })
    }

    @Test fun examVisualParserColumnJitterAndSplitTimeBoxes() {
        // 模拟 ML Kit 表格列块乱序：text 把各列拼在一起，但 boxes 坐标正确；同时第 2 行日期和时间分成两个上下小框
        fun b(t: String, l: Int, top: Int, w: Int = 150, h: Int = 26) = OcrBoxLine(t, l, top, l + w, top + h)
        val lines = listOf(
            // 表头 y=100：序号 | 考试时间 | 考试科目 | 教室名称 | 座号
            b("序号", 20, 100, 50), b("考试时间", 170, 100, 120), b("考试科目", 470, 100, 110),
            b("教室名称", 770, 100, 110), b("座号", 1010, 100, 80),
            // 第 1 行（序号与座号轻微错位）
            b("1", 30, 164), b("2026-12-21 10:20-12:20", 110, 162, 260), b("大学物理C", 475, 165, 130),
            b("崇文3-305", 770, 163, 120), b("53", 1030, 166, 50),
            // 第 2 行：日期与时间拆成两个框（cy 相差 16px）
            b("2", 32, 226), b("2026-12-22", 145, 212, 150), b("10:20-12:20", 150, 236, 150),
            b("生物化学（1）", 465, 224, 160), b("弘文1-319", 775, 225, 120), b("22", 1030, 228, 45),
            // 第 3 行
            b("3", 30, 290), b("2026-12-23 14:00-16:00", 110, 288, 260), b("微生物学", 480, 292, 120),
            b("崇文3-203", 770, 290, 120), b("11", 1025, 293, 50)
        )
        val exams = com.zhaoxi.app.parser.ExamVisualParser.parse(lines)
        assertEquals("应正好解析出 3 场而不混入座号垃圾行，实际 $exams", 3, exams.size)
        assertEquals("大学物理C", exams[0].subject)
        assertEquals("生物化学（1）", exams[1].subject)
        assertEquals("2026-12-22", exams[1].date)
        assertEquals("10:20", exams[1].startTime)
        assertEquals("12:20", exams[1].endTime)
        assertEquals("弘文1-319", exams[1].place)
        assertEquals("22", exams[1].seatNo)
        assertEquals("微生物学", exams[2].subject)
        assertEquals("14:00", exams[2].startTime)
    }

    @Test fun realMlkitPdfBoxesYieldExactlySixCleanExams() {
    val realPdfBoxes = listOf(
        OcrBoxLine("某市某某学院2026-2027学年第一学期期末考试准考", 272, 74, 1575, 123),
        OcrBoxLine("学号:9999999999", 247, 257, 554, 289),
        OcrBoxLine("班级: 生工2506", 247, 307, 496, 339),
        OcrBoxLine("|序", 266, 407, 301, 443),
        OcrBoxLine("号", 265, 454, 298, 490),
        OcrBoxLine("1", 277, 513, 288, 537),
        OcrBoxLine("2", 277, 563, 289, 587),
        OcrBoxLine("3", 276, 613, 288, 638),
        OcrBoxLine("4", 276, 663, 289, 688),
        OcrBoxLine("5", 276, 715, 288, 737),
        OcrBoxLine("6", 276, 766, 288, 788),
        OcrBoxLine("考试时闻", 472, 430, 634, 467),
        OcrBoxLine("2026-12- 21 10:20- 12:20", 343, 513, 760, 538),
        OcrBoxLine("2026-12- 22 10:20 - 12:20", 342, 559, 760, 591),
        OcrBoxLine("2026-12-23 14:00-16:00", 343, 613, 760, 638),
        OcrBoxLine("2026-12 - 26 08:00-10:00", 347, 660, 758, 692),
        OcrBoxLine("2026-12 - 27 16:20- 18:20", 350, 711, 760, 743),
        OcrBoxLine("|2026-12 - 30 14:00-16:00", 337, 761, 759, 791),
        OcrBoxLine("证", 899, 141, 948, 186),
        OcrBoxLine("姓名:李某", 787, 257, 990, 289),
        OcrBoxLine("考试科目", 922, 426, 1079, 468),
        OcrBoxLine("大学物理C", 932, 508, 1078, 540),
        OcrBoxLine("生物化学(1)", 901, 560, 1085, 590),
        OcrBoxLine("微生物学", 943, 607, 1065, 641),
        OcrBoxLine("大学英语山", 930, 661, 1084, 690),
        OcrBoxLine("中国近现代史纲要", 882, 711, 1130, 741),
        OcrBoxLine("线性代数", 942, 759, 1066, 790),
        OcrBoxLine("性別:男", 1236, 254, 1369, 291),
        OcrBoxLine("教室名称", 1290, 430, 1454, 467),
        OcrBoxLine("崇文3-305", 1289, 508, 1447, 541),
        OcrBoxLine("HAI-319", 1289, 559, 1447, 589),
        OcrBoxLine("|崇女3-203", 1276, 607, 1457, 641),
        OcrBoxLine("崇文2-307", 1290, 660, 1447, 690),
        OcrBoxLine("崇文3-304", 1289, 709, 1448, 740),
        OcrBoxLine("|弘文2-103", 1274, 759, 1457, 793),
        OcrBoxLine("座号", 1514, 428, 1597, 468),
        OcrBoxLine("53", 1541, 513, 1574, 538),
        OcrBoxLine("22", 1541, 563, 1574, 587),
        OcrBoxLine("11", 1542, 614, 1574, 637),
        OcrBoxLine("27", 1541, 663, 1574, 687),
        OcrBoxLine("39", 1541, 714, 1573, 739),
        OcrBoxLine("11", 1542, 765, 1572, 788),
        OcrBoxLine("备注", 1690, 430, 1769, 467)
    )

        val exams = com.zhaoxi.app.parser.ExamVisualParser.parse(realPdfBoxes)
        assertEquals("真实 ML Kit PDF 框应拆出 6 场考试，实际 " + exams.map { "${it.subject}|${it.date}|${it.place}|${it.seatNo}" }, 6, exams.size)
        assertEquals("大学物理C", exams[0].subject)
        assertEquals("2026-12-21", exams[0].date)
        assertEquals("10:20", exams[0].startTime)
        assertEquals("12:20", exams[0].endTime)
        assertEquals("53", exams[0].seatNo)
        assertEquals("22", exams[1].seatNo)
        assertEquals("2026-12-22", exams[1].date)
        assertTrue("第 2 场科目应是生物化学，实际 ${exams[1].subject}", exams[1].subject.contains("生物化学"))
        assertEquals("14:00", exams[2].startTime)
        assertEquals("16:00", exams[2].endTime)
        assertEquals("2026-12-26", exams[3].date)
        assertEquals("08:00", exams[3].startTime)
        assertEquals("27", exams[3].seatNo)
        assertEquals("39", exams[4].seatNo)
        assertEquals("2026-12-30", exams[5].date)
        assertEquals("14:00", exams[5].startTime)
        assertEquals("16:00", exams[5].endTime)
        assertEquals("11", exams[5].seatNo)
    }

    @Test fun cleanCourseNameKeepsPairedBrackets() {
        assertEquals("生物化学（1）", com.zhaoxi.app.parser.CourseTextParser.cleanCourseName("生物化学（1）"))
        assertEquals("合成生物学实习(1)", com.zhaoxi.app.parser.CourseTextParser.cleanCourseName("合成生物学实习(1)"))
        assertEquals("大学物理", com.zhaoxi.app.parser.CourseTextParser.cleanCourseName("（大学物理"))
    }

    @Test fun pdfGlyphParserMergesSpacedDigitsIntoExactCells() {
        // 模拟 PDF 内部字符间带空格的字形：「2 0 2 6」字间距 1.84pt，字段间距 5pt
        val glyphs = mutableListOf<com.zhaoxi.app.ai.PdfGlyphParser.Glyph>()
        fun addRow(y: Float, cells: List<String>, starts: List<Float>) {
            cells.forEachIndexed { ci, cell ->
                var x = starts[ci]
                for (ch in cell) {
                    if (ch == ' ') { x += 3f; continue }
                    val w = if (ch in '0'..'9' || ch == '-' || ch == ':') 4.16f else 10f
                    glyphs.add(com.zhaoxi.app.ai.PdfGlyphParser.Glyph(ch.toString(), x, y, x + w, y + 10.5f, 0))
                    // PDF 字符间空格推进 1.84pt（下一字形起点再往前 1.84pt 空隙）
                    x += w + 1.84f
                }
            }
        }
        addRow(100f, listOf("考试时间", "考试科目", "教室名称", "座号"), listOf(115f, 310f, 430f, 510f))
        addRow(130f, listOf("2026-12-21 10:20-12:20", "生物化学（1）", "弘文1-319", "22"), listOf(115f, 305f, 430f, 512f))
        val lines = com.zhaoxi.app.ai.PdfGlyphParser.toBoxLines(glyphs)
        println("glyph boxes: " + lines.map { it.text })
        assertTrue(lines.any { it.text == "2026-12-21" } || lines.any { it.text == "2026-12-21 10:20-12:20" })
        assertTrue("科目不应混入教室座号: " + lines.map { it.text }, lines.any { it.text.contains("生物化学") && !it.text.contains("319") })
        assertTrue(lines.any { it.text == "弘文1-319" })
        assertTrue(lines.any { it.text == "22" })
    }

    @Test fun nativePdfLoggedGlyphsRebuildToSixExactExams() {
        val glyphs = mutableListOf<com.zhaoxi.app.ai.PdfGlyphParser.Glyph>()
        fun addG(txt: String, l: Int, top: Int, r: Int, b: Int) {
            glyphs.add(com.zhaoxi.app.ai.PdfGlyphParser.Glyph(txt, l / 3f, top / 3f, r / 3f, b / 3f, 0))
        }
        addG("某市某某学院2", 230, 76, 534, 101)
        addG("0", 542, 76, 563, 101)
        addG("2", 572, 76, 592, 101)
        addG("6", 601, 76, 622, 101)
        addG("-", 630, 76, 647, 101)
        addG("2", 659, 76, 680, 101)
        addG("0", 689, 76, 709, 101)
        addG("2", 718, 76, 739, 101)
        addG("7", 747, 76, 768, 101)
        addG("学年第一学期期末考试准考", 776, 76, 1341, 101)
        addG("证", 763, 132, 808, 158)
        addG("学号：9999999999", 209, 226, 473, 243)
        addG("姓名：李某", 668, 226, 844, 243)
        addG("性别：男", 1051, 226, 1168, 243)
        addG("班级：生工2506", 209, 269, 423, 286)
        addG("序", 225, 354, 259, 374)
        addG("考试时间", 401, 375, 542, 394)
        addG("考试科目", 783, 375, 925, 394)
        addG("教室名称", 1096, 375, 1238, 394)
        addG("座号", 1292, 375, 1361, 394)
        addG("备注", 1436, 375, 1505, 394)
        addG("号", 225, 397, 259, 416)
        addG("1", 234, 441, 246, 457)
        addG("2", 290, 441, 303, 457)
        addG("0", 308, 441, 321, 457)
        addG("2", 326, 441, 339, 457)
        addG("6", 344, 441, 357, 457)
        addG("-", 362, 441, 372, 457)
        addG("1", 378, 441, 390, 457)
        addG("2", 396, 441, 408, 457)
        addG("-", 414, 441, 424, 457)
        addG("2", 430, 441, 442, 457)
        addG("1", 448, 441, 460, 457)
        addG("1", 475, 441, 487, 457)
        addG("0", 493, 441, 505, 457)
        addG(":2", 511, 441, 532, 457)
        addG("0", 538, 441, 550, 457)
        addG("-", 556, 441, 566, 457)
        addG("1", 572, 441, 584, 457)
        addG("2", 590, 441, 602, 457)
        addG(":2", 608, 441, 629, 457)
        addG("0", 635, 441, 647, 457)
        addG("大学物理C", 792, 441, 919, 457)
        addG("崇文3", 1096, 441, 1162, 457)
        addG("-", 1168, 441, 1178, 457)
        addG("3", 1184, 441, 1196, 457)
        addG("0", 1202, 441, 1214, 457)
        addG("5", 1220, 441, 1232, 457)
        addG("5", 1310, 441, 1322, 457)
        addG("3", 1328, 441, 1340, 457)
        addG("2", 234, 484, 246, 500)
        addG("2", 290, 484, 303, 500)
        addG("0", 308, 484, 321, 500)
        addG("2", 326, 484, 339, 500)
        addG("6", 344, 484, 357, 500)
        addG("-", 362, 484, 372, 500)
        addG("1", 378, 484, 390, 500)
        addG("2", 396, 484, 408, 500)
        addG("-", 414, 484, 424, 500)
        addG("2", 430, 484, 442, 500)
        addG("2", 448, 484, 460, 500)
        addG("1", 475, 484, 487, 500)
        addG("0", 493, 484, 505, 500)
        addG(":2", 511, 484, 532, 500)
        addG("0", 538, 484, 550, 500)
        addG("-", 556, 484, 566, 500)
        addG("1", 572, 484, 584, 500)
        addG("2", 590, 484, 602, 500)
        addG(":2", 608, 484, 629, 500)
        addG("0", 635, 484, 647, 500)
        addG("生物化学（1", 765, 484, 912, 500)
        addG("）", 918, 484, 945, 500)
        addG("弘文1", 1096, 484, 1162, 500)
        addG("-", 1168, 484, 1178, 500)
        addG("3", 1184, 484, 1196, 500)
        addG("1", 1202, 484, 1214, 500)
        addG("9", 1220, 484, 1232, 500)
        addG("2", 1310, 484, 1322, 500)
        addG("2", 1328, 484, 1340, 500)
        addG("3", 234, 527, 246, 542)
        addG("2", 290, 527, 303, 542)
        addG("0", 308, 527, 321, 542)
        addG("2", 326, 527, 339, 542)
        addG("6", 344, 527, 357, 542)
        addG("-", 362, 527, 372, 542)
        addG("1", 378, 527, 390, 542)
        addG("2", 396, 527, 408, 542)
        addG("-", 414, 527, 424, 542)
        addG("2", 430, 527, 442, 542)
        addG("3", 448, 527, 460, 542)
        addG("1", 475, 527, 487, 542)
        addG("4", 493, 527, 505, 542)
        addG(":0", 511, 527, 532, 542)
        addG("0", 538, 527, 550, 542)
        addG("-", 556, 527, 566, 542)
        addG("1", 572, 527, 584, 542)
        addG("6", 590, 527, 602, 542)
        addG(":0", 608, 527, 629, 542)
        addG("0", 635, 527, 647, 542)
        addG("微生物学", 801, 527, 909, 542)
        addG("崇文3", 1096, 527, 1162, 542)
        addG("-", 1168, 527, 1178, 542)
        addG("2", 1184, 527, 1196, 542)
        addG("0", 1202, 527, 1214, 542)
        addG("3", 1220, 527, 1232, 542)
        addG("1", 1310, 527, 1322, 542)
        addG("1", 1328, 527, 1340, 542)
        addG("4", 234, 570, 246, 585)
        addG("2", 290, 570, 303, 585)
        addG("0", 308, 570, 321, 585)
        addG("2", 326, 570, 339, 585)
        addG("6", 344, 570, 357, 585)
        addG("-", 362, 570, 372, 585)
        addG("1", 378, 570, 390, 585)
        addG("2", 396, 570, 408, 585)
        addG("-", 414, 570, 424, 585)
        addG("2", 430, 570, 442, 585)
        addG("6", 448, 570, 460, 585)
        addG("0", 475, 570, 487, 585)
        addG("8", 493, 570, 505, 585)
        addG(":0", 511, 570, 532, 585)
        addG("0", 538, 570, 550, 585)
        addG("-", 556, 570, 566, 585)
        addG("1", 572, 570, 584, 585)
        addG("0", 590, 570, 602, 585)
        addG(":0", 608, 570, 629, 585)
        addG("0", 635, 570, 647, 585)
        addG("大学英语Ⅲ", 790, 570, 925, 585)
        addG("崇文2", 1096, 570, 1162, 585)
        addG("-", 1168, 570, 1178, 585)
        addG("3", 1184, 570, 1196, 585)
        addG("0", 1202, 570, 1214, 585)
        addG("7", 1220, 570, 1232, 585)
        addG("2", 1310, 570, 1322, 585)
        addG("7", 1328, 570, 1340, 585)
        addG("5", 234, 612, 246, 628)
        addG("2", 290, 612, 303, 628)
        addG("0", 308, 612, 321, 628)
        addG("2", 326, 612, 339, 628)
        addG("6", 344, 612, 357, 628)
        addG("-", 362, 612, 372, 628)
        addG("1", 378, 612, 390, 628)
        addG("2", 396, 612, 408, 628)
        addG("-", 414, 612, 424, 628)
        addG("2", 430, 612, 442, 628)
        addG("7", 448, 612, 460, 628)
        addG("1", 475, 612, 487, 628)
        addG("6", 493, 612, 505, 628)
        addG(":2", 511, 612, 532, 628)
        addG("0", 538, 612, 550, 628)
        addG("-", 556, 612, 566, 628)
        addG("1", 572, 612, 584, 628)
        addG("8", 590, 612, 602, 628)
        addG(":2", 608, 612, 629, 628)
        addG("0", 635, 612, 647, 628)
        addG("中国近现代史纲要", 747, 612, 963, 628)
        addG("崇文3", 1096, 612, 1162, 628)
        addG("-", 1168, 612, 1178, 628)
        addG("3", 1184, 612, 1196, 628)
        addG("0", 1202, 612, 1214, 628)
        addG("4", 1220, 612, 1232, 628)
        addG("3", 1310, 612, 1322, 628)
        addG("9", 1328, 612, 1340, 628)
        addG("6", 234, 655, 246, 671)
        addG("2", 290, 655, 303, 671)
        addG("0", 308, 655, 321, 671)
        addG("2", 326, 655, 339, 671)
        addG("6", 344, 655, 357, 671)
        addG("-", 362, 655, 372, 671)
        addG("1", 378, 655, 390, 671)
        addG("2", 396, 655, 408, 671)
        addG("-", 414, 655, 424, 671)
        addG("3", 430, 655, 442, 671)
        addG("0", 448, 655, 460, 671)
        addG("1", 475, 655, 487, 671)
        addG("4", 493, 655, 505, 671)
        addG(":0", 511, 655, 532, 671)
        addG("0", 538, 655, 550, 671)
        addG("-", 556, 655, 566, 671)
        addG("1", 572, 655, 584, 671)
        addG("6", 590, 655, 602, 671)
        addG(":0", 608, 655, 629, 671)
        addG("0", 635, 655, 647, 671)
        addG("线性代数", 801, 655, 909, 671)
        addG("弘文2", 1096, 655, 1162, 671)
        addG("-", 1168, 655, 1178, 671)
        addG("1", 1184, 655, 1196, 671)
        addG("0", 1202, 655, 1214, 671)
        addG("3", 1220, 655, 1232, 671)
        addG("1", 1310, 655, 1322, 671)
        addG("1", 1328, 655, 1340, 671)
        val lines = com.zhaoxi.app.ai.PdfGlyphParser.toBoxLines(glyphs)
        val exams = com.zhaoxi.app.parser.ExamVisualParser.parse(lines)
        assertEquals(6, exams.size)
        assertEquals("大学物理C", exams[0].subject)
        assertEquals("2026-12-21", exams[0].date)
        assertEquals("10:20", exams[0].startTime)
        assertEquals("12:20", exams[0].endTime)
        assertEquals("崇文3-305", exams[0].place)
        assertEquals("53", exams[0].seatNo)
        assertEquals("生物化学（1）", exams[1].subject)
        assertEquals("弘文1-319", exams[1].place)
        assertEquals("22", exams[1].seatNo)
        assertEquals("微生物学", exams[2].subject)
        assertEquals("大学英语Ⅲ", exams[3].subject)
        assertEquals("弘文2-103", exams[5].place)
    }

    @Test fun img3LoggedMlkitBoxesParseSixDatesAndSeats() {
        val boxes = listOf(
            OcrBoxLine("序", 250, 72, 300, 123),
            OcrBoxLine("字号", 258, 80, 292, 191),
            OcrBoxLine("号", 250, 142, 300, 185),
            OcrBoxLine("2", 264, 288, 284, 320),
            OcrBoxLine("3", 264, 356, 284, 387),
            OcrBoxLine("4", 263, 425, 285, 457),
            OcrBoxLine("寸5-6", 249, 433, 282, 591),
            OcrBoxLine("|考试时间", 531, 101, 749, 158),
            OcrBoxLine("2026-12-21 10:20-12:20", 354, 218, 924, 251),
            OcrBoxLine("2026-12- 22 10:20-12:20", 369, 283, 924, 326),
            OcrBoxLine("2026-12- 23 14:00-16:00", 367, 352, 924, 393),
            OcrBoxLine("2026-12- 26 08:00-10:00", 370, 420, 924, 461),
            OcrBoxLine("2026-12- 27 16:20-18:20", 369, 488, 924, 531),
            OcrBoxLine("2026-1l2-30 14:00-16:00", 369, 555, 924, 597),
            OcrBoxLine("考试科利目", 1143, 99, 1359, 161),
            OcrBoxLine("大学物理C", 1156, 211, 1356, 256),
            OcrBoxLine("生物化学(1)", 1114, 281, 1366, 327),
            OcrBoxLine("微生物学", 1171, 349, 1338, 392),
            OcrBoxLine("大学英语皿", 1161, 416, 1356, 462),
            OcrBoxLine("中国近现代史纲要", 1086, 488, 1427, 528),
            OcrBoxLine("|线性代数", 1171, 554, 1339, 597),
            OcrBoxLine("教室名称", 1620, 99, 1889, 160),
            OcrBoxLine("崇文3-305", 1643, 214, 1860, 254),
            OcrBoxLine("GAX1-319", 1642, 284, 1860, 324),
            OcrBoxLine("崇文3-203", 1625, 350, 1876, 395),
            OcrBoxLine("崇文2-307", 1643, 420, 1860, 460),
            OcrBoxLine("崇文3-304", 1625, 485, 1874, 529),
            OcrBoxLine("GA2-103", 1642, 556, 1860, 596),
            OcrBoxLine("|座号", 1954, 101, 2059, 157),
            OcrBoxLine("53", 1984, 218, 2034, 251),
            OcrBoxLine("22", 1984, 288, 2034, 320),
            OcrBoxLine("11", 1986, 356, 2030, 388),
            OcrBoxLine("27", 1984, 422, 2032, 456),
            OcrBoxLine("39", 1984, 492, 2033, 525),
            OcrBoxLine("11", 1986, 560, 2030, 592),
            OcrBoxLine("备注", 2187, 105, 2292, 155)
        )
        val exams = com.zhaoxi.app.parser.ExamVisualParser.parse(boxes)
        assertEquals("图3 JPG 应拆出 6 场，实际 $exams", 6, exams.size)
        assertEquals(listOf("53", "22", "11", "27", "39", "11"), exams.map { it.seatNo })
        assertEquals("2026-12-30", exams[5].date)
        assertEquals("14:00", exams[5].startTime)
        assertEquals("16:00", exams[5].endTime)
    }
}
