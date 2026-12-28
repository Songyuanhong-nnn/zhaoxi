package com.zhaoxi.app.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.fillMaxHeight
import com.zhaoxi.app.data.NewsStore
import com.zhaoxi.app.data.ReadingStore
import java.time.LocalDateTime
import java.time.Duration
import androidx.compose.material.icons.rounded.Star
import com.zhaoxi.app.ui.theme.AmberSoft
import com.zhaoxi.app.ui.theme.TealSoft

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.TrackChanges
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import com.zhaoxi.app.ui.components.Text
import com.zhaoxi.app.ui.components.tourAnchor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhaoxi.app.R
import com.zhaoxi.app.data.Badges
import com.zhaoxi.app.data.TaskItem
import com.zhaoxi.app.data.TaskType
import com.zhaoxi.app.data.TaskStore
import com.zhaoxi.app.data.iso
import com.zhaoxi.app.state.Agenda
import com.zhaoxi.app.state.ZhaoxiState
import com.zhaoxi.app.ui.components.AgendaGroupHeader
import com.zhaoxi.app.ui.components.CircleIconButton
import com.zhaoxi.app.ui.components.CourseAgendaCard
import com.zhaoxi.app.ui.components.ExamAgendaCard
import com.zhaoxi.app.ui.components.FilterPill
import com.zhaoxi.app.ui.components.PillTag
import com.zhaoxi.app.ui.components.ProgressRing
import com.zhaoxi.app.ui.components.TaskCard
import com.zhaoxi.app.ui.theme.CardWhite
import com.zhaoxi.app.ui.theme.OnLime
import com.zhaoxi.app.ui.theme.Amber
import com.zhaoxi.app.ui.AppLang
import com.zhaoxi.app.ui.theme.Coral
import com.zhaoxi.app.ui.theme.Display
import com.zhaoxi.app.ui.theme.Ink
import com.zhaoxi.app.ui.theme.InkFaint
import com.zhaoxi.app.ui.theme.InkSoft
import com.zhaoxi.app.ui.theme.Lime
import com.zhaoxi.app.ui.theme.LimeSoft
import com.zhaoxi.app.ui.theme.Line
import com.zhaoxi.app.ui.theme.Paper
import com.zhaoxi.app.ui.theme.PaperDeep
import com.zhaoxi.app.ui.theme.PastBg
import com.zhaoxi.app.ui.theme.PastFg
import com.zhaoxi.app.ui.theme.Sans
import com.zhaoxi.app.ui.theme.Sun
import com.zhaoxi.app.ui.theme.Teal
import com.zhaoxi.app.ui.theme.Violet
import com.zhaoxi.app.ui.theme.color
import com.zhaoxi.app.ui.theme.greeting
import com.zhaoxi.app.ui.theme.longLabel
import com.zhaoxi.app.ui.theme.parseHex
import com.zhaoxi.app.ui.theme.shortWeek
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters
import com.zhaoxi.app.ui.theme.InkSolid

