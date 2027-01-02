package com.zhaoxi.app

import com.zhaoxi.app.update.BackgroundUpdateScheduler
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class V2281BackgroundUpdateTest {

    private fun mainSrc(rel: String) = File("src/main/java/com/zhaoxi/app/$rel").readText().replace("\r\n", "\n")

    @Test
    fun autoCheckDueRulesRespectEnableAndMinGap() {
        val now = 100_000_000L
        val gap = BackgroundUpdateScheduler.MIN_AUTO_GAP_MS
        assertFalse("关闭时不得自动检查", BackgroundUpdateScheduler.isAutoCheckDue(false, 0L, now, gap))
        assertTrue("首次从未检查过时开启应执行", BackgroundUpdateScheduler.isAutoCheckDue(true, 0L, now, gap))
        assertTrue("时钟回拨异常应允许重试", BackgroundUpdateScheduler.isAutoCheckDue(true, now + 10_000L, now, gap))
        assertFalse("间隔内不得重复打接口", BackgroundUpdateScheduler.isAutoCheckDue(true, now - (gap - 1), now, gap))
        assertTrue("满间隔后应允许再次自动检查", BackgroundUpdateScheduler.isAutoCheckDue(true, now - gap, now, gap))
        assertTrue(BackgroundUpdateScheduler.PERIOD_MS == 24L * 60L * 60L * 1000L)
    }

    @Test
    fun jobServiceRegisteredAndConstraintsProperInSource() {
        val manifest = File("src/main/AndroidManifest.xml").readText()
        assertTrue(manifest.contains(".update.BackgroundUpdateJobService"))
        assertTrue(manifest.contains("android.permission.BIND_JOB_SERVICE"))
        // 复用已有 REQUEST_INSTALL_PACKAGES 权限与 RECEIVE_BOOT_COMPLETED 权限支撑安装通知和持久 Job
        assertTrue(manifest.contains("android.permission.REQUEST_INSTALL_PACKAGES"))

        val js = mainSrc("update/BackgroundUpdateScheduler.kt")
        assertTrue(js.contains("NETWORK_TYPE_UNMETERED"))   // 仅 Wi-Fi / 非计量网络，不偷跑流量
        assertTrue(js.contains("setPeriodic(PERIOD_MS)"))
        assertTrue(js.contains("setPersisted(true)"))
        assertTrue(js.contains("FLAG_IMMUTABLE") && js.contains("FileProvider.getUriForFile"))
        assertTrue(js.contains("UpdateChecker.downloadApk(appCtx, rel)"))
        assertTrue(js.contains("zhaoxi_app_updates"))

        val svc = mainSrc("update/BackgroundUpdateJobService.kt")
        assertTrue(svc.contains("jobFinished(params") && svc.contains("onStopJob"))

        val boot = mainSrc("notify/Reminder.kt")
        assertTrue(boot.contains("BackgroundUpdateScheduler.ensureScheduled(context)"))
        val ma = File("src/main/java/com/zhaoxi/app/MainActivity.kt").readText()
        assertTrue(ma.contains("BackgroundUpdateScheduler.ensureScheduled(context)"))
    }

    @Test
    fun settingsScreenExposesBackgroundUpdateSwitch() {
        val prof = mainSrc("ui/screens/ProfileScreen.kt")
        assertTrue(prof.contains("title = \"后台自动更新\""))
        assertTrue(prof.contains("BackgroundUpdateScheduler.setEnabled(context, on)"))
        assertTrue(prof.contains("BackgroundUpdateScheduler.installApk") || prof.contains("UpdateChecker.installApk(context, f)"))
        assertTrue(prof.contains("\"v2.29.0\" to"))
        val gradle = File("build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 321") && gradle.contains("versionName = \"2.29.0\""))
    }
}
