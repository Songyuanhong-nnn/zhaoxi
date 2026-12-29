package com.zhaoxi.app.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.zhaoxi.app.remote.FileTarget
import com.zhaoxi.app.remote.RemoteClient
import com.zhaoxi.app.remote.RemoteControlService
import com.zhaoxi.app.remote.RemoteFileProtocol
import com.zhaoxi.app.remote.RemoteFileSources
import com.zhaoxi.app.remote.RemoteFileStore
import com.zhaoxi.app.remote.RemoteFileTransfer
import com.zhaoxi.app.remote.RemoteServerState
import com.zhaoxi.app.remote.SendSource
import com.zhaoxi.app.transfer.NearbyCore
import com.zhaoxi.app.transfer.NearbyProtocol
import com.zhaoxi.app.transfer.NearbyShareManager
import com.zhaoxi.app.ui.AppLang
import com.zhaoxi.app.ui.components.AnimatedAppDialog
import com.zhaoxi.app.ui.components.Text
import com.zhaoxi.app.ui.theme.CardWhite
import com.zhaoxi.app.ui.theme.Coral
import com.zhaoxi.app.ui.theme.CoralSoft
import com.zhaoxi.app.ui.theme.Ink
import com.zhaoxi.app.ui.theme.InkFaint
import com.zhaoxi.app.ui.theme.InkSoft
import com.zhaoxi.app.ui.theme.InkSolid
import com.zhaoxi.app.ui.theme.Lime
import com.zhaoxi.app.ui.theme.Line
import com.zhaoxi.app.ui.theme.Paper
import com.zhaoxi.app.ui.theme.PaperDeep
import com.zhaoxi.app.ui.theme.Sans
import com.zhaoxi.app.ui.theme.Teal
import com.zhaoxi.app.ui.theme.TealSoft
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * v2.14.7 · 附近互传（学习 LocalSend 官方机制与交互自研，不复制源码）：
 * - 双方打开本页自动发现附近设备，无需先开远控或输入配对码；
 * - 「选文件 → 点设备卡片」或「点设备卡片 → 选文件」两种顺序都能发；
 * - 接收弹窗确认（可勾选部分文件、信任设备免确认）、可选 PIN、快捷保存；
 * - 链接分享：对方不装 App，浏览器打开 http://IP:端口 即可下载；
 * - 远控已连接设备继续出现在同一设备列表（标为兼容通道），不破坏原有用法。
 */
