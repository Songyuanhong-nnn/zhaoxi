package com.zhaoxi.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import com.zhaoxi.app.ui.components.Text
import com.zhaoxi.app.ui.components.blockTouches
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhaoxi.app.data.Habit
import com.zhaoxi.app.data.TaskStore
import com.zhaoxi.app.data.iso
import com.zhaoxi.app.data.zhShort
import com.zhaoxi.app.data.zhWeek
import com.zhaoxi.app.state.ZhaoxiState
import com.zhaoxi.app.ui.components.CircleIconButton
import com.zhaoxi.app.ui.components.SheetHandle
import com.zhaoxi.app.ui.theme.CardWhite
import com.zhaoxi.app.ui.theme.Coral
import com.zhaoxi.app.ui.theme.CoralSoft
import com.zhaoxi.app.ui.theme.Display
import com.zhaoxi.app.ui.theme.Ink
import com.zhaoxi.app.ui.theme.InkFaint
import com.zhaoxi.app.ui.theme.InkSoft
import com.zhaoxi.app.ui.theme.Lime
import com.zhaoxi.app.ui.theme.Line
import com.zhaoxi.app.ui.theme.Paper
import com.zhaoxi.app.ui.theme.PaperDeep
import com.zhaoxi.app.ui.theme.Sans
import com.zhaoxi.app.ui.theme.Teal
import com.zhaoxi.app.ui.theme.habitIcon
import com.zhaoxi.app.ui.theme.habitIconOptions
import com.zhaoxi.app.ui.theme.habitPalette
import kotlinx.coroutines.delay
import com.zhaoxi.app.ui.theme.parseHex
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters
import kotlin.math.roundToInt
import com.zhaoxi.app.ui.theme.InkSolid

private fun mixColor(a: Color, b: Color, t: Float): Color = Color(
    red = a.red + (b.red - a.red) * t,
    green = a.green + (b.green - a.green) * t,
    blue = a.blue + (b.blue - a.blue) * t,
    alpha = 1f
)

