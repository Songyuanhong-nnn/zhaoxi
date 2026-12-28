package com.zhaoxi.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhaoxi.app.guide.GuideCatalog
import com.zhaoxi.app.guide.GuideChecks
import com.zhaoxi.app.guide.GuideGroup
import com.zhaoxi.app.guide.GuideStepId
import com.zhaoxi.app.guide.GuideStepSpec
import com.zhaoxi.app.ui.AppLang
import com.zhaoxi.app.ui.components.Text
import com.zhaoxi.app.ui.components.blockTouches
import com.zhaoxi.app.ui.theme.OnLime
import com.zhaoxi.app.ui.theme.Amber
import com.zhaoxi.app.ui.theme.AmberSoft
import com.zhaoxi.app.ui.theme.CardWhite
import com.zhaoxi.app.ui.theme.Coral
import com.zhaoxi.app.ui.theme.CoralSoft
import com.zhaoxi.app.ui.theme.Ink
import com.zhaoxi.app.ui.theme.InkSoft
import com.zhaoxi.app.ui.theme.InkSolid
import com.zhaoxi.app.ui.theme.Lime
import com.zhaoxi.app.ui.theme.LimeSoft
import com.zhaoxi.app.ui.theme.Line
import com.zhaoxi.app.ui.theme.Paper
import com.zhaoxi.app.ui.theme.PaperDeep
import com.zhaoxi.app.ui.theme.Sans
import com.zhaoxi.app.ui.theme.Teal
import com.zhaoxi.app.ui.theme.TealSoft
import com.zhaoxi.app.ui.theme.Violet
import com.zhaoxi.app.ui.theme.VioletSoft
import kotlinx.coroutines.delay

/**
 * v2.7.9 · 配置向导：自动识别机型 / 系统（HyperOS / HarmonyOS / ColorOS / OriginOS / One UI …），
 * 点任意一步 → 自动跳到这台机器对应的设置页，并在屏幕上方浮出引导卡（[com.zhaoxi.app.guide.GuideOverlayService]）
 * 写清楚该点哪里；应用内步骤（AI 接口 / MCP）直接打开对应页面。从系统设置回来后每 0.8s 重查状态。
 */
@Composable
fun SetupGuideScreen(
    onClose: () -> Unit,
    onSystemStep: (GuideStepId) -> Unit,
    onInAppStep: (GuideStepId) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val rom = remember { GuideChecks.deviceRom(context) }
    var tick by remember { mutableIntStateOf(0) }
    val zh = AppLang.code != "en"
    LaunchedEffect(Unit) {
        while (true) {
            delay(800)
            tick++
        }
    }
    val steps = remember(rom) { GuideCatalog.visibleSteps(rom.rom) }
    val status: Map<GuideStepId, Boolean> = remember(tick, rom) {
        steps.associate { it.id to GuideChecks.isSatisfied(context, it.id) }
    }
    val done = status.values.count { it }

    Column(modifier.fillMaxSize().background(Paper).statusBarsPadding().navigationBarsPadding().blockTouches()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.size(38.dp).clip(CircleShape).background(CardWhite).border(1.dp, Line, CircleShape)
                    .clickable { onClose() },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.ArrowBack, AppLang.t("返回", "Back"), tint = Ink, modifier = Modifier.size(19.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(AppLang.t("配置向导", "Setup guide"), fontFamily = Sans, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Ink)
                Text(
                    AppLang.t("自动识别你的手机系统，点一下就跳到对应设置页，并在屏幕上浮卡教你怎么点", "Detects your phone's ROM, jumps to the right settings page and floats a guide card telling you where to tap"),
                    fontFamily = Sans, fontSize = 11.sp, color = InkSoft, maxLines = 2
                )
            }
            Box(
                Modifier.clip(RoundedCornerShape(50)).background(if (done == steps.size) Lime else CardWhite)
                    .border(1.dp, Line, RoundedCornerShape(50)).padding(horizontal = 11.dp, vertical = 6.dp)
            ) {
                Text("$done / ${steps.size}", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (done == steps.size) OnLime else Ink)
            }
        }
        Spacer(Modifier.height(10.dp))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(bottom = 14.dp)) {
            // 已识别机型 + 悬浮引导说明
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(CardWhite)
                    .border(1.dp, Line.copy(alpha = 0.8f), RoundedCornerShape(22.dp)).padding(14.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(34.dp).clip(RoundedCornerShape(12.dp)).background(TealSoft), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.SystemUpdateAlt, null, tint = Teal, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(AppLang.t("已识别你的手机", "Detected your phone"), fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft)
                        Text(rom.displayName, fontFamily = Sans, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    if (status[GuideStepId.OVERLAY] == true) {
                        AppLang.t("已开启悬浮引导：点下面任意一步都会跳到对应页面，屏幕上方有引导卡（按住卡片可拖开）。", "Floating guide is on: tapping any step jumps to the right page with a draggable guide card on top.")
                    } else {
                        AppLang.t("建议先开「悬浮引导」：允许后，去系统设置时屏幕上方会浮出操作卡，一步步教你点哪里；没开也会跳页，只是没有悬浮提示。", "Turn on “Floating guide” first: after allowing it, a draggable card appears over Settings telling you where to tap. Without it, pages still open — just without the floating hint.")
                    },
                    fontFamily = Sans, fontSize = 11.sp, lineHeight = 16.sp, color = InkSoft
                )
            }
            Spacer(Modifier.height(12.dp))

            listOf(
                GuideGroup.SYSTEM to AppLang.t("系统设置（点一下自动跳到对应页面）", "System settings (tap to jump)"),
                GuideGroup.IN_APP to AppLang.t("应用内配置（直接打开对应页面）", "In-app config (opens the page)")
            ).forEach { (group, label) ->
                Text(
                    label, fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = InkSoft,
                    modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = 7.dp)
                )
                steps.filter { it.group == group }.forEach { spec ->
                    GuideStepRow(
                        spec = spec,
                        done = status[spec.id] == true,
                        zh = zh,
                        onClick = { if (spec.group == GuideGroup.SYSTEM) onSystemStep(spec.id) else onInAppStep(spec.id) },
                        onMarkManual = if (spec.id == GuideStepId.AUTOSTART && status[spec.id] != true) {
                            { GuideChecks.markAutostartDone(context); tick++ }
                        } else null
                    )
                    Spacer(Modifier.height(8.dp))
                }
                Spacer(Modifier.height(8.dp))
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                Modifier.height(48.dp).clip(RoundedCornerShape(18.dp)).background(CardWhite)
                    .border(1.dp, Line, RoundedCornerShape(18.dp)).clickable { tick++ }.padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(AppLang.t("重新检测", "Re-check"), fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Ink)
            }
            Box(
                Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(18.dp)).background(InkSolid).clickable { onClose() },
                contentAlignment = Alignment.Center
            ) {
                Text(AppLang.t("完成", "Done"), fontFamily = Sans, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
        }
    }
}

