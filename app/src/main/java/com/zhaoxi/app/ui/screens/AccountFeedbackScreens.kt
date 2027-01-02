package com.zhaoxi.app.ui.screens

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.zhaoxi.app.device.DeviceInfo
import com.zhaoxi.app.state.ZhaoxiState
import com.zhaoxi.app.sync.CloudAuth
import com.zhaoxi.app.sync.CloudDeviceItem
import com.zhaoxi.app.sync.CloudSyncBus
import com.zhaoxi.app.sync.CloudSyncExtras
import com.zhaoxi.app.sync.FeedbackHistoryItem
import com.zhaoxi.app.ui.components.AnimatedAppDialog
import com.zhaoxi.app.ui.components.Text
import com.zhaoxi.app.ui.theme.Amber
import com.zhaoxi.app.ui.theme.AmberSoft
import com.zhaoxi.app.ui.theme.CardWhite
import com.zhaoxi.app.ui.theme.Coral
import com.zhaoxi.app.ui.theme.Display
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
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun FeedbackDialog(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var category by remember { mutableStateOf("bug") }
    var title by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }
    var contact by remember { mutableStateOf("") }
    var includeCrash by remember { mutableStateOf(CloudCrashAvailable.check(ctx)) }
    val hasCrash = remember { CloudCrashAvailable.check(ctx) }
    var busy by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf("") }
    var statusOk by remember { mutableStateOf(false) }
    var history by remember { mutableStateOf<List<FeedbackHistoryItem>>(emptyList()) }
    var loggedIn by remember { mutableStateOf(CloudAuth.hasSession(ctx)) }

    LaunchedEffect(Unit) {
        loggedIn = CloudAuth.hasSession(ctx)
        if (loggedIn) history = CloudSyncExtras.myFeedback(ctx)
    }

    AnimatedAppDialog(onDismissRequest = { if (!busy) onClose() }, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(Paper)) {
            Column(Modifier.fillMaxSize().statusBarsPadding()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("问题反馈与功能建议", fontFamily = Display, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
                    Box(Modifier.size(36.dp).clip(CircleShape).background(CardWhite).border(1.dp, Line, CircleShape).clickable(enabled = !busy) { onClose() }, contentAlignment = Alignment.Center) {
                        Text("✕", fontSize = 14.sp, color = Ink)
                    }
                }
                Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                    Text("直接上传到朝夕云数据库 feedback 表，开发者会在后台查看。未登录也可提交。", fontFamily = Sans, fontSize = 11.sp, color = InkSoft)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("bug" to "🐞 Bug / 闪退", "feature" to "💡 功能推荐", "experience" to "✨ 体验优化").forEach { (k, label) ->
                            val on = category == k
                            Box(
                                Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (on) InkSolid else CardWhite)
                                    .border(1.dp, if (on) InkSolid else Line, RoundedCornerShape(12.dp)).clickable { category = k }
                                    .padding(vertical = 9.dp), contentAlignment = Alignment.Center
                            ) { Text(label, fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (on) Lime else Ink) }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(value = title, onValueChange = { title = it.take(80) }, modifier = Modifier.fillMaxWidth(), singleLine = true, placeholder = { Text("一句话标题（选填）", fontFamily = Sans, fontSize = 12.sp, color = InkFaint) })
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = content, onValueChange = { content = it.take(3000) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp),
                        placeholder = { Text("请尽量写清：做了什么操作 → 出现了什么现象；若是闪退，写一下切换的模式与发生时间", fontFamily = Sans, fontSize = 12.sp, color = InkFaint) }
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(value = contact, onValueChange = { contact = it.take(120) }, modifier = Modifier.fillMaxWidth(), singleLine = true, placeholder = { Text("联系方式（选填，方便我们回访）", fontFamily = Sans, fontSize = 12.sp, color = InkFaint) })

                    Spacer(Modifier.height(8.dp))
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(12.dp)).padding(10.dp)) {
                        Text("📱 自动附带诊断信息：${DeviceInfo.osInfo()} · ${DeviceInfo.modelName()} · App v2.15.0", fontFamily = Sans, fontSize = 10.sp, color = InkSoft)
                        if (hasCrash) {
                            Spacer(Modifier.height(4.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = includeCrash, onCheckedChange = { includeCrash = it })
                                Text("附带上次异常退出日志（有助于定位鸿蒙/小米闪退）", fontFamily = Sans, fontSize = 11.sp, color = Ink, modifier = Modifier.weight(1f))
                            }
                        }
                    }
                    if (statusMsg.isNotBlank()) {
                        Spacer(Modifier.height(10.dp))
                        Text(statusMsg, fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (statusOk) Teal else Coral)
                    }
                    Spacer(Modifier.height(12.dp))
                    Box(
                        Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(23.dp)).background(if (busy) PaperDeep else InkSolid)
                            .clickable(enabled = !busy) {
                                busy = true; statusMsg = ""
                                scope.launch {
                                    val (ok, msg) = CloudSyncExtras.submitFeedback(ctx, category, title, content, contact, includeCrash)
                                    busy = false; statusOk = ok; statusMsg = msg
                                    if (ok) {
                                        title = ""; content = ""
                                        if (CloudAuth.hasSession(ctx)) history = CloudSyncExtras.myFeedback(ctx)
                                    }
                                }
                            }, contentAlignment = Alignment.Center
                    ) {
                        Text(if (busy) "正在上传…" else "提交反馈到云端", fontFamily = Sans, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Lime)
                    }
                    if (loggedIn && history.isNotEmpty()) {
                        Spacer(Modifier.height(16.dp))
                        Text("我提交过的反馈（${history.size}）", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink)
                        history.forEach { h ->
                            Column(Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(12.dp)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(12.dp)).padding(10.dp)) {
                                Text("${if (h.category == "feature") "功能建议" else "Bug/反馈"} · ${h.createdAt} · ${if (h.status == "open") "待处理" else h.status}", fontFamily = Sans, fontSize = 10.sp, color = InkSoft)
                                Text(h.title.ifBlank { h.content.take(30) }, fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink)
                            }
                        }
                    }
                    Spacer(Modifier.height(40.dp))
                }
            }
        }
    }
}

