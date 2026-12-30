package com.zhaoxi.app

import com.zhaoxi.app.ai.KbOcr
import com.zhaoxi.app.data.ExamTicket
import com.zhaoxi.app.data.ExamTimeText
import com.zhaoxi.app.data.HighlightItem
import com.zhaoxi.app.data.ProcessSchedule
import com.zhaoxi.app.data.ScheduleOrdering
import com.zhaoxi.app.data.TaskItem
import com.zhaoxi.app.data.TaskType
import com.zhaoxi.app.data.TodayHighlightPicker
import com.zhaoxi.app.parser.SmartParser
import com.zhaoxi.app.sync.McpSync
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime

class ProcessAndExamTimeTest {

    @Test
    fun parserSeparatesProcessFromTaskAndStoresEndTime() {
        val today = LocalDate.of(2026, 12, 30)
        val proc = SmartParser.parse("今天下午2点到4点开组会", today, 12).first()
        assertTrue(proc.isProcessItem)
        assertEquals("14:00", proc.time)
        assertEquals("16:00", proc.endTime)
        assertEquals("14:00–16:00", proc.timeLabel())

        val task = SmartParser.parse("明天下午3点前交物理作业", today, 12).first()
        assertFalse(task.isProcessItem)
        assertTrue(task.isDeadline)
        assertEquals("15:00 截止", task.timeLabel())

        // 显式进程未写结束时间时按类型默认时长计算（会议 60 分钟）
        val defaultEnd = TaskItem(
            id = "p1", title = "产品碰头会", type = TaskType.MEETING,
            date = "2026-12-30", time = "14:00", itemKind = "process"
        )
        assertEquals("14:00–15:00", defaultEnd.timeLabel())
        assertEquals(LocalDateTime.of(2026, 12, 30, 15, 0), ProcessSchedule.endDateTime(defaultEnd))

        // 跨午夜进程顺延到次日
        val overnight = TaskItem(
            id = "p2", title = "夜间值守", type = TaskType.TASK,
            date = "2026-12-30", time = "22:30", endTime = "02:00", itemKind = "process"
        )
        assertEquals(LocalDateTime.of(2026, 12, 31, 2, 0), ProcessSchedule.endDateTime(overnight))
        assertEquals("22:30–次日 02:00", overnight.timeLabel())
    }

    @Test
    fun expiredProcessIdsOnlyMatchesEndedProcesses() {
        val now = LocalDateTime.of(2026, 12, 30, 10, 0)
        fun p(id: String, st: String, en: String?, done: Boolean = false, kind: String = "process") =
            TaskItem(id = id, title = id, type = TaskType.TASK, date = "2026-12-30", time = st, endTime = en, done = done, itemKind = kind)

        val items = listOf(
            p("justEnded", "09:00", "10:00"),                        // 到点即结束（>=）
            p("stillRunning", "09:30", "10:30"),                     // 进行中不能结束
            p("alreadyDone", "08:00", "09:00", done = true),         // 已结束不重复处理
            p("deadlineTask", "08:00", null, kind = "task")          // 任务再逾期也不自动完成
        )
        assertEquals(listOf("justEnded"), ProcessSchedule.expiredProcessIds(items, now))
    }

    @Test
    fun highlightPickerSeparatesProcessAndTaskSlots() {
        val now = LocalDateTime.of(2026, 12, 28, 17, 50)
        val zone = java.time.ZoneId.systemDefault()
        fun ms(d: LocalDate, hm: String) = LocalDateTime.of(d, java.time.LocalTime.parse(hm)).atZone(zone).toInstant().toEpochMilli()
        val today = now.toLocalDate()
        val cands = listOf(
            HighlightItem("meeting", "周会", "", "会议", ms(today, "17:30"), ms(today, "18:30"), isProcess = true),
            HighlightItem("taskNear", "交报名表", "", "任务", ms(today, "19:20"), ms(today, "20:20"), isProcess = false),
            HighlightItem("procFar", "晚间讲座", "", "任务", ms(today, "20:00"), ms(today, "21:30"), isProcess = true)
        )
        assertTrue(TodayHighlightPicker.isProcessCandidate(cands[2]))
        val (p, t) = TodayHighlightPicker.pick(cands, now)
        assertEquals("meeting", p?.key)
        assertEquals("taskNear", t?.key)
        assertNotEquals(p?.key, t?.key)
    }

