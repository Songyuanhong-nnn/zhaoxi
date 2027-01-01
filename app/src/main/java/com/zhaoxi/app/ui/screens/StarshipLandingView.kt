package com.zhaoxi.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhaoxi.app.data.astro.AstroCatalog
import com.zhaoxi.app.rocket.RocketFlightLogic
import com.zhaoxi.app.rocket.StarshipTextureCatalog
import com.zhaoxi.app.ui.components.Text
import com.zhaoxi.app.ui.theme.CardWhite
import com.zhaoxi.app.ui.theme.Display
import com.zhaoxi.app.ui.theme.Ink
import com.zhaoxi.app.ui.theme.InkSoft
import com.zhaoxi.app.ui.theme.Lime
import com.zhaoxi.app.ui.theme.Sans
import com.zhaoxi.app.ui.theme.Teal
import com.zhaoxi.app.ui.theme.TealStrong
import java.time.LocalDate
import java.util.Locale
import kotlin.math.sin

/**
 * 星舰抵达前「对接 / 着陆」动画页（原创贴图版）：
 * - 空间站目的地（DestKind.SPACE_STATION）：星舰贴图沿对接走廊平滑靠近空间站贴图，减速缓冲 → 对接环捕获锁紧 → 气闸联通；
 * - 月球/行星/恒星与银心泊位：星舰反推减速下降、着陆腿触地、扬尘粒子环扩散、舱外信标点亮（恒星/银心为星港泊位捕获）。
 * 总时长约 6.5 秒后自动进入圆满完成页（也可点按钮提前进入）。
 */
