package com.zhaoxi.app.ui.screens

import android.Manifest
import android.content.Intent
import android.provider.Settings
import android.provider.Telephony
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhaoxi.app.clue.ScheduleClue
import com.zhaoxi.app.state.ZhaoxiState
import com.zhaoxi.app.ui.components.AnimatedAppDialog
import com.zhaoxi.app.ui.theme.AmberSoft
import com.zhaoxi.app.ui.theme.CardWhite
import com.zhaoxi.app.ui.theme.Ink
import com.zhaoxi.app.ui.theme.InkFaint
import com.zhaoxi.app.ui.theme.InkSoft
import com.zhaoxi.app.ui.theme.InkSolid
import com.zhaoxi.app.ui.theme.Line
import com.zhaoxi.app.ui.theme.Lime
import com.zhaoxi.app.ui.theme.Paper
import com.zhaoxi.app.ui.theme.PaperDeep
import com.zhaoxi.app.ui.theme.Sans
import com.zhaoxi.app.ui.theme.Teal
import com.zhaoxi.app.ui.theme.TealSoft
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 短信 / 通知行程线索导入窗口：
 *  - 必须用户主动授权（短信权限 / 系统通知使用权），全程在本机匹配解析，不上传任何短信或通知内容；
 *  - 只把「像行程」的条目列出来让用户勾选，点「载入所选」才写进日程（默认不自动写入、不与现有未完成任务重复）。
 */
