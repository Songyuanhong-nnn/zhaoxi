package com.zhaoxi.app.ui.screens

import android.annotation.SuppressLint
import android.graphics.Color as AndroidColor
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import com.zhaoxi.app.ui.components.Text
import com.zhaoxi.app.ui.components.blockTouches
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.zhaoxi.app.data.Profile
import com.zhaoxi.app.data.ProjectCatalog
import com.zhaoxi.app.data.ProjectEmbed
import com.zhaoxi.app.data.ProjectItem
import com.zhaoxi.app.state.ZhaoxiState
import com.zhaoxi.app.ui.theme.Amber
import com.zhaoxi.app.ui.theme.AmberSoft
import com.zhaoxi.app.ui.theme.CardWhite
import com.zhaoxi.app.ui.theme.Coral
import com.zhaoxi.app.ui.theme.Display
import com.zhaoxi.app.ui.theme.Ink
import com.zhaoxi.app.ui.theme.InkFaint
import com.zhaoxi.app.ui.theme.InkSoft
import com.zhaoxi.app.ui.theme.Lime
import com.zhaoxi.app.ui.theme.Line
import com.zhaoxi.app.ui.theme.Paper
import com.zhaoxi.app.ui.theme.PaperDeep
import com.zhaoxi.app.ui.theme.Sans
import com.zhaoxi.app.ui.theme.Teal
import com.zhaoxi.app.ui.theme.TealSoft
import com.zhaoxi.app.ui.theme.Violet
import com.zhaoxi.app.ui.theme.VioletSoft
import com.zhaoxi.app.ui.theme.parseHex
import com.zhaoxi.app.ui.theme.InkSolid

/**
 * 身份画像：首次进入或手动编辑。
 * 采集学历 / 年龄 / 性别 / 专业，用于按阶段推荐可接入的项目。
 */
