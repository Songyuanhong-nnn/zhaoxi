package com.zhaoxi.app.ui.screens
import com.zhaoxi.app.rocket.DockingGeometry

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt
import com.zhaoxi.app.data.astro.AstroCatalog
import com.zhaoxi.app.rocket.RocketFlightLogic
import com.zhaoxi.app.rocket.StarshipTextureCatalog
import kotlinx.coroutines.isActive
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 星舰航行实景 Canvas（全部自研矢量绘制，按所选舱位切换真实视角，并按自选火箭型号绘制真实构型）：
 * - 进度经帧级指数阻尼低通平滑（FocusEngine 每秒跳一次的 progress 不再让火箭/地面一顿一顿）；
 * - 助推器分离与双瓣整流罩抛离按连续加速漂移 + 旋转 + 渐隐绘制，全程无瞬移硬切；
 * - 地球弧线与目的地逼近均带连续 alpha 渐入渐出；尾焰推力与真空膨胀连续变化并随型号换色。
 */
@Composable
fun StarshipVoyageCanvas(
    seat: AstroCatalog.CabinSeat,
    progress: Float,
    telemetry: RocketFlightLogic.Telemetry,
    dest: AstroCatalog.Destination,
    paused: Boolean,
    modifier: Modifier = Modifier,
    rocketModel: AstroCatalog.RocketModel = AstroCatalog.rocketModels.first(),
    externalView: Boolean = false
    ) {
    var smoothP by remember { mutableFloatStateOf(progress.coerceIn(0f, 1f)) }
    var animTimeSec by remember { mutableFloatStateOf(0f) }
    // 必须 rememberUpdatedState：否则 LaunchedEffect(Unit) 永久捕获首次组合的 progress/paused，火箭一直停在点火初值不动
    val targetProgressState = androidx.compose.runtime.rememberUpdatedState(progress)
    val pausedState = androidx.compose.runtime.rememberUpdatedState(paused)

    LaunchedEffect(Unit) {
        var lastMs = -1L
        while (isActive) {
            val nowMs = androidx.compose.runtime.withFrameMillis { it } // 单位毫秒
            if (lastMs < 0L) { lastMs = nowMs; continue }
            val dt = (nowMs - lastMs).coerceIn(1L, 100L) / 1000f
            lastMs = nowMs
            val dtSafe = dt.coerceIn(0.001f, 0.1f)
            // 指数低通：追踪目标进度（时间常数约 0.45 秒），彻底消除秒级台阶跳变
            val k = (1.0 - exp((-dtSafe / 0.45).toDouble())).toFloat().coerceIn(0f, 1f)
            val latestTarget = targetProgressState.value.coerceIn(0f, 1f)
            smoothP += (latestTarget - smoothP) * k
            if (kotlin.math.abs(latestTarget - smoothP) < 0.0002f) smoothP = latestTarget
            animTimeSec += dtSafe * (if (pausedState.value) 0.12f else 1f)
        }
    }
    val density = LocalDensity.current.density
    val destTex = rememberStarshipTexture(StarshipTextureCatalog.body(dest.id))
        ?: rememberStarshipTexture(StarshipTextureCatalog.kindFallback(dest.kind))
    val hullTex = rememberStarshipTexture(StarshipTextureCatalog.rocketHull(rocketModel.id))
    val boosterTex = rememberStarshipTexture(StarshipTextureCatalog.boosterUnitForModel(rocketModel))

    Canvas(modifier.fillMaxSize()) {
        drawVoyageScene(seat, smoothP, telemetry, dest, animTimeSec, paused, density, rocketModel, destTex = destTex, hullTex = hullTex, boosterTex = boosterTex, liftSec = animTimeSec, externalView = externalView)
    }
}


private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
    val u = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return u * u * (3f - 2f * u)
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

private fun lerpC(a: Color, b: Color, t: Float): Color {
    val u = t.coerceIn(0f, 1f)
    return Color(a.red + (b.red - a.red) * u, a.green + (b.green - a.green) * u, a.blue + (b.blue - a.blue) * u, a.alpha + (b.alpha - a.alpha) * u)
}

private fun lerpC(a: Int, b: Int, t: Float): Color {
    val r1 = (a shr 16) and 0xFF; val g1 = (a shr 8) and 0xFF; val b1 = a and 0xFF
    val r2 = (b shr 16) and 0xFF; val g2 = (b shr 8) and 0xFF; val b2v = b and 0xFF
    val u = t.coerceIn(0f, 1f)
    return Color(android.graphics.Color.rgb((r1 + (r2 - r1) * u).toInt(), (g1 + (g2 - g1) * u).toInt(), (b1 + (b2v - b1) * u).toInt()))
}