@Composable
fun NearbySharePane(
    client: RemoteClient,
    pin: String,
    onBanner: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val ctx = LocalContext.current
    var subTab by rememberSaveable { mutableIntStateOf(0) }
    val selectedSources = remember { mutableStateListOf<SendSource>() }
    var sourceSheet by remember { mutableStateOf(false) }
    var detailKind by remember { mutableStateOf("") }
    var treeUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var pendingPeer by remember { mutableStateOf<NearbyCore.DiscoveredPeer?>(null) }
    var pendingLegacy by remember { mutableStateOf<Pair<FileTarget, String>?>(null) }
    var manualDialog by remember { mutableStateOf(false) }
    var linkDialog by remember { mutableStateOf(false) }
    var aliasDialog by remember { mutableStateOf(false) }
    var pinDialog by remember { mutableStateOf(false) }
    var trustedDialog by remember { mutableStateOf(false) }
    var scanTick by remember { mutableIntStateOf(0) }

    val uiTick = NearbyShareManager.uiTick.intValue
    val core = NearbyShareManager.core
    // 必须将 uiTick 用作 remember 键参与计算，防止未使用局部变量被编译器消除导致 Compose 收不到状态刷新
    val peersNow: List<NearbyCore.DiscoveredPeer> = remember(uiTick, core, scanTick) { core?.peersList().orEmpty() }
    val itemsNow: List<NearbyCore.Item> = remember(uiTick, core, scanTick) { core?.itemsList().orEmpty() }

    LaunchedEffect(Unit) {
        RemoteFileTransfer.pinProvider = { pin.ifBlank { RemoteServerState.pin } }
        RemoteFileTransfer.selfName = { com.zhaoxi.app.remote.remoteDeviceName() }
        if (NearbyShareManager.receiveEnabled(ctx)) NearbyShareManager.startService(ctx) else NearbyShareManager.ensureCore(ctx)
        withContext(Dispatchers.IO) {
            delay(700)
            NearbyShareManager.core?.scanSubnetHttp()
        }
        while (true) {
            delay(900L)
            scanTick++
            if (NearbyShareManager.receiveEnabled(ctx)) NearbyShareManager.core?.announce(true)
        }
    }

    var mergedShared by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(500)
        val queued = synchronized(RemoteFileTransfer.pendingShared) { RemoteFileTransfer.pendingShared.toList() }
        if (!mergedShared && queued.isNotEmpty()) {
            selectedSources.addAll(queued)
            mergedShared = true
        }
    }

    fun addSources(list: List<SendSource>) {
        val seenUris = selectedSources.filterIsInstance<SendSource.UriSource>().map { it.uri.toString() }.toMutableSet()
        val seenFiles = selectedSources.filterIsInstance<SendSource.FileSource>().map { it.file.absolutePath }.toMutableSet()
        for (s in list) {
            when (s) {
                is SendSource.UriSource -> if (s.uri.toString() !in seenUris) { selectedSources.add(s); seenUris.add(s.uri.toString()) }
                is SendSource.FileSource -> if (s.file.absolutePath !in seenFiles) { selectedSources.add(s); seenFiles.add(s.file.absolutePath) }
                else -> selectedSources.add(s)
            }
        }
    }

    fun sendViaLegacy(target: FileTarget, peerLabel: String, sources: List<SendSource>) {
        if (sources.isEmpty()) { onBanner("请先选择文件"); return }
        val isFromTarget = !client.isConnected && RemoteServerState.running && RemoteServerState.connectedName != null
        var ok = 0
        for (s in sources) {
            val callback: ((String, String, Long) -> Unit)? = if (isFromTarget) ({ n: String, m: String, sz: Long -> RemoteControlService.notifyController(n, m, sz) }) else null
            if (RemoteFileTransfer.send(ctx, target, s, peerLabel, callback) != null) ok++
        }
        if (ok > 0) {
            selectedSources.clear()
            onBanner("已通过配对码兼容通道发出 $ok 个文件，进度见下方")
        } else onBanner("文件读不到或超过大小限制")
    }

    fun dispatchSend(peer: NearbyCore.DiscoveredPeer, sources: List<SendSource>) {
        val c = core ?: return onBanner("互传服务未就绪")
        if (sources.isEmpty()) return onBanner("请先选择要发送的文件")
        onBanner("正在准备 ${sources.size} 个文件发送给 ${peer.info.alias}…")
        Thread {
            val entries = sources.mapNotNull { s -> resolveToEntry(ctx, s) }
            if (entries.isEmpty()) {
                mainPost { onBanner("文件读不到或超过 4GB 上限，换一个试试") }
                return@Thread
            }
            val ok = c.sendBatchBlocking(peer.host, peer.info.port, entries, labelPeer = peer.info.alias)
            mainPost {
                if (!ok) onBanner("部分或全部未送达 ${peer.info.alias}：对方拒绝/设 PIN 或正忙（见下方记录原因）")
                else onBanner("已发送给 ${peer.info.alias}")
            }
        }.apply { isDaemon = true; name = "nearby-send-dispatch" }.start()
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            for (u in uris) runCatching { ctx.contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            val list = uris.map { SendSource.UriSource(it) }
            val peer = pendingPeer
            val legacy = pendingLegacy
            pendingPeer = null; pendingLegacy = null
            when {
                peer != null -> dispatchSend(peer, list)
                legacy != null -> sendViaLegacy(legacy.first, legacy.second, list)
                else -> addSources(list)
            }
        } else {
            // 用户取消选择时清空挂起目标，防止后续重选或状态残留造成反复弹选择器
            pendingPeer = null; pendingLegacy = null
        }
    }

    val treePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching { ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
            treeUri = uri
        }
    }

    LazyColumn(modifier.fillMaxWidth().background(Paper), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(16.dp)).background(PaperDeep).padding(4.dp)) {
                listOf("📤 发送" to 0, "📥 接收" to 1).forEach { (label, idx) ->
                    val on = subTab == idx
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (on) InkSolid else Color.Transparent)
                            .clickable { subTab = idx }.padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) { Text(label, fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (on) Lime else Ink) }
                }
            }
        }

        if (subTab == 0) {
            item {
                val shape = RoundedCornerShape(20.dp)
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(shape).background(CardWhite).border(1.dp, Line, shape).padding(12.dp)) {
                    if (selectedSources.isEmpty()) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            QuickSourceButton(Icons.Rounded.Image, AppLang.t("照片/视频", "Photos/Videos"), Modifier.weight(1f)) {
                                pendingPeer = null; pendingLegacy = null; picker.launch(arrayOf("image/*", "video/*"))
                            }
                            QuickSourceButton(Icons.Rounded.FolderOpen, AppLang.t("文件/文档", "Files/Docs"), Modifier.weight(1f)) {
                                pendingPeer = null; pendingLegacy = null; picker.launch(arrayOf("*/*"))
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(AppLang.t("也可直接点下方任意设备卡片，随后选文件发送。", "Or tap a device card first to pick files."), fontFamily = Sans, fontSize = 10.sp, color = InkFaint)
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("已选 ${selectedSources.size} 个文件，点下方设备发送", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
                            Text("清空", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Coral, modifier = Modifier.clickable { selectedSources.clear() }.padding(4.dp))
                        }
                        Spacer(Modifier.height(4.dp))
                        selectedSources.take(6).forEach { s ->
                            Row(
                                Modifier.fillMaxWidth().padding(top = 3.dp).clip(RoundedCornerShape(10.dp)).background(Paper).padding(horizontal = 9.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(sourceLabel(ctx, s), fontFamily = Sans, fontSize = 11.sp, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                Icon(Icons.Rounded.Close, "移除", tint = InkFaint, modifier = Modifier.size(15.dp).clickable { selectedSources.remove(s) })
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        if (sourceSheet) "收起其他来源 ∧" else "更多来源（微信 / QQ / 目录授权） ∨",
                        fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Teal,
                        modifier = Modifier.clickable { sourceSheet = !sourceSheet }.padding(vertical = 2.dp)
                    )
                    if (sourceSheet) {
                        Spacer(Modifier.height(6.dp))
                        MoreSourcesPanel(
                            ctx = ctx, detailKind = detailKind, onDetailKind = { detailKind = if (detailKind == it) "" else it },
                            treeUri = treeUri, onPickTree = { treePicker.launch(null) }, scanTick = scanTick,
                            onSendSource = { src -> selectedSources.clear(); addSources(listOf(src)); onBanner("已加入待发送文件，点下方设备发送") }
                        )
                    }
                }
            }

            item {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("附近设备", fontFamily = Sans, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
                    Text("手动加 IP", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Teal, modifier = Modifier.clickable { manualDialog = true }.padding(horizontal = 8.dp, vertical = 4.dp))
                    Icon(
                        Icons.Rounded.Refresh, "重新搜索", tint = InkSoft,
                        modifier = Modifier.size(19.dp).clickable {
                            core?.announce(true)
                            Thread { core?.scanSubnetHttp() }.apply { isDaemon = true }.start()
                            onBanner("正在重新搜索附近设备…")
                        }
                    )
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    "本机 ${core?.ownPrimaryIp() ?: "—"}:${core?.httpPort ?: 0} · 对方打开同一页面即可互见",
                    fontFamily = Sans, fontSize = 10.sp, color = InkSoft, modifier = Modifier.padding(horizontal = 16.dp)
                )
            }

            val peers = peersNow
            val legacyTargets = buildList {
                if (client.isConnected && (client.peerFilePort > 0 || client.peerBt != null)) {
                    val t = if (client.peerBt != null) FileTarget.Bt(client.peerBt!!) else FileTarget.Lan(client.peerHost, client.peerFilePort)
                    add(t to "远控已连接设备（兼容通道）")
                }
                if (RemoteServerState.running && RemoteServerState.connectedName != null &&
                    ((RemoteServerState.controllerHost.isNotBlank() && RemoteServerState.controllerFilePort > 0) || RemoteServerState.controllerBt != null)
                ) {
                    val t = if (RemoteServerState.controllerBt != null) FileTarget.Bt(RemoteServerState.controllerBt!!) else FileTarget.Lan(RemoteServerState.controllerHost, RemoteServerState.controllerFilePort)
                    add(t to "${RemoteServerState.connectedName ?: "远控设备"}（兼容通道）")
                }
            }

            if (peers.isEmpty() && legacyTargets.isEmpty()) {
                item {
                    val shape = RoundedCornerShape(20.dp)
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(shape).background(CardWhite.copy(alpha = 0.85f)).border(1.dp, Line, shape).padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Rounded.Devices, null, tint = Teal, modifier = Modifier.size(32.dp))
                        Spacer(Modifier.height(8.dp))
                        Text("正在搜索附近设备…", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "请另一台手机也打开「远控互传 → 传文件」。若路由器隔离多播，点上方「手动加 IP」输入对方 IP 即可直连。",
                            fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 16.sp, color = InkSoft, textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                val chunks = peers.chunked(2)
                items(chunks.size) { rowIdx ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        chunks[rowIdx].forEach { peer ->
                            val p = peer.info
                            PeerCard(
                                alias = p.alias,
                                sub = "${p.deviceModel.take(18)} · ${peer.host}",
                                icon = when (p.deviceType) { "mobile" -> Icons.Rounded.Smartphone; "desktop" -> Icons.Rounded.Computer; else -> Icons.Rounded.Devices },
                                onClick = {
                                    if (selectedSources.isNotEmpty()) {
                                        val batch = selectedSources.toList()
                                        selectedSources.clear()
                                        dispatchSend(peer, batch)
                                    } else {
                                        pendingLegacy = null
                                        pendingPeer = peer
                                        onBanner("已选目标 ${p.alias}，请选择要发的文件")
                                        picker.launch(arrayOf("*/*"))
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (chunks[rowIdx].size == 1) Spacer(Modifier.weight(1f))
                    }
                }
                for (pair in legacyTargets) {
                    item {
                        val (target, label) = pair
                        PeerCard(
                            alias = label, sub = "配对码通道 · 无需发现新协议", icon = Icons.Rounded.Smartphone,
                            onClick = {
                                if (selectedSources.isNotEmpty()) sendViaLegacy(target, label, selectedSources.toList())
                                else { pendingPeer = null; pendingLegacy = target to label; picker.launch(arrayOf("*/*")) }
                            },
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }
            }
        } else {
            item {
                val shape = RoundedCornerShape(22.dp)
                val receiveOn = NearbyShareManager.receiveEnabled(ctx)
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(shape).background(CardWhite).border(1.dp, Line, shape).padding(15.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(TealSoft), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Smartphone, null, tint = Teal, modifier = Modifier.size(24.dp))
                        }
                        Spacer(Modifier.width(11.dp))
                        Column(Modifier.weight(1f)) {
                            Text(NearbyShareManager.alias(ctx), fontFamily = Sans, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Ink)
                            Text(if (receiveOn) "本机 ${core?.ownPrimaryIp() ?: "—"}:${core?.httpPort ?: 0} · 正在接收" else "接收已暂停", fontFamily = Sans, fontSize = 10.5.sp, color = if (receiveOn) InkSoft else Coral)
                        }
                        Switch(checked = receiveOn, onCheckedChange = { NearbyShareManager.setReceiveEnabled(ctx, it) }, colors = SwitchDefaults.colors(checkedTrackColor = Teal, checkedThumbColor = Color.White))
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SmallActionButton("改别名", Modifier.weight(1f)) { aliasDialog = true }
                        SmallActionButton(if (NearbyShareManager.pin(ctx).isBlank()) "设 PIN（可选）" else "PIN: ${NearbyShareManager.pin(ctx)}", Modifier.weight(1.3f)) { pinDialog = true }
                        SmallActionButton("信任设备 (${NearbyShareManager.trusted(ctx).size})", Modifier.weight(1.4f)) { trustedDialog = true }
                    }
                }
            }
            item {
                val shape = RoundedCornerShape(20.dp)
                val qs = NearbyShareManager.quickSave(ctx)
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(shape).background(CardWhite).border(1.dp, Line, shape).padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("快捷保存（免确认）", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink)
                            Text(if (qs) "已开启：任何同网设备发来都会直接保存，公共场所慎用" else "关闭：对方发来先弹窗确认，更安全（默认）", fontFamily = Sans, fontSize = 10.sp, lineHeight = 14.sp, color = if (qs) Coral else InkSoft)
                        }
                        Switch(checked = qs, onCheckedChange = { NearbyShareManager.setQuickSave(ctx, it) }, colors = SwitchDefaults.colors(checkedTrackColor = Teal, checkedThumbColor = Color.White))
                    }
                    Spacer(Modifier.height(10.dp))
                    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(InkSolid).clickable { linkDialog = true }.padding(vertical = 11.dp), contentAlignment = Alignment.Center) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Link, null, tint = Lime, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("链接分享：对方不装 App 也能收文件", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Lime)
                        }
                    }
                }
            }
            item {
                Text("接收保存位置：照片进相册「Pictures/Zhaoxi」，视频进「Movies/Zhaoxi」，其它进「Download/Zhaoxi」。若对方设了 PIN，在「设 PIN」填对方告诉你的数字即可。", fontFamily = Sans, fontSize = 10.sp, lineHeight = 15.sp, color = InkFaint, modifier = Modifier.padding(horizontal = 18.dp))
            }
        }

        // ---------------- 传输记录（LocalSend 式进度 + 速度 + 取消） ----------------
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("传输记录（${itemsNow.size}）", fontFamily = Sans, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
                if (itemsNow.any { it.status == NearbyCore.Status.DONE || it.status == NearbyCore.Status.ERROR || it.status == NearbyCore.Status.CANCELLED }) {
                    Text("清除已完成", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = InkSoft, modifier = Modifier.clickable { core?.clearFinishedItems() }.padding(4.dp))
                }
            }
        }
        if (itemsNow.isEmpty()) {
            item { Text("还没有互传记录。在「发送」页点选一台附近设备开始传输。", fontFamily = Sans, fontSize = 10.5.sp, color = InkFaint, modifier = Modifier.padding(horizontal = 16.dp).clip(RoundedCornerShape(14.dp)).background(CardWhite).padding(12.dp)) }
        } else {
            items(itemsNow.take(30), key = { it.id }) { item ->
                NearbyItemRow(
                    item = item,
                    onCancel = { core?.cancelItem(item.id) },
                    onOpen = {
                        val saved = item.savedRef as? com.zhaoxi.app.remote.SavedFile
                        val intent = saved?.let { RemoteFileStore.openIntent(ctx, it) }
                        if (intent != null) runCatching { ctx.startActivity(intent) } else onBanner("文件已保存到相册或下载目录")
                    }
                )
            }
        }
        item { Spacer(Modifier.height(14.dp)) }
    }

    if (manualDialog) ManualIpDialog(
        onDismiss = { manualDialog = false },
        onSubmit = { ipText ->
            Thread {
                val c = NearbyShareManager.core ?: NearbyShareManager.ensureCore(ctx)
                val (ok, msg) = c.addPeerByAddress(ipText)
                mainPost { onBanner(msg); if (ok) manualDialog = false }
            }.apply { isDaemon = true }.start()
        }
    )
    if (aliasDialog) TextInputDialog(
        title = "本机显示别名", initial = NearbyShareManager.alias(ctx), hint = "如 小宋的手机",
        onDismiss = { aliasDialog = false }, onConfirm = { NearbyShareManager.setAlias(ctx, it); aliasDialog = false }
    )
    if (pinDialog) TextInputDialog(
        title = "接收 PIN（纯数字，留空则不启用 PIN）", initial = NearbyShareManager.pin(ctx), hint = "例如 2580，最长 8 位",
        onDismiss = { pinDialog = false },
        onConfirm = { NearbyShareManager.setPin(ctx, it); pinDialog = false; onBanner(if (it.isBlank()) "已关闭 PIN" else "接收 PIN 已设为 $it") }
    )
    if (trustedDialog) TrustedDevicesDialog(ctx = ctx, onDismiss = { trustedDialog = false })
    if (linkDialog) LinkShareDialog(ctx = ctx, onDismiss = { linkDialog = false }, onBanner = onBanner)
}