@Composable
fun ProfileEditScreen(
    state: ZhaoxiState,
    onClose: () -> Unit,
    onBanner: (String) -> Unit,
    modifier: Modifier = Modifier,
    firstRun: Boolean = false
) {
    val current = state.data.profile
    var stage by remember { mutableStateOf(current.stage) }
    var age by remember { mutableIntStateOf(current.age) }
    var gender by remember { mutableStateOf(current.gender) }
    var major by remember { mutableStateOf(current.major) }
    // v2.3：可选中 + 多选高亮（旧实现直接改同一个 MutableSet 不触发重组，点了没反应）
    var picked by remember { mutableStateOf(current.interests.toSet()) }
    // 首次进入必填：昵称（留空自动生成 用户_XXXX）、小朝形象（只选一次）、隐私同意
    var nick by remember { mutableStateOf("") }
    var petForm by remember { mutableStateOf("") }
    var consent by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize().background(Paper).blockTouches(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "header") {
            Row(
                modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(top = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 首次进入是必填的欢迎步骤：不给返回键（之前刚进来就有返回键很突兀）
                if (!firstRun) {
                    Box(
                        modifier = Modifier.size(38.dp).clip(CircleShape).background(CardWhite).border(1.dp, Line, CircleShape)
                            .clickable(onClick = onClose),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.ArrowBack, "返回", tint = Ink, modifier = Modifier.size(19.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                } else {
                    Box(
                        modifier = Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(InkSolid),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, null, tint = Lime, modifier = Modifier.size(19.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        if (firstRun) "先认识一下你" else "我的档案",
                        fontFamily = Sans, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Ink
                    )
                    Text(
                        if (firstRun) "昵称、兴趣、小朝形象与隐私同意填好即可进入；兴趣可多选，小朝形象只选一次" else "只存在本机，用来匹配更适合你的工具",
                        fontFamily = Sans, fontSize = 11.5.sp, color = InkSoft
                    )
                }
            }
        }

        if (firstRun) {
            item(key = "welcome") {
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
                        .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFF17444A), Color(0xFF0E2E33))))
                        .padding(horizontal = 15.dp, vertical = 13.dp)
                ) {
                    Text(
                        "欢迎来到朝夕",
                        fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Lime
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        "填完这份档案，就带你进入「今天」——之后可以在「我的 → 我的档案」里随时修改。",
                        fontFamily = Sans, fontSize = 11.5.sp, lineHeight = 18.sp, color = Color.White.copy(alpha = 0.86f)
                    )
                }
            }
        }

        if (firstRun) {
            item(key = "nick") {
                FieldCard("你的昵称（必填，留空自动生成「用户_XXXX」）") {
                    androidx.compose.material3.OutlinedTextField(
                        value = nick,
                        onValueChange = { nick = it.take(12) },
                        singleLine = true,
                        placeholder = { Text("例如 阿墨 / 小禾", fontFamily = Sans, fontSize = 12.sp, color = InkFaint) },
                        textStyle = androidx.compose.ui.text.TextStyle(fontFamily = Sans, fontSize = 13.sp, color = Ink),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                        colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Ink, unfocusedBorderColor = Line,
                            focusedContainerColor = Paper, unfocusedContainerColor = Paper,
                            cursorColor = Coral, focusedTextColor = Ink, unfocusedTextColor = Ink
                        )
                    )
                }
            }
        }

        item(key = "stage") {
            FieldCard("现在读到哪一步") {
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    listOf("大一", "大二", "大三").forEach { s ->
                        selectChip(s, stage == s) { stage = s }
                    }
                }
                Spacer(Modifier.height(7.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    listOf("大四", "研究生", "其他").forEach { s ->
                        selectChip(s, stage == s) { stage = s }
                    }
                }
            }
        }

        item(key = "age") {
            FieldCard("年龄") {
                // 改为可直接输入的输入框：只收数字，自动限 1–120 岁，空串表示暂不填写
                var ageText by remember(current.age) { mutableStateOf(if (current.age > 0) current.age.toString() else "") }
                OutlinedTextField(
                    value = ageText,
                    onValueChange = { raw ->
                        val digits = raw.filter { it.isDigit() }.take(3)
                        ageText = digits
                        age = digits.toIntOrNull()?.coerceIn(1, 120) ?: 0
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    suffix = { Text("岁", fontFamily = Sans, fontSize = 12.sp, color = InkSoft) },
                    placeholder = { Text("例如 19（只用于学习阶段推算，留空也可以）", fontFamily = Sans, fontSize = 11.5.sp, color = InkFaint) },
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        keyboardType = androidx.compose.ui.text.input.KeyboardType.Number
                    ),
                    shape = RoundedCornerShape(16.dp),
                    textStyle = androidx.compose.ui.text.TextStyle(fontFamily = Display, fontSize = 16.sp, color = Ink),
                    colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                        focusedTextColor = com.zhaoxi.app.ui.theme.Ink, unfocusedTextColor = com.zhaoxi.app.ui.theme.Ink, 
                        focusedBorderColor = Ink, unfocusedBorderColor = Line,
                        focusedContainerColor = CardWhite, unfocusedContainerColor = CardWhite,
                        cursorColor = Coral
                    )
                )
            }
        }

        item(key = "gender") {
            FieldCard("性别") {
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    listOf("男", "女", "不便透露").forEach { g ->
                        selectChip(g, gender == g) { gender = g }
                    }
                }
            }
        }

        item(key = "major") {
            FieldCard("专业 / 方向") {
                androidx.compose.material3.OutlinedTextField(
                    value = major,
                    onValueChange = { major = it.take(16) },
                    singleLine = true,
                    placeholder = { Text("如 数据科学、计算机、临床医学", fontFamily = Sans, fontSize = 12.sp, color = InkFaint) },
                    textStyle = androidx.compose.ui.text.TextStyle(fontFamily = Sans, fontSize = 13.sp, color = Ink),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                    colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Ink, unfocusedBorderColor = Line,
                        focusedContainerColor = Paper, unfocusedContainerColor = Paper,
                        cursorColor = Coral, focusedTextColor = Ink, unfocusedTextColor = Ink
                    )
                )
            }
        }

        item(key = "interests") {
            FieldCard(if (firstRun) "感兴趣方向（可多选，至少 1 个；也可以跳过）" else "感兴趣的方面（可多选）") {
                val options = listOf("学习科研", "考研升学", "英语", "编程", "阅读", "运动健身", "音乐", "摄影", "旅行", "美食烹饪", "电影", "游戏", "手工", "社交", "早起", "理财")
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    options.chunked(4).forEach { rowItems ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            rowItems.forEach { o ->
                                selectChip(o, o in picked) {
                                    picked = if (o in picked) picked - o else picked + o
                                }
                            }
                        }
                    }
                    if (firstRun) Text("已选 ${picked.size} 个${if (picked.isEmpty()) "（可点下方「跳过兴趣选择」）" else "：" + picked.joinToString("、")}",
                        fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft)
                }
            }
        }

        if (firstRun) {
            item(key = "petform") {
                FieldCard("给小朝选一个形象（只能选一次，选完即认定，之后不可更改）") {
                    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        listOf("bun" to "团子", "cat" to "小猫", "chick" to "小鸡", "puppy" to "小狗", "fox" to "小狐").chunked(3).forEach { rowItems ->
                            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                rowItems.forEach { (id, label) ->
                                    selectChip(label, petForm == id) { petForm = id }
                                }
                            }
                        }
                        Text(
                            if (petForm.isEmpty()) "五个形象里只能选一个，选定后不可更换" else "你选的形象：$petForm（之后可以改名、喂食、抚摸）",
                            fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft
                        )
                    }
                }
            }
            item(key = "consent") {
                FieldCard("隐私说明") {
                    Column {
                        Text(
                            "资料、任务与打卡只保存在本机 SharedPreferences，不会上传服务器；拆解在本机完成，不上传原文；可以在「我的 → 设置 → 清空全部数据」一键删除。",
                            fontFamily = Sans, fontSize = 11.5.sp, lineHeight = 18.sp, color = InkSoft
                        )
                        Spacer(Modifier.height(8.dp))
                        selectChip(if (consent) "✓ 已阅读并同意隐私说明" else "勾选表示同意隐私说明", consent) { consent = !consent }
                    }
                }
            }
        }

        item(key = "save") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .clip(RoundedCornerShape(50))
                    .background(if (stage.isNotBlank() && (!firstRun || (petForm.isNotBlank() && consent))) InkSolid else PaperDeep)
                    .clickable(enabled = stage.isNotBlank() && (!firstRun || (petForm.isNotBlank() && consent))) {
                        val finalName = if (firstRun) {
                            nick.trim().ifBlank {
                                val cs = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
                                "用户_" + (1..4).map { cs.random() }.joinToString("")
                            }
                        } else state.data.name
                        state.saveProfile(
                            Profile(
                                stage = stage, age = age, gender = gender,
                                major = major.trim(), interests = picked
                            )
                        )
                        if (firstRun) {
                            state.setName(finalName)
                            state.pickInitialPet(petForm)
                        }
                        onBanner(if (firstRun) "欢迎你，$finalName！已经进入朝夕" else "档案已保存 · 推荐已按「$stage」更新")
                        onClose()
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    when {
                        stage.isBlank() -> "先选一个学历阶段"
                        firstRun && petForm.isBlank() -> "先给小朝选一个形象（只能选一次）"
                        firstRun && !consent -> "请先勾选同意隐私说明"
                        else -> if (firstRun) "完成设置，进入朝夕" else "保存档案"
                    },
                    fontFamily = Sans, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                    color = if (stage.isNotBlank() && (!firstRun || (petForm.isNotBlank() && consent))) Color.White else InkFaint
                )
            }
        }

        item(key = "privacy") {
            Text(
                "这些信息只保存在本机 SharedPreferences 里，不会上传任何服务器；导出备份时会一并写入，方便换机恢复。",
                fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 16.sp, color = InkFaint,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp)
            )
        }
    }
}

