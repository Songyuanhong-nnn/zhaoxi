package com.zhaoxi.app.ui.screens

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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.EventNote
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import com.zhaoxi.app.ui.components.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhaoxi.app.ai.AiClient
import com.zhaoxi.app.ai.AiConfig
import com.zhaoxi.app.ai.AiConfigStore
import com.zhaoxi.app.ai.AiMode
import com.zhaoxi.app.data.TaskItem
import com.zhaoxi.app.ui.components.CircleIconButton
import com.zhaoxi.app.ui.components.SheetHandle
import com.zhaoxi.app.ui.theme.CardWhite
import com.zhaoxi.app.ui.theme.Coral
import com.zhaoxi.app.ui.theme.CoralSoft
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
import kotlinx.coroutines.launch
import com.zhaoxi.app.ui.theme.InkSolid

fun aiModeIcon(mode: AiMode) = when (mode) {
    AiMode.BREAKDOWN -> Icons.Rounded.AutoAwesome
    AiMode.TEACH -> Icons.Rounded.School
    AiMode.PLAN -> Icons.Rounded.EventNote
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiConfigSheet(
    onDismiss: () -> Unit,
    onSaved: (AiConfig) -> Unit,
    onCleared: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val initial = remember { AiConfigStore.load(context) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Paper,
        shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp),
        dragHandle = { SheetHandle() }
    ) {
        AiConfigPanel(
            initial = initial,
            onCancel = onDismiss,
            onSaved = { cfg ->
                AiConfigStore.save(context, cfg)
                onSaved(cfg)
                onDismiss()
            },
            onCleared = onCleared?.let {
                {
                    AiConfigStore.clear(context)
                    it()
                    onDismiss()
                }
            }
        )
    }
}

