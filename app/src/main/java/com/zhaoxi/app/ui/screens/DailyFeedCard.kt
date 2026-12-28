package com.zhaoxi.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhaoxi.app.data.DailyFeedService
import com.zhaoxi.app.data.FeedItem
import com.zhaoxi.app.data.Profile
import com.zhaoxi.app.ui.components.AnimatedAppDialog
import com.zhaoxi.app.ui.components.Text
import com.zhaoxi.app.ui.theme.AmberSoft
import com.zhaoxi.app.ui.theme.CardWhite
import com.zhaoxi.app.ui.theme.Coral
import com.zhaoxi.app.ui.theme.Ink
import com.zhaoxi.app.ui.theme.InkFaint
import com.zhaoxi.app.ui.theme.InkSoft
import com.zhaoxi.app.ui.theme.InkSolid
import com.zhaoxi.app.ui.theme.Line
import com.zhaoxi.app.ui.theme.Lime
import com.zhaoxi.app.ui.theme.Paper
import com.zhaoxi.app.ui.theme.PaperDeep
import com.zhaoxi.app.ui.theme.Sans
import com.zhaoxi.app.ui.theme.Teal
import com.zhaoxi.app.ui.theme.TealSoft
import kotlinx.coroutines.launch

/**
 * v2.14：今日底部「为你推荐 · 新闻与实用知识」卡。
 * 默认只展示 3 条精简条目，点「展开」再看更多；按档案（学段/专业/兴趣）自动匹配方向，可手动切方向。
 */
@Composable
fun DailyFeedCard(profile: Profile) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var interestOverride by remember {
        mutableStateOf(ctx.getSharedPreferences("zhaoxi_daily_feed_ui", android.content.Context.MODE_PRIVATE).getString("tab", "auto") ?: "auto")
    }
    var items by remember { mutableStateOf(DailyFeedService.cached(ctx)) }
    var label by remember { mutableStateOf("按档案推荐") }
    var loading by remember { mutableStateOf(false) }
    var refreshMsg by remember { mutableStateOf("") }
    var showAll by remember { mutableStateOf(false) }
    var batchOffset by remember { mutableIntStateOf(0) }
    var detail by remember { mutableStateOf<FeedItem?>(null) }

    fun refresh(force: Boolean) {
        if (loading) return
        loading = true
        scope.launch {
            val (list, lab) = DailyFeedService.load(ctx, profile, interestOverride, forceRefresh = force)
            items = list; label = lab
            loading = false
            if (force) refreshMsg = if (list.any { it.source == "朝夕实用知识卡" } && list.all { it.source == "朝夕实用知识卡" }) "离线知识卡（网络恢复后可刷新新闻）" else "已更新"
        }
    }

    LaunchedEffect(interestOverride, profile) { batchOffset = 0; refresh(false) }

    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(CardWhite)
            .border(1.dp, Line, RoundedCornerShape(26.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("📰 为你推荐 · 新闻与实用知识", fontFamily = Sans, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Ink)
                Text("依据档案「${profile.stage.ifBlank { "未设学段" }} · ${profile.major.ifBlank { "通用" }}」方向推荐", fontFamily = Sans, fontSize = 10.sp, color = InkFaint)
            }
            Text(if (loading) "加载中" else "刷新", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Teal,
                modifier = Modifier.clickable(enabled = !loading) { refreshMsg = ""; refresh(true) }.padding(horizontal = 6.dp, vertical = 4.dp))
        }

        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            DailyFeedService.INTEREST_TABS.forEach { (k, labelText) ->
                val on = interestOverride == k
                Box(
                    Modifier.clip(RoundedCornerShape(50)).background(if (on) InkSolid else PaperDeep)
                        .clickable {
                            interestOverride = k
                            ctx.getSharedPreferences("zhaoxi_daily_feed_ui", android.content.Context.MODE_PRIVATE).edit().putString("tab", k).apply()
                        }.padding(horizontal = 10.dp, vertical = 5.dp)
                ) { Text(labelText, fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (on) Lime else InkSoft) }
            }
        }

        if (items.isEmpty() && loading) {
            Text("正在获取今天的新闻与实用知识…", fontFamily = Sans, fontSize = 11.sp, color = InkSoft)
        } else {
            val ordered = if (items.isEmpty()) emptyList() else items.mapIndexed { i, it -> items[(i + batchOffset) % items.size] }
            val shown = if (showAll) ordered.take(12) else ordered.take(3)
            shown.forEach { it ->
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Paper).clickable { detail = it }.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.clip(RoundedCornerShape(50)).background(TealSoft).padding(horizontal = 7.dp, vertical = 2.dp)) {
                            Text(it.tagLabel.take(8), fontFamily = Sans, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Teal)
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(it.source, fontFamily = Sans, fontSize = 9.5.sp, color = InkFaint)
                    }
                    Text(it.title, fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Ink, lineHeight = 17.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (showAll) "收起为 3 条 ∧" else "展开更多 ∨", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Teal,
                    modifier = Modifier.clickable { showAll = !showAll }.padding(vertical = 4.dp))
                if (items.size > 3) {
                    Text("换一批", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = InkSoft,
                        modifier = Modifier.clickable { batchOffset = (batchOffset + 3) % items.size }.padding(vertical = 4.dp))
                }
                if (refreshMsg.isNotBlank()) Text(refreshMsg, fontFamily = Sans, fontSize = 10.sp, color = InkFaint)
            }
        }
    }

    detail?.let { d ->
        AnimatedAppDialog(onDismissRequest = { detail = null }) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(CardWhite).padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(d.source + " · " + d.tagLabel, fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Teal)
                Text(d.title, fontFamily = Sans, fontSize = 16.sp, fontWeight = FontWeight.Bold, lineHeight = 23.sp, color = Ink)
                if (d.summary.isNotBlank() && d.summary !in d.title && !d.summary.startsWith("今日要闻")) {
                    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Paper).padding(11.dp)) {
                        Text(d.summary, fontFamily = Sans, fontSize = 12.sp, lineHeight = 19.sp, color = InkSoft)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f).clip(RoundedCornerShape(50)).background(PaperDeep).clickable { detail = null }.padding(vertical = 11.dp), contentAlignment = Alignment.Center) {
                        Text("关闭", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink)
                    }
                    if (d.url.startsWith("http")) {
                        Box(Modifier.weight(1f).clip(RoundedCornerShape(50)).background(InkSolid).clickable {
                            runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(d.url))) }
                        }.padding(vertical = 11.dp), contentAlignment = Alignment.Center) {
                            Text("打开原文 ›", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Lime)
                        }
                    }
                }
            }
        }
    }
}
