package com.zhaoxi.app.ui.screens
import com.zhaoxi.app.ui.theme.CoralSoft
import com.zhaoxi.app.ui.theme.TealSoft

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Label
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import com.zhaoxi.app.ui.components.Text
import com.zhaoxi.app.ui.components.blockTouches
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhaoxi.app.data.TaskItem
import com.zhaoxi.app.parser.SmartParser
import com.zhaoxi.app.ui.components.CircleIconButton
import com.zhaoxi.app.ui.components.PillTag
import com.zhaoxi.app.ui.components.TaskDetailSheet
import com.zhaoxi.app.ui.components.TaskEditContent
import com.zhaoxi.app.ui.components.TraceText
import com.zhaoxi.app.ui.components.TypeBadge
import com.zhaoxi.app.ui.theme.Amber
import com.zhaoxi.app.ui.theme.OnLime
import com.zhaoxi.app.ui.theme.AmberSoft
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
import com.zhaoxi.app.ui.theme.Pine
import com.zhaoxi.app.ui.theme.Sans
import com.zhaoxi.app.ui.theme.Teal
import com.zhaoxi.app.ui.theme.Violet
import com.zhaoxi.app.ui.theme.VioletSoft
import com.zhaoxi.app.ui.theme.color
import com.zhaoxi.app.ui.theme.longLabel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import com.zhaoxi.app.ui.theme.InkSolid

private data class SampleLine(val label: String, val text: String)

private val samples = listOf(
    SampleLine("填入示例", "我需要在明天之前完成高数作业；这周六要开一个会议；周天要把这个任务告知某某人。"),
    SampleLine("示例·时段进程", "明天下午14:00到16:00在图书馆开项目评审会，后天上午10点前交实验报告。"),
    SampleLine("示例·多任务拆解", "周五晚上7点和同学聚餐，周日晚上整理这周错题并背30个英语单词。"),
    SampleLine("示例·考试与出行", "下周三上午考线性代数，下周一早上坐高铁去南京，提前一天收拾行李。")
)

