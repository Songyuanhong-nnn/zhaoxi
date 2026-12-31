package com.zhaoxi.app.ui.screens

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.zhaoxi.app.data.astro.AstroCatalog
import com.zhaoxi.app.rocket.RocketFlightLogic
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.pow

/**
 * 星舰航行实景 Canvas（全部自研矢量绘制，按所选舱位切换真实视角）：
 * 发射上升（尾焰马赫环/烟团/塔架）→ 高度大气色渐变 → 助推分离抛整流罩 → 地球弧线入轨 →
 * 三层视差星空巡航与目的地逼近（星球纹理/天宫与ISS模型/恒星与黑洞吸积盘）→ 交会对接减速。
 * 帧时钟只在 DrawScope 内读取，不触发外层 Composable 每帧重组。
 */
@Composable
fun StarshipVoyageCanvas(
    seat: AstroCatalog.CabinSeat,
    progress: Float,
    telemetry: RocketFlightLogic.Telemetry,
    dest: AstroCatalog.Destination,
    paused: Boolean,
    modifier: Modifier = Modifier
) {
    val frameClock = remember { mutableLongStateOf(0L) }
    LaunchedEffect(paused) {
        while (isActive) {
            withFrameMillisCompat { now -> frameClock.longValue = now }
        }
    }
    val density = LocalDensity.current.density

    Canvas(modifier.fillMaxSize()) {
        val t = (frameClock.longValue / 1000f) * (if (paused) 0.12f else 1f)
        drawVoyageScene(seat, progress.coerceIn(0f, 1f), telemetry, dest, t, paused, density)
    }
}

private suspend fun withFrameMillisCompat(onFrame: (Long) -> Unit) {
    androidx.compose.runtime.withFrameMillis { onFrame(it) }
}

private fun DrawScope.lbl(s: String, x: Float, y: Float, sizeSp: Float, density: Float, colorInt: Int = 0xFFFFFFFF.toInt(), align: Paint.Align = Paint.Align.LEFT, bold: Boolean = false) {
    val p = Paint().apply {
        isAntiAlias = true
        textSize = sizeSp * density
        this.color = colorInt
        textAlign = align
        if (bold) typeface = android.graphics.Typeface.DEFAULT_BOLD
    }
    drawContext.canvas.nativeCanvas.drawText(s, x, y, p)
}

private fun lerpC(a: Int, b: Int, t: Float): Color {
    val r1 = (a shr 16) and 0xFF; val g1 = (a shr 8) and 0xFF; val b1 = a and 0xFF
    val r2 = (b shr 16) and 0xFF; val g2 = (b shr 8) and 0xFF; val b2v = b and 0xFF
    val u = t.coerceIn(0f, 1f)
    return Color(android.graphics.Color.rgb((r1 + (r2 - r1) * u).toInt(), (g1 + (g2 - g1) * u).toInt(), (b1 + (b2v - b1) * u).toInt()))
}

