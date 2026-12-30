package com.zhaoxi.app.ui.screens
import com.zhaoxi.app.ui.components.AnimatedAppDialog

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.zhaoxi.app.focus.NOISE_PRESETS
import com.zhaoxi.app.focus.WhiteNoise
import com.zhaoxi.app.ui.AppLang
import com.zhaoxi.app.ui.components.Text
import com.zhaoxi.app.ui.theme.CardWhite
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

@Composable
fun WhiteNoiseDialog(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    remember { WhiteNoise.restorePrefs(ctx); true }
    var selected by remember { mutableStateOf(WhiteNoise.selected) }
    var playing by remember { mutableStateOf(WhiteNoise.playingNow) }
    var vol by remember { mutableFloatStateOf(WhiteNoise.volume) }
    var timerMin by remember { mutableIntStateOf(0) }
    var tick by remember { mutableIntStateOf(0) }
    var showSources by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            playing = WhiteNoise.playingNow
            if (timerMin > 0 && WhiteNoise.remainingMs() == 0L) { timerMin = 0; playing = false }
            tick++
        }
    }

    fun apply(next: Set<String>, autoPlay: Boolean = true) {
        selected = next
        WhiteNoise.setSelected(selected)
        if (autoPlay || WhiteNoise.playingNow) { WhiteNoise.start(); playing = true }
        WhiteNoise.savePrefs(ctx)
    }

    AnimatedAppDialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).clip(RoundedCornerShape(28.dp)).background(Paper)
                .border(1.dp, Line, RoundedCornerShape(28.dp)).padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(AppLang.t("白噪音 · 自由选 / 混音", "Ambient sound mixer"), fontFamily = Sans, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Ink)
                    Text(AppLang.t("公共领域真实环境录音 · 本地离线混音，含电视雪花屏原声。", "Real CC0 public-domain recordings. Offline mixing, incl. TV static."), fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft)
                }
                Box(
                    Modifier.clip(RoundedCornerShape(50)).background(if (playing) InkSolid else TealSoft).clickable {
                        if (playing) { WhiteNoise.stop(); playing = false }
                        else { WhiteNoise.setSelected(selected); WhiteNoise.start(); playing = true }
                    }.padding(horizontal = 13.dp, vertical = 8.dp)
                ) { Text(if (playing) AppLang.t("停止", "Stop") else AppLang.t("播放", "Play"), fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = if (playing) Lime else Ink) }
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("雨夜暖炉" to setOf("rain", "fire"), "海边松林" to setOf("ocean", "wind"), "专注屏蔽" to setOf("brown", "rain"), "咖啡馆加班" to setOf("cafe", "pink")).forEach { (label, ids) ->
                    Box(Modifier.clip(RoundedCornerShape(50)).background(if (selected == ids) Lime else PaperDeep).clickable { apply(ids, autoPlay = true) }.padding(horizontal = 10.dp, vertical = 6.dp)) {
                        Text(label, fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = if (selected == ids) OnLime else Ink)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 310.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                val rows = NOISE_PRESETS.chunked(2)
                items(rows.size) { r ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        rows[r].forEach { p ->
                            val on = p.id in selected
                            Column(
                                Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(if (on) TealSoft else CardWhite)
                                    .border(1.2.dp, if (on) Teal else Line, RoundedCornerShape(16.dp))
                                    .clickable {
                                val nextSet = if (on) selected - p.id else selected + p.id
                                if (nextSet.isEmpty()) {
                                    selected = emptySet()
                                    WhiteNoise.setSelected(emptySet())
                                    WhiteNoise.stop()
                                    playing = false
                                    WhiteNoise.savePrefs(ctx)
                                } else apply(nextSet, autoPlay = true)
                            }
                                    .padding(horizontal = 10.dp, vertical = 9.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(p.glyph, fontFamily = Sans, fontSize = 17.sp)
                                    Spacer(Modifier.width(5.dp))
                                    Text(AppLang.t(p.zh, p.en), fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f), maxLines = 1)
                                    Text(if (on) "✓" else "+", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (on) Teal else InkFaint)
                                }
                                Spacer(Modifier.height(3.dp))
                                Text(p.descZh, fontFamily = Sans, fontSize = 9.sp, lineHeight = 13.sp, color = InkSoft, maxLines = 2)
                            }
                        }
                        if (rows[r].size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("🔊", fontFamily = Sans, fontSize = 14.sp)
                Slider(
                    value = vol, onValueChange = { vol = it; WhiteNoise.setVolume(it); WhiteNoise.savePrefs(ctx) },
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                    colors = SliderDefaults.colors(thumbColor = Teal, activeTrackColor = Teal, inactiveTrackColor = PaperDeep)
                )
                Text("${(vol * 100).toInt()}%", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Ink)
            }
            Spacer(Modifier.height(4.dp))
            Text(AppLang.t("定时自动关闭 · 适合睡觉时淡出", "Sleep timer · auto stop"), fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft)
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                listOf(0 to "不定时", 15 to "15分", 25 to "25分", 45 to "45分", 60 to "60分").forEach { (m, label) ->
                    val on = timerMin == m
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(50)).background(if (on) InkSolid else PaperDeep).clickable {
                            timerMin = m
                            WhiteNoise.setTimerMinutes(m)
                            if (m > 0 && !playing) { WhiteNoise.start(); playing = true }
                        }.padding(vertical = 7.dp), contentAlignment = Alignment.Center
                    ) { Text(label, fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = if (on) Lime else InkSoft) }
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                AppLang.t("🎙 音源与授权：CC0 公共领域真实录音（点击查看每条来源） ›", "🎙 Source & license: CC0 public-domain recordings ›"),
                fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Teal,
                modifier = Modifier.clickable { showSources = true }.padding(vertical = 4.dp)
            )
            Spacer(Modifier.height(4.dp))
            val rem = WhiteNoise.remainingMs()
            Text(
                if (timerMin > 0 && rem > 0L) AppLang.t("已选 ${selected.size} 种声音 · 约 ${(rem / 60000L) + 1} 分钟后自动停止", "Stopping in ${(rem / 60000L) + 1} min")
                else AppLang.t("当前已选 ${selected.size} 种声音" + if (playing) " · 播放中" else " · 未播放", "Selected ${selected.size}"),
                fontFamily = Sans, fontSize = 10.sp, color = Teal
            )
            Spacer(Modifier.height(10.dp))
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(InkSolid).clickable(onClick = onDismiss).padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                Text(AppLang.t("完成", "Done"), fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Lime)
            }
        }
    }
    if (showSources) NoiseSourcesDialog(onDismiss = { showSources = false })
}

