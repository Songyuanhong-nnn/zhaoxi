package com.zhaoxi.app.ui.screens

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhaoxi.app.data.astro.AstroCatalog
import com.zhaoxi.app.focus.FocusEngine
import com.zhaoxi.app.focus.FocusOverlay
import com.zhaoxi.app.rocket.BluetoothCabinBridge
import com.zhaoxi.app.rocket.RocketFlightLogic
import com.zhaoxi.app.rocket.StarshipEnvMonitor
import com.zhaoxi.app.rocket.StarshipLogStore
import com.zhaoxi.app.state.ZhaoxiState
import com.zhaoxi.app.ui.components.Text
import com.zhaoxi.app.ui.theme.Amber
import com.zhaoxi.app.ui.theme.AmberSoft
import com.zhaoxi.app.ui.theme.CardWhite
import com.zhaoxi.app.ui.theme.Coral
import com.zhaoxi.app.ui.theme.CoralSoft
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
import com.zhaoxi.app.ui.theme.TealSoft
import java.time.LocalDate
import java.util.Locale

/**
 * 原创「星舰航程 · 强制专注」完整面板：
 * 星图选目的地（银河/太阳系今日/近地轨道）→ 选舱位 → 领船票付押金 → 系好安全带 → 飞行模式+关WiFi+关流量硬自检 →
 * 点火进入强制专注（飞行中实时网络巡检，超 10 秒违规触发返回舱伞降中止；App 内蓝牙 RFCOMM 舱内通信可用）→ 抵达退还押金并记航海日志。
 */
