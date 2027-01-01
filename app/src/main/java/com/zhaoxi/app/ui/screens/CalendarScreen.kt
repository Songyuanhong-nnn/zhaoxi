package com.zhaoxi.app.ui.screens
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.History

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.verticalScroll
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import com.zhaoxi.app.ui.components.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhaoxi.app.data.TaskItem
import com.zhaoxi.app.data.TaskType
import com.zhaoxi.app.data.iso
import com.zhaoxi.app.state.Agenda
import com.zhaoxi.app.state.ZhaoxiState
import com.zhaoxi.app.ui.AppLang
import com.zhaoxi.app.ui.components.AgendaGroupHeader
import com.zhaoxi.app.ui.components.CircleIconButton
import com.zhaoxi.app.ui.components.CourseAgendaCard
import com.zhaoxi.app.ui.components.ExamAgendaCard
import com.zhaoxi.app.ui.components.TaskCard
import com.zhaoxi.app.ui.theme.OnLime
import com.zhaoxi.app.ui.theme.CardWhite
import com.zhaoxi.app.ui.theme.Amber
import com.zhaoxi.app.ui.theme.AmberSoft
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
import com.zhaoxi.app.ui.theme.TealStrong
import com.zhaoxi.app.ui.theme.TealSoft
import com.zhaoxi.app.ui.theme.Violet
import com.zhaoxi.app.ui.theme.longLabel
import com.zhaoxi.app.ui.theme.color
import com.zhaoxi.app.ui.theme.parseHex
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters
import kotlin.math.min
import com.zhaoxi.app.ui.theme.InkSolid
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut

