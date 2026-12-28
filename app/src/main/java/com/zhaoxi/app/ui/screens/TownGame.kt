package com.zhaoxi.app.ui.screens
import com.zhaoxi.app.ui.components.AnimatedAppDialog

import com.zhaoxi.app.ui.theme.PaperDeep
import com.zhaoxi.app.ui.theme.InkFaint
import com.zhaoxi.app.ui.theme.InkSoft
import com.zhaoxi.app.ui.theme.CardWhite
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.clickable
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material3.Icon
import com.zhaoxi.app.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhaoxi.app.data.Workshop
import com.zhaoxi.app.focus.FocusEngine
import com.zhaoxi.app.town.Person
import com.zhaoxi.app.town.TownAgents
import com.zhaoxi.app.town.spotOf
import com.zhaoxi.app.ui.AppLang
import com.zhaoxi.app.ui.components.PressBox
import com.zhaoxi.app.ui.theme.Coral
import com.zhaoxi.app.ui.theme.OnLime
import com.zhaoxi.app.ui.theme.Display
import com.zhaoxi.app.ui.theme.Ink
import com.zhaoxi.app.ui.theme.Lime
import com.zhaoxi.app.ui.theme.Sans
import com.zhaoxi.app.ui.theme.Teal
import com.zhaoxi.app.ui.theme.TealSoft
import com.zhaoxi.app.ui.theme.Amber
import com.zhaoxi.app.ui.theme.parseHex
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import com.zhaoxi.app.ui.theme.InkSolid

/** 小镇世界尺寸（比 360×240 的取景窗更大，镜头跟随主角）。 */
private const val TOWN_W = TownMapSpec.WIDTH
private const val TOWN_H = TownMapSpec.HEIGHT

/** 生日帽专属 NPC 的实时位置（绕着生日蛋糕缓慢走动，保证热点与绘制一致）。 */
private fun birthdayNpcWorldPos(index: Int, nowMs: Long): Offset {
    val t = nowMs / 1000f
    return Offset(180f + cos(t * 0.75f + index * 2.1f) * 34f, 208f + sin(t * 1.5f + index) * 7f)
}

/** 小镇与室内的可切换场景。 */
enum class TownScene(val zh: String, val en: String) {
    TOWN("朝夕镇", "Zhaoxi Town"),
    WORKSHOP("木工坊", "Carpentry"),
    KILN("陶窑", "Pottery Kiln"),
    WEAVING("织造坊", "Weaving Mill"),
    SHOP("巧工阁", "Gadget Shop"),
    STAR("星象台", "Observatory"),
    CAFE_IN("咖啡馆 · 店内", "Café"),
    CANTEEN_IN("食堂 · 店内", "Canteen")
}

/** 一个可互动点：走到附近后按「互动」触发。 */
data class Hotspot(
    val id: String,
    val x: Float,
    val y: Float,
    val radius: Float,
    val zh: String,
    val en: String
)

/** 小镇游戏状态：提到 RhythmScreen 里，小窗与横屏全屏共享同一个世界。 */
class TownGameState {
    var scene by mutableStateOf(TownScene.TOWN)
    var px by mutableFloatStateOf(236f)
    var py by mutableFloatStateOf(182f)
    var facing by mutableIntStateOf(1)
    var joyX by mutableFloatStateOf(0f)
    var joyY by mutableFloatStateOf(0f)
    var autoTarget by mutableStateOf<Offset?>(null)
    var autoHotspotId by mutableStateOf<String?>(null)
    var toast by mutableStateOf<String?>(null)
    var toastSeq by mutableIntStateOf(0)
    var expanded by mutableStateOf(false)
    var actionRequest by mutableIntStateOf(0)
    var actionHotspotId by mutableStateOf<String?>(null)
    var moving by mutableStateOf(false)
    var tickMs by mutableLongStateOf(0L)
    /** 每约 0.3 秒自增一次，驱动互动提示（居民会走动，最近人选会变）。 */
    var agentPulse by mutableIntStateOf(0)
    var emote by mutableStateOf("")
    var emoteUntil by mutableLongStateOf(0L)
    var trackRunUntil by mutableLongStateOf(0L)
    var trackAngle by mutableFloatStateOf(0f)
    val peerLerp = HashMap<String, Offset>()
    fun jumpTo(x: Float, y: Float) {
        autoTarget = null; autoHotspotId = null
        px = x.coerceIn(14f, TOWN_W - 14f); py = y.coerceIn(46f, TOWN_H - 12f)
        moving = false
    }

    fun say(msg: String) {
        toast = msg
        toastSeq++
    }

    fun enter(target: TownScene) {
        scene = target
        joyX = 0f; joyY = 0f
        autoTarget = null; autoHotspotId = null
        val p = spawnOf(target)
        px = p.x; py = p.y
        facing = 1
    }

    fun spawnOf(s: TownScene): Offset = when (s) {
        TownScene.TOWN -> Offset(236f, 182f)
        TownScene.WORKSHOP, TownScene.KILN, TownScene.WEAVING, TownScene.SHOP, TownScene.STAR,
        TownScene.CAFE_IN, TownScene.CANTEEN_IN -> Offset(180f, 196f)
    }

    /** 让主角自动走到某个点；到底后若带了互动点就触发互动。 */
    fun walkTo(x: Float, y: Float, hotspotId: String? = null) {
        autoTarget = Offset(x, y)
        autoHotspotId = hotspotId
    }

    /** 去木工坊：先走到门口再自动进门。 */
    fun goWorkshop() {
        if (scene == TownScene.WORKSHOP) return
        if (scene != TownScene.TOWN) {
            enter(TownScene.TOWN)
        }
        walkTo(46f, 112f, "door_workshop")
    }
}

private fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

/** 当前档位：每 4 件器物升一档（1..5）。 */
private fun tierOf(owned: Set<String>): Int = (owned.size / 4 + 1).coerceIn(1, 5)

/** 小镇里的固定互动点（不含居民；居民由 agentSpots 动态生成）。 */
private fun townSpots(): List<Hotspot> = TownMapSpec.hotspots

private fun agentSpots(agents: TownAgents): List<Hotspot> =
    agents.people.filter { it.locId != "dorm" }.map { p -> // 回屋睡着的人不再堵在宿舍门口
        Hotspot("agent:" + p.def.id, p.x, p.y, 22f, "和${p.def.zh}聊天", "Talk to ${p.def.en}")
    }

/** 场景内可互动点（与绘制坐标一一对应）。 */
private fun spotsOf(scene: TownScene, tier: Int, owned: Set<String>, running: Boolean, agents: TownAgents, peers: List<com.zhaoxi.app.world.WorldPeer> = emptyList(), birthdays: List<com.zhaoxi.app.data.BirthdayPerson> = emptyList()): List<Hotspot> = when (scene) {
    TownScene.TOWN -> townSpots() + agentSpots(agents) + peers.take(12).mapIndexed { i, pr ->
        Hotspot("peer:$i", pr.x, pr.y, 24f, "和${pr.name}打招呼", "Greet ${pr.name}")
    } + birthdays.take(4).mapIndexed { i, b ->
        val p = birthdayNpcWorldPos(i, System.currentTimeMillis())
        Hotspot("bdayNpc:$i", p.x, p.y, 24f, "祝${b.name}生日快乐", "Wish ${b.name} happy birthday")
    } + (if (birthdays.isNotEmpty()) listOf(Hotspot("birthday_cake", 180f, 202f, 22f, "在生日蛋糕前许愿", "Make a birthday wish")) else emptyList())
    TownScene.WORKSHOP -> listOf(
        Hotspot("workbench", 180f, 124f, 44f, if (running) "看看刨床" else "开工 · 开始专注", if (running) "Watch the bench" else "Start focus"),
        Hotspot("toolwall", 86f, 88f, 30f, "看看工具墙", "Inspect tool wall"),
        Hotspot("lumber", 262f, 92f, 30f, "拿一块边角木料", "Take a wood offcut"),
        Hotspot("back", 180f, 226f, 34f, "回到小镇", "Back to town")
    )
    TownScene.KILN -> listOf(
        Hotspot("kiln", 112f, 116f, 40f, "看看窑火", "Watch the kiln"),
        Hotspot("pottery", 258f, 112f, 34f, "清点陶器", "Count the pottery"),
        Hotspot("clay_pile", 76f, 170f, 26f, "取一团陶土", "Take a lump of clay"),
        Hotspot("back", 180f, 226f, 34f, "回到小镇", "Back to town")
    )
    TownScene.WEAVING -> listOf(
        Hotspot("loom", 118f, 116f, 40f, "看织机", "Watch the loom"),
        Hotspot("dye", 260f, 114f, 34f, "调一调染料", "Mix the dyes"),
        Hotspot("yarn_basket", 86f, 182f, 26f, "拿一团线", "Take a ball of yarn"),
        Hotspot("back", 180f, 226f, 34f, "回到小镇", "Back to town")
    )
    TownScene.SHOP -> listOf(
        Hotspot("shopkeeper", 112f, 116f, 40f, "和老板聊聊", "Talk to the shopkeeper"),
        Hotspot("shelf", 260f, 114f, 34f, "看看器物", "Browse the shelves"),
        Hotspot("drawer", 268f, 96f, 22f, "拉开抽屉拿个小齿轮", "Open the drawer for a gear"),
        Hotspot("back", 180f, 226f, 34f, "回到小镇", "Back to town")
    )
    TownScene.STAR -> listOf(
        Hotspot("telescope", 116f, 116f, 40f, "看星星", "Look through the telescope"),
        Hotspot("chart", 260f, 114f, 34f, "翻星图", "Read the star chart"),
        Hotspot("back", 180f, 226f, 34f, "回到小镇", "Back to town")
    )
    TownScene.CAFE_IN -> listOf(
        Hotspot("cafe_bar", 118f, 120f, 40f, "看菜单点一杯", "Open the menu"),
        Hotspot("cafe_buy_in", 118f, 140f, 22f, "买外带咖啡 · 6 工分", "Buy coffee · 6 coins"),
        Hotspot("cafe_table", 258f, 132f, 34f, "在窗边坐下吃点东西", "Sit and eat something"),
        Hotspot("back", 180f, 226f, 34f, "回到小镇", "Back to town")
    )
    TownScene.CANTEEN_IN -> listOf(
        Hotspot("canteen_window", 118f, 118f, 40f, "看今日菜单打饭", "Open today's menu"),
        Hotspot("canteen_meal", 258f, 126f, 34f, "坐下吃饭", "Sit and eat"),
        Hotspot("canteen_work", 296f, 106f, 26f, "后厨帮工 · 洗盘子赚工分", "Kitchen shift · wash dishes for coins"),
        Hotspot("back", 180f, 226f, 34f, "回到小镇", "Back to town")
    )
}

/** 互动点对应的落脚点（避开家具、池塘与建筑，保证一定能走到）。 */
private fun approachPoint(h: Hotspot): Offset = TownWorldGeometry.approachPoint(h)

private fun nearestSpot(spots: List<Hotspot>, px: Float, py: Float): Hotspot? {
    // v2.3：门 / 公告栏 / 设施永远优先，小区里的居民不会挡住「进宿舍 / 进展坊」
    var best: Hotspot? = null
    var bd = Float.MAX_VALUE
    var bestA: Hotspot? = null
    var bda = Float.MAX_VALUE
    for (s in spots) {
        val dx = s.x - px; val dy = s.y - py
        val d = dx * dx + dy * dy
        val lim = s.radius + 12f
        if (d > lim * lim) continue
        if (s.id.startsWith("agent:")) { if (d < bda) { bda = d; bestA = s } }
        else if (d < bd) { bd = d; best = s }
    }
    return best ?: bestA
}

/** 可站立区域判断：大厅里避让池塘与南排三家店，室内避让大件家具。 */
private fun walkable(scene: TownScene, x: Float, y: Float): Boolean = TownWorldGeometry.walkable(scene, x, y)

private fun pondHit(x: Float, y: Float): Boolean {
    val dx = (x - 72f) / 46f; val dy = (y - 193f) / 28f
    return dx * dx + dy * dy < 1f
}

/** 镜头：取景窗（viewW×viewH 世界单位）对准主角，不出小镇边界。 */
private fun townCamera(px: Float, py: Float, vw: Float, vh: Float): Pair<Float, Float> {
    val cx = if (vw >= TOWN_W) (TOWN_W - vw) / 2f else (px - vw / 2f).coerceIn(0f, TOWN_W - vw)
    val cy = if (vh >= TOWN_H) (TOWN_H - vh) / 2f else (py - vh / 2f).coerceIn(0f, TOWN_H - vh)
    return Pair(cx, cy)
}

private fun periodLabel(minute: Int): String = when {
    minute < 300 -> AppLang.t("深夜", "late night")
    minute < 540 -> AppLang.t("清晨", "early morning")
    minute < 720 -> AppLang.t("上午", "morning")
    minute < 840 -> AppLang.t("中午", "noon")
    minute < 1020 -> AppLang.t("下午", "afternoon")
    minute < 1140 -> AppLang.t("傍晚", "dusk")
    minute < 1380 -> AppLang.t("夜晚", "night")
    else -> AppLang.t("深夜", "late night")
}

/** 小镇皮肤调色板：只换配色，不动布局与碰撞，与网页 town.js 的 SKINS 一一对应。 */
private data class TownPal(
    val grass: Long, val grass2: Long, val road: Long, val roadEdge: Long,
    val plaza: Long, val tile1: Long, val tile2: Long, val rim: Long,
    val water: Long, val water2: Long, val leaf: Long, val leaf2: Long, val leaf3: Long, val trunk: Long
)

private fun townPal(skin: String): TownPal = when (skin) {
    "sakura" -> TownPal(0xFFBFDCA6, 0xFFCBE6B6, 0xFFF0DFC4, 0xFFDCC7A6, 0xFFE8D5C8, 0xFFF2E2D8, 0xFFE6D2C6, 0xFFD2B8AA, 0xFF6FC0DE, 0xFFA9D6AE, 0xFFE88AAE, 0xFFF4A8C4, 0xFFFFC3D6, 0xFF8A5F4A)
    "dusk" -> TownPal(0xFF6E9E72, 0xFF78A97D, 0xFFCBB48C, 0xFFB29A74, 0xFFC0A98A, 0xFFCDB996, 0xFFBFA982, 0xFFA98F6C, 0xFF4E8FAE, 0xFF7FAF86, 0xFF2F6B45, 0xFF3D7C52, 0xFF4E8F5E, 0xFF5B3E2C)
    "snow" -> TownPal(0xFFDCE7EC, 0xFFE6EFF3, 0xFFD8D2C6, 0xFFBEB6A8, 0xFFD2CEC4, 0xFFDDD9D0, 0xFFCFCAC0, 0xFFB9B3A6, 0xFF8FC4DC, 0xFFCBDDE4, 0xFF5E7F72, 0xFF729284, 0xFFDCE9EE, 0xFF6B5342)
    else -> TownPal(0xFF86C365, 0xFF8FCC6E, 0xFFE6D3A3, 0xFFD3BE8A, 0xFFDCCFA8, 0xFFE6D9B8, 0xFFD9CBA4, 0xFFC9B685, 0xFF58B7DA, 0xFF9FD08E, 0xFF3F8F4A, 0xFF57A85E, 0xFF6BBB6E, 0xFF7A5230)
}

