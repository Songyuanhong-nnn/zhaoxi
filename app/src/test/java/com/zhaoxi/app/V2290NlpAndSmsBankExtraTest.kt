package com.zhaoxi.app

import com.zhaoxi.app.clue.BankNoticeParser
import com.zhaoxi.app.parser.SmartParser
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class V2290NlpAndSmsBankExtraTest {
    private val today = LocalDate.of(2027, 1, 4)

    @Test
    fun bankSmsAutoBookkeepingParsesExpenseAndRejectsOtpAndAds() {
        val pkg = "com.google.android.apps.messaging"
        val sms = "【工商银行】您尾号1234卡1月2日10:30快捷支付消费人民币35.60元，余额980.40元。"
        assertTrue(BankNoticeParser.isBankSource(pkg, "95588", sms))
        val d = BankNoticeParser.parse(pkg, "95588", sms, "", today)
        assertNotNull(d)
        assertEquals(BankNoticeParser.DIR_EXPENSE, d!!.direction)
        assertEquals(35.60, d.amount, 0.001)
        assertTrue(d.bankName.contains("工商"))

        assertNull(BankNoticeParser.parse(pkg, "95588", "【工商银行】您的短信验证码为839201，请勿泄露"))
        assertNull(BankNoticeParser.parse(pkg, "95588", "【工商银行】信用卡消费提额申请，点击链接办理"))
    }

    @Test
    fun genericObjectCasesFromSecondBlindReviewAreClean() {
        val t1 = SmartParser.parse("周日晚上之前把年度规划初稿写出来", today, 9).first()
        assertEquals("年度规划初稿", t1.objectName)

        val t2 = SmartParser.parse("晚上把购物清单列一下", today, 9).first()
        assertTrue("标题应为购物清单类而非「购物清单列」：${t2.title}", !t2.title.endsWith("列"))

        val t3 = SmartParser.parse("今天下午三点半开产品评审会", today, 9).first()
        assertTrue(t3.title.contains("产品评审会"))
        assertTrue(t3.objectName.orEmpty().contains("产品评审会") || t3.objectName.orEmpty().contains("评审会"))

        val t4 = SmartParser.parse("今天中午去门口取快递，记得带手机", today, 9).first()
        assertFalse("object 不应是整条动词短语：${t4.objectName}", t4.objectName.orEmpty().startsWith("去"))

        val t5 = SmartParser.parse("下午一点份额核对表打印三份", today, 9).first()
        assertFalse("object 不应含打印数量：${t5.objectName}", t5.objectName.orEmpty().contains("打印") || t5.objectName.orEmpty().contains("三份"))
    }
}
