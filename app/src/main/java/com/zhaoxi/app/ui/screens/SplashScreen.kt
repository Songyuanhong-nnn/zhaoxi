package com.zhaoxi.app.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import com.zhaoxi.app.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhaoxi.app.R
import com.zhaoxi.app.ui.theme.Display
import com.zhaoxi.app.ui.theme.Lime
import com.zhaoxi.app.ui.theme.Sans
import com.zhaoxi.app.update.UpdateChecker
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

/**
 * 冷启动入场动画（约 1.9 秒，v2.20.2 起中央主图采用新版发光日环封面图）：
 * 深松绿晨光 → 「日环」自右上方顺时针描出 → 中央勾号写入 → 字标、分隔线、标语依次浮现 → 整层淡出进入 App。
 * 日环与勾号的路径、配色与启动图标同源，都是 Compose 原生矢量动画。
 */
@Composable
fun BrandSplash(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val version = remember { UpdateChecker.currentVersion(context) }
    val ringProgress = remember { Animatable(0f) }
    val checkProgress = remember { Animatable(0f) }
    val markScale = remember { Animatable(0.90f) }
    val glow = remember { Animatable(0f) }
    val titleAlpha = remember { Animatable(0f) }
    val titleShift = remember { Animatable(18f) }
    val subAlpha = remember { Animatable(0f) }
    val lineWidth = remember { Animatable(0f) }
    val taglineAlpha = remember { Animatable(0f) }
    val trans = rememberInfiniteTransition(label = "splashFlow")
    val flow by trans.animateFloat(
        0f, 1f,
        infiniteRepeatable(tween(3200, easing = LinearEasing), RepeatMode.Restart),
        label = "splashFlowValue"
    )
    val breathe by trans.animateFloat(
        0.82f, 1.06f,
        infiniteRepeatable(tween(1700, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "splashBreathe"
    )

    LaunchedEffect(Unit) { glow.animateTo(1f, tween(700, easing = FastOutSlowInEasing)) }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(70)
        ringProgress.animateTo(1f, tween(760, easing = CubicBezierEasing(0.25f, 0.85f, 0.25f, 1f)))
    }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(360)
        checkProgress.animateTo(1f, tween(500, easing = CubicBezierEasing(0.22f, 0.8f, 0.2f, 1f)))
    }
    LaunchedEffect(Unit) { markScale.animateTo(1f, tween(1050, easing = CubicBezierEasing(0.16f, 0.9f, 0.2f, 1f))) }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(520)
        titleAlpha.animateTo(1f, tween(440))
    }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(520)
        titleShift.animateTo(0f, tween(560, easing = FastOutSlowInEasing))
    }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(760)
        lineWidth.animateTo(1f, tween(560, easing = FastOutSlowInEasing))
    }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(700)
        subAlpha.animateTo(1f, tween(420))
    }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(880)
        taglineAlpha.animateTo(1f, tween(480))
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    0f to Color(0xFF194A3E),
                    0.46f to Color(0xFF0E3028),
                    1f to Color(0xFF061914)
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        // 晨光、细微星尘与缓慢流动的氛围弧线
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val cx = w / 2f
            val cy = h * 0.50f
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(
                        Color(0xFFFFC36E).copy(alpha = 0.24f * glow.value * breathe),
                        Color(0xFFDDF26B).copy(alpha = 0.07f * glow.value),
                        Color.Transparent
                    ),
                    center = Offset(cx, cy - h * 0.015f),
                    radius = w * 0.68f
                ),
                radius = w * 0.68f,
                center = Offset(cx, cy - h * 0.015f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(Color(0xFFDDF26B).copy(alpha = 0.08f * glow.value), Color.Transparent),
                    center = Offset(w * 0.06f, h * 0.92f),
                    radius = w * 0.56f
                ),
                radius = w * 0.56f,
                center = Offset(w * 0.06f, h * 0.92f)
            )
            val orbitCenter = Offset(cx, cy - 12.dp.toPx())
            for (i in 0..2) {
                drawCircle(
                    color = Color(0xFFF7F4EC).copy(alpha = 0.060f - i * 0.013f),
                    radius = w * (0.345f + i * 0.082f),
                    center = orbitCenter,
                    style = Stroke(width = 1.dp.toPx())
                )
            }
            val r = w * 0.388f
            val start = -116f + flow * 232f
            drawArc(
                color = Lime.copy(alpha = 0.38f * glow.value),
                startAngle = start,
                sweepAngle = 42f,
                useCenter = false,
                topLeft = Offset(orbitCenter.x - r, orbitCenter.y - r),
                size = Size(r * 2, r * 2),
                style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
            )
            val ang = Math.toRadians((start + 61.0))
            drawCircle(
                color = Color(0xFFFF9B78).copy(alpha = 0.78f * glow.value),
                radius = 2.4.dp.toPx(),
                center = Offset(orbitCenter.x + cos(ang).toFloat() * r, orbitCenter.y + sin(ang).toFloat() * r)
            )
            val dust = listOf(
                Triple(0.16f, 0.18f, 1.3f), Triple(0.29f, 0.12f, 0.9f), Triple(0.79f, 0.16f, 1.2f),
                Triple(0.88f, 0.30f, 0.8f), Triple(0.12f, 0.67f, 0.9f), Triple(0.85f, 0.72f, 1.1f),
                Triple(0.74f, 0.83f, 0.7f), Triple(0.22f, 0.81f, 0.7f)
            )
            dust.forEachIndexed { i, (fx, fy, rr) ->
                val raw = ((flow + i * 0.17f) % 1f)
                val tw = 0.28f + 0.56f * (if (raw > 0.5f) 1f - raw else raw) * 2f
                drawCircle(
                    color = Color(0xFFFFF5DE).copy(alpha = tw * glow.value),
                    radius = rr.dp.toPx(),
                    center = Offset(w * fx, h * fy)
                )
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(172.dp)
                    .graphicsLayer {
                        scaleX = markScale.value
                        scaleY = markScale.value
                    },
                contentAlignment = Alignment.Center
            ) {
                // v2.20.2：改用新版发光日环封面图圆形呈现，显示尺寸较旧 184.dp 收小，避免主视觉顶得过大
                Image(
                    painter = painterResource(id = R.drawable.ic_launcher_full),
                    contentDescription = "朝夕",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(164.dp)
                        .clip(CircleShape)
                )
            }
            Spacer(Modifier.height(6.dp))
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.graphicsLayer {
                    alpha = titleAlpha.value
                    translationY = titleShift.value.dp.toPx()
                }
            ) {
                Text(
                    "朝夕",
                    fontFamily = Display,
                    fontSize = 46.sp,
                    lineHeight = 52.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFFFF8E8),
                    letterSpacing = 6.sp
                )
                Spacer(Modifier.height(9.dp))
                Text(
                    "ZHAOXI  ·  DAILY  RITUAL",
                    fontFamily = Sans,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 3.4.sp,
                    color = Lime
                )
            }
            Spacer(Modifier.height(22.dp))
            Canvas(Modifier.width(132.dp).height(2.dp)) {
                val end = size.width * lineWidth.value
                drawLine(
                    brush = Brush.horizontalGradient(listOf(Lime, Color(0xFFFFA56B))),
                    start = Offset((size.width - end) / 2f, 1f),
                    end = Offset((size.width + end) / 2f, 1f),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
            Spacer(Modifier.height(16.dp))
            Text(
                "把今天，安顿好。",
                fontFamily = Sans,
                fontSize = 13.sp,
                letterSpacing = 1.6.sp,
                color = Color(0xFFFFF8E8).copy(alpha = 0.74f * subAlpha.value),
                textAlign = TextAlign.Center,
                modifier = Modifier.graphicsLayer { translationY = 8.dp.toPx() * (1f - subAlpha.value) }
            )
        }

        Text(
            "一句话安放今天  ·  v$version",
            fontFamily = Sans,
            fontSize = 9.5.sp,
            letterSpacing = 0.4.sp,
            color = Color(0xFFFFF8E8).copy(alpha = 0.40f * taglineAlpha.value),
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 46.dp)
        )
    }
}

