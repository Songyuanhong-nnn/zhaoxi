package com.zhaoxi.app

import com.zhaoxi.app.data.AppData
import com.zhaoxi.app.data.DataExporter
import com.zhaoxi.app.data.TaskItem
import com.zhaoxi.app.data.TaskStore
import com.zhaoxi.app.data.TaskType
import com.zhaoxi.app.parser.SmartParser
import com.zhaoxi.app.parser.ZhaoxiLexicon
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

/** v2.5.1：词库接入 / 双句拆分回归 / 健康数据持久化 / .ics 日历导出。 */
class V251Test {
    private val day = LocalDate.of(2026, 12, 24)

    @Test fun lexSplitTwoTasksShareDate() {
        val tasks = SmartParser.parse("后天上午8点~10点有近代史考试，下午1点~7点去图书馆", day, 20)
        assertEquals(2, tasks.size)
        assertEquals(TaskType.EXAM, tasks[0].type)
        assertEquals("2026-12-26", tasks[0].date)
        assertEquals(tasks[0].date, tasks[1].date)
        assertTrue("第一件事应保留学科名：${tasks[0].title}", tasks[0].title.contains("近代史"))
        assertTrue("第二件事应保留地点：${tasks[1].title}", tasks[1].title.contains("图书馆"))
        assertFalse("不能把两件事并成一条：${tasks[0].title}", tasks[0].title.contains("图书馆"))
    }

    @Test fun lexiconHasSubjectsPlacesDocs() {
        assertTrue(ZhaoxiLexicon.ALL.size >= 300)
        assertTrue(ZhaoxiLexicon.find("近代史").isNotEmpty())
        assertTrue(ZhaoxiLexicon.find("图书馆").isNotEmpty())
        assertTrue(ZhaoxiLexicon.find("实验报告").isNotEmpty())
    }

    @Test fun healthDataRoundTrip() {
        val data = AppData(
            petChosen = true,
            health = com.zhaoxi.app.data.HealthData(
                watch = "小米手环", steps = 6200, sleepH = 7.5, hr = 68, weight = 62.5,
                water = 750, waterDate = "2026-12-24", remindWater = true, waterEvery = 30, lastWaterAt = 123L, lastSync = "2026-12-24"
            )
        )
        val back = TaskStore.decode(TaskStore.encode(data))
        assertTrue(back.petChosen)
        assertEquals("小米手环", back.health.watch)
        assertEquals(6200, back.health.steps)
        assertEquals(7.5, back.health.sleepH, 0.001)
        assertEquals(68, back.health.hr)
        assertEquals(750, back.health.water)
        assertEquals(true, back.health.remindWater)
        assertEquals(30, back.health.waterEvery)
    }

    @Test fun oldBackupWithoutPetChosenAllowsOneTimePick() {
        val old = TaskStore.encode(AppData(petLocked = true, petChosen = true)).replace("\"petChosen\":true", "\"petChosen\":false")
        val back = TaskStore.decode(old)
        assertFalse(back.petChosen)
        assertTrue(back.petLocked)
    }

    @Test fun icsExportContainsVeventAndAlarm() {
        val data = AppData(
            tasks = listOf(
                TaskItem(id = "t1", title = "近代史考试", type = TaskType.EXAM, date = "2026-12-26", time = "08:00"),
                TaskItem(id = "t2", title = "交实验报告", type = TaskType.HOMEWORK, date = "2026-12-27")
            )
        )
        val ics = DataExporter.buildIcs(data, LocalDateTime.of(2026, 12, 24, 14, 0))
        assertTrue(ics.contains("BEGIN:VCALENDAR"))
        assertTrue(ics.contains("BEGIN:VEVENT"))
        assertTrue(ics.contains("DTSTART;TZID=Asia/Shanghai:20261226T080000"))
        assertTrue(ics.contains("DTSTART;VALUE=DATE:20261227"))
        assertTrue(ics.contains("TRIGGER:-PT30M"))
        assertTrue(ics.contains("SUMMARY:近代史考试"))
        assertEquals(2, Regex("BEGIN:VEVENT").findAll(ics).count())
    }
}