/** 场景主界面：小窗嵌入与横屏全屏共用。 */
@Composable
fun TownGame(
    state: TownGameState,
    agents: TownAgents,
    owned: Set<String>,
    coins: Int,
    running: Boolean,
    paused: Boolean,
    progress: Float,
    enforced: Boolean,
    onRequestStart: () -> Unit,
    onChat: (String) -> Unit,
    onFish: () -> Unit = {},
    onBuyCoffee: () -> Unit = {},
    onBuyMeal: () -> Unit = {},
    onAffinityChanged: () -> Unit = {},
    onLife: (String) -> Unit = {},
    onOpenArcade: () -> Unit = {},
    peers: List<com.zhaoxi.app.world.WorldPeer> = emptyList(),
    modifier: Modifier = Modifier,
    landscape: Boolean = false,
    skin: String = "meadow",
    spendCoins: (Int) -> Boolean = { false },
    addCoins: (Int) -> Unit = {},
    onOpenTrip: () -> Unit = {},
    onOpenOnline: () -> Unit = {},
    onlineLabel: String = ""
) {
    val tier = tierOf(owned)
    val wetCtx = androidx.compose.ui.platform.LocalContext.current
    val todayTheme = remember { com.zhaoxi.app.data.TownFestival.themeFor(java.time.LocalDate.now()) }
    val farmStore = remember { com.zhaoxi.app.data.TownFarmStore(wetCtx) }
    var liveFarm by remember { mutableStateOf(farmStore.state.plots) }
    LaunchedEffect(Unit) {
        while (true) { kotlinx.coroutines.delay(1000); farmStore.tick(); liveFarm = farmStore.state.plots }
    }
    var calTick by remember { mutableIntStateOf(0) }
    val calLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { calTick++ }
    var birthdayAll by remember { mutableStateOf<List<com.zhaoxi.app.data.BirthdayPerson>>(emptyList()) }
    var birthdayPreview by remember { mutableStateOf<com.zhaoxi.app.data.BirthdayPerson?>(null) }
    LaunchedEffect(calTick) {
        while (true) {
            birthdayAll = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                com.zhaoxi.app.data.DeviceCalendar.birthdaysWithin(wetCtx, 60)
            }
            kotlinx.coroutines.delay(12_000)
        }
    }
    val todayIsoStr = java.time.LocalDate.now().toString()
    val todayB = remember(birthdayAll, todayIsoStr) { birthdayAll.filter { it.date == todayIsoStr } }
    val activeBdays = birthdayPreview?.let { listOf(it) } ?: todayB
    val pulse = state.agentPulse
    val visualPeers = peers.map { pr ->
        val k = pr.id.ifBlank { pr.name }
        val cur = state.peerLerp[k] ?: Offset(pr.x, pr.y)
        val nx = cur.x + (pr.x - cur.x) * 0.2f; val ny = cur.y + (pr.y - cur.y) * 0.2f
        state.peerLerp[k] = Offset(nx, ny)
        pr.copy(x = nx, y = ny)
    }
    val spots = remember(pulse, state.scene, tier, running, owned, peers, activeBdays) { spotsOf(state.scene, tier, owned, running, agents, peers, activeBdays) }
    val minuteNow = agents.minuteOfDay(System.currentTimeMillis())

    // 每帧驱动：摇杆 / 自动寻路 / 居民模拟
    LaunchedEffect(state.scene, landscape) {
        var last = 0L
        var lastPulse = 0L
        while (true) {
            withFrameNanos { now ->
                if (last == 0L) last = now
                val dt = ((now - last) / 1_000_000_000f).coerceIn(0f, 0.05f)
                last = now
                // 帧时间只用于动画；居民日程与气泡过期用真实时钟（epoch 毫秒）
                state.tickMs = now / 1_000_000L
                val wallMs = System.currentTimeMillis()
                if (state.emoteUntil > 0L && wallMs > state.emoteUntil) state.emote = ""
                if (wallMs < state.trackRunUntil && state.scene == TownScene.TOWN) {
                    state.trackAngle += dt * 2.7f
                    state.px = 636f + cos(state.trackAngle) * 50f
                    state.py = 170f + sin(state.trackAngle) * 24f
                    state.moving = true
                    agents.tick(wallMs, state.px, state.py, false, running)
                    return@withFrameNanos
                }
                val speed = 92f
                var vx = state.joyX * speed
                var vy = state.joyY * speed
                state.autoTarget?.let { t ->
                    if (state.joyX != 0f || state.joyY != 0f) {
                        state.autoTarget = null
                        state.autoHotspotId = null
                    } else {
                        val dx = t.x - state.px
                        val dy = t.y - state.py
                        val dist = sqrt(dx * dx + dy * dy)
                        if (dist < 2.2f) {
                            state.autoTarget = null
                            val hid = state.autoHotspotId
                            state.autoHotspotId = null
                            if (hid != null) {
                                state.actionHotspotId = hid
                                state.actionRequest++
                            }
                            vx = 0f; vy = 0f
                        } else {
                            vx = dx / dist * speed
                            vy = dy / dist * speed
                        }
                    }
                }
                state.moving = vx != 0f || vy != 0f
                if (vx != 0f) state.facing = if (vx > 0f) 1 else -1
                val nx = state.px + vx * dt
                val ny = state.py + vy * dt
                if (walkable(state.scene, nx, state.py)) state.px = nx
                if (walkable(state.scene, state.px, ny)) state.py = ny
                // 居民按真实时钟生活：日程 → 行走 → 偶遇聊天 → 气泡
                agents.tick(wallMs, state.px, state.py, state.scene != TownScene.TOWN, running)
                if (now - lastPulse > 280_000_000L) {
                    lastPulse = now
                    if (state.scene == TownScene.TOWN) state.agentPulse++
                }
            }
        }
    }
    // 吃掉过期提示：每次 say() 重新计时
    LaunchedEffect(state.toastSeq) {
        if (state.toastSeq == 0) return@LaunchedEffect
        kotlinx.coroutines.delay(3200)
        state.toast = null
    }

    val near = nearestSpot(spots, state.px, state.py)
    var noticeOpen by remember { mutableStateOf(false) }
    var farmDialogMode by remember { mutableStateOf<String?>(null) }
    var farmDialogPlot by remember { mutableIntStateOf(0) }
    var ringOpen by remember { mutableStateOf(false) }
    var stationOpen by remember { mutableStateOf(false) }
    var localNpcOpen by remember { mutableStateOf<LocalNpcSpec?>(null) }
    var birthdayCheer by remember { mutableStateOf<com.zhaoxi.app.data.BirthdayPerson?>(null) }
    var wideView by remember { mutableStateOf(false) }
    val cdPrefs = remember { wetCtx.getSharedPreferences("zhaoxi_town_cd", Context.MODE_PRIVATE) }
    fun cooldownLeft(key: String, cdMs: Long): Long = (cdMs - (System.currentTimeMillis() - cdPrefs.getLong(key, 0L))).coerceAtLeast(0L)
    fun gather(key: String, cdMs: Long, itemId: String?, qty: Int, text: String, bonus: Int = 0) {
        val left = cooldownLeft(key, cdMs)
        if (left > 0L) { state.say(AppLang.t("刚采收过，约 ${(left + 59999L) / 60000L} 分钟后再来", "Ready again in ${(left + 59999L) / 60000L} min")); return }
        cdPrefs.edit().putLong(key, System.currentTimeMillis()).apply()
        if (itemId != null) { agents.addItem(itemId, qty); onAffinityChanged() }
        if (bonus > 0) addCoins(bonus)
        state.say(text)
        com.zhaoxi.app.audio.Sfx.play(wetCtx, "ok")
    }

    if (noticeOpen) NoticeBoardDialog(
        agents = agents,
        birthdays = birthdayAll,
        calGranted = com.zhaoxi.app.data.DeviceCalendar.hasPermission(wetCtx),
        onRequestCalendar = { calLauncher.launch(android.Manifest.permission.READ_CALENDAR) },
        onPreviewBirthday = { b ->
            birthdayPreview = b
            noticeOpen = false
            state.jumpTo(198f, 224f)
            state.say("🎈 已把广场切换成 ${b.name} 的生日会预览！戴生日帽的专属 NPC、蛋糕和气球拱门都在眼前（再点公告栏可恢复今日）")
        },
        onClearPreview = { birthdayPreview = null; noticeOpen = false },
        previewActive = birthdayPreview != null,
        onChat = onChat,
        onDismiss = { noticeOpen = false }
    )
    farmDialogMode?.let { fm ->
        FarmMainDialog(
            initialPlot = farmDialogPlot, initialMode = fm, farmStore = farmStore, agents = agents,
            spendCoins = spendCoins, addCoins = addCoins,
            onChanged = { onAffinityChanged(); liveFarm = farmStore.state.plots },
            onBanner = { state.say(it) }, onClose = { farmDialogMode = null }
        )
    }
    if (ringOpen) RingTossDialog(addCoins = { addCoins(it); onAffinityChanged() }, onClose = { ringOpen = false })
    if (stationOpen) StationTravelDialog(
        spendCoins = spendCoins, addCoins = { addCoins(it); onAffinityChanged() },
        onOpenTrip = { onOpenTrip() }, onClose = { stationOpen = false }
    )
    localNpcOpen?.let { npc ->
        LocalTownNpcDialog(
            npc = npc, spendCoins = spendCoins, addCoins = addCoins,
            addBagItem = { id, n -> agents.addItem(id, n); onAffinityChanged() },
            onOpenFarm = { farmDialogPlot = 0; farmDialogMode = "plot" },
            onOpenStation = { stationOpen = true },
            onOpenTrip = { onOpenTrip() },
            onClose = { localNpcOpen = null }
        )
    }
    birthdayCheer?.let { person ->
        BirthdayCheerDialog(
            person = person,
            onCheer = {
                val key = "bless_${todayIsoStr}_${person.name}"
                if (!cdPrefs.getBoolean(key, false)) {
                    cdPrefs.edit().putBoolean(key, true).apply()
                    addCoins(5); onAffinityChanged()
                    state.emote = "祝${person.name}生日快乐!"; state.emoteUntil = System.currentTimeMillis() + 5000L
                }
                state.say("🎉 彩带飞起来啦！祝 ${person.name} 生日快乐，愿望都成真！")
            },
            onClose = { birthdayCheer = null }
        )
    }

    fun thereAt(loc: String): List<Person> = if (loc == "dorm") emptyList() else agents.people.filter { it.locId == loc }
    fun listAt(loc: String): String {
        val there = thereAt(loc)
        return there.joinToString(if (AppLang.code == "en") "; " else "；") {
            if (AppLang.code == "en") "${it.def.en} is ${it.actEn}" else "${it.def.zh}正在${it.actZh}"
        }
    }

    fun interact(h: Hotspot) {
        state.say("")
        if (h.id.startsWith("agent:")) {
            onChat(h.id.removePrefix("agent:"))
            return
        }
        if (h.id.startsWith("peer:")) {
            val idx = h.id.removePrefix("peer:").toIntOrNull() ?: -1
            val pr = peers.getOrNull(idx)
            if (pr != null) state.say(
                AppLang.t(
                    "你冲${pr.name}挥挥手：${if (pr.focusing) "加油，专心中！" else "要不要一起逛逛小镇？"}",
                    "You wave to ${pr.name}: ${if (pr.focusing) "keep going!" else "care to stroll the town?"}"
                )
            )
            return
        }
        if (h.id.startsWith("plot_")) {
            farmDialogPlot = h.id.removePrefix("plot_").toIntOrNull() ?: 0
            farmDialogMode = "plot"
            return
        }
        if (h.id.startsWith("bdayNpc:")) {
            val idx = h.id.removePrefix("bdayNpc:").toIntOrNull() ?: 0
            val b = activeBdays.getOrNull(idx) ?: activeBdays.firstOrNull()
            if (b != null) birthdayCheer = b
            return
        }
        if (h.id == "birthday_cake") { activeBdays.firstOrNull()?.let { birthdayCheer = it }; return }
        if (h.id.startsWith("local:")) {
            val id = h.id.removePrefix("local:")
            localNpcOpen = TownMapSpec.localNpcs.firstOrNull { it.id == id }
            if (localNpcOpen != null) return
        }
        when (h.id) {
            "door_workshop", "back" -> {
                if (h.id == "back") state.enter(TownScene.TOWN) else state.enter(TownScene.WORKSHOP)
            }
            "door_kiln" -> if (tier >= 2) state.enter(TownScene.KILN)
                else state.say(AppLang.t("陶窑要小镇升到 2 档才开门：先攒工分换器物", "Kiln opens at town level 2 — earn coins and trade for items first"))
            "door_weaving" -> if (tier >= 3) state.enter(TownScene.WEAVING)
                else state.say(AppLang.t("织造坊要小镇 3 档：继续专注攒工分吧", "Weaving Mill opens at town level 3 — keep focusing for coins"))
            "door_shop" -> if (tier >= 4) state.enter(TownScene.SHOP)
                else state.say(AppLang.t("巧工阁要小镇 4 档才开门，先把前面三坊摆满", "Gadget Shop opens at town level 4 — fill the first three workshops first"))
            "door_star" -> if (tier >= 5) state.enter(TownScene.STAR)
                else state.say(AppLang.t("星象台要小镇 5 档，把 16 件器物都摆上就能进去", "Observatory opens at town level 5 — own 16 items to enter"))
            "workbench" -> {
                if (running) state.say(AppLang.t("刨床自己在干活，不用盯着；去镇上逛逛，和居民聊聊天，计时不会停", "The bench works on its own — wander into town and chat with residents, the timer keeps running"))
                else onRequestStart()
            }
            "toolwall" -> state.say(AppLang.t("凿子、手锯、卷尺各归其位 —— 先选时长，再点刨床开工", "Chisels, saw and tape each in place — pick a length, then start at the bench"))
            "cat" -> state.say(listOf(
                AppLang.t("小猫蹭了蹭你的手，呼噜呼噜", "The cat headbutts your hand and purrs"),
                AppLang.t("小猫翻了个身，露出肚皮", "The cat rolls over, showing its belly"),
                AppLang.t("小猫盯着池塘里的鱼，尾巴一甩一甩", "The cat eyes the fish in the pond, tail flicking")
            ).random())
            "pond" -> onFish()
            "garden" -> {
                val r = agents.collectFlower(System.currentTimeMillis())
                state.say(AppLang.t(r.zh, r.en))
            }
            "cafe_buy", "cafe_buy_in" -> onBuyCoffee()
            "cafe" -> state.enter(TownScene.CAFE_IN)
            "canteen" -> state.enter(TownScene.CANTEEN_IN)
            "cafe_bar" -> onLife("cafe")
            "cafe_table" -> onLife("eat")
            "canteen_window" -> onLife("canteen")
            "canteen_meal" -> onLife("eat")
            "canteen_work" -> onLife("work")
            "market_veg" -> onLife("market_veg")
            "market_store" -> onLife("market_store")
            "pick_mush" -> onLife("pick_mush")
            "pick_flower" -> onLife("pick_flower")
            "lumber" -> onLife("take_wood_scrap")
            "clay_pile" -> onLife("take_clay_lump")
            "yarn_basket" -> onLife("take_yarn")
            "drawer" -> onLife("take_gear")
            "veggie" -> state.say(listOf(
                AppLang.t("你摘了一把小青菜和两颗圣女果，菜畦里还沾着露水。", "You pick a handful of greens and two cherry tomatoes, still beaded with dew."),
                AppLang.t("菜畦的萝卜冒出了半截，你拔了一根，带一身泥土香。", "A radish pokes out of the soil — you pull one, earthy and fresh.")
            ).random())
            "arena" -> {
                state.trackAngle = 0f; state.trackRunUntil = System.currentTimeMillis() + 4200L
                gather("track", 8 * 60_000L, null, 0, "🏃 你绕着东操场红色跑道跑了两圈，风从耳边掠过，出了身畅快的汗（运动活力 +4 工分）！", 4)
            }
            "ring_toss" -> ringOpen = true
            "station" -> stationOpen = true
            "farm_board" -> { farmDialogPlot = 0; farmDialogMode = "plot" }
            "barn" -> { farmDialogPlot = 0; farmDialogMode = "sell" }
            "farm_shed" -> { farmDialogPlot = 0; farmDialogMode = "sell" }
            "pier" -> onFish()
            "bakery_door" -> localNpcOpen = TownMapSpec.localNpcs.first { it.id == "mai" }
            "shrine" -> localNpcOpen = TownMapSpec.localNpcs.first { it.id == "po" }
            "seed_shop" -> gather("seed_shop", 10 * 60_000L, "flower", 1, "🌷 花房小鹿送你一小束花苗（小野花 +1），还教你怎么挑饱满的种子。", 0)
            "bookstore_door" -> gather("bookstore", 15 * 60_000L, "book_note", 1, "📖 你在旧书店淘到一本夹着批注的笔记本（读书笔记 +1）。", 2)
            "night_market" -> gather("night_market", 10 * 60_000L, "bread", 1, "🏮 夜市烟火气正浓，买了一袋热乎乎的点心带回家。", 0)
            "music_bench" -> { state.say("🎵 风铃与木吉他声慢慢飘过来，心跳都跟着慢了下来，真好听。"); addCoins(2) }
            "boat" -> gather("boat", 10 * 60_000L, "star_sand", 1, "🚣 你划着小船在镜湖上转了一圈，捞起一颗亮晶晶的湖心星砂（星砂 +1）！", 0)
            "orchard_pick" -> gather("orchard", 4 * 60_000L, "apple", 2, "🍎 踮起脚摘下枝头最红的两个苹果（苹果 +2，可吃可送人）！")
            "beehive" -> gather("beehive", 8 * 60_000L, "honey", 1, "🍯 小蜜蜂嗡嗡飞舞，你小心割下一格金黄的百花蜜（蜂蜜 +1）！")
            "chicken_coop" -> gather("coop", 5 * 60_000L, "egg", 2, "🥚 草窝里两只温热的鸡蛋！轻轻放进篮子（鸡蛋 +2）。")
            "chest" -> gather("chest_daily", 24 * 60 * 60_000L, "gear", 1, "🎁 旧木箱吱呀打开！找到 1 个小齿轮和 6 工分宝藏！", 6)
            "windmill" -> state.say(AppLang.t("风车吱呀吱呀转个不停，站在坡上能看见整座朝夕镇、镜湖与大片农田。", "The windmill turns over fields and lake — you can see the whole town."))
            "fountain" -> state.say(listOf(
                AppLang.t("你往喷泉里许了个愿，水花溅起一颗小水珠落在手背上。", "You wish at the fountain; a droplet lands on the back of your hand."),
                AppLang.t("喷泉的水雾里隐约有一道小彩虹，愿望应该听见了。", "A tiny rainbow hides in the mist — the wish probably heard you.")
            ).random())
            "bench" -> {
                val there = thereAt("plaza")
                if (there.isEmpty()) state.say(AppLang.t("长椅空着。你坐下来歇了一会儿，风从广场那头吹过来。", "The bench is free. You sit for a moment as the breeze crosses the plaza."))
                else state.say(AppLang.t("你坐在长椅上，听广场上的居民聊天：", "You sit on the bench and listen to the plaza: ") + listAt("plaza"))
            }
            "arcade" -> onOpenArcade()
            "notice" -> noticeOpen = true
            "library" -> {
                val there = thereAt("library")
                val who = if (there.isEmpty()) AppLang.t("图书馆里静悄悄的，小禾大概暂时出去了。", "The Library is quiet — He seems to be out for now.")
                else AppLang.t("图书馆里很安静：", "In the Library — ") + listAt("library")
                val r = agents.readBook(System.currentTimeMillis())
                state.say(who + " " + AppLang.t(r.zh, r.en))
            }
            "dorm" -> {
                val there = thereAt("dorm")
                if (there.isEmpty()) state.say(AppLang.t("宿舍门口很安静，大家都出门了。", "The Dorm is quiet — everyone is out."))
                else state.say(AppLang.t("宿舍门口：", "At the Dorm: ") + listAt("dorm"))
            }
            "kiln" -> state.say(AppLang.t("窑火正旺，陶土在慢慢变硬；已收陶器 ${owned.count { it in Workshop.items.filter { i -> i.tier == 2 }.map { i -> i.id } }} 件", "The kiln glows as clay hardens — pottery owned: ${owned.count { it in Workshop.items.filter { i -> i.tier == 2 }.map { i -> i.id } }}"))
            "pottery" -> state.say(AppLang.t("粗陶杯、小陶壶都摆在架上，窑变釉色每一只都不同", "Cups and teapots line the shelf, each glaze a different shade"))
            "loom" -> state.say(AppLang.t("梭子来回穿，经纬线慢慢织成一块布", "The shuttle flies back and forth as threads become cloth"))
            "dye" -> state.say(AppLang.t("靛蓝、茜红、姜黄三缸染料，颜色随水位变化", "Indigo, madder and turmeric vats shift color with the water level"))
            "shopkeeper" -> state.say(AppLang.t("老板：器物越摆越多，小镇的灯就会一直亮下去", "Shopkeeper: the more you display, the longer the town stays lit"))
            "shelf" -> state.say(AppLang.t("架上闪着小齿轮、墨水瓶和八音盒的光", "Gears, ink bottles and music boxes glint on the shelves"))
            "telescope" -> state.say(listOf(
                AppLang.t("今晚能看到猎户座，三颗腰带星排成一线", "Orion is visible tonight — three belt stars in a line"),
                AppLang.t("望远镜里，月亮边缘的山脊清清楚楚", "Through the lens, lunar ridges are crisp along the edge"),
                AppLang.t("一颗流星划过，别忘了许个愿", "A meteor streaks past — make a wish")
            ).random())
            "chart" -> state.say(AppLang.t("星图上标着春分前后的黄道，今晚适合认一认冬季大三角", "The chart marks the ecliptic — a good night to find the Winter Triangle"))
        }
    }

    LaunchedEffect(state.actionRequest) {
        val id = state.actionHotspotId ?: return@LaunchedEffect
        state.actionHotspotId = null
        val h = spots.firstOrNull { it.id == id } ?: return@LaunchedEffect
        interact(h)
    }

    val worldModifier = Modifier.fillMaxSize().pointerInput(state.scene, landscape, pulse) {
        detectTapGestures { off ->
            val s = min(size.width / (if (wideView) 520f else 360f), size.height / (if (wideView) 346f else 240f))
            val vw = size.width / s
            val vh = size.height / s
            val cam = townCamera(state.px, state.py, vw, vh)
            val wx = off.x / s + cam.first
            val wy = off.y / s + cam.second
            if (state.scene == TownScene.TOWN) {
                val here = spotsOf(TownScene.TOWN, tier, owned, running, agents, visualPeers, activeBdays)
                val hs = here.minByOrNull { (it.x - wx) * (it.x - wx) + (it.y - wy) * (it.y - wy) }
                val d2 = if (hs != null) (hs.x - wx) * (hs.x - wx) + (hs.y - wy) * (hs.y - wy) else Float.MAX_VALUE
                if (hs != null && d2 <= (hs.radius + 8f) * (hs.radius + 8f)) {
                    val p = approachPoint(hs)
                    state.walkTo(p.x, p.y, hs.id)
                } else {
                    state.walkTo(wx.coerceIn(14f, TOWN_W - 14f), wy.coerceIn(46f, TOWN_H - 8f))
                }
            } else {
                state.walkTo(wx.coerceIn(16f, 344f), wy.coerceIn(104f, 228f))
            }
        }
    }

    val sceneFade = remember { androidx.compose.animation.core.Animatable(1f) }
    LaunchedEffect(state.scene) { sceneFade.snapTo(0f); sceneFade.animateTo(1f, tween(320)) }
    Box(modifier = modifier.clip(if (landscape) RoundedCornerShape(0.dp) else RoundedCornerShape(22.dp)).background(Color(0xFF1B2A24))) {
        Canvas(worldModifier) {
            drawScene(
                scene = state.scene,
                px = state.px, py = state.py, facing = state.facing,
                tickMs = state.tickMs, moving = state.moving && !paused,
                tier = tier, owned = owned, running = running, paused = paused,
                progress = progress, enforced = enforced, nearId = near?.id,
                landscape = landscape, agents = agents, minute = minuteNow.toFloat(),
                wallMs = System.currentTimeMillis(), pal = townPal(skin),
                peers = visualPeers, theme = todayTheme, birthdays = activeBdays,
                farmPlots = liveFarm, wideView = wideView, playerAction = state.emote
            )
        }
        if (sceneFade.value < 0.995f) {
            Box(Modifier.fillMaxSize().background(Color(0xFF14231D).copy(alpha = (1f - sceneFade.value) * 0.88f)))
        }

        // 左上：档位 · 场景 · 小镇时钟
        Row(
            Modifier.align(Alignment.TopStart).padding(if (landscape) 14.dp else 8.dp)
                .clip(RoundedCornerShape(50)).background(Color(0xCC0B1F20)).padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(AppLang.t("小镇 Lv.$tier", "Town Lv.$tier"), fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Lime)
            Spacer(Modifier.width(6.dp))
            Text(
                AppLang.t(state.scene.zh, state.scene.en) +
                    (if (state.scene == TownScene.TOWN) {
                        " · " + (minuteNow / 60).toString().padStart(2, '0') + ":" + (minuteNow % 60).toString().padStart(2, '0') + " " + periodLabel(minuteNow)
                    } else "") + if (landscape) " · " + AppLang.t("横屏漫游", "Landscape mode") else "",
                fontFamily = Sans, fontSize = 10.sp, color = Color.White.copy(alpha = 0.88f)
            )
        }

        // 提示气泡（互动结果）
        state.toast?.takeIf { it.isNotBlank() }?.let { msg ->
            Box(
                Modifier.align(Alignment.TopCenter).padding(top = if (landscape) 54.dp else 48.dp, start = 26.dp, end = 26.dp)
                    .clip(RoundedCornerShape(14.dp)).background(Color(0xE614231D)).border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 11.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(msg, fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, color = Color.White)
            }
        }

        if (landscape) {
            // 横屏 HUD：顶部中间计时，左下摇杆，右下互动
            if (running) {
                Row(
                    Modifier.align(Alignment.TopCenter).padding(top = 12.dp)
                        .clip(RoundedCornerShape(50)).background(Color(0xCC0B1F20)).padding(horizontal = 16.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(if (paused) Color(0xFFE89A1C) else Lime))
                    Spacer(Modifier.width(7.dp))
                    Text(
                        (if (paused) AppLang.t("已暂停 · ", "Paused · ") else AppLang.t("专注中 · ", "Focusing · ")) + FocusEngine.clock(),
                        fontFamily = Display, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        AppLang.t("已完成 ${(progress * 100).toInt()}%", "${(progress * 100).toInt()}% done"),
                        fontFamily = Sans, fontSize = 10.sp, color = Lime
                    )
                }
            }
            Joystick(
                modifier = Modifier.align(Alignment.BottomStart).padding(start = 26.dp, bottom = 22.dp).size(126.dp),
                onChange = { x, y -> state.joyX = x; state.joyY = y }
            )
            Column(
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 28.dp, bottom = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    near?.let { AppLang.t(it.zh, it.en) } ?: AppLang.t("走近居民或门口可互动", "Walk near a resident or a door"),
                    fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                    color = if (near != null) Lime else Color.White.copy(alpha = 0.72f),
                    modifier = Modifier.padding(bottom = 8.dp).clip(RoundedCornerShape(50)).background(Color(0xCC0B1F20)).padding(horizontal = 11.dp, vertical = 5.dp)
                )
                PressBox(
                    onClick = {
                        val h = nearestSpot(spots, state.px, state.py)
                        if (h != null) interact(h) else state.say(AppLang.t("再走近一点：居民、门、公告栏都能互动", "Step a little closer — residents, doors and the notice board all respond"))
                    },
                    enabled = true,
                    modifier = Modifier.size(84.dp).clip(CircleShape)
                        .background(if (near != null) Lime else Color(0xFF6E7F79))
                        .border(4.dp, Color.White.copy(alpha = 0.85f), CircleShape)
                ) {
                    Text(AppLang.t("互动", "Act"), fontFamily = Sans, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = if (near != null) OnLime else Color.White)
                }
            }
            // 退出全屏
            PressBox(
                onClick = {
                    state.joyX = 0f; state.joyY = 0f
                    state.expanded = false
                },
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 12.dp, end = 16.dp).size(38.dp).clip(CircleShape).background(Color(0xCC0B1F20))
            ) {
                Icon(Icons.Rounded.Close, AppLang.t("回到小窗", "Exit full screen"), tint = Color.White, modifier = Modifier.size(20.dp))
            }
        } else {
            Text(
                AppLang.t("点建筑/居民走过去互动 · 小地图可传送", "Tap buildings or residents to interact · tap minimap"),
                fontFamily = Sans, fontSize = 8.4.sp, color = Color.White.copy(alpha = 0.88f),
                modifier = Modifier.align(Alignment.BottomStart).padding(start = 8.dp, bottom = 8.dp)
                    .clip(RoundedCornerShape(50)).background(Color(0x990B1F20)).padding(horizontal = 8.dp, vertical = 4.dp)
            )
            if (near != null) {
                PressBox(
                    onClick = { near?.let { interact(it) } },
                    modifier = Modifier.align(Alignment.BottomEnd).padding(end = 8.dp, bottom = 8.dp)
                        .clip(RoundedCornerShape(50)).background(Lime).padding(horizontal = 12.dp, vertical = 8.dp)
                ) { Text("互动", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = OnLime) }
            }
        }

        // 小地图（点哪里去哪里）+ 视野切换 + 同服入口
        Column(
            modifier = Modifier.align(Alignment.TopEnd).padding(top = if (landscape) 56.dp else 6.dp, end = if (landscape) 14.dp else 6.dp),
            horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (state.scene == TownScene.TOWN) {
                val mmW = if (landscape) 108.dp else 78.dp
                val mmH = if (landscape) 68.dp else 50.dp
                Canvas(
                    Modifier.size(mmW, mmH).clip(RoundedCornerShape(8.dp)).border(1.dp, Color.White.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
                        .pointerInput(Unit) {
                            detectTapGestures { off ->
                                val tx = off.x / size.width * TOWN_W; val ty = off.y / size.height * TOWN_H
                                state.jumpTo(tx.coerceIn(14f, TOWN_W - 14f), ty.coerceIn(46f, TOWN_H - 10f))
                            }
                        }
                ) {
                    val kx = size.width / TOWN_W; val ky = size.height / TOWN_H
                    drawRect(Color(0xD9265938), size = size)
                    drawRect(Color(0xE0E6D3A3), Offset(0f, 112f * ky), Size(size.width, 22f * ky))
                    drawRect(Color(0xE0C6A46B), Offset(830f * kx, 546f * ky), Size(340f * kx, 170f * ky))
                    TownMapSpec.waters.forEach { w -> drawOval(Color(0xFF58B7DA), Offset((w.x - w.rx) * kx, (w.y - w.ry) * ky), Size(w.rx * 2 * kx, w.ry * 2 * ky)) }
                    visualPeers.take(20).forEach { pr -> drawCircle(Color(0xFF67E8F9), 3.dp.toPx(), Offset(pr.x * kx, pr.y * ky)) }
                    if (activeBdays.isNotEmpty()) drawCircle(Color(0xFFFF6B6B), 4.dp.toPx(), Offset(180f * kx, 202f * ky))
                    drawCircle(Lime, 3.5.dp.toPx(), Offset(state.px * kx, state.py * ky))
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (state.scene == TownScene.TOWN) {
                    Text(if (wideView) "1×" else "广角", fontFamily = Sans, fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = Color.White,
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0xCC0B1F20)).clickable { wideView = !wideView }.padding(horizontal = 7.dp, vertical = 4.dp))
                }
                Text(onlineLabel.ifBlank { "🌍 同服" }, fontFamily = Sans, fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = Lime,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0xCC0B1F20)).clickable(onClick = onOpenOnline).padding(horizontal = 7.dp, vertical = 4.dp))
            }
        }
    }
}

