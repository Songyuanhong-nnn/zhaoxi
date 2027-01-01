package com.zhaoxi.app.ui.screens
import com.zhaoxi.app.ui.components.AnimatedAppDialog

import android.content.ClipData
import android.graphics.BitmapFactory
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.zhaoxi.app.data.DeviceCalendar
import com.zhaoxi.app.data.ScheduleTools
import com.zhaoxi.app.data.TaskItem
import com.zhaoxi.app.data.TaskStore
import com.zhaoxi.app.data.TaskType
import com.zhaoxi.app.state.ZhaoxiState
import com.zhaoxi.app.sync.CloudAuth
import com.zhaoxi.app.ui.AppLang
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
import com.zhaoxi.app.ui.theme.Line
import com.zhaoxi.app.ui.theme.Paper
import com.zhaoxi.app.ui.theme.PaperDeep
import com.zhaoxi.app.ui.theme.Sans
import com.zhaoxi.app.ui.theme.Teal
import com.zhaoxi.app.ui.theme.TealSoft
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

@Composable
private fun LaShell(title: String, sub: String, onClose: () -> Unit, content: @Composable (androidx.compose.foundation.lazy.LazyListScope.() -> Unit)? = null, body: @Composable () -> Unit = {}) {
    AnimatedAppDialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(Paper)) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(40.dp).clip(CircleShape).background(CardWhite).border(1.dp, Line, CircleShape).clickable(onClick = onClose), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.ArrowBack, AppLang.t("返回", "Back"), tint = Ink, modifier = Modifier.size(20.dp))
                    }
                    Spacer(Modifier.width(11.dp))
                    Column(Modifier.weight(1f)) {
                        Text(title, fontFamily = Display, fontSize = 21.sp, fontWeight = FontWeight.Bold, color = Ink)
                        Text(sub, fontFamily = Sans, fontSize = 10.sp, color = InkSoft)
                    }
                }
                Column(Modifier.weight(1f), content = { body() })
            }
        }
    }
}

@Composable
private fun LInput(v: String, on: (String) -> Unit, hint: String, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = v, onValueChange = on, singleLine = true, modifier = modifier.fillMaxWidth(),
        placeholder = { Text(hint, fontFamily = Sans, fontSize = 12.sp, color = InkFaint) },
        textStyle = androidx.compose.ui.text.TextStyle(fontFamily = Sans, fontSize = 13.sp, color = Ink),
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = com.zhaoxi.app.ui.theme.Ink, unfocusedTextColor = com.zhaoxi.app.ui.theme.Ink, focusedBorderColor = Teal, unfocusedBorderColor = Line, focusedContainerColor = CardWhite, unfocusedContainerColor = CardWhite, cursorColor = Teal)
    )
}

