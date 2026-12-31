package com.zhaoxi.app.ui.screens

import android.graphics.Paint
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhaoxi.app.data.astro.AstroCatalog
import com.zhaoxi.app.rocket.RocketFlightLogic
import com.zhaoxi.app.rocket.StarshipLogStore
import com.zhaoxi.app.state.ZhaoxiState
import com.zhaoxi.app.ui.components.Text
import com.zhaoxi.app.ui.theme.CardWhite
import com.zhaoxi.app.ui.theme.CoralSoft
import com.zhaoxi.app.ui.theme.CoralStrong
import com.zhaoxi.app.ui.theme.Display
import com.zhaoxi.app.ui.theme.Ink
import com.zhaoxi.app.ui.theme.InkFaint
import com.zhaoxi.app.ui.theme.InkSoft
import com.zhaoxi.app.ui.theme.InkSolid
import com.zhaoxi.app.ui.theme.Lime
import com.zhaoxi.app.ui.theme.LimeSoft
import com.zhaoxi.app.ui.theme.Line
import com.zhaoxi.app.ui.theme.Paper
import com.zhaoxi.app.ui.theme.PaperDeep
import com.zhaoxi.app.ui.theme.Sans
import com.zhaoxi.app.ui.theme.Teal
import com.zhaoxi.app.ui.theme.TealSoft
import com.zhaoxi.app.ui.theme.TealStrong
import java.time.LocalDate
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

// ================================================================ 1. 星图与任务参数页