@Composable
fun StarshipFocusPanel(
    state: ZhaoxiState,
    onBanner: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val ctx = LocalContext.current
    val today = LocalDate.now()
    var stage by rememberSaveable { mutableStateOf("map") }
    var mapMode by rememberSaveable { mutableIntStateOf(2) } // 默认近地轨道图，一眼看地球与空间站，也易切银河全景
    var destId by rememberSaveable { mutableStateOf("tianhe") }
    var seatId by rememberSaveable { mutableStateOf("command") }
    var siteId by rememberSaveable { mutableStateOf("wenchang") }
    var durationMin by rememberSaveable { mutableIntStateOf(25) }
    var ticketNo by rememberSaveable { mutableStateOf("") }
    var passengerAlias by rememberSaveable { mutableStateOf("") }
    var depositPaid by rememberSaveable { mutableIntStateOf(0) }
    var safetyKeysCsv by rememberSaveable { mutableStateOf("") }
    var logVersion by remember { mutableIntStateOf(0) }
    var logsOpen by remember { mutableStateOf(false) }

    val dest = remember(destId) { AstroCatalog.destination(destId) }
    val seat = remember(seatId) { AstroCatalog.cabinSeats.firstOrNull { it.id == seatId } ?: AstroCatalog.cabinSeats.first() }
    val site = remember(siteId) { AstroCatalog.launchSites.firstOrNull { it.id == siteId } ?: AstroCatalog.launchSites.first() }

    var env by remember { mutableStateOf(StarshipEnvMonitor.read(ctx)) }
    var trackerKey by remember { mutableIntStateOf(0) }
    val tracker = remember(trackerKey) { RocketFlightLogic.ViolationTracker() }
    var graceLeftSec by remember { mutableIntStateOf(10) }
    var violationActive by remember { mutableStateOf(false) }
    var ejectReason by rememberSaveable { mutableStateOf("") }
    var ejectProgress by remember { mutableFloatStateOf(0f) }
    var arrivedStampScale by remember { mutableFloatStateOf(0f) }

    // 实时监听飞行模式/WiFi 系统广播（切网瞬间刷新按钮可用状态）
    DisposableEffect(Unit) {
        val unregister = StarshipEnvMonitor.registerStateReceiver(ctx) { env = StarshipEnvMonitor.read(ctx) }
        onDispose { unregister() }
    }

    // 若进程内已有进行中的星舰强制专注（如切去别的 Tab 再回来），恢复到航行中视图并继续守卫
    LaunchedEffect(Unit) {
        if (FocusEngine.running && FocusEngine.taskTitle.startsWith("🚀 星舰")) {
            FocusOverlay.hide()
            if (stage in listOf("map", "cabin", "ticket", "safety", "preflight")) {
                stage = "in_flight"
            }
        }
    }

    fun writeLog(result: String, actualMin: Int) {
        StarshipLogStore.add(
            ctx,
            RocketFlightLogic.VoyageLog(
                ticketNo.ifBlank { "ZXS-LOCAL" }, dest.id, dest.nameZh, seat.code, actualMin, durationMin,
                today.toString(), result, dest.distanceLabelOn(today)
            )
        )
        logVersion++
    }

    fun clearFlightReservation(refundDeposit: Boolean) {
        if (refundDeposit && depositPaid > 0) state.refundFocusCoins(depositPaid)
        depositPaid = 0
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
        if (FocusEngine.running) FocusEngine.abandon()
        FocusOverlay.hide()
        // 押金不退（clearFlightReservation(refundDeposit=false)），按放弃规则由 MainActivity 结算扣工分
        depositPaid = 0
        writeLog("EJECTED", actualMin)
        BluetoothCabinBridge.closeAll()
    }

    // 飞行前自检页兜底周期轮询：部分 ROM 开关网络不发送标准广播，1 秒轮询确保界面状态实时跟随系统
    LaunchedEffect(stage) {
        if (stage == "preflight") {
            while (stage == "preflight") {
                env = StarshipEnvMonitor.read(ctx)
                kotlinx.coroutines.delay(1000L)
            }
        }
    }

    // 航行中每秒守卫：网络状态巡检 + 10 秒宽限超时伞降 + 正常结束/外部中止检测
    LaunchedEffect(stage) {
        if (stage == "in_flight") {
            BluetoothCabinBridge.startListening(ctx)
            while (stage == "in_flight") {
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
                        // 正常完成或提前完成：退还船票押金、记日志
                        val refunded = depositPaid
                        clearFlightReservation(refundDeposit = true)
                        writeLog("COMPLETED", ls?.minutes ?: durationMin)
                        stage = "arrived"
                        arrivedStampScale = 0f
                        BluetoothCabinBridge.closeAll()
                        onBanner("🚀 已安全抵达 ${dest.nameZh}！专注工分已发放" + (if (refunded == 0) "（助学金票无押金）" else "，押金 $refunded 工分已退回"))
                        break
                    }
                }
                kotlinx.coroutines.delay(650L)
            }
        }
    }

    // 伞降 4 秒动画推进
    LaunchedEffect(stage) {
        if (stage == "ejecting") {
            val t0 = System.currentTimeMillis()
            while (stage == "ejecting") {
                val p = (System.currentTimeMillis() - t0) / 4200f
                ejectProgress = p.coerceIn(0f, 1f)
                if (p >= 1f) {
                    stage = "aborted"
                    break
                }
                kotlinx.coroutines.delay(45L)
            }
        }
    }

    // 抵达船票盖章弹簧落章动画
    LaunchedEffect(stage) {
        if (stage == "arrived") {
            arrivedStampScale = 2.2f
            kotlinx.coroutines.delay(180)
            arrivedStampScale = 1f
        }
    }

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AnimatedContent(
            targetState = stage,
            transitionSpec = { (fadeIn(tween(240)) + scaleIn(tween(260), initialScale = 0.985f)) togetherWith fadeOut(tween(150)) },
            label = "starshipStage"
        ) { curStage ->
            when (curStage) {
                "map" -> StageMapView(
                    state = state, mapMode = mapMode, onMapMode = { mapMode = it },
                    selectedDest = dest, onSelectDest = { id -> destId = id; durationMin = AstroCatalog.destination(id).defaultMinutes },
                    site = site, onSelectSite = { siteId = it },
                    durationMin = durationMin, onDurationChange = { durationMin = it.coerceIn(dest.minMinutes, 180) },
                    logsOpen = logsOpen, onToggleLogs = { logsOpen = !logsOpen }, logVersion = logVersion,
                    onNext = { stage = "cabin" }
                )
                "cabin" -> StageCabinView(
                    selectedSeat = seat, onSelectSeat = { seatId = it },
                    onBack = { stage = "map" },
                    onNext = {
                        if (ticketNo.isBlank()) ticketNo = AstroCatalog.ticketSerial(dest.id, seat.code, today, System.currentTimeMillis())
                        stage = "ticket"
                    }
                )
                "ticket" -> StageTicketView(
                    dest = dest, seat = seat, site = site, date = today, durationMin = durationMin,
                    ticketNo = ticketNo, alias = passengerAlias.ifBlank { state.data.name.take(6).ifBlank { "星际旅客" } },
                    onAliasChange = { passengerAlias = it.take(8) },
                    userCoins = state.data.focus.coins,
                    onBack = { stage = "cabin" },
                    onIssue = {
                        val quote = RocketFlightLogic.quoteTicket(dest, state.data.focus.coins)
                        val ok = if (quote.depositCoins > 0) state.spendTownCoins(quote.depositCoins) else true
                        if (ok) {
                            depositPaid = quote.depositCoins
                            stage = "safety"
                            onBanner(if (quote.scholarship) "已领取助学金船票（0 工分押金）" else "船票出票成功 · 已扣 ${quote.depositCoins} 工分押金（抵达退还）")
                        } else onBanner("工分不足，出票未完成")
                    }
                )
                "safety" -> {
                    val doneSet = remember(safetyKeysCsv) { safetyKeysCsv.split(',').filter { it.isNotBlank() }.toSet() }
                    StageSafetyView(
                        seat = seat, doneKeys = doneSet,
                        onToggle = { k ->
                            val next = if (k in doneSet) doneSet - k else doneSet + k
                            safetyKeysCsv = next.joinToString(",")
                        },
                        onBack = { clearFlightReservation(refundDeposit = true); stage = "ticket" },
                        onNext = { env = StarshipEnvMonitor.read(ctx); stage = "preflight" }
                    )
                }
                "preflight" -> StagePreflightView(
                    dest = dest, seat = seat, date = today, durationMin = durationMin, env = env,
                    onOpenAirplane = { StarshipEnvMonitor.openAirplaneModeSettings(ctx) },
                    onOpenWifi = { StarshipEnvMonitor.openWifiSettings(ctx) },
                    onOpenSystemBt = { ctx.startActivity(Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS)) },
                    onRefresh = { env = StarshipEnvMonitor.read(ctx) },
                    onBack = { stage = "safety" },
                    onIgnite = {
                        if (!RocketFlightLogic.isNetworkViolation(env) && !FocusEngine.running) {
                            // 与标准强制专注一致：在 App 内只 attach 遮罩，退到后台由 MainActivity ON_STOP 启动白名单监控（避免 App 内误盖自己）
                            if (FocusOverlay.canDraw(ctx)) FocusOverlay.attach(ctx)
                            FocusEngine.start(durationMin, true, "🚀 星舰航程 · ${dest.nameZh}", "专注航行至 ${dest.nameZh}")
                            FocusOverlay.hide()
                            tracker.reset()
                            violationActive = false
                            graceLeftSec = 10
                            stage = "in_flight"
                            onBanner("🚀 点火升空！保持飞行模式、关闭 WiFi 与移动数据；如需联网娱乐，10 秒后将紧急伞降。")
                        }
                    }
                )
                "in_flight" -> StageInFlightView(
                    dest = dest, seat = seat, date = today, env = env, paused = FocusEngine.paused,
                    remainClock = FocusEngine.clock(), progress = FocusEngine.progress,
                    violationActive = violationActive, graceLeftSec = graceLeftSec,
                    onOpenAirplane = { StarshipEnvMonitor.openAirplaneModeSettings(ctx) },
                    onTogglePause = { if (FocusEngine.paused) FocusEngine.resume() else FocusEngine.pause() },
                    onAbandonManual = { triggerEject("旅客主动终止本次星舰航程") },
                    myName = state.data.name.ifBlank { "星际旅客" },
                    ctxHolder = ctx
                )
                "ejecting" -> Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Color(0xFF090F20)).padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ParachuteAbortCanvas(progress01 = ejectProgress, reasonText = ejectReason, modifier = Modifier.fillMaxWidth().height(430.dp))
                    Text("紧急中止程序执行中 · 按强制专注放弃规则结算，船票押金不予退还…", fontFamily = Sans, fontSize = 11.sp, color = Color(0xFFFFCCBC), modifier = Modifier.align(Alignment.CenterHorizontally))
                }
                "aborted" -> StageResultCard(
                    title = "返回舱已伞降安全着陆", subtitle = "本次航程因未保持网络静默被强制终止", dest = dest, seat = seat,
                    ticketNo = ticketNo, accent = Coral, bgColor = CoralSoft,
                    bodyLines = listOf(
                        "触发原因：$ejectReason",
                        "本次有效专注时长：${FocusEngine.lastSession?.minutes ?: 0} 分钟（未完成全程，已记入中断次数）。",
                        "工分处理：船票押金 $depositPaid 工分不予退还；专注引擎已按强制模式中断规则结算（扣除工分与次数以顶部工分数为准）。",
                        "航海日志已记录本次失败航程，可重新规划星图航线再次出发。"
                    ),
                    actionLabel = "返回星图重新规划航线",
                    onAction = { clearFlightReservation(refundDeposit = false); safetyKeysCsv = ""; ticketNo = ""; stage = "map" }
                )
                else -> {
                    // arrived
                    LaunchedEffect(Unit) { clearFlightReservation(refundDeposit = false) }
                    StageResultCard(
                        title = "欢迎抵达 · ${dest.nameZh}", subtitle = "本次星舰航程圆满完成，欢迎回到现实世界", dest = dest, seat = seat,
                        ticketNo = ticketNo, accent = Teal, bgColor = TealSoft,
                        stampScale = arrivedStampScale,
                        bodyLines = listOf(
                            "完成航段：${dest.nameZh} · 真实距离参考 ${dest.distanceLabelOn(today)}",
                            "本次专注时长：$durationMin 分钟，专注工分与经验已按强制专注规则正常发放。",
                            "船票处理：已完成抵达盖章，押金自动全额退还至工分账户（当前工分 ${state.data.focus.coins}）。",
                            "航海日志已收录本次航迹，累计完成航程可在星图页「星舰航海日志」查看。"
                        ),
                        actionLabel = "再规划一次星舰航程",
                        onAction = { clearFlightReservation(refundDeposit = false); safetyKeysCsv = ""; ticketNo = ""; stage = "map" }
                    )
                }
            }
        }
    }
}

