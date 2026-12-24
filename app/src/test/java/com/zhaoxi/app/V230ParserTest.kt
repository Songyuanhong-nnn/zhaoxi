package com.zhaoxi.app

import com.zhaoxi.app.data.TaskType
import com.zhaoxi.app.parser.SmartParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** v2.3：生活类事件类型（旅游 / 聚餐 / 电影 / 健身 / 看病…）识别与多事件拆分。 */
class V230ParserTest {
    private val day = LocalDate.of(2026, 12, 24)
    private val punc = Regex("[，,、。：:；;！!？?\\-—~·（）()【】\\[\\]]")

    @Test fun weekendMeetingAndMorningTeaSplit() {
        val tasks = SmartParser.parse("这周末晚上实验室组会，这周六上午早茶", day, 20)
        assertEquals(2, tasks.size)
        assertEquals("实验室组会", tasks[0].title)
        assertEquals(TaskType.MEETING, tasks[0].type)
        assertEquals("早茶", tasks[1].title)
        assertEquals(TaskType.MEAL, tasks[1].type)
    }

    @Test fun tripMovieMealSplitIntoThreeTypes() {
        val tasks = SmartParser.parse("周六上午和室友去爬山，下午去看电影，晚上聚餐", day, 20)
        assertEquals(3, tasks.size)
        assertEquals(TaskType.TRIP, tasks[0].type)
        assertEquals(TaskType.MOVIE, tasks[1].type)
        assertEquals(TaskType.MEAL, tasks[2].type)
        tasks.forEach { assertTrue("标题不应含标点：${it.title}", !punc.containsMatchIn(it.title)) }
    }

    @Test fun medicalFitnessShopping() {
        val tasks = SmartParser.parse("明天下午3点去医院复查，周末要去健身房锻炼，周六逛逛商场买衣服", day, 20)
        assertEquals(3, tasks.size)
        assertEquals(TaskType.MEDICAL, tasks[0].type)
        assertEquals(TaskType.FITNESS, tasks[1].type)
        assertEquals(TaskType.SHOPPING, tasks[2].type)
    }

    @Test fun anniversaryMoveCookPet() {
        val tasks = SmartParser.parse("周三晚上给妈妈过生日，周五搬家，周末在家烘焙蛋糕，下周一要带猫去兽医那里", day, 20)
        assertEquals(4, tasks.size)
        assertEquals(TaskType.ANNIVERSARY, tasks[0].type)
        assertEquals(TaskType.MOVE, tasks[1].type)
        assertEquals(TaskType.COOK, tasks[2].type)
        assertEquals(TaskType.PET, tasks[3].type)
        assertEquals("妈妈生日", tasks[0].title)
        assertEquals("烘焙蛋糕", tasks[2].title)
        tasks.forEach { assertTrue("标题不应含标点：${it.title}", !punc.containsMatchIn(it.title)) }
    }

    @Test fun dateAndCommute() {
        val tasks = SmartParser.parse("周五晚上和女朋友约会看电影，周六早上遛狗，周日下午去机场接人", day, 20)
        assertEquals(3, tasks.size)
        assertEquals(TaskType.MOVIE, tasks[0].type)
        assertEquals(TaskType.PET, tasks[1].type)
        assertEquals(TaskType.TASK, tasks[2].type)
    }

    @Test fun chitChatDroppedAndMeetingTitleKept() {
        val tasks = SmartParser.parse("今天很累，明天上午10点有期中考试，下午开会，晚上把物理作业写完", day, 20)
        assertEquals(3, tasks.size)
        assertEquals("期中考试", tasks[0].title)
        assertEquals(TaskType.EXAM, tasks[0].type)
        assertEquals("开会", tasks[1].title)
        assertEquals(TaskType.MEETING, tasks[1].type)
        assertEquals("物理作业", tasks[2].title)
    }
}