@Composable
internal fun StageMapView(
    state: ZhaoxiState, mapMode: Int, onMapMode: (Int) -> Unit,
    selectedDest: AstroCatalog.Destination, onSelectDest: (String) -> Unit,
    site: AstroCatalog.LaunchSite, onSelectSite: (String) -> Unit,
    rocketModel: AstroCatalog.RocketModel, onSelectRocketModel: (String) -> Unit,
    durationMin: Int, onDurationChange: (Int) -> Unit,
    unlocked: Boolean,
    logsOpen: Boolean, onToggleLogs: () -> Unit, logVersion: Int,
    onNext: () -> Unit
) {
    val ctx = LocalContext.current
    var destListOpen by remember { mutableStateOf(false) }
    var logsShowAll by remember(logsOpen) { mutableStateOf(false) }
    var durationInput by remember { mutableStateOf(durationMin.toString()) }
    LaunchedEffect(durationMin) { durationInput = durationMin.toString() }

    fun commitDurationInput() {
        val parsed = durationInput.filter { it.isDigit() }.toIntOrNull() ?: durationMin
        val norm = RocketFlightLogic.normalizeCustomDuration(parsed)
        durationInput = norm.toString()
        onDurationChange(norm)
    }

    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(24.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("🚀 星舰航程 · 强制深空专注", fontFamily = Display, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink)
                Text("自选火箭与母港 · 座位俯视图 · 打印船票 · 飞行模式守卫", fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft)
            }
            Text("工分 ${state.data.focus.coins}", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TealStrong)
        }

        // 准入门槛说明横幅（可预览不可用）
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                .background(if (unlocked) TealSoft else PaperDeep)
                .border(1.dp, if (unlocked) Teal else Line, RoundedCornerShape(14.dp)).padding(10.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    if (unlocked) "已解锁星舰航程（累计专注 ≥ 60 分钟且工分 > 50）" else "预览模式 · 星舰需累计专注满 60 分钟且工分 > 50 解锁",
                    fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (unlocked) TealStrong else Ink
                )
                if (!unlocked) {
                    Text(RocketFlightLogic.unlockStatusText(state.data.focus.minutes, state.data.focus.coins), fontFamily = Sans, fontSize = 10.sp, color = InkSoft)
                    Text("预览期间可浏览星图、母港地球、座位俯视图和打印船票动画，但暂不可正式出票点火。", fontFamily = Sans, fontSize = 10.sp, lineHeight = 14.sp, color = InkSoft)
                }
            }
        }

        // 星图切换
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(PaperDeep).padding(3.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            listOf(0 to "🌌 银河系图", 1 to "🪐 今日行星", 2 to "🛰 近地轨道").forEach { (m, label) ->
                val on = mapMode == m
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(11.dp)).background(if (on) InkSolid else Color.Transparent).clickable { onMapMode(m) }.padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) { Text(label, fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (on) Lime else InkSoft, maxLines = 1) }
            }
        }
        StarshipSkyMap(
            mapMode = mapMode, selectedDest = selectedDest, onSelectDest = onSelectDest,
            selectedSite = site, modifier = Modifier.fillMaxWidth().height(265.dp)
        )
        Text("提示：近地轨道图上方的地球会随下方母港选择平滑自转定位；点轨道星标也可选目的地。", fontFamily = Sans, fontSize = 10.sp, color = InkFaint)

        // 发射母港（含随动小地球）
        Text("发射母港（切换后地球自动转向对应位置）", fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Ink)
        LaunchSiteGlobePreview(site = site, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            AstroCatalog.launchSites.forEach { s ->
                val on = s.id == site.id
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                        .background(if (on) TealSoft else Paper)
                        .border(if (on) 1.4.dp else 1.dp, if (on) Teal else Line, RoundedCornerShape(12.dp))
                        .clickable { onSelectSite(s.id) }.padding(vertical = 7.dp, horizontal = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(s.nameZh.take(2), fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (on) TealStrong else Ink)
                    Text(String.format(Locale.US, "%.1f°N", s.latDeg), fontFamily = Sans, fontSize = 9.sp, color = InkFaint)
                }
            }
        }

        // 运载火箭型号自选
        Text("运载火箭（自选外观构型，航行中同模型飞行）", fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Ink)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            AstroCatalog.rocketModels.forEach { m ->
                val on = m.id == rocketModel.id
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                        .background(if (on) TealSoft else Paper)
                        .border(if (on) 1.5.dp else 1.dp, if (on) Teal else Line, RoundedCornerShape(14.dp))
                        .clickable { onSelectRocketModel(m.id) }.padding(vertical = 8.dp, horizontal = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    RocketMiniBadge(model = m, modifier = Modifier.size(width = 44.dp, height = 44.dp))
                    Text(m.shortName, fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = if (on) TealStrong else Ink)
                    Text(if (m.boosterCount == 0) "无助推" else "${m.boosterCount}助推", fontFamily = Sans, fontSize = 9.sp, color = InkFaint)
                }
            }
        }
        Text(rocketModel.nameZh + " · " + rocketModel.taglineZh, fontFamily = Sans, fontSize = 10.sp, color = InkSoft)

        // 专注时长：5 的倍数 + 直接填写（最小 15 分钟）
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("计划航行专注时长", fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
            Text("5 的倍数 · 最小 15 分钟", fontFamily = Sans, fontSize = 10.sp, color = InkFaint)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf(15, 25, 45, 60, 90).forEach { m ->
                val on = durationMin == m
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(if (on) InkSolid else PaperDeep)
                        .clickable { onDurationChange(m) }.padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) { Text("${m}分", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (on) Lime else Ink) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.clip(RoundedCornerShape(10.dp)).background(PaperDeep).clickable { onDurationChange(RocketFlightLogic.normalizeCustomDuration(durationMin - 5)) }.padding(horizontal = 13.dp, vertical = 9.dp)) {
                Text("-5", fontSize = 11.sp, color = Ink, fontWeight = FontWeight.Bold)
            }
            OutlinedTextField(
                value = durationInput,
                onValueChange = { s -> durationInput = s.filter { it.isDigit() }.take(3) },
                singleLine = true,
                modifier = Modifier.weight(1f).heightIn(min = 64.dp),
                label = { Text("自定义分钟", fontSize = 10.sp) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                keyboardActions = KeyboardActions(onDone = { commitDurationInput() }),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Teal, unfocusedBorderColor = Line, focusedContainerColor = CardWhite, unfocusedContainerColor = CardWhite)
            )
            Box(
                Modifier.clip(RoundedCornerShape(10.dp)).background(InkSolid).clickable { commitDurationInput() }.padding(horizontal = 13.dp, vertical = 11.dp)
            ) { Text("设定", fontSize = 11.sp, color = Lime, fontWeight = FontWeight.Bold) }
            Box(Modifier.clip(RoundedCornerShape(10.dp)).background(PaperDeep).clickable { onDurationChange(RocketFlightLogic.normalizeCustomDuration(durationMin + 5)) }.padding(horizontal = 12.dp, vertical = 9.dp)) {
                Text("+5", fontSize = 11.sp, color = Ink, fontWeight = FontWeight.Bold)
            }
        }

        // 目的地列表：默认收起只展示当前选中摘要，展开后可收起且选中后自动收起
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Paper).border(1.dp, Line, RoundedCornerShape(16.dp)), verticalArrangement = Arrangement.spacedBy(0.dp)) {
            Row(
                Modifier.fillMaxWidth().clickable { destListOpen = !destListOpen }.padding(horizontal = 11.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(34.dp).clip(CircleShape).background(Color(selectedDest.colorArgb).copy(alpha = 0.22f)), contentAlignment = Alignment.Center) {
                    Text(destEmoji(selectedDest.kind), fontSize = 16.sp)
                }
                Spacer(Modifier.width(9.dp))
                Column(Modifier.weight(1f)) {
                    Text("目的地：" + selectedDest.nameZh, fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("今日距离 " + selectedDest.distanceLabelOn(LocalDate.now()) + " · 当前 ${durationMin} 分钟", fontFamily = Sans, fontSize = 10.sp, color = InkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Box(Modifier.clip(RoundedCornerShape(50)).background(if (destListOpen) TealSoft else TealSoft).padding(horizontal = 10.dp, vertical = 6.dp)) {
                    Text(if (destListOpen) "收起 ∧" else "展开列表 ∨", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = TealStrong)
                }
            }
            AnimatedVisibility(
                visible = destListOpen,
                enter = expandVertically(tween(240)) + fadeIn(tween(200)),
                exit = shrinkVertically(tween(200)) + fadeOut(tween(150))
            ) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp).padding(bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    AstroCatalog.destinations.forEach { d ->
                        val on = d.id == selectedDest.id
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (on) TealSoft else CardWhite)
                                .border(if (on) 1.4.dp else 1.dp, if (on) Teal else Line, RoundedCornerShape(12.dp))
                                .clickable { onSelectDest(d.id); destListOpen = false }.padding(horizontal = 9.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(destEmoji(d.kind), fontSize = 14.sp)
                            Spacer(Modifier.width(7.dp))
                            Column(Modifier.weight(1f)) {
                                Text(d.nameZh, fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("今日距离 " + d.distanceLabelOn(LocalDate.now()), fontFamily = Sans, fontSize = 9.5.sp, color = InkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Text("推荐 ${d.defaultMinutes} 分", fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = TealStrong)
                        }
                    }
                }
            }
        }

        // 选中目的地详细卡（真实参数与来源可溯源）
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Paper).padding(11.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("${selectedDest.nameZh} ｜ ${selectedDest.orbitalHeightOrPeriodZh}", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Ink)
            Text(selectedDest.descriptionZh, fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, color = InkSoft)
            Text("数据来源：${selectedDest.sourceUrl}", fontFamily = Sans, fontSize = 9.sp, color = TealStrong)
            Text("航线说明：距离为真实天文参数；航行过程按专注时长做时间尺度映射（不宣称几十分钟实飞数光年）。", fontFamily = Sans, fontSize = 9.5.sp, lineHeight = 13.sp, color = InkFaint)
        }

        Box(
            Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(14.dp)).background(InkSolid).clickable(onClick = onNext),
            contentAlignment = Alignment.Center
        ) {
            Text(if (unlocked) "选定目的地 · 去挑选舱位 →" else "预览模式 · 观看穿云动画并预览座位图 →", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Lime)
        }

        // 星舰航空日志：展开默认仅最新 5 条，其余点击再展开
        Row(Modifier.fillMaxWidth().clickable(onClick = onToggleLogs).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("📔 星舰航空日志", fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
            Text(if (logsOpen) "收起 ∧" else "展开 ∨", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TealStrong)
        }
        if (logsOpen) {
            val logs = remember(logVersion) { StarshipLogStore.load(ctx) }
            if (logs.isEmpty()) {
                Text("还没有航空日志，完成一次星舰航程就会盖下第一枚抵达印章。", fontFamily = Sans, fontSize = 11.sp, color = InkSoft)
            } else {
                val shown = if (logsShowAll) logs else logs.take(5)
                shown.forEach { l ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("${l.destName} · 舱位 ${l.seatCode} · ${l.minutes} 分钟", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Ink)
                            Text("${l.dateIso} · ${l.ticketNo}", fontFamily = Sans, fontSize = 9.5.sp, color = InkFaint)
                        }
                        Text(if (l.result == "COMPLETED") "已抵达" else "已伞降", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = if (l.result == "COMPLETED") TealStrong else  com.zhaoxi.app.ui.theme.CoralStrong)
                    }
                }
                if (logs.size > 5) {
                    Row(
                        Modifier.fillMaxWidth().clickable { logsShowAll = !logsShowAll }.padding(vertical = 7.dp),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Text(
                            if (logsShowAll) "收起较早记录（仅留最新 5 条）∧" else "默认展示最新 5 条 · 再展开更早的 ${logs.size - 5} 条 ∨",
                            fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = TealStrong
                        )
                    }
                }
            }
        }
    }
}

