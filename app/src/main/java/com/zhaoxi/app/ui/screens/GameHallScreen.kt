package com.zhaoxi.app.ui.screens
import com.zhaoxi.app.ui.components.AnimatedAppDialog

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.zhaoxi.app.focus.FocusGames
import com.zhaoxi.app.sync.CloudAuth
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
import com.zhaoxi.app.ui.theme.Violet
import com.zhaoxi.app.ui.theme.VioletSoft
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random

private object GamePrefs {
    private fun p(ctx: android.content.Context) = ctx.getSharedPreferences("zhaoxi_games", android.content.Context.MODE_PRIVATE)
    fun best2048(ctx: android.content.Context): Int = p(ctx).getInt("best_2048", 0)
    fun putBest2048(ctx: android.content.Context, v: Int) { if (v > best2048(ctx)) p(ctx).edit().putInt("best_2048", v).apply() }
    fun bestSchulte(ctx: android.content.Context, size: Int, variant: Int = 0): Long =
        p(ctx).getLong("best_schulte_${size}_v$variant", p(ctx).getLong("best_schulte_$size", 0L).takeIf { variant == 0 } ?: 0L)
    fun putBestSchulte(ctx: android.content.Context, size: Int, variant: Int, ms: Long) {
        val old = bestSchulte(ctx, size, variant)
        if (old == 0L || ms < old) p(ctx).edit().putLong("best_schulte_${size}_v$variant", ms).apply()
    }
    fun bestStroop(ctx: android.content.Context, n: Int): Int = p(ctx).getInt("best_stroop_$n", 0)
    fun putBestStroop(ctx: android.content.Context, n: Int, v: Int) { if (v > bestStroop(ctx, n)) p(ctx).edit().putInt("best_stroop_$n", v).apply() }
    fun dailyBonusClaimed(ctx: android.content.Context, key: String): Boolean {
        val today = java.time.LocalDate.now().toString()
        return p(ctx).getString("bonus_$key", "") == today
    }
    fun markDailyBonus(ctx: android.content.Context, key: String) {
        p(ctx).edit().putString("bonus_$key", java.time.LocalDate.now().toString()).apply()
    }
}

/** 专注游戏厅：2048 位移/合并/生成动画、舒尔特正倒序与奇偶变种、色词过渡、工分榜。 */
@Composable
fun GameHallScreen(onClose: () -> Unit, onRewardCoins: (Int, String) -> Unit = { _, _ -> }) {
    var game by remember { mutableStateOf<String?>(null) }
    val ctx = LocalContext.current
    AnimatedAppDialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        BackHandler(enabled = game != null) { game = null }
        Box(Modifier.fillMaxSize().background(Paper)) {
            // 直接切换子游戏而不使用 AnimatedContent 重叠过渡，避免离场旧游戏的计时协程与动画继续写状态
            when (game) {
                "2048" -> Game2048(onBack = { game = null }, onReward = onRewardCoins)
                "schulte" -> GameSchulte(onBack = { game = null }, onReward = onRewardCoins)
                "stroop" -> GameStroop(onBack = { game = null }, onReward = onRewardCoins)
                else -> GameHub(
                    onClose = onClose,
                    best2048 = GamePrefs.best2048(ctx),
                    bestSchulte4 = GamePrefs.bestSchulte(ctx, 4),
                    bestStroop = GamePrefs.bestStroop(ctx, 4),
                    onOpen = { game = it }
                )
            }
        }
    }
}

