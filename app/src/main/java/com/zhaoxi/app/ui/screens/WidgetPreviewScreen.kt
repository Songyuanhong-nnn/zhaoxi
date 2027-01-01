package com.zhaoxi.app.ui.screens

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddToHomeScreen
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BatteryFull
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import com.zhaoxi.app.ui.components.Text
import com.zhaoxi.app.ui.components.blockTouches
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhaoxi.app.data.Habit
import com.zhaoxi.app.data.TaskStore
import com.zhaoxi.app.data.iso
import com.zhaoxi.app.data.zhShort
import com.zhaoxi.app.data.zhWeek
import com.zhaoxi.app.state.ZhaoxiState
import com.zhaoxi.app.ui.components.CircleIconButton
import com.zhaoxi.app.ui.components.PillTag
import com.zhaoxi.app.ui.theme.CardWhite
import com.zhaoxi.app.ui.theme.OnLime
import com.zhaoxi.app.ui.theme.Coral
import com.zhaoxi.app.ui.theme.Display
import com.zhaoxi.app.ui.theme.Ink
import com.zhaoxi.app.ui.theme.InkFaint
import com.zhaoxi.app.ui.theme.InkSoft
import com.zhaoxi.app.ui.theme.Lime
import com.zhaoxi.app.ui.theme.Line
import com.zhaoxi.app.ui.theme.Paper
import com.zhaoxi.app.ui.theme.Teal
import com.zhaoxi.app.ui.theme.TealSoft
import com.zhaoxi.app.ui.theme.PaperDeep
import com.zhaoxi.app.ui.theme.Pine
import com.zhaoxi.app.ui.theme.Sans
import com.zhaoxi.app.widget.TodayWidgetProvider
import java.time.LocalDate
import java.time.YearMonth
import com.zhaoxi.app.ui.theme.InkSolid

