package com.zhaoxi.app.ui.screens

import android.content.Context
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.zhaoxi.app.focus.FocusGames
import com.zhaoxi.app.ui.AppLang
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
import kotlin.random.Random

private object GamePrefs {
    private fun p(ctx: Context) = ctx.getSharedPreferences("zhaoxi_games", Context.MODE_PRIVATE)
    fun best2048(ctx: Context): Int = p(ctx).getInt("best_2048", 0)
    fun putBest2048(ctx: Context, v: Int) { if (v > best2048(ctx)) p(ctx).edit().putInt("best_2048", v).apply() }
    fun bestSchulte(ctx: Context, size: Int): Long = p(ctx).getLong("best_schulte_$size", 0L)
    fun putBestSchulte(ctx: Context, size: Int, ms: Long) {
        val old = bestSchulte(ctx, size)
        if (old == 0L || ms < old) p(ctx).edit().putLong("best_schulte_$size", ms).apply()
    }
    fun bestStroop(ctx: Context, n: Int): Int = p(ctx).getInt("best_stroop_$n", 0)
    fun putBestStroop(ctx: Context, n: Int, v: Int) { if (v > bestStroop(ctx, n)) p(ctx).edit().putInt("best_stroop_$n", v).apply() }
}

/** v2.10：专注游戏厅 —— 2048 / 舒尔特方格 / 色词干扰，可设难度，最佳成绩本地保存。 */
@Composable
fun GameHallScreen(onClose: () -> Unit) {
    var game by remember { mutableStateOf<String?>(null) }
    val ctx = LocalContext.current
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(Paper)) {
            when (game) {
                "2048" -> Game2048(onBack = { game = null })
                "schulte" -> GameSchulte(onBack = { game = null })
                "stroop" -> GameStroop(onBack = { game = null })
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
    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(CardWhite).border(1.dp, Line, CircleShape).clickable(onClick = onClose), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.ArrowBack, AppLang.t("返回", "Back"), tint = Ink, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Text(AppLang.t("专注游戏厅", "Focus Arcade"), fontFamily = Display, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Ink)
                Text(AppLang.t("学累了来玩 5 分钟：练注意力、反应力和工作记忆", "A 5-minute break to train attention, reflexes and working memory"), fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft)
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(TealSoft).padding(horizontal = 13.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("🎯", fontFamily = Sans, fontSize = 18.sp)
            Spacer(Modifier.width(9.dp))
            Text(
                AppLang.t("每个小游戏都可以选难度；成绩只存在本机。玩完记得回小镇继续专注。", "Each game has difficulty levels; scores stay on-device. Head back to town and keep focusing."),
                fontFamily = Sans, fontSize = 11.sp, lineHeight = 17.sp, color = Ink
            )
        }
        Spacer(Modifier.height(14.dp))
        GameEntryCard(
            emoji = "🔢", title = "2048", subtitle = AppLang.t("滑动合并数字，练规划与空间感", "Slide and merge tiles — planning & spatial sense"),
            badge = if (best2048 > 0) AppLang.t("最高 $best2048 分", "Best $best2048") else AppLang.t("4×4 经典", "4×4 classic"),
            tint = Amber, soft = AmberSoft, onClick = { onOpen("2048") }
        )
        Spacer(Modifier.height(11.dp))
        GameEntryCard(
            emoji = "🧮", title = AppLang.t("舒尔特方格", "Schulte Grid"), subtitle = AppLang.t("按 1→N 顺序点数字，练视觉搜索与专注", "Tap 1→N in order — visual search & attention"),
            badge = if (bestSchulte4 > 0) AppLang.t("4×4 最佳 ${FocusGames.fmtSec(bestSchulte4)} 秒", "4×4 best ${FocusGames.fmtSec(bestSchulte4)}s") else AppLang.t("3×3 – 6×6 四档难度", "3×3 – 6×6 levels"),
            tint = Teal, soft = TealSoft, onClick = { onOpen("schulte") }
        )
        Spacer(Modifier.height(11.dp))
        GameEntryCard(
            emoji = "🎨", title = AppLang.t("色词干扰", "Stroop Test"), subtitle = AppLang.t("说出字的颜色而不是字义，练抑制控制", "Name the ink colour, not the word — inhibition control"),
            badge = if (bestStroop > 0) AppLang.t("30 秒最佳 $bestStroop 分", "30s best $bestStroop") else AppLang.t("30 秒挑战", "30s challenge"),
            tint = Violet, soft = VioletSoft, onClick = { onOpen("stroop") }
        )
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

// ---------------------------------------------------------------- 2048

@Composable
private fun Game2048(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val size = 4
    var board by remember { mutableStateOf(FocusGames.newBoard(size)) }
    var score by remember { mutableIntStateOf(0) }
    var best by remember { mutableIntStateOf(GamePrefs.best2048(ctx)) }
    var gainedFlash by remember { mutableStateOf<Int?>(null) }
    var over by remember { mutableStateOf(false) }
    fun reset() { board = FocusGames.newBoard(size); score = 0; over = false; gainedFlash = null }
    fun move(dir: Int) {
        if (over) return
        val res = FocusGames.slide(board, size, dir)
        if (!res.moved) return
        val nb = FocusGames.spawn(res.board, size)
        board = nb
        score += res.gained
        if (res.gained > 0) gainedFlash = res.gained
        if (score > best) { best = score; GamePrefs.putBest2048(ctx, score) }
        over = !FocusGames.canMove(nb, size)
    }
    var drag by remember { mutableStateOf(Offset.Zero) }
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
                ScorePill(AppLang.t("得分", "Score"), "$score", Modifier.weight(1f))
                ScorePill(AppLang.t("最高", "Best"), "$best", Modifier.weight(1f))
                gainedFlash?.let { g -> ScorePill(AppLang.t("本次合并", "Last merge"), "+$g", Modifier.weight(1f)) }
            }
            Spacer(Modifier.height(12.dp))
            Box(
                Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(22.dp)).background(Color(0xFFBBADA0))
                    .pointerInput(board, over) {
                        detectDragGestures(
                            onDragStart = { drag = Offset.Zero },
                            onDrag = { change, d -> change.consume(); drag += d },
                            onDragEnd = {
                                if (kotlin.math.abs(drag.x) > 28f || kotlin.math.abs(drag.y) > 28f) {
                                    if (kotlin.math.abs(drag.x) > kotlin.math.abs(drag.y)) move(if (drag.x > 0) 2 else 0)
                                    else move(if (drag.y > 0) 3 else 1)
                                }
                                drag = Offset.Zero
                            }
                        )
                    }.padding(8.dp)
            ) {
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (r in 0 until size) {
                        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (c in 0 until size) {
                                Tile2048(board[r * size + c], Modifier.weight(1f).fillMaxHeight())
                            }
                        }
                    }
                }
                if (over) {
                    Box(Modifier.fillMaxSize().clip(RoundedCornerShape(18.dp)).background(Color(0xB314231D)), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(AppLang.t("没有可移动的方向了", "No moves left"), fontFamily = Display, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            Spacer(Modifier.height(5.dp))
                            Text(AppLang.t("本局得分 $score · 最高 $best", "Score $score · best $best"), fontFamily = Sans, fontSize = 12.sp, color = Color(0xFFDDF26B))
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
            Text(
                AppLang.t("在棋盘上滑动，或点方向键；相同数字合并，目标 2048。", "Swipe the board or tap arrows; equal tiles merge — aim for 2048."),
                fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun Tile2048(v: Int, modifier: Modifier = Modifier) {
    val (bg, fg) = when {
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
    Box(modifier.clip(RoundedCornerShape(12.dp)).background(bg), contentAlignment = Alignment.Center) {
        if (v > 0) Text(
            "$v", fontFamily = Display, fontWeight = FontWeight.Bold, color = fg,
            fontSize = when { v >= 1024 -> 20.sp; v >= 128 -> 24.sp; else -> 28.sp }
        )
    }
}

@Composable
private fun DirButton(label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(14.dp)).clickable(onClick = onClick),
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

// ---------------------------------------------------------------- 舒尔特方格

@Composable
private fun GameSchulte(onBack: () -> Unit) {
    val ctx = LocalContext.current
    var size by remember { mutableIntStateOf(4) }
    var numbers by remember { mutableStateOf<List<Int>>(emptyList()) }
    var next by remember { mutableIntStateOf(1) }
    var running by remember { mutableStateOf(false) }
    var finished by remember { mutableStateOf(false) }
    var startAt by remember { mutableLongStateOf(0L) }
    var elapsed by remember { mutableLongStateOf(0L) }
    var errors by remember { mutableIntStateOf(0) }
    var wrongCell by remember { mutableIntStateOf(-1) }
    var best by remember { mutableLongStateOf(GamePrefs.bestSchulte(ctx, size)) }
    LaunchedEffect(running, startAt) {
        while (running) {
            elapsed = System.currentTimeMillis() - startAt
            delay(50)
        }
    }
    fun start(grid: Int = size) {
        size = grid
        numbers = FocusGames.schulte(grid)
        next = 1; errors = 0; finished = false; wrongCell = -1
        best = GamePrefs.bestSchulte(ctx, grid)
        startAt = System.currentTimeMillis(); elapsed = 0L; running = true
    }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        GameTopBar(AppLang.t("舒尔特方格", "Schulte Grid"), onBack) {
            Text(AppLang.t("下一个 ${if (next > size * size) "—" else next}", "Next ${if (next > size * size) "—" else next}"), fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Teal)
        }
        Column(Modifier.fillMaxSize().padding(horizontal = 18.dp).verticalScroll(rememberScrollState())) {
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                listOf(3, 4, 5, 6).forEach { n ->
                    val on = size == n
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(if (on) InkSolid else CardWhite)
                            .border(1.dp, if (on) InkSolid else Line, RoundedCornerShape(14.dp)).clickable(enabled = !running) { size = n; best = GamePrefs.bestSchulte(ctx, n); numbers = emptyList() }
                            .padding(vertical = 9.dp), contentAlignment = Alignment.Center
                    ) { Text("${n}×${n}", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (on) Lime else Ink) }
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                AppLang.t("3×3 入门 · 4×4 常用 · 5×5 进阶 · 6×6 挑战；按 1→${size * size} 顺序点，点错加 1 次失误。", "3×3 warm-up · 4×4 standard · 5×5 advanced · 6×6 hard; tap 1→${size * size} in order."),
                fontFamily = Sans, fontSize = 10.sp, color = InkSoft
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp), modifier = Modifier.fillMaxWidth()) {
                ScorePill(AppLang.t("用时", "Time"), "${FocusGames.fmtSec(elapsed)}s", Modifier.weight(1f))
                ScorePill(AppLang.t("失误", "Misses"), "$errors", Modifier.weight(1f))
                ScorePill(AppLang.t("最佳", "Best"), if (best > 0) "${FocusGames.fmtSec(best)}s" else "—", Modifier.weight(1f))
            }
            Spacer(Modifier.height(12.dp))
            if (numbers.isEmpty() || (!running && !finished)) {
                Box(
                    Modifier.fillMaxWidth().height(280.dp).clip(RoundedCornerShape(24.dp)).background(CardWhite).border(1.dp, Line.copy(alpha = 0.8f), RoundedCornerShape(24.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("🧮", fontFamily = Sans, fontSize = 40.sp)
                        Spacer(Modifier.height(8.dp))
                        Text(AppLang.t("${size}×${size} 舒尔特方格", "${size}×${size} Schulte grid"), fontFamily = Display, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink)
                        Spacer(Modifier.height(4.dp))
                        Text(AppLang.t("准备好后点开始，计时马上开始", "Tap start when ready — timer begins at once"), fontFamily = Sans, fontSize = 11.sp, color = InkSoft)
                        Spacer(Modifier.height(14.dp))
                        Row(Modifier.clip(RoundedCornerShape(50)).background(InkSolid).clickable { start() }.padding(horizontal = 22.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(AppLang.t("开始", "Start"), fontFamily = Sans, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                }
            } else {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(CardWhite).border(1.dp, Line.copy(alpha = 0.8f), RoundedCornerShape(22.dp)).padding(8.dp)) {
                    val n = size
                    for (r in 0 until n) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            for (c in 0 until n) {
                                val idx = r * n + c
                                val v = numbers[idx]
                                val done = v < next
                                val isWrong = wrongCell == idx
                                Box(
                                    Modifier.weight(1f).aspectRatio(1f).padding(vertical = 2.dp).clip(RoundedCornerShape(12.dp))
                                        .background(if (done) TealSoft else if (isWrong) CoralSoft else Paper)
                                        .border(1.dp, if (isWrong) Coral else if (done) Teal.copy(alpha = 0.5f) else Line, RoundedCornerShape(12.dp))
                                        .clickable(enabled = running) {
                                            if (v == next) {
                                                wrongCell = -1
                                                if (next == n * n) {
                                                    running = false; finished = true
                                                    elapsed = System.currentTimeMillis() - startAt
                                                    GamePrefs.putBestSchulte(ctx, n, elapsed)
                                                    best = GamePrefs.bestSchulte(ctx, n)
                                                } else next += 1
                                            } else { errors += 1; wrongCell = idx }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        "$v", fontFamily = Display, fontWeight = FontWeight.Bold,
                                        fontSize = if (n <= 4) 22.sp else if (n == 5) 18.sp else 14.sp,
                                        color = if (done) Teal else if (isWrong) Coral else Ink
                                    )
                                }
                            }
                        }
                    }
                }
                if (finished) {
                    Spacer(Modifier.height(12.dp))
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(TealSoft).padding(15.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(AppLang.t("完成！用时 ${FocusGames.fmtSec(elapsed)} 秒 · 失误 $errors 次", "Done! ${FocusGames.fmtSec(elapsed)}s · $errors misses"), fontFamily = Display, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Ink)
                        Spacer(Modifier.height(4.dp))
                        Text(AppLang.t("最佳 ${FocusGames.fmtSec(best)} 秒 · 试试更大难度或更快一点", "Best ${FocusGames.fmtSec(best)}s — try a bigger grid or go faster"), fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft)
                        Spacer(Modifier.height(10.dp))
                        Row(Modifier.clip(RoundedCornerShape(50)).background(InkSolid).clickable { start(size) }.padding(horizontal = 20.dp, vertical = 9.dp)) {
                            Text(AppLang.t("再来一次", "Again"), fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

// ---------------------------------------------------------------- 色词干扰 Stroop

private val STROOP_COLORS = listOf(
    "红" to Color(0xFFE0563A), "黄" to Color(0xFFE0A100), "蓝" to Color(0xFF2F6FED),
    "绿" to Color(0xFF159A6B), "紫" to Color(0xFF8A4FD6), "橙" to Color(0xFFF08A24)
)

@Composable
private fun GameStroop(onBack: () -> Unit) {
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
    val names = remember(level) { STROOP_COLORS.take(level).map { it.first } }
    fun nextQuestion(): FocusGames.StroopQuestion {
        rngTick++
        return FocusGames.stroopQuestion(names, Random(System.nanoTime() + rngTick))
    }
    fun start(lv: Int = level) {
        level = lv; score = 0; timeLeft = 30; finished = false; lastOk = null
        q = nextQuestion(); endAt = System.currentTimeMillis() + 30_000; running = true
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
                break
            }
            delay(100)
        }
    }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        GameTopBar(AppLang.t("色词干扰", "Stroop Test"), onBack) {
            Text(if (running) AppLang.t("剩余 ${timeLeft}s", "${timeLeft}s left") else AppLang.t("30 秒", "30s"), fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Coral)
        }
        Column(Modifier.fillMaxSize().padding(horizontal = 18.dp).verticalScroll(rememberScrollState())) {
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                listOf(4 to AppLang.t("4 色 · 入门", "4 colours · easy"), 6 to AppLang.t("6 色 · 挑战", "6 colours · hard")).forEach { (lv, label) ->
                    val on = level == lv
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(if (on) InkSolid else CardWhite)
                            .border(1.dp, if (on) InkSolid else Line, RoundedCornerShape(14.dp))
                            .clickable(enabled = !running) { level = lv; best = GamePrefs.bestStroop(ctx, lv); finished = false; q = null }
                            .padding(vertical = 9.dp), contentAlignment = Alignment.Center
                    ) { Text(label, fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = if (on) Lime else Ink) }
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                AppLang.t("看字的「墨水颜色」，点下面对应的颜色；不要念出字本身。答对 +1，答错 −1。", "Tap the INK COLOUR of the word — ignore what it says. +1 correct, −1 wrong."),
                fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 16.sp, color = InkSoft
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp), modifier = Modifier.fillMaxWidth()) {
                ScorePill(AppLang.t("得分", "Score"), "$score", Modifier.weight(1f))
                ScorePill(AppLang.t("最高", "Best"), "$best", Modifier.weight(1f))
                ScorePill(AppLang.t("时间", "Time"), "${timeLeft}s", Modifier.weight(1f))
            }
            Spacer(Modifier.height(14.dp))
            if (!running && !finished) {
                Box(
                    Modifier.fillMaxWidth().height(260.dp).clip(RoundedCornerShape(24.dp)).background(CardWhite).border(1.dp, Line.copy(alpha = 0.8f), RoundedCornerShape(24.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("🎨", fontFamily = Sans, fontSize = 40.sp)
                        Spacer(Modifier.height(8.dp))
                        Text(AppLang.t("色词干扰挑战", "Stroop Challenge"), fontFamily = Display, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink)
                        Spacer(Modifier.height(4.dp))
                        Text(AppLang.t("30 秒内尽量多答对，练抗干扰与专注", "30 seconds — resist interference and stay focused"), fontFamily = Sans, fontSize = 11.sp, color = InkSoft)
                        Spacer(Modifier.height(14.dp))
                        Box(Modifier.clip(RoundedCornerShape(50)).background(InkSolid).clickable { start() }.padding(horizontal = 22.dp, vertical = 11.dp)) {
                            Text(AppLang.t("开始", "Start"), fontFamily = Sans, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                }
            } else {
                val cur = q
                val ink = STROOP_COLORS.firstOrNull { it.first == cur?.ink }?.second ?: Ink
                Box(
                    Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(24.dp)).background(CardWhite).border(1.dp, Line.copy(alpha = 0.8f), RoundedCornerShape(24.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    if (cur != null) Text(cur.word, fontFamily = Display, fontSize = 72.sp, fontWeight = FontWeight.Black, color = ink)
                    if (lastOk != null && running) {
                        Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp).clip(RoundedCornerShape(50)).background(if (lastOk == true) TealSoft else CoralSoft).padding(horizontal = 10.dp, vertical = 4.dp)) {
                            Text(if (lastOk == true) AppLang.t("对 +1", "Correct +1") else AppLang.t("错 −1", "Wrong −1"), fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = if (lastOk == true) Teal else Coral)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                val active = STROOP_COLORS.take(level)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    active.chunked(2).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            row.forEach { (name, color) ->
                                Row(
                                    Modifier.weight(1f).height(54.dp).clip(RoundedCornerShape(16.dp)).background(CardWhite)
                                        .border(1.5.dp, color, RoundedCornerShape(16.dp))
                                        .clickable(enabled = running) { answer(name) },
                                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(Modifier.size(13.dp).clip(CircleShape).background(color))
                                    Spacer(Modifier.width(7.dp))
                                    Text(name, fontFamily = Sans, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Ink)
                                }
                            }
                        }
                    }
                }
                if (finished) {
                    Spacer(Modifier.height(12.dp))
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(VioletSoft).padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(AppLang.t("时间到！得分 $score · 最高 $best", "Time! Score $score · best $best"), fontFamily = Display, fontSize = 16.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                        Spacer(Modifier.height(8.dp))
                        Row(Modifier.clip(RoundedCornerShape(50)).background(InkSolid).clickable { start(level) }.padding(horizontal = 20.dp, vertical = 9.dp)) {
                            Text(AppLang.t("再来一次", "Again"), fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}
