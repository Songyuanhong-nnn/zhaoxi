package com.zhaoxi.app.ui.screens

import kotlinx.coroutines.withContext

import com.zhaoxi.app.town.TownMotionPace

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

import androidx.compose.runtime.DisposableEffect

import androidx.compose.runtime.LaunchedEffect

import androidx.compose.runtime.getValue

import androidx.compose.runtime.mutableFloatStateOf

import androidx.compose.runtime.mutableIntStateOf

import androidx.compose.runtime.mutableLongStateOf

import androidx.compose.runtime.mutableStateOf

import androidx.compose.runtime.mutableStateListOf

import androidx.compose.runtime.remember

import androidx.compose.runtime.setValue

import androidx.compose.runtime.withFrameNanos

import androidx.compose.ui.Alignment

import androidx.compose.ui.Modifier

import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

import androidx.compose.ui.draw.clip

import androidx.compose.ui.draw.alpha

import androidx.compose.ui.graphics.graphicsLayer

import androidx.compose.ui.geometry.CornerRadius

import androidx.compose.ui.geometry.Offset

import androidx.compose.ui.geometry.Size

import androidx.compose.ui.graphics.Brush

import androidx.compose.ui.graphics.Color

import androidx.compose.ui.graphics.drawscope.DrawScope

import androidx.compose.ui.graphics.drawscope.Stroke

import androidx.compose.ui.graphics.nativeCanvas

import androidx.compose.ui.graphics.toArgb

import androidx.compose.ui.graphics.asImageBitmap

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

    val rawX = 180f + cos(t * 0.62f + index * 2.1f) * 50f

    val rawY = 200f + sin(t * 1.24f + index * 2.1f) * 23f

    val w = TownWorldGeometry.nearestWalkable(TownScene.TOWN, rawX, rawY, 40f)

    return w

}



/** 五位特色居民实时位置：热点与绘制共用同一个时钟与函数，避免「点到的是旧位置」的错位。 */

