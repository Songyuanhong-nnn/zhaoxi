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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.zhaoxi.app.remote.FileTarget
import com.zhaoxi.app.remote.RemoteClient
import com.zhaoxi.app.remote.RemoteControlService
import com.zhaoxi.app.remote.RemoteFileProtocol
import com.zhaoxi.app.remote.RemoteFileSources
import com.zhaoxi.app.remote.RemoteFileStore
import com.zhaoxi.app.remote.RemoteFileTransfer
import com.zhaoxi.app.remote.RemoteServerState
import com.zhaoxi.app.remote.SendSource
import com.zhaoxi.app.ui.AppLang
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
import com.zhaoxi.app.ui.theme.OnLime
import com.zhaoxi.app.ui.theme.Paper
import com.zhaoxi.app.ui.theme.PaperDeep
import com.zhaoxi.app.ui.theme.Sans
import com.zhaoxi.app.ui.theme.Teal
import com.zhaoxi.app.ui.theme.TealSoft
import java.io.File

/**
 * v2.8.0 · 同一 App 双端文件互传（打印店式来源选择）：
 * 与远控共用配对码和 Wi-Fi / 热点 / 蓝牙，文件走独立二进制通道，照片 / 视频 / 文档均可双向发送。
 * 来源覆盖：手机相册、手机文档、微信文件 / 相册、QQ 文件 / 相册、系统分享到朝夕、最近传输重发。
 */
