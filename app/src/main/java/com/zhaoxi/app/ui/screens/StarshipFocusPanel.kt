package com.zhaoxi.app.ui.screens
import com.zhaoxi.app.ui.theme.StarUi

import android.Manifest
import androidx.compose.ui.text.style.TextAlign
import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhaoxi.app.data.astro.AstroCatalog
import com.zhaoxi.app.focus.FocusEngine
import com.zhaoxi.app.focus.FocusOverlay
import com.zhaoxi.app.rocket.FormationLan
import com.zhaoxi.app.rocket.FormationLogic
import com.zhaoxi.app.rocket.RocketFlightLogic
import com.zhaoxi.app.rocket.StarshipEnvMonitor
import com.zhaoxi.app.rocket.StarshipFlightGuard
import com.zhaoxi.app.rocket.StarshipLogStore
import com.zhaoxi.app.state.ZhaoxiState
import com.zhaoxi.app.ui.components.Text
import com.zhaoxi.app.ui.theme.CardWhite
import com.zhaoxi.app.ui.theme.Coral
import com.zhaoxi.app.ui.theme.CoralSoft
import com.zhaoxi.app.ui.theme.CoralStrong
import com.zhaoxi.app.ui.theme.Display
import com.zhaoxi.app.ui.theme.Ink
import com.zhaoxi.app.ui.theme.InkFaint
import com.zhaoxi.app.ui.theme.InkSoft
import com.zhaoxi.app.ui.theme.InkSolid
import com.zhaoxi.app.ui.theme.Lime
import com.zhaoxi.app.ui.theme.LimeSoft
import com.zhaoxi.app.ui.theme.Line
import com.zhaoxi.app.ui.theme.Paper
import com.zhaoxi.app.ui.theme.PaperDeep
import com.zhaoxi.app.ui.theme.Sans
import com.zhaoxi.app.ui.theme.Teal
import com.zhaoxi.app.ui.theme.TealBtn
import com.zhaoxi.app.ui.theme.TealSoft
import com.zhaoxi.app.ui.theme.TealStrong
import java.time.LocalDate
import java.util.Locale

/**
 * 原创「星舰航程 · 强制专注」主控面板（v2.26.0）：
 * - 第一步：34 个真实目的地按均匀对数距离档 D1–D12 划分，时长随距离正比增长；四款火箭 × 四种助推任选。
 * - 第二步：选座并自由设置工分抵押（四款火箭均需抵押，阶梯回报押得越多赚越多，失败抵押全没）。
 * - 第三步：圆角船票先「一卡一卡」机械步进再顺滑吐出（4.4 秒慢速整张刚体抽出）。
 * - 第四步：四段安检 → 飞行模式自检 → 点火喊号程序（口令+倒计时+TTS/音效，喊完才起飞）→ 守卫航行 → 抵达结算。
 * - 免费体验：设置页「星舰免费体验（1 分钟）」入口进入简版单芯模型完整流程，silent 结算对正式工分/时长/日志零影响。
 */