@Composable
fun ClueImportDialog(state: ZhaoxiState, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val cluePrefs = remember { ctx.getSharedPreferences("zhaoxi_clue_prefs", android.content.Context.MODE_PRIVATE) }

    var candidates by remember { mutableStateOf<List<ScheduleClue.ClueCandidate>>(emptyList()) }
    var checkedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var scanned by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf("") }

    var notifEnabled by remember { mutableStateOf(cluePrefs.getBoolean("notif_clue_enabled", false)) }
    var imapOpen by remember { mutableStateOf(false) }
    var expEnabled by remember { mutableStateOf(cluePrefs.getBoolean("expense_clue_enabled", true)) }

    fun sendSimExpense(pkg: String, title: String, body: String, bankSimDate: java.time.LocalDate? = null) {
        val draft = if (bankSimDate != null || com.zhaoxi.app.clue.BankNoticeParser.isBankSource(pkg, title, body)) {
            val bd = com.zhaoxi.app.clue.BankNoticeParser.parse(pkg, title, body, "", bankSimDate ?: java.time.LocalDate.now())
            if (bd != null) com.zhaoxi.app.clue.BankNoticeParser.toExpenseDraft(bd) else null
        } else {
            com.zhaoxi.app.clue.ExpenseClueParser.parse(pkg, title, body)
        } ?: return
        onClose()
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            val i = android.content.Intent(com.zhaoxi.app.clue.ZhaoxiNotificationListener.ACTION_EXPENSE_LIVE).apply {
                setPackage(ctx.packageName)
                putExtra(com.zhaoxi.app.clue.ZhaoxiNotificationListener.EXTRA_EXP_AMOUNT, draft.amount)
                putExtra(com.zhaoxi.app.clue.ZhaoxiNotificationListener.EXTRA_EXP_MERCHANT, draft.merchant)
                putExtra(com.zhaoxi.app.clue.ZhaoxiNotificationListener.EXTRA_EXP_CATEGORY, draft.category)
                putExtra(com.zhaoxi.app.clue.ZhaoxiNotificationListener.EXTRA_EXP_SOURCE, draft.sourceLabel)
                putExtra(com.zhaoxi.app.clue.ZhaoxiNotificationListener.EXTRA_EXP_SIM, true)
                putExtra(com.zhaoxi.app.clue.ZhaoxiNotificationListener.EXTRA_EXP_DIRECTION, draft.direction)
                putExtra(com.zhaoxi.app.clue.ZhaoxiNotificationListener.EXTRA_EXP_WEEKEND, draft.isWeekendPayout)
                putExtra(com.zhaoxi.app.clue.ZhaoxiNotificationListener.EXTRA_EXP_MONTHLY, draft.isMonthlyPattern)
                putExtra(com.zhaoxi.app.clue.ZhaoxiNotificationListener.EXTRA_EXP_MONTHLY_DAY, draft.monthlyDay ?: -1)
                putExtra(com.zhaoxi.app.clue.ZhaoxiNotificationListener.EXTRA_EXP_BANK, draft.bankName)
            }
            ctx.sendBroadcast(i)
        }, 280L)
    }
    var pasteTitle by remember { mutableStateOf("") }
    var pasteBody by remember { mutableStateOf("") }
    var aiBusy by remember { mutableStateOf(false) }

    fun isNotifListenerGranted(): Boolean = runCatching {
        val flat = Settings.Secure.getString(ctx.contentResolver, "enabled_notification_listeners").orEmpty()
        flat.contains(ctx.packageName)
    }.getOrDefault(false)

    var notifGranted by remember { mutableStateOf(isNotifListenerGranted()) }
    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) notifGranted = isNotifListenerGranted()
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    fun runSmsScan() {
        busy = true
        scope.launch {
            val items = withContext(Dispatchers.IO) {
                val list = ArrayList<Pair<String, String>>()
                runCatching {
                    val cutoff = System.currentTimeMillis() - 7L * 24 * 3600 * 1000
                    ctx.contentResolver.query(
                        Telephony.Sms.Inbox.CONTENT_URI,
                        arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE),
                        "${Telephony.Sms.DATE} >= ?",
                        arrayOf(cutoff.toString()),
                        "${Telephony.Sms.DATE} DESC"
                    )?.use { c ->
                        val iBody = c.getColumnIndex(Telephony.Sms.BODY)
                        var n = 0
                        while (c.moveToNext() && n < 300) {
                            if (iBody >= 0) {
                                val body = c.getString(iBody).orEmpty()
                                if (body.isNotBlank()) { list.add("短信" to body); n++ }
                            }
                        }
                    }
                }
                list
            }
            val found = withContext(Dispatchers.Default) {
                ScheduleClue.extractCandidates(items, state.data.tasks)
            }
            candidates = found
            checkedIds = found.map { it.task.id }.toSet()
            scanned = true
            busy = false
            msg = if (found.isEmpty()) "最近 7 天短信里没有发现像行程的安排（验证码/广告/新闻资讯已自动过滤）" else "找到 ${found.size} 条像行程的短信，勾选确认后再载入"
        }
    }

    val smsPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) runSmsScan() else msg = "未授予短信读取权限，无法扫描短信（不影响其它功能）"
    }

    AnimatedAppDialog(onDismissRequest = onClose) {
        val shape = RoundedCornerShape(26.dp)
        Column(
            Modifier.fillMaxWidth().heightIn(max = 720.dp).clip(shape).background(CardWhite)
                .border(1.dp, Line, shape).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(11.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("短信 / 通知行程线索", fontFamily = Sans, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
                Text("关闭", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Teal, modifier = Modifier.clickable(onClick = onClose).padding(6.dp))
            }
            Text("所有识别与筛选都在你手机本机完成，不上传短信或通知内容；只有你点「载入」后才会写进日程。", fontFamily = Sans, fontSize = 11.sp, lineHeight = 16.sp, color = InkSoft)

            Column(
                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // v2.17.0 邮件线索：标题智能拆解 / 标题空泛时读取正文（支持可选 IMAP 本机直连原件正文）
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(TealSoft.copy(alpha = 0.5f))
                        .border(1.dp, Teal.copy(alpha = 0.3f), RoundedCornerShape(18.dp)).padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("✉️ 邮件线索智能拆解（读标题，标题空泛读正文）", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink)
                    Text("邮件 App 弹通知时会自动读取标题与展开正文：标题具体就直接拆标题，像「出来玩」这种标题会自动从信件正文找时间、地点与事项。广告和验证码一律过滤，其他 App 规则不变。", fontFamily = Sans, fontSize = 10.sp, lineHeight = 15.sp, color = InkSoft)
                    Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(10.dp)).background(CardWhite).clickable { imapOpen = true }.padding(horizontal = 10.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
                        Text("📩 配置 IMAP 自动读取邮件原件正文（本机直连、授权码不上云）", fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, textAlign = TextAlign.Center, fontWeight = FontWeight.Bold, color = Teal)
                    }
                    androidx.compose.material3.OutlinedTextField(
                        value = pasteTitle, onValueChange = { pasteTitle = it.take(120) }, singleLine = true,
                        placeholder = { Text("邮件标题（可留空或填「出来玩」这类模糊标题）", fontSize = 10.5.sp) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    androidx.compose.material3.OutlinedTextField(
                        value = pasteBody, onValueChange = { pasteBody = it.take(6000) },
                        placeholder = { Text("邮件正文（粘贴信件细节，如：周六晚上七点海底捞新街口店聚餐）", fontSize = 10.5.sp) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 104.dp),
                        minLines = 3
                    )
                    Box(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(CardWhite).heightIn(min = 48.dp).clickable(enabled = !aiBusy) {
                            val cm = ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                            val clipText = cm?.primaryClip?.let { clip -> if (clip.itemCount > 0) clip.getItemAt(0)?.coerceToText(ctx)?.toString().orEmpty() else "" }.orEmpty().trim()
                            when {
                                clipText.isEmpty() -> msg = "剪贴板是空的：请先在腾讯会议纪要页或邮件正文里点「复制」文字，再点本按钮"
                                clipText.startsWith("http") && clipText.length < 300 && !clipText.contains("\n") -> msg = "剪贴板里是链接（云纪要网页需要登录权限，不能直接当正文读）：请在纪要页面全选复制正文文字后再粘贴到这里"
                                else -> {
                                    if (pasteTitle.isBlank()) pasteTitle = "会议纪要/通知导入".take(40)
                                    pasteBody = clipText.take(6000)
                                    msg = "已从剪贴板填入 ${pasteBody.length} 字，可直接点下方「本地智能拆解」或「AI 智能拆解」"
                                }
                            }
                        }.padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Text("📋 读取剪贴板里的会议纪要 / 邀约正文（复制后在此一键拆行程）", fontFamily = Sans, fontSize = 10.sp, lineHeight = 15.sp, textAlign = TextAlign.Center, fontWeight = FontWeight.Bold, color = Teal)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.weight(1f).heightIn(min = 46.dp).clip(RoundedCornerShape(10.dp)).background(Paper).clickable(enabled = !aiBusy) {
                            val text = pasteBody.trim()
                            if (pasteTitle.isBlank() && text.isBlank()) { msg = "请先填写标题或正文"; return@clickable }
                            val input = com.zhaoxi.app.clue.EmailClueHelper.buildMailInput("manual.email", pasteTitle, "", "", pasteBody, emptyList())
                            if (ScheduleClue.isAdOrNoise(input.combined)) { msg = "这条内容含广告促销或验证码关键词，已按规则过滤"; return@clickable }
                            val local = com.zhaoxi.app.clue.EmailClueHelper.localSmartBreakdown(pasteTitle, text)
                            val cands = local.map { ScheduleClue.ClueCandidate("邮件手动输入", text.take(80), it.copy(source = "clue_local")) }
                            candidates = (cands + candidates).take(30)
                            checkedIds = (cands.map { it.task.id }.toSet() + checkedIds)
                            scanned = true
                            msg = if (cands.isEmpty()) "本地未拆出明确日期时间，可试下方「AI 智能拆解」" else if (com.zhaoxi.app.clue.EmailClueHelper.isVagueTitle(pasteTitle)) "标题较笼统，已根据正文拆出 ${cands.size} 条候选，请勾选确认" else "已从标题与正文本地免费拆出 ${cands.size} 条候选"
                        }, contentAlignment = Alignment.Center) {
                            Text("本地智能拆解（免费）", fontFamily = Sans, fontSize = 11.sp, textAlign = TextAlign.Center, fontWeight = FontWeight.Bold, color = Ink)
                        }
                        Box(Modifier.weight(1.2f).heightIn(min = 46.dp).clip(RoundedCornerShape(10.dp)).background(if (aiBusy) PaperDeep else InkSolid).clickable(enabled = !aiBusy) {
                            if (pasteTitle.isBlank() && pasteBody.isBlank()) { msg = "请先粘贴邮件标题或正文"; return@clickable }
                            if (ScheduleClue.isAdOrNoise(pasteTitle + " " + pasteBody)) { msg = "广告/验证码内容已被过滤，不送 AI"; return@clickable }
                            aiBusy = true; msg = "AI 正在拆解邮件线索…"
                            scope.launch {
                                val r = com.zhaoxi.app.ai.AiQuotaClient.aiClueParse(ctx, pasteTitle, pasteBody, java.time.LocalDate.now().toString())
                                r.onSuccess { (list, q) ->
                                    val cands = list.map { ScheduleClue.ClueCandidate("邮件 AI 智能拆解", pasteBody.take(80), it) }
                                    candidates = (cands + candidates).take(30)
                                    checkedIds = (cands.map { it.task.id }.toSet() + checkedIds)
                                    scanned = true
                                    msg = if (q.usedOwnApi) "✅ 已用你配置的自有 AI（${q.ownApiModel}）拆出 ${list.size} 条事项（本次消耗你的 API 额度，未用免费次数），勾选后点下方载入" else "✅ AI 拆出 ${list.size} 条事项（今日免费剩余 ${q.parseFreeLeft} 次），勾选后点下方载入"
                                }.onFailure { e ->
                                    msg = (e.message ?: "AI 暂不可用") + "（未扣次数，可改用本地免费拆解）"
                                }
                                aiBusy = false
                            }
                        }, contentAlignment = Alignment.Center) {
                            Text(if (aiBusy) "AI 拆解中…" else "✨ AI 智能拆解", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (aiBusy) InkSoft else Lime)
                        }
                    }
                }

                // 短信扫描
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Paper)
                        .border(1.dp, Line, RoundedCornerShape(18.dp)).padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("💬 扫描本机短信（近 7 天）", fontFamily = Sans, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                    Text("过滤验证码、广告和扣款账单，挑出含时间的会议、车票、航班、预约等消息让你确认。", fontFamily = Sans, fontSize = 10.sp, lineHeight = 15.sp, color = InkSoft)
                    Box(
                        Modifier.fillMaxWidth().height(42.dp).clip(RoundedCornerShape(12.dp)).background(if (busy) PaperDeep else InkSolid)
                            .clickable(enabled = !busy) {
                                val granted = androidx.core.content.ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_SMS) == android.content.pm.PackageManager.PERMISSION_GRANTED
                                if (granted) runSmsScan() else smsPermLauncher.launch(Manifest.permission.READ_SMS)
                            },
                        contentAlignment = Alignment.Center
                    ) { Text(if (busy) "正在本机扫描…" else "授权并扫描短信", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (busy) InkFaint else Lime) }

                    candidates.forEach { cand ->
                        val on = cand.task.id in checkedIds
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (on) TealSoft else CardWhite)
                                .clickable { checkedIds = if (on) checkedIds - cand.task.id else checkedIds + cand.task.id }.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(if (on) "☑" else "☐", fontSize = 16.sp, color = Teal)
                            Spacer(Modifier.padding(4.dp))
                            Column(Modifier.weight(1f)) {
                                Text(cand.task.title, fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                                Text("${cand.task.date} ${cand.task.time ?: "全天"} · ${cand.rawSummary.take(30)}", fontFamily = Sans, fontSize = 10.sp, color = InkSoft, maxLines = 1)
                            }
                        }
                    }
                    if (candidates.isNotEmpty()) {
                        Box(
                            Modifier.fillMaxWidth().height(42.dp).clip(RoundedCornerShape(12.dp)).background(Teal)
                                .clickable {
                                    val toAdd = candidates.filter { it.task.id in checkedIds }.map { com.zhaoxi.app.data.ProcessSchedule.normalizeItem(it.task) }
                                    if (toAdd.isNotEmpty()) {
                                        state.addTasks(toAdd)
                                        candidates = emptyList()
                                        msg = "已把 ${toAdd.size} 条载入日程，今日与日历已同步"
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) { Text("载入所选 ${checkedIds.size} 条到日程", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = androidx.compose.ui.graphics.Color(0xFF06231D)) }
                    }
                }

                // 通知弹窗监听
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Paper)
                        .border(1.dp, Line, RoundedCornerShape(18.dp)).padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("🔔 通知栏消息线索", fontFamily = Sans, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
                        Box(
                            Modifier.clip(RoundedCornerShape(50)).background(if (notifEnabled && notifGranted) InkSolid else PaperDeep)
                                .clickable {
                                    if (!isNotifListenerGranted()) {
                                        notifEnabled = true
                                        cluePrefs.edit().putBoolean("notif_clue_enabled", true).apply()
                                        runCatching { ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
                                        msg = "请在系统「通知使用权」页面里找到「朝夕」并打开开关，回来后即可生效"
                                    } else {
                                        notifEnabled = !notifEnabled
                                        cluePrefs.edit().putBoolean("notif_clue_enabled", notifEnabled).apply()
                                        msg = if (notifEnabled) "通知线索监听已开启（本机处理）" else "通知线索监听已关闭"
                                    }
                                }.padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                if (!notifGranted) "去授权" else if (notifEnabled) "已开启" else "已关闭",
                                fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                                color = if (notifEnabled && notifGranted) Lime else InkSoft
                            )
                        }
                    }
                    Text("行程线索：识别邮件、12306、航司、酒店与会议等真实安排，广告与新闻资讯推送已自动拦截；确认后才写入日程。消费线索：微信/支付宝的消费支付通知识别金额后弹窗让你确认记入记账（收款、退款、红包与营销自动排除）。模拟演示全部使用虚构脱敏数据，不含你的真实姓名、手机号、学校或常住城市。", fontFamily = Sans, fontSize = 10.sp, lineHeight = 15.sp, color = InkSoft)
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            Modifier.fillMaxWidth().heightIn(min = 46.dp).clip(RoundedCornerShape(10.dp)).background(TealSoft).clickable {
                                // 纯虚构脱敏 + 动态明天日期（不写真实城市或姓名等个人信息）；先关闭本列表弹窗再弹朝夕自家真实确认窗，避免被盖住
                                val tmr = java.time.LocalDate.now().plusDays(1).toString()
                                val demo = "【12306】您预订的 $tmr G123次列车已出票成功，14:30 从星港南站发车至云州东站，请提前到站检票。"
                                onClose()
                                android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                                    val it = android.content.Intent(com.zhaoxi.app.clue.ZhaoxiNotificationListener.ACTION_CLUE_LIVE).apply {
                                        setPackage(ctx.packageName)
                                        putExtra(com.zhaoxi.app.clue.ZhaoxiNotificationListener.EXTRA_CLUE_TEXT, demo)
                                        putExtra(com.zhaoxi.app.clue.ZhaoxiNotificationListener.EXTRA_CLUE_SOURCE_LABEL, "通知 · 12306 模拟演示")
                                    }
                                    ctx.sendBroadcast(it)
                                }, 280L)
                            }.padding(horizontal = 8.dp),
                            contentAlignment = Alignment.Center
                        ) { Text("模拟高铁票弹窗（虚构脱敏 · 朝夕真实确认窗）", fontFamily = Sans, fontSize = 10.5.sp, textAlign = TextAlign.Center, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.TealStrong) }
                    }
                    Box(
                        Modifier.fillMaxWidth().heightIn(min = 46.dp).clip(RoundedCornerShape(10.dp)).background(TealSoft).clickable {
                            val key = "em_vague_" + System.currentTimeMillis()
                            com.zhaoxi.app.clue.ClueHandoff.put(
                                ctx, key, "出来玩", "小林你好！这周六（1月2日）晚上19:00我们在新街口海底捞聚餐，吃完去万达影城看20:40那场的《星河漫游》，座位2号厅5排8座，别迟到哈～",
                                "小林 <lin@example.com>", "邮件 · QQ邮箱"
                            )
                            onClose()
                            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                                val it = android.content.Intent(com.zhaoxi.app.clue.ZhaoxiNotificationListener.ACTION_CLUE_LIVE).apply {
                                    setPackage(ctx.packageName)
                                    putExtra(com.zhaoxi.app.clue.ZhaoxiNotificationListener.EXTRA_CLUE_TEXT, "出来玩\n小林你好！这周六晚上19:00我们在新街口海底捞聚餐…")
                                    putExtra(com.zhaoxi.app.clue.ZhaoxiNotificationListener.EXTRA_CLUE_SOURCE_LABEL, "邮件 · QQ邮箱（模拟）")
                                    putExtra(com.zhaoxi.app.clue.ZhaoxiNotificationListener.EXTRA_CLUE_ID, key)
                                }
                                ctx.sendBroadcast(it)
                            }, 280L)
                        }, contentAlignment = Alignment.Center
                    ) { Text("🧪 模拟标题「出来玩」邮件测试弹窗", fontFamily = Sans, fontSize = 10.5.sp, textAlign = TextAlign.Center, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.TealStrong) }
                    Spacer(Modifier.height(2.dp))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("💰 微信/支付宝消费弹窗确认后写入记账（收款退款广告不算）", fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, fontWeight = FontWeight.SemiBold, color = Ink, modifier = Modifier.weight(1f))
                        Box(
                            Modifier.clip(RoundedCornerShape(50)).background(if (expEnabled) InkSolid else PaperDeep)
                                .clickable { expEnabled = !expEnabled; cluePrefs.edit().putBoolean("expense_clue_enabled", expEnabled).apply() }.padding(horizontal = 10.dp, vertical = 6.dp)
                        ) { Text(if (expEnabled) "已开启" else "已关闭", fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (expEnabled) Lime else InkSoft) }
                    }
                    Box(
                        Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(RoundedCornerShape(10.dp)).background(PaperDeep).clickable {
                            sendSimExpense("com.tencent.mm", "微信支付凭证", "收款方：示例咖啡书屋\n支付金额：¥23.50\n（虚构脱敏演示数据）")
                        }.padding(horizontal = 8.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) { Text("模拟微信消费 ¥23.50 确认入账弹窗", fontFamily = Sans, fontSize = 10.5.sp, textAlign = TextAlign.Center, fontWeight = FontWeight.Bold, color = Ink) }
                    Box(
                        Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(RoundedCornerShape(10.dp)).background(PaperDeep).clickable {
                            sendSimExpense("com.eg.android.AlipayGphone", "支付宝支出通知", "支出 ¥46.00\n商户：虚构演示地铁乘车码\n支付成功（虚构脱敏演示数据）")
                        }.padding(horizontal = 8.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) { Text("模拟支付宝消费 ¥46.00 确认入账弹窗", fontFamily = Sans, fontSize = 10.5.sp, textAlign = TextAlign.Center, fontWeight = FontWeight.Bold, color = Ink) }
                    Text("银行弹窗记账模拟（纯虚构脱敏数据 · 需开启上方「消费与银行动账线索」开关）", fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Teal)
                    Box(
                        Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(RoundedCornerShape(10.dp)).background(PaperDeep).clickable {
                            sendSimExpense("com.icbc", "工商银行 入账通知", "您尾号9876账户于本周六代发工资入账人民币8,650.00元，账户余额23,410.00元。（虚构演示）", java.time.LocalDate.of(2027, 1, 2))
                        }.padding(horizontal = 8.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) { Text("模拟银行周末打款 ¥8,650 入账确认弹窗", fontFamily = Sans, fontSize = 10.5.sp, textAlign = TextAlign.Center, fontWeight = FontWeight.Bold, color = Ink) }
                    Box(
                        Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(RoundedCornerShape(10.dp)).background(PaperDeep).clickable {
                            sendSimExpense("cmb.pb", "招商银行 代发工资", "您有一笔代发工资收入 ¥12,800.00 已到账，摘要：月薪代发（每月10日）。（虚构演示）")
                        }.padding(horizontal = 8.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) { Text("模拟每月工资打款 ¥12,800 入账弹窗", fontFamily = Sans, fontSize = 10.5.sp, textAlign = TextAlign.Center, fontWeight = FontWeight.Bold, color = Ink) }
                    Box(
                        Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(RoundedCornerShape(10.dp)).background(PaperDeep).clickable {
                            sendSimExpense("com.chinamworld.main", "建设银行 消费支出", "您尾号4321龙卡支出人民币86.40元，商户：虚构云港超市，交易金额86.40元。（虚构演示）")
                        }.padding(horizontal = 8.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) { Text("模拟银行快捷扣款 ¥86.40 支出弹窗", fontFamily = Sans, fontSize = 10.5.sp, textAlign = TextAlign.Center, fontWeight = FontWeight.Bold, color = Ink) }
                    Text(
                        if (notifGranted) "通知使用权：已授权" else "通知使用权：未授权（点右上角「去授权」跳系统开关）",
                        fontFamily = Sans, fontSize = 10.sp, color = if (notifGranted) Teal else InkFaint,
                        modifier = Modifier.clickable { notifGranted = isNotifListenerGranted() }.padding(vertical = 2.dp)
                    )
                }

                if (msg.isNotBlank()) {
                    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(AmberSoft).padding(10.dp)) {
                        Text(msg, fontFamily = Sans, fontSize = 11.sp, lineHeight = 16.sp, color = Ink)
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
        }
    }
    if (imapOpen) ImapSettingsDialog(onClose = { imapOpen = false })
}
