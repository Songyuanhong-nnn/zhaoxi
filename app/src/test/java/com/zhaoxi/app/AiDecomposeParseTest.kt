package com.zhaoxi.app

import com.zhaoxi.app.ai.AiDecompose
import com.zhaoxi.app.data.TaskType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class AiDecomposeParseTest {
    @Test fun parsesFencedJsonArray() {
        val raw = """
            ```json
            [
              {"title":"写完物理作业","type":"作业","date":"2026-12-23","time":"20:00","endTime":"","object":"物理","note":""},
              {"title":"英语考试","type":"会议","date":"2026-12-26","time":"08:00","endTime":"10:00","object":"","note":""}
            ]
            ```
        """.trimIndent()
        val list = AiDecompose.parseTasks(raw, LocalDate.of(2026, 12, 23))
        assertEquals(2, list.size)
        assertEquals("写完物理作业", list[0].title)
        assertEquals(TaskType.HOMEWORK, list[0].type)
        assertEquals("英语考试", list[1].title)
        assertTrue(list[1].note.contains("08:00–10:00"))
    }

    @Test fun invalidDateFallsBackToToday() {
        val list = AiDecompose.parseTasks("""[{"title":"开会","type":"会议","date":"明天下午"}]""", LocalDate.of(2026, 12, 23))
        assertEquals("2026-12-23", list[0].date)
    }
}