@Composable
fun CalendarScreen(
    state: ZhaoxiState,
    focusDateIso: String?,
    onFocusConsumed: () -> Unit,
    onOpenTask: (TaskItem) -> Unit,
    onOpenCapture: () -> Unit,
    onSmartPlan: () -> Unit,
    onOpenHabits: () -> Unit = {},
    onOpenCourses: () -> Unit = {},
    onToggleImportant: (String) -> Unit = {},
    notebookRequestTick: Int = 0,
    onOpenTown: () -> Unit = {},
    onOpenWidget: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val today = remember { LocalDate.now() }
    val todayIso = today.iso()
    val tasks = state.data.tasks
    val byDate = remember(tasks) { tasks.groupBy { it.date } }
    var month by remember { mutableStateOf(YearMonth.from(today)) }
    var selectedIso by rememberSaveable { mutableStateOf(todayIso) }
    var sub by rememberSaveable { mutableIntStateOf(0) }   // 0 = 日历，2 = 记账，3 = 日程本（历史改为右上角小图标弹窗，不占分段位）
    var showHistoryDialog by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(notebookRequestTick) { if (notebookRequestTick > 0) sub = 3 }
    val calCtx = androidx.compose.ui.platform.LocalContext.current
    var calPermTick by remember { mutableIntStateOf(0) }
    val calGranted = remember(calPermTick) { com.zhaoxi.app.data.DeviceCalendar.hasPermission(calCtx) }
    val calPermLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { granted -> calPermTick++ }
    LaunchedEffect(Unit) {
        if (!com.zhaoxi.app.data.DeviceCalendar.hasPermission(calCtx)) {
            calPermLauncher.launch(android.Manifest.permission.READ_CALENDAR)
        }
    }
    var selectedDeviceEvents by remember { mutableStateOf<List<com.zhaoxi.app.data.DeviceEvent>>(emptyList()) }
    var monthBirthdayDates by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showLeaveShift by remember { mutableStateOf(false) }
    var showMeetingOcr by remember { mutableStateOf(false) }
    var showTripSec by remember { mutableStateOf(false) }
    var showCalSyncSettings by remember { mutableStateOf(false) }
    var showClueDialog by remember { mutableStateOf(false) }
    var devEventsExpanded by remember { mutableStateOf(false) }
    val calScope = androidx.compose.runtime.rememberCoroutineScope()
    var autoImportOn by remember { mutableStateOf(com.zhaoxi.app.data.DeviceCalendarAutoSync.isEnabled(calCtx)) }
    var calSyncMsg by remember { mutableStateOf(com.zhaoxi.app.data.DeviceCalendarAutoSync.lastSummary(calCtx)) }
    var festivalGuideItem by remember { mutableStateOf<com.zhaoxi.app.data.BuiltinHoliday?>(null) }
    LaunchedEffect(calPermTick, calGranted, autoImportOn) {
        // 内置公共节日兜底不依赖手机日历权限或开关；syncNow 内部仅按权限/开关决定是否读取系统日历
        calSyncMsg = com.zhaoxi.app.data.DeviceCalendarAutoSync.syncNow(calCtx, state, force = false)
    }
    val calListState = androidx.compose.foundation.lazy.rememberLazyListState()
    LaunchedEffect(selectedIso, calPermTick, month) {
        selectedDeviceEvents = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            com.zhaoxi.app.data.DeviceCalendar.eventsOn(calCtx, runCatching { LocalDate.parse(selectedIso) }.getOrDefault(today))
        }
    }
    LaunchedEffect(month, calPermTick) {
        val s = month.atDay(1).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val list = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            com.zhaoxi.app.data.DeviceCalendar.eventsBetween(calCtx, s, s.plusDays(41))
        }
        monthBirthdayDates = list.filter { it.birthday }.map { it.date }.toSet()
    }
    val selectedDate = remember(selectedIso) { runCatching { LocalDate.parse(selectedIso) }.getOrDefault(today) }
    val selectedBuiltins = remember(selectedIso) { com.zhaoxi.app.data.HolidayExperience.builtinOn(selectedDate) }
    // v2.7.6：课表与考试按日期实时投影（不复制任务）：修改课程 / 准考证后月历与议程立即同步
    val data = state.data
    val selectedCourses = remember(data.courses, data.termStart, data.periodTimes, selectedIso) {
        Agenda.coursesOn(data, selectedDate)
    }
    val selectedExams = remember(data.exams, selectedIso) { Agenda.examsOn(data, selectedDate) }
    val selectedFixed = selectedCourses.size + selectedExams.size
    val extraDots = remember(month, data.courses, data.exams, data.termStart, data.periodTimes) {
        val start = month.atDay(1).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val out = mutableMapOf<String, List<Color>>()
        for (i in 0 until 42) {
            val d = start.plusDays(i.toLong())
            val cs = Agenda.coursesOn(data, d).isNotEmpty()
            val es = Agenda.examsOn(data, d).isNotEmpty()
            if (cs || es) out[d.iso()] = listOfNotNull(if (cs) Violet else null, if (es) TaskType.EXAM.color() else null)
        }
        out
    }

    LaunchedEffect(focusDateIso) {
        if (!focusDateIso.isNullOrBlank()) {
            runCatching { LocalDate.parse(focusDateIso) }.getOrNull()?.let { d ->
                selectedIso = d.iso()
                month = YearMonth.from(d)
                sub = 0
            }
            calListState.scrollToItem(1)
            onFocusConsumed()
        }
    }

    val overdueCount = remember(tasks) { com.zhaoxi.app.data.ScheduleOrdering.overdueWithinDays(tasks) }

    val selectedTasks = remember(tasks, selectedIso) {
        com.zhaoxi.app.data.ScheduleOrdering.sortAgenda(byDate[selectedIso].orEmpty(), java.time.LocalDateTime.now())
    }
    // v2.13：手机系统日历（含重复生日）只读同步展示；纯系统事件的日子也进入议程渲染分支
    val deviceEvents = selectedDeviceEvents
    val selectedTotal = selectedTasks.size + selectedFixed + (if (autoImportOn) 0 else deviceEvents.size)

    fun moveMonth(delta: Long) {
        val target = month.plusMonths(delta)
        month = target
        val day = min(selectedDate.dayOfMonth, target.lengthOfMonth())
        val next = if (target == YearMonth.from(today)) today else target.atDay(day)
        selectedIso = next.iso()
    }

    fun goToday() {
        month = YearMonth.from(today)
        selectedIso = todayIso
    }

    Column(modifier.fillMaxSize().background(Paper)) {
        // 顶部标题 + 「日历 / 记账」二级分区：记账不再挤在日历议程下面
        Column(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 18.dp, end = 18.dp, top = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(AppLang.t("日历", "Calendar"), fontFamily = Sans, fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Ink)
                    Spacer(Modifier.height(2.dp))

                }
                run {
                    // 历史回顾改放标题栏小圆图标，点击弹窗查看，不单独占用分段位置
                    com.zhaoxi.app.ui.components.PressBox(
                        onClick = { showHistoryDialog = true },
                        modifier = Modifier.size(38.dp).clip(CircleShape).background(CardWhite).border(1.dp, Line, CircleShape)
                    ) { Icon(Icons.Rounded.History, AppLang.t("历史回顾", "History"), tint = Ink, modifier = Modifier.size(18.dp)) }
                    Spacer(Modifier.width(6.dp))
                    if (selectedIso != todayIso && sub == 0 || month != YearMonth.from(today)) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(CardWhite)
                                .border(1.dp, Line, RoundedCornerShape(50))
                                .clickable { goToday() }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Rounded.Today, null, tint = Ink, modifier = Modifier.size(14.dp))
                            Text(AppLang.t("回到今天", "Today"), fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = Ink)
                        }
                        Spacer(Modifier.width(8.dp))
                    }
                    // v2.9.0：课表与考试并入日历右上角；旁边仍是习惯日历
                    com.zhaoxi.app.ui.components.PressBox(
                        onClick = onOpenCourses,
                        modifier = Modifier.size(40.dp).clip(CircleShape).background(InkSolid)
                    ) {
                        Icon(
                            Icons.Rounded.CalendarMonth,
                            AppLang.t("打开课表与考试", "Open timetable & exams"),
                            tint = Lime,
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    Spacer(Modifier.width(6.dp))
                    com.zhaoxi.app.ui.components.PressBox(
                        onClick = { showCalSyncSettings = true },
                        modifier = Modifier.height(38.dp).clip(RoundedCornerShape(50)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(50)).padding(horizontal = 10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            Icon(Icons.Rounded.Settings, contentDescription = "日历设置", tint = TealStrong, modifier = Modifier.size(15.dp))
                            Text("设置", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Ink)
                        }
                    }
                }
            }
            Spacer(Modifier.height(11.dp))
            // 二级分区切换：日历 | 记账
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(PaperDeep).padding(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf(
                    Triple(0, Icons.Rounded.EventAvailable, AppLang.t("日历", "Calendar") to AppLang.t("月历与任务安排", "Month & agenda")),
                    Triple(2, Icons.Rounded.Payments, AppLang.t("记账", "Ledger") to AppLang.t("账单流水", "Expense log")),
                    Triple(3, Icons.Rounded.Edit, AppLang.t("日程本", "Daybook") to AppLang.t("一日一页", "Daily page"))
                ).forEach { (idx, icon, labels) ->
                    val on = sub == idx
                    val bg by animateColorAsState(if (on) InkSolid else Color.Transparent, tween(220), label = "calSegBg")
                    Row(
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(bg)
                            .clickable { sub = idx }.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(icon, null, tint = if (on) Lime else InkSoft, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(6.dp))
                        Column {
                            Text(labels.first, fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = if (on) Lime else Ink, maxLines = 1)
                            Text(labels.second, fontFamily = Sans, fontSize = 8.sp, color = if (on) Color.White.copy(alpha = 0.68f) else InkFaint, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }

        AnimatedContent(
            targetState = sub,
            modifier = Modifier.fillMaxSize(),
            transitionSpec = {
                val forward = targetState > initialState
                (fadeIn(tween(240)) + slideInHorizontally(tween(270)) { if (forward) it / 8 else -it / 8 } + scaleIn(tween(260), initialScale = 0.985f)) togetherWith
                    (fadeOut(tween(160)) + slideOutHorizontally(tween(190)) { if (forward) -it / 10 else it / 10 })
            },
            label = "calendarSub"
        ) { page ->
            if (page == 0) {
                LazyColumn(
                    state = calListState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 158.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item(key = "monthCard") {
                        val shape = RoundedCornerShape(30.dp)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .shadow(9.dp, shape, clip = false, ambientColor = Ink.copy(alpha = 0.05f), spotColor = Ink.copy(alpha = 0.07f))
                                .clip(shape)
                                .background(CardWhite)
                                .border(1.dp, Line.copy(alpha = 0.78f), shape)
                                .padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 12.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Row(verticalAlignment = Alignment.Bottom) {
                                    Text(
                                        month.monthValue.toString(),
                                        fontFamily = Display, fontSize = 32.sp, lineHeight = 34.sp,
                                        fontWeight = FontWeight.Bold, color = Ink
                                    )
                                    Text(
                                        AppLang.t(" 月", " "), fontFamily = Sans, fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold, color = Ink,
                                        modifier = Modifier.padding(bottom = 3.dp)
                                    )
                                    Text(
                                        "  ${month.year}", fontFamily = Display, fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold, color = InkSoft,
                                        modifier = Modifier.padding(bottom = 4.dp, start = 2.dp)
                                    )
                                }
                                Spacer(Modifier.weight(1f))
                                CircleIconButton(Icons.Rounded.ChevronLeft, AppLang.t("上个月", "Previous month"), { moveMonth(-1) }, size = 34.dp, container = Paper)
                                Spacer(Modifier.width(6.dp))
                                CircleIconButton(Icons.Rounded.ChevronRight, AppLang.t("下个月", "Next month"), { moveMonth(1) }, size = 34.dp, container = Paper)
                            }
                            Spacer(Modifier.height(12.dp))
                            Row(Modifier.fillMaxWidth()) {
                                if (AppLang.code == "en") {
                                    listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun").forEachIndexed { i, w ->
                                        Text(
                                            w, modifier = Modifier.weight(1f), textAlign = TextAlign.Center,
                                            fontFamily = Sans, fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold,
                                            color = if (i >= 5) Coral.copy(alpha = 0.75f) else InkFaint
                                        )
                                    }
                                } else {
                                    listOf("一", "二", "三", "四", "五", "六", "日").forEachIndexed { i, w ->
                                        Text(
                                            w, modifier = Modifier.weight(1f), textAlign = TextAlign.Center,
                                            fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold,
                                            color = if (i >= 5) Coral.copy(alpha = 0.75f) else InkFaint
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            AnimatedContent(
                                targetState = month,
                                modifier = Modifier.fillMaxWidth().height(288.dp),
                                transitionSpec = {
                                    val forward = targetState > initialState
                                    (slideInHorizontally(tween(260)) { if (forward) it / 3 else -it / 3 } + fadeIn(tween(220))) togetherWith
                                        (slideOutHorizontally(tween(220)) { if (forward) -it / 3 else it / 3 } + fadeOut(tween(160)))
                                },
                                label = "monthGrid"
                            ) { shownMonth ->
                                MonthGrid(
                                    month = shownMonth,
                                    today = today,
                                    selected = selectedDate,
                                    byDate = byDate,
                                    extraDots = extraDots,
                                    birthdayDates = monthBirthdayDates,
                                    onSelect = { date ->
                                        selectedIso = date.iso()
                                        if (YearMonth.from(date) != month) month = YearMonth.from(date)
                                    }
                                )
                            }
                        }
                    }

                    item(key = "agendaHeader") {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    if (selectedIso == todayIso) "今天 · ${selectedDate.monthValue}月${selectedDate.dayOfMonth}日 周" + listOf("一","二","三","四","五","六","日")[selectedDate.dayOfWeek.value - 1] else "${selectedDate.monthValue}月${selectedDate.dayOfMonth}日",
                                    fontFamily = Sans, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Ink,
                                    maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, softWrap = false
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    if (selectedTotal == 0) "暂无安排" else "共 ${selectedTasks.size} 项 · 待办 ${selectedTasks.count { !it.done }}",
                                    fontFamily = Sans, fontSize = 11.sp, color = InkSoft, maxLines = 1
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Box(
                                    modifier = Modifier.clip(RoundedCornerShape(50)).background(TealSoft).clickable(onClick = onOpenCapture)
                                        .padding(horizontal = 11.dp, vertical = 5.dp)
                                ) { Text("＋ 拆解", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.TealStrong) }
                                Row(
                                    modifier = Modifier.clip(RoundedCornerShape(50)).background(InkSolid).clickable(onClick = onSmartPlan)
                                        .padding(horizontal = 11.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(AppLang.t("智能排期", "Auto plan"), fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Lime)
                                    if (overdueCount > 0) {
                                        Spacer(Modifier.width(3.dp))
                                        Text("($overdueCount)", fontFamily = Sans, fontSize = 9.5.sp, color = Coral)
                                    }
                                }
                            }
                        }
                    }

                    if (!autoImportOn && selectedBuiltins.isNotEmpty()) {
                        item(key = "builtin_holiday_strip") {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                selectedBuiltins.forEach { h ->
                                    Row(
                                        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(TealSoft)
                                            .border(1.dp, Teal.copy(alpha = 0.45f), RoundedCornerShape(18.dp)).padding(horizontal = 13.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(h.def.emoji, fontSize = 20.sp)
                                        Spacer(Modifier.width(9.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text("${h.def.name} · ${if (h.date == today) "就是今天" else "公共/传统节日"}", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink)
                                            Text(h.def.tip + " · 小镇已布置对应物品", fontFamily = Sans, fontSize = 10.sp, color = InkSoft, maxLines = 1)
                                        }
                                        Box(
                                            Modifier.clip(RoundedCornerShape(50)).background(CardWhite).clickable { festivalGuideItem = h }.padding(horizontal = 10.dp, vertical = 7.dp)
                                        ) { Text("物件导览 ›", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Teal) }
                                    }
                                }
                            }
                        }
                    }

                    if (selectedTotal == 0 && (autoImportOn || selectedBuiltins.isEmpty())) {
                        item(key = "emptyAgenda") {
                            Column(
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp))
                                    .background(CardWhite.copy(alpha = 0.72f)).border(1.dp, Line.copy(alpha = 0.8f), RoundedCornerShape(26.dp))
                                    .padding(horizontal = 22.dp, vertical = 24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(AppLang.t("这一天没有朝夕任务", "Nothing planned this day"), fontFamily = Sans, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Ink)
                                Spacer(Modifier.height(6.dp))
                                Text(AppLang.t("点上方「＋ 拆解」一句话添加，新加的任务会直接显示在最上面。", "Tap Add & Parse — new tasks appear right at the top."), fontFamily = Sans, fontSize = 12.sp, lineHeight = 18.sp, color = InkSoft)
                            }
                        }
                    } else {
                        val bdays = deviceEvents.filter { it.birthday }
                        if (!autoImportOn && bdays.isNotEmpty()) {
                            item(key = "bday_strip") {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    bdays.forEach { ev ->
                                        Row(
                                            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(AmberSoft)
                                                .border(1.dp, Amber.copy(alpha = 0.6f), RoundedCornerShape(18.dp)).padding(horizontal = 13.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text("🎂", fontSize = 18.sp)
                                            Spacer(Modifier.width(9.dp))
                                            Column(Modifier.weight(1f)) {
                                                Text("${ev.personName.ifBlank { ev.title }} · 生日快乐", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink)
                                                Text("小镇广场已摆上蛋糕、气球和专属生日帽 NPC", fontFamily = Sans, fontSize = 10.sp, color = InkSoft)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        if (selectedTasks.isNotEmpty()) {
                            item(key = "zx_tasks_header") {
                                Row(Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.size(7.dp).clip(CircleShape).background(Teal))
                                    Spacer(Modifier.width(7.dp))
                                    Text("朝夕任务（未完成 · 近时优先）", fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                                    Spacer(Modifier.weight(1f))
                                    Text("${selectedTasks.count { !it.done }} 待办", fontFamily = Sans, fontSize = 10.5.sp, color = InkFaint)
                                }
                            }
                            items(items = selectedTasks, key = { it.id }) { task ->
                                TaskCard(
                                    task = task,
                                    onClick = { onOpenTask(task) },
                                    onToggle = { state.toggleTask(task.id) },
                                    onToggleImportant = { onToggleImportant(task.id) },
                                    onOpenFestivalItems = run {
                                        val def = com.zhaoxi.app.data.HolidayExperience.matchByTitle(task.title) ?: selectedBuiltins.firstOrNull()?.def
                                        if (def != null && (task.source == "festival" || task.source == "device_calendar" || !task.isProcessItem)) {
                                            { festivalGuideItem = com.zhaoxi.app.data.BuiltinHoliday(def, selectedDate) }
                                        } else null
                                    },
                                    modifier = Modifier.animateItem(
                                        fadeInSpec = tween(220),
                                        placementSpec = spring(dampingRatio = 0.82f, stiffness = 420f),
                                        fadeOutSpec = tween(160)
                                    )
                                )
                            }
                        }
                        if (selectedCourses.isNotEmpty()) {
                            item(key = "agenda_sec_course") { AgendaGroupHeader(AppLang.t("当天课程", "Classes"), selectedCourses.size, Violet) }
                            items(items = selectedCourses, key = { "course_${it.course.id}_${it.date}" }) { slot ->
                                CourseAgendaCard(slot = slot, onClick = onOpenCourses, modifier = Modifier.animateItem(fadeInSpec = tween(200), placementSpec = spring(dampingRatio = 0.82f, stiffness = 420f), fadeOutSpec = tween(150)))
                            }
                        }
                        if (selectedExams.isNotEmpty()) {
                            item(key = "agenda_sec_exam_ticket") { AgendaGroupHeader(AppLang.t("当天考试", "Exams"), selectedExams.size, TaskType.EXAM.color()) }
                            items(items = selectedExams, key = { "exam_${it.exam.id}" }) { slot ->
                                ExamAgendaCard(slot = slot, onClick = onOpenCourses, modifier = Modifier.animateItem(fadeInSpec = tween(200), placementSpec = spring(dampingRatio = 0.82f, stiffness = 420f), fadeOutSpec = tween(150)))
                            }
                        }
                        val normalDeviceEvents = if (autoImportOn) emptyList() else deviceEvents.filter { !it.birthday }
                        if (normalDeviceEvents.isNotEmpty()) {
                            item(key = "device_cal_header") {
                                Row(
                                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(PaperDeep)
                                        .clickable { devEventsExpanded = !devEventsExpanded }.padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("手机日历普通日程 ${normalDeviceEvents.size} 项", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
                                    Text(if (devEventsExpanded) "收起 ∧" else "展开查看 ∨", fontFamily = Sans, fontSize = 10.5.sp, color = Teal)
                                }
                            }
                            if (devEventsExpanded) {
                                items(items = normalDeviceEvents, key = { "dev_${it.date}_${it.title}_${it.time}" }) { ev ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(CardWhite)
                                            .border(1.dp, Line.copy(alpha = 0.8f), RoundedCornerShape(16.dp)).padding(horizontal = 13.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("📅", fontSize = 15.sp)
                                        Spacer(Modifier.width(9.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(ev.title, fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Ink, maxLines = 1)
                                            Text((ev.time ?: "全天") + " · 手机日历只读同步", fontFamily = Sans, fontSize = 10.sp, color = InkSoft)
                                        }
                                    }
                                }
                            }
                        }
                    }

                }
                    } else if (page == 2) {
                LedgerPage(state = state, today = today)
            } else {
                RichDiaryScreen(
                    state = state,
                    initialDate = selectedIso,
                    embedded = true,
                    onOpenTask = onOpenTask,
                    onClose = { sub = 0 }
                )
            }
        }
    }
    if (showLeaveShift) LeaveShiftSheet(state = state, onClose = { showLeaveShift = false })
    if (false) MeetingOcrSheet(state = state, onClose = { showMeetingOcr = false }, commitOverride = { items ->
        state.addTasks(items)
        android.widget.Toast.makeText(calCtx, "已把 ${items.size} 项会议/安排写入日程", android.widget.Toast.LENGTH_SHORT).show()
        items.firstOrNull()?.let { selectedIso = it.date; month = YearMonth.from(LocalDate.parse(it.date)); sub = 0 }
        showMeetingOcr = false
    })
    if (showTripSec) TripSecretarySheet(state = state, onClose = { showTripSec = false })
    if (showClueDialog) ClueImportDialog(state = state, onClose = { showClueDialog = false })
    if (showHistoryDialog) {
        com.zhaoxi.app.ui.components.AnimatedAppDialog(
            onDismissRequest = { showHistoryDialog = false },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
        ) {
            Box(Modifier.fillMaxSize().background(Paper)) {
                Column(Modifier.fillMaxSize().statusBarsPadding()) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(36.dp).clip(CircleShape).background(CardWhite).border(1.dp, Line, CircleShape).clickable { showHistoryDialog = false }, contentAlignment = Alignment.Center) {
                            Text("‹", fontFamily = Sans, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Ink)
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(AppLang.t("历史回顾", "History"), fontFamily = Sans, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Ink)
                            Text("已完成与过往日期事项（不占日历分段）", fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft)
                        }
                        Text("关闭", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Teal, modifier = Modifier.clickable { showHistoryDialog = false }.padding(8.dp))
                    }
                    Box(Modifier.fillMaxWidth().weight(1f)) {
                        PastHistoryPage(state = state, today = today)
                    }
                }
            }
        }
    }
    festivalGuideItem?.let { h ->
        com.zhaoxi.app.ui.screens.FestivalSpotDialog(
            emoji = h.def.emoji,
            festivalName = h.def.name,
            dateText = "${h.date} · " + (if (h.date == today) "就是今天！" else "节日当天小镇布置"),
            customTip = "${h.def.tip}。节日当天小镇广场会布置下面对应的物品与实体，进小镇即可近距离感受节日。",
            items = com.zhaoxi.app.data.HolidayExperience.townItemsForDef(h.def),
            linkedTasks = selectedTasks.filter { it.date == h.date.toString() },
            onOpenTown = { festivalGuideItem = null; onOpenTown() },
            onClose = { festivalGuideItem = null },
            zhaoxiState = state,
            festivalKey = h.def.key,
            dateIso = h.date.toString()
        )
    }

    if (showCalSyncSettings) {
        com.zhaoxi.app.ui.components.AnimatedAppDialog(onDismissRequest = { showCalSyncSettings = false }) {
            Column(Modifier.fillMaxWidth().heightIn(max = 660.dp).verticalScroll(androidx.compose.foundation.rememberScrollState()).clip(RoundedCornerShape(24.dp)).background(CardWhite).padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("日历设置 · 日历小工具", fontFamily = Sans, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
                    Text("关闭", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Teal, modifier = Modifier.clickable { showCalSyncSettings = false }.padding(6.dp))
                }
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(14.dp)).background(if (calGranted) TealSoft else AmberSoft).clickable {
                    if (!calGranted) calPermLauncher.launch(android.Manifest.permission.READ_CALENDAR)
                    else {
                        calScope.launch {
                            calSyncMsg = com.zhaoxi.app.data.DeviceCalendarAutoSync.syncNow(calCtx, state, force = true)
                            calPermTick++
                        }
                    }
                }.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (calGranted) "✓ 手机日历已连接（点此立即同步正式日程）" else "授权读取手机日历（日程/生日/纪念日/节假日）", fontFamily = Sans, fontSize = 11.5.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
                    Text("刷新", fontFamily = Sans, fontSize = 11.sp, color = Teal)
                }
                Row(Modifier.fillMaxWidth().heightIn(min = 46.dp).clip(RoundedCornerShape(14.dp)).background(PaperDeep).clickable {
                    autoImportOn = !autoImportOn
                    com.zhaoxi.app.data.DeviceCalendarAutoSync.setEnabled(calCtx, autoImportOn)
                    if (autoImportOn) {
                        calScope.launch {
                            calSyncMsg = com.zhaoxi.app.data.DeviceCalendarAutoSync.syncNow(calCtx, state, force = true)
                            calPermTick++
                        }
                    }
                }.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("手机普通日程/生日/纪念日/节假日自动进入朝夕任务与进程", fontFamily = Sans, fontSize = 11.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(8.dp))
                    Text(if (autoImportOn) "已开启" else "已关闭", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (autoImportOn) Teal else InkSoft)
                }
                if (calSyncMsg.isNotBlank()) {
                    Text(calSyncMsg, fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, color = Teal, modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp))
                }
                // 与手机日历同步方向：完全由用户自选（只读 / 只推送 / 双向 / 关闭）
                var syncDirTick by remember { mutableIntStateOf(0) }
                val curDir = remember(syncDirTick) { com.zhaoxi.app.data.CalendarSyncDirectionStore.mode(calCtx) }
                Text("与手机日历同步方向（当前：${curDir.title}）", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.padding(top = 4.dp))
                com.zhaoxi.app.data.CalendarSyncMode.values().forEach { m ->
                    val on = curDir == m
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (on) TealSoft else PaperDeep)
                            .clickable {
                                com.zhaoxi.app.data.CalendarSyncDirectionStore.setMode(calCtx, m)
                                autoImportOn = com.zhaoxi.app.data.DeviceCalendarAutoSync.isEnabled(calCtx)
                                syncDirTick++
                                if (com.zhaoxi.app.data.CalendarSyncMode.allowsRead(m)) {
                                    calScope.launch { calSyncMsg = com.zhaoxi.app.data.DeviceCalendarAutoSync.syncNow(calCtx, state, force = true) }
                                } else {
                                    calSyncMsg = "已切换为「${m.title}」：不再自动读取手机日历日程"
                                }
                            }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.size(16.dp).clip(CircleShape).background(if (on) Teal else Line), contentAlignment = Alignment.Center) {
                            if (on) Box(Modifier.size(6.dp).clip(CircleShape).background(CardWhite))
                        }
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(m.title, fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = if (on) TealStrong else Ink)
                            Text(m.desc, fontFamily = Sans, fontSize = 9.5.sp, lineHeight = 13.sp, color = InkSoft)
                        }
                    }
                }
                if (com.zhaoxi.app.data.CalendarSyncMode.allowsWrite(curDir)) {
                    Box(Modifier.fillMaxWidth().height(42.dp).clip(RoundedCornerShape(12.dp)).background(TealSoft).clickable {
                        calScope.launch {
                            calSyncMsg = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                com.zhaoxi.app.sync.CalendarSync.sync(calCtx, state.data.tasks)
                            }
                        }
                    }, contentAlignment = Alignment.Center) {
                        Text("立即把朝夕自建日程推送到手机日历", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TealStrong)
                    }
                }
                Box(Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(12.dp)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(12.dp)).clickable {
                    showCalSyncSettings = false; onOpenWidget()
                }, contentAlignment = Alignment.Center) {
                    Text("日历小工具（桌面小组件）：查看与管理桌面组件", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                }
                Text("行程结束后或任务完成后自动结束的进程不会重复生成；你在朝夕删除过的手机日程不会反复加回；朝夕写回手机日历的事件已自动排除不会翻倍。", fontFamily = Sans, fontSize = 9.5.sp, lineHeight = 14.sp, color = InkSoft, modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp))
                Box(Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(14.dp)).background(PaperDeep).clickable {
                    showCalSyncSettings = false; showLeaveShift = true
                }, contentAlignment = Alignment.Center) {
                    Text("调休平移（把某天行程整体挪到另一天）", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink)
                }
                Box(Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(14.dp)).background(TealSoft).clickable {
                    showCalSyncSettings = false; showClueDialog = true
                }, contentAlignment = Alignment.Center) {
                    Text("短信 / 通知行程线索（本地读取，确认后载入）", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.TealStrong)
                }
            }
        }
    }
}