@Composable
internal fun StageLandingDockingView(
    dest: AstroCatalog.Destination,
    rocketModel: AstroCatalog.RocketModel,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val totalMs = 6_800L
    val latestDone by rememberUpdatedState(onFinished)
    var elapsedMs by remember { mutableFloatStateOf(0f) }
    var finishedCalled by remember { mutableStateOf(false) }
    val hullTex = rememberStarshipTexture(StarshipTextureCatalog.rocketHull(rocketModel.id))
    val bodyTex = rememberStarshipTexture(StarshipTextureCatalog.body(dest.id))
        ?: rememberStarshipTexture(StarshipTextureCatalog.kindFallback(dest.kind))
    val plumeTex = rememberStarshipTexture(StarshipTextureCatalog.PLUME_FLAME)
    val isDocking = dest.kind == AstroCatalog.DestKind.SPACE_STATION

    LaunchedEffect(Unit) {
        var lastMs = -1L
        var acc = 0f
        while (acc < totalMs.toFloat()) {
            val now = androidx.compose.runtime.withFrameMillis { it }
            if (lastMs < 0L) lastMs = now
            acc += (now - lastMs).coerceIn(0L, 80L).toFloat()
            lastMs = now
            elapsedMs = acc.coerceAtMost(totalMs.toFloat())
        }
        if (!finishedCalled) { finishedCalled = true; latestDone() }
    }

    val u = (elapsedMs / totalMs).coerceIn(0f, 1f)
    // 阶段细分：远距相位对准 → 中距减速靠拢 → 对接环导向捕获（12 锁依次闭合） → 刚性密封与气闸联通
    val stageZh = when {
        isDocking -> when {
            u < 0.24f -> "① 远距接近 · 对接轴相位对准"
            u < 0.50f -> "② 中距靠拢 · 相对速度降至 0.2 m/s"
            u < 0.78f -> "③ 近距捕获 · 对接环缓冲与 12 锁闭合"
            else -> "④ 密封联通 · 气闸压力平衡完成"
        }
        else -> when {
            u < 0.28f -> "① 主发动机反推减速 · 进入最终下降段"
            u < 0.58f -> "② 着陆腿展开 · 地形相对导航避障"
            u < 0.82f -> "③ 缓速触地 · 反推缓冲熄火与扬尘扩散"
            else -> if (dest.kind == AstroCatalog.DestKind.STAR_SYSTEM || dest.kind == AstroCatalog.DestKind.GALACTIC_CORE) "④ 星港泊位捕获完成 · 舱外信标点亮"
            else "④ 扬尘落定 · 舱外信标点亮，准备出舱"
        }
    }

    // 遥测读数（直接计算瞬时刷新，不使用文字 Crossfade 动画）
    val appr = (u / 0.76f).coerceIn(0f, 1f)
    val ease = (1.0 - Math.pow(1.0 - appr.toDouble(), 2.3)).toFloat()
    val distM = if (isDocking) (if (u >= 0.78f) 0f else (480f * Math.pow((1.0 - ease).toDouble(), 1.7).toFloat())) else (900f * (1f - appr) * (1f - appr))
    val speedMs = if (isDocking) (if (u >= 0.78f) 0f else (1.65f * (1f - ease) * (1f - ease) + 0.02f * (1f - u))) else (if (u >= 0.82f) 0f else (8.5f * (1f - ease) + 0.2f))
    val alignDeg = if (isDocking) (3.2f * (1f - ease) * (if (u < 0.85f) 1f else 0f)).coerceAtLeast(0f) else 0f
    val densityX = if (isDocking) (sin(elapsedMs * 0.0028).toFloat() * 14f * (1f - ease)) else 0f

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Color(0xFF141D3D)).border(1.dp, Color(0xFF4FC3F7).copy(alpha = 0.5f), RoundedCornerShape(24.dp)).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (isDocking) "🛰 与空间站对接中" else "🛬 目的地着陆缓冲中", fontFamily = Display, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.weight(1f))
                Text(dest.nameZh.take(10), fontFamily = Sans, fontSize = 10.sp, color = Lime, maxLines = 1)
            }

            // 遥测三格（深底亮字高对比，等宽数字无 Crossfade 直接变化）
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    (if (isDocking) "相对距离" else "离地高度") to (if (distM >= 100) String.format(Locale.US, "%.0f m", distM) else String.format(Locale.US, "%.1f m", distM)),
                    (if (isDocking) "接近速度" else "下降速度") to String.format(Locale.US, "%.2f m/s", speedMs.coerceAtLeast(0f)),
                    (if (isDocking) "轴向偏差" else "舱体倾角") to String.format(Locale.US, "%.1f°", if (isDocking) alignDeg else (2.4f * (1f - ease)).coerceAtLeast(0f))
                ).forEach { (lbl, valStr) ->
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(Color(0xFF1B294D)).padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(lbl, fontFamily = Sans, fontSize = 9.sp, color = Color(0xFF93C5FD), maxLines = 1)
                        Text(valStr, fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, softWrap = false, style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"))
                    }
                }
            }

            Box(Modifier.fillMaxWidth().height(260.dp).clip(RoundedCornerShape(18.dp)).background(Color(0xFF080F22))) {
                Canvas(Modifier.fillMaxSize()) {
                    val w = size.width; val h = size.height
                    val cx = w * 0.5f
                    val dPx = 1.dp.toPx()
                    // 双层视差星空（远近两层不同漂移速率，营造轨道相对运动纵深）
                    val rng = kotlin.random.Random(if (isDocking) 8801 else 8802)
                    repeat(95) {
                        val depth = if (it < 60) 0.6f else 1.6f
                        val bx = (rng.nextFloat() * w - elapsedMs * 0.005f * depth) % w
                        val sx = if (bx < 0) bx + w else bx
                        val sy = rng.nextFloat() * h
                        val r = (0.6f + (it % 3) * 0.45f) * dPx
                        val tw = 0.35f + 0.25f * sin(elapsedMs * 0.003f + it).toFloat()
                        drawCircle(Color.White.copy(alpha = (tw + 0.25f).coerceIn(0.15f, 0.85f)), r, Offset(sx, sy))
                    }

                    if (isDocking) {
                        // 底部远景地球大气弧线（蓝青渐变薄弧）
                        drawArc(
                            Brush.linearGradient(listOf(Color(0x000EA5E9), Color(0x5538BDF8), Color(0x0010B981))),
                            startAngle = 200f, sweepAngle = 140f, useCenter = true,
                            topLeft = Offset(-w * 0.35f, h * 0.62f), size = Size(w * 1.7f, h * 1.25f)
                        )

                        // 空间站组合体主贴图 + 两侧桁架太阳翼网格细节增强
                        val stY = h * 0.25f
                        drawTextureKeepAspect(bodyTex, cx, stY, w * 0.56f, h * 0.44f, alpha = 1f)

                        // 舱体侧伸出的机械臂（两关节，随接近微调指向对接口）
                        val armBase = Offset(cx + w * 0.17f, stY + h * 0.02f)
                        val elbow = Offset(armBase.x + w * 0.055f, armBase.y + h * 0.085f - (ease * 8f * dPx))
                        val gripper = Offset(cx + w * 0.105f, stY + h * 0.155f)
                        drawLine(Color(0xFFCBD5E1), armBase, elbow, strokeWidth = 3.2f * dPx)
                        drawLine(Color(0xFFE2E8F0), elbow, gripper, strokeWidth = 2.6f * dPx)
                        drawCircle(Color(0xFFFFC857), 3.2f * dPx, elbow)
                        drawCircle(Color(0xFF94A3B8), 2.8f * dPx, armBase)

                        // 对接走廊引导虚线与 4 枚浮动导引十字（随接近收拢）
                        val ringCenterY = stY + h * 0.175f
                        val ringR = (w * 0.13f) * (0.85f + (1f - ease) * 0.35f)
                        drawLine(Color(0xFF38BDF8).copy(alpha = 0.32f), Offset(cx, ringCenterY), Offset(cx, h), strokeWidth = 1.4f * dPx,
                            pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(6f * dPx, 6f * dPx)))
                        for (k in 0 until 4) {
                            val ang = (Math.PI / 2 * k + Math.PI / 4).toFloat()
                            val guideR = ringR * (2.2f - ease * 1.05f)
                            val gx = cx + kotlin.math.cos(ang) * guideR
                            val gy = ringCenterY + kotlin.math.sin(ang) * guideR
                            drawLine(Color(0xFF7DD3FC).copy(alpha = 0.65f), Offset(gx - 5f * dPx, gy), Offset(gx + 5f * dPx, gy), strokeWidth = 1.5f * dPx)
                            drawLine(Color(0xFF7DD3FC).copy(alpha = 0.65f), Offset(gx, gy - 5f * dPx), Offset(gx, gy + 5f * dPx), strokeWidth = 1.5f * dPx)
                        }

                        // 对接外环与 12 把捕获锁（捕获阶段 u 0.56..0.80 依次点亮转绿）
                        drawCircle(Color(0xFF1E293B), ringR + 6f * dPx, Offset(cx, ringCenterY), style = Stroke(width = 3.5f * dPx))
                        drawCircle(if (u >= 0.78f) Color(0xFF34D399) else Color(0xFF38BDF8), ringR, Offset(cx, ringCenterY), style = Stroke(width = 2.2f * dPx))
                        for (i in 0 until 12) {
                            val a = (i * 30.0 - 90.0) * Math.PI / 180.0
                            val lx = cx + (kotlin.math.cos(a) * ringR).toFloat()
                            val ly = ringCenterY + (kotlin.math.sin(a) * ringR).toFloat()
                            val lockOn = u >= 0.56f + i * (0.22f / 12f)
                            drawCircle(if (lockOn) Color(0xFF34D399) else Color(0xFF64748B), (if (lockOn) 3.3f else 2.4f) * dPx, Offset(lx, ly))
                        }

                        // 星舰接近轨迹（含横向姿控收敛与捕获缓冲微回弹）
                        val lockJitter = if (u in 0.56f..0.76f) sin(elapsedMs * 0.08).toFloat() * 1.4f * dPx else 0f
                        val targetY = ringCenterY + h * 0.17f
                        val startY = h * 0.94f
                        val rkH = h * (0.31f - 0.05f * ease)
                        val rkW = rkH * 0.376f
                        val rkX = cx + densityX
                        val rkY = (startY + (targetY - startY) * ease).toFloat() + lockJitter

                        // RCS 姿控侧喷羽流（横向偏差修正时左右交替短喷，随偏差收敛停止）
                        if (u < 0.62f && kotlin.math.abs(densityX) > 1.5f * dPx) {
                            val pulse = (sin(elapsedMs * 0.025).toFloat() > 0.2f)
                            if (pulse) {
                                val jetDir = if (densityX > 0f) 1f else -1f // 向右漂则向左喷（喷口在左侧）——此处按推力方向画在反向侧
                                val nozX = rkX - jetDir * (rkW * 0.52f)
                                val nozY = rkY - rkH * 0.12f
                                drawLine(Color(0xFF7DD3FC).copy(alpha = 0.85f), Offset(nozX, nozY), Offset(nozX - jetDir * 16f * dPx, nozY), strokeWidth = 2.5f * dPx)
                                drawCircle(Color(0xFFA5F3FC).copy(alpha = 0.35f), 6f * dPx, Offset(nozX - jetDir * 14f * dPx, nozY))
                            }
                        }

                        // 主反推尾焰（近距关闭改为冷气体微喷，锁紧后熄灭）
                        val thrustA = if (u > 0.60f) 0f else ((1f - ease) * 0.85f + 0.12f).coerceIn(0f, 1f)
                        if (thrustA > 0.03f) {
                            drawTextureCentered(plumeTex, rkX, rkY + rkH * 0.52f, rkW * 1.45f, rkH * 0.52f, alpha = thrustA)
                        }
                        drawTextureCentered(hullTex, rkX, rkY, rkW, rkH, alpha = 1f)

                        // 捕获冲击波光环（u 0.56 触发一圈，u 0.80 完成再扩散一圈绿色联通环）
                        if (u in 0.56f..0.76f) {
                            val cp = (u - 0.56f) / 0.20f
                            drawCircle(Color(0xFF38BDF8).copy(alpha = (1f - cp) * 0.85f), ringR * (1f + cp * 0.6f), Offset(cx, ringCenterY), style = Stroke(width = 3.5f * dPx))
                        }
                        if (u >= 0.80f) {
                            val cp = ((u - 0.80f) / 0.20f).coerceIn(0f, 1f)
                            drawCircle(Color(0xFF34D399).copy(alpha = (1f - cp) * 0.85f), ringR * (1f + cp * 0.75f), Offset(cx, ringCenterY), style = Stroke(width = 4f * dPx))
                        }
                    } else {
                        // 着陆分支：地面弧线 + 精细着陆坪标线 + 着陆腿展开动画 + 扬尘与信标
                        val groundBaseY = h * 0.80f
                        drawPath(androidx.compose.ui.graphics.Path().apply {
                            moveTo(0f, h); lineTo(0f, groundBaseY)
                            cubicTo(w * 0.3f, groundBaseY - 18f * dPx, w * 0.7f, groundBaseY - 18f * dPx, w, groundBaseY)
                            lineTo(w, h); close()
                        }, Color(dest.colorArgb).copy(alpha = 0.55f))
                        drawRoundRect(Color(0xFF475569), topLeft = Offset(cx - w * 0.2f, groundBaseY - 8f * dPx), size = Size(w * 0.4f, 10f * dPx), cornerRadius = androidx.compose.ui.geometry.CornerRadius(4f))
                        drawLine(Color(0xFFFDE047).copy(alpha = 0.8f), Offset(cx - w * 0.16f, groundBaseY - 3f * dPx), Offset(cx + w * 0.16f, groundBaseY - 3f * dPx), strokeWidth = 1.6f * dPx)

                        val landU = (u / 0.82f).coerceIn(0f, 1f)
                        val easeL = (1.0 - Math.pow(1.0 - landU.toDouble(), 2.2)).toFloat()
                        val rkH = h * 0.35f
                        val rkW = rkH * 0.376f
                        val groundTopForHull = groundBaseY - 8f * dPx - rkH * 0.48f
                        val startY = h * 0.08f
                        val bounce = if (u in 0.80f..0.90f) sin((u - 0.80f) / 0.10f * Math.PI.toFloat()).toFloat() * 4f else 0f
                        val rkX = cx
                        val rkY = (startY + (groundTopForHull - startY) * easeL).toFloat() + bounce

                        val thrustA = if (u >= 0.80f) 0f else (0.45f + 0.5f * sin(landU * Math.PI.toFloat()).toFloat())
                        if (thrustA > 0.03f) {
                            drawTextureCentered(plumeTex, rkX, rkY + rkH * 0.52f, rkW * 1.8f, rkH * 0.62f, alpha = thrustA.coerceAtMost(1f))
                        }
                        // 着陆腿展开（u 0.30..0.55 从收拢角展开到支撑角）
                        val legOpen = ((u - 0.28f) / 0.25f).coerceIn(0f, 1f)
                        val legSpread = rkW * (0.25f + 0.65f * legOpen)
                        for (side in listOf(-1f, 1f)) {
                            val hipX = rkX + side * rkW * 0.3f
                            val hipY = rkY + rkH * 0.24f
                            val footX = rkX + side * legSpread
                            val footY = rkY + rkH * 0.48f
                            drawLine(Color(0xFFCBD5E1), Offset(hipX, hipY), Offset(footX, footY), strokeWidth = 2.5f * dPx)
                            drawLine(Color(0xFF94A3B8), Offset(footX - 3f * dPx, footY), Offset(footX + 3f * dPx, footY), strokeWidth = 2f * dPx)
                        }
                        drawTextureCentered(hullTex, rkX, rkY, rkW, rkH, alpha = 1f)

                        if (u >= 0.76f) {
                            val dp = ((u - 0.76f) / 0.24f).coerceIn(0f, 1f)
                            for (k in 0 until 18) {
                                val side = if (k % 2 == 0) -1f else 1f
                                val distX = (dp * w * 0.44f + k * 3f * dPx) * side
                                val dustR = (1f - dp) * (8f + (k % 4) * 4f) * dPx + 2f
                                drawCircle(Color(0xFFE2E8F0).copy(alpha = (1f - dp) * 0.5f), dustR, Offset(cx + distX, groundBaseY - 4f * dPx - dp * 20f * dPx))
                            }
                        }
                        if (u >= 0.82f && (elapsedMs.toInt() / 250) % 2 == 0) {
                            drawCircle(Color(0xFFFF5252), 5f * dPx, Offset(rkX, rkY - rkH * 0.50f))
                            drawCircle(Color(0xFFFF5252).copy(alpha = 0.25f), 10f * dPx, Offset(rkX, rkY - rkH * 0.50f))
                        }
                    }
                }
            }

            // 阶段节点指示点（5 段等分进度，直观呈现对接流程推进）
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                for (i in 0 until 5) {
                    val active = u >= i * 0.2f - 0.001f
                    Box(Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(if (active) Color(0xFF38BDF8) else Color(0xFF26355E)))
                }
            }

            Text(stageZh, fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFFDDF26B), modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center, maxLines = 1)
            Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)).background(Color(0xFF26355E))) {
                Box(Modifier.fillMaxWidth(u).height(6.dp).background(Color(0xFF38BDF8)))
            }
            Box(
                Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(14.dp)).background(com.zhaoxi.app.ui.theme.TealBtn).clickable {
                    if (!finishedCalled) { finishedCalled = true; latestDone() }
                }, contentAlignment = Alignment.Center
            ) { Text("进入抵达报告与星舰号外 →", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White) }
        }
    }
}

