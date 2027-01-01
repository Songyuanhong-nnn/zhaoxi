package com.zhaoxi.app.ui.screens

import android.content.Context
import com.zhaoxi.app.ui.theme.OnLime
import android.speech.tts.TextToSpeech
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhaoxi.app.ai.AiConfig
import com.zhaoxi.app.ai.WordGen
import com.zhaoxi.app.data.WordCard
import com.zhaoxi.app.state.ZhaoxiState
import com.zhaoxi.app.ui.AppLang
import com.zhaoxi.app.ui.components.blockTouches
import com.zhaoxi.app.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 内置词库（assets 只读一次）：
 *  - vocab_seed.json：7,412 词 / 29 个 Unit（雅思核心等）；
 *  - vocab_cet4.json：CET-4 2,607 词（qwerty-learner 开源词库，MIT）；
 *  - vocab_cet6.json：CET-6 2,345 词。
 */
private fun loadSeedVocab(context: Context): List<WordCard> {
    val out = mutableListOf<WordCard>()
    for (asset in listOf("vocab_seed.json", "vocab_cet4.json", "vocab_cet6.json")) {
        runCatching {
            val text = context.assets.open(asset).bufferedReader().use { it.readText() }
            val arr = org.json.JSONArray(text)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                out.add(WordCard(o.optInt("u", 1), o.optString("deck", ""), o.optString("w", ""), o.optString("ipa", ""), o.optString("pos", ""), o.optString("cn", "")))
            }
        }
    }
    return out
}

private data class Passage(val id: String, val title: String, val cn: String, val text: String)

private fun loadPassages(context: Context): List<Passage> = runCatching {
    val text = context.assets.open("passages_seed.json").bufferedReader().use { it.readText() }
    val arr = org.json.JSONArray(text)
    val out = mutableListOf<Passage>()
    for (i in 0 until arr.length()) {
        val o = arr.optJSONObject(i) ?: continue
        out.add(Passage(o.optString("id"), o.optString("title"), o.optString("cn"), o.optString("text")))
    }
    out
}.getOrDefault(emptyList())

private fun wordsOf(text: String): List<String> =
    Regex("[A-Za-z][A-Za-z'’-]*").findAll(text).map { it.value.lowercase().replace("’", "'") }.toList()

/** 单项选择题目：给英文，选中文。 */
private data class Mcq(val word: WordCard, val options: List<String>, val answer: Int)

private fun buildMcq(pool: List<WordCard>, n: Int): List<Mcq> {
    if (pool.size < 2) return emptyList()
    val out = mutableListOf<Mcq>()
    pool.shuffled().take(n).forEach { w ->
        val distractors = pool.filter { it.w != w.w && it.cn != w.cn }.shuffled().take(3).map { it.cn }
        val opts = (distractors + w.cn).shuffled()
        out.add(Mcq(w, opts, opts.indexOf(w.cn)))
    }
    return out
}

/**
 * 英语背诵（原生重做《英语单词默写》网页的全部主要玩法）：
 *  - 多选关卡：Unit 1–5 可任意多选，也可混搭 AI 生成的自定义关卡；
 *  - 默写：一个词一个词地写（看中文写英文，首字母提示 / 不会跳过 / 结算正确率 / 只练本轮错词）；
 *  - 选择：给英文选中文，四选一，答错自动进错词本；
 *  - 闪卡：翻面 + 真人发音；
 *  - 词表：中英搜索 + 标记掌握；错词本：自动收集；段落默写：中译英对照判分；背诵记录。
 *  - AI 关卡：用自己配置的模型按主题生成一套词卡。
 */
