package com.zhaoxi.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V201ParserTest {
    @Test fun userExampleSplitsCleanly() {
        val s = "今天晚上我要完成这个物理作业，然后明天、后天是休息，然后大后天上午8点~10点有一场考试，然后这周末晚上7点~9点有一场实验室的会议。"
        val tasks = com.zhaoxi.app.parser.SmartParser.parse(s, java.time.LocalDate.of(2026, 12, 23))
        assertEquals("应拆成 3 条（跳过「明天、后天是休息」）", 3, tasks.size)
        assertEquals("物理作业", tasks[0].title)
        assertEquals("考试", tasks[1].title)
        assertEquals("实验室会议", tasks[2].title)
        assertEquals("08:00", tasks[1].time)
        assertEquals("19:00", tasks[2].time)
        for (t in tasks) {
            assertFalse("标题不应含逗号：" + t.title, t.title.contains("，") || t.title.contains(","))
            assertFalse("标题不应含「完成这个」：" + t.title, t.title.contains("完成") || t.title.contains("这个"))
            assertFalse("标题不应含「的」：" + t.title, t.title.contains("的"))
        }
        assertTrue(tasks.none { it.title.contains("明天") || it.title.contains("休息") })
    }

    @Test fun titlesDropFillerAndDe() {
        val t1 = com.zhaoxi.app.parser.SmartParser.parse("明天下午有个物理组的会议", java.time.LocalDate.of(2026, 12, 23))
        assertTrue(t1.isNotEmpty())
        assertEquals("物理组会议", t1.first().title)
        val t2 = com.zhaoxi.app.parser.SmartParser.parse("把物理作业写完", java.time.LocalDate.of(2026, 12, 23))
        assertEquals("物理作业", t2.first().title)
        val t3 = com.zhaoxi.app.parser.SmartParser.parse("这周六上午9点有一场高数考试", java.time.LocalDate.of(2026, 12, 23))
        assertEquals("高数考试", t3.first().title)
        assertEquals("09:00", t3.first().time)
    }
}