/** 新闻报纸号外卡：以纸质报纸头版形式记录本次成功航行（深空航报 EXTRA）。 */
@Composable
internal fun StarshipNewsPaperCard(
    dest: AstroCatalog.Destination,
    rocketModel: AstroCatalog.RocketModel,
    boosterShortName: String,
    seat: AstroCatalog.CabinSeat,
    durationMin: Int,
    alias: String,
    ticketNo: String,
    date: LocalDate
) {
    val paperBg = Color(0xFFF6EFDA)
    val paperInk = Color(0xFF2B2118)
    val paperMuted = Color(0xFF6B5D4A)
    val redStamp = Color(0xFFB83227)
    val issueNo = (Math.abs(ticketNo.hashCode()) % 8999) + 1000

    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(paperBg)
            .border(2.dp, paperInk, RoundedCornerShape(10.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 刊头
        Text("深 空 航 报", fontFamily = Display, fontSize = 25.sp, fontWeight = FontWeight.ExtraBold, color = paperInk, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center, letterSpacing = 3.sp)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("THE DEEP SPACE GAZETTE", fontFamily = Sans, fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = paperMuted)
            Spacer(Modifier.weight(1f))
            Box(Modifier.clip(RoundedCornerShape(4.dp)).background(redStamp).padding(horizontal = 6.dp, vertical = 2.dp)) {
                Text("号外 EXTRA", fontFamily = Sans, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
        }
        Box(Modifier.fillMaxWidth().height(2.dp).background(paperInk))
        Row(Modifier.fillMaxWidth()) {
            Text("${date.year} 年 ${date.monthValue} 月 ${date.dayOfMonth} 日", fontFamily = Sans, fontSize = 9.5.sp, color = paperMuted)
            Spacer(Modifier.weight(1f))
            Text("第 $issueNo 期 · 免费发行", fontFamily = Sans, fontSize = 9.5.sp, color = paperMuted)
        }

        // 大标题
        Text(
            "星舰「${rocketModel.shortName}」\n成功抵达 ${dest.nameZh.substringBefore(" ·")}！",
            fontFamily = Display, fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.ExtraBold, color = paperInk,
            modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center
        )
        Text("—— 历时 $durationMin 分钟深空专注航行圆满落幕，抵押本息回报已按约兑付 ——", fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = paperMuted, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)

        // 配图框：目的地贴图与火箭贴图组合示意
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(Color(0xFFE9DFC4)).border(1.dp, paperMuted, RoundedCornerShape(6.dp)).padding(8.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(Modifier.fillMaxWidth().height(96.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    StarshipTextureImage(
                        path = StarshipTextureCatalog.rocketHull(rocketModel.id),
                        contentDescription = rocketModel.shortName,
                        modifier = Modifier.height(90.dp).width(40.dp)
                    )
                    Spacer(Modifier.width(28.dp))
                    Text("→", fontSize = 22.sp, color = paperMuted)
                    Spacer(Modifier.width(28.dp))
                    StarshipBodyIcon(dest, Modifier.size(86.dp))
                }
                Text("▲ 本航次星舰「${rocketModel.shortName}·${boosterShortName}」与目的地泊位合成示意图（本报画工现场速绘）", fontFamily = Sans, fontSize = 9.sp, color = paperMuted, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
            }
        }

        // 电头导语与双栏正文
        Text(
            "本报 $date 航讯　乘客「${alias.ifBlank { "星际旅客" }}」于舱位 ${seat.code}（${seat.seatClass.labelZh}）完成全程强制专注航行，顺利抵达${dest.nameZh}，全程参考距离约 ${dest.distanceLabelOn(date)}。",
            fontFamily = Sans, fontSize = 11.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, color = paperInk
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("全程关闭 WiFi 与移动数据，口令+10..1 倒计时喊号后点火升空。途中乘员未开启其他应用，航线守卫系统全程护航，按时准点抵达目标泊位。", fontFamily = Sans, fontSize = 10.sp, lineHeight = 14.sp, color = paperInk)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("本次航程践行「越远航程越需耐心」的航行章程，乘员以持续专注换取星际里程碑。地面指挥中心向顺利完成任务的旅客致以热烈祝贺。", fontFamily = Sans, fontSize = 10.sp, lineHeight = 14.sp, color = paperInk)
            }
        }

        Box(Modifier.fillMaxWidth().height(1.dp).background(paperMuted))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("存根票号 ${ticketNo.takeLast(8)} · 存档可查", fontFamily = Sans, fontSize = 9.5.sp, color = paperMuted, modifier = Modifier.weight(1f))
            Box(Modifier.clip(RoundedCornerShape(50)).border(1.5.dp, redStamp, RoundedCornerShape(50)).padding(horizontal = 8.dp, vertical = 4.dp)) {
                Text("航行成功 · 已核验", fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = redStamp)
            }
        }
    }
}