@Composable
fun WordStudyScreen(
    state: ZhaoxiState,
    aiConfig: AiConfig,
    onOpenAiConfig: () -> Unit,
    onClose: () -> Unit,
    onBanner: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val seed = remember { loadSeedVocab(context) }
    val passages = remember { loadPassages(context) }
    val custom = state.data.wordCards
    val allWords = remember(seed, custom) { seed + custom }
    val customDecks = remember(custom) { custom.map { it.deck }.filter { it.isNotBlank() }.distinct() }
    val unitCount = remember(allWords) { maxOf(5, allWords.maxOfOrNull { it.u } ?: 5) }
    val cetDecks = remember(seed) { seed.map { it.deck }.filter { it.startsWith("CET-") }.distinct().sorted() }
    val deckNames = remember(customDecks, unitCount, cetDecks) { cetDecks + (1..unitCount).map { "Unit $it" } + customDecks }

    var selected by rememberSaveable { mutableStateOf(setOf("CET-4")) }
    // 清洗已不存在的自定义关卡选择；至少保留一个有效关卡
    val selDecks = remember(selected, deckNames) { selected.filter { it in deckNames }.ifEmpty { setOf(deckNames.first()) }.toSet() }
    val pool = remember(allWords, selDecks) {
        allWords.filter { c ->
            if (c.deck.isBlank()) "Unit ${c.u}" in selDecks else c.deck in selDecks
        }
    }
    val poolLabel = remember(selDecks) { selDecks.sorted().joinToString("+").take(18) }
    val poolSig = remember(selDecks, custom.size) { selDecks.sorted().joinToString(",") + "#" + custom.size }

    var tab by rememberSaveable { mutableIntStateOf(0) }

    // ---------------- 朗读
    var tts by remember { mutableStateOf<TextToSpeech?>(null) }
    var ttsReady by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        val t = TextToSpeech(context.applicationContext) { status -> ttsReady = status == TextToSpeech.SUCCESS }
        runCatching { t.language = java.util.Locale.US }
        tts = t
        onDispose { runCatching { t.stop(); t.shutdown() } }
    }
    fun speak(text: String) {
        val t = tts
        if (t != null && ttsReady) {
            runCatching { t.speak(text, TextToSpeech.QUEUE_FLUSH, null, "zhaoxi-word") }
        } else onBanner(AppLang.t("语音引擎还在准备，稍后再点发音", "Speech engine is still preparing"))
    }

    // ================================================= 默写（一个词一个词）
    var runKey by remember { mutableIntStateOf(0) }
    var queue by remember { mutableStateOf<List<WordCard>>(emptyList()) }
    var qIdx by remember { mutableIntStateOf(0) }
    var answer by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<Boolean?>(null) }
    var hint by remember { mutableStateOf("") }
    var rightCount by remember { mutableIntStateOf(0) }
    var wrongThis by remember { mutableStateOf<List<WordCard>>(emptyList()) }
    var recDone by remember { mutableStateOf(false) }

    fun resetQuiz(list: List<WordCard>) {
        queue = list; qIdx = 0; answer = ""; result = null; hint = ""; rightCount = 0; wrongThis = emptyList(); recDone = false
    }
    LaunchedEffect(runKey, poolSig) { if (tab == 0 || queue.isEmpty()) resetQuiz(pool.shuffled()) }
    LaunchedEffect(qIdx, recDone, queue.size) {
        if (queue.isNotEmpty() && qIdx >= queue.size && !recDone) {
            recDone = true
            state.addWordRecord(poolLabel, AppLang.t("默写", "Spell"), rightCount, queue.size)
            if (com.zhaoxi.app.data.ReadingStore.autoReviewCheckin(context, state)) {
                com.zhaoxi.app.audio.Sfx.play(context, "ok")
                onBanner(AppLang.t("完成一轮复习 · 自动打卡 +2 工分", "Finished a review round — auto +2 coins"))
            }
        }
    }
    fun submitAnswer() {
        if (qIdx >= queue.size || result != null) return
        val target = queue[qIdx].w.trim()
        val ok = answer.trim().equals(target, ignoreCase = true) && answer.isNotBlank()
        if (ok) rightCount++ else wrongThis = wrongThis + queue[qIdx]
        state.markWord(target, ok)
        result = ok
    }

    // ================================================= 选择（四选一）
    var mcqKey by remember { mutableIntStateOf(0) }
    var mcqList by remember { mutableStateOf<List<Mcq>>(emptyList()) }
    var mcqIdx by remember { mutableIntStateOf(0) }
    var mcqChosen by remember { mutableStateOf<Int?>(null) }
    var mcqRight by remember { mutableIntStateOf(0) }
    var mcqRecDone by remember { mutableStateOf(false) }
    LaunchedEffect(mcqKey, poolSig) {
        mcqList = buildMcq(pool, 10)
        mcqIdx = 0; mcqChosen = null; mcqRight = 0; mcqRecDone = false
    }
    LaunchedEffect(mcqIdx, mcqRecDone, mcqList.size) {
        if (mcqList.isNotEmpty() && mcqIdx >= mcqList.size && !mcqRecDone) {
            mcqRecDone = true
            state.addWordRecord(poolLabel, AppLang.t("选择", "Choice"), mcqRight, mcqList.size)
            if (com.zhaoxi.app.data.ReadingStore.autoReviewCheckin(context, state)) {
                com.zhaoxi.app.audio.Sfx.play(context, "ok")
                onBanner(AppLang.t("完成一轮复习 · 自动打卡 +2 工分", "Finished a review round — auto +2 coins"))
            }
        }
    }

    // ================================================= 闪卡
    var fcIdx by remember(poolSig) { mutableIntStateOf(0) }
    var fcFlip by remember(poolSig) { mutableStateOf(false) }
    val fcList = remember(pool) { pool.shuffled() }

    // ================================================= 词表 / 错词
    var query by remember { mutableStateOf("") }
    val wrongList = remember(allWords, state.data.wordWrong) {
        state.data.wordWrong.mapNotNull { w -> allWords.firstOrNull { it.w.lowercase() == w } }
    }

    // ================================================= 段落默写
    var pIdx by remember { mutableIntStateOf(0) }
    var pInput by remember { mutableStateOf("") }
    var pScore by remember { mutableStateOf<Float?>(null) }
    var pRecDone by remember { mutableStateOf(false) }
    val passage = passages.getOrNull(pIdx.coerceIn(0, (passages.size - 1).coerceAtLeast(0)))

    // ================================================= AI 关卡
    var showAi by remember { mutableStateOf(false) }
    var topic by remember { mutableStateOf("") }
    var aiCount by remember { mutableIntStateOf(15) }
    var aiRunning by remember { mutableStateOf(false) }

    Column(modifier.fillMaxSize().background(Paper).statusBarsPadding().blockTouches()) {
        // 顶部栏
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(38.dp).clip(CircleShape).background(CardWhite).border(1.dp, Line, CircleShape).clickable(onClick = onClose),
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Rounded.ArrowBack, "Back", tint = Ink, modifier = Modifier.size(18.dp)) }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(AppLang.t("英语背诵", "Word Studio"), fontFamily = Sans, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink)
                Text(
                    AppLang.t("内置 ${seed.size} 词 · 本组 ${pool.size} 词 · 已掌握 ${state.data.wordKnown.count { k -> allWords.any { it.w.lowercase() == k } }} · 错词 ${wrongList.size}",
                        "${seed.size} built-in · ${pool.size} selected · known ${state.data.wordKnown.count { k -> allWords.any { it.w.lowercase() == k } }} · wrong ${wrongList.size}"),
                    fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft
                )
            }
            Box(
                Modifier.clip(RoundedCornerShape(50)).background(VioletSoft).clickable {
                    if (!aiConfig.configured) { onBanner(AppLang.t("先配置 AI 模型，再回来生成关卡", "Configure an AI model first")); onOpenAiConfig() }
                    else { topic = ""; showAi = true }
                }.padding(horizontal = 12.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.AutoAwesome, null, tint = Violet, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(AppLang.t("AI 关卡", "AI deck"), fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.VioletStrong)
                }
            }
        }

        // 关卡多选（可多选）
        LazyRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            items(deckNames) { name ->
                val on = name in selDecks
                val isCustom = !name.startsWith("Unit ")
                Box(
                    Modifier.clip(RoundedCornerShape(50))
                        .background(if (on) InkSolid else if (isCustom) VioletSoft else CardWhite)
                        .border(1.dp, if (on) InkSolid else Line, RoundedCornerShape(50))
                        .clickable {
                            val next = if (on) selDecks - name else selDecks + name
                            if (next.isEmpty()) onBanner(AppLang.t("至少留一个关卡", "Keep at least one deck"))
                            else selected = next
                        }.padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Text(
                        (if (on) "✓ " else "") + (if (name.startsWith("Unit ")) "U${name.removePrefix("Unit ")}" else name.take(8)),
                        fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold,
                        color = if (on) Lime else if (isCustom) Violet else InkSoft
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))

        // 模式切换（横向可滑）
        LazyRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            items(listOf(
                AppLang.t("默写", "Spell") to 0, AppLang.t("选择", "Choice") to 1, AppLang.t("闪卡", "Cards") to 2,
                AppLang.t("词表", "Words") to 3, AppLang.t("错词 ${wrongList.size}", "Wrong ${wrongList.size}") to 4,
                AppLang.t("段落", "Passage") to 5, AppLang.t("记录", "History") to 6
            )) { (label, t) ->
                val on = tab == t
                Box(
                    Modifier.clip(RoundedCornerShape(14.dp)).background(if (on) InkSolid else CardWhite)
                        .border(1.dp, if (on) InkSolid else Line, RoundedCornerShape(14.dp))
                        .clickable { tab = t }.padding(horizontal = 13.dp, vertical = 9.dp)
                ) { Text(label, fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (on) Lime else InkSoft) }
            }
        }
        Spacer(Modifier.height(10.dp))

        when (tab) {
            // ============================================ 默写
            0 -> LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 110.dp)) {
                if (queue.isEmpty()) {
                    item { EmptyWordHint(AppLang.t("这组还没有词", "No words here"), AppLang.t("换一个 Unit，或点右上角「AI 关卡」生成一套。", "Pick another unit or generate a deck with AI.")) }
                } else if (qIdx >= queue.size) {
                    item {
                        val total = queue.size
                        val acc = if (total == 0) 0 else Math.round(rightCount * 100f / total)
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(InkSolid).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(AppLang.t("这一轮默写完成", "Round complete"), fontFamily = Sans, fontSize = 13.sp, color = Color.White.copy(alpha = 0.7f))
                            Spacer(Modifier.height(6.dp))
                            Text("$rightCount / $total", fontFamily = Display, fontSize = 44.sp, fontWeight = FontWeight.Bold, color = Lime)
                            Text(AppLang.t("正确率 $acc% · 错词 ${wrongThis.size} 个已进错词本", "Accuracy $acc% · ${wrongThis.size} added to wrong book"), fontFamily = Sans, fontSize = 11.5.sp, color = Color.White.copy(alpha = 0.78f))
                            Spacer(Modifier.height(14.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                                Box(Modifier.clip(RoundedCornerShape(50)).background(Lime).clickable { resetQuiz(pool.shuffled()) }.padding(horizontal = 18.dp, vertical = 10.dp)) {
                                    Text(AppLang.t("再来一遍", "Again"), fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = OnLime)
                                }
                                if (wrongThis.isNotEmpty()) {
                                    Box(Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.14f)).clickable { resetQuiz(wrongThis.shuffled()) }.padding(horizontal = 18.dp, vertical = 10.dp)) {
                                        Text(AppLang.t("只练本轮错词 (${wrongThis.size})", "Wrong only (${wrongThis.size})"), fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = OnLime)
                                    }
                                }
                            }
                        }
                    }
                } else {
                    val cur = queue[qIdx]
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(AppLang.t("第 ${qIdx + 1} / ${queue.size} 题", "${qIdx + 1} / ${queue.size}"), fontFamily = Sans, fontSize = 11.sp, color = InkFaint, modifier = Modifier.weight(1f))
                            Text(AppLang.t("已答对 $rightCount", "Correct $rightCount"), fontFamily = Sans, fontSize = 11.sp, color = Teal)
                        }
                        Spacer(Modifier.height(8.dp))
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(CardWhite).border(1.dp, Line.copy(alpha = 0.8f), RoundedCornerShape(26.dp)).padding(18.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(cur.pos.ifBlank { "word" }, fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Coral)
                                if (cur.ipa.isNotBlank()) {
                                    Spacer(Modifier.width(7.dp)); Text(cur.ipa, fontFamily = Sans, fontSize = 11.sp, color = InkFaint)
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(cur.cn, fontFamily = Sans, fontSize = 21.sp, fontWeight = FontWeight.Bold, color = Ink, lineHeight = 30.sp)
                            Spacer(Modifier.height(16.dp))
                            LetterSpellBox(
                                answer = answer,
                                length = cur.w.length.coerceIn(1, 24),
                                enabled = result == null,
                                onAnswer = { answer = it },
                                onDone = { submitAnswer() }
                            )
                            if (hint.isNotBlank() && result == null) {
                                Spacer(Modifier.height(8.dp)); Text(AppLang.t("提示：", "Hint: ") + hint, fontFamily = Sans, fontSize = 12.sp, color = Violet)
                            }
                            result?.let { ok ->
                                Spacer(Modifier.height(10.dp))
                                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (ok) TealSoft else CoralSoft).padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.Cancel, null, tint = if (ok) Teal else Coral, modifier = Modifier.size(17.dp))
                                    Spacer(Modifier.width(7.dp))
                                    Text(if (ok) AppLang.t("正确！", "Correct!") else AppLang.t("正确答案：${cur.w}", "Answer: ${cur.w}"), fontFamily = Sans, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = if (ok) Teal else Coral)
                                    Spacer(Modifier.weight(1f))
                                    Icon(Icons.Rounded.VolumeUp, "Speak", tint = if (ok) Teal else Coral, modifier = Modifier.size(19.dp).clickable { speak(cur.w) })
                                }
                            }
                            Spacer(Modifier.height(14.dp))
                            if (result == null) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(16.dp)).background(InkSolid).clickable { submitAnswer() }, contentAlignment = Alignment.Center) {
                                        Text(AppLang.t("提交", "Submit"), fontFamily = Sans, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Lime)
                                    }
                                    Box(Modifier.height(48.dp).clip(RoundedCornerShape(16.dp)).background(VioletSoft).clickable {
                                        if (hint.isBlank()) {
                                            val w = cur.w.trim()
                                            hint = w.take(1) + " " + "_ ".repeat((w.length - 1).coerceAtLeast(0)).trim() + "（${w.length}）"
                                        }
                                    }.padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
                                        Text(AppLang.t("提示首字母", "First letter"), fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.VioletStrong)
                                    }
                                    Box(Modifier.height(48.dp).clip(RoundedCornerShape(16.dp)).background(PaperDeep).clickable {
                                        if (result == null) {
                                            wrongThis = wrongThis + cur; state.markWord(cur.w, false); answer = ""; result = false
                                        }
                                    }.padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
                                        Text(AppLang.t("不会", "Skip"), fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = InkSoft)
                                    }
                                }
                            } else {
                                Box(Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(16.dp)).background(if (result == true) Lime else InkSolid).clickable {
                                    // 防快速连点「下一题」一次跳两题或越界
                                    if (result != null) { answer = ""; hint = ""; result = null; qIdx = (qIdx + 1).coerceAtMost(queue.size) }
                                }, contentAlignment = Alignment.Center) {
                                    Text(if (qIdx + 1 >= queue.size) AppLang.t("查看结算", "See result") else AppLang.t("下一题", "Next"), fontFamily = Sans, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = if (result == true) InkSolid else Lime)
                                }
                            }
                        }
                    }
                }
            }

            // ============================================ 选择（四选一）
            1 -> LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 110.dp)) {
                if (mcqList.isEmpty()) {
                    item { EmptyWordHint(AppLang.t("这组词太少，还不能出选择题", "Not enough words for a quiz"), AppLang.t("至少需要 2 个词。", "Need at least 2 words.")) }
                } else if (mcqIdx >= mcqList.size) {
                    item {
                        val total = mcqList.size
                        val acc = Math.round(mcqRight * 100f / total)
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(InkSolid).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(AppLang.t("单项选择完成", "Quiz complete"), fontFamily = Sans, fontSize = 13.sp, color = Color.White.copy(alpha = 0.7f))
                            Spacer(Modifier.height(6.dp))
                            Text("$mcqRight / $total", fontFamily = Display, fontSize = 44.sp, fontWeight = FontWeight.Bold, color = Lime)
                            Text(AppLang.t("正确率 $acc%", "Accuracy $acc%"), fontFamily = Sans, fontSize = 11.5.sp, color = Color.White.copy(alpha = 0.78f))
                            Spacer(Modifier.height(14.dp))
                            Box(Modifier.clip(RoundedCornerShape(50)).background(Lime).clickable { mcqKey++ }.padding(horizontal = 18.dp, vertical = 10.dp)) {
                                Text(AppLang.t("再来一组", "New round"), fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = OnLime)
                            }
                        }
                    }
                } else {
                    val q = mcqList[mcqIdx]
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(AppLang.t("第 ${mcqIdx + 1} / ${mcqList.size} 题", "${mcqIdx + 1} / ${mcqList.size}"), fontFamily = Sans, fontSize = 11.sp, color = InkFaint, modifier = Modifier.weight(1f))
                            Text(AppLang.t("已答对 $mcqRight", "Correct $mcqRight"), fontFamily = Sans, fontSize = 11.sp, color = Teal)
                        }
                        Spacer(Modifier.height(8.dp))
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(CardWhite).border(1.dp, Line.copy(alpha = 0.8f), RoundedCornerShape(26.dp)).padding(18.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(q.word.w, fontFamily = Display, fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
                                Box(Modifier.size(36.dp).clip(CircleShape).background(PaperDeep).clickable { speak(q.word.w) }, contentAlignment = Alignment.Center) {
                                    Icon(Icons.Rounded.VolumeUp, "Speak", tint = Ink, modifier = Modifier.size(19.dp))
                                }
                            }
                            if (q.word.ipa.isNotBlank()) Text(q.word.ipa + "  " + q.word.pos, fontFamily = Sans, fontSize = 11.5.sp, color = InkFaint)
                            Spacer(Modifier.height(12.dp))
                            q.options.forEachIndexed { i, opt ->
                                val chosen = mcqChosen
                                val isAnswer = i == q.answer
                                val bg = when {
                                    chosen == null -> Paper
                                    isAnswer -> TealSoft
                                    chosen == i -> CoralSoft
                                    else -> Paper
                                }
                                val fg = when {
                                    chosen == null -> Ink
                                    isAnswer -> Teal
                                    chosen == i -> Coral
                                    else -> InkFaint
                                }
                                Box(
                                    Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(16.dp)).background(bg)
                                        .border(1.dp, if (chosen != null && isAnswer) Teal else Line, RoundedCornerShape(16.dp))
                                        .clickable(enabled = mcqChosen == null) {
                                            mcqChosen = i
                                            val ok = isAnswer
                                            if (ok) mcqRight++
                                            state.markWord(q.word.w, ok)
                                        }.padding(horizontal = 14.dp, vertical = 12.dp)
                                ) {
                                    Text(opt, fontFamily = Sans, fontSize = 13.5.sp, fontWeight = if (chosen != null && (isAnswer || chosen == i)) FontWeight.Bold else FontWeight.Medium, color = fg)
                                }
                            }
                            if (mcqChosen != null) {
                                Box(Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(16.dp)).background(InkSolid).clickable { if (mcqChosen != null) { mcqIdx = (mcqIdx + 1).coerceAtMost(mcqList.size); mcqChosen = null } }, contentAlignment = Alignment.Center) {
                                    Text(if (mcqIdx + 1 >= mcqList.size) AppLang.t("查看结算", "See result") else AppLang.t("下一题", "Next"), fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Lime)
                                }
                            }
                        }
                    }
                }
            }

            // ============================================ 闪卡
            2 -> LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 110.dp)) {
                if (fcList.isEmpty()) {
                    item { EmptyWordHint(AppLang.t("这组还没有词", "No words here"), AppLang.t("换一个 Unit，或用 AI 生成关卡。", "Pick another unit or generate a deck.")) }
                } else {
                    val i = fcIdx.coerceAtMost(fcList.size - 1)
                    val c = fcList[i]
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(AppLang.t("第 ${i + 1} / ${fcList.size} 张 · 轻点卡片翻面", "${i + 1} / ${fcList.size} · tap to flip"), fontFamily = Sans, fontSize = 11.sp, color = InkFaint, modifier = Modifier.weight(1f))
                            if (c.w.lowercase() in state.data.wordKnown) Text(AppLang.t("已掌握", "Known"), fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Teal)
                        }
                        Spacer(Modifier.height(8.dp))
                        Column(
                            Modifier.fillMaxWidth().height(280.dp).clip(RoundedCornerShape(28.dp)).background(if (fcFlip) InkSolid else CardWhite)
                                .border(1.dp, if (fcFlip) InkSolid else Line, RoundedCornerShape(28.dp)).clickable { fcFlip = !fcFlip }.padding(22.dp),
                            verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            if (!fcFlip) {
                                Text(c.w, fontFamily = Display, fontSize = 34.sp, fontWeight = FontWeight.Bold, color = Ink, textAlign = TextAlign.Center)
                                Spacer(Modifier.height(8.dp))
                                if (c.ipa.isNotBlank()) Text(c.ipa, fontFamily = Sans, fontSize = 13.sp, color = Violet)
                                Spacer(Modifier.height(6.dp))
                                Text(c.pos, fontFamily = Sans, fontSize = 11.5.sp, color = Coral)
                            } else {
                                Text(c.cn, fontFamily = Sans, fontSize = 21.sp, fontWeight = FontWeight.Bold, color = Lime, textAlign = TextAlign.Center, lineHeight = 31.sp)
                                Spacer(Modifier.height(10.dp))
                                Text(c.w + (if (c.ipa.isNotBlank()) "  " + c.ipa else ""), fontFamily = Sans, fontSize = 12.5.sp, color = Color.White.copy(alpha = 0.7f))
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.height(48.dp).clip(RoundedCornerShape(16.dp)).background(PaperDeep).clickable { speak(c.w) }.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.VolumeUp, "Speak", tint = Ink, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(AppLang.t("发音", "Say it"), fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                                }
                            }
                            Box(Modifier.weight(1f).height(50.dp).clip(RoundedCornerShape(18.dp)).background(CoralSoft).clickable {
                                state.markWord(c.w, false); fcFlip = false; fcIdx = (fcIdx + 1) % fcList.size
                            }, contentAlignment = Alignment.Center) { Text(AppLang.t("还不熟", "Not yet"), fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.CoralStrong) }
                            Box(Modifier.weight(1f).height(50.dp).clip(RoundedCornerShape(18.dp)).background(InkSolid).clickable {
                                state.markWord(c.w, true); fcFlip = false; fcIdx = (fcIdx + 1) % fcList.size
                            }, contentAlignment = Alignment.Center) { Text(AppLang.t("记住了", "Got it"), fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Lime) }
                        }
                    }
                }
            }

            // ============================================ 词表
            3 -> Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp)) {
                OutlinedTextField(
                    value = query, onValueChange = { query = it.take(24) }, modifier = Modifier.fillMaxWidth(), singleLine = true,
                    placeholder = { Text(AppLang.t("搜索英文或中文释义…", "Search English or Chinese…"), fontFamily = Sans, fontSize = 12.5.sp, color = InkFaint) },
                    leadingIcon = { Icon(Icons.Rounded.Search, null, tint = InkFaint, modifier = Modifier.size(18.dp)) },
                    shape = RoundedCornerShape(16.dp),
                    textStyle = androidx.compose.ui.text.TextStyle(fontFamily = Sans, fontSize = 13.5.sp, color = Ink),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = com.zhaoxi.app.ui.theme.Ink, unfocusedTextColor = com.zhaoxi.app.ui.theme.Ink, focusedBorderColor = Ink, unfocusedBorderColor = Line, focusedContainerColor = CardWhite, unfocusedContainerColor = CardWhite, cursorColor = Coral)
                )
                Spacer(Modifier.height(8.dp))
                val filtered = remember(allWords, query) {
                    val q = query.trim().lowercase()
                    if (q.isBlank()) allWords else allWords.filter { it.w.lowercase().contains(q) || it.cn.contains(q) }
                }
                Text(AppLang.t("共 ${filtered.size} 词（当前选中 ${pool.size} 词）", "${filtered.size} words (${pool.size} selected)"), fontFamily = Sans, fontSize = 10.5.sp, color = InkFaint)
                Spacer(Modifier.height(4.dp))
                LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 110.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(filtered.take(150)) { c ->
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(CardWhite).padding(horizontal = 13.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(c.w, fontFamily = Display, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Ink)
                                    if (c.w.lowercase() in state.data.wordKnown) { Spacer(Modifier.width(5.dp)); Icon(Icons.Rounded.CheckCircle, null, tint = Teal, modifier = Modifier.size(13.dp)) }
                                }
                                Text(c.pos + " " + c.cn, fontFamily = Sans, fontSize = 11.sp, color = InkSoft, maxLines = 2)
                            }
                            Box(Modifier.size(30.dp).clip(CircleShape).background(PaperDeep).clickable { speak(c.w) }, contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.VolumeUp, "Speak", tint = InkSoft, modifier = Modifier.size(15.dp))
                            }
                            Spacer(Modifier.width(6.dp))
                            Box(Modifier.size(30.dp).clip(CircleShape).background(if (c.w.lowercase() in state.data.wordKnown) TealSoft else PaperDeep).clickable {
                                state.markWord(c.w, c.w.lowercase() !in state.data.wordKnown)
                            }, contentAlignment = Alignment.Center) {
                                Icon(if (c.w.lowercase() in state.data.wordKnown) Icons.Rounded.Check else Icons.Rounded.Add, "Mark", tint = if (c.w.lowercase() in state.data.wordKnown) Teal else InkSoft, modifier = Modifier.size(15.dp))
                            }
                        }
                    }
                }
            }

            // ============================================ 错词本
            4 -> Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(AppLang.t("错词本 · ${wrongList.size} 个", "Wrong book · ${wrongList.size}"), fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
                    if (wrongList.isNotEmpty()) {
                        Box(Modifier.clip(RoundedCornerShape(50)).background(PaperDeep).clickable { state.clearWrongWords(); onBanner(AppLang.t("已清空错词本", "Wrong book cleared")) }.padding(horizontal = 12.dp, vertical = 7.dp)) {
                            Text(AppLang.t("清空", "Clear"), fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = InkSoft)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                if (wrongList.isEmpty()) {
                    EmptyWordHint(AppLang.t("还没有错词", "No wrong words yet"), AppLang.t("去默写或选择里练一轮，错的词会自动收进来。", "Spell or quiz a round; misses land here automatically."))
                } else {
                    LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 110.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(wrongList) { c ->
                            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(CardWhite).padding(horizontal = 13.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(c.w, fontFamily = Display, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Coral)
                                    Text(c.pos + " " + c.cn, fontFamily = Sans, fontSize = 11.sp, color = InkSoft)
                                }
                                Box(Modifier.clip(RoundedCornerShape(50)).background(TealSoft).clickable { state.markWord(c.w, true) }.padding(horizontal = 10.dp, vertical = 6.dp)) {
                                    Text(AppLang.t("已记住", "Known"), fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.TealStrong)
                                }
                            }
                        }
                    }
                }
            }

            // ============================================ 段落默写
            5 -> Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp)) {
                if (passages.isEmpty()) {
                    EmptyWordHint(AppLang.t("没有内置段落", "No passages"), AppLang.t("段落素材未随包提供。", "No passage data bundled."))
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(passages.indices.toList()) { i ->
                            val on = i == pIdx
                            Box(Modifier.clip(RoundedCornerShape(50)).background(if (on) InkSolid else CardWhite).border(1.dp, if (on) InkSolid else Line, RoundedCornerShape(50)).clickable {
                                pIdx = i; pInput = ""; pScore = null; pRecDone = false
                            }.padding(horizontal = 12.dp, vertical = 7.dp)) {
                                Text(passages[i].title.take(10), fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (on) Lime else InkSoft)
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                        if (passage != null) {
                            Text(passage.title, fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink)
                            Spacer(Modifier.height(6.dp))
                            Text(passage.cn, fontFamily = Sans, fontSize = 13.sp, lineHeight = 22.sp, color = Ink)
                            Spacer(Modifier.height(10.dp))
                            OutlinedTextField(
                                value = pInput, onValueChange = { pInput = it }, modifier = Modifier.fillMaxWidth().height(200.dp),
                                placeholder = { Text(AppLang.t("在这里写出对应英文段落（一段一段来，一句一句对照）…", "Write the English translation here…"), fontFamily = Sans, fontSize = 12.sp, color = InkFaint) },
                                shape = RoundedCornerShape(16.dp),
                                textStyle = androidx.compose.ui.text.TextStyle(fontFamily = Sans, fontSize = 13.sp, lineHeight = 21.sp, color = Ink),
                                colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = com.zhaoxi.app.ui.theme.Ink, unfocusedTextColor = com.zhaoxi.app.ui.theme.Ink, focusedBorderColor = Ink, unfocusedBorderColor = Line, focusedContainerColor = CardWhite, unfocusedContainerColor = CardWhite, cursorColor = Coral)
                            )
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box(Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(16.dp)).background(InkSolid).clickable {
                                    val ref = wordsOf(passage.text)
                                    val typed = wordsOf(pInput)
                                    val hit = typed.groupingBy { it }.eachCount().toMutableMap()
                                    var matched = 0
                                    ref.forEach { w -> val n = hit[w] ?: 0; if (n > 0) { matched++; hit[w] = n - 1 } }
                                    val acc = if (ref.isEmpty()) 0f else matched.toFloat() / ref.size
                                    pScore = acc
                                    if (!pRecDone) {
                                        pRecDone = true
                                        state.addWordRecord(AppLang.t("段落", "Passage"), AppLang.t("段落", "Passage"), matched, ref.size)
            if (com.zhaoxi.app.data.ReadingStore.autoReviewCheckin(context, state)) {
                com.zhaoxi.app.audio.Sfx.play(context, "ok")
                onBanner(AppLang.t("完成一轮复习 · 自动打卡 +2 工分", "Finished a review round — auto +2 coins"))
            }
                                    }
                                }, contentAlignment = Alignment.Center) {
                                    Text(AppLang.t("对照检查", "Check"), fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Lime)
                                }
                                Box(Modifier.height(46.dp).clip(RoundedCornerShape(16.dp)).background(PaperDeep).clickable { pInput = ""; pScore = null }.padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                                    Text(AppLang.t("重写", "Reset"), fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                                }
                            }
                            pScore?.let { sc ->
                                Spacer(Modifier.height(10.dp))
                                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(if (sc >= 0.8f) TealSoft else PaperDeep).padding(13.dp)) {
                                    Text(AppLang.t("词汇覆盖率 ${(sc * 100).toInt()}%", "Word coverage ${(sc * 100).toInt()}%"), fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (sc >= 0.8f) Teal else Ink)
                                    Spacer(Modifier.height(6.dp))
                                    Text(AppLang.t("参考译文：", "Reference: "), fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = InkSoft)
                                    Text(passage.text, fontFamily = Sans, fontSize = 11.5.sp, lineHeight = 18.sp, color = InkSoft)
                                }
                            }
                            Spacer(Modifier.height(90.dp))
                        }
                    }
                }
            }

            // ============================================ 背诵记录
            else -> Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(AppLang.t("最近 30 次练习", "Last 30 sessions"), fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
                    Text(AppLang.t("已掌握 ${state.data.wordKnown.size} 词", "Known ${state.data.wordKnown.size}"), fontFamily = Sans, fontSize = 11.sp, color = Teal)
                }
                Spacer(Modifier.height(8.dp))
                val hist = state.data.wordHistory
                if (hist.isEmpty()) {
                    EmptyWordHint(AppLang.t("还没有练习记录", "No history yet"), AppLang.t("完成一轮默写、选择或段落检查后会记在这里。", "Finish a round and it will show up here."))
                } else {
                    LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 110.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(hist) { line ->
                            val p = line.split('|')
                            val date = p.getOrNull(0).orEmpty(); val deck = p.getOrNull(1).orEmpty(); val mode = p.getOrNull(2).orEmpty(); val score = p.getOrNull(3).orEmpty()
                            val parts = score.split('/')
                            val ok = (parts.getOrNull(0)?.toIntOrNull() ?: 0) >= (parts.getOrNull(1)?.toIntOrNull() ?: 1) * 0.8
                            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(CardWhite).padding(horizontal = 13.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(7.dp).clip(CircleShape).background(if (ok) Teal else Coral))
                                Spacer(Modifier.width(9.dp))
                                Column(Modifier.weight(1f)) {
                                    Text("$deck · $mode", fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Ink, maxLines = 1)
                                    Text(date, fontFamily = Sans, fontSize = 10.sp, color = InkFaint)
                                }
                                Text(score, fontFamily = Display, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = if (ok) Teal else Coral)
                            }
                        }
                    }
                }
            }
        }
    }

    // AI 关卡弹窗
    if (showAi) {
        AlertDialog(
            onDismissRequest = { if (!aiRunning) showAi = false },
            containerColor = CardWhite, shape = RoundedCornerShape(28.dp),
            title = { Text(AppLang.t("AI 生成关卡", "AI deck generator"), fontFamily = Sans, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink) },
            text = {
                Column {
                    Text(AppLang.t("给一个主题，用你自己配置的模型生成一套词卡，直接进默写、选择和闪卡。", "Give a topic; your own model generates a deck for spelling, choice and flashcards."), fontFamily = Sans, fontSize = 11.5.sp, lineHeight = 17.sp, color = InkSoft)
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = topic, onValueChange = { topic = it.take(30) }, modifier = Modifier.fillMaxWidth(), singleLine = true,
                        placeholder = { Text(AppLang.t("例如：酶学 · 六级核心 · 细胞生物学", "e.g. Enzymology · CET-6 core · Cell biology"), fontFamily = Sans, fontSize = 12.sp, color = InkFaint) },
                        shape = RoundedCornerShape(14.dp),
                        textStyle = androidx.compose.ui.text.TextStyle(fontFamily = Sans, fontSize = 13.sp, color = Ink),
                        colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = com.zhaoxi.app.ui.theme.Ink, unfocusedTextColor = com.zhaoxi.app.ui.theme.Ink, focusedBorderColor = Ink, unfocusedBorderColor = Line, focusedContainerColor = Paper, unfocusedContainerColor = Paper, cursorColor = Coral)
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        listOf(10, 15, 20).forEach { n ->
                            val on = aiCount == n
                            Box(Modifier.clip(RoundedCornerShape(50)).background(if (on) InkSolid else PaperDeep).clickable { aiCount = n }.padding(horizontal = 14.dp, vertical = 8.dp)) {
                                Text("$n", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = if (on) Lime else InkSoft)
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(AppLang.t("模型：${aiConfig.model.ifBlank { "未配置" }}；生成结果只存本机，可在关卡条切换。", "Model: ${aiConfig.model.ifBlank { "not set" }}; stored on this device only."), fontFamily = Sans, fontSize = 10.sp, color = InkFaint)
                }
            },
            confirmButton = {
                Box(Modifier.clip(RoundedCornerShape(50)).background(if (aiRunning || topic.isBlank()) PaperDeep else InkSolid).clickable(enabled = !aiRunning && topic.isNotBlank()) {
                    aiRunning = true
                    scope.launch {
                        val res = WordGen.generate(aiConfig, topic.trim(), aiCount)
                        aiRunning = false
                        res.onSuccess { list ->
                            val added = state.addWordCards(list)
                            val deckName = list.firstOrNull()?.deck.orEmpty()
                            if (deckName.isNotBlank()) selected = (selDecks - "Unit 1") + deckName
                            showAi = false
                            onBanner(AppLang.t("已生成 $added 词 · 关卡「$deckName」", "Generated $added words · deck \"$deckName\""))
                        }.onFailure { onBanner(AppLang.t("生成失败：${it.message ?: "请检查模型或网络"}", "Failed: ${it.message ?: "check model or network"}")) }
                    }
                }.padding(horizontal = 18.dp, vertical = 10.dp)) {
                    Text(if (aiRunning) AppLang.t("生成中…", "Generating…") else AppLang.t("生成", "Generate"), fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (aiRunning || topic.isBlank()) InkFaint else Lime)
                }
            },
            dismissButton = {
                Box(Modifier.clip(RoundedCornerShape(50)).clickable(enabled = !aiRunning) { showAi = false }.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Text(AppLang.t("取消", "Cancel"), fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = InkSoft)
                }
            }
        )
    }
}

