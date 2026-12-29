package com.zhaoxi.app.focus

import kotlin.random.Random

/** v2.10：游戏厅纯逻辑（2048 滑动合并 / 舒尔特方格洗牌 / 色词干扰题），便于单元测试。 */
object FocusGames {
    data class SlideResult(val board: List<Int>, val gained: Int, val moved: Boolean)
    data class TileMotion(val from: Int, val to: Int, val value: Int, val consumed: Boolean)
    data class AnimSlideResult(val board: List<Int>, val motions: List<TileMotion>, val mergedCells: Set<Int>, val gained: Int, val moved: Boolean)

    /** 2048 轨迹计算：每块方块从哪格滑到哪格、是否被合并消耗，供动画逐帧插值。 */
    fun slideAnimated(board: List<Int>, size: Int, dir: Int): AnimSlideResult {
        val next = IntArray(board.size)
        val motions = ArrayList<TileMotion>()
        val mergedCells = HashSet<Int>()
        var gained = 0
        for (lineIdx in 0 until size) {
            val positions = (0 until size).map { k ->
                when (dir) {
                    0 -> lineIdx * size + k
                    2 -> lineIdx * size + (size - 1 - k)
                    1 -> k * size + lineIdx
                    else -> (size - 1 - k) * size + lineIdx
                }
            }
            val items = positions.map { it to board[it] }.filter { it.second != 0 }
            var src = 0
            var out = 0
            while (src < items.size) {
                val dest = positions[out]
                val (p1, v1) = items[src]
                if (src + 1 < items.size && items[src + 1].second == v1) {
                    val p2 = items[src + 1].first
                    val nv = v1 * 2
                    next[dest] = nv
                    gained += nv
                    mergedCells.add(dest)
                    motions.add(TileMotion(p1, dest, v1, consumed = true))
                    motions.add(TileMotion(p2, dest, v1, consumed = false))
                    src += 2
                } else {
                    next[dest] = v1
                    motions.add(TileMotion(p1, dest, v1, consumed = false))
                    src += 1
                }
                out++
            }
        }
        val list = next.toList()
        return AnimSlideResult(list, motions, mergedCells, gained, list != board)
    }

    /** 舒尔特变种的目标顺序：0 正序 1→N；1 倒序 N→1；2 先奇后偶。 */
    fun schulteOrder(size: Int, variant: Int): List<Int> {
        val all = 1..size * size
        return when (variant) {
            1 -> all.reversed().toList()
            2 -> all.filter { it % 2 == 1 } + all.filter { it % 2 == 0 }
            else -> all.toList()
        }
    }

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

    /**
     * 舒尔特完整会话快照（原子状态，绝不出现「尺寸已变但 numbers 未变/已清空」的中间态）。
     * UI 层只持有单个 SchulteState，过渡动画/快速连点也不会触发 numbers[idx] 越界。
     */
    data class SchulteState(
        val size: Int = 4,
        val variant: Int = 0,
        val numbers: List<Int> = emptyList(),
        val done: Set<Int> = emptySet(),
        val running: Boolean = false,
        val finished: Boolean = false,
        val startedAt: Long = 0L,
        val elapsedMs: Long = 0L,
        val errors: Int = 0
    ) {
        val active: Boolean get() = running || finished
        val stageNo: Int get() = (size - 2).coerceAtLeast(1)
        val nextLevelSize: Int get() = if (size < 6) size + 1 else 3
    }

    data class SchulteClickResult(val state: SchulteState, val correct: Boolean, val completed: Boolean)

    fun schulteIdle(size: Int = 4, variant: Int = 0): SchulteState {
        val s = size.coerceIn(3, 6)
        return SchulteState(size = s, variant = variant.coerceIn(0, 2), numbers = schulte(s))
    }

    fun schulteStart(size: Int, variant: Int, nowMs: Long, rng: Random = Random.Default): SchulteState {
        val s = size.coerceIn(3, 6)
        val v = variant.coerceIn(0, 2)
        return SchulteState(
            size = s, variant = v, numbers = schulte(s, rng), done = emptySet(),
            running = true, finished = false, startedAt = nowMs, elapsedMs = 0L, errors = 0
        )
    }

    fun schulteNextLevel(cur: SchulteState, nowMs: Long, rng: Random = Random.Default): SchulteState =
        schulteStart(cur.nextLevelSize, cur.variant, nowMs, rng)

    fun schulteClick(cur: SchulteState, cellIndex: Int, nowMs: Long): SchulteClickResult {
        if (!cur.running || cur.finished || cellIndex !in cur.numbers.indices || cur.numbers.size != cur.size * cur.size) {
            return SchulteClickResult(cur, correct = false, completed = false)
        }
        val v = cur.numbers[cellIndex]
        val expected = schulteOrder(cur.size, cur.variant).getOrNull(cur.done.size)
        val nowElapsed = (nowMs - cur.startedAt).coerceAtLeast(0L)
        if (v == expected) {
            val nextDone = cur.done + v
            val justFinished = nextDone.size == cur.size * cur.size
            val next = cur.copy(
                done = nextDone,
                running = !justFinished,
                finished = justFinished,
                elapsedMs = if (justFinished) nowElapsed else cur.elapsedMs
            )
            return SchulteClickResult(next, correct = true, completed = justFinished)
        }
        return SchulteClickResult(cur.copy(errors = cur.errors + 1, elapsedMs = nowElapsed), correct = false, completed = false)
    }

    fun schulteTick(cur: SchulteState, nowMs: Long): SchulteState =
        if (cur.running) cur.copy(elapsedMs = (nowMs - cur.startedAt).coerceAtLeast(0L)) else cur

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
