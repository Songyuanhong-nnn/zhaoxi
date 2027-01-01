package com.zhaoxi.app.ui.screens
import com.zhaoxi.app.ui.components.AnimatedAppDialog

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.zhaoxi.app.data.WeeklyReview
import com.zhaoxi.app.state.ZhaoxiState
import com.zhaoxi.app.ui.AppLang
import com.zhaoxi.app.ui.components.Text
import com.zhaoxi.app.ui.theme.Amber
import com.zhaoxi.app.ui.theme.AmberSoft
import com.zhaoxi.app.ui.theme.CardWhite
import com.zhaoxi.app.ui.theme.Coral
import com.zhaoxi.app.ui.theme.CoralSoft
import com.zhaoxi.app.ui.theme.Display
import com.zhaoxi.app.ui.theme.Ink
import com.zhaoxi.app.ui.theme.InkFaint
import com.zhaoxi.app.ui.theme.InkSoft
import com.zhaoxi.app.ui.theme.InkSolid
import com.zhaoxi.app.ui.theme.Lime
import com.zhaoxi.app.ui.theme.Line
import com.zhaoxi.app.ui.theme.Paper
import com.zhaoxi.app.ui.theme.Sans
import com.zhaoxi.app.ui.theme.Teal
import com.zhaoxi.app.ui.theme.TealSoft
import java.time.LocalDate