@Composable
private fun AgendaSectionHeader(type: TaskType, count: Int, done: Int) {
    val (icon, tint, soft, label) = when (type) {
        TaskType.HOMEWORK -> Quad(Icons.Rounded.AutoAwesome, Teal, Teal.copy(alpha = 0.12f), AppLang.t("作业", "Homework"))
        TaskType.EXAM -> Quad(Icons.Rounded.EventAvailable, Coral, CoralSoft, AppLang.t("考试", "Exams"))
        TaskType.MEETING -> Quad(Icons.Rounded.Today, Color(0xFF6C63FF), Color(0xFF6C63FF).copy(alpha = 0.12f), AppLang.t("会议", "Meetings"))
        TaskType.TASK -> Quad(Icons.Rounded.EventAvailable, InkSoft, PaperDeep, AppLang.t("任务", "Tasks"))
        else -> Quad(Icons.Rounded.EventAvailable, Teal, Teal.copy(alpha = 0.12f), AppLang.t(type.label, type.english.lowercase().replaceFirstChar { it.uppercase() }))
    }
    Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(26.dp).clip(RoundedCornerShape(9.dp)).background(soft), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(14.dp))
        }
        Spacer(Modifier.width(7.dp))
        Text(label, fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink)
        Spacer(Modifier.width(6.dp))
        Text(
            AppLang.t("$count 项 · 完成 $done", "$count · $done done"),
            fontFamily = Sans, fontSize = 10.sp, color = InkFaint
        )
        Spacer(Modifier.weight(1f))
        Box(Modifier.height(1.dp).weight(0.001f))
    }
}

