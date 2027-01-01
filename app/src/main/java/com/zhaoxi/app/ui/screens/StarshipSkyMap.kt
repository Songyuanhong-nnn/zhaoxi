package com.zhaoxi.app.ui.screens

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import com.zhaoxi.app.data.astro.AstroCatalog
import com.zhaoxi.app.data.astro.StarMapMath
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 星舰星图（全自研 Canvas 矢量绘制，无外部图片或地图 SDK）：
 * - 模式 0 银河系全景：对数螺旋主旋臂 + 真实银心距离 + 恒星真实银道坐标 + 45 光年真实比例近邻恒星罗盘；
 * - 模式 1 太阳系今日行星图：JPL 轨道根数解算今日行星黄经位置 + 今日真实地火/地金距离航线（半径对数压缩已标注）；
 * - 模式 2 近地轨道与空间站：地球球面正射投影、晨昏线光照、四大中国发射场经纬度、天宫/ISS 真实倾角轨道环。
 */
@Composable
fun StarshipSkyMap(
    mapMode: Int,
    selectedDest: AstroCatalog.Destination,
    onSelectDest: (String) -> Unit,
    modifier: Modifier = Modifier,
    date: LocalDate = LocalDate.now(),
    selectedSite: AstroCatalog.LaunchSite? = null,
    onSelectSite: (String) -> Unit = {}
) {
    val density = LocalDensity.current.density
    val context = androidx.compose.ui.platform.LocalContext.current
    val chinaMap = if (mapMode == 3) remember { com.zhaoxi.app.rocket.ChinaStandardMapData.load(context) } else null
    val hitTargets = remember { mutableMapOf<String, Pair<Offset, Float>>() }

    // 母港切换时地球视角平滑自转到对应发射场经纬度（经度走最短弧插值，不绕远路）
    val latAnim = remember { androidx.compose.animation.core.Animatable(22f) }
    val lonAnim = remember { androidx.compose.animation.core.Animatable(108f) }
    androidx.compose.runtime.LaunchedEffect(selectedSite?.id, mapMode) {
        if (mapMode == 2 && selectedSite != null) {
            val targetLon = selectedSite.lonDeg.toFloat()
            val curLon = lonAnim.value
            val shortestDiff = ((targetLon - curLon + 540f) % 360f + 360f) % 360f - 180f
            launch {
                latAnim.animateTo(selectedSite.latDeg.toFloat(), androidx.compose.animation.core.tween(950, easing = androidx.compose.animation.core.FastOutSlowInEasing))
            }
            launch {
                lonAnim.animateTo(curLon + shortestDiff, androidx.compose.animation.core.tween(950, easing = androidx.compose.animation.core.FastOutSlowInEasing))
            }
        }
    }
    var tickMs by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(System.currentTimeMillis()) }
    androidx.compose.runtime.LaunchedEffect(mapMode) {
        if (mapMode == 2) {
            while (true) {
                kotlinx.coroutines.delay(900L)
                tickMs = System.currentTimeMillis()
            }
        }
    }

    Box(modifier = modifier.background(Brush.radialGradient(listOf(Color(0xFF101D3A), Color(0xFF060A18))), RoundedCornerShape(20.dp))) {
        Canvas(
            Modifier.fillMaxSize().pointerInput(mapMode, selectedDest.id) {
                detectTapGestures { pos ->
                    val hit = hitTargets.entries.firstOrNull { (_, v) ->
                        val d = (pos - v.first).getDistance()
                        d <= max(v.second, 22.dp.toPx())
                    }
                    if (hit != null) {
                        if (hit.key.startsWith("site:")) onSelectSite(hit.key.removePrefix("site:")) else onSelectDest(hit.key)
                    }
                }
            }
        ) {
            hitTargets.clear()
            val labelPaint = Paint().apply { isAntiAlias = true; textSize = 10.5f * density; color = android.graphics.Color.WHITE }
            val smallPaint = Paint().apply { isAntiAlias = true; textSize = 8.5f * density; color = android.graphics.Color.argb(200, 200, 215, 240) }

            // 全背景星点（固定种子，避免每帧闪烁）
            val rng = kotlin.random.Random(88031)
            repeat(130) {
                val sx = rng.nextFloat() * size.width
                val sy = rng.nextFloat() * size.height
                val r = (0.6f + rng.nextFloat() * 1.3f) * density
                drawCircle(Color.White.copy(alpha = 0.18f + rng.nextFloat() * 0.4f), r, Offset(sx, sy))
            }

            when (mapMode) {
                0 -> drawGalaxyMap(density, selectedDest, date, hitTargets, labelPaint, smallPaint)
                1 -> drawSolarTodayMap(density, selectedDest, date, hitTargets, labelPaint, smallPaint)
                3 -> if (chinaMap != null) drawStandardChinaMap(chinaMap, selectedSite, density, hitTargets)
                else -> drawOrbitMap(density, selectedDest, date, hitTargets, labelPaint, smallPaint, selectedSite, latAnim.value.toDouble(), lonAnim.value.toDouble(), tickMs)
            }
        }
    }
}

private fun DrawScope.text(
    s: String, x: Float, y: Float, paint: Paint, align: Paint.Align = Paint.Align.LEFT, colorInt: Int? = null
) {
    val p = Paint(paint)
    p.textAlign = align
    if (colorInt != null) p.color = colorInt
    drawContext.canvas.nativeCanvas.drawText(s, x, y, p)
}

private fun DrawScope.pillLabel(s: String, x: Float, y: Float, bg: Int = 0xCC0B1530.toInt(), fg: Int = 0xFFE8F1FF.toInt(), sizePx: Float = 20f, density: Float) {
    val p = Paint().apply { isAntiAlias = true; textSize = sizePx * density; textAlign = Paint.Align.CENTER }
    val w = p.measureText(s) + 14.dp.toPx() * 0.6f
    val h = 22.dp.toPx() * 0.7f
    drawRoundRect(Color(bg), topLeft = Offset(x - w / 2, y - h * 0.75f), size = Size(w, h), cornerRadius = androidx.compose.ui.geometry.CornerRadius(h / 2), style = androidx.compose.ui.graphics.drawscope.Fill)
    p.color = fg
    drawContext.canvas.nativeCanvas.drawText(s, x, y + h * 0.12f, p)
}

private fun DrawScope.dashedLine(from: Offset, to: Offset, color: Color, width: Float) {
    drawLine(color, from, to, strokeWidth = width, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f))
}

// ================================================================ 银河系