/** v2.10：一周复盘 —— 给学生的自习总结，也给上班族的周报素材，一键复制 / 分享。 */
@Composable
fun WeeklyReviewScreen(state: ZhaoxiState, onClose: () -> Unit) {
    val ctx = LocalContext.current
    var offset by remember { mutableIntStateOf(0) }
    val today = remember { LocalDate.now() }
    val s = remember(offset, state.data) { WeeklyReview.build(state.data, today, offset) }
    val en = AppLang.code == "en"
    val dayLabels = if (en) listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun") else listOf("一", "二", "三", "四", "五", "六", "日")
    val maxFocus = (s.focusByDay.maxOrNull() ?: 0).coerceAtLeast(30)

    AnimatedAppDialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(Paper)) {
            Column(Modifier.fillMaxSize().statusBarsPadding()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(40.dp).clip(CircleShape).background(CardWhite).border(1.dp, Line, CircleShape).clickable(onClick = onClose), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.ArrowBack, AppLang.t("返回", "Back"), tint = Ink, modifier = Modifier.size(20.dp))
                    }
                    Spacer(Modifier.width(11.dp))
                    Column(Modifier.weight(1f)) {
                        Text(AppLang.t("一周复盘", "Weekly Review"), fontFamily = Display, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Ink)
                        Text(AppLang.t("把这一周做成了什么，讲给下一周听", "What you made this week, for next week"), fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft)
                    }
                    Row(
                        Modifier.clip(RoundedCornerShape(50)).background(InkSolid).clickable {
                            runCatching {
                                val i = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                    type = "text/plain"; putExtra(android.content.Intent.EXTRA_TEXT, WeeklyReview.toShareText(s, en))
                                }
                                ctx.startActivity(android.content.Intent.createChooser(i, AppLang.t("分享周报", "Share review")))
                            }
                        }.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Share, null, tint = Lime, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(AppLang.t("导出", "Export"), fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                    // 周切换
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Box(Modifier.size(34.dp).clip(CircleShape).background(CardWhite).border(1.dp, Line, CircleShape).clickable { offset -= 1 }, contentAlignment = Alignment.Center) {
                            Text("‹", fontFamily = Sans, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Ink)
                        }
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("${s.weekStart} ~ ${s.weekEnd}", fontFamily = Display, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Ink)
                            Text(
                                when (offset) { 0 -> AppLang.t("本周", "This week"); -1 -> AppLang.t("上周", "Last week"); 1 -> AppLang.t("下周", "Next week"); else -> AppLang.t("第 ${offset} 周", "Week $offset") },
                                fontFamily = Sans, fontSize = 10.sp, color = InkSoft
                            )
                        }
                        Box(Modifier.size(34.dp).clip(CircleShape).background(if (offset < 0) CardWhite else CardWhite).border(1.dp, Line, CircleShape).clickable(enabled = offset < 0) { offset += 1 }, contentAlignment = Alignment.Center) {
                            Text("›", fontFamily = Sans, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = if (offset < 0) Ink else InkFaint)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    // 四个数字
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatTile(AppLang.t("完成事项", "Tasks"), "${s.doneTasks}/${s.totalTasks}", AppLang.t("完成率 ${s.completionRate}%", "${s.completionRate}% done"), Teal, TealSoft, Modifier.weight(1f))
                        StatTile(AppLang.t("专注", "Focus"), "${s.focusMinutes}", AppLang.t("分钟", "min"), Amber, AmberSoft, Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatTile(AppLang.t("签到", "Check-ins"), "${s.checkinDays}/7", AppLang.t("习惯 ${s.habitChecks} 次", "${s.habitChecks} habit logs"), Coral, CoralSoft, Modifier.weight(1f))
                        StatTile(AppLang.t("回忆", "Memories"), "${s.memoriesCount}", if (s.topMemoryTags.isEmpty()) AppLang.t("还没有记录", "none yet") else s.topMemoryTags.first().first, InkSoft, CardWhite, Modifier.weight(1f))
                    }

                    Spacer(Modifier.height(12.dp))
                    // 每日专注柱状
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(CardWhite).border(1.dp, Line.copy(alpha = 0.8f), RoundedCornerShape(22.dp)).padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(AppLang.t("每天专注分钟", "Focus minutes by day"), fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                            Spacer(Modifier.weight(1f))
                            Text(AppLang.t("峰值 $maxFocus 分钟", "peak $maxFocus min"), fontFamily = Sans, fontSize = 9.5.sp, color = InkFaint)
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            s.focusByDay.forEachIndexed { i, v ->
                                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(if (v > 0) "$v" else "", fontFamily = Sans, fontSize = 8.5.sp, color = InkSoft)
                                    Spacer(Modifier.height(2.dp))
                                    Box(
                                        Modifier.fillMaxWidth().height((12 + 70f * v / maxFocus).dp).clip(RoundedCornerShape(7.dp))
                                            .background(if (v > 0) Teal else PaperLineSoft())
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(dayLabels[i], fontFamily = Sans, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = if (v > 0) Ink else InkFaint)
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    // 时段 × 星期专注热力图 + 每日晶石色阶热力带 + 一键添加桌面热力图小组件
                    val shardList = remember(state.data.focus.shards) { com.zhaoxi.app.focus.SpectrumShard.decodeList(state.data.focus.shards) }
                    val hm = remember(shardList, state.data.focus.dayMinutes, s.weekStart) {
                        com.zhaoxi.app.data.FocusHeatmapLogic.build(shardList, state.data.focus.dayMinutes, s.weekStart)
                    }
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(CardWhite).border(1.dp, Line.copy(alpha = 0.8f), RoundedCornerShape(22.dp)).padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(AppLang.t("专注热力图 · 星期 × 时段", "Focus heatmap · day × time slot"), fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
                            Text("本周 ${hm.totalMinutes} 分钟 · ${hm.activeDays} 天", fontFamily = Sans, fontSize = 9.5.sp, color = Teal, maxLines = 1)
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Spacer(Modifier.width(36.dp))
                            com.zhaoxi.app.data.FocusHeatmapLogic.dayShortLabels.forEach { d ->
                                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                    Text(d, fontFamily = Sans, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = InkSoft)
                                }
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        for (r in 0 until com.zhaoxi.app.data.FocusHeatmapLogic.SLOT_COUNT) {
                            Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(com.zhaoxi.app.data.FocusHeatmapLogic.slotShortLabels[r], fontFamily = Sans, fontSize = 9.sp, color = InkSoft, modifier = Modifier.width(36.dp))
                                for (c in 0 until 7) {
                                    val v = hm.slotMinutes[r][c]
                                    Box(
                                        Modifier.weight(1f).height(30.dp).padding(horizontal = 2.dp)
                                            .clip(RoundedCornerShape(6.dp)).background(Color(com.zhaoxi.app.data.FocusHeatmapLogic.heatColorArgb(v, hm.maxSlotMinutes))),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(if (v > 0) "$v" else "·", fontFamily = Sans, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = Color(com.zhaoxi.app.data.FocusHeatmapLogic.heatTextColorArgb(v, hm.maxSlotMinutes)))
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("少", fontFamily = Sans, fontSize = 8.5.sp, color = InkFaint)
                            Spacer(Modifier.width(4.dp))
                            for (k in 0 until 8) {
                                Box(Modifier.weight(1f).height(7.dp).padding(horizontal = 1.dp).clip(RoundedCornerShape(3.dp))
                                    .background(Color(com.zhaoxi.app.data.FocusHeatmapLogic.heatColorArgb((k + 1) * 10, 80))))
                            }
                            Spacer(Modifier.width(4.dp))
                            Text("多", fontFamily = Sans, fontSize = 8.5.sp, color = InkFaint)
                            Spacer(Modifier.weight(1f))
                            Text(hm.peakLabel ?: AppLang.t("本周还没有热力记录", "No focus heat this week yet"), fontFamily = Sans, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Teal, maxLines = 1)
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(CardWhite).border(1.dp, Line.copy(alpha = 0.8f), RoundedCornerShape(22.dp)).padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("每日晶石色阶热图（15–300 分钟 9 档）", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
                            Text("越紫越久", fontFamily = Sans, fontSize = 9.sp, color = InkFaint)
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            hm.dayTotals.forEachIndexed { i, v ->
                                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Box(
                                        Modifier.fillMaxWidth().height(38.dp).clip(RoundedCornerShape(8.dp))
                                            .background(if (v > 0) Color(com.zhaoxi.app.data.FocusHeatmapLogic.hsvToArgb(hm.dayHues[i])) else Color(0xFFE2E8F0)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(if (v > 0) "$v" else "—", fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (v > 0) Color.White else InkFaint)
                                    }
                                    Text("周" + com.zhaoxi.app.data.FocusHeatmapLogic.dayShortLabels[i], fontFamily = Sans, fontSize = 8.5.sp, color = InkFaint)
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            com.zhaoxi.app.focus.AttentionResonance.crystalTiers.forEach { tier ->
                                val hsv = com.zhaoxi.app.focus.AttentionResonance.tierSwatchHsvForIndex(tier.index - 1)
                                Box(Modifier.weight(com.zhaoxi.app.focus.AttentionResonance.crystalBandWeights[tier.index - 1]).height(8.dp).clip(RoundedCornerShape(3.dp)).background(Color.hsv(hsv.first, hsv.second, hsv.third)))
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Box(
                            Modifier.fillMaxWidth().height(38.dp).clip(RoundedCornerShape(12.dp)).background(com.zhaoxi.app.ui.theme.PaperDeep)
                                .clickable {
                                    val mgr = android.appwidget.AppWidgetManager.getInstance(ctx)
                                    val ok = mgr != null && android.os.Build.VERSION.SDK_INT >= 26 && mgr.isRequestPinAppWidgetSupported &&
                                        mgr.requestPinAppWidget(android.content.ComponentName(ctx, com.zhaoxi.app.widget.FocusHeatmapWidgetProvider::class.java), null, null)
                                    android.widget.Toast.makeText(
                                        ctx,
                                        if (ok) "已发起添加「本周专注热力图」桌面小组件，请在桌面确认" else "请在桌面长按 → 小部件 → 本周专注热力图 手动添加",
                                        android.widget.Toast.LENGTH_SHORT
                                    ).show()
                                },
                            contentAlignment = Alignment.Center
                        ) { Text("📌 把专注热力图放到桌面（桌面小组件）", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Ink) }
                    }

                    if (s.overdue > 0) {
                        Spacer(Modifier.height(10.dp))
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(CoralSoft).padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("⏰", fontFamily = Sans, fontSize = 14.sp)
                            Spacer(Modifier.width(8.dp))
                            Text(AppLang.t("有 ${s.overdue} 项已经过期还没完成，建议今天重新排期。", "${s.overdue} overdue items — reschedule them today."), fontFamily = Sans, fontSize = 11.5.sp, lineHeight = 17.sp, color = Ink)
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(AppLang.t("下周重点", "Next week"), fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink)
                        Spacer(Modifier.width(6.dp))
                        Text(AppLang.t("顺序：重要 → 截止 → 时间", "ordered: important → deadline → time"), fontFamily = Sans, fontSize = 9.5.sp, color = InkFaint)
                    }
                    Spacer(Modifier.height(8.dp))
                    if (s.nextWeek.isEmpty()) {
                        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(CardWhite).border(1.dp, Line.copy(alpha = 0.7f), RoundedCornerShape(18.dp)).padding(16.dp), contentAlignment = Alignment.Center) {
                            Text(AppLang.t("下周还没有安排，去「今天」记两件事吧。", "Nothing planned next week yet — add a few things on Today."), fontFamily = Sans, fontSize = 11.5.sp, color = InkSoft)
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            s.nextWeek.forEach { t ->
                                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(CardWhite).border(1.dp, Line.copy(alpha = 0.75f), RoundedCornerShape(16.dp)).padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(t.date.substring(5).replace("-", "/"), fontFamily = Display, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = InkSoft)
                                    Spacer(Modifier.width(8.dp))
                                    Text(t.title, fontFamily = Sans, fontSize = 12.5.sp, fontWeight = if (t.important) FontWeight.Bold else FontWeight.Normal, color = Ink, modifier = Modifier.weight(1f), maxLines = 1)
                                    if (t.important) Text("★", fontFamily = Sans, fontSize = 12.sp, color = Amber)
                                    Spacer(Modifier.width(6.dp))
                                    Text(t.time ?: AppLang.t("全天", "All day"), fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = if (t.isDeadline) Coral else Teal)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
}

@Composable
private fun PaperLineSoft(): Color = com.zhaoxi.app.ui.theme.PaperDeep

@Composable
private fun StatTile(title: String, value: String, sub: String, tint: Color, soft: Color, modifier: Modifier = Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(20.dp)).background(CardWhite).border(1.dp, Line.copy(alpha = 0.8f), RoundedCornerShape(20.dp)).padding(horizontal = 12.dp, vertical = 11.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(7.dp).clip(CircleShape).background(tint))
            Spacer(Modifier.width(5.dp))
            Text(title, fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = InkSoft)
        }
        Spacer(Modifier.height(5.dp))
        Text(value, fontFamily = Display, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Ink)
        Text(sub, fontFamily = Sans, fontSize = 9.5.sp, color = tint, maxLines = 1)
    }
}
