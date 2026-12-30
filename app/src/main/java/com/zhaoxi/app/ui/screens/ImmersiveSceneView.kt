package com.zhaoxi.app.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhaoxi.app.town.ImmersiveSceneSpec.Kind
import com.zhaoxi.app.ui.components.PressBox
import com.zhaoxi.app.ui.components.Text
import com.zhaoxi.app.ui.theme.CardWhite
import com.zhaoxi.app.ui.theme.Ink
import com.zhaoxi.app.ui.theme.InkSoft
import com.zhaoxi.app.ui.theme.Lime
import com.zhaoxi.app.ui.theme.Line
import com.zhaoxi.app.ui.theme.Sans
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 小镇 × 真实任务「实景沉浸动画」播放器：
 * - 所有帧绘制都在同一个 Canvas DrawScope 内读取 Animatable 数值完成，只重绘不重组（保帧率）；
 * - 涵盖高铁车厢、飞机舷窗、大巴公路、影院观众席、舞台演出、会议室、医院候诊、餐桌美食、自习室 9 类场景；
 * - 播放时长与奖励在 [ImmersiveSceneSpec.Kind] 固定，结束回调保证只触发一次。
 */
@Composable
fun ImmersiveSceneCard(
    kind: Kind,
    taskTitle: String,
    timeText: String?,
    allowTransportSwitch: Boolean = false,
    onSwitchTransport: ((Kind) -> Unit)? = null,
    onFinished: () -> Unit,
    onClose: () -> Unit
) {
    val anim = remember(kind, taskTitle) { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val finishedOnce = remember(kind, taskTitle) { booleanArrayOf(false) }

    fun finishOnce() {
        if (!finishedOnce[0]) {
            finishedOnce[0] = true
            onFinished()
        }
    }

    LaunchedEffect(kind, taskTitle) {
        finishedOnce[0] = false
        anim.snapTo(0f)
        anim.animateTo(1f, tween(durationMillis = kind.durationMs.toInt(), easing = LinearEasing))
        finishOnce()
    }

    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Color(0xFF0F211D))
            .border(1.dp, Color(0xFF2F6B5E), RoundedCornerShape(26.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("${kind.badge} ${kind.sceneTitle}", fontFamily = Sans, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFFDDF26B))
                Text(
                    (if (taskTitle.isNotBlank()) taskTitle else "自由体验") + (timeText?.let { " · $it" } ?: ""),
                    fontFamily = Sans, fontSize = 11.sp, color = Color(0xFFB8D6CC), maxLines = 1
                )
            }
            PressBox(
                onClick = {
                    scope.launch { anim.stop() }
                    finishOnce()
                },
                modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0xFF234A40)).padding(horizontal = 12.dp, vertical = 7.dp)
            ) {
                Text("直接完成", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFFDDF26B))
            }
        }

        // 场景画布 + 内部绘制进度条（读取 anim.value 仅在 Canvas draw 阶段触发重绘）
        Box(Modifier.fillMaxWidth().height(236.dp).clip(RoundedCornerShape(20.dp))) {
            Canvas(Modifier.fillMaxWidth().height(236.dp)) {
                val p = anim.value
                val tSec = p * (kind.durationMs / 1000f)
                drawImmersiveSceneFrame(kind, p, tSec)
                // 底部进度细条
                drawRect(Color(0x33000000), topLeft = Offset(0f, size.height - 5.dp.toPx()), size = Size(size.width, 5.dp.toPx()))
                drawRect(Color(0xFFDDF26B), topLeft = Offset(0f, size.height - 5.dp.toPx()), size = Size(size.width * p, 5.dp.toPx()))
            }
        }

        if (allowTransportSwitch && onSwitchTransport != null) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(Kind.TRAIN to "🚄 坐高铁", Kind.FLIGHT to "✈️ 坐飞机", Kind.COACH to "🚌 乘大巴").forEach { (k, label) ->
                    val on = k == kind
                    PressBox(
                        onClick = {
                            if (on) return@PressBox
                            onSwitchTransport(k)
                        },
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                            .background(if (on) Color(0xFFDDF26B) else Color(0xFF1D3B33)).padding(vertical = 9.dp)
                    ) {
                        Text(label, fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (on) Color(0xFF10231D) else Color(0xFFD4ECE5))
                    }
                }
            }
            Text("默认按行程里的车次/航班自动识别，也可以按你的实际交通方式切换。", fontFamily = Sans, fontSize = 10.5.sp, color = Color(0xFF8FB3A8))
        }

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("正在播放实景旅程动画，看完自动回小镇并结算首次纪念奖励。", fontFamily = Sans, fontSize = 10.5.sp, color = Color(0xFF9EC4B8), modifier = Modifier.weight(1f))
            PressBox(onClick = onClose, modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(Color(0xFF234A40)).padding(horizontal = 10.dp, vertical = 6.dp)) {
                Text("返回", fontFamily = Sans, fontSize = 11.sp, color = Color(0xFFD4ECE5))
            }
        }
    }
}

