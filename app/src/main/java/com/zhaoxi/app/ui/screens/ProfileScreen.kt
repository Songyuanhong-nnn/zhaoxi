package com.zhaoxi.app.ui.screens
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn

import androidx.compose.animation.animateContentSize

import androidx.compose.animation.togetherWith

import com.zhaoxi.app.data.LocalPhoto
import com.zhaoxi.app.data.PhotoStore

import androidx.compose.material.icons.rounded.ArrowBack
import kotlinx.coroutines.launch

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Coffee
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.TrackChanges
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import com.zhaoxi.app.ui.components.Text
import com.zhaoxi.app.ui.components.tourAnchor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhaoxi.app.ai.AiConfig
import com.zhaoxi.app.data.Badges
import com.zhaoxi.app.data.DataExporter
import com.zhaoxi.app.data.TaskStore
import com.zhaoxi.app.data.iso
import com.zhaoxi.app.state.ZhaoxiState
import com.zhaoxi.app.ui.AppLang
import com.zhaoxi.app.ui.components.PermissionState
import com.zhaoxi.app.ui.theme.Amber
import com.zhaoxi.app.ui.theme.OnLime
import com.zhaoxi.app.ui.theme.AmberSoft
import com.zhaoxi.app.ui.theme.CardWhite
import com.zhaoxi.app.ui.theme.Coral
import com.zhaoxi.app.ui.theme.CoralSoft
import com.zhaoxi.app.ui.theme.Display
import com.zhaoxi.app.ui.theme.Ink
import com.zhaoxi.app.ui.theme.InkFaint
import com.zhaoxi.app.ui.theme.InkSoft
import com.zhaoxi.app.ui.theme.Lime
import com.zhaoxi.app.ui.theme.LimeSoft
import com.zhaoxi.app.ui.theme.Line
import com.zhaoxi.app.ui.theme.LineSoft
import com.zhaoxi.app.ui.theme.Paper
import com.zhaoxi.app.ui.theme.PaperDeep
import com.zhaoxi.app.ui.theme.Sans
import com.zhaoxi.app.ui.theme.Teal
import com.zhaoxi.app.ui.theme.TealStrong
import com.zhaoxi.app.ui.theme.TealSoft
import com.zhaoxi.app.ui.theme.Violet
import com.zhaoxi.app.ui.theme.VioletSoft
import com.zhaoxi.app.ui.theme.badgeIcon
import com.zhaoxi.app.ui.theme.parseHex
import java.time.LocalDate
import com.zhaoxi.app.ui.theme.InkSolid

