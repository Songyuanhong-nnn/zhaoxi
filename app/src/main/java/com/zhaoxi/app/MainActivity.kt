package com.zhaoxi.app

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import com.zhaoxi.app.ui.components.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.zhaoxi.app.ai.AiConfig
import com.zhaoxi.app.ai.AiConfigStore
import com.zhaoxi.app.ai.AiMode
import com.zhaoxi.app.data.TaskItem
import com.zhaoxi.app.data.iso
import com.zhaoxi.app.notify.NotificationHelper
import com.zhaoxi.app.state.ZhaoxiState
import com.zhaoxi.app.ui.components.ConfettiBurst
import com.zhaoxi.app.ui.components.IntroTour
import com.zhaoxi.app.ui.components.TourAnchors
import com.zhaoxi.app.ui.components.tourAnchor
import com.zhaoxi.app.ui.components.MascotBuddy
import com.zhaoxi.app.ui.components.PermissionState
import com.zhaoxi.app.ui.components.TaskDetailSheet
import com.zhaoxi.app.ui.components.markNotificationsAsked
import com.zhaoxi.app.ui.components.notificationsAskedBefore
import com.zhaoxi.app.ui.components.openAppNotificationSettings
import com.zhaoxi.app.ui.components.openBatterySettings
import com.zhaoxi.app.ui.components.openExactAlarmSettings
import com.zhaoxi.app.ui.components.readPermissionState
import com.zhaoxi.app.ui.components.setOnboardingDone
import com.zhaoxi.app.ui.AppLang
import com.zhaoxi.app.ui.screens.AiAssistantSheet
import com.zhaoxi.app.ui.screens.BrandSplash
import com.zhaoxi.app.ui.screens.AiConfigSheet
import com.zhaoxi.app.ui.screens.CalendarScreen
import com.zhaoxi.app.ui.screens.CaptureScreen
import com.zhaoxi.app.ui.screens.CourseScreen
import com.zhaoxi.app.ui.screens.RemoteScreen
import com.zhaoxi.app.ui.screens.EmbedWebScreen
import com.zhaoxi.app.ui.screens.HabitScreen
import com.zhaoxi.app.ui.screens.NewsReaderScreen
import com.zhaoxi.app.ui.screens.OnboardingScreen
import com.zhaoxi.app.ui.screens.SetupGuideScreen
import com.zhaoxi.app.guide.GuideChecks
import com.zhaoxi.app.guide.GuideLauncher
import com.zhaoxi.app.guide.GuideStepId
import com.zhaoxi.app.remote.RemoteFileStore
import com.zhaoxi.app.remote.RemoteFileTransfer
import com.zhaoxi.app.remote.SendSource
import com.zhaoxi.app.ui.screens.ProfileEditScreen
import com.zhaoxi.app.ui.screens.ProfileScreen
import com.zhaoxi.app.focus.FocusEngine
import com.zhaoxi.app.focus.FocusOverlay
import com.zhaoxi.app.ui.screens.RhythmScreen
import com.zhaoxi.app.ui.screens.TodayScreen
import com.zhaoxi.app.ui.screens.UpdateSheet
import com.zhaoxi.app.ui.screens.WidgetPreviewScreen
import com.zhaoxi.app.ui.screens.WordStudyScreen
import com.zhaoxi.app.ui.theme.Amber
import com.zhaoxi.app.ui.theme.CardWhite
import com.zhaoxi.app.ui.theme.OnLime
import com.zhaoxi.app.ui.theme.Coral
import com.zhaoxi.app.ui.theme.CoralSoft
import com.zhaoxi.app.ui.theme.Ink
import com.zhaoxi.app.ui.theme.InkFaint
import com.zhaoxi.app.ui.theme.InkSoft
import com.zhaoxi.app.ui.theme.Lime
import com.zhaoxi.app.ui.theme.Line
import com.zhaoxi.app.ui.theme.Paper
import com.zhaoxi.app.ui.theme.Sans
import com.zhaoxi.app.ui.theme.Teal
import com.zhaoxi.app.ui.theme.TealSoft
import com.zhaoxi.app.ui.theme.Violet
import com.zhaoxi.app.ui.theme.VioletSoft
import com.zhaoxi.app.ui.theme.ZhaoxiTheme
import com.zhaoxi.app.update.UpdateCheckResult
import com.zhaoxi.app.update.UpdateChecker
import com.zhaoxi.app.update.UpdateRelease
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import com.zhaoxi.app.ui.theme.InkSolid
import com.zhaoxi.app.ui.components.sectionTransition

class MainActivity : ComponentActivity() {
 
    internal val pendingOpen = mutableStateOf<String?>(null)
    internal val pendingText = mutableStateOf<String?>(null)
    internal val pendingExpenseDraft = mutableStateOf<com.zhaoxi.app.clue.ExpenseClueParser.ExpenseDraft?>(null)

    /** 消费掉一次性弹窗 Intent 的 action 与 extras：防止旋转/重建时 onCreate 重放旧 Intent 导致弹窗重弹。 */
    private fun consumeIntentExtras(intent: Intent) {
        intent.action = Intent.ACTION_MAIN
        val keys = intent.extras?.keySet()?.toList().orEmpty()
        for (k in keys) intent.removeExtra(k)
    }