private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

// 记账分类：颜色与英文都在一处维护
private data class LedgerCat(val zh: String, val en: String, val hex: String, val glyph: String)

private val LEDGER_CATS = listOf(
    LedgerCat("餐饮", "Food", "#FF6B4A", "餐"),
    LedgerCat("交通", "Transit", "#2F6FED", "行"),
    LedgerCat("学习", "Study", "#6C63FF", "学"),
    LedgerCat("日用", "Daily", "#0E9B82", "用"),
    LedgerCat("娱乐", "Fun", "#D65DB1", "乐"),
    LedgerCat("其他", "Other", "#8A948F", "他")
)

private fun ledgerCatLabel(name: String): String =
    if (name == "收入") AppLang.t("收入", "Income") else (LEDGER_CATS.firstOrNull { it.zh == name }?.let { AppLang.t(it.zh, it.en) } ?: AppLang.t("其他", "Other"))

private fun ledgerCatHex(name: String): String = if (name == "收入") "#0E9B82" else (LEDGER_CATS.firstOrNull { it.zh == name }?.hex ?: "#8A948F")

/** 独立记账分区：金额、日期可直接点选，分类点选，备注可留空。 */
@Composable
private fun LedgerPage(state: ZhaoxiState, today: LocalDate) {
    val todayIso = today.iso()
    val yesterdayIso = today.minusDays(1).iso()
    var dateIso by rememberSaveable { mutableStateOf(todayIso) }
    var amountText by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    var cat by rememberSaveable { mutableStateOf("餐饮") }
    var showMonthAll by rememberSaveable { mutableStateOf(false) }
    val all = state.data.ledger
    val dayList = remember(all, dateIso) { all.filter { it.date == dateIso }.sortedByDescending { it.createdAt } }
    val monthKey = dateIso.take(7)
    val monthList = remember(all, monthKey) { all.filter { it.date.startsWith(monthKey) }.sortedByDescending { it.createdAt } }
    val monthTotal = remember(monthList) { monthList.filter { !it.isIncome }.sumOf { it.amount } }
    val dayTotal = remember(dayList) { dayList.filter { !it.isIncome }.sumOf { it.amount } }
    val monthIncome = remember(monthList) { monthList.filter { it.isIncome }.sumOf { it.amount } }
    val amount = amountText.toDoubleOrNull()
    val quickAmounts = listOf(5.0, 10.0, 15.0, 20.0, 30.0, 50.0)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 158.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "summary") {
            val shape = RoundedCornerShape(28.dp)
            Column(
                Modifier.fillMaxWidth().clip(shape).background(InkSolid).padding(horizontal = 17.dp, vertical = 15.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(AppLang.t("${dateIso.take(7).replace("-", " 年 ")} 月支出", "Spent in ${dateIso.take(7)}"), fontFamily = Sans, fontSize = 10.5.sp, color = Color.White.copy(alpha = 0.6f))
                        Spacer(Modifier.height(3.dp))
                        Text("¥%.2f".format(monthTotal), fontFamily = Display, fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Lime)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(AppLang.t("当天支出", "Spent this day"), fontFamily = Sans, fontSize = 10.sp, color = Color.White.copy(alpha = 0.55f))
                        Text("¥%.2f".format(dayTotal), fontFamily = Display, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
                Spacer(Modifier.height(9.dp))
                if (monthIncome > 0) {
                    Text("本月银行打款/入账合计 +¥%.2f（已单独记录，未计入上方支出）".format(monthIncome), fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF6FF7D4))
                    Spacer(Modifier.height(4.dp))
                }
                Text(
                    AppLang.t("只记流水，不接支付、不绑卡；数据只在本机。", "Expense log only · offline, no payments or bank cards."),
                    fontFamily = Sans, fontSize = 9.5.sp, color = Color.White.copy(alpha = 0.65f)
                )
                Spacer(Modifier.height(8.dp))
                BillImportButton(state = state)
            }
        }

        item(key = "composer") {
            val shape = RoundedCornerShape(28.dp)
            Column(
                Modifier.fillMaxWidth().clip(shape).background(CardWhite).border(1.dp, Line.copy(alpha = 0.8f), shape).padding(15.dp)
            ) {
                Text(AppLang.t("记一笔", "Add an expense"), fontFamily = Sans, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Ink)
                Spacer(Modifier.height(9.dp))
                // 日期：今天 / 昨天 / 跟随日历所选日期（若不同）
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    DateChip(AppLang.t("今天", "Today"), dateIso == todayIso) { dateIso = todayIso }
                    DateChip(AppLang.t("昨天", "Yesterday"), dateIso == yesterdayIso) { dateIso = yesterdayIso }
                    Text(
                        dateIso + " · " + runCatching { LocalDate.parse(dateIso).zhWeekLabel() }.getOrDefault(""),
                        fontFamily = Sans, fontSize = 10.sp, color = InkFaint, modifier = Modifier.padding(start = 4.dp)
                    )
                }
                Spacer(Modifier.height(10.dp))
                // 金额：点选快捷金额，也可以自己输入
                Text(AppLang.t("金额（可点选，也可输入）", "Amount (tap or type)"), fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = InkSoft)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    quickAmounts.take(6).forEach { v ->
                        val label = if (v % 1.0 == 0.0) v.toInt().toString() else v.toString()
                        val on = amountText.toDoubleOrNull() == v
                        Box(
                            Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                                .background(if (on) InkSolid else PaperDeep)
                                .clickable { amountText = label }.padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("¥$label", fontFamily = Display, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = if (on) Lime else Ink)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { raw -> amountText = raw.filter { it.isDigit() || it == '.' }.take(8) },
                    modifier = Modifier.fillMaxWidth(), singleLine = true,
                    placeholder = { Text(AppLang.t("自定义金额 ¥", "Custom amount ¥"), fontFamily = Sans, fontSize = 12.sp, color = InkFaint) },
                    shape = RoundedCornerShape(14.dp),
                    textStyle = androidx.compose.ui.text.TextStyle(fontFamily = Display, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Ink),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = com.zhaoxi.app.ui.theme.Ink, unfocusedTextColor = com.zhaoxi.app.ui.theme.Ink, 
                        focusedBorderColor = Ink, unfocusedBorderColor = Line,
                        focusedContainerColor = Paper, unfocusedContainerColor = Paper, cursorColor = Coral
                    )
                )
                Spacer(Modifier.height(10.dp))
                // 分类：点选
                Text(AppLang.t("分类（点选）", "Category (tap)"), fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = InkSoft)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                    LEDGER_CATS.forEach { c ->
                        val on = cat == c.zh
                        val color = parseHex(c.hex, Teal)
                        Box(
                            Modifier.weight(1f).clip(RoundedCornerShape(50)).background(if (on) color else PaperDeep)
                                .clickable { cat = c.zh }.padding(vertical = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(AppLang.t(c.zh, c.en), fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (on) Color.White else InkSoft)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(20) },
                    modifier = Modifier.fillMaxWidth(), singleLine = true,
                    placeholder = { Text(AppLang.t("备注（可空）如 食堂午饭", "Note (optional), e.g. canteen lunch"), fontFamily = Sans, fontSize = 11.5.sp, color = InkFaint) },
                    shape = RoundedCornerShape(14.dp),
                    textStyle = androidx.compose.ui.text.TextStyle(fontFamily = Sans, fontSize = 12.5.sp, color = Ink),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = com.zhaoxi.app.ui.theme.Ink, unfocusedTextColor = com.zhaoxi.app.ui.theme.Ink, 
                        focusedBorderColor = Ink, unfocusedBorderColor = Line,
                        focusedContainerColor = Paper, unfocusedContainerColor = Paper, cursorColor = Coral
                    )
                )
                Spacer(Modifier.height(10.dp))
                val ready = amount != null && amount > 0
                Box(
                    Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(16.dp))
                        .background(if (ready) InkSolid else PaperDeep)
                        .clickable(enabled = ready) {
                            if (amount != null && amount > 0) {
                                state.addLedger(dateIso, amount, cat, note)
                                amountText = ""; note = ""
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        if (ready) AppLang.t("记一笔 · ${ledgerCatLabel(cat)} ¥%.2f".format(amount ?: 0.0), "Add · ${ledgerCatLabel(cat)} ¥%.2f".format(amount ?: 0.0))
                        else AppLang.t("先点选或输入金额", "Pick or enter an amount"),
                        fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold,
                        color = if (ready) Lime else InkFaint
                    )
                }
            }
        }

        item(key = "dayListHeader") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(AppLang.t("${dateIso.take(10)} 的流水", "Entries on ${dateIso.take(10)}"), fontFamily = Sans, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Ink)
                    Text(
                        AppLang.t("当天 ${dayList.size} 笔 · 合计 ¥%.2f".format(dayTotal), "${dayList.size} entries · total ¥%.2f".format(dayTotal)),
                        fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft
                    )
                }
            }
        }

        if (dayList.isEmpty()) {
            item(key = "dayEmpty") {
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(CardWhite.copy(alpha = 0.72f))
                        .border(1.dp, Line.copy(alpha = 0.8f), RoundedCornerShape(22.dp)).padding(vertical = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(AppLang.t("这一天还没有流水", "No expenses on this day yet"), fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = InkSoft)
                    Spacer(Modifier.height(3.dp))
                    Text(AppLang.t("上面点好金额与分类，再点「记一笔」", "Pick an amount and category above, then tap Add"), fontFamily = Sans, fontSize = 10.5.sp, color = InkFaint)
                }
            }
        } else {
            items(items = dayList, key = { it.id }) { e ->
                LedgerRow(entry = e, onDelete = { state.deleteLedger(e.id) })
            }
        }

        item(key = "monthAll") {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(CardWhite).border(1.dp, Line.copy(alpha = 0.8f), RoundedCornerShape(24.dp)).padding(14.dp)) {
                Row(
                    Modifier.fillMaxWidth().clickable { showMonthAll = !showMonthAll },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(AppLang.t("本月全部流水", "All entries this month"), fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink)
                        Text(
                            AppLang.t("${monthList.size} 笔 · 合计 ¥%.2f".format(monthTotal), "${monthList.size} entries · total ¥%.2f".format(monthTotal)),
                            fontFamily = Sans, fontSize = 10.sp, color = InkSoft
                        )
                    }
                    Text(if (showMonthAll) AppLang.t("收起", "Fold") else AppLang.t("展开", "Open"), fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Teal)
                }
                if (showMonthAll) {
                    Spacer(Modifier.height(8.dp))
                    // 按分类汇总
                    val byCat = monthList.groupBy { it.category }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        LEDGER_CATS.forEach { c ->
                            val sum = byCat[c.zh]?.sumOf { it.amount } ?: 0.0
                            if (sum > 0) {
                                Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(parseHex(c.hex, Teal).copy(alpha = 0.10f)).padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(AppLang.t(c.zh, c.en), fontFamily = Sans, fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = parseHex(c.hex, Teal))
                                    Text("¥%.0f".format(sum), fontFamily = Display, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Ink)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    monthList.forEach { e ->
                        LedgerRow(entry = e, onDelete = { state.deleteLedger(e.id) }, compact = true)
                    }
                }
            }
        }
    }
}

