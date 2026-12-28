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

/** v2.7：池塘钓鱼 —— 看漂时机 + 连点稳线（区间随时间收窄，需快速点击把浮标维持在区间内 5 秒）。 */
@Composable
fun TownFishPanel(agents: TownAgents, onDismiss: () -> Unit, onCaught: () -> Unit) {
    var phase by remember { mutableIntStateOf(0) }
    var mode by remember { mutableStateOf("") }
    var line by remember { mutableStateOf<AgentLine?>(null) }
    var itemId by remember { mutableStateOf<String?>(null) }
    var marker by remember { androidx.compose.runtime.mutableFloatStateOf(54f) }
    var hold by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    var dur by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }

    fun zone(d: Float): Pair<Float, Float> {
        val w = (30f - d * 0.95f).coerceAtLeast(7f)
        val c = 54f + kotlin.math.sin(d * 1.15f) * 7f
        val a = (c - w / 2f).coerceIn(2f, 98f - w)
        return a to (a + w)
    }

    // 看漂模式：等待 → 咬钩窗口 → 跑鱼
    LaunchedEffect(phase, mode) {
        if (mode == "watch") when (phase) {
            1 -> { delay(900L + Random.nextLong(0, 2300)); if (phase == 1) phase = 2 }
            2 -> { delay(1350); if (phase == 2) phase = 4 }
        }
    }
    // 连点模式：每分钟 / 每秒重力增加，区间收窄
    LaunchedEffect(phase, mode) {
        if (mode == "tap" && phase == 5) {
            while (phase == 5) {
                delay(40)
                dur += 0.04f
                val gravity = 15f + dur * 1.5f
                marker = (marker - gravity * 0.04f).coerceAtLeast(0f)
                val z = zone(dur)
                val inZone = marker >= z.first && marker <= z.second
                hold = if (inZone) (hold + 0.04f).coerceAtMost(5f) else (hold - 0.06f).coerceAtLeast(0f)
                if (hold >= 5f) {
                    val g = agents.fish(System.currentTimeMillis())
                    line = g.line; itemId = g.itemId; phase = 3; onCaught()
                } else if (marker <= 0.01f) {
                    line = AgentLine("浮标滑到最左边，鱼线松了，鱼跑了。下次点快一点！", "The marker slid all the way left — it got away. Tap faster next time!")
                    phase = 4
                }
            }
        }
    }

    AnimatedAppDialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxWidth().padding(horizontal = 24.dp), contentAlignment = Alignment.Center) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(28.dp)).padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(AppLang.t("池塘边 · 钓鱼", "By the pond · Fishing"), fontFamily = Sans, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Ink)
                        Text(AppLang.t("鲫鱼、锦鲤、星砂……钓上来能卖工分，鲫鱼还能煮汤", "Crucian carp, koi, star sand… sell for coins or cook soup"), fontFamily = Sans, fontSize = 10.sp, color = InkSoft)
                    }
                    PressBox(onClick = onDismiss, modifier = Modifier.size(32.dp).clip(CircleShape).background(Paper)) {
                        Icon(Icons.Rounded.Close, AppLang.t("收起鱼竿", "Put the rod away"), tint = Ink, modifier = Modifier.size(17.dp))
                    }
                }
                Spacer(Modifier.height(14.dp))
                Box(
                    Modifier.fillMaxWidth().height(96.dp).clip(RoundedCornerShape(20.dp)).background(Color(0xFF4FA6C9)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        when { phase == 0 -> "🎣"; phase == 1 -> "…"; phase == 2 -> "❗"; phase == 3 -> itemId?.let { com.zhaoxi.app.town.itemOf(it).glyph } ?: "🐟"; phase == 5 -> "🎣"; else -> "💦" },
                        fontFamily = Sans, fontSize = 34.sp, fontWeight = FontWeight.Bold, color = Color.White
                    )
                    Text(
                        when {
                            phase == 0 -> AppLang.t("水面很平静，锦鲤在水下游来游去", "The water is calm; koi drift underneath")
                            phase == 1 -> AppLang.t("浮漂立在水面上，耐心等一等…", "The float bobs on the surface — wait for it…")
                            phase == 2 -> AppLang.t("有东西咬钩了！快提竿！", "Something's biting! Reel it in!")
                            phase == 3 -> AppLang.t("收获啦！", "Got it!")
                            phase == 5 -> AppLang.t("区间会越缩越窄，狂点按钮把浮标顶在亮色区里", "The zone shrinks over time — tap fast to keep the marker inside it")
                            else -> AppLang.t("鱼跑掉了。", "It got away.")
                        },
                        fontFamily = Sans, fontSize = 11.sp, color = Color.White.copy(alpha = 0.95f),
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp)
                    )
                }
                Spacer(Modifier.height(10.dp))
                line?.let {
                    Text(AppLang.t(it.zh, it.en), fontFamily = Sans, fontSize = 12.sp, lineHeight = 18.sp, color = Ink, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(10.dp))
                }
                when {
                    phase == 0 -> {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(Paper).border(1.dp, Line, RoundedCornerShape(16.dp)).clickable { mode = "watch"; phase = 1; line = null; itemId = null }.padding(12.dp)) {
                                Text(AppLang.t("🎣 看漂 · 时机", "🎣 Watch & reel"), fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink)
                                Text(AppLang.t("浮漂下沉的瞬间点提竿，手快就行", "Tap Reel the instant it dips"), fontFamily = Sans, fontSize = 10.sp, color = InkSoft)
                            }
                            Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(LimeSoft).border(1.dp, Lime, RoundedCornerShape(16.dp)).clickable { mode = "tap"; phase = 5; marker = 54f; hold = 0f; dur = 0f; line = null; itemId = null }.padding(12.dp)) {
                                Text(AppLang.t("👆 连点 · 稳线", "👆 Tap & hold zone"), fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink)
                                Text(AppLang.t("狂点把浮标顶在亮色区，区间会越来越窄", "Tap fast; the safe zone keeps shrinking"), fontFamily = Sans, fontSize = 10.sp, color = InkSoft)
                            }
                        }
                    }
                    phase == 1 || phase == 2 -> {
                        if (phase == 2) BigBtn(AppLang.t("提竿！", "Reel in!"), Coral, Color.White) {
                            val g = agents.fish(System.currentTimeMillis()); line = g.line; itemId = g.itemId; phase = 3; onCaught()
                        } else Text(AppLang.t("等鱼咬钩……握稳鱼竿", "Waiting for a bite… hold steady"), fontFamily = Sans, fontSize = 11.sp, color = InkSoft)
                    }
                    phase == 5 -> {
                        val z = zone(dur)
                        Canvas(Modifier.fillMaxWidth().height(34.dp).clip(RoundedCornerShape(99.dp)).background(Color(0xFF17324A))) {
                            val w = size.width; val h = size.height
                            drawRect(color = Color(0x66DDF26B), topLeft = androidx.compose.ui.geometry.Offset(w * z.first / 100f, 0f), size = androidx.compose.ui.geometry.Size(w * (z.second - z.first) / 100f, h))
                            drawRect(color = Color(0x66FFFFFF), topLeft = androidx.compose.ui.geometry.Offset((w * z.first / 100f - 2f).coerceAtLeast(0f), 0f), size = androidx.compose.ui.geometry.Size(4f, h))
                            drawRect(color = Color(0xFFDDF26B), topLeft = androidx.compose.ui.geometry.Offset((w * z.second / 100f - 2f).coerceAtMost(w - 4f), 0f), size = androidx.compose.ui.geometry.Size(4f, h))
                            val mx = (w * marker / 100f).coerceIn(4f, w - 4f)
                            drawRect(color = if (marker >= z.first && marker <= z.second) Color(0xFFDDF26B) else Color.White, topLeft = androidx.compose.ui.geometry.Offset(mx - 4f, 2f), size = androidx.compose.ui.geometry.Size(8f, h - 4f))
                        }
                        Spacer(Modifier.height(8.dp))
                        Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(99.dp)).background(PaperDeep)) {
                            Box(Modifier.fillMaxWidth((hold / 5f).coerceIn(0f, 1f)).height(8.dp).clip(RoundedCornerShape(99.dp)).background(Lime))
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(AppLang.t("稳线 ${"%.1f".format(hold)} / 5.0 s · 区间 ${(z.second - z.first).toInt()}%", "Steady ${"%.1f".format(hold)} / 5.0 s · zone ${(z.second - z.first).toInt()}%"), fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft)
                        Spacer(Modifier.height(8.dp))
                        BigBtn(AppLang.t("👆 狂点！把浮标顶在区间里", "👆 Tap fast! Keep it in the zone"), Lime, com.zhaoxi.app.ui.theme.OnLime) {
                            marker = (marker + 7.2f).coerceAtMost(100f)
                        }
                    }
                    else -> {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            BigBtn(AppLang.t("再钓一次", "Cast again"), Ink, Lime, Modifier.weight(1f)) { mode = ""; phase = 0; line = null; itemId = null; marker = 54f; hold = 0f; dur = 0f }
                            BigBtn(AppLang.t("收竿", "Done"), PaperDeep, Ink, Modifier.weight(1f)) { onDismiss() }
                        }
                    }
                }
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
    ) { Text(label, fontFamily = Sans, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = fg) }
}
