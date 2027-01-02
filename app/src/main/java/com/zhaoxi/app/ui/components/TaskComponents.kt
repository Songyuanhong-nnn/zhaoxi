package com.zhaoxi.app.ui.components
import androidx.compose.material.icons.rounded.Star
import com.zhaoxi.app.state.ZhaoxiState
import com.zhaoxi.app.ui.theme.AmberSoft
import com.zhaoxi.app.ui.theme.TealSoft

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.ui.platform.LocalContext
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EventNote
import androidx.compose.material.icons.rounded.Notes
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import com.zhaoxi.app.ui.components.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhaoxi.app.ai.AiMode
import com.zhaoxi.app.data.TaskItem
import com.zhaoxi.app.data.TaskType
import com.zhaoxi.app.ui.AppLang
import com.zhaoxi.app.ui.theme.Amber
import com.zhaoxi.app.ui.theme.CardWhite
import com.zhaoxi.app.ui.theme.Coral
import com.zhaoxi.app.ui.theme.CoralSoft
import com.zhaoxi.app.ui.theme.Display
import com.zhaoxi.app.ui.theme.Ink
import com.zhaoxi.app.ui.theme.InkFaint
import com.zhaoxi.app.ui.theme.InkSoft
import com.zhaoxi.app.ui.theme.Lime
import com.zhaoxi.app.ui.theme.Line
import com.zhaoxi.app.ui.theme.LineSoft
import com.zhaoxi.app.ui.theme.Paper
import com.zhaoxi.app.ui.theme.PaperDeep
import com.zhaoxi.app.ui.theme.Sans
import com.zhaoxi.app.ui.theme.color
import com.zhaoxi.app.ui.theme.icon
import com.zhaoxi.app.ui.theme.longLabel
import com.zhaoxi.app.ui.theme.softColor
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import com.zhaoxi.app.ui.theme.InkSolid

