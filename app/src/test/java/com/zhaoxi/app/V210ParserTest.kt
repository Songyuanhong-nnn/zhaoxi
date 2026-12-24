package com.zhaoxi.app

import com.zhaoxi.app.data.TaskType
import com.zhaoxi.app.parser.SmartParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** v2.1：标题去符号 / 作业标题精简 / 凌晨 0–4 点「明天」按今天算 */
class V210ParserTest {
    private val day = LocalDate.of(2026, 12, 24)

    @Test fun titlesHaveNoPunctuation() {
        val input = "今天晚上我要完成这个物理作业，然后明天、后天是休息，然后大后天上午8点~10点有一场考试，然后这周末晚上7点~9点有一场实验室的会议"
        val tasks = SmartParser.parse(input, day, 20)
        assertEquals(3, tasks.size)
        val punc = Regex("[，,、。：:；;！!？?\\-—~·（）()【】\\[\\]]")
        tasks.forEach { assertFalse("标题里不应有标点：${it.title}", punc.containsMatchIn(it.title)) }
        assertEquals("物理作业", tasks[0].title)
        assertEquals(TaskType.HOMEWORK, tasks[0].type)
        assertEquals("实验室会议", tasks[2].title)
        assertEquals(TaskType.MEETING, tasks[2].type)
    }

    @Test fun homeworkTitleIsShortAndClean() {
        val input = "明天晚上12点之前要把老师今天布置的第三章课后习题全部写完，然后周三下午两点到四点有有机化学考试"
        val tasks = SmartParser.parse(input, day, 20)
        assertEquals(2, tasks.size)
        assertEquals("第三章课后习题", tasks[0].title)
        assertTrue("作业标题不应超过 18 字：${tasks[0].title}", tasks[0].title.length <= 18)
        assertEquals("有机化学考试", tasks[1].title)
    }

    @Test fun longPaperTitleTrimmed() {
        val tasks = SmartParser.parse("周五要交一篇关于合成生物学的最新综述论文，然后周日晚上7点实验室的组会", day, 20)
        assertEquals("合成生物学最新综述论文", tasks[0].title)
        assertTrue(tasks[0].title.length <= 18)
        assertEquals("实验室组会", tasks[1].title)
    }

    @Test fun smallHoursShiftTomorrowToToday() {
        val at1am = SmartParser.parse("明天早上要交高数作业，后天下午3点有期中考试", LocalDate.of(2026, 12, 25), 1)
        assertEquals("2026-12-25", at1am[0].date)
        assertEquals("高数作业", at1am[0].title)
        assertEquals("2026-12-26", at1am[1].date)
        assertEquals("期中考试", at1am[1].title)
    }

    @Test fun daytimeDoesNotShift() {
        val at10am = SmartParser.parse("明天早上要交高数作业", LocalDate.of(2026, 12, 25), 10)
        assertEquals("2026-12-26", at10am[0].date)
    }

    @Test fun shoppingListKeepsDunhao() {
        val tasks = SmartParser.parse("明天买牛奶、鸡蛋、面包", day, 20)
        assertEquals("买牛奶、鸡蛋、面包", tasks[0].title)
    }
}