/** 纯 DrawScope 场景绘制：根据 kind、进度 p(0..1) 与时间 tSec 渲染。 */
internal fun DrawScope.drawImmersiveSceneFrame(kind: Kind, p: Float, tSec: Float) {
    val w = size.width
    val h = size.height
    when (kind) {
        Kind.TRAIN -> drawTrainCabin(p, tSec)
        Kind.FLIGHT -> drawFlightWindow(p, tSec)
        Kind.COACH -> drawCoachRoad(p, tSec)
        Kind.CINEMA -> drawCinemaHall(p, tSec)
        Kind.STAGE -> drawConcertStage(p, tSec)
        Kind.MEETING -> drawMeetingRoom(p, tSec)
        Kind.MEDICAL -> drawHospitalLobby(p, tSec)
        Kind.MEAL -> drawMealTable(p, tSec)
        Kind.STUDY -> drawStudyRoom(p, tSec)
    }
}

private fun DrawScope.rr(color: Color, x: Float, y: Float, w: Float, h: Float, r: Float) {
    drawRoundRect(color, Offset(x, y), Size(w, h), androidx.compose.ui.geometry.CornerRadius(r, r))
}

private fun DrawScope.drawSeatBack(cx: Float, topY: Float, w: Float, h: Float, main: Color, head: Color) {
    rr(head, cx - w * 0.32f, topY - h * 0.08f, w * 0.64f, h * 0.26f, 8.dp.toPx())
    rr(main, cx - w * 0.5f, topY, w, h, 14.dp.toPx())
    drawRoundRect(Color(0x33FFFFFF), Offset(cx - w * 0.42f, topY + h * 0.1f), Size(w * 0.84f, h * 0.18f), androidx.compose.ui.geometry.CornerRadius(6.dp.toPx(), 6.dp.toPx()), style = Stroke(1.5.dp.toPx()))
}

private fun DrawScope.drawPassengerHead(cx: Float, cy: Float, r: Float, hair: Color = Color(0xFF3A2A22)) {
    drawCircle(hair, r, Offset(cx, cy))
    drawCircle(Color(0xFFF5CDA6), r * 0.82f, Offset(cx, cy + r * 0.18f))
    drawArc(hair, 180f, 180f, true, Offset(cx - r * 0.86f, cy - r * 0.86f + r * 0.18f), Size(r * 1.72f, r * 1.72f))
}

// ------------------------------------------------ 1. 高铁车厢
private fun DrawScope.drawTrainCabin(p: Float, tSec: Float) {
    val w = size.width; val h = size.height
    drawRect(Brush.verticalGradient(listOf(Color(0xFFEEF2F5), Color(0xFFD5DEE6), Color(0xFFBAC8D4))))
    // 顶灯带与行李架
    rr(Color(0xFFFFFDF5), 0f, h * 0.04f, w, h * 0.035f, 6f)
    rr(Color(0xFFB8C5D1), 0f, h * 0.13f, w, h * 0.022f, 4f)
    // 行李架上的包
    for (k in 0..5) {
        val bx = w * 0.05f + k * w * 0.17f
        rr(listOf(Color(0xFF3D6E63), Color(0xFF8C5A3C), Color(0xFF425C8C))[k % 3], bx, h * 0.075f, w * 0.1f, h * 0.055f, 6f)
    }
    // 车窗区域（右侧大车窗）
    val wx = w * 0.30f; val wy = h * 0.19f; val ww = w * 0.62f; val wh = h * 0.50f
    rr(Color(0xFF6E8191), wx - 8.dp.toPx(), wy - 8.dp.toPx(), ww + 16.dp.toPx(), wh + 16.dp.toPx(), 22.dp.toPx())
    // 窗内裁剪
    val nc = drawContext.canvas.nativeCanvas
    nc.save()
    nc.clipRect(wx, wy, wx + ww, wy + wh)
    drawRect(Brush.verticalGradient(listOf(Color(0xFF8ED0F7), Color(0xFFD6F0FF))), Offset(wx, wy), Size(ww, wh))
    // 远山（慢速视差）
    for (i in 0..7) {
        val mx = wx - (p * ww * 3.2f + i * ww * 0.34f) % (ww * 1.4f) + ww * 0.1f
        val mh = wh * (0.25f + (i % 3) * 0.07f)
        val path = Path().apply {
            moveTo(mx - ww * 0.2f, wy + wh * 0.78f)
            lineTo(mx, wy + wh * 0.78f - mh)
            lineTo(mx + ww * 0.2f, wy + wh * 0.78f)
            close()
        }
        drawPath(path, Color(0xFF7BAE9C))
    }
    // 近处田野绿带
    drawRect(Color(0xFF8CCB6E), Offset(wx, wy + wh * 0.74f), Size(ww, wh * 0.26f))
    // 飞驰的树与电线杆（高速视差）
    for (i in 0..14) {
        val tx = wx + ww - ((p * ww * 26f + i * 72.dp.toPx()) % (ww + 120.dp.toPx()))
        val isPole = i % 3 == 0
        if (isPole) {
            drawRect(Color(0xFF6E7B83), Offset(tx, wy + wh * 0.36f), Size(3.dp.toPx(), wh * 0.48f))
            drawRect(Color(0xFF6E7B83), Offset(tx - 12.dp.toPx(), wy + wh * 0.38f), Size(27.dp.toPx(), 2.5.dp.toPx()))
        } else {
            drawCircle(Color(0xFF4D9A58), 11.dp.toPx(), Offset(tx, wy + wh * 0.70f))
            drawCircle(Color(0xFF66B56E), 8.dp.toPx(), Offset(tx + 8.dp.toPx(), wy + wh * 0.67f))
        }
    }
    // 远处隧道间歇掠过光带
    nc.restore()
    // 接触网电线斜线动感
    drawLine(Color(0x668090A0), Offset(wx, wy + wh * 0.36f), Offset(wx + ww, wy + wh * 0.38f), 1.5.dp.toPx())

    // 车厢壁下方与座椅
    drawRect(Color(0xFFC9D5DF), Offset(0f, wy + wh), Size(w, h - (wy + wh)))
    drawSeatBack(w * 0.16f, h * 0.48f, w * 0.24f, h * 0.44f, Color(0xFF3E6B89), Color(0xFF2E536B))
    drawSeatBack(w * 0.84f, h * 0.50f, w * 0.24f, h * 0.44f, Color(0xFF3E6B89), Color(0xFF2E536B))
    // 小桌板 + 保温杯 + 书
    rr(Color(0xFFE9D8BE), w * 0.52f, h * 0.71f, w * 0.22f, h * 0.03f, 4f)
    rr(Color(0xFFF5F0E8), w * 0.55f, h * 0.645f, w * 0.04f, h * 0.065f, 4f)
    // 书本
    rr(Color(0xFFFFF8E8), w * 0.60f, h * 0.68f, w * 0.10f, h * 0.03f, 2f)
    // 主角靠窗坐姿（头与肩膀）
    drawCircle(Color(0xFF4E8B7E), w * 0.085f, Offset(w * 0.43f, h * 0.84f))
    drawPassengerHead(w * 0.43f, h * 0.62f, 18.dp.toPx())
    // 顶部 LED 滚动电子屏
    rr(Color(0xFF1C262B), w * 0.32f, h * 0.10f, w * 0.34f, h * 0.055f, 4f)
    val msg = "欢迎乘坐朝夕号 · 旅途愉快 · "
    val shift = ((tSec * 3.2f) % msg.length).toInt()
    val shown = (msg + msg).substring(shift, shift + 12)
    drawContext.canvas.nativeCanvas.let { c ->
        val paint = android.graphics.Paint().apply { color = 0xFFFFB020.toInt(); textSize = 9.5.dp.toPx(); isAntiAlias = true }
        c.drawText(shown, w * 0.335f, h * 0.138f, paint)
    }
}

