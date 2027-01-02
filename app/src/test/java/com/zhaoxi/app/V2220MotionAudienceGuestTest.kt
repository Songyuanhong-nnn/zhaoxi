package com.zhaoxi.app

import com.zhaoxi.app.data.AudienceCatalog
import com.zhaoxi.app.data.AudienceMode
import com.zhaoxi.app.data.HomeLayout
import com.zhaoxi.app.sync.GuestPolicy
import com.zhaoxi.app.ui.theme.MotionSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.UUID

/** v2.22.0 第二轮：全局切换/文字/弹窗动画、华为今日目标溢出、人群与老年界面、体验账号、官网下载 404。 */
class V2220MotionAudienceGuestTest {

    private fun read(rel: String): String {
        val candidates = listOf(File(rel), File("app/$rel"), File("../$rel"), File("app/../$rel"))
        val f = candidates.firstOrNull { it.exists() } ?: error("file not found: $rel")
        return f.readText(Charsets.UTF_8)
    }

    @Test
    fun motionCurvesAreBoundedSmoothAndSupportOvershoot() {
        assertEquals(1.0f, MotionSpec.screenAlpha(1f), 0.0001f)
        assertEquals(0.3f, MotionSpec.screenAlpha(0f), 0.0001f)
        assertEquals(0.3f, MotionSpec.screenAlpha(-0.5f), 0.0001f)
        assertEquals(1.0f, MotionSpec.screenAlpha(1.5f), 0.0001f)
        assertEquals(1.0f, MotionSpec.screenScale(1f), 0.0001f)
        assertEquals(0f, MotionSpec.screenSlideFactor(1f), 0.0001f)
        assertEquals(1f, MotionSpec.screenSlideFactor(0f), 0.0001f)
        // 历史兼容数学曲线保留；AppText 已不再挂载任何文字弹跳动画
        assertTrue(MotionSpec.textPopScale(1.12f) > 1f)
        assertEquals(1.0f, MotionSpec.textPopScale(1f), 0.0001f)
        assertTrue(MotionSpec.directionalOffsetPx(1000, true, 0f) > MotionSpec.directionalOffsetPx(1000, true, 0.5f))
        assertTrue(MotionSpec.directionalOffsetPx(1000, false, 0f) < 0f)
    }

    @Test
    fun audienceCatalogCoversWidePersonasWithCompleteElderlyMode() {
        val ids = AudienceCatalog.all.map { it.id }.toSet()
        assertTrue(AudienceCatalog.all.size >= 5)
        assertTrue(ids.containsAll(setOf(AudienceMode.STANDARD, AudienceMode.ELDERLY, AudienceMode.STUDENT, AudienceMode.WORKER, AudienceMode.TEEN)))
        val validModuleKeys = HomeLayout.SPECS.map { it.key }.toSet()
        for (spec in AudienceCatalog.all) {
            assertTrue("unknown home module in ${spec.id}", validModuleKeys.containsAll(spec.homeModules))
            assertTrue(spec.homeModules.isNotEmpty())
            assertTrue(spec.fontFactor in 0.9f..1.5f)
            assertTrue(spec.title.isNotBlank() && spec.highlights.isNotBlank())
        }
        val elder = AudienceCatalog.find(AudienceMode.ELDERLY)
        assertTrue(elder.fontFactor >= 1.3f)
        assertTrue(elder.homeModules.contains("agenda"))
        assertFalse("老人首页不应放信息流推荐", HomeLayout.DAILY_FEED in elder.homeModules)
        assertFalse("老人首页不应放复杂折叠生活英语", HomeLayout.LIFE_ENGLISH in elder.homeModules)
        assertEquals(AudienceMode.STANDARD, AudienceCatalog.normalize("nonexistent"))
        assertTrue(AudienceCatalog.isElderly(AudienceMode.ELDERLY))
        assertFalse(AudienceCatalog.isElderly(AudienceMode.STUDENT))
    }

    @Test
    fun guestPolicyRestrictsCloudButKeepsLocalAndLanFeatures() {
        assertTrue(GuestPolicy.isGuest(false))
        assertFalse(GuestPolicy.isGuest(true))
        val code = GuestPolicy.guestCodeFromUuid(UUID.fromString("123e4567-e89b-12d3-a456-426614174000"))
        assertEquals("ZX-123E4567", code)
        val restricted = GuestPolicy.restrictedFeatures.joinToString(" ") { it.first + it.second }
        assertTrue(restricted.contains("排行榜"))
        assertTrue(restricted.contains("同步"))
        assertTrue(restricted.contains("AI"))
        assertTrue(restricted.contains("同服"))
        val allowed = GuestPolicy.allowedFeatures.joinToString(" ")
        assertTrue(allowed.contains("本地日程"))
        assertTrue(allowed.contains("自有 AI API Key"))
        assertTrue(allowed.contains("局域网"))
    }

