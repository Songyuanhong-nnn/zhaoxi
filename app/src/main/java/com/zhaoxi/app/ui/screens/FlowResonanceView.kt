package com.zhaoxi.app.ui.screens

import android.content.Context
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhaoxi.app.data.TaskItem
import com.zhaoxi.app.data.TaskType
import com.zhaoxi.app.data.iso
import com.zhaoxi.app.focus.AttentionResonance
import com.zhaoxi.app.focus.FocusEngine
import com.zhaoxi.app.focus.FocusOverlay
import com.zhaoxi.app.focus.FocusPurity
import com.zhaoxi.app.focus.ResonancePhase
import com.zhaoxi.app.focus.SpectrumShard
import com.zhaoxi.app.state.ZhaoxiState
import com.zhaoxi.app.town.ImmersiveSceneSpec
import com.zhaoxi.app.ui.components.AnimatedAppDialog
import com.zhaoxi.app.ui.AppLang
import com.zhaoxi.app.ui.components.PressBox
import com.zhaoxi.app.ui.components.Text
import com.zhaoxi.app.ui.theme.Amber
import com.zhaoxi.app.ui.theme.AmberSoft
import com.zhaoxi.app.ui.theme.CardWhite
import com.zhaoxi.app.ui.theme.Coral
import com.zhaoxi.app.ui.theme.CoralSoft
import com.zhaoxi.app.ui.theme.Display
import com.zhaoxi.app.ui.theme.Ink
import com.zhaoxi.app.ui.theme.InkFaint
import com.zhaoxi.app.ui.theme.InkSoft
import com.zhaoxi.app.ui.theme.InkSolid
import com.zhaoxi.app.ui.theme.Lime
import com.zhaoxi.app.ui.theme.Line
import com.zhaoxi.app.ui.theme.OnLime
import com.zhaoxi.app.ui.theme.Paper
import com.zhaoxi.app.ui.theme.PaperDeep
import com.zhaoxi.app.ui.theme.Sans
import com.zhaoxi.app.ui.theme.Teal
import com.zhaoxi.app.ui.theme.TealSoft
import java.time.LocalDate
import kotlin.math.PI
import kotlin.math.sin

private const val RESONANCE_PREFS = "zhaoxi_focus_resonance_prefs"
private const val KEY_PARKED = "parked_notes"

private fun loadParkedNotes(ctx: Context): List<String> = runCatching {
    val raw = ctx.getSharedPreferences(RESONANCE_PREFS, Context.MODE_PRIVATE).getString(KEY_PARKED, null) ?: return emptyList()
    val arr = org.json.JSONArray(raw)
    (0 until arr.length()).map { arr.optString(it, "") }.filter { it.isNotBlank() }
}.getOrDefault(emptyList())

private fun saveParkedNotes(ctx: Context, notes: List<String>) {
    ctx.getSharedPreferences(RESONANCE_PREFS, Context.MODE_PRIVATE).edit()
        .putString(KEY_PARKED, org.json.JSONArray(notes).toString()).apply()
}

/** 参数化晶片绘制：切面、柱高、色相与底部光谱带完全由本次专注数据决定，不来自购买。 */
@Composable
fun ShardCrystalGlyph(shard: SpectrumShard, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        val wear = com.zhaoxi.app.focus.CrystalWearPolicy.wearFraction(shard.epochMs, System.currentTimeMillis())
        if (com.zhaoxi.app.focus.CrystalWearPolicy.isExpired(shard.epochMs, System.currentTimeMillis())) return@Canvas
        val wearAlpha = com.zhaoxi.app.focus.CrystalWearPolicy.alphaFactor(wear)
        val wearScale = com.zhaoxi.app.focus.CrystalWearPolicy.scaleFactor(wear)
        val wearSat = 1f - 0.28f * wear
        val centerX = w * 0.5f
        // 底部光谱色带（5 段，圆润胶囊）
        val barH = h * 0.075f
        val barTop = h * 0.90f
        val gap = w * 0.022f
        val bandList = shard.bandHues.ifEmpty { listOf(shard.hue.toInt()) }
        val nBands = bandList.size
        val barW = (w * 0.84f - gap * (nBands - 1)) / nBands
        bandList.forEachIndexed { i, bh ->
            drawRoundRect(
                color = Color.hsv(bh.toFloat(), 0.68f * wearSat, 0.86f).copy(alpha = wearAlpha),
                topLeft = Offset(w * 0.08f + i * (barW + gap), barTop),
                size = Size(barW, barH),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(barH / 2f, barH / 2f)
            )
        }

        // 六棱柱石英晶体：平顶柱身 + 顶部锥尖（棱柱高占比由时长决定，最低也是修长晶柱）
        val colBaseY = barTop - h * 0.035f
        val maxApexRise = h * 0.76f
        val apexY = (colBaseY - maxApexRise * shard.heightRatio * wearScale).coerceAtLeast(h * 0.04f)
        val shoulderY = apexY + (colBaseY - apexY) * 0.30f
        // 磨损微缩（围绕晶柱底部中心缩放）
        val halfW = w * 0.27f * wearScale
        val xL = centerX - halfW
        val xR = centerX + halfW
        val xmL = centerX - halfW * 0.45f
        val xmR = centerX + halfW * 0.45f

        // 径向渐隐背光晕（无硬边圆斑）
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color.hsv(shard.hue, 0.50f * wearSat, 1f).copy(alpha = 0.34f * wearAlpha), Color.Transparent),
                center = Offset(centerX, (apexY + colBaseY) * 0.5f),
                radius = w * 0.48f
            ),
            radius = w * 0.48f,
            center = Offset(centerX, (apexY + colBaseY) * 0.5f)
        )

        // 外轮廓（六棱晶柱）
        val body = Path().apply {
            moveTo(centerX, apexY)
            lineTo(xR, shoulderY)
            lineTo(xR, colBaseY)
            lineTo(xL, colBaseY)
            lineTo(xL, shoulderY)
            close()
        }
        drawPath(
            path = body,
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.hsv(shard.hue, 0.30f * wearSat, 1f).copy(alpha = wearAlpha),
                    Color.hsv((shard.hue + 12f) % 360f, 0.62f * wearSat, 0.86f).copy(alpha = wearAlpha),
                    Color.hsv((shard.hue + 24f) % 360f, 0.78f * wearSat, 0.62f).copy(alpha = wearAlpha)
                ),
                start = Offset(xL, apexY),
                end = Offset(xR, colBaseY)
            )
        )
        // 左侧受光面（让晶体有立体折光层次）
        val leftFacet = Path().apply {
            moveTo(centerX, apexY)
            lineTo(xmL, shoulderY)
            lineTo(xmL, colBaseY)
            lineTo(xL, colBaseY)
            lineTo(xL, shoulderY)
            close()
        }
        drawPath(leftFacet, color = Color.White.copy(alpha = 0.24f * wearAlpha))

        // 右侧面加深面
        val rightFacet = Path().apply {
            moveTo(centerX, apexY)
            lineTo(xR, shoulderY)
            lineTo(xR, colBaseY)
            lineTo(xmR, colBaseY)
            lineTo(xmR, shoulderY)
            close()
        }
        drawPath(rightFacet, color = Color.hsv(shard.hue, 0.85f * wearSat, 0.45f).copy(alpha = 0.22f * wearAlpha))

        // 刻面棱线
        val facetLines = (shard.facets - 4).coerceIn(0, 8)
        val edgeW = 1.3.dp.toPx()
        drawLine(Color.White.copy(alpha = 0.55f), Offset(xL, shoulderY), Offset(xR, shoulderY), strokeWidth = edgeW)
        drawLine(Color.White.copy(alpha = 0.45f), Offset(centerX, apexY), Offset(centerX, colBaseY), strokeWidth = edgeW * 0.85f)
        // 按晶片切面数增加内部折射线（数据驱动可见差异）
        for (i in 1..(facetLines / 2 + 1)) {
            val ratio = i.toFloat() / (facetLines / 2 + 2)
            val topX = xL + (xR - xL) * ratio
            drawLine(
                color = Color.White.copy(alpha = 0.26f),
                start = Offset(topX, shoulderY),
                end = Offset(centerX + (topX - centerX) * 0.6f, colBaseY),
                strokeWidth = 0.9.dp.toPx()
            )
        }
        // 晶柱轮廓描边
        drawPath(path = body, color = Color.White.copy(alpha = 0.55f * wearAlpha), style = Stroke(width = 1.2.dp.toPx()))
        // 风化裂纹：随每日磨损条数增多（约 7 天完全消散前逐渐明显）
        val cracks = com.zhaoxi.app.focus.CrystalWearPolicy.crackCount(wear)
        for (ci in 0 until cracks) {
            val startX = xL + (xR - xL) * ((ci * 0.23f + 0.14f) % 0.8f)
            val startY = shoulderY + (colBaseY - shoulderY) * (0.12f + 0.13f * (ci % 3))
            drawLine(
                Color(0xFF1E293B).copy(alpha = 0.48f * wearAlpha),
                Offset(startX, startY),
                Offset(startX + (if (ci % 2 == 0) 1 else -1) * (xR - xL) * 0.14f, (startY + (colBaseY - shoulderY) * 0.24f).coerceAtMost(colBaseY)),
                strokeWidth = 0.85.dp.toPx()
            )
        }
    }
}

