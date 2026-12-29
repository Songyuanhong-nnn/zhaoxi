package com.zhaoxi.app

import com.zhaoxi.app.data.TaskItem
import com.zhaoxi.app.data.TaskType
import com.zhaoxi.app.focus.FocusGames
import com.zhaoxi.app.town.LifeSceneKind
import com.zhaoxi.app.town.TownLifeConnect
import com.zhaoxi.app.town.TownNav
import com.zhaoxi.app.ui.screens.PrivacyConsent
import com.zhaoxi.app.ui.screens.TownScene
import com.zhaoxi.app.ui.screens.TownWorldGeometry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate

/** v2.14.9：舒尔特切换加固、日程本入口、隐私强制阅读与邮箱说明、小镇真实行程联动与彩灯平滑。 */
class V2149FeaturesTest {

    private fun task(
        id: String,
        title: String,
        type: TaskType,
        date: LocalDate,
        time: String? = null,
        source: String = "manual",
        place: String = "",
        note: String = "",
        done: Boolean = false
    ) = TaskItem(
        id = id, title = title, type = type, date = date.toString(), time = time,
        done = done, source = source, place = place, note = note, createdAt = id.hashCode().toLong() + 10_000L
    )

    @Test
    fun privacyConsentRequiresBottomTimerAndCheckboxTogether() {
        val minS = PrivacyConsent.MIN_READ_SECONDS
        assertTrue(minS >= 10)
        assertTrue(PrivacyConsent.canConfirmRead(reachedBottom = true, elapsedSec = minS, checked = true))
        assertTrue(PrivacyConsent.canConfirmRead(reachedBottom = true, elapsedSec = minS + 30, checked = true))
        assertFalse(PrivacyConsent.canConfirmRead(reachedBottom = false, elapsedSec = minS + 30, checked = true))
        assertFalse(PrivacyConsent.canConfirmRead(reachedBottom = true, elapsedSec = minS - 1, checked = true))
        assertFalse(PrivacyConsent.canConfirmRead(reachedBottom = true, elapsedSec = minS + 30, checked = false))
        assertFalse(PrivacyConsent.canConfirmRead(reachedBottom = false, elapsedSec = 0, checked = false))
    }

    @Test
    fun privacyPolicyClearlyExplainsEmailRegistrationLoginAndOffline() {
        val text = PrivacyConsent.sections.joinToString("\n") { it.title + "\n" + it.body }
        assertTrue(PrivacyConsent.sections.size >= 5)
        for (kw in listOf("邮箱", "注册", "登录", "验证码", "找回密码", "离线")) {
            assertTrue("privacy policy missing keyword: $kw", text.contains(kw))
        }
        val src = File("src/main/java/com/zhaoxi/app/ui/screens/PrivacyConsent.kt").readText(Charsets.UTF_8)
        assertTrue(src.contains("snapshotFlow { Triple("))
        assertTrue(src.contains("canConfirmRead("))
        val cloud = File("src/main/java/com/zhaoxi/app/ui/screens/CloudScreen.kt").readText(Charsets.UTF_8)
        assertTrue(cloud.contains("requirePrivacyThen {"))
        val main = File("src/main/java/com/zhaoxi/app/MainActivity.kt").readText(Charsets.UTF_8)
        assertTrue(main.contains("!privacyAccepted -> -2"))
    }

    @Test
    fun lifeConnectDetectsMovieAndTravelOnSameDayOnly() {
        val today = LocalDate.now()
        val tasks = listOf(
            task("m1", "晚上和朋友去看电影", TaskType.MOVIE, today, "19:30"),
            task("t1", "去杭州旅行", TaskType.TRIP, today, "08:00"),
            task("prep", "预订往返车票/机票", TaskType.TRIP, today, "10:30", source = "travel_prep:t1"),
            task("hw", "写电影观后感作业", TaskType.HOMEWORK, today, "20:00"),
            task("exam", "电影史期末考试", TaskType.EXAM, today, "09:00"),
            task("tomorrow", "明天去看电影", TaskType.MOVIE, today.plusDays(1), "19:00"),
            task("code", "写项目代码", TaskType.TASK, today, "14:00"),
            task("meeting", "组会讨论", TaskType.MEETING, today, "15:00")
        )
        val scenes = TownLifeConnect.detectToday(tasks, today)
        assertEquals(2, scenes.size)
        assertEquals(LifeSceneKind.TRAVEL, scenes[0].kind)
        assertEquals(LifeSceneKind.MOVIE, scenes[1].kind)
        assertEquals(TownLifeConnect.TRAVEL_HOTSPOT_ID, scenes[0].hotspot.id)
        assertEquals(TownLifeConnect.CINEMA_HOTSPOT_ID, scenes[1].hotspot.id)
        assertEquals("去杭州旅行", scenes[0].title)
    }

