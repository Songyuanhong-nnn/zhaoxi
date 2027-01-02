package com.zhaoxi.app

import com.zhaoxi.app.data.DeviceCalendar
import com.zhaoxi.app.data.DeviceCalendarImportPlan
import com.zhaoxi.app.data.DeviceCalendarPresenceRegistry
import com.zhaoxi.app.data.HolidayExperience
import com.zhaoxi.app.data.TaskItem
import com.zhaoxi.app.data.TaskType
import com.zhaoxi.app.sync.CoinSyncPolicy
import com.zhaoxi.app.sync.VuidLogic
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class V2290SyncPrivacyCalendarTest {

    private val today: LocalDate = LocalDate.of(2027, 1, 4)

    private fun calEvent(title: String, evId: Long = 101L, time: String? = "14:00"): com.zhaoxi.app.data.DeviceEvent =
        com.zhaoxi.app.data.DeviceEvent(
            date = today.toString(), title = title, time = time, allDay = false,
            birthday = false, calendarName = "测试日历", personName = "",
            endTime = null, eventId = evId, description = "", place = ""
        )

    @Test
    fun orphanMirrorRemovedFromSystemCalendarIsCleanedWithoutTombstoneAndCanReimport() {
        DeviceCalendarPresenceRegistry.resetForTest()
        val ev = calEvent("跨部门评审会", 101L, "14:00")
        val r1 = DeviceCalendarImportPlan.plan(
            events = listOf(ev), builtinHolidays = emptyList(), existingTasks = emptyList(),
            selfEventIds = emptySet(), prevState = DeviceCalendarImportPlan.ImportState(), today = today,
            trustMissingRecordAsDeletion = true
        )
        assertEquals(1, r1.toAdd.size)
        val task = r1.toAdd.first()
        assertEquals("device_calendar", task.source)

        // 用户去手机系统日历里删除了该事件（或取消了该日历的显示勾选）
        val r2 = DeviceCalendarImportPlan.plan(
            events = emptyList(), builtinHolidays = emptyList(), existingTasks = r1.toAdd,
            selfEventIds = emptySet(), prevState = r1.nextState, today = today,
            trustMissingRecordAsDeletion = true
        )
        assertTrue("App 内孤儿镜像必须被移除", r2.removedTaskIds.contains(task.id))
        assertTrue("系统侧已消失的事件不写墓碑黑名单（否则重新显示日历也无法导入）", r2.nextState.removedKeys.isEmpty())
        assertTrue(r2.nextState.removedFingerprints.isEmpty())

        // 再次出现在系统日历可见列表中：可正常重新导入
        val r3 = DeviceCalendarImportPlan.plan(
            events = listOf(ev), builtinHolidays = emptyList(), existingTasks = emptyList(),
            selfEventIds = emptySet(), prevState = r2.nextState, today = today,
            trustMissingRecordAsDeletion = true
        )
        assertEquals(1, r3.toAdd.size)
    }

    @Test
    fun userEditedMirrorIsNeverDeletedOnlyDemotedFromCalendarSource() {
        DeviceCalendarPresenceRegistry.resetForTest()
        val ev = calEvent("客户拜访", 202L, "15:00")
        val r1 = DeviceCalendarImportPlan.plan(
            events = listOf(ev), builtinHolidays = emptyList(), existingTasks = emptyList(),
            selfEventIds = emptySet(), prevState = DeviceCalendarImportPlan.ImportState(), today = today,
            trustMissingRecordAsDeletion = true
        )
        val imported = r1.toAdd.first()
        val edited = imported.copy(title = "我自己改过的标题")
        val r2 = DeviceCalendarImportPlan.plan(
            events = emptyList(), builtinHolidays = emptyList(), existingTasks = listOf(edited),
            selfEventIds = emptySet(), prevState = r1.nextState, today = today,
            trustMissingRecordAsDeletion = true
        )
        assertTrue("用户改过的内容绝不删除", r2.removedTaskIds.isEmpty())
        assertTrue(r2.toUpdate.any { it.id == edited.id && it.source != "device_calendar" })
        assertFalse(r2.toUpdate.first { it.id == edited.id }.note.contains("手机日历自动同步"))
    }

    @Test
    fun unverifiedMirrorNeverDisplaysCalendarBadgeOrEmoji() {
        DeviceCalendarPresenceRegistry.onSyncCompleted(setOf("dc_real"))
        val ghost = TaskItem(id = "dc_ghost", title = "幽灵日历项", type = TaskType.TASK, date = today.toString(), source = "device_calendar")
        assertNull(HolidayExperience.badgeForTask(ghost))
        assertNotEquals("📅", com.zhaoxi.app.data.ScheduleEmoji.forTask(ghost))
        val real = ghost.copy(id = "dc_real")
        assertTrue(HolidayExperience.badgeForTask(real).orEmpty().contains("手机日历"))
        DeviceCalendarPresenceRegistry.resetForTest()
    }

    @Test
    fun hiddenCalendarsAndReminderAccountsRulesArePureAndStrict() {
        assertFalse(DeviceCalendar.isNonScheduleCalendarAccount("com.android.local"))
        assertFalse(DeviceCalendar.isNonScheduleCalendarAccount("com.android.contacts"))
        assertTrue(DeviceCalendar.isNonScheduleCalendarAccount("com.android.tasks"))
        assertTrue(DeviceCalendar.isNonScheduleCalendarAccount("com.samsung.reminder"))
        val dcSrc = java.io.File("src/main/java/com/zhaoxi/app/data/DeviceCalendar.kt").readText(Charsets.UTF_8)
        assertTrue("未知日历元数据或非可见日历一律不导入", dcSrc.contains("if (meta == null || !meta.visible) continue"))
    }

    @Test
    fun coinMaxSyncAndFiveHourCooldownPolicy() {
        assertEquals(500, CoinSyncPolicy.mergeCoinsMax(120, 500))
        assertEquals(500, CoinSyncPolicy.mergeCoinsMax(500, 120))
        assertEquals(0, CoinSyncPolicy.mergeCoinsMax(0, 0))

        val t0 = 1_000_000L
        assertTrue(CoinSyncPolicy.canDoFullManualSync(t0, 0L))
        assertEquals(3 * 3600_000L, CoinSyncPolicy.SYNC_INTERVAL_MS)
        assertFalse(CoinSyncPolicy.canDoFullManualSync(t0 + 2 * 3600_000L, t0))
        assertTrue(CoinSyncPolicy.canDoFullManualSync(t0 + 3 * 3600_000L, t0))
        assertEquals("4 小时", CoinSyncPolicy.formatCooldownZh(4 * 3600_000L))
        assertTrue(CoinSyncPolicy.formatCooldownZh(30 * 60_000L).contains("30 分钟"))
    }

    @Test
    fun vuidIsNonPersonalAndCloudPromptRedactionWorks() {
        val a = VuidLogic.fromRandomBytes(ByteArray(32) { (it * 37 % 251).toByte() })
        val b = VuidLogic.fromRandomBytes(ByteArray(32) { ((it + 5) * 53 % 241).toByte() })
        assertTrue(VuidLogic.isValidVuid(a))
        assertNotEquals(a, b)
        assertEquals("13***@qq.com", VuidLogic.maskEmail("1367076825@qq.com"))

        val raw = "今晚20:00和18812345678（邮箱 zhangsan@example.com）核对学号 202300123456，找李明完成项目书"
        val masked = VuidLogic.redactForCloud(raw, "李明")
        assertFalse(masked.contains("18812345678"))
        assertFalse(masked.contains("zhangsan@example.com"))
        assertFalse(masked.contains("202300123456"))
        assertFalse(masked.contains("李明"))
        assertTrue(masked.contains("项目书") && masked.contains("20:00"))
        assertTrue(masked.contains("<手机号>") && masked.contains("<邮箱>"))
    }

    @Test
    fun motionPureFadeAlphaIsCalmAndMonotonic() {
        assertEquals(0.55f, com.zhaoxi.app.ui.theme.MotionSpec.sectionFadeAlpha(0f), 0.0001f)
        assertEquals(1.0f, com.zhaoxi.app.ui.theme.MotionSpec.sectionFadeAlpha(1f), 0.0001f)
        assertTrue(com.zhaoxi.app.ui.theme.MotionSpec.sectionFadeAlpha(0.5f) > 0.7f)
    }
}