@Composable
private fun EmptyWordHint(title: String, desc: String) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(CardWhite).border(1.dp, Line.copy(alpha = 0.8f), RoundedCornerShape(24.dp)).padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(title, fontFamily = Sans, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Ink)
        Spacer(Modifier.height(5.dp))
        Text(desc, fontFamily = Sans, fontSize = 11.5.sp, lineHeight = 18.sp, color = InkSoft, textAlign = TextAlign.Center)
    }
}


/** 逐字母默写格：一个字母占一格，下划线提示长度；透明输入层负责接收键盘输入（含实体键盘 Enter 提交）。 */
@Composable
private fun LetterSpellBox(answer: String, length: Int, enabled: Boolean, onAnswer: (String) -> Unit, onDone: () -> Unit) {
    val n = length.coerceIn(1, 24)
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    Box(Modifier.fillMaxWidth().height(56.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
            for (i in 0 until n) {
                val ch = answer.getOrNull(i)
                Box(
                    Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(10.dp))
                        .background(if (ch != null) LimeSoft else Paper)
                        .border(1.dp, if (ch != null) Teal else Line, RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(ch?.toString() ?: "", fontFamily = Sans, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Ink)
                }
            }
        }
        androidx.compose.foundation.text.BasicTextField(
            value = answer,
            onValueChange = { raw ->
                if (enabled) onAnswer(raw.filter { c -> c.isLetter() || c == ' ' || c == '-' || c == '\'' }.take(n))
            },
            enabled = enabled,
            singleLine = true,
            modifier = Modifier.fillMaxWidth().height(56.dp).focusRequester(focus),
            textStyle = androidx.compose.ui.text.TextStyle(color = Color.Transparent, fontSize = 1.sp),
            cursorBrush = androidx.compose.ui.graphics.SolidColor(Color.Transparent),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onDone() })
        )
    }
    LaunchedEffect(n, enabled) { if (enabled) runCatching { focus.requestFocus() } }
}