@Composable
fun ProfileScreen(
    state: ZhaoxiState,
    permissionState: PermissionState,
    aiConfig: AiConfig,
    appVersion: String,
    updateChecking: Boolean,
    onRequestPermission: () -> Unit,
    onOpenPermissionCheck: () -> Unit,
    onOpenWidget: () -> Unit,
    onOpenHabits: () -> Unit,
    onOpenAiConfig: () -> Unit,
    onOpenCourses: () -> Unit,
    onOpenFocus: () -> Unit,
    onOpenWord: () -> Unit = {},
    onOpenRemote: () -> Unit = {},
    onOpenTool: (com.zhaoxi.app.data.ProjectItem) -> Unit = {},
    onReplayIntro: () -> Unit = {},
    openMcpRequest: Boolean = false,
    onMcpRequestHandled: () -> Unit = {},
    onOpenProfileEdit: () -> Unit,
    onCheckUpdate: () -> Unit,
    onOpenReleases: () -> Unit,
    onOpenRepo: () -> Unit,
    onOpenSponsor: () -> Unit,
    onBanner: (String) -> Unit,
    cloudEmail: String = "",
    cloudLoggedIn: Boolean = false,
    onOpenCloud: () -> Unit = {},
    onOpenCaptureWithText: (String) -> Unit = {},
    onOpenNotebook: () -> Unit = {},
    onOpenAccountManager: () -> Unit = {},
    onOpenFeedback: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val today = remember { LocalDate.now() }
    var sfxOn by remember { mutableStateOf(state.data.sfx) }
    var guardTick by remember { mutableIntStateOf(0) }
    val guardEnabled = remember(guardTick) { com.zhaoxi.app.notify.UsageGuard.isEnabled(context) }
    val guardPerm = remember(guardTick) { com.zhaoxi.app.notify.UsageGuard.hasPermission(context) }
    // v2.5.4：同步到手机日历（直接写 CalendarContract，不再导出 .ics 文件）
    val calPermLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants.isNotEmpty() && grants.values.all { it }) {
            Thread {
                val msg = runCatching { com.zhaoxi.app.sync.CalendarSync.sync(context, state.data.tasks) }
                    .getOrElse { "同步到手机日历失败：${it.message ?: "未知错误"}" }
                android.os.Handler(android.os.Looper.getMainLooper()).post { onBanner(msg) }
            }.start()
        } else {
            onBanner("需要「日历」权限才能写入手机日历（系统设置 → 应用 → 朝夕 → 权限）")
        }
    }
    val data = state.data
    val tasks = data.tasks
    val streak = TaskStore.streak(data.checkins, today)
    val best = TaskStore.bestStreak(data.checkins)
    val checked = today.iso() in data.checkins
    val doneAll = tasks.count { it.done }
    var showNameDialog by remember { mutableStateOf(false) }
    var showAvatarPicker by remember { mutableStateOf(false) }
    val avatarPrefs = remember { context.getSharedPreferences("zhaoxi_profile_ui", android.content.Context.MODE_PRIVATE) }
    val profileScope = androidx.compose.runtime.rememberCoroutineScope()
    val cloudSyncRev = com.zhaoxi.app.sync.CloudSyncBus.revision.intValue
    var layoutModeTick by remember { mutableStateOf(0) }
    var avatarPhoto by remember(cloudSyncRev) { mutableStateOf(avatarPrefs.getString("avatar_photo", "").orEmpty()) }
    var avatarEmoji by remember(cloudSyncRev) { mutableStateOf(avatarPrefs.getString("avatar_emoji", "").orEmpty()) }
    val avatarPickLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            val saved = PhotoStore.importUri(context, uri)
            if (saved != null) {
                avatarPhoto = saved; avatarEmoji = ""
                avatarPrefs.edit().putString("avatar_photo", saved).putString("avatar_emoji", "").apply()
                onBanner("头像已更新，正在同步到云端账号")
                if (com.zhaoxi.app.sync.CloudAuth.hasSession(context)) {
                    profileScope.launch { com.zhaoxi.app.sync.CloudSyncExtras.pushProfile(context, state, state.data.name.ifBlank { "同学" }, "", state.data.profile.stage, avatarImgDataUrl = "") }
                }
            } else onBanner("读取图片失败，换一张试试")
        }
    }
    var showClearDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var badgesOpen by rememberSaveable { mutableStateOf(false) }
    // 0 = 我的主页（学习 + 设置入口）；1 = 设置二级页（偏好与账号 / 数据与更新 / 开源与支持）
    var page by rememberSaveable { mutableIntStateOf(0) }
    var lastExport by remember { mutableStateOf<com.zhaoxi.app.data.ExportResult?>(null) }
    var pendingImport by remember { mutableStateOf<com.zhaoxi.app.data.AppData?>(null) }
    var showWhatsNew by remember { mutableStateOf(false) }
    var showMcpSync by remember { mutableStateOf(false) }
    var showPrivacyPolicy by remember { mutableStateOf(false) }
    var showMemories by remember { mutableStateOf(false) }
    var showReview by remember { mutableStateOf(false) }
    var toolTripOpen by remember { mutableStateOf(false) }
    var toolLeaveOpen by remember { mutableStateOf(false) }
    var toolMeetOpen by remember { mutableStateOf(false) }
    var toolPlaceOpen by remember { mutableStateOf(false) }
    var showSuggestDialog by remember { mutableStateOf(false) }
    var showDeviceLayout by remember { mutableStateOf(false) }
    var showToolsHub by remember { mutableStateOf(false) }
    var showHomeLayoutSettings by remember { mutableStateOf(false) }
    var bannerTick by remember { mutableStateOf(0) }
    var toolBillOpen by remember { mutableStateOf(false) }
    var toolAiBridgeOpen by remember { mutableStateOf(false) }
    var showGuardSettings by remember { mutableStateOf(false) }
    // v2.7.1：从首次导览的「去设置开启」跳过来时，直接打开设置页并弹出 MCP 对话框
    androidx.compose.runtime.LaunchedEffect(openMcpRequest) {
        if (openMcpRequest) {
            page = 1
            showMcpSync = true
            onMcpRequestHandled()
        }
    }

    val importLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val text = runCatching {
            context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
        }.getOrNull()
        val result = com.zhaoxi.app.data.DataExporter.parseBackup(text.orEmpty())
        if (result.success && result.data != null) {
            pendingImport = result.data
        } else {
            onBanner(result.message)
        }
    }

    fun openImport() {
        runCatching {
            importLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
        }.onFailure { onBanner("没有可用的文件选择器") }
    }

    // v2.14：设置页与主页各自独立的滚动状态 + AnimatedContent 过渡，彻底消除原来 snapTo(0.35f) 与复用滚动偏移引起的瞬间抖动
    androidx.compose.animation.AnimatedContent(
        targetState = page,
        modifier = modifier.fillMaxSize(),
        transitionSpec = {
            val forward = targetState > initialState
            (androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(240)) + androidx.compose.animation.slideInHorizontally(androidx.compose.animation.core.tween(280)) { if (forward) it / 5 else -it / 5 }) togetherWith
                (androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(180)) + androidx.compose.animation.slideOutHorizontally(androidx.compose.animation.core.tween(220)) { if (forward) -it / 6 else it / 6 })
        },
        label = "mePageSwitchSmooth"
    ) { targetPage ->
        val pageListState = remember(targetPage) { androidx.compose.foundation.lazy.LazyListState() }
    LazyColumn(
        state = pageListState,
        modifier = Modifier.fillMaxSize().background(Paper),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 158.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (targetPage == 1) {
            item(key = "settingsTop") {
                Row(
                    Modifier.fillMaxWidth().statusBarsPadding().padding(top = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier.size(38.dp).clip(androidx.compose.foundation.shape.CircleShape).background(CardWhite)
                            .border(1.dp, Line, androidx.compose.foundation.shape.CircleShape)
                            .clickable { page = 0 },
                        contentAlignment = Alignment.Center
                    ) { Icon(Icons.Rounded.ArrowBack, "返回", tint = Ink, modifier = Modifier.size(18.dp)) }
                    Spacer(Modifier.width(11.dp))
                    Column {
                        Text(AppLang.t("设置", "Settings"), fontFamily = Sans, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Ink)
                        Text("偏好与账号 · 数据与更新 · 开源与支持", fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft)
                    }
                }
            }
        }
        if (targetPage == 0) {
        item(key = "header") {
            Row(
                modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(top = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("我的", fontFamily = Sans, fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Ink)
                    Spacer(Modifier.height(2.dp))
                    Text(AppLang.t("小工具、徽章与设置，都在这里", "Tools, badges and settings — all here"), fontFamily = Sans, fontSize = 12.sp, color = InkSoft)
                }
            }
        }

        item(key = "hero") {
            val shape = RoundedCornerShape(32.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(16.dp, shape, clip = false, ambientColor = Color(0xFF0E2E33).copy(alpha = 0.28f), spotColor = Color(0xFF0E2E33).copy(alpha = 0.32f))
                    .clip(shape)
                    .background(Brush.linearGradient(listOf(Color(0xFF17444A), Color(0xFF103238), Color(0xFF081E22))))
            ) {
                Canvas(Modifier.matchParentSize()) {
                    val w = size.width
                    val h = size.height
                    drawCircle(
                        brush = Brush.radialGradient(listOf(Color(0xFFFFA36B).copy(alpha = 0.55f), Color.Transparent), center = Offset(w * 0.94f, h * 0.02f), radius = w * 0.58f),
                        radius = w * 0.58f,
                        center = Offset(w * 0.94f, h * 0.02f)
                    )
                    drawCircle(
                        brush = Brush.radialGradient(listOf(Lime.copy(alpha = 0.26f), Color.Transparent), center = Offset(w * 0.05f, h * 1.0f), radius = w * 0.50f),
                        radius = w * 0.50f,
                        center = Offset(w * 0.05f, h * 1.0f)
                    )
                    for (i in 0..2) {
                        drawCircle(
                            color = Color.White.copy(alpha = 0.065f),
                            radius = w * (0.20f + i * 0.08f),
                            center = Offset(w * 0.98f, h * 0.0f),
                            style = androidx.compose.ui.graphics.drawscope.Stroke(1.2.dp.toPx())
                        )
                    }
                }
                Column(Modifier.fillMaxWidth().padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(62.dp).clickable { showAvatarPicker = true }, contentAlignment = Alignment.Center) {
                            Box(
                                modifier = Modifier.size(56.dp).clip(CircleShape).background(Lime),
                                contentAlignment = Alignment.Center
                            ) {
                                when {
                                    avatarPhoto.isNotBlank() && PhotoStore.exists(context, avatarPhoto) ->
                                        LocalPhoto(name = avatarPhoto, modifier = Modifier.fillMaxWidth().height(56.dp).clip(CircleShape), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                                    avatarEmoji.isNotBlank() -> Text(avatarEmoji, fontSize = 28.sp)
                                    else -> Text(data.name.take(1).uppercase(), fontFamily = Display, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = OnLime)
                                }
                            }
                            Box(Modifier.align(Alignment.BottomEnd).size(20.dp).clip(CircleShape).background(Coral).border(2.dp, Color(0xFF103238), CircleShape), contentAlignment = Alignment.Center) {
                                Text("📷", fontSize = 10.sp)
                            }
                        }
                        Spacer(Modifier.width(13.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(data.name, fontFamily = Display, fontSize = 25.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                Spacer(Modifier.width(7.dp))
                                Box(
                                    modifier = Modifier.size(26.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.13f)).clickable { showNameDialog = true },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "修改昵称", tint = Color.White.copy(alpha = 0.88f), modifier = Modifier.size(13.dp))
                                }
                            }
                            Spacer(Modifier.height(3.dp))
                            Text("把每一天，过成自己的作品。点头像可上传照片", fontFamily = Sans, fontSize = 10.5.sp, color = Color.White.copy(alpha = 0.72f))
                        }
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (checked) Lime else Color.White.copy(alpha = 0.11f))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (checked) {
                                Icon(Icons.Rounded.Check, null, tint = OnLime, modifier = Modifier.size(12.dp))
                            } else {
                                Box(Modifier.size(6.dp).clip(CircleShape).background(Coral))
                            }
                            Text(
                                if (checked) "今日已签到" else "今日未签到",
                                fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                                color = if (checked) InkSolid else Color.White
                            )
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    Row(Modifier.fillMaxWidth()) {
                        ProfileStat("当前连续", streak.toString(), "天", Modifier.weight(1f), Lime)
                        ProfileStat("最长连续", best.toString(), "天", Modifier.weight(1f), Color.White)
                        ProfileStat("完成事项", doneAll.toString(), "/ ${tasks.size}", Modifier.weight(1f), Color.White)
                        ProfileStat("习惯打卡", data.habits.sumOf { it.records.size }.toString(), "次", Modifier.weight(1f), Color.White)
                    }
                }
            }
        }

        item(key = "cloudAccount") {
            val shapeC = RoundedCornerShape(24.dp)
            Row(
                modifier = Modifier.fillMaxWidth().clip(shapeC).background(CardWhite).border(1.dp, Line.copy(alpha = 0.8f), shapeC)
                    .clickable(onClick = onOpenCloud).padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(TealSoft), contentAlignment = Alignment.Center) {
                    Text("☁", fontFamily = Display, fontSize = 18.sp, color = com.zhaoxi.app.ui.theme.TealStrong)
                }
                Spacer(Modifier.width(11.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        if (cloudLoggedIn) AppLang.t("朝夕账号 · 已登录", "Zhaoxi account · signed in")
                        else AppLang.t("体验账号 · 未登录云端", "Experience account · signed out"),
                        fontFamily = Sans, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Ink
                    )
                    Text(
                        if (cloudLoggedIn) "$cloudEmail · ${AppLang.t("工分榜 / 使用时长榜", "coins & usage board")}"
                        else AppLang.t("当前为本地体验账号，云端功能受限 · 点击登录解锁", "Local experience account · cloud features restricted"),
                        fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(Icons.Rounded.ChevronRight, null, tint = InkFaint, modifier = Modifier.size(20.dp))
            }
        }

        item(key = "badges") {
            Column {
                val unlockedCount = Badges.unlockedCount(best)
                val arrowDeg by animateFloatAsState(if (badgesOpen) 180f else 0f, tween(240), label = "badgeArrow")
                val headShape = RoundedCornerShape(26.dp)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(headShape)
                        .background(CardWhite)
                        .border(1.dp, if (badgesOpen) Lime.copy(alpha = 0.9f) else Line.copy(alpha = 0.8f), headShape)
                        .clickable { badgesOpen = !badgesOpen }
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier.size(38.dp).clip(RoundedCornerShape(13.dp)).background(if (unlockedCount > 0) Lime else PaperDeep),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(badgeIcon("medal"), contentDescription = null, tint = if (unlockedCount > 0) OnLime else Ink, modifier = Modifier.size(19.dp))
                        }
                        Spacer(Modifier.width(11.dp))
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("坚持徽章", fontFamily = Sans, fontSize = 16.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                                Spacer(Modifier.width(7.dp))
                                Box(Modifier.clip(RoundedCornerShape(50)).background(if (unlockedCount > 0) Lime else PaperDeep).padding(horizontal = 8.dp, vertical = 2.dp)) {
                                    Text("$unlockedCount / ${Badges.all.size}", fontFamily = Display, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = if (unlockedCount > 0) OnLime else Ink)
                                }
                            }
                            Spacer(Modifier.height(3.dp))
                            Text(
                                if (badgesOpen) "点击收起 · 1 天到 10 年，四个区间共 12 枚" else "点击展开 · 已点亮 $unlockedCount 枚，下一枚「${Badges.nextLocked(best)?.title ?: "全部点亮"}」",
                                fontFamily = Sans, fontSize = 10.8.sp, lineHeight = 16.sp, color = InkSoft
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Box(
                            modifier = Modifier.size(32.dp).clip(CircleShape).background(Paper),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.ExpandMore,
                                contentDescription = if (badgesOpen) "收起徽章" else "展开徽章",
                                tint = Ink,
                                modifier = Modifier.size(20.dp).rotate(arrowDeg)
                            )
                        }
                    }
                    // 收起的进度条：一眼看到四个区间的收集进度
                    Spacer(Modifier.height(11.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        Badges.tiers.forEach { tier ->
                            val got = tier.badges.count { Badges.isUnlocked(it, best) }
                            Row(
                                modifier = Modifier.weight(1f).clip(RoundedCornerShape(11.dp)).background(if (got > 0) Lime.copy(alpha = 0.42f) else Paper).padding(horizontal = 7.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center
                            ) {
                                Box(Modifier.size(5.dp).clip(CircleShape).background(if (got > 0) Teal else InkFaint.copy(alpha = 0.5f)))
                                Spacer(Modifier.width(4.dp))
                                Text("${tier.title} $got/${tier.badges.size}", fontFamily = Sans, fontSize = 9.2.sp, fontWeight = FontWeight.SemiBold, color = if (got > 0) InkSolid else InkSoft, maxLines = 1)
                            }
                        }
                    }
                }
                AnimatedVisibility(
                    visible = badgesOpen,
                    enter = expandVertically(tween(300)) + fadeIn(tween(220)),
                    exit = shrinkVertically(tween(260)) + fadeOut(tween(160))
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(9.dp), modifier = Modifier.padding(top = 10.dp)) {
                        Badges.tiers.forEach { tier ->
                            val unlockedInTier = tier.badges.count { Badges.isUnlocked(it, best) }
                            val shape = RoundedCornerShape(24.dp)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(shape)
                                    .background(CardWhite)
                                    .border(1.dp, Line.copy(alpha = 0.8f), shape)
                                    .padding(horizontal = 13.dp, vertical = 12.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(tier.title, fontFamily = Sans, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Ink)
                                    Spacer(Modifier.width(7.dp))
                                    Box(Modifier.clip(RoundedCornerShape(50)).background(PaperDeep).padding(horizontal = 8.dp, vertical = 3.dp)) {
                                        Text(tier.rangeLabel, fontFamily = Display, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = InkSoft)
                                    }
                                    Spacer(Modifier.weight(1f))
                                    Text("$unlockedInTier / ${tier.badges.size}", fontFamily = Display, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = if (unlockedInTier > 0) Teal else InkFaint)
                                }
                                Spacer(Modifier.height(2.dp))
                                Text(tier.subtitle, fontFamily = Sans, fontSize = 10.3.sp, color = InkFaint)
                                Spacer(Modifier.height(10.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                    tier.badges.forEach { badge ->
                                        val unlocked = Badges.isUnlocked(badge, best)
                                        val c = parseHex(badge.colorHex, Teal)
                                        Column(
                                            modifier = Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(if (unlocked) c.copy(alpha = 0.10f) else Paper.copy(alpha = 0.6f)).padding(vertical = 9.dp, horizontal = 4.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(40.dp)
                                                    .clip(CircleShape)
                                                    .background(if (unlocked) c else PaperDeep)
                                                    .then(if (unlocked) Modifier.border(1.5.dp, c.copy(alpha = 0.45f), CircleShape) else Modifier),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    badgeIcon(badge.iconKey), contentDescription = null,
                                                    tint = if (unlocked) Color.White else InkFaint.copy(alpha = 0.65f),
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                            Spacer(Modifier.height(5.dp))
                                            Text(badge.title, fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (unlocked) InkSolid else InkSoft, maxLines = 1)
                                            Spacer(Modifier.height(2.dp))
                                            Text(
                                                if (unlocked) "已点亮" else Badges.rangeLabel(badge.days),
                                                fontFamily = Sans, fontSize = 9.sp, fontWeight = if (unlocked) FontWeight.Bold else FontWeight.Medium,
                                                color = if (unlocked) c else InkFaint, maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // v2.8.1：零散入口合并为一个「小工具」宫格（远控互传 / 课表 / 习惯 / 日记 / 组件 / 英语 / 矩阵 / 悬浮译）
        item(key = "toolsCollapsible") {
            var toolsOpen by remember { mutableStateOf(false) }
            val catalog = com.zhaoxi.app.data.ProjectCatalog
            val groupA = listOf(
                ToolCellData("diary", "日程本", "Daybook", "日历内 · 日程手记", "Daily", Icons.Rounded.Edit, Amber, AmberSoft) { onOpenNotebook() },
                ToolCellData("memories", "回忆录", "Memories", "任务纪念", "Photos", Icons.Rounded.PhotoLibrary, Coral, CoralSoft) { showMemories = true },
                ToolCellData("review", "一周复盘", "Review", "周报导出", "Recap", Icons.Rounded.Insights, Teal, TealSoft) { showReview = true },
                ToolCellData("matrix", "矩阵化简器", "Matrix", "独立下载", "Get", Icons.Rounded.Download, Violet, VioletSoft) { catalog.byId("matrix")?.let { onOpenTool(it) } },
                ToolCellData("battery_link", "电量共享", "Battery Link", "直接下载", "APK", Icons.Rounded.Download, Teal, TealSoft) { onOpenTool(catalog.batteryDownload) }
            )
            val groupB = listOf(
                ToolCellData("ai_bridge", "AI 助手", "AI bridge", "记忆搬运", "Bridge", Icons.Rounded.AutoAwesome, Violet, VioletSoft) { toolAiBridgeOpen = true },
                ToolCellData("suggest_feedback", "提出建议", "Suggest", "功能点子", "Idea", Icons.Rounded.Info, Amber, AmberSoft) { showSuggestDialog = true },
                ToolCellData("remote", "远控互传", "Remote", "传文件", "Files", Icons.Rounded.TouchApp, Teal, TealSoft) { onOpenRemote() },
                ToolCellData("av_tools", "音视频工具", "Media tools", "无损剪辑·广播", "Cut", Icons.Rounded.ContentCut, Violet, VioletSoft) { showToolsHub = true }
            )
            val groupC = listOf(
                ToolCellData("courses", "课表考试", "Courses", "课表准考证", "Schedule", Icons.Rounded.CalendarMonth, Violet, VioletSoft) { onOpenCourses() },
                ToolCellData("habits", "习惯日历", "Habits", "打卡标签", "Tags", Icons.Rounded.TrackChanges, Teal, TealSoft) { onOpenHabits() },
                ToolCellData("widget", "桌面组件", "Widgets", "DDL 小组件", "Widget", Icons.Rounded.Widgets, Amber, AmberSoft) { onOpenWidget() }
            )
            val shape = RoundedCornerShape(26.dp)
            Column(
                Modifier.fillMaxWidth().clip(shape).background(CardWhite)
                    .border(1.dp, Line.copy(alpha = 0.85f), shape).padding(14.dp)
                    .animateContentSize()
            ) {
                Row(Modifier.fillMaxWidth().clickable { toolsOpen = !toolsOpen }, verticalAlignment = Alignment.CenterVertically) {
                    Text("小工具", fontFamily = Sans, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
                    Text(if (toolsOpen) "收起 ∧" else "展开 ∨", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Teal)
                }
                if (toolsOpen) {
                    Spacer(Modifier.height(12.dp))
                    listOf(Pair("生活与记录", groupA), Pair("小件与协作", groupB), Pair("课表与桌面", groupC)).forEach { (title, cells) ->
                        Text(title, fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = InkSoft, modifier = Modifier.padding(top = 6.dp, bottom = 7.dp))
                        val toolCols = run { layoutModeTick; com.zhaoxi.app.device.DeviceInfo.toolColumns(context) }
                        cells.chunked(toolCols).forEach { row ->
                            Row(Modifier.fillMaxWidth().padding(bottom = 7.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                row.forEach { t ->
                                    ToolGridCell(
                                        title = AppLang.t(t.title, t.titleEn.ifBlank { t.title }),
                                        hint = AppLang.t(t.hint, t.hintEn.ifBlank { t.hint }),
                                        icon = t.icon, tint = t.tint, tintBg = t.tintBg, onClick = t.onClick,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                repeat(toolCols - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            }
        }

        item(key = "settingsEntry") {
            Column {
                val shapeE = RoundedCornerShape(28.dp)
                Row(
                    modifier = Modifier.fillMaxWidth().tourAnchor("settings").clip(shapeE).background(CardWhite)
                        .border(1.dp, Line.copy(alpha = 0.8f), shapeE)
                        .clickable { page = 1 }.padding(horizontal = 16.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier.size(40.dp).clip(RoundedCornerShape(14.dp)).background(PaperDeep),
                        contentAlignment = Alignment.Center
                    ) { Icon(Icons.Rounded.Settings, null, tint = Ink, modifier = Modifier.size(20.dp)) }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("设置", fontFamily = Sans, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Ink)
                        Text("偏好与账号 · 数据与更新 · 开源与支持", fontFamily = Sans, fontSize = 11.sp, color = InkSoft)
                    }
                    Icon(Icons.Rounded.ChevronRight, null, tint = InkFaint, modifier = Modifier.size(20.dp))
                }
            }
        }

        } // end page0 main

        if (targetPage == 1) {
        // 偏好与账号：AI、档案、权限、提醒、习惯、桌面组件 —— 每项只出现一次
        item(key = "settings") {
            Column {
                Text(AppLang.t("偏好与账号", "Preferences & account"), fontFamily = Sans, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Ink)
                Spacer(Modifier.height(10.dp))
                val shape = RoundedCornerShape(28.dp)
                Column(
                    modifier = Modifier.fillMaxWidth().clip(shape).background(CardWhite).border(1.dp, Line.copy(alpha = 0.8f), shape).padding(horizontal = 14.dp, vertical = 4.dp)
                ) {
                    // 音效开关
                    SettingRow(
                        icon = Icons.Rounded.NotificationsActive,
                        iconTint = Amber,
                        iconBg = AmberSoft,
                        title = AppLang.t("音效", "Sound effects"),
                        subtitle = if (sfxOn) AppLang.t("签到、喝水、完成事项的轻提示音（已开启）", "Light tones for check-in, water and done (on)") else AppLang.t("提示音已关闭", "Sounds off"),
                        onClick = { },
                        trailing = {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                Box(Modifier.clip(RoundedCornerShape(50)).background(PaperDeep).clickable {
                                    if (!sfxOn) { state.setSfx(true); sfxOn = true }
                                    com.zhaoxi.app.audio.Sfx.play(context, "ok")
                                    android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ com.zhaoxi.app.audio.Sfx.play(context, "coin") }, 320)
                                    onBanner("试听：签到 + 完成提示音；没听到请调大媒体音量（并关闭静音 / 勿扰）")
                                }.padding(horizontal = 11.dp, vertical = 6.dp)) {
                                    Text(AppLang.t("试听", "Test"), fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                                }
                                Box(Modifier.clip(RoundedCornerShape(50)).background(if (sfxOn) InkSolid else PaperDeep).clickable {
                                    val next = !sfxOn; state.setSfx(next); sfxOn = next
                                    if (next) com.zhaoxi.app.audio.Sfx.play(context, "ok")
                                    onBanner(if (next) "音效已开启" else "音效已关闭")
                                }.padding(horizontal = 12.dp, vertical = 6.dp)) {
                                    Text(if (sfxOn) AppLang.t("已开启", "On") else AppLang.t("已关闭", "Off"), fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = if (sfxOn) Lime else InkSoft)
                                }
                            }
                        }
                    )
                    SettingRow(
                        icon = Icons.Rounded.Widgets,
                        iconTint = Teal,
                        iconBg = TealSoft,
                        title = AppLang.t("主页布局自定义", "Customize home layout"),
                        subtitle = AppLang.t("自由增减小工具卡片、调整主页模块顺序（天气/周历/签到/任务/小工具…）", "Add tool cards and reorder home modules"),
                        onClick = { showHomeLayoutSettings = true }
                    )
                    val celeOn = run { bannerTick; com.zhaoxi.app.state.TaskCelebration.enabled(context) }
                    SettingRow(
                        icon = Icons.Rounded.EmojiEvents,
                        iconTint = Amber,
                        iconBg = AmberSoft,
                        title = AppLang.t("任务完成彩带反馈", "Task completion confetti"),
                        subtitle = if (celeOn) "已开启：手动完成任务时放彩带与轻提示音（进程自动结束不触发）" else "已关闭：勾选完成任务时不再放彩带与提示音",
                        onClick = {
                            val next = !com.zhaoxi.app.state.TaskCelebration.enabled(context)
                            com.zhaoxi.app.state.TaskCelebration.setEnabled(context, next)
                            bannerTick++
                            if (next) {
                                com.zhaoxi.app.state.TaskCelebration.fire("预览任务完成")
                                onBanner("已开启任务完成反馈：已为你试放一次彩带与提示音")
                            } else {
                                onBanner("已关闭任务完成彩带与提示音，再点一下即可开启")
                            }
                        },
                        trailing = {
                            Box(Modifier.clip(RoundedCornerShape(50)).background(if (celeOn) InkSolid else PaperDeep).padding(horizontal = 10.dp, vertical = 6.dp)) {
                                Text(if (celeOn) "已开启" else "已关闭", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = if (celeOn) Lime else InkSoft)
                            }
                        }
                    )
                    SettingRow(
                        icon = Icons.Rounded.Info,
                        iconTint = Teal,
                        iconBg = TealSoft,
                        title = AppLang.t("多设备同步与账号管理", "Account & multi-device"),
                        subtitle = "同一邮箱多设备同时在线 · 昵称头像与日程全量同步 · 远程下线设备",
                        onClick = { onOpenAccountManager() }
                    )
                    SettingRow(
                        icon = Icons.Rounded.Edit,
                        iconTint = Amber,
                        iconBg = AmberSoft,
                        title = AppLang.t("问题反馈与功能建议", "Feedback & feature request"),
                        subtitle = "Bug/闪退日志一键附带 · 功能想法上传到云端反馈数据库",
                        onClick = { onOpenFeedback() }
                    )
                    SettingRow(
                        icon = Icons.Rounded.Info,
                        iconTint = Amber,
                        iconBg = AmberSoft,
                        title = AppLang.t("设备识别与屏幕布局模式", "Device & layout mode"),
                        subtitle = run {
                            layoutModeTick
                            val cur = com.zhaoxi.app.device.DeviceInfo.layoutMode(context)
                            val label = when (cur) { "wide" -> "平板大屏双栏"; "compact" -> "手机紧凑"; else -> "自适应（断点 ${com.zhaoxi.app.device.DeviceInfo.customMinWidthDp(context)}dp）" }
                            val cols = com.zhaoxi.app.device.DeviceInfo.toolColumns(context)
                            "当前：$label · 宫格 $cols 列（点我可自选档位或手填参数）"
                        },
                        onClick = { showDeviceLayout = true },
                        trailing = { Icon(Icons.Rounded.ChevronRight, null, tint = InkFaint, modifier = Modifier.size(20.dp)) }
                    )
                    SettingRow(
                        icon = Icons.Rounded.Info,
                        iconTint = Amber,
                        iconBg = AmberSoft,
                        title = AppLang.t("隐私政策与账号数据说明", "Privacy policy"),
                        subtitle = "邮箱注册/登录用途、验证码与最小同步边界说明（可随时查看全文）",
                        onClick = { showPrivacyPolicy = true }
                    )
                    SettingRow(
                        icon = Icons.Rounded.TravelExplore,
                        iconTint = Teal,
                        iconBg = TealSoft,
                        title = AppLang.t("行程扫描", "Trip scan"),
                        subtitle = AppLang.t("扫描重要邮件/短信/银行通知，弹窗确认后加入行程", "Scan mail, SMS & bank notices into trips"),
                        onClick = { toolPlaceOpen = true }
                    )
                    // 屏幕使用提醒（UsageStats：需要「使用情况访问」权限）
                    SettingRow(
                        icon = Icons.Rounded.Timer,
                        iconTint = Coral,
                        iconBg = CoralSoft,
                        title = AppLang.t("屏幕使用提醒", "Screen-time guard"),
                        subtitle = when {
                            !guardPerm -> AppLang.t("先授予「使用情况访问」权限：进入系统页面打开「朝夕」开关后回来", "Grant Usage Access first: turn on Zhaoxi in system settings, then come back")
                            !guardEnabled -> AppLang.t("已授权，点一下开启：娱乐应用超 30 分钟会弹通知提醒休息", "Permission granted — tap to enable: notify when entertainment apps exceed 30 min/hour")
                            else -> AppLang.t(
                                "已开启：${com.zhaoxi.app.notify.UsageGuard.summary(context)} · 点开可改阈值 / 冷却 / 每日上限",
                                "On: ${com.zhaoxi.app.notify.UsageGuard.summary(context)} · tap to change threshold / cooldown / daily cap"
                            )
                        },
                        onClick = {
                            if (!guardPerm) {
                                runCatching { context.startActivity(android.content.Intent(android.provider.Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
                                guardTick++
                                onBanner("打开「朝夕」的使用情况访问权限后回来，可设置阈值 / 冷却 / 每日上限")
                            } else {
                                showGuardSettings = true
                            }
                        },
                        trailing = { Icon(Icons.Rounded.ChevronRight, null, tint = InkFaint, modifier = Modifier.size(20.dp)) }
                    )
                    // 语言切换：中文 / English（只存本机，立即生效）
                    SettingRow(
                        icon = Icons.Rounded.Language,
                        iconTint = Violet,
                        iconBg = VioletSoft,
                        title = AppLang.t("语言 / Language", "Language / 语言"),
                        subtitle = AppLang.t("界面语言：中文（可切 English）", "Interface language: English (switchable)"),
                        onClick = { },
                        trailing = {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                listOf("zh" to "中文", "en" to "English").forEach { (code, label) ->
                                    val on = AppLang.code == code
                                    Box(
                                        Modifier.clip(RoundedCornerShape(50)).background(if (on) InkSolid else PaperDeep)
                                            .clickable { AppLang.set(context, code) }
                                            .padding(horizontal = 11.dp, vertical = 6.dp)
                                    ) {
                                        Text(label, fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = if (on) Lime else InkSoft)
                                    }
                                }
                            }
                        }
                    )
                    // 使用人群与界面（去重单入口 + 可伸展/收起折叠面板）
                    var audienceExpanded by remember { mutableStateOf(false) }
                    val currentAudience = com.zhaoxi.app.data.AudienceCatalog.all.firstOrNull { it.id == com.zhaoxi.app.data.AudienceStore.current }
                    Column(
                        Modifier.fillMaxWidth().padding(vertical = 8.dp).clip(RoundedCornerShape(18.dp)).background(Paper).padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { audienceExpanded = !audienceExpanded }.padding(vertical = 8.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("使用人群与界面", fontFamily = Sans, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                                Text(
                                    if (currentAudience != null) "当前：${currentAudience.emoji} ${currentAudience.title} · 点此行伸展/收起" else "点此行伸展/收起切换人群界面",
                                    fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, color = InkSoft
                                )
                            }
                            Box(
                                Modifier.clip(RoundedCornerShape(50)).background(if (audienceExpanded) com.zhaoxi.app.ui.theme.TealSoft else PaperDeep)
                                    .padding(horizontal = 11.dp, vertical = 6.dp)
                            ) {
                                Text(if (audienceExpanded) "收起 ∧" else "展开 ∨", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.TealStrong)
                            }
                        }
                        androidx.compose.animation.AnimatedVisibility(
                            visible = audienceExpanded,
                            enter = androidx.compose.animation.expandVertically(animationSpec = androidx.compose.animation.core.tween(260)) + androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(220)),
                            exit = androidx.compose.animation.shrinkVertically(animationSpec = androidx.compose.animation.core.tween(220)) + androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(160))
                        ) {
                            Column(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                                Text("按使用人群整套切换界面与首页模块；切换后仍可单独微调字体大小", fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, color = InkSoft, modifier = Modifier.padding(bottom = 8.dp, start = 4.dp))
                            com.zhaoxi.app.data.AudienceCatalog.all.forEach { spec ->
                                val selA = com.zhaoxi.app.data.AudienceStore.current == spec.id
                                val bgA by androidx.compose.animation.animateColorAsState(
                                    if (selA) com.zhaoxi.app.ui.theme.TealSoft else PaperDeep,
                                    androidx.compose.animation.core.tween(240), label = "audBg"
                                )
                                Row(
                                    Modifier.fillMaxWidth().padding(bottom = 7.dp).clip(RoundedCornerShape(16.dp)).background(bgA)
                                        .border(if (selA) 1.5.dp else 1.dp, if (selA) com.zhaoxi.app.ui.theme.Teal else Line, RoundedCornerShape(16.dp))
                                        .clickable {
                                            if (!selA) {
                                                com.zhaoxi.app.data.AudienceStore.apply(context, spec.id)
                                                onBanner("已切换到「${spec.title}」界面，字号、对比度与首页模块已同步适配")
                                            }
                                        }.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(CardWhite), contentAlignment = Alignment.Center) {
                                        Text(spec.emoji, fontSize = 22.sp)
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(spec.title, fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink)
                                            if (selA) {
                                                Spacer(Modifier.width(6.dp))
                                                Box(Modifier.clip(RoundedCornerShape(50)).background(com.zhaoxi.app.ui.theme.Teal).padding(horizontal = 7.dp, vertical = 2.dp)) {
                                                    Text("当前使用", fontFamily = Sans, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                                }
                                            }
                                        }
                                        Text(spec.subtitle, fontFamily = Sans, fontSize = 11.sp, lineHeight = 15.sp, color = InkSoft, modifier = Modifier.padding(top = 2.dp))
                                        Text(spec.highlights, fontFamily = Sans, fontSize = 10.sp, lineHeight = 14.sp, color = if (selA) com.zhaoxi.app.ui.theme.TealStrong else InkFaint, modifier = Modifier.padding(top = 2.dp))
                                    }
                                }
                            }
                            }
                        }
                    }
                    // 字体大小（适老大字）：全局即时生效
                    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("字体大小", fontFamily = Sans, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                                Text("眼睛看着吃力时调大，所有页面同步放大", fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft)
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            listOf(Triple(1f, "标准", "100%"), Triple(1.18f, "舒适", "118%"), Triple(1.35f, "长辈大字", "135%"), Triple(1.45f, "特大", "145%")).forEach { (f, label, pct) ->
                                val on = kotlin.math.abs(com.zhaoxi.app.ui.theme.UiFontScale.factor - f) < 0.03f
                                Column(
                                    Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(if (on) InkSolid else PaperDeep)
                                        .clickable { com.zhaoxi.app.ui.theme.UiFontScale.set(context, f); onBanner("字体已切换为「$label」") }.padding(vertical = 9.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(label, fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (on) Lime else Ink)
                                    Text(pct, fontFamily = Sans, fontSize = 10.sp, color = if (on) Color.White.copy(alpha = 0.8f) else InkFaint)
                                }
                            }
                        }
                    }
                    // 外观：跟随系统 / 浅色 / 深色（立即生效）
                    SettingRow(
                        icon = Icons.Rounded.Bedtime,
                        iconTint = Teal,
                        iconBg = TealSoft,
                        title = AppLang.t("外观", "Appearance"),
                        subtitle = when (com.zhaoxi.app.ui.theme.AppTheme.mode) {
                            "light" -> AppLang.t("当前：浅色", "Current: Light")
                            "dark" -> AppLang.t("当前：深色", "Current: Dark")
                            else -> AppLang.t("当前：跟随系统", "Current: Follow system")
                        },
                        onClick = { },
                        trailing = {
                            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                                listOf("system" to AppLang.t("跟随系统", "System"), "light" to AppLang.t("浅色", "Light"), "dark" to AppLang.t("深色", "Dark")).forEach { (mode, label) ->
                                    val on = com.zhaoxi.app.ui.theme.AppTheme.mode == mode
                                    Box(
                                        Modifier.clip(RoundedCornerShape(50)).background(if (on) InkSolid else PaperDeep)
                                            .clickable { com.zhaoxi.app.ui.theme.AppTheme.save(context, mode) }
                                            .padding(horizontal = 9.dp, vertical = 6.dp)
                                    ) {
                                        Text(label, fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (on) Lime else InkSoft)
                                    }
                                }
                            }
                        }
                    )
                    SettingRow(
                        icon = Icons.Rounded.AutoAwesome,
                        iconTint = Violet,
                        iconBg = VioletSoft,
                        title = "AI 助手",
                        subtitle = if (aiConfig.configured) "已配置 · ${aiConfig.model} · 可按需详细拆解、作业教学、设计计划"
                        else "未配置 · 接入兼容 OpenAI Chat Completions 的模型（可选）",
                        onClick = onOpenAiConfig,
                        trailing = {
                            Row(
                                modifier = Modifier.clip(RoundedCornerShape(50)).background(if (aiConfig.configured) LimeSoft else VioletSoft).padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(if (aiConfig.configured) "已连接" else "去配置", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = if (aiConfig.configured) Teal else Violet)
                            }
                        }
                    )
                    SettingRow(
                        icon = Icons.Rounded.Person,
                        iconTint = Amber,
                        iconBg = AmberSoft,
                        title = "我的档案",
                        subtitle = if (data.profile.filled)
                            "${data.profile.stage}${if (data.profile.major.isNotBlank()) " · ${data.profile.major}" else ""} · 首页学习工具按档案排序"
                        else "填一次学历与专业，首页工具会按你排序",
                        onClick = onOpenProfileEdit,
                        trailing = { Icon(Icons.Rounded.ChevronRight, null, tint = InkFaint, modifier = Modifier.size(20.dp)) }
                    )
                    SettingRow(
                        icon = Icons.Rounded.VerifiedUser,
                        iconTint = Teal,
                        iconBg = TealSoft,
                        title = "配置向导 · 权限体检",
                        subtitle = when {
                            permissionState.allReady -> "权限已就绪 · 还可引导配置 AI 接口与 MCP 日程同步"
                            else -> "还有 ${3 - permissionState.readyCount} 项权限未开；另含 AI 接口 / MCP 配置引导"
                        },
                        onClick = onOpenPermissionCheck,
                        trailing = {
                            Row(
                                modifier = Modifier.clip(RoundedCornerShape(50)).background(if (permissionState.allReady) LimeSoft else CoralSoft).padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    if (permissionState.allReady) "已就绪" else "${permissionState.readyCount}/3",
                                    fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold,
                                    color = if (permissionState.allReady) Teal else Coral
                                )
                            }
                        }
                    )
                    SettingRow(
                        icon = Icons.Rounded.NotificationsActive,
                        iconTint = Coral,
                        iconBg = CoralSoft,
                        title = "每日签到提醒",
                        subtitle = "每天固定时间提醒，别让连续记录断掉",
                        trailing = {
                            Switch(
                                checked = data.dailyReminderEnabled,
                                onCheckedChange = { state.setDailyReminder(it) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Ink, checkedTrackColor = Lime,
                                    uncheckedThumbColor = CardWhite, uncheckedTrackColor = PaperDeep,
                                    uncheckedBorderColor = Line
                                )
                            )
                        }
                    )
                    if (data.dailyReminderEnabled) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(start = 48.dp, end = 2.dp, bottom = 10.dp, top = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("提醒时间", fontFamily = Sans, fontSize = 11.5.sp, color = InkSoft, modifier = Modifier.weight(1f))
                            listOf("20:00", "21:00", "22:00").forEach { t ->
                                val selected = data.dailyReminderTime == t
                                Box(
                                    modifier = Modifier
                                        .padding(start = 6.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(if (selected) InkSolid else PaperDeep)
                                        .clickable { state.setDailyReminder(true, t) }
                                        .padding(horizontal = 11.dp, vertical = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(t, fontFamily = Display, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (selected) Lime else InkSoft)
                                }
                            }
                        }
                        Box(Modifier.fillMaxWidth().padding(start = 48.dp).height(1.dp).background(LineSoft))
                    }
                }
            }
        }

        item(key = "data") {
            Column {
                Text(AppLang.t("数据与更新", "Data & updates"), fontFamily = Sans, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Ink)
                Spacer(Modifier.height(10.dp))
                val shape = RoundedCornerShape(28.dp)
                Column(
                    modifier = Modifier.fillMaxWidth().clip(shape).background(CardWhite).border(1.dp, Line.copy(alpha = 0.8f), shape).padding(horizontal = 14.dp, vertical = 4.dp)
                ) {
                    // 检查更新：只负责「检查 + 应用内下载安装」，与仓库页面彻底分开
                    SettingRow(
                        icon = Icons.Rounded.Refresh,
                        iconTint = Violet,
                        iconBg = VioletSoft,
                        title = "检查更新",
                        subtitle = "当前 v$appVersion · 启动与回前台自动检查；发现新版本可在应用内下载并安装",
                        onClick = onCheckUpdate,
                        trailing = {
                            Row(
                                modifier = Modifier.clip(RoundedCornerShape(50)).background(if (updateChecking) PaperDeep else Lime).padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(if (updateChecking) "检查中…" else "检查", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = if (updateChecking) Ink else OnLime)
                            }
                        }
                    )
                    // 后台自动更新：系统 JobScheduler 每 24 小时仅 Wi-Fi 下静默检查与下载安装包，完成后发通知一键安装
                    run {
                        var bgTick by remember { mutableStateOf(0) }
                        val bgEnabled = remember(bgTick) { com.zhaoxi.app.update.BackgroundUpdateScheduler.isEnabled(context) }
                        val bgStatus = remember(bgTick) { com.zhaoxi.app.update.BackgroundUpdateScheduler.statusLine(context) }
                        val bgScope = rememberCoroutineScope()
                        SettingRow(
                            icon = Icons.Rounded.Refresh,
                            iconTint = Teal,
                            iconBg = TealSoft,
                            title = "后台自动更新",
                            subtitle = bgStatus,
                            onClick = {
                                val f = com.zhaoxi.app.update.BackgroundUpdateScheduler.readyApkFile(context)
                                if (f != null) {
                                    com.zhaoxi.app.update.UpdateChecker.installApk(context, f)
                                }
                            },
                            trailing = {
                                Switch(
                                    checked = bgEnabled,
                                    onCheckedChange = { on ->
                                        com.zhaoxi.app.update.BackgroundUpdateScheduler.setEnabled(context, on)
                                        bgTick++
                                        if (on) {
                                            bgScope.launch {
                                                com.zhaoxi.app.update.BackgroundUpdateScheduler.runOnce(context, force = true)
                                                bgTick++
                                            }
                                        }
                                    },
                                    colors = SwitchDefaults.colors(checkedTrackColor = Teal, checkedThumbColor = Lime)
                                )
                            }
                        )
                    }
                    // 导出：明确写出保存位置，并提供「分享」入口
                    SettingRow(
                        icon = Icons.Rounded.Download,
                        iconTint = Teal,
                        iconBg = TealSoft,
                        title = "一键导出数据",
                        subtitle = if (lastExport == null)
                            "保存到「下载/朝夕备份」；微信或文件管理器里也能直接找到"
                        else "已保存：${lastExport!!.locationText}",
                        onClick = {
                            val result = state.exportData()
                            lastExport = result
                            onBanner(if (result.success) "已导出 · ${result.fileName}" else result.message)
                        },
                        trailing = {
                            if (lastExport?.shareUri != null) {
                                Row(
                                    modifier = Modifier.clip(RoundedCornerShape(50)).background(InkSolid).clickable {
                                        runCatching { context.startActivity(DataExporter.shareIntent(lastExport!!.shareUri!!)) }
                                            .onFailure { onBanner("没有可用的分享应用") }
                                    }.padding(horizontal = 11.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Rounded.Share, null, tint = Lime, modifier = Modifier.size(13.dp))
                                    Text("分享", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Lime)
                                }
                            } else {
                                Icon(Icons.Rounded.ChevronRight, null, tint = InkFaint, modifier = Modifier.size(20.dp))
                            }
                        }
                    )
                    // 导入：选备份文件恢复
                    SettingRow(
                        icon = Icons.Rounded.Restore,
                        iconTint = Teal,
                        iconBg = TealSoft,
                        title = "从备份导入",
                        subtitle = "选择朝夕备份 JSON，按 id 合并：同一条覆盖，新的追加",
                        onClick = { openImport() },
                        trailing = { Icon(Icons.Rounded.ChevronRight, null, tint = InkFaint, modifier = Modifier.size(20.dp)) }
                    )
                    SettingRow(
                        icon = Icons.Rounded.DeleteOutline,
                        iconTint = Coral,
                        iconBg = CoralSoft,
                        title = "清空全部数据",
                        subtitle = "清除所有事项、签到、习惯打卡、偏好与 AI 配置，回到初始状态",
                        onClick = { showClearDialog = true },
                        trailing = { Icon(Icons.Rounded.ChevronRight, null, tint = InkFaint, modifier = Modifier.size(20.dp)) }
                    )
                    SettingRow(
                        icon = Icons.Rounded.CalendarMonth,
                        iconTint = Teal,
                        iconBg = TealSoft,
                        title = "同步到手机日历",
                        subtitle = "把事项直接写入系统日历（新增 / 更新 / 删除联动），不再导出 .ics 文件",
                        onClick = {
                            if (com.zhaoxi.app.sync.CalendarSync.hasPermission(context)) {
                                Thread {
                                    val msg = runCatching { com.zhaoxi.app.sync.CalendarSync.sync(context, state.data.tasks) }
                                        .getOrElse { "同步到手机日历失败：${it.message ?: "未知错误"}" }
                                    android.os.Handler(android.os.Looper.getMainLooper()).post { onBanner(msg) }
                                }.start()
                            } else calPermLauncher.launch(com.zhaoxi.app.sync.CalendarSync.PERMISSIONS)
                        },
                        trailing = { Icon(Icons.Rounded.ChevronRight, null, tint = InkFaint, modifier = Modifier.size(20.dp)) }
                    )
                    SettingRow(
                        icon = Icons.Rounded.AutoAwesome,
                        iconTint = Teal,
                        iconBg = TealSoft,
                        title = "功能导览 · 30 秒看懂朝夕",
                        subtitle = "第一次用先看这个：能做什么、东西在哪、手机 AI 助手（MCP）是什么",
                        onClick = { onReplayIntro() },
                        trailing = { Icon(Icons.Rounded.ChevronRight, null, tint = InkFaint, modifier = Modifier.size(20.dp)) }
                    )
                    SettingRow(
                        icon = Icons.Rounded.Refresh,
                        iconTint = Teal,
                        iconBg = TealSoft,
                        title = "AI 智能体 · MCP 日程同步",
                        subtitle = "暂时只支持小爱同学（小米手机）：复制地址 → 填进小爱同学的「MCP 服务」即可",
                        onClick = { showMcpSync = true },
                        trailing = { Icon(Icons.Rounded.ChevronRight, null, tint = InkFaint, modifier = Modifier.size(20.dp)) }
                    )
                    SettingRow(
                        icon = Icons.Rounded.Info,
                        iconTint = Amber,
                        iconBg = AmberSoft,
                        title = "更新日志与功能说明",
                        subtitle = "每个版本的更新点 + 每个功能怎么用（拆解 / 小镇 / 专注 / 小朝 / 健康 / 联动）",
                        onClick = { showWhatsNew = true },
                        trailing = { Icon(Icons.Rounded.ChevronRight, null, tint = InkFaint, modifier = Modifier.size(20.dp)) }
                    )
                    SettingRow(
                        icon = Icons.Rounded.Info,
                        iconTint = InkSoft,
                        iconBg = PaperDeep,
                        title = "关于朝夕",
                        subtitle = "版本 $appVersion · Android 8.0+ · 小米 HyperOS / MIUI · HarmonyOS 2–4",
                        onClick = { showAboutDialog = true },
                        trailing = { Icon(Icons.Rounded.ChevronRight, null, tint = InkFaint, modifier = Modifier.size(20.dp)) }
                    )
                }
            }
        }

        // 仓库区：底部独立成块，与「检查更新」功能区分开。仓库与 Star 合并为一行，避免重复。
        item(key = "repo") {
            Column {
                Text(AppLang.t("开源与支持", "Open source & support"), fontFamily = Sans, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Ink)
                Spacer(Modifier.height(10.dp))
                val shape = RoundedCornerShape(28.dp)
                Column(
                    modifier = Modifier.fillMaxWidth().clip(shape).background(CardWhite).border(1.dp, Line.copy(alpha = 0.8f), shape).padding(horizontal = 14.dp, vertical = 4.dp)
                ) {
                    SettingRow(
                        icon = Icons.Rounded.OpenInNew,
                        iconTint = Ink,
                        iconBg = PaperDeep,
                        title = "GitHub 仓库",
                        subtitle = "源码与版本说明",
                        onClick = { onOpenRepo() },
                        trailing = {
                            Box(
                                modifier = Modifier.clip(RoundedCornerShape(50)).background(PaperDeep).clickable { onOpenRepo() }.padding(horizontal = 10.dp, vertical = 6.dp)
                            ) { Text("敬请期待", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = InkSoft) }
                        }
                    )
                    SettingRow(
                        icon = Icons.Rounded.OpenInNew,
                        iconTint = Violet,
                        iconBg = VioletSoft,
                        title = "全部 Releases",
                        subtitle = "历史版本与官方安装包",
                        onClick = { onOpenReleases() },
                        trailing = {
                            Box(
                                modifier = Modifier.clip(RoundedCornerShape(50)).background(PaperDeep).clickable { onOpenReleases() }.padding(horizontal = 10.dp, vertical = 6.dp)
                            ) { Text("敬请期待", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = InkSoft) }
                        }
                    )
                    SettingRow(
                        icon = Icons.Rounded.Coffee,
                        iconTint = Coral,
                        iconBg = CoralSoft,
                        title = "请我喝一杯咖啡",
                        subtitle = "赞助完全自愿",
                        onClick = { onOpenSponsor() },
                        trailing = {
                            Box(
                                modifier = Modifier.clip(RoundedCornerShape(50)).background(CoralSoft).clickable { onOpenSponsor() }.padding(horizontal = 10.dp, vertical = 6.dp)
                            ) { Text("敬请期待", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.CoralStrong) }
                        }
                    )
                }
            }
        }

        } // end page1 settings
        if (targetPage == 0) {
        item(key = "footer") {
            Column(modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("朝夕 · ZHAOXI", fontFamily = Display, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = InkFaint, letterSpacing = 1.4.sp)
                Spacer(Modifier.height(3.dp))
                Text("把每一天，过成自己的作品。", fontFamily = Sans, fontSize = 10.5.sp, color = InkFaint, textAlign = TextAlign.Center)
            }
        }
        }
    }
    }


    if (showPrivacyPolicy) {
        PrivacyConsentDialog(forceRead = false, onAccept = { showPrivacyPolicy = false }, onClose = { showPrivacyPolicy = false })
    }
    if (showWhatsNew) {
        val notes = listOf(
            "v2.22.0" to "英语阅读改为系统按有效前台时长、阅读覆盖与理解自测自动判定完成（后台暂停计时，无手动打卡）；日历与今日同一节日/生日只显示一次（物件导览内嵌到节日卡片上）；小镇烟花天景归入建筑后层修复与框穿模、移除中央许愿池、节日标题移出画面中央；接入现实天气具象化（下雨打伞、下雪穿厚呼白气、冰雹护头逃跑、大风流线落叶、多层软雾）与居民行为；模拟测试弹窗全部改为纯虚构脱敏数据并直接弹朝夕自家确认窗；新增微信/支付宝消费线索识别（过滤广告收款退款），经确认弹窗后记入记账。",
            "v2.28.2" to "①两颗地球仪补全世界周边国家陆地与国界，保留标准中国 34 省疆域并去重复标签；②星舰界面精简、规则收进「? 说明」帮助弹窗且可选功能不减，免费体验明确不收费、正式乘坐需工分+60分钟专注（去像素小镇赚）；③选座贴图放大防穿模；④点火倒计时反悔期全额退押金不扣分；⑤推力积累压台与缓加速过程、宇航员动作；⑥小镇去星舰入口与常驻字、小屏点哪走哪；⑦晶石按时长染色、每日磨损约 7 天消散、色带优化；⑧删除日程可选仅删 App 不再读写或连同手机日历删除；⑨最近安排记忆收起、专注默认小镇；⑩开源与支持只提示敬请期待且无包内链接密文；⑪MCP 云端中转默认空地址、参数掩码；⑫更新下载简化为「加速换通道」与「直连官方」两种方式，慢速自动换通道。",
            "v2.28.1" to "新增后台自动更新：开启后由系统 JobScheduler 每 24 小时仅在 Wi-Fi（非计量网络）下静默检查 GitHub 最新正式 Release（重启与覆盖安装后自动保留/重注册任务），发现新版本自动在后台下载安装包（支持直连与 github.akams.cn 加速节点中转回退，包体 ZIP 魔数、大小与 SHA-256 三重校验），完成后发送「立即安装」系统通知（点击通知或通知按钮直接拉起系统安装器，不弹窗打断操作）；「我的 → 数据与更新 → 后台自动更新」提供开关与状态显示，若已下载好新版本安装包则直接显示「点此立即安装」。",
            "v2.28.0" to "①小镇小屏竖屏只做移动：点击画布任何地方只走过去、不触发任何互动事件也不弹互动页，小屏隐藏互动按钮，右上角新增「星舰」入口可在小镇内直接进入星舰模式；横屏点「互动」按钮不被防抖吞掉；②空间站对接动画升级精细版（双层视差星空、地球大气弧线、机械臂关节、12 把捕获锁依次闭合、RCS 姿控喷焰、相对距离/接近速度/轴向偏差实时遥测），在飞与遥测数字去掉半透明叠字动画直接清晰显示；③晶石台晶体扩为 9 档覆盖 15–300 分钟多颜色细分档（越长越偏紫，20 与 25 分仍不同档），自定义专注时长上限放宽到 300 分钟；④一周复盘新增「星期×时段专注热力图」与「每日晶石色阶热图」，支持一键把热力图放到桌面小组件；⑤修复「今日任务一览」桌面小组件底部提示行错位挤没标题、行高裁切与空 PendingIntent 导致空白不显示的问题；⑥星舰卡片固定浅色底高对比深字，修复选座贴图座位号字色冲突，深色模式下也能看清；⑦今日「最近安排」非当天任务不可提前标记完成，到当天才可打卡；⑧专注三模式与全局页面/设置切换动画按序号与前进方向自动决定左右滑动方向，配平滑背景与按钮过渡不再生硬单一方向；英语新闻读秒改固定槽等宽数字直接变数字无动画；⑨更新下载接入 github.akams.cn 加速中转（自动直连失败回退加速节点池、优先加速一键下载，包体 ZIP 魔数+SHA-256 双重校验），保留附近高版本手机互传；⑩重点治理 MCP、手机日历与 App 之间的日程/进程/节日重复录入（跨源容差判重、已完成同槽不复活、MCP 来源强制标识不回写日历、用户「都保留」豁免持久化、历史误写镜像自动清理），内置节日与内置触发事件绝不写入手机日历；⑪智能拆解新增「模拟录入拆解」模式，示例一键模拟预览，可打 MOCK 标识加入 App 试用、随时一键全部删除，且不论怎么设置都不同步到日历。",
            "v2.27.0" to "①小镇修复小屏竖屏点击不互动（修复手势协程每 280ms 被脉冲重启的根因），底部按钮简化为「横屏」；②节日「今日氛围与物件」物件默认隐藏，在框内被看到满 2 秒解锁新物件，全部找齐奖励 +10 工分；③支付/银行确认弹窗持久化保存防重弹（未消去不叠弹、旋转不丢），并区分同金额同一收款人的两笔真实支付（流水号+45秒窗口+队列依次确认）；④晶石台晶体扩为 7 档更宽时间区间（20 分与 25 分分属不同档），时间越长越偏紫；⑤星舰 1 分钟免费体验移入星舰第一步内小卡，删设置页入口与底部邀请码兑换卡；⑥船票改为卡 3 下后顺滑慢滑且窗口保持不动；自检底部改为「返回安检」「确认是否点火」（未达标提前换行不超框），点火先弹确认框，确认后进入待命与喊号再起飞；⑦第二步抵押改为最低底押至最高 3 倍底押的 5 个固定档位只能选（去 2倍/5倍/半仓与输入框），显示各档净赚与平均净赚；后台划掉 App 或杀进程本次直接作废、抵押全没且无回报；⑧R1–R4 与四种助推各有推力数值，射程由推力组合决定（小火箭配强助推可超中火箭弱助推），星舰时长最低 30 分钟且只能不少于目的地推荐值；⑨进入第一步弹断网与禁其他软件确认，星舰页换宇宙深蓝紫背景；航行舱内视角加宇航员与远景飞船轮廓，抵达前新增对接空间站/着陆缓冲动画，保留票存根并新增《深空航报》新闻号外记录成功；⑩仓库项目点击后须确认才下载；行程扫描移入设置，小工具加「提出建议」上传云端；开源与支持入口开放可直接用、尾部标「敬请期待」且不显示网址/姓名/住址；日历右上角设置含日历小工具与手机日历同步方向自选（只读/只推送/双向/关闭），MCP 标注暂时只支持小爱同学（小米手机）；修复口令席乱码。",
            "v2.26.1" to "新增星舰独立贴图素材库（assets/textures/starship/，共 63 张原创高清 PNG 纹理贴图 + manifest.json 索引）：火箭本体、助推器单体与四种助推构型、36 个天体/空间站专属贴图与 5 个类型兜底、船票全息底纹、商务/经济座椅、尾焰、降落伞伞盖、四枚安检图标与抵达徽章全部独立成文件。界面中的火箭缩略图、助推选项、目的地列表/详情/船票、座椅俯视图、航行火箭与天体逼近、伞降伞盖、安检图标、点火尾焰与结果卡均已切换为加载这些贴图渲染，不再用 emoji 代替，并保留贴图缺失时的矢量兜底。",
            "v2.26.0" to "①星舰船票改圆角票面，打印先「一卡一卡」机械步进再顺滑吐出并整体放慢；②四款火箭 × 四种助推（单芯/双/四/六助推）均可独立选择，常规航程一律需工分抵押，第二步自由设置抵押金额，抵得越多回报越高、失败抵押全扣（邀请码改为自主勾选免押）；③点火先走「点火喊号程序」（五战位口令→10..1 倒计时→点火轰鸣蓄力，支持语音播报）喊完才正式起飞；④目的地扩充到 34 个真实天体/站位并修正近地与月球距离单位，按 D1–D12 均匀对数距离区间分档，推荐专注时长随距离正比增长（越远越久）；⑤设置页新增「星舰免费体验（1 分钟）」按钮，用简版单芯模型完整跑完流程且对工分、时长、统计零影响；⑥全渠道任务同槽自动去重（保留冲突弹窗显式「都保留」选择），专注抽题池、月度打款提醒与跨天复制均避免重复。",
            "v2.25.1" to "①各大银行 App 动账弹窗接入记账：支出与入账严格分开——银行消费/扣款记入支出账本，工资代发/转账打款记为「收入」分类（不计入月支出总额，账本单独显示收入合计）；②周末打款照常抓取并标注「周末打款」，识别工资/月供/房租/定投等每月固定打款规律，确认弹窗可一键勾选生成下月对应日期的准点核对提醒（遇小月自动取月末）；③金额识别自动跳过「账户余额」只取交易金额，严格拦截银行贷款额度、理财营销、优惠券、验证码和扣款失败通知；④线索导入模拟测试区新增银行周末打款/每月工资/快捷扣款 3 个脱敏模拟按钮可一键体验确认弹窗。",
            "v2.25.0" to "①星舰：火箭按 Rank 1→4 分级（助推越多射程越远、押金越高），每款火箭专属舱位座位图（6/10/18/24 席）；「流萤」小型火箭全员 0 押金免费试用（新用户直接体验），正式火箭累计专注满 60 分钟即可解锁（去掉工分门槛与助学金票），按座位标价直接交押金；底部新增邀请码免费兑换一次正式星舰（每码限用一次）；船票改整张固定内容抽纸下滑动画、乘客代号优先展示；修复输入框等深框黑字看不见。②任务详情新增「指定日期再次提醒」，把任务复制到未来某天并跳转到当天日历；今日「最近进程/最近安排」与日程卡左侧加生日/节日/日历专属 emoji（去掉左侧绿勾）。③根治 MCP 同步+手机日历自动导入双写导致 1 条变 2 条甚至 4 条：跨源内容槽位强判重、App 回写日历加归属标记防回灌、不再把日历导入/节日项推回云端或回写手机日历；节日与全天日历并入项自动结束不再要手动勾选。④小镇移除跨年守岁、烟花彩蛋与一切倒计时；雾改局部低位淡雾丝不再整屏白纱覆盖。",
            "v2.24.0" to "①星舰航程全面重做：火箭型号自选（赤霄/青鸾/瑶光/流萤不同构型）、母港地球自转定位动画、目的地穿云放大过渡、目的地列表展开收起、时长 5 的倍数且可直接输入（最小 15 分钟）、座位改俯视图点选（商务舱/经济舱不同标价、默认 100 工分起可自定义押金）、船票从上方出票口向下滑动打印动画、安检改穿宇航服/戴头盔/系安全带/舱门增压自动动画（不打钩、飞行自检保留）、航行数字渐隐式更新、火箭分离连续平滑动画、降落伞两段充气与海面溅落完整动画、日志改名「星舰航空日志」默认只展最新 5 条；需累计专注满 60 分钟且工分 >50 解锁，未解锁可预览地图/座位/打印动画但不可出票点火；舱内蓝牙改一键准备扫描、自动监听与断线重连、过滤耳机手表。②根治手机 Agent 经 MCP 重复建日程：云端与本地 MCP 内容级幂等去重、不同 id 同槽合并回写墓碑、排除自有 ICS 订阅日历回灌；手机日历导入日程删除必须二次确认，确认后写入持久防复活黑名单（换 eventId 也不再读回）。③适用人群重复窗口合并为一个可伸展收起的折叠面板。④小镇：特定节日时屏幕雨雪风雾缩减到 0.22 倍并收起叠层天气胶囊，画面简洁看得清节日内容；修复竖屏点按热区只移动不互动（统一热区池、可达落脚点与到达/近距兜底自动触发）。⑤修复桌面小组件字色/行高/刷新与深色模式全软件对比度；新增版本互传升级（WiFi/热点/蓝牙零云耗）。",
            "v2.23.0" to "①新增原创星舰航程强制专注（专注页第三标签「星舰」）：真实银河系旋臂与近邻 45 光年罗盘、今日 JPL 行星位置与距离航线、近地轨道倾角星图，可选 12 个真实目的地（天宫/ISS/月球/火星/比邻星/银心等），选舱位（5 种不同实景视角）、领船票（工分押金或助学金票）、系好安全带四步安检、飞行模式+关闭 WiFi+关闭移动数据硬自检（蓝牙可做舱内通信）、点火进入强制专注，违规超 10 秒触发返回舱伞降中止，抵达退还押金并记航海日志。②修复局域网互传：网络安全配置原只放行模拟器 10.0.2.2 导致真机小镇开服/附近互传/MCP/工具广播 HTTP 全被拦截；新增 UDP 信标与多网段多端口扫描、显示真实端口与多网卡 IP、点服主条目直接连接并显示握手结果与失败原因。③同房玩家位置改为每帧指数阻尼平滑插值、局域网心跳提速、防掉包清空与传送吸附，修复手机看网页小人卡顿闪现。",
            "v2.22.0" to "①英语阅读按有效阅读时长、滚动覆盖与理解自测自动判定完成情况，无需手动点打卡。②小镇烟花纳入深度排序不再与框穿模，删除中央许愿池，节日标题移入左上角不再居中突兀，公共节假日做成小镇特色物件实体并保留今日/日历入口去重（同一节日只显示一条）。③模拟弹窗全面脱敏（不出现真实姓名、证件、账号、座位隐私），模拟高铁票等改弹朝夕自家风格弹窗；新增微信、支付宝消费金额弹窗识别，经用户确认后记入记账本并防重复入账。④小镇天气具象化与 NPC 反应：下雨打伞、下雪打伞加穿厚、冰雹四散逃跑、大风风线与落叶、浓雾能见度渐变。⑤全局切换与文字弹出动画、所有弹窗窗口缩放淡入退场动画补齐；修复华为等机型今日页右上角完成率与「今日目标」大字挤压溢出；新增使用人群界面（长辈关怀/老年人、通用、学生、职场、青少年简明）与 145% 特大字；未登录默认进入本地体验账号（带体验编号，本地功能免费可用，云端同步/排行/云 AI 免费额度/云端同服等受限并清晰提示，登录即可解锁）；官网下载按钮改为实时解析 GitHub 最新真实安装包资产，修复旧链接 404。",
            "v2.22.0" to "①英语阅读按有效阅读时长、滚动覆盖与理解自测自动判定完成情况，无需手动点打卡。②小镇烟花纳入深度排序不再与框穿模，删除中央许愿池，节日标题移入左上角不再居中突兀，公共节假日做成小镇特色物件实体并保留今日/日历入口去重（同一节日只显示一条）。③模拟弹窗全面脱敏（不出现真实姓名、证件、账号、座位隐私），模拟高铁票等改弹朝夕自家风格弹窗；新增微信、支付宝消费金额弹窗识别，经用户确认后记入记账本并防重复入账。④小镇天气具象化与 NPC 反应：下雨打伞、下雪打伞加穿厚、冰雹四散逃跑、大风风线与落叶、浓雾能见度渐变。⑤全局切换与文字弹出动画、所有弹窗窗口缩放淡入退场动画补齐；修复华为等机型今日页右上角完成率与「今日目标」大字挤压溢出；新增使用人群界面（长辈关怀/老年人、通用、学生、职场、青少年简明）与 145% 特大字；未登录默认进入本地体验账号（带体验编号，本地功能免费可用，云端同步/排行/云 AI 免费额度/云端同服等受限并清晰提示，登录即可解锁）；官网下载按钮改为实时解析 GitHub 最新真实安装包资产，修复旧链接 404。",
            "v2.21.1" to "手机日历普通日程、生日、纪念日与公共节假日自动并入朝夕正式任务与进程（防双向重复、删后不反复加回、可在日历小工具开关）；圣诞/元旦/春节/重阳等节日拥有专属日程图标徽标、内置准确节日日期与小镇特色物品实体和物件导览；行程线索强过滤广告与新闻推送；旅行结束或完成后自动撤下行李箱与出发站台；专注「从今天任务里选一件」只抽今天未完成任务并自动清理已完成绑定。",
            "v2.21.0" to "①行程类（旅游/旅行、出差、会议、考试、通勤等）固定按时间段进程处理，不再显示自选勾选，到点自动结束；只有任务、作业、工作类事项可手动完成。②白噪音删掉电视雪花与风扇白噪，前几种环境音做低沉近场柔化。③小镇移除彩花球、节庆活动、秘境悬浮按钮与东操场、右上角附近电量拓展（底层节庆/秘境内容保留）；删去小镇专注下的「高铁车厢旅行」按钮行，改为按当天行程在小镇里摆餐桌、露营帐篷、行装路牌等氛围物件；套圈支持点奖品直接扔且横屏按钮不再被挤出屏；圣杯重做三掷成签并配解签人清婆婆在旁；火车站改准点停车小游戏；谷仓与大农场改湿度/除草/星级与每日订单制；公告栏改为干净的小镇新闻；NPC 晚间按 21:00–22:40 错峰走回宿舍睡觉；车厢与舷窗窗外按现实昼夜变化。④课表与考试新增「作息」标签，支持职场班表模板、跨夜班与排班文字解析。⑤修复任务完成彩带开关无反馈、设备布局模式点击无效（现可弹窗自选并手填断点宽度与列数）、短信/通知行程线索文字遮挡及深色模式字底不匹配。⑥已配置自有 AI API 或 Agnes Key 时优先使用你自己的 API 额度，不再消耗云端免费次数。",
            "v2.20.2" to "①启动封面主视觉改用新版发光日环封面图圆形呈现，尺寸由旧版 184.dp 收小至 164.dp（外框 172.dp），保留入场描边节奏淡入与「朝夕 / 把今天，安顿好。」字标动画；②Android 12+ 系统闪屏图标换为新版圆形徽章封面图（背景与封面同色 #173B31，不再顶满放大），桌面自适应图标与全密度方图标同步换新版。功能、布局与交互其余全部不变。",
            "v2.20.1" to "①任务与进程分开：「任务」做完手动勾选确认（保留二次确认），「进程」（会议、考试时段、写明几点到几点的安排）不再显示标记完成/取消完成与确认弹窗，到结束时刻自动结束并自动撤掉闹钟与通知；前台每 10 秒核对，后台由精确闹钟触发。②智能拆解结果卡标明「任务 / 进程」，可点标签一键纠正；编辑页可选手动任务或自动结束进程并填结束时间。③准考证时间明确标「从 HH:mm 到 HH:mm」（预览、列表、日历与主页同步），缺结束时间明确提示补全。④在准考证页与智能拆解页互相说明「准考证 / 任务 / 进程」三类用途并提供一键互跳；网页 PWA 同步同样规则。",
            "v2.20.0" to "①小镇与专注深度融合：专注页默认回到小镇实景，用「这次想干成什么」一句话目标和「小邮筒杂念信箱」代替抽象术语；广场北侧新增「专注晶石台」——专心时晶石在台上慢慢长高，认真专注完凝成的晶石直接摆上台面，点开可看每颗来历，邮筒和晶石里的杂念都能一键转今日待办。②实景沉浸动画：今天有旅行任务时自动识别进入高铁车厢、飞机舷窗云海或大巴公路（弹窗内可一键切换交通方式），有电影任务进入影院观众席巨幕放映，另有舞台演出、会议室、医院候诊、餐桌美食、自习室专属画面；在地图出发站/影院或专注页「今日行程实景」点一下就能进，播完自动结算。③去鸟居加抛掷圣杯：原鸟居全部换成中式彩绘飞檐牌坊「星愿坊」与铜香炉，新增抛掷圣杯（一阴一阳圣杯、双阳笑杯、双阴阴杯，每日福缘有上限），网页同服版同步更新中式牌坊与圣杯。④互动防连点与刷分修复：实景播放期间地图互动自动锁定不重复触发，冷却中不再反复播特效，修复音乐长椅和网页端宝箱、书店、求签等无冷却刷工分问题。⑤建模图层穿模修正：室内家具与人物统一按脚底深度排序（人走到桌后不再浮在桌面上），节日展台拆分成各自底座深度。⑥套圈重做与帧率优化：改手动拖拽/滑杆跟手瞄准带落点预览、抛物线精确落点、前后排错位奖品防套不中前排、每日工分封顶，动画只在画布绘制阶段更新不反复重组界面。⑦同服网页端操作手机卡顿优化：服主缓存日历与摘要数据、把合并与建包放后台线程，网页静止心跳自动放慢并避免重复刷新界面文字。",
            "v2.19.0" to "①专注系统原创重构为「心流调律 · 共鸣晶谱」：去掉种树养成式循环，改为「锚点目标 + 杂念暂存舱」认知卸载启动、呼吸调谐—深度共鸣—收束整合三阶段心流频带主视觉、「走神自察与回神计数」机制、「心流光谱晶片」参数化生成收藏（每片晶体的切面、高度与色带由本次专注数据唯一生成），晶片关联杂念可一键转为待办；原小镇漫游与器物收藏作为独立标签完整保留。②附近互传协议升级为完全自研的 ZXLink 协议（独立端口 48731、独立组播地址、自研 API 路径），全面清除代码与界面中第三方互传应用的名称、路径与协议标识。③白噪音音源文案统一为 CC0 公共领域真实环境录音表述（保留每段录音作者与来源溯源链接），环境音英文副标题去除易混淆词。",
            "v2.15.2" to "①日历「历史」移出顶部分段栏：分段栏恢复「日历 / 记账 / 日程本」三段舒适间距，历史改为标题栏右侧小圆图标（时钟图标），点开弹窗查看完整往期记录。②签到与今日进度并入第一张「日期与天气」卡底部横条（进度条+完成数+连续签到+签到按钮一体），取消下方独立的签到进度 section，并去掉顶栏重复的签到胶囊（头像保留），主页布局自定义说明同步更新。③远控互传修复三处：传文件「更多来源」新增「打开微信去聊天里选文件分享」「打开 QQ」按钮（只在点击时直接拉起对应 App，附微信内「分享 → 朝夕」用法提示）；点「微信文件 / QQ 文件」标签只切换文件列表不再自动弹目录授权，且微信与 QQ 的授权目录分开记忆、目录选择器通过 EXTRA_INITIAL_URI 直接定位到对应 Android/data 包目录；附近设备发现修复（原误拿本机随机端口扫别人、组播走错网卡、无子网广播兜底、扫描线程池反复叠加且超时 2.5s）：现固定扫默认监听端口并做防重入快速并发扫描、按网卡组播+子网定向广播+255.255.255.255 广播三通道公告、修正单播回包目标端口，界面新增扫描状态与收到发现包计数。④逻辑理顺：把混在「接收」页的「链接分享（对方不装 App 收我的文件）」移回「发送」页；「接收」页保留免确认自动保存开关并写清含义，传输记录也按当前页签分别显示「发送记录 / 接收记录」。⑤小镇预加载与加载页：App 主界面加载后后台线程预计算寻路网格与各室内缓存；进入小镇/切换室内场景先显示进度加载页，后台完成网格与热区计算、主线程 A* 缓冲预热并等首帧画完后再揭开画面（加载期拦截点击）；A* 改为复用线程本地数组免每次分配 380KB 触发 GC，结界网格多版本 LRU 缓存不再每次离开重进都重建。⑥行程线索只认真行程、告别广告骚扰：严格只认火车票/高铁车次出票、航班号机票确认、酒店入住确认、正式会议邀请和医疗预约成功，加入促销/秒杀/领券/拼团等广告词一票否决，移除「活动/演出/诚邀」等泛词；按系统通知唯一标识 sbn.key 跟踪——同一条通知没消失（哪怕倒计时刷新）绝不重复弹窗，监听 onNotificationRemoved 在原通知消失时同步删除后台去重记录与对应提醒卡片，下次再弹出相似新通知不会误判，且全局同时最多只弹一个确认窗。",
            "v2.15.1" to "放慢小镇环境机械动画与装饰摇摆频率，让背景节奏和正常步行的 NPC 协调一致：①风车丘大风车叶片从 1.1 rad/s（5.7 秒一圈）降到 0.26 rad/s（约 24 秒一圈，慢 4.2 倍）；②星竹旋转飞椅从 1.25 rad/s（5 秒一圈）降到 0.28 rad/s（约 22 秒一圈，慢 4.5 倍），保留不跳位不变色修复；③旋转木马转台从 0.85 rad/s（7.4 秒一圈）降到 0.22 rad/s（约 29 秒一圈），马匹上下起伏从 4.5 rad/s（1.4 秒一轮）降到 1.3 rad/s（约 4.8 秒一轮）并收窄振幅；④摩天轮大轮从 0.42 rad/s（15 秒一圈）降到 0.075 rad/s（约 84 秒一圈）并减弱座舱晃动；⑤六一纸风车从 6 rad/s（1 秒一圈）降到 0.95 rad/s（约 6.6 秒一圈）。同时把所有灯笼/宫灯串、花草花簇、布棚布边、柳枝、农作物等日常微风摇摆从 2~2.8 rad/s 统一降到 0.85~0.95 rad/s 慢摆，喷泉起伏从 5 rad/s 降到 1.5 rad/s，篝火/热气球喷火从 14~18 rad/s 频闪改为 2.4 rad/s 柔和呼吸，冰场小人改为慢速滑行不迈腿。NPC 步行速度与步态、钓鱼看漂提竿信号与专注开工动作保持原样不变。",
            "v2.15.0" to "①云端全量资料同步与多设备管理：同一邮箱可同时在多台手机/平板/电脑登录；昵称、头像（emoji 与照片压缩图）、学段、布局偏好、任务日程、日程本手记与打卡自动合并同步（按最后修改时间选最新，不覆盖较新本机数据，可在账号管理关闭自动同步）；新增账号管理面板查看已登录设备并远程下线其他设备，被下线设备心跳检测后自动退出。②云反馈中心：支持 Bug/闪退、功能推荐、体验优化分类提交到云数据库 feedback 表（未登录也可提交，他人不可读你的反馈），内置全局崩溃捕获器可一键附带异常堆栈，并可查看本人历史反馈。③修复小镇进屋「人物消失像被卡出去」：室内场景补齐主角 chibi 绘制、地面热点光圈与值班居民，室内寻路改为 4px 网格 A* 绕家具行走，点设施可直接自动走过去互动；室内新增常驻「返回小镇」按钮，合并小屏顶部 chip 排并优化镜头构图。④修复远控互传双微信反复弹应用选择器：根因是在组合期执行 launchApp 拉起微信且每 900ms 扫描自增重组重复触发，现改为纯包可见性检查且带 2 秒防连点，只在用户点击「打开微信/QQ」按钮时才跳转；取消选文件时清空挂起发送目标。⑤删除任务编辑页无用的「地图搜点」入口。⑥设备识别与平板适配：新增 HarmonyOS / HyperOS / MIUI / iPad / Android 平板识别与布局模式三档切换（自动/平板双栏/手机紧凑）；舒尔特方格改为按剩余空间自适应正方形盘面，平板/大屏自动左右双栏，手机免滚动一屏操作，彻底去掉切模式 AnimatedContent 与节流。⑦横屏小镇 Dialog 销毁回调不再回写 expanded 状态并捕获系统栏恢复异常，规避鸿蒙/小米切换模式窗口竞态闪退；游戏厅子游戏按返回键退回大厅列表而非关闭整个游戏厅。⑧隐私政策同步更新至 v2.15.0：如实补充多设备云同步、设备管理与反馈上传的数据范围与隔离规则，按重大变更重新确认一次。",
            "v2.14.9" to "①修复线上版本舒尔特方格切换规模/模板闪退：盘面任何状态都保证满格数据、切规模即时生效（游戏中也可直接切）、格子按尺寸独立 key 隔离并彻底去掉盘面 AnimatedContent 交叉过渡；色词干扰同步去重叠动画并修复切 4/6 色首题取旧色表。②日记本升级为「日程本」并迁入「日历」页第 4 个分区：先看当日日程（点条目直达详情）再写心情/照片/小确幸，支持未来日期预写、一键回月历，原日记数据全部保留；我的页小工具「日程本」直达日历日程本。③首启隐私协议强化：明确写明邮箱地址用于账号注册、登录、6 位验证码发送与找回密码，首启必须滑到底+读满 12 秒+勾选确认后才能进入邮箱登录/注册页，登录页发验证码与登录/注册也带隐私阅读门禁，设置里可随时查看全文。④专注小镇连接真实行程：当天有看电影/观影行程时小镇出现露天电影院（动态银幕、放映光束、爆米花桶与互动观影飘星动画），当天有旅行行程时出现旅行出发站与循环小巴士、纸飞机航迹，并有行李箱小跟班一路跟随主角；作业/会议/行前准备等普通任务不触发。⑤修复小镇彩灯/彩旗跳动：主街彩旗改平滑悬垂彩绳与微风轻摆三角旗、生日气球拱门改连贯波浪、飞椅修复按排序索引回算绳顶导致换椅跳位变色、暖光呼吸频率调慢调柔。",
            "v2.14.8" to "小镇：节日与节气扩至 75 个主题并配专属展台/道具/天空动画模型，节日窗口整体拉长（圣诞严格 12/24–12/26，非圣诞零圣诞帽/圣诞树残留）；新增 4 个境界解锁秘境（花海风车谷二境、樱花湖岸灯道二境、星砂竹林秘境三境、云杉温泉幽谷四境），围栏与底座碰撞、结界路障与光幕拦截寻路和摇杆移动，秘境导览一键前往门口；13 个新地标模型（摩天轮、旋转木马、音乐喷泉、飞椅、灯塔光束、热气球喷火、冰场滑冰等）与 14 处采集点，互动改为物品抛物线飞入、粒子光环、伸手采集动作与音效实机反馈；小镇坐标改为 Canvas 帧级重绘与静态地表位图缓存大幅减卡顿。行程线索：前台命中邮件/通知关键词立即弹「发现行程」确认框，后台发通知点击进确认，确认才写入且防重复，原「地图搜点」小工具改为「行程扫描」并支持一键测试弹窗。今天页：每次进 App 强制刷新天气、修复天气乱跳与体感不符；右上角新增签到区块且日历下保留签到卡，修复签到后 100% 百分号错位；日历历史改为图标分段选择器；完成今日任务放彩带与提示音（可开关）；设置新增「主页布局自定义」自由开关、排序模块并把小工具宫格等卡片加入主页。智能排期排除旅行本身但自动生成行前准备且幂等不重复。英语阅读打卡按用户自己的频次记录不再自动进入专注中。桌面组件新增「每日任务一览」「快捷签到」并支持一键添加到桌面。白噪音换用所选片段统一响度、限幅防噪并做多 parts 随机交叉淡化过渡（13 种音色）。",
            "v2.14.7" to "白噪音改用 CC0 公共领域授权的真实环境录音（12 种全部离线内置，含真实电视无信号「雪花屏」宽带白噪音，经频谱平坦度验证非高频啸叫），彻底告别代码合成音色，弹窗内可查看每段录音的作者、原始页面与授权；新增多路真实录音无缝循环混音，勾选切换只淡入淡出对应音色，睡眠定时到点自动淡出并修复定时被误清空。修复舒尔特方格「完成后点下一关/切尺寸/快速连点」100% 闪退退回桌面：根因是 AnimatedContent 过渡动画里旧盘面读取了已清空的新列表触发数组越界杀进程，改为原子会话状态机并新增真正的「下一关」进阶按钮（3×3→4×4→5×5→6×6 循环闯关），同时加固背单词「下一题」连点跳题与新手引导越界索引。文件互传升级为自研近场互传协议与交互（全部原创实现）：局域网自动发现附近设备卡片、选文件点设备或点设备选文件、接收端弹窗确认（可勾选部分文件/信任设备免确认）、快捷保存、可选 PIN、通知栏直接接收或拒绝、实时进度与速率与取消联动清理半成品，以及「链接分享」让同网电脑/手机浏览器不装 App 也能下载文件；原配对码远控传文件通道保留兼容。",
            "v2.14.6" to "云端 AI 已登录误报需登录的最终根因修复：平台外层网关会把 /api/* 自定义接口的标准 Authorization 头改写成它自己的凭证（实测到达服务端头长从 324 字节变成 54 字节），改用自定义 x-zx-user-token 头透传用户登录态（服务端已用真实 JWT 端到端实测 AI 拆解、OCR 复核、免费额度扣减全部 200 通过，坏 token 严格 401 不扣次数）；并移除临时诊断字段。包含 v2.14.5 的 NPC A* 防卡脚与今日安排完成二次确认。",
            "v2.14.5" to "修复三处：①已登录仍提示需先登录用云端 AI——服务端核验登录态改走数据库验证通道（此前内部用户接口回环失败导致误报 401），接口返回 401 自动强制续期重试一次；额度与加油包弹窗显示当前已登录邮箱、登录后自动刷新额度，去登录不再关掉底层拆解页丢失原文；②小镇 NPC 走路卡脚与原地踏步——改网格 A* 寻路加视线平滑，禁止斜切墙角，微散步与同行也走可行走路径，只有真实位移才播走路动作，玩家点地自动走路同样走 A* 路径；③今日安排标记完成改为先弹二次确认对话框，取消任务状态不变，确认才完成。",
            "v2.14.4" to "专注页顶部层级修正：页面标题「专注」固定在最上方并完整避开刘海与状态栏安全区（经典专注模式下也保留标题）；「小镇探索 / 经典专注」切换条与「英语阅读与背诵」依次下移到标题下方，其余地图与专注主线再往下排，不再顶到刘海。",
            "v2.14.3" to "小镇节日扩充为 22 个（中国节日 14 个最优先）：新增元宵、龙抬头、清明、端午、七夕、中秋、重阳、腊八、冬至、劳动节、儿童节以及国际劳动节/儿童节、愚人节、母亲节、父亲节、感恩节；内置 2020–2060 精确农历与节气换算（含闰月，不再局限 2026–2028 春节），每个节日配专属场景装饰（荷花灯/舞龙风筝/青团细雨/镜湖龙舟/鹊桥孔明灯/圆月玉兔月饼/菊花茱萸/腊八粥/饺子汤圆/风车糖果/康乃馨/火鸡丰收等）与居民祝福语，节庆面板按「中国节日 / 世界大节」分组可任意预览；清明与复活节重叠时中国清明优先。",
            "v2.14.2" to "专注小镇建模与动画精修：按地面纵深排序绘制消除穿模、道路全网整改不再穿过巧工阁等建筑与农田、路灯树木道具不重复不压路、补齐菜摊/粮肉铺/音乐长椅/小菜畦/宝箱/小船等画面、热点与居民移动位置同步、地图标签全部深底浅字高对比；横屏全屏只认摇杆与互动键，点画面绝不误触移动；钓鱼彻底去掉连点稳线改为纯看漂提竿（假动作试探漂+品质越高提竿区间越窄），扩充 17 种渔获分普通/优良/稀有/传说四品质，支持直接卖工分、吃掉加饱腹或送居民好友加好感，新增鱼篓页统一处理渔获；新增圣诞帽申领（全镇居民一起戴）、彩花球喷彩带互动与邻居送祝福、圣诞姜饼领取、各节日专属装饰与 NPC 祝福语，节庆面板可随时预览各节日镇景；专注页小镇互动上移到专注主线上方，删掉直接种菜只保留一起专注同服。",
            "v2.14.1" to "时间框架 NLP 重构（大概时间与具体时间合并为时间框架、与纯内容一对一配对，不按逗号硬切，放假休息与悬空时间片段绝不成任务也不粘标题）；今日两主卡整卡点击开合、去全部过程解释话术与置信度标签；设置新增全局字体大小（标准/舒适/长辈大字）；日历标题一行不换行、右侧「＋拆解/智能排期」上下排，调休平移与短信/通知行程线索收进右上角小窗口；会议识别移入任务详情直接回填本任务；快截止取消屏中弹窗改系统通知且只针对现存任务，排期不拉超 3 天老任务并排期后自动跳到今天；新增用户授权、纯本地的短信与通知行程线索确认导入；天气定位修复省份写死北京并接高德/逆地理省市区，不用带伞显绿色并标下雨时段，坐垫改提醒带纸巾/抹布；小工具合并一个展开收起并去重；专注切换防超屏、计时中收起小镇玩法防分心、新增英语阅读角自动打卡加工分联动今日英语任务；优化咖啡馆/虫鸣/列车/风声/海浪白噪音真实音色。",

            "v2.14.0" to "矩阵化简器改为独立外链（MatrixReducer Releases 下载安装 + SHA-256 校验，不再内嵌 matrix.html）；今日页极简重排：天气与今日目标合并为有主体视觉的一张卡（坐垫附白话解释），今日安排只放两个主卡（最近进程 / 最近安排，已完成不显示、生日纪念日优先排前、只展开最近一个），底部健康饮水+每日英语+今晚吃什么合成可展开收纳的一块，底下新增按档案兴趣推荐的新闻与实用知识卡（免 Key API + 缓存防限流）；日历二级页紧贴「日历 | 记账」，历史挪右上角小胶囊、手机日历连接收进右上角设置弹窗；智能拆解标题本地名词精修 + Agnes AI 免费模型（agnes-3.0-flash / agnes-2.5-flash）二次润色标题（填免费 Key 自动润色，国内网关直连）；冲突 NLP 确认（保留/替换/删掉）与提前提醒（10分/30分/1小时/1天等真实多闹钟）；手机 AI 助手桥接（导出提示词/分享/长按处理/剪贴板一键导入）；任务详情拍照留念自动写入回忆录；专注双版本切换（经典专注极简只露专注本体，强制/白名单/白噪音收进折叠；小镇一键开工计时卡置顶）；白噪音取消勾选立即停对应音色且修复停止崩溃；游戏厅改本机工分/时长记录前三并去掉瞬移导览；我的支持上传头像照片与改名，修复设置切换瞬间抖动；新增云端 AI 配额框架：服务端安全持有 Agnes Key（不打包进 APK），AI 智能拆解每用户每天免费 2 次（本地 NLP 拆解永久免费不限次），低置信（<85%）照片 OCR AI 文字复核每用户每月免费 4 次（只发去敏文字不上传照片，失败自动退回次数），额外次数支持邀请码/卡密兑换与购买加油包下单（原子防重复入账）。",
            "v2.13.0" to "Star 真实核验（公开名单查询 + 临时 Token 本人核验 + 云端防重，未登录也可先查）；白噪音扩至 12 种音色可任意混音与定时；2048 方块移动/合并/弹出动画、舒尔特变种与游戏排行；今日页扁平签到栏、课程/天气/安排上移、英语与今晚吃什么同行，小秘书融入详情/地图/账单等场景；历史任务自动归入「历史」，新用户纯净 0 示例；手机日历改用 Instances 展开重复生日，生日蛋糕气球与专属生日帽寿星 NPC；小镇地图扩至 1280×820、12 块精细农场、58 个交互热区、居民闲逛动画、精确节日日期与公告栏；App 与网页共用同一服主世界（局域网服主/加入、云端房间码、PC 也能开服）；作坊手册与小镇生活合并；高德 Key 零基础 5 步教程与真实测试；全局弹窗与页面切换过渡动画。",
            "v2.12.0" to "小镇扩建为 760×460 大地图（新增东操场/风车丘/东菜园与互动）、节日与生日装饰、修复喷泉造型与钓鱼误点；接入手机系统日历（含生日标记）；新增小组任务与好友码、会议通知/截图 OCR 识别会议号、任务地点与行程秘书（高德通勤 + 碎片时间 + 饭点餐厅）、DDL 截止日期漏斗桌面小组件、请假调休整体平移、微信/支付宝 CSV 账单导入、专注白噪音（雨声/白噪/低频）；头像与 Star 奖励；智能拆解休息句不再并入标题。",
            "v2.11.0" to "账号安全升级：注册二次确认密码、显示/隐藏密码、找回密码（邮箱验证码重置）；最小化云端同步昵称/学段/工分/时长并在本地保留；新增「今晚吃什么」（随机抽一道、想吃清单、云端共享与集体评分、可选高德附近餐厅）；CET-4 / CET-6 本地词库（2,607 + 2,345 词）；每日英语新闻从官网同步、点词在线翻译；屏幕使用提醒支持阈值 / 冷却 / 每日上限设置；更新失败提示换时段重试；修复底部导航与朝夕账号浮层冲突；远控光标闲置自动隐藏（v2.10）。",
            "v2.10.0" to "新增回忆录（电影/旅行/聚餐等标签 + 拍照/相册照片 + 详情预览 + 导出分享）；日记本升级（心情、天气、标签、照片、小确幸、纸上预览与分享，深色适配）；一周复盘（完成/专注/签到/回忆统计 + 下周重点，可导出为周报）；专注游戏厅（2048、舒尔特方格 3×3–6×6、色词干扰 4/6 色，难度可选、最佳成绩本机保存）；小镇新增游戏厅建筑与彩旗/气球/喷泉装饰；远控光标闲置 2.2 秒自动隐藏；验证码邮件品牌模板与提示。",
            "v2.9.1" to "智能拆解：修复深色模式下「倒出来」、底部「全部上传到日程」、类型提示条与原文片段高亮对比度；口语时间归属修复（「今天下午没什么事，但是明天要交论文」不再被今天吞掉）；标题清洗（「1月10号的时候需要开一下实验室大组会」→「实验室大组会」）；没写时刻统一按全天并提示补充；「这周末」按周日；置信度分档显示（青绿 ≥85 / 琥珀 70–84 / 珊瑚红 <70 并提示核对）；准考证表格 OCR 补全科目 / 教室 / 座号并自动去敏学号姓名。",
            "v2.9.0" to "暗色模式全站对比度修复（周概览与月历选中日、今日已签到勾号、坚持徽章图标与计数、设置与弹窗等）；首次进入先登录朝夕账号（邮箱登录 / 验证码注册，可先离线使用），新增云排行榜（工分榜 / 使用时长榜）；首启引导精简为学生与上班族三件事；今日页顶部新增「重要日程」优先卡（只显示最近一个，进行中显示进度，截止日期不进入），日历与列表可点星标标记重要；每日英语新闻移到今日页，文章内高亮 3–6 个重点生词可点；课表与考试入口移到日历右上角；天气修复城市名重复、支持自动定位与任意城市搜索、三张结果卡等高。",
            "v2.8.1" to "界面精简：零散入口合并成一个「小工具」宫格（远控互传 / 课表考试 / 习惯日历 / 日记本 / 桌面组件 / 英语背诵 / 英语新闻 / 矩阵化简器 / 悬浮译），「我的」页不再分学习、设备协作、学习工具三块；习惯日历与桌面组件从设置页移到小工具，不再重复出现；专注页移除重复的英语新闻大卡；今日页把今日安排提到最前，天气与健康移到事项之后。",
            "v2.8.0" to "双端文件互传 + 跨形态远控加固：新增「传文件」页——同一配对码、同一 Wi-Fi / 热点或蓝牙下两台设备互传照片、视频、文档（独立文件通道 47812 / 蓝牙 ZhaoxiFile，2 GB 上限、定长二进制、SHA-256 校验、失败自动清半成品），收到的照片进相册、视频进 Movies/Zhaoxi、文档进 Download/Zhaoxi；来源仿打印店：手机相册、手机文档、微信文件 / 相册、QQ 文件 / 相册，支持从微信 / QQ / WPS 等「分享 → 朝夕」缓存后一键发送；加固华为平板作控制端时被控手机没反应——控制指令优先队列、move 单槽合并 + 24ms 节流、2.5s 心跳 / 9s 超时明确提示、横屏统一缩放、外接鼠标 / 电脑模式滚轮与拖动，被控端屏幕尺寸随旋转刷新、手势被拒绝自动重试一次、连接期间唤醒屏幕。",
            "v2.7.9" to "配置向导：自动识别手机系统（小米 HyperOS / MIUI、华为 HarmonyOS / EMUI、荣耀 MagicOS、OPPO·一加·realme ColorOS、vivo·iQOO OriginOS、三星 One UI、原生 Android），把通知、后台运行、自启动、精确闹钟、无障碍、悬浮窗、使用情况访问、安装未知应用和 AI 接口（API 配置）、MCP 日程同步做成清单；点任意一步自动跳到这台机器对应的设置页（厂商页面直跳不到就依次换下一个），并在屏幕上方浮出可拖动的引导卡——写清这一步在这台机器上点哪里，开启后自动识别、振动提示并把你带回朝夕（系统设置页用无障碍受信任浮层，普通悬浮窗之上也能显示）。",
            "v2.7.8" to "触控板长按 = 按住左键（不是长按一下就松）：按住不动弹出菜单 / 选中，按住后继续移动 = 拖动（桌面图标、滑块、选中的文字跟着走），抬手才松开；被控端用无障碍分段续接同一根手指实现真拖动。手势对齐联想笔记本触控板：单指点击单击 / 双击双击 / 长按按住可拖；双指轻点右键、双指上 / 下 / 左 / 右滑对应方向滑动、双指捏合放大缩小；三指上滑多任务后台、三指下滑返回桌面（左滑返回、右滑通知栏保留）。",
            "v2.7.7" to "手机远控修复与多指触控板：修好「连上了但操作不了对方」——之前界面发出的指令在主线程直接写 socket，被系统禁止网络在主线程而静默失败；现在改为独立写线程队列发送，并用回执把失败原因（对方锁屏 / 无障碍被关 / 手势被取消 / 超时）直接提示出来。连接期间被控端自动保持亮屏，息屏时自动唤醒、滑动锁自动上滑解锁，每条手势按真实完成结果回执。触控板对齐笔记本：单指移光标、轻点左键、双击双击、长按长按、右下角轻点右键；双指轻点右键、双指滑动滚动、双指捏合缩放；三指轻点/上滑最近任务、下滑桌面、左滑返回、右滑通知栏。",
            "v2.7.6" to "课表与考试接入日历与今天：课程按教学周 + 作息表换算成具体时段（周次 1-16 / 单双周 / 学期开始日），考试按日期；月历与周概览出现课表 / 考试圆点，当天议程按时间排在任务前面，点卡片直接打开「课表与考试」修改，改完日历与今天立刻同步。新增「我的 → 手机远控」：两台装了朝夕的手机在同一 Wi-Fi / 热点或已配对蓝牙下，一台当翻页笔与触控板——上一页 / 下一页翻 PPT、抖音、文档（上下滑动），触控板拖动移动被控端屏幕上的圆点光标，轻点单击、双击双击、长按长按，另有返回 / 桌面 / 多任务；被控端用无障碍服务注入动作，每次开启随机 4 位配对码，局域网直连不经任何服务器。",
            "v2.7.5" to "拍照 OCR 前先做整页版面分析：图片太小先放大、倾斜先自动转正（投影方差估角 -10°~10°），整页横拍/倒拍自动试 90°/180°/270°；一页里并排或上下多张准考证按空白间距切分成多份分别解析；「第一行列名是科目/时间/地点/座位」的考试安排表按列坐标逐行还原成多场考试；课表除了星期在列，也能认星期在行、节次在列的竖表/转置表。",
            "v2.7.4" to "课表 / 准考证拍照识别改为内置离线 OCR（中文 + 英文/数字/标点模型打包进 App，不联网、不需要配置 AI）：按文字坐标还原「周一~周日 × 节次」网格，自动拆出课程名、周次（含单双周）、教室、教师；准考证自动提取科目、日期、上下午时间区间、考场、座位（准考证号/身份证号不保存）。离线认不出且你配置了视觉模型时，可遮住隐私再交给 AI 兜底。口语化一句话拆解同步升级：过滤「帮我记一下」、放假不建待办、日期区间 + 每天自动展开、月底一周窗口变成多日行程、跨句补时间并沿用晚上时段。",
            "v2.7.3" to "安卓端更新到 2.7.3（含 2.7.2 全部改进：内置英语新闻与自动打卡、深色模式配色修正、媒体音量提示音、圈选式首次导览、组件页点击穿透修复）。账号与排行榜由网页云端版提供：用浏览器打开 zhaoxi-rank.app.workbuddy.host（或从官网网页版「我的 → 排行与账号」进入）即可用邮箱注册/登录、找回密码，查看工分榜与使用时长榜。",
            "v2.7.2" to "专注页「每日英语新闻」改为内置短文（外链已失效）：点生词看中文释义、滑到文末并停留 8 秒自动打卡 +5 工分，不再需要点打卡按钮；复习完成一轮自动 +2（每日 3 次），闪卡/默写/选择/段落都算。深色模式任务完成卡与新闻卡改跟随主题；全部提示音改用音频合成并走媒体音量，完成事项也补了音效；设置→音效可点「试听」。首次导览改为小朝带路的圈选式引导，逐步圈出真实控件；桌面组件页修掉点击穿透（点 4×4 会误触下层的主题/语言按钮）。",
            "v2.7.1" to "首次使用新增「功能导览」：用普通学生能看懂的话讲清朝夕能做什么、各功能藏在哪，并专门解释「手机 AI 助手 + MCP」是什么、怎么 3 步开启；最后一页可直接选「去设置开启」（自动打开 MCP 对话框并复制地址）或「以后再说」。设置里「功能导览」可随时重看，MCP 对话框也改成了白话 3 步说明。",
            "v2.7.0" to "小镇可玩性升级：食堂吃饭「咬—嚼—咽—消化」动画、后厨帮工洗盘子赚工分、钓鱼改为区间随时间收窄的连点稳线；日记本改为书页外观并支持纸上预览与分享；学习工具移到「我的」、每日英语新闻与复习奖励放到「专注」；任务详情去掉判定依据 / 原始表达，可拍照上传作业附件；新增屏幕使用提醒（娱乐应用超时通知）与小朝宠物桌面组件；音效开关；常用国外城市一键切换；MCP 打开自动拉取、只推送本次改动。",
            "v2.6.0" to "小镇生活 2.0：树下捡香菇、花坛摘野花、工坊拿材料（边角木料/陶土/线团/齿轮）；菜摊粮肉铺买食材、9 道菜谱在灶台做菜、食堂 6 道菜与咖啡馆 5 种饮品点单；背包里吃东西（饱腹度 + 小朝成长）；新增「日记本」（我的 → 日记本：每天一页 + 心情 + 自动统计完成/专注/签到）。",
            "v2.5.4" to "今天页合并「近一星期安排」：点周概览任意一天，下面直接看那天的安排；周概览跟手拖动 + 切周动画；设置去掉「AI 智能体联动 · 连接自检」；手机日历改为直接写入系统日历（不再导出 .ics 文件）；MCP 服务泛化 + add_events / 手机日历订阅地址。",
            "v2.5.3" to "新增「AI 智能体 · MCP 日程同步」：小爱同学等 AI Agent 通过 MCP 服务读写日程，App 内一键拉取 / 同步 / 自动同步（每次打开 App 时推拉一次）；网页版对齐手机端（建档可跳过、引导阶段不再显示点了没反应的侧栏导航）。",
            "v2.5.2" to "新手引导真动效（聚光孔平滑移动 + 呼吸光环 + 手指指示）；喝水 4 秒冷却 + 上浮反馈；学习工具可折叠；拆解器按「时间节点 + 事件」重构（一个时间点可挂多个任务、口水词词库）。",
            "v2.5.1" to "安卓端同步 v2.4 / v2.5 全部能力：国外城市天气与时区；周概览左右滑动切周、过去日期浅灰；近一星期安排；健康与饮水（手表/手环体征 + 喝水提醒）；小镇可进入咖啡馆 / 食堂室内、菜畦采摘与喷泉许愿；同场玩家进镇；小朝喂食 / 摸摸 / 改名改图像按钮、老数据可补选一次形象；高亮式新手引导；系统分享 / zhaoxi://capture 深链接入 AI 智能体；导出 .ics 到手机日历；解析器接入词库。",
            "v2.4.0" to "天气支持国外城市（自动时区 + 搜索结果选择）；今天页周概览可左右滑动切周、过去日期浅灰可读；新增近一星期安排；健康与饮水（手表/手环体征 + 每日规划 + 喝水提醒）；设置内新增更新日志与功能说明、AI 智能体联动自检；小镇新增菜畦采摘与喷泉许愿。",
            "v2.3.0" to "小镇配色固定青草镇；小朝形象注册时选一次；新用户必填昵称 / 兴趣多选 / 隐私同意；智能拆解扩展 12 类事件；公告栏与场所面板可交互；专注页入口合并。",
            "v2.2.0" to "跨端世界状态同步：小镇 / 小朝 / 互动记录各端一致；小朝 5 形态养成；/api/world 房间通道。",
            "v2.1.1" to "设备识别 + iPhone 主屏幕安装引导 + 自动检查更新。",
            "v2.1.0" to "小镇 600×360 + 昼夜与天气同步；回家做菜、谈恋爱；双钓鱼玩法；课表避让排期。"
        )
        AlertDialog(
            onDismissRequest = { showWhatsNew = false },
            containerColor = CardWhite, shape = RoundedCornerShape(28.dp),
            title = { Text("更新日志与功能说明", fontFamily = Sans, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink) },
            text = {
                androidx.compose.foundation.lazy.LazyColumn(Modifier.height(420.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    item {
                        Text("功能速览", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = InkSoft)
                    }
                    item {
                        Text(
                            "拆解：一句话按逗号 / 然后 / 分号切分，逐项识别日期、时间、类型与标题，闲聊句自动丢弃；支持作业 / 考试 / 会议 / 任务与旅游、聚餐、电影、健身、购物、看病、纪念日、搬家维修、做饭烘焙、宠物、约会社交、通勤接送 12 类事件。\n" +
                                "小镇：点地面走路、点居民聊天；所有互动在「横屏游玩」里；咖啡馆 / 食堂可进店内，菜畦摘菜、喷泉许愿；配色固定青草镇。\n" +
                                "小朝：注册时选一次形象；喂食 / 摸摸 / 改名都是图像按钮；签到 +15、专注每分钟 +1、喂食 +20、每日首次抚摸 +8。\n" +
                                "健康与饮水：手表 / 手环体征或手动填写步数、睡眠、心率、体重，影响今日建议；喝水提醒按 30 / 60 / 90 分钟弹页内提示。\n" +
                                "AI 联动：系统分享文本到朝夕，或用 zhaoxi://capture?text=… 深链，把句子直接送进拆解页。\n" +
                                "数据：本地优先，换机用导出 / 导入 JSON；.ics 可把待办导入手机系统日历。",
                            fontFamily = Sans, fontSize = 11.sp, lineHeight = 18.sp, color = Ink
                        )
                    }
                    item { Text("更新日志", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = InkSoft) }
                    notes.forEach { (ver, body) ->
                        item {
                            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Paper).padding(10.dp)) {
                                Text(ver, fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Teal)
                                Spacer(Modifier.height(3.dp))
                                Text(body, fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 17.sp, color = InkSoft)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Box(Modifier.clip(RoundedCornerShape(50)).background(InkSolid).clickable { showWhatsNew = false }.padding(horizontal = 16.dp, vertical = 9.dp)) {
                    Text("关闭", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Lime)
                }
            }
        )
    }

    if (showMcpSync) {
        val mcpScope = androidx.compose.runtime.rememberCoroutineScope()
        val mcpCtx = androidx.compose.ui.platform.LocalContext.current
        var mcpUrl by remember { mutableStateOf(state.mcpUrl()) }
        var mcpToken by remember { mutableStateOf(state.mcpToken()) }
        var showMcpSecrets by remember { mutableStateOf(false) }
        var mcpAuto by remember { mutableStateOf(state.mcpAuto()) }
        var mcpBusy by remember { mutableStateOf(false) }
        var localOn by remember { mutableStateOf(com.zhaoxi.app.mcp.ZhaoxiLocalMcpServer.isEnabled(mcpCtx)) }
        var lanOn by remember { mutableStateOf(com.zhaoxi.app.mcp.ZhaoxiLocalMcpServer.isLanEnabled(mcpCtx)) }
        var localTick by remember { mutableStateOf(0) }
        var mcpStatus by remember {
            mutableStateOf(
                if (state.mcpLastAt() > 0)
                    "上次云端同步：" + java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.getDefault()).format(java.util.Date(state.mcpLastAt()))
                else "云端中转尚未同步过（用上方本机直连无需云端同步）"
            )
        }
        fun copyText(label: String, text: String) {
            val cm = mcpCtx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
            cm?.setPrimaryClip(android.content.ClipData.newPlainText(label, text))
            onBanner("已复制$label，去 Agent 的 MCP 设置里粘贴即可")
        }
        fun runMcp(kind: String) {
            if (mcpBusy) return
            if (mcpUrl.trim().isBlank()) {
                val tip = "未填写云端中转地址（默认关闭、无默认 sharecode），本次未执行云端同步；本机直连 MCP 无需此项"
                mcpStatus = tip
                onBanner(tip)
                return
            }
            mcpBusy = true
            state.setMcpSync(mcpUrl, mcpToken, mcpAuto)
            mcpScope.launch {
                val rawMsg = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    if (kind == "pull") state.mcpPull() else state.mcpPush()
                }
                val msg = com.zhaoxi.app.sync.McpPrivacyLogic.redactForLogOrMessage(rawMsg)
                mcpStatus = msg
                mcpBusy = false
                onBanner(msg)
            }
        }
        val localUrl = if (localTick >= 0) com.zhaoxi.app.mcp.ZhaoxiLocalMcpServer.localUrl() else ""
        val lanUrl = if (lanOn && localTick >= 0) com.zhaoxi.app.mcp.ZhaoxiLocalMcpServer.lanUrl(mcpCtx) else null
        AlertDialog(
            onDismissRequest = { showMcpSync = false },
            containerColor = CardWhite, shape = RoundedCornerShape(28.dp),
            title = { Text("AI 智能体 · MCP 日程联动", fontFamily = Sans, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Ink) },
            text = {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(androidx.compose.foundation.rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(TealSoft).padding(10.dp)) {
                        Text("📱 兼容说明：暂时只支持小爱同学（小米手机）", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TealStrong)
                    }
                    Text("把日程工具开放给手机上的 AI Agent：只要聊天内容涉及日程任务（如「帮我记一下明天下午三点交报告」「今天下午五点前…」），你不需要说出「朝夕」两个字，Agent 就会自动调用写入。",
                        fontFamily = Sans, fontSize = 11.sp, lineHeight = 16.sp, color = Ink)

                    // 本机直连卡片
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(TealSoft.copy(alpha = 0.45f)).padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(if (localOn && com.zhaoxi.app.mcp.ZhaoxiLocalMcpServer.isRunning()) "✅ 本机直连 MCP 运行中（推荐）" else "本机直连 MCP", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.TealStrong)
                                Text("同一台手机上直接写入，不用联网、零延迟落盘", fontFamily = Sans, fontSize = 9.5.sp, color = InkSoft)
                            }
                            androidx.compose.material3.Switch(
                                checked = localOn,
                                onCheckedChange = { on -> com.zhaoxi.app.mcp.ZhaoxiLocalMcpServer.setEnabled(mcpCtx, on); localOn = on; localTick++ },
                                colors = androidx.compose.material3.SwitchDefaults.colors(checkedTrackColor = Teal, checkedThumbColor = Lime)
                            )
                        }
                        Text(localUrl, fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Ink)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(Modifier.clip(RoundedCornerShape(50)).background(InkSolid).clickable { copyText("本机 MCP 地址", localUrl) }.padding(horizontal = 11.dp, vertical = 6.dp)) {
                                Text("复制本机地址", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Lime)
                            }
                            Box(Modifier.clip(RoundedCornerShape(50)).background(Paper).clickable {
                                copyText("MCP 配置 JSON", "{\"mcpServers\":{\"schedule\":{\"url\":\"" + localUrl + "\"}}}")
                            }.padding(horizontal = 11.dp, vertical = 6.dp)) {
                                Text("复制 JSON 配置", fontFamily = Sans, fontSize = 10.5.sp, color = Teal)
                            }
                        }
                        Text("用法：打开手机支持自定义 MCP 的 AI 助手 → 添加 MCP 服务 → 选 Streamable HTTP / HTTP → 粘贴上面的本机地址。工具已配置通用说明，对话提到日程即自动调用。",
                            fontFamily = Sans, fontSize = 9.5.sp, lineHeight = 14.sp, color = InkSoft)
                    }

                    // 局域网开关
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Paper).padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("允许同一 Wi-Fi 下其他设备连本机 MCP", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Ink)
                            Text("默认关闭；开启后带一次性随机口令防陌生人写入", fontFamily = Sans, fontSize = 9.sp, color = InkSoft)
                        }
                        androidx.compose.material3.Switch(
                            checked = lanOn, enabled = localOn,
                            onCheckedChange = { on -> com.zhaoxi.app.mcp.ZhaoxiLocalMcpServer.setLanEnabled(mcpCtx, on); lanOn = on; localTick++ },
                            colors = androidx.compose.material3.SwitchDefaults.colors(checkedTrackColor = Teal)
                        )
                    }
                    if (lanOn && lanUrl != null) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(lanUrl, fontFamily = Sans, fontSize = 9.5.sp, color = Ink, maxLines = 2, modifier = Modifier.weight(1f))
                            Box(Modifier.clip(RoundedCornerShape(50)).background(PaperDeep).clickable { copyText("局域网 MCP 地址", lanUrl) }.padding(horizontal = 9.dp, vertical = 5.dp)) {
                                Text("复制", fontFamily = Sans, fontSize = 10.sp, color = Teal)
                            }
                        }
                    }

                    // 云端中转折叠说明与原有字段
                    Text("云端中转（仅当 Agent 跑在云端服务器、无法访问你手机 127.0.0.1 时才需要；默认关闭、默认无地址无 sharecode，只有你自己填写保存后才显示与生效）：", fontFamily = Sans, fontSize = 10.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold, color = InkSoft)
                    OutlinedTextField(
                        value = mcpUrl, onValueChange = { mcpUrl = it },
                        label = { Text("自定义云端中转地址（默认留空；敏感参数默认掩码）", fontFamily = Sans, fontSize = 10.sp) },
                        placeholder = { Text("留空即关闭云端中转，粘贴你自己的地址后点同步保存", fontFamily = Sans, fontSize = 9.5.sp, color = InkFaint) },
                        visualTransformation = if (showMcpSecrets) androidx.compose.ui.text.input.VisualTransformation.None else androidx.compose.ui.text.input.VisualTransformation { text ->
                            val m = com.zhaoxi.app.sync.McpPrivacyLogic.buildQuerySecretMask(text.text)
                            androidx.compose.ui.text.input.TransformedText(
                                androidx.compose.ui.text.AnnotatedString(m.masked),
                                object : androidx.compose.ui.text.input.OffsetMapping {
                                    override fun originalToTransformed(offset: Int): Int = m.originalToMasked[offset.coerceIn(0, m.originalToMasked.lastIndex)]
                                    override fun transformedToOriginal(offset: Int): Int = m.maskedToOriginal[offset.coerceIn(0, m.maskedToOriginal.lastIndex)]
                                }
                            )
                        },
                        trailingIcon = {
                            Text(if (showMcpSecrets) "隐藏" else "显示", fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Teal, modifier = Modifier.clickable { showMcpSecrets = !showMcpSecrets }.padding(8.dp))
                        },
                        textStyle = androidx.compose.ui.text.TextStyle(fontFamily = Sans, fontSize = 10.5.sp, color = Ink),
                        shape = RoundedCornerShape(12.dp), maxLines = 3,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Ink, unfocusedBorderColor = Line,
                            focusedContainerColor = Paper, unfocusedContainerColor = Paper,
                            cursorColor = Coral, focusedTextColor = Ink, unfocusedTextColor = Ink
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = mcpToken, onValueChange = { mcpToken = it },
                        label = { Text("Auth Token（可选，默认掩码）", fontFamily = Sans, fontSize = 10.sp) },
                        singleLine = true,
                        visualTransformation = if (showMcpSecrets) androidx.compose.ui.text.input.VisualTransformation.None else androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        textStyle = androidx.compose.ui.text.TextStyle(fontFamily = Sans, fontSize = 10.5.sp, color = Ink),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Ink, unfocusedBorderColor = Line,
                            focusedContainerColor = Paper, unfocusedContainerColor = Paper,
                            cursorColor = Coral, focusedTextColor = Ink, unfocusedTextColor = Ink
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Box(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                            .background(if (mcpAuto) LimeSoft else PaperDeep)
                            .clickable(enabled = !mcpBusy) {
                                if (!mcpAuto && mcpUrl.trim().isBlank()) {
                                    onBanner("云端自动同步默认关闭：请先填写你自己的云端中转地址后再开启")
                                    mcpAuto = false
                                    state.setMcpSync(mcpUrl, mcpToken, false)
                                } else {
                                    mcpAuto = !mcpAuto
                                    state.setMcpSync(mcpUrl, mcpToken, mcpAuto)
                                    if (mcpAuto) runMcp("pull") else onBanner("自动同步已关闭")
                                }
                            }
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                    ) {
                        Text(
                            if (mcpAuto) "✓ 云端自动同步已开启（回前台即拉取 + 前台每 60 秒拉取）" else "开启云端自动同步（默认关闭；仅当你填写云端地址并主动开启后才会上传）",
                            fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.SemiBold,
                            color = if (mcpAuto) Ink else InkSoft
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.clip(RoundedCornerShape(50)).background(if (mcpBusy) PaperDeep else InkSolid).clickable(enabled = !mcpBusy) { runMcp("push") }.padding(horizontal = 12.dp, vertical = 7.dp)) {
                            Text(if (mcpBusy) "同步中…" else "立即双向同步", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = if (mcpBusy) InkFaint else Lime)
                        }
                        Box(Modifier.clip(RoundedCornerShape(50)).background(PaperDeep).clickable(enabled = !mcpBusy) { runMcp("pull") }.padding(horizontal = 12.dp, vertical = 7.dp)) {
                            Text("只拉取", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = InkSoft)
                        }
                    }
                    Text(mcpStatus, fontFamily = Sans, fontSize = 10.sp, color = InkSoft)
                }
            },
            confirmButton = {
                Box(Modifier.clip(RoundedCornerShape(50)).background(InkSolid).clickable { showMcpSync = false }.padding(horizontal = 16.dp, vertical = 9.dp)) {
                    Text("完成", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Lime)
                }
            }
        )
    }

    if (toolTripOpen) TripSecretarySheet(state = state, onClose = { toolTripOpen = false })
    if (toolLeaveOpen) LeaveShiftSheet(state = state, onClose = { toolLeaveOpen = false })
    if (toolMeetOpen) MeetingOcrSheet(state = state, onClose = { toolMeetOpen = false }, commitOverride = { items ->
        state.addTasks(items); toolMeetOpen = false
        onBanner("已添加 ${items.size} 项到日程（今日/日历已按时间排好）")
    })
    if (toolPlaceOpen) ClueImportDialog(state = state, onClose = { toolPlaceOpen = false })
    if (showSuggestDialog) {
        val sgCtx = androidx.compose.ui.platform.LocalContext.current
        val sgScope = androidx.compose.runtime.rememberCoroutineScope()
        var sgTitle by remember { mutableStateOf("") }
        var sgBody by remember { mutableStateOf("") }
        var sgBusy by remember { mutableStateOf(false) }
        var sgMsg by remember { mutableStateOf("") }
        var sgOk by remember { mutableStateOf(false) }
        com.zhaoxi.app.ui.components.AnimatedAppDialog(onDismissRequest = { if (!sgBusy) showSuggestDialog = false }) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(24.dp)).padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("💡 提出建议", fontFamily = Display, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
                    Text("关闭", fontFamily = Sans, fontSize = 12.sp, color = Teal, modifier = Modifier.clickable(enabled = !sgBusy) { showSuggestDialog = false }.padding(6.dp))
                }
                Text("你的建议会像问题反馈一样上传到云端 feedback 表（标记为「功能推荐」），我们会通过后台数据汇总整理你的点子。未登录也可提交。", fontFamily = Sans, fontSize = 11.sp, lineHeight = 16.sp, color = InkSoft)
                OutlinedTextField(
                    value = sgTitle, onValueChange = { sgTitle = it.take(80) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    label = { Text("一句话标题（选填）", fontSize = 11.sp) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Ink, unfocusedTextColor = Ink, cursorColor = Teal,
                        focusedBorderColor = Teal, unfocusedBorderColor = Line, focusedContainerColor = Paper, unfocusedContainerColor = Paper
                    )
                )
                OutlinedTextField(
                    value = sgBody, onValueChange = { sgBody = it.take(2000) }, modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp),
                    label = { Text("希望增加或改进什么？写具体点更好采纳", fontSize = 11.sp) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Ink, unfocusedTextColor = Ink, cursorColor = Teal,
                        focusedBorderColor = Teal, unfocusedBorderColor = Line, focusedContainerColor = Paper, unfocusedContainerColor = Paper
                    )
                )
                if (sgMsg.isNotBlank()) {
                    Text(sgMsg, fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (sgOk) Teal else com.zhaoxi.app.ui.theme.CoralStrong)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(12.dp)).background(PaperDeep).clickable(enabled = !sgBusy) { showSuggestDialog = false }, contentAlignment = Alignment.Center) {
                        Text("取消", fontFamily = Sans, fontSize = 12.sp, color = Ink)
                    }
                    Box(
                        Modifier.weight(2f).height(44.dp).clip(RoundedCornerShape(12.dp)).background(if (sgBusy || sgBody.isBlank()) PaperDeep else InkSolid)
                            .clickable(enabled = !sgBusy && sgBody.isNotBlank()) {
                                sgBusy = true; sgMsg = ""
                                sgScope.launch {
                                    val (ok, msg) = com.zhaoxi.app.sync.CloudSyncExtras.submitFeedback(sgCtx, "feature", sgTitle.trim(), sgBody.trim(), "", false)
                                    sgBusy = false; sgOk = ok; sgMsg = msg
                                    if (ok) { sgTitle = ""; sgBody = "" }
                                }
                            }, contentAlignment = Alignment.Center
                    ) {
                        Text(if (sgBusy) "正在上传云端…" else "提交建议到云端", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (sgBusy || sgBody.isBlank()) InkSoft else Lime)
                    }
                }
            }
        }
    }
    if (showDeviceLayout) DeviceLayoutDialog(onSaved = { msg -> showDeviceLayout = false; layoutModeTick++; onBanner(msg) }, onClose = { showDeviceLayout = false })
    if (showToolsHub) ToolsHubDialog(initialTab = 0, onClose = { showToolsHub = false }, onBanner = onBanner)
    if (showHomeLayoutSettings) HomeLayoutSettingsDialog(onClose = { showHomeLayoutSettings = false })
    if (toolBillOpen) {
        com.zhaoxi.app.ui.components.AnimatedAppDialog(onDismissRequest = { toolBillOpen = false }) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(CardWhite).padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("账单 CSV 导入", fontFamily = Sans, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
                    Text("关闭", fontFamily = Sans, fontSize = 12.sp, color = InkSoft, modifier = Modifier.clickable { toolBillOpen = false }.padding(6.dp))
                }
                Text("从微信 / 支付宝导出的账单 CSV 文件，自动分类并去重入账（不会重复导）。")
                BillImportButton(state = state)
            }
        }
    }
    if (toolAiBridgeOpen) {
        com.zhaoxi.app.ui.screens.AiAssistantBridgeDialog(
            onClose = { toolAiBridgeOpen = false },
            onImportText = { txt -> onOpenCaptureWithText(txt) }
        )
    }
    if (showAvatarPicker) {
        com.zhaoxi.app.ui.components.AnimatedAppDialog(onDismissRequest = { showAvatarPicker = false }) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(CardWhite).padding(20.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
                Text("头像与昵称", fontFamily = Sans, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink)
                Text("头像照片只压缩保存在本机私有目录，用于「我的」页头像展示。", fontFamily = Sans, fontSize = 11.sp, color = InkSoft)
                Box(Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(14.dp)).background(InkSolid).clickable {
                    showAvatarPicker = false; avatarPickLauncher.launch("image/*")
                }, contentAlignment = Alignment.Center) {
                    Text("🖼 从相册上传照片头像", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Lime)
                }
                Text("或选一个表情头像：", fontFamily = Sans, fontSize = 11.sp, color = InkSoft)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("🐰", "🦊", "🐼", "🐱", "🐥", "🦁").forEach { em ->
                        Box(Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(12.dp)).background(PaperDeep).clickable {
                            avatarEmoji = em; avatarPhoto = ""
                            com.zhaoxi.app.sync.CloudAuth.setAvatarEmoji(context, em)
                            if (com.zhaoxi.app.sync.CloudAuth.hasSession(context)) {
                                profileScope.launch { com.zhaoxi.app.sync.CloudSyncExtras.pushProfile(context, state, state.data.name.ifBlank { "同学" }, em, state.data.profile.stage, avatarImgDataUrl = "") }
                            }
                            avatarPrefs.edit().putString("avatar_emoji", em).putString("avatar_photo", "").apply()
                            showAvatarPicker = false
                        }, contentAlignment = Alignment.Center) { Text(em, fontSize = 20.sp) }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(14.dp)).background(PaperDeep).clickable {
                        avatarPhoto = ""; avatarEmoji = ""
                        avatarPrefs.edit().remove("avatar_photo").remove("avatar_emoji").apply()
                        showAvatarPicker = false
                    }, contentAlignment = Alignment.Center) { Text("恢复字母头像", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = InkSoft) }
                    Box(Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(14.dp)).background(TealSoft).clickable {
                        showAvatarPicker = false; showNameDialog = true
                    }, contentAlignment = Alignment.Center) { Text("修改昵称 ✎", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.TealStrong) }
                }
            }
        }
    }

    if (showMemories) {
        MemoryHallScreen(state = state, onClose = { showMemories = false })
    }
    if (showReview) {
        WeeklyReviewScreen(state = state, onClose = { showReview = false })
    }
    if (showGuardSettings) {
        GuardSettingsDialog(context = context, onDismiss = { showGuardSettings = false }, onChanged = { guardTick++ })
    }

    if (showNameDialog) {
        var draft by remember { mutableStateOf(data.name) }
        AlertDialog(
            onDismissRequest = { showNameDialog = false },
            containerColor = CardWhite,
            shape = RoundedCornerShape(28.dp),
            title = { Text("修改昵称", fontFamily = Sans, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Ink) },
            text = {
                Column {
                    Text("会显示在首页问候与个人卡片中，最多 8 个字。", fontFamily = Sans, fontSize = 12.5.sp, color = InkSoft)
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it.take(8) },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Ink, unfocusedBorderColor = Line,
                            focusedContainerColor = Paper, unfocusedContainerColor = Paper,
                            cursorColor = Coral, focusedTextColor = Ink, unfocusedTextColor = Ink
                        )
                    )
                }
            },
            confirmButton = {
                Box(
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(InkSolid).clickable {
                        if (draft.isNotBlank()) {
                            state.setName(draft)
                            val emNow = avatarPrefs.getString("avatar_emoji", "") ?: ""
                            if (com.zhaoxi.app.sync.CloudAuth.hasSession(context)) {
                                profileScope.launch { com.zhaoxi.app.sync.CloudSyncExtras.pushProfile(context, state, draft, emNow, state.data.profile.stage, avatarImgDataUrl = "") }
                            }
                            showNameDialog = false
                            onBanner("昵称已更新为「${draft.trim()}」")
                        }
                    }.padding(horizontal = 18.dp, vertical = 10.dp)
                ) { Text("保存", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White) }
            },
            dismissButton = {
                Box(modifier = Modifier.clip(RoundedCornerShape(50)).clickable { showNameDialog = false }.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Text("取消", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = InkSoft)
                }
            }
        )
    }

    if (showClearDialog) {
        var confirmStep by remember { mutableStateOf(1) }
        var typed by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showClearDialog = false; confirmStep = 1; typed = "" },
            containerColor = CardWhite,
            shape = RoundedCornerShape(28.dp),
            title = {
                Text(
                    if (confirmStep == 1) "清空全部数据？" else "最后确认一次",
                    fontFamily = Sans, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Ink
                )
            },
            text = {
                if (confirmStep == 1) {
                    Column {
                        Text(
                            "会清除所有事项、签到记录、习惯打卡、昵称、提醒设置、课表与 AI 配置，并恢复 3 个空白初始习惯。",
                            fontFamily = Sans, fontSize = 13.sp, lineHeight = 20.sp, color = InkSoft
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(CoralSoft).padding(11.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Warning, null, tint = Coral, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "此操作不可撤销。建议先「一键导出数据」留一份备份。",
                                fontFamily = Sans, fontSize = 11.5.sp, lineHeight = 17.sp, color = com.zhaoxi.app.ui.theme.CoralStrong
                            )
                        }
                    }
                } else {
                    Column {
                        Text(
                            "请在下面输入「清空」两个字以确认。",
                            fontFamily = Sans, fontSize = 13.sp, lineHeight = 20.sp, color = InkSoft
                        )
                        Spacer(Modifier.height(12.dp))
                        OutlinedTextField(
                            value = typed,
                            onValueChange = { typed = it.take(4) },
                            singleLine = true,
                            placeholder = { Text("清空", fontFamily = Sans, fontSize = 13.sp, color = InkFaint) },
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Coral, unfocusedBorderColor = Line,
                                focusedContainerColor = Paper, unfocusedContainerColor = Paper,
                                cursorColor = Coral, focusedTextColor = Ink, unfocusedTextColor = Ink
                            )
                        )
                    }
                }
            },
            confirmButton = {
                if (confirmStep == 1) {
                    Box(
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(com.zhaoxi.app.ui.theme.CoralBtn).clickable {
                            confirmStep = 2
                        }.padding(horizontal = 18.dp, vertical = 10.dp)
                    ) { Text("继续", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White) }
                } else {
                    val enabled = typed.trim() == "清空"
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (enabled) Coral else PaperDeep)
                            .clickable(enabled = enabled) {
                                state.clearAllData()
                                showClearDialog = false
                                confirmStep = 1
                                typed = ""
                                lastExport = null
                                onBanner("已清空全部数据")
                            }
                            .padding(horizontal = 18.dp, vertical = 10.dp)
                    ) {
                        Text(
                            "确认清空",
                            fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                            color = if (enabled) Color.White else InkFaint
                        )
                    }
                }
            },
            dismissButton = {
                Box(modifier = Modifier.clip(RoundedCornerShape(50)).clickable {
                    if (confirmStep == 2) { confirmStep = 1; typed = "" } else showClearDialog = false
                }.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Text(if (confirmStep == 2) "返回" else "取消", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = InkSoft)
                }
            }
        )
    }

    // 导入确认：先展示将写入多少条，再落盘
    pendingImport?.let { incoming ->
        AlertDialog(
            onDismissRequest = { pendingImport = null },
            containerColor = CardWhite,
            shape = RoundedCornerShape(28.dp),
            title = { Text("导入这份备份？", fontFamily = Sans, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Ink) },
            text = {
                Column {
                    Text(
                        "备份包含：",
                        fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = Ink
                    )
                    Spacer(Modifier.height(8.dp))
                    listOf(
                        "事项 ${incoming.tasks.size} 条",
                        "习惯 ${incoming.habits.size} 个",
                        "课程 ${incoming.courses.size} 门",
                        "考试 ${incoming.exams.size} 场"
                    ).forEach {
                        Text("· $it", fontFamily = Sans, fontSize = 12.5.sp, lineHeight = 20.sp, color = InkSoft)
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "按 id 合并：同一条会被备份覆盖，新的会追加；现有数据不会被删除。",
                        fontFamily = Sans, fontSize = 11.5.sp, lineHeight = 17.sp, color = InkFaint
                    )
                }
            },
            confirmButton = {
                Box(
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(InkSolid).clickable {
                        val (added, updated) = state.importData(incoming)
                        pendingImport = null
                        onBanner("导入完成 · 新增 $added 条，更新 $updated 条")
                    }.padding(horizontal = 18.dp, vertical = 10.dp)
                ) { Text("确认导入", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White) }
            },
            dismissButton = {
                Box(modifier = Modifier.clip(RoundedCornerShape(50)).clickable { pendingImport = null }.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Text("取消", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = InkSoft)
                }
            }
        )
    }

    if (showAboutDialog) {
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            containerColor = CardWhite,
            shape = RoundedCornerShape(28.dp),
            title = { Text("朝夕 · ZHAOXI", fontFamily = Display, fontSize = 21.sp, fontWeight = FontWeight.Bold, color = Ink) },
            text = {
                Column {
                    Text("版本 $appVersion · 2026-12", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = InkSoft)
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "朝夕是一款本地优先的日目标、签到与习惯工具：四道确定性逻辑门从一句话里拆出时间、对象、类型与提醒；自适应月历与智能排期安放待办；4×4 习惯日历组件把每天的坚持放上桌面；12 枚坚持徽章从 1 天延伸到 10 年。",
                        fontFamily = Sans, fontSize = 13.sp, lineHeight = 21.sp, color = InkSoft
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "兼容 Android 8.0+、小米 HyperOS / MIUI 与 HarmonyOS 2–4（兼容 Android 应用）。HarmonyOS NEXT 不再兼容 APK，需单独的鸿蒙原生版本。长按桌面图标可使用「智能拆解 / 立即签到 / 习惯日历 / 今日节奏」快捷方式。",
                        fontFamily = Sans, fontSize = 12.sp, lineHeight = 19.sp, color = InkSoft
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "事项、签到与习惯只保存在本机。只有你主动点击 AI 功能时，才会把当前事项的标题、时间、对象与备注发送给你配置的 API；导出备份不包含 API Key。",
                        fontFamily = Sans, fontSize = 12.sp, lineHeight = 19.sp, color = InkFaint
                    )
                }
            },
            confirmButton = {
                Box(modifier = Modifier.clip(RoundedCornerShape(50)).background(InkSolid).clickable { showAboutDialog = false }.padding(horizontal = 18.dp, vertical = 10.dp)) {
                    Text("知道了", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                }
            }
        )
    }
}

