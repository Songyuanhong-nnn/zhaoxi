package com.zhaoxi.app.ui.screens
import com.zhaoxi.app.ui.components.AnimatedAppDialog

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.drawable.Drawable
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import com.zhaoxi.app.ui.components.Text
import com.zhaoxi.app.ui.components.tourAnchor
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.zhaoxi.app.data.TaskType
import com.zhaoxi.app.data.NewsStore
import com.zhaoxi.app.data.ReadingStore
import com.zhaoxi.app.data.Workshop
import com.zhaoxi.app.focus.FocusEngine
import com.zhaoxi.app.focus.FocusOverlay
import com.zhaoxi.app.state.ZhaoxiState
import com.zhaoxi.app.town.TownAgents
import com.zhaoxi.app.town.TownMemoryStore
import com.zhaoxi.app.ui.AppLang
import com.zhaoxi.app.ui.components.PressBox
import com.zhaoxi.app.ui.theme.*
import com.zhaoxi.app.world.WorldRoom
import com.zhaoxi.app.world.WorldService
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.sqrt
import com.zhaoxi.app.ui.components.sectionTransition

private data class AppEntry(val pkg: String, val label: String, val icon: ImageBitmap?)

private fun loadLaunchableApps(context: Context): List<AppEntry> = runCatching {
    val pm = context.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    @Suppress("DEPRECATION")
    pm.queryIntentActivities(intent, 0)
        .map { ri ->
            val pkg = ri.activityInfo.packageName
            val label = runCatching { ri.loadLabel(pm).toString() }.getOrDefault(pkg)
            val icon = runCatching { ri.loadIcon(pm).toImageBitmap() }.getOrNull()
            AppEntry(pkg, label, icon)
        }
        .filter { it.pkg != context.packageName }
        .distinctBy { it.pkg }
        .sortedBy { it.label.lowercase() }
}.getOrDefault(emptyList())

private fun Drawable.toImageBitmap(): ImageBitmap {
    val size = 96
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val c = AndroidCanvas(bmp)
    setBounds(0, 0, size, size)
    draw(c)
    return bmp.asImageBitmap()
}

private fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

/**
 * 专注板块（原「节奏」）：像素小镇 · 作坊经营。
 *
 * 玩法：
 *  - 小镇与 5 个室内场景（木工坊 / 陶窑 / 织造坊 / 巧工阁 / 星象台）可自由走动；
 *  - 小窗点地面走路、点互动点自动走过去互动；右上角放大后横屏，左下摇杆 + 右下互动；
 *  - 开工前要走到木工坊门口 → 进作坊 → 到刨床前互动，再确认「准备开工」并 3 秒预备；
 *  - 专注开始后仍可在小镇里逛、和邻居小猫互动，计时由 [FocusEngine] 持有、不会停；
 *  - 器物 / 今日订单 / 作坊规矩合并在「作坊手册」一个折叠区里分子页查看；「一起专注」单独一块。
 */