@Composable
fun StarshipFocusPanel(
    state: ZhaoxiState,
    onBanner: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val ctx = LocalContext.current
    val starshipPrefs = remember { ctx.applicationContext.getSharedPreferences("zhaoxi_starship_ui", Context.MODE_PRIVATE) }
    val today = LocalDate.now()

    var stage by rememberSaveable { mutableStateOf("map") }
    var mapMode by rememberSaveable { mutableIntStateOf(2) }
        LaunchedEffect(Unit) { if (mapMode !in listOf(0, 1, 2)) mapMode = 2 }
    var destId by rememberSaveable { mutableStateOf("tianhe") }
    var seatId by rememberSaveable { mutableStateOf("e_05c") }
    var siteId by rememberSaveable { mutableStateOf("wenchang") }
    var rocketId by rememberSaveable { mutableStateOf(starshipPrefs.getString("rocket_model_id", "liuying") ?: "liuying") }
    var boosterId by rememberSaveable { mutableStateOf(starshipPrefs.getString("booster_id", "b_solo") ?: "b_solo") }
    var durationMin by rememberSaveable { mutableIntStateOf(RocketFlightLogic.MIN_DURATION_MIN) }
    var customDeposit by rememberSaveable { mutableIntStateOf(0) }
    var useInviteTicket by rememberSaveable { mutableStateOf(false) }
    var freeTrialMode by rememberSaveable { mutableStateOf(starshipPrefs.getBoolean("starship_trial_active", false)) }
    var trialStartCoins by rememberSaveable { mutableIntStateOf(0) }
    var lastRefundedPrincipal by rememberSaveable { mutableIntStateOf(0) }
    var lastStakeProfitPaid by rememberSaveable { mutableIntStateOf(0) }
    var lastForfeitedStake by rememberSaveable { mutableIntStateOf(0) }
    var ignitionSettled by remember { mutableStateOf(false) }
    var showStartRuleDialog by remember { mutableStateOf(false) }
    var showFormationDialog by remember { mutableStateOf(false) }
    var formationTick by remember { mutableIntStateOf(0) }
    var inviteCredits by remember { mutableIntStateOf(com.zhaoxi.app.rocket.StarshipInviteStore.credits(ctx)) }
    var ticketInviteFreeUsed by rememberSaveable { mutableStateOf(false) }
    var ticketInlineHint by remember(stage) { mutableStateOf("") }
    var ticketNo by rememberSaveable { mutableStateOf("") }
    var passengerAlias by rememberSaveable { mutableStateOf("") }
    var depositPaid by rememberSaveable { mutableIntStateOf(0) }
    var safetyKeysCsv by rememberSaveable { mutableStateOf("") }
    var logVersion by remember { mutableIntStateOf(0) }
    var logsOpen by remember { mutableStateOf(false) }

    val unlocked = RocketFlightLogic.isSectionUnlocked(state.data.focus.minutes, state.data.focus.coins)

    val dest = remember(destId) { AstroCatalog.destination(destId) }
    val site = remember(siteId) { AstroCatalog.launchSites.firstOrNull { it.id == siteId } ?: AstroCatalog.launchSites.first() }
    val rocketModel = remember(rocketId) { AstroCatalog.rocketModel(rocketId) }
    val seatsForRocket = remember(rocketModel.id) { AstroCatalog.cabinSeatsForRocket(rocketModel.id) }
    val seat = remember(rocketModel.id, seatId) { seatsForRocket.firstOrNull { it.id == seatId } ?: AstroCatalog.defaultSeatForRocket(rocketModel.id) }
    val booster = remember(boosterId) { AstroCatalog.boosterOption(boosterId) }
    val rideRocketModel = remember(rocketModel.id, booster.id) { booster.applyTo(rocketModel) }
    val effectiveDurationMin = if (freeTrialMode) RocketFlightLogic.FREE_TRIAL_DURATION_MIN else durationMin
    val rideQuote = RocketFlightLogic.quoteRide(
        seat, rocketModel, state.data.focus.coins, state.data.focus.minutes, inviteCredits,
        booster = booster, customDeposit = customDeposit.takeIf { it > 0 },
        useInviteCredit = useInviteTicket, freeTrial = freeTrialMode, durationMin = effectiveDurationMin
    )

    var env by remember { mutableStateOf(StarshipEnvMonitor.read(ctx)) }
    var trackerKey by remember { mutableIntStateOf(0) }
    val tracker = remember(trackerKey) { RocketFlightLogic.ViolationTracker() }
    var graceLeftSec by remember { mutableIntStateOf(10) }
    var violationActive by remember { mutableStateOf(false) }
    var ejectReason by rememberSaveable { mutableStateOf("") }
    var ejectProgress by remember { mutableFloatStateOf(0f) }
    var arrivedStampScale by remember { mutableFloatStateOf(0f) }

    // 星舰网络状态实时监听（舱内蓝牙简报功能已移除，不再后台开启蓝牙监听）
    DisposableEffect(Unit) {
        val unregister = StarshipEnvMonitor.registerStateReceiver(ctx) { env = StarshipEnvMonitor.read(ctx) }
        onDispose { unregister() }
    }

    fun startFreeTrialFlow() {
        if (FocusEngine.running) { onBanner("已有专注正在进行，请先结束当前专注再开始免费体验"); return }
        trialStartCoins = state.data.focus.coins
        freeTrialMode = true
        starshipPrefs.edit().putBoolean("starship_trial_active", true).apply()
        rocketId = "liuying"
        boosterId = "b_solo"
        starshipPrefs.edit().putString("rocket_model_id", "liuying").putString("booster_id", "b_solo").apply()
        seatId = AstroCatalog.defaultSeatForRocket("liuying").id
        destId = "tianhe"
        durationMin = RocketFlightLogic.FREE_TRIAL_DURATION_MIN
        customDeposit = 0
        useInviteTicket = false
        ticketInviteFreeUsed = false
        depositPaid = 0
        safetyKeysCsv = ""
        ticketNo = ""
        ejectReason = ""
        stage = "map"
        onBanner("已进入 1 分钟免费体验：0 押金，不影响正式工分与专注时长")
    }

    fun exitFreeTrialFlow() {
        freeTrialMode = false
        starshipPrefs.edit().putBoolean("starship_trial_active", false).apply()
        durationMin = dest.recommendedMinutesOn(today)
        customDeposit = 0
        safetyKeysCsv = ""
        ticketNo = ""
        depositPaid = 0
        ticketInviteFreeUsed = false
        FocusEngine.clearLastSession()
        stage = "map"
    }

    fun voidFlightByBackgroundKill(snap: StarshipFlightGuard.Snapshot?, reason: String) {
        val lost = snap?.depositPaid ?: depositPaid
        lastForfeitedStake = lost
        if (FocusEngine.running) runCatching { FocusEngine.abandon() }
        FocusOverlay.hide()
        val silentSnap = snap?.isSilent ?: freeTrialMode
        StarshipFlightGuard.clear(ctx)
        // 抵押本金此前已扣除，此处绝不 refund、绝不发放抵押回报
        depositPaid = 0
        ticketInviteFreeUsed = false
        ejectReason = reason
        ejectProgress = 1f
        if (!silentSnap) {
            StarshipLogStore.add(
                ctx,
                RocketFlightLogic.VoyageLog(
                    (snap?.ticketNo ?: ticketNo).ifBlank { "ZXS-LOCAL" },
                    (snap?.destId ?: dest.id), (snap?.destName ?: dest.nameZh), (snap?.seatCode ?: seat.code),
                    0, (snap?.durationMin ?: effectiveDurationMin), today.toString(), "EJECTED", dest.distanceLabelOn(today)
                )
            )
            logVersion++
        } else {
            freeTrialMode = true
            starshipPrefs.edit().putBoolean("starship_trial_active", true).apply()
        }
        stage = "aborted"
        onBanner(if (silentSnap) "免费体验因后台被清理终止（正式账户仍零影响）" else "检测到 App 后台被删除/划掉：本次航程直接作废，抵押 $lost 工分已全部扣除")
    }

    LaunchedEffect(Unit) {
        val guardSnap = StarshipFlightGuard.readSnapshot(ctx)
        if (guardSnap != null && StarshipFlightGuard.isFlightVoid(true, guardSnap.taskRemoved || StarshipFlightGuard.isTaskRemovedNow(ctx), FocusEngine.running)) {
            // 后台被划掉或进程被杀：立即作废且没收抵押（回报与后台存活挂钩，未存活则无回报）
            voidFlightByBackgroundKill(guardSnap, "检测到星舰航行期间 App 后台被划掉/删除或进程退出，本次航程直接作废，抵押全部扣除")
        } else if (FocusEngine.running && FocusEngine.taskTitle.startsWith("🚀 星舰")) {
            FocusOverlay.hide()
            if (stage in listOf("map", "dive", "cabin", "ticket", "safety", "preflight")) {
                stage = "in_flight"
            }
        } else if (com.zhaoxi.app.rocket.StarshipTrialEntry.consume(ctx)) {
            startFreeTrialFlow()
        }
    }

    fun writeLog(result: String, actualMin: Int) {
        if (freeTrialMode) return
        StarshipLogStore.add(
            ctx,
            RocketFlightLogic.VoyageLog(
                ticketNo.ifBlank { "ZXS-LOCAL" }, dest.id, dest.nameZh, seat.code, actualMin, durationMin,
                today.toString(), result, dest.distanceLabelOn(today)
            )
        )
        logVersion++
    }

    fun cancelIgnitionRefund(msg: String? = null) {
        val d = com.zhaoxi.app.rocket.IgnitionRegretPolicy.settle(stage, depositPaid, ticketInviteFreeUsed, ignitionSettled)
        if (!d.shouldCancel) return
        ignitionSettled = true
        if (d.refundCoins > 0) state.refundFocusCoins(d.refundCoins)
        if (d.refundInvite) com.zhaoxi.app.rocket.StarshipInviteStore.refundCredit(ctx)
        ticketInviteFreeUsed = false
        depositPaid = 0
        inviteCredits = com.zhaoxi.app.rocket.StarshipInviteStore.credits(ctx)
        tracker.reset()
        violationActive = false
        graceLeftSec = 10
        safetyKeysCsv = ""
        ticketNo = ""
        stage = d.nextStage
        onBanner(msg ?: d.bannerZh)
    }

    // 系统返回手势/返回键：点火倒计时未结束按反悔处理，全额退押金不扣分
    androidx.activity.compose.BackHandler(enabled = stage == "ignition" && !ignitionSettled) {
        cancelIgnitionRefund()
    }

    // 倒计时/语音期间切出 App 退到后台：同样视为正式起飞前反悔，全额退还且不进入后台作废没收逻辑
    val lifecycleOwnerForIgnition = androidx.compose.ui.platform.LocalLifecycleOwner.current
    val ignitionCancelLatest by androidx.compose.runtime.rememberUpdatedState(newValue = { cancelIgnitionRefund("点火倒计时未结束已切出 App：尚未正式起飞，押金已全额退还、工分零扣除") })
    androidx.compose.runtime.DisposableEffect(lifecycleOwnerForIgnition) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, ev ->
            if (ev == androidx.lifecycle.Lifecycle.Event.ON_STOP) ignitionCancelLatest()
        }
        lifecycleOwnerForIgnition.lifecycle.addObserver(obs)
        onDispose { lifecycleOwnerForIgnition.lifecycle.removeObserver(obs) }
    }

    fun clearFlightReservation(refundDeposit: Boolean) {
        if (refundDeposit && depositPaid > 0) state.refundFocusCoins(depositPaid)
        depositPaid = 0
        if (refundDeposit && ticketInviteFreeUsed) {
            com.zhaoxi.app.rocket.StarshipInviteStore.refundCredit(ctx)
            ticketInviteFreeUsed = false
        }
        inviteCredits = com.zhaoxi.app.rocket.StarshipInviteStore.credits(ctx)
        tracker.reset()
        violationActive = false
        graceLeftSec = 10
    }

    fun triggerEject(reason: String) {
        if (stage != "in_flight") return
        ejectReason = reason
        ejectProgress = 0f
        stage = "ejecting"
        val actualMin = FocusEngine.lastSession?.minutes ?: ((FocusEngine.totalSec - FocusEngine.remainSec) / 60).coerceAtLeast(0)
        lastForfeitedStake = depositPaid
        StarshipFlightGuard.clear(ctx)
        if (FocusEngine.running) FocusEngine.abandon() // 免费体验会话 silent=true，主结算器会跳过扣分与中断记录
        FocusOverlay.hide()
        depositPaid = 0 // 抵押本金已于出票时扣除，失败一律归零不退（体验票为 0）
        ticketInviteFreeUsed = false // 邀请票已起飞，额度不退回（每码限 1 次）
        writeLog("EJECTED", actualMin)
    }

    // 飞行前自检页周期轮询（兼容不发标准广播的 ROM）
    LaunchedEffect(stage) {
        if (stage == "preflight") {
            while (stage == "preflight") {
                env = StarshipEnvMonitor.read(ctx)
                kotlinx.coroutines.delay(1000L)
            }
        }
    }

    // 航行中守卫与正常完成结算
    LaunchedEffect(stage) {
        if (stage == "in_flight") {
            while (stage == "in_flight") {
                if (StarshipFlightGuard.isTaskRemovedNow(ctx)) {
                    voidFlightByBackgroundKill(StarshipFlightGuard.readSnapshot(ctx), "检测到 App 任务卡片被划掉（后台被删除），本次航程直接作废，抵押全部扣除")
                    break
                }
                env = StarshipEnvMonitor.read(ctx)
                val snap = tracker.update(env, System.currentTimeMillis(), armed = FocusEngine.running)
                violationActive = snap.violating
                graceLeftSec = snap.graceLeftSec
                if (snap.shouldEject) {
                    triggerEject("网络条件未满足（" + RocketFlightLogic.violationReasons(env).joinToString("、") + "）")
                    break
                }
                if (!FocusEngine.running) {
                    val ls = FocusEngine.lastSession
                    if (ls != null && ls.abandoned) {
                        triggerEject("强制专注中途被外部中止")
                        break
                    } else if (ls != null || FocusEngine.result != null) {
                        StarshipFlightGuard.clear(ctx)
                        val refunded = depositPaid
                        val profitBonus = if (rideQuote.mode == RocketFlightLogic.TicketMode.NORMAL_DEPOSIT) rideQuote.stakeProfitCoins else 0
                        ticketInviteFreeUsed = false // 已起飞抵达，邀请免费额度正式核销不退回
                        lastRefundedPrincipal = refunded
                        lastStakeProfitPaid = profitBonus
                        clearFlightReservation(refundDeposit = true)
                        if (!freeTrialMode && profitBonus > 0) state.awardStakeProfit(profitBonus)
                        if (freeTrialMode) FocusEngine.clearLastSession() else writeLog("COMPLETED", ls?.minutes ?: durationMin)
                        stage = "landing" // 抵达前播放对接/着陆过场，完成后自动进入圆满完成页
                        arrivedStampScale = 0f
                        onBanner(
                            if (freeTrialMode) "🎉 1 分钟免费体验完成：工分、时长与正式统计零变化"
                            else "🚀 已安全抵达 ${dest.nameZh}！抵押本金 $refunded 已退回，另发阶梯抵押回报 $profitBonus 工分，专注工分照常发放"
                        )
                        break
                    }
                }
                kotlinx.coroutines.delay(650L)
            }
        }
    }

    // 伞降 6.8 秒逐帧（60fps）平滑推进，配合 ParachuteAbortCanvas 开伞物理动画
    LaunchedEffect(stage) {
        if (stage == "ejecting") {
            var lastMs = -1L
            var accMs = 0L
            while (accMs < 6800L) {
                val nowMs = androidx.compose.runtime.withFrameMillis { it } // 单位毫秒
                if (lastMs >= 0L) accMs += (nowMs - lastMs).coerceIn(0L, 80L)
                lastMs = nowMs
                ejectProgress = (accMs / 6800f).coerceIn(0f, 1f)
            }
            ejectProgress = 1f
            stage = "aborted"
        }
    }

    LaunchedEffect(stage) {
        if (stage == "arrived") {
            arrivedStampScale = 2.2f
            kotlinx.coroutines.delay(180)
            arrivedStampScale = 1f
        }
    }

    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF1D2C58), Color(0xFF2A3166))))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (stage == "map") {
            val fLine = remember(formationTick) { FormationLogic.summaryLine(FormationLan.localCard(ctx)) }
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(StarUi.Card).clickable { showFormationDialog = true }.padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("👥 好友组队一起升空", fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = StarUi.Ink, modifier = Modifier.weight(1f))
                    Text("组队 ›", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = StarUi.TealStrong)
                }
                Text("好友各自领取同一张编队卡后在本机独立飞行，飞行途中互不传数据", fontFamily = Sans, fontSize = 10.sp, lineHeight = 14.sp, color = StarUi.InkSoft, modifier = Modifier.padding(top = 2.dp))
            }
            if (fLine.isNotBlank()) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(StarUi.TealSoft).padding(horizontal = 11.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(fLine, fontFamily = Sans, fontSize = 10.sp, lineHeight = 14.sp, color = StarUi.TealStrong, modifier = Modifier.weight(1f))
                    Text("退出编队", fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = StarUi.CoralStrong,
                        modifier = Modifier.clickable { FormationLan.clearLocalCard(ctx); formationTick++; onBanner("已退出本机的好友编队展示（不影响他人）") }.padding(start = 8.dp))
                }
            }
        }
        AnimatedContent(
            targetState = stage,
            transitionSpec = { (fadeIn(tween(260)) + scaleIn(tween(280), initialScale = 0.985f)) togetherWith fadeOut(tween(160)) },
            label = "starshipStage"
        ) { curStage ->
            when (curStage) {
                "map" -> StageMapView(
                    state = state, mapMode = mapMode, onMapMode = { mapMode = it },
                    selectedDest = dest, onSelectDest = { id ->
                        destId = id
                        ticketNo = ""
                        durationMin = AstroCatalog.destination(id).recommendedMinutesOn(today)
                    },
                    site = site, onSelectSite = { siteId = it },
                    rocketModel = rocketModel, onSelectRocketModel = { id ->
                        rocketId = id
                        starshipPrefs.edit().putString("rocket_model_id", id).apply()
                        seatId = AstroCatalog.defaultSeatForRocket(id).id
                        ticketNo = ""
                        val r = AstroCatalog.rocketModel(id)
                        if (!AstroCatalog.canReachWithBooster(r, booster, dest, today)) {
                            destId = AstroCatalog.furthestReachableDestId(r, booster, today)
                            durationMin = AstroCatalog.destination(destId).recommendedMinutesOn(today)
                            onBanner("已切换 ${r.shortName}：原目的地超出射程，已切到该火箭+助推最远可达航线并匹配时长")
                        }
                    },
                    booster = booster, onSelectBooster = { id ->
                        boosterId = id
                        starshipPrefs.edit().putString("booster_id", id).apply()
                        ticketNo = ""
                        if (!AstroCatalog.canReachWithBooster(rocketModel, AstroCatalog.boosterOption(id), dest, today)) {
                            destId = AstroCatalog.furthestReachableDestId(rocketModel, AstroCatalog.boosterOption(id), today)
                            durationMin = AstroCatalog.destination(destId).recommendedMinutesOn(today)
                            onBanner("切换助推后原目的地超出射程，已自动切到当前组合最远可达航线")
                        }
                    },
                    durationMin = effectiveDurationMin,
                    onDurationChange = { m ->
                        durationMin = if (freeTrialMode) 1 else RocketFlightLogic.enforceMinRecommendedDuration(m, dest.recommendedMinutesOn(today))
                    },
                    unlocked = unlocked, inviteCredits = inviteCredits,
                    onInviteChanged = { inviteCredits = com.zhaoxi.app.rocket.StarshipInviteStore.credits(ctx) },
                    onHint = { msg -> onBanner(msg) },
                    logsOpen = logsOpen, onToggleLogs = { logsOpen = !logsOpen }, logVersion = logVersion,
                    freeTrial = freeTrialMode, onExitFreeTrial = { exitFreeTrialFlow() }, onStartFreeTrial = { startFreeTrialFlow() },
                    onNext = { if (freeTrialMode) stage = "cabin" else showStartRuleDialog = true }
                )
                "dive" -> CloudDiveTransitionView(
                    dest = dest, rocketModel = rideRocketModel,
                    onDone = { stage = "cabin" }
                )
                "cabin" -> StageCabinView(
                    rocketModel = rideRocketModel, seats = seatsForRocket,
                    selectedSeat = seat, onSelectSeat = { id -> seatId = id; ticketNo = "" },
                    rideQuote = rideQuote,
                    booster = booster, userCoins = state.data.focus.coins,
                    customDeposit = customDeposit, onDepositChange = { customDeposit = it; ticketNo = "" },
                    inviteCredits = 0, useInviteTicket = false,
                    onUseInviteTicketChange = { },
                    freeTrial = freeTrialMode,
                    onStartFreeTrial = { startFreeTrialFlow() },
                    onBack = { if (depositPaid > 0 || ticketInviteFreeUsed) clearFlightReservation(refundDeposit = true); stage = "map" },
                    onNext = {
                        ticketNo = AstroCatalog.ticketSerial(dest.id, seat.code, today, System.currentTimeMillis())
                        ticketInlineHint = ""
                        stage = "ticket"
                    }
                )
                "ticket" -> {
                    StageTicketView(
                        dest = dest, seat = seat, site = site, date = today, durationMin = effectiveDurationMin,
                        ticketNo = ticketNo, alias = passengerAlias.ifBlank { state.data.name.take(6).ifBlank { "星际旅客" } },
                        onAliasChange = { passengerAlias = it.take(8) },
                        userCoins = state.data.focus.coins,
                        rocketModel = rideRocketModel, booster = booster, quote = rideQuote,
                        freeTrial = freeTrialMode,
                        onStartFreeTrial = { startFreeTrialFlow() },
                        onBack = { if (depositPaid > 0 || ticketInviteFreeUsed) clearFlightReservation(refundDeposit = true); stage = "cabin" },
                        onHint = { msg -> ticketInlineHint = msg; onBanner(msg) },
                        inlineHint = ticketInlineHint,
                        onIssue = {
                            val q = RocketFlightLogic.quoteRide(
                                seat, rocketModel, state.data.focus.coins, state.data.focus.minutes, inviteCredits,
                                booster = booster, customDeposit = customDeposit.takeIf { it > 0 },
                                useInviteCredit = false, freeTrial = freeTrialMode, durationMin = effectiveDurationMin
                            )
                            when {
                                !q.canIssue -> onBanner(if (state.data.focus.minutes < RocketFlightLogic.UNLOCK_MIN_FOCUS_MINUTES) "正式乘坐需累计专注满 ${RocketFlightLogic.UNLOCK_MIN_FOCUS_MINUTES} 分钟（去专注小镇专注积累）；1 分钟免费体验不收费" else "当前船票暂不可出：请调低抵押金额、换低价座或去专注小镇赚工分")
                                q.mode == RocketFlightLogic.TicketMode.FREE_TRIAL -> {
                                    depositPaid = 0
                                    ticketInviteFreeUsed = false
                                    safetyKeysCsv = ""
                                    stage = "safety"
                                    onBanner("已领取免费体验船票（0 押金，全程不影响正式账户）")
                                }
                                else -> {
                                    val ok = if (q.depositCoins > 0) state.spendTownCoins(q.depositCoins) else true
                                    if (ok) {
                                        depositPaid = q.depositCoins
                                        ticketInviteFreeUsed = false
                                        safetyKeysCsv = ""
                                        stage = "safety"
                                        onBanner("船票出票成功 · 已交抵押 ${q.depositCoins} 工分（抵达退本并赚 ${q.stakeProfitCoins} 抵押回报；失败全扣）")
                                    } else onBanner("工分不足，出票未完成")
                                }
                            }
                        }
                    )
                }
                "safety" -> {
                    val doneSet = remember(safetyKeysCsv) { safetyKeysCsv.split(',').filter { it.isNotBlank() }.toSet() }
                    StageSafetyView(
                        seat = seat, doneKeys = doneSet,
                        onMarkDone = { k ->
                            val cur = safetyKeysCsv.split(',').filter { it.isNotBlank() }.toMutableSet()
                            cur.add(k)
                            safetyKeysCsv = cur.joinToString(",")
                        },
                        onResetDone = { safetyKeysCsv = "" },
                        onBack = { clearFlightReservation(refundDeposit = true); stage = "ticket" },
                        onNext = { env = StarshipEnvMonitor.read(ctx); stage = "preflight" }
                    )
                }
                "preflight" -> StagePreflightView(
                dest = dest, seat = seat, date = today, durationMin = effectiveDurationMin, env = env,
                    depositTextZh = if (freeTrialMode) "0 工分（免费体验）" else "$depositPaid 工分（失败全扣）",
                    onOpenAirplane = { StarshipEnvMonitor.openAirplaneModeSettings(ctx) },
                    onOpenWifi = { StarshipEnvMonitor.openWifiSettings(ctx) },
                    onOpenSystemBt = { ctx.startActivity(Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS)) },
                    onRefresh = { env = StarshipEnvMonitor.read(ctx) },
                    onBack = { stage = "safety" },
                    onIgnite = {
                        // 自检通过后先进入点火喊号程序：喊完口令与 10..1 倒计时才正式起飞计时
                        if (!freeTrialMode && depositPaid <= 0) {
                            stage = "ticket"
                            onBanner("船票押金尚未缴纳或已退还，请先重新出票后再点火")
                        } else if (!RocketFlightLogic.isNetworkViolation(env) && !FocusEngine.running) {
                            env = StarshipEnvMonitor.read(ctx)
                            ignitionSettled = false
                            stage = "ignition"
                            onBanner("点火倒计时已开始：倒计时结束前退出全额退押金、不扣分；正式起飞后才开始计时")
                        }
                    }
                )
                "ignition" -> StageIgnitionCalloutView(
                    dest = dest, rocketModel = rideRocketModel, booster = booster, freeTrial = freeTrialMode,
                    onBack = { cancelIgnitionRefund() },
                    onLiftoff = liftoff@{
                        if (stage != "ignition" || ignitionSettled) return@liftoff
                        ignitionSettled = true
                        env = StarshipEnvMonitor.read(ctx)
                        if (!RocketFlightLogic.isNetworkViolation(env) && !FocusEngine.running) {
                            if (FocusOverlay.canDraw(ctx)) FocusOverlay.attach(ctx)
                            FocusEngine.start(effectiveDurationMin, true, "🚀 星舰航程 · ${dest.nameZh}", "专注航行至 ${dest.nameZh}", silent = freeTrialMode)
                            StarshipFlightGuard.start(ctx, depositPaid, freeTrialMode, dest.id, dest.nameZh, seat.code, effectiveDurationMin, ticketNo, rideRocketModel.shortName, seat.seatClass.labelZh)
                            FocusOverlay.hide()
                            tracker.reset()
                            violationActive = false
                            graceLeftSec = 10
                            stage = "in_flight"
                            onBanner(
                                if (freeTrialMode) "🚀 体验火箭点火离台！1 分钟计时开始（0 押金、不影响正式数据）"
                                else "🚀 喊号完毕、点火升空！保持飞行模式、关闭 WiFi 与移动数据；网络违规 10 秒后将紧急伞降且抵押全扣。"
                            )
                        } else {
                            stage = "preflight"
                            onBanner("自检状态在喊号期间发生变化或已有专注在跑，已安全退回自检页（未起飞）")
                        }
                    }
                )
                "in_flight" -> StageInFlightView(
                    dest = dest, seat = seat, date = today, rocketModel = rideRocketModel, env = env, paused = FocusEngine.paused,
                    remainClock = FocusEngine.clock(), progress = FocusEngine.progress,
                    violationActive = violationActive, graceLeftSec = graceLeftSec,
                    onOpenAirplane = { StarshipEnvMonitor.openAirplaneModeSettings(ctx) },
                    onTogglePause = { if (FocusEngine.paused) FocusEngine.resume() else FocusEngine.pause() },
                    onAbandonManual = { triggerEject("旅客主动终止本次星舰航程并伞降") },
                    ctxHolder = ctx,
                    formationLine = remember(formationTick) { FormationLogic.summaryLine(FormationLan.localCard(ctx)) }
                )
                "ejecting" -> Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Color(0xFF090F20)).padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ParachuteAbortCanvas(progress01 = ejectProgress, reasonText = ejectReason, modifier = Modifier.fillMaxWidth().height(440.dp))
                    Text("紧急中止程序执行中 · 按强制专注放弃规则结算，船票押金不予退还…", fontFamily = Sans, fontSize = 11.sp, color = Color(0xFFFFCCBC), modifier = Modifier.align(Alignment.CenterHorizontally))
                }
                "landing" -> StageLandingDockingView(
                    dest = dest, rocketModel = rideRocketModel,
                    onFinished = { stage = "arrived"; arrivedStampScale = 0f }
                )
                "aborted" -> StageResultCard(
                    title = if (freeTrialMode) "体验火箭已伞降安全着陆" else "返回舱已伞降安全着陆",
                    subtitle = if (freeTrialMode) "免费体验演练中止（正式账户无任何影响）" else "本次航程失败：已交抵押全部扣除，不返还本金与回报",
                    dest = dest, seat = seat,
                    ticketNo = ticketNo, accent = Coral, bgColor = StarUi.CoralSoft,
                    bodyLines = if (freeTrialMode) listOf(
                        "触发原因：$ejectReason",
                        "免费体验不扣工分、不记中断次数、不增加累计专注时长。",
                        "本次记录未写入正式星舰航空日志，正式账户数据保持不变。"
                    ) else listOf(
                        "触发原因：$ejectReason",
                        "本次有效专注时长：${FocusEngine.lastSession?.minutes ?: 0} 分钟（未完成全程，记入中断）。",
                        "抵押与回报处理：本次抵押的 $lastForfeitedStake 工分全部没收消失、一分不退；阶梯抵押回报为 0（未发放）。" + if (ejectReason.contains("后台")) "（触发后台删除作废检测）" else "专注引擎按强制中断规则结算。",
                        "下次可把抵押调低些稳妥尝试，或用更高回报档位挑战长线。"
                    ),
                    actionLabel = if (freeTrialMode) "完成体验 · 返回正式星图" else "返回星图重新规划航线",
                    onAction = {
                        if (freeTrialMode) {
                            starshipPrefs.edit().putBoolean("starship_trial_active", false).apply()
                            freeTrialMode = false
                            durationMin = 25
                        }
                        clearFlightReservation(refundDeposit = false); safetyKeysCsv = ""; ticketNo = ""; stage = "map"
                    }
                )
                else -> {
                    LaunchedEffect(Unit) { ticketInviteFreeUsed = false; clearFlightReservation(refundDeposit = false) }
                    StageResultCard(
                        title = if (freeTrialMode) "1 分钟免费体验圆满完成" else "欢迎抵达 · ${dest.nameZh}",
                        subtitle = if (freeTrialMode) "免费体验航程已完成，正式工分与专注统计未改变" else "本次星舰航程圆满完成，欢迎回到现实世界",
                        dest = dest, seat = seat,
                        ticketNo = ticketNo, accent = Teal, bgColor = StarUi.TealSoft,
                        stampScale = arrivedStampScale,
                        bodyLines = (if (freeTrialMode) listOf(
                            "本次为免费体验航程：0 押金，工分与正式专注统计均未改变。",
                            "体验航线：${dest.nameZh} · $durationMin 分钟。"
                        ) else listOf(
                            "抵达目的地：${dest.nameZh} · 参考距离 ${dest.distanceLabelOn(today)}",
                            "本次专注时长：$durationMin 分钟，专注工分与经验已正常发放。",
                            "船票结算：退回抵押本金 $lastRefundedPrincipal 工分，另获抵押回报 $lastStakeProfitPaid 工分（当前余额 ${state.data.focus.coins}）。",
                            "本次航迹已保存到「星舰航空日志」。"
                        )) + listOfNotNull(FormationLogic.summaryLine(FormationLan.localCard(ctx)).takeIf { it.isNotBlank() }),
                        actionLabel = if (freeTrialMode) "完成体验 · 返回正式星图" else "再规划一次星舰航程",
                        isSuccess = !freeTrialMode,
                        durationMin = durationMin,
                        alias = passengerAlias.ifBlank { state.data.name.take(6).ifBlank { "星际旅客" } },
                        rocketModel = rideRocketModel,
                        boosterShortName = booster.shortName,
                        onAction = {
                            if (freeTrialMode) {
                                starshipPrefs.edit().putBoolean("starship_trial_active", false).apply()
                                freeTrialMode = false
                                durationMin = 25
                                FocusEngine.clearLastSession()
                            }
                            clearFlightReservation(refundDeposit = false); safetyKeysCsv = ""; ticketNo = ""; stage = "map"
                        }
                    )
                }            }
        }

        if (showFormationDialog) {
            FormationDialog(
                dest = dest,
                durationMin = effectiveDurationMin,
                defaultAlias = state.data.name.ifBlank { "星际旅客" },
                onClose = { showFormationDialog = false },
                onJoined = { m ->
                    showFormationDialog = false
                    if (AstroCatalog.destinations.any { it.id == m.destId }) destId = m.destId
                    durationMin = m.durationMin.coerceAtLeast(RocketFlightLogic.MIN_DURATION_MIN)
                    ticketNo = ""
                    safetyKeysCsv = ""
                    formationTick++
                },
                onBanner = onBanner
            )
        }

        if (showStartRuleDialog) {
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { showStartRuleDialog = false },
                containerColor = StarUi.Card, shape = RoundedCornerShape(24.dp),
                title = { Text("开始航行前请确认规则", fontFamily = Display, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = StarUi.Ink) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Text("1. 航行全程需开启飞行模式并关闭 WiFi 与移动数据，期间联网消息将暂时无法接收。", fontFamily = Sans, fontSize = 12.sp, lineHeight = 18.sp, color = StarUi.Ink)
                        Text("2. 强制专注期间不得切去使用其他软件；网络违规超时或后台划掉/删除 App，本次航程立即作废，已交抵押全部消失。", fontFamily = Sans, fontSize = 12.sp, lineHeight = 18.sp, color = StarUi.CoralStrong)
                        Text("3. 星舰挑战最低航行 30 分钟，且设定时长只能多于或等于所选目的地的推荐时长。", fontFamily = Sans, fontSize = 12.sp, lineHeight = 18.sp, color = StarUi.InkSoft)
                    }
                },
                confirmButton = {
                    Box(Modifier.clip(RoundedCornerShape(12.dp)).background(InkSolid).clickable {
                        showStartRuleDialog = false
                        stage = "dive"
                    }.padding(horizontal = 16.dp, vertical = 10.dp)) {
                        Text("我已知晓并同意", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Lime)
                    }
                },
                dismissButton = {
                    Box(Modifier.clip(RoundedCornerShape(12.dp)).background(StarUi.Subtle).clickable { showStartRuleDialog = false }.padding(horizontal = 14.dp, vertical = 10.dp)) {
                        Text("先不开始", fontFamily = Sans, fontSize = 12.sp, color = StarUi.Ink)
                    }
                }
            )
        }
    }
}