@Composable
private fun GameHub(onClose: () -> Unit, best2048: Int, bestSchulte4: Long, bestStroop: Int, onOpen: (String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var boardTab by remember { mutableIntStateOf(0) }
    // v2.14：改为纯本机「记录前三」，不再拉云端总榜导致看到陌生测试账号的莫名大额工分
    var recordTick by remember { mutableIntStateOf(0) }

    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(CardWhite).border(1.dp, Line, CircleShape).clickable(onClick = onClose), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.ArrowBack, AppLang.t("返回", "Back"), tint = Ink, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Text(AppLang.t("专注游戏厅", "Focus Arcade"), fontFamily = Display, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Ink)
                Text(AppLang.t("滑块位移、合并弹跳、点击回弹都有完整动画；纪录前三都有记录", "Animated tiles & taps, local bests and global rankings"), fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft)
            }
        }
        Spacer(Modifier.height(6.dp))
        GameEntryCard(
            emoji = "🔢", title = "2048", subtitle = AppLang.t("滑动合并数字，练规划与空间感", "Slide and merge tiles"),
            badge = if (best2048 > 0) AppLang.t("最高 $best2048 分", "Best $best2048") else AppLang.t("4×4 经典", "4×4 classic"),
            tint = Amber, soft = AmberSoft, onClick = { onOpen("2048") }
        )
        Spacer(Modifier.height(11.dp))
        GameEntryCard(
            emoji = "🧮", title = AppLang.t("舒尔特方格 · 变种", "Schulte Variants"), subtitle = AppLang.t("正序 / 倒序 / 先奇后偶，3×3–6×6 四档", "Forward, reverse, odd-then-even"),
            badge = if (bestSchulte4 > 0) AppLang.t("4×4 最佳 ${FocusGames.fmtSec(bestSchulte4)} 秒", "Best ${FocusGames.fmtSec(bestSchulte4)}s") else AppLang.t("3 种玩法", "3 modes"),
            tint = Teal, soft = TealSoft, onClick = { onOpen("schulte") }
        )
        Spacer(Modifier.height(11.dp))
        GameEntryCard(
            emoji = "🎨", title = AppLang.t("色词干扰", "Stroop Test"), subtitle = AppLang.t("看墨水颜色而不是字义，练抑制控制", "Name the ink colour"),
            badge = if (bestStroop > 0) AppLang.t("30 秒最佳 $bestStroop 分", "Best $bestStroop") else AppLang.t("30 秒挑战", "30s challenge"),
            tint = Violet, soft = VioletSoft, onClick = { onOpen("stroop") }
        )
        Spacer(Modifier.height(14.dp))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(24.dp)).padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("🏆 我的记录前三（纯本机）", fontFamily = Sans, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(PaperDeep).padding(3.dp)) {
                listOf("工分记录前三", "时长记录前三").forEachIndexed { i, label ->
                    Box(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(if (boardTab == i) InkSolid else Color.Transparent)
                        .clickable { boardTab = i; recordTick++ }.padding(vertical = 7.dp), contentAlignment = Alignment.Center) {
                        Text(label, fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (boardTab == i) Lime else InkSoft)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            val recs = remember(boardTab, recordTick) {
                if (boardTab == 0) com.zhaoxi.app.focus.GameHallRecords.topCoins(ctx) else com.zhaoxi.app.focus.GameHallRecords.topFocus(ctx)
            }
            if (recs.isEmpty()) {
                Text("还没有记录。完成一次专注或拿到游戏奖励后，会自动在这里记下你自己的前 3 名（只存在本机，不会混入别人的分数）。", fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, color = InkSoft)
            }
            recs.take(3).forEachIndexed { idx, e ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(listOf("🥇", "🥈", "🥉")[idx], fontSize = 16.sp, modifier = Modifier.width(28.dp))
                    Column(Modifier.weight(1f)) {
                        Text(e.label, fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink)
                        Text(e.time + " · 本机纪录", fontFamily = Sans, fontSize = 9.5.sp, color = InkFaint)
                    }
                    Text(if (boardTab == 0) "${e.value} 工分" else "${e.value} 分钟", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Teal)
                }
            }
            Spacer(Modifier.height(6.dp))
            Text("本机纪录：2048 最高 $best2048 · 舒尔特 4×4 ${if (bestSchulte4 > 0) FocusGames.fmtSec(bestSchulte4) + "s" else "—"} · 色词最高 $bestStroop。刷新个人纪录可领少量工分（每项每天一次）。",
                fontFamily = Sans, fontSize = 9.5.sp, lineHeight = 14.sp, color = InkFaint)
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun GameEntryCard(emoji: String, title: String, subtitle: String, badge: String, tint: Color, soft: Color, onClick: () -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(CardWhite).border(1.dp, Line.copy(alpha = 0.8f), shape).clickable(onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(54.dp).clip(RoundedCornerShape(18.dp)).background(soft), contentAlignment = Alignment.Center) {
            Text(emoji, fontFamily = Sans, fontSize = 26.sp)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontFamily = Display, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, color = InkSoft)
            Spacer(Modifier.height(6.dp))
            Box(Modifier.clip(RoundedCornerShape(50)).background(soft).padding(horizontal = 8.dp, vertical = 3.dp)) {
                Text(badge, fontFamily = Sans, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = tint)
            }
        }
        Text("›", fontFamily = Sans, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = InkFaint)
    }
}

@Composable
private fun GameTopBar(title: String, onBack: () -> Unit, trailing: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(CardWhite).border(1.dp, Line, CircleShape).clickable(onClick = onBack), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.ArrowBack, AppLang.t("返回", "Back"), tint = Ink, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(11.dp))
        Text(title, fontFamily = Display, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
        trailing()
    }
}

