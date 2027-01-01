package com.zhaoxi.app.ui.screens
import com.zhaoxi.app.ui.components.AnimatedAppDialog

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.zhaoxi.app.sync.FoodStat
import com.zhaoxi.app.sync.CloudAuth
import com.zhaoxi.app.ui.AppLang
import com.zhaoxi.app.ui.components.Text
import com.zhaoxi.app.ui.theme.Amber
import com.zhaoxi.app.ui.theme.AmberSoft
import com.zhaoxi.app.ui.theme.CardWhite
import com.zhaoxi.app.ui.theme.Coral
import com.zhaoxi.app.ui.theme.CoralSoft
import com.zhaoxi.app.ui.theme.Display
import com.zhaoxi.app.ui.theme.Ink
import com.zhaoxi.app.ui.theme.InkFaint
import com.zhaoxi.app.ui.theme.InkSoft
import com.zhaoxi.app.ui.theme.InkSolid
import com.zhaoxi.app.ui.theme.Lime
import com.zhaoxi.app.ui.theme.Line
import com.zhaoxi.app.ui.theme.Paper
import com.zhaoxi.app.ui.theme.PaperDeep
import com.zhaoxi.app.ui.theme.Sans
import com.zhaoxi.app.ui.theme.Teal
import com.zhaoxi.app.ui.theme.TealSoft
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.random.Random

private val LOCAL_DISHES = listOf(
    "番茄炒蛋盖饭", "麻辣烫", "兰州拉面", "黄焖鸡米饭", "沙县小吃", "猪脚饭", "麻辣香锅", "酸菜鱼",
    "饺子", "重庆小面", "煲仔饭", "卤肉饭", "日式咖喱饭", "寿司", "汉堡薯条", "披萨", "麻辣拌", "米线",
    "手抓饼加蛋", "轻食沙拉", "小炒肉盖饭", "螺蛳粉", "部队锅", "烤鱼", "粥配小菜", "牛肉面", "盖浇面", "家常炒菜"
)
private val DISH_EMOJI = listOf("🍚", "🍜", "🍲", "🍛", "🥟", "🍱", "🍔", "🍕", "🥗", "🍣", "🌶️", "🍳", "🥘", "🍝")

private fun foodPrefs(ctx: Context) = ctx.applicationContext.getSharedPreferences("zhaoxi_food", Context.MODE_PRIVATE)

private fun loadWishlist(ctx: Context): List<String> = runCatching {
    val a = JSONArray(foodPrefs(ctx).getString("wishlist", "[]"))
    (0 until a.length()).mapNotNull { a.optString(it, "").takeIf { s -> s.isNotBlank() } }
}.getOrDefault(emptyList())

private fun saveWishlist(ctx: Context, list: List<String>) {
    foodPrefs(ctx).edit().putString("wishlist", JSONArray(list.distinct().take(50)).toString()).apply()
}