@Composable
fun WidgetPreviewScreen(
    state: ZhaoxiState,
    onClose: () -> Unit,
    onBanner: (String) -> Unit,
    onCelebrate: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val today = remember { LocalDate.now() }
    val todayIso = today.iso()
    val month = remember { YearMonth.from(today) }
    val habits = state.data.habits
    val active = habits.firstOrNull { it.id == state.data.activeHabitId } ?: habits.firstOrNull()
    var selectedIso by rememberSaveable { mutableStateOf(todayIso) }
    val selected = remember(selectedIso) { runCatching { LocalDate.parse(selectedIso) }.getOrDefault(today) }

    fun pinWidget() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            onBanner("当前系统版本不支持一键添加，请长按桌面空白手动添加")
            return
        }
        val manager = AppWidgetManager.getInstance(context)
        if (!manager.isRequestPinAppWidgetSupported) {
            onBanner("当前桌面不支持一键添加，请长按桌面空白 → 小部件 → 朝夕")
            return
        }
        val ok = manager.requestPinAppWidget(ComponentName(context, TodayWidgetProvider::class.java), null, null)
        onBanner(if (ok) "已发起添加，请在桌面确认放置" else "未能发起添加，请长按桌面空白手动添加")
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Paper)
            .blockTouches()
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(54.dp).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CircleIconButton(Icons.Rounded.ArrowBack, "返回", onClose, size = 38.dp)
            Text(
                "习惯日历组件",
                fontFamily = Sans,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Bold,
                color = Ink,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Center
            )
            PillTag("4 × 4", Lime, OnLime)
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
        ) {
            Spacer(Modifier.height(8.dp))
            Text(
                "HABIT CALENDAR WIDGET",
                fontFamily = Sans,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.8.sp,
                color = Coral
            )
            Spacer(Modifier.height(7.dp))
            Text("把习惯，钉在桌面上。", fontFamily = Sans, fontSize = 27.sp, fontWeight = FontWeight.Bold, color = Ink)
            Spacer(Modifier.height(6.dp))
            Text(
                "4×4 习惯日历：左上角切换学习、锻炼、戒瘾等标签，在月历上点日期直接打卡，底部按钮一键签到。下面是可操作的实时预览。",
                fontFamily = Sans,
                fontSize = 12.5.sp,
                lineHeight = 19.sp,
                color = InkSoft
            )
            Spacer(Modifier.height(16.dp))

            // 手机桌面预览
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(18.dp, RoundedCornerShape(40.dp), clip = false, ambientColor = Ink.copy(alpha = 0.18f), spotColor = Ink.copy(alpha = 0.22f))
                    .clip(RoundedCornerShape(40.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFF1C2B45), Color(0xFF352A52), Color(0xFF122A2B))))
            ) {
                Canvas(Modifier.matchParentSize()) {
                    val w = size.width
                    val h = size.height
                    drawCircle(
                        brush = Brush.radialGradient(listOf(Color(0xFFFF6B4A).copy(alpha = 0.42f), Color.Transparent), center = Offset(w * 0.92f, h * 0.06f), radius = w * 0.62f),
                        radius = w * 0.62f,
                        center = Offset(w * 0.92f, h * 0.06f)
                    )
                    drawCircle(
                        brush = Brush.radialGradient(listOf(Color(0xFF7C6CFF).copy(alpha = 0.40f), Color.Transparent), center = Offset(w * 0.05f, h * 0.55f), radius = w * 0.58f),
                        radius = w * 0.58f,
                        center = Offset(w * 0.05f, h * 0.55f)
                    )
                    drawCircle(
                        brush = Brush.radialGradient(listOf(Color(0xFF2FAE9A).copy(alpha = 0.30f), Color.Transparent), center = Offset(w * 0.8f, h * 0.95f), radius = w * 0.55f),
                        radius = w * 0.55f,
                        center = Offset(w * 0.8f, h * 0.95f)
                    )
                }
                Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp)) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("09:41", fontFamily = Display, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        Spacer(Modifier.weight(1f))
                        Icon(Icons.Rounded.SignalCellularAlt, null, tint = Color.White, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(5.dp))
                        Icon(Icons.Rounded.Wifi, null, tint = Color.White, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(5.dp))
                        Icon(Icons.Rounded.BatteryFull, null, tint = Color.White, modifier = Modifier.size(17.dp))
                    }
                    Spacer(Modifier.height(14.dp))

                    WidgetCalendarCard(
                        month = month,
                        today = today,
                        active = active,
                        habits = habits,
                        selected = selected,
                        onSelectHabit = { state.selectHabit(it) },
                        onDayClick = { date ->
                            if (active == null) {
                                onBanner("请先到「习惯日历」创建一个项目")
                            } else if (date.isAfter(today)) {
                                onBanner("未来的日期还不能打卡")
                            } else {
                                val iso = date.iso()
                                val nowChecked = state.toggleHabitDate(active.id, iso)
                                selectedIso = iso
                                if (date == today) {
                                    if (nowChecked) {
                                        onCelebrate()
                                        onBanner("「${active.name}」今日已打卡")
                                    } else {
                                        onBanner("已取消「${active.name}」今日打卡")
                                    }
                                } else {
                                    onBanner(if (nowChecked) "已为 ${date.zhShort()} 补卡" else "已取消 ${date.zhShort()} 的打卡")
                                }
                            }
                        },
                        onPrimary = {
                            if (active == null) {
                                onBanner("请先到「习惯日历」创建一个项目")
                            } else {
                                val nowChecked = state.toggleHabitDate(active.id, selectedIso)
                                if (selected == today) {
                                    if (nowChecked) {
                                        onCelebrate()
                                        onBanner("「${active.name}」今日已打卡")
                                    } else {
                                        onBanner("已取消「${active.name}」今日打卡")
                                    }
                                } else {
                                    onBanner(if (nowChecked) "已为 ${selected.zhShort()} 补卡" else "已取消 ${selected.zhShort()} 的打卡")
                                }
                            }
                        }
                    )

                    Spacer(Modifier.height(16.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(6.dp).clip(CircleShape).background(Lime))
                        Spacer(Modifier.width(5.dp))
                        Text(
                            "实时预览 · 点标签切换项目，点日期即可打卡",
                            fontFamily = Sans,
                            fontSize = 10.5.sp,
                            color = Color.White.copy(alpha = 0.82f)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
            Spacer(Modifier.height(16.dp))

            // 一键添加
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .shadow(12.dp, RoundedCornerShape(22.dp), clip = false, ambientColor = Pine.copy(alpha = 0.22f), spotColor = Pine.copy(alpha = 0.26f))
                    .clip(RoundedCornerShape(22.dp))
                    .background(InkSolid)
                    .clickable(onClick = { pinWidget() })
                    .padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(34.dp).clip(CircleShape).background(Lime), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.AddToHomeScreen, null, tint = OnLime, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(11.dp))
                Column(Modifier.weight(1f)) {
                    Text("一键添加到桌面", fontFamily = Sans, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Text("调用系统「请求固定组件」，确认后直接放到桌面", fontFamily = Sans, fontSize = 10.sp, color = Color.White.copy(alpha = 0.6f))
                }
                Text("4×4", fontFamily = Display, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Lime)
            }
            Spacer(Modifier.height(12.dp))

            // 规格
            val shape = RoundedCornerShape(26.dp)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(CardWhite)
                    .border(1.dp, Line.copy(alpha = 0.8f), shape)
                    .padding(16.dp)
            ) {
                Text("组件规格", fontFamily = Sans, fontSize = 15.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SpecCell(Icons.Rounded.Widgets, "尺寸", "4×4 格", Modifier.weight(1f))
                    SpecCell(Icons.Rounded.TouchApp, "交互", "标签 + 日期", Modifier.weight(1f))
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SpecCell(Icons.Rounded.Check, "数据", "与 App 同步", Modifier.weight(1f))
                    SpecCell(Icons.Rounded.AddToHomeScreen, "上桌", "一键添加", Modifier.weight(1f))
                }
            }
            Spacer(Modifier.height(12.dp))

            // v2.14.8 新增：每日任务一览 & 快捷签到 桌面组件（一键添加）
            Column(
                modifier = Modifier.fillMaxWidth().clip(shape).background(CardWhite).border(1.dp, Line.copy(alpha = 0.8f), shape).padding(16.dp)
            ) {
                Text("更多朝夕桌面组件", fontFamily = Sans, fontSize = 15.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                Spacer(Modifier.height(4.dp))
                Text("除了习惯日历，还可以把下面组件放到桌面，数据与 App 实时同步。", fontFamily = Sans, fontSize = 11.sp, color = InkSoft)
                Spacer(Modifier.height(12.dp))

                val tToday = state.data.tasks.filter { it.date == todayIso }.sortedWith(compareBy({ it.done }, { it.time ?: "99:99" }))
                val doneToday = tToday.count { it.done }
                // 1. 每日任务一览
                // 预览卡模拟桌面真实米黄底（#FBF6E6），文字必须固定深色系，不能用随深色模式反白的 Ink/InkSoft
                val wInk = Color(0xFF14231D); val wSoft = Color(0xFF5A6660); val wFaint = Color(0xFF7C8781); val wTeal = Color(0xFF0E9B82)
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0xFFFBF6E6)).padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("今日任务一览 · $todayIso", fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = wInk, modifier = Modifier.weight(1f), maxLines = 1)
                        Text("$doneToday/${tToday.size}", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = wTeal, modifier = Modifier.padding(end = 8.dp))
                        Box(Modifier.clip(RoundedCornerShape(6.dp)).background(if (todayIso in state.data.checkins) Color(0xFFDFF3EE) else Color(0xFF14231D)).padding(horizontal = 10.dp, vertical = 5.dp)) {
                            Text(if (todayIso in state.data.checkins) "✓ 已签到" else "签到", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = if (todayIso in state.data.checkins) wTeal else Lime)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    val previewRows = tToday.take(4)
                    if (previewRows.isEmpty()) Text("今天还没有安排 · 点我记录一件", fontFamily = Sans, fontSize = 11.sp, color = wSoft)
                    previewRows.forEach { t ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(if (t.done) "✔" else "○", fontFamily = Sans, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (t.done) wTeal else wFaint, modifier = Modifier.size(24.dp))
                            Text("${if (t.done) "（已完成） " else ""}${t.time ?: "全天"}  ${t.title}", fontFamily = Sans, fontSize = 11.5.sp, color = if (t.done) wFaint else wInk, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Box(
                    Modifier.fillMaxWidth().height(42.dp).clip(RoundedCornerShape(12.dp)).background(InkSolid)
                        .clickable {
                            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) onBanner("请长按桌面空白 → 小部件 → 每日任务一览 手动添加")
                            else {
                                val mgr = AppWidgetManager.getInstance(context)
                                val ok = mgr != null && mgr.isRequestPinAppWidgetSupported && mgr.requestPinAppWidget(ComponentName(context, com.zhaoxi.app.widget.TaskListWidgetProvider::class.java), null, null)
                                onBanner(if (ok) "已发起添加「每日任务一览」，请在桌面确认放置" else "当前桌面不支持一键添加，请长按桌面空白手动添加")
                            }
                        },
                    contentAlignment = Alignment.Center
                ) { Text("添加「每日任务一览」到桌面", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Lime) }

                Spacer(Modifier.height(16.dp))
                // 2. 快捷签到
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0xFFFBF6E6)).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("快捷签到（独立窄条）", fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = wInk)
                        Text("连续 ${TaskStore.streak(state.data.checkins, today)} 天 · 任务 $doneToday/${tToday.size}", fontFamily = Sans, fontSize = 10.5.sp, color = wSoft)
                    }
                    Box(Modifier.clip(RoundedCornerShape(8.dp)).background(Color(0xFFDFF3EE)).padding(horizontal = 12.dp, vertical = 6.dp)) {
                        Text("一键签到", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = wTeal)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Box(
                    Modifier.fillMaxWidth().height(42.dp).clip(RoundedCornerShape(12.dp)).background(PaperDeep)
                        .clickable {
                            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) onBanner("请长按桌面空白 → 小部件 → 朝夕快捷签到 手动添加")
                            else {
                                val mgr = AppWidgetManager.getInstance(context)
                                val ok = mgr != null && mgr.isRequestPinAppWidgetSupported && mgr.requestPinAppWidget(ComponentName(context, com.zhaoxi.app.widget.CheckInWidgetProvider::class.java), null, null)
                                onBanner(if (ok) "已发起添加「快捷签到」，请在桌面确认放置" else "当前桌面不支持一键添加，请长按桌面空白手动添加")
                            }
                        },
                    contentAlignment = Alignment.Center
                ) { Text("添加「快捷签到」到桌面", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink) }
            }
            Spacer(Modifier.height(12.dp))

            // 3. 本周专注热力图组件（与一周复盘同一数据）
            Column(
                modifier = Modifier.fillMaxWidth().clip(shape).background(CardWhite).border(1.dp, Line.copy(alpha = 0.8f), shape).padding(16.dp)
            ) {
                Text("本周专注热力图", fontFamily = Sans, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Ink)
                Text("每日晶石色阶 + 时段×星期热力矩阵，点击直达一周复盘", fontFamily = Sans, fontSize = 11.sp, color = InkSoft, modifier = Modifier.padding(top = 4.dp, bottom = 10.dp))
                Box(
                    Modifier.fillMaxWidth().height(42.dp).clip(RoundedCornerShape(12.dp)).background(PaperDeep)
                        .clickable {
                            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) onBanner("请长按桌面空白 → 小部件 → 本周专注热力图 手动添加")
                            else {
                                val mgr = AppWidgetManager.getInstance(context)
                                val ok = mgr != null && mgr.isRequestPinAppWidgetSupported && mgr.requestPinAppWidget(ComponentName(context, com.zhaoxi.app.widget.FocusHeatmapWidgetProvider::class.java), null, null)
                                onBanner(if (ok) "已发起添加「本周专注热力图」，请在桌面确认放置" else "当前桌面不支持一键添加，请长按桌面空白手动添加")
                            }
                        },
                    contentAlignment = Alignment.Center
                ) { Text("添加「本周专注热力图」到桌面", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink) }
            }
            Spacer(Modifier.height(12.dp))

            // 添加步骤
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(CardWhite)
                    .border(1.dp, Line.copy(alpha = 0.8f), shape)
                    .padding(16.dp)
            ) {
                Text("如何添加到桌面", fontFamily = Sans, fontSize = 15.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                Spacer(Modifier.height(12.dp))
                StepRow("1", "点上方「一键添加到桌面」", "系统弹出确认框时点「添加」；若桌面不支持一键添加，请看下一步手动添加。")
                StepRow("2", "或手动进入桌面编辑", "长按桌面空白处；小米 / HyperOS 可双指捏合，HarmonyOS 2–4 长按空白或双指捏合。")
                StepRow("3", "找到「朝夕 · 习惯日历」/「每日任务一览」/「快捷签到」", "搜索「朝夕」更快；Android 叫「小部件」，小米叫「桌面小部件」，HarmonyOS 2–4 叫「窗口小工具」或「服务卡片」。")
                Spacer(Modifier.height(4.dp))
                Text(
                    "说明：APK 已注册标准 4×4 AppWidget（previewLayout + previewImage），无需额外插件。Android 8.0+、小米 HyperOS / MIUI、HarmonyOS 2–4（兼容 Android 应用）均可安装并添加；HarmonyOS NEXT 不再兼容 APK，需要单独的鸿蒙原生版本。",
                    fontFamily = Sans,
                    fontSize = 10.8.sp,
                    lineHeight = 16.sp,
                    color = InkFaint
                )
            }
            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(InkSolid)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(34.dp).clip(CircleShape).background(Lime), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Widgets, null, tint = OnLime, modifier = Modifier.size(17.dp))
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    "在桌面点日期打卡或取消，数据与 App 内「习惯日历」实时同步；每天 21:00 的签到提醒可在「我的」里调整或关闭。",
                    fontFamily = Sans,
                    fontSize = 11.5.sp,
                    lineHeight = 17.sp,
                    color = Color.White.copy(alpha = 0.82f)
                )
            }
            Spacer(Modifier.height(26.dp))
        }
    }
}

