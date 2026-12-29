package com.zhaoxi.app

import com.zhaoxi.app.focus.FocusGames
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

/** v2.14.7：舒尔特「点完再点下一关/切尺寸/快速连点」进程闪退根因回归测试。 */
class V2147SchulteTest {

    @Test
    fun rapidMixedActionsNeverBreakInvariants() {
        val rng = Random(20261229L)
        var st = FocusGames.schulteIdle(4, 0)
        var now = 1_000_000L
        repeat(20_000) {
            now += rng.nextInt(0, 50)
            when (rng.nextInt(8)) {
                0 -> st = FocusGames.schulteIdle(rng.nextInt(3, 7), rng.nextInt(0, 3))
                1, 2 -> st = FocusGames.schulteStart(rng.nextInt(3, 7), rng.nextInt(0, 3), now)
                3 -> st = FocusGames.schulteNextLevel(st, now)
                4 -> st = FocusGames.schulteTick(st, now)
                else -> {
                    val idx = rng.nextInt(-2, st.size * st.size + 2)
                    val r = FocusGames.schulteClick(st, idx, now)
                    st = r.state
                }
            }
            if (st.active) {
                assertEquals("active 时盘面大小必须等于 size²，绝不出现空列表/错尺寸", st.size * st.size, st.numbers.size)
            }
            assertTrue(st.done.size <= st.size * st.size)
            assertTrue(st.elapsedMs >= 0L)
            assertTrue(!(st.running && st.finished))
            // 验证当前格点击也绝不抛异常
            if (st.running) {
                val r2 = FocusGames.schulteClick(st, rng.nextInt(st.numbers.size), now)
                st = r2.state
            }
        }
    }

    @Test
    fun fullPlaythroughNextLevelAndReplayFlow() {
        var st = FocusGames.schulteStart(3, 0, 10_000L)
        // 3x3 正序通关
        val positions = IntArray(9)
        st.numbers.forEachIndexed { idx, v -> positions[v - 1] = idx }
        for (v in 1..9) {
            val r = FocusGames.schulteClick(st, positions[v - 1], 10_000L + v * 1000L)
            st = r.state
            if (v < 9) {
                assertTrue(r.correct && !r.completed)
                assertTrue(st.running)
            } else {
                assertTrue(r.correct && r.completed)
                assertFalse(st.running)
                assertTrue(st.finished)
                assertEquals(9_000L, st.elapsedMs)
            }
        }
        // 完成后再点格子不会改变分数或完成状态
        val after = FocusGames.schulteClick(st, positions[0], 30_000L)
        assertEquals(st, after.state)

        // 下一关 → 4×4 第 2 关
        st = FocusGames.schulteNextLevel(st, 40_000L)
        assertEquals(4, st.size)
        assertEquals(2, st.stageNo)
        assertTrue(st.running && st.numbers.size == 16)

        // 6×6 下一关循环回 3×3
        st = FocusGames.schulteStart(6, 2, 50_000L)
        assertEquals(4, st.stageNo)
        st = FocusGames.schulteNextLevel(st, 60_000L)
        assertEquals(3, st.size)
        assertEquals(1, st.stageNo)
    }

    @Test
    fun gameSchulteSourceNoLongerReadsOuterMutableListInsideAnimatedContent() {
        val f = File("src/main/java/com/zhaoxi/app/ui/screens/GameHallScreen.kt")
        val text = f.readText(Charsets.UTF_8)
        assertFalse(text.contains("AnimatedContent(targetState = numbers.isNotEmpty()"))
        assertFalse(text.contains("val v = numbers[idx]"))
        assertTrue(text.contains("FocusGames.schulteClick(cur, idx, nowMs)"))
        assertTrue(text.contains("FocusGames.schulteNextLevel(st,"))
        assertTrue(text.contains("下一关 ${'$'}{st.nextLevelSize}"))
    }
}
