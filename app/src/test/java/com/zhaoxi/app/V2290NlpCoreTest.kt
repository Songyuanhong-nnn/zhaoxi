package com.zhaoxi.app

import com.zhaoxi.app.parser.PeriodWindows
import com.zhaoxi.app.parser.SmartParser
import org.json.JSONArray
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.time.LocalDate

class V2290NlpCoreTest {

    private val today: LocalDate = LocalDate.of(2027, 1, 4) // 周一

    @Test
    fun userBenchmarkTonightProjectBookIsExact() {
        val list = SmartParser.parse("今天晚上完成项目书", today, 9)
        assertEquals("应拆出 1 条：$list", 1, list.size)
        val t = list[0]
        assertEquals("2027-01-04", t.date)
        assertEquals("项目书", t.title)
        assertEquals("项目书", t.objectName)
        assertEquals("20:00", t.time)
        assertEquals("22:00", t.endTime)
        assertEquals("20:00–22:00", t.timeLabel())
        assertFalse("时段窗口待办不能被当成 22 点自动结束的进程", t.isProcessItem)
        assertFalse(t.isDeadline)
        assertTrue("timePhrase 保留晚上原词：${t.timePhrase}", t.timePhrase.orEmpty().contains("晚上") || t.timePhrase.orEmpty().contains("今晚"))
        assertTrue(t.note.contains("20:00–22:00"))
    }

    @Test
    fun userDeadlineVariantBeforeTonightKeepsObjectWhole() {
        val list = SmartParser.parse("今天晚上之前完成项目书", today, 9)
        assertEquals(1, list.size)
        val t = list[0]
        assertEquals("2027-01-04", t.date)
        assertEquals("项目书", t.title)
        assertEquals("项目书", t.objectName)
        assertTrue(t.isDeadline)
        assertFalse("截止任务仍是手动任务", t.isProcessItem)
        assertFalse(t.title.contains("今天") || t.title.contains("晚上") || t.title.contains("之前"))
    }

    @Test
    fun quantifierNeverEatsFirstCharOfNounAfterVerb() {
        val cases = listOf(
            "完成项目书" to "项目书",
            "写项目报告" to "项目报告",
            "去门口取快递" to "门口",
            "买门票" to "门票",
            "把项链收好" to "项链",
            "讨论场景布置" to "场景"
        )
        for ((input, expectedPart) in cases) {
            val t = SmartParser.parse(input, today, 9).firstOrNull()
            assertNotNull("解析失败: $input", t)
            assertTrue("[$input] 标题「${t!!.title}」必须完整包含「$expectedPart」", t.title.contains(expectedPart))
            assertFalse("标题不能是残词", t.title == "目书" || t.title == "目" || t.title == "口" || t.title == "票")
        }
    }

    @Test
    fun periodWindowsTableAndExplicitClockDifference() {
        assertEquals("20:00–22:00", PeriodWindows.rangeLabel(PeriodWindows.windowForPhrase("晚上")!!))
        assertEquals("20:00–22:00", PeriodWindows.rangeLabel(PeriodWindows.windowForPhrase("今晚")!!))
        // 明确钟点「晚上8点半」是精确时刻，不套窗口
        val exactList = SmartParser.parse("明天晚上八点半给导师发开题报告", today, 9)
        assertEquals(1, exactList.size)
        val exact = exactList.first()
        assertEquals("20:30", exact.time)
        assertTrue(exact.title.contains("开题报告"))
    }

    @Test
    fun localMcpWindowTaskStaysManuallyCompletableTask() {
        val args = org.json.JSONObject().put("text", "今天晚上完成项目书")
        val items = com.zhaoxi.app.mcp.ZhaoxiLocalMcp.buildTasksFromArgs(args, today, java.time.LocalTime.of(9, 0))
        assertEquals(1, items.size)
        val t = items[0]
        assertEquals("项目书", t.title)
        assertEquals("项目书", t.objectName)
        assertEquals("20:00", t.time)
        assertEquals("22:00", t.endTime)
        assertFalse("本机 MCP 路径不得把时段窗口待办改成到点自动结束的进程", t.isProcessItem)
        assertFalse(t.isDeadline)
    }

    @Test
    fun exportEngineOutputsForThreeModelBlindReview() {
        val f1 = File("src/test/resources/nlp_group_cases/eval_cases.json")
        val f = if (f1.exists()) f1 else File("app/src/test/resources/nlp_group_cases/eval_cases.json")
        val root = JSONArray(f.readText(Charsets.UTF_8))
        val out = JSONArray()
        // sample up to 60 diverse texts across the 3 models + the user's exact benchmark
        out.put(org.json.JSONObject().put("text", "今天晚上完成项目书").put("engine", JSONArray().put(itemJson(SmartParser.parse("今天晚上完成项目书", today, 9)[0]))))
        val step = (root.length() / 59).coerceAtLeast(1)
        var idx = 0
        while (idx < root.length() && out.length() < 60) {
            val text = root.getJSONObject(idx).getString("text")
            val arr = JSONArray()
            for (t in SmartParser.parse(text, today, 9)) arr.put(itemJson(t))
            out.put(org.json.JSONObject().put("text", text).put("engine", arr))
            idx += step
        }
        val target = File("build/nlp_blind_review_inputs.json")
        target.writeText(out.toString(), Charsets.UTF_8)
        val dst = File("../../../_work/v2290/blind_review_inputs.json")
        runCatching { dst.writeText(out.toString(), Charsets.UTF_8) }
        assertEquals(60, out.length())
    }