@Composable
private fun WidgetCalendarCard(
    month: YearMonth,
    today: LocalDate,
    active: Habit?,
    habits: List<Habit>,
    selected: LocalDate,
    onSelectHabit: (String) -> Unit,
    onDayClick: (LocalDate) -> Unit,
    onPrimary: () -> Unit
) {
    val shape = RoundedCornerShape(28.dp)
    val tabs = orderedTabs(habits, active?.id)
    val records = active?.records ?: emptySet()
    val firstOffset = month.atDay(1).dayOfWeek.value - 1
    val length = month.lengthOfMonth()
    val streak = if (active != null) TaskStore.habitStreak(active.records, today) else 0
    val monthCount = records.count { it.startsWith(month.toString()) }
    val selectedChecked = selected.iso() in records

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(14.dp, shape, clip = false, ambientColor = Color.Black.copy(alpha = 0.25f), spotColor = Color.Black.copy(alpha = 0.3f))
            .clip(shape)
            .background(Brush.linearGradient(listOf(Color(0xFF1A4640), Color(0xFF102E2C), Color(0xFF0A1D1E))))
            .border(1.dp, Color.White.copy(alpha = 0.10f), shape)
    ) {
        Canvas(Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            drawCircle(
                brush = Brush.radialGradient(listOf(Color(0xFFFFA36B).copy(alpha = 0.24f), Color.Transparent), center = Offset(w * 0.96f, h * 0.02f), radius = w * 0.55f),
                radius = w * 0.55f,
                center = Offset(w * 0.96f, h * 0.02f)
            )
            drawCircle(
                brush = Brush.radialGradient(listOf(Lime.copy(alpha = 0.12f), Color.Transparent), center = Offset(w * 0.04f, h * 1.0f), radius = w * 0.45f),
                radius = w * 0.45f,
                center = Offset(w * 0.04f, h * 1.0f)
            )
        }
        Column(Modifier.fillMaxWidth().padding(start = 13.dp, end = 13.dp, top = 12.dp, bottom = 11.dp)) {
            // 标签栏
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (tabs.isEmpty()) {
                        Text("还没有习惯项目", fontFamily = Sans, fontSize = 10.sp, color = Color.White.copy(alpha = 0.6f))
                    } else {
                        tabs.forEach { habit ->
                            val isActive = habit.id == active?.id
                            val bg by animateColorAsState(if (isActive) Lime else Color.White.copy(alpha = 0.10f), tween(200), label = "tabBg")
                            val fg by animateColorAsState(if (isActive) InkSolid else Color(0xFFF7F4EC), tween(200), label = "tabFg")
                            Box(
                                modifier = Modifier
                                    .height(25.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(bg)
                                    .then(if (isActive) Modifier else Modifier.border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(11.dp)))
                                    .clickable { onSelectHabit(habit.id) }
                                    .padding(horizontal = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(habit.name, fontFamily = Sans, fontSize = 9.8.sp, fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium, color = fg, maxLines = 1)
                            }
                        }
                        Text("›", fontFamily = Sans, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.7f))
                    }
                }
                Text(
                    "${month.monthValue} 月 · ${month.year}",
                    fontFamily = Display,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Lime,
                    maxLines = 1
                )
            }
            Spacer(Modifier.height(7.dp))

            if (active == null) {
                Box(Modifier.fillMaxWidth().height(170.dp), contentAlignment = Alignment.Center) {
                    Text("还没有习惯项目\n到「习惯日历」里创建一个", fontFamily = Sans, fontSize = 12.sp, lineHeight = 19.sp, color = Color.White.copy(alpha = 0.66f), textAlign = TextAlign.Center)
                }
                return@Column
            }

            // 星期
            Row(Modifier.fillMaxWidth()) {
                listOf("一", "二", "三", "四", "五", "六", "日").forEachIndexed { i, c ->
                    Text(
                        c,
                        fontFamily = Sans,
                        fontSize = 8.5.sp,
                        color = if (i < 5) Color(0xFFF7F4EC).copy(alpha = 0.5f) else Color(0xFFFF8A6E).copy(alpha = 0.82f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Spacer(Modifier.height(3.dp))

            // 6 行日期
            for (r in 0 until 6) {
                Row(Modifier.fillMaxWidth().height(30.dp).padding(vertical = 1.5.dp)) {
                    for (c in 0 until 7) {
                        val index = r * 7 + c
                        val day = index - firstOffset + 1
                        if (day !in 1..length) {
                            Spacer(Modifier.weight(1f).padding(horizontal = 2.dp))
                        } else {
                            val date = month.atDay(day)
                            val iso = date.iso()
                            val checked = iso in records
                            val isToday = date == today
                            val isSelected = date == selected
                            val future = date.isAfter(today)
                            val bg = when {
                                checked && isSelected -> Lime
                                checked -> Lime
                                isSelected -> Coral
                                isToday -> Color.White.copy(alpha = 0.08f)
                                else -> Color.Transparent
                            }
                            val fg = when {
                                checked -> Ink
                                isSelected || isToday -> Color.White
                                future -> Color(0xFFF7F4EC).copy(alpha = 0.6f)
                                date.dayOfWeek.value >= 6 -> Color(0xFFFF8A6E)
                                else -> Color(0xFFF7F4EC)
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxSize()
                                    .padding(horizontal = 2.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(bg)
                                    .then(
                                        when {
                                            checked && isSelected -> Modifier.border(1.6.dp, Coral, RoundedCornerShape(8.dp))
                                            isToday && !checked -> Modifier.border(1.2.dp, Lime, RoundedCornerShape(8.dp))
                                            else -> Modifier
                                        }
                                    )
                                    .clickable { onDayClick(date) },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(day.toString(), fontFamily = Display, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = fg)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))

            // 底部
            Row(Modifier.fillMaxWidth().height(46.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        if (selected == today) "今天 · ${selected.zhShort()} ${selected.zhWeek()}" else "${selected.zhShort()} ${selected.zhWeek()}",
                        fontFamily = Sans,
                        fontSize = 11.2.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFF7F4EC),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        "${active.name} · 连续 $streak 天 · 本月 $monthCount 天",
                        fontFamily = Sans,
                        fontSize = 9.3.sp,
                        color = Color(0xFFF7F4EC).copy(alpha = 0.7f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(8.dp))
                val btnBg by animateColorAsState(if (selectedChecked) Color(0xFF254C3F) else Lime, tween(220), label = "wActionBg")
                val btnFg by animateColorAsState(if (selectedChecked) Lime else OnLime, tween(220), label = "wActionFg")
                Box(
                    modifier = Modifier
                        .width(86.dp)
                        .height(36.dp)
                        .clip(RoundedCornerShape(19.dp))
                        .background(btnBg)
                        .then(if (selectedChecked) Modifier.border(1.2.dp, Lime, RoundedCornerShape(19.dp)) else Modifier)
                        .clickable(onClick = onPrimary),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        when {
                            selectedChecked -> "已打卡"
                            selected == today -> "今日打卡"
                            else -> "补卡"
                        },
                        fontFamily = Sans,
                        fontSize = 11.8.sp,
                        fontWeight = FontWeight.Bold,
                        color = btnFg
                    )
                }
            }
        }
    }
}

private fun orderedTabs(habits: List<Habit>, activeId: String?): List<Habit> {
    if (habits.size <= 3) return habits
    val activeIdx = habits.indexOfFirst { it.id == activeId }
    if (activeIdx < 0 || activeIdx < 3) return habits.take(3)
    val swapped = habits.toMutableList()
    val tmp = swapped[0]
    swapped[0] = swapped[activeIdx]
    swapped[activeIdx] = tmp
    return swapped.take(3)
}

@Composable
private fun SpecCell(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, value: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.clip(RoundedCornerShape(18.dp)).background(Paper).padding(horizontal = 11.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(30.dp).clip(RoundedCornerShape(10.dp)).background(CardWhite), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Ink, modifier = Modifier.size(16.dp))
        }
        Spacer(Modifier.width(8.dp))
        Column {
            Text(title, fontFamily = Sans, fontSize = 9.5.sp, color = InkFaint)
            Text(value, fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = Ink)
        }
    }
}

@Composable
private fun StepRow(number: String, title: String, body: String) {
    Row(modifier = Modifier.fillMaxWidth().padding(bottom = 11.dp), verticalAlignment = Alignment.Top) {
        Box(Modifier.size(24.dp).clip(CircleShape).background(Lime), contentAlignment = Alignment.Center) {
            Text(number, fontFamily = Display, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = OnLime)
        }
        Spacer(Modifier.width(10.dp))
        Column {
            Text(title, fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Ink)
            Spacer(Modifier.height(2.dp))
            Text(body, fontFamily = Sans, fontSize = 11.sp, lineHeight = 17.sp, color = InkSoft)
        }
    }
}