private fun DrawScope.drawGalaxyMap(
    density: Float, selected: AstroCatalog.Destination, date: LocalDate,
    hits: MutableMap<String, Pair<Offset, Float>>, labelPaint: Paint, smallPaint: Paint
) {
    val center = Offset(size.width * 0.56f, size.height * 0.47f)
    val galRadiusPx = min(size.width * 0.40f, size.height * 0.40f)
    val maxGalLy = 52_000.0
    val pxPerLy = galRadiusPx / maxGalLy.toFloat()

    // 银盘底光
    drawCircle(Brush.radialGradient(listOf(Color(0x554B6BA8), Color(0x22345678), Color.Transparent), center, galRadiusPx * 1.2f), galRadiusPx * 1.2f, center)

    // 四条对数螺旋旋臂（真实相对相位结构自绘）
    val armColors = listOf(Color(0x447EC8FF), Color(0x446FC0FA), Color(0x407BA6FF), Color(0x3E8ECBFF))
    for (a in 0..3) {
        val path = Path()
        val pts = (0..90).map { i ->
            val theta = i * 0.036
            val (lx, ly) = StarMapMath.logarithmicArmPoint(a, theta)
            Offset(center.x + lx.toFloat() * pxPerLy, center.y - ly.toFloat() * pxPerLy)
        }
        path.moveTo(pts.first().x, pts.first().y)
        for (pt in pts.drop(1)) path.lineTo(pt.x, pt.y)
        drawPath(path, armColors[a], style = Stroke(width = 22.dp.toPx() * 0.5f))
        drawPath(path, Color(0x66BFE4FF), style = Stroke(width = 1.2f * density))
        val labelPt = pts[56] // theta≈2.0 旋臂外段位置，避开银心拥挤区
        text(AstroCatalog.majorArms[a].first, labelPt.x, labelPt.y, smallPaint, colorInt = 0xFF9DC7F5.toInt())
    }

    // 旋臂恒星粒子（确定性随机散布，非外部图片）
    val rng = kotlin.random.Random(202601)
    repeat(1100) {
        val a = rng.nextInt(4)
        val theta = rng.nextFloat() * 3.1f
        val (lx, ly) = StarMapMath.logarithmicArmPoint(a, theta.toDouble())
        val jitterR = ((rng.nextFloat() - rng.nextFloat()) * 4_200f)
        val ang = (rng.nextFloat() * 2 * PI).toFloat()
        val x = center.x + ((lx + jitterR * cos(ang)) * pxPerLy).toFloat()
        val y = center.y - ((ly + jitterR * sin(ang)) * pxPerLy).toFloat()
        drawCircle(Color(0xFFDCEEFF).copy(alpha = 0.25f + rng.nextFloat() * 0.55f), (0.5f + rng.nextFloat() * 1.0f) * density, Offset(x, y))
    }

    // 银心核球光晕
    val coreR = galRadiusPx * 0.16f
    drawCircle(Brush.radialGradient(listOf(Color(0xFFFFD98E), Color(0xAAFF9F43), Color(0x00FF9F43)), center, coreR), coreR, center)
    hits["galactic_center"] = center to 26.dp.toPx()
    val selGalCenter = selected.id == "galactic_center"
    if (selGalCenter) {
        drawCircle(Color(0xFFFFD54F), 22.dp.toPx(), center, style = Stroke(width = 2.5f))
    }

    // 太阳位置：位于 X_gal = -R0（银心左侧），相对太阳坐标系在星图中的换算
    val sunOffsetX = (-AstroCatalog.SOLAR_GALACTIC_R0_LY * pxPerLy).toFloat()
    val sunPos = Offset(center.x + sunOffsetX, center.y)
    // 猎户本地支臂（高亮小段穿过太阳邻域）
    val spurPath = Path().apply {
        moveTo(sunPos.x - 26.dp.toPx(), sunPos.y + 8.dp.toPx())
        quadraticBezierTo(sunPos.x, sunPos.y - 5.dp.toPx(), sunPos.x + 28.dp.toPx(), sunPos.y + 6.dp.toPx())
    }
    drawPath(spurPath, Color(0xAA67E8F9), style = Stroke(width = 5f * density))

    drawCircle(Color(0xFF69F0AE), 8.dp.toPx() * 0.5f, sunPos)
    drawCircle(Color(0x8869F0AE), 12.dp.toPx() * 0.5f, sunPos, style = Stroke(width = 1.5f))

    // 若选中近邻恒星，标出选中航线在罗盘中
    if (selected.starRaHours != null && selected.distLy < 100.0) {
        dashedLine(sunPos, Offset(sunPos.x + 8f, sunPos.y - 18f), Color(0xFF69F0AE), 2f)
    }

    // 银心航线（选银心时画完整真实距离航线）
    if (selGalCenter) {
        dashedLine(sunPos, center, Color(0xFFFFD54F), 2.4f)
        val mid = Offset((sunPos.x + center.x) / 2, (sunPos.y + center.y) / 2 - 12f)
        pillLabel("航程 " + String.format(java.util.Locale.US, "%.2f", AstroCatalog.SOLAR_GALACTIC_R0_LY / 10000.0) + " 万光年", mid.x, mid.y, sizePx = 9.5f, density = density)
    }

    pillLabel("银心 人马座 A*", center.x + 14.dp.toPx() * 0.5f, center.y + 18.dp.toPx() * 0.5f, bg = 0x9933220A.toInt(), fg = 0xFFFFE0A3.toInt(), sizePx = 9f, density = density)
    pillLabel("太阳系 · 太阳在这里", sunPos.x, sunPos.y + 24.dp.toPx(), bg = 0xAA0B2A1C.toInt(), fg = 0xFFA5F3C6.toInt(), sizePx = 9f, density = density)
    text("猎户支臂（本地臂）", sunPos.x - 60.dp.toPx() * 0.6f, sunPos.y - 14.dp.toPx(), smallPaint, colorInt = 0xFF80DEEA.toInt())

    // 左上角比例尺标注（真实距离，不做无说明视觉误导）
    text("银河系俯视（光年真实径向比例）", 12.dp.toPx(), 18.dp.toPx(), labelPaint, colorInt = 0xFFE3F2FD.toInt())
    text("银盘直径约 10 万光年 · 太阳距银心约 2.667 万光年", 12.dp.toPx(), 34.dp.toPx(), smallPaint)
    val barPx = 10_000f * pxPerLy
    drawLine(Color(0xFFB0BEC5), Offset(14.dp.toPx(), 44.dp.toPx()), Offset(14.dp.toPx() + barPx, 44.dp.toPx()), strokeWidth = 2f)
    text("1 万光年", 16.dp.toPx(), 56.dp.toPx(), smallPaint)

    // 右上角 45 光年真实比例近邻恒星罗盘（解决恒星尺度挤在一起的科学呈现方式）
    val insetR = min(size.width, size.height) * 0.21f
    val cc = Offset(size.width - insetR - 10.dp.toPx(), insetR + 22.dp.toPx())
    drawCircle(Color(0xDD09152B), insetR, cc)
    drawCircle(Color(0xFF2F5D8A), insetR, cc, style = Stroke(width = 1.2f))
    for (rLy in listOf(10, 20, 30, 40)) {
        drawCircle(Color(0x334FC3F7), insetR * (rLy / 45f), cc, style = Stroke(width = 1f))
    }
    drawCircle(Color(0xFFFFD54F), 3f * density, cc)
    val selStarId = if (selected.distLy < 100.0) selected.id else null
    val compassPoints = HashMap<String, Offset>()
    val shortNames = mapOf("proxima" to "比邻", "sirius" to "天狼", "altair" to "牛郎", "vega" to "织女", "trappist1" to "TRP-1")
    val labelOffsets = mapOf("proxima" to Offset(-14f, 14f), "sirius" to Offset(-20f, 26f), "altair" to Offset(14f, -16f), "vega" to Offset(14f, -30f), "trappist1" to Offset(14f, 28f))
    val starToDest = mapOf(
        "proxima" to "proxima_b", "sirius" to "sirius_orbital", "vega" to "vega_ring", "trappist1" to "trappist_e",
        "barnard" to "barnard_star", "epsilon_eridani" to "eps_eridani", "procyon" to "procyon_orb", "altair" to "altair_port"
    )
    for (s in AstroCatalog.nearbyStars) {
        if (s.distLy > 45.0) continue
        val rel = AstroCatalog.equatorialToGalacticFromSun(s.raHours, s.decDeg, s.distLy)
        val sx = cc.x + (rel.x / 45.0 * insetR).toFloat()
        val sy = cc.y - (rel.y / 45.0 * insetR).toFloat()
        val isSel = (selected.starRaHours != null && s.nameZh.take(2) == selected.nameZh.take(2)) || (selected.starRaHours == s.raHours && s.distLy < 100.0)
        if (isSel) {
            dashedLine(cc, Offset(sx, sy), Color(0xFF69F0AE), 2f)
            drawCircle(Color(0xFF69F0AE), 12.dp.toPx() * 0.5f, Offset(sx, sy), style = Stroke(width = 1.8f))
        }
        drawCircle(spectralColor(s.spectralType).let { Color(it) }, (if (isSel) 3.5f else 2.3f) * density, Offset(sx, sy))
        if (isSel || shortNames.containsKey(s.id)) {
            val off = labelOffsets[s.id] ?: Offset(8f, -8f)
            val lx = sx + off.x * density * 0.5f; val ly = sy + off.y * density * 0.5f
            if (isSel) dashedLine(Offset(sx, sy), Offset(lx, ly), Color(0x8869F0AE), 1.2f)
            text(shortNames[s.id] ?: s.nameZh.take(2), lx, ly, smallPaint, colorInt = if (isSel) 0xFF69F0AE.toInt() else 0xFFD7E6FA.toInt())
        }
        starToDest[s.id]?.let { did -> hits[did] = Offset(sx, sy) to 10.dp.toPx() }
    }
    pillLabel("45光年罗盘·外圈45ly每圈15ly", cc.x, cc.y + insetR + 14.dp.toPx(), bg = 0xAA10264A.toInt(), fg = 0xFFB3E5FC.toInt(), sizePx = 8f, density = density)

    // 左下角选中目标参数卡
    val cardW = size.width * 0.46f
    drawRoundRect(Color(0xC4101E3C), topLeft = Offset(10.dp.toPx(), size.height - 62.dp.toPx()), size = Size(cardW, 52.dp.toPx()), cornerRadius = androidx.compose.ui.geometry.CornerRadius(10.dp.toPx()))
    text("目的地：" + selected.nameZh.take(11), 18.dp.toPx(), size.height - 44.dp.toPx(), labelPaint, colorInt = 0xFFFFFFFF.toInt())
    text("距离：" + selected.distanceLabelOn(date), 18.dp.toPx(), size.height - 27.dp.toPx(), smallPaint, colorInt = 0xFF9CE8D5.toInt())
}