private fun DrawScope.drawVoyageScene(
    seat: AstroCatalog.CabinSeat, p: Float, tel: RocketFlightLogic.Telemetry,
    dest: AstroCatalog.Destination, t: Float, paused: Boolean, density: Float, model: AstroCatalog.RocketModel,
    destTex: ImageBitmap? = null, hullTex: ImageBitmap? = null, boosterTex: ImageBitmap? = null,
    liftSec: Float = 99f, externalView: Boolean = false
    ) {
    val w = size.width; val h = size.height
    val cx = w * 0.5f

    // 1) 天空/太空背景：随高度从地表晨蓝渐变为平流深蓝再到深空黑（连续无分段跳色）
    val spaceT = maxOf(smoothstep(0.02f, 0.22f, p), com.zhaoxi.app.rocket.RocketLiftoffPhysics.riseProgress(liftSec) * 0.22f)
    val topSky = lerpC(0xFF2E6DB4L.toInt(), 0xFF020617L.toInt(), spaceT)
    val bottomSky = lerpC(0xFF9AD2F5L.toInt(), 0xFF0B1630L.toInt(), spaceT)
    drawRect(Brush.verticalGradient(listOf(topSky, bottomSky), 0f, h))

    // 2) 三层视差星空（连续流动，alpha 随 p 渐入）
    if (p > 0.06f) {
        val starAlpha = smoothstep(0.06f, 0.22f, p)
        val rng = kotlin.random.Random(44021)
        repeat(170) { i ->
            val layer = i % 3
            val sx0 = rng.nextFloat() * w
            val sy0 = rng.nextFloat() * h
            val speed = (14f + layer * 22f)
            val sx = ((sx0 - t * speed) % w + w) % w
            val sy = sy0
            val rad = (0.8f + layer * 0.8f) * density
            drawCircle(Color.White.copy(alpha = starAlpha * (0.35f + layer * 0.2f)), rad, Offset(sx, sy))
        }
    }

    // 3) 地面发射场景（压台期地面不动；离台后地面单调下沉，叠加早期离台包络与航程进度曲线，永不回跳）
    val riseEarly = com.zhaoxi.app.rocket.RocketLiftoffPhysics.riseProgress(liftSec)
    val earlyGroundSink = riseEarly * h * 0.52f
    val groundY = h * 0.80f + maxOf(earlyGroundSink, smoothstep(0f, 0.12f, p) * h * 2.8f)
    val bodyHBase = h * (if (externalView) 0.56f else 0.30f) * model.lengthRatio * (1f - smoothstep(0.02f, 0.34f, p) * (if (externalView) 0.20f else 0.36f))
    val rocketCx = if (externalView) w * DockingGeometry.voyageExternalRocketXFrac(p) else cx
    val rumble = if (liftSec < 14f) com.zhaoxi.app.rocket.RocketLiftoffPhysics.rumbleAmplitudeDp(liftSec) * density * sin(t * 63f) else 0f
    val padCenterY = h * 0.80f - bodyHBase * 0.55f
    val baseRocketY = if (externalView) {
        val liftY = padCenterY + (h * 0.48f - padCenterY) * maxOf(smoothstep(0f, 0.06f, p), riseEarly * 0.65f)
        (liftY + (h * DockingGeometry.voyageExternalRocketYFrac(p) - liftY) * smoothstep(0.45f, 0.85f, p)) + rumble
    } else (h * 0.792f - bodyHBase * 0.484f) - h * (0.24f * riseEarly + 0.15f * smoothstep(0f, 0.12f, p)) + rumble
    if (groundY < h + 240.dp.toPx()) {
        // 海面与混凝土发射台基座（箭体尾端精确落在发射台面上）
        drawRect(Color(0xFF1F6D8C), topLeft = Offset(0f, groundY), size = Size(w, h - groundY + 50f))
        drawRect(Color(0xFF3B4A54), topLeft = Offset(cx - w * 0.26f, groundY - 4.dp.toPx()), size = Size(w * 0.52f, 16.dp.toPx()))
        drawRect(Color(0xFF1E293B), topLeft = Offset(cx - w * 0.08f, groundY - 4.dp.toPx()), size = Size(w * 0.16f, 16.dp.toPx()))
        // 固定勤务塔架
        val towerX = if (externalView) w * 0.80f else cx + w * 0.14f
        val towerH = h * 0.31f
        drawRect(Color(0xFFCFD8DC), topLeft = Offset(towerX - 7.dp.toPx(), groundY - towerH), size = Size(14.dp.toPx(), towerH))
        var ty = groundY - towerH
        var seg = 0
        while (ty < groundY) {
            drawRect(if (seg % 2 == 0) Color(0xFFE53935) else Color(0xFFF5F5F5), topLeft = Offset(towerX - 6.5.dp.toPx(), ty), size = Size(13.dp.toPx(), towerH / 16f))
            ty += towerH / 16f; seg++
        }
        drawLine(Color(0xFFB0BEC5), Offset(towerX - 32.dp.toPx(), groundY), Offset(towerX - 32.dp.toPx(), groundY - towerH * 1.22f), strokeWidth = 3f * density)
        // 脐带/加注摆杆：离台前 1.4–2.7s 提前向外收回（0→1）
        val retract = com.zhaoxi.app.rocket.RocketLiftoffPhysics.umbilicalRetractFraction(liftSec)
        val pivot = Offset(towerX - 7.dp.toPx(), groundY - towerH * 0.62f)
        val armLen = (towerX - rocketCx) * 0.82f
        val armAng = Math.toRadians((-78.0 * retract))
        val endX = (pivot.x - cos(armAng) * armLen).toFloat()
        val endY = (pivot.y - sin(armAng) * armLen).toFloat()
        drawLine(Color(0xFFF59E0B), pivot, Offset(endX, endY), strokeWidth = 5f * density, cap = androidx.compose.ui.graphics.StrokeCap.Round)
        drawCircle(Color(0xFFCBD5E1), 3.5f * density, pivot)
    }

    // 4) 地球大气层外弧线（连续 alpha 渐入渐出，半径与圆心位置连续函数）
    val earthAlpha = smoothstep(0.10f, 0.21f, p) * (1f - smoothstep(0.40f, 0.54f, p))
    if (earthAlpha > 0.005f) {
        val earthR = w * (1.85f - p * 2.6f)
        val earthCenter = Offset(cx, h * (2.05f - p * 2.55f))
        drawCircle(Color(0xFF4FC3F7).copy(alpha = 0.33f * earthAlpha), earthR + 14.dp.toPx(), earthCenter)
        drawCircle(
            Brush.radialGradient(
                listOf(Color(0xFF4C9EEB).copy(alpha = earthAlpha), Color(0xFF1B5D9E).copy(alpha = earthAlpha), Color(0xFF0B2C57).copy(alpha = earthAlpha)),
                Offset(earthCenter.x - earthR * 0.2f, earthCenter.y - earthR * 0.3f), earthR * 1.2f
            ),
            earthR, earthCenter
        )
    }

    // 5) 目的地星球/空间站逼近（离屏图层整体 alpha 平滑渐入，绝不凭空跳出）
    if (p >= 0.16f) {
        val destAlpha = smoothstep(0.16f, 0.30f, p)
        val approach = smoothstep(0.16f, 1f, p)
        val sizeCurve = approach.toDouble().pow(1.85).toFloat()
        val destCenter: Offset
        val rad: Float
        if (externalView) {
            // 舱外跟拍不套用舷窗左右偏置：目标居中偏上，大小有上限，避免后期盖过下方伴飞的实体火箭
            destCenter = Offset(cx, h * DockingGeometry.voyageExternalDestCenterYFrac(p))
            rad = 6.dp.toPx() + (min(w, h) * 0.20f) * sizeCurve
        } else {
            when (seat.viewKind) {
                AstroCatalog.ViewKind.STARBOARD_WINDOW -> { destCenter = Offset(w * 0.38f, h * 0.40f); rad = (6.dp.toPx() + (min(w, h) * 0.23f) * sizeCurve) }
                AstroCatalog.ViewKind.PORT_WINDOW -> { destCenter = Offset(w * 0.62f, h * 0.40f); rad = (6.dp.toPx() + (min(w, h) * 0.23f) * sizeCurve) }
                AstroCatalog.ViewKind.QUIET_POD -> { destCenter = Offset(w * 0.5f, h * 0.31f); rad = (5.dp.toPx() + (min(w, h) * 0.17f) * sizeCurve) }
                else -> { destCenter = Offset(w * 0.5f, h * 0.38f); rad = (6.dp.toPx() + (min(w, h) * 0.23f) * sizeCurve) }
            }
        }
        val destDrawBox = if (externalView) min(w, h) * DockingGeometry.voyageExternalDestBoxFrac(p) else rad * 2.5f
        val nc = drawContext.canvas.nativeCanvas
        val layerPaint = Paint().apply { alpha = (destAlpha * 255).toInt().coerceIn(0, 255) }
        val layerId = nc.saveLayer(0f, 0f, w, h, layerPaint)
        val drewDestTex = drawTextureCentered(destTex, destCenter.x, destCenter.y, destDrawBox, destDrawBox, alpha = 1f)
        if (!drewDestTex) {
            when (dest.kind) {
                AstroCatalog.DestKind.SPACE_STATION -> drawStationModel(dest, destCenter, max(rad, 8.dp.toPx()), t)
                AstroCatalog.DestKind.GALACTIC_CORE -> drawBlackHole(destCenter, max(rad, 8.dp.toPx()), t)
                AstroCatalog.DestKind.STAR_SYSTEM -> drawStarTarget(dest, destCenter, max(rad, 8.dp.toPx()), t)
                else -> drawPlanetBody(dest, destCenter, max(rad, 8.dp.toPx()), t)
            }
        }
        nc.restoreToCount(layerId)
    }

    // 6) 主火箭 / 尾舱喷管：外部跟拍视角在入轨段平滑拉远并 alpha 渐隐，不再 p<0.26 硬切消失
    val thrustRamp = maxOf(com.zhaoxi.app.rocket.RocketLiftoffPhysics.throttle01(liftSec), smoothstep(0f, 0.012f, p)) // 点火后推力按真实秒数爬升（压台期尾焰增大但推力未过重力）
    val maxQThrottle = 1f - 0.22f * sin(smoothstep(0.06f, 0.14f, p) * PI.toFloat()) // Max-Q 节流连续凹口
    val cutoffDip = 1f - 0.55f * smoothstep(0.175f, 0.20f, p) * (1f - smoothstep(0.20f, 0.25f, p)) // 一级分离短暂节流后恢复
    val throttle = (0.35f + 0.65f * thrustRamp) * maxQThrottle * cutoffDip
    val vacuumExpand = 1f + smoothstep(0.17f, 0.27f, p) * 1.15f // 真空中羽流膨胀变宽

    if (seat.viewKind == AstroCatalog.ViewKind.ENGINE_AFT) {
        val nozY = h * 0.72f
        val count = model.engineCount.coerceIn(1, 5)
        val spacing = (w * 0.26f) / max(1, count - 1).coerceAtLeast(1)
        for (i in 0 until count) {
            val dx = if (count == 1) 0f else (i - (count - 1) / 2f) * (spacing * 1.5f)
            drawEngineNozzle(Offset(cx + dx, nozY), w * 0.05f)
            drawPlume(
                Offset(cx + dx, nozY + 8f), w * 0.058f * vacuumExpand.coerceAtMost(1.5f),
                h * 0.38f * throttle * (0.92f + 0.08f * sin(t * 47f + i)), t, density,
                Color(model.plumeColorArgb), alpha = 0.95f
            )
        }
    } else {
        val extAlpha = if (externalView) 1f else (1f - smoothstep(0.24f, 0.34f, p))
        if (extAlpha > 0.01f) {
            val scaleR = 1f - smoothstep(0.02f, 0.34f, p) * (if (externalView) 0.20f else 0.36f)
            val extLateScale = if (externalView) (DockingGeometry.voyageExternalBodyHFrac(p) / 0.56f) else 1f
            val bodyH = h * (if (externalView) 0.56f else 0.30f) * model.lengthRatio * scaleR * extLateScale
            val bodyW = w * (if (externalView) 0.14f else 0.105f) * scaleR
            drawRocketWithModel(
                rocketCx, baseRocketY, bodyW, bodyH, (tel.rollDeg * 0.28f + sin(t * 0.9f) * 1.2f).coerceIn(-9f, 9f) * (1f - com.zhaoxi.app.rocket.RocketLiftoffPhysics.riseProgress(liftSec)),
                p, t, density, model, extAlpha, throttle, vacuumExpand, hullTex = hullTex, boosterTex = boosterTex
            )
            // 发射台约束锁扣：压台期抱住箭体尾部两侧，推力越限后向外摆开（2.4–3.2s）
            if (extAlpha > 0.2f && liftSec < 22f) {
                val openF = com.zhaoxi.app.rocket.RocketLiftoffPhysics.clampOpenFraction(liftSec)
                val clampAlpha = extAlpha * (1f - smoothstep(6f, 16f, liftSec))
                for (side in listOf(-1f, 1f)) {
                    val hX = rocketCx + side * (bodyW * 1.05f)
                    val hY = groundY - 3.dp.toPx()
                    val armL = bodyW * 1.05f
                    val closedX = hX - side * armL
                    val closedY = hY - bodyH * 0.07f
                    val openX = hX + side * armL * 0.95f
                    val openY = hY - armL * 0.38f
                    val curX = closedX + (openX - closedX) * openF
                    val curY = closedY + (openY - closedY) * openF
                    drawLine(Color(0xFFEF4444).copy(alpha = clampAlpha), Offset(hX, hY), Offset(curX, curY), strokeWidth = 5.5f * density, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                    drawCircle(Color(0xFFCBD5E1).copy(alpha = clampAlpha), 3.2f * density, Offset(hX, hY))
                    drawCircle(Color(0xFFFFB4A2).copy(alpha = clampAlpha), 2.6f * density, Offset(curX, curY))
                }
            }
        }
        // 发射台蒸汽与水冷降温白雾：压台推力爬升期大团横向翻滚（真实火箭点火先喷大量水雾与浓烟），离台后随高度消散
        if (p < 0.12f) {
            val holdBoost = if (liftSec < 6f) 0.45f * (1f - (liftSec / 6f).coerceIn(0f, 1f) * 0.3f) else 0f
            val smokeAlpha = ((1f - smoothstep(0.03f, 0.12f, p)) * 0.34f + holdBoost * (1f - smoothstep(4f, 14f, liftSec))).coerceAtMost(0.78f)
            val gY = groundY - 2.dp.toPx()
            for (i in 0 until 48) {
                val phase = ((t * 0.72f + i * 0.071f) % 1f)
                val side = if (i % 2 == 0) -1f else 1f
                val ox = rocketCx + side * (w * 0.04f + phase * w * 0.46f)
                val oy = gY - phase * h * 0.07f - (i % 4) * 2.5f
                val puffR = (9f + phase * 30f) * density
                drawCircle(Color(0xFFF1F5F9).copy(alpha = (1f - phase) * smokeAlpha), puffR, Offset(ox, oy))
            }
        }
    }

    // 6.5) 舷窗内远景伴飞线稿仅属于「舱内视角」（舱外跟拍已绘制真实模型，绝不叠加多余的外壳线稿）
    if (seat.viewKind != AstroCatalog.ViewKind.ENGINE_AFT && !externalView) {
        val outAlpha = smoothstep(0.30f, 0.46f, p) * 0.24f
        if (outAlpha > 0.005f) {
            val ocX = w * (0.68f + sin(t * 0.4f) * 0.04f)
            val ocY = h * (0.30f + cos(t * 0.35f) * 0.03f)
            val oH = min(w, h) * 0.13f
            val oW = oH * 0.34f
            val outline = Path().apply {
                moveTo(ocX, ocY - oH * 0.5f)
                lineTo(ocX + oW * 0.45f, ocY - oH * 0.22f)
                lineTo(ocX + oW * 0.5f, ocY + oH * 0.38f)
                lineTo(ocX + oW * 0.85f, ocY + oH * 0.5f)
                lineTo(ocX - oW * 0.85f, ocY + oH * 0.5f)
                lineTo(ocX - oW * 0.5f, ocY + oH * 0.38f)
                lineTo(ocX - oW * 0.45f, ocY - oH * 0.22f)
                close()
            }
            drawPath(outline, Color(0xFF7DD3FC).copy(alpha = outAlpha), style = Stroke(width = 1.4f * density))
        }
    }

    // 7) 舱内前景遮罩（5 种舱位视角）+ 宇航员形象
    if (!externalView) {
    drawCabinInterior(seat, tel, t, density, paused, p)
} else {
    drawRoundRect(Color(0x880B1428), topLeft = Offset(w * 0.03f, h - 106.dp.toPx()), size = Size(w * 0.24f, 96.dp.toPx()), cornerRadius = CornerRadius(18f * density))
    drawAstronautBuddy(w, h, t, density, paused, p, 22.dp.toPx(), customAx = w * 0.14f, customAyBottom = h - 18.dp.toPx())
}
}

/**
 * 自研多型号火箭矢量模型：配色/助推器数/喷管数/长度比/栅格翼全部由 model 决定；
 * 分离物理：助推器二次加速外抛下落旋转并渐隐，整流罩左右两瓣各自向两侧旋飞露出金 MLI 载荷舱，全程无硬切。
 */
private fun DrawScope.drawRocketWithModel(
    cx: Float, centerY: Float, bodyW: Float, bodyH: Float, tiltDeg: Float,
    p: Float, t: Float, density: Float, model: AstroCatalog.RocketModel, alpha: Float, throttle: Float, vacuumExpand: Float,
    hullTex: ImageBitmap? = null, boosterTex: ImageBitmap? = null
) {
    val bodyCol = Color(model.bodyColorArgb)
    val accentCol = Color(model.accentColorArgb)
    val topY = centerY - bodyH / 2
    val botY = centerY + bodyH / 2
    val mainBottomY = botY - bodyW * 0.18f

    rotate(degrees = tiltDeg, pivot = Offset(cx, centerY)) {
        if (hullTex != null) {
            // 裁剪透明留白后的高清模型：助推器无重叠排布 + 分离外抛渐隐 + 节流尾焰，芯级原比例放大
            val sepU = ((p - 0.09f) / 0.085f).coerceIn(0f, 1f)
            val sepAcc = sepU * (0.45f + 0.55f * sepU)
            val boosterAlpha = (1f - smoothstep(0.55f, 1f, sepU)) * alpha
            val coreH = bodyH * 1.10f
            val hBox = srcBoxOf(hullTex, 140, 610)
            val bBox = srcBoxOf(boosterTex, 64, 444)
            drawFullRocketStack(
                model = model, boosterCount = model.boosterCount,
                hullTex = hullTex, boosterTex = boosterTex, plumeTex = null,
                cx = cx, bottomY = centerY + coreH / 2f,
                maxStackW = maxOf(coreH * hBox.width.toFloat() / hBox.height.toFloat() * 6f, bodyW * 5f), maxCoreH = coreH,
                plumeH = coreH * 0.55f * throttle * (0.94f + 0.06f * sin(t * 53f)), tSec = t,
                alpha = alpha, boosterAlpha = boosterAlpha,
                boosterSpreadX = sepAcc * bodyW * 4.2f, boosterDropY = sepAcc * bodyH * 3.0f
            )
        } else {
        // 1) 助推器（按型号 0/2/4 枚；p=0.13 起连续二次加速分离）
        val boosterOffsets = when (model.boosterCount) {
            0 -> emptyList()
            2 -> listOf(-1f, 1f)
            6 -> listOf(-2.35f, -1.45f, -0.65f, 0.65f, 1.45f, 2.35f)
            else -> listOf(-1.55f, -0.85f, 0.85f, 1.55f)
        }
        val sepU = ((p - 0.09f) / 0.085f).coerceIn(0f, 1f)
        val sepAcc = sepU * (0.45f + 0.55f * sepU)
        val boosterAlpha = (1f - smoothstep(0.55f, 1f, sepU)) * alpha
        for (bIdx in boosterOffsets.indices) {
            if (boosterAlpha <= 0.01f) continue
            val s = boosterOffsets[bIdx]
            val sideSign = if (s < 0) -1f else 1f
            val spread = sepAcc * bodyW * (if (boosterOffsets.size > 2) 4.6f else 6.0f)
            val bx = cx + s * (bodyW * 0.66f) + sideSign * spread
            val by = centerY + bodyH * 0.04f + sepAcc * bodyH * 3.0f
            val bW = bodyW * (if (boosterOffsets.size >= 6) 0.20f else if (boosterOffsets.size > 2) 0.28f else 0.36f)
            val bH = bodyH * 0.74f
            rotate(degrees = sideSign * sepAcc * 42f, pivot = Offset(bx, by)) {
                // 助推器尾焰（分离前亮、分离后迅速熄灭）
                val bPlume = (1f - smoothstep(0f, 0.28f, sepU)) * throttle * alpha
                if (bPlume > 0.02f) {
                    drawPlume(Offset(bx, by + bH * 0.45f), bW * 0.42f, bodyH * 0.28f * bPlume, t + bIdx, density, Color(model.plumeColorArgb), alpha = bPlume * 0.85f)
                }
                val drewBoosterTex = drawTextureKeepAspect(boosterTex, bx, by, bW * 1.6f, bH * 1.02f, alpha = boosterAlpha) != null
                if (!drewBoosterTex) {
                    drawRoundRect(bodyCol, topLeft = Offset(bx - bW / 2, by - bH * 0.44f), size = Size(bW, bH * 0.88f), cornerRadius = CornerRadius(bW * 0.25f))
                    drawPath(Path().apply {
                        moveTo(bx, by - bH * 0.54f)
                        lineTo(bx - bW / 2, by - bH * 0.40f)
                        lineTo(bx + bW / 2, by - bH * 0.40f)
                        close()
                    }, bodyCol.darken(0.12f))
                    drawRect(accentCol, topLeft = Offset(bx - bW / 2, by - bH * 0.12f), size = Size(bW, bH * 0.07f))
                    drawEngineNozzle(Offset(bx, by + bH * 0.44f), bW * 0.36f)
                }
            }
        }

        // 2) 主箭体：优先读取独立火箭本体 PNG 贴图（保持比例，分离前完整箭体；分离后取下段配合载荷露出）
        if (hullTex != null) {
            val hullH = bodyH * 1.06f
            val hullW = hullH * (hullTex.width.toFloat() / hullTex.height.toFloat())
            if (p < 0.125f) {
                drawTextureKeepAspect(hullTex, cx, centerY - bodyH * 0.02f, hullW, hullH, alpha = alpha)
            } else {
                val srcTop = (hullTex.height * 0.25f).roundToInt().coerceIn(0, hullTex.height - 2)
                val srcH = (hullTex.height - srcTop).coerceAtLeast(1)
                val dstTop = topY + bodyW * 0.42f
                val dstH = (mainBottomY - dstTop).coerceAtLeast(2f)
                drawImage(
                    image = hullTex,
                    srcOffset = IntOffset(0, srcTop),
                    srcSize = IntSize(hullTex.width, srcH),
                    dstOffset = IntOffset((cx - hullW * 0.38f).roundToInt(), dstTop.roundToInt()),
                    dstSize = IntSize((hullW * 0.76f).roundToInt().coerceAtLeast(2), dstH.roundToInt()),
                    alpha = alpha
                )
            }
        } else {
            // 2) 主箭体圆柱 + 高光阴影渐变 + 型号环带涂装
            val bodyLeft = cx - bodyW * 0.40f
            val bodyWReal = bodyW * 0.80f
            drawRoundRect(
                Brush.horizontalGradient(listOf(bodyCol.darken(0.22f), bodyCol.lighten(0.12f), bodyCol.darken(0.30f)), bodyLeft, bodyLeft + bodyWReal),
                topLeft = Offset(bodyLeft, topY + bodyW * 0.45f), size = Size(bodyWReal, mainBottomY - (topY + bodyW * 0.45f)),
                cornerRadius = CornerRadius(bodyW * 0.12f)
            )
            drawRect(accentCol, topLeft = Offset(bodyLeft, centerY - bodyH * 0.05f), size = Size(bodyWReal, bodyH * 0.055f))
            drawRect(accentCol, topLeft = Offset(bodyLeft, centerY + bodyH * 0.14f), size = Size(bodyWReal, bodyH * 0.028f))

            // 栅格翼（助推分离前展开一点：随 p 平滑外摆）
            if (model.gridFins) {
                val finU = smoothstep(0.145f, 0.18f, p)
                for (s in listOf(-1f, 1f)) {
                    val fx = cx + s * bodyW * 0.42f
                    val fy = topY + bodyW * 0.62f
                    drawRect(
                        Color(0xFF64748B), topLeft = Offset(if (s < 0) fx - bodyW * (0.12f + finU * 0.14f) else fx, fy),
                        size = Size(bodyW * (0.12f + finU * 0.14f), bodyW * 0.16f)
                    )
                }
            }

            // 尾翼（青鸾/流萤等有机翼型差异）
            drawPath(Path().apply {
                moveTo(cx - bodyW * 0.40f, botY - bodyH * 0.13f)
                lineTo(cx - bodyW * 0.64f, botY - bodyH * 0.01f)
                lineTo(cx - bodyW * 0.40f, mainBottomY)
                close()
            }, bodyCol.darken(0.18f))
            drawPath(Path().apply {
                moveTo(cx + bodyW * 0.40f, botY - bodyH * 0.13f)
                lineTo(cx + bodyW * 0.64f, botY - bodyH * 0.01f)
                lineTo(cx + bodyW * 0.40f, mainBottomY)
                close()
            }, bodyCol.darken(0.18f))
        }

        if (hullTex == null) {
// 3) 金色 MLI 载荷舱（整流罩下常驻绘制，被抛离后自然露出；贴图模式在未分离阶段由贴图头锥遮盖故暂不绘）
        val drawInternalPayload = hullTex == null || p >= 0.125f
        if (drawInternalPayload) {
        val payW = bodyW * 0.62f
        val payTop = topY + bodyW * 0.10f
        drawPath(Path().apply {
            moveTo(cx, payTop)
            lineTo(cx + payW * 0.5f, topY + bodyW * 0.42f)
            lineTo(cx - payW * 0.5f, topY + bodyW * 0.42f)
            close()
        }, Color(0xFFEAB308))
        drawRect(Color(0xFFFDE047), topLeft = Offset(cx - payW * 0.3f, topY + bodyW * 0.32f), size = Size(payW * 0.6f, bodyW * 0.06f))

        }
        // 4) 双瓣整流罩（或星舰一体尖头）：p=0.16 起左右两瓣连续外抛旋飞并渐隐
        val fairU = ((p - 0.125f) / 0.085f).coerceIn(0f, 1f)
        val fairEased = fairU * (0.4f + 0.6f * fairU)
        val fairAlpha = (1f - smoothstep(0.35f, 1f, fairU)) * alpha
        if (fairAlpha > 0.01f && (hullTex == null || p >= 0.125f)) {
            for (s in listOf(-1f, 1f)) {
                // 左右两瓣沿中线镜像：负侧画左半、正侧画右半（各自独立位移旋转）
                val dx = s * fairEased * bodyW * 4.5f
                val dy = -fairEased * bodyH * 0.75f + fairEased * fairEased * bodyH * 1.2f
                translate(dx, dy) {
                    rotate(degrees = s * fairEased * 46f, pivot = Offset(cx, topY + bodyW * 0.3f)) {
                    // 半瓣只画本侧曲线
                    val sideHalf = Path().apply {
                        moveTo(cx, topY - bodyW * 0.06f)
                        cubicTo(cx + s * bodyW * 0.22f, topY + bodyW * 0.14f, cx + s * bodyW * 0.40f, topY + bodyW * 0.28f, cx + s * bodyW * 0.40f, topY + bodyW * 0.44f)
                        lineTo(cx, topY + bodyW * 0.44f)
                        close()
                    }
                    drawPath(sideHalf, bodyCol.copy(alpha = fairAlpha))
                    drawLine(accentCol.copy(alpha = fairAlpha), Offset(cx + s * bodyW * 0.2f, topY + bodyW * 0.2f), Offset(cx + s * bodyW * 0.3f, topY + bodyW * 0.42f), strokeWidth = 1.5f)
                    }
                }
            }
        }

        // 5) 发动机喷管组（按型号 engineCount）与连续主尾焰
        val ec = model.engineCount.coerceIn(1, 5)
        val span = bodyW * 0.56f
        if (hullTex == null) {
            for (i in 0 until ec) {
                val nx = if (ec == 1) cx else cx - span / 2 + span * (i.toFloat() / (ec - 1))
                drawEngineNozzle(Offset(nx, mainBottomY), bodyW * (0.16f / (if (ec >= 5) 1.4f else 1f)))
            }
        }
        drawPlume(
            Offset(cx, mainBottomY + bodyW * 0.06f), bodyW * 0.46f * vacuumExpand,
            bodyH * 0.56f * throttle * (0.94f + 0.06f * sin(t * 53f)), t, density,
            Color(model.plumeColorArgb), alpha = alpha
        )
        }
        }
    }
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

/** 火箭尾焰：可调色温外羽流 + 蓝白内焰 + 马赫环激波菱形，alpha 可调用于助推器分离渐隐。 */
private fun DrawScope.drawPlume(topCenter: Offset, halfW: Float, length: Float, t: Float, density: Float, tint: Color = Color(0xFFFF7043), alpha: Float = 1f) {
    if (alpha <= 0.01f || length <= 1f) return
    val flicker = 1f + 0.06f * sin(t * 61f) + 0.04f * cos(t * 93f)
    val len = length * flicker
    drawPath(Path().apply {
        moveTo(topCenter.x - halfW * 0.85f, topCenter.y)
        quadraticBezierTo(topCenter.x - halfW * 1.1f, topCenter.y + len * 0.35f, topCenter.x, topCenter.y + len)
        quadraticBezierTo(topCenter.x + halfW * 1.1f, topCenter.y + len * 0.35f, topCenter.x + halfW * 0.85f, topCenter.y)
        close()
    }, Brush.verticalGradient(listOf(Color(0xFFFFF3E0).copy(alpha = 0.95f * alpha), tint.copy(alpha = 0.80f * alpha), tint.copy(alpha = 0f)), topCenter.y, topCenter.y + len))
    drawPath(Path().apply {
        moveTo(topCenter.x - halfW * 0.52f, topCenter.y)
        quadraticBezierTo(topCenter.x, topCenter.y + len * 0.5f, topCenter.x + halfW * 0.52f, topCenter.y)
        close()
    }, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.95f * alpha), Color(0x99BAE6FD).copy(alpha = 0.7f * alpha), Color(0x00BAE6FD)), topCenter.y, topCenter.y + len * 0.6f))
    for (i in 0 until 6) {
        val cy = topCenter.y + len * (0.08f + i * 0.13f)
        val w = halfW * (0.42f - i * 0.05f)
        if (w <= 0f) continue
        drawPath(Path().apply {
            moveTo(topCenter.x, cy - w * 0.9f)
            lineTo(topCenter.x + w, cy)
            lineTo(topCenter.x, cy + w * 0.9f)
            lineTo(topCenter.x - w, cy)
            close()
        }, Color(0xBFFFFFFF).copy(alpha = 0.75f * alpha))
    }
}