@Composable
fun RhythmScreen(
    state: ZhaoxiState,
    onBanner: (String) -> Unit,
    modifier: Modifier = Modifier,
    onOpenCloud: () -> Unit = {},
    onOpenNews: () -> Unit = {},
    onOpenWord: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val focus = state.data.focus
    val running = FocusEngine.running
    val focusUiPrefs = remember { context.getSharedPreferences("zhaoxi_focus_ui", Context.MODE_PRIVATE) }
    var focusMode by rememberSaveable { mutableStateOf((focusUiPrefs.getString("mode_v2", "town") ?: "town").let { if (it == "resonance") "town" else it }) }
    LaunchedEffect(Unit) {
        if (com.zhaoxi.app.rocket.StarshipTrialEntry.isPending(context)) {
            focusMode = "rocket"
            focusUiPrefs.edit().putString("mode_v2", "rocket").apply()
        }
    }
    val paused = FocusEngine.paused
    val remain = FocusEngine.remainSec
    val enforcedPref = focus.enforced
    val game = remember { TownGameState() }
    val agentsPrefs = remember { context.getSharedPreferences("zhaoxi_town_agents", Context.MODE_PRIVATE) }
    val agents = remember {
        TownAgents(object : TownMemoryStore {
            override fun load(): String? = agentsPrefs.getString("state", null)
            override fun save(data: String) { agentsPrefs.edit().putString("state", data).apply() }
        }).also { it.setPlayerName("小朝") }
    }
    var chatAgent by remember { mutableStateOf<String?>(null) }
    var fishing by remember { mutableStateOf(false) }
    var fishingHabitat by remember { mutableStateOf(com.zhaoxi.app.town.FishingGame.POND) }
    var townVersion by remember { mutableIntStateOf(0) }
    var townLifeMode by remember { mutableStateOf<String?>(null) }
    val townLifeCtx = androidx.compose.ui.platform.LocalContext.current
    // v2.6：拾取 / 拿取材料当场生效，其余菜单打开生活面板
    val handleTownLife: (String) -> Unit = { mode ->
        when {
            mode.startsWith("pick_") -> {
                val key = mode.removePrefix("pick_")
                val itemId = if (key == "flower") "flower" else "mushroom"
                val left = com.zhaoxi.app.town.TownLife.pickCooldownLeft(townLifeCtx, key)
                if (left > 0) onBanner(AppLang.t("这里刚捡过，约 ${((left + 59999) / 60000)} 分钟后再来", "Just picked here — come back in about ${((left + 59999) / 60000)} min"))
                else {
                    com.zhaoxi.app.town.TownLife.markPicked(townLifeCtx, key)
                    agents.addItem(itemId, 1); townVersion++
                    val nm = com.zhaoxi.app.town.itemOf(itemId)
                    onBanner(AppLang.t("捡到了${nm.zh}，放进背包了（背包 ${agents.bagList().sumOf { it.second }} 件）", "Picked up ${nm.en} — ${agents.bagList().sumOf { it.second }} item(s) in bag"))
                }
            }
            mode.startsWith("take_") -> {
                val itemId = mode.removePrefix("take_")
                agents.addItem(itemId, 1); townVersion++
                val nm = com.zhaoxi.app.town.itemOf(itemId)
                onBanner(AppLang.t("拿了${nm.zh}放进背包（${nm.zh} +1）", "Took a ${nm.en}. +1"))
            }
            else -> townLifeMode = mode
        }
    }
    var townOpen by rememberSaveable { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { agents.saveIfDirty() } }
    // 专注完成 → 计入今日委托「专注满 25 分钟」的进度
    val focusResult = FocusEngine.result
    LaunchedEffect(focusResult) {
        val r = focusResult ?: return@LaunchedEffect
        if (!r.abandoned && !r.silent) { agents.observeFocus(r.minutes, System.currentTimeMillis()); state.addPetExp(r.minutes) }
    }

    var duration by rememberSaveable { mutableIntStateOf(25) }
    var showTaskPicker by remember { mutableStateOf(false) }
    var showCustomDuration by remember { mutableStateOf(false) }
    var customText by remember { mutableStateOf("") }
    var showAbandon by remember { mutableStateOf(false) }
    var overlayOk by remember { mutableStateOf(FocusOverlay.canDraw(context)) }
    var manualOpen by rememberSaveable { mutableStateOf(false) }
    var manualTab by rememberSaveable { mutableIntStateOf(0) }
    var roomOpen by rememberSaveable { mutableStateOf(false) }
    var peers by remember { mutableStateOf<List<com.zhaoxi.app.world.WorldPeer>>(emptyList()) }
    var onlineMode by rememberSaveable { mutableStateOf("off") } // off / cloud / lan_host / lan_join
    var onlineRoom by rememberSaveable { mutableStateOf("LOBBY") }
    var onlineLanUrl by rememberSaveable { mutableStateOf("") }
    var lanSyncError by remember { mutableStateOf("") }
    var onlineHubOpen by remember { mutableStateOf(false) }
    var groupHubOpen by remember { mutableStateOf(false) }
    var tripInlineOpen by remember { mutableStateOf(false) }
    val worldDeviceKey = remember { WorldService.playerKey(context) }
    LaunchedEffect(onlineMode, onlineRoom, onlineLanUrl) {
        var wasHosting = WorldService.isHosting()
        var emptyStreak = 0
        var failStreak = 0
        while (true) {
            val hostingNow = WorldService.isHosting()
            if (hostingNow && !wasHosting && onlineMode != "lan_host") {
                onlineMode = "lan_host"; onlineRoom = "LAN"
            }
            wasHosting = hostingNow
            val effMode = if (hostingNow && onlineMode != "lan_join") "lan_host" else onlineMode
            if (effMode == "off") {
                if (peers.isNotEmpty()) peers = emptyList()
                lanSyncError = ""
                delay(1500); continue
            }
            val focusing = FocusEngine.running && !FocusEngine.paused
            val nm = state.data.name.ifBlank { "同学" }
            val sc = game.scene.name
            val snapPx = game.px; val snapPy = game.py; val snapFacing = game.facing; val snapMoving = game.moving; val snapEmote = game.emote
            val worldJsonRaw = state.data.worldJson
            val ownedSnap = focus.owned.toList()
            val levelSnap = state.data.focus.level; val minutesSnap = state.data.focus.minutes
            var beatFailed = false
            var failMsg = ""
            val next: List<com.zhaoxi.app.world.WorldPeer> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                when (effMode) {
                    "cloud" -> if (com.zhaoxi.app.sync.CloudAuth.hasSession(context))
                        runCatching { com.zhaoxi.app.sync.CloudAuth.townBeat(context, onlineRoom, worldDeviceKey, nm, snapPx, snapPy, snapFacing, snapMoving, snapEmote, "#2F8F83", focusing) }
                            .getOrElse { beatFailed = true; failMsg = it.message ?: "云端网络波动"; peers }
                    else { beatFailed = true; failMsg = "云端房间需登录朝夕账号"; peers }
                    "lan_host" -> runCatching {
                        val wObj = com.zhaoxi.app.world.WorldState.fromJson(worldJsonRaw) ?: com.zhaoxi.app.world.WorldState.blank()
                        WorldService.seedLocalWorld(wObj)
                        val farmPlots = runCatching { com.zhaoxi.app.data.TownFarmStore(context).state.plots }.getOrDefault(emptyList())
                        val farmArr = org.json.JSONArray()
                        farmPlots.sortedBy { it.index }.forEach { fp ->
                            farmArr.put(org.json.JSONObject().apply {
                                put("i", fp.index); put("c", fp.cropId); put("g", fp.growth.toDouble()); put("w", fp.watered)
                            })
                        }
                        val hs = org.json.JSONObject().apply {
                            put("scene", sc)
                            put("sceneZh", game.scene.zh)
                            put("skin", wObj.town.skin)
                            put("x", snapPx.toDouble()); put("y", snapPy.toDouble())
                            put("hostId", worldDeviceKey)
                            put("owned", org.json.JSONArray(ownedSnap))
                            put("farm", farmArr)
                            put("focus", org.json.JSONObject().apply {
                                put("running", FocusEngine.running); put("paused", FocusEngine.paused)
                                put("remainSec", FocusEngine.remainSec); put("totalSec", FocusEngine.totalSec)
                                put("taskTitle", FocusEngine.taskTitle); put("enforced", FocusEngine.enforced)
                            })
                        }
                        WorldService.publishHostScene(hs)
                        WorldService.localAvatarBeat(context, worldDeviceKey, nm, snapPx, snapPy, snapFacing, snapMoving, snapEmote, "#2F8F83", focusing, levelSnap, minutesSnap, sc)
                    }.getOrElse { beatFailed = true; failMsg = it.message ?: "本机广播失败"; peers }
                    "lan_join" -> if (onlineLanUrl.isNotBlank())
                        WorldService.avatarBeat(onlineLanUrl, worldDeviceKey, nm, snapPx, snapPy, snapFacing, snapMoving, snapEmote, "#2F8F83", focusing, levelSnap, minutesSnap, scene = sc)
                            .getOrElse { e -> beatFailed = true; failMsg = e.message ?: "连接服主超时"; peers }
                    else { beatFailed = true; failMsg = "未填写服主地址"; peers }
                    else -> emptyList()
                }
            }
            if (beatFailed) {
                failStreak++
                // 偶发掉包保留上一次已知玩家位置，连续失败（约 2.5 秒）才清空，防止网络抖动全员闪现消失
                if (failStreak < 6 && peers.isNotEmpty()) {
                    lanSyncError = "同步抖动（自动重连中）：$failMsg"
                } else {
                    lanSyncError = failMsg
                    if (failStreak >= 6) peers = emptyList()
                }
            } else {
                failStreak = 0
                lanSyncError = if (effMode == "lan_join" && onlineLanUrl.isNotBlank()) "" else ""
                // 非空变空需连续 2 次确认（防单次异常空包把人闪没）
                if (next.isEmpty() && peers.isNotEmpty()) {
                    emptyStreak++
                    if (emptyStreak >= 2) peers = emptyList()
                } else {
                    emptyStreak = 0
                    if (next != peers) peers = next
                }
            }
            // 局域网心跳对齐网页端 500ms 并略快（420ms），云端 900ms 避免 RPC 限频，帧级 lerp 负责把间隔补成 60fps 平滑运动
            delay(if (effMode == "cloud") 900L else 420L)
        }
    }
    var wlOpen by remember { mutableStateOf(false) }
    var wlQuery by remember { mutableStateOf("") }
    var usageOk by remember { mutableStateOf(FocusOverlay.hasUsageAccess(context)) }
    var allApps by remember { mutableStateOf<List<AppEntry>>(emptyList()) }
    var showStartConfirm by remember { mutableStateOf(false) }
    var showArcade by remember { mutableStateOf(false) }
    var noiseOpen by remember { mutableStateOf(false) }
    var noisePlaying by remember { mutableStateOf(com.zhaoxi.app.focus.WhiteNoise.playingNow) }
    LaunchedEffect(noiseOpen) { noisePlaying = com.zhaoxi.app.focus.WhiteNoise.playingNow }
    var countdown by remember { mutableIntStateOf(0) }

    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                overlayOk = FocusOverlay.canDraw(context)
                usageOk = FocusOverlay.hasUsageAccess(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }
    LaunchedEffect(enforcedPref, overlayOk) {
        if (enforcedPref && overlayOk) FocusOverlay.attach(context)
    }
    LaunchedEffect(wlOpen) {
        if (wlOpen && allApps.isEmpty()) allApps = loadLaunchableApps(context)
    }
    // 3-2-1 预备：结束后才真正开始倒计时
    LaunchedEffect(countdown) {
        if (countdown > 0) {
            delay(1000)
            if (countdown > 1) {
                countdown -= 1
            } else {
                countdown = 0
                if (!FocusEngine.running) {
                    if (enforcedPref) {
                        if (!overlayOk) goOverlaySettings(context, onBanner)
                        else FocusOverlay.attach(context)
                    }
                    FocusEngine.start(duration, enforcedPref, FocusEngine.taskTitle.ifBlank { AppLang.t("自由专注", "Free focus") })
                    agents.observeStartFocus(System.currentTimeMillis())
                    onBanner(
                        if (enforcedPref) AppLang.t("强制专注开始 · 离开会被全屏拦回；可以继续在小镇里逛", "Enforced focus started — leaving brings you back; feel free to explore the town")
                        else AppLang.t("专注开始 · 小家伙在刨床前开工了，计时不会停", "Focus started — the little one is working at the bench; the timer keeps running")
                    )
                }
            }
        }
    }

    // v2.21.1：「从今天的作业/任务里选一件」严格只选今天未完成的任务（进程/会议/考试不入池），已完成绑定自动清除
    val todayForPick = remember(state.data.tasks) { java.time.LocalDate.now() }
    val candidates = remember(state.data.tasks, todayForPick) {
        com.zhaoxi.app.focus.FocusTaskPicker.candidates(state.data.tasks, todayForPick)
    }
    LaunchedEffect(state.data.tasks, todayForPick) {
        if (!FocusEngine.running && FocusEngine.taskTitle.isNotBlank() &&
            !com.zhaoxi.app.focus.FocusTaskPicker.isBoundTaskStillOpen(FocusEngine.taskTitle, state.data.tasks, todayForPick)
        ) {
            FocusEngine.taskTitle = ""
        }
    }

    fun requestStart() {
        if (running) return
        if (duration !in 5..300) return
        showStartConfirm = true
    }

    fun startFocusNow(anchorText: String = "") {
        if (FocusEngine.running) return
        val mins = duration.coerceIn(1, 300)
        if (enforcedPref) {
            if (!overlayOk) { goOverlaySettings(context, onBanner); return }
            FocusOverlay.attach(context)
        }
        FocusEngine.start(mins, enforcedPref, FocusEngine.taskTitle.ifBlank { AppLang.t("自由专注", "Free focus") }, anchorText)
        agents.observeStartFocus(System.currentTimeMillis())
        onBanner(
            if (enforcedPref) AppLang.t("专注已开始 · 强制模式离开会被全屏拦回", "Focus started · enforced mode")
            else AppLang.t("专注已开始 · 计时会在后台持续走", "Focus started")
        )
    }

    fun mainStartAction() {
        // v2.14：主线专注一键直接开工，不再强制先走到木工坊门口→进门→走到刨床
        startFocusNow()
    }

    fun buyCoffee() {
        if (state.spendTownCoins(6)) {
            agents.addItem("coffee_cup", 1)
            game.say(AppLang.t("你买了一杯外带咖啡，捧在手里暖暖的。（外带咖啡 +1）", "You buy a takeaway coffee — warm in your hands. (Takeaway coffee +1)"))
            townVersion++
        } else {
            game.say(AppLang.t("工分不够，先去专注赚一点吧（一杯 6 工分）。", "Not enough coins — earn a few by focusing (6 coins a cup)."))
        }
    }

    fun buyMeal() {
        if (state.spendTownCoins(4)) {
            state.addPetExp(10)
            game.say(AppLang.t("你打了一份食堂套餐，和小朝分着吃。（套餐 4 工分 · 小朝成长 +10）", "You get a canteen set meal and share it with Xiaochao. (4 coins · growth +10)"))
            townVersion++
        } else {
            game.say(AppLang.t("工分不够，先去专注赚一点吧（一份套餐 4 工分）。", "Not enough coins — earn a few by focusing (a meal costs 4)."))
        }
    }

    val focusShardsList = remember(state.data.focus.shards) { com.zhaoxi.app.focus.SpectrumShard.decodeList(state.data.focus.shards) }
    // 三模式切换平滑过渡：背景色与标签色均随状态渐变，切换栏本身不做突兀闪烁，内容进场按模式顺序自动判断左右方向
    val focusBgTop by androidx.compose.animation.animateColorAsState(
        targetValue = if (focusMode == "rocket") Color(0xFF182447) else Paper,
        animationSpec = tween(durationMillis = 320), label = "focusBgTop"
    )
    val focusBgBottom by androidx.compose.animation.animateColorAsState(
        targetValue = if (focusMode == "rocket") Color(0xFF263368) else Paper,
        animationSpec = tween(durationMillis = 320), label = "focusBgBottom"
    )
    LazyColumn(
        modifier = modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(focusBgTop, focusBgBottom)))
            .sectionTransition(focusMode, durationMs = 300, slideDp = 14f),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 130.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "head") {
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        when (focusMode) {
                            "classic" -> AppLang.t("专注 · 极简计时", "Focus · Simple Timer")
                            "rocket" -> AppLang.t("专注 · 星舰航程", "Focus · Starship")
                            else -> AppLang.t("专注 · 小镇", "Focus · Town")
                        },
                        fontFamily = Sans, fontSize = 21.sp, fontWeight = FontWeight.Bold, color = if (focusMode == "rocket") Color(0xFFF1F5F9) else Ink, maxLines = 1, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                    Text(
                        (when (focusMode) {
                            "classic" -> AppLang.t("纯圆环计时", "Simple ring timer")
                            "rocket" -> AppLang.t("飞行模式硬守卫 · 真实星图航线", "Airplane guard & astronomy")
                            else -> AppLang.t("小镇实景专注 · 晶石台 · 今日行程氛围", "Town focus, crystal stand & daily itinerary props")
                        }),
                        fontFamily = Sans, fontSize = 11.sp, color = if (focusMode == "rocket") Color(0xFFBAC8F5) else InkSoft, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                }
                Row(
                    Modifier.clip(RoundedCornerShape(50)).background(if (noisePlaying) TealSoft else CardWhite).border(1.dp, if (noisePlaying) Teal.copy(alpha = 0.4f) else Line, RoundedCornerShape(50))
                        .clickable { noiseOpen = true }.padding(horizontal = 9.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(if (noisePlaying) "🎧" else "🔇", fontFamily = Sans, fontSize = 12.sp)
                    Spacer(Modifier.width(3.dp))
                    val label = if (noisePlaying) AppLang.t("混音中", "Mixing") else AppLang.t("白噪音", "Sounds")
                    Text(label, fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                }
                Spacer(Modifier.width(6.dp))
                Row(
                    Modifier.clip(RoundedCornerShape(50)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(50))
                        .clickable { showArcade = true }.padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("🎮", fontFamily = Sans, fontSize = 13.sp)
                    Spacer(Modifier.width(4.dp))
                    Text(AppLang.t("游戏厅", "Arcade"), fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Ink)
                }
                Spacer(Modifier.width(10.dp))
                Column(horizontalAlignment = Alignment.End) {
                    Text(AppLang.t("工分", "Coins"), fontFamily = Sans, fontSize = 9.5.sp, color = if (focusMode == "rocket") Color(0xFFBAC8F5) else InkFaint)
                    Text(focus.coins.toString(), fontFamily = Display, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = if (focusMode == "rocket") Color(0xFF67E8F9) else Teal)
                }
            }
        }

        item(key = "focusVersionSwitch") {
            val sh = RoundedCornerShape(18.dp)
            Row(
                Modifier.fillMaxWidth().clip(sh).background(androidx.compose.animation.animateColorAsState(if (focusMode == "rocket") Color(0xFF2A3866) else PaperDeep, tween(280), label = "focusSegBg").value).padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf("town" to "🏡 小镇专注", "classic" to "⏱ 极简计时", "rocket" to "🚀 星舰").forEach { (k, label) ->
                    val on = focusMode == k
                    val btnBg by androidx.compose.animation.animateColorAsState(if (on) InkSolid else Color.Transparent, tween(220), label = "focusTabBg")
                    val txtColor by androidx.compose.animation.animateColorAsState(
                        if (on) Lime else if (focusMode == "rocket") Color(0xFFE2E8F0) else Ink, tween(200), label = "focusTabTxt"
                    )
                    Box(
                        Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(14.dp)).background(btnBg)
                            .clickable {
                                focusMode = k
                                focusUiPrefs.edit().putString("mode_v2", k).apply()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(label, fontFamily = Sans, fontSize = if (label.contains("星舰") || label.contains("小镇") || label.contains("极简")) 11.5.sp else 12.5.sp, fontWeight = FontWeight.Bold, color = txtColor, maxLines = 1, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    }
                }
            }
        }

        if (focusMode == "rocket") {
            item(key = "starshipFocus") {
                com.zhaoxi.app.ui.screens.StarshipFocusPanel(state = state, onBanner = onBanner, modifier = Modifier.fillMaxWidth())
            }
        }

        if (focusMode != "rocket") item(key = "englishReadingCorner") {
            val rVer = com.zhaoxi.app.data.ReadingStore.version
            val dayInfo = remember(rVer) { com.zhaoxi.app.data.ReadingStore.day(context) }
            val todayIso = java.time.LocalDate.now().toString()
            val englishTask = remember(state.data.tasks, todayIso) {
                com.zhaoxi.app.data.EnglishReadingJudge.matchEnglishTask(state.data.tasks, java.time.LocalDate.now())
            }
            val shape = RoundedCornerShape(20.dp)
            Column(Modifier.fillMaxWidth().clip(shape).background(CardWhite).border(1.dp, Line, shape).padding(13.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("📖 英语阅读与背诵", fontFamily = Sans, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Ink)
                        Text(if (dayInfo.news) "今日已完成英语阅读 ${dayInfo.newsCount} 次 · 由系统按阅读行为判定" else "完成情况由系统按阅读时长、覆盖与自测自动判断", fontFamily = Sans, fontSize = 10.5.sp, color = if (dayInfo.newsCount > 0) Teal else InkSoft)
                    }
                    if (englishTask != null) {
                        Text(englishTask.title.take(8), fontFamily = Sans, fontSize = 10.sp, color = InkSoft, maxLines = 1)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        Modifier.weight(1.4f).height(38.dp).clip(RoundedCornerShape(12.dp)).background(InkSolid)
                            .clickable {
                                // 不自动开启专注：阅读按用户自己的节奏与频次记录
                                onOpenNews()
                            }, contentAlignment = Alignment.Center
                    ) { Text("去阅读角", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Lime) }
                    Box(
                        Modifier.weight(1f).height(38.dp).clip(RoundedCornerShape(12.dp)).background(PaperDeep)
                            .clickable { onOpenWord() }, contentAlignment = Alignment.Center
                    ) { Text("背单词", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink) }
                }
            }
        }





        if (focusMode == "classic") {
            item(key = "classicFocusView") {
                ClassicFocusView(
                    state = state,
                    duration = duration,
                    onDurationChange = { duration = it },
                    onCustomDuration = { customText = duration.toString(); showCustomDuration = true },
                    enforced = enforcedPref,
                    onEnforcedChange = { onFlag ->
                        state.setFocusEnforced(onFlag)
                        if (onFlag && !overlayOk) goOverlaySettings(context, onBanner)
                        else if (onFlag) FocusOverlay.attach(context)
                    },
                    onOpenWhitelist = { wlOpen = true },
                    onOpenNoise = { noiseOpen = true },
                    onOpenTaskPicker = { showTaskPicker = true },
                    onDirectStart = { startFocusNow() },
                    onAbandonClick = { showAbandon = true },
                    onBanner = onBanner
                )
            }
        } else if (focusMode != "rocket") {


        // ------------------------------------------------ 小窗 / 横屏小镇
        item(key = "scene") {
            if (!running) {

            val shape = RoundedCornerShape(28.dp)
            Column(
                Modifier.fillMaxWidth().clip(shape).background(CardWhite)
                    .border(1.dp, Line.copy(alpha = 0.8f), shape).padding(8.dp)
            ) {
                if (!game.expanded) {
                    TownGame(
                        state = game,
                        agents = agents,
                        owned = focus.owned,
                        coins = focus.coins,
                        running = running,
                        paused = paused,
                        progress = FocusEngine.progress,
                        enforced = enforcedPref,
                        onRequestStart = { requestStart() },
                        onChat = { chatAgent = it },
                        onFish = { h -> fishingHabitat = h; fishing = true },
                        onBuyCoffee = { buyCoffee() },
                        onBuyMeal = { buyMeal() },
                        onAffinityChanged = { townVersion++ },
                        onLife = { handleTownLife(it) },
                        onOpenArcade = { showArcade = true },
                        peers = peers,
                        modifier = Modifier.fillMaxWidth().aspectRatio(1.5f),
                        skin = "meadow",
                        spendCoins = { state.spendTownCoins(it) },
                        addCoins = { state.addTownCoins(it) },
                        onOpenTrip = { tripInlineOpen = true },
                        onOpenOnline = { onlineHubOpen = true },
                        onlineLabel = when (onlineMode) { "cloud" -> "☁ $onlineRoom"; "lan_host" -> "🏠 服主"; "lan_join" -> "📡 已连服"; else -> "🌍 同服" },
                        tasks = state.data.tasks,
                        focusShards = focusShardsList,
                        zhaoxiState = state
                    )
                } else {
                    Box(Modifier.fillMaxWidth().aspectRatio(1.5f).clip(RoundedCornerShape(22.dp)).background(Color(0xFF1B2A24)))
                }
                Spacer(Modifier.height(6.dp))
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        AppLang.t(
                            "1280×820 大地图 · ${agents.people.size} 位居民在走动 · 点建筑/居民自动走过去互动",
                            "${focus.owned.size} items on display · ${agents.people.size} residents · tap a resident to chat or the ground to walk"
                        ),
                        fontFamily = Sans, fontSize = 10.sp, color = InkSoft, modifier = Modifier.weight(1f)
                    )
                    PressBox(
                        onClick = { game.joyX = 0f; game.joyY = 0f; game.expanded = true },
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(InkSolid).padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.OpenInFull, null, tint = Lime, modifier = Modifier.size(12.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(AppLang.t("横屏", "Landscape"), fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Lime)
                        }
                    }
                }
                // 只保留「一起专注同服」入口（按要求删掉「直接种菜」）
                Box(
                    Modifier.fillMaxWidth().padding(top = 6.dp).clip(RoundedCornerShape(14.dp)).background(Lime)
                        .clickable { onlineHubOpen = true }.padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "🌍 一起专注同服" + if (onlineMode != "off" && peers.isNotEmpty()) " · ${peers.size}人在线" else "",
                        fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = OnLime
                    )
                }
            }
        
            }
        }

        item(key = "townFocusFusion") {
            TownFocusFusionPanel(
                state = state,
                game = game,
                duration = duration,
                onDurationChange = { duration = it },
                onCustomDuration = { customText = duration.toString(); showCustomDuration = true },
                enforced = enforcedPref,
                onEnforcedChange = { onFlag ->
                    state.setFocusEnforced(onFlag)
                    if (onFlag && !overlayOk) goOverlaySettings(context, onBanner)
                    else if (onFlag) FocusOverlay.attach(context)
                },
                onOpenWhitelist = { wlOpen = true },
                onOpenNoise = { noiseOpen = true },
                onOpenTaskPicker = { showTaskPicker = true },
                onStartFocus = { goalText -> startFocusNow(goalText) },
                onAbandonRequest = { showAbandon = true },
                onBanner = onBanner,
                showImmersiveCard = false
            )
        }

        item(key = "handbookMerged") {
            if (!running) {

            val todayMin = focus.dayMinutes[LocalDate.now().toString()] ?: 0
            val todayIso = LocalDate.now().toString()
            val claimable = Workshop.quests.count { q -> todayMin >= q.targetMinutes && "$todayIso|${q.id}" !in focus.questClaims }
            val tabs = listOf(
                "委托·背包" to "$claimable",
                "居民好感" to "${agents.people.size}人",
                "作坊器物" to "${focus.owned.size}/${Workshop.items.size}",
                "专注订单" to "${claimable}可领",
                "小镇规矩" to "4条"
            )
            FoldCard(
                title = AppLang.t("小镇手册与生活（已合并）", "Town handbook & life"),
                subtitle = AppLang.t("委托背包、居民好感、器物、专注订单、规矩都在这一张卡里", "Orders, bag, affinity, crafts and rules in one card"),
                open = manualOpen,
                onToggle = { manualOpen = !manualOpen }
            ) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).clip(RoundedCornerShape(14.dp)).background(PaperDeep).padding(3.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    tabs.forEachIndexed { idx, (label, badge) ->
                        val on = manualTab == idx
                        PressBox(onClick = { manualTab = idx }, modifier = Modifier.widthIn(min = 86.dp).clip(RoundedCornerShape(11.dp)).background(if (on) InkSolid else Color.Transparent).padding(vertical = 7.dp, horizontal = 6.dp)) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(label, fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = if (on) Lime else InkSoft)
                                Text(badge, fontFamily = Sans, fontSize = 8.sp, color = if (on) Color.White.copy(alpha = 0.7f) else InkFaint)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                AnimatedContent(
                    targetState = manualTab,
                    transitionSpec = {
                        val fwd = targetState > initialState
                        (fadeIn(tween(220)) + slideInHorizontally(tween(250)) { if (fwd) it / 8 else -it / 8 } + scaleIn(tween(250), initialScale = 0.98f)) togetherWith
                            (fadeOut(tween(150)) + slideOutHorizontally(tween(160)) { if (fwd) -it / 10 else it / 10 })
                    },
                    label = "mergedTownManual"
                ) { tab ->
                    when (tab) {
                        0 -> TownLifeCard(agents, state, townVersion, onBanner, onChanged = { townVersion++ }, section = "quest_bag")
                        1 -> TownLifeCard(agents, state, townVersion, onBanner, onChanged = { townVersion++ }, section = "affinity")
                        2 -> ManualCrafts(
                            owned = focus.owned, coins = focus.coins,
                            onBuy = { item ->
                                if (state.buyWorkshopItem(item.id)) {
                                    agents.observeCraft(item.name, workshopItemEn(item.id), System.currentTimeMillis())
                                    game.say(AppLang.t("「${item.name}」已摆进小镇广场", "${item.name} is now on display in town"))
                                    onBanner(AppLang.t("已把「${item.name}」摆进小镇", "${item.name} displayed in town"))
                                }
                            }
                        )
                        3 -> ManualQuests(todayMin = todayMin, claims = focus.questClaims, onClaim = { q -> val r = state.claimQuest(q.id); if (r > 0) onBanner(AppLang.t("订单奖励 +$r 工分", "Order reward +$r coins")) })
                        else -> ManualRules()
                    }
                }
            }
        
            }
        }        }

    }

    // ------------------------------------------------ 横屏全屏游玩
    if (game.expanded) {
        val activity = context.findActivity()
        AnimatedAppDialog(
            onDismissRequest = {
                game.joyX = 0f; game.joyY = 0f
                game.expanded = false
            },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false, dismissOnBackPress = true, dismissOnClickOutside = false)
        ) {
            val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
            DisposableEffect(Unit) {
                val prevOrientation = activity?.requestedOrientation
                activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                val ctrl = dialogWindow?.let { WindowCompat.getInsetsController(it, it.decorView) }
                ctrl?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                ctrl?.hide(WindowInsetsCompat.Type.systemBars())
                onDispose {
                    // 只还原窗口与系统栏：切勿在销毁回调里回写 game.expanded（鸿蒙/小米重组销毁期写状态易引发窗口竞态闪退）
                    runCatching { ctrl?.show(WindowInsetsCompat.Type.systemBars()) }
                    if (activity != null && prevOrientation != null) runCatching { activity.requestedOrientation = prevOrientation }
                    game.joyX = 0f; game.joyY = 0f
                }
            }
            Box(Modifier.fillMaxSize().background(Color(0xFF0B1917))) {
                if (game.expanded) {
                    TownGame(
                        state = game,
                        agents = agents,
                        owned = focus.owned,
                        coins = focus.coins,
                        running = running,
                        paused = paused,
                        progress = FocusEngine.progress,
                        enforced = enforcedPref,
                        onRequestStart = { requestStart() },
                        onChat = { chatAgent = it },
                        onFish = { h -> fishingHabitat = h; fishing = true },
                        onBuyCoffee = { buyCoffee() },
                        onBuyMeal = { buyMeal() },
                        onAffinityChanged = { townVersion++ },
                        onLife = { handleTownLife(it) },
                        onOpenArcade = { showArcade = true },
                        peers = peers,
                        modifier = Modifier.fillMaxSize(),
                        landscape = true,
                        skin = "meadow",
                        spendCoins = { state.spendTownCoins(it) },
                        addCoins = { state.addTownCoins(it) },
                        onOpenTrip = { tripInlineOpen = true },
                        onOpenOnline = { onlineHubOpen = true },
                        onlineLabel = when (onlineMode) { "cloud" -> "☁ $onlineRoom"; "lan_host" -> "🏠 服主"; "lan_join" -> "📡 已连服"; else -> "🌍 同服" },
                        tasks = state.data.tasks,
                        focusShards = focusShardsList,
                        zhaoxiState = state
                    )
                }
            }
        }
    }

    // ------------------------------------------------ 居民对话（对话 / 记忆 / 计划）
    chatAgent?.let { id ->
        TownChatSheet(agents = agents, agentId = id, onDismiss = { chatAgent = null })
    }
    // ------------------------------------------------ 池塘钓鱼
    townLifeMode?.let { mode ->
        TownLifeDialog(mode = mode, state = state, agents = agents, onDismiss = { townLifeMode = null }, onAction = { townVersion++ }, onBanner = onBanner)
    }

    if (fishing) {
        TownFishPanel(agents = agents, state = state, habitat = fishingHabitat, onDismiss = { fishing = false; townVersion++ }, onChanged = { townVersion++ })
    }

    // ------------------------------------------------ 3-2-1 预备
    if (countdown > 0) {
        AnimatedAppDialog(
            onDismissRequest = { },
            properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)
        ) {
            val scale by animateFloatAsState(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.45f, stiffness = 380f),
                label = "countPulse"
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier.size(132.dp).clip(CircleShape).background(Brush.radialGradient(listOf(Color(0xFF26443A), Color(0xFF0E1F1A)))),
                    contentAlignment = Alignment.Center
                ) {
                    Text("$countdown", fontFamily = Display, fontSize = 68.sp, fontWeight = FontWeight.Bold, color = Lime)
                }
                Spacer(Modifier.height(12.dp))
                Text(AppLang.t("预备 · 让小家伙开工", "Ready · starting focus"), fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Spacer(Modifier.height(4.dp))
                Text(
                    AppLang.t("${duration} 分钟 · ${if (enforcedPref) "强制模式" else "普通模式"}", "$duration min · ${if (enforcedPref) "Enforced" else "Normal"}"),
                    fontFamily = Sans, fontSize = 11.sp, color = Color.White.copy(alpha = 0.7f)
                )
            }
        }
    }

    // ------------------------------------------------ 准备开工确认
    if (showStartConfirm) {
        val preview = Workshop.rewardCoins(duration, enforcedPref)
        AlertDialog(
            onDismissRequest = { showStartConfirm = false },
            containerColor = CardWhite, shape = RoundedCornerShape(28.dp),
            title = {
                Column {
                    Text(AppLang.t("准备开工", "Ready to start"), fontFamily = Sans, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink)
                    Text(AppLang.t("先看一眼，再让小家伙开工；倒计时期间可以随时暂停或放弃", "Take a look first — you can pause or give up during the countdown"), fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    StartSummaryRow(AppLang.t("要做的事", "Task"), FocusEngine.taskTitle.ifBlank { AppLang.t("自由专注", "Free focus") })
                    StartSummaryRow(AppLang.t("专注时长", "Length"), AppLang.t("$duration 分钟", "$duration min"))
                    StartSummaryRow(AppLang.t("模式", "Mode"), if (enforcedPref) AppLang.t("强制模式 · 离开会全屏拦回", "Enforced · leaving locks screen") else AppLang.t("普通模式 · 到点结算", "Normal · settles at the end"))
                    StartSummaryRow(AppLang.t("完成可得", "Reward"), AppLang.t("$preview 工分", "$preview coins"))
                    if (enforcedPref && !overlayOk) {
                        Text(AppLang.t("悬浮窗权限还没开，点确认会先带你去授权。", "Overlay permission is off; confirming will open the settings first."), fontFamily = Sans, fontSize = 10.5.sp, color = Coral)
                    }
                }
            },
            confirmButton = {
                PressBox(
                    onClick = {
                        showStartConfirm = false
                        countdown = 3
                    },
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(InkSolid).padding(horizontal = 18.dp, vertical = 11.dp)
                ) { Text(AppLang.t("让小家伙开工", "Let's start"), fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Lime) }
            },
            dismissButton = {
                PressBox(
                    onClick = { showStartConfirm = false },
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(PaperDeep).padding(horizontal = 14.dp, vertical = 11.dp)
                ) { Text(AppLang.t("再等等", "Not yet"), fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = InkSoft) }
            }
        )
    }

    // ------------------------------------------------ 选任务
    if (showTaskPicker) {
        AlertDialog(
            onDismissRequest = { showTaskPicker = false },
            containerColor = CardWhite, shape = RoundedCornerShape(28.dp),
            title = { Text(AppLang.t("今天专注做什么", "What to focus on"), fontFamily = Sans, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Ink) },
            text = {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    PressBox(
                        onClick = {
                            val picked = if (candidates.isNotEmpty()) candidates.random().title else ""
                            FocusEngine.taskTitle = picked
                            showTaskPicker = false
                            onBanner(if (picked.isNotBlank()) AppLang.t("抽到作业/任务：$picked", "Picked: $picked") else AppLang.t("待办里没有作业/任务，已选自由专注", "No homework/task in to-do — free focus"))
                        },
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(LimeSoft)
                    ) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Casino, null, tint = Teal, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (candidates.isEmpty()) AppLang.t("随机抽一项（待办里只有会议/考试/固定日程或为空）", "Random pick (only meetings/exams/fixed events or empty)")
                                else AppLang.t("随机抽一项要完成的作业/任务", "Pick one homework/task"),
                                fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Ink
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    PressBox(
                        onClick = { FocusEngine.taskTitle = ""; showTaskPicker = false },
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(PaperDeep)
                    ) {
                        Text(AppLang.t("自由专注（不挂任务）", "Free focus (no task)"), fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = Ink, modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp))
                    }
                    Spacer(Modifier.height(8.dp))
                    candidates.take(10).forEach { t ->
                        PressBox(
                            onClick = { FocusEngine.taskTitle = t.title; showTaskPicker = false },
                            modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp).clip(RoundedCornerShape(14.dp)).background(Paper)
                        ) {
                            Text(t.title, fontFamily = Sans, fontSize = 12.5.sp, color = Ink, maxLines = 1, modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showTaskPicker = false }) { Text(AppLang.t("关闭", "Close"), fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink) }
            }
        )
    }

    // ------------------------------------------------ 自定义时长
    if (onlineHubOpen) {
        SharedTownHubDialog(
            state = state, onlineMode = onlineMode, onlineRoom = onlineRoom, onlineLanUrl = onlineLanUrl, peers = peers, lanSyncError = lanSyncError,
            onModeChange = { m, r, u -> onlineMode = m; onlineRoom = r; onlineLanUrl = u },
            onPlayFullscreen = { onlineHubOpen = false; game.joyX = 0f; game.joyY = 0f; game.expanded = true },
            onOpenGroup = { onlineHubOpen = false; groupHubOpen = true },
            onOpenCloudLogin = { onlineHubOpen = false; onOpenCloud() },
            onBanner = onBanner,
            onClose = { onlineHubOpen = false }
        )
    }
    if (groupHubOpen) GroupTasksScreen(state = state, onClose = { groupHubOpen = false })
    if (tripInlineOpen) TripSecretarySheet(state = state, onClose = { tripInlineOpen = false })
    if (noiseOpen) {
        WhiteNoiseDialog(onDismiss = { noiseOpen = false; noisePlaying = com.zhaoxi.app.focus.WhiteNoise.playingNow })
    }
    if (showArcade) {
        GameHallScreen(onClose = { showArcade = false }, onRewardCoins = { amount, msg -> state.addTownCoins(amount); com.zhaoxi.app.focus.GameHallRecords.recordCoins(context, amount, msg.ifBlank { "游戏奖励" }); onBanner(msg) })
    }
    if (showCustomDuration) {
        val parsed = customText.trim().toIntOrNull()
        val valid = parsed != null && parsed in 5..300
        AlertDialog(
            onDismissRequest = { showCustomDuration = false },
            containerColor = CardWhite, shape = RoundedCornerShape(28.dp),
            title = { Text(AppLang.t("自定义专注时长", "Custom focus length"), fontFamily = Sans, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Ink) },
            text = {
                Column {
                    Text(AppLang.t("可填 5–300 分钟（最长 5 小时）。满 25 分钟 +10，满 50 分钟再 +10 工分。", "5–300 minutes (max 5 h). +10 coins at 25 min and another +10 at 50 min."), fontFamily = Sans, fontSize = 11.5.sp, lineHeight = 17.sp, color = InkSoft)
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = customText,
                        onValueChange = { raw -> customText = raw.filter { it.isDigit() }.take(3) },
                        modifier = Modifier.fillMaxWidth(), singleLine = true,
                        suffix = { Text(AppLang.t("分钟", "min"), fontFamily = Sans, fontSize = 11.5.sp, color = InkSoft) },
                        placeholder = { Text(AppLang.t("例如 90 或 120", "e.g. 90 or 120"), fontFamily = Sans, fontSize = 12.5.sp, color = InkFaint) },
                        shape = RoundedCornerShape(16.dp),
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                        textStyle = androidx.compose.ui.text.TextStyle(fontFamily = Display, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink),
                        colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = com.zhaoxi.app.ui.theme.Ink, unfocusedTextColor = com.zhaoxi.app.ui.theme.Ink, 
                            focusedBorderColor = Ink, unfocusedBorderColor = Line,
                            focusedContainerColor = Paper, unfocusedContainerColor = Paper, cursorColor = Coral
                        )
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        listOf(30, 90, 120, 180, 300).forEach { preset ->
                            val on = parsed == preset
                            PressBox(
                                onClick = { customText = preset.toString() },
                                modifier = Modifier.clip(RoundedCornerShape(50)).background(if (on) InkSolid else PaperDeep).padding(horizontal = 12.dp, vertical = 7.dp)
                            ) { Text("$preset", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (on) Lime else InkSoft) }
                        }
                    }
                }
            },
            confirmButton = {
                PressBox(
                    onClick = {
                        if (valid && parsed != null) {
                            duration = parsed
                            showCustomDuration = false
                            onBanner(AppLang.t("专注时长设为 $parsed 分钟", "Focus length set to $parsed min"))
                        }
                    },
                    enabled = valid,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(InkSolid).padding(horizontal = 18.dp, vertical = 10.dp)
                ) { Text(AppLang.t("确定", "OK"), fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Lime) }
            },
            dismissButton = {
                PressBox(
                    onClick = { showCustomDuration = false },
                    modifier = Modifier.clip(RoundedCornerShape(50)).padding(horizontal = 14.dp, vertical = 10.dp)
                ) { Text(AppLang.t("取消", "Cancel"), fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = InkSoft) }
            }
        )
    }

    // ------------------------------------------------ 放弃确认
    if (showAbandon) {
        AlertDialog(
            onDismissRequest = { showAbandon = false },
            containerColor = CardWhite, shape = RoundedCornerShape(28.dp),
            title = { Text(AppLang.t("要放弃这次专注吗？", "Give up this focus session?"), fontFamily = Sans, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Ink) },
            text = { Text(AppLang.t("已专注的时间不结算工分，本次记为一次中断并按规则扣工分。已经走了一段，再坚持一会？", "Focused time earns no coins, this counts as an interruption and deducts coins by rule. You've come this far — hold on a little longer?"), fontFamily = Sans, fontSize = 13.sp, lineHeight = 20.sp, color = InkSoft) },
            confirmButton = {
                PressBox(
                    onClick = { showAbandon = false; FocusEngine.abandon() },
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(com.zhaoxi.app.ui.theme.CoralBtn).padding(horizontal = 18.dp, vertical = 10.dp)
                ) { Text(AppLang.t("仍然放弃", "Give up anyway"), fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White) }
            },
            dismissButton = {
                PressBox(
                    onClick = { showAbandon = false },
                    modifier = Modifier.clip(RoundedCornerShape(50)).padding(horizontal = 14.dp, vertical = 10.dp)
                ) { Text(AppLang.t("继续专注", "Keep focusing"), fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink) }
            }
        )
    }

    // ------------------------------------------------ 白名单：搜索 + 应用图标
    if (wlOpen) {
        val wl = state.data.focusWhitelist
        val filtered = remember(allApps, wlQuery, wl) {
            val q = wlQuery.trim().lowercase()
            val list = if (q.isBlank()) allApps else allApps.filter { it.label.lowercase().contains(q) || it.pkg.lowercase().contains(q) }
            list.sortedWith(compareBy({ it.pkg !in wl }, { it.label.lowercase() }))
        }
        AlertDialog(
            onDismissRequest = { wlOpen = false },
            containerColor = CardWhite, shape = RoundedCornerShape(28.dp),
            title = {
                Column(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(AppLang.t("专注白名单", "Focus whitelist"), fontFamily = Sans, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
                        Text(AppLang.t("已选 ${wl.size}", "${wl.size} selected"), fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Teal)
                    }
                    Text(
                        if (usageOk) AppLang.t("选中的应用在强制专注期间可以使用，不会被全屏拦截。", "Selected apps stay usable during enforced focus without being blocked.")
                        else AppLang.t("还没开「使用情况访问」，白名单暂时不生效（会一律拦截）。", "Usage access is off, so the whitelist is inactive and everything gets blocked."),
                        fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, color = if (usageOk) InkSoft else Amber
                    )
                }
            },
            text = {
                Column(Modifier.heightIn(max = 460.dp)) {
                    OutlinedTextField(
                        value = wlQuery,
                        onValueChange = { wlQuery = it.take(24) },
                        modifier = Modifier.fillMaxWidth(), singleLine = true,
                        leadingIcon = { Icon(Icons.Rounded.Search, null, tint = InkSoft, modifier = Modifier.size(18.dp)) },
                        trailingIcon = {
                            if (wlQuery.isNotEmpty()) {
                                Icon(Icons.Rounded.Close, AppLang.t("清空搜索", "Clear search"), tint = InkSoft, modifier = Modifier.size(17.dp).clickable { wlQuery = "" })
                            }
                        },
                        placeholder = { Text(AppLang.t("搜索应用名 / 包名", "Search app name / package"), fontFamily = Sans, fontSize = 12.sp, color = InkFaint) },
                        shape = RoundedCornerShape(14.dp),
                        textStyle = androidx.compose.ui.text.TextStyle(fontFamily = Sans, fontSize = 12.5.sp, color = Ink),
                        colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = com.zhaoxi.app.ui.theme.Ink, unfocusedTextColor = com.zhaoxi.app.ui.theme.Ink, 
                            focusedBorderColor = Ink, unfocusedBorderColor = Line,
                            focusedContainerColor = Paper, unfocusedContainerColor = Paper, cursorColor = Coral
                        )
                    )
                    Spacer(Modifier.height(8.dp))
                    if (!usageOk) {
                        PressBox(
                            onClick = {
                                runCatching { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                                onBanner(AppLang.t("找到「朝夕」并允许「使用情况访问」后返回", "Find Zhaoxi and allow Usage Access, then come back"))
                            },
                            modifier = Modifier.fillMaxWidth().padding(bottom = 7.dp).clip(RoundedCornerShape(12.dp)).background(AmberSoft).padding(vertical = 9.dp)
                        ) { Text(AppLang.t("去开启「使用情况访问」", "Open Usage Access settings"), fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.AmberStrong) }
                    }
                    if (filtered.isEmpty()) {
                        Column(Modifier.fillMaxWidth().padding(vertical = 26.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Rounded.SearchOff, null, tint = InkFaint, modifier = Modifier.size(26.dp))
                            Spacer(Modifier.height(6.dp))
                            Text(
                                if (allApps.isEmpty()) AppLang.t("正在读取应用列表，或没有可选择的启动器应用。", "Loading apps, or no launchable apps found.")
                                else AppLang.t("没有匹配「$wlQuery」的应用", "No app matches \"$wlQuery\""),
                                fontFamily = Sans, fontSize = 11.5.sp, color = InkSoft
                            )
                        }
                    } else {
                        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 330.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            items(filtered, key = { it.pkg }) { app ->
                                val on = app.pkg in wl
                                PressBox(
                                    onClick = {
                                        val next = if (on) wl - app.pkg else wl + app.pkg
                                        state.setFocusWhitelist(next)
                                    },
                                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp)).background(if (on) LimeSoft else Paper)
                                ) {
                                    Row(
                                        Modifier.fillMaxWidth().padding(horizontal = 9.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (app.icon != null) {
                                            Image(bitmap = app.icon, contentDescription = app.label, modifier = Modifier.size(32.dp).clip(RoundedCornerShape(9.dp)))
                                        } else {
                                            Box(Modifier.size(32.dp).clip(RoundedCornerShape(9.dp)).background(PaperDeep), contentAlignment = Alignment.Center) {
                                                Text(app.label.take(1), fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = InkSoft)
                                            }
                                        }
                                        Spacer(Modifier.width(9.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(app.label, fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Ink, maxLines = 1)
                                            Text(app.pkg, fontFamily = Sans, fontSize = 8.5.sp, color = InkFaint, maxLines = 1)
                                        }
                                        Icon(
                                            if (on) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                            null, tint = if (on) Teal else InkFaint, modifier = Modifier.size(19.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                PressBox(
                    onClick = { wlOpen = false },
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(InkSolid).padding(horizontal = 18.dp, vertical = 10.dp)
                ) { Text(AppLang.t("完成", "Done"), fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Lime) }
            }
        )
    }
}

@Composable
private fun StartSummaryRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Paper).padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft, modifier = Modifier.width(70.dp))
        Text(value, fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
    }
}

private fun goOverlaySettings(context: Context, onBanner: (String) -> Unit) {
    onBanner(AppLang.t("打开「显示在其他应用上层」，允许后返回，这里会自动刷新", "Turn on \"Display over other apps\", allow it and come back — this page refreshes automatically"))
    runCatching {
        context.startActivity(
            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}

private fun scopePreviewHide() {
    android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
        if (!(FocusEngine.running && FocusEngine.enforced)) FocusOverlay.hide()
    }, 2500)
}

// ===================================================================== 作坊手册子页

@Composable
private fun ManualCrafts(owned: Set<String>, coins: Int, onBuy: (com.zhaoxi.app.data.WorkshopItem) -> Unit) {
    Column {
        val tierNames = listOf(
            AppLang.t("木工坊", "Carpentry"), AppLang.t("陶窑", "Kiln"), AppLang.t("织造坊", "Weaving"),
            AppLang.t("巧工阁", "Gadgets"), AppLang.t("星象台", "Observatory")
        )
        Workshop.tierNames.forEachIndexed { ti, _ ->
            val tierItems = Workshop.items.filter { it.tier == ti + 1 }
            val unlocked = tierItems.any { it.id in owned }
            Row(Modifier.padding(top = if (ti == 0) 2.dp else 12.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(AppLang.t("${ti + 1} 号 · ${tierNames[ti]}", "No.${ti + 1} · ${tierNames[ti]}"), fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (unlocked) Teal else InkSoft)
                Spacer(Modifier.weight(1f))
                Text(if (unlocked) AppLang.t("已开工", "Unlocked") else AppLang.t("攒工分可开", "Save coins to unlock"), fontFamily = Sans, fontSize = 9.5.sp, color = InkFaint)
            }
            tierItems.forEach { item ->
                val has = item.id in owned
                val afford = coins >= item.cost
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(32.dp).clip(RoundedCornerShape(10.dp)).background(parseHex(item.colorHex, Teal).copy(alpha = if (has) 1f else 0.16f)),
                        contentAlignment = Alignment.Center
                    ) { Text(item.glyph, fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = if (has) Color.White else parseHex(item.colorHex, Teal)) }
                    Spacer(Modifier.width(9.dp))
                    Column(Modifier.weight(1f)) {
                        Text(AppLang.t(item.name, workshopItemEn(item.id)), fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = if (has) InkSolid else InkSoft)
                        Text(AppLang.t(item.desc, workshopItemDescEn(item.id)), fontFamily = Sans, fontSize = 10.sp, color = InkFaint, maxLines = 1)
                    }
                    if (has) {
                        Row(Modifier.clip(RoundedCornerShape(50)).background(LimeSoft).padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Check, null, tint = Teal, modifier = Modifier.size(12.dp))
                            Spacer(Modifier.width(3.dp))
                            Text(AppLang.t("已摆上", "On display"), fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Teal)
                        }
                    } else {
                        PressBox(
                            onClick = { if (afford) onBuy(item) },
                            enabled = afford,
                            modifier = Modifier.clip(RoundedCornerShape(50)).background(if (afford) InkSolid else PaperDeep).padding(horizontal = 11.dp, vertical = 7.dp)
                        ) { Text(AppLang.t("${item.cost} 工分", "${item.cost} coins"), fontFamily = Display, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = if (afford) Lime else InkFaint) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ManualQuests(todayMin: Int, claims: Set<String>, onClaim: (Workshop.DailyQuest) -> Unit) {
    val todayIso = LocalDate.now().toString()
    Column {
        Workshop.quests.forEach { q ->
            val done = todayMin >= q.targetMinutes
            val claimed = "$todayIso|${q.id}" in claims
            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(AppLang.t(q.zh, q.en), fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (claimed) InkFaint else Ink)
                    Spacer(Modifier.height(3.dp))
                    Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(50)).background(PaperDeep)) {
                        Box(Modifier.fillMaxWidth((todayMin.toFloat() / q.targetMinutes).coerceIn(0f, 1f)).height(5.dp).clip(RoundedCornerShape(50)).background(if (done) Teal else Coral.copy(alpha = 0.7f)))
                    }
                }
                Spacer(Modifier.width(10.dp))
                if (claimed) {
                    Text(AppLang.t("已领", "Claimed"), fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = InkFaint)
                } else {
                    PressBox(
                        onClick = { if (done) onClaim(q) },
                        enabled = done,
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(if (done) InkSolid else PaperDeep).padding(horizontal = 11.dp, vertical = 7.dp)
                    ) { Text(AppLang.t("+${q.reward} 工分", "+${q.reward} coins"), fontFamily = Display, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (done) Lime else InkFaint) }
                }
            }
        }
    }
}

@Composable
private fun ManualRules() {
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        RuleLine(AppLang.t("专注 1 分钟 = 1 工分；单次满 25 分钟再 +10，满 50 分钟再 +10", "1 focus minute = 1 coin; +10 at 25 min and another +10 at 50 min"))
        RuleLine(AppLang.t("强制模式工分 ×1.2；放弃或中断不发工分，并按规则扣工分", "Enforced mode coins ×1.2; giving up or interruption earns nothing and deducts coins"))
        RuleLine(AppLang.t("工分只用于兑换作坊器物，不能充值、不可转赠、不联网交易", "Coins only trade for workshop crafts — no top-up, transfer or online trading"))
        RuleLine(AppLang.t("经验每 100 点升一级；每 4 件器物小镇升一档，新作坊和室内才会开门", "Every 100 exp levels up once; every 4 crafts raises town tier and opens new rooms"))
    }
}

@Composable
private fun RuleLine(text: String) {
    Row(verticalAlignment = Alignment.Top) {
        Box(Modifier.padding(top = 6.dp).size(4.dp).clip(CircleShape).background(Teal))
        Spacer(Modifier.width(7.dp))
        Text(text, fontFamily = Sans, fontSize = 11.2.sp, lineHeight = 18.sp, color = InkSoft)
    }
}

@Composable
private fun ModeChip(title: String, sub: String, active: Boolean, modifier: Modifier = Modifier, deepColor: Color = InkSolid, activeText: Color = Lime, onClick: () -> Unit) {
    PressBox(
        onClick = onClick,
        modifier = modifier.clip(RoundedCornerShape(16.dp)).background(if (active) deepColor else PaperDeep)
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 9.dp)) {
            Text(title, fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (active) activeText else Ink)
            Text(sub, fontFamily = Sans, fontSize = 9.5.sp, lineHeight = 13.sp, color = if (active) Color.White.copy(alpha = 0.85f) else InkFaint, maxLines = 2)
        }
    }
}

@Composable
private fun FoldCard(
    title: String,
    subtitle: String,
    open: Boolean,
    onToggle: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(24.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(CardWhite).border(1.dp, Line.copy(alpha = 0.8f), shape)) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(horizontal = 15.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, fontFamily = Sans, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Ink)
                Text(subtitle, fontFamily = Sans, fontSize = 10.sp, color = InkFaint, maxLines = 1)
            }
            Box(Modifier.size(30.dp).clip(CircleShape).background(PaperDeep), contentAlignment = Alignment.Center) {
                Icon(
                    if (open) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                    if (open) AppLang.t("收起", "Fold") else AppLang.t("展开", "Open"), tint = Ink, modifier = Modifier.size(20.dp)
                )
            }
        }
        if (open) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(Line.copy(alpha = 0.7f)))
            Column(Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 12.dp), content = content)
        }
    }
}

