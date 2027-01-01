package com.zhaoxi.app.ui.screens
import com.zhaoxi.app.ui.components.AnimatedAppDialog

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.zhaoxi.app.state.ZhaoxiState
import com.zhaoxi.app.sync.CloudAuth
import com.zhaoxi.app.ui.AppLang
import com.zhaoxi.app.ui.components.PressBox
import com.zhaoxi.app.ui.components.Text
import com.zhaoxi.app.ui.theme.CardWhite
import com.zhaoxi.app.ui.theme.AmberSoft
import com.zhaoxi.app.ui.theme.Coral
import com.zhaoxi.app.ui.theme.CoralSoft
import com.zhaoxi.app.ui.theme.Display
import com.zhaoxi.app.ui.theme.Ink
import com.zhaoxi.app.ui.theme.InkFaint
import com.zhaoxi.app.ui.theme.InkSoft
import com.zhaoxi.app.ui.theme.InkSolid
import com.zhaoxi.app.ui.theme.Lime
import com.zhaoxi.app.ui.theme.Line
import com.zhaoxi.app.ui.theme.LimeSoft
import com.zhaoxi.app.ui.theme.OnLime
import com.zhaoxi.app.ui.theme.Paper
import com.zhaoxi.app.ui.theme.PaperDeep
import com.zhaoxi.app.ui.theme.Sans
import com.zhaoxi.app.ui.theme.Teal
import com.zhaoxi.app.ui.theme.TealSoft
import com.zhaoxi.app.world.WorldPeer
import com.zhaoxi.app.world.WorldService
import kotlinx.coroutines.launch

/**
 * 「一起专注 · 同服小镇」控制中心（不再单独占首页大卡，直接从小镇 HUD / 快捷区进入）：
 * - 云端跨网络：App 与云服务版网页进同一房间码（默认公共房 LOBBY）；
 * - 局域网服主：本机开 HTTP 服，浏览器直接开 http://IP:port/ 就能进同一个世界、操控自己的 NPC；
 * - 加入局域网服：填 IP:端口 或扫描附近。
 */
