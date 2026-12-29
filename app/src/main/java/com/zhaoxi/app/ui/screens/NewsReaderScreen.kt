package com.zhaoxi.app.ui.screens
import com.zhaoxi.app.ui.theme.AmberSoft
import com.zhaoxi.app.ui.theme.InkSolid
import kotlinx.coroutines.launch

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.ClickableText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhaoxi.app.audio.Sfx
import com.zhaoxi.app.data.NewsStore
import com.zhaoxi.app.data.NewsWord
import com.zhaoxi.app.data.ReadingStore
import com.zhaoxi.app.state.ZhaoxiState
import com.zhaoxi.app.ui.AppLang
import com.zhaoxi.app.ui.components.Text
import com.zhaoxi.app.ui.components.blockTouches
import com.zhaoxi.app.ui.theme.CardWhite
import com.zhaoxi.app.ui.theme.Ink
import com.zhaoxi.app.ui.theme.InkFaint
import com.zhaoxi.app.ui.theme.InkSoft
import com.zhaoxi.app.ui.theme.Lime
import com.zhaoxi.app.ui.theme.Line
import com.zhaoxi.app.ui.theme.OnLime
import com.zhaoxi.app.ui.theme.Paper
import com.zhaoxi.app.ui.theme.PaperDeep
import com.zhaoxi.app.ui.theme.Sans
import com.zhaoxi.app.ui.theme.Teal
import com.zhaoxi.app.ui.theme.TealSoft

/**
 * v2.7.2 每日英语新闻阅读器（内置短文，离线可读，不再依赖外链）。
 *
 * 自动打卡判定（没有「打卡」按钮）：
 *  - 滑到文末（scrolledEnd）
 *  - 至少点过一个生词并看到中文释义（looked 非空）
 *  - 停留满 8 秒
 * 三条同时满足 → ReadingStore.autoNewsCheckin() 自动 +5 工分并提示。
 */
