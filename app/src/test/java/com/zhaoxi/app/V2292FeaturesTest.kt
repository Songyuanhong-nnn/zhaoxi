package com.zhaoxi.app

import com.zhaoxi.app.data.CalEventLite
import com.zhaoxi.app.data.TaskDeletePolicy
import com.zhaoxi.app.data.TaskItem
import com.zhaoxi.app.data.TaskType
import com.zhaoxi.app.sync.CoinSyncPolicy
import com.zhaoxi.app.update.PackageHandoffLogic
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneId

class V2292FeaturesTest {

    private fun src(path: String): String = File(path).readText(Charsets.UTF_8)

    private fun sampleTask(title: String = "实验复盘", date: String = "2027-01-05", time: String? = "14:00", id: String = "t1", source: String = "manual") =
        TaskItem(id = id, title = title, type = TaskType.TASK, date = date, time = time, source = source)

    private fun ms(date: String, hhmm: String): Long =
        LocalDateTime.of(java.time.LocalDate.parse(date), java.time.LocalTime.parse(hhmm)).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    @Test
    fun officialCertConstantAndErrorKindsAreExact() {
        assertEquals(64, PackageHandoffLogic.OFFICIAL_CERT_SHA256.length)
        assertTrue(PackageHandoffLogic.OFFICIAL_CERT_SHA256.all { it.isDigit() || it in 'a'..'f' })
        assertTrue(PackageHandoffLogic.isOfficialCertHex(PackageHandoffLogic.OFFICIAL_CERT_SHA256))
        // 安装包证书读取失败不能误报「非同一签名包」
        val unreadable = PackageHandoffLogic.certCheckError("", PackageHandoffLogic.OFFICIAL_CERT_SHA256, requireOfficialLocal = true)
        assertNotNull(unreadable)
        assertTrue(unreadable!!.contains("证书信息读取失败"))
        assertFalse(unreadable.contains("与本机不一致"))
        // 本机不是官方包时给出明确提示
        val nonOfficialLocal = PackageHandoffLogic.certCheckError("a".repeat(64), "b".repeat(64), requireOfficialLocal = true)
        assertNotNull(nonOfficialLocal)
        assertTrue(nonOfficialLocal!!.contains("本机安装的不是官方正式签名包"))
        // 双方都是官方包通过
        assertNull(PackageHandoffLogic.certCheckError(PackageHandoffLogic.OFFICIAL_CERT_SHA256, PackageHandoffLogic.OFFICIAL_CERT_SHA256, requireOfficialLocal = true))
        // 本机官方、对端包不同证书拒绝
        val mismatch = PackageHandoffLogic.certCheckError("f".repeat(64), PackageHandoffLogic.OFFICIAL_CERT_SHA256, requireOfficialLocal = true)
        assertNotNull(mismatch)
        assertTrue(mismatch!!.contains("与本机不一致"))
    }

    @Test
    fun releaseNeverFallsBackToDebugAndTempApkSuffixIsApk() {
        val gradle = src("build.gradle.kts")
        assertFalse(gradle.contains("else signingConfigs.getByName(\"debug\")"))
        assertTrue(gradle.contains("enableV2Signing = true") && gradle.contains("enableV3Signing = true"))
        assertTrue("密钥库检查必须在 packageRelease doFirst 而非 buildTypes 配置块，防 CI assembleDebug 配置期抛错", gradle.contains("tasks.matching { it.name == \"packageRelease\" }") && gradle.contains("doFirst") && gradle.contains("if (!hasReleaseKeystore) throw GradleException("))
        assertTrue(gradle.contains("versionCode = 323") && gradle.contains("versionName = \"2.29.2\""))
        val eng = src("src/main/java/com/zhaoxi/app/update/PackageHandoffEngine.kt")
        val upd = src("src/main/java/com/zhaoxi/app/update/UpdateManager.kt")
        assertFalse(eng.contains(".apk.part") || upd.contains(".apk.part"))
        assertTrue(eng.contains("extractCertFromPackageInfo") && eng.contains("localCertForPull"))
    }