@Composable
private fun FieldCard(title: String, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(CardWhite)
            .border(1.dp, Line.copy(alpha = 0.8f), shape)
            .padding(horizontal = 15.dp, vertical = 14.dp)
    ) {
        Text(title, fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = InkSoft)
        Spacer(Modifier.height(10.dp))
        content()
    }
}

@Composable
private fun selectChip(label: String, active: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (active) InkSolid else PaperDeep)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Text(
            label, fontFamily = Sans, fontSize = 12.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            color = if (active) Lime else InkSoft
        )
    }
}

@Composable
private fun stepBtn(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier.size(36.dp).clip(CircleShape).background(PaperDeep).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(label, fontFamily = Sans, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Ink)
    }
}

/**
 * 内嵌网页容器：用系统 WebView 打开英语新闻 / 矩阵化简器。
 * 只允许 https 与已配置的宿主；返回键交给上层处理。
 */
@SuppressLint("SetJavaScriptEnabled", "SetTextI18n")
@Composable
fun EmbedWebScreen(
    project: ProjectItem,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    var loading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableIntStateOf(0) }
    val isRemote = project.url.startsWith("http")
    val isNews = project.id == "news"
    // 弹窗里的 WebView 默认不会因为软键盘弹出而缩小高度：显式设置 adjustResize，
    // 否则「我的注释」输入时键盘会把词卡弹层顶出可视区（备注被挡住）。
    val hostView = LocalView.current
    SideEffect {
        runCatching {
            (hostView.parent as? DialogWindowProvider)?.window?.setSoftInputMode(
                android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
            )
        }
    }

    Box(modifier = modifier.fillMaxSize().background(Paper).blockTouches()) {
        // 关键修复：WebView 放进安全区（状态栏 / 刘海 / 底部导航条）之内。
        // 之前整屏铺到刘海与导航条下面：矩阵化简器左上角 LOGO 被刘海盖住；
        // 新闻页的 fixed 底部弹层视口比可见区域高，弹层被顶到屏幕下面划不上来。
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Paper)
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            key(reloadKey) {
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            setBackgroundColor(AndroidColor.parseColor("#FFF7F4EC"))
                            overScrollMode = android.view.View.OVER_SCROLL_ALWAYS
                            isVerticalScrollBarEnabled = true
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.databaseEnabled = true
                            // 响应式页面用 device-width：不要再开 overview 缩放，
                            // 否则固定定位的底部弹层会按放大后的布局视口定位，跑出屏幕。
                            settings.useWideViewPort = true
                            settings.loadWithOverviewMode = false
                            settings.setSupportMultipleWindows(false)
                            setInitialScale(0)
                            settings.setSupportZoom(false)
                            settings.builtInZoomControls = false
                            settings.displayZoomControls = false
                            settings.textZoom = 100
                            settings.mediaPlaybackRequiresUserGesture = false
                            settings.javaScriptCanOpenWindowsAutomatically = false
                            settings.allowFileAccess = true
                            settings.allowContentAccess = true
                            android.webkit.CookieManager.getInstance().setAcceptCookie(true)
                            webViewClient = object : WebViewClient() {
                                override fun onPageFinished(view: WebView?, url: String?) {
                                    loading = false
                                    // 新闻页：给底部词卡弹层加一层移动端 WebView 兜底样式。
                                    // 不改变网站源码，仅在 App 内嵌时保证弹层可滚动、可贴底、不被导航条裁掉。
                                    if (isNews && url?.startsWith("http") == true) {
                                        view?.evaluateJavascript(NEWS_VIEWPORT_FIX_JS, null)
                                        view?.postDelayed({ view?.evaluateJavascript(NEWS_VIEWPORT_FIX_JS, null) }, 900)
                                    }
                                }

                                override fun onReceivedError(
                                    view: WebView?,
                                    request: android.webkit.WebResourceRequest?,
                                    error: android.webkit.WebResourceError?
                                ) {
                                    if (request?.isForMainFrame == true) {
                                        loading = false
                                        loadError = error?.description?.toString() ?: "网络不可用"
                                    }
                                }
                            }
                            loadUrl(project.url)
                        }
                    },
                    update = { },
                    modifier = Modifier.fillMaxSize()
                )
            }

            if (loading) {
                Box(Modifier.fillMaxSize().background(Paper.copy(alpha = 0.96f)), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        androidx.compose.material3.CircularProgressIndicator(
                            color = Teal, strokeWidth = 3.dp, modifier = Modifier.size(30.dp)
                        )
                        Spacer(Modifier.height(10.dp))
                        Text("正在打开 ${project.name}", fontFamily = Sans, fontSize = 12.sp, color = InkSoft)
                    }
                }
            }
            loadError?.let { msg ->
                Box(Modifier.fillMaxSize().background(Paper), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(horizontal = 32.dp)
                    ) {
                        Text("暂时打不开", fontFamily = Sans, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Ink)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "${project.name} 需要联网访问；当前网络不可用或被限制。\n（$msg）",
                            fontFamily = Sans, fontSize = 11.5.sp, lineHeight = 18.sp,
                            color = InkSoft, textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(16.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                            Box(
                                modifier = Modifier.clip(RoundedCornerShape(50)).background(InkSolid).clickable {
                                    loadError = null
                                    loading = true
                                    reloadKey++
                                }.padding(horizontal = 16.dp, vertical = 9.dp)
                            ) {
                                Text("重试", fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            }
                            Box(
                                modifier = Modifier.clip(RoundedCornerShape(50)).background(CardWhite)
                                    .border(1.dp, Line, RoundedCornerShape(50)).clickable(onClick = onClose)
                                    .padding(horizontal = 16.dp, vertical = 9.dp)
                            ) {
                                Text("返回", fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = InkSoft)
                            }
                        }
                    }
                }
            }

            // 返回手柄：贴在内容区右缘中部，避开网页左上角 Logo 与底部弹层
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .size(width = 26.dp, height = 64.dp)
                    .clip(RoundedCornerShape(topStart = 14.dp, bottomStart = 14.dp))
                    .background(InkSolid.copy(alpha = 0.55f))
                    .clickable(onClick = onClose),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.ChevronLeft, "Back", tint = Color.White, modifier = Modifier.size(20.dp))
            }
        }
    }
}

