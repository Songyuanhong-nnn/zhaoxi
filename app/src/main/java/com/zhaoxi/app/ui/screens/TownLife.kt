package com.zhaoxi.app.ui.screens
import com.zhaoxi.app.ui.components.AnimatedAppDialog

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.Icon
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.zhaoxi.app.state.ZhaoxiState
import com.zhaoxi.app.town.AgentLine
import com.zhaoxi.app.town.TownAgents
import com.zhaoxi.app.town.affinityLevel
import com.zhaoxi.app.town.affinityLevelName
import com.zhaoxi.app.ui.AppLang
import com.zhaoxi.app.ui.components.PressBox
import com.zhaoxi.app.ui.components.Text
import com.zhaoxi.app.ui.theme.CardWhite
import com.zhaoxi.app.ui.theme.Coral
import com.zhaoxi.app.ui.theme.Ink
import com.zhaoxi.app.ui.theme.InkFaint
import com.zhaoxi.app.ui.theme.InkSoft
import com.zhaoxi.app.ui.theme.Lime
import com.zhaoxi.app.ui.theme.LimeSoft
import com.zhaoxi.app.ui.theme.Line
import com.zhaoxi.app.ui.theme.Paper
import com.zhaoxi.app.ui.theme.PaperDeep
import com.zhaoxi.app.ui.theme.Sans
import com.zhaoxi.app.ui.theme.Teal
import com.zhaoxi.app.ui.theme.TealSoft
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import com.zhaoxi.app.audio.Sfx
import com.zhaoxi.app.town.FishQuality
import com.zhaoxi.app.town.FishSpecies
import com.zhaoxi.app.town.FishingGame
import com.zhaoxi.app.town.TownLife
import kotlin.math.abs
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlin.random.Random
import com.zhaoxi.app.ui.theme.InkSolid

/** 小镇生活口袋卡：今日委托 · 背包 · 居民好感。 */
@Composable
fun TownLifeCard(agents: TownAgents, state: ZhaoxiState, version: Int, onBanner: (String) -> Unit, onChanged: () -> Unit, section: String = "all") {
    val now = System.currentTimeMillis()
    val quests = remember(version) { agents.quests(now) }
    val bag = remember(version) { agents.bagList() }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
      if (section == "all" || section == "quest_bag") {
        Text(AppLang.t("今日委托 · 每天 3 条", "Today's orders · 3 a day"), fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Teal)
        quests.forEach { q ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Paper).padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(AppLang.t(q.zh, q.en), fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = if (q.claimed) InkFaint else Ink, lineHeight = 16.sp)
                    Spacer(Modifier.height(4.dp))
                    Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(50)).background(PaperDeep)) {
                        Box(Modifier.fillMaxWidth((q.progress.toFloat() / q.target).coerceIn(0f, 1f)).height(4.dp).clip(RoundedCornerShape(50)).background(if (q.ready || q.claimed) Teal else Coral.copy(alpha = 0.7f)))
                    }
                    Spacer(Modifier.height(3.dp))
                    Text("${q.progress}/${q.target} · " + AppLang.t("奖励 ${q.reward} 工分", "Reward ${q.reward} coins"), fontFamily = Sans, fontSize = 9.5.sp, color = InkFaint)
                }
                Spacer(Modifier.width(8.dp))
                when {
                    q.claimed -> Text(AppLang.t("已领", "Claimed"), fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = InkFaint)
                    q.ready -> PressBox(
                        onClick = {
                            val r = agents.claimQuest(q.id, System.currentTimeMillis())
                            if (r > 0) {
                                state.addTownCoins(r)
                                onBanner(AppLang.t("委托完成 · 工分 +$r", "Order complete · +$r coins"))
                                onChanged()
                            }
                        },
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(InkSolid).padding(horizontal = 11.dp, vertical = 7.dp)
                    ) { Text(AppLang.t("领奖", "Claim"), fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Lime) }
                    else -> Text(AppLang.t("进行中", "In progress"), fontFamily = Sans, fontSize = 10.sp, color = InkSoft)
                }
            }
        }

        Spacer(Modifier.height(4.dp))
        Text(AppLang.t("背包", "Bag") + " · " + AppLang.t("可送给居民，投其所好加更多好感", "Gift these to residents — favourites raise affinity faster"), fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Teal)
        if (bag.isEmpty()) {
            Text(
                AppLang.t("背包空空的：去花圃采花、到池塘钓鱼、在图书馆读书，或在咖啡馆买杯外带咖啡。", "Bag's empty — pick flowers, fish at the pond, read at the Library, or grab a takeaway coffee."),
                fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, color = InkFaint
            )
        } else {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                bag.forEach { (item, count) ->
                    Row(
                        Modifier.clip(RoundedCornerShape(50)).background(LimeSoft).padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("${item.glyph} ${AppLang.t(item.zh, item.en)} ×$count", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                    }
                }
            }
        }

      }
      if (section == "all" || section == "affinity") {
        Spacer(Modifier.height(4.dp))
        Text(AppLang.t("居民好感", "Residents"), fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Teal)
        agents.people.chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { p ->
                    val lv = affinityLevel(p.affinity)
                    val lvName = affinityLevelName(p.affinity)
                    Row(
                        Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (lv >= 2) com.zhaoxi.app.ui.theme.CoralSoft else Paper).padding(horizontal = 6.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(Color(p.def.shirt)))
                        Spacer(Modifier.width(4.dp))
                        Column {
                            Text(AppLang.t(p.def.zh, p.def.en), fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Ink, maxLines = 1)
                            Text("${AppLang.t(lvName.first, lvName.second)} ${p.affinity}", fontFamily = Sans, fontSize = 8.5.sp, color = if (lv >= 2) Coral else InkFaint, maxLines = 1)
                        }
                    }
                }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
      }
    }
}

