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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhaoxi.app.data.TaskItem
import com.zhaoxi.app.data.FestivalTownItem
import com.zhaoxi.app.ui.components.AnimatedAppDialog
import com.zhaoxi.app.ui.components.Text
import com.zhaoxi.app.ui.theme.CardWhite
import com.zhaoxi.app.ui.theme.Ink
import com.zhaoxi.app.ui.theme.InkSoft
import com.zhaoxi.app.ui.theme.InkSolid
import com.zhaoxi.app.ui.theme.Lime
import com.zhaoxi.app.ui.theme.Line
import com.zhaoxi.app.ui.theme.Paper
import com.zhaoxi.app.ui.theme.PaperDeep
import com.zhaoxi.app.ui.theme.Sans
import com.zhaoxi.app.ui.theme.Teal
import com.zhaoxi.app.ui.theme.TealSoft

/**
 * 节日物品（Items）与小镇实体（Entity）导览卡：
 * - 在小镇内打开：点任意一件物品，主角会直接走过去看（onWalkToItem）；
 * - 在日历页打开：列出物品与习俗、关联正式日程，可一键跳到专注小镇实地看。
 */
@Composable
fun FestivalSpotDialog(
    emoji: String,
    festivalName: String,
    dateText: String,
    customTip: String,
    items: List<FestivalTownItem>,
    linkedTasks: List<TaskItem> = emptyList(),
    onWalkToItem: ((Float, Float) -> Unit)? = null,
    onPartyCheer: (() -> Unit)? = null,
    onOpenTown: (() -> Unit)? = null,
    onClose: () -> Unit
) {
    AnimatedAppDialog(onDismissRequest = onClose) {
        Column(
            Modifier.fillMaxWidth().heightIn(max = 680.dp).clip(RoundedCornerShape(26.dp)).background(Paper)
                .border(1.dp, Line, RoundedCornerShape(26.dp)).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(emoji, fontSize = 28.sp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("$festivalName · 今日氛围与物件", fontFamily = Sans, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Ink)
                    Text(dateText, fontFamily = Sans, fontSize = 11.sp, color = Teal, fontWeight = FontWeight.SemiBold)
                }
                Text("关闭", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Teal, modifier = Modifier.clickable(onClick = onClose).padding(8.dp))
            }

            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text(customTip, fontFamily = Sans, fontSize = 12.5.sp, lineHeight = 19.sp, color = Ink, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(TealSoft).padding(12.dp))

                Text(
                    if (onWalkToItem != null) "小镇里已经摆好的物品 / 实体（点一件走过去看）" else "小镇里今天摆好的物品 / 实体",
                    fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink
                )
                if (items.isEmpty()) {
                    Text("节日装饰随当天日期自动摆放在小镇广场与街道，进小镇即可看到。", fontFamily = Sans, fontSize = 11.5.sp, lineHeight = 17.sp, color = InkSoft)
                } else {
                    items.forEach { itItem ->
                        val rowMod = if (onWalkToItem != null) {
                            Modifier.fillMaxWidth().clickable { onWalkToItem(itItem.x, itItem.y); onClose() }
                        } else Modifier.fillMaxWidth()
                        Row(
                            rowMod.clip(RoundedCornerShape(14.dp)).background(CardWhite).border(1.dp, Line.copy(alpha = 0.7f), RoundedCornerShape(14.dp)).padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(itItem.emoji, fontSize = 20.sp)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(itItem.label, fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink)
                                Text(itItem.note, fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, color = InkSoft)
                            }
                            if (onWalkToItem != null) Text("去看 ›", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Teal)
                        }
                    }
                }

                if (linkedTasks.isNotEmpty()) {
                    Spacer(Modifier.height(2.dp))
                    Text("已自动放进朝夕正式日程", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink)
                    linkedTasks.take(4).forEach { t ->
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(PaperDeep).padding(horizontal = 11.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(t.timeLabel(), fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Teal)
                            Spacer(Modifier.width(10.dp))
                            Text(t.title, fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Ink, maxLines = 1, modifier = Modifier.weight(1f))
                        }
                    }
                }

                Spacer(Modifier.height(2.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (onPartyCheer != null) {
                        Box(
                            Modifier.weight(1f).heightIn(min = 46.dp).clip(RoundedCornerShape(14.dp)).background(TealSoft)
                                .clickable { onPartyCheer() }.padding(horizontal = 8.dp, vertical = 11.dp),
                            contentAlignment = Alignment.Center
                        ) { Text("🎉 一起庆祝", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.TealStrong) }
                    }
                    if (onOpenTown != null) {
                        Box(
                            Modifier.weight(1.2f).heightIn(min = 46.dp).clip(RoundedCornerShape(14.dp)).background(InkSolid)
                                .clickable { onClose(); onOpenTown() }.padding(horizontal = 8.dp, vertical = 11.dp),
                            contentAlignment = Alignment.Center
                        ) { Text("进小镇看节日物件 ›", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Lime) }
                    } else {
                        Box(
                            Modifier.weight(1f).heightIn(min = 46.dp).clip(RoundedCornerShape(14.dp)).background(InkSolid)
                                .clickable(onClick = onClose).padding(horizontal = 8.dp, vertical = 11.dp),
                            contentAlignment = Alignment.Center
                        ) { Text("继续逛小镇", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Lime) }
                    }
                }
            }
        }
    }
}