// ------------------------------------------------ 2. 飞机舷窗
private fun DrawScope.drawFlightWindow(p: Float, tSec: Float) {
    val w = size.width; val h = size.height
    // 机舱内壁米白弧面
    drawRect(Brush.verticalGradient(listOf(Color(0xFFF3F0EA), Color(0xFFDCD7CE), Color(0xFFBFB9AE))))
    // 舷窗外框
    val ox = w * 0.58f; val oy = h * 0.43f; val ow = w * 0.42f; val oh = h * 0.66f
    drawOval(Color(0xFFA9A398), Offset(ox - ow / 2 - 12.dp.toPx(), oy - oh / 2 - 12.dp.toPx()), Size(ow + 24.dp.toPx(), oh + 24.dp.toPx()))
    drawOval(Color(0xFFEDE9E2), Offset(ox - ow / 2 - 5.dp.toPx(), oy - oh / 2 - 5.dp.toPx()), Size(ow + 10.dp.toPx(), oh + 10.dp.toPx()))
    // 天空与云海（裁剪到椭圆内）
    val nc = drawContext.canvas.nativeCanvas
    nc.save()
    val clipPath = android.graphics.Path().apply { addOval(ox - ow / 2, oy - oh / 2, ox + ow / 2, oy + oh / 2, android.graphics.Path.Direction.CW) }
    nc.clipPath(clipPath)
    drawRect(
        Brush.verticalGradient(listOf(Color(0xFF2B5BA8), Color(0xFF6FA8E8), Color(0xFFF6C99E).lerp(Color(0xFFFFB37A), p))),
        Offset(ox - ow, oy - oh), Size(ow * 2, oh * 2)
    )
    // 机翼（从下方伸向远方，翼尖小翼）
    val wingTipY = oy + oh * 0.16f + sin(tSec * 1.8f) * 1.5.dp.toPx()
    val wing = Path().apply {
        moveTo(ox - ow * 0.6f, oy + oh * 0.55f)
        lineTo(ox + ow * 0.28f, wingTipY)
        lineTo(ox + ow * 0.34f, wingTipY - 10.dp.toPx())
        lineTo(ox + ow * 0.39f, oy + oh * 0.46f)
        close()
    }
    drawPath(wing, Color(0xFFD9DFE8))
    drawLine(Color(0x99FFFFFF), Offset(ox - ow * 0.5f, oy + oh * 0.53f), Offset(ox + ow * 0.28f, wingTipY), 2.dp.toPx())
    // 云海（多层椭圆云朵向后漂移）
    for (i in 0..15) {
        val layer = i % 2
        val cx = ox + ow - ((p * ow * (if (layer == 0) 2.2f else 3.4f) + i * ow * 0.37f) % (ow * 2.2f)) + ow * 0.1f
        val cy = oy + oh * (0.42f + (i % 5) * 0.09f) + sin(i * 2.1f) * 8.dp.toPx()
        val rad = (16.dp.toPx()) * (1f + layer * 0.55f) * (1f + (i % 3) * 0.2f)
        drawCircle(Color(0xEEFFFFFF).copy(alpha = if (layer == 0) 0.55f else 0.86f), rad, Offset(cx, cy))
        drawCircle(Color(0xEEFFFFFF).copy(alpha = if (layer == 0) 0.5f else 0.82f), rad * 0.75f, Offset(cx + rad * 0.8f, cy + rad * 0.2f))
    }
    nc.restore()
    // 窗户玻璃高光弧
    drawArc(Color(0x33FFFFFF), 120f, 70f, false, Offset(ox - ow / 2 + 8.dp.toPx(), oy - oh / 2 + 8.dp.toPx()), Size(ow - 16.dp.toPx(), oh - 16.dp.toPx()), style = Stroke(3.dp.toPx()))

    // 阅读灯与安全带指示灯
    rr(Color(0xFF3A4048), w * 0.20f, h * 0.07f, w * 0.20f, h * 0.055f, 5f)
    drawCircle(Color(0xFFFFD86B), 4.dp.toPx(), Offset(w * 0.24f, h * 0.097f))
    drawCircle(Color(0xFFFF6B4A), 3.dp.toPx(), Offset(w * 0.29f, h * 0.097f))
    // 座椅与乘客（左侧）
    drawSeatBack(w * 0.22f, h * 0.40f, w * 0.34f, h * 0.54f, Color(0xFF2E3E6E), Color(0xFF233152))
    drawCircle(Color(0xFF4B6FA8), w * 0.12f, Offset(w * 0.25f, h * 0.86f))
    drawPassengerHead(w * 0.25f, h * 0.55f, 20.dp.toPx(), hair = Color(0xFF2C2220))
    // 小桌板放水杯
    rr(Color(0xFFE9E3D8), w * 0.40f, h * 0.75f, w * 0.10f, h * 0.026f, 3f)
    rr(Color(0xFFFFFFFF), w * 0.42f, h * 0.695f, w * 0.026f, h * 0.055f, 3f)
}

