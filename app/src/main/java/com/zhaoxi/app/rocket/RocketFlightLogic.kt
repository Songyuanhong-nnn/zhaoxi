package com.zhaoxi.app.rocket

import com.zhaoxi.app.data.astro.AstroCatalog
import java.time.LocalDate
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.pow

/**
 * 星舰航程纯逻辑层（状态机、网络守卫、船票押金策略、安全检查与物理遥测曲线）。
 * 不依赖 Android API，全部可在 JVM 单元测试直接验证时间边界与数学行为。
 */
object RocketFlightLogic {
    const val GRACE_MS = 10_000L

    /** 强制航行实时采集的四项网络状态；蓝牙只用于舱内通信能力判断，开启绝不判违规。 */
    data class NetworkEnv(
        val airplaneModeOn: Boolean,
        val wifiEnabled: Boolean,
        val cellularOn: Boolean,
        val bluetoothOn: Boolean
    )

    /** 通行硬条件：飞行模式已开 + WiFi 已关 + 移动数据已关。 */
    fun isNetworkViolation(env: NetworkEnv): Boolean =
        !env.airplaneModeOn || env.wifiEnabled || env.cellularOn

    fun violationReasons(env: NetworkEnv): List<String> {
        val out = mutableListOf<String>()
        if (!env.airplaneModeOn) out.add("飞行模式未开启")
        if (env.wifiEnabled) out.add("WiFi 未关闭")
        if (env.cellularOn) out.add("移动数据未关闭")
        return out
    }

    data class GuardSnapshot(
        val violating: Boolean,
        val graceLeftSec: Int,
        val shouldEject: Boolean
    )

    /**
     * 违规宽限计时器：进入航行后任何时刻网络条件被破坏，进入 GRACE_MS 宽限倒计时；
     * 宽限内恢复合规立即清零，持续超时则触发返回舱伞降中止。可注入时钟毫秒值，完全确定性可测。
     */
    class ViolationTracker(private val graceMs: Long = GRACE_MS) {
        private var violationSinceMs: Long? = null

        fun reset() { violationSinceMs = null }

        fun update(env: NetworkEnv, nowMs: Long, armed: Boolean): GuardSnapshot {
            if (!armed || !isNetworkViolation(env)) {
                violationSinceMs = null
                return GuardSnapshot(false, (graceMs / 1000).toInt(), false)
            }
            val start = violationSinceMs ?: nowMs.also { violationSinceMs = it }
            val elapsed = (nowMs - start).coerceAtLeast(0L)
            val leftMs = (graceMs - elapsed).coerceAtLeast(0L)
            val shouldEject = elapsed >= graceMs
            val leftSec = if (leftMs == 0L) 0 else ceil(leftMs / 1000.0).toInt()
            return GuardSnapshot(true, leftSec, shouldEject)
        }
    }

    // ------------------------------------------------------------ 船票押金与助学金兜底

    data class TicketQuote(
        val depositCoins: Int,
        val scholarship: Boolean,
        val explainZh: String
    )

    /** 工分足够付押金则收押金（完成退还、中止没收）；工分不足自动切 0 工分助学金体验票，保证新用户也一定能坐。 */
    fun quoteTicket(dest: AstroCatalog.Destination, userCoins: Int): TicketQuote {
        return if (userCoins >= dest.ticketDeposit && dest.ticketDeposit > 0) {
            TicketQuote(dest.ticketDeposit, false, "船票押金 ${dest.ticketDeposit} 工分：全程抵达全额退还并另享专注工分奖励；中途违规伞降不退押金。")
        } else {
            TicketQuote(0, true, "星舰助学金票 · 0 工分押金：完成航程照常获得专注工分（专注计分奖励照常发放，不退额外押金）。")
        }
    }

    // ------------------------------------------------------------ 安全确认清单

    val safetyItems: List<Pair<String, String>> = listOf(
        "belt" to "五点式安全带已扣紧（听见锁扣咔哒声）",
        "back" to "座椅靠背已调直，头枕贴合颈部",
        "stow" to "随身物品已收进舱内网袋，双手离开未固定硬物",
        "press" to "舱门已关闭、舱内增压与供氧指示正常"
    )

    fun safetyReady(doneKeys: Set<String>): Boolean = safetyItems.all { it.first in doneKeys }

    // ------------------------------------------------------------ 航程阶段与物理遥测

    enum class FlightPhase(val labelZh: String) {
        LIFTOFF("点火离台 · 上升段"),
        MAX_Q("跨声速 · 最大动压 Max-Q"),
        BOOSTER_SEP("助推器分离 · 抛整流罩"),
        ORBIT_INSERT("主发动机关机入轨 · 近地轨道捕获"),
        CRUISE("深空巡航 / 轨道滑行段"),
        APPROACH("抵近减速 · 末段逼近"),
        DOCKING("交会对接 / 着陆缓冲段")
    }

    fun phaseOf(p: Float): FlightPhase {
        val v = p.coerceIn(0f, 1f)
        return when {
            v < 0.08f -> FlightPhase.LIFTOFF
            v < 0.13f -> FlightPhase.MAX_Q
            v < 0.18f -> FlightPhase.BOOSTER_SEP
            v < 0.26f -> FlightPhase.ORBIT_INSERT
            v < 0.88f -> FlightPhase.CRUISE
            v < 0.96f -> FlightPhase.APPROACH
            else -> FlightPhase.DOCKING
        }
    }

    data class Telemetry(
        val phase: FlightPhase,
        val altitudeKm: Double,
        val speedKmPerSec: Double,
        val gravityG: Double,
        val coveredKm: Double,
        val remainingKm: Double,
        val rollDeg: Float,
        val distanceText: String,
        val speedText: String,
        val altitudeText: String
    )