private fun spectralColor(type: String): Int = when {
    type.startsWith("M") -> android.graphics.Color.parseColor("#FF8A65")
    type.startsWith("K") -> android.graphics.Color.parseColor("#FFD180")
    type.startsWith("F") -> android.graphics.Color.parseColor("#FFF59D")
    type.startsWith("A") -> android.graphics.Color.parseColor("#B3E5FC")
    else -> android.graphics.Color.parseColor("#E3F2FD")
}

// ================================================================ 太阳系今日行星

private fun DrawScope.drawSolarTodayMap(
    density: Float, selected: AstroCatalog.Destination, date: LocalDate,
    hits: MutableMap<String, Pair<Offset, Float>>, labelPaint: Paint, smallPaint: Paint
) {
    val center = Offset(size.width * 0.5f, size.height * 0.52f)
    val maxOrbitR = min(size.width, size.height) * 0.41f
    val minOrbitR = 32.dp.toPx()

    text("太阳系 · $date 今日真实行星位置", 12.dp.toPx(), 18.dp.toPx(), labelPaint, colorInt = 0xFFE3F2FD.toInt())
    text("行星角度由 JPL 开普勒根数解算 · 轨道半径对数压缩展示", 12.dp.toPx(), 34.dp.toPx(), smallPaint)

    drawCircle(Brush.radialGradient(listOf(Color(0xFFFFE082), Color(0xFFFF8F00), Color(0x00FF6F00)), center, 26.dp.toPx()), 26.dp.toPx(), center)
    drawCircle(Color(0xFFFFF59D), 11.dp.toPx(), center)

    val planetMeta = listOf(
        Triple("mercury", "水星", Color(0xFFB0BEC5)), Triple("venus", "金星", Color(0xFFFFCC80)),
        Triple("earth", "地球", Color(0xFF4FC3F7)), Triple("mars", "火星", Color(0xFFFF7043)),
        Triple("jupiter", "木星", Color(0xFFFFCA28)), Triple("saturn", "土星", Color(0xFFFFE082)),
        Triple("uranus", "天王星", Color(0xFF80DEEA)), Triple("neptune", "海王星", Color(0xFF5C6BC0))
    )
    val keyToDestId = mapOf(
        "mercury" to "mercury_orbit", "venus" to "venus_orbit", "mars" to "mars_utyopia",
        "jupiter" to "europa", "saturn" to "saturn_ring", "uranus" to "uranus_orbit", "neptune" to "neptune_orbit"
    )
    val positions = HashMap<String, Offset>()
    val aMap = HashMap<String, Double>()
    for ((k, name, col) in planetMeta) {
        val pos = AstroCatalog.planetHeliocentricAu(k, date)
        val a = AstroCatalog.planetElements[k]!!.a0
        aMap[k] = a
        val rFrac = ln(a + 0.4) / ln(30.5)
        val r = minOrbitR + (maxOrbitR - minOrbitR) * rFrac.toFloat()
        drawCircle(col.copy(alpha = 0.28f), r, center, style = Stroke(width = 1.2f))
        val ang = atan2(pos.y, pos.x)
        val px = center.x + (r * cos(ang)).toFloat()
        val py = center.y + (r * sin(ang)).toFloat()
        positions[k] = Offset(px, py)
        drawCircle(col, (if (k == "earth") 6.5f else 4.5f) * density, Offset(px, py))
        if (k == "earth") {
            drawCircle(Color(0xFF69F0AE), 11.dp.toPx(), Offset(px, py), style = Stroke(width = 1.5f))
        }
        text(name + (if (k == "earth") "(出发)" else ""), px + 7.dp.toPx(), py - 5.dp.toPx(), smallPaint, colorInt = if (k == "earth") 0xFF80CBC4.toInt() else 0xFFECEFF1.toInt())
        keyToDestId[k]?.let { did -> hits[did] = Offset(px, py) to 18.dp.toPx() }
    }

    val targetKey = selected.planetKey
    if (targetKey != null && positions.containsKey(targetKey)) {
        val e = positions["earth"]!!
        val t = positions[targetKey]!!
        // 从地球位置到目标行星位置画平滑转移弧线
        val mid = Offset((e.x + t.x) / 2, (e.y + t.y) / 2)
        val ctrl = Offset(mid.x + (center.x - mid.x) * 0.35f, mid.y + (center.y - mid.y) * 0.35f)
        val path = Path().apply {
            moveTo(e.x, e.y)
            quadraticBezierTo(ctrl.x, ctrl.y, t.x, t.y)
        }
        drawPath(path, Color(0xFF69F0AE), style = Stroke(width = 2.4f * density, pathEffect = PathEffect.dashPathEffect(floatArrayOf(9f, 7f), 0f)))
        pillLabel("今日星地距 " + selected.distanceLabelOn(date), (e.x + t.x) / 2, min(e.y, t.y) - 18.dp.toPx(), bg = 0xAA10382B.toInt(), fg = 0xFFA5F3C6.toInt(), sizePx = 9f, density = density)
        drawCircle(Color(selected.colorArgb), 16.dp.toPx(), t, style = Stroke(width = 2f))
    } else if (targetKey == "moon") {
        val e = positions["earth"] ?: center
        drawCircle(Color(0x88CFD8DC), 26.dp.toPx(), e, style = Stroke(width = 1.2f))
        drawCircle(Color(0xFFECEFF1), 5.dp.toPx(), Offset(e.x + 20.dp.toPx(), e.y - 16.dp.toPx()))
        dashedLine(e, Offset(e.x + 20.dp.toPx(), e.y - 16.dp.toPx()), Color(0xFF69F0AE), 2f)
        pillLabel("地月平均距 384,400 km", e.x, e.y - 34.dp.toPx(), bg = 0xAA102A43.toInt(), sizePx = 9f, density = density)
    }

    // 底部信息卡
    drawRoundRect(Color(0xC4101E3C), topLeft = Offset(10.dp.toPx(), size.height - 62.dp.toPx()), size = Size(size.width - 20.dp.toPx(), 52.dp.toPx()), cornerRadius = androidx.compose.ui.geometry.CornerRadius(10.dp.toPx()))
    text("目的地：" + selected.nameZh + " ｜ 今日航程距离：" + selected.distanceLabelOn(date), 18.dp.toPx(), size.height - 40.dp.toPx(), labelPaint, colorInt = 0xFFFFFFFF.toInt())
    text(selected.orbitalHeightOrPeriodZh, 18.dp.toPx(), size.height - 23.dp.toPx(), smallPaint, colorInt = 0xFF9CE8D5.toInt())
}

