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

    private data class GridKey(val hasBlocker: Boolean, val version: Int, val lambdaId: Int)
    private data class GridPair(val w: BooleanArray, val edges: BooleanArray)
    private val gridLock = Any()
    private val gridLru = java.util.LinkedHashMap<GridKey, GridPair>(8, 0.75f, true)

    /** 动态封锁谓词（如未解锁区域的结界门）；null 表示无动态封锁，不影响原行为与几何单测。 */
    @Volatile var extraBlocker: ((Float, Float) -> Boolean)? = null
    @Volatile var extraBlockerVersion: Int = 0

    private fun passable(scene: TownScene, x: Float, y: Float): Boolean {
        if (!TownWorldGeometry.walkable(scene, x, y)) return false
        if (scene == TownScene.TOWN) {
            val b = extraBlocker
            if (b != null && b(x, y)) return false
        }
        return true
    }

    private val tierBlockerCache = HashMap<Int, (Float, Float) -> Boolean>()

    /** 为指定小镇境界设置结界寻路封锁（同 tier 幂等复用同一 lambda 实例与版本号，绝不因重复进入而重建网格）。 */
    @Synchronized
    fun setGateBlockerForTier(tier: Int) {
        val b = tierBlockerCache.getOrPut(tier) { val fn: (Float, Float) -> Boolean = { x, y -> com.zhaoxi.app.town.TownRegions.isBlockedByGate(x, y, tier) }; fn }
        val ver = 1000 + tier
        if (extraBlocker === b && extraBlockerVersion == ver) return
        extraBlocker = b
        extraBlockerVersion = ver
    }

    private fun currentGridKey(): GridKey {
        val b = extraBlocker
        return GridKey(b != null, if (b != null) extraBlockerVersion else 0, b?.let { System.identityHashCode(it) } ?: 0)
    }

    /** 线程安全地取回（或构建）当前封锁版本对应的行走格与边缓存；多份版本 LRU 共存，来回切换不再反复重建。 */
    private fun walkGridPair(): GridPair {
        val key = currentGridKey()
        synchronized(gridLock) { gridLru[key]?.let { return it } }
        val blockerSnapshot = extraBlocker
        val arr = BooleanArray(N)
        for (r in 0 until ROWS) {
            for (c in 0 until COLS) {
                arr[r * COLS + c] = isPassableWith(TownScene.TOWN, blockerSnapshot, centerX(c), centerY(r))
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
                    if (nc < 0 || nc >= COLS || nr < 0 || nr >= ROWS) continue
                    if (!arr[nr * COLS + nc]) continue
                    if (d[0] != 0 && d[1] != 0 && (!arr[r * COLS + nc] || !arr[nr * COLS + c])) continue
                    if (canWalkLine(TownScene.TOWN, centerX(c), centerY(r), centerX(nc), centerY(nr))) edges[idx * 8 + k] = true
                }
            }
        }
        val pair = GridPair(arr, edges)
        synchronized(gridLock) {
            gridLru[key] = pair
            while (gridLru.size > 4) {
                val eldest = gridLru.entries.iterator().next().key
                gridLru.remove(eldest)
            }
        }
        return pair
    }

    private fun isPassableWith(scene: TownScene, blocker: ((Float, Float) -> Boolean)?, x: Float, y: Float): Boolean {
        if (!TownWorldGeometry.walkable(scene, x, y)) return false
        if (scene == TownScene.TOWN && blocker != null && blocker(x, y)) return false
        return true
    }

    /** 供加载页/后台预热调用：在当前封锁配置下预计算指定场景的寻路网格（室内走室内网格缓存）。 */
    fun warmupForCurrentBlocker(scene: TownScene) {
        if (scene == TownScene.TOWN) walkGridPair() else indoorGrid(scene)
    }

    /** App 启动后后台预热的默认网格（未设置结界时的基础户外网格 + 全部室内房间网格 + 主线程 A* 缓冲区）。 */
    fun warmupBasic() {
        runCatching {
            val savedB = extraBlocker
            try {
                extraBlocker = null
                walkGridPair()
            } finally {
                extraBlocker = savedB
            }
            for (sc in listOf(
                TownScene.WORKSHOP, TownScene.KILN, TownScene.WEAVING, TownScene.SHOP,
                TownScene.STAR, TownScene.CAFE_IN, TownScene.CANTEEN_IN
            )) indoorGrid(sc)
        }
    }

    /** 在主线程调用：预先分配主线程 A* 复用缓冲，避免用户首次点击时在主线程分配几百 KB 数组。 */
    fun warmMainThreadAstarBuffers() {
        runCatching {
            val pair = walkGridPair()
            astarCells(pair.w, pair.edges, N / 2, N / 2 + 2)
        }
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
            if (!passable(scene, x0 + dx * t, y0 + dy * t)) return false
        }
        return true
    }

    private fun nearestWalkCell(w: BooleanArray, x: Float, y: Float): Int? {
        val c0 = colOf(x); val r0 = rowOf(y)
        for (rad in 0..14) {
            var best = -1
            var bestD = Float.MAX_VALUE
            for (dr in -rad..rad) {
                for (dc in -rad..rad) {
                    if (kotlin.math.abs(dr) != rad && kotlin.math.abs(dc) != rad) continue
                    val c = c0 + dc; val r = r0 + dr
                    if (c < 0 || c >= COLS || r < 0 || r >= ROWS) continue
                    val idx = r * COLS + c
                    if (!w[idx]) continue
                    // 起点/终点到吸附格必须有直线视线，避免跨过薄围栏吸附到墙另一侧的格子
                    if (!canWalkLine(TownScene.TOWN, x, y, centerX(c), centerY(r))) continue
                    val dx = centerX(c) - x; val dy = centerY(r) - y
                    val dd = dx * dx + dy * dy
                    if (dd < bestD) { bestD = dd; best = idx }
                }
            }
            if (best >= 0) return best
        }
        return null
    }

    private val DIRS = arrayOf(
        intArrayOf(1, 0, 10), intArrayOf(-1, 0, 10), intArrayOf(0, 1, 10), intArrayOf(0, -1, 10),
        intArrayOf(1, 1, 14), intArrayOf(1, -1, 14), intArrayOf(-1, 1, 14), intArrayOf(-1, -1, 14)
    )

    /** A* 在小镇网格上搜索格子中心路径（含终点格，不含起点格）；找不到返回 null。 */
    private class AstarBuffer {
        val g = FloatArray(N)
        val f = FloatArray(N)
        val came = IntArray(N)
        val touched = IntArray(N)
        val closedAt = IntArray(N)
        var seq = 0
    }
    private val threadAstarBuf = ThreadLocal.withInitial { AstarBuffer() }

    /** 复用线程本地数组 + 代数戳（免每次寻路分配 380KB 数组，避免连续点地图时触发 GC 卡顿）。 */
    private fun astarCells(w: BooleanArray, edges: BooleanArray, startIdx: Int, goalIdx: Int): List<Int>? {
        if (startIdx == goalIdx) return emptyList()
        val buf = threadAstarBuf.get()!!
        val g = buf.g; val f = buf.f; val came = buf.came; val touched = buf.touched; val closedAt = buf.closedAt
        var seq = buf.seq + 1
        if (seq == Int.MAX_VALUE) {
            java.util.Arrays.fill(touched, 0); java.util.Arrays.fill(closedAt, 0)
            seq = 1
        }
        buf.seq = seq
        val cur = seq

        val gc = goalIdx % COLS; val gr = goalIdx / COLS
        fun heur(idx: Int): Float {
            val c = idx % COLS; val r = idx / COLS
            val dx = abs(c - gc); val dy = abs(r - gr)
            return (dx + dy - 0.6f * minOf(dx, dy)).toFloat()
        }
        touched[startIdx] = cur; g[startIdx] = 0f; f[startIdx] = heur(startIdx); came[startIdx] = -1
        val open = PriorityQueue<Int>(compareBy { f[it] })
        open.add(startIdx)
        var expanded = 0
        while (open.isNotEmpty() && expanded < 60000) {
            val node = open.poll()
            if (touched[node] != cur || closedAt[node] == cur) continue
            if (node == goalIdx) {
                val rev = ArrayList<Int>()
                var n = goalIdx
                while (n != -1 && n != startIdx) { rev.add(n); n = came[n] }
                rev.reverse()
                return rev
            }
            closedAt[node] = cur
            expanded++
            val cc = node % COLS; val rr = node / COLS
            for (k in 0 until 8) {
                val d = DIRS[k]
                if (!edges[node * 8 + k]) continue
                val nc = cc + d[0]; val nr = rr + d[1]
                val nIdx = nr * COLS + nc
                if (closedAt[nIdx] == cur) continue
                if (touched[nIdx] != cur) { touched[nIdx] = cur; g[nIdx] = Float.MAX_VALUE; came[nIdx] = -1 }
                val ng = g[node] + d[2] * 0.1f
                if (ng < g[nIdx]) {
                    came[nIdx] = node; g[nIdx] = ng; f[nIdx] = ng + heur(nIdx)
                    open.add(nIdx)
                }
            }
        }
        return null
    }

    /** 最近的可站立且不被动态结界封锁的点（默认搜索不到时退回静态最近点）。 */
    fun nearestAllowedPoint(scene: TownScene, x: Float, y: Float, maxRadius: Float = 60f): androidx.compose.ui.geometry.Offset {
        val minX = if (scene == TownScene.TOWN) 14f else 28f
        val maxX = if (scene == TownScene.TOWN) 1266f else 332f
        val minY = if (scene == TownScene.TOWN) 44f else 76f
        val maxY = if (scene == TownScene.TOWN) 810f else 224f
        val cx = x.coerceIn(minX, maxX); val cy = y.coerceIn(minY, maxY)
        if (passable(scene, cx, cy)) return androidx.compose.ui.geometry.Offset(cx, cy)
        var r = 4f
        while (r <= maxRadius) {
            val steps = (r * 1.8f).toInt().coerceAtLeast(10)
            for (i in 0 until steps) {
                val a = (2.0 * Math.PI * i / steps)
                val px = (cx + kotlin.math.cos(a).toFloat() * r).coerceIn(minX, maxX)
                val py = (cy + kotlin.math.sin(a).toFloat() * r).coerceIn(minY, maxY)
                if (passable(scene, px, py)) return androidx.compose.ui.geometry.Offset(px, py)
            }
            r += 4f
        }
        return TownWorldGeometry.nearestWalkable(scene, x, y, maxRadius)
    }

    /**
     * 从 (fromX, fromY) 到 (toX, toY) 的平滑可行走路径点列表（最后一个点精确等于目标点，前提是目标点可行走）。
     */
    private fun indoorFindPath(scene: TownScene, fromX: Float, fromY: Float, toX: Float, toY: Float): List<Pair<Float, Float>> {
        val goalW = nearestAllowedPoint(scene, toX, toY, 60f)
        val gx = goalW.x; val gy = goalW.y
        if (canWalkLine(scene, fromX, fromY, gx, gy)) return listOf(Pair(gx, gy))
        val (w, edges) = indoorGrid(scene)
        fun cellOf(x: Float, y: Float): Int? {
            val c0 = ((x - I_MIN_X) / I_CELL).toInt().coerceIn(0, I_COLS - 1)
            val r0 = ((y - I_MIN_Y) / I_CELL).toInt().coerceIn(0, I_ROWS - 1)
            for (rad in 0..15) {
                var best = -1; var bestD = Float.MAX_VALUE
                for (dr in -rad..rad) for (dc in -rad..rad) {
                    if (abs(dr) != rad && abs(dc) != rad) continue
                    val c = c0 + dc; val r = r0 + dr
                    if (c < 0 || c >= I_COLS || r < 0 || r >= I_ROWS) continue
                    val idx = r * I_COLS + c
                    if (!w[idx]) continue
                    if (!canWalkLine(scene, x, y, indoorCenterX(c), indoorCenterY(r))) continue
                    val ddx = indoorCenterX(c) - x; val ddy = indoorCenterY(r) - y
                    val dd = ddx * ddx + ddy * ddy
                    if (dd < bestD) { bestD = dd; best = idx }
                }
                if (best >= 0) return best
            }
            return null
        }
        val sIdx = cellOf(fromX, fromY) ?: return listOf(Pair(gx, gy))
        val gIdx = cellOf(gx, gy) ?: return listOf(Pair(gx, gy))
        val n = w.size
        val gc = gIdx % I_COLS; val gr = gIdx / I_COLS
        val gg = FloatArray(n) { Float.MAX_VALUE }; val ff = FloatArray(n) { Float.MAX_VALUE }
        val came = IntArray(n) { -1 }; val closed = BooleanArray(n)
        gg[sIdx] = 0f
        fun h(idx: Int): Float {
            val dx = abs(idx % I_COLS - gc); val dy = abs(idx / I_COLS - gr)
            return dx + dy - 0.6f * minOf(dx, dy)
        }
        ff[sIdx] = h(sIdx)
        val open = PriorityQueue<Int>(compareBy { ff[it] })
        open.add(sIdx)
        var found = false
        while (open.isNotEmpty()) {
            val cur = open.poll()
            if (closed[cur]) continue
            if (cur == gIdx) { found = true; break }
            closed[cur] = true
            val cc = cur % I_COLS; val rr = cur / I_COLS
            for (k in 0..7) {
                if (!edges[cur * 8 + k]) continue
                val d = DIRS[k]; val nc = cc + d[0]; val nr = rr + d[1]
                if (nc < 0 || nc >= I_COLS || nr < 0 || nr >= I_ROWS) continue
                val ni = nr * I_COLS + nc
                val ng = gg[cur] + d[2] * 0.1f
                if (ng < gg[ni]) { came[ni] = cur; gg[ni] = ng; ff[ni] = ng + h(ni); open.add(ni) }
            }
        }
        if (!found) return listOf(Pair(gx, gy))
        val cells = ArrayList<Int>()
        var cur = gIdx
        while (cur != sIdx && cur >= 0) { cells.add(cur); cur = came[cur] }
        cells.reverse()
        val raw = ArrayList<Pair<Float, Float>>()
        raw.add(Pair(fromX, fromY))
        for (idx in cells) raw.add(Pair(indoorCenterX(idx % I_COLS), indoorCenterY(idx / I_COLS)))
        raw.add(Pair(gx, gy))
        val out = ArrayList<Pair<Float, Float>>()
        var anchor = 0
        while (anchor < raw.size - 1) {
            var next = anchor + 1
            for (j in raw.size - 1 downTo anchor + 1) {
                if (canWalkLine(scene, raw[anchor].first, raw[anchor].second, raw[j].first, raw[j].second)) { next = j; break }
            }
            out.add(raw[next])
            anchor = next
        }
        if (out.isEmpty() || out.last() != Pair(gx, gy)) out.add(Pair(gx, gy))
        return out
    }

    private const val I_CELL = 4f
    private const val I_MIN_X = 16f
    private const val I_MIN_Y = 70f
    private const val I_MAX_X = 344f
    private const val I_MAX_Y = 230f
    private val I_COLS = ceil(((I_MAX_X - I_MIN_X) / I_CELL).toDouble()).toInt()
    private val I_ROWS = ceil(((I_MAX_Y - I_MIN_Y) / I_CELL).toDouble()).toInt()
    private val indoorGridCache = java.util.concurrent.ConcurrentHashMap<TownScene, Pair<BooleanArray, BooleanArray>>()

    private fun indoorCenterX(c: Int): Float = I_MIN_X + (c + 0.5f) * I_CELL
    private fun indoorCenterY(r: Int): Float = I_MIN_Y + (r + 0.5f) * I_CELL

    private fun indoorGrid(scene: TownScene): Pair<BooleanArray, BooleanArray> {
        indoorGridCache[scene]?.let { return it }
        val w = BooleanArray(I_COLS * I_ROWS)
        for (r in 0 until I_ROWS) for (c in 0 until I_COLS) w[r * I_COLS + c] = passable(scene, indoorCenterX(c), indoorCenterY(r))
        val edges = BooleanArray(w.size * 8)
        for (r in 0 until I_ROWS) for (c in 0 until I_COLS) {
            val idx = r * I_COLS + c
            if (!w[idx]) continue
            for (k in 0 until 8) {
                val d = DIRS[k]
                val nc = c + d[0]; val nr = r + d[1]
                if (nc < 0 || nc >= I_COLS || nr < 0 || nr >= I_ROWS) continue
                val nIdx = nr * I_COLS + nc
                if (!w[nIdx]) continue
                if (d[0] != 0 && d[1] != 0 && (!w[r * I_COLS + nc] || !w[nr * I_COLS + c])) continue
                if (canWalkLine(scene, indoorCenterX(c), indoorCenterY(r), indoorCenterX(nc), indoorCenterY(nr))) edges[idx * 8 + k] = true
            }
        }
        val pair = w to edges
        indoorGridCache[scene] = pair
        return pair
    }

    fun findPath(scene: TownScene, fromX: Float, fromY: Float, toX: Float, toY: Float): List<Pair<Float, Float>> {
        if (scene != TownScene.TOWN) {
            return indoorFindPath(scene, fromX, fromY, toX, toY)
        }
        val goalW = nearestAllowedPoint(scene, toX, toY, if (extraBlocker != null) 240f else 60f)
        val gx = if (passable(scene, toX, toY)) toX else goalW.x
        val gy = if (passable(scene, toX, toY)) toY else goalW.y
        if (canWalkLine(scene, fromX, fromY, gx, gy)) return listOf(Pair(gx, gy))

        val pair = walkGridPair()
        val w = pair.w
        val edges = pair.edges
        val sCell = nearestWalkCell(w, fromX, fromY) ?: return listOf(Pair(gx, gy))
        val gCell = nearestWalkCell(w, gx, gy) ?: return listOf(Pair(gx, gy))
        val cells = astarCells(w, edges, sCell, gCell)

        val raw = ArrayList<Pair<Float, Float>>()
        raw.add(Pair(fromX, fromY))
        if (cells != null) {
            for (idx in cells) {
                val p = Pair(centerX(idx % COLS), centerY(idx / COLS))
                if (passable(scene, p.first, p.second)) raw.add(p)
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
                    if (!passable(scene, mx, my)) continue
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