@Composable
fun NewsReaderScreen(
    state: ZhaoxiState,
    onClose: () -> Unit,
    onBanner: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val ctx = LocalContext.current
    val articles = remember { NewsStore.articles(ctx) }
    if (articles.isEmpty()) {
        Column(modifier.fillMaxSize().background(Paper).blockTouches().statusBarsPadding().padding(24.dp)) {
            Text("每日英语新闻", fontFamily = Sans, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Ink)
            Spacer(Modifier.height(8.dp))
            Text("短文数据缺失，请更新到最新版后重试。", fontFamily = Sans, fontSize = 13.sp, color = InkSoft)
            Spacer(Modifier.height(14.dp))
            Box(Modifier.clip(RoundedCornerShape(50)).background(InkSolid).clickable { onClose() }.padding(horizontal = 16.dp, vertical = 9.dp)) {
                Text("返回", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Lime)
            }
        }
        return
    }
    var idx by rememberSaveable { mutableIntStateOf(NewsStore.todayIndex(ctx)) }
    if (idx !in articles.indices) idx = NewsStore.todayIndex(ctx)
    val art = articles[idx]

    // 订阅阅读状态：自动打卡后界面自动刷新
    val readingVer = ReadingStore.version
    val day = ReadingStore.day(ctx)

    var looked by remember(art.id) { mutableStateOf<Set<String>>(emptySet()) }
    var startAt by remember(art.id) { mutableLongStateOf(System.currentTimeMillis()) }
    var scrolledEnd by remember(art.id) { mutableStateOf(false) }
    var selected by remember(art.id) { mutableStateOf<Pair<String, NewsWord>?>(null) }
    var checking by remember { mutableStateOf(false) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val scroll = rememberScrollState()

    LaunchedEffect(art.id) { runCatching { scroll.scrollTo(0) } }
    LaunchedEffect(scroll.value, scroll.maxValue, art.id) {
        if (scroll.maxValue > 0 && scroll.value >= scroll.maxValue - 24) scrolledEnd = true
    }
    // 不再自动打卡：由用户在下方主动点击「记录一次阅读」，按自己的频率累计

    fun pickWord(raw: String) {
        val info = NewsStore.lookup(ctx, raw, art)
        selected = raw to info
        if (!info.miss) {
            looked = looked + NewsStore.normalize(raw)
            Sfx.play(ctx, "click")
            return
        }
        // v2.11：本地词典未收录 → 在线翻译（MyMemory），成功即缓存并记入查词
        checking = true
        scope.launch {
            val online = NewsStore.lookupOnline(ctx, raw)
            checking = false
            if (online != null && !online.miss) {
                if (selected?.first == raw) selected = raw to online
                looked = looked + NewsStore.normalize(raw)
                Sfx.play(ctx, "click")
            }
        }
    }

    val done = day.news
    val lookedN = looked.size
    val shape = RoundedCornerShape(26.dp)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Paper)
            .blockTouches()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp)
    ) {
        // 顶栏
        Row(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(38.dp).clip(CircleShape).background(CardWhite).border(1.dp, Line, CircleShape).clickable { onClose() },
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Rounded.ArrowBack, "返回", tint = Ink, modifier = Modifier.size(18.dp)) }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(AppLang.t("每日英语新闻", "Daily English News"), fontFamily = Sans, fontSize = 16.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                Text(
                    AppLang.t("${art.level} · 约 ${art.minutes} 分钟 · 官网同步", "${art.level} · about ${art.minutes} min · synced from site"),
                    fontFamily = Sans, fontSize = 10.sp, color = InkSoft
                )
            }
            Box(
                Modifier.clip(RoundedCornerShape(50)).background(if (done) TealSoft else PaperDeep).padding(horizontal = 9.dp, vertical = 5.dp)
            ) {
                Text(
                    AppLang.t("今日已读 ${day.newsCount} 次", "Read ${day.newsCount}x today"),
                    fontFamily = Sans, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = if (done) Teal else InkSoft
                )
            }
        }

        // 文章滚动区
        Column(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(shape)
                .background(CardWhite)
                .border(1.dp, Line, shape)
                .verticalScroll(scroll)
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.clip(RoundedCornerShape(50)).background(TealSoft).padding(horizontal = 8.dp, vertical = 3.dp)) {
                    Text(art.level, fontFamily = Sans, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = Teal)
                }
                Text(AppLang.t("点高亮生词看中文释义（本篇 ${art.vocab.size} 个重点词）", "Tap a highlighted word for Chinese (${art.vocab.size} key words)"), fontFamily = Sans, fontSize = 9.5.sp, color = InkSoft)
            }
            Spacer(Modifier.height(8.dp))
            Text(art.title, fontFamily = FontFamily.Serif, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Ink, lineHeight = 29.sp)
            Spacer(Modifier.height(3.dp))
            Text(art.titleZh, fontFamily = Sans, fontSize = 12.sp, color = InkSoft)
            Spacer(Modifier.height(10.dp))
            val vocabNorm = remember(art.id) { art.vocab.map { NewsStore.normalize(it.w) }.toSet() }
            art.paras.forEach { p ->
                ArticleParagraph(
                    en = p.en,
                    selectedNorm = selected?.takeIf { !it.second.miss }?.let { NewsStore.normalize(it.first) },
                    vocabNorm = vocabNorm,
                    looked = looked,
                    onWord = { pickWord(it) }
                )
                Spacer(Modifier.height(6.dp))
                Text(p.zh, fontFamily = Sans, fontSize = 11.5.sp, lineHeight = 19.sp, color = InkSoft)
                Spacer(Modifier.height(12.dp))
            }
            if (art.vocab.isNotEmpty()) {
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Paper).border(1.dp, Line, RoundedCornerShape(16.dp)).padding(10.dp)
                ) {
                    Text(AppLang.t("本文生词（点一下看释义）", "Key words — tap for meaning"), fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                    Spacer(Modifier.height(6.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        art.vocab.forEach { v ->
                            val on = NewsStore.normalize(v.w) in looked
                            Box(
                                Modifier.clip(RoundedCornerShape(50)).background(if (on) TealSoft else CardWhite)
                                    .border(1.dp, if (on) Teal else Line, RoundedCornerShape(50))
                                    .clickable { pickWord(v.w) }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(v.w, fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = if (on) Teal else Ink)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
            Text(
                AppLang.t("—— 已经读到最后啦 ——", "— End of article —"),
                fontFamily = Sans, fontSize = 10.sp, color = InkFaint,
                modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            Spacer(Modifier.height(4.dp))
            Text(
                NewsStore.source(ctx),
                fontFamily = Sans, fontSize = 9.sp, color = InkFaint,
                modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }

        // 已查词卡
        selected?.let { (raw, info) ->
            Spacer(Modifier.height(8.dp))
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(TealSoft).padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (info.miss) raw else info.w, fontFamily = FontFamily.Serif, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Ink)
                    if (!info.miss && (info.ipa.isNotBlank() || info.pos.isNotBlank())) {
                        Spacer(Modifier.width(6.dp))
                        Text("${info.ipa} ${info.pos}".trim(), fontFamily = Sans, fontSize = 10.sp, color = InkSoft)
                    }
                    Spacer(Modifier.weight(1f))
                    Box(
                        Modifier.size(22.dp).clip(CircleShape).background(CardWhite).clickable { selected = null },
                        contentAlignment = Alignment.Center
                    ) { Text("✕", fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = InkSoft) }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    if (info.miss) {
                        if (checking) AppLang.t("本地词库暂未收录，正在在线查词…", "Not in local dictionary — looking it up online…")
                        else AppLang.t("词库暂未收录，换一个词试试（末尾生词都带释义）", "Not in the dictionary — try another word (key words all have meanings)")
                    }
                    else info.cn + if (info.base.isNotBlank()) AppLang.t("（原形：${info.base}）", " (base: ${info.base})") else "",
                    fontFamily = Sans, fontSize = 12.sp, lineHeight = 18.sp, color = Ink
                )
            }
        }

        // 手动按频次记录（不自动开启专注、不强制滑到底）
        Spacer(Modifier.height(8.dp))
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(18.dp)).padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(AppLang.t("今日已记录阅读 ${day.newsCount} 次", "Recorded ${day.newsCount} sessions today"), fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = if (day.newsCount > 0) Teal else Ink, modifier = Modifier.weight(1f))
                Text(if (lookedN > 0) "已查 $lookedN 词" else "按自己的节奏来", fontFamily = Sans, fontSize = 9.5.sp, color = InkFaint)
            }
            Spacer(Modifier.height(8.dp))
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(InkSolid)
                    .clickable {
                        val beforeCount = ReadingStore.day(ctx).newsCount
                        val coins = ReadingStore.recordNewsSession(ctx, state)
                        Sfx.play(ctx, "coin")
                        val eng = state.data.tasks.firstOrNull {
                            !it.done && it.date == java.time.LocalDate.now().toString() &&
                                listOf("英语", "单词", "阅读", "背单词").any { k -> it.title.contains(k) }
                        }
                        if (beforeCount == 0 && eng != null) state.toggleTask(eng.id)
                        onBanner(AppLang.t("已记录本次阅读（今日第 ${beforeCount + 1} 次）" + (if (coins > 0) " · +$coins 工分" else ""), "Session ${beforeCount + 1} recorded" + (if (coins > 0) " · +$coins coins" else "")))
                    }.padding(vertical = 11.dp),
                contentAlignment = Alignment.Center
            ) { Text("✓ 我读完了一次 · 记录本次阅读", fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Lime) }
        }

        // 上/下一篇
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.clip(RoundedCornerShape(50)).background(PaperDeep).clickable { idx = (idx - 1 + articles.size) % articles.size; selected = null }
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) { Text(AppLang.t("‹ 上一篇", "‹ Prev"), fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Ink) }
            Text(
                AppLang.t("读几次记几次，不自动开启专注", "Record at your own pace, no auto-focus"),
                fontFamily = Sans, fontSize = 9.sp, color = InkFaint,
                modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            Box(
                Modifier.clip(RoundedCornerShape(50)).background(PaperDeep).clickable { idx = (idx + 1) % articles.size; selected = null }
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) { Text(AppLang.t("下一篇 ›", "Next ›"), fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Ink) }
        }
    }
}