    @Test
    fun starshipIsCabinOnlyAndOutlineSilhouetteRemoved() {
        val panel = src("src/main/java/com/zhaoxi/app/ui/screens/StarshipFocusPanel.kt")
        val voy = src("src/main/java/com/zhaoxi/app/ui/screens/StarshipVoyageView.kt")
        val stage = panel.substring(panel.indexOf("private fun StageInFlightView"), panel.indexOf("private fun dispTelNow"))
        assertTrue(stage.contains("externalView = false"))
        assertFalse(stage.contains("externalView by") || stage.contains("舱外跟拍"))
        assertFalse(voy.contains("val outline = Path()") || voy.contains("ocX"))
    }

    @Test
    fun coinSyncUnifiesWalletAndLeaderboardAndAllCloudSync3h() {
        assertEquals(10_800_000L, CoinSyncPolicy.SYNC_INTERVAL_MS)
        val t0 = 1_000_000_000L
        assertTrue(CoinSyncPolicy.canDoFullManualSync(t0 + 3 * 3600_000L, t0))
        assertFalse(CoinSyncPolicy.canDoFullManualSync(t0 + 2 * 3600_000L + 59 * 60_000L, t0))
        assertEquals(520, CoinSyncPolicy.mergeWalletCandidates(300, 520, 410))
        assertEquals(600, CoinSyncPolicy.mergeWalletCandidates(300, 410, 600, 220))

        val extras = src("src/main/java/com/zhaoxi/app/sync/CloudSyncExtras.kt")
        val entry = extras.substring(extras.indexOf("suspend fun manualSyncEntry("), extras.indexOf("suspend fun pushProfileThrottled("))
        assertTrue(entry.contains("if (!canRunCloudSyncNow(ctx))"))
        assertFalse("冷却中不得再偷跑 reconcileCoinsOnly 网络请求", entry.contains("reconcileCoinsOnly(ctx, state) ?: beforeLocal"))
        assertTrue(extras.contains("fun pushProfileThrottled("))
        assertTrue(extras.contains("rank_scores\")}?select=points"))

        val cloudScreen = src("src/main/java/com/zhaoxi/app/ui/screens/CloudScreen.kt")
        assertTrue(cloudScreen.contains("fun myPoints(): Long = maxOf(state.data.focus.coins.toLong(), 0L)"))
        assertFalse(cloudScreen.contains("focus.earned.toLong()"))

        val uploader = src("src/main/java/com/zhaoxi/app/sync/DailyCloudBatchUploader.kt")
        assertTrue(uploader.contains("CloudSyncExtras.canRunCloudSyncNow(appCtx)"))
        assertFalse("自动同步不得再把 earned 传给排行榜工分", uploader.contains("state.data.focus.earned.toLong()"))
        val dueNow = 500_000_000L
        assertFalse(com.zhaoxi.app.sync.DailyCloudBatchUploader.isDueForUpload(LocalDateTime.now(), "", dueNow - 3 * 3600_000L + 1, dueNow))
        assertTrue(com.zhaoxi.app.sync.DailyCloudBatchUploader.isDueForUpload(LocalDateTime.now(), "", dueNow - 3 * 3600_000L, dueNow))
    }

