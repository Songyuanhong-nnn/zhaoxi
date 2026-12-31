package com.zhaoxi.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhaoxi.app.parser.AdaptivePlanner
import com.zhaoxi.app.ui.theme.CardWhite
import com.zhaoxi.app.ui.theme.Coral
import com.zhaoxi.app.ui.theme.Ink
import com.zhaoxi.app.ui.theme.InkSoft
import com.zhaoxi.app.ui.theme.InkSolid
import com.zhaoxi.app.ui.theme.Lime
import com.zhaoxi.app.ui.theme.Paper
import com.zhaoxi.app.ui.theme.PaperDeep
import com.zhaoxi.app.ui.theme.Sans
import com.zhaoxi.app.ui.theme.Teal
import com.zhaoxi.app.ui.theme.TealSoft

/**
 * 智能排期「先预览、再确认、可撤销」弹窗 —— 明确告诉用户排的是哪两类任务、每一条从什么时候改到什么时候。
 */
@Composable
fun SmartPlanDialog(
    result: AdaptivePlanner.PlanResult,
    onApply: (AdaptivePlanner.PlanResult) -> Unit,
    onUndo: () -> Unit,
    onClose: (applied: Boolean) -> Unit
) {
    var applied by remember { mutableStateOf(false) }
    var undone by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf("") }

    fun fmtTaskDateTime(t: com.zhaoxi.app.data.TaskItem): String {
        val short = runCatching { t.date.substring(5) }.getOrDefault(t.date)
        return "$short " + (t.time ?: "全天")
    }

    AlertDialog(
        onDismissRequest = { onClose(applied && !undone) },
        containerColor = CardWhite, shape = RoundedCornerShape(26.dp),
        title = {
            Text(
                if (!applied) "智能排期 · 先看看怎么调" else if (undone) "已撤销本次排期" else "排期已应用",
                fontFamily = Sans, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Ink
            )
        },
        text = {
            Column(
                Modifier.fillMaxWidth().heightIn(max = 390.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Paper).padding(10.dp)) {
                    Text(
                        "排期规则：只整理 ① 近 3 天逾期未做的任务、② 今天起 3 天内还没定具体时间的全天任务（未定时任务优先留在原日期补时间）。" +
                            "已排好时间且未过期的计划不动、考试日期不动、超过 3 天的陈旧旧项不强拉；" +
                            "自动从今天当前时刻之后找空档，避开你的课程表、已有日程与午间休息（12:00–13:00）。",
                        fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 16.sp, color = InkSoft
                    )
                }

                if (result.overdueMoved > 0 || result.untimedMoved > 0 || result.extraTasks.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (result.overdueMoved > 0) {
                            Box(Modifier.clip(RoundedCornerShape(50)).background(Coral.copy(alpha = 0.14f)).padding(horizontal = 9.dp, vertical = 4.dp)) {
                                Text("逾期顺延 ${result.overdueMoved} 项", fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Coral)
                            }
                        }
                        if (result.untimedMoved > 0) {
                            Box(Modifier.clip(RoundedCornerShape(50)).background(TealSoft).padding(horizontal = 9.dp, vertical = 4.dp)) {
                                Text("未定时补排 ${result.untimedMoved} 项", fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.TealStrong)
                            }
                        }
                        if (result.extraTasks.isNotEmpty()) {
                            Box(Modifier.clip(RoundedCornerShape(50)).background(PaperDeep).padding(horizontal = 9.dp, vertical = 4.dp)) {
                                Text("行前准备 +${result.extraTasks.size}", fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = InkSoft)
                            }
                        }
                    }
                }

                if (result.changes.isEmpty() && result.extraTasks.isEmpty()) {
                    Text(
                        if (result.unscheduledCount > 0) "近一周空档不足，部分任务暂未安排（已保留原时间不动）。"
                        else "当前没有需要调整的逾期或全天未定时任务，日程已经很清爽。",
                        fontFamily = Sans, fontSize = 12.sp, color = Ink, lineHeight = 18.sp
                    )
                } else {
                    result.changes.forEach { ch ->
                        Column(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(PaperDeep.copy(alpha = 0.65f)).padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(ch.before.title, fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                Spacer(Modifier.width(6.dp))
                                val isOverdue = ch.reason.contains("逾期")
                                Box(Modifier.clip(RoundedCornerShape(50)).background(if (isOverdue) Coral.copy(alpha = 0.14f) else TealSoft).padding(horizontal = 7.dp, vertical = 2.dp)) {
                                    Text(ch.reason, fontFamily = Sans, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = if (isOverdue) Coral else Teal)
                                }
                            }
                            Text(
                                "${fmtTaskDateTime(ch.before)}  →  ${fmtTaskDateTime(ch.after)}",
                                fontFamily = Sans, fontSize = 11.sp, color = InkSoft
                            )
                        }
                    }
                    if (result.extraTasks.isNotEmpty()) {
                        Text("另新增 ${result.extraTasks.size} 项行前准备：" + result.extraTasks.take(3).joinToString("、") { it.title } + (if (result.extraTasks.size > 3) " 等" else ""), fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft)
                    }
                }

                if (result.unscheduledCount > 0) {
                    Text("有 ${result.unscheduledCount} 项任务近一周没找到合适空档，已保留原时间未乱塞，你可以手动改期。", fontFamily = Sans, fontSize = 10.5.sp, color = Coral)
                }
                if (info.isNotBlank()) {
                    Text(info, fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Teal)
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!applied) {
                    Box(Modifier.clip(RoundedCornerShape(50)).background(PaperDeep).clickable { onClose(false) }.padding(horizontal = 14.dp, vertical = 9.dp)) {
                        Text("取消", fontFamily = Sans, fontSize = 12.sp, color = InkSoft)
                    }
                    if (result.movedCount > 0 || result.extraTasks.isNotEmpty()) {
                        Box(Modifier.clip(RoundedCornerShape(50)).background(InkSolid).clickable {
                            onApply(result)
                            applied = true
                            undone = false
                            info = "已写入日程并保存，提醒闹钟与桌面组件已同步更新。若想反悔可点下方「撤销本次排期」。"
                        }.padding(horizontal = 16.dp, vertical = 9.dp)) {
                            Text("确认调整 ${result.movedCount + result.extraTasks.size} 项", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Lime)
                        }
                    }
                } else {
                    if (!undone) {
                        Box(Modifier.clip(RoundedCornerShape(50)).background(PaperDeep).clickable {
                            onUndo()
                            undone = true
                            info = "已恢复到排期前的全部原时间，无任何残留改动。"
                        }.padding(horizontal = 14.dp, vertical = 9.dp)) {
                            Text("撤销本次排期", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Coral)
                        }
                    }
                    Box(Modifier.clip(RoundedCornerShape(50)).background(InkSolid).clickable { onClose(applied && !undone) }.padding(horizontal = 16.dp, vertical = 9.dp)) {
                        Text("完成", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Lime)
                    }
                }
            }
        },
        dismissButton = {}
    )
}