private fun mainPost(block: () -> Unit) { android.os.Handler(android.os.Looper.getMainLooper()).post(block) }

private fun sourceLabel(ctx: Context, s: SendSource): String = when (s) {
    is SendSource.FileSource -> s.file.name
    is SendSource.UriSource -> RemoteFileStore.resolve(ctx, s.uri)?.name ?: "已选文件"
    is SendSource.SavedSource -> s.saved.name
}

private fun resolveToEntry(ctx: Context, s: SendSource): NearbyCore.OutgoingEntry? = runCatching {
    when (s) {
        is SendSource.FileSource -> {
            val f = s.file
            if (!f.isFile || f.length() > NearbyProtocol.MAX_FILE_SIZE) return null
            NearbyCore.OutgoingEntry(name = NearbyProtocol.safeFileName(f.name), mime = RemoteFileStore.guessMime(f.name), size = f.length(), file = f)
        }
        is SendSource.UriSource -> {
            val meta = RemoteFileStore.resolve(ctx, s.uri) ?: return null
            if (meta.size > NearbyProtocol.MAX_FILE_SIZE) return null
            val cached = RemoteFileStore.copyToCache(ctx, s.uri, meta.name) ?: return null
            if (cached.length() > NearbyProtocol.MAX_FILE_SIZE) { cached.delete(); return null }
            NearbyCore.OutgoingEntry(name = meta.name, mime = meta.mime, size = cached.length(), file = cached)
        }
        is SendSource.SavedSource -> {
            val f = s.saved.file ?: s.saved.uri?.let { RemoteFileStore.copyToCache(ctx, it, s.saved.name) } ?: return null
            NearbyCore.OutgoingEntry(name = s.saved.name, mime = s.saved.mime, size = f.length(), file = f)
        }
    }
}.getOrNull()