@Composable
fun AiConfigPanel(
    initial: AiConfig,
    onCancel: () -> Unit,
    onSaved: (AiConfig) -> Unit,
    onCleared: (() -> Unit)? = null
) {
    var baseUrl by remember(initial.baseUrl, initial.apiKey, initial.model) { mutableStateOf(initial.baseUrl) }
    var apiKey by remember(initial.baseUrl, initial.apiKey, initial.model) { mutableStateOf(initial.apiKey) }
    var model by remember(initial.baseUrl, initial.apiKey, initial.model) { mutableStateOf(initial.model) }
    var error by remember { mutableStateOf<String?>(null) }
    var testing by remember { mutableStateOf(false) }
    var testMessage by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    val scope = rememberCoroutineScope()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .navigationBarsPadding()
            .padding(start = 22.dp, end = 22.dp, bottom = 22.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier.size(40.dp).clip(RoundedCornerShape(14.dp)).background(VioletSoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.AutoAwesome, null, tint = Violet, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("AI Agent 配置", fontFamily = Sans, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Ink)
                Text("兼容 OpenAI Chat Completions 协议的 API", fontFamily = Sans, fontSize = 11.5.sp, color = InkSoft)
            }
            CircleIconButton(Icons.Rounded.Close, "关闭", onCancel, size = 36.dp)
        }
        Spacer(Modifier.height(14.dp))
        Text(
            "配置后，可在任意事项详情里使用「详细拆解 / 作业教学 / 设计计划」。API Key 只保存在本机，不会写入导出备份；只有点击 AI 功能时才会向填写的地址发送该项事项内容。",
            fontFamily = Sans, fontSize = 11.5.sp, lineHeight = 18.sp, color = InkSoft
        )
        // 常用服务商：一键填好 Base URL 与默认模型，减少"配不起来"
        Spacer(Modifier.height(12.dp))
        Text("常用服务商（点一下自动填入地址与模型）", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = InkSoft)
        Spacer(Modifier.height(7.dp))
        val presets = listOf(
            Triple("DeepSeek", "https://api.deepseek.com/v1", "deepseek-chat"),
            Triple("通义千问", "https://dashscope.aliyuncs.com/compatible-mode/v1", "qwen-vl-max"),
            Triple("智谱 GLM", "https://open.bigmodel.cn/api/paas/v4", "glm-4v-flash"),
            Triple("硅基流动", "https://api.siliconflow.cn/v1", "Qwen/Qwen2.5-VL-72B-Instruct"),
            Triple("Moonshot", "https://api.moonshot.cn/v1", "moonshot-v1-8k"),
            Triple("OpenAI", "https://api.openai.com/v1", "gpt-4o-mini")
        )
        presets.chunked(3).forEach { rowItems ->
            Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                rowItems.forEach { (name, url, m) ->
                    val on = baseUrl == url
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                            .background(if (on) InkSolid else PaperDeep)
                            .clickable { baseUrl = url; model = m }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(name, fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (on) Lime else Ink)
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        // 设置教学（折叠式 4 步）
        var guideOpen by remember { mutableStateOf(baseUrl.isBlank()) }
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(PaperDeep.copy(alpha = 0.65f))
                .clickable { guideOpen = !guideOpen }.padding(horizontal = 13.dp, vertical = 11.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Info, null, tint = Violet, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(7.dp))
                Text("API 设置教学 · 4 步配好（含 OCR 视觉模型说明）", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
                Text(if (guideOpen) "收起" else "展开", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Violet)
            }
            if (guideOpen) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "① 选服务商：在上面点一个，或在服务商控制台复制「兼容 OpenAI 的 Base URL」。\n" +
                    "② 拿 API Key：控制台 → API Keys → 新建，复制以 sk- 开头的整串，只粘贴到本页。\n" +
                    "③ 选模型：文字任务选对话模型即可；要识别课程表 / 准考证，必须选「支持图片输入」的视觉模型（如 qwen-vl-max、glm-4v-flash、gpt-4o-mini、Qwen2.5-VL）。\n" +
                    "④ 点「测试连接」：显示连通后保存。之后在「课表 → 拍照识别」把图片先在本机涂抹掉姓名与考号，再交给模型提取。",
                    fontFamily = Sans, fontSize = 11.sp, lineHeight = 18.sp, color = InkSoft
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "隐私说明：API Key 只存本机 SharedPreferences，不写入导出备份、不上传到任何第三方；只有你主动点「测试 / 拆解 / 识别」时，才会向你自己填写的地址发送对应文字或已脱敏图片；识别结果只保存在本机，可随时删除。",
                    fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 16.sp, color = InkFaint
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Text("API Base URL", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = InkSoft)
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(
            value = baseUrl,
            onValueChange = { baseUrl = it.take(160) },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            singleLine = true,
            colors = aiFieldColors(),
            placeholder = { Text("https://api.openai.com/v1", fontFamily = Sans, fontSize = 13.sp, color = InkFaint) }
        )
        Spacer(Modifier.height(12.dp))
        Text("API Key", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = InkSoft)
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(
            value = apiKey,
            onValueChange = { apiKey = it.take(200) },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            colors = aiFieldColors(),
            placeholder = { Text("sk-...", fontFamily = Sans, fontSize = 13.sp, color = InkFaint) }
        )
        Spacer(Modifier.height(12.dp))
        Text("模型名称", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = InkSoft)
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(
            value = model,
            onValueChange = { model = it.take(60) },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            singleLine = true,
            colors = aiFieldColors(),
            placeholder = { Text("gpt-4o-mini", fontFamily = Sans, fontSize = 13.sp, color = InkFaint) }
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "可填任意兼容服务（OpenAI、DeepSeek、通义千问、Kimi 等）的 Base URL 与模型名；需 HTTPS，本机调试允许 localhost / 10.0.2.2。",
            fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 16.sp, color = InkFaint
        )
        if (error != null) {
            Spacer(Modifier.height(8.dp))
            Text(error!!, fontFamily = Sans, fontSize = 12.sp, color = Coral, fontWeight = FontWeight.Medium)
        }
        testMessage?.let { (ok, msg) ->
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (ok) TealSoft else CoralSoft).padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(if (ok) Teal else Coral))
                Spacer(Modifier.width(7.dp))
                Text(msg, fontFamily = Sans, fontSize = 11.5.sp, lineHeight = 17.sp, color = if (ok) InkSolid else Coral, fontWeight = FontWeight.Medium)
            }
        }
        Spacer(Modifier.height(16.dp))
        if (onCleared != null) {
            Text(
                "清除 AI 配置",
                modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onCleared).padding(horizontal = 4.dp, vertical = 6.dp),
                fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Coral
            )
            Spacer(Modifier.height(8.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(PaperDeep)
                    .clickable(enabled = !testing) {
                        val cfg = AiConfig(baseUrl.trim(), apiKey.trim(), model.trim())
                        when {
                            cfg.baseUrl.isBlank() || cfg.apiKey.isBlank() || cfg.model.isBlank() -> {
                                error = "请完整填写 API Base URL、API Key 与模型名称"
                                testMessage = null
                            }
                            !AiClient.isAllowedBaseUrl(cfg.baseUrl) -> {
                                error = "Base URL 需为 https:// 开头；仅本机调试允许 http://localhost 或 http://10.0.2.2"
                                testMessage = null
                            }
                            else -> {
                                error = null
                                testing = true
                                testMessage = null
                                scope.launch {
                                    val res = AiClient.test(cfg)
                                    testMessage = res.fold(
                                        onSuccess = { true to "连接成功：${it.trim().take(40)}" },
                                        onFailure = { false to "连接失败：${it.message ?: "未知错误"}" }
                                    )
                                    testing = false
                                }
                            }
                        }
                    },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                if (testing) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Ink, strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Rounded.Refresh, null, tint = Ink, modifier = Modifier.size(16.dp))
                }
                Spacer(Modifier.width(5.dp))
                Text(if (testing) "测试中…" else "测试连接", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Ink)
            }
            Row(
                modifier = Modifier
                    .weight(1.15f)
                    .height(52.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(InkSolid)
                    .clickable {
                        val cfg = AiConfig(baseUrl.trim(), apiKey.trim(), model.trim())
                        when {
                            cfg.baseUrl.isBlank() || cfg.apiKey.isBlank() || cfg.model.isBlank() -> error = "请完整填写 API Base URL、API Key 与模型名称"
                            !AiClient.isAllowedBaseUrl(cfg.baseUrl) -> error = "Base URL 需为 https:// 开头；仅本机调试允许 http://localhost 或 http://10.0.2.2"
                            else -> {
                                error = null
                                onSaved(cfg)
                            }
                        }
                    },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(Icons.Rounded.Check, null, tint = Lime, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                Text("保存配置", fontFamily = Sans, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiAssistantSheet(
    task: TaskItem,
    initialMode: AiMode,
    onDismiss: () -> Unit,
    onBanner: (String) -> Unit
) {
    val context = LocalContext.current
    var config by remember { mutableStateOf(AiConfigStore.load(context)) }
    var mode by remember { mutableStateOf(initialMode) }
    var showConfig by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var requestSeq by remember { mutableIntStateOf(0) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    fun run() {
        val cfg = config
        if (!cfg.configured) return
        loading = true
        error = null
        requestSeq++
        scope.launch {
            val res = AiClient.complete(cfg, task, mode)
            res.fold(
                onSuccess = { result = it; error = null },
                onFailure = { error = it.message ?: "请求失败，请稍后再试" }
            )
            loading = false
        }
    }

    LaunchedEffect(mode, config.configured, config.baseUrl, config.apiKey, config.model) {
        if (config.configured) {
            result = null
            run()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Paper,
        shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp),
        dragHandle = { SheetHandle() }
    ) {
        if (showConfig) {
            AiConfigPanel(
                initial = config,
                onCancel = { showConfig = false },
                onSaved = { cfg ->
                    AiConfigStore.save(context, cfg)
                    config = cfg
                    showConfig = false
                    onBanner("AI Agent 已配置：${cfg.model}")
                },
                onCleared = {
                    AiConfigStore.clear(context)
                    config = AiConfig()
                    result = null
                    error = null
                    showConfig = false
                    onBanner("AI 配置已清除")
                }
            )
            return@ModalBottomSheet
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 640.dp)
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(start = 22.dp, end = 22.dp, bottom = 22.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier.size(40.dp).clip(RoundedCornerShape(14.dp)).background(VioletSoft),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.AutoAwesome, null, tint = Violet, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("AI 助手", fontFamily = Sans, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Ink)
                    Text(
                        if (config.configured) "已连接自有 API · ${config.model}（优先用自有额度，不扣云端免费次数）" else "尚未配置 AI Agent（配置后优先用你自己的额度）",
                        fontFamily = Sans, fontSize = 11.sp, color = if (config.configured) Teal else InkSoft
                    )
                }
                CircleIconButton(Icons.Rounded.Settings, "AI 配置", { showConfig = true }, size = 36.dp)
                Spacer(Modifier.width(6.dp))
                CircleIconButton(Icons.Rounded.Close, "关闭", onDismiss, size = 36.dp)
            }
            Spacer(Modifier.height(12.dp))
            Column(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CardWhite).border(1.dp, Line.copy(alpha = 0.8f), RoundedCornerShape(20.dp)).padding(horizontal = 14.dp, vertical = 11.dp)
            ) {
                Text("当前事项", fontFamily = Sans, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp, color = InkFaint)
                Spacer(Modifier.height(3.dp))
                Text(task.title, fontFamily = Sans, fontSize = 14.5.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold, color = Ink)
            }
            Spacer(Modifier.height(12.dp))

            if (!config.configured) {
                Column(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(CardWhite).border(1.dp, Line.copy(alpha = 0.8f), RoundedCornerShape(24.dp)).padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(Modifier.size(56.dp).clip(CircleShape).background(VioletSoft), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.AutoAwesome, null, tint = Violet, modifier = Modifier.size(26.dp))
                    }
                    Spacer(Modifier.height(12.dp))
                    Text("让 AI 帮你把这件事想得更远", fontFamily = Sans, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Ink)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "接入任意兼容 OpenAI Chat Completions 协议的 Agent API，即可使用详细拆解、作业教学与设计计划。Key 只保存在本机。",
                        fontFamily = Sans, fontSize = 12.sp, lineHeight = 19.sp, color = InkSoft, textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(InkSolid).clickable { showConfig = true }.padding(horizontal = 20.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.Settings, null, tint = Lime, modifier = Modifier.size(16.dp))
                        Text("配置 AI Agent", fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AiMode.entries.forEach { m ->
                        val selected = m == mode
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (selected) InkSolid else CardWhite)
                                .border(1.dp, if (selected) InkSolid else Line, RoundedCornerShape(50))
                                .clickable {
                                    mode = m
                                }
                                .padding(horizontal = 13.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(aiModeIcon(m), null, tint = if (selected) Lime else InkSoft, modifier = Modifier.size(15.dp))
                            Text(m.label, fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = if (selected) Color.White else Ink)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(mode.hint, fontFamily = Sans, fontSize = 11.5.sp, color = InkSoft)
                Spacer(Modifier.height(12.dp))

                when {
                    loading -> Column(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(CardWhite).border(1.dp, Line.copy(alpha = 0.8f), RoundedCornerShape(24.dp)).padding(vertical = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(26.dp), color = Violet, strokeWidth = 2.6.dp)
                        Spacer(Modifier.height(12.dp))
                        Text("AI 正在思考「${mode.label}」…", fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = InkSoft)
                        Spacer(Modifier.height(4.dp))
                        Text("通常需要几秒到十几秒", fontFamily = Sans, fontSize = 10.5.sp, color = InkFaint)
                    }
                    error != null -> Column(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(CoralSoft.copy(alpha = 0.7f)).padding(16.dp)
                    ) {
                        Text("这次没有成功", fontFamily = Sans, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.CoralStrong)
                        Spacer(Modifier.height(5.dp))
                        Text(error!!, fontFamily = Sans, fontSize = 12.sp, lineHeight = 19.sp, color = Ink)
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.clip(RoundedCornerShape(50)).background(InkSolid).clickable { run() }.padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Refresh, null, tint = Lime, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("重试", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            }
                            Row(
                                modifier = Modifier.clip(RoundedCornerShape(50)).background(CardWhite).border(1.dp, Line, RoundedCornerShape(50)).clickable { showConfig = true }.padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Settings, null, tint = InkSoft, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("检查配置", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Ink)
                            }
                        }
                    }
                    result != null -> Column(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(CardWhite).border(1.dp, Line.copy(alpha = 0.8f), RoundedCornerShape(24.dp)).padding(16.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(7.dp).clip(CircleShape).background(Teal))
                            Spacer(Modifier.width(6.dp))
                            Text("AI · ${mode.label}", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = InkSoft)
                            Spacer(Modifier.weight(1f))
                            Row(
                                modifier = Modifier.clip(RoundedCornerShape(50)).background(Paper).clickable {
                                    clipboard.setText(AnnotatedString(result!!))
                                    onBanner("已复制 AI 结果到剪贴板")
                                }.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.ContentCopy, null, tint = InkSoft, modifier = Modifier.size(13.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("复制", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Ink)
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(result!!, fontFamily = Sans, fontSize = 13.5.sp, lineHeight = 23.sp, color = Ink)
                    }
                    else -> Spacer(Modifier.height(8.dp))
                }
                if (!loading && result != null) {
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(18.dp)).background(PaperDeep).clickable { run() },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(Icons.Rounded.Refresh, null, tint = Ink, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("按「${mode.label}」重新生成", fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = Ink)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "仅在你点击生成时，这项事项的标题、时间、对象与备注会发送给你配置的 API；不会上传其他本地数据。",
                    fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 16.sp, color = InkFaint
                )
            }
        }
    }
}

@Composable
private fun aiFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Ink,
    unfocusedTextColor = Ink,
    focusedContainerColor = CardWhite,
    unfocusedContainerColor = CardWhite,
    focusedBorderColor = Violet,
    unfocusedBorderColor = Line,
    cursorColor = Violet
)