private fun destEmoji(kind: AstroCatalog.DestKind): String = when (kind) {
    AstroCatalog.DestKind.SPACE_STATION -> "🛰"
    AstroCatalog.DestKind.MOON -> "🌙"
    AstroCatalog.DestKind.PLANET -> "🪐"
    AstroCatalog.DestKind.STAR_SYSTEM -> "✨"
    AstroCatalog.DestKind.GALACTIC_CORE -> "🌌"
}

@Composable
internal fun RocketMiniBadge(model: AstroCatalog.RocketModel, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width; val h = size.height
        val cx = w * 0.5f
        val bodyCol = Color(model.bodyColorArgb)
        val accent = Color(model.accentColorArgb)
        val bodyH = h * 0.62f * model.lengthRatio.coerceAtMost(1.05f)
        val bodyW = w * 0.28f
        val topY = h * 0.14f
        val botY = topY + bodyH
        // 助推器
        val bOff = when (model.boosterCount) {
            0 -> emptyList()
            2 -> listOf(-1f, 1f)
            else -> listOf(-1.7f, -0.8f, 0.8f, 1.7f)
        }
        for (s in bOff) {
            val bx = cx + s * bodyW * 0.8f
            drawRoundRect(bodyCol.darkenMini(), topLeft = Offset(bx - bodyW * 0.22f, topY + bodyH * 0.25f), size = Size(bodyW * 0.44f, bodyH * 0.72f), cornerRadius = CornerRadius(3f))
            drawRect(accent, topLeft = Offset(bx - bodyW * 0.22f, topY + bodyH * 0.5f), size = Size(bodyW * 0.44f, bodyH * 0.06f))
        }
        drawRoundRect(bodyCol, topLeft = Offset(cx - bodyW / 2, topY + bodyW * 0.5f), size = Size(bodyW, bodyH - bodyW * 0.5f), cornerRadius = CornerRadius(4f))
        drawPath(Path().apply {
            moveTo(cx, topY - bodyW * 0.35f)
            lineTo(cx + bodyW * 0.5f, topY + bodyW * 0.5f)
            lineTo(cx - bodyW * 0.5f, topY + bodyW * 0.5f)
            close()
        }, bodyCol)
        drawRect(accent, topLeft = Offset(cx - bodyW / 2, topY + bodyH * 0.48f), size = Size(bodyW, bodyH * 0.09f))
        drawPlumeMini(cx, botY, bodyW * 0.34f, h * 0.18f, Color(model.plumeColorArgb))
    }
}

private fun Color.darkenMini(): Color = Color(red * 0.78f, green * 0.78f, blue * 0.78f, alpha)

private fun DrawScope.drawPlumeMini(x: Float, y: Float, halfW: Float, len: Float, col: Color) {
    drawPath(Path().apply {
        moveTo(x - halfW, y); lineTo(x, y + len); lineTo(x + halfW, y); close()
    }, col.copy(alpha = 0.85f))
}

// ================================================================ 2. 穿云放大到目的地过渡动画

