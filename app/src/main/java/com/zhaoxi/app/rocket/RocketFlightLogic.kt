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

    // v2.25.0 星舰解锁步骤：正式大火箭需累计专注满 60 分钟（不再设工分门槛）；流萤小型火箭全员免费试用；邀请码可兑换一次免费正式票。
    const val UNLOCK_MIN_FOCUS_MINUTES = 60
    const val MIN_DURATION_MIN = 30
    const val MAX_DURATION_MIN = 180

    fun isSectionUnlocked(totalFocusMinutes: Int, coins: Int): Boolean =
        totalFocusMinutes >= UNLOCK_MIN_FOCUS_MINUTES

    fun isFormalFocusUnlocked(totalFocusMinutes: Int): Boolean = totalFocusMinutes >= UNLOCK_MIN_FOCUS_MINUTES

    /** 免费体验卡固定说明①：本演练模式本身不收费。 */
    const val FREE_TRIAL_NO_CHARGE_ZH = "本演练不收费：0 押金、不扣工分，随时可练。"

    /** 免费体验卡固定说明②：正式乘坐需要工分与专注时长门槛、工分去像素小镇（专注小镇）赚取。 */
    const val FORMAL_RIDE_CONDITIONS_ZH = "正式乘坐需工分抵押 + 累计专注满 $UNLOCK_MIN_FOCUS_MINUTES 分钟（去像素小镇赚工分攒时长）。"

    fun unlockStatusText(totalFocusMinutes: Int, coins: Int): String {
        return "正式乘坐条件：累计专注满 $UNLOCK_MIN_FOCUS_MINUTES 分钟（当前 $totalFocusMinutes 分钟）+ 工分抵押出票（当前工分 $coins）。工分与时长去前面的像素小镇（专注小镇）专注和互动赚取；1 分钟免费体验本身不收费。"
    }

    fun normalizeCustomDurationAllowTrial(rawMinutes: Int, freeTrial: Boolean): Int =
        if (freeTrial) 1 else normalizeCustomDuration(rawMinutes)

    /** 用户选定航行时长：必须 ≥ 目的地推荐时长（只能比推荐多、不能比推荐少，且不低于 30 分钟）。 */
    fun enforceMinRecommendedDuration(rawMinutes: Int, recommendedMinutes: Int): Int {
        val norm = normalizeCustomDuration(rawMinutes)
        val recNorm = normalizeCustomDuration(recommendedMinutes)
        return maxOf(norm, recNorm)
    }

    // ------------------------------------------------------------ 固定 5 档等距非赌博抵押（只能选档位，不能自由输入）

    /** 5 个固定档位倍数：底押 ×1.0 / ×1.5 / ×2.0 / ×2.5 / ×3.0（最低=座位底押，最高上限=3 倍底押）。 */
    val STAKE_TIER_MULTIPLIERS: List<Double> = listOf(1.0, 1.5, 2.0, 2.5, 3.0)

    fun stakeTierDeposits(minDeposit: Int): List<Int> {
        val base = minDeposit.coerceAtLeast(100)
        val raw = STAKE_TIER_MULTIPLIERS.map { kotlin.math.round(base * it).toInt().coerceAtMost(MAX_STAKE_DEPOSIT) }
        // 保证严格递增且无重复（底押极小时逐档 +5 兜底）
        val out = ArrayList<Int>()
        for (v in raw) {
            val prev = out.lastOrNull() ?: 0
            out.add(if (out.isEmpty()) base else maxOf(v, prev + 5))
        }
        return out
    }

    data class StakeTierOption(
        val tierIndex: Int,          // 0..4（共 5 档）
        val depositCoins: Int,
        val stakeProfitCoins: Int,   // 抵押净回报（不含本金）
        val focusRewardCoins: Int,   // 基础专注工分
        val netGainCoins: Int,       // 每次成功净赚 = 抵押回报 + 专注工分（本金退回不算赚）
        val totalArriveCoins: Int    // 抵达总回账 = 本金 + 净赚
    )

    fun stakeTierOptions(
        minDeposit: Int,
        booster: AstroCatalog.BoosterOption,
        durationMin: Int
    ): List<StakeTierOption> {
        val focusReward = WorkshopRef.rewardCoins(durationMin.coerceIn(1, 180), true)
        return stakeTierDeposits(minDeposit).mapIndexed { idx, dep ->
            val profit = stakeProfitFor(dep, booster)
            StakeTierOption(idx, dep, profit, focusReward, profit + focusReward, dep + profit + focusReward)
        }
    }

    /** 5 档平均每次净赚工分（用于界面提示「平均每次净赚多少」）。 */
    fun averageStakeNetGain(minDeposit: Int, booster: AstroCatalog.BoosterOption, durationMin: Int): Int {
        val opts = stakeTierOptions(minDeposit, booster, durationMin)
        if (opts.isEmpty()) return 0
        return kotlin.math.round(opts.map { it.netGainCoins }.average()).toInt()
    }

    /** 自定义专注时长规范化：最小 30 分钟（星舰挑战起点半小时）、最大 180 分钟，且必须为 5 的倍数。 */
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

    /** 按座位标价直接计算押金（v2.25.0 起取消助学金票，参数 customDeposit/allowScholarship 仅为旧签名兼容保留，UI 不再传入）。 */
    fun quoteSeatTicket(
        seat: AstroCatalog.CabinSeat, userCoins: Int, customDeposit: Int? = null, allowScholarship: Boolean = false
    ): TicketQuote {
        val required = seat.priceCoins.coerceIn(0, 5000)
        val cls = seat.seatClass.labelZh
        return if (userCoins >= required) {
            TicketQuote(required, false, "$cls · ${seat.code} 座位押金 $required 工分：全程抵达全额退还并正常发放专注工分；违规伞降或主动中止押金不退。")
        } else {
            TicketQuote(
                required, false,
                "本座押金 $required 工分，当前工分 $userCoins 不足（还差 ${required - userCoins}）。可换低押金座位，或免费坐流萤小火箭。",
                insufficient = true
            )
        }
    }

    enum class TicketMode { FREE_TRIAL, NORMAL_DEPOSIT, INVITE_FREE }

    data class RideQuote(
        val mode: TicketMode,
        val depositCoins: Int,
        val canIssue: Boolean,
        val explainZh: String,
        val lockedByFocus: Boolean = false,
        val insufficient: Boolean = false,
        val minDepositCoins: Int = 0,
        val stakeProfitCoins: Int = 0,      // 全程抵达时额外发放的抵押净回报（不含退回的本金与基础专注工分）
        val focusRewardCoins: Int = 0,       // 全程抵达时按 Workshop 规则发放的基础专注工分
        val totalArriveGainCoins: Int = 0    // 全程抵达后总回账（本金 + 抵押回报 + 基础专注工分）
    ) {
        val isFreeTicket: Boolean get() = mode != TicketMode.NORMAL_DEPOSIT
    }

    const val MAX_STAKE_DEPOSIT = 5_000
    const val FREE_TRIAL_DURATION_MIN = 1

    /**
     * 最低抵押基准：由座位标价 × 火箭押金系数 × 助推押金系数计算（四款火箭全部 >0，均需花工分抵押）。
     */
    fun minDepositFor(
        seat: AstroCatalog.CabinSeat,
        rocket: AstroCatalog.RocketModel,
        booster: AstroCatalog.BoosterOption
    ): Int = kotlin.math.round(seat.priceCoins * rocket.depositFactor * booster.depositFactor).toInt().coerceIn(100, MAX_STAKE_DEPOSIT)

    /**
     * 抵押回报递增曲线（连续分段线性积分，边际收益率随抵押额上升：20% → 35% → 55% → 80%，再乘助推加成）。
     * 抵押越多净回报严格越多；中途失败/伞降本金与回报全部归零。
     */
    fun stakeProfitFor(depositCoins: Int, booster: AstroCatalog.BoosterOption = AstroCatalog.boosterOption("b_solo")): Int {
        val d = depositCoins.coerceAtLeast(0).toDouble()
        var bonus = 0.0
        bonus += minOf(d, 100.0) * 0.20
        if (d > 100.0) bonus += (minOf(d, 300.0) - 100.0) * 0.35
        if (d > 300.0) bonus += (minOf(d, 800.0) - 300.0) * 0.55
        if (d > 800.0) bonus += (d - 800.0) * 0.80
        return kotlin.math.floor(bonus * (1.0 + booster.profitRateBonus)).toInt().coerceAtLeast(0)
    }

    /** 建议航行时长：按目的地实时距离正比增长（15–180 分钟）。 */
    fun suggestedDurationFor(dest: AstroCatalog.Destination, date: LocalDate): Int =
        dest.recommendedMinutesOn(date)

    /** 设置页「免费体验 1 分钟」专用报价：0 押金、0 回报、不消耗邀请码，结果不计入正式统计。 */
    fun quoteFreeTrial(): RideQuote = RideQuote(
        mode = TicketMode.FREE_TRIAL, depositCoins = 0, canIssue = true,
        explainZh = "免费体验 1 分钟（简版单芯模型）：0 工分押金，完整走完选座、圆角抽票、安检、点火喊号与抵达流程；不发工分、不计累计专注与中断，正式数据零变化。",
        minDepositCoins = 0, stakeProfitCoins = 0, focusRewardCoins = 0, totalArriveGainCoins = 0
    )

    /**
     * 统一出票规则（v2.26.0）：
     * 1) 四款火箭常规航程一律需要工分抵押（押金不低于最低抵押，第二步可自行调高）；
     * 2) 抵押越多抵达回报越高，违规伞降或主动中止抵押全部没收；
     * 3) 邀请码免费额度改为默认关闭的可选项（useInviteCredit=true 且 inviteCredits>0 才启用，保护已发邀请码权益）；
     * 4) freeTrial=true 仅由设置页 1 分钟免费体验入口触发。
     */
    fun quoteRide(
        seat: AstroCatalog.CabinSeat,
        rocket: AstroCatalog.RocketModel,
        userCoins: Int,
        totalFocusMinutes: Int,
        inviteCredits: Int,
        booster: AstroCatalog.BoosterOption = AstroCatalog.boosterOption(AstroCatalog.defaultBoosterIdForRocket(rocket.id)),
        customDeposit: Int? = null,
        useInviteCredit: Boolean = false,
        freeTrial: Boolean = false,
        durationMin: Int = 25
    ): RideQuote {
        if (freeTrial) return quoteFreeTrial()
        val minDep = minDepositFor(seat, rocket, booster)
        val profitMultFocus = WorkshopRef.rewardCoins(durationMin.coerceIn(1, 180), true)

        val focusReady = totalFocusMinutes >= UNLOCK_MIN_FOCUS_MINUTES
        if (useInviteCredit && inviteCredits > 0) {
            return RideQuote(
                TicketMode.INVITE_FREE, 0, focusReady,
                if (focusReady) "邀请码体验票（自主勾选）：本票 0 工分抵押，出票时消耗 1 次邀请免费额度（剩余 $inviteCredits 次），抵达享正常专注工分，不另加抵押回报。"
                else "邀请码免费票也需累计专注满 $UNLOCK_MIN_FOCUS_MINUTES 分钟才能正式起飞（当前 $totalFocusMinutes 分钟，还差 ${UNLOCK_MIN_FOCUS_MINUTES - totalFocusMinutes} 分钟）。1 分钟免费体验本身不收费可随时演练，专注时长请去前面的像素小镇（专注小镇）专注积累。",
                minDepositCoins = minDep, stakeProfitCoins = 0, focusRewardCoins = profitMultFocus, totalArriveGainCoins = profitMultFocus
            )
        }

        val required = (customDeposit ?: minDep).coerceAtLeast(minDep).coerceAtMost(MAX_STAKE_DEPOSIT)
        val profit = stakeProfitFor(required, booster)
        val arriveTotal = required + profit + profitMultFocus
        return when {
            !focusReady -> RideQuote(
                TicketMode.NORMAL_DEPOSIT, required, false,
                "正式乘坐需累计专注满 $UNLOCK_MIN_FOCUS_MINUTES 分钟才能进入（当前 $totalFocusMinutes 分钟，还差 ${UNLOCK_MIN_FOCUS_MINUTES - totalFocusMinutes} 分钟），且需 $required 工分抵押。请先去前面的像素小镇（专注小镇）专注和生活互动积累时长与工分；上方 1 分钟免费体验本身不收费（0 押金、不扣工分），可随时演练。",
                insufficient = userCoins < required,
                minDepositCoins = minDep, stakeProfitCoins = profit, focusRewardCoins = profitMultFocus, totalArriveGainCoins = arriveTotal
            )
            userCoins >= required -> RideQuote(
                TicketMode.NORMAL_DEPOSIT, required, true,
                "${rocket.shortName}·${booster.shortName} · ${seat.code} 抵押 $required 工分（最低 $minDep）：抵达退还本金并净赚 $profit 抵押回报 + $profitMultFocus 专注工分（合计回账 $arriveTotal）；失败抵押全部消失。",
                minDepositCoins = minDep, stakeProfitCoins = profit, focusRewardCoins = profitMultFocus, totalArriveGainCoins = arriveTotal
            )
            else -> RideQuote(
                TicketMode.NORMAL_DEPOSIT, required, false,
                "当前抵押设定 $required 工分（最低 $minDep），你的工分 $userCoins 不足（还差 ${required - userCoins}）。工分不够可去前面的像素小镇（专注小镇）通过专注与生活互动赚取，或点下方按钮用不收费的 1 分钟免费体验跑一遍全流程（0 押金不扣工分）。",
                insufficient = true,
                minDepositCoins = minDep, stakeProfitCoins = profit, focusRewardCoins = profitMultFocus, totalArriveGainCoins = arriveTotal
            )
        }
    }

    /** 避免循环依赖：通过轻量引用调用 Workshop 计分（数值完全沿用 Workshop.rewardCoins 不改）。 */
    private object WorkshopRef {
        fun rewardCoins(minutes: Int, enforced: Boolean): Int = com.zhaoxi.app.data.Workshop.rewardCoins(minutes, enforced)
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
        val orbitAlt = if (dest.kind == AstroCatalog.DestKind.SPACE_STATION) dest.baseDistKm.coerceIn(100.0, 60_000.0) else 400.0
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

    // ------------------------------------------------------------ 打印机走纸时间轴（圆角票纸：先一卡一卡步进，再顺滑吐出，整体放慢）

    const val PRINT_TOTAL_MS = 5_800L
    const val PRINT_STEP_COUNT = 3
    const val PRINT_STEP_PHASE_END_MS = 2_100L
    const val PRINT_STEP_SPAN = 0.62f

    /**
     * 走纸刚体平移进度 0..1（单调不减）：
     * - 0..2100 ms：只卡 3 下（3 格棘轮步进，每格 700 ms：前 42% 推进一格、后 58% 停稳，形成「卡两三下」机械节奏），出到 62% 纸长；
     * - 2100..5800 ms：剩余 38% 纸长用 3.7 秒 smoothstep 顺滑慢速滑出（用户要求卡两三下后顺畅往下滑）。
     */
    fun ticketPrintProgressAt(elapsedMs: Long): Float {
        val t = elapsedMs.coerceIn(0L, PRINT_TOTAL_MS)
        if (t >= PRINT_TOTAL_MS) return 1f
        return if (t < PRINT_STEP_PHASE_END_MS) {
            val stepDur = PRINT_STEP_PHASE_END_MS.toDouble() / PRINT_STEP_COUNT
            val k = (t / stepDur).toInt().coerceIn(0, PRINT_STEP_COUNT - 1)
            val local = (t - k * stepDur) / stepDur
            val advPortion = 0.42
            val frac = if (local < advPortion) {
                val u = local / advPortion
                1.0 - (1.0 - u) * (1.0 - u)
            } else 1.0
            (((k + frac) / PRINT_STEP_COUNT) * PRINT_STEP_SPAN).toFloat().coerceIn(0f, PRINT_STEP_SPAN)
        } else {
            val u = ((t - PRINT_STEP_PHASE_END_MS).toFloat() / (PRINT_TOTAL_MS - PRINT_STEP_PHASE_END_MS)).coerceIn(0f, 1f)
            val smooth = u * u * (3f - 2f * u)
            (PRINT_STEP_SPAN + (1f - PRINT_STEP_SPAN) * smooth).coerceIn(PRINT_STEP_SPAN, 1f)
        }
    }

    fun ticketPrintStatusZh(elapsedMs: Long): String = when {
        elapsedMs >= PRINT_TOTAL_MS -> "出票完成 · 圆角船票已整张吐出"
        elapsedMs < PRINT_STEP_PHASE_END_MS -> {
            val stepDur = PRINT_STEP_PHASE_END_MS.toDouble() / PRINT_STEP_COUNT
            val idx = ((elapsedMs / stepDur).toInt() + 1).coerceIn(1, PRINT_STEP_COUNT)
            "一卡一卡机械走纸中 · 第 $idx/$PRINT_STEP_COUNT 格"
        }
        else -> "步进完成 · 正在顺滑吐出船票…"
    }

    /** 步进停稳或刚落格时的机壳微震强度 0..1（供打印机外壳轻微机械回弹）。 */
    fun printerKickAt(elapsedMs: Long): Float {
        if (elapsedMs < 0L || elapsedMs >= PRINT_STEP_PHASE_END_MS) return 0f
        val stepDur = PRINT_STEP_PHASE_END_MS / PRINT_STEP_COUNT.toDouble()
        val local = (elapsedMs % stepDur) / stepDur
        return if (local < 0.42) 0f else kotlin.math.sin(((local - 0.42) / 0.58 * Math.PI).toFloat()) * (1f - (local - 0.42).toFloat())
    }

    // ------------------------------------------------------------ 点火喊号程序时间轴（先喊号，喊完「点火」蓄力后才起飞）

    data class IgnitionCallout(
        val startMs: Long, val speakerZh: String, val lineZh: String, val speakText: String,
        val countdownValue: Int? = null, // 10..1 为秒级倒计时，0 代表「点火」，null 为非数字口令
        val isIgnite: Boolean = false
    )

    val ignitionCallouts: List<IgnitionCallout> by lazy {
        val pre = listOf(
            IgnitionCallout(0L, "指挥席", "各号注意，星舰发射程序正式启动，请各战位按序报告状态。", "各号注意，星舰发射程序启动"),
            IgnitionCallout(1_900L, "安检席", "舱门闭锁与气密增压完毕，生命保障与宇航员状态良好。", "舱门闭锁完毕，生命保障正常"),
            IgnitionCallout(3_800L, "动力席", "主发动机涡轮泵起转，推进剂供给压力正常，推力室待命。", "涡轮泵起转，推进剂供给正常"),
            IgnitionCallout(5_700L, "测控席", "航线装订完成，测控遥测链路锁定，助推组待命分离。", "航线装订完成，遥测链路锁定"),
            IgnitionCallout(7_600L, "指挥席", "各战位状态确认完毕 —— 进入秒级倒计时！", "各战位就绪，进入秒级倒计时")
        )
        val cnNums = listOf("十", "九", "八", "七", "六", "五", "四", "三", "二", "一")
        val counts = (0 until 10).map { i ->
            val nText = cnNums[i]
            IgnitionCallout(
                IGNITION_COUNT_START_MS + i * IGNITION_COUNT_STEP_MS,
                "口令席", "倒计时 $nText —— 各号准备！", nText, countdownValue = 10 - i
            )
        }
        pre + counts + IgnitionCallout(
            IGNITION_FIRE_MS, "指挥席", "各号注意——点火！发动机全推力工作，发射！", "点火！", countdownValue = 0, isIgnite = true
        )
    }

    const val IGNITION_COUNT_START_MS = 9_500L
    const val IGNITION_COUNT_STEP_MS = 880L
    const val IGNITION_FIRE_MS = IGNITION_COUNT_START_MS + 10 * IGNITION_COUNT_STEP_MS // 18,300 ms
    const val IGNITION_TOTAL_MS = IGNITION_FIRE_MS + 1_700L                            // 20,000 ms 喊完点火留轰鸣蓄力后再起飞

    /** 当前已开始的口令下标（0 起；elapsed<0 返回 -1）。 */
    fun ignitionCalloutIndexAt(elapsedMs: Long): Int {
        var idx = -1
        ignitionCallouts.forEachIndexed { i, c -> if (elapsedMs >= c.startMs) idx = i }
        return idx
    }

    /** 大屏数字：9500..18300 依次显示 10..1；18300..20000 显示 0（点火态）；其余区间返回 null。 */
    fun ignitionCountdownValueAt(elapsedMs: Long): Int? {
        if (elapsedMs < IGNITION_COUNT_START_MS || elapsedMs >= IGNITION_TOTAL_MS) return null
        if (elapsedMs >= IGNITION_FIRE_MS) return 0
        val idx = ((elapsedMs - IGNITION_COUNT_START_MS) / IGNITION_COUNT_STEP_MS).toInt().coerceIn(0, 9)
        return 10 - idx
    }
}