/** 共鸣频带：流动正弦叠加波，形态与色彩随当前心流阶段变化（非种树/非圆环计时）。 */
@Composable
private fun ResonanceWaveCanvas(phase: ResonancePhase, running: Boolean, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "resonanceWave")
    val phaseShift by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(animation = tween(durationMillis = if (running) 5200 else 9000, easing = LinearEasing)),
        label = "wavePhase"
    )
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val midY = h * 0.52f
        data class WaveLayer(val color: Color, val ampPx: Float, val freq: Float, val offsetP: Float)
        val layers = when (phase) {
            ResonancePhase.TUNING -> listOf(
                WaveLayer(Color(0xFF7ED9C3).copy(alpha = 0.28f), h * 0.30f, 1.0f, 0f),
                WaveLayer(Color(0xFF7ED9C3).copy(alpha = 0.55f), h * 0.22f, 1.6f, 1.4f)
            )
            ResonancePhase.RESONANCE -> listOf(
                WaveLayer(Color(0xFF5CE0B8).copy(alpha = 0.24f), h * 0.20f, 2.2f, 0.8f),
                WaveLayer(Color(0xFFDDF26B).copy(alpha = 0.85f), h * 0.14f, 2.6f, 0f)
            )
            ResonancePhase.INTEGRATION -> listOf(
                WaveLayer(Color(0xFFFFB020).copy(alpha = 0.28f), h * 0.18f, 1.8f, 0.5f),
                WaveLayer(Color(0xFFFFD166).copy(alpha = 0.9f), h * 0.13f, 2.4f, 1.2f)
            )
        }
        layers.forEachIndexed { idx, layer ->
            val path = Path()
            val steps = 48
            for (s in 0..steps) {
                val x = w * s / steps
                val env = sin(PI.toFloat() * s.toFloat() / steps.toFloat()) // 两端收束包络
                val y = midY + sin((s.toFloat() / steps) * 2f * PI.toFloat() * layer.freq + phaseShift + layer.offsetP + idx) * layer.ampPx * env
                if (s == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path = path, color = layer.color, style = Stroke(width = (3f - idx).dp.toPx(), cap = StrokeCap.Round))
        }
    }
}