    /** v2.5：支持系统分享（ACTION_SEND）与深链 zhaoxi://capture?text=… 把文本送进拆解页。 */
    private fun applyIntent(intent: Intent?) {
        if (intent == null) return
        var open = intent.getStringExtra("open")
        var text = intent.getStringExtra("text")
        if (intent.action == Intent.ACTION_SEND || intent.action == Intent.ACTION_SEND_MULTIPLE) {
            // v2.8.0：微信 / QQ / WPS / 网盘等 App 分享的照片、视频、文档 → 缓存后进入双端互传页
            val uris = ArrayList<Uri>()
            val one = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else @Suppress("DEPRECATION") {
                intent.getParcelableExtra(Intent.EXTRA_STREAM) as? Uri
            }
            if (one != null) uris.add(one)
            val many = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else @Suppress("DEPRECATION") {
                intent.getParcelableArrayListExtra<android.os.Parcelable>(Intent.EXTRA_STREAM)?.filterIsInstance<Uri>()
            }
            if (!many.isNullOrEmpty()) uris.addAll(many)
            intent.clipData?.let { cd ->
                for (i in 0 until cd.itemCount) cd.getItemAt(i)?.uri?.let { uris.add(it) }
            }
            val distinct = uris.distinct().filter { it.scheme == "content" || it.scheme == "file" }
            if (distinct.isNotEmpty()) {
                val app = applicationContext
                // 主线程先拿到读描述符（ACTION_SEND 的临时 URI 权限只在这一刻可靠），后台流式复制
                val opened = distinct.mapNotNull { u ->
                    val name = RemoteFileStore.resolve(this, u)?.name ?: "file"
                    val pfd = runCatching { contentResolver.openFileDescriptor(u, "r") }.getOrElse {
                        android.util.Log.w("ZhaoxiShare", "open failed: $u", it)
                        null
                    }
                    pfd?.let { it to name }
                }
                Thread {
                    val cached = opened.mapNotNull { (pfd, name) ->
                        pfd.use { RemoteFileStore.copyFromFd(app, it.fileDescriptor, name)?.let { f -> SendSource.FileSource(f) } }
                    }
                    if (cached.isNotEmpty()) {
                        synchronized(RemoteFileTransfer.pendingShared) {
                            RemoteFileTransfer.pendingShared.addAll(cached)
                        }
                    }
                    android.util.Log.d("ZhaoxiShare", "incoming=${distinct.size} cached=${cached.size}")
                }.apply { isDaemon = true; name = "zhaoxi-share-cache" }.start()
                open = "remote_files"
            } else {
                val shared = intent.getStringExtra(Intent.EXTRA_TEXT)
                if (!shared.isNullOrBlank()) { open = "capture"; text = shared }
            }
        } else if (intent.action == Intent.ACTION_PROCESS_TEXT) {
            // 在 AI 助手回答上长按选中文字 → 系统菜单「用朝夕处理」
            val pt = intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()
            if (!pt.isNullOrBlank()) { open = "capture"; text = pt }
        } else if (intent.action == com.zhaoxi.app.clue.ZhaoxiNotificationListener.ACTION_CLUE_CONFIRM) {
            val ct = intent.getStringExtra(com.zhaoxi.app.clue.ZhaoxiNotificationListener.EXTRA_CLUE_TEXT).orEmpty()
            val cid = intent.getStringExtra(com.zhaoxi.app.clue.ZhaoxiNotificationListener.EXTRA_CLUE_ID).orEmpty()
            val dismissedId = applicationContext.getSharedPreferences("zhaoxi_open_clue_v1", Context.MODE_PRIVATE).getString("dismissed_clue_id", null)
            com.zhaoxi.app.clue.ClueHandoff.latestIntentId = cid
            // 已关闭过的同一线索不再因旧 Intent 重放而重弹
            if (ct.isNotBlank() && !(cid.isNotBlank() && cid == dismissedId)) { open = "clue"; text = ct }
            consumeIntentExtras(intent)
        } else if (intent.action == com.zhaoxi.app.clue.ZhaoxiNotificationListener.ACTION_EXPENSE_OPEN_SAVED) {
            val pid = intent.getStringExtra(com.zhaoxi.app.clue.ZhaoxiNotificationListener.EXTRA_PAY_EVENT_ID).orEmpty()
            if (pid.isNotBlank()) com.zhaoxi.app.clue.PendingPaymentCenter.promote(applicationContext, pid)
            consumeIntentExtras(intent)
        } else if (intent.action == com.zhaoxi.app.clue.ZhaoxiNotificationListener.ACTION_EXPENSE_CONFIRM) {
            val pid = intent.getStringExtra(com.zhaoxi.app.clue.ZhaoxiNotificationListener.EXTRA_PAY_EVENT_ID).orEmpty()
            if (pid.isNotBlank()) {
                com.zhaoxi.app.clue.PendingPaymentCenter.promote(applicationContext, pid)
            } else {
                val amt = intent.getDoubleExtra(com.zhaoxi.app.clue.ZhaoxiNotificationListener.EXTRA_EXP_AMOUNT, -1.0)
                if (amt > 0.0 && amt.isFinite()) {
                    val d = com.zhaoxi.app.clue.ExpenseClueParser.ExpenseDraft(
                        amount = amt,
                        merchant = intent.getStringExtra(com.zhaoxi.app.clue.ZhaoxiNotificationListener.EXTRA_EXP_MERCHANT).orEmpty(),
                        category = intent.getStringExtra(com.zhaoxi.app.clue.ZhaoxiNotificationListener.EXTRA_EXP_CATEGORY).orEmpty(),
                        sourceLabel = intent.getStringExtra(com.zhaoxi.app.clue.ZhaoxiNotificationListener.EXTRA_EXP_SOURCE).orEmpty(),
                        direction = (intent.getStringExtra(com.zhaoxi.app.clue.ZhaoxiNotificationListener.EXTRA_EXP_DIRECTION) ?: "expense").ifBlank { "expense" },
                        isWeekendPayout = intent.getBooleanExtra(com.zhaoxi.app.clue.ZhaoxiNotificationListener.EXTRA_EXP_WEEKEND, false),
                        isMonthlyPattern = intent.getBooleanExtra(com.zhaoxi.app.clue.ZhaoxiNotificationListener.EXTRA_EXP_MONTHLY, false),
                        monthlyDay = intent.getIntExtra(com.zhaoxi.app.clue.ZhaoxiNotificationListener.EXTRA_EXP_MONTHLY_DAY, -1).takeIf { it in 1..31 },
                        bankName = intent.getStringExtra(com.zhaoxi.app.clue.ZhaoxiNotificationListener.EXTRA_EXP_BANK).orEmpty()
                    )
                    val isSim = intent.getBooleanExtra(com.zhaoxi.app.clue.ZhaoxiNotificationListener.EXTRA_EXP_SIM, false)
                    val nKey = intent.getStringExtra(com.zhaoxi.app.clue.ZhaoxiNotificationListener.EXTRA_NOTIFICATION_KEY).orEmpty()
                    com.zhaoxi.app.clue.PendingPaymentCenter.submit(
                        applicationContext, d, notifKey = nKey.ifBlank { if (isSim) "sim_${System.nanoTime()}" else "" },
                        postTimeMs = System.currentTimeMillis(), serial = "", isSimulation = isSim
                    )
                }
            }
            consumeIntentExtras(intent)
        } else if (intent.action == Intent.ACTION_VIEW) {
            val data = intent.data
            if (data != null && (data.scheme == "zhaoxi" || data.host == "capture")) {
                val t = data.getQueryParameter("text") ?: data.getQueryParameter("q") ?: data.lastPathSegment
                open = "capture"
                text = t
            }
        }
        pendingOpen.value = open
        pendingText.value = text
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.zhaoxi.app.crash.CrashGuard.install(applicationContext)
        applyIntent(intent)
        // 邮箱登录 1~2 个月持久保持：安排每 12h 定时保活 + 启动后台静默续期（异常绝不清除本地会话）
        runCatching { com.zhaoxi.app.sync.SessionKeepAlive.schedule(applicationContext) }
        // 本机 MCP 服务：监听 127.0.0.1 回环端口供同机 Agent 直连，空闲零网络流量
        runCatching { com.zhaoxi.app.mcp.ZhaoxiLocalMcpServer.start(applicationContext) }
        Thread {
            runCatching { kotlinx.coroutines.runBlocking { com.zhaoxi.app.sync.CloudAuth.keepAliveNow(applicationContext) } }
        }.apply { isDaemon = true }.start()
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = AndroidColor.TRANSPARENT
        window.navigationBarColor = AndroidColor.TRANSPARENT
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.isAppearanceLightStatusBars = true
        controller.isAppearanceLightNavigationBars = true
        NotificationHelper.ensureChannels(this)
        runCatching { RemoteFileStore.cleanupOldCache(applicationContext) }
        com.zhaoxi.app.notify.UsageGuard.schedule(this)
        com.zhaoxi.app.widget.PetWidgetProvider.refreshAll(this)
        setContent {
            ZhaoxiTheme {
                ZhaoxiRoot(pendingOpen, pendingText)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        applyIntent(intent)
    }
}

@Composable
private fun ZhaoxiRoot(openRequest: androidx.compose.runtime.MutableState<String?>, textRequest: androidx.compose.runtime.MutableState<String?>) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    remember { AppLang.init(appContext); com.zhaoxi.app.ui.theme.AppTheme.load(appContext); com.zhaoxi.app.data.AudienceStore.load(appContext); true }
    val systemDark = androidx.compose.foundation.isSystemInDarkTheme()
    val appDark = com.zhaoxi.app.ui.theme.AppTheme.dark
    androidx.compose.runtime.SideEffect { com.zhaoxi.app.ui.theme.AppTheme.systemDark = systemDark }
    val state = remember { ZhaoxiState(appContext) }
    val mcpBridge = remember(state) { state.mcpBridge() }
    DisposableEffect(state, mcpBridge) {
        com.zhaoxi.app.mcp.ZhaoxiLocalMcpServer.attachUiBridge(mcpBridge)
        onDispose { com.zhaoxi.app.mcp.ZhaoxiLocalMcpServer.detachUiBridge(mcpBridge) }
    }
    // 开启自动同步时：App 在前台每 60 秒静默拉取一次云端 MCP 新日程（退后台不轮询）
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(60_000L)
            if (com.zhaoxi.app.sync.McpSync.auto(appContext) && com.zhaoxi.app.clue.ZhaoxiNotificationListener.appInForeground) {
                state.mcpAutoSyncQuiet()
            }
        }
    }
    var onboardingDone by remember { mutableStateOf(com.zhaoxi.app.ui.components.isOnboardingDone(context)) }
    var showPermissionCheck by remember { mutableStateOf(false) }
    var tab by rememberSaveable { mutableStateOf("today") }
    var showCapture by rememberSaveable { mutableStateOf(false) }
    var captureSeed by remember { mutableStateOf("") }
    var showWidget by rememberSaveable { mutableStateOf(false) }
    var showHabits by rememberSaveable { mutableStateOf(false) }
    // v2.5：小朝高亮式新手引导（只走一次，跳过也算）
    var coachDone by remember {
        mutableStateOf(
            context.getSharedPreferences("zhaoxi_mascot", Context.MODE_PRIVATE)
                .getBoolean("coach_v251_done", false)
        )
    }
    // v2.7.1：首次使用 · 功能导览（用普通学生能看懂的话讲清楚功能介绍与 AI 助手 / MCP），只弹一次
    var introDone by remember {
        mutableStateOf(
            context.getSharedPreferences("zhaoxi_mascot", Context.MODE_PRIVATE)
                .getBoolean("intro_v271_done", false)
        )
    }
    var openMcpRequest by remember { mutableStateOf(false) }
    var showNews by rememberSaveable { mutableStateOf(false) }
    fun setIntroDone(done: Boolean) {
        context.getSharedPreferences("zhaoxi_mascot", Context.MODE_PRIVATE).edit()
            .putBoolean("intro_v271_done", done)
            .putBoolean("coach_v251_done", true).apply()
        introDone = done
        if (done) coachDone = true else TourAnchors.clear()
    }
    var detailTaskId by rememberSaveable { mutableStateOf<String?>(null) }
    var calendarFocus by remember { mutableStateOf<String?>(null) }
    var smartPlanPreview by remember { mutableStateOf<com.zhaoxi.app.parser.AdaptivePlanner.PlanResult?>(null) }
    val openCluePrefs = remember { context.getSharedPreferences("zhaoxi_open_clue_v1", Context.MODE_PRIVATE) }
    var clueConfirmText by remember {
        mutableStateOf(openCluePrefs.getString("open_text", null)?.takeIf { it.isNotBlank() })
    }
    var clueConfirmSource by remember { mutableStateOf(openCluePrefs.getString("open_source", "") ?: "") }
    var clueHandoffId by remember { mutableStateOf(openCluePrefs.getString("open_handoff", "") ?: "") }
    // 未消去的线索弹窗持久化；关闭/消费时写 dismissed_clue_id 防重弹
    LaunchedEffect(clueConfirmText, clueConfirmSource, clueHandoffId) {
        val t = clueConfirmText
        if (!t.isNullOrBlank()) {
            openCluePrefs.edit().putString("open_text", t).putString("open_source", clueConfirmSource).putString("open_handoff", clueHandoffId).commit()
        } else {
            openCluePrefs.edit().remove("open_text").remove("open_source").remove("open_handoff").commit()
        }
    }
    var showImapFromClue by remember { mutableStateOf(false) }
    var showClueScanMain by remember { mutableStateOf(false) }

    // 前台实时接收邮件/通知行程线索广播：立即弹窗确认（后台则由系统通知点击进入确认）
    val lifecycleOwnerForClue = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwnerForClue) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, event ->
            when (event) {
                androidx.lifecycle.Lifecycle.Event.ON_RESUME -> {
                    com.zhaoxi.app.clue.ZhaoxiNotificationListener.appInForeground = true
                    com.zhaoxi.app.clue.PendingPaymentCenter.refreshFromDisk()
                }
                androidx.lifecycle.Lifecycle.Event.ON_PAUSE, androidx.lifecycle.Lifecycle.Event.ON_STOP -> com.zhaoxi.app.clue.ZhaoxiNotificationListener.appInForeground = false
                else -> {}
            }
        }
        lifecycleOwnerForClue.lifecycle.addObserver(obs)
        onDispose { lifecycleOwnerForClue.lifecycle.removeObserver(obs) }
    }
    DisposableEffect(context) {
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                val txt = intent?.getStringExtra(com.zhaoxi.app.clue.ZhaoxiNotificationListener.EXTRA_CLUE_TEXT).orEmpty()
                // 已有确认弹窗展示时绝不覆盖/叠弹（原通知未消失前只处理一次）
                if (txt.isNotBlank() && clueConfirmText == null) {
                    clueConfirmSource = intent?.getStringExtra(com.zhaoxi.app.clue.ZhaoxiNotificationListener.EXTRA_CLUE_SOURCE_LABEL).orEmpty()
                    clueHandoffId = intent?.getStringExtra(com.zhaoxi.app.clue.ZhaoxiNotificationListener.EXTRA_CLUE_ID).orEmpty()
                    clueConfirmText = txt
                }
            }
        }
        androidx.core.content.ContextCompat.registerReceiver(
            context, receiver,
            android.content.IntentFilter(com.zhaoxi.app.clue.ZhaoxiNotificationListener.ACTION_CLUE_LIVE),
            androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED
        )
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }

    // 消费线索前台广播：App 在前台时立即弹出朝夕自家「消费线索确认」弹窗（与真实后台点开通知的弹窗完全相同）
    androidx.compose.runtime.DisposableEffect(Unit) {
        val expReceiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                val i = intent ?: return
                val amt = i.getDoubleExtra(com.zhaoxi.app.clue.ZhaoxiNotificationListener.EXTRA_EXP_AMOUNT, -1.0)
                if (amt <= 0.0 || !amt.isFinite()) return
                val isSim = i.getBooleanExtra(com.zhaoxi.app.clue.ZhaoxiNotificationListener.EXTRA_EXP_SIM, true)
                val draft = com.zhaoxi.app.clue.ExpenseClueParser.ExpenseDraft(
                    amount = amt,
                    merchant = i.getStringExtra(com.zhaoxi.app.clue.ZhaoxiNotificationListener.EXTRA_EXP_MERCHANT).orEmpty(),
                    category = i.getStringExtra(com.zhaoxi.app.clue.ZhaoxiNotificationListener.EXTRA_EXP_CATEGORY).orEmpty(),
                    sourceLabel = i.getStringExtra(com.zhaoxi.app.clue.ZhaoxiNotificationListener.EXTRA_EXP_SOURCE).orEmpty(),
                    direction = (i.getStringExtra(com.zhaoxi.app.clue.ZhaoxiNotificationListener.EXTRA_EXP_DIRECTION) ?: "expense").ifBlank { "expense" },
                    isWeekendPayout = i.getBooleanExtra(com.zhaoxi.app.clue.ZhaoxiNotificationListener.EXTRA_EXP_WEEKEND, false),
                    isMonthlyPattern = i.getBooleanExtra(com.zhaoxi.app.clue.ZhaoxiNotificationListener.EXTRA_EXP_MONTHLY, false),
                    monthlyDay = i.getIntExtra(com.zhaoxi.app.clue.ZhaoxiNotificationListener.EXTRA_EXP_MONTHLY_DAY, -1).takeIf { it in 1..31 },
                    bankName = i.getStringExtra(com.zhaoxi.app.clue.ZhaoxiNotificationListener.EXTRA_EXP_BANK).orEmpty()
                )
                // 统一走持久化弹窗中心：判重、入队或显示、原子持久化（弹窗未消去不叠弹，模拟两笔同额依次展示）
                com.zhaoxi.app.clue.PendingPaymentCenter.submit(
                    context, draft,
                    notifKey = i.getStringExtra(com.zhaoxi.app.clue.ZhaoxiNotificationListener.EXTRA_NOTIFICATION_KEY).orEmpty().ifBlank { "sim_${System.nanoTime()}" },
                    postTimeMs = System.currentTimeMillis(), serial = "", isSimulation = isSim
                )
            }
        }
        androidx.core.content.ContextCompat.registerReceiver(
            context, expReceiver,
            android.content.IntentFilter(com.zhaoxi.app.clue.ZhaoxiNotificationListener.ACTION_EXPENSE_LIVE),
            androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED
        )
        onDispose { runCatching { context.unregisterReceiver(expReceiver) } }
    }

    var todayFocusDate by remember { mutableStateOf<String?>(null) }
    var banner by remember { mutableStateOf<String?>(null) }
    var celebrate by remember { mutableIntStateOf(0) }
    // 全局任务完成反馈：任意入口勾选完成任务时放彩带 + 轻提示音（可在设置中开关彩带）
    LaunchedEffect(com.zhaoxi.app.state.TaskCelebration.pulse.intValue) {
        val pulse = com.zhaoxi.app.state.TaskCelebration.pulse.intValue
        if (pulse > 0 && com.zhaoxi.app.state.TaskCelebration.enabled(context)) {
            celebrate++
            com.zhaoxi.app.audio.Sfx.play(context, "coin")
        }
    }
    var permissionState by remember { mutableStateOf(readPermissionState(context)) }
    var aiConfig by remember { mutableStateOf(AiConfigStore.load(context)) }
    var showAiConfig by remember { mutableStateOf(false) }
    var aiRequest by remember { mutableStateOf<Pair<TaskItem, AiMode>?>(null) }
    var showSplash by remember { mutableStateOf(true) }
    // v2.9.0：初次进入先登录朝夕账号（可先离线使用）；云端只存昵称 / 工分 / 使用时长
    var cloudLoggedIn by remember { mutableStateOf(com.zhaoxi.app.sync.CloudAuth.hasSession(context)) }
    var cloudSkipped by remember { mutableStateOf(com.zhaoxi.app.sync.CloudAuth.skipped(context)) }
    // v2.14.9：首次进入必须先读完并同意隐私政策，之后才能邮箱注册/登录
    var privacyAccepted by remember { mutableStateOf(com.zhaoxi.app.ui.screens.PrivacyConsent.isAccepted(context)) }
    var calendarNotebookTick by remember { mutableIntStateOf(0) }
    var showAccountManagerDialog by rememberSaveable { mutableStateOf(false) }
    var showFeedbackDialog by rememberSaveable { mutableStateOf(false) }
    var showCloud by remember { mutableStateOf(false) }
    var cloudTick by remember { mutableIntStateOf(0) }
    var updateRelease by remember { mutableStateOf<UpdateRelease?>(null) }
    var updateChecking by remember { mutableStateOf(false) }
    var foregroundTick by remember { mutableIntStateOf(0) }
    var showCourses by rememberSaveable { mutableStateOf(false) }
    var coursesInitialTab by rememberSaveable { mutableStateOf(0) }
    var showRemote by rememberSaveable { mutableStateOf(false) }
    var remoteInitialTab by remember { mutableIntStateOf(0) }
    var showProfileEdit by rememberSaveable { mutableStateOf(false) }
    var dueTasks by remember { mutableStateOf<List<TaskItem>>(emptyList()) }
    var showWordStudy by rememberSaveable { mutableStateOf(false) }
    var embedProject by remember { mutableStateOf<com.zhaoxi.app.data.ProjectItem?>(null) }
    val scope = rememberCoroutineScope()
    val currentVersion = remember { UpdateChecker.currentVersion(context) }
    val updatePrefs = remember { appContext.getSharedPreferences("zhaoxi_update_prefs", Context.MODE_PRIVATE) }
    val view = LocalView.current
    val gateOpen = onboardingDone && state.data.profile.filled
    val gateAlpha by animateFloatAsState(if (gateOpen) 1f else 0f, tween(560), label = "gateAlpha")
    val releasesUrl = UpdateChecker.RELEASES_PAGE_URL
    val repoUrl = com.zhaoxi.app.util.LinkResolver.open(com.zhaoxi.app.util.VaultTokens.A2)
    val sponsorUrl = com.zhaoxi.app.util.LinkResolver.open(com.zhaoxi.app.util.VaultTokens.A4)

    SideEffect {
        (view.context as? Activity)?.window?.let { w ->
            val c = WindowCompat.getInsetsController(w, view)
            c.isAppearanceLightStatusBars = !showSplash && !appDark
            c.isAppearanceLightNavigationBars = !showSplash && !appDark
        }
    }

    LaunchedEffect(Unit) {
        delay(1900)
        showSplash = false
    }

    // v2.20.1：前台每 10 秒核对一次到点进程（后台/关机重启由 AlarmManager 的 ACTION_PROCESS_END 兜底）
    LaunchedEffect(state) {
        while (true) {
            state.finishExpiredProcesses()
            delay(10_000)
        }
    }

    fun checkForUpdates(manual: Boolean) {
        if (updateChecking) {
            if (manual) banner = AppLang.t("正在检查更新…", "Checking for updates…")
            return
        }
        updateChecking = true
        scope.launch {
            val result = UpdateChecker.checkAsync(currentVersion, context)
            updateChecking = false
            if (result !is UpdateCheckResult.Failure) {
                updatePrefs.edit().putLong("last_checked_ms", System.currentTimeMillis()).apply()
            }
            when (result) {
                is UpdateCheckResult.Available -> updateRelease = result.release
                is UpdateCheckResult.UpToDate -> if (manual) banner = AppLang.t("已是最新版本 v$currentVersion", "You are on the latest version v$currentVersion")
                is UpdateCheckResult.Failure -> if (manual) banner = AppLang.t("检查更新失败：${if (AppLang.code == "en") result.messageEn else result.message}", "Update check failed: ${result.messageEn}")
            }
        }
    }

    // 启动后自动检查 GitHub Releases；每次回到前台若距上次检查满 6 小时则再次静默检查。
    // 发现新版本才弹层；网络失败不打断当前操作，可随时在「我的 → 检查更新」手动重试。
    LaunchedEffect(showSplash, foregroundTick) {
        if (showSplash || updateRelease != null) return@LaunchedEffect
        val due = UpdateChecker.isCheckDue(updatePrefs.getLong("last_checked_ms", 0L), System.currentTimeMillis())
        if (!due) return@LaunchedEffect
        if (foregroundTick == 0) delay(420)
        checkForUpdates(false)
    }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        permissionState = readPermissionState(context)
        if (permissionState.notifications) banner = "通知已开启，提醒可以按时送达"
    }

    fun refreshPermissions() {
        permissionState = readPermissionState(context)
    }

    fun askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (permissionState.notifications) {
                banner = "通知权限已经开启"
                return
            }
            val activity = context as? Activity
            val canAsk = !notificationsAskedBefore(context) ||
                (activity != null && ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.POST_NOTIFICATIONS))
            if (canAsk) {
                markNotificationsAsked(context)
                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                openAppNotificationSettings(context)
            }
        } else {
            openAppNotificationSettings(context)
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    state.reload()
                    if (com.zhaoxi.app.sync.McpSync.auto(context)) state.mcpAutoSyncQuiet()
                    permissionState = readPermissionState(context)
                    aiConfig = AiConfigStore.load(context)
                    foregroundTick += 1
                    // 回到应用：停止监控并收起全屏拦截
                    FocusOverlay.stopMonitor()
                }
                Lifecycle.Event.ON_STOP -> {
                    // 退出/退后台即停止附近电量引擎，释放 socket、BLE、线程与内存节点，不再后台显示或耗电
                    runCatching { com.zhaoxi.app.battery.BatteryShareEngine.stop(context) }
                    // 强制专注期间离开应用：浮出剩余时间，点一下回到朝夕
                    if (FocusEngine.running && FocusEngine.enforced) {
                        // 全屏拦截 + 白名单：前台不在白名单里的应用会被整屏盖住，只能回来或放弃
                        FocusOverlay.startMonitor(context, state.data.focusWhitelist)
                    }
                }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // 专注结算：完成发工分与经验，放弃记一次中断（由引擎统一抛出，切页也不丢）
    // v2.21.1：回到前台自动增量导入手机日历普通日程、生日、纪念日与公共节假日到正式任务/进程（默认开启，60 秒节流）
    LaunchedEffect(foregroundTick, onboardingDone, showSplash) {
        if (showSplash || !onboardingDone) return@LaunchedEffect
        runCatching { com.zhaoxi.app.data.DeviceCalendarAutoSync.syncNow(context, state, force = false) }
    }

    LaunchedEffect(FocusEngine.result) {
        val r = FocusEngine.consumeResult() ?: return@LaunchedEffect
        FocusOverlay.hide()
        if (r.silent) return@LaunchedEffect
        val coins = state.finishFocus(if (r.abandoned) 0 else r.minutes, r.abandoned, r.enforced)
        if (!r.abandoned && r.minutes > 0) {
            com.zhaoxi.app.focus.GameHallRecords.recordFocus(context, r.minutes)
            if (coins > 0) com.zhaoxi.app.focus.GameHallRecords.recordCoins(context, coins, "${r.minutes}分钟专注")
        }
        banner = when {
            r.abandoned && coins < 0 -> "已放弃本次专注 · 扣除 ${-coins} 工分（记一次中断）"
            r.abandoned -> "已放弃本次专注 · 工分余额为 0，未扣分（记一次中断）"
            else -> "专注完成 ${r.minutes} 分钟 · 获得 $coins 工分"
        }
    }

    LaunchedEffect(banner) {
        if (banner != null) {
            delay(2800)
            banner = null
        }
    }

    fun handleCheckIn() {
        val outcome = state.checkIn()
        if (outcome.success) {
            com.zhaoxi.app.audio.Sfx.play(context, "ok")
            celebrate++
            banner = "签到成功 · 已连续 ${outcome.streak} 天"
        } else {
            banner = "今天已经签过到啦 · 连续 ${outcome.streak} 天"
        }
    }

    // 处理桌面组件、长按快捷方式与通知跳转
    val requested = openRequest.value
    LaunchedEffect(requested, onboardingDone, showSplash) {
        if (requested == null || !onboardingDone || showSplash) return@LaunchedEffect
        when (requested) {
            "capture" -> {
                captureSeed = textRequest.value.orEmpty()
                showCapture = true
            }
            "checkin" -> handleCheckIn()
            "habits" -> showHabits = true
            "rhythm", "focus" -> tab = "rhythm"
            "remote_files" -> { remoteInitialTab = 2; showRemote = true }
            "clue" -> { clueHandoffId = com.zhaoxi.app.clue.ClueHandoff.latestIntentId; clueConfirmSource = "通知消息"; clueConfirmText = textRequest.value.orEmpty().ifBlank { null } }
        }
        openRequest.value = null
        textRequest.value = null
    }

    // v2.9.0：前台每 15 秒累计一次使用时长；每 60 秒把工分 / 时长 / 专注分钟同步到云端榜单
    // v2.11：启动时后台从官网同步每日英语新闻（失败静默，用本机缓存 / 内置短文）
    LaunchedEffect(Unit) {
        runCatching { com.zhaoxi.app.data.NewsStore.refreshFromSite(context) }
    }

    LaunchedEffect(cloudLoggedIn, cloudTick) {
        if (!cloudLoggedIn) return@LaunchedEffect
        runCatching {
            val r = com.zhaoxi.app.sync.CloudSyncExtras.fullSyncNow(context, state, force = true)
            if (r.message.isNotBlank()) banner = r.message
            if (r.remoteRevoked) { com.zhaoxi.app.sync.CloudAuth.setSkipped(context, true); cloudLoggedIn = false }
        }
        if (!cloudLoggedIn) return@LaunchedEffect
        var n = 0
        while (true) {
            delay(15_000)
            com.zhaoxi.app.sync.CloudAuth.addUsage(context, 15)
            n++
            if (n % 4 == 0) {
                com.zhaoxi.app.sync.CloudAuth.syncScore(
                    context,
                    com.zhaoxi.app.sync.CloudAuth.boardName(context).ifBlank { state.data.name },
                    state.data.focus.earned.toLong(),
                    com.zhaoxi.app.sync.CloudAuth.usageSec(context),
                    state.data.focus.minutes.toLong(),
                    stage = state.data.profile.stage
                )
            }
            if (n % 4 == 1 && cloudLoggedIn) {
                if (com.zhaoxi.app.sync.CloudSyncExtras.autoSyncEnabled(context)) {
                    runCatching {
                        val r = com.zhaoxi.app.sync.CloudSyncExtras.fullSyncNow(context, state, force = false)
                        if (r.remoteRevoked) { com.zhaoxi.app.sync.CloudAuth.setSkipped(context, true); cloudLoggedIn = false; banner = r.message }
                    }
                } else {
                    val alive = runCatching { com.zhaoxi.app.sync.CloudSyncExtras.heartbeatDevice(context) }.getOrDefault(true)
                    if (!alive) { com.zhaoxi.app.sync.CloudAuth.setSkipped(context, true); cloudLoggedIn = false; banner = "本设备已被远程下线" }
                }
            }
        }
    }

    BackHandler(
        enabled = showCapture || showWidget || showHabits || showPermissionCheck ||
            showCourses || showRemote || showProfileEdit || showWordStudy || embedProject != null ||
            showNews || showCloud || (onboardingDone && !introDone)
    ) {
        when {
            showCloud -> { showCloud = false; cloudLoggedIn = com.zhaoxi.app.sync.CloudAuth.hasSession(context); cloudTick++ }
            showNews -> showNews = false
            showRemote -> showRemote = false
            onboardingDone && !introDone -> setIntroDone(true)
            embedProject != null -> embedProject = null
            showCapture -> showCapture = false
            showWidget -> showWidget = false
            showHabits -> showHabits = false
            showCourses -> { showCourses = false; coursesInitialTab = 0 }
            showProfileEdit -> showProfileEdit = false
            showWordStudy -> showWordStudy = false
            showPermissionCheck -> showPermissionCheck = false
        }
    }

    /** 打开三个内嵌工具：WebView 支持的直接内嵌，其余跳系统浏览器。 */
    var directDownloadProjectKey by remember { mutableStateOf<String?>(null) }
    var aiBridgeSeedFromProfile by remember { mutableStateOf<String?>(null) }

    fun openCaptureWithText(t: String) {
        captureSeed = t.take(240)
        showCapture = true
    }

    fun openTool(p: com.zhaoxi.app.data.ProjectItem) {
        // 矩阵化简器与 Battery Link：点击后在 App 内直接执行安装包下载，不跳转外部网页
        if (p.id == "matrix") { directDownloadProjectKey = "matrix"; return }
        if (p.id == "battery_link") { directDownloadProjectKey = "battery"; return }
        // v2.7.2：每日英语新闻改为内置阅读器（不再打开失效的外链）
        if (p.id == "news") { showNews = true; return }
        if (p.id == "word" || p.embed == com.zhaoxi.app.data.ProjectEmbed.NATIVE) {
            showWordStudy = true
            return
        }
        when (p.embed) {
            com.zhaoxi.app.data.ProjectEmbed.WEBVIEW -> embedProject = p
            else -> {
                if (com.zhaoxi.app.data.ExternalEntrySwitch.enabled(context)) {
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(com.zhaoxi.app.util.LinkResolver.open(p.url))))
                    }.onFailure { banner = "没有可用的浏览器" }
                } else banner = "敬请期待"
            }
        }
    }

    fun handleCommit(items: List<TaskItem>, removeIds: List<String> = emptyList(), forceKeepIds: Set<String> = emptySet()) {
        if (items.isNotEmpty() || removeIds.isNotEmpty()) state.addTasksReplacing(removeIds, items, forceKeepIds)
        val skippedDupCount = state.lastSkippedDuplicateCount
        showCapture = false
        captureSeed = ""
        val todayIso = LocalDate.now().iso()
        // 目标日期：优先定位到今天（若今天有写入），否则定位到最早被添加的那一天
        val targetDate = when {
            items.any { it.date == todayIso } -> todayIso
            items.isNotEmpty() -> items.map { it.date }.minOrNull() ?: todayIso
            else -> todayIso
        }
        if (targetDate == todayIso) {
            todayFocusDate = todayIso
            calendarFocus = null
            tab = "today"
        } else {
            todayFocusDate = null
            calendarFocus = targetDate
            tab = "calendar"
        }
        val parts = mutableListOf<String>()
        if (items.isNotEmpty()) parts.add("已添加 ${items.size - skippedDupCount} 项")
        if (skippedDupCount > 0) parts.add("已自动跳过 $skippedDupCount 项重复任务")
        if (removeIds.isNotEmpty()) parts.add("替换/清理旧项 ${removeIds.size} 项")
        banner = (if (parts.isEmpty()) "已处理日程" else parts.joinToString(" · ")) + "（已定位到 ${if (targetDate == todayIso) "今天" else targetDate}）"
    }

    // 出行静默提醒：后台核对带线下地点的今日任务，临近开始时发系统通知（界面不挂标签、不打扰）
    LaunchedEffect(state.data.tasks, foregroundTick) {
        if (!gateOpen) return@LaunchedEffect
        val now = java.time.LocalDateTime.now()
        val todayIso = java.time.LocalDate.now().iso()
        val p = context.getSharedPreferences("zhaoxi_trip_silent", Context.MODE_PRIVATE)
        state.data.tasks.filter { !it.done && it.date == todayIso && it.place.isNotBlank() && it.time != null }.forEach { t ->
            val at = runCatching { java.time.LocalDateTime.of(t.localDate(), java.time.LocalTime.parse(t.time!!.take(5))) }.getOrNull() ?: return@forEach
            val mins = java.time.Duration.between(now, at).toMinutes()
            if (mins in 20..70 && !p.getBoolean("${t.id}|$todayIso", false)) {
                p.edit().putBoolean("${t.id}|$todayIso", true).apply()
                runCatching {
                    val pi = android.app.PendingIntent.getActivity(context, (t.id + "trip").hashCode(),
                        android.content.Intent(context, MainActivity::class.java).apply { action = "com.zhaoxi.app.action.OPEN_TASK"; putExtra("taskId", t.id); flags = android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP },
                        android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE)
                    val n = androidx.core.app.NotificationCompat.Builder(context, com.zhaoxi.app.notify.NotificationHelper.CHANNEL_TASK)
                        .setSmallIcon(context.applicationInfo.icon)
                        .setContentTitle("${t.title} · 快到出发时间了")
                        .setContentText("地点：${t.place} · ${t.time} 开始，建议预留路上通勤时间")
                        .setAutoCancel(true).setContentIntent(pi).build()
                    androidx.core.app.NotificationManagerCompat.from(context).notify(("trip"+t.id).hashCode(), n)
                }
            }
        }
    }

    // 快截止提醒：打开 App 回到首页时，把 30 分钟内到期 / 已逾期的未完成事项用弹窗提前说一声（每项每天只提醒一次）
    LaunchedEffect(state.data.tasks, foregroundTick, showSplash, gateOpen) {
        if (showSplash || !gateOpen) return@LaunchedEffect
        val prefs = context.getSharedPreferences("zhaoxi_due_popup", Context.MODE_PRIVATE)
        val todayIso = LocalDate.now().iso()
        val now = LocalDateTime.now()
        val due = state.data.tasks.filter { t ->
            if (t.done) return@filter false
            val d = t.localDate()
            if (d != LocalDate.now()) return@filter false
            val at = t.localTime()?.let { LocalDateTime.of(d, it) }
                ?: if (t.isDeadline) LocalDateTime.of(d, LocalTime.of(23, 59)) else return@filter false
            val minutes = java.time.Duration.between(now, at).toMinutes()
            val window = if (t.isDeadline || t.type == com.zhaoxi.app.data.TaskType.EXAM) 60 else 30
            minutes in -window..window && !prefs.getBoolean("$todayIso|${t.id}", false)
        }.sortedBy { it.date + (it.time ?: "") }
        // 不再弹屏中「快截止了」弹窗打断用户；改为静默系统通知栏提醒，且发送前以当前 state.data.tasks 核实任务仍存在
        if (due.isNotEmpty()) {
            val aliveIds = state.data.tasks.filter { !it.done }.map { it.id }.toSet()
            due.filter { it.id in aliveIds }.forEach { t ->
                prefs.edit().putBoolean("$todayIso|${t.id}", true).apply()
                runCatching { com.zhaoxi.app.notify.NotificationHelper.showTask(context, t, 0) }
            }
        }
    }

    clueConfirmText?.let { rawClue ->
        val handoff = remember(rawClue, clueHandoffId) {
            val byKey = if (clueHandoffId.isNotBlank()) com.zhaoxi.app.clue.ClueHandoff.find(context, clueHandoffId) else null
            byKey ?: com.zhaoxi.app.clue.ClueHandoff.find(context, "", maxAgeMs = 20_000L)
        }
        val srcLabel = handoff?.sourceLabel?.takeIf { it.isNotBlank() } ?: clueConfirmSource
        com.zhaoxi.app.ui.screens.ClueConfirmDialog(
            rawClue = rawClue,
            mailTitle = handoff?.title.orEmpty(),
            mailBody = handoff?.body.orEmpty(),
            senderHint = handoff?.sender.orEmpty(),
            sourceLabel = srcLabel,
            existingTasks = state.data.tasks,
            onClose = {
                if (clueHandoffId.isNotBlank()) openCluePrefs.edit().putString("dismissed_clue_id", clueHandoffId).apply()
                clueConfirmText = null
            },
            onAddTasks = { list ->
                if (list.isNotEmpty()) {
                    state.addTasks(list)
                    banner = "已加入 ${list.size} 条行程：" + (list.first().date + " " + (list.first().time ?: "")).trim()
                }
                if (clueHandoffId.isNotBlank()) openCluePrefs.edit().putString("dismissed_clue_id", clueHandoffId).apply()
                clueConfirmText = null
            },
            onOpenImapSettings = { showImapFromClue = true }
        )
    }
    val payCenterVer = com.zhaoxi.app.clue.PendingPaymentCenter.version.intValue
    val activePayItem = remember(payCenterVer) { com.zhaoxi.app.clue.PendingPaymentCenter.activeRecord(context) }
    activePayItem?.let { payItem ->
        val d = payItem.draft
        com.zhaoxi.app.ui.screens.ExpenseConfirmDialog(
            draft = d,
            sourceLabel = if (payItem.isSimulation) "朝夕模拟" else d.sourceLabel,
            isSimulation = payItem.isSimulation,
            onDismiss = { com.zhaoxi.app.clue.PendingPaymentCenter.completeActive(context) },
            onConfirm = { amt, merchant, cat, dateIso, dirOpt, monthlyRemind, monthlyDayOpt ->
                if (dirOpt == "income") {
                    var reminderAdded = false
                    state.addLedger(dateIso, amt, "收入", note = merchant, direction = "income")
                    if (monthlyRemind) {
                        val remindDay = com.zhaoxi.app.clue.BankNoticeParser.nextMonthlyDate(LocalDate.parse(dateIso), monthlyDayOpt)
                        val t = com.zhaoxi.app.data.TaskItem(
                            id = com.zhaoxi.app.data.TaskStore.newId(),
                            title = "银行月度打款核对提醒",
                            type = com.zhaoxi.app.data.TaskType.REMIND,
                            date = remindDay.toString(),
                            time = "09:00",
                            isDeadline = false,
                            remindMinutes = 0,
                            note = "按每月 ${monthlyDayOpt} 日打款规律生成（下次打款日 $remindDay）"
                        )
                        reminderAdded = state.addTasks(listOf(com.zhaoxi.app.data.ProcessSchedule.normalizeItem(t))) > 0
                    }
                    banner = "已记入收入账本 +¥" + "%.2f".format(amt) + (if (monthlyRemind) (if (reminderAdded) "，已添加每月 $monthlyDayOpt 日打款核对提醒" else "，该日打款核对提醒已存在（未重复添加）") else "")
                } else {
                    state.addLedger(dateIso, amt, cat, note = merchant)
                    banner = "已记入记账：$cat ¥" + "%.2f".format(amt) + "（" + merchant + "）"
                }
                com.zhaoxi.app.clue.PendingPaymentCenter.completeActive(context)
            }
        )
    }
    if (showImapFromClue) {
        com.zhaoxi.app.ui.screens.ImapSettingsDialog(onClose = { showImapFromClue = false })
    }
    if (showClueScanMain) {
        com.zhaoxi.app.ui.screens.ClueImportDialog(state = state, onClose = { showClueScanMain = false })
    }
    smartPlanPreview?.let { previewRes ->
        com.zhaoxi.app.ui.screens.SmartPlanDialog(
            result = previewRes,
            onApply = { state.applyPlanResult(it) },
            onUndo = { state.undoLastPlan() },
            onClose = { applied ->
                smartPlanPreview = null
                if (applied) {
                    banner = "智能排期已应用（可随时手动调整单条任务）"
                    calendarFocus = LocalDate.now().iso()
                }
            }
        )
    }

    val detailTask = detailTaskId?.let { id -> state.data.tasks.firstOrNull { it.id == id } }

    Box(Modifier.fillMaxSize().background(Paper)) {
        // 自适应：手机铺满；平板 / 横屏时内容居中限宽 760dp，不把表单拉成一条
        Box(Modifier.fillMaxHeight().align(Alignment.TopCenter).widthIn(max = 760.dp).graphicsLayer {
            alpha = gateAlpha
            scaleX = 0.972f + 0.028f * gateAlpha
            scaleY = 0.972f + 0.028f * gateAlpha
        }) {
        // 单页面树过渡：Tab 切换只组合一棵页面树，用绘制层动画平滑衔接（不同时组合两棵大页面树，也不生硬直跳）
        Box(modifier = Modifier.fillMaxSize().sectionTransition(tab)) {
            when (tab) {
                "today" -> TodayScreen(
                    state = state,
                    onOpenCapture = { showCapture = true },
                    focusDateIso = todayFocusDate,
                    onFocusConsumed = { todayFocusDate = null },
                    onOpenCalendar = { calendarFocus = todayFocusDate ?: LocalDate.now().iso(); tab = "calendar" },
                    onOpenWidget = { showWidget = true },
                    onOpenHabits = { showHabits = true },
                    onOpenProfile = { tab = "me" },
                    onOpenTask = { detailTaskId = it.id },
                    onOpenTool = { openTool(it) },
                    onCheckIn = { handleCheckIn() },
                    onOpenCourses = { showCourses = true },
                    onOpenNews = { showNews = true },
                    onToggleImportant = { state.toggleImportant(it) },
                    weatherRefreshTick = foregroundTick,
                    onOpenRhythm = { tab = "rhythm" },
                    onOpenClueScan = { showClueScanMain = true }
                )
                "calendar" -> CalendarScreen(
                    state = state,
                    focusDateIso = calendarFocus,
                    onFocusConsumed = { calendarFocus = null },
                    onOpenTask = { detailTaskId = it.id },
                    onOpenCapture = { showCapture = true },
                    onSmartPlan = {
                        smartPlanPreview = state.previewPlan()
                    },
                    onOpenHabits = { showHabits = true },
                    onOpenCourses = { showCourses = true },
                    onOpenWidget = { showWidget = true },
                    onToggleImportant = { state.toggleImportant(it) },
                    notebookRequestTick = calendarNotebookTick,
                    onOpenTown = { tab = "rhythm" }
                )
                "rhythm" -> RhythmScreen(state = state, onBanner = { banner = it }, onOpenCloud = { showCloud = true }, onOpenNews = { showNews = true }, onOpenWord = { showWordStudy = true })
                else -> ProfileScreen(
                    state = state,
                    permissionState = permissionState,
                    aiConfig = aiConfig,
                    appVersion = currentVersion,
                    updateChecking = updateChecking,
                    onRequestPermission = { askNotificationPermission() },
                    onOpenPermissionCheck = { showPermissionCheck = true },
                    onOpenWidget = { showWidget = true },
                    onOpenHabits = { showHabits = true },
                    onOpenAiConfig = { showAiConfig = true },
                    onOpenCourses = { showCourses = true },
                    onOpenFocus = { tab = "rhythm" },
                    onOpenWord = { showWordStudy = true },
                    onOpenRemote = { showRemote = true },
                    onOpenTool = { openTool(it) },
                    onReplayIntro = { setIntroDone(false) },
                    openMcpRequest = openMcpRequest,
                    onMcpRequestHandled = { openMcpRequest = false },
                    onOpenProfileEdit = { showProfileEdit = true },
                    onCheckUpdate = { checkForUpdates(true) },
                    onOpenReleases = {
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(releasesUrl))) }.onFailure { banner = "当前设备没有可用的浏览器" }
                    },
                    onOpenRepo = {
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(repoUrl))) }.onFailure { banner = "当前设备没有可用的浏览器" }
                    },
                    onOpenSponsor = {
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(sponsorUrl))) }.onFailure { banner = "当前设备没有可用的浏览器" }
                    },
                    onBanner = { banner = it },
                    cloudEmail = if (cloudLoggedIn) com.zhaoxi.app.sync.CloudAuth.email(context) else "",
                    cloudLoggedIn = cloudLoggedIn,
                    onOpenCloud = { showCloud = true },
                    onOpenCaptureWithText = { txt -> openCaptureWithText(txt) },
                    onOpenNotebook = { calendarNotebookTick++; tab = "calendar" },
                    onOpenAccountManager = { showAccountManagerDialog = true },
                    onOpenFeedback = { showFeedbackDialog = true }
                )
            }
        }
        }
        AnimatedVisibility(
            visible = showCloud,
            modifier = Modifier.fillMaxSize(),
            enter = slideInVertically(tween(320)) { it } + fadeIn(tween(220)),
            exit = slideOutVertically(tween(260)) { it } + fadeOut(tween(200))
        ) {
            com.zhaoxi.app.ui.screens.CloudScreen(
                state = state,
                firstRun = false,
                onDone = { showCloud = false; cloudLoggedIn = com.zhaoxi.app.sync.CloudAuth.hasSession(context); cloudTick++ },
                onSkip = {},
                onClose = {
                    showCloud = false
                    cloudLoggedIn = com.zhaoxi.app.sync.CloudAuth.hasSession(context)
                    cloudTick++
                },
                onBanner = { banner = it },
                onOpenAccountManager = { showCloud = false; showAccountManagerDialog = true },
                onOpenFeedback = { showFeedbackDialog = true }
            )
        }
        if (showAccountManagerDialog) {
            com.zhaoxi.app.ui.screens.AccountManagerDialog(
                state = state,
                onOpenLogin = { showAccountManagerDialog = false; showCloud = true },
                onOpenFeedback = { showAccountManagerDialog = false; showFeedbackDialog = true },
                onClose = { showAccountManagerDialog = false; cloudLoggedIn = com.zhaoxi.app.sync.CloudAuth.hasSession(context); cloudTick++ }
            )
        }
        if (showFeedbackDialog) {
            com.zhaoxi.app.ui.screens.FeedbackDialog(onClose = { showFeedbackDialog = false })
        }
        BottomDock(
            selected = tab,
            onSelect = {
                // v2.11：底部导航永远优先——先收起账号浮层，避免「点别的 section 还停在朝夕账号」
                if (showCloud) {
                    showCloud = false
                    cloudLoggedIn = com.zhaoxi.app.sync.CloudAuth.hasSession(context)
                    cloudTick++
                }
                tab = it
            },
            onCapture = { showCloud = false; showCapture = true },
            modifier = Modifier.align(Alignment.BottomCenter).graphicsLayer {
                alpha = gateAlpha
                translationY = (1f - gateAlpha) * 36.dp.toPx()
            }
        )

        AnimatedVisibility(
            visible = showCapture,
            modifier = Modifier.fillMaxSize(),
            enter = slideInVertically(tween(320)) { it } + fadeIn(tween(220)),
            exit = slideOutVertically(tween(260)) { it } + fadeOut(tween(200))
        ) {
            CaptureScreen(
                initialText = captureSeed,
                aiConfig = aiConfig,
                onOpenAiConfig = { showAiConfig = true },
                onClose = { showCapture = false; captureSeed = "" },
                onCommit = { toAdd, toRemove, keepIds -> handleCommit(toAdd, toRemove, keepIds) },
                existingTasks = state.data.tasks,
                onOpenCloudLogin = { showCloud = true },
                onOpenCourses = { coursesInitialTab = 1; showCourses = true }
            )
        }

        AnimatedVisibility(
            visible = showWidget,
            modifier = Modifier.fillMaxSize(),
            enter = slideInVertically(tween(320)) { it } + fadeIn(tween(220)),
            exit = slideOutVertically(tween(260)) { it } + fadeOut(tween(200))
        ) {
            WidgetPreviewScreen(
                state = state,
                onClose = { showWidget = false },
                onBanner = { banner = it },
                onCelebrate = { celebrate++ }
            )
        }

        AnimatedVisibility(
            visible = showHabits,
            modifier = Modifier.fillMaxSize(),
            enter = slideInVertically(tween(320)) { it } + fadeIn(tween(220)),
            exit = slideOutVertically(tween(260)) { it } + fadeOut(tween(200))
        ) {
            HabitScreen(
                state = state,
                onClose = { showHabits = false },
                onBanner = { banner = it }
            )
        }

        AnimatedVisibility(
            visible = showCourses,
            modifier = Modifier.fillMaxSize(),
            enter = slideInVertically(tween(320)) { it } + fadeIn(tween(220)),
            exit = slideOutVertically(tween(260)) { it } + fadeOut(tween(200))
        ) {
            CourseScreen(
                state = state,
                aiConfig = aiConfig,
                onClose = { showCourses = false; coursesInitialTab = 0 },
                onBanner = { banner = it },
                onOpenAiConfig = { showAiConfig = true },
                onOpenCloudLogin = { showCloud = true },
                onOpenCapture = { showCourses = false; captureSeed = ""; showCapture = true },
                initialTab = coursesInitialTab
            )
        }

        // v2.7.6：手机远控（我的 → 手机远控）：控制别人 / 被控端
        AnimatedVisibility(
            visible = showRemote,
            modifier = Modifier.fillMaxSize(),
            enter = slideInVertically(tween(320)) { it } + fadeIn(tween(220)),
            exit = slideOutVertically(tween(260)) { it } + fadeOut(tween(200))
        ) {
            RemoteScreen(
                initialTab = remoteInitialTab,
                onClose = { showRemote = false; remoteInitialTab = 0 },
                onBanner = { banner = it }
            )
        }

        AnimatedVisibility(
            visible = showProfileEdit,
            modifier = Modifier.fillMaxSize(),
            enter = slideInVertically(tween(320)) { it } + fadeIn(tween(220)),
            exit = slideOutVertically(tween(260)) { it } + fadeOut(tween(200))
        ) {
            ProfileEditScreen(
                state = state,
                onClose = { showProfileEdit = false },
                onBanner = { banner = it }
            )
        }

        AnimatedVisibility(
            visible = showWordStudy,
            modifier = Modifier.fillMaxSize(),
            enter = slideInVertically(tween(320)) { it } + fadeIn(tween(220)),
            exit = slideOutVertically(tween(260)) { it } + fadeOut(tween(200))
        ) {
            WordStudyScreen(
                state = state,
                aiConfig = aiConfig,
                onOpenAiConfig = { showAiConfig = true },
                onClose = { showWordStudy = false },
                onBanner = { banner = it }
            )
        }

        AnimatedVisibility(
            visible = showNews,
            modifier = Modifier.fillMaxSize(),
            enter = slideInVertically(tween(320)) { it } + fadeIn(tween(220)),
            exit = slideOutVertically(tween(260)) { it } + fadeOut(tween(200))
        ) {
            NewsReaderScreen(
                state = state,
                onClose = { showNews = false },
                onBanner = { banner = it }
            )
        }

        // 内嵌网页：全屏覆盖整个页面（含底部导航栏），不再受主页内容区高度限制；
        // 这样网页自己的底部弹层（词卡 / 释义）能完整展开，不会被底栏盖住或只露出一半。
        if (embedProject != null) {
            com.zhaoxi.app.ui.components.AnimatedAppDialog(
                onDismissRequest = { embedProject = null },
                properties = androidx.compose.ui.window.DialogProperties(
                    usePlatformDefaultWidth = false,
                    decorFitsSystemWindows = false,
                    dismissOnBackPress = true,
                    dismissOnClickOutside = false
                )
            ) {
                embedProject?.let { p ->
                    EmbedWebScreen(
                        project = p,
                        onClose = { embedProject = null },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        ConfettiBurst(trigger = celebrate, modifier = Modifier.fillMaxSize())

        AnimatedVisibility(
            visible = banner != null && onboardingDone,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(start = 24.dp, end = 24.dp, bottom = 98.dp),
            enter = fadeIn(tween(200)) + slideInVertically(tween(240)) { it / 2 },
            exit = fadeOut(tween(180)) + slideOutVertically(tween(200)) { it / 2 }
        ) {
            Row(
                modifier = Modifier
                    .shadow(14.dp, RoundedCornerShape(50), clip = false, ambientColor = Ink.copy(alpha = 0.25f), spotColor = Ink.copy(alpha = 0.3f))
                    .clip(RoundedCornerShape(50))
                    .background(InkSolid)
                    .padding(start = 8.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(24.dp).clip(CircleShape).background(Lime), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Check, null, tint = OnLime, modifier = Modifier.size(14.dp))
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    banner ?: "",
                    fontFamily = Sans,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 2
                )
            }
        }

        // 首启流程：权限引导 → 填档案（无返回键）→ 平滑过渡到首页；
        // 整段用淡入 + 轻微放大衔接，保存档案后主界面同时淡入，不再「刷」地一下闪过去。
        val gateStage = when {
            !privacyAccepted -> -2
            !cloudLoggedIn && !cloudSkipped -> -1
            !onboardingDone -> 0
            !state.data.profile.filled -> 1
            else -> 2
        }
        BackHandler(enabled = gateStage == -2) { }
        // 主界面显示后后台空闲线程预热小镇寻路网格与各室内场景缓存，首次点开小镇不再卡顿
        LaunchedEffect(gateStage) {
            if (gateStage == 2) {
                kotlinx.coroutines.delay(900)
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                    runCatching { com.zhaoxi.app.town.TownNav.warmupBasic() }
                }
            }
        }
        AnimatedContent(
            targetState = gateStage,
            modifier = Modifier.fillMaxSize(),
            transitionSpec = {
                (fadeIn(tween(420)) + scaleIn(tween(460), initialScale = 0.94f)) togetherWith
                    (fadeOut(tween(360)) + scaleOut(tween(380), targetScale = 1.035f))
            },
            label = "gateFlow"
        ) { stage ->
            when (stage) {
                -2 -> com.zhaoxi.app.ui.screens.PrivacyConsentScreen(
                    onAccept = { privacyAccepted = true },
                    onDecline = { (context as? Activity)?.finish() }
                )
                -1 -> com.zhaoxi.app.ui.screens.CloudScreen(
                    state = state,
                    firstRun = true,
                    onDone = { cloudLoggedIn = true; cloudSkipped = false; cloudTick++ },
                    onSkip = { com.zhaoxi.app.sync.CloudAuth.setSkipped(context, true); cloudSkipped = true; cloudTick++ },
                    onClose = {},
                    onBanner = { banner = it }
                )
                0 -> OnboardingScreen(
                    permissionState = permissionState,
                    onRequestNotifications = { askNotificationPermission() },
                    onOpenExactAlarm = {
                        GuideLauncher.startOverlayIfPossible(context, GuideStepId.EXACT_ALARM)
                        openExactAlarmSettings(context)
                    },
                    onOpenBattery = {
                        GuideLauncher.startOverlayIfPossible(context, GuideStepId.BATTERY)
                        openBatterySettings(context)
                    },
                    onRefresh = { refreshPermissions() },
                    onFinish = {
                        setOnboardingDone(context)
                        onboardingDone = true
                        refreshPermissions()
                    }
                )
                1 -> ProfileEditScreen(
                    state = state,
                    onClose = { },
                    onBanner = { banner = it },
                    firstRun = true
                )
                else -> Box(Modifier.fillMaxSize())
            }
        }

        // 小朝电子宠物：只在今日页右下角出现；首启自动走 4 步教程
        if (gateStage == 2 && tab == "today" && !showCapture && !showWidget && !showHabits && !showCourses && !showRemote && !showProfileEdit && !showWordStudy && !showPermissionCheck && embedProject == null && detailTask == null && !showSplash) {
            MascotBuddy(
                state = state,
                onOpenCapture = { showCapture = true },
                onOpenFocus = { tab = "rhythm" },
                onOpenCalendar = { tab = "calendar" },
                onBanner = { banner = it },
                modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = 14.dp, bottom = 92.dp)
            )
        }

        // v2.5：小朝高亮式新手引导（半透明遮罩 + 聚光孔 + 提示卡，4 步，只走一次）
        if (gateStage == 2 && !showSplash && introDone && !coachDone && tab == "today" && !showCapture && !showWidget && !showHabits && !showCourses && !showRemote && !showProfileEdit && !showWordStudy && !showPermissionCheck && embedProject == null && detailTask == null) {
            com.zhaoxi.app.ui.components.CoachTour(onDone = {
                context.getSharedPreferences("zhaoxi_mascot", Context.MODE_PRIVATE).edit()
                    .putBoolean("coach_v251_done", true).apply()
                coachDone = true
            })
        }

        // v2.7.2：圈选式功能导览 —— 小朝带路，逐步圈出真实控件（拆解 / 周概览 / 新闻卡 / 设置入口）
        if (gateStage == 2 && !showSplash && !introDone && !showNews && !showRemote) {
            IntroTour(
                anchors = TourAnchors.map,
                petForm = state.world().pet.form,
                onNeedTab = { t -> tab = t },
                onLater = {
                    setIntroDone(true)
                    tab = "today"
                    banner = AppLang.t(
                        "以后在「我的 → 设置 → 功能导览」可以重看，也能开启 AI 助手联动",
                        "Replay it in Me → Settings anytime, or turn on the AI link there"
                    )
                },
                onGoMcp = {
                    setIntroDone(true)
                    runCatching {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                        cm.setPrimaryClip(android.content.ClipData.newPlainText("朝夕 MCP", state.mcpUrl()))
                    }
                    tab = "me"
                    openMcpRequest = true
                    banner = AppLang.t(
                        "地址已复制 · 照对话框里 1-2-3 步填进手机 AI 助手",
                        "URL copied — follow steps 1-2-3 in your phone AI assistant"
                    )
                }
            )
        }

        directDownloadProjectKey?.let { key ->
            com.zhaoxi.app.ui.screens.ProjectDirectDownloadDialog(projectKey = key, onClose = { directDownloadProjectKey = null })
        }

        AnimatedVisibility(
            visible = showSplash,
            modifier = Modifier.fillMaxSize(),
            enter = fadeIn(tween(80)),
            exit = fadeOut(tween(460))
        ) {
            BrandSplash()
        }
    }

    if (detailTask != null) {
        TaskDetailSheet(
            task = detailTask,
            onDismiss = { detailTaskId = null },
            onAddTasks = { items -> state.addTasks(items); banner = "已把出发与路上碎片安排写入日程" },
            state = state,
            onBanner = { banner = it },
            onJumpToDate = { targetIso ->
                detailTaskId = null
                todayFocusDate = null
                calendarFocus = targetIso
                tab = "calendar"
            },
            onToggle = { state.toggleTask(detailTask.id) },
            onDelete = {
                state.deleteTask(detailTask.id)
                detailTaskId = null
                banner = "已删除事项：${detailTask.title}"
            },
            onUpdate = { updated ->
                state.updateTask(updated)
                banner = "已更新：${updated.title}"
            },
            onOpenAi = { task, mode -> aiRequest = task to mode }
        )
    }

    aiRequest?.let { (task, mode) ->
        AiAssistantSheet(
            task = task,
            initialMode = mode,
            onDismiss = { aiRequest = null },
            onBanner = { banner = it }
        )
    }

    if (showAiConfig) {
        AiConfigSheet(
            onDismiss = { showAiConfig = false },
            onSaved = { cfg ->
                aiConfig = cfg
                banner = "AI Agent 已配置：${cfg.model}"
            },
            onCleared = {
                aiConfig = AiConfigStore.load(context)
                banner = "已清除 AI Agent 配置"
            }
        )
    }

    updateRelease?.let { rel ->
        UpdateSheet(
            release = rel,
            currentVersion = currentVersion,
            onDismiss = { updateRelease = null },
            onBanner = { banner = it }
        )
    }

    AnimatedVisibility(
        visible = showPermissionCheck,
        modifier = Modifier.fillMaxSize(),
        enter = slideInVertically(tween(320)) { it } + fadeIn(tween(220)),
        exit = slideOutVertically(tween(260)) { it } + fadeOut(tween(200))
    ) {
        // v2.7.9 配置向导：识别机型 → 跳对应系统页 / 应用内页 + 悬浮引导卡
        SetupGuideScreen(
            onClose = {
                showPermissionCheck = false
                refreshPermissions()
                aiConfig = AiConfigStore.load(context)
            },
            onSystemStep = { id ->
                val floating = GuideLauncher.startOverlayIfPossible(context, id)
                val opened = GuideLauncher.openSystemSetting(context, id)
                banner = when {
                    !opened -> AppLang.t("没找到这一步的设置页，已尝试打开应用详情", "Couldn't find that settings page — opened app details instead")
                    floating -> AppLang.t("已跳转；屏幕上方有引导卡（按住可拖），照提示点，开好会自动回来", "Opened; a draggable guide card is on top — follow it and you'll return automatically")
                    id == GuideStepId.OVERLAY -> AppLang.t("打开「允许显示在其他应用的上层」后返回；之后每一步都会浮出引导卡", "Allow display over other apps and come back — the floating guide will then appear for every step")
                    else -> AppLang.t("已跳到设置页；开启后返回朝夕（先开「悬浮引导」之后会有悬浮卡提示）", "Settings opened; come back once enabled (turn on Floating guide first to see the card)")
                }
            },
            onInAppStep = { id ->
                showPermissionCheck = false
                GuideLauncher.startOverlayIfPossible(context, id)
                when (id) {
                    GuideStepId.MCP_SYNC -> {
                        tab = "me"
                        openMcpRequest = true
                    }
                    else -> showAiConfig = true
                }
            }
        )
    }

}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PermissionCheckSheet(
    permissionState: PermissionState,
    onDismiss: () -> Unit,
    onRequestNotifications: () -> Unit,
    onOpenExactAlarm: () -> Unit,
    onOpenBattery: () -> Unit,
    onRefresh: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Paper,
        shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 26.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("权限体检", fontFamily = Sans, fontSize = 21.sp, fontWeight = FontWeight.Bold, color = Ink)
                    Spacer(Modifier.height(3.dp))
                    Text("未开启的项目会影响提醒准点与后台存活", fontFamily = Sans, fontSize = 11.5.sp, color = InkSoft)
                }
                Row(
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(if (permissionState.allReady) Lime else CardWhite).border(1.dp, Line, RoundedCornerShape(50)).padding(horizontal = 11.dp, vertical = 6.dp)
                ) {
                    Text("${permissionState.readyCount} / 3 已就绪", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (permissionState.allReady) OnLime else Ink)
                }
            }
            Spacer(Modifier.height(14.dp))
            PermissionSheetRow(Icons.Rounded.NotificationsActive, Coral, CoralSoft, "通知权限", "任务提醒、作业截止与每日签到提醒", permissionState.notifications, "已开启", onRequestNotifications)
            Spacer(Modifier.height(9.dp))
            PermissionSheetRow(Icons.Rounded.Alarm, Violet, VioletSoft, "精确闹钟", "准点触发提醒；未开启时系统可能延迟 1–3 分钟", permissionState.exactAlarm, "已开启", onOpenExactAlarm)
            Spacer(Modifier.height(9.dp))
            PermissionSheetRow(Icons.Rounded.BatteryChargingFull, Teal, TealSoft, "后台运行", "关闭电池优化，重启后也能恢复已排期的提醒", permissionState.batteryUnrestricted, "不受限制", onOpenBattery)
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.height(48.dp).clip(RoundedCornerShape(18.dp)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(18.dp)).clickable(onClick = onRefresh).padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Text("重新检测", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Ink)
                }
                Row(
                    modifier = Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(18.dp)).background(InkSolid).clickable(onClick = onDismiss),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Text("完成", fontFamily = Sans, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
            }
        }
    }
}