// ================================================================ 阶段子视图

@Composable
private fun StageMapView(
    state: ZhaoxiState, mapMode: Int, onMapMode: (Int) -> Unit,
    selectedDest: AstroCatalog.Destination, onSelectDest: (String) -> Unit,
    site: AstroCatalog.LaunchSite, onSelectSite: (String) -> Unit,
    durationMin: Int, onDurationChange: (Int) -> Unit,
    logsOpen: Boolean, onToggleLogs: () -> Unit, logVersion: Int,
    onNext: () -> Unit
) {
    val ctx = LocalContext.current
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(24.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("🚀 星舰航程 · 强制深空专注", fontFamily = Display, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink)
                Text("星图真实天文坐标 · 需门票与安全带 · 飞行模式硬守卫", fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft)
            }
            Text("工分 ${state.data.focus.coins}", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Teal)
        }
        // 星图切换（带动画）
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(PaperDeep).padding(3.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            listOf(0 to "🌌 银河系图", 1 to "🪐 今日行星", 2 to "🛰 近地轨道").forEach { (m, label) ->
                val on = mapMode == m
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(11.dp)).background(if (on) InkSolid else Color.Transparent).clickable { onMapMode(m) }.padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) { Text(label, fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (on) Lime else InkSoft, maxLines = 1) }
            }
        }
        StarshipSkyMap(mapMode = mapMode, selectedDest = selectedDest, onSelectDest = onSelectDest, modifier = Modifier.fillMaxWidth().height(275.dp))
        Text("提示：星图上带轨道的行星或卫星图标可以直接点选；下方列表可查看完整参数与门票。", fontFamily = Sans, fontSize = 10.sp, color = InkFaint)

        // 发射场选择
        Text("发射母港（真实发射场经纬度）", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            AstroCatalog.launchSites.forEach { s ->
                val on = s.id == site.id
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (on) TealSoft else Paper).clickable { onSelectSite(s.id) }.padding(vertical = 7.dp, horizontal = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(s.nameZh.take(2), fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (on) Teal else Ink)
                    Text(String.format(Locale.US, "%.1f°N", s.latDeg), fontFamily = Sans, fontSize = 9.sp, color = InkFaint)
                }
            }
        }

        // 专注时长
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("计划航行专注时长", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
            Text("推荐 ${selectedDest.minMinutes}–180 分钟", fontFamily = Sans, fontSize = 10.sp, color = InkFaint)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf(selectedDest.defaultMinutes, 35, 45, 60, 90).distinct().filter { it >= selectedDest.minMinutes }.take(5).forEach { m ->
                val on = durationMin == m
                Box(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(if (on) InkSolid else PaperDeep).clickable { onDurationChange(m) }.padding(vertical = 7.dp), contentAlignment = Alignment.Center) {
                    Text("${m}分", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (on) Lime else Ink)
                }
            }
            Box(Modifier.clip(RoundedCornerShape(10.dp)).background(PaperDeep).clickable { onDurationChange(durationMin - 5) }.padding(horizontal = 10.dp, vertical = 7.dp)) { Text("-5", fontSize = 11.sp, color = Ink, fontWeight = FontWeight.Bold) }
            Box(Modifier.clip(RoundedCornerShape(10.dp)).background(PaperDeep).clickable { onDurationChange(durationMin + 5) }.padding(horizontal = 10.dp, vertical = 7.dp)) { Text("+5", fontSize = 11.sp, color = Ink, fontWeight = FontWeight.Bold) }
        }

        Box(Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(14.dp)).background(InkSolid).clickable(onClick = onNext), contentAlignment = Alignment.Center) {
            Text("选定目的地 · 去挑选舱位 →", fontFamily = Sans, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Lime)
        }



        // 目的地列表（选中详情置顶显示 + 列表选）
        Text("选择目的地（星球 / 空间站 / 恒星系）", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink)
        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
            AstroCatalog.destinations.forEach { d ->
                val on = d.id == selectedDest.id
                val bg by animateColorAsState(if (on) TealSoft else Paper, tween(220), label = "destBg")
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(bg).border(if (on) 1.5.dp else 1.dp, if (on) Teal else Line, RoundedCornerShape(14.dp)).clickable { onSelectDest(d.id) }.padding(horizontal = 10.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.size(32.dp).clip(CircleShape).background(Color(d.colorArgb).copy(alpha = 0.22f)), contentAlignment = Alignment.Center) {
                        Text(when (d.kind) { AstroCatalog.DestKind.SPACE_STATION -> "🛰"; AstroCatalog.DestKind.MOON -> "🌙"; AstroCatalog.DestKind.PLANET -> "🪐"; AstroCatalog.DestKind.STAR_SYSTEM -> "✨"; AstroCatalog.DestKind.GALACTIC_CORE -> "🌌" }, fontSize = 15.sp)
                    }
                    Spacer(Modifier.width(9.dp))
                    Column(Modifier.weight(1f)) {
                        Text(d.nameZh, fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("今日距离 " + d.distanceLabelOn(LocalDate.now()) + " · 押金 ${d.ticketDeposit} 工分", fontFamily = Sans, fontSize = 10.sp, color = InkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text("${d.defaultMinutes}分", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Teal)
                }
            }
        }

        // 选中目的地详细卡（真实参数、来源 URL 可溯源）
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Paper).padding(11.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("已选：${selectedDest.nameZh} ｜ ${selectedDest.orbitalHeightOrPeriodZh}", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Ink)
            Text(selectedDest.descriptionZh, fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, color = InkSoft)
            Text("数据来源：${selectedDest.sourceUrl}", fontFamily = Sans, fontSize = 9.sp, color = Teal)
            Text("航线说明：距离为真实天文参数；航行过程按你的专注时长做时间尺度映射（不宣称几十分钟实飞数光年）。", fontFamily = Sans, fontSize = 9.5.sp, lineHeight = 13.sp, color = InkFaint)
        }

        // 航海日志折叠
        Row(Modifier.fillMaxWidth().clickable(onClick = onToggleLogs).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("📔 星舰航海日志", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
            Text(if (logsOpen) "收起 ∧" else "展开 ∨", fontFamily = Sans, fontSize = 11.sp, color = Teal)
        }
        if (logsOpen) {
            val logs = remember(logVersion) { StarshipLogStore.load(ctx) }
            if (logs.isEmpty()) Text("还没有航行记录，完成一次星舰航程就会盖下第一枚抵达印章。", fontFamily = Sans, fontSize = 11.sp, color = InkSoft)
            else logs.take(12).forEach { l ->
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${l.destName} · 舱位 ${l.seatCode} · ${l.minutes} 分钟", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Ink)
                        Text("${l.dateIso} · ${l.ticketNo}", fontFamily = Sans, fontSize = 9.5.sp, color = InkFaint)
                    }
                    Text(if (l.result == "COMPLETED") "已抵达" else "已伞降", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = if (l.result == "COMPLETED") Teal else Coral)
                }
            }
        }
    }
}