    @Test
    fun huaweiTodayGoalCardHasNoFourBigCharOverflowAndWeatherRowIsWeighted() {
        val today = read("src/main/java/com/zhaoxi/app/ui/screens/TodayScreen.kt")
        assertFalse("不再把「今日目标」四字放进 22sp 大数字位", today.contains("if (totalToday == 0) \"今日目标\" else \"\$percent%\""))
        assertFalse("目标卡不再使用 softWrap=false + Clip 导致画出框外", today.contains("maxLines = 1, softWrap = false, overflow = TextOverflow.Clip"))
        assertTrue(today.contains("Column(Modifier.weight(1.15f))"))
        assertTrue(today.contains("Box(Modifier.size(if (elderlyUi) 40.dp else 44.dp)"))
        assertTrue(today.contains("Modifier.heightIn(min = if (elderlyUi) 44.dp else 36.dp).widthIn("))
        assertTrue("保留合并签到进度测试锚点注释", today.contains("签到与今日进度直接合并进天气卡底部横条"))
    }

    @Test
    fun animationsWiredForTabsSectionsTextAndDialogs() {
        val ma = read("src/main/java/com/zhaoxi/app/MainActivity.kt")
        assertTrue(ma.contains(".sectionTransition(tab)"))
        assertTrue(ma.contains("AudienceStore.load(appContext)"))
        assertTrue(ma.contains("visible = showPermissionCheck"))
        val rhythm = read("src/main/java/com/zhaoxi/app/ui/screens/RhythmScreen.kt")
        assertTrue(rhythm.contains(".sectionTransition(focusMode,") || rhythm.contains(".sectionTransition(focusMode)"))
        val course = read("src/main/java/com/zhaoxi/app/ui/screens/CourseScreen.kt")
        assertTrue(course.contains(".sectionTransition(tab)"))
        val cal = read("src/main/java/com/zhaoxi/app/ui/screens/CalendarScreen.kt")
        assertTrue(cal.contains("slideInHorizontally(tween(270))"))
        val appText = read("src/main/java/com/zhaoxi/app/ui/components/AppText.kt")
        assertFalse("文字变化严禁再挂 textPopOnChange 弹簧缩放/淡入动画", appText.contains("textPopOnChange") || appText.contains("Animatable"))
        val enterXml = read("src/main/res/anim/zx_dialog_enter.xml")
        val exitXml = read("src/main/res/anim/zx_dialog_exit.xml")
        assertTrue(enterXml.contains("<scale") && enterXml.contains("<alpha"))
        assertTrue(exitXml.contains("<scale") && exitXml.contains("<alpha"))
        val v31 = read("src/main/res/values-v31/themes.xml")
        assertTrue("Android 12+ v31 主题必须声明 dialogTheme 才能让 AlertDialog 走缩放窗口动画", v31.contains("ZhaoxiAlertDialogTheme"))
        val baseThemes = read("src/main/res/values/themes.xml")
        assertTrue(baseThemes.contains("android:windowBackground\">@android:color/transparent"))
    }

    @Test
    fun elderlyAndAudienceUiHooksAreWired() {
        val profile = read("src/main/java/com/zhaoxi/app/ui/screens/ProfileScreen.kt")
        assertTrue(profile.contains("使用人群与界面"))
        assertTrue(profile.contains("AudienceCatalog.all.forEach"))
        assertTrue(profile.contains("1.45f to \"特大\""))
        val tc = read("src/main/java/com/zhaoxi/app/ui/components/TaskComponents.kt")
        val cardSeg = tc.substring(tc.indexOf("fun TaskCard("), tc.indexOf("fun TaskDetailSheet("))
        assertTrue(cardSeg.contains("elderlyCard"))
        assertTrue(cardSeg.contains("if (task.isProcessItem) {"))
        val theme = read("src/main/java/com/zhaoxi/app/ui/theme/Theme.kt")
        assertTrue(theme.contains("AudienceStore.isElderly"))
        val storeSrc = read("src/main/java/com/zhaoxi/app/data/AudienceMode.kt")
        assertTrue(storeSrc.contains("UiFontScale.set(ctx, spec.fontFactor)"))
        assertTrue(storeSrc.contains("HomeLayoutStore.save(ctx, spec.homeModules)"))
    }