@Composable
private fun Joystick(modifier: Modifier = Modifier, onChange: (Float, Float) -> Unit) {
    var kx by remember { mutableFloatStateOf(0f) }
    var ky by remember { mutableFloatStateOf(0f) }
    Canvas(
        modifier = modifier.pointerInput(Unit) {
            detectDragGestures(
                onDragStart = { off ->
                    val cx = size.width / 2f; val cy = size.height / 2f
                    val rr = size.width / 2f
                    var dx = (off.x - cx) / rr; var dy = (off.y - cy) / rr
                    val len = sqrt(dx * dx + dy * dy)
                    if (len > 1f) { dx /= len; dy /= len }
                    kx = dx; ky = dy; onChange(dx, dy)
                },
                onDrag = { change, _ ->
                    change.consume()
                    val cx = size.width / 2f; val cy = size.height / 2f
                    val pos = change.position
                    val rr = size.width / 2f
                    var dx = (pos.x - cx) / rr; var dy = (pos.y - cy) / rr
                    val len = sqrt(dx * dx + dy * dy)
                    if (len > 1f) { dx /= len; dy /= len }
                    kx = dx; ky = dy; onChange(dx, dy)
                },
                onDragEnd = { kx = 0f; ky = 0f; onChange(0f, 0f) },
                onDragCancel = { kx = 0f; ky = 0f; onChange(0f, 0f) }
            )
        }
    ) {
        val c = Offset(size.width / 2f, size.height / 2f)
        val r = size.width / 2f
        drawCircle(Color(0x990B1F20), radius = r, center = c)
        drawCircle(Color.White.copy(alpha = 0.35f), radius = r - 2f, center = c, style = Stroke(2f))
        drawCircle(Lime.copy(alpha = 0.22f), radius = r * 0.55f, center = c)
        val kc = Offset(c.x + kx * r * 0.52f, c.y + ky * r * 0.52f)
        drawCircle(Color(0xFF0B1F20).copy(alpha = 0.5f), radius = r * 0.27f, center = Offset(kc.x + 3f, kc.y + 4f))
        drawCircle(Lime, radius = r * 0.27f, center = kc)
        drawCircle(Color.White.copy(alpha = 0.5f), radius = r * 0.10f, center = Offset(kc.x - r * 0.07f, kc.y - r * 0.07f))
    }
}