@Composable
fun HabitScreen(
    state: ZhaoxiState,
    onClose: () -> Unit,
    onBanner: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val today = remember { LocalDate.now() }
    val todayIso = today.iso()
    val habits = state.data.habits
    val active = habits.firstOrNull { it.id == state.data.activeHabitId } ?: habits.firstOrNull()
    var month by remember { mutableStateOf(YearMonth.from(today)) }
    var selectedIso by rememberSaveable { mutableStateOf(todayIso) }
    val selectedDate = remember(selectedIso) { runCatching { LocalDate.parse(selectedIso) }.getOrDefault(today) }
    var editorOpen by remember { mutableStateOf(false) }
    var editingHabit by remember { mutableStateOf<Habit?>(null) }
    var celebratePulse by remember { mutableIntStateOf(0) }
    LaunchedEffect(celebratePulse) {
        if (celebratePulse > 0) { delay(1050); celebratePulse = 0 }
    }

    fun moveMonth(delta: Long) {
        val target = month.plusMonths(delta)
        month = target
        val next = if (target == YearMonth.from(today)) today else target.atDay(minOf(selectedDate.dayOfMonth, target.lengthOfMonth()))
        selectedIso = next.iso()
    }

    Box(modifier.fillMaxSize().background(Paper).blockTouches()) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            // 顶部栏
            Row(
                modifier = Modifier.fillMaxWidth().height(54.dp).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircleIconButton(Icons.Rounded.ArrowBack, "返回", onClose, size = 38.dp)
                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("习惯日历", fontFamily = Sans, fontSize = 15.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                    Text("每天一点，把坚持变成看得见的日历", fontFamily = Sans, fontSize = 9.5.sp, color = InkFaint)
                }
                CircleIconButton(
                    Icons.Rounded.Add, "新建习惯", {
                        editingHabit = null
                        editorOpen = true
                    },
                    size = 38.dp, container = Lime, border = false
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 28.dp)
            ) {
                Spacer(Modifier.height(6.dp))
                // 习惯标签栏
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    habits.forEach { habit ->
                        val selected = active?.id == habit.id
                        val c = parseHex(habit.colorHex, Teal)
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (selected) InkSolid else CardWhite)
                                .border(1.dp, if (selected) InkSolid else Line, RoundedCornerShape(50))
                                .clickable {
                                    state.selectHabit(habit.id)
                                    onBanner("已切换到「${habit.name}」")
                                }
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(habitIcon(habit.iconKey), null, tint = if (selected) Lime else c, modifier = Modifier.size(15.dp))
                            Text(
                                habit.name,
                                fontFamily = Sans,
                                fontSize = 12.5.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) Color.White else Ink
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(CardWhite)
                            .border(1.dp, Ink.copy(alpha = 0.25f), RoundedCornerShape(50))
                            .clickable {
                                editingHabit = null
                                editorOpen = true
                            }
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Rounded.Add, null, tint = Coral, modifier = Modifier.size(15.dp))
                        Text("新建", fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = InkSoft)
                    }
                }
                Spacer(Modifier.height(14.dp))

                if (active == null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(30.dp))
                            .background(CardWhite)
                            .border(1.dp, Line, RoundedCornerShape(30.dp))
                            .padding(horizontal = 24.dp, vertical = 36.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("还没有习惯项目", fontFamily = Sans, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "新建一个想坚持的项目，比如学习、锻炼或早睡；它会出现在日历和桌面组件里。",
                            fontFamily = Sans,
                            fontSize = 12.5.sp,
                            lineHeight = 20.sp,
                            color = InkSoft,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(16.dp))
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(InkSolid)
                                .clickable {
                                    editingHabit = null
                                    editorOpen = true
                                }
                                .padding(horizontal = 18.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Rounded.Add, null, tint = Lime, modifier = Modifier.size(17.dp))
                            Text("新建习惯", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                        }
                    }
                } else {
                    val hColor = parseHex(active.colorHex, Teal)
                    val streak = TaskStore.habitStreak(active.records, today)
                    val best = TaskStore.habitBestStreak(active.records)
                    val monthCount = active.records.count { it.startsWith(month.toString()) }

                    // 主卡片
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .shadow(14.dp, RoundedCornerShape(30.dp), clip = false, ambientColor = hColor.copy(alpha = 0.28f), spotColor = Ink.copy(alpha = 0.22f))
                            .clip(RoundedCornerShape(30.dp))
                            .background(Brush.linearGradient(listOf(hColor, mixColor(hColor, InkSolid, 0.72f), Color(0xFF12231D))))
                    ) {
                        Canvas(Modifier.matchParentSize()) {
                            val w = size.width
                            val h = size.height
                            drawCircle(
                                brush = Brush.radialGradient(listOf(Color.White.copy(alpha = 0.22f), Color.Transparent), center = Offset(w * 0.92f, h * 0.02f), radius = w * 0.5f),
                                radius = w * 0.5f,
                                center = Offset(w * 0.92f, h * 0.02f)
                            )
                            for (i in 0..2) {
                                drawCircle(
                                    color = Color.White.copy(alpha = 0.09f - i * 0.02f),
                                    radius = w * (0.20f + i * 0.08f),
                                    center = Offset(w * 0.98f, h * 0.0f),
                                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.2.dp.toPx())
                                )
                            }
                        }
                        Column(Modifier.fillMaxWidth().padding(18.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier.size(44.dp).clip(RoundedCornerShape(15.dp)).background(Color.White.copy(alpha = 0.18f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(habitIcon(active.iconKey), null, tint = Color.White, modifier = Modifier.size(23.dp))
                                }
                                Spacer(Modifier.width(11.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(active.name, fontFamily = Sans, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                    Text(
                                        active.note.ifBlank { "每天一点，把坚持变成看得见的日历。" },
                                        fontFamily = Sans,
                                        fontSize = 11.5.sp,
                                        color = Color.White.copy(alpha = 0.72f),
                                        maxLines = 1
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.14f))
                                        .clickable {
                                            editingHabit = active
                                            editorOpen = true
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "编辑习惯", tint = Color.White, modifier = Modifier.size(17.dp))
                                }
                            }
                            Spacer(Modifier.height(18.dp))
                            Row(Modifier.fillMaxWidth()) {
                                HabitStat("当前连续", streak.toString(), "天", Modifier.weight(1f))
                                HabitStat("最长连续", best.toString(), "天", Modifier.weight(1f))
                                HabitStat("本月打卡", monthCount.toString(), "天", Modifier.weight(1f))
                                HabitStat("累计打卡", active.records.size.toString(), "天", Modifier.weight(1f))
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))

                    // 月历
                    val calShape = RoundedCornerShape(30.dp)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .shadow(8.dp, calShape, clip = false, ambientColor = Ink.copy(alpha = 0.05f), spotColor = Ink.copy(alpha = 0.07f))
                            .clip(calShape)
                            .background(CardWhite)
                            .border(1.dp, Line.copy(alpha = 0.8f), calShape)
                            .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp)) {
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text(month.monthValue.toString(), fontFamily = Display, fontSize = 28.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold, color = Ink)
                                Text(" 月", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.padding(bottom = 2.dp))
                                Text("  ${month.year}", fontFamily = Display, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = InkSoft, modifier = Modifier.padding(bottom = 3.dp, start = 2.dp))
                            }
                            Spacer(Modifier.weight(1f))
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(Paper)
                                    .clickable {
                                        month = YearMonth.from(today)
                                        selectedIso = todayIso
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text("今天", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = InkSoft)
                            }
                            Spacer(Modifier.width(6.dp))
                            CircleIconButton(Icons.Rounded.ChevronLeft, "上个月", { moveMonth(-1) }, size = 32.dp, container = Paper)
                            Spacer(Modifier.width(5.dp))
                            CircleIconButton(Icons.Rounded.ChevronRight, "下个月", { moveMonth(1) }, size = 32.dp, container = Paper)
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(Modifier.fillMaxWidth()) {
                            listOf("一", "二", "三", "四", "五", "六", "日").forEachIndexed { i, w ->
                                Text(
                                    w, modifier = Modifier.weight(1f), textAlign = TextAlign.Center,
                                    fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.SemiBold,
                                    color = if (i >= 5) Coral.copy(alpha = 0.75f) else InkFaint
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        AnimatedContent(
                            targetState = month,
                            modifier = Modifier.fillMaxWidth().height(258.dp),
                            transitionSpec = {
                                val forward = targetState > initialState
                                (slideInHorizontally(tween(250)) { if (forward) it / 3 else -it / 3 } + fadeIn(tween(220))) togetherWith
                                    (slideOutHorizontally(tween(220)) { if (forward) -it / 3 else it / 3 } + fadeOut(tween(160)))
                            },
                            label = "habitMonth"
                        ) { shown ->
                            HabitMonthGrid(
                                month = shown,
                                today = today,
                                selected = selectedDate,
                                habit = active,
                                color = hColor,
                                onSelect = { date ->
                                    selectedIso = date.iso()
                                    if (YearMonth.from(date) != month) month = YearMonth.from(date)
                                }
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Box(Modifier.size(8.dp).clip(CircleShape).background(hColor))
                            Spacer(Modifier.width(5.dp))
                            Text("已打卡", fontFamily = Sans, fontSize = 9.5.sp, color = InkSoft)
                            Spacer(Modifier.width(12.dp))
                            Box(Modifier.size(9.dp).clip(CircleShape).border(1.5.dp, hColor, CircleShape))
                            Spacer(Modifier.width(5.dp))
                            Text("今天", fontFamily = Sans, fontSize = 9.5.sp, color = InkSoft)
                            Spacer(Modifier.width(12.dp))
                            Box(Modifier.size(9.dp).clip(CircleShape).border(1.5.dp, Ink, CircleShape))
                            Spacer(Modifier.width(5.dp))
                            Text("已选中", fontFamily = Sans, fontSize = 9.5.sp, color = InkSoft)
                        }
                    }
                    Spacer(Modifier.height(12.dp))

                    // 选中日期操作条
                    val isFuture = selectedDate.isAfter(today)
                    val isChecked = selectedIso in active.records
                    val barShape = RoundedCornerShape(26.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(barShape)
                            .background(CardWhite)
                            .border(1.dp, Line.copy(alpha = 0.8f), barShape)
                            .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                when {
                                    selectedIso == todayIso -> "今天 · ${today.zhShort()} · ${today.zhWeek()}"
                                    selectedDate.year != today.year -> "${selectedDate.zhShort()} · ${selectedDate.zhWeek()} · ${selectedDate.year}"
                                    else -> "${selectedDate.zhShort()} · ${selectedDate.zhWeek()}"
                                },
                                fontFamily = Sans, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Ink
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                when {
                                    isFuture -> "未来日期暂不能打卡，先把今天过好"
                                    isChecked -> "已为「${active.name}」打卡，点击右侧可取消"
                                    else -> "在「${active.name}」的日历上写下今天的一笔"
                                },
                                fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        val btnBg by animateColorAsState(
                            when {
                                isFuture -> PaperDeep
                                isChecked -> CardWhite
                                else -> hColor
                            }, tween(220), label = "habitBtnBg"
                        )
                        Row(
                            modifier = Modifier
                                .height(44.dp)
                                .clip(RoundedCornerShape(50))
                                .background(btnBg)
                                .then(if (isChecked && !isFuture) Modifier.border(1.5.dp, hColor, RoundedCornerShape(50)) else Modifier)
                                .clickable(enabled = !isFuture) {
                                    val nowChecked = state.toggleHabitDate(active.id, selectedIso)
                                    if (nowChecked) celebratePulse++
                                    onBanner(
                                        if (nowChecked) "「${active.name}」打卡成功 · ${selectedDate.zhShort()}"
                                        else "已取消「${active.name}」${selectedDate.zhShort()} 的打卡"
                                    )
                                }
                                .padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            if (isChecked && !isFuture) {
                                Icon(Icons.Rounded.Check, null, tint = hColor, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                            }
                            Text(
                                when {
                                    isFuture -> "未到日期"
                                    isChecked -> "已打卡"
                                    else -> "打卡"
                                },
                                fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                                color = when {
                                    isFuture -> InkFaint
                                    isChecked -> hColor
                                    else -> Color.White
                                }
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "小提示：把朝夕的「习惯日历」组件放到桌面，左上角点标签就能切换项目，不用打开 App 也能每天打卡。",
                        fontFamily = Sans, fontSize = 10.8.sp, lineHeight = 17.sp, color = InkFaint
                    )
                }
            }
        }
    }

    // 打卡成功动画：圆章弹入 + 文案，约 1 秒自动收起
    AnimatedVisibility(
        visible = celebratePulse > 0 && active != null,
        enter = fadeIn(tween(140)) + scaleIn(initialScale = 0.6f, animationSpec = spring(dampingRatio = 0.55f, stiffness = 420f)),
        exit = fadeOut(tween(280)) + scaleOut(targetScale = 1.18f, animationSpec = tween(280)),
        modifier = Modifier.fillMaxSize()
    ) {
        val hc = parseHex(active?.colorHex ?: "#0E9B82", Teal)
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.clip(RoundedCornerShape(28.dp)).background(InkSolid.copy(alpha = 0.94f)).padding(horizontal = 26.dp, vertical = 20.dp)
        ) {
            Box(Modifier.size(58.dp).clip(CircleShape).background(hc), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(32.dp))
            }
            Spacer(Modifier.height(10.dp))
            Text("打卡成功", fontFamily = Sans, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Lime)
            Spacer(Modifier.height(3.dp))
            Text("「${active?.name ?: ""}」· ${selectedDate.zhShort()}", fontFamily = Sans, fontSize = 11.5.sp, color = Color.White.copy(alpha = 0.82f))
        }
        }
    }

    if (editorOpen) {
        HabitEditorSheet(
            habit = editingHabit,
            onDismiss = { editorOpen = false },
            onSave = { name, iconKey, colorHex, note, remindTime, remindBasis ->
                if (editingHabit == null) {
                    val created = state.addHabit(name, iconKey, colorHex, note, remindTime, remindBasis)
                    onBanner(if (remindTime.isBlank()) "已创建习惯「${created.name}」" else "已创建习惯「${created.name}」· ${remindBasis} $remindTime 提醒")
                } else {
                    state.updateHabit(editingHabit!!.copy(name = name, iconKey = iconKey, colorHex = colorHex, note = note, remindTime = remindTime, remindBasis = remindBasis))
                    onBanner("已更新习惯「${name.trim().ifBlank { "习惯" }}」")
                }
                editorOpen = false
            },
            onDelete = editingHabit?.let { h ->
                {
                    state.deleteHabit(h.id)
                    onBanner("已删除习惯「${h.name}」")
                    editorOpen = false
                }
            }
        )
    }
}