private fun DrawScope.drawPlanetBody(dest: AstroCatalog.Destination, c: Offset, r: Float, t: Float) {
    val base = Color(dest.colorArgb)
    if (dest.id != "moon_mare") drawCircle(base.copy(alpha = 0.18f), r * 1.12f, c)
    drawCircle(Brush.radialGradient(listOf(base.lighten(0.22f), base, base.darken(0.55f)), Offset(c.x - r * 0.3f, c.y - r * 0.3f), r * 1.4f), r, c)
    when (dest.id) {
        "mars_utyopia" -> {
            drawCircle(Color(0x66A6341B), r * 0.24f, Offset(c.x - r * 0.3f, c.y - r * 0.15f))
            drawCircle(Color(0x55B43F24), r * 0.18f, Offset(c.x + r * 0.3f, c.y + r * 0.22f))
            drawCircle(Color(0xCCFFFFFF), r * 0.22f, Offset(c.x, c.y - r * 0.86f))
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
            for (i in -3..3) drawLine(Color(0x33FFFFFF), Offset(c.x - r * 0.8f, c.y + i * r * 0.22f), Offset(c.x + r * 0.8f, c.y + (i * 0.22f - 0.06f) * r), strokeWidth = r * 0.06f)
        }
        "europa" -> {
            for (i in 0 until 7) {
                val a = i * 0.9f + t * 0.02f
                drawLine(Color(0x884A6B8A), Offset((c.x + cos(a) * r).toFloat(), (c.y + sin(a) * r).toFloat()), Offset((c.x - cos(a) * r * 0.6f).toFloat(), (c.y - sin(a + 0.5f) * r * 0.7f).toFloat()), strokeWidth = 2f)
            }
        }
        "saturn_ring" -> drawOvalRing(c, r)
        else -> {}
    }
}

