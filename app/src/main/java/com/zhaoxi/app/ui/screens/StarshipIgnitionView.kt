package com.zhaoxi.app.ui.screens

import android.speech.tts.TextToSpeech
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhaoxi.app.audio.Sfx
import com.zhaoxi.app.data.TaskStore
import com.zhaoxi.app.data.astro.AstroCatalog
import com.zhaoxi.app.rocket.RocketFlightLogic
import com.zhaoxi.app.rocket.StarshipTextureCatalog
import com.zhaoxi.app.ui.components.Text
import com.zhaoxi.app.ui.theme.Display
import com.zhaoxi.app.ui.theme.Ink
import com.zhaoxi.app.ui.theme.InkSoft
import com.zhaoxi.app.ui.theme.Lime
import com.zhaoxi.app.ui.theme.PaperDeep
import com.zhaoxi.app.ui.theme.Sans
import com.zhaoxi.app.ui.theme.Teal
import com.zhaoxi.app.ui.theme.TealSoft
import com.zhaoxi.app.ui.theme.TealStrong
import java.util.Locale
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * 原创「点火喊号程序」页：正式起飞前先跑完发射口令与倒计时喊号（T 序列 → 战位报告 → 10..1 秒级口令 → 点火轰鸣蓄力），
 * 全部喊完才回调 onLiftoff 进入起飞动画与计时；喊号期间返回不会启动 FocusEngine，账户零影响。
 * 语音：优先系统 TTS 中文播报，设备无 TTS 引擎时自动退化为合成节拍蜂鸣，不崩溃不卡住。
 */
@Composable
internal fun StageIgnitionCalloutView(
    dest: AstroCatalog.Destination,
    rocketModel: AstroCatalog.RocketModel,
    booster: AstroCatalog.BoosterOption,
    freeTrial: Boolean,
    onBack: () -> Unit,
    onLiftoff: () -> Unit
) {
    val ctx = LocalContext.current
    val latestLiftoff by rememberUpdatedState(onLiftoff)
    val latestBack by rememberUpdatedState(onBack)

    var elapsedMs by remember { mutableFloatStateOf(0f) }
    var finished by remember { mutableStateOf(false) }
    var announcedIndex by remember { mutableIntStateOf(-1) }
    var voiceOn by remember { mutableStateOf(TaskStore.load(ctx).sfx) }
    var tts by remember { mutableStateOf<TextToSpeech?>(null) }
    var ttsReady by remember { mutableStateOf(false) }

    // 初始化 TTS（无引擎/无中文语音包时静默降级，仅播放合成提示音）
    LaunchedEffect(Unit) {
        var holder: TextToSpeech? = null
        val engine = TextToSpeech(ctx.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                runCatching {
                    val r = holder?.setLanguage(Locale.CHINA)
                    if (r == TextToSpeech.LANG_AVAILABLE || r == TextToSpeech.LANG_COUNTRY_AVAILABLE) ttsReady = true
                    else ttsReady = false
                }
            }
        }
        holder = engine
        tts = engine
    }
    DisposableEffect(Unit) {
        onDispose {
            runCatching { tts?.stop(); tts?.shutdown() }
            tts = null
        }
    }

    // 帧时钟推进（withFrameMillis 返回毫秒）
    LaunchedEffect(Unit) {
        var lastMs = -1L
        var acc = 0f
        while (acc < RocketFlightLogic.IGNITION_TOTAL_MS.toFloat()) {
            val nowMs = androidx.compose.runtime.withFrameMillis { it }
            if (lastMs < 0L) lastMs = nowMs
            acc += (nowMs - lastMs).coerceIn(0L, 120L).toFloat()
            lastMs = nowMs
            elapsedMs = acc.coerceAtMost(RocketFlightLogic.IGNITION_TOTAL_MS.toFloat())
        }
        elapsedMs = RocketFlightLogic.IGNITION_TOTAL_MS.toFloat()
        if (!finished) { finished = true; latestLiftoff() }
    }

    val idx = RocketFlightLogic.ignitionCalloutIndexAt(elapsedMs.toLong())

    // 每到新口令：发音效并触发中文语音喊号
    LaunchedEffect(idx) {
        if (idx > announcedIndex) {
            for (k in (announcedIndex + 1)..idx) {
                val c = RocketFlightLogic.ignitionCallouts.getOrNull(k) ?: continue
                when {
                    c.isIgnite -> Sfx.play(ctx, "ignite")
                    c.countdownValue != null -> Sfx.play(ctx, "tick")
                    else -> Sfx.play(ctx, "work")
                }
                val engine = tts
                if (voiceOn && ttsReady && engine != null) {
                    runCatching { engine.speak(c.speakText, TextToSpeech.QUEUE_FLUSH, null, "zx_ign_$k") }
                }
            }
            announcedIndex = idx
        }
    }

    val cdVal = RocketFlightLogic.ignitionCountdownValueAt(elapsedMs.toLong())
    val toIgniteSec = max(0, kotlin.math.ceil((RocketFlightLogic.IGNITION_FIRE_MS - elapsedMs).coerceAtLeast(0f).toDouble() / 1000.0).toInt())
    val shake = if (cdVal == 0) sin((elapsedMs * 0.09).toDouble()).toFloat() * 3.5f else 0f
    val density = androidx.compose.ui.platform.LocalDensity.current.density