@Composable
fun TodayScreen(
    state: ZhaoxiState,
    onOpenCapture: () -> Unit,
    onOpenWidget: () -> Unit,
    onOpenHabits: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenTask: (TaskItem) -> Unit,
    onOpenTool: (com.zhaoxi.app.data.ProjectItem) -> Unit,
    onCheckIn: () -> Unit,
    onOpenCourses: () -> Unit = {},
    onOpenNews: () -> Unit = {},
    onToggleImportant: (String) -> Unit = {},
    focusDateIso: String? = null,
    onFocusConsumed: () -> Unit = {},
    onOpenCalendar: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val today = remember { LocalDate.now() }
    val todayIso = today.iso()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val tasks = state.data.tasks
    val checkins = state.data.checkins
    val todayTasks = remember(tasks, todayIso) { tasks.filter { it.date == todayIso } }
    val doneToday = todayTasks.count { it.done }
    val totalToday = todayTasks.size
    val pendingToday = totalToday - doneToday
    val percent = if (totalToday == 0) 0 else doneToday * 100 / totalToday
    val checked = todayIso in checkins
    val streak = TaskStore.streak(checkins, today)
    val bestStreak = TaskStore.bestStreak(checkins)

    var selectedIso by rememberSaveable { mutableStateOf(todayIso) }
    val selectedDate = remember(selectedIso) { runCatching { LocalDate.parse(selectedIso) }.getOrDefault(today) }
    var filter by rememberSaveable { mutableIntStateOf(0) }

    // 健康与饮水卡片已移除（小工具里也不再塞饮水提醒）；每 30 秒刷新一次「离现在时间近」排序
    var nowTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) { kotlinx.coroutines.delay(30_000); nowTick++ }
    }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    LaunchedEffect(focusDateIso) {
        if (!focusDateIso.isNullOrBlank()) {
            selectedIso = runCatching { LocalDate.parse(focusDateIso).iso() }.getOrDefault(todayIso)
            filter = 0
            // 先完成滚动再消费 focusDateIso，避免清空 key 导致协程在 delay 中被取消
            listState.scrollToItem(2)
            onFocusConsumed()
        }
    }

    val selectedTasks = remember(tasks, selectedIso) { tasks.filter { it.date == selectedIso } }
    // v2.7.6：课表与考试按日期实时投影进来（不复制成任务），修改课程/准考证后这里立刻同步
    val dayCourses = remember(state.data.courses, state.data.termStart, state.data.periodTimes, selectedIso) {
        Agenda.coursesOn(state.data, selectedDate)
    }
    val dayExams = remember(state.data.exams, selectedIso) { Agenda.examsOn(state.data, selectedDate) }
    val dayFixedCount = dayCourses.size + dayExams.size
    val dayTotal = selectedTasks.size + dayFixedCount
    // 今日安排按紧急度排序：逾期 > 有具体时刻（按时间）> 全天；已完成的沉到底部
    val sorted = remember(selectedTasks, todayIso, nowTick) {
        com.zhaoxi.app.data.ScheduleOrdering.sortAgenda(selectedTasks, java.time.LocalDateTime.now())
    }
    val pendingCount = selectedTasks.count { !it.done }
    val doneCount = selectedTasks.size - pendingCount
    val visible = when (filter) {
        1 -> sorted.filter { !it.done }
        2 -> sorted.filter { it.done }
        else -> sorted
    }

    val animatedProgress by animateFloatAsState(
        targetValue = if (totalToday == 0) 0f else doneToday.toFloat() / totalToday,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 120f),
        label = "todayProgress"
    )

    // 候选池：默认（选中今天）取 今天及未来 未完成的任务 + 未来 7 天课程/考试投影；点周条看其它日期则看那一天
    val nowLdt = java.time.LocalDateTime.now()
    val zone = java.time.ZoneId.systemDefault()
    fun tsOf(date: LocalDate, timeStr: String?): Long? {
        val t = timeStr?.take(5)?.let { runCatching { java.time.LocalTime.parse(it) }.getOrNull() }
        return (if (t != null) java.time.LocalDateTime.of(date, t) else date.atTime(12, 0)).atZone(zone).toInstant().toEpochMilli()
    }
    val candidates = remember(state.data.tasks, state.data.courses, state.data.exams, state.data.termStart, selectedIso, nowTick) {
        val list = mutableListOf<com.zhaoxi.app.data.HighlightItem>()
        val taskPool = if (selectedIso == todayIso) tasks.filter { !it.done && it.localDate() >= today } else tasks.filter { !it.done && it.date == selectedIso }
        taskPool.forEach { t ->
            val st = com.zhaoxi.app.data.ScheduleOrdering.startDateTime(t)
            val ms = st?.atZone(zone)?.toInstant()?.toEpochMilli() ?: tsOf(t.localDate(), null)
            val endMs = st?.plusMinutes(com.zhaoxi.app.data.TaskConflictDetector.durationMinutes(t).toLong())?.atZone(zone)?.toInstant()?.toEpochMilli()
            list.add(
                com.zhaoxi.app.data.HighlightItem(
                    key = "t_${t.id}", title = t.title,
                    subtitle = "${t.localDate().monthValue}月${t.localDate().dayOfMonth}日 " + (t.time ?: "全天") + (if (t.place.isNotBlank()) " · ${t.place}" else ""),
                    typeLabel = t.type.label, startMs = ms, endMs = endMs, taskId = t.id, place = t.place, note = t.note
                )
            )
        }
        // 课程与考试投影（未来 7 天，或选中日）
        val dayOffsets = if (selectedIso == todayIso) (0..6).toList() else listOf((selectedDate.toEpochDay() - today.toEpochDay()).toInt())
        dayOffsets.forEach { off ->
            val d = today.plusDays(off.toLong())
            com.zhaoxi.app.state.Agenda.coursesOn(state.data, d).forEach { cs ->
                val stMs = tsOf(d, cs.startTime) ?: return@forEach
                val enMs = tsOf(d, cs.endTime)
                list.add(com.zhaoxi.app.data.HighlightItem("c_${cs.course.id}_${cs.date}", cs.course.name, "${d.monthValue}月${d.dayOfMonth}日 ${cs.startTime}–${cs.endTime} · ${cs.periodLabel}", "课程", stMs, enMs, place = cs.course.place))
            }
            com.zhaoxi.app.state.Agenda.examsOn(state.data, d).forEach { es ->
                val stMs = tsOf(d, es.startTime) ?: return@forEach
                val enMs = tsOf(d, es.endTime)
                list.add(com.zhaoxi.app.data.HighlightItem("e_${es.exam.id}", es.exam.subject + "考试", "${d.monthValue}月${d.dayOfMonth}日 ${es.startTime}–${es.endTime}", "考试", stMs, enMs, place = es.exam.place))
            }
        }
        list.distinctBy { it.key }
    }
    val pair = remember(candidates, nowTick) { com.zhaoxi.app.data.TodayHighlightPicker.pick(candidates, java.time.LocalDateTime.now()) }
    var manualOpenKey by remember(selectedIso) { mutableStateOf<String?>(null) }
    val nearestKey = run {
        val (p1, p2) = pair
        val nowMs = java.time.LocalDateTime.now().atZone(zone).toInstant().toEpochMilli()
        listOfNotNull(p1, p2).minByOrNull { kotlin.math.abs((it.startMs ?: nowMs) - nowMs) }?.key
    }
    val activeOpenKey = manualOpenKey ?: nearestKey

    // 生日 / 纪念日优先排在今日安排最前面（读系统日历生日 + 标题含生日/纪念的事项）
    var deviceBirthdays by remember { mutableStateOf<List<String>>(emptyList()) }
    LaunchedEffect(selectedIso) {
        deviceBirthdays = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { com.zhaoxi.app.data.DeviceCalendar.eventsOn(ctx, selectedDate).filter { it.birthday }.map { it.personName.ifBlank { it.title } } }.getOrDefault(emptyList())
        }
    }
    val memorialTitles = remember(selectedTasks, deviceBirthdays) {
        val fromTasks = selectedTasks.filter { com.zhaoxi.app.data.TodayHighlightPicker.isBirthdayOrMemorial(it.title) }.map { it.title }
        (deviceBirthdays.map { "${it} 生日" } + fromTasks).distinct()
    }
    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize().background(Paper),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 158.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "topbar") {
            Row(
                modifier = Modifier.fillMaxWidth().statusBarsPadding().height(56.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_launcher_full),
                    contentDescription = "朝夕",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(42.dp)
                        .shadow(8.dp, RoundedCornerShape(14.dp), clip = false, ambientColor = Ink.copy(alpha = 0.18f), spotColor = Ink.copy(alpha = 0.2f))
                        .clip(RoundedCornerShape(14.dp))
                )
                Spacer(Modifier.width(10.dp))
                Column {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text("朝夕", fontFamily = Display, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Ink)
                        Spacer(Modifier.width(4.dp))
                        Box(Modifier.padding(bottom = 5.dp).size(5.dp).clip(CircleShape).background(Coral))
                    }
                    Text(
                        "日拱一卒，把今天过成作品",
                        fontFamily = Sans,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 0.6.sp,
                        color = InkSoft
                    )
                }
                Spacer(Modifier.weight(1f))
                // 右上角只保留「我的」一个入口；习惯日历与桌面组件都收进「我的」，
                // 避免同一功能出现两个入口。
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(InkSolid)
                        .border(2.dp, CardWhite, CircleShape)
                        .clickable(onClick = onOpenProfile),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        state.data.name.take(1),
                        fontFamily = Sans,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = Lime
                    )
                }
            }
        }

        // 天气 + 今日目标合并成一张卡；顺序：合并卡 → 周日期 → 今日安排（新加任务第一眼可见）
        item(key = "heroWeatherMerged") {
            val mshape = RoundedCornerShape(28.dp)
            Column(
                Modifier.fillMaxWidth().clip(mshape).background(CardWhite).border(1.dp, Line, mshape).padding(10.dp)
            ) {
                WeatherCard(
                    todayTasks = todayTasks,
                    embedded = true,
                    goalSlot = {
                        Column(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(CardWhite).padding(horizontal = 10.dp, vertical = 9.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(if (totalToday == 0) "今日目标" else "$percent%", fontFamily = Display, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
                                Box(
                                    Modifier.height(30.dp).clip(RoundedCornerShape(50)).background(if (checked) PaperDeep else InkSolid)
                                        .clickable(enabled = !checked, onClick = onCheckIn).padding(horizontal = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) { Text(if (checked) "✓ 已签到" else "签到", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = if (checked) Teal else Lime) }
                            }
                            Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(50)).background(PaperDeep)) {
                                Box(Modifier.fillMaxWidth(animatedProgress.coerceIn(0f, 1f)).height(5.dp).clip(RoundedCornerShape(50)).background(Teal))
                            }
                            Text(
                                if (totalToday == 0) "完成率 — · 连续 $streak 天" else "完成 $doneToday/$totalToday · 连续签到 $streak 天",
                                fontFamily = Sans, fontSize = 9.5.sp, color = InkSoft, maxLines = 1
                            )
                        }
                    }
                )
            }
        }

        item(key = "week") {
            Box(Modifier.fillMaxWidth().tourAnchor("week")) {
                WeekStrip(
                    today = today,
                    selected = selectedDate,
                    tasks = tasks,
                    state = state,
                    onSelect = { date ->
                        selectedIso = date.iso()
                        filter = 0
                    }
                )
            }
        }

        item(key = "section") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        if (selectedIso == todayIso) "今日安排" else selectedDate.longLabel(today),
                        fontFamily = Sans, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Ink
                    )
                    Text("只展开离现在最近的一项 · 两个主卡 · 已完成不显示", fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft)
                }
                Box(
                    Modifier.clip(RoundedCornerShape(50)).background(TealSoft).clickable(onClick = onOpenCalendar)
                        .padding(horizontal = 11.dp, vertical = 7.dp)
                ) { Text("全部日程 ›", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Teal) }
            }
        }

        if (memorialTitles.isNotEmpty()) {
            item(key = "birthday_first") {
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(AmberSoft)
                        .border(1.dp, Amber.copy(alpha = 0.6f), RoundedCornerShape(22.dp)).padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    memorialTitles.take(3).forEach { bt ->
                        Text("🎂 $bt · 值得记住的日子", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink)
                    }
                }
            }
        }

        @Composable
        fun HighlightSlotCard(tag: String, subTag: String, item: com.zhaoxi.app.data.HighlightItem?, fallbackText: String) {
            val open = item != null && activeOpenKey == item.key
            val shape = RoundedCornerShape(22.dp)
            Column(
                Modifier.fillMaxWidth().clip(shape).background(if (item == null) CardWhite.copy(alpha = 0.65f) else CardWhite)
                    .border(1.dp, if (open) Teal.copy(alpha = 0.6f) else Line, shape).padding(horizontal = 14.dp, vertical = 12.dp)
                    .animateContentSize(androidx.compose.animation.core.spring(dampingRatio = 0.85f))
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(Modifier.clip(RoundedCornerShape(50)).background(if (item != null) TealSoft else PaperDeep).padding(horizontal = 8.dp, vertical = 3.dp)) {
                                Text(tag, fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Teal)
                            }
                            if (item != null) Text(item.typeLabel, fontFamily = Sans, fontSize = 10.sp, color = InkFaint)
                        }
                        Spacer(Modifier.height(5.dp))
                        Text(item?.title ?: fallbackText, fontFamily = Sans, fontSize = if (item != null) 15.sp else 12.5.sp, fontWeight = FontWeight.Bold, color = if (item != null) Ink else InkFaint, maxLines = 2)
                        if (item != null) Text(item.subtitle, fontFamily = Sans, fontSize = 11.sp, color = InkSoft, modifier = Modifier.padding(top = 2.dp))
                    }
                    if (item != null) {
                        Text(if (open) "收起 ∧" else "展开 ∨", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Teal,
                            modifier = Modifier.clickable { manualOpenKey = if (open) "__none__" else item.key }.padding(6.dp))
                    }
                }
                if (item != null && open) {
                    Spacer(Modifier.height(8.dp))
                    if (item.note.isNotBlank()) Text("备注：" + item.note, fontFamily = Sans, fontSize = 11.sp, lineHeight = 16.sp, color = InkSoft)
                    if (item.place.isNotBlank()) Text("地点：" + item.place, fontFamily = Sans, fontSize = 11.sp, color = Teal, modifier = Modifier.padding(top = 2.dp))
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (item.taskId != null) {
                            val tk = tasks.firstOrNull { it.id == item.taskId }
                            if (tk != null) {
                                Box(Modifier.clip(RoundedCornerShape(50)).background(Lime).clickable { state.toggleTask(tk.id); manualOpenKey = "__none__" }.padding(horizontal = 11.dp, vertical = 6.dp)) {
                                    Text("标记完成", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = OnLime)
                                }
                                Box(Modifier.clip(RoundedCornerShape(50)).background(PaperDeep).clickable { onOpenTask(tk) }.padding(horizontal = 11.dp, vertical = 6.dp)) {
                                    Text("详情 / 通勤", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                                }
                            }
                        } else {
                            Box(Modifier.clip(RoundedCornerShape(50)).background(PaperDeep).clickable { onOpenCourses() }.padding(horizontal = 11.dp, vertical = 6.dp)) {
                                Text("查看课表与考试", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                            }
                        }
                    }
                }
            }
        }

        item(key = "highlightProcess") {
            HighlightSlotCard("最近进程", pair.first, "近期没有进行中的进程", activeOpenKey, onOpenChange = { manualOpenKey = it }, tasks = tasks, onToggleTask = { state.toggleTask(it) }, onOpenTaskDetail = onOpenTask, onOpenCourses = onOpenCourses)
        }
        item(key = "highlightTask") {
            HighlightSlotCard("最近安排", pair.second, "暂时没有临近安排，点右上角去拆解或日历添加", activeOpenKey, onOpenChange = { manualOpenKey = it }, tasks = tasks, onToggleTask = { state.toggleTask(it) }, onOpenTaskDetail = onOpenTask, onOpenCourses = onOpenCourses)
        }

        // 最底部三合一折叠：健康与饮水 + 每日英语 + 今晚吃什么（默认收起，可展开/收纳）
        item(key = "lifeTripleFold") {
            var open by remember { mutableStateOf(false) }
            val shape = RoundedCornerShape(24.dp)
            Column(Modifier.fillMaxWidth().clip(shape).background(CardWhite).border(1.dp, Line, shape).padding(horizontal = 14.dp, vertical = 11.dp).animateContentSize()) {
                Row(Modifier.fillMaxWidth().clickable { open = !open }, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("🌿 生活小卡（三块合一）", fontFamily = Sans, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                        Text("健康与饮水 · 每日英语 · 今晚吃什么（点击展开）", fontFamily = Sans, fontSize = 10.sp, color = InkSoft)
                    }
                    Text(if (open) "收起 ∧" else "展开 ∨", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Teal)
                }
                AnimatedVisibility(visible = open, enter = fadeIn(tween(200)) + androidx.compose.animation.expandVertically(tween(240)), exit = androidx.compose.animation.fadeOut(tween(150)) + androidx.compose.animation.shrinkVertically(tween(180))) {
                    Column(Modifier.fillMaxWidth().padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            TodayNewsCard(onOpen = onOpenNews, modifier = Modifier.weight(1f), compact = true)
                            DinnerTonightCard(modifier = Modifier.weight(1f), compact = true)
                        }
                        HealthCard(state = state)
                    }
                }
            }
        }

        // 按档案推荐的新闻与实用知识
        item(key = "dailyFeed") {
            DailyFeedCard(profile = state.data.profile)
        }


    }
}