@Composable
fun CaptureScreen(
    initialText: String = "",
    aiConfig: com.zhaoxi.app.ai.AiConfig,
    onOpenAiConfig: () -> Unit,
    onClose: () -> Unit,
    onCommit: (List<TaskItem>, List<String>, Set<String>) -> Unit,
    onMockCommit: (List<TaskItem>) -> Unit = {},
    onClearMock: () -> Unit = {},
    existingTasks: List<TaskItem> = emptyList(),
    onOpenCloudLogin: () -> Unit = {},
    onOpenCourses: () -> Unit = {}
) {
    var text by remember { mutableStateOf(initialText.take(240)) }
    var pendingConflictCommit by remember { mutableStateOf<List<TaskItem>?>(null) }
    var clipTick by remember { mutableIntStateOf(0) }
    var clipDismissed by remember { mutableStateOf(false) }
    val capCtx = androidx.compose.ui.platform.LocalContext.current
    var agnesCfg by remember { mutableStateOf(com.zhaoxi.app.ai.AgnesPolisher.config(capCtx)) }
    var agnesKeyDialogOpen by remember { mutableStateOf(false) }
    var agnesStatus by remember { mutableStateOf("") }
    var agnesRunning by remember { mutableStateOf(false) }
    var aiQuota by remember { mutableStateOf<com.zhaoxi.app.ai.AiQuotaClient.AiQuota?>(null) }
    var quotaCenterOpen by remember { mutableStateOf(false) }
    var cloudAiBusy by remember { mutableStateOf(false) }
    var mockMode by remember { mutableStateOf(false) }
    var mockTip by remember { mutableStateOf<String?>(null) }
    var lastMockCommitMs by remember { androidx.compose.runtime.mutableLongStateOf(0L) }
    val mockScope = androidx.compose.runtime.rememberCoroutineScope()
    val mockCount = existingTasks.count { com.zhaoxi.app.data.MockTaskLogic.isMock(it) }
    LaunchedEffect(Unit) { aiQuota = com.zhaoxi.app.ai.AiQuotaClient.status(capCtx) }
    val capLifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(capLifecycleOwner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, ev ->
            if (ev == androidx.lifecycle.Lifecycle.Event.ON_RESUME) clipTick++
        }
        capLifecycleOwner.lifecycle.addObserver(obs)
        onDispose { capLifecycleOwner.lifecycle.removeObserver(obs) }
    }
    var meetingOcrOpen by remember { mutableStateOf(false) }
    var phase by remember { mutableIntStateOf(0) } // 0 输入中 · 1 拆解中 · 2 已拆解
    var activeGate by remember { mutableIntStateOf(0) }
    val results = remember { mutableStateListOf<TaskItem>() }
    var editing by remember { mutableStateOf<TaskItem?>(null) }
    var inputFocused by remember { mutableStateOf(false) }
    var aiRunning by remember { mutableStateOf(false) }
    var aiMsg by remember { mutableStateOf<String?>(null) }
    var resultsTopPx by remember { mutableFloatStateOf(0f) }
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val scrollState = rememberScrollState()
    val today = remember { LocalDate.now() }
    // 手机 AI 助手连续分享（ACTION_SEND / PROCESS_TEXT）时，initialText 更新要同步进输入框
    LaunchedEffect(initialText) {
        if (initialText.isNotBlank() && initialText.take(240) != text && phase != 1) {
            text = initialText.take(240)
            phase = 0
            activeGate = 0
            results.clear()
        }
    }

    // 拆解完成后自动把结果区滚到视口顶部，避免用户以为没有结果
    LaunchedEffect(phase) {
        if (phase == 2) {
            delay(560)
            val top = (resultsTopPx - 14f).coerceAtLeast(0f).toInt()
            scrollState.animateScrollTo(top.coerceAtMost(scrollState.maxValue))
        }
    }

    fun resetForNewText(value: String) {
        text = value.take(240)
        if (phase != 0) {
            phase = 0
            activeGate = 0
            results.clear()
        }
    }

    fun runAgnesPolishNow() {
        if (agnesRunning || results.isEmpty()) return
        val key = agnesCfg.key
        if (key.isBlank()) { agnesKeyDialogOpen = true; return }
        agnesRunning = true
        agnesStatus = "Agnes 免费模型（${agnesCfg.model}）正在检查并润色标题…"
        scope.launch {
            val r = com.zhaoxi.app.ai.AgnesPolisher.polishTitles(results.map { it.title }, key, agnesCfg.baseUrl, agnesCfg.model)
            agnesRunning = false
            r.onSuccess { map ->
                if (map.isNotEmpty()) {
                    map.forEach { (idx, nt) ->
                        if (idx in results.indices) results[idx] = results[idx].copy(title = nt)
                    }
                    agnesStatus = "✓ Agnes 免费 AI 已润色 ${map.size} 个标题"
                } else agnesStatus = "Agnes 返回为空，已保留本地精简标题"
            }.onFailure { e -> agnesStatus = (e.message ?: "Agnes 暂不可用") + "（已保留本地精简标题）" }
        }
    }

    fun runCloudAiParse() {
        if (cloudAiBusy || text.isBlank()) return
        cloudAiBusy = true
        aiMsg = null
        scope.launch {
            val r = com.zhaoxi.app.ai.AiQuotaClient.aiParse(capCtx, text, today.toString(), results.toList())
            r.onSuccess { (list, q) ->
                aiQuota = q
                results.clear()
                results.addAll(list)
                phase = 2
                activeGate = 3
                agnesStatus = if (q.usedOwnApi) "已用你配置的自有 AI（${q.ownApiModel}）拆出 ${list.size} 项 · 未消耗云端免费次数" else "云端 AI 已拆出 ${list.size} 项（今日免费剩 ${q.parseFreeLeft}/${q.parseLimit}，加油余额 ${q.parseExtraLeft}）"
                aiMsg = "AI 已按名词标题与上下文拆好 ${list.size} 项，上传前可逐条核对日期与时刻"
            }.onFailure { e ->
                val qe = e as? com.zhaoxi.app.ai.AiQuotaException
                if (qe?.quota != null) aiQuota = qe.quota
                val m = e.message ?: "云端 AI 暂时不可用"
                agnesStatus = m
                aiMsg = m
                if ((qe?.code == "quota_exhausted" || qe?.code == "login_required") && qe.quota?.usedOwnApi != true) quotaCenterOpen = true
            }
            cloudAiBusy = false
        }
    }

    fun analyze() {
        if (text.isBlank() || phase == 1) return
        focusManager.clearFocus()
        phase = 1
        activeGate = 0
        results.clear()
        scope.launch {
            for (i in 1..4) {
                activeGate = i
                delay(340)
            }
            val parsed = SmartParser.parse(text, LocalDate.now())
            activeGate = 5
            delay(220)
            results.clear()
            results.addAll(parsed)
            phase = 2
            agnesCfg = com.zhaoxi.app.ai.AgnesPolisher.config(capCtx)
            agnesStatus = ""
        }
    }

    Box(Modifier.fillMaxSize().background(Paper).blockTouches()) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            // 顶部栏
            Row(
                modifier = Modifier.fillMaxWidth().height(54.dp).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircleIconButton(Icons.Rounded.Close, "关闭", onClose, size = 38.dp)
                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("智能拆解", fontFamily = Sans, fontSize = 15.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(Modifier.size(5.dp).clip(CircleShape).background(Teal))
                        Text("逻辑门 v2 · 本地离线运行", fontFamily = Sans, fontSize = 9.5.sp, color = InkFaint)
                    }
                }
                if (text.isNotEmpty() && phase != 1) {
                    Box(
                        modifier = Modifier.clip(RoundedCornerShape(50)).clickable {
                            text = ""
                            phase = 0
                            activeGate = 0
                            results.clear()
                        }.padding(horizontal = 8.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("清空", fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = InkSoft)
                    }
                } else {
                    Spacer(Modifier.width(38.dp))
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .weight(1f)
                    .verticalScroll(scrollState)
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 126.dp)
            ) {
                Spacer(Modifier.height(8.dp))
                // 正式拆解 / 模拟录入拆解 切换（同一套本地智能拆解管线，模拟模式可一键打 MOCK 标识入 App 试用）
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(PaperDeep).padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(false to "正式智能拆解", true to "🧪 模拟录入拆解").forEach { (m, label) ->
                        Box(
                            Modifier.weight(1f).height(36.dp).clip(RoundedCornerShape(12.dp))
                                .background(if (mockMode == m) InkSolid else PaperDeep)
                                .clickable { mockMode = m; mockTip = null },
                            contentAlignment = Alignment.Center
                        ) { Text(label, fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (mockMode == m) Lime else InkSoft) }
                    }
                }
                if (mockMode) {
                    Spacer(Modifier.height(8.dp))
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFFFFF3E0)).border(1.dp, Color(0xFFFFCC80), RoundedCornerShape(16.dp)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("模拟录入智能拆解 · 试用安全隔离", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFFE65100))
                        Text("先用现有示例或自己的话体验拆解预览；点底部「模拟加入 App」的条目会打上 MOCK 标识写入本机，不论日历同步怎么设置都绝不写入手机日历，并可随时一键删除。", fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, color = Color(0xFF5D4037))
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "SMART CAPTURE",
                    fontFamily = Sans,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.8.sp,
                    color = Coral
                )
                Spacer(Modifier.height(8.dp))
                val headline = remember {
                    buildAnnotatedString {
                        append("把脑子里的事，\n")
                        val start = length
                        append("倒出来")
                        addStyle(SpanStyle(background = Lime, color = OnLime), start, length)
                        append("。")
                    }
                }
                Text(
                    headline,
                    fontFamily = Sans,
                    fontSize = 31.sp,
                    lineHeight = 41.sp,
                    fontWeight = FontWeight.Bold,
                    color = Ink
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "一句话里塞进几件事也没关系。日期、对象、类型与提醒，会被四道逻辑门逐项拆开。",
                    fontFamily = Sans,
                    fontSize = 13.sp,
                    lineHeight = 21.sp,
                    color = InkSoft
                )
                Spacer(Modifier.height(18.dp))

                // 输入卡片
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(26.dp))
                        .background(CardWhite)
                        .border(1.3.dp, if (inputFocused) Coral else Line, RoundedCornerShape(26.dp))
                        .padding(start = 16.dp, end = 16.dp, top = 15.dp, bottom = 12.dp)
                ) {
                    BasicTextField(
                        value = text,
                        onValueChange = { if (phase != 1) resetForNewText(it) },
                        enabled = phase != 1,
                        textStyle = TextStyle(fontFamily = Sans, fontSize = 16.sp, lineHeight = 25.sp, color = Ink),
                        cursorBrush = SolidColor(Coral),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 122.dp)
                            .onFocusChanged { inputFocused = it.isFocused },
                        decorationBox = { inner ->
                            Box {
                                if (text.isEmpty()) {
                                    Text(
                                        "例如：我需要在明天之前完成高数作业；这周六要开一个会议；周天要把这个任务告知某某人。",
                                        fontFamily = Sans,
                                        fontSize = 15.sp,
                                        lineHeight = 24.sp,
                                        color = InkFaint
                                    )
                                }
                                inner()
                            }
                        }
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${text.length} / 240", fontFamily = Sans, fontSize = 10.5.sp, color = InkFaint)
                        Spacer(Modifier.width(8.dp))
                        Text("📹 会议号/截图识别", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Teal,
                            modifier = Modifier.clickable(enabled = phase != 1) { meetingOcrOpen = true }.padding(horizontal = 6.dp, vertical = 4.dp))
                        Spacer(Modifier.weight(1f))
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .clickable(enabled = phase != 1) { resetForNewText(samples[0].text) }
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, null, tint = Coral, modifier = Modifier.size(13.dp))
                            Text("填入示例", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = Coral)
                        }
                    }
                }

                if (mockMode) {
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        samples.take(3).forEachIndexed { idx, smp ->
                            Box(
                                Modifier.weight(1f).clip(RoundedCornerShape(50)).background(Color(0xFFF3E5F5))
                                    .clickable(enabled = phase != 1) { resetForNewText(smp.text); mockTip = null }
                                    .padding(vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) { Text("示例 ${idx + 1}", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF6A1B9A)) }
                        }
                        Box(
                            Modifier.weight(1f).clip(RoundedCornerShape(50)).background(Color(0xFFF3E5F5))
                                .clickable(enabled = phase != 1) { resetForNewText(samples[3].text); mockTip = null }
                                .padding(vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) { Text("示例 4", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF6A1B9A)) }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(PaperDeep).padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("当前 MOCK 模拟条目：$mockCount 条", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
                        Box(
                            Modifier.clip(RoundedCornerShape(50)).background(if (mockCount > 0) Color(0xFFB82E16) else InkSoft)
                                .clickable(enabled = mockCount > 0) {
                                    onClearMock()
                                    mockTip = "已一键删除全部 MOCK 模拟任务（真实日程不受影响）"
                                }.padding(horizontal = 11.dp, vertical = 6.dp)
                        ) { Text("一键删除 MOCK", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Color.White) }
                    }
                }
                mockTip?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.TealStrong)
                }

                Spacer(Modifier.height(14.dp))
                val canAnalyze = text.isNotBlank() && phase != 1
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp)
                        .shadow(10.dp, RoundedCornerShape(22.dp), clip = false, ambientColor = Ink.copy(alpha = 0.18f), spotColor = Ink.copy(alpha = 0.20f))
                        .clip(RoundedCornerShape(22.dp))
                        .background(if (canAnalyze || phase == 1) InkSolid else InkSolid.copy(alpha = 0.38f))
                        .clickable(enabled = canAnalyze) {
                            analyze()
                        }
                        .padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    if (phase == 1) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Lime, strokeWidth = 2.2.dp)
                    } else {
                        Icon(Icons.Rounded.AutoAwesome, null, tint = Lime, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(9.dp))
                    Text(
                        when (phase) {
                            1 -> "正在逐项过逻辑门…"
                            2 -> "重新拆解"
                            else -> if (mockMode) "开始模拟拆解" else "开始拆解"
                        },
                        fontFamily = Sans,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Spacer(Modifier.width(10.dp))
                    Box(
                        modifier = Modifier.size(26.dp).clip(CircleShape).background(Lime),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.ArrowForward, null, tint = OnLime, modifier = Modifier.size(15.dp))
                    }
                }

                // 从 AI 助手复制了安排文本回到拆解台 → 一键粘贴导入（Android 10+ 仅前台读取剪贴板）
                if (phase == 0 && !clipDismissed) {
                    val clipStr = remember(clipTick) {
                        runCatching {
                            val cm = capCtx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                            cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(capCtx)?.toString()?.trim().orEmpty()
                        }.getOrDefault("")
                    }
                    if (com.zhaoxi.app.data.ScheduleOrdering.looksLikeScheduleText(clipStr) && clipStr != text) {
                        Spacer(Modifier.height(10.dp))
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(TealSoft)
                                .border(1.dp, Teal.copy(alpha = 0.4f), RoundedCornerShape(14.dp)).padding(horizontal = 11.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("📋 剪贴板像日程：${clipStr.take(16)}…", fontFamily = Sans, fontSize = 10.5.sp, color = Ink, modifier = Modifier.weight(1f), maxLines = 1)
                            Text("一键导入", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.TealStrong, modifier = Modifier.clickable {
                                text = clipStr.take(240); clipDismissed = true
                            }.padding(horizontal = 6.dp, vertical = 4.dp))
                            Text("×", fontFamily = Sans, fontSize = 13.sp, color = InkFaint, modifier = Modifier.clickable { clipDismissed = true }.padding(4.dp))
                        }
                    }
                }

                Column(
                    Modifier.fillMaxWidth().padding(top = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (aiQuota?.loggedIn == true) TealSoft else PaperDeep)
                            .clickable { quotaCenterOpen = true }.padding(horizontal = 11.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (aiQuota?.loggedIn == true) "✨ 今日免费 AI 拆解剩 ${aiQuota?.parseFreeLeft}/${aiQuota?.parseLimit} 次 · 加油余额 ${aiQuota?.parseExtraLeft}"
                                else "✨ 体验账号：云端免费 AI 额度需登录解锁 · 本地拆解免费",
                                fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (aiQuota?.loggedIn == true) Teal else Ink
                            )
                            Text(
                                agnesStatus.ifBlank { "点这里看额度 / 输邀请码领次数 / 购买加油包（本地「开始拆解」永远免费不限次）" },
                                fontFamily = Sans, fontSize = 9.5.sp, lineHeight = 14.sp, color = InkSoft, maxLines = 2
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Box(
                            Modifier.clip(RoundedCornerShape(50)).background(if (cloudAiBusy) PaperDeep else InkSolid)
                                .clickable(enabled = !cloudAiBusy && text.isNotBlank()) { runCloudAiParse() }.padding(horizontal = 11.dp, vertical = 8.dp)
                        ) {
                            Text(if (cloudAiBusy) "AI 拆解中…" else "AI 拆解", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                                color = if (cloudAiBusy) InkFaint else Lime)
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                PipelineCard(activeGate = activeGate, phase = phase)

                Spacer(Modifier.height(12.dp))
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(TealSoft.copy(alpha = 0.65f))
                        .border(1.dp, Teal.copy(alpha = 0.25f), RoundedCornerShape(20.dp)).padding(horizontal = 13.dp, vertical = 11.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("任务 / 进程 / 准考证，怎么分？", fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
                        Text("去扫准考证 ›", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.TealStrong,
                            modifier = Modifier.clip(RoundedCornerShape(50)).background(CardWhite).clickable(onClick = onOpenCourses).padding(horizontal = 10.dp, vertical = 6.dp))
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(com.zhaoxi.app.data.ProcessSchedule.KIND_GUIDE_SHORT, fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 16.sp, color = Ink)
                    Spacer(Modifier.height(4.dp))
                    Text("本页「开始拆解」处理文字里的任务和进程；准考证照片 / PDF 请到「课表考试」扫描。", fontFamily = Sans, fontSize = 10.sp, color = com.zhaoxi.app.ui.theme.TealStrong, fontWeight = FontWeight.Medium)
                }

                AnimatedVisibility(
                    visible = phase == 2,
                    modifier = Modifier.onGloballyPositioned { coords ->
                        resultsTopPx = coords.positionInParent().y
                    },
                    enter = fadeIn(tween(300)) + slideInVertically(tween(300)) { it / 6 },
                    exit = fadeOut(tween(160))
                ) {
                    Column {
                        Spacer(Modifier.height(20.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("拆解结果", fontFamily = Sans, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Ink)
                            Spacer(Modifier.width(8.dp))
                            PillTag("${results.size} 项", Lime, com.zhaoxi.app.ui.theme.OnLime)
                            Spacer(Modifier.weight(1f))
                            if (results.isNotEmpty()) {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(if (!cloudAiBusy) VioletSoft else PaperDeep)
                                        .clickable(enabled = !cloudAiBusy && text.isNotBlank()) { runCloudAiParse() }
                                        .padding(horizontal = 9.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.AutoAwesome, null, tint = Violet, modifier = Modifier.size(11.dp))
                                    Spacer(Modifier.width(3.dp))
                                    Text(
                                        if (cloudAiBusy) "AI 拆解中…" else if (aiQuota?.loggedIn == true) "AI 拆解 · 剩 ${aiQuota!!.parseTotalLeft}次" else "AI 拆解",
                                        fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Violet
                                    )
                                }
                                Spacer(Modifier.width(6.dp))
                                Row(
                                    modifier = Modifier.clip(RoundedCornerShape(50)).clickable {
                                        phase = 0
                                        activeGate = 0
                                        results.clear()
                                    }.padding(horizontal = 6.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.Close, null, tint = InkFaint, modifier = Modifier.size(13.dp))
                                    Spacer(Modifier.width(3.dp))
                                    Text("收起", fontFamily = Sans, fontSize = 11.5.sp, color = InkSoft)
                                }
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            aiMsg ?: if (results.isEmpty()) "没有识别到可安排的事项，换个说法再试试。"
                            else "",
                            fontFamily = Sans,
                            fontSize = 11.5.sp,
                            lineHeight = 18.sp,
                            color = if (aiMsg != null) Violet else InkSoft
                        )
                        Spacer(Modifier.height(12.dp))
                        results.forEachIndexed { index, item ->
                            ResultCard(
                                index = index + 1,
                                item = item,
                                today = today,
                                onEdit = { editing = item },
                                onDelete = { results.remove(item) },
                                onToggleKind = {
                                    val idx = results.indexOfFirst { it.id == item.id }
                                    if (idx >= 0) {
                                        val old = results[idx]
                                        if (!old.isProcessItem || !com.zhaoxi.app.data.ProcessSchedule.isForcedProcess(old.type, old.title + " " + old.note)) {
                                            val toProc = !old.isProcessItem
                                            results[idx] = old.copy(itemKind = if (toProc) "process" else "task", isDeadline = if (toProc) false else old.isDeadline)
                                        }
                                    }
                                }
                            )
                            Spacer(Modifier.height(11.dp))
                        }
                        if (results.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(TealSoft)
                                    .padding(horizontal = 13.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Info, null, tint = Teal, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(7.dp))
                                Text(
                                    "任务做完要手动确认；进程写清「从几点到几点」、到点自动结束（点结果卡上的性质标签可互换）。准考证扫描在「课表考试」。",
                                    fontFamily = Sans,
                                    fontSize = 11.sp,
                                    lineHeight = 17.sp,
                                    color = Ink
                                )
                            }
                        }
                    }
                }
            }
        }

        // 底部上传条
        AnimatedVisibility(
            visible = phase == 2 && results.isNotEmpty(),
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
            enter = slideInVertically(tween(280)) { it / 2 } + fadeIn(tween(240)),
            exit = slideOutVertically(tween(200)) { it / 2 } + fadeOut(tween(160))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Paper.copy(alpha = 0f), Paper.copy(alpha = 0.96f), Paper)))
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(start = 20.dp, end = 20.dp, top = 26.dp, bottom = 12.dp)
            ) {
              Column(Modifier.fillMaxWidth()) {
                if (mockMode && mockTip != null) {
                    Box(Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFFE8F5E9)).border(1.dp, Color(0xFF66BB6A), RoundedCornerShape(14.dp)).padding(horizontal = 12.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
                        Text(mockTip.orEmpty(), fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF2E7D32), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp)
                        .shadow(12.dp, RoundedCornerShape(22.dp), clip = false, ambientColor = Lime.copy(alpha = 0.25f), spotColor = Ink.copy(alpha = 0.18f))
                        .clip(RoundedCornerShape(22.dp))
                        .background(if (mockMode) Brush.horizontalGradient(listOf(Color(0xFFFFD54F), Color(0xFFFFB74D))) else Brush.horizontalGradient(listOf(Lime, Color(0xFFECF99B))))
                        .clickable {
                            if (mockMode) {
                                val nowMs = System.currentTimeMillis()
                                if (nowMs - lastMockCommitMs >= 2000L) {
                                    lastMockCommitMs = nowMs
                                    val addedN = results.size
                                    onMockCommit(results.toList())
                                    mockTip = "✓ 已模拟录入 $addedN 条打 MOCK 标识的任务（仅在 App 内，不同步日历），可点上方「一键删除 MOCK」清除"
                                    mockScope.launch { scrollState.animateScrollTo(0) }
                                }
                            } else {
                                val cf = com.zhaoxi.app.data.TaskConflictDetector.findConflicts(results, existingTasks)
                                if (cf.isEmpty()) onCommit(results.toList(), emptyList(), emptySet())
                                else pendingConflictCommit = results.toList()
                            }
                        }
                        .padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.DoneAll, null, tint = Color(0xFF14231D), modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (mockMode) "模拟加入 App（MOCK 标识） · ${results.size} 项" else "添加到日程（任务+进程） · ${results.size} 项",
                        fontFamily = Sans,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF14231D)
                    )
                    Spacer(Modifier.weight(1f))
                    Box(
                        modifier = Modifier.size(30.dp).clip(CircleShape).background(InkSolid),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.ArrowForward, null, tint = Lime, modifier = Modifier.size(16.dp))
                    }
                }
              }
            }
        }
    }

    editing?.let { draft ->
        TaskEditorOverlay(
            task = draft,
            onDismiss = { editing = null },
            onSave = { updated ->
                val idx = results.indexOfFirst { it.id == updated.id }
                if (idx >= 0) results[idx] = updated
                editing = null
            }
        )
    }
    if (agnesKeyDialogOpen) AgnesKeyDialog(onDismiss = { agnesKeyDialogOpen = false }, onSaved = { agnesCfg = it })
    if (quotaCenterOpen) {
        AiQuotaCenterDialog(
            onDismiss = {
                quotaCenterOpen = false
                scope.launch { aiQuota = com.zhaoxi.app.ai.AiQuotaClient.status(capCtx) }
            },
            onOpenCloudLogin = onOpenCloudLogin,
            onOpenByokKey = { agnesKeyDialogOpen = true }
        )
    }
    if (meetingOcrOpen) MeetingOcrSheet(onClose = { meetingOcrOpen = false }, commitOverride = { items -> meetingOcrOpen = false; onCommit(items, emptyList(), emptySet()) })
    pendingConflictCommit?.let { incomingList ->
        val conflicts = remember(incomingList, existingTasks) { com.zhaoxi.app.data.TaskConflictDetector.findConflicts(incomingList, existingTasks) }
        TaskConflictDialog(
            incoming = incomingList,
            conflicts = conflicts,
            onDismiss = { pendingConflictCommit = null },
            onResolve = { toAdd, removeIds, keepIds ->
                pendingConflictCommit = null
                onCommit(toAdd, removeIds, keepIds)
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TaskEditorOverlay(task: TaskItem, onDismiss: () -> Unit, onSave: (TaskItem) -> Unit) {
    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Paper,
        shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp),
        dragHandle = { com.zhaoxi.app.ui.components.SheetHandle() }
    ) {
        TaskEditContent(task = task, onCancel = onDismiss, onSave = onSave)
    }
}

@Composable
private fun PipelineCard(activeGate: Int, phase: Int) {
    val shape = RoundedCornerShape(24.dp)
    val status = when {
        phase == 1 -> when (activeGate) {
            1 -> "时间门 · 解析中"
            2 -> "对象门 · 提取中"
            3 -> "类型门 · 判定中"
            else -> "提醒门 · 计算中"
        }
        activeGate >= 5 -> "4 道逻辑门全部通过"
        else -> "等待输入"
    }
    val statusColor = when {
        phase == 1 -> Coral
        activeGate >= 5 -> Teal
        else -> InkFaint
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(CardWhite)
            .border(1.dp, Line.copy(alpha = 0.8f), shape)
            .padding(horizontal = 14.dp, vertical = 13.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("识别管线", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink)
            Spacer(Modifier.width(6.dp))
            Text("4 GATES", fontFamily = Sans, fontSize = 8.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp, color = InkFaint)
            Spacer(Modifier.weight(1f))
            Text(status, fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = statusColor)
        }
        Spacer(Modifier.height(12.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            val gates = listOf(
                Triple("时间", "日期 · 时刻", Icons.Rounded.Schedule),
                Triple("对象", "人物 · 交付物", Icons.Rounded.PersonOutline),
                Triple("类型", "任务 / 进程", Icons.Rounded.Label),
                Triple("提醒", "提前量 · 闹钟", Icons.Rounded.NotificationsActive)
            )
            gates.forEachIndexed { index, (label, hint, icon) ->
                val gateNo = index + 1
                val completed = activeGate >= 5 || activeGate > gateNo
                val active = activeGate == gateNo && phase == 1
                GateNode(
                    label = label,
                    hint = hint,
                    icon = icon,
                    active = active,
                    completed = completed,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun GateNode(
    label: String,
    hint: String,
    icon: ImageVector,
    active: Boolean,
    completed: Boolean,
    modifier: Modifier = Modifier
) {
    val scale by animateFloatAsState(
        if (active) 1.10f else 1f,
        spring(dampingRatio = 0.5f, stiffness = 520f),
        label = "gateScale"
    )
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(
                    when {
                        completed -> Pine
                        active -> Lime
                        else -> PaperDeep
                    }
                )
                .then(if (active) Modifier.border(2.dp, Coral.copy(alpha = 0.55f), CircleShape) else Modifier),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = when {
                    completed -> Lime
                    active -> InkSolid
                    else -> InkFaint
                },
                modifier = Modifier.size(17.dp)
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            label,
            fontFamily = Sans,
            fontSize = 11.sp,
            fontWeight = if (active || completed) FontWeight.Bold else FontWeight.Medium,
            color = if (active || completed) Ink else InkFaint
        )
        Text(hint, fontFamily = Sans, fontSize = 8.sp, color = InkFaint, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private fun compactDate(iso: String, today: LocalDate): String {
    val d = runCatching { LocalDate.parse(iso) }.getOrNull() ?: return iso
    return when (d) {
        today -> "今天 · ${d.monthValue}月${d.dayOfMonth}日"
        today.plusDays(1) -> "明天 · ${d.monthValue}月${d.dayOfMonth}日"
        else -> d.longLabel(today)
    }
}

@Composable
private fun ResultCard(
    index: Int,
    item: TaskItem,
    today: LocalDate,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onToggleKind: () -> Unit = {}
) {
    val shape = RoundedCornerShape(24.dp)
    val typeColor = item.type.color()
    val tagBg = TealSoft
    val tagBorder = Teal.copy(alpha = 0.5f)
    val tagLabel = if (item.isProcessItem) "进程 · 到点自动结束" else "任务 · 做完勾选"
    val date = remember(item.date) { runCatching { LocalDate.parse(item.date) }.getOrNull() ?: today }
    val timeText = item.timeLabel()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(7.dp, shape, clip = false, ambientColor = Ink.copy(alpha = 0.05f), spotColor = Ink.copy(alpha = 0.07f))
            .clip(shape)
            .background(CardWhite)
            .border(if (false) 1.5.dp else 1.dp, if (false) Coral else Line.copy(alpha = 0.8f), shape)
            .padding(15.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier.size(24.dp).clip(CircleShape).background(InkSolid),
                contentAlignment = Alignment.Center
            ) {
                Text(index.toString().padStart(2, '0'), fontFamily = Sans, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = Lime)
            }
            Spacer(Modifier.width(8.dp))
            TypeBadge(item.type)
            Spacer(Modifier.width(7.dp))
            Row(
                modifier = Modifier.clip(RoundedCornerShape(50)).background(tagBg).clickable(onClick = onToggleKind)
                    .border(1.dp, tagBorder.copy(alpha = 0.65f), RoundedCornerShape(50))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(6.dp).clip(CircleShape).background(tagBorder))
                Spacer(Modifier.width(5.dp))
                Text(tagLabel, fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Ink)
            }
            Spacer(Modifier.weight(1f))
            Box(
                modifier = Modifier.size(30.dp).clip(CircleShape).background(PaperDeep).clickable(onClick = onEdit),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Edit, contentDescription = "修改", tint = InkSoft, modifier = Modifier.size(15.dp))
            }
            Spacer(Modifier.width(6.dp))
            Box(
                modifier = Modifier.size(30.dp).clip(CircleShape).background(PaperDeep).clickable(onClick = onDelete),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "移除", tint = InkFaint, modifier = Modifier.size(16.dp))
            }
        }
        Spacer(Modifier.height(11.dp))
        Text(
            item.title,
            fontFamily = Sans,
            fontSize = 17.5.sp,
            lineHeight = 24.sp,
            fontWeight = FontWeight.Bold,
            color = Ink
        )
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(PaperDeep.copy(alpha = 0.72f))
                .padding(horizontal = 11.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.Schedule, null, tint = typeColor, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                compactDate(item.date, today),
                fontFamily = Sans,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = Ink
            )
            Spacer(Modifier.weight(1f))
            Text(
                timeText,
                fontFamily = Sans,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
                color = if (item.isDeadline) Coral else if (item.time == null) InkSoft else typeColor
            )
        }
        if (item.isProcessItem) {
            Spacer(Modifier.height(6.dp))
            val stHm = item.time.orEmpty()
            val enLbl = com.zhaoxi.app.data.ProcessSchedule.endShortLabel(item)
            Text(
                if (enLbl != null) "从 $stHm 到 $enLbl · 到点自动结束（点上方标签改类型）" else "按默认时长到点自动结束（点上方标签改类型）",
                fontFamily = Sans, fontSize = 11.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, color = Teal
            )
        }
        val noteShown = if (item.isProcessItem) item.note.split("；").map { it.trim() }.filter { it.isNotBlank() && !it.startsWith("时段") }.joinToString("；") else item.note
        if (noteShown.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Info, null, tint = Amber, modifier = Modifier.size(12.dp))
                Spacer(Modifier.width(5.dp))
                Text(
                    noteShown,
                    fontFamily = Sans, fontSize = 11.sp, lineHeight = 16.sp, color = InkSoft, maxLines = 2
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.PersonOutline, null, tint = InkSoft, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(4.dp))
            Text(
                if (item.objectName != null) "对象 · ${item.objectName}" else "未指定对象",
                fontFamily = Sans,
                fontSize = 11.5.sp,
                fontWeight = if (item.objectName != null) FontWeight.SemiBold else FontWeight.Normal,
                color = if (item.objectName != null) InkSoft else InkFaint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                item.typeReason ?: "",
                fontFamily = Sans,
                fontSize = 10.5.sp,
                color = InkFaint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
        }
        Spacer(Modifier.height(10.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Paper)
                .padding(horizontal = 11.dp, vertical = 9.dp)
        ) {
            Text(
                "原文片段",
                fontFamily = Sans,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
                color = InkFaint
            )
            Spacer(Modifier.height(4.dp))
            TraceText(item, maxLines = 4)
        }
        val notes = buildList {
            if (item.note.startsWith("未发现")) add(item.note to Amber)
            if (item.note.startsWith("承接")) add(item.note to Pine)
        }
        notes.forEach { (note, color) ->
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.Top) {
                Icon(
                    if (color == Amber) Icons.Rounded.Info else Icons.Rounded.Label,
                    null,
                    tint = color,
                    modifier = Modifier.padding(top = 1.dp).size(13.dp)
                )
                Spacer(Modifier.width(5.dp))
                Text(note, fontFamily = Sans, fontSize = 11.sp, lineHeight = 16.sp, color = color)
            }
        }
    }
}