@Composable
fun RemoteFileSharePane(
    client: RemoteClient,
    pin: String,
    onBanner: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val main = remember { android.os.Handler(android.os.Looper.getMainLooper()) }
    val items = remember { mutableStateListOf<RemoteFileTransfer.Item>() }
    var sourceSheet by remember { mutableStateOf(false) }
    var detailKind by remember { mutableStateOf("") } // "" | "wechat" | "qq"
    var treeUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var lastOpenAppAt by remember { mutableLongStateOf(0L) }
    var sharedCount by remember { mutableStateOf(RemoteFileTransfer.pendingShared.size) }
    var scanTick by remember { mutableStateOf(0) }

    // 仅订阅传输进度，所有 UI 更新回主线程
    DisposableEffect(Unit) {
        RemoteFileTransfer.onUpdate = { item ->
            main.post {
                val idx = items.indexOfFirst { it.id == item.id }
                if (idx >= 0) items[idx] = item.copy() else items.add(0, item.copy())
            }
        }
        RemoteFileTransfer.pinProvider = { pin.ifBlank { RemoteServerState.pin } }
        RemoteFileTransfer.selfName = { com.zhaoxi.app.remote.remoteDeviceName() }
        onDispose { RemoteFileTransfer.onUpdate = null }
    }

    // 服务状态刷新（被控端连接方向 / 对方发来文件提醒）
    LaunchedEffect(Unit) {
        while (true) {
            scanTick++
            sharedCount = RemoteFileTransfer.pendingShared.size
            kotlinx.coroutines.delay(900L)
        }
    }

    val controllerReady = client.isConnected && (client.peerFilePort > 0 || client.peerBt != null)
    val targetReady = RemoteServerState.running && RemoteServerState.connectedName != null &&
        ((RemoteServerState.controllerHost.isNotBlank() && RemoteServerState.controllerFilePort > 0) ||
            RemoteServerState.controllerBt != null)
    val canSend = controllerReady || targetReady
    val peerName = if (controllerReady) client.peerRom.ifBlank { "另一台朝夕" } else RemoteServerState.connectedName ?: ""

    fun resolveTarget(): Pair<FileTarget, String>? = when {
        controllerReady && client.peerBt != null ->
            FileTarget.Bt(client.peerBt!!) to (RemoteServerState.connectedName ?: "另一台朝夕")
        controllerReady && client.peerHost.isNotBlank() ->
            FileTarget.Lan(client.peerHost, client.peerFilePort) to "另一台朝夕"
        targetReady && RemoteServerState.controllerBt != null ->
            FileTarget.Bt(RemoteServerState.controllerBt!!) to (RemoteServerState.connectedName ?: "控制端")
        targetReady ->
            FileTarget.Lan(RemoteServerState.controllerHost, RemoteServerState.controllerFilePort) to (RemoteServerState.connectedName ?: "控制端")
        else -> null
    }

    fun send(sources: List<SendSource>) {
        val pair = resolveTarget()
        if (pair == null) {
            onBanner(AppLang.t("还没有连接另一台朝夕：先在「被控端」开启接受远控并填配对码，或连接后被控端再发文件", "Not connected yet — start accepting on the other phone and pair first"))
            return
        }
        val (target, name) = pair
        val isFromTarget = targetReady && !controllerReady
        var ok = 0
        for (s in sources) {
            val pre: ((String, String, Long) -> Unit)? = if (isFromTarget) { n, m, sz -> RemoteControlService.notifyController(n, m, sz) } else null
            if (RemoteFileTransfer.send(context, target, s, name, pre) != null) ok++
        }
        synchronized(RemoteFileTransfer.pendingShared) {
            RemoteFileTransfer.pendingShared.removeAll { s -> sources.any { it === s } }
        }
        sharedCount = RemoteFileTransfer.pendingShared.size
        if (ok > 0) sourceSheet = false
        else onBanner(AppLang.t("这些文件读不到或超过 2 GB，换一个文件试试", "Could not read these files or they exceed 2 GB"))
    }

    fun sendUris(uris: List<Uri>) {
        send(uris.map { SendSource.UriSource(it) })
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) sendUris(uris)
    }
    val treePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            treeUri = uri
        }
    }

    Column(modifier.fillMaxWidth().background(Paper)) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            item {
                // 连接状态卡
                val shape = RoundedCornerShape(20.dp)
                Column(
                    Modifier.fillMaxWidth().clip(shape).background(CardWhite)
                        .border(1.dp, Line.copy(alpha = 0.8f), shape).padding(13.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(9.dp).clip(CircleShape).background(if (canSend) Teal else Coral))
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (canSend) AppLang.t("已连接：$peerName", "Connected: $peerName")
                                else AppLang.t("等待连接另一台朝夕", "Waiting for the other Zhaoxi"),
                                fontFamily = Sans, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Ink
                            )
                            Text(
                                if (controllerReady) AppLang.t("控制端 → 被控端（可双向）", "Controller → controlled (two-way)")
                                else if (targetReady) AppLang.t("被控端 → 控制端（可双向）", "Controlled → controller (two-way)")
                                else AppLang.t("配对码在「被控端」页；同一 Wi-Fi / 热点或蓝牙", "Pairing code is on the Be controlled tab; same Wi-Fi / hotspot or Bluetooth"),
                                fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft
                            )
                        }
                    }
                    if (RemoteServerState.incomingNotice != null) {
                        Spacer(Modifier.height(7.dp))
                        Text(
                            AppLang.t("对方正在发来：${RemoteServerState.incomingNotice}", "Incoming: ${RemoteServerState.incomingNotice}"),
                            fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Teal
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Box(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(if (canSend) InkSolid else PaperDeep)
                            .clickable { sourceSheet = !sourceSheet }
                            .padding(vertical = 11.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.AttachFile, null, tint = if (canSend) Lime else InkSoft, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                AppLang.t("选择照片 / 视频 / 文件发送", "Pick photos / videos / files to send"),
                                fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold,
                                color = if (canSend) Lime else Ink
                            )
                        }
                    }
                }
            }

            // 外部分享队列（微信 / QQ / WPS 等 App 点「分享到朝夕」）
            if (sharedCount > 0) {
                item {
                    val shape = RoundedCornerShape(18.dp)
                    Row(
                        Modifier.fillMaxWidth().clip(shape).background(TealSoft).border(1.dp, Teal.copy(alpha = 0.35f), shape)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                AppLang.t("来自微信 / QQ / 其他 App 的分享：$sharedCount 个文件", "Shared from WeChat / QQ / other apps: $sharedCount file(s)"),
                                fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink
                            )
                            Text(
                                AppLang.t("已缓存，连接后可直接发给另一台设备", "Cached — send to the other device once connected"),
                                fontFamily = Sans, fontSize = 10.sp, color = InkSoft
                            )
                        }
                        Box(
                            Modifier.clip(RoundedCornerShape(50)).background(InkSolid).clickable {
                                send(ArrayList(RemoteFileTransfer.pendingShared))
                            }.padding(horizontal = 12.dp, vertical = 7.dp)
                        ) {
                            Text(AppLang.t("发送", "Send"), fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Lime)
                        }
                    }
                }
            }

            // 来源面板
            if (sourceSheet) {
                item {
                    val shape = RoundedCornerShape(20.dp)
                    Column(
                        Modifier.fillMaxWidth().clip(shape).background(CardWhite)
                            .border(1.dp, Line.copy(alpha = 0.8f), shape).padding(13.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                AppLang.t("从哪里选文件", "Choose source"),
                                fontFamily = Sans, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Ink,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(Icons.Rounded.Close, null, tint = InkSoft,
                                modifier = Modifier.size(18.dp).clickable { sourceSheet = false; detailKind = "" })
                        }
                        Spacer(Modifier.height(8.dp))
                        SourceRow(Icons.Rounded.PhotoLibrary, AppLang.t("手机相册", "Phone gallery"),
                            AppLang.t("照片 + 视频（含微信 / QQ 保存的聊天图片）", "Photos + videos, including chat images saved by WeChat / QQ")) {
                            picker.launch(arrayOf("image/*", "video/*"))
                        }
                        SourceRow(Icons.Rounded.FolderOpen, AppLang.t("手机文档", "Phone documents"),
                            AppLang.t("PDF / Word / Excel / PPT / 压缩包 / 任意文件", "PDF / Word / Excel / PPT / archives / any file")) {
                            picker.launch(arrayOf("*/*"))
                        }
                        SourceRow(Icons.Rounded.Image, AppLang.t("微信文件 / 相册", "WeChat files / album"),
                            AppLang.t("扫描微信下载目录 / 授权文件夹 / 分享到朝夕", "Scan WeChat folder / grant folder / share to Zhaoxi")) {
                            detailKind = if (detailKind == "wechat") "" else "wechat"
                        }
                        SourceRow(Icons.Rounded.VideoLibrary, AppLang.t("QQ 文件 / 相册", "QQ files / album"),
                            AppLang.t("扫描 QQ 接收目录 / 授权文件夹 / 分享到朝夕", "Scan QQ folder / grant folder / share to Zhaoxi")) {
                            detailKind = if (detailKind == "qq") "" else "qq"
                        }
                        if (detailKind.isNotBlank() || treeUri != null) {
                            Spacer(Modifier.height(6.dp))
                            Box(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(PaperDeep)
                                    .clickable { treePicker.launch(null) }
                                    .padding(vertical = 9.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    AppLang.t("授权微信 / QQ 文件夹（Android 11+ 必选一次）", "Grant access to WeChat / QQ folder (Android 11+ once)"),
                                    fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Ink
                                )
                            }
                            Spacer(Modifier.height(5.dp))
                            Text(
                                AppLang.t("或：在微信 / QQ 里打开文件 → 分享 → 更多 → 朝夕，会直接出现在上方「来自分享」里", "Or: in WeChat / QQ open a file → Share → More → Zhaoxi; it appears in Shared above"),
                                fontFamily = Sans, fontSize = 10.sp, lineHeight = 14.sp, color = InkSoft
                            )
                            val direct = RemoteFileSources.canDirectScan(context)
                            val pkg = if (detailKind == "qq") "com.tencent.mobileqq" else "com.tencent.mm"
                            @Suppress("UNUSED_VARIABLE") val tick = scanTick
                            val files = if (direct) RemoteFileSources.scanDirs(RemoteFileSources.candidates(detailKind), 30).map { SendSource.FileSource(it) }
                            else {
                                val t = treeUri
                                if (t != null) RemoteFileSources.listTree(context, t, 40).map { SendSource.UriSource(it.uri) } else emptyList()
                            }
                            Spacer(Modifier.height(6.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    if (direct) AppLang.t("可直接读取：${files.size} 个文件", "Direct access: ${files.size} file(s)")
                                    else if (treeUri != null) AppLang.t("授权目录：${files.size} 个文件", "Granted folder: ${files.size} file(s)")
                                    else AppLang.t("系统限制：Android 11+ 需授权目录或用分享", "Android 11+ requires folder grant or Share"),
                                    fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft, modifier = Modifier.weight(1f)
                                )
                                if (RemoteFileSources.isAppInstalled(context, pkg)) {
                                    Box(
                                        Modifier.clip(RoundedCornerShape(50)).background(InkSolid)
                                            .clickable {
                                                val nowMs = System.currentTimeMillis()
                                                if (nowMs - lastOpenAppAt > 2000L) {
                                                    lastOpenAppAt = nowMs
                                                    RemoteFileSources.launchApp(context, pkg)
                                                }
                                            }
                                            .padding(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Text(if (detailKind == "qq") "打开QQ" else "打开微信", fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Lime)
                                    }
                                }
                            }
                            val shown = files.take(8)
                            for (f in shown) {
                                val label = when (f) {
                                    is SendSource.FileSource -> f.file.name
                                    else -> AppLang.t("授权目录文件", "File in granted folder")
                                }
                                val size = when (f) {
                                    is SendSource.FileSource -> f.file.length()
                                    else -> 0L
                                }
                                Spacer(Modifier.height(3.dp))
                                Row(
                                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Paper)
                                        .clickable { send(listOf(f)) }.padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(label, fontFamily = Sans, fontSize = 10.5.sp, color = Ink,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (size > 0) RemoteFileProtocol.formatSize(size) else "",
                                        fontFamily = Sans, fontSize = 9.5.sp, color = InkFaint)
                                }
                            }
                        }
                    }
                }
            }

            // 传输记录
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        AppLang.t("传输记录", "Transfers"),
                        fontFamily = Sans, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Ink,
                        modifier = Modifier.weight(1f)
                    )
                    if (items.isNotEmpty()) {
                        Icon(Icons.Rounded.Refresh, null, tint = InkFaint,
                            modifier = Modifier.size(17.dp).clickable {
                                items.removeAll { it.status == RemoteFileTransfer.Status.DONE || it.status == RemoteFileTransfer.Status.CANCELLED || it.status == RemoteFileTransfer.Status.ERROR }
                            })
                    }
                }
            }
            if (items.isEmpty()) {
                item {
                    Text(
                        AppLang.t("还没有传输记录。选一张照片或一份文档，发到另一台朝夕试试。", "No transfers yet. Pick a photo or document to send to the other Zhaoxi."),
                        fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, color = InkFaint,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                            .background(CardWhite.copy(alpha = 0.7f)).padding(12.dp)
                    )
                }
            } else {
                items(items, key = { it.id }) { it ->
                    TransferRow(context, it, canSend, onCancel = { RemoteFileTransfer.cancel(it.id) },
                        onSend = { it.source?.let { src -> send(listOf(src)) } }, onBanner = onBanner)
                }
            }
            item {
                Spacer(Modifier.height(8.dp))
                Text(
                    AppLang.t(
                        "· 两台朝夕用同一配对码，走同一 Wi-Fi / 热点或蓝牙，不经任何服务器；\n· 文件走独立通道，传视频时不影响翻页与点击；\n· 收到的照片进相册、视频进「Movies/Zhaoxi」、文档进「Download/Zhaoxi」；\n· 单文件上限 2 GB，传输带 SHA-256 校验，失败自动清除半成品。",
                        "· Same pairing code, same Wi-Fi / hotspot or Bluetooth; no server involved.\n· Files use a separate channel so videos never block remote taps.\n· Received photos go to Gallery, videos to Movies/Zhaoxi, documents to Download/Zhaoxi.\n· Max 2 GB per file, SHA-256 verified, partial files removed on failure."
                    ),
                    fontFamily = Sans, fontSize = 10.sp, lineHeight = 15.sp, color = InkFaint
                )
            }
        }
    }
}