private fun Color.lerp(other: Color, f: Float): Color {
    val t = f.coerceIn(0f, 1f)
    return Color(red = red + (other.red - red) * t, green = green + (other.green - green) * t, blue = blue + (other.blue - blue) * t, alpha = alpha + (other.alpha - alpha) * t)
}

// ------------------------------------------------ 3. 大巴公路
private fun DrawScope.drawCoachRoad(p: Float, tSec: Float) {
    val w = size.width; val h = size.height
    drawRect(Brush.verticalGradient(listOf(Color(0xFF9AD2F5), Color(0xFFE8F6FF))))
    val horizonY = h * 0.46f
    // 远山起伏
    val hill = Path().apply {
        moveTo(0f, horizonY)
        for (i in 0..12) lineTo(w * i / 12f, horizonY - (sin(i * 1.4f) * 0.5f + 0.5f) * h * 0.16f)
        lineTo(w, horizonY); lineTo(0f, horizonY); close()
    }
    drawPath(hill, Color(0xFF6FA47E))
    drawRect(Color(0xFF86BD76), Offset(0f, horizonY), Size(w, h - horizonY))
    // 透视公路
    val curveShift = sin(p * PI.toFloat() * 4f) * w * 0.12f
    val road = Path().apply {
        moveTo(w * 0.48f + curveShift * 0.2f, horizonY)
        lineTo(w * 0.53f + curveShift * 0.2f, horizonY)
        lineTo(w * 0.95f + curveShift, h)
        lineTo(w * 0.05f + curveShift, h)
        close()
    }
    drawPath(road, Color(0xFF4B525A))
    // 道路中线流动虚线
    for (i in 0..9) {
        val u = ((p * 30f + i / 9f) % 1f)
        val y0 = horizonY + u * u * (h - horizonY)
        val halfW = (w * 0.005f) + u * w * 0.012f
        val cx = w * 0.505f + curveShift * u
        drawRect(Color(0xFFFFE47A), Offset(cx - halfW, y0), Size(halfW * 2f, (u * 18.dp.toPx()).coerceAtLeast(2f)))
    }
    // 路旁绿树飞逝
    for (i in 0..12) {
        val u = ((p * 18f + i / 12f) % 1f)
        val y0 = horizonY + u * u * (h - horizonY)
        val spread = w * (0.04f + u * 0.55f)
        drawCircle(Color(0xFF3F8C52), (3 + u * 22).dp.toPx(), Offset(w * 0.5f + curveShift * u - spread - w * 0.06f, y0))
        drawCircle(Color(0xFF3F8C52), (3 + u * 22).dp.toPx(), Offset(w * 0.5f + curveShift * u + spread + w * 0.06f, y0))
    }
    // 大巴前挡风玻璃边框、仪表台与后视镜
    drawRect(Color(0xFF263238), Offset(0f, 0f), Size(w, h * 0.045f))
    drawRect(Color(0xFF263238), Offset(0f, 0f), Size(w * 0.035f, h))
    drawRect(Color(0xFF263238), Offset(w * 0.965f, 0f), Size(w * 0.035f, h))
    drawRect(Brush.verticalGradient(listOf(Color(0xFF37474F), Color(0xFF1C262B))), Offset(0f, h * 0.87f), Size(w, h * 0.13f))
    rr(Color(0xFF263238), w * 0.44f, h * 0.05f, w * 0.12f, h * 0.07f, 5f)
    drawCircle(Color(0xFF80DEEA), 6.dp.toPx(), Offset(w * 0.5f, h * 0.085f))
}