@Composable
internal fun CloudDiveTransitionView(dest: AstroCatalog.Destination, rocketModel: AstroCatalog.RocketModel, onDone: () -> Unit) {
    val prog = remember { Animatable(0f) }
    var fired by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        prog.snapTo(0f)
        prog.animateTo(1f, tween(1750, easing = LinearEasing))
        if (!fired) { fired = true; onDone() }
    }
    val density = LocalDensity.current.density
    val cloudBaseColor = when (dest.id) {
        "venus_orbit" -> Color(0xFFF5E6B8)
        "mars_utyopia" -> Color(0xFFFFB591)
        "moon_mare" -> Color(0xFFE2E8F0)
        else -> Color(0xFFFFFFFF)
    }

    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Color(0xFF070D1F)), contentAlignment = Alignment.TopCenter) {
        Canvas(Modifier.fillMaxWidth().height(420.dp)) {
            val p = prog.value
            val w = size.width; val h = size.height
            val cx = w * 0.5f; val cy = h * 0.46f

            // 背景太空 → 大气层 → 地表天色
            val spaceK = 1f - smoothstepLocal(0.15f, 0.45f, p)
            drawRect(Brush.verticalGradient(listOf(Color(0xFF0B1733), Color(0xFF2563EB).copy(alpha = 1f - spaceK * 0.7f), Color(0xFF7DD3FC).copy(alpha = 1f - spaceK * 0.4f)), 0f, h))

            // 远景目的地星球（前段放大冲向目标）
            if (p < 0.52f) {
                val zoom = p / 0.52f
                val r = w * (0.11f + zoom * zoom * 0.95f)
                val alpha = (1f - smoothstepLocal(0.34f, 0.50f, p))
                drawCircle(Color(dest.colorArgb).copy(alpha = alpha), r, Offset(cx, cy + zoom * h * 0.15f))
                drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.25f * alpha), Color.Transparent), Offset(cx - r * 0.3f, cy - r * 0.2f), r), r, Offset(cx, cy + zoom * h * 0.15f))
            }

            // 推进速度线（俯冲加速段）
            if (p < 0.55f) {
                val sa = sin((p / 0.55f) * PI.toFloat())
                for (k in 0 until 26) {
                    val a = k * (2 * PI.toFloat() / 26f) + p * 3f
                    val dist = ((p * 1800f + k * 97f) % 520f)
                    val r0 = 40f + dist * 0.8f
                    val x0 = (cx + cos(a) * r0).toFloat()
                    val y0 = (cy + sin(a) * r0 * 0.75f).toFloat()
                    val x1 = (cx + cos(a) * (r0 + 35f + sa * 60f)).toFloat()
                    val y1 = (cy + sin(a) * (r0 + 35f + sa * 60f) * 0.75f).toFloat()
                    drawLine(Color.White.copy(alpha = 0.35f * sa), Offset(x0, y0), Offset(x1, y1), strokeWidth = 2f)
                }
            }

            // 抵达地表/泊位景观（穿云后露出）
            if (p > 0.56f) {
                val landA = smoothstepLocal(0.56f, 0.76f, p)
                val groundY = h * 0.74f
                when (dest.kind) {
                    AstroCatalog.DestKind.SPACE_STATION -> {
                        drawCircle(Brush.radialGradient(listOf(Color(0xFF60A5FA), Color(0xFF1E3A8A)), Offset(cx, h * 1.45f), w * 0.8f), w * 0.8f, Offset(cx, h * 1.45f))
                        // 空间站对接环泊位
                        drawCircle(Color(0xFFE2E8F0), w * 0.17f * (0.8f + landA * 0.2f), Offset(cx, h * 0.50f), style = Stroke(width = 12f * density * 0.5f))
                        drawCircle(Color(0xFF38BDF8), w * 0.11f * landA, Offset(cx, h * 0.50f), style = Stroke(width = 3f))
                    }
                    else -> {
                        val surfaceCol = Color(dest.colorArgb)
                        drawPath(Path().apply {
                            moveTo(0f, groundY)
                            quadraticBezierTo(cx, groundY - 26f * landA, w, groundY)
                            lineTo(w, h); lineTo(0f, h); close()
                        }, Brush.verticalGradient(listOf(surfaceCol, surfaceCol.darkenLocal(0.45f)), groundY, h))
                        // 着陆坪圆环 H 标识
                        val padY = groundY + 22.dp.toPx()
                        drawOval(Color(0xCC1E293B), topLeft = Offset(cx - w * 0.22f, padY - 18f), size = Size(w * 0.44f, 36f))
                        drawOval(Color(0xFFFFD54F), topLeft = Offset(cx - w * 0.20f, padY - 15f), size = Size(w * 0.40f, 30f), style = Stroke(width = 2.5f))
                        drawRect(Color(0xFFFFD54F), topLeft = Offset(cx - 10f, padY - 8f), size = Size(4f, 16f))
                        drawRect(Color(0xFFFFD54F), topLeft = Offset(cx + 6f, padY - 8f), size = Size(4f, 16f))
                        drawRect(Color(0xFFFFD54F), topLeft = Offset(cx - 10f, padY - 1f), size = Size(20f, 3f))
                    }
                }
            }

            // 多层穿云云团（0.26–0.86 向四周扩散掠过镜头，形成穿云速度感）
            val layers = listOf(
                Triple(0.26f, 0.60f, 1.0f),
                Triple(0.34f, 0.72f, 1.25f),
                Triple(0.44f, 0.86f, 1.55f)
            )
            for ((startP, endP, spreadScale) in layers) {
                if (p < startP || p > endP) continue
                val u = (p - startP) / (endP - startP)
                val cloudA = sin(u * PI.toFloat())
                for (k in 0 until 12) {
                    val ang = k * (2 * PI.toFloat() / 12f) + startP * 9f
                    val rad = (w * (0.12f + u * 0.95f * spreadScale)).toFloat()
                    val x = (cx + cos(ang) * rad * 1.25f).toFloat()
                    val y = (cy + sin(ang) * rad * 0.95f).toFloat()
                    val rCloud = (w * (0.20f + u * 0.16f)).toFloat()
                    drawCircle(cloudBaseColor.copy(alpha = 0.88f * cloudA), rCloud, Offset(x, y))
                    drawCircle(cloudBaseColor.copy(alpha = 0.72f * cloudA), rCloud * 0.75f, Offset(x + rCloud * 0.5f, y - rCloud * 0.25f))
                }
                // 正前方薄云幕
                drawRect(cloudBaseColor.copy(alpha = (sin(u * PI.toFloat()) * 0.78f)))
            }

            // 顶部标题与底部说明
            drawRect(Color(0xAA0B1324), topLeft = Offset(14.dp.toPx(), 12.dp.toPx()), size = Size(w - 28.dp.toPx(), 46.dp.toPx()))
            val title = when {
                p < 0.30f -> "航线锁定 ${dest.nameZh} · 镜头向目标星体推进"
                p < 0.62f -> "正在穿越大气云层 · 贴近目的地空域"
                else -> "已抵达 ${dest.nameZh} 泊位视野 · 准备登舱选座"
            }
            drawMiniLabel(title, w / 2, 41.dp.toPx(), 11.5f, density, 0xFFFFFFFF.toInt())
        }
        // 小火箭图标在顶部飞越
        RocketMiniBadge(
            model = rocketModel,
            modifier = Modifier.padding(top = 74.dp).size(64.dp)
        )
    }
}


private fun smoothstepLocal(a: Float, b: Float, x: Float): Float {
    val u = ((x - a) / (b - a)).coerceIn(0f, 1f)
    return u * u * (3f - 2f * u)
}

private fun Color.darkenLocal(f: Float): Color = Color(red * (1 - f), green * (1 - f), blue * (1 - f), alpha)

private fun DrawScope.drawMiniLabel(s: String, x: Float, y: Float, sp: Float, density: Float, col: Int) {
    val p = Paint().apply {
        isAntiAlias = true; textSize = sp * density; color = col; textAlign = Paint.Align.CENTER
        typeface = android.graphics.Typeface.DEFAULT_BOLD
    }
    drawContext.canvas.nativeCanvas.drawText(s, x, y, p)
}

// ================================================================ 3. 座位俯视图（非列表，具体舱位平面选座）

