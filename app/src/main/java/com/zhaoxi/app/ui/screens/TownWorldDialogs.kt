package com.zhaoxi.app.ui.screens
import com.zhaoxi.app.ui.components.AnimatedAppDialog

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material3.Slider
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import com.zhaoxi.app.town.RingTossEngine
import com.zhaoxi.app.town.StationStopLogic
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
/** 农场与谷仓统一面板（v2.21.0 重做）：菜畦护理（湿度/除草/品质）、谷仓仓库一键清仓、每日收购订单与农资。 */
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
    var mode by remember(initialMode) {
        mutableStateOf(when (initialMode) { "sell" -> "sell"; "orders" -> "orders"; else -> "plot" })
    }
    var selected by remember(initialPlot) { mutableIntStateOf(initialPlot.coerceIn(0, 11)) }
    var ver by remember { mutableIntStateOf(0) }
    var msg by remember { mutableStateOf("湿度保持在 20% 以上作物就全速生长；浇水 +1 护理、除草 +2 护理，护理分决定收获星级补贴。") }
    val ctx = LocalContext.current
    val pop = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    fun bump() { scope.launch { pop.snapTo(0.75f); pop.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 520f)) } }

    LaunchedEffect(Unit) { while (true) { delay(1000); farmStore.tick(); ver++ } }

    fun doHarvestOne(idx: Int): Int {
        val h = farmStore.harvestDetail(idx) ?: return 0
        agents.addItem(h.itemId, h.count)
        if (h.bonusCoins > 0) addCoins(h.bonusCoins)
        val nm = com.zhaoxi.app.town.itemOf(h.itemId)
        return 1
    }

    AnimatedAppDialog(onDismissRequest = onClose) {
        Column(
            Modifier.fillMaxWidth().heightIn(max = 680.dp).clip(RoundedCornerShape(26.dp)).background(Paper)
                .border(1.dp, Line, RoundedCornerShape(26.dp)).verticalScroll(rememberScrollState()).padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        when (mode) { "sell" -> "谷仓 · 农产品收购仓库"; "orders" -> "谷仓 · 每日订单与农资铺"; else -> "朝夕大农场 · 12 块生态田" },
                        fontFamily = Sans, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Ink
                    )
                    Text("🌱 种子 ${farmStore.state.seeds} 粒 · 规则固定透明，不靠随机碰运气", fontFamily = Sans, fontSize = 10.5.sp, color = Teal)
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(PaperDeep).padding(3.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("plot" to "🌾 菜畦护理", "sell" to "🏚 谷仓卖菜", "orders" to "📋 订单农资").forEach { (k, label) ->
                    val on = mode == k
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(11.dp)).background(if (on) InkSolid else androidx.compose.ui.graphics.Color.Transparent)
                            .clickable { mode = k; ver++ }.padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) { Text(label, fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (on) Lime else Ink) }
                }
            }
            Spacer(Modifier.height(10.dp))

            if (mode == "sell") {
                val sellItems = FARM_CROPS.map { it.itemId to it.price } + listOf("apple" to 4, "honey" to 12) + com.zhaoxi.app.town.FishingGame.SPECIES.map { it.itemId to it.price }
                val totalAll = sellItems.sumOf { (id, pr) -> agents.bagCount(id) * pr }
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (totalAll > 0) Lime else PaperDeep)
                        .clickable(enabled = totalAll > 0) {
                            var gained = 0
                            sellItems.forEach { (id, pr) ->
                                val have = agents.bagCount(id)
                                if (have > 0) { agents.addItem(id, -have); gained += have * pr }
                            }
                            addCoins(gained); ver++; onChanged()
                            msg = "💰 已一键卖出仓库全部农产品与鱼获，合计工分 +$gained！"
                            onBanner("谷仓清仓 · 工分 +$gained")
                            runCatching { com.zhaoxi.app.audio.Sfx.play(ctx, "coin") }
                        }.padding(vertical = 11.dp, horizontal = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(if (totalAll > 0) "一键卖出全部库存（共得 +$totalAll 工分）" else "背包里还没有可卖的农产品/鱼获", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (totalAll > 0) OnLime else InkSoft)
                }
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    sellItems.forEach { (id, price) ->
                        val item = com.zhaoxi.app.town.itemOf(id)
                        val have = agents.bagCount(id)
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(12.dp)).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("${item.glyph} ${item.zh}", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
                            Text("有 $have · 单价 $price", fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft)
                            Spacer(Modifier.width(6.dp))
                            Box(Modifier.clip(RoundedCornerShape(50)).background(if (have > 0) TealSoft else PaperDeep).clickable(enabled = have > 0) {
                                agents.addItem(id, -1); addCoins(price); ver++; onChanged(); msg = "卖出 1 份${item.zh}，工分 +$price"
                            }.padding(horizontal = 9.dp, vertical = 6.dp)) { Text("卖1", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = if (have > 0) Teal else InkFaint) }
                            Spacer(Modifier.width(4.dp))
                            Box(Modifier.clip(RoundedCornerShape(50)).background(if (have > 0) LimeSoft else PaperDeep).clickable(enabled = have > 0) {
                                agents.addItem(id, -have); addCoins(price * have); ver++; onChanged(); msg = "卖出全部${item.zh} ×$have，工分 +${price * have}"
                            }.padding(horizontal = 9.dp, vertical = 6.dp)) { Text("全卖", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = if (have > 0) Ink else InkFaint) }
                        }
                    }
                }
            } else if (mode == "orders") {
                val todayStr = java.time.LocalDate.now().toString()
                val orders = TownFarmLogic.dailyOrders(todayStr)
                val claimed = farmStore.claimedOrders(todayStr)
                Text("📋 今日谷仓收购订单（每天零点按日期更新 3 张，交够数量即领「货值 + 补贴」，比普通散卖更划算）", fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, color = InkSoft)
                Spacer(Modifier.height(6.dp))
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    orders.forEach { o ->
                        val done = o.index in claimed
                        val have = agents.bagCount(o.crop.itemId)
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(CardWhite).border(1.dp, if (done) Teal else Line, RoundedCornerShape(14.dp)).padding(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("${o.crop.glyph} ${o.crop.zh} 订单", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
                                Box(Modifier.clip(RoundedCornerShape(50)).background(if (done) PaperDeep else TealSoft).clickable(enabled = !done && have >= o.targetCount) {
                                    agents.addItem(o.crop.itemId, -o.targetCount)
                                    addCoins(o.totalReward)
                                    farmStore.markOrderClaimed(todayStr, o.index)
                                    ver++; onChanged()
                                    msg = "✅ 交付 ${o.crop.zh} ×${o.targetCount}：货值 ${o.baseValue} + 补贴 ${o.bonusCoins} = 工分 +${o.totalReward}！"
                                    onBanner("谷仓订单完成 · 工分 +${o.totalReward}")
                                    runCatching { com.zhaoxi.app.audio.Sfx.play(ctx, "coin") }
                                }.padding(horizontal = 10.dp, vertical = 6.dp)) {
                                    Text(if (done) "已交付" else "交付 +${o.totalReward}", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = if (done) InkFaint else Teal)
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "需求 ${o.targetCount} 份（背包现有 $have） · 货值 ${o.baseValue} + 订单补贴 ${o.bonusCoins}" + (if (!done && have < o.targetCount) " · 还差 ${o.targetCount - have} 份" else ""),
                                fontFamily = Sans, fontSize = 10.5.sp, color = if (!done && have < o.targetCount) Amber else InkSoft
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text("🌱 农资种子补给", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink)
                Spacer(Modifier.height(5.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(TealSoft).clickable {
                        if (farmStore.buySeeds(3, 3) { c -> spendCoins(c) }) { ver++; msg = "买到 3 粒通用种子（6 种作物任选下种）" } else msg = "工分不够：3 粒种子需 3 工分"
                    }.padding(10.dp), contentAlignment = Alignment.Center) { Text("🌱 3 粒种子 · 3 工分", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Ink) }
                    Box(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(PaperDeep).clickable {
                        if (farmStore.buySeeds(10, 8) { c -> spendCoins(c) }) { ver++; msg = "买到大包 10 粒种子" } else msg = "工分不够：10 粒种子需 8 工分"
                    }.padding(10.dp), contentAlignment = Alignment.Center) { Text("大包 10 粒 · 8 工分", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Ink) }
                }
                Spacer(Modifier.height(8.dp))
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(PaperDeep).padding(10.dp)) {
                    Text("农场成长规则表（固定算法，无隐藏随机）", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Teal)
                    Text(
                        "1. 浇水一次补满湿度 100%，8 秒冷却；有效湿润约 5 分钟，湿度 ≥20% 全速成长（约 2.8 分钟成熟），不足 20% 慢速成长。\n2. 种下约 35 秒后出现杂草，清除后约 45 秒再生；除草不卡生长，还给 +2 护理分与少量助长。\n3. 护理分 = 浇水次数×1 + 除草次数×2 + 施肥次数×1；≥4 分为 2 星、≥8 分为 3 星。\n4. 每块地产量固定为 3 或 4（同地同作物永远不变）；收获自动留种 +2，星级补贴当场发工分。",
                        fontFamily = Sans, fontSize = 10.sp, lineHeight = 15.sp, color = InkSoft
                    )
                }
            } else {
                val now = System.currentTimeMillis()
                val plots = remember(ver, now / 1000L) { farmStore.state.plots.map { TownFarmLogic.settle(it, now) } }
                for (row in 0 until 3) {
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        for (col in 0 until 4) {
                            val idx = row * 4 + col
                            val p = plots[idx]; val st = TownFarmLogic.stageOf(p, now); val on = idx == selected
                            Box(
                                Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (on) LimeSoft else CardWhite)
                                    .border(1.2.dp, if (on) Teal else if (p.weeds) Amber else Line, RoundedCornerShape(12.dp)).clickable { selected = idx }
                                    .padding(vertical = 6.dp), contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(if (st < 0) "🟫" else farmCropOf(p.cropId).glyph + (if (p.weeds) "🌿" else ""), fontFamily = Sans, fontSize = 15.sp, maxLines = 1)
                                    Text("#${idx + 1} " + if (st < 0) "空" else if (st == 4) "可收" else "阶$st", fontFamily = Sans, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = if (st == 4) Teal else InkSoft)
                                    if (st >= 0) Text("💧${p.moisture.toInt()}%", fontFamily = Sans, fontSize = 8.5.sp, color = if (p.moisture >= 20f) Teal else Amber)
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                val p = plots[selected]; val st = TownFarmLogic.stageOf(p, now); val crop = p.cropId.takeIf { it.isNotBlank() }?.let { farmCropOf(it) }
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(18.dp)).padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(crop?.glyph ?: "🟫", fontFamily = Sans, fontSize = 40.sp, modifier = Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value })
                    Spacer(Modifier.height(4.dp))
                    Text(
                        if (st < 0) "第 ${selected + 1} 号空菜畦 · 松好土等你下种"
                        else "${crop?.zh} · 阶段 $st/4（护理 ${p.careScore} 分 · 预计 ${TownFarmLogic.qualityStars(p.careScore)} 星）",
                        fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Ink
                    )
                    Spacer(Modifier.height(6.dp))
                    Text("湿度 ${p.moisture.toInt()}%" + if (p.moisture < 20f && st >= 0) "（偏干，浇一瓢恢复全速）" else "（湿润充足）", fontFamily = Sans, fontSize = 10.sp, color = if (p.moisture >= 20f) Teal else Amber, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(3.dp))
                    Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)).background(PaperDeep)) {
                        Box(Modifier.fillMaxWidth((p.moisture / 100f).coerceIn(0f, 1f)).height(6.dp).clip(RoundedCornerShape(50)).background(Teal))
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("成长进度 ${(p.growth / 4f * 100).toInt()}%" + (if (p.weeds) " · 🌿 长草了，除草 +2 护理分！" else ""), fontFamily = Sans, fontSize = 10.sp, color = InkSoft, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(3.dp))
                    Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)).background(PaperDeep)) {
                        Box(Modifier.fillMaxWidth((p.growth / 4f).coerceIn(0f, 1f)).height(6.dp).clip(RoundedCornerShape(50)).background(androidx.compose.ui.graphics.Color(0xFF57B85E)))
                    }
                    Spacer(Modifier.height(8.dp))
                    if (st < 0) {
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FARM_CROPS.forEach { c ->
                                Box(Modifier.clip(RoundedCornerShape(14.dp)).background(if (farmStore.state.seeds > 0) TealSoft else PaperDeep).clickable {
                                    if (farmStore.plant(selected, c.id)) { ver++; bump(); onChanged(); msg = "种下了${c.zh}，点「浇水」让它破土出芽！" } else msg = "种子不够啦：收获每批留种 2 粒，或去「订单农资」买种子"
                                }.padding(horizontal = 10.dp, vertical = 8.dp)) {
                                    Text("${c.glyph} ${c.zh}", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Ink)
                                }
                            }
                        }
                    } else {
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(Modifier.clip(RoundedCornerShape(50)).background(Teal).clickable {
                                if (farmStore.water(selected)) { ver++; bump(); onChanged(); runCatching { com.zhaoxi.app.audio.Sfx.play(ctx, "ok") }; msg = "💧 浇水成功：湿度补满 100%，护理分 +1！" }
                                else msg = "这块地刚浇过（8 秒冷却），土还湿着不用急着浇"
                            }.padding(horizontal = 12.dp, vertical = 8.dp)) { Text("💧 浇水", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = androidx.compose.ui.graphics.Color.White) }
                            Box(Modifier.clip(RoundedCornerShape(50)).background(if (p.weeds) AmberSoft else PaperDeep).clickable(enabled = p.weeds) {
                                if (farmStore.clearWeed(selected)) { ver++; bump(); onChanged(); msg = "🌿 除草干净！护理分 +2，成长略加快" }
                            }.padding(horizontal = 12.dp, vertical = 8.dp)) { Text(if (p.weeds) "🌿 除草 +2分" else "无杂草", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (p.weeds) Ink else InkFaint) }
                            if (st < 4) {
                                Box(Modifier.clip(RoundedCornerShape(50)).background(AmberSoft).clickable {
                                    if (spendCoins(2)) { farmStore.fertilize(selected); ver++; bump(); onChanged(); msg = "✨ 有机肥生效：成长 +1.5、护理 +1（花 2 工分）" } else msg = "施肥需要 2 工分"
                                }.padding(horizontal = 12.dp, vertical = 8.dp)) { Text("✨ 施肥 2分", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Ink) }
                            }
                            if (st == 4) {
                                Box(Modifier.clip(RoundedCornerShape(50)).background(Lime).clickable {
                                    val h = farmStore.harvestDetail(selected)
                                    if (h != null) {
                                        agents.addItem(h.itemId, h.count)
                                        if (h.bonusCoins > 0) addCoins(h.bonusCoins)
                                        ver++; bump(); onChanged()
                                        runCatching { com.zhaoxi.app.audio.Sfx.play(ctx, "coin") }
                                        val nm = com.zhaoxi.app.town.itemOf(h.itemId)
                                        msg = "🧺 收获 ${nm.zh} ×${h.count}（${h.stars} 星品质）进背包，留种 +2" + (if (h.bonusCoins > 0) "，精品补贴工分 +${h.bonusCoins}" else "")
                                        onBanner("农场丰收 · ${nm.zh} +${h.count}")
                                    }
                                }.padding(horizontal = 12.dp, vertical = 8.dp)) { Text("🧺 收获", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = OnLime) }
                            }
                            Box(Modifier.clip(RoundedCornerShape(50)).background(PaperDeep).clickable { farmStore.clear(selected); ver++; msg = "已铲空这块地，可换种别的作物" }.padding(horizontal = 10.dp, vertical = 8.dp)) { Text("铲掉", fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft) }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(TealSoft).clickable {
                        val n = farmStore.waterAll(); ver++; onChanged()
                        msg = if (n > 0) "💧 已给 $n 块地统一浇透水，湿度全部补满！" else "所有在种地块土还湿着或空地未种，无需重复浇水"
                    }.padding(vertical = 9.dp, horizontal = 4.dp), contentAlignment = Alignment.Center) { Text("💧 全场浇水", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.TealStrong) }
                    Box(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(AmberSoft).clickable {
                        val n = farmStore.clearAllWeeds(); ver++; onChanged()
                        msg = if (n > 0) "🌿 一次清除 $n 块地的杂草，护理分大丰收！" else "地里现在没有杂草，很干净"
                    }.padding(vertical = 9.dp, horizontal = 4.dp), contentAlignment = Alignment.Center) { Text("🌿 全场除草", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Ink) }
                    Box(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(Lime).clickable {
                        var itemsGot = 0; var bonusGot = 0
                        for (i in 0 until 12) {
                            val h = farmStore.harvestDetail(i)
                            if (h != null) { agents.addItem(h.itemId, h.count); itemsGot += h.count; bonusGot += h.bonusCoins }
                        }
                        if (bonusGot > 0) addCoins(bonusGot)
                        ver++; onChanged()
                        msg = if (itemsGot > 0) "🧺 一键收下全部成熟菜：共 $itemsGot 份进背包" + (if (bonusGot > 0) "，星级补贴 +$bonusGot 工分" else "") else "还没有熟透的作物，看看成长条或浇水加速"
                    }.padding(vertical = 9.dp, horizontal = 4.dp), contentAlignment = Alignment.Center) { Text("🧺 全收熟菜", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = OnLime) }
                }
            }

            if (msg.isNotBlank()) { Spacer(Modifier.height(8.dp)); Text(msg, fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, color = Teal) }
            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(InkSolid).clickable(onClick = onClose).padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                Text("回到小镇农场", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Lime)
            }
        }
    }
}