@Composable
private fun LBtn(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, accent: Color = InkSolid) {
    Box(modifier.clip(RoundedCornerShape(14.dp)).background(accent).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
        Text(label, fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
    }
}

// ---------------------------------------------------------------- 小组任务 + 好友

@Composable
fun GroupTasksScreen(state: ZhaoxiState, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { ctx.getSharedPreferences("zhaoxi_group", android.content.Context.MODE_PRIVATE) }
    var tab by remember { mutableIntStateOf(0) }
    var room by remember { mutableStateOf(prefs.getString("room", "").orEmpty()) }
    var items by remember { mutableStateOf<List<CloudAuth.GroupItem>>(emptyList()) }
    var input by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    var friends by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var friendCodeIn by remember { mutableStateOf("") }

    fun saveFriends(list: List<Pair<String, String>>) {
        friends = list
        prefs.edit().putString("friends", org.json.JSONArray(list.map { org.json.JSONObject().put("code", it.first).put("name", it.second) }).toString()).apply()
    }
    fun loadFriends() {
        runCatching {
            val a = org.json.JSONArray(prefs.getString("friends", "[]"))
            friends = (0 until a.length()).mapNotNull { i -> a.optJSONObject(i)?.let { it.optString("code") to it.optString("name") } }
        }
    }
    fun refresh() {
        scope.launch {
            if (room.length >= 4) items = CloudAuth.groupList(ctx, room)
            loadFriends()
        }
    }
    LaunchedEffect(Unit) {
        if (CloudAuth.hasSession(ctx)) CloudAuth.publishFriendCode(ctx, state.data.name)
        refresh()
    }

    LaShell(
        AppLang.t("小组与好友", "Groups & Friends"),
        AppLang.t("好友码互相添加；小组看板按「小组暗号」共享任务（云端最小同步）", "Add friends by code; share tasks via a room code"),
        onClose
    ) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(PaperDeep).padding(3.dp)) {
                listOf(AppLang.t("小组任务", "Group tasks"), AppLang.t("好友", "Friends")).forEachIndexed { i, l ->
                    Box(Modifier.weight(1f).clip(RoundedCornerShape(13.dp)).background(if (tab == i) InkSolid else Color.Transparent).clickable { tab = i }.padding(vertical = 9.dp), contentAlignment = Alignment.Center) {
                        Text(l, fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = if (tab == i) Lime else InkSoft)
                    }
                }
            }
            if (tab == 0) {
                Text(AppLang.t("把小组暗号发给组员，输入同一个暗号就能看到同一张任务表。", "Share a room code with teammates to see the same board."), fontFamily = Sans, fontSize = 11.sp, color = InkSoft)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    LInput(room, { room = it.uppercase().filter { c -> c.isLetterOrDigit() }.take(12); prefs.edit().putString("room", room).apply() }, AppLang.t("如 A203", "e.g. A203"), Modifier.weight(1f))
                    LBtn(AppLang.t("进入", "Join"), { scope.launch { items = CloudAuth.groupList(ctx, room); msg = if (items.isEmpty()) "已连接或暂无任务（登录后才能新增）" else "已同步 ${items.size} 条" } })
                }
                if (room.length >= 4) {
                    Text("小组暗号：$room · 点「进入 / 刷新」拉取最新", fontFamily = Sans, fontSize = 11.sp, color = Teal, fontWeight = FontWeight.Bold)
                    items.forEach { it2 ->
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp)).background(CardWhite).border(1.dp, Line.copy(alpha = 0.8f), RoundedCornerShape(15.dp)).clickable { scope.launch { CloudAuth.groupToggle(ctx, it2.id, !it2.done); items = CloudAuth.groupList(ctx, room) } }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(if (it2.done) "✅" else "⬜", fontFamily = Sans, fontSize = 14.sp)
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text(it2.title, fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (it2.done) InkFaint else Ink)
                                Text(it2.author, fontFamily = Sans, fontSize = 10.sp, color = InkFaint)
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        LInput(input, { input = it.take(50) }, AppLang.t("加一项小组任务，如 实验 PPT 初稿", "Task for the group"), Modifier.weight(1f))
                        LBtn(AppLang.t("添加", "Add"), {
                            scope.launch {
                                if (!CloudAuth.hasSession(ctx)) { msg = "添加小组任务需先登录朝夕账号" }
                                else {
                                    val ok = CloudAuth.groupAdd(ctx, room, input, state.data.name)
                                    msg = if (ok) { input = ""; "已添加" } else "添加失败，请检查网络或稍后再试"
                                    if (ok) items = CloudAuth.groupList(ctx, room)
                                }
                            }
                        })
                    }
                }
            } else {
                val myCode = CloudAuth.myShareCode(ctx)
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(20.dp)).padding(14.dp)) {
                    Text(AppLang.t("我的好友码", "My friend code"), fontFamily = Sans, fontSize = 11.sp, color = InkSoft)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(myCode, fontFamily = Display, fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Teal)
                        Spacer(Modifier.weight(1f))
                        LBtn(AppLang.t("复制", "Copy"), {
                            val cm = ctx.getSystemService(android.content.ClipboardManager::class.java)
                            cm?.setPrimaryClip(ClipData.newPlainText("friend", myCode)); msg = "已复制好友码"
                        }, accent = Teal)
                    }
                    if (!CloudAuth.hasSession(ctx)) Text(AppLang.t("登录后才会把好友码发布到云端供好友查找。", "Sign in so friends can find your code."), fontFamily = Sans, fontSize = 10.sp, color = InkFaint)
                    else Row(Modifier.clickable { scope.launch { CloudAuth.publishFriendCode(ctx, state.data.name); msg = "好友码已发布到云端" } }) {
                        Text(AppLang.t("同步昵称到好友码", "Sync nickname to code"), fontFamily = Sans, fontSize = 10.5.sp, color = Teal, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    LInput(friendCodeIn, { friendCodeIn = it.uppercase().take(16) }, AppLang.t("输入好友的好友码", "Friend code"), Modifier.weight(1f))
                    LBtn(AppLang.t("加好友", "Add"), {
                        scope.launch {
                            val f = CloudAuth.lookupFriend(ctx, friendCodeIn)
                            if (f != null) {
                                saveFriends((friends + (f.code to f.name)).distinctBy { it.first }); friendCodeIn = ""; msg = "已添加好友：${f.name}"
                            } else msg = "没找到这个好友码（对方需登录并同步过好友码）"
                        }
                    }, accent = Teal)
                }
                friends.forEach { (c, n) ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(CardWhite).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("🙂", fontFamily = Sans, fontSize = 18.sp)
                        Spacer(Modifier.width(9.dp))
                        Column(Modifier.weight(1f)) { Text(n, fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink); Text(c, fontFamily = Sans, fontSize = 10.sp, color = InkFaint) }
                        Text("删除", fontFamily = Sans, fontSize = 11.sp, color = Coral, modifier = Modifier.clickable { saveFriends(friends.filter { it.first != c }) })
                    }
                }
            }
            if (msg.isNotBlank()) Text(msg, fontFamily = Sans, fontSize = 11.5.sp, color = Teal)
            Spacer(Modifier.height(20.dp))
        }
    }
}

// ---------------------------------------------------------------- 会议 OCR / 粘贴识别

