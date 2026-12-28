package com.zhaoxi.app.ui.components
import com.zhaoxi.app.ui.theme.InkSolid

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhaoxi.app.ui.AppLang
import com.zhaoxi.app.ui.theme.CardWhite
import com.zhaoxi.app.ui.theme.Ink
import com.zhaoxi.app.ui.theme.InkSoft
import com.zhaoxi.app.ui.theme.Lime
import com.zhaoxi.app.ui.theme.LimeSoft
import com.zhaoxi.app.ui.theme.OnLime
import com.zhaoxi.app.ui.theme.PaperDeep
import com.zhaoxi.app.ui.theme.Sans
import com.zhaoxi.app.ui.theme.Teal

/**
 * v2.7.2 首次使用 · 小朝带路的圈选式功能导览。
 *
 * 不是「说明书列表」：每一步自动切到对应页面，用聚光孔圈住**真实控件**（底部「拆解」、
 * 周概览、专注页每日英语新闻卡、「我的」设置入口），小朝在气泡里指向并说明这一块怎么用。
 * 位置来自真实控件登记到 [TourAnchors] 的坐标，换机型 / 字体也不会圈偏。
 */
private data class TourStep(
    val key: String,
    val tab: String,
    val title: String,
    val body: String,
    val ask: Boolean = false
)