@Composable
private fun StageCabinView(selectedSeat: AstroCatalog.CabinSeat, onSelectSeat: (String) -> Unit, onBack: () -> Unit, onNext: () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(24.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("💺 选择你的星舰舱位（视角真实不同）", fontFamily = Display, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Ink)
        Text("不同舱位在航行中看到的窗外视角、仪表台或推进尾焰不同，请选适合你专注习惯的座位。", fontFamily = Sans, fontSize = 11.sp, color = InkSoft)
        AstroCatalog.cabinSeats.forEach { s ->
            val on = s.id == selectedSeat.id
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (on) TealSoft else Paper).border(if (on) 1.6.dp else 1.dp, if (on) Teal else Line, RoundedCornerShape(16.dp)).clickable { onSelectSeat(s.id) }.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(42.dp).clip(RoundedCornerShape(10.dp)).background(if (on) Teal else PaperDeep), contentAlignment = Alignment.Center) {
                        Text(s.code, fontFamily = Display, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (on) Color.White else Ink)
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(s.nameZh, fontFamily = Sans, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
                    Text(if (on) "已选 ✓" else "选此座", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Teal)
                }
                Text(s.descZh, fontFamily = Sans, fontSize = 11.sp, color = InkSoft)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(14.dp)).background(PaperDeep).clickable(onClick = onBack), contentAlignment = Alignment.Center) { Text("← 换目的地", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = InkSoft) }
            Box(Modifier.weight(2f).height(46.dp).clip(RoundedCornerShape(14.dp)).background(InkSolid).clickable(onClick = onNext), contentAlignment = Alignment.Center) { Text("确认舱位 · 去领船票 →", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Lime) }
        }
    }
}