@Composable
fun FlowResonanceView(
    state: ZhaoxiState,
    duration: Int,
    onDurationChange: (Int) -> Unit,
    onCustomDuration: () -> Unit,
    enforced: Boolean,
    onEnforcedChange: (Boolean) -> Unit,
    onOpenWhitelist: () -> Unit,
    onOpenNoise: () -> Unit,
    onOpenTaskPicker: () -> Unit,
    onStartResonance: (anchor: String) -> Unit,
    onAbandonRequest: () -> Unit,
    onBanner: (String) -> Unit
) {
    val ctx = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    val running = FocusEngine.running
    val paused = FocusEngine.paused
    val remain = FocusEngine.remainSec
    val total = FocusEngine.totalSec.coerceAtLeast(1)
    val elapsedSec = (total - remain).coerceAtLeast(0)
    val phase = AttentionResonance.phaseFor(elapsedSec, total)
    val shards = remember(state.data.focus.shards) { com.zhaoxi.app.focus.CrystalWearPolicy.visibleShards(state.data.focus.shards, System.currentTimeMillis()) }

    var anchorInput by rememberSaveable { mutableStateOf("") }
    var parked by remember { mutableStateOf(loadParkedNotes(ctx)) }
    var parkInput by rememberSaveable { mutableStateOf("") }
    var noteInput by remember { mutableStateOf("") }
    var notePanelOpen by remember { mutableStateOf(false) }
    var hideClock by rememberSaveable { mutableStateOf(false) }
    var selectedShardId by remember { mutableStateOf<String?>(null) }

    val shape = RoundedCornerShape(26.dp)
    val mainAnchor = anchorInput.trim().ifBlank { FocusEngine.taskTitle }

    fun persistParked(next: List<String>) {
        parked = next
        saveParkedNotes(ctx, next)
    }

    fun parkCurrentInput() {
        val t = parkInput.trim()
        if (t.isNotEmpty() && parked.size < 30) {
            persistParked(parked + t)
            parkInput = ""
        }
        keyboard?.hide()
    }

    fun submitSessionThought() {
        val t = noteInput.trim()
        if (t.isNotEmpty()) {
            FocusEngine.recordDistraction(t)
            noteInput = ""
            notePanelOpen = false
            keyboard?.hide()
            onBanner(AppLang.t("杂念已收进舱内 · 自察回神 +1", "Thought parked · self-return +1"))
        } else {
            keyboard?.hide()
            notePanelOpen = false
        }
    }

    fun convertNotesToTasks(notes: List<String>) {
        val valid = notes.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(20)
        if (valid.isEmpty()) {
            onBanner(AppLang.t("暂无可转换的杂念", "No stray thoughts to convert"))
            return
        }
        val now = System.currentTimeMillis()
        val today = LocalDate.now().iso()
        val items = valid.mapIndexed { idx, n ->
            TaskItem(
                id = "focus_note_${now}_$idx",
                title = AttentionResonance.sanitizeNoteTitle(n),
                type = TaskType.TASK,
                date = today,
                time = null,
                source = "focus_note"
            )
        }
        state.addTasks(items)
        onBanner(AppLang.t("已把 ${items.size} 条杂念转为今天的待办任务", "Converted ${items.size} stray thoughts into today's tasks"))
    }

    Column(Modifier.fillMaxWidth().padding(bottom = 36.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {

        // ------------------------------------------------ 结束结算与晶片凝结卡（优先显示）
        val session = FocusEngine.lastSession
        if (session != null && !session.abandoned && !session.silent) {
            val sessionId = session.sessionId
            val alreadySaved = shards.any { it.id == "shard_$sessionId" }
            var purity by remember(sessionId) { mutableStateOf(FocusPurity.STEADY) }
            var outcome by remember(sessionId) { mutableStateOf("") }
            val previewShard = remember(sessionId, purity, outcome) {
                AttentionResonance.buildShard(
                    sessionId = session.sessionId,
                    epochMs = session.endedAtMs,
                    minutes = session.minutes,
                    plannedMinutes = session.plannedMinutes,
                    purity = purity,
                    selfReturns = session.selfReturns,
                    anchor = session.anchor,
                    outcome = outcome,
                    notes = session.distractions
                )
            }
            Column(
                Modifier.fillMaxWidth().clip(shape)
                    .background(Brush.verticalGradient(listOf(Color(0xFF18342E), Color(0xFF102520))))
                    .border(1.dp, Teal.copy(alpha = 0.5f), shape).padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    if (alreadySaved) AppLang.t("已凝结并收入晶架", "Shard saved to collection")
                    else AppLang.t("专注完成 · 凝结你的心流晶片", "Session complete — condense your shard"),
                    fontFamily = Sans, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Lime
                )
                Text(
                    AppLang.t(
                        "有效专注 ${session.minutes} 分钟 · 自察回神 ${session.selfReturns} 次 · 杂念记录 ${session.distractions.size} 条",
                        "${session.minutes} focused min · ${session.selfReturns} self-returns · ${session.distractions.size} notes"
                    ),
                    fontFamily = Sans, fontSize = 11.5.sp, color = Color(0xFFB8D6CC)
                )
                if (previewShard != null) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        ShardCrystalGlyph(previewShard, modifier = Modifier.size(width = 86.dp, height = 128.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                AppLang.t("心流指数 ${previewShard.score}", "Flow index ${previewShard.score}"),
                                fontFamily = Display, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color(0xFFDDF26B)
                            )
                            Text(
                                AppLang.t(
                                    "${previewShard.facets} 切面晶柱 · 锚点「${previewShard.anchor.take(14)}」",
                                    "${previewShard.facets} facets · anchor ${previewShard.anchor.take(14)}"
                                ),
                                fontFamily = Sans, fontSize = 11.sp, color = Color(0xFFC9E8DE)
                            )
                            Text(
                                AppLang.t("纯度自评与回神次数会实时改变晶体的切面与色泽", "Self-rated purity and self-returns shape its facets and hue"),
                                fontFamily = Sans, fontSize = 10.sp, lineHeight = 15.sp, color = Color(0xFF8FB3A8)
                            )
                        }
                    }
                }
                if (!alreadySaved) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FocusPurity.entries.forEach { p ->
                            val on = purity == p
                            PressBox(
                                onClick = { purity = p },
                                modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                                    .background(if (on) Color(0xFFDDF26B) else Color(0xFF24473E)).padding(vertical = 9.dp)
                            ) {
                                Text(p.zh, fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (on) Color(0xFF102520) else Color(0xFFD4ECE5))
                            }
                        }
                    }
                    OutlinedTextField(
                        value = outcome,
                        onValueChange = { outcome = it.take(80) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        placeholder = { Text(AppLang.t("这段专注产出了什么？一句话（可空）", "What did you produce? One line (optional)"), fontFamily = Sans, fontSize = 12.sp, color = Color(0xFF7FA398)) },
                        textStyle = TextStyle(fontFamily = Sans, fontSize = 13.sp, color = Color.White),
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = androidx.compose.ui.graphics.Color.White, unfocusedTextColor = androidx.compose.ui.graphics.Color.White, 
                            focusedBorderColor = Color(0xFFDDF26B), unfocusedBorderColor = Color(0xFF3B665B),
                            focusedContainerColor = Color(0xFF14302A), unfocusedContainerColor = Color(0xFF14302A),
                            cursorColor = Color(0xFFDDF26B)
                        )
                    )
                    PressBox(
                        onClick = {
                            previewShard?.let { sh ->
                                state.addFocusShard(sh.encode())
                                onBanner(AppLang.t("已收入心流晶架 · 心流指数 ${sh.score}", "Added to your crystal shelf · index ${sh.score}"))
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFFDDF26B))
                    ) {
                        Text(AppLang.t("凝结并收入晶架", "Condense & save shard"), fontFamily = Sans, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color(0xFF14231D))
                    }
                }
                if (session.distractions.isNotEmpty()) {
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFF23473E)).clickable {
                            convertNotesToTasks(session.distractions)
                            FocusEngine.clearLastSession()
                        }.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            AppLang.t("把本次 ${session.distractions.size} 条杂念一键转为今日待办 →", "Convert ${session.distractions.size} notes into today's tasks →"),
                            fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFFDDF26B), modifier = Modifier.weight(1f)
                        )
                    }
                }
                PressBox(
                    onClick = { FocusEngine.clearLastSession() },
                    modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 2.dp)
                ) {
                    Text(AppLang.t("收起结算卡", "Dismiss summary"), fontFamily = Sans, fontSize = 11.sp, color = Color(0xFF8FB3A8), modifier = Modifier.padding(vertical = 4.dp, horizontal = 12.dp))
                }
            }
        } else if (session != null && !session.silent && session.abandoned && session.distractions.isNotEmpty()) {
            // 放弃场景不惩罚否定，仅把已记录的杂念交还用户处理
            Column(
                Modifier.fillMaxWidth().clip(shape).background(AmberSoft).border(1.dp, Amber.copy(alpha = 0.4f), shape).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(AppLang.t("本次专注中断了，但你在过程中记下了 ${session.distractions.size} 条杂念", "Session stopped — you still captured ${session.distractions.size} notes"), fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                Text(AppLang.t("这些念头值得被处理，而不是丢掉。可以把它们转成今天稍后的待办。", "These thoughts are worth handling — turn them into tasks for later today."), fontFamily = Sans, fontSize = 11.sp, color = InkSoft)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PressBox(onClick = { convertNotesToTasks(session.distractions); FocusEngine.clearLastSession() }, modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(CardWhite).padding(vertical = 9.dp)) {
                        Text(AppLang.t("转为今日待办", "Convert to tasks"), fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Teal)
                    }
                    PressBox(onClick = { FocusEngine.clearLastSession() }, modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(CardWhite).padding(vertical = 9.dp, horizontal = 14.dp)) {
                        Text(AppLang.t("知道了", "OK"), fontFamily = Sans, fontSize = 11.5.sp, color = InkSoft)
                    }
                }
            }
        }

        // ------------------------------------------------ 主共鸣卡
        Column(
            Modifier.fillMaxWidth().clip(shape).background(if (running) Color(0xFF10231F) else CardWhite)
                .border(1.dp, if (running) Teal.copy(alpha = 0.45f) else Line, shape).padding(horizontal = 20.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (!running) {
                Text(
                    AppLang.t("心流调律 · 共鸣晶谱", "Flow Tuning · Spectrum Shards"),
                    fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Teal
                )
                Text(
                    AppLang.t("不是等一棵树长大，而是让注意力找到同一个频率", "Not waiting for a tree to grow — tuning attention to one frequency"),
                    fontFamily = Sans, fontSize = 10.5.sp, color = InkFaint, modifier = Modifier.padding(top = 4.dp)
                )
                Spacer(Modifier.height(10.dp))
                Box(Modifier.fillMaxWidth().height(92.dp).clip(RoundedCornerShape(18.dp)).background(Color(0xFF10231F))) {
                    ResonanceWaveCanvas(ResonancePhase.RESONANCE, running = false, modifier = Modifier.fillMaxWidth().height(92.dp))
                    Column(Modifier.fillMaxWidth().height(92.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("${duration}:00", fontFamily = Display, fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Color(0xFFDDF26B))
                    }
                }
                Spacer(Modifier.height(14.dp))

                // 锚点目标输入
                OutlinedTextField(
                    value = anchorInput,
                    onValueChange = { anchorInput = it.take(60) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text(AppLang.t("本段唯一锚点（一句话目标）", "Single anchor for this session"), fontFamily = Sans, fontSize = 11.sp, color = Teal) },
                    placeholder = { Text(AppLang.t("例如：推完第 3 节公式 / 读完第 12 页并写 3 行笔记", "e.g. Finish section 3 equations"), fontFamily = Sans, fontSize = 11.sp, color = InkFaint) },
                    shape = RoundedCornerShape(14.dp),
                    textStyle = TextStyle(fontFamily = Sans, fontSize = 13.sp, color = Ink, fontWeight = FontWeight.Medium),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { keyboard?.hide() }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = com.zhaoxi.app.ui.theme.Ink, unfocusedTextColor = com.zhaoxi.app.ui.theme.Ink, 
                        focusedBorderColor = Teal, unfocusedBorderColor = Line,
                        focusedContainerColor = Paper, unfocusedContainerColor = Paper, cursorColor = Teal
                    )
                )
                Spacer(Modifier.height(8.dp))
                PressBox(onClick = onOpenTaskPicker, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Paper).padding(horizontal = 12.dp, vertical = 9.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (FocusEngine.taskTitle.isBlank()) AppLang.t("从今日任务中带入锚点（可选）", "Pick a task as anchor (optional)")
                            else AppLang.t("已带入任务：${FocusEngine.taskTitle}（点我更换）", "Bound task: ${FocusEngine.taskTitle}"),
                            fontFamily = Sans, fontSize = 11.5.sp, color = InkSoft, modifier = Modifier.weight(1f), maxLines = 1
                        )
                        Text("›", fontFamily = Sans, fontSize = 15.sp, color = Teal)
                    }
                }

                Spacer(Modifier.height(12.dp))
                // 杂念暂存舱（认知卸载）
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Paper).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(AppLang.t("杂念暂存舱（开先存下脑子里挂着的事）", "Thought parking lot (offload before starting)"), fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = parkInput,
                            onValueChange = { parkInput = it.take(80) },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            placeholder = { Text(AppLang.t("担心忘掉的琐事、突然想查的东西…", "Something you are afraid to forget..."), fontFamily = Sans, fontSize = 11.sp, color = InkFaint) },
                            shape = RoundedCornerShape(12.dp),
                            textStyle = TextStyle(fontFamily = Sans, fontSize = 12.sp, color = Ink),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { parkCurrentInput() }),
                            colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = com.zhaoxi.app.ui.theme.Ink, unfocusedTextColor = com.zhaoxi.app.ui.theme.Ink, 
                                focusedBorderColor = Teal, unfocusedBorderColor = Line,
                                focusedContainerColor = CardWhite, unfocusedContainerColor = CardWhite
                            )
                        )
                        PressBox(
                            onClick = { parkCurrentInput() },
                            modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(InkSolid).padding(horizontal = 13.dp, vertical = 11.dp)
                        ) {
                            Text(AppLang.t("存入", "Park"), fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Lime)
                        }
                    }
                    if (parked.isNotEmpty()) {
                        parked.forEachIndexed { idx, note ->
                            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(CardWhite).padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(note, fontFamily = Sans, fontSize = 11.5.sp, color = Ink, modifier = Modifier.weight(1f), maxLines = 1)
                                Text(AppLang.t("转待办", "To task"), fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Teal, modifier = Modifier.clickable { convertNotesToTasks(listOf(note)); persistParked(parked.filterIndexed { i, _ -> i != idx }) }.padding(horizontal = 6.dp, vertical = 2.dp))
                                Text("×", fontFamily = Sans, fontSize = 13.sp, color = InkFaint, modifier = Modifier.clickable { persistParked(parked.filterIndexed { i, _ -> i != idx }) }.padding(horizontal = 4.dp))
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(15, 25, 45, 60, 90).forEach { m ->
                            val on = duration == m
                            PressBox(
                                onClick = { onDurationChange(m) },
                                modifier = Modifier.weight(1f).clip(RoundedCornerShape(50)).background(if (on) InkSolid else PaperDeep).padding(vertical = 8.dp)
                            ) { Text("${m}分", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (on) Lime else InkSoft) }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(120, 180, 240, 300).forEach { m ->
                            val on = duration == m
                            PressBox(
                                onClick = { onDurationChange(m) },
                                modifier = Modifier.weight(1f).clip(RoundedCornerShape(50)).background(if (on) InkSolid else PaperDeep).padding(vertical = 8.dp)
                            ) { Text("${m}分", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (on) Lime else InkSoft) }
                        }
                        val isC = duration !in listOf(15, 25, 45, 60, 90, 120, 180, 240, 300)
                        PressBox(
                            onClick = onCustomDuration,
                            modifier = Modifier.weight(1.1f).clip(RoundedCornerShape(50)).background(if (isC) InkSolid else PaperDeep).padding(vertical = 8.dp)
                        ) { Text(if (isC) "${duration}分" else AppLang.t("自定义", "Custom"), fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = if (isC) Lime else InkSoft) }
                    }
                }
                Spacer(Modifier.height(10.dp))
                PressBox(
                    onClick = {
                        val finalAnchor = mainAnchor.ifBlank { FocusEngine.taskTitle.ifBlank { AppLang.t("自由专注", "Free focus") } }
                        onStartResonance(finalAnchor)
                    },
                    modifier = Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(18.dp))
                        .background(Brush.horizontalGradient(listOf(Color(0xFF2F8F83), Color(0xFF56B89B))))
                ) {
                    Text(
                        AppLang.t("进入调律舱 · ${duration} 分钟", "Enter tuning chamber · $duration min"),
                        fontFamily = Sans, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(false to "普通", true to "强制拦回").forEach { (flag, label) ->
                        val on = enforced == flag
                        PressBox(
                            onClick = { onEnforcedChange(flag); if (!flag) FocusOverlay.hide() },
                            modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (on) InkSolid else Paper).padding(vertical = 8.dp)
                        ) {
                            Text(if (flag) "强制拦回" else "普通模式", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (on) Lime else InkSoft)
                        }
                    }
                    PressBox(onClick = onOpenWhitelist, modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(Paper).padding(vertical = 8.dp)) {
                        Text(AppLang.t("白名单", "Whitelist"), fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Teal)
                    }
                    PressBox(onClick = onOpenNoise, modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(Paper).padding(vertical = 8.dp)) {
                        Text(AppLang.t("白噪音", "Sounds"), fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Teal)
                    }
                }
            } else {
                // 进行中：共鸣舱
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        phase.zh,
                        fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                        color = when (phase) {
                            ResonancePhase.TUNING -> Color(0xFF7ED9C3)
                            ResonancePhase.RESONANCE -> Color(0xFFDDF26B)
                            ResonancePhase.INTEGRATION -> Color(0xFFFFB020)
                        }
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        AppLang.t(if (paused) "已暂停" else if (enforced) "强制拦回开启" else "共鸣进行中", if (paused) "Paused" else "Resonating"),
                        fontFamily = Sans, fontSize = 11.sp, color = Color(0xFF9EC4B8), modifier = Modifier.weight(1f)
                    )
                    PressBox(
                        onClick = { hideClock = !hideClock },
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0xFF1E3F37)).padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(if (hideClock) AppLang.t("显示时间", "Show clock") else AppLang.t("隐去倒计时", "Hide clock"), fontFamily = Sans, fontSize = 10.sp, color = Color(0xFFC9E8DE))
                    }
                }
                Spacer(Modifier.height(12.dp))
                Box(Modifier.fillMaxWidth().height(156.dp).clip(RoundedCornerShape(22.dp)).background(Color(0xFF0B1B18))) {
                    ResonanceWaveCanvas(phase = phase, running = !paused, modifier = Modifier.fillMaxWidth().height(156.dp))
                    Column(Modifier.fillMaxWidth().height(156.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                        if (hideClock) {
                            Text(
                                AppLang.t("不数秒，只推进锚点", "Focus on the anchor, not seconds"),
                                fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color(0xFFD4ECE5)
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                AppLang.t("已完成整体进度的 ${(FocusEngine.progress * 100).toInt()}%", "${(FocusEngine.progress * 100).toInt()}% of the way"),
                                fontFamily = Sans, fontSize = 11.sp, color = Color(0xFF7ED9C3)
                            )
                        } else {
                            Text(FocusEngine.clock(remain), fontFamily = Display, fontSize = 48.sp, fontWeight = FontWeight.Bold, color = Color(0xFFF2FBF7))
                            if (phase == ResonancePhase.TUNING && !paused) {
                                val cue = AttentionResonance.breathCue(elapsedSec)
                                Text(
                                    AppLang.t("呼吸引导：${cue.stageZh} · ${cue.secondsLeftInStage}s", "Breath: ${cue.stageZh} · ${cue.secondsLeftInStage}s"),
                                    fontFamily = Sans, fontSize = 11.sp, color = Color(0xFF7ED9C3)
                                )
                            } else {
                                Text(
                                    if (paused) AppLang.t("计时已暂停", "Timer paused") else AppLang.t("目标 ${total / 60} 分钟", "Target ${total / 60} min"),
                                    fontFamily = Sans, fontSize = 11.sp, color = Color(0xFF8FB3A8)
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    AppLang.t("当前锚点：${FocusEngine.anchor.ifBlank { FocusEngine.taskTitle }}", "Anchor: ${FocusEngine.anchor.ifBlank { FocusEngine.taskTitle }}"),
                    fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFFF2FBF7), maxLines = 2
                )
                Text(
                    AppLang.t(phase.hintZh, phase.hintEn),
                    fontFamily = Sans, fontSize = 11.sp, lineHeight = 16.sp, color = Color(0xFF9EC4B8), modifier = Modifier.padding(top = 3.dp)
                )

                Spacer(Modifier.height(14.dp))
                // 杂念捕手：一键回神 or 写下杂念
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PressBox(
                        onClick = {
                            FocusEngine.markSelfReturn()
                            onBanner(AppLang.t("已拉回注意力 · 第 ${FocusEngine.selfReturns} 次自察回神（不扣分）", "Refocused · self-return #${FocusEngine.selfReturns}"))
                        },
                        modifier = Modifier.weight(1.15f).height(48.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFF1F5A4C))
                    ) {
                        Text(AppLang.t("走神了，拉回一下", "Distracted — refocus"), fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFFDDF26B))
                    }
                    PressBox(
                        onClick = { notePanelOpen = !notePanelOpen },
                        modifier = Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFF25473E))
                    ) {
                        Text(AppLang.t("记个杂念", "Note a thought"), fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFFC9E8DE))
                    }
                }
                if (notePanelOpen) {
                    Spacer(Modifier.height(10.dp))
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFF17362F)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = noteInput,
                                onValueChange = { noteInput = it.take(100) },
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                                placeholder = { Text(AppLang.t("刚冒出来的杂念写这里…", "Type the stray thought..."), fontFamily = Sans, fontSize = 12.sp, color = Color(0xFF7FA398)) },
                                shape = RoundedCornerShape(12.dp),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = { submitSessionThought() }),
                                textStyle = TextStyle(fontFamily = Sans, fontSize = 13.sp, color = Color.White),
                                colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = androidx.compose.ui.graphics.Color.White, unfocusedTextColor = androidx.compose.ui.graphics.Color.White, 
                                    focusedBorderColor = Color(0xFFDDF26B), unfocusedBorderColor = Color(0xFF3B665B),
                                    focusedContainerColor = Color(0xFF102520), unfocusedContainerColor = Color(0xFF102520),
                                    cursorColor = Color(0xFFDDF26B)
                                )
                            )
                            PressBox(
                                onClick = { submitSessionThought() },
                                modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(Color(0xFFDDF26B)).padding(horizontal = 16.dp, vertical = 13.dp)
                            ) {
                                Text(AppLang.t("存", "Save"), fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFF102520))
                            }
                        }
                        Text(
                            AppLang.t("存好即回到锚点并记一次自察回神（可按键盘「完成」直接保存）", "Parks the thought & counts a self-return (press Done on keyboard)"),
                            fontFamily = Sans, fontSize = 10.5.sp, color = Color(0xFF9EC4B8)
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    AppLang.t("已自察回神 ${FocusEngine.selfReturns} 次 · 杂念舱 ${FocusEngine.distractions.size} 条（回神不扣分）", "Self-returns ${FocusEngine.selfReturns} · parked ${FocusEngine.distractions.size}"),
                    fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF7ED9C3)
                )
                if (FocusEngine.distractions.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    FocusEngine.distractions.takeLast(4).forEach { d ->
                        Text("· $d", fontFamily = Sans, fontSize = 11.sp, color = Color(0xFFB8D6CC), maxLines = 1)
                    }
                }

                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PressBox(
                        onClick = { if (paused) FocusEngine.resume() else FocusEngine.pause() },
                        modifier = Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(15.dp)).background(Color(0xFF2A4B43))
                    ) {
                        Text(if (paused) AppLang.t("继续专注", "Resume") else AppLang.t("暂停", "Pause"), fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFFDDF26B))
                    }
                    PressBox(
                        onClick = {
                            val ok = FocusEngine.finishEarly()
                            if (!ok) onBanner(AppLang.t("专注满 1 分钟后可提前收尾结算", "Focus at least 1 minute before early wrap-up"))
                        },
                        modifier = Modifier.weight(1.3f).height(48.dp).clip(RoundedCornerShape(15.dp)).background(Color(0xFFDDF26B))
                    ) {
                        Text(AppLang.t("做完提前收尾", "Wrap up early"), fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF10231F))
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    AppLang.t("事情提前做完了就选「提前收尾」，按实际专注时间正常结算，不当作放弃。", "Finished early? Use wrap-up to credit your actual focused time — not counted as giving up."),
                    fontFamily = Sans, fontSize = 10.sp, lineHeight = 15.sp, color = Color(0xFF8FB3A8)
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    AppLang.t("仍要放弃本次（不发工分并记一次中断）", "Abandon this session (no reward)"),
                    fontFamily = Sans, fontSize = 11.sp, color = Color(0xFFFF9B85),
                    modifier = Modifier.clickable { onAbandonRequest() }.padding(vertical = 6.dp, horizontal = 12.dp)
                )
            }
        }

        // ------------------------------------------------ 心流晶架
        Column(
            Modifier.fillMaxWidth().clip(shape).background(CardWhite).border(1.dp, Line, shape).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(AppLang.t("心流晶架 · ${shards.size} 枚", "Crystal Shelf · ${shards.size}"), fontFamily = Sans, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Ink)
                    Text(
                        AppLang.t("颜色按本次专注时长染色，每日磨损约 7 天自然消散", "Dyed by focus duration; weathers daily and fades in ~7 days"),
                        fontFamily = Sans, fontSize = 10.5.sp, color = InkFaint
                    )
                }
            }
            if (shards.isEmpty()) {
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Paper).padding(vertical = 18.dp, horizontal = 12.dp), contentAlignment = Alignment.Center) {
                    Text(AppLang.t("完成第一段心流调律后，这里会长出第一枚属于你的晶片。", "Finish your first tuning session to grow your first shard here."), fontFamily = Sans, fontSize = 11.5.sp, color = InkSoft)
                }
            } else {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    shards.take(30).forEach { sh ->
                        val sel = selectedShardId == sh.id
                        Column(
                            Modifier.width(98.dp).clip(RoundedCornerShape(16.dp)).background(if (sel) TealSoft else Paper)
                                .border(if (sel) 1.5.dp else 1.dp, if (sel) Teal else Line, RoundedCornerShape(16.dp))
                                .clickable { selectedShardId = if (sel) null else sh.id }.padding(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            ShardCrystalGlyph(sh, modifier = Modifier.size(width = 76.dp, height = 96.dp))
                            Text("${sh.score} 分", fontFamily = Display, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Teal)
                            Text("${sh.minutes}分钟", fontFamily = Sans, fontSize = 9.5.sp, color = InkSoft)
                            Text(sh.anchor, fontFamily = Sans, fontSize = 9.5.sp, color = Ink, maxLines = 1)
                        }
                    }
                }
                val selShard = shards.firstOrNull { it.id == selectedShardId }
                if (selShard != null) {
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Paper).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(AppLang.t("锚点：${selShard.anchor}", "Anchor: ${selShard.anchor}"), fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                        if (selShard.outcome.isNotBlank()) {
                            Text(AppLang.t("产出：${selShard.outcome}", "Output: ${selShard.outcome}"), fontFamily = Sans, fontSize = 12.sp, color = Teal)
                        }
                        Text(
                            AppLang.t("纯度「${selShard.purity.zh}」 · 自察回神 ${selShard.selfReturns} 次 · ${selShard.facets} 切面", "Purity ${selShard.purity.zh} · ${selShard.selfReturns} self-returns · ${selShard.facets} facets"),
                            fontFamily = Sans, fontSize = 11.sp, color = InkSoft
                        )
                        if (selShard.notes.isNotEmpty()) {
                            Text(AppLang.t("当时记下的杂念：", "Notes captured then:"), fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Ink)
                            selShard.notes.forEach { n -> Text("· $n", fontFamily = Sans, fontSize = 11.sp, color = InkSoft) }
                            PressBox(
                                onClick = { convertNotesToTasks(selShard.notes) },
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(TealSoft).padding(vertical = 8.dp)
                            ) {
                                Text(AppLang.t("把这批杂念转为今日待办", "Convert these notes to today's tasks"), fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.TealStrong)
                            }
                        }
                    }
                }
            }
        }

        // 底部极简数据条（保留统计透明度，不喧宾夺主）
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(20.dp)).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(AppLang.t("今日专注", "Today"), fontFamily = Sans, fontSize = 10.sp, color = InkSoft)
                Text("${state.data.focus.dayMinutes[LocalDate.now().iso()] ?: 0} 分", fontFamily = Display, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Ink)
            }
            Column(Modifier.weight(1f)) {
                Text(AppLang.t("累计专注", "Total"), fontFamily = Sans, fontSize = 10.sp, color = InkSoft)
                Text("${state.data.focus.minutes} 分", fontFamily = Display, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Ink)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(AppLang.t("工坊币（小镇通用）", "Workshop coins"), fontFamily = Sans, fontSize = 10.sp, color = InkSoft)
                Text("${state.data.focus.coins}", fontFamily = Display, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Teal)
            }
        }
    }
}