@Composable
private fun SmallActionButton(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(modifier.clip(RoundedCornerShape(50)).background(PaperDeep).clickable(onClick = onClick).padding(horizontal = 4.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
        Text(label, fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Ink, maxLines = 1)
    }
}

@Composable
private fun QuickSourceButton(icon: ImageVector, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(modifier.clip(RoundedCornerShape(14.dp)).background(TealSoft).clickable(onClick = onClick).padding(vertical = 11.dp, horizontal = 8.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = Teal, modifier = Modifier.size(17.dp))
        Spacer(Modifier.width(5.dp))
        Text(label, fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink)
    }
}

@Composable
private fun PeerCard(alias: String, sub: String, icon: ImageVector, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(20.dp)
    Column(modifier.clip(shape).background(CardWhite).border(1.dp, Line, shape).clickable(onClick = onClick).padding(14.dp)) {
        Box(Modifier.size(42.dp).clip(RoundedCornerShape(13.dp)).background(TealSoft), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Teal, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.height(9.dp))
        Text(alias, fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(2.dp))
        Text(sub, fontFamily = Sans, fontSize = 9.5.sp, color = InkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(8.dp))
        Box(Modifier.clip(RoundedCornerShape(50)).background(InkSolid).padding(horizontal = 10.dp, vertical = 4.dp)) {
            Text("点这里发送", fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Lime)
        }
    }
}

@Composable
private fun MoreSourcesPanel(
    ctx: Context, detailKind: String, onDetailKind: (String) -> Unit,
    treeUri: Uri?, onPickTree: () -> Unit, scanTick: Int, onSendSource: (SendSource) -> Unit
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(Paper).clickable { onDetailKind("wechat") }.padding(9.dp)) { Text("💬 微信文件", fontFamily = Sans, fontSize = 10.5.sp, color = Ink) }
        Box(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(Paper).clickable { onDetailKind("qq") }.padding(9.dp)) { Text("🐧 QQ 文件", fontFamily = Sans, fontSize = 10.5.sp, color = Ink) }
    }
    if (detailKind.isNotBlank() || treeUri != null) {
        Spacer(Modifier.height(7.dp))
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(PaperDeep).clickable(onClick = onPickTree).padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
            Text("授权微信 / QQ 文件夹（Android 11+ 首次点一次）", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Ink)
        }
        val direct = RemoteFileSources.canDirectScan(ctx)
        @Suppress("UNUSED_VARIABLE") val t = scanTick
        val files = if (direct) RemoteFileSources.scanDirs(RemoteFileSources.candidates(detailKind.ifBlank { "wechat" }), 20).map { SendSource.FileSource(it) }
        else treeUri?.let { uri -> RemoteFileSources.listTree(ctx, uri, 30).map { u -> SendSource.UriSource(u.uri) } }.orEmpty()
        Spacer(Modifier.height(5.dp))
        Text("找到 ${files.size} 个（点文件名加入待发送）：", fontFamily = Sans, fontSize = 10.sp, color = InkSoft)
        for (f in files.take(8)) {
            val name = if (f is SendSource.FileSource) f.file.name else "目录中的文件"
            val size = if (f is SendSource.FileSource) RemoteFileProtocol.formatSize(f.file.length()) else ""
            Row(
                Modifier.fillMaxWidth().padding(top = 4.dp).clip(RoundedCornerShape(10.dp)).background(Paper).clickable { onSendSource(f) }.padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(name, fontFamily = Sans, fontSize = 10.5.sp, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text(size, fontFamily = Sans, fontSize = 9.sp, color = InkFaint)
            }
        }
    }
}