@Composable
private fun StageTicketView(
    dest: AstroCatalog.Destination, seat: AstroCatalog.CabinSeat, site: AstroCatalog.LaunchSite, date: LocalDate, durationMin: Int,
    ticketNo: String, alias: String, onAliasChange: (String) -> Unit, userCoins: Int, onBack: () -> Unit, onIssue: () -> Unit
) {
    val quote = RocketFlightLogic.quoteTicket(dest, userCoins)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 自绘星舰船票
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Brush.linearGradient(listOf(Color(0xFF131C38), Color(0xFF1E2D55)))).padding(18.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("星舰航程票 · STARSHIP PASSAGE", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Lime)
                    Spacer(Modifier.weight(1f))
                    Text("票号 " + ticketNo, fontFamily = Sans, fontSize = 9.5.sp, color = Color(0xFFB0BEC5))
                }
                Spacer(Modifier.height(2.dp))
                Text(dest.nameZh, fontFamily = Display, fontSize = 21.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${site.nameZh}（${String.format(Locale.US, "%.2f°N, %.2f°E", site.latDeg, site.lonDeg)}）出发", fontFamily = Sans, fontSize = 11.sp, color = Color(0xFF90CAF9))
                Spacer(Modifier.height(4.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    TicketCell("乘客代号", alias, Modifier.weight(1f))
                    TicketCell("舱位 / 座位", seat.code + " · " + seat.nameZh.take(4), Modifier.weight(1f))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    TicketCell("今日真实距离", dest.distanceLabelOn(date), Modifier.weight(1.3f))
                    TicketCell("航行专注时长", "${durationMin} 分钟（强制）", Modifier.weight(1f))
                }
                Spacer(Modifier.height(4.dp))
                // 自绘几何票面条码纹（装饰性，不含个人信息）
                Row(Modifier.fillMaxWidth().height(30.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                    val seed = ticketNo.hashCode()
                    repeat(46) { i ->
                        val w = if (((seed shr (i % 24)) and 1) == 1) 3.dp else 1.5.dp
                        Box(Modifier.width(w).height(if (i % 5 == 0) 26.dp else 20.dp).background(Color(0xCCFFFFFF)))
                    }
                }
                Text("乘客代号仅显示在本机，不上传云端 · 押金完成退还/违规伞降不退", fontFamily = Sans, fontSize = 9.5.sp, color = Color(0xFFB0BEC5))
            }
        }
        OutlinedTextField(
            value = alias, onValueChange = onAliasChange, singleLine = true, modifier = Modifier.fillMaxWidth(),
            label = { Text("乘客代号（最多 8 字，本机显示）", fontSize = 11.sp) },
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Teal, unfocusedBorderColor = Line, focusedContainerColor = CardWhite, unfocusedContainerColor = CardWhite)
        )
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (quote.scholarship) LimeSoft else TealSoft).padding(11.dp)) {
            Text(quote.explainZh, fontFamily = Sans, fontSize = 11.sp, lineHeight = 16.sp, color = Ink)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(14.dp)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(14.dp)).clickable(onClick = onBack), contentAlignment = Alignment.Center) { Text("← 重选舱位", fontFamily = Sans, fontSize = 12.sp, color = Ink) }
            Box(Modifier.weight(2f).height(46.dp).clip(RoundedCornerShape(14.dp)).background(InkSolid).clickable(onClick = onIssue), contentAlignment = Alignment.Center) { Text("领取船票 · 进入安检 →", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Lime) }
        }
    }
}