@Composable
internal fun StageCabinView(
    selectedSeat: AstroCatalog.CabinSeat, onSelectSeat: (String) -> Unit,
    customDeposit: Int?, onDepositCustom: (Int?) -> Unit,
    userCoins: Int, unlocked: Boolean,
    onBack: () -> Unit, onNext: () -> Unit
) {
    var depositInput by remember(customDeposit) { mutableStateOf(customDeposit?.toString() ?: "") }
    val effectiveDeposit = customDeposit ?: selectedSeat.priceCoins
    val quote = RocketFlightLogic.quoteSeatTicket(selectedSeat, userCoins, customDeposit, allowScholarship = false)

    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(24.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("💺 星舰座位俯视图（点选具体座位）", fontFamily = Display, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Ink)
        Text("琥珀金为商务舱独立宽座（前舱 3 排），青蓝为经济舱（后舱 3 排）；座位在图上直接点击。", fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, color = InkSoft)

        SeatTopViewCanvas(
            seats = AstroCatalog.cabinSeats,
            selectedSeat = selectedSeat,
            onSelectSeat = onSelectSeat,
            modifier = Modifier.fillMaxWidth().height(455.dp)
        )

        // 选中座位信息卡
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                .background(if (selectedSeat.seatClass == AstroCatalog.SeatClass.BUSINESS) Paper else TealSoft)
                .border(1.dp, if (selectedSeat.seatClass == AstroCatalog.SeatClass.BUSINESS) Color(0xFFD99A2B) else Teal, RoundedCornerShape(16.dp))
                .padding(11.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.clip(RoundedCornerShape(8.dp)).background(if (selectedSeat.seatClass == AstroCatalog.SeatClass.BUSINESS) Color(0xFFB7791F) else Teal).padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(selectedSeat.seatClass.labelZh, fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
                Spacer(Modifier.width(7.dp))
                Text("${selectedSeat.code} · ${selectedSeat.nameZh}", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(selectedSeat.descZh, fontFamily = Sans, fontSize = 11.sp, lineHeight = 15.sp, color = InkSoft)
            Text("窗户/仪表视角：${viewKindLabel(selectedSeat.viewKind)} ｜ 本座标价押金 ${selectedSeat.priceCoins} 工分", fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft)
        }

        // 押金自定义设置（默认按座位标价，可一键恢复标价或自定义任意整数）
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(PaperDeep).padding(10.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("船票押金设置", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
                Text("当前 ${effectiveDeposit} 工分" + if (customDeposit != null) "（自定义）" else "（座位标价）", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TealStrong)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.clip(RoundedCornerShape(10.dp)).background(if (customDeposit == null) InkSolid else CardWhite)
                        .clickable { onDepositCustom(null) }.padding(horizontal = 11.dp, vertical = 8.dp)
                ) { Text("按座位标价", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = if (customDeposit == null) Lime else Ink) }
                listOf(100, 150, 200).forEach { v ->
                    val on = customDeposit == v
                    Box(
                        Modifier.clip(RoundedCornerShape(10.dp)).background(if (on) InkSolid else CardWhite)
                            .clickable { onDepositCustom(v); depositInput = v.toString() }.padding(horizontal = 10.dp, vertical = 8.dp)
                    ) { Text("${v}工分", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = if (on) Lime else Ink) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = depositInput,
                    onValueChange = { depositInput = it.filter { c -> c.isDigit() }.take(4) },
                    singleLine = true,
                    placeholder = { Text("自填押金 0–2000", fontSize = 11.sp) },
                    modifier = Modifier.weight(1f).heightIn(min = 56.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    keyboardActions = KeyboardActions(onDone = {
                        val v = depositInput.toIntOrNull()
                        if (v != null) onDepositCustom(v.coerceIn(0, 2000))
                    }),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Teal, unfocusedBorderColor = Line, focusedContainerColor = CardWhite, unfocusedContainerColor = CardWhite)
                )
                Box(
                    Modifier.clip(RoundedCornerShape(10.dp)).background(InkSolid).clickable {
                        val v = depositInput.toIntOrNull()
                        if (v != null) onDepositCustom(v.coerceIn(0, 2000))
                    }.padding(horizontal = 14.dp, vertical = 11.dp)
                ) { Text("应用押金", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Lime) }
            }
            Text(quote.explainZh, fontFamily = Sans, fontSize = 10.sp, lineHeight = 14.sp, color = InkSoft)
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(14.dp)).background(PaperDeep).clickable(onClick = onBack), contentAlignment = Alignment.Center) {
                Text("← 换目的地", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = InkSoft)
            }
            Box(Modifier.weight(2f).height(46.dp).clip(RoundedCornerShape(14.dp)).background(InkSolid).clickable(onClick = onNext), contentAlignment = Alignment.Center) {
                Text(if (unlocked) "确认座位 · 去打印船票 →" else "预览打印船票样式 →", fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Lime)
            }
        }
    }
}

private fun viewKindLabel(vk: AstroCatalog.ViewKind): String = when (vk) {
    AstroCatalog.ViewKind.COMMAND_DECK -> "前舱仪表台全景"
    AstroCatalog.ViewKind.PORT_WINDOW -> "左舷大圆观景窗"
    AstroCatalog.ViewKind.STARBOARD_WINDOW -> "右舷大圆观景窗"
    AstroCatalog.ViewKind.QUIET_POD -> "静音椭圆天窗舱"
    AstroCatalog.ViewKind.ENGINE_AFT -> "尾舱发动机尾焰窗"
}

private data class SeatRect(val seat: AstroCatalog.CabinSeat, val rect: Rect)