private fun DrawScope.drawVoyageScene(
    seat: AstroCatalog.CabinSeat, p: Float, tel: RocketFlightLogic.Telemetry,
    dest: AstroCatalog.Destination, t: Float, paused: Boolean, density: Float
) {
    val w = size.width; val h = size.height
    val cx = w * 0.5f

    // 1) 天空/太空背景：随高度从地表晨蓝渐变为平流深蓝再到深空黑
    val spaceT = ((p - 0.06f) / 0.20f).coerceIn(0f, 1f)
    val topSky = lerpC(0xFF2E6DB4L.toInt(), 0xFF020617L.toInt(), spaceT)
    val bottomSky = lerpC(0xFF9AD2F5L.toInt(), 0xFF0B1630L.toInt(), spaceT)
    drawRect(Brush.verticalGradient(listOf(topSky, bottomSky), 0f, h))

    // 2) 星空视差层（远/中/近三层向后流动）
    if (p > 0.12f) {
        val starAlpha = ((p - 0.12f) / 0.12f).coerceIn(0f, 1f)
        val rng = kotlin.random.Random(44021)
        repeat(170) { i ->
            val layer = i % 3
            val sx0 = rng.nextFloat() * w
            val sy0 = rng.nextFloat() * h
            val speed = (14f + layer * 22f) * (if (paused) 0.15f else 1f)
            val sx = ((sx0 - t * speed) % w + w) % w
            val sy = sy0
            val rad = (0.8f + layer * 0.8f) * density
            drawCircle(Color.White.copy(alpha = starAlpha * (0.35f + layer * 0.2f)), rad, Offset(sx, sy))
        }
    }

    // 3) 地面发射场景（p < 0.12）
    if (p < 0.12f) {
        val groundY = h * (0.78f + p * 4.5f) // 随高度地面加速下沉
        if (groundY < h + 200.dp.toPx()) {
            // 海面与海岸线、混凝土地坪
            drawRect(Color(0xFF1F6D8C), topLeft = Offset(0f, groundY), size = Size(w, h - groundY + 50f))
            drawRect(Color(0xFF3B4A54), topLeft = Offset(cx - w * 0.25f, groundY - 6f), size = Size(w * 0.5f, 30f))
            // 发射塔架（桁架红白格）
            val towerX = cx + w * 0.13f
            val towerH = h * 0.32f
            drawRect(Color(0xFFCFD8DC), topLeft = Offset(towerX - 10f, groundY - towerH), size = Size(20f, towerH))
            var ty = groundY - towerH
            var seg = 0
            while (ty < groundY) {
                drawRect(if (seg % 2 == 0) Color(0xFFE53935) else Color(0xFFF5F5F5), topLeft = Offset(towerX - 9f, ty), size = Size(18f, towerH / 16f))
                ty += towerH / 16f; seg++
            }
            // 避雷塔细杆
            drawLine(Color(0xFFB0BEC5), Offset(towerX - 32.dp.toPx(), groundY), Offset(towerX - 32.dp.toPx(), groundY - towerH * 1.25f), strokeWidth = 3f * density)
        }
    }

    // 4) 地球大气层外弧线（入轨后显现）
    if (p in 0.15f..0.45f) {
        val u = ((p - 0.15f) / 0.30f).coerceIn(0f, 1f)
        val earthR = w * (1.4f - u * 0.7f)
        val earthCenter = Offset(cx, h * 1.85f - u * h * 0.55f)
        // 蓝色大气辉光外环
        drawCircle(Color(0x554FC3F7), earthR + 14.dp.toPx(), earthCenter)
        drawCircle(Brush.radialGradient(listOf(Color(0xFF4C9EEB), Color(0xFF1B5D9E), Color(0xFF0B2C57)), Offset(earthCenter.x - earthR * 0.2f, earthCenter.y - earthR * 0.3f), earthR * 1.2f), earthR, earthCenter)
    }

    // 5) 目的地星球/空间站逼近绘制（p >= 0.20）
    if (p >= 0.20f) {
        val approach = ((p - 0.20f) / 0.78f).coerceIn(0f, 1f)
        val sizeCurve = approach.toDouble().pow(2.1).toFloat()
        val destCenter: Offset
        val rad: Float
        when (seat.viewKind) {
            AstroCatalog.ViewKind.STARBOARD_WINDOW -> { destCenter = Offset(w * 0.36f, h * 0.40f); rad = (6.dp.toPx() + (min(w, h) * 0.22f) * sizeCurve) }
            AstroCatalog.ViewKind.PORT_WINDOW -> { destCenter = Offset(w * 0.64f, h * 0.40f); rad = (6.dp.toPx() + (min(w, h) * 0.22f) * sizeCurve) }
            AstroCatalog.ViewKind.QUIET_POD -> { destCenter = Offset(w * 0.5f, h * 0.30f); rad = (5.dp.toPx() + (min(w, h) * 0.16f) * sizeCurve) }
            else -> { destCenter = Offset(w * 0.5f, h * 0.38f); rad = (6.dp.toPx() + (min(w, h) * 0.22f) * sizeCurve) }
        }
        when (dest.kind) {
            AstroCatalog.DestKind.SPACE_STATION -> drawStationModel(dest, destCenter, max(rad, 8.dp.toPx()), t)
            AstroCatalog.DestKind.GALACTIC_CORE -> drawBlackHole(destCenter, max(rad, 8.dp.toPx()), t)
            AstroCatalog.DestKind.STAR_SYSTEM -> drawStarTarget(dest, destCenter, max(rad, 8.dp.toPx()), t)
            else -> drawPlanetBody(dest, destCenter, max(rad, 8.dp.toPx()), t)
        }
    }

    // 6) 主火箭与尾焰（舷窗/前舱视角在画面下半部或尾舱视角底部）
    if (seat.viewKind == AstroCatalog.ViewKind.ENGINE_AFT) {
        // 尾舱视角：三台钟形喷管在下方，尾焰长亮并带清晰马赫环
        val nozY = h * 0.74f
        for (dx in listOf(-w * 0.11f, 0f, w * 0.11f)) {
            drawEngineNozzle(Offset(cx + dx, nozY), w * 0.065f)
            drawPlume(Offset(cx + dx, nozY + 8f), w * 0.07f, h * 0.42f * (0.85f + 0.15f * sin(t * 47f + dx)), t, density)
        }
    } else if (p < 0.26f) {
        // 发射/入轨外部跟拍视角（前段箭体居中偏上，尾焰在下方）
        val scaleR = (1f - (p / 0.26f) * 0.38f)
        drawRocketBody(cx, h * 0.46f, w * 0.12f * scaleR, h * 0.30f * scaleR, tel.rollDeg * 0.3f, p)
        drawPlume(Offset(cx, h * 0.46f + h * 0.15f * scaleR), w * 0.09f * scaleR, h * 0.26f * (0.9f + 0.1f * sin(t * 55f)) * scaleR, t, density)
        // 发射烟雾翻滚团（仅地面附近）
        if (p < 0.08f) {
            val gY = h * (0.78f + p * 4.5f)
            for (i in 0 until 26) {
                val phase = ((t * 0.9f + i * 0.137f) % 1f)
                val side = if (i % 2 == 0) -1f else 1f
                val ox = cx + side * phase * w * 0.38f
                val oy = gY - phase * h * 0.12f - (i % 4) * 3f
                drawCircle(Color.White.copy(alpha = (1f - phase) * 0.42f), (12f + phase * 34f) * density, Offset(ox, oy))
            }
        }
    }

    // 7) 舱内前景遮罩（5 种舱位视角）
    drawCabinInterior(seat, tel, t, density, paused)
}

