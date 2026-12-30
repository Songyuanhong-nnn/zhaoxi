package com.zhaoxi.app.ui.screens

import android.content.Context
import androidx.compose.animation.core.Animatable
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhaoxi.app.town.JiaoCupEngine
import com.zhaoxi.app.town.JiaoCupEngine.JiaoOutcome
import com.zhaoxi.app.ui.components.AnimatedAppDialog
import com.zhaoxi.app.ui.components.PressBox
import com.zhaoxi.app.ui.components.Text
import com.zhaoxi.app.ui.theme.CardWhite
import com.zhaoxi.app.ui.theme.Ink
import com.zhaoxi.app.ui.theme.InkSoft
import com.zhaoxi.app.ui.theme.Line
import com.zhaoxi.app.ui.theme.Sans
import com.zhaoxi.app.ui.theme.Teal
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.cos
import kotlin.math.sin

/**
 * 抛掷圣杯（掷筊）互动弹窗——纯中式民俗风格（红绒供桌、铜香炉青烟、两片月牙木筊杯），
 * 配合小镇中式彩绘牌坊与香炉场景，不含任何日本鸟居元素。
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

    var lastCastMs by remember { mutableStateOf(prefs.getLong("last_cast_ms", 0L)) }
    var dailyBonus by remember { mutableIntStateOf(prefs.getInt("bonus_$todayIso", 0)) }
    var castsToday by remember { mutableIntStateOf(prefs.getInt("count_$todayIso", 0)) }
    var result by remember { mutableStateOf<JiaoCupEngine.CastResult?>(null) }
    var history by remember { mutableStateOf(listOf<String>()) }
    var flying by remember { mutableStateOf(false) }
    var cooldownHint by remember { mutableStateOf<String?>(null) }
    val flyAnim = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()

    fun doCast() {
        if (flying) return
        val now = System.currentTimeMillis()
        val (res, newLast) = JiaoCupEngine.cast(now, lastCastMs, dailyBonus)
        if (!res.accepted) {
            val secLeft = (res.remainingCooldownMs + 999) / 1000
            cooldownHint = "圣杯刚落定，稍等片刻（约 ${secLeft} 秒）再掷下一回"
            onBanner(cooldownHint!!)
            return
        }
        cooldownHint = null
        lastCastMs = newLast
        prefs.edit().putLong("last_cast_ms", newLast).apply()
        result = res
        flying = true
        scope.launch {
            flyAnim.snapTo(0f)
            flyAnim.animateTo(1f, tween(durationMillis = 1050))
            flying = false
            val out = res.outcome ?: return@launch
            history = (listOf(out.zh) + history).take(3)
            if (res.coinBonus > 0) {
                addCoins(res.coinBonus)
                dailyBonus = res.dailyBonusAfter
                castsToday += 1
                prefs.edit()
                    .putInt("bonus_$todayIso", res.dailyBonusAfter)
                    .putInt("count_$todayIso", prefs.getInt("count_$todayIso", 0) + 1)
                    .apply()
                onBanner("一掷圣杯！诸事顺遂 · 今日香火福缘 +${res.coinBonus} 工分")
            }
        }
    }

    AnimatedAppDialog(onDismissRequest = { if (!flying) onClose() }) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(CardWhite)
                .border(1.dp, Line, RoundedCornerShape(26.dp)).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("🏮 星愿小庙 · 抛掷圣杯", fontFamily = Sans, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink)
            Text("心里默念一件事，掷两片木筊：一正一反为「圣杯」，两平面为「笑杯」，两凸面为「阴杯」。", fontFamily = Sans, fontSize = 11.sp, lineHeight = 16.sp, color = InkSoft)

            Box(Modifier.fillMaxWidth().height(188.dp).clip(RoundedCornerShape(20.dp))) {
                val resSnap = result
                val flyingNow = flying
                Canvas(Modifier.fillMaxWidth().height(188.dp)) {
                    val w = size.width; val h = size.height
                    // 中式供桌背景（深朱红绒布）
                    drawRect(Brush.verticalGradient(listOf(Color(0xFF7B1E26), Color(0xFF9E2A2B), Color(0xFF5E141C))))
                    // 供桌金色回纹边框
                    drawRoundRect(Color(0xFFFFD86B).copy(alpha = 0.55f), Offset(14.dp.toPx(), 14.dp.toPx()), Size(w - 28.dp.toPx(), h - 28.dp.toPx()), androidx.compose.ui.geometry.CornerRadius(14.dp.toPx(), 14.dp.toPx()), style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()))
                    // 铜香炉与青烟（左上）
                    val lx = w * 0.14f; val ly = h * 0.78f
                    drawOval(Color(0xFF8D6E63), Offset(lx - 20.dp.toPx(), ly - 14.dp.toPx()), Size(40.dp.toPx(), 22.dp.toPx()))
                    drawLine(Color(0xFF6D4C41), Offset(lx - 10.dp.toPx(), ly + 5.dp.toPx()), Offset(lx - 12.dp.toPx(), ly + 13.dp.toPx()), 3.dp.toPx())
                    drawLine(Color(0xFF6D4C41), Offset(lx + 10.dp.toPx(), ly + 5.dp.toPx()), Offset(lx + 12.dp.toPx(), ly + 13.dp.toPx()), 3.dp.toPx())
                    val tNow = System.currentTimeMillis() / 1000f
                    for (s in 0..5) {
                        val ph = ((tNow * 0.35f + s / 6f) % 1f)
                        drawCircle(Color.White.copy(alpha = 0.22f * (1f - ph)), (4 + ph * 10).dp.toPx(), Offset(lx + sin(ph * 6f + s) * 6.dp.toPx(), ly - 16.dp.toPx() - ph * 65.dp.toPx()))
                    }

                    // 两片筊杯落点
                    val centerX = w * 0.56f; val baseY = h * 0.62f
                    val spots = listOf(Offset(centerX - 42.dp.toPx(), baseY), Offset(centerX + 42.dp.toPx(), baseY))
                    val faces = if (resSnap != null && !flyingNow) listOf(resSnap.faceA, resSnap.faceB) else listOf(true, true)
                    val flightP = flyAnim.value
                    for (i in 0..1) {
                        val spot = spots[i]
                        if (flyingNow) {
                            // 抛物线飞起旋转
                            val arc = sin(flightP * Math.PI.toFloat()) * 72.dp.toPx()
                            val wobbleX = sin(flightP * 9f + i * 2f) * 18.dp.toPx()
                            val rot = (1f - flightP) * 540f * (if (i == 0) 1f else -1f)
                            rotate(rot, spot + Offset(wobbleX, 0f) + Offset(0f, -arc)) {
                                drawJiaoCup(spot + Offset(wobbleX, -arc), 24.dp.toPx(), flatUp = true, sideView = (flightP * 8 + i).toInt() % 2 == 0)
                            }
                        } else {
                            drawJiaoCup(spot, 24.dp.toPx(), flatUp = faces[i], sideView = false)
                        }
                    }
                }
            }

            // 结果展示
            val out: JiaoOutcome? = result?.outcome
            if (out != null && !flying) {
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                        .background(
                            when (out) {
                                JiaoOutcome.SHENG -> Color(0xFFFFF3D6)
                                JiaoOutcome.XIAO -> Color(0xFFEAF6EF)
                                JiaoOutcome.YIN -> Color(0xFFF2F0F7)
                            }
                        ).padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(out.zh, fontFamily = Sans, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = if (out == JiaoOutcome.SHENG) Color(0xFFB45309) else Ink)
                        Text("  ${out.badge}", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Teal)
                    }
                    Text(out.advice, fontFamily = Sans, fontSize = 12.sp, lineHeight = 17.sp, color = InkSoft)
                    if (result?.coinBonus ?: 0 > 0) {
                        Text("香火福缘 +${result!!.coinBonus} 工分（每日最多 +${JiaoCupEngine.DAILY_BONUS_CAP}，今日已领 $dailyBonus）", fontFamily = Sans, fontSize = 10.5.sp, color = Teal, fontWeight = FontWeight.Bold)
                    }
                    if (history.isNotEmpty()) {
                        Text("连掷记录：${history.joinToString(" → ")}", fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft)
                    }
                }
            } else {
                Text("今日已求 ${prefs.getInt("count_$todayIso", castsToday)} 次 · 每日圣杯福缘工分上限 +${JiaoCupEngine.DAILY_BONUS_CAP}（已得 $dailyBonus）。", fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft)
            }

            val hintNow = cooldownHint
            if (hintNow != null && flying == false) {
                Text(hintNow, fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = androidx.compose.ui.graphics.Color(0xFFB45309), modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(androidx.compose.ui.graphics.Color(0xFFFFF7E6)).padding(horizontal = 10.dp, vertical = 8.dp))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PressBox(
                    onClick = { doCast() },
                    modifier = Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(16.dp)).background(if (flying) Line else Color(0xFFB91C1C))
                ) {
                    Text(if (flying) "圣杯落下中…" else "掷圣杯", fontFamily = Sans, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
                PressBox(
                    onClick = { onClose() },
                    modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(Color(0xFFF1EFEA)).padding(horizontal = 20.dp).height(48.dp)
                ) {
                    Text("离开", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = InkSoft)
                }
            }
        }
    }
}

/** 画一片筊杯：flatUp=true 画浅色椭圆平面（阳面），false 画月牙凸弧侧面（阴面）。 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawJiaoCup(center: Offset, r: Float, flatUp: Boolean, sideView: Boolean) {
    drawOval(Color(0x55000000), Offset(center.x - r * 0.9f, center.y + r * 0.52f), Size(r * 1.8f, r * 0.32f))
    if (flatUp) {
        drawOval(Color(0xFFB5653A), Offset(center.x - r, center.y - r * 0.52f), Size(r * 2f, r * 1.04f))
        drawOval(Color(0xFFD68A56), Offset(center.x - r * 0.78f, center.y - r * 0.36f), Size(r * 1.56f, r * 0.72f))
        drawOval(Color(0x338B3E18), Offset(center.x - r * 0.45f, center.y - r * 0.18f), Size(r * 0.9f, r * 0.36f))
    } else {
        val path = Path().apply {
            moveTo(center.x - r, center.y + r * 0.35f)
            quadraticBezierTo(center.x, center.y - r * 0.95f, center.x + r, center.y + r * 0.35f)
            quadraticBezierTo(center.x, center.y + r * 0.05f, center.x - r, center.y + r * 0.35f)
            close()
        }
        drawPath(path, if (sideView) Color(0xFF9C4F2C) else Color(0xFFA85630))
        drawLine(Color(0x558B3E18), Offset(center.x - r * 0.6f, center.y + r * 0.2f), Offset(center.x + r * 0.6f, center.y + r * 0.2f), 1.2f)
    }
}
