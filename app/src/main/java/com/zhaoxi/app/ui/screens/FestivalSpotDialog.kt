package com.zhaoxi.app.ui.screens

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhaoxi.app.data.FestivalEggLogic
import com.zhaoxi.app.data.FestivalEggStore
import com.zhaoxi.app.data.TaskItem
import com.zhaoxi.app.data.FestivalTownItem
import com.zhaoxi.app.state.ZhaoxiState
import com.zhaoxi.app.ui.components.AnimatedAppDialog
import com.zhaoxi.app.ui.components.Text
import com.zhaoxi.app.ui.theme.Amber
import com.zhaoxi.app.ui.theme.AmberSoft
import com.zhaoxi.app.ui.theme.CardWhite
import com.zhaoxi.app.ui.theme.Ink
import com.zhaoxi.app.ui.theme.InkSoft
import com.zhaoxi.app.ui.theme.InkSolid
import com.zhaoxi.app.ui.theme.Lime
import com.zhaoxi.app.ui.theme.Line
import com.zhaoxi.app.ui.theme.Paper
import com.zhaoxi.app.ui.theme.PaperDeep
import com.zhaoxi.app.ui.theme.Sans
import com.zhaoxi.app.ui.theme.Teal
import com.zhaoxi.app.ui.theme.TealSoft
import com.zhaoxi.app.ui.theme.TealStrong

/**
 * 节日物品（Items）与小镇实体（Entity）导览卡（v2.27.0 隐藏彩蛋模式）：
 * - 物件初始隐藏（名称与习俗不明文展示，只以低透明剪影存在于框内）；
 * - 物件框真实进入可视区域且被用户连续看到满 2 秒（FestivalEggLogic.REVEAL_HOLD_MS）后自动显形解锁，获得「新物件」提示；
 * - 当日全部物件找齐一次性奖励 +10 工分（FestivalEggStore 原子持久化，退出重进不重复发奖）；
 * - 已解锁物件仍支持「去看」让主角走过去实地查看。
 */