private fun DrawScope.drawRocketBody(cx: Float, centerY: Float, bodyW: Float, bodyH: Float, tiltDeg: Float, p: Float) {
    val topY = centerY - bodyH / 2
    val botY = centerY + bodyH / 2
    // 助推器（p < 0.14 可见；0.13 后向外脱离）
    if (p < 0.19f) {
        val sepT = ((p - 0.13f) / 0.06f).coerceIn(0f, 1f)
        val spread = sepT * bodyW * 3.2f
        val drop = sepT * bodyH * 0.9f
        val alpha = 1f - sepT
        for (s in listOf(-1f, 1f)) {
            val bx = cx + s * (bodyW * 0.75f + spread)
            val by = centerY + drop
            drawRoundRect(Color(0xFFF5F5F5).copy(alpha = alpha), topLeft = Offset(bx - bodyW * 0.24f, by - bodyH * 0.42f), size = Size(bodyW * 0.48f, bodyH * 0.85f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(6f))
            drawPath(Path().apply {
                moveTo(bx, by - bodyH * 0.52f)
                lineTo(bx - bodyW * 0.24f, by - bodyH * 0.40f)
                lineTo(bx + bodyW * 0.24f, by - bodyH * 0.40f)
                close()
            }, Color(0xFFE0E0E0).copy(alpha = alpha))
        }
    }
    // 主箭体白色柱体
    drawRoundRect(Color(0xFFF8FAFC), topLeft = Offset(cx - bodyW * 0.42f, topY + bodyW * 0.4f), size = Size(bodyW * 0.84f, bodyH * 0.6f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(4f))
    // 涂装深蓝环带
    drawRect(Color(0xFF1E3A8A), topLeft = Offset(cx - bodyW * 0.42f, centerY - bodyH * 0.05f), size = Size(bodyW * 0.84f, bodyH * 0.06f))
    // 整流罩（p >= 0.16 抛掉后显示载荷舱金色 MLI 保温层）
    if (p < 0.165f) {
        drawPath(Path().apply {
            moveTo(cx, topY - bodyW * 0.05f)
            cubicTo(cx + bodyW * 0.4f, topY + bodyW * 0.25f, cx + bodyW * 0.42f, topY + bodyW * 0.3f, cx + bodyW * 0.42f, topY + bodyW * 0.42f)
            lineTo(cx - bodyW * 0.42f, topY + bodyW * 0.42f)
            cubicTo(cx - bodyW * 0.42f, topY + bodyW * 0.3f, cx - bodyW * 0.4f, topY + bodyW * 0.25f, cx, topY - bodyW * 0.05f)
            close()
        }, Color(0xFFFFFFFF))
    } else {
        drawPath(Path().apply {
            moveTo(cx, topY + bodyW * 0.05f)
            lineTo(cx + bodyW * 0.38f, topY + bodyW * 0.42f)
            lineTo(cx - bodyW * 0.38f, topY + bodyW * 0.42f)
            close()
        }, Color(0xFFEAB308)) // 金色多层隔热材料 MLI
    }
    // 尾翼
    drawPath(Path().apply {
        moveTo(cx - bodyW * 0.42f, botY - bodyH * 0.12f)
        lineTo(cx - bodyW * 0.65f, botY + bodyH * 0.02f)
        lineTo(cx - bodyW * 0.42f, botY)
        close()
    }, Color(0xFFCBD5E1))
    drawPath(Path().apply {
        moveTo(cx + bodyW * 0.42f, botY - bodyH * 0.12f)
        lineTo(cx + bodyW * 0.65f, botY + bodyH * 0.02f)
        lineTo(cx + bodyW * 0.42f, botY)
        close()
    }, Color(0xFFCBD5E1))
    drawEngineNozzle(Offset(cx, botY), bodyW * 0.34f)
}

private fun DrawScope.drawEngineNozzle(center: Offset, halfW: Float) {
    drawPath(Path().apply {
        moveTo(center.x - halfW * 0.6f, center.y - halfW * 0.5f)
        lineTo(center.x + halfW * 0.6f, center.y - halfW * 0.5f)
        lineTo(center.x + halfW, center.y + halfW * 0.5f)
        lineTo(center.x - halfW, center.y + halfW * 0.5f)
        close()
    }, Color(0xFF374151))
}

/** 火箭尾焰：外橙内蓝白渐缩羽流 + 菱形马赫环（真实发动机欠膨胀尾焰激波特征）。 */
private fun DrawScope.drawPlume(topCenter: Offset, halfW: Float, length: Float, t: Float, density: Float) {
    val flicker = 1f + 0.08f * sin(t * 61f) + 0.05f * cos(t * 93f)
    val len = length * flicker
    drawPath(Path().apply {
        moveTo(topCenter.x - halfW * 0.85f, topCenter.y)
        quadraticBezierTo(topCenter.x - halfW * 1.1f, topCenter.y + len * 0.35f, topCenter.x, topCenter.y + len)
        quadraticBezierTo(topCenter.x + halfW * 1.1f, topCenter.y + len * 0.35f, topCenter.x + halfW * 0.85f, topCenter.y)
        close()
    }, Brush.verticalGradient(listOf(Color(0xCCFF7043), Color(0x77FFCA28), Color(0x00FFEB3B)), topCenter.y, topCenter.y + len))
    drawPath(Path().apply {
        moveTo(topCenter.x - halfW * 0.55f, topCenter.y)
        quadraticBezierTo(topCenter.x, topCenter.y + len * 0.5f, topCenter.x + halfW * 0.55f, topCenter.y)
        close()
    }, Brush.verticalGradient(listOf(Color(0xFFF8FAFC), Color(0xCC7DD3FC), Color(0x00BAE6FD)), topCenter.y, topCenter.y + len * 0.6f))
    // 马赫环（一串亮菱形激波点）
    for (i in 0 until 6) {
        val cy = topCenter.y + len * (0.08f + i * 0.13f)
        val w = halfW * (0.42f - i * 0.05f)
        drawPath(Path().apply {
            moveTo(topCenter.x, cy - w * 0.9f)
            lineTo(topCenter.x + w, cy)
            lineTo(topCenter.x, cy + w * 0.9f)
            lineTo(topCenter.x - w, cy)
            close()
        }, Color(0xBBFFFFFF))
    }
}

private fun DrawScope.drawPlanetBody(dest: AstroCatalog.Destination, c: Offset, r: Float, t: Float) {
    val base = Color(dest.colorArgb)
    // 大气晕
    if (dest.id != "moon_mare") {
        drawCircle(base.copy(alpha = 0.18f), r * 1.12f, c)
    }
    drawCircle(Brush.radialGradient(listOf(base.copy(alpha = 1f).lighten(0.22f), base, base.darken(0.55f)), Offset(c.x - r * 0.3f, c.y - r * 0.3f), r * 1.4f), r, c)
    when (dest.id) {
        "mars_utyopia" -> {
            drawCircle(Color(0x66A6341B), r * 0.24f, Offset(c.x - r * 0.3f, c.y - r * 0.15f))
            drawCircle(Color(0x55B43F24), r * 0.18f, Offset(c.x + r * 0.3f, c.y + r * 0.22f))
            drawCircle(Color(0xCCFFFFFF), r * 0.22f, Offset(c.x, c.y - r * 0.86f)) // 北极冰冠
        }
        "moon_mare" -> {
            val rng = kotlin.random.Random(31)
            repeat(14) {
                val ang = rng.nextFloat() * 2 * PI
                val rr = rng.nextFloat() * r * 0.78f
                drawCircle(Color(0x553B4252), r * (0.06f + rng.nextFloat() * 0.1f), Offset((c.x + cos(ang) * rr).toFloat(), (c.y + sin(ang) * rr).toFloat()))
            }
        }
        "venus_orbit" -> {
            for (i in -3..3) {
                drawLine(Color(0x33FFFFFF), Offset(c.x - r * 0.8f, c.y + i * r * 0.22f), Offset(c.x + r * 0.8f, c.y + (i * 0.22f - 0.06f) * r), strokeWidth = r * 0.06f)
            }
        }
        "europa" -> {
            for (i in 0 until 7) {
                val a = i * 0.9f + t * 0.02f
                drawLine(Color(0x884A6B8A), Offset((c.x + cos(a) * r).toFloat(), (c.y + sin(a) * r).toFloat()), Offset((c.x - cos(a) * r * 0.6f).toFloat(), (c.y - sin(a + 0.5f) * r * 0.7f).toFloat()), strokeWidth = 2f)
            }
        }
        "saturn_ring" -> {
            // 土星环带前后分层
            drawOvalRing(c, r)
        }
        else -> {}
    }
}

private fun Color.lighten(f: Float): Color = Color(red + (1 - red) * f, green + (1 - green) * f, blue + (1 - blue) * f, alpha)
private fun Color.darken(f: Float): Color = Color(red * (1 - f), green * (1 - f), blue * (1 - f), alpha)

private fun DrawScope.drawOvalRing(c: Offset, r: Float) {
    // 后半环先画（在星球后面由星球球体覆盖一部分：此处简化为半透环带环绕）
    drawOval(Color(0x99D6C28B), topLeft = Offset(c.x - r * 2.1f, c.y - r * 0.48f), size = Size(r * 4.2f, r * 0.96f), style = Stroke(width = r * 0.16f))
    drawOval(Color(0x665E4D2E), topLeft = Offset(c.x - r * 2.35f, c.y - r * 0.56f), size = Size(r * 4.7f, r * 1.12f), style = Stroke(width = r * 0.08f))
}

private fun DrawScope.drawStationModel(dest: AstroCatalog.Destination, c: Offset, r: Float, t: Float) {
    val tilt = if (dest.id == "tianhe") -0.32f else 0.22f
    val bodyCol = Color(0xFFE2E8F0)
    val solarCol = Color(0xFF1E40AF)
    val solarEdge = Color(0xFF93C5FD)
    if (dest.id == "tianhe") {
        // 中国空间站 T 字构型：中心核心舱 + 两侧实验舱（问天/梦天横向一字排开）+ 大翼展太阳能帆板
        val armLen = r * 1.6f
        // 横向实验舱体
        drawRoundRect(bodyCol, topLeft = Offset(c.x - armLen, c.y - r * 0.16f), size = Size(armLen * 2, r * 0.32f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(r * 0.12f))
        // 两侧蓝色太阳翼
        for (s in listOf(-1f, 1f)) {
            for (wing in listOf(-1f, 1f)) {
                val wx = if (s < 0) c.x - armLen * 0.92f else c.x + armLen * 0.55f
                val wy = c.y + wing * (r * 0.22f) + (if (wing > 0) r * 0.28f else -r * 0.78f)
                drawRect(solarCol, topLeft = Offset(wx, wy), size = Size(r * 0.38f, r * 0.5f))
                drawRect(solarEdge, topLeft = Offset(wx, wy), size = Size(r * 0.38f, r * 0.5f), style = Stroke(width = 1f))
            }
        }
        // 纵向核心舱与天舟对接口
        drawRoundRect(bodyCol, topLeft = Offset(c.x - r * 0.18f, c.y - r * 1.15f), size = Size(r * 0.36f, r * 1.8f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(r * 0.14f))
        drawCircle(Color(0xFF94A3B8), r * 0.24f, Offset(c.x, c.y + r * 0.75f))
        // 机械臂细杆
        drawLine(Color(0xFFCBD5E1), Offset(c.x, c.y - r * 0.2f), Offset(c.x + r * 0.85f, c.y - r * 0.5f), strokeWidth = 2f * (r / 40f).coerceAtLeast(0.5f))
    } else {
        // ISS：中间主桁架 + 四组大型太阳能电池翼 + 压力舱段
        drawRect(Color(0xFF94A3B8), topLeft = Offset(c.x - r * 1.6f, c.y - r * 0.06f), size = Size(r * 3.2f, r * 0.12f))
        for (s in listOf(-1f, 1f)) {
            val x0 = if (s < 0) c.x - r * 1.45f else c.x + r * 0.55f
            for (wing in listOf(-1f, 1f)) {
                drawRect(Color(0xFF312E81), topLeft = Offset(x0, c.y + (if (wing > 0) r * 0.15f else -r * 1.05f)), size = Size(r * 0.9f, r * 0.85f))
                for (k in 1..4) {
                    drawLine(Color(0x668E8AD8), Offset(x0, c.y + (if (wing > 0) r * 0.15f else -r * 1.05f) + k * r * 0.17f), Offset(x0 + r * 0.9f, c.y + (if (wing > 0) r * 0.15f else -r * 1.05f) + k * r * 0.17f), strokeWidth = 1f)
                }
            }
        }
        drawRoundRect(bodyCol, topLeft = Offset(c.x - r * 0.24f, c.y - r * 0.95f), size = Size(r * 0.48f, r * 1.8f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(r * 0.2f))
    }
}

private fun DrawScope.drawStarTarget(dest: AstroCatalog.Destination, c: Offset, r: Float, t: Float) {
    val base = Color(dest.colorArgb)
    drawCircle(Brush.radialGradient(listOf(Color.White, base, base.copy(alpha = 0.25f), Color.Transparent), c, r * 2.2f), r * 2.2f, c)
    drawCircle(base.lighten(0.3f), r * 0.9f, c)
    // 衍射星芒十字
    val ray = r * 3.2f
    drawLine(base.copy(alpha = 0.55f), Offset(c.x - ray, c.y), Offset(c.x + ray, c.y), strokeWidth = 2f)
    drawLine(base.copy(alpha = 0.55f), Offset(c.x, c.y - ray), Offset(c.x, c.y + ray), strokeWidth = 2f)
    if (dest.id == "sirius_orbital") {
        // 白矮星伴星（小而极亮）伴绕轨道弧
        drawCircle(Color(0x88B3E5FC), r * 0.9f, c, style = Stroke(width = 1.2f))
        drawCircle(Color.White, r * 0.14f, Offset(c.x + r * 0.85f, c.y + r * 0.25f))
    } else {
        // 伴行星剪影
        val pr = r * 0.32f
        val px = c.x + r * 2.2f
        val py = c.y + r * 0.6f
        drawCircle(Color(0xFF475569), pr, Offset(px, py))
        drawCircle(base.copy(alpha = 0.45f), pr, Offset(px, py), style = Stroke(width = 1.6f))
    }
}

private fun DrawScope.drawBlackHole(c: Offset, r: Float, t: Float) {
    // 引力透镜吸积盘（暖橙金椭圆盘 + 黑洞视界暗影 + 爱因斯坦环）
    drawOval(Brush.radialGradient(listOf(Color(0x00FF9800), Color(0xAAFF8F00), Color(0xFFFFD54F), Color(0x00FF9800)), c, r * 2.8f), topLeft = Offset(c.x - r * 2.8f, c.y - r * 0.95f), size = Size(r * 5.6f, r * 1.9f))
    drawCircle(Color(0xFFFFF3E0), r * 1.18f, c, style = Stroke(width = r * 0.12f))
    drawCircle(Color(0xFF01040A), r * 1.05f, c)
    drawOval(Color(0xFFFFC857), topLeft = Offset(c.x - r * 2.2f, c.y - r * 0.42f), size = Size(r * 4.4f, r * 0.84f), style = Stroke(width = r * 0.12f))
    drawCircle(Color(0xFF01040A), r * 0.96f, c)
}

/** 舱内视角框与仪表前景（5 种舱位造型）。 */
private fun DrawScope.drawCabinInterior(
    seat: AstroCatalog.CabinSeat, tel: RocketFlightLogic.Telemetry, t: Float, density: Float, paused: Boolean
) {
    val w = size.width; val h = size.height
    val hullCol = Color(0xFF151E2E)
    val trimCol = Color(0xFF475569)
    val plateH = 22.dp.toPx()

    when (seat.viewKind) {
        AstroCatalog.ViewKind.PORT_WINDOW, AstroCatalog.ViewKind.STARBOARD_WINDOW -> {
            val wc = if (seat.viewKind == AstroCatalog.ViewKind.PORT_WINDOW) Offset(w * 0.48f, h * 0.48f) else Offset(w * 0.52f, h * 0.48f)
            val rad = min(w, h) * 0.38f
            val evenOdd = Path().apply {
                fillType = PathFillType.EvenOdd
                addRect(androidx.compose.ui.geometry.Rect(0f, 0f, w, h))
                addOval(androidx.compose.ui.geometry.Rect(wc.x - rad, wc.y - rad, wc.x + rad, wc.y + rad))
            }
            drawPath(evenOdd, hullCol)
            drawCircle(Color(0xFF243247), rad + 6.dp.toPx(), wc, style = Stroke(width = 6.dp.toPx()))
            drawCircle(trimCol, rad, wc, style = Stroke(width = 2.5f))
            // 8 颗舱窗螺栓
            for (i in 0 until 8) {
                val a = i * PI / 4.0
                drawCircle(Color(0xFF94A3B8), 2.5f * density, Offset((wc.x + cos(a) * (rad + 13.dp.toPx())).toFloat(), (wc.y + sin(a) * (rad + 13.dp.toPx())).toFloat()))
            }
            drawRect(hullCol, topLeft = Offset(0f, h - plateH * 2.2f), size = Size(w, plateH * 2.2f))
            lbl(seat.code + " · " + seat.nameZh.take(5), w * 0.28f, h - plateH * 0.8f, 11f, density, 0xFF93C5FD.toInt(), Paint.Align.CENTER, true)
        }
        AstroCatalog.ViewKind.QUIET_POD -> {
            val ovalW = w * 0.78f; val ovalH = h * 0.58f
            val cx = w * 0.5f; val cy = h * 0.40f
            val evenOdd = Path().apply {
                fillType = PathFillType.EvenOdd
                addRect(androidx.compose.ui.geometry.Rect(0f, 0f, w, h))
                addOval(androidx.compose.ui.geometry.Rect(cx - ovalW / 2, cy - ovalH / 2, cx + ovalW / 2, cy + ovalH / 2))
            }
            drawPath(evenOdd, Color(0xFF1D1A35))
            drawOval(Color(0xFF3B3564), topLeft = Offset(cx - ovalW / 2, cy - ovalH / 2), size = Size(ovalW, ovalH), style = Stroke(width = 8.dp.toPx() * 0.6f))
            // 舱顶柔光呼吸灯
            val glow = (0.35f + 0.2f * sin(t * 1.5f)).toFloat()
            drawCircle(Color(0xFFFFE0B2).copy(alpha = glow), 14.dp.toPx() * 0.5f, Offset(w * 0.88f, h * 0.14f))
            drawRect(Color(0xFF1D1A35), topLeft = Offset(0f, h - plateH * 2.2f), size = Size(w, plateH * 2.2f))
            lbl("静音舱位 " + seat.code + " · " + (if (paused) "休眠暂停保持" else "呼吸节律正常"), w * 0.5f, h - plateH * 0.8f, 11f, density, 0xFFD1C4E9.toInt(), Paint.Align.CENTER, true)
        }
        AstroCatalog.ViewKind.COMMAND_DECK -> {
            // 前视宽屏边框 + 下方仪表台与人造地平姿态仪
            val panelY = h * 0.72f
            drawPath(Path().apply {
                moveTo(0f, h); lineTo(0f, h * 0.35f); lineTo(w * 0.09f, panelY); lineTo(w * 0.91f, panelY); lineTo(w, h * 0.35f); lineTo(w, h); close()
            }, hullCol)
            // A 柱斜梁
            drawLine(trimCol, Offset(w * 0.09f, panelY), Offset(w * 0.09f, h * 0.35f), strokeWidth = 5f)
            drawLine(trimCol, Offset(w * 0.91f, panelY), Offset(w * 0.91f, h * 0.35f), strokeWidth = 5f)
            drawLine(trimCol, Offset(w * 0.09f, panelY), Offset(w * 0.91f, panelY), strokeWidth = 3f)
            // 人造地平仪
            val instC = Offset(w * 0.20f, h * 0.85f)
            val ir = min(w, h) * 0.085f
            drawCircle(Color(0xFF0F172A), ir + 4f, instC)
            drawCircle(Brush.verticalGradient(listOf(Color(0xFF38BDF8), Color(0xFF1D4ED8)), instC.y - ir, instC.y), ir, instC)
            drawPath(Path().apply {
                moveTo(instC.x - ir, instC.y); lineTo(instC.x + ir, instC.y); lineTo(instC.x + ir, instC.y + ir); lineTo(instC.x - ir, instC.y + ir); close()
            }, Color(0xFF92400E))
            // 根据滚转角画旋转地平线与固定机翼指针
            drawLine(Color.White, Offset(instC.x - ir * 0.7f, instC.y - tel.rollDeg * 0.4f), Offset(instC.x + ir * 0.7f, instC.y + tel.rollDeg * 0.4f), strokeWidth = 2f * density)
            drawCircle(Color(0xFFFFD54F), 3f, instC)
            drawCircle(Color(0xFFCBD5E1), ir, instC, style = Stroke(width = 2f))
            // 两块 HUD 小屏
            for (i in 0..1) {
                val sx = w * (0.37f + i * 0.24f)
                drawRoundRect(Color(0xFF0B2739), topLeft = Offset(sx, panelY + 12f), size = Size(w * 0.21f, h * 0.20f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(8f))
                drawRoundRect(Color(0xFF2DD4BF), topLeft = Offset(sx, panelY + 12f), size = Size(w * 0.21f, h * 0.20f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(8f), style = Stroke(width = 1.5f))
                lbl(if (i == 0) "VEL" else "G-FORCE", sx + 10f, panelY + 28f, 9f, density, 0xFF5EEAD4.toInt())
                lbl(if (i == 0) tel.speedText else String.format(java.util.Locale.US, "%.2f g", tel.gravityG), sx + 10f, panelY + 52f, 10f, density, 0xFFFFFFFF.toInt(), bold = true)
            }
        }
        AstroCatalog.ViewKind.ENGINE_AFT -> {
            drawRect(hullCol, topLeft = Offset(0f, 0f), size = Size(w, h * 0.18f))
            drawRect(hullCol, topLeft = Offset(0f, 0f), size = Size(w * 0.08f, h))
            drawRect(hullCol, topLeft = Offset(w * 0.92f, 0f), size = Size(w * 0.08f, h))
            drawRect(hullCol, topLeft = Offset(0f, h - plateH * 2.2f), size = Size(w, plateH * 2.2f))
            lbl("尾舱观察窗 " + seat.code + " · 猛禽级发动机尾焰马赫环", w * 0.5f, h - plateH * 0.8f, 11f, density, 0xFFFDBA74.toInt(), Paint.Align.CENTER, true)
        }
    }
}

/** 违规或中止时的返回舱大气层伞降动画（自绘：分离闪光 → 再入等离子尾迹 → 降落伞充气穿云 → 着陆水花）。 */
@Composable
fun ParachuteAbortCanvas(progress01: Float, reasonText: String, modifier: Modifier = Modifier) {
    val density = LocalDensity.current.density
    val p = progress01.coerceIn(0f, 1f)
    Canvas(modifier.fillMaxSize()) {
        val w = size.width; val h = size.height
        val cx = w * 0.5f
        val uChute = ((p - 0.42f) / 0.14f).coerceIn(0f, 1f)
        val chuteOpen = 1f - (1f - uChute) * (1f - uChute) // easeOut 充气曲线

        // 背景：随下降从深空黑过渡到大气蓝再接近地面海蓝
        val skyTop = lerpC(0xFF090F20L.toInt(), 0xFF3B82F6L.toInt(), ((p - 0.25f) / 0.6f).coerceIn(0f, 1f))
        val skyBot = lerpC(0xFF3B1D24L.toInt(), 0xFFBAE6FDL.toInt(), ((p - 0.35f) / 0.6f).coerceIn(0f, 1f))
        drawRect(Brush.verticalGradient(listOf(skyTop, skyBot), 0f, h))

        // 快速上升的云层（向下落感觉世界往上走）
        for (i in 0 until 10) {
            val cy = ((i * h * 0.14f) - p * h * 2.2f) % (h * 1.2f)
            val yy = if (cy < -80f) cy + h * 1.2f else cy
            drawCircle(Color.White.copy(alpha = 0.32f), w * 0.16f, Offset(cx + sin(i * 2.3f) * w * 0.3f, yy))
            drawCircle(Color.White.copy(alpha = 0.26f), w * 0.12f, Offset(cx + sin(i * 2.3f) * w * 0.3f + w * 0.12f, yy + 8f))
        }

        // 地面与海面接近
        if (p > 0.62f) {
            val groundY = h * (1.35f - (p - 0.62f) * 0.62f)
            drawRect(Color(0xFF1D7FA8), topLeft = Offset(0f, groundY), size = Size(w, h - groundY))
            if (p > 0.86f) {
                // 溅落水花环
                val sp = ((p - 0.86f) / 0.14f).coerceIn(0f, 1f)
                drawCircle(Color.White.copy(alpha = 0.85f - sp * 0.5f), w * (0.12f + sp * 0.32f), Offset(cx, groundY + 6f), style = Stroke(width = 8f))
                for (k in 0 until 10) {
                    val ang = k * PI / 5
                    drawCircle(Color.White, 6f * density, Offset((cx + cos(ang) * w * (0.08f + sp * 0.22f)).toFloat(), (groundY - sin(ang).coerceAtLeast(0.0) * w * 0.18f).toFloat()))
                }
            }
        }

        // 返回舱位置与摆动
        val swing = if (p > 0.5f) (sin(p * 32f) * 9f).toFloat() else 0f
        val capY = when {
            p < 0.42f -> h * (0.25f + p * 0.65f)
            else -> h * 0.53f + (if (p > 0.8f) (p - 0.8f) * h * 0.85f else 0f)
        }

        // 再入等离子尾迹
        if (p in 0.2f..0.52f) {
            val plumeTop = capY + 26.dp.toPx() * 0.5f
            drawPath(Path().apply {
                moveTo(cx - 24f, plumeTop)
                lineTo(cx, plumeTop + h * 0.22f * (1f - (p - 0.2f)))
                lineTo(cx + 24f, plumeTop)
                close()
            }, Brush.verticalGradient(listOf(Color(0xFFFF7043), Color(0x33FFCA28), Color.Transparent), plumeTop, plumeTop + h * 0.25f))
        }

        // 降落伞伞盖（充气张开动画）与伞绳
        if (chuteOpen > 0.02f) {
            val cw = w * 0.40f * chuteOpen
            val ch = w * 0.22f * chuteOpen
            val canopyTop = capY - h * 0.16f * chuteOpen
            // 伞绳（12 根汇聚到返回舱顶）
            for (k in 0..12) {
                val frac = k / 12f
                val sx = cx - cw / 2 + cw * frac
                val sy = canopyTop + ch * (0.35f + 0.65f * kotlin.math.sin(frac * PI))
                drawLine(Color(0xDDFFFFFF), Offset(sx, sy.toFloat()), Offset(cx, capY - 20f), strokeWidth = 1.4f)
            }
            // 橙白相间伞瓣
            val segs = 8
            for (k in 0 until segs) {
                val f0 = k.toFloat() / segs; val f1 = (k + 1).toFloat() / segs
                val x0 = cx - cw / 2 + cw * f0; val x1 = cx - cw / 2 + cw * f1
                val col = if (k % 2 == 0) Color(0xFFFF6D00) else Color(0xFFFFF3E0)
                drawPath(Path().apply {
                    moveTo(x0, canopyTop + ch)
                    cubicTo(x0 + (x1 - x0) * 0.1f, canopyTop, x1 - (x1 - x0) * 0.1f, canopyTop, x1, canopyTop + ch)
                    quadraticBezierTo((x0 + x1) / 2, canopyTop + ch * 1.18f, x0, canopyTop + ch)
                    close()
                }, col)
            }
        }

        // 返回舱本体（橙白圆锥台体）
        drawPath(Path().apply {
            moveTo(cx, capY - 22.dp.toPx())
            lineTo(cx + 26.dp.toPx() * 0.5f, capY + 14.dp.toPx())
            lineTo(cx - 26.dp.toPx() * 0.5f, capY + 14.dp.toPx())
            close()
        }, Color(0xFFF8FAFC))
        drawOval(Color(0xFF1E293B), topLeft = Offset(cx - 13.dp.toPx(), capY + 8.dp.toPx()), size = Size(26.dp.toPx(), 8.dp.toPx()))
        drawPath(Path().apply {
            moveTo(cx - 6f, capY - 16.dp.toPx()); lineTo(cx + 6f, capY - 16.dp.toPx())
            lineTo(cx + 10f, capY + 4.dp.toPx()); lineTo(cx - 10f, capY + 4.dp.toPx()); close()
        }, Color(0xFFFF5722))

        // 顶部阶段文案与红色警示条（p < 0.45 闪烁警报，之后转为伞降引导）
        if (p < 0.42f && (p * 24f).toInt() % 2 == 0) {
            drawRect(Color(0x44FF1744))
        }
        lbl(
            when {
                p < 0.22f -> "主舰脱离完成 · 返回舱应急弹射"
                p < 0.45f -> "再入大气层 · 防热大底迎风减速"
                p < 0.86f -> "降落伞已全开 · 乘伞下降返回地表"
                else -> "已安全着陆 · 本次航程终止"
            },
            cx, 30.dp.toPx(), 14f, density, 0xFFFFFFFF.toInt(), Paint.Align.CENTER, true
        )
        lbl("原因：" + reasonText.take(28), cx, 52.dp.toPx(), 10.5f, density, 0xFFFFE0E0.toInt(), Paint.Align.CENTER)
    }
}