@Composable
private fun PermissionSheetRow(
    icon: ImageVector,
    tint: Color,
    soft: Color,
    title: String,
    desc: String,
    granted: Boolean,
    grantedLabel: String,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(CardWhite).border(1.dp, Line.copy(alpha = 0.8f), RoundedCornerShape(22.dp)).padding(13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(38.dp).clip(RoundedCornerShape(13.dp)).background(soft), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(19.dp))
        }
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontFamily = Sans, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Ink)
            Text(desc, fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, color = InkSoft)
        }
        Spacer(Modifier.width(8.dp))
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(if (granted) Lime else InkSolid)
                .clickable(enabled = !granted, onClick = onAction)
                .padding(horizontal = 11.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(if (granted) grantedLabel else "去开启", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (granted) OnLime else Color.White)
        }
    }
}

@Composable
private fun BottomDock(
    selected: String,
    onSelect: (String) -> Unit,
    onCapture: () -> Unit,
    modifier: Modifier = Modifier
) {
    val elderly = com.zhaoxi.app.data.AudienceStore.isElderly
    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 14.dp, end = 14.dp, bottom = 8.dp)
    ) {
        val shape = RoundedCornerShape(30.dp)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (elderly) 88.dp else 72.dp)
                .shadow(18.dp, shape, clip = false, ambientColor = Ink.copy(alpha = 0.14f), spotColor = Ink.copy(alpha = 0.18f))
                .clip(shape)
                .background(CardWhite)
                .border(1.dp, Line.copy(alpha = 0.8f), shape)
        ) {
            Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DockItem("today", AppLang.t("今天", "Today"), Icons.Rounded.WbSunny, selected == "today", { onSelect("today") }, Modifier.weight(1f))
                DockItem("calendar", AppLang.t("日历", "Calendar"), Icons.Rounded.CalendarMonth, selected == "calendar", { onSelect("calendar") }, Modifier.weight(1f))
                // 中间留出位置给橙色「拆解」大按钮
                Spacer(Modifier.weight(1f))
                DockItem("rhythm", AppLang.t("专注", "Focus"), Icons.Rounded.CenterFocusStrong, selected == "rhythm", { onSelect("rhythm") }, Modifier.weight(1f))
                DockItem("me", AppLang.t("我的", "Me"), Icons.Rounded.Person, selected == "me", { onSelect("me") }, Modifier.weight(1f))
            }
        }
        Column(
            modifier = Modifier.align(Alignment.TopCenter).offset(y = (-16).dp)
                .clip(RoundedCornerShape(20.dp)).clickable(onClick = onCapture),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .tourAnchor("capture")
                    .size(if (elderly) 62.dp else 56.dp)
                    .shadow(12.dp, CircleShape, clip = false, ambientColor = Coral.copy(alpha = 0.38f), spotColor = Coral.copy(alpha = 0.45f))
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(Color(0xFFFF8A62), Coral)))
                    ,
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "智能拆解", tint = Color.White, modifier = Modifier.size(28.dp))
            }
            Spacer(Modifier.height(2.dp))
            Text(AppLang.t("拆解", "Capture"), fontFamily = Sans, fontSize = if (elderly) 12.sp else 10.sp, fontWeight = FontWeight.Bold, color = InkSoft)
        }
    }
}

@Composable
private fun DockItem(
    id: String,
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pill by animateColorAsState(if (selected) Lime else Color.Transparent, tween(220), label = "dockPill")
    val elderlyDock = com.zhaoxi.app.data.AudienceStore.isElderly
    val tint by animateColorAsState(if (selected) InkSolid else if (elderlyDock) InkSoft else InkFaint, tween(220), label = "dockTint")
    Column(
        modifier = modifier.fillMaxHeight().clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier.width(if (elderlyDock) 56.dp else 44.dp).height(if (elderlyDock) 34.dp else 28.dp).clip(RoundedCornerShape(50)).background(pill),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(if (elderlyDock) 25.dp else 20.dp))
        }
        Spacer(Modifier.height(4.dp))
        Text(
            label,
            fontFamily = Sans,
            fontSize = if (elderlyDock) 13.5.sp else 10.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) InkSolid else InkFaint
        )
    }
}