private data class NoiseSourcePartRow(val part: Int, val author: String, val page: String)
private data class NoiseSourceRow(val id: String, val title: String, val author: String, val page: String, val license: String, val parts: List<NoiseSourcePartRow>)

@Composable
private fun NoiseSourcesDialog(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val items = remember {
        runCatching {
            val raw = ctx.assets.open("noise_sources.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
            val arr = org.json.JSONObject(raw).getJSONArray("items")
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val parr = o.optJSONArray("parts")
                val ps = if (parr != null) (0 until parr.length()).map { j ->
                    val po = parr.getJSONObject(j)
                    NoiseSourcePartRow(po.optInt("part", j + 1), po.optString("author"), po.optString("sourcePage"))
                } else emptyList()
                NoiseSourceRow(o.getString("id"), o.getString("title"), o.getString("author"), o.getString("sourcePage"), o.optString("license"), ps)
            }
        }.getOrDefault(emptyList())
    }
    AnimatedAppDialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).clip(RoundedCornerShape(26.dp)).background(Paper)
                .border(1.dp, Line, RoundedCornerShape(26.dp)).padding(16.dp)
        ) {
            Text(AppLang.t("音源与授权（真实录音，非程序合成）", "Sources & Licenses"), fontFamily = Sans, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Ink)
            Spacer(Modifier.height(4.dp))
            Text(
                AppLang.t("13 种音色全部为 CC0 真实录音：其中 12 种各含 3 个采样子片段（parts），经统一响度（-25 LUFS、峰值限幅）处理后随机交叉淡化播放；电视雪花白噪为作者 OwennewO 发布的 CC0 1.0 公共领域录音。每条录音均附原始来源页面链接与作者署名供溯源核对。", "All 13 sounds are CC0 real recordings: 12 scenes have 3 parts each, loudness-normalized and crossfaded in shuffle order; TV static is CC0 1.0 by OwennewO. Each clip links to its original source page for attribution."),
                fontFamily = Sans, fontSize = 10.sp, lineHeight = 15.sp, color = InkSoft
            )
            Spacer(Modifier.height(10.dp))
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 340.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(items.size) { i ->
                    val it = items[i]
                    val zhName = NOISE_PRESETS.firstOrNull { p -> p.id == it.id }?.zh ?: it.id
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(CardWhite)
                            .border(1.dp, Line, RoundedCornerShape(14.dp)).padding(10.dp)
                    ) {
                        Text(if (it.parts.size > 1) "$zhName · ${it.parts.size} 段随机轮换" else "$zhName · 单曲无缝循环", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Ink, maxLines = 1)
                        Spacer(Modifier.height(2.dp))
                        Text("作者：${it.author} · ${if (it.id == "white") "CC0 1.0" else "原页面授权"}", fontFamily = Sans, fontSize = 9.5.sp, color = InkSoft)
                        if (it.parts.size > 1) {
                            Row(Modifier.horizontalScroll(rememberScrollState())) {
                                it.parts.forEach { pr ->
                                    Text(
                                        AppLang.t("Part ${pr.part} 来源 ↗  ", "Part ${pr.part} ↗  "),
                                        fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Teal,
                                        modifier = Modifier.clickable {
                                            runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(pr.page))) }
                                        }.padding(vertical = 3.dp, horizontal = 2.dp)
                                    )
                                }
                            }
                        } else {
                            Text(
                                AppLang.t("查看官方原始页面 ↗", "Open official source page ↗"),
                                fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Teal,
                                modifier = Modifier.clickable {
                                    runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(it.page))) }
                                }.padding(vertical = 2.dp)
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(InkSolid).clickable(onClick = onDismiss).padding(vertical = 9.dp), contentAlignment = Alignment.Center) {
                Text(AppLang.t("知道了", "Got it"), fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Lime)
            }
        }
    }
}