@Composable
private fun SourceRow(icon: ImageVector, title: String, sub: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(Paper).clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(32.dp).clip(RoundedCornerShape(10.dp)).background(TealSoft), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Teal, modifier = Modifier.size(16.dp))
        }
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink)
            Text(sub, fontFamily = Sans, fontSize = 9.5.sp, color = InkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.Rounded.Send, null, tint = InkFaint, modifier = Modifier.size(14.dp))
    }
    Spacer(Modifier.height(5.dp))
}

@Composable
private fun TransferRow(
    context: Context,
    item: RemoteFileTransfer.Item,
    canSend: Boolean,
    onCancel: () -> Unit,
    onSend: () -> Unit,
    onBanner: (String) -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    val done = item.status == RemoteFileTransfer.Status.DONE
    val active = item.status == RemoteFileTransfer.Status.TRANSFERRING || item.status == RemoteFileTransfer.Status.WAITING
    val statusText = when (item.status) {
        RemoteFileTransfer.Status.WAITING -> AppLang.t("准备中", "Preparing")
        RemoteFileTransfer.Status.TRANSFERRING -> AppLang.t("${item.transferred * 100 / item.size.coerceAtLeast(1)}% · ${RemoteFileProtocol.formatSize(item.transferred)} / ${RemoteFileProtocol.formatSize(item.size)}",
            "${item.transferred * 100 / item.size.coerceAtLeast(1)}% · ${RemoteFileProtocol.formatSize(item.transferred)} / ${RemoteFileProtocol.formatSize(item.size)}")
        RemoteFileTransfer.Status.DONE -> AppLang.t("已完成 · ${item.saved?.displayLocation ?: ""}", "Done · ${item.saved?.displayLocation ?: ""}")
        RemoteFileTransfer.Status.CANCELLED -> AppLang.t("已取消", "Cancelled")
        RemoteFileTransfer.Status.ERROR -> AppLang.t("失败：${item.error}", "Failed: ${item.error}")
    }
    Column(
        Modifier.fillMaxWidth().clip(shape).background(CardWhite)
            .border(1.dp, Line.copy(alpha = 0.75f), shape).padding(horizontal = 12.dp, vertical = 9.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(30.dp).clip(RoundedCornerShape(9.dp))
                .background(if (item.direction == RemoteFileTransfer.Direction.SEND) InkSolid else TealSoft),
                contentAlignment = Alignment.Center) {
                Icon(
                    if (item.direction == RemoteFileTransfer.Direction.SEND) Icons.Rounded.Send else Icons.Rounded.AttachFile,
                    null, tint = if (item.direction == RemoteFileTransfer.Direction.SEND) Lime else Teal,
                    modifier = Modifier.size(15.dp)
                )
            }
            Spacer(Modifier.width(9.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "${if (item.direction == RemoteFileTransfer.Direction.SEND) "↑ " else "↓ "}${item.name}",
                    fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Text(
                    statusText, fontFamily = Sans, fontSize = 10.sp,
                    color = if (item.status == RemoteFileTransfer.Status.ERROR) Coral else InkSoft,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
            Box(
                Modifier.clip(RoundedCornerShape(50))
                    .background(if (active) CoralSoft else PaperDeep)
                    .clickable {
                        when {
                            active -> onCancel()
                            done && item.direction == RemoteFileTransfer.Direction.RECEIVE -> {
                                val intent = item.saved?.let { RemoteFileStore.openIntent(context, it) }
                                if (intent != null) runCatching { context.startActivity(intent) }
                                else onBanner(AppLang.t("系统里没有能打开该文件的 App", "No app can open this file"))
                            }
                            done && canSend -> onSend()
                        }
                    }.padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text(
                    when {
                        active -> AppLang.t("取消", "Cancel")
                        done && item.direction == RemoteFileTransfer.Direction.RECEIVE -> AppLang.t("打开", "Open")
                        done -> AppLang.t("重发", "Resend")
                        else -> AppLang.t("重试", "Retry")
                    },
                    fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold,
                    color = if (active) Coral else Ink
                )
            }
        }
        if (active) {
            Spacer(Modifier.height(7.dp))
            LinearProgressIndicator(
                progress = { (item.transferred.toFloat() / item.size.coerceAtLeast(1L)).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(50)),
                color = Teal, trackColor = PaperDeep
            )
        }
    }
}
