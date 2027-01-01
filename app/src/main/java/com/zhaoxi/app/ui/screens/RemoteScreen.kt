package com.zhaoxi.app.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.zhaoxi.app.remote.RemoteAccessibilityService
import com.zhaoxi.app.remote.RemoteClient
import com.zhaoxi.app.remote.RemoteControlService
import com.zhaoxi.app.remote.RemoteProtocol
import com.zhaoxi.app.remote.RemoteServerState
import com.zhaoxi.app.remote.TrackpadEngine
import com.zhaoxi.app.remote.lanIpv4
import com.zhaoxi.app.remote.remoteDeviceName
import com.zhaoxi.app.ui.AppLang
import com.zhaoxi.app.ui.components.Text
import com.zhaoxi.app.ui.components.blockTouches
import com.zhaoxi.app.ui.theme.CardWhite
import com.zhaoxi.app.ui.theme.Coral
import com.zhaoxi.app.ui.theme.CoralSoft
import com.zhaoxi.app.ui.theme.Display
import com.zhaoxi.app.ui.theme.Ink
import com.zhaoxi.app.ui.theme.InkFaint
import com.zhaoxi.app.ui.theme.InkSoft
import com.zhaoxi.app.ui.theme.InkSolid
import com.zhaoxi.app.ui.theme.Lime
import com.zhaoxi.app.ui.theme.Line
import com.zhaoxi.app.ui.theme.OnLime
import com.zhaoxi.app.ui.theme.Paper
import com.zhaoxi.app.ui.theme.PaperDeep
import com.zhaoxi.app.ui.theme.Sans
import com.zhaoxi.app.ui.theme.Teal
import com.zhaoxi.app.ui.theme.TealSoft
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * v2.7.6 · 手机远控：两台装了朝夕的手机，一台当翻页笔与触控板（控制端），另一台执行（被控端）。
 * 同一 Wi-Fi / 热点下局域网直连（UDP 广播发现 + TCP），也支持已配对的蓝牙设备；每次开启随机 4 位配对码。
 */
