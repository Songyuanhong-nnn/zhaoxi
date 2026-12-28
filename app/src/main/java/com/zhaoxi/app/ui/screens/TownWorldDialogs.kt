package com.zhaoxi.app.ui.screens
import com.zhaoxi.app.ui.components.AnimatedAppDialog

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.zhaoxi.app.data.FARM_CROPS
import com.zhaoxi.app.data.FarmPlot
import com.zhaoxi.app.data.TownFarmLogic
import com.zhaoxi.app.data.TownFarmStore
import com.zhaoxi.app.data.farmCropOf
import com.zhaoxi.app.town.TownAgents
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
import com.zhaoxi.app.ui.theme.LimeSoft
import com.zhaoxi.app.ui.theme.Line
import com.zhaoxi.app.ui.theme.OnLime
import com.zhaoxi.app.ui.theme.Paper
import com.zhaoxi.app.ui.theme.PaperDeep
import com.zhaoxi.app.ui.theme.Sans
import com.zhaoxi.app.ui.theme.Teal
import com.zhaoxi.app.ui.theme.TealSoft
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.sin

/**
 * 农场主面板（三种模式，统一从菜畦、田婶、农场牌、谷仓进入，不额外增加首页卡片）：
 * - plot: 12 块独立菜畦总览 + 单块种植 / 浇水加速 / 施肥 / 收获
 * - sell: 背包农产品出售 + 种子补给
 */
