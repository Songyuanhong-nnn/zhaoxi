package com.zhaoxi.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import com.zhaoxi.app.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhaoxi.app.data.TaskItem
import com.zhaoxi.app.data.TaskType
import com.zhaoxi.app.ui.theme.CardWhite
import com.zhaoxi.app.ui.theme.Coral
import com.zhaoxi.app.ui.theme.Ink
import com.zhaoxi.app.ui.theme.InkSoft
import com.zhaoxi.app.ui.theme.Lime
import com.zhaoxi.app.ui.theme.Line
import com.zhaoxi.app.ui.theme.PaperDeep
import com.zhaoxi.app.ui.theme.Sans
import com.zhaoxi.app.ui.theme.TealSoft
import com.zhaoxi.app.ui.theme.Violet
import com.zhaoxi.app.ui.theme.color
import com.zhaoxi.app.ui.theme.icon
import com.zhaoxi.app.ui.theme.softColor
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
import com.zhaoxi.app.ui.theme.InkSolid

@Composable
fun TypeBadge(type: TaskType, modifier: Modifier = Modifier, compact: Boolean = false) {
    val c = type.color()
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(type.softColor())
            .padding(horizontal = if (compact) 8.dp else 10.dp, vertical = if (compact) 4.dp else 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(type.icon(), contentDescription = null, tint = c, modifier = Modifier.size(if (compact) 12.dp else 14.dp))
        Text(
            type.label,
            fontFamily = Sans,
            fontSize = if (compact) 10.5.sp else 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = c
        )
    }
}

@Composable
fun CircleIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 42.dp,
    container: Color = CardWhite,
    tint: Color = Ink,
    border: Boolean = true
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(container)
            .then(if (border) Modifier.border(1.dp, Line.copy(alpha = 0.85f), CircleShape) else Modifier)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(size * 0.46f))
    }
}

@Composable
fun FilterPill(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    count: Int? = null
) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier = modifier
            .clip(shape)
            .background(if (selected) InkSolid else CardWhite)
            .border(1.dp, if (selected) InkSolid else Line, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Text(
            text,
            fontFamily = Sans,
            fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) Color.White else InkSoft
        )
        if (count != null) {
            Text(
                count.toString(),
                fontFamily = Sans,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = if (selected) Lime else InkSoft.copy(alpha = 0.75f)
            )
        }
    }
}

@Composable
fun PillTag(
    text: String,
    background: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(background)
            .padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (icon != null) Icon(icon, null, tint = contentColor, modifier = Modifier.size(12.dp))
        Text(text, fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = contentColor, maxLines = 1)
    }
}

@Composable
fun SheetHandle(modifier: Modifier = Modifier, color: Color = Ink.copy(alpha = 0.14f)) {
    Box(
        modifier = modifier
            .padding(top = 10.dp, bottom = 6.dp)
            .width(40.dp)
            .height(4.dp)
            .clip(RoundedCornerShape(50))
            .background(color)
    )
}

/** 把日期词、时刻词、类型词、对象词在原始句子里用底色标出来，让判定过程可解释。 */
fun buildTrace(item: TaskItem): AnnotatedString {
    val base = item.rawSegment.ifBlank { item.raw }
    data class Token(val text: String, val bg: Color, val fg: Color)
    val tokens = mutableListOf<Token>()
    // v2.9.1：原文片段高亮底色固定为浅色，前景必须固定深色（不能跟着主题变白）；
    // 类型 / 对象用主题软底 + Ink，深浅色都保证对比度。
    val fixedDark = Color(0xFF14231D)
    item.datePhrase?.takeIf { it.isNotBlank() }?.let { tokens.add(Token(it, Color(0xFFE4F388), fixedDark)) }
    item.timePhrase?.takeIf { it.isNotBlank() && it != item.datePhrase }?.let { tokens.add(Token(it, Color(0xFFFFE1A6), fixedDark)) }
    item.typePhrase?.takeIf { it.isNotBlank() }?.let { tokens.add(Token(it, item.type.softColor(), Ink)) }
    item.objectName?.takeIf { it.isNotBlank() }?.let { tokens.add(Token(it, Color(0xFFCFEFE7), fixedDark)) }

    val used = BooleanArray(base.length)
    val accepted = mutableListOf<Triple<Int, Int, Token>>()
    for (tok in tokens) {
        val start = base.indexOf(tok.text)
        if (start < 0) continue
        val end = start + tok.text.length
        if ((start until end).any { used[it] }) continue
        for (i in start until end) used[i] = true
        accepted.add(Triple(start, end, tok))
    }
    return buildAnnotatedString {
        append(base)
        accepted.forEach { (start, end, tok) ->
            addStyle(SpanStyle(background = tok.bg, color = tok.fg, fontWeight = FontWeight.SemiBold), start, end)
        }
    }
}

@Composable
fun TraceText(item: TaskItem, modifier: Modifier = Modifier, maxLines: Int = 3) {
    Text(
        text = buildTrace(item),
        modifier = modifier,
        fontFamily = Sans,
        fontSize = 12.5.sp,
        lineHeight = 21.sp,
        color = InkSoft,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis
    )
}