@Composable
fun MeetingOcrSheet(state: ZhaoxiState? = null, onClose: () -> Unit, commitOverride: ((List<TaskItem>) -> Unit)? = null) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var raw by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var ocrConf by remember { mutableStateOf(1f) }
    var rawBeforeAi by remember { mutableStateOf("") }
    var aiBusy by remember { mutableStateOf(false) }
    var aiMsg by remember { mutableStateOf("") }
    var ocrQuota by remember { mutableStateOf<com.zhaoxi.app.ai.AiQuotaClient.AiQuota?>(null) }
    var showQuotaCenter by remember { mutableStateOf(false) }
    val autoVerifyPrefs = remember { ctx.getSharedPreferences("zhaoxi_ocr_ai_verify", android.content.Context.MODE_PRIVATE) }
    var autoLowVerify by remember { mutableStateOf(autoVerifyPrefs.getBoolean("auto", true)) }

    suspend fun runMeetingAiVerify(srcText: String, confScore: Float) {
        if (aiBusy || srcText.isBlank()) return
        if (!com.zhaoxi.app.sync.CloudAuth.hasSession(ctx) && !com.zhaoxi.app.ai.AiQuotaClient.hasOwnApi(ctx)) {
            aiMsg = "云端 AI 复核需登录朝夕账号（已配自有 AI API 时无需登录、直接用自有额度），本地识别结果仍可免费直接用"
            showQuotaCenter = true
            return
        }
        aiBusy = true
        aiMsg = "正在把去敏后的会议文字发给 AI 复核（不上传原图）…"
        if (rawBeforeAi.isBlank()) rawBeforeAi = srcText
        val r = com.zhaoxi.app.ai.AiQuotaClient.verifyOcr(ctx, srcText, confScore, "meeting")
        r.onSuccess { (verified, q) ->
            aiBusy = false
            ocrQuota = q
            raw = verified
            val dAfter = ScheduleTools.parseMeetingText(verified)
            ocrConf = com.zhaoxi.app.ai.OcrConfidence.meetingScore(
                verified, dAfter?.meetingNo?.isNotBlank() == true, dAfter?.time != null,
                dAfter?.link?.isNotBlank() == true, !dAfter?.title.isNullOrBlank()
            )
            aiMsg = if (q.usedOwnApi) "✨ 已用你配置的自有 AI（${q.ownApiModel}）复核校对 · 未消耗云端免费次数，请核对后保存" else "✨ AI 已复核校对（本月免费剩 ${q.ocrFreeLeft}/${q.ocrLimit} 次），请核对下方结果后保存"
        }.onFailure { e ->
            aiBusy = false
            val qe = e as? com.zhaoxi.app.ai.AiQuotaException
            if (qe?.quota != null) ocrQuota = qe.quota
            aiMsg = e.message ?: "AI 复核失败"
            if (qe?.code == "quota_exhausted") showQuotaCenter = true
        }
    }

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            busy = true
            scope.launch {
                val text = withContext(Dispatchers.IO) {
                    runCatching {
                        val bmp = ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) } ?: return@runCatching ""
                        com.zhaoxi.app.ai.OfflineOcr.recognizeBest(bmp).text
                    }.getOrDefault("")
                }
                raw = if (text.isNotBlank()) text else raw
                busy = false
                if (text.isNotBlank()) {
                    val d0 = ScheduleTools.parseMeetingText(text)
                    val conf = com.zhaoxi.app.ai.OcrConfidence.meetingScore(
                        text, d0?.meetingNo?.isNotBlank() == true, d0?.time != null,
                        d0?.link?.isNotBlank() == true, d0?.let { t -> t.title.isNotBlank() && !t.title.endsWith("会议") } == true
                    )
                    ocrConf = conf
                    rawBeforeAi = ""
                    ocrQuota = com.zhaoxi.app.ai.AiQuotaClient.status(ctx)
                    if (conf >= com.zhaoxi.app.ai.OcrConfidence.THRESHOLD) {
                        aiMsg = "本地识别置信度约 ${com.zhaoxi.app.ai.OcrConfidence.percent(conf)}%（清晰可信），未消耗 AI 复核次数"
                    } else if (autoLowVerify) {
                        aiMsg = "本地置信度约 ${com.zhaoxi.app.ai.OcrConfidence.percent(conf)}% 偏低，按「低置信自动复核」设置自动用 AI 校对…"
                        runMeetingAiVerify(text, conf)
                    } else {
                        aiMsg = "本地置信度约 ${com.zhaoxi.app.ai.OcrConfidence.percent(conf)}% 偏低（已关闭自动复核，可手动点下方 AI 复核）"
                    }
                }
            }
        }
    }
    val draft = remember(raw) { ScheduleTools.parseMeetingText(raw) }
    LaShell(AppLang.t("线上会议识别", "Meeting capture"), AppLang.t("相册选会议通知截图，或粘贴小爱同学 / 群消息文本，自动提取会议号与时间", "Pick a screenshot or paste text — extracts meeting ID and time"), onClose) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            LBtn(if (busy) AppLang.t("识别中…", "Recognizing…") else AppLang.t("从相册选会议截图 OCR", "OCR from photo"), { pick.launch("image/*") }, accent = Teal)
            OutlinedTextField(
                value = raw, onValueChange = { raw = it.take(1000) }, modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("粘贴会议通知，如：腾讯会议号：123-456-789\n明天下午三点\n会议主题：项目组会", fontFamily = Sans, fontSize = 12.sp, color = InkFaint) },
                minLines = 4, maxLines = 8, shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = com.zhaoxi.app.ui.theme.Ink, unfocusedTextColor = com.zhaoxi.app.ui.theme.Ink, focusedBorderColor = Teal, unfocusedBorderColor = Line, focusedContainerColor = CardWhite, unfocusedContainerColor = CardWhite)
            )
            if (raw.isNotBlank()) {
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                        .background(if (ocrConf >= com.zhaoxi.app.ai.OcrConfidence.THRESHOLD) TealSoft.copy(alpha = 0.45f) else AmberSoft.copy(alpha = 0.6f))
                        .padding(horizontal = 11.dp, vertical = 9.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (ocrConf >= com.zhaoxi.app.ai.OcrConfidence.THRESHOLD) "✓ 置信度 ${com.zhaoxi.app.ai.OcrConfidence.percent(ocrConf)}% · 本地已够准" else "⚠ 置信度 ${com.zhaoxi.app.ai.OcrConfidence.percent(ocrConf)}% · 建议 AI 复核",
                            fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f)
                        )
                        Text(
                            if (autoLowVerify) "低置信自动复核：开" else "低置信自动复核：关",
                            fontFamily = Sans, fontSize = 10.sp, color = Teal,
                            modifier = Modifier.clickable {
                                autoLowVerify = !autoLowVerify
                                autoVerifyPrefs.edit().putBoolean("auto", autoLowVerify).apply()
                            }.padding(4.dp)
                        )
                    }
                    if (ocrConf < com.zhaoxi.app.ai.OcrConfidence.THRESHOLD) {
                        LBtn(
                            if (aiBusy) "AI 复核校对中…" else "🤖 AI 复核校对（本月免费剩 ${ocrQuota?.ocrFreeLeft ?: 4}/4 次）",
                            { if (!aiBusy) scope.launch { runMeetingAiVerify(raw, ocrConf) } },
                            accent = InkSolid
                        )
                    }
                    if (aiMsg.isNotBlank()) Text(aiMsg, fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, color = if (aiMsg.startsWith("✨")) Teal else InkSoft)
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        if (rawBeforeAi.isNotBlank()) {
                            Text("撤销 AI 修改", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Coral,
                                modifier = Modifier.clickable { raw = rawBeforeAi; rawBeforeAi = ""; aiMsg = "已恢复 AI 修改前的原文" }.padding(vertical = 2.dp))
                        }
                        Text("邀请码 / 加油包 ›", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Teal,
                            modifier = Modifier.clickable { showQuotaCenter = true }.padding(vertical = 2.dp))
                    }
                }
            }
            val d = draft
            if (d != null) {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CardWhite).border(1.dp, Teal.copy(alpha = 0.5f), RoundedCornerShape(20.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("识别结果 · ${d.platform}", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Teal)
                    Text("${d.title} · ${d.date} ${d.time ?: AppLang.t("全天", "All day")}", fontFamily = Sans, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Ink)
                    if (d.meetingNo.isNotBlank()) Text("会议号：${d.meetingNo}", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Coral)
                    if (d.link.isNotBlank()) Text(d.link, fontFamily = Sans, fontSize = 11.sp, color = InkSoft)
                    Spacer(Modifier.height(4.dp))
                    LBtn(AppLang.t("保存到日程", "Save to schedule"), {
                        val note = buildString {
                            if (d.meetingNo.isNotBlank()) append("会议号：${d.meetingNo}")
                            if (d.link.isNotBlank()) { if (isNotEmpty()) append(" · "); append(d.link) }
                        }
                        val task = TaskItem(
                            id = TaskStore.newId("m"), title = d.title.take(30), type = TaskType.MEETING,
                            date = d.date, time = d.time, note = note, raw = raw, rawSegment = raw.take(60), source = "meeting_ocr"
                        )
                        if (commitOverride != null) commitOverride(listOf(task)) else state?.addTasks(listOf(task))
                        onClose()
                    }, accent = InkSolid)
                }
            } else Text(AppLang.t("提示：也支持小爱同学「传送/复制会议通知」后把文字粘贴到这里。", "Tip: paste copied meeting text from XiaoAi."), fontFamily = Sans, fontSize = 11.sp, color = InkSoft)
            Spacer(Modifier.height(20.dp))
        }
    }
    if (showQuotaCenter) {
        AiQuotaCenterDialog(onDismiss = { showQuotaCenter = false }, onOpenCloudLogin = { showQuotaCenter = false; android.widget.Toast.makeText(ctx, "请到「我的 → 朝夕账号」登录后再回来复核", android.widget.Toast.LENGTH_LONG).show() })
    }
}