@Composable
fun FarmMainDialog(
    initialPlot: Int,
    initialMode: String,
    farmStore: TownFarmStore,
    agents: TownAgents,
    spendCoins: (Int) -> Boolean,
    addCoins: (Int) -> Unit,
    onChanged: () -> Unit,
    onBanner: (String) -> Unit,
    onClose: () -> Unit
) {
    var mode by remember(initialMode) { mutableStateOf(initialMode) }
    var selected by remember(initialPlot) { mutableIntStateOf(initialPlot.coerceIn(0, 11)) }
    var ver by remember { mutableIntStateOf(0) }
    var msg by remember { mutableStateOf("菜畦按真实时间慢慢长；浇水后约 2.5 分钟成熟，浇水那一刻就会立刻长高。") }
    val ctx = LocalContext.current
    val pop = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    fun bumpScale() { scope.launch { pop.snapTo(0.55f); pop.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = 520f)) } }

    LaunchedEffect(Unit) { while (true) { delay(1000); farmStore.tick(); ver++ } }

    AnimatedAppDialog(onDismissRequest = onClose) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Paper).border(1.dp, Line, RoundedCornerShape(28.dp)).padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(if (mode == "sell") AppLang.t("谷仓与农资铺", "Barn & seed shop") else AppLang.t("朝夕大农场 · 12 号生态田", "Zhaoxi Big Farm · 12 plots"), fontFamily = Sans, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Ink)
                    Text(AppLang.t("🌱 种子 ${farmStore.state.seeds} 粒 · 💰 农收可做菜也能卖", "${farmStore.state.seeds} seeds · crops cook or sell"), fontFamily = Sans, fontSize = 10.5.sp, color = Teal)
                }
                Text(if (mode == "sell") "回菜畦" else "去卖菜", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Ink,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(if (mode == "sell") PaperDeep else Lime).clickable { mode = if (mode == "sell") "plot" else "sell" }.padding(horizontal = 10.dp, vertical = 6.dp))
            }
            Spacer(Modifier.height(10.dp))

            if (mode == "sell") {
                val sellItems = FARM_CROPS.map { it.itemId to it.price } + listOf("apple" to 4, "honey" to 12) + com.zhaoxi.app.town.FishingGame.SPECIES.map { it.itemId to it.price }
                Column(Modifier.fillMaxWidth().heightIn(max = 340.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    sellItems.forEach { (id, price) ->
                        val it = com.zhaoxi.app.town.itemOf(id)
                        val have = agents.bagCount(id)
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(14.dp)).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("${it.glyph} ${it.zh}", fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
                            Text("背包 ×$have · 单价 $price", fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft)
                            Spacer(Modifier.width(8.dp))
                            Box(Modifier.clip(RoundedCornerShape(50)).background(if (have > 0) Lime else PaperDeep).clickable(enabled = have > 0) {
                                agents.addItem(id, -1); addCoins(price); ver++; onChanged(); msg = "卖出了 1 份${it.zh}，工分 +$price"; onBanner("农收售出 · +$price 工分")
                            }.padding(horizontal = 10.dp, vertical = 6.dp)) {
                                Text("卖 1", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = if (have > 0) OnLime else InkFaint)
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(TealSoft).clickable {
                            if (farmStore.buySeeds(3, 3) { c -> spendCoins(c) }) { ver++; msg = "买到 3 粒种子，已放进种子袋" } else msg = "种子不够工分：3 粒种子需要 3 工分"
                        }.padding(12.dp), contentAlignment = Alignment.Center) { Text("🌱 买 3 粒种子 · 3 工分", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Ink) }
                        Box(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(PaperDeep).clickable {
                            if (farmStore.buySeeds(10, 8) { c -> spendCoins(c) }) { ver++; msg = "买到 10 粒种子" } else msg = "10 粒种子需要 8 工分"
                        }.padding(12.dp), contentAlignment = Alignment.Center) { Text("大包 10 粒 · 8 工分", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Ink) }
                    }
                }
            } else {
                val now = System.currentTimeMillis()
                val plots = remember(ver, now / 1000L) { farmStore.state.plots.map { TownFarmLogic.settle(it, now) } }
                // 12 块地块矩阵
                for (row in 0 until 3) {
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        for (col in 0 until 4) {
                            val idx = row * 4 + col
                            val p = plots[idx]; val st = TownFarmLogic.stageOf(p, now); val on = idx == selected
                            Box(
                                Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (on) LimeSoft else CardWhite)
                                    .border(1.2.dp, if (on) Teal else Line, RoundedCornerShape(12.dp)).clickable { selected = idx }
                                    .padding(vertical = 7.dp), contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(if (st < 0) "🟫" else farmCropOf(p.cropId).glyph, fontFamily = Sans, fontSize = 18.sp)
                                    Text("#${idx + 1} " + if (st < 0) "空" else if (st == 4) "可收" else "阶$st", fontFamily = Sans, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = if (st == 4) Teal else InkSoft)
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                val p = plots[selected]; val st = TownFarmLogic.stageOf(p, now); val crop = p.cropId.takeIf { it.isNotBlank() }?.let { farmCropOf(it) }
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(20.dp)).padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(crop?.glyph ?: "🟫", fontFamily = Sans, fontSize = 48.sp, modifier = Modifier.graphicsLayerScale(pop.value))
                    Spacer(Modifier.height(4.dp))
                    val label = when (st) {
                        -1 -> "第 ${selected + 1} 号空菜畦 · 松好土等你下种"
                        0 -> "${crop?.zh} · 阶段 0：种子刚入土（浇一次水立刻破土）"
                        1 -> "${crop?.zh} · 阶段 1：嫩芽破土"
                        2 -> "${crop?.zh} · 阶段 2：幼苗舒展长叶"
                        3 -> "${crop?.zh} · 阶段 3：开花坐果，快熟了"
                        else -> "${crop?.zh} · 阶段 4：熟透啦，可以收获！"
                    }
                    Text(label, fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                    Spacer(Modifier.height(6.dp))
                    Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)).background(PaperDeep)) {
                        Box(Modifier.fillMaxWidth(if (st < 0) 0f else (p.growth / 4f).coerceIn(0f, 1f)).height(6.dp).clip(RoundedCornerShape(50)).background(Teal))
                    }
                    Spacer(Modifier.height(8.dp))
                    if (st < 0) {
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FARM_CROPS.forEach { c ->
                                Box(Modifier.clip(RoundedCornerShape(14.dp)).background(if (farmStore.state.seeds > 0) TealSoft else PaperDeep).clickable {
                                    if (farmStore.plant(selected, c.id)) { ver++; bumpScale(); onChanged(); msg = "种下了${c.zh}，点「浇水」看它马上发芽！" } else msg = "种子不够啦：每收一批返还 2 粒，或去谷仓补种"
                                }.padding(horizontal = 10.dp, vertical = 8.dp)) {
                                    Text("${c.glyph} ${c.zh}", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Ink)
                                }
                            }
                        }
                    } else {
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (st < 4) {
                                Box(Modifier.clip(RoundedCornerShape(50)).background(Teal).clickable {
                                    if (farmStore.water(selected)) { ver++; bumpScale(); onChanged(); com.zhaoxi.app.audio.Sfx.play(ctx, "ok"); msg = "💧 浇水成功，水分浸润土壤，作物肉眼可见地长了一截！" }
                                    else msg = "这块地刚浇过，土还湿着（每 8 秒可再浇一瓢）"
                                }.padding(horizontal = 12.dp, vertical = 8.dp)) { Text("💧 浇水加速", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White) }
                                Box(Modifier.clip(RoundedCornerShape(50)).background(AmberSoft).clickable {
                                    if (spendCoins(2)) { farmStore.fertilize(selected); ver++; bumpScale(); onChanged(); msg = "✨ 有机肥生效，成长度大幅提升！" } else msg = "施肥需要 2 工分"
                                }.padding(horizontal = 12.dp, vertical = 8.dp)) { Text("✨ 施肥 · 2工分", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Ink) }
                            }
                            if (st == 4) {
                                Box(Modifier.clip(RoundedCornerShape(50)).background(Lime).clickable {
                                    val got = farmStore.harvest(selected)
                                    if (got != null) {
                                        agents.addItem(got.first, got.second); ver++; bumpScale(); onChanged()
                                        com.zhaoxi.app.audio.Sfx.play(ctx, "coin")
                                        val nm = com.zhaoxi.app.town.itemOf(got.first)
                                        msg = "${nm.glyph} 收获 ${nm.zh} ×${got.second} 已放进背包（留种 +2）！去灶台做菜或谷仓卖钱都可以"
                                        onBanner("农场丰收 · ${nm.zh} +${got.second}")
                                    }
                                }.padding(horizontal = 14.dp, vertical = 8.dp)) { Text("🧺 收获进背包", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = OnLime) }
                            }
                            Box(Modifier.clip(RoundedCornerShape(50)).background(PaperDeep).clickable { farmStore.clear(selected); ver++; msg = "已铲空这块地，可换种别的作物" }.padding(horizontal = 10.dp, vertical = 8.dp)) { Text("铲掉", fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft) }
                        }
                    }
                }
            }
            if (msg.isNotBlank()) { Spacer(Modifier.height(8.dp)); Text(msg, fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 16.sp, color = Teal) }
            Spacer(Modifier.height(10.dp))
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(InkSolid).clickable(onClick = onClose).padding(vertical = 9.dp), contentAlignment = Alignment.Center) {
                Text("回到农场里", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Lime)
            }
        }
    }
}