// ================================================================ 近地轨道

/** 简化大陆折线（经纬度坐标对，自绘示意大陆轮廓，不引入外部地图数据文件）。 */
private val simplifiedContinents: List<List<Pair<Double, Double>>> = listOf(
    // 亚欧非大陆东半球轮廓
    listOf(
        Pair(-10.0, 36.0), Pair(0.0, 43.0), Pair(10.0, 44.0), Pair(20.0, 40.0), Pair(28.0, 41.0), Pair(36.0, 36.0),
        Pair(44.0, 30.0), Pair(56.0, 25.0), Pair(68.0, 24.0), Pair(78.0, 8.0), Pair(80.0, 22.0), Pair(90.0, 22.0),
        Pair(98.0, 12.0), Pair(104.0, 2.0), Pair(108.0, 12.0), Pair(109.0, 20.0), Pair(121.0, 25.0), Pair(122.0, 32.0),
        Pair(120.0, 40.0), Pair(130.0, 43.0), Pair(140.0, 50.0), Pair(160.0, 60.0), Pair(170.0, 66.0), Pair(140.0, 72.0),
        Pair(100.0, 76.0), Pair(60.0, 70.0), Pair(30.0, 70.0), Pair(10.0, 62.0), Pair(5.0, 55.0), Pair(-8.0, 50.0), Pair(-10.0, 36.0)
    ),
    // 非洲
    listOf(
        Pair(-17.0, 15.0), Pair(-16.0, 22.0), Pair(-6.0, 36.0), Pair(10.0, 37.0), Pair(20.0, 32.0), Pair(32.0, 31.0),
        Pair(43.0, 12.0), Pair(51.0, 11.0), Pair(40.0, -8.0), Pair(35.0, -24.0), Pair(28.0, -34.0), Pair(18.0, -35.0),
        Pair(12.0, -18.0), Pair(9.0, -2.0), Pair(2.0, 5.0), Pair(-8.0, 5.0), Pair(-17.0, 15.0)
    ),
    // 北美
    listOf(
        Pair(-165.0, 65.0), Pair(-140.0, 70.0), Pair(-110.0, 72.0), Pair(-80.0, 62.0), Pair(-60.0, 50.0), Pair(-75.0, 35.0),
        Pair(-82.0, 25.0), Pair(-97.0, 25.0), Pair(-105.0, 20.0), Pair(-90.0, 15.0), Pair(-80.0, 8.0), Pair(-85.0, 12.0),
        Pair(-105.0, 22.0), Pair(-118.0, 33.0), Pair(-124.0, 48.0), Pair(-140.0, 60.0), Pair(-165.0, 65.0)
    ),
    // 南美
    listOf(
        Pair(-80.0, 8.0), Pair(-62.0, 10.0), Pair(-48.0, 0.0), Pair(-35.0, -6.0), Pair(-40.0, -20.0), Pair(-53.0, -34.0),
        Pair(-65.0, -45.0), Pair(-70.0, -54.0), Pair(-74.0, -46.0), Pair(-72.0, -20.0), Pair(-80.0, -5.0), Pair(-80.0, 8.0)
    ),
    // 澳大利亚
    listOf(
        Pair(114.0, -22.0), Pair(124.0, -14.0), Pair(136.0, -12.0), Pair(146.0, -18.0), Pair(153.0, -28.0), Pair(146.0, -39.0),
        Pair(132.0, -33.0), Pair(115.0, -34.0), Pair(114.0, -22.0)
    ),
    // 格陵兰
    listOf(
        Pair(-50.0, 60.0), Pair(-42.0, 72.0), Pair(-20.0, 78.0), Pair(-55.0, 80.0), Pair(-68.0, 76.0), Pair(-50.0, 60.0)
    )
)