// ------------------------------------------------ 4. 影院观众席
private fun DrawScope.drawCinemaHall(p: Float, tSec: Float) {
    val w = size.width; val h = size.height
    drawRect(Brush.verticalGradient(listOf(Color(0xFF120D1E), Color(0xFF221632), Color(0xFF161020))))
    // 放映窗口光束
    val beam = Path().apply {
        moveTo(w * 0.49f, h * 0.02f); lineTo(w * 0.51f, h * 0.02f)
        lineTo(w * 0.88f, h * 0.62f); lineTo(w * 0.12f, h * 0.62f); close()
    }
    drawPath(beam, Brush.verticalGradient(listOf(Color(0x44FFF4D6), Color(0x11FFF4D6))))
    // 侧墙红色幕布
    drawRect(Color(0xFF5C1830), Offset(0f, h * 0.06f), Size(w * 0.07f, h * 0.65f))
    drawRect(Color(0xFF5C1830), Offset(w * 0.93f, h * 0.06f), Size(w * 0.07f, h * 0.65f))
    // 大银幕与动态镜头
    val sx = w * 0.11f; val sy = h * 0.10f; val sw = w * 0.78f; val sh = h * 0.54f
    rr(Color(0xFF2D2438), sx - 8.dp.toPx(), sy - 8.dp.toPx(), sw + 16.dp.toPx(), sh + 16.dp.toPx(), 6f)
    drawRect(Color(0xFFFFF6E5), Offset(sx, sy), Size(sw, sh))
    // 三幕分镜交叉：0~0.33 海上日出，0.33~0.66 星夜山城，0.66~1 樱花列车
    if (p < 0.36f || (p in 0.33f..0.39f)) {
        val fade = if (p in 0.33f..0.36f) (p - 0.33f) / 0.03f else if (p in 0.36f..0.39f) 1f - (p - 0.36f) / 0.03f else 1f
        drawRect(Brush.verticalGradient(listOf(Color(0xFFFFB27A), Color(0xFFFFE3A8))), Offset(sx, sy), Size(sw, sh * 0.62f))
        drawCircle(Color(0xFFFFF3C4).copy(alpha = fade), sh * 0.12f, Offset(sx + sw * 0.5f, sy + sh * 0.56f))
        drawRect(Color(0xFF2E7D9B).copy(alpha = fade), Offset(sx, sy + sh * 0.62f), Size(sw, sh * 0.38f))
        for (k in 0..6) {
            drawLine(Color(0x55FFFFFF), Offset(sx + sw * (0.2f + k * 0.1f), sy + sh * (0.68f + k * 0.04f)), Offset(sx + sw * (0.3f + k * 0.1f), sy + sh * (0.68f + k * 0.04f)), 2f)
        }
        // 帆船
        val shipX = sx + sw * (0.25f + p * 0.9f)
        drawContext.canvas.nativeCanvas.let { nc ->
            val paint = android.graphics.Paint().apply { color = 0xFF3B2B26.toInt(); isAntiAlias = true }
            val path = android.graphics.Path().apply {
                moveTo(shipX, sy + sh * 0.60f); lineTo(shipX, sy + sh * 0.36f); lineTo(shipX + sw * 0.09f, sy + sh * 0.58f); close()
            }
            nc.drawPath(path, paint)
        }
    }
    if (p in 0.34f..0.70f) {
        drawRect(Brush.verticalGradient(listOf(Color(0xFF182448), Color(0xFF3B4C7A))), Offset(sx, sy), Size(sw, sh))
        drawCircle(Color(0xFFFFF3C4), sh * 0.08f, Offset(sx + sw * 0.8f, sy + sh * 0.2f))
        for (b in 0..8) {
            val bw = sw / 9f
            val bh = sh * (0.22f + (b % 3) * 0.08f)
            drawRect(Color(0xFF253354), Offset(sx + b * bw, sy + sh - bh), Size(bw - 2f, bh))
            for (wyi in 0..2) drawRect(Color(0xFFFFE27A), Offset(sx + b * bw + 5f, sy + sh - bh + 6f + wyi * 9f), Size(4f, 4f))
        }
    }
    if (p >= 0.66f) {
        drawRect(Brush.verticalGradient(listOf(Color(0xFFF5C6D6), Color(0xFFFFF0F5))), Offset(sx, sy), Size(sw, sh))
        // 樱花枝头与驶过的列车
        drawCircle(Color(0xFFF08BB0), sh * 0.28f, Offset(sx + sw * 0.18f, sy + sh * 0.1f))
        drawCircle(Color(0xFFF6A9C5), sh * 0.22f, Offset(sx + sw * 0.85f, sy + sh * 0.14f))
        val trainX = sx - sw * 0.4f + p * sw * 1.8f
        rr(Color(0xFF2F8F83), trainX, sy + sh * 0.66f, sw * 0.55f, sh * 0.2f, 8f)
        for (k in 0..4) rr(Color(0xFFDDF4FA), trainX + sw * 0.05f + k * sw * 0.1f, sy + sh * 0.69f, sw * 0.07f, sh * 0.1f, 2f)
    }
    // 光束浮尘微粒
    for (i in 0..14) {
        val dx = w * 0.2f + ((i * 37) % 100) / 100f * w * 0.6f + sin(tSec + i) * 4f
        val dy = h * 0.15f + ((tSec * 6f + i * 13) % 100f) / 100f * h * 0.4f
        drawCircle(Color(0x55FFF4D6), 1.3.dp.toPx(), Offset(dx, dy))
    }
    // 三排红座椅与观众剪影
    listOf(0.74f, 0.84f, 0.95f).forEachIndexed { row, rowY ->
        val scaleR = 1f + row * 0.55f
        for (c in 0..5) {
            val cx = w * (0.06f + c * 0.176f)
            drawSeatBack(cx, h * rowY - 18.dp.toPx() * scaleR, w * 0.16f * scaleR, h * 0.16f * scaleR, Color(0xFF7A1E32), Color(0xFF591426))
            if ((c + row) % 2 == 0) {
                drawCircle(Color(0xFF1C1424), 11.dp.toPx() * scaleR, Offset(cx, h * rowY - 22.dp.toPx() * scaleR))
            }
        }
    }
    // 前景爆米花桶
    rr(Color(0xFFE53935), w * 0.09f, h * 0.85f, w * 0.07f, h * 0.1f, 4f)
    drawRect(Color.White, Offset(w * 0.105f, h * 0.85f), Size(w * 0.012f, h * 0.1f))
    drawRect(Color.White, Offset(w * 0.132f, h * 0.85f), Size(w * 0.012f, h * 0.1f))
    drawCircle(Color(0xFFFFF3C4), 5.dp.toPx(), Offset(w * 0.105f, h * 0.848f))
    drawCircle(Color(0xFFFFF3C4), 6.dp.toPx(), Offset(w * 0.125f, h * 0.842f))
    drawCircle(Color(0xFFFFF3C4), 5.dp.toPx(), Offset(w * 0.145f, h * 0.848f))
}