@Composable
private fun ProfileStat(label: String, value: String, unit: String, modifier: Modifier = Modifier, valueColor: Color) {
    Column(modifier = modifier) {
        Text(label, fontFamily = Sans, fontSize = 9.5.sp, color = Color.White.copy(alpha = 0.54f), maxLines = 1)
        Spacer(Modifier.height(3.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, fontFamily = Display, fontSize = 26.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold, color = valueColor)
            Text(" $unit", fontFamily = Sans, fontSize = 9.5.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.58f), modifier = Modifier.padding(bottom = 3.dp))
        }
    }
}

@Composable
private fun SettingRow(
    icon: ImageVector,
    iconTint: Color,
    iconBg: Color,
    title: String,
    subtitle: String,
    onClick: (() -> Unit)? = null,
    trailing: @Composable () -> Unit = {}
) {
    Row(
        modifier = Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(38.dp).clip(RoundedCornerShape(13.dp)).background(iconBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(19.dp))
        }
        Spacer(Modifier.width(11.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontFamily = Sans, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Ink)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, fontFamily = Sans, fontSize = 10.8.sp, lineHeight = 15.sp, color = InkSoft)
        }
        Spacer(Modifier.width(8.dp))
        trailing()
    }
}


/** v2.7：日记本 —— 书页外观（左页日期/心情/统计，右页正文），可预览成纸上日记并分享。 */
@Composable
private fun DiaryDialog(state: ZhaoxiState, onClose: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val today = remember { LocalDate.now().toString() }
    var date by remember { mutableStateOf(today) }
    val existing = state.data.diary.firstOrNull { it.date == date }
    var text by remember(date) { mutableStateOf(existing?.text ?: "") }
    var mood by remember(date) { mutableStateOf(existing?.mood ?: "") }
    var preview by remember { mutableStateOf(false) }
    val moods = listOf("😊" to "开心", "🙂" to "平静", "😐" to "一般", "😔" to "低落", "😤" to "焦虑", "😴" to "疲惫", "🤩" to "兴奋")
    val dayTasks = state.data.tasks.filter { it.date == date }
    val doneN = dayTasks.count { it.done }
    val mins = state.data.focus.dayMinutes[date] ?: 0
    val checked = date in state.data.checkins
    val stats = "完成 $doneN/${dayTasks.size} 项 · 专注 $mins 分钟 · ${if (checked) "已签到" else "未签到"}"
    val paper = Color(0xFFFBF6E6)
    val paperLine = Color(0xFFD9CDB2)
    val sepia = Color(0xFF5C5748)
    AlertDialog(
        onDismissRequest = onClose,
        containerColor = Color(0xFFF2EADA), shape = RoundedCornerShape(28.dp),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(AppLang.t("朝夕日记本", "Zhaoxi Diary"), fontFamily = Sans, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color(0xFF2B2A24))
                    Text(AppLang.t("每天一页 · 像翻书一样记下今天", "One page a day — like turning a book"), fontFamily = Sans, fontSize = 10.sp, color = Color(0xFF5C5748))
                }
                Box(Modifier.clip(RoundedCornerShape(50)).background(if (preview) InkSolid else paper).clickable { preview = !preview }.padding(horizontal = 10.dp, vertical = 6.dp)) {
                    Text(if (preview) AppLang.t("回到书写", "Write") else AppLang.t("纸上预览", "Preview"), fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = if (preview) Lime else Color(0xFF2B2A24))
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (preview) {
                    // 纸上日记：米黄纸张 + 横线 + 书签带 + 印章
                    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(paper).border(1.dp, paperLine, RoundedCornerShape(10.dp)).padding(18.dp)) {
                        Box(Modifier.align(Alignment.TopEnd).offset(x = 20.dp, y = (-18).dp).width(9.dp).height(30.dp).background(Coral, RoundedCornerShape(bottomStart = 4.dp, bottomEnd = 4.dp)))
                        Column {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                                Text(date.replace("-", " / "), fontFamily = Display, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color(0xFF2B2A24))
                                Spacer(Modifier.weight(1f))
                                val m = moods.firstOrNull { it.first == mood }
                                Text((m?.first ?: "") + " " + (m?.second ?: AppLang.t("未选心情", "No mood")), fontFamily = Sans, fontSize = 11.sp, color = Color(0xFF7A6A52))
                            }
                            Spacer(Modifier.height(6.dp))
                            Box(Modifier.fillMaxWidth().height(1.dp).background(paperLine))
                            Spacer(Modifier.height(10.dp))
                            Text(text.ifBlank { AppLang.t("（这一天没有写正文）", "(No text this day)") }, fontFamily = Sans, fontSize = 14.sp, lineHeight = 27.sp, color = Color(0xFF2B2A24))
                            Spacer(Modifier.height(14.dp))
                            Box(Modifier.fillMaxWidth().height(1.dp).background(paperLine))
                            Spacer(Modifier.height(8.dp))
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(stats, fontFamily = Sans, fontSize = 9.5.sp, color = Color(0xFF8A7F63), modifier = Modifier.weight(1f))
                                Box(Modifier.size(40.dp).border(2.dp, Coral.copy(alpha = 0.55f), CircleShape), contentAlignment = Alignment.Center) {
                                    Text(AppLang.t("朝夕", "ZX"), fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Coral.copy(alpha = 0.75f))
                                }
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Box(Modifier.weight(1f).height(42.dp).clip(RoundedCornerShape(14.dp)).background(InkSolid).clickable {
                            val body = "朝夕日记 · $date${if (mood.isNotEmpty()) " · " + (moods.firstOrNull { it.first == mood }?.second ?: "") else ""}\n$stats\n\n${text.ifBlank { "（这一天没有写正文）" }}"
                            runCatching {
                                val share = android.content.Intent(android.content.Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(android.content.Intent.EXTRA_TEXT, body) }
                                ctx.startActivity(android.content.Intent.createChooser(share, "分享日记"))
                            }
                        }, contentAlignment = Alignment.Center) { Text(AppLang.t("分享这篇日记", "Share this entry"), fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Lime) }
                    }
                } else {
                    // 书页：左窄右宽；顶部带一条书签带
                    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(paper).border(1.dp, paperLine, RoundedCornerShape(18.dp))) {
                        Box(Modifier.align(Alignment.TopEnd).offset(x = (-26).dp, y = (-4).dp).width(10.dp).height(34.dp).background(Coral, RoundedCornerShape(bottomStart = 5.dp, bottomEnd = 5.dp)))
                        Column(Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(28.dp).clip(CircleShape).background(if (date > today) Color(0xFFEFE6D0) else Color(0xFF14231D)).clickable(enabled = date > "1000-01-01") {
                                    if (date > "1970-01-02") runCatching { date = LocalDate.parse(date).minusDays(1).toString() }
                                }, contentAlignment = Alignment.Center) { Text("‹", fontFamily = Sans, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (date > today) Color(0xFF8A7F63) else Lime) }
                                Text(
                                    date + (if (date == today) " · 今天" else ""),
                                    fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFF2B2A24),
                                    modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                )
                                Box(Modifier.size(28.dp).clip(CircleShape).background(if (date < today) Color(0xFF14231D) else Color(0xFFEFE6D0)).clickable(enabled = date < today) {
                                    if (date < today) runCatching { date = LocalDate.parse(date).plusDays(1).toString() }
                                }, contentAlignment = Alignment.Center) { Text("›", fontFamily = Sans, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (date < today) Lime else Color(0xFF8A7F63)) }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text("📊 $stats", fontFamily = Sans, fontSize = 10.5.sp, color = sepia, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color(0xFFEFE6D0)).padding(horizontal = 9.dp, vertical = 6.dp))
                            Spacer(Modifier.height(8.dp))
                            moods.chunked(4).forEach { row ->
                                Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.padding(bottom = 5.dp)) {
                                    row.forEach { (emo, label) ->
                                        val on = mood == emo
                                        Box(Modifier.clip(RoundedCornerShape(50)).background(if (on) Color(0xFFE9D27A) else Color(0x33EFE6D0)).clickable { mood = if (on) "" else emo }.padding(horizontal = 9.dp, vertical = 5.dp)) {
                                            Text("$emo ${AppLang.t(label, label)}", fontFamily = Sans, fontSize = 10.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, color = Color(0xFF5C5748))
                                        }
                                    }
                                }
                            }
                            androidx.compose.material3.OutlinedTextField(
                                value = text, onValueChange = { if (it.length <= 600) text = it },
                                placeholder = { Text(AppLang.t("今天发生了什么？记一句也算。", "What happened today? One line is enough."), fontFamily = Sans, fontSize = 12.sp, color = Color(0xFFA99F87)) },
                                textStyle = androidx.compose.ui.text.TextStyle(fontFamily = Sans, fontSize = 13.5.sp, color = Color(0xFF2B2A24), lineHeight = 27.sp),
                                shape = RoundedCornerShape(10.dp), minLines = 5, maxLines = 9,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = Color(0xFFD9CDB2), unfocusedBorderColor = Color(0xFFD9CDB2),
                                    focusedContainerColor = paper, unfocusedContainerColor = paper,
                                    cursorColor = Coral, focusedTextColor = Color(0xFF2B2A24), unfocusedTextColor = Color(0xFF2B2A24)
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(6.dp))
                            Text("${text.trim().length} 字 · 已记录 ${state.data.diary.size} 篇", fontFamily = Sans, fontSize = 10.sp, color = Color(0xFF8A7F63))
                            Spacer(Modifier.height(6.dp))
                            val recent = state.data.diary.sortedByDescending { it.date }.take(5)
                            if (recent.isNotEmpty()) {
                                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    recent.forEach { e ->
                                        Box(Modifier.clip(RoundedCornerShape(50)).background(if (e.date == date) Color(0xFFE9D27A) else Color(0x33EFE6D0)).clickable { date = e.date }.padding(horizontal = 8.dp, vertical = 4.dp)) {
                                            Text(e.date.substring(5) + (if (e.mood.isNotEmpty()) " " + e.mood else ""), fontFamily = Sans, fontSize = 9.5.sp, color = Color(0xFF5C5748))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (existing != null) {
                    Box(Modifier.clip(RoundedCornerShape(50)).background(Color(0xFFEFE6D0)).clickable {
                        state.deleteDiary(date); onClose()
                    }.padding(horizontal = 12.dp, vertical = 8.dp)) { Text(AppLang.t("删除", "Delete"), fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFFB23617)) }
                }
                if (!preview) {
                    Box(Modifier.clip(RoundedCornerShape(50)).background(Color(0xFFE9D27A)).clickable {
                        if (text.trim().isNotEmpty() || mood.isNotEmpty()) {
                            state.saveDiary(date, text, mood); com.zhaoxi.app.audio.Sfx.play(ctx, "ok"); preview = true
                        }
                    }.padding(horizontal = 14.dp, vertical = 8.dp)) { Text(AppLang.t("保存并预览", "Save & preview"), fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF3E3520)) }
                }
            }
        },
        dismissButton = {
            Box(Modifier.clip(RoundedCornerShape(50)).clickable { onClose() }.padding(horizontal = 12.dp, vertical = 8.dp)) {
                Text(AppLang.t("关闭", "Close"), fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF5C5748))
            }
        }
    )
}

