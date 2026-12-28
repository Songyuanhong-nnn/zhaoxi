package com.zhaoxi.app.town

import com.zhaoxi.app.ui.screens.TownScene
import com.zhaoxi.app.ui.screens.TownWorldGeometry
import java.util.PriorityQueue
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.sqrt

/**
 * 小镇网格 A* 寻路 + 视线平滑（纯 Kotlin，可 JVM 单测）。
 * 解决旧版手写直线途经点在障碍物边缘斜顶、垂直跳点来回抖动导致的「卡脚 / 原地踏步 / 脚贴墙」。
 * 规则：
 *  1. 先走直线，若整条线段可行走直接直达；
 *  2. 网格 A* 八方向搜索但**禁止斜穿墙角**（斜向移动要求相邻两个正交格均可走）；
 *  3. 路径拉绳平滑（string-pulling），每一段都经过密集采样 walkable 校验；
 *  4. 终点严格保留调用方给的目标点（可达且走满最后一步），不做随机偏移。
 */
object TownNav {
    private const val CELL = 7f
    private const val MIN_X = 12f
    private const val MAX_X = 1268f
    private const val MIN_Y = 42f
    private const val MAX_Y = 810f
    private val COLS = ceil(((MAX_X - MIN_X) / CELL).toDouble()).toInt()
    private val ROWS = ceil(((MAX_Y - MIN_Y) / CELL).toDouble()).toInt()
    private val N = COLS * ROWS

    @Volatile private var cachedTownWalk: BooleanArray? = null
    @Volatile private var cachedEdgeOk: BooleanArray? = null

    private fun walkGrid(): BooleanArray {
        cachedTownWalk?.let { return it }
        val arr = BooleanArray(N)
        for (r in 0 until ROWS) {
            for (c in 0 until COLS) {
                arr[r * COLS + c] = TownWorldGeometry.walkable(TownScene.TOWN, centerX(c), centerY(r))
            }
        }
        val edges = BooleanArray(N * 8)
        for (r in 0 until ROWS) {
            for (c in 0 until COLS) {
                val idx = r * COLS + c
                if (!arr[idx]) continue
                for (k in 0 until 8) {
                    val d = DIRS[k]
                    val nc = c + d[0]; val nr = r + d[1]
                    if (nc < 0 || nc >= COLS || nr < 0 || nr >= ROWS) continue
                    val nIdx = nr * COLS + nc
                    if (!arr[nIdx]) continue
                    if (d[0] != 0 && d[1] != 0 && (!arr[r * COLS + nc] || !arr[nr * COLS + c])) continue
                    if (canWalkLine(TownScene.TOWN, centerX(c), centerY(r), centerX(nc), centerY(nr))) edges[idx * 8 + k] = true
                }
            }
        }
        cachedEdgeOk = edges
        cachedTownWalk = arr
        return arr
    }

    private fun centerX(c: Int): Float = MIN_X + (c + 0.5f) * CELL
    private fun centerY(r: Int): Float = MIN_Y + (r + 0.5f) * CELL
    private fun colOf(x: Float): Int = (((x - MIN_X) / CELL).toInt()).coerceIn(0, COLS - 1)
    private fun rowOf(y: Float): Int = (((y - MIN_Y) / CELL).toInt()).coerceIn(0, ROWS - 1)

    /** 线段可行走校验：每 1.2px 采样一次，确保角色脚底不会切过任何障碍角、水面或墙体。 */
    fun canWalkLine(scene: TownScene, x0: Float, y0: Float, x1: Float, y1: Float): Boolean {
        val dx = x1 - x0
        val dy = y1 - y0
        val d = sqrt(dx * dx + dy * dy)
        val steps = (d / 1.2f).toInt().coerceAtLeast(1)
        for (i in 0..steps) {
            val t = i.toFloat() / steps
            if (!TownWorldGeometry.walkable(scene, x0 + dx * t, y0 + dy * t)) return false
        }
        return true
    }

    private fun nearestWalkCell(w: BooleanArray, x: Float, y: Float): Int? {
        val c0 = colOf(x); val r0 = rowOf(y)
        var best = -1
        var bestD = Float.MAX_VALUE
        for (rad in 0..14) {
            for (dr in -rad..rad) {
                for (dc in -rad..rad) {
                    if (kotlin.math.abs(dr) != rad && kotlin.math.abs(dc) != rad) continue
                    val c = c0 + dc; val r = r0 + dr
                    if (c < 0 || c >= COLS || r < 0 || r >= ROWS) continue
                    val idx = r * COLS + c
                    if (!w[idx]) continue
                    val dx = centerX(c) - x; val dy = centerY(r) - y
                    val dd = dx * dx + dy * dy
                    if (dd < bestD) { bestD = dd; best = idx }
                }
            }
            if (best >= 0 && rad >= 1) return best
            if (rad == 0 && best >= 0) return best
        }
        return if (best >= 0) best else null
    }

    private val DIRS = arrayOf(
        intArrayOf(1, 0, 10), intArrayOf(-1, 0, 10), intArrayOf(0, 1, 10), intArrayOf(0, -1, 10),
        intArrayOf(1, 1, 14), intArrayOf(1, -1, 14), intArrayOf(-1, 1, 14), intArrayOf(-1, -1, 14)
    )