@Composable
private fun HabitStat(label: String, value: String, unit: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(label, fontFamily = Sans, fontSize = 9.5.sp, color = Color.White.copy(alpha = 0.58f), maxLines = 1)
        Spacer(Modifier.height(3.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, fontFamily = Display, fontSize = 24.sp, lineHeight = 25.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Text(" $unit", fontFamily = Sans, fontSize = 9.sp, color = Color.White.copy(alpha = 0.6f), modifier = Modifier.padding(bottom = 3.dp))
        }
    }
}

@Composable
private fun HabitMonthGrid(
    month: YearMonth,
    today: LocalDate,
    selected: LocalDate,
    habit: Habit,
    color: Color,
    onSelect: (LocalDate) -> Unit
) {
    val start = remember(month) { month.atDay(1).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)) }
    val cells = remember(month) { List(42) { start.plusDays(it.toLong()) } }
    Column(Modifier.fillMaxSize()) {
        for (row in 0 until 6) {
            Row(Modifier.fillMaxWidth().height(43.dp)) {
                for (col in 0 until 7) {
                    val date = cells[row * 7 + col]
                    val inMonth = YearMonth.from(date) == month
                    val checked = date.iso() in habit.records
                    val isSelected = date == selected
                    val isToday = date == today
                    val future = date.isAfter(today)
                    val scale by animateFloatAsState(if (isSelected) 1.04f else 1f, spring(0.55f, 520f), label = "habitCellScale")
                    Column(
                        modifier = Modifier.weight(1f).fillMaxSize().clip(RoundedCornerShape(12.dp)).clickable { onSelect(date) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(33.dp)
                                .scale(if (isSelected) scale else 1f)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        checked && inMonth -> color.copy(alpha = if (inMonth) 1f else 0.4f)
                                        isSelected -> PaperDeep
                                        else -> Color.Transparent
                                    }
                                )
                                .then(
                                    when {
                                        isSelected -> Modifier.border(1.8.dp, Ink, CircleShape)
                                        isToday && !checked -> Modifier.border(1.5.dp, color, CircleShape)
                                        else -> Modifier
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                date.dayOfMonth.toString(),
                                fontFamily = Display,
                                fontSize = 14.5.sp,
                                fontWeight = if (checked || isSelected || isToday) FontWeight.Bold else FontWeight.SemiBold,
                                color = when {
                                    checked && inMonth -> Color.White
                                    !inMonth -> InkFaint.copy(alpha = 0.35f)
                                    future -> InkFaint.copy(alpha = 0.55f)
                                    isSelected || isToday -> InkSolid
                                    else -> Ink
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HabitEditorSheet(
    habit: Habit?,
    onDismiss: () -> Unit,
    onSave: (name: String, iconKey: String, colorHex: String, note: String, remindTime: String, remindBasis: String) -> Unit,
    onDelete: (() -> Unit)?
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember(habit?.id) { mutableStateOf(habit?.name ?: "") }
    var note by remember(habit?.id) { mutableStateOf(habit?.note ?: "") }
    var iconKey by remember(habit?.id) { mutableStateOf(habit?.iconKey ?: "study") }
    var colorHex by remember(habit?.id) { mutableStateOf(habit?.colorHex ?: habitPalette.first()) }
    var remindTime by remember(habit?.id) { mutableStateOf(habit?.remindTime ?: "") }
    var remindBasis by remember(habit?.id) { mutableStateOf(habit?.remindBasis ?: "每天") }
    var confirmDelete by remember(habit?.id) { mutableStateOf(false) }
    val color = parseHex(colorHex, Teal)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Paper,
        shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp),
        dragHandle = { SheetHandle() }
    ) {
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
                    Text(if (habit == null) "新建习惯项目" else "编辑习惯项目", fontFamily = Sans, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Ink)
                    Text("标签会显示在习惯日历与桌面组件的左上角", fontFamily = Sans, fontSize = 11.5.sp, color = InkSoft)
                }
                CircleIconButton(Icons.Rounded.Close, "关闭", onDismiss, size = 36.dp)
            }
            Spacer(Modifier.height(16.dp))
            Text("项目名称", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = InkSoft)
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(8) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                singleLine = true,
                colors = habitFieldColors(),
                placeholder = { Text("例如：签到学习 / 运动锻炼 / 戒烟戒酒", fontFamily = Sans, fontSize = 13.sp, color = InkFaint) }
            )
            Spacer(Modifier.height(14.dp))
            Text("图标", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = InkSoft)
            Spacer(Modifier.height(7.dp))
            habitIconOptions.chunked(4).forEach { rowItems ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    rowItems.forEach { opt ->
                        val selected = iconKey == opt.key
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (selected) color else CardWhite)
                                .border(1.dp, if (selected) color else Line, RoundedCornerShape(16.dp))
                                .clickable { iconKey = opt.key }
                                .padding(vertical = 9.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(habitIcon(opt.key), null, tint = if (selected) Color.White else InkSoft, modifier = Modifier.size(19.dp))
                            Spacer(Modifier.height(3.dp))
                            Text(opt.label, fontFamily = Sans, fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold, color = if (selected) Color.White else InkSoft)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
            Spacer(Modifier.height(6.dp))
            Text("主题色", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = InkSoft)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                habitPalette.forEach { hex ->
                    val c = parseHex(hex, Teal)
                    val selected = colorHex == hex
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(c)
                            .then(if (selected) Modifier.border(2.dp, Ink, CircleShape) else Modifier)
                            .clickable { colorHex = hex },
                        contentAlignment = Alignment.Center
                    ) {
                        if (selected) Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(15.dp))
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Text("提醒依据", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = InkSoft)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("每天" to "每天", "工作日" to "周一至周五", "周末" to "周六日").forEach { (basis, desc) ->
                    val on = remindBasis == basis
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                            .background(if (on) InkSolid else CardWhite)
                            .border(1.dp, if (on) InkSolid else Line, RoundedCornerShape(14.dp))
                            .clickable { remindBasis = basis }
                            .padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(basis, fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (on) Lime else Ink)
                        Text(desc, fontFamily = Sans, fontSize = 9.sp, color = if (on) Color.White.copy(alpha = 0.75f) else InkFaint)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Text("提醒时间（选「不提醒」则不打扰）", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = InkSoft)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("" to "不提醒", "07:30" to "07:30", "12:30" to "12:30", "20:00" to "20:00", "21:30" to "21:30", "22:30" to "22:30").forEach { (t, label) ->
                    val on = remindTime == t
                    Box(
                        Modifier.weight(1f).height(34.dp).clip(RoundedCornerShape(50))
                            .background(if (on) color else CardWhite)
                            .border(1.dp, if (on) color else Line, RoundedCornerShape(50))
                            .clickable { remindTime = t },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(label, fontFamily = Sans, fontSize = if (t.isBlank()) 10.sp else 10.5.sp, fontWeight = FontWeight.Bold, color = if (on) Color.White else InkSoft)
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Text("一句提醒（可空）", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = InkSoft)
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = note,
                onValueChange = { note = it.take(40) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                singleLine = true,
                colors = habitFieldColors(),
                placeholder = { Text("例如：每天 30 分钟，先完成再完美", fontFamily = Sans, fontSize = 13.sp, color = InkFaint) }
            )
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                if (onDelete != null) {
                    Row(
                        modifier = Modifier
                            .height(52.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(CoralSoft)
                            .clickable {
                                if (confirmDelete) onDelete() else confirmDelete = true
                            }
                            .padding(horizontal = 13.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, null, tint = Coral, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (confirmDelete) "确认删除？" else "删除", fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = com.zhaoxi.app.ui.theme.CoralStrong)
                    }
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(InkSolid)
                        .clickable { onSave(name, iconKey, colorHex, note, remindTime, remindBasis) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(if (habit == null) "创建习惯" else "保存修改", fontFamily = Sans, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                }
            }
        }
    }
}

@Composable
private fun habitFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Ink,
    unfocusedTextColor = Ink,
    focusedContainerColor = CardWhite,
    unfocusedContainerColor = CardWhite,
    focusedBorderColor = Ink,
    unfocusedBorderColor = Line,
    cursorColor = Coral
)