private data class ToolCellData(
    val key: String,
    val title: String,
    val titleEn: String,
    val hint: String,
    val hintEn: String,
    val icon: ImageVector,
    val tint: Color,
    val tintBg: Color,
    val onClick: () -> Unit
)

@Composable
private fun ToolGridCell(
    title: String,
    hint: String,
    icon: ImageVector,
    tint: Color,
    tintBg: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = modifier.clip(shape).background(Paper.copy(alpha = 0.55f)).border(1.dp, Line.copy(alpha = 0.7f), shape)
            .clickable(onClick = onClick).padding(horizontal = 4.dp, vertical = 11.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.size(38.dp).clip(RoundedCornerShape(13.dp)).background(tintBg), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.height(7.dp))
        Text(title, fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(1.dp))
        Text(hint, fontFamily = Sans, fontSize = 8.5.sp, color = InkFaint, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}


/** v2.11：屏幕使用提醒设置 —— 开关、娱乐阈值、提醒冷却、每日上限。 */
@Composable
private fun GuardSettingsDialog(context: android.content.Context, onDismiss: () -> Unit, onChanged: () -> Unit) {
    val ug = com.zhaoxi.app.notify.UsageGuard
    var enabled by remember { mutableStateOf(ug.isEnabled(context)) }
    var threshold by remember { mutableIntStateOf(ug.thresholdMin(context)) }
    var cooldown by remember { mutableIntStateOf(ug.cooldownMin(context)) }
    var daily by remember { mutableIntStateOf(ug.dailyLimitMin(context)) }
    fun save() {
        ug.setEnabled(context, enabled)
        ug.setThresholdMin(context, threshold)
        ug.setCooldownMin(context, cooldown)
        ug.setDailyLimitMin(context, daily)
        ug.schedule(context)
        onChanged()
        onDismiss()
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardWhite,
        shape = RoundedCornerShape(28.dp),
        title = { Text(AppLang.t("屏幕使用提醒设置", "Screen-time guard settings"), fontFamily = Sans, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(AppLang.t("开启提醒", "Enable guard"), fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink)
                        Text(AppLang.t("只统计游戏 / 视频 / 社交 / 音频类应用", "Counts games / video / social / audio apps only"), fontFamily = Sans, fontSize = 10.sp, color = InkSoft)
                    }
                    Box(
                        Modifier.clip(RoundedCornerShape(50)).background(if (enabled) Lime else PaperDeep)
                            .clickable { enabled = !enabled }.padding(horizontal = 12.dp, vertical = 6.dp)
                    ) { Text(if (enabled) AppLang.t("已开启", "On") else AppLang.t("已关闭", "Off"), fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (enabled) OnLime else InkSoft) }
                }
                GuardChoiceRow(
                    title = AppLang.t("娱乐时长阈值", "Entertainment threshold"),
                    options = listOf(15 to "15 分钟", 30 to "30 分钟", 45 to "45 分钟", 60 to "60 分钟"),
                    selected = threshold,
                    onSelect = { threshold = it }
                )
                GuardChoiceRow(
                    title = AppLang.t("再次提醒冷却", "Reminder cooldown"),
                    options = listOf(30 to "30 分钟", 60 to "1 小时", 120 to "2 小时", 180 to "3 小时"),
                    selected = cooldown,
                    onSelect = { cooldown = it }
                )
                GuardChoiceRow(
                    title = AppLang.t("每日娱乐上限（0 为不限制）", "Daily cap (0 = off)"),
                    options = listOf(0 to "不限", 60 to "1 小时", 120 to "2 小时", 180 to "3 小时", 240 to "4 小时"),
                    selected = daily,
                    onSelect = { daily = it }
                )
                Text(
                    AppLang.t("仅在超过阈值时发一条通知，不封禁应用、不读取具体内容；每 10 分钟检查一次。", "Sends one notification after crossing a threshold; no blocking, no content reading; checked every 10 min."),
                    fontFamily = Sans, fontSize = 10.sp, lineHeight = 15.sp, color = InkFaint
                )
            }
        },
        confirmButton = {
            Box(Modifier.clip(RoundedCornerShape(50)).background(InkSolid).clickable { save() }.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text(AppLang.t("保存设置", "Save"), fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Lime)
            }
        },
        dismissButton = {
            Box(Modifier.clip(RoundedCornerShape(50)).clickable(onClick = onDismiss).padding(horizontal = 12.dp, vertical = 8.dp)) {
                Text(AppLang.t("取消", "Cancel"), fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = InkSoft)
            }
        }
    )
}

@Composable
private fun GuardChoiceRow(title: String, options: List<Pair<Int, String>>, selected: Int, onSelect: (Int) -> Unit) {
    Column {
        Text(title, fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = InkSoft)
        Spacer(Modifier.height(5.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            options.forEach { (v, label) ->
                val on = selected == v
                Box(
                    Modifier.clip(RoundedCornerShape(50)).background(if (on) InkSolid else Paper)
                        .border(1.dp, if (on) InkSolid else Line, RoundedCornerShape(50))
                        .clickable { onSelect(v) }.padding(horizontal = 10.dp, vertical = 6.dp)
                ) { Text(label, fontFamily = Sans, fontSize = 10.5.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, color = if (on) Lime else Ink) }
            }
        }
    }
}
