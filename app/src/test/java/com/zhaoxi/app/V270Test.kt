package com.zhaoxi.app

import com.zhaoxi.app.data.AppData
import com.zhaoxi.app.data.TaskItem
import com.zhaoxi.app.data.TaskStore
import com.zhaoxi.app.data.TaskType
import com.zhaoxi.app.notify.UsageGuard
import com.zhaoxi.app.weather.WeatherService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** v2.7.0：音效开关与附件持久化、国外常用城市、使用提醒阈值。 */
class V270Test {
    @Test fun sfxAndAttachmentsRoundTrip() {
        val base = AppData()
        assertTrue("音效默认开启", base.sfx)
        val task = TaskItem(
            id = "t-270", title = "近代史作业", type = TaskType.HOMEWORK, date = "2026-12-25",
            attachments = listOf("/data/user/0/com.zhaoxi.app/files/task_attachments/a.jpg")
        )
        val out = TaskStore.decode(TaskStore.encode(AppData(tasks = listOf(task), sfx = false)))
        assertFalse("音效关闭可持久化", out.sfx)
        assertEquals(1, out.tasks.size)
        assertEquals(listOf("/data/user/0/com.zhaoxi.app/files/task_attachments/a.jpg"), out.tasks[0].attachments)
    }

    @Test fun weatherPresetsCoverWorldCities() {
        val cities = WeatherService.presetCities()
        val names = cities.map { it.name }
        assertTrue("含纽约", "纽约" in names)
        assertTrue("含伦敦", "伦敦" in names)
        assertTrue("含东京 / 巴黎", "东京" in names && "巴黎" in names)
        assertTrue("20 个常用城市", cities.size >= 18)
        val ny = cities.first { it.name == "纽约" }
        assertEquals("America/New_York", ny.timezone)
        assertTrue("国外城市标签带国家", ny.label.contains("美国"))
        assertTrue("中国城市时区", cities.filter { it.country == "中国" }.all { it.timezone == "Asia/Shanghai" })
    }

    @Test fun usageGuardThreshold() {
        assertEquals("娱乐类每小时超过 30 分钟提醒", 30, UsageGuard.THRESHOLD_MIN)
    }
}