// ===================================================================== 一起专注（局域网）

@Composable
private fun StudyRoom(state: ZhaoxiState, onBanner: (String) -> Unit, onPeers: (List<com.zhaoxi.app.world.WorldPeer>) -> Unit = {}) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val name = state.data.name
    var hosting by remember { mutableStateOf(WorldService.isHosting()) }
    var port by remember { mutableIntStateOf(0) }
    var ip by remember { mutableStateOf("") }
    var joinUrl by remember { mutableStateOf("") }
    var manual by remember { mutableStateOf("") }
    var scanning by remember { mutableStateOf(false) }
    var room by remember { mutableStateOf<WorldRoom?>(null) }
    LaunchedEffect(room) { onPeers(room?.participants ?: emptyList()) }
    DisposableEffect(Unit) { onDispose { onPeers(emptyList()) } }

    LaunchedEffect(hosting, joinUrl) {
        while (hosting || joinUrl.isNotBlank()) {
            if (hosting) {
                WorldService.seedLocalWorld(state.world())
                room = WorldService.localRoom(context)
            } else {
                WorldService.join(joinUrl, name, FocusEngine.running && !FocusEngine.paused, FocusEngine.taskTitle)
                    .onSuccess { room = it }
                WorldService.pushWorld(joinUrl, state.world())
                    .onSuccess { merged -> state.applyRemoteWorld(merged) }
            }
            room?.world?.let { state.applyRemoteWorld(it) }
            delay(2500)
        }
    }

    Column(Modifier.fillMaxWidth()) {
        Text(
            AppLang.t("房主开服后，App 同学点「加入附近」；不装 App 的同学用浏览器打开房间地址就能加入。只同步昵称、等级、是否专注与任务标题。", "The host starts a room; app friends tap Join nearby, browser friends just open the room URL. Only nickname, level, focusing state and task title are shared."),
            fontFamily = Sans, fontSize = 10.8.sp, lineHeight = 16.sp, color = InkSoft
        )
        Spacer(Modifier.height(10.dp))
        if (!hosting && joinUrl.isBlank()) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PressBox(
                    onClick = {
                        val p = WorldService.startHost(context, forTown = true)
                        if (p > 0) {
                            port = p; ip = WorldService.localIp(); hosting = true
                            onBanner(AppLang.t("已开服 · 房间地址 http://$ip:$p", "Room hosted · http://$ip:$p"))
                        } else onBanner(AppLang.t("开服失败，端口被占用", "Could not host: port in use"))
                    },
                    modifier = Modifier.weight(1f).height(42.dp).clip(RoundedCornerShape(50)).background(InkSolid)
                ) { Text(AppLang.t("我来开服", "Host a room"), fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White) }
                PressBox(
                    onClick = {
                        scanning = true
                        scope.launch {
                            val hits = WorldService.scan()
                            scanning = false
                            if (hits.isEmpty()) onBanner(AppLang.t("附近没有发现房间，确认在同一 WiFi；或手动填地址", "No room nearby — check you're on the same Wi-Fi or enter the address"))
                            else {
                                joinUrl = hits.first()
                                WorldService.join(joinUrl, name, FocusEngine.running && !FocusEngine.paused, FocusEngine.taskTitle)
                                    .onSuccess { room = it; onBanner(AppLang.t("已加入 ${it.hostName} 的房间", "Joined ${it.hostName}'s room")) }
                                    .onFailure { joinUrl = ""; onBanner(AppLang.t("连接失败：${it.message}", "Connection failed: ${it.message}")) }
                            }
                        }
                    },
                    modifier = Modifier.weight(1f).height(42.dp).clip(RoundedCornerShape(50)).background(PaperDeep)
                ) { Text(if (scanning) AppLang.t("搜索中…", "Searching…") else AppLang.t("加入附近", "Join nearby"), fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Ink) }
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                OutlinedTextField(
                    value = manual, onValueChange = { manual = it.take(24) },
                    modifier = Modifier.weight(1f), singleLine = true,
                    placeholder = { Text(AppLang.t("或手动填 192.168.1.5:8765", "or enter 192.168.1.5:8765"), fontFamily = Sans, fontSize = 11.sp, color = InkFaint) },
                    shape = RoundedCornerShape(14.dp),
                    textStyle = androidx.compose.ui.text.TextStyle(fontFamily = Sans, fontSize = 12.sp, color = Ink),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = com.zhaoxi.app.ui.theme.Ink, unfocusedTextColor = com.zhaoxi.app.ui.theme.Ink, 
                        focusedBorderColor = Ink, unfocusedBorderColor = Line,
                        focusedContainerColor = Paper, unfocusedContainerColor = Paper, cursorColor = Coral
                    )
                )
                PressBox(
                    onClick = {
                        val addr = manual.trim()
                        if (addr.isBlank()) onBanner(AppLang.t("先填房主给的地址", "Enter the host's address first")) else {
                            joinUrl = if (addr.startsWith("http")) addr else "http://$addr"
                            scope.launch {
                                WorldService.join(joinUrl, name, FocusEngine.running && !FocusEngine.paused, FocusEngine.taskTitle)
                                    .onSuccess { room = it; onBanner(AppLang.t("已加入 ${it.hostName} 的房间", "Joined ${it.hostName}'s room")) }
                                    .onFailure { joinUrl = ""; onBanner(AppLang.t("连接失败：${it.message}", "Connection failed: ${it.message}")) }
                            }
                        }
                    },
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(PaperDeep).padding(horizontal = 12.dp, vertical = 9.dp)
                ) { Text(AppLang.t("加入", "Join"), fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink) }
            }
        } else {
            val url = if (hosting) "http://$ip:$port" else joinUrl
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Paper).padding(11.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(if (hosting) AppLang.t("把这个地址发给同学（App / 浏览器都能开）", "Send this address to friends (app or browser)") else AppLang.t("已加入的房主地址", "Joined host address"), fontFamily = Sans, fontSize = 9.5.sp, color = InkFaint)
                    Spacer(Modifier.height(2.dp))
                    Text(url, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                }
                PressBox(
                    onClick = {
                        if (hosting) WorldService.stopHost() else joinUrl = ""
                        hosting = false; port = 0; room = null
                        onBanner(AppLang.t("已退出房间", "Left the room"))
                    },
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(CoralSoft).padding(horizontal = 11.dp, vertical = 7.dp)
                ) { Text(if (hosting) AppLang.t("关房", "Close") else AppLang.t("退出", "Leave"), fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.CoralStrong) }
            }
        }
        room?.let { r ->
            Spacer(Modifier.height(10.dp))
            val hostLine = if (r.hostFocusing) AppLang.t("${r.hostName} 正在专注 · 剩 ${FocusEngine.clock(r.hostRemainSec)}${if (r.hostEnforced) " · 强制模式" else ""}", "${r.hostName} is focusing · ${FocusEngine.clock(r.hostRemainSec)} left${if (r.hostEnforced) " · Enforced" else ""}")
            else AppLang.t("${r.hostName} 的房间空闲中", "${r.hostName}'s room is idle")
            Text(hostLine, fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Teal)
            Spacer(Modifier.height(6.dp))
            r.participants.forEach { p ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(14.dp)).background(Paper).padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.size(27.dp).clip(CircleShape).background(Teal.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                        Text(p.name.take(1), fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Teal)
                    }
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(p.name + if (p.source == "web") AppLang.t(" · 网页", " · web") else "", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink, maxLines = 1)
                        Text(AppLang.t("Lv.${p.level} · 累计 ${p.minutes} 分钟", "Lv.${p.level} · ${p.minutes} min total") + if (p.taskTitle.isNotBlank()) " · ${p.taskTitle}" else "", fontFamily = Sans, fontSize = 10.sp, color = InkSoft, maxLines = 1)
                    }
                    Box(Modifier.clip(RoundedCornerShape(50)).background(if (p.focusing) Lime else PaperDeep).padding(horizontal = 8.dp, vertical = 4.dp)) {
                        Text(if (p.focusing) AppLang.t("专注中", "Focusing") else AppLang.t("在线", "Online"), fontFamily = Sans, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = if (p.focusing) OnLime else InkSoft)
                    }
                }
            }
        }
    }
}