@Composable
private fun GuideStepRow(
    spec: GuideStepSpec,
    done: Boolean,
    zh: Boolean,
    onClick: () -> Unit,
    onMarkManual: (() -> Unit)?
) {
    val (tint, soft) = guideStepColors(spec.id)
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(CardWhite)
            .border(1.dp, if (done) Lime.copy(alpha = 0.85f) else Line.copy(alpha = 0.8f), RoundedCornerShape(22.dp))
            .clickable(onClick = onClick).padding(13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(38.dp).clip(RoundedCornerShape(13.dp)).background(soft), contentAlignment = Alignment.Center) {
            Icon(guideStepIcon(spec.id), null, tint = tint, modifier = Modifier.size(19.dp))
        }
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Text(if (zh) spec.titleZh else spec.titleEn, fontFamily = Sans, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Ink)
            Text(
                if (zh) spec.descZh else spec.descEn,
                fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, color = InkSoft, maxLines = 3, overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            Box(
                Modifier.clip(RoundedCornerShape(50)).background(if (done) LimeSoft else InkSolid).padding(horizontal = 11.dp, vertical = 7.dp)
            ) {
                Text(
                    if (done) AppLang.t("已就绪", "Ready") else AppLang.t("去开启", "Open"),
                    fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (done) Teal else Color.White
                )
            }
            if (onMarkManual != null) {
                Spacer(Modifier.height(5.dp))
                Text(
                    AppLang.t("我已开启", "I've enabled it"), fontFamily = Sans, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = InkSoft,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(PaperDeep).clickable(onClick = onMarkManual)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}

private fun guideStepIcon(id: GuideStepId): ImageVector = when (id) {
    GuideStepId.OVERLAY -> Icons.Rounded.Widgets
    GuideStepId.ACCESSIBILITY -> Icons.Rounded.TouchApp
    GuideStepId.NOTIFICATIONS -> Icons.Rounded.NotificationsActive
    GuideStepId.BATTERY -> Icons.Rounded.BatteryChargingFull
    GuideStepId.AUTOSTART -> Icons.Rounded.RestartAlt
    GuideStepId.EXACT_ALARM -> Icons.Rounded.Alarm
    GuideStepId.USAGE_ACCESS -> Icons.Rounded.Timer
    GuideStepId.UNKNOWN_SOURCES -> Icons.Rounded.SystemUpdateAlt
    GuideStepId.AI_CONFIG -> Icons.Rounded.AutoAwesome
    GuideStepId.MCP_SYNC -> Icons.Rounded.Refresh
}

private fun guideStepColors(id: GuideStepId): Pair<Color, Color> = when (id) {
    GuideStepId.OVERLAY -> Teal to TealSoft
    GuideStepId.ACCESSIBILITY -> Teal to TealSoft
    GuideStepId.NOTIFICATIONS -> Coral to CoralSoft
    GuideStepId.BATTERY -> Teal to TealSoft
    GuideStepId.AUTOSTART -> Amber to AmberSoft
    GuideStepId.EXACT_ALARM -> Violet to VioletSoft
    GuideStepId.USAGE_ACCESS -> Amber to AmberSoft
    GuideStepId.UNKNOWN_SOURCES -> Coral to CoralSoft
    GuideStepId.AI_CONFIG -> Violet to VioletSoft
    GuideStepId.MCP_SYNC -> Teal to TealSoft
}
