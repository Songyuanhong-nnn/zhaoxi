package com.zhaoxi.app.ui.screens
import com.zhaoxi.app.ui.theme.StarUi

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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhaoxi.app.data.astro.AstroCatalog
import com.zhaoxi.app.rocket.RocketFlightLogic
import androidx.compose.ui.graphics.ColorFilter
import com.zhaoxi.app.rocket.StarshipTextureCatalog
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
import com.zhaoxi.app.ui.theme.TealStrong
import kotlin.math.cos
import kotlin.math.sin

/**
 * 登舱安检动画页（自动依次播放，不需用户手动打钩）：
 * 穿宇航服 → 戴宇航头盔 → 系五点式安全带 → 舱门旋转闭锁增压与物品收纳；底部用动态符号节点显示进度。
 * 自检页（飞行模式/WiFi/流量硬自检）保留不动。
 */
@Composable
internal fun StageSafetyView(
    seat: AstroCatalog.CabinSeat, doneKeys: Set<String>, onMarkDone: (String) -> Unit, onResetDone: () -> Unit,
    onBack: () -> Unit, onNext: () -> Unit
) {
    var playEpoch by remember { mutableIntStateOf(0) }
    var elapsedMs by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(playEpoch) {
        // 注意：androidx.compose.runtime.withFrameMillis 回调参数单位就是毫秒（不是纳秒）
        var lastMs = -1L
        var acc = 0f
        while (acc < RocketFlightLogic.safetyItems.size * RocketFlightLogic.SAFETY_STEP_MS) {
            val nowMs = androidx.compose.runtime.withFrameMillis { it }
            if (lastMs < 0L) lastMs = nowMs
            acc += (nowMs - lastMs).coerceIn(0L, 120L).toFloat()
            lastMs = nowMs
            elapsedMs = acc
        }
        elapsedMs = (RocketFlightLogic.safetyItems.size * RocketFlightLogic.SAFETY_STEP_MS).toFloat()
        // 确保最后一帧所有 key 都已标记完成
        RocketFlightLogic.safetyItems.forEach { (k, _) -> onMarkDone(k) }
    }

    val (stepIdx, localP) = RocketFlightLogic.safetyStepAt(elapsedMs.toLong())
    // 每完成一步，同步 key 到 doneKeys（由父组件 rememberSaveable CSV 持有，切换配置不丢）
    LaunchedEffect(stepIdx) {
        for (i in 0 until minOf(stepIdx, RocketFlightLogic.safetyItems.size)) {
            val k = RocketFlightLogic.safetyItems[i].first
            onMarkDone(k)
        }
    }
    val allOk = RocketFlightLogic.safetyReady(doneKeys)

    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(StarUi.Card).border(1.dp, StarUi.Line, RoundedCornerShape(24.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("🦺 登舱自动安检", fontFamily = Sans, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = StarUi.Ink)
                Text("宇航服 / 头盔 / 安全带 / 舱压快速自动安检，可点击快进", fontFamily = Sans, fontSize = 10.sp, color = StarUi.InkSoft)
            }
            Text(seat.code, fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = StarUi.TealStrong)
        }

        Box(Modifier.fillMaxWidth().height(265.dp).clip(RoundedCornerShape(18.dp))) {
            SafetyAnimCanvas(stepIndex = minOf(stepIdx, 4), localP = localP, modifier = Modifier.fillMaxWidth().height(265.dp))
        }

        // 四个符号节点（自绘图形符号 + 进度弧，纯图形符号节点）
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(StarUi.Surface).padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                val titles = listOf("宇航服", "头盔", "安全带", "舱压")
                titles.forEachIndexed { idx, label ->
                    val stateDone = idx < stepIdx || (RocketFlightLogic.safetyItems.getOrNull(idx)?.first in doneKeys)
                    val current = idx == stepIdx && !allOk
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        SafetyStepSymbolCanvas(stepIdx = idx, done = stateDone, activeProgress = if (current) localP else if (stateDone) 1f else 0f)
                        Text(label, fontFamily = Sans, fontSize = 10.5.sp, fontWeight = if (current || stateDone) FontWeight.Bold else FontWeight.Normal, color = if (stateDone) StarUi.TealStrong else if (current) StarUi.Ink else StarUi.InkFaint)
                    }
                }
            }
            Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(50)).background(StarUi.Subtle)) {
                val frac = (elapsedMs / (RocketFlightLogic.safetyItems.size * RocketFlightLogic.SAFETY_STEP_MS)).coerceIn(0f, 1f)
                Box(Modifier.fillMaxWidth(frac).height(5.dp).clip(RoundedCornerShape(50)).background(Teal))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    when {
                        allOk -> "全部 4 步安检动画完成 · 舱内增压与装备状态就绪"
                        stepIdx in 0..3 -> RocketFlightLogic.safetyItems[stepIdx].second
                        else -> "正在完成最后检查…"
                    },
                    fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = StarUi.Ink, modifier = Modifier.weight(1f)
                )
                if (allOk) {
                    Text(
                        "重播动画",
                        fontFamily = Sans, fontSize = 10.5.sp, color = StarUi.TealStrong,
                        modifier = Modifier.clip(RoundedCornerShape(50)).clickable {
                            onResetDone()
                            elapsedMs = 0f
                            playEpoch++
                        }.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(14.dp)).background(StarUi.Subtle).clickable(onClick = onBack), contentAlignment = Alignment.Center) {
                Text("← 退票回票页", fontFamily = Sans, fontSize = 11.5.sp, color = StarUi.InkSoft)
            }
            Box(Modifier.weight(2f).height(46.dp).clip(RoundedCornerShape(14.dp)).background(if (allOk) InkSolid else StarUi.TealSoft).clickable {
                if (allOk) onNext()
                else {
                    elapsedMs = (RocketFlightLogic.safetyItems.size * RocketFlightLogic.SAFETY_STEP_MS).toFloat()
                    RocketFlightLogic.safetyItems.forEach { (k, _) -> onMarkDone(k) }
                }
            }, contentAlignment = Alignment.Center) {
                Text(if (allOk) "安检完成 · 下一步 →" else "点一下立即完成（${doneKeys.size}/4）", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (allOk) Lime else StarUi.TealStrong)
            }
        }
    }
}