/** 套圈小游戏 v2.21.0：点画面任意奖品直接朝它扔 + 滑杆微调 + 大按钮，外框可滚动保证横屏/小屏按钮永不被挤出屏幕。 */
@Composable
fun RingTossDialog(addCoins: (Int) -> Unit, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("zhaoxi_ring_toss", android.content.Context.MODE_PRIVATE) }
    val todayIso = java.time.LocalDate.now().toString()
    fun dailyCoins(): Int = if (prefs.getString("date", "") == todayIso) prefs.getInt("coins", 0) else 0

    var session by remember { mutableStateOf(RingTossEngine.ThrowSession()) }
    var aimX by remember { mutableFloatStateOf(0.51f) }
    var msg by remember { mutableStateOf("点一下画面里想要的奖品就直接扔过去；也可滑杆瞄准后点「扔圈」。") }
    var landedRing by remember { mutableStateOf<Pair<Float, String?>?>(null) }
    var wonLog by remember { mutableStateOf(listOf<String>()) }
    val flyP = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()

    fun throwRingAt(target: Float) {
        val cleanTarget = RingTossEngine.clampAim(target)
        aimX = cleanTarget
        val (started, ok) = session.beginThrow()
        if (!ok) {
            if (!session.flying && session.throwsLeft <= 0) {
                session = session.restart()
                throwRingAt(target)
            }
            return
        }
        session = started
        landedRing = null
        val hitCandidate = RingTossEngine.judgeLanding(cleanTarget, session.wonIds)
        val landYFrac = hitCandidate?.let { RingTossEngine.prizeGroundYFrac(it) } ?: RingTossEngine.prizeGroundYFrac(RingTossEngine.prizes[3])
        scope.launch {
            flyP.snapTo(0f)
            flyP.animateTo(1f, tween(durationMillis = RingTossEngine.FLIGHT_DURATION_MS.toInt()))
            val (settled, res) = session.settleLanding(cleanTarget, dailyCoins())
            session = settled
            val hitPrize = res.prize
            landedRing = cleanTarget to hitPrize?.id
            runCatching { com.zhaoxi.app.audio.Sfx.play(ctx, if (hitPrize != null) "coin" else "ok") }
            if (hitPrize != null) {
                if (res.coinsGiven > 0) {
                    addCoins(res.coinsGiven)
                    val nextDaily = (dailyCoins() + res.coinsGiven).coerceAtMost(RingTossEngine.DAILY_COIN_CAP)
                    prefs.edit().putString("date", todayIso).putInt("coins", nextDaily).apply()
                }
                wonLog = listOf("${hitPrize.emoji}${hitPrize.name}") + wonLog
                msg = "🎯 套中「${hitPrize.name}」抱走啦！" + (if (res.coinsGiven > 0) " 工分 +${res.coinsGiven}" else "（今日套圈工分已满 ${RingTossEngine.DAILY_COIN_CAP}，奖品照拿）")
            } else {
                msg = "圈落在两桩之间的空地上了：对准奖品身上的位置再点一下试试！"
            }
        }
    }

    AnimatedAppDialog(onDismissRequest = { if (!session.flying) onClose() }, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.fillMaxWidth(0.94f).heightIn(max = 660.dp).clip(RoundedCornerShape(24.dp)).background(CardWhite)
                .border(1.dp, Line, RoundedCornerShape(24.dp)).verticalScroll(rememberScrollState()).padding(14.dp)
        ) {
            Text("⭕ 广场套圈摊 · 手准就能中", fontFamily = Display, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Ink)
            Text(
                "剩 ${session.throwsLeft} / ${RingTossEngine.THROWS_PER_ROUND} 圈 · 本局已抱走 ${session.wonIds.size} 件 · 今日套圈工分 ${dailyCoins()}/${RingTossEngine.DAILY_COIN_CAP}",
                fontFamily = Sans, fontSize = 11.sp, color = InkSoft
            )
            Spacer(Modifier.height(6.dp))

            val wonSet = session.wonIds
            val flyingNow = session.flying
            val lastRing = landedRing
            val aimNow = aimX
            val pNow = flyP.value
            Canvas(
                Modifier.fillMaxWidth().height(186.dp).clip(RoundedCornerShape(18.dp))
                    .pointerInput(Unit) {
                        detectTapGestures { off ->
                            if (!session.flying) throwRingAt(off.x / size.width)
                        }
                    }
                    .pointerInput(Unit) {
                        detectDragGestures { change, _ ->
                            if (!session.flying) aimX = RingTossEngine.clampAim(change.position.x / size.width)
                        }
                    }
            ) {
                val w = size.width; val h = size.height
                val u: Float = size.width / 330f
                drawRect(Brush.verticalGradient(listOf(Color(0xFFBFE8F5), Color(0xFFEFF7E8))))
                drawRect(Color(0xFFA9D18E), topLeft = Offset(0f, h * 0.44f), size = Size(w, h * 0.56f))
                val leftPole = w * 0.06f; val rightPole = w * 0.94f
                drawRect(Color(0xFF8A5A34), Offset(leftPole - 4 * u, h * 0.06f), Size(7 * u, h * 0.82f))
                drawRect(Color(0xFF9C6B3C), Offset(leftPole - 8 * u, h * 0.44f), Size(rightPole - leftPole + 16 * u, 4 * u))
                val stripes = 12
                val awnW = (rightPole - leftPole + 24 * u) / stripes
                for (k in 0 until stripes) {
                    drawRect(if (k % 2 == 0) Color(0xFFE34D4D) else Color(0xFFFFF6E8), Offset(leftPole - 12 * u + k * awnW, h * 0.03f), Size(awnW + 0.5f, h * 0.12f))
                    drawCircle(if (k % 2 == 0) Color(0xFFE34D4D) else Color(0xFFFFF6E8), awnW / 2f, Offset(leftPole - 12 * u + k * awnW + awnW / 2f, h * 0.15f))
                }
                drawRect(Color(0xFF7C4F2B), Offset(w * 0.08f, h * 0.52f), Size(w * 0.84f, 5 * u))
                drawRect(Color(0xFF7C4F2B), Offset(w * 0.08f, h * 0.74f), Size(w * 0.84f, 5 * u))

                for (pr in RingTossEngine.prizes) {
                    val px = pr.xFrac * w
                    val py = RingTossEngine.prizeGroundYFrac(pr) * h
                    drawPrizeOnShelf(px, py, pr, if (pr.id in wonSet) 0.26f else 1f, pr.id == "pinwheel")
                    // 在奖品下方画一个小瞄准点，告诉玩家点哪、往哪扔
                    drawCircle(Color(0x99FFFFFF), 2.4f * u, Offset(px, py - 18f * u))
                }

                val startX = w * 0.5f; val startY = h * 0.95f
                if (!flyingNow) {
                    val landY = (RingTossEngine.prizes.filter { it.id !in wonSet }.minByOrNull { kotlin.math.abs(it.xFrac - aimNow) }?.let { RingTossEngine.prizeGroundYFrac(it) } ?: 0.74f) * h
                    for (s in 0..10 step 2) {
                        val pt = RingTossEngine.arcPoint(s.toFloat() / 10, startX, startY, aimNow * w, landY, h * 0.24f)
                        drawCircle(Color(0x99E8563F), 1.8f * u, Offset(pt.first, pt.second))
                    }
                    drawOval(Color(0x66E8563F), Offset(aimNow * w - 15 * u, landY - 4 * u), Size(30 * u, 10 * u), style = androidx.compose.ui.graphics.drawscope.Stroke(1.6f * u))
                    drawOval(Color(0xFFE8563F), Offset(startX - 14 * u, startY - 5 * u), Size(28 * u, 8 * u), style = androidx.compose.ui.graphics.drawscope.Stroke(3 * u))
                }

                // 已落地的圈套在对应奖品脖子上
                if (!flyingNow && lastRing != null) {
                    val hitId = lastRing.second
                    if (hitId != null) {
                        val pr = RingTossEngine.prizes.firstOrNull { it.id == hitId }
                        if (pr != null) {
                            val gx = pr.xFrac * w; val gy = RingTossEngine.prizeGroundYFrac(pr) * h
                            drawOval(Color(0xFFFF5722), Offset(gx - 14 * u, gy - 18 * u), Size(28 * u, 10 * u), style = androidx.compose.ui.graphics.drawscope.Stroke(3.4f * u))
                            drawOval(Color(0xAAFFFFFF), Offset(gx - 10 * u, gy - 16 * u), Size(20 * u, 5 * u), style = androidx.compose.ui.graphics.drawscope.Stroke(1.2f * u))
                        }
                    } else {
                        drawOval(Color(0xFFE8563F), Offset(lastRing.first * w - 14 * u, h * 0.86f), Size(28 * u, 8 * u), style = androidx.compose.ui.graphics.drawscope.Stroke(3 * u))
                    }
                }

                if (flyingNow) {
                    val landY = (RingTossEngine.prizes.filter { it.id !in wonSet }.minByOrNull { kotlin.math.abs(it.xFrac - aimNow) }?.let { RingTossEngine.prizeGroundYFrac(it) } ?: 0.74f) * h
                    val pt = RingTossEngine.arcPoint(pNow, startX, startY, aimNow * w, landY, h * 0.26f)
                    val rx = (14 + (1f - pNow) * 3f) * u
                    val ry = (5.5f + (1f - pNow) * 1.5f) * u
                    drawOval(Color(0xFFE8563F), Offset(pt.first - rx, pt.second - ry), Size(rx * 2, ry * 2), style = androidx.compose.ui.graphics.drawscope.Stroke(3.2f * u))
                    drawOval(Color(0x99FFFFFF), Offset(pt.first - rx * 0.78f, pt.second - ry * 0.78f), Size(rx * 1.56f, ry * 1.56f), style = androidx.compose.ui.graphics.drawscope.Stroke(1.1f * u))
                }
            }

            Spacer(Modifier.height(4.dp))
            Text("👆 直接点画面里的奖品就能扔出去；拖动画面或下方滑杆可微调落点。", fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("微调", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Teal, modifier = Modifier.padding(end = 6.dp))
                Slider(value = aimX, onValueChange = { if (!session.flying) aimX = RingTossEngine.clampAim(it) }, valueRange = 0.08f..0.92f, modifier = Modifier.weight(1f))
            }
            Text(msg, fontFamily = Sans, fontSize = 11.5.sp, lineHeight = 16.sp, color = Teal, fontWeight = FontWeight.Bold)
            if (wonLog.isNotEmpty()) Text("已抱走：" + wonLog.take(6).joinToString(" · "), fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val label = when {
                    session.flying -> "圈飞行中…"
                    session.throwsLeft <= 0 -> "再来一轮（补满 5 圈）"
                    else -> "扔圈！（剩 ${session.throwsLeft} 圈）"
                }
                PressBox(
                    onClick = {
                        if (session.canRestart()) {
                            session = session.restart(); landedRing = null; msg = "新一轮 5 圈已摆好，点奖品直接开扔！"
                        } else throwRingAt(aimX)
                    },
                    enabled = !session.flying,
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(50)).background(if (session.flying) PaperDeep else Lime).padding(vertical = 13.dp)
                ) { Text(label, fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (session.flying) InkSoft else OnLime) }
                PressBox(onClick = onClose, modifier = Modifier.clip(RoundedCornerShape(50)).background(PaperDeep).padding(horizontal = 16.dp, vertical = 13.dp)) {
                    Text("离开", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = InkSoft)
                }
            }
        }
    }
}

