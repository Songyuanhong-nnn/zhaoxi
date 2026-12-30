package com.zhaoxi.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhaoxi.app.ui.AppLang
import com.zhaoxi.app.ui.theme.CardWhite
import com.zhaoxi.app.ui.theme.Ink
import com.zhaoxi.app.ui.theme.InkSoft
import com.zhaoxi.app.ui.theme.InkSolid
import com.zhaoxi.app.ui.theme.Lime
import com.zhaoxi.app.ui.theme.PaperDeep
import com.zhaoxi.app.ui.theme.Sans
import com.zhaoxi.app.ui.theme.Teal

/**
 * 小朝高亮式新手引导（动效版）。
 *
 * 上一版是四张静止图：位置硬切、没有呼吸感，看着像 PPT。这一版：
 *  - 聚光孔在步骤之间用 spring 平滑移动 + 缩放，不是「跳」过去；
 *  - 孔外圈有持续扩散的呼吸光环，说明「这里可点」；
 *  - 孔中心有一个循环下压的手指指示点；
 *  - 提示卡随步骤切换做上滑淡入 / 下滑淡出；
 *  - 进度点随步骤平滑加长；
 *  - 右上角常驻关闭键，随时退出。
 */
@Composable
fun CoachTour(onDone: () -> Unit) {
    var step by remember { mutableIntStateOf(0) }
    val steps = listOf(
        CoachStep(
            title = AppLang.t("拆解", "Capture"),
            body = AppLang.t(
                "中间橙色「＋」：一句话拆成作业、考试、会议和日程，标题会自动去掉口水词。",
                "Orange + in the middle splits a sentence into homework, exams, meetings and events, stripping filler words."
            ),
            anchorX = 0.5f, anchorY = -1f, radius = 44f
        ),
        CoachStep(
            title = AppLang.t("专注 · 心流调律", "Focus · Flow Tuning"),
            body = AppLang.t(
                "底部「专注」：写下锚点目标，把杂念存进暂存舱再开工；走神拉回来会记为回神，结束后凝结专属晶片。想逛小镇可切到「小镇漫游」。",
                "Focus tab: set an anchor goal, park stray thoughts, and condense a unique spectrum shard after focusing. Switch to Town Roam to explore."
            ),
            anchorX = 0.70f, anchorY = -1f, radius = 46f
        ),
        CoachStep(
            title = AppLang.t("小朝", "Xiaochao"),
            body = AppLang.t(
                "右下角小朝：点它看今日建议；喂食、摸摸、改名都是图像按钮。",
                "Xiaochao in the corner: tap for today's tip; feed, pet and rename are picture buttons."
            ),
            anchorX = 1f, anchorY = -1f, radius = 46f, offsetX = -52f, offsetY = -62f
        ),
        CoachStep(
            title = AppLang.t("周概览与健康", "Week & health"),
            body = AppLang.t(
                "今天页：周概览左右滑动切周、过去日期浅灰；下面还有近一星期安排和健康饮水。",
                "On Today: swipe the week strip to change weeks, past days show in soft grey, with next-7-day and health cards below."
            ),
            anchorX = 0.5f, anchorY = 0.36f, radius = 92f
        )
    )
    val cur = steps.getOrNull(step) ?: return

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = maxWidth
        val h = maxHeight
        val rawX = if (cur.anchorX >= 1f) w.value + cur.offsetX else w.value * cur.anchorX + cur.offsetX
        val rawY = if (cur.anchorY < 0f) h.value - 76f + cur.offsetY else h.value * cur.anchorY + cur.offsetY
        val holeX by animateDpAsState(rawX.dp, spring(dampingRatio = 0.76f, stiffness = 170f), label = "holeX")
        val holeY by animateDpAsState(rawY.dp, spring(dampingRatio = 0.76f, stiffness = 170f), label = "holeY")
        val holeR by animateDpAsState(cur.radius.dp, spring(dampingRatio = 0.72f, stiffness = 200f), label = "holeR")

        val pulse by rememberInfiniteTransition(label = "pulse").animateFloat(
            initialValue = 0f, targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(1600, easing = LinearEasing), RepeatMode.Restart),
            label = "pulse"
        )
        val tap by rememberInfiniteTransition(label = "tap").animateFloat(
            initialValue = 0f, targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(1200, easing = LinearEasing), RepeatMode.Reverse),
            label = "tap"
        )

        Canvas(Modifier.fillMaxSize()) {
            val cx = holeX.toPx()
            val cy = holeY.toPx()
            val r = holeR.toPx()
            val scrim = Color(0xB30B1412)
            val left = (cx - r).coerceAtLeast(0f)
            val top = (cy - r).coerceAtLeast(0f)
            val right = (cx + r).coerceAtMost(size.width)
            val bottom = (cy + r).coerceAtMost(size.height)
            drawRect(scrim, Offset(0f, 0f), Size(size.width, top))
            drawRect(scrim, Offset(0f, bottom), Size(size.width, size.height - bottom))
            drawRect(scrim, Offset(0f, top), Size(left, bottom - top))
            drawRect(scrim, Offset(right, top), Size(size.width - right, bottom - top))

            drawCircle(
                color = Lime.copy(alpha = (1f - pulse) * 0.40f),
                radius = r + 10f + pulse * 30f,
                center = Offset(cx, cy),
                style = Stroke(width = 2.4f)
            )
            drawCircle(Lime, radius = r, center = Offset(cx, cy), style = Stroke(width = 3.2f))
            drawCircle(Color.White.copy(alpha = 0.5f), radius = r + 9f, center = Offset(cx, cy), style = Stroke(width = 1.2f))

            val fs = 1f - tap * 0.18f
            val fx = cx
            val fy = cy + 4f - tap * 8f
            drawCircle(Color(0xF2FFFFFF), radius = 12f * fs, center = Offset(fx, fy))
            drawCircle(Color(0x334B5560), radius = 12f * fs, center = Offset(fx, fy), style = Stroke(width = 1.4f))
            drawCircle(Teal, radius = 4.6f * fs, center = Offset(fx, fy - 1f))
        }

        val tipTop = if (cur.anchorY > 0f) 76.dp else (h - 262.dp).coerceAtLeast(96.dp)
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .padding(top = tipTop, start = 18.dp, end = 18.dp)
                .widthIn(max = 344.dp)
                .fillMaxWidth()
        ) {
            AnimatedContent(
                targetState = step,
                transitionSpec = {
                    (slideInVertically(tween(260)) { it / 3 } + fadeIn(tween(220))) togetherWith
                        (slideOutVertically(tween(180)) { -it / 4 } + fadeOut(tween(140)))
                },
                label = "coachTip"
            ) { s ->
                val c = steps.getOrNull(s) ?: return@AnimatedContent
                Column(
                    Modifier
                        .fillMaxWidth()
                        .shadow(18.dp, RoundedCornerShape(24.dp), clip = false)
                        .clip(RoundedCornerShape(24.dp))
                        .background(CardWhite)
                        .border(1.5.dp, Lime, RoundedCornerShape(24.dp))
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.clip(RoundedCornerShape(8.dp)).background(Lime).padding(horizontal = 7.dp, vertical = 3.dp)) {
                            Text(
                                AppLang.t("小朝引导 ${s + 1}/${steps.size}", "Xiaochao guide ${s + 1}/${steps.size}"),
                                fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.OnLime
                            )
                        }
                        Spacer(Modifier.width(7.dp))
                        Text(c.title, fontFamily = Sans, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
                        Text(
                            AppLang.t("跳过", "Skip"),
                            fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = InkSoft,
                            modifier = Modifier.clip(RoundedCornerShape(50)).clickable { onDone() }.padding(horizontal = 6.dp, vertical = 4.dp)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(c.body, fontFamily = Sans, fontSize = 12.5.sp, lineHeight = 19.sp, color = Ink)
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.weight(1f)) {
                            repeat(steps.size) { i ->
                                val wide by animateDpAsState(
                                    if (i == s) 18.dp else 6.dp,
                                    spring(dampingRatio = 0.6f, stiffness = 520f),
                                    label = "dotW"
                                )
                                Box(
                                    Modifier
                                        .height(6.dp)
                                        .width(wide)
                                        .clip(RoundedCornerShape(50))
                                        .background(if (i == s) Teal else PaperDeep)
                                )
                            }
                        }
                        PressBox(
                            onClick = { if (s >= steps.lastIndex) onDone() else step = s + 1 },
                            modifier = Modifier.clip(RoundedCornerShape(50)).background(InkSolid).padding(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Text(
                                if (s >= steps.lastIndex) AppLang.t("开始用吧", "Get started") else AppLang.t("下一步", "Next"),
                                fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Lime
                            )
                        }
                    }
                }
            }
        }

        Box(
            Modifier
                .align(Alignment.TopEnd)
                .padding(top = 12.dp, end = 14.dp)
                .size(30.dp)
                .clip(RoundedCornerShape(50))
                .background(Color(0x33FFFFFF))
                .clickable { onDone() },
            contentAlignment = Alignment.Center
        ) {
            Text("✕", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
        }
    }
}

private data class CoachStep(
    val title: String,
    val body: String,
    val anchorX: Float,
    val anchorY: Float,
    val radius: Float,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f
)