// ===================================================================== 绘制
/** 小镇与室内共用的轻量绘制器：R/C/O/T/pill 为成员方法，避免局部函数在几百个调用点内联撑爆字节码。 */
private class TownDrawEnv(
    val ds: DrawScope, val s: Float, val ox: Float, val oy: Float, val camX: Float, val camY: Float, val pal: TownPal
) {
    fun sx(x: Float): Float = ox + (x - camX) * s
    fun sy(y: Float): Float = oy + (y - camY) * s
    fun R(x: Float, y: Float, w: Float, h: Float, c: Color) = ds.drawRect(c, Offset(sx(x), sy(y)), Size(w * s, h * s))
    fun C(cx: Float, cy: Float, r: Float, c: Color) = ds.drawCircle(c, r * s, Offset(sx(cx), sy(cy)))
    fun O(cx: Float, cy: Float, rx: Float, ry: Float, c: Color) = ds.drawOval(c, Offset(sx(cx - rx), sy(cy - ry)), Size(rx * 2f * s, ry * 2f * s))
    fun T(text: String, x: Float, y: Float, size: Float, color: Color, bold: Boolean = false, center: Boolean = true) {
        val p = android.graphics.Paint().apply {
            this.color = color.toArgb(); textSize = size * s; isFakeBoldText = bold
            textAlign = if (center) android.graphics.Paint.Align.CENTER else android.graphics.Paint.Align.LEFT
            isAntiAlias = true
        }
        ds.drawContext.canvas.nativeCanvas.drawText(text, sx(x), sy(y), p)
    }
    fun pill(text: String, cx: Float, baseY: Float, fsize: Float, bg: Color, fg: Color, bold: Boolean = false) {
        val p = android.graphics.Paint().apply {
            textSize = fsize * s; isFakeBoldText = bold; isAntiAlias = true; textAlign = android.graphics.Paint.Align.LEFT
        }
        val tw = p.measureText(text); val pad = 4.2f * s; val h = (fsize + 5.4f) * s
        val maxLeft = (ds.size.width - tw - pad * 2f - 3f).coerceAtLeast(3f)
        val left = (sx(cx) - tw / 2f - pad).coerceIn(3f, maxLeft)
        val top = (sy(baseY) - h).coerceAtLeast(3f)
        ds.drawRoundRect(bg, Offset(left, top), Size(tw + pad * 2f, h), CornerRadius(h / 2f))
        p.color = fg.toArgb()
        ds.drawContext.canvas.nativeCanvas.drawText(text, left + pad, top + h - 3.6f * s, p)
    }

    private val darkFlag: Boolean get() = false
fun tree(bx: Float, by: Float, sc: Float = 1f) {
        with(ds) {

            R(bx - 2f * sc, by, 4f * sc, 11f * sc, Color(pal.trunk))
            C(bx, by - 4f * sc, 9f * sc, Color(pal.leaf)); C(bx - 6f * sc, by - 1f * sc, 6f * sc, Color(pal.leaf))
            C(bx + 6f * sc, by - 1f * sc, 6f * sc, Color(pal.leaf)); C(bx - 2f * sc, by - 8f * sc, 6f * sc, Color(pal.leaf2))
            C(bx + 2f * sc, by - 5f * sc, 3f * sc, Color(pal.leaf3))
        
        }
    }
fun house(cx: Float, baseY: Float, w: Float, h: Float, roof: Color, wall: Color, signZh: String, signEn: String, lit: Boolean, accent: Color, doorLit: Boolean, glow: Boolean) {
        with(ds) {

            val x = cx - w / 2f
            val y = baseY - h
            O(cx, baseY, w * 0.55f, 4f, Color(0x33203020))
            R(x, y + h * 0.40f, w, h * 0.60f, wall)
            R(x, y + h * 0.40f, w, 2f, Color(0xFF8A6A45))
            // 屋顶
            R(x - 4f, y + h * 0.24f, w + 8f, h * 0.18f, roof)
            R(x + 2f, y + h * 0.10f, w - 4f, h * 0.17f, roof.copy(alpha = 0.94f))
            R(x + 8f, y - 2f, w - 16f, h * 0.14f, roof.copy(alpha = 0.88f))
            R(x + 8f, y - 2f, w - 16f, 1.8f, Color.White.copy(alpha = 0.22f))
            // 招牌
            val label = AppLang.t(signZh, signEn)
            val signW = if (w >= 80f) 60f else 42f
            R(cx - signW / 2f, y + h * 0.38f, signW, 11f, Color(0xFF14231D).copy(alpha = 0.9f))
            val fs = if (label.length > 5 && label.any { it.code < 128 }) 5.5f else 7.4f
            T(label, cx, y + h * 0.38f + 8.2f, fs, if (lit) Color(0xFFDDF26B) else Color(0xFF9AA69F), bold = true)
            // 门窗
            val win = if (lit || glow) Color(0xFFFFE08A) else Color(0xFF7E8B84)
            R(x + w * 0.12f, y + h * 0.56f, w * 0.18f, h * 0.17f, win)
            R(x + w * 0.70f, y + h * 0.56f, w * 0.18f, h * 0.17f, win)
            R(x + w * 0.21f, y + h * 0.56f, 1.3f, h * 0.17f, Color(0xFF6B4A2E)); R(x + w * 0.70f, y + h * 0.56f, 1.3f, h * 0.17f, Color(0xFF6B4A2E))
            R(cx - w * 0.10f, baseY - h * 0.28f, w * 0.20f, h * 0.28f, if (doorLit || glow) Color(0xFF5B3A22) else Color(0xFF6E6558))
            C(cx + w * 0.06f, baseY - h * 0.13f, 1.4f, Color(0xFFFFD86B))
            if (lit || glow) C(cx, baseY - 2f, 15f, accent.copy(alpha = 0.16f))
        
        }
    }
fun frontHouse(cx: Float, topY: Float, w: Float, h: Float, wall: Color, strip: Color, awn1: Color, awn2: Color, signZh: String, signEn: String, accent: Color, glow: Boolean) {
        with(ds) {

            val x = cx - w / 2f
            O(cx, topY + h - 3f, w * 0.55f, 4f, Color(0x55203020))
            R(x, topY, w, h, wall)
            R(x, topY + h - 6f, w, 6f, Color(0x22000000))
            // 雨棚（条纹）
            val n = 10
            val sw = w / n
            for (k in 0 until n) {
                R(x + k * sw, topY, sw, 9f, if (k % 2 == 0) awn1 else awn2)
                R(x + k * sw + 1.4f, topY + 9f, sw - 2.8f, 2.4f, if (k % 2 == 0) awn1 else awn2)
            }
            R(x, topY - 1f, w, 2.2f, strip)
            // 招牌
            val label = AppLang.t(signZh, signEn)
            val signW = if (w >= 80f) 56f else 50f
            R(cx - signW / 2f, topY - 14f, signW, 12f, Color(0xFF14231D).copy(alpha = 0.92f))
            T(label, cx, topY - 5f, 7f, Color(0xFFF2F7E3), bold = true)
            // 入口（雨棚下）
            R(cx - 10f, topY + 11f, 20f, 22f, Color(0xFF3A2A1C))
            R(cx - 7.4f, topY + 13.4f, 14.8f, 15f, Color(0xFFFFE2A6).copy(alpha = if (glow) 0.95f else 0.5f))
            C(cx + 4.6f, topY + 23f, 1.2f, Color(0xFFFFD86B))
            // 两侧橱窗
            val win = if (glow) Color(0xFFFFE08A) else Color(0xFFB9D4DA)
            R(x + 8f, topY + 15f, 16f, 14f, win); R(x + w - 24f, topY + 15f, 16f, 14f, win)
            R(x + 15.4f, topY + 15f, 1.2f, 14f, Color(0xFF6B4A2E)); R(x + w - 16.6f, topY + 15f, 1.2f, 14f, Color(0xFF6B4A2E))
            // 墙脚小牌
            R(x + 8f, topY + 36f, 20f, 11f, Color(0xFF2A1A12)); R(x + 10f, topY + 38.4f, 16f, 1.4f, Color(0xFFFFE27A))
            R(x + 10f, topY + 41.4f, 12f, 1.4f, Color(0xFFFFE27A).copy(alpha = 0.7f))
            if (glow) C(cx, topY + 10f, 12f, accent.copy(alpha = 0.2f))
        
        }
    }
}

private fun DrawScope.drawScene(
    scene: TownScene, px: Float, py: Float, facing: Int, tickMs: Long, moving: Boolean,
    tier: Int, owned: Set<String>, running: Boolean, paused: Boolean, progress: Float,
    enforced: Boolean, nearId: String?, landscape: Boolean, agents: TownAgents, minute: Float, wallMs: Long,
    pal: TownPal = townPal("meadow"),
    peers: List<com.zhaoxi.app.world.WorldPeer> = emptyList(),
    theme: com.zhaoxi.app.data.TownTheme = com.zhaoxi.app.data.TownTheme.NONE,
    birthdays: List<com.zhaoxi.app.data.BirthdayPerson> = emptyList(),
    farmPlots: List<com.zhaoxi.app.data.FarmPlot> = emptyList(),
    wideView: Boolean = false,
    playerAction: String = ""
) {
    val t = tickMs / 1000f
    val s = min(size.width / (if (wideView) 520f else 360f), size.height / (if (wideView) 346f else 240f))
    val viewW = size.width / s
    val viewH = size.height / s
    val isTown = scene == TownScene.TOWN
    val cam: Pair<Float, Float> = if (isTown) townCamera(px, py, viewW, viewH) else Pair(0f, 0f)
    val camX = cam.first; val camY = cam.second
    val ox = if (isTown) 0f else (size.width - 360f * s) / 2f
    val oy = if (isTown) 0f else (size.height - 240f * s) / 2f
    val env = TownDrawEnv(this, s, ox, oy, camX, camY, pal)
    if (isTown) drawOutdoorTownScene(env, t, minute, tier, owned, running, paused, progress, enforced, nearId, landscape, agents, wallMs, px, py, peers, theme, birthdays, farmPlots, pal)
    else drawIndoorTownScene(env, scene, running, paused, progress, enforced, owned, t)
    drawMainPlayerLayer(env, px, py, facing, moving, running, paused, progress, enforced, t, playerAction, isTown)
}