    @Test
    fun guestAccountIdentityAndRestrictionsAreWired() {
        val cloud = read("src/main/java/com/zhaoxi/app/ui/screens/CloudScreen.kt")
        assertTrue(cloud.contains("当前为体验账号（本地模式）"))
        assertTrue(cloud.contains("GuestAccount.guestCode(ctx)"))
        assertTrue(cloud.contains("以体验账号继续（云端功能受限"))
        assertTrue(cloud.contains("requirePrivacyThen {"))
        val profile = read("src/main/java/com/zhaoxi/app/ui/screens/ProfileScreen.kt")
        assertTrue(profile.contains("体验账号 · 未登录云端"))
        val sync = read("src/main/java/com/zhaoxi/app/sync/CloudSyncExtras.kt")
        assertTrue(sync.contains("体验账号，云端同步受限"))
        val hub = read("src/main/java/com/zhaoxi/app/ui/screens/SharedTownHubDialog.kt")
        assertTrue(hub.contains("体验账号"))
        val capture = read("src/main/java/com/zhaoxi/app/ui/screens/CaptureScreen.kt")
        assertTrue(capture.contains("体验账号：云端免费 AI 额度需登录解锁"))
    }

    @Test
    fun trainAndFlightCluesAreNormalizedToProcessInConfirmPreview() {
        val today = java.time.LocalDate.of(2026, 12, 31)
        val g = com.zhaoxi.app.clue.ScheduleClue.parseBest(
            "【12306】您预订的 2027-01-01 G123次列车已出票成功，14:30 从南京南站发车至上海虹桥站，请提前到站检票。", today
        )
        assertTrue(g != null)
        assertTrue("高铁票线索应为进程", g!!.isProcessItem)
        assertEquals(com.zhaoxi.app.data.TaskType.TRIP, g.type)
        val en = com.zhaoxi.app.data.ProcessSchedule.endShortLabel(g)
        assertEquals("16:30", en)
        val f = com.zhaoxi.app.clue.ScheduleClue.parseBest("Flight Booking confirmation: CA1831 on Jan 2 at 09:20, Shanghai to Beijing.", today)
        assertTrue(f != null && f!!.isProcessItem)
        val t = read("src/main/java/com/zhaoxi/app/ui/screens/ClueConfirmDialog.kt")
        assertTrue(t.contains("if (t.isProcessItem) \"进程\" else t.type.label"))
        assertTrue(t.contains("ProcessSchedule.normalizeItem"))
        assertTrue(t.contains("到点自动结束"))
    }

    @Test
    fun officialSiteDownloadLinksNeverPointToKnown404Assets() {
        val index = read("docs/index.html")
        assertFalse(index.contains("v2.15.2/zhaoxi-v2.15.0.apk"))
        assertFalse(index.contains("releases/latest/download/"))
        assertTrue(index.contains("data-zx-dl=\"apk\""))
        assertTrue(index.contains("download-links.js"))

        val webInstall = read("docs/webapp/install.html")
        assertFalse(webInstall.contains("zhaoxi-v2.7.2"))
        assertFalse(webInstall.contains("zhaoxi-pc-v2.7.2"))
        assertFalse(webInstall.contains("releases/latest/download/"))
        assertTrue(webInstall.contains("download-links.js"))

        val apple = read("docs/apple.html")
        assertTrue(apple.contains("data-zx-dl=\"apk\""))
        assertFalse(apple.contains("（v2.21.0）"))

        val legacyInstall = read("docs/install.html")
        assertFalse("install.html 不能再无条件把安卓用户跳去苹果页", legacyInstall.contains("url=./apple.html"))

        val rootJs = File("docs/download-links.js")
        val rootJsFile = if (rootJs.exists()) rootJs else File("../docs/download-links.js")
        val webJsFile = File(rootJsFile.parentFile, "webapp/download-links.js")
        assertTrue(rootJsFile.readBytes().contentEquals(webJsFile.readBytes()))
        val js = rootJsFile.readText(Charsets.UTF_8)
        assertFalse("官网脚本不得把 browser_download_url 直接写入 href 引导去 GitHub", js.contains("browser_download_url"))
        assertTrue(js.contains("application/octet-stream") && js.contains("createObjectURL"))
        assertFalse("脚本绝不拼 latest/download 硬编码资产名", js.contains("releases/latest/download/"))

        val webappJs = read("docs/webapp/download-links.js")
        assertTrue(webappJs.contains("ZhaoxiDownloadLinks"))
    }
}
