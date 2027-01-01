package com.zhaoxi.app

import com.zhaoxi.app.data.CalEventLite
import com.zhaoxi.app.data.TaskDeleteMode
import com.zhaoxi.app.data.TaskDeletePolicy
import com.zhaoxi.app.data.TaskItem
import com.zhaoxi.app.data.TaskType
import com.zhaoxi.app.data.astro.AstroCatalog
import com.zhaoxi.app.focus.AttentionResonance
import com.zhaoxi.app.focus.CrystalWearPolicy
import com.zhaoxi.app.focus.FocusPurity
import com.zhaoxi.app.rocket.IgnitionRegretPolicy
import com.zhaoxi.app.rocket.RocketLiftoffPhysics
import com.zhaoxi.app.rocket.SeatGridLayoutLogic
import com.zhaoxi.app.rocket.WorldNeighborsMapData
import com.zhaoxi.app.sync.McpPrivacyLogic
import com.zhaoxi.app.town.TownTapPolicy
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class V2282FeaturesTest {
    private fun src(rel: String): String = File("src/main/$rel").readText(Charsets.UTF_8).replace("\r\n", "\n")
    private fun allMainKt(): List<File> = File("src/main/java").walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()

    // 1) 球面地球：周围真实国家全部画上、中国腹地/台湾/海南/南沙不被邻国底色覆盖
    @Test
    fun globeNeighborsCompleteAroundChinaAndNoSpillIntoChina() {
        val text = File("src/main/assets/world_neighbors_map.json").readText(Charsets.UTF_8)
        val data = WorldNeighborsMapData.parse(text)
        assertTrue("周边国家数应充足: ${data.countries.size}", data.countries.size >= 150)
        val labels = data.countries.map { it.label }.toSet()
        for (need in listOf("俄罗斯", "蒙古", "哈萨克斯坦", "印度", "日本", "越南")) assertTrue("缺少周边国家标签 $need", labels.contains(need))

        assertTrue(data.countries.any { data.containsPoint(it, 95.0, 62.0) }) // 俄罗斯腹地
        assertTrue(data.countries.any { data.containsPoint(it, 104.0, 46.5) }) // 蒙古腹地
        assertTrue(data.countries.any { data.containsPoint(it, 79.0, 22.5) }) // 印度腹地
        assertTrue(data.countries.any { data.containsPoint(it, 138.0, 36.0) }) // 日本本州

        for ((lon, lat) in listOf(104.0 to 35.0, 121.0 to 23.7, 109.5 to 19.2, 114.0 to 9.5, 121.5 to 25.0)) {
            assertFalse("非中国周边多边形不得覆盖中国/台湾/海南/南沙点 ($lon,$lat)", data.countries.any { data.containsPoint(it, lon, lat) })
        }
        val sky = src("java/com/zhaoxi/app/ui/screens/StarshipSkyMap.kt")
        assertTrue(sky.contains("WorldNeighborsMapData.load(context)"))
        assertFalse("不得再用 drop(1) 剔除亚欧大陆", sky.contains("simplifiedContinents.drop(1)"))
        assertTrue(sky.contains("showNeighborLabels = true") && sky.contains("southSeaDashDense"))
    }

    @Test
    fun globeProjectionNeverDrawsChordAcrossDisk() {
        val ring = listOf(
            160.0 to 15.0, 175.0 to 15.0, -179.0 to 15.0, -165.0 to 15.0, -150.0 to 15.0,
            60.0 to 15.0, 30.0 to 15.0, -10.0 to 15.0, -30.0 to 15.0, 160.0 to 15.0
        )
        val r = 200f
        val runs = WorldNeighborsMapData.visibleScreenRuns(ring, 300f, 300f, r, 10.0, 150.0)
        assertTrue(runs.isNotEmpty())
        for (run in runs) {
            assertTrue(run.size >= 2)
            for (k in 0 until run.size - 1) {
                val dx = run[k + 1].first - run[k].first
                val dy = run[k + 1].second - run[k].second
                assertTrue("相邻点距离不得超过圆盘直径尺度", kotlin.math.hypot(dx.toDouble(), dy.toDouble()) <= r * 1.2)
            }
        }
        assertTrue(WorldNeighborsMapData.viewCosine(10.0, 150.0, 10.0, 150.0) > 0.99)
        assertTrue(WorldNeighborsMapData.viewCosine(10.0, -30.0, 10.0, 150.0) < 0.0)
    }

    // 2) 选座贴图放大、保持原始宽高比、标签/配餐间/邻座/喷管零重叠
    @Test
    fun seatPlannerNeverOverlapsAndKeepsTextureAspectAndSize() {
        val models = AstroCatalog.rocketModels
        assertTrue(models.isNotEmpty())
        for (m in models) {
            val seats = AstroCatalog.cabinSeatsForRocket(m.id)
            val biz = seats.filter { it.seatClass == AstroCatalog.SeatClass.BUSINESS }
            val eco = seats.filter { it.seatClass == AstroCatalog.SeatClass.ECONOMY }
            val ecoCols = (eco.maxOfOrNull { it.gridCol } ?: (m.ecoColumns - 1)) + 1
            // 模拟小屏 304dp 宽 × 画布高度（测试与体验/正式两种 dp 高度）
            val hDpReal = if (m.id == "liuying") 430f else 640f
            for ((wDp, hDp) in listOf(304f to hDpReal, 280f to hDpReal)) {
                val plan = SeatGridLayoutLogic.plan(
                    w = wDp * 3f, h = hDp * 3f, density = 3f,
                    bizPositions = biz.map { it.gridRow to it.gridCol },
                    ecoPositions = eco.map { it.gridRow to it.gridCol },
                    cols = ecoCols, texAspect = 1.6f
                )
                assertEquals(seats.size, plan.slots.size)
                for (s in plan.slots) {
                    assertTrue("贴图框必须非空", s.tex.w > 0f && s.tex.h > 0f)
                    assertEquals(1.6f, s.tex.w / s.tex.h, 0.02f)
                    assertFalse("标签胶囊不得压住贴图", s.tex.overlaps(s.label))
                    assertTrue("贴图必须在座位格内", s.cell.contains(s.tex.l, s.tex.t) && s.cell.contains(s.tex.r, s.tex.b))
                    assertTrue("标签必须在座位格内", s.cell.contains(s.label.l, s.label.t) && s.cell.contains(s.label.r, s.label.b))
                    // 贴图面积占比足够大（不再又小又扁）
                    assertTrue("贴图宽度应接近格宽", s.tex.w >= s.cell.w * 0.75f)
                }
                for (i in plan.slots.indices) {
                    for (j in i + 1 until plan.slots.size) {
                        assertFalse("座位格两两不得重叠", plan.slots[i].cell.overlaps(plan.slots[j].cell))
                        assertFalse("贴图两两不得穿模重叠", plan.slots[i].tex.overlaps(plan.slots[j].tex))
                    }
                    val c = plan.slots[i].cell
                    assertTrue("座位必须在座位区 yBot 内、不碰喷管区", c.b <= plan.yBot + 1f)
                    plan.galley?.let { assertFalse("配餐间条不得压座位", it.overlaps(c)) }
                    plan.bizBox?.let { bb -> if (plan.slots[i].isBusiness) assertTrue("商务座位应在商务舱框内", bb.contains(c.l, c.t) && bb.contains(c.r, c.b)) }
                }
                plan.bizBox?.let { bb -> assertFalse("商务舱与经济舱框不得重叠", bb.overlaps(plan.ecoBox)) }
                plan.galley?.let { g ->
                    assertFalse("配餐间不得与商务舱框重叠", g.overlaps(plan.bizBox ?: g))
                    assertFalse("配餐间不得与经济舱框重叠", g.overlaps(plan.ecoBox))
                }
            }
        }
        val seatSrc = src("java/com/zhaoxi/app/ui/screens/StarshipPreFlightViews.kt")
        assertTrue(seatSrc.contains("SeatGridLayoutLogic.plan(") && seatSrc.contains("drawTextureRect(texBitmap, tex.l, tex.t, tex.w, tex.h"))
    }

    // 3) 点火反悔期：倒计时未结束取消全额退押金、0 扣分，防重复退款；起飞后不再按反悔退
    @Test
    fun ignitionRegretWindowRefundsInFullOnceBeforeLiftoffOnly() {
        val d1 = IgnitionRegretPolicy.settle("ignition", 1000, false, false)
        assertTrue(d1.shouldCancel)
        assertEquals(1000, d1.refundCoins)
        assertEquals(IgnitionRegretPolicy.AFTER_CANCEL_STAGE, d1.nextStage)
        assertTrue(d1.bannerZh.contains("全额退还") && d1.bannerZh.contains("零扣除"))

        val again = IgnitionRegretPolicy.settle("ignition", 1000, false, true)
        assertFalse("已结算过绝不可二次退款", again.shouldCancel)
        assertEquals(0, again.refundCoins)

        val withInvite = IgnitionRegretPolicy.settle("ignition", 500, true, false)
        assertTrue(withInvite.refundInvite && withInvite.refundCoins == 500)

        val afterFlight = IgnitionRegretPolicy.settle("in_flight", 1000, false, false)
        assertFalse("正式起飞后不属于点火反悔期", afterFlight.shouldCancel)
        assertEquals(0, afterFlight.refundCoins)

        val panel = src("java/com/zhaoxi/app/ui/screens/StarshipFocusPanel.kt")
        assertTrue(panel.contains("BackHandler(enabled = stage == \"ignition\" && !ignitionSettled)"))
        assertTrue(panel.contains("Lifecycle.Event.ON_STOP"))
        assertTrue(panel.contains("if (!freeTrialMode && depositPaid <= 0)"))
    }

    // 4) 火箭推力积累未达重力压台不动 → 越限解锁 → 从零速度缓加速上升
    @Test
    fun liftoffThrustBuildsBeforeLiftingWithZeroInitialSpeed() {
        assertTrue(RocketLiftoffPhysics.isHeldOnPad(0f) && RocketLiftoffPhysics.isHeldOnPad(2.59f))
        assertFalse(RocketLiftoffPhysics.isHeldOnPad(RocketLiftoffPhysics.TWR_ONE_SEC))
        assertEquals(1.0f, RocketLiftoffPhysics.thrustToWeight(RocketLiftoffPhysics.TWR_ONE_SEC), 0.0001f)
        assertTrue(RocketLiftoffPhysics.thrustToWeight(1.0f) < RocketLiftoffPhysics.thrustToWeight(2.0f))

        assertEquals(0f, RocketLiftoffPhysics.riseProgress(0f), 0f)
        assertEquals(0f, RocketLiftoffPhysics.riseProgress(2.6f), 0f)
        assertEquals(0f, RocketLiftoffPhysics.verticalSpeedMs(2.5f), 0f)
        // 缓加速：位移前段增长慢于线性（初速度小），后段越来越快
        val r4 = RocketLiftoffPhysics.riseProgress(4.0f)
        val r6 = RocketLiftoffPhysics.riseProgress(6.0f)
        val r10 = RocketLiftoffPhysics.riseProgress(10.0f)
        assertTrue(r4 > 0f && r4 < r6 && r6 < r10)
        assertTrue("加速度累积特征（非线性起步）", (r4 / r6) < (1.4f / 3.4f))
        assertTrue(RocketLiftoffPhysics.verticalSpeedMs(5f) < RocketLiftoffPhysics.verticalSpeedMs(8f))
        assertEquals(0f, RocketLiftoffPhysics.clampOpenFraction(2.0f), 0.0001f)
        assertEquals(1f, RocketLiftoffPhysics.clampOpenFraction(3.2f), 0.0001f)
        assertEquals(0f, RocketLiftoffPhysics.umbilicalRetractFraction(1.0f), 0.0001f)
        assertEquals(1f, RocketLiftoffPhysics.umbilicalRetractFraction(2.8f), 0.0001f)

        val voyage = src("java/com/zhaoxi/app/ui/screens/StarshipVoyageView.kt")
        assertTrue(voyage.contains("RocketLiftoffPhysics.riseProgress(liftSec)") && voyage.contains("clampOpenFraction"))
        assertTrue("宇航员必须含挥手/平板/摆动动作分支", voyage.contains("tabletMode") && voyage.contains("waving") && voyage.contains("headTiltFor"))
    }

    // 5) 小镇：小屏点哪里走哪里纯移动、无左下角常驻字、无星舰入口
    @Test
    fun townSmallScreenTapAlwaysWalksOnlyAndNoStarshipOrHintClutter() {
        assertTrue(TownTapPolicy.smallScreenTapShouldWalk(false))
        assertFalse(TownTapPolicy.smallScreenTapShouldWalk(true))
        assertFalse(TownTapPolicy.canCanvasTapInteract(false))
        val tg = src("java/com/zhaoxi/app/ui/screens/TownGame.kt")
        assertFalse(tg.contains("townStarshipOpen"))
        assertFalse(tg.contains("小屏仅移动：点哪里走到哪里"))
        assertTrue(tg.contains("TownTapPolicy.smallScreenTapShouldWalk(landscape)") && tg.contains("state.walkTo(target.first, target.second)"))
        assertFalse(tg.contains("canCanvasTapInteract(landscape)) return@detectTapGestures"))
    }

    // 6) 晶石按时长染色（不受纯度/文字影响）、色带中位右移、后段紫色区分明显
    @Test
    fun crystalStrictlyDurationDyedAndBandBetterSeparated() {
        for (m in listOf(15, 20, 25, 40, 60, 90, 120, 180, 240, 300)) {
            val expectedHue = AttentionResonance.crystalHueForMinutes(m)
            for (p in FocusPurity.entries) {
                val s = AttentionResonance.buildShard(99L, 1000L, m, m, p, 3, 2, "不同锚点文本", "", listOf("杂念"))!!
                assertEquals("晶石色相必须严格等于时长色相 m=$m", expectedHue, s.hue, 0.001f)
            }
        }

        // 中位第 5 档中心位置（旧版按分钟线性权重只有 17.5%，新版右移到 50% 之后但仍给后段留足宽度）
        val ws = AttentionResonance.crystalBandWeights
        assertEquals(9, ws.size)
        assertEquals(100f, ws.sum(), 0.01f)
        val prior = ws.take(4).sum()
        val midCenter = (prior + ws[4] / 2f) / ws.sum()
        assertTrue("中位色位置需明显右移并略过中点: $midCenter", midCenter in 0.50f..0.58f)

        // 指示圆点位置必须落在该分钟所属档的分段区间内
        for (m in 1..300 step 3) {
            val idx = AttentionResonance.crystalTierIndexForMinutes(m)
            val left = ws.take(idx).sum() / ws.sum()
            val right = ws.take(idx + 1).sum() / ws.sum()
            val f = AttentionResonance.bandIndicatorFraction(m)
            assertTrue("m=$m 指示点 $f 必须在区间 [$left,$right] 内", f >= left - 1e-5f && f <= right + 1e-5f)
        }

        // 所有相邻档 RGB 距离都要拉开（特别是后段紫系，靠色相+饱和度+明度差异）
        for (i in 0 until 8) {
            val a = AttentionResonance.tierSwatchHsvForIndex(i)
            val b = AttentionResonance.tierSwatchHsvForIndex(i + 1)
            val ra = hsvToRgb(a.first, a.second, a.third)
            val rb = hsvToRgb(b.first, b.second, b.third)
            val dist = kotlin.math.sqrt((0 until 3).map { val d = ra[it] - rb[it]; (d * d).toDouble() }.sum())
            assertTrue("相邻档 $i 与 ${i + 1} 色差应明显: dist=$dist", dist > 32.0)
        }
    }

    // 7) 晶石每天磨损，约 7 天消失；读取旧晶石按时长重染
    @Test
    fun crystalDailyWearAndDisappearsAroundSevenDays() {
        val e0 = 1_800_000_000_000L
        val day = CrystalWearPolicy.DAY_MS
        assertFalse(CrystalWearPolicy.isExpired(e0, e0 + 6 * day + 23 * 3600_000L))
        assertTrue("满 7 天必须消散", CrystalWearPolicy.isExpired(e0, e0 + 7 * day))
        assertEquals(7, CrystalWearPolicy.remainingDays(e0, e0 + 1000L))

        var prevAlpha = 2f
        var prevCrack = -1
        for (d in 0..7) {
            val now = e0 + d * day
            val w = CrystalWearPolicy.wearFraction(e0, now)
            val a = CrystalWearPolicy.alphaFactor(w)
            assertTrue("透明度应随天数单调递减", a <= prevAlpha)
            prevAlpha = a
            val c = CrystalWearPolicy.crackCount(w)
            assertTrue("裂纹数随天数不减", c >= prevCrack)
            prevCrack = c
        }
        assertEquals(0, CrystalWearPolicy.crackCount(0f))

        val fresh = AttentionResonance.buildShard(1L, e0, 25, 25, FocusPurity.DEEP, 0, 0, "A", "", emptyList())!!
        val wrongHue = fresh.copy(hue = 20f) // 模拟历史数据被纯度偏移染错色
        val expiredShard = fresh.copy(id = "old", epochMs = e0 - 8 * day)
        val vis = CrystalWearPolicy.visibleShards(listOf(wrongHue.encode(), expiredShard.encode()), e0 + day)
        assertEquals("过期 8 天的晶石应消失", 1, vis.size)
        assertEquals(AttentionResonance.crystalHueForMinutes(25), vis[0].hue, 0.001f)
    }

    // 8) 日历删除双模式：仅 App 删不再读写 vs 手机日历和 App 都删
    @Test
    fun calendarDeleteTwoModesDistinctAndProtected() {
        val task = TaskItem(id = "dc_12", title = "项目组例会", type = TaskType.TASK, date = "2027-01-05", time = "15:00", source = "device_calendar")
        val startMs = 1_800_000_000_000L
        val candidates = listOf(
            CalEventLite(101L, "项目组例会", startMs),                 // 映射自身事件
            CalEventLite(102L, "项目组例会", startMs + 60_000L),       // 同标题 1 分钟内
            CalEventLite(103L, "项目组例会", startMs + 15 * 60_000L),  // 同标题但时间差太远
            CalEventLite(104L, "别的会议", startMs),                   // 同时刻不同标题
            CalEventLite(105L, "项目组例会", startMs + 30_000L)        // 属于其它任务受保护
        )
        val ids = TaskDeletePolicy.matchingSystemEventIds(candidates, task, startMs, 101L, setOf(105L))
        assertEquals(setOf(101L, 102L), ids)

        assertEquals("仅从 App 删除（不再读写）", TaskDeletePolicy.optionTitle(TaskDeleteMode.APP_ONLY_KEEP_CALENDAR))
        assertTrue(TaskDeletePolicy.optionDetail(TaskDeleteMode.APP_ONLY_KEEP_CALENDAR).contains("不再被同步拉回"))
        assertEquals("手机日历和 App 都删除", TaskDeletePolicy.optionTitle(TaskDeleteMode.BOTH_APP_AND_CALENDAR))

        val calSync = src("java/com/zhaoxi/app/sync/CalendarSync.kt")
        assertTrue(calSync.contains("unlinkKeepSystemEvent") && calSync.contains("unlinkedEventIds"))
        val zstate = src("java/com/zhaoxi/app/state/ZhaoxiState.kt")
        assertTrue(zstate.contains("deleteTaskAppOnlyNoResync") && zstate.contains("completeBothDeletedInApp"))
        val tc = src("java/com/zhaoxi/app/ui/components/TaskComponents.kt")
        assertTrue(tc.contains("TaskDeleteMode.values()") && tc.contains("deleteChoiceOpen"))
    }

    // 9) 折叠面板记忆收起状态；专注 section 每次进默认小镇
    @Test
    fun todayCollapsibleRemembersStateAndFocusDefaultsToTown() {
        val today = src("java/com/zhaoxi/app/ui/screens/TodayScreen.kt")
        assertTrue(today.contains("highlight_open_key") && today.contains("manualOpenKey.takeIf"))
        assertFalse("不再默认展开最近一项", today.contains("manualOpenKey ?: nearestKey"))

        val rhythm = src("java/com/zhaoxi/app/ui/screens/RhythmScreen.kt")
        assertTrue(rhythm.contains("var focusMode by remember { mutableStateOf(\"town\") }"))
        assertFalse(rhythm.contains("mutableStateOf((focusUiPrefs.getString(\"mode_v2\""))
        assertFalse(rhythm.contains("putString(\"mode_v2\""))
    }

    // 10) 开源与支持三按钮只提示敬请期待；包内源码无对应密文、无解密跳转实现
    @Test
    fun openSourceSupportNoJumpNoTokensNoDecryptableSupportUrlsInApkSource() {
        val main = src("java/com/zhaoxi/app/MainActivity.kt")
        assertTrue(main.contains("onOpenRepo = { banner = \"敬请期待\" }"))
        assertTrue(main.contains("onOpenReleases = { banner = \"敬请期待\" }"))
        assertTrue(main.contains("onOpenSponsor = { banner = \"敬请期待\" }"))
        assertFalse(main.contains("releasesUrl") || main.contains("repoUrl") || main.contains("sponsorUrl"))

        val vault = src("java/com/zhaoxi/app/util/LinkResolver.kt")
        for (removed in listOf("A2", "A3", "A4", "B3", "E1", "E2", "F1")) {
            assertFalse("VaultTokens.$removed 密文必须删除", vault.contains("const val $removed "))
        }
        assertFalse(vault.contains("song" + "yuanhong", ignoreCase = true))
        assertFalse(vault.contains("https://github.com/"))

        for (f in allMainKt()) {
            val txt = f.readText(Charsets.UTF_8)
            assertFalse("主源码残留 ExternalEntrySwitch 引用: ${f.name}", txt.contains("ExternalEntrySwitch"))
            for (badToken in listOf("VaultTokens.A2", "VaultTokens.A3", "VaultTokens.A4")) {
                assertFalse("残留已删个人链接密文引用 ${f.name}: $badToken", txt.contains(badToken))
            }
        }
        val star = src("java/com/zhaoxi/app/ui/screens/StarSupportCard.kt")
        assertFalse(star.contains("Intent(") || star.contains("http://") || star.contains("https://"))
    }

    // 11) MCP 云端中转：无默认地址、无默认 sharecode，只用户填写才显示生效，且敏感参数掩码不外露
    @Test
    fun mcpCloudRelayEmptyByDefaultAndSecretsMaskedWithoutExposure() {
        val mcp = src("java/com/zhaoxi/app/sync/McpSync.kt")
        assertFalse("不得保留预置云端 MCP 域名常量", mcp.contains("zhaoxi-mcp.app.workbuddy.host") || mcp.contains("DEFAULT_URL"))
        assertTrue(mcp.contains("user_configured") && mcp.contains("hasCustomUrl(ctx)"))
        val ps = src("java/com/zhaoxi/app/ui/screens/ProfileScreen.kt")
        assertTrue(ps.contains("McpPrivacyLogic.buildQuerySecretMask"))
        assertFalse(ps.contains("默认开启回前台与 60 秒同步"))

        val secretTokenValue = "tok" + "enPlain777"
        val raw = "https://relay.example.org/mcp?sharecode=AbCdEf123456&x=1&token=" + secretTokenValue + "#frag"
        val m = McpPrivacyLogic.buildQuerySecretMask(raw)
        assertFalse(m.masked.contains("AbCdEf123456") || m.masked.contains(secretTokenValue))
        assertTrue(m.masked.contains("sharecode=${McpPrivacyLogic.MASK_TOKEN}&x=1"))
        assertTrue(m.masked.contains("token=${McpPrivacyLogic.MASK_TOKEN}#frag"))
        assertEquals(raw.length + 1, m.originalToMasked.size)
        assertEquals(m.masked.length + 1, m.maskedToOriginal.size)
        assertEquals(0, m.originalToMasked[0])
        assertEquals(m.masked.length, m.originalToMasked[raw.length])
        for (i in 1 until m.originalToMasked.size) assertTrue(m.originalToMasked[i] >= m.originalToMasked[i - 1])
        for (i in 1 until m.maskedToOriginal.size) assertTrue(m.maskedToOriginal[i] >= m.maskedToOriginal[i - 1])
        assertTrue(m.maskedToOriginal.all { it in 0..raw.length })

        val plain = McpPrivacyLogic.buildQuerySecretMask("https://relay.example.org/mcp")
        assertEquals("https://relay.example.org/mcp", plain.masked)
        val err = McpPrivacyLogic.redactForLogOrMessage("拉取失败 url=https://x.com/mcp?sharecode=SecretXYZ 超时")
        assertFalse(err.contains("SecretXYZ"))
    }


    // 12) 免费体验 1 分钟模式不收费；正式乘坐需工分+60分钟专注时长、工分去像素小镇赚
    @Test
    fun freeTrialOneMinuteIsFreeButFormalRideRequiresCoinsAndFocus() {
        val freeQ = com.zhaoxi.app.rocket.RocketFlightLogic.quoteRide(
            AstroCatalog.defaultSeatForRocket("liuying"), AstroCatalog.rocketModel("liuying"),
            userCoins = 0, totalFocusMinutes = 0, inviteCredits = 0, freeTrial = true, durationMin = 1
        )
        assertTrue(freeQ.canIssue && freeQ.depositCoins == 0)

        val pre = com.zhaoxi.app.rocket.RocketFlightLogic.quoteRide(
            AstroCatalog.defaultSeatForRocket("chixiao"), AstroCatalog.rocketModel("chixiao"),
            userCoins = 10_000, totalFocusMinutes = 59, inviteCredits = 0
        )
        assertFalse("累计专注差 1 分钟未满 60 时正式票不可出", pre.canIssue)
        val poor = com.zhaoxi.app.rocket.RocketFlightLogic.quoteRide(
            AstroCatalog.defaultSeatForRocket("chixiao"), AstroCatalog.rocketModel("chixiao"),
            userCoins = 1, totalFocusMinutes = 90, inviteCredits = 0
        )
        assertFalse(poor.canIssue)
        assertTrue(poor.explainZh.contains("像素小镇"))

        assertTrue(com.zhaoxi.app.rocket.RocketFlightLogic.FREE_TRIAL_NO_CHARGE_ZH.contains("不收费") && com.zhaoxi.app.rocket.RocketFlightLogic.FREE_TRIAL_NO_CHARGE_ZH.contains("0 押金"))
        assertTrue(com.zhaoxi.app.rocket.RocketFlightLogic.FORMAL_RIDE_CONDITIONS_ZH.contains("像素小镇") && com.zhaoxi.app.rocket.RocketFlightLogic.FORMAL_RIDE_CONDITIONS_ZH.contains("60 分钟"))
        val preSrc = src("java/com/zhaoxi/app/ui/screens/StarshipPreFlightViews.kt")
        assertTrue(preSrc.contains("FREE_TRIAL_NO_CHARGE_ZH") && preSrc.contains("FORMAL_RIDE_CONDITIONS_ZH"))
    }

    // 13) 更新下载两种直白方法 + moretools 节点解析 + 慢速自动换通道
    @Test
    fun twoPlainDownloadMethodsAndMoreToolsNodesAndSlowSwitch() {
        val html = """<div><span class="min-w-0 break-all font-mono text-sm text-foreground">https://gh-proxy.net/</span>
            <span class="font-mono">https://github.cnxiaobai.com/</span><span class="font-mono">https://gh-proxy.net/</span>
            <span class="other">https://should-not-pick.example.com/</span></div>"""
        assertEquals(listOf("gh-proxy.net", "github.cnxiaobai.com"), com.zhaoxi.app.update.ReleaseMirrorAccelerator.parseMoreToolsNodeHosts(html))
        assertEquals("cdn.gh-proxy.com", com.zhaoxi.app.update.ReleaseMirrorAccelerator.DEFAULT_NODE_HOSTS.first())

        val gh = "https://github.com/example/proj/releases/download/v1/app.apk"
        val rma = com.zhaoxi.app.update.ReleaseMirrorAccelerator
        val acc = rma.candidateUrls(rma.CHANNEL_MIRROR_FIRST, gh, listOf("cdn.gh-proxy.com", "gh-proxy.net"))
        assertTrue(acc.first().first == "加速换通道" && acc.first().second == "https://cdn.gh-proxy.com/$gh")
        assertEquals("直连", acc.last().first) // 加速全失败最后兜底直连
        assertTrue(acc.none { it.first.contains("akams") || it.first.contains("moretools") })
        val dir = rma.candidateUrls(rma.CHANNEL_DIRECT_ONLY, gh, listOf("cdn.gh-proxy.com"))
        assertEquals(listOf("直连" to gh), dir)

        // 慢速判定：前 5 秒观察期与接近收尾不切换；连续低于 120KB/s 且剩余多时必须换
        assertFalse(rma.shouldSwitchChannelForSlowness(10_000.0, 4_000L, 5_000_000L))
        assertTrue(rma.shouldSwitchChannelForSlowness(18_000.0, 5_000L, 20_000_000L))
        assertFalse(rma.shouldSwitchChannelForSlowness(250_000.0, 5_000L, 20_000_000L))
        assertFalse(rma.shouldSwitchChannelForSlowness(18_000.0, 5_000L, 100_000L))

        val us = src("java/com/zhaoxi/app/ui/screens/UpdateSheet.kt")
        assertTrue(us.contains("加速换通道下载") && us.contains("直连官方下载"))
        assertFalse(us.contains("优先 akams 加速"))
    }

    private fun hsvToRgb(h: Float, s: Float, v: Float): IntArray {
        val c = v * s
        val hp = ((h % 360f) + 360f) % 360f / 60f
        val x = c * (1f - kotlin.math.abs(hp % 2f - 1f))
        val m = v - c
        val (r1, g1, b1) = when {
            hp < 1f -> Triple(c, x, 0f)
            hp < 2f -> Triple(x, c, 0f)
            hp < 3f -> Triple(0f, c, x)
            hp < 4f -> Triple(0f, x, c)
            hp < 5f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        return intArrayOf(((r1 + m) * 255).toInt(), ((g1 + m) * 255).toInt(), ((b1 + m) * 255).toInt())
    }
}
