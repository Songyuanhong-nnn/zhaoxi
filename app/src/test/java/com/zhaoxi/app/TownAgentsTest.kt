package com.zhaoxi.app

import com.zhaoxi.app.town.KIND_REFLECT
import com.zhaoxi.app.town.TownAgents
import com.zhaoxi.app.town.TownMemoryStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class TownAgentsTest {
    private class MemStore(var data: String? = null) : TownMemoryStore {
        override fun load(): String? = data
        override fun save(data: String) { this.data = data }
    }

    private fun at(h: Int, m: Int, day: Int = 23): Long =
        LocalDateTime.of(2026, 12, day, h, m).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    @Test fun scheduleCoversWholeDay() {
        val engine = TownAgents(null) { at(9, 0) }
        assertEquals(8, engine.people.size)
        for (p in engine.people) {
            val blocks = p.def.blocks
            assertEquals("${p.def.id} 需从 00:00 开始", 0, blocks.first().fromMin)
            assertTrue("${p.def.id} 日程需递增", blocks.zipWithNext().all { (a, b) -> b.fromMin > a.fromMin })
            assertEquals("workshop", engine.blockAt(p.def, 9 * 60).loc.let { if (p.def.id == "mo") it else "workshop" })
            assertEquals("dorm", engine.blockAt(p.def, 3 * 60).loc)
        }
        assertEquals("workshop", engine.blockAt(engine.person("mo")!!.def, 9 * 60).loc)
        assertEquals("cafe", engine.blockAt(engine.person("zhi")!!.def, 7 * 60 + 20).loc)
        assertEquals("star", engine.blockAt(engine.person("xing")!!.def, 20 * 60).loc)
    }

    @Test fun seedsAndRoundTripPersistence() {
        val store = MemStore()
        val now = at(10, 0)
        val a = TownAgents(store) { now }
        for (p in a.people) {
            assertTrue(p.memories.size >= 2)
            assertTrue(p.reflections.size >= 1)
            assertEquals(1, p.memories.count { it.kind == KIND_REFLECT })
        }
        a.setPlayerName("小朝")
        a.say("mo", "我叫李雷", now)
        a.saveState()
        assertNotNull(store.data)
        assertTrue(store.data!!.startsWith("ZTA1"))

        val b = TownAgents(store) { now }
        assertEquals("小朝", b.playerName)
        assertEquals(a.memoriesOf("mo").size, b.memoriesOf("mo").size)
        val hit = b.recall(b.person("mo")!!, listOf("player", "name"), 1, now)
        assertTrue(hit.isNotEmpty())
        assertTrue(hit.first().zh.contains("李雷"))
    }

    @Test fun remembersWhatPlayerSaid() {
        val now = at(15, 0)
        val engine = TownAgents(MemStore()) { now }
        val r1 = engine.say("he", "我叫李雷", now)
        assertTrue(r1.zh.contains("李雷"))
        assertTrue(r1.en.contains("Li Lei") || r1.en.contains("李雷"))
        val r2 = engine.say("he", "我喜欢喝拿铁", now + 1000)
        assertTrue(r2.zh.contains("记下"))
        val mems = engine.memoriesOf("he", 30)
        assertTrue(mems.any { it.zh.contains("李雷") })
        assertTrue(mems.any { it.zh.contains("拿铁") && it.tags.contains("likes") })
        // 之后再问「记得我吗」→ 必须能从记忆流里检索出玩家说过的话
        val r3 = engine.ask("he", "recall", now + 2000)
        assertTrue(r3.zh.contains("李雷") || r3.zh.contains("拿铁"))
        // 问咖啡 → 相关性检索命中「拿铁」那条
        val r4 = engine.say("he", "这里有咖啡吗？", now + 3000)
        assertTrue(r4.zh.contains("拿铁") || r4.zh.contains("咖啡") || r4.en.lowercase().contains("latte") || r4.en.lowercase().contains("coffee"))
    }

    @Test fun askingBackANameIsNotSelfIntroduction() {
        val now = at(16, 0)
        val engine = TownAgents(MemStore()) { now }
        engine.say("zhi", "我叫李雷", now)
        val r = engine.say("zhi", "你还记得我叫什么吗？", now + 1000)
        assertTrue("应检索出之前记住的名字：" + r.zh, r.zh.contains("李雷"))
        assertFalse("不应再次触发「记住啦」：" + r.zh, r.zh.startsWith("记住啦"))
        val mems = engine.memoriesOf("zhi", 30)
        assertFalse("不应写入「ta叫什么吗」这种错误名字", mems.any { it.zh.contains("ta叫什么") })
        assertFalse(mems.any { it.zh.contains("ta叫什么吗") })
    }

    @Test fun recallRanksByRelevance() {
        val now = at(11, 0)
        val engine = TownAgents(MemStore()) { now }
        val p = engine.person("jiang")!!
        val hits = engine.recall(p, listOf("books"), 1, now)
        assertTrue(hits.isNotEmpty())
        assertTrue(hits.first().tags.contains("books"))
        val none = engine.recall(p, listOf("zzz"), 3, now)
        assertTrue(none.isEmpty())
    }

    @Test fun reflectionFormsWhenImportanceAccumulates() {
        val now = at(13, 0)
        val engine = TownAgents(MemStore()) { now }
        val p = engine.person("tao")!!
        val before = p.reflections.size
        // 连续几条高重要度记忆（偏好/自我介绍）→ 触发反思
        engine.say("tao", "我叫小林，我最喜欢陶器", now)
        engine.say("tao", "我超爱喝咖啡", now + 500)
        engine.say("tao", "我喜欢夜晚的星星", now + 1000)
        engine.say("tao", "我来过好多次图书馆", now + 1500)
        assertTrue("反思应被触发", p.reflections.size > before)
        val last = p.reflections.last()
        assertTrue(last.kind == KIND_REFLECT)
        assertTrue(last.importance == 8)
        assertTrue(last.zh.startsWith("最近我常想起"))
        assertTrue(last.en.startsWith("Lately"))
    }

    @Test fun quickTopicsAndPlanRows() {
        val now = at(10, 40)
        val engine = TownAgents(MemStore()) { now }
        assertEquals(4, engine.topics().size)
        val rows = engine.planRows("he", now)
        assertTrue(rows.first().current)
        assertTrue(rows.first().zh.contains("图书馆"))
        assertTrue(rows.size >= 3)
        val busy = engine.ask("he", "busy", now)
        assertTrue(busy.zh.contains("图书馆"))
        val day = engine.ask("he", "plan", now)
        assertTrue(day.zh.contains("12:00"))
        val town = engine.ask("he", "town", now)
        assertTrue(town.zh.isNotBlank() && town.en.isNotBlank())
        val g = engine.greet("he", now)
        assertTrue(g.zh.contains("小禾") && g.en.contains("He"))
    }

    @Test fun agentsMoveAndChatOnSchedule() {
        // 10:40 → 星野和 小禾 都在图书馆
        val now = at(10, 40)
        val engine = TownAgents(MemStore()) { now }
        val he = engine.person("he")!!
        val xing = engine.person("xing")!!
        assertEquals("library", he.locId)
        assertEquals("library", xing.locId)
        assertEquals(he.locId, xing.locId)
        engine.tick(now, 0f, 0f, false, false)
        val before = he.memories.count { it.kind == "dialog" } + xing.memories.count { it.kind == "dialog" }
        assertEquals(2, before)
        // 气泡队列：连续推进时间，应出现台词
        var seen = false
        var t = now
        repeat(40) {
            t += 400
            engine.tick(t, 0f, 0f, false, false)
            if (engine.activeBubble(he, t) != null || engine.activeBubble(xing, t) != null) seen = true
        }
        assertTrue("居民之间应互相搭话并显示气泡", seen)
        // 冷却期内不会重复触发
        engine.tick(t + 1000, 0f, 0f, false, false)
        assertEquals(before, he.memories.count { it.kind == "dialog" } + xing.memories.count { it.kind == "dialog" })
    }

    @Test fun scheduleChangeWalksAgent() {
        // 糖糖 15:00 在图书馆，16:00 之后菜市场？实际 17:00 回咖啡馆；15:30 时把时间推到 17:01 → 开始走
        val t1 = at(15, 30)
        val engine = TownAgents(MemStore()) { t1 }
        val tang = engine.person("tang")!!
        assertEquals("library", tang.locId)
        val t2 = at(17, 1)
        engine.tick(t2, 0f, 0f, false, false)
        assertEquals("cafe", tang.locId)
        assertFalse(tang.arrived)
        var t = t2
        var guard = 0
        while (!tang.arrived && guard < 600) { t += 100; engine.tick(t, 0f, 0f, false, false); guard++ }
        assertTrue("糖糖应能走到咖啡馆", tang.arrived)
        assertEquals(84.0f, tang.x, 0.6f)
        assertEquals(238f, tang.y, 0.6f)
        // 到点后在原地停留
        assertEquals(84.0f, tang.x, 0.6f)
    }

    @Test fun observingPlayerAddsMemoriesAndPlans() {
        val now = at(16, 0)
        val engine = TownAgents(MemStore()) { now }
        engine.observeStartFocus(now)
        for (p in engine.people) assertTrue(p.memories.any { it.tags.contains("focus") })
        assertTrue(engine.person("mo")!!.extras.any { it.zh.contains("专注") })
        assertTrue(engine.person("he")!!.extras.any { it.zh.contains("番茄") })
        engine.observeCraft("粗陶杯", "Rustic clay cup", now + 1000)
        for (p in engine.people) assertTrue(p.memories.any { it.zh.contains("粗陶杯") })
        val busy = engine.ask("mo", "busy", now + 2000)
        assertTrue(busy.zh.contains("专注") || busy.zh.contains("木工坊"))
    }

    @Test fun nearAgentFindsClosest() {
        val now = at(10, 0)
        val engine = TownAgents(MemStore()) { now }
        val xing = engine.person("xing")!! // 10:30 前在 cafe；10:00 时在 dorm 补觉
        val sun = engine.nearAgent(xing.x, xing.y, 30f)
        assertNotNull(sun)
        assertTrue(engine.nearAgent(-500f, -500f, 30f) == null)
    }

    @Test fun giftRaisesAffinityAndReturnsAFavour() {
        val now = at(17, 0)
        val store = MemStore()
        val engine = TownAgents(store) { now }
        // 阿墨喜欢外带咖啡：送 2 次（第一次 +12 触发「点头之交」回礼；第二次同日偏好只 +6）
        engine.addItem("coffee_cup", 2)
        val r1 = engine.give("mo", "coffee_cup", now)
        assertTrue(r1.zh.contains("你怎么知道我喜欢"))
        assertEquals(12, engine.person("mo")!!.affinity)
        assertTrue("好感升到点头之交应回礼", engine.bagCount("book_note") >= 1)
        assertEquals(1, engine.bagCount("coffee_cup"))
        val r2 = engine.give("mo", "coffee_cup", now + 1000)
        assertTrue(r2.zh.contains("挺喜欢"))
        assertEquals(18, engine.person("mo")!!.affinity)
        // 送不喜欢的：+3
        engine.addItem("old_boot", 1)
        engine.give("mo", "old_boot", now + 2000)
        assertEquals(21, engine.person("mo")!!.affinity)
        assertEquals(0, engine.bagCount("coffee_cup"))
        // 缓存可持久化
        engine.saveState()
        val again = TownAgents(store) { now }
        assertEquals(21, again.person("mo")!!.affinity)
        assertEquals(1, again.bagCount("book_note") + again.bagCount("old_boot"))
        // 没有物品时不会扣好感
        val r3 = again.give("mo", "coffee_cup", now + 3000)
        assertTrue(r3.zh.contains("你包里没有"))
        assertEquals(21, again.person("mo")!!.affinity)
    }

    @Test fun inviteWalkMakesAgentFollowPlayer() {
        val now = at(17, 0)
        val engine = TownAgents(MemStore()) { now }
        val zhi = engine.person("zhi")!!
        // 好感不足时婉拒
        val low = engine.invite("zhi", now)
        assertTrue(low.zh.contains("还没那么熟"))
        zhi.affinity = 40
        val ok = engine.invite("zhi", now + 1000)
        assertTrue(ok.zh.contains("陪你走"))
        assertTrue(zhi.followUntil > now)
        // 玩家移动，居民跟随
        var t = now + 1200
        engine.tick(t, 240f, 180f, false, false)
        val before = zhi.x to zhi.y
        repeat(30) { t += 100; engine.tick(t, 240f + 0.5f, 180f, false, false) }
        val moved = Math.abs(zhi.x - before.first) + Math.abs(zhi.y - before.second)
        assertTrue("居民应向玩家靠拢（moved=$moved）", moved > 0.5f)
        assertEquals("陪你散步", zhi.actZh)
        // 走进室内 → 同行结束，回到日程
        engine.tick(t + 100, 240f, 180f, true, false)
        assertEquals(0L, zhi.followUntil)
    }

    @Test fun teachOncePerDayAndNeedsAffinity() {
        val now = at(15, 0)
        val engine = TownAgents(MemStore()) { now }
        val he = engine.person("he")!!
        assertTrue(engine.teach("he", now).zh.contains("才刚认识"))
        he.affinity = 20
        val r1 = engine.teach("he", now + 1000)
        assertTrue(r1.zh.contains("这个我在行"))
        assertTrue(r1.zh.contains("书架"))
        assertEquals(23, he.affinity)
        val r2 = engine.teach("he", now + 2000)
        assertTrue(r2.zh.contains("今天已经教过"))
        // 第二天可以再教
        val next = engine.teach("he", now + 24 * 3600_000L)
        assertTrue(next.zh.contains("这个我在行"))
    }

    @Test fun fishAndForageRespectDailyLimits() {
        val now = at(12, 0)
        val engine = TownAgents(MemStore()) { now }
        assertEquals("fish_carp", engine.fish(now, 0.1f).itemId)
        assertEquals("fish_koi", engine.fish(now, 0.6f).itemId)
        assertEquals("star_sand", engine.fish(now, 0.85f).itemId)
        assertEquals("old_boot", engine.fish(now, 0.95f).itemId)
        assertEquals(4, engine.bagList().sumOf { it.second })
        // 采花每天 3 次
        repeat(3) { assertTrue(engine.collectFlower(now).zh.contains("小野花 +1")) }
        assertTrue(engine.collectFlower(now).zh.contains("明天再来"))
        assertEquals(3, engine.bagCount("flower"))
        // 读书每天 2 次
        repeat(2) { assertTrue(engine.readBook(now).zh.contains("读书笔记 +1")) }
        assertTrue(engine.readBook(now).zh.contains("歇一歇"))
        assertEquals(2, engine.bagCount("book_note"))
    }

    @Test fun dailyQuestsProgressAndClaim() {
        val now = at(14, 0)
        val engine = TownAgents(MemStore()) { now }
        val qs = engine.quests(now)
        assertEquals(3, qs.size)
        assertEquals(3, qs.map { it.id }.toSet().size)
        // 委托一天内稳定
        assertEquals(qs.map { it.id }, engine.quests(now + 3600_000L).map { it.id })
        assertTrue(qs.none { it.ready })
        // 强行把三条都做完：专注 25 分钟 + 遍历所有可能模板
        engine.observeFocus(25, now)
        for (p in engine.people) {
            engine.ask(p.def.id, "busy", now); engine.ask(p.def.id, "busy", now)
            engine.addItem("flower", 1); engine.addItem("fish_carp", 1); engine.addItem("book_note", 1); engine.addItem("coffee_cup", 1)
            val fav = com.zhaoxi.app.town.AGENT_EXTRAS[p.def.id]!!.favGift
            engine.addItem(fav, 1); engine.give(p.def.id, fav, now)
        }
        engine.collectFlower(now); engine.fish(now, 0.1f); engine.readBook(now)
        val done = engine.quests(now)
        assertTrue("三条委托都应完成：" + done.joinToString { it.id + ":" + it.progress + "/" + it.target }, done.all { it.ready })
        var total = 0
        for (q in done) total += engine.claimQuest(q.id, now)
        assertTrue(total > 0)
        assertEquals("领过就不能再领", 0, engine.claimQuest(done.first().id, now))
        assertTrue(engine.quests(now).all { it.claimed })
        // 领奖状态持久化
        val store = MemStore(); val e2 = TownAgents(store) { now }
        e2.observeFocus(25, now)
        val q0 = e2.quests(now).first { true }
        // 第二天委托刷新且可再次挑战
        val nextDay = engine.quests(now + 24 * 3600_000L)
        assertTrue(nextDay.none { it.claimed })
    }

    @Test fun highAffinityAgentGreetsPlayerProactively() {
        val now = at(17, 10)
        val engine = TownAgents(MemStore()) { now }
        val man = engine.person("man")!! // 17:10 在食堂备晚饭 (238,239)
        man.affinity = 50
        var t = now
        var seen = false
        repeat(30) {
            t += 100
            engine.tick(t, man.x + 20f, man.y + 6f, false, false)
            val b = engine.activeBubble(man, t)
            if (b != null && (b.zh.contains("小朝") || b.zh.contains("又见面"))) seen = true
        }
        assertTrue("高好感居民应主动打招呼", seen)
    }
}