// ------------------------------------------------ 5. 舞台演出
private fun DrawScope.drawConcertStage(p: Float, tSec: Float) {
    val w = size.width; val h = size.height
    drawRect(Color(0xFF140D24))
    // 舞台后幕
    drawRect(Brush.verticalGradient(listOf(Color(0xFF2B1745), Color(0xFF51246B))), Offset(w * 0.12f, h * 0.12f), Size(w * 0.76f, h * 0.68f))
    // 彩色扫射聚光灯束
    val cols = listOf(0xFFFF6BCB, 0xFF5CE0E8, 0xFFB56BFF, 0xFFFFD86B)
    for (k in 0..3) {
        val topX = w * (0.2f + k * 0.2f)
        val sweep = sin(tSec * 1.4f + k * 1.7f) * w * 0.28f
        val path = Path().apply {
            moveTo(topX - 5f, h * 0.05f); lineTo(topX + 5f, h * 0.05f)
            lineTo(topX + sweep + w * 0.12f, h * 0.78f); lineTo(topX + sweep - w * 0.12f, h * 0.78f); close()
        }
        drawPath(path, Color(cols[k]).copy(alpha = 0.22f))
        drawCircle(Color(cols[k]), 7.dp.toPx(), Offset(topX, h * 0.05f))
    }
    // 音响与灯光台
    rr(Color(0xFF1B1B24), w * 0.08f, h * 0.46f, w * 0.12f, h * 0.32f, 6f)
    rr(Color(0xFF1B1B24), w * 0.80f, h * 0.46f, w * 0.12f, h * 0.32f, 6f)
    // 中央歌手剪影与立麦
    drawCircle(Color(0xFF181220), 13.dp.toPx(), Offset(w * 0.5f, h * 0.46f))
    rr(Color(0xFF181220), w * 0.465f, h * 0.50f, w * 0.07f, h * 0.22f, 10f)
    drawLine(Color(0xFF3B3345), Offset(w * 0.54f, h * 0.52f), Offset(w * 0.54f, h * 0.76f), 2.dp.toPx())
    // 荧光棒人海（起伏光点）
    for (i in 0..44) {
        val cx = w * ((i % 15) / 14f) * 0.96f + w * 0.02f
        val rowY = h * (0.80f + (i / 15) * 0.06f)
        val wave = sin(tSec * 3.2f + i * 0.8f) * 6.dp.toPx()
        val c = Color(cols[i % 4])
        drawLine(c, Offset(cx, rowY + 10.dp.toPx()), Offset(cx + cos(tSec * 3f + i) * 5.dp.toPx(), rowY - 8.dp.toPx() + wave), 3.dp.toPx())
    }
}

