package com.zhaoxi.app

import com.zhaoxi.app.data.AppData
import com.zhaoxi.app.data.Course
import com.zhaoxi.app.data.ExamTicket
import com.zhaoxi.app.remote.RemoteProtocol
import com.zhaoxi.app.state.Agenda
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** v2.7.6：课表 / 考试投影到日历与今天 + 手机远控协议。 */
class V276AgendaRemoteTest {

    private fun course(id: String, name: String, weekday: Int, sp: Int, ep: Int, weeks: String = "") =
        Course(id = id, name = name, weekday = weekday, startPeriod = sp, endPeriod = ep, weeks = weeks, place = "理工楼302", teacher = "王老师")

    @Test fun coursesProjectOntoWeekdayWithTermWeeks() {
        // 2026-09-07 是周一
        val data = AppData(
            termStart = "2026-09-07",
            courses = listOf(
                course("c1", "高等数学", 1, 1, 2, "1-16"),
                course("c2", "大学英语", 3, 3, 4, "2-16"),
                course("c3", "实验课", 1, 5, 5, "3")
            )
        )
        val week1Mon = Agenda.coursesOn(data, LocalDate.of(2026, 9, 7))
        assertEquals("第 1 周周一只有高数（大学英语 2-16 周、实验课第 3 周）", 1, week1Mon.size)
        assertEquals("高等数学", week1Mon[0].course.name)
        assertEquals("08:30", week1Mon[0].startTime)
        assertEquals("10:05", week1Mon[0].endTime)
        assertEquals("第1-2节", week1Mon[0].periodLabel)

        val week2Wed = Agenda.coursesOn(data, LocalDate.of(2026, 9, 16))
        assertEquals(1, week2Wed.size)
        assertEquals("大学英语", week2Wed[0].course.name)
        assertEquals("第2教学周", 2, week2Wed[0].week)
        assertEquals("10:25", week2Wed[0].startTime)
        assertEquals("12:00", week2Wed[0].endTime)

        val week3Mon = Agenda.coursesOn(data, LocalDate.of(2026, 9, 21))
        assertEquals("第 3 周周一两门课，按开始时间排", listOf("高等数学", "实验课"), week3Mon.map { it.course.name })
        assertEquals("第5节", week3Mon[1].periodLabel)
        assertEquals("14:00", week3Mon[1].startTime)
        assertEquals("14:45", week3Mon[1].endTime)

        assertTrue("第 17 周已超出 1-16 周", Agenda.coursesOn(data, LocalDate.of(2027, 1, 11)).isEmpty())
        assertTrue("周六没课", Agenda.coursesOn(data, LocalDate.of(2026, 9, 12)).isEmpty())
    }

    @Test fun termStartEdges() {
        val course = course("c1", "高等数学", 1, 1, 2, "3-16")
        // 未设置学期开始日：不按周次过滤，按星期显示
        val none = AppData(courses = listOf(course))
        assertEquals(1, Agenda.coursesOn(none, LocalDate.of(2026, 9, 7)).size)
        assertEquals(-1, Agenda.weekOf(none, LocalDate.of(2026, 9, 7)))
        // 开学之前：不在学期内，没有课
        val before = AppData(termStart = "2026-09-07", courses = listOf(course))
        assertEquals(0, Agenda.weekOf(before, LocalDate.of(2026, 9, 1)))
        assertTrue(Agenda.coursesOn(before, LocalDate.of(2026, 8, 31)).isEmpty())
        // 学期开始日不是周一时，按所在周的周一算第 1 周
        val midweek = AppData(termStart = "2026-09-09", courses = listOf(course("c", "课", 1, 1, 2, "1")))
        assertEquals(1, Agenda.weekOf(midweek, LocalDate.of(2026, 9, 7)))
    }

    @Test fun examsProjectOntoDateAndNormalizeTime() {
        val data = AppData(
            exams = listOf(
                ExamTicket(id = "e1", subject = "大学英语", date = "2026-12-26", startTime = "9:00", endTime = "11:00", place = "教A302", seatNo = "12"),
                ExamTicket(id = "e2", subject = "近代史", date = "2026-12-26", startTime = "14:00", endTime = "16:00", place = "理工201"),
                ExamTicket(id = "e3", subject = "没有日期", date = "", startTime = "08:00"),
                ExamTicket(id = "e4", subject = "高数", date = "2026-12-27", startTime = "8:30", endTime = "10:30")
            )
        )
        val day = LocalDate.of(2026, 12, 26)
        val list = Agenda.examsOn(data, day)
        assertEquals(2, list.size)
        assertEquals("9:00 规范成 09:00 且排在 14:00 前", listOf("大学英语", "近代史"), list.map { it.exam.subject })
        assertEquals("09:00", list[0].startTime)
        assertEquals("11:00", list[0].endTime)

        val next = Agenda.examsOn(data, LocalDate.of(2026, 12, 27))
        assertEquals(1, next.size)
        assertEquals("08:30", next[0].startTime)

        assertTrue("没有日期的准考证不进日历", Agenda.examsOn(data, LocalDate.of(2026, 12, 25)).isEmpty())
    }

