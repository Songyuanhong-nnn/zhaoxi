package com.zhaoxi.app

import com.zhaoxi.app.data.AppData
import com.zhaoxi.app.data.DiaryEntry
import com.zhaoxi.app.data.FocusProgress
import com.zhaoxi.app.data.MemoryItem
import com.zhaoxi.app.data.TaskItem
import com.zhaoxi.app.data.TaskStore
import com.zhaoxi.app.data.TaskType
import com.zhaoxi.app.data.WeeklyReview
import com.zhaoxi.app.focus.FocusGames
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import kotlin.random.Random

/** v2.10：游戏厅逻辑、一周复盘、日记与回忆录持久化。 */
class V2100Test {

    // ---------------- 2048 ----------------

    @Test fun slideLineMergesOnce() {
        assertEquals(listOf(4, 4, 0, 0) to 4, FocusGames.slideLine(listOf(2, 2, 4, 0)))
        assertEquals(listOf(4, 4, 0, 0) to 8, FocusGames.slideLine(listOf(2, 2, 2, 2)))
        assertEquals(listOf(8, 0, 0, 0) to 8, FocusGames.slideLine(listOf(0, 4, 4, 0)))
        assertEquals(listOf(2, 4, 8, 0) to 0, FocusGames.slideLine(listOf(2, 4, 8, 0)))
    }

    @Test fun slideDirectionsAndSpawn() {
        val size = 2
        // 2 2
        // 0 2
        val b = listOf(2, 2, 0, 2)
        val left = FocusGames.slide(b, size, 0)
        assertEquals(listOf(4, 0, 2, 0), left.board)
        assertEquals(4, left.gained)
        assertTrue(left.moved)
        val up = FocusGames.slide(b, size, 1)
        assertEquals(listOf(2, 4, 0, 0), up.board)
        val right = FocusGames.slide(b, size, 2)
        assertEquals(listOf(0, 4, 0, 2), right.board)
        val down = FocusGames.slide(b, size, 3)
        assertEquals(listOf(0, 0, 2, 4), down.board)
        // 满盘无合并
        assertFalse(FocusGames.canMove(listOf(2, 4, 8, 16), 2))
        assertFalse(FocusGames.slide(listOf(2, 4, 8, 16), 2, 0).moved)
        // 生成
        val rng = Random(7)
        val nb = FocusGames.newBoard(4, rng)
        assertEquals(2, nb.count { it != 0 })
        assertEquals(16, nb.size)
    }

    // ---------------- 舒尔特 / 色词 ----------------

    @Test fun schulteIsPermutation() {
        for (n in 3..6) {
            val g = FocusGames.schulte(n, Random(n))
            assertEquals(n * n, g.size)
            assertEquals((1..n * n).toList(), g.sorted())
        }
    }

    @Test fun stroopInkDiffersFromWord() {
        val colors = listOf("红", "黄", "蓝", "绿")
        val rng = Random(11)
        repeat(50) {
            val q = FocusGames.stroopQuestion(colors, rng)
            assertTrue(q.word in colors && q.ink in colors)
            assertNotEquals(q.word, q.ink)
        }
        assertEquals("12.3", FocusGames.fmtSec(12_340))
    }

    // ---------------- 一周复盘 ----------------

    private fun task(id: String, date: String, done: Boolean, important: Boolean = false, deadline: Boolean = false, time: String? = "09:00") =
        TaskItem(id = id, title = "T-$id", type = TaskType.TASK, date = date, time = time, done = done, important = important, isDeadline = deadline)

    @Test fun weeklyReviewCountsAndNextWeekOrder() {
        val today = LocalDate.of(2026, 12, 30) // 周三；本周 12-28 ~ 01-03
        val data = AppData(
            tasks = listOf(
                task("a", "2026-12-28", true),
                task("b", "2026-12-29", false),
                task("c", "2026-12-31", true),
                task("old", "2026-12-20", false),        // 过期
                task("next1", "2027-01-04", false, deadline = true),
                task("next2", "2027-01-05", false, important = true),
                task("next3", "2027-01-06", false, important = true)
            ),
            checkins = setOf("2026-12-28", "2026-12-29", "2026-12-20"),
            focus = FocusProgress(dayMinutes = mapOf("2026-12-28" to 30, "2026-12-29" to 45, "2026-12-30" to 25)),
            memories = listOf(
                MemoryItem("m1", "看电影", "电影", "2026-12-28", photos = listOf("a.jpg")),
                MemoryItem("m2", "吃火锅", "聚餐", "2026-12-29"),
                MemoryItem("m3", "去上海", "旅行", "2026-11-20")
            )
        )
        val s = WeeklyReview.build(data, today, 0)
        assertEquals("2026-12-28", s.weekStart.toString())
        assertEquals("2027-01-03", s.weekEnd.toString())
        assertEquals(3, s.totalTasks)
        assertEquals(2, s.doneTasks)
        assertEquals(66, s.completionRate)
        assertEquals(100, s.focusMinutes)
        assertEquals(listOf(30, 45, 25, 0, 0, 0, 0), s.focusByDay)
        assertEquals(2, s.checkinDays)
        assertEquals(2, s.memoriesCount)
        // 12-20 的 old 和 12-29 未完成的 b 都已过期
        assertEquals(2, s.overdue)
        // 下周：重要优先 → 截止 → 时间
        assertEquals(listOf("next2", "next3", "next1"), s.nextWeek.map { it.id })
        val text = WeeklyReview.toShareText(s)
        assertTrue(text.contains("一周复盘"))
        assertTrue(text.contains("完成事项：2/3（66%）"))
        assertTrue(text.contains("专注时长：100 分钟"))
        assertTrue(text.contains("记录回忆：2 段"))
        assertTrue(text.contains("电影×1"))
        val en = WeeklyReview.toShareText(s, en = true)
        assertTrue(en.contains("Weekly Review"))
        assertTrue(en.contains("Tasks done: 2/3"))
    }

    // ---------------- 持久化 ----------------

    @Test fun diaryAndMemoriesRoundTrip() {
        val data = AppData(
            diary = listOf(DiaryEntry("2026-12-28", "今天不错", "😊", updatedAt = 99L, tags = listOf("学习", "美食"), photos = listOf("p1.jpg"), gratitude = "一杯好咖啡", weather = "☀️晴")),
            memories = listOf(MemoryItem("m9", "第一次看海", "旅行", "2026-12-27", text = "风很大", photos = listOf("a.jpg", "b.jpg"), createdAt = 123L))
        )
        val back = TaskStore.decode(TaskStore.encode(data))
        assertEquals(1, back.diary.size)
        val d = back.diary[0]
        assertEquals(listOf("学习", "美食"), d.tags)
        assertEquals(listOf("p1.jpg"), d.photos)
        assertEquals("一杯好咖啡", d.gratitude)
        assertEquals("☀️晴", d.weather)
        assertEquals(1, back.memories.size)
        val m = back.memories[0]
        assertEquals("第一次看海", m.title)
        assertEquals("旅行", m.tag)
        assertEquals(listOf("a.jpg", "b.jpg"), m.photos)
        assertEquals("风很大", m.text)
        // 旧数据无 memories 也能解码
        val legacy = TaskStore.decode("{\"tasks\":[],\"diary\":[{\"date\":\"2026-01-01\",\"text\":\"旧日记\",\"mood\":\"🙂\"}]}")
        assertEquals("旧日记", legacy.diary[0].text)
        assertTrue(legacy.diary[0].tags.isEmpty())
        assertTrue(legacy.memories.isEmpty())
    }
}