private fun Modifier.graphicsLayerScale(s: Float): Modifier = this.graphicsLayer { scaleX = s; scaleY = s }

/** 套圈小游戏：移动瞄准 + 抛物线飞圈 + 3 圈计分。 */
@Composable
fun RingTossDialog(addCoins: (Int) -> Unit, onClose: () -> Unit) {
    var left by remember { mutableIntStateOf(3) }
    var total by remember { mutableIntStateOf(0) }
    var cursor by remember { mutableFloatStateOf(50f) }
    var flying by remember { mutableStateOf<Pair<Float, Boolean>?>(null) }
    var msg by remember { mutableStateOf("圆环在左右摆动，瞄准下面的木桩点「扔圈」！") }
    val scope = rememberCoroutineScope()
    val flyP = remember { Animatable(1f) }

    LaunchedEffect(Unit) {
        while (true) { delay(30); if (flying == null) cursor = 50f + sin(System.currentTimeMillis() / 420.0).toFloat() * 34f }
    }

    AnimatedAppDialog(onDismissRequest = onClose) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(26.dp)).padding(16.dp)) {
            Text("⭕ 广场套圈摊", fontFamily = Display, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Ink)
            Text("近桩套中 +4 工分，远桩套中 +8 工分 · 剩余 $left 圈 · 本局已赢 $total 分", fontFamily = Sans, fontSize = 11.sp, color = InkSoft)
            Spacer(Modifier.height(10.dp))
            Canvas(Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(20.dp))) {
                drawRect(Brush.verticalGradient(listOf(Color(0xFFBFE6EE), Color(0xFFE9EFD5))))
                drawRect(Color(0xFFB9D596), topLeft = Offset(0f, size.height * .72f), size = Size(size.width, size.height * .28f))
                val groundY = size.height * .72f
                fun peg(pct: Float, h: Float) {
                    val x = size.width * pct / 100f
                    drawRoundRect(Color(0xFF9C6B3C), Offset(x - 6.dp.toPx(), groundY - h.dp.toPx()), Size(12.dp.toPx(), h.dp.toPx()), androidx.compose.ui.geometry.CornerRadius(6.dp.toPx()))
                    drawCircle(Color(0xFFFFE27A), 6.dp.toPx(), Offset(x, groundY - h.dp.toPx()))
                }
                peg(27f, 48f); peg(67f, 64f)
                val fState = flying
                if (fState != null) {
                    val p = flyP.value
                    val startX = size.width * fState.first / 100f
                    val endX = size.width * (if (fState.second) 27f else 50f) / 100f
                    // 未命中时按离哪个桩更近画到落点
                    val targetPeg = if (kotlin.math.abs(fState.first - 27f) < 18f) 27f else 67f
                    val ex = size.width * targetPeg / 100f
                    val x = startX + (ex - startX) * p
                    val y = (34.dp.toPx()) + (groundY - 46.dp.toPx() - 34.dp.toPx()) * p - sin(p * Math.PI.toFloat()) * 55.dp.toPx()
                    drawOval(Color(0xFFE8563F), Offset(x - 15.dp.toPx(), y - 6.dp.toPx()), Size(30.dp.toPx(), 12.dp.toPx()), style = androidx.compose.ui.graphics.drawscope.Stroke(3.dp.toPx()))
                    drawOval(Color.White.copy(alpha = 0.6f), Offset(x - 12.dp.toPx(), y - 4.dp.toPx()), Size(24.dp.toPx(), 8.dp.toPx()), style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
                } else {
                    val x = size.width * cursor / 100f
                    drawOval(Color(0xFFE8563F), Offset(x - 15.dp.toPx(), 28.dp.toPx()), Size(30.dp.toPx(), 12.dp.toPx()), style = androidx.compose.ui.graphics.drawscope.Stroke(3.dp.toPx()))
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(msg, fontFamily = Sans, fontSize = 12.sp, color = Teal, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PressBox(onClick = {
                    if (flying != null) return@PressBox
                    if (left <= 0) { left = 3; total = 0 }
                    val at = cursor
                    val hitNear = kotlin.math.abs(at - 27f) < 7.5f
                    val hitFar = kotlin.math.abs(at - 67f) < 6.2f
                    flying = at to (hitNear || hitFar)
                    scope.launch {
                        flyP.snapTo(0f); flyP.animateTo(1f, tween(520))
                        flying = null
                        if (left <= 0) return@launch
                        left--
                        if (hitFar) { total += 8; addCoins(8); msg = "🎯 漂亮！远桩一套就中，工分 +8！" } else if (hitNear) { total += 4; addCoins(4); msg = "🎯 套中近桩！工分 +4！" } else msg = "呼——圈擦着桩边滚到草地上了，再试一次！"
                    }
                }, modifier = Modifier.weight(1f).clip(RoundedCornerShape(50)).background(if (left > 0) Lime else PaperDeep).padding(vertical = 11.dp)) {
                    Text(if (left > 0) "扔圈！" else "再来三圈", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (left > 0) OnLime else Ink)
                }
                PressBox(onClick = onClose, modifier = Modifier.clip(RoundedCornerShape(50)).background(PaperDeep).padding(horizontal = 16.dp, vertical = 11.dp)) { Text("离开", fontFamily = Sans, fontSize = 12.sp, color = InkSoft) }
            }
        }
    }
}