@Composable
private fun SafetyStepSymbolCanvas(stepIdx: Int, done: Boolean, activeProgress: Float) {
    val iconTex = rememberStarshipTexture(StarshipTextureCatalog.safety(stepIdx))
    Canvas(Modifier.size(36.dp)) {
        val c = center
        val r = size.minDimension * 0.42f
        val iconColor = when {
            done -> Color.White
            activeProgress > 0f -> StarUi.TealStrong
            else -> StarUi.InkFaint
        }
        if (done) {
            drawCircle(Teal, r, c)
        } else if (activeProgress > 0f) {
            drawCircle(StarUi.Subtle, r, c)
            drawArc(
                color = Teal, startAngle = activeProgress * 360f, sweepAngle = 300f, useCenter = false,
                topLeft = Offset(c.x - r, c.y - r), size = Size(r * 2, r * 2), style = Stroke(width = 3f)
            )
        } else {
            drawCircle(StarUi.Subtle, r, c)
            drawCircle(StarUi.Line, r, c, style = Stroke(width = 2f))
        }
        if (iconTex != null) {
            // 独立安检图标贴图，用 ColorFilter.tint 按完成/进行/未开始状态着色
            drawTextureCentered(iconTex, c.x, c.y, r * 1.24f, r * 1.24f, alpha = 1f, colorFilter = ColorFilter.tint(iconColor))
        } else {
            drawSafetyPictogram(stepIdx, c, r * 0.58f, iconColor)
        }
    }
}