@Composable
fun RemoteScreen(
    initialTab: Int = 0,
    onClose: () -> Unit,
    onBanner: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var tab by rememberSaveable { mutableIntStateOf(initialTab) }
    LaunchedEffect(initialTab) { if (initialTab != 0) tab = initialTab }
    val context = LocalContext.current
    // v2.8.0：客户端与配对码提升到页面级，切到「传文件」不会断开远控连接
    val client = remember { RemoteClient(context.applicationContext) }
    var pin by rememberSaveable { mutableStateOf("") }
    DisposableEffect(Unit) {
        // 控制端文件服务在任何 Tab 都要能用当前配对码校验对端发来的文件
        com.zhaoxi.app.remote.RemoteFileTransfer.pinProvider = { pin.ifBlank { RemoteServerState.pin } }
        com.zhaoxi.app.remote.RemoteFileTransfer.selfName = { remoteDeviceName() }
        onDispose {
            client.onClosed = null
            client.onReply = null
            client.onHeartbeatTimeout = null
            runCatching { client.close() }
        }
    }

    Column(
        modifier = modifier.fillMaxSize().background(Paper).statusBarsPadding().blockTouches()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.size(38.dp).clip(CircleShape).background(CardWhite).border(1.dp, Line, CircleShape)
                    .clickable(onClick = onClose),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.ArrowBack, AppLang.t("返回", "Back"), tint = Ink, modifier = Modifier.size(19.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(AppLang.t("手机远控", "Phone remote"), fontFamily = Sans, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Ink)
                Text(
                    AppLang.t("同一 Wi-Fi / 热点 / 蓝牙：触控板远控 + 照片/视频/文档双端互传", "Same Wi-Fi / hotspot / Bluetooth: trackpad remote + two-way photo / video / file transfer"),
                    fontFamily = Sans, fontSize = 11.5.sp, color = InkSoft, maxLines = 2
                )
            }
        }
        Spacer(Modifier.height(11.dp))
        Row(
            modifier = Modifier.padding(horizontal = 18.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp))
                .background(PaperDeep).padding(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf(
                Triple(Icons.Rounded.TouchApp, AppLang.t("控制别人", "Control"), AppLang.t("翻页笔 + 触控板", "Clicker + trackpad")),
                Triple(Icons.Rounded.Send, AppLang.t("被控端", "Be controlled"), AppLang.t("让另一台控制本机", "Let another phone drive")),
                Triple(Icons.Rounded.FolderOpen, AppLang.t("传文件", "Files"), AppLang.t("附近设备 · 免配对", "Nearby · no PIN"))
            ).forEachIndexed { idx, (icon, title, sub) ->
                val on = tab == idx
                Row(
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                        .background(if (on) InkSolid else Color.Transparent)
                        .clickable { tab = idx }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(icon, null, tint = if (on) Lime else InkSoft, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(6.dp))
                    Column {
                        Text(title, fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = if (on) Lime else Ink)
                        Text(sub, fontFamily = Sans, fontSize = 8.5.sp, color = if (on) Color.White.copy(alpha = 0.68f) else InkFaint, maxLines = 1)
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        when (tab) {
            0 -> ControllerPane(client = client, pin = pin, onPin = { pin = it }, onBanner = onBanner,
                modifier = Modifier.weight(1f).navigationBarsPadding())
            1 -> TargetPane(onBanner = onBanner, modifier = Modifier.weight(1f).navigationBarsPadding())
            else -> NearbySharePane(client = client, pin = pin, onBanner = onBanner,
                modifier = Modifier.weight(1f).navigationBarsPadding())
        }
    }
    // 接收确认弹窗挂在页面根部：在「传文件 / 控制别人 / 被控端」任意页签都能弹出接收或拒绝
    NearbyPromptHost(onBanner)
}

// ====================================================================== 控制端

@Composable
private fun ControllerPane(
    client: RemoteClient,
    pin: String,
    onPin: (String) -> Unit,
    onBanner: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val main = remember { android.os.Handler(android.os.Looper.getMainLooper()) }
    val haptics = LocalHapticFeedback.current

    var connectedName by remember { mutableStateOf<String?>(null) }
    var accOn by remember { mutableStateOf(true) }
    var devices by remember { mutableStateOf<List<RemoteProtocol.Discovered>>(emptyList()) }
    var btDevices by remember { mutableStateOf<List<Pair<String, android.bluetooth.BluetoothDevice>>>(emptyList()) }
    var scanning by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var manual by rememberSaveable { mutableStateOf("") }
    var cursorX by remember { mutableFloatStateOf(0.5f) }
    var cursorY by remember { mutableFloatStateOf(0.5f) }
    // 触控板点击状态：单击延后 235ms 发出，期间来第二击就改成双击（与电脑触控板一致）
    var lastTapAt by remember { mutableLongStateOf(0L) }
    var pendingTapJob by remember { mutableStateOf<Job?>(null) }
    // 被控端回执里最近一次失败原因（相同错误 2.5 秒内不重复弹）
    var lastErrCode by remember { mutableStateOf("") }
    var lastErrAt by remember { mutableLongStateOf(0L) }

    DisposableEffect(Unit) {
        onDispose { runCatching { pendingTapJob?.cancel() } }
    }

    fun errorText(err: String): String = when (err) {
        "PIN" -> AppLang.t("配对码不对：看一眼被控端屏幕上显示的 4 位数字", "Wrong pairing code — check the 4 digits on the controlled phone")
        "NO_REPLY", "BAD_REPLY", "CONNECT_FAILED", "NO_ACCESSIBILITY" ->
            AppLang.t("连不上：确认两台在同一 Wi-Fi / 热点、被控端已开启「接受远控」", "Can't connect — check both are on the same Wi-Fi / hotspot and the target is accepting remote control")
        "BUSY" -> AppLang.t("被控端正忙，稍后再试", "The target is busy, try again")
        else -> AppLang.t("连接失败：$err", "Failed: $err")
    }

    /** 被控端回执 ERR 的原因 → 给人看的中文 / 英文说明。 */
    fun replyText(code: String): String = when (code) {
        RemoteProtocol.ERR_LOCKED ->
            AppLang.t("被控端已锁屏或息屏：点亮并解锁对方手机再试（连接期间被控端会自动保持亮屏）", "The controlled phone is locked or asleep — wake and unlock it (it stays awake while connected)")
        RemoteProtocol.ERR_NO_ACCESSIBILITY ->
            AppLang.t("被控端无障碍服务被系统关掉了：到被控端「手机远控 → 被控端」重新开启「朝夕远控」", "Accessibility was turned off on the controlled phone — re-enable Zhaoxi Remote there")
        RemoteProtocol.ERR_CANCELLED ->
            AppLang.t("被控端取消了这次手势：对方屏幕正被手指触碰，或另一个手势还没结束，稍后再试", "The gesture was cancelled — the controlled screen is being touched, or another gesture is still running")
        RemoteProtocol.ERR_TIMEOUT ->
            AppLang.t("被控端手势超时：对方可能卡住、息屏或无障碍失效", "Gesture timed out on the controlled phone — it may be stuck, asleep, or Accessibility stopped")
        RemoteProtocol.ERR_GESTURE ->
            AppLang.t("被控端拒绝了这次操作：确认无障碍服务「朝夕远控」仍开启，且屏幕没有锁", "The controlled phone rejected the action — check Accessibility is on and the screen is unlocked")
        "HEARTBEAT" ->
            AppLang.t("连接心跳超时：对方可能切后台被系统冻结或断网，已自动断开，请重新连接（跨品牌 / 平板建议连同一热点）", "Connection heartbeat timed out — the other device may have been frozen in the background or lost network; reconnected automatically on disconnect")
        else -> AppLang.t("被控端返回：$code", "Controlled phone replied: $code")
    }

    fun bindClosed() {
        client.onHeartbeatTimeout = {
            main.post { onBanner(replyText("HEARTBEAT")) }
        }
        client.onClosed = {
            main.post {
                pendingTapJob?.cancel()
                pendingTapJob = null
                connectedName = null
                status = AppLang.t("连接已断开", "Disconnected")
            }
        }
        client.onReply = { line ->
            main.post {
                val t = line.trim()
                if (t.startsWith("ERR")) {
                    val code = RemoteProtocol.errCode(t).ifBlank { t }
                    if (code == RemoteProtocol.ERR_NO_ACCESSIBILITY) accOn = false
                    val now = System.currentTimeMillis()
                    if (code != lastErrCode || now - lastErrAt > 2500L) {
                        lastErrCode = code
                        lastErrAt = now
                        onBanner(replyText(code))
                    }
                } else if (t.startsWith("OK")) {
                    // 能拿到 OK 说明被控端无障碍确实在跑（被关掉后重新打开也能自动恢复提示）
                    if (!accOn) accOn = true
                }
            }
        }
    }

    val btPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        scope.launch {
            btDevices = withContext(Dispatchers.IO) { runCatching { client.bondedBtDevices() }.getOrDefault(emptyList()) }
            if (!granted) onBanner(AppLang.t("没有蓝牙权限：只能用同一 Wi-Fi / 热点连接", "No Bluetooth permission — Wi-Fi / hotspot only"))
            else if (btDevices.isEmpty()) onBanner(AppLang.t("蓝牙已授权，但没有已配对设备：先在系统设置里蓝牙配对两台手机", "Bluetooth allowed, but no paired devices — pair both phones in system settings first"))
        }
    }

    fun loadBt(ask: Boolean) {
        scope.launch {
            btDevices = withContext(Dispatchers.IO) { runCatching { client.bondedBtDevices() }.getOrDefault(emptyList()) }
            if (ask && btDevices.isEmpty() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
            ) {
                btPermLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
            }
        }
    }

    fun scan() {
        if (scanning) return
        scanning = true
        status = AppLang.t("正在搜索同一 Wi-Fi / 热点下的设备…", "Searching devices on the same Wi-Fi / hotspot…")
        scope.launch {
            val list = withContext(Dispatchers.IO) { runCatching { client.discover() }.getOrDefault(emptyList()) }
            devices = list
            scanning = false
            status = if (list.isEmpty()) {
                AppLang.t("没有搜到：确认另一台已开启「被控端」并连着同一 Wi-Fi 或热点；也可以手动填对方 IP", "Nothing found — make sure the other phone is accepting remote control on the same Wi-Fi/hotspot, or enter its IP below")
            } else {
                AppLang.t("找到 ${list.size} 台设备，点一下连接", "Found ${list.size} device(s) — tap to connect")
            }
        }
    }

    fun connectLan(host: String, port: Int) {
        val p = RemoteProtocol.pin4(pin)
        if (p.length != 4) {
            onBanner(AppLang.t("先输入被控端屏幕上显示的 4 位配对码", "Enter the 4-digit pairing code shown on the controlled phone"))
            return
        }
        status = AppLang.t("正在连接 $host:$port…", "Connecting to $host:$port…")
        scope.launch {
            client.onClosed = null
            val r = withContext(Dispatchers.IO) { client.connectLan(host, port, p, remoteDeviceName()) }
            if (r.ok) {
                connectedName = r.peerName
                accOn = r.accessibility
                client.peerHost = host.trim()
                client.peerBt = null
                status = ""
                cursorX = 0.5f
                cursorY = 0.5f
                bindClosed()
            } else {
                status = errorText(r.error)
            }
        }
    }

    fun connectBt(dev: android.bluetooth.BluetoothDevice, label: String) {
        val p = RemoteProtocol.pin4(pin)
        if (p.length != 4) {
            onBanner(AppLang.t("先输入被控端屏幕上显示的 4 位配对码", "Enter the 4-digit pairing code shown on the controlled phone"))
            return
        }
        status = AppLang.t("正在通过蓝牙连接 $label…", "Connecting to $label over Bluetooth…")
        scope.launch {
            client.onClosed = null
            val r = withContext(Dispatchers.IO) { client.connectBt(dev, p, remoteDeviceName()) }
            if (r.ok) {
                connectedName = r.peerName
                accOn = r.accessibility
                client.peerBt = dev
                client.peerHost = ""
                status = ""
                cursorX = 0.5f
                cursorY = 0.5f
                bindClosed()
            } else {
                status = errorText(r.error)
            }
        }
    }

    LaunchedEffect(Unit) {
        loadBt(false)
        scan()
    }

    // 触控板手势引擎（纯逻辑在 remote/TrackpadEngine，这里注入 UI 状态与连接）
    val engine = remember { TrackpadEngine() }

    fun tapFeedback() {
        runCatching { haptics.performHapticFeedback(HapticFeedbackType.LongPress) }
    }

    fun tapClick() {
        // 单击延后 270ms 发出：期间来第二击就取消单击改发双击（同笔记本触控板）
        val nowMs = System.currentTimeMillis()
        val pending = pendingTapJob
        if (pending != null && pending.isActive && nowMs - lastTapAt < 270L) {
            pending.cancel()
            pendingTapJob = null
            lastTapAt = 0L
            client.send(RemoteProtocol.moveCmd(cursorX, cursorY))
            client.send(RemoteProtocol.CMD_DOUBLE)
            tapFeedback()
        } else {
            lastTapAt = nowMs
            pendingTapJob = scope.launch {
                delay(270)
                client.send(RemoteProtocol.moveCmd(cursorX, cursorY))
                client.send(RemoteProtocol.CMD_CLICK)
                pendingTapJob = null
            }
        }
    }

    if (connectedName != null) {
        // ------------------------------------------------------------ 已连接：触控板 + 翻页笔
        Column(modifier.fillMaxSize().padding(horizontal = 18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CardWhite)
                    .border(1.dp, Line, RoundedCornerShape(20.dp)).padding(horizontal = 13.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(Teal))
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f).clickable { onBanner(client.diagnostics()) }) {
                    Text(
                        AppLang.t("已连接：$connectedName", "Connected: $connectedName"),
                        fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        AppLang.t("轻点左键 · 长按按住可拖动 · 双指轻点右键 · 双指滑动滑动/缩放 · 三指上滑多任务/下滑桌面", "Tap = click · hold then drag · 2-finger tap = right click · 2-finger swipe / pinch · 3 fingers: up recents, down home"),
                        fontFamily = Sans, fontSize = 10.sp, color = InkSoft, maxLines = 2, overflow = TextOverflow.Ellipsis
                    )
                }
                Box(
                    Modifier.clip(RoundedCornerShape(50)).background(PaperDeep).clickable {
                        client.onClosed = null
                        client.close()
                        connectedName = null
                        status = AppLang.t("已断开", "Disconnected")
                    }.padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Text(AppLang.t("断开", "Disconnect"), fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Ink)
                }
            }
            if (!accOn) {
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(CoralSoft)
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.WarningAmber, null, tint = Coral, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(7.dp))
                    Text(
                        AppLang.t("被控端还没开启「无障碍服务」，翻页和点击暂时不会生效：到被控端「手机远控 → 被控端」点「去开启无障碍服务」。", "Accessibility is off on the controlled phone, so flips and taps won't take effect yet: enable it under Phone remote → Be controlled there."),
                        fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, color = com.zhaoxi.app.ui.theme.CoralStrong, modifier = Modifier.weight(1f)
                    )
                }
            }
            Spacer(Modifier.height(10.dp))

            var padW by remember { mutableIntStateOf(1) }
            var padH by remember { mutableIntStateOf(1) }
            val padShape = RoundedCornerShape(28.dp)
            Box(
                modifier = Modifier.fillMaxWidth().weight(1f)
                    .shadow(7.dp, padShape, clip = false, ambientColor = Ink.copy(alpha = 0.05f), spotColor = Ink.copy(alpha = 0.07f))
                    .clip(padShape).background(CardWhite).border(1.dp, Line.copy(alpha = 0.8f), padShape)
                    .onSizeChanged {
                        padW = it.width.coerceAtLeast(1)
                        padH = it.height.coerceAtLeast(1)
                    }
                    .pointerInput(Unit) {
                        // 手势判定全部在 TrackpadEngine（纯逻辑、可单测）；这里只负责把触摸帧喂进去并执行指令
                        fun runResult(r: TrackpadEngine.Result) {
                            cursorX = engine.cursorX
                            cursorY = engine.cursorY
                            if (r.haptic) runCatching { haptics.performHapticFeedback(HapticFeedbackType.LongPress) }
                            for (c in r.cmds) {
                                if (c == TrackpadEngine.CMD_TAP) tapClick() else client.send(c)
                            }
                        }
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val pw = padW.toFloat().coerceAtLeast(1f)
                            val ph = padH.toFloat().coerceAtLeast(1f)
                            engine.padW = pw
                            engine.padH = ph
                            // 平板横屏 / 大屏：短边统一基准，避免纵向灵敏度被放大数倍
                            engine.uniformScale = pw > ph * 1.35f

                            if (down.type == PointerType.Mouse) {
                                // 华为平板「电脑模式」/ 外接鼠标：PointerType.Mouse 走鼠标分支，
                                // 左键单击=单击、按住拖动=press+drag+drop、右键=右键、滚轮=滚动
                                val start = down.position
                                var last = down.position
                                var moved = false
                                var holding = false
                                try {
                                    while (true) {
                                        val ev = withTimeoutOrNull(30L) { awaitPointerEvent() } ?: continue
                                        val primary = ev.changes.firstOrNull { it.pressed }
                                        val scroll = primary?.scrollDelta ?: Offset.Zero
                                        if (scroll.x != 0f || scroll.y != 0f) {
                                            client.send(RemoteProtocol.scrollCmd(scroll.x / pw, scroll.y / ph))
                                            if (primary == null) continue
                                        }
                                        val cur = primary?.position ?: last
                                        val dx = cur.x - last.x
                                        val dy = cur.y - last.y
                                        last = cur
                                        if (kotlin.math.hypot(cur.x - start.x, cur.y - start.y) > viewConfiguration.touchSlop) moved = true
                                        val nx = (cursorX + dx / pw * TrackpadEngine.SENSITIVITY).coerceIn(0f, 1f)
                                        val ny = (cursorY + dy / ph * TrackpadEngine.SENSITIVITY).coerceIn(0f, 1f)
                                        cursorX = nx
                                        cursorY = ny
                                        if (moved) {
                                            if (!holding) {
                                                holding = true
                                                client.send(RemoteProtocol.moveCmd(nx, ny))
                                                client.send(RemoteProtocol.CMD_PRESS)
                                            } else {
                                                client.send(RemoteProtocol.dragCmd(nx, ny))
                                            }
                                        } else {
                                            client.send(RemoteProtocol.moveCmd(nx, ny))
                                        }
                                        if (primary == null) break
                                    }
                                    if (holding) {
                                        client.send(RemoteProtocol.CMD_DROP)
                                    } else {
                                        tapClick()
                                    }
                                } catch (t: Throwable) {
                                    if (holding) client.send(RemoteProtocol.CMD_DROP)
                                }
                                return@awaitEachGesture
                            }

                            engine.begin(down.position.x, down.position.y, System.currentTimeMillis(), viewConfiguration.touchSlop)
                            try {
                                while (true) {
                                    val ev = withTimeoutOrNull(30L) { awaitPointerEvent() }
                                    val now = System.currentTimeMillis()
                                    if (ev == null) {
                                        runResult(engine.poll(now))
                                        continue
                                    }
                                    val pressed = ev.changes.filter { it.pressed }
                                    // 只有全部手指抬起才结束手势；平板偶发的 hover / 鼠标移动事件不会打断长按或捏合
                                    if (pressed.isEmpty()) break
                                    val pts = pressed.map { Triple(it.id.value.toInt(), it.position.x, it.position.y) }
                                    runResult(engine.frame(pts, now))
                                }
                                runResult(engine.end(System.currentTimeMillis()))
                                android.util.Log.d("ZhaoxiRemotePad", "up " + engine.debugState())
                            } finally {
                                // 手势被打断（系统手势 / 切后台）时补发 drop，避免被控端手指一直按着
                                if (engine.isHolding) {
                                    client.send(RemoteProtocol.CMD_DROP)
                                    engine.end(System.currentTimeMillis())
                                }
                            }
                        }
                    }
            ) {
                Column(
                    Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, bottom = 22.dp),
                    verticalArrangement = Arrangement.Bottom,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(Icons.Rounded.TouchApp, null, tint = InkFaint.copy(alpha = 0.55f), modifier = Modifier.size(26.dp))
                    Spacer(Modifier.height(5.dp))
                    Text(AppLang.t("触控板", "Trackpad"), fontFamily = Sans, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = InkSoft)
                    Spacer(Modifier.height(5.dp))
                    Text(
                        AppLang.t(
                            "单指滑动 移光标 · 轻点 左键 · 双击 双击 · 长按 按住（可继续拖动）\n双指轻点 右键 · 双指上下左右滑 滑动 · 双指捏合 放大缩小\n三指上滑 多任务后台 · 三指下滑 返回桌面 · 三指左滑 返回 · 三指右滑 通知栏\n右下角轻点 右键",
                            "1-finger drag moves cursor · tap left click · double-tap double click · hold = press, keep moving to drag\n2-finger tap right click · 2-finger swipe in any direction · pinch to zoom\n3 fingers: swipe up recents · swipe down home · left back · right notifications\nTap bottom-right corner = right click"
                        ),
                        fontFamily = Sans, fontSize = 9.5.sp, lineHeight = 14.sp, color = InkFaint, textAlign = TextAlign.Center
                    )
                }
                Canvas(Modifier.fillMaxSize()) {
                    val cx = size.width * cursorX
                    val cy = size.height * cursorY
                    drawCircle(color = Lime, radius = 9.dp.toPx(), center = Offset(cx, cy))
                    drawCircle(color = InkSolid, radius = 9.dp.toPx(), center = Offset(cx, cy), style = Stroke(width = 2.dp.toPx()))
                    drawCircle(color = InkSolid, radius = 2.5.dp.toPx(), center = Offset(cx, cy))
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                RemoteKey(AppLang.t("上一页", "Previous"), Icons.Rounded.KeyboardArrowUp, Modifier.weight(1f), big = true) {
                    client.send(RemoteProtocol.CMD_PREV)
                }
                RemoteKey(AppLang.t("下一页", "Next"), Icons.Rounded.KeyboardArrowDown, Modifier.weight(1f), big = true) {
                    client.send(RemoteProtocol.CMD_NEXT)
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RemoteKey(AppLang.t("返回", "Back"), null, Modifier.weight(1f)) { client.send(RemoteProtocol.CMD_BACK) }
                RemoteKey(AppLang.t("桌面", "Home"), null, Modifier.weight(1f)) { client.send(RemoteProtocol.CMD_HOME) }
                RemoteKey(AppLang.t("多任务", "Recents"), null, Modifier.weight(1f)) { client.send(RemoteProtocol.CMD_RECENTS) }
            }
            Spacer(Modifier.height(10.dp))
        }
    } else {
    // ------------------------------------------------------------ 未连接：配对码 + 发现 / 手动 / 蓝牙
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(bottom = 20.dp)
    ) {
        val shapeC = RoundedCornerShape(24.dp)
        Column(
            Modifier.fillMaxWidth().clip(shapeC).background(CardWhite).border(1.dp, Line.copy(alpha = 0.8f), shapeC).padding(14.dp)
        ) {
            Text(AppLang.t("先填配对码", "Pairing code first"), fontFamily = Sans, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Ink)
            Spacer(Modifier.height(2.dp))
            Text(
                AppLang.t("被控端点「开始接受远控」后会显示 4 位数字，填在这里再选设备连接。", "The controlled phone shows 4 digits once it starts accepting — enter them here, then pick a device."),
                fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, color = InkSoft
            )
            Spacer(Modifier.height(9.dp))
            OutlinedTextField(
                value = pin,
                onValueChange = { onPin(it.filter { ch -> ch.isDigit() }.take(4)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text(AppLang.t("4 位配对码", "4-digit code"), fontFamily = Sans, fontSize = 12.5.sp, color = InkFaint) },
                shape = RoundedCornerShape(14.dp),
                textStyle = androidx.compose.ui.text.TextStyle(
                    fontFamily = Display, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Ink, letterSpacing = 6.sp
                ),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = com.zhaoxi.app.ui.theme.Ink, unfocusedTextColor = com.zhaoxi.app.ui.theme.Ink, 
                    focusedBorderColor = Ink, unfocusedBorderColor = Line,
                    focusedContainerColor = Paper, unfocusedContainerColor = Paper, cursorColor = Coral
                )
            )
        }
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(AppLang.t("同一 Wi-Fi / 热点", "Same Wi-Fi / hotspot"), fontFamily = Sans, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Ink)
                Text(
                    if (status.isNotBlank()) status else AppLang.t("自动搜索开启了「被控端」的朝夕设备", "Finds Zhaoxi phones accepting remote control"),
                    fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft
                )
            }
            Box(
                Modifier.clip(RoundedCornerShape(50)).background(if (scanning) PaperDeep else InkSolid)
                    .clickable(enabled = !scanning) { scan() }.padding(horizontal = 13.dp, vertical = 8.dp)
            ) {
                Text(
                    if (scanning) AppLang.t("搜索中…", "Searching…") else AppLang.t("刷新", "Refresh"),
                    fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = if (scanning) InkSoft else Lime
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        devices.forEach { d ->
            DeviceRow(name = d.name, detail = "${d.host}:${d.port}") { connectLan(d.host, d.port) }
            Spacer(Modifier.height(6.dp))
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = manual,
                onValueChange = { manual = it.take(40) },
                modifier = Modifier.weight(1f),
                singleLine = true,
                placeholder = {
                    Text(
                        AppLang.t("或手动填 IP（如 192.168.43.1:47810）", "Or IP / IP:port (e.g. 192.168.43.1:47810)"),
                        fontFamily = Sans, fontSize = 11.sp, color = InkFaint
                    )
                },
                shape = RoundedCornerShape(14.dp),
                textStyle = androidx.compose.ui.text.TextStyle(fontFamily = Display, fontSize = 12.5.sp, color = Ink),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = com.zhaoxi.app.ui.theme.Ink, unfocusedTextColor = com.zhaoxi.app.ui.theme.Ink, 
                    focusedBorderColor = Ink, unfocusedBorderColor = Line,
                    focusedContainerColor = CardWhite, unfocusedContainerColor = CardWhite, cursorColor = Coral
                )
            )
            Box(
                Modifier.clip(RoundedCornerShape(50)).background(InkSolid).clickable {
                    val raw = manual.trim()
                    if (raw.isEmpty()) {
                        onBanner(AppLang.t("先填被控端显示的地址，例如 192.168.43.1:47810", "Enter the target address first, e.g. 192.168.43.1:47810"))
                    } else {
                        val host = raw.substringBefore(':').trim()
                        val port = raw.substringAfter(':', "").toIntOrNull()?.takeIf { it in 1..65535 } ?: RemoteProtocol.TCP_PORT
                        if (host.isNotEmpty()) connectLan(host, port)
                    }
                }.padding(horizontal = 14.dp, vertical = 11.dp)
            ) {
                Text(AppLang.t("连接", "Connect"), fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Lime)
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(AppLang.t("蓝牙（已配对设备）", "Bluetooth (paired)"), fontFamily = Sans, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Ink)
                Text(
                    AppLang.t("两台手机先在系统设置里蓝牙配对；不方便连 Wi-Fi 时用", "Pair both phones in system Bluetooth settings first — for when Wi-Fi isn't handy"),
                    fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft
                )
            }
            Box(
                Modifier.clip(RoundedCornerShape(50)).background(PaperDeep).clickable { loadBt(true) }
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(AppLang.t("刷新", "Refresh"), fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Ink)
            }
        }
        Spacer(Modifier.height(8.dp))
        if (btDevices.isEmpty()) {
            Text(
                AppLang.t("没有可用的已配对设备（需要系统蓝牙已开启并授予「附近设备」权限）", "No paired devices available (turn Bluetooth on and grant Nearby devices)"),
                fontFamily = Sans, fontSize = 10.5.sp, color = InkFaint
            )
        } else {
            btDevices.forEach { (name, dev) ->
                DeviceRow(name = name, detail = AppLang.t("蓝牙", "Bluetooth")) { connectBt(dev, name) }
                Spacer(Modifier.height(6.dp))
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            AppLang.t("小提示：把被控端切到 PPT / 抖音 / 文档后，这边「上一页 / 下一页」就是翻页或切换视频；触控板移动的是被控端屏幕上的圆点光标，轻点就在光标处点击。", "Tip: switch the controlled phone to slides / short video / docs; Previous / Next flips pages, and the trackpad moves an on-screen cursor and taps where it sits."),
            fontFamily = Sans, fontSize = 10.sp, lineHeight = 15.sp, color = InkFaint
        )
    }
    }
}