/**
 * 人话版「小镇专注」融合面板（配合小镇画布使用，不再使用「锚点/调律舱」等术语）。
 * 专注成果直接凝成晶石放在小镇晶石台上，杂念先寄进小镇邮筒并可一键转今日待办。
 */
@Composable
fun TownFocusFusionPanel(
    state: ZhaoxiState,
    game: TownGameState,
    duration: Int,
    onDurationChange: (Int) -> Unit,
    onCustomDuration: () -> Unit,
    enforced: Boolean,
    onEnforcedChange: (Boolean) -> Unit,
    onOpenWhitelist: () -> Unit,
    onOpenNoise: () -> Unit,
    onOpenTaskPicker: () -> Unit,
    onStartFocus: (goalText: String) -> Unit,
    onAbandonRequest: () -> Unit,
    onBanner: (String) -> Unit,
    showImmersiveCard: Boolean = true
) {
    val ctx = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    val running = FocusEngine.running
    val paused = FocusEngine.paused
    val remain = FocusEngine.remainSec
    val total = FocusEngine.totalSec.coerceAtLeast(1)
    val today = LocalDate.now()
    val shards = remember(state.data.focus.shards) { com.zhaoxi.app.focus.CrystalWearPolicy.visibleShards(state.data.focus.shards, System.currentTimeMillis()) }
    val immEntries = remember(state.data.tasks, today) { ImmersiveSceneSpec.entriesForToday(state.data.tasks, today) }

    var goalInput by rememberSaveable { mutableStateOf("") }
    var parked by remember { mutableStateOf(loadParkedNotes(ctx)) }
    var parkInput by rememberSaveable { mutableStateOf("") }
    var noteInput by remember { mutableStateOf("") }
    var noteOpen by remember { mutableStateOf(false) }
    var hideClock by rememberSaveable { mutableStateOf(false) }
    var shelfOpen by remember { mutableStateOf(false) }

    val shape = RoundedCornerShape(24.dp)

    fun persistParked(next: List<String>) {
        parked = next
        saveParkedNotes(ctx, next)
    }

    fun parkThought() {
        val t = parkInput.trim()
        if (t.isNotEmpty() && parked.size < 30) {
            persistParked(parked + t)
            parkInput = ""
            onBanner(AppLang.t("📮 已塞进邮筒，先安心做手头的事", "Parked in mailbox — focus on your task now"))
        }
        keyboard?.hide()
    }

    fun convertNotes(notes: List<String>) {
        val clean = notes.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(20)
        if (clean.isEmpty()) return
        val now = System.currentTimeMillis()
        val items = clean.mapIndexed { idx, n ->
            TaskItem(id = "town_note_${now}_$idx", title = AttentionResonance.sanitizeNoteTitle(n), type = TaskType.TASK, date = today.iso(), time = null, source = "town_note")
        }
        state.addTasks(items)
        onBanner(AppLang.t("已把 ${clean.size} 条杂念变成今天的待办事项", "Turned ${clean.size} notes into today's tasks"))
    }

    fun startImmersiveFromEntry(e: ImmersiveSceneSpec.ImmersiveEntry) {
        if (running) {
            // 专注中也可体验，但避免连点叠开
        }
        if (game.immersiveKind != null) return
        game.startImmersive(e.kind, e.taskTitle, e.time, e.allowTransportSwitch)
        if (e.kind in listOf(ImmersiveSceneSpec.Kind.TRAIN, ImmersiveSceneSpec.Kind.FLIGHT, ImmersiveSceneSpec.Kind.COACH)) {
            game.lifeSessionKind = "TRAVEL"
            game.lifeSessionStartWallMs = System.currentTimeMillis()
        } else if (e.kind == ImmersiveSceneSpec.Kind.CINEMA) {
            game.lifeSessionKind = "MOVIE"
            game.lifeSessionStartWallMs = System.currentTimeMillis()
        }
    }

    fun saveSessionThought() {
        val t = noteInput.trim()
        if (t.isNotEmpty()) {
            FocusEngine.recordDistraction(t)
            noteInput = ""
            noteOpen = false
            keyboard?.hide()
            game.say("📮 杂念已塞进邮筒，回神继续！")
        } else {
            keyboard?.hide()
            noteOpen = false
        }
    }

    Column(Modifier.fillMaxWidth().padding(bottom = 36.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {

        // 今日行程实景快捷入口（今天有旅行/看电影等任务时一键进火车/飞机/影院场景）
        if (showImmersiveCard && immEntries.isNotEmpty()) {
            Column(
                Modifier.fillMaxWidth().clip(shape).background(CardWhite).border(1.dp, Line, shape).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(AppLang.t("🎫 今日行程实景（点一下直接进场景）", "Today's real-life scenes (tap to enter)"), fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink)
                Text(AppLang.t("旅行会进火车车厢、飞机舷窗或大巴前窗，看电影进影院观众席，其他任务也有专属画面。", "Train cabins, plane windows, buses, cinemas and more — one tap to enter."), fontFamily = Sans, fontSize = 10.5.sp, color = InkFaint)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    immEntries.take(4).forEach { e ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Paper).clickable { startImmersiveFromEntry(e) }.padding(horizontal = 11.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(e.kind.badge, fontSize = 20.sp, modifier = Modifier.padding(end = 8.dp))
                            Column(Modifier.weight(1f)) {
                                Text(e.kind.sceneTitle, fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink, maxLines = 1)
                                Text(e.taskTitle.take(18) + (e.time?.let { " · $it" } ?: ""), fontFamily = Sans, fontSize = 10.sp, color = InkSoft, maxLines = 1)
                            }
                            Text("去看看 ›", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Teal)
                        }
                    }
                }
            }
        }

        // 结算卡：专注完成后生成晶石放进小镇晶石台
        val session = FocusEngine.lastSession
        if (session != null && !session.abandoned && !session.silent) {
            val sessionId = session.sessionId
            val alreadySaved = shards.any { it.id == "shard_$sessionId" }
            var purity by remember(sessionId) { mutableStateOf(FocusPurity.STEADY) }
            var outcome by remember(sessionId) { mutableStateOf("") }
            val previewShard = remember(sessionId, purity, outcome) {
                AttentionResonance.buildShard(session.sessionId, session.endedAtMs, session.minutes, session.plannedMinutes, purity, session.selfReturns, 0, session.anchor, outcome, session.distractions)
            }
            Column(
                Modifier.fillMaxWidth().clip(shape).background(Color(0xFF17332C)).border(1.dp, Teal, shape).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(if (alreadySaved) "✅ 晶石已经摆上小镇晶石台啦" else "🎉 这次专心做完了！给你凝一颗晶石", fontFamily = Sans, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color(0xFFDDF26B))
                Text("专心了 ${session.minutes} 分钟 · 走神后自己拉回来 ${session.selfReturns} 次 · 记下杂念 ${session.distractions.size} 条", fontFamily = Sans, fontSize = 11.5.sp, color = Color(0xFFC9E8DE))
                if (previewShard != null) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        ShardCrystalGlyph(previewShard, modifier = Modifier.size(width = 80.dp, height = 120.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("漂亮度 ${previewShard.score}", fontFamily = Display, fontSize = 23.sp, fontWeight = FontWeight.Bold, color = Color(0xFFDDF26B))
                            Text("每颗晶石颜色和切面都不一样，来自你这次真实的数据", fontFamily = Sans, fontSize = 10.5.sp, color = Color(0xFFB8D6CC), lineHeight = 15.sp)
                        }
                    }
                }
                if (!alreadySaved) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(FocusPurity.DEEP to "很投入", FocusPurity.STEADY to "比较顺", FocusPurity.STRUGGLE to "有点难").forEach { (p, label) ->
                            val on = purity == p
                            PressBox(onClick = { purity = p }, modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (on) Color(0xFFDDF26B) else Color(0xFF24473E)).padding(vertical = 9.dp)) {
                                Text(label, fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (on) Color(0xFF102520) else Color(0xFFD4ECE5))
                            }
                        }
                    }
                    OutlinedTextField(
                        value = outcome, onValueChange = { outcome = it.take(80) }, modifier = Modifier.fillMaxWidth(), singleLine = true,
                        placeholder = { Text("这段干成了什么？一句话（可不填）", fontFamily = Sans, fontSize = 12.sp, color = Color(0xFF7FA398)) },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { keyboard?.hide() }),
                        textStyle = TextStyle(fontFamily = Sans, fontSize = 13.sp, color = Color.White), shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = androidx.compose.ui.graphics.Color.White, unfocusedTextColor = androidx.compose.ui.graphics.Color.White, focusedBorderColor = Color(0xFFDDF26B), unfocusedBorderColor = Color(0xFF3B665B), focusedContainerColor = Color(0xFF102520), unfocusedContainerColor = Color(0xFF102520), cursorColor = Color(0xFFDDF26B))
                    )
                    PressBox(
                        onClick = {
                            previewShard?.let { sh ->
                                state.addFocusShard(sh.encode())
                                game.say("✨ 新晶石已摆上小镇晶石台！")
                                onBanner("已放进小镇晶石台（地图广场北侧晶台可见）")
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFFDDF26B))
                    ) {
                        Text("放进小镇晶石台", fontFamily = Sans, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color(0xFF102520))
                    }
                }
                if (session.distractions.isNotEmpty()) {
                    PressBox(onClick = { convertNotes(session.distractions); FocusEngine.clearLastSession() }, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFF23473E)).padding(vertical = 10.dp)) {
                        Text("顺手把记下的 ${session.distractions.size} 条杂念变成今日待办", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFFDDF26B))
                    }
                }
                PressBox(onClick = { FocusEngine.clearLastSession() }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Text("先收起", fontFamily = Sans, fontSize = 11.sp, color = Color(0xFF8FB3A8), modifier = Modifier.padding(8.dp))
                }
            }
        } else if (session != null && !session.silent && session.abandoned && session.distractions.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().clip(shape).background(AmberSoft).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("刚才中断的专注里还留着 ${session.distractions.size} 条杂念", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink)
                    Text("要不要把它们留进今日待办，下次再做？", fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft)
                }
                PressBox(onClick = { convertNotes(session.distractions); FocusEngine.clearLastSession() }, modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(CardWhite).padding(horizontal = 10.dp, vertical = 8.dp)) {
                    Text("转待办", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Teal)
                }
            }
        }

        // 主操作面板
        Column(Modifier.fillMaxWidth().clip(shape).background(CardWhite).border(1.dp, Line, shape).padding(horizontal = 16.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(if (running) "小镇专心进行中" else "小镇专注 · 认真做好一件事", fontFamily = Sans, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Ink)
                    Text(
                        if (running) "小人在镇上专心干活，广场晶台上的晶石也在慢慢成形。"
                        else "写下这次想干成什么，专心做完会在小镇晶台留下专属晶石。",
                        fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, color = InkFaint
                    )
                }
                if (shards.isNotEmpty()) {
                    PressBox(onClick = { shelfOpen = true }, modifier = Modifier.clip(RoundedCornerShape(50)).background(TealSoft).padding(horizontal = 10.dp, vertical = 6.dp)) {
                        Text("晶石 ${shards.size}", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.TealStrong)
                    }
                }
            }

            if (!running) {
                OutlinedTextField(
                    value = goalInput, onValueChange = { goalInput = it.take(60) }, modifier = Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text("这次想干成什么？（一句话就行）", fontFamily = Sans, fontSize = 11.sp, color = Teal) },
                    placeholder = { Text("比如：写完实验报告第一页", fontFamily = Sans, fontSize = 11.sp, color = InkFaint) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { keyboard?.hide() }),
                    shape = RoundedCornerShape(14.dp), textStyle = TextStyle(fontFamily = Sans, fontSize = 13.sp, color = Ink, fontWeight = FontWeight.Medium),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = com.zhaoxi.app.ui.theme.Ink, unfocusedTextColor = com.zhaoxi.app.ui.theme.Ink, focusedBorderColor = Teal, unfocusedBorderColor = Line, focusedContainerColor = Paper, unfocusedContainerColor = Paper)
                )
                PressBox(onClick = onOpenTaskPicker, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Paper).padding(horizontal = 12.dp, vertical = 9.dp)) {
                    Text(if (FocusEngine.taskTitle.isBlank()) "或点我从今天的作业/任务里选一件 →" else "已选任务：${FocusEngine.taskTitle}（点我更换）", fontFamily = Sans, fontSize = 11.5.sp, color = InkSoft, maxLines = 1)
                }

                // 时长（覆盖到 300 分钟，直接对应下方 9 档晶石色阶）
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(15, 20, 25, 45, 60).forEach { m ->
                            val on = duration == m
                            PressBox(onClick = { onDurationChange(m) }, modifier = Modifier.weight(1f).clip(RoundedCornerShape(50)).background(if (on) InkSolid else PaperDeep).padding(vertical = 8.dp)) {
                                Text("${m}分", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (on) Lime else InkSoft)
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(90, 120, 180, 300).forEach { m ->
                            val on = duration == m
                            PressBox(onClick = { onDurationChange(m) }, modifier = Modifier.weight(1f).clip(RoundedCornerShape(50)).background(if (on) InkSolid else PaperDeep).padding(vertical = 8.dp)) {
                                Text("${m}分", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (on) Lime else InkSoft)
                            }
                        }
                        val isC = duration !in listOf(15, 20, 25, 45, 60, 90, 120, 180, 300)
                        PressBox(onClick = onCustomDuration, modifier = Modifier.weight(1f).clip(RoundedCornerShape(50)).background(if (isC) InkSolid else PaperDeep).padding(vertical = 8.dp)) {
                            Text(if (isC) "${duration}分" else "自定义", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = if (isC) Lime else InkSoft)
                        }
                    }
                }
                // 晶石台 9 档晶体档次实时预览 + 15–300 分钟完整色带指示（时间越长越偏紫，20 与 25 分仍分属不同档）
                run {
                    val tierCount = AttentionResonance.CRYSTAL_TIER_COUNT
                    val ct = AttentionResonance.crystalTierForMinutes(duration)
                    val ch = AttentionResonance.crystalHueForMinutes(duration)
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Paper).padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(18.dp).clip(RoundedCornerShape(5.dp)).background(Color.hsv(ch, 0.62f, 0.88f)))
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text("第 ${ct.index}/$tierCount 档 · ${ct.nameZh}（时长区间 ${ct.rangeLabel}）", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                                Text("共 $tierCount 档 · 覆盖到 300 分钟，时间越长越偏紫（青绿→蓝→深紫）", fontFamily = Sans, fontSize = 9.5.sp, color = InkSoft)
                            }
                        }
                        // 9 档全色带（按重新分配的分段权重，中位第 5 档中心右移到约 54%，后段紫系拉开饱和度/明度差），圆点落在对应档区间内
                        BoxWithConstraints(Modifier.fillMaxWidth().height(34.dp)) {
                            val fullW = maxWidth
                            Canvas(Modifier.fillMaxWidth().height(13.dp).clip(RoundedCornerShape(6.5.dp))) {
                                val ws = AttentionResonance.crystalBandWeights
                                val wSum = ws.sum()
                                var x0 = 0f
                                AttentionResonance.crystalTiers.forEachIndexed { idx, _ ->
                                    val segW = size.width * (ws[idx] / wSum)
                                    val hsv = AttentionResonance.tierSwatchHsvForIndex(idx)
                                    drawRect(Color.hsv(hsv.first, hsv.second, hsv.third), topLeft = Offset(x0, 0f), size = Size(segW + 0.4f, size.height))
                                    x0 += segW
                                    if (idx < AttentionResonance.crystalTiers.lastIndex) {
                                        drawLine(Color(0x66FFFFFF), Offset(x0, 0f), Offset(x0, size.height), strokeWidth = 1.2f)
                                    }
                                }
                            }
                            val posRatio = AttentionResonance.bandIndicatorFraction(duration)
                            Box(
                                Modifier.offset(x = fullW * posRatio - 5.dp, y = (-1.5).dp).size(16.dp)
                                    .clip(CircleShape).background(Color.hsv(ch, 0.62f, 0.88f)).border(2.5.dp, Color.White, CircleShape)
                            )
                            Text("低时青绿", fontFamily = Sans, fontSize = 8.sp, color = InkFaint, modifier = Modifier.align(Alignment.TopStart).padding(top = 18.dp))
                            Text("中位 · 星蓝晶", fontFamily = Sans, fontSize = 8.sp, fontWeight = FontWeight.Bold, color = Teal, modifier = Modifier.align(Alignment.TopCenter).padding(top = 18.dp))
                            Text("181–300 分钟偏紫", fontFamily = Sans, fontSize = 8.sp, color = InkFaint, modifier = Modifier.align(Alignment.TopEnd).padding(top = 18.dp))
                        }
                    }
                }
                PressBox(
                    onClick = {
                        val goal = goalInput.trim().ifBlank { FocusEngine.taskTitle.ifBlank { "自由专注" } }
                        game.jumpTo(344f, 160f) // 走到广场晶石台旁专心位置（可见晶台晶石生长）
                        onStartFocus(goal)
                    },
                    modifier = Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(18.dp)).background(Brush.horizontalGradient(listOf(Teal, Color(0xFF56B89B))))
                ) {
                    Text("开始专心做事 · ${duration} 分钟", fontFamily = Sans, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PressBox(onClick = { onEnforcedChange(!enforced); if (!enforced) FocusOverlay.hide() }, modifier = Modifier.weight(1.3f).clip(RoundedCornerShape(12.dp)).background(Paper).padding(vertical = 8.dp)) {
                        Text(if (enforced) "强制拦回：已开（点关）" else "强制拦回：关（点开）", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = if (enforced) Coral else InkSoft)
                    }
                    PressBox(onClick = onOpenWhitelist, modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(Paper).padding(vertical = 8.dp)) {
                        Text("白名单", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Teal)
                    }
                    PressBox(onClick = onOpenNoise, modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(Paper).padding(vertical = 8.dp)) {
                        Text("白噪音", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Teal)
                    }
                }
            } else {
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0xFF10231F)).padding(vertical = 18.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            when {
                                paused -> "已暂停，歇口气再继续"
                                elapsedStageIsTuning(elapsedSecOf(total, remain), total) -> "先深呼吸，慢慢进入状态"
                                remain / total.toFloat() < 0.15f -> "快完成了，准备漂亮收尾"
                                else -> "专心干眼前这一件事，其他事先放下"
                            },
                            fontFamily = Sans, fontSize = 11.5.sp, color = Color(0xFF7ED9C3)
                        )
                        if (hideClock) {
                            Text("不看时间，只看进度 ${(FocusEngine.progress * 100).toInt()}%", fontFamily = Display, fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Color(0xFFDDF26B))
                        } else {
                            Text(FocusEngine.clock(remain), fontFamily = Display, fontSize = 46.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                        Text("这次要做：${FocusEngine.anchor.ifBlank { FocusEngine.taskTitle }}", fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFFDDF26B), maxLines = 1)
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PressBox(onClick = { if (paused) FocusEngine.resume() else FocusEngine.pause() }, modifier = Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(14.dp)).background(PaperDeep)) {
                        Text(if (paused) "继续专心" else "暂停一下", fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                    }
                    PressBox(onClick = { hideClock = !hideClock }, modifier = Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(14.dp)).background(PaperDeep)) {
                        Text(if (hideClock) "显示倒计时" else "别看倒计时", fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                    }
                }
                PressBox(
                    onClick = { FocusEngine.markSelfReturn(); onBanner("已拉回来！第 ${FocusEngine.selfReturns} 次自己找回状态（不扣分）") },
                    modifier = Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(14.dp)).background(TealSoft)
                ) { Text("走神了，拉回来", fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.TealStrong) }
                Text("已自己拉回来 ${FocusEngine.selfReturns} 次（自察回神不扣分）", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Teal)
                Text("放弃这次（不结算工分）", fontFamily = Sans, fontSize = 11.sp, color = Coral, modifier = Modifier.align(Alignment.CenterHorizontally).clickable { onAbandonRequest() }.padding(6.dp))
            }
        }

        // 小镇晶石台紧凑一行入口
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(16.dp)).clickable { shelfOpen = true }.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("🏛 小镇晶石台 · 存活 ${shards.size} 颗晶石（按时长染色 · 每日磨损约 7 天消散）", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
            Text("翻看 ›", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Teal)
        }
    }

    if (shelfOpen) {
        CrystalShelfDialog(state = state, game = game, onClose = { shelfOpen = false }, onBanner = onBanner)
    }
}