private fun localNpcWorldPos(n: LocalNpcSpec, nowMs: Long): Offset {

    val t = nowMs / 1000f

    val rawX = n.x + sin(t * 0.36f) * n.rx

    val rawY = n.y + sin(t * 0.684f) * n.ry

    val w = TownWorldGeometry.nearestWalkable(TownScene.TOWN, rawX, rawY, 36f)

    return w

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

    var relaxedSpots: List<Hotspot> = emptyList()

    var scene by mutableStateOf(TownScene.TOWN)

    // 每帧高频字段改为普通 var：不触发组合树重组，仅通过 Canvas DrawScope 内读取 frameTick 驱动重绘

    var px: Float = 236f

    var py: Float = 182f

    var facing: Int = 1

    var currentTier: Int = 1

    val frameTick = mutableLongStateOf(0L)

    val actionEffects = mutableStateListOf<ActionEffect>()

    var joyX by mutableFloatStateOf(0f)

    var joyY by mutableFloatStateOf(0f)

    var autoTarget by mutableStateOf<Offset?>(null)

    val autoPath = java.util.ArrayDeque<Pair<Float, Float>>()

    var camX = Float.NaN

    var camY = Float.NaN

    var autoStuckMs = 0L

    var autoLastDist = Float.MAX_VALUE

    var cheerUntil by mutableLongStateOf(0L)

    val cheerBursts = mutableStateListOf<Long>()

    var santaHat by mutableStateOf(false)

    var autoHotspotId by mutableStateOf<String?>(null)
    var autoHotspotObj: Hotspot? = null
    var actionHotspotObj: Hotspot? = null
    var autoStuckTries: Int = 0

    var toast by mutableStateOf<String?>(null)

    var toastSeq by mutableIntStateOf(0)

    var expanded by mutableStateOf(false)

    var actionRequest by mutableIntStateOf(0)

    var actionHotspotId by mutableStateOf<String?>(null)

    var moving: Boolean = false

    var tickMs: Long = 0L

    var lastBarrierBumpMs: Long = 0L

    /** 每约 0.3 秒自增一次，驱动互动提示（居民会走动，最近人选会变）。 */

    var agentPulse by mutableIntStateOf(0)

    var emote by mutableStateOf("")

    var emoteUntil by mutableLongStateOf(0L)

    var trackRunUntil by mutableLongStateOf(0L)

    var trackAngle by mutableFloatStateOf(0f)

    val peerLerp = HashMap<String, com.zhaoxi.app.world.PeerMotionSmoother.Pose>()

    // v2.14.9：真实行程联动场景与行李箱小跟班（高频坐标用普通 var，仅 Canvas 重绘）

    var lifeScenes: List<com.zhaoxi.app.town.TownLifeScene> = emptyList()

    var dayProps: List<com.zhaoxi.app.town.TownDayAmbienceProp> = emptyList()
    var weatherVisual: com.zhaoxi.app.town.TownWeatherVisual = com.zhaoxi.app.town.TownWeatherVisual()
    // 星舰/节庆烟花彩蛋：倒数 10 秒结束后集中绽放的世界时刻（普通 var，由每帧动画重绘读取，不触发重组）
    var eggBurstStartWallMs: Long = 0L
    var eggBurstTheme: com.zhaoxi.app.data.TownTheme = com.zhaoxi.app.data.TownTheme.NONE

    var lifeSessionKind: String = ""

    var lifeSessionTitle: String = ""

    var lifeSessionStartWallMs: Long = 0L

    var focusShards: List<com.zhaoxi.app.focus.SpectrumShard> = emptyList()

    var immersiveKind by mutableStateOf<com.zhaoxi.app.town.ImmersiveSceneSpec.Kind?>(null)

    var immersiveTitle by mutableStateOf("")

    var immersiveTime by mutableStateOf<String?>(null)

    var immersiveAllowSwitch by mutableStateOf(false)

    fun startImmersive(kind: com.zhaoxi.app.town.ImmersiveSceneSpec.Kind, title: String, time: String?, allowSwitch: Boolean = false) {

        if (immersiveKind != null) return // 幂等防连点：一场未播完不开下一场

        immersiveKind = kind

        immersiveTitle = title

        immersiveTime = time

        immersiveAllowSwitch = allowSwitch

    }

    var lifeLuggageX: Float = 236f

    var lifeLuggageY: Float = 188f

    fun jumpTo(x: Float, y: Float) {

        autoPath.clear()

        autoTarget = null; autoHotspotId = null

        if (scene == TownScene.TOWN) {

            val lockedR = com.zhaoxi.app.town.TownRegions.ALL.firstOrNull { r ->

                !com.zhaoxi.app.town.TownRegions.canEnter(r, currentTier) &&

                    ((x >= r.x0 && x <= r.x1 && y >= r.y0 && y <= r.y1) ||

                        (x >= r.gateLockRect.x - 2f && x <= r.gateLockRect.x + r.gateLockRect.w + 2f && y >= r.gateLockRect.y - 2f && y <= r.gateLockRect.y + r.gateLockRect.h + 2f))

            }

            if (lockedR != null) {

                val w0 = TownWorldGeometry.nearestWalkable(scene, lockedR.outsideX, lockedR.outsideY)

                px = w0.x; py = w0.y; camX = Float.NaN; moving = false

                say("🔒 ${lockedR.zh} 需 ${com.zhaoxi.app.town.TownRegions.realmTitle(lockedR.minTier)}（小镇 Lv.${lockedR.minTier}）解锁，已停在结界门外")

                return

            }

        }

        val w = TownWorldGeometry.nearestWalkable(scene, x, y)

        if (scene == TownScene.TOWN && !com.zhaoxi.app.town.TownRegions.canStand(w.x, w.y, currentTier)) return

        px = w.x; py = w.y

        camX = Float.NaN

        moving = false

    }



    fun triggerCheer(shortTag: String) {

        val now = System.currentTimeMillis()

        cheerBursts.add(now)

        while (cheerBursts.size > 5) cheerBursts.removeAt(0)

        cheerUntil = now + 2600L

        emote = shortTag

        emoteUntil = now + 3800L

    }



    fun say(msg: String) {

        toast = msg

        toastSeq++

    }



    fun enter(target: TownScene) {

        scene = target

        joyX = 0f; joyY = 0f

        autoTarget = null; autoHotspotId = null

        camX = Float.NaN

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

        var tx = x; var ty = y; var hid: String? = hotspotId

        if (scene == TownScene.TOWN) {

            val lockedR = com.zhaoxi.app.town.TownRegions.ALL.firstOrNull { r ->

                !com.zhaoxi.app.town.TownRegions.canEnter(r, currentTier) && com.zhaoxi.app.town.TownRegions.isBlockedByGate(tx, ty, currentTier)

            }

            if (lockedR != null) {

                tx = lockedR.outsideX; ty = lockedR.outsideY

                if (hid != null && hid != "gate_${lockedR.id}") hid = null

                say("🔒 ${lockedR.zh} 被结界拦住了：需 ${com.zhaoxi.app.town.TownRegions.realmTitle(lockedR.minTier)} 解锁 · 已带你到门外")

            }

        }

        val w = com.zhaoxi.app.town.TownNav.nearestAllowedPoint(scene, tx, ty, 60f)

        autoPath.clear()

        autoPath.addAll(com.zhaoxi.app.town.TownNav.findPath(scene, px, py, w.x, w.y))

        autoTarget = w

        autoHotspotId = hid

        if (hid == null) autoHotspotObj = null

        autoStuckMs = 0L

        autoStuckTries = 0

        autoLastDist = Float.MAX_VALUE

    }

    /** 竖屏点按热区专用：先算出一处「既在热区交互半径内、又落在可行走区」的落脚点，到达或进入半径即自动互动。 */
    fun walkToHotspot(h: Hotspot) {
        val p = approachPoint(h)
        val cand = ArrayList<Pair<Float, Float>>()
        cand.add(Pair(p.x, p.y))
        for (r in listOf(minOf(h.radius, 22f), minOf(h.radius + 6f, 30f), 14f)) {
            for (deg in 0 until 360 step 30) {
                val a = Math.toRadians(deg.toDouble())
                cand.add(Pair((h.x + kotlin.math.cos(a) * r).toFloat(), (h.y + kotlin.math.sin(a) * r).toFloat()))
            }
        }
        val valid = cand.filter { (cx, cy) ->
            val inBounds = if (scene == TownScene.TOWN) (cx in 16f..1260f && cy in 46f..806f) else (cx in 30f..330f && cy in 78f..222f)
            inBounds && walkable(scene, cx, cy) && (scene != TownScene.TOWN || com.zhaoxi.app.town.TownRegions.canStand(cx, cy, currentTier))
        }.sortedBy { (cx, cy) -> (cx - p.x) * (cx - p.x) + (cy - p.y) * (cy - p.y) }
        val chosen = if (valid.isNotEmpty()) Pair(valid[0].first, valid[0].second)
            else { val w = com.zhaoxi.app.town.TownNav.nearestAllowedPoint(scene, p.x, p.y, 60f); Pair(w.x, w.y) }
        walkTo(chosen.first, chosen.second, h.id)
        autoHotspotObj = h
        autoHotspotId = h.id
        autoStuckTries = 0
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

private fun townSpots(): List<Hotspot> = TownMapSpec.hotspots + TownExtraContent.hotspots



private fun agentSpots(agents: TownAgents): List<Hotspot> =

    agents.people.filter { it.locId != "dorm" }.map { p -> // 回屋睡着的人不再堵在宿舍门口

        Hotspot("agent:" + p.def.id, p.x, p.y, 22f, "和${p.def.zh}聊天", "Talk to ${p.def.en}")

    }



/** 场景内可互动点（与绘制坐标一一对应）。 */

private fun spotsOf(scene: TownScene, tier: Int, owned: Set<String>, running: Boolean, agents: TownAgents, peers: List<com.zhaoxi.app.world.WorldPeer> = emptyList(), birthdays: List<com.zhaoxi.app.data.BirthdayPerson> = emptyList()): List<Hotspot> = when (scene) {

    TownScene.TOWN -> {

        val nowMs = System.currentTimeMillis()

        val base = townSpots().filterNot { it.id.startsWith("local:") } + TownMapSpec.localNpcs.map { n ->

            val p = localNpcWorldPos(n, nowMs)

            Hotspot("local:" + n.id, p.x, p.y, 24f, "和${n.name}聊聊", "Talk to ${n.name}")

        }

        base + agentSpots(agents) + peers.take(12).mapIndexed { i, pr ->

        Hotspot("peer:$i", pr.x, pr.y, 24f, "和${pr.name}打招呼", "Greet ${pr.name}")

    } + birthdays.take(4).mapIndexed { i, b ->

        val p = birthdayNpcWorldPos(i, System.currentTimeMillis())

        Hotspot("bdayNpc:$i", p.x, p.y, 24f, "祝${b.name}生日快乐", "Wish ${b.name} happy birthday")

    } + (if (birthdays.isNotEmpty()) listOf(Hotspot("birthday_cake", 180f, 202f, 22f, "在生日蛋糕前许愿", "Make a birthday wish")) else emptyList())

    }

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

private val LAMP_CARRY_THEMES = setOf(
    com.zhaoxi.app.data.TownTheme.LANTERN, com.zhaoxi.app.data.TownTheme.MID_AUTUMN,
    com.zhaoxi.app.data.TownTheme.LUNAR_NEW_YEAR, com.zhaoxi.app.data.TownTheme.NEW_YEAR,
    com.zhaoxi.app.data.TownTheme.HALLOWEEN, com.zhaoxi.app.data.TownTheme.XIAONIAN
)

private fun floorModIdx(a: Int, b: Int): Int = ((a % b) + b) % b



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

data class TownPal(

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

    onFish: (String) -> Unit = {},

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

    onlineLabel: String = "",

    tasks: List<com.zhaoxi.app.data.TaskItem> = emptyList(),

    focusShards: List<com.zhaoxi.app.focus.SpectrumShard> = emptyList(),

    zhaoxiState: com.zhaoxi.app.state.ZhaoxiState? = null

) {

    val tier = tierOf(owned)

    state.currentTier = tier

    state.focusShards = focusShards

    val wetCtx = androidx.compose.ui.platform.LocalContext.current

    var dateNow by remember { mutableStateOf(java.time.LocalDate.now()) }

    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(60_000L); dateNow = java.time.LocalDate.now() } }

    val todayTheme = remember(dateNow) { com.zhaoxi.app.data.TownFestival.themeFor(dateNow) }

    var festivalPreview by remember { mutableStateOf<com.zhaoxi.app.data.TownTheme?>(null) }

    val activeTheme = festivalPreview ?: todayTheme

    var festivalOpen by remember { mutableStateOf(false) }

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

    val sameScenePeers = remember(peers, state.scene) { peers.filter { (it.scene.ifBlank { "TOWN" }) == state.scene.name } }

    // 热区/寻路仍用网络目标位置（稳定），Canvas 画面绘制在 DrawScope 里读取逐帧平滑后的 peerLerp
    val visualPeers = sameScenePeers

    val festivalSpots = if (state.scene == TownScene.TOWN && activeTheme != com.zhaoxi.app.data.TownTheme.NONE) listOf(TownFestivalModels.altarHotspot) else emptyList()

    val lifeScenes = remember(tasks, todayIsoStr) {

        runCatching { com.zhaoxi.app.town.TownLifeConnect.detectToday(tasks, java.time.LocalDate.parse(todayIsoStr)) }.getOrDefault(emptyList())

    }

    state.lifeScenes = lifeScenes

    val dayProps = remember(tasks, todayIsoStr, activeTheme) {
        val rawProps = runCatching { com.zhaoxi.app.town.TownDayAmbience.detectToday(tasks, java.time.LocalDate.parse(todayIsoStr)) }.getOrDefault(emptyList())
        com.zhaoxi.app.town.TownCrowdControl.limitDayProps(rawProps, festivalActive = activeTheme != com.zhaoxi.app.data.TownTheme.NONE)
    }
    state.dayProps = dayProps
    val weatherVisual by androidx.compose.runtime.produceState(initialValue = com.zhaoxi.app.ui.screens.TownWeatherView.weatherFromContext(wetCtx), wetCtx) {
        while (true) {
            value = com.zhaoxi.app.ui.screens.TownWeatherView.weatherFromContext(wetCtx)
            // 模拟天气广播覆盖开启时 0.9 秒快刷（E2E 实测立即可见）；平时真实天气 5 秒同步缓存即可
            kotlinx.coroutines.delay(if (com.zhaoxi.app.town.TownWeatherSim.overrideVisual != null) 900L else 5000L)
        }
    }
    state.weatherVisual = weatherVisual
    val weatherTag = com.zhaoxi.app.town.TownWeatherFx.weatherTag(weatherVisual)
    var eggClockMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(state.scene, activeTheme) {
        while (true) {
            eggClockMs = System.currentTimeMillis()
            kotlinx.coroutines.delay(400L)
        }
    }
    val dayPropHotspots = if (state.scene == TownScene.TOWN) dayProps.map { com.zhaoxi.app.ui.screens.TownDayAmbienceView.hotspotOf(it) } else emptyList()

    val lifeHotspots = if (state.scene == TownScene.TOWN) lifeScenes.map { it.hotspot } else emptyList()

    val spots = remember(pulse, state.scene, tier, running, owned, sameScenePeers, activeBdays, activeTheme, lifeHotspots, dayPropHotspots) { com.zhaoxi.app.town.TownHotspotSpacing.relax((spotsOf(state.scene, tier, owned, running, agents, sameScenePeers, activeBdays) + festivalSpots + lifeHotspots + dayPropHotspots).filter { it.id != "party_ball" && it.id != "arena" }, indoor = state.scene != TownScene.TOWN) }

    androidx.compose.runtime.SideEffect { state.relaxedSpots = spots }



    var regionPanelOpen by remember { mutableStateOf(false) }

    var regionFocusId by remember { mutableStateOf<String?>(null) }



    // 区域结界动态寻路锁：同步幂等绑定（同 tier 复用同一 lambda 与版本号，缓存多版本共存，离开再进不重建网格）

    com.zhaoxi.app.town.TownNav.setGateBlockerForTier(tier)



    // 进入小镇 / 切换场景：后台并行预热寻路网格与首帧缓冲；画面不离开屏幕，由暖晨雾柔和揭开（无暗帧、无文字胶囊遮挡）

    var townBootDone by remember { mutableStateOf(false) }

    LaunchedEffect(state.scene, tier) {

        townBootDone = false

        withContext(kotlinx.coroutines.Dispatchers.Default) {

            runCatching { com.zhaoxi.app.town.TownNav.warmupForCurrentBlocker(state.scene) }

        }

        withContext(kotlinx.coroutines.Dispatchers.Main) {

            runCatching { com.zhaoxi.app.town.TownNav.warmMainThreadAstarBuffers() }

        }

        townBootDone = true

    }

    val introAnim = remember { androidx.compose.animation.core.Animatable(0f) }

    LaunchedEffect(state.scene, landscape) {

        introAnim.snapTo(0f)

        introAnim.animateTo(1f, tween(1150, easing = androidx.compose.animation.core.CubicBezierEasing(0.2f, 0.85f, 0.3f, 1f)))

    }

    val minuteNow = agents.minuteOfDay(System.currentTimeMillis())



    LaunchedEffect(landscape, state.scene) { state.camX = Float.NaN }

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

                state.frameTick.longValue = now

                // 同服玩家 60fps 逐帧位置平滑（指数阻尼 + 传送距离吸附；清理离开当前场景的 key 防闪现）
                run {
                    val ps = peers.filter { (it.scene.ifBlank { "TOWN" }) == state.scene.name }
                    val targets = HashMap<String, com.zhaoxi.app.world.PeerMotionSmoother.Pose>(ps.size * 2)
                    for (pr in ps) {
                        targets[pr.id.ifBlank { pr.name }] = com.zhaoxi.app.world.PeerMotionSmoother.Pose(pr.x, pr.y)
                    }
                    com.zhaoxi.app.world.PeerMotionSmoother.advance(state.peerLerp, targets, dt)
                }

                val wallMs = System.currentTimeMillis()

                // 行李箱小跟班：今日有旅行行程时平滑跟在主角身后，落点不可走时退到主角侧后方

                if (state.scene == TownScene.TOWN && state.lifeScenes.any { it.kind == com.zhaoxi.app.town.LifeSceneKind.TRAVEL }) {

                    val txL = state.px - state.facing * 11f

                    val tyL = state.py + 5f

                    val dLx = txL - state.lifeLuggageX; val dLy = tyL - state.lifeLuggageY

                    val dL = sqrt(dLx * dLx + dLy * dLy)

                    if (dL > 90f) { state.lifeLuggageX = txL; state.lifeLuggageY = tyL }

                    else {

                        val fL = (dt * 5.5f).coerceIn(0f, 1f)

                        val candX = state.lifeLuggageX + dLx * fL; val candY = state.lifeLuggageY + dLy * fL

                        if (walkable(TownScene.TOWN, candX, candY)) { state.lifeLuggageX = candX; state.lifeLuggageY = candY }

                        else {

                            val bxL = state.px - state.facing * 7f; val byL = state.py + 4f

                            if (walkable(TownScene.TOWN, bxL, byL)) { state.lifeLuggageX += (bxL - state.lifeLuggageX) * fL; state.lifeLuggageY += (byL - state.lifeLuggageY) * fL }

                        }

                    }

                }

                if (state.actionEffects.isNotEmpty()) state.actionEffects.removeAll { wallMs - it.startMs > 2000L }

                if (state.emoteUntil > 0L && wallMs > state.emoteUntil) state.emote = ""

                state.cheerBursts.removeAll { wallMs - it > 2900L }

                if (wallMs < state.trackRunUntil && state.scene == TownScene.TOWN) {

                    state.trackAngle += dt * 2.7f

                    state.px = 636f + cos(state.trackAngle) * 50f

                    state.py = 170f + sin(state.trackAngle) * 24f

                    state.moving = true

                    agents.tick(wallMs, state.px, state.py, false, running, panicHail = weatherVisual.hailing, simScheduleMinute = if (com.zhaoxi.app.town.TownWeatherSim.overrideVisual != null) 630 else null)

                    return@withFrameNanos

                }

                val speed = 92f

                var vx = state.joyX * speed

                var vy = state.joyY * speed

                if (state.autoTarget != null || state.autoPath.isNotEmpty()) {
                    if (state.joyX != 0f || state.joyY != 0f) {
                        state.autoPath.clear()
                        state.autoTarget = null
                        state.autoHotspotId = null
                        state.autoHotspotObj = null
                    } else {
                        val hObj = state.autoHotspotObj
                        val hid = state.autoHotspotId
                        var arrivedHotspot = false
                        if (hid != null && hObj != null) {
                            val dhx = hObj.x - state.px
                            val dhy = hObj.y - state.py
                            val reach = maxOf(hObj.radius + 12f, 24f)
                            if (dhx * dhx + dhy * dhy <= reach * reach) arrivedHotspot = true
                        }
                        if (state.autoPath.isEmpty() && state.autoTarget != null && !arrivedHotspot) {
                            state.autoPath.add(Pair(state.autoTarget!!.x, state.autoTarget!!.y))
                        }
                        val headWp = state.autoPath.peekFirst()
                        if (!arrivedHotspot && headWp != null) {
                            val dx = headWp.first - state.px
                            val dy = headWp.second - state.py
                            val dist = sqrt(dx * dx + dy * dy)
                            val tol = if (state.autoPath.size <= 1) 6.0f else 4.5f
                            if (dist < tol) {
                                state.autoPath.pollFirst()
                                if (state.autoPath.isEmpty()) {
                                    state.autoTarget = null
                                    state.autoHotspotId = null
                                    state.autoHotspotObj = null
                                    arrivedHotspot = hid != null && hObj != null
                                }
                                vx = 0f; vy = 0f
                            } else {
                                vx = dx / dist * speed
                                vy = dy / dist * speed
                                state.autoStuckMs += (dt * 1000f).toLong()
                                if (state.autoStuckMs > 1200L) {
                                    state.autoStuckMs = 0L
                                    state.autoStuckTries += 1
                                    val finalWp = state.autoPath.peekLast()
                                    if (hObj != null && hid != null) {
                                        val ddx = hObj.x - state.px; val ddy = hObj.y - state.py
                                        val nearR = maxOf(hObj.radius + 18f, 30f)
                                        if (ddx * ddx + ddy * ddy <= nearR * nearR || state.autoStuckTries >= 2) {
                                            arrivedHotspot = true
                                        }
                                    }
                                    if (!arrivedHotspot && finalWp != null) {
                                        state.autoPath.clear()
                                        state.autoPath.addAll(com.zhaoxi.app.town.TownNav.findPath(state.scene, state.px, state.py, finalWp.first, finalWp.second))
                                    }
                                }
                            }
                        } else if (!arrivedHotspot && headWp == null) {
                            state.autoTarget = null
                            state.autoHotspotId = null
                            state.autoHotspotObj = null
                        }
                        if (arrivedHotspot && hid != null && hObj != null) {
                            state.autoPath.clear()
                            state.autoTarget = null
                            state.autoHotspotId = null
                            state.autoHotspotObj = null
                            state.actionHotspotId = hid
                            state.actionHotspotObj = hObj
                            state.actionRequest++
                            vx = 0f; vy = 0f
                        }
                    }
                }

                state.moving = vx != 0f || vy != 0f

                if (vx != 0f) state.facing = if (vx > 0f) 1 else -1

                val rawNx = state.px + vx * dt
                val rawNy = state.py + vy * dt
                val nearbyNpcPts = if (state.scene == TownScene.TOWN) agents.people.filter {
                    !it.isAsleep && it.followUntil <= wallMs && (it.x - state.px) * (it.x - state.px) + (it.y - state.py) * (it.y - state.py) < 36f * 36f
                }.map { it.x to it.y } else emptyList()
                val avoidPt = if (nearbyNpcPts.isNotEmpty() && (vx != 0f || vy != 0f))
                    com.zhaoxi.app.town.TownCrowdControl.resolvePlayerNpcAvoidance(state.px, state.py, rawNx, rawNy, nearbyNpcPts) else (rawNx to rawNy)
                val nx = avoidPt.first

                val ny = avoidPt.second

                val canNx = walkable(state.scene, nx, state.py) && (state.scene != TownScene.TOWN || com.zhaoxi.app.town.TownRegions.canStand(nx, state.py, state.currentTier))

                val canNy = walkable(state.scene, state.px, ny) && (state.scene != TownScene.TOWN || com.zhaoxi.app.town.TownRegions.canStand(state.px, ny, state.currentTier))

                if (canNx) state.px = nx

                if (canNy) state.py = ny

                if (state.scene == TownScene.TOWN && (vx != 0f || vy != 0f) && (!canNx || !canNy)) {

                    val nearR = com.zhaoxi.app.town.TownRegions.ALL.firstOrNull { r ->

                        !com.zhaoxi.app.town.TownRegions.canEnter(r, state.currentTier) &&

                            nx >= r.x0 - 12f && nx <= r.x1 + 12f && ny >= r.y0 - 12f && ny <= r.y1 + 12f

                    }

                    if (nearR != null && wallMs - state.lastBarrierBumpMs > 2600L) {

                        state.lastBarrierBumpMs = wallMs

                        state.actionEffects.add(ActionEffect("spark", state.px, state.py - 12f, wallMs, "✨", "结界弹开了你", nearR.color))

                        while (state.actionEffects.size > 16) state.actionEffects.removeAt(0)

                        state.say("🔒 ${nearR.zh}结界：需 ${com.zhaoxi.app.town.TownRegions.realmTitle(nearR.minTier)}（Lv.${nearR.minTier}）解锁，当前 ${com.zhaoxi.app.town.TownRegions.realmTitle(state.currentTier)}")

                    }

                }

                // 居民按真实时钟生活：日程 → 行走 → 偶遇聊天 → 气泡

                agents.tick(wallMs, state.px, state.py, state.scene != TownScene.TOWN, running, panicHail = weatherVisual.hailing, simScheduleMinute = if (com.zhaoxi.app.town.TownWeatherSim.overrideVisual != null) 630 else null)

                if (now - lastPulse > 280_000_000L) {

                    lastPulse = now

                    if (state.scene == TownScene.TOWN) state.agentPulse++

                }

            }

        }

    }

    // 节庆与生日期间：附近居民时不时冒出一句祝福语（不覆盖正在进行的聊天）

    LaunchedEffect(activeTheme, activeBdays, state.scene) {

        while (true) {

            kotlinx.coroutines.delay(9000L)

            if (state.scene == TownScene.TOWN && (activeTheme != com.zhaoxi.app.data.TownTheme.NONE || activeBdays.isNotEmpty())) {

                val nowMs = System.currentTimeMillis()

                val tag = when {

                    activeBdays.isNotEmpty() -> "祝${activeBdays.first().name.take(4)}生日快乐！"

                    else -> com.zhaoxi.app.data.TownParty.festivalGreetingTag(activeTheme)?.first ?: ""

                }

                if (tag.isNotBlank()) {

                    agents.people.filter { it.locId != "dorm" && it.bubbleUntil < nowMs }

                        .shuffled().take(2).forEach { p ->

                            agents.pushBubble(p.def.id, com.zhaoxi.app.town.AgentLine(tag, tag), nowMs, 4800L)

                        }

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



    val near = remember(pulse, spots, state.scene) { nearestSpot(spots, state.px, state.py) }

    var noticeOpen by remember { mutableStateOf(false) }
    var festivalGuideOpen by remember { mutableStateOf(false) }

    var farmDialogMode by remember { mutableStateOf<String?>(null) }

    var farmDialogPlot by remember { mutableIntStateOf(0) }

    var ringOpen by remember { mutableStateOf(false) }

    var stationOpen by remember { mutableStateOf(false) }

    var selectedDayProp by remember { mutableStateOf<com.zhaoxi.app.town.TownDayAmbienceProp?>(null) }

    var localNpcOpen by remember { mutableStateOf<LocalNpcSpec?>(null) }

    var birthdayCheer by remember { mutableStateOf<com.zhaoxi.app.data.BirthdayPerson?>(null) }

    var wideView by remember { mutableStateOf(false) }

    val cdPrefs = remember { wetCtx.getSharedPreferences("zhaoxi_town_cd", Context.MODE_PRIVATE) }

    var jiaoCupOpen by remember { mutableStateOf(false) }

    var crystalAltarOpen by remember { mutableStateOf(false) }

    val gateLastAnyMs = remember { longArrayOf(0L) }

    val gateLastSameMs = remember { HashMap<String, Long>() }

    val gateCooldownSayMs = remember { HashMap<String, Long>() }

    LaunchedEffect(activeTheme) {

        state.santaHat = if (activeTheme == com.zhaoxi.app.data.TownTheme.CHRISTMAS) cdPrefs.getBoolean("santa_hat", false) else false

    }

    // 行程联动沉浸小彩蛋结束奖励：每日每类限领一次 +4 工分（重新触发会重置计时）

    LaunchedEffect(state.lifeSessionKind, state.lifeSessionStartWallMs) {

        val kind = state.lifeSessionKind

        val startAt = state.lifeSessionStartWallMs

        if (kind.isBlank() || startAt <= 0L) return@LaunchedEffect

        val duration = if (kind == "MOVIE") 12_000L else 6_500L

        kotlinx.coroutines.delay(duration)

        if (state.lifeSessionKind != kind || state.lifeSessionStartWallMs != startAt) return@LaunchedEffect

        val key = "life_reward_${kind}_$todayIsoStr"

        if (!cdPrefs.getBoolean(key, false)) {

            cdPrefs.edit().putBoolean(key, true).apply()

            addCoins(4)

        }

        state.lifeSessionKind = ""

    }



    fun doPartyCheer() {

        val nowMs = System.currentTimeMillis()

        val names = activeBdays.map { it.name }

        val tag = if (names.isNotEmpty()) "🎂 祝${names.first().take(4)}生日快乐！" else (com.zhaoxi.app.data.TownParty.festivalGreetingTag(activeTheme)?.first ?: "🎊 撒花庆祝！")

        state.triggerCheer(tag)

        val blessingPair = if (names.isNotEmpty()) Pair("祝${names.first()}生日快乐，天天开心！", "Happy birthday!")

            else (com.zhaoxi.app.data.TownParty.festivalBlessing(activeTheme) ?: Pair("彩带飞起来啦，一起开心！", "Confetti!"))

        val nearby = agents.people.filter { it.locId != "dorm" }

            .sortedBy { (it.x - state.px) * (it.x - state.px) + (it.y - state.py) * (it.y - state.py) }.take(4)

        nearby.forEachIndexed { i, p ->

            val bLine = if (names.isNotEmpty()) com.zhaoxi.app.data.TownParty.BIRTHDAY_WISHES[(i + (nowMs % 5).toInt()).mod(com.zhaoxi.app.data.TownParty.BIRTHDAY_WISHES.size)]

            else (if (i % 2 == 0) blessingPair else Pair(tag, tag))

            agents.pushBubble(p.def.id, com.zhaoxi.app.town.AgentLine(bLine.first, bLine.second), nowMs, 5600L)

        }

        com.zhaoxi.app.audio.Sfx.play(wetCtx, "ok")

        val key = "party_cheer_$todayIsoStr"

        if (!cdPrefs.getBoolean(key, false)) {

            cdPrefs.edit().putBoolean(key, true).apply()

            addCoins(2)

            state.emote = tag + " +2"

            state.emoteUntil = nowMs + 3800L

        }

    }

    fun cooldownLeft(key: String, cdMs: Long): Long = (cdMs - (System.currentTimeMillis() - cdPrefs.getLong(key, 0L))).coerceAtLeast(0L)

    fun spawnEffect(kind: String, tx: Float, ty: Float, glyph: String, label: String, color: Long, playSound: Boolean = true) {

        val nowMs = System.currentTimeMillis()

        state.actionEffects.removeAll { nowMs - it.startMs > 1800L }

        state.actionEffects.add(ActionEffect(kind, tx, ty, nowMs, glyph, label, color))

        while (state.actionEffects.size > 18) state.actionEffects.removeAt(0)

        if (playSound) {

            val sfxKey = when (kind) {

                "pick", "gift" -> "coin"

                "mine" -> "work"

                "wish", "water", "relax" -> "water"

                "fish" -> "fish"

                else -> "ok"

            }

            runCatching { com.zhaoxi.app.audio.Sfx.play(wetCtx, sfxKey) }

        }

    }



    fun gather(

        key: String, cdMs: Long, itemId: String?, qty: Int, text: String, bonus: Int = 0,

        glyph: String = "✨", kind: String = "pick", gx: Float = -1f, gy: Float = -1f

    ): Boolean {

        val left = cooldownLeft(key, cdMs)

        val fx = if (gx >= 0f) gx else state.px

        val fy = if (gy >= 0f) gy else state.py - 14f

        if (left > 0L) {

            // 幂等防连点：冷却中不播粒子特效、不响音效、不连弹气泡；同一项 15 秒内最多轻声提示一次

            val now = System.currentTimeMillis()

            val lastSay = gateCooldownSayMs[key] ?: 0L

            if (now - lastSay > 15_000L) {

                gateCooldownSayMs[key] = now

                state.say(AppLang.t("刚弄过一次啦，还要等约 ${(left + 59999L) / 60000L} 分钟", "Already done — ready in ~${(left + 59999L) / 60000L} min"))

            }

            return false

        }

        cdPrefs.edit().putLong(key, System.currentTimeMillis()).apply()

        if (itemId != null) { agents.addItem(itemId, qty); onAffinityChanged() }

        if (bonus > 0) addCoins(bonus)

        spawnEffect(kind, fx, fy, glyph, if (bonus > 0) "+$bonus 工分" else text.take(12), 0xFF7C4DFFL)

        state.say(text)

        return true

    }



    fun gatherAt(h: Hotspot, key: String, cdMs: Long, itemId: String?, qty: Int, text: String, bonus: Int = 0, glyph: String = "✨", kind: String = "pick", gx: Float = h.x, gy: Float = h.y): Boolean =

        gather(key, cdMs, itemId, qty, text, bonus, glyph, kind, gx, gy)



    if (noticeOpen) NoticeBoardDialog(onDismiss = { noticeOpen = false })
    if (festivalGuideOpen && activeTheme != com.zhaoxi.app.data.TownTheme.NONE) {
        val fInfo = remember(activeTheme, todayIsoStr) { com.zhaoxi.app.data.TownFestival.infoFor(java.time.LocalDate.parse(todayIsoStr)) }
        val fDef = com.zhaoxi.app.data.HolidayExperience.matchByTheme(activeTheme)
        com.zhaoxi.app.ui.screens.FestivalSpotDialog(
            emoji = fDef?.emoji ?: com.zhaoxi.app.data.FestivalCatalog.item(activeTheme)?.glyph ?: "🎉",
            festivalName = fInfo?.zh ?: fDef?.name ?: "节日",
            dateText = (fInfo?.dateText ?: todayIsoStr) + " · 小镇今日节日氛围",
            customTip = fInfo?.activityZh ?: fDef?.tip ?: "小镇广场已换上节日布置，去主展台与副展台逛逛吧。",
            items = com.zhaoxi.app.data.HolidayExperience.townItemsForTheme(activeTheme),
            linkedTasks = tasks.filter { it.date == todayIsoStr && (it.type == com.zhaoxi.app.data.TaskType.ANNIVERSARY || it.source == "festival" || com.zhaoxi.app.data.HolidayExperience.matchByTitle(it.title) != null) },
            onWalkToItem = { x, y -> state.walkTo(x, y) },
            onPartyCheer = { doPartyCheer() },
            onClose = { festivalGuideOpen = false }
        )
    }
    farmDialogMode?.let { fm ->

        FarmMainDialog(

            initialPlot = farmDialogPlot, initialMode = fm, farmStore = farmStore, agents = agents,

            spendCoins = spendCoins, addCoins = addCoins,

            onChanged = { onAffinityChanged(); liveFarm = farmStore.state.plots },

            onBanner = { state.say(it) }, onClose = { farmDialogMode = null }

        )

    }

    if (ringOpen) RingTossDialog(addCoins = { addCoins(it); onAffinityChanged() }, onClose = { ringOpen = false })

    if (jiaoCupOpen) JiaoCupDialog(addCoins = addCoins, onBanner = { state.say(it) }, onClose = { jiaoCupOpen = false })

    if (crystalAltarOpen && zhaoxiState != null) CrystalShelfDialog(state = zhaoxiState, game = state, onClose = { crystalAltarOpen = false }, onBanner = { state.say(it) })

    if (stationOpen) StationTravelDialog(
        spendCoins = spendCoins, addCoins = { addCoins(it); onAffinityChanged() },
        onOpenTrip = { onOpenTrip() }, onClose = { stationOpen = false },
        tasks = tasks,
        onOpenImmersive = { k, t, tm -> state.startImmersive(k, t, tm, k == com.zhaoxi.app.town.ImmersiveSceneSpec.Kind.TRAIN || k == com.zhaoxi.app.town.ImmersiveSceneSpec.Kind.FLIGHT || k == com.zhaoxi.app.town.ImmersiveSceneSpec.Kind.COACH) }
    )

    selectedDayProp?.let { prop ->
        DayPropDialog(
            prop = prop,
            onOpenImmersive = { k, t, tm -> state.startImmersive(k, t, tm, k == com.zhaoxi.app.town.ImmersiveSceneSpec.Kind.TRAIN || k == com.zhaoxi.app.town.ImmersiveSceneSpec.Kind.FLIGHT || k == com.zhaoxi.app.town.ImmersiveSceneSpec.Kind.COACH) },
            onOpenTrip = { onOpenTrip() },
            onClose = { selectedDayProp = null }
        )
    }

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

                doPartyCheer()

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
        if (h.id.startsWith("day_prop_")) {
            selectedDayProp = dayProps.firstOrNull { it.key == h.id }
            return@interact
        }

        val nowMs = System.currentTimeMillis()

        // 沉浸动画播放中：所有地图互动一律不重复触发（点一下就够了）

        if (state.immersiveKind != null) {

            if (nowMs - gateLastAnyMs[0] > 2_000L) {

                gateLastAnyMs[0] = nowMs

                state.say(AppLang.t("这段实景动画正在播放，点右上角「直接完成」或看完再互动～", "Scene playing — finish or skip it first"))

            }

            return

        }

        val bizCd = com.zhaoxi.app.town.TownInteractGate.businessCooldownMs(h.id)

        val bizLast = if (bizCd > 0L) cdPrefs.getLong("biz_gate_${h.id}", 0L) else 0L

        val gd = com.zhaoxi.app.town.TownInteractGate.evaluate(

            hotspotId = h.id, nowMs = nowMs, lastAnyTapMs = gateLastAnyMs[0],

            lastSameSpotTapMs = gateLastSameMs[h.id] ?: 0L, lastBusinessTriggerMs = bizLast,

            businessCdMs = bizCd, sessionKind = state.lifeSessionKind, sessionStartMs = state.lifeSessionStartWallMs

        )

        if (!gd.allow) {

            if ((gd.reason == "show_in_progress" || gd.reason == "business_cooldown") && nowMs - (gateCooldownSayMs[h.id] ?: 0L) > 8_000L) {

                gateCooldownSayMs[h.id] = nowMs

                state.say(AppLang.t("这个刚玩过一次，歇一会儿再来～", "Just did this — give it a moment"))

            }

            return

        }

        gateLastAnyMs[0] = nowMs

        gateLastSameMs[h.id] = nowMs

        if (bizCd > 0L) cdPrefs.edit().putLong("biz_gate_${h.id}", nowMs).apply()



        if (h.id == com.zhaoxi.app.town.TownLifeConnect.CINEMA_HOTSPOT_ID || h.id == com.zhaoxi.app.town.TownLifeConnect.TRAVEL_HOTSPOT_ID) {

            val sc = lifeScenes.firstOrNull { it.hotspot.id == h.id } ?: return

            val isMovie = sc.kind == com.zhaoxi.app.town.LifeSceneKind.MOVIE

            state.lifeSessionKind = if (isMovie) "MOVIE" else "TRAVEL"

            state.lifeSessionTitle = sc.title

            state.lifeSessionStartWallMs = nowMs

            if (!isMovie) { state.lifeLuggageX = sc.hotspot.x - 15f; state.lifeLuggageY = sc.hotspot.y + 10f }

            val tItem = tasks.firstOrNull { it.id == sc.taskId }

            val kind = if (isMovie) com.zhaoxi.app.town.ImmersiveSceneSpec.Kind.CINEMA else com.zhaoxi.app.town.ImmersiveSceneSpec.transportKindOf(tItem)

            state.startImmersive(kind, sc.title, sc.time, allowSwitch = !isMovie)

            state.say(if (isMovie) "🎬 已为你打开影院观众席视角，安静看片啦～" else "已带你进入旅途交通工具实景视角，点右上角可跳过～")

            return

        }

        state.say("")

        state.autoPath.clear(); state.autoTarget = null; state.autoHotspotId = null

        if (h.id.startsWith("gate_")) {

            val rid = h.id.removePrefix("gate_")

            val r = com.zhaoxi.app.town.TownRegions.byId(rid)

            if (r != null) {

                if (!com.zhaoxi.app.town.TownRegions.canEnter(r, tier)) {

                    spawnEffect("spark", r.gateX, r.gateY - 10f, "🔒", "${r.zh}", r.color)

                    state.say("🔒 ${r.zh}：需 ${com.zhaoxi.app.town.TownRegions.realmTitle(r.minTier)}（小镇 Lv.${r.minTier}，摆 ${(r.minTier - 1) * 4} 件器物）解锁。${r.descZh}")

                } else {

                    state.say("✓ ${r.zh} 已解锁：${r.descZh}")

                }

                regionFocusId = rid; regionPanelOpen = true

                return

            }

        }

        com.zhaoxi.app.town.TownRegions.regionAt(h.x, h.y)?.let { r ->

            if (!com.zhaoxi.app.town.TownRegions.canEnter(r, tier)) {

                state.walkTo(r.outsideX, r.outsideY)

                regionFocusId = r.id; regionPanelOpen = true

                return

            }

        }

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

            "cat" -> {

                spawnEffect("pet", h.x, h.y, "🐱", "呼噜噜~", 0xFFFF6B8B)

                state.say(listOf(

                AppLang.t("小猫蹭了蹭你的手，呼噜呼噜", "The cat headbutts your hand and purrs"),

                AppLang.t("小猫翻了个身，露出肚皮", "The cat rolls over, showing its belly"),

                AppLang.t("小猫盯着池塘里的鱼，尾巴一甩一甩", "The cat eyes the fish in the pond, tail flicking")

            ).random())

            }

            "party_ball" -> doPartyCheer()

            "pond" -> { spawnEffect("fish", 72f, 193f, "🐟", "甩竿入水", 0xFF4DD0E1); onFish("pond") }

            "garden" -> {

                spawnEffect("pick", h.x, h.y, "🌼", "采野花", 0xFFFFD166)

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

            "pick_mush" -> { spawnEffect("pick", h.x, h.y, "🍄", "香菇+1", 0xFFD7A86E); onLife("pick_mush") }

            "pick_flower" -> { spawnEffect("pick", h.x, h.y, "🌷", "野花+1", 0xFFF48FB1); onLife("pick_flower") }

            "lumber" -> { spawnEffect("mine", h.x, h.y, "🪵", "木料", 0xFFB07B4F); onLife("take_wood_scrap") }

            "clay_pile" -> { spawnEffect("mine", h.x, h.y, "🏺", "陶土", 0xFFD9774B); onLife("take_clay_lump") }

            "yarn_basket" -> { spawnEffect("pick", h.x, h.y, "🧶", "毛线", 0xFFCE93D8); onLife("take_yarn") }

            "drawer" -> { spawnEffect("mine", h.x, h.y, "⚙️", "小零件", 0xFFB0BEC5); onLife("take_gear") }

            "veggie" -> {

                spawnEffect("pick", h.x, h.y, "🥕", "新鲜蔬菜", 0xFFFF8C42)

                state.say(listOf(

                AppLang.t("你摘了一把小青菜和两颗圣女果，菜畦里还沾着露水。", "You pick a handful of greens and two cherry tomatoes, still beaded with dew."),

                AppLang.t("菜畦的萝卜冒出了半截，你拔了一根，带一身泥土香。", "A radish pokes out of the soil — you pull one, earthy and fresh.")

            ).random())

            }

            "ring_toss" -> ringOpen = true

            "station" -> stationOpen = true

            "farm_board" -> { farmDialogPlot = 0; farmDialogMode = "plot" }

            "barn" -> { farmDialogPlot = 0; farmDialogMode = "sell" }

            "farm_shed" -> { farmDialogPlot = 0; farmDialogMode = "sell" }

            "pier" -> { spawnEffect("fish", 932f, 352f, "🐟", "镜湖抛竿", 0xFF4DD0E1); onFish("lake") }

            "bakery_door" -> localNpcOpen = TownMapSpec.localNpcs.first { it.id == "mai" }

            "shrine" -> jiaoCupOpen = true

            "crystal_altar" -> crystalAltarOpen = true

            "seed_shop" -> gatherAt(h, "seed_shop", 10 * 60_000L, "flower", 1, "🌷 花房小鹿送你一小束花苗（小野花 +1），还教你怎么挑饱满的种子。", 0, glyph = "🌷", kind = "pick")

            "bookstore_door" -> gatherAt(h, "bookstore", 15 * 60_000L, "book_note", 1, "📖 你在旧书店淘到一本夹着批注的笔记本（读书笔记 +1）。", 2, glyph = "📖", kind = "gift")

            "night_market" -> gatherAt(h, "night_market", 10 * 60_000L, "bread", 1, "🏮 夜市烟火气正浓，买了一袋热乎乎的点心带回家。", 0, glyph = "🥮", kind = "gift")

            "music_bench" -> gatherAt(h, "music_bench", 10 * 60_000L, null, 0, "🎵 风铃与木吉他声慢慢飘过来，心跳都跟着慢了下来（+2 工分）", 2, glyph = "🎵", kind = "music")

            "boat" -> gatherAt(h, "boat", 10 * 60_000L, "star_sand", 1, "🚣 你划着小船在镜湖上转了一圈，捞起一颗亮晶晶的湖心星砂（星砂 +1）！", 0, glyph = "✨", kind = "gift", gx = 1045f, gy = 355f)

            "orchard_pick" -> gatherAt(h, "orchard", 4 * 60_000L, "apple", 2, "🍎 踮起脚摘下枝头最红的两个苹果（苹果 +2，可吃可送人）！", glyph = "🍎", kind = "pick")

            "beehive" -> gatherAt(h, "beehive", 8 * 60_000L, "honey", 1, "🍯 小蜜蜂嗡嗡飞舞，你小心割下一格金黄的百花蜜（蜂蜜 +1）！", glyph = "🍯", kind = "pick")

            "chicken_coop" -> gatherAt(h, "coop", 5 * 60_000L, "egg", 2, "🥚 草窝里两只温热的鸡蛋！轻轻放进篮子（鸡蛋 +2）。", glyph = "🥚", kind = "pick")

            "chest" -> gatherAt(h, "chest_daily", 24 * 60 * 60_000L, "gear", 1, "🎁 旧木箱吱呀打开！找到 1 个小齿轮和 6 工分宝藏！", 6, glyph = "🎁", kind = "gift")

            "windmill" -> state.say(AppLang.t("风车吱呀吱呀转个不停，站在坡上能看见整座朝夕镇、镜湖与大片农田。", "The windmill turns over fields and lake — you can see the whole town."))

            // 「fountain」中央许愿池已删除，不再提供互动

            "bench" -> {

                spawnEffect("music", h.x, h.y, "🍃", "微风拂面", 0xFF80CBC4)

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

            "festival_altar" -> {

                doPartyCheer()

                festivalGuideOpen = true

                spawnEffect("gift", h.x, h.y, activeTheme.let { com.zhaoxi.app.data.FestivalCatalog.item(it)?.glyph ?: "🎉" }, "节庆同乐", 0xFFFFB300L)

            }

            "landmark_ferris" -> gatherAt(h, "ferris_ride", 5 * 60_000L, null, 0, "🎡 摩天轮缓缓升到最高处，朝夕镇的屋顶、镜湖和远山都在脚下（+4 工分）！", 4, glyph = "🎡", kind = "spark")

            "landmark_carousel" -> gatherAt(h, "carousel_ride", 5 * 60_000L, null, 0, "🎠 骑着小木马转了三大圈，风铃叮叮当当响个不停（+3 工分）！", 3, glyph = "🎠", kind = "spark")

            "landmark_music_fountain" -> gatherAt(h, "music_fountain", 6 * 60_000L, null, 0, "⛲ 八股水柱踩着旋律起伏，你往彩虹水雾里投了一枚许愿币（+3 工分）", 3, glyph = "⛲", kind = "wish")

            "landmark_flower_stall" -> gatherAt(h, "flower_stall_new", 10 * 60_000L, "flower", 1, "💐 在花市大棚挑了一束带露水的鲜花（小野花 +1，已放进背包）", 0, glyph = "💐", kind = "pick")

            "g_strawberry" -> gatherAt(h, "new_strawberry", 5 * 60_000L, null, 0, "🍓 采下两颗红透了的甜草莓，清甜多汁（+3 工分）！", 3, glyph = "🍓", kind = "pick")

            "g_sunflower" -> gatherAt(h, "new_sunflower", 5 * 60_000L, null, 0, "🌻 收下饱满的向日葵花盘，兜了一兜香脆葵花籽（+3 工分）！", 3, glyph = "🌻", kind = "pick")

            "g_dew" -> gatherAt(h, "petal_dew", 5 * 60_000L, null, 0, "💧 小瓷瓶里装满了花瓣晨露，回去正好泡一壶春茶（+2 工分）！", 2, glyph = "💧", kind = "water")

            "landmark_swings" -> gatherAt(h, "bamboo_swings", 5 * 60_000L, null, 0, "🎢 飞椅越转越高，竹叶的清香扑面而来（+3 工分）！", 3, glyph = "🎢", kind = "spark")

            "landmark_bamboo_pavilion" -> gatherAt(h, "bamboo_tea", 8 * 60_000L, null, 0, "🍵 在竹林茶亭喝了一盏新茶，竹影婆娑、茶烟袅袅（+3 工分）！", 3, glyph = "🍵", kind = "relax")

            "g_starore" -> gatherAt(h, "star_ore", 6 * 60_000L, "star_sand", 1, "⛏ 叮叮几镐凿开紫晶矿脉，收获亮晶晶的星砂（星砂 +1）！", 0, glyph = "⭐", kind = "mine")

            "g_bamboo" -> gatherAt(h, "spring_bamboo", 5 * 60_000L, null, 0, "🎍 顺着笋尖轻轻一撬，挖出一根脆嫩春笋（+3 工分）！", 3, glyph = "🎋", kind = "pick")

            "g_herb" -> gatherAt(h, "valley_herb", 5 * 60_000L, null, 0, "🌿 采到一株带着露水的幽谷灵草（+3 工分）！", 3, glyph = "🌿", kind = "pick")

            "landmark_sakura_arch_w", "landmark_sakura_arch_e" -> gatherAt(h, "sakura_arch_${h.id.takeLast(1)}", 10 * 60_000L, null, 0, "🏮 在樱花灯拱下挂了一盏祈愿灯，粉白花瓣落满肩头（+2 工分）！", 2, glyph = "🏮", kind = "wish")

            "landmark_lighthouse" -> gatherAt(h, "lighthouse_view", 8 * 60_000L, null, 0, "🔦 登上湖岸灯塔，看金色光束一圈圈扫过镜湖（+3 工分）！", 3, glyph = "🔦", kind = "spark")

            "g_lotus" -> gatherAt(h, "lake_lotus", 5 * 60_000L, null, 0, "🌸 剥开清甜的鲜莲蓬，嫩莲子清甜爽脆（+3 工分）！", 3, glyph = "🌸", kind = "pick")

            "landmark_hot_spring" -> gatherAt(h, "onsen_soak", 10 * 60_000L, null, 0, "♨️ 泡进暖暖的山谷温泉，蒸汽腾腾，筋骨彻底舒展开来（+4 工分）！", 4, glyph = "♨️", kind = "relax")

            "landmark_spring_lodge" -> gatherAt(h, "lodge_snack", 10 * 60_000L, "bread", 1, "🍞 温泉旅馆端来热茶与刚烤好的点心（面包 +1，已放进背包）", 0, glyph = "🍞", kind = "gift")

            "landmark_balloon_station" -> gatherAt(h, "balloon_flight", 8 * 60_000L, null, 0, "🎈 热气球点火升空，火苗呼呼作响，幽谷全景尽收眼底（+4 工分）！", 4, glyph = "🎈", kind = "gift")

            "landmark_ice_rink" -> gatherAt(h, "ice_skate", 6 * 60_000L, null, 0, "⛸️ 在冰晶场滑出一道漂亮弧线，碎冰在灯光下闪闪发亮（+3 工分）！", 3, glyph = "❄️", kind = "spark")

            "g_onsen_egg" -> gatherAt(h, "onsen_egg", 5 * 60_000L, "egg", 2, "🥚 温泉竹篮里捞出两枚蛋白滑嫩的温泉蛋（鸡蛋 +2，已放进背包）", 0, glyph = "🥚", kind = "pick")

            "g_ginseng" -> gatherAt(h, "snow_ginseng", 6 * 60_000L, null, 0, "🌱 拨开薄雪挖出一根饱满的雪参灵根（+4 工分）！", 4, glyph = "🌱", kind = "pick")

            "g_ice_crystal" -> gatherAt(h, "ice_crystal", 6 * 60_000L, null, 0, "💎 凿下一把剔透的湖蓝冰晶簇（+4 工分）！", 4, glyph = "💎", kind = "mine")

        }

    }



    LaunchedEffect(state.actionRequest) {

        val id = state.actionHotspotId ?: return@LaunchedEffect

        val snapObj = state.actionHotspotObj
        state.actionHotspotId = null
        state.actionHotspotObj = null

        val h = spots.firstOrNull { it.id == id } ?: snapObj ?: return@LaunchedEffect

        interact(h)

    }



    val worldModifier = if (landscape) Modifier.fillMaxSize() else Modifier.fillMaxSize().pointerInput(state.scene, landscape, pulse) {
        detectTapGestures { off ->
            if (landscape) return@detectTapGestures // 横屏只认摇杆和互动键，点画面绝不触发控制
            val s = min(size.width / (if (wideView) 520f else 360f), size.height / (if (wideView) 346f else 240f))
            val vw = size.width / s
            val vh = size.height / s
            val cam = if (!state.camX.isNaN()) Pair(state.camX, state.camY) else townCamera(state.px, state.py, vw, vh)
            val wx = off.x / s + cam.first
            val wy = off.y / s + cam.second

            // 统一使用 relax 后且包含节日/生活/日程摆件的同一 spots 列表，点到的对象与到达后互动的对象完全一致
            val hit = spots.filter { hs ->
                val dx = hs.x - wx; val dy = hs.y - wy
                val r = maxOf(hs.radius + 10f, 20f)
                dx * dx + dy * dy <= r * r
            }.minByOrNull { hs ->
                val dx = hs.x - wx; val dy = hs.y - wy
                // 建筑/门/设施略优先于旁边的路人，减少误点路人导致不进店
                val bonus = if (hs.id.startsWith("local:") || hs.id.startsWith("peer:") || hs.id.startsWith("bdayNpc:")) 64f else 0f
                (dx * dx + dy * dy) - bonus
            }
            if (hit != null) {
                state.actionEffects.add(ActionEffect("tap", hit.x, hit.y, System.currentTimeMillis(), "", "", 0xFF69F0AEL))
                while (state.actionEffects.size > 18) state.actionEffects.removeAt(0)
                state.walkToHotspot(hit)
            } else if (state.scene == TownScene.TOWN) {
                state.actionEffects.add(ActionEffect("tap", wx, wy, System.currentTimeMillis(), "", "", 0xFFFFFFFFL))
                while (state.actionEffects.size > 18) state.actionEffects.removeAt(0)
                state.walkTo(wx.coerceIn(14f, TOWN_W - 14f), wy.coerceIn(46f, TOWN_H - 8f))
            } else {
                val w = com.zhaoxi.app.town.TownNav.nearestAllowedPoint(state.scene, wx.coerceIn(20f, 340f), wy.coerceIn(110f, 224f), 50f)
                state.walkTo(w.x, w.y)
            }
        }
    }

    val worldLayerModifier = worldModifier.graphicsLayer {

        val p = introAnim.value.coerceIn(0f, 1f)

        this.alpha = 1f

        val s = 1.065f - 0.065f * p

        this.scaleX = s

        this.scaleY = s

        this.translationY = (1f - p) * 9.dp.toPx()

    }

    Box(modifier = modifier.clip(if (landscape) RoundedCornerShape(0.dp) else RoundedCornerShape(22.dp)).background(Color(0xFF1B2A24))) {

        Canvas(worldLayerModifier) {

            // 在 DrawScope 内读取帧时钟与高频坐标：60fps 只触发本 Canvas 重绘，不触发上层 Composable 重组

            val frameNow = state.frameTick.longValue // 纳秒帧时钟，仅用于触发本 Canvas 每帧重绘
            val drawnPeers = sameScenePeers.map { pr -> val p = state.peerLerp[pr.id.ifBlank { pr.name }]; if (p != null) pr.copy(x = p.x, y = p.y) else pr }

            drawScene(

                scene = state.scene,

                px = state.px, py = state.py, facing = state.facing,

                tickMs = com.zhaoxi.app.town.TownMotionPace.millisFromFrameNanos(frameNow), moving = state.moving && !paused,

                tier = tier, owned = owned, running = running, paused = paused,

                progress = progress, enforced = enforced, nearId = near?.id,

                landscape = landscape, agents = agents, minute = minuteNow.toFloat(),

                wallMs = System.currentTimeMillis(), pal = townPal(skin), camState = state,

                peers = drawnPeers, birthdays = activeBdays,

                farmPlots = liveFarm, wideView = wideView, playerAction = state.emote,

                theme = activeTheme,

                playerSantaHat = activeTheme == com.zhaoxi.app.data.TownTheme.CHRISTMAS && state.santaHat,

                npcSantaHat = activeTheme == com.zhaoxi.app.data.TownTheme.CHRISTMAS && state.santaHat,

                cheerBursts = state.cheerBursts, cheerActive = System.currentTimeMillis() < state.cheerUntil,

                actionEffects = state.actionEffects.toList()

            )

        }

        if (introAnim.value < 0.999f) {

            Box(Modifier.fillMaxSize().background(Color(0xFFFFF5DF).copy(alpha = (1f - introAnim.value) * 0.88f)))

        }



        // 实景沉浸动画播放器：用独立 Dialog 弹出（不塞在画布 Box 内被裁切，交通切换与跳过按钮完整可见）
        val immKind = state.immersiveKind
        if (immKind != null) {
            com.zhaoxi.app.ui.components.AnimatedAppDialog(
                onDismissRequest = {
                    state.immersiveKind = null
                    state.lifeSessionKind = ""
                }
            ) {
                Box(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                    ImmersiveSceneCard(
                        kind = immKind,
                        taskTitle = state.immersiveTitle,
                        timeText = state.immersiveTime,
                        allowTransportSwitch = state.immersiveAllowSwitch,
                        onSwitchTransport = { nk ->
                            state.immersiveKind = nk
                            if (nk in listOf(com.zhaoxi.app.town.ImmersiveSceneSpec.Kind.TRAIN, com.zhaoxi.app.town.ImmersiveSceneSpec.Kind.FLIGHT, com.zhaoxi.app.town.ImmersiveSceneSpec.Kind.COACH)) {
                                state.lifeSessionKind = "TRAVEL"
                            } else if (nk == com.zhaoxi.app.town.ImmersiveSceneSpec.Kind.CINEMA) {
                                state.lifeSessionKind = "MOVIE"
                            }
                        },
                        onFinished = {
                            val rk = "imm_reward_${todayIsoStr}_${immKind.code}"
                            val first = !cdPrefs.getBoolean(rk, false)
                            if (first) {
                                cdPrefs.edit().putBoolean(rk, true).apply()
                                addCoins(immKind.firstDailyCoins)
                                state.say("🎉 完成「${immKind.sceneTitle}」体验 · 今日首次纪念工分 +${immKind.firstDailyCoins}！")
                            } else {
                                state.say("🎉 完成「${immKind.sceneTitle}」体验，已回到小镇～")
                            }
                            state.immersiveKind = null
                            state.lifeSessionKind = ""
                        },
                        onClose = {
                            state.immersiveKind = null
                            state.lifeSessionKind = ""
                        }
                    )
                }
            }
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

                    } else "") + (if (state.scene == TownScene.TOWN && activeTheme != com.zhaoxi.app.data.TownTheme.NONE) " · " + (com.zhaoxi.app.data.TownFestival.label(activeTheme)?.first ?: "") else "") + if (landscape) " · " + AppLang.t("横屏漫游", "Landscape mode") else "",

                fontFamily = Sans, fontSize = 10.sp, color = Color.White.copy(alpha = 0.88f)

            )

        }



        // 按用户要求移除「彩花球 / 节庆活动 / 秘境」三个悬浮按钮（底层节庆装饰与秘境区域内容保留，自动随日期与地图生效）
        if (state.scene == TownScene.TOWN && activeTheme == com.zhaoxi.app.data.TownTheme.CHRISTMAS) Row(
            Modifier.align(Alignment.TopStart).padding(start = if (landscape) 14.dp else 8.dp, top = if (landscape) 42.dp else 35.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                Modifier.clip(RoundedCornerShape(50)).background(Lime)
                    .clickable { state.santaHat = !state.santaHat }.padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(if (state.santaHat) "🎄 已戴圣诞帽" else "🎄 戴圣诞帽", fontFamily = Sans, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = OnLime)
            }
        }
        // 天气具象化状态胶囊（非按钮纯提示；特定节日时收起此胶囊避免与节日胶囊叠字，让画面简洁看得清节日事项）
        val weatherTagShown = weatherTag.isNotBlank() && state.scene == TownScene.TOWN && activeTheme == com.zhaoxi.app.data.TownTheme.NONE
        if (weatherTagShown) {
            val wTop = if (activeTheme == com.zhaoxi.app.data.TownTheme.CHRISTMAS) 64.dp else 35.dp
            Row(
                Modifier.align(Alignment.TopStart).padding(start = if (landscape) 14.dp else 8.dp, top = if (landscape) wTop + 8.dp else wTop)
                    .clip(RoundedCornerShape(50)).background(Color(0xDD173B31)).padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) { Text(weatherTag, fontFamily = Sans, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = Lime) }
        }
        // 全年节庆彩蛋胶囊（左上角对齐，自动避开主信息栏/圣诞帽/天气胶囊）：显示跨年守岁或下一场烟花秀倒计时，点击倒数 10 秒放主题烟花
        if (state.scene == TownScene.TOWN && activeTheme != com.zhaoxi.app.data.TownTheme.NONE) {
            val eggSpec = com.zhaoxi.app.town.FestivalEggCatalog.specFor(activeTheme)
            if (eggSpec != null) {
                val nowMs = eggClockMs
                val manualElapsed = if (state.eggBurstStartWallMs > 0L) nowMs - state.eggBurstStartWallMs else -1L
                val midnightRem = com.zhaoxi.app.town.FestivalEggCatalog.midnightCountdownRemainingMs(nowMs, activeTheme)
                val nextShow = com.zhaoxi.app.town.FestivalEggCatalog.nextFireworkShow(nowMs)
                val eggLabel = when {
                    manualElapsed in 0L..9_999L -> "🎆 倒数 ${(10 - manualElapsed / 1000L).toInt().coerceIn(1, 10)} 秒 · ${eggSpec.nameZh}烟花盛典"
                    manualElapsed in 10_000L..19_000L -> "🎆 ${eggSpec.nameZh} · 居民同乐看烟花"
                    midnightRem != null -> {
                        val totalS = (midnightRem / 1000L).toInt()
                        val hh = totalS / 3600; val mm = (totalS % 3600) / 60; val ss = totalS % 60
                        "🧧 守岁跨年 %02d:%02d:%02d · 点我倒数放烟花".format(hh, mm, ss)
                    }
                    else -> "🎆 ${eggSpec.nameZh} · 点我看烟花彩蛋"
                }
                val baseTop = if (activeTheme == com.zhaoxi.app.data.TownTheme.CHRISTMAS) 62.dp else 37.dp
                val eggTop = baseTop + (if (weatherTagShown) 26.dp else 0.dp)
                Row(
                    Modifier.align(Alignment.TopStart)
                        .padding(start = if (landscape) 14.dp else 8.dp, top = if (landscape) eggTop + 8.dp else eggTop)
                        .clip(RoundedCornerShape(50)).background(Color(0xE62A1638))
                        .border(1.dp, Color(0xFFFFD54F), RoundedCornerShape(50))
                        .clickable {
                            state.eggBurstStartWallMs = System.currentTimeMillis()
                            state.eggBurstTheme = activeTheme
                            agents.startCelebrationGathering(System.currentTimeMillis(), 40_000L, activeTheme)
                            state.say("🎆 ${eggSpec.nameZh} · ${eggSpec.detailZh.take(46)}…")
                        }
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(eggLabel, fontFamily = Sans, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFFE082), maxLines = 1)
                }
            }
        }
// 室内常驻「返回小镇」按钮：防止用户误入室内后不知道如何退出

        if (state.scene != TownScene.TOWN) {

            Row(

                Modifier.align(Alignment.TopEnd).padding(top = 34.dp, end = 8.dp)

                    .clip(RoundedCornerShape(50)).background(Color(0xFF2F8F83)).clickable {

                        state.autoPath.clear(); state.autoTarget = null; state.autoHotspotId = null

                        state.enter(TownScene.TOWN)

                        state.say("已回到小镇主地图")

                    }.padding(horizontal = 12.dp, vertical = 7.dp),

                verticalAlignment = Alignment.CenterVertically

            ) { Text("← 返回小镇", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White) }

        }



        if (regionPanelOpen) {

            RegionGuideDialog(

                tier = tier,

                focusRegionId = regionFocusId,

                onVisit = { r ->

                    regionPanelOpen = false

                    if (com.zhaoxi.app.town.TownRegions.canEnter(r, tier)) {

                        val dest = TownWorldGeometry.nearestWalkable(TownScene.TOWN, r.centerX, r.centerY)

                        state.walkTo(dest.x, dest.y)

                        state.say("🏰 前往 ${r.zh}，${r.descZh}")

                    } else {

                        state.walkTo(r.outsideX, r.outsideY)

                    }

                },

                onClose = { regionPanelOpen = false }

            )

        }



        if (festivalOpen) {

            var gingerState by remember { mutableStateOf(cdPrefs.getBoolean("ginger_xmas_$todayIsoStr", false)) }

            FestivalPartyDialog(

                activeTheme = activeTheme,

                isPreview = festivalPreview != null,

                santaHat = state.santaHat && activeTheme == com.zhaoxi.app.data.TownTheme.CHRISTMAS,

                gingerbreadClaimed = gingerState,

                onClaimGingerbread = {

                    if (!gingerState) {

                        cdPrefs.edit().putBoolean("ginger_xmas_$todayIsoStr", true).apply()

                        agents.addItem("gingerbread", 1)

                        gingerState = true

                        onAffinityChanged()

                        com.zhaoxi.app.audio.Sfx.play(wetCtx, "ok")

                        state.say("🍪 面包房麦麦送你一块刚出炉的圣诞姜饼（已放进背包，可吃可送朋友）！")

                    }

                },

                onPreviewTheme = { festivalPreview = it },

                onClearPreview = { festivalPreview = null },

                onToggleSantaHat = {

                    state.santaHat = !state.santaHat

                    cdPrefs.edit().putBoolean("santa_hat", state.santaHat).apply()

                },

                onCheer = { festivalOpen = false; doPartyCheer() },

                onClose = { festivalOpen = false }

            )

        }



        // 提示气泡（互动结果）

        state.toast?.takeIf { it.isNotBlank() }?.let { msg ->

            Box(

                Modifier.align(Alignment.TopCenter).padding(top = if (landscape) 12.dp else 80.dp, start = if (landscape) 230.dp else 24.dp, end = if (landscape) 140.dp else 24.dp)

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

                onChange = { x, y -> state.joyX = x; state.joyY = y; if (x != 0f || y != 0f) { state.autoPath.clear(); state.autoTarget = null; state.autoHotspotId = null } }

            )

            Column(

                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 28.dp, bottom = 24.dp),

                horizontalAlignment = Alignment.CenterHorizontally

            ) {

                Text(

                    near?.let { AppLang.t(it.zh, it.en) } ?: AppLang.t("横屏：摇杆+互动键 · 点画面不动", "Joystick + Act · map tap disabled"),

                    fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold,

                    color = if (near != null) Lime else Color.White.copy(alpha = 0.72f),

                    modifier = Modifier.padding(bottom = 8.dp).clip(RoundedCornerShape(50)).background(Color(0xCC0B1F20)).padding(horizontal = 11.dp, vertical = 5.dp)

                )

                PressBox(

                    onClick = {

                        state.autoPath.clear(); state.autoTarget = null; state.autoHotspotId = null

                        val h = nearestSpot(spots, state.px, state.py)

                        if (h != null) interact(h) else state.say(AppLang.t("再走近一点：居民、门、新闻栏都能互动", "Step a little closer — residents, doors and the notice board all respond"))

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

            if (state.scene == TownScene.TOWN) Text(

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

                    Modifier.size(mmW, mmH).semantics { contentDescription = "minimapCanvas" }.clip(RoundedCornerShape(8.dp)).border(1.dp, Color.White.copy(alpha = 0.65f), RoundedCornerShape(8.dp))

                        .pointerInput(Unit) {

                            detectTapGestures { off ->

                                val tx = off.x / size.width * TOWN_W; val ty = off.y / size.height * TOWN_H

                                state.jumpTo(tx.coerceIn(14f, TOWN_W - 14f), ty.coerceIn(46f, TOWN_H - 10f))

                            }

                        }

                ) {

                    val frameNow = state.frameTick.longValue

                    if (frameNow < 0L) return@Canvas

                    val kx = size.width / TOWN_W; val ky = size.height / TOWN_H

                    drawRect(Color(0xD9265938), size = size)

                    com.zhaoxi.app.town.TownRegions.ALL.forEach { r ->

                        val un = com.zhaoxi.app.town.TownRegions.canEnter(r, tier)

                        drawRect(if (un) Color(r.color).copy(alpha = 0.72f) else Color(0xAA5A4B6B), Offset(r.x0 * kx, r.y0 * ky), Size((r.x1 - r.x0) * kx, (r.y1 - r.y0) * ky))

                    }

                    TownMapSpec.roads.forEach { rd -> drawRect(Color(0xE0E6D3A3), Offset(rd.x * kx, rd.y * ky), Size(rd.w * kx, rd.h * ky)) }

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

/** 小镇与室内共用的绘制器：缓存 Paint 减少每帧分配；标签全部高对比底+字。 */

class TownDrawEnv(

    val ds: DrawScope, val s: Float, val ox: Float, val oy: Float, val camX: Float, val camY: Float, val pal: TownPal

) {

    private val textPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)

    private val shadowPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {

        color = 0xB0101E18.toInt(); textAlign = android.graphics.Paint.Align.CENTER

    }

    private val pillPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)

    private val fillPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)

    private val triPath = android.graphics.Path()

    private val textWidthCache = HashMap<String, Float>()



    fun sx(x: Float): Float = ox + (x - camX) * s

    fun sy(y: Float): Float = oy + (y - camY) * s

    fun R(x: Float, y: Float, w: Float, h: Float, c: Color) = ds.drawRect(c, Offset(sx(x), sy(y)), Size(w * s, h * s))

    fun C(cx: Float, cy: Float, r: Float, c: Color) = ds.drawCircle(c, r * s, Offset(sx(cx), sy(cy)))

    fun O(cx: Float, cy: Float, rx: Float, ry: Float, c: Color) = ds.drawOval(c, Offset(sx(cx - rx), sy(cy - ry)), Size(rx * 2f * s, ry * 2f * s))

    fun line(x1: Float, y1: Float, x2: Float, y2: Float, c: Color, w: Float = 1.2f) =

        ds.drawLine(c, Offset(sx(x1), sy(y1)), Offset(sx(x2), sy(y2)), strokeWidth = w * s)



    fun pathTri(x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float, c: Color) {

        fillPaint.color = c.toArgb()

        triPath.reset()

        triPath.moveTo(sx(x1), sy(y1)); triPath.lineTo(sx(x2), sy(y2)); triPath.lineTo(sx(x3), sy(y3)); triPath.close()

        ds.drawContext.canvas.nativeCanvas.drawPath(triPath, fillPaint)

    }



    fun T(text: String, x: Float, y: Float, size: Float, color: Color, bold: Boolean = false, center: Boolean = true) {

        val txScreen = sx(x); val tyScreen = sy(y)

        if (txScreen < -240f || txScreen > ds.size.width + 240f || tyScreen < -50f || tyScreen > ds.size.height + 50f) return

        val p = textPaint

        p.textSize = size * s; p.isFakeBoldText = bold

        p.textAlign = if (center) android.graphics.Paint.Align.CENTER else android.graphics.Paint.Align.LEFT

        val isLight = (0.299f * color.red + 0.587f * color.green + 0.114f * color.blue) > 0.62f

        if (isLight) {

            shadowPaint.textSize = size * s; shadowPaint.isFakeBoldText = bold; shadowPaint.textAlign = p.textAlign

            ds.drawContext.canvas.nativeCanvas.drawText(text, sx(x) + 0.8f * s, sy(y) + 0.9f * s, shadowPaint)

        }

        p.color = color.toArgb()

        ds.drawContext.canvas.nativeCanvas.drawText(text, sx(x), sy(y), p)

    }



    fun pill(text: String, cx: Float, baseY: Float, fsize: Float, bg: Color, fg: Color, bold: Boolean = false) {

        val p = pillPaint

        p.textSize = fsize * s; p.isFakeBoldText = bold; p.textAlign = android.graphics.Paint.Align.LEFT

        val cacheKey = "${(p.textSize * 4).toInt()}_${bold}_$text"

        val tw = textWidthCache[cacheKey] ?: p.measureText(text).also {

            if (textWidthCache.size > 1600) textWidthCache.clear()

            textWidthCache[cacheKey] = it

        }

        val pad = 4.4f * s; val h = (fsize + 5.6f) * s

        // 标签锚点在视野外时直接不画，绝不把远处标签夹到屏幕边缘堆成一列

        val anchorX = sx(cx); val anchorY = sy(baseY)

        if (anchorX < -tw * 0.25f || anchorX > ds.size.width + tw * 0.25f || anchorY < 0f || anchorY > ds.size.height + h) return

        val maxLeft = (ds.size.width - tw - pad * 2f - 3f).coerceAtLeast(3f)

        val left = (anchorX - tw / 2f - pad).coerceIn(3f, maxLeft)

        val top = (anchorY - h).coerceIn(3f, (ds.size.height - h - 3f).coerceAtLeast(3f))

        ds.drawRoundRect(bg, Offset(left, top), Size(tw + pad * 2f, h), CornerRadius(h / 2f))

        p.color = fg.toArgb()

        ds.drawContext.canvas.nativeCanvas.drawText(text, left + pad, top + h - 3.8f * s, p)

    }



    /** 深色底浅字地图标签（对比度由 TownParty 保证并写入单测）。 */

    private class TagCall(val text: String, val cx: Float, val baseY: Float, val fsize: Float)

    private val tagQueue = ArrayList<TagCall>()



    /** 浮动标签不立即落笔，统一收集到本帧末尾做「近处才显示 + 气球间距防碰撞」排布。 */

    fun tag(text: String, cx: Float, baseY: Float, fsize: Float = 6.8f) {

        tagQueue.add(TagCall(text, cx, baseY, fsize))

    }



    fun flushTags(px: Float, py: Float, nearId: String?, wideView: Boolean, scene: TownScene) {

        if (tagQueue.isEmpty()) return

        val calls = tagQueue.toList()

        tagQueue.clear()

        val bg = Color(com.zhaoxi.app.data.TownParty.LABEL_BG)

        val fg = Color(com.zhaoxi.app.data.TownParty.LABEL_FG)

        val pad = 4.4f * s

        data class Meta(val key: String, val text: String, val fsize: Float, val w: Float, val h: Float)

        val metas = HashMap<String, Meta>()

        val cands = ArrayList<com.zhaoxi.app.town.TownTagLayout.Candidate>()

        val seen = HashSet<String>()

        val filtered = calls

            .filter { c ->

                val dx = c.cx - px; val dy = c.baseY - py

                val dist = kotlin.math.sqrt(dx * dx + dy * dy)

                val ax = sx(c.cx); val ay = sy(c.baseY)

                if (ax < 10f || ax > ds.size.width - 10f || ay < 10f || ay > ds.size.height - 10f) return@filter false

                when {

                    scene != TownScene.TOWN -> true

                    wideView -> dist <= 330f

                    c.text in listOf("新闻栏", "风车丘") -> dist <= 255f

                    else -> dist <= 185f // 普通小物件走近才亮标签，不再满屏黑标签

                }

            }

            .distinctBy { c -> "${c.text}|${c.cx.toInt()}|${c.baseY.toInt()}" }

            .sortedBy { c -> val dx = c.cx - px; val dy = c.baseY - py; dx * dx + dy * dy }

        filtered.forEachIndexed { idx, c ->

            val key = idx.toString()

            val p = pillPaint

            p.textSize = c.fsize * s; p.isFakeBoldText = true; p.textAlign = android.graphics.Paint.Align.LEFT

            val cacheKey = "${(p.textSize * 4).toInt()}_true_${c.text}"

            val tw = textWidthCache[cacheKey] ?: p.measureText(c.text).also {

                if (textWidthCache.size > 1600) textWidthCache.clear()

                textWidthCache[cacheKey] = it

            }

            val w = tw + pad * 2f; val h = (c.fsize + 5.6f) * s

            val ax = sx(c.cx); val ay = sy(c.baseY)

            metas[key] = Meta(key, c.text, c.fsize, w, h)

            cands.add(com.zhaoxi.app.town.TownTagLayout.Candidate(key, ax - w / 2f, ay - h, w, h, idx))

        }

        val gapPx = (com.zhaoxi.app.town.TownHotspotSpacing.BALLOON_DIAMETER * s * 0.9f).coerceAtLeast(12f)

        val placed = com.zhaoxi.app.town.TownTagLayout.layoutLabels(cands, ds.size.width, ds.size.height, gapPx)

        val canvas = ds.drawContext.canvas.nativeCanvas

        val textPaintPill = pillPaint

        for (pl in placed) {

            val m = metas[pl.key] ?: continue

            ds.drawRoundRect(bg, Offset(pl.left, pl.top), Size(pl.w, pl.h), CornerRadius(pl.h / 2f))

            textPaintPill.textSize = m.fsize * s

            textPaintPill.isFakeBoldText = true

            textPaintPill.color = fg.toArgb()

            canvas.drawText(m.text, pl.left + pad, pl.top + pl.h - 3.8f * s, textPaintPill)

        }

    }



    fun tree(bx: Float, by: Float, sc: Float = 1f) {

        O(bx + 1f, by + 11f * sc, 7f * sc, 2.4f * sc, Color(0x33103018))

        R(bx - 2.2f * sc, by - 1f, 4.4f * sc, 12f * sc, Color(pal.trunk))

        R(bx - 2.2f * sc, by - 1f, 1.4f * sc, 12f * sc, Color(pal.trunk).copy(alpha = 0.7f))

        C(bx, by - 4f * sc, 9.4f * sc, Color(pal.leaf))

        C(bx - 6.2f * sc, by - 1f * sc, 6.2f * sc, Color(pal.leaf))

        C(bx + 6.2f * sc, by - 1f * sc, 6.2f * sc, Color(pal.leaf))

        C(bx - 2f * sc, by - 8f * sc, 6.4f * sc, Color(pal.leaf2))

        C(bx + 2.4f * sc, by - 4.5f * sc, 5.6f * sc, Color(pal.leaf2))

        C(bx - 2.5f * sc, by - 6.5f * sc, 2.8f * sc, Color(pal.leaf3))

    }



    fun house(cx: Float, baseY: Float, w: Float, h: Float, roof: Color, wall: Color, signZh: String, signEn: String, lit: Boolean, accent: Color, doorLit: Boolean, glow: Boolean) {

        val x = cx - w / 2f

        val y = baseY - h

        O(cx, baseY + 1f, w * 0.56f, 4.4f, Color(0x3D182A1C))

        // 墙体 + 两侧立体阴影

        R(x, y + h * 0.40f, w, h * 0.60f, wall)

        R(x, y + h * 0.40f, w * 0.08f, h * 0.60f, Color(0x14000000))

        R(x + w * 0.90f, y + h * 0.40f, w * 0.10f, h * 0.60f, Color(0x24000000))

        R(x, baseY - 2.2f, w, 2.2f, Color(0x33000000))

        // 烟囱

        R(x + w * 0.74f, y - 1f, 6f, 12f, Color(0xFF9C5A3C)); R(x + w * 0.74f - 1f, y - 2f, 8f, 2.4f, Color(0xFF7A422A))

        // 屋顶三层 + 瓦楞线 + 檐口高光

        R(x - 4f, y + h * 0.24f, w + 8f, h * 0.18f, roof)

        R(x + 2f, y + h * 0.10f, w - 4f, h * 0.17f, roof)

        R(x + 8f, y - 2f, w - 16f, h * 0.14f, roof)

        for (k in 1..4) {

            val yy = y - 2f + k * (h * 0.44f) / 4.5f

            val inset = (4 - k) * 1.4f

            R(x - 2f + inset + 4f, yy, (w - inset * 2f).coerceAtLeast(8f), 0.9f, Color(0x22000000))

        }

        R(x - 4f, y + h * 0.40f - 1.6f, w + 8f, 2.4f, Color(0xFF8A6A45))

        R(x + 8f, y - 2f, w - 16f, 1.8f, Color.White.copy(alpha = 0.30f))

        // 招牌（深底高对比）

        val label = AppLang.t(signZh, signEn)

        val signW = if (w >= 80f) 62f else 44f

        R(cx - signW / 2f, y + h * 0.38f, signW, 11.4f, Color(com.zhaoxi.app.data.TownParty.SIGN_BG))

        val fs = if (label.length > 5 && label.any { it.code < 128 }) 5.4f else 7.2f

        T(label, cx, y + h * 0.38f + 8.3f, fs, Color(if (lit) com.zhaoxi.app.data.TownParty.SIGN_LIT_FG else com.zhaoxi.app.data.TownParty.SIGN_LOCKED_FG), bold = true)

        // 窗与窗棂

        val win = if (lit || glow) Color(0xFFFFE08A) else Color(0xFF9BB5B0)

        R(x + w * 0.12f, y + h * 0.56f, w * 0.18f, h * 0.17f, win)

        R(x + w * 0.70f, y + h * 0.56f, w * 0.18f, h * 0.17f, win)

        R(x + w * 0.20f, y + h * 0.56f, 1.2f, h * 0.17f, Color(0xFF6B4A2E)); R(x + w * 0.78f, y + h * 0.56f, 1.2f, h * 0.17f, Color(0xFF6B4A2E))

        R(x + w * 0.12f, y + h * 0.63f, w * 0.18f, 1.1f, Color(0xFF6B4A2E)); R(x + w * 0.70f, y + h * 0.63f, w * 0.18f, 1.1f, Color(0xFF6B4A2E))

        // 门框与门板

        R(cx - w * 0.12f, baseY - h * 0.30f, w * 0.24f, h * 0.30f, Color(0xFF8A6A45))

        R(cx - w * 0.10f, baseY - h * 0.28f, w * 0.20f, h * 0.28f, if (doorLit || glow) Color(0xFF5B3A22) else Color(0xFF5E564B))

        C(cx + w * 0.06f, baseY - h * 0.13f, 1.3f, Color(0xFFFFD86B))

        if (lit || glow) C(cx, baseY - 2f, 14f, accent.copy(alpha = 0.13f))

    }



    fun frontHouse(cx: Float, topY: Float, w: Float, h: Float, wall: Color, strip: Color, awn1: Color, awn2: Color, signZh: String, signEn: String, accent: Color, glow: Boolean) {

        val x = cx - w / 2f

        O(cx, topY + h - 2f, w * 0.54f, 4f, Color(0x4018281C))

        R(x, topY, w, h, wall)

        R(x, topY + h - 5f, w, 5f, Color(0x22000000))

        R(x + w - 4f, topY, 4f, h, Color(0x1A000000))

        val n = 10; val sw = w / n

        for (k in 0 until n) {

            R(x + k * sw, topY, sw, 9f, if (k % 2 == 0) awn1 else awn2)

            C(x + k * sw + sw / 2f, topY + 9f, sw / 2f, if (k % 2 == 0) awn1 else awn2)

        }

        R(x, topY - 1.5f, w, 2.4f, strip)

        val label = AppLang.t(signZh, signEn)

        val signW = if (w >= 80f) 56f else 50f

        R(cx - signW / 2f, topY - 14.5f, signW, 12.5f, Color(com.zhaoxi.app.data.TownParty.SIGN_BG))

        T(label, cx, topY - 5.4f, 7f, Color(0xFFDDF26B), bold = true)

        R(cx - 10f, topY + 11f, 20f, 23f, Color(0xFF4A3220))

        R(cx - 7.4f, topY + 13.4f, 14.8f, 20f, Color(0xFFFFE2A6).copy(alpha = if (glow) 0.95f else 0.62f))

        C(cx + 4.6f, topY + 23f, 1.2f, Color(0xFF6B4A2E))

        R(cx - 12f, topY + 34f, 24f, 3f, Color(0xFFC9B685))

        val win = if (glow) Color(0xFFFFE08A) else Color(0xFFBFE0E8)

        R(x + 8f, topY + 15f, 16f, 14f, win); R(x + w - 24f, topY + 15f, 16f, 14f, win)

        R(x + 15.4f, topY + 15f, 1.2f, 14f, Color(0xFF6B4A2E)); R(x + w - 16.6f, topY + 15f, 1.2f, 14f, Color(0xFF6B4A2E))

        if (glow) C(cx, topY + 10f, 12f, accent.copy(alpha = 0.18f))

    }



    fun santaHat(x: Float, by: Float, dir: Int) {

        R(x - 6.8f, by - 30f, 13.6f, 3f, Color.White)

        pathTri(x - 6.4f, by - 30f, x + 6.4f, by - 30f, x + dir * 3.4f, by - 40f, Color(0xFFD32F2F))

        pathTri(x - 5f, by - 30f, x + 1f, by - 30f, x + dir * 3.4f, by - 40f, Color(0xFFE8483F))

        C(x + dir * 3.4f, by - 40f, 2.4f, Color.White)

    }



    /** 统一 Q 版角色建模：摆腿、摆臂、鞋、衣领、双眼、发型、帽子与彩花球动作全部一致。 */

    fun chibi(

        x: Float, y: Float, dir: Int, walking: Boolean, t: Float, seed: Float,

        shirt: Color, pants: Color, skin: Color, hair: Color,

        strawHat: Boolean = false, santaHat: Boolean = false, partyHat: Color? = null,

        cheering: Boolean = false, carryingPom: Boolean = false, working: Boolean = false

    ) {

        val bob = if (cheering) abs(sin(t * 14f + seed)) * 2.2f else if (walking) abs(sin(t * 10f + seed)) * 1.5f else sin(t * 2.2f + seed) * 0.32f

        val by = y - bob

        O(x, y + 1.8f, 8.8f, 2.8f, Color(0x40203020))

        val swing = if (walking) sin(t * 10f + seed) * 1.7f else 0f

        // 腿与鞋（脚底正好落在 y）

        R(x - 4.3f + swing * 0.3f, by - 5.5f, 3.2f, 4.2f, pants); R(x + 1.1f - swing * 0.3f, by - 5.5f, 3.2f, 4.2f, pants)

        R(x - 4.5f + swing * 0.3f, by - 1.8f, 3.6f, 1.8f, Color(0xFF26221F)); R(x + 0.9f - swing * 0.3f, by - 1.8f, 3.6f, 1.8f, Color(0xFF26221F))

        // 手臂（庆祝时高举彩花球）

        if (working && !cheering) {

            val reach = abs(sin(t * 13f)) * 6.5f

            R(x - 8.2f, by - 16.6f, 2.6f, 7.5f, shirt)

            if (dir > 0) { R(x + 5f, by - 17f - reach * 0.5f, 7.5f + reach * 0.4f, 2.6f, shirt); C(x + 12f + reach * 0.4f, by - 16f - reach * 0.5f, 1.8f, skin) }

            else { R(x - 12.5f - reach * 0.4f, by - 17f - reach * 0.5f, 7.5f + reach * 0.4f, 2.6f, shirt); C(x - 12f - reach * 0.4f, by - 16f - reach * 0.5f, 1.8f, skin) }

        } else if (cheering) {

            R(x - 9.4f, by - 24.5f, 2.8f, 8.2f, skin); R(x + 6.6f, by - 24.5f, 2.8f, 8.2f, skin)

            val cols = listOf(Color(0xFFFF5D73), Color(0xFFFFC93C), Color(0xFF4CC9F0), Color(0xFF9B5DE5))

            for (k in 0..3) {

                val a = t * 5f + k * 1.57f

                C(x - 8f + cos(a) * 2.6f, by - 26.5f + sin(a) * 2f, 2.8f, cols[k])

                C(x + 8f + cos(-a) * 2.6f, by - 26.5f + sin(-a) * 2f, 2.8f, cols[(k + 2) % 4])

            }

        } else {

            R(x - 8.2f, by - 16.6f + swing * 0.4f, 2.6f, 8.2f, shirt); R(x + 5.6f, by - 16.6f - swing * 0.4f, 2.6f, 8.2f, shirt)

            R(x - 8.2f, by - 10.4f + swing * 0.4f, 2.6f, 2.4f, skin); R(x + 5.6f, by - 10.4f - swing * 0.4f, 2.6f, 2.4f, skin)

            if (carryingPom) {

                C(x - 8f, by - 9f, 2.6f, Color(0xFFFF5D73)); C(x + 8f, by - 9f, 2.6f, Color(0xFF4CC9F0))

            }

        }

        // 身体

        R(x - 5.8f, by - 17f, 11.6f, 11.6f, shirt)

        R(x - 5.8f, by - 17f, 2f, 11.6f, Color(0x1F000000))

        R(x - 2f, by - 17f, 4f, 2.6f, Color(0xFFE9DFC4).copy(alpha = 0.85f))

        R(x - 5.8f, by - 6.8f, 11.6f, 1.4f, Color(0x33000000))

        // 头与头发

        R(x - 5.3f, by - 26.2f, 10.6f, 9.2f, skin)

        R(x - 6f, by - 28.8f, 12f, 4.2f, hair)

        R(x + if (dir > 0) -6f else 4.3f, by - 26.2f, 1.8f, 5f, hair)

        R(x - 4f, by - 28.2f, 6f, 1.2f, Color.White.copy(alpha = 0.18f))

        // 双眼 + 腮红

        val ex = dir * 1.3f

        R(x - 3.2f + ex, by - 23.2f, 1.25f, 1.8f, Color(0xFF1E1A17)); R(x + 1.4f + ex, by - 23.2f, 1.25f, 1.8f, Color(0xFF1E1A17))

        C(x - 3.6f + ex, by - 20.6f, 1f, Color(0x55FF7A8A)); C(x + 3f + ex, by - 20.6f, 1f, Color(0x55FF7A8A))

        if (strawHat && !santaHat) {

            R(x - 8f, by - 29.5f, 16f, 2.6f, Color(0xFF5D4037)); R(x - 4.6f, by - 32f, 9.2f, 2.8f, Color(0xFF6D4C41))

        } else if (santaHat) {

            santaHat(x, by, dir)

        } else if (partyHat != null) {

            pathTri(x - 6.5f, by - 28.5f, x + 6.5f, by - 28.5f, x, by - 40f, partyHat)

            R(x - 3f, by - 33f, 6f, 1.6f, Color(0xFFFFE27A))

            C(x, by - 40f, 2f, Color.White)

        }

    }



    fun heart(cx: Float, cy: Float, r: Float, c: Color) {

        C(cx - r * 0.5f, cy - r * 0.3f, r * 0.55f, c)

        C(cx + r * 0.5f, cy - r * 0.3f, r * 0.55f, c)

        pathTri(cx - r * 1.02f, cy - r * 0.15f, cx + r * 1.02f, cy - r * 0.15f, cx, cy + r, c)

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

    playerAction: String = "",

    playerSantaHat: Boolean = false,

    npcSantaHat: Boolean = false,

    cheerBursts: List<Long> = emptyList(),

    cheerActive: Boolean = false,

    camState: TownGameState? = null,

    actionEffects: List<ActionEffect> = emptyList()

) {

    val t = tickMs / 1000f

    val s = min(size.width / (if (wideView) 520f else 360f), size.height / (if (wideView) 346f else 240f))

    val viewW = size.width / s

    val viewH = size.height / s

    val isTown = scene == TownScene.TOWN

    val cam: Pair<Float, Float> = if (isTown) {

        val target = townCamera(px, py, viewW, viewH)

        val st = camState

        if (st != null) {

            // 生活场景联动构图：靠近影院/站台或放映/出发会话期间镜头轻微上移，避开顶部三行 chip 与底部提示胶囊遮挡场景主体

            val lifeBiasY = run {

                val nearLife = st.lifeScenes.any { sc ->

                    val dx = st.px - sc.hotspot.x; val dy = st.py - sc.hotspot.y

                    dx * dx + dy * dy < 150f * 150f

                }

                if (landscape) 0f else if (nearLife || st.lifeSessionKind.isNotEmpty()) -68f else -28f

            }

            val tyCam = (target.second + lifeBiasY).coerceIn(0f, TOWN_H - viewH)

            if (st.camX.isNaN()) { st.camX = target.first; st.camY = tyCam }

            else {

                st.camX += (target.first - st.camX) * 0.18f

                st.camY += (tyCam - st.camY) * 0.18f

            }

            Pair(st.camX, st.camY)

        } else target

    } else Pair(0f, 0f)

    val camX = cam.first; val camY = cam.second

    val ox = if (isTown) 0f else (size.width - 360f * s) / 2f

    val oy = if (isTown) 0f else (size.height - 240f * s) / 2f

    val env = TownDrawEnv(this, s, ox, oy, camX, camY, pal)

    val scenePeers = peers.filter { (it.scene.ifBlank { "TOWN" }) == scene.name }

    if (isTown) drawOutdoorTownScene(env, t, minute, tier, owned, running, paused, progress, enforced, nearId, landscape, agents, wallMs, px, py, facing, moving, playerAction, scenePeers, theme, birthdays, farmPlots, pal, playerSantaHat, npcSantaHat, cheerBursts, cheerActive, actionEffects, camState)

    else drawIndoorTownScene(env, scene, running, paused, progress, enforced, owned, t, px, py, facing, moving, nearId, agents, playerSantaHat, playerAction, scenePeers)

    env.flushTags(px, py, nearId, wideView, scene)

}



private fun DrawScope.drawOutdoorTownScene(

    env: TownDrawEnv, t: Float, minute: Float, tier: Int, owned: Set<String>, running: Boolean, paused: Boolean,

    progress: Float, enforced: Boolean, nearId: String?, landscape: Boolean, agents: TownAgents, wallMs: Long,

    px: Float, py: Float, facing: Int, moving: Boolean, playerAction: String, peers: List<com.zhaoxi.app.world.WorldPeer>,

    theme: com.zhaoxi.app.data.TownTheme, birthdays: List<com.zhaoxi.app.data.BirthdayPerson>,

    farmPlots: List<com.zhaoxi.app.data.FarmPlot>, pal: TownPal,

    playerSantaHat: Boolean, npcSantaHat: Boolean, cheerBursts: List<Long>, cheerActive: Boolean,

    actionEffects: List<ActionEffect> = emptyList(), camState: TownGameState? = null

) {

    val dark = lightAt(minute).second > 0.2f



    // ================================================= 第一层：地面（草地 / 路网 / 广场 / 水面 / 跑道 / 田垄）

    with(env) {

        drawRect(Color(0xFF14231D), size = size)

        // 静态草地棋盘/道路/广场砖预渲染 Bitmap 缓存：每帧一次 drawImage 替代 ~1350 次 drawRect

        run {

            val bmp = TownGroundCache.get(pal)

            val vl = camX.coerceIn(0f, TOWN_W); val vt = camY.coerceIn(0f, TOWN_H)

            val vr = (camX + size.width / s).coerceIn(0f, TOWN_W); val vb = (camY + size.height / s).coerceIn(0f, TOWN_H)

            if (vr > vl && vb > vt) {

                val sl = vl.toInt(); val st = vt.toInt()

                val sw = minOf((vr - vl).toInt() + 1, 1280 - sl)

                val sh = minOf((vb - vt).toInt() + 1, 820 - st)

                drawImage(

                    image = bmp.asImageBitmap(),

                    srcOffset = androidx.compose.ui.unit.IntOffset(sl, st),

                    srcSize = androidx.compose.ui.unit.IntSize(sw, sh),

                    dstOffset = androidx.compose.ui.unit.IntOffset(sx(sl.toFloat()).toInt(), sy(st.toFloat()).toInt()),

                    dstSize = androidx.compose.ui.unit.IntSize(((sw) * s).toInt() + 1, ((sh) * s).toInt() + 1)

                )

            }

        }



        // 西池：池岸、碧水、游鱼、涟漪、荷叶

        O(72f, 193f, 48f, 30f, Color(pal.water2))

        O(72f, 193f, 44f, 26f, Color(pal.water))

        O(72f, 190f, 34f, 15f, Color(0xFF6FC6E4).copy(alpha = 0.55f))

        val fishA = t * 0.45f

        O(72f + cos(fishA) * 22f, 193f + sin(fishA) * 10f, 5f, 2f, Color(0xFFFF9A4A))

        O(72f - cos(fishA * 1.2f) * 18f, 194f + sin(fishA * 1.2f) * 9f, 4f, 1.8f, Color(0xFFFFF2D8))

        val ripple = ((t * 0.9f) % 1f)

        drawCircle(Color(0xFFB9E9F7).copy(alpha = 0.65f * (1f - ripple)), radius = (7f + ripple * 28f) * s, center = Offset(sx(72f), sy(193f)), style = Stroke(1.2f * s))

        R(58f, 186f, 10f, 3.4f, Color(0xFF3F9E62)); R(62f, 183f, 3f, 2.2f, Color(0xFF5CBD7C))

        tag("西池 · 钓鱼", 72f, 212f, 6.2f)



        // 镜湖与木栈桥、湖上小船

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

            for (k in 0..7) { R(1120f + k * 4f, 298f + (k % 3), 1.2f, 13f, Color(0xFF5A8F46)); C(1120.6f + k * 4f, 297f + (k % 3), 1.4f, Color(0xFF9C6B3C)) }

            O(1010f, 350f, 4f, 2.5f, Color(0xFFFFF4D8)); C(1014f, 348f, 2f, Color(0xFFFFF4D8)); C(1015f, 348f, 0.8f, Color(0xFFFFA62B))

            tag("镜湖 · 栈桥钓鱼", 1045f, 428f)

        }



        // 原东操场已移除，改为普通林荫草坪（不再有任何操场跑道、标签或跑步热区）
        run {
            O(636f, 170f, 58f, 30f, Color(0xFF88C274))
            O(636f, 170f, 44f, 22f, Color(0xFF7EB869))
            C(610f, 160f, 9f, Color(0xFF4F9C62)); C(614f, 155f, 6.5f, Color(0xFF67B473))
            C(660f, 178f, 8f, Color(0xFF4F9C62)); C(656f, 173f, 6f, Color(0xFF67B473))
        }
        // 车站环线铁轨（车辆放排序层）

        run {

            val tcx = 1025f; val tcy = 146f

            drawOval(Color(0xFF7A6B52), Offset(sx(tcx - 76f), sy(tcy - 15f)), Size(152f * s, 30f * s), style = Stroke(1.8f * s))

            drawOval(Color(0xFFCFC4A4), Offset(sx(tcx - 72f), sy(tcy - 12f)), Size(144f * s, 24f * s), style = Stroke(1.2f * s))

        }



        // 灌溉渠与 12 块农田

        R(828f, 596f, 342f, 2.4f, Color(0xCC67BFE0)); R(828f, 652f, 342f, 2.4f, Color(0xCC67BFE0))

        TownMapSpec.plots.forEach { pl ->

            val fp0 = farmPlots.firstOrNull { it.index == pl.i } ?: com.zhaoxi.app.data.FarmPlot(pl.i)

            val fp = com.zhaoxi.app.data.TownFarmLogic.settle(fp0, wallMs)

            val st = if (fp.cropId.isBlank()) -1 else kotlin.math.floor(fp.growth).toInt().coerceIn(0, 4)

            val x = pl.x; val y = pl.y

            R(x - 36f, y - 15f, 72f, 30f, Color(0xFF8E6B42))

            R(x - 33f, y - 12f, 66f, 24f, if (fp.watered) Color(0xFF5A3922) else Color(0xFF764D2D))

            for (r in 0..2) R(x - 30f, y - 7f + r * 7f, 60f, 1.6f, if (fp.watered) Color(0xFF422816) else Color(0xFF5E3C22))

            R(x - 38f, y - 17f, 11f, 7f, Color(0xFFF7F0D8)); T("${pl.i + 1}", x - 32.5f, y - 11.5f, 4.6f, Color(0xFF5A3A20), bold = true)

            if (st >= 0) {

                val crop = com.zhaoxi.app.data.farmCropOf(fp.cropId)

                val sway = sin(t * TownMotionPace.GENTLE_SWAY_RAD_PER_SEC + pl.i) * 1f

                for (k in 0 until 5) {

                    val cx = x - 24f + k * 12f; val cy = y + if (k % 2 == 0) -3f else 4f

                    when (st) {

                        0 -> C(cx, cy, 1.4f, Color(0xFFEAD8A4))

                        1 -> { R(cx - 0.7f, cy - 4f, 1.4f, 4.2f, Color(0xFF4E9B54)); O(cx - 2f, cy - 4f, 2.4f, 1.4f, Color(0xFF7BD66F)); O(cx + 2f, cy - 5f, 2.4f, 1.4f, Color(0xFF7BD66F)) }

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

                    val tw = (sin(t * 1.3f + pl.i) + 1f) * 0.5f

                    C(x + 27f, y - 13f, 2f + tw * 1f, Color(0xFFFFEC6E).copy(alpha = 0.5f + tw * 0.28f))

                    T("可收", x + 8f, y - 17f, 5f, Color(0xFFFFF6D6), bold = true)

                }

            }

        }



        // 新年 / 春节地面福字（在地面层，人物踩过自然遮挡）

        if (theme == com.zhaoxi.app.data.TownTheme.LUNAR_NEW_YEAR || theme == com.zhaoxi.app.data.TownTheme.NEW_YEAR || theme == com.zhaoxi.app.data.TownTheme.LANTERN || theme == com.zhaoxi.app.data.TownTheme.MID_AUTUMN || theme == com.zhaoxi.app.data.TownTheme.LABA) {

            R(222f, 162f, 16f, 16f, Color(0xFFC62828)); R(223.5f, 163.5f, 13f, 13f, Color(0xFFD63A2F))

            T("福", 230f, 174.5f, 10f, Color(0xFFFFD86B), bold = true)

        }



        // 4 块新开发区域的浅色地表底色与专属环境小景

        com.zhaoxi.app.town.TownRegions.ALL.forEach { r ->

            R(r.x0 + 2f, r.y0 + 2f, r.x1 - r.x0 - 4f, r.y1 - r.y0 - 4f, Color(r.color).copy(alpha = 0.06f))

        }

        drawRegionAmbientProps(env, t)

        TownLifeSceneModels.drawGroundPads(env, camState?.lifeScenes.orEmpty(), t)



        // 近处互动点地面光圈（画在脚下，不压人物）

        if (nearId != null && !nearId.startsWith("agent:")) {

            (com.zhaoxi.app.town.TownHotspotSpacing.relax(townSpots(), indoor = false) + listOf(TownFestivalModels.altarHotspot) + (camState?.lifeScenes?.map { it.hotspot }.orEmpty() + camState?.dayProps?.map { com.zhaoxi.app.ui.screens.TownDayAmbienceView.hotspotOf(it) }.orEmpty())).firstOrNull { it.id == nearId }?.let { h ->

                val pulse = 0.5f + 0.5f * sin(t * 1.6f)

                drawCircle(Color(0xFFFFF27A).copy(alpha = 0.32f + 0.25f * pulse), radius = (12f + pulse * 4f) * s, center = Offset(sx(h.x), sy(h.y)), style = Stroke(1.8f * s))

            }

        }

    }



    // ================================================= 第二层：纵深排序对象（房屋 / 树 / 摊位 / NPC / 玩家）

    val sorted = ArrayList<Pair<Float, () -> Unit>>(160)
    // 本帧手提灯/花灯灯芯世界坐标（在排序绘制阶段收集，雾层之后画弥散光晕）
    val handLightWorlds = ArrayList<Pair<Float, Float>>(20)

    fun add(sortY: Float, block: () -> Unit) { sorted.add(sortY to block) }



    // 北排六栋主建筑（带圣诞花环 / 春节春联）

    val northSpecs = listOf(

        floatArrayOf(46f, 112f, 46f, 46f), floatArrayOf(112f, 112f, 42f, 42f), floatArrayOf(178f, 112f, 44f, 44f),

        floatArrayOf(244f, 112f, 44f, 44f), floatArrayOf(310f, 112f, 44f, 46f)

    )

    val northColors = listOf(

        arrayOf(0xFF8A5A34L, 0xFFEAD9B8L, 0xFFFFC27AL, "木工坊", "Carpentry"),

        arrayOf(0xFFC4693EL, 0xFFF0DDC2L, 0xFFFF9A4AL, "陶窑", "Kiln"),

        arrayOf(0xFF8A5AA8L, 0xFFF2E4D2L, 0xFFF2B8E8L, "织造坊", "Weaving"),

        arrayOf(0xFF2F7E78L, 0xFFE6EFE9L, 0xFF8FE6D8L, "巧工阁", "Gadgets"),

        arrayOf(0xFF3D5DBFL, 0xFFE7E4D6L, 0xFF9DB4FFL, "星象台", "Star Deck")

    )

    for (i in 0..4) {

        val sp = northSpecs[i]; val col = northColors[i]

        val open = when (i) { 0 -> true; 1 -> tier >= 2; 2 -> tier >= 3; 3 -> tier >= 4; else -> tier >= 5 }

        add(112f) {

            with(env) {

                val cx = sp[0]; val baseY = sp[1]; val w = sp[2]; val h = sp[3]

                house(cx, baseY, w, h, Color(col[0] as Long), Color(col[1] as Long), col[3] as String, col[4] as String, open, Color(col[2] as Long), open, dark)

                if (theme == com.zhaoxi.app.data.TownTheme.CHRISTMAS) {

                    drawCircle(Color(0xFF1E7A4D), radius = 4.2f * s, center = Offset(sx(cx), sy(baseY - 15f)), style = Stroke(2.2f * s))

                    C(cx, baseY - 11f, 1.6f, Color(0xFFD32F2F))

                }

                if (i == 1 && tier >= 2) {

                    R(146f, 68f, 5f, 12f, Color(0xFF8A5A3C))

                    for (k in 0..2) {

                        val ph = ((t * 0.55f + k * 0.33f) % 1f)

                        C(148.5f + sin(ph * 6f) * 3f, 64f - ph * 18f, 2.6f - ph * 1.4f, Color(0xFFE4E4DC).copy(alpha = 0.5f * (1f - ph)))

                    }

                }

                if (i == 4 && tier >= 5) {

                    val glow = 0.5f + 0.5f * sin(t * 2.2f)

                    C(cx, 54f, 9f, Color(0xFF9DB4FF).copy(alpha = 0.25f + 0.3f * glow))

                    R(cx - 2f, 50f, 4f, 4f, Color(0xFFF2EDA6))

                }

                if (i == 0 && running) {

                    val spark = (t * 1.7f) % 1f

                    C(cx + sin(spark * 9f) * 5f, 106f - spark * 12f, 1.6f, Color(0xFFFFD86B).copy(alpha = 1f - spark))

                }

            }

        }

    }

    add(112f) {

        with(env) {

            house(400f, 112f, 88f, 68f, Color(0xFF7A4B8F), Color(0xFFF1E7D8), "图书馆", "Library", true, Color(0xFFFFE3A8), true, dark)

            C(400f, 86f, 5.4f, Color(0xFF14231D)); C(400f, 86f, 4.2f, Color(0xFFFFF2C9)); R(399.5f, 82.4f, 1f, 3.8f, Color(0xFF3D3D3D)); R(400f, 86f, 3f, 1f, Color(0xFF3D3D3D))

            if (theme == com.zhaoxi.app.data.TownTheme.LUNAR_NEW_YEAR || theme == com.zhaoxi.app.data.TownTheme.NEW_YEAR) {

                R(374f, 86f, 5f, 25f, Color(0xFFC62828)); R(421f, 86f, 5f, 25f, Color(0xFFC62828))

                R(386f, 73f, 28f, 7f, Color(0xFFC62828)); T("春", 400f, 79f, 6f, Color(0xFFFFD86B), bold = true)

            }

        }

    }



    // 南排店铺（sortY 为墙基南沿，站在北侧雨棚外时房屋在前，绕到南面时人物在前）

    add(298f) { with(env) { frontHouse(84f, 244f, 78f, 54f, Color(0xFFF3E3C8), Color(0xFF8A5A34), Color(0xFFC4693E), Color(0xFFF7EDD6), "咖啡馆", "Café", Color(0xFFFFC27A), dark) } }

    add(298f) { with(env) { frontHouse(238f, 244f, 84f, 54f, Color(0xFFEDE6D6), Color(0xFF2F7E78), Color(0xFF2F8F83), Color(0xFFF7EDD6), "食堂", "Canteen", Color(0xFFFFD98A), dark) } }

    add(298f) { with(env) { frontHouse(396f, 244f, 78f, 54f, Color(0xFFE4E9F2), Color(0xFF5B6B73), Color(0xFF7C5CBF), Color(0xFFF7EDD6), "宿舍", "Dorm", Color(0xFFBFC8FF), dark) } }

    add(296f) {

        with(env) {

            frontHouse(318f, 250f, 54f, 46f, Color(0xFF2B2550), Color(0xFF7A4BD0), Color(0xFF3D2F8F), Color(0xFFE8DFFF), "游戏厅", "Arcade", Color(0xFF67E8F9), true)

            val neon = 0.65f + 0.3f * sin(t * 1.2f)

            R(296f, 277f, 44f, 10f, Color(0xFF120E2E))

            T("GAME · 2048", 318f, 284.6f, 5.6f, Color(0xFF67E8F9).copy(alpha = 0.65f + 0.35f * neon), bold = true)

            C(296f, 260f, 3f, Color(0xFFFF6BD5).copy(alpha = 0.55f + 0.35f * neon))

        }

    }



    // 扩建建筑（同源 spec）

    TownMapSpec.buildings.forEach { b ->

        add(b.baseY) {

            with(env) {

                if (b.en == "Barn") {

                    val bx0 = b.x - b.w / 2f; val by0 = b.baseY - b.h

                    O(b.x, b.baseY + 1f, b.w * 0.55f, 4f, Color(0x3D182A1C))

                    R(bx0, by0 + 14f, b.w, b.h - 14f, Color(0xFFC94F3D))

                    R(bx0 + b.w - 6f, by0 + 14f, 6f, b.h - 14f, Color(0x22000000))

                    pathTri(bx0 - 5f, by0 + 16f, b.x, by0 - 8f, bx0 + b.w + 5f, by0 + 16f, parseHex(b.roof, Teal))

                    R(b.x - 12f, b.baseY - 25f, 24f, 25f, Color(0xFF5B2A22)); R(b.x - 8f, b.baseY - 21f, 16f, 17f, Color(0xFF8A3B2E))

                    T("谷仓", b.x, b.baseY + 12f, 7f, Color(0xFFFFF6D6), bold = true)

                } else {

                    house(b.x, b.baseY, b.w, b.h, parseHex(b.roof, Teal), parseHex(b.wall, CardWhite), b.zh, b.en, true, Color(0xFFFFD86B), true, false)

                }

            }

        }

    }



    // 树木（树干底部深度排序，树冠自然遮挡后方角色）

    TownMapSpec.trees.forEach { tr ->

        add(tr.y + 11f * tr.scale) {

            with(env) {

                tree(tr.x, tr.y, tr.scale)

                if (tr.kind == 2) {

                    listOf(-4f to -5f, 4f to -3f, 0f to 1f, 5f to -8f).forEach { (dx, dy) -> C(tr.x + dx * tr.scale, tr.y + dy * tr.scale, 1.7f, Color(0xFFE8483F)) }

                } else if (tr.kind == 1) {

                    listOf(-5f to -3f, 4f to -6f, 1f to 0f).forEach { (dx, dy) -> C(tr.x + dx, tr.y + dy, 1.8f, Color(0xFFFFD6E4)) }

                }

            }

        }

    }



    // 风车（立柱在排序层，叶片半径控制在两房之间不穿墙）

    add(106f) {

        with(env) {

            O(512f, 107f, 10f, 3f, Color(0x3D182A1C))

            R(507f, 62f, 10f, 44f, Color(0xFFF3E8D2)); R(507f, 62f, 2.5f, 44f, Color(0x22000000))

            R(504f, 58f, 16f, 6f, Color(0xFF8A5A34))

            pathTri(503f, 58f, 512f, 48f, 521f, 58f, Color(0xFFA63A2E))

            for (k in 0..3) {

                val a2 = t * TownMotionPace.WINDMILL_RAD_PER_SEC + k * 1.57f

                line(512f, 64f, 512f + cos(a2) * 20f, 64f + sin(a2) * 20f, Color(0xFFFFF4D8), 3.8f)

                C(512f + cos(a2) * 19f, 64f + sin(a2) * 19f, 2.6f, Color(0xFFFFE27A))

            }

            C(512f, 64f, 2.6f, Color(0xFF6B4A2E))

            tag("风车丘", 512f, 140f, 6.2f)

        }

    }



    // 公告栏

    add(180f) {

        with(env) {

            R(124f, 160f, 3f, 26f, Color(0xFF7A5230)); R(143f, 160f, 3f, 26f, Color(0xFF7A5230))

            R(120f, 152f, 30f, 22f, Color(0xFF9C6B3C)); R(122.4f, 154.4f, 25.2f, 17.2f, Color(0xFFF2E3C4))

            R(124.4f, 156.4f, 8f, 6f, Color(0xFFFFD86B)); R(134.4f, 157.6f, 10f, 7f, Color(0xFFBFE3F2)); R(126f, 164.4f, 9f, 5f, Color(0xFFFFC9C0))

            R(117f, 148f, 36f, 4.4f, Color(0xFF5B3A22))

            tag("新闻栏", 135f, 146f, 6.2f)

        }

    }



    // 长椅

    add(210f) {

        with(env) {

            R(346f, 200f, 40f, 4f, Color(0xFF9C6B3C)); R(350f, 204f, 3f, 6f, Color(0xFF6B4A2E)); R(378f, 204f, 3f, 6f, Color(0xFF6B4A2E)); R(346f, 194f, 40f, 3.4f, Color(0xFFB9803F))

        }

    }



// 原中央许愿池已按用户要求彻底移除：不画水池模型、不画文字标签、无碰撞体，广场中间恢复干净空地

        // 花圃与小菜畦（补齐原先只有热区没有画面的菜畦）

    add(260f) {

        with(env) {

            R(440f, 246f, 28f, 14f, Color(0xFFB58B5A)); R(442f, 248f, 24f, 10f, Color(0xFF6B4A2E))

            for (k in 0..5) {

                val fx = 444.5f + k * 3.8f; val fy = 251f + (k % 2) * 3f

                R(fx, fy - 3f, 1f, 3f, Color(0xFF4E8F4E))

                C(fx + 0.5f, fy - 3.6f, 1.5f, if (k % 3 == 0) Color(0xFFFF8A6E) else if (k % 3 == 1) Color(0xFFFFE27A) else Color(0xFFF2B8E8))

            }

            tag("花圃 · 采花", 454f, 243f, 6f)

        }

    }

    add(283f) {

        with(env) {

            R(438f, 267f, 30f, 15f, Color(0xFF8E6B42)); R(440f, 269f, 26f, 11f, Color(0xFF6B4A2E))

            for (k in 0..4) {

                val vx = 443f + k * 5f

                O(vx - 1.2f, 273f, 2.4f, 1.5f, Color(0xFF6EC66E)); O(vx + 1.4f, 272f, 2.4f, 1.5f, Color(0xFF57B85E))

                C(vx, 275.5f, 1.5f, if (k % 2 == 0) Color(0xFFE8483F) else Color(0xFFFF9F43))

            }

            tag("小菜畦", 452f, 296f, 6f)

        }

    }



    // 菜摊（巷子净地）与粮肉铺（东侧草地净地）——补上原先看不见的摊位画面

    add(262f) {

        with(env) {

            R(144f, 248f, 28f, 14f, Color(0xFF9C6B3C)); R(142f, 246f, 32f, 3f, Color(0xFFB9803F))

            R(142f, 238f, 32f, 6f, Color(0xFF2F8F83))

            for (k in 0..4) R(142f + k * 6.4f, 238f, 3.2f, 6f, Color(0xFFF7F4EC))

            C(149f, 245f, 2.4f, Color(0xFFE8483F)); C(154f, 245f, 2.4f, Color(0xFFE8483F))

            O(161f, 245f, 3.6f, 2.6f, Color(0xFF7BD66F)); O(166f, 244f, 3.2f, 2.4f, Color(0xFF57B85E))

            tag("菜摊 · 时令菜", 158f, 235f, 6f)

        }

    }

    add(216f) {

        with(env) {

            R(430f, 200f, 28f, 16f, Color(0xFF9C6B3C)); R(428f, 198f, 32f, 3f, Color(0xFFB9803F))

            R(428f, 190f, 32f, 6f, Color(0xFFB03A2E))

            for (k in 0..4) R(428f + k * 6.4f, 190f, 3.2f, 6f, Color(0xFFFFE8A8))

            O(436f, 196f, 3.2f, 3.8f, Color(0xFFE8C89A)); O(443f, 196f, 3.2f, 3.8f, Color(0xFFE8C89A))

            O(451f, 197f, 4f, 2.8f, Color(0xFFE07868))

            tag("粮肉铺", 444f, 187f, 6f)

        }

    }



    // 树下香菇丛、花坛野花、林间宝箱、湖岸小船（全部补齐画面，不再「隐形热区」）

    add(158f) {

        with(env) {

            listOf(176f to 154f, 183f to 151f, 189f to 155f).forEach { (mx, my) ->

                R(mx - 1.2f, my, 2.4f, 3.6f, Color(0xFFF2E3C4)); O(mx, my, 3.6f, 2.4f, Color(0xFF9C6B3C)); C(mx - 1f, my - 0.8f, 0.7f, Color(0xFFFFF4D8))

            }

        }

    }

    add(168f) {

        with(env) {

            for (k in 0..5) {

                val fx = 292f + k * 3.2f; val fy = 164f + (k % 2) * 3f

                R(fx, fy, 1f, 3f, Color(0xFF3F8F4A))

                C(fx, fy - 1f, 1.8f, listOf(Color(0xFFFF6B8B), Color(0xFFFFD86B), Color(0xFFFFFFFF))[k % 3])

            }

        }

    }

    add(332f) {

        with(env) {

            O(690f, 332f, 11f, 3f, Color(0x3D182A1C))

            R(680f, 321f, 20f, 11f, Color(0xFF8A5A34)); R(680f, 319f, 20f, 4f, Color(0xFF6B4A2E))

            R(683f, 319f, 2f, 13f, Color(0xFFFFC93C)); R(695f, 319f, 2f, 13f, Color(0xFFFFC93C))

            R(688.5f, 323f, 3f, 3.5f, Color(0xFFFFE27A))

        }

    }

    add(400f) {

        with(env) {

            O(922f, 397f, 13f, 4f, Color(0x4018281C))

            O(922f, 393f, 12f, 5f, Color(0xFF8A5A34)); O(922f, 392f, 9.5f, 3.2f, Color(0xFFC58B52))

            line(916f, 391f, 929f, 386f, Color(0xFF6B4A2E), 1.5f)

        }

    }



    // 套圈摊

    add(199f) {

        with(env) {

            R(548f, 188f, 38f, 6f, Color(0xFFB9803F)); R(552f, 178f, 30f, 10f, Color(0xFFFFE4A8))

            listOf(555f to Color(0xFFFF6B6B), 566f to Color(0xFF2F8F83), 577f to Color(0xFF8A4FD6)).forEach { (px, pc) -> R(px - 2f, 172f, 4f, 16f, pc) }

            drawOval(Color(0xFFFF8A6E), Offset(sx(553f), sy(196f)), Size(8f * s, 4f * s), style = Stroke(1.4f * s))

            drawOval(Color(0xFF67E8F9), Offset(sx(568f), sy(198f)), Size(8f * s, 4f * s), style = Stroke(1.4f * s))

            tag("套圈摊", 566f, 170f, 6f)

        }

    }



    // 音乐长椅与风铃架

    add(258f) {

        with(env) {

            R(756f, 252f, 28f, 4f, Color(0xFF9C6B3C)); R(758f, 256f, 3f, 4f, Color(0xFF6B4A2E)); R(779f, 256f, 3f, 4f, Color(0xFF6B4A2E))

            R(755f, 226f, 2.4f, 32f, Color(0xFF7A5230)); R(782f, 226f, 2.4f, 32f, Color(0xFF7A5230)); R(753f, 224f, 34f, 3f, Color(0xFFB9803F))

            for (k in 0..3) {

                val sway = sin(t * 1.1f + k * 0.4f) * 1.0f

                val cx = 761f + k * 6f

                line(cx, 227f, cx + sway, 233f, Color(0xFFE8E2D2), 0.8f)

                R(cx + sway - 0.9f, 233f, 1.8f, 6f, Color(0xFFFFE27A))

            }

            val noteY = 214f - ((t * 8f) % 14f)

            T("♪", 786f, noteY, 8f, Color(0xFFFFF6D6), bold = true)

            tag("听风音乐长椅", 770f, 219f, 6f)

        }

    }



    // 路灯（全量单份绘制，节日挂灯笼/国旗）

    TownMapSpec.lamps.forEach { (lx, ly) ->

        add(ly + 15f) {

            with(env) {

                R(lx - 1.1f, ly, 2.2f, 15f, Color(0xFF33403B)); R(lx - 2.6f, ly - 1.5f, 5.2f, 2f, Color(0xFF33403B))

                C(lx, ly, 3.6f, if (dark) Color(0xFFFFE9A8) else Color(0xFFF0E9D6))

                if (theme == com.zhaoxi.app.data.TownTheme.LUNAR_NEW_YEAR || theme == com.zhaoxi.app.data.TownTheme.NEW_YEAR) {

                    R(lx + 1.5f, ly + 1f, 5f, 1.2f, Color(0xFF5B3A22))

                    O(lx + 6f, ly + 7f, 4.2f, 3.6f, Color(0xFFD63A2F))

                    R(lx + 4f, ly + 3f, 4f, 1.3f, Color(0xFFFFD86B)); R(lx + 4f, ly + 10f, 4f, 1.3f, Color(0xFFFFD86B))

                }

                if (theme == com.zhaoxi.app.data.TownTheme.NATIONAL_DAY) {

                    val wav = sin(t * 1.3f + lx) * 0.8f

                    R(lx - 9f, ly + 1f, 8f, 6f + wav * 0.3f, Color(0xFFE02828))

                    C(lx - 7.2f, ly + 3f, 1.1f, Color(0xFFFFE27A))

                }

            }

        }

    }



    // 圣诞专属：圣诞树（放在广场与林荫大道之间的净地，不压房屋不压路）

    if (theme == com.zhaoxi.app.data.TownTheme.CHRISTMAS) {

        add(202f) {

            with(env) {

                val cx = 412f; val by = 196f

                O(cx, by + 2f, 18f, 4f, Color(0x4018281C))

                R(cx - 3f, by - 8f, 6f, 10f, Color(0xFF6D4C41))

                pathTri(cx - 18f, by - 4f, cx + 18f, by - 4f, cx, by - 22f, Color(0xFF1E7A4D))

                pathTri(cx - 14f, by - 16f, cx + 14f, by - 16f, cx, by - 32f, Color(0xFF24915B))

                pathTri(cx - 10f, by - 27f, cx + 10f, by - 27f, cx, by - 41f, Color(0xFF2FAE6E))

                line(cx - 15f, by - 6f, cx - 8f, by - 13f, Color(0xE6FFFFFF), 1.6f); line(cx + 8f, by - 19f, cx + 13f, by - 16f, Color(0xE6FFFFFF), 1.6f)

                listOf(-10f to -10f, 10f to -10f, -6f to -20f, 6f to -22f, 0f to -30f).forEachIndexed { i, (dx, dy) ->

                    val glow = 0.8f + 0.16f * sin(t * 1.1f + i * 0.45f)

                    C(cx + dx, by + dy, 1.9f, listOf(Color(0xFFFF5D73), Color(0xFFFFD86B), Color(0xFF4CC9F0))[i % 3].copy(alpha = glow))

                }

                pathTri(cx, by - 48f, cx - 3.5f, by - 40f, cx + 3.5f, by - 40f, Color(0xFFFFD86B))

                pathTri(cx - 3.5f, by - 45f, cx + 3.5f, by - 45f, cx, by - 39f, Color(0xFFFFD86B))

                // 树下礼盒

                R(cx - 15f, by + 1f, 9f, 8f, Color(0xFFE8483F)); R(cx - 11f, by + 1f, 1.8f, 8f, Color(0xFFFFE27A))

                R(cx + 6f, by + 2f, 9f, 7f, Color(0xFF4CC9F0)); R(cx + 9.6f, by + 2f, 1.8f, 7f, Color(0xFFFFFFFF))

                tag("圣诞树", cx, by - 50f, 6f)

            }

        }

    }



    // 万圣节南瓜灯

    if (theme == com.zhaoxi.app.data.TownTheme.HALLOWEEN) {

        listOf(floatArrayOf(140f, 220f), floatArrayOf(338f, 222f), floatArrayOf(428f, 236f)).forEach { (px, py) ->

            add(py + 4f) {

                with(env) {

                    O(px, py, 5.2f, 4.4f, Color(0xFFFF8A24)); R(px - 0.8f, py - 6f, 1.6f, 2.4f, Color(0xFF3F8F4A))

                    C(px - 1.8f, py - 1f, 1.1f, Color(0xFFFFE27A)); C(px + 1.8f, py - 1f, 1.1f, Color(0xFFFFE27A))

                    R(px - 2.4f, py + 1.4f, 4.8f, 1.3f, Color(0xFF2B2118))

                }

            }

        }

    }



    // 复活节彩蛋与小兔（避开蛋糕桌和长椅净地）

    if (theme == com.zhaoxi.app.data.TownTheme.EASTER) {

        add(226f) {

            with(env) {

                listOf(206f to 218f, 222f to 220f, 324f to 218f).forEachIndexed { i, (ex, ey) ->

                    O(ex, ey, 4f, 5.2f, listOf(Color(0xFFF2B8E8), Color(0xFFFFE27A), Color(0xFF9FE2BF))[i % 3])

                    R(ex - 3f, ey - 0.8f, 6f, 1.6f, Color(0x88FFFFFF))

                }

                O(338f, 225f, 5f, 4f, Color(0xFFF7F2E7)); O(338f, 218f, 4f, 4f, Color(0xFFF7F2E7))

                R(334f, 212f, 2f, 6f, Color(0xFFF7F2E7)); R(339f, 212f, 2f, 6f, Color(0xFFF7F2E7))

                C(339.6f, 218f, 0.8f, Color(0xFF2B2118)); C(336.5f, 221f, 1.2f, Color(0xFFFFB8CA))

            }

        }

    }



    // 情人节玫瑰拱门（高拱顶，人物从门下走过完全不重叠）

    if (theme == com.zhaoxi.app.data.TownTheme.VALENTINE) {

        add(228f) {

            with(env) {

                R(225f, 178f, 3f, 50f, Color(0xFF7A5230)); R(256f, 178f, 3f, 50f, Color(0xFF7A5230))

                R(223f, 168f, 38f, 6f, Color(0xFF2F8F4E))

                for (k in 0..7) {

                    C(225f + k * 4.6f, 168f + (k % 2) * 3f, 2.8f, if (k % 2 == 0) Color(0xFFFF5D8F) else Color(0xFFFFB3C7))

                }

                heart(242f, 179f, 4.5f, Color(0xFFE83A5F))

            }

        }

    }



    // 稻草木人与鸡舍蜂箱细节（原位置在路上的箱子已挪到路旁）

    add(548f) {

        with(env) {

            val wave = sin(t * TownMotionPace.GENTLE_SWAY_RAD_PER_SEC) * 2.2f

            R(834f, 524f, 3f, 24f, Color(0xFF7A5230)); R(824f, 532f + wave * .3f, 24f, 2.6f, Color(0xFF7A5230))

            R(828f, 529f, 14f, 12f, Color(0xFF4E8FBF)); R(831f, 534f, 4f, 4f, Color(0xFFFFD86B))

            C(835.5f, 522f, 4.5f, Color(0xFFE8C89A)); R(828f, 516f, 15f, 3f, Color(0xFFD8B356)); R(831f, 512f, 9f, 5f, Color(0xFFD8B356))

        }

    }

    add(660f) {

        with(env) {

            for (b in 0..2) {

                val bx = 596f + b * 13f; val by = 638f + (b % 2) * 5f

                R(bx - 4f, by - 9f, 8f, 10f, Color(0xFFE8B74E)); R(bx - 5f, by - 11f, 10f, 3f, Color(0xFF9C6B3C)); R(bx - 2f, by - 3f, 4f, 1.5f, Color(0xFF3A2A1C))

                for (m in 0..2) { val ang = t * 4f + b + m * 2f; C(bx + cos(ang) * 9f, by - 13f + sin(ang * 1.3f) * 5f, 1.2f, Color(0xFF2B2118)); C(bx + cos(ang) * 9f, by - 13.8f + sin(ang * 1.3f) * 5f, 1f, Color(0xDDFFFFFF)) }

            }

            tag("蜂箱 · 取蜂蜜", 612f, 656f, 6f)

        }

        with(env) {

            for (i in 0..5) {

                val hx = 702f + i * 14f + sin(t * 1.1f + i * 2f) * 7f

                val hy = 612f + cos(t * 1.4f + i * 1.3f) * 12f

                val peck = abs(sin(t * 6f + i)) * 1.5f

                O(hx, hy, 4.5f, 3.2f, Color(0xFFFFF3DA)); C(hx + 3.6f, hy - 2f + peck * .4f, 2.4f, Color(0xFFFFF3DA))

                C(hx + 3.6f, hy - 4.2f + peck * .4f, 1.1f, Color(0xFFE8563F)); R(hx + 5.4f, hy - 2f + peck * .4f, 2f, 1.2f, Color(0xFFFFB300))

            }

            tag("鸡舍 · 捡鸡蛋", 735f, 668f, 6f)

            tag("朝夕大农场 · 12 块生态菜畦", 1005f, 520f, 6.8f)

        }

    }

    add(534f) {

        with(env) {

            O(790f, 706f, 9f, 6f, Color(0xFFE3C56E)); O(790f, 701f, 7f, 5f, Color(0xFFF0D788))

            R(820f, 520f, 10f, 8f, Color(0xFFB9803F)); R(832f, 523f, 9f, 7f, Color(0xFF9C6B3C))

            R(1182f, 512f, 8f, 6f, Color(0xFF5A8FBF)); C(1180f, 513f, 2.4f, Color(0xFF5A8FBF))

        }

    }

    // 鸡舍围栏地面层（补画在地面不压人）

    run {

        val drawFence = {

            with(env) {

                for (fx in 680..800 step 15) { R(fx.toFloat(), 542f, 2.4f, 9f, Color(0xFFA97B4A)); if (fx < 706 || fx > 732) R(fx.toFloat(), 646f, 2.4f, 9f, Color(0xFFA97B4A)) }

                R(680f, 545f, 120f, 2f, Color(0xFFB98A55)); R(680f, 549f, 120f, 2f, Color(0xFFB98A55))

                R(680f, 649f, 26f, 2f, Color(0xFFB98A55)); R(733f, 649f, 67f, 2f, Color(0xFFB98A55))

            }

        }

        add(552f) { drawFence() }

    }



    // 中式飞檐彩绘牌坊「星愿坊」（四柱落地带青石柱础、旋子彩绘额枋、双层起翘黛瓦与金色吻兽，纯中式古建形制）

    add(124f) { withTransform({ translate(0f, 12f * env.s) }) {

        with(env) {

            val roofC = Color(0xFF364B54); val roofHi = Color(0xFF4E6B76); val gold = Color(0xFFF1C40F); val red = Color(0xFFC0392B); val redDark = Color(0xFF922B21)

            // 青石柱础（四柱落地位 y=112）

            listOf(1146f, 1160f, 1184f, 1198f).forEach { px ->

                R(px - 1f, 109.5f, 6f, 2.5f, Color(0xFFAAA498))

                R(px, 82f, 4f, 28f, red)

                R(px + 2.6f, 82f, 1.4f, 28f, redDark)

            }

            // 额枋（蓝绿旋子彩绘 + 金线箍头）与平板枋

            R(1142f, 81f, 62f, 5f, Color(0xFF2E8B7A))

            R(1142f, 81f, 62f, 1.1f, gold); R(1142f, 85f, 62f, 1.1f, gold)

            for (k in 0..7) R(1145f + k * 7.6f, 82.5f, 3f, 2f, if (k % 2 == 0) Color(0xFF1F6E5F) else gold)

            R(1144f, 90f, 58f, 3f, Color(0xFF287565))

            // 花板垫拱板

            R(1152f, 86f, 6f, 4f, redDark); R(1186f, 86f, 6f, 4f, redDark)

            // 黑底描金匾额「星愿坊」

            R(1161f, 85.5f, 26f, 7f, Color(0xFF2C1E16))

            R(1161f, 85.5f, 26f, 0.9f, gold); R(1161f, 91.6f, 26f, 0.9f, gold)

            T("星愿坊", 1174f, 91.2f, 4.6f, Color(0xFFFFD86B), bold = true)

            // 上层飞檐屋顶（四角起翘 + 正脊吻兽）

            pathTri(1144f, 78f, 1156f, 68f, 1162f, 77f, roofC)

            pathTri(1204f, 78f, 1192f, 68f, 1186f, 77f, roofC)

            pathTri(1156f, 68f, 1192f, 68f, 1194f, 78f, roofHi)

            pathTri(1156f, 68f, 1192f, 78f, 1154f, 78f, roofC)

            R(1152f, 66f, 44f, 2.6f, roofC)

            R(1150f, 64f, 4f, 4f, gold); R(1194f, 64f, 4f, 4f, gold)

            C(1143f, 77.5f, 1.3f, gold); C(1205f, 77.5f, 1.3f, gold)

            // 下层大飞檐

            pathTri(1136f, 84f, 1152f, 76f, 1164f, 82f, roofC)

            pathTri(1212f, 84f, 1196f, 76f, 1184f, 82f, roofC)

            pathTri(1152f, 76f, 1196f, 76f, 1198f, 82f, roofHi)

            pathTri(1152f, 76f, 1196f, 82f, 1150f, 82f, roofC)

            C(1136f, 83.5f, 1.4f, gold); C(1212f, 83.5f, 1.4f, gold)

            T("星愿小庙", 1174f, 122.5f, 5.2f, Color(0xFFFFF4C9), bold = true)

        }

    }}

    // 牌坊前中式三足铜香炉与袅袅青烟（接地 y=118）

    add(130f) { withTransform({ translate(0f, 12f * env.s) }) {

        with(env) {

            val cx = 1174f; val cy = 117f

            O(cx, cy + 1f, 7f, 2f, Color(0x33000000))

            R(cx - 5f, cy - 6f, 10f, 6f, Color(0xFF8D7B5A))

            R(cx - 6f, cy - 7f, 12f, 2f, Color(0xFFB8A27A))

            line(cx - 3.5f, cy, cx - 4f, cy + 1.5f, Color(0xFF5D4E36), 1.2f)

            line(cx + 3.5f, cy, cx + 4f, cy + 1.5f, Color(0xFF5D4E36), 1.2f)

            line(cx, cy - 7f, cx, cy - 12f, Color(0xFFD7A86E), 0.8f)

            for (k in 0..2) {

                val ph = (t * 0.4f + k / 3f) % 1f

                C(cx + sin(ph * 5f + k) * 2.2f, cy - 12f - ph * 14f, 1.2f + ph * 2.2f, Color(0xFFFFFFFF).copy(alpha = 0.32f * (1f - ph)))

            }

        }

    } }



    // 小猫（在池塘东侧空地踱步，已避开咖啡馆雨棚）

    add(246f) {

        with(env) {

            val catX = 132f + sin(t * 0.8f) * 5f

            val catY = 236f + abs(sin(t * 1.3f)) * 1.4f

            O(catX, catY + 1.6f, 6f, 1.8f, Color(0x33203020))

            R(catX - 4.5f, catY - 5.5f, 9f, 5.5f, Color(0xFFF2E3C4))

            R(catX + 3f, catY - 8.5f, 5.5f, 5f, Color(0xFFF2E3C4)); R(catX + 3.2f, catY - 10f, 1.8f, 2f, Color(0xFFE8C89A)); R(catX + 6.2f, catY - 10f, 1.8f, 2f, Color(0xFFE8C89A))

            R(catX + 5.8f, catY - 6.6f, 0.9f, 0.9f, Color(0xFF2B2118))

            R(catX - 5.5f, catY - 4.5f + sin(t * 3f) * 1.2f, 4f, 1.2f, Color(0xFFE8C89A))

        }

    }



    // 广场彩旗杆与主街彩旗（挂在半空，画在天空层之后，不干扰行人）

    // 车站小火车三节车厢（每节按自己的 y 参与排序）

    for (car in 0..2) {

        val a = -t * 0.55f - car * 0.28f

        val x = 1025f + cos(a) * 72f; val y = 146f + sin(a) * 12f

        add(y + 4f) {

            with(env) {

                O(x, y + 2f, 7f, 2f, Color(0x3D182A1C))

                R(x - 7f, y - 5f, 14f, 7f, if (car == 0) Color(0xFF2F8F83) else Color(0xFFE0A33B))

                R(x - 4f, y - 4f, 8f, 2.5f, Color(0xFFDDF4FA))

            }

        }

    }

    // 湖上划桨小船

    run {

        val boatX = 1055f + sin(t * 0.35f) * 24f; val boatY = 368f + cos(t * 0.7f) * 8f

        add(boatY + 5f) {

            with(env) {

                O(boatX, boatY, 13f, 5f, Color(0xFF8A5A34)); O(boatX, boatY - 1f, 10f, 3f, Color(0xFFC58B52))

                R(boatX - 1f, boatY - 12f, 1.4f, 12f, Color(0xFF5B3A22))

                pathTri(boatX, boatY - 12f, boatX + 9f, boatY - 3f, boatX, boatY - 3f, Color(0xFFFFF4D8))

            }

        }

    }



    // 已摆出的器物小摊（沿广场下沿摆，排序避免压人）

    Workshop.items.filter { it.id in owned }.take(8).forEachIndexed { i, item ->

        val sx2 = 206f + (i % 4) * 27f

        val sy2 = 214f + (i / 4) * 9f

        add(sy2 + 2f) {

            with(env) {

                R(sx2, sy2 - 5f, 13f, 2.2f, Color(0xFF9C6B3C))

                R(sx2 + 1.5f, sy2 - 3f, 2f, 3f, Color(0xFF6B4A2E)); R(sx2 + 9.5f, sy2 - 3f, 2f, 3f, Color(0xFF6B4A2E))

                R(sx2 + 3.5f, sy2 - 10.4f, 6f, 5.4f, parseHex(item.colorHex, Teal))

            }

        }

    }



    // 八位日程居民（含圣诞帽与节日短祝福气泡）

    agents.people.filter { it.locId != "dorm" }.forEach { p ->

        add(p.y) {

            with(env) {

                val d = p.def

                chibi(p.x, p.y, p.facing, p.walking, t, p.index.toFloat(), Color(d.shirt), Color(d.pants), Color(d.skin), Color(d.hair),

                    strawHat = d.hat, santaHat = npcSantaHat && !p.isAsleep)
                val wv = camState?.weatherVisual ?: com.zhaoxi.app.town.TownWeatherVisual()
                val wBob = if (p.walking || wv.hailing) abs(sin(t * 10f + p.index)) * 1.5f else sin(t * 2.2f + p.index) * 0.32f
                com.zhaoxi.app.ui.screens.TownWeatherView.drawNpcGear(env, p.x, p.y - wBob, p.facing, p.index, p.index.toFloat(), wv, t)
                // 双手持物仲裁：严格最多两件（雨伞已计入并由天气层绘制；其余道具按左右手外侧绘制，绝不多拿）
                val eggSpec = com.zhaoxi.app.town.FestivalEggCatalog.specFor(theme)
                val festiveProp = if (theme != com.zhaoxi.app.data.TownTheme.NONE && eggSpec != null && eggSpec.handProps.isNotEmpty())
                    eggSpec.handProps[floorModIdx(p.index, eggSpec.handProps.size)] else null
                val wantLamp = (wv.foggy || dark || theme in LAMP_CARRY_THEMES) && !wv.hailing
                val hands = com.zhaoxi.app.town.HandSlots.assignTwoHands(
                    wantsUmbrella = wv.umbrellaFor(p.index), wantsLantern = wantLamp,
                    festivalProp = festiveProp, hailing = wv.hailing
                )
                val accentCol = eggSpec?.colors?.let { Color(it.firstOrNull() ?: 0xFFE91E63) } ?: Color(0xFFE91E63)
                for ((prop, sideSign) in com.zhaoxi.app.ui.screens.TownFestivalEggView.renderHandSide(hands)) {
                    val hx = p.x + sideSign * 9.5f
                    val hy = p.y - wBob - 11.5f
                    val lp = com.zhaoxi.app.ui.screens.TownFestivalEggView.drawHandPropItem(env, prop, hx, hy, sideSign, p.index.toFloat(), accentCol, t)
                    if (lp != null) handLightWorlds.add(lp)
                }
                val gearLift = if (wv.umbrellaFor(p.index) || wv.snowing || wv.hailing) 19f else 0f

                val asleep = p.isAsleep

                val nearMe = (p.x - px) * (p.x - px) + (p.y - py) * (p.y - py) < 75f * 75f

                val lv = com.zhaoxi.app.town.affinityLevel(p.affinity)

                val nameLabel = AppLang.t(d.zh, d.en) + if (lv >= 2) " " + "♥".repeat(lv - 1) else ""

                if (!asleep || nearMe) pill(nameLabel, p.x, p.y - 31f - gearLift, 6.4f, Color(0xF20B1F20), Color(0xFFFFF4C9), bold = true)

                else T("z z", p.x, p.y - 28f, 6.2f, Color(0xFFFFF6D6), bold = true)

                val bub = agents.activeBubble(p, wallMs)

                if (bub != null) pill(AppLang.t(bub.zh, bub.en).take(14), p.x, p.y - 42f - gearLift, 6.6f, Color(0xFAF7F4EC), Color(0xFF14231D), bold = true)

                if (nearId == "agent:" + d.id) {

                    drawOval(Color(0xFFFFF27A), Offset(sx(p.x - 11f), sy(p.y - 3f)), Size(22f * s, 8f * s), style = Stroke(1.8f * s))

                }

            }

        }

    }



    // 五位小镇特色居民（热点与绘制同位置函数，绝不各走各的）

    TownMapSpec.localNpcs.forEachIndexed { i, n ->

        val np = localNpcWorldPos(n, wallMs)

        val nt = wallMs / 1000f * 0.36f

        val ndir = if (cos(nt) >= 0f) 1 else -1

        add(np.y) {

            with(env) {

                val shirt = parseHex(n.color, Teal)

                chibi(np.x, np.y, ndir, abs(sin(nt)) > 0.2f, t, i * 3f, shirt, Color(0xFF33465E), Color(0xFFF2C9A0), Color(0xFF3B2A22), santaHat = npcSantaHat)
                val wvLocal = camState?.weatherVisual ?: com.zhaoxi.app.town.TownWeatherVisual()
                if ((wvLocal.foggy || dark || theme in LAMP_CARRY_THEMES) && !wvLocal.hailing) {
                    val bobL = if (abs(sin(nt)) > 0.2f) abs(sin(t * 10f + i * 3f)) * 1.5f else sin(t * 2.2f + i * 3f) * 0.32f
                    val lampPos = com.zhaoxi.app.ui.screens.TownFestivalEggView.drawHandPropItem(
                        env, com.zhaoxi.app.town.HeldProp.LANTERN, np.x + 9.5f, np.y - bobL - 11.5f, 1, i.toFloat(), Color(0xFFFFD54F), t
                    )
                    if (lampPos != null) handLightWorlds.add(lampPos)
                }

                pill(n.name + " · " + AppLang.t(when (n.role) { "farm" -> "田"; "bakery" -> "烘焙"; "flower" -> "花"; "station" -> "站长"; else -> "守社" }, n.role.take(3)),

                    np.x, np.y - 33f, 6.2f, Color(0xF214231D), Color(0xFFFFF3C4), bold = true)

                if (sin(t * 0.45f + i * 2.1f) > 0.93f) {

                    val tag = if (theme != com.zhaoxi.app.data.TownTheme.NONE) com.zhaoxi.app.data.TownParty.festivalGreetingTag(theme)?.first ?: n.greet.take(10) else n.greet.take(10)

                    pill(tag, np.x, np.y - 44f, 6f, Color(0xFAF7F4EC), Color(0xFF1B2A24), bold = true)

                }

                if (nearId == "local:" + n.id) drawOval(Color(0x88FFF27A), Offset(sx(np.x - 12f), sy(np.y - 3f)), Size(24f * s, 8f * s))

            }

        }

    }



    // 生日蛋糕桌（双层变三层更精致）+ 寿星专属 NPC（椭圆绕桌走，绝不穿桌）

    if (birthdays.isNotEmpty()) {

        add(211f) {

            with(env) {

                val bx = 180f; val by = 204f

                O(bx, by + 6f, 27f, 5f, Color(0x4D182A1C))

                R(bx - 24f, by - 2f, 48f, 7f, Color(0xFFFFF1D6)); R(bx - 24f, by + 3f, 48f, 2f, Color(0xFFFFB8CA))

                R(bx - 20f, by + 5f, 3f, 3f, Color(0xFF7A5230)); R(bx + 17f, by + 5f, 3f, 3f, Color(0xFF7A5230))

                R(bx - 16f, by - 11f, 32f, 9f, Color(0xFFFFB8CA)); R(bx - 12f, by - 18f, 24f, 8f, Color(0xFFFFF1D6)); R(bx - 8f, by - 24f, 16f, 6f, Color(0xFFFFB8CA))

                for (c in 0..5) C(bx - 14f + c * 5.6f, by - 6f, 1.4f, Color(0xFFFFFFFF))

                for (c in 0..2) {

                    R(bx - 6f + c * 5f, by - 32f, 1.6f, 8f, listOf(Color(0xFF67E8F9), Color(0xFFFFD86B), Color(0xFFF2B8E8))[c])

                    C(bx - 5.2f + c * 5f, by - 33.5f + sin(t * 8f + c) * 0.5f, 1.8f, Color(0xFFFFB300))

                    C(bx - 5.2f + c * 5f, by - 33f, 0.8f, Color(0xFFFFF6B0))

                }

                pill("🎂 " + birthdays.joinToString("、") { it.name.take(6) } + " 生日快乐", bx, by - 36f, 6.8f, Color(0xF2B62A42), Color(0xFFFFF7C8), bold = true)

            }

        }

        birthdays.take(4).forEachIndexed { i, b ->

            val ppos = birthdayNpcWorldPos(i, wallMs)

            val pdir = if (cos(wallMs / 1000f * 0.62f + i * 2.1f) >= 0f) 1 else -1

            add(ppos.y) {

                with(env) {

                    chibi(ppos.x, ppos.y, pdir, true, t, i * 2f, listOf(Color(0xFFFF7A8A), Color(0xFF6C63FF), Color(0xFFFF9A3D), Color(0xFF2F8F83))[i % 4],

                        Color(0xFF2C3E55), Color(0xFFF5CDA6), Color(0xFF3A2A22), partyHat = listOf(Color(0xFFFF4D6D), Color(0xFF4CC9F0), Color(0xFF9B5DE5), Color(0xFFFFB703))[i % 4])

                    pill("🎂 ${b.name.take(10)}", ppos.x, ppos.y - 45f, 6.5f, Color(0xF2B62A42), Color(0xFFFFF7C8), bold = true)

                    if (nearId == "bdayNpc:$i") {

                        pill("送祝福撒花", ppos.x, ppos.y - 56f, 6f, Color(0xFAF7F4EC), Color(0xFF7A2E1D), bold = true)

                        drawOval(Color(0xAAFFF27A), Offset(sx(ppos.x - 13f), sy(ppos.y - 3f)), Size(26f * s, 9f * s), style = Stroke(2f * s))

                    }

                }

            }

        }

    }



    // 在线同房玩家

    peers.take(24).forEachIndexed { i, pr ->

        val ppx = pr.x; val ppy = pr.y

        add(ppy) {

            with(env) {

                chibi(ppx, ppy, if (pr.dir >= 0) 1 else -1, pr.moving && !pr.focusing, t, i * 1.7f,

                    if (pr.focusing) Color(0xFF4F6FBF) else parseHex(pr.color, Teal), Color(0xFF2C3E55), Color(0xFFF5CDA6), Color(0xFF2A1F1A), santaHat = npcSantaHat)

                val tagSrc = when (pr.source) { "web" -> "·网页"; "cloud" -> "·云"; else -> "" }

                pill(pr.name.take(10) + tagSrc + (if (pr.focusing) " · 专注" else ""), ppx, ppy - 33f, 6.2f, Color(0xF21B2A4A), Color(0xFFE9F4FF), bold = true)

                if (pr.action.isNotBlank()) pill(pr.action.take(12), ppx, ppy - 44f, 6.8f, Color(0xFAF7F4EC), Color(0xFF14231D), bold = true)

                if (nearId == "peer:$i") drawOval(Color(0x88FFF27A), Offset(sx(ppx - 12f), sy(ppy - 3f)), Size(24f * s, 8f * s))

            }

        }

    }



    // 主角参与同一个 Y 排序：走到房后会被屋顶挡住，走到房前自然站在屋前（不再永远浮在屋顶上）

    add(py) {

        with(env) {

            val shirtC = if (enforced) Color(0xFFFF6B4A) else Color(0xFF2F8F83)

            val workingNow = actionEffects.any { ef ->

                val ag = wallMs - ef.startMs

                ag in 0L..680L && (ef.kind == "pick" || ef.kind == "mine") && (ef.tx - px) * (ef.tx - px) + (ef.ty - py) * (ef.ty - py) < 85f * 85f

            }

            chibi(px, py, facing, moving, t, 0f, shirtC, Color(0xFF2C3E55), Color(0xFFF5CDA6), Color(0xFF2A1F1A),

                santaHat = playerSantaHat, cheering = cheerActive, carryingPom = true, working = workingNow)
            val wvP = camState?.weatherVisual ?: com.zhaoxi.app.town.TownWeatherVisual()
            if (!cheerActive && (wvP.foggy || dark || theme in LAMP_CARRY_THEMES) && !wvP.hailing) {
                val pBob = if (moving) abs(sin(t * 10f)) * 1.5f else sin(t * 2.2f) * 0.32f
                val lpP = com.zhaoxi.app.ui.screens.TownFestivalEggView.drawHandPropItem(
                    env, com.zhaoxi.app.town.HeldProp.LANTERN, px - facing * 9.5f, py - pBob - 11.5f, -facing, 0f, Color(0xFFFFD54F), t
                )
                if (lpP != null) handLightWorlds.add(lpP)
            }

        }

    }



    // 新增 22 节日主题的专属地面与水面陈设（全部在非道路净地/水面绘制，不穿模）

    // 平铺地贴归入地面层（y 最小先画，人物与立体家具永远在地贴之上，不再被人踩图案盖头）；立体设施拆底座深度入队

    add(6f) { drawExtraFestivalGroundProps(env, theme, t) }
    com.zhaoxi.app.ui.screens.TownHolidayCompanions.drawCompanionEntities(env, theme, t) { sy, blk -> add(sy, blk) }
    // 跨年/春节/元宵限定：星愿小庙前祖师祈福灯龛（参与底座深度排序，不挡路不压人）
    add(134f) { com.zhaoxi.app.ui.screens.TownFestivalEggView.drawAncestorShrine(env, theme, t) }

    add(352f) { drawExtraFestivalWaterProps(env, theme, t) }

    // 圣杯供台与站在旁边的解签人「清婆婆」（点击她与圣杯都在 shrine 热区内，打开三掷成签）
    add(125f) {
        with(env) {
            val tx = 1187f; val ty = 123.5f
            O(tx, ty + 1f, 6.5f, 1.6f, Color(0x44000000))
            R(tx - 6f, ty - 4.5f, 12f, 4.5f, Color(0xFF8D1F28))
            R(tx - 6.5f, ty - 5.5f, 13f, 1.6f, Color(0xFFD68A56))
            // 两片小木筊杯摆在红绒供台上
            O(tx - 2.6f, ty - 6.2f, 1.8f, 1.1f, Color(0xFFE5A96B))
            O(tx + 2.8f, ty - 6f, 1.8f, 1.1f, Color(0xFFB5653A))
            // 清婆婆站在圣杯右边，面向玩家/圣杯
            chibi(1196.5f, 124.2f, -1, false, t, 7.3f, Color(0xFF8D5B3D), Color(0xFF5D4037), Color(0xFFF5CDA6), Color(0xFFE0E0E0))
            T("解签婆婆", 1196.5f, 130.5f, 3.4f, Color(0xFFFFE082), bold = true)
        }
    }

    TownFestivalModels.drawGroundPropsSorted(env, theme, t) { sortY, block -> add(sortY, block) }



    // 小镇广场晶石台 + 杂念邮筒（底座 y=154；实时显示已收集晶石与专注成长中的晶石）

    run {

        add(154f) {

            with(env) {

                val baseX = 344f; val baseY = 152f

                O(baseX, baseY + 2f, 24f, 4f, Color(0x33000000))

                // 白玉三层晶台

                R(baseX - 22f, baseY - 6f, 44f, 6f, Color(0xFFE3DED2))

                R(baseX - 24f, baseY - 8f, 48f, 3f, Color(0xFFFDFBF6))

                R(baseX - 21f, baseY - 5f, 42f, 1.2f, Color(0xFFD4B46A))

                // 已收藏的前 5 颗晶石按各自参数摆在台面

                val shs = camState?.focusShards.orEmpty().take(5)

                for (i in 0 until 5) {

                    val cx = baseX - 15f + i * 7.5f

                    if (i < shs.size) {

                        val sh = shs[i]

                        val ch = 5f + (sh.score / 100f) * 6f

                        val cc = Color.hsv(sh.hue, 0.55f, 0.92f)

                        val cTop = Color.hsv(sh.hue, 0.38f, 1f)

                        R(cx - 2.2f, baseY - 8f - ch * 0.7f, 4.4f, ch * 0.7f, cc)

                        pathTri(cx - 2.6f, baseY - 8f - ch * 0.7f, cx, baseY - 8f - ch, cx + 0.4f, baseY - 8f - ch * 0.7f, cTop)

                        pathTri(cx + 2.6f, baseY - 8f - ch * 0.7f, cx - 0.2f, baseY - 8f - ch, cx + 0.4f, baseY - 8f - ch * 0.7f, cTop)

                    } else {

                        // 空位小石槽

                        R(cx - 2f, baseY - 8.4f, 4f, 0.8f, Color(0xFFB0ACA4))

                    }

                }

                // 专注进行中：台中央悬浮一颗正在长大的发光晶石（进度驱动高度）

                if (running) {

                    val gp = progress.coerceIn(0f, 1f)

                    val gh = 6f + gp * 16f

                    val gyTop = baseY - 12f - gh

                    val pulse = 0.6f + 0.4f * sin(t * 2f)

                    C(baseX, gyTop + gh * 0.5f, 10f + gp * 5f, Color(0xFFDDF26B).copy(alpha = 0.14f * pulse))

                    pathTri(baseX - 5f, baseY - 12f - gh * 0.35f, baseX, gyTop, baseX + 0.3f, baseY - 12f - gh * 0.35f, Color(0xFFE8FFAE))

                    pathTri(baseX + 5f, baseY - 12f - gh * 0.35f, baseX - 0.2f, gyTop, baseX + 0.3f, baseY - 12f - gh * 0.35f, Color(0xFF8FD8C8))

                    R(baseX - 5f, baseY - 12f - gh * 0.35f, 10f, gh * 0.35f, Color(0xFF5BB8A6))

                }

                // 专注晶石台小标签

                T("专注晶石台", baseX, baseY + 8.5f, 5.4f, Color(0xFFFFF4C9), bold = true)




            }

        }

    }



    // 4 块新开发区域：栅栏分段加入深度排序，门口牌坊与结界路障按门口深度排序

    com.zhaoxi.app.town.TownRegions.fenceRects().forEach { fr ->

        if (fr.w >= fr.h) {

            var cx = fr.x

            while (cx < fr.x + fr.w - 0.5f) {

                val cw = minOf(22f, fr.x + fr.w - cx)

                val seg = MapObstacleSpec(cx, fr.y, cw, fr.h)

                add(fr.y + fr.h + 2f) { drawFenceSegment(env, seg) }

                cx += cw

            }

        } else {

            var cy = fr.y

            while (cy < fr.y + fr.h - 0.5f) {

                val ch = minOf(22f, fr.y + fr.h - cy)

                val seg = MapObstacleSpec(fr.x, cy, fr.w, ch)

                add(cy + ch + 1f) { drawFenceSegment(env, seg) }

                cy += ch

            }

        }

    }

    com.zhaoxi.app.town.TownRegions.ALL.forEach { r ->

        add(r.gateY + (if (r.id == "star_bamboo") 18f else 2f)) { drawRegionGate(env, r.id, tier, t) }

    }

    TownExtraContent.hotspots.filter { it.id.startsWith("landmark_") }.forEach { h ->

        add(h.y + 1f) { drawNewLandmark(env, h.id, t, px, py, true) }

    }

    TownExtraContent.hotspots.filter { it.id.startsWith("g_") }.forEach { h ->

        add(h.y) { drawNewGatherModel(env, h.id, t) }

    }



    TownLifeSceneModels.drawSortedModels(

        env, camState?.lifeScenes.orEmpty(), t, wallMs,

        camState?.lifeSessionKind.orEmpty(), camState?.lifeSessionStartWallMs ?: 0L,

        moving, camState?.lifeLuggageX ?: 0f, camState?.lifeLuggageY ?: 0f,

        { sortY, block -> add(sortY, block) }

    )



    com.zhaoxi.app.ui.screens.TownDayAmbienceView.drawSorted(env, camState?.dayProps.orEmpty(), t) { sortY, block -> add(sortY, block) }

    // 执行排序绘制

    // 节日天空与烟花放入排序队列最底层 sortY=1f（在房屋窗框、灯杆与人物之前绘制），修复烟花与框穿模
    add(1f) {
        drawExtraFestivalSky(env, theme, t)
        // 全年节庆浓墨主题烟花与民俗天景（sortY=1f 天空早层，建筑与人物自然遮挡下半部，绝不穿框）
        com.zhaoxi.app.ui.screens.TownFestivalEggView.drawFireworksLayer(env, theme, t, wallMs, camState?.eggBurstStartWallMs ?: 0L)
        com.zhaoxi.app.ui.screens.TownFestivalEggView.drawSkyMotif(env, theme, t, wallMs)
        com.zhaoxi.app.ui.screens.TownFestivalModels.drawSky(env, theme, t)
        with(env) {
        // 节日特效与顶部节庆横幅

        // 顶部中央大红节日横幅已移除，节日名称显示在左上角信息栏

        when (theme) {

            com.zhaoxi.app.data.TownTheme.LUNAR_NEW_YEAR, com.zhaoxi.app.data.TownTheme.NEW_YEAR -> {
                // 烟花已统一由 TownFestivalEggView 锦冠/牡丹形态绘制（sortY=1f 防穿模）
            }

            com.zhaoxi.app.data.TownTheme.CHRISTMAS -> {

                for (k in 0..28) {

                    val sx2 = (k * 53f + t * 7f) % TOWN_W; val sy2 = (k * 31f + t * 12f) % TOWN_H

                    C(sx2, sy2, 1.4f, Color.White.copy(alpha = 0.85f))

                }

                // 圣诞顶灯串

                for (k in 0..18) {

                    val a = 0.84f + 0.12f * sin(t * 1.0f + k * 0.35f)

                    C(120f + k * 14f, 144f + sin(k * 0.5f) * 2f, 1.6f, listOf(Color(0xFFFF5D73), Color(0xFFFFD86B), Color(0xFF6EDB8B), Color(0xFF4CC9F0))[k % 4].copy(alpha = a))

                }

            }

            com.zhaoxi.app.data.TownTheme.NATIONAL_DAY -> {

                for (k in 0..10) {

                    C(80f + k * 110f, 20f + sin(t + k) * 4f, 1.8f, Color(0xFFFFD86B).copy(alpha = 0.5f + 0.5f * sin(t * 3f + k)))

                }

            }

            com.zhaoxi.app.data.TownTheme.HALLOWEEN -> {

                for (k in 0..6) {

                    val bx = 100f + ((t * 22f + k * 150f) % 900f); val by = 70f + sin(t * 3f + k) * 14f

                    pathTri(bx - 4f, by - 2f, bx, by, bx - 2f, by + 2f, Color(0xFF2B2118))

                    pathTri(bx + 4f, by - 2f, bx, by, bx + 2f, by + 2f, Color(0xFF2B2118))

                }

                val gx = 292f + sin(t * 0.9f) * 8f; val gy = 162f + sin(t * 2.2f) * 4f

                O(gx, gy, 5f, 6f, Color(0xF2F7F2E7)); C(gx - 1.6f, gy - 1f, 1f, Color(0xFF2B2118)); C(gx + 1.6f, gy - 1f, 1f, Color(0xFF2B2118))

            }

            com.zhaoxi.app.data.TownTheme.VALENTINE -> {

                for (k in 0..18) {

                    val hx = (k * 67f + sin(t + k) * 12f) % TOWN_W; val hy = TOWN_H - ((t * 16f + k * 41f) % TOWN_H)

                    heart(hx, hy, 2.8f, Color(0xFFFF8FB3).copy(alpha = 0.8f))

                }

                listOf(334f to 156f, 342f to 150f, 326f to 150f).forEachIndexed { i, (hx, hy) ->

                    heart(hx, hy + sin(t * 2f + i) * 2f, 5f, listOf(Color(0xFFFF6B8B), Color(0xFFFFB3C7), Color(0xFFE83A5F))[i])

                }

            }

            else -> {}

        }



        drawExtraFestivalSky(env, theme, t)

        TownFestivalModels.drawSky(env, theme, t)
        }
    }

    sorted.sortedBy { it.first }.forEach { it.second() }



    // ================================================= 第三层：昼夜光照与灯光暖晕

    val light = lightAt(minute)

    val tint = light.first; val la = light.second

    if (la > 0.005f) {

        val l = env.sx(0f).coerceAtLeast(0f); val tp = env.sy(0f).coerceAtLeast(0f)

        val r = env.sx(TOWN_W).coerceAtMost(size.width); val b = env.sy(TOWN_H).coerceAtMost(size.height)

        if (r > l && b > tp) drawRect(tint.copy(alpha = la), Offset(l, tp), Size(r - l, b - tp))

    }

    if (dark) {

        for ((lx, ly) in TownMapSpec.lamps) {

            with(env) {

                C(lx, ly, 18f, Color(0xFFFFD98A).copy(alpha = 0.20f))

                C(lx, ly, 7f, Color(0xFFFFF0C0).copy(alpha = 0.5f))

            }

        }

    }



    // ================================================= 第四层：天空与特效（气球 / 烟花 / 雪 / 花瓣 / 蝙蝠 / 彩带）

    TownLifeSceneModels.drawSkyEffects(

        env, camState?.lifeScenes.orEmpty(), t, wallMs,

        camState?.lifeSessionKind.orEmpty(), camState?.lifeSessionStartWallMs ?: 0L

    )

    with(env) {

        // 日常广场气球束（节日主题日已挂满节庆装饰，日常气球自动收起避免主城拥挤）

        val dailyBalloons = if (theme == com.zhaoxi.app.data.TownTheme.NONE) listOf(348f to 166f, 356f to 160f, 340f to 158f) else emptyList()
        dailyBalloons.forEachIndexed { i, p ->

            val hover = sin(t * 0.75f + i * 0.35f) * 1.15f

            line(p.first, p.second + 5f + hover, p.first + 1f, p.second + 16f, Color(0xFF5B4A3A), 1f)

            C(p.first, p.second + hover, 4.4f, listOf(Color(0xFFFF8A6E), Color(0xFFFFE27A), Color(0xFF67E8F9))[i])

            C(p.first - 1.4f, p.second - 1.4f + hover, 1.2f, Color.White.copy(alpha = 0.7f))

        }

        // 生日气球拱门（高悬在寿星与蛋糕上方）

        if (birthdays.isNotEmpty()) {

            val bx = 180f; val by = 200f

            for (k in 0..12) {

                val a = 3.14159f + (k / 12f) * 3.14159f

                val ax = bx + cos(a) * 54f; val ay = by - 18f + sin(a) * 54f + sin(t * 0.85f - k * 0.32f) * 0.8f

                O(ax, ay, 5.2f, 5.8f, listOf(Color(0xFFFF6B6B), Color(0xFFFFD86B), Color(0xFF67E8F9), Color(0xFFF2B8E8), Color(0xFF9FE2BF))[k % 5])

                C(ax - 1.4f, ay - 1.8f, 1.2f, Color.White.copy(alpha = 0.7f))

            }

        }



        // 主街彩旗：一条连续平滑悬垂彩绳 + 挂在绳上的三角旗（统一微风相位，旗面贴合绳线，不脱节不乱跳）

        run {

            fun ropeY(u: Float): Float = 138f + 44f * u * (1f - u) + sin(t * 0.65f - u * 1.1f) * 0.5f

            val xStart = 132f; val span = 228f

            var prevX = xStart; var prevY = ropeY(0f)

            for (seg in 1..24) {

                val u = seg / 24f

                val cx2 = xStart + span * u; val cy2 = ropeY(u)

                line(prevX, prevY, cx2, cy2, Color(0xFF5B3A22), 0.95f)

                prevX = cx2; prevY = cy2

            }

            val pennantCols = listOf(Color(0xFFFF8A6E), Color(0xFFFFE27A), Color(0xFF4CC9F0), Color(0xFFF2B8E8))

            for (k in 0 until 15) {

                val u = (k + 0.5f) / 15f

                val fx = xStart + span * u; val fy = ropeY(u)

                val tilt = sin(t * 0.8f - u * 1.3f) * 0.4f

                pathTri(fx - 2.5f, fy, fx + 2.5f, fy, fx + tilt, fy + 5.2f, pennantCols[k % 4])

            }

        }



// 天景烟花已移至排序队列早层绘制



        // 蝴蝶

        for (k in 0..3) {

            val bx = 120f + k * 78f + sin(t * 1.4f + k) * 16f

            val by = 142f + cos(t * 1.9f + k * 2f) * 9f

            O(bx, by, 2.4f, 1.8f, if (k % 2 == 0) Color(0xFFFFF2B8) else Color(0xFFF2B8E8))

        }



        // 彩花球喷彩带粒子（从主角双手上方呈扇形喷出，重力下落、旋转彩带与纸屑）

        for (burstStart in cheerBursts) {

            val ageSec = (wallMs - burstStart) / 1000f

            if (ageSec in 0f..2.9f) {

                val life = (1f - ageSec / 2.9f).coerceIn(0f, 1f)

                val ox0 = px; val oy0 = py - 26f

                for (k in 0..47) {

                    val seedA = ((k * 73 % 101) / 101f - 0.5f) * 2.5f // 扇形角度

                    val speed = 52f + (k * 37 % 53f) * 1.4f

                    val vx = sin(seedA) * speed

                    val vy = -cos(seedA) * speed * 1.15f

                    val pxk = ox0 + vx * ageSec

                    val pyk = oy0 + vy * ageSec + 58f * ageSec * ageSec

                    val col = Color(com.zhaoxi.app.data.TownParty.CONFETTI_COLORS[k % com.zhaoxi.app.data.TownParty.CONFETTI_COLORS.size]).copy(alpha = life)

                    if (k % 3 == 0) {

                        // 弯曲彩带（两段连线模拟飘带）

                        val sway = sin(ageSec * 9f + k) * 4f

                        line(pxk, pyk, pxk + 3f + sway * 0.3f, pyk + 5f, col, 2f)

                        line(pxk + 3f + sway * 0.3f, pyk + 5f, pxk + sway, pyk + 10f, col, 2f)

                    } else {

                        val sz = 3.4f - (ageSec * 0.5f)

                        R(pxk - sz / 2f, pyk - sz / 2f, sz, sz * (0.6f + 0.6f * abs(sin(ageSec * 8f + k))), col)

                    }

                }

            }

        }



        drawActionEffects(env, actionEffects, px, py, wallMs)



        // 主角专注进度条与互动气泡放在最上层，任何遮挡下都看得清计时与庆祝语

        val byP = py - abs(sin(t * 11f)) * (if (moving) 1.4f else 0f)

        if (running) {

            val bw = 32f * s; val bx = sx(px) - bw / 2f; val by2 = sy(byP - 44f)

            drawRoundRect(Color(0xE614231D), Offset(bx - 2f, by2 - 2f), Size(bw + 4f, 7f * s), CornerRadius(3f * s))

            drawRoundRect(if (enforced) Coral else Lime, Offset(bx, by2), Size(bw * progress.coerceIn(0f, 1f), 3.2f * s), CornerRadius(2f * s))

        }

        if (playerAction.isNotBlank()) {

            pill(playerAction, px, byP - (if (running) 50f else 46f), 7.2f, Color(0xF5F7F4EC), Color(0xFF14231D), bold = true)

        }



        // 柔和暗角

        drawRect(

            Brush.verticalGradient(listOf(Color(0x14002018), Color.Transparent, Color(0x10FFD86B))),

            topLeft = Offset(sx(0f), sy(0f)), size = Size(TOWN_W * s, TOWN_H * s)

        )

    }


    // 真实天气具象化屏幕层：雨雪冰雹风雾（画在画布上方、Compose HUD 按钮之下，不遮按钮）
    com.zhaoxi.app.ui.screens.TownWeatherView.drawScreenWeather(this@drawOutdoorTownScene, camState?.weatherVisual ?: com.zhaoxi.app.town.TownWeatherVisual(), t, com.zhaoxi.app.ui.screens.TownWeatherView.festivalWeatherScale(theme))

    // 雾层之后绘制路灯暖芯与手提灯弥散光晕：路灯周围一圈清透、手提灯下人物与地面清楚可见，暖光向外柔和弥散
    val wvNow = camState?.weatherVisual ?: com.zhaoxi.app.town.TownWeatherVisual()
    if (wvNow.foggy || dark) {
        val lampScreen = TownMapSpec.lamps.map { (lx, ly) -> env.sx(lx) to env.sy(ly) }
        val handScreen = handLightWorlds.map { (hx, hy) -> env.sx(hx) to env.sy(hy) }
        com.zhaoxi.app.ui.screens.TownFestivalEggView.drawLampAndLanternHalos(
            this@drawOutdoorTownScene, lampScreen, handScreen, env.s, wvNow.foggy, dark
        )
    }

    // 倒数 10 秒与烟花庆典祝福大字（屏幕天空高处托底显示，清晰不压按钮）
    val eggStart = camState?.eggBurstStartWallMs ?: 0L
    if (eggStart > 0L && theme != com.zhaoxi.app.data.TownTheme.NONE) {
        val el = wallMs - eggStart
        val specE = com.zhaoxi.app.town.FestivalEggCatalog.specFor(theme)
        if (el in 0L..9_999L) {
            val n = (10 - el / 1000L).toInt().coerceIn(1, 10)
            com.zhaoxi.app.ui.screens.TownFestivalEggView.drawScreenCountdown(this@drawOutdoorTownScene, "$n", "${specE?.nameZh ?: "节日"} · 倒数迎福")
        } else if (el in 10_000L..20_000L) {
            val bless = when (theme) {
                com.zhaoxi.app.data.TownTheme.NEW_YEAR, com.zhaoxi.app.data.TownTheme.LUNAR_NEW_YEAR -> "新年快乐 · 万事胜意"
                com.zhaoxi.app.data.TownTheme.MID_AUTUMN -> "花好月圆 · 阖家团圆"
                com.zhaoxi.app.data.TownTheme.QIXI -> "佳期如梦 · 岁岁常欢"
                else -> "${specE?.nameZh ?: "佳节"}快乐 · 所求皆如愿"
            }
            com.zhaoxi.app.ui.screens.TownFestivalEggView.drawScreenCountdown(this@drawOutdoorTownScene, "🎆 烟花绽放", bless)
        }
    }
}




private fun DrawScope.drawExtraFestivalGroundProps(env: TownDrawEnv, theme: com.zhaoxi.app.data.TownTheme, t: Float) {

    with(env) {

        when (theme) {

            // 清明：竹屉青团（Stand B）

            com.zhaoxi.app.data.TownTheme.QINGMING -> {

                val x = 216f; val y = 166f

                O(x, y + 4f, 18f, 4f, Color(0x3D182A1C))

                R(x - 16f, y - 4f, 32f, 8f, Color(0xFFB98A55)); O(x, y - 4f, 16f, 4f, Color(0xFFD8B87A))

                listOf(-10f to -5f, 0f to -6f, 10f to -5f, -5f to -2f, 5f to -2f).forEach { (dx, dy) ->

                    C(x + dx, y + dy, 4f, Color(0xFF4FA86B)); C(x + dx - 1.2f, y + dy - 1.4f, 1.3f, Color(0xAAFFFFFF))

                }

                tag("清明 · 青团", x, y + 22f, 6.2f)

            }

            // 端午：粽子与艾草（Stand B）

            com.zhaoxi.app.data.TownTheme.DRAGON_BOAT -> {

                val x = 216f; val y = 166f

                R(x - 16f, y - 1f, 32f, 6f, Color(0xFFB9803F))

                listOf(-10f, 0f, 10f).forEach { dx ->

                    pathTri(x + dx - 6f, y - 1f, x + dx + 6f, y - 1f, x + dx, y - 12f, Color(0xFF3F9B54))

                    line(x + dx - 4f, y - 5f, x + dx + 4f, y - 5f, Color(0xFFFFF3C4), 1f)

                }

                // 艾草束插瓶

                R(x + 20f, y - 5f, 6f, 10f, Color(0xFF9C6B3C))

                pathTri(x + 23f, y - 5f, x + 16f, y - 22f, x + 26f, y - 10f, Color(0xFF4E8F4A))

                pathTri(x + 23f, y - 5f, x + 30f, y - 22f, x + 20f, y - 10f, Color(0xFF63AD5B))

                tag("端午 · 粽子艾草", x, y + 22f, 6.2f)

            }

            // 中秋：月饼蒸笼与玉兔（Stand A）

            com.zhaoxi.app.data.TownTheme.MID_AUTUMN -> {

                val x = 412f; val y = 196f

                O(x, y + 4f, 24f, 4f, Color(0x3D182A1C))

                R(x - 24f, y - 4f, 30f, 6f, Color(0xFFB98A55))

                listOf(-16f, -9f, -2f).forEach { dx -> C(x + dx, y - 5f, 3.4f, Color(0xFFE8A840)); C(x + dx, y - 5f, 1.5f, Color(0xFFC97E2B)) }

                // 玉兔坐旁边

                O(x + 14f, y - 4f, 6f, 5f, Color(0xFFF7F4EC)); C(x + 17f, y - 10f, 4.2f, Color(0xFFF7F4EC))

                O(x + 15.5f, y - 16f, 1.6f, 5f, Color(0xFFF7F4EC)); O(x + 19f, y - 16f, 1.6f, 5f, Color(0xFFF7F4EC))

                C(x + 18.5f, y - 10.5f, 0.9f, Color(0xFFE8566B)); C(x + 9f, y - 2f, 2f, Color.White)

                tag("中秋 · 月饼与玉兔", x, y + 24f, 6.4f)

            }

            // 重阳：菊花盆栽与茱萸（Stand A）

            com.zhaoxi.app.data.TownTheme.DOUBLE_NINTH -> {

                val x = 412f; val y = 196f

                listOf(-16f, 0f, 16f).forEachIndexed { i, dx ->

                    R(x + dx - 5f, y - 2f, 10f, 8f, Color(0xFFB5643C))

                    for (k in 0..5) {

                        val a = k * 1.05f

                        C(x + dx + cos(a) * 3.5f, y - 8f + sin(a) * 3f, 3f, if (i == 1) Color(0xFFB57BE8) else Color(0xFFFFC93C))

                    }

                    C(x + dx, y - 8f, 2f, Color(0xFFE87A24))

                }

                tag("重阳 · 赏菊登高", x, y + 24f, 6.4f)

            }

            // 腊八：腊八粥大锅与热气（Stand A）

            com.zhaoxi.app.data.TownTheme.LABA -> {

                val x = 412f; val y = 196f

                R(x - 16f, y - 3f, 32f, 8f, Color(0xFF8A3A2E)); C(x, y + 2f, 4f, Color(0xFFFF9A4A))

                O(x, y - 4f, 17f, 8f, Color(0xFF3A3F42)); O(x, y - 8f, 15f, 5f, Color(0xFF9C6B3C))

                listOf(-8f to -9f, -2f to -7f, 5f to -9f, 9f to -7f, 0f to -10f).forEach { (dx, dy) -> C(x + dx, y + dy, 1.4f, Color(0xFFD63A2F)) }

                for (k in 0..2) { val ph = ((t * 0.5f + k * 0.33f) % 1f); C(x - 6f + k * 6f, y - 14f - ph * 16f, 2.5f * (1f - ph), Color(0xCCFFFFFF).copy(alpha = 0.6f * (1f - ph))) }

                tag("腊八节 · 腊八粥", x, y + 24f, 6.4f)

            }

            // 冬至：饺子盘与汤圆碗（Stand A）

            com.zhaoxi.app.data.TownTheme.WINTER_SOLSTICE -> {

                val x = 412f; val y = 196f

                O(x, y + 3f, 24f, 4f, Color(0x3D182A1C))

                O(x - 10f, y - 3f, 12f, 5f, Color(0xFFE8F2F8))

                for (k in 0..3) { O(x - 16f + k * 4f, y - 5f, 3f, 2.2f, Color.White) }

                O(x + 12f, y - 2f, 9f, 6f, Color(0xFF2F6FA8)); O(x + 12f, y - 5f, 8f, 3f, Color(0xFFF7F4EC))

                C(x + 10f, y - 6f, 2.4f, Color.White); C(x + 14f, y - 5f, 2.4f, Color.White)

                tag("冬至 · 饺子汤圆", x, y + 24f, 6.4f)

            }

            // 劳动节：红旗与金麦穗奖章（Stand A）

            com.zhaoxi.app.data.TownTheme.LABOR_DAY -> {

                val x = 412f; val y = 196f

                listOf(-14f, 14f).forEach { dx ->

                    R(x + dx - 1f, y - 34f, 2f, 36f, Color(0xFFB98A3B))

                    R(x + dx, y - 34f, 12f, 9f, Color(0xFFD63A2F))

                }

                R(x - 8f, y - 12f, 16f, 14f, Color(0xFFFFC93C))

                pathTri(x - 8f, y - 12f, x + 8f, y - 12f, x, y - 4f, Color(0xFFD63A2F))

                tag("五一劳动节 · 光荣", x, y + 24f, 6.4f)

            }

            // 儿童节：旋转纸风车与棒棒糖（Stand A）

            com.zhaoxi.app.data.TownTheme.CHILDRENS_DAY -> {

                val x = 412f; val y = 196f

                listOf(-14f, 0f, 14f).forEachIndexed { i, dx ->

                    line(x + dx, y, x + dx, y - 24f, Color(0xFF8A5A34), 1.4f)

                    for (k in 0..3) {

                        val a = t * TownMotionPace.PINWHEEL_RAD_PER_SEC + k * 1.57f + i

                        pathTri(x + dx, y - 24f, x + dx + cos(a) * 10f, y - 24f + sin(a) * 10f,

                            x + dx + cos(a + 0.8f) * 6f, y - 24f + sin(a + 0.8f) * 6f,

                            listOf(Color(0xFFFF5D73), Color(0xFFFFC93C), Color(0xFF4CC9F0), Color(0xFF9B5DE5))[(k + i) % 4])

                    }

                    C(x + dx, y - 24f, 1.6f, Color.White)

                }

                tag("六一 · 糖果与风车", x, y + 24f, 6.4f)

            }

            // 愚人节：小丑尖帽与红鼻头（Stand A）

            com.zhaoxi.app.data.TownTheme.APRIL_FOOLS -> {

                val x = 412f; val y = 196f

                R(x - 12f, y - 8f, 24f, 8f, Color(0xFF7E3AF2))

                pathTri(x - 12f, y - 8f, x - 24f, y - 24f, x - 2f, y - 10f, Color(0xFF9B5DE5))

                pathTri(x + 12f, y - 8f, x + 24f, y - 24f, x + 2f, y - 10f, Color(0xFFFFC93C))

                C(x - 24f, y - 24f, 2.5f, Color(0xFFFFD86B)); C(x + 24f, y - 24f, 2.5f, Color(0xFFFFD86B))

                C(x, y - 2f, 4f, Color(0xFFFF3B4E))

                tag("愚人节 · 开心一笑", x, y + 24f, 6.4f)

            }

            // 母亲节：康乃馨爱心花墙（Stand A）

            com.zhaoxi.app.data.TownTheme.MOTHERS_DAY -> {

                val x = 412f; val y = 196f

                heart(x, y - 14f, 18f, Color(0xFFFF7FA8))

                heart(x, y - 14f, 10f, Color(0xFFFFB3C7))

                R(x - 10f, y - 4f, 20f, 8f, Color(0xFF6FBF8B))

                tag("母亲节 · 康乃馨", x, y + 24f, 6.4f)

            }

            // 父亲节：蓝金丝带、星章与领带（Stand A）

            com.zhaoxi.app.data.TownTheme.FATHERS_DAY -> {

                val x = 412f; val y = 196f

                R(x - 22f, y - 24f, 44f, 5f, Color(0xFF2B5EA7)); R(x - 22f, y - 21f, 44f, 1.5f, Color(0xFFFFC93C))

                R(x - 10f, y - 18f, 20f, 18f, Color(0xFFEFF4FB))

                pathTri(x - 4f, y - 18f, x + 4f, y - 18f, x + 6f, y - 3f, Color(0xFF2B5EA7))

                pathTri(x + 4f, y - 18f, x - 4f, y - 18f, x, y - 1f, Color(0xFF2B5EA7))

                C(x - 18f, y - 10f, 4.5f, Color(0xFFFFC93C)); C(x + 18f, y - 10f, 4.5f, Color(0xFFFFC93C))

                tag("父亲节 · 蓝金礼赞", x, y + 24f, 6.4f)

            }

            // 感恩节：火鸡与南瓜丰收篮（Stand A）

            com.zhaoxi.app.data.TownTheme.THANKSGIVING -> {

                val x = 412f; val y = 196f

                // 尾羽扇

                for (k in 0..5) {

                    val a = 3.14159f + k * 0.42f

                    O(x + cos(a) * 10f - 2f, y - 12f + sin(a) * 10f, 4f, 8f, if (k % 2 == 0) Color(0xFFC86A3A) else Color(0xFFE8A440))

                }

                O(x, y - 4f, 9f, 8f, Color(0xFF8D5524)); C(x + 2f, y - 13f, 5f, Color(0xFFA5673F))

                pathTri(x + 6f, y - 14f, x + 11f, y - 12f, x + 6f, y - 11f, Color(0xFFFFC93C))

                C(x + 3f, y - 14f, 0.8f, Color(0xFF14231D))

                // 小南瓜

                O(x - 22f, y - 1f, 7f, 5.5f, Color(0xFFF28C28)); R(x - 22.8f, y - 8f, 1.6f, 3f, Color(0xFF3F8F4A))

                O(x + 23f, y - 1f, 6.5f, 5f, Color(0xFFFF9F43))

                tag("感恩节 · 火鸡丰收", x, y + 24f, 6.4f)

            }

            else -> {}

        }

    }

}



private fun DrawScope.drawExtraFestivalWaterProps(env: TownDrawEnv, theme: com.zhaoxi.app.data.TownTheme, t: Float) {

    with(env) {

        when (theme) {

            // 元宵：西池荷花灯

            com.zhaoxi.app.data.TownTheme.LANTERN -> {

                listOf(floatArrayOf(56f, 188f), floatArrayOf(88f, 196f), floatArrayOf(72f, 203f)).forEachIndexed { i, (lx, ly) ->

                    val bob = sin(t * 1.6f + i) * 1f

                    O(lx, ly + bob, 6f, 3f, Color(0xFF7BCB84))

                    for (k in 0..5) {

                        val a = k * 1.05f

                        O(lx + cos(a) * 3f, ly + bob + sin(a) * 1.5f, 3f, 2f, Color(0xFFFFB3C7))

                    }

                    C(lx, ly - 1.5f + bob, 2.4f, Color(0xFFFFE27A))

                    C(lx, ly + bob, 9f, Color(0x33FFD86B))

                }

            }

            // 端午：镜湖赛龙舟

            com.zhaoxi.app.data.TownTheme.DRAGON_BOAT -> {

                val bx = 1045f + sin(t * 0.45f) * 16f

                val by = 348f + cos(t * 0.9f) * 2f

                O(bx, by + 7f, 48f, 4f, Color(0x330B3A52))

                // 船身与龙头龙尾

                pathTri(bx - 46f, by - 4f, bx + 46f, by - 4f, bx + 40f, by + 6f, Color(0xFFC83E32))

                R(bx - 44f, by - 5f, 88f, 3f, Color(0xFFFFC93C))

                pathTri(bx - 46f, by - 4f, bx - 54f, by + 4f, bx - 40f, by + 4f, Color(0xFFB53428))

                // 龙头（船头朝右）

                R(bx + 42f, by - 16f, 12f, 13f, Color(0xFFE8483F))

                pathTri(bx + 44f, by - 16f, bx + 40f, by - 26f, bx + 50f, by - 17f, Color(0xFFFFD86B))

                pathTri(bx + 50f, by - 16f, bx + 52f, by - 26f, bx + 56f, by - 14f, Color(0xFFFFD86B))

                C(bx + 51f, by - 12f, 2.2f, Color.White); C(bx + 51.6f, by - 12f, 1f, Color(0xFF14231D))

                // 五名桨手与划桨

                for (k in 0..4) {

                    val rx = bx - 28f + k * 15f

                    R(rx - 3f, by - 13f, 6f, 9f, if (k % 2 == 0) Color(0xFF2F8F83) else Color(0xFFFFC93C))

                    C(rx, by - 17f, 3.4f, Color(0xFFF5CDA6))

                    val ph = sin(t * TownMotionPace.DRAGON_BOAT_STROKE_RAD_PER_SEC + k * 0.5f)

                    line(rx + 2f, by - 11f, rx + 10f + ph * 4f, by + 4f + ph * 2f, Color(0xFFE8C89A), 1.8f)

                    C(rx + 11f + ph * 4f, by + 5f, 2f, Color(0x99FFFFFF))

                }

                tag("端午 · 镜湖赛龙舟", bx, by - 30f, 6.2f)

            }

            // 七夕：西池鹊桥拱影

            com.zhaoxi.app.data.TownTheme.QIXI -> {

                var prevX = 36f; var prevY = 200f

                for (i in 1..14) {

                    val u = i / 14f

                    val nx = 36f + u * 72f

                    val ny = 200f - sin(u * 3.14159f) * 16f

                    line(prevX, prevY, nx, ny, Color(0xFF8E6AA8), 4f)

                    line(prevX, prevY - 4f, nx, ny - 4f, Color(0xFFD9B8FF), 1.4f)

                    if (i % 2 == 0) line(nx, ny - 4f, nx, ny, Color(0xFFD9B8FF), 1.2f)

                    if (i % 4 == 0) { C(nx, ny - 8f, 2f, Color(0xFF2A2233)); R(nx + 1f, ny - 10f, 3f, 1f, Color(0xFF2A2233)) }

                    prevX = nx; prevY = ny

                }

            }

            else -> {}

        }

    }

}



private fun DrawScope.drawExtraFestivalSky(env: TownDrawEnv, theme: com.zhaoxi.app.data.TownTheme, t: Float) {

    with(env) {

        when (theme) {

            // 元宵：彩灯串与宫灯

            com.zhaoxi.app.data.TownTheme.LANTERN -> {

                for (row in 0..1) {

                    val yBase = 142f + row * 22f

                    line(150f, yBase, 330f, yBase, Color(0xFF5B3A22), 1f)

                    for (k in 0..5) {

                        val lx = 162f + k * 30f; val ly = yBase + 7f + sin(t * TownMotionPace.LANTERN_SWAY_RAD_PER_SEC + k * 0.5f) * 1f

                        val col = listOf(Color(0xFFFF5D73), Color(0xFFFF9F43), Color(0xFFFFC93C), Color(0xFFD65DB1))[k % 4]

                        O(lx, ly, 6.5f, 6f, col)

                        R(lx - 3.5f, ly - 6.8f, 7f, 2f, Color(0xFFFFD86B)); R(lx - 3.5f, ly + 4.8f, 7f, 2f, Color(0xFFFFD86B))

                        line(lx, ly + 6.5f, lx, ly + 11f, Color(0xFFFFD86B), 1f)

                    }

                }

            }

            // 龙抬头：金色长龙风筝盘旋

            com.zhaoxi.app.data.TownTheme.DRAGON_HEAD -> {

                val hx = 236f + sin(t * 0.8f) * 46f

                val hy = 58f + cos(t * 1.6f) * 7f

                for (k in 8 downTo 1) {

                    val bx = hx - k * 11f

                    val by = hy + sin(t * 3f - k * 0.8f) * 9f + k * 1.2f

                    C(bx, by, 6.5f - k * 0.2f, if (k % 2 == 0) Color(0xFFFFC93C) else Color(0xFFE8483F))

                    pathTri(bx - 3f, by - 5f, bx + 3f, by - 5f, bx, by - 10f, Color(0xFFD63A2F))

                }

                // 龙头

                O(hx, hy, 11f, 8f, Color(0xFFFFC93C))

                pathTri(hx - 4f, hy - 7f, hx + 2f, hy - 7f, hx - 3f, hy - 17f, Color(0xFFFFE27A))

                pathTri(hx + 3f, hy - 7f, hx + 9f, hy - 5f, hx + 6f, hy - 16f, Color(0xFFFFE27A))

                C(hx + 5f, hy - 2f, 2.4f, Color.White); C(hx + 5.6f, hy - 2f, 1.1f, Color(0xFF14231D))

                line(hx + 9f, hy + 1f, hx + 22f, hy + 6f, Color(0xFFFFE27A), 1.2f)

            }

            // 清明：柳枝细雨

            com.zhaoxi.app.data.TownTheme.QINGMING -> {

                for (k in 0..6) {

                    val wx = 140f + k * 28f

                    val sway = sin(t * TownMotionPace.GENTLE_SWAY_RAD_PER_SEC + k * 0.6f) * 4f

                    line(wx, 40f, wx + sway, 88f, Color(0xAA3F8F4A), 1.4f)

                    for (j in 0..3) { O(wx + sway * (j + 1) / 4f + 2f, 50f + j * 10f, 2.4f, 1.2f, Color(0xCC7BD66F)) }

                }

                for (k in 0..34) {

                    val rx = (k * 53f + t * 18f) % 900f + 100f

                    val ry = (k * 37f + t * 90f) % 340f

                    line(rx, ry, rx - 3f, ry + 9f, Color(0x7ABFE3F2), 1f)

                }

            }

            // 端午天空彩带（天蓝绿）与灯笼小挂饰：保持湖面清爽

            com.zhaoxi.app.data.TownTheme.DRAGON_BOAT -> {

                tag("粽叶飘香 · 端午安康", 565f, 136f, 6.4f)

            }

            // 七夕：孔明天灯与星光

            com.zhaoxi.app.data.TownTheme.QIXI -> {

                for (k in 0..7) {

                    val lx = 130f + k * 85f + sin(t * 0.6f + k) * 12f

                    val ly = 240f - ((t * 12f + k * 37f) % 200f)

                    C(lx, ly, 9f, Color(0x44FFD86B))

                    R(lx - 4f, ly - 5f, 8f, 10f, Color(0xFFFF9F43))

                    pathTri(lx - 4f, ly - 5f, lx + 4f, ly - 5f, lx, ly - 9f, Color(0xFFFFC93C))

                    C(lx, ly + 3f, 2f, Color(0xFFFFF6D6))

                }

                for (k in 0..14) {

                    C(120f + (k * 61 % 800), 36f + (k * 19 % 40), 1.2f + (k % 2) * 0.8f, Color(0xFFF2B8FF).copy(alpha = 0.5f + 0.5f * sin(t * 3f + k)))

                }

            }

            // 中秋：大圆月与金桂花瓣

            com.zhaoxi.app.data.TownTheme.MID_AUTUMN -> {

                C(256f, 52f, 36f, Color(0x33FFD86B)); C(256f, 52f, 26f, Color(0x55FFE082))

                C(256f, 52f, 22f, Color(0xFFFFE082))

                C(250f, 48f, 4f, Color(0x22B88A3B)); C(262f, 58f, 5f, Color(0x22B88A3B))

                for (k in 0..26) {

                    val gx = (k * 67f + sin(t + k) * 14f) % 1280f

                    val gy = (k * 41f + t * 20f) % 520f

                    C(gx, gy, 1.5f, Color(0xFFFFD86B))

                }

            }

            // 重阳：秋叶飘落

            com.zhaoxi.app.data.TownTheme.DOUBLE_NINTH -> {

                for (k in 0..22) {

                    val lx = (k * 73f + sin(t * 1.3f + k) * 24f) % 1000f

                    val ly = (k * 47f + t * 24f) % 480f

                    O(lx, ly, 3f, 1.8f, if (k % 2 == 0) Color(0xFFE87A24) else Color(0xFFC8452C))

                }

            }

            // 腊八：暖色红灯笼光晕由 lamp 处理，天空点缀金色暖意

            com.zhaoxi.app.data.TownTheme.LABA -> {

                tag("过了腊八就是年", 256f, 136f, 6.8f)

            }

            // 冬至：雪花轻飘

            com.zhaoxi.app.data.TownTheme.WINTER_SOLSTICE -> {

                for (k in 0..30) {

                    C((k * 59f + t * 8f) % 1100f, (k * 37f + t * 15f) % 560f, 1.4f, Color(0xE6FFFFFF))

                }

            }

            // 劳动节：红旗迎风线（Stand A 已有）与金色纸屑

            com.zhaoxi.app.data.TownTheme.LABOR_DAY -> {

                tag("致敬劳动者 · 劳动最光荣", 412f, 152f, 6.4f)

            }

            // 儿童节：缤纷气球升空

            com.zhaoxi.app.data.TownTheme.CHILDRENS_DAY -> {

                for (k in 0..10) {

                    val bx = 100f + k * 95f + sin(t + k) * 12f

                    val by = 180f - ((t * 14f + k * 31f) % 130f)

                    O(bx, by, 5f, 6f, listOf(Color(0xFFFF5D73), Color(0xFFFFC93C), Color(0xFF4CC9F0), Color(0xFF6EDB8B), Color(0xFFF15BB5))[k % 5])

                    line(bx, by + 6f, bx, by + 12f, Color(0xCCFFFFFF), 0.8f)

                }

            }

            // 愚人节：问号叹号飘动

            com.zhaoxi.app.data.TownTheme.APRIL_FOOLS -> {

                for (k in 0..11) {

                    val qx = 140f + k * 80f

                    val qy = 62f + sin(t * 3f + k) * 10f

                    T(if (k % 2 == 0) "?" else "!", qx, qy, 13f, if (k % 3 == 0) Color(0xFFFFC93C) else Color(0xFFF15BB5), bold = true)

                }

            }

            // 母亲节：粉色爱心飘落

            com.zhaoxi.app.data.TownTheme.MOTHERS_DAY -> {

                for (k in 0..16) {

                    val hx = (k * 79f + sin(t + k) * 12f) % 1000f

                    val hy = 500f - ((t * 20f + k * 29f) % 460f)

                    heart(hx, hy, 3.4f, Color(0xFFFF8FB3).copy(alpha = 0.85f))

                }

            }

            // 父亲节：蓝金星光闪烁

            com.zhaoxi.app.data.TownTheme.FATHERS_DAY -> {

                tag("父亲节 · 致敬爸爸", 412f, 152f, 6.4f)

                for (k in 0..14) C(120f + k * 64f, 52f + (k % 3) * 10f, 1.8f, if (k % 2 == 0) Color(0xFFFFC93C) else Color(0xFF67A8FF))

            }

            // 感恩节：金红枫叶飘落

            com.zhaoxi.app.data.TownTheme.THANKSGIVING -> {

                for (k in 0..24) {

                    val lx = (k * 61f + sin(t * 1.2f + k) * 26f) % 1100f

                    val ly = (k * 53f + t * 22f) % 520f

                    pathTri(lx - 3.5f, ly, lx + 3.5f, ly, lx, ly + 5f, if (k % 2 == 0) Color(0xFFE8562A) else Color(0xFFFFB72B))

                }

            }

            else -> {}

        }

    }

}



private fun DrawScope.drawIndoorTownScene(

    env: TownDrawEnv, scene: TownScene, running: Boolean, paused: Boolean, progress: Float, enforced: Boolean, owned: Set<String>, t: Float,

    px: Float, py: Float, facing: Int, moving: Boolean, nearId: String?, agents: TownAgents, playerSantaHat: Boolean, playerAction: String,

    peers: List<com.zhaoxi.app.world.WorldPeer> = emptyList()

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

        T(AppLang.t("出口 · 回到小镇", "Exit · to town"), 180f, 213f, 7f, Color(0xFFFFF6D6), bold = true)

        T(AppLang.t(cfg.d, cfg.e), 180f, 34f, 15f, Color(0xFFF7F4EC), bold = true)

        T("· " + AppLang.t("点地面走动，靠近后按互动", "Tap ground to walk, then Act nearby") + " ·", 180f, 47f, 6.6f, Color(0xFFE8F2EC))



        // 室内家具与全部人物放进同一个 Y 排序列表（按脚底/底座接地 y 升序绘制）：

        // 人走到桌子/柜台后面（py 更小、画面更靠上）会被家具自然遮挡；走到前面（py 更大、更靠下）就在家具上层，符合正视野透视。

        val indoorItems = ArrayList<Pair<Float, () -> Unit>>()

        fun addItem(sortY: Float, block: () -> Unit) { indoorItems.add(Pair(sortY, block)) }



        when (scene) {

            TownScene.WORKSHOP -> {

                addItem(58f) { env.run {

R(40f, 62f, 92f, 34f, Color(0xFFB9803F)); R(42f, 64f, 88f, 30f, Color(0xFFE0C08A))

                for (k in 0..4) {

                    val gx = 52f + k * 16f

                    R(gx, 69f, 4f, 15f, Color(0xFF7A7F86)); R(gx - 3f, 66f, 10f, 4f, Color(0xFF6B4A2E))

                }

                T(AppLang.t("工具墙", "Tool wall"), 86f, 107f, 6.6f, Color(0xFFFFF6D6))

} }

                addItem(106f) { env.run {

R(262f, 76f, 54f, 10f, Color(0xFF9C6B3C)); R(266f, 86f, 48f, 10f, Color(0xFFB9803F)); R(270f, 96f, 42f, 10f, Color(0xFFA66A2E))

                T(AppLang.t("木料", "Lumber"), 289f, 114f, 6.6f, Color(0xFFFFF6D6))

} }

                addItem(156f) { env.run {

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

} }

            }

            TownScene.KILN -> {

                addItem(120f) { env.run {

R(214f, 72f, 92f, 8f, Color(0xFF9C6B3C)); R(214f, 104f, 92f, 8f, Color(0xFF9C6B3C)); R(214f, 62f, 4f, 58f, Color(0xFF7A5230)); R(302f, 62f, 4f, 58f, Color(0xFF7A5230))

                val pots = listOf("#C4693E", "#A45A3A", "#6C63FF", "#2F8F83")

                for (k in 0..3) {

                    val px2 = 228f + k * 21f

                    O(px2, 101f, 6f, 3f, parseHex(pots[k], Teal)); R(px2 - 5f, 88f, 10f, 13f, parseHex(pots[k], Teal)); R(px2 - 3f, 85f, 6f, 3f, parseHex(pots[k], Teal).copy(alpha = 0.8f))

                }

                T(AppLang.t("陶器架", "Pottery shelf"), 260f, 124f, 6.6f, Color(0xFFFFF6D6))

} }

                addItem(152f) { env.run {

O(112f, 150f, 48f, 9f, Color(0x55203020))

                R(68f, 92f, 88f, 60f, Color(0xFFB5643C)); R(76f, 84f, 72f, 12f, Color(0xFF8A4A2E))

                R(92f, 112f, 40f, 28f, Color(0xFF2A1A12)); R(98f, 118f, 28f, 18f, Color(0xFFFF9A4A))

                val flame = 0.5f + 0.5f * sin(t * TownMotionPace.FLAME_BREATH_RAD_PER_SEC)

                O(112f, 128f, 9f + flame * 2f, 6f + flame * 2f, Color(0xFFFFD86B))

                for (k in 0..2) {

                    val ph = ((t * 0.6f + k * 0.33f) % 1f)

                    C(112f + sin(ph * 6f) * 3f, 78f - ph * 16f, 2.4f - ph * 1.2f, Color(0xFFE4E4DC).copy(alpha = 0.5f * (1f - ph)))

                }

                T(AppLang.t("窑炉", "Kiln"), 112f, 162f, 7.4f, Color(0xFFFFF6D6), bold = true)

} }

                addItem(193f) { env.run {

C(180f, 180f, 13f, Color(0xFF8A6A55)); C(180f, 180f, 8f, Color(0xFFC7A27E)); C(180f, 180f, 4f, Color(0xFFA87A55))

                T(AppLang.t("拉坯机", "Potter's wheel"), 180f, 202f, 6.6f, Color(0xFFFFF6D6))

} }

            }

            TownScene.WEAVING -> {

                addItem(130f) { env.run {

listOf("#2F6FED", "#D65DB1", "#E89A1C").forEachIndexed { k, hex ->

                    val cx = 232f + k * 26f

                    O(cx, 124f, 12f, 5f, Color(0x55203020))

                    R(cx - 11f, 98f, 22f, 24f, Color(0xFF5B4A3A)); O(cx, 98f, 11f, 4.5f, parseHex(hex, Teal))

                    C(cx, 97f, 2.2f, Color.White.copy(alpha = 0.35f + 0.25f * sin(t * 3f + k)))

                }

                T(AppLang.t("染料缸", "Dye vats"), 258f, 134f, 6.6f, Color(0xFFFFF6D6))

} }

                addItem(150f) { env.run {

O(118f, 150f, 46f, 8f, Color(0x55203020))

                R(76f, 86f, 6f, 62f, Color(0xFF7A5230)); R(156f, 86f, 6f, 62f, Color(0xFF7A5230)); R(76f, 84f, 86f, 6f, Color(0xFF9C6B3C))

                for (k in 0..9) R(86f + k * 7f, 92f, 1.6f, 46f, if (k % 2 == 0) Color(0xFFE8DCC4) else Color(0xFFD65DB1).copy(alpha = 0.75f))

                for (k in 0..5) R(82f, 100f + k * 8f, 74f, 1.5f, Color(0x66FFFFFF))

                R(100f, 100f + ((t * 16f) % 36f), 34f, 3f, Color(0xFF9C6B3C))

                T(AppLang.t("织机", "Loom"), 118f, 162f, 7.4f, Color(0xFFFFF6D6), bold = true)

} }

                addItem(206f) { env.run {

R(72f, 176f, 34f, 10f, Color(0xFFD65DB1)); R(72f, 186f, 34f, 10f, Color(0xFF7C5CBF)); R(72f, 196f, 34f, 10f, Color(0xFF3FB8C4))

} }

            }

            TownScene.SHOP -> {

                addItem(120f) { env.run {

R(214f, 72f, 92f, 8f, Color(0xFF9C6B3C)); R(214f, 104f, 92f, 8f, Color(0xFF9C6B3C)); R(214f, 62f, 4f, 58f, Color(0xFF7A5230)); R(302f, 62f, 4f, 58f, Color(0xFF7A5230))

                Workshop.items.filter { it.id in owned }.take(4).forEachIndexed { k, item ->

                    val ix = 226f + k * 22f

                    R(ix, 88f, 14f, 14f, parseHex(item.colorHex, Teal)); R(ix + 3f, 85f, 8f, 3f, parseHex(item.colorHex, Teal).copy(alpha = 0.8f))

                }

                T(AppLang.t("已摆出的器物", "Items on display"), 260f, 124f, 6.6f, Color(0xFFFFF6D6))

} }

                addItem(152f) { env.run {

O(112f, 154f, 46f, 8f, Color(0x55203020))

                R(64f, 104f, 96f, 40f, Color(0xFF6B4A2E)); R(64f, 100f, 96f, 8f, Color(0xFF9C6B3C))

                R(76f, 112f, 26f, 18f, Color(0xFF2A1A12)); R(108f, 112f, 40f, 14f, Color(0xFF2A1A12))

                R(120f, 82f, 28f, 6f, Color(0xFF9C6B3C)); R(120f, 88f, 28f, 14f, Color(0xFF7A5230))

                val by = 96f

                R(121f, by - 11f, 8f, 8f, Color(0xFF2F8F83)); R(122f, by - 20f, 6.5f, 6.5f, Color(0xFFF5CDA6)); R(121f, by - 21.5f, 8.5f, 2.6f, Color(0xFF2A1F1A))

                T(AppLang.t("柜台 · 老板", "Counter · shopkeeper"), 112f, 162f, 7f, Color(0xFFFFF6D6), bold = true)

} }

            }

            TownScene.STAR -> {

                addItem(132f) { env.run {

R(214f, 86f, 92f, 44f, Color(0xFF5B4A3A)); R(218f, 90f, 84f, 36f, Color(0xFF0E1A36))

                for (k in 0..8) {

                    val sxx = 226f + (k * 37 % 72); val syy = 96f + (k * 17 % 26)

                    C(sxx, syy, 1.2f + (k % 2) * 0.6f, Color(0xFFFFF2B8).copy(alpha = 0.55f + 0.45f * sin(t * 2f + k)))

                }

                T(AppLang.t("星图桌", "Star chart table"), 260f, 140f, 6.6f, Color(0xFFFFF6D6))

} }

                addItem(158f) { env.run {

O(116f, 158f, 44f, 8f, Color(0x55203020))

                R(108f, 130f, 8f, 26f, Color(0xFF5B6B73)); R(86f, 146f, 52f, 4f, Color(0xFF5B6B73))

                R(128f, 96f, 12f, 46f, Color(0xFF2C3E50)); R(124f, 88f, 20f, 14f, Color(0xFF3D5DBF))

                R(140f, 92f, 8f, 8f, Color(0xFF9DB4FF))

                T(AppLang.t("望远镜", "Telescope"), 116f, 164f, 7.4f, Color(0xFFFFF6D6), bold = true)

} }

            }

            TownScene.CAFE_IN -> {

                addItem(58f) { env.run {

R(74f, 66f, 58f, 26f, Color(0xFF2B2320))

                T(AppLang.t("咖啡 · 茶 · 可可", "Coffee · Tea · Cocoa"), 103f, 82f, 4.8f, Color(0xFFF7F1E3), bold = true)

} }

                addItem(58.5f) { env.run {

for (k in 0..2) { C(120f + k * 60f, 58f, 5f, Color(0xFFFFE1A6)); R(119f + k * 60f, 40f, 2f, 18f, Color(0xFF3A2A1C)) }

} }

                addItem(152f) { env.run {

R(56f, 96f, 124f, 12f, Color(0xFF8A5A34)); R(56f, 108f, 124f, 8f, Color(0xFF6B4A2E))

                R(64f, 116f, 108f, 36f, Color(0xFFB9803F))

                R(74f, 66f, 58f, 26f, Color(0xFF2B2320))

                T(AppLang.t("咖啡 · 茶 · 可可", "Coffee · Tea · Cocoa"), 103f, 82f, 4.8f, Color(0xFFF7F1E3), bold = true)

                R(140f, 82f, 26f, 34f, Color(0xFF4A4A4A)); R(144f, 86f, 18f, 5f, Color(0xFFE8C89A)); C(153f, 102f, 4.6f, Color(0xFFFFFFFF))

                for (k in 0..3) { C(96f + k * 14f, 102f, 3.2f, Color(0xFFF7F1E3)); R(93f + k * 14f, 102f, 6f, 6f, Color(0xFFEAD9C4)) }

                T(AppLang.t("吧台", "Counter"), 118f, 164f, 6.8f, Color.White.copy(alpha = 0.82f), bold = true)

                R(228f, 74f, 60f, 44f, Color(0xFFBFE3EF)); R(256f, 74f, 3f, 44f, Color(0xFF8A5A34)); R(228f, 94f, 60f, 3f, Color(0xFF8A5A34))

} }

                addItem(162f) { env.run {

O(262f, 154f, 22f, 12f, Color(0xFF7A5230)); R(254f, 132f, 16f, 4f, Color(0xFF9C6B3C)); R(260f, 136f, 4f, 20f, Color(0xFF6B4A2E))

                C(250f, 126f, 4f, Color(0xFFF7F1E3)); C(262f, 126f, 4f, Color(0xFFF7F1E3))

} }

            }

            else -> {

                addItem(138f) { env.run {

// 打饭窗口 + 保温台 + 菜单 + 餐桌

                R(52f, 78f, 128f, 30f, Color(0xFFEADCC6)); R(52f, 100f, 128f, 12f, Color(0xFFB03A2E))

                T(AppLang.t("今日窗口", "Today's counter"), 116f, 88f, 6.6f, Color(0xFF5A3A2A), bold = true)

                for (k in 0..3) {

                    val pxv = 66f + k * 28f

                    R(pxv, 112f, 22f, 26f, Color(0xFF9AA5A0)); R(pxv + 2f, 110f, 18f, 4f, Color(0xFFF3EEE2))

                    C(pxv + 11f, 120f, 5f, listOf(Color(0xFFE8B65A), Color(0xFF7FBF63), Color(0xFFD9774B), Color(0xFFF3E6B0))[k])

                }

                T(AppLang.t("打饭窗口", "Serving window"), 118f, 160f, 6.8f, Color.White.copy(alpha = 0.82f), bold = true)

} }

                addItem(158f) { env.run {

R(226f, 110f, 68f, 22f, Color(0xFFCE9C5C)); R(226f, 132f, 68f, 5f, Color(0xFF8A5A34)); R(234f, 137f, 5f, 20f, Color(0xFF7A5230)); R(281f, 137f, 5f, 20f, Color(0xFF7A5230))

                R(240f, 98f, 18f, 12f, Color(0xFFF7F1E3)); R(262f, 96f, 18f, 14f, Color(0xFFF7F1E3))

                O(238f, 162f, 8f, 4f, Color(0xFF9C6B3C)); O(282f, 162f, 8f, 4f, Color(0xFF9C6B3C))

T(AppLang.t("餐桌", "Table"), 260f, 174f, 6.6f, Color.White.copy(alpha = 0.78f))

} }

            }

        }

        // 刨床台面动态标签补一句位置提示放在床后墙面（y=80 高处固定标签不参与家具遮挡，直接画）

        with(env) {



        }



                val inHotspots = indoorHotspotList(scene)

        inHotspots.forEach { hs ->

            if (hs.id != "back") {

                val isNear = hs.id == nearId

                drawCircle(

                    (if (isNear) Color(0xFFFFE27A) else Color(0xFFFFF6D6)).copy(alpha = if (isNear) 0.92f else 0.34f),

                    radius = com.zhaoxi.app.town.TownHotspotSpacing.ringRadius(hs, isNear) * s,

                    center = Offset(sx(hs.x), sy(hs.y + com.zhaoxi.app.town.TownHotspotSpacing.RING_Y_OFFSET)),

                    style = Stroke((if (isNear) 2f else 1.3f) * s)

                )

            }

        }

        if (nearId == "back") {

            drawCircle(Color(0xFF67E8F9).copy(alpha = 0.85f), radius = 26f * s, center = Offset(sx(180f), sy(224f)), style = Stroke(2f * s))

        }



        // 室内值班居民（按 ny 参与 Y 排序）

        val locKey = when (scene) {

            TownScene.WORKSHOP -> "workshop"

            TownScene.KILN -> "kiln"

            TownScene.WEAVING -> "weaving"

            TownScene.SHOP -> "shop"

            TownScene.STAR -> "star"

            TownScene.CAFE_IN -> "cafe"

            else -> "canteen"

        }

        val indoorPeople = agents.people.filter { it.locId == locKey }.take(2)

        val npcShirts = listOf(Color(0xFF8A6D3B), Color(0xFF5B7A9E))

        indoorPeople.forEachIndexed { i, p ->

            val nx = if (i == 0) 64f else 292f

            val ny = 186f + (i % 2) * 8f

            addItem(ny + 0.1f) {

                with(env) {

                    chibi(nx, ny, if (i == 0) 1 else -1, false, t, 1.2f + i * 2.1f, npcShirts[i % 2], Color(0xFF3A3F4B), Color(0xFFF5CDA6), Color(0xFF3A2A20))

                    T(p.def.zh, nx, ny - 33f, 5.6f, Color(0xFFFFF6D6), bold = true)

                }

            }

        }



        // 同房间的其他真人玩家（按 pr.y 参与 Y 排序）

        peers.take(16).forEachIndexed { i, pr ->

            addItem(pr.y + 0.2f) {

                with(env) {

                    chibi(pr.x, pr.y, if (pr.dir >= 0) 1 else -1, pr.moving && !pr.focusing, t, i * 1.3f,

                        if (pr.focusing) Color(0xFF4F6FBF) else parseHex(pr.color, Color(0xFF5B7F8A)), Color(0xFF2C3E55), Color(0xFFF5CDA6), Color(0xFF2A1F1A))

                    pill(pr.name.take(8) + if (pr.focusing) " · 专注" else "", pr.x, pr.y - 31f, 6.2f, Color(0xF221274A), Color(0xFFE9F4FF), bold = true)

                    if (pr.action.isNotBlank()) pill(pr.action.take(10), pr.x, pr.y - 42f, 6.4f, Color(0xF5F7F4EC), Color(0xFF14231D), bold = true)

                }

            }

        }



        // 主角 chibi（修复进屋后人物从不绘制；按 py + 0.4f 参与 Y 排序，与家具同深度时后画半步防抖动）

        addItem(py + 0.4f) {

            with(env) {

                val shirtC = if (enforced) Color(0xFFFF6B4A) else Color(0xFF2F8F83)

                chibi(px, py, facing, moving, t, 0f, shirtC, Color(0xFF2C3E55), Color(0xFFF5CDA6), Color(0xFF2A1F1A),

                    santaHat = playerSantaHat, cheering = playerAction.isNotBlank(), carryingPom = false)

                if (playerAction.isNotBlank()) {

                    pill(playerAction, px, py - 44f, 7f, Color(0xF5F7F4EC), Color(0xFF14231D), bold = true)

                }

            }

        }



        // 统一执行深度排序绘制（越靠下 y 越大越后画 = 越在图层最上方）

        indoorItems.sortedBy { it.first }.forEach { it.second.invoke() }



        if (nearId != null && nearId != "back") {

            val tip = inHotspots.firstOrNull { it.id == nearId }?.let { AppLang.t(it.zh, it.en) }

            if (tip != null) tag(tip, 180f, 214f, 5.6f)

        }

    }

}



private fun indoorHotspotList(scene: TownScene): List<Hotspot> = com.zhaoxi.app.town.TownHotspotSpacing.relax(when (scene) {

    TownScene.WORKSHOP -> listOf(Hotspot("workbench", 180f, 124f, 44f, "在刨床开工", "Start on bench"), Hotspot("toolwall", 86f, 88f, 30f, "看看工具墙", "Inspect tools"), Hotspot("lumber", 262f, 92f, 30f, "拿边角木料", "Wood offcut"), Hotspot("back", 180f, 226f, 34f, "回到小镇", "Back"))

    TownScene.KILN -> listOf(Hotspot("kiln", 112f, 116f, 40f, "看看窑火", "Kiln"), Hotspot("pottery", 258f, 112f, 34f, "清点陶器", "Pottery"), Hotspot("clay_pile", 76f, 170f, 26f, "取陶土", "Clay"), Hotspot("back", 180f, 226f, 34f, "回到小镇", "Back"))

    TownScene.WEAVING -> listOf(Hotspot("loom", 118f, 116f, 40f, "看织机", "Loom"), Hotspot("dye", 260f, 114f, 34f, "调染料", "Dye"), Hotspot("yarn_basket", 86f, 182f, 26f, "拿线团", "Yarn"), Hotspot("back", 180f, 226f, 34f, "回到小镇", "Back"))

    TownScene.SHOP -> listOf(Hotspot("shopkeeper", 112f, 116f, 40f, "和老板聊聊", "Boss"), Hotspot("shelf", 260f, 114f, 34f, "看看器物", "Shelf"), Hotspot("drawer", 268f, 96f, 22f, "拉开抽屉", "Drawer"), Hotspot("back", 180f, 226f, 34f, "回到小镇", "Back"))

    TownScene.STAR -> listOf(Hotspot("telescope", 116f, 116f, 40f, "看星星", "Stars"), Hotspot("chart", 260f, 114f, 34f, "翻星图", "Chart"), Hotspot("back", 180f, 226f, 34f, "回到小镇", "Back"))

    TownScene.CAFE_IN -> listOf(Hotspot("cafe_bar", 118f, 120f, 40f, "看菜单点一杯", "Menu"), Hotspot("cafe_buy_in", 118f, 140f, 22f, "买外带咖啡", "Takeaway"), Hotspot("cafe_table", 258f, 132f, 34f, "坐下吃点东西", "Eat"), Hotspot("back", 180f, 226f, 34f, "回到小镇", "Back"))

    else -> listOf(Hotspot("canteen_window", 118f, 118f, 40f, "看今日菜单", "Menu"), Hotspot("canteen_meal", 258f, 126f, 34f, "坐下吃饭", "Eat"), Hotspot("canteen_work", 296f, 106f, 26f, "后厨帮工", "Wash"), Hotspot("back", 180f, 226f, 34f, "回到小镇", "Back"))

}, indoor = true)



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






@Composable

private fun NoticeBoardDialog(
    onDismiss: () -> Unit
) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val profile = remember(ctx) { com.zhaoxi.app.data.TaskStore.load(ctx).profile }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var items by remember { mutableStateOf(com.zhaoxi.app.data.DailyFeedService.cached(ctx)) }
    var loading by remember { mutableStateOf(false) }
    var sourceLine by remember { mutableStateOf("本地要闻流 · 下拉缓存或联网更新") }
    var refreshTick by remember { mutableIntStateOf(0) }
    var expandedIdx by remember { mutableStateOf<Int?>(null) }
    val todayLabel = java.time.LocalDate.now().toString()

    LaunchedEffect(refreshTick) {
        loading = true
        val (list, src) = runCatching { com.zhaoxi.app.data.DailyFeedService.load(ctx, profile, "news", refreshTick > 0) }
            .getOrElse { Pair(com.zhaoxi.app.data.DailyFeedService.cached(ctx), "离线缓存") }
        if (list.isNotEmpty()) items = list
        sourceLine = src + " · " + if (loading && items.isEmpty()) "加载中" else ""
        loading = false
    }

    AnimatedAppDialog(onDismissRequest = onDismiss, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.fillMaxWidth(0.94f).heightIn(max = 680.dp).clip(RoundedCornerShape(22.dp))
                .background(com.zhaoxi.app.ui.theme.Paper).border(1.dp, com.zhaoxi.app.ui.theme.Line, RoundedCornerShape(22.dp)).padding(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("📰 小镇新闻", fontFamily = Display, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Ink)
                    Text("第 ${java.time.LocalDate.now().dayOfMonth} 期 · $todayLabel · 只放干净新闻，不塞杂七杂八", fontFamily = Sans, fontSize = 10.5.sp, color = InkSoft)
                }
                Box(
                    Modifier.clip(RoundedCornerShape(50)).background(if (loading) PaperDeep else TealSoft)
                        .clickable(enabled = !loading) { refreshTick++ }.padding(horizontal = 11.dp, vertical = 7.dp)
                ) { Text(if (loading) "更新中…" else "刷新新闻", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Teal) }
            }
            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(TealSoft).padding(horizontal = 10.dp, vertical = 6.dp)) {
                Text("今日头条 · $sourceLine", fontFamily = Sans, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.TealStrong, maxLines = 1)
            }
            Spacer(Modifier.height(8.dp))
            Column(
                Modifier.fillMaxWidth().heightIn(max = 470.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (items.isEmpty()) {
                    Text("新闻还在路上……点右上角「刷新新闻」试试；离线时也会自动展示内置生活知识卡。", fontFamily = Sans, fontSize = 12.sp, lineHeight = 18.sp, color = InkSoft)
                }
                items.forEachIndexed { idx, it ->
                    val expanded = expandedIdx == idx
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(CardWhite)
                            .border(1.dp, if (expanded) Teal else com.zhaoxi.app.ui.theme.Line, RoundedCornerShape(14.dp))
                            .clickable { expandedIdx = if (expanded) null else idx }.padding(11.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.clip(RoundedCornerShape(50)).background(TealSoft).padding(horizontal = 7.dp, vertical = 2.dp)) {
                                Text(it.tagLabel.ifBlank { "要闻" }, fontFamily = Sans, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = com.zhaoxi.app.ui.theme.TealStrong)
                            }
                            Spacer(Modifier.width(6.dp))
                            Text(it.source, fontFamily = Sans, fontSize = 10.sp, color = InkSoft)
                        }
                        Spacer(Modifier.height(5.dp))
                        Text(it.title, fontFamily = Sans, fontSize = 13.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold, color = Ink)
                        if (it.summary.isNotBlank() && (expanded || it.summary.length < 60)) {
                            Spacer(Modifier.height(4.dp))
                            Text(it.summary, fontFamily = Sans, fontSize = 11.5.sp, lineHeight = 17.sp, color = InkSoft)
                        } else if (it.summary.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(it.summary.take(58) + "…（点我展开看详情）", fontFamily = Sans, fontSize = 11.sp, lineHeight = 16.sp, color = InkSoft)
                        }
                        if (expanded && it.url.isNotBlank() && (it.url.startsWith("https://") || it.url.startsWith("http://"))) {
                            Spacer(Modifier.height(6.dp))
                            Text("浏览器打开原文 ↗", fontFamily = Sans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Teal, modifier = Modifier.clickable {
                                runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(it.url))) }
                            })
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(InkSolid).clickable(onClick = onDismiss).padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) { Text("合上报纸", fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Lime) }
        }
    }
}
/** 静态地表预渲染缓存（按皮肤 TownPal 缓存单张 1280x820 位图，消除每帧上千次静态矩形绘制）。 */

