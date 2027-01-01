package com.zhaoxi.app.ui.screens

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.zhaoxi.app.ui.components.AnimatedAppDialog
import com.zhaoxi.app.ui.components.Text
import com.zhaoxi.app.ui.theme.CardWhite
import com.zhaoxi.app.ui.theme.CoralBtn
import com.zhaoxi.app.ui.theme.CoralStrong
import com.zhaoxi.app.ui.theme.CoralSoft
import com.zhaoxi.app.ui.theme.Ink
import com.zhaoxi.app.ui.theme.InkFaint
import com.zhaoxi.app.ui.theme.InkSoft
import com.zhaoxi.app.ui.theme.Lime
import com.zhaoxi.app.ui.theme.Line
import com.zhaoxi.app.ui.theme.OnLime
import com.zhaoxi.app.ui.theme.Paper
import com.zhaoxi.app.ui.theme.PaperDeep
import com.zhaoxi.app.ui.theme.Sans
import com.zhaoxi.app.ui.theme.Teal
import com.zhaoxi.app.ui.theme.TealBtn
import com.zhaoxi.app.ui.theme.TealSoft
import com.zhaoxi.app.ui.theme.TealStrong
import com.zhaoxi.app.update.PackageHandoffEngine
import com.zhaoxi.app.update.PackageHandoffLogic
import com.zhaoxi.app.update.UpdateChecker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

private data class ReadyPkg(
    val file: File,
    val versionName: String,
    val sizeBytes: Long,
    val sha256: String,
    val fromLabel: String,
    val viaLabel: String
)

/**
 * 附近版本互传升级面板内容（纯普通 Column，可直接嵌入 LazyColumn item 或独立 Dialog 滚动容器，不嵌套 LazyColumn）：
 * - WiFi / 热点：自动发现高版本设备并排前，支持主动「拉取高版本包」与高版本方「推送给低版本设备」；
 * - 蓝牙 RFCOMM：无 WiFi/热点时，已配对设备间点对点互传安装包；
 * - 全程不访问云数据库或云存储，安装前四重安全校验（包名/大小与SHA-256/官方签名指纹/版本与ABI）。
 */