val plumeTex = rememberStarshipTexture(StarshipTextureCatalog.PLUME_FLAME)
val hullTex = rememberStarshipTexture(StarshipTextureCatalog.rocketHull(rocketModel.id))
val boosterTex = rememberStarshipTexture(StarshipTextureCatalog.boosterUnitForModel(booster.applyTo(rocketModel)))

    Column(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF0B1530), Color(0xFF16264E))))
            .border(1.5.dp, Color(0xFF38BDF8).copy(alpha = 0.45f), RoundedCornerShape(24.dp))
            .padding(15.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if (freeTrial) "🔥 点火喊号程序（体验演练）" else "🔥 点火喊号程序", fontFamily = Display, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Text("倒计时结束前可反悔全额退押金 · 正式点火离台才计时", fontFamily = Sans, fontSize = 10.5.sp, color = Color(0xFF93C5FD))
            }
            Box(
                Modifier.clip(RoundedCornerShape(50)).background(if (voiceOn) Color(0xFF0E4F45) else Color(0x33FFFFFF)).clickable {
                    voiceOn = !voiceOn
                    if (!voiceOn) runCatching { tts?.stop() }
                }.padding(horizontal = 10.dp, vertical = 6.dp)
            ) { Text(if (voiceOn) "🔊 语音开" else "🔇 静音", fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White) }
        }

        // 左：真实火箭模型立架；右：10..1 直接报数倒计时环
        Row(
            Modifier.fillMaxWidth().height(218.dp).clip(RoundedCornerShape(18.dp)).background(Color(0xCC060C1B)),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.weight(0.44f).height(218.dp)) {
                Canvas(Modifier.fillMaxWidth().height(218.dp).graphicsLayer { translationX = shake }) {
                    val w = size.width; val h = size.height
                    val padY = h * 0.88f
                    val cx = w * 0.5f
                    drawRect(Color(0xFF334155), topLeft = Offset(w * 0.14f, padY), size = androidx.compose.ui.geometry.Size(w * 0.72f, h * 0.06f))
                    drawLine(Color(0xFF64748B), Offset(w * 0.82f, padY), Offset(w * 0.82f, padY - h * 0.62f), strokeWidth = 3f)
                    val plumeH = when {
                        cdVal != null && cdVal == 0 -> h * 0.18f
                        cdVal != null && cdVal <= 3 -> h * 0.10f
                        else -> h * 0.035f
                    }
                    drawFullRocketStack(
                        model = booster.applyTo(rocketModel), boosterCount = booster.boosterCount,
                        hullTex = hullTex, boosterTex = boosterTex, plumeTex = plumeTex,
                        cx = cx, bottomY = padY,
                        maxStackW = w * 0.86f, maxCoreH = h * 0.68f,
                        plumeH = plumeH, tSec = (elapsedMs / 1000f).toFloat()
                    )
                    if (elapsedMs > 4_000L) {
                        val smokeA = ((elapsedMs - 4_000L) / 6_000f).coerceIn(0f, 1f) * 0.55f
                        for (i in 0 until 14) {
                            val side = if (i % 2 == 0) -1f else 1f
                            val prog = ((elapsedMs * 0.0009f + i * 0.13f) % 1f)
                            drawCircle(Color(0xFFE2E8F0).copy(alpha = (1f - prog) * smokeA), (5f + prog * 16f) * density, Offset(cx + side * (w * 0.12f + prog * w * 0.4f), padY - prog * 12.dp.toPx()))
                        }
                    }
                }
            }
            Box(Modifier.weight(0.56f).height(218.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxWidth().height(218.dp)) {
                    val cx = size.width * 0.5f
                    val cy = size.height * 0.44f
                    val ringR = size.height * 0.27f
                    drawCircle(Color(0xFF1E293B), ringR, Offset(cx, cy), style = Stroke(width = 6f * density))
                    val p = (elapsedMs / RocketFlightLogic.IGNITION_TOTAL_MS).coerceIn(0f, 1f)
                    drawArc(
                        color = if (cdVal == 0) Color(0xFFFF7043) else Color(0xFF38BDF8),
                        startAngle = -90f, sweepAngle = p * 360f, useCenter = false,
                        topLeft = Offset(cx - ringR, cy - ringR), size = androidx.compose.ui.geometry.Size(ringR * 2, ringR * 2),
                        style = Stroke(width = 6f * density, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.graphicsLayer { translationY = -10.dp.toPx() }) {
                    Text(
                        when { cdVal == 0 -> "点火"; cdVal != null -> cdVal.toString(); else -> "10" },
                        fontFamily = Display, fontSize = if (cdVal == 0) 40.sp else 52.sp, fontWeight = FontWeight.Bold,
                        color = if (cdVal == 0) Color(0xFFFF8A65) else Color.White
                    )
                    Text("T-" + String.format(Locale.US, "%02d", toIgniteSec) + "s", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF7DD3FC))
                }
                Text(
                    "${rocketModel.shortName}·${booster.shortName}\n目标 ${dest.nameZh}" + if (freeTrial) "（体验）" else "",
                    fontFamily = Sans, fontSize = 9.5.sp, lineHeight = 13.sp, color = Lime,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp)
                )
            }
        }

        // 战位口令记录（逐条喊到逐条亮出）
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xB80F1D38)).padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            RocketFlightLogic.ignitionCallouts.take(idx + 1).takeLast(6).forEach { c ->
                Row(verticalAlignment = Alignment.Top) {
                    Box(Modifier.width(58.dp).clip(RoundedCornerShape(6.dp)).background(if (c.isIgnite) Color(0xFFE64A19) else Color(0xFF1E3A8A)).padding(horizontal = 5.dp, vertical = 2.dp), contentAlignment = Alignment.Center) {
                        Text(c.speakerZh, fontFamily = Sans, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(c.lineZh, fontFamily = Sans, fontSize = 11.5.sp, lineHeight = 16.sp, fontWeight = if (c.isIgnite) FontWeight.Bold else FontWeight.Normal, color = if (c.isIgnite) Color(0xFFFFAB91) else Color(0xFFE2E8F0), modifier = Modifier.weight(1f))
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(14.dp)).background(Color(0x33FFFFFF)).clickable(enabled = !finished) {
                    finished = true
                    runCatching { tts?.stop() }
                    latestBack()
                },
                contentAlignment = Alignment.Center
            ) { Text("← 反悔取消 · 全额退押金", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1) }
            Box(
                Modifier.weight(1.2f).height(44.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFFFF7043)).clickable(enabled = !finished) {
                    if (!finished) { finished = true; runCatching { tts?.stop() }; latestLiftoff() }
                },
                contentAlignment = Alignment.Center
            ) { Text(if (cdVal == 0) "点火中 · 立即起飞 →" else "跳过剩余喊号 · 立即点火起飞 →", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1A0D05), maxLines = 1) }
        }
    }
}