@Composable
private fun ImportantScheduleCard(tasks: List<TaskItem>, onOpenTask: (TaskItem) -> Unit) {
    val now = LocalDateTime.now()
    val cur = com.zhaoxi.app.data.SchedulePriority.current(tasks, now) ?: return
    val items = com.zhaoxi.app.data.SchedulePriority.candidates(tasks, now)
    val t = cur.task
    val start = cur.start
    val end = cur.end
    val remainMin = Duration.between(now, start).toMinutes()
    val elapsedMin = Duration.between(start, now).toMinutes().coerceIn(0L, 60L)
    val countdownText = when {
        remainMin >= 24 * 60 -> AppLang.t("还有 ${remainMin / (24 * 60)} 天", "${remainMin / (24 * 60)} days left")
        remainMin >= 60 -> AppLang.t("还有 ${remainMin / 60} 小时", "${remainMin / 60} h left")
        else -> AppLang.t("还有 ${maxOf(1L, remainMin)} 分钟", "${maxOf(1L, remainMin)} min left")
    }
    val ongoingNow = cur.ongoing
    val fraction = if (ongoingNow) (elapsedMin / 60f).coerceIn(0f, 1f)
        else (1f - remainMin / (7f * 24f * 60f)).coerceIn(0f, 1f)
    val shape = RoundedCornerShape(26.dp)
    Column(
        modifier = Modifier.fillMaxWidth().clip(shape).background(CardWhite)
            .border(1.dp, Amber.copy(alpha = 0.55f), shape)
            .clickable { onOpenTask(t) }
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                modifier = Modifier.clip(RoundedCornerShape(50)).background(AmberSoft).padding(horizontal = 9.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Star, null, tint = Amber, modifier = Modifier.size(12.dp))
                Spacer(Modifier.width(3.dp))
                Text(AppLang.t("重要日程", "Important"), fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Ink)
            }
            Spacer(Modifier.weight(1f))
            Text(AppLang.t("共 ${items.size} 项 · 优先显示 1 项", "${items.size} total · showing 1"), fontFamily = Sans, fontSize = 9.5.sp, color = InkFaint)
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(t.title, fontFamily = Sans, fontSize = 16.5.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold, color = Ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(3.dp))
                Text(
                    "${t.localDate().longLabel()} · ${t.time ?: AppLang.t("全天", "All day")}",
                    fontFamily = Sans, fontSize = 11.sp, color = InkSoft
                )
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    if (ongoingNow) AppLang.t("进行中", "Ongoing") else countdownText,
                    fontFamily = Display, fontSize = 17.sp, fontWeight = FontWeight.Bold,
                    color = if (ongoingNow) Teal else Amber
                )
                if (ongoingNow) {
                    Text(
                        AppLang.t("还剩 ${60 - elapsedMin} 分钟", "${60 - elapsedMin} min to go"),
                        fontFamily = Sans, fontSize = 9.5.sp, color = InkSoft
                    )
                }
            }
        }
        Spacer(Modifier.height(9.dp))
        Box(Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(50)).background(PaperDeep)) {
            Box(
                Modifier.fillMaxWidth(fraction).height(7.dp).clip(RoundedCornerShape(50))
                    .background(if (ongoingNow) Teal else Amber)
            )
        }
        Spacer(Modifier.height(5.dp))
        Text(
            if (ongoingNow) AppLang.t("已进行 ${elapsedMin * 100 / 60}% · 预计 ${end.toLocalTime().toString().take(5)} 结束", "${elapsedMin * 100 / 60}% done · ends ${end.toLocalTime().toString().take(5)}")
            else AppLang.t("距开始还有 ${if (remainMin >= 60) "${remainMin / 60} 小时 ${remainMin % 60} 分" else "${maxOf(1L, remainMin)} 分钟"} · 点开查看或修改", "Starts in ${remainMin / 60}h ${remainMin % 60}m · tap to view or edit"),
            fontFamily = Sans, fontSize = 10.sp, color = InkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun TodayNewsCard(onOpen: () -> Unit, modifier: Modifier = Modifier, compact: Boolean = false) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val day = ReadingStore.day(ctx)
    val art = remember { NewsStore.today(ctx) }
    val shape = RoundedCornerShape(if (compact) 20.dp else 22.dp)
    if (compact) {
        Column(
            modifier.fillMaxWidth().heightIn(min = 96.dp).clip(shape).background(CardWhite)
                .border(1.dp, Line.copy(alpha = 0.8f), shape).clickable(onClick = onOpen).padding(11.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("📰", fontFamily = Sans, fontSize = 17.sp)
                Spacer(Modifier.width(5.dp))
                Text(AppLang.t("每日英语", "Daily English"), fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(4.dp))
            Text(art?.let { "${it.level} · ${it.title}" } ?: "今日短文", fontFamily = Sans, fontSize = 9.5.sp, color = InkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(6.dp))
            Box(Modifier.clip(RoundedCornerShape(50)).background(if (day.news) TealSoft else PaperDeep).padding(horizontal = 9.dp, vertical = 4.dp)) {
                Text(if (day.news) AppLang.t("已打卡 ✓", "Done ✓") else AppLang.t("读 +5 工分", "Read +5"), fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (day.news) Teal else InkSoft)
            }
        }
    } else {
        Row(
            modifier.fillMaxWidth().clip(shape).background(CardWhite)
                .border(1.dp, Line.copy(alpha = 0.8f), shape).clickable(onClick = onOpen).padding(horizontal = 13.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(38.dp).clip(RoundedCornerShape(13.dp)).background(PaperDeep), contentAlignment = Alignment.Center) { Text("📰", fontFamily = Sans, fontSize = 18.sp) }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(AppLang.t("每日英语新闻", "Daily English News"), fontFamily = Sans, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                Text(art?.let { "${it.level} · ${it.title}" } ?: "今日短文", fontFamily = Sans, fontSize = 10.sp, color = InkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(if (day.news) "已打卡 ✓" else "读 +5 工分", fontFamily = Sans, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = Teal)
        }
    }
}

@Composable
private fun WeatherCard(todayTasks: List<TaskItem> = emptyList(), embedded: Boolean = false, goalSlot: (@Composable () -> Unit)? = null) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var bundle by remember { mutableStateOf(com.zhaoxi.app.weather.WeatherService.cached(context)) }
    var loading by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var showCityPicker by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }

    suspend fun load() {
        loading = true
        failed = false
        val r = com.zhaoxi.app.weather.WeatherService.fetch(context)
        r.onSuccess { bundle = it }.onFailure { failed = true }
        loading = false
    }

    LaunchedEffect(retry) {
        if (bundle == null) load()
    }

    val shape = RoundedCornerShape(26.dp)
    val outerModifier = if (embedded) Modifier.fillMaxWidth() else Modifier
        .fillMaxWidth()
        .clip(shape)
        .background(CardWhite)
        .border(1.dp, Line.copy(alpha = 0.8f), shape)
        .padding(horizontal = 15.dp, vertical = 13.dp)
    var cushionExplain by remember { mutableStateOf(false) }
    Column(modifier = outerModifier) {
        if (bundle == null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("天气与穿搭", fontFamily = Sans, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                Spacer(Modifier.weight(1f))
                Text(
                    when {
                        loading -> "正在获取…"
                        failed -> "暂时拿不到，点这里重试"
                        else -> "点这里加载"
                    },
                    fontFamily = Sans, fontSize = 11.sp, color = InkSoft,
                    modifier = Modifier.clickable { if (!loading) retry++ }
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "开启后会显示今天穿什么、要不要带伞。数据来自 Open-Meteo，不采集定位。",
                fontFamily = Sans, fontSize = 11.sp, lineHeight = 17.sp, color = InkFaint
            )
            Spacer(Modifier.height(10.dp))
            Box(
                modifier = Modifier.clip(RoundedCornerShape(50)).background(InkSolid).clickable { showCityPicker = true }
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Text("选择城市", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
            }
        } else {
            val b = bundle!!
            val advice = remember(b) { com.zhaoxi.app.weather.WeatherService.advise(b) }
            if (goalSlot != null) {
                // 明确主体视觉：渐变主背景 + 大号天气图标与温度 + 右侧今日目标完成率与签到
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                        .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(TealSoft, LimeSoft)))
                        .padding(horizontal = 13.dp, vertical = 13.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(b.now.icon, fontSize = 42.sp)
                        Spacer(Modifier.width(9.dp))
                        Column {
                            Text("${b.now.temp}°", fontFamily = Display, fontSize = 36.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold, color = Ink)
                            Text("${AppLang.tr(b.now.text)} · ${AppLang.tr(b.city)}", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Ink)
                            Text("体感 ${b.now.feels}° · ${b.today.min}°/${b.today.max}° · 换城市", fontFamily = Sans, fontSize = 9.5.sp, color = Teal,
                                modifier = Modifier.clickable { showCityPicker = true }.padding(top = 2.dp))
                        }
                        Spacer(Modifier.width(10.dp))
                        Box(Modifier.weight(1f)) { goalSlot.invoke() }
                    }
                }
            } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(b.now.icon, fontSize = 26.sp)
                Spacer(Modifier.width(9.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text("${b.now.temp}°", fontFamily = Display, fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Ink)
                        Text(
                            " ${AppLang.tr(b.now.text)} · ${AppLang.t("体感", "Feels like")} ${b.now.feels}°",
                            fontFamily = Sans, fontSize = 11.5.sp, color = InkSoft,
                            modifier = Modifier.padding(bottom = 4.dp)
                        )
                    }
                    Text(
                        "${AppLang.tr(b.city)} · ${b.today.min}° / ${b.today.max}°",
                        fontFamily = Sans, fontSize = 10.5.sp, color = InkFaint
                    )
                }
                Box(
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(Paper).clickable { showCityPicker = true }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text("换城市", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = InkSoft)
                }
            }
            }
            Spacer(Modifier.height(11.dp))
            // v2.9.0：三张结果卡统一高度，且去掉重复的「今天穿什么」单行（穿搭与带伞只出现一次）
            val cushion = remember(b) { com.zhaoxi.app.weather.WeatherService.cushion(b) }
            val cushionTint = when (cushion.level) {
                com.zhaoxi.app.weather.CushionLevel.DAMP -> Coral
                com.zhaoxi.app.weather.CushionLevel.SLIGHT -> Amber
                else -> Teal
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    Triple(AppLang.t("穿搭", "Outfit"), advice.headline, Ink),
                    Triple(AppLang.t("带伞", "Umbrella"), if (advice.umbrellaNeeded) AppLang.t("要带伞", "Take one") else AppLang.t("不用带", "Not needed"), if (advice.umbrellaNeeded) Coral else Teal),
                    Triple(AppLang.t("坐垫 ?", "Cushion ?"), AppLang.t(cushion.title, when (cushion.level) {
                        com.zhaoxi.app.weather.CushionLevel.DAMP -> "Likely damp"
                        com.zhaoxi.app.weather.CushionLevel.SLIGHT -> "A bit damp"
                        else -> "Dry"
                    }), cushionTint)
                ).forEach { (label, value, tint) ->
                    Column(
                        Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(14.dp)).background(if (label.startsWith("坐垫") && cushionExplain) TealSoft else Paper)
                            .then(if (label.startsWith("坐垫")) Modifier.clickable { cushionExplain = !cushionExplain } else Modifier)
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(label, fontFamily = Sans, fontSize = 9.sp, color = InkFaint)
                        Spacer(Modifier.height(3.dp))
                        Text(value, fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = tint, lineHeight = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            // 坐垫说明（解释清楚到底指什么）：只针对「坐垫」卡片触发
            if (cushionExplain) {
                Spacer(Modifier.height(8.dp))
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(TealSoft).padding(horizontal = 10.dp, vertical = 8.dp)) {
                    Text(
                        "「坐垫」是什么：它不是天气指标，而是「户外石凳 / 自行车座垫会不会又冷又潮」的提醒。冬天或雨后骑单车、电动车，或坐公园石凳、操场看台时，容易冻屁股或裤子沾潮，提示你带个垫子隔凉防潮；不需要买也不用天天用。",
                        fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 16.sp, color = Ink
                    )
                }
            }
                val placedCount = todayTasks.count { !it.done && it.place.isNotBlank() }
                if (placedCount > 0 && !embedded) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "🧭 顺路提醒：今天还有 $placedCount 个线下地点安排" + (if (advice.umbrellaNeeded) "，出门记得带伞，路上多留 10–15 分钟。" else "，点开任务卡片可一键算通勤并写好出发提醒。"),
                        fontFamily = Sans, fontSize = 10.sp, lineHeight = 15.sp, color = Teal
                    )
                }
        }
    }

    if (showCityPicker) {
        val scope = androidx.compose.runtime.rememberCoroutineScope()
        var query by remember { mutableStateOf("") }
        var results by remember { mutableStateOf<List<com.zhaoxi.app.weather.CityInfo>>(emptyList()) }
        var searching by remember { mutableStateOf(false) }
        var msg by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCityPicker = false },
            containerColor = CardWhite,
            shape = RoundedCornerShape(28.dp),
            title = { Text(AppLang.t("选择城市（国内 / 国外）", "City (China / worldwide)"), fontFamily = Sans, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink) },
            text = {
                Column {
                    var locating by remember { mutableStateOf(false) }
                    // v2.9.0：自动定位（IP 定位到城市后再用 Open-Meteo 补坐标，覆盖全国城市）
                    Row(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(InkSolid).clickable(enabled = !locating) {
                            locating = true
                            scope.launch {
                                val ci = com.zhaoxi.app.weather.WeatherService.locateByIp()
                                locating = false
                                if (ci != null) {
                                    com.zhaoxi.app.weather.WeatherService.saveCityInfo(context, ci)
                                    showCityPicker = false; bundle = null; failed = false; retry++
                                } else msg = AppLang.t("自动定位失败，请直接搜索城市名", "Auto-locate failed — search the city instead")
                            }
                        }.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Text(if (locating) AppLang.t("正在定位…", "Locating…") else AppLang.t("📍 自动定位到我的城市", "📍 Auto-locate my city"), fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Lime)
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        androidx.compose.material3.OutlinedTextField(
                            value = query, onValueChange = { query = it.take(28) }, singleLine = true,
                            modifier = Modifier.weight(1f),
                            placeholder = { Text(AppLang.t("任意城市 / 县，如 淮安 / 苏州 / Paris", "Any city, e.g. Huai'an / Suzhou / Paris"), fontFamily = Sans, fontSize = 10.5.sp, color = InkFaint) },
                            textStyle = androidx.compose.ui.text.TextStyle(fontFamily = Sans, fontSize = 12.5.sp, color = Ink),
                            shape = RoundedCornerShape(14.dp),
                            colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Ink, unfocusedBorderColor = Line,
                                focusedContainerColor = Paper, unfocusedContainerColor = Paper, cursorColor = Coral
                            )
                        )
                        Box(
                            Modifier.clip(RoundedCornerShape(50)).background(InkSolid).clickable {
                                if (query.isBlank()) { msg = AppLang.t("先输入城市名", "Type a city first") }
                                else {
                                    searching = true; msg = ""
                                    scope.launch {
                                        results = com.zhaoxi.app.weather.WeatherService.searchCity(query)
                                        searching = false
                                        if (results.isEmpty()) msg = AppLang.t("没找到，换个写法试试", "Not found — try another spelling")
                                    }
                                }
                            }.padding(horizontal = 12.dp, vertical = 9.dp)
                        ) { Text(if (searching) "…" else AppLang.t("搜索", "Search"), fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Lime) }
                    }
                    if (msg.isNotBlank()) {
                        Spacer(Modifier.height(4.dp)); Text(msg, fontFamily = Sans, fontSize = 10.sp, color = Coral)
                    }
                    if (results.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text(AppLang.t("搜索结果（点一下即切换）", "Results (tap to switch)"), fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = InkSoft)
                        androidx.compose.foundation.lazy.LazyColumn(modifier = Modifier.height(150.dp)) {
                            items(results.size) { idx ->
                                val ci = results[idx]
                                Box(
                                    Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(12.dp)).background(Paper)
                                        .clickable {
                                            com.zhaoxi.app.weather.WeatherService.saveCityInfo(context, ci)
                                            showCityPicker = false; bundle = null; failed = false; retry++
                                        }.padding(horizontal = 10.dp, vertical = 8.dp)
                                ) {
                                    Text(ci.label, fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Ink)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(AppLang.t("国外 / 常用城市（点一下即切）", "Worldwide & popular cities"), fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = InkSoft)
                    Spacer(Modifier.height(5.dp))
                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        com.zhaoxi.app.weather.WeatherService.presetCities().forEach { ci ->
                            val sel = com.zhaoxi.app.weather.WeatherService.savedCity(context) == ci.name
                            Box(
                                modifier = Modifier.clip(RoundedCornerShape(50))
                                    .background(if (sel) InkSolid else PaperDeep)
                                    .clickable {
                                        com.zhaoxi.app.weather.WeatherService.saveCityInfo(context, ci)
                                        showCityPicker = false; bundle = null; failed = false; retry++
                                    }.padding(horizontal = 10.dp, vertical = 6.dp)
                            ) { Text(if (AppLang.code == "en") ci.name else ci.label.takeIf { it != ci.name }?.let { ci.name + " · " + it.substringAfter(" · ") } ?: ci.name, fontFamily = Sans, fontSize = 10.sp, fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium, color = if (sel) Lime else InkSoft) }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(AppLang.t("常用城市", "Popular cities"), fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = InkSoft)
                    Spacer(Modifier.height(5.dp))
                    androidx.compose.foundation.lazy.LazyColumn(modifier = Modifier.height(190.dp)) {
                        items(com.zhaoxi.app.weather.WeatherService.cityNames().chunked(3).size) { rowIdx ->
                            val row = com.zhaoxi.app.weather.WeatherService.cityNames().chunked(3)[rowIdx]
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                row.forEach { city ->
                                    val sel = com.zhaoxi.app.weather.WeatherService.savedCity(context) == city
                                    Box(
                                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(50))
                                            .background(if (sel) InkSolid else PaperDeep)
                                            .clickable {
                                                com.zhaoxi.app.weather.WeatherService.saveCity(context, city)
                                                showCityPicker = false; bundle = null; failed = false; retry++
                                            }.padding(vertical = 7.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(city, fontFamily = Sans, fontSize = 11.sp, fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium, color = if (sel) Lime else InkSoft)
                                    }
                                }
                                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                            Spacer(Modifier.height(5.dp))
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                Box(modifier = Modifier.clip(RoundedCornerShape(50)).clickable { showCityPicker = false }.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Text(AppLang.t("关闭", "Close"), fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = InkSoft)
                }
            }
        )
    }
}

@Composable
private fun CushionMetric(label: String, value: String, hint: String, tint: Color, modifier: Modifier = Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(12.dp)).background(CardWhite.copy(alpha = 0.75f)).padding(vertical = 7.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(label, fontFamily = Sans, fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = InkFaint, maxLines = 1)
        Spacer(Modifier.height(1.dp))
        Text(value, fontFamily = Display, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = tint, maxLines = 1)
        Text(hint, fontFamily = Sans, fontSize = 7.6.sp, color = InkFaint, maxLines = 1)
    }
}

@Composable
private fun HeroCard(
    name: String,
    greetingText: String,
    today: LocalDate,
    done: Int,
    total: Int,
    pending: Int,
    percent: Int,
    animatedProgress: Float,
    checked: Boolean,
    streak: Int,
    bestStreak: Int,
    onCheckIn: () -> Unit,
    makeupVisible: Boolean = false,
    makeupReady: Boolean = false,
    onMakeup: () -> Unit = {}
) {
    // v2.13：只承担「签到 + 完成率」的扁平横条（约 90dp，不再占首屏 276dp）
    val shape = RoundedCornerShape(22.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(InkSolid).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if (AppLang.code == "en") "$greetingText${if (name.isNotBlank()) ", $name" else ""}" else "$greetingText${if (name.isNotBlank()) "，$name" else ""}",
                    fontFamily = Sans, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    if (total == 0) AppLang.t("今日目标 · 完成率 —（还没有今日任务）", "Completion —") else AppLang.t("完成 $done/$total · 完成率 $percent% · 连续签到 $streak 天", "$done/$total · $percent% · streak $streak"),
                    fontFamily = Sans, fontSize = 10.5.sp, color = Lime
                )
            }
            Spacer(Modifier.width(8.dp))
            if (makeupVisible && makeupReady) {
                Text("补签-8", fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Lime, modifier = Modifier.clickable(onClick = onMakeup).padding(6.dp))
            }
            Box(
                Modifier.height(34.dp).clip(RoundedCornerShape(50)).background(if (checked) Color.White.copy(alpha = 0.12f) else Lime)
                    .then(if (checked) Modifier.border(1.dp, Lime.copy(alpha = 0.6f), RoundedCornerShape(50)) else Modifier)
                    .clickable(enabled = !checked, onClick = onCheckIn).padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(if (checked) "✓ 已签到" else "签到 +10", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = if (checked) Lime else OnLime)
            }
        }
        Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.14f))) {
            Box(Modifier.fillMaxWidth(animatedProgress.coerceIn(0f, 1f)).height(5.dp).clip(RoundedCornerShape(50)).background(Lime))
        }
    }
}