/** Compose 原生绘制的「日环」标识；ringProgress 与 checkProgress 控制描线进度。 */
@Composable
private fun SolarLoopMark(
    ringProgress: Float,
    checkProgress: Float,
    glow: Float,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val s = min(size.width, size.height)
        val origin = Offset((size.width - s) / 2f, (size.height - s) / 2f)
        translate(origin.x, origin.y) {
            val k = s / 1024f
            val cx = 512f * k
            val cy = 524f * k
            val radius = 286f * k
            val ringStroke = 76f * k
            val ringTopLeft = Offset(cx - radius, cy - radius)
            val ringSize = Size(radius * 2f, radius * 2f)

            // 环的暖色光晕
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(Color(0xFFDDF26B).copy(alpha = 0.13f * glow), Color.Transparent),
                    center = Offset(cx, cy),
                    radius = s * 0.46f
                ),
                radius = s * 0.46f,
                center = Offset(cx, cy)
            )

            val ringStops = listOf(
                0f to Color(0xFFEEFF86),
                0.38f to Lime,
                0.70f to Color(0xFFFFDC5C),
                1f to Color(0xFFFFA85E)
            )
            fun ringColor(t: Float): Color {
                val v = t.coerceIn(0f, 1f)
                for (i in 0 until ringStops.size - 1) {
                    val (a, ca) = ringStops[i]
                    val (b, cb) = ringStops[i + 1]
                    if (v <= b) return lerp(ca, cb, (v - a) / (b - a))
                }
                return ringStops.last().second
            }
            val fullSweep = 324f
            val drawnSweep = fullSweep * ringProgress.coerceIn(0f, 1f)
            if (drawnSweep > 0.1f) {
                val steps = kotlin.math.ceil(drawnSweep / 3f).toInt().coerceAtLeast(1)
                for (i in 0 until steps) {
                    val offset = i * 3f
                    val sweep = min(3.15f, drawnSweep - offset)
                    if (sweep <= 0f) break
                    val t = (offset + sweep / 2f) / fullSweep
                    drawArc(
                        color = ringColor(t),
                        startAngle = -58f + offset,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = ringTopLeft,
                        size = ringSize,
                        style = Stroke(width = ringStroke, cap = StrokeCap.Round)
                    )
                }
            }

            // 勾号：从折点写入，沿两段向量按进度描出
            if (checkProgress > 0.001f) {
                fun p(x: Float, y: Float) = Offset(x * k, y * k)
                val a = p(366f, 532f)
                val b = p(466f, 632f)
                val c = p(672f, 396f)
                val d1 = hypot((b.x - a.x).toDouble(), (b.y - a.y).toDouble()).toFloat()
                val d2 = hypot((c.x - b.x).toDouble(), (c.y - b.y).toDouble()).toFloat()
                val remaining = (d1 + d2) * checkProgress.coerceIn(0f, 1f)
                val path = Path().apply {
                    moveTo(a.x, a.y)
                    if (remaining <= d1) {
                        val u = remaining / d1
                        lineTo(a.x + (b.x - a.x) * u, a.y + (b.y - a.y) * u)
                    } else {
                        lineTo(b.x, b.y)
                        val u = ((remaining - d1) / d2).coerceAtMost(1f)
                        lineTo(b.x + (c.x - b.x) * u, b.y + (c.y - b.y) * u)
                    }
                }
                drawPath(
                    path = path,
                    brush = Brush.linearGradient(
                        colors = listOf(Color(0xFFFFFBEB), Color(0xFFF8F6D8), Color(0xFFFFF2A4)),
                        start = a,
                        end = c
                    ),
                    style = Stroke(width = 78f * k, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }
        }
    }
}