// ================================================================ 发射前飞行模式硬自检（保留原自检逻辑）

@Composable
private fun StagePreflightView(
dest: AstroCatalog.Destination, seat: AstroCatalog.CabinSeat, date: LocalDate, durationMin: Int,
env: RocketFlightLogic.NetworkEnv, onOpenAirplane: () -> Unit, onOpenWifi: () -> Unit, onOpenSystemBt: () -> Unit,
onRefresh: () -> Unit, onBack: () -> Unit, onIgnite: () -> Unit,
depositTextZh: String = ""
) {
val violation = RocketFlightLogic.isNetworkViolation(env)
    var showIgniteConfirm by remember { mutableStateOf(false) }

    if (showIgniteConfirm) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showIgniteConfirm = false },
            containerColor = StarUi.Card, shape = RoundedCornerShape(24.dp),
            title = { Text("确认点火发射？", fontFamily = Display, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = StarUi.Ink) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("目的地：${dest.nameZh}", fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = StarUi.Ink)
                    Text("航行时长：$durationMin 分钟（强制专注）｜本次抵押：${depositTextZh.ifBlank { "已交抵押" }}", fontFamily = Sans, fontSize = 11.5.sp, color = StarUi.Ink)
                    Text("10 秒直接报数，倒计时结束正式点火计时并锁定押金；倒计时期间反悔退出全额退押金、不扣工分。全程须保持飞行模式、关 WiFi 与移动数据。", fontFamily = Sans, fontSize = 11.sp, lineHeight = 16.sp, color = StarUi.InkSoft)
                }
            },
            confirmButton = {
                Box(Modifier.clip(RoundedCornerShape(12.dp)).background(InkSolid).clickable {
                    showIgniteConfirm = false
                    onIgnite()
                }.padding(horizontal = 18.dp, vertical = 10.dp)) {
                    Text("确认点火 · 进入喊号", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Lime)
                }
            },
            dismissButton = {
                Box(Modifier.clip(RoundedCornerShape(12.dp)).background(StarUi.Subtle).clickable { showIgniteConfirm = false }.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Text("再检查一下", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = StarUi.Ink)
                }
            }
        )
    }

    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(StarUi.Card).border(1.dp, if (!violation) Teal else StarUi.Line, RoundedCornerShape(24.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("📡 发射前飞行模式硬自检", fontFamily = Display, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = StarUi.Ink, modifier = Modifier.weight(1f))
            Text(if (!violation) "准予发射" else "条件未满足", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (!violation) StarUi.TealStrong else StarUi.CoralStrong)
            }
            Text("保持飞行模式 · 关闭 WiFi 与移动数据（免费体验同样须达标）", fontFamily = Sans, fontSize = 11.sp, color = StarUi.InkSoft)
            GuardRow("1 · 开启飞行模式", env.airplaneModeOn, if (env.airplaneModeOn) "飞行模式已开启" else "飞行模式尚未开启（去系统开启）", "去开启飞行模式", onOpenAirplane)
            GuardRow("2 · 关闭 WiFi", !env.wifiEnabled, if (!env.wifiEnabled) "WiFi 已关闭" else "WiFi 仍处于开启状态", "去关闭 WiFi", onOpenWifi)
            GuardRow("3 · 关闭移动数据", !env.cellularOn, if (!env.cellularOn) "移动数据已关闭" else "检测到移动数据仍开启/可用", "去网络设置关闭", onOpenAirplane)

        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (env.bluetoothOn) StarUi.LimeSoft else StarUi.Surface).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("🔵 蓝牙：${if (env.bluetoothOn) "已开启（不判违规）" else "已关闭（不影响通行）"}", fontFamily = Sans, fontSize = 10.5.sp, color = StarUi.Ink, modifier = Modifier.weight(1f))
            Text("系统蓝牙", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = StarUi.TealStrong, modifier = Modifier.clickable(onClick = onOpenSystemBt).padding(4.dp))
        }

        Text("航段：${dest.nameZh} ｜ 座位 ${seat.code} ｜ $durationMin 分钟", fontFamily = Sans, fontSize = 11.sp, color = StarUi.InkSoft)
        // 未达标原因单独放在按钮上方一行提示，绝不塞进按钮导致文字超框
        Text(
            if (violation) "未达标原因：" + RocketFlightLogic.violationReasons(env).joinToString("、") else "待命就绪：点击右侧按钮确认点火",
            fontFamily = Sans, fontSize = 10.sp, lineHeight = 14.sp, color = if (violation) StarUi.CoralStrong else StarUi.TealStrong
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f).height(60.dp).clip(RoundedCornerShape(14.dp)).background(StarUi.Subtle).clickable(onClick = onBack), contentAlignment = Alignment.Center) {
                Text("返回安检", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = StarUi.Ink, maxLines = 1, textAlign = TextAlign.Center)
            }
            Box(
                Modifier.weight(1.35f).height(60.dp).clip(RoundedCornerShape(14.dp)).background(if (!violation) InkSolid else StarUi.Subtle)
                .clickable {
                    if (!violation) showIgniteConfirm = true
                    else onRefresh()
                },
                contentAlignment = Alignment.Center
            ) {
                // 提前用换行符写死为短两行，保证固定 60.dp 高度内绝不超出按钮
                Text(
                    if (violation) "确认是否点火\n未达标不可点火" else "确认是否点火\n已达标 · 点此确认",
                    fontFamily = Sans, fontSize = 11.5.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold,
                    color = if (violation) StarUi.CoralStrong else Lime, maxLines = 2, softWrap = false, textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun GuardRow(title: String, ok: Boolean, status: String, actionLabel: String, onClick: () -> Unit) {
    val bg by animateColorAsState(if (ok) StarUi.TealSoft else StarUi.CoralSoft, tween(240), label = "guardBg")
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(bg).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.width(22.dp).height(22.dp).clip(CircleShape).background(if (ok) Teal else Coral),
            contentAlignment = Alignment.Center
        ) { Box(Modifier.width(6.dp).height(6.dp).clip(CircleShape).background(Color.White)) }
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = StarUi.Ink)
            Text(status, fontFamily = Sans, fontSize = 10.sp, color = if (ok) StarUi.TealStrong else StarUi.CoralStrong)
        }
        if (!ok) {
            Box(Modifier.clip(RoundedCornerShape(50)).background(InkSolid).clickable(onClick = onClick).padding(horizontal = 11.dp, vertical = 8.dp)) {
                Text(actionLabel, fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Lime)
            }
        }
    }
}