@Composable
private fun WeekStrip(
    today: LocalDate,
    selected: LocalDate,
    tasks: List<TaskItem>,
    state: ZhaoxiState,
    onSelect: (LocalDate) -> Unit
) {
    var weekOffset by rememberSaveable { mutableIntStateOf(0) }
    val baseMonday = remember(today) { today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)) }
    val weekStart = remember(baseMonday, weekOffset) { baseMonday.plusWeeks(weekOffset.toLong()) }
    val weekEnd = remember(weekStart) { weekStart.plusDays(6) }
    val shape = RoundedCornerShape(28.dp)
    val byDate = remember(tasks) { tasks.groupBy { it.date } }
    // 课表 / 考试的圆点：与任务类型圆点并列显示（课表 Violet、考试 Exam 色）
    val fixedDots = remember(state.data.courses, state.data.exams, state.data.termStart, state.data.periodTimes, weekStart) {
        val out = mutableMapOf<String, List<Color>>()
        for (i in 0..6) {
            val d = weekStart.plusDays(i.toLong())
            val cs = Agenda.coursesOn(state.data, d).isNotEmpty()
            val es = Agenda.examsOn(state.data, d).isNotEmpty()
            if (cs || es) out[d.iso()] = listOfNotNull(if (cs) Violet else null, if (es) TaskType.EXAM.color() else null)
        }
        out
    }
    // v2.5.4：跟手拖动 + 松手吸附 / 切周滑入（原来是松手才硬切）
    val dragX = remember { androidx.compose.animation.core.Animatable(0f) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(8.dp, shape, clip = false, ambientColor = Ink.copy(alpha = 0.04f), spotColor = Ink.copy(alpha = 0.06f))
            .clip(shape)
            .background(CardWhite)
            .border(1.dp, Line.copy(alpha = 0.75f), shape)
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { scope.launch { dragX.stop() } },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        scope.launch { dragX.snapTo((dragX.value + dragAmount).coerceIn(-130f, 130f)) }
                    },
                    onDragEnd = {
                        scope.launch {
                            val v = dragX.value
                            when {
                                v <= -56f -> {
                                    dragX.animateTo(-56f, tween(90))
                                    weekOffset += 1
                                    dragX.snapTo(22f)
                                    dragX.animateTo(0f, tween(230))
                                }
                                v >= 56f -> {
                                    dragX.animateTo(56f, tween(90))
                                    weekOffset -= 1
                                    dragX.snapTo(-22f)
                                    dragX.animateTo(0f, tween(230))
                                }
                                else -> dragX.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow))
                            }
                        }
                    },
                    onDragCancel = { scope.launch { dragX.animateTo(0f, tween(160)) } }
                )
            }
            .padding(horizontal = 6.dp, vertical = 11.dp)
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${weekStart.monthValue}月${weekStart.dayOfMonth}日 - ${weekEnd.monthValue}月${weekEnd.dayOfMonth}日",
                fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = InkSoft
            )
            Spacer(Modifier.weight(1f))
            Text(
                AppLang.t("周概览 · 左右滑切周 · 点一天看当天", "Week · swipe · tap a day"),
                fontFamily = Sans, fontSize = 9.sp, color = InkFaint
            )
            if (weekOffset != 0) {
                Spacer(Modifier.width(6.dp))
                Box(
                    Modifier.clip(RoundedCornerShape(50)).background(Lime).clickable { weekOffset = 0 }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(AppLang.t("回本周", "This week"), fontFamily = Sans, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = OnLime)
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth().graphicsLayer {
                translationX = dragX.value
                alpha = 1f - (kotlin.math.abs(dragX.value) / 130f) * 0.35f
            }
        ) {
            for (i in 0..6) {
                val date = weekStart.plusDays(i.toLong())
                val isSelected = date == selected
                val isToday = date == today
                val isPast = date.isBefore(today)
                val dayTasks = byDate[date.iso()].orEmpty()
                val dotColors = (dayTasks.map { it.type }.distinct().take(3).map { it.color() } + fixedDots[date.iso()].orEmpty()).distinct().take(4)
                val bg by animateColorAsState(
                    when {
                        isSelected -> InkSolid
                        isToday -> Lime
                        isPast -> PastBg
                        else -> Color.Transparent
                    },
                    tween(220), label = "dayBg"
                )
                val numberColor by animateColorAsState(
                    when {
                        isSelected -> Color.White
                        isToday -> InkSolid
                        isPast -> PastFg
                        else -> Ink
                    },
                    tween(220), label = "dayText"
                )
                val labelColor = when {
                    isToday -> Coral
                    isPast -> PastFg
                    else -> InkFaint
                }
                val scale by animateFloatAsState(
                    if (isSelected) 1f else 0.94f,
                    spring(dampingRatio = 0.55f, stiffness = 520f),
                    label = "dayScale"
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(18.dp))
                        .clickable { onSelect(date) }
                        .padding(vertical = 3.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        if (isToday) AppLang.t("今天", "Today") else if (AppLang.code == "en") listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")[date.dayOfWeek.value - 1] else date.shortWeek(),
                        fontFamily = Sans,
                        fontSize = 10.sp,
                        fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium,
                        color = labelColor
                    )
                    Spacer(Modifier.height(5.dp))
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .scale(scale)
                            .clip(CircleShape)
                            .background(bg),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            date.dayOfMonth.toString(),
                            fontFamily = Display,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = numberColor
                        )
                    }
                    Spacer(Modifier.height(5.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (dotColors.isEmpty()) {
                            Box(Modifier.size(4.dp))
                        } else {
                            dotColors.forEach { c ->
                                Box(Modifier.size(4.dp).clip(CircleShape).background(c))
                            }
                        }
                    }
                }
            }
        }
    }
}

