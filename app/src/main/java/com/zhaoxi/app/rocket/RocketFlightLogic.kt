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

    // 星舰 section 解锁门槛：累计专注 ≥ 60 分钟 且 工分 > 50（可预览但不可出票点火）
    const val UNLOCK_MIN_FOCUS_MINUTES = 60
    const val UNLOCK_COIN_THRESHOLD_EXCLUSIVE = 50
    const val MIN_DURATION_MIN = 15
    const val MAX_DURATION_MIN = 180

    fun isSectionUnlocked(totalFocusMinutes: Int, coins: Int): Boolean =
        totalFocusMinutes >= UNLOCK_MIN_FOCUS_MINUTES && coins > UNLOCK_COIN_THRESHOLD_EXCLUSIVE

    fun unlockStatusText(totalFocusMinutes: Int, coins: Int): String {
        val fOk = totalFocusMinutes >= UNLOCK_MIN_FOCUS_MINUTES
        val cOk = coins > UNLOCK_COIN_THRESHOLD_EXCLUSIVE
        return buildString {
            append(if (fOk) "✓ 累计专注 ${totalFocusMinutes} 分（已达标）" else "累计专注 $totalFocusMinutes/${UNLOCK_MIN_FOCUS_MINUTES} 分钟")
            append("  ·  ")
            append(if (cOk) "✓ 工分 $coins（已达标）" else "工分 $coins / 需 >${UNLOCK_COIN_THRESHOLD_EXCLUSIVE}")
        }
    }

    /** 自定义专注时长规范化：最小 15 分钟、最大 180 分钟，且必须为 5 的倍数（就近取整）。 */
    fun normalizeCustomDuration(rawMinutes: Int): Int {
        val c = rawMinutes.coerceIn(MIN_DURATION_MIN, MAX_DURATION_MIN)
        return (kotlin.math.round(c / 5.0).toInt() * 5).coerceIn(MIN_DURATION_MIN, MAX_DURATION_MIN)
    }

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
        val explainZh: String,
        val insufficient: Boolean = false
    )

    /**
     * 按座位标价或用户自定义金额计算押金：默认经济基础座 100 工分、商务舱与观景座更高；
     * 完成退还、违规伞降不退；工分不足时只有显式勾选助学金才切 0 押金，否则返回 insufficient=true 阻止出票。
     */
    fun quoteSeatTicket(
        seat: AstroCatalog.CabinSeat, userCoins: Int, customDeposit: Int? = null, allowScholarship: Boolean = false
    ): TicketQuote {
        val required = (customDeposit ?: seat.priceCoins).coerceIn(0, 5000)
        val cls = seat.seatClass.labelZh
        return when {
            required == 0 -> TicketQuote(0, false, "当前押金 0 工分（自定义免押）：抵达照常退还 0 工分并发放专注奖励。")
            userCoins >= required -> TicketQuote(
                required, false,
                "$cls · ${seat.code} 座位押金 $required 工分：全程抵达全额退还并正常发放专注工分；违规伞降或主动中止押金不退。"
            )
            allowScholarship -> TicketQuote(
                0, true,
                "已选 0 工分助学金票（本座押金 $required 工分，当前工分 $userCoins 不足时的兜底）：完成航程照常获得专注奖励。"
            )
            else -> TicketQuote(
                required, false,
                "本座押金 $required 工分，当前工分 $userCoins 不足（还差 ${required - userCoins}）。可换低押金座位、下调自定义押金，或勾选助学金票。",
                insufficient = true
            )
        }
    }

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
        "suit" to "穿戴舱内宇航服与生命维持背包",
        "helmet" to "扣合宇航头盔与密封面窗",
        "belt" to "自动收紧并扣合五点式安全带",
        "press" to "舱门闭锁旋转密封与增压供氧检查"
    )

    const val SAFETY_STEP_MS = 1200L

    /** 安检自动动画时间轴：0..3 为正在播放第几步，4 表示全部播放完毕；second 为当前步局部进度 0..1。 */
    fun safetyStepAt(elapsedMs: Long): Pair<Int, Float> {
        val totalMs = safetyItems.size * SAFETY_STEP_MS
        if (elapsedMs >= totalMs) return Pair(safetyItems.size, 1f)
        val e = elapsedMs.coerceAtLeast(0L)
        val idx = (e / SAFETY_STEP_MS).toInt()
        val local = (e % SAFETY_STEP_MS).toFloat() / SAFETY_STEP_MS.toFloat()
        return Pair(idx, local)
    }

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
            v < 0.04f -> FlightPhase.LIFTOFF
            v < 0.09f -> FlightPhase.MAX_Q
            v < 0.16f -> FlightPhase.BOOSTER_SEP
            v < 0.25f -> FlightPhase.ORBIT_INSERT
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
                val u = (p / 0.04).toDouble().coerceIn(0.0, 1.0)
                alt = 38.0 * u.pow(1.35)
                speed = 2.2 * u.pow(1.2)
                g = 1.0 + 1.3 * u
                roll = 10f * u.toFloat()
                covered = alt
            }
            FlightPhase.MAX_Q -> {
                val u = ((p - 0.04) / 0.05).toDouble().coerceIn(0.0, 1.0)
                alt = 38.0 + 30.0 * u
                speed = 2.2 + 1.6 * u
                g = 2.3 + 0.7 * u
                roll = (10f + 16f * u.toFloat())
                covered = alt
            }
            FlightPhase.BOOSTER_SEP -> {
                val u = ((p - 0.09) / 0.07).toDouble().coerceIn(0.0, 1.0)
                alt = 68.0 + 42.0 * u
                speed = 3.8 + 1.6 * u
                g = 3.0 - 0.4 * u
                roll = (26f - 14f * u.toFloat())
                covered = alt
            }
            FlightPhase.ORBIT_INSERT -> {
                val u = ((p - 0.16) / 0.09).toDouble().coerceIn(0.0, 1.0)
                alt = 110.0 + (orbitAlt - 110.0) * (1.0 - (1.0 - u).pow(1.6))
                speed = 5.4 + (7.8 - 5.4) * u
                g = 2.6 - 2.58 * u // 末端平滑降至微重力 0.02g，与巡航衔接无跳变
                roll = (12f * (1f - u.toFloat()))
                covered = alt + (destKm - alt) * 0.02 * u
            }
            FlightPhase.CRUISE -> {
                val u = ((p - 0.25) / 0.63).toDouble().coerceIn(0.0, 1.0)
                val frac = 0.02 + 0.86 * u
                covered = destKm * frac
                alt = orbitAlt + (if (dest.kind == AstroCatalog.DestKind.SPACE_STATION) 0.0 else ((frac - 0.02) * 140.0))
                val cruiseSpd = if (dest.kind == AstroCatalog.DestKind.SPACE_STATION) 7.8 else 32.0 + (dest.distLy * 2.4).coerceAtMost(300.0)
                speed = if (dest.kind == AstroCatalog.DestKind.SPACE_STATION) 7.8 else 7.8 + (cruiseSpd - 7.8) * minOf(1.0, u / 0.05)
                g = 0.02
                val rollRamp = ((p - 0.25f) / 0.05f).coerceIn(0f, 1f)
                roll = (4.0 * kotlin.math.sin(p * 40.0)).toFloat() * rollRamp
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