private fun DrawScope.drawOutdoorTownScene(
    env: TownDrawEnv, t: Float, minute: Float, tier: Int, owned: Set<String>, running: Boolean, paused: Boolean,
    progress: Float, enforced: Boolean, nearId: String?, landscape: Boolean, agents: TownAgents, wallMs: Long,
    px: Float, py: Float, peers: List<com.zhaoxi.app.world.WorldPeer>,
    theme: com.zhaoxi.app.data.TownTheme, birthdays: List<com.zhaoxi.app.data.BirthdayPerson>,
    farmPlots: List<com.zhaoxi.app.data.FarmPlot>, pal: TownPal
) {
    with(env) {

        // ============================================== 小镇
        drawRect(Color(0xFF14231D), size = size)
        drawRect(Color(pal.grass), Offset(sx(0f), sy(0f)), Size(TOWN_W * s, TOWN_H * s))
        // 草地棋盘（20×20 格）
        for (gx in 0 until 38) for (gy in 0 until 23) if ((gx + gy) % 2 == 0) R(gx * 20f, gy * 20f, 20f, 20f, Color(pal.grass2))
        // 草地上的小点
        listOf(24f to 140f, 140f to 146f, 366f to 142f, 462f to 180f, 20f to 196f, 188f to 144f, 300f to 142f, 254f to 244f).forEachIndexed { i, p ->
            R(p.first, p.second, 2.2f, 2.2f, if (i % 2 == 0) Color(0xFFFFE27A) else Color(0xFF6FB356))
        }
        // 主街（横向贯穿）
        R(0f, 112f, TOWN_W, 22f, Color(pal.road)); R(0f, 112f, TOWN_W, 2.6f, Color(pal.roadEdge)); R(0f, 131.4f, TOWN_W, 2.6f, Color(pal.roadEdge))
        listOf(46f, 112f, 178f, 244f, 310f).forEach { dx -> R(dx - 9f, 108f, 18f, 6f, Color(pal.road)) }
        // 中央广场
        R(150f, 150f, 180f, 74f, Color(pal.plaza))
        for (i in 0..5) for (j in 0..2) R(152f + i * 29.7f, 152f + j * 24f, 26f, 20.6f, Color(if ((i + j) % 2 == 0) pal.tile1 else pal.tile2))
        // 南侧散步道 + 连接段
        R(24f, 224f, 432f, 14f, Color(pal.road)); R(24f, 224f, 432f, 2f, Color(pal.roadEdge))
        R(232f, 134f, 18f, 16f, Color(pal.road))
        R(232f, 224f, 18f, 4f, Color(pal.plaza))
        // 池塘
        O(72f, 193f, 47f, 29f, Color(pal.water2))
        O(72f, 193f, 43f, 25f, Color(pal.water))
        O(72f, 190f, 34f, 15f, Color(0xFF6FC6E4).copy(alpha = 0.65f))
        val ripple = ((t * 0.9f) % 1f)
        drawCircle(Color(0xFFB9E9F7).copy(alpha = 0.7f * (1f - ripple)), radius = (7f + ripple * 28f) * s, center = Offset(sx(72f), sy(193f)), style = Stroke(1.2f * s))
        R(58f, 186f, 10f, 3.4f, Color(0xFF3F9E62)); R(62f, 183f, 3f, 2.2f, Color(0xFF5CBD7C))
        O(86f, 200f, 5f, 2.4f, Color(0xFFFF9A4A)); O(88.4f, 200f, 1.6f, 1.6f, Color(0xFFFFE08A))
        O(54f, 201f, 4.2f, 2f, Color(0xFFF2EFE0)); O(56f, 201f, 1.4f, 1.4f, Color(0xFF2B2118))
        O(72f, 198f, 6f, 1.6f, Color(0x66FFFFFF))
        // 树
        
        tree(22f, 154f, 0.95f); tree(140f, 150f, 0.95f); tree(340f, 148f, 0.85f); tree(466f, 164f, 0.95f)
        tree(12f, 236f, 0.8f); tree(468f, 224f, 0.85f); tree(126f, 240f, 0.75f)
        // 花
        listOf(120f to 150f, 330f to 214f, 360f to 160f, 70f to 152f, 190f to 148f, 214f to 214f, 300f to 146f, 448f to 240f).forEachIndexed { i, p ->
            C(p.first, p.second, 1.5f, if (i % 3 == 0) Color(0xFFFF8A6E) else Color(0xFFFFE27A))
        }

        // 公告栏
        R(124f, 160f, 3f, 26f, Color(0xFF7A5230)); R(143f, 160f, 3f, 26f, Color(0xFF7A5230))
        R(120f, 152f, 30f, 22f, Color(0xFF9C6B3C)); R(122.4f, 154.4f, 25.2f, 17.2f, Color(0xFFF2E3C4))
        R(124.4f, 156.4f, 8f, 6f, Color(0xFFFFE27A)); R(134.4f, 157.6f, 10f, 7f, Color(0xFFBFE3F2)); R(126f, 164.4f, 9f, 5f, Color(0xFFFFC9C0))
        R(117f, 148f, 36f, 4.4f, Color(0xFF5B3A22))
        T(AppLang.t("公告栏", "Notice"), 135f, 193f, 5.8f, Color(0xFFF7F4EC).copy(alpha = 0.9f), bold = true)

        // ---------- 北排建筑
        val dark = lightAt(minute).second > 0.2f
        
        house(46f, 112f, 46f, 46f, Color(0xFF8A5A34), Color(0xFFEAD9B8), "木工坊", "Carpentry", true, Color(0xFFFFC27A), true, dark)
        house(112f, 112f, 42f, 42f, Color(0xFFC4693E), Color(0xFFF0DDC2), "陶窑", "Kiln", tier >= 2, Color(0xFFFF9A4A), tier >= 2, dark)
        house(178f, 112f, 44f, 44f, Color(0xFF8A5AA8), Color(0xFFF2E4D2), "织造坊", "Weaving", tier >= 3, Color(0xFFF2B8E8), tier >= 3, dark)
        house(244f, 112f, 44f, 44f, Color(0xFF2F7E78), Color(0xFFE6EFE9), "巧工阁", "Gadgets", tier >= 4, Color(0xFF8FE6D8), tier >= 4, dark)
        house(310f, 112f, 44f, 46f, Color(0xFF3D5DBF), Color(0xFFE7E4D6), "星象台", "Star Deck", tier >= 5, Color(0xFF9DB4FF), tier >= 5, dark)
        house(400f, 112f, 88f, 68f, Color(0xFF7A4B8F), Color(0xFFF1E7D8), "图书馆", "Library", true, Color(0xFFFFE3A8), true, dark)
        // 图书馆：台阶 + 圆窗
        R(382f, 112f, 36f, 3f, Color(0xFFE6D9B8)); R(386f, 115f, 28f, 2.4f, Color(0xFFD3C4A4))
        C(400f, 86f, 5.4f, Color(0xFF14231D)); C(400f, 86f, 4.2f, Color(0xFFFFF2C9)); R(399.5f, 82.4f, 1f, 3.8f, Color(0xFF3D3D3D)); R(400f, 86f, 3f, 1f, Color(0xFF3D3D3D))
        // 陶窑炊烟
        if (tier >= 2) {
            R(146f, 68f, 5f, 12f, Color(0xFF8A5A3C))
            for (k in 0..2) {
                val ph = ((t * 0.55f + k * 0.33f) % 1f)
                C(148.5f + sin(ph * 6f) * 3f, 64f - ph * 18f, 2.6f - ph * 1.4f, Color(0xFFE4E4DC).copy(alpha = 0.5f * (1f - ph)))
            }
        }
        if (tier >= 5) {
            val glow = 0.5f + 0.5f * sin(t * 2.2f)
            C(310f, 54f, 9f, Color(0xFF9DB4FF).copy(alpha = 0.25f + 0.3f * glow))
            R(308f, 50f, 4f, 4f, Color(0xFFF2EDA6))
        }
        // 木工坊：专注时冒火星
        if (running) {
            val spark = (t * 1.7f) % 1f
            C(46f + sin(spark * 9f) * 5f, 106f - spark * 12f, 1.6f, Color(0xFFFFD86B).copy(alpha = 1f - spark))
            C(46f - cos(spark * 7f) * 4f, 104f - spark * 9f, 1.2f, Color(0xFFFF9A4A).copy(alpha = 1f - spark))
        }

        // ---------- 南排三家店（雨棚朝向广场）
        
        frontHouse(84f, 244f, 78f, 54f, Color(0xFFF3E3C8), Color(0xFF8A5A34), Color(0xFFC4693E), Color(0xFFF7EDD6), "咖啡馆", "Café", Color(0xFFFFC27A), dark)
        frontHouse(238f, 244f, 84f, 54f, Color(0xFFEDE6D6), Color(0xFF2F7E78), Color(0xFF2F8F83), Color(0xFFF7EDD6), "食堂", "Canteen", Color(0xFFFFD98A), dark)
        frontHouse(396f, 244f, 78f, 54f, Color(0xFFE4E9F2), Color(0xFF5B6B73), Color(0xFF7C5CBF), Color(0xFFF7EDD6), "宿舍", "Dorm", Color(0xFFBFC8FF), dark)
        // v2.10 游戏厅：霓虹门面夹在食堂与宿舍之间
        frontHouse(318f, 250f, 54f, 46f, Color(0xFF2B2550), Color(0xFF7A4BD0), Color(0xFF3D2F8F), Color(0xFFE8DFFF), "游戏厅", "Arcade", Color(0xFF67E8F9), true)
        val neon = 0.55f + 0.45f * sin(t * 3.1f)
        R(296f, 277f, 44f, 10f, Color(0xFF120E2E).copy(alpha = 0.92f))
        T(AppLang.t("GAME · 2048", "GAME · 2048"), 318f, 284.6f, 5.6f, Color(0xFF67E8F9).copy(alpha = 0.55f + 0.45f * neon), bold = true)
        C(296f, 260f, 3f, Color(0xFFFF6BD5).copy(alpha = 0.55f + 0.35f * neon))
        C(340f, 260f, 3f, Color(0xFFFFE27A).copy(alpha = 0.45f + 0.4f * (1f - neon)))

        // v2.10 小镇装饰：主街彩旗、广场气球、喷泉水花
        for (seg in 0..5) {
            val x1 = 132f + seg * 38f; val x2 = x1 + 38f
            val sag = 8f + sin((seg + t * 0.25f)) * 0.8f
            drawLine(Color(0xFF7A5230), Offset(sx(x1), sy(137f)), Offset(sx(x1 + 19f), sy(137f + sag)), strokeWidth = 1.2f * s)
            drawLine(Color(0xFF7A5230), Offset(sx(x1 + 19f), sy(137f + sag)), Offset(sx(x2), sy(137f)), strokeWidth = 1.2f * s)
            listOf(0f to Color(0xFFFF8A6E), 0.25f to Color(0xFFFFE27A), 0.5f to Color(0xFF67E8F9), 0.75f to Color(0xFFF2B8E8)).forEach { (k, c) ->
                val px = x1 + 19f * k * 2f
                val py = if (k <= 0.5f) 137f + sag * (k / 0.5f) else 137f + sag * ((1f - k) / 0.5f)
                R(px - 1.8f, py, 3.6f, 4.4f, c)
            }
        }
        // 喷泉：石盆 + 三层对称水弧（不再画成一根竖杆）
        O(256f, 188f, 15f, 6f, Color(0xFF9A9484)); O(256f, 187f, 13f, 4.6f, Color(0xFFBFE3F2))
        R(253.5f, 178f, 5f, 7f, Color(0xFFB8B2A0)); O(256f, 178f, 5.5f, 2.2f, Color(0xFFD6F0FA))
        for (k in 0..5) {
            val ph = ((t * 0.75f + k / 6f) % 1f)
            val side = if (k % 2 == 0) 1f else -1f
            val x = 256f + side * (3f + ph * (5f + (k % 3) * 3f))
            val y = 176f - 12f * sin(ph * 3.14f) + ph * ph * 7f
            C(x, y, 1.5f - ph * 0.7f, Color(0xFFCFEFFA).copy(alpha = 0.95f * (1f - ph)))
        }
        C(256f, 170f, 2.2f, Color(0xFFE6F7FD).copy(alpha = 0.8f))
        // 气球（广场东侧）
        listOf(348f to 166f, 356f to 160f, 340f to 158f).forEachIndexed { i, p ->
            val hover = sin(t * 1.6f + i) * 2.2f
            drawLine(Color(0xFF7A6A5A), Offset(sx(p.first), sy(p.second + 5f + hover)), Offset(sx(p.first + 1f), sy(p.second + 16f)), strokeWidth = 1f * s)
            C(p.first, p.second + hover, 4.4f, listOf(Color(0xFFFF8A6E), Color(0xFFFFE27A), Color(0xFF67E8F9))[i])
            C(p.first - 1.4f, p.second - 1.4f + hover, 1.2f, Color.White.copy(alpha = 0.65f))
        }

        // 路灯
        val lamps = listOf(150f to 147f, 330f to 147f, 36f to 241f, 172f to 241f, 304f to 241f, 452f to 241f)
        for ((lx, ly) in lamps) {
            R(lx - 1.2f, ly, 2.4f, 16f, Color(0xFF33403B)); R(lx - 3.2f, ly - 2f, 6.4f, 2.4f, Color(0xFF33403B))
            C(lx, ly + 1.6f, 4.4f, if (dark) Color(0xFFFFE9A8) else Color(0xFFE8E2D2))
        }

        // 花圃（可采小野花）
        R(440f, 246f, 28f, 14f, Color(0xFFB58B5A)); R(442f, 248f, 24f, 10f, Color(0xFF6B4A2E))
        for (k in 0..5) {
            val fx = 444.5f + k * 3.8f; val fy = 251f + (k % 2) * 3f
            R(fx, fy - 3f, 1f, 3f, Color(0xFF4E8F4E))
            C(fx + 0.5f, fy - 3.6f, 1.5f, if (k % 3 == 0) Color(0xFFFF8A6E) else if (k % 3 == 1) Color(0xFFFFE27A) else Color(0xFFF2B8E8))
        }
        T(AppLang.t("花圃", "Flower bed"), 454f, 270f, 5.8f, Color(0xFFF7F4EC).copy(alpha = 0.85f), bold = true)
        // 长椅
        R(346f, 200f, 40f, 4f, Color(0xFF9C6B3C)); R(350f, 204f, 3f, 6f, Color(0xFF6B4A2E)); R(378f, 204f, 3f, 6f, Color(0xFF6B4A2E)); R(346f, 194f, 40f, 3f, Color(0xFFB9803F))
        // 小猫（在池塘东南侧踱步）
        val catX = 112f + sin(t * 0.8f) * 9f
        val catY = 238f + abs(sin(t * 1.3f)) * 1.6f
        O(catX, catY + 1f, 6f, 1.6f, Color(0x33203020))
        R(catX - 4.5f, catY - 5.5f, 9f, 5.5f, Color(0xFFF2E3C4))
        R(catX + 3f, catY - 8.5f, 5.5f, 5f, Color(0xFFF2E3C4)); R(catX + 3.2f, catY - 10f, 1.8f, 2f, Color(0xFFE8C89A)); R(catX + 6.2f, catY - 10f, 1.8f, 2f, Color(0xFFE8C89A))
        R(catX + 5.8f, catY - 6.6f, 0.9f, 0.9f, Color(0xFF2B2118))
        R(catX - 5.5f, catY - 4.5f + sin(t * 3f) * 1.2f, 4f, 1.2f, Color(0xFFE8C89A))
        // 蝴蝶
        for (k in 0..3) {
            val bx = 120f + k * 78f + sin(t * 1.4f + k) * 16f
            val by = 142f + cos(t * 1.9f + k * 2f) * 9f
            O(bx, by, 2.4f, 1.8f, if (k % 2 == 0) Color(0xFFFFF2B8) else Color(0xFFF2B8E8))
        }
        // 已摆出的器物小摊（最多 8 件，沿广场下沿摆）
        Workshop.items.filter { it.id in owned }.take(8).forEachIndexed { i, item ->
            val sx2 = 206f + (i % 4) * 27f
            val sy2 = 214f + (i / 4) * 11f
            R(sx2, sy2 - 5f, 13f, 2.2f, Color(0xFF9C6B3C))
            R(sx2 + 1.5f, sy2 - 3f, 2f, 3f, Color(0xFF6B4A2E)); R(sx2 + 9.5f, sy2 - 3f, 2f, 3f, Color(0xFF6B4A2E))
            R(sx2 + 3.5f, sy2 - 10.4f, 6f, 5.4f, parseHex(item.colorHex, Teal))
        }

        // ---------- v2.12 节日与生日装饰
        fun lantern(cx: Float, cy: Float) {
            R(cx - 1f, cy - 7f, 2f, 5f, Color(0xFF5B3A22))
            O(cx, cy, 5.2f, 4.4f, Color(0xFFD63A2F)); R(cx - 2.4f, cy - 5f, 4.8f, 1.4f, Color(0xFFFFD86B)); R(cx - 2.4f, cy + 4f, 4.8f, 1.4f, Color(0xFFFFD86B))
            R(cx - 0.4f, cy + 5.4f, 0.8f, 3.2f, Color(0xFFFFD86B))
        }
        when (theme) {
            com.zhaoxi.app.data.TownTheme.LUNAR_NEW_YEAR, com.zhaoxi.app.data.TownTheme.NEW_YEAR -> {
                lantern(150f, 146f); lantern(330f, 146f); lantern(400f, 116f); lantern(238f, 236f)
                // 春联
                R(376f, 86f, 5f, 25f, Color(0xFFC62828)); R(419f, 86f, 5f, 25f, Color(0xFFC62828))
                R(388f, 76f, 24f, 8f, Color(0xFFC62828)); T("春", 400f, 83f, 6.4f, Color(0xFFFFD86B), bold = true)
                // 烟花
                for (f in 0..2) {
                    val ph = ((t * 0.32f + f * 0.33f) % 1f)
                    val fx = 90f + f * 150f; val fy = 42f + f * 8f
                    if (ph < 0.7f) for (k in 0..7) {
                        val a = k * 0.785f; val rr = ph * 26f
                        C(fx + cos(a) * rr, fy + sin(a) * rr, 1.8f * (1f - ph), if (k % 2 == 0) Color(0xFFFFD86B) else Color(0xFFFF8A6E))
                    }
                }
            }
            com.zhaoxi.app.data.TownTheme.CHRISTMAS -> {
                // 圣诞树
                for (k in 0..3) { R(20f + k * 2.2f, 132f - k * 8f, 26f - k * 4.4f, 10f, Color(0xFF1E7A4D)) }
                R(30.4f, 132f, 4.4f, 8f, Color(0xFF6D4C41)); C(32.6f, 100f, 3f, Color(0xFFFFD86B))
                listOf(32f to 122f, 38f to 114f, 27f to 108f).forEach { (x, y) -> C(x, y, 1.8f, Color(0xFFFF6B6B)) }
                // 雪花
                for (k in 0..22) {
                    val sx = (k * 53f + t * 6f) % TOWN_W; val sy = (k * 31f + t * 11f) % TOWN_H
                    C(sx, sy, 1.3f, Color.White.copy(alpha = 0.75f))
                }
                lantern(400f, 116f)
            }
            com.zhaoxi.app.data.TownTheme.EASTER -> {
                // 彩蛋与小兔
                val eggs = listOf(200f to 238f, 212f to 240f, 356f to 230f, 362f to 232f)
                eggs.forEachIndexed { i, (ex, ey) -> O(ex, ey, 4f, 5.2f, listOf(Color(0xFFF2B8E8), Color(0xFFFFE27A), Color(0xFF9FE2BF), Color(0xFFB8C8FF))[i % 4]) }
                O(170f, 236f, 5f, 4f, Color(0xFFF7F2E7)); O(170f, 229f, 4f, 4f, Color(0xFFF7F2E7)); R(166f, 224f, 2f, 5f, Color(0xFFF7F2E7)); R(170f, 223f, 2f, 6f, Color(0xFFF7F2E7)); C(171.6f, 229f, 0.8f, Color(0xFF2B2118))
            }
            com.zhaoxi.app.data.TownTheme.HALLOWEEN -> {
                val eggs = listOf(180f to 232f, 300f to 234f, 460f to 220f)
                eggs.forEach { (px, py) -> O(px, py, 5f, 4.4f, Color(0xFFFF8A24)); C(px - 1.6f, py - 1f, 1f, Color(0xFF2B2118)); C(px + 1.6f, py - 1f, 1f, Color(0xFF2B2118)) }
            }
            else -> {}
        }
        // 生日蛋糕与气球拱门在广场西侧空地（NPC 在光照层之后统一绘制，避免被压住）
        val festInfo = com.zhaoxi.app.data.TownFestival.infoFor(java.time.LocalDate.now())
        if (festInfo != null) {
            // 木牌写清节日具体日期，不再只写一个「圣诞」字飘在天上
            R(402f, 158f, 96f, 28f, Color(0xFF8A5A34)); R(405f, 161f, 90f, 22f, Color(0xFFFFF5DC))
            T(festInfo.zh + " · " + festInfo.dateText.substringBefore("（").take(13), 450f, 175f, 5.8f, Color(0xFF7A3B1E), bold = true)
        }

        // ---------- v2.13 大地图精细扩建：路网 / 操场 / 套圈 / 北街新店 / 车站火车 / 镜湖栈桥 / 果园鸡舍蜂箱 / 12 块农田
        // 扩展道路网
        R(480f, 36f, 12f, 750f, Color(pal.road)); R(790f, 112f, 12f, 420f, Color(pal.road))
        R(0f, 36f, TOWN_W, 16f, Color(pal.road)); R(0f, 50f, TOWN_W, 2f, Color(pal.roadEdge))
        R(24f, 488f, 1210f, 16f, Color(pal.road)); R(48f, 736f, 1180f, 14f, Color(pal.road))
        R(232f, 52f, 18f, 60f, Color(pal.road))
        R(490f, 144f, 290f, 60f, Color(pal.plaza))

        // 东操场：四条跑道线 + 绿茵草坪 + 六名跑动的锻炼者
        O(636f, 170f, 64f, 36f, Color(0xFFC86A4A)); O(636f, 170f, 56f, 31f, Color(0xFFE0937B))
        O(636f, 170f, 48f, 26f, Color(0xFF4F9C62)); O(636f, 170f, 32f, 15f, Color(0xFF55A668))
        for (k in 0..5) {
            val ph = ((t * 0.22f + k * 0.16f) % 1f)
            val ax = 636f + cos(ph * 6.283f) * (53f - k % 2 * 6f); val ay = 170f + sin(ph * 6.283f) * (29f - k % 2 * 4f)
            C(ax, ay, 3.2f, listOf(Color(0xFFFFE27A), Color(0xFFFF8A6E), Color(0xFF67E8F9), Color(0xFFF2B8E8), Color.White, Color(0xFF95C9FF))[k])
        }
        T("东操场 · 跑步锻炼", 636f, 216f, 6.8f, Color(0xFFFFF4D8), bold = true)

        // 大风车（四叶持续转动）
        R(514f, 84f, 10f, 46f, Color(0xFFF3E8D2)); R(510f, 80f, 18f, 8f, Color(0xFF8A5A34))
        for (k in 0..3) {
            val a2 = t * 1.1f + k * 1.57f
            drawLine(Color(0xFFFFF4D8), Offset(sx(519f), sy(82f)), Offset(sx(519f + cos(a2) * 22f), sy(82f + sin(a2) * 22f)), strokeWidth = 4.2f * s)
            C(519f + cos(a2) * 20f, 82f + sin(a2) * 20f, 3f, Color(0xFFFFE27A))
        }
        T("风车丘", 519f, 140f, 6.5f, Color(0xFFFFF4D8), bold = true)

        // 套圈摊（柜台、奖品桩、地上的彩圈）
        R(548f, 188f, 38f, 6f, Color(0xFFB9803F)); R(552f, 178f, 30f, 10f, Color(0xFFFFE4A8))
        listOf(555f to Color(0xFFFF6B6B), 566f to Color(0xFF2F8F83), 577f to Color(0xFF8A4FD6)).forEach { (px, pc) -> R(px - 2f, 172f, 4f, 16f, pc) }
        drawOval(Color(0xFFFF8A6E), Offset(sx(553f), sy(196f)), Size(8f * s, 4f * s), style = Stroke(1.4f * s))
        drawOval(Color(0xFF67E8F9), Offset(sx(568f), sy(198f)), Size(8f * s, 4f * s), style = Stroke(1.4f * s))
        T("套圈摊", 566f, 213f, 6f, Color(0xFF3B2A18), bold = true)

        // 新增建筑（与地图规格同源绘制，含面包房 / 书店 / 花房 / 车站 / 谷仓 / 农具棚 / 鸡舍）
        TownMapSpec.buildings.forEach { b ->
            when (b.en) {
                "Barn" -> {
                    val bx0 = b.x - b.w / 2f; val by0 = b.baseY - b.h
                    R(bx0, by0 + 14f, b.w, b.h - 14f, Color(0xFFC94F3D))
                    drawContext.canvas.nativeCanvas.drawPath(android.graphics.Path().apply {
                        moveTo(sx(bx0 - 5f), sy(by0 + 16f)); lineTo(sx(b.x), sy(by0 - 8f)); lineTo(sx(bx0 + b.w + 5f), sy(by0 + 16f)); close()
                    }, android.graphics.Paint().apply { color = android.graphics.Color.parseColor(b.roof); isAntiAlias = true })
                    R(b.x - 12f, b.baseY - 25f, 24f, 25f, Color(0xFF5B2A22)); R(b.x - 8f, b.baseY - 21f, 16f, 17f, Color(0xFF8A3B2E))
                    T("谷仓", b.x, b.baseY + 12f, 6.8f, Color(0xFFFFF3D6), bold = true)
                }
                else -> house(b.x, b.baseY, b.w, b.h, parseHex(b.roof, Teal), parseHex(b.wall, CardWhite), b.zh, b.en, true, Color(0xFFFFD86B), true, false)
            }
        }
        // 车站环线小火车：三节车厢沿椭圆铁轨绕行
        run {
            val tcx = 1025f; val tcy = 146f
            drawOval(Color(0xFF7A6B52), Offset(sx(tcx - 76f), sy(tcy - 15f)), Size(152f * s, 30f * s), style = Stroke(1.8f * s))
            drawOval(Color(0xFFCFC4A4), Offset(sx(tcx - 72f), sy(tcy - 12f)), Size(144f * s, 24f * s), style = Stroke(1.2f * s))
            for (car in 0..2) {
                val a = -t * 0.55f - car * 0.28f
                val x = tcx + cos(a) * 72f; val y = tcy + sin(a) * 12f
                R(x - 7f, y - 5f, 14f, 7f, if (car == 0) Color(0xFF2F8F83) else Color(0xFFE0A33B))
                R(x - 4f, y - 4f, 8f, 2.5f, Color(0xFFDDF4FA))
            }
        }
        // 星愿神社红色鸟居
        R(1142f, 78f, 66f, 6f, Color(0xFFD63A2F)); R(1148f, 89f, 54f, 4f, Color(0xFFD63A2F)); R(1152f, 84f, 5f, 28f, Color(0xFFB52920)); R(1193f, 84f, 5f, 28f, Color(0xFFB52920))

        // 新地图树木（苹果树挂红果、花街树开粉花）与路灯
        TownMapSpec.trees.forEach { tr ->
            tree(tr.x, tr.y, tr.scale)
            if (tr.kind == 2) {
                listOf(-4f to -5f, 4f to -3f, 0f to 1f, 5f to -8f).forEach { (dx, dy) -> C(tr.x + dx * tr.scale, tr.y + dy * tr.scale, 1.7f, Color(0xFFE8483F)) }
            } else if (tr.kind == 1) {
                listOf(-5f to -3f, 4f to -6f, 1f to 0f).forEach { (dx, dy) -> C(tr.x + dx, tr.y + dy, 1.8f, Color(0xFFFFD6E4)) }
            }
        }
        TownMapSpec.lamps.forEach { (lx, ly) ->
            R(lx - 1.1f, ly, 2.2f, 15f, Color(0xFF33403B)); C(lx, ly, 3.6f, if (dark) Color(0xFFFFE9A8) else Color(0xFFF0E9D6))
        }

        // 镜湖：湖岸线、波光涟漪、木栈桥、小船、芦苇、鸭子
        run {
            val lk = TownMapSpec.waters[1]
            O(lk.x, lk.y, lk.rx + 5f, lk.ry + 4f, Color(0xFF9FD08E)); O(lk.x, lk.y, lk.rx, lk.ry, Color(0xFF58B7DA))
            O(lk.x - 12f, lk.y - 8f, lk.rx * .72f, lk.ry * .62f, Color(0xFF7CCBE8))
            for (k in 0..3) {
                val ph = ((t * 0.28f + k * 0.25f) % 1f)
                drawOval(Color(0x99E0F7FF), Offset(sx(lk.x - lk.rx * ph * 0.7f), sy(lk.y - lk.ry * ph * 0.45f)), Size(lk.rx * 1.4f * ph * s, lk.ry * 0.9f * ph * s), style = Stroke(1f * s))
            }
            R(896f, 342f, 74f, 18f, Color(0xFF9C6B3C)); for (p in 0..10) R(900f + p * 6.6f, 342f, 2f, 18f, Color(0xFF7A5230))
            R(899f, 336f, 3f, 8f, Color(0xFF5B3A22)); R(964f, 336f, 3f, 8f, Color(0xFF5B3A22))
            val boatX = 1055f + sin(t * 0.35f) * 24f; val boatY = 368f + cos(t * 0.7f) * 8f
            O(boatX, boatY, 13f, 5f, Color(0xFF8A5A34)); O(boatX, boatY - 1f, 10f, 3f, Color(0xFFC58B52)); R(boatX - 1f, boatY - 12f, 1.4f, 12f, Color(0xFF5B3A22))
            for (k in 0..7) { R(1120f + k * 4f, 298f + (k % 3), 1.2f, 13f, Color(0xFF5A8F46)); C(1120.6f + k * 4f, 297f + (k % 3), 1.4f, Color(0xFF9C6B3C)) }
            O(1010f, 350f, 4f, 2.5f, Color(0xFFFFF4D8)); C(1014f, 348f, 2f, Color(0xFFFFF4D8)); C(1015f, 348f, 0.8f, Color(0xFFFFA62B))
            T("镜湖 · 栈桥钓鱼 / 坐小船", 1045f, 432f, 7f, Color(0xFFFFFDF2), bold = true)
        }

        // 鸡舍围栏（留出门口可走进鸡群）、啄米小鸡、蜂箱蜜蜂、随风摆臂的稻草人、草垛箩筐
        run {
            for (fx in 680..800 step 15) { R(fx.toFloat(), 542f, 2.4f, 9f, Color(0xFFA97B4A)); if (fx < 706 || fx > 732) R(fx.toFloat(), 646f, 2.4f, 9f, Color(0xFFA97B4A)) }
            R(680f, 545f, 120f, 2f, Color(0xFFB98A55)); R(680f, 549f, 120f, 2f, Color(0xFFB98A55))
            R(680f, 649f, 26f, 2f, Color(0xFFB98A55)); R(733f, 649f, 67f, 2f, Color(0xFFB98A55))
            for (i in 0..5) {
                val hx = 702f + i * 14f + sin(t * 1.1f + i * 2f) * 7f
                val hy = 612f + cos(t * 1.4f + i * 1.3f) * 12f
                val peck = abs(sin(t * 6f + i)) * 1.5f
                O(hx, hy, 4.5f, 3.2f, Color(0xFFFFF3DA)); C(hx + 3.6f, hy - 2f + peck * .4f, 2.4f, Color(0xFFFFF3DA))
                C(hx + 3.6f, hy - 4.2f + peck * .4f, 1.1f, Color(0xFFE8563F)); R(hx + 5.4f, hy - 2f + peck * .4f, 2f, 1.2f, Color(0xFFFFB300))
            }
            T("自由鸡舍（捡鸡蛋）", 735f, 668f, 6.2f, Color(0xFFFFFDF2), bold = true)
            for (b in 0..2) {
                val bx = 596f + b * 13f; val by = 638f + (b % 2) * 5f
                R(bx - 4f, by - 9f, 8f, 10f, Color(0xFFE8B74E)); R(bx - 5f, by - 11f, 10f, 3f, Color(0xFF9C6B3C)); R(bx - 2f, by - 3f, 4f, 1.5f, Color(0xFF3A2A1C))
                for (m in 0..2) { val ang = t * 4f + b + m * 2f; C(bx + cos(ang) * 9f, by - 13f + sin(ang * 1.3f) * 5f, 1.2f, Color(0xFF2B2118)); C(bx + cos(ang) * 9f, by - 13.8f + sin(ang * 1.3f) * 5f, 1f, Color(0xDDFFFFFF)) }
            }
            T("蜂箱（取蜂蜜）", 612f, 658f, 6f, Color(0xFFFFFDF2), bold = true)
            val wave = sin(t * 2.2f) * 3f
            R(834f, 524f, 3f, 24f, Color(0xFF7A5230)); R(824f, 532f + wave * .3f, 24f, 2.6f, Color(0xFF7A5230))
            R(828f, 529f, 14f, 12f, Color(0xFF4E8FBF)); R(831f, 534f, 4f, 4f, Color(0xFFFFD86B))
            C(835.5f, 522f, 4.5f, Color(0xFFE8C89A)); R(828f, 516f, 15f, 3f, Color(0xFFD8B356)); R(831f, 512f, 9f, 5f, Color(0xFFD8B356))
            O(790f, 706f, 9f, 6f, Color(0xFFE3C56E)); O(790f, 701f, 7f, 5f, Color(0xFFF0D788))
            R(792f, 528f, 10f, 7f, Color(0xFFB9803F)); R(806f, 530f, 9f, 6f, Color(0xFF9C6B3C))
            R(1200f, 540f, 7f, 6f, Color(0xFF5A8FBF)); C(1197f, 542f, 2.5f, Color(0xFF5A8FBF))
            T("朝夕大农场 · 12 块生态菜畦", 1005f, 520f, 8f, Color(0xFFFFFDF2), bold = true)
        }

        // 12 块独立农田：木框土垄、湿度、灌溉渠、五阶段生长形态、成熟金光
        run {
            R(828f, 596f, 342f, 2.4f, Color(0xCC67BFE0)); R(828f, 652f, 342f, 2.4f, Color(0xCC67BFE0))
            val nowMs = wallMs
            TownMapSpec.plots.forEach { pl ->
                val fp0 = farmPlots.firstOrNull { it.index == pl.i } ?: com.zhaoxi.app.data.FarmPlot(pl.i)
                val fp = com.zhaoxi.app.data.TownFarmLogic.settle(fp0, nowMs)
                val st = if (fp.cropId.isBlank()) -1 else kotlin.math.floor(fp.growth).toInt().coerceIn(0, 4)
                val x = pl.x; val y = pl.y
                R(x - 36f, y - 15f, 72f, 30f, Color(0xFF8E6B42))
                R(x - 33f, y - 12f, 66f, 24f, if (fp.watered) Color(0xFF5A3922) else Color(0xFF764D2D))
                for (r in 0..2) R(x - 30f, y - 7f + r * 7f, 60f, 1.6f, if (fp.watered) Color(0xFF422816) else Color(0xFF5E3C22))
                R(x - 38f, y - 17f, 11f, 7f, Color(0xFFF7F0D8)); T("${pl.i + 1}", x - 32.5f, y - 11.5f, 4.6f, Color(0xFF5A3A20), bold = true)
                if (st >= 0) {
                    val crop = com.zhaoxi.app.data.farmCropOf(fp.cropId)
                    val sway = sin(t * 2.2f + pl.i) * 1.2f
                    for (k in 0 until 5) {
                        val cx = x - 24f + k * 12f; val cy = y + if (k % 2 == 0) -3f else 4f
                        when (st) {
                            0 -> { C(cx, cy, 1.4f, Color(0xFFEAD8A4)) }
                            1 -> {
                                R(cx - 0.7f, cy - 4f, 1.4f, 4.2f, Color(0xFF4E9B54))
                                O(cx - 2f, cy - 4f, 2.4f, 1.4f, Color(0xFF7BD66F)); O(cx + 2f, cy - 5f, 2.4f, 1.4f, Color(0xFF7BD66F))
                            }
                            else -> {
                                val h = if (st == 2) 7f else if (st == 3) 10f else 12f
                                R(cx - 0.8f, cy - h, 1.6f, h, Color(0xFF3F8F4A))
                                O(cx - 3f + sway * .3f, cy - h * .5f, 3.6f, 2f, Color(0xFF57B85E))
                                O(cx + 3f + sway * .3f, cy - h * .72f, 3.6f, 2f, Color(0xFF6EC66E))
                                if (st == 3) C(cx + sway * .4f, cy - h, 2.2f, Color(0xFFFFF1A8))
                                if (st == 4) {
                                    val prodColor = when (crop.id) {
                                        "tomato" -> Color(0xFFE8483F); "strawberry" -> Color(0xFFE42E4B)
                                        "carrot" -> Color(0xFFF28C28); "pumpkin" -> Color(0xFFF09B24); else -> Color(0xFFC69B5A)
                                    }
                                    if (crop.id == "pumpkin") O(cx + sway * .3f, cy - 3f, 4.6f, 3.8f, prodColor)
                                    else { C(cx - 1.5f + sway * .3f, cy - h * .42f, 2.8f, prodColor); C(cx + 2f + sway * .3f, cy - h * .35f, 2.4f, prodColor) }
                                    C(cx - 2f, cy - h * .5f, 0.8f, Color.White.copy(alpha = 0.7f))
                                }
                            }
                        }
                    }
                    if (st == 4) {
                        val tw = (sin(t * 5f + pl.i) + 1f) * 0.5f
                        C(x + 27f, y - 13f, 2f + tw * 2f, Color(0xFFFFEC6E).copy(alpha = 0.45f + tw * 0.5f))
                        T("可收", x + 8f, y - 17f, 5f, Color(0xFF1E7A4D), bold = true)
                    }
                }
            }
        }

        // ---------- 昼夜光照
        val light = lightAt(minute)
        val tint = light.first; val la = light.second
        if (la > 0.005f) {
            val l = sx(0f).coerceAtLeast(0f); val tp = sy(0f).coerceAtLeast(0f)
            val r = sx(TOWN_W).coerceAtMost(size.width); val b = sy(TOWN_H).coerceAtMost(size.height)
            if (r > l && b > tp) drawRect(tint.copy(alpha = la), Offset(l, tp), Size(r - l, b - tp))
        }
        if (dark) {
            for ((lx, ly) in lamps) {
                C(lx, ly + 1.6f, 16f, Color(0xFFFFD98A).copy(alpha = 0.24f))
                C(lx, ly + 1.6f, 7f, Color(0xFFFFF0C0).copy(alpha = 0.58f))
            }
        }

        // ---------- 近处互动点高亮（居民自己的高亮画在脚下）
        if (nearId != null && !nearId.startsWith("agent:")) {
            townSpots().firstOrNull { it.id == nearId }?.let { h ->
                val pulse = 0.5f + 0.5f * sin(t * 4f)
                drawCircle(Color(0xFFFFF27A).copy(alpha = 0.30f + 0.25f * pulse), radius = (12f + pulse * 4f) * s, center = Offset(sx(h.x), sy(h.y - 10f)), style = Stroke(1.6f * s))
            }
        }

        // ---------- 居民（按 y 排序保证前后遮挡自然）
        val nowMs = wallMs
        fun agentSprite(p: Person) {
            val d = p.def
            val bob = if (p.walking) abs(sin(t * 10f + p.index)) * 1.4f else sin(t * 2.2f + p.index) * 0.35f
            val by = p.y - bob
            O(p.x, p.y + 2f, 9f, 3f, Color(0x44203020))
            val s2 = 1.24f
            fun B(dx: Float, dy: Float, bw: Float, bh: Float, c: Color) = R(p.x + dx * s2, by + dy * s2, bw * s2, bh * s2, c)
            val swing = if (p.walking) sin(t * 10f + p.index) * 1.8f else 0f
            B(-3.4f + swing * 0.3f, -4f, 2.8f, 4.4f, Color(d.pants)); B(0.6f - swing * 0.3f, -4f, 2.8f, 4.4f, Color(d.pants))
            B(-4.6f, -13.2f, 9.2f, 9.4f, Color(d.shirt)); B(-2.2f, -12.4f, 4.4f, 6.4f, Color(d.shirt).copy(alpha = 0.5f))
            B(-6.6f, -12.2f + swing * 0.5f, 2.2f, 5.2f, Color(d.skin)); B(4.4f, -12.2f - swing * 0.5f, 2.2f, 5.2f, Color(d.skin))
            B(-4.2f, -20.4f, 8.6f, 7.8f, Color(d.skin))
            B(-5.0f, -22.0f, 10.0f, 3.4f, Color(d.hair))
            if (p.facing < 0) B(3.2f, -20.4f, 2f, 4.4f, Color(d.hair))
            if (d.hat) { B(-6.4f, -23.6f, 12.8f, 2.2f, Color(0xFF5D4037)); B(-3.8f, -25.6f, 7.6f, 2.2f, Color(0xFF6D4C41)) }
            B(if (p.facing > 0) 1.4f else -2.6f, -17.6f, 1.3f, 1.7f, Color(0xFF1E1A17))
            // 名字牌 + 对话气泡（睡着时只显示 z z，走近了才显示名字）
            val asleep = p.isAsleep
            val nearMe = (p.x - px) * (p.x - px) + (p.y - py) * (p.y - py) < 75f * 75f
            val lv = com.zhaoxi.app.town.affinityLevel(p.affinity)
            val nameLabel = AppLang.t(d.zh, d.en) + if (lv >= 2) " " + "♥".repeat(lv - 1) else ""
            if (!asleep || nearMe) pill(nameLabel, p.x, by - 27f, 6.4f, Color(0xCC0B1F20), Color(0xFFFFF4C9), bold = true)
            else T("z z", p.x, by - 24f, 6.2f, Color(0xDDE8FF).copy(alpha = 0.85f), bold = true)
            val bub = agents.activeBubble(p, nowMs)
            if (bub != null) pill(AppLang.t(bub.zh, bub.en), p.x, by - 38f, 6.8f, Color(0xF2F7F4EC), Color(0xFF1B2A24))
            if (nearId == "agent:" + d.id) {
                val pulse = 0.5f + 0.5f * sin(t * 4f)
                drawOval(Color(0xFFFFF27A).copy(alpha = 0.35f + 0.25f * pulse), Offset(sx(p.x - 11f), sy(p.y - 3f)), Size(22f * s, 8f * s), style = Stroke(1.6f * s))
            }
        }
        agents.people.filter { it.locId != "dorm" }.sortedBy { it.y }.forEach { agentSprite(it) }

        // 五位小镇特色居民（持续在自己岗位附近走动，有朝向、摆腿与问候气泡）
        TownMapSpec.localNpcs.forEachIndexed { i, n ->
            val nt = t * 0.36f + i * 1.7f
            val nx = n.x + sin(nt) * n.rx; val ny = n.y + sin(nt * 1.9f) * n.ry
            val ndir = if (cos(nt) >= 0f) 1 else -1
            val shirt = parseHex(n.color, Teal)
            val bob = abs(sin(t * 9f + i)) * 1.1f
            val by = ny - bob
            O(nx, ny + 2f, 8f, 3f, Color(0x44203020))
            val sw = sin(t * 9f + i) * 1.8f
            R(nx - 4f + sw * .3f, by - 5f, 3f, 5f, Color(0xFF33465E)); R(nx + 1f - sw * .3f, by - 5f, 3f, 5f, Color(0xFF33465E))
            R(nx - 5.5f, by - 16f, 11f, 11f, shirt); R(nx - 7.5f, by - 15f + sw * .5f, 2.2f, 5.5f, Color(0xFFF2C9A0)); R(nx + 5.3f, by - 15f - sw * .5f, 2.2f, 5.5f, Color(0xFFF2C9A0))
            R(nx - 4.6f, by - 25f, 9.2f, 9f, Color(0xFFF2C9A0)); R(nx - 5.2f, by - 26.5f, 10.4f, 3.8f, Color(0xFF3B2A22))
            R(nx + if (ndir > 0) 1.8f else -3f, by - 22f, 1.4f, 1.8f, Color(0xFF1E1A17))
            if (nearId == "local:" + n.id) drawOval(Color(0x88FFF27A), Offset(sx(nx - 12f), sy(ny - 3f)), Size(24f * s, 8f * s))
            pill(n.name + " · " + AppLang.t(when (n.role) { "farm" -> "田"; "bakery" -> "烘焙"; "flower" -> "花"; "station" -> "站长"; else -> "守社" }, n.role.take(3)), nx, by - 29f, 6.2f, Color(0xD914231D), Color(0xFFFFF3C4), bold = true)
            if (sin(t * 0.45f + i * 2.1f) > 0.92f) pill(n.greet.take(12), nx, by - 41f, 6f, Color(0xF5F7F4EC), Color(0xFF1B2A24))
        }

        // 生日帽专属 NPC：头顶直接写寿星名字、尖顶派对帽与绒球，绕蛋糕走动
        if (birthdays.isNotEmpty()) {
            val bx = 180f; val by = 200f
            // 气球拱门（10 只彩色气球飘动）
            for (k in 0..10) {
                val a = 3.14159f + (k / 10f) * 3.14159f
                val ax = bx + cos(a) * 46f; val ay = by - 8f + sin(a) * 44f + sin(t * 1.7f + k) * 1.6f
                drawLine(Color(0xCCFFFFFF), Offset(sx(ax), sy(ay + 5f)), Offset(sx(bx + cos(a) * 38f), sy(by - 8f + sin(a) * 36f)), strokeWidth = 0.7f * s)
                O(ax, ay, 5f, 5.6f, listOf(Color(0xFFFF6B6B), Color(0xFFFFD86B), Color(0xFF67E8F9), Color(0xFFF2B8E8), Color(0xFF9FE2BF))[k % 5])
                C(ax - 1.4f, ay - 1.8f, 1.2f, Color.White.copy(alpha = 0.6f))
            }
            // 蛋糕桌与双层蛋糕、蜡烛火苗
            O(bx, by + 7f, 26f, 5f, Color(0x55203020)); R(bx - 24f, by - 1f, 48f, 6f, Color(0xFFB9803F))
            R(bx - 20f, by - 12f, 40f, 11f, Color(0xFFFFF1D6)); R(bx - 15f, by - 21f, 30f, 10f, Color(0xFFFFB8CA))
            for (c in 0..4) C(bx - 14f + c * 7f, by - 12f, 2f, Color(0xFFFF5A5A))
            for (c in 0..2) {
                R(bx - 9f + c * 8f, by - 31f, 2f, 10f, listOf(Color(0xFF67E8F9), Color(0xFFFFD86B), Color(0xFFF2B8E8))[c])
                C(bx - 8f + c * 8f, by - 33f + sin(t * 8f + c) * 0.8f, 2.2f, Color(0xFFFFB300))
                C(bx - 8f + c * 8f, by - 33f, 1.1f, Color(0xFFFFF6B0))
            }
            pill("🎂 " + birthdays.joinToString("、") { it.name.take(6) } + " 生日快乐", bx, by - 44f, 6.8f, Color(0xE8B62A42), Color(0xFFFFF7C8), bold = true)
            // 派对飘落彩纸
            for (k in 0..15) {
                val fall = ((t * 18f + k * 13f) % 62f)
                R(bx - 48f + (k * 23 % 96), by - 70f + fall, 2.4f, 3.6f, listOf(Color(0xFFFF6B6B), Color(0xFFFFD86B), Color(0xFF67E8F9), Color(0xFFDDF26B))[k % 4])
            }
            // 每位寿星一个专属 NPC（戴生日帽、名牌写名字、绕蛋糕走）
            birthdays.take(4).forEachIndexed { i, b ->
                val ppos = birthdayNpcWorldPos(i, wallMs)
                val movingBob = abs(sin(t * 9f + i * 2f)) * 1.2f
                val pyB = ppos.y - movingBob
                val pdir = if (cos(t * 0.75f + i * 2.1f) >= 0f) 1 else -1
                O(ppos.x, ppos.y + 2f, 9f, 3f, Color(0x44203020))
                val sw2 = sin(t * 9f + i * 2f) * 2f
                R(ppos.x - 4.2f + sw2 * .3f, pyB - 5f, 3f, 5f, Color(0xFF2C3E55)); R(ppos.x + 1.2f - sw2 * .3f, pyB - 5f, 3f, 5f, Color(0xFF3A5273))
                val bshirt = listOf(Color(0xFFFF7A8A), Color(0xFF6C63FF), Color(0xFFFF9A3D), Color(0xFF2F8F83))[i % 4]
                R(ppos.x - 6f, pyB - 17f, 12f, 12f, bshirt)
                R(ppos.x - 8f, pyB - 16f + sw2 * .5f, 2.2f, 5.5f, Color(0xFFF5CDA6)); R(ppos.x + 5.8f, pyB - 16f - sw2 * .5f, 2.2f, 5.5f, Color(0xFFF5CDA6))
                R(ppos.x - 4.6f, pyB - 26f, 9.2f, 9f, Color(0xFFF5CDA6)); R(ppos.x - 5.2f, pyB - 27.5f, 10.4f, 3.4f, Color(0xFF3A2A22))
                R(ppos.x + if (pdir > 0) 1.5f else -2.8f, pyB - 23f, 1.4f, 1.8f, Color(0xFF1E1A17))
                // 彩色尖顶生日帽（三角形）+ 白绒球 + 条纹
                val hatColor = listOf(Color(0xFFFF4D6D), Color(0xFF4CC9F0), Color(0xFF9B5DE5), Color(0xFFFFB703))[i % 4]
                drawContext.canvas.nativeCanvas.drawPath(android.graphics.Path().apply {
                    moveTo(sx(ppos.x - 6.5f), sy(pyB - 27f)); lineTo(sx(ppos.x + 6.5f), sy(pyB - 27f)); lineTo(sx(ppos.x), sy(pyB - 40f)); close()
                }, android.graphics.Paint().apply { color = hatColor.toArgb(); isAntiAlias = true })
                R(ppos.x - 3f, pyB - 32f, 6f, 1.6f, Color(0xFFFFE27A))
                C(ppos.x, pyB - 40f, 2.1f, Color.White)
                if (nearId == "bdayNpc:$i") drawOval(Color(0x88FFF27A), Offset(sx(ppos.x - 13f), sy(ppos.y - 3f)), Size(26f * s, 9f * s), style = Stroke(2f * s))
                pill("🎂 ${b.name.take(10)}", ppos.x, pyB - 43f, 6.6f, Color(0xEBB62A42), Color(0xFFFFF7C8), bold = true)
                if (nearId == "bdayNpc:$i") pill("点我送祝福", ppos.x, pyB - 55f, 6f, Color(0xEEFFF8E7), Color(0xFF7A2E1D))
            }
        }

        // 在线同房玩家：按各自实时位置平滑移动、摆腿、表情气泡与专注条
        peers.take(24).forEachIndexed { i, pr ->
            val ppx = pr.x; val ppy = pr.y
            val pm = pr.moving && !pr.focusing
            val pbob = if (pm) abs(sin(t * 10f + i)) * 1.4f else 0f
            val pby = ppy - pbob
            O(ppx, ppy + 2f, 9f, 3f, Color(0x44203020))
            val shirtC = parseHex(pr.color, Teal)
            val swp = if (pm) sin(t * 10f + i) * 1.8f else 0f
            R(ppx - 4.2f + swp * .3f, pby - 5f, 3f, 5f, Color(0xFF2C3E55)); R(ppx + 1.2f - swp * .3f, pby - 5f, 3f, 5f, Color(0xFF3A5273))
            R(ppx - 6f, pby - 17f, 12f, 12f, if (pr.focusing) Color(0xFF4F6FBF) else shirtC)
            R(ppx - 8f, pby - 16f + swp * .5f, 2.2f, 5.5f, Color(0xFFF5CDA6)); R(ppx + 5.8f, pby - 16f - swp * .5f, 2.2f, 5.5f, Color(0xFFF5CDA6))
            R(ppx - 4.6f, pby - 26f, 9.2f, 9f, Color(0xFFF5CDA6)); R(ppx - 5.2f, pby - 27.6f, 10.4f, 3.6f, Color(0xFF2A1F1A))
            R(ppx + if (pr.dir >= 0) 1.5f else -2.8f, pby - 23f, 1.3f, 1.7f, Color(0xFF1E1A17))
            val tagSrc = when (pr.source) { "web" -> "·网页"; "cloud" -> "·云"; else -> "" }
            pill(pr.name.take(10) + tagSrc + (if (pr.focusing) " · 专注" else ""), ppx, pby - 29f, 6.2f, Color(0xCC1B2A4A), Color(0xFFE9F4FF), bold = true)
            if (pr.action.isNotBlank()) pill(pr.action, ppx, pby - 40f, 7f, Color(0xF5F7F4EC), Color(0xFF14231D), bold = true)
            if (nearId == "peer:$i") drawOval(Color(0x88FFF27A), Offset(sx(ppx - 12f), sy(ppy - 3f)), Size(24f * s, 8f * s))
        }

    }
}