@Composable
private fun NearbyItemRow(item: NearbyCore.Item, onCancel: () -> Unit, onOpen: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    val active = item.status == NearbyCore.Status.WAITING || item.status == NearbyCore.Status.TRANSFERRING || item.status == NearbyCore.Status.PREPARING
    val statusText = when (item.status) {
        NearbyCore.Status.PREPARING -> item.message.ifBlank { "准备文件中…" }
        NearbyCore.Status.WAITING -> item.message.ifBlank { "等待对方确认接收…" }
        NearbyCore.Status.TRANSFERRING -> {
            val pct = item.transferred * 100 / item.size.coerceAtLeast(1L)
            val sp = NearbyProtocol.formatSpeed(item.speedBps)
            "${pct}% · ${NearbyProtocol.formatBytes(item.transferred)} / ${NearbyProtocol.formatBytes(item.size)}" + if (sp.isNotBlank()) " · $sp" else ""
        }
        NearbyCore.Status.DONE -> if (item.dir == NearbyCore.Dir.RECEIVE) "已完成" else item.message.ifBlank { "已发送完成" }
        NearbyCore.Status.CANCELLED -> item.message.ifBlank { "已取消" }
        NearbyCore.Status.ERROR -> item.message.ifBlank { "失败" }
    }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(shape).background(CardWhite)
            .border(1.dp, if (item.status == NearbyCore.Status.ERROR) Coral.copy(alpha = 0.5f) else Line, shape).padding(horizontal = 12.dp, vertical = 9.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(30.dp).clip(RoundedCornerShape(9.dp)).background(if (item.dir == NearbyCore.Dir.SEND) InkSolid else TealSoft), contentAlignment = Alignment.Center) {
                Text(if (item.dir == NearbyCore.Dir.SEND) "↑" else "↓", fontFamily = Sans, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = if (item.dir == NearbyCore.Dir.SEND) Lime else Teal)
            }
            Spacer(Modifier.width(9.dp))
            Column(Modifier.weight(1f)) {
                val prefix = when (item.dir) { NearbyCore.Dir.SEND -> "发给 ${item.peerName} · "; NearbyCore.Dir.BROWSER_DOWNLOAD -> "浏览器下载 · "; NearbyCore.Dir.RECEIVE -> "来自 ${item.peerName} · " }
                Text("$prefix${item.name}", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(statusText, fontFamily = Sans, fontSize = 10.sp, color = if (item.status == NearbyCore.Status.ERROR) Coral else InkSoft, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(6.dp))
            if (active) {
                Box(Modifier.clip(RoundedCornerShape(50)).background(CoralSoft).clickable(onClick = onCancel).padding(horizontal = 9.dp, vertical = 5.dp)) {
                    Text("取消", fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Coral)
                }
            } else if (item.status == NearbyCore.Status.DONE && item.dir == NearbyCore.Dir.RECEIVE) {
                Box(Modifier.clip(RoundedCornerShape(50)).background(TealSoft).clickable(onClick = onOpen).padding(horizontal = 10.dp, vertical = 5.dp)) {
                    Text("打开", fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Teal)
                }
            }
        }
        if (active && item.size > 0) {
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(progress = { (item.transferred.toFloat() / item.size.coerceAtLeast(1L)).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(50)), color = Teal, trackColor = PaperDeep)
        }
    }
}