// ------------------------------------------------ 6. 会议室
private fun DrawScope.drawMeetingRoom(p: Float, tSec: Float) {
    val w = size.width; val h = size.height
    drawRect(Brush.verticalGradient(listOf(Color(0xFFF2F5F7), Color(0xFFE1E8EE))))
    // 投影幕布
    rr(Color(0xFFFFFFFF), w * 0.24f, h * 0.10f, w * 0.52f, h * 0.42f, 8f)
    drawRect(Color(0xFF2F6FB2), Offset(w * 0.24f, h * 0.10f), Size(w * 0.52f, h * 0.08f))
    // 动态柱状图
    for (k in 0..5) {
        val bh = (0.08f + 0.12f * (0.5f + 0.5f * sin(tSec * 0.8f + k))) * (0.5f + p * 0.5f)
        drawRect(Color(0xFF4CAEA0), Offset(w * 0.28f + k * w * 0.075f, h * 0.47f - bh * h), Size(w * 0.045f, bh * h))
    }
    // 白板便签
    for (k in 0..3) drawRect(listOf(Color(0xFFFFE27A), Color(0xFF8CE99A), Color(0xFFFFB3C1))[k % 3], Offset(w * (0.05f + k * 0.06f), h * 0.20f), Size(w * 0.045f, h * 0.07f))
    // 圆桌透视 + 笔记本电脑
    drawOval(Color(0xFFB98A5C), Offset(w * 0.12f, h * 0.62f), Size(w * 0.76f, h * 0.32f))
    for (k in 0..2) {
        val lx = w * (0.26f + k * 0.2f)
        rr(Color(0xFF455A64), lx, h * 0.60f, w * 0.12f, h * 0.08f, 4f)
        rr(Color(0xFFB0BEC5), lx - 3f, h * 0.675f, w * 0.12f + 6f, h * 0.012f, 2f)
    }
    // 人物剪影围坐
    for (k in 0..3) drawCircle(Color(0xFF5B6E7F), 11.dp.toPx(), Offset(w * (0.2f + k * 0.2f), h * 0.86f))
}

// ------------------------------------------------ 7. 医院候诊大厅
private fun DrawScope.drawHospitalLobby(p: Float, tSec: Float) {
    val w = size.width; val h = size.height
    drawRect(Brush.verticalGradient(listOf(Color(0xFFF5FAFC), Color(0xFFE3F0F5))))
    // 玻璃窗
    for (k in 0..3) {
        rr(Color(0xFFD8F0FA), w * (0.04f + k * 0.24f), h * 0.08f, w * 0.20f, h * 0.34f, 6f)
        drawRect(Color(0xFFFFFFFF), Offset(w * (0.135f + k * 0.24f), h * 0.08f), Size(3.dp.toPx(), h * 0.34f))
    }
    // 叫号电子屏
    rr(Color(0xFF1F2A33), w * 0.32f, h * 0.16f, w * 0.36f, h * 0.11f, 6f)
    val num = 20 + ((tSec / 3f).toInt() % 9)
    drawContext.canvas.nativeCanvas.let { c ->
        val paint = android.graphics.Paint().apply { color = 0xFFFF6B6B.toInt(); textSize = 10.dp.toPx(); isFakeBoldText = true; isAntiAlias = true }
        c.drawText("请 A0$num 号到诊室就诊", w * 0.35f, h * 0.228f, paint)
    }
    // 导诊台与候诊椅
    rr(Color(0xFFB8D8E8), w * 0.56f, h * 0.46f, w * 0.32f, h * 0.24f, 8f)
    rr(Color(0xFFFFFFFF), w * 0.56f, h * 0.44f, w * 0.32f, h * 0.03f, 4f)
    for (k in 0..4) {
        val cx = w * (0.08f + k * 0.1f)
        rr(Color(0xFF5D8AA8), cx, h * 0.62f, w * 0.08f, h * 0.09f, 6f)
        drawRect(Color(0xFF78909C), Offset(cx + w * 0.01f, h * 0.71f), Size(3.dp.toPx(), h * 0.14f))
        drawRect(Color(0xFF78909C), Offset(cx + w * 0.065f, h * 0.71f), Size(3.dp.toPx(), h * 0.14f))
    }
    // 候诊人物
    drawCircle(Color(0xFF3B2A22), 10.dp.toPx(), Offset(w * 0.12f, h * 0.58f))
    drawCircle(Color(0xFF2B2620), 10.dp.toPx(), Offset(w * 0.32f, h * 0.58f))
    // 绿萝盆栽
    rr(Color(0xFFD98C5F), w * 0.86f, h * 0.75f, w * 0.08f, h * 0.14f, 4f)
    drawCircle(Color(0xFF4CAF50), w * 0.055f, Offset(w * 0.90f, h * 0.70f))
    drawCircle(Color(0xFF66BB6A), w * 0.04f, Offset(w * 0.87f, h * 0.66f))
}