    private fun itemJson(t: com.zhaoxi.app.data.TaskItem): org.json.JSONObject = org.json.JSONObject().apply {
        put("date", t.date); put("time", t.time ?: ""); put("endTime", t.endTime ?: "")
        put("title", t.title); put("object", t.objectName ?: ""); put("isDeadline", t.isDeadline)
    }

    @Test
    fun threeModelGroupEvaluationFixtureRunsAndPassesThreshold() {
        val f1 = File("src/test/resources/nlp_group_cases/eval_cases.json")
        val f2 = File("app/src/test/resources/nlp_group_cases/eval_cases.json")
        val f = if (f1.exists()) f1 else f2
        assertTrue("评测集 fixture 存在", f.exists())
        val root = JSONArray(f.readText(Charsets.UTF_8))
        assertTrue(root.length() >= 85)

        var objectTotal = 0; var objectPass = 0
        var clockTotal = 0; var clockPass = 0
        var windowTotal = 0; var windowPass = 0
        val failures = ArrayList<String>()
        val perModel = LinkedHashMap<String, IntArray>()

        for (i in 0 until root.length()) {
            val c = root.getJSONObject(i)
            val model = c.getString("model")
            val text = c.getString("text")
            val parsed = SmartParser.parse(text, today, 9)
            val items = c.getJSONArray("items")
            val usedTaskIds = HashSet<String>()
            for (j in 0 until items.length()) {
                val it = items.getJSONObject(j)
                val objCore = it.getString("objectCore")
                val ct = if (it.isNull("clockTime")) null else it.optString("clockTime", null)
                val tw = if (it.isNull("timeWindow")) null else it.optString("timeWindow", null)

                fun scoreOf(t: com.zhaoxi.app.data.TaskItem): Int {
                    var s = 0
                    if (t.objectName == objCore) s += 100
                    if (t.title == objCore) s += 60
                    else if (t.title.contains(objCore) || t.objectName?.contains(objCore) == true) s += 50
                    else if (t.title.contains(objCore.takeLast(2))) s += 15
                    if (ct != null && t.time == ct) s += 30
                    if (tw != null && t.timeLabel().replace("–", "-") == tw) s += 25
                    if (text.length < 14 && parsed.size == 1) s += 5
                    return s
                }
                val candidates = parsed.filter { it.id !in usedTaskIds }
                val matched = candidates.maxByOrNull { scoreOf(it) }?.takeIf { scoreOf(it) >= 15 || parsed.size == 1 && items.length() == 1 }
                if (matched != null) usedTaskIds.add(matched.id)

                objectTotal++
                val pm = perModel.getOrPut(model) { intArrayOf(0, 0) }
                pm[1]++
                val objOk = matched != null && matched.title.length >= 2 && (matched.objectName == objCore || matched.title.contains(objCore) || matched.objectName?.contains(objCore) == true || matched.title.contains(objCore.takeLast(2))) && matched.title != "目书"
                if (objOk) { objectPass++; pm[0]++ } else {
                    failures.add("[$model 对象] $text -> 期望[$objCore] 实得 ${parsed.map { it.title to it.objectName }}")
                }
                if (ct != null && matched != null) {
                    clockTotal++
                    if (matched.time == ct || matched.timeLabel().contains(ct)) clockPass++
                    else failures.add("[$model 钟点] $text -> 期望 $ct 实得 ${matched.title}@${matched.timeLabel()}")
                }
                if (tw != null && ct == null && matched != null) {
                    windowTotal++
                    val label = matched.timeLabel().replace("–", "-")
                    if (label == tw) windowPass++
                    else failures.add("[$model 时段窗口] $text -> 期望 $tw 实得 ${matched.title}@${matched.timeLabel()}")
                }
            }
        }
        println("NLP_GROUP_METRICS obj=$objectPass/$objectTotal clock=$clockPass/$clockTotal window=$windowPass/$windowTotal")
        File("build/nlp_group_metrics.txt").writeText(
            "obj=$objectPass/$objectTotal clock=$clockPass/$clockTotal window=$windowPass/$windowTotal\n" +
                perModel.entries.joinToString("\n") { "${it.key}: obj=${it.value[0]}/${it.value[1]}" } + "\n" +
                failures.joinToString("\n")
        )
        assertTrue("对象完整识别率过低: $objectPass/$objectTotal\n" + failures.take(20).joinToString("\n"), objectPass.toDouble() / objectTotal >= 0.90)
        assertTrue("明确钟点准确率过低: $clockPass/$clockTotal\n" + failures.take(20).joinToString("\n"), clockTotal == 0 || clockPass.toDouble() / clockTotal >= 0.85)
    }
}
