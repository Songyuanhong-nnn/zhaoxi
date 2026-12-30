package com.zhaoxi.app.ui.screens

import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhaoxi.app.town.JiaoCupEngine
import com.zhaoxi.app.town.JiaoCupEngine.JiaoOutcome
import com.zhaoxi.app.ui.components.AnimatedAppDialog
import com.zhaoxi.app.ui.components.PressBox
import com.zhaoxi.app.ui.components.Text
import com.zhaoxi.app.ui.theme.AmberSoft
import com.zhaoxi.app.ui.theme.CardWhite
import com.zhaoxi.app.ui.theme.Ink
import com.zhaoxi.app.ui.theme.InkFaint
import com.zhaoxi.app.ui.theme.InkSoft
import com.zhaoxi.app.ui.theme.InkSolid
import com.zhaoxi.app.ui.theme.Line
import com.zhaoxi.app.ui.theme.Lime
import com.zhaoxi.app.ui.theme.LimeSoft
import com.zhaoxi.app.ui.theme.Paper
import com.zhaoxi.app.ui.theme.PaperDeep
import com.zhaoxi.app.ui.theme.Sans
import com.zhaoxi.app.ui.theme.Teal
import com.zhaoxi.app.ui.theme.TealSoft
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.cos
import kotlin.math.sin

/**
 * 星愿小庙 · 三掷成签与圣杯解签（v2.21.0 重做）：
 * - 木筊 3D 质感重画，落地标注「平面（阳）/ 凸面（阴）」，不再看不出哪面朝上；
 * - 托盘旁站着解签人「清婆婆」立绘，现场陪掷并开口解签；地图上的星愿小庙圣杯旁也站着她；
 * - 三掷成一局（圣/笑/阴三组合共 10 种固定签局），附分主题签诗、清婆婆叮嘱与可执行行动建议（民俗趣味参考）。
 */
