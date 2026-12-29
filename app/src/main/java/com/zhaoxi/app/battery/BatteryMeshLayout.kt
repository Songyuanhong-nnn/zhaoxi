package com.zhaoxi.app.battery

import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * 电量网状拓扑布局（纯 Kotlin，可直接 JVM 单测）：
 * - 本机固定在画布正中心；
 * - 直连设备均匀环绕成椭圆环（避开文字重叠，带旋转相位偏移让标签朝向均匀）；
 * - 中继（间接）设备围绕其父直连节点外侧偏移放置，若无父节点在图中则排在最外圈；
 * - 输出连线：本机↔直连（实线）、父↔中继（中继虚线）、直连↔直连（网状关联细线）。
 */
object BatteryMeshLayout {

    data class Pt(val x: Float, val y: Float) {
        operator fun minus(o: Pt): Pt = Pt(x - o.x, y - o.y)
        fun distTo(o: Pt): Float = kotlin.math.hypot(x - o.x, y - o.y)
    }

    data class Slot(val key: String, val center: Pt, val radius: Float, val hop: Int, val isSelf: Boolean = false)

    data class Edge(val fromKey: String, val toKey: String, val kind: String) // kind: self / relay / mesh

    data class Graph(val slots: List<Slot>, val edges: List<Edge>) {
        fun slotByKey(key: String): Slot? = slots.firstOrNull { it.key == key }
        fun selfSlot(): Slot? = slots.firstOrNull { it.isSelf }
        fun hitTest(p: Pt, touchSlop: Float): Slot? =
            slots.filter { (it.center.distTo(p) <= it.radius + touchSlop) }.minByOrNull { it.center.distTo(p) }
    }

    fun build(
        width: Float, height: Float,
        selfKey: String, direct: List<BatteryShareEngine.PeerNode>, relays: List<BatteryShareEngine.PeerNode>
    ): Graph {
        val cx = width / 2f
        val cy = height * 0.50f
        val selfRadius = (minOf(width, height) * 0.115f).coerceIn(52f, 86f)
        val peerRadius = (minOf(width, height) * 0.092f).coerceIn(46f, 68f)
        val relayRadius = (minOf(width, height) * 0.078f).coerceIn(38f, 56f)

        val directCount = direct.size.coerceAtLeast(1)
        val rx = (width * 0.33f).coerceAtMost(width / 2f - peerRadius - 26f).coerceAtLeast(60f)
        val ry = (height * 0.29f).coerceAtMost(height / 2f - peerRadius - 36f).coerceAtLeast(60f)

        val slots = mutableListOf<Slot>()
        slots.add(Slot(selfKey, Pt(cx, cy), selfRadius, 0, isSelf = true))

        direct.forEachIndexed { i, p ->
            val angle = Math.toRadians((-90.0 + 360.0 * i / directCount)).toFloat()
            slots.add(Slot(p.key, Pt(cx + rx * cos(angle), cy + ry * sin(angle)), peerRadius, 0))
        }

        val directSlots = slots.filter { !it.isSelf }.associateBy { it.key }
        val directList = slots.filter { !it.isSelf }
        // 中继节点放在父节点外层轨道并错开角度，避免圆圈与文字标签重叠
        relays.forEachIndexed { i, r ->
            val parent = directSlots[r.parentKey]
            if (parent != null) {
                val baseAngle = Math.atan2((parent.center.y - cy).toDouble(), (parent.center.x - cx).toDouble())
                val side = if (i % 2 == 0) 1.0 else -1.0
                val angle = baseAngle + side * 0.36
                val outRx = (rx * 1.34f).coerceAtMost(width / 2f - relayRadius - 30f)
                val outRy = (ry * 1.32f).coerceAtMost(height / 2f - relayRadius - 32f)
                val px = (cx + outRx * cos(angle).toFloat()).coerceIn(relayRadius + 16f, width - relayRadius - 16f)
                val py = (cy + outRy * sin(angle).toFloat()).coerceIn(relayRadius + 24f, height - relayRadius - 36f)
                slots.add(Slot(r.key, Pt(px, py), relayRadius, 1))
            } else {
                val angle = Math.toRadians((180.0 + 360.0 * i / relays.size.coerceAtLeast(1))).toFloat()
                slots.add(Slot(r.key, Pt(cx + rx * cos(angle), cy + ry * sin(angle)), relayRadius, 1))
            }
        }

        val edges = mutableListOf<Edge>()
        for (d in directList) edges.add(Edge(selfKey, d.key, "self"))
        for (r in slots.filter { it.hop == 1 }) {
            val peer = relays.firstOrNull { it.key == r.key }
            if (peer != null && directSlots.containsKey(peer.parentKey)) {
                edges.add(Edge(peer.parentKey, r.key, "relay"))
            } else {
                edges.add(Edge(selfKey, r.key, "relay"))
            }
        }
        // 网状互联细线（相邻与次相邻直连节点之间画出网状结构，既体现互联又不过密）
        if (directList.size in 2..12) {
            for (i in directList.indices) {
                for (j in i + 1 until directList.size) {
                    if (j - i == 1 || (directList.size >= 4 && j - i == directList.size / 2 && j - i != 1)) {
                        edges.add(Edge(directList[i].key, directList[j].key, "mesh"))
                    }
                }
            }
        }
        return Graph(slots, edges)
    }
}