// ---------------------------------------------------------------- 2048（逐帧位移 + 合并弹跳 + 新块弹出）

private fun tileColors(v: Int): Pair<Color, Color> = when {
    v == 0 -> Color(0xFFCDC1B4) to Color.Transparent
    v == 2 -> Color(0xFFEEE4DA) to Color(0xFF14231D)
    v == 4 -> Color(0xFFEDE0C8) to Color(0xFF14231D)
    v == 8 -> Color(0xFFF2B179) to Color.White
    v == 16 -> Color(0xFFF59563) to Color.White
    v == 32 -> Color(0xFFF67C5F) to Color.White
    v == 64 -> Color(0xFFF65E3B) to Color.White
    v == 128 -> Color(0xFFEDCF72) to Color.White
    v == 256 -> Color(0xFFEDCC61) to Color.White
    v == 512 -> Color(0xFFEDC850) to Color.White
    v == 1024 -> Color(0xFFEDC53F) to Color.White
    else -> Color(0xFF3C3A32) to Color(0xFFF5E9D9)
}

@Composable
private fun Game2048(onBack: () -> Unit, onReward: (Int, String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val size = 4
    var board by remember { mutableStateOf(FocusGames.newBoard(size)) }
    var score by remember { mutableIntStateOf(0) }
    var best by remember { mutableIntStateOf(GamePrefs.best2048(ctx)) }
    var gainedFlash by remember { mutableIntStateOf(0) }
    var over by remember { mutableStateOf(false) }
    var animating by remember { mutableStateOf(false) }
    var trace by remember { mutableStateOf<FocusGames.AnimSlideResult?>(null) }
    var popCells by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var rewardFloor by remember { mutableIntStateOf(500) }
    val slideP = remember { Animatable(1f) }
    val popScale = remember { Animatable(1f) }

    fun reset() {
        if (animating) return
        board = FocusGames.newBoard(size); score = 0; over = false; gainedFlash = 0; trace = null; popCells = emptySet(); rewardFloor = 500
    }
    fun move(dir: Int) {
        if (over || animating) return
        val res = FocusGames.slideAnimated(board, size, dir)
        if (!res.moved) return
        animating = true
        trace = res
        scope.launch {
            slideP.snapTo(0f)
            slideP.animateTo(1f, tween(155, easing = LinearOutSlowInEasing))
            val spawned = FocusGames.spawn(res.board, size)
            val spawnedAt = spawned.indices.firstOrNull { spawned[it] != res.board[it] } ?: -1
            board = spawned
            trace = null
            popCells = (if (spawnedAt >= 0) setOf(spawnedAt) else emptySet()) + res.mergedCells
            score += res.gained
            if (res.gained > 0) gainedFlash = res.gained
            if (score > best) {
                best = score
                GamePrefs.putBest2048(ctx, score)
                if (best >= rewardFloor) {
                    rewardFloor += 500
                    onReward(10, "2048 突破 $best 分 · 工分 +10")
                }
            }
            over = !FocusGames.canMove(spawned, size)
            animating = false
            popScale.snapTo(if (spawnedAt >= 0) 0.25f else 0.88f)
            popScale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow))
        }
    }
    var drag by remember { mutableStateOf(Offset.Zero) }
    val scorePulse by animateFloatAsState(if (gainedFlash > 0) 1.08f else 1f, spring(dampingRatio = 0.4f), label = "scorePulse")
    LaunchedEffect(gainedFlash) { if (gainedFlash > 0) { delay(900); gainedFlash = 0 } }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        GameTopBar(AppLang.t("2048", "2048"), onBack) {
            Row(
                Modifier.clip(RoundedCornerShape(50)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(50)).clickable { reset() }.padding(horizontal = 11.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Refresh, null, tint = InkSoft, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text(AppLang.t("重开", "New"), fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Ink)
            }
        }
        Column(Modifier.fillMaxSize().padding(horizontal = 18.dp).verticalScroll(rememberScrollState())) {
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp), modifier = Modifier.fillMaxWidth()) {
                ScorePill(AppLang.t("得分", "Score"), "$score", Modifier.weight(1f).graphicsLayer { scaleX = scorePulse; scaleY = scorePulse })
                ScorePill(AppLang.t("最高", "Best"), "$best", Modifier.weight(1f))
                ScorePill(AppLang.t("本次合并", "Merge"), if (gainedFlash > 0) "+$gainedFlash" else "—", Modifier.weight(1f))
            }
            Spacer(Modifier.height(12.dp))
            Box(
                Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(22.dp)).background(Color(0xFFBBADA0))
                    .pointerInput(over) {
                        detectDragGestures(
                            onDragStart = { drag = Offset.Zero },
                            onDrag = { change, d -> change.consume(); drag += d },
                            onDragEnd = {
                                if (abs(drag.x) > 24f || abs(drag.y) > 24f) {
                                    if (abs(drag.x) > abs(drag.y)) move(if (drag.x > 0) 2 else 0)
                                    else move(if (drag.y > 0) 3 else 1)
                                }
                                drag = Offset.Zero
                            }
                        )
                    }
            ) {
                val padPx = with(androidx.compose.ui.platform.LocalDensity.current) { 8.dp.toPx() }
                val gapPx = with(androidx.compose.ui.platform.LocalDensity.current) { 8.dp.toPx() }
                val p = slideP.value
                val pop = popScale.value
                val tList = trace
                val bNow = board
                Canvas(Modifier.fillMaxSize()) {
                    val cell = (this.size.width - padPx * 2 - gapPx * (sizeCount - 1)) / sizeCount
                    fun drawTileAt(x: Float, y: Float, value: Int, scale: Float, alpha: Float = 1f) {
                        if (value <= 0 || alpha <= 0.01f) return
                        val cx = x + cell / 2; val cy = y + cell / 2
                        val half = (cell / 2) * scale
                        val (bg, fg) = tileColors(value)
                        drawRoundRect(bg.copy(alpha = alpha), Offset(cx - half, cy - half), Size(half * 2, half * 2), CornerRadius(12.dp.toPx() * scale))
                        val paint = android.graphics.Paint().apply {
                            color = fg.copy(alpha = alpha).toArgb()
                            textSize = (when { value >= 1024 -> 20.sp; value >= 128 -> 24.sp; else -> 28.sp }).toPx() * scale
                            isFakeBoldText = true
                            textAlign = android.graphics.Paint.Align.CENTER
                            isAntiAlias = true
                        }
                        drawContext.canvas.nativeCanvas.drawText(value.toString(), cx, cy - (paint.descent() + paint.ascent()) / 2, paint)
                    }
                    for (i in 0 until sizeCount * sizeCount) {
                        val x = padPx + (i % sizeCount) * (cell + gapPx)
                        val y = padPx + (i / sizeCount) * (cell + gapPx)
                        drawRoundRect(Color(0xFFCDC1B4), Offset(x, y), Size(cell, cell), CornerRadius(12.dp.toPx()))
                    }
                    if (tList != null) {
                        // 位移过程中画旧方块轨迹，被消耗的一块在末段淡出，重叠处自然交给新合并块
                        tList.motions.filter { it.consumed }.forEach { m ->
                            val fr = m.from / sizeCount; val fc = m.from % sizeCount
                            val tr = m.to / sizeCount; val tc = m.to % sizeCount
                            drawTileAt(padPx + (fc + (tc - fc) * p) * (cell + gapPx), padPx + (fr + (tr - fr) * p) * (cell + gapPx), m.value, 1f, 1f - p * 0.8f)
                        }
                        tList.motions.filter { !it.consumed }.forEach { m ->
                            val fr = m.from / sizeCount; val fc = m.from % sizeCount
                            val tr = m.to / sizeCount; val tc = m.to % sizeCount
                            drawTileAt(padPx + (fc + (tc - fc) * p) * (cell + gapPx), padPx + (fr + (tr - fr) * p) * (cell + gapPx), m.value, 1f, 1f)
                        }
                    } else {
                        for (i in bNow.indices) {
                            val v = bNow[i]
                            if (v > 0) {
                                val x = padPx + (i % sizeCount) * (cell + gapPx)
                                val y = padPx + (i / sizeCount) * (cell + gapPx)
                                val s = if (i in popCells) pop else 1f
                                drawTileAt(x, y, v, s)
                            }
                        }
                    }
                }
                if (over) {
                    Box(Modifier.fillMaxSize().background(Color(0xB314231D)), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(AppLang.t("没有可移动的方向了", "No moves left"), fontFamily = Display, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            Spacer(Modifier.height(5.dp))
                            Text(AppLang.t("本局得分 $score · 最高 $best", "Score $score · best $best"), fontFamily = Sans, fontSize = 12.sp, color = Lime)
                            Spacer(Modifier.height(12.dp))
                            Box(Modifier.clip(RoundedCornerShape(50)).background(Lime).clickable { reset() }.padding(horizontal = 18.dp, vertical = 9.dp)) {
                                Text(AppLang.t("再来一局", "Play again"), fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = OnLime)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    DirButton("↑") { move(1) }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        DirButton("←") { move(0) }; DirButton("↓") { move(3) }; DirButton("→") { move(2) }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(AppLang.t("在棋盘上滑动或点方向键：方块先滑到位，再合并弹开，新数字从格子里长出来。", "Tiles slide, merge and pop with live motion."), fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
            Spacer(Modifier.height(20.dp))
        }
    }
}
private const val sizeCount = 4

@Composable
private fun DirButton(label: String, onClick: () -> Unit) {
    PressBox(
        onClick = onClick,
        modifier = Modifier.padding(3.dp).size(46.dp).clip(RoundedCornerShape(14.dp)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(14.dp)),
        contentAlignment = Alignment.Center
    ) { Text(label, fontFamily = Sans, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink) }
}

@Composable
private fun ScorePill(title: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(CardWhite).border(1.dp, Line.copy(alpha = 0.8f), RoundedCornerShape(16.dp)).padding(horizontal = 12.dp, vertical = 8.dp)) {
        Text(title, fontFamily = Sans, fontSize = 9.5.sp, color = InkSoft)
        Text(value, fontFamily = Display, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink)
    }
}

// ---------------------------------------------------------------- 舒尔特（正序 / 倒序 / 奇偶变种 + 缩放与抖动动画）

@Composable
private fun GameSchulte(onBack: () -> Unit, onReward: (Int, String) -> Unit) {
    val ctx = LocalContext.current
    val shake = remember { Animatable(0f) }
    // 原子会话状态：尺寸、盘面、进度、计时始终来自同一份快照，杜绝过渡态 numbers[idx] 越界闪退
    var st by remember { mutableStateOf(FocusGames.schulteIdle(4, 0)) }
    var wrongCell by remember { mutableIntStateOf(-1) }
    var tapCell by remember { mutableIntStateOf(-1) }
    var best by remember { mutableLongStateOf(GamePrefs.bestSchulte(ctx, st.size, st.variant)) }
    val order = remember(st.size, st.variant) { FocusGames.schulteOrder(st.size, st.variant) }
    val expected: Int? = if (st.running) order.getOrNull(st.done.size) else null

    LaunchedEffect(st.running, st.startedAt) {
        while (st.running) {
            st = FocusGames.schulteTick(st, System.currentTimeMillis())
            delay(50)
        }
    }
    LaunchedEffect(st.errors) {
        if (st.errors > 0) {
            shake.snapTo(-9f)
            shake.animateTo(0f, spring(dampingRatio = 0.28f, stiffness = 700f))
        }
    }
    LaunchedEffect(tapCell) {
        if (tapCell >= 0) { delay(220); tapCell = -1 }
    }
    fun switchIdle(n: Int, v: Int) {
        val now = System.currentTimeMillis()
        st = if (st.active) FocusGames.schulteStart(n, v, now) else FocusGames.schulteIdle(n, v)
        best = GamePrefs.bestSchulte(ctx, st.size, st.variant)
        wrongCell = -1; tapCell = -1
    }
    fun start(grid: Int = st.size, v: Int = st.variant) {
        val now = System.currentTimeMillis()
        st = FocusGames.schulteStart(grid, v, now)
        best = GamePrefs.bestSchulte(ctx, st.size, st.variant)
        wrongCell = -1; tapCell = -1
    }
    fun clickCell(idx: Int) {
        val nowMs = System.currentTimeMillis()
        val cur = st
        if (!cur.running) return
        val res = FocusGames.schulteClick(cur, idx, nowMs)
        if (res.correct) {
            st = res.state
            wrongCell = -1; tapCell = idx
            if (res.completed) {
                GamePrefs.putBestSchulte(ctx, res.state.size, res.state.variant, res.state.elapsedMs)
                best = GamePrefs.bestSchulte(ctx, res.state.size, res.state.variant)
                val bonusKey = "sch_${res.state.size}_${res.state.variant}"
                if (!GamePrefs.dailyBonusClaimed(ctx, bonusKey)) {
                    GamePrefs.markDailyBonus(ctx, bonusKey)
                    onReward(8, "舒尔特完成 ${listOf("正序 1→N", "倒序 N→1", "先奇后偶")[cur.variant.coerceIn(0, 2)]} ${res.state.size}×${res.state.size} · 工分 +8")
                }
            }
        } else {
            st = res.state
            wrongCell = idx
        }
    }
    val vName = listOf("正序 1→N", "倒序 N→1", "先奇后偶")[st.variant.coerceIn(0, 2)]

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        GameTopBar(AppLang.t("舒尔特方格", "Schulte Grid"), onBack) {
            Text(if (st.running && expected != null) AppLang.t("下一个 $expected", "Next $expected") else AppLang.t("第 ${st.stageNo} 关", "Lv ${st.stageNo}"), fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Teal)
        }
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 16.dp)) {
            val outerMaxW = maxWidth
            val outerMaxH = maxHeight
            val isWide = (com.zhaoxi.app.device.DeviceInfo.isWideLayout(ctx) || outerMaxW >= 600.dp) && outerMaxW >= 500.dp

            // —— 控制区内容（横竖屏 / 平板共用，任何按钮均一屏可见，不需滑到底） ——
            val controls: @Composable (Modifier) -> Unit = { m ->
                Column(m, verticalArrangement = Arrangement.spacedBy(if (isWide) 10.dp else 7.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.fillMaxWidth()) {
                        listOf(3, 4, 5, 6).forEach { n ->
                            val on = st.size == n
                            Box(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(if (on) InkSolid else CardWhite)
                                .border(1.dp, if (on) InkSolid else Line, RoundedCornerShape(14.dp)).clickable { switchIdle(n, st.variant) }
                                .padding(vertical = if (isWide) 11.dp else 8.dp), contentAlignment = Alignment.Center
                            ) { Text("${n}×${n}", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (on) Lime else Ink) }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        listOf("正序 1→N", "倒序 N→1", "先奇后偶").forEachIndexed { i, label ->
                            val on = st.variant == i
                            Box(Modifier.weight(1f).clip(RoundedCornerShape(50)).background(if (on) Teal else PaperDeep)
                                .clickable { switchIdle(st.size, i) }
                                .padding(vertical = 7.dp), contentAlignment = Alignment.Center) {
                                Text(label, fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = if (on) Color.White else Ink)
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        ScorePill(AppLang.t("用时", "Time"), "${FocusGames.fmtSec(st.elapsedMs)}s", Modifier.weight(1f))
                        ScorePill(AppLang.t("失误", "Misses"), "${st.errors}", Modifier.weight(1f))
                        ScorePill(AppLang.t("最佳", "Best"), if (best > 0) "${FocusGames.fmtSec(best)}s" else "—", Modifier.weight(1f))
                    }
                    Text(
                        AppLang.t("第 ${st.stageNo} 关（${st.size}×${st.size}）· $vName · " + (if (isWide) "大屏自适应模式" else "按当前顺序点数字"), "Lv ${st.stageNo} · $vName"),
                        fontFamily = Sans, fontSize = 10.sp, color = InkSoft, maxLines = 2
                    )
                    if (st.finished) {
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(TealSoft).padding(11.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(AppLang.t("通关！用时 ${FocusGames.fmtSec(st.elapsedMs)} 秒 · 失误 ${st.errors}", "Clear! ${FocusGames.fmtSec(st.elapsedMs)}s"), fontFamily = Display, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                PressBox(onClick = { start(st.size, st.variant) }, modifier = Modifier.clip(RoundedCornerShape(50)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(50)).padding(horizontal = 12.dp, vertical = 8.dp)) {
                                    Text(AppLang.t("再来一次", "Replay"), fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                                }
                                PressBox(onClick = {
                                    st = FocusGames.schulteNextLevel(st, System.currentTimeMillis())
                                    best = GamePrefs.bestSchulte(ctx, st.size, st.variant); wrongCell = -1; tapCell = -1
                                }, modifier = Modifier.clip(RoundedCornerShape(50)).background(InkSolid).padding(horizontal = 14.dp, vertical = 8.dp)) {
                                    Text(AppLang.t("下一关 ${st.nextLevelSize}×${st.nextLevelSize} ›", "Next ${st.nextLevelSize} ›"), fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Lime)
                                }
                            }
                        }
                    } else if (!st.running) {
                        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(InkSolid).clickable { start() }.padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                            Text(AppLang.t("开始本局", "Start game"), fontFamily = Sans, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Lime)
                        }
                    }
                }
            }

            // —— 盘面内容（固定正方形边长，按剩余可用空间计算，绝不被挤出屏幕） ——
            val board: @Composable (androidx.compose.ui.unit.Dp) -> Unit = { side ->
                Box(Modifier.size(side).offset { IntOffset(shake.value.roundToInt(), 0) }
                    .clip(RoundedCornerShape(22.dp)).background(CardWhite).border(1.dp, Line.copy(alpha = 0.8f), RoundedCornerShape(22.dp)).padding(8.dp)
                ) {
                    val n = st.size
                    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        for (r in 0 until n) {
                            Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                for (c in 0 until n) {
                                    val idx = r * n + c
                                    androidx.compose.runtime.key("sch_${st.size}_${idx}") {
                                        val v = st.numbers.getOrNull(idx) ?: (idx + 1)
                                        val done = v in st.done
                                        val isWrong = wrongCell == idx
                                        val sc by animateFloatAsState(if (tapCell == idx) 0.86f else if (done) 0.94f else 1f, spring(dampingRatio = 0.45f, stiffness = 600f), label = "cellScale$idx")
                                        val bg by animateColorAsState(if (done) TealSoft else if (isWrong) CoralSoft else Paper, tween(160), label = "cellBg$idx")
                                        Box(
                                            Modifier.weight(1f).fillMaxHeight().graphicsLayer { scaleX = sc; scaleY = sc }
                                                .clip(RoundedCornerShape(10.dp)).background(bg)
                                                .border(1.dp, if (isWrong) Coral else if (done) Teal.copy(alpha = 0.5f) else Line, RoundedCornerShape(10.dp))
                                                .clickable(enabled = st.running) { clickCell(idx) },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            val fs = (side.value - 16f) / n * 0.44f
                                            Text("$v", fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = fs.coerceIn(11f, 34f).sp, color = if (done) Teal else if (isWrong) Coral else Ink)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (isWide) {
                Row(Modifier.fillMaxSize().padding(bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    val leftW = if (outerMaxW >= 900.dp) 320.dp else 264.dp
                    controls(Modifier.width(leftW).align(Alignment.CenterVertically))
                    Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                        val side = minOf(outerMaxW - leftW - 24.dp, outerMaxH - 28.dp).coerceAtLeast(120.dp)
                        board(side)
                    }
                }
            } else {
                Column(Modifier.fillMaxSize().padding(bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    controls(Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    val reserved = if (st.finished) 285.dp else if (!st.running) 250.dp else 185.dp
                    Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                        val side = minOf(outerMaxW, outerMaxH - reserved).coerceAtLeast(120.dp)
                        board(side)
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- 色词干扰（换题滑动淡入 + 对错闪光）

private val STROOP_COLORS = listOf(
    "红" to Color(0xFFE0563A), "黄" to Color(0xFFE0A100), "蓝" to Color(0xFF2F6FED),
    "绿" to Color(0xFF159A6B), "紫" to Color(0xFF8A4FD6), "橙" to Color(0xFFF08A24)
)

@Composable
private fun GameStroop(onBack: () -> Unit, onReward: (Int, String) -> Unit) {
    val ctx = LocalContext.current
    var level by remember { mutableIntStateOf(4) }
    var running by remember { mutableStateOf(false) }
    var finished by remember { mutableStateOf(false) }
    var score by remember { mutableIntStateOf(0) }
    var best by remember { mutableIntStateOf(GamePrefs.bestStroop(ctx, 4)) }
    var timeLeft by remember { mutableIntStateOf(30) }
    var q by remember { mutableStateOf<FocusGames.StroopQuestion?>(null) }
    var lastOk by remember { mutableStateOf<Boolean?>(null) }
    var endAt by remember { mutableLongStateOf(0L) }
    var rngTick by remember { mutableIntStateOf(0) }
    val names = STROOP_COLORS.take(level).map { it.first }

    fun nextQuestion(forLevel: Int = level): FocusGames.StroopQuestion {
        rngTick++
        val cols = STROOP_COLORS.take(forLevel).map { it.first }
        return FocusGames.stroopQuestion(cols, Random(System.nanoTime() + rngTick))
    }
    fun start(lv: Int = level) {
        level = lv; score = 0; timeLeft = 30; finished = false; lastOk = null
        q = nextQuestion(lv); endAt = System.currentTimeMillis() + 30_000; running = true
    }
    fun answer(colorName: String) {
        val cur = q ?: return
        if (!running) return
        val correct = colorName == cur.ink
        lastOk = correct
        if (correct) score += 1 else if (score > 0) score -= 1
        q = nextQuestion()
    }
    LaunchedEffect(running, endAt) {
        while (running) {
            val left = ((endAt - System.currentTimeMillis()) / 1000L).toInt()
            timeLeft = left.coerceAtLeast(0)
            if (left <= 0) {
                running = false; finished = true
                GamePrefs.putBestStroop(ctx, level, score)
                best = GamePrefs.bestStroop(ctx, level)
                if (score >= 8 && !GamePrefs.dailyBonusClaimed(ctx, "stroop_$level")) {
                    GamePrefs.markDailyBonus(ctx, "stroop_$level")
                    onReward(8, "色词干扰拿到 $score 分 · 工分 +8")
                }
                break
            }
            delay(100)
        }
    }
    val flashBorder by animateColorAsState(when (lastOk) { true -> Teal; false -> Coral; null -> Line }, tween(180), label = "stroopFlash")

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        GameTopBar(AppLang.t("色词干扰", "Stroop Test"), onBack) {
            Text(if (running) AppLang.t("剩余 ${timeLeft}s", "${timeLeft}s left") else AppLang.t("30 秒", "30s"), fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Coral)
        }
        Column(Modifier.fillMaxSize().padding(horizontal = 18.dp).verticalScroll(rememberScrollState())) {
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                listOf(4 to AppLang.t("4 色 · 入门", "4 colours"), 6 to AppLang.t("6 色 · 挑战", "6 colours")).forEach { (lv, label) ->
                    val on = level == lv
                    Box(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(if (on) InkSolid else CardWhite)
                        .border(1.dp, if (on) InkSolid else Line, RoundedCornerShape(14.dp))
                        .clickable {
                            running = false; level = lv; best = GamePrefs.bestStroop(ctx, lv); finished = false; q = null; score = 0; timeLeft = 30; lastOk = null
                        }
                        .padding(vertical = 9.dp), contentAlignment = Alignment.Center
                    ) { Text(label, fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = if (on) Lime else Ink) }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp), modifier = Modifier.fillMaxWidth()) {
                ScorePill(AppLang.t("得分", "Score"), "$score", Modifier.weight(1f))
                ScorePill(AppLang.t("最高", "Best"), "$best", Modifier.weight(1f))
                ScorePill(AppLang.t("时间", "Time"), "${timeLeft}s", Modifier.weight(1f))
            }
            Spacer(Modifier.height(14.dp))
            if (!running && !finished) {
                    Box(Modifier.fillMaxWidth().height(260.dp).clip(RoundedCornerShape(24.dp)).background(CardWhite).border(1.dp, Line.copy(alpha = 0.8f), RoundedCornerShape(24.dp)), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("🎨", fontFamily = Sans, fontSize = 40.sp)
                            Spacer(Modifier.height(8.dp))
                            Text(AppLang.t("色词干扰挑战", "Stroop Challenge"), fontFamily = Display, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink)
                            Spacer(Modifier.height(4.dp))
                            Text(AppLang.t("看墨水颜色而不是字义；答对 +1，答错 −1。", "Ink colour, not word meaning."), fontFamily = Sans, fontSize = 11.sp, color = InkSoft)
                            Spacer(Modifier.height(14.dp))
                            PressBox(onClick = { start() }, modifier = Modifier.clip(RoundedCornerShape(50)).background(InkSolid).padding(horizontal = 22.dp, vertical = 11.dp)) {
                                Text(AppLang.t("开始", "Start"), fontFamily = Sans, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            }
                        }
                    }
            } else {
                    Column {
                        Box(Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(24.dp)).background(CardWhite).border(2.dp, flashBorder, RoundedCornerShape(24.dp)), contentAlignment = Alignment.Center) {
                            val cur = q
                            val w = cur
                            val ink = STROOP_COLORS.firstOrNull { it.first == w?.ink }?.second ?: Ink
                            Text(w?.word.orEmpty(), fontFamily = Display, fontSize = 72.sp, fontWeight = FontWeight.Black, color = ink)
                            if (lastOk != null && running) {
                                Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp).clip(RoundedCornerShape(50)).background(if (lastOk == true) TealSoft else CoralSoft).padding(horizontal = 10.dp, vertical = 4.dp)) {
                                    Text(if (lastOk == true) AppLang.t("对 +1", "Correct +1") else AppLang.t("错 −1", "Wrong −1"), fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = if (lastOk == true) Teal else Coral)
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        val activeColors = STROOP_COLORS.take(level)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            activeColors.chunked(2).forEach { row ->
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    row.forEach { (name, color) ->
                                        PressBox(onClick = { answer(name) }, enabled = running,
                                            modifier = Modifier.weight(1f).height(54.dp).clip(RoundedCornerShape(16.dp)).background(CardWhite).border(1.5.dp, color, RoundedCornerShape(16.dp)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Box(Modifier.size(13.dp).clip(CircleShape).background(color))
                                                Spacer(Modifier.width(7.dp))
                                                Text(name, fontFamily = Sans, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Ink)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        if (finished) {
                            Spacer(Modifier.height(12.dp))
                            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(VioletSoft).padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(AppLang.t("时间到！得分 $score · 最高 $best", "Time! Score $score"), fontFamily = Display, fontSize = 16.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                                Spacer(Modifier.height(8.dp))
                                PressBox(onClick = { start(level) }, modifier = Modifier.clip(RoundedCornerShape(50)).background(InkSolid).padding(horizontal = 20.dp, vertical = 9.dp)) {
                                    Text(AppLang.t("再来一次", "Again"), fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                }
                            }
                        }
                    }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}