@Composable
fun IntroTour(
    anchors: Map<String, Rect>,
    petForm: String,
    onNeedTab: (String) -> Unit,
    onLater: () -> Unit,
    onGoMcp: () -> Unit
) {
    var step by remember { mutableIntStateOf(0) }
    val steps = listOf(
        TourStep(
            "capture", "today",
            AppLang.t("点这里说一句话", "Say it here"),
            AppLang.t(
                "橙色「＋」就是「拆解」：把口语原样打进去，例如「明天上午 8 点英语考试，记得带耳机」，朝夕会拆成两条并排好日期、时间。",
                "Orange + is Capture: type “English exam at 8 tomorrow, bring earphones” — it splits into two scheduled items."
            )
        ),
        TourStep(
            "week", "today",
            AppLang.t("周概览与今日安排", "Week strip & today"),
            AppLang.t(
                "左右滑动换周、点某一天看那天的安排；重要日程会置顶成一张卡片，只显示最近的一个（进行中 / 还有几天）。",
                "Swipe to change weeks, tap a day to see its plan. Important events are pinned in one card showing only the nearest one."
            )
        ),
        TourStep(
            "settings", "me",
            AppLang.t("小工具与设置", "Tools & settings"),
            AppLang.t(
                "常用功能都在「我的 → 小工具」：手机远控与互传、习惯日历、桌面组件、英语背诵等；点「设置」可改外观、提醒、AI 接口与备份。课表与考试在日历右上角。",
                "Everyday tools live in Me → Tools: phone remote & file transfer, habit calendar, widget, English spelling and more. Settings holds theme, reminders, AI and backup; Timetable sits at the top of Calendar."
            )
        )
    )
    val cur = steps[step.coerceIn(0, steps.size - 1)]
    LaunchedEffect(step) { onNeedTab(cur.tab) }
    val anchor = anchors[cur.key]

    val pulse by rememberInfiniteTransition(label = "tourPulse").animateFloat(
        0f, 1f, infiniteRepeatable(tween(1150, easing = LinearEasing), RepeatMode.Reverse), label = "pulse"
    )
    var cardH by remember { mutableIntStateOf(0) }

    BoxWithConstraints(Modifier.fillMaxSize().blockTouches()) {
        val density = LocalDensity.current
        val maxW = maxWidth
        val maxH = maxHeight

        // 1) 遮罩：圈出真实控件（圆角矩形聚光孔 + 呼吸光圈）
        Canvas(Modifier.fillMaxSize()) {
            val scrim = Color(0xC40B1412)
            if (anchor == null) {
                drawRect(scrim)
            } else {
                val pad = 6.dp.toPx()
                val l = (anchor.left - pad).coerceAtLeast(0f)
                val t = (anchor.top - pad).coerceAtLeast(0f)
                val r = (anchor.right + pad).coerceAtMost(size.width)
                val b = (anchor.bottom + pad).coerceAtMost(size.height)
                drawRect(scrim, Offset(0f, 0f), Size(size.width, t))
                drawRect(scrim, Offset(0f, b), Size(size.width, size.height - b))
                drawRect(scrim, Offset(0f, t), Size(l, b - t))
                drawRect(scrim, Offset(r, t), Size(size.width - r, b - t))
                val cr = CornerRadius(18.dp.toPx())
                val rectSize = Size(r - l, b - t)
                drawRoundRect(Lime.copy(alpha = 0.30f + 0.25f * pulse), Offset(l, t), rectSize, cr, style = Stroke(9.dp.toPx()))
                drawRoundRect(Lime, Offset(l, t), rectSize, cr, style = Stroke(3.dp.toPx()))
                drawRoundRect(Color.White.copy(alpha = 0.55f), Offset(l, t), rectSize, cr, style = Stroke(1.2.dp.toPx()))
            }
        }

        // 2) 小朝气泡卡
        val cardW: Dp = (maxW - 24.dp).coerceAtMost(356.dp)
        var topOffset: Dp
        var leftOffset: Dp
        if (anchor == null) {
            topOffset = maxH / 2 - 130.dp
            leftOffset = (maxW - cardW) / 2
        } else {
            val aTop = with(density) { anchor.top.toDp() }
            val aBottom = with(density) { anchor.bottom.toDp() }
            val aCx = with(density) { anchor.center.x.toDp() }
            val estH: Dp = cardH.dp.coerceAtLeast(206.dp)
            val below = aBottom + 14.dp + estH <= maxH - 10.dp
            topOffset = if (below) aBottom + 14.dp else (aTop - 14.dp - estH).coerceAtLeast(10.dp)
            leftOffset = (aCx - cardW / 2).coerceIn(8.dp, (maxW - cardW - 8.dp).coerceAtLeast(8.dp))
        }

        Column(
            Modifier
                .offset(x = leftOffset, y = topOffset)
                .width(cardW)
                .onGloballyPositioned { cardH = it.size.height }
                .clip(RoundedCornerShape(22.dp))
                .background(CardWhite)
                .border(1.5.dp, Lime, RoundedCornerShape(22.dp))
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(48.dp).clip(CircleShape).background(LimeSoft).border(2.dp, Lime, CircleShape),
                    contentAlignment = Alignment.Center
                ) { PetAvatarSmall(petForm, Modifier.size(42.dp)) }
                Spacer(Modifier.width(9.dp))
                Column(Modifier.weight(1f)) {
                    Text(cur.title, fontFamily = Sans, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                    Text(
                        AppLang.t("小朝带你逛 · ${step + 1}/${steps.size}", "Xiaochao shows you around · ${step + 1}/${steps.size}"),
                        fontFamily = Sans, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = Teal
                    )
                }
                Box(
                    Modifier.size(28.dp).clip(CircleShape).background(PaperDeep).clickable { onLater() },
                    contentAlignment = Alignment.Center
                ) { Text("✕", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = InkSoft) }
            }
            Spacer(Modifier.height(8.dp))
            Text(cur.body, fontFamily = Sans, fontSize = 12.5.sp, lineHeight = 19.sp, color = InkSoft)
            Spacer(Modifier.height(8.dp))
            if (cur.ask) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PressBox(
                        onClick = onGoMcp,
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(Lime).padding(horizontal = 13.dp, vertical = 8.dp)
                    ) { Text(AppLang.t("✅ 好，去设置开启", "✅ Open settings"), fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = OnLime) }
                    PressBox(
                        onClick = onLater,
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(PaperDeep).padding(horizontal = 13.dp, vertical = 8.dp)
                    ) { Text(AppLang.t("以后再说", "Later"), fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = InkSoft) }
                }
            }
            if (step < steps.size - 1) {
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        repeat(steps.size) { i ->
                            Box(
                                Modifier.size(if (i == step) 16.dp else 6.dp, 6.dp).clip(RoundedCornerShape(50))
                                    .background(if (i == step) Teal else PaperDeep)
                            )
                        }
                    }
                    if (step > 0) {
                        PressBox(
                            onClick = { step -= 1 },
                            modifier = Modifier.clip(RoundedCornerShape(50)).background(PaperDeep).padding(horizontal = 12.dp, vertical = 7.dp)
                        ) { Text(AppLang.t("上一步", "Back"), fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = InkSoft) }
                        Spacer(Modifier.width(7.dp))
                    }
                    PressBox(
                        onClick = { step += 1 },
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(InkSolid).padding(horizontal = 14.dp, vertical = 7.dp)
                    ) {
                        Text(
                            if (step == steps.size - 2) AppLang.t("下一步 · 设置", "Next — Settings") else AppLang.t("下一步", "Next"),
                            fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Lime
                        )
                    }
                }
            }
        }
    }
}