// ---------------------------------------------------------------- 请假 / 调休平移

@Composable
fun LeaveShiftSheet(state: ZhaoxiState, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val today = LocalDate.now()
    var fromStart by remember { mutableStateOf(today.toString()) }
    var fromEnd by remember { mutableStateOf(today.plusDays(1).toString()) }
    var toStart by remember { mutableStateOf(today.plusDays(7).toString()) }
    var doneMsg by remember { mutableStateOf("") }
    LaShell(AppLang.t("请假 / 调休平移", "Shift a date range"), AppLang.t("把某几天的日程整体挪到另一周，保持天数间隔和具体时刻", "Move a range of schedules keeping offsets and times"), onClose) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("起始段开始日期（YYYY-MM-DD）", fontFamily = Sans, fontSize = 11.sp, color = InkSoft); LInput(fromStart, { fromStart = it.take(10) }, "2026-12-28")
            Text("起始段结束日期（含当天）", fontFamily = Sans, fontSize = 11.sp, color = InkSoft); LInput(fromEnd, { fromEnd = it.take(10) }, "2026-12-29")
            Text("平移到哪一天（新区间的第一天）", fontFamily = Sans, fontSize = 11.sp, color = InkSoft); LInput(toStart, { toStart = it.take(10) }, "2027-01-04")

            LBtn(AppLang.t("预览并整体平移", "Move range"), {
                val fs = runCatching { LocalDate.parse(fromStart) }.getOrNull()
                val fe = runCatching { LocalDate.parse(fromEnd) }.getOrNull()
                val ts = runCatching { LocalDate.parse(toStart) }.getOrNull()
                if (fs == null || fe == null || ts == null || fe.isBefore(fs)) { doneMsg = "日期格式不对，应为 YYYY-MM-DD 且结束不早于开始"; return@LBtn }
                val affected = state.data.tasks.count { it.date >= fs.toString() && it.date <= fe.toString() }
                val next = ScheduleTools.shiftRange(state.data.tasks, fs, fe, ts)
                state.replaceTasks(next)
                com.zhaoxi.app.audio.Sfx.play(ctx, "ok")
                doneMsg = "已平移 $affected 项日程（每条的备注保留了原日期，可再调整）"
            }, accent = InkSolid)
            if (doneMsg.isNotBlank()) Text(doneMsg, fontFamily = Sans, fontSize = 12.sp, color = Teal, fontWeight = FontWeight.Bold)
            Text(AppLang.t("提示：只改日期不改钟点；跨天跨度保持不变。", "Dates shift as a block; times stay the same."), fontFamily = Sans, fontSize = 10.5.sp, color = InkFaint)
            Spacer(Modifier.height(20.dp))
        }
    }
}