/** 火车站：像素慢车进站动画 + 5 城旅行明信片收集 + 内嵌真实行程规划入口。 */
@Composable
fun StationTravelDialog(spendCoins: (Int) -> Boolean, addCoins: (Int) -> Unit, onOpenTrip: () -> Unit, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("zhaoxi_postcards", android.content.Context.MODE_PRIVATE) }
    var owned by remember { mutableStateOf(prefs.getStringSet("cards", emptySet()).orEmpty()) }
    var travel by remember { mutableStateOf<Triple<String, String, String>?>(null) }
    val trainX = remember { Animatable(-1f) }
    val scope = rememberCoroutineScope()
    val places = listOf(
        Triple("青岛 · 海风与栈桥", "🌊", "海风带着咸味，浪花一层层扑向红色栈桥。"),
        Triple("南京 · 梧桐大道", "🍂", "阳光穿过梧桐叶缝，在青石路上洒下碎金。"),
        Triple("苏州 · 平江路水巷", "🛶", "摇橹船吱呀穿过小桥，河边茶馆飘出评弹声。"),
        Triple("成都 · 巷子老火锅", "🌶️", "牛油红汤咕嘟翻滚，毛肚七上八下刚刚好。"),
        Triple("北京 · 初雪红墙", "❄️", "雪花落在琉璃瓦上，整座城都慢了下来。")
    )

    AnimatedAppDialog(onDismissRequest = onClose) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(26.dp)).padding(16.dp)) {
            Text("🚉 朝夕火车站", fontFamily = Display, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Ink)
            Text("慢车明信片收集 ${owned.size}/5 · 已收集的旅行会为你带回灵感", fontFamily = Sans, fontSize = 11.sp, color = InkSoft)
            Spacer(Modifier.height(10.dp))
            Canvas(Modifier.fillMaxWidth().height(120.dp).clip(RoundedCornerShape(18.dp))) {
                val sky = if (travel != null) listOf(Color(0xFFFFD3A8), Color(0xFFFFF0D2)) else listOf(Color(0xFFBFE6F2), Color(0xFFEAF4EC))
                drawRect(Brush.verticalGradient(sky))
                drawRect(Color(0xFF8FCB7A), topLeft = Offset(0f, size.height * .66f), size = Size(size.width, size.height * .34f))
                drawRect(Color(0xFF5B6B73), topLeft = Offset(0f, size.height * .8f), size = Size(size.width, 3.dp.toPx()))
                val tx = if (travel != null) trainX.value * size.width else size.width * .12f + (size.width * .76f) * ((System.currentTimeMillis() % 6000L) / 6000f)
                val baseY = size.height * .79f
                drawRoundRect(Color(0xFF2F8F83), Offset(tx, baseY - 42.dp.toPx()), Size(112.dp.toPx(), 32.dp.toPx()), androidx.compose.ui.geometry.CornerRadius(8.dp.toPx()))
                drawRoundRect(Color(0xFF22685D), Offset(tx + 8.dp.toPx(), baseY - 50.dp.toPx()), Size(38.dp.toPx(), 10.dp.toPx()), androidx.compose.ui.geometry.CornerRadius(3.dp.toPx()))
                for (k in 0..3) drawRect(Color(0xFFDDF4FA), Offset(tx + (10 + k * 25).dp.toPx(), baseY - 36.dp.toPx()), Size(17.dp.toPx(), 14.dp.toPx()))
                drawCircle(Color(0xFF14231D), 6.dp.toPx(), Offset(tx + 22.dp.toPx(), baseY - 5.dp.toPx()))
                drawCircle(Color(0xFF14231D), 6.dp.toPx(), Offset(tx + 92.dp.toPx(), baseY - 5.dp.toPx()))
            }
            Spacer(Modifier.height(8.dp))
            travel?.let { t ->
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(AmberSoft).padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(t.second, fontFamily = Sans, fontSize = 30.sp)
                    Text(t.first, fontFamily = Display, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Ink)
                    Text(t.third, fontFamily = Sans, fontSize = 11.sp, color = InkSoft)
                    Text("✉ 明信片已收入收藏册 · 灵感工分 +10", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Teal)
                }
            } ?: run {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    places.forEach { (name, emoji, desc) ->
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Paper).clickable {
                            if (travel != null) return@clickable
                            if (!spendCoins(8)) { travel = Triple("车票需要 8 工分", "🎫", "先去专注、卖菜或完成委托攒点工分吧。"); scope.launch { delay(1800); travel = null }; return@clickable }
                            travel = Triple(name, emoji, desc)
                            scope.launch {
                                trainX.snapTo(-0.3f); trainX.animateTo(0.55f, tween(1600))
                                if (name !in owned) { owned = owned + name; prefs.edit().putStringSet("cards", owned).apply() }
                                addCoins(10)
                                trainX.animateTo(1.3f, tween(1200))
                                travel = null
                            }
                        }.padding(horizontal = 11.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(emoji, fontFamily = Sans, fontSize = 20.sp)
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) { Text(name, fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink); Text(desc, fontFamily = Sans, fontSize = 9.5.sp, color = InkFaint, maxLines = 1) }
                            Text(if (name in owned) "已打卡" else "8 工分", fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (name in owned) Teal else InkSoft)
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f).clip(RoundedCornerShape(50)).background(TealSoft).clickable { onClose(); onOpenTrip() }.padding(vertical = 9.dp), contentAlignment = Alignment.Center) {
                    Text("🧭 排一段真实出行", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Teal)
                }
                Box(Modifier.weight(1f).clip(RoundedCornerShape(50)).background(InkSolid).clickable(onClick = onClose).padding(vertical = 9.dp), contentAlignment = Alignment.Center) {
                    Text("离开车站", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Lime)
                }
            }
        }
    }
}