@Composable
fun FestivalSpotDialog(
    emoji: String,
    festivalName: String,
    dateText: String,
    customTip: String,
    items: List<FestivalTownItem>,
    linkedTasks: List<TaskItem> = emptyList(),
    onWalkToItem: ((Float, Float) -> Unit)? = null,
    onPartyCheer: (() -> Unit)? = null,
    onOpenTown: (() -> Unit)? = null,
    onClose: () -> Unit,
    zhaoxiState: ZhaoxiState? = null,
    festivalKey: String = festivalName,
    dateIso: String = ""
) {
    val ctx = LocalContext.current
    val groupKey = remember(festivalKey, dateIso, dateText) { FestivalEggLogic.groupKeyOf(festivalKey, dateIso.ifBlank { java.time.LocalDate.now().toString() }) }
    var foundLabels by remember(groupKey) { mutableStateOf(FestivalEggStore.foundItems(ctx, groupKey)) }
    var bonusClaimed by remember(groupKey) { mutableStateOf(FestivalEggStore.isBonusClaimed(ctx, groupKey)) }
    var lastFoundMsg by remember(groupKey) { mutableStateOf("") }
    var lastFoundEmoji by remember(groupKey) { mutableStateOf("🎁") }
    var bonusJustNow by remember(groupKey) { mutableStateOf(false) }
    var viewportRect by remember { mutableStateOf<Rect?>(null) }

    AnimatedAppDialog(onDismissRequest = onClose) {
        Column(
            Modifier.fillMaxWidth().heightIn(max = 680.dp).clip(RoundedCornerShape(26.dp)).background(Paper)
                .border(1.dp, Line, RoundedCornerShape(26.dp)).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(emoji, fontSize = 28.sp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("$festivalName · 今日氛围与物件", fontFamily = Sans, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Ink)
                    Text(dateText, fontFamily = Sans, fontSize = 11.sp, color = Teal, fontWeight = FontWeight.SemiBold)
                }
                Text("关闭", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Teal, modifier = Modifier.clickable(onClick = onClose).padding(8.dp))
            }

            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).onGloballyPositioned { coords ->
                    viewportRect = coords.boundsInWindow()
                },
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                Text(customTip, fontFamily = Sans, fontSize = 12.5.sp, lineHeight = 19.sp, color = Ink, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(TealSoft).padding(12.dp))

                // 彩蛋进度卡：物件默认隐藏，框内被看到 2 秒解锁，集齐 +10 工分
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFF1E2B58)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("🥚 隐藏物件彩蛋", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFFDDF26B), modifier = Modifier.weight(1f))
                        Text("已找到 ${foundLabels.size} / ${items.size}", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                    Text(
                        "每个物件已藏进下方框中（名称隐藏），让物件框停留在你眼前满 2 秒即可发现并获得新物件；全部找齐奖励 +10 工分。",
                        fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, color = Color(0xFFD5DEFF)
                    )
                    Text(
                        if (bonusClaimed) (if (bonusJustNow) "🎊 彩蛋集齐！+10 工分刚刚已入账" else "✓ 本期 +10 工分集齐奖励已领取（不会重复发放）")
                        else "🎁 集齐全部 ${items.size} 件彩蛋奖励：+10 工分（尚未领齐）",
                        fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                        color = if (bonusJustNow) Color(0xFFFFE082) else Color(0xFF9EE8D8)
                    )
                }

                if (lastFoundMsg.isNotBlank()) {
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(AmberSoft).border(1.dp, Amber, RoundedCornerShape(14.dp)).padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(lastFoundEmoji, fontSize = 22.sp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text("🎉 发现新物件！", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink)
                            Text(lastFoundMsg, fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = TealStrong)
                        }
                    }
                }

                Text(
                    if (onWalkToItem != null) "隐藏彩蛋框（框内看满 2 秒解锁；已解锁的可点「去看」走过去）" else "隐藏彩蛋框（框内看满 2 秒解锁）",
                    fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink
                )
                if (items.isEmpty()) {
                    Text("节日装饰随当天日期自动摆放在小镇广场与街道，进小镇即可看到。", fontFamily = Sans, fontSize = 11.5.sp, lineHeight = 17.sp, color = InkSoft)
                } else {
                    items.forEach { itItem ->
                        val isFound = itItem.label in foundLabels
                        var isRowVisible by remember(groupKey, itItem.label) { mutableStateOf(false) }
                        var holdProgress by remember(groupKey, itItem.label) { mutableFloatStateOf(0f) }

                        LaunchedEffect(groupKey, itItem.label, isRowVisible, isFound) {
                            if (!isFound && isRowVisible) {
                                var acc = 0L
                                var lastMs = android.os.SystemClock.elapsedRealtime()
                                while (acc < FestivalEggLogic.REVEAL_HOLD_MS) {
                                    kotlinx.coroutines.delay(40L)
                                    val nowMs = android.os.SystemClock.elapsedRealtime()
                                    acc = FestivalEggLogic.advanceHold(acc, true, (nowMs - lastMs).coerceAtLeast(1L))
                                    lastMs = nowMs
                                    holdProgress = (acc.toFloat() / FestivalEggLogic.REVEAL_HOLD_MS).coerceIn(0f, 1f)
                                }
                                val outcome = FestivalEggStore.revealItem(ctx, groupKey, itItem.label, items.size)
                                if (outcome.isNewlyFound) {
                                    foundLabels = foundLabels + itItem.label
                                    lastFoundEmoji = itItem.emoji
                                    lastFoundMsg = "${itItem.label} —— ${itItem.note}"
                                    holdProgress = 1f
                                    com.zhaoxi.app.audio.Sfx.play(ctx, "ok")
                                }
                                if (outcome.bonusJustAwarded) {
                                    bonusClaimed = true
                                    bonusJustNow = true
                                    zhaoxiState?.addTownCoins(FestivalEggLogic.COMPLETE_BONUS_COINS)
                                    com.zhaoxi.app.audio.Sfx.play(ctx, "coin")
                                }
                            } else if (!isFound) {
                                holdProgress = 0f
                            }
                        }

                        val rowMod = if (isFound && onWalkToItem != null) {
                            Modifier.fillMaxWidth().clickable { onWalkToItem(itItem.x, itItem.y); onClose() }
                        } else Modifier.fillMaxWidth()
                        Row(
                            rowMod.clip(RoundedCornerShape(14.dp))
                                .background(if (isFound) CardWhite else Color(0xFF172342))
                                .border(1.dp, if (isFound) Line.copy(alpha = 0.7f) else Color(0xFF4C6EF5).copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                                .onGloballyPositioned { coords ->
                                    val rb = coords.boundsInWindow()
                                    val vr = viewportRect
                                    isRowVisible = if (vr == null) false else {
                                        val overlapH = (minOf(rb.bottom, vr.bottom) - maxOf(rb.top, vr.top)).coerceAtLeast(0f)
                                        rb.height > 0f && overlapH >= rb.height * 0.5f
                                    }
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isFound) {
                                Text(itItem.emoji, fontSize = 24.sp)
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(itItem.label, fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink)
                                    Text(itItem.note, fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, color = InkSoft)
                                }
                                if (onWalkToItem != null) Text("去看 ›", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Teal)
                            } else {
                                // 物件隐藏在框内：只显示极低透明剪影，名字与习俗不公开
                                Text(itItem.emoji, fontSize = 24.sp, modifier = Modifier.graphicsLayer { alpha = 0.20f })
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("隐藏物件（未显形）", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFFE2E8F0))
                                    Text(
                                        if (isRowVisible) "已发现目光停留 · 还需 ${"%.1f".format(((1f - holdProgress) * FestivalEggLogic.REVEAL_HOLD_MS / 1000f).coerceAtLeast(0f))} 秒…"
                                        else "把本框移到屏幕中间停留满 2 秒即可解锁",
                                        fontFamily = Sans, fontSize = 10.5.sp, color = Color(0xFF93C5FD)
                                    )
                                    Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(50)).background(Color(0xFF26345E))) {
                                        Box(Modifier.fillMaxWidth(holdProgress.coerceIn(0f, 1f)).height(4.dp).background(Color(0xFF5EEAD4)))
                                    }
                                }
                                Spacer(Modifier.width(6.dp))
                                Text("🔒", fontSize = 13.sp)
                            }
                        }
                    }
                }

                if (linkedTasks.isNotEmpty()) {
                    Spacer(Modifier.height(2.dp))
                    Text("已自动放进朝夕正式日程", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink)
                    linkedTasks.take(4).forEach { t ->
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(PaperDeep).padding(horizontal = 11.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(t.timeLabel(), fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Teal)
                            Spacer(Modifier.width(10.dp))
                            Text(t.title, fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Ink, maxLines = 1, modifier = Modifier.weight(1f))
                        }
                    }
                }

                Spacer(Modifier.height(2.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (onPartyCheer != null) {
                        Box(
                            Modifier.weight(1f).heightIn(min = 46.dp).clip(RoundedCornerShape(14.dp)).background(TealSoft)
                                .clickable { onPartyCheer() }.padding(horizontal = 8.dp, vertical = 11.dp),
                            contentAlignment = Alignment.Center
                        ) { Text("🎉 一起庆祝", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TealStrong) }
                    }
                    if (onOpenTown != null) {
                        Box(
                            Modifier.weight(1.2f).heightIn(min = 46.dp).clip(RoundedCornerShape(14.dp)).background(InkSolid)
                                .clickable { onClose(); onOpenTown() }.padding(horizontal = 8.dp, vertical = 11.dp),
                            contentAlignment = Alignment.Center
                        ) { Text("进小镇看节日物件 ›", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Lime) }
                    } else {
                        Box(
                            Modifier.weight(1f).heightIn(min = 46.dp).clip(RoundedCornerShape(14.dp)).background(InkSolid)
                                .clickable(onClick = onClose).padding(horizontal = 8.dp, vertical = 11.dp),
                            contentAlignment = Alignment.Center
                        ) { Text("继续逛小镇", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Lime) }
                    }
                }
            }
        }
    }
}
