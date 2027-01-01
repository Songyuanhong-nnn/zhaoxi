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
    val totalMs = 6_500L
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
    val stageZh = when {
        isDocking -> when {
            u < 0.28f -> "① 进入泊位接近走廊 · 姿态对准对接轴"
            u < 0.58f -> "② 相对速度降至 0.2 m/s · 激光测距微调"
            u < 0.82f -> "③ 对接环捕获锁紧 · 缓冲弹簧回弹吸收"
            else -> "④ 气闸压力平衡完成 · 欢迎进入空间站"
        }
        else -> when {
            u < 0.30f -> "① 主发动机反推减速 · 进入最终下降段"
            u < 0.60f -> "② 着陆腿展开 · 地形相对导航避障"
            u < 0.82f -> "③ 缓速触地 · 反推缓冲熄火"
            else -> if (dest.kind == AstroCatalog.DestKind.STAR_SYSTEM || dest.kind == AstroCatalog.DestKind.GALACTIC_CORE) "④ 星港泊位捕获完成 · 舱外信标点亮"
            else "④ 扬尘落定 · 舱外信标点亮，准备出舱"
        }
    }

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Color(0xFF141D3D)).border(1.dp, Color(0xFF4FC3F7).copy(alpha = 0.5f), RoundedCornerShape(24.dp)).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (isDocking) "🛰 与空间站对接中" else "🛬 目的地着陆缓冲中", fontFamily = Display, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.weight(1f))
                Text(dest.nameZh.take(10), fontFamily = Sans, fontSize = 10.sp, color = Lime, maxLines = 1)
            }
            Box(Modifier.fillMaxWidth().height(260.dp).clip(RoundedCornerShape(18.dp)).background(Color(0xFF080F22))) {
                Canvas(Modifier.fillMaxSize()) {
                    val w = size.width; val h = size.height
                    val cx = w * 0.5f
                    // 星空
                    val rng = kotlin.random.Random(if (isDocking) 8801 else 8802)
                    repeat(70) {
                        drawCircle(Color.White.copy(alpha = 0.35f + (it % 5) * 0.1f), (0.8f + (it % 3) * 0.5f), Offset(rng.nextFloat() * w, rng.nextFloat() * h))
                    }
                    if (isDocking) {
                        // 空间站贴图居中偏上，对接环准星随火箭接近收拢
                        val stY = h * 0.28f
                        drawTextureKeepAspect(bodyTex, cx, stY, w * 0.58f, h * 0.46f, alpha = 1f)
                        val ringP = (1f - u * 0.65f)
                        val ringR = (w * 0.16f) * (0.7f + ringP * 0.5f)
                        val ringCenterY = stY + h * 0.19f
                        drawCircle(if (u > 0.58f) Color(0xFF34D399) else Color(0xFF38BDF8), ringR, Offset(cx, ringCenterY), style = Stroke(width = 2.5.dp.toPx()))
                        drawLine(Color(0xFF38BDF8).copy(alpha = 0.4f), Offset(cx, stY + 20f), Offset(cx, ringCenterY + h * 0.5f), strokeWidth = 1.5f)
                        // 星舰接近轨迹：u 0→0.72 缓出靠近 ringCenterY，0.72 后锁死在对接位置
                        val appr = (u / 0.72f).coerceIn(0f, 1f)
                        val ease = 1.0 - Math.pow(1.0 - appr, 2.4)
                        val rkH = h * (0.34f - 0.07f * appr.toFloat())
                        val rkW = rkH * 0.376f
                        val targetY = ringCenterY + rkH * 0.55f
                        val startY = h * 0.94f
                        val lockJitter = if (u > 0.58f && u < 0.72f) sin(elapsedMs * 0.08).toFloat() * 1.8f else 0f
                        val rkY = (startY + (targetY - startY) * ease).toFloat() + lockJitter
                        // 尾焰（减速推力渐弱，锁紧后熄灭）
                        val thrustA = if (u > 0.62f) 0f else (1f - appr.toFloat()) * 0.9f + 0.15f
                        if (thrustA > 0.02f) {
                            drawTextureCentered(plumeTex, cx, rkY + rkH * 0.52f, rkW * 1.5f, rkH * 0.55f, alpha = thrustA.coerceAtMost(1f))
                        }
                        drawTextureCentered(hullTex, cx, rkY, rkW, rkH, alpha = 1f)
                        if (u >= 0.62f) {
                            // 捕获光环脉冲
                            val capP = ((u - 0.62f) / 0.2f).coerceIn(0f, 1f)
                            drawCircle(Color(0xFF34D399).copy(alpha = (1f - capP) * 0.85f), ringR * (1f + capP * 0.55f), Offset(cx, ringCenterY), style = Stroke(width = 4f))
                        }
                    } else {
                        // 地面弧线与着陆平台
                        val groundBaseY = h * 0.80f
                        drawPath(androidx.compose.ui.graphics.Path().apply {
                            moveTo(0f, h); lineTo(0f, groundBaseY)
                            cubicTo(w * 0.3f, groundBaseY - 18f, w * 0.7f, groundBaseY - 18f, w, groundBaseY)
                            lineTo(w, h); close()
                        }, Color(dest.colorArgb).copy(alpha = 0.55f))
                        drawRoundRect(Color(0xFF475569), topLeft = Offset(cx - w * 0.2f, groundBaseY - 8f), size = Size(w * 0.4f, 10f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(4f))
                        val landU = (u / 0.80f).coerceIn(0f, 1f)
                        val easeL = 1.0 - Math.pow(1.0 - landU, 2.2)
                        val rkH = h * 0.36f
                        val rkW = rkH * 0.376f
                        val groundTopForHull = groundBaseY - 8f - rkH * 0.48f
                        val startY = h * 0.08f
                        val bounce = if (u in 0.80f..0.90f) sin((u - 0.80f) / 0.10f * Math.PI.toFloat()).toFloat() * 4f else 0f
                        val rkY = (startY + (groundTopForHull - startY) * easeL).toFloat() + bounce
                        val thrustA = if (u >= 0.80f) 0f else (0.45f + 0.5f * sin(landU * Math.PI.toFloat()).toFloat())
                        if (thrustA > 0.03f) {
                            drawTextureCentered(plumeTex, cx, rkY + rkH * 0.52f, rkW * 1.8f, rkH * 0.62f, alpha = thrustA.coerceAtMost(1f))
                        }
                        drawTextureCentered(hullTex, cx, rkY, rkW, rkH, alpha = 1f)
                        // 触地扬尘环（u 0.76..1.0 扩散淡出）
                        if (u >= 0.76f) {
                            val dp = ((u - 0.76f) / 0.24f).coerceIn(0f, 1f)
                            for (k in 0 until 16) {
                                val side = if (k % 2 == 0) -1f else 1f
                                val distX = (dp * w * 0.42f + k * 3f) * side
                                val dustR = (1f - dp) * (8f + (k % 4) * 4f) + 2f
                                drawCircle(Color(0xFFE2E8F0).copy(alpha = (1f - dp) * 0.55f), dustR, Offset(cx + distX, groundBaseY - 4f - dp * 18f))
                            }
                        }
                        // 舱外信标灯
                        if (u >= 0.82f && (elapsedMs.toInt() / 250) % 2 == 0) {
                            drawCircle(Color(0xFFFF5252), 5.dp.toPx(), Offset(cx, rkY - rkH * 0.50f))
                            drawCircle(Color(0xFFFF5252).copy(alpha = 0.25f), 10.dp.toPx(), Offset(cx, rkY - rkH * 0.50f))
                        }
                    }
                }
            }
            Text(stageZh, fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFFDDF26B), modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center, maxLines = 1)
            Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)).background(Color(0xFF26355E))) {
                Box(Modifier.fillMaxWidth(u).height(6.dp).background(Color(0xFF38BDF8)))
            }
            Box(
                Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(14.dp)).background(Teal).clickable {
                    if (!finishedCalled) { finishedCalled = true; latestDone() }
                }, contentAlignment = Alignment.Center
            ) { Text("进入抵达报告与星舰号外 →", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF102520)) }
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
