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
import androidx.compose.foundation.Image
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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.graphicsLayer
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
import com.zhaoxi.app.rocket.StarshipTextureCatalog
import com.zhaoxi.app.state.ZhaoxiState
import com.zhaoxi.app.ui.components.Text
import com.zhaoxi.app.ui.theme.CardWhite
import com.zhaoxi.app.ui.theme.TealBtn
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

// ================================================================ 1. 星图与任务参数页（Rank 火箭 + 免费试用 + 邀请码）

@Composable
internal fun StageMapView(
    state: ZhaoxiState, mapMode: Int, onMapMode: (Int) -> Unit,
    selectedDest: AstroCatalog.Destination, onSelectDest: (String) -> Unit,
    site: AstroCatalog.LaunchSite, onSelectSite: (String) -> Unit,
    rocketModel: AstroCatalog.RocketModel, onSelectRocketModel: (String) -> Unit,
    booster: AstroCatalog.BoosterOption, onSelectBooster: (String) -> Unit,
    durationMin: Int, onDurationChange: (Int) -> Unit,
    unlocked: Boolean, inviteCredits: Int, onInviteChanged: () -> Unit,
    onHint: (String) -> Unit,
    logsOpen: Boolean, onToggleLogs: () -> Unit, logVersion: Int,
    freeTrial: Boolean = false, onExitFreeTrial: () -> Unit = {}, onStartFreeTrial: () -> Unit = {},
    onNext: () -> Unit
) {
    val ctx = LocalContext.current
    val todayDate = LocalDate.now()
    var destListOpen by remember { mutableStateOf(false) }
    var logsShowAll by remember(logsOpen) { mutableStateOf(false) }
    var durationInput by remember { mutableStateOf(durationMin.toString()) }
    LaunchedEffect(durationMin) { durationInput = durationMin.toString() }
    var inviteInput by remember { mutableStateOf("") }
    var inviteMsg by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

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
                Text("四火箭 × 四助推 · 阶梯抵押回报 · 圆角步进抽纸船票", fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft)
            }
            Text("工分 ${state.data.focus.coins}", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TealStrong)
        }

        // 解锁步骤横幅：正式火箭需累计专注满 60 分钟（不设工分门槛）；小火箭全员免费试用
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                .background(if (unlocked) TealSoft else PaperDeep)
                .border(1.dp, if (unlocked) Teal else Line, RoundedCornerShape(14.dp)).padding(10.dp)
        ) {
            if (freeTrial) {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("🎁 1 分钟免费体验模式 · 最简单芯模型", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TealStrong)
                    Text("已固定最简配置：流萤灵巧舱 · 天宫近地航线 · 单芯直推 · 1 分钟时长。跟着流程完整走一遍选座、圆角抽票、安检、点火喊号与起飞即可；0 押金，工分、累计时长、中断与日志全部零影响。", fontFamily = Sans, fontSize = 10.sp, lineHeight = 14.sp, color = Ink)
                    Box(Modifier.clip(RoundedCornerShape(10.dp)).background(CardWhite).clickable(onClick = onExitFreeTrial).padding(horizontal = 12.dp, vertical = 6.dp)) {
                        Text("退出体验 · 回正式模式", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("第 1 步 · 选目的地、火箭、助推与航程时长", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = TealStrong)
                    Text("四款火箭、四种助推都能选，出票均需工分抵押：第二步可自由上调抵押，抵得越多赚得越多，失败抵押全部消失。", fontFamily = Sans, fontSize = 10.sp, lineHeight = 14.sp, color = Ink)
                    Text("想先免费跑一遍流程？到「我的 → 设置 → 星舰免费体验（1 分钟）」一键进入。", fontFamily = Sans, fontSize = 10.sp, color = TealStrong, fontWeight = FontWeight.SemiBold)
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
        Text("提示：近地轨道图上方的地球会随下方母港选择平滑自转定位；点轨道星标也可选目的地（超射程目标会提示换更高 Rank 火箭）。", fontFamily = Sans, fontSize = 10.sp, color = InkFaint)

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

        // 四款火箭任选（全部需工分抵押）
        Text("运载火箭（四款任选 · 均需工分抵押，抵得越多回报越多）", fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Ink)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            AstroCatalog.rocketModels.forEach { m ->
                val on = m.id == rocketModel.id
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                        .background(if (on) TealSoft else Paper)
                        .border(if (on) 1.6.dp else 1.dp, if (on) Teal else Line, RoundedCornerShape(14.dp))
                        .clickable {
                            if (!freeTrial) onSelectRocketModel(m.id) else onHint("免费体验固定使用简版流萤单芯模型；退出体验后可任选火箭")
                        }.padding(vertical = 7.dp, horizontal = 3.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Box(
                        Modifier.clip(RoundedCornerShape(6.dp)).background(InkSolid).padding(horizontal = 5.dp, vertical = 1.dp)
                    ) { Text("R${m.rank}", fontFamily = Sans, fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = Lime) }
                    RocketMiniBadge(model = if (on) booster.applyTo(m) else m, modifier = Modifier.size(width = 38.dp, height = 40.dp))
                    Text(m.shortName, fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = if (on) TealStrong else Ink, maxLines = 1)
                    Text("${AstroCatalog.minSeatDepositForRocket(m)} 工分起", fontFamily = Sans, fontSize = 8.sp, color = if (on) TealStrong else InkFaint, maxLines = 1)
                }
            }
        }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Paper).padding(9.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(rocketModel.nameZh + " · Rank ${rocketModel.rank}（${AstroCatalog.cabinSeatsForRocket(rocketModel.id).size} 席专属座舱）", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Ink)
            Text("基础射程：${rocketModel.rangeLabelZh} ｜ ${rocketModel.taglineZh}", fontFamily = Sans, fontSize = 10.sp, lineHeight = 14.sp, color = InkSoft)
        }

        // 四种助推器独立可选
        Text("助推构型（四种助推任选 · 决定外挂助推器数量、射程扩展与回报利率）", fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Ink)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            AstroCatalog.boosterOptions.forEach { b ->
                val on = b.id == booster.id
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                        .background(if (on) TealSoft else Paper)
                        .border(if (on) 1.4.dp else 1.dp, if (on) Teal else Line, RoundedCornerShape(12.dp))
                        .clickable {
                            if (!freeTrial) onSelectBooster(b.id) else onHint("免费体验固定用最简单芯模型，不含外挂助推")
                        }.padding(vertical = 7.dp, horizontal = 3.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    StarshipBoosterOptionIcon(b.id, Modifier.size(38.dp))
                    Text(b.shortName, fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (on) TealStrong else Ink, maxLines = 1)
                    Text("${b.boosterCount} 台助推", fontFamily = Sans, fontSize = 8.5.sp, color = InkFaint, maxLines = 1)
                    Text(if (b.rangeBandBonus > 0) "射程+${b.rangeBandBonus}档" else "基础射程", fontFamily = Sans, fontSize = 8.sp, color = if (on) TealStrong else InkFaint, maxLines = 1)
                    Text(if (b.profitRateBonus > 0) "利率+${(b.profitRateBonus * 100).toInt()}%" else "基准利率", fontFamily = Sans, fontSize = 8.sp, color = InkSoft, maxLines = 1)
                }
            }
        }

        if (freeTrial) {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(TealSoft).padding(11.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("计划航行专注时长", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
                Text("1 分钟（免费体验固定）", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TealStrong)
            }
        } else {
        // 专注时长：随目的地距离比例自动匹配推荐值，仍支持 5 的倍数微调与直接输入
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("计划航行专注时长", fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
            Text("距离越远用时越长 · 最小 15 分钟", fontFamily = Sans, fontSize = 10.sp, color = InkFaint)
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
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Ink, unfocusedTextColor = Ink, focusedLabelColor = TealStrong, unfocusedLabelColor = InkSoft,
                    cursorColor = Teal, focusedBorderColor = Teal, unfocusedBorderColor = Line, focusedContainerColor = CardWhite, unfocusedContainerColor = CardWhite
                )
            )
            Box(
                Modifier.clip(RoundedCornerShape(10.dp)).background(InkSolid).clickable { commitDurationInput() }.padding(horizontal = 13.dp, vertical = 11.dp)
            ) { Text("设定", fontSize = 11.sp, color = Lime, fontWeight = FontWeight.Bold) }
            Box(Modifier.clip(RoundedCornerShape(10.dp)).background(PaperDeep).clickable { onDurationChange(RocketFlightLogic.normalizeCustomDuration(durationMin + 5)) }.padding(horizontal = 12.dp, vertical = 9.dp)) {
                Text("+5", fontSize = 11.sp, color = Ink, fontWeight = FontWeight.Bold)
            }
        }

        val recMin = selectedDest.recommendedMinutesOn(todayDate)
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(if (durationMin == recMin) TealSoft else Paper).padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("距离正比推荐：${recMin} 分钟（距离越远时长越长）", fontFamily = Sans, fontSize = 10.sp, color = if (durationMin == recMin) TealStrong else InkSoft, modifier = Modifier.weight(1f))
            if (durationMin != recMin) {
                Box(Modifier.clip(RoundedCornerShape(50)).background(TealBtn).clickable { onDurationChange(recMin) }.padding(horizontal = 9.dp, vertical = 4.dp)) {
                    Text("采用推荐", fontFamily = Sans, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
            }
        }

        }
        // 目的地列表：展开收起 + 按当前火箭射程可达性提示
        val canReachSelected = AstroCatalog.canReachWithBooster(rocketModel, booster, selectedDest)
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
                    Text(
                        if (canReachSelected) "今日距离 " + selectedDest.distanceLabelOn(todayDate) + " · D${selectedDest.rangeBandOn(todayDate)} 档 · 推荐 ${selectedDest.recommendedMinutesOn(todayDate)} 分（当前 $durationMin 分）"
                        else "超出 ${rocketModel.shortName}+${booster.shortName} 射程 · 点展开换目标或换高射程火箭/助推",
                        fontFamily = Sans, fontSize = 10.sp, color = if (canReachSelected) InkSoft else CoralStrong, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
                Box(Modifier.clip(RoundedCornerShape(50)).background(TealSoft).padding(horizontal = 10.dp, vertical = 6.dp)) {
                    Text(if (destListOpen) "收起 ∧" else "展开列表 ∨", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = TealStrong)
                }
            }
            AnimatedVisibility(
                visible = destListOpen,
                enter = expandVertically(tween(240)) + fadeIn(tween(200)),
                exit = shrinkVertically(tween(200)) + fadeOut(tween(150))
            ) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp).padding(bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val sortedDests = remember(todayDate.toEpochDay()) { AstroCatalog.destinations.sortedBy { it.distanceKmOn(todayDate) } }
                    var lastShownBand = -1
                    sortedDests.forEach { d ->
                        val dBand = d.rangeBandOn(todayDate)
                        if (dBand != lastShownBand) {
                            lastShownBand = dBand
                            Text(
                                "距离区间 D$dBand · " + AstroCatalog.formatDistanceKm(AstroCatalog.rangeBandLowerKm(dBand)) + " ~ " + AstroCatalog.formatDistanceKm(AstroCatalog.rangeBandUpperKm(dBand)),
                                fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = TealStrong,
                                modifier = Modifier.padding(top = 4.dp, bottom = 1.dp)
                            )
                        }
                        val on = d.id == selectedDest.id
                        val reachable = AstroCatalog.canReachWithBooster(rocketModel, booster, d)
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (on) TealSoft else CardWhite)
                                .border(if (on) 1.4.dp else 1.dp, if (on) Teal else Line, RoundedCornerShape(12.dp))
                                .clickable {
                                    if (reachable) {
                                        onSelectDest(d.id)
                                        destListOpen = false
                                    } else {
                                        onHint("「${d.nameZh}」超出 ${rocketModel.shortName}+${booster.shortName} 射程：请换更高 Rank 火箭或更强助推")
                                    }
                                }.padding(horizontal = 9.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StarshipBodyIcon(d, Modifier.size(34.dp))
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text(d.nameZh, fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (reachable) Ink else InkFaint, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    if (reachable) "今日距离 " + d.distanceLabelOn(todayDate)
                                    else "距离档 D$dBand · 需更高 Rank 火箭或更强助推",
                                    fontFamily = Sans, fontSize = 9.5.sp, color = if (reachable) InkSoft else CoralStrong, maxLines = 1, overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text("推荐 ${d.recommendedMinutesOn(todayDate)} 分", fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = if (reachable) TealStrong else InkFaint)
                        }
                    }
                }
            }
        }

        // 选中目的地详细卡（真实参数与来源可溯源）
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Paper).padding(11.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StarshipBodyIcon(selectedDest, Modifier.size(46.dp))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(selectedDest.nameZh, fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink)
                    Text(selectedDest.orbitalHeightOrPeriodZh, fontFamily = Sans, fontSize = 10.sp, lineHeight = 14.sp, color = TealStrong)
                }
            }
            Text(selectedDest.descriptionZh, fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, color = InkSoft)
            Text("数据来源：${selectedDest.sourceUrl}", fontFamily = Sans, fontSize = 9.sp, color = TealStrong)
            Text("航线说明：距离为真实天文参数；航行过程按专注时长做时间尺度映射（不宣称几十分钟实飞数光年）。", fontFamily = Sans, fontSize = 9.5.sp, lineHeight = 13.sp, color = InkFaint)
            Text("建议航行时长：" + selectedDest.recommendedMinutesOn(todayDate) + " 分钟（随距离正比增长，距离越远专注用时越长）", fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = TealStrong)
        }

        Box(
            Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(14.dp)).background(InkSolid).clickable {
                if (!canReachSelected) {
                    onHint("当前目的地超出 ${rocketModel.shortName}+${booster.shortName} 射程，请先切换可达目的地或更高 Rank 火箭/助推")
                } else onNext()
            },
            contentAlignment = Alignment.Center
        ) {
            Text(
                when {
                    !canReachSelected -> "目的地超射程 · 请换目的地或更高射程火箭/助推"
                    freeTrial -> "第 1 步完成 · 穿云看简版体验模型 →"
                    else -> "选定航线 · 去第二步选座与抵押 →"
                },
                fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Lime, maxLines = 1
            )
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
                        Text(if (l.result == "COMPLETED") "已抵达" else "已伞降", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = if (l.result == "COMPLETED") TealStrong else com.zhaoxi.app.ui.theme.CoralStrong)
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

        // 星舰底部：邀请码免费体验兑换（每码限用 1 次，零云数据库消耗）
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(TealSoft).border(1.dp, Teal.copy(alpha = 0.4f), RoundedCornerShape(18.dp)).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("🎟 星舰邀请码免费体验", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TealStrong, modifier = Modifier.weight(1f))
                Box(Modifier.clip(RoundedCornerShape(50)).background(CardWhite).padding(horizontal = 9.dp, vertical = 4.dp)) {
                    Text("剩余免费次数 $inviteCredits", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = TealStrong)
                }
            }
            Text("输入有效邀请码可兑换 1 次免抵押正式星舰航程（一个码只能用一次）；常规四款火箭均需工分抵押，第二步可自主勾选是否使用邀请额度。", fontFamily = Sans, fontSize = 10.sp, lineHeight = 14.sp, color = Ink)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = inviteInput,
                    onValueChange = { inviteInput = it.uppercase(Locale.US).take(16) },
                    singleLine = true,
                    placeholder = { Text("输入邀请码 ZXS-XXXX-XXXX", fontSize = 11.sp) },
                    modifier = Modifier.weight(1f).heightIn(min = 56.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Ink, unfocusedTextColor = Ink, cursorColor = Teal,
                        focusedBorderColor = Teal, unfocusedBorderColor = Line, focusedContainerColor = CardWhite, unfocusedContainerColor = CardWhite
                    )
                )
                Box(
                    Modifier.clip(RoundedCornerShape(12.dp)).background(TealBtn).clickable {
                        val res = com.zhaoxi.app.rocket.StarshipInviteStore.redeem(ctx, inviteInput)
                        inviteMsg = Pair(res.status == com.zhaoxi.app.rocket.StarshipInviteLogic.RedeemStatus.SUCCESS, res.messageZh)
                        if (res.status == com.zhaoxi.app.rocket.StarshipInviteLogic.RedeemStatus.SUCCESS) {
                            inviteInput = ""
                            onInviteChanged()
                        }
                    }.padding(horizontal = 13.dp, vertical = 11.dp)
                ) { Text("免费兑换", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1) }
            }
            val im = inviteMsg
            if (im != null) {
                Text(im.second, fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, fontWeight = FontWeight.SemiBold, color = if (im.first) TealStrong else CoralStrong)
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
    val hullTex = rememberStarshipTexture(StarshipTextureCatalog.rocketHull(model.id))
    val boosterTex = rememberStarshipTexture(StarshipTextureCatalog.boosterUnitForModel(model))
    val plumeTex = rememberStarshipTexture(StarshipTextureCatalog.PLUME_FLAME)
    Canvas(modifier) {
        val w = size.width; val h = size.height
        val cx = w * 0.5f
        if (hullTex != null) {
            // 独立 PNG 贴图层：先画侧助推器贴图，再画火箭本体贴图，最后画尾焰贴图（严格保持原始宽高比不拉伸）
            val hullMaxH = h * 0.80f
            val hullAspect = hullTex.width.toFloat() / hullTex.height.toFloat()
            val hullH = hullMaxH
            val hullW = hullH * hullAspect
            val hullCenterY = h * 0.45f
            val hullBottomY = hullCenterY + hullH * 0.46f
            val bOff = when (model.boosterCount) {
                0 -> emptyList()
                2 -> listOf(-1f, 1f)
                6 -> listOf(-2.35f, -1.4f, -0.65f, 0.65f, 1.4f, 2.35f)
                else -> listOf(-1.6f, -0.85f, 0.85f, 1.6f)
            }
            val bH = h * 0.56f
            val bW = bH * (boosterTex?.width?.toFloat() ?: 96f) / (boosterTex?.height?.toFloat() ?: 512f)
            for (s in bOff) {
                val bx = cx + s * (hullW * 0.56f)
                drawTextureKeepAspect(boosterTex, bx, hullCenterY + h * 0.06f, bW * 1.2f, bH, alpha = 1f)
            }
            // 发动机尾焰贴图（画在箭体下方、舱段外）
            drawTextureCentered(plumeTex, cx, hullBottomY + h * 0.09f, hullW * 1.6f, h * 0.20f, alpha = 0.95f)
            drawTextureKeepAspect(hullTex, cx, hullCenterY, hullW, hullH, alpha = 1f)
            return@Canvas
        }
        // 贴图缺失时的矢量兜底
        val bodyCol = Color(model.bodyColorArgb)
        val accent = Color(model.accentColorArgb)
        val bodyH = h * 0.62f * model.lengthRatio.coerceAtMost(1.05f)
        val bodyW = w * 0.28f
        val topY = h * 0.14f
        val botY = topY + bodyH
        val bOff = when (model.boosterCount) {
            0 -> emptyList()
            2 -> listOf(-1f, 1f)
            6 -> listOf(-2.2f, -1.2f, -0.45f, 0.45f, 1.2f, 2.2f)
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

// ================================================================ 3. 座位俯视图（随火箭型号变化的专属舱位平面）

@Composable
internal fun StageCabinView(
    rocketModel: AstroCatalog.RocketModel,
    seats: List<AstroCatalog.CabinSeat>,
    selectedSeat: AstroCatalog.CabinSeat, onSelectSeat: (String) -> Unit,
    rideQuote: RocketFlightLogic.RideQuote,
    booster: AstroCatalog.BoosterOption,
    userCoins: Int,
    customDeposit: Int, onDepositChange: (Int) -> Unit,
    inviteCredits: Int, useInviteTicket: Boolean, onUseInviteTicketChange: (Boolean) -> Unit,
    freeTrial: Boolean = false,
    onStartFreeTrial: () -> Unit = {},
    onBack: () -> Unit, onNext: () -> Unit
) {
    val bizCount = seats.count { it.seatClass == AstroCatalog.SeatClass.BUSINESS }
    val ecoCount = seats.size - bizCount
    val cols = (seats.filter { it.seatClass == AstroCatalog.SeatClass.ECONOMY }.maxOfOrNull { it.gridCol } ?: 2) + 1
    val layoutDesc = if (bizCount > 0) "商务舱 $bizCount 席宽座 + 经济舱 $ecoCount 席（${cols} 列布局）" else "灵巧小舱 $ecoCount 席（${cols} 列布局）"
    val minDep = rideQuote.minDepositCoins.coerceAtLeast(1)
    val maxDep = minOf(userCoins, RocketFlightLogic.MAX_STAKE_DEPOSIT).coerceAtLeast(minDep)
    val effDep = if (customDeposit <= 0) minDep else customDeposit
    var depInput by remember(selectedSeat.id, minDep) { mutableStateOf(effDep.toString()) }
    LaunchedEffect(effDep) { if (depInput.toIntOrNull() != effDep) depInput = effDep.toString() }

    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(24.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (freeTrial) "💺 第 2 步 · 确认体验座位" else "💺 第 2 步 · 选座与工分抵押", fontFamily = Display, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
            Box(Modifier.clip(RoundedCornerShape(8.dp)).background(TealSoft).padding(horizontal = 8.dp, vertical = 4.dp)) {
                Text("Rank ${rocketModel.rank} · ${seats.size} 席", fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = TealStrong)
            }
        }
        Text("$layoutDesc。当前助推：${booster.shortName}（${booster.taglineZh}）。直接在俯视图上点选座位。", fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, color = InkSoft)

        SeatTopViewCanvas(
            seats = seats,
            ecoColumns = rocketModel.ecoColumns,
            isTrialCabin = freeTrial,
            selectedSeat = selectedSeat,
            onSelectSeat = onSelectSeat,
            modifier = Modifier.fillMaxWidth().height(470.dp)
        )

        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                .background(if (selectedSeat.seatClass == AstroCatalog.SeatClass.BUSINESS) Paper else TealSoft)
                .border(1.dp, if (selectedSeat.seatClass == AstroCatalog.SeatClass.BUSINESS) Color(0xFFD99A2B) else Teal, RoundedCornerShape(16.dp))
                .padding(11.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.clip(RoundedCornerShape(8.dp)).background(if (selectedSeat.seatClass == AstroCatalog.SeatClass.BUSINESS) Color(0xFFB7791F) else TealBtn).padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(selectedSeat.seatClass.labelZh, fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
                Spacer(Modifier.width(7.dp))
                Text("${selectedSeat.code} · ${selectedSeat.nameZh}", fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(selectedSeat.descZh, fontFamily = Sans, fontSize = 11.sp, lineHeight = 15.sp, color = InkSoft)
            Text("窗户/仪表视角：${viewKindLabel(selectedSeat.viewKind)} ｜ 最低抵押基准 ${minDep} 工分", fontFamily = Sans, fontSize = 10.5.sp, color = Ink)
        }

        // 第二步核心：抵押设置与回报预览（抵押越多回报越多，失败全部消失）
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(PaperDeep).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(rideQuote.explainZh, fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, color = Ink)
            if (!freeTrial) {
                if (inviteCredits > 0) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text("邀请免费额度（剩 $inviteCredits 次）：${if (useInviteTicket) "已勾选本次免抵押" else "未勾选（默认正常交抵押）"}", fontFamily = Sans, fontSize = 10.sp, color = Ink, modifier = Modifier.weight(1f))
                        Box(Modifier.clip(RoundedCornerShape(50)).background(if (useInviteTicket) TealBtn else CardWhite).border(1.dp, Teal, RoundedCornerShape(50)).clickable { onUseInviteTicketChange(!useInviteTicket) }.padding(horizontal = 10.dp, vertical = 5.dp)) {
                            Text(if (useInviteTicket) "取消用码" else "用码免押", fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (useInviteTicket) Color.White else TealStrong)
                        }
                    }
                }
                if (!(useInviteTicket && inviteCredits > 0)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("设置抵押金额", fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
                        Text("底押 $minDep · 当前可押上限 $maxDep", fontFamily = Sans, fontSize = 10.sp, color = InkSoft)
                    }
                    Slider(
                        value = effDep.coerceIn(minDep, maxDep).toFloat(),
                        onValueChange = { onDepositChange(kotlin.math.round(it).toInt()) },
                        valueRange = minDep.toFloat()..maxOf(minDep + 1f, maxDep.toFloat()),
                        colors = SliderDefaults.colors(thumbColor = Teal, activeTrackColor = Teal, inactiveTrackColor = CardWhite)
                    )
                    val presets = listOf(
                        "底押" to minDep,
                        "2倍押" to (minDep * 2).coerceIn(minDep, maxDep),
                        "5倍押" to (minDep * 5).coerceIn(minDep, maxDep),
                        "半仓押" to ((minDep + maxDep) / 2).coerceIn(minDep, maxDep),
                        "全押" to maxDep
                    ).distinctBy { it.second }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        presets.forEach { (label, amt) ->
                            val sel = rideQuote.depositCoins == amt && rideQuote.mode == RocketFlightLogic.TicketMode.NORMAL_DEPOSIT
                            Box(
                                Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(if (sel) InkSolid else CardWhite)
                                    .clickable { depInput = amt.toString(); onDepositChange(amt) }.padding(vertical = 7.dp),
                                contentAlignment = Alignment.Center
                            ) { Text(label, fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (sel) Lime else Ink, maxLines = 1) }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = depInput,
                            onValueChange = { s ->
                                val clean = s.filter { ch -> ch.isDigit() }.take(5)
                                depInput = clean
                                val v = clean.toIntOrNull()
                                if (v != null && v > 0) onDepositChange(v)
                            },
                            singleLine = true,
                            label = { Text("直接输入抵押工分（低于底押自动按底押）", fontSize = 9.5.sp) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f).heightIn(min = 56.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Ink, unfocusedTextColor = Ink, focusedLabelColor = TealStrong, unfocusedLabelColor = InkSoft,
                                cursorColor = Teal, focusedBorderColor = Teal, unfocusedBorderColor = Line, focusedContainerColor = CardWhite, unfocusedContainerColor = CardWhite
                            )
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(CardWhite).padding(8.dp)) {
                            Text("抵押投入", fontFamily = Sans, fontSize = 9.5.sp, color = InkSoft)
                            Text("${rideQuote.depositCoins} 工分", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink)
                        }
                        Column(Modifier.weight(1.35f).clip(RoundedCornerShape(10.dp)).background(TealSoft).padding(8.dp)) {
                            Text("成功净赚（回报+专注）", fontFamily = Sans, fontSize = 9.5.sp, color = TealStrong)
                            Text("+${rideQuote.stakeProfitCoins + rideQuote.focusRewardCoins} 工分", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TealStrong, maxLines = 1)
                        }
                        Column(Modifier.weight(1.15f).clip(RoundedCornerShape(10.dp)).background(CoralSoft).padding(8.dp)) {
                            Text("失败抵押损失", fontFamily = Sans, fontSize = 9.5.sp, color = CoralStrong)
                            Text("-${rideQuote.depositCoins} 工分", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = CoralStrong)
                        }
                    }
                    Text("抵达总计回账 ${rideQuote.totalArriveGainCoins} 工分 = 本金 ${rideQuote.depositCoins} + 抵押回报 ${rideQuote.stakeProfitCoins} + 基础专注工分 ${rideQuote.focusRewardCoins}。抵押越多回报越多，但失败抵押全部消失、不退分毫。", fontFamily = Sans, fontSize = 10.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold, color = CoralStrong)
                }
                if (rideQuote.insufficient) {
                    Box(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(TealBtn).clickable(onClick = onStartFreeTrial).padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) { Text("🎁 工分不够？点此免费体验 1 分钟全流程（0 押金不影响正式数据）", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White) }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(14.dp)).background(PaperDeep).clickable(onClick = onBack), contentAlignment = Alignment.Center) {
                Text("← 换航线", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink)
            }
            Box(Modifier.weight(2f).height(46.dp).clip(RoundedCornerShape(14.dp)).background(InkSolid).clickable(onClick = onNext), contentAlignment = Alignment.Center) {
                Text(if (rideQuote.canIssue) (if (freeTrial) "确认体验座位 · 去抽船票 →" else "确认座位与抵押 · 去抽船票 →") else "预览抽纸船票动画 →", fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Lime)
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
    seats: List<AstroCatalog.CabinSeat>, ecoColumns: Int, isTrialCabin: Boolean,
    selectedSeat: AstroCatalog.CabinSeat, onSelectSeat: (String) -> Unit, modifier: Modifier = Modifier
) {
    val density = LocalDensity.current.density
    val seatBizTex = rememberStarshipTexture(StarshipTextureCatalog.seat(true))
    val seatEcoTex = rememberStarshipTexture(StarshipTextureCatalog.seat(false))
    val seatRects = remember { mutableListOf<SeatRect>() }
    val latestOnSelect = androidx.compose.runtime.rememberUpdatedState(onSelectSeat)

    Canvas(
        modifier.clip(RoundedCornerShape(20.dp)).background(Color(0xFF0E1930)).pointerInput(seats, onSelectSeat) {
            detectTapGestures { pos ->
                seatRects.firstOrNull { sr -> sr.rect.inflate(6.dp.toPx()).contains(pos) }?.let { latestOnSelect.value(it.seat.id) }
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

        drawLine(Color(0xFF475569), Offset(w * 0.16f, h * 0.115f), Offset(w * 0.84f, h * 0.115f), strokeWidth = 1.6f)
        drawNativeText("舰头驾驶舱 · 向前 ▲", cx, h * 0.085f, 9.5f, density, 0xFFCBD5E1.toInt())

        val bizSeats = seats.filter { it.seatClass == AstroCatalog.SeatClass.BUSINESS }
        val ecoSeats = seats.filter { it.seatClass == AstroCatalog.SeatClass.ECONOMY }
        val bizRows = (bizSeats.maxOfOrNull { it.gridRow } ?: -1) + 1
        val ecoRows = maxOf(1, (ecoSeats.maxOfOrNull { it.gridRow } ?: -1) + 1)
        val cols = maxOf(3, (ecoSeats.maxOfOrNull { it.gridCol } ?: (ecoColumns - 1)) + 1).coerceAtMost(4)

        val yTop = h * 0.126f
        val yBot = h * 0.885f
        val availH = yBot - yTop
        var ecoBoxTop = yTop

        if (bizRows > 0) {
            val bizBoxH = availH * (bizRows.toFloat() / (bizRows + ecoRows + 1.8f))
            drawRoundRect(Color(0xFF2B2414), topLeft = Offset(w * 0.13f, yTop), size = Size(w * 0.74f, bizBoxH), cornerRadius = CornerRadius(10f))
            drawNativeText("商务舱 BUSINESS · 独立宽座", cx, yTop + 12.dp.toPx(), 8.5f, density, 0xFFFFD54F.toInt())

            val bizAreaTop = yTop + 17.dp.toPx()
            val bizAreaH = (bizBoxH - 20.dp.toPx()).coerceAtLeast(30f)
            val bizPitch = bizAreaH / bizRows
            val bizH = (bizPitch * 0.60f).coerceAtMost(h * 0.054f)
            val bizW = w * 0.15f
            for (s in bizSeats) {
                val leftX = if (s.gridCol == 0) cx - bizW - w * 0.07f else cx + w * 0.07f
                val topY = bizAreaTop + s.gridRow * bizPitch
                val r = drawSeatShape(s, leftX, topY, bizW, bizH, isBusiness = true, selected = s.id == selectedSeat.id, density = density, seatTex = seatBizTex)
                seatRects.add(SeatRect(s, r))
                drawNativeText("${s.priceCoins}", leftX + bizW / 2, topY + bizH + 8.dp.toPx() * 0.85f, 7.5f, density, if (s.id == selectedSeat.id) 0xFF5EEAD4.toInt() else 0xFFE2C275.toInt())
            }
            val galleyY = yTop + bizBoxH + 2.dp.toPx()
            drawRoundRect(Color(0xFF334155), topLeft = Offset(w * 0.15f, galleyY), size = Size(w * 0.70f, 16.dp.toPx()), cornerRadius = CornerRadius(4f))
            drawNativeText("配餐间 / 气闸通道", cx, galleyY + 11.5.dp.toPx(), 8f, density, 0xFFE2E8F0.toInt())
            ecoBoxTop = galleyY + 20.dp.toPx()
        }

        // 经济舱/体验小舱区
        val ecoBoxH = (yBot - ecoBoxTop).coerceAtLeast(120.dp.toPx())
        drawRoundRect(Color(0xFF0F2C38), topLeft = Offset(w * 0.12f, ecoBoxTop), size = Size(w * 0.76f, ecoBoxH), cornerRadius = CornerRadius(12f))
        drawNativeText(
            if (isTrialCabin) "免费体验简版座舱 · 0 押金演练" else "经济舱 ECONOMY · 抵押金额第二步可调",
            cx, ecoBoxTop + 12.dp.toPx(), 8.5f, density, 0xFF7DD3FC.toInt()
        )

        val colSpacing = w * (if (cols == 3) 0.19f else 0.175f)
        val colLabels4 = listOf("A", "C", "D", "F")
        val colLabels3 = listOf("A", "B", "C")
        val ecoW = colSpacing * 0.72f
        for (j in 0 until cols) {
            val centerX = cx + (j - (cols - 1) / 2f) * colSpacing
            drawNativeText(if (cols == 3) colLabels3[j] else colLabels4[j], centerX, ecoBoxTop + 29.dp.toPx(), 8.5f, density, 0xFF93C5FD.toInt())
        }

        val ecoAreaTop = ecoBoxTop + 34.dp.toPx()
        val ecoAreaH = (ecoBoxH - 39.dp.toPx()).coerceAtLeast(60f)
        val pitch = ecoAreaH / ecoRows
        val ecoH = (pitch * 0.62f).coerceAtMost(h * 0.058f)
        for (s in ecoSeats) {
            val centerX = cx + (s.gridCol - (cols - 1) / 2f) * colSpacing
            val leftX = centerX - ecoW / 2
            val topY = ecoAreaTop + s.gridRow * pitch + (pitch - ecoH) * 0.3f
            val r = drawSeatShape(s, leftX, topY, ecoW, ecoH, isBusiness = false, selected = s.id == selectedSeat.id, density = density, seatTex = seatEcoTex)
            seatRects.add(SeatRect(s, r))
            drawNativeText("${s.priceCoins}", centerX, topY + ecoH + 7.5.dp.toPx() * 0.85f, 7.2f, density, if (s.id == selectedSeat.id) 0xFF5EEAD4.toInt() else 0xFF94A3B8.toInt())
        }

        // 尾舱发动机喷管示意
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
    isBusiness: Boolean, selected: Boolean, density: Float, seatTex: androidx.compose.ui.graphics.ImageBitmap? = null
): Rect {
    val r = Rect(left, top, left + w, top + h)
    val bg = when {
        selected && isBusiness -> Color(0xFFFFD54F)
        selected -> Color(0xFF4ADBC8)
        isBusiness -> Color(0xFFD99A2B)
        else -> Color(0xFF1F6E7C)
    }
    drawRoundRect(Color(0x66000000), topLeft = Offset(left + 2f, top + 4f), size = Size(w, h), cornerRadius = CornerRadius(8f))
    val drewSeatTex = drawTextureRect(seatTex, left, top, w, h, alpha = 1f)
    if (!drewSeatTex) {
    drawRoundRect(if (isBusiness) Color(0xFFB7791F) else Color(0xFF155A66), topLeft = Offset(left - w * 0.11f, top + h * 0.28f), size = Size(w * 0.10f, h * 0.62f), cornerRadius = CornerRadius(3f))
    drawRoundRect(if (isBusiness) Color(0xFFB7791F) else Color(0xFF155A66), topLeft = Offset(left + w * 1.01f, top + h * 0.28f), size = Size(w * 0.10f, h * 0.62f), cornerRadius = CornerRadius(3f))
    drawRoundRect(bg, topLeft = Offset(left, top), size = Size(w, h), cornerRadius = CornerRadius(if (isBusiness) 9f else 7f))
    drawRoundRect(bg.darkenSeat(0.16f), topLeft = Offset(left + w * 0.12f, top + h * 0.08f), size = Size(w * 0.76f, h * 0.42f), cornerRadius = CornerRadius(5f))
    }
    if (selected) {
        drawRoundRect(Color(0xFFFFFFFF), topLeft = Offset(left - 2.5f, top - 2.5f), size = Size(w + 5f, h + 5f), cornerRadius = CornerRadius(10f), style = Stroke(width = 2.2f * density * 0.6f))
    }
    val txtCol = if (selected || isBusiness) 0xFF1A1205.toInt() else 0xFFFFFFFF.toInt()
    drawNativeText(s.code, left + w / 2, top + h * 0.74f, if (isBusiness) 9f else 8.2f, density, txtCol, bold = true)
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

// ================================================================ 4. 打印机船票（整张内容已固定，像抽纸一样向下抽出）

@Composable
internal fun StageTicketView(
    dest: AstroCatalog.Destination, seat: AstroCatalog.CabinSeat, site: AstroCatalog.LaunchSite, date: LocalDate, durationMin: Int,
    ticketNo: String, alias: String, onAliasChange: (String) -> Unit, userCoins: Int,
    rocketModel: AstroCatalog.RocketModel, booster: AstroCatalog.BoosterOption,
    quote: RocketFlightLogic.RideQuote,
    freeTrial: Boolean = false,
    onStartFreeTrial: () -> Unit,
    onBack: () -> Unit, onIssue: () -> Unit, onHint: (String) -> Unit = {}, inlineHint: String = ""
) {
    val ctx = LocalContext.current
    val ticketH = 304.dp
    val printAnim = remember(ticketNo) { Animatable(0f) }
    var printDone by remember(ticketNo) { mutableStateOf(false) }
    var ledTick by remember(ticketNo) { mutableStateOf(false) }
    var elapsedMsState by remember(ticketNo) { mutableIntStateOf(0) }

    LaunchedEffect(ticketNo) {
        printAnim.snapTo(0f)
        printDone = false
        elapsedMsState = 0
        val startMs = System.currentTimeMillis()
        var lastStepIndex = -1
        while (true) {
            val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(0L)
            elapsedMsState = elapsed.toInt()
            printAnim.snapTo(RocketFlightLogic.ticketPrintProgressAt(elapsed))
            ledTick = (elapsed / 220L) % 2L == 0L
            if (elapsed < RocketFlightLogic.PRINT_STEP_PHASE_END_MS) {
                val stepDur = RocketFlightLogic.PRINT_STEP_PHASE_END_MS / RocketFlightLogic.PRINT_STEP_COUNT.toDouble()
                val sIdx = (elapsed / stepDur).toInt().coerceIn(0, RocketFlightLogic.PRINT_STEP_COUNT - 1)
                if (lastStepIndex >= 0 && sIdx != lastStepIndex) com.zhaoxi.app.audio.Sfx.play(ctx, "ratchet")
                lastStepIndex = sIdx
            }
            if (elapsed >= RocketFlightLogic.PRINT_TOTAL_MS) break
            kotlinx.coroutines.delay(16L)
        }
        elapsedMsState = RocketFlightLogic.PRINT_TOTAL_MS.toInt()
        printAnim.snapTo(1f)
        printDone = true
    }

    val depositText = when (quote.mode) {
        RocketFlightLogic.TicketMode.FREE_TRIAL -> "0 工分 · 免费体验"
        RocketFlightLogic.TicketMode.INVITE_FREE -> "0 工分 · 邀请免费票"
        RocketFlightLogic.TicketMode.NORMAL_DEPOSIT -> "${quote.depositCoins} 工分"
    }
    val footerText = when (quote.mode) {
        RocketFlightLogic.TicketMode.FREE_TRIAL -> "免费体验演练 · 0 押金 · 不计正式工分与时长"
        RocketFlightLogic.TicketMode.INVITE_FREE -> "邀请免费票 · 0 押金 · 完成发正常专注工分"
        RocketFlightLogic.TicketMode.NORMAL_DEPOSIT -> "抵 ${quote.depositCoins} · 成返本+回报 ${quote.stakeProfitCoins} · 败全扣"
    }
    val badgeText: String? = when {
        !quote.canIssue -> "预览样票"
        quote.mode == RocketFlightLogic.TicketMode.FREE_TRIAL -> "免费体验票"
        quote.mode == RocketFlightLogic.TicketMode.INVITE_FREE -> "邀请免费票"
        else -> null
    }
    // 整张票纸刚体下滑进度（步进+顺滑曲线已在 ticketPrintProgressAt 内计算）
    val pullP = printAnim.value.coerceIn(0f, 1f)
    val kick = RocketFlightLogic.printerKickAt(elapsedMsState.toLong())

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(11.dp)) {
        // 打印机机壳出纸口（圆角票纸、机械步进微震）
        Box(
            Modifier.fillMaxWidth()
                .graphicsLayer { translationX = if (kick > 0f) kick * 3.5f * (if ((elapsedMsState / 65) % 2 == 0) 1f else -1f) else 0f }
                .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)).background(Brush.verticalGradient(listOf(Color(0xFF334155), Color(0xFF0F172A)))).padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(if (printDone) Color(0xFF34D399) else if (ledTick) Color(0xFF22D3EE) else Color(0xFF164E63)))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (freeTrial) "【1分钟免费体验】" + RocketFlightLogic.ticketPrintStatusZh(elapsedMsState.toLong()) else RocketFlightLogic.ticketPrintStatusZh(elapsedMsState.toLong()),
                        fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFFE2E8F0), modifier = Modifier.weight(1f)
                    )
                    Text(rocketModel.shortName + " · " + booster.shortName, fontFamily = Sans, fontSize = 10.sp, color = Color(0xFFFFD54F), fontWeight = FontWeight.Bold)
                }
                Box(Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(50)).background(Color(0xFF020617)).border(1.dp, Color(0xFF475569), RoundedCornerShape(50)))
            }
        }

        // 抽纸视口：整张圆角票纸从出纸口一卡一卡推进再顺滑滑出（固定视口高，按钮不跳动）
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(0.dp)) {
            Box(
                Modifier.fillMaxWidth().padding(horizontal = 5.dp).height(ticketH).clip(RoundedCornerShape(16.dp)).background(PaperDeep)
            ) {
                Box(
                    Modifier.fillMaxWidth().height(ticketH)
                        .graphicsLayer { translationY = -(size.height * (1f - pullP)) }
                ) {
                    TicketPaper(
                        dest = dest, seat = seat, site = site, date = date, durationMin = durationMin, ticketNo = ticketNo,
                        alias = alias, depositText = depositText, badgeText = badgeText, footerText = footerText,
                        rocketShortName = rocketModel.shortName, boosterShortName = booster.shortName
                    )
                }
            }
            if (!printDone) {
                Box(Modifier.fillMaxWidth().height(3.dp).background(Brush.horizontalGradient(listOf(Color(0x004DD0E1), Color(0xFF4DD0E1), Color(0x004DD0E1)))))
            }
        }

        OutlinedTextField(
            value = alias, onValueChange = onAliasChange, singleLine = true, modifier = Modifier.fillMaxWidth(),
            label = { Text("乘客代号（票面上优先展示，仅本机显示）", fontSize = 11.sp) },
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Ink, unfocusedTextColor = Ink, focusedLabelColor = TealStrong, unfocusedLabelColor = InkSoft,
                cursorColor = Teal, focusedBorderColor = Teal, unfocusedBorderColor = Line, focusedContainerColor = CardWhite, unfocusedContainerColor = CardWhite
            )
        )

        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (!quote.canIssue) CoralSoft else TealSoft).padding(11.dp)) {
            Text(quote.explainZh, fontFamily = Sans, fontSize = 11.sp, lineHeight = 16.sp, color = Ink)
            if (quote.mode == RocketFlightLogic.TicketMode.NORMAL_DEPOSIT && quote.canIssue) {
                Spacer(Modifier.height(4.dp))
                Text("金额核对：投入 ${quote.depositCoins} → 抵达回账 ${quote.totalArriveGainCoins}（净赚 ${quote.stakeProfitCoins + quote.focusRewardCoins}）｜ 失败净亏 ${quote.depositCoins}", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Ink)
            }
        }

        if (!quote.canIssue && !freeTrial) {
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(TealBtn).clickable(onClick = onStartFreeTrial).padding(vertical = 11.dp),
                contentAlignment = Alignment.Center
            ) { Text("🎁 工分不够？点此免费体验 1 分钟全流程（0 押金不影响正式数据）", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color.White) }
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(PaperDeep).padding(10.dp)) {
                Text("当前这张票仅为预览样式（右上角标「预览样票」）；返回第二步调低抵押金额或换低押金座位即可出真票，也可免费体验 1 分钟。", fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, color = Ink)
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(14.dp)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(14.dp)).clickable(onClick = onBack), contentAlignment = Alignment.Center) {
                Text("← 重选座位", fontFamily = Sans, fontSize = 12.sp, color = Ink)
            }
            val canIssue = quote.canIssue && printDone
            Box(
                Modifier.weight(2.2f).height(46.dp).clip(RoundedCornerShape(14.dp)).background(if (canIssue) InkSolid else PaperDeep)
                    .clickable {
                        if (canIssue) onIssue()
                        else onHint(
                            when {
                                !printDone -> "船票正在一卡一卡抽出并顺滑吐出，请等走纸完成再领取"
                                quote.insufficient -> "工分不足付抵押：请返回第二步调低抵押档位、换低价座位或免费体验 1 分钟"
                                else -> "请稍候再试"
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                val label = when {
                    !printDone -> "正在打印船票（步进+顺滑）…"
                    quote.mode == RocketFlightLogic.TicketMode.FREE_TRIAL -> "免费领体验船票（0 押金）· 进入安检 →"
                    quote.mode == RocketFlightLogic.TicketMode.INVITE_FREE -> "用邀请免费票领船 · 进入安检 →"
                    !quote.canIssue -> "工分不足付抵押 · 可预览票样"
                    else -> "领取船票（交抵押 ${quote.depositCoins}）· 进入安检 →"
                }
                Text(label, fontFamily = Sans, fontSize = if (label.length > 15) 11.sp else 12.5.sp, fontWeight = FontWeight.Bold, color = if (canIssue) Lime else InkSoft, maxLines = 2)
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
    durationMin: Int, ticketNo: String, alias: String, depositText: String, badgeText: String?, footerText: String,
    rocketShortName: String, boosterShortName: String
) {
    val ticketBgTex = rememberStarshipTexture(StarshipTextureCatalog.TICKET_BG)
    // 圆角深色星航票面（独立全息底纹贴图 ticket_bg.png）+ 固定高对比浅字
    Box(
        Modifier.fillMaxWidth().height(304.dp).clip(RoundedCornerShape(16.dp))
            .border(1.2.dp, Color(0xFF7CB5FF), RoundedCornerShape(16.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF16224A), Color(0xFF254586))))
    ) {
        if (ticketBgTex != null) {
            Image(
                bitmap = ticketBgTex,
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.matchParentSize()
            )
        }
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("星舰航程票 · STARSHIP PASSAGE", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Lime)
                if (badgeText == "预览样票") {
                    Spacer(Modifier.width(6.dp))
                    Box(Modifier.clip(RoundedCornerShape(6.dp)).background(Color(0x33FFD54F)).padding(horizontal = 6.dp, vertical = 2.dp)) {
                        Text("预览样票", fontFamily = Sans, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFFE082))
                    }
                } else if (badgeText != null) {
                    Spacer(Modifier.width(6.dp))
                    Box(Modifier.clip(RoundedCornerShape(6.dp)).background(Color(0x3300E5A8)).padding(horizontal = 6.dp, vertical = 2.dp)) {
                        Text(badgeText, fontFamily = Sans, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color(0xFF6FF7D4))
                    }
                }
                Spacer(Modifier.weight(1f))
                Text("票号 " + ticketNo.takeLast(8), fontFamily = Sans, fontSize = 9.sp, color = Color(0xFFCFD8DC))
            }
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color(0x33FFFFFF)).padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("乘客代号", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF90CAF9))
                Spacer(Modifier.width(10.dp))
                Text(alias.ifBlank { "星际旅客" }, fontFamily = Sans, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text("$rocketShortName·$boosterShortName", fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Lime, maxLines = 1)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                StarshipBodyIcon(dest, Modifier.size(28.dp))
                Spacer(Modifier.width(7.dp))
                Text(dest.nameZh, fontFamily = Display, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(6.dp))
                Box(Modifier.clip(RoundedCornerShape(6.dp)).background(if (seat.seatClass == AstroCatalog.SeatClass.BUSINESS) Color(0xFFD99A2B) else Color(0xFF0B7D6A)).padding(horizontal = 7.dp, vertical = 3.dp)) {
                    Text(seat.seatClass.labelZh, fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (seat.seatClass == AstroCatalog.SeatClass.BUSINESS) Color(0xFF14231D) else Color.White)
                }
            }
            Text("${site.nameZh}出发 · ${String.format(Locale.US, "%.2f°N", site.latDeg)}", fontFamily = Sans, fontSize = 10.sp, color = Color(0xFFBBDEFB))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TicketCell("座位号", seat.code, Modifier.weight(1f))
                TicketCell("航行专注时长", "${durationMin} 分钟（强制）", Modifier.weight(1.2f))
                TicketCell("船票抵押", depositText, Modifier.weight(1.4f))
            }
            Text("真实参考距离 " + dest.distanceLabelOn(date), fontFamily = Sans, fontSize = 9.5.sp, color = Color(0xFFB2DFDB), maxLines = 1)
            Row(Modifier.fillMaxWidth().height(22.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                val seed = ticketNo.hashCode()
                repeat(52) { i ->
                    val w = if (((seed shr (i % 24)) and 1) == 1) 2.5.dp else 1.3.dp
                    Box(Modifier.width(w).height(if (i % 5 == 0) 20.dp else 14.dp).background(Color(0xE6FFFFFF)))
                }
            }
            Text(footerText, fontFamily = Sans, fontSize = 8.5.sp, color = Color(0xFFE2E8F0), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun TicketCell(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(label, fontFamily = Sans, fontSize = 9.sp, color = Color(0xFFB0BEC5))
        Text(value, fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
