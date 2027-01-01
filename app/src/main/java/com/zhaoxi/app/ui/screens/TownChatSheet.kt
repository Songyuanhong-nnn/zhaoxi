package com.zhaoxi.app.ui.screens
import com.zhaoxi.app.ui.components.AnimatedAppDialog
import com.zhaoxi.app.ui.theme.TealSoft

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.zhaoxi.app.town.AgentLine
import com.zhaoxi.app.town.KIND_CHAT
import com.zhaoxi.app.town.KIND_DIALOG
import com.zhaoxi.app.town.KIND_OBS
import com.zhaoxi.app.town.KIND_REFLECT
import com.zhaoxi.app.town.TownAgents
import com.zhaoxi.app.town.affinityLevel
import com.zhaoxi.app.town.affinityLevelName
import com.zhaoxi.app.ui.AppLang
import com.zhaoxi.app.ui.components.PressBox
import com.zhaoxi.app.ui.components.Text
import com.zhaoxi.app.ui.theme.CardWhite
import com.zhaoxi.app.ui.theme.Coral
import com.zhaoxi.app.ui.theme.Ink
import com.zhaoxi.app.ui.theme.InkFaint
import com.zhaoxi.app.ui.theme.InkSoft
import com.zhaoxi.app.ui.theme.Lime
import com.zhaoxi.app.ui.theme.LimeSoft
import com.zhaoxi.app.ui.theme.Line
import com.zhaoxi.app.ui.theme.Paper
import com.zhaoxi.app.ui.theme.PaperDeep
import com.zhaoxi.app.ui.theme.Sans
import com.zhaoxi.app.ui.theme.Teal
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.zhaoxi.app.ui.theme.InkSolid

private data class ChatTurn(val mine: Boolean, val zh: String, val en: String)

/**
 * 和居民聊天：对话 / 记忆 / 计划 三个分页。
 * 对话里的每一句玩家发言都会写入对方的记忆流；「记忆」页能看到 TA 记住的事与反思，「计划」页是今天的日程。
 */