/** v2.11：今晚吃什么 —— 随机抽一道 + 我的想吃清单 + 云端大家抽过 / 吃过的菜与集体评分 + 可选高德附近餐厅。 */
@Composable
fun DinnerTonightCard(modifier: Modifier = Modifier, compact: Boolean = false) {
    var open by remember { mutableStateOf(false) }
    if (compact) {
        Column(
            modifier.fillMaxWidth().heightIn(min = 96.dp).clip(RoundedCornerShape(20.dp)).background(CardWhite)
                .border(1.dp, Line.copy(alpha = 0.8f), RoundedCornerShape(20.dp))
                .clickable { open = true }.padding(11.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("🍜", fontFamily = Sans, fontSize = 18.sp)
                Spacer(Modifier.width(5.dp))
                Text(AppLang.t("今晚吃什么", "Dinner"), fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(5.dp))
            Text(AppLang.t("随机抽 · 附近性价比", "Draw & nearby deals"), fontFamily = Sans, fontSize = 9.5.sp, color = InkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(6.dp))
            Box(Modifier.clip(RoundedCornerShape(50)).background(InkSolid).padding(horizontal = 9.dp, vertical = 4.dp)) {
                Text(AppLang.t("抽一道", "Draw"), fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Lime)
            }
        }
    } else {
        Row(
            modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(CardWhite).border(1.dp, Line.copy(alpha = 0.8f), RoundedCornerShape(22.dp))
                .clickable { open = true }.padding(horizontal = 13.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(38.dp).clip(RoundedCornerShape(13.dp)).background(AmberSoft), contentAlignment = Alignment.Center) {
                Text("🍜", fontFamily = Sans, fontSize = 19.sp)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(AppLang.t("今晚吃什么", "What's for dinner?"), fontFamily = Sans, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                Text(AppLang.t("选择困难时抽一道 · 附近性价比餐厅", "Draw one · nearby deals"), fontFamily = Sans, fontSize = 10.sp, color = InkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Box(Modifier.clip(RoundedCornerShape(50)).background(InkSolid).padding(horizontal = 11.dp, vertical = 6.dp)) {
                Text(AppLang.t("抽一道", "Draw"), fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Lime)
            }
        }
    }
    if (open) FoodPickerDialog(onClose = { open = false })
}

@Composable
private fun FoodPickerDialog(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var wishlist by remember { mutableStateOf(loadWishlist(ctx)) }
    var community by remember { mutableStateOf<List<FoodStat>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }
    var current by remember { mutableStateOf<String?>(null) }
    var myScore by remember { mutableIntStateOf(5) }
    var input by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    var amapKey by remember { mutableStateOf(foodPrefs(ctx).getString("amap_key", "").orEmpty()) }
    var amapCity by remember { mutableStateOf(foodPrefs(ctx).getString("amap_city", "").orEmpty()) }
    var amapPois by remember { mutableStateOf<List<String>>(emptyList()) }
    var amapBusy by remember { mutableStateOf(false) }
    var amapMsg by remember { mutableStateOf("") }
    var amapDetails by remember { mutableStateOf<List<String>>(emptyList()) }
    var showAmapGuide by remember { mutableStateOf(false) }

    fun refreshCloud() {
        loading = true; error = ""
        scope.launch {
            try {
                community = CloudAuth.foodBoard(ctx)
            } catch (e: Exception) { error = e.message ?: "加载失败" }
            loading = false
        }
    }
    LaunchedEffect(Unit) { refreshCloud() }

    fun candidates(): List<String> =
        (LOCAL_DISHES + wishlist + community.map { it.dish } + amapPois).map { it.trim() }.filter { it.isNotBlank() }.distinct()

    fun draw() {
        val pool = candidates()
        if (pool.isEmpty()) return
        val picked = pool[Random.nextInt(pool.size)]
        current = picked
        myScore = 5
        msg = ""
    }
    fun submitCurrent(score: Int) {
        val dish = current ?: return
        if (!CloudAuth.hasSession(ctx)) { msg = AppLang.t("登录朝夕账号后可上传并共享给大家（本地仍可使用）", "Sign in to share it with everyone (works locally without an account)"); return }
        scope.launch {
            val ok = CloudAuth.submitFood(ctx, dish, score)
            msg = if (ok) AppLang.t("已上传：$dish · 评分 $score 星，感谢分享！", "Shared: $dish · $score★ — thanks!") else AppLang.t("上传失败，稍后再试（本地仍保留）", "Upload failed — try again later (kept locally)")
            if (ok) refreshCloud()
        }
    }
    fun addWish(raw: String) {
        val d = raw.trim().filter { !it.isISOControl() }.replace(Regex("[<>{}]"), "").take(24)
        if (d.isBlank()) return
        val next = (wishlist + d).distinct().take(50)
        wishlist = next; saveWishlist(ctx, next); input = ""
        current = d; myScore = 5
        if (CloudAuth.hasSession(ctx)) {
            scope.launch {
                val ok = CloudAuth.submitFood(ctx, d, 5)
                msg = if (ok) AppLang.t("已把「$d」加入想吃清单并同步到云端", "Added “$d” to your wishlist and synced") else AppLang.t("已加入本地想吃清单", "Added to local wishlist")
                if (ok) refreshCloud()
            }
        } else msg = AppLang.t("已加入本地想吃清单", "Added to local wishlist")
    }
    fun fetchAmap() {
        val key = amapKey.trim()
        if (key.isBlank()) { amapMsg = AppLang.t("请先填高德 Web 服务 Key（在高德开放平台申请）", "Enter an AMap Web Service key first"); return }
        if (amapCity.isBlank()) { amapMsg = AppLang.t("请填写城市名称", "Enter city name"); return }
        foodPrefs(ctx).edit().putString("amap_key", key).putString("amap_city", amapCity.trim()).apply()
        amapBusy = true; amapMsg = ""
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val kw = URLEncoder.encode("餐厅", "UTF-8"); val city = URLEncoder.encode(amapCity.trim(), "UTF-8"); val k = URLEncoder.encode(key, "UTF-8")
                    val conn = (URL("https://restapi.amap.com/v3/place/text?keywords=$kw&types=050000&city=$city&offset=12&page=1&key=$k").openConnection() as HttpURLConnection).apply {
                        connectTimeout = 8000; readTimeout = 8000
                    }
                    val text = conn.inputStream.bufferedReader().use { it.readText() }; conn.disconnect()
                    val o = JSONObject(text)
                    if (o.optString("status") != "1") throw IllegalStateException("${o.optString("infocode")} ${o.optString("info")}")
                    val pois = o.optJSONArray("pois") ?: JSONArray()
                    val triples = (0 until pois.length()).mapNotNull { i ->
                        val p = pois.optJSONObject(i) ?: return@mapNotNull null
                        val name = p.optString("name", "").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                        val be = p.optJSONObject("biz_ext")
                        val cost = be?.optString("cost")?.toDoubleOrNull() ?: -1.0
                        val rating = be?.optString("rating")?.toDoubleOrNull() ?: -1.0
                        Triple(name, cost, rating)
                    }
                    // 性价比排序：有评分优先看评分，人均更低的排前面；不带价格的排最后。
                    triples.sortedWith(compareByDescending<Triple<String, Double, Double>> { it.third >= 4.2 }.thenBy { if (it.second < 0) 999.0 else it.second }).let { sorted ->
                        Pair(sorted.map { it.first }.distinct().take(12), sorted.take(5).map { (n, c, r) ->
                            buildString { append(n); if (c >= 0) append(" · 人均 ¥${if (c % 1.0 == 0.0) c.toInt().toString() else "%.1f".format(c)}"); if (r >= 0) append(" · ★${"%.1f".format(r)}") }
                        })
                    }
                }.getOrElse {
                    val m = it.message.orEmpty()
                    val hint = when {
                        "10001" in m -> "Key 无效或平台选错（10001）：Key 的服务平台必须是 Web服务。"
                        "10003" in m || "10044" in m -> "今日免费额度已用完（${m.take(8)}），明天重置。"
                        "10002" in m -> "IP 白名单拦截（10002）：回控制台清空 IP 白名单。"
                        else -> m.take(50).ifBlank { "网络异常" }
                    }
                    Pair(emptyList(), listOf("高德返回错误：$hint（点下方教程对照解决）"))
                }
            }
            amapBusy = false
            amapPois = res.first
            amapDetails = res.second.filter { !it.startsWith("高德返回错误") }
            amapMsg = if (amapDetails.isNotEmpty()) AppLang.t("找到 ${res.first.size} 家，下面按性价比整理：", "Found ${res.first.size} places, sorted by value:")
            else res.second.firstOrNull().orEmpty()
        }
    }

    AnimatedAppDialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(Paper)) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(40.dp).clip(CircleShape).background(CardWhite).border(1.dp, Line, CircleShape).clickable(onClick = onClose), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.ArrowBack, AppLang.t("返回", "Back"), tint = Ink, modifier = Modifier.size(20.dp))
                    }
                    Spacer(Modifier.width(11.dp))
                    Column(Modifier.weight(1f)) {
                        Text(AppLang.t("今晚吃什么", "What's for dinner?"), fontFamily = Display, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Ink)
                        Text(AppLang.t("随机抽一道；想吃 / 吃过的菜可上传，大家评分越高越靠前", "Draw a random dish; wishlist & ratings sync to the community board"), fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft)
                    }
                }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                    // 抽取结果
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(CardWhite).border(1.dp, Line.copy(alpha = 0.8f), RoundedCornerShape(26.dp)).padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(DISH_EMOJI[(current?.hashCode() ?: 0).and(0x7fffffff) % DISH_EMOJI.size], fontFamily = Sans, fontSize = 46.sp)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            current ?: AppLang.t("点下方按钮，替你选一道", "Tap below and let fate decide"),
                            fontFamily = Display, fontSize = 25.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold, color = Ink, textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(Modifier.clip(RoundedCornerShape(50)).background(InkSolid).clickable { draw() }.padding(horizontal = 22.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Refresh, null, tint = Lime, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(AppLang.t("抽一道 / 换一个", "Draw / Another"), fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                        if (current != null) {
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box(Modifier.clip(RoundedCornerShape(50)).background(TealSoft).clickable {
                                    val kw = URLEncoder.encode(current ?: "", "UTF-8")
                                    ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://uri.amap.com/search?keyword=$kw")))
                                }.padding(horizontal = 12.dp, vertical = 7.dp)) {
                                    Text("🧭 地图导航去这家", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.TealStrong)
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Text(AppLang.t("吃这个？给它打个分（上传后大家都能看到平均分）", "Rate it — everyone sees the average once shared"), fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft, textAlign = TextAlign.Center)
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                (1..5).forEach { n ->
                                    val on = n <= myScore
                                    Box(
                                        Modifier.size(34.dp).clip(CircleShape).background(if (on) AmberSoft else PaperDeep)
                                            .border(1.dp, if (on) Amber else Line, CircleShape)
                                            .clickable { myScore = n; submitCurrent(n) },
                                        contentAlignment = Alignment.Center
                                    ) { Text("★", fontFamily = Sans, fontSize = 16.sp, color = if (on) Amber else InkFaint) }
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(AppLang.t("点星星即上传本次评分（$myScore 星）", "Tap a star to share your $myScore-star rating"), fontFamily = Sans, fontSize = 9.5.sp, color = InkFaint)
                        }
                        if (msg.isNotBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Text(msg, fontFamily = Sans, fontSize = 11.sp, color = Teal, textAlign = TextAlign.Center)
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    // 想吃清单
                    Text(AppLang.t("我想吃的", "My wishlist"), fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        OutlinedTextField(
                            value = input, onValueChange = { input = it.filter { c -> !c.isISOControl() }.take(24) }, singleLine = true,
                            placeholder = { Text(AppLang.t("输入菜名，如 酸菜鱼", "Dish name, e.g. fish stew"), fontFamily = Sans, fontSize = 12.sp, color = InkFaint) },
                            textStyle = androidx.compose.ui.text.TextStyle(fontFamily = Sans, fontSize = 13.sp, color = Ink),
                            shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f),
                            colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = com.zhaoxi.app.ui.theme.Ink, unfocusedTextColor = com.zhaoxi.app.ui.theme.Ink, focusedBorderColor = Teal, unfocusedBorderColor = Line, focusedContainerColor = CardWhite, unfocusedContainerColor = CardWhite, cursorColor = Teal)
                        )
                        Box(Modifier.clip(RoundedCornerShape(14.dp)).background(com.zhaoxi.app.ui.theme.TealBtn).clickable { addWish(input) }.padding(horizontal = 14.dp, vertical = 12.dp)) {
                            Text(AppLang.t("添加", "Add"), fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                    if (wishlist.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            wishlist.forEach { d ->
                                Row(
                                    Modifier.clip(RoundedCornerShape(50)).background(AmberSoft).clickable { current = d; myScore = 5 }.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(d, fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Ink)
                                    Spacer(Modifier.width(4.dp))
                                    Box(Modifier.size(16.dp).clip(CircleShape).background(CardWhite).clickable {
                                        val next = wishlist - d; wishlist = next; saveWishlist(ctx, next)
                                    }, contentAlignment = Alignment.Center) { Text("×", fontFamily = Sans, fontSize = 9.sp, color = InkSoft) }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    // 大家抽过 / 吃过的菜（云端）
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(AppLang.t("大家抽过的菜 · 集体评分", "Community picks · average rating"), fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                        Spacer(Modifier.weight(1f))
                        Text(AppLang.t("刷新", "Refresh"), fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Teal, modifier = Modifier.clip(RoundedCornerShape(50)).clickable { refreshCloud() }.padding(horizontal = 8.dp, vertical = 4.dp))
                    }
                    Spacer(Modifier.height(6.dp))
                    if (loading) Text(AppLang.t("正在看大家吃了什么…", "Loading community picks…"), fontFamily = Sans, fontSize = 11.sp, color = InkSoft)
                    else if (error.isNotBlank()) Text(AppLang.t("云端加载失败：$error（不影响本地抽取）", "Cloud failed: $error (local draw still works)"), fontFamily = Sans, fontSize = 11.sp, color = InkSoft)
                    else if (community.isEmpty()) Text(AppLang.t("还没有人上传，来做第一个分享的人吧。", "Nobody has shared yet — be the first!"), fontFamily = Sans, fontSize = 11.sp, color = InkSoft)
                    else Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        community.forEach { st ->
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp)).background(CardWhite).border(1.dp, Line.copy(alpha = 0.75f), RoundedCornerShape(15.dp))
                                    .clickable { current = st.dish; myScore = 5 }.padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(st.dish, fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("★ %.1f".format(st.avg), fontFamily = Display, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Amber)
                                Spacer(Modifier.width(6.dp))
                                Text(AppLang.t("${st.count} 人", "${st.count} votes"), fontFamily = Sans, fontSize = 9.5.sp, color = InkSoft)
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    // 可选高德附近餐厅
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CardWhite).border(1.dp, Line.copy(alpha = 0.8f), RoundedCornerShape(20.dp)).padding(13.dp)) {
                        Text(AppLang.t("附近餐厅推荐（可选 · 高德 API）", "Nearby restaurants (optional · AMap API)"), fontFamily = Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                        Spacer(Modifier.height(4.dp))
                        Text(AppLang.t("填入高德开放平台的 Web 服务 Key 与城市，按附近餐厅随机抽；Key 只存本机。", "Paste an AMap Web Service key + city to draw from nearby restaurants; the key stays on-device."), fontFamily = Sans, fontSize = 10.sp, lineHeight = 15.sp, color = InkSoft)
                        Spacer(Modifier.height(6.dp))
                        Box(Modifier.clip(RoundedCornerShape(50)).background(AmberSoft).clickable { showAmapGuide = true }.padding(horizontal = 10.dp, vertical = 6.dp)) {
                            Text("📖 不知道 API / Key 是什么？5 步手把手申请", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(
                                value = amapCity, onValueChange = { amapCity = it.take(12) }, singleLine = true,
                                placeholder = { Text(AppLang.t("城市", "City"), fontFamily = Sans, fontSize = 11.sp, color = InkFaint) },
                                textStyle = androidx.compose.ui.text.TextStyle(fontFamily = Sans, fontSize = 12.sp, color = Ink),
                                shape = RoundedCornerShape(12.dp), modifier = Modifier.width(88.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = com.zhaoxi.app.ui.theme.Ink, unfocusedTextColor = com.zhaoxi.app.ui.theme.Ink, focusedBorderColor = Teal, unfocusedBorderColor = Line, focusedContainerColor = Paper, unfocusedContainerColor = Paper, cursorColor = Teal)
                            )
                            OutlinedTextField(
                                value = amapKey, onValueChange = { amapKey = it.trim().take(64) }, singleLine = true,
                                placeholder = { Text("AMap Web Key", fontFamily = Sans, fontSize = 11.sp, color = InkFaint) },
                                textStyle = androidx.compose.ui.text.TextStyle(fontFamily = Sans, fontSize = 12.sp, color = Ink),
                                shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f),
                                colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = com.zhaoxi.app.ui.theme.Ink, unfocusedTextColor = com.zhaoxi.app.ui.theme.Ink, focusedBorderColor = Teal, unfocusedBorderColor = Line, focusedContainerColor = Paper, unfocusedContainerColor = Paper, cursorColor = Teal)
                            )
                        }
                        Spacer(Modifier.height(7.dp))
                        Box(Modifier.clip(RoundedCornerShape(50)).background(if (amapBusy) PaperDeep else InkSolid).clickable(enabled = !amapBusy) { fetchAmap() }.padding(horizontal = 14.dp, vertical = 8.dp)) {
                            Text(if (amapBusy) AppLang.t("查询中…", "Searching…") else AppLang.t("查附近餐厅", "Search nearby"), fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = if (amapBusy) InkFaint else Lime)
                        }
                        if (amapMsg.isNotBlank()) { Spacer(Modifier.height(6.dp)); Text(amapMsg, fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft) }
                        if (amapDetails.isNotEmpty()) {
                            Spacer(Modifier.height(6.dp))
                            amapDetails.forEach { d ->
                                Text("· $d", fontFamily = Sans, fontSize = 11.sp, lineHeight = 17.sp, color = Ink, modifier = Modifier.clickable { current = d.substringBefore(" ·"); myScore = 5 })
                            }
                        } else if (amapPois.isNotEmpty()) {
                            Spacer(Modifier.height(6.dp))
                            Text(amapPois.take(6).joinToString(" · "), fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 16.sp, color = Ink)
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
    if (showAmapGuide) {
        AmapGuideDialog(onClose = { showAmapGuide = false }, onKeySaved = { newKey -> amapKey = newKey })
    }
}
