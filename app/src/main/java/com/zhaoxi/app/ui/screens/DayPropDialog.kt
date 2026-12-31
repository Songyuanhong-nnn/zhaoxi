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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhaoxi.app.town.ImmersiveSceneSpec
import com.zhaoxi.app.town.TownDayAmbienceProp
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

/** 今日行程氛围物件点击详情：说明「为什么今天小镇多出这个东西」，把时段与动作讲清楚。 */
@Composable
fun DayPropDialog(
    prop: TownDayAmbienceProp,
    onOpenImmersive: (ImmersiveSceneSpec.Kind, String, String?) -> Unit,
    onOpenTrip: () -> Unit,
    onClose: () -> Unit
) {
    AnimatedAppDialog(onDismissRequest = onClose) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Paper)
                .border(1.dp, Line, RoundedCornerShape(24.dp)).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("🏡 小镇今日氛围 · ${prop.label}", fontFamily = Sans, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Ink)
            Text(prop.hint, fontFamily = Sans, fontSize = 12.sp, lineHeight = 18.sp, color = InkSoft)
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(TealSoft).padding(12.dp)) {
                Text("来自你今天的安排：${prop.taskTitle}", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink)
                Spacer(Modifier.height(3.dp))
                Text(if (prop.isProcess) "时间段：${prop.timeLabel} · 到点自动结束，不用手动勾选" else "事项时间：${prop.timeLabel} · 任务/作业类仍由你做完后手动勾选", fontFamily = Sans, fontSize = 11.sp, color = com.zhaoxi.app.ui.theme.TealStrong)
            }
            if (prop.immersiveKind != null) {
                Text("想沉浸一下也可以点下面，车厢/舷窗窗外会按现在真实时间显示白天或夜晚。", fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, color = InkSoft)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (prop.immersiveKind != null) {
                    Box(
                        Modifier.weight(1.2f).heightIn(min = 46.dp).clip(RoundedCornerShape(14.dp)).background(InkSolid)
                            .clickable { onClose(); onOpenImmersive(prop.immersiveKind, prop.taskTitle, null) }.padding(horizontal = 8.dp, vertical = 11.dp),
                        contentAlignment = Alignment.Center
                    ) { Text("进实景看窗外", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Lime, textAlign = TextAlign.Center) }
                } else {
                    Box(
                        Modifier.weight(1.2f).heightIn(min = 46.dp).clip(RoundedCornerShape(14.dp)).background(TealSoft)
                            .clickable { onClose(); onOpenTrip() }.padding(horizontal = 8.dp, vertical = 11.dp),
                        contentAlignment = Alignment.Center
                    ) { Text("去排程与准备", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.TealStrong, textAlign = TextAlign.Center) }
                }
                Box(
                    Modifier.weight(1f).heightIn(min = 46.dp).clip(RoundedCornerShape(14.dp)).background(PaperDeep)
                        .clickable(onClick = onClose).padding(vertical = 11.dp),
                    contentAlignment = Alignment.Center
                ) { Text("继续逛小镇", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = InkSoft) }
            }
        }
    }
}