/** 接收确认弹窗宿主：放在 RemoteScreen 根部，切到任意 Tab 都能弹出确认。 */
@Composable
fun NearbyPromptHost(onBanner: (String) -> Unit) {
    val uiTick = NearbyShareManager.uiTick.intValue
    val ctx = LocalContext.current
    val prompts = remember(uiTick) { NearbyShareManager.core?.pendingPrompts().orEmpty() }
    val prompt = prompts.firstOrNull() ?: return
    NearbyPromptDialog(prompt = prompt, queuedCount = prompts.size - 1) { accepted, trust ->
        NearbyShareManager.answerPrompt(ctx, prompt.sessionId, accepted, trust)
    }
}

@Composable
private fun NearbyPromptDialog(prompt: NearbyCore.Prompt, queuedCount: Int, onAnswer: (Set<String>, Boolean) -> Unit) {
    val selected = remember(prompt.sessionId) { mutableStateListOf<String>().apply { addAll(prompt.files.map { it.id }) } }
    val totalSelectedSize = prompt.files.filter { it.id in selected }.sumOf { it.size }
    AnimatedAppDialog(onDismissRequest = { onAnswer(emptySet(), false) }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val shape = RoundedCornerShape(26.dp)
        Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp).clip(shape).background(Paper).border(1.dp, Line, shape).padding(18.dp)) {
            Text("📥 收到文件传输请求", fontFamily = Sans, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Ink)
            Spacer(Modifier.height(4.dp))
            Text("来自 ${prompt.from.alias}（${prompt.from.deviceModel} · ${prompt.fromHost}）", fontFamily = Sans, fontSize = 11.sp, color = InkSoft)
            if (queuedCount > 0) Text("后面还有 $queuedCount 个设备在排队请求", fontFamily = Sans, fontSize = 10.sp, color = Teal)
            Spacer(Modifier.height(8.dp))
            Text("已选 ${selected.size} / ${prompt.files.size} 个文件 · ${NearbyProtocol.formatBytes(totalSelectedSize)}", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Teal)
            Spacer(Modifier.height(6.dp))
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 210.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                items(prompt.files, key = { it.id }) { f ->
                    val on = f.id in selected
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (on) TealSoft else CardWhite).clickable { if (on) selected.remove(f.id) else selected.add(f.id) }.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(if (on) "☑" else "☐", fontFamily = Sans, fontSize = 14.sp, color = if (on) Teal else InkFaint)
                        Spacer(Modifier.width(7.dp))
                        Text(f.fileName, fontFamily = Sans, fontSize = 11.sp, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Text(NearbyProtocol.formatBytes(f.size), fontFamily = Sans, fontSize = 10.sp, color = InkSoft)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.weight(1f).clip(RoundedCornerShape(50)).background(CoralSoft).clickable { onAnswer(emptySet(), false) }.padding(vertical = 11.dp), contentAlignment = Alignment.Center) {
                    Text("拒绝", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Coral)
                }
                Box(Modifier.weight(1.4f).clip(RoundedCornerShape(50)).background(InkSolid).clickable(enabled = selected.isNotEmpty()) { onAnswer(selected.toSet(), false) }.padding(vertical = 11.dp), contentAlignment = Alignment.Center) {
                    Text("接收${if (selected.size < prompt.files.size) "所选" else ""}", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (selected.isNotEmpty()) Lime else InkFaint)
                }
            }
            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(PaperDeep).clickable { onAnswer(prompt.files.map { it.id }.toSet(), true) }.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                Text("信任此设备并接收全部（以后自动接收）", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Teal)
            }
        }
    }
}

