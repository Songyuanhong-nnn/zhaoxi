package com.zhaoxi.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhaoxi.app.data.TaskType
import com.zhaoxi.app.state.CourseSlot
import com.zhaoxi.app.state.ExamSlot
import com.zhaoxi.app.ui.AppLang
import com.zhaoxi.app.ui.theme.CardWhite
import com.zhaoxi.app.ui.theme.Ink
import com.zhaoxi.app.ui.theme.InkFaint
import com.zhaoxi.app.ui.theme.InkSoft
import com.zhaoxi.app.ui.theme.Line
import com.zhaoxi.app.ui.theme.Sans
import com.zhaoxi.app.ui.theme.Violet
import com.zhaoxi.app.ui.theme.VioletSoft
import com.zhaoxi.app.ui.theme.color
import com.zhaoxi.app.ui.theme.softColor

/** 分组标题：课表 / 考试 等固定日程在日历与今天页共用一行小标题。 */
@Composable
fun AgendaGroupHeader(title: String, count: Int, tint: Color) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 1.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(tint))
        Spacer(Modifier.width(6.dp))
        Text(title, fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Ink)
        Spacer(Modifier.width(6.dp))
        Text(AppLang.t("$count 项", "$count"), fontFamily = Sans, fontSize = 10.sp, color = InkFaint)
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f).height(1.dp).background(Line.copy(alpha = 0.7f)))
    }
}

/** 课表卡片：一节课的节次时段、课程名、地点与教师（来自课表，不复制成任务）。 */
@Composable
fun CourseAgendaCard(
    slot: CourseSlot,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = slot.course
    val shape = RoundedCornerShape(24.dp)
    val timeText = when {
        slot.startTime.isNotBlank() && slot.endTime.isNotBlank() -> "${slot.startTime}–${slot.endTime}"
        slot.startTime.isNotBlank() -> slot.startTime
        else -> slot.periodLabel
    }
    val meta = listOfNotNull(
        c.place.takeIf { it.isNotBlank() },
        c.teacher.takeIf { it.isNotBlank() },
        slot.periodLabel
    ).joinToString(" · ")
    val kind = c.kind.takeIf { it.isNotBlank() && it != "讲课" }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .shadow(6.dp, shape, clip = false, ambientColor = Ink.copy(alpha = 0.04f), spotColor = Ink.copy(alpha = 0.06f))
            .clip(shape)
            .background(CardWhite)
            .border(1.dp, Line.copy(alpha = 0.72f), shape)
            .clickable(onClick = onClick)
            .padding(start = 13.dp, end = 12.dp, top = 13.dp, bottom = 13.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier.size(46.dp).clip(RoundedCornerShape(16.dp)).background(VioletSoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.MenuBook, null, tint = Violet, modifier = Modifier.size(23.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = c.name.ifBlank { AppLang.t("未命名课程", "Untitled course") },
                    fontFamily = Sans,
                    fontSize = 15.5.sp,
                    lineHeight = 21.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Ink,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(5.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Schedule, null, tint = Violet, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(3.dp))
                    Text(timeText, fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = Violet)
                    if (meta.isNotBlank()) {
                        Box(
                            Modifier.padding(horizontal = 7.dp).size(3.dp).clip(CircleShape)
                                .background(Violet.copy(alpha = 0.55f))
                        )
                        Text(
                            meta,
                            fontFamily = Sans,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = InkSoft,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Box(Modifier.clip(RoundedCornerShape(50)).background(VioletSoft).padding(horizontal = 8.dp, vertical = 4.dp)) {
                    Text(AppLang.t("课表", "Class"), fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Violet)
                }
                if (kind != null) {
                    Spacer(Modifier.height(4.dp))
                    Text(kind, fontFamily = Sans, fontSize = 10.sp, color = InkFaint)
                }
            }
        }
    }
}

/** 考试卡片：OCR 录入或手填的考试（科目、时段、考场、座位）。 */
@Composable
fun ExamAgendaCard(
    slot: ExamSlot,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val e = slot.exam
    val tint = TaskType.EXAM.color()
    val shape = RoundedCornerShape(24.dp)
    val timeText = when {
        slot.startTime.isNotBlank() && slot.endTime.isNotBlank() -> "${slot.startTime}–${slot.endTime}"
        slot.startTime.isNotBlank() -> slot.startTime
        else -> AppLang.t("时间待补", "Time TBD")
    }
    val meta = listOfNotNull(
        e.place.takeIf { it.isNotBlank() },
        if (e.seatNo.isNotBlank()) AppLang.t("座位 ${e.seatNo}", "Seat ${e.seatNo}") else null
    ).joinToString(" · ")

    Box(
        modifier = modifier
            .fillMaxWidth()
            .shadow(7.dp, shape, clip = false, ambientColor = Ink.copy(alpha = 0.05f), spotColor = Ink.copy(alpha = 0.07f))
            .clip(shape)
            .background(CardWhite)
            .border(1.dp, Line.copy(alpha = 0.72f), shape)
            .clickable(onClick = onClick)
            .padding(start = 13.dp, end = 12.dp, top = 13.dp, bottom = 13.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier.size(46.dp).clip(RoundedCornerShape(16.dp)).background(TaskType.EXAM.softColor()),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.FactCheck, null, tint = tint, modifier = Modifier.size(23.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = e.subject.ifBlank { AppLang.t("考试", "Exam") },
                    fontFamily = Sans,
                    fontSize = 15.5.sp,
                    lineHeight = 21.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Ink,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(5.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Schedule, null, tint = if (slot.startTime.isBlank()) InkFaint else tint, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(3.dp))
                    Text(timeText, fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = if (slot.startTime.isBlank()) InkFaint else tint)
                    if (meta.isNotBlank()) {
                        Box(
                            Modifier.padding(horizontal = 7.dp).size(3.dp).clip(CircleShape)
                                .background(tint.copy(alpha = 0.55f))
                        )
                        Text(
                            meta,
                            fontFamily = Sans,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = InkSoft,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Spacer(Modifier.width(8.dp))
            Box(Modifier.clip(RoundedCornerShape(50)).background(TaskType.EXAM.softColor()).padding(horizontal = 8.dp, vertical = 4.dp)) {
                Text(AppLang.t("考试", "Exam"), fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = tint)
            }
        }
    }
}