private fun DrawScope.drawIndoorTownScene(
    env: TownDrawEnv, scene: TownScene, running: Boolean, paused: Boolean, progress: Float, enforced: Boolean, owned: Set<String>, t: Float
) {
    with(env) {
        // ============================================== 室内场景（360×240）
        drawRect(Color(0xFF14231D), size = size)
        drawRect(Color(0xFF7FBF63), Offset(ox, oy), Size(360f * s, 240f * s))
        val cfg = when (scene) {
            TownScene.WORKSHOP -> SceneCfg(Color(0xFF5C4632), Color(0xFFC9A77A), Color(0xFF8A5A34), "木工坊", "Carpentry")
            TownScene.KILN -> SceneCfg(Color(0xFF6B3E2E), Color(0xFFB98B6B), Color(0xFFC4693E), "陶窑", "Kiln")
            TownScene.WEAVING -> SceneCfg(Color(0xFF4A3F63), Color(0xFFC7B8D6), Color(0xFF8A5AA8), "织造坊", "Weaving")
            TownScene.SHOP -> SceneCfg(Color(0xFF244A47), Color(0xFFA8C9C2), Color(0xFF2F7E78), "巧工阁", "Gadget Shop")
            TownScene.STAR -> SceneCfg(Color(0xFF1E2A4A), Color(0xFF2E3B63), Color(0xFF3D5DBF), "星象台", "Observatory")
            TownScene.CAFE_IN -> SceneCfg(Color(0xFF4A3528), Color(0xFFD8B98F), Color(0xFFB9803F), "咖啡馆", "Café")
            TownScene.CANTEEN_IN -> SceneCfg(Color(0xFF3F4A3A), Color(0xFFD9C9AE), Color(0xFFB03A2E), "食堂", "Canteen")
            else -> SceneCfg(Color(0xFF5C4632), Color(0xFFC9A77A), Color(0xFF8A5A34), "", "")
        }
        val wall = cfg.a; val floor = cfg.b; val accent = cfg.c
        R(0f, 0f, 360f, 240f, wall)
        R(18f, 54f, 324f, 176f, floor)
        for (i in 0..10) R(18f + i * 29.5f, 54f, 1.2f, 176f, Color(0x22000000))
        for (j in 0..5) R(18f, 54f + j * 29.5f, 324f, 1.2f, Color(0x22000000))
        R(18f, 52f, 324f, 4f, Color(0xFF14231D).copy(alpha = 0.5f))
        R(156f, 218f, 48f, 14f, Color(0xFF3A2A1C)); R(158f, 220f, 44f, 10f, Color(0xFFE6D3A3))
        T(AppLang.t("出口 · 回到小镇", "Exit · to town"), 180f, 213f, 7f, Color.White.copy(alpha = 0.8f), bold = true)
        T(AppLang.t(cfg.d, cfg.e), 180f, 34f, 15f, Color(0xFFF7F4EC), bold = true)
        T("· " + AppLang.t("点地面走动，靠近后按互动", "Tap ground to walk, then Act nearby") + " ·", 180f, 47f, 6.6f, Color.White.copy(alpha = 0.55f))

        when (scene) {
            TownScene.WORKSHOP -> {
                R(40f, 62f, 92f, 34f, Color(0xFFB9803F)); R(42f, 64f, 88f, 30f, Color(0xFFE0C08A))
                for (k in 0..4) {
                    val gx = 52f + k * 16f
                    R(gx, 69f, 4f, 15f, Color(0xFF7A7F86)); R(gx - 3f, 66f, 10f, 4f, Color(0xFF6B4A2E))
                }
                T(AppLang.t("工具墙", "Tool wall"), 86f, 107f, 6.6f, Color(0xFFF2E3C4).copy(alpha = 0.9f))
                val working = running && !paused
                O(180f, 142f, 58f, 8f, Color(0x55203020))
                R(122f, 96f, 116f, 14f, Color(0xFF8A5A34)); R(122f, 110f, 116f, 34f, Color(0xFFA66A2E))
                R(132f, 116f, 38f, 20f, Color(0xFF6B4A2E)); R(184f, 116f, 40f, 8f, Color(0xFF6B4A2E))
                R(126f, 144f, 8f, 12f, Color(0xFF5B3A22)); R(226f, 144f, 8f, 12f, Color(0xFF5B3A22))
                R(196f, 102f, 28f, 5f, Color(0xFFE8C89A)); R(200f, 106f, 24f, 4f, Color(0xFFD4B07E))
                C(160f, 109f, 2.2f, Color(0xFFF2D8A8)); C(166f, 107f, 1.6f, Color(0xFFE8C89A))
                if (working) {
                    val ph = (t * 2.2f) % 1f
                    for (k in 0..4) {
                        val ang = k * 1.3f + t * 4f
                        C(178f + cos(ang) * (8f + ph * 16f), 102f + sin(ang) * (5f + ph * 12f), 1.4f - ph * 0.6f,
                            if (k % 2 == 0) Color(0xFFFFD86B) else Color(0xFFFF9A4A))
                    }
                    R(142f, 86f, 76f, 6f, Color(0xAA14231D))
                    R(142f, 86f, 76f * progress.coerceIn(0f, 1f), 6f, if (enforced) Coral else Lime)
                    T(if (paused) AppLang.t("已暂停", "Paused") else AppLang.t("开工中 ${(progress * 100).toInt()}%", "Working ${(progress * 100).toInt()}%"), 180f, 82f, 6.4f, Color.White, bold = true)
                } else {
                    R(146f, 84f, 68f, 10f, Color(0xCC14231D))
                    T(AppLang.t("走到这里按「互动」开工", "Come here and press Act to start"), 180f, 91f, 6.4f, Color(0xFFDDF26B), bold = true)
                }
                T(AppLang.t("刨床", "Workbench"), 180f, 162f, 7.4f, Color(0xFF3B2A18), bold = true)
                R(262f, 76f, 54f, 10f, Color(0xFF9C6B3C)); R(266f, 86f, 48f, 10f, Color(0xFFB9803F)); R(270f, 96f, 42f, 10f, Color(0xFFA66A2E))
                T(AppLang.t("木料", "Lumber"), 289f, 114f, 6.6f, Color.White.copy(alpha = 0.75f))
            }
            TownScene.KILN -> {
                O(112f, 150f, 48f, 9f, Color(0x55203020))
                R(68f, 92f, 88f, 60f, Color(0xFFB5643C)); R(76f, 84f, 72f, 12f, Color(0xFF8A4A2E))
                R(92f, 112f, 40f, 28f, Color(0xFF2A1A12)); R(98f, 118f, 28f, 18f, Color(0xFFFF9A4A))
                val flame = 0.5f + 0.5f * sin(t * 5f)
                O(112f, 128f, 9f + flame * 2f, 6f + flame * 2f, Color(0xFFFFD86B))
                for (k in 0..2) {
                    val ph = ((t * 0.6f + k * 0.33f) % 1f)
                    C(112f + sin(ph * 6f) * 3f, 78f - ph * 16f, 2.4f - ph * 1.2f, Color(0xFFE4E4DC).copy(alpha = 0.5f * (1f - ph)))
                }
                T(AppLang.t("窑炉", "Kiln"), 112f, 162f, 7.4f, Color.White.copy(alpha = 0.9f), bold = true)
                R(214f, 72f, 92f, 8f, Color(0xFF9C6B3C)); R(214f, 104f, 92f, 8f, Color(0xFF9C6B3C)); R(214f, 62f, 4f, 58f, Color(0xFF7A5230)); R(302f, 62f, 4f, 58f, Color(0xFF7A5230))
                val pots = listOf("#C4693E", "#A45A3A", "#6C63FF", "#2F8F83")
                for (k in 0..3) {
                    val px2 = 228f + k * 21f
                    O(px2, 101f, 6f, 3f, parseHex(pots[k], Teal)); R(px2 - 5f, 88f, 10f, 13f, parseHex(pots[k], Teal)); R(px2 - 3f, 85f, 6f, 3f, parseHex(pots[k], Teal).copy(alpha = 0.8f))
                }
                T(AppLang.t("陶器架", "Pottery shelf"), 260f, 124f, 6.6f, Color.White.copy(alpha = 0.75f))
                C(180f, 180f, 13f, Color(0xFF8A6A55)); C(180f, 180f, 8f, Color(0xFFC7A27E)); C(180f, 180f, 4f, Color(0xFFA87A55))
                T(AppLang.t("拉坯机", "Potter's wheel"), 180f, 202f, 6.6f, Color.White.copy(alpha = 0.7f))
            }
            TownScene.WEAVING -> {
                O(118f, 150f, 46f, 8f, Color(0x55203020))
                R(76f, 86f, 6f, 62f, Color(0xFF7A5230)); R(156f, 86f, 6f, 62f, Color(0xFF7A5230)); R(76f, 84f, 86f, 6f, Color(0xFF9C6B3C))
                for (k in 0..9) R(86f + k * 7f, 92f, 1.6f, 46f, if (k % 2 == 0) Color(0xFFE8DCC4) else Color(0xFFD65DB1).copy(alpha = 0.75f))
                for (k in 0..5) R(82f, 100f + k * 8f, 74f, 1.5f, Color(0x66FFFFFF))
                R(100f, 100f + ((t * 16f) % 36f), 34f, 3f, Color(0xFF9C6B3C))
                T(AppLang.t("织机", "Loom"), 118f, 162f, 7.4f, Color.White.copy(alpha = 0.9f), bold = true)
                listOf("#2F6FED", "#D65DB1", "#E89A1C").forEachIndexed { k, hex ->
                    val cx = 232f + k * 26f
                    O(cx, 124f, 12f, 5f, Color(0x55203020))
                    R(cx - 11f, 98f, 22f, 24f, Color(0xFF5B4A3A)); O(cx, 98f, 11f, 4.5f, parseHex(hex, Teal))
                    C(cx, 97f, 2.2f, Color.White.copy(alpha = 0.35f + 0.25f * sin(t * 3f + k)))
                }
                T(AppLang.t("染料缸", "Dye vats"), 258f, 134f, 6.6f, Color.White.copy(alpha = 0.75f))
                R(72f, 176f, 34f, 10f, Color(0xFFD65DB1)); R(72f, 186f, 34f, 10f, Color(0xFF7C5CBF)); R(72f, 196f, 34f, 10f, Color(0xFF3FB8C4))
            }
            TownScene.SHOP -> {
                O(112f, 154f, 46f, 8f, Color(0x55203020))
                R(64f, 104f, 96f, 40f, Color(0xFF6B4A2E)); R(64f, 100f, 96f, 8f, Color(0xFF9C6B3C))
                R(76f, 112f, 26f, 18f, Color(0xFF2A1A12)); R(108f, 112f, 40f, 14f, Color(0xFF2A1A12))
                R(120f, 82f, 28f, 6f, Color(0xFF9C6B3C)); R(120f, 88f, 28f, 14f, Color(0xFF7A5230))
                val by = 96f
                R(121f, by - 11f, 8f, 8f, Color(0xFF2F8F83)); R(122f, by - 20f, 6.5f, 6.5f, Color(0xFFF5CDA6)); R(121f, by - 21.5f, 8.5f, 2.6f, Color(0xFF2A1F1A))
                T(AppLang.t("柜台 · 老板", "Counter · shopkeeper"), 112f, 162f, 7f, Color.White.copy(alpha = 0.88f), bold = true)
                R(214f, 72f, 92f, 8f, Color(0xFF9C6B3C)); R(214f, 104f, 92f, 8f, Color(0xFF9C6B3C)); R(214f, 62f, 4f, 58f, Color(0xFF7A5230)); R(302f, 62f, 4f, 58f, Color(0xFF7A5230))
                Workshop.items.filter { it.id in owned }.take(4).forEachIndexed { k, item ->
                    val ix = 226f + k * 22f
                    R(ix, 88f, 14f, 14f, parseHex(item.colorHex, Teal)); R(ix + 3f, 85f, 8f, 3f, parseHex(item.colorHex, Teal).copy(alpha = 0.8f))
                }
                T(AppLang.t("已摆出的器物", "Items on display"), 260f, 124f, 6.6f, Color.White.copy(alpha = 0.75f))
            }
            TownScene.STAR -> {
                O(116f, 158f, 44f, 8f, Color(0x55203020))
                R(108f, 130f, 8f, 26f, Color(0xFF5B6B73)); R(86f, 146f, 52f, 4f, Color(0xFF5B6B73))
                R(128f, 96f, 12f, 46f, Color(0xFF2C3E50)); R(124f, 88f, 20f, 14f, Color(0xFF3D5DBF))
                R(140f, 92f, 8f, 8f, Color(0xFF9DB4FF))
                T(AppLang.t("望远镜", "Telescope"), 116f, 164f, 7.4f, Color.White.copy(alpha = 0.9f), bold = true)
                R(214f, 86f, 92f, 44f, Color(0xFF5B4A3A)); R(218f, 90f, 84f, 36f, Color(0xFF0E1A36))
                for (k in 0..8) {
                    val sxx = 226f + (k * 37 % 72); val syy = 96f + (k * 17 % 26)
                    C(sxx, syy, 1.2f + (k % 2) * 0.6f, Color(0xFFFFF2B8).copy(alpha = 0.55f + 0.45f * sin(t * 2f + k)))
                }
                T(AppLang.t("星图桌", "Star chart table"), 260f, 140f, 6.6f, Color.White.copy(alpha = 0.75f))
            }
            TownScene.CAFE_IN -> {
                // 吧台 + 咖啡机 + 菜单黑板 + 窗边小桌
                R(56f, 96f, 124f, 12f, Color(0xFF8A5A34)); R(56f, 108f, 124f, 8f, Color(0xFF6B4A2E))
                R(64f, 116f, 108f, 36f, Color(0xFFB9803F))
                R(74f, 66f, 58f, 26f, Color(0xFF2B2320))
                T(AppLang.t("咖啡 · 茶 · 可可", "Coffee · Tea · Cocoa"), 103f, 82f, 4.8f, Color(0xFFF7F1E3), bold = true)
                R(140f, 82f, 26f, 34f, Color(0xFF4A4A4A)); R(144f, 86f, 18f, 5f, Color(0xFFE8C89A)); C(153f, 102f, 4.6f, Color(0xFFFFFFFF))
                for (k in 0..3) { C(96f + k * 14f, 102f, 3.2f, Color(0xFFF7F1E3)); R(93f + k * 14f, 102f, 6f, 6f, Color(0xFFEAD9C4)) }
                T(AppLang.t("吧台", "Counter"), 118f, 164f, 6.8f, Color.White.copy(alpha = 0.82f), bold = true)
                R(228f, 74f, 60f, 44f, Color(0xFFBFE3EF)); R(256f, 74f, 3f, 44f, Color(0xFF8A5A34)); R(228f, 94f, 60f, 3f, Color(0xFF8A5A34))
                O(262f, 154f, 22f, 12f, Color(0xFF7A5230)); R(254f, 132f, 16f, 4f, Color(0xFF9C6B3C)); R(260f, 136f, 4f, 20f, Color(0xFF6B4A2E))
                C(250f, 126f, 4f, Color(0xFFF7F1E3)); C(262f, 126f, 4f, Color(0xFFF7F1E3))
                T(AppLang.t("窗边座位", "Window seat"), 258f, 170f, 6.6f, Color.White.copy(alpha = 0.78f))
                for (k in 0..2) { C(120f + k * 60f, 58f, 5f, Color(0xFFFFE1A6)); R(119f + k * 60f, 40f, 2f, 18f, Color(0xFF3A2A1C)) }
            }
            TownScene.CANTEEN_IN -> {
                // 打饭窗口 + 保温台 + 菜单 + 餐桌
                R(52f, 78f, 128f, 30f, Color(0xFFEADCC6)); R(52f, 100f, 128f, 12f, Color(0xFFB03A2E))
                T(AppLang.t("今日窗口", "Today's counter"), 116f, 88f, 6.6f, Color(0xFF5A3A2A), bold = true)
                for (k in 0..3) {
                    val pxv = 66f + k * 28f
                    R(pxv, 112f, 22f, 26f, Color(0xFF9AA5A0)); R(pxv + 2f, 110f, 18f, 4f, Color(0xFFF3EEE2))
                    C(pxv + 11f, 120f, 5f, listOf(Color(0xFFE8B65A), Color(0xFF7FBF63), Color(0xFFD9774B), Color(0xFFF3E6B0))[k])
                }
                T(AppLang.t("打饭窗口", "Serving window"), 118f, 160f, 6.8f, Color.White.copy(alpha = 0.82f), bold = true)
                R(226f, 110f, 68f, 22f, Color(0xFFCE9C5C)); R(226f, 132f, 68f, 5f, Color(0xFF8A5A34)); R(234f, 137f, 5f, 20f, Color(0xFF7A5230)); R(281f, 137f, 5f, 20f, Color(0xFF7A5230))
                R(240f, 98f, 18f, 12f, Color(0xFFF7F1E3)); R(262f, 96f, 18f, 14f, Color(0xFFF7F1E3))
                O(238f, 162f, 8f, 4f, Color(0xFF9C6B3C)); O(282f, 162f, 8f, 4f, Color(0xFF9C6B3C))
                T(AppLang.t("餐桌", "Table"), 260f, 174f, 6.6f, Color.White.copy(alpha = 0.78f))
            }
            else -> {}
        }
    }
}

