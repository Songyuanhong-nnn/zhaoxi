package com.zhaoxi.app

import com.zhaoxi.app.world.WorldState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** v2.2.0：跨端世界状态合并规则（与网页 world.js 一致）。 */
class WorldStateTest {

    @Test fun townLastWriterWins() {
        val a = WorldState.blank().withTown(com.zhaoxi.app.world.TownPart(skin = "sakura"), "A", 100L)
        val b = WorldState.blank().withTown(com.zhaoxi.app.world.TownPart(skin = "snow"), "B", 200L)
        val m = WorldState.merge(a, b)
        assertEquals("snow", m.town.skin)
        val m2 = WorldState.merge(b, a)
        assertEquals("snow", m2.town.skin)
    }

    @Test fun petNumbersTakeMaxTextTakesNewer() {
        val a = WorldState.blank().withPet(com.zhaoxi.app.world.PetPart(form = "cat", name = "A", exp = 120, meals = 2, fedTotal = 3), "A", 100L)
        val b = WorldState.blank().withPet(com.zhaoxi.app.world.PetPart(form = "fox", name = "B", exp = 80, meals = 1, fedTotal = 5), "B", 200L)
        val m = WorldState.merge(a, b)
        assertEquals(120, m.pet.exp)
        assertEquals(2, m.pet.meals)
        assertEquals(5, m.pet.fedTotal)
        assertEquals("fox", m.pet.form)
        assertEquals("B", m.pet.name)
        assertEquals(1, WorldState.stageOf(120))
    }

    @Test fun recordMapsMergeByKeyAndEventsDedupe() {
        val a = WorldState.blank().note("gift", "mo", "A", 1000L)
        val b = WorldState.blank().note("gift", "mo", "B", 2000L).note("fish", "fish_carp", "B", 3000L)
        val m = WorldState.merge(a, b)
        // 计数逐键取 max（幂等，不会因重复合并翻倍）；流水按 k|p|at 去重后取并集
        assertEquals(1, m.record.gifts["mo"])
        assertEquals(1, m.record.fish["fish_carp"])
        assertEquals(3, m.record.interactions.size)
        val m2 = WorldState.merge(b, a)
        assertEquals(m.record, m2.record)
    }

    @Test fun mergeIsIdempotent() {
        val a = WorldState.blank().withTown(com.zhaoxi.app.world.TownPart(skin = "dusk"), "A", 10L)
            .note("gift", "x", "A", 11L).withPet(com.zhaoxi.app.world.PetPart(exp = 30), "A", 12L)
        val b = WorldState.blank().withTown(com.zhaoxi.app.world.TownPart(skin = "sakura", visits = 4), "B", 20L)
            .note("gift", "x", "B", 21L).withPet(com.zhaoxi.app.world.PetPart(exp = 70, form = "chick"), "B", 22L)
        val m = WorldState.merge(a, b)
        assertEquals(m.toJson().toString(), WorldState.merge(m, a).toJson().toString())
        assertEquals(m.toJson().toString(), WorldState.merge(m, b).toJson().toString())
    }

    @Test fun jsonRoundTripAndSkipsBlank() {
        val w = WorldState.blank().withTown(com.zhaoxi.app.world.TownPart(skin = "snow", scene = "home", visits = 7), "A", 1L)
            .withPet(com.zhaoxi.app.world.PetPart(form = "puppy", name = "旺财", exp = 500), "A", 2L)
            .note("fish", "fish_koi", "A", 3L)
        val back = WorldState.fromJson(w.toJson().toString())!!
        assertEquals("snow", back.town.skin)
        assertEquals("home", back.town.scene)
        assertEquals("旺财", back.pet.name)
        assertEquals(500, back.pet.exp)
        assertEquals(WorldState.stageOf(500), back.stage)
        assertEquals(3, back.stage)
        assertTrue(back.record.fish.containsKey("fish_koi"))
        assertTrue(WorldState.merge(WorldState.blank(), back).toJson().toString() == back.toJson().toString())
    }
}