@Composable
private fun SeatTopViewCanvas(
    seats: List<AstroCatalog.CabinSeat>, selectedSeat: AstroCatalog.CabinSeat, onSelectSeat: (String) -> Unit, modifier: Modifier = Modifier
) {
    val density = LocalDensity.current.density
    val seatRects = remember { mutableListOf<SeatRect>() }

    Canvas(
        modifier.clip(RoundedCornerShape(20.dp)).background(Color(0xFF0E1930)).pointerInput(seats.size) {
            detectTapGestures { pos ->
                seatRects.firstOrNull { sr -> sr.rect.inflate(6.dp.toPx()).contains(pos) }?.let { onSelectSeat(it.seat.id) }
            }
        }
    ) {
        seatRects.clear()
        val w = size.width; val h = size.height
        val cx = w * 0.5f

        // 机身外轮廓（圆润流线机身，机头朝上）
        val hullPath = Path().apply {
            moveTo(cx, h * 0.025f)
            cubicTo(w * 0.90f, h * 0.08f, w * 0.94f, h * 0.20f, w * 0.94f, h * 0.84f)
            lineTo(w * 0.88f, h * 0.96f)
            lineTo(w * 0.12f, h * 0.96f)
            lineTo(w * 0.06f, h * 0.84f)
            cubicTo(w * 0.06f, h * 0.20f, w * 0.10f, h * 0.08f, cx, h * 0.025f)
            close()
        }
        drawPath(hullPath, Color(0xFF1B2A46))
        drawPath(hullPath, Color(0xFF64748B), style = Stroke(width = 2f * density))

        // 机头驾驶舱门舱线 + 标签
        drawLine(Color(0xFF475569), Offset(w * 0.16f, h * 0.115f), Offset(w * 0.84f, h * 0.115f), strokeWidth = 1.6f)
        drawNativeText("舰头驾驶舱 · 向前 ▲", cx, h * 0.085f, 9.5f, density, 0xFF94A3B8.toInt())

        // 商务舱区背景带与标题
        drawRoundRect(Color(0xFF2B2414), topLeft = Offset(w * 0.13f, h * 0.125f), size = Size(w * 0.74f, h * 0.245f), cornerRadius = CornerRadius(10f))
        drawNativeText("商务舱 BUSINESS · 独立宽座 2-0 布局", cx, h * 0.142f, 8.5f, density, 0xFFFFD54F.toInt())

        // 中间过道虚线
        var ay = h * 0.145f
        while (ay < h * 0.85f) {
            drawLine(Color(0x555B708C), Offset(cx, ay), Offset(cx, ay + 8f), strokeWidth = 1.5f)
            ay += 15f
        }

        // 两侧舷窗（沿机身左右边缘）
        for (i in 0 until 11) {
            val py = h * (0.16f + i * 0.062f)
            drawRoundRect(Color(0xFF38BDF8).copy(alpha = 0.35f), topLeft = Offset(w * 0.072f, py), size = Size(w * 0.018f, h * 0.026f), cornerRadius = CornerRadius(4f))
            drawRoundRect(Color(0xFF38BDF8).copy(alpha = 0.35f), topLeft = Offset(w * 0.91f, py), size = Size(w * 0.018f, h * 0.026f), cornerRadius = CornerRadius(4f))
        }

        // 商务舱 3 排 × 2 座（gridCol 0 左宽座、1 右宽座）
        val bizW = w * 0.165f
        val bizH = h * 0.054f
        val bizRowsY = listOf(h * 0.178f, h * 0.242f, h * 0.306f)
        for (s in seats.filter { it.seatClass == AstroCatalog.SeatClass.BUSINESS }) {
            val leftX = if (s.gridCol == 0) cx - bizW - w * 0.08f else cx + w * 0.08f
            val topY = bizRowsY[s.gridRow.coerceIn(0, 2)]
            val r = drawSeatShape(s, leftX, topY, bizW, bizH, isBusiness = true, selected = s.id == selectedSeat.id, density = density)
            seatRects.add(SeatRect(s, r))
        }

        // 厨房/盥洗室功能舱段隔板
        drawRoundRect(Color(0xFF334155), topLeft = Offset(w * 0.15f, h * 0.372f), size = Size(w * 0.16f, h * 0.028f), cornerRadius = CornerRadius(4f))
        drawRoundRect(Color(0xFF334155), topLeft = Offset(w * 0.69f, h * 0.372f), size = Size(w * 0.16f, h * 0.028f), cornerRadius = CornerRadius(4f))
        drawNativeText("配餐间 / 气闸通道", cx, h * 0.392f, 8f, density, 0xFFCBD5E1.toInt())

        // 经济舱区背景与列号 A C D F
        drawRoundRect(Color(0xFF0F2C38), topLeft = Offset(w * 0.12f, h * 0.41f), size = Size(w * 0.76f, h * 0.395f), cornerRadius = CornerRadius(12f))
        drawNativeText("经济舱 ECONOMY · A C 过道 D F", cx, h * 0.428f, 8.5f, density, 0xFF7DD3FC.toInt())

        val colXs = listOf(w * 0.20f, w * 0.33f, w * 0.55f, w * 0.68f)
        val ecoW = w * 0.12f
        val ecoH = h * 0.062f
        val colLabels = listOf("A", "C", "D", "F")
        colXs.forEachIndexed { idx, x -> drawNativeText(colLabels[idx], x + ecoW / 2, h * 0.45f, 8.5f, density, 0xFF93C5FD.toInt()) }

        val ecoRowYs = listOf(h * 0.465f, h * 0.565f, h * 0.665f)
        for (s in seats.filter { it.seatClass == AstroCatalog.SeatClass.ECONOMY }) {
            val leftX = colXs[s.gridCol.coerceIn(0, 3)]
            val topY = ecoRowYs[s.gridRow.coerceIn(0, 2)]
            val r = drawSeatShape(s, leftX, topY, ecoW, ecoH, isBusiness = false, selected = s.id == selectedSeat.id, density = density)
            seatRects.add(SeatRect(s, r))
            // 座位下方标价小字
            drawNativeText("${s.priceCoins}", leftX + ecoW / 2, topY + ecoH + 10.5f * density * 0.72f, 7.5f, density, if (s.id == selectedSeat.id) 0xFF5EEAD4.toInt() else 0xFF94A3B8.toInt())
        }

        // 尾舱发动机组示意
        for (i in -1..1) {
            val ex = cx + i * w * 0.14f
            drawPath(Path().apply {
                moveTo(ex - w * 0.03f, h * 0.895f); lineTo(ex + w * 0.03f, h * 0.895f); lineTo(ex + w * 0.045f, h * 0.955f); lineTo(ex - w * 0.045f, h * 0.955f); close()
            }, Color(0xFF475569))
        }
    }
}