private fun Color.lighten(f: Float): Color = Color(red + (1 - red) * f, green + (1 - green) * f, blue + (1 - blue) * f, alpha)
private fun Color.darken(f: Float): Color = Color(red * (1 - f), green * (1 - f), blue * (1 - f), alpha)

private fun DrawScope.drawOvalRing(c: Offset, r: Float) {
    drawOval(Color(0x99D6C28B), topLeft = Offset(c.x - r * 2.1f, c.y - r * 0.48f), size = Size(r * 4.2f, r * 0.96f), style = Stroke(width = r * 0.16f))
    drawOval(Color(0x665E4D2E), topLeft = Offset(c.x - r * 2.35f, c.y - r * 0.56f), size = Size(r * 4.7f, r * 1.12f), style = Stroke(width = r * 0.08f))
}

private fun DrawScope.drawStationModel(dest: AstroCatalog.Destination, c: Offset, r: Float, t: Float) {
    val bodyCol = Color(0xFFE2E8F0)
    val solarCol = Color(0xFF1E40AF)
    val solarEdge = Color(0xFF93C5FD)
    if (dest.id == "tianhe") {
        val armLen = r * 1.6f
        drawRoundRect(bodyCol, topLeft = Offset(c.x - armLen, c.y - r * 0.16f), size = Size(armLen * 2, r * 0.32f), cornerRadius = CornerRadius(r * 0.12f))
        for (s in listOf(-1f, 1f)) {
            for (wing in listOf(-1f, 1f)) {
                val wx = if (s < 0) c.x - armLen * 0.92f else c.x + armLen * 0.55f
                val wy = c.y + wing * (r * 0.22f) + (if (wing > 0) r * 0.28f else -r * 0.78f)
                drawRect(solarCol, topLeft = Offset(wx, wy), size = Size(r * 0.38f, r * 0.5f))
                drawRect(solarEdge, topLeft = Offset(wx, wy), size = Size(r * 0.38f, r * 0.5f), style = Stroke(width = 1f))
            }
        }
        drawRoundRect(bodyCol, topLeft = Offset(c.x - r * 0.18f, c.y - r * 1.15f), size = Size(r * 0.36f, r * 1.8f), cornerRadius = CornerRadius(r * 0.14f))
        drawCircle(Color(0xFF94A3B8), r * 0.24f, Offset(c.x, c.y + r * 0.75f))
        drawLine(Color(0xFFCBD5E1), Offset(c.x, c.y - r * 0.2f), Offset(c.x + r * 0.85f, c.y - r * 0.5f), strokeWidth = 2f * (r / 40f).coerceAtLeast(0.5f))
    } else {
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
        drawRoundRect(bodyCol, topLeft = Offset(c.x - r * 0.24f, c.y - r * 0.95f), size = Size(r * 0.48f, r * 1.8f), cornerRadius = CornerRadius(r * 0.2f))
    }
}

private fun DrawScope.drawStarTarget(dest: AstroCatalog.Destination, c: Offset, r: Float, t: Float) {
    val base = Color(dest.colorArgb)
    drawCircle(Brush.radialGradient(listOf(Color.White, base, base.copy(alpha = 0.25f), Color.Transparent), c, r * 2.2f), r * 2.2f, c)
    drawCircle(base.lighten(0.3f), r * 0.9f, c)
    val ray = r * 3.2f
    drawLine(base.copy(alpha = 0.55f), Offset(c.x - ray, c.y), Offset(c.x + ray, c.y), strokeWidth = 2f)
    drawLine(base.copy(alpha = 0.55f), Offset(c.x, c.y - ray), Offset(c.x, c.y + ray), strokeWidth = 2f)
    if (dest.id == "sirius_orbital") {
        drawCircle(Color(0x88B3E5FC), r * 0.9f, c, style = Stroke(width = 1.2f))
        drawCircle(Color.White, r * 0.14f, Offset(c.x + r * 0.85f, c.y + r * 0.25f))
    } else {
        val pr = r * 0.32f
        val px = c.x + r * 2.2f
        val py = c.y + r * 0.6f
        drawCircle(Color(0xFF475569), pr, Offset(px, py))
        drawCircle(base.copy(alpha = 0.45f), pr, Offset(px, py), style = Stroke(width = 1.6f))
    }
}

