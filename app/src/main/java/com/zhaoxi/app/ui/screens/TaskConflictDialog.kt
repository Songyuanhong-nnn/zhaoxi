package com.zhaoxi.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhaoxi.app.data.ConflictKind
import com.zhaoxi.app.data.TaskConflict
import com.zhaoxi.app.data.TaskItem
import com.zhaoxi.app.ui.components.AnimatedAppDialog
import com.zhaoxi.app.ui.components.CircleIconButton
import com.zhaoxi.app.ui.components.Text
import com.zhaoxi.app.ui.theme.AmberSoft
import com.zhaoxi.app.ui.theme.CardWhite
import com.zhaoxi.app.ui.theme.Coral
import com.zhaoxi.app.ui.theme.CoralSoft
import com.zhaoxi.app.ui.theme.Ink
import com.zhaoxi.app.ui.theme.InkFaint
import com.zhaoxi.app.ui.theme.InkSoft
import com.zhaoxi.app.ui.theme.InkSolid
import com.zhaoxi.app.ui.theme.Line
import com.zhaoxi.app.ui.theme.Lime
import com.zhaoxi.app.ui.theme.Paper
import com.zhaoxi.app.ui.theme.PaperDeep
import com.zhaoxi.app.ui.theme.Sans
import com.zhaoxi.app.ui.theme.Teal
import com.zhaoxi.app.ui.theme.TealSoft

/** 用户对冲突项的三种决定：保留并存 / 用新的替换旧的 / 删掉这条新的（留旧的）。 */
enum class ConflictChoice(val label: String, val desc: String) {
    KEEP_BOTH("保留", "新旧都保留"),
    REPLACE_OLD("替换", "新替旧"),
    DROP_NEW("删掉", "删掉新项，留旧项")
}

/**
 * v2.14：冲突确认弹窗。不悄悄删数据，默认「保留」并存，由用户明确选择替换或删除。
 */
@Composable
fun TaskConflictDialog(
    incoming: List<TaskItem>,
    conflicts: List<TaskConflict>,
    onDismiss: () -> Unit,
    onResolve: (toAdd: List<TaskItem>, removeOldIds: List<String>, keepBothIds: Set<String>) -> Unit
) {
    // key = incoming.id -> ConflictChoice
    val choices = remember { mutableStateMapOf<String, ConflictChoice>().apply { incoming.forEach { put(it.id, ConflictChoice.KEEP_BOTH) } } }

    AnimatedAppDialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().heightIn(max = 660.dp).clip(RoundedCornerShape(28.dp)).background(CardWhite)
                .border(1.dp, Line, RoundedCornerShape(28.dp)).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("发现 ${conflicts.size} 处日程冲突", fontFamily = Sans, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Ink)
                    Text("拆解台按时间与语义检测到对撞，请确认保留、替换还是删掉（默认都保留，不偷偷删你的任务）。", fontFamily = Sans, fontSize = 11.sp, lineHeight = 16.sp, color = InkSoft)
                }
                CircleIconButton(Icons.Rounded.Close, "取消", onDismiss, size = 34.dp)
            }

            // 一键应用到全部
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("全部设为：", fontFamily = Sans, fontSize = 11.sp, color = InkSoft)
                ConflictChoice.entries.forEach { c ->
                    Box(Modifier.clip(RoundedCornerShape(50)).background(PaperDeep).clickable {
                        incoming.forEach { choices[it.id] = c }
                    }.padding(horizontal = 9.dp, vertical = 6.dp)) {
                        Text(c.label, fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Ink)
                    }
                }
            }

            Column(
                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                incoming.forEach { inc ->
                    val related = conflicts.filter { it.incoming.id == inc.id }
                    if (related.isEmpty()) return@forEach
                    val sel = choices[inc.id] ?: ConflictChoice.KEEP_BOTH
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                            .background(if (sel == ConflictChoice.REPLACE_OLD) AmberSoft else if (sel == ConflictChoice.DROP_NEW) CoralSoft else Paper)
                            .border(1.dp, if (sel == ConflictChoice.KEEP_BOTH) Line else Teal.copy(alpha = 0.5f), RoundedCornerShape(20.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Text("新拆解：${inc.title} · ${inc.localDate().monthValue}/${inc.localDate().dayOfMonth} ${inc.time ?: "全天"}", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink)
                        related.forEach { cf ->
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                val kindTint = when (cf.kind) {
                                    ConflictKind.TIME_OVERLAP -> Coral
                                    ConflictKind.DUPLICATE_SEMANTIC -> Teal
                                    ConflictKind.CONTRADICTION -> Ink
                                }
                                Box(Modifier.clip(RoundedCornerShape(50)).background(CardWhite).padding(horizontal = 7.dp, vertical = 3.dp)) {
                                    Text(cf.kind.label, fontFamily = Sans, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = kindTint)
                                }
                                Text(cf.reason, fontFamily = Sans, fontSize = 11.sp, lineHeight = 15.sp, color = InkSoft, modifier = Modifier.weight(1f))
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ConflictChoice.entries.forEach { c ->
                                val active = sel == c
                                Column(
                                    Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                                        .background(if (active) InkSolid else CardWhite)
                                        .border(1.dp, if (active) InkSolid else Line, RoundedCornerShape(12.dp))
                                        .clickable { choices[inc.id] = c }
                                        .padding(vertical = 8.dp, horizontal = 4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(c.label, fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = if (active) Lime else Ink)
                                    Text(
                                        when (c) {
                                            ConflictChoice.KEEP_BOTH -> "都保留"
                                            ConflictChoice.REPLACE_OLD -> "新替旧"
                                            ConflictChoice.DROP_NEW -> "留旧的"
                                        },
                                        fontFamily = Sans, fontSize = 9.5.sp, color = if (active) Lime else InkFaint
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Box(
                Modifier.fillMaxWidth().heightIn(min = 50.dp).clip(RoundedCornerShape(16.dp)).background(InkSolid)
                    .clickable {
                        val dropIds = choices.filterValues { it == ConflictChoice.DROP_NEW }.keys
                        val removeOld = mutableSetOf<String>()
                        choices.filterValues { it == ConflictChoice.REPLACE_OLD }.keys.forEach { inId ->
                            conflicts.filter { it.incoming.id == inId }.forEach { removeOld.add(it.existing.id) }
                        }
                        val toAdd = incoming.filter { it.id !in dropIds }
                        val keepBothIds = choices.filterValues { it == ConflictChoice.KEEP_BOTH }.keys
                        onResolve(toAdd, removeOld.toList(), keepBothIds)
                    }.padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("按以上选择写入日程 →", fontFamily = Sans, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Lime)
            }
        }
    }
}
