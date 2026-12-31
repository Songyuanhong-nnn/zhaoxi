package com.zhaoxi.app.ui.screens

import android.content.Context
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhaoxi.app.ai.AiQuotaClient
import com.zhaoxi.app.clue.EmailClueHelper
import com.zhaoxi.app.clue.MailImapReader
import com.zhaoxi.app.clue.ScheduleClue
import com.zhaoxi.app.data.TaskItem
import com.zhaoxi.app.sync.CloudAuth
import com.zhaoxi.app.ui.components.AnimatedAppDialog
import com.zhaoxi.app.ui.theme.Amber
import com.zhaoxi.app.ui.theme.CardWhite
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
import java.time.LocalDate

/**
 * 「发现行程线索 · 智能拆解」确认弹窗（v2.17.0）。
 * - 标题具体：以标题智能拆解，正文补全细节；标题空泛（如「出来玩」）：自动以正文为主拆解并拟出明确标题；
 * - 若通知正文缺失/太短且用户配置了本机 IMAP，自动拉取匹配信件正文补全（只读、授权码不上云）；
 * - 已登录时默认尝试云端 AI 智能拆解（与智能拆解共用每日免费次数，失败不扣费、自动回退本地免费拆解）；
 * - 多条结果支持勾选，确认后才一次性批量写入日程。
 */