private fun DrawScope.drawBlackHole(c: Offset, r: Float, t: Float) {
    drawOval(Brush.radialGradient(listOf(Color(0x00FF9800), Color(0xAAFF8F00), Color(0xFFFFD54F), Color(0x00FF9800)), c, r * 2.8f), topLeft = Offset(c.x - r * 2.8f, c.y - r * 0.95f), size = Size(r * 5.6f, r * 1.9f))
    drawCircle(Color(0xFFFFF3E0), r * 1.18f, c, style = Stroke(width = r * 0.12f))
    drawCircle(Color(0xFF01040A), r * 1.05f, c)
    drawOval(Color(0xFFFFC857), topLeft = Offset(c.x - r * 2.2f, c.y - r * 0.42f), size = Size(r * 4.4f, r * 0.84f), style = Stroke(width = r * 0.12f))
    drawCircle(Color(0xFF01040A), r * 0.96f, c)
}

private fun DrawScope.drawAstronautBuddy(
    w: Float, h: Float, t: Float, density: Float, paused: Boolean, progress: Float, plateH: Float,
    customAx: Float? = null, customAyBottom: Float? = null
) {
run {
        val segT = ((t % 12f) + 12f) % 12f
        val celebrating = progress > 0.84f
        val waving = celebrating || segT < 4f
        val tabletMode = !celebrating && segT >= 4f && segT < 8f
        val sc = (min(w, h) / 300.dp.toPx()).coerceIn(0.88f, 1.32f)
        val ax = customAx ?: (w * 0.135f)
        val ayBottom = customAyBottom ?: (h - plateH * 2.18f)
        val bobAmp = (if (celebrating) 3.8f else 2.6f) * density
        val bob = sin(t * 2.15f) * bobAmp
        val swayDeg = sin(t * 1.25f) * (if (celebrating) 7f else 4.8f)
        val suitW = 38.dp.toPx() * sc
        val torsoH = 38.dp.toPx() * sc
        val headR = suitW * 0.42f

        fun limb(x1: Float, y1: Float, x2: Float, y2: Float, wPx: Float, col: Color) {
            drawLine(col, Offset(x1, y1), Offset(x2, y2), strokeWidth = wPx, cap = androidx.compose.ui.graphics.StrokeCap.Round)
        }
        fun polar(x: Float, y: Float, deg: Float, len: Float): Offset {
            val r = Math.toRadians(deg.toDouble())
            return Offset((x + kotlin.math.cos(r) * len).toFloat(), (y + kotlin.math.sin(r) * len).toFloat())
        }

        rotate(degrees = swayDeg, pivot = Offset(ax, ayBottom + bob)) {
            val baseY = ayBottom + bob
            val torsoTop = baseY - torsoH - 6.dp.toPx() * sc

            // 1) 生命维持背包与背部管线
            drawRoundRect(Color(0xFF94A3B8), topLeft = Offset(ax - suitW * 0.56f, torsoTop - 2f), size = Size(suitW * 1.12f, torsoH * 0.96f), cornerRadius = CornerRadius(9f * sc))
            drawRoundRect(Color(0xFF64748B), topLeft = Offset(ax - suitW * 0.62f, torsoTop + torsoH * 0.1f), size = Size(suitW * 0.12f, torsoH * 0.55f), cornerRadius = CornerRadius(4f))

            // 2) 双腿微漂浮屈膝（脚尖离地轻晃）
            val legW = suitW * 0.28f
            for (side in listOf(-1f, 1f)) {
                val hipX = ax + side * suitW * 0.22f
                val hipY = baseY - torsoH * 0.18f
                val kneeAng = 92f + side * 7f + sin(t * 2.4f + side) * 6f
                val knee = polar(hipX, hipY, kneeAng, suitW * 0.28f)
                val ankle = polar(knee.x, knee.y, 78f + side * 12f + sin(t * 2.9f + side) * 7f, suitW * 0.24f)
                limb(hipX, hipY, knee.x, knee.y, legW, Color(0xFFE2E8F0))
                limb(knee.x, knee.y, ankle.x, ankle.y, legW * 0.92f, Color(0xFFCBD5E1))
                drawCircle(Color(0xFF64748B), legW * 0.56f, ankle)
            }

            // 3) 躯干宇航服
            drawRoundRect(Color(0xFFF1F5F9), topLeft = Offset(ax - suitW * 0.47f, torsoTop), size = Size(suitW * 0.94f, torsoH), cornerRadius = CornerRadius(12f * sc))
            drawRoundRect(Color(0xFFE2E8F0), topLeft = Offset(ax + suitW * 0.12f, torsoTop + 2f), size = Size(suitW * 0.33f, torsoH - 4f), cornerRadius = CornerRadius(9f * sc))
            // 肩部任务徽标贴
            drawRoundRect(Color(0xFF1D4ED8), topLeft = Offset(ax - suitW * 0.40f, torsoTop + suitW * 0.10f), size = Size(suitW * 0.20f, suitW * 0.13f), cornerRadius = CornerRadius(2f))

            // 4) 左臂（屏幕左侧）
            val lSh = Offset(ax - suitW * 0.44f, torsoTop + suitW * 0.16f)
            val armW = suitW * 0.24f
            if (tabletMode) {
                // 左手托举发光平板
                val lEl = polar(lSh.x, lSh.y, 128f, suitW * 0.30f)
                val lHand = Offset(ax - suitW * 0.06f, torsoTop + torsoH * 0.62f)
                limb(lSh.x, lSh.y, lEl.x, lEl.y, armW, Color(0xFFCBD5E1))
                limb(lEl.x, lEl.y, lHand.x, lHand.y, armW * 0.9f, Color(0xFFE2E8F0))
                drawCircle(Color(0xFF94A3B8), armW * 0.52f, lHand)
            } else {
                val lAng1 = 104f + sin(t * 2.0f) * 9f
                val lEl = polar(lSh.x, lSh.y, lAng1, suitW * 0.31f)
                val lHand = polar(lEl.x, lEl.y, 70f + sin(t * 2.5f + 1f) * 12f, suitW * 0.27f)
                limb(lSh.x, lSh.y, lEl.x, lEl.y, armW, Color(0xFFCBD5E1))
                limb(lEl.x, lEl.y, lHand.x, lHand.y, armW * 0.9f, Color(0xFFE2E8F0))
                drawCircle(Color(0xFF94A3B8), armW * 0.52f, lHand)
            }

            // 5) 右臂（屏幕右侧：挥手 / 点平板 / 竖大拇指）
            val rSh = Offset(ax + suitW * 0.44f, torsoTop + suitW * 0.16f)
            if (waving) {
                val rEl = polar(rSh.x, rSh.y, -42f + sin(t * 5.5f) * 8f, suitW * 0.32f)
                val waveA = -92f + sin(t * (if (celebrating) 9.5f else 7.5f)) * 30f
                val rHand = polar(rEl.x, rEl.y, waveA, suitW * 0.28f)
                limb(rSh.x, rSh.y, rEl.x, rEl.y, armW, Color(0xFFCBD5E1))
                limb(rEl.x, rEl.y, rHand.x, rHand.y, armW * 0.9f, Color(0xFFE2E8F0))
                drawCircle(Color(0xFFF8FAFC), armW * 0.56f, rHand)
                // 张开的手掌指缝动势线
                for (k in -1..1) {
                    val fEnd = polar(rHand.x, rHand.y, waveA + k * 22f, armW * 0.72f)
                    drawLine(Color(0xFFCBD5E1), rHand, fEnd, strokeWidth = 1.4f * density)
                }
            } else if (tabletMode) {
                val tapTarget = Offset(ax + suitW * 0.18f + sin(t * 11f) * 1.5.dp.toPx() * sc, torsoTop + torsoH * 0.50f + cos(t * 11f) * 1.5.dp.toPx() * sc)
                val rEl = polar(rSh.x, rSh.y, 112f, suitW * 0.29f)
                val ddx = (tapTarget.x - rEl.x).toDouble(); val ddy = (tapTarget.y - rEl.y).toDouble()
                val a2 = Math.toDegrees(kotlin.math.atan2(ddy, ddx)).toFloat()
                val rHand = polar(rEl.x, rEl.y, a2, suitW * 0.27f)
                limb(rSh.x, rSh.y, rEl.x, rEl.y, armW, Color(0xFFCBD5E1))
                limb(rEl.x, rEl.y, rHand.x, rHand.y, armW * 0.9f, Color(0xFFE2E8F0))
                drawCircle(Color(0xFF94A3B8), armW * 0.52f, rHand)
            } else {
                // 失重伸懒腰 + 竖大拇指
                val rEl = polar(rSh.x, rSh.y, -36f + sin(t * 2.6f) * 9f, suitW * 0.32f)
                val rHand = polar(rEl.x, rEl.y, -88f, suitW * 0.25f)
                limb(rSh.x, rSh.y, rEl.x, rEl.y, armW, Color(0xFFCBD5E1))
                limb(rEl.x, rEl.y, rHand.x, rHand.y, armW * 0.9f, Color(0xFFE2E8F0))
                drawCircle(Color(0xFFF8FAFC), armW * 0.55f, rHand)
                drawRoundRect(Color(0xFFF8FAFC), topLeft = Offset(rHand.x - 2f * density, rHand.y - armW * 0.85f), size = Size(4f * density, armW * 0.7f), cornerRadius = CornerRadius(2f))
            }

            // 6) 胸前操控盒 + 发光平板（点按模式）与状态灯
            drawRoundRect(Color(0xFF1E293B), topLeft = Offset(ax - suitW * 0.23f, torsoTop + torsoH * 0.38f), size = Size(suitW * 0.46f, torsoH * 0.30f), cornerRadius = CornerRadius(4f))
            val ledBlink = (0.45f + 0.55f * (0.5f + 0.5f * sin(t * 5f)).toFloat())
            drawCircle(Color(0xFF34D399).copy(alpha = ledBlink), 2f * density, Offset(ax - suitW * 0.12f, torsoTop + torsoH * 0.53f))
            drawCircle(Color(0xFF38BDF8).copy(alpha = 1f - ledBlink * 0.5f), 2f * density, Offset(ax - suitW * 0.01f, torsoTop + torsoH * 0.53f))
            drawRect(Color(0xFFF59E0B), topLeft = Offset(ax + suitW * 0.09f, torsoTop + torsoH * 0.49f), size = Size(4f * density, 3f * density))
            if (tabletMode) {
                val tabL = ax - suitW * 0.12f
                val tabT = torsoTop + torsoH * 0.36f + sin(t * 11f) * 0.4f
                drawRoundRect(Color(0xFF0F172A), topLeft = Offset(tabL, tabT), size = Size(suitW * 0.40f, torsoH * 0.36f), cornerRadius = CornerRadius(3f))
                drawRoundRect(Color(0xFF22D3EE).copy(alpha = 0.85f), topLeft = Offset(tabL + 2f, tabT + 2f), size = Size(suitW * 0.40f - 4f, torsoH * 0.36f - 4f), cornerRadius = CornerRadius(2f))
                drawCircle(Color(0xCCFFFFFF), 1.6f * density, Offset(tabL + suitW * 0.16f, tabT + torsoH * 0.16f))
            }

            // 7) 橙色颈环 + 头盔外壳（随动作轻转）与流动面窗高光
            val neck = Offset(ax, torsoTop + suitW * 0.02f)
            rotate(degrees = headTiltFor(t, waving, tabletMode), pivot = neck) {
                drawCircle(Color(0xFFF59E0B), suitW * 0.32f, neck)
                val helmC = Offset(neck.x, neck.y - headR * 0.74f)
                drawCircle(Color(0xFFF8FAFC), headR, helmC)
                drawCircle(Color(0xFFCBD5E1), headR, helmC, style = Stroke(width = 2f * density))
                val visR = headR * 0.74f
                drawCircle(Brush.radialGradient(listOf(Color(0xFF3B4B66), Color(0xFF0B1324)), Offset(helmC.x - visR * 0.25f, helmC.y - visR * 0.3f), visR * 1.3f), visR, helmC)
                val glintAngle = -145f + sin(t * 1.6f) * 26f
                drawArc(
                    color = Color(0xFF7DD3FC).copy(alpha = 0.85f), startAngle = glintAngle, sweepAngle = 58f, useCenter = false,
                    topLeft = Offset(helmC.x - visR * 0.74f, helmC.y - visR * 0.74f), size = Size(visR * 1.48f, visR * 1.48f), style = Stroke(width = 2.2f * density)
                )
                drawCircle(Color(0xFFFFD54F).copy(alpha = (0.45f + 0.5f * sin(t * 3.4f)).toFloat().coerceIn(0.2f, 1f)), visR * 0.14f, Offset(helmC.x + visR * 0.34f, helmC.y - visR * 0.18f))
            }
        }
    }
}

