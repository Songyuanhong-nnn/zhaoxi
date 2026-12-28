package com.zhaoxi.app.focus

import kotlin.random.Random

/** v2.10：游戏厅纯逻辑（2048 滑动合并 / 舒尔特方格洗牌 / 色词干扰题），便于单元测试。 */
object FocusGames {
    data class SlideResult(val board: List<Int>, val gained: Int, val moved: Boolean)

    /** 单行向左合并：相同数字只合并一次，如 [2,2,4,0] → [4,4,0,0]。返回新行与得分。 */
    fun slideLine(line: List<Int>): Pair<List<Int>, Int> {
        val nums = line.filter { it != 0 }
        val out = ArrayList<Int>(line.size)
        var gained = 0
        var i = 0
        while (i < nums.size) {
            if (i + 1 < nums.size && nums[i] == nums[i + 1]) {
                val v = nums[i] * 2
                out.add(v); gained += v; i += 2
            } else {
                out.add(nums[i]); i += 1
            }
        }
        while (out.size < line.size) out.add(0)
        return out to gained
    }

    /** 方向：0 左、1 上、2 右、3 下。 */
    fun slide(board: List<Int>, size: Int, dir: Int): SlideResult {
        val next = IntArray(board.size)
        var gained = 0
        for (idx in 0 until size) {
            val line = when (dir) {
                0, 2 -> (0 until size).map { c -> board[idx * size + c] }
                else -> (0 until size).map { r -> board[r * size + idx] }
            }
            val oriented = if (dir == 0 || dir == 1) line else line.reversed()
            val (merged, g) = slideLine(oriented)
            gained += g
            val finalLine = if (dir == 0 || dir == 1) merged else merged.reversed()
            for (k in 0 until size) {
                when (dir) {
                    0, 2 -> next[idx * size + k] = finalLine[k]
                    else -> next[k * size + idx] = finalLine[k]
                }
            }
        }
        val list = next.toList()
        return SlideResult(list, gained, list != board)
    }

    fun canMove(board: List<Int>, size: Int): Boolean {
        if (board.any { it == 0 }) return true
        for (d in 0..3) if (slide(board, size, d).moved) return true
        return false
    }

    /** 在随机空格生成 2（90%）或 4（10%）；无空格返回原盘。 */
    fun spawn(board: List<Int>, size: Int, rng: Random = Random.Default): List<Int> {
        val empties = board.indices.filter { board[it] == 0 }
        if (empties.isEmpty()) return board
        val at = empties[rng.nextInt(empties.size)]
        val v = if (rng.nextInt(10) == 0) 4 else 2
        return board.toMutableList().also { it[at] = v }
    }

    fun newBoard(size: Int, rng: Random = Random.Default): List<Int> =
        spawn(spawn(List(size * size) { 0 }, size, rng), size, rng)

    /** 舒尔特方格：1..n² 的随机排列。 */
    fun schulte(size: Int, rng: Random = Random.Default): List<Int> =
        (1..size * size).shuffled(rng)

    data class StroopQuestion(val word: String, val ink: String)

    /** 色词干扰题：文字含义与墨水颜色尽量不一致；只有一种颜色时无法错开。 */
    fun stroopQuestion(colors: List<String>, rng: Random = Random.Default): StroopQuestion {
        require(colors.size >= 2)
        val wordIdx = rng.nextInt(colors.size)
        var inkIdx = rng.nextInt(colors.size)
        while (inkIdx == wordIdx) inkIdx = rng.nextInt(colors.size)
        return StroopQuestion(colors[wordIdx], colors[inkIdx])
    }

    /** 舒尔特用时格式化：12.3 秒。 */
    fun fmtSec(ms: Long): String {
        val tenth = (ms / 100) % 10
        return "${ms / 1000}.$tenth"
    }
}