// ---------------------------------------------------------------- 行程秘书：地点 + 通勤 + 碎片时间 + 饭点餐厅

@Composable
fun TripSecretarySheet(state: ZhaoxiState, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val upcoming = remember { state.data.tasks.filter { !it.done }.sortedWith(compareBy({ it.date }, { it.time ?: "99:99" })).take(12) }
    var selectedId by remember { mutableStateOf(upcoming.firstOrNull()?.id ?: "") }
    var origin by remember { mutableStateOf("学校 / 家") }
    var place by remember { mutableStateOf(upcoming.firstOrNull()?.place.orEmpty()) }
    var result by remember { mutableStateOf("") }
    var advice by remember { mutableStateOf<List<String>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    val cur = state.data.tasks.firstOrNull { it.id == selectedId } ?: upcoming.firstOrNull()

    LaShell(AppLang.t("行程秘书", "Trip secretary"), AppLang.t("地点 + 通勤时间 + 路上碎片时间 + 饭点餐厅，帮你把一趟行程排好", "Place, commute, in-transit study and meal stops in one plan"), onClose) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Text("选一件事（线下会议 / 旅行 / 聚餐等）", fontFamily = Sans, fontSize = 11.sp, color = InkSoft)
            upcoming.forEach { t ->
                val on = t.id == selectedId
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (on) TealSoft else CardWhite).border(1.dp, if (on) Teal else Line, RoundedCornerShape(14.dp)).clickable { selectedId = t.id; place = t.place }.padding(10.dp)) {
                    Text("${t.date.substring(5)} ${t.time ?: "全天"} · ${t.title}", fontFamily = Sans, fontSize = 12.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, color = Ink, modifier = Modifier.weight(1f))
                }
            }
            LInput(origin, { origin = it.take(30) }, "出发地（如 学校 / 宿舍 / 火车站）")
            LInput(place, { place = it.take(30) }, "目的地（地点）")
            LBtn(if (busy) "计算中…" else "规划通勤与碎片时间", {
                val t = cur ?: return@LBtn
                state.updateTask(t.copy(place = place.trim()))
                busy = true
                scope.launch {
                    val info = withContext(Dispatchers.IO) { computeCommute(ctx, origin, place) }
                    busy = false
                    result = "${t.date} ${t.time ?: "全天"}「${t.title}」地点：$place\n$info"
                    val startText = t.time ?: "14:00"
                    val st = runCatching { LocalTime.parse(startText) }.getOrNull() ?: LocalTime.of(14, 0)
                    val eatMeal = st.hour in 10..19
                    advice = listOf(
                        "出发前 15 分钟检查证件/钥匙/耳机（可设提前 60 分钟提醒）",
                        "路上碎片时间（约 ${estimateMinutes(info)} 分钟）：" + if (estimateMinutes(info) >= 20) "背 CET 单词 20 个 + 默读 1 段英文" else "快速过 10 个高频词 / 复习 1 道错题",
                        if (eatMeal) "到饭点顺路推荐高性价比简餐：黄焖鸡 / 兰州拉面 / 盒饭套餐（人均约 18–30 元，可去「今晚吃什么」抽或查高德附近）" else "返程安排：结束后预留 ${estimateMinutes(info)} 分钟返程，不在末班车前 10 分钟卡点",
                        "目的地导航：可在手机「地图 / 高德」直接搜索「$place」"
                    )
                }
            }, accent = Teal)
            if (result.isNotBlank()) {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(18.dp)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(result, fontFamily = Sans, fontSize = 11.5.sp, lineHeight = 18.sp, color = Ink)
                    advice.forEachIndexed { i, a -> Text("${i + 1}. $a", fontFamily = Sans, fontSize = 11.sp, lineHeight = 17.sp, color = InkSoft) }
                    LBtn("把这 3 条辅助安排写入日程", {
                        val t = cur ?: return@LBtn
                        val base = runCatching { LocalDateTime.of(LocalDate.parse(t.date), LocalTime.parse(t.time ?: "14:00")) }.getOrNull() ?: LocalDateTime.now().plusHours(1)
                        val travel = estimateMinutes(result)
                        val depart = base.minusMinutes(travel.toLong() + 15)
                        val tod = java.time.format.DateTimeFormatter.ofPattern("HH:mm")
                        val items = listOf(
                            TaskItem(id = TaskStore.newId("t"), title = "出发去 ${place.take(10)}", type = TaskType.COMMUTE, date = depart.toLocalDate().toString(), time = depart.toLocalTime().format(tod), place = origin, note = "预计路程 $travel 分钟", important = true),
                            TaskItem(id = TaskStore.newId("t"), title = "路上碎片：背 CET 单词", type = TaskType.HOMEWORK, date = depart.plusMinutes((travel / 2).coerceAtLeast(5).toLong()).toLocalDate().toString(), time = depart.plusMinutes((travel / 2).coerceAtLeast(5).toLong()).toLocalTime().format(tod), note = "碎片时间利用"),
                            TaskItem(id = TaskStore.newId("t"), title = "抵达并准备：$place".take(20), type = TaskType.TASK, date = depart.plusMinutes(travel.toLong()).toLocalDate().toString(), time = depart.plusMinutes(travel.toLong()).toLocalTime().format(tod), place = place)
                        )
                        state.addTasks(items); onClose()
                    }, accent = InkSolid)
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

private fun estimateMinutes(info: String): Int = commuteMinutes(info)
fun commuteMinutes(info: String): Int = Regex("约 (\\d+) 分钟").find(info)?.groupValues?.get(1)?.toIntOrNull() ?: 35

fun computeCommute(ctx: android.content.Context, origin: String, place: String): String {
    val key = ctx.getSharedPreferences("zhaoxi_food", android.content.Context.MODE_PRIVATE).getString("amap_key", "").orEmpty()
    if (key.isBlank()) return "预计通勤：约 35 分钟（未配置高德 Key 的估算值；在「今晚吃什么 → 附近餐厅」里填一次高德 Key 即可自动计算真实路况路程）。"
    return runCatching {
        fun geo(addr: String): String? {
            val u = "https://restapi.amap.com/v3/geocode/geo?address=${URLEncoder.encode(addr, "UTF-8")}&key=${URLEncoder.encode(key, "UTF-8")}"
            val c = URL(u).openConnection() as HttpURLConnection; c.connectTimeout = 7000; c.readTimeout = 7000
            val t = c.inputStream.bufferedReader().use { it.readText() }; c.disconnect()
            val o = org.json.JSONObject(t)
            if (o.optString("status") != "1") return null
            val g = o.optJSONArray("geocodes")?.optJSONObject(0) ?: return null
            return g.optString("location").takeIf { it.contains(",") }
        }
        val o1 = geo(origin) ?: return "起点的地址没解析出来，请写得更具体一点（含区/路）。"
        val o2 = geo(place) ?: return "目的地地址没解析出来，请写得更具体一点。"
        val u = "https://restapi.amap.com/v3/direction/driving?origin=$o1&destination=$o2&strategy=2&key=${URLEncoder.encode(key, "UTF-8")}"
        val c = URL(u).openConnection() as HttpURLConnection; c.connectTimeout = 7000; c.readTimeout = 7000
        val t = c.inputStream.bufferedReader().use { it.readText() }; c.disconnect()
        val o = org.json.JSONObject(t)
        val route = o.optJSONObject("route")?.optJSONArray("paths")?.optJSONObject(0) ?: return "高德未返回路线（可能是跨城或地址偏远）。"
        val sec = route.optInt("duration", 1800)
        val km = route.optString("distance", "0").toDoubleOrNull()?.div(1000.0) ?: 0.0
        "高德驾车预计约 ${(sec / 60).toInt().coerceAtLeast(1)} 分钟（约 ${"%.1f".format(km)} km，路况 2）"
    }.getOrDefault("高德接口调用失败，按约 35 分钟估算。")
}

// ---------------------------------------------------------------- 场景内嵌：账单导入按钮、地图搜点、任务详情通勤卡

@Composable
fun BillImportButton(state: ZhaoxiState) {
    val ctx = LocalContext.current
    var msg by remember { mutableStateOf("") }
    val csvPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val count = runCatching {
                val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: byteArrayOf()
                val text = String(bytes, Charsets.UTF_8)
                val rows = ScheduleTools.parseBillCsv(text).ifEmpty { ScheduleTools.parseBillCsv(String(bytes, java.nio.charset.Charset.forName("GBK"))) }
                var added = 0
                rows.forEach { r ->
                    val softKey = "${r.date}|${"%.2f".format(r.amount)}"
                    if (!state.data.ledger.any { "${it.date}|${"%.2f".format(it.amount)}" == softKey && (it.note == r.note || r.note.length > 4 && it.note.contains(r.note.take(4))) }) {
                        state.addLedger(r.date, r.amount, r.category, r.note); added++
                    }
                }
                added
            }.getOrDefault(0)
            msg = if (count > 0) "已导入 $count 笔新账单（自动分类并去重）" else "没有识别到新账单：选微信/支付宝导出的 CSV 文件"
        }
    }
    Column {
        Box(Modifier.clip(RoundedCornerShape(50)).background(TealSoft).clickable { csvPicker.launch(arrayOf("*/*", "text/csv", "text/comma-separated-values")) }.padding(horizontal = 11.dp, vertical = 7.dp)) {
            Text("📥 导入微信 / 支付宝账单 CSV", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.TealStrong)
        }
        if (msg.isNotBlank()) { Spacer(Modifier.height(5.dp)); Text(msg, fontFamily = Sans, fontSize = 10.5.sp, color = Teal) }
    }
}