private fun Modifier.graphicsLayerScale(s: Float): Modifier = this.graphicsLayer { scaleX = s; scaleY = s }

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawPrizeOnShelf(
    px: Float, py: Float, pr: RingTossEngine.Prize, alpha: Float, isPinwheel: Boolean
) {
    val u: Float = size.width / 330f
    val col = Color(pr.colorHex).copy(alpha = alpha)
    // 底座影子
    drawOval(Color(0x33000000).copy(alpha = alpha), Offset(px - 11 * u, py - 3 * u), Size(22 * u, 6 * u))
    when (pr.id) {
        "crystal_ball" -> {
            drawRect(Color(0xFF8D6E63).copy(alpha = alpha), Offset(px - 8 * u, py - 5 * u), Size(16 * u, 5 * u))
            drawCircle(col, 11 * u, Offset(px, py - 15 * u))
            drawCircle(Color(0xBBFFFFFF).copy(alpha = alpha), 3.5f * u, Offset(px - 4 * u, py - 19 * u))
        }
        "music_box" -> {
            drawRoundRect(col, Offset(px - 11 * u, py - 16 * u), Size(22 * u, 16 * u), androidx.compose.ui.geometry.CornerRadius(3 * u, 3 * u))
            drawRect(Color(0xFFFFD54F).copy(alpha = alpha), Offset(px - 11 * u, py - 13 * u), Size(22 * u, 2.5f * u))
            drawRect(Color(0xFFFFD54F).copy(alpha = alpha), Offset(px + 11 * u, py - 10 * u), Size(5 * u, 2 * u))
        }
        "koi_plush" -> {
            drawOval(col, Offset(px - 9 * u, py - 23 * u), Size(18 * u, 21 * u))
            drawOval(Color(0xEEFFFFFF).copy(alpha = alpha), Offset(px - 5 * u, py - 18 * u), Size(10 * u, 12 * u))
            drawContext.canvas.nativeCanvas.let { c ->
                val paint = android.graphics.Paint().apply { color = col.toArgb(); isAntiAlias = true }
                val pth = android.graphics.Path().apply {
                    moveTo(px - 6 * u, py - 4 * u); lineTo(px, py - 11 * u); lineTo(px + 6 * u, py - 4 * u); close()
                }
                c.drawPath(pth, paint)
            }
        }
        "plant" -> {
            drawRect(Color(0xFFD9774B).copy(alpha = alpha), Offset(px - 7 * u, py - 11 * u), Size(14 * u, 11 * u))
            drawCircle(Color(0xFF43A047).copy(alpha = alpha), 7.5f * u, Offset(px, py - 16 * u))
            drawCircle(Color(0xFF66BB6A).copy(alpha = alpha), 6 * u, Offset(px - 5 * u, py - 13 * u))
            drawCircle(Color(0xFF66BB6A).copy(alpha = alpha), 6 * u, Offset(px + 5 * u, py - 13 * u))
        }
        "pinwheel" -> {
            drawRect(Color(0xFFBCAAA4).copy(alpha = alpha), Offset(px - 1 * u, py - 22 * u), Size(2 * u, 22 * u))
            val cy = py - 21 * u
            val cols = listOf(0xFFFF5252, 0xFFFFD740, 0xFF40C4FF, 0xFF69F0AE)
            for (k in 0..3) {
                val a = k * (Math.PI.toFloat() / 2f) + 0.5f
                drawCircle(Color(cols[k]).copy(alpha = alpha), 5 * u, Offset(px + kotlin.math.cos(a) * 6 * u, cy + kotlin.math.sin(a) * 6 * u))
            }
            drawCircle(Color(0xFFFFFFFF).copy(alpha = alpha), 2.2f * u, Offset(px, cy))
        }
        else -> { // cat_cup
            drawRoundRect(col, Offset(px - 8 * u, py - 14 * u), Size(16 * u, 14 * u), androidx.compose.ui.geometry.CornerRadius(4 * u, 4 * u))
            drawContext.canvas.nativeCanvas.let { c ->
                val paint = android.graphics.Paint().apply { color = col.toArgb(); isAntiAlias = true }
                for (dir in listOf(-1f, 1f)) {
                    val pth = android.graphics.Path().apply {
                        moveTo(px + dir * 3 * u, py - 14 * u)
                        lineTo(px + dir * 7 * u, py - 19 * u)
                        lineTo(px + dir * 8 * u, py - 14 * u)
                        close()
                    }
                    c.drawPath(pth, paint)
                }
            }
            drawCircle(Color(0xFF3B2A22).copy(alpha = alpha), 1.2f * u, Offset(px - 3.5f * u, py - 8 * u))
            drawCircle(Color(0xFF3B2A22).copy(alpha = alpha), 1.2f * u, Offset(px + 3.5f * u, py - 8 * u))
        }
    }
}