@Composable
fun TaskCard(
    task: TaskItem,
    onClick: () -> Unit,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    onToggleImportant: (() -> Unit)? = null,
    onOpenFestivalItems: (() -> Unit)? = null
) {
    val ctx = LocalContext.current
    val typeColor = task.type.color()
    val shape = RoundedCornerShape(24.dp)
    val bg by animateColorAsState(if (task.done) com.zhaoxi.app.ui.theme.DoneCard else CardWhite, tween(260), label = "cardBg")
    val checkScale by animateFloatAsState(
        targetValue = if (task.done) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.48f, stiffness = 420f),
        label = "checkScale"
    )
    val iconBg by animateColorAsState(if (task.done) PaperDeep else task.type.softColor(), tween(260), label = "iconBg")
    val elderlyCard = com.zhaoxi.app.data.AudienceStore.isElderly

    Box(
        modifier = modifier
            .fillMaxWidth()
            .shadow(7.dp, shape, clip = false, ambientColor = Ink.copy(alpha = 0.05f), spotColor = Ink.copy(alpha = 0.07f))
            .clip(shape)
            .background(bg)
            .border(1.dp, if (task.done) LineSoft else Line.copy(alpha = 0.72f), shape)
            .clickable(onClick = onClick)
            .padding(start = if (elderlyCard) 14.dp else 13.dp, end = if (elderlyCard) 12.dp else 10.dp, top = if (elderlyCard) 18.dp else 13.dp, bottom = if (elderlyCard) 18.dp else 13.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(if (elderlyCard) 52.dp else 46.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(iconBg),
                contentAlignment = Alignment.Center
            ) {
                Text(com.zhaoxi.app.data.ScheduleEmoji.forTask(task), fontSize = if (elderlyCard) 26.sp else 23.sp)
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = task.title,
                    fontFamily = Sans,
                    fontSize = if (elderlyCard) 18.sp else 15.5.sp,
                    lineHeight = if (elderlyCard) 25.sp else 21.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (task.done) InkFaint else Ink,
                    textDecoration = if (task.done && !task.isProcessItem) TextDecoration.LineThrough else TextDecoration.None,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (com.zhaoxi.app.data.MockTaskLogic.isMock(task)) {
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.clip(RoundedCornerShape(6.dp)).background(Color(0xFFFFF3E0)).border(1.dp, Color(0xFFFFB74D), RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 1.dp)) {
                            Text("MOCK · 模拟任务（不同步日历）", fontFamily = Sans, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color(0xFFE65100))
                        }
                    }
                }
                if (task.important && !task.done) {
                    Spacer(Modifier.height(3.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Star, null, tint = Amber, modifier = Modifier.size(12.dp))
                        Spacer(Modifier.width(3.dp))
                        Text(AppLang.t("重要日程", "Important"), fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Amber)
                    }
                }
                val festBadge = com.zhaoxi.app.data.HolidayExperience.badgeForTask(task)
                if (festBadge != null || onOpenFestivalItems != null) {
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (festBadge != null) {
                            Box(
                                Modifier.clip(RoundedCornerShape(50)).background(if (festBadge.startsWith("📅")) PaperDeep else com.zhaoxi.app.ui.theme.TealSoft)
                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    festBadge, fontFamily = Sans, fontSize = 9.5.sp, fontWeight = FontWeight.Bold,
                                    color = if (festBadge.startsWith("📅")) InkSoft else com.zhaoxi.app.ui.theme.Teal, maxLines = 1, overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (onOpenFestivalItems != null) {
                            Spacer(Modifier.width(6.dp))
                            Box(
                                Modifier.clip(RoundedCornerShape(50)).background(com.zhaoxi.app.ui.theme.TealSoft)
                                    .clickable { onOpenFestivalItems() }.padding(horizontal = 7.dp, vertical = 3.dp)
                            ) {
                                Text("物件 ›", fontFamily = Sans, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.TealStrong)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(5.dp))
                val metaColor = if (task.done) InkFaint else if (task.isDeadline) Coral else typeColor
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Schedule, null, tint = metaColor, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(3.dp))
                    Text(
                        if (task.needsTime) AppLang.t("待补时间", "Time TBD") else AppLang.t(task.timeLabel(), task.timeLabel()),
                        fontFamily = Sans,
                        fontSize = if (elderlyCard) 13.sp else 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (task.needsTime) Coral else metaColor
                    )
                    Box(
                        Modifier
                            .padding(horizontal = 7.dp)
                            .size(3.dp)
                            .clip(CircleShape)
                            .background(if (task.done) InkFaint else typeColor.copy(alpha = 0.55f))
                    )
                    val metaText = task.objectName ?: if (task.type == TaskType.REMIND) "提醒 · 到点准点通知" else if (task.isProcessItem) "进程 · 到点自动结束" else when (task.type) {
                        TaskType.HOMEWORK -> AppLang.t("作业事项", "Homework")
                        TaskType.EXAM -> AppLang.t("考试安排", "Exam")
                        TaskType.MEETING -> AppLang.t("会议事项", "Meeting")
                        TaskType.TASK -> AppLang.t("任务事项", "Task")
                        else -> AppLang.t(task.type.label + "事项", task.type.english.lowercase().replaceFirstChar { it.uppercase() })
                    }
                    if (task.objectName != null) {
                        Icon(Icons.Rounded.PersonOutline, null, tint = if (task.done) InkFaint else InkSoft, modifier = Modifier.size(12.dp))
                        Spacer(Modifier.width(2.dp))
                    }
                    Text(
                        metaText,
                        fontFamily = Sans,
                        fontSize = if (elderlyCard) 13.sp else 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (task.done) InkFaint else InkSoft,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
            }
            if (!task.done && onToggleImportant != null) {
                Box(
                    modifier = Modifier.size(34.dp).clip(CircleShape).clickable { onToggleImportant() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.Star,
                        contentDescription = AppLang.t("标记为重要日程", "Mark important"),
                        tint = if (task.important) Amber else InkFaint,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
            if (task.isProcessItem) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 3.dp)) {
                    Icon(Icons.Rounded.Schedule, null, tint = if (task.done) InkFaint else typeColor, modifier = Modifier.size(19.dp))
                    Spacer(Modifier.height(3.dp))
                    Text(if (task.type == TaskType.REMIND) (if (task.done) "已提醒" else "准点提醒") else (if (task.done) "已结束" else "自动结束"), fontFamily = Sans, fontSize = if (elderlyCard) 11.sp else 9.sp, fontWeight = FontWeight.Bold, color = if (task.done) InkFaint else typeColor)
                }
            } else {
            Box(
                modifier = Modifier
                    .size(if (elderlyCard) 48.dp else 40.dp)
                    .clip(CircleShape)
                    .clickable {
                        // v2.7.2：标记完成 / 取消都补上提示音（之前完成事项没有音效）
                        com.zhaoxi.app.audio.Sfx.play(ctx, if (task.done) "click" else "ok")
                        onToggle()
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(if (elderlyCard) 32.dp else 26.dp)
                        .scale(1f + 0.06f * checkScale)
                        .clip(CircleShape)
                        .background(if (task.done) typeColor else Color.Transparent)
                        .border(
                            width = 1.8.dp,
                            color = if (task.done) typeColor else typeColor.copy(alpha = 0.34f),
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.Check,
                        contentDescription = if (task.done) "恢复待办" else "标记完成",
                        tint = Color.White,
                        modifier = Modifier
                            .size(16.dp)
                            .scale(checkScale)
                            .alpha(checkScale)
                    )
                }
            }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskDetailSheet(
    task: TaskItem,
    onDismiss: () -> Unit,
    onToggle: () -> Unit,
    onDelete: (com.zhaoxi.app.data.TaskDeleteMode) -> Unit,
    onUpdate: (TaskItem) -> Unit,
    onOpenAi: (TaskItem, AiMode) -> Unit,
    onAddTasks: (List<TaskItem>) -> Unit = {},
    state: ZhaoxiState? = null,
    onBanner: (String) -> Unit = {},
    onJumpToDate: (String) -> Unit = {}
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var editing by remember(task.id) { mutableStateOf(false) }
    // 删除必须区分：①仅从 App 删除且不再读写（手机日历保留、不再拉回）；②手机日历和 App 都删除；③取消
    var deleteChoiceOpen by remember(task.id) { mutableStateOf(false) }
    var bothCalCheck by remember(task.id) { mutableStateOf<com.zhaoxi.app.sync.CalendarSync.BothDeleteCheck?>(null) }
    var calPermTick by remember(task.id) { androidx.compose.runtime.mutableIntStateOf(0) }
    val ctxCal = androidx.compose.ui.platform.LocalContext.current
    val calPermLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()
    ) { _ -> calPermTick++ }

    androidx.compose.runtime.LaunchedEffect(deleteChoiceOpen, calPermTick, task.id, task.title, task.date, task.time) {
        if (deleteChoiceOpen) {
            bothCalCheck = null
            bothCalCheck = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                com.zhaoxi.app.sync.CalendarSync.checkBothDelete(ctxCal, task)
            }
        }
    }

    if (deleteChoiceOpen) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { deleteChoiceOpen = false },
            title = { Text("选择删除范围", fontFamily = Sans, fontWeight = FontWeight.Bold, color = Ink) },
            text = {
                androidx.compose.foundation.layout.Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                    Text("「${task.title}」（${task.date}${task.time?.let { " $it" } ?: ""}）", fontFamily = Sans, fontSize = 12.sp, color = Ink)
                    run {
                        val mode = com.zhaoxi.app.data.TaskDeleteMode.APP_ONLY_KEEP_CALENDAR
                        androidx.compose.foundation.layout.Column(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(com.zhaoxi.app.ui.theme.TealSoft)
                                .border(1.dp, com.zhaoxi.app.ui.theme.Teal.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                                .clickable {
                                    deleteChoiceOpen = false
                                    onDelete(mode)
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Text(com.zhaoxi.app.data.TaskDeletePolicy.optionTitle(mode), fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.Teal)
                            Spacer(Modifier.height(4.dp))
                            Text(com.zhaoxi.app.data.TaskDeletePolicy.optionDetail(mode), fontFamily = Sans, fontSize = 11.sp, lineHeight = 16.sp, color = InkSoft)
                        }
                    }
                    val bc = bothCalCheck
                    if (bc == null) {
                        Text("正在核对手机日历是否包含这条事件…", fontFamily = Sans, fontSize = 11.sp, color = InkSoft)
                    } else if (bc.eventIds.isNotEmpty()) {
                        val mode = com.zhaoxi.app.data.TaskDeleteMode.BOTH_APP_AND_CALENDAR
                        androidx.compose.foundation.layout.Column(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(CoralSoft)
                                .border(1.dp, Coral.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                                .clickable {
                                    deleteChoiceOpen = false
                                    onDelete(mode)
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Text(com.zhaoxi.app.data.TaskDeletePolicy.optionTitle(mode), fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.CoralStrong)
                            Spacer(Modifier.height(4.dp))
                            Text(com.zhaoxi.app.data.TaskDeletePolicy.optionDetail(mode) + "（已找到 ${bc.eventIds.size} 条）", fontFamily = Sans, fontSize = 11.sp, lineHeight = 16.sp, color = InkSoft)
                        }
                    } else if (!bc.hasPermission) {
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(PaperDeep).padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("未授予日历权限，暂不显示同步删除手机日历项", fontFamily = Sans, fontSize = 11.sp, color = InkSoft, modifier = Modifier.weight(1f))
                            Text("去授权", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.Teal,
                                modifier = Modifier.clickable { calPermLauncher.launch(com.zhaoxi.app.sync.CalendarSync.PERMISSIONS) }.padding(start = 8.dp, top = 4.dp, bottom = 4.dp))
                        }
                    } else {
                        Text(
                            if (bc.matchedButReadOnly) "对应事件在只读日历账户中，系统不允许同步删除，故不提供该项。"
                            else "手机日历里并没有这条日程，同步删除手机日历不适用，故不提供该项。",
                            fontFamily = Sans, fontSize = 11.sp, lineHeight = 16.sp, color = InkSoft
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { deleteChoiceOpen = false }) {
                    Text("取消（不删除）", fontFamily = Sans, fontWeight = FontWeight.Bold, color = InkSoft)
                }
            },
            containerColor = CardWhite
        )
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Paper,
        shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp),
        dragHandle = { SheetHandle() }
    ) {
        androidx.compose.animation.AnimatedContent(
            targetState = editing,
            transitionSpec = {
                val forward = targetState
                (androidx.compose.animation.slideInHorizontally(androidx.compose.animation.core.tween(260)) { if (forward) it / 3 else -it / 3 } + androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(220))) togetherWith
                    (androidx.compose.animation.slideOutHorizontally(androidx.compose.animation.core.tween(220)) { if (forward) -it / 4 else it / 4 } + androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(160)))
            },
            label = "taskDetailEditSwitch"
        ) { isEdit ->
            if (isEdit) {
                TaskEditContent(
                    task = task,
                    onCancel = { editing = false },
                    onSave = {
                        onUpdate(it)
                        onDismiss()
                    }
                )
            } else {
                TaskDetailContent(
                    task = task,
                    onEdit = { editing = true },
                    onToggle = onToggle,
                    onDelete = { deleteChoiceOpen = true },
                    onUpdate = onUpdate,
                    onOpenAi = onOpenAi,
                    onAddTasks = onAddTasks,
                    state = state,
                    onBanner = onBanner,
                    onJumpToDate = onJumpToDate
                )
            }
        }
    }
}

@Composable
private fun TaskDetailContent(
    task: TaskItem,
    onEdit: () -> Unit,
    onToggle: () -> Unit,
    onDelete: () -> Unit,
    onUpdate: (TaskItem) -> Unit,
    onOpenAi: (TaskItem, AiMode) -> Unit,
    onAddTasks: (List<TaskItem>) -> Unit = {},
    state: ZhaoxiState? = null,
    onBanner: (String) -> Unit = {},
    onJumpToDate: (String) -> Unit = {}
) {
    val ctx = LocalContext.current
    val openAiWithAttachments: (TaskItem, AiMode) -> Unit = { t, m ->
        if (t.attachments.isEmpty()) onOpenAi(t, m) else onOpenAi(t.copy(note = (t.note + "\n附件：" + t.attachments.joinToString("、") { java.io.File(it).name }).trim()), m)
    }
    val attachLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            runCatching {
                val dir = java.io.File(ctx.filesDir, "task_attachments").apply { mkdirs() }
                val ext = ctx.contentResolver.getType(uri)?.substringAfter("/", "jpg") ?: "jpg"
                val f = java.io.File(dir, "att_${task.id}_${System.currentTimeMillis()}.${ext.take(5)}")
                ctx.contentResolver.openInputStream(uri)?.use { input -> f.outputStream().use { input.copyTo(it) } }
                onUpdate(task.copy(attachments = task.attachments + f.absolutePath, updatedAt = System.currentTimeMillis()))
            }
        }
    }
    val fmt = remember { DateTimeFormatter.ofPattern("M月d日 HH:mm") }
    val remindText = remember(task.date, task.time, task.endTime, task.done, task.advanceRemindMins, task.itemKind) {
        val base = when {
            task.type == TaskType.REMIND -> "提醒事项 · 到点准点通知（无需打卡，不作为专注任务）"
            task.isProcessItem && task.done -> "已按结束时间自动结束，提醒已取消（进程无需勾选）"
            task.isProcessItem -> "进程 · 到点自动结束，无需勾选" + (com.zhaoxi.app.data.ProcessSchedule.endShortLabel(task)?.let { "（$it 结束）" } ?: "")
            task.done -> "已完成，提醒已取消"
            task.remindDateTime().isAfter(LocalDateTime.now()) -> "主提醒：${task.remindDateTime().format(fmt)}（${task.reminderLabel()}）"
            else -> "提醒时间已过 · ${task.reminderLabel()}"
        }
        if (task.advanceRemindMins.isEmpty() || task.done) base
        else base + "\n额外提前：" + task.advanceRemindMins.joinToString("、") { com.zhaoxi.app.data.AdvanceReminders.shortLabel(it).removePrefix("提前") } + "（共 ${task.advanceRemindMins.size + 1} 次）"
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(start = 22.dp, end = 22.dp, bottom = 22.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TypeBadge(task.type)
            Spacer(Modifier.width(8.dp))
            PillTag(text = if (task.type == TaskType.REMIND) "提醒" else if (task.isProcessItem) "进程" else "任务", background = if (task.isProcessItem) com.zhaoxi.app.ui.theme.TealSoft else PaperDeep, contentColor = if (task.isProcessItem) com.zhaoxi.app.ui.theme.Teal else InkSoft)
            Spacer(Modifier.width(6.dp))
            PillTag(
                text = when (task.source) { "mock" -> "MOCK 模拟"; "smart" -> "智能拆解"; "manual" -> "手动创建"; else -> "朝夕" },
                background = if (com.zhaoxi.app.data.MockTaskLogic.isMock(task)) Color(0xFFFFF3E0) else PaperDeep,
                contentColor = if (com.zhaoxi.app.data.MockTaskLogic.isMock(task)) Color(0xFFE65100) else InkSoft
            )
            Spacer(Modifier.weight(1f))
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(if (task.important) AmberSoft else CardWhite)
                    .border(1.dp, if (task.important) Amber else Line, CircleShape)
                    .clickable {
                        onUpdate(task.copy(important = !task.important, updatedAt = System.currentTimeMillis()))
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.Star,
                    contentDescription = AppLang.t("标记为重要日程", "Mark important"),
                    tint = if (task.important) Amber else InkSoft,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(CardWhite)
                    .border(1.dp, Line, CircleShape)
                    .clickable(onClick = onEdit),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Edit, contentDescription = "编辑", tint = Ink, modifier = Modifier.size(18.dp))
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(
            task.title,
            fontFamily = Sans,
            fontSize = 23.sp,
            lineHeight = 31.sp,
            fontWeight = FontWeight.Bold,
            color = if (task.done) InkFaint else Ink,
            textDecoration = if (task.done) TextDecoration.LineThrough else TextDecoration.None
        )
        Spacer(Modifier.height(16.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(CardWhite)
                .border(1.dp, Line.copy(alpha = 0.8f), RoundedCornerShape(24.dp))
                .padding(horizontal = 16.dp, vertical = 4.dp)
        ) {
            DetailRow(
                icon = Icons.Rounded.Schedule,
                label = "时间",
                value = "${task.localDate().longLabel()} · ${task.timeLabel()}",
                secondary = remindText,
                tint = task.type.color()
            )
            if (task.objectName != null) {
                DetailRow(
                    icon = Icons.Rounded.PersonOutline,
                    label = "对象",
                    value = task.objectName,
                    secondary = "这条事项围绕「${task.objectName}」展开",
                    tint = task.type.color()
                )
            }
            if (task.place.isNotBlank()) {
                DetailRow(
                    icon = Icons.Rounded.EventNote,
                    label = "地点",
                    value = task.place,
                    secondary = "线下地点已记录，通勤与出发提醒见下方",
                    tint = com.zhaoxi.app.ui.theme.Teal
                )
            }
            if (task.note.isNotBlank()) {
                DetailRow(
                    icon = Icons.Rounded.Notes,
                    label = "备注",
                    value = task.note,
                    secondary = null,
                    tint = Amber
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        run {
            val baseToday = remember { LocalDate.now() }
            var copyDateInput by remember(task.id) { mutableStateOf(com.zhaoxi.app.data.TaskDateCopy.defaultSuggestedDate(baseToday, task.localDate()).toString()) }
            var copyDateErr by remember(task.id) { mutableStateOf<String?>(null) }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(CardWhite)
                    .border(1.dp, Line, RoundedCornerShape(20.dp))
                    .padding(13.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("🔁 指定日期再次提醒", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink)
                Text("把这条日程复制到未来某一天（原任务保留），并跳转到那一天的日程查看。", fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, color = InkSoft)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    com.zhaoxi.app.data.TaskDateCopy.quickOptions(baseToday).forEach { (label, d) ->
                        Box(
                            Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(TealSoft)
                                .clickable { copyDateInput = d.toString(); copyDateErr = null }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) { Text(label, fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.TealStrong, maxLines = 1) }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = copyDateInput,
                        onValueChange = { copyDateInput = it.take(14); copyDateErr = null },
                        singleLine = true,
                        placeholder = { Text("如 2027-01-10", fontSize = 11.sp) },
                        modifier = Modifier.weight(1f).height(58.dp),
                        colors = fieldColors()
                    )
                    Box(
                        Modifier.clip(RoundedCornerShape(12.dp)).background(InkSolid).clickable {
                            val target = com.zhaoxi.app.data.TaskDateCopy.parseTargetDate(copyDateInput, baseToday)
                            when {
                                target == null -> copyDateErr = "日期格式不对，可填 2027-01-10 或 1月10日"
                                target.isBefore(baseToday) -> copyDateErr = "目标日期不能早于今天"
                                else -> {
                                    val copied = com.zhaoxi.app.data.TaskDateCopy.copyForDate(task, target)
                                    val st = state
                                    val hasSame = st?.data?.tasks?.any { !it.done && com.zhaoxi.app.data.ScheduleDedup.sameSlot(it, copied) } ?: false
                                    if (hasSame) {
                                        copyDateErr = null
                                        onJumpToDate(copied.date)
                                        onBanner("目标日期已有同名同时间的「${task.title}」，已为你定位过去，未重复添加")
                                    } else {
                                        if (st != null) st.addTasks(listOf(copied)) else onAddTasks(listOf(copied))
                                        copyDateErr = null
                                        onJumpToDate(copied.date)
                                        onBanner("已把「${task.title}」复制到 ${copied.date} 并跳转查看")
                                    }
                                }
                            }
                        }.padding(horizontal = 12.dp, vertical = 11.dp)
                    ) { Text("复制并跳转", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Lime, maxLines = 1) }
                }
                if (copyDateErr != null) {
                    Text(copyDateErr!!, fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = com.zhaoxi.app.ui.theme.CoralStrong)
                }
            }
        }
        if (task.place.isNotBlank() && !task.done) {
            Spacer(Modifier.height(12.dp))
            com.zhaoxi.app.ui.screens.TaskCommuteInlineCard(task = task, onAddTasks = onAddTasks)
        }
        var meetingFillOpen by remember(task.id) { mutableStateOf(false) }
        Spacer(Modifier.height(10.dp))
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(PaperDeep)
                .clickable { meetingFillOpen = true }.padding(horizontal = 13.dp, vertical = 11.dp)
        ) {
            Text("📹 截图 / 粘贴识别会议号与时间，填入本任务", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Ink)
        }
        if (meetingFillOpen) {
            com.zhaoxi.app.ui.screens.MeetingOcrSheet(
                state = state,
                onClose = { meetingFillOpen = false },
                commitOverride = { items ->
                    meetingFillOpen = false
                    val m = items.firstOrNull()
                    if (m != null) {
                        val mergedNote = listOf(task.note, m.note).filter { s -> s.isNotBlank() }.distinct().joinToString(System.lineSeparator())
                        onUpdate(task.copy(
                            date = m.date.ifBlank { task.date },
                            time = m.time ?: task.time,
                            endTime = m.endTime ?: task.endTime,
                            note = mergedNote,
                            raw = m.raw.ifBlank { task.raw }
                        ))
                        onBanner("已把识别到的会议信息填入当前任务")
                    }
                }
            )
        }
        Spacer(Modifier.height(12.dp))
        if (state != null) {
            TaskMemoryCard(task = task, state = state, onUpdateTask = onUpdate, onBanner = onBanner)
            Spacer(Modifier.height(12.dp))
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(CardWhite)
                .border(1.dp, Line.copy(alpha = 0.8f), RoundedCornerShape(24.dp))
                .padding(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("作业附件", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = InkSoft)
                Spacer(Modifier.width(8.dp))
                Text("只保存在本机 · 点文件名可打开", fontFamily = Sans, fontSize = 10.sp, color = InkFaint)
            }
            task.attachments.forEach { path ->
                val f = java.io.File(path)
                Row(
                    Modifier.fillMaxWidth().padding(top = 7.dp).clip(RoundedCornerShape(12.dp)).background(PaperDeep)
                        .clickable {
                            runCatching {
                                val uri = androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", f)
                                val mime = ctx.contentResolver.getType(uri) ?: "image/*"
                                val it = android.content.Intent(android.content.Intent.ACTION_VIEW).setDataAndType(uri, mime).addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                ctx.startActivity(android.content.Intent.createChooser(it, "打开附件"))
                            }
                        }.padding(horizontal = 10.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("📎", fontFamily = Sans, fontSize = 14.sp)
                    Spacer(Modifier.width(6.dp))
                    Text(f.name, fontFamily = Sans, fontSize = 12.sp, color = Ink, maxLines = 1, modifier = Modifier.weight(1f))
                    Text("打开 ›", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.Teal)
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.fillMaxWidth().height(40.dp).clip(RoundedCornerShape(13.dp)).background(com.zhaoxi.app.ui.theme.LimeSoft)
                    .clickable { attachLauncher.launch("image/*") },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center
            ) {
                Text("＋ 拍照 / 上传作业附件", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink)
            }
        }
        Spacer(Modifier.height(12.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(InkSolid)
                .padding(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(32.dp).clip(RoundedCornerShape(11.dp)).background(Color.White.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.AutoAwesome, null, tint = Lime, modifier = Modifier.size(16.dp))
                }
                Spacer(Modifier.width(9.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("AI 助手", fontFamily = Sans, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Text("调用你配置的 Agent API，把这件事想得更远", fontFamily = Sans, fontSize = 10.5.sp, color = Color.White.copy(alpha = 0.58f))
                }
            }
            Spacer(Modifier.height(11.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                AiActionChip("详细拆解", Icons.Rounded.AutoAwesome, Modifier.weight(1f)) { openAiWithAttachments(task, AiMode.BREAKDOWN) }
                AiActionChip("作业教学", Icons.Rounded.School, Modifier.weight(1f)) { openAiWithAttachments(task, AiMode.TEACH) }
                AiActionChip("设计计划", Icons.Rounded.EventNote, Modifier.weight(1f)) { openAiWithAttachments(task, AiMode.PLAN) }
            }
            Spacer(Modifier.height(8.dp))
            Text("仅点击时发送当前事项的标题、时间、对象与备注；API Key 只保存在本机。", fontFamily = Sans, fontSize = 9.5.sp, lineHeight = 14.sp, color = Color.White.copy(alpha = 0.46f))
        }
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (task.isProcessItem) {
                Box(
                    Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(20.dp)).background(PaperDeep).padding(horizontal = 10.dp),
                    contentAlignment = Alignment.Center
                ) { Text(if (task.done) "✓ 已按时间自动结束" else "⏱ 到点自动结束，无需勾选", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = com.zhaoxi.app.ui.theme.Teal) }
            } else {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (task.done) PaperDeep else InkSolid)
                    .clickable(onClick = onToggle)
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    if (task.done) Icons.Rounded.RestartAlt else Icons.Rounded.Check,
                    contentDescription = null,
                    tint = if (task.done) InkSolid else Lime,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    if (task.done) "恢复为待办" else "标记为已完成",
                    fontFamily = Sans,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (task.done) InkSolid else Color.White
                )
            }
            }
            Row(
                modifier = Modifier
                    .height(52.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(CoralSoft)
                    .clickable(onClick = onDelete)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = Coral, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("删除", fontFamily = Sans, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = com.zhaoxi.app.ui.theme.CoralStrong)
            }
        }
    }
}

@Composable
private fun PlaceSearchHostDummy() {}

@Composable
private fun DetailRow(
    icon: ImageVector,
    label: String,
    value: String,
    secondary: String?,
    tint: Color
) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.Top) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(PaperDeep),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
        }
        Spacer(Modifier.width(11.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(label, fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Medium, color = InkFaint)
            Spacer(Modifier.height(2.dp))
            Text(value, fontFamily = Sans, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, color = Ink)
            if (!secondary.isNullOrBlank()) {
                Spacer(Modifier.height(3.dp))
                Text(secondary, fontFamily = Sans, fontSize = 11.5.sp, lineHeight = 17.sp, color = InkSoft)
            }
        }
    }
}

@Composable
private fun AiActionChip(label: String, icon: ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier = modifier
            .height(40.dp)
            .clip(RoundedCornerShape(13.dp))
            .background(Color.White.copy(alpha = 0.10f))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(icon, null, tint = Lime, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(4.dp))
        Text(label, fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1)
    }
}