    @Test
    fun examTimeTextAndOcrRangeFormatsAreExplicit() {
        assertEquals("从 09:00 到 11:00", ExamTimeText.spoken("09:00", "11:00"))
        assertEquals("从 09:00 起（结束时间待补）", ExamTimeText.spoken("09:00", ""))
        assertEquals("09:00–11:00", ExamTimeText.compact("09:00", "11:00"))
        assertEquals("2026-12-26 · 从 09:00 到 11:00", ExamTimeText.spokenWithDate("2026-12-26", "09:00", "11:00"))
        val e = ExamTicket(id = "e1", subject = "合成生物学", date = "2026-12-26", startTime = "09:00", endTime = "11:00")
        assertEquals("从 09:00 到 11:00", ExamTimeText.of(e))

        assertEquals(Triple("2026-12-26", "09:00", "11:00"), KbOcr.dateTimeOf("2026年12月26日 上午9:00-11:00"))
        assertEquals(Triple("2026-12-26", "14:30", "16:00"), KbOcr.dateTimeOf("2026-12-26 14：30～16：00"))
        assertEquals(Triple("2026-12-26", "14:00", "16:30"), KbOcr.dateTimeOf("2026-12-26 14:00—16:30"))
    }

    @Test
    fun mcpSyncAndTaskStoreRoundTripKindAndEndTime() {
        val t = TaskItem(
            id = "m1", title = "组会", type = TaskType.MEETING,
            date = "2026-12-30", time = "14:00", endTime = "15:30", itemKind = "process"
        )
        val restored = McpSync.taskFromJson(McpSync.taskToJson(t))
        assertEquals("process", restored.itemKind)
        assertEquals("15:30", restored.endTime)
        assertTrue(restored.isProcessItem)

        val storeSrc = File("src/main/java/com/zhaoxi/app/data/TaskStore.kt").readText(Charsets.UTF_8)
        assertTrue(storeSrc.contains("put(\"endTime\", t.endTime ?: JSONObject.NULL)"))
        assertTrue(storeSrc.contains("put(\"itemKind\", t.itemKind)"))
    }

    @Test
    fun uiAndWorkflowGuardsPreventProcessCheckboxAndIosAutoBuild() {
        val todaySrc = File("src/main/java/com/zhaoxi/app/ui/screens/TodayScreen.kt").readText(Charsets.UTF_8)
        assertTrue(todaySrc.contains("if (!tk.isProcessItem) {"))
        assertTrue(todaySrc.contains("到点自动结束，无需勾选"))
        assertTrue(todaySrc.contains("ExamTimeText.of(es.exam)"))

        val stateSrc = File("src/main/java/com/zhaoxi/app/state/ZhaoxiState.kt").readText(Charsets.UTF_8)
        assertTrue(stateSrc.contains("if (current.isProcessItem) return"))
        assertTrue(stateSrc.contains("fun finishExpiredProcesses("))

        val compSrc = File("src/main/java/com/zhaoxi/app/ui/components/TaskComponents.kt").readText(Charsets.UTF_8)
        assertTrue(compSrc.contains("if (task.isProcessItem) {"))
        assertTrue(compSrc.contains("事项性质（决定要不要手动勾选）"))

        val courseSrc = File("src/main/java/com/zhaoxi/app/ui/screens/CourseScreen.kt").readText(Charsets.UTF_8)
        assertTrue(courseSrc.contains("ExamTimeText.spoken"))
        assertTrue(courseSrc.contains("去智能拆解任务 / 进程 ›"))

        val capSrc = File("src/main/java/com/zhaoxi/app/ui/screens/CaptureScreen.kt").readText(Charsets.UTF_8)
        assertTrue(capSrc.contains("去扫准考证 ›"))
        assertTrue(capSrc.contains("ProcessSchedule.KIND_GUIDE_SHORT"))

        val webParser = File("../docs/webapp/parser.js").readBytes()
        val iosParser = File("../ios/Zhaoxi/Web/parser.js").readBytes()
        assertTrue(String(webParser, Charsets.UTF_8).contains("classifyItemKind"))
        assertTrue(webParser.contentEquals(iosParser))
        val webApp = File("../docs/webapp/app.js").readBytes()
        assertTrue(String(webApp, Charsets.UTF_8).contains("autoFinishProcesses"))
        assertTrue(webApp.contentEquals(File("../ios/Zhaoxi/Web/app.js").readBytes()))

        val iosYml = File("../.github/workflows/ios.yml").readText(Charsets.UTF_8)
        assertTrue(iosYml.contains("workflow_dispatch:"))
        assertFalse(iosYml.contains("\n  push:"))
        assertFalse(iosYml.contains("\r\n  push:"))
    }
}