@Composable
fun TownChatSheet(agents: TownAgents, agentId: String, onDismiss: () -> Unit) {
    val person = agents.person(agentId) ?: return
    val def = person.def
    var tab by remember(agentId) { mutableIntStateOf(0) }
    val log = remember(agentId) { mutableStateListOf<ChatTurn>() }
    var input by remember(agentId) { mutableStateOf("") }
    var giftOpen by remember(agentId) { mutableStateOf(false) }
    var affinity by remember(agentId) { mutableIntStateOf(person.affinity) }
    val listState = rememberLazyListState()
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    // 横屏（屏幕高度不足 560dp）时压缩留白与消息区高度，保证快捷话题、互动按钮和输入框都在一屏内
    val compact = LocalConfiguration.current.screenHeightDp < 560

    LaunchedEffect(agentId) {
        if (log.isEmpty()) {
            val g = agents.greet(agentId, System.currentTimeMillis())
            log.add(ChatTurn(false, g.zh, g.en))
        }
    }
    LaunchedEffect(log.size, tab) {
        if (tab == 0 && log.isNotEmpty()) runCatching { listState.animateScrollToItem(log.size - 1) }
    }

    fun reply(line: AgentLine) {
        log.add(ChatTurn(false, line.zh, line.en))
        agents.pushBubble(agentId, line, System.currentTimeMillis(), 5200)
    }
    fun sendText() {
        val text = input.trim()
        if (text.isEmpty()) return
        log.add(ChatTurn(true, text, text))
        input = ""
        val line = agents.say(agentId, text, System.currentTimeMillis())
        reply(line)
        affinity = agents.person(agentId)?.affinity ?: affinity
    }

    AnimatedAppDialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            Modifier.fillMaxSize().padding(horizontal = if (compact) 22.dp else 14.dp, vertical = if (compact) 6.dp else 26.dp),
            contentAlignment = Alignment.BottomCenter
        ) {
            Column(
                Modifier.fillMaxWidth().heightIn(max = if (compact) (LocalConfiguration.current.screenHeightDp - 14).coerceAtLeast(250).dp else 640.dp).clip(RoundedCornerShape(28.dp)).background(CardWhite).padding(if (compact) 12.dp else 16.dp)
            ) {
                // 头部：头像 · 名字 · 身份
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(42.dp).clip(CircleShape).background(Color(def.shirt)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(AppLang.t(def.zh.take(1), def.en.take(1)), fontFamily = Sans, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(AppLang.t(def.zh, def.en), fontFamily = Sans, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink)
                        Text(AppLang.t("${def.roleZh} · 朝夕镇居民", "${def.roleEn} · Zhaoxi Town resident"), fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft)
                        val lvName = affinityLevelName(affinity)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                AppLang.t("好感 $affinity · ${lvName.first}", "Affinity $affinity · ${lvName.second}"),
                                fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Coral
                            )
                        }
                        Spacer(Modifier.height(3.dp))
                        Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(50)).background(PaperDeep)) {
                            Box(Modifier.fillMaxWidth((affinity / 100f).coerceIn(0f, 1f)).height(4.dp).clip(RoundedCornerShape(50)).background(Coral))
                        }
                    }
                    PressBox(
                        onClick = onDismiss,
                        modifier = Modifier.size(34.dp).clip(CircleShape).background(Paper)
                    ) {
                        Icon(Icons.Rounded.Close, AppLang.t("关闭", "Close"), tint = Ink, modifier = Modifier.size(18.dp))
                    }
                }
                Spacer(Modifier.height(10.dp))
                // 分页
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(Paper).padding(3.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(
                        0 to AppLang.t("对话", "Chat"),
                        1 to AppLang.t("记忆", "Memory"),
                        2 to AppLang.t("计划", "Plan")
                    ).forEach { (idx, label) ->
                        val on = tab == idx
                        PressBox(
                            onClick = { tab = idx },
                            modifier = Modifier.weight(1f).clip(RoundedCornerShape(50)).background(if (on) InkSolid else Color.Transparent).padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(label, fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = if (on) Lime else InkSoft)
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))

                when (tab) {
                    0 -> {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxWidth().heightIn(min = if (compact) 56.dp else 140.dp, max = if (compact) 128.dp else 330.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            itemsIndexed(log) { _, turn ->
                                val mine = turn.mine
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
                                    Box(
                                        Modifier.widthIn(max = 258.dp).clip(
                                            RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = if (mine) 16.dp else 5.dp, bottomEnd = if (mine) 5.dp else 16.dp)
                                        ).background(if (mine) InkSolid else PaperDeep).padding(horizontal = 12.dp, vertical = 8.dp)
                                    ) {
                                        Text(
                                            AppLang.t(turn.zh, turn.en), fontFamily = Sans, fontSize = 12.5.sp, lineHeight = 18.sp,
                                            color = if (mine) Color.White else Ink
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        // 快捷话题
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            agents.topics().forEach { tp ->
                                PressBox(
                                    onClick = {
                                        log.add(ChatTurn(true, tp.zh, tp.en))
                                        reply(agents.ask(agentId, tp.id, System.currentTimeMillis()))
                                    },
                                    modifier = Modifier.clip(RoundedCornerShape(50)).background(Paper).padding(horizontal = 11.dp, vertical = 7.dp)
                                ) {
                                    Text(AppLang.t(tp.zh, tp.en), fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = InkSoft)
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        // 互动：送礼 / 一起走走 / 教手艺
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            val acts = listOf(
                                "gift" to AppLang.t("🎁 送礼", "🎁 Give a gift"),
                                "walk" to AppLang.t("🚶 一起走走", "🚶 Walk together"),
                                "teach" to AppLang.t("🎓 请TA教手艺", "🎓 Ask for a lesson")
                            )
                            acts.forEach { (id, label) ->
                                val on = id == "gift" && giftOpen
                                PressBox(
                                    onClick = {
                                        when (id) {
                                            "gift" -> { giftOpen = !giftOpen }
                                            "walk" -> { giftOpen = false; reply(agents.invite(agentId, System.currentTimeMillis())); affinity = agents.person(agentId)?.affinity ?: affinity }
                                            else -> { giftOpen = false; reply(agents.teach(agentId, System.currentTimeMillis())); affinity = agents.person(agentId)?.affinity ?: affinity }
                                        }
                                    },
                                    modifier = Modifier.clip(RoundedCornerShape(50)).background(if (on) InkSolid else LimeSoft).padding(horizontal = 11.dp, vertical = 7.dp)
                                ) {
                                    Text(label, fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = if (on) Lime else Ink)
                                }
                            }
                        }
                        if (giftOpen) {
                            val bag = agents.bagList()
                            Spacer(Modifier.height(6.dp))
                            if (bag.isEmpty()) {
                                Text(AppLang.t("背包里还没有能送的东西：去花圃采花、到池塘钓鱼，或在图书馆读书吧。", "Your bag is empty — pick flowers, fish at the pond or read at the Library."), fontFamily = Sans, fontSize = 10.sp, color = InkFaint)
                            } else {
                                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    bag.forEach { (item, count) ->
                                        PressBox(
                                            onClick = {
                                                val line = agents.give(agentId, item.id, System.currentTimeMillis())
                                                reply(line)
                                                affinity = agents.person(agentId)?.affinity ?: affinity
                                                giftOpen = false
                                            },
                                            modifier = Modifier.clip(RoundedCornerShape(50)).background(Paper).padding(horizontal = 10.dp, vertical = 7.dp)
                                        ) {
                                            Text("${item.glyph} ${AppLang.t(item.zh, item.en)} ×$count", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                                        }
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = input,
                                onValueChange = { input = it.replace("\n", " ").take(80) },
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                                placeholder = { Text(AppLang.t("说点什么，或者告诉 TA 你的名字、喜好…", "Say something — or tell them your name, what you like…"), fontFamily = Sans, fontSize = 11.5.sp, color = InkFaint) },
                                shape = RoundedCornerShape(16.dp),
                                textStyle = androidx.compose.ui.text.TextStyle(fontFamily = Sans, fontSize = 12.5.sp, color = Ink),
                                colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = com.zhaoxi.app.ui.theme.Ink, unfocusedTextColor = com.zhaoxi.app.ui.theme.Ink, 
                                    focusedBorderColor = Ink, unfocusedBorderColor = Line,
                                    focusedContainerColor = Paper, unfocusedContainerColor = Paper, cursorColor = Coral
                                )
                            )
                            Spacer(Modifier.width(8.dp))
                            PressBox(
                                onClick = { sendText() },
                                modifier = Modifier.size(46.dp).clip(CircleShape).background(if (input.isNotBlank()) InkSolid else PaperDeep),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Send, AppLang.t("发送", "Send"), tint = if (input.isNotBlank()) Lime else InkFaint, modifier = Modifier.size(18.dp))
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        if (!compact) {
                            Text(
                                AppLang.t("居民会记住你说过的话；聊得多了，TA 还会形成自己的「反思」。", "Residents remember what you say — talk enough and they form their own reflections."),
                                fontFamily = Sans, fontSize = 9.5.sp, color = InkFaint, lineHeight = 13.sp
                            )
                        }
                    }
                    1 -> {
                        val reflections = agents.reflectionsOf(agentId)
                        val memories = agents.memoriesOf(agentId, 14)
                        Column(Modifier.fillMaxWidth().heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                            Text(AppLang.t("反思 · Reflections", "Reflections"), fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Teal)
                            Spacer(Modifier.height(6.dp))
                            if (reflections.isEmpty()) {
                                Text(AppLang.t("还没有形成反思，多聊几次或过一阵再来看看。", "No reflections yet — chat a bit more or come back later."), fontFamily = Sans, fontSize = 11.sp, color = InkFaint)
                            } else {
                                reflections.forEach { r ->
                                    Column(
                                        Modifier.fillMaxWidth().padding(bottom = 7.dp).clip(RoundedCornerShape(14.dp)).background(TealSoft).padding(horizontal = 11.dp, vertical = 9.dp)
                                    ) {
                                        Text(AppLang.t(r.zh, r.en), fontFamily = Sans, fontSize = 11.5.sp, lineHeight = 16.5.sp, color = Ink)
                                        Spacer(Modifier.height(3.dp))
                                        Text(timeFmt.format(Date(r.ts)) + " · " + AppLang.t("重要度", "Importance") + " " + r.importance, fontFamily = Sans, fontSize = 9.sp, color = InkFaint)
                                    }
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(AppLang.t("记忆流 · Memory stream", "Memory stream"), fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Teal)
                            Spacer(Modifier.height(6.dp))
                            memories.forEach { m ->
                                val kindLabel = when (m.kind) {
                                    KIND_OBS -> AppLang.t("观察", "Observed")
                                    KIND_CHAT -> AppLang.t("对话", "Talked")
                                    KIND_DIALOG -> AppLang.t("偶遇", "Met")
                                    KIND_REFLECT -> AppLang.t("反思", "Reflected")
                                    else -> m.kind
                                }
                                Column(Modifier.fillMaxWidth().padding(bottom = 6.dp).clip(RoundedCornerShape(12.dp)).background(Paper).padding(horizontal = 10.dp, vertical = 8.dp)) {
                                    Text(AppLang.t(m.zh, m.en), fontFamily = Sans, fontSize = 11.sp, lineHeight = 16.sp, color = Ink)
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        "${timeFmt.format(Date(m.ts))} · $kindLabel · " + AppLang.t("重要度", "Importance") + " ${m.importance}",
                                        fontFamily = Sans, fontSize = 9.sp, color = InkFaint
                                    )
                                }
                            }
                        }
                    }
                    else -> {
                        val rows = agents.planRows(agentId, System.currentTimeMillis())
                        Column(Modifier.fillMaxWidth().heightIn(max = 360.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            rows.forEach { row ->
                                Row(
                                    Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp)).background(if (row.current) InkSolid else Paper).padding(horizontal = 11.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (row.current) {
                                        Box(Modifier.size(7.dp).clip(CircleShape).background(Lime))
                                        Spacer(Modifier.width(7.dp))
                                    }
                                    Text(
                                        AppLang.t(row.zh, row.en), fontFamily = Sans, fontSize = 11.5.sp, lineHeight = 16.sp,
                                        color = if (row.current) Color.White else Ink
                                    )
                                }
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(AppLang.t("日程随真实时间推进：居民会按点走街串巷、在同一个地方碰面聊天。", "The schedule follows the real clock: residents walk between places and strike up chats when they meet."), fontFamily = Sans, fontSize = 9.5.sp, color = InkFaint, lineHeight = 13.sp)
                        }
                    }
                }
            }
        }
    }
}
