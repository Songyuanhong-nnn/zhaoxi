package com.zhaoxi.app.town

import kotlin.math.PI

/**
 * 小镇环境动画统一节拍（纯 Kotlin 常量，可 JVM 单测，单位：rad/s，周期 T = 2π / ω）。
 *
 * 基准参考：小镇 NPC 步行速度为 42 px/s（步态周期约 0.63 s，属正常步行节律）。
 * 旧版环境机械装置转速过快（风车 5.7 秒一圈、飞椅 5.0 秒一圈、六一纸风车 1.05 秒一圈、
 * 旋转木马马匹 1.4 秒一次上下弹跳），与行人舒缓节奏格格不入，这里统一压慢到自然区间。
 */
object TownMotionPace {
    /** 风车丘大风车叶片：约 24.2 秒一圈（原 1.1 rad/s = 5.7 秒一圈，降速约 4.2 倍） */
    const val WINDMILL_RAD_PER_SEC = 0.26f

    /** 星竹旋转飞椅：约 22.4 秒一圈（原 1.25 rad/s = 5.0 秒一圈，降速约 4.5 倍） */
    const val SWING_RIDE_RAD_PER_SEC = 0.28f

    /** 旋转木马转台与顶棚：约 28.6 秒一圈（原 0.85 rad/s = 7.4 秒一圈） */
    const val CAROUSEL_RAD_PER_SEC = 0.22f

    /** 旋转木马马匹上下起伏：周期约 4.8 秒（原 4.5 rad/s = 1.4 秒一轮的急促颠簸） */
    const val CAROUSEL_BOB_RAD_PER_SEC = 1.3f

    /** 花海摩天轮大轮：约 83.8 秒一圈（原 0.42 rad/s = 15 秒一圈；摩天轮本就该缓慢升降观景） */
    const val FERRIS_RAD_PER_SEC = 0.075f

    /** 摩天轮座舱悬挂轻晃：周期约 8.4 秒 */
    const val CABIN_SWAY_RAD_PER_SEC = 0.75f

    /** 儿童节小纸风车：约 6.6 秒一圈（原 6.0 rad/s = 1.05 秒一圈的频闪转速） */
    const val PINWHEEL_RAD_PER_SEC = 0.95f

    /** 花草、布棚、枝叶等日常微风摇摆：周期约 6.6 秒（原 2.2~2.8 rad/s） */
    const val GENTLE_SWAY_RAD_PER_SEC = 0.95f

    /** 悬挂灯笼、宫灯串轻摆：周期约 7.4 秒 */
    const val LANTERN_SWAY_RAD_PER_SEC = 0.85f

    /** 音乐喷泉水柱起伏：周期约 4.2 秒（原 5.0 rad/s = 1.26 秒一轮） */
    const val FOUNTAIN_RAD_PER_SEC = 1.5f

    /** 篝火与热气球火焰柔和起伏（取代 14~18 rad/s 的高频抽动） */
    const val FLAME_BREATH_RAD_PER_SEC = 2.4f

    /** 端午龙舟划桨节律：周期约 2.6 秒（原 6 rad/s = 1.05 秒一桨） */
    const val DRAGON_BOAT_STROKE_RAD_PER_SEC = 2.4f

    /** 冰场小人滑行角速度（缓慢绕场滑行，双腿保持滑行姿态不快步倒腾） */
    const val SKATE_ANGULAR_SPEED_1 = 0.5f
    const val SKATE_ANGULAR_SPEED_2 = 0.42f

    fun periodSeconds(radPerSec: Float): Float = (2.0 * PI).toFloat() / radPerSec

    /**
     * 帧时间戳单位换算（纯函数，防回归）：withFrameNanos 给的是纳秒（1 秒 = 1_000_000_000 纳秒）。
     * drawScene 的 tickMs 参数按毫秒解释、再除以 1000f 得到秒时钟；若误把纳秒当毫秒只除 1000，
     * 秒时钟流速会放大 1,000,000 倍，风车/花草等所有 sin(t*ω) 动画会频闪失真，而按 wallMs 走的 NPC 步速正常。
     */
    fun millisFromFrameNanos(frameNanos: Long): Long = frameNanos / 1_000_000L

    fun secondsFromFrameNanos(frameNanos: Long): Float = frameNanos / 1_000_000_000f
}