@Composable
private fun DateChip(label: String, active: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(50)).background(if (active) Lime else PaperDeep)
            .clickable(onClick = onClick).padding(horizontal = 13.dp, vertical = 7.dp)
    ) {
        Text(label, fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (active) OnLime else Ink)
    }
}

@Composable
private fun LedgerRow(entry: com.zhaoxi.app.data.LedgerEntry, onDelete: () -> Unit, compact: Boolean = false) {
    val c = parseHex(ledgerCatHex(entry.category), Teal)
    Row(
        Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(14.dp)).background(if (compact) Paper else CardWhite)
            .border(1.dp, if (compact) Color.Transparent else Line.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(26.dp).clip(RoundedCornerShape(9.dp)).background(c.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
            Text(ledgerCatLabel(entry.category).take(1), fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = c)
        }
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(
                ledgerCatLabel(entry.category) + if (entry.note.isNotBlank()) " · ${entry.note}" else "",
                fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink, maxLines = 1
            )
            Text(entry.date, fontFamily = Sans, fontSize = 9.5.sp, color = InkFaint)
        }
        Text((if (entry.isIncome) "+¥" else "¥") + "%.2f".format(entry.amount), fontFamily = Display, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (entry.isIncome) com.zhaoxi.app.ui.theme.TealStrong else Ink)
        Spacer(Modifier.width(8.dp))
        Box(
            Modifier.size(28.dp).clip(CircleShape).background(CoralSoft).clickable(onClick = onDelete),
            contentAlignment = Alignment.Center
        ) { Icon(Icons.Rounded.DeleteOutline, AppLang.t("删除这笔", "Delete entry"), tint = Coral, modifier = Modifier.size(14.dp)) }
    }
}