/** 地图选点：有高德 Key 走高德 POI；没有则用 OpenStreetMap Nominatim 公开搜索；也可打开高德网页手动选。 */
@Composable
fun PlaceSearchDialog(initial: String, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var q by remember { mutableStateOf(initial) }
    var busy by remember { mutableStateOf(false) }
    var rows by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var msg by remember { mutableStateOf("") }

    fun search() {
        if (q.trim().length < 2) { msg = "至少输入两个字，如「市民中心」"; return }
        busy = true; msg = ""
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val key = ctx.getSharedPreferences("zhaoxi_food", android.content.Context.MODE_PRIVATE).getString("amap_key", "").orEmpty()
                    if (key.isNotBlank()) {
                        val url = "https://restapi.amap.com/v3/place/text?keywords=${URLEncoder.encode(q.trim(), "UTF-8")}&offset=8&page=1&key=${URLEncoder.encode(key, "UTF-8")}"
                        val c = URL(url).openConnection() as HttpURLConnection; c.connectTimeout = 8000; c.readTimeout = 8000
                        val text = c.inputStream.bufferedReader().use { it.readText() }; c.disconnect()
                        val o = org.json.JSONObject(text)
                        if (o.optString("status") != "1") throw IllegalStateException("高德 ${o.optString("info")} (${o.optString("infocode")})")
                        val a = o.optJSONArray("pois") ?: org.json.JSONArray()
                        (0 until a.length()).mapNotNull { i -> a.optJSONObject(i)?.let { it.optString("name") to it.optString("address", "").take(28) } }.filter { it.first.isNotBlank() }
                    } else {
                        val url = "https://nominatim.openstreetmap.org/search?format=json&limit=8&q=${URLEncoder.encode(q.trim(), "UTF-8")}"
                        val c = URL(url).openConnection() as HttpURLConnection
                        c.setRequestProperty("User-Agent", "ZhaoxiAndroid/2.13 (personal productivity app)")
                        c.connectTimeout = 8000; c.readTimeout = 8000
                        val text = c.inputStream.bufferedReader().use { it.readText() }; c.disconnect()
                        val a = org.json.JSONArray(text)
                        (0 until a.length()).mapNotNull { i ->
                            a.optJSONObject(i)?.let {
                                val full = it.optString("display_name")
                                full.substringBefore(",").take(22) to full.take(40)
                            }
                        }.distinctBy { it.first }
                    }
                }.getOrElse { emptyList() }
            }
            rows = result
            msg = if (result.isEmpty()) "没搜到，换个更具体的词；也可以点下方「打开高德地图网页选点」" else "点一条即可填入地点"
            busy = false
        }
    }

    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss, containerColor = CardWhite, shape = RoundedCornerShape(24.dp),
        title = { Text("搜索地点 / 地图选点", fontFamily = Sans, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Ink) },
        text = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    LInput(q, { q = it.take(40) }, "输入学校、楼名、车站、商场…", Modifier.weight(1f))
                    LBtn(if (busy) "…" else "搜", { if (!busy) search() }, accent = Teal)
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("宿舍", "图书馆", "教学楼", "火车站", "市民中心").forEach { hint ->
                        Text(hint, fontFamily = Sans, fontSize = 10.sp, color = InkSoft, modifier = Modifier.clip(RoundedCornerShape(50)).background(PaperDeep).clickable { q = hint; search() }.padding(horizontal = 8.dp, vertical = 5.dp))
                    }
                }
                if (msg.isNotBlank()) Text(msg, fontFamily = Sans, fontSize = 10.sp, color = InkSoft)
                rows.take(8).forEach { (name, addr) ->
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Paper).clickable { onPick(name) }.padding(10.dp)) {
                        Text(name, fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink)
                        Text(addr, fontFamily = Sans, fontSize = 10.sp, color = InkFaint, maxLines = 1)
                    }
                }
                Text("🔗 打开高德地图网页手动选点（搜到后复制地名回来）", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Teal,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://www.amap.com/"))) }.padding(vertical = 6.dp))
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("取消", color = InkSoft) } }
    )
}