private fun DrawScope.drawOrbitMap(
    density: Float, selected: AstroCatalog.Destination, date: LocalDate,
    hits: MutableMap<String, Pair<Offset, Float>>, labelPaint: Paint, smallPaint: Paint,
    selectedSite: AstroCatalog.LaunchSite? = null, clat: Double = 22.0, clon: Double = 108.0, tickMs: Long = System.currentTimeMillis()
) {
    val center = Offset(size.width * 0.48f, size.height * 0.52f)
    val rEarth = min(size.width, size.height) * 0.27f

    text("近地轨道 · 球面正射投影与真实轨道倾角", 12.dp.toPx(), 18.dp.toPx(), labelPaint, colorInt = 0xFFE3F2FD.toInt())
    text("地球昼夜晨昏按当前太阳直射点近似 · 轨道后半圈自动半透遮挡", 12.dp.toPx(), 34.dp.toPx(), smallPaint)

    // 先画轨道后半圈（在地球后面）
    val nowMs = tickMs
    val stations = listOf(
        Triple("tianhe", "天宫 41.5°", 41.5),
        Triple("iss", "ISS 51.6°", 51.6),
        Triple("sun_sync_orbit", "太阳同步 98.2°", 98.2),
        Triple("beidou_meo", "北斗中轨 55°", 55.0)
    )
    data class OrbitSeg(val a: Offset, val b: Offset, val behind: Boolean)
    val stationPaths = stations.map { (id, label, inc) ->
        val rOrb = when (id) {
            "tianhe" -> rEarth * 1.30f
            "iss" -> rEarth * 1.40f
            "sun_sync_orbit" -> rEarth * 1.56f
            else -> rEarth * 1.78f
        }
        val pts = (0..120).map { k ->
            val u = k * (2 * PI / 120.0)
            // 三维轨道点：轨道面绕 X 轴旋转倾角 i，再绕 Y 轴轻微旋转使倾角清晰立体
            val x0 = cos(u) * rOrb
            val z0 = sin(u) * rOrb
            val y1 = z0 * sin(inc * PI / 180.0)
            val z1 = z0 * cos(inc * PI / 180.0)
            // 绕观察竖直轴偏转 -20° 让椭圆立体感可见
            val yaw = -22.0 * PI / 180.0
            val x2 = (x0 * cos(yaw) + z1 * sin(yaw)).toFloat()
            val z2 = (-x0 * sin(yaw) + z1 * cos(yaw)).toFloat()
            Triple(Offset(center.x + x2, center.y - y1.toFloat()), z2, Offset(center.x + x2, center.y - y1.toFloat()).getDistance() < rEarth)
        }
        // 画后半圈（z < 0）
        for (k in 0 until pts.size - 1) {
            val p1 = pts[k]; val p2 = pts[k + 1]
            if (p1.second < 0f) {
                drawLine(Color(0x334FC3F7), p1.first, p2.first, strokeWidth = 1.4f)
            }
        }
        Pair(id to (label to rOrb), pts)
    }

    // 地球球体与大气光晕
    drawCircle(Color(0x3338BDF8), rEarth + 10.dp.toPx() * 0.5f, center)
    drawCircle(Brush.radialGradient(listOf(Color(0xFF2E8BE6), Color(0xFF154C8A), Color(0xFF0A2342)), Offset(center.x - rEarth * 0.3f, center.y - rEarth * 0.3f), rEarth * 1.4f), rEarth, center)

    // 经纬网格
    for (lat in listOf(-60.0, -30.0, 0.0, 30.0, 60.0)) {
        var prev: Offset? = null
        for (lon in -180..180 step 4) {
            val (x, y, vis) = StarMapMath.orthographicProject(lat, lon.toDouble(), clat, clon)
            if (vis) {
                val p = Offset(center.x + (x * rEarth).toFloat(), center.y + (y * rEarth).toFloat())
                if (prev != null) drawLine(Color(0x445EA8E8), prev!!, p, strokeWidth = 0.8f)
                prev = p
            } else prev = null
        }
    }

    // 自绘大陆多边形
    for (poly in simplifiedContinents) {
        val proj = poly.map { (lon, lat) ->
            val (x, y, vis) = StarMapMath.orthographicProject(lat, lon, clat, clon)
            Triple(Offset(center.x + (x * rEarth).toFloat(), center.y + (y * rEarth).toFloat()), vis, 0)
        }
        for (i in 0 until proj.size - 1) {
            if (proj[i].second && proj[i + 1].second) {
                drawLine(Color(0xFF5AA469), proj[i].first, proj[i + 1].first, strokeWidth = 2.2f * density)
            }
        }
    }

    // 晨昏夜半球阴影（用暗色圆盘叠加在背阳侧近似方向）
    val decl = StarMapMath.solarDeclinationDegExact(date.dayOfYear)
    val nightDirX = -cos(decl * PI / 180.0).toFloat() * 0.45f
    drawCircle(Brush.radialGradient(listOf(Color(0x8810182E), Color(0x0010182E)), Offset(center.x + rEarth * nightDirX, center.y + rEarth * 0.1f), rEarth * 1.2f), rEarth, center)

    // 发射场标注（真实经纬度投影；选中母港画脉冲瞄准环与高亮连线）
    val pulseT = ((tickMs / 1000.0) % 1.6) / 1.6
    for (site in AstroCatalog.launchSites) {
        val (x, y, vis) = StarMapMath.orthographicProject(site.latDeg, site.lonDeg, clat, clon)
        if (vis) {
            val p = Offset(center.x + (x * rEarth).toFloat(), center.y + (y * rEarth).toFloat())
            val isSelSite = site.id == selectedSite?.id
            if (isSelSite) {
                drawCircle(Color(0xFFFFD54F).copy(alpha = (0.75 * (1.0 - pulseT)).toFloat()), (6.0 + pulseT * 22.0).toFloat() * density * 0.5f, p, style = Stroke(width = 2f))
                drawCircle(Color(0xFFFFD54F), 7f * density * 0.7f, p, style = Stroke(width = 1.8f * density))
                // 发射方位瞄准短线（自母港向外伸出）
                drawLine(Color(0xFFFFE082), p, Offset(p.x + 16f * density * 0.5f, p.y - 14f * density * 0.5f), strokeWidth = 2f)
            }
            drawCircle(if (isSelSite) Color(0xFFFFD54F) else Color(0xFFFFB74D), (if (isSelSite) 4.2f else 3.2f) * density, p)
            text(site.nameZh.take(2), p.x + 6f, p.y - 6f, smallPaint, colorInt = if (isSelSite) 0xFFFFE082.toInt() else 0xFFFFCC80.toInt())
        }
    }

    // 轨道前半圈与卫星实时位置
    for (entry in stationPaths) {
        val id = entry.first.first
        val label = entry.first.second.first
        val pts = entry.second
        val isSel = selected.id == id
        val col = when (id) {
            "tianhe" -> Color(0xFF4FC3F7)
            "iss" -> Color(0xFFB39DDB)
            "sun_sync_orbit" -> Color(0xFF4DD0E1)
            else -> Color(0xFFFFB74D)
        }
        for (k in 0 until pts.size - 1) {
            val p1 = pts[k]; val p2 = pts[k + 1]
            if (p1.second >= 0f) {
                drawLine(col.copy(alpha = if (isSel) 0.95f else 0.55f), p1.first, p2.first, strokeWidth = if (isSel) 2.6f else 1.5f)
            }
        }
        // 当前时刻卫星相位（圆轨道周期近似）
        val periodMs = when (id) {
            "tianhe" -> 92.0 * 60_000.0
            "iss" -> 93.0 * 60_000.0
            "sun_sync_orbit" -> 98.0 * 60_000.0
            else -> 756.0 * 60_000.0
        }
        val phaseOffset = when (id) {
            "tianhe" -> 0.0
            "iss" -> 0.24
            "sun_sync_orbit" -> 0.48
            else -> 0.72
        }
        val uNow = ((nowMs % periodMs.toLong()) / periodMs + phaseOffset) * 2 * PI
        val idx = ((uNow / (2 * PI) * 120).toInt()).coerceIn(0, 118)
        val satPos = pts[idx].first
        drawCircle(Color.White, 4.dp.toPx(), satPos)
        drawCircle(col, 6.dp.toPx() * 0.5f, satPos)
        pillLabel(label, satPos.x, satPos.y - 16.dp.toPx(), bg = if (isSel) 0xEE0E4F45.toInt() else 0xAA10233F.toInt(), sizePx = 8.5f, density = density)
        hits[id] = satPos to 20.dp.toPx()
    }

    // 底部信息卡
    drawRoundRect(Color(0xC4101E3C), topLeft = Offset(10.dp.toPx(), size.height - 62.dp.toPx()), size = Size(size.width - 20.dp.toPx(), 52.dp.toPx()), cornerRadius = androidx.compose.ui.geometry.CornerRadius(10.dp.toPx()))
    text("目的地：" + selected.nameZh + (selectedSite?.let { " ｜ 母港：" + it.nameZh.take(2) } ?: ""), 18.dp.toPx(), size.height - 40.dp.toPx(), labelPaint, colorInt = 0xFFFFFFFF.toInt())
    text(selected.orbitalHeightOrPeriodZh + " · 点轨道星标选目的地", 18.dp.toPx(), size.height - 23.dp.toPx(), smallPaint, colorInt = 0xFF9CE8D5.toInt())
}

