package com.zhaoxi.app.world

import kotlin.math.exp
import kotlin.math.sqrt

/**
 * 同服玩家位置的帧级平滑器（纯 Kotlin 数学，不依赖 Compose/Android，JVM 单测可直接验证）。
 * 背景：原先在 Compose 组合阶段对每次网络轮询只做一次 0.2 lerp，插值不随帧推进导致卡顿与闪现；
 * 现在在 TownGame 的 withFrameNanos 帧循环里按真实帧间隔 dt 推进，绘制阶段直接读平滑后的坐标。
 */
object PeerMotionSmoother {
    data class Pose(val x: Float, val y: Float)

    /**
     * 指数阻尼平滑：alpha = 1 - e^(-k*dt)，对帧率变化近似不变。
     * 目标与当前位置距离超过 snapThresholdPx（如传送、进出室内）时直接吸附，杜绝横穿全屏的闪现飞行。
     */
    fun smooth(
        cur: Pose,
        target: Pose,
        dtSec: Float,
        responsiveness: Float = 11f,
        snapThresholdPx: Float = 260f
    ): Pose {
        val dx = target.x - cur.x
        val dy = target.y - cur.y
        val dist = sqrt(dx * dx + dy * dy)
        if (!dist.isFinite()) return target
        if (dist > snapThresholdPx) return target
        val dt = dtSec.coerceIn(0f, 0.1f)
        if (dt <= 0f) return cur
        val alpha = 1f - exp(-responsiveness * dt)
        return Pose(cur.x + dx * alpha, cur.y + dy * alpha)
    }

    /** 推进整组平滑状态：只保留当前目标集合中的 key，新出现角色从当前目标位置原地起步。 */
    fun advance(
        map: MutableMap<String, Pose>,
        targets: Map<String, Pose>,
        dtSec: Float,
        responsiveness: Float = 11f,
        snapThresholdPx: Float = 260f
    ) {
        val iter = map.entries.iterator()
        while (iter.hasNext()) {
            if (iter.next().key !in targets.keys) iter.remove()
        }
        for ((k, t) in targets) {
            val cur = map[k] ?: t
            map[k] = smooth(cur, t, dtSec, responsiveness, snapThresholdPx)
        }
    }
}
