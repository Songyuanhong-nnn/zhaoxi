package com.zhaoxi.app

import com.zhaoxi.app.parser.SmartParser
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class V2290NlpBlindBadcaseTest {
    private val today = LocalDate.of(2027, 1, 4)

    private fun first(text: String) = SmartParser.parse(text, today, 9)

    @Test
    fun procrastinationTailDoesNotPolluteTitleOrDate() {
        val list = first("今天下午把项目书完成，别拖到明天。")
        assertEquals(1, list.size)
        val t = list[0]
        assertEquals("2027-01-04", t.date)
        assertTrue("标题不应含「别拖到」：${t.title}", !t.title.contains("别拖") && !t.title.contains("明天"))
        assertTrue(t.title.contains("项目书"))
        assertEquals("项目书", t.objectName)
    }

    @Test
    fun weekNightBareWanMapsToEveningWindowWithoutResidualWan() {
        val list = first("下周日晚之前把演讲稿定稿")
        assertTrue(list.isNotEmpty())
        val t = list.first { it.title.contains("演讲稿") || it.objectName.orEmpty().contains("演讲稿") }
        assertFalse("标题不得残留单字「晚」：${t.title}", t.title.contains("晚") || t.title.contains("下周") || t.title.contains("周日"))
        assertTrue(t.title.contains("演讲稿"))
        assertTrue(t.explicitDate && t.date.startsWith("2027-01-"))
    }

    @Test
    fun nightPptPurposeDateIsModifierNotTaskDate() {
        val list = first("睡前把明天开会要用的PPT过一遍")
        assertTrue(list.isNotEmpty())
        val t = list[0]
        assertEquals("今晚睡前时段应落在今天", "2027-01-04", t.date)
        assertFalse("标题不应残留「明天」：${t.title}", t.title.contains("明天"))
    }

    @Test
    fun expressWaybillBeforeElevenObjectIsWaybillNotSingleChar() {
        val list = first("今晚十一点前把快递单号发给同事")
        assertEquals(1, list.size)
        val t = list[0]
        assertTrue("object 应为快递单号而非单字残词：${t.objectName}", t.objectName.orEmpty().contains("快递单号"))
        assertFalse(t.title.contains("晚上") || t.title.contains("十一点"))
    }

    @Test
    fun ticketPurchaseAndNecklaceObjectsAreCompleteItems() {
        val t1 = first("下午三点买门票，两张").first()
        assertEquals("15:00", t1.time)
        assertTrue("门票应被识别为对象/标题：${t1.title} / ${t1.objectName}", t1.title.contains("门票") || t1.objectName.orEmpty().contains("门票"))

        val t2 = first("明天晚上把项链交给导师").first()
        assertTrue("项链是交付物本体不应被导师抢占：${t2.objectName}", t2.title.contains("项链") || t2.objectName.orEmpty().contains("项链"))
    }

    @Test
    fun projectBookDeliveredToMentorHasCleanObject() {
        val t = first("明天晚上九点把项链和项目书交给导师").first()
        assertTrue(t.title.contains("项目书") || t.objectName.orEmpty().contains("项目书"))
        assertEquals("项链和项目书", t.objectName)
    }

    @Test
    fun beforeCutoffRecipientFragmentDoesNotBecomeGarbageSecondTask() {
        val list = first("周四下午修改场景布置图，四点前交给导师")
        assertTrue("不应拆出光秃「给导师」残任务：${list.map { it.title }}", list.none { it.title.length <= 4 && (it.title.startsWith("给") || it.title.startsWith("交")) })
        assertTrue(list.any { it.title.contains("场景布置图") })
    }

    @Test
    fun meetingRoomProjectorObjectNotEmpty() {
        val list = first("周三下午三点调试会议室投影仪，提前十分钟到")
        assertTrue(list.isNotEmpty())
        assertTrue(list[0].title.contains("投影仪") || list[0].objectName.orEmpty().contains("投影仪"))
    }

    @Test
    fun thirdBlindReviewWordHeadAndRecipientCasesAreClean() {
        val s1 = SmartParser.parse("下午一点份额核对表打印三份", today, 9).first()
        assertEquals("份额核对表", s1.objectName)
        assertFalse(s1.objectName.orEmpty().startsWith("额"))

        val s2 = SmartParser.parse("下午两点份额核对，需要负责人签字", today, 9).first()
        assertFalse("份额不得剥成额：${s2.objectName}", s2.objectName.orEmpty().startsWith("额核对"))
        assertFalse("标题不得以残词额核对开头", s2.title.startsWith("额核对"))

        val s3 = SmartParser.parse("周五上午整理场景布置方案，十点前发我", today, 9)
        assertEquals("纯收件人小句不应再拆出多余任务", 1, s3.size)
        assertFalse(s3[0].objectName.orEmpty().contains("发我"))

        val s4 = SmartParser.parse("周三下午三点调试会议室投影仪，提前十分钟到", today, 9).first()
        assertFalse("对象不得混入提前十分钟到：${s4.objectName}", s4.objectName.orEmpty().contains("提前"))

        val s5 = SmartParser.parse("今天中午去门口取快递，记得带手机", today, 9)
        assertFalse(s5[0].objectName.orEmpty().startsWith("去"))
        if (s5.size > 1) {
            assertFalse("带手机的对象不应残留动词带：${s5[1].objectName}", s5[1].objectName.orEmpty().startsWith("带"))
        }

        val s6 = SmartParser.parse("周末傍晚去菜市场买菜准备年夜饭食材", today, 9).first()
        assertFalse("对象不得是缺首字的菜准备...：${s6.objectName}", s6.objectName.orEmpty().startsWith("菜准备"))
    }
}