private fun elapsedSecOf(total: Int, remain: Int): Int = (total - remain).coerceAtLeast(0)
private fun elapsedStageIsTuning(elapsed: Int, total: Int): Boolean = AttentionResonance.phaseFor(elapsed, total) == com.zhaoxi.app.focus.ResonancePhase.TUNING

/** 小镇晶石台详情弹窗：晶石来历、杂念转待办、今日实景一键进入。 */
@Composable
fun CrystalShelfDialog(
    state: ZhaoxiState,
    game: TownGameState,
    onClose: () -> Unit,
    onBanner: (String) -> Unit
) {
    val ctx = LocalContext.current
    val shards = remember(state.data.focus.shards) { com.zhaoxi.app.focus.CrystalWearPolicy.visibleShards(state.data.focus.shards, System.currentTimeMillis()) }
    var selectedId by remember { mutableStateOf<String?>(null) }
    var parked by remember { mutableStateOf(loadParkedNotes(ctx)) }
    val today = LocalDate.now()
    val immEntries = remember(state.data.tasks, today) { ImmersiveSceneSpec.entriesForToday(state.data.tasks, today) }

    fun toTasks(notes: List<String>) {
        val clean = notes.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(20)
        if (clean.isEmpty()) return
        val now = System.currentTimeMillis()
        state.addTasks(clean.mapIndexed { idx, n ->
            TaskItem(id = "shelf_note_${now}_$idx", title = AttentionResonance.sanitizeNoteTitle(n), type = TaskType.TASK, date = today.iso(), time = null, source = "town_note")
        })
        onBanner("已把 ${clean.size} 条杂念放进今天的待办")
    }

    AnimatedAppDialog(onDismissRequest = onClose) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(24.dp)).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("🏛 小镇晶石台（共 ${shards.size} 颗）", fontFamily = Sans, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Ink)
            Text("每认真专注完一次凝成一颗晶石，颜色严格按那次时长档位染色；晶石每天磨损，约 7 天后自然消散。", fontFamily = Sans, fontSize = 11.sp, lineHeight = 15.sp, color = InkSoft)

            if (shards.isEmpty()) {
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Paper).padding(16.dp), contentAlignment = Alignment.Center) {
                    Text("晶台还是空的——开始一次专心做事，结束后就会长出第一颗晶石。", fontFamily = Sans, fontSize = 11.5.sp, color = InkSoft)
                }
            } else {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    shards.take(30).forEach { sh ->
                        val on = selectedId == sh.id
                        Column(
                            Modifier.width(86.dp).clip(RoundedCornerShape(14.dp)).background(if (on) TealSoft else Paper)
                                .border(if (on) 1.5.dp else 1.dp, if (on) Teal else Line, RoundedCornerShape(14.dp)).clickable { selectedId = if (on) null else sh.id }.padding(6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            ShardCrystalGlyph(sh, modifier = Modifier.size(width = 66.dp, height = 84.dp))
                            Text("${sh.minutes}分钟", fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Teal)
                            Text(com.zhaoxi.app.focus.CrystalWearPolicy.wearStatusLabel(sh.epochMs, System.currentTimeMillis()), fontFamily = Sans, fontSize = 8.sp, color = InkSoft, maxLines = 1)
                        }
                    }
                }
                val sel = shards.firstOrNull { it.id == selectedId }
                if (sel != null) {
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Paper).padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("为了：${sel.anchor}", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink)
                        if (sel.outcome.isNotBlank()) Text("干成了：${sel.outcome}", fontFamily = Sans, fontSize = 11.5.sp, color = Teal)
                        Text("专注 ${sel.minutes} 分钟 · 档位「${AttentionResonance.crystalTierForMinutes(sel.minutes).nameZh}」同色 · 自己找回状态 ${sel.selfReturns} 次", fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft)
                        Text(com.zhaoxi.app.focus.CrystalWearPolicy.wearStatusLabel(sel.epochMs, System.currentTimeMillis()), fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Teal)
                        if (sel.notes.isNotEmpty()) {
                            Text("顺手记下的杂念：${sel.notes.joinToString("、")}", fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft)
                            Text("把这些杂念转成今日待办", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Teal, modifier = Modifier.clickable { toTasks(sel.notes) }.padding(vertical = 4.dp))
                        }
                    }
                }
            }

            if (parked.isNotEmpty()) {
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(AmberSoft).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                            Text("每一枚晶石都是一段认真做事的证明", fontFamily = Sans, fontSize = 11.sp, color = InkSoft)
                        Text(parked.take(3).joinToString("；"), fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft, maxLines = 2)
                    }
                    PressBox(onClick = { toTasks(parked); parked = emptyList(); saveParkedNotes(ctx, emptyList()) }, modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(CardWhite).padding(horizontal = 10.dp, vertical = 8.dp)) {
                        Text("转待办", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Teal)
                    }
                }
            }

            PressBox(onClick = onClose, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(InkSolid).padding(vertical = 11.dp)) {
                Text("回到小镇", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Lime)
            }
        }
    }
}