/** 五位镇上本地特色 NPC 对话/商店（各自玩法不同）。 */
@Composable
fun LocalTownNpcDialog(
    npc: LocalNpcSpec,
    spendCoins: (Int) -> Boolean,
    addCoins: (Int) -> Unit,
    addBagItem: (String, Int) -> Unit,
    onOpenFarm: () -> Unit,
    onOpenStation: () -> Unit,
    onOpenTrip: () -> Unit,
    onClose: () -> Unit
) {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("zhaoxi_npc_daily", android.content.Context.MODE_PRIVATE) }
    val today = LocalDate.now().toString()
    var msg by remember { mutableStateOf(npc.greet) }
    val roleTitle = when (npc.role) { "farm" -> "农场主"; "bakery" -> "烘焙师"; "flower" -> "花匠"; "station" -> "列车长"; else -> "守社婆婆" }
    val colors = when (npc.role) { "farm" -> "种满 12 块地，番茄炒蛋就不用买番茄啦" ; "bakery" -> "面粉是风车丘磨的，蜂蜜是果园蜂箱取的" ; "flower" -> "花圃的小野花送给我最合适了" ; "station" -> "每个周末都想去一座没去过的城" ; else -> "农历节气与公历节日，镇里都按真日子过" }

    AnimatedAppDialog(onDismissRequest = onClose) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(26.dp)).padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(46.dp).clip(CircleShape).background(androidx.compose.ui.graphics.Color(android.graphics.Color.parseColor(npc.color))), contentAlignment = Alignment.Center) { Text(npc.name.take(1), fontFamily = Sans, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White) }
                Spacer(Modifier.width(11.dp))
                Column { Text("${npc.name} · $roleTitle", fontFamily = Display, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Ink); Text(colors, fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft) }
            }
            Spacer(Modifier.height(12.dp))
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Paper).padding(12.dp)) {
                Text("「$msg」", fontFamily = Sans, fontSize = 13.sp, lineHeight = 20.sp, color = Ink)
            }
            Spacer(Modifier.height(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when (npc.role) {
                    "farm" -> {
                        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Lime).clickable { onClose(); onOpenFarm() }.padding(11.dp), contentAlignment = Alignment.Center) { Text("🌾 跟我去看 12 块菜畦（种菜/浇水/收获）", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = OnLime) }
                        Text("田婶小贴士：种子不用花钱买也能循环——每收一茬自动留 2 粒种；浇水不但加速，当下就能看到芽蹿出来。", fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 16.sp, color = InkSoft)
                    }
                    "bakery" -> {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            Box(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(TealSoft).clickable {
                                if (spendCoins(5)) { addBagItem("bread", 1); msg = "拿好！刚出炉的蜂蜜小面包（背包 +1）。" } else msg = "哎呀，买面包要 5 工分，今天先尝个香味吧。"
                            }.padding(10.dp), contentAlignment = Alignment.Center) { Text("🍞 买小面包 5 工分", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Ink) }
                            Box(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(AmberSoft).clickable { msg = "姜饼人还在烤箱里，圣诞正日子（12月24–26日）出炉哦！" }.padding(10.dp), contentAlignment = Alignment.Center) { Text("🎄 问问节日姜饼", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Ink) }
                        }
                    }
                    "flower" -> {
                        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(TealSoft).clickable { addBagItem("flower", 1); msg = "送你一朵刚剪的小野花！放在家里或者送朋友都香香的。" }.padding(11.dp), contentAlignment = Alignment.Center) { Text("💐 收下小鹿送的一朵花", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Teal) }
                    }
                    "station" -> {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            Box(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(LimeSoft).clickable { onClose(); onOpenStation() }.padding(11.dp), contentAlignment = Alignment.Center) { Text("🎫 旅行明信片", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Ink) }
                            Box(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(TealSoft).clickable { onClose(); onOpenTrip() }.padding(11.dp), contentAlignment = Alignment.Center) { Text("🧭 通勤规划", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Teal) }
                        }
                    }
                    else -> {
                        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(AmberSoft).clickable {
                            val key = "po_" + today
                            if (prefs.getBoolean(key, false)) { msg = "今天的签已经求过啦，心意留到明天再来问。" }
                            else {
                                prefs.edit().putBoolean(key, true).apply(); addCoins(5)
                                val signs = listOf("上上签：最棘手的那件事，拆成三小步去做就成了。", "顺遂签：你最近走的慢功夫，都在悄悄扎根。", "清风签：别急着比较，按自己的节气开花。", "团圆签：今天适合给家人或老朋友发句问候。")
                                msg = signs[(today.hashCode() and 0x7fffffff) % signs.size] + "（求签工分 +5）"
                            }
                        }.padding(11.dp), contentAlignment = Alignment.Center) { Text("🎋 摇一支今日签（每天一次）", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Ink) }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(InkSolid).clickable(onClick = onClose).padding(vertical = 9.dp), contentAlignment = Alignment.Center) {
                Text("聊得开心，继续逛", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Lime)
            }
        }
    }
}