@Composable
private fun MonthGrid(
    month: YearMonth,
    today: LocalDate,
    selected: LocalDate,
    byDate: Map<String, List<TaskItem>>,
    extraDots: Map<String, List<Color>> = emptyMap(),
    birthdayDates: Set<String> = emptySet(),
    onSelect: (LocalDate) -> Unit
) {
    val start = remember(month) {
        month.atDay(1).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    }
    val cells = remember(month) { List(42) { start.plusDays(it.toLong()) } }
    Column(Modifier.fillMaxSize()) {
        for (row in 0 until 6) {
            Row(Modifier.fillMaxWidth().height(48.dp)) {
                for (col in 0 until 7) {
                    val date = cells[row * 7 + col]
                    val inMonth = YearMonth.from(date) == month
                    val isSelected = date == selected
                    val isToday = date == today
                    val dayTasks = byDate[date.iso()].orEmpty()
                    val overdue = date.isBefore(today) && dayTasks.any { !it.done }
                    val bg by animateColorAsState(
                        when {
                            isSelected -> InkSolid
                            isToday -> Lime
                            date.iso() in birthdayDates -> AmberSoft
                            else -> Color.Transparent
                        },
                        tween(200), label = "calCellBg"
                    )
                    val numColor by animateColorAsState(
                        when {
                            isSelected -> Color.White
                            !inMonth -> InkFaint.copy(alpha = 0.45f)
                            overdue -> Coral
                            isToday -> InkSolid
                            else -> Ink
                        },
                        tween(200), label = "calCellNum"
                    )
                    val scale by animateFloatAsState(
                        if (isSelected) 1f else 0.92f,
                        spring(dampingRatio = 0.55f, stiffness = 520f),
                        label = "calCellScale"
                    )
                    val extra = extraDots[date.iso()].orEmpty()
                    val dots = (dayTasks.map { it.type }.distinct().take(3).map { it.color() } + extra).distinct().take(4)
                    val allDone = dayTasks.isNotEmpty() && dayTasks.all { it.done } && extra.isEmpty()
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSelect(date) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .scale(scale)
                                .clip(CircleShape)
                                .background(bg),
                            contentAlignment = Alignment.Center
                        ) {
                                if (date.iso() in birthdayDates && !isSelected) {
                                    Text("🎂", fontFamily = Sans, fontSize = 9.sp, modifier = Modifier.align(Alignment.TopEnd).padding(top = 1.dp, end = 2.dp))
                                }
                                Text(
                                    date.dayOfMonth.toString(),
                                fontFamily = Display,
                                fontSize = 15.5.sp,
                                fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.SemiBold,
                                color = numColor
                            )
                        }
                        Spacer(Modifier.height(3.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (dots.isEmpty()) {
                                Box(Modifier.size(4.dp))
                            } else {
                                dots.forEach { c ->
                                    Box(
                                        Modifier
                                            .size(4.dp)
                                            .clip(CircleShape)
                                            .background(if (inMonth) c.copy(alpha = if (allDone) 0.42f else 1f) else c.copy(alpha = 0.28f))
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PastHistoryPage(state: ZhaoxiState, today: LocalDate) {
    val past = remember(state.data.tasks, today) { com.zhaoxi.app.data.ScheduleTools.pastTasks(state.data.tasks, today) }
    val unfinished = past.count { !it.done }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 158.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "pastSummary") {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(22.dp)).padding(14.dp)) {
                Text(AppLang.t("往期任务都归到这里", "Past-dated tasks live here"), fontFamily = Sans, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Ink)
                Spacer(Modifier.height(4.dp))
                Text(AppLang.t("共 ${past.size} 件往期事项（未完成 $unfinished 件）。它们不再挤进今日重点，也不会被自动删除。",
                    "${past.size} past items ($unfinished unfinished). Never auto-deleted."), fontFamily = Sans, fontSize = 11.sp, lineHeight = 16.sp, color = InkSoft)
                if (unfinished > 0) {
                    Spacer(Modifier.height(10.dp))
                    Box(Modifier.clip(RoundedCornerShape(50)).background(InkSolid).clickable {
                        val (next, _) = com.zhaoxi.app.data.ScheduleTools.movePastToToday(state.data.tasks, today)
                        state.replaceTasks(next)
                    }.padding(horizontal = 14.dp, vertical = 8.dp)) {
                        Text(AppLang.t("把未完成往期移到今天", "Move unfinished to today"), fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Lime)
                    }
                    Spacer(Modifier.width(8.dp))
                    var confirmClean by remember { mutableStateOf(false) }
                    Box(Modifier.clip(RoundedCornerShape(50)).background(CoralSoft).clickable { confirmClean = true }.padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Text("清理过期旧任务", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Ink)
                    }
                    if (confirmClean) {
                        com.zhaoxi.app.ui.components.AnimatedAppDialog(onDismissRequest = { confirmClean = false }) {
                            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(CardWhite).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text("删除这 ${unfinished} 条过期的未完成旧任务？", fontFamily = Sans, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Ink)
                                Text("只删除日期早于今天的未完成事项（共 $unfinished 条），已完成的历史记录保留不动。删除后不可恢复，确认清理吗？", fontFamily = Sans, fontSize = 12.sp, lineHeight = 18.sp, color = InkSoft)
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Box(Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(14.dp)).background(PaperDeep).clickable { confirmClean = false }, contentAlignment = Alignment.Center) {
                                        Text("先留着", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink)
                                    }
                                    Box(Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(14.dp)).background(InkSolid).clickable {
                                        state.removeTasks(past.filter { !it.done }.map { it.id })
                                        confirmClean = false
                                    }, contentAlignment = Alignment.Center) {
                                        Text("确认删除旧项", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Lime)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        if (past.isEmpty()) {
            item(key = "pastEmpty") {
                Text(AppLang.t("目前没有往期任务。新用户也不会预置示例任务。", "No past tasks. Fresh installs contain zero sample tasks."), fontFamily = Sans, fontSize = 12.sp, color = InkSoft)
            }
        }
        items(items = past, key = { it.id }) { t ->
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CardWhite).border(1.dp, Line.copy(alpha = 0.8f), RoundedCornerShape(20.dp)).padding(12.dp)) {
                TaskCard(task = t, onClick = {}, onToggle = { state.toggleTask(t.id) })
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(t.date + " · " + (if (t.isProcessItem) (if (t.done) "已结束（自动）" else "进行中/待开始") else (if (t.done) "已完成" else "未完成")), fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft, modifier = Modifier.weight(1f))
                    if (!t.done) {
                        Text(AppLang.t("移到今天", "Move to today"), fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Teal,
                            modifier = Modifier.clip(RoundedCornerShape(50)).background(TealSoft).clickable { state.updateTask(t.copy(date = today.toString())) }.padding(horizontal = 10.dp, vertical = 5.dp))
                    }
                }
            }
        }
    }
}

private fun LocalDate.zhWeekLabel(): String = when (dayOfWeek.value) {
    1 -> "周一"; 2 -> "周二"; 3 -> "周三"; 4 -> "周四"; 5 -> "周五"; 6 -> "周六"; else -> "周日"
}
