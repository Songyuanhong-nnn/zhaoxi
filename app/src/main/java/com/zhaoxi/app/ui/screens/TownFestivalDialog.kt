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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhaoxi.app.data.TownFestival
import com.zhaoxi.app.data.TownParty
import com.zhaoxi.app.data.TownTheme
import com.zhaoxi.app.ui.components.AnimatedAppDialog
import com.zhaoxi.app.ui.components.PressBox
import com.zhaoxi.app.ui.components.Text
import com.zhaoxi.app.ui.theme.CardWhite
import com.zhaoxi.app.ui.theme.Coral
import com.zhaoxi.app.ui.theme.Display
import com.zhaoxi.app.ui.theme.Ink
import com.zhaoxi.app.ui.theme.InkSoft
import com.zhaoxi.app.ui.theme.InkSolid
import com.zhaoxi.app.ui.theme.Lime
import com.zhaoxi.app.ui.theme.OnLime
import com.zhaoxi.app.ui.theme.Paper
import com.zhaoxi.app.ui.theme.PaperDeep
import com.zhaoxi.app.ui.theme.Sans

/** 节庆活动面板：中国节日优先分组 + 世界大节分组，支持戴圣诞帽、喷彩带、领姜饼与任意节日场景预览。 */
@Composable
fun FestivalPartyDialog(
    activeTheme: TownTheme,
    isPreview: Boolean,
    santaHat: Boolean,
    gingerbreadClaimed: Boolean = false,
    onClaimGingerbread: () -> Unit = {},
    onPreviewTheme: (TownTheme?) -> Unit,
    onClearPreview: () -> Unit,
    onToggleSantaHat: () -> Unit,
    onCheer: () -> Unit,
    onClose: () -> Unit
) {
    val today = java.time.LocalDate.now()
    val realInfo = TownFestival.infoFor(today)

    AnimatedAppDialog(onDismissRequest = onClose) {
        Column(
            Modifier.fillMaxWidth().heightIn(max = 650.dp)
                .clip(RoundedCornerShape(26.dp)).background(CardWhite)
                .border(1.dp, com.zhaoxi.app.ui.theme.Line, RoundedCornerShape(26.dp))
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("🎉 节庆活动 · 22 个中外节日", fontFamily = Display, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
                Box(Modifier.clip(RoundedCornerShape(50)).background(Paper).clickable(onClick = onClose).padding(horizontal = 12.dp, vertical = 6.dp), contentAlignment = Alignment.Center) {
                    Text("✕", fontFamily = Sans, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Ink)
                }
            }

            Column(
                Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Paper).padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            (if (activeTheme != TownTheme.NONE) TownParty.labelShort(activeTheme) else "日常时光") + (if (isPreview) " · 预览中" else " · 今日镇景"),
                            fontFamily = Sans, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f)
                        )
                        if (isPreview) {
                            Box(Modifier.clip(RoundedCornerShape(50)).background(Lime).clickable(onClick = onClearPreview).padding(horizontal = 9.dp, vertical = 4.dp)) {
                                Text("恢复真实日期", fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = OnLime)
                            }
                        }
                    }
                    Text(TownParty.decorDesc(activeTheme), fontFamily = Sans, fontSize = 11.sp, lineHeight = 16.sp, color = InkSoft)
                    TownParty.festivalBlessing(activeTheme)?.let { (zh, _) ->
                        Text("居民祝福：「$zh」", fontFamily = Sans, fontSize = 11.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, color = Ink)
                    }
                    if (realInfo != null && !isPreview) {
                        Text("真实节期：${realInfo.dateText}", fontFamily = Sans, fontSize = 10.sp, color = InkSoft)
                    }
                }

                PressBox(
                    onClick = onToggleSantaHat,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (santaHat) Lime else InkSolid).padding(vertical = 11.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(if (santaHat) "🎄 圣诞帽已戴上（点击摘下）" else "🎄 申领并戴上圣诞帽", fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = if (santaHat) OnLime else Lime)
                }

                if (activeTheme == TownTheme.CHRISTMAS) {
                    PressBox(
                        onClick = onClaimGingerbread,
                        enabled = !gingerbreadClaimed,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(PaperDeep).padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(if (gingerbreadClaimed) "🍪 今日圣诞姜饼已领过啦（明天再来）" else "🍪 领一块面包房限定圣诞姜饼（放进背包）", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = if (gingerbreadClaimed) InkSoft else Ink)
                    }
                }

                PressBox(
                    onClick = onCheer,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Lime).padding(vertical = 11.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("🎊 拿彩花球喷彩带庆祝（周围居民会送祝福）", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = OnLime)
                }

                Text("🇨🇳 中国传统与公共节日（14 个，点任意节日预览装扮）", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Ink)
                FestivalChipGrid(TownFestival.CHINESE_THEMES, activeTheme, isPreview, onPreviewTheme)

                Text("🌍 世界与国际大节（8 个）", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Ink)
                FestivalChipGrid(TownFestival.WORLD_THEMES, activeTheme, isPreview, onPreviewTheme)

                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Paper).padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("接下来真实节期（中国节日优先匹配）", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Ink)
                    TownFestival.upcoming(today, 7).forEach { u ->
                        Text(
                            "${u.info.zh} · ${u.info.dateText}" + if (u.ongoing) "（进行中）" else "（${u.daysLeft} 天后）",
                            fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, color = if (u.ongoing) Coral else InkSoft
                        )
                    }
                }
            }

            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(InkSolid).clickable(onClick = onClose).padding(vertical = 11.dp), contentAlignment = Alignment.Center) {
                Text("回小镇接着逛", fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Lime)
            }
        }
    }
}

@Composable
private fun FestivalChipGrid(
    themes: List<TownTheme>,
    activeTheme: TownTheme,
    isPreview: Boolean,
    onPreviewTheme: (TownTheme?) -> Unit
) {
    themes.chunked(2).forEach { pair ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            pair.forEach { th ->
                val on = activeTheme == th
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                        .background(if (on) InkSolid else Paper)
                        .clickable { onPreviewTheme(if (isPreview && activeTheme == th) null else th) }
                        .padding(vertical = 9.dp, horizontal = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        TownParty.labelShort(th),
                        fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (on) Lime else Ink, maxLines = 1
                    )
                }
            }
            if (pair.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}