private fun DrawScope.drawSafetyPictogram(idx: Int, c: Offset, s: Float, col: Color) {
    when (idx) {
        0 -> { // 宇航服轮廓
            drawRoundRect(col, topLeft = Offset(c.x - s * 0.65f, c.y - s * 0.55f), size = Size(s * 1.3f, s * 1.3f), cornerRadius = CornerRadius(s * 0.2f))
            drawLine(col, Offset(c.x - s * 0.65f, c.y - s * 0.35f), Offset(c.x - s * 1.0f, c.y + s * 0.35f), strokeWidth = 2.5f)
            drawLine(col, Offset(c.x + s * 0.65f, c.y - s * 0.35f), Offset(c.x + s * 1.0f, c.y + s * 0.35f), strokeWidth = 2.5f)
        }
        1 -> { // 头盔面窗
            drawCircle(col, s * 0.9f, c, style = Stroke(width = 2.5f))
            drawArc(color = col, startAngle = -50f, sweepAngle = 200f, useCenter = false, topLeft = Offset(c.x - s * 0.5f, c.y - s * 0.3f), size = Size(s, s * 0.8f))
        }
        2 -> { // 交叉安全带与中央锁扣
            drawLine(col, Offset(c.x - s * 0.8f, c.y - s * 0.8f), Offset(c.x + s * 0.8f, c.y + s * 0.8f), strokeWidth = 2.6f)
            drawLine(col, Offset(c.x + s * 0.8f, c.y - s * 0.8f), Offset(c.x - s * 0.8f, c.y + s * 0.8f), strokeWidth = 2.6f)
            drawRect(col, topLeft = Offset(c.x - s * 0.28f, c.y - s * 0.28f), size = Size(s * 0.56f, s * 0.56f))
        }
        else -> { // 压力表盘与指针
            drawArc(color = col, startAngle = 150f, sweepAngle = 240f, useCenter = false, topLeft = Offset(c.x - s * 0.85f, c.y - s * 0.85f), size = Size(s * 1.7f, s * 1.7f), style = Stroke(width = 2.6f))
            drawLine(col, Offset(c.x, c.y), Offset(c.x + s * 0.55f, c.y - s * 0.5f), strokeWidth = 2.4f)
        }
    }
}

private fun easeOutCubic(x: Float): Float {
    val u = x.coerceIn(0f, 1f)
    return 1f - (1f - u) * (1f - u) * (1f - u)
}