@Composable
private fun ManualIpDialog(onDismiss: () -> Unit, onSubmit: (String) -> Unit) {
    var ip by remember { mutableStateOf("") }
    AnimatedAppDialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp).clip(RoundedCornerShape(24.dp)).background(Paper).padding(18.dp)) {
            Text("手动添加设备 IP", fontFamily = Sans, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Ink)
            Spacer(Modifier.height(6.dp))
            Text("让对方在「接收」页查看本机 IP 告诉你；组播被路由器隔离时用这个最可靠。", fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft)
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(value = ip, onValueChange = { ip = it }, singleLine = true, modifier = Modifier.fillMaxWidth(), placeholder = { Text("如 192.168.1.105 或 192.168.1.105:端口", fontFamily = Sans, fontSize = 11.sp, color = InkFaint) }, colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Teal, unfocusedBorderColor = Line))
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.weight(1f).clip(RoundedCornerShape(50)).background(PaperDeep).clickable(onClick = onDismiss).padding(vertical = 10.dp), contentAlignment = Alignment.Center) { Text("取消", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink) }
                Box(Modifier.weight(1f).clip(RoundedCornerShape(50)).background(InkSolid).clickable(enabled = ip.isNotBlank()) { onSubmit(ip) }.padding(vertical = 10.dp), contentAlignment = Alignment.Center) { Text("连接", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Lime) }
            }
        }
    }
}

@Composable
private fun TextInputDialog(title: String, initial: String, hint: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AnimatedAppDialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp).clip(RoundedCornerShape(24.dp)).background(Paper).padding(18.dp)) {
            Text(title, fontFamily = Sans, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = Ink)
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = true, modifier = Modifier.fillMaxWidth(), placeholder = { Text(hint, fontFamily = Sans, fontSize = 12.sp, color = InkFaint) }, colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Teal, unfocusedBorderColor = Line))
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.weight(1f).clip(RoundedCornerShape(50)).background(PaperDeep).clickable(onClick = onDismiss).padding(vertical = 10.dp), contentAlignment = Alignment.Center) { Text("取消", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink) }
                Box(Modifier.weight(1f).clip(RoundedCornerShape(50)).background(InkSolid).clickable { onConfirm(text) }.padding(vertical = 10.dp), contentAlignment = Alignment.Center) { Text("保存", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Lime) }
            }
        }
    }
}