@Composable
private fun TicketCell(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(label, fontFamily = Sans, fontSize = 9.5.sp, color = Color(0xFF90A4AE))
        Text(value, fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun StageSafetyView(
    seat: AstroCatalog.CabinSeat, doneKeys: Set<String>, onToggle: (String) -> Unit,
    onBack: () -> Unit, onNext: () -> Unit
) {
    val ctx = LocalContext.current
    val allOk = RocketFlightLogic.safetyReady(doneKeys)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(24.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("🦺 登舱安全确认（系好安全带）", fontFamily = Display, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Ink)
        Text("发射前请逐项确认真实动作已完成；全部确认后才能进入飞行模式自检台。", fontFamily = Sans, fontSize = 11.sp, color = InkSoft)
        // 安全带扣合示意图
        Canvas(Modifier.fillMaxWidth().height(58.dp).clip(RoundedCornerShape(14.dp)).background(Paper)) {
            drawRoundRect(Color(0xFF334155), topLeft = Offset(size.width * 0.5f - 26f, 8f), size = androidx.compose.ui.geometry.Size(52f, size.height - 16f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(10f))
            val beltCol = if (doneKeys.contains("belt")) Color(0xFF10B981) else Color(0xFF94A3B8)
            drawLine(beltCol, Offset(size.width * 0.5f - 30f, 8f), Offset(size.width * 0.5f + 30f, size.height - 10f), strokeWidth = 8f)
            drawCircle(if (allOk) Color(0xFF10B981) else Color(0xFF94A3B8), 9f, Offset(size.width * 0.5f, size.height * 0.55f))
        }
        RocketFlightLogic.safetyItems.forEach { (k, label) ->
            val on = k in doneKeys
            val bg by animateColorAsState(if (on) TealSoft else PaperDeep, tween(200), label = "safetyBg")
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(bg).border(1.dp, if (on) Teal else Color.Transparent, RoundedCornerShape(14.dp)).clickable {
                    onToggle(k); com.zhaoxi.app.audio.Sfx.play(ctx, "click")
                }.padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(26.dp).clip(CircleShape).background(if (on) Teal else Color(0xFFCBD5E1)), contentAlignment = Alignment.Center) {
                    Text(if (on) "✓" else "", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
                Spacer(Modifier.width(10.dp))
                Text(label, fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = Ink, modifier = Modifier.weight(1f))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(14.dp)).background(PaperDeep).clickable(onClick = onBack), contentAlignment = Alignment.Center) { Text("← 退票回票页", fontFamily = Sans, fontSize = 11.5.sp, color = InkSoft) }
            Box(Modifier.weight(2f).height(46.dp).clip(RoundedCornerShape(14.dp)).background(if (allOk) InkSolid else PaperDeep).clickable(enabled = allOk, onClick = onNext), contentAlignment = Alignment.Center) {
                Text(if (allOk) "安全检查通过 · 飞行模式自检 →" else "请先完成全部 ${RocketFlightLogic.safetyItems.size} 项检查", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (allOk) Lime else InkFaint)
            }
        }
    }
}

@Composable
private fun StagePreflightView(
    dest: AstroCatalog.Destination, seat: AstroCatalog.CabinSeat, date: LocalDate, durationMin: Int,
    env: RocketFlightLogic.NetworkEnv, onOpenAirplane: () -> Unit, onOpenWifi: () -> Unit, onOpenSystemBt: () -> Unit,
    onRefresh: () -> Unit, onBack: () -> Unit, onIgnite: () -> Unit
) {
    val violation = RocketFlightLogic.isNetworkViolation(env)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(CardWhite).border(1.dp, if (!violation) Teal else Line, RoundedCornerShape(24.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("📡 发射前飞行模式硬自检", fontFamily = Display, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
            Text(if (!violation) "准予发射" else "条件未满足", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (!violation) Teal else Coral)
        }
        Text("星舰强制规则：必须开启飞行模式、关闭 WiFi、关闭移动数据。App 无权替你直接改系统开关，请点下方按钮去系统面板操作，状态会自动实时同步。", fontFamily = Sans, fontSize = 11.sp, lineHeight = 16.sp, color = InkSoft)

        GuardRow("1 · 开启飞行模式", env.airplaneModeOn, if (env.airplaneModeOn) "飞行模式已开启" else "飞行模式尚未开启（去系统开启）", "去开启飞行模式", onOpenAirplane)
        GuardRow("2 · 关闭 WiFi", !env.wifiEnabled, if (!env.wifiEnabled) "WiFi 已关闭" else "WiFi 仍处于开启状态", "去关闭 WiFi", onOpenWifi)
        GuardRow("3 · 关闭移动数据", !env.cellularOn, if (!env.cellularOn) "移动数据已关闭" else "检测到移动数据仍开启/可用", "去网络设置关闭", onOpenAirplane)

        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (env.bluetoothOn) LimeSoft else Paper).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("🎧 蓝牙状态：${if (env.bluetoothOn) "已开启（可用于舱内蓝牙直连通信）" else "已关闭（航行中也可在 App 内开启，不影响通行）"}", fontFamily = Sans, fontSize = 10.5.sp, color = Ink, modifier = Modifier.weight(1f))
            Text("系统蓝牙", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Teal, modifier = Modifier.clickable(onClick = onOpenSystemBt).padding(4.dp))
        }

        Text("航段：${dest.nameZh} ｜ 舱位 ${seat.code} ｜ $durationMin 分钟 ｜ ${dest.distanceLabelOn(date)}", fontFamily = Sans, fontSize = 11.sp, color = InkSoft)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(14.dp)).background(PaperDeep).clickable(onClick = onBack), contentAlignment = Alignment.Center) { Text("← 返回安检", fontFamily = Sans, fontSize = 12.sp, color = Ink) }
            Box(Modifier.weight(2.2f).height(48.dp).clip(RoundedCornerShape(14.dp)).background(if (!violation) InkSolid else PaperDeep).clickable(enabled = !violation, onClick = onIgnite), contentAlignment = Alignment.Center) {
                Text(if (violation) "未达标不可点火：" + RocketFlightLogic.violationReasons(env).joinToString("、") else "🚀 点火发射 · 开始强制专注", fontFamily = Sans, fontSize = if (violation) 10.5.sp else 13.sp, fontWeight = FontWeight.Bold, color = if (violation) Coral else Lime, maxLines = 2)
            }
        }
    }
}

@Composable
private fun GuardRow(title: String, ok: Boolean, status: String, actionLabel: String, onClick: () -> Unit) {
    val bg by animateColorAsState(if (ok) TealSoft else CoralSoft, tween(240), label = "guardBg")
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(bg).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(if (ok) "✓" else "✕", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = if (ok) Teal else Coral, modifier = Modifier.width(24.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Ink)
            Text(status, fontFamily = Sans, fontSize = 10.sp, color = if (ok) Teal else Coral)
        }
        if (!ok) {
            Box(Modifier.clip(RoundedCornerShape(50)).background(InkSolid).clickable(onClick = onClick).padding(horizontal = 11.dp, vertical = 8.dp)) {
                Text(actionLabel, fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Lime)
            }
        }
    }
}

