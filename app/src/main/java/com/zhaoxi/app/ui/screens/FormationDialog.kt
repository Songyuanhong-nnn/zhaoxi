package com.zhaoxi.app.ui.screens

import android.content.Intent
import android.provider.Settings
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import com.zhaoxi.app.data.astro.AstroCatalog
import com.zhaoxi.app.rocket.FormationLan
import com.zhaoxi.app.rocket.FormationLogic
import com.zhaoxi.app.ui.components.AnimatedAppDialog
import com.zhaoxi.app.ui.components.Text
import com.zhaoxi.app.ui.theme.CardWhite
import com.zhaoxi.app.ui.theme.CoralSoft
import com.zhaoxi.app.ui.theme.CoralStrong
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
import com.zhaoxi.app.ui.theme.StarUi
import com.zhaoxi.app.ui.theme.Teal
import com.zhaoxi.app.ui.theme.TealBtn
import com.zhaoxi.app.ui.theme.TealSoft
import com.zhaoxi.app.ui.theme.TealStrong
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 好友组队一起升空（大厅一次性交换任务卡，起飞后各自本机独立运行）：
 * - 「加入编队」为默认首页：打开即监听附近大厅（信标 2.5s + 一次性 TCP 兜底扫描），点一次「加入」只发一次请求取回完整编队卡；
 * - 拿到编队卡后立刻停掉本机扫描/组播 socket 并关闭对话框，写入本机编队卡用于星舰页静态展示伙伴名单；
 * - 「创建编队」开启本机临时大厅（关闭本对话框即停止全部 socket，不留后台广播）。
 */