/** 行程秘书能力融入任务详情：填了地点的事项自动出现通勤、出发时刻、路上碎片与导航，不单独占一块入口。 */
@Composable
fun TaskCommuteInlineCard(task: TaskItem, onAddTasks: (List<TaskItem>) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var origin by remember { mutableStateOf(ctx.getSharedPreferences("zhaoxi_food", android.content.Context.MODE_PRIVATE).getString("commute_origin", "学校 / 家").orEmpty()) }
    var info by remember(task.id, task.place) { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var showGuide by remember { mutableStateOf(false) }
    var planMsg by remember { mutableStateOf("") }

    LaunchedEffect(task.place, origin) {
        if (task.place.isBlank()) return@LaunchedEffect
        val hasKey = ctx.getSharedPreferences("zhaoxi_food", android.content.Context.MODE_PRIVATE).getString("amap_key", "").orEmpty().isNotBlank()
        if (!hasKey) info = computeCommute(ctx, origin, task.place)
    }
    val travel = if (info.isBlank()) 35 else commuteMinutes(info)
    val base = runCatching { LocalDateTime.of(LocalDate.parse(task.date), LocalTime.parse(task.time ?: "09:00")) }.getOrNull() ?: LocalDateTime.now().plusHours(1)
    val depart = base.minusMinutes((travel + 15).toLong())
    val tod = java.time.format.DateTimeFormatter.ofPattern("HH:mm")

    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(TealSoft.copy(alpha = 0.45f)).border(1.dp, Teal.copy(alpha = 0.3f), RoundedCornerShape(20.dp)).padding(13.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("🧭 出发与路程安排", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
            Text(if (busy) "算路中…" else "算高德路况", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.TealStrong,
                modifier = Modifier.clickable(enabled = !busy) {
                    busy = true
                    scope.launch {
                        ctx.getSharedPreferences("zhaoxi_food", android.content.Context.MODE_PRIVATE).edit().putString("commute_origin", origin).apply()
                        info = withContext(Dispatchers.IO) { computeCommute(ctx, origin, task.place) }
                        busy = false
                    }
                }.padding(5.dp))
        }
        LInput(origin, { origin = it.take(24) }, "从哪里出发？如 宿舍 / 家 / 大学城")
        Text(
            info.ifBlank { "填好出发地后点「算高德路况」，没配 Key 时先按 35 分钟估算。建议 $travel 分钟路程外再多留 15 分钟余量。" } +
                if (task.time != null) "\n→ 建议 ${depart.format(tod)} 出发（已含 15 分钟提前量）" else "\n→ 这是全天事项，出发时间可在下方写入时自定义",
            fontFamily = Sans, fontSize = 11.sp, lineHeight = 17.sp, color = Ink
        )
        Text("🎧 路上约 $travel 分钟：" + if (travel >= 20) "可背 15–20 个单词或听一小节播客，注意换乘别坐过站。" else "时间短，用来回消息、列今晚清单或闭眼休息即可，别挤时间看视频。",
            fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 16.sp, color = InkSoft)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Box(Modifier.clip(RoundedCornerShape(50)).background(InkSolid).clickable {
                val departDate = depart.toLocalDate().toString()
                val items = mutableListOf(
                    TaskItem(id = TaskStore.newId("t"), title = "出发去 ${task.title.take(8)}", type = TaskType.COMMUTE, date = departDate, time = depart.toLocalTime().format(tod), place = origin, note = "路程约 $travel 分钟 · 提前 15 分钟出门", important = true)
                )
                if (travel >= 12) items.add(TaskItem(id = TaskStore.newId("t"), title = "路上碎片：单词/复盘", type = TaskType.HOMEWORK, date = depart.plusMinutes((travel / 2).coerceAtLeast(5).toLong()).toLocalDate().toString(), time = depart.plusMinutes((travel / 2).coerceAtLeast(5).toLong()).toLocalTime().format(tod), note = "去 ${task.place} 路上，约 $travel 分钟通勤"))
                val existing = TaskStore.load(ctx).tasks.filter { it.date == departDate && it.title.startsWith("出发去 ${task.title.take(8)}") }.size
                if (existing > 0) planMsg = "这一天已经写过这趟出发提醒了，没重复添加" else { onAddTasks(items); planMsg = "已写入 ${items.size} 条出发与路上提醒（可在日程里再改）" }
            }.padding(horizontal = 11.dp, vertical = 7.dp)) {
                Text("＋ 写入出发与碎片提醒", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Lime)
            }
            Box(Modifier.clip(RoundedCornerShape(50)).background(CardWhite).clickable {
                val kw = URLEncoder.encode(task.place, "UTF-8")
                ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://uri.amap.com/search?keyword=$kw")))
            }.padding(horizontal = 11.dp, vertical = 7.dp)) { Text("🗺 打开导航", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Teal) }
            Box(Modifier.clip(RoundedCornerShape(50)).background(PaperDeep).clickable { showGuide = true }.padding(horizontal = 11.dp, vertical = 7.dp)) {
                Text("高德 Key 教程", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = InkSoft)
            }
        }
        if (planMsg.isNotBlank()) Text(planMsg, fontFamily = Sans, fontSize = 10.sp, color = com.zhaoxi.app.ui.theme.TealStrong)
    }
    if (showGuide) AmapGuideDialog(onClose = { showGuide = false }, onKeySaved = { origin = origin })
}

