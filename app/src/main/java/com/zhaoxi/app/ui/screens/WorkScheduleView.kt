package com.zhaoxi.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhaoxi.app.data.ProcessSchedule
import com.zhaoxi.app.data.TaskItem
import com.zhaoxi.app.data.WorkSchedule
import com.zhaoxi.app.state.ZhaoxiState
import com.zhaoxi.app.ui.components.Text
import com.zhaoxi.app.ui.theme.CardWhite
import com.zhaoxi.app.ui.theme.Ink
import com.zhaoxi.app.ui.theme.InkFaint
import com.zhaoxi.app.ui.theme.InkSoft
import com.zhaoxi.app.ui.theme.InkSolid
import com.zhaoxi.app.ui.theme.Line
import com.zhaoxi.app.ui.theme.Lime
import com.zhaoxi.app.ui.theme.LimeSoft
import com.zhaoxi.app.ui.theme.OnLime
import com.zhaoxi.app.ui.theme.Paper
import com.zhaoxi.app.ui.theme.PaperDeep
import com.zhaoxi.app.ui.theme.Sans
import com.zhaoxi.app.ui.theme.Teal
import com.zhaoxi.app.ui.theme.TealSoft
import java.time.LocalDate

/** 职场工作时间表第三标签（与课表、准考证并列）：模板一键排班 / 手填自定义班次 / 粘贴排班文字识别，统一按进程写入日历。 */
@Composable
fun WorkScheduleTab(state: ZhaoxiState, onBanner: (String) -> Unit) {
    val today = remember { LocalDate.now() }
    var tid by remember { mutableStateOf("std_full") }
    var days by remember { mutableIntStateOf(14) }
    var startText by remember { mutableStateOf(today.toString()) }
    var msg by remember { mutableStateOf("") }
    var msgFrom by remember { mutableIntStateOf(1) }

    var customTitle by remember { mutableStateOf("早班") }
    var customStart by remember { mutableStateOf("08:00") }
    var customEnd by remember { mutableStateOf("16:00") }
    var customWds by remember { mutableStateOf(setOf(1, 2, 3, 4, 5)) }

    var shiftText by remember { mutableStateOf("") }
    var parsed by remember { mutableStateOf(listOf<TaskItem>()) }

    @Composable
    fun fieldColors() = OutlinedTextFieldDefaults.colors(
        focusedTextColor = Ink, unfocusedTextColor = Ink,
        focusedContainerColor = CardWhite, unfocusedContainerColor = CardWhite,
        focusedBorderColor = Teal, unfocusedBorderColor = Line, cursorColor = Teal,
        focusedLabelColor = InkSoft, unfocusedLabelColor = InkSoft
    )

    fun writeDedup(items: List<TaskItem>, label: String, card: Int = 1) {
        msgFrom = card
        val exist = state.data.tasks.filter { it.source == "work_schedule" || it.itemKind == ProcessSchedule.KIND_PROCESS }
            .map { "${it.date}|${it.title}|${it.time}" }.toSet()
        val fresh = items.filter { "${it.date}|${it.title}|${it.time}" !in exist }
            .distinctBy { "${it.date}|${it.title}|${it.time}" }
            .map { ProcessSchedule.normalizeItem(it) }
        if (fresh.isNotEmpty()) state.addTasks(fresh)
        msg = if (fresh.isNotEmpty()) "✅ 已把 ${fresh.size} 条${label}作为「进程」写入日历（自动跳过 ${items.size - fresh.size} 条重复项），到点自动结束并撤提醒。" else "这批班次与日历里已有的时段全部重复，没有重复写入。"
        onBanner(msg)
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 规则说明卡
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(TealSoft)
                .border(1.dp, Teal.copy(alpha = 0.3f), RoundedCornerShape(20.dp)).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text("💼 工作时间表 · 和课表准考证一样自动生效", fontFamily = Sans, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Ink)
            Text(
                "除了学生课表与准考证，职场人的行政班、早晚轮班、三班倒、夜班与出差行程都属于「一段时间」：统一按进程写入，标明「从几点到几点」，不显示勾选完成，到结束时刻自动结束并撤掉后续提醒。本地规则解析免费不限次。",
                fontFamily = Sans, fontSize = 11.sp, lineHeight = 16.5.sp, color = InkSoft
            )
        }

        // 1. 模板排班
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(20.dp)).padding(14.dp)) {
            Text("① 选一套职场作息模板", fontFamily = Sans, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Ink)
            Spacer(Modifier.height(8.dp))
            WorkSchedule.TEMPLATES.forEach { t ->
                val on = tid == t.id
                Column(
                    Modifier.fillMaxWidth().padding(bottom = 6.dp).clip(RoundedCornerShape(12.dp))
                        .background(if (on) TealSoft else Paper)
                        .border(1.dp, if (on) Teal else Line, RoundedCornerShape(12.dp))
                        .clickable { tid = t.id }.padding(10.dp)
                ) {
                    Text(if (on) "● ${t.name}" else "○ ${t.name}", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (on) Teal else Ink)
                    Text(t.desc, fontFamily = Sans, fontSize = 10.sp, color = InkSoft, lineHeight = 14.sp)
                }
            }
            Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = startText, onValueChange = { startText = it.take(10) }, singleLine = true,
                    modifier = Modifier.weight(1.4f), colors = fieldColors(),
                    label = { Text("起始日期", fontSize = 10.sp) }, placeholder = { Text("YYYY-MM-DD", fontSize = 11.sp, color = InkFaint) }
                )
                Column(Modifier.weight(1f)) {
                    Text("排多少天", fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft, modifier = Modifier.padding(bottom = 4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf(7, 14, 30).forEach { d ->
                            Box(
                                Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(if (days == d) InkSolid else PaperDeep)
                                    .clickable { days = d }.padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) { Text("$d", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (days == d) Lime else Ink) }
                        }
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            val startDate = runCatching { LocalDate.parse(startText.trim()) }.getOrNull() ?: today
            val preview = remember(tid, startDate, days) { WorkSchedule.expandTemplate(tid, startDate, days) }
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Paper).padding(10.dp)) {
                Text("预览：共 ${preview.size} 条工作进程（自动跳过休息日）", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Teal)
                preview.take(3).forEach {
                    Text("· ${it.date} ${WorkSchedule.summaryLine(it).substringAfter("· ")}", fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 16.sp, color = InkSoft)
                }
                if (preview.size > 3) Text("…其余 ${preview.size - 3} 条按同规则排好", fontFamily = Sans, fontSize = 10.sp, color = InkFaint)
            }
            Spacer(Modifier.height(8.dp))
            Box(
                Modifier.fillMaxWidth().heightIn(min = 46.dp).clip(RoundedCornerShape(50)).background(InkSolid)
                    .clickable { writeDedup(preview, "工作时段", 1) }.padding(vertical = 11.dp),
                contentAlignment = Alignment.Center
            ) { Text("一键写入日历（进程 · 到点自动结束）", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Lime) }
            WorkMsgBlock(msg, msgFrom == 1)
        }

        // 2. 自定义班次
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(20.dp)).padding(14.dp)) {
            Text("② 手填自定义班次（支持跨夜班）", fontFamily = Sans, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Ink)
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(value = customTitle, onValueChange = { customTitle = it.take(16) }, singleLine = true, label = { Text("班次名称，如：早班 / 夜班", fontSize = 10.sp) }, colors = fieldColors(), modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = customStart, onValueChange = { customStart = it.take(5) }, singleLine = true, label = { Text("开始 HH:mm", fontSize = 10.sp) }, colors = fieldColors(), modifier = Modifier.weight(1f))
                OutlinedTextField(value = customEnd, onValueChange = { customEnd = it.take(5) }, singleLine = true, label = { Text("结束（跨夜填 04:00）", fontSize = 10.sp) }, colors = fieldColors(), modifier = Modifier.weight(1.3f))
            }
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                val wdNames = listOf("一", "二", "三", "四", "五", "六", "日")
                wdNames.forEachIndexed { i, nm ->
                    val wd = i + 1; val on = wd in customWds
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(if (on) Teal else PaperDeep)
                            .clickable { customWds = if (on) customWds - wd else customWds + wd }.padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) { Text(nm, fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (on) OnLime else InkSoft, textAlign = TextAlign.Center) }
                }
            }
            Spacer(Modifier.height(8.dp))
            Box(
                Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(RoundedCornerShape(50)).background(Teal)
                    .clickable {
                        val items = WorkSchedule.expandCustom(customTitle, customStart, customEnd, today, 28, customWds)
                        if (items.isEmpty()) msg = "请检查时间格式（应为 HH:mm）与星期选择"
                        else writeDedup(items, "自定义班次", 2)
                    }.padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) { Text("按选中星期写入未来 4 周", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = OnLime) }
            WorkMsgBlock(msg, msgFrom == 2)
        }

        // 3. 粘贴排班文字解析
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(20.dp)).padding(14.dp)) {
            Text("③ 粘贴排班文字识别（群公告 / 钉钉导出文本）", fontFamily = Sans, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Ink)
            Spacer(Modifier.height(4.dp))
            Text("支持每行写「2027-01-05 早班 08:00-16:00」或「1月6日 夜班 20:00-次日04:00」或「明天 09:00~18:30」。", fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft)
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = shiftText, onValueChange = { shiftText = it.take(4000) },
                minLines = 3, modifier = Modifier.fillMaxWidth().heightIn(min = 96.dp), colors = fieldColors(),
                placeholder = { Text("粘贴排班文字，例如：\n12月31日 早班 08:00-16:00\n1月1日 夜班 20:00-04:00", fontSize = 11.sp, color = InkFaint) }
            )
            Spacer(Modifier.height(6.dp))
            Box(
                Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(RoundedCornerShape(50)).background(PaperDeep)
                    .clickable {
                        parsed = WorkSchedule.parseShiftText(shiftText, today)
                        msgFrom = 3; msg = if (parsed.isEmpty()) "没识别出「日期 + 几点到几点」的班次行，可参考示例格式调整后再试（本地免费解析不扣次数）" else "本地免费解析出 ${parsed.size} 条班次，核对无误后点下方写入"
                    }.padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) { Text("本地免费解析排班文字", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Ink) }
            WorkMsgBlock(msg, msgFrom == 3)
            if (parsed.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                parsed.take(10).forEach {
                    Text("· ${it.date} ${it.title}：从 ${it.time} 到 ${ProcessSchedule.endShortLabel(it)}", fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 16.sp, color = Ink)
                }
                Spacer(Modifier.height(6.dp))
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(Lime).clickable { writeDedup(parsed, "排班文字班次", 3) }.padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) { Text("确认写入 ${parsed.size} 条进程", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = OnLime) }
            }
        }

        // 4. 已写入的工作作息列表
        val workItems = state.data.tasks.filter { it.source == "work_schedule" && !it.done }
            .sortedWith(compareBy({ it.date }, { it.time })).take(20)
        if (workItems.isNotEmpty()) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(20.dp)).padding(14.dp)) {
                Text("已排好的工作进程（显示前 ${workItems.size} 条）", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink)
                Spacer(Modifier.height(6.dp))
                workItems.forEach { t ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${t.date} ${WorkSchedule.summaryLine(t)}", fontFamily = Sans, fontSize = 10.5.sp, color = Ink, modifier = Modifier.weight(1f))
                        Text("删除", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Teal, modifier = Modifier.clickable { state.removeTasks(listOf(t.id)); onBanner("已删除该工作班次并取消提醒") }.padding(horizontal = 6.dp, vertical = 4.dp))
                    }
                }
            }
        }

    }
}

@Composable
private fun WorkMsgBlock(msg: String, show: Boolean) {
    if (show && msg.isNotBlank()) {
        Spacer(Modifier.height(8.dp))
        Text(msg, fontFamily = Sans, fontSize = 11.sp, lineHeight = 16.sp, color = Teal, fontWeight = FontWeight.Bold, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(LimeSoft).padding(10.dp))
    }
}