private fun DrawScope.drawCabinInterior(
    seat: AstroCatalog.CabinSeat, tel: RocketFlightLogic.Telemetry, t: Float, density: Float, paused: Boolean, progress: Float = 0f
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
                addRect(Rect(0f, 0f, w, h))
                addOval(Rect(wc.x - rad, wc.y - rad, wc.x + rad, wc.y + rad))
            }
            drawPath(evenOdd, hullCol)
            drawCircle(Color(0xFF243247), rad + 6.dp.toPx(), wc, style = Stroke(width = 6.dp.toPx()))
            drawCircle(trimCol, rad, wc, style = Stroke(width = 2.5f))
            for (i in 0 until 8) {
                val a = i * PI / 4.0
                drawCircle(Color(0xFF94A3B8), 2.5f * density, Offset((wc.x + cos(a) * (rad + 13.dp.toPx())).toFloat(), (wc.y + sin(a) * (rad + 13.dp.toPx())).toFloat()))
            }
            drawRect(hullCol, topLeft = Offset(0f, h - plateH * 2.2f), size = Size(w, plateH * 2.2f))
            lbl(seat.code + " · " + seat.nameZh.take(5), w * 0.32f, h - plateH * 0.8f, 11f, density, 0xFF93C5FD.toInt(), Paint.Align.CENTER, true)
        }
        AstroCatalog.ViewKind.QUIET_POD -> {
            val ovalW = w * 0.78f; val ovalH = h * 0.58f
            val cx = w * 0.5f; val cy = h * 0.40f
            val evenOdd = Path().apply {
                fillType = PathFillType.EvenOdd
                addRect(Rect(0f, 0f, w, h))
                addOval(Rect(cx - ovalW / 2, cy - ovalH / 2, cx + ovalW / 2, cy + ovalH / 2))
            }
            drawPath(evenOdd, Color(0xFF1D1A35))
            drawOval(Color(0xFF3B3564), topLeft = Offset(cx - ovalW / 2, cy - ovalH / 2), size = Size(ovalW, ovalH), style = Stroke(width = 8.dp.toPx() * 0.6f))
            val glow = (0.35f + 0.2f * sin(t * 1.5f)).toFloat()
            drawCircle(Color(0xFFFFE0B2).copy(alpha = glow), 14.dp.toPx() * 0.5f, Offset(w * 0.88f, h * 0.14f))
            drawRect(Color(0xFF1D1A35), topLeft = Offset(0f, h - plateH * 2.2f), size = Size(w, plateH * 2.2f))
            lbl("静音舱位 " + seat.code + " · " + (if (paused) "休眠暂停保持" else "呼吸节律正常"), w * 0.5f, h - plateH * 0.8f, 11f, density, 0xFFD1C4E9.toInt(), Paint.Align.CENTER, true)
        }
        AstroCatalog.ViewKind.COMMAND_DECK -> {
            val panelY = h * 0.72f
            drawPath(Path().apply {
                moveTo(0f, h); lineTo(0f, h * 0.35f); lineTo(w * 0.09f, panelY); lineTo(w * 0.91f, panelY); lineTo(w, h * 0.35f); lineTo(w, h); close()
            }, hullCol)
            drawLine(trimCol, Offset(w * 0.09f, panelY), Offset(w * 0.09f, h * 0.35f), strokeWidth = 5f)
            drawLine(trimCol, Offset(w * 0.91f, panelY), Offset(w * 0.91f, h * 0.35f), strokeWidth = 5f)
            drawLine(trimCol, Offset(w * 0.09f, panelY), Offset(w * 0.91f, panelY), strokeWidth = 3f)
            val instC = Offset(w * 0.20f, h * 0.85f)
            val ir = min(w, h) * 0.085f
            drawCircle(Color(0xFF0F172A), ir + 4f, instC)
            drawCircle(Brush.verticalGradient(listOf(Color(0xFF38BDF8), Color(0xFF1D4ED8)), instC.y - ir, instC.y), ir, instC)
            drawPath(Path().apply {
                moveTo(instC.x - ir, instC.y); lineTo(instC.x + ir, instC.y); lineTo(instC.x + ir, instC.y + ir); lineTo(instC.x - ir, instC.y + ir); close()
            }, Color(0xFF92400E))
            drawLine(Color.White, Offset(instC.x - ir * 0.7f, instC.y - tel.rollDeg * 0.4f), Offset(instC.x + ir * 0.7f, instC.y + tel.rollDeg * 0.4f), strokeWidth = 2f * density)
            drawCircle(Color(0xFFFFD54F), 3f, instC)
            drawCircle(Color(0xFFCBD5E1), ir, instC, style = Stroke(width = 2f))
            for (i in 0..1) {
                val sx = w * (0.37f + i * 0.24f)
                drawRoundRect(Color(0xFF0B2739), topLeft = Offset(sx, panelY + 12f), size = Size(w * 0.21f, h * 0.20f), cornerRadius = CornerRadius(8f))
                drawRoundRect(Color(0xFF2DD4BF), topLeft = Offset(sx, panelY + 12f), size = Size(w * 0.21f, h * 0.20f), cornerRadius = CornerRadius(8f), style = Stroke(width = 1.5f))
                lbl(if (i == 0) "VEL" else "G-FORCE", sx + 10f, panelY + 28f, 9f, density, 0xFF5EEAD4.toInt())
                lbl(if (i == 0) tel.speedText else String.format(java.util.Locale.US, "%.1f g", tel.gravityG), sx + 10f, panelY + 52f, 10f, density, 0xFFFFFFFF.toInt(), bold = true)
            }
        }
        AstroCatalog.ViewKind.ENGINE_AFT -> {
            drawRect(hullCol, topLeft = Offset(0f, 0f), size = Size(w, h * 0.18f))
            drawRect(hullCol, topLeft = Offset(0f, 0f), size = Size(w * 0.08f, h))
            drawRect(hullCol, topLeft = Offset(w * 0.92f, 0f), size = Size(w * 0.08f, h))
            drawRect(hullCol, topLeft = Offset(0f, h - plateH * 2.2f), size = Size(w, plateH * 2.2f))
            lbl("尾舱观察窗 " + seat.code + " · 发动机尾焰马赫环", w * 0.5f, h - plateH * 0.8f, 11f, density, 0xFFFDBA74.toInt(), Paint.Align.CENTER, true)
        }
    }

    drawAstronautBuddy(w, h, t, density, paused, progress, plateH)
}

private fun headTiltFor(t: Float, waving: Boolean, tabletMode: Boolean): Float = when {
    waving -> sin(t * 3.4f) * 6f
    tabletMode -> 9f + sin(t * 2.2f) * 3f // 低头看平板
    else -> sin(t * 1.8f) * 8f
}

// ================================================================ 降落伞应急中止完整动画

/**
 * 返回舱伞降完整动画（6.8 秒 60fps 平滑推进，由外部 ejectProgress 平滑帧时钟驱动）：
 * 0.00–0.15 主舰远去+弹射分离闪光 → 0.15–0.36 再入等离子火尾减速（无刺眼红闪）→
 * 0.34–0.47 引导伞弹出拉伞包 → 0.46–0.60 主伞两段充气（先拉直条再饱满充气带回弹过冲）→
 * 0.50–0.86 12 橙白伞瓣+伞顶通气孔+16 伞绳+钟形返回舱整体单摆阻尼摆动穿云 →
 * 0.84–1.00 着陆缓冲火箭反推点火 + 海面溅落水花环 + 降落伞漂落水面随浪起伏。
 */