// ================================================================ 航行中视图（数字直变无动画 + 二次确认中止 + 本机编队信息）

@Composable
private fun StageInFlightView(
    dest: AstroCatalog.Destination, seat: AstroCatalog.CabinSeat, date: LocalDate, rocketModel: AstroCatalog.RocketModel,
    env: RocketFlightLogic.NetworkEnv,
    paused: Boolean, remainClock: String, progress: Float, violationActive: Boolean, graceLeftSec: Int,
    onOpenAirplane: () -> Unit, onTogglePause: () -> Unit, onAbandonManual: () -> Unit,
    ctxHolder: Context, formationLine: String = ""
) {
    val ctx = ctxHolder
    var showAbortConfirm by remember { mutableStateOf(false) }

    if (showAbortConfirm) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showAbortConfirm = false },
            containerColor = StarUi.Card, shape = RoundedCornerShape(24.dp),
            title = { Text("确认中止航程并紧急伞降？", fontFamily = Display, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = StarUi.Ink) },
            text = {
                Text(
                    if (freeTrialModeOf(ctx)) "确定要提前结束这次免费体验并触发伞降吗？本次体验将按未完成结算。"
                    else "确定要提前结束本次航程并触发伞降吗？确认后本次抵押工分将全部扣除、不予退还，并按未完成航程记入中断。",
                    fontFamily = Sans, fontSize = 12.sp, lineHeight = 18.sp, color = StarUi.Ink
                )
            },
            confirmButton = {
                Box(Modifier.clip(RoundedCornerShape(12.dp)).background(StarUi.CoralStrong).clickable {
                    showAbortConfirm = false
                    onAbandonManual()
                }.padding(horizontal = 16.dp, vertical = 10.dp)) {
                    Text("确认中止并伞降", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
            },
            dismissButton = {
                Box(Modifier.clip(RoundedCornerShape(12.dp)).background(StarUi.Subtle).clickable { showAbortConfirm = false }.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Text("继续航行（不中止）", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = StarUi.Ink)
                }
            }
        )
    }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (violationActive) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(com.zhaoxi.app.ui.theme.CoralBtn).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("⚠ 网络静默被破坏！${graceLeftSec} 秒后返回舱强制伞降", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Text("当前原因：" + RocketFlightLogic.violationReasons(env).joinToString("、") + "。在倒计时结束前恢复即可继续航行。", fontFamily = Sans, fontSize = 11.sp, color = Color(0xFFFFEBEE))
                Box(Modifier.clip(RoundedCornerShape(50)).background(InkSolid).clickable(onClick = onOpenAirplane).padding(horizontal = 12.dp, vertical = 7.dp)) {
                    Text("立即去开启飞行模式", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Lime)
                }
            }
        }

        var liftSecHud by remember { mutableFloatStateOf(0f) }
        LaunchedEffect(Unit) {
            val t0 = System.currentTimeMillis()
            while (liftSecHud < 15f) {
                kotlinx.coroutines.delay(80L)
                liftSecHud = ((System.currentTimeMillis() - t0) / 1000f).coerceAtLeast(0f)
            }
        }
        val liftoffHudActive = liftSecHud < com.zhaoxi.app.rocket.RocketLiftoffPhysics.ASCENT_BLEND_SEC

        var externalView by rememberSaveable { mutableStateOf(true) }
        Box(Modifier.fillMaxWidth().height(320.dp).clip(RoundedCornerShape(24.dp)).background(Color(0xFF0B1324))) {
            StarshipVoyageCanvas(seat = seat, progress = progress, telemetry = RocketFlightLogic.telemetryAt(progress, dest, date), dest = dest, paused = paused, rocketModel = rocketModel, externalView = externalView, modifier = Modifier.fillMaxWidth().height(320.dp))
            Row(Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.clip(RoundedCornerShape(50)).background(Color(0xB80B1324)).padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (paused) "轨道滑行 " else "航行剩余 ", fontFamily = Sans, fontSize = 12.sp, color = Color(0xFFBAE6FD))
                    Text(remainClock, fontFamily = Display, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"))
                }
                Spacer(Modifier.weight(1f))
                Row(Modifier.clip(RoundedCornerShape(50)).background(Color(0xD90B1324)).padding(2.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    listOf(true to "舱外跟拍", false to "舱内视角").forEach { (isExt, lbl) ->
                        val sel = externalView == isExt
                        Text(lbl, fontFamily = Sans, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = if (sel) Color(0xFF0B1324) else Color(0xFFCBD5E1),
                            modifier = Modifier.clip(RoundedCornerShape(50)).background(if (sel) Lime else Color.Transparent).clickable { externalView = isExt }.padding(horizontal = 8.dp, vertical = 4.dp))
                    }
                }
            }
            Box(Modifier.align(Alignment.TopCenter).padding(top = 48.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xD91E293B)).padding(horizontal = 11.dp, vertical = 6.dp), contentAlignment = Alignment.Center) {
                if (liftoffHudActive) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(com.zhaoxi.app.rocket.RocketLiftoffPhysics.statusLabel(liftSecHud), fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (com.zhaoxi.app.rocket.RocketLiftoffPhysics.isHeldOnPad(liftSecHud)) Color(0xFFFBBF24) else Color(0xFF34D399), maxLines = 1)
                        Text("推力 ${com.zhaoxi.app.rocket.RocketLiftoffPhysics.thrustPercentOfGravity(liftSecHud)}%（自重基准） · 推重比 " + String.format(Locale.US, "%.2f", com.zhaoxi.app.rocket.RocketLiftoffPhysics.thrustToWeight(liftSecHud)), fontFamily = Sans, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"))
                    }
                } else {
                    Text(dispTelNow(progress, dest, date).phase.labelZh, fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF7DD3FC), maxLines = 1)
                }
            }
        }

        // 遥测文字：直接取当前航程进度对应的实时值，文字变化直变不做过渡延迟或缩放弹跳
        val curTel = dispTelNow(progress, dest, date)
        val altText = if (curTel.altitudeKm >= 100) String.format(Locale.US, "%.0f km", curTel.altitudeKm) else String.format(Locale.US, "%.1f km", curTel.altitudeKm)
        val gText = String.format(Locale.US, "%.1f g", curTel.gravityG)
        if (liftoffHudActive) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                TeleMetricBox("离台垂直速度", String.format(Locale.US, "%.1f m/s", com.zhaoxi.app.rocket.RocketLiftoffPhysics.verticalSpeedMs(liftSecHud)), Modifier.weight(1.2f))
                TeleMetricBox("推力/重力比", "推力 ${com.zhaoxi.app.rocket.RocketLiftoffPhysics.thrustPercentOfGravity(liftSecHud)}%", Modifier.weight(1f))
                TeleMetricBox("台架状态", if (com.zhaoxi.app.rocket.RocketLiftoffPhysics.isHeldOnPad(liftSecHud)) "压台锁定" else "释放升空", Modifier.weight(0.9f))
            }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                TeleMetricBox("速度", curTel.speedText, Modifier.weight(1f))
                TeleMetricBox("高度/轨道", altText, Modifier.weight(1f))
                TeleMetricBox("过载", gText, Modifier.weight(0.8f))
            }
        }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(StarUi.Card).padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("航程进度", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = StarUi.Ink)
                Spacer(Modifier.width(4.dp))
                Text("${(((FocusEngine.totalSec - FocusEngine.remainSec).coerceAtLeast(0) * 100) / maxOf(1, FocusEngine.totalSec))}%", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = StarUi.TealStrong, maxLines = 1)
                Spacer(Modifier.weight(1f))
                Text("参考里程 ${AstroCatalog.formatDistanceKm(curTel.remainingKm)}", fontFamily = Sans, fontSize = 10.sp, color = StarUi.TealStrong, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Box(Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(50)).background(StarUi.Subtle)) {
                Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).height(7.dp).clip(RoundedCornerShape(50)).background(Teal))
            }
            Text(if (dest.kind == AstroCatalog.DestKind.SPACE_STATION) "近地轨道距离按真实轨道高度呈现；速度峰值 7.8 km/s 为第一宇宙速度。" else "行星与恒星距离为真实天文数值，航程进度按专注时长等比例推进。", fontFamily = Sans, fontSize = 9.5.sp, lineHeight = 13.sp, color = StarUi.InkFaint)
            if (formationLine.isNotBlank()) {
                Text(formationLine, fontFamily = Sans, fontSize = 10.sp, lineHeight = 14.sp, color = StarUi.TealStrong)
            }
        }

        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(StarUi.Card).padding(11.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(curTel.phase.labelZh, fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = StarUi.Ink)
            Text(phaseExplain(curTel.phase, dest), fontFamily = Sans, fontSize = 11.sp, lineHeight = 16.sp, color = StarUi.InkSoft)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Box(Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(12.dp)).background(StarUi.Subtle).clickable(onClick = onTogglePause), contentAlignment = Alignment.Center) {
                    Text(if (paused) "继续计时（守卫仍开）" else "暂停计时", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = StarUi.Ink)
                }
                Box(Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(12.dp)).background(StarUi.CoralSoft).clickable { showAbortConfirm = true }, contentAlignment = Alignment.Center) {
                    Text("中止航程并伞降", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = StarUi.CoralStrong)
                }
            }
        }
    }
}