@Composable
fun ClueConfirmDialog(
    rawClue: String,
    mailTitle: String,
    mailBody: String,
    senderHint: String,
    sourceLabel: String,
    existingTasks: List<TaskItem>,
    onClose: () -> Unit,
    onAddTasks: (List<TaskItem>) -> Unit,
    onOpenImapSettings: () -> Unit
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val todayIso = remember { LocalDate.now().toString() }
    val isMail = mailTitle.isNotBlank() || mailBody.isNotBlank() || sourceLabel.startsWith("邮件")

    var bodyUsed by remember { mutableStateOf(mailBody.ifBlank { rawClue }) }
    var bodyOrigin by remember {
        mutableStateOf(
            when {
                mailBody.isBlank() -> "通知摘要"
                else -> "通知展开正文"
            }
        )
    }
    var usedImap by remember { mutableStateOf(false) }
    var items by remember { mutableStateOf<List<TaskItem>>(emptyList()) }
    var checkedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var aiBusy by remember { mutableStateOf(false) }
    var aiUsed by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf("正在本机解析…") }
    var expandRaw by remember { mutableStateOf(false) }
    var imapAutoTried by remember { mutableStateOf(false) }

    val vagueTitle = isMail && EmailClueHelper.isVagueTitle(mailTitle)

    fun recomputeLocal(body: String, origin: String) {
        val local = if (isMail) {
            EmailClueHelper.localSmartBreakdown(mailTitle, body, LocalDate.now())
        } else {
            val fromMulti = ScheduleClue.extractCandidates(listOf(sourceLabel.ifBlank { "通知" } to body), existingTasks)
            if (fromMulti.isNotEmpty()) fromMulti.map { it.task }
            else listOfNotNull(ScheduleClue.parseBest(body.ifBlank { rawClue }, LocalDate.now()))
        }
        items = local.map { com.zhaoxi.app.data.ProcessSchedule.normalizeItem(it) }
        checkedIds = local.map { it.id }.toSet()
        aiUsed = false
        statusText = if (origin.isNotBlank()) "已用本地免费智能拆解（正文来源：$origin）" else "已用本地免费智能拆解"
    }

    suspend fun runAiBreakdown(currentBody: String, titleOverride: String? = null) {
        if (aiBusy) return
        val ownReady = AiQuotaClient.hasOwnApi(ctx)
        if (!CloudAuth.hasSession(ctx) && !ownReady) {
            statusText = "本地免费拆解已生成（登录朝夕账号或配置自有 AI API 后可用 AI 智能拆解）"
            return
        }
        aiBusy = true
        statusText = "AI 智能拆解中…"
        val tTitle = titleOverride ?: mailTitle.ifBlank { rawClue.take(120) }
        val tBody = if (isMail) currentBody else ""
        val res = if (isMail) AiQuotaClient.aiClueParse(ctx, tTitle, tBody, todayIso)
            else AiQuotaClient.aiClueParse(ctx, titleOverride ?: "通知行程线索", currentBody.ifBlank { rawClue }, todayIso)
        res.onSuccess { (list, quota) ->
            items = list.map { com.zhaoxi.app.data.ProcessSchedule.normalizeItem(it.copy(id = com.zhaoxi.app.data.TaskStore.newId("c"))) }
            checkedIds = items.map { it.id }.toSet()
            aiUsed = true
            statusText = if (quota.usedOwnApi) "已用你配置的自有 AI（${quota.ownApiModel}）生成 ${list.size} 条安排 · 本次消耗你自己的 API 额度，未用免费次数" else "已用 AI 智能拆解生成 ${list.size} 条安排（今日免费剩余 ${quota.parseFreeLeft} 次，加油余额 ${quota.parseExtraLeft}）"
        }.onFailure { e ->
            // 失败不清空已有结果，透明提示原因
            statusText = (e.message ?: "AI 暂不可用") + " · 当前展示本地免费拆解"
        }
        aiBusy = false
    }

    LaunchedEffect(Unit) {
        val firstBody = mailBody.ifBlank { rawClue }
        recomputeLocal(firstBody, if (mailBody.isBlank()) "通知摘要" else "通知展开正文")

        // 标题空泛或正文没有时间细节：若已配置 IMAP 授权码，尝试本机直连邮箱拉取匹配正文补全细节
        var enrichedBody = firstBody
        if (isMail && (vagueTitle || !EmailClueHelper.hasTimeOrDateHint(firstBody)) && !imapAutoTried) {
            imapAutoTried = true
            val cfg = MailImapReader.loadConfig(ctx)
            if (cfg != null && cfg.enabled) {
                bodyOrigin = "通知正文 · 正在读取邮箱原件正文…"
                val fetched = withContext(Dispatchers.IO) {
                    MailImapReader.fetchMatchingBody(cfg, listOf(mailTitle, rawClue.lineSequence().firstOrNull().orEmpty()), senderHint)
                }
                if (!fetched.isNullOrBlank() && fetched.length > firstBody.length * 0.6) {
                    enrichedBody = fetched
                    bodyUsed = fetched
                    usedImap = true
                    bodyOrigin = "已通过 IMAP 读取信件正文"
                    recomputeLocal(enrichedBody, "IMAP 信件正文")
                } else {
                    bodyOrigin = if (mailBody.isBlank()) "通知摘要（未匹配到 IMAP 原件）" else "通知展开正文"
                }
            }
        }

        // 已登录时自动跑一次云端 AI 智能拆解（失败自动回退已有本地结果，绝不打断）
        if (CloudAuth.hasSession(ctx) || AiQuotaClient.hasOwnApi(ctx)) {
            runAiBreakdown(enrichedBody, if (isMail) mailTitle else rawClue.take(100))
        } else {
            statusText = bodyOrigin + " · 未登录云端时本地拆解始终免费"
        }
    }

    AnimatedAppDialog(onDismissRequest = onClose) {
        val shape = RoundedCornerShape(26.dp)
        Column(
            Modifier.fillMaxWidth().heightIn(max = 730.dp).clip(shape).background(CardWhite)
                .border(1.dp, Line, shape).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("📬 发现行程线索", fontFamily = Sans, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
                if (sourceLabel.isNotBlank()) {
                    Box(Modifier.clip(RoundedCornerShape(50)).background(TealSoft).padding(horizontal = 8.dp, vertical = 4.dp)) {
                        Text(sourceLabel.take(10), fontFamily = Sans, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.TealStrong)
                    }
                }
                Spacer(Modifier.width(6.dp))
                Text("✕", fontFamily = Sans, fontSize = 14.sp, color = InkFaint, modifier = Modifier.clickable(onClick = onClose).padding(4.dp))
            }

            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                // 原始标题与正文折叠预览
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(PaperDeep)
                        .clickable { expandRaw = !expandRaw }.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(if (isMail) "邮件标题与正文（点我看全文）" else "原始消息（点我看全文）", fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = InkSoft, modifier = Modifier.weight(1f))
                        Text(if (expandRaw) "收起" else "展开", fontFamily = Sans, fontSize = 10.sp, color = Teal)
                    }
                    if (isMail && mailTitle.isNotBlank()) {
                        Text("标题：$mailTitle", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Ink, maxLines = if (expandRaw) 4 else 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(
                        bodyUsed.ifBlank { rawClue }.replace(Regex("\\s+"), " "),
                        fontFamily = Sans, fontSize = 11.sp, lineHeight = 16.sp, color = InkSoft,
                        maxLines = if (expandRaw) 14 else 2, overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        bodyOrigin + (if (vagueTitle) " · 原标题较笼统，已重点从正文找细节" else ""),
                        fontFamily = Sans, fontSize = 9.5.sp, color = if (usedImap) Teal else InkFaint
                    )
                }

                if (vagueTitle) {
                    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(TealSoft).padding(horizontal = 10.dp, vertical = 6.dp)) {
                        Text("原标题「${mailTitle.ifBlank { "无" }}」看不出具体安排，已按正文内容拆解事项与标题。", fontFamily = Sans, fontSize = 10.5.sp, color = com.zhaoxi.app.ui.theme.TealStrong)
                    }
                }

                // 智能拆解结果卡（与智能拆解风格一致：标题 + 类型 + 日期/时间/地点）
                Text("智能拆解结果（勾选要加入的事项）", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink)
                if (items.isEmpty()) {
                    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Paper).padding(12.dp)) {
                        Text("暂未拆出明确事项，可点下方「AI 智能拆解」再试一次，或点「去配置正文读取」补充邮件正文。", fontFamily = Sans, fontSize = 11.sp, color = InkSoft)
                    }
                }
                items.forEach { t ->
                    val on = t.id in checkedIds
                    val dup = existingTasks.any { !it.done && it.title == t.title && it.date == t.date }
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                            .background(if (on) TealSoft.copy(alpha = 0.55f) else Paper)
                            .border(1.dp, if (on) Teal.copy(alpha = 0.4f) else Line, RoundedCornerShape(14.dp))
                            .clickable {
                                checkedIds = if (on) checkedIds - t.id else checkedIds + t.id
                            }.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = on, onCheckedChange = { checkedIds = if (on) checkedIds - t.id else checkedIds + t.id },
                            colors = CheckboxDefaults.colors(checkedColor = Teal),
                            modifier = Modifier.size(34.dp)
                        )
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(t.title.take(22), fontFamily = Sans, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Spacer(Modifier.width(6.dp))
                                Box(Modifier.clip(RoundedCornerShape(50)).background(CardWhite).padding(horizontal = 7.dp, vertical = 2.dp)) {
                                    Text(if (t.isProcessItem) "进程" else t.type.label, fontFamily = Sans, fontSize = 9.sp, color = Teal, fontWeight = FontWeight.Bold)
                                }
                            }
                            val timePart = if (t.isProcessItem) {
                                (com.zhaoxi.app.data.ProcessSchedule.timeRangeLabelOrNull(t) ?: "${t.time ?: "时间待定"}") + " · 到点自动结束"
                            } else {
                                t.time ?: "时间待定"
                            }
                            Text(
                                "${t.date.ifBlank { todayIso }} $timePart" + (if (t.place.isNotBlank()) " · ${t.place}" else "") + (if (dup) " · 日程已有同名" else ""),
                                fontFamily = Sans, fontSize = 11.sp,
                                color = if (t.time == null && !dup) Amber else InkSoft
                            )
                        }
                    }
                }

                // AI 状态与操作行
                Text(statusText, fontFamily = Sans, fontSize = 10.sp, lineHeight = 14.sp, color = if (aiUsed) Teal else InkSoft)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        Modifier.weight(1f).heightIn(min = 46.dp).clip(RoundedCornerShape(10.dp))
                            .background(if (aiBusy) PaperDeep else InkSolid)
                            .clickable(enabled = !aiBusy) { scope.launch { runAiBreakdown(bodyUsed) } }
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        val ownNow = remember { AiQuotaClient.hasOwnApi(ctx) }
                        Text(if (aiBusy) "AI 拆解中…" else if (ownNow) "✨ AI 拆解（自有 API 不扣次数）" else if (!CloudAuth.hasSession(ctx)) "✨ AI 拆解（体验账号需登录解锁）" else "✨ AI 智能拆解（每日免费 2 次）", fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 14.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center, fontWeight = FontWeight.Bold, color = if (aiBusy) InkSoft else Lime)
                    }
                    if (isMail) {
                        Box(
                            Modifier.heightIn(min = 46.dp).clip(RoundedCornerShape(10.dp)).background(PaperDeep)
                                .clickable { onOpenImapSettings() }.padding(horizontal = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(if (usedImap) "IMAP 已连" else "配置信件正文读取", fontFamily = Sans, fontSize = 10.sp, color = Teal)
                        }
                    }
                }
            }

            val selectedCount = items.count { it.id in checkedIds }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 4.dp)) {
                Box(
                    Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(14.dp)).background(PaperDeep).clickable(onClick = onClose),
                    contentAlignment = Alignment.Center
                ) {
                    Text("暂不加入", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = InkSoft)
                }
                Box(
                    Modifier.weight(1.2f).height(44.dp).clip(RoundedCornerShape(14.dp))
                        .background(if (selectedCount > 0) InkSolid else PaperDeep)
                        .clickable(enabled = selectedCount > 0) {
                            val chosen = items.filter { it.id in checkedIds }.map { t ->
                                com.zhaoxi.app.data.ProcessSchedule.normalizeItem(
                                    t.copy(
                                        date = t.date.ifBlank { todayIso },
                                        source = if (aiUsed || t.source == "clue_ai") "clue_ai" else "clue_local",
                                        id = com.zhaoxi.app.data.TaskStore.newId("c")
                                    )
                                )
                            }
                            val dedup = chosen.filterNot { c -> existingTasks.any { !it.done && it.title == c.title && it.date == c.date } }
                            onAddTasks(if (dedup.isNotEmpty()) dedup else chosen.take(1))
                            onClose()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text("加入行程（$selectedCount）", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (selectedCount > 0) Lime else InkSoft)
                }
            }
        }
    }
}