@Composable
private fun StageInFlightView(
    dest: AstroCatalog.Destination, seat: AstroCatalog.CabinSeat, date: LocalDate, env: RocketFlightLogic.NetworkEnv,
    paused: Boolean, remainClock: String, progress: Float, violationActive: Boolean, graceLeftSec: Int,
    onOpenAirplane: () -> Unit, onTogglePause: () -> Unit, onAbandonManual: () -> Unit, myName: String,
    ctxHolder: android.content.Context
) {
    val ctx = ctxHolder
    var subTab by remember { mutableIntStateOf(0) } // 0 航行视图 1 蓝牙舱内通信
    var btTick by remember { mutableIntStateOf(0) }
    var draft by remember { mutableStateOf("") }

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { btTick++ }
    val btEnableLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { btTick++ }

    val tel = remember(progress, dest.id, paused) { RocketFlightLogic.telemetryAt(progress, dest, date) }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // 违规警报横幅（动画闪烁背景）
        if (violationActive) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Coral).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("⚠ 网络静默被破坏！${graceLeftSec} 秒后返回舱强制伞降", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Text("当前原因：" + RocketFlightLogic.violationReasons(env).joinToString("、") + "。在倒计时结束前恢复即可继续航行。", fontFamily = Sans, fontSize = 11.sp, color = Color(0xFFFFEBEE))
                Box(Modifier.clip(RoundedCornerShape(50)).background(InkSolid).clickable(onClick = onOpenAirplane).padding(horizontal = 12.dp, vertical = 7.dp)) {
                    Text("立即去开启飞行模式", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Lime)
                }
            }
        }

        // 主航行舞台（随进度实时绘制）
        Box(Modifier.fillMaxWidth().height(320.dp).clip(RoundedCornerShape(24.dp)).background(Color(0xFF0B1324))) {
            StarshipVoyageCanvas(seat = seat, progress = progress, telemetry = tel, dest = dest, paused = paused, modifier = Modifier.fillMaxWidth().height(320.dp))
            // 顶部计时药丸与阶段名
            Row(Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.clip(RoundedCornerShape(50)).background(Color(0xB80B1324)).padding(horizontal = 12.dp, vertical = 6.dp)) {
                    Text("🚀 ${if (paused) "轨道滑行暂停" else "强制航行中"} · $remainClock", fontFamily = Display, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
                Spacer(Modifier.weight(1f))
                Box(Modifier.clip(RoundedCornerShape(50)).background(Color(0xB81E293B)).padding(horizontal = 9.dp, vertical = 5.dp)) {
                    Text(seat.code, fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Lime)
                }
            }
            Box(Modifier.align(Alignment.TopCenter).padding(top = 44.dp).clip(RoundedCornerShape(50)).background(Color(0xC41E293B)).padding(horizontal = 10.dp, vertical = 4.dp), contentAlignment = Alignment.Center) {
                Text(tel.phase.labelZh, fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF7DD3FC), maxLines = 1)
            }
        }

        // 遥测四格
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            TeleBox("速度", tel.speedText, Modifier.weight(1f))
            TeleBox("高度/轨道", if (tel.altitudeKm >= 100) String.format(Locale.US, "%.0f km", tel.altitudeKm) else String.format(Locale.US, "%.1f km", tel.altitudeKm), Modifier.weight(1f))
            TeleBox("过载", String.format(Locale.US, "%.2f g", tel.gravityG), Modifier.weight(0.8f))
        }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(CardWhite).padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("航程进度 ${(progress * 100).toInt()}%", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
                Text("剩余参考距离 " + AstroCatalog.formatDistanceKm(tel.remainingKm), fontFamily = Sans, fontSize = 10.sp, color = Teal)
            }
            Box(Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(50)).background(PaperDeep)) {
                Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).height(7.dp).clip(RoundedCornerShape(50)).background(Teal))
            }
            Text(if (dest.kind == AstroCatalog.DestKind.SPACE_STATION) "近地轨道距离按真实轨道高度呈现；速度峰值 7.8 km/s 为第一宇宙速度。" else "行星/恒星距离为真实天文数值，航行速度按专注时长做时间尺度映射（模拟星舰时间流速）。", fontFamily = Sans, fontSize = 9.5.sp, lineHeight = 13.sp, color = InkFaint)
        }

        // 切换 航行说明 / 舱内蓝牙通信
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(PaperDeep).padding(3.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf(0 to "🛰 航程态势与说明", 1 to "📻 舱内蓝牙通信").forEach { (k, label) ->
                val on = subTab == k
                Box(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(if (on) InkSolid else Color.Transparent).clickable { subTab = k }.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                    Text(label, fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (on) Lime else Ink)
                }
            }
        }

        if (subTab == 0) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(CardWhite).padding(11.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(tel.phase.labelZh, fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                Text(phaseExplain(tel.phase, dest), fontFamily = Sans, fontSize = 11.sp, lineHeight = 16.sp, color = InkSoft)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Box(Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(12.dp)).background(PaperDeep).clickable(onClick = onTogglePause), contentAlignment = Alignment.Center) {
                        Text(if (paused) "继续计时（网络守卫仍开启）" else "暂停计时", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Ink)
                    }
                    Box(Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(12.dp)).background(CoralSoft).clickable(onClick = onAbandonManual), contentAlignment = Alignment.Center) {
                        Text("主动中止航程", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Coral)
                    }
                }
            }
        } else {
            // 蓝牙舱内通信（在 App 内操作，不触发离开拦截）
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(16.dp)).padding(11.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text("📻 舱内蓝牙直连简报室（无需 WiFi / 流量）", fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                Text(BluetoothCabinBridge.statusText, fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 14.sp, color = Teal)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(TealSoft).clickable {
                        permLauncher.launch(arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN))
                        BluetoothCabinBridge.startListening(ctx)
                    }.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                        Text("开启蓝牙/监听授权", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Teal)
                    }
                    Box(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(LimeSoft).clickable {
                        runCatching { btEnableLauncher.launch(StarshipEnvMonitor.bluetoothEnableIntent()) }
                    }.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                        Text("打开蓝牙开关", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                    }
                }
                val peers = remember(btTick, BluetoothCabinBridge.connectedName) { BluetoothCabinBridge.pairedDevices(ctx) }
                Text("已配对蓝牙设备（点击直接连舱内信道；对方也需开监听）：", fontFamily = Sans, fontSize = 10.sp, color = InkSoft)
                if (peers.isEmpty()) Text("暂未读到已配对设备（先在手机系统蓝牙里配对过同伴手机/耳机；模拟器无蓝牙射频仅展示空列表）。", fontFamily = Sans, fontSize = 10.sp, color = InkFaint)
                else peers.take(6).forEach { d ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Paper).clickable { BluetoothCabinBridge.connect(ctx, d.address) }.padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(d.name, fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = Ink, modifier = Modifier.weight(1f))
                        Text("蓝牙直连 ›", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Teal)
                    }
                }
                Column(Modifier.fillMaxWidth().heightIn(max = 130.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    BluetoothCabinBridge.messages.takeLast(6).forEach { m ->
                        Text((if (m.isMine) "我：" else "${m.from}：") + m.text, fontFamily = Sans, fontSize = 11.sp, color = if (m.isMine) Teal else Ink)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf("一起加油！", "坚持到最后！", "状态很好！").forEach { s ->
                        Box(Modifier.weight(1f).clip(RoundedCornerShape(50)).background(TealSoft).clickable { BluetoothCabinBridge.send(s, myName) }.padding(vertical = 7.dp), contentAlignment = Alignment.Center) {
                            Text(s, fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Teal)
                        }
                    }
                }
            }
        }
    }
}