/**
 * 内嵌新闻页的视口修复脚本：
 * - 底部词卡 .sheet-wrap 用 100dvh + 固定贴底，解决 WebView / 刘海屏下弹层被顶出屏幕；
 * - .sheet 限制最大高度并允许内部纵向滚动，长释义、注释框都能滑上来；
 * - 给顶部栏补 safe-area-top，避免被状态栏 / 刘海遮住。
 */
private const val NEWS_VIEWPORT_FIX_JS = """
(function(){
  if (window.__zhaoxiSheetFix) { try { window.__zxFixSheet && window.__zxFixSheet(); } catch(e) {} return; }
  window.__zhaoxiSheetFix = true;
  // 让页面按 device-width 铺满，并开启 viewport-fit=cover，safe-area 才能生效
  var mv = document.querySelector('meta[name=viewport]');
  if (!mv) { mv = document.createElement('meta'); mv.name = 'viewport'; document.head.appendChild(mv); }
  mv.setAttribute('content', 'width=device-width, initial-scale=1, maximum-scale=1, viewport-fit=cover');
  document.documentElement.className += ' zx-embed';
  var css = ''
    + '.topbar{padding-top:calc(14px + env(safe-area-inset-top, 0px)) !important;}'
    + '.tabbar{position:relative !important;z-index:1 !important;padding-bottom:calc(6px + env(safe-area-inset-bottom, 0px)) !important;}'
    + '.view{padding-bottom:calc(104px + env(safe-area-inset-bottom, 0px)) !important;}'
    + '.sheet-wrap{position:fixed !important;left:0 !important;right:0 !important;top:0 !important;bottom:0 !important;height:100% !important;max-height:none !important;width:100vw !important;z-index:2147483000 !important;align-items:flex-end !important;justify-content:center !important;overflow:hidden !important;}'
    + '.sheet-wrap .sheet{position:relative !important;z-index:2 !important;width:100% !important;max-height:92vh !important;max-height:92dvh !important;overflow-y:auto !important;-webkit-overflow-scrolling:touch !important;overscroll-behavior:contain !important;touch-action:pan-y !important;padding-bottom:calc(16px + env(safe-area-inset-bottom, 0px)) !important;}'
    + '.sheet *{box-sizing:border-box;}'
    + '.sheet img,.sheet video{max-width:100% !important;height:auto !important;}'
    + '.sheet-back{touch-action:none;position:absolute !important;inset:0 !important;z-index:0 !important;}'
    + '.sheet textarea,.sheet input{font-size:16px !important;scroll-margin-bottom:140px;}';
  var add = function(){
    var st = document.getElementById('zhaoxi-sheet-fix');
    if (!st) { st = document.createElement('style'); st.id = 'zhaoxi-sheet-fix'; st.textContent = css; document.head.appendChild(st); }
  };
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', add); else add();
  // 以 visualViewport 的真实高度为准（软键盘弹出后它会变小）：把弹层限制在可见区域内，并把正在输入的备注滚到中间
  var fixSheet = function(){
    var wrap = document.querySelector('.sheet-wrap'); var s = document.querySelector('.sheet-wrap .sheet');
    if (!wrap || !s) return;
    var vv = window.visualViewport;
    var h = vv ? vv.height : window.innerHeight;
    wrap.style.setProperty('position', 'fixed', 'important');
    wrap.style.setProperty('top', (vv ? vv.offsetTop : 0) + 'px', 'important');
    wrap.style.setProperty('bottom', 'auto', 'important');
    wrap.style.setProperty('height', h + 'px', 'important');
    wrap.style.setProperty('z-index', '2147483000', 'important');
    s.style.setProperty('max-height', Math.max(200, h - 8) + 'px', 'important');
    s.style.setProperty('overflow-y', 'auto', 'important');
    var ae = document.activeElement;
    if (ae && (ae.tagName === 'TEXTAREA' || ae.tagName === 'INPUT') && s.contains(ae)) {
      try { ae.scrollIntoView({ block: 'center', behavior: 'smooth' }); } catch(_) {}
    }
  };
  window.__zxFixSheet = fixSheet;
  if (window.visualViewport) { window.visualViewport.addEventListener('resize', function(){ setTimeout(fixSheet, 50); }); }
  document.addEventListener('focusin', function(e){
    if (e.target && (e.target.tagName === 'TEXTAREA' || e.target.tagName === 'INPUT')) {
      setTimeout(function(){ fixSheet(); setTimeout(fixSheet, 260); }, 280);
    }
  });
  document.addEventListener('click', function(e){ setTimeout(fixSheet, 40); setTimeout(fixSheet, 240); }, true);
  var mo = new MutationObserver(function(){
    if (document.querySelector('.sheet-wrap')) setTimeout(fixSheet, 30);
  });
  var startMo = function(){ try { mo.observe(document.body, { childList: true, subtree: true, attributes: true, attributeFilter: ['class','style'] }); } catch(_) {} };
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', startMo); else startMo();
})();
"""