private fun DrawScope.drawSeatShape(
    s: AstroCatalog.CabinSeat, left: Float, top: Float, w: Float, h: Float,
    isBusiness: Boolean, selected: Boolean, density: Float
): Rect {
    val r = Rect(left, top, left + w, top + h)
    val bg = when {
        selected && isBusiness -> Color(0xFFFFD54F)
        selected -> Color(0xFF4ADBC8)
        isBusiness -> Color(0xFFD99A2B)
        else -> Color(0xFF1F6E7C)
    }
    // 坐垫底影与扶手
    drawRoundRect(Color(0x66000000), topLeft = Offset(left + 2f, top + 4f), size = Size(w, h), cornerRadius = CornerRadius(8f))
    // 扶手
    drawRoundRect(if (isBusiness) Color(0xFFB7791F) else Color(0xFF155A66), topLeft = Offset(left - w * 0.11f, top + h * 0.28f), size = Size(w * 0.10f, h * 0.62f), cornerRadius = CornerRadius(3f))
    drawRoundRect(if (isBusiness) Color(0xFFB7791F) else Color(0xFF155A66), topLeft = Offset(left + w * 1.01f, top + h * 0.28f), size = Size(w * 0.10f, h * 0.62f), cornerRadius = CornerRadius(3f))
    // 主椅身
    drawRoundRect(bg, topLeft = Offset(left, top), size = Size(w, h), cornerRadius = CornerRadius(if (isBusiness) 9f else 7f))
    // 靠背内衬线（上部 45% 为靠背）
    drawRoundRect(bg.darkenSeat(0.16f), topLeft = Offset(left + w * 0.12f, top + h * 0.08f), size = Size(w * 0.76f, h * 0.42f), cornerRadius = CornerRadius(5f))
    if (selected) {
        drawRoundRect(Color(0xFFFFFFFF), topLeft = Offset(left - 2.5f, top - 2.5f), size = Size(w + 5f, h + 5f), cornerRadius = CornerRadius(10f), style = Stroke(width = 2.2f * density * 0.6f))
    }
    // 座位号
    val txtCol = if (selected || isBusiness) 0xFF1A1205.toInt() else 0xFFFFFFFF.toInt()
    drawNativeText(s.code, left + w / 2, top + h * 0.76f, if (isBusiness) 9f else 8.2f, density, txtCol, bold = true)
    return r
}

private fun Color.darkenSeat(f: Float): Color = Color(red * (1 - f), green * (1 - f), blue * (1 - f), alpha)

private fun DrawScope.drawNativeText(s: String, x: Float, y: Float, sp: Float, density: Float, col: Int, bold: Boolean = false) {
    val p = Paint().apply {
        isAntiAlias = true; textSize = sp * density; color = col; textAlign = Paint.Align.CENTER
        if (bold) typeface = android.graphics.Typeface.DEFAULT_BOLD
    }
    drawContext.canvas.nativeCanvas.drawText(s, x, y, p)
}

// ================================================================ 4. 打印机船票（从出票口向下滑动打印）

@Composable
internal fun StageTicketView(
    dest: AstroCatalog.Destination, seat: AstroCatalog.CabinSeat, site: AstroCatalog.LaunchSite, date: LocalDate, durationMin: Int,
    ticketNo: String, alias: String, onAliasChange: (String) -> Unit, userCoins: Int,
    quote: RocketFlightLogic.TicketQuote,
    allowScholarship: Boolean, onAllowScholarshipChange: (Boolean) -> Unit,
    unlocked: Boolean, onBack: () -> Unit, onIssue: () -> Unit, onHint: (String) -> Unit = {}, inlineHint: String = ""
) {
    val ticketH = 286.dp
    val printAnim = remember(ticketNo) { Animatable(0f) }
    var printDone by remember(ticketNo) { mutableStateOf(false) }
    var ledTick by remember { mutableStateOf(false) }

    LaunchedEffect(ticketNo) {
        printAnim.snapTo(0f)
        printDone = false
        // 模拟热敏打印机分段走纸的细腻推进感（整体线性，叠加极轻微机械脉动）
        val startMs = System.currentTimeMillis()
        while (true) {
            val elapsed = System.currentTimeMillis() - startMs
            val raw = (elapsed / 2150f).coerceIn(0f, 1f)
            val microStep = (sin(raw * 90f) * 0.0035f).coerceIn(-0.0035f, 0.0035f)
            printAnim.snapTo((raw + microStep).coerceIn(0f, 1f))
            ledTick = (elapsed / 180L) % 2L == 0L
            if (raw >= 1f) break
            kotlinx.coroutines.delay(32L)
        }
        printAnim.snapTo(1f)
        printDone = true
    }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(11.dp)) {
        // 打印机机壳出纸口
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)).background(Brush.verticalGradient(listOf(Color(0xFF334155), Color(0xFF0F172A)))).padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(if (printDone) Color(0xFF34D399) else if (ledTick) Color(0xFF22D3EE) else Color(0xFF164E63)))
                    Spacer(Modifier.width(8.dp))
                    Text(if (printDone) "打印完成 · 票纸已就绪" else "票务终端出票中 · 正在向下滑动打印…", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFFE2E8F0), modifier = Modifier.weight(1f))
                    Text(seat.seatClass.labelZh, fontFamily = Sans, fontSize = 10.sp, color = Color(0xFFFFD54F), fontWeight = FontWeight.Bold)
                }
                Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)).background(Color(0xFF020617)))
            }
        }

        // 票纸视窗：高度从 0 逐渐增大，票纸本体固定在顶部不动 → 从上方出纸口向下逐渐滑出
        val revealedH = if (printDone) ticketH else (ticketH * printAnim.value).coerceAtLeast(1.dp)
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(0.dp)) {
            Box(Modifier.fillMaxWidth().height(revealedH).clip(RoundedCornerShape(bottomStart = 16.dp, bottomEnd = 16.dp))) {
                Box(Modifier.fillMaxWidth().height(ticketH)) {
                    TicketPaper(
                        dest = dest, seat = seat, site = site, date = date, durationMin = durationMin, ticketNo = ticketNo,
                        alias = alias, depositText = if (quote.scholarship) "0（助学金票）" else "${quote.depositCoins} 工分",
                        previewWatermark = !unlocked
                    )
                }
            }
            if (!printDone) {
                // 打印头激光线随纸前沿向下移动
                Box(
                    Modifier.fillMaxWidth().height(3.dp).background(Brush.horizontalGradient(listOf(Color(0x004DD0E1), Color(0xFF4DD0E1), Color(0x004DD0E1))))
                )
            }
        }

        OutlinedTextField(
            value = alias, onValueChange = onAliasChange, singleLine = true, modifier = Modifier.fillMaxWidth(),
            label = { Text("乘客代号（最多 8 字，仅本机显示）", fontSize = 11.sp) },
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Teal, unfocusedBorderColor = Line, focusedContainerColor = CardWhite, unfocusedContainerColor = CardWhite)
        )

        // 票价说明与校验状态
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (quote.insufficient) CoralSoft else TealSoft).padding(11.dp)
        ) {
            Text(quote.explainZh, fontFamily = Sans, fontSize = 11.sp, lineHeight = 16.sp, color = Ink)
        }

        // 工分不足时提供显式可勾选的 0 押金助学金开关（默认不勾，不偷偷免押）
        if (!quote.scholarship && (quote.insufficient || allowScholarship)) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Paper).clickable { onAllowScholarshipChange(!allowScholarship) }.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 圆形单选符号（非打钩列表样式）
                Box(
                    Modifier.size(18.dp).clip(CircleShape).border(1.8.dp, if (allowScholarship) Teal else InkFaint, CircleShape),
                    contentAlignment = Alignment.Center
                ) { if (allowScholarship) Box(Modifier.size(10.dp).clip(CircleShape).background(Teal)) }
                Spacer(Modifier.width(8.dp))
                Text("工分不足时使用 0 押金助学金票（完成仍发放专注奖励）", fontFamily = Sans, fontSize = 10.5.sp, color = Ink)
            }
        }

        if (!unlocked) {
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(PaperDeep).padding(10.dp)) {
                Text("当前为预览模式：打印船票动画与样式可直接观看；需累计专注满 60 分钟且工分 > 50 后，才能正式扣押金出票并点火。", fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, color = InkSoft)
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(14.dp)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(14.dp)).clickable(onClick = onBack), contentAlignment = Alignment.Center) {
                Text("← 重选座位", fontFamily = Sans, fontSize = 12.sp, color = Ink)
            }
            val canIssue = unlocked && !quote.insufficient && printDone
            Box(
                Modifier.weight(2.2f).height(46.dp).clip(RoundedCornerShape(14.dp)).background(if (canIssue) InkSolid else PaperDeep)
                    .clickable {
                        // 即使视觉禁用态也消费本次点击，绝不穿透到底层页面；同时明确提示原因
                        if (canIssue) onIssue()
                        else onHint(
                            when {
                                !unlocked -> "星舰尚未解锁：需累计专注 ≥ 60 分钟且工分 > 50（当前为预览）"
                                !printDone -> "船票正在打印中，请等走纸完成再领取"
                                quote.insufficient -> "押金工分不足：可调低自定义押金、换低价座位或勾选助学金票"
                                else -> "请稍候再试"
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                val label = when {
                    !unlocked -> "未解锁星舰 · 暂不可正式出票"
                    !printDone -> "正在打印船票…"
                    quote.insufficient -> "工分不足 · 请调押金或勾选助学金"
                    quote.scholarship -> "领取 0 押金助学金票 · 进入安检 →"
                    else -> "领取船票（押金 ${quote.depositCoins}）· 进入安检 →"
                }
                Text(label, fontFamily = Sans, fontSize = if (label.length > 15) 11.sp else 12.5.sp, fontWeight = FontWeight.Bold, color = if (canIssue) Lime else InkFaint, maxLines = 2)
            }
        }
        if (inlineHint.isNotBlank()) {
            Text(inlineHint, fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, fontWeight = FontWeight.SemiBold, color = CoralStrong)
        }
    }
}