@Composable
fun PackageHandoffContent(
    onBanner: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val myVc = remember { PackageHandoffEngine.myVersionCode(ctx) }
    val myVn = remember { PackageHandoffEngine.myVersionName(ctx) }
    val myAbiLabel = remember { PackageHandoffEngine.localAbiSummary(ctx) }

    var httpPort by remember { mutableIntStateOf(0) }
    var localIps by remember { mutableStateOf(listOf<String>()) }
    var peers by remember { mutableStateOf(listOf<PackageHandoffLogic.HandoffMeta>()) }
    var manualIp by remember { mutableStateOf("") }
    var connectingManual by remember { mutableStateOf(false) }

    var busyPeerKey by remember { mutableStateOf("") }
    var progressPct by remember { mutableIntStateOf(0) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var statusIsErr by remember { mutableStateOf(false) }
    var readyPkg by remember { mutableStateOf<ReadyPkg?>(null) }
    var sharePct by remember { mutableStateOf<Float?>(null) }
    var btStatus by remember { mutableStateOf("未开启蓝牙监听（仅对方通过蓝牙主动拉取时才需开启）") }
    var btEnabledTick by remember { mutableIntStateOf(0) }
    var pairedList by remember { mutableStateOf(listOf<android.bluetooth.BluetoothDevice>()) }
    val mainHandler = remember { android.os.Handler(android.os.Looper.getMainLooper()) }

    fun say(msg: String, isErr: Boolean = false) {
        statusMsg = msg; statusIsErr = isErr
        onBanner(msg)
    }

    fun refreshPaired() {
        pairedList = PackageHandoffEngine.pairedBluetoothDevices(ctx)
        btEnabledTick++
    }

    val btPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        if (grants.values.any { it }) {
            refreshPaired()
            say("蓝牙权限已授予，可开始使用蓝牙互传安装包")
        } else {
            say("未授予蓝牙权限，蓝牙互传暂不可用（WiFi/热点互传不受影响）", true)
        }
    }

    fun requestBtPermIfNeeded(onGranted: () -> Unit) {
        if (PackageHandoffEngine.canUseBluetoothConnect(ctx)) {
            onGranted()
        } else if (Build.VERSION.SDK_INT >= 31) {
            btPermLauncher.launch(arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN))
        } else {
            onGranted()
        }
    }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            runCatching { httpPort = PackageHandoffEngine.start(ctx) }
                .onFailure { err ->
                    mainHandler.post { say("本机互传服务启动失败：${err.message}", true) }
                }
        }
        localIps = PackageHandoffEngine.localIpv4s()
        PackageHandoffEngine.onIncomingVerifiedApk = { file, meta ->
            mainHandler.post {
                readyPkg = ReadyPkg(file, meta.versionName.removePrefix("v"), meta.sizeBytes, meta.sha256, meta.deviceName, "对方推送")
                statusIsErr = false
                statusMsg = "收到 ${meta.deviceName} 推送的高版本安装包，签名与完整性校验均已通过，请点击下方「立即安装」"
            }
        }
        PackageHandoffEngine.onShareProgress = { p ->
            mainHandler.post { sharePct = p }
        }
        PackageHandoffEngine.onBtStateText = { txt ->
            mainHandler.post { btStatus = txt }
        }
        refreshPaired()
        while (true) {
            delay(1000L)
            peers = PackageHandoffLogic.sortPeers(PackageHandoffEngine.snapshotPeers(), myVc)
            val bEn = PackageHandoffEngine.isBluetoothEnabled(ctx)
            if (bEn) {
                val list = PackageHandoffEngine.pairedBluetoothDevices(ctx)
                if (list.map { it.address } != pairedList.map { it.address }) pairedList = list
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            PackageHandoffEngine.onIncomingVerifiedApk = null
            PackageHandoffEngine.onShareProgress = null
            PackageHandoffEngine.onBtStateText = null
            PackageHandoffEngine.stop()
        }
    }

    Column(modifier.fillMaxWidth().padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // 本机信息与分享服务状态
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(18.dp)).padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("📦 我的版本", fontFamily = Sans, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
                Text("v$myVn（#$myVc）", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TealStrong)
            }
            Spacer(Modifier.height(4.dp))
            Text("本机安装包架构：$myAbiLabel · 互传页面打开时本机自动作为安装包源被附近设备发现（高版本可推给低版本）。", fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, color = InkSoft)
            if (httpPort > 0) {
                Spacer(Modifier.height(4.dp))
                Text("本机直连地址：" + localIps.joinToString("  ") { "$it:$httpPort" }, fontFamily = Sans, fontSize = 10.sp, color = InkFaint, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (sharePct != null) {
                Spacer(Modifier.height(6.dp))
                val p = (sharePct ?: 0f).coerceIn(0f, 1f)
                Text("正在向外发送安装包：${(p * 100).toInt()}%", fontFamily = Sans, fontSize = 10.sp, color = TealStrong)
                Spacer(Modifier.height(4.dp))
                LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(50)), color = Teal, trackColor = PaperDeep)
            }
        }

        // 安装就绪确认卡（四重校验全部通过后才出现）
        readyPkg?.let { r ->
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(TealSoft).border(1.5.dp, Teal, RoundedCornerShape(18.dp)).padding(12.dp)) {
                Text("✅ 安装包已就绪并通过安全校验", fontFamily = Sans, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = TealStrong)
                Spacer(Modifier.height(4.dp))
                Text("版本：v${r.versionName} · 大小：${String.format(Locale.US, "%.2f MB", r.sizeBytes / 1048576.0)}", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                Text("来源：${r.fromLabel}（${r.viaLabel}）· SHA-256：${r.sha256.take(16)}…", fontFamily = Sans, fontSize = 10.sp, color = InkSoft)
                Text("包名核对 ✓  大小与哈希 ✓  官方签名指纹与本机一致 ✓  高版本升级 ✓", fontFamily = Sans, fontSize = 10.sp, color = TealStrong)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(14.dp)).background(PaperDeep).clickable { readyPkg = null; runCatching { r.file.delete() } },
                        contentAlignment = Alignment.Center
                    ) { Text("丢弃", fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = InkSoft) }
                    Box(
                        Modifier.weight(2f).height(44.dp).clip(RoundedCornerShape(14.dp)).background(TealBtn).clickable {
                            val ok = UpdateChecker.installApk(ctx, r.file)
                            if (!ok) {
                                say("尚未允许「安装未知应用」，已为你打开系统授权页；授权后回到本页再点一次「立即安装」", true)
                            } else {
                                onBanner("已交给系统安装器，请在系统弹窗中确认安装")
                            }
                        },
                        contentAlignment = Alignment.Center
                    ) { Text("立即安装新版本", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White) }
                }
            }
        }

        statusMsg?.let { m ->
            Text(m, fontFamily = Sans, fontSize = 11.sp, lineHeight = 16.sp, color = if (statusIsErr) CoralStrong else TealStrong,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (statusIsErr) CoralSoft else TealSoft).padding(10.dp))
        }

        // WiFi / 热点高版本设备列表
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(18.dp)).padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("📡 WiFi / 热点互传（首选，速度快）", fontFamily = Sans, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                    Text("同一 WiFi 下自动发现；没有 WiFi 时一台开热点另一台连上即可", fontFamily = Sans, fontSize = 10.sp, color = InkSoft)
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    Modifier.weight(1f).height(34.dp).clip(RoundedCornerShape(10.dp)).background(PaperDeep).clickable {
                        localIps = PackageHandoffEngine.localIpv4s()
                        say("已刷新本机地址与附近设备列表")
                    },
                    contentAlignment = Alignment.Center
                ) { Text("刷新本机 IP", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Ink) }
                Box(
                    Modifier.weight(1f).height(34.dp).clip(RoundedCornerShape(10.dp)).background(PaperDeep).clickable {
                        val i = Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        runCatching { ctx.startActivity(Intent("android.settings.TETHER_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                            .recoverCatching { ctx.startActivity(i) }
                            .onFailure { runCatching { ctx.startActivity(i) } }
                    },
                    contentAlignment = Alignment.Center
                ) { Text("去设置开热点", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Ink) }
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = manualIp, onValueChange = { manualIp = it.take(32) },
                    modifier = Modifier.weight(1f), singleLine = true,
                    placeholder = { Text("手动输对方 IP 直连", fontFamily = Sans, fontSize = 10.5.sp, color = InkFaint) },
                    textStyle = androidx.compose.ui.text.TextStyle(fontFamily = Sans, fontSize = 11.5.sp, color = Ink),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = com.zhaoxi.app.ui.theme.Ink, unfocusedTextColor = com.zhaoxi.app.ui.theme.Ink, focusedContainerColor = Paper, unfocusedContainerColor = Paper, focusedBorderColor = Teal, unfocusedBorderColor = Line)
                )
                Box(
                    Modifier.height(42.dp).clip(RoundedCornerShape(12.dp)).background(if (connectingManual) PaperDeep else TealBtn)
                        .clickable(enabled = !connectingManual) {
                            if (manualIp.trim().isBlank()) return@clickable
                            connectingManual = true
                            scope.launch {
                                val parts = manualIp.trim().removePrefix("http://").trimEnd('/').split(":")
                                val host = parts.firstOrNull().orEmpty()
                                val port = parts.getOrNull(1)?.toIntOrNull() ?: PackageHandoffLogic.HTTP_PORT_BASE
                                val r = PackageHandoffEngine.fetchPeerMeta(host, port)
                                connectingManual = false
                                if (r.isSuccess) {
                                    say("已连接到 ${r.getOrThrow().deviceName}（v${r.getOrThrow().versionName}），见下方列表")
                                } else {
                                    say("连接失败：${r.exceptionOrNull()?.message ?: "请核对 IP 与端口，确认对方也打开了版本互传页"}", true)
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) { Text(if (connectingManual) "连接中…" else "连接", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White) }
            }

            Spacer(Modifier.height(10.dp))
            if (peers.isEmpty()) {
                Text("正在搜索附近设备…（请让对方也打开「附近互传 → 版本互传」页面；若路由器隔离组播，用上方手动 IP 直连）", fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, color = InkFaint)
            } else {
                peers.forEach { peer ->
                    val higher = PackageHandoffLogic.isHigherVersion(peer.versionCode, myVc)
                    val abiOk = PackageHandoffLogic.isAbiCompatible(peer.apkAbis, android.os.Build.SUPPORTED_ABIS.toList())
                    val canOfferMe = higher && abiOk
                    val isBusy = busyPeerKey == peer.deviceId
                    Column(
                        Modifier.fillMaxWidth().padding(top = 6.dp).clip(RoundedCornerShape(14.dp))
                            .background(if (canOfferMe) TealSoft else PaperDeep).padding(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(peer.deviceName, fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("版本 v${peer.versionName} · ${PackageHandoffLogic.abiLabel(peer.apkAbis)} · ${peer.hostIp}", fontFamily = Sans, fontSize = 10.sp, color = InkSoft)
                            }
                            Text(
                                if (canOfferMe) "高版本" else if (peer.versionCode == myVc) "同版本" else "低版本",
                                fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                                color = if (canOfferMe) TealStrong else InkSoft,
                                modifier = Modifier.clip(RoundedCornerShape(50)).background(if (canOfferMe) CardWhite else Paper).padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                        if (isBusy) {
                            Spacer(Modifier.height(6.dp))
                            LinearProgressIndicator(progress = { progressPct / 100f }, modifier = Modifier.fillMaxWidth().height(5.dp), color = Teal, trackColor = PaperDeep)
                            Text("正在互传安装包… $progressPct%", fontFamily = Sans, fontSize = 10.sp, color = TealStrong, modifier = Modifier.padding(top = 2.dp))
                        }
                        if (higher) {
                            Spacer(Modifier.height(7.dp))
                            Box(
                                Modifier.fillMaxWidth().height(38.dp).clip(RoundedCornerShape(10.dp))
                                    .background(if (canOfferMe && !isBusy) TealBtn else PaperDeep)
                                    .clickable(enabled = canOfferMe && !isBusy) {
                                        busyPeerKey = peer.deviceId; progressPct = 0
                                        scope.launch {
                                            val r = PackageHandoffEngine.pullFromPeerHttp(ctx, peer) { pct -> progressPct = pct }
                                            busyPeerKey = ""
                                            r.onSuccess { f ->
                                                readyPkg = ReadyPkg(f, peer.versionName.removePrefix("v"), f.length(), peer.sha256, peer.deviceName, "WiFi/热点拉取")
                                                statusIsErr = false
                                                statusMsg = "从高版本设备拉取完成，已通过签名与完整性校验，请点击「立即安装新版本」"
                                            }.onFailure { e ->
                                                say("拉取失败：${e.message ?: "网络中断"}", true)
                                            }
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    if (!abiOk) "CPU 架构不同（${PackageHandoffLogic.abiLabel(peer.apkAbis)} ≠ 本机 $myAbiLabel）不可直装" else "从这台上拉取高版本安装包（WiFi/热点）",
                                    fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (canOfferMe && !isBusy) Color.White else InkSoft
                                )
                            }
                        }
                        if (myVc > peer.versionCode) {
                            Spacer(Modifier.height(7.dp))
                            Box(
                                Modifier.fillMaxWidth().height(36.dp).clip(RoundedCornerShape(10.dp))
                                    .background(if (!isBusy) Paper else Color.Transparent)
                                    .border(1.dp, Teal, RoundedCornerShape(10.dp))
                                    .clickable(enabled = !isBusy) {
                                        busyPeerKey = peer.deviceId; progressPct = 0
                                        scope.launch {
                                            val r = PackageHandoffEngine.pushToPeerHttp(ctx, peer) { pct -> progressPct = pct }
                                            busyPeerKey = ""
                                            r.onSuccess { say(it) }.onFailure { e -> say("推送失败：${e.message}", true) }
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(if (isBusy) "正在推送给对方… $progressPct%" else "把我的高版本包推送给这台低版本设备", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = TealStrong)
                            }
                        }
                    }
                }
            }
        }

        // 蓝牙互传（无 WiFi/热点时兜底）
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(18.dp)).padding(12.dp)) {
            Text("🔵 蓝牙互传安装包（无 WiFi / 热点时用）", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink)
            Spacer(Modifier.height(4.dp))
            Text("先让两台手机在系统蓝牙里配对。高版本手机点「开启蓝牙共享监听」，低版本手机在下方选该手机点「蓝牙拉取安装包」。", fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, color = InkSoft)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    Modifier.weight(1.4f).height(36.dp).clip(RoundedCornerShape(10.dp)).background(Lime).clickable {
                        requestBtPermIfNeeded {
                            if (!PackageHandoffEngine.isBluetoothEnabled(ctx)) {
                                runCatching { ctx.startActivity(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                            }
                            if (PackageHandoffEngine.startBluetoothServer(ctx)) {
                                btStatus = "蓝牙监听运行中：对方连上后会自动把本机安装包发过去"
                            }
                        }
                    },
                    contentAlignment = Alignment.Center
                ) { Text("开启蓝牙共享监听", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = OnLime) }
                Box(
                    Modifier.weight(1f).height(36.dp).clip(RoundedCornerShape(10.dp)).background(PaperDeep).clickable {
                        runCatching { ctx.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    },
                    contentAlignment = Alignment.Center
                ) { Text("去蓝牙配对", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Ink) }
            }
            Spacer(Modifier.height(6.dp))
            Text(btStatus, fontFamily = Sans, fontSize = 10.sp, lineHeight = 14.sp, color = InkSoft)
            if (pairedList.isEmpty()) {
                Text("暂无已配对设备（或尚未授予蓝牙权限，点上方按钮授权并去配对）。", fontFamily = Sans, fontSize = 10.sp, color = InkFaint, modifier = Modifier.padding(top = 6.dp))
            } else {
                pairedList.take(8).forEach { dev ->
                    val key = "bt_${dev.address}"
                    val isBtBusy = busyPeerKey == key
                    Row(
                        Modifier.fillMaxWidth().padding(top = 6.dp).clip(RoundedCornerShape(10.dp)).background(PaperDeep).padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(runCatching { dev.name }.getOrNull() ?: "蓝牙设备", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(dev.address, fontFamily = Sans, fontSize = 9.sp, color = InkFaint)
                        }
                        Box(
                            Modifier.height(30.dp).clip(RoundedCornerShape(8.dp)).background(if (!isBtBusy && busyPeerKey.isBlank()) TealBtn else Paper).clickable(enabled = !isBtBusy && busyPeerKey.isBlank()) {
                                busyPeerKey = key; progressPct = 0
                                say("正在通过蓝牙拉取安装包（约 30MB，蓝牙传输约需 3–5 分钟，请保持屏幕常亮勿退出本页）…")
                                scope.launch {
                                    val r = PackageHandoffEngine.pullFromPeerBluetooth(ctx, dev) { pct -> progressPct = pct }
                                    busyPeerKey = ""
                                    r.onSuccess { f ->
                                        val realVn = runCatching { ctx.packageManager.getPackageArchiveInfo(f.absolutePath, 0)?.versionName }.getOrNull() ?: "高版本"
                                        readyPkg = ReadyPkg(f, realVn, f.length(), PackageHandoffLogic.sha256FileHex(f), dev.name ?: dev.address, "蓝牙 RFCOMM")
                                        statusIsErr = false
                                        statusMsg = "蓝牙接收安装包完成并通过签名与哈希校验，请点击「立即安装新版本」"
                                    }.onFailure { e -> say("蓝牙拉取失败：${e.message}", true) }
                                }
                            }.padding(horizontal = 10.dp),
                            contentAlignment = Alignment.Center
                        ) { Text(if (isBtBusy) "$progressPct%" else "蓝牙拉取", fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (!isBtBusy && busyPeerKey.isBlank()) Color.White else InkSoft) }
                    }
                }
            }
        }

        Text("安全与用量保障：全程只在两台设备间通过 WiFi / 热点 / 蓝牙点对点传输，不访问云数据库、不上传云存储；安装前自动核对包名、大小与 SHA-256、官方签名指纹与本机一致、目标为更高版本。", fontFamily = Sans, fontSize = 9.5.sp, lineHeight = 14.sp, color = InkFaint)
    }
}

@Composable
fun PackageHandoffDialog(
    onClose: () -> Unit,
    onBanner: (String) -> Unit
) {
    AnimatedAppDialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.fillMaxWidth(0.94f).heightIn(max = 690.dp).clip(RoundedCornerShape(24.dp)).background(Paper).padding(top = 14.dp, bottom = 14.dp)
        ) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("📦 附近版本互传升级", fontFamily = Sans, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Ink)
                    Text("下不了新版？从身边高版本手机用 WiFi / 热点 / 蓝牙直接传安装包", fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft)
                }
                Box(
                    Modifier.size(30.dp).clip(RoundedCornerShape(50)).background(PaperDeep).clickable(onClick = onClose),
                    contentAlignment = Alignment.Center
                ) { Text("✕", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = InkSoft) }
            }
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                PackageHandoffContent(onBanner = onBanner)
            }
        }
    }
}