    @Test
    fun calendarBothDeleteSelectsOnlyRealWritableSystemEvents() {
        val task = sampleTask(title = "组会讨论", date = "2027-01-05", time = "14:00", id = "t_sync")
        val startMs = ms("2027-01-05", "14:00")
        val cands = listOf(
            CalEventLite(11L, "组会讨论", startMs, calendarId = 1L, allDay = false, writable = true),
            CalEventLite(12L, "组会讨论", startMs, calendarId = 2L, allDay = false, writable = false), // 只读订阅日历
            CalEventLite(13L, "组会讨论", startMs, calendarId = 1L, allDay = false, writable = true, deleted = true), // 已软删
            CalEventLite(14L, "组会讨论", startMs, calendarId = 1L, allDay = false, writable = true) // 属于别的任务映射
        )
        val picked = TaskDeletePolicy.selectDeletableBothIds(task, startMs, knownSystemEventIds = setOf(11L, 12L, 13L, 14L), otherTasksMappedIds = setOf(14L), candidates = cands)
        assertEquals(setOf(11L), picked)

        // 全天手机日历导入任务（本地显示默认 09:00，系统事件 BEGIN 为 00:00）：靠导入映射 eventId 精准选中
        val allDayTask = sampleTask(title = "体检", date = "2027-01-05", time = null, id = "dc_imported", source = "device_calendar")
        val importedCands = listOf(CalEventLite(88L, "体检", ms("2027-01-05", "00:00"), calendarId = 1L, allDay = true, writable = true))
        assertEquals(setOf(88L), TaskDeletePolicy.selectDeletableBothIds(allDayTask, ms("2027-01-05", "09:00"), setOf(88L), emptySet(), importedCands))

        // 手机日历里没有的纯本机日程 -> 结果为空集（UI 不显示同步删除项）
        val localOnly = sampleTask(title = "背英语单词", date = "2027-01-05", time = "21:00", id = "local1", source = "smart")
        assertTrue(TaskDeletePolicy.selectDeletableBothIds(localOnly, ms("2027-01-05", "21:00"), emptySet(), emptySet(), emptyList()).isEmpty())

        // 映射 eventId 即便改过标题也优先命中（已知映射权威性）
        val renamedCand = listOf(CalEventLite(21L, "改过名的事件", startMs, calendarId = 1L, allDay = false, writable = true))
        assertEquals(setOf(21L), TaskDeletePolicy.selectDeletableBothIds(task, startMs, setOf(21L), emptySet(), renamedCand))
    }

    @Test
    fun calendarDeleteExecutorAndDialogSourceGatesAreStrict() {
        val exec = src("src/main/java/com/zhaoxi/app/data/TaskDeleteExecutor.kt")
        assertTrue("同步删除未匹配/失败时保留 App 条目", exec.contains("App 内条目已保留") && exec.contains("outcome.second"))
        assertTrue(exec.contains("deleteSystemEventsVerified") && exec.contains("markBothDeletedGuard"))
        val cs = src("src/main/java/com/zhaoxi/app/sync/CalendarSync.kt")
        assertTrue("显式都删除须先解除 unlinked 跳过再回查", cs.contains(".apply { removeAll(eventIds) }") && cs.contains("systemEventPresentNotDeleted(ctx, id)"))
        assertTrue("其他任务映射保护不得把 unlinked 一刀切混入拦截", cs.contains("private fun otherTaskMappedEventIds("))
        val auto = src("src/main/java/com/zhaoxi/app/data/DeviceCalendarAutoSync.kt")
        assertTrue(auto.contains("fun importedSystemEventIdsForTask("))
        val tc = src("src/main/java/com/zhaoxi/app/ui/components/TaskComponents.kt")
        assertTrue(tc.contains("bc.eventIds.isNotEmpty()") && tc.contains("手机日历里并没有这条日程，同步删除手机日历不适用"))
    }

    @Test
    fun globalFontBoostAndTodayCompactLayoutApplied() {
        val font = src("src/main/java/com/zhaoxi/app/ui/theme/UiFontScale.kt")
        val theme = src("src/main/java/com/zhaoxi/app/ui/theme/Theme.kt")
        assertTrue(font.contains("BASE_BOOST = 1.12f") && font.contains("effectiveFactor"))
        assertTrue(theme.contains("UiFontScale.effectiveFactor"))
        val today = src("src/main/java/com/zhaoxi/app/ui/screens/TodayScreen.kt")
        assertTrue(today.contains("vertical = 9.dp") && today.contains("fontSize = 12.5.sp"))
        assertTrue(today.contains("MiniInfo(\"坐垫 ›\"") && today.contains("if (elderlyUi) 13.sp else 12.sp"))
        // 三小格前不得再叠两个大 Spacer
        val beforeThree = today.substring(today.indexOf("// 三小格"), today.indexOf("Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min)"))
        assertFalse(beforeThree.contains("Spacer("))
    }
}
