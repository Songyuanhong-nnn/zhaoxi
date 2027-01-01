package com.zhaoxi.app

import com.zhaoxi.app.ai.WordGen
import com.zhaoxi.app.data.LedgerEntry
import com.zhaoxi.app.data.TaskStore
import com.zhaoxi.app.data.WordCard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** v1.4.0：英语背诵（AI 词卡解析）、记账与备份往返。 */
class V14LogicTest {

    @Test fun aiWordCardsParse() {
        val raw = """```json
        [{"w":"enzyme","ipa":"/ˈenzaɪm/","pos":"n.","cn":"酶"},
         {"word":"catalyst","meaning":"催化剂","pos":"n."},
         {"w":"","cn":"缺词忽略"}]
        ```"""
        val list = WordGen.parse(raw, "AI · 酶学")
        assertEquals(2, list.size)
        assertEquals("enzyme", list[0].w)
        assertEquals("酶", list[0].cn)
        assertEquals("AI · 酶学", list[0].deck)
        assertEquals(0, list[0].u)
        assertEquals("catalyst", list[1].w)
        assertEquals("催化剂", list[1].cn)
    }

    @Test fun aiWordCardsRejectGarbage() {
        assertTrue(runCatching { WordGen.parse("抱歉，我无法生成", "x") }.isFailure)
    }

    @Test fun ledgerAndWordsRoundTripThroughBackup() {
        val base = TaskStore.freshData().copy(
            wordCards = listOf(WordCard(u = 0, deck = "AI · 酶学", w = "enzyme", ipa = "/ˈenzaɪm/", pos = "n.", cn = "酶")),
            wordKnown = setOf("enzyme", "dominant"),
            wordWrong = setOf("catalyst"),
            ledger = listOf(
                LedgerEntry(id = "lg-1", date = "2026-12-23", amount = 15.5, category = "餐饮", note = "食堂"),
                LedgerEntry(id = "lg-2", date = "2026-12-23", amount = 8.0, category = "交通")
            )
        )
        val decoded = TaskStore.decode(TaskStore.encode(base))
        assertEquals(1, decoded.wordCards.size)
        assertEquals("enzyme", decoded.wordCards[0].w)
        assertEquals("AI · 酶学", decoded.wordCards[0].deck)
        assertEquals(setOf("enzyme", "dominant"), decoded.wordKnown)
        assertEquals(setOf("catalyst"), decoded.wordWrong)
        assertEquals(2, decoded.ledger.size)
        assertEquals(15.5, decoded.ledger[0].amount, 0.001)
        assertEquals("食堂", decoded.ledger[0].note)
    }

    @Test fun abandonPenaltyRules() {
        // 强制模式中断扣 15，普通 8；余额不足时 state 只扣到 0
        assertEquals(15, com.zhaoxi.app.data.Workshop.abandonPenalty(true))
        assertEquals(8, com.zhaoxi.app.data.Workshop.abandonPenalty(false))
    }

    @Test fun questsAreThreeTiersAndSolvent() {
        val qs = com.zhaoxi.app.data.Workshop.quests
        assertEquals(3, qs.size)
        assertEquals(listOf(25, 50, 75), qs.map { it.targetMinutes })
        assertTrue(qs.all { it.reward > 0 })
    }

    @Test fun oldBackupWithoutNewFieldsStillDecodes() {
        // 旧版备份（无 wordCards / ledger 字段）也要能读：默认空集合
        val old = """{"tasks":[],"checkins":[],"name":"OldUser","habits":[]}"""
        val d = TaskStore.decode(old)
        assertTrue(d.wordCards.isEmpty())
        assertTrue(d.wordKnown.isEmpty())
        assertTrue(d.ledger.isEmpty())
        assertTrue(d.wordWrong.isEmpty())
    }
}