@Composable
fun TaskEditContent(
    task: TaskItem,
    onCancel: () -> Unit,
    onSave: (TaskItem) -> Unit,
    saveLabel: String = "保存修改"
) {
    var title by remember(task.id) { mutableStateOf(task.title) }
    var type by remember(task.id) { mutableStateOf(task.type) }
    var dateText by remember(task.id) { mutableStateOf(task.date) }
    var timeText by remember(task.id) { mutableStateOf(task.time ?: "") }
    var endTimeText by remember(task.id) { mutableStateOf(task.endTime ?: com.zhaoxi.app.data.ProcessSchedule.noteEndTime(task.note).orEmpty()) }
    var kindChoice by remember(task.id) { mutableStateOf(if (task.isProcessItem) "process" else "task") }
    var kindTouched by remember(task.id) { mutableStateOf(false) }
    var objectText by remember(task.id) { mutableStateOf(task.objectName ?: "") }
    var placeText by remember { mutableStateOf(task.place) }
    var noteText by remember(task.id) { mutableStateOf(task.note) }
    var advRemind by remember(task.id) { mutableStateOf(task.advanceRemindMins.toSet()) }
    var error by remember(task.id) { mutableStateOf<String?>(null) }
    val focus = LocalFocusManager.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .navigationBarsPadding()
            .padding(start = 22.dp, end = 22.dp, bottom = 22.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text("调整事项", fontFamily = Sans, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Ink)
                Text("保存后会重新计算提醒时间", fontFamily = Sans, fontSize = 11.5.sp, color = InkSoft)
            }
            CircleIconButton(Icons.Rounded.Close, "取消", onCancel, size = 36.dp)
        }
        Spacer(Modifier.height(16.dp))
        Text("标题", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = InkSoft)
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(
            value = title,
            onValueChange = { title = it.take(40) },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            singleLine = true,
            colors = fieldColors(),
            placeholder = { Text("要做什么？", fontFamily = Sans, fontSize = 14.sp, color = InkFaint) }
        )
        Spacer(Modifier.height(14.dp))
        Text("类型", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = InkSoft)
        Spacer(Modifier.height(7.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TaskType.entries.forEach { t ->
                val selected = t == type
                val c = t.color()
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (selected) c else CardWhite)
                        .border(1.dp, if (selected) c else Line, RoundedCornerShape(16.dp))
                        .clickable { type = t; if (!kindTouched) kindChoice = if (t == TaskType.MEETING || t == TaskType.EXAM) "process" else "task" },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(t.icon(), null, tint = if (selected) Color.White else c, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(
                        t.label,
                        fontFamily = Sans,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (selected) Color.White else Ink
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Text("事项性质（决定要不要手动勾选）", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = InkSoft)
        Spacer(Modifier.height(7.dp))
        val lockedProcess = !task.isDeadline && com.zhaoxi.app.data.ProcessSchedule.isForcedProcess(type, title + " " + noteText)
        androidx.compose.runtime.LaunchedEffect(lockedProcess) { if (lockedProcess && kindChoice != "process") { kindChoice = "process"; kindTouched = true } }
        val effKind = if (lockedProcess) "process" else kindChoice
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("task" to "任务 · 做完手动确认", "process" to "进程 · 到点自动结束").forEach { (k, label) ->
                val sel = effKind == k
                val enabled = !(k == "task" && lockedProcess)
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(if (sel) com.zhaoxi.app.ui.theme.TealSoft else CardWhite)
                        .border(1.dp, if (sel) com.zhaoxi.app.ui.theme.Teal else Line, RoundedCornerShape(14.dp))
                        .alpha(if (enabled) 1f else 0.45f)
                        .clickable(enabled = enabled) { kindChoice = k; kindTouched = true }.padding(vertical = 10.dp, horizontal = 6.dp),
                    contentAlignment = Alignment.Center
                ) { Text(label, fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (sel) com.zhaoxi.app.ui.theme.Teal else InkSoft) }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            if (lockedProcess) "行程类（旅游/出差/会议/考试/通勤等）固定为时间段进程：不可改为手动勾选，到结束时间自动结束。" else if (effKind == "process") "进程写清「从几点到几点」，不显示勾选完成，到结束时间自动结束并撤掉提醒。" else "只有任务、作业、工作类事项可手动勾选完成，不会因为到点就自动结束。",
            fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, color = InkSoft
        )
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(modifier = Modifier.weight(1.25f)) {
                Text("日期", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = InkSoft)
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = dateText,
                    onValueChange = { dateText = it.take(10) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    singleLine = true,
                    colors = fieldColors(),
                    placeholder = { Text("2026-12-25", fontFamily = Sans, fontSize = 13.sp, color = InkFaint) }
                )
            }
            Column(modifier = Modifier.weight(0.9f)) {
                Text(if (kindChoice == "process") "开始时间" else "时间（可空）", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = InkSoft)
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = timeText,
                    onValueChange = { timeText = it.take(5) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    singleLine = true,
                    colors = fieldColors(),
                    placeholder = { Text("全天", fontFamily = Sans, fontSize = 13.sp, color = InkFaint) }
                )
            }
        }
        if (kindChoice == "process") {
            Spacer(Modifier.height(10.dp))
            Text("结束时间（几点结束）", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = InkSoft)
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = endTimeText,
                onValueChange = { endTimeText = it.take(5) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                singleLine = true,
                colors = fieldColors(),
                placeholder = { Text("如 16:00；留空按类型默认时长", fontFamily = Sans, fontSize = 13.sp, color = InkFaint) }
            )
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(30 to "30分钟", 60 to "1小时", 120 to "2小时").forEach { (mins, lbl) ->
                    Box(
                        Modifier.clip(RoundedCornerShape(50)).background(PaperDeep).clickable {
                            val st = runCatching { LocalTime.parse(timeText.trim()) }.getOrNull() ?: LocalTime.of(14, 0)
                            endTimeText = st.plusMinutes(mins.toLong()).let { "%02d:%02d".format(it.hour, it.minute) }
                        }.padding(horizontal = 10.dp, vertical = 6.dp)
                    ) { Text("时长 $lbl", fontFamily = Sans, fontSize = 10.5.sp, color = Ink) }
                }
            }
            val pv = task.copy(time = timeText.trim().ifBlank { null }, endTime = endTimeText.trim().ifBlank { null }, itemKind = "process", isDeadline = false)
            val pvEnd = com.zhaoxi.app.data.ProcessSchedule.endShortLabel(pv)
            Text(
                if (timeText.isNotBlank() && pvEnd != null) "时间段预览：从 ${timeText.trim()} 到 $pvEnd" else "填好开始时间后，会自动显示从几点到几点",
                fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Medium, color = com.zhaoxi.app.ui.theme.Teal, modifier = Modifier.padding(top = 5.dp)
            )
        }
        Spacer(Modifier.height(14.dp))
        Text("对象（可空）", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = InkSoft)
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(
            value = objectText,
            onValueChange = { objectText = it.take(16) },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            singleLine = true,
            colors = fieldColors(),
            placeholder = { Text("人、小组或交付物", fontFamily = Sans, fontSize = 14.sp, color = InkFaint) }
        )
        Spacer(Modifier.height(14.dp))
        Text(AppLang.t("地点（线下参与 / 出行目的地，可空）", "Place (optional)"), fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = InkSoft)
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(
            value = placeText, onValueChange = { placeText = it.take(40) },
            modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), singleLine = true,
            colors = fieldColors(), placeholder = { Text("如 梧桐楼 305 / 云港站 / 澄江广场", fontFamily = Sans, fontSize = 13.sp, color = InkFaint) }
        )
        Spacer(Modifier.height(14.dp))
        Text("提前再提醒我（可多选，和主提醒叠加）", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = InkSoft)
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(15, 60, 1440).forEach { m ->
                val on = m in advRemind
                Box(
                    Modifier.weight(1f).height(36.dp).clip(RoundedCornerShape(11.dp))
                        .background(if (on) InkSolid else CardWhite)
                        .border(1.dp, if (on) InkSolid else Line, RoundedCornerShape(11.dp))
                        .clickable { advRemind = if (on) advRemind - m else advRemind + m },
                    contentAlignment = Alignment.Center
                ) { Text(com.zhaoxi.app.data.AdvanceReminders.shortLabel(m), fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (on) com.zhaoxi.app.ui.theme.Lime else InkSoft) }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(10, 30, 2880).forEach { m ->
                val on = m in advRemind
                Box(
                    Modifier.weight(1f).height(36.dp).clip(RoundedCornerShape(11.dp))
                        .background(if (on) InkSolid else CardWhite)
                        .border(1.dp, if (on) InkSolid else Line, RoundedCornerShape(11.dp))
                        .clickable { advRemind = if (on) advRemind - m else advRemind + m },
                    contentAlignment = Alignment.Center
                ) { Text(com.zhaoxi.app.data.AdvanceReminders.shortLabel(m), fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (on) com.zhaoxi.app.ui.theme.Lime else InkSoft) }
            }
        }
        Spacer(Modifier.height(14.dp))
        Text("备注（可空）", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = InkSoft)
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(
            value = noteText,
            onValueChange = { noteText = it.take(80) },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = fieldColors(),
            placeholder = { Text("补充说明", fontFamily = Sans, fontSize = 14.sp, color = InkFaint) }
        )
        if (error != null) {
            Spacer(Modifier.height(8.dp))
            Text(error!!, fontFamily = Sans, fontSize = 12.sp, color = Coral, fontWeight = FontWeight.Medium)
        }
        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(PaperDeep)
                    .clickable(onClick = onCancel),
                contentAlignment = Alignment.Center
            ) {
                Text("取消", fontFamily = Sans, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Ink)
            }
            Box(
                modifier = Modifier
                    .weight(1.4f)
                    .height(52.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(InkSolid)
                    .clickable {
                        val parsedDate = runCatching { LocalDate.parse(dateText.trim()) }.getOrNull()
                        val rawTime = timeText.trim()
                        val parsedTime = if (rawTime.isBlank()) null else runCatching {
                            val parts = rawTime.split(":")
                            LocalTime.of(parts[0].toInt(), parts[1].toInt())
                        }.getOrNull()
                        val rawEnd = endTimeText.trim()
                        val parsedEnd = if (rawEnd.isBlank()) null else runCatching {
                            val parts = rawEnd.split(":")
                            LocalTime.of(parts[0].toInt(), parts[1].toInt())
                        }.getOrNull()
                        val isProc = kindChoice == "process"
                        when {
                            title.isBlank() -> error = "标题不能为空"
                            parsedDate == null -> error = "日期格式应为 YYYY-MM-DD，例如 2026-12-25"
                            rawTime.isNotBlank() && parsedTime == null -> error = "时间格式应为 HH:mm，例如 09:30；全天请留空"
                            isProc && rawEnd.isNotBlank() && parsedEnd == null -> error = "结束时间格式应为 HH:mm，例如 16:00；按默认时长请留空"
                            else -> {
                                error = null
                                focus.clearFocus()
                                val normalizedTime = parsedTime?.let { "%02d:%02d".format(it.hour, it.minute) }
                                onSave(
                                    task.copy(
                                        title = title.trim(),
                                        place = placeText.trim(),
                                        type = type,
                                        typePhrase = if (type != task.type) null else task.typePhrase,
                                        typeReason = if (type != task.type) "手动调整为「${type.label}」" else task.typeReason,
                                        confidence = if (type != task.type) 100 else task.confidence,
                                        date = parsedDate.toString(),
                                        time = normalizedTime,
                                        isDeadline = if (normalizedTime == null || isProc) false else task.isDeadline,
                                        itemKind = if (com.zhaoxi.app.data.ProcessSchedule.isForcedProcess(type, title + " " + noteText)) com.zhaoxi.app.data.ProcessSchedule.KIND_PROCESS else kindChoice,
                                        endTime = if (isProc) parsedEnd?.let { "%02d:%02d".format(it.hour, it.minute) } else null,
                                        objectName = objectText.trim().ifBlank { null },
                                        note = noteText.trim(),
                                        advanceRemindMins = advRemind.sorted()
                                    )
                                )
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(saveLabel, fontFamily = Sans, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
            }
        }
    }
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Ink,
    unfocusedTextColor = Ink,
    focusedContainerColor = CardWhite,
    unfocusedContainerColor = CardWhite,
    focusedBorderColor = Ink,
    unfocusedBorderColor = Line,
    cursorColor = Coral,
    focusedLabelColor = Ink,
    unfocusedLabelColor = InkSoft
)