/**
 * 母港定位小地球（嵌在发射母港选择区上方）：
 * 点击不同发射场，地球正射投影平滑自转到该母港上空居中，并显示脉冲信标、发射方位箭头与母港坐标卡片。
 */
@androidx.compose.runtime.Composable
fun LaunchSiteGlobePreview(site: AstroCatalog.LaunchSite, modifier: Modifier = Modifier) {
    val density = LocalDensity.current.density
    val latAnim = remember { androidx.compose.animation.core.Animatable(site.latDeg.toFloat()) }
    val lonAnim = remember { androidx.compose.animation.core.Animatable(site.lonDeg.toFloat()) }
    androidx.compose.runtime.LaunchedEffect(site.id) {
        val curLon = lonAnim.value
        val targetLon = site.lonDeg.toFloat()
        val diff = ((targetLon - curLon + 540f) % 360f + 360f) % 360f - 180f
        launch { latAnim.animateTo(site.latDeg.toFloat(), androidx.compose.animation.core.tween(900, easing = androidx.compose.animation.core.FastOutSlowInEasing)) }
        launch { lonAnim.animateTo(curLon + diff, androidx.compose.animation.core.tween(900, easing = androidx.compose.animation.core.FastOutSlowInEasing)) }
    }
    var pulseTick by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(0L) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(80L)
            pulseTick = System.currentTimeMillis()
        }
    }

    androidx.compose.foundation.layout.Row(
        modifier = modifier.background(Brush.linearGradient(listOf(Color(0xFF0E1B36), Color(0xFF15294F))), RoundedCornerShape(16.dp)),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
    ) {
        Canvas(Modifier.size(width = 142.dp, height = 136.dp)) {
            val w = size.width; val h = size.height
            val center = Offset(w * 0.5f, h * 0.5f)
            val rEarth = min(w, h) * 0.38f
            val clat = latAnim.value.toDouble()
            val clon = lonAnim.value.toDouble()
            drawCircle(Color(0x4438BDF8), rEarth + 8.dp.toPx() * 0.5f, center)
            drawCircle(Brush.radialGradient(listOf(Color(0xFF2E8BE6), Color(0xFF154C8A), Color(0xFF0A2342)), Offset(center.x - rEarth * 0.3f, center.y - rEarth * 0.3f), rEarth * 1.4f), rEarth, center)
            // 经纬网格
            for (lat in listOf(-60.0, -30.0, 0.0, 30.0, 60.0)) {
                var prev: Offset? = null
                for (lon in -180..180 step 5) {
                    val (x, y, vis) = StarMapMath.orthographicProject(lat, lon.toDouble(), clat, clon)
                    if (vis) {
                        val p = Offset(center.x + (x * rEarth).toFloat(), center.y + (y * rEarth).toFloat())
                        if (prev != null) drawLine(Color(0x445EA8E8), prev!!, p, strokeWidth = 0.8f)
                        prev = p
                    } else prev = null
                }
            }
            // 大陆轮廓（经纬折线，背面点跳过并断线防横穿地球）
            for (poly in simplifiedContinents) {
                var prev: Offset? = null
                for ((lon, lat) in poly) {
                    val (x, y, vis) = StarMapMath.orthographicProject(lat, lon, clat, clon)
                    if (vis) {
                        val p = Offset(center.x + (x * rEarth).toFloat(), center.y + (y * rEarth).toFloat())
                        if (prev != null) drawLine(Color(0xFF5AA469), prev!!, p, strokeWidth = 2.6f)
                        prev = p
                    } else prev = null
                }
            }
            // 中心十字准星
            drawLine(Color(0x66FFD54F), Offset(center.x - 9.dp.toPx(), center.y), Offset(center.x + 9.dp.toPx(), center.y), strokeWidth = 1.2f)
            drawLine(Color(0x66FFD54F), Offset(center.x, center.y - 9.dp.toPx()), Offset(center.x, center.y + 9.dp.toPx()), strokeWidth = 1.2f)
            // 四个母港标注 + 选中母港信标
            val pulse = ((pulseTick % 1500L) / 1500f)
            for (s in AstroCatalog.launchSites) {
                val (x, y, vis) = StarMapMath.orthographicProject(s.latDeg, s.lonDeg, clat, clon)
                if (vis) {
                    val p = Offset(center.x + (x * rEarth).toFloat(), center.y + (y * rEarth).toFloat())
                    val sel = s.id == site.id
                    if (sel) {
                        drawCircle(Color(0xFFFFD54F).copy(alpha = 0.85f * (1f - pulse)), (5f + pulse * 22f) * density, p, style = Stroke(width = 2f))
                        drawCircle(Color(0xFFFFD54F), rEarth * 0.11f, p, style = Stroke(width = 1.6f))
                    }
                    drawCircle(if (sel) Color(0xFFFFD54F) else Color(0xB3FFB74D), (if (sel) 3.8f else 2.4f) * density, p)
                }
            }
        }
        androidx.compose.foundation.layout.Column(
            Modifier.weight(1f).padding(end = 12.dp, top = 8.dp, bottom = 8.dp),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(3.dp)
        ) {
            com.zhaoxi.app.ui.components.Text("🛰 母港定位地球 · 自转对准上空", fontFamily = com.zhaoxi.app.ui.theme.Sans, fontSize = 10.sp, color = Color(0xFF80DEEA))
            com.zhaoxi.app.ui.components.Text(site.nameZh, fontFamily = com.zhaoxi.app.ui.theme.Display, fontSize = 14.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, color = Color(0xFFFFE082), maxLines = 1)
            com.zhaoxi.app.ui.components.Text(String.format(java.util.Locale.US, "%.3f°N · %.3f°E", site.latDeg, site.lonDeg), fontFamily = com.zhaoxi.app.ui.theme.Sans, fontSize = 10.sp, color = Color(0xFFE3F2FD))
            com.zhaoxi.app.ui.components.Text(site.noteZh, fontFamily = com.zhaoxi.app.ui.theme.Sans, fontSize = 10.sp, lineHeight = 14.sp, color = Color(0xFFCFD8DC), maxLines = 3)
        }
    }
}

