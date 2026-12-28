package com.zhaoxi.app

import com.zhaoxi.app.weather.CityInfo
import com.zhaoxi.app.data.SchedulePriority
import com.zhaoxi.app.data.TaskItem
import com.zhaoxi.app.data.TaskType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDateTime

/** v2.9.0：重要日程优先卡 / 天气城市名去重 / 每日新闻生词数量。 */
class V290Test {
    private fun task(id: String, date: String, time: String?, type: TaskType = TaskType.MEETING,
                     important: Boolean = true, done: Boolean = false, deadline: Boolean = false) =
        TaskItem(id = id, title = "T-$id", type = type, date = date, time = time,
            isDeadline = deadline, important = important, done = done)

    @Test fun importantCardShowsNearestUpcomingOnly() {
        val now = LocalDateTime.of(2026, 12, 28, 10, 0)
        val tasks = listOf(
            task("a", "2027-01-02", "09:00"),           // 5 天后
            task("b", "2026-12-29", "14:00"),           // 明天
            task("c", "2026-12-28", "15:00", important = false), // 不重要
            task("d", "2026-12-28", "11:00", deadline = true),   // 截止日期不参与
            task("e", "2026-12-29", "09:00", done = true)        // 已完成
        )
        val cur = SchedulePriority.current(tasks, now)
        assertNotNull(cur)
        assertEquals("b", cur!!.task.id)
        assertFalse(cur.ongoing)
        assertEquals(2, cur.total) // a + b 两项：不重要 / 截止 / 已完成都不算
    }

    @Test fun ongoingTakesPriorityOverUpcoming() {
        val now = LocalDateTime.of(2026, 12, 28, 10, 30)
        val tasks = listOf(
            task("meeting", "2026-12-28", "10:00"),
            task("trip", "2026-12-30", "08:00", type = TaskType.TRIP)
        )
        val cur = SchedulePriority.current(tasks, now)!!
        assertEquals("meeting", cur.task.id)
        assertTrue(cur.ongoing)
        assertEquals(0.5f, SchedulePriority.ongoingFraction(now, cur.start, cur.end), 0.01f)
    }

    @Test fun deadlineAndExpiredAreIgnored() {
        val now = LocalDateTime.of(2026, 12, 28, 10, 0)
        val tasks = listOf(
            task("deadline", "2026-12-28", "12:00", deadline = true),
            task("old", "2026-12-20", "09:00"),
            task("normal", "2027-01-05", "09:00", important = false)
        )
        assertNull(SchedulePriority.current(tasks, now))
    }

    @Test fun countdownTextBuckets() {
        val now = LocalDateTime.of(2026, 12, 28, 10, 0)
        assertEquals("还有 5 天", SchedulePriority.countdown(now, now.plusDays(5).plusHours(2)))
        assertEquals("还有 3 小时", SchedulePriority.countdown(now, now.plusHours(3).plusMinutes(20)))
        assertEquals("还有 25 分钟", SchedulePriority.countdown(now, now.plusMinutes(25)))
    }

    @Test fun cityLabelDeduplicatesMunicipalityAndKeepsProvince() {
        assertEquals("北京", CityInfo("北京", "中国", "北京", "Asia/Shanghai", 39.9, 116.4).label)
        assertEquals("南京 · 江苏", CityInfo("南京", "中国", "江苏", "Asia/Shanghai", 32.06, 118.8).label)
        assertEquals("纽约 · 美国", CityInfo("纽约", "美国", "纽约州", "America/New_York", 40.7, -74.0).label)
        assertEquals("新加坡", CityInfo("新加坡", "新加坡", "", "Asia/Singapore", 1.35, 103.8).label)
    }

    @Test fun everyNewsArticleHasAtLeastThreeHighlightedKeyWords() {
        val candidates = listOf(
            File("src/main/assets/news_seed.json"),
            File("app/src/main/assets/news_seed.json")
        )
        val f = candidates.firstOrNull { it.exists() }
        assertNotNull("news_seed.json not found", f)
        val root = org.json.JSONObject(f!!.readText(Charsets.UTF_8))
        val arr = root.getJSONArray("articles")
        assertTrue(arr.length() >= 5)
        for (i in 0 until arr.length()) {
            val a = arr.getJSONObject(i)
            val vocab = a.getJSONArray("vocab")
            assertTrue("article ${a.optString("id")} has < 3 vocab", vocab.length() >= 3)
            val text = buildString {
                val paras = a.getJSONArray("paras")
                for (j in 0 until paras.length()) append(paras.getJSONArray(j).optString(0)).append(' ')
            }.lowercase()
            for (j in 0 until vocab.length()) {
                val w = vocab.getJSONArray(j).optString(0).lowercase()
                assertTrue("word '$w' missing in article ${a.optString("id")}", text.contains(w) || text.contains(w.dropLast(1)))
            }
        }
    }
}