@Composable
fun JiaoCupDialog(
    addCoins: (Int) -> Unit,
    onBanner: (String) -> Unit,
    onClose: () -> Unit
) {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("zhaoxi_jiao_cup", Context.MODE_PRIVATE) }
    val todayIso = LocalDate.now().toString()

    var lastRoundMs by remember { mutableStateOf(prefs.getLong("last_round_ms", 0L)) }
    var dailyBonus by remember { mutableIntStateOf(prefs.getInt("bonus_$todayIso", 0)) }
    var roundsToday by remember { mutableIntStateOf(prefs.getInt("rounds_$todayIso", 0)) }
    var topic by remember { mutableStateOf(JiaoCupEngine.QuestionTopic.STUDY) }
    var question by remember { mutableStateOf("") }
    var thrownPairs by remember { mutableStateOf(listOf<Pair<Boolean, Boolean>>()) }
    var faces by remember { mutableStateOf(listOf(true, true)) }
    var flying by remember { mutableStateOf(false) }
    var hint by remember { mutableStateOf<String?>(null) }
    var lastReward by remember { mutableIntStateOf(0) }
    var history by remember { mutableStateOf(prefs.getStringSet("recent_lots", emptySet()).orEmpty().toList().takeLast(3)) }

    val flyAnim = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()

    val outcomes: List<JiaoOutcome> = thrownPairs.map { (a, b) -> JiaoCupEngine.judge(a, b) }
    val finished = outcomes.size >= 3
    val card = if (finished) JiaoCupEngine.buildDivination(topic, question, outcomes) else null

    fun doOneThrow() {
        if (flying || finished) return
        val a = kotlin.random.Random.nextBoolean()
        val b = kotlin.random.Random.nextBoolean()
        flying = true
        hint = null
        scope.launch {
            flyAnim.snapTo(0f)
            flyAnim.animateTo(1f, tween(durationMillis = 680))
            flying = false
            faces = listOf(a, b)
            thrownPairs = thrownPairs + (a to b)
            runCatching { com.zhaoxi.app.audio.Sfx.play(ctx, "ok") }
            if (thrownPairs.size >= 3) {
                val doneOutcomes = thrownPairs.map { (x, y) -> JiaoCupEngine.judge(x, y) }
                val bonus = JiaoCupEngine.roundCoinReward(doneOutcomes, dailyBonus)
                val c = JiaoCupEngine.buildDivination(topic, question, doneOutcomes)
                if (bonus > 0) addCoins(bonus)
                lastReward = bonus
                dailyBonus = (dailyBonus + bonus).coerceAtMost(JiaoCupEngine.DAILY_BONUS_CAP)
                roundsToday += 1
                lastRoundMs = System.currentTimeMillis()
                val tag = "${c.level}·${c.title}"
                val nextHis = (listOf(tag) + history.filter { it != tag }).take(4)
                history = nextHis
                prefs.edit()
                    .putInt("bonus_$todayIso", dailyBonus)
                    .putInt("rounds_$todayIso", roundsToday)
                    .putLong("last_round_ms", lastRoundMs)
                    .putStringSet("recent_lots", nextHis.toSet())
                    .apply()
            }
        }
    }

    fun startNewRound(): Boolean {
        val left = JiaoCupEngine.cooldownLeft(lastRoundMs, System.currentTimeMillis())
        if (left > 0L) {
            hint = "上一轮香火未散，歇 ${(left + 999) / 1000} 秒再求下一签"
            return false
        }
        thrownPairs = emptyList()
        lastReward = 0
        hint = null
        return true
    }

    AnimatedAppDialog(onDismissRequest = { if (!flying) onClose() }) {
        Column(
            Modifier.fillMaxWidth().heightIn(max = 720.dp).clip(RoundedCornerShape(26.dp)).background(Paper)
                .border(1.dp, Line, RoundedCornerShape(26.dp)).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("🏮 星愿小庙 · 三掷圣杯求签", fontFamily = Sans, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink)
                    Text("一阴一阳为圣杯 · 两平为笑杯 · 两凸为阴杯 · 连掷三筊成一签", fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft)
                }
                Text("离开", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Teal, modifier = Modifier.clickable(onClick = onClose).padding(6.dp))
            }

            // 问事方向与默念心愿
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                JiaoCupEngine.QuestionTopic.entries.forEach { t ->
                    val on = topic == t
                    Box(
                        Modifier.clip(RoundedCornerShape(50)).background(if (on) InkSolid else PaperDeep)
                            .clickable(enabled = !flying && thrownPairs.isEmpty()) { topic = t }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) { Text(t.zh, fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = if (on) Lime else Ink) }
                }
            }
            OutlinedTextField(
                value = question, onValueChange = { question = it.take(30) }, singleLine = true,
                enabled = thrownPairs.isEmpty(),
                placeholder = { Text("默念你想问的一件事（可留空，如：期末高数能不能过）", fontFamily = Sans, fontSize = 11.5.sp, color = InkSoft) },
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Ink, unfocusedTextColor = Ink,
                    focusedContainerColor = CardWhite, unfocusedContainerColor = CardWhite,
                    focusedBorderColor = Teal, unfocusedBorderColor = Line, cursorColor = Teal
                )
            )

            // 供桌场景：圣杯托盘 + 站在旁边的清婆婆
            val flyingNow = flying
            val pAnim = flyAnim.value
            Canvas(Modifier.fillMaxWidth().height(178.dp).clip(RoundedCornerShape(18.dp))) {
                val w = size.width; val h = size.height
                drawRect(Brush.verticalGradient(listOf(Color(0xFF2A1B16), Color(0xFF4A2A20), Color(0xFF241612))))
                // 暖色灯笼光晕
                drawCircle(Color(0xFFFFB74D).copy(alpha = 0.10f), w * 0.36f, Offset(w * 0.68f, h * 0.45f))
                // 红绒供桌布与木沿
                drawRect(Color(0xFF7B1E26), Offset(0f, h * 0.62f), Size(w, h * 0.38f))
                drawRect(Color(0xFFB71C1C), Offset(0f, h * 0.62f), Size(w, 4.dp.toPx()))
                drawRoundRect(Color(0xFFFFD86B).copy(alpha = 0.65f), Offset(8.dp.toPx(), 8.dp.toPx()), Size(w - 16.dp.toPx(), h - 16.dp.toPx()), androidx.compose.ui.geometry.CornerRadius(12.dp.toPx()), style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))

                // 左侧铜香炉与青烟
                val lx = w * 0.10f; val ly = h * 0.78f
                drawOval(Color(0x33000000), Offset(lx - 18.dp.toPx(), ly + 2.dp.toPx()), Size(36.dp.toPx(), 6.dp.toPx()))
                drawRoundRect(Color(0xFF8D7B5A), Offset(lx - 14.dp.toPx(), ly - 16.dp.toPx()), Size(28.dp.toPx(), 17.dp.toPx()), androidx.compose.ui.geometry.CornerRadius(6.dp.toPx()))
                drawOval(Color(0xFFB8A27A), Offset(lx - 16.dp.toPx(), ly - 19.dp.toPx()), Size(32.dp.toPx(), 6.dp.toPx()))
                val tSec = System.currentTimeMillis() / 1000f
                for (s in 0..4) {
                    val ph = (tSec * 0.3f + s / 5f) % 1f
                    drawCircle(Color.White.copy(alpha = 0.22f * (1f - ph)), (3 + ph * 6).dp.toPx(), Offset(lx + sin(ph * 5f + s) * 5.dp.toPx(), ly - 22.dp.toPx() - ph * 52.dp.toPx()))
                }

                // 圣杯红绒托盘（中右）
                val trayCx = w * 0.64f; val trayCy = h * 0.73f; val trayR = 58.dp.toPx()
                drawOval(Color(0x88000000), Offset(trayCx - trayR, trayCy - trayR * 0.36f + 5.dp.toPx()), Size(trayR * 2, trayR * 0.72f))
                drawOval(Color(0xFF9E2A2B), Offset(trayCx - trayR, trayCy - trayR * 0.36f), Size(trayR * 2, trayR * 0.72f))
                drawOval(Color(0xFFD68A56), Offset(trayCx - trayR, trayCy - trayR * 0.36f), Size(trayR * 2, trayR * 0.72f), style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
                drawOval(Color(0xFF6E1620), Offset(trayCx - trayR * 0.9f, trayCy - trayR * 0.31f), Size(trayR * 1.8f, trayR * 0.62f))

                // 解签人「清婆婆」立绘（站在圣杯托盘左边、紧挨着供桌）
                val gx = w * 0.34f; val gy = h * 0.63f
                drawOval(Color(0x66000000), Offset(gx - 18.dp.toPx(), gy - 2.dp.toPx()), Size(36.dp.toPx(), 7.dp.toPx()))
                // 裙摆与袄衣
                drawRoundRect(Color(0xFF6D4C41), Offset(gx - 15.dp.toPx(), gy - 34.dp.toPx()), Size(30.dp.toPx(), 34.dp.toPx()), androidx.compose.ui.geometry.CornerRadius(8.dp.toPx()))
                drawRoundRect(Color(0xFF8D5B3D), Offset(gx - 12.dp.toPx(), gy - 34.dp.toPx()), Size(24.dp.toPx(), 22.dp.toPx()), androidx.compose.ui.geometry.CornerRadius(6.dp.toPx()))
                // 双手作揖捧着签筒
                drawRoundRect(Color(0xFF5D4037), Offset(gx - 4.dp.toPx(), gy - 30.dp.toPx()), Size(9.dp.toPx(), 15.dp.toPx()), androidx.compose.ui.geometry.CornerRadius(3.dp.toPx()))
                drawCircle(Color(0xFFF5CDA6), 5.dp.toPx(), Offset(gx, gy - 18.dp.toPx()))
                // 头部与银发发髻
                drawCircle(Color(0xFFE0E0E0), 11.dp.toPx(), Offset(gx, gy - 50.dp.toPx()))
                drawCircle(Color(0xFFBDBDBD), 5.dp.toPx(), Offset(gx, gy - 60.dp.toPx()))
                drawLine(Color(0xFFFFD54F), Offset(gx - 7.dp.toPx(), gy - 61.dp.toPx()), Offset(gx + 7.dp.toPx(), gy - 62.dp.toPx()), 1.5.dp.toPx())
                drawCircle(Color(0xFFF5CDA6), 10.dp.toPx(), Offset(gx, gy - 47.dp.toPx()))
                drawArc(Color(0xFFE0E0E0), 180f, 180f, true, Offset(gx - 10.5.dp.toPx(), gy - 57.5.dp.toPx()), Size(21.dp.toPx(), 21.dp.toPx()))
                // 眉眼与微笑
                drawCircle(Color(0xFF3E2723), 1.1.dp.toPx(), Offset(gx - 3.5.dp.toPx(), gy - 47.dp.toPx()))
                drawCircle(Color(0xFF3E2723), 1.1.dp.toPx(), Offset(gx + 3.5.dp.toPx(), gy - 47.dp.toPx()))
                drawArc(Color(0xFF8D4E41), 20f, 140f, false, Offset(gx - 3.dp.toPx(), gy - 45.dp.toPx()), Size(6.dp.toPx(), 4.dp.toPx()))

                // 两片木筊杯（落地位置在托盘内）
                val spots = listOf(Offset(trayCx - 22.dp.toPx(), trayCy - 4.dp.toPx()), Offset(trayCx + 22.dp.toPx(), trayCy - 2.dp.toPx()))
                for (i in 0..1) {
                    val spot = spots[i]
                    if (flyingNow) {
                        val arc = sin(pAnim * Math.PI.toFloat()) * 64.dp.toPx()
                        val wob = sin(pAnim * 8f + i * 2.1f) * 16.dp.toPx()
                        rotate((1f - pAnim) * 480f * (if (i == 0) 1f else -1f), spot + Offset(wob, -arc)) {
                            drawJiaoCup3D(spot + Offset(wob, -arc), 19.dp.toPx(), flatUp = (pAnim * 7 + i).toInt() % 2 == 0)
                        }
                    } else {
                        drawJiaoCup3D(spot, 20.dp.toPx(), flatUp = faces[i])
                        // 明确标注当前落地面：平面（阳）/ 凸面（阴）
                        val label = if (faces[i]) "平面·阳" else "凸面·阴"
                        drawContext.canvas.nativeCanvas.drawText(
                            label, spot.x, trayCy + 34.dp.toPx(),
                            android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                                color = 0xFFFFE082.toInt(); textSize = 9.5.dp.toPx(); textAlign = android.graphics.Paint.Align.CENTER; isFakeBoldText = true
                            }
                        )
                    }
                }
            }

            Text("清婆婆：" + JiaoCupEngine.grannyGreeting(topic), fontFamily = Sans, fontSize = 11.sp, lineHeight = 16.sp, color = Teal, fontWeight = FontWeight.Medium)

            // 三掷进度三格
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (idx in 0 until 3) {
                    val o = outcomes.getOrNull(idx)
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (o != null) TealSoft else PaperDeep).padding(vertical = 8.dp, horizontal = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("第 ${idx + 1} 掷", fontFamily = Sans, fontSize = 10.sp, color = InkSoft)
                        Spacer(Modifier.height(2.dp))
                        Text(o?.zh ?: if (flyingNow && idx == thrownPairs.size) "落定中…" else "待掷", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (o != null) Teal else InkFaint)
                        if (o != null) Text(o.badge.substringBefore(" ·"), fontFamily = Sans, fontSize = 9.sp, color = InkSoft)
                    }
                }
            }

            // 成签结果卡（主题深色安全配色）
            val c = card
            if (c != null) {
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(AmberSoft)
                        .border(1.dp, Teal.copy(alpha = 0.35f), RoundedCornerShape(16.dp)).padding(13.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("第 ${c.lotNo} 签 · ${c.level}", fontFamily = Sans, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Teal)
                        Spacer(Modifier.width(8.dp))
                        Text("「${c.title}」", fontFamily = Sans, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Ink)
                    }
                    Text(c.poem, fontFamily = Sans, fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(), color = Ink)
                    Text("三掷组合：${c.comboLabel}", fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(2.dp))
                    Text("清婆婆解签：${c.grannyLine}", fontFamily = Sans, fontSize = 11.5.sp, lineHeight = 17.sp, color = Ink)
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(CardWhite).padding(9.dp)) {
                        Text("✨ 给你的具体行动建议", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Teal)
                        Spacer(Modifier.height(3.dp))
                        Text(c.actionTip, fontFamily = Sans, fontSize = 11.sp, lineHeight = 16.sp, color = Ink)
                    }
                    Text(
                        if (lastReward > 0) "今日香火福缘工分 +$lastReward（今日已领 $dailyBonus / ${JiaoCupEngine.DAILY_BONUS_CAP}）" else "本局未达工分条件或今日福缘已领满（${dailyBonus}/${JiaoCupEngine.DAILY_BONUS_CAP}）· 民俗趣味参考，行动在你手中",
                        fontFamily = Sans, fontSize = 10.sp, color = InkSoft
                    )
                }
            } else if (thrownPairs.isEmpty()) {
                Text("今日已求 $roundsToday 局 · 每日福缘工分上限 +${JiaoCupEngine.DAILY_BONUS_CAP}（已得 $dailyBonus）。每次开新局需间隔 ${JiaoCupEngine.COOLDOWN_MS / 1000} 秒香火冷却。", fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft)
            }

            if (!history.isNullOrEmpty()) {
                Text("最近签局：" + history.joinToString(" ｜ "), fontFamily = Sans, fontSize = 10.sp, color = InkSoft)
            }
            hint?.let { h ->
                Text(h, fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(AmberSoft).padding(horizontal = 10.dp, vertical = 8.dp))
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val mainLabel = when {
                    flying -> "木筊落地中…"
                    finished -> "再求一签（歇香冷却后可开新局）"
                    else -> "掷第 ${thrownPairs.size + 1} 筊（共三掷）"
                }
                PressBox(
                    onClick = {
                        if (flying) return@PressBox
                        if (finished) { if (startNewRound()) doOneThrow() } else doOneThrow()
                    },
                    enabled = !flying,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(16.dp)).background(if (flying) PaperDeep else Color(0xFFB91C1C)).padding(vertical = 12.dp, horizontal = 8.dp)
                ) {
                    Text(mainLabel, fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, color = Color.White)
                }
                PressBox(
                    onClick = onClose,
                    modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(PaperDeep).padding(horizontal = 18.dp, vertical = 12.dp).heightIn(min = 48.dp)
                ) { Text("离开小庙", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = InkSoft) }
            }
        }
    }
}