private fun DrawScope.drawMainPlayerLayer(
    env: TownDrawEnv, px: Float, py: Float, facing: Int, moving: Boolean, running: Boolean, paused: Boolean,
    progress: Float, enforced: Boolean, t: Float, playerAction: String, isTown: Boolean
) {
    with(env) {
    // ---------- 主角（任何场景都画在最后）
    run {
        val cx = px; val cy = py
        val walkBob = if (moving) (abs(sin(t * 11f)) * 1.4f) else 0f
        val by = cy - walkBob
        O(cx, cy + 2f, 9f, 3f, Color(0x44203020))
        val s2 = 1.32f
        fun B(x: Float, y: Float, w: Float, h: Float, c: Color) = R(cx + x * s2, by + y * s2, w * s2, h * s2, c)
        val swing = if (moving) sin(t * 11f) * 1.8f else 0f
        B(-3.4f + swing * 0.3f, -4f, 2.8f, 4.4f, Color(0xFF2C3E55)); B(0.6f - swing * 0.3f, -4f, 2.8f, 4.4f, Color(0xFF3A5273))
        B(-4.6f, -13.2f, 9.2f, 9.4f, if (enforced) Color(0xFFFF6B4A) else Color(0xFF2F8F83))
        B(-2.2f, -12.4f, 4.4f, 6.4f, Color(0xFFE9DFC4))
        B(-6.6f, -12.2f + swing * 0.5f, 2.2f, 5.2f, Color(0xFFF0C39B)); B(4.4f, -12.2f - swing * 0.5f, 2.2f, 5.2f, Color(0xFFF0C39B))
        B(-4.2f, -20.4f, 8.6f, 7.8f, Color(0xFFF5CDA6))
        B(-5.2f, -22.4f, 10.4f, 3.6f, Color(0xFF2A1F1A)); B(3.2f, -20.4f, 2f, 4.4f, Color(0xFF2A1F1A))
        B(if (facing > 0) 1.5f else -2.6f, -17.8f, 1.3f, 1.8f, Color(0xFF1E1A17))
        // 专注中头顶进度条
        if (running) {
            val bw = 24f * s2 * s; val bx = sx(cx) - bw / 2f; val by2 = sy(by - 28f)
            drawRoundRect(Color(0xCC14231D), Offset(bx, by2), Size(bw, 3.2f * s), CornerRadius(2f * s))
            drawRoundRect(if (enforced) Coral else Lime, Offset(bx, by2), Size(bw * progress.coerceIn(0f, 1f), 3.2f * s), CornerRadius(2f * s))
            T(AppLang.t("专注中", "Focus"), cx, by - 31f, 6.4f, Color(0xFFFFF27A), bold = true)
        } else if (running && paused) {
            T(AppLang.t("暂停", "Paused"), cx, by - 27f, 6.4f, Color(0xFFFFD86B), bold = true)
        }
        if (playerAction.isNotBlank()) {
            pill(playerAction, cx, by - (if (running) 45f else 34f), 7.2f, Color(0xF5F7F4EC), Color(0xFF14231D), bold = true)
        }
    }
    // 暗角光感
    if (isTown) {
        drawRect(
            Brush.verticalGradient(listOf(Color(0x18102020), Color.Transparent, Color(0x14FFD86B))),
            topLeft = Offset(sx(0f), sy(0f)), size = Size(TOWN_W * s, TOWN_H * s)
        )
    } else {
        drawRect(Brush.verticalGradient(listOf(Color(0x22102020), Color.Transparent, Color(0x22FFD86B).copy(alpha = 0.05f))), topLeft = Offset(ox, oy), size = Size(360f * s, 240f * s))
    }
    }
}