private fun townPalColor(skin: String): Long = when (skin) {
    "sakura" -> 0xFFBFDCA6; "dusk" -> 0xFF6E9E72; "snow" -> 0xFFDCE7EC; else -> 0xFF86C365
}

private fun workshopItemEn(id: String): String = when (id) {
    "pen_holder" -> "Pine pen pot"; "stool" -> "Low wooden stool"; "book_rack" -> "Bamboo bookshelf"; "tool_wall" -> "Tool wall"
    "clay_cup" -> "Rustic clay cup"; "tea_pot" -> "Small teapot"; "glaze_vase" -> "Kiln-glaze vase"; "tile" -> "Hand-painted tile"
    "loom" -> "Mini loom"; "bookmark" -> "Tassel bookmark"; "lamp" -> "Paper-shade lamp"; "curtain" -> "Linen door curtain"
    "ink_bottle" -> "Brass ink bottle"; "gear_clock" -> "Gear clock"; "music_box" -> "Music box"
    "sand_glass" -> "Starlit hourglass"; "star_atlas" -> "Spinning star atlas"; "lamp_long" -> "Ever-burning lamp"
    else -> "Craft"
}

private fun workshopItemDescEn(id: String): String = when (id) {
    "pen_holder" -> "A little pot nailed from offcuts"; "stool" -> "The first piece you build here"; "book_rack" -> "Two shelves for three textbooks"; "tool_wall" -> "Chisels, saw and tape each in place"
    "clay_cup" -> "First throw on the wheel, slightly crooked"; "tea_pot" -> "Warmed once in the kiln fire"; "glaze_vase" -> "Color only revealed when the kiln opens"; "tile" -> "A patterned tile for the windowsill"
    "loom" -> "An afternoon passes between warp and weft"; "bookmark" -> "Clipped in page 74 of Probability"; "lamp" -> "Light it and the desk corner warms up"; "curtain" -> "Keeps out hallway light and noise"
    "ink_bottle" -> "Writers always need a fitting little bottle"; "gear_clock" -> "Chimes once an hour, quietly"; "music_box" -> "Wind it up for an old tune"
    "sand_glass" -> "Sand mixed with a little glow powder"; "star_atlas" -> "Give back the nights beyond the timetable"; "lamp_long" -> "For every finals week still burning midnight oil"
    else -> ""
}