    /** A* 在小镇网格上搜索格子中心路径（含终点格，不含起点格）；找不到返回 null。 */
    private fun astarCells(w: BooleanArray, edges: BooleanArray, startIdx: Int, goalIdx: Int): List<Int>? {
        if (startIdx == goalIdx) return emptyList()
        val g = FloatArray(N) { Float.MAX_VALUE }
        val f = FloatArray(N) { Float.MAX_VALUE }
        val came = IntArray(N) { -1 }
        val closed = BooleanArray(N)
        val gc = goalIdx % COLS; val gr = goalIdx / COLS
        fun heur(idx: Int): Float {
            val c = idx % COLS; val r = idx / COLS
            val dx = abs(c - gc); val dy = abs(r - gr)
            return (dx + dy - 0.6f * minOf(dx, dy)).toFloat()
        }
        g[startIdx] = 0f; f[startIdx] = heur(startIdx)
        val open = PriorityQueue<Int>(compareBy { f[it] })
        open.add(startIdx)
        var expanded = 0
        while (open.isNotEmpty() && expanded < 60000) {
            val cur = open.poll()
            if (closed[cur]) continue
            if (cur == goalIdx) {
                val rev = ArrayList<Int>()
                var n = goalIdx
                while (n != -1 && n != startIdx) { rev.add(n); n = came[n] }
                rev.reverse()
                return rev
            }
            closed[cur] = true
            expanded++
            val cc = cur % COLS; val rr = cur / COLS
            for (k in 0 until 8) {
                val d = DIRS[k]
                if (!edges[cur * 8 + k]) continue
                val nc = cc + d[0]; val nr = rr + d[1]
                val nIdx = nr * COLS + nc
                val cost = d[2] * 0.1f
                val ng = g[cur] + cost
                if (ng < g[nIdx]) {
                    came[nIdx] = cur; g[nIdx] = ng; f[nIdx] = ng + heur(nIdx)
                    open.add(nIdx)
                }
            }
        }
        return null
    }

    /**
     * 从 (fromX, fromY) 到 (toX, toY) 的平滑可行走路径点列表（最后一个点精确等于目标点，前提是目标点可行走）。
     */
    fun findPath(scene: TownScene, fromX: Float, fromY: Float, toX: Float, toY: Float): List<Pair<Float, Float>> {
        if (scene != TownScene.TOWN) {
            return if (canWalkLine(scene, fromX, fromY, toX, toY)) listOf(Pair(toX, toY)) else listOf(Pair(toX, toY))
        }
        val goalW = TownWorldGeometry.nearestWalkable(scene, toX, toY, 60f)
        val gx = if (TownWorldGeometry.walkable(scene, toX, toY)) toX else goalW.x
        val gy = if (TownWorldGeometry.walkable(scene, toX, toY)) toY else goalW.y
        if (canWalkLine(scene, fromX, fromY, gx, gy)) return listOf(Pair(gx, gy))

        val w = walkGrid()
        val edges = cachedEdgeOk!!
        val sCell = nearestWalkCell(w, fromX, fromY) ?: return listOf(Pair(gx, gy))
        val gCell = nearestWalkCell(w, gx, gy) ?: return listOf(Pair(gx, gy))
        val cells = astarCells(w, edges, sCell, gCell)

        val raw = ArrayList<Pair<Float, Float>>()
        raw.add(Pair(fromX, fromY))
        if (cells != null) {
            for (idx in cells) {
                val p = Pair(centerX(idx % COLS), centerY(idx / COLS))
                if (TownWorldGeometry.walkable(scene, p.first, p.second)) raw.add(p)
            }
        }
        // 确保最后一段到精确目标点本身也 100% 可行走：必要时插入一个可达中转点
        val lastBeforeGoal = if (raw.isNotEmpty()) raw.last() else Pair(fromX, fromY)
        if (!canWalkLine(scene, lastBeforeGoal.first, lastBeforeGoal.second, gx, gy)) {
            var foundMid: Pair<Float, Float>? = null
            outer@ for (rad in listOf(5f, 9f, 14f, 20f, 28f)) {
                for (k in 0 until 24) {
                    val a = (2.0 * Math.PI * k / 24.0)
                    val mx = gx + (kotlin.math.cos(a) * rad).toFloat()
                    val my = gy + (kotlin.math.sin(a) * rad).toFloat()
                    if (!TownWorldGeometry.walkable(scene, mx, my)) continue
                    if (canWalkLine(scene, mx, my, gx, gy) && canWalkLine(scene, lastBeforeGoal.first, lastBeforeGoal.second, mx, my)) {
                        foundMid = Pair(mx, my); break@outer
                    }
                }
            }
            if (foundMid != null) raw.add(foundMid)
        }
        raw.add(Pair(gx, gy))

        // 拉绳平滑：只保留可见转折点，最后一点恒为 (gx, gy)
        val out = ArrayList<Pair<Float, Float>>()
        var i = 0
        var guard = 0
        while (i < raw.size - 1 && guard++ < 200) {
            var j = raw.size - 1
            while (j > i + 1 && !canWalkLine(scene, raw[i].first, raw[i].second, raw[j].first, raw[j].second)) j--
            val nxt = raw[j]
            if (out.isEmpty() || out.last().first != nxt.first || out.last().second != nxt.second) out.add(nxt)
            i = j
        }
        if (out.isEmpty() || out.last().first != gx || out.last().second != gy) out.add(Pair(gx, gy))
        return out
    }
}