/** v2.4：健康与饮水 —— 体征（手表/手环或手动）+ 每日饮水与提醒。 */
@Composable
private fun HealthCard(state: ZhaoxiState) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val h = state.data.health
    val todayIso = LocalDate.now().iso()
    val water = if (h.waterDate == todayIso) h.water else 0
    val pct = (water / 2000f).coerceIn(0f, 1f)
    val shape = RoundedCornerShape(24.dp)
    var dialogOpen by remember { mutableStateOf(false) }
    var stepsText by remember { mutableStateOf(if (h.steps > 0) h.steps.toString() else "") }
    var sleepText by remember { mutableStateOf(if (h.sleepH > 0.0) h.sleepH.toString() else "") }
    var hrText by remember { mutableStateOf(if (h.hr > 0) h.hr.toString() else "") }
    var weightText by remember { mutableStateOf(if (h.weight > 0.0) h.weight.toString() else "") }

    // 喝水反馈与防连点：一次 +250 ml；点完冷却 4 秒，期间按钮显示倒计时。
    // 动画：进度条平滑增长，「+250」从按钮处上浮淡出，杯身做一次短促回弹。
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val plusAlpha = remember { androidx.compose.animation.core.Animatable(0f) }
    val plusRise = remember { androidx.compose.animation.core.Animatable(0f) }
    var cooling by remember { mutableStateOf(false) }
    var coolLeft by remember { mutableIntStateOf(0) }
    val barPct by animateFloatAsState(pct, animationSpec = tween(480), label = "waterBar")

    Column(
        modifier = Modifier.fillMaxWidth().clip(shape).background(CardWhite)
            .border(1.dp, Line.copy(alpha = 0.8f), shape).padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(AppLang.t("健康与饮水", "Health & water"), fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Ink)
            Spacer(Modifier.width(6.dp))
            Text(AppLang.t("手表/手环体征 + 喝水记录", "Watch vitals + hydration"), fontFamily = Sans, fontSize = 9.5.sp, color = InkFaint)
            Spacer(Modifier.weight(1f))
            Box(Modifier.clip(RoundedCornerShape(50)).background(Paper).clickable { dialogOpen = true }.padding(horizontal = 9.dp, vertical = 5.dp)) {
                Text(AppLang.t("设备与提醒", "Devices"), fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = InkSoft)
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Box {
                    Text("💧 $water / 2000 ml", fontFamily = Display, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Ink)
                    Text(
                        "+250",
                        fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Teal,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .graphicsLayer {
                                alpha = plusAlpha.value
                                translationY = -plusRise.value * 26f
                                scaleX = 1f + plusRise.value * 0.18f
                                scaleY = 1f + plusRise.value * 0.18f
                            }
                    )
                }
                Spacer(Modifier.height(4.dp))
                Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)).background(PaperDeep)) {
                    Box(
                        Modifier.fillMaxWidth(barPct).height(6.dp).clip(RoundedCornerShape(50))
                            .background(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(Teal, Color(0xFF3FC7C0))))
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            PressBox2(
                enabled = !cooling,
                onClick = {
                    if (cooling) return@PressBox2
                    state.drinkWater()
                    com.zhaoxi.app.audio.Sfx.play(ctx, "water")
                    cooling = true
                    coolLeft = 4
                    scope.launch {
                        plusRise.snapTo(0f); plusAlpha.snapTo(1f)
                        kotlinx.coroutines.coroutineScope {
                            launch { plusRise.animateTo(1f, tween(620)) }
                            launch { plusAlpha.animateTo(0f, tween(700)) }
                        }
                    }
                    scope.launch {
                        while (coolLeft > 0) {
                            kotlinx.coroutines.delay(1000)
                            coolLeft -= 1
                        }
                        cooling = false
                    }
                    android.widget.Toast.makeText(ctx, AppLang.t("已记录 250 ml", "+250 ml logged"), android.widget.Toast.LENGTH_SHORT).show()
                }
            ) {
                Text(
                    if (cooling) AppLang.t("已记录 · ${coolLeft}s", "Logged · ${coolLeft}s")
                    else AppLang.t("喝一杯 +250", "Drink +250"),
                    fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = OnLime
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (h.watch.isNotBlank()) HealthChip("⌚ ${h.watch}")
            if (h.steps > 0) HealthChip("🚶 ${h.steps}")
            if (h.sleepH > 0.0) HealthChip("🛌 ${h.sleepH} h")
            if (h.hr > 0) HealthChip("❤️ ${h.hr} bpm")
            if (h.watch.isBlank() && h.steps == 0 && h.sleepH == 0.0 && h.hr == 0) {
                Text(AppLang.t("还没有接入体征：点右侧「设备与提醒」检测手表/手环或手动记录。", "No vitals yet — tap Devices to detect a watch or log manually."),
                    fontFamily = Sans, fontSize = 10.sp, color = InkFaint)
            }
        }
        Spacer(Modifier.height(7.dp))
        Text("💡 ${h.tip()}", fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 16.sp, color = InkSoft)
    }

    if (dialogOpen) {
        AlertDialog(
            onDismissRequest = { dialogOpen = false },
            containerColor = CardWhite, shape = RoundedCornerShape(28.dp),
            title = { Text(AppLang.t("健康设备与喝水提醒", "Health devices & water reminder"), fontFamily = Sans, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink) },
            text = {
                androidx.compose.foundation.rememberScrollState().let { _ ->
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(AppLang.t("选择手表 / 手环（只记设备名，用于每日规划）", "Pick your watch / band (name only, used for daily planning)"), fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = InkSoft)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("Apple Watch", "华为手环", "小米手环", "佳明 Garmin", "其它").take(3).forEach { w ->
                                Box(
                                    Modifier.clip(RoundedCornerShape(50)).background(if (h.watch == w) InkSolid else PaperDeep)
                                        .clickable { state.setWatch(w) }.padding(horizontal = 9.dp, vertical = 6.dp)
                                ) { Text(w, fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (h.watch == w) Lime else InkSoft) }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("Apple Watch", "华为手环", "小米手环", "佳明 Garmin", "其它").drop(3).forEach { w ->
                                Box(
                                    Modifier.clip(RoundedCornerShape(50)).background(if (h.watch == w) InkSolid else PaperDeep)
                                        .clickable { state.setWatch(w) }.padding(horizontal = 9.dp, vertical = 6.dp)
                                ) { Text(w, fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (h.watch == w) Lime else InkSoft) }
                            }
                        }
                        Text(AppLang.t("今日体征（可手动填写）", "Today vitals (manual)"), fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = InkSoft)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            HealthField(stepsText, "步数", Modifier.weight(1f)) { stepsText = it }
                            HealthField(sleepText, "睡眠 h", Modifier.weight(1f)) { sleepText = it }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            HealthField(hrText, "心率", Modifier.weight(1f)) { hrText = it }
                            HealthField(weightText, "体重 kg", Modifier.weight(1f)) { weightText = it }
                        }
                        Text(AppLang.t("喝水提醒（每 ${h.waterEvery} 分钟）", "Water reminder (every ${h.waterEvery} min)"), fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = InkSoft)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.clip(RoundedCornerShape(50)).background(if (h.remindWater) Lime else PaperDeep).clickable { state.toggleWaterReminder() }.padding(horizontal = 11.dp, vertical = 6.dp)) {
                                Text(if (h.remindWater) AppLang.t("已开启", "On") else AppLang.t("未开启", "Off"), fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = if (h.remindWater) OnLime else Ink)
                            }
                            listOf(30, 60, 90).forEach { m ->
                                Box(Modifier.clip(RoundedCornerShape(50)).background(if (h.waterEvery == m) InkSolid else PaperDeep).clickable { state.setWaterEvery(m) }.padding(horizontal = 9.dp, vertical = 6.dp)) {
                                    Text("$m${AppLang.t("分", "m")}", fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (h.waterEvery == m) Lime else InkSoft)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Box(Modifier.clip(RoundedCornerShape(50)).background(InkSolid).clickable {
                    val st = stepsText.filter { it.isDigit() }.toIntOrNull() ?: 0
                    val sl = sleepText.toDoubleOrNull() ?: 0.0
                    val hr = hrText.filter { it.isDigit() }.toIntOrNull() ?: 0
                    val wt = weightText.toDoubleOrNull() ?: 0.0
                    state.saveHealth(st, sl, hr, wt)
                    dialogOpen = false
                    android.widget.Toast.makeText(ctx, "体征已保存，今日安排会参考它", android.widget.Toast.LENGTH_SHORT).show()
                }.padding(horizontal = 16.dp, vertical = 9.dp)) { Text(AppLang.t("保存体征", "Save vitals"), fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Lime) }
            },
            dismissButton = {
                Box(Modifier.clip(RoundedCornerShape(50)).clickable { dialogOpen = false }.padding(horizontal = 12.dp, vertical = 9.dp)) {
                    Text(AppLang.t("关闭", "Close"), fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = InkSoft)
                }
            }
        )
    }
}

@Composable
private fun HealthChip(text: String) {
    Box(Modifier.clip(RoundedCornerShape(50)).background(Paper).padding(horizontal = 8.dp, vertical = 4.dp)) {
        Text(text, fontFamily = Sans, fontSize = 9.5.sp, color = InkSoft)
    }
}

@Composable
private fun HealthField(value: String, hint: String, modifier: Modifier = Modifier, onChange: (String) -> Unit) {
    androidx.compose.material3.OutlinedTextField(
        value = value, onValueChange = { onChange(it.take(6)) }, singleLine = true, modifier = modifier,
        placeholder = { Text(hint, fontFamily = Sans, fontSize = 10.sp, color = InkFaint) },
        textStyle = androidx.compose.ui.text.TextStyle(fontFamily = Sans, fontSize = 11.5.sp, color = Ink),
        shape = RoundedCornerShape(12.dp),
        colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Ink, unfocusedBorderColor = Line,
            focusedContainerColor = Paper, unfocusedContainerColor = Paper, cursorColor = Coral
        )
    )
}