    @Test
    fun lifeConnectFiltersOrdinaryTasksAndDeduplicatesByKind() {
        val today = LocalDate.now()
        assertTrue(TownLifeConnect.detectToday(emptyList(), today).isEmpty())
        assertTrue(
            TownLifeConnect.detectToday(
                listOf(
                    task("a", "写代码", TaskType.TASK, today),
                    task("b", "交作业", TaskType.HOMEWORK, today),
                    task("c", "订酒店", TaskType.SHOPPING, today, source = "travel_prep:x")
                ),
                today
            ).isEmpty()
        )
        val noteHit = task("n1", "晚间放松", TaskType.TASK, today, "20:00", place = "万达影院", note = "看最新上映的电影")
        val mLate = task("mLate", "午夜场电影", TaskType.MOVIE, today, "23:00", done = true)
        val mEarly = task("mEarly", "下午场电影", TaskType.MOVIE, today, "14:00")
        val moviesOnly = TownLifeConnect.detectToday(listOf(noteHit, mLate, mEarly), today)
        assertEquals(1, moviesOnly.size)
        assertEquals(LifeSceneKind.MOVIE, moviesOnly[0].kind)
        assertEquals("下午场电影", moviesOnly[0].title)
    }

    @Test
    fun lifeSceneApproachPointsAreWalkableAndReachableFromSpawn() {
        val oldBlocker = TownNav.extraBlocker
        TownNav.extraBlocker = null
        try {
            for (h in listOf(TownLifeConnect.cinemaHotspot(), TownLifeConnect.travelHotspot())) {
                val ap = TownWorldGeometry.approachPoint(h)
                assertTrue("approach not walkable for ${h.id}: $ap", TownWorldGeometry.walkable(TownScene.TOWN, ap.x, ap.y))
                assertTrue("hotspot itself walkable for ${h.id}", TownWorldGeometry.walkable(TownScene.TOWN, h.x, h.y))
                val path = TownNav.findPath(TownScene.TOWN, 236f, 182f, ap.x, ap.y)
                assertTrue("path should reach ${h.id}, got ${path.size} waypoints", path.isNotEmpty())
            }
        } finally {
            TownNav.extraBlocker = oldBlocker
        }
    }

    @Test
    fun schulteIdleAlwaysHasFullBoardAndHallHasNoOverlappingAnimatedContent() {
        for (s in 3..6) {
            for (v in 0..2) {
                val idle = FocusGames.schulteIdle(s, v)
                assertEquals(s * s, idle.numbers.size)
                assertEquals(s * s, idle.numbers.toSet().size)
                assertEquals(s, idle.size)
                assertFalse(idle.running)
                val started = FocusGames.schulteStart(s, v, 1_000L)
                assertEquals(s * s, started.numbers.size)
            }
        }
        val hall = File("src/main/java/com/zhaoxi/app/ui/screens/GameHallScreen.kt").readText(Charsets.UTF_8)
        assertFalse(hall.contains("AnimatedContent(targetState = numbers"))
        assertFalse(hall.contains("val v = numbers[idx]"))
        assertFalse(hall.contains("enabled = !st.running"))
        assertTrue(hall.contains("FocusGames.schulteClick(cur, idx, nowMs)"))
        assertTrue(hall.contains("BackHandler(enabled = game != null) { game = null }"))
        val cal = File("src/main/java/com/zhaoxi/app/ui/screens/CalendarScreen.kt").readText(Charsets.UTF_8)
        assertTrue(cal.contains("\"日程本\""))
        assertTrue(cal.contains("RichDiaryScreen("))
        assertTrue(cal.contains("embedded = true"))
    }

    @Test
    fun lightAndBuntingSourcesAreSmoothAndSwingUsesOriginalSeatIndex() {
        val tg = File("src/main/java/com/zhaoxi/app/ui/screens/TownGame.kt").readText(Charsets.UTF_8)
        assertTrue(tg.contains("一条连续平滑悬垂彩绳"))
        assertFalse(tg.contains("sin(t * 1.7f + k)"))
        assertFalse(tg.contains("val blink = 0.65f + 0.35f * sin(t * 5f)"))
        val nm = File("src/main/java/com/zhaoxi/app/ui/screens/TownNewModels.kt").readText(Charsets.UTF_8)
        assertTrue(nm.contains("listOf(sx2, sin(a), sy2, k.toFloat())"))
        assertFalse(nm.contains("topAnchorX = cx + cos(rot + idx * 0.7854f)"))
    }
}
