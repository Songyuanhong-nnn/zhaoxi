package com.zhaoxi.app

import com.zhaoxi.app.data.AppData
import com.zhaoxi.app.data.DiaryEntry
import com.zhaoxi.app.data.TaskStore
import com.zhaoxi.app.town.TOWN_EAT
import com.zhaoxi.app.town.TOWN_RECIPES
import com.zhaoxi.app.town.TownAgents
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** v2.6：日记本存档往返 + 小镇生活 2.0（做菜 / 吃饭）。 */
class V260Test {

    @Test
    fun diaryRoundTripThroughStore() {
        val now = 1_790_000_000_000L
        val data = AppData(
            name = "测试",
            diary = listOf(
                DiaryEntry("2026-12-25", "今天把小镇菜谱扩到了 9 道。", "😊", now),
                DiaryEntry("2026-12-24", "期末周第一天。", "😤", now - 86400000L)
            )
        )
        val decoded = TaskStore.decode(TaskStore.encode(data))
        assertEquals(2, decoded.diary.size)
        assertEquals("2026-12-25", decoded.diary[0].date)
        assertEquals("😊", decoded.diary[0].mood)
        assertEquals("今天把小镇菜谱扩到了 9 道。", decoded.diary[0].text)
        assertEquals("2026-12-24", decoded.diary[1].date)
    }

    @Test
    fun oldBackupWithoutDiaryStillDecodes() {
        val json = """{"tasks":[],"checkins":[],"name":"旧存档"}"""
        val decoded = TaskStore.decode(json)
        assertTrue(decoded.diary.isEmpty())
        assertEquals("旧存档", decoded.name)
    }

    @Test
    fun cookAndEatDishFromBag() {
        val agents = TownAgents()
        agents.addItem("tomato", 1); agents.addItem("egg", 2)
        val rec = TOWN_RECIPES.first { it.id == "tomato_egg" }
        assertTrue(agents.canCook(rec))
        val line = agents.cook("tomato_egg", 1_790_000_000_000L)
        assertTrue(line.zh.contains("番茄炒蛋"))
        assertEquals(0, agents.bagCount("tomato"))
        assertEquals(0, agents.bagCount("egg"))
        assertEquals(1, agents.bagCount("tomato_egg"))
        val meta = agents.eatItem("tomato_egg")
        assertNotNull(meta)
        assertEquals(28, meta!!.full)
        assertEquals(14, meta.exp)
        assertEquals(0, agents.bagCount("tomato_egg"))
        assertNull(agents.eatItem("tomato_egg"))
    }

    @Test
    fun recipesAndEatTablesCoverMenus() {
        assertEquals(9, TOWN_RECIPES.size)
        // 每个菜谱的成品都有吃喝数值
        TOWN_RECIPES.forEach { r -> assertTrue("missing eat meta: ${r.id}", TOWN_EAT.containsKey(r.id)) }
        // 菜单里的成品同样有数值
        listOf("tomato_egg_rice", "chicken_rice", "noodle_soup", "seaweed_soup", "egg_fried_rice", "veggie_stir",
            "americano", "latte", "mocha", "cocoa", "coffee_cup").forEach { id ->
            assertTrue("missing eat meta: $id", TOWN_EAT.containsKey(id))
        }
    }
}