    @Test fun timeNormalizationAndDuration() {
        assertEquals("08:00", Agenda.normalizeTime("8:00"))
        assertEquals("08:00", Agenda.normalizeTime("08：00"))
        assertEquals("08:30", Agenda.normalizeTime("8点30"))
        assertEquals("", Agenda.normalizeTime("abc"))
        assertEquals("", Agenda.normalizeTime("25:00"))
        assertEquals("00:10", Agenda.addMinutes("23:50", 20))
        assertEquals("09:15", Agenda.addMinutes("08:30", 45))
    }

    @Test fun hasFixedOnMarksDates() {
        val data = AppData(
            termStart = "2026-09-07",
            courses = listOf(course("c1", "高等数学", 1, 1, 2, "1-16")),
            exams = listOf(ExamTicket(id = "e1", subject = "英语", date = "2026-09-09", startTime = "09:00"))
        )
        assertTrue(Agenda.hasFixedOn(data, LocalDate.of(2026, 9, 7)))
        assertTrue(Agenda.hasFixedOn(data, LocalDate.of(2026, 9, 9)))
        assertFalse(Agenda.hasFixedOn(data, LocalDate.of(2026, 9, 8)))
        assertFalse(Agenda.hasFixedOn(data, LocalDate.of(2027, 1, 11)))
    }

    @Test fun discoveryReplyRoundTrip() {
        val reply = RemoteProtocol.discoveryReply("Xiaomi 14", 47810)
        assertTrue(reply.startsWith(RemoteProtocol.DISCOVERY_PREFIX))
        val d = RemoteProtocol.parseDiscoveryReply(reply, "192.168.1.5")
        assertEquals(RemoteProtocol.Discovered("192.168.1.5", 47810, "Xiaomi 14"), d)
        assertNull(RemoteProtocol.parseDiscoveryReply("hello", "1.2.3.4"))
        assertNull(RemoteProtocol.parseDiscoveryReply(RemoteProtocol.DISCOVERY_PREFIX + "x|abc", "1.2.3.4"))
        // 设备名里的 | 与换行不能破坏协议
        val safe = RemoteProtocol.discoveryReply("a|b\nc", 5000)
        assertEquals(3, safe.trim().split("|").size)
    }

    @Test fun helloAndReplyParsing() {
        assertEquals("HELLO 1234 Pixel_8", RemoteProtocol.hello("12a34", "Pixel 8"))
        assertEquals("1234", RemoteProtocol.pin4("12-34-99"))
        val ok = RemoteProtocol.parseHelloReply("OK|Redmi Note 13|1")
        assertTrue(ok.ok)
        assertEquals("Redmi Note 13", ok.peerName)
        assertTrue(ok.accessibility)
        val okNoAcc = RemoteProtocol.parseHelloReply("OK|Xiaomi 14|0")
        assertTrue(okNoAcc.ok)
        assertFalse(okNoAcc.accessibility)
        val bad = RemoteProtocol.parseHelloReply("ERR|PIN")
        assertFalse(bad.ok)
        assertEquals("PIN", bad.error)
        assertFalse(RemoteProtocol.parseHelloReply("garbage").ok)
    }

    @Test fun commandParsing() {
        assertEquals(RemoteProtocol.CMD_NEXT to emptyList<String>(), RemoteProtocol.parseCommand("next"))
        assertEquals("move" to listOf("0.500", "0.250"), RemoteProtocol.parseCommand("move 0.500 0.250"))
        assertEquals(RemoteProtocol.CMD_DOUBLE to emptyList<String>(), RemoteProtocol.parseCommand("  dblclick "))
        assertNull(RemoteProtocol.parseCommand("move abc 1"))
        assertNull(RemoteProtocol.parseCommand("move 1"))
        assertNull(RemoteProtocol.parseCommand("rm -rf"))
        assertNull(RemoteProtocol.parseCommand(""))
    }

    @Test fun cursorDeltaMovesAndClamps() {
        val (x1, y1) = RemoteProtocol.moveCursor(0.5f, 0.5f, 0.1f, -0.2f)
        assertEquals(0.6f, x1, 0.0001f)
        assertEquals(0.3f, y1, 0.0001f)
        val (x2, y2) = RemoteProtocol.moveCursor(0.95f, 0.05f, 0.3f, -0.3f)
        assertEquals(1f, x2, 0.0001f)
        assertEquals(0f, y2, 0.0001f)
        assertEquals("move 0.600 0.300", RemoteProtocol.moveCmd(x1, y1))
        assertEquals("move 1.000 0.000", RemoteProtocol.moveCmd(2f, -1f))
    }
}
