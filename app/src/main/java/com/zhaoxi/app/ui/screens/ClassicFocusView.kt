package com.zhaoxi.app.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhaoxi.app.data.Workshop
import com.zhaoxi.app.data.iso
import com.zhaoxi.app.focus.FocusEngine
import com.zhaoxi.app.focus.FocusOverlay
import com.zhaoxi.app.state.ZhaoxiState
import com.zhaoxi.app.ui.components.PressBox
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
import com.zhaoxi.app.ui.theme.PaperDeep
import com.zhaoxi.app.ui.theme.Sans
import com.zhaoxi.app.ui.theme.Teal
import com.zhaoxi.app.ui.theme.TealSoft
import java.time.LocalDate

/**
 * v2.14 版本 B：经典极简专注版（与小镇探索版并存，顶部可切换）。
 * 直接复用 FocusEngine / FocusOverlay / 白名单 / 白噪音，不用走木工坊、进门、走到刨床的流程。
 */
@Composable
fun ClassicFocusView(
    state: ZhaoxiState,
    duration: Int,
    onDurationChange: (Int) -> Unit,
    onCustomDuration: () -> Unit,
    enforced: Boolean,
    onEnforcedChange: (Boolean) -> Unit,
    onOpenWhitelist: () -> Unit,
    onOpenNoise: () -> Unit,
    onOpenTaskPicker: () -> Unit,
    onDirectStart: () -> Unit,
    onAbandonClick: () -> Unit,
    onBanner: (String) -> Unit
) {
    val ctx = LocalContext.current
    val running = FocusEngine.running
    val paused = FocusEngine.paused
    val remain = FocusEngine.remainSec
    val total = FocusEngine.totalSec.coerceAtLeast(1)
    val overlayOk = FocusOverlay.canDraw(ctx)
    val usageOk = FocusOverlay.hasUsageAccess(ctx)
    val wl = state.data.focusWhitelist
    val todayMin = state.data.focus.dayMinutes[LocalDate.now().iso()] ?: 0
    val targetSec = if (running) total else duration * 60
    val leftSec = if (running) remain else duration * 60
    val progress by animateFloatAsState(
        targetValue = if (running) FocusEngine.progress.coerceIn(0f, 1f) else 0f,
        animationSpec = tween(500), label = "classicRing"
    )
    val shape = RoundedCornerShape(28.dp)
    // 强制模式专属深靛紫配色：与普通模式的青绿/墨绿明显区分，更深更沉稳
    val enfBg = Color(0xFF241B45)
    val enfInk = Color(0xFFF3EFFF)
    val enfMuted = Color(0xFFC9BCFF)
    val enfAccent = Color(0xFF8E7BFF)

    Column(Modifier.fillMaxWidth().padding(bottom = 36.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 大圆环计时主卡
        Column(
            Modifier.fillMaxWidth().clip(shape).background(if (enforced) enfBg else CardWhite)
                .border(1.dp, if (enforced) enfAccent.copy(alpha = 0.5f) else Line, shape).padding(horizontal = 20.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(if (running) (if (enforced) "强制专注进行中" else "专注进行中") else if (enforced) "强制模式 · 深度专注" else "经典专注 · 一键开始", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (enforced) enfMuted else Teal)
            Spacer(Modifier.height(18.dp))
            Box(Modifier.size(232.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxWidth().height(232.dp)) {
                    val stroke = 14.dp.toPx()
                    val pad = stroke / 2 + 4.dp.toPx()
                    drawArc(if (enforced) Color(0xFF3A2E66) else Color(0xFFE9E5D8), -90f, 360f, false, topLeft = Offset(pad, pad), size = Size(size.width - pad * 2, size.height - pad * 2), style = Stroke(stroke, cap = StrokeCap.Round))
                    drawArc(
                        if (enforced) enfAccent else Teal, -90f, 360f * progress, false,
                        topLeft = Offset(pad, pad), size = Size(size.width - pad * 2, size.height - pad * 2),
                        style = Stroke(stroke, cap = StrokeCap.Round)
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        FocusEngine.clock(leftSec), fontFamily = Display, fontSize = 52.sp, fontWeight = FontWeight.Bold, color = if (enforced) enfInk else Ink
                    )
                    Text(
                        if (paused) "已暂停" else if (running) "${total / 60} 分钟目标" else if (enforced) "强制模式已就绪" else "准备开始",
                        fontFamily = Sans, fontSize = 11.sp, color = if (enforced) enfMuted else InkSoft
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            Text(
                FocusEngine.taskTitle.ifBlank { if (running) "自由专注" else "不绑任务也可以，直接计时" },
                fontFamily = Sans, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (enforced) enfInk else Ink, maxLines = 1
            )
            Spacer(Modifier.height(14.dp))

            if (!running) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(15, 25, 45, 60).forEach { m ->
                        val on = duration == m
                        PressBox(onClick = { onDurationChange(m) }, modifier = Modifier.weight(1f).clip(RoundedCornerShape(50)).background(if (on) (if (enforced) enfAccent else InkSolid) else (if (enforced) Color(0xFF352A5E) else PaperDeep)).padding(vertical = 9.dp)) {
                            Text("${m}分", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = if (on) Color.White else (if (enforced) enfMuted else InkSoft))
                        }
                    }
                    val isC = duration !in listOf(15, 25, 45, 60)
                    PressBox(onClick = onCustomDuration, modifier = Modifier.weight(1.2f).clip(RoundedCornerShape(50)).background(if (isC) (if (enforced) enfAccent else InkSolid) else (if (enforced) Color(0xFF352A5E) else PaperDeep)).padding(vertical = 9.dp)) {
                        Text(if (isC) "${duration}分" else "自定义", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = if (isC) Color.White else (if (enforced) enfMuted else InkSoft))
                    }
                }
                Spacer(Modifier.height(10.dp))
                PressBox(onClick = onOpenTaskPicker, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (enforced) Color(0xFF352A5E) else Paper).padding(horizontal = 12.dp, vertical = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Flag, null, tint = if (enforced) enfMuted else Teal, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            FocusEngine.taskTitle.ifBlank { "绑定今天要做的任务（可不选）" },
                            fontFamily = Sans, fontSize = 12.sp, color = if (enforced) enfInk else (if (FocusEngine.taskTitle.isBlank()) InkSoft else Ink),
                            modifier = Modifier.weight(1f), maxLines = 1
                        )
                        Icon(Icons.Rounded.ChevronRight, null, tint = if (enforced) enfMuted else InkFaint, modifier = Modifier.size(16.dp))
                    }
                }
                Spacer(Modifier.height(12.dp))
                PressBox(onClick = onDirectStart, modifier = Modifier.fillMaxWidth().height(54.dp).clip(RoundedCornerShape(18.dp)).background(
                    if (enforced) Brush.horizontalGradient(listOf(Color(0xFF7B62E8), Color(0xFF5740B8)))
                    else Brush.horizontalGradient(listOf(Color(0xFFDDF26B), Color(0xFFCDEB47)))
                )) {
                    Text(if (enforced) "开始强制专注 · ${duration} 分钟" else "开始专注 · ${duration} 分钟", fontFamily = Sans, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = if (enforced) Color.White else Color(0xFF14231D))
                }
                Spacer(Modifier.height(6.dp))
                Text("点击立即开始，不用先走到作坊。完成可得 ${Workshop.rewardCoins(duration, enforced)} 工分" + if (enforced) "（强制模式 ×1.2）" else "", fontFamily = Sans, fontSize = 10.sp, color = InkFaint)
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PressBox(onClick = { if (paused) FocusEngine.resume() else FocusEngine.pause() }, modifier = Modifier.weight(1.4f).height(50.dp).clip(RoundedCornerShape(16.dp)).background(if (paused) InkSolid else PaperDeep)) {
                        Text(if (paused) "继续专注" else "暂停一下", fontFamily = Sans, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (paused) Lime else Ink)
                    }
                    PressBox(onClick = onAbandonClick, modifier = Modifier.weight(1f).height(50.dp).clip(RoundedCornerShape(16.dp)).background(CoralSoft)) {
                        Text("放弃本次", fontFamily = Sans, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.CoralStrong)
                    }
                }
                Spacer(Modifier.height(8.dp))
                if (enforced) {
                    Text("强制专注中：切到非白名单应用会被全屏拦回；放弃或中断不发工分。", fontFamily = Sans, fontSize = 10.5.sp, color = Coral)
                }
            }
        }

        // 普通 / 强制 / 白名单 / 白噪音 收进默认折叠面板：首屏只体现「专注」本身
        var advOpen by remember { mutableStateOf(false) }
        Column(
            Modifier.fillMaxWidth().clip(shape).background(CardWhite).border(1.dp, Line, shape).padding(horizontal = 16.dp, vertical = 12.dp)
                .animateContentSize()
        ) {
            Row(Modifier.fillMaxWidth().clickable { advOpen = !advOpen }, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("⚙ 专注设置与工具", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink)
                    Text("专注模式 · 白名单 · 白噪音", fontFamily = Sans, fontSize = 10.sp, color = InkFaint)
                }
                Text(if (advOpen) "收起 ∧" else "展开 ∨", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Teal)
            }
            if (advOpen) {
            Column(Modifier.fillMaxWidth().padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(false to ("普通模式" to "随时可看消息"), true to ("强制模式" to "切出全屏拦回")).forEach { (flag, pair) ->
                    val on = enforced == flag
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(if (on) (if (flag) enfBg else InkSolid) else Paper).clickable(enabled = !running || flag == enforced) {
                            onEnforcedChange(flag)
                            if (!flag) FocusOverlay.hide()
                        }.padding(vertical = 10.dp, horizontal = 12.dp)
                    ) {
                        Text(pair.first, fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (on) (if (flag) enfMuted else Lime) else Ink)
                        Text(pair.second, fontFamily = Sans, fontSize = 10.sp, color = if (on) Color.White.copy(alpha = 0.85f) else InkSoft)
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(if (overlayOk) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber, null, tint = if (overlayOk) Teal else Amber, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    if (overlayOk) "悬浮窗已就绪，白名单应用可正常打开" else "强制模式需要「显示在其他应用上层」权限，开启时会引导授权",
                    fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft
                )
            }
            // 白名单入口始终可见（先设白名单再开强制也可以）
            PressBox(onClick = onOpenWhitelist, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (enforced) Color(0xFFEDE9FF) else Paper).padding(horizontal = 12.dp, vertical = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("专注白名单 · 已选 ${wl.size} 个应用", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink)
                        Text(if (usageOk) "白名单内的 App 在强制专注时不会被拦截" else "未开「使用情况访问」时白名单不生效（点我去开启）", fontFamily = Sans, fontSize = 10.sp, color = if (usageOk) InkSoft else Amber)
                    }
                    Text("管理 ›", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Teal)
                }
            }
            PressBox(onClick = onOpenNoise, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Paper).padding(horizontal = 12.dp, vertical = 10.dp)) {
                Text(if (com.zhaoxi.app.focus.WhiteNoise.playingNow) "🎧 白噪音混音播放中 · 点我调整音色/定时" else "🌧 搭配白噪音混音（13 种真实录音随机淡化叠加）", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (com.zhaoxi.app.focus.WhiteNoise.playingNow) Teal else Ink)
            }
            }
            }
        }


        // 今日统计极简条
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(20.dp)).padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("今日已专注", fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft)
                Text("$todayMin 分钟", fontFamily = Display, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Ink)
            }
            Column(Modifier.weight(1f)) {
                Text("累计专注", fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft)
                Text("${state.data.focus.minutes} 分钟", fontFamily = Display, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Ink)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("当前工分", fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft)
                Text("${state.data.focus.coins}", fontFamily = Display, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Teal)
            }
        }
    }
}
