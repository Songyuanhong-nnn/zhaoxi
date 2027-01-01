package com.zhaoxi.app.rocket

import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * 火箭点火初期「推力积累 → 越过重力阈值 → 锁扣释放 → 缓加速离台」纯物理时间线（JVM 可单测）。
 *
 * 物理逻辑（时间单位：离台倒计时喊完、正式进入飞行的真实秒数，与航程总长无关）：
 * - 0 .. 2.6 s：发动机涡轮泵起压、推力持续爬升，但推重比 TWR < 1.0（推力仍小于箭体重量），
 *   加上发射台约束锁扣抱住箭体，火箭**停留在发射台上无法上升**，只有高频发动机轰鸣微颤与尾焰/蒸汽烟团增强；
 * - t = 2.6 s：推重比恰好达到 1.0（推力克服重力阈值）；
 * - 2.6 .. 3.2 s：TWR 越过 1.0，约束锁扣向外摆开释放（clampOpen 0→1），脐带/加注摆杆更早（1.4..2.7 s）已提前收回；
 * - t > 2.6 s：火箭从零速度开始缓加速上升（位移曲线 dt^2.25，初速度与初始位移均为 0，连续无跳变），速度随时间单调增加。
 */
object RocketLiftoffPhysics {
    const val TWR_ONE_SEC = 2.6f
    const val CLAMPS_CLEAR_SEC = 3.2f
    const val ASCENT_BLEND_SEC = 14.0f

    private fun smooth(e0: Float, e1: Float, x: Float): Float {
        val u = ((x - e0) / (e1 - e0)).coerceIn(0f, 1f)
        return u * u * (3f - 2f * u)
    }

    /** 推重比（TWR）：0s 时 0.14，2.6s 时恰好 1.00，此后随推进剂消耗持续爬升（单调不减）。 */
    fun thrustToWeight(tSec: Float): Float {
        val t = tSec.coerceAtLeast(0f)
        return 0.14f + 0.86f * smooth(0f, TWR_ONE_SEC, t) + 0.42f * smooth(TWR_ONE_SEC, 11f, t)
    }

    /** 推力百分比（以「恰好克服自重」为 100% 基准，便于直观看到推力尚未过 100% 时上不了天）。 */
    fun thrustPercentOfGravity(tSec: Float): Int = (thrustToWeight(tSec) * 100f).roundToInt().coerceIn(0, 160)

    /** 尾焰推力强度系数 0.12..1.0+（供尾焰长度/宽度绘制；2.6s 时已达 1.0）。 */
    fun throttle01(tSec: Float): Float = (thrustToWeight(tSec) / thrustToWeight(TWR_ONE_SEC)).coerceIn(0.12f, 1.45f)

    /** 推力未克服重力且锁扣未放开 → 箭体压台不动。 */
    fun isHeldOnPad(tSec: Float): Boolean = tSec < TWR_ONE_SEC

    /** 约束锁扣张开度 0..1（2.4s 开始解锁，3.2s 完全张开）。 */
    fun clampOpenFraction(tSec: Float): Float = smooth(TWR_ONE_SEC - 0.2f, CLAMPS_CLEAR_SEC, tSec)

    /** 脐带/加注摆杆提前收回比例 0..1（1.4..2.7s，先于离台收回防止剐蹭箭体）。 */
    fun umbilicalRetractFraction(tSec: Float): Float = smooth(1.4f, 2.7f, tSec)

    /**
     * 离台上升包络 0..1：t<=2.6s 严格为 0（压台不动）；t>2.6s 按 (dt/11.4)^2.25 增长（初速度为 0 的缓加速曲线），
     * 单调不减、C1 连续，到 14s 达到 1。
     */
    fun riseProgress(tSec: Float): Float {
        if (tSec <= TWR_ONE_SEC) return 0f
        val u = ((tSec - TWR_ONE_SEC) / (ASCENT_BLEND_SEC - TWR_ONE_SEC)).coerceIn(0f, 1f)
        return u.toDouble().pow(2.25).toFloat().coerceIn(0f, 1f)
    }

    /** 实时离台垂直速度 m/s（2.6s 前恒为 0，之后由 0 单调爬升）。 */
    fun verticalSpeedMs(tSec: Float): Float {
        if (tSec <= TWR_ONE_SEC) return 0f
        val u = ((tSec - TWR_ONE_SEC) / (ASCENT_BLEND_SEC - TWR_ONE_SEC)).coerceIn(0f, 1f)
        return 58f * u.toDouble().pow(1.25).toFloat()
    }

    /** 压台与刚点火阶段的高频轰鸣颤动幅度（dp 单位），正式离台后回落到很小气动抖动。 */
    fun rumbleAmplitudeDp(tSec: Float): Float = when {
        tSec < 0.25f -> 0.3f
        tSec < CLAMPS_CLEAR_SEC -> 1.25f
        tSec < 9f -> 0.45f
        else -> 0.2f
    }

    fun statusLabel(tSec: Float): String = when {
        tSec < 0.35f -> "点火引燃 · 涡轮泵起压"
        tSec < TWR_ONE_SEC -> "推力积累中 · 推力未达重力压台不动"
        tSec < CLAMPS_CLEAR_SEC -> "推力越限 · 发射台锁扣释放中"
        tSec < ASCENT_BLEND_SEC -> "离台上升 · 缓加速爬升过塔"
        else -> ""
    }
}