/** 会议 / 固定时间日程（例如「周六晚 7 点组会」「周天 7–9 点考试」）不进入专注抽签池。 */
private fun isScheduledEvent(t: com.zhaoxi.app.data.TaskItem): Boolean {
    if (t.type == TaskType.MEETING || t.type == TaskType.EXAM) return true
    return t.time != null && !t.isDeadline
}


private data class TownLifeRow(val icon: String, val title: String, val sub: String, val btn: String, val enabled: Boolean, val action: (() -> Unit)?)

/** v2.6：小镇生活面板 —— 食堂/咖啡馆点单、菜摊粮铺买食材、灶台做菜、吃饭、背包。 */
@Composable
private fun TownLifeDialog(mode: String, state: ZhaoxiState, agents: TownAgents, onDismiss: () -> Unit, onAction: () -> Unit, onBanner: (String) -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var ver by remember { mutableStateOf(0) }
    var workClean by remember { mutableStateOf(0) }
    var eatFx by remember { mutableStateOf<Triple<String, String, String>?>(null) }
    val tick = ver
    val coins = state.data.focus.coins
    val workPrefs = remember { ctx.getSharedPreferences("zhaoxi_work", Context.MODE_PRIVATE) }
    val todayWork = LocalDate.now().toString()
    val workDoneToday = if (workPrefs.getString("date", "") == todayWork) workPrefs.getInt("count", 0) else 0
    val full = com.zhaoxi.app.town.TownLife.fullnessNow(ctx)
    val bagN = agents.bagList().sumOf { it.second }
    val title = when (mode) {
        "cafe" -> AppLang.t("咖啡馆 · 点单", "Café · order")
        "canteen" -> AppLang.t("食堂 · 今日菜单", "Canteen · today’s menu")
        "work" -> AppLang.t("食堂后厨 · 帮工洗盘子", "Canteen kitchen · wash dishes")
        "cook" -> AppLang.t("灶台 · 做点吃的", "Stove · cook")
        "eat" -> AppLang.t("吃点东西", "Eat something")
        "bag" -> AppLang.t("背包", "Bag")
        "market_veg" -> AppLang.t("菜摊 · 买点时令菜", "Veg stall")
        "market_store" -> AppLang.t("粮肉铺 · 买米面蛋肉", "Grain & meat stall")
        else -> AppLang.t("小镇生活", "Town life")
    }
    fun buyAction(itemId: String, price: Int): () -> Unit = {
        if (state.spendTownCoins(price)) {
            agents.addItem(itemId, 1); ver++; onAction()
            val nm = com.zhaoxi.app.town.itemOf(itemId)
            onBanner(AppLang.t("买了${nm.zh}放进背包（${nm.zh} +1）", "Bought ${nm.en}. +1"))
        } else onBanner(AppLang.t("工分不够（需要 $price 工分）——先去专注赚一点吧", "Not enough coins (need $price) — earn some by focusing"))
    }
    fun menuRow(e: com.zhaoxi.app.town.TownMenuEntry): TownLifeRow {
        val it = com.zhaoxi.app.town.itemOf(e.id)
        val have = agents.bagCount(e.id)
        val meta = com.zhaoxi.app.town.TOWN_EAT[e.id]
        return TownLifeRow(it.glyph, it.zh + if (have > 0) " ×$have" else "",
            "${e.price} 工分" + if (meta != null) " · 饱腹 +${meta.full}" else "", "${e.price} 工分", coins >= e.price, buyAction(e.id, e.price))
    }
    val rows: List<TownLifeRow> = when (mode) {
        "cafe" -> com.zhaoxi.app.town.TOWN_CAFE_MENU.map { menuRow(it) }
        "canteen" -> com.zhaoxi.app.town.TOWN_CANTEEN_MENU.map { menuRow(it) }
        "market_veg", "market_store" -> {
            val key = if (mode == "market_veg") "veg" else "store"
            (com.zhaoxi.app.town.TOWN_MARKET[key] ?: emptyList()).map { pair ->
                val id = pair.first; val price = pair.second
                val it = com.zhaoxi.app.town.itemOf(id)
                TownLifeRow(it.glyph, it.zh + " · 已有 ×${agents.bagCount(id)}", "$price 工分", "$price 工分", coins >= price, buyAction(id, price))
            }
        }
        "cook" -> com.zhaoxi.app.town.TOWN_RECIPES.map { r ->
            val ok = agents.canCook(r)
            val need = r.need.joinToString(" + ") { "${com.zhaoxi.app.town.itemOf(it.first).zh} ${agents.bagCount(it.first)}/${it.second}" }
            TownLifeRow(r.glyph, r.zh, need, AppLang.t("下锅", "Cook"), ok) {
                val line = agents.cook(r.id, System.currentTimeMillis())
                ver++; onAction(); onBanner(AppLang.t(line.zh, line.en))
            }
        }
        "eat", "bag" -> agents.bagList()
            .filter { mode == "bag" || com.zhaoxi.app.town.TOWN_EAT.containsKey(it.first.id) }
            .map { pair ->
                val it = pair.first; val cnt = pair.second
                val meta = com.zhaoxi.app.town.TOWN_EAT[it.id]
                if (meta != null) {
                    TownLifeRow(it.glyph, "${it.zh} ×$cnt", "饱腹 +${meta.full} · 经验 +${meta.exp}", AppLang.t("吃掉", "Eat"), true) {
                        if (agents.eatItem(it.id) != null) {
                            com.zhaoxi.app.town.TownLife.addFullness(ctx, meta.full)
                            state.addPetExp((meta.exp * 0.8f).toInt())
                            com.zhaoxi.app.audio.Sfx.play(ctx, "eat")
                            ver++; onAction(); eatFx = Triple(it.glyph, it.zh, meta.lineZh)
                            onBanner(AppLang.t("吃掉了${it.zh}：${meta.lineZh}（饱腹 +${meta.full}）", "Ate ${it.en}: ${meta.lineEn} (fullness +${meta.full})"))
                        }
                    }
                } else {
                    TownLifeRow(it.glyph, "${it.zh} ×$cnt", AppLang.t("食材 / 材料", "Ingredient / material"), "", false, null)
                }
            }
        else -> emptyList()
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardWhite, shape = RoundedCornerShape(28.dp),
        title = { Text(title, fontFamily = Sans, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("💰 $coins 工分 · 饱腹 $full% · 🎒 $bagN 件", fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft)
                if (mode == "work") {
                    val maxShifts = 5; val cleanedShift = workClean
                    Text(
                        if (workDoneToday >= maxShifts) AppLang.t("今天已经帮了 5 次厨，阿姨让你歇会儿，明天再来。", "5 shifts done today — take a rest, come back tomorrow.")
                        else AppLang.t("把 5 个盘子刷干净领 10 工分，每天最多 5 次。点发光的盘子刷一下。", "Scrub 5 plates for 10 coins, up to 5 shifts a day. Tap the glowing plate."),
                        fontFamily = Sans, fontSize = 11.sp, lineHeight = 17.sp, color = InkSoft
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(AppLang.t("已刷干净 $cleanedShift/5 · 今日已帮工 $workDoneToday/$maxShifts", "Cleaned $cleanedShift/5 · shifts $workDoneToday/$maxShifts"), fontFamily = Sans, fontSize = 10.5.sp, color = InkFaint)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        repeat(5) { i ->
                            val cleaned = i < cleanedShift
                            val active = i == cleanedShift && workDoneToday < maxShifts
                            Box(
                                Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(14.dp))
                                    .background(when { cleaned -> TealSoft; active -> Lime.copy(alpha = 0.35f); else -> Paper })
                                    .border(1.dp, if (active) Lime else Line, RoundedCornerShape(14.dp))
                                    .clickable(enabled = active) {
                                        com.zhaoxi.app.audio.Sfx.play(ctx, "work")
                                        val nc = workClean + 1
                                        workClean = nc
                                        if (nc >= 5) {
                                            val today = todayWork
                                            workPrefs.edit().putString("date", today).putInt("count", workDoneToday + 1).apply()
                                            state.addTownCoins(10)
                                            com.zhaoxi.app.audio.Sfx.play(ctx, "coin")
                                            onBanner(AppLang.t("盘子全部刷干净啦，阿姨给了 10 工分！", "All plates clean — the cook hands you 10 coins!"))
                                            workClean = 0; ver++; onAction()
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) { Text(if (cleaned) "✨" else "🍽", fontFamily = Sans, fontSize = 23.sp) }
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(AppLang.t("每刷完一轮工分 +10；盘子越洗越亮，食堂的饭也更香。", "Finish all 5 for +10 coins."), fontFamily = Sans, fontSize = 10.sp, color = InkFaint)
                } else if (rows.isEmpty()) {
                    if (tick < 0) Text("", fontSize = 1.sp)
                    Text(AppLang.t("这里暂时没有可操作的东西：去集市买菜、食堂打饭，或回家在灶台做菜。", "Nothing here yet — buy ingredients at the stalls, order at the canteen, or cook at home."), fontFamily = Sans, fontSize = 11.5.sp, color = InkFaint)
                } else {
                    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(rows.size) { i ->
                            val r = rows[i]
                            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Paper).padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(r.icon, fontFamily = Sans, fontSize = 16.sp)
                                Spacer(Modifier.width(8.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(r.title, fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink)
                                    if (r.sub.isNotBlank()) Text(r.sub, fontFamily = Sans, fontSize = 9.5.sp, color = InkFaint, maxLines = 2)
                                }
                                if (r.action != null) {
                                    Box(Modifier.clip(RoundedCornerShape(50)).background(if (r.enabled) Lime else PaperDeep).clickable(enabled = r.enabled) { r.action.invoke() }.padding(horizontal = 10.dp, vertical = 6.dp)) {
                                        Text(r.btn, fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = if (r.enabled) OnLime else InkFaint)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Box(Modifier.clip(RoundedCornerShape(50)).background(InkSolid).clickable { onDismiss() }.padding(horizontal = 16.dp, vertical = 9.dp)) {
                Text(AppLang.t("关闭", "Close"), fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Lime)
            }
        }
    )
    eatFx?.let { fx ->
        LaunchedEffect(fx) { kotlinx.coroutines.delay(1300); eatFx = null }
        AnimatedAppDialog(onDismissRequest = {}, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            EatFxCard(glyph = fx.first, name = fx.second, line = fx.third, modifier = Modifier.padding(horizontal = 40.dp))
        }
    }
}

/** v2.7：安卓端吃饭动画 —— 筷子夹起、一口一口咬、进度条消化。 */
@Composable
private fun EatFxCard(glyph: String, name: String, line: String, modifier: Modifier = Modifier) {
    var bite by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(200); bite = (bite + 1) % 3 } }
    val scale by androidx.compose.animation.core.animateFloatAsState(if (bite == 1) 1.14f else 1f, androidx.compose.animation.core.tween(160), label = "eatBite")
    val prog by androidx.compose.animation.core.animateFloatAsState(((bite + 1) / 3f).coerceIn(0.1f, 1f), androidx.compose.animation.core.tween(280), label = "eatProg")
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(CardWhite).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(if (bite == 0) "🥢" else "🍚", fontFamily = Sans, fontSize = 24.sp)
        Spacer(Modifier.height(2.dp))
        Text(glyph, fontFamily = Sans, fontSize = if (bite == 1) 58.sp else 52.sp)
        Spacer(Modifier.height(4.dp))
        Text(name, fontFamily = Sans, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Ink)
        Spacer(Modifier.height(4.dp))
        Text(listOf(AppLang.t("咬一口…", "Take a bite…"), AppLang.t("嚼一嚼…", "Chew…"), AppLang.t("咽下去了，暖暖的。", "Swallowed — warm and cozy."))[bite], fontFamily = Sans, fontSize = 11.5.sp, color = InkSoft)
        Spacer(Modifier.height(10.dp))
        Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(99.dp)).background(PaperDeep)) {
            Box(Modifier.fillMaxWidth(prog).height(8.dp).clip(RoundedCornerShape(99.dp)).background(Lime))
        }
        Spacer(Modifier.height(6.dp))
        Text(AppLang.t("正在消化… $line", "Digesting… $line"), fontFamily = Sans, fontSize = 10.sp, color = InkFaint, maxLines = 2)
    }
}