@Composable
private fun PressBox2(enabled: Boolean = true, onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(50))
            .background(if (enabled) Lime else PaperDeep)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) { content() }
}

@Composable
private fun EmptyDay(
    filter: Int,
    hasAnyTask: Boolean,
    onOpenCapture: () -> Unit
) {
    val shape = RoundedCornerShape(26.dp)
    val allDone = filter == 1 && hasAnyTask
    val noDone = filter == 2 && hasAnyTask
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(CardWhite.copy(alpha = 0.72f))
            .border(1.dp, Line.copy(alpha = 0.8f), shape)
            .padding(horizontal = 22.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier.size(52.dp).clip(CircleShape).background(if (allDone) LimeSoft else PaperDeep),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                when {
                    allDone -> Icons.Rounded.EmojiEvents
                    noDone -> Icons.Rounded.WbSunny
                    else -> Icons.Rounded.WbSunny
                },
                contentDescription = null,
                tint = if (allDone) Coral else InkSoft,
                modifier = Modifier.size(30.dp)
            )
        }
        Spacer(Modifier.height(9.dp))
        Text(
            when {
                allDone -> "这一天全部完成了"
                noDone -> "还没有已完成的事项"
                else -> "今天还是一张白纸"
            },
            fontFamily = Sans,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            color = Ink
        )
        Spacer(Modifier.height(4.dp))
        Text(
            when {
                allDone -> "干得漂亮。给自己留一点空白，也是一种节奏。"
                noDone -> "去「全部」看看待办，或者把新想法交给拆解台。"
                else -> "把脑子里的事倒出来，一句话就能拆成日期、对象与类型。"
            },
            fontFamily = Sans,
            fontSize = 12.5.sp,
            lineHeight = 19.sp,
            color = InkSoft,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
    }
}