private fun dispTelNow(progress: Float, dest: AstroCatalog.Destination, date: LocalDate) =
    RocketFlightLogic.telemetryAt(progress.coerceIn(0f, 1f), dest, date)

private fun freeTrialModeOf(ctx: Context): Boolean =
    ctx.getSharedPreferences("zhaoxi_starship_ui", Context.MODE_PRIVATE).getBoolean("starship_trial_active", false)

private fun phaseExplain(phase: RocketFlightLogic.FlightPhase, dest: AstroCatalog.Destination): String = when (phase) {
    RocketFlightLogic.FlightPhase.LIFTOFF -> "运载火箭从发射台垂直点火离台，发动机推力平滑爬升超过重力加速上升，尾部燃气形成马赫环。此刻请把手机放在桌面专注学习。"
    RocketFlightLogic.FlightPhase.MAX_Q -> "火箭进入跨声速区间，气动压力达到全程最大（Max-Q 最大动压点），随后气动阻力随空气稀薄而下降。"
    RocketFlightLogic.FlightPhase.BOOSTER_SEP -> "助推器燃料耗尽后平稳分离，随后两侧整流罩打开分离，载荷舱继续加速飞行。"
    RocketFlightLogic.FlightPhase.ORBIT_INSERT -> "主发动机持续工作达到入轨速度（近地轨道约 7.8 km/s 第一宇宙速度），进入环绕地球的轨道滑行状态。"
    RocketFlightLogic.FlightPhase.CRUISE -> "飞船进入平稳巡航段：微重力环境下速度表显示等效巡航尺度，窗外星野缓移，距离按你的专注进度平滑推进。"
    RocketFlightLogic.FlightPhase.APPROACH -> "接近目标引力圈开始制动减速，对准交会目标。" + (if (dest.kind == AstroCatalog.DestKind.SPACE_STATION) "与空间站交会最后阶段速度差仅约 0.2 m/s。" else "")
    RocketFlightLogic.FlightPhase.DOCKING -> "对接机构/着陆缓冲机构接触锁定阶段，坚持最后几秒不要看手机，马上抵达！"
}

