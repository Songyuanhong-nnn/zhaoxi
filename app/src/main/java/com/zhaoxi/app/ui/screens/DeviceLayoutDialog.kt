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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhaoxi.app.device.DeviceInfo
import com.zhaoxi.app.ui.components.AnimatedAppDialog
import com.zhaoxi.app.ui.components.Text
import com.zhaoxi.app.ui.theme.CardWhite
import com.zhaoxi.app.ui.theme.Ink
import com.zhaoxi.app.ui.theme.InkFaint
import com.zhaoxi.app.ui.theme.InkSoft
import com.zhaoxi.app.ui.theme.InkSolid
import com.zhaoxi.app.ui.theme.Line
import com.zhaoxi.app.ui.theme.Lime
import com.zhaoxi.app.ui.theme.OnLime
import com.zhaoxi.app.ui.theme.PaperDeep
import com.zhaoxi.app.ui.theme.Sans
import com.zhaoxi.app.ui.theme.Teal
import com.zhaoxi.app.ui.theme.TealSoft

/** 设备与屏幕布局设置弹窗：自适应 / 平板双栏 / 手机紧凑可选，并支持用户自定义断点宽度与宫格列数，实时预览后保存生效。 */
@Composable
fun DeviceLayoutDialog(onSaved: (String) -> Unit, onClose: () -> Unit) {
    val ctx = LocalContext.current
    var mode by remember { mutableStateOf(DeviceInfo.layoutMode(ctx)) }
    var breakpoint by remember { mutableStateOf(DeviceInfo.customMinWidthDp(ctx).toString()) }
    var colsText by remember { mutableStateOf(DeviceInfo.customToolCols(ctx).let { if (it > 0) it.toString() else "" }) }
    var err by remember { mutableStateOf<String?>(null) }

    val previewMode = mode
    val previewCols = run {
        val custom = colsText.toIntOrNull()
        when {
            custom != null && custom in 1..6 -> custom
            previewMode == DeviceInfo.MODE_WIDE -> 2
            previewMode == DeviceInfo.MODE_COMPACT -> 4
            else -> 3
        }
    }

    @Composable
    fun fieldColors() = OutlinedTextFieldDefaults.colors(
        focusedTextColor = Ink, unfocusedTextColor = Ink,
        focusedContainerColor = CardWhite, unfocusedContainerColor = CardWhite,
        focusedBorderColor = Teal, unfocusedBorderColor = Line,
        cursorColor = Teal, focusedLabelColor = InkSoft, unfocusedLabelColor = InkSoft
    )

    AnimatedAppDialog(onDismissRequest = onClose) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(CardWhite)
                .border(1.dp, Line, RoundedCornerShape(26.dp)).verticalScroll(rememberScrollState()).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("设备识别与屏幕布局模式", fontFamily = Sans, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink)
            Text(
                "设备：${DeviceInfo.deviceName(ctx)} · 系统 ${DeviceInfo.osInfo()}\n当前屏幕：${DeviceInfo.screenSummary(ctx)}",
                fontFamily = Sans, fontSize = 11.sp, lineHeight = 16.sp, color = InkSoft
            )

            val modes = listOf(
                Triple(DeviceInfo.MODE_AUTO, "自适应（按屏幕宽度识别）", "屏幕宽度达到下面填写的断点值时自动按大屏宽排展示，否则按手机布局"),
                Triple(DeviceInfo.MODE_WIDE, "平板大屏双栏", "强制启用大屏宽松布局：工具卡片 2 列大卡、双栏游戏面板优先"),
                Triple(DeviceInfo.MODE_COMPACT, "手机紧凑布局", "强制紧凑：工具宫格 4 列紧凑排列，小屏一屏多看内容")
            )
            modes.forEach { (m, title, desc) ->
                val on = mode == m
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                        .background(if (on) TealSoft else PaperDeep)
                        .border(1.2.dp, if (on) Teal else Line, RoundedCornerShape(14.dp))
                        .clickable { mode = m }.padding(11.dp)
                ) {
                    Text(if (on) "● $title" else "○ $title", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (on) Teal else Ink)
                    Spacer(Modifier.height(3.dp))
                    Text(desc, fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, color = InkSoft)
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("自定义大屏断点宽度 (dp)", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = InkSoft)
                    Spacer(Modifier.height(4.dp))
                    OutlinedTextField(
                        value = breakpoint,
                        onValueChange = { breakpoint = it.filter(Char::isDigit).take(4); err = null },
                        singleLine = true, colors = fieldColors(), modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("默认 600", fontSize = 11.sp, color = InkFaint) }
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text("宫格列数（1–6，空=自动）", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = InkSoft)
                    Spacer(Modifier.height(4.dp))
                    OutlinedTextField(
                        value = colsText,
                        onValueChange = { colsText = it.filter(Char::isDigit).take(1); err = null },
                        singleLine = true, colors = fieldColors(), modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("自动", fontSize = 11.sp, color = InkFaint) }
                    )
                }
            }

            // 实时预览：改了列数或档位立刻看得见
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(PaperDeep).padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("实时预览 · 保存后小工具宫格按 $previewCols 列排列", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Teal)
                val sample = listOf("课表作息", "行程扫描", "远控互传", "AI 助手", "习惯日历", "桌面组件")
                for (r in 0 until (sample.size + previewCols - 1) / previewCols) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (c in 0 until previewCols) {
                            val idx = r * previewCols + c
                            if (idx < sample.size) {
                                Box(
                                    Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(CardWhite)
                                        .padding(vertical = if (previewCols >= 4) 8.dp else 12.dp, horizontal = 4.dp),
                                    contentAlignment = Alignment.Center
                                ) { Text(sample[idx], fontFamily = Sans, fontSize = if (previewCols >= 4) 10.sp else 11.5.sp, fontWeight = FontWeight.Bold, color = Ink, maxLines = 1, textAlign = TextAlign.Center) }
                            } else {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            err?.let { Text(it, fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Teal) }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(50)).background(PaperDeep).clickable(onClick = onClose).padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) { Text("取消", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = InkSoft) }
                Box(
                    Modifier.weight(1.6f).clip(RoundedCornerShape(50)).background(InkSolid).clickable {
                        val bp = breakpoint.toIntOrNull()
                        if (bp == null || bp !in 400..1600) { err = "大屏断点宽度请填 400–1600 之间的整数 dp"; return@clickable }
                        val ct = colsText.trim()
                        if (ct.isNotEmpty() && (ct.toIntOrNull() !in 1..6)) { err = "自定义列数请填 1–6，或留空用自动"; return@clickable }
                        DeviceInfo.setLayoutMode(ctx, mode)
                        DeviceInfo.setCustomMinWidthDp(ctx, bp)
                        DeviceInfo.setCustomToolCols(ctx, ct.toIntOrNull() ?: 0)
                        val msg = when (mode) {
                            DeviceInfo.MODE_WIDE -> "已切换为平板大屏双栏"
                            DeviceInfo.MODE_COMPACT -> "已切换为手机紧凑布局"
                            else -> "已切换为自适应（断点 ${bp}dp）"
                        }
                        onSaved("$msg · 宫格 $previewCols 列已生效")
                    }.padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) { Text("保存并立即生效", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Lime) }
            }
        }
    }
}