// ================================================================ 标准中国地图（含台湾岛、南海诸岛附图与 10 段断续线）

private class AlbersChinaProjection(
    lonMin: Double, lonMax: Double, latMin: Double, latMax: Double,
    private val areaLeft: Float, private val areaTop: Float, private val areaW: Float, private val areaH: Float
) {
    private val phi1 = Math.toRadians(25.0)
    private val phi2 = Math.toRadians(47.0)
    private val phi0 = Math.toRadians(35.0)
    private val lam0 = Math.toRadians(105.0)
    private val n = 0.5 * (kotlin.math.sin(phi1) + kotlin.math.sin(phi2))
    private val c = kotlin.math.cos(phi1) * kotlin.math.cos(phi1) + 2 * n * kotlin.math.sin(phi1)
    private val rho0 = kotlin.math.sqrt(c - 2 * n * kotlin.math.sin(phi0)) / n

    private fun raw(lon: Double, lat: Double): Pair<Double, Double> {
        val phi = Math.toRadians(lat)
        val lam = Math.toRadians(lon)
        val rho = kotlin.math.sqrt(kotlin.math.max(0.0, c - 2 * n * kotlin.math.sin(phi))) / n
        val theta = n * (lam - lam0)
        return Pair(rho * kotlin.math.sin(theta), rho0 - rho * kotlin.math.cos(theta))
    }

    private val minX: Double
    private val maxX: Double
    private val minY: Double
    private val maxY: Double
    val scale: Float

    init {
        var x0 = Double.MAX_VALUE; var x1 = -Double.MAX_VALUE; var y0 = Double.MAX_VALUE; var y1 = -Double.MAX_VALUE
        for (lon in listOf(lonMin, (lonMin+lonMax)/2, lonMax)) {
            for (lat in listOf(latMin, (latMin+latMax)/2, latMax)) {
                val (x, y) = raw(lon, lat)
                if (x < x0) x0 = x; if (x > x1) x1 = x
                if (y < y0) y0 = y; if (y > y1) y1 = y
            }
        }
        minX = x0; maxX = x1; minY = y0; maxY = y1
        scale = kotlin.math.min(areaW / (maxX - minX).toFloat(), areaH / (maxY - minY).toFloat())
    }

    fun project(lon: Double, lat: Double): Offset {
        val (x, y) = raw(lon, lat)
        val px = (x - minX).toFloat() * scale + areaLeft + (areaW - (maxX - minX).toFloat() * scale) / 2f
        val py = (maxY - y).toFloat() * scale + areaTop + (areaH - (maxY - minY).toFloat() * scale) / 2f
        return Offset(px, py)
    }
}

private fun DrawScope.drawChinaPoly(
    ring: List<Pair<Double, Double>>,
    proj: (Double, Double) -> Offset,
    fillColor: Color?,
    strokeColor: Color?,
    strokeWidthPx: Float
) {
    if (ring.size < 3) return
    val path = androidx.compose.ui.graphics.Path()
    val p0 = proj(ring[0].first, ring[0].second)
    path.moveTo(p0.x, p0.y)
    for (i in 1 until ring.size) {
        val p = proj(ring[i].first, ring[i].second)
        path.lineTo(p.x, p.y)
    }
    path.close()
    if (fillColor != null) drawPath(path, fillColor)
    if (strokeColor != null) {
        drawPath(path, strokeColor, style = androidx.compose.ui.graphics.drawscope.Stroke(width = strokeWidthPx, join = androidx.compose.ui.graphics.StrokeJoin.Round))
    }
}

