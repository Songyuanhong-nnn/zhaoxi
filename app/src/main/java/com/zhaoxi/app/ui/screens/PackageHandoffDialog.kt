package com.zhaoxi.app.ui.screens

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.content.Intent
import android.content.pm.PackageManager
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.core.content.ContextCompat
import com.zhaoxi.app.ui.components.AnimatedAppDialog
import com.zhaoxi.app.ui.components.Text
import com.zhaoxi.app.ui.theme.CardWhite
import com.zhaoxi.app.ui.theme.CoralSoft
import com.zhaoxi.app.ui.theme.CoralStrong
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
 * 附近版本互传升级面板内容（任何已安装用户均可直接打开，无需先检测出新版或进入远控配对）：
 * - WiFi / 热点：组播+按网卡子网定向广播+UDP 单播回包+TCP /meta 子网扫描四路发现，高版本自动排前；
 * - 蓝牙 RFCOMM：权限授予 → 开启系统蓝牙 → 启动 RFCOMM 监听 → 请求系统可被发现窗口 全链路自动续跑；
 *   支持附近未配对手机扫描与 ZXPKG_INFO 版本预查（先看对方版本号、架构与签名是否匹配再决定拉包）；
 * - 兼容 v2.24–v2.29.0 旧版节点（ZXPKG_GET 拉流与协议标识不变）；
 * - 引擎用引用计数共享，多个入口并存时退出其中一个不会误停另一个；安装前四重安全校验不变。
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
    val mainHandler = remember { android.os.Handler(android.os.Looper.getMainLooper()) }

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

    var btRunning by remember { mutableStateOf(false) }
    var btDiscovering by remember { mutableStateOf(false) }
    var btStatus by remember { mutableStateOf("未开启蓝牙共享监听") }
    var btHint by remember { mutableStateOf(PackageHandoffEngine.bluetoothAvailabilityHint(ctx)) }
    var btDevices by remember { mutableStateOf(listOf<BluetoothDevice>()) }
    var btMetas by remember { mutableStateOf(mapOf<String, PackageHandoffLogic.HandoffMeta>()) }
    var btProbeStates by remember { mutableStateOf(mapOf<String, String>()) }

    // 挂起动作与续跑回调：权限弹窗、系统开启蓝牙弹窗、系统可被发现窗口回调互不丢失
    val pendingContinuation = remember { arrayOf<() -> Unit>({}) }
    var pendingPullDevice by remember { mutableStateOf<BluetoothDevice?>(null) }

    val btPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { _ ->
        val cb = pendingContinuation[0]
        pendingContinuation[0] = {}
        cb()
    }
    val btEnableLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { _ ->
        val cb = pendingContinuation[0]
        pendingContinuation[0] = {}
        cb()
    }
    val btDiscoverableLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { _ -> }

    fun say(msg: String, isErr: Boolean = false) {
        statusMsg = msg; statusIsErr = isErr
        onBanner(msg)
    }

    fun startPullFromBt(dev: BluetoothDevice) {
        if (busyPeerKey.isNotBlank()) return
        val key = "bt_${dev.address}"
        busyPeerKey = key; progressPct = 0
        say("正在连接对方蓝牙并预查版本信息（若弹出系统配对请求，请在两台手机上确认配对）…")
        scope.launch {
            val r = PackageHandoffEngine.pullFromPeerBluetooth(ctx, dev) { pct -> mainHandler.post { progressPct = pct } }
            busyPeerKey = ""
            r.onSuccess { f ->
                val realVn = runCatching { ctx.packageManager.getPackageArchiveInfo(f.absolutePath, 0)?.versionName }.getOrNull() ?: "高版本"
                readyPkg = ReadyPkg(f, realVn, f.length(), PackageHandoffLogic.sha256FileHex(f), runCatching { dev.name }.getOrNull() ?: dev.address.takeLast(6), "蓝牙 RFCOMM")
                statusIsErr = false
                statusMsg = "蓝牙接收安装包完成并通过签名与哈希校验，请点击「立即安装新版本」"
            }.onFailure { e -> say("蓝牙拉取未完成：${e.message ?: "连接中断"}", true) }
        }
    }

    fun executeBtActionNow(action: String) {
        when (action) {
            "listen" -> {
                val ok = PackageHandoffEngine.startBluetoothServer(ctx)
                btRunning = ok
                btStatus = PackageHandoffEngine.btStatusMessage
                if (ok) {
                    say("蓝牙共享监听已开启，对方现在可查到本机版本并拉取安装包")
                    PackageHandoffEngine.probeCandidateBluetoothMetas(ctx)
                    // 监听 socket 已就绪；再申请 120 秒系统「可被发现」窗口，方便尚未配对的设备搜到本机
                    runCatching {
                        btDiscoverableLauncher.launch(
                            Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE).putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 120)
                        )
                    }
                } else {
                    say("蓝牙监听启动失败：${PackageHandoffEngine.btStatusMessage}", true)
                }
            }
            "scan" -> {
                val started = PackageHandoffEngine.startBluetoothDiscovery(ctx)
                btDiscovering = started
                btStatus = PackageHandoffEngine.btStatusMessage
                PackageHandoffEngine.probeCandidateBluetoothMetas(ctx)
                say(if (started) "正在搜索附近手机并读取版本信息（已配对手机也会一并预查）…" else "未能开始扫描：${PackageHandoffEngine.btStatusMessage}", !started)
            }
            "pull" -> {
                val dev = pendingPullDevice
                pendingPullDevice = null
                if (dev != null) startPullFromBt(dev)
            }
        }
    }

    fun continueBtFlowAfterPerm(action: String) {
        pendingBtActionSync(pendingContinuation, action, { a -> executeBtActionNow(a) }, { m, e -> say(m, e) }, ctx, btEnableLauncher)
    }

    fun startBtFlow(action: String) {
        if (PackageHandoffEngine.bluetoothAdapterOrNull() == null) {
            say("本机不支持蓝牙，请使用上方 WiFi / 热点互传", true)
            return
        }
        val missing = PackageHandoffEngine.requiredBluetoothPermissions().filter {
            ContextCompat.checkSelfPermission(ctx, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) {
            pendingContinuation[0] = {
                if (PackageHandoffEngine.canUseBluetoothConnect(ctx)) {
                    continueBtFlowAfterPerm(action)
                } else {
                    say("未授予「附近的设备 / 蓝牙连接」权限。若系统不再弹授权框，请到系统「设置 → 应用 → 朝夕 → 权限」手动开启后重试（WiFi / 热点互传不受影响）", true)
                }
            }
            btPermLauncher.launch(missing.toTypedArray())
            return
        }
        continueBtFlowAfterPerm(action)
    }

    LaunchedEffect(Unit) {
        val port = withContext(Dispatchers.IO) {
            runCatching { PackageHandoffEngine.retain(ctx) }
                .onFailure { err -> mainHandler.post { say("本机互传服务启动失败：${err.message}", true) } }
                .getOrDefault(0)
        }
        httpPort = port
        localIps = PackageHandoffEngine.localIpv4s()
        PackageHandoffEngine.refreshDiscoveryNow()
        // 若已授权且蓝牙开着，进页面先静默预查一次已配对手机版本，不用用户多等
        if (PackageHandoffEngine.canUseBluetoothConnect(ctx) && PackageHandoffEngine.isBluetoothEnabled(ctx)) {
            PackageHandoffEngine.probeCandidateBluetoothMetas(ctx)
        }
        while (true) {
            val ownIpsNow = PackageHandoffEngine.localIpv4s()
            peers = PackageHandoffLogic.sortPeers(PackageHandoffEngine.snapshotPeers(), myVc).filter { it.hostIp !in ownIpsNow }
            localIps = PackageHandoffEngine.localIpv4s()
            btRunning = PackageHandoffEngine.isBluetoothServerRunning()
            btDiscovering = PackageHandoffEngine.isBluetoothDiscovering()
            btStatus = PackageHandoffEngine.btStatusMessage
            btHint = PackageHandoffEngine.bluetoothAvailabilityHint(ctx)
            btDevices = PackageHandoffEngine.bluetoothCandidateDevices(ctx)
            btMetas = PackageHandoffEngine.btMetaSnapshot()
            btProbeStates = PackageHandoffEngine.btProbeStateSnapshot()
            val sp = PackageHandoffEngine.shareProgressValue
            sharePct = if (sp > 0f) sp else null
            val inc = PackageHandoffEngine.pollIncomingVerifiedApk()
            if (inc != null) {
                val (file, meta) = inc
                readyPkg = ReadyPkg(file, meta.versionName.removePrefix("v"), meta.sizeBytes, meta.sha256, meta.deviceName, "对方推送")
                statusIsErr = false
                statusMsg = "收到 ${meta.deviceName} 推送的高版本安装包（v${meta.versionName.removePrefix("v")}），签名与完整性校验均已通过，请点击下方「立即安装」"
            }
            delay(800L)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            PackageHandoffEngine.release()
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
            Text("本机安装包架构：$myAbiLabel · 打开本页即作为安装包源对附近设备可见（已装新版的手机也可在这里查看附近设备版本、把包分享给别人）。", fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, color = InkSoft)
            if (httpPort > 0) {
                Spacer(Modifier.height(4.dp))
                Text("本机直连地址：" + (if (localIps.isNotEmpty()) localIps.joinToString("  ") { "$it:$httpPort" } else "127.0.0.1:$httpPort"), fontFamily = Sans, fontSize = 10.sp, color = InkFaint, maxLines = 2, overflow = TextOverflow.Ellipsis)
            } else {
                Spacer(Modifier.height(4.dp))
                Text("本机互传服务尚未就绪，请稍候或重新打开本页", fontFamily = Sans, fontSize = 10.sp, color = CoralStrong)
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

        // WiFi / 热点附近设备版本与互传
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(18.dp)).padding(12.dp)) {
            Text("📡 附近设备版本与互传（WiFi / 热点）", fontFamily = Sans, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Ink)
            Text("双方打开本页自动互见；搜不到时点「重新搜索设备」，或点右上角去开热点后让对方连上", fontFamily = Sans, fontSize = 10.sp, lineHeight = 14.sp, color = InkSoft, modifier = Modifier.padding(top = 2.dp))
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    Modifier.weight(1f).height(36.dp).clip(RoundedCornerShape(10.dp)).background(TealSoft).clickable {
                        localIps = PackageHandoffEngine.localIpv4s()
                        PackageHandoffEngine.refreshDiscoveryNow()
                        say("已重新发送本机公告并扫描局域网设备版本信息")
                    },
                    contentAlignment = Alignment.Center
                ) { Text("重新搜索设备", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = TealStrong) }
                Box(
                    Modifier.weight(1f).height(36.dp).clip(RoundedCornerShape(10.dp)).background(PaperDeep).clickable {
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
                    value = manualIp, onValueChange = { manualIp = it.take(40) },
                    modifier = Modifier.weight(1f).widthIn(min = 0.dp), singleLine = true,
                    placeholder = { Text("手动输对方 IP（可带 :端口）直连", fontFamily = Sans, fontSize = 10.5.sp, color = InkFaint) },
                    textStyle = androidx.compose.ui.text.TextStyle(fontFamily = Sans, fontSize = 11.5.sp, color = Ink),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Ink, unfocusedTextColor = Ink, focusedContainerColor = Paper, unfocusedContainerColor = Paper, focusedBorderColor = Teal, unfocusedBorderColor = Line)
                )
                Box(
                    Modifier.width(78.dp).height(42.dp).clip(RoundedCornerShape(12.dp)).background(if (connectingManual) PaperDeep else TealBtn)
                        .clickable(enabled = !connectingManual) {
                            if (manualIp.trim().isBlank()) return@clickable
                            connectingManual = true
                            scope.launch {
                                val r = PackageHandoffEngine.fetchPeerMetaAuto(manualIp)
                                connectingManual = false
                                if (r.isSuccess) {
                                    val m = r.getOrThrow()
                                    peers = PackageHandoffLogic.sortPeers(PackageHandoffEngine.snapshotPeers(), myVc)
                                    say("已连接到 ${m.deviceName}（v${m.versionName.removePrefix("v")}，#${m.versionCode}），见下方列表")
                                } else {
                                    say("连接失败：${r.exceptionOrNull()?.message ?: "请确认对方也打开了版本互传页"}", true)
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) { Text(if (connectingManual) "连接中" else "连接", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, softWrap = false) }
            }

            Spacer(Modifier.height(10.dp))
            if (peers.isEmpty()) {
                Text("正在搜索附近设备的版本信息…（要求：对方也打开了「附近版本互传」页面或本面板；局域网完全隔离时可手动输对方上方显示的直连地址）", fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, color = InkFaint)
            } else {
                peers.forEach { peer ->
                    val higher = PackageHandoffLogic.isHigherVersion(peer.versionCode, myVc)
                    val abiOk = PackageHandoffLogic.isAbiCompatible(peer.apkAbis, Build.SUPPORTED_ABIS.toList())
                    val canOfferMe = higher && abiOk
                    val isBusy = busyPeerKey == peer.deviceId
                    Column(
                        Modifier.fillMaxWidth().padding(top = 6.dp).clip(RoundedCornerShape(14.dp))
                            .background(if (canOfferMe) TealSoft else PaperDeep).padding(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(peer.deviceName, fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("版本 v${peer.versionName.removePrefix("v")}（#${peer.versionCode}） · ${PackageHandoffLogic.abiLabel(peer.apkAbis)} · ${peer.hostIp}:${peer.httpPort}", fontFamily = Sans, fontSize = 10.sp, color = InkSoft)
                                Text("包大小 ${String.format(Locale.US, "%.1f", peer.sizeBytes / 1048576.0)} MB · SHA ${peer.sha256.take(12)}…", fontFamily = Sans, fontSize = 9.sp, color = InkFaint)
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
                                            val r = PackageHandoffEngine.pullFromPeerHttp(ctx, peer) { pct -> mainHandler.post { progressPct = pct } }
                                            busyPeerKey = ""
                                            r.onSuccess { f ->
                                                readyPkg = ReadyPkg(f, peer.versionName.removePrefix("v"), f.length(), peer.sha256, peer.deviceName, "WiFi/热点拉取")
                                                statusIsErr = false
                                                statusMsg = "从高版本设备拉取完成，已通过签名与完整性校验，请点击「立即安装新版本」"
                                            }.onFailure { e ->
                                                android.util.Log.e("ZXPKG_PULL", "http pull failed: ${e.javaClass.name}: ${e.message}", e)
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
                                            val r = PackageHandoffEngine.pushToPeerHttp(ctx, peer) { pct -> mainHandler.post { progressPct = pct } }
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

        // 蓝牙互传（监听开关可关 + 附近未配对手机扫描 + 版本预查）
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(18.dp)).padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("🔵 蓝牙互传安装包", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
                Text("系统蓝牙设置 ›", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = TealStrong,
                    modifier = Modifier.clickable {
                        runCatching { ctx.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    }.padding(4.dp))
            }
            Spacer(Modifier.height(4.dp))
            Text("高版本手机点「开启蓝牙共享监听」；低版本手机点「搜索附近蓝牙与版本」即可看到对方版本号（未配对手机首次连接按系统提示确认配对即可）。", fontFamily = Sans, fontSize = 10.sp, lineHeight = 15.sp, color = InkSoft)
            Spacer(Modifier.height(4.dp))
            Text("当前状态：$btHint" + (if (btRunning) " · 监听已开启" else ""), fontFamily = Sans, fontSize = 10.sp, lineHeight = 14.sp, color = if (btRunning) TealStrong else InkSoft)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    Modifier.weight(1.15f).height(38.dp).clip(RoundedCornerShape(10.dp)).background(if (btRunning) TealBtn else Lime).clickable {
                        // 若正在监听，点按直接关闭（即使权限后来被收回也能关）；未监听走完整授权+开蓝牙+监听链路
                        if (btRunning) {
                            PackageHandoffEngine.stopBluetoothServer()
                            btRunning = false
                            btStatus = PackageHandoffEngine.btStatusMessage
                            say("已关闭蓝牙共享监听")
                        } else {
                            startBtFlow("listen")
                        }
                    },
                    contentAlignment = Alignment.Center
                ) { Text(if (btRunning) "关闭蓝牙共享监听" else "开启蓝牙共享监听", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = if (btRunning) Color.White else OnLime) }
                Box(
                    Modifier.weight(1f).height(38.dp).clip(RoundedCornerShape(10.dp)).background(if (btDiscovering) TealSoft else PaperDeep).clickable {
                        startBtFlow("scan")
                    },
                    contentAlignment = Alignment.Center
                ) { Text(if (btDiscovering) "扫描中 · 再点重扫" else "搜索附近蓝牙与版本", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = TealStrong) }
            }
            Spacer(Modifier.height(6.dp))
            Text(btStatus, fontFamily = Sans, fontSize = 10.sp, lineHeight = 14.sp, color = if (btRunning) TealStrong else InkSoft)
            if (btDevices.isEmpty()) {
                Text("暂无候选手机（已过滤耳机/音箱/手表等外设）。若本机蓝牙未开启或未授权，点上方按钮会自动弹窗引导开启与授权；若两台未配对，先让高版本机开监听并允许可被发现，再点「搜索附近蓝牙与版本」。", fontFamily = Sans, fontSize = 10.sp, lineHeight = 14.sp, color = InkFaint, modifier = Modifier.padding(top = 6.dp))
            } else {
                btDevices.take(12).forEach { dev ->
                    val addr = dev.address
                    val key = "bt_$addr"
                    val isBtBusy = busyPeerKey == key
                    val meta = btMetas[addr]
                    val probeTxt = btProbeStates[addr].orEmpty()
                    val devLabel = runCatching { dev.name }.getOrNull() ?: "蓝牙手机"
                    val higherOk = meta != null && meta.versionCode > myVc && PackageHandoffLogic.isAbiCompatible(meta.apkAbis, Build.SUPPORTED_ABIS.toList())
                    val canClickPull = !isBtBusy && busyPeerKey.isBlank() && (meta == null || higherOk)
                    Row(
                        Modifier.fillMaxWidth().padding(top = 6.dp).clip(RoundedCornerShape(12.dp)).background(if (higherOk) TealSoft else PaperDeep).padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(devLabel, fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (meta != null) {
                                Text("朝夕 v${meta.versionName}（#${meta.versionCode}）· ${PackageHandoffLogic.abiLabel(meta.apkAbis)} · ${String.format(Locale.US, "%.1f", meta.sizeBytes / 1048576.0)}MB", fontFamily = Sans, fontSize = 10.sp, color = TealStrong, lineHeight = 14.sp)
                                Text(
                                    when {
                                        higherOk -> "高版本可拉取 · 签名待传后复核"
                                        meta.versionCode == myVc -> "与本机同版本（无需拉取）"
                                        meta.versionCode < myVc -> "低于本机版本（无需拉取）"
                                        else -> "架构不匹配"
                                    } + " · SHA ${meta.sha256.take(8)}…",
                                    fontFamily = Sans, fontSize = 9.sp, lineHeight = 13.sp,
                                    color = if (higherOk) TealStrong else InkSoft
                                )
                            } else {
                                Text(if (probeTxt.isNotBlank()) probeTxt else "点右侧可尝试连接拉取（支持旧版节点）", fontFamily = Sans, fontSize = 9.5.sp, lineHeight = 13.sp, color = InkSoft)
                                Text(addr, fontFamily = Sans, fontSize = 8.5.sp, color = InkFaint)
                            }
                        }
                        Spacer(Modifier.width(6.dp))
                        if (meta != null && !higherOk) {
                            Text("无需拉取", fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = InkFaint, modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp))
                        } else {
                            Box(
                                Modifier.height(32.dp).clip(RoundedCornerShape(9.dp)).background(if (canClickPull) TealBtn else Paper).clickable(enabled = canClickPull) {
                                    if (higherOk) {
                                        startPullFromBt(dev)
                                    } else {
                                        pendingPullDevice = dev
                                        startBtFlow("pull")
                                    }
                                }.padding(horizontal = 9.dp),
                                contentAlignment = Alignment.Center
                            ) { Text(if (isBtBusy) "$progressPct%" else if (higherOk) "蓝牙拉取" else "尝试拉取", fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (canClickPull) Color.White else InkSoft) }
                        }
                    }
                }
            }
        }

        Text("安全与用量保障：全程只在两台设备间通过 WiFi / 热点 / 蓝牙点对点传输，不访问云数据库、不上传云存储；安装前自动核对包名、大小与 SHA-256、官方签名指纹与本机一致、目标为更高版本。离开本页后自动释放互传 socket 与蓝牙监听。", fontFamily = Sans, fontSize = 9.5.sp, lineHeight = 14.sp, color = InkFaint)
    }
}

private fun pendingBtActionSync(
    pendingContinuation: Array<() -> Unit>,
    action: String,
    runNow: (String) -> Unit,
    say: (String, Boolean) -> Unit,
    ctx: android.content.Context,
    enableLauncher: androidx.activity.compose.ManagedActivityResultLauncher<Intent, androidx.activity.result.ActivityResult>
) {
    if (PackageHandoffEngine.bluetoothAdapterOrNull() == null) {
        say("本机硬件不支持蓝牙，可改用 WiFi / 热点互传", true)
        return
    }
    if (!PackageHandoffEngine.isBluetoothEnabled(ctx)) {
        pendingContinuation[0] = {
            if (PackageHandoffEngine.isBluetoothEnabled(ctx)) runNow(action)
            else say("蓝牙尚未开启，未启动蓝牙功能（可在「系统蓝牙设置」手动开启后重试）", true)
        }
        runCatching { enableLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) }
            .onFailure { say("系统未弹出开启蓝牙请求，请手动开启蓝牙后再试", true) }
        return
    }
    runNow(action)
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
                    Text("已安装任何版本都能打开 · 看附近设备版本，用 WiFi / 热点 / 蓝牙直接传安装包", fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft)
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