@Composable
fun ParachuteAbortCanvas(progress01: Float, reasonText: String, modifier: Modifier = Modifier) {
    val density = LocalDensity.current.density
    val p = progress01.coerceIn(0f, 1f)
    val chuteCanopyTex = rememberStarshipTexture(StarshipTextureCatalog.PARACHUTE_CANOPY)
    Canvas(modifier.fillMaxSize()) {
        val w = size.width; val h = size.height
        val cx = w * 0.5f

        // 1) 天空背景：深空 → 再入暖橙暮光 → 晴朗大气蓝（平滑过渡）
        val skyTop = lerpC(
            lerpC(0xFF0B1328L.toInt(), 0xFFB23A1DL.toInt(), smoothstep(0.10f, 0.24f, p)),
            Color(0xFF2B7DE9), smoothstep(0.28f, 0.48f, p)
        )
        val skyBot = lerpC(
            lerpC(0xFF2A1630L.toInt(), 0xFFFFB74DL.toInt(), smoothstep(0.10f, 0.26f, p)),
            Color(0xFFD4EEFF), smoothstep(0.30f, 0.52f, p)
        )
        drawRect(Brush.verticalGradient(listOf(skyTop, skyBot), 0f, h))

        // 早期太空星点淡出
        if (p < 0.24f) {
            val sa = 1f - smoothstep(0.08f, 0.24f, p)
            val rng = kotlin.random.Random(771)
            repeat(55) {
                drawCircle(Color.White.copy(alpha = 0.6f * sa), (0.8f + rng.nextFloat() * 1.2f) * density, Offset(rng.nextFloat() * w, rng.nextFloat() * h * 0.8f))
            }
        }

        // 2) 云层视差（下落感：云向上流动，p 越大越接近低空云层密集）
        val cloudAlpha = smoothstep(0.26f, 0.42f, p)
        if (cloudAlpha > 0.01f) {
            for (i in 0 until 14) {
                val depth = if (i % 2 == 0) 0.6f else 1f
                val yyRaw = (i * h * 0.13f - p * h * 3.1f * depth) % (h * 1.35f)
                val yy = if (yyRaw < -90f) yyRaw + h * 1.35f else yyRaw
                val cxCloud = cx + sin(i * 2.7f) * w * 0.36f
                val rBase = w * (0.13f + (i % 3) * 0.04f) * depth
                drawCircle(Color.White.copy(alpha = 0.42f * cloudAlpha * depth), rBase, Offset(cxCloud, yy))
                drawCircle(Color.White.copy(alpha = 0.36f * cloudAlpha * depth), rBase * 0.78f, Offset(cxCloud + rBase * 0.8f, yy + 6f))
                drawCircle(Color.White.copy(alpha = 0.30f * cloudAlpha * depth), rBase * 0.85f, Offset(cxCloud - rBase * 0.8f, yy + 10f))
            }
        }

        // 3) 海面升起（p > 0.68 出现，p=0.95 稳定在 h*0.78）
        val groundY = if (p > 0.68f) h * (1.42f - smoothstep(0.68f, 0.95f, p) * 0.64f) else h * 1.42f
        val inWater = p >= 0.885f
        if (p > 0.68f) {
            drawRect(Color(0xFF1B7FB8), topLeft = Offset(0f, groundY), size = Size(w, h - groundY + 4f))
            drawRect(Color(0x3314B8D4), topLeft = Offset(0f, groundY), size = Size(w, 10f))
            // 海浪高光横纹
            for (k in 0 until 8) {
                val wx = ((k * 97f + p * 900f) % w)
                drawLine(Color(0x55FFFFFF), Offset(wx, groundY + 12f + (k % 4) * 14f), Offset(wx + 34f, groundY + 12f + (k % 4) * 14f), strokeWidth = 2f)
            }
        }

        // 4) 运动学时间线
        // 返回舱中心 capY：弹射阶段加速下降，再入段减速悬停感，伞降稳降，最后落到海面
        val capY: Float = when {
            p < 0.15f -> h * (0.20f + (p / 0.15f) * 0.24f)
            p < 0.46f -> h * (0.44f + (p - 0.15f) / 0.31f * 0.08f)
            p < 0.84f -> h * (0.52f + (p - 0.46f) * 0.03f)
            else -> lerpF(h * 0.53f, groundY - 12.dp.toPx(), smoothstep(0.84f, 0.885f, p))
        }

        // 分离闪光环（p 0.03–0.14）
        if (p in 0.03f..0.14f) {
            val su = ((p - 0.03f) / 0.11f)
            drawCircle(Color(0xFFFFE082).copy(alpha = (1f - su) * 0.85f), (20f + su * w * 0.34f), Offset(cx, capY), style = Stroke(width = (1f - su) * 12f + 2f))
        }

        // 远去的主星舰（p < 0.26 持续向上飞离）
        if (p < 0.26f) {
            val away = p / 0.26f
            val stY = h * 0.14f - away * h * 0.55f
            val stScale = (1f - away * 0.55f)
            drawRoundRect(Color(0xE6F1F5F9), topLeft = Offset(cx - w * 0.07f * stScale, stY - 22.dp.toPx() * stScale), size = Size(w * 0.14f * stScale, 46.dp.toPx() * stScale), cornerRadius = CornerRadius(8f))
            drawPlume(Offset(cx, stY + 24.dp.toPx() * stScale), w * 0.06f * stScale, h * 0.12f * stScale, p * 10f, density, Color(0xFFFF7043), alpha = (1f - away) * 0.9f)
        }

        // 再入等离子尾迹与底部热盾光晕（0.15–0.38，橙红柔和辉光，不做全屏红闪）
        if (p in 0.15f..0.39f) {
            val plasmaA = smoothstep(0.15f, 0.21f, p) * (1f - smoothstep(0.32f, 0.39f, p))
            drawCircle(
                Brush.radialGradient(listOf(Color(0xFFFFEB3B).copy(alpha = 0.55f * plasmaA), Color(0xFFFF5722).copy(alpha = 0.32f * plasmaA), Color.Transparent), Offset(cx, capY + 14.dp.toPx()), w * 0.22f),
                w * 0.22f, Offset(cx, capY + 14.dp.toPx())
            )
            drawPath(Path().apply {
                moveTo(cx - 22f * density * 0.5f, capY + 12f)
                lineTo(cx, capY + h * 0.24f * plasmaA)
                lineTo(cx + 22f * density * 0.5f, capY + 12f)
                close()
            }, Brush.verticalGradient(listOf(Color(0xFFFF7043).copy(alpha = 0.75f * plasmaA), Color(0x33FFCA28).copy(alpha = 0.5f * plasmaA), Color.Transparent), capY, capY + h * 0.24f))
            // 再入高速气流线
            for (k in 0 until 24) {
                val ly = ((k * 53f + p * h * 9f) % h)
                val lx = cx + sin(k * 3.1f) * w * 0.44f
                drawLine(Color.White.copy(alpha = 0.32f * plasmaA), Offset(lx, ly), Offset(lx, ly + 26f * density * 0.5f), strokeWidth = 1.4f)
            }
        }

        // 5) 降落伞参数（引导伞 0.34–0.47；主伞充气 0.46–0.60，之后保持饱满并在落水后瘪下漂浮）
        val swingAngleDeg = if (p > 0.50f) {
            val damp = exp((-(p - 0.50f) * 5.0).toDouble()).toFloat()
            (sin((p - 0.50f) * 28f) * 13f * (0.35f + 0.65f * damp)).toFloat()
        } else 0f

        // 主伞充气曲线：0.46–0.52 拉出细长条；0.52–0.60 饱满充气带回弹；落水后 0.885–0.98 瘪下侧倒
        val pullOut = smoothstep(0.455f, 0.52f, p)
        val bloomU = smoothstep(0.52f, 0.60f, p)
        val overshoot = if (bloomU in 0.01f..0.99f) sin(bloomU * PI.toFloat() * 2f) * (1f - bloomU) * 0.22f else 0f
        val collapse = smoothstep(0.885f, 0.97f, p)
        val chuteVisible = p >= 0.455f

        // 引导伞（小伞先开，拉主伞包，0.44–0.54 完成任务后飞走消失）
        if (p in 0.34f..0.54f) {
            val dOpen = smoothstep(0.34f, 0.40f, p)
            val dFade = 1f - smoothstep(0.45f, 0.54f, p)
            val dY = capY - h * (0.19f + smoothstep(0.40f, 0.54f, p) * 0.14f)
            val dW = w * 0.18f * dOpen
            val dH = w * 0.09f * dOpen
            // 连接引导伞与返回舱伞包的伞绳
            drawLine(Color(0xCCFFFFFF).copy(alpha = dFade), Offset(cx, dY + dH * 0.5f), Offset(cx, capY - 22.dp.toPx()), strokeWidth = 1.2f)
            // 主伞包（被引导伞往上拽出的圆筒包，p=0.46–0.54 被拉出后缩小脱离）
            val bagU = smoothstep(0.40f, 0.53f, p)
            val bagY = lerpF(capY - 20.dp.toPx(), dY + dH * 0.4f, bagU)
            drawRoundRect(Color(0xFFF1F5F9).copy(alpha = dFade), topLeft = Offset(cx - 8.dp.toPx(), bagY - 7.dp.toPx()), size = Size(16.dp.toPx(), 14.dp.toPx()), cornerRadius = CornerRadius(4f))
            // 小引导伞伞盖
            drawPath(Path().apply {
                moveTo(cx - dW * 0.5f, dY + dH * 0.5f)
                cubicTo(cx - dW * 0.5f, dY - dH, cx + dW * 0.5f, dY - dH, cx + dW * 0.5f, dY + dH * 0.5f)
                close()
            }, Color(0xFFFF7043).copy(alpha = dFade))
        }

        // 返回舱 + 主伞作为一个整体绕支点做刚体摆动（落水后摆动减小）
        val pivot = Offset(cx, capY - 150.dp.toPx())
        withTransform({
            rotate(degrees = swingAngleDeg * (1f - collapse), pivot = pivot)
        }) {
            if (chuteVisible) {
                // 伞宽从拉条（0.12w）充气到饱满（0.62w），落水瘪下变宽变扁
                val cwBase = lerpF(w * 0.14f, w * 0.62f, bloomU) * (1f + overshoot * (1f - bloomU * 0f))
                val cw = lerpF(cwBase, w * 0.74f, collapse)
                val chBase = lerpF(w * 0.30f, w * 0.29f, bloomU) * (0.55f + 0.45f * pullOut) * (1f - overshoot)
                val ch = lerpF(chBase, w * 0.075f, collapse)
                // 伞顶中心位置：随落水瘪下缓缓飘向海面右前方漂浮
                val driftX = collapse * w * 0.20f
                val canopyTopY = if (collapse < 0.01f) capY - h * 0.20f - ch else lerpF(capY - h * 0.20f - ch, groundY + 6f - ch * 0.35f, collapse)
                val ccx = cx + driftX
                val canopyBottomBaseY = canopyTopY + ch

                if (chuteCanopyTex != null) {
                    // 独立降落伞伞盖贴图：先画伞绳（上端统一收在裙摆下缘下方），再画贴图伞盖完整覆盖裙边
                    val skirtLineY = canopyBottomBaseY - ch * 0.05f
                    val rimLeftT = ccx - cw * 0.46f
                    val rimRightT = ccx + cw * 0.46f
                    for (k in 0..15) {
                        val frac = k / 15f
                        val rx = lerpF(rimLeftT, rimRightT, frac)
                        drawLine(Color(0xE6FFFFFF).copy(alpha = 1f - collapse * 0.25f), Offset(rx, skirtLineY), Offset(cx, capY - 19.dp.toPx()), strokeWidth = 1.3f)
                    }
                    val imgW = cw / 0.890625f  // 伞盖不透明横向宽度占贴图 456/512
                    val imgH = imgW * (360f / 512f)
                    val imgTop = skirtLineY - 0.80f * imgH  // PNG 裙摆最低缘在 80% 高度处
                    drawTextureRect(chuteCanopyTex, ccx - imgW / 2f, imgTop, imgW, imgH, alpha = 1f - collapse * 0.12f)
                } else {
                // 16 根伞绳：从伞裙周圈对应点汇聚到返回舱顶吊环（非椭圆内插伪绳，真实从外缘连入）
                val rimLeft = ccx - cw * 0.5f
                val rimRight = ccx + cw * 0.5f
                for (k in 0..15) {
                    val frac = k / 15f
                    val rx = lerpF(rimLeft, rimRight, frac)
                    // 伞裙下缘弧线（边缘低、中间高拱起的反弧裙边）
                    val arch = kotlin.math.sin(frac * PI).toFloat()
                    val ry = canopyBottomBaseY - ch * 0.28f * arch * (1f - collapse) + (if (collapse > 0f) sin(frac * PI.toFloat() * 6f) * 3f * collapse else 0f)
                    drawLine(Color(0xE6FFFFFF).copy(alpha = 1f - collapse * 0.25f), Offset(rx, ry), Offset(cx, capY - 19.dp.toPx()), strokeWidth = 1.3f)
                }

                // 伞顶隆起主体色底 + 12 瓣橙白扇瓣
                drawPath(Path().apply {
                    moveTo(rimLeft, canopyBottomBaseY - ch * 0.22f)
                    cubicTo(rimLeft, canopyTopY - ch * 0.42f, rimRight, canopyTopY - ch * 0.42f, rimRight, canopyBottomBaseY - ch * 0.22f)
                    // 下缘用 12 段波浪弧线闭合（伞裙褶皱感）
                    for (k in 11 downTo 0) {
                        val f0 = k / 12f; val f1 = (k + 1) / 12f
                        val x0 = lerpF(rimLeft, rimRight, f0); val x1 = lerpF(rimLeft, rimRight, f1)
                        quadraticBezierTo((x0 + x1) / 2, canopyBottomBaseY + ch * 0.08f, x0, canopyBottomBaseY - ch * 0.22f * kotlin.math.sin(f0 * PI).toFloat())
                    }
                    close()
                }, Color(0xFFFFF3E0))

                for (k in 0 until 12) {
                    val f0 = k / 12f; val f1 = (k + 1) / 12f
                    val x0 = lerpF(rimLeft, rimRight, f0); val x1 = lerpF(rimLeft, rimRight, f1)
                    val y0 = canopyBottomBaseY - ch * 0.22f * kotlin.math.sin(f0 * PI).toFloat()
                    val y1 = canopyBottomBaseY - ch * 0.22f * kotlin.math.sin(f1 * PI).toFloat()
                    val col = if (k % 2 == 0) Color(0xFFFF5722) else Color(0xFFFFF8E1)
                    drawPath(Path().apply {
                        // 每瓣从顶部椭圆弧对应点汇聚到下缘（顶部扇形收窄自然成瓣）
                        val topX0 = lerpF(ccx - cw * 0.36f, ccx + cw * 0.36f, f0)
                        val topX1 = lerpF(ccx - cw * 0.36f, ccx + cw * 0.36f, f1)
                        moveTo(topX0, canopyTopY - ch * 0.12f + abs(topX0 - ccx) / cw * ch * 0.3f)
                        lineTo(topX1, canopyTopY - ch * 0.12f + abs(topX1 - ccx) / cw * ch * 0.3f)
                        cubicTo(lerpF(x1, topX1, 0.35f), canopyTopY + ch * 0.42f, x1 + (topX1 - x1) * 0.2f, y1 - ch * 0.2f, x1, y1)
                        quadraticBezierTo((x0 + x1) / 2, (y0 + y1) / 2 + ch * 0.09f, x0, y0)
                        cubicTo(x0 + (topX0 - x0) * 0.2f, y0 - ch * 0.2f, lerpF(x0, topX0, 0.35f), canopyTopY + ch * 0.42f, topX0, canopyTopY - ch * 0.12f + abs(topX0 - ccx) / cw * ch * 0.3f)
                        close()
                    }, col)
                }
                if (chuteCanopyTex != null) {
                    // 独立降落伞伞盖贴图：精确覆盖充气伞盖区域，下方透明让程序伞绳与摆动继续自然衔接
                    drawTextureRect(chuteCanopyTex, ccx - cw * 0.53f, canopyTopY - ch * 0.46f, cw * 1.06f, ch * 1.26f, alpha = 1f - collapse * 0.15f)
                } else {
                    // 伞顶中心通气孔
                    drawOval(Color(0xFF3E2723).copy(alpha = 0.7f), topLeft = Offset(ccx - cw * 0.045f, canopyTopY - ch * 0.24f), size = Size(cw * 0.09f, ch * 0.12f))
                }
                }
            }

            // 6) 返回舱本体（钟形防热大底 + 白色舱体 + 橙带 + 舷窗细节）
            drawCapsule(cx, capY, density, p, inWater)
        }

        // 着陆缓冲火箭（p 0.835–0.878 舱底向下喷白色反推气浪与火焰）
        if (p in 0.835f..0.878f) {
            val bu = sin(((p - 0.835f) / 0.043f) * PI.toFloat())
            drawPlume(
                Offset(cx, capY + 17.dp.toPx()), 20.dp.toPx() * (0.6f + bu * 0.6f),
                h * 0.12f * bu, p * 40f, density, Color(0xFFFFF8E1), alpha = 0.95f
            )
            drawOval(Color.White.copy(alpha = 0.5f * bu), topLeft = Offset(cx - w * 0.24f * bu, groundY - 6f), size = Size(w * 0.48f * bu, 18f))
        }

        // 海面溅落水花环与飞沫（p 0.88–1.0）
        if (p >= 0.88f) {
            val sp = smoothstep(0.88f, 1f, p)
            val splashAlpha = (1f - sp * 0.55f)
            for (ring in 0 until 3) {
                val rr = w * (0.10f + ring * 0.06f + sp * (0.30f + ring * 0.06f))
                drawOval(Color.White.copy(alpha = splashAlpha * (0.8f - ring * 0.2f)), topLeft = Offset(cx - rr, groundY - rr * 0.18f), size = Size(rr * 2f, rr * 0.36f), style = Stroke(width = (6f - ring) * density * 0.6f))
            }
            for (k in 0 until 14) {
                val ang = (k / 14f) * PI * 2
                val fly = sin(min(sp * 1.4f, 1f) * PI.toFloat())
                val dx = cx + cos(ang).toFloat() * w * (0.08f + sp * 0.24f)
                val dy = groundY - fly * w * (0.06f + (k % 3) * 0.03f) + sp * 20f
                drawCircle(Color.White.copy(alpha = splashAlpha), (2.5f + (k % 3)) * density, Offset(dx, dy))
            }
        }

        // 顶部阶段进度条与标题（无频闪，柔和可读）
        drawRect(Color(0x660B1324), topLeft = Offset(10.dp.toPx(), 10.dp.toPx()), size = Size(w - 20.dp.toPx(), 62.dp.toPx()))
        val segLabels = listOf("① 弹射分离", "② 再入减速", "③ 开伞穿云", "④ 缓冲溅落")
        val curSeg = when { p < 0.15f -> 0; p < 0.38f -> 1; p < 0.88f -> 2; else -> 3 }
        for (i in 0..3) {
            val sx = 18.dp.toPx() + i * (w - 36.dp.toPx()) / 4f
            val sw = (w - 36.dp.toPx()) / 4f - 6f
            drawRoundRect(if (i == curSeg) Color(0xFFFFD54F) else Color(0xFF455A64), topLeft = Offset(sx, 18.dp.toPx()), size = Size(sw, 4f), cornerRadius = CornerRadius(2f))
            lbl(segLabels[i], sx + sw / 2, 37.dp.toPx(), 9f, density, if (i == curSeg) 0xFFFFE082.toInt() else 0xFFB0BEC5.toInt(), Paint.Align.CENTER, i == curSeg)
        }
        lbl(
            when {
                p < 0.15f -> "主舰分离成功 · 返回舱应急弹射离舰"
                p < 0.34f -> "再入大气层 · 防热大底迎风减速"
                p < 0.46f -> "引导伞已弹出 · 正在拉出主伞伞包"
                p < 0.60f -> "主伞两段充气张开 · 减速伞系建立"
                p < 0.84f -> "降落伞全开 · 乘伞阻尼摆动穿云下降"
                p < 0.885f -> "着陆反推火箭点火 · 缓冲触水"
                else -> "已溅落海面漂浮 · 本次航程安全终止"
            },
            cx, 58.dp.toPx(), 11.5f, density, 0xFFFFFFFF.toInt(), Paint.Align.CENTER, true
        )
        lbl("原因：" + reasonText.take(30), cx, h - 12.dp.toPx(), 10f, density, 0xFFE3F2FD.toInt(), Paint.Align.CENTER)
    }
}