@Composable
private fun TrustedDevicesDialog(ctx: Context, onDismiss: () -> Unit) {
    var refresh by remember { mutableIntStateOf(0) }
    AnimatedAppDialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp).clip(RoundedCornerShape(24.dp)).background(Paper).padding(18.dp)) {
            Text("信任设备（自动免确认接收）", fontFamily = Sans, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Ink)
            Spacer(Modifier.height(6.dp))
            @Suppress("UNUSED_VARIABLE") val r = refresh
            val trusted = NearbyShareManager.trusted(ctx)
            val peers = NearbyShareManager.core?.peersList().orEmpty()
            if (trusted.isEmpty()) {
                Text("暂无信任设备。收到文件请求时点「信任此设备并接收全部」即可加入。", fontFamily = Sans, fontSize = 11.sp, lineHeight = 17.sp, color = InkSoft)
            } else {
                for (fp in trusted) {
                    val match = peers.firstOrNull { it.info.fingerprint == fp }
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(12.dp)).background(CardWhite).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(match?.info?.alias ?: "已信任设备（当前不在线）", fontFamily = Sans, fontSize = 11.5.sp, color = Ink, modifier = Modifier.weight(1f))
                        Text("移除", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Coral, modifier = Modifier.clickable { NearbyShareManager.untrustDevice(ctx, fp); refresh++ })
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(InkSolid).clickable(onClick = onDismiss).padding(vertical = 10.dp), contentAlignment = Alignment.Center) { Text("关闭", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Lime) }
        }
    }
}

@Composable
private fun LinkShareDialog(ctx: Context, onDismiss: () -> Unit, onBanner: (String) -> Unit) {
    val core = NearbyShareManager.core ?: NearbyShareManager.ensureCore(ctx)
    var activeUrl by remember { mutableStateOf(if (core.hasActiveShare()) core.activeShareUrl() else "") }
    var countText by remember { mutableStateOf("") }
    var linkPin by remember { mutableStateOf("") }
    val sharePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            val pinSnapshot = linkPin
            Thread {
                val shared = uris.mapNotNull { u ->
                    val meta = RemoteFileStore.resolve(ctx, u) ?: return@mapNotNull null
                    val cached = RemoteFileStore.copyToCache(ctx, u, meta.name) ?: return@mapNotNull null
                    NearbyCore.SharedSource(id = java.util.UUID.randomUUID().toString().take(8), name = meta.name, size = cached.length(), mime = meta.mime, openStream = { java.io.FileInputStream(cached) })
                }
                if (shared.isNotEmpty()) {
                    val sid = core.startShareLink(shared, pin = pinSnapshot)
                    val url = "http://${core.ownPrimaryIp()}:${core.httpPort}/?s=$sid" + (if (pinSnapshot.isNotEmpty()) "&pin=$pinSnapshot" else "")
                    mainPost { activeUrl = url; countText = "${shared.size} 个文件 · ${NearbyProtocol.formatBytes(shared.sumOf { it.size })}" }
                } else mainPost { onBanner("选中的文件读不到") }
            }.apply { isDaemon = true }.start()
        }
    }
    AnimatedAppDialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp).clip(RoundedCornerShape(24.dp)).background(Paper).padding(18.dp)) {
            Text("🔗 链接分享（对方无需安装 App）", fontFamily = Sans, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Ink)
            Spacer(Modifier.height(5.dp))
            Text("选文件后生成局域网下载网址，同一 Wi-Fi 下的电脑、iPhone、平板用浏览器打开就能下载。", fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 16.sp, color = InkSoft)
            Spacer(Modifier.height(10.dp))
            if (activeUrl.isBlank()) {
                OutlinedTextField(value = linkPin, onValueChange = { linkPin = it.filter { c -> c.isDigit() }.take(8) }, singleLine = true, modifier = Modifier.fillMaxWidth(), placeholder = { Text("可选 PIN（留空则打开网址即可下载）", fontFamily = Sans, fontSize = 12.sp, color = InkFaint) }, colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Teal, unfocusedBorderColor = Line))
                Spacer(Modifier.height(12.dp))
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(InkSolid).clickable { sharePicker.launch(arrayOf("*/*")) }.padding(vertical = 11.dp), contentAlignment = Alignment.Center) { Text("选择要分享的文件", fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Lime) }
            } else {
                Text(countText, fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Teal)
                Spacer(Modifier.height(6.dp))
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(TealSoft).padding(12.dp)) { Text(activeUrl, fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink) }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f).clip(RoundedCornerShape(50)).background(PaperDeep).clickable {
                        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                        cm.setPrimaryClip(android.content.ClipData.newPlainText("zhaoxi_share_link", activeUrl))
                        onBanner("下载链接已复制")
                    }.padding(vertical = 10.dp), contentAlignment = Alignment.Center) { Text("复制链接", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Ink) }
                    Box(Modifier.weight(1f).clip(RoundedCornerShape(50)).background(Teal).clickable {
                        runCatching { ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, "同一 Wi-Fi 下点链接下载文件：$activeUrl") }, "发送链接").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    }.padding(vertical = 10.dp), contentAlignment = Alignment.Center) { Text("发送链接", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color.White) }
                }
                Spacer(Modifier.height(8.dp))
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(CoralSoft).clickable {
                    val sid = Regex("""[?&]s=([^&]+)""").find(activeUrl)?.groupValues?.get(1)
                    if (sid != null) core.stopShareLink(sid)
                    activeUrl = ""
                    onBanner("链接分享已停止")
                }.padding(vertical = 8.dp), contentAlignment = Alignment.Center) { Text("停止分享", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Coral) }
            }
            Spacer(Modifier.height(10.dp))
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(InkSolid).clickable(onClick = onDismiss).padding(vertical = 10.dp), contentAlignment = Alignment.Center) { Text("完成", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Lime) }
        }
    }
}