private fun phaseExplain(phase: RocketFlightLogic.FlightPhase, dest: AstroCatalog.Destination): String = when (phase) {
    RocketFlightLogic.FlightPhase.LIFTOFF -> "运载火箭从发射台垂直点火离台，发动机推力超过重力加速上升，尾部超音速燃气形成菱形马赫环。此刻请把手机放在桌面专注学习。"
    RocketFlightLogic.FlightPhase.MAX_Q -> "火箭进入跨声速区间，气动压力达到全程最大（Max-Q，最大动压点），随后气动阻力随空气稀薄而下降。"
    RocketFlightLogic.FlightPhase.BOOSTER_SEP -> "助推器燃料耗尽按程序分离抛离，随后抛掉保护载荷的整流罩，火箭减轻结构质量继续加速。"
    RocketFlightLogic.FlightPhase.ORBIT_INSERT -> "主发动机持续工作达到入轨速度（近地轨道约 7.8 km/s 第一宇宙速度），进入环绕地球的轨道滑行状态。"
    RocketFlightLogic.FlightPhase.CRUISE -> "飞船进入平稳巡航段：微重力环境下速度表显示等效巡航尺度，窗外星野缓移，距离按你的专注进度推进。"
    RocketFlightLogic.FlightPhase.APPROACH -> "接近目标引力圈开始制动减速：速度降至米每秒量级，对准交会目标。" + (if (dest.kind == AstroCatalog.DestKind.SPACE_STATION) "与空间站交会最后阶段速度差仅约 0.2 m/s。" else "")
    RocketFlightLogic.FlightPhase.DOCKING -> "对接机构/着陆缓冲机构接触锁定阶段，坚持最后几秒不要看手机，马上抵达！"
}

@Composable
private fun TeleBox(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier.clip(RoundedCornerShape(12.dp)).background(CardWhite).padding(8.dp)) {
        Text(label, fontFamily = Sans, fontSize = 9.5.sp, color = InkFaint)
        Text(value, fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun StageResultCard(
    title: String, subtitle: String, dest: AstroCatalog.Destination, seat: AstroCatalog.CabinSeat,
    ticketNo: String, accent: Color, bgColor: Color, bodyLines: List<String>, actionLabel: String, onAction: () -> Unit,
    stampScale: Float = 1f
) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(CardWhite).border(1.5.dp, accent, RoundedCornerShape(24.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.fillMaxWidth().height(110.dp).clip(RoundedCornerShape(16.dp)).background(Brush.linearGradient(listOf(Color(0xFF0F172A), Color(0xFF1E293B)))), contentAlignment = Alignment.Center) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (dest.kind == AstroCatalog.DestKind.SPACE_STATION) "🛰" else if (dest.kind == AstroCatalog.DestKind.MOON) "🌙" else "🪐", fontSize = 42.sp)
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(title, fontFamily = Display, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Text(dest.distanceLabelOn(LocalDate.now()), fontFamily = Sans, fontSize = 10.5.sp, color = Lime)
                }
            }
        }
        Text(subtitle, fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Ink)
        bodyLines.forEach { Text("· $it", fontFamily = Sans, fontSize = 11.5.sp, lineHeight = 17.sp, color = InkSoft) }

        // 带印章的船票回执
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(bgColor).padding(14.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("星舰航程票存根 · $ticketNo", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Ink)
                Text("座位 ${seat.code} ｜ 舱位视角 ${seat.viewKind.name}", fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft)
            }
            Box(
                Modifier.align(Alignment.CenterEnd).clip(RoundedCornerShape(50)).border(2.dp, accent, CircleShape).padding(horizontal = 12.dp, vertical = 8.dp)
                    .graphicsLayer {
                        val s = stampScale.coerceAtLeast(0.1f)
                        scaleX = s; scaleY = s
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(if (accent == Teal) "已抵达" else "已中止", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = accent)
            }
        }
        Box(Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(14.dp)).background(InkSolid).clickable(onClick = onAction), contentAlignment = Alignment.Center) {
            Text(actionLabel, fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Lime)
        }
    }
}