/** 生日专属 NPC 互动卡：送祝福、吹蜡烛动画与彩带反馈。 */
@Composable
fun BirthdayCheerDialog(person: com.zhaoxi.app.data.BirthdayPerson, onCheer: () -> Unit, onClose: () -> Unit) {
    val bounce = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    var cheered by remember { mutableStateOf(false) }
    AnimatedAppDialog(onDismissRequest = onClose) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(CardWhite).border(2.dp, Amber, RoundedCornerShape(28.dp)).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("🎂", fontFamily = Sans, fontSize = 56.sp, modifier = Modifier.graphicsLayerScale(bounce.value))
            Text("生日快乐，${person.name}！", fontFamily = Display, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Ink)
            Text("这位戴着生日帽的专属居民，是从小镇同步到的寿星。大家一起为 TA 吹蜡烛吧。", fontFamily = Sans, fontSize = 11.5.sp, lineHeight = 17.sp, color = InkSoft)
            Spacer(Modifier.height(12.dp))
            PressBox(onClick = {
                scope.launch { bounce.snapTo(0.78f); bounce.animateTo(1f, spring(dampingRatio = 0.4f)) }
                if (!cheered) { cheered = true; onCheer() }
            }, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(Lime).padding(vertical = 11.dp)) {
                Text(if (cheered) "已送上祝福 · 彩带还在飞 🎉" else "🎉 送生日祝福（首次 +5 工分）", fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = OnLime)
            }
            Spacer(Modifier.height(8.dp))
            Text("稍后再逛", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = InkSoft, modifier = Modifier.clickable(onClick = onClose).padding(6.dp))
        }
    }
}
