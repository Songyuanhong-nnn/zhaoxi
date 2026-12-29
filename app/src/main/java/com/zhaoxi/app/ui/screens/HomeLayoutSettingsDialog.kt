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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhaoxi.app.data.HomeLayout
import com.zhaoxi.app.data.HomeLayoutStore
import com.zhaoxi.app.ui.AppLang
import com.zhaoxi.app.ui.components.AnimatedAppDialog
import com.zhaoxi.app.ui.components.Text
import com.zhaoxi.app.ui.theme.CardWhite
import com.zhaoxi.app.ui.theme.Ink
import com.zhaoxi.app.ui.theme.InkFaint
import com.zhaoxi.app.ui.theme.InkSoft
import com.zhaoxi.app.ui.theme.InkSolid
import com.zhaoxi.app.ui.theme.Lime
import com.zhaoxi.app.ui.theme.Line
import com.zhaoxi.app.ui.theme.Paper
import com.zhaoxi.app.ui.theme.PaperDeep
import com.zhaoxi.app.ui.theme.Sans
import com.zhaoxi.app.ui.theme.Teal
import com.zhaoxi.app.ui.theme.TealSoft

/** 主页架构自定义：开关任意基础/小工具模块 + 上移下移调整顺序，保存即对主页生效。 */
@Composable
fun HomeLayoutSettingsDialog(onClose: () -> Unit) {
    val ctx = LocalContext.current
    var order by remember { mutableStateOf(HomeLayoutStore.enabled(ctx)) }

    fun persist(next: List<String>) {
        order = next
        HomeLayoutStore.save(ctx, next)
    }

    AnimatedAppDialog(onDismissRequest = onClose) {
        val shape = RoundedCornerShape(26.dp)
        Column(
            Modifier.fillMaxWidth().heightIn(max = 700.dp).clip(shape).background(CardWhite)
                .border(1.dp, Line, shape).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("主页布局自定义", fontFamily = Sans, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
                Text("完成", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Teal, modifier = Modifier.clickable(onClick = onClose).padding(6.dp))
            }
            Text("开启的模块会按下面的顺序显示在「今天」主页。小工具卡片与基础模块都可以自由开关、上下调整；未开启的不会显示。", fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 16.sp, color = InkSoft)

            Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val enabledSpecs = order.filter { it != HomeLayout.CHECKIN }.mapNotNull { k -> HomeLayout.SPECS.firstOrNull { it.key == k } }
                val disabledSpecs = HomeLayout.SPECS.filter { it.key !in order && it.key != HomeLayout.CHECKIN }

                Text("已显示在主页（${enabledSpecs.size} 个 · 从上到下即页面顺序）", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Teal)
                Text("签到与今日进度已固定合并进最上方「日期与天气」卡内，不再单独占一个分区。", fontFamily = Sans, fontSize = 10.sp, color = InkSoft)
                enabledSpecs.forEachIndexed { idx, spec ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(TealSoft.copy(alpha = 0.45f))
                            .border(1.dp, Teal.copy(alpha = 0.3f), RoundedCornerShape(16.dp)).padding(horizontal = 11.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(if (spec.isTool) "🧩" else "📌", fontSize = 14.sp)
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(AppLang.t(spec.zh, spec.en), fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                            Text(spec.descZh, fontFamily = Sans, fontSize = 9.5.sp, color = InkSoft, maxLines = 1)
                        }
                        Box(
                            Modifier.padding(horizontal = 3.dp).width(32.dp).height(30.dp).clip(RoundedCornerShape(9.dp)).background(if (idx > 0) CardWhite else PaperDeep)
                                .clickable(enabled = idx > 0) { persist(HomeLayout.move(order, spec.key, -1)) },
                            contentAlignment = Alignment.Center
                        ) { Text("↑", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (idx > 0) Ink else InkFaint) }
                        Box(
                            Modifier.padding(horizontal = 3.dp).width(32.dp).height(30.dp).clip(RoundedCornerShape(9.dp)).background(if (idx < enabledSpecs.size - 1) CardWhite else PaperDeep)
                                .clickable(enabled = idx < enabledSpecs.size - 1) { persist(HomeLayout.move(order, spec.key, 1)) },
                            contentAlignment = Alignment.Center
                        ) { Text("↓", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (idx < enabledSpecs.size - 1) Ink else InkFaint) }
                        Box(
                            Modifier.padding(start = 3.dp).width(32.dp).height(30.dp).clip(RoundedCornerShape(9.dp)).background(CardWhite)
                                .clickable { persist(HomeLayout.setEnabled(order, spec.key, false)) },
                            contentAlignment = Alignment.Center
                        ) { Text("−", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Ink) }
                    }
                }

                Spacer(Modifier.height(4.dp))
                Text("可添加的小工具与模块（${disabledSpecs.size} 个未显示）", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = InkSoft)
                disabledSpecs.forEach { spec ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Paper).clickable { persist(HomeLayout.setEnabled(order, spec.key, true)) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(if (spec.isTool) "🧩" else "📌", fontSize = 13.sp)
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(AppLang.t(spec.zh, spec.en), fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Ink)
                            Text(spec.descZh, fontFamily = Sans, fontSize = 9.5.sp, color = InkFaint)
                        }
                        Text("＋ 添加", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Teal)
                    }
                }
            }

            Box(
                Modifier.fillMaxWidth().height(40.dp).clip(RoundedCornerShape(12.dp)).background(PaperDeep).clickable { persist(HomeLayout.defaultOrder()) },
                contentAlignment = Alignment.Center
            ) { Text("恢复默认主页架构", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink) }
        }
    }
}