@Composable
fun FormationDialog(
    dest: AstroCatalog.Destination,
    durationMin: Int,
    defaultAlias: String,
    onClose: () -> Unit,
    onJoined: (FormationLogic.Manifest) -> Unit,
    onBanner: (String) -> Unit
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tab by remember { mutableIntStateOf(0) }
    var alias by remember { mutableStateOf(defaultAlias.take(10).ifBlank { "星际旅客" }) }
    var teamName by remember { mutableStateOf("一起向太空") }
    var manualIp by remember { mutableStateOf("") }

    var teams by remember { mutableStateOf(listOf<FormationLogic.TeamBeacon>()) }
    var joining by remember { mutableStateOf(false) }
    var errText by remember { mutableStateOf("") }

    var lobbyPort by remember { mutableIntStateOf(0) }
    var lobbyMembers by remember { mutableStateOf(listOf<String>()) }
    var localIps by remember { mutableStateOf(listOf<String>()) }

    fun acceptManifest(m: FormationLogic.Manifest) {
        val card = FormationLogic.toCard(m)
        FormationLan.saveLocalCard(ctx, card)
        FormationLan.stopAll()
        onJoined(m)
    }

    fun doJoin(hostInput: String) {
        if (joining) return
        val cleanAlias = FormationLogic.cleanAlias(alias)
        joining = true
        errText = ""
        scope.launch {
            val r = FormationLan.joinTeam(ctx, hostInput, cleanAlias)
            joining = false
            r.onSuccess { m ->
                acceptManifest(m)
                onBanner("已加入「${m.teamName}」编队（${m.members.size} 人），航线与时长已就位：之后各自开飞行模式自检起飞，飞行中不再互传数据")
            }.onFailure { e ->
                errText = e.message ?: "加入编队失败，请确认对方大厅已开启"
            }
        }
    }

    LaunchedEffect(tab, lobbyPort) {
        errText = ""
        if (tab == 0) {
            withContext(Dispatchers.IO) { FormationLan.startDiscovery(ctx) }
            while (lobbyPort == 0) {
                teams = FormationLan.nearbyTeamsSnapshot()
                delay(800L)
            }
        } else if (lobbyPort > 0) {
            while (lobbyPort > 0) {
                lobbyMembers = FormationLan.serverManifestSnapshot()?.members ?: emptyList()
                localIps = FormationLan.localIpv4s()
                delay(800L)
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose { FormationLan.stopAll() }
    }

    val inputColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = Ink, unfocusedTextColor = Ink, cursorColor = Teal,
        focusedBorderColor = Teal, unfocusedBorderColor = Line, focusedContainerColor = Paper, unfocusedContainerColor = Paper
    )

    AnimatedAppDialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.fillMaxWidth(0.94f).heightIn(max = 660.dp).clip(RoundedCornerShape(24.dp)).background(Paper).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("👥 好友组队一起升空", fontFamily = Display, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Ink)
                    Text("大厅只交换一次编队卡 · 起飞后各自本机运行，飞行全程互不通信", fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft)
                }
                Box(
                    Modifier.size(30.dp).clip(RoundedCornerShape(50)).background(PaperDeep).clickable(onClick = onClose),
                    contentAlignment = Alignment.Center
                ) { Text("✕", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = InkSoft) }
            }

            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(PaperDeep).padding(3.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("加入附近编队" to 0, "我来做发起人" to 1).forEach { (label, idx) ->
                    val on = tab == idx
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(if (on) InkSolid else Color.Transparent)
                            .clickable {
                                if (idx == 1 && tab == 0) { FormationLan.stopDiscovery(); teams = emptyList() }
                                tab = idx
                            }.padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) { Text(label, fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = if (on) Lime else Ink, maxLines = 1) }
                }
            }

            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (errText.isNotBlank()) {
                    Text(errText, fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, color = CoralStrong,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(CoralSoft).padding(9.dp))
                }

                if (tab == 0) {
                    Text("你的昵称（给同队伙伴看的名字）", fontFamily = Sans, fontSize = 10.sp, color = InkSoft)
                    OutlinedTextField(value = alias, onValueChange = { alias = it.take(10) }, modifier = Modifier.fillMaxWidth(), singleLine = true, colors = inputColors)

                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("附近正在组队的编队", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
                        Text("重新扫描", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = TealStrong,
                            modifier = Modifier.clickable {
                                Thread { FormationLan.scanTeamsOnce() }.apply { isDaemon = true }.start()
                            }.padding(horizontal = 6.dp, vertical = 4.dp))
                    }

                    if (teams.isEmpty()) {
                        Text("正在搜索附近编队大厅…（让对方点上方「我来做发起人 → 开启组队大厅」；双方须在同一 WiFi 下，或一方开热点另一方连上）", fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, color = InkFaint)
                    } else {
                        teams.take(8).forEach { t ->
                            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(14.dp)).padding(11.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(t.teamName, fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("航线：${t.destName} · ${t.durationMin} 分钟 · 发起人 ${t.hostAlias}", fontFamily = Sans, fontSize = 10.sp, lineHeight = 14.sp, color = InkSoft)
                                        Text("地址 ${t.hostIp}:${t.port}", fontFamily = Sans, fontSize = 9.sp, color = InkFaint)
                                    }
                                    Box(
                                        Modifier.height(34.dp).clip(RoundedCornerShape(10.dp)).background(if (joining) PaperDeep else TealBtn)
                                            .clickable(enabled = !joining) { doJoin("${t.hostIp}:${t.port}") }.padding(horizontal = 12.dp),
                                        contentAlignment = Alignment.Center
                                    ) { Text(if (joining) "加入中" else "加入", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (joining) InkSoft else Color.White) }
                                }
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = manualIp, onValueChange = { manualIp = it.take(40) },
                            modifier = Modifier.weight(1f).widthIn(min = 0.dp), singleLine = true,
                            placeholder = { Text("搜不到时手动输对方 IP", fontFamily = Sans, fontSize = 10.sp, color = InkFaint) },
                            colors = inputColors
                        )
                        Box(
                            Modifier.height(40.dp).clip(RoundedCornerShape(10.dp)).background(if (joining) PaperDeep else TealSoft)
                                .clickable(enabled = !joining && manualIp.isNotBlank()) { doJoin(manualIp.trim()) }.padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center
                        ) { Text("按 IP 加入", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = TealStrong, maxLines = 1, softWrap = false) }
                    }
                } else {
                    if (lobbyPort == 0) {
                        Text("编队航线（取你当前星图已选的目的地与时长）", fontFamily = Sans, fontSize = 10.sp, color = InkSoft)
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(TealSoft).padding(10.dp)) {
                            Text(dest.nameZh, fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TealStrong)
                            Text("$durationMin 分钟 · 加入的成员各自收到这条航线后在本机独立计时", fontFamily = Sans, fontSize = 10.sp, color = InkSoft, modifier = Modifier.padding(top = 2.dp))
                        }
                        Text("编队名称", fontFamily = Sans, fontSize = 10.sp, color = InkSoft)
                        OutlinedTextField(value = teamName, onValueChange = { teamName = it.take(20) }, modifier = Modifier.fillMaxWidth(), singleLine = true, colors = inputColors)
                        Text("发起人昵称", fontFamily = Sans, fontSize = 10.sp, color = InkSoft)
                        OutlinedTextField(value = alias, onValueChange = { alias = it.take(10) }, modifier = Modifier.fillMaxWidth(), singleLine = true, colors = inputColors)
                        Box(
                            Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(14.dp)).background(TealBtn).clickable {
                                errText = ""
                                runCatching {
                                    lobbyPort = FormationLan.startServer(ctx, teamName.trim(), dest.id, dest.nameZh, durationMin, alias.trim())
                                    lobbyMembers = FormationLan.serverManifestSnapshot()?.members ?: listOf(alias.trim())
                                    localIps = FormationLan.localIpv4s()
                                    onBanner("组队大厅已开启：把本机直连地址发给同伴，或让同伴在「加入附近编队」里直接点你的编队")
                                }.onFailure { e -> errText = e.message ?: "大厅启动失败" }
                            },
                            contentAlignment = Alignment.Center
                        ) { Text("开启组队大厅", fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Color.White) }
                    } else {
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(TealSoft).padding(12.dp)) {
                            Text("组队大厅运行中 · $teamName", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TealStrong)
                            Text("航线：${dest.nameZh} · $durationMin 分钟", fontFamily = Sans, fontSize = 11.sp, color = Ink, modifier = Modifier.padding(top = 3.dp))
                            Text("成员（${lobbyMembers.size}/${FormationLogic.MAX_MEMBERS}）：" + lobbyMembers.joinToString("、"), fontFamily = Sans, fontSize = 11.sp, lineHeight = 16.sp, color = Ink, modifier = Modifier.padding(top = 4.dp))
                            Text("本机直连地址：" + localIps.joinToString("  ") { "$it:$lobbyPort" }, fontFamily = Sans, fontSize = 10.sp, lineHeight = 14.sp, color = InkSoft, modifier = Modifier.padding(top = 4.dp))
                        }
                        Text("伙伴加入信息只在组队大厅里登记，不会持续互传位置或进度。关闭大厅后各自在自己的手机上开启飞行模式自检并起飞。", fontFamily = Sans, fontSize = 10.sp, lineHeight = 15.sp, color = InkSoft)
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (tab == 1 && lobbyPort > 0) {
                    Box(
                        Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(14.dp)).background(PaperDeep).clickable {
                            FormationLan.stopServer(); lobbyPort = 0; lobbyMembers = emptyList()
                        },
                        contentAlignment = Alignment.Center
                    ) { Text("解散重开", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = InkSoft) }
                    Box(
                        Modifier.weight(2f).height(44.dp).clip(RoundedCornerShape(14.dp)).background(InkSolid).clickable {
                            val m = FormationLan.serverManifestSnapshot()
                            if (m != null) acceptManifest(m) else { FormationLan.stopAll(); onClose() }
                            onBanner("组队大厅已关闭、局域网连接已释放：各成员现在可各自开启飞行模式自检起飞")
                        },
                        contentAlignment = Alignment.Center
                    ) { Text("保存编队名单并去自检起飞 →", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Lime, maxLines = 1) }
                } else {
                    Box(
                        Modifier.fillMaxWidth().height(42.dp).clip(RoundedCornerShape(14.dp)).background(PaperDeep).clickable(onClick = onClose),
                        contentAlignment = Alignment.Center
                    ) { Text("关闭", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = InkSoft) }
                }
            }
        }
    }
}