// ------------------------------------------------ 8. 餐桌美食
private fun DrawScope.drawMealTable(p: Float, tSec: Float) {
    val w = size.width; val h = size.height
    drawRect(Brush.verticalGradient(listOf(Color(0xFF5A2E1B), Color(0xFF3E1E11))))
    // 暖光吊灯
    val lamp = Path().apply { moveTo(w * 0.42f, 0f); lineTo(w * 0.58f, 0f); lineTo(w * 0.66f, h * 0.14f); lineTo(w * 0.34f, h * 0.14f); close() }
    drawPath(lamp, Color(0xFFFFB74D))
    drawCircle(Color(0x33FFD54F), w * 0.28f, Offset(w * 0.5f, h * 0.45f))
    // 大圆桌
    drawOval(Color(0xFF9C5E32), Offset(w * 0.08f, h * 0.24f), Size(w * 0.84f, h * 0.70f))
    drawOval(Color(0xFFC98552), Offset(w * 0.12f, h * 0.27f), Size(w * 0.76f, h * 0.62f))
    // 中央火锅
    val cx = w * 0.5f; val cy = h * 0.58f; val r = w * 0.20f
    drawOval(Color(0xFF37474F), Offset(cx - r, cy - r * 0.62f), Size(r * 2, r * 1.24f))
    drawOval(Color(0xFFD84315), Offset(cx - r * 0.88f, cy - r * 0.52f), Size(r * 1.76f, r * 1.04f))
    // 锅内食材与翻滚泡
    for (i in 0..7) {
        val a = i * 0.8f + tSec * 0.7f
        val bx = cx + cos(a) * r * 0.5f; val by = cy + sin(a) * r * 0.28f
        drawCircle(if (i % 2 == 0) Color(0xFF7CB342) else Color(0xFFFFCC80), r * 0.11f, Offset(bx, by))
    }
    // 周围盘菜
    for (i in 0..5) {
        val a = i * (2 * PI / 6).toFloat()
        val px = cx + cos(a) * r * 1.55f; val py = cy + sin(a) * r * 1.05f
        drawOval(Color(0xFFF7F3EA), Offset(px - r * 0.36f, py - r * 0.22f), Size(r * 0.72f, r * 0.44f))
        drawCircle(if (i % 2 == 0) Color(0xFF66BB6A) else Color(0xFFFF8A65), r * 0.16f, Offset(px, py))
    }
    // 上升蒸汽
    for (i in 0..9) {
        val prog = ((tSec * 0.35f + i / 9f) % 1f)
        val sx = cx - r * 0.4f + (i * 19 % 40) / 40f * r * 0.8f + sin(prog * 8f + i) * 6f
        val sy = cy - r * 0.4f - prog * h * 0.28f
        drawCircle(Color.White.copy(alpha = 0.30f * (1f - prog)), (8 + prog * 14).dp.toPx(), Offset(sx, sy))
    }
}

// ------------------------------------------------ 9. 自习室
private fun DrawScope.drawStudyRoom(p: Float, tSec: Float) {
    val w = size.width; val h = size.height
    drawRect(Brush.verticalGradient(listOf(Color(0xFF2C3E50), Color(0xFF1C2B3A))))
    // 窗外暮色
    rr(Color(0xFF7E9CCF), w * 0.62f, h * 0.10f, w * 0.28f, h * 0.42f, 8f)
    drawRect(Color(0xFF9C7A4B), Offset(w * 0.75f, h * 0.10f), Size(4.dp.toPx(), h * 0.42f))
    drawCircle(Color(0xFFFFD180), 14.dp.toPx(), Offset(w * 0.80f, h * 0.22f))
    // 台灯
    drawLine(Color(0xFF90A4AE), Offset(w * 0.22f, h * 0.72f), Offset(w * 0.26f, h * 0.40f), 4.dp.toPx())
    val shade = Path().apply { moveTo(w * 0.21f, h * 0.36f); lineTo(w * 0.31f, h * 0.36f); lineTo(w * 0.35f, h * 0.46f); lineTo(w * 0.17f, h * 0.46f); close() }
    drawPath(shade, Color(0xFFFFB74D))
    // 灯光光锥
    val cone = Path().apply { moveTo(w * 0.2f, h * 0.46f); lineTo(w * 0.32f, h * 0.46f); lineTo(w * 0.50f, h * 0.80f); lineTo(w * 0.08f, h * 0.80f); close() }
    drawPath(cone, Color(0x33FFE082))
    // 书桌
    drawRect(Color(0xFF8D6E63), Offset(w * 0.06f, h * 0.74f), Size(w * 0.88f, h * 0.26f))
    // 摊开书本 + 翻页弧线
    rr(Color(0xFFFFF8E7), w * 0.36f, h * 0.65f, w * 0.26f, h * 0.09f, 4f)
    drawLine(Color(0xFFB0BEC5), Offset(w * 0.49f, h * 0.65f), Offset(w * 0.49f, h * 0.74f), 1.5.dp.toPx())
    val pageLift = absSin(tSec * 1.6f) * 0.04f
    drawLine(Color(0xFFF1E5C8), Offset(w * 0.49f, h * 0.65f), Offset(w * (0.62f - pageLift), h * (0.65f - pageLift * 2f)), 3f)
    // 咖啡杯
    rr(Color(0xFFFFFFFF), w * 0.76f, h * 0.64f, w * 0.06f, h * 0.09f, 4f)
}

private fun absSin(v: Float): Float = kotlin.math.abs(sin(v))