@Composable
fun GradientProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    height: Dp = 6.dp,
    track: Color = PaperDeep,
    start: Color = Lime,
    end: Color = Coral
) {
    Canvas(modifier = modifier.height(height)) {
        val r = size.height / 2f
        drawRoundRect(color = track, cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r))
        val p = progress.coerceIn(0f, 1f)
        if (p > 0f) {
            drawRoundRect(
                brush = androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(start, end)),
                size = Size(size.width * p, size.height),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r)
            )
        }
    }
}

@Composable
fun ProgressRing(
    progress: Float,
    modifier: Modifier = Modifier,
    stroke: Dp = 7.dp,
    track: Color = Color.White.copy(alpha = 0.14f),
    brushColors: List<Color> = listOf(Lime, Color(0xFFFFE07A))
) {
    Canvas(modifier = modifier) {
        val sw = stroke.toPx()
        val inset = sw / 2f
        val arcSize = Size(size.width - sw, size.height - sw)
        drawArc(
            color = track,
            startAngle = -90f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = arcSize,
            style = Stroke(width = sw, cap = StrokeCap.Round)
        )
        val p = progress.coerceIn(0f, 1f)
        if (p > 0f) {
            drawArc(
                brush = androidx.compose.ui.graphics.Brush.sweepGradient(brushColors, center = Offset(size.width / 2f, size.height / 2f)),
                startAngle = -90f,
                sweepAngle = 360f * p,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = sw, cap = StrokeCap.Round)
            )
        }
    }
}

/** 签到礼花：从右上角签到按钮位置迸发，1.9 秒后自动消失，不拦截触摸。 */
@Composable
fun ConfettiBurst(trigger: Int, modifier: Modifier = Modifier) {
    if (trigger <= 0) return
    val progress = remember(trigger) { Animatable(0f) }
    LaunchedEffect(trigger) {
        progress.snapTo(0f)
        progress.animateTo(1f, animationSpec = tween(durationMillis = 1900, easing = LinearEasing))
    }
    val palette = listOf(Lime, Coral, Color(0xFFFFC857), Color.White, Violet, Color(0xFF35C4A4), Color(0xFFFF9EC4))
    val particles = remember(trigger) {
        val rnd = Random(trigger * 7919 + 42)
        List(120) {
            ConfettiParticle(
                angle = rnd.nextDouble(0.0, PI * 2.0),
                speed = rnd.nextDouble(0.32, 1.0).toFloat(),
                size = rnd.nextDouble(5.0, 12.0).toFloat(),
                color = palette[rnd.nextInt(palette.size)],
                rotation = rnd.nextDouble(0.0, 360.0).toFloat(),
                spin = rnd.nextDouble(-540.0, 540.0).toFloat(),
                shape = rnd.nextInt(3),
                wind = rnd.nextDouble(-0.25, 0.25).toFloat(),
                delay = rnd.nextDouble(0.0, 0.18).toFloat()
            )
        }
    }
    Canvas(modifier.fillMaxSize()) {
        val raw = progress.value
        if (raw >= 1f) return@Canvas
        val originX = size.width * 0.82f
        val originY = size.height * 0.33f
        val unit = size.width / 400f
        particles.forEach { p ->
            val t = ((raw - p.delay) / (1f - p.delay)).coerceIn(0f, 1f)
            if (t <= 0f) return@forEach
            val ease = 1f - (1f - t) * (1f - t)
            val dist = p.speed * 520f * unit * ease
            val x = originX + cos(p.angle).toFloat() * dist + p.wind * 220f * unit * t
            val y = originY + sin(p.angle).toFloat() * dist + 760f * unit * t * t
            val alpha = (1f - t).coerceIn(0f, 1f).let { if (it < 0.15f) it / 0.15f else 1f }
            val w = p.size * unit
            val h = p.size * unit * (if (p.shape == 0) 0.55f else 1f)
            val c = p.color.copy(alpha = alpha)
            rotate(degrees = p.rotation + p.spin * t, pivot = Offset(x, y)) {
                when (p.shape) {
                    0 -> drawRoundRect(
                        color = c,
                        topLeft = Offset(x - w / 2f, y - h / 2f),
                        size = Size(w, h * 1.6f),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.3f, w * 0.3f)
                    )
                    1 -> drawCircle(color = c, radius = w * 0.55f, center = Offset(x, y))
                    else -> drawLine(
                        color = c,
                        start = Offset(x - w, y),
                        end = Offset(x + w, y),
                        strokeWidth = w * 0.42f,
                        cap = StrokeCap.Round
                    )
                }
            }
        }
    }
}

private data class ConfettiParticle(
    val angle: Double,
    val speed: Float,
    val size: Float,
    val color: Color,
    val rotation: Float,
    val spin: Float,
    val shape: Int,
    val wind: Float,
    val delay: Float
)

@Composable
fun CheckBadge(text: String, modifier: Modifier = Modifier, background: Color = Lime, contentColor: Color = Ink) {
    Row(
        modifier = modifier.clip(RoundedCornerShape(50)).background(background).padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(Icons.Rounded.Check, null, tint = contentColor, modifier = Modifier.size(12.dp))
        Text(text, fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = contentColor)
    }
}
