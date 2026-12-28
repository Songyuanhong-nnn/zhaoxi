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
    SampleLine("填入示例", "我需要在明天之前完成高数作业；这周六要开一个会议；周天要把这个任务告知某某人。")
)

@Composable
fun CaptureScreen(
    initialText: String = "",
    aiConfig: com.zhaoxi.app.ai.AiConfig,
    onOpenAiConfig: () -> Unit,
    onClose: () -> Unit,
    onCommit: (List<TaskItem>) -> Unit
) {
    var text by remember { mutableStateOf(initialText.take(240)) }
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

                Spacer(Modifier.height(14.dp))
                val canAnalyze = text.isNotBlank() && phase != 1
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp)
                        .shadow(10.dp, RoundedCornerShape(22.dp), clip = false, ambientColor = Ink.copy(alpha = 0.18f), spotColor = Ink.copy(alpha = 0.20f))
                        .clip(RoundedCornerShape(22.dp))
                        .background(if (canAnalyze || phase == 1) InkSolid else InkSolid.copy(alpha = 0.38f))
                        .clickable(enabled = canAnalyze) { analyze() }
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
                            else -> "开始拆解"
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

                Spacer(Modifier.height(14.dp))
                PipelineCard(activeGate = activeGate, phase = phase)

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
                                        .background(if (aiConfig.configured) VioletSoft else PaperDeep)
                                        .clickable(enabled = !aiRunning) {
                                            if (!aiConfig.configured) {
                                                onOpenAiConfig()
                                            } else {
                                                aiRunning = true
                                                aiMsg = null
                                                scope.launch {
                                                    val r = com.zhaoxi.app.ai.AiDecompose.run(aiConfig, text, LocalDate.now())
                                                    r.onSuccess { list ->
                                                        if (list.isNotEmpty()) {
                                                            results.clear()
                                                            results.addAll(list)
                                                            aiMsg = "AI 已精修为 ${list.size} 项"
                                                        } else {
                                                            aiMsg = "AI 没有返回可用条目"
                                                        }
                                                    }.onFailure { aiMsg = "AI 精修失败：${it.message ?: "请检查配置"}" }
                                                    aiRunning = false
                                                }
                                            }
                                        }.padding(horizontal = 9.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (aiRunning) {
                                        CircularProgressIndicator(modifier = Modifier.size(11.dp), color = Violet, strokeWidth = 1.6.dp)
                                    } else {
                                        Icon(Icons.Rounded.AutoAwesome, null, tint = Violet, modifier = Modifier.size(11.dp))
                                    }
                                    Spacer(Modifier.width(3.dp))
                                    Text(
                                        if (aiRunning) "精修中…" else if (aiConfig.configured) "AI 精修" else "AI 精修 · 去配置",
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
                            else "已按句意自动切分并承接时间。点卡片可修改日期、时刻、类型或对象。",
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
                                onDelete = { results.remove(item) }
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
                                    "类型提示：会议偏沟通协作，作业偏学习交付，任务偏生活事务。判定依据写在每张卡片里。",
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
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp)
                        .shadow(12.dp, RoundedCornerShape(22.dp), clip = false, ambientColor = Lime.copy(alpha = 0.25f), spotColor = Ink.copy(alpha = 0.18f))
                        .clip(RoundedCornerShape(22.dp))
                        .background(Brush.horizontalGradient(listOf(Lime, Color(0xFFECF99B))))
                        .clickable { onCommit(results.toList()) }
                        .padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.DoneAll, null, tint = Color(0xFF14231D), modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "全部上传到日程 · ${results.size} 项",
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
    if (meetingOcrOpen) MeetingOcrSheet(onClose = { meetingOcrOpen = false }, commitOverride = { items -> meetingOcrOpen = false; onCommit(items) })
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
                Triple("类型", "会议 / 作业 / 任务", Icons.Rounded.Label),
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
    onDelete: () -> Unit
) {
    val shape = RoundedCornerShape(24.dp)
    val typeColor = item.type.color()
    val lowConfidence = item.confidence < 70
    val midConfidence = item.confidence in 70..84
    val confBg = when { lowConfidence -> CoralSoft; midConfidence -> AmberSoft; else -> TealSoft }
    val confBorder = when { lowConfidence -> Coral; midConfidence -> Amber; else -> Teal }
    val confLabel = when { lowConfidence -> "置信 ${item.confidence}% · 请核对"; midConfidence -> "置信 ${item.confidence}% · 留意"; else -> "置信 ${item.confidence}%" }
    val date = remember(item.date) { runCatching { LocalDate.parse(item.date) }.getOrNull() ?: today }
    val timeText = when {
        item.time == null -> "全天"
        item.isDeadline -> "${item.time} 截止"
        else -> item.time!!
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(7.dp, shape, clip = false, ambientColor = Ink.copy(alpha = 0.05f), spotColor = Ink.copy(alpha = 0.07f))
            .clip(shape)
            .background(CardWhite)
            .border(if (lowConfidence) 1.5.dp else 1.dp, if (lowConfidence) Coral else Line.copy(alpha = 0.8f), shape)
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
                modifier = Modifier.clip(RoundedCornerShape(50)).background(confBg)
                    .border(1.dp, confBorder.copy(alpha = 0.65f), RoundedCornerShape(50))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(6.dp).clip(CircleShape).background(confBorder))
                Spacer(Modifier.width(5.dp))
                Text(confLabel, fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Ink)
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
        if (item.note.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Info, null, tint = Amber, modifier = Modifier.size(12.dp))
                Spacer(Modifier.width(5.dp))
                Text(
                    item.note,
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