/**
 * v2.14.2：池塘与镜湖钓鱼 —— 纯「看漂提竿」玩法。
 * 不再有连点稳线：浮漂先轻点试探，真正猛地下沉（❗）进入咬钩窗口时，看准指针落入亮色区间单次提竿。
 * 鱼分普通/优良/稀有/传说四档品质，品质越高提竿区间越窄、鱼越珍稀；鱼获可卖工分、吃掉加饱腹、或送居民好友加好感。
 */
@Composable
fun TownFishPanel(
    agents: TownAgents,
    state: ZhaoxiState,
    habitat: String = FishingGame.POND,
    onDismiss: () -> Unit,
    onChanged: () -> Unit,
    onCaught: () -> Unit = onChanged
) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var tab by remember { mutableStateOf("fish") } // fish / bag
    var phase by remember { mutableIntStateOf(0) } // 0 待甩竿 1 等漂 2 假动作轻点 3 真正咬钩 4 上钩 5 跑鱼
    var phaseSeq by remember { mutableIntStateOf(0) }
    var quality by remember { mutableStateOf(FishQuality.COMMON) }
    var species by remember { mutableStateOf<FishSpecies?>(null) }
    var bitesLeft by remember { mutableIntStateOf(0) }
    var waitMs by remember { mutableLongStateOf(1800L) }
    var phaseStartWall by remember { mutableLongStateOf(0L) }
    var zoneCenter by remember { mutableFloatStateOf(50f) }
    var line by remember { mutableStateOf<AgentLine?>(null) }
    var caughtSize by remember { mutableIntStateOf(0) }
    var caughtPerfect by remember { mutableStateOf(false) }
    var lastBonus by remember { mutableIntStateOf(0) }
    var resultConsumed by remember { mutableStateOf<String?>(null) } // 已处理结果说明
    var giftOpenFor by remember { mutableStateOf<String?>(null) } // itemId 或 "result"
    var bagVer by remember { mutableIntStateOf(0) }
    var actionMsg by remember { mutableStateOf<String?>(null) }
    val animTick = remember { mutableLongStateOf(0L) }

    val zone = FishingGame.zoneFor(quality, zoneCenter)

    fun escapeWith(zh: String, en: String) {
        line = AgentLine(zh, en)
        phase = 5
        phaseSeq++
        Sfx.play(ctx, "fail")
        onChanged()
    }

    fun startCast() {
        val now = System.currentTimeMillis()
        val q = FishingGame.rollQuality(Random.nextFloat(), habitat)
        quality = q
        bitesLeft = FishingGame.fakeNibbleCount(q, Random.nextFloat())
        waitMs = (1500L + (Random.nextFloat() * 1700L).toLong()) - if (q == FishQuality.LEGENDARY) 200L else 0L
        phaseStartWall = now
        line = null
        species = null
        resultConsumed = null
        giftOpenFor = null
        caughtPerfect = false
        lastBonus = 0
        actionMsg = null
        phase = 1
        phaseSeq++
        Sfx.play(ctx, "water")
    }

    fun reelNow() {
        val now = System.currentTimeMillis()
        when (phase) {
            1, 2 -> escapeWith(
                "提竿太早啦！浮漂还没真正下沉咬钩，鱼被你的动静吓跑了（看到 ❗ 再提）。",
                "Too early! The float hadn't sunk for a real bite — the fish was startled away. Reel when you see ❗."
            )
            3 -> {
                val marker = FishingGame.markerAt(now - phaseStartWall, quality)
                when (FishingGame.judgeReel(marker, zone)) {
                    FishingGame.ReelOutcome.MISS -> escapeWith(
                        "慢了半拍！指针不在亮色区间里，鱼吐钩跑掉了。看准指针进亮区的一瞬间提竿！",
                        "Just missed! The marker was outside the bright zone. Reel the moment it lands inside."
                    )
                    else -> {
                        val perfect = FishingGame.judgeReel(marker, zone) == FishingGame.ReelOutcome.PERFECT
                        val sp = FishingGame.pickSpecies(quality, habitat, Random.nextFloat())
                        val size = (sp.minCm..sp.maxCm).random()
                        val bonus = if (perfect) FishingGame.perfectBonusCoins(sp.price) else 0
                        val g = agents.catchFish(sp.itemId, now, size)
                        if (bonus > 0) state.addTownCoins(bonus)
                        species = sp
                        caughtSize = size
                        caughtPerfect = perfect
                        lastBonus = bonus
                        line = g.line
                        resultConsumed = null
                        giftOpenFor = null
                        phase = 4
                        phaseSeq++
                        Sfx.play(ctx, "fish")
                        onCaught()
                        onChanged()
                    }
                }
            }
            4 -> startCast()
            else -> startCast()
        }
    }

    // 阶段计时（协程 delay，不依赖帧率，退出面板自动取消）
    LaunchedEffect(phase, phaseSeq) {
        animTick.longValue = System.currentTimeMillis()
        when (phase) {
            1 -> {
                delay(waitMs)
                if (phase == 1) {
                    if (bitesLeft > 0) {
                        bitesLeft--
                        phase = 2; phaseSeq++
                    } else {
                        zoneCenter = FishingGame.zoneCenter(quality, Random.nextFloat())
                        phaseStartWall = System.currentTimeMillis()
                        phase = 3; phaseSeq++
                        Sfx.play(ctx, "water")
                    }
                }
            }
            2 -> {
                delay(620)
                if (phase == 2) {
                    waitMs = 850L + (Random.nextFloat() * 1100L).toLong()
                    phase = 1; phaseSeq++
                }
            }
            3 -> {
                delay(quality.biteWindowMs)
                if (phase == 3) escapeWith("浮漂慢慢浮起恢复原样——这条鱼吃完了饵溜走了，下一条盯紧漂尾！", "The float bobbed back up — this fish stole the bait and slipped away.")
            }
        }
    }
    // 咬钩/等漂动画时钟：只驱动 Canvas 重绘
    LaunchedEffect(phase) {
        if (phase == 1 || phase == 2 || phase == 3) {
            while (true) {
                androidx.compose.runtime.withFrameNanos { animTick.longValue = System.currentTimeMillis() }
            }
        }
    }

    val fishBagCount = FishingGame.SPECIES.sumOf { agents.bagCount(it.itemId) }

    AnimatedAppDialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp), contentAlignment = Alignment.Center) {
            Column(
                Modifier.fillMaxWidth().heightIn(max = 620.dp).verticalScroll(rememberScrollState())
                    .clip(RoundedCornerShape(26.dp)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(26.dp)).padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (habitat == FishingGame.LAKE) AppLang.t("镜湖栈桥 · 看漂提竿", "Mirror Lake Pier · Fishing")
                            else AppLang.t("西池边 · 看漂提竿", "West Pond · Fishing"),
                            fontFamily = Sans, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Ink
                        )
                        Text(
                            AppLang.t("品质越高区间越窄 · 鱼获可卖 / 可吃 / 送朋友", "Higher quality = narrower zone · Sell / eat / gift"),
                            fontFamily = Sans, fontSize = 10.sp, color = InkSoft
                        )
                    }
                    PressBox(onClick = onDismiss, modifier = Modifier.size(32.dp).clip(CircleShape).background(Paper)) {
                        Icon(Icons.Rounded.Close, AppLang.t("收起鱼竿", "Put the rod away"), tint = Ink, modifier = Modifier.size(17.dp))
                    }
                }
                Spacer(Modifier.height(10.dp))

                // 双页签：钓鱼 / 鱼篓处理
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(PaperDeep).padding(3.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(
                        Modifier.weight(1f).height(34.dp).clip(RoundedCornerShape(11.dp)).background(if (tab == "fish") InkSolid else Color.Transparent)
                            .clickable { tab = "fish" }, contentAlignment = Alignment.Center
                    ) { Text("🎣 看漂提竿", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (tab == "fish") Lime else InkSoft) }
                    Box(
                        Modifier.weight(1.3f).height(34.dp).clip(RoundedCornerShape(11.dp)).background(if (tab == "bag") InkSolid else Color.Transparent)
                            .clickable { tab = "bag"; phase = if (phase == 4 || phase == 5) 0 else phase }, contentAlignment = Alignment.Center
                    ) { Text("🧺 鱼篓 · 卖/吃/送 ($fishBagCount)", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (tab == "bag") Lime else InkSoft) }
                }
                Spacer(Modifier.height(10.dp))

                actionMsg?.let { m ->
                    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(LimeSoft).padding(horizontal = 10.dp, vertical = 7.dp)) {
                        Text(m, fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Ink)
                    }
                    Spacer(Modifier.height(8.dp))
                }

                if (tab == "bag") {
                    // ---------------- 鱼篓：所有渔获统一卖/吃/送 ----------------
                    val fishRows = remember(bagVer, agents.bagList().size) {
                        FishingGame.SPECIES.filter { agents.bagCount(it.itemId) > 0 }
                    }
                    val allValue = fishRows.sumOf { it.price * agents.bagCount(it.itemId) }
                    if (fishRows.isEmpty()) {
                        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Paper).padding(24.dp), contentAlignment = Alignment.Center) {
                            Text(AppLang.t("鱼篓里还没有鱼：去「看漂提竿」甩一竿吧，西池和镜湖能钓到不同品种。", "Your creel is empty — cast a line at West Pond or Mirror Lake!"), fontFamily = Sans, fontSize = 12.sp, color = InkSoft, lineHeight = 18.sp)
                        }
                    } else {
                        PressBox(
                            onClick = {
                                var total = 0
                                fishRows.forEach { sp ->
                                    val n = agents.bagCount(sp.itemId)
                                    if (n > 0) { agents.addItem(sp.itemId, -n); total += sp.price * n }
                                }
                                state.addTownCoins(total)
                                Sfx.play(ctx, "coin")
                                bagVer++; onChanged()
                                actionMsg = "一键卖出了全部鱼，工分 +$total！"
                            },
                            modifier = Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(14.dp)).background(InkSolid),
                            contentAlignment = Alignment.Center
                        ) { Text("💰 一键卖出全部鱼 · +$allValue 工分", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Lime) }
                        Spacer(Modifier.height(8.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            fishRows.forEach { sp ->
                                val cnt = agents.bagCount(sp.itemId)
                                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Paper).padding(9.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(sp.glyph, fontFamily = Sans, fontSize = 20.sp)
                                        Spacer(Modifier.width(6.dp))
                                        Column(Modifier.weight(1f)) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Text("${sp.zh} ×$cnt", fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                                                QualityChip(sp.quality)
                                            }
                                            Text("单价 ${sp.price} 工分 · 吃：饱腹 +${sp.fullness}", fontFamily = Sans, fontSize = 9.5.sp, color = InkSoft)
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        SmallActionBtn("💰 卖 +${sp.price}", InkSolid, Lime, Modifier.weight(1f)) {
                                            val r = agents.sell(sp.itemId, System.currentTimeMillis())
                                            if (r.ok) { state.addTownCoins(r.coins); Sfx.play(ctx, "coin"); actionMsg = r.zh; bagVer++; onChanged() }
                                        }
                                        SmallActionBtn("🍽 吃掉", Lime, com.zhaoxi.app.ui.theme.OnLime, Modifier.weight(1f)) {
                                            val meta = agents.eatItem(sp.itemId)
                                            if (meta != null) {
                                                com.zhaoxi.app.town.TownLife.addFullness(ctx, meta.full)
                                                state.addPetExp(meta.exp)
                                                Sfx.play(ctx, "eat")
                                                actionMsg = meta.lineZh + "（饱腹 +${meta.full}）"
                                                bagVer++; onChanged()
                                            }
                                        }
                                        SmallActionBtn("🎁 送朋友", PaperDeep, Ink, Modifier.weight(1.15f)) {
                                            giftOpenFor = if (giftOpenFor == sp.itemId) null else sp.itemId
                                        }
                                    }
                                    if (giftOpenFor == sp.itemId) {
                                        FriendGiftPicker(agents = agents, itemId = sp.itemId, onPicked = { who, lineTxt ->
                                            actionMsg = "${who}：$lineTxt"
                                            giftOpenFor = null; bagVer++; onChanged()
                                        })
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // ---------------- 看漂提竿主界面 ----------------
                    Box(
                        Modifier.fillMaxWidth().height(132.dp).clip(RoundedCornerShape(20.dp)).background(
                            Brush.verticalGradient(listOf(Color(0xFF0F3D57), Color(0xFF1D6D8E)))
                        ).clickable(enabled = phase == 3 || phase == 1 || phase == 2) { reelNow() }
                    ) {
                        val clock = animTick.longValue
                        Canvas(Modifier.fillMaxSize()) {
                            val w = size.width; val h = size.height
                            // 水下光带
                            drawRect(Color(0x22FFFFFF), Offset(0f, h * 0.18f), Size(w, 2f))
                            val bobX = w * 0.46f
                            val tSec = clock / 1000f
                            val bobAmp = when (phase) {
                                1 -> sin(tSec * 3f) * 3f
                                2 -> sin(tSec * 34f) * 7f
                                3 -> 18f + sin(tSec * 22f) * 5f
                                else -> sin(tSec * 2.5f) * 2f
                            }
                            val bobY = h * 0.56f + bobAmp
                            // 鱼线
                            drawLine(Color(0xE6FFFFFF), Offset(w * 0.92f, 8f), Offset(bobX, bobY - 12f), strokeWidth = 2f, cap = StrokeCap.Round)
                            drawLine(Color(0xFF8A5A34), Offset(w * 0.86f, 0f), Offset(w * 0.95f, 22f), strokeWidth = 7f, cap = StrokeCap.Round)
                            // 品质光环（咬钩时水面光色随品质变化）
                            if (phase == 3 || phase == 2) {
                                val glowCol = Color(quality.zoneColor)
                                drawCircle(glowCol.copy(alpha = if (phase == 3) 0.34f else 0.18f), radius = (28f + sin(tSec * 12f) * 6f) * (w / 360f), center = Offset(bobX, bobY))
                                drawOval(glowCol.copy(alpha = 0.85f), Offset(bobX - 34f, bobY - 5f), Size(68f, 12f), style = Stroke(2.4f))
                            }
                            // 涟漪
                            for (k in 0..2) {
                                val ph = ((tSec * (if (phase == 3) 1.3f else 0.5f) + k * 0.33f) % 1f)
                                drawOval(Color(0xB3E0F7FF).copy(alpha = 0.7f * (1f - ph)), Offset(bobX - (8f + ph * 36f), bobY - 4f - ph * 4f), Size((16f + ph * 72f), (6f + ph * 14f)), style = Stroke(1.6f))
                            }
                            // 浮漂本体：红白漂身 + 黑色漂脚（竖向圆润）
                            if (phase != 4) {
                                drawRoundRect(color = Color(0xFF14231D), topLeft = Offset(bobX - 5f, bobY - 22f), size = Size(10f, 32f), cornerRadius = CornerRadius(5f))
                                drawRoundRect(color = Color.White, topLeft = Offset(bobX - 4f, bobY - 21f), size = Size(8f, 30f), cornerRadius = CornerRadius(4f))
                                drawRoundRect(color = Color(0xFFE8483F), topLeft = Offset(bobX - 4f, bobY - 21f), size = Size(8f, 13f), cornerRadius = CornerRadius(4f))
                                drawRect(color = Color(0xFFFFE27A), topLeft = Offset(bobX - 1.5f, bobY - 30f), size = Size(3f, 9f))
                            } else {
                                drawCircle(Color(0xAAFFFFFF), radius = 20f, center = Offset(bobX, bobY))
                            }
                            // 天空云朵装饰
                            drawCircle(Color(0x22FFFFFF), radius = 18f, center = Offset(w * 0.16f, h * 0.18f))
                            drawCircle(Color(0x22FFFFFF), radius = 24f, center = Offset(w * 0.22f, h * 0.18f))
                        }
                        // 状态角标 + 文案（深底浅字，高对比）
                        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.clip(RoundedCornerShape(50)).background(Color(0xE60B1F20)).padding(horizontal = 9.dp, vertical = 4.dp)) {
                                Text(
                                    when (phase) {
                                        0 -> "🎣 准备甩竿"
                                        1 -> "👀 盯着漂尾…"
                                        2 -> "💧 试探轻点（别急着提！）"
                                        3 -> "❗ 咬钩了！快提竿！"
                                        4 -> "🎉 收获满满"
                                        else -> "💦 鱼跑掉了"
                                    },
                                    fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFFF6D6)
                                )
                            }
                        }
                        if (phase == 3) {
                            Box(Modifier.align(Alignment.TopEnd).padding(8.dp).clip(RoundedCornerShape(50)).background(Color(quality.badgeBg)).padding(horizontal = 8.dp, vertical = 4.dp)) {
                                Text(AppLang.t(quality.zh, quality.en), fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Color(quality.badgeFg))
                            }
                        }
                        Box(
                            Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color(0xE60B1F20)).padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                when (phase) {
                                    0 -> if (habitat == FishingGame.LAKE) "镜湖水深流缓，常能遇到稀有与传说大鱼，漂相也更花哨" else "浮漂轻轻晃动是在试探，真正猛地下沉（❗）才是咬钩！"
                                    1 -> if (quality == FishQuality.LEGENDARY || quality == FishQuality.RARE) "漂尾泛出异彩……这鱼有点不凡，沉住气等它咬实！" else "浮漂立在水面上，耐心等一等，轻点晃动先别动竿"
                                    2 -> "只是轻点试探！别被骗着提竿，继续盯紧水面……"
                                    3 -> "咬钩窗口 ${"%.1f".format((quality.biteWindowMs / 1000f) * 10 / 10)} 秒内：指针落进亮色区间就提竿！"
                                    4 -> "钓上来了！可以马上卖掉、吃掉或送给朋友"
                                    else -> "别灰心，再甩一竿盯着漂尾看"
                                },
                                fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFFF6D6)
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))

                    // 咬钩时机条（仅咬钩窗口出现）：亮色区间宽度由品质决定
                    if (phase == 3) {
                        val markerNow = FishingGame.markerAt(animTick.longValue - phaseStartWall, quality)
                        Canvas(Modifier.fillMaxWidth().height(36.dp).clip(RoundedCornerShape(99.dp)).background(Color(0xFF102A3A))) {
                            val w = size.width; val h = size.height
                            val zl = (w * zone.first / 100f).coerceIn(0f, w)
                            val zw = (w * (zone.second - zone.first) / 100f).coerceAtLeast(2f)
                            drawRect(color = Color(quality.zoneColor).copy(alpha = 0.9f), topLeft = Offset(zl, 0f), size = Size(zw, h))
                            val mid = w * (zone.first + zone.second) / 200f
                            drawRect(color = Color.White.copy(alpha = 0.42f), topLeft = Offset(mid - zw * 0.19f, 0f), size = Size(zw * 0.38f, h))
                            drawLine(color = Color.White, start = Offset(zl, 0f), end = Offset(zl, h), strokeWidth = 3f)
                            drawLine(color = Color.White, start = Offset(zl + zw, 0f), end = Offset(zl + zw, h), strokeWidth = 3f)
                            val mx = (w * markerNow / 100f).coerceIn(5f, w - 5f)
                            drawRoundRect(Color(0xFF14231D), Offset(mx - 4.5f, 0f), Size(9f, h), CornerRadius(4f))
                            drawRoundRect(Color(0xFFFFF6D6), Offset(mx - 2.5f, 1f), Size(5f, h - 2f), CornerRadius(3f))
                        }
                        Spacer(Modifier.height(6.dp))
                    }

                    // 品质区间说明条（直观展示品质越高区间越小）
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        FishQuality.values().forEach { q ->
                            Box(
                                Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(Color(q.badgeBg)).padding(vertical = 5.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    "${AppLang.t(q.zh, q.en)} ${q.zoneWidth.toInt()}%",
                                    fontFamily = Sans, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = Color(q.badgeFg)
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))

                    line?.let {
                        Text(AppLang.t(it.zh, it.en), fontFamily = Sans, fontSize = 12.sp, lineHeight = 18.sp, color = Ink, modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(8.dp))
                    }

                    when (phase) {
                        0 -> {
                            BigBtn(AppLang.t("🎣 甩竿开钓", "🎣 Cast line"), InkSolid, Lime) { startCast() }
                        }
                        1, 2, 3 -> {
                            BigBtn(
                                label = if (phase == 3) "⚡ 提竿！（看准亮区）" else AppLang.t("提竿（未咬钩，慎点）", "Reel in (wait for bite)"),
                                bg = if (phase == 3) Lime else PaperDeep,
                                fg = if (phase == 3) com.zhaoxi.app.ui.theme.OnLime else InkSoft
                            ) { reelNow() }
                        }
                        4 -> {
                            val sp = species
                            if (sp != null) {
                                Column(
                                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Paper).border(1.dp, Line, RoundedCornerShape(18.dp)).padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(sp.glyph, fontFamily = Sans, fontSize = 34.sp)
                                        Spacer(Modifier.width(10.dp))
                                        Column(Modifier.weight(1f)) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Text(sp.zh, fontFamily = Sans, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Ink)
                                                QualityChip(sp.quality)
                                            }
                                            Text("体长 $caughtSize cm · 价值 ${sp.price} 工分 · 饱腹 +${sp.fullness}", fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft)
                                        }
                                    }
                                    Text(sp.flavorZh, fontFamily = Sans, fontSize = 11.sp, color = InkSoft)
                                    if (caughtPerfect) {
                                        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(LimeSoft).padding(6.dp)) {
                                            Text("✨ 完美提竿！正中甜心区，额外奖励 +$lastBonus 工分", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Ink)
                                        }
                                    }
                                    val leftNow = agents.bagCount(sp.itemId)
                                    if (resultConsumed != null || leftNow <= 0) {
                                        Text("✅ " + (resultConsumed ?: "已从背包处理掉这条鱼"), fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Teal)
                                    } else {
                                        Text("鱼已在你的鱼篓里（还剩 $leftNow 条同类）——现在直接处理，或稍后去鱼篓处理都可以：", fontFamily = Sans, fontSize = 10.sp, color = InkSoft)
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            SmallActionBtn("💰 卖掉 +${sp.price}", InkSolid, Lime, Modifier.weight(1.2f)) {
                                                val r = agents.sell(sp.itemId, System.currentTimeMillis())
                                                if (r.ok) {
                                                    state.addTownCoins(r.coins); Sfx.play(ctx, "coin")
                                                    resultConsumed = r.zh; bagVer++; onChanged()
                                                }
                                            }
                                            SmallActionBtn("🍽 吃掉", Lime, com.zhaoxi.app.ui.theme.OnLime, Modifier.weight(1f)) {
                                                val meta = agents.eatItem(sp.itemId)
                                                if (meta != null) {
                                                    com.zhaoxi.app.town.TownLife.addFullness(ctx, meta.full)
                                                    state.addPetExp(meta.exp)
                                                    Sfx.play(ctx, "eat")
                                                    resultConsumed = meta.lineZh + "（饱腹 +${meta.full}）"
                                                    bagVer++; onChanged()
                                                }
                                            }
                                            SmallActionBtn("🎁 送朋友", PaperDeep, Ink, Modifier.weight(1.2f)) {
                                                giftOpenFor = if (giftOpenFor == "result_${sp.itemId}") null else "result_${sp.itemId}"
                                            }
                                        }
                                        if (giftOpenFor == "result_${sp.itemId}") {
                                            FriendGiftPicker(agents = agents, itemId = sp.itemId, onPicked = { who, lineTxt ->
                                                resultConsumed = "送给了 $who，TA 很开心：「$lineTxt」"
                                                giftOpenFor = null; bagVer++; onChanged()
                                            })
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                BigBtn("再钓一竿", InkSolid, Lime, Modifier.weight(1.4f)) { startCast() }
                                BigBtn("收竿去鱼篓", Lime, com.zhaoxi.app.ui.theme.OnLime, Modifier.weight(1f)) { tab = "bag"; phase = 0 }
                            }
                        }
                        else -> {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                BigBtn("再试一竿", InkSolid, Lime, Modifier.weight(1.3f)) { startCast() }
                                BigBtn("看看鱼篓", PaperDeep, Ink, Modifier.weight(1f)) { tab = "bag" }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QualityChip(q: FishQuality) {
    Box(Modifier.clip(RoundedCornerShape(50)).background(Color(q.badgeBg)).padding(horizontal = 6.dp, vertical = 2.dp)) {
        Text(q.zh, fontFamily = Sans, fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = Color(q.badgeFg))
    }
}

@Composable
private fun SmallActionBtn(label: String, bg: Color, fg: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    PressBox(
        onClick = onClick,
        modifier = modifier.height(36.dp).clip(RoundedCornerShape(12.dp)).background(bg),
        contentAlignment = Alignment.Center
    ) { Text(label, fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = fg, maxLines = 1) }
}

@Composable
private fun FriendGiftPicker(agents: TownAgents, itemId: String, onPicked: (String, String) -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(12.dp)).padding(8.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text("选一位朋友送出${com.zhaoxi.app.town.itemOf(itemId).zh}（好感会增加，投其所好加更多）：", fontFamily = Sans, fontSize = 10.sp, color = InkSoft)
        agents.people.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                pair.forEach { p ->
                    Box(
                        Modifier.weight(1f).height(32.dp).clip(RoundedCornerShape(10.dp)).background(PaperDeep)
                            .clickable {
                                val line = agents.give(p.def.id, itemId, System.currentTimeMillis())
                                onPicked(p.def.zh, line.zh)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("${p.def.zh} · 好感${p.affinity}", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Ink, maxLines = 1)
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun BigBtn(label: String, bg: Color, fg: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    PressBox(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(16.dp)).background(bg),
        contentAlignment = Alignment.Center
    ) { Text(label, fontFamily = Sans, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = fg, maxLines = 1) }
}
