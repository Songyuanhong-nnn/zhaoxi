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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhaoxi.app.town.RegionSpec
import com.zhaoxi.app.town.TownRegions
import com.zhaoxi.app.ui.components.AnimatedAppDialog
import com.zhaoxi.app.ui.components.PressBox
import com.zhaoxi.app.ui.components.Text
import com.zhaoxi.app.ui.theme.CardWhite
import com.zhaoxi.app.ui.theme.Ink
import com.zhaoxi.app.ui.theme.InkSoft
import com.zhaoxi.app.ui.theme.InkSolid
import com.zhaoxi.app.ui.theme.Lime
import com.zhaoxi.app.ui.theme.OnLime
import com.zhaoxi.app.ui.theme.Paper
import com.zhaoxi.app.ui.theme.Sans

/** 秘境区域导览：展示 4 个开发区域的境界解锁条件、特色模型与前往按钮。 */
@Composable
fun RegionGuideDialog(
    tier: Int,
    focusRegionId: String? = null,
    onVisit: (RegionSpec) -> Unit,
    onClose: () -> Unit
) {
    AnimatedAppDialog(onDismissRequest = onClose) {
        Column(
            Modifier.fillMaxWidth().heightIn(max = 620.dp)
                .clip(RoundedCornerShape(24.dp)).background(CardWhite)
                .border(1.dp, com.zhaoxi.app.ui.theme.Line, RoundedCornerShape(24.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("🏰 秘境区域开发与境界", fontFamily = Sans, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Ink)
                    Text("当前 ${TownRegions.realmTitle(tier)}（Lv.$tier）· 每摆 4 件器物提升一境", fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft)
                }
                Box(Modifier.clip(RoundedCornerShape(50)).background(Paper).clickable(onClick = onClose).padding(horizontal = 11.dp, vertical = 5.dp)) {
                    Text("✕", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink)
                }
            }

            LazyColumn(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                items(TownRegions.ALL.size, key = { TownRegions.ALL[it].id }) { idx ->
                    val r = TownRegions.ALL[idx]
                    val unlocked = TownRegions.canEnter(r, tier)
                    val highlight = focusRegionId == r.id
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                            .background(if (highlight) Paper else Paper)
                            .border(if (highlight) 2.dp else 1.dp, if (highlight) Color(r.color) else com.zhaoxi.app.ui.theme.Line, RoundedCornerShape(16.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${r.glyph} ${r.zh}", fontFamily = Sans, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
                            Box(
                                Modifier.clip(RoundedCornerShape(50)).background(if (unlocked) Color(0xFFDDF7E4) else Color(0xFFF3E8FF)).padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    if (unlocked) "✓ 已解锁" else "🔒 ${TownRegions.realmTitle(r.minTier)}",
                                    fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (unlocked) Color(0xFF1E7A3C) else Color(0xFF6B21A8)
                                )
                            }
                        }
                        Text(r.descZh, fontFamily = Sans, fontSize = 11.sp, lineHeight = 16.sp, color = InkSoft)
                        Text(
                            if (unlocked) "结界光幕已开启，可随时自由出入采集与游玩。" else "门口立有结界柱与红白路障，解锁前无法穿越；前往可先看路障与区域位置。",
                            fontFamily = Sans, fontSize = 10.sp, color = if (unlocked) Color(0xFF2E7D32) else Color(0xFF8A5A00)
                        )
                        Spacer(Modifier.width(1.dp))
                        PressBox(
                            onClick = { onVisit(r) },
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(11.dp)).background(if (unlocked) InkSolid else Paper).padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(if (unlocked) "前往 ${r.zh} 逛逛" else "到结界门口看看解锁条件", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = if (unlocked) Lime else Ink)
                        }
                    }
                }
            }
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(Paper).clickable(onClick = onClose).padding(vertical = 9.dp), contentAlignment = Alignment.Center) {
                Text("关闭导览", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink)
            }
        }
    }
}