private fun DrawScope.drawStandardChinaMap(
    data: com.zhaoxi.app.rocket.ChinaStandardMapData,
    selectedSite: AstroCatalog.LaunchSite?,
    density: Float,
    hitTargets: MutableMap<String, Pair<Offset, Float>>
) {
    val w = size.width; val h = size.height
    val landFill = Color(0xFF1C5C52)
    val provinceStroke = Color(0xFF5EEAD4).copy(alpha = 0.42f)
    val borderStroke = Color(0xFF6EE7B7)

    // 1) 主图：标准 Albers 投影（中央经线 105°E，标准纬线 25°N/47°N），放置在画布左侧约 69% 宽度，右侧专放南海诸岛附图避免遮挡台湾与文昌
    val mainProj = AlbersChinaProjection(73.0, 135.5, 17.0, 54.2, 6f * density, 8f * density, w * 0.66f, h * 0.94f)
    val projFn: (Double, Double) -> Offset = { lon, lat -> mainProj.project(lon, lat) }

    // 经纬网参考细线
    for (lon in listOf(80.0, 90.0, 100.0, 110.0, 120.0, 130.0)) {
        val a = projFn(lon, 17.5); val b = projFn(lon, 53.5)
        drawLine(Color(0xFF93C5FD).copy(alpha = 0.12f), a, b, strokeWidth = 1f)
    }
    for (lat in listOf(20.0, 30.0, 40.0, 50.0)) {
        val a = projFn(74.0, lat); val b = projFn(134.5, lat)
        drawLine(Color(0xFF93C5FD).copy(alpha = 0.12f), a, b, strokeWidth = 1f)
    }

    // 主图只绘制纬度 >= 15.8°N 的陆地与岛屿（完整含台湾岛、海南岛、澎湖列岛、钓鱼岛），低纬度南海岛礁统一由右侧标准附图呈现，防止投影外推散点
    for (prov in data.provinces) {
        for (ring in prov.rings) {
            if (ring.averageOfSecond() < 15.8) continue
            drawChinaPoly(ring, projFn, landFill, provinceStroke, 0.7f * density)
        }
    }
    // 国境线与海岸线（含台湾岛、海南岛、钓鱼岛外轮廓）统一加粗高亮
    for (ring in data.nationalRings) {
        if (ring.averageOfSecond() < 15.8) continue
        drawChinaPoly(ring, projFn, null, borderStroke, 1.7f * density)
    }

    // 图名小徽标
    drawChinaLabel("标准中国疆域图 · 台湾/南海诸岛完整", 10f * density, 14f * density, 0xFFB8F5E8.toInt(), density, align = android.graphics.Paint.Align.LEFT, sizeSp = 8.8f, bold = true)

    // 首都北京与重要地名标注
    val bj = projFn(116.407, 39.904)
    drawCircle(Color(0xFFFF5252), 4.2f * density, bj)
    drawChinaLabel("北京", bj.x + 6f * density, bj.y - 7f * density, 0xFFFFFFFF.toInt(), density, sizeSp = 9f, bold = true)

    val twPos = projFn(122.5, 23.4)
    drawChinaLabel("台湾岛", twPos.x, twPos.y, 0xFFE0F2FE.toInt(), density, sizeSp = 8.2f, align = android.graphics.Paint.Align.LEFT, bold = true)
    val hnPos = projFn(109.4, 18.6)
    drawChinaLabel("海南岛", hnPos.x, hnPos.y, 0xFFE0F2FE.toInt(), density, sizeSp = 8.0f, align = android.graphics.Paint.Align.CENTER)
    val diaoyu = projFn(123.47, 25.74)
    drawCircle(Color(0xFF6EE7B7), 2.4f * density, diaoyu)
    drawChinaLabel("钓鱼岛", diaoyu.x - 5f * density, diaoyu.y - 4f * density, 0xFFA7F3D0.toInt(), density, sizeSp = 7.5f, align = android.graphics.Paint.Align.RIGHT)

    // 中国四大航天发射场精确经纬度标注（可点击切换母港）
    for (site in AstroCatalog.launchSites) {
        val p = projFn(site.lonDeg, site.latDeg)
        val selected = selectedSite?.id == site.id
        if (selected) drawCircle(Color(0xFFFDE047).copy(alpha = 0.35f), 10f * density, p)
        drawCircle(if (selected) Color(0xFFFDE047) else Color(0xFF22D3EE), 4.4f * density, p)
        drawCircle(Color(0xFF0B1324), 1.8f * density, p)
        // 文昌标签往左上偏避免靠近附图；其余向右偏
        val labelText = when (site.id) {
            "wenchang" -> "文昌"; "jiuquan" -> "酒泉"; "xichang" -> "西昌"; "taiyuan" -> "太原"; else -> site.nameZh.take(2)
        }
        val (dx, dy, align) = when (site.id) {
            "wenchang" -> Triple(8f * density, 11f * density, android.graphics.Paint.Align.LEFT)
            "jiuquan" -> Triple(-8f * density, -4f * density, android.graphics.Paint.Align.RIGHT)
            "taiyuan" -> Triple(-8f * density, 11f * density, android.graphics.Paint.Align.RIGHT)
            else -> Triple(-8f * density, 4f * density, android.graphics.Paint.Align.RIGHT)
        }
        drawChinaLabel(labelText, p.x + dx, p.y + dy, if (selected) 0xFFFDE047.toInt() else 0xFFFFFFFF.toInt(), density, sizeSp = 8.4f, align = align, bold = true)
        hitTargets["site:" + site.id] = Pair(p, 16f * density)
    }

    // 2) 右侧标准南海诸岛附图框（完整 10 段南海断续线 + 东沙/西沙/中沙/南沙群岛 + 曾母暗沙标注）
    val boxL = w * 0.705f
    val boxT = h * 0.06f
    val boxW = w * 0.275f
    val boxH = h * 0.88f
    drawRoundRect(Color(0xFF0B1B33), topLeft = Offset(boxL, boxT), size = Size(boxW, boxH), cornerRadius = androidx.compose.ui.geometry.CornerRadius(6f * density))
    drawRoundRect(Color(0xFF5EEAD4).copy(alpha = 0.7f), topLeft = Offset(boxL, boxT), size = Size(boxW, boxH), cornerRadius = androidx.compose.ui.geometry.CornerRadius(6f * density), style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.2f * density))

    val lonA = 105.5; val lonB = 123.0
    val latA = 2.5; val latB = 24.5
    val padX = 5f * density
    val titleH = 16f * density
    val innerL = boxL + padX
    val innerT = boxT + titleH
    val innerW = boxW - padX * 2
    val innerH = boxH - titleH - 5f * density
    val sx = innerW / (lonB - lonA).toFloat()
    val sy = innerH / (latB - latA).toFloat()
    val insetProj: (Double, Double) -> Offset = { lon, lat ->
        Offset(innerL + ((lon - lonA) * sx).toFloat(), innerT + ((latB - lat) * sy).toFloat())
    }

    // 南海诸岛岛屿多边形（从省份多边形里过滤落在南海附图框内的多边形）
    val insetFill = Color(0xFF2DD4BF).copy(alpha = 0.85f)
    for (prov in data.provinces) {
        for (ring in prov.rings) {
            val inBox = ring.all { it.first in (lonA - 0.5)..(lonB + 0.5) && it.second in (latA - 0.5)..(latB + 0.5) }
            if (inBox) drawChinaPoly(ring, insetProj, insetFill, null, 1f)
        }
    }
    // 南沙群岛主要群岛岛礁点群加亮（确保南沙群岛成片清晰可见）
    for (rc in com.zhaoxi.app.rocket.ChinaStandardMapData.nanshaReefs) {
        val rp = insetProj(rc.first, rc.second)
        drawCircle(Color(0xFF5EEAD4), 1.6f * density, rp)
    }

    // 完整 10 段南海断续线（亮金色短粗段）
    for (seg in data.dashedLinePolys) {
        drawChinaPoly(seg, insetProj, Color(0xFFFDE047), null, 1f)
    }

    // 附图内文字标注（全部固定高对比浅色，不随主题翻转）
    drawChinaLabel("南海诸岛", boxL + boxW / 2f, boxT + 11f * density, 0xFFFDE047.toInt(), density, sizeSp = 8.8f, align = android.graphics.Paint.Align.CENTER, bold = true)
    drawChinaLabel("海南岛", insetProj(109.8, 19.2).x, insetProj(109.8, 19.2).y, 0xFFE0F2FE.toInt(), density, sizeSp = 6.5f, align = android.graphics.Paint.Align.CENTER)
    val lNansha = insetProj(116.4, 7.6)
    drawChinaLabel("南沙群岛", lNansha.x, lNansha.y, 0xFFFFFFFF.toInt(), density, sizeSp = 7.2f, align = android.graphics.Paint.Align.CENTER, bold = true)
    val lXisha = insetProj(111.2, 16.4)
    drawChinaLabel("西沙", lXisha.x, lXisha.y, 0xFFE0F2FE.toInt(), density, sizeSp = 6.4f, align = android.graphics.Paint.Align.RIGHT)
    val lZhongsha = insetProj(119.4, 15.0)
    drawChinaLabel("中沙", lZhongsha.x, lZhongsha.y, 0xFFE0F2FE.toInt(), density, sizeSp = 6.4f, align = android.graphics.Paint.Align.LEFT)
    val lDongsha = insetProj(117.2, 20.7)
    drawChinaLabel("东沙", lDongsha.x, lDongsha.y, 0xFFE0F2FE.toInt(), density, sizeSp = 6.4f, align = android.graphics.Paint.Align.LEFT)
    val zengmu = insetProj(112.3, 3.97)
    drawCircle(Color(0xFFFDE047), 2f * density, zengmu)
    val lZeng = insetProj(113.0, 3.6)
    drawChinaLabel("曾母暗沙", lZeng.x, lZeng.y, 0xFFFDE047.toInt(), density, sizeSp = 6.4f, align = android.graphics.Paint.Align.CENTER)
}

private fun DrawScope.drawChinaLabel(
    s: String, x: Float, y: Float, colorInt: Int, density: Float,
    sizeSp: Float = 8.5f, align: android.graphics.Paint.Align = android.graphics.Paint.Align.LEFT, bold: Boolean = false
) {
    val p = android.graphics.Paint().apply {
        isAntiAlias = true
        textSize = sizeSp * density
        color = colorInt
        textAlign = align
        if (bold) typeface = android.graphics.Typeface.DEFAULT_BOLD
        setShadowLayer(3f * density, 0f, 0f, 0xCC020617.toInt())
    }
    drawContext.canvas.nativeCanvas.drawText(s, x, y, p)
}

private fun List<Pair<Double, Double>>.averageOfSecond(): Double = if (isEmpty()) 0.0 else map { it.second }.average()