private object TownGroundCache {

    private var bmp: android.graphics.Bitmap? = null

    private var key: TownPal? = null



    fun get(pal: TownPal): android.graphics.Bitmap {

        val old = bmp

        if (old != null && key == pal) return old

        val out = android.graphics.Bitmap.createBitmap(1280, 820, android.graphics.Bitmap.Config.ARGB_8888)

        val cv = android.graphics.Canvas(out)

        val p = android.graphics.Paint().apply { isAntiAlias = false; style = android.graphics.Paint.Style.FILL }

        fun rect(x: Float, y: Float, w: Float, h: Float, col: Long) { p.color = col.toInt(); cv.drawRect(x, y, x + w, y + h, p) }

        rect(0f, 0f, 1280f, 820f, pal.grass)

        for (gx in 0 until 64) for (gy in 0 until 41) if ((gx + gy) % 2 == 0) rect(gx * 20f, gy * 20f, 20f, 20f, pal.grass2)

        TownMapSpec.roads.forEach { rd ->

            rect(rd.x, rd.y, rd.w, rd.h, pal.road)

            rect(rd.x, rd.y, rd.w, minOf(2.2f, rd.h), pal.roadEdge)

        }

        listOf(46f, 112f, 178f, 244f, 310f, 400f, 560f, 652f, 744f, 1025f).forEach { dx -> rect(dx - 9f, 112.2f, 18f, 4f, pal.rim) }

        rect(150f, 150f, 180f, 74f, pal.plaza)

        for (i in 0..5) for (j in 0..2) rect(152f + i * 29.7f, 152f + j * 24f, 26f, 20.6f, if ((i + j) % 2 == 0) pal.tile1 else pal.tile2)

        rect(490f, 144f, 290f, 60f, pal.plaza)

        listOf(24f to 140f, 140f to 146f, 366f to 142f, 462f to 180f, 20f to 196f, 188f to 144f, 300f to 142f, 254f to 244f, 400f to 206f).forEachIndexed { i, pt ->

            rect(pt.first, pt.second, 2.2f, 2.2f, if (i % 2 == 0) 0xFFFFE27AL else 0xFF6FB356L)

        }

        bmp = out; key = pal

        return out

    }

}