@Composable
private fun RemoteKey(
    label: String,
    icon: ImageVector?,
    modifier: Modifier = Modifier,
    big: Boolean = false,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(if (big) 22.dp else 16.dp)
    Row(
        modifier = modifier.clip(shape).background(if (big) InkSolid else CardWhite)
            .border(1.dp, if (big) Color.Transparent else Line, shape)
            .clickable(onClick = onClick)
            .padding(vertical = if (big) 15.dp else 11.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(icon, null, tint = if (big) Lime else InkSoft, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
        }
        Text(label, fontFamily = Sans, fontSize = if (big) 14.sp else 12.sp, fontWeight = FontWeight.Bold, color = if (big) Lime else Ink)
    }
}

@Composable
private fun DeviceRow(name: String, detail: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier = Modifier.fillMaxWidth().clip(shape).background(CardWhite).border(1.dp, Line.copy(alpha = 0.8f), shape)
            .clickable(onClick = onClick).padding(horizontal = 13.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(TealSoft),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.Send, null, tint = Teal, modifier = Modifier.size(17.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(name, fontFamily = Sans, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(detail, fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft, maxLines = 1)
        }
        Box(Modifier.clip(RoundedCornerShape(50)).background(InkSolid).padding(horizontal = 12.dp, vertical = 6.dp)) {
            Text(AppLang.t("连接", "Connect"), fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Lime)
        }
    }
}

// ====================================================================== 被控端

@Composable
private fun TargetPane(onBanner: (String) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var accOn by remember { mutableStateOf(RemoteAccessibilityService.connected()) }
    var ips by remember { mutableStateOf<List<String>>(emptyList()) }
    val running = RemoteServerState.running
    val connectedName = RemoteServerState.connectedName
    val pin = RemoteServerState.pin
    val port = RemoteServerState.port

    val btPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { _ ->
        RemoteControlService.start(context)
    }

    LaunchedEffect(Unit) {
        while (true) {
            accOn = RemoteAccessibilityService.connected()
            ips = lanIpv4()
            delay(1200)
        }
    }

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(bottom = 20.dp)
    ) {
        RemoteServerState.incomingNotice?.let { notice ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(TealSoft)
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Send, null, tint = Teal, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(7.dp))
                Text(
                    AppLang.t("对方正在发来文件：$notice", "Incoming file: $notice"),
                    fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Ink
                )
            }
            Spacer(Modifier.height(8.dp))
        }
        StepCard(
            index = "1",
            title = AppLang.t("开启无障碍服务（本机执行点击 / 滑动）", "Enable Accessibility (taps & swipes on this phone)"),
            done = accOn
        ) {
            Text(
                AppLang.t("被控端通过无障碍服务把翻页、光标和点击注入到任意 App（PPT / 抖音 / 文档）。它只注入动作，不读取屏幕文字、不收集任何内容。", "Accessibility lets this phone inject page flips, cursor moves and taps into any app (slides / short video / docs). It only injects actions — it never reads screen content."),
                fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, color = InkSoft
            )
            Spacer(Modifier.height(8.dp))
            if (accOn) {
                Text(AppLang.t("已开启 ✓", "Enabled ✓"), fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Teal)
            } else {
                Box(
                    Modifier.clip(RoundedCornerShape(50)).background(InkSolid).clickable {
                        runCatching {
                            context.startActivity(Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }
                        onBanner(AppLang.t("在无障碍列表里找到「朝夕远控」并打开，再回到朝夕", "Find Zhaoxi Remote in Accessibility, turn it on, then come back"))
                    }.padding(horizontal = 14.dp, vertical = 9.dp)
                ) {
                    Text(AppLang.t("去开启无障碍服务", "Open Accessibility settings"), fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Lime)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        StepCard(
            index = "2",
            title = AppLang.t("接受远控（会显示配对码，切到别的 App 也不断）", "Accept remote control (shows a pairing code, stays on in other apps)"),
            done = running
        ) {
            if (!running) {
                Text(
                    AppLang.t("开启后本机在后台等待同一 Wi-Fi / 热点（或已配对蓝牙）下的另一台朝夕连接；不用时回来点「停止」。", "Once on, this phone waits in the background for the other Zhaoxi on the same Wi-Fi/hotspot (or paired Bluetooth). Come back and stop it when done."),
                    fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, color = InkSoft
                )
                Spacer(Modifier.height(8.dp))
                Box(
                    Modifier.clip(RoundedCornerShape(50)).background(InkSolid).clickable {
                        val needPerm = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
                        if (needPerm) btPermLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT) else RemoteControlService.start(context)
                    }.padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Text(AppLang.t("开始接受远控", "Start accepting"), fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Lime)
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(AppLang.t("配对码", "Pairing code"), fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft)
                        Text(
                            pin.chunked(1).joinToString(" "),
                            fontFamily = Display, fontSize = 34.sp, fontWeight = FontWeight.Bold, color = Ink, letterSpacing = 2.sp
                        )
                    }
                    Box(
                        Modifier.clip(RoundedCornerShape(50)).background(CoralSoft).clickable { RemoteControlService.stop(context) }
                            .padding(horizontal = 14.dp, vertical = 9.dp)
                    ) {
                        Text(AppLang.t("停止", "Stop"), fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.CoralStrong)
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    if (connectedName != null) AppLang.t("已连接：$connectedName", "Connected: $connectedName")
                    else AppLang.t("等待另一台手机连接…", "Waiting for the other phone…"),
                    fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold,
                    color = if (connectedName != null) Teal else InkSoft
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    AppLang.t("在另一台手机：朝夕 → 我的 → 手机远控 → 控制别人。同一 Wi-Fi 下点本机名称即可；连不上就手动填地址：", "On the other phone: Zhaoxi → Me → Phone remote → Control. Tap this device on the same Wi-Fi, or enter the address below:"),
                    fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, color = InkSoft
                )
                Spacer(Modifier.height(4.dp))
                if (ips.isEmpty()) {
                    Text(
                        AppLang.t("没有检测到局域网地址：请先连上 Wi-Fi 或开热点", "No LAN address detected — connect to Wi-Fi or turn on a hotspot"),
                        fontFamily = Sans, fontSize = 11.sp, color = InkFaint
                    )
                } else {
                    ips.forEach { ip ->
                        Text("$ip:$port", fontFamily = Display, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink)
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    AppLang.t("现在可以切到 PPT / 抖音 / 文档。连接期间本机自动保持亮屏；如果手动按电源键锁了屏（有密码 / 指纹），请先解锁再让对方操作，控制端会提示「已锁屏」。", "You can now switch to slides / short video / docs. This phone stays awake while connected; if you lock it manually (PIN / fingerprint), unlock it first — the controller will say \"locked\"."),
                    fontFamily = Sans, fontSize = 10.sp, lineHeight = 14.sp, color = InkFaint
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CardWhite.copy(alpha = 0.7f))
                .border(1.dp, Line.copy(alpha = 0.7f), RoundedCornerShape(20.dp)).padding(13.dp)
        ) {
            Text(AppLang.t("连接方式与隐私", "How it connects & privacy"), fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink)
            Spacer(Modifier.height(3.dp))
            Text(
                AppLang.t(
                    "· 同一 Wi-Fi / 热点：局域网直连（TCP 47810，广播发现 UDP 47811），数据不出本网；\n· 蓝牙：两台手机先在系统设置里配对，走已配对蓝牙通道；\n· 每次开启随机生成 4 位配对码，控制端填对才能发指令；\n· 不经过任何服务器，不采集屏幕内容，只传「翻页 / 移动光标 / 点击 / 返回」这几条指令。",
                    "· Same Wi-Fi / hotspot: direct LAN (TCP 47810, UDP discovery 47811); nothing leaves your network.\n· Bluetooth: pair both phones in system settings first.\n· A random 4-digit code is required on every start.\n· No server, no screen capture — only next/prev, cursor move, tap and back/home commands are sent."
                ),
                fontFamily = Sans, fontSize = 10.sp, lineHeight = 15.sp, color = InkSoft
            )
        }
    }
}

@Composable
private fun StepCard(index: String, title: String, done: Boolean, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(CardWhite).border(1.dp, Line.copy(alpha = 0.8f), shape).padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(24.dp).clip(CircleShape).background(if (done) Lime else InkSolid),
                contentAlignment = Alignment.Center
            ) {
                Text(index, fontFamily = Display, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (done) OnLime else Lime)
            }
            Spacer(Modifier.width(8.dp))
            Text(title, fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        content()
    }
}