/** 时间（0..1440 分钟）→ 画面色调与透明度：深夜蓝 → 黎明暖 → 白天透明 → 黄昏橙 → 夜晚蓝。 */
private fun lightAt(minute: Float): Pair<Color, Float> {
    val keys = listOf(
        Triple(0f, 0xFF0E1738L, 0.50f), Triple(330f, 0xFF0E1738L, 0.50f), Triple(390f, 0xFFFFB37AL, 0.12f),
        Triple(480f, 0xFFFFB37AL, 0f), Triple(1020f, 0xFFFFB37AL, 0f), Triple(1140f, 0xFFFF8A5AL, 0.16f),
        Triple(1230f, 0xFF1B2550L, 0.42f), Triple(1440f, 0xFF0E1738L, 0.50f)
    )
    val m = minute.coerceIn(0f, 1440f)
    var i = 0
    while (i < keys.size - 2 && m > keys[i + 1].first) i++
    val a = keys[i]; val b = keys[i + 1]
    val f = if (b.first > a.first) ((m - a.first) / (b.first - a.first)).coerceIn(0f, 1f) else 0f
    val ca = Color(a.second); val cb = Color(b.second)
    val col = Color(
        red = ca.red + (cb.red - ca.red) * f,
        green = ca.green + (cb.green - ca.green) * f,
        blue = ca.blue + (cb.blue - ca.blue) * f,
        alpha = 1f
    )
    return Pair(col, a.third + (b.third - a.third) * f)
}

private data class SceneCfg(val a: Color, val b: Color, val c: Color, val d: String, val e: String)


/** v2.3：公告栏 —— 弹出「像公告栏一样」的木板面板，居民动态可点进去聊天，新鲜事可看。 */
@Composable
private fun NoticeBoardDialog(
    agents: TownAgents,
    birthdays: List<com.zhaoxi.app.data.BirthdayPerson>,
    calGranted: Boolean,
    onRequestCalendar: () -> Unit,
    onPreviewBirthday: (com.zhaoxi.app.data.BirthdayPerson) -> Unit,
    onClearPreview: () -> Unit,
    previewActive: Boolean,
    onChat: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val out = agents.people.filter { it.locId != "dorm" }
    val fresh = agents.people.mapNotNull { p -> p.memories.maxByOrNull { it.ts }?.let { p to it } }.sortedByDescending { it.second.ts }.take(3)
    val today = java.time.LocalDate.now()
    val todayF = com.zhaoxi.app.data.TownFestival.infoFor(today)
    val upF = remember(today) { com.zhaoxi.app.data.TownFestival.upcoming(today, 5) }
    AnimatedAppDialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().heightIn(max = 560.dp).verticalScroll(rememberScrollState()).clip(RoundedCornerShape(22.dp)).background(Color(0xFF8B5E3C)).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(Color(0xFFE8C89A)))
                Spacer(Modifier.width(8.dp))
                Text(AppLang.t("朝夕镇 · 公告栏", "Zhaoxi Town · Notice board"), fontFamily = Display, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFFF4DC))
            }

            // 节日：写清准确日期、倒计时与玩法，不只写一个「圣诞」字牌
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(CardWhite).padding(11.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("🎉 节日时刻表（装饰按真实日期挂/撤）", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink)
                if (todayF != null) {
                    Text("今天进行中：${todayF.zh} · ${todayF.dateText}", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Teal)
                    Text(todayF.activityZh, fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, color = InkSoft)
                } else {
                    Text("今天不是节日装饰日，镇里挂日常彩旗（圣诞装饰只在 12/24–12/26，28 日已撤下）。", fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, color = InkSoft)
                }
                Spacer(Modifier.height(3.dp))
                upF.forEach { u ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("${u.info.zh} · ${u.info.dateText}", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Ink)
                            Text(u.info.activityZh, fontFamily = Sans, fontSize = 9.5.sp, color = InkFaint, maxLines = 1)
                        }
                        Text(if (u.ongoing) "进行中" else "还有 ${u.daysLeft} 天", fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (u.ongoing) Coral else Teal)
                    }
                }
            }

            // 生日同步与生日会预览（即使生日还没到，也能当场验证专属 NPC / 蛋糕 / 气球）
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFFFFF7E4)).padding(11.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("🎂 手机日历生日与生日会", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
                    Box(Modifier.clip(RoundedCornerShape(50)).background(if (calGranted) TealSoft else Amber).clickable(onClick = onRequestCalendar).padding(horizontal = 9.dp, vertical = 5.dp)) {
                        Text(if (calGranted) "重新读取" else "授权读取生日", fontFamily = Sans, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                    }
                }
                Text(
                    if (!calGranted) "尚未获得手机「日历」读取权限——允许后才能读到联系人生日/系统生日日程。"
                    else if (birthdays.isEmpty()) "已读取日历权限，但未来 60 天没查到生日。提示：系统「生日」日历要处于同步状态，标题如「妈妈生日」或在联系人生日日历里。"
                    else "已识别未来 60 天 ${birthdays.size} 个生日。点「广场庆生」马上在小镇看见戴生日帽、写名字的专属 NPC！",
                    fontFamily = Sans, fontSize = 10.sp, lineHeight = 15.sp, color = InkSoft
                )
                if (previewActive) {
                    Text("当前正在预览生日会（非今日默认状态） · 点击恢复日常", fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Coral, modifier = Modifier.clickable(onClick = onClearPreview).padding(vertical = 3.dp))
                }
                birthdays.take(5).forEach { b ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(CardWhite).padding(horizontal = 9.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("🎂 ${b.name}", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink)
                        Spacer(Modifier.width(6.dp))
                        Text(b.date + (if (b.date == today.toString()) "（今天）" else ""), fontFamily = Sans, fontSize = 10.sp, color = if (b.date == today.toString()) Coral else InkSoft, modifier = Modifier.weight(1f))
                        Text("广场庆生", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Teal, modifier = Modifier.clip(RoundedCornerShape(50)).background(TealSoft).clickable { onPreviewBirthday(b) }.padding(horizontal = 9.dp, vertical = 5.dp))
                    }
                }
            }

            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(CardWhite).padding(10.dp)) {
                Text(AppLang.t("镇上的人（点一下聊天）", "People out & about"), fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Teal)
                Spacer(Modifier.height(2.dp))
                if (out.isEmpty()) Text(AppLang.t("大家都回屋休息了。", "Everyone is resting indoors."), fontFamily = Sans, fontSize = 11.sp, color = InkFaint)
                out.take(8).forEach { p ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { onDismiss(); onChat(p.def.id) }.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(Color(p.def.shirt)))
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(AppLang.t(p.def.zh, p.def.en) + if (p.walking) " · 正在走动" else "", fontFamily = Sans, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Ink)
                            Text(p.actZh.take(18), fontFamily = Sans, fontSize = 9.5.sp, color = InkSoft)
                        }
                    }
                }
            }
            if (fresh.isNotEmpty()) {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(CardWhite).padding(10.dp)) {
                    Text("镇上的新鲜事", fontFamily = Sans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Teal)
                    fresh.forEach { (p, m) -> Text("${p.def.zh}：${m.zh}", fontFamily = Sans, fontSize = 10.5.sp, lineHeight = 15.sp, color = InkSoft, modifier = Modifier.padding(top = 4.dp), maxLines = 2) }
                }
            }
            PressBox(onClick = onDismiss, modifier = Modifier.align(Alignment.CenterHorizontally).clip(RoundedCornerShape(50)).background(Lime).padding(horizontal = 20.dp, vertical = 9.dp)) {
                Text(AppLang.t("合上公告栏", "Close the board"), fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = OnLime)
            }
        }
    }
}