@Composable
private fun SafetyAnimCanvas(stepIndex: Int, localP: Float, modifier: Modifier = Modifier) {
    val density = LocalDensity.current.density
    Canvas(modifier) {
        val w = size.width; val h = size.height
        val cx = w * 0.5f
        val tSec = (stepIndex.coerceAtMost(3) + localP.coerceIn(0f, 1f)) * (RocketFlightLogic.SAFETY_STEP_MS / 1000f)

        // 背景舱室渐变与舱壁铆钉框
        drawRect(Brush.verticalGradient(listOf(Color(0xFF14233D), Color(0xFF1E3558)), 0f, h))
        // 后方星光舷窗
        drawCircle(Color(0xFF0A1326), w * 0.16f, Offset(cx, h * 0.32f))
        drawCircle(Color(0xFF334155), w * 0.16f, Offset(cx, h * 0.32f), style = Stroke(width = 6f))
        drawCircle(Color(0xFF60A5FA).copy(alpha = 0.6f), 2f * density * 0.5f, Offset(cx - w * 0.05f, h * 0.28f))
        drawCircle(Color(0xFFFDE047).copy(alpha = 0.7f), 1.8f * density * 0.5f, Offset(cx + w * 0.06f, h * 0.35f))

        // 座椅靠背
        val seatTop = h * 0.46f
        drawRoundRect(Color(0xFF273449), topLeft = Offset(cx - w * 0.18f, seatTop), size = Size(w * 0.36f, h * 0.44f), cornerRadius = CornerRadius(18f))
        drawRoundRect(Color(0xFF334155), topLeft = Offset(cx - w * 0.19f, h * 0.74f), size = Size(w * 0.38f, h * 0.08f), cornerRadius = CornerRadius(10f))

        // 宇航员基础身体（初始蓝色舱内服，穿宇航服后变白色装甲）
        val suitOn = if (stepIndex > 0) 1f else easeOutCubic(localP / 0.75f)
        val suitWhite = Color(0xFFF1F5F9)
        val flightBlue = Color(0xFF3B82F6)
        val baseBodyCol = Color(
            red = lerpC(flightBlue.red, suitWhite.red, suitOn),
            green = lerpC(flightBlue.green, suitWhite.green, suitOn),
            blue = lerpC(flightBlue.blue, suitWhite.blue, suitOn),
            alpha = 1f
        )

        // 生命维持背包（第一步从上方落入背后）
        if (stepIndex >= 0) {
            val packP = if (stepIndex > 0) 1f else easeOutCubic((localP - 0.35f) / 0.45f)
            if (packP > 0.01f) {
                val packY = lerpC(-h * 0.2f, h * 0.42f, packP)
                drawRoundRect(Color(0xFFCBD5E1), topLeft = Offset(cx - w * 0.17f, packY), size = Size(w * 0.34f, h * 0.28f), cornerRadius = CornerRadius(12f))
                drawRect(Color(0xFFFB923C), topLeft = Offset(cx - w * 0.17f, packY + h * 0.03f), size = Size(w * 0.34f, 5f))
            }
        }

        // 双腿
        for (s in listOf(-1f, 1f)) {
            drawRoundRect(baseBodyCol, topLeft = Offset(cx + (if (s < 0) -w * 0.105f else w * 0.03f), h * 0.65f), size = Size(w * 0.075f, h * 0.24f), cornerRadius = CornerRadius(12f))
            drawRoundRect(Color(0xFF475569), topLeft = Offset(cx + (if (s < 0) -w * 0.11f else w * 0.025f), h * 0.85f), size = Size(w * 0.085f, h * 0.045f), cornerRadius = CornerRadius(6f))
        }

        // 手臂（穿宇航服时左右装甲片从两侧滑入合拢）
        val armSlide = if (stepIndex > 0) 0f else (1f - easeOutCubic(localP / 0.7f)) * w * 0.28f
        for (s in listOf(-1f, 1f)) {
            val ax = cx + (if (s < 0) -w * 0.155f - armSlide else w * 0.12f + armSlide)
            drawRoundRect(baseBodyCol, topLeft = Offset(ax, h * 0.43f), size = Size(w * 0.038f, h * 0.21f), cornerRadius = CornerRadius(10f))
            drawCircle(Color(0xFFFB923C), w * 0.018f, Offset(ax + w * 0.019f, h * 0.64f))
        }

        // 躯干装甲外壳（两片从左右合拢）
        val torsoHalf = w * 0.13f
        for (s in listOf(-1f, 1f)) {
            val tx = cx + (if (s < 0) -torsoHalf - armSlide else 0f) + (if (s > 0) armSlide else 0f)
            drawRoundRect(baseBodyCol, topLeft = Offset(if (s < 0) tx else tx, h * 0.41f), size = Size(torsoHalf, h * 0.25f), cornerRadius = CornerRadius(10f))
        }
        // 橙色胸带装饰与生命维持面板
        if (suitOn > 0.3f) {
            drawRect(Color(0xFFFB923C).copy(alpha = suitOn), topLeft = Offset(cx - torsoHalf + 4f, h * 0.50f), size = Size(torsoHalf * 2 - 8f, 5f))
            drawRoundRect(Color(0xFF1E293B).copy(alpha = suitOn), topLeft = Offset(cx - w * 0.06f, h * 0.445f), size = Size(w * 0.12f, h * 0.048f), cornerRadius = CornerRadius(6f))
            for (k in 0 until 3) {
                drawCircle(Color(0xFF34D399).copy(alpha = suitOn), 3f, Offset(cx - w * 0.04f + k * w * 0.04f, h * 0.468f))
            }
        }

        // 头部（未戴头盔时可见脸）
        val headC = Offset(cx, h * 0.33f)
        val headR = w * 0.078f
        drawCircle(Color(0xFFFDE68A), headR * 0.78f, headC)
        drawCircle(Color(0xFF334155), 2.2f * density * 0.5f, Offset(headC.x - 6f, headC.y - 2f))
        drawCircle(Color(0xFF334155), 2.2f * density * 0.5f, Offset(headC.x + 6f, headC.y - 2f))

        // 第 2 步：宇航头盔从上方缓缓落下罩住头部 + 金色面窗高光扫过 + 颈部密封环点亮
        if (stepIndex >= 1) {
            val hp = if (stepIndex > 1) 1f else easeOutCubic(localP / 0.78f)
            val hy = lerpC(-headR * 4f, headC.y, hp)
            val hr = headR * (1.28f + (if (localP < 0.85f && stepIndex == 1) 0f else 0f))
            // 头盔玻璃球
            drawCircle(Color(0xFFF8FAFC).copy(alpha = 0.95f), hr, Offset(headC.x, hy))
            drawCircle(Color(0xFFBFDBFE).copy(alpha = 0.55f), hr * 0.88f, Offset(headC.x, hy))
            // 金色面窗椭圆
            val visorW = hr * 1.32f
            val visorH = hr * 0.92f
            val visorRect = Rect(Offset(headC.x - visorW / 2, hy - visorH * 0.45f), Size(visorW, visorH))
            drawRoundRect(Color(0xFFB45309), topLeft = Offset(visorRect.left, visorRect.top), size = visorRect.size, cornerRadius = CornerRadius(22f))
            drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFFFDE047), Color(0xFFF59E0B), Color(0xFFD97706))), topLeft = Offset(visorRect.left + 2f, visorRect.top + 2f), size = Size(visorRect.width - 4f, visorRect.height - 4f), cornerRadius = CornerRadius(20f))
            // 面窗扫光
            val sweep = (if (stepIndex == 1) localP else 0.85f)
            val sx = visorRect.left + visorW * (-0.3f + sweep * 1.4f)
            drawPath(Path().apply {
                moveTo(sx, visorRect.top + 3f); lineTo(sx + visorW * 0.18f, visorRect.top + 3f)
                lineTo(sx - visorW * 0.05f, visorRect.bottom - 3f); lineTo(sx - visorW * 0.23f, visorRect.bottom - 3f); close()
            }, Color(0x77FFFFFF))
            // 颈部密封环（锁定时发光）
            drawOval(Color(0xFF475569), topLeft = Offset(headC.x - headR * 1.12f, hy + hr * 0.78f), size = Size(headR * 2.24f, 10f))
            if (hp > 0.9f) {
                drawOval(if (stepIndex > 1) Teal else Color(0xFF34D399), topLeft = Offset(headC.x - headR * 1.12f, hy + hr * 0.78f), size = Size(headR * 2.24f, 10f), style = Stroke(width = 2.5f))
            }
        }

        // 第 3 步：五点式安全带（两肩带 + 两腰带 + 下裆带向中央锁扣收拢，扣合瞬间星芒扩散）
        if (stepIndex >= 2) {
            val bp = if (stepIndex > 2) 1f else easeOutCubic(localP / 0.68f)
            val buckleC = Offset(cx, h * 0.565f)
            val anchorPts = listOf(
                Offset(cx - w * 0.10f, h * 0.41f),
                Offset(cx + w * 0.10f, h * 0.41f),
                Offset(cx - w * 0.14f, h * 0.61f),
                Offset(cx + w * 0.14f, h * 0.61f),
                Offset(cx, h * 0.73f)
            )
            for (a in anchorPts) {
                val endPt = Offset(lerpC(a.x, buckleC.x, bp), lerpC(a.y, buckleC.y, bp))
                drawLine(Color(0xFFF97316), endPt, a, strokeWidth = 6.5f * density * 0.5f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                // 织带内侧深色缝线
                drawLine(Color(0xFF7C2D12), endPt, a, strokeWidth = 1.2f)
            }
            // 中央金属锁扣（随 bp 旋转闭合到正位）
            withTransform({
                rotate(degrees = (1f - bp) * 90f, pivot = buckleC)
            }) {
                drawRoundRect(Color(0xFFCBD5E1), topLeft = Offset(buckleC.x - 11f, buckleC.y - 11f), size = Size(22f, 22f), cornerRadius = CornerRadius(5f))
                drawRoundRect(Color(0xFF475569), topLeft = Offset(buckleC.x - 6f, buckleC.y - 6f), size = Size(12f, 12f), cornerRadius = CornerRadius(3f))
            }
            // 咔哒扣合星芒（bp 0.66–1.0）
            if (stepIndex == 2 && localP in 0.64f..1f) {
                val su = ((localP - 0.64f) / 0.36f).coerceIn(0f, 1f)
                val flashA = (1f - su)
                drawCircle(Color(0xFFFDE047).copy(alpha = flashA * 0.9f), 14f + su * 34f, buckleC, style = Stroke(width = (1f - su) * 4f + 1f))
                for (k in 0 until 10) {
                    val ang = k * (kotlin.math.PI.toFloat() * 2f / 10f)
                    val r0 = 14f + su * 28f
                    val r1 = r0 + 14f * (1f - su)
                    drawLine(Color(0xFFFFD54F).copy(alpha = flashA), Offset((buckleC.x + cos(ang) * r0).toFloat(), (buckleC.y + sin(ang) * r0).toFloat()), Offset((buckleC.x + cos(ang) * r1).toFloat(), (buckleC.y + sin(ang) * r1).toFloat()), strokeWidth = 2.5f)
                }
            }
        }

        // 第 4 步：舱门旋转手轮闭锁 + 压力表指针入绿区 + 随身小物收入网袋
        if (stepIndex >= 3) {
            val pp = if (stepIndex > 3) 1f else localP.coerceIn(0f, 1f)
            // 左上压力表
            val gaugeC = Offset(w * 0.16f, h * 0.16f)
            val gr = w * 0.075f
            drawCircle(Color(0xFFF8FAFC), gr, gaugeC)
            drawArc(color = Color(0xFFEF4444), startAngle = 150f, sweepAngle = 60f, useCenter = false, topLeft = Offset(gaugeC.x - gr * 0.8f, gaugeC.y - gr * 0.8f), size = Size(gr * 1.6f, gr * 1.6f), style = Stroke(width = 4f))
            drawArc(color = Color(0xFF10B981), startAngle = 210f, sweepAngle = 180f, useCenter = false, topLeft = Offset(gaugeC.x - gr * 0.8f, gaugeC.y - gr * 0.8f), size = Size(gr * 1.6f, gr * 1.6f), style = Stroke(width = 4f))
            val needleA = Math.toRadians((210 + easeOutCubic(pp) * 170).toDouble())
            drawLine(Color(0xFF0F172A), gaugeC, Offset((gaugeC.x + cos(needleA) * gr * 0.65f).toFloat(), (gaugeC.y + sin(needleA) * gr * 0.65f).toFloat()), strokeWidth = 3f)
            drawCircle(Color(0xFF0F172A), 3.5f, gaugeC)
            drawMiniText(if (pp > 0.75f) "101 kPa 正常" else "增压中…", gaugeC.x, gaugeC.y + gr + 14f, 8.5f, density, if (pp > 0.75f) 0xFF6EE7B7.toInt() else 0xFFE2E8F0.toInt())

            // 右上圆形舱门 + 旋转手轮
            val hatchC = Offset(w * 0.83f, h * 0.20f)
            drawCircle(Color(0xFF64748B), gr * 1.15f, hatchC)
            drawCircle(Color(0xFF334155), gr * 0.85f, hatchC)
            withTransform({ rotate(degrees = easeOutCubic(pp) * 540f, pivot = hatchC) }) {
                for (a in listOf(0f, 120f, 240f)) {
                    val rad = Math.toRadians(a.toDouble())
                    drawLine(Color(0xFFE2E8F0), hatchC, Offset((hatchC.x + cos(rad) * gr * 0.72f).toFloat(), (hatchC.y + sin(rad) * gr * 0.72f).toFloat()), strokeWidth = 3.5f)
                }
                drawCircle(Color(0xFFCBD5E1), gr * 0.22f, hatchC)
            }
            drawMiniText(if (pp > 0.75f) "舱门闭锁" else "舱门旋紧中", hatchC.x, hatchC.y + gr * 1.15f + 12f, 8f, density, 0xFFE2E8F0.toInt())

            // 右侧舱壁网袋收纳：小书本与水杯飞入网袋，网袋拉线收拢
            val pocketL = w * 0.78f; val pocketT = h * 0.54f; val pocketW = w * 0.15f; val pocketH = h * 0.16f
            val bookP = easeOutCubic((pp - 0.1f) / 0.5f)
            val bookX = lerpC(pocketL - w * 0.16f, pocketL + pocketW * 0.2f, bookP)
            val bookY = lerpC(h * 0.40f, pocketT + pocketH * 0.25f, bookP)
            drawRoundRect(Color(0xFFFBBF24), topLeft = Offset(bookX, bookY), size = Size(w * 0.065f, pocketH * 0.65f), cornerRadius = CornerRadius(3f))
            val cupX = lerpC(pocketL - w * 0.06f, pocketL + pocketW * 0.55f, bookP)
            val cupY = lerpC(h * 0.45f, pocketT + pocketH * 0.15f, bookP)
            drawRoundRect(Color(0xFF38BDF8), topLeft = Offset(cupX, cupY), size = Size(w * 0.038f, pocketH * 0.55f), cornerRadius = CornerRadius(4f))
            drawRoundRect(Color(0xAA64748B), topLeft = Offset(pocketL, pocketT), size = Size(pocketW, pocketH), cornerRadius = CornerRadius(8f), style = Stroke(width = 1.8f))
            for (k in 1..4) drawLine(Color(0x77E2E8F0), Offset(pocketL + pocketW * k / 5f, pocketT), Offset(pocketL + pocketW * k / 5f, pocketT + pocketH), strokeWidth = 1f)
            // 拉绳收口线
            drawLine(Color(0xFF34D399), Offset(pocketL, pocketT + pocketH * (1f - bookP)), Offset(pocketL + pocketW, pocketT + pocketH * (1f - bookP)), strokeWidth = 2.5f)
        }

        // 底部阶段标题条
        drawRect(Color(0xCC0B1324), topLeft = Offset(10.dp.toPx(), h - 34.dp.toPx()), size = Size(w - 20.dp.toPx(), 28.dp.toPx()))
        val label = when {
            stepIndex >= 4 -> "✦ 全部 4 项登舱安检完成 · 装备与舱压全部就绪"
            stepIndex == 0 -> "第 1/4 步 · 正在穿戴舱内宇航服与生命维持背包"
            stepIndex == 1 -> "第 2/4 步 · 宇航头盔落下密封 · 面窗反光检查"
            stepIndex == 2 -> "第 3/4 步 · 五点式安全带收拢扣合锁止"
            else -> "第 4/4 步 · 舱门手轮闭锁 · 增压供氧与物品收纳"
        }
        drawMiniText(label, w / 2, h - 15.dp.toPx(), 10.5f, density, 0xFFE2E8F0.toInt(), bold = true)
    }
}

private fun DrawScope.drawMiniText(s: String, x: Float, y: Float, sp: Float, density: Float, col: Int, bold: Boolean = false) {
    val p = android.graphics.Paint().apply {
        isAntiAlias = true; textSize = sp * density; color = col; textAlign = android.graphics.Paint.Align.CENTER
        if (bold) typeface = android.graphics.Typeface.DEFAULT_BOLD
    }
    drawContext.canvas.nativeCanvas.drawText(s, x, y, p)
}

private fun lerpC(a: Float, b: Float, t: Float): Float = a + (b - a) * t.coerceIn(0f, 1f)