/** 重画的木筊：flatUp=true 平面朝上（浅色木纹圆角扁椭圆），false 凸弧背面朝上（深木色新月背弧高光）。 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawJiaoCup3D(center: Offset, r: Float, flatUp: Boolean) {
    drawOval(Color(0x66000000), Offset(center.x - r * 0.95f, center.y + r * 0.42f), Size(r * 1.9f, r * 0.36f))
    if (flatUp) {
        drawOval(Color(0xFF8D4A28), Offset(center.x - r, center.y - r * 0.46f), Size(r * 2f, r * 1.05f))
        drawOval(Color(0xFFE5A96B), Offset(center.x - r * 0.92f, center.y - r * 0.52f), Size(r * 1.84f, r * 0.98f))
        drawOval(Color(0x99D08C4E), Offset(center.x - r * 0.62f, center.y - r * 0.30f), Size(r * 1.24f, r * 0.56f), style = androidx.compose.ui.graphics.drawscope.Stroke(1.2f))
        drawLine(Color(0x66A86432), Offset(center.x - r * 0.55f, center.y), Offset(center.x + r * 0.55f, center.y - r * 0.04f), 1.2f)
    } else {
        val path = Path().apply {
            moveTo(center.x - r, center.y + r * 0.26f)
            quadraticBezierTo(center.x - r * 0.12f, center.y - r * 1.05f, center.x + r, center.y + r * 0.26f)
            quadraticBezierTo(center.x, center.y + r * 0.02f, center.x - r, center.y + r * 0.26f)
            close()
        }
        drawPath(path, Color(0xFF9C4F2C))
        drawArc(Color(0x44FFE0B2), 205f, 130f, false, Offset(center.x - r * 0.8f, center.y - r * 0.78f), Size(r * 1.6f, r * 0.95f), style = androidx.compose.ui.graphics.drawscope.Stroke(r * 0.12f))
    }
}