@Composable
private fun StatusChip(on: Boolean, label: String) {
    Box(
        Modifier.clip(RoundedCornerShape(50)).background(if (on) TealSoft else PaperDeep)
            .border(1.dp, if (on) Teal else Line, RoundedCornerShape(50)).padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text((if (on) "✓ " else "○ ") + label, fontFamily = Sans, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = if (on) Teal else InkSoft)
    }
}

@Composable
private fun ArticleParagraph(en: String, selectedNorm: String?, vocabNorm: Set<String>, looked: Set<String>, onWord: (String) -> Unit) {
    val pieces = remember(en) { NewsStore.pieces(en) }
    val annotated = remember(pieces, selectedNorm, vocabNorm, looked) {
        buildAnnotatedString {
            for (p in pieces) {
                if (p.word) {
                    val start = length
                    append(p.text)
                    val norm = NewsStore.normalize(p.text)
                    when {
                        selectedNorm != null && norm == selectedNorm ->
                            addStyle(SpanStyle(background = Lime, color = OnLime, fontWeight = FontWeight.Bold), start, length)
                        norm in vocabNorm ->
                            addStyle(SpanStyle(background = if (norm in looked) TealSoft else AmberSoft, color = if (norm in looked) Teal else Ink, fontWeight = FontWeight.Bold), start, length)
                    }
                } else append(p.text)
            }
        }
    }
    ClickableText(
        text = annotated,
        style = TextStyle(color = Ink, fontSize = 14.5.sp, lineHeight = 26.sp, fontFamily = FontFamily.Serif),
        onClick = { offset ->
            var pos = 0
            for (p in pieces) {
                val end = pos + p.text.length
                if (p.word && offset >= pos && offset < end) { onWord(p.text); return@ClickableText }
                pos = end
            }
        }
    )
}