@Composable
fun SharedTownHubDialog(
    state: ZhaoxiState,
    onlineMode: String,
    onlineRoom: String,
    onlineLanUrl: String,
    peers: List<WorldPeer>,
    lanSyncError: String = "",
    onModeChange: (String, String, String) -> Unit,
    onPlayFullscreen: () -> Unit,
    onOpenGroup: () -> Unit,
    onOpenCloudLogin: () -> Unit,
    onBanner: (String) -> Unit,
    onClose: () -> Unit
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var roomInput by remember { mutableStateOf(onlineRoom.ifBlank { "LOBBY" }) }
    var addrInput by remember { mutableStateOf(onlineLanUrl.removePrefix("http://")) }
    var hosting by remember { mutableStateOf(WorldService.isHosting()) }
    var hostPort by remember { mutableIntStateOf(WorldService.currentPort()) }
    var lanList by remember { mutableStateOf<List<com.zhaoxi.app.world.TownDiscovery.HostCandidate>>(emptyList()) }
    var connecting by remember { mutableStateOf(false) }
    var scanning by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf("") }

    val hostIp = remember(hosting, hostPort) { WorldService.localIp().ifBlank { "本机IP" } }
    val hostUrl = "http://$hostIp:${if (hostPort > 0) hostPort else 8765}/"

    // 服主实际端口/运行态轮询同步（修掉重开弹窗时端口回退 8765 显示错误）
    androidx.compose.runtime.LaunchedEffect(Unit) {
        while (true) {
            hosting = WorldService.isHosting()
            hostPort = WorldService.currentPort()
            kotlinx.coroutines.delay(1200)
        }
    }

    fun connectLan(rawAddr: String) {
        val clean = rawAddr.trim().trimEnd('/')
        if (clean.isBlank() || connecting) return
        connecting = true
        msg = "正在连接 $clean …"
        scope.launch {
            val res = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching { com.zhaoxi.app.world.TownDiscovery.probeHost(clean, timeoutMs = 3200) }
            }
            connecting = false
            res.onSuccess { c ->
                addrInput = c.address
                onModeChange("lan_join", "LAN", c.url)
                msg = "✓ 已连入 ${c.hostName} 的小镇（${c.url} · 同房约 ${c.playerCount} 人）"
            }.onFailure { e ->
                msg = "连接失败：${e.message ?: "网络不可达"}"
            }
        }
    }

    fun copyText(text: String, label: String) {
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        onBanner("已复制：$text")
    }

    AnimatedAppDialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().background(Paper).statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(40.dp).clip(CircleShape).background(CardWhite).border(1.dp, Line, CircleShape).clickable(onClick = onClose), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.ArrowBack, "返回", tint = Ink, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("一起专注 · 同服共享小镇", fontFamily = Display, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Ink)
                    Text("每个人一个小人 · 共用 1280×820 地图 · App 与网页互通", fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft)
                }
            }
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {

                item(key = "playNow") {
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(InkSolid).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(when (onlineMode) { "cloud" -> "☁ 云端房间 · $onlineRoom"; "lan_host" -> "🏠 本机服主世界"; "lan_join" -> "📡 已加入局域网服"; else -> "尚未进入多人同服" }, fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Lime)
                            Spacer(Modifier.weight(1f))
                            Text("同房可见 ${peers.size} 人", fontFamily = Sans, fontSize = 11.sp, color = Color.White)
                        }
                        Text(
                            "进入后你的 NPC 就在小镇里走、摆腿、跳舞发动作，其他玩家和浏览器玩家按真实位置平滑移动。",
                            fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 16.sp, color = Color.White.copy(alpha = 0.78f)
                        )
                        PressBox(onClick = onPlayFullscreen, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(Lime).padding(vertical = 11.dp)) {
                            Text(if (onlineMode == "off") "先在下方选一种方式连接，或直接单人进全屏 →" else "在全屏小镇里和 TA 们一起玩 →", fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = OnLime)
                        }
                    }
                }

                // 方式一：云端跨网络
                item(key = "cloud") {
                    HubCard(title = "☁ 云端跨网络房间（App 与云服务版网页同服）", active = onlineMode == "cloud") {
                        Text("房间码默认 LOBBY：不用约人，直接进就是公共世界；输入好友约定好的暗号则进你们自己的小服。只上报昵称、坐标、方向和动作，任务内容绝不外传。", fontFamily = Sans, fontSize = 11.sp, lineHeight = 16.sp, color = InkSoft)
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            OutlinedTextField(
                                value = roomInput, onValueChange = { roomInput = it.uppercase().filter { c -> c.isLetterOrDigit() || c == '_' || c == '-' }.take(20) },
                                modifier = Modifier.weight(1f), singleLine = true,
                                placeholder = { Text("房间码，如 LOBBY", fontFamily = Sans, fontSize = 11.sp, color = InkFaint) },
                                textStyle = androidx.compose.ui.text.TextStyle(fontFamily = Sans, fontSize = 13.sp, color = Ink),
                                colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = com.zhaoxi.app.ui.theme.Ink, unfocusedTextColor = com.zhaoxi.app.ui.theme.Ink, focusedBorderColor = Teal, unfocusedBorderColor = Line, focusedContainerColor = Paper, unfocusedContainerColor = Paper)
                            )
                            PressBox(onClick = {
                                val r = roomInput.ifBlank { "LOBBY" }
                                if (!CloudAuth.hasSession(ctx)) { msg = "当前为体验账号，不参与云端同服（云端房间需把小人绑定到登录身份防冒充）。可点下方「登录」解锁，或直接选局域网同服（不经云端）。若需云端同服也可登录朝夕账号后 30 秒开启。" }
                                else { onModeChange("cloud", r, ""); msg = "已切到云端房间 $r，世界里的其他玩家正在向你靠近" }
                            }, modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(InkSolid).padding(horizontal = 16.dp, vertical = 13.dp)) {
                                Text("进入", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Lime)
                            }
                        }
                        if (!CloudAuth.hasSession(ctx)) {
                            Spacer(Modifier.height(8.dp))
                            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(AmberSoft).clickable(onClick = onOpenCloudLogin).padding(10.dp)) {
                                Text("🔐 还没登录朝夕账号？点这里去登录 / 注册 →", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Ink)
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text("💡 网页端进同一云端房间：打开云服务版网页（官方登录域名）→ 专注页 →「一起专注 · 同服共享小镇」。", fontFamily = Sans, fontSize = 10.sp, color = Teal)
                    }
                }

                // 方式二：本机开服（服主）
                item(key = "lanHost") {
                    HubCard(title = "🏠 局域网服主（同一 WiFi，网页免登录直接进你的世界）", active = onlineMode == "lan_host") {
                        if (!hosting) {
                            Text("点一下你的手机就变成服主：生成 http://IP:端口 地址。同一 WiFi 或热点的平板、电脑、手机浏览器/App 都能直接进你的世界。", fontFamily = Sans, fontSize = 11.sp, lineHeight = 16.sp, color = InkSoft)
                            Spacer(Modifier.height(8.dp))
                            PressBox(onClick = {
                                val port = WorldService.startHost(ctx, forTown = true)
                                if (port <= 0) { onBanner("端口被占用，开服失败"); return@PressBox }
                                hosting = true; hostPort = port
                                onModeChange("lan_host", "LAN", "")
                                onBanner("服主已开启：${WorldService.localIp()}:$port")
                            }, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(InkSolid).padding(vertical = 11.dp)) {
                                Text("开启我的服主世界", fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Lime)
                            }
                        } else {
                            Text("服主运行中 · 端口 $hostPort · 同一 WiFi/热点的浏览器或 App 打开以下地址进服：", fontFamily = Sans, fontSize = 11.sp, color = Teal, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(6.dp))
                            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Paper).padding(12.dp)) {
                                Text(hostUrl, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Ink)
                            }
                            val ips = remember(hosting) { com.zhaoxi.app.world.TownDiscovery.localIpv4List() }
                            if (ips.size > 1) {
                                Spacer(Modifier.height(6.dp))
                                Text("本机检测到多个网卡地址（对方与你不在同一网段时可试其他地址）：" + ips.joinToString("  ·  ") { "$it:$hostPort" }, fontFamily = Sans, fontSize = 10.sp, lineHeight = 14.sp, color = InkSoft)
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Box(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(TealSoft).clickable { copyText(hostUrl, "townUrl") }.padding(vertical = 9.dp), contentAlignment = Alignment.Center) { Text("复制地址", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.TealStrong) }
                                Box(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(LimeSoft).clickable {
                                    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(hostUrl))) }
                                }.padding(vertical = 9.dp), contentAlignment = Alignment.Center) { Text("本机浏览器试试", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Ink) }
                                Box(Modifier.clip(RoundedCornerShape(12.dp)).background(CoralSoft).clickable {
                                    WorldService.stopHost(); hosting = false; onModeChange("off", onlineRoom, ""); onBanner("服主已关闭")
                                }.padding(horizontal = 12.dp, vertical = 9.dp), contentAlignment = Alignment.Center) { Text("关服", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.CoralStrong) }
                            }
                            Spacer(Modifier.height(6.dp))
                            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Paper).clickable {
                                val send = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, "来我的朝夕小镇一起玩（同一 WiFi 直接开）：$hostUrl") }
                                runCatching { ctx.startActivity(Intent.createChooser(send, "邀请同学进服")) }
                            }.padding(10.dp), horizontalArrangement = Arrangement.Center) {
                                Text("📤 把邀请链接发给微信 / QQ 好友", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = InkSoft)
                            }
                        }
                    }
                }

                // 方式三：加入局域网服
                item(key = "lanJoin") {
                    HubCard(title = "📡 加入别人的局域网服主（App 或电脑 server.mjs 开的房）", active = onlineMode == "lan_join") {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            OutlinedTextField(
                                value = addrInput, onValueChange = { addrInput = it.take(48) },
                                modifier = Modifier.weight(1f), singleLine = true,
                                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Go),
                                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onGo = { connectLan(addrInput) }),
                                placeholder = { Text("如 192.168.1.5:8765", fontFamily = Sans, fontSize = 11.sp, color = InkFaint) },
                                textStyle = androidx.compose.ui.text.TextStyle(fontFamily = Sans, fontSize = 13.sp, color = Ink),
                                colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = com.zhaoxi.app.ui.theme.Ink, unfocusedTextColor = com.zhaoxi.app.ui.theme.Ink, focusedBorderColor = Teal, unfocusedBorderColor = Line, focusedContainerColor = Paper, unfocusedContainerColor = Paper)
                            )
                            PressBox(onClick = { connectLan(addrInput) }, modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(if (connecting) PaperDeep else Teal).padding(horizontal = 14.dp, vertical = 13.dp)) {
                                Text(if (connecting) "连接中…" else "连入", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (connecting) InkSoft else Color.White)
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(if (scanning) "正在同一网络里找服主（信标+多端口扫描）…" else "🔍 自动找附近的服主", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Teal,
                                modifier = Modifier.clip(RoundedCornerShape(50)).background(TealSoft).clickable(enabled = !scanning) {
                                    scanning = true
                                    scope.launch {
                                        val found = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                            com.zhaoxi.app.world.TownDiscovery.scanCandidates(ctx, timeoutMs = 3800L)
                                        }
                                        scanning = false
                                        lanList = found
                                        if (found.isEmpty()) msg = "暂时没搜到附近的服主：请确认双方在同一 WiFi/热点（部分校园网/路由器开启 AP 隔离会互相屏蔽），也可手动输入服主 IP:端口"
                                        else msg = "找到 ${found.size} 个服主，点下面任意一条直接连入 →"
                                    }
                                }.padding(horizontal = 10.dp, vertical = 7.dp))
                        }
                        if (lanList.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                lanList.forEach { c ->
                                    Row(
                                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(LimeSoft)
                                            .clickable(enabled = !connecting) { addrInput = c.address; connectLan(c.url) }.padding(horizontal = 11.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text(c.hostName.ifBlank { "服主世界" } + " · " + c.address, fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink)
                                            Text("点这条直接连入（${if (c.source == "udp") "信标发现" else "端口扫描"}）", fontFamily = Sans, fontSize = 10.sp, color = Teal)
                                        }
                                        Text("连入 ›", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Teal)
                                    }
                                }
                            }
                        }
                        if (onlineMode == "lan_join" && onlineLanUrl.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            val liveCol = if (lanSyncError.isNotBlank()) Coral else Teal
                            Text(if (lanSyncError.isNotBlank()) "⚠ 连接状态：$lanSyncError" else "● 与服主实时同步中（${onlineLanUrl.removePrefix("http://")} · 同房 ${peers.size} 人）",
                                fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, color = liveCol)
                        }
                    }
                }

                // 在线玩家实时位置与好友小组入口
                if (peers.isNotEmpty()) {
                    item(key = "peers") {
                        HubCard(title = "同房玩家 · 实时坐标（不是固定站位）", active = false) {
                            peers.take(12).forEach { p ->
                                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.size(28.dp).clip(CircleShape).background(TealSoft), contentAlignment = Alignment.Center) { Text(p.name.take(1), fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.TealStrong) }
                                    Spacer(Modifier.width(8.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(p.name + if (p.source == "web") "（网页玩家）" else "", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink)
                                        Text("坐标 (${p.x.toInt()}, ${p.y.toInt()})" + if (p.action.isNotBlank()) " · ${p.action}" else "", fontFamily = Sans, fontSize = 10.sp, color = InkFaint)
                                    }
                                    Text(if (p.focusing) "专注中" else if (p.moving) "走动中" else "在线", fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (p.focusing) Teal else InkSoft)
                                }
                            }
                        }
                    }
                }

                item(key = "group") {
                    HubCard(title = "👥 好友与小组任务（协作与同学都在这）", active = false) {
                        Text("刚才今日页那排「小秘书/小组好友」入口已经收进各自场景：好友和小组看板归到同服与协作这里；会议识别在拆解页；调休平移在日历页；账单导入在记账里。", fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 16.sp, color = InkSoft)
                        Spacer(Modifier.height(8.dp))
                        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(TealSoft).clickable { onOpenGroup() }.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                            Text("打开好友码与小组共享任务", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.TealStrong)
                        }
                    }
                }

                if (msg.isNotBlank()) item(key = "msg") { Text(msg, fontFamily = Sans, fontSize = 11.sp, lineHeight = 17.sp, color = Teal) }
            }
        }
    }
}

@Composable
private fun HubCard(title: String, active: Boolean, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(CardWhite)
            .border(if (active) 2.dp else 1.dp, if (active) Teal else Line, RoundedCornerShape(22.dp)).padding(14.dp)
    ) {
        Text(title, fontFamily = Sans, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Ink)
        Spacer(Modifier.height(8.dp))
        content()
    }
}