private fun lerpF(a: Float, b: Float, t: Float): Float = a + (b - a) * t.coerceIn(0f, 1f)

private fun DrawScope.drawCapsule(cx: Float, capY: Float, density: Float, p: Float, inWater: Boolean) {
    val capW = 30.dp.toPx() * 0.62f
    val capH = 28.dp.toPx() * 0.62f
    val left = cx - capW * 0.5f
    // 钟形舱体：顶部收窄圆肩、底部宽平底
    drawPath(Path().apply {
        moveTo(cx - capW * 0.30f, capY - capH * 0.55f)
        quadraticBezierTo(cx, capY - capH * 0.85f, cx + capW * 0.30f, capY - capH * 0.55f)
        lineTo(cx + capW * 0.52f, capY + capH * 0.32f)
        quadraticBezierTo(cx, capY + capH * 0.48f, cx - capW * 0.52f, capY + capH * 0.32f)
        close()
    }, Color(0xFFF8FAFC))
    // 橙色救生环带
    drawPath(Path().apply {
        moveTo(left + capW * 0.06f, capY - capH * 0.12f)
        lineTo(left + capW * 0.94f, capY - capH * 0.12f)
        lineTo(left + capW * 0.97f, capY + capH * 0.08f)
        lineTo(left + capW * 0.03f, capY + capH * 0.08f)
        close()
    }, Color(0xFFFF5722))
    // 防热大底深色烧蚀底面
    drawOval(Color(0xFF334155), topLeft = Offset(cx - capW * 0.5f, capY + capH * 0.26f), size = Size(capW, capH * 0.22f))
    // 顶部吊环与舷窗
    drawCircle(Color(0xFF64748B), 3.5f * density * 0.7f, Offset(cx, capY - capH * 0.62f), style = Stroke(width = 1.6f))
    drawCircle(Color(0xFF1E293B), capW * 0.11f, Offset(cx - capW * 0.14f, capY - capH * 0.22f))
    drawCircle(Color(0xFF7DD3FC), capW * 0.07f, Offset(cx - capW * 0.14f, capY - capH * 0.22f))
}