@Composable
private fun makeupVisibleSafe(state: ZhaoxiState, today: LocalDate): Boolean =
    !state.data.checkins.contains(today.minusDays(1).iso()) && ((state.data.focus.dayMinutes[today.iso()] ?: 0) >= 10 && state.data.focus.coins >= 8)

@Composable
private fun HighlightSlotCard(
    tag: String,
    item: com.zhaoxi.app.data.HighlightItem?,
    fallbackText: String,
    activeOpenKey: String?,
    onOpenChange: (String?) -> Unit,
    tasks: List<TaskItem>,
    onToggleTask: (String) -> Unit,
    onOpenTaskDetail: (TaskItem) -> Unit,
    onOpenCourses: () -> Unit
) {
    val open = item != null && activeOpenKey == item.key
    val shape = RoundedCornerShape(22.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(if (item == null) CardWhite.copy(alpha = 0.65f) else CardWhite)
            .border(1.dp, if (open) Teal.copy(alpha = 0.6f) else Line, shape).padding(horizontal = 14.dp, vertical = 12.dp)
            .animateContentSize(androidx.compose.animation.core.spring(dampingRatio = 0.85f))
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.clip(RoundedCornerShape(50)).background(if (item != null) TealSoft else PaperDeep).padding(horizontal = 8.dp, vertical = 3.dp)) {
                        Text(tag, fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Teal)
                    }
                    if (item != null) Text(item.typeLabel, fontFamily = Sans, fontSize = 10.sp, color = InkFaint)
                }
                Spacer(Modifier.height(5.dp))
                Text(item?.title ?: fallbackText, fontFamily = Sans, fontSize = if (item != null) 15.sp else 12.5.sp, fontWeight = FontWeight.Bold, color = if (item != null) Ink else InkFaint, maxLines = 2)
                if (item != null) Text(item.subtitle, fontFamily = Sans, fontSize = 11.sp, color = InkSoft, modifier = Modifier.padding(top = 2.dp))
            }
            if (item != null) {
                Text(if (open) "收起 ∧" else "展开 ∨", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Teal,
                    modifier = Modifier.clickable { onOpenChange(if (open) "__none__" else item.key) }.padding(6.dp))
            }
        }
        androidx.compose.animation.AnimatedVisibility(visible = item != null && open, enter = androidx.compose.animation.fadeIn(tween(180)), exit = androidx.compose.animation.fadeOut(tween(140))) {
            if (item != null) {
                Column(Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    if (item.note.isNotBlank()) Text("备注：" + item.note, fontFamily = Sans, fontSize = 11.sp, lineHeight = 16.sp, color = InkSoft)
                    if (item.place.isNotBlank()) Text("地点：" + item.place, fontFamily = Sans, fontSize = 11.sp, color = Teal)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 3.dp)) {
                        if (item.taskId != null) {
                            val tk = tasks.firstOrNull { it.id == item.taskId }
                            if (tk != null) {
                                Box(Modifier.clip(RoundedCornerShape(50)).background(Lime).clickable { onToggleTask(tk.id); onOpenChange("__none__") }.padding(horizontal = 11.dp, vertical = 6.dp)) {
                                    Text("标记完成", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = OnLime)
                                }
                                Box(Modifier.clip(RoundedCornerShape(50)).background(PaperDeep).clickable { onOpenTaskDetail(tk) }.padding(horizontal = 11.dp, vertical = 6.dp)) {
                                    Text("详情 / 通勤", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                                }
                            }
                        } else {
                            Box(Modifier.clip(RoundedCornerShape(50)).background(PaperDeep).clickable(onClick = onOpenCourses).padding(horizontal = 11.dp, vertical = 6.dp)) {
                                Text("查看课表与考试", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                            }
                        }
                    }
                }
            }
        }
    }
}