// ---------------------------------------------------------------- 今日页「秘书与小工具」卡片（含账单导入）

@Composable
fun AssistantToolsCard(state: ZhaoxiState) {
    val ctx = LocalContext.current
    var which by remember { mutableStateOf<String?>(null) }
    val msgState = remember { mutableStateOf("") }
    val csvPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val count = runCatching {
                val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: byteArrayOf()
                val text = runCatching { bytes.toString(Charsets.UTF_8) }.getOrDefault("")
                val rows = ScheduleTools.parseBillCsv(text).ifEmpty { ScheduleTools.parseBillCsv(String(bytes, java.nio.charset.Charset.forName("GBK"))) }
                val existing = state.data.ledger.map { "${it.date}|${"%.2f".format(it.amount)}|${it.note}" }.toSet()
                var added = 0
                rows.forEach { r ->
                    val key = "${r.date}|${"%.2f".format(r.amount)}|${r.note}"
                    val softKey = "${r.date}|${"%.2f".format(r.amount)}"
                    if (!state.data.ledger.any { "${it.date}|${"%.2f".format(it.amount)}" == softKey && (it.note == r.note || r.note.length > 4 && it.note.contains(r.note.take(4))) }) {
                        state.addLedger(r.date, r.amount, r.category, r.note); added++
                    }
                }
                added
            }.getOrDefault(0)
            msgState.value = if (count > 0) "已从账单导入 $count 笔（自动分类并去重）" else "没识别出新账单：支持微信/支付宝导出的 CSV 文件"
        }
    }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(CardWhite).border(1.dp, Line.copy(alpha = 0.8f), RoundedCornerShape(22.dp)).padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(AppLang.t("小秘书 · 协作与日程工具", "Assistant & collaboration"), fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink)
            Spacer(Modifier.weight(1f))
            Text("导入账单 CSV", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.TealStrong, modifier = Modifier.clip(RoundedCornerShape(50)).background(TealSoft).clickable { csvPicker.launch(arrayOf("*/*")) }.padding(horizontal = 9.dp, vertical = 5.dp))
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ToolChip("👥 小组/好友", Modifier.weight(1f)) { which = "group" }
            ToolChip("📹 会议识别", Modifier.weight(1f)) { which = "meeting" }
        }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ToolChip("🧭 行程秘书", Modifier.weight(1f)) { which = "trip" }
            ToolChip("📅 请假调休", Modifier.weight(1f)) { which = "leave" }
        }
        if (msgState.value.isNotBlank()) { Spacer(Modifier.height(6.dp)); Text(msgState.value, fontFamily = Sans, fontSize = 10.5.sp, color = Teal) }
    }
    when (which) {
        "group" -> GroupTasksScreen(state, onClose = { which = null })
        "meeting" -> MeetingOcrSheet(state, onClose = { which = null })
        "trip" -> TripSecretarySheet(state, onClose = { which = null })
        "leave" -> LeaveShiftSheet(state, onClose = { which = null })
    }
}

@Composable
private fun ToolChip(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(modifier.clip(RoundedCornerShape(14.dp)).background(Paper).border(1.dp, Line.copy(alpha = 0.8f), RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(vertical = 9.dp), contentAlignment = Alignment.Center) {
        Text(label, fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Ink)
    }
}