    /** 与专注进度严格同步的遥测参数：前 26% 模拟发射到入轨真实量级，后续按专注进度映射真实里程。 */
    fun telemetryAt(progress: Float, dest: AstroCatalog.Destination, date: LocalDate): Telemetry {
        val p = progress.coerceIn(0f, 1f)
        val phase = phaseOf(p)
        val destKm = max(1.0, dest.distanceKmOn(date))
        val orbitAlt = if (dest.kind == AstroCatalog.DestKind.SPACE_STATION) 395.0 else 400.0
        val covered: Double
        val alt: Double
        val speed: Double
        val g: Double
        val roll: Float

        when (phase) {
            FlightPhase.LIFTOFF -> {
                val u = (p / 0.08).toDouble()
                alt = 32.0 * u.pow(1.45)
                speed = 1.65 * u.pow(1.25)
                g = 1.0 + 1.2 * u
                roll = (12f * u.toFloat())
                covered = alt
            }
            FlightPhase.MAX_Q -> {
                val u = ((p - 0.08) / 0.05).toDouble()
                alt = 32.0 + 24.0 * u
                speed = 1.65 + 1.25 * u
                g = 3.2 - 0.7 * u
                roll = (12f + 18f * u).toFloat()
                covered = alt
            }
            FlightPhase.BOOSTER_SEP -> {
                val u = ((p - 0.13) / 0.05).toDouble()
                alt = 56.0 + 42.0 * u
                speed = 2.9 + 1.7 * u
                g = 2.3 + 0.4 * u
                roll = (30f - 8f * u).toFloat()
                covered = alt
            }
            FlightPhase.ORBIT_INSERT -> {
                val u = ((p - 0.18) / 0.08).toDouble()
                alt = 98.0 + (orbitAlt - 98.0) * (1.0 - (1.0 - u).pow(1.6))
                speed = 4.6 + (7.8 - 4.6) * u
                g = 2.6 - 0.5 * u
                roll = (22f - 22f * u).toFloat()
                covered = alt + (destKm - alt) * 0.02 * u
            }
            FlightPhase.CRUISE -> {
                val u = ((p - 0.26) / 0.62).toDouble().coerceIn(0.0, 1.0)
                // 巡航阶段距离里程从入轨点推进到 86%
                val frac = 0.02 + 0.86 * u
                covered = destKm * frac
                alt = orbitAlt + (if (dest.kind == AstroCatalog.DestKind.SPACE_STATION) 0.0 else (frac * 140.0))
                // 深空模拟等效速度（诚实展示为等效航行速度）
                speed = if (dest.kind == AstroCatalog.DestKind.SPACE_STATION) 7.8 else 32.0 + (dest.distLy * 2.4).coerceAtMost(300.0)
                g = 0.02 // 自由落体微重力
                roll = (4.0 * kotlin.math.sin(p * 40.0)).toFloat()
            }
            FlightPhase.APPROACH -> {
                val u = ((p - 0.88) / 0.08).toDouble().coerceIn(0.0, 1.0)
                val frac = 0.88 + 0.098 * u
                covered = destKm * frac
                alt = if (dest.kind == AstroCatalog.DestKind.SPACE_STATION) orbitAlt else 120.0 * (1 - u)
                speed = (30.0 * (1 - u) + 0.3 * u) / 1000.0 // km/s：从 30 m/s 减到 0.3 m/s
                g = 0.8 + 0.4 * u
                roll = 0f
            }
            FlightPhase.DOCKING -> {
                val u = ((p - 0.96) / 0.04).toDouble().coerceIn(0.0, 1.0)
                covered = destKm * (0.978 + 0.022 * u)
                alt = if (dest.kind == AstroCatalog.DestKind.SPACE_STATION) orbitAlt else max(0.0, 10.0 * (1 - u))
                speed = (0.2 * (1 - u)) / 1000.0 // 最后锁合 0 -> 0.2 m/s
                g = 1.0
                roll = 0f
            }
        }
        val finalSpeed = speed
        val remaining = max(0.0, destKm - covered)
        val speedText = when {
            finalSpeed >= 1.0 -> String.format(java.util.Locale.US, "%.2f km/s", finalSpeed)
            else -> String.format(java.util.Locale.US, "%.2f m/s", finalSpeed * 1000.0)
        }
        val altText = if (phase == FlightPhase.CRUISE && dest.kind != AstroCatalog.DestKind.SPACE_STATION) {
            "模拟巡航 · 轨道高度等效 " + String.format(java.util.Locale.US, "%.0f km", alt)
        } else {
            String.format(java.util.Locale.US, "%,.1f km", alt)
        }
        return Telemetry(phase, alt, finalSpeed, g, covered, remaining, roll, AstroCatalog.formatDistanceKm(covered), speedText, altText)
    }

    // ------------------------------------------------------------ 航海日志条目（纯数据）

    data class VoyageLog(
        val ticketNo: String,
        val destId: String,
        val destName: String,
        val seatCode: String,
        val minutes: Int,
        val plannedMinutes: Int,
        val dateIso: String,
        val result: String, // COMPLETED / EJECTED / CANCELLED
        val distLabel: String
    )

    fun encodeLogLine(l: VoyageLog): String = listOf(l.ticketNo, l.destId, l.destName, l.seatCode, l.minutes, l.plannedMinutes, l.dateIso, l.result, l.distLabel)
        .joinToString("|") { it.toString().replace("|", "/") }

    fun decodeLogLine(s: String): VoyageLog? {
        val p = s.split("|")
        if (p.size < 9) return null
        return VoyageLog(p[0], p[1], p[2], p[3], p[4].toIntOrNull() ?: 0, p[5].toIntOrNull() ?: 0, p[6], p[7], p[8])
    }
}