private object CloudCrashAvailable {
    fun check(ctx: android.content.Context) = !com.zhaoxi.app.crash.CrashGuard.lastCrash(ctx).isNullOrBlank()
}

@Composable
fun AccountManagerDialog(
    state: ZhaoxiState,
    onOpenLogin: () -> Unit,
    onOpenFeedback: () -> Unit,
    onClose: () -> Unit
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableStateOf(0) }
    var loggedIn by remember { mutableStateOf(CloudAuth.hasSession(ctx)) }
    var email by remember { mutableStateOf(CloudAuth.email(ctx)) }
    var name by remember { mutableStateOf(state.data.name.ifBlank { CloudAuth.boardName(ctx) }) }
    var stage by remember { mutableStateOf(state.data.profile.stage) }
    var emoji by remember { mutableStateOf(ctx.getSharedPreferences("zhaoxi_profile_ui", android.content.Context.MODE_PRIVATE).getString("avatar_emoji", "") ?: "") }
    var avatarImg by remember { mutableStateOf<String?>(null) }
    var avatarPreviewB64 by remember { mutableStateOf(avatarImg) }
    var autoSync by remember { mutableStateOf(CloudSyncExtras.autoSyncEnabled(ctx)) }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf("") }
    var devices by remember { mutableStateOf<List<CloudDeviceItem>>(emptyList()) }
    var devError by remember { mutableStateOf<String?>(null) }
    var devLoading by remember { mutableStateOf(false) }
    var reloadDevTick by remember { mutableStateOf(0) }

    val photoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val b64 = CloudSyncExtras.encodeAvatarUri(ctx, uri)
            if (b64 != null) { avatarImg = b64; avatarPreviewB64 = b64; emoji = ""; msg = "照片头像已选好，点「保存并同步」生效" }
            else msg = "图片读取失败或过大，换一张试试"
        }
    }

    suspend fun refreshDevices() {
        devLoading = true
        val (list, err) = CloudSyncExtras.listDevices(ctx)
        devices = list; devError = err; devLoading = false
    }

    LaunchedEffect(reloadDevTick) {
        loggedIn = CloudAuth.hasSession(ctx)
        email = CloudAuth.email(ctx)
        if (loggedIn) refreshDevices()
    }

    AnimatedAppDialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(Paper)) {
            Column(Modifier.fillMaxSize().statusBarsPadding()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("账号与多设备管理", fontFamily = Display, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
                    Box(Modifier.size(36.dp).clip(CircleShape).background(CardWhite).border(1.dp, Line, CircleShape).clickable { onClose() }, contentAlignment = Alignment.Center) {
                        Text("✕", fontSize = 14.sp, color = Ink)
                    }
                }
                Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                    if (!loggedIn) {
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(18.dp)).padding(16.dp)) {
                            Text("当前为体验账号（未登录云端）", fontFamily = Sans, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Ink)
                            Spacer(Modifier.height(6.dp))
                            Text("体验账号的昵称、头像与数据只保存在本机，不参与跨设备云同步、云端设备管理与排行榜等云端功能。登录同一个邮箱账号后，即可同时登录多台手机、平板和电脑并开启合并同步与设备管理。", fontFamily = Sans, fontSize = 12.sp, lineHeight = 18.sp, color = InkSoft)
                            Spacer(Modifier.height(12.dp))
                            Box(Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(22.dp)).background(InkSolid).clickable { onClose(); onOpenLogin() }, contentAlignment = Alignment.Center) {
                                Text("去登录 / 注册邮箱账号", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Lime)
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        FeedbackEntryCard { onOpenFeedback() }
                    } else {
                        // 资料同步卡
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(18.dp)).padding(14.dp)) {
                            Text("云端账号 · $email", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Teal)
                            Spacer(Modifier.height(10.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(54.dp).clip(CircleShape).background(TealSoft), contentAlignment = Alignment.Center) {
                                    val preview = avatarPreviewB64
                                    if (preview != null && preview.startsWith("data:image")) {
                                        val bmp = remember(preview) { runCatching { run { val bs = android.util.Base64.decode(preview.substringAfter(","), android.util.Base64.DEFAULT); android.graphics.BitmapFactory.decodeByteArray(bs, 0, bs.size) } }.getOrNull() }
                                        if (bmp != null) {
                                            androidx.compose.foundation.Image(
                                                bitmap = bmp.asImageBitmap(),
                                                contentDescription = null,
                                                modifier = Modifier.fillMaxSize(),
                                                contentScale = ContentScale.Crop
                                            )
                                        }
                                    } else {
                                        Text(emoji.ifBlank { (name.firstOrNull() ?: '朝').toString() }, fontSize = 24.sp, color = com.zhaoxi.app.ui.theme.TealStrong)
                                    }
                                }
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Box(Modifier.clip(RoundedCornerShape(50)).background(PaperDeep).clickable { photoLauncher.launch("image/*") }.padding(horizontal = 12.dp, vertical = 7.dp)) {
                                        Text("上传照片头像（自动压缩）", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Ink)
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text("头像与昵称会在同一账号的所有设备同步 · 云端标识使用虚拟 ID", fontFamily = Sans, fontSize = 10.sp, color = InkFaint)
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Text("选一个 emoji 头像：", fontFamily = Sans, fontSize = 11.sp, color = InkSoft)
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                                listOf("🐰", "🐼", "🦊", "🐱", "🐶", "🦁", "🐸", "🐯").forEach { em ->
                                    val on = emoji == em
                                    Box(
                                        Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(if (on) TealSoft else Paper).border(1.dp, if (on) Teal else Color.Transparent, RoundedCornerShape(10.dp))
                                            .clickable { emoji = em; avatarImg = null; avatarPreviewB64 = null }.padding(vertical = 7.dp), contentAlignment = Alignment.Center
                                    ) { Text(em, fontSize = 17.sp) }
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            OutlinedTextField(value = name, onValueChange = { name = it.take(16) }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("用户名 / 昵称", fontFamily = Sans, fontSize = 11.sp) })
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(value = stage, onValueChange = { stage = it.take(12) }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("学段（如 大二 / 研究生 / 上班族）", fontFamily = Sans, fontSize = 11.sp) })
                            Spacer(Modifier.height(10.dp))
                            Box(
                                Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(22.dp)).background(if (busy) PaperDeep else InkSolid)
                                    .clickable(enabled = !busy) {
                                        busy = true
                                        scope.launch {
                                            val (ok, m) = CloudSyncExtras.pushProfileThrottled(ctx, state, name, emoji, stage, avatarImg)
                                            msg = m; busy = false
                                        }
                                    }, contentAlignment = Alignment.Center
                            ) { Text(if (busy) "正在同步…" else "保存昵称头像并同步到云端", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Lime) }
                        }

                        Spacer(Modifier.height(12.dp))
                        // 全量数据同步卡
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(18.dp)).padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("多设备数据同步", fontFamily = Sans, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
                                Switch(checked = autoSync, onCheckedChange = { autoSync = it; CloudSyncExtras.setAutoSyncEnabled(ctx, it) }, colors = SwitchDefaults.colors(checkedTrackColor = Teal))
                            }
                            Text("同一账号支持多台设备在线。专注页钱包工分与云端排行榜工分榜口径统一：同步时比较两端取最大值并写回同一数值。所有云端同步（立即同步、自动同步、工分、排行榜与资料同步）统一每 3 小时最多 1 次。系统日历镜像与本机模拟任务只留本机、不跨设备灌入。", fontFamily = Sans, fontSize = 11.sp, lineHeight = 16.sp, color = InkSoft)
                            Text(com.zhaoxi.app.sync.DailyCloudBatchUploader.statusText(ctx), fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.TealStrong, modifier = Modifier.padding(top = 5.dp))
                            Spacer(Modifier.height(8.dp))
                            Box(
                                Modifier.fillMaxWidth().height(40.dp).clip(RoundedCornerShape(20.dp)).background(TealSoft).clickable(enabled = !busy) {
                                    busy = true
                                    scope.launch {
                                        val r = CloudSyncExtras.manualSyncEntry(ctx, state)
                                        msg = r.message; busy = false
                                    }
                                }, contentAlignment = Alignment.Center
                            ) { Text("立即同步（所有云端同步每 3 小时 1 次）", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.TealStrong) }
                        }

                        Spacer(Modifier.height(12.dp))
                        // 多设备管理卡
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(18.dp)).padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("登录设备管理（${devices.count { it.active }} 台在线）", fontFamily = Sans, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
                                Text(if (devLoading) "刷新中…" else "刷新", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Teal, modifier = Modifier.clickable { scope.launch { refreshDevices() } }.padding(6.dp))
                            }
                            Text("一台设备被「远程下线」后，下次心跳（约 1 分钟内）会自动退出登录。", fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft)
                            if (devError != null) Text(devError!!, fontFamily = Sans, fontSize = 11.sp, color = Coral)
                            val myId = DeviceInfo.deviceId(ctx)
                            devices.forEach { d ->
                                val isMe = d.deviceId == myId
                                Column(Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(12.dp)).background(if (isMe) TealSoft else Paper).padding(10.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(if (d.platform.contains("iOS")) "📱" else if (d.platform.contains("Harmony")) "📲" else "📱", fontSize = 18.sp)
                                        Spacer(Modifier.width(8.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text((d.deviceName.ifBlank { d.model }) + if (isMe) "（本机）" else "", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink)
                                            Text("${d.osInfo} · App v${d.appVersion} · 最后活跃 ${fmtLastSeen(d.lastSeenMs)}", fontFamily = Sans, fontSize = 10.sp, color = InkSoft)
                                            Text(if (d.active) "● 在线状态" else "○ 已被下线", fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (d.active) Teal else InkFaint)
                                        }
                                        if (!isMe) {
                                            if (d.active) {
                                                Text("下线", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Coral, modifier = Modifier.clickable {
                                                    scope.launch { CloudSyncExtras.setDeviceActive(ctx, d.deviceId, false); refreshDevices() }
                                                }.padding(6.dp))
                                            } else {
                                                Text("移除", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = InkSoft, modifier = Modifier.clickable {
                                                    scope.launch { CloudSyncExtras.deleteDeviceRecord(ctx, d.deviceId); refreshDevices() }
                                                }.padding(6.dp))
                                            }
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Box(
                                Modifier.fillMaxWidth().height(38.dp).clip(RoundedCornerShape(19.dp)).background(PaperDeep).clickable {
                                    scope.launch {
                                        devices.filter { it.active && it.deviceId != myId }.forEach { CloudSyncExtras.setDeviceActive(ctx, it.deviceId, false) }
                                        refreshDevices(); msg = "已请求下线所有其他设备"
                                    }
                                }, contentAlignment = Alignment.Center
                            ) { Text("下线所有其他设备", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink) }
                        }

                        Spacer(Modifier.height(12.dp))
                        FeedbackEntryCard { onOpenFeedback() }

                        Spacer(Modifier.height(10.dp))
                        Box(
                            Modifier.fillMaxWidth().height(42.dp).clip(RoundedCornerShape(21.dp)).background(com.zhaoxi.app.ui.theme.CoralSoft).clickable {
                                scope.launch { CloudAuth.signOut(ctx); CloudAuth.setSkipped(ctx, true); loggedIn = false; msg = "已退出当前设备登录"; CloudSyncBus.notifyChanged("已退出登录") }
                            }, contentAlignment = Alignment.Center
                        ) { Text("退出当前设备登录（不影响其他设备）", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.CoralStrong) }
                    }
                    if (msg.isNotBlank()) {
                        Spacer(Modifier.height(10.dp))
                        Text(msg, fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Teal)
                    }
                    Spacer(Modifier.height(48.dp))
                }
            }
        }
    }
}

@Composable
private fun FeedbackEntryCard(onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(AmberSoft).border(1.dp, Amber.copy(alpha = 0.35f), RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("💬 遇到问题或有新功能想法？点这里反馈到云端数据库", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
        Text("›", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink)
    }
}

private fun fmtLastSeen(ms: Long): String {
    if (ms <= 0L) return "刚刚"
    return SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(Date(ms))
}