@Composable
private fun TicketPaper(
    dest: AstroCatalog.Destination, seat: AstroCatalog.CabinSeat, site: AstroCatalog.LaunchSite, date: LocalDate,
    durationMin: Int, ticketNo: String, alias: String, depositText: String, previewWatermark: Boolean
) {
    Box(
        Modifier.fillMaxWidth().height(286.dp).background(Brush.linearGradient(listOf(Color(0xFF131C38), Color(0xFF21376B)))).padding(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("星舰航程票 · STARSHIP PASSAGE", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Lime)
                if (previewWatermark) {
                    Spacer(Modifier.width(6.dp))
                    Box(Modifier.clip(RoundedCornerShape(6.dp)).background(Color(0x33FFD54F)).padding(horizontal = 6.dp, vertical = 2.dp)) {
                        Text("预览样票", fontFamily = Sans, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFFE082))
                    }
                }
                Spacer(Modifier.weight(1f))
                Text("票号 " + ticketNo, fontFamily = Sans, fontSize = 9.sp, color = Color(0xFFB0BEC5))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(dest.nameZh, fontFamily = Display, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(6.dp))
                Box(Modifier.clip(RoundedCornerShape(6.dp)).background(if (seat.seatClass == AstroCatalog.SeatClass.BUSINESS) Color(0xFFD99A2B) else Teal).padding(horizontal = 7.dp, vertical = 3.dp)) {
                    Text(seat.seatClass.labelZh, fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0B1324))
                }
            }
            Text("${site.nameZh}（${String.format(Locale.US, "%.2f°N, %.2f°E", site.latDeg, site.lonDeg)}）出发", fontFamily = Sans, fontSize = 10.5.sp, color = Color(0xFF90CAF9))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TicketCell("乘客代号", alias, Modifier.weight(1f))
                TicketCell("座位号", seat.code, Modifier.weight(1.2f))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TicketCell("航行专注时长", "${durationMin} 分钟（强制）", Modifier.weight(1f))
                TicketCell("船票押金", depositText, Modifier.weight(1.1f))
            }
            Text("真实参考距离 " + dest.distanceLabelOn(date), fontFamily = Sans, fontSize = 10.sp, color = Color(0xFFB2DFDB))
            Row(Modifier.fillMaxWidth().height(24.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                val seed = ticketNo.hashCode()
                repeat(48) { i ->
                    val w = if (((seed shr (i % 24)) and 1) == 1) 3.dp else 1.5.dp
                    Box(Modifier.width(w).height(if (i % 5 == 0) 21.dp else 15.dp).background(Color(0xCCFFFFFF)))
                }
            }
            Text("抵达全额退还押金 · 违规伞降不退 · 押金可自定义设置", fontFamily = Sans, fontSize = 9.sp, color = Color(0xFFB0BEC5))
        }
    }
}

@Composable
private fun TicketCell(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(label, fontFamily = Sans, fontSize = 9.5.sp, color = Color(0xFF90A4AE))
        Text(value, fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