/** 火车站 v2.21.0：今日真实车次时刻牌（关联行程进程） + 「准点进站停车」小游戏（替代原先花钱买明信片的倒赚收集）。 */
@Composable
fun StationTravelDialog(
    spendCoins: (Int) -> Boolean,
    addCoins: (Int) -> Unit,
    onOpenTrip: () -> Unit,
    onClose: () -> Unit,
    tasks: List<com.zhaoxi.app.data.TaskItem> = emptyList(),
    onOpenImmersive: (com.zhaoxi.app.town.ImmersiveSceneSpec.Kind, String, String?) -> Unit = { _, _, _ -> }
) {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("zhaoxi_station_game", android.content.Context.MODE_PRIVATE) }
    val todayIso = java.time.LocalDate.now().toString()
    fun dailyCoins(): Int = prefs.getInt("coins_$todayIso", 0)

    var ver by remember { mutableIntStateOf(0) }
    var moving by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf("点「发车进站」后，车头一开进绿色框就按「刹车停站」。越靠近中心站牌星越多！") }
    var lastStars by remember { mutableIntStateOf(-1) }
    var lastHeadX by remember { mutableStateOf<Float?>(null) }

    // 高频帧坐标只在 Canvas 绘制里读取，避免 60fps 重组整弹窗
    val headState = remember { androidx.compose.runtime.mutableFloatStateOf(-0.25f) }

    LaunchedEffect(moving) {
        if (!moving) return@LaunchedEffect
        var lastNanos = System.nanoTime()
        while (moving) {
            delay(16)
            val now = System.nanoTime()
            val dt = ((now - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
            lastNanos = now
            headState.floatValue += dt * 0.24f // 约 4.5 秒穿过站台，反应时间充足
            if (headState.floatValue > 1.06f) {
                moving = false
                val r = StationStopLogic.evaluateStop(1.0f, dailyCoins())
                lastStars = r.stars; lastHeadX = r.headFrac
                msg = "🚂 ${r.title}：${r.detail}"
            }
        }
    }

    fun brakeNow() {
        if (!moving) return
        moving = false
        val r = StationStopLogic.evaluateStop(headState.floatValue, dailyCoins())
        lastStars = r.stars; lastHeadX = r.headFrac
        if (r.coinsGiven > 0) addCoins(r.coinsGiven)
        prefs.edit().putInt("coins_$todayIso", (dailyCoins() + r.coinsGiven).coerceAtMost(StationStopLogic.DAILY_COIN_CAP)).apply()
        ver++
        runCatching { com.zhaoxi.app.audio.Sfx.play(ctx, if (r.stars >= 2) "coin" else "ok") }
        msg = "🚂 ${r.title}：" + if (r.stars > 0) "偏差 ${"%.1f".format(r.deviationMeters)} 米 · 得 ${r.stars} 星 · 工分 +${r.coinsGiven}" else r.detail
    }

    val nowHm = java.time.LocalTime.now()
    val todayTrips = tasks.filter {
        it.date == todayIso && !it.source.startsWith("travel_prep:") &&
            (it.type == com.zhaoxi.app.data.TaskType.TRIP || it.type == com.zhaoxi.app.data.TaskType.COMMUTE ||
             com.zhaoxi.app.town.ImmersiveSceneSpec.isTrainHint("${it.title} ${it.place} ${it.note}") ||
             com.zhaoxi.app.town.ImmersiveSceneSpec.isFlightHint("${it.title} ${it.place} ${it.note}"))
    }.sortedBy { it.time ?: "99:99" }.take(4)

    AnimatedAppDialog(onDismissRequest = onClose, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.fillMaxWidth(0.94f).heightIn(max = 680.dp).clip(RoundedCornerShape(26.dp)).background(CardWhite)
                .border(1.dp, Line, RoundedCornerShape(26.dp)).verticalScroll(rememberScrollState()).padding(16.dp)
        ) {
            Text("🚉 朝夕火车站 · 准点站台", fontFamily = Display, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Ink)
            Text("列车时刻与现实昼夜同步；下头小游戏不用买票、不靠抽卡集卡，练你的预判手感。", fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, color = InkSoft)
            Spacer(Modifier.height(10.dp))

            if (todayTrips.isNotEmpty()) {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(TealSoft).padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("📋 你今天的行程 / 车次", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.TealStrong)
                    todayTrips.forEach { t ->
                        val en = com.zhaoxi.app.data.ProcessSchedule.endDateTime(t)?.toLocalTime()
                        val st = t.localTime()
                        val phaseText = when {
                            st != null && nowHm.isBefore(st) -> "候车中（${t.time} 开始）"
                            st != null && en != null && nowHm.isBefore(en) -> "行程进行中（到 $en 自动结束）"
                            t.done -> "已结束"
                            else -> "今日时段已过"
                        }
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(t.title, fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink, maxLines = 1)
                                Text("从 ${t.time ?: "待定"} 到 ${com.zhaoxi.app.data.ProcessSchedule.endShortLabel(t) ?: "待定"} · $phaseText", fontFamily = Sans, fontSize = 10.sp, color = InkSoft)
                            }
                            Box(
                                Modifier.clip(RoundedCornerShape(50)).background(CardWhite).clickable {
                                    val k = com.zhaoxi.app.town.ImmersiveSceneSpec.kindForTask(t)
                                    onClose()
                                    onOpenImmersive(k, t.title, t.time)
                                }.padding(horizontal = 10.dp, vertical = 6.dp)
                            ) { Text("看实时窗外", fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Teal) }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }

            Text("🎯 站台小游戏 · 准点进站停车", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink)
            Text("规则：车头前那道竖线就是判定点。让它停进绿色框中心，偏差 ≤0.8 米 3 星 +10、≤2.4 米 2 星 +6、≤4.8 米 1 星 +3；每日最多 +${StationStopLogic.DAILY_COIN_CAP}（今日已得 ${run { ver; dailyCoins() }}）。", fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, color = InkSoft)
            Spacer(Modifier.height(8.dp))

            val isNight = nowHm.hour >= 19 || nowHm.hour < 6
            val headNow = headState.floatValue
            Canvas(
                Modifier.fillMaxWidth().height(142.dp).clip(RoundedCornerShape(16.dp)).pointerInput(Unit) {
                    detectTapGestures { if (moving) brakeNow() }
                }
            ) {
                val w = size.width; val h = size.height
                // 背景按现实昼夜配色
                drawRect(Brush.verticalGradient(if (isNight) listOf(Color(0xFF132238), Color(0xFF2A3B5C)) else listOf(Color(0xFF9AD2F5), Color(0xFFE8F6FF))))
                // 站台地面与雨棚柱
                drawRect(Color(0xFFCFD8DC), Offset(0f, h * 0.72f), Size(w, h * 0.28f))
                drawRect(Color(0xFF78909C), Offset(0f, h * 0.72f), Size(w, 4.dp.toPx()))

                val targetX = w * StationStopLogic.TARGET_CENTER
                // 绿框（1 星半径 4.8m / 120m = 0.04 宽比例），内嵌 2 星区与 3 星中线
                val zoneHalf = w * 0.04f
                drawRect(Color(0x884CAF50), Offset(targetX - zoneHalf, h * 0.08f), Size(zoneHalf * 2, h * 0.66f))
                drawRect(Color(0xAA81C784), Offset(targetX - zoneHalf * 0.5f, h * 0.08f), Size(zoneHalf, h * 0.66f))
                drawLine(Color(0xFFFFEB3B), Offset(targetX, h * 0.08f), Offset(targetX, h * 0.74f), 2.5.dp.toPx())
                drawContext.canvas.nativeCanvas.drawText(
                    "准点框", targetX, h * 0.06f + 10.dp.toPx(),
                    android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF1B5E20.toInt(); textSize = 10.dp.toPx(); textAlign = android.graphics.Paint.Align.CENTER; isFakeBoldText = true }
                )

                // 火车：车头右端在 headNow * w，三段车身向左排
                val hx = headNow * w
                val carW = 38.dp.toPx(); val carH = 34.dp.toPx(); val baseY = h * 0.70f
                // 3 节车厢在车头左侧
                for (c in 2 downTo 0) {
                    val left = hx - (c + 1) * carW - c * 3.dp.toPx()
                    val bodyCol = if (c == 0) Color(0xFF1E88A8) else Color(0xFF2F8F83)
                    drawRoundRect(bodyCol, Offset(left, baseY - carH), Size(carW, carH), androidx.compose.ui.geometry.CornerRadius(6.dp.toPx()))
                    for (win in 0..2) {
                        drawRect(if (isNight) Color(0xFFFFE082) else Color(0xFFDDF4FA), Offset(left + (5 + win * 11).dp.toPx(), baseY - carH + 7.dp.toPx()), Size(8.dp.toPx(), 9.dp.toPx()))
                    }
                    drawCircle(Color(0xFF263238), 4.5.dp.toPx(), Offset(left + 9.dp.toPx(), baseY))
                    drawCircle(Color(0xFF263238), 4.5.dp.toPx(), Offset(left + carW - 9.dp.toPx(), baseY))
                }
                // 车头判定点红竖线
                drawLine(Color(0xFFFF5252), Offset(hx, baseY - carH - 6.dp.toPx()), Offset(hx, baseY + 6.dp.toPx()), 2.5.dp.toPx())

                // 站牌与值班员
                drawRect(Color(0xFF5D4037), Offset(w - 40.dp.toPx(), h * 0.42f), Size(2.5.dp.toPx(), h * 0.30f))
                drawRoundRect(Color(0xFF1E88A8), Offset(w - 54.dp.toPx(), h * 0.34f), Size(30.dp.toPx(), 16.dp.toPx()), androidx.compose.ui.geometry.CornerRadius(4.dp.toPx()))
            }

            Spacer(Modifier.height(8.dp))
            Text(msg, fontFamily = Sans, fontSize = 11.5.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, color = if (lastStars >= 2) Teal else Ink)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(50)).background(if (moving) PaperDeep else InkSolid)
                        .clickable(enabled = !moving) {
                            headState.floatValue = -0.22f; lastStars = -1; lastHeadX = null; msg = "列车进站中……车头红竖线开进绿框就按刹车！"
                            moving = true
                        }.padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) { Text(if (moving) "列车进站中…" else "🚂 发车进站", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (moving) InkSoft else Lime) }
                Box(
                    Modifier.weight(1.2f).heightIn(min = 48.dp).clip(RoundedCornerShape(50)).background(if (moving) Lime else PaperDeep)
                        .clickable(enabled = moving) { brakeNow() }.padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) { Text("🛑 刹车停站！", fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = if (moving) OnLime else InkSoft) }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f).clip(RoundedCornerShape(50)).background(TealSoft).clickable { onClose(); onOpenTrip() }.padding(vertical = 9.dp), contentAlignment = Alignment.Center) {
                    Text("🧭 排一段真实出行", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.TealStrong)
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
                        Text("田婶小贴士：种子不用花钱买也能循环——每收一茬自动留 2 粒种；浇水不但加速，当下就能看到芽蹿出来。", fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 16.sp, color = com.zhaoxi.app.ui.theme.OnLime)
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
                        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(TealSoft).clickable { addBagItem("flower", 1); msg = "送你一朵刚剪的小野花！放在家里或者送朋友都香香的。" }.padding(11.dp), contentAlignment = Alignment.Center) { Text("💐 收下小鹿送的一朵花", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.TealStrong) }
                    }
                    "station" -> {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            Box(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(LimeSoft).clickable { onClose(); onOpenStation() }.padding(11.dp), contentAlignment = Alignment.Center) { Text("🎫 旅行明信片", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Ink) }
                            Box(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(TealSoft).clickable { onClose(); onOpenTrip() }.padding(11.dp), contentAlignment = Alignment.Center) { Text("🧭 通勤规划", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.TealStrong) }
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