@Composable
private fun TeleMetricBox(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier.clip(RoundedCornerShape(12.dp)).background(StarUi.Card).padding(8.dp)) {
        Text(label, fontFamily = Sans, fontSize = 9.5.sp, color = StarUi.InkFaint)
        Text(value, fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = StarUi.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis, style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"))
    }
}

@Composable
private fun StageResultCard(
    title: String, subtitle: String, dest: AstroCatalog.Destination, seat: AstroCatalog.CabinSeat,
    ticketNo: String, accent: Color, bgColor: Color, bodyLines: List<String>, actionLabel: String, onAction: () -> Unit,
    stampScale: Float = 1f, isSuccess: Boolean = false, durationMin: Int = 30, alias: String = "",
    rocketModel: AstroCatalog.RocketModel = AstroCatalog.rocketModels.first(),
    boosterShortName: String = "单芯直推"
) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(StarUi.Card).border(1.5.dp, accent, RoundedCornerShape(24.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.fillMaxWidth().height(110.dp).clip(RoundedCornerShape(16.dp)).background(Brush.linearGradient(listOf(Color(0xFF0F172A), Color(0xFF1E293B)))), contentAlignment = Alignment.Center) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StarshipBodyIcon(dest, Modifier.height(66.dp).width(66.dp))
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(title, fontFamily = Display, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Text(dest.distanceLabelOn(LocalDate.now()), fontFamily = Sans, fontSize = 10.5.sp, color = Lime)
                }
            }
        }
        Text(subtitle, fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = StarUi.Ink)
        bodyLines.forEach { Text("· $it", fontFamily = Sans, fontSize = 11.5.sp, lineHeight = 17.sp, color = StarUi.InkSoft) }

        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(bgColor).padding(14.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("星舰航程票存根 · $ticketNo", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = StarUi.Ink)
                Text("座位 ${seat.code}（${seat.seatClass.labelZh}）｜ 视角 ${seat.viewKind.name}", fontFamily = Sans, fontSize = 10.5.sp, color = StarUi.InkSoft)
            }
            Box(
                Modifier.align(Alignment.CenterEnd).clip(CircleShape).border(2.dp, accent, CircleShape).padding(horizontal = 12.dp, vertical = 8.dp)
                    .graphicsLayer {
                        val s = stampScale.coerceAtLeast(0.1f)
                        scaleX = s; scaleY = s
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(if (accent == Teal) "已抵达" else "已中止", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (accent == Teal) StarUi.TealStrong else StarUi.CoralStrong)
            }
        }
        if (isSuccess) {
            StarshipNewsPaperCard(
                dest = dest, rocketModel = rocketModel, boosterShortName = boosterShortName,
                seat = seat, durationMin = durationMin, alias = alias, ticketNo = ticketNo, date = LocalDate.now()
            )
        }
        Box(Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(14.dp)).background(InkSolid).clickable(onClick = onAction), contentAlignment = Alignment.Center) {
            Text(actionLabel, fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Lime)
        }
    }
}