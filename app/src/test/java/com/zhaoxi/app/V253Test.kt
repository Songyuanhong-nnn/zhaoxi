package com.zhaoxi.app

import com.zhaoxi.app.data.TaskItem
import com.zhaoxi.app.data.TaskType
import com.zhaoxi.app.sync.McpSync
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** v2.5.3：MCP 日程同步 —— 地址换算、任务 JSON 往返、按 updatedAt 合并与墓碑删除。 */
class V253Test {

    @Test
    fun apiUrlFromMcpKeepsSharecode() {
        assertEquals(
            "https://zhaoxi-mcp.app.workbuddy.host/api/state?sharecode=ABC",
            McpSync.apiUrl("https://zhaoxi-mcp.app.workbuddy.host/mcp?sharecode=ABC")
        )
    }

    @Test
    fun apiUrlBareHostAndPort() {
        assertEquals("https://example.com/api/state", McpSync.apiUrl("https://example.com"))
        assertEquals("http://192.168.1.5:8787/api/state", McpSync.apiUrl("http://192.168.1.5:8787/mcp"))
        assertEquals("https://example.com/api/state?token=x", McpSync.apiUrl("https://example.com/api/state?token=x"))
    }

    @Test
    fun taskJsonRoundTripKeepsFields() {
        val t = TaskItem(
            id = "t1", title = "英语考试", type = TaskType.EXAM, date = "2026-12-26",
            time = "08:00", note = "时段 08:00–11:00", updatedAt = 123L
        )
        val back = McpSync.taskFromJson(McpSync.taskToJson(t))
        assertEquals("t1", back.id)
        assertEquals("英语考试", back.title)
        assertEquals(TaskType.EXAM, back.type)
        assertEquals("2026-12-26", back.date)
        assertEquals("08:00", back.time)
        assertEquals("时段 08:00–11:00", back.note)
        assertEquals(123L, back.updatedAt)
    }

    @Test
    fun mergeAdoptsNewerRemoteAddsNewAndHonoursTombstone() {
        val local = listOf(TaskItem(id = "a", title = "本地", type = TaskType.TASK, date = "2026-12-24", updatedAt = 100L))
        val remote = JSONArray()
            .put(JSONObject().put("id", "a").put("title", "服务器改名").put("type", "TASK").put("date", "2026-12-24").put("updatedAt", 200L))
            .put(JSONObject().put("id", "b").put("title", "代理新增").put("type", "EXAM").put("date", "2026-12-26").put("time", "08:00").put("updatedAt", 150L))
            .put(JSONObject().put("id", "c").put("title", "将被删").put("type", "TASK").put("date", "2026-12-25").put("updatedAt", 50L))
        val out = McpSync.mergeById(local, remote, mapOf("c" to 300L))
        assertEquals(2, out.size)
        assertEquals("服务器改名", out.first { it.id == "a" }.title)
        assertEquals("代理新增", out.first { it.id == "b" }.title)
        assertTrue(out.none { it.id == "c" })
    }

    @Test
    fun olderRemoteDoesNotOverrideNewerLocal() {
        val local = listOf(TaskItem(id = "a", title = "本地新改", type = TaskType.TASK, date = "2026-12-24", updatedAt = 500L))
        val remote = JSONArray().put(JSONObject().put("id", "a").put("title", "旧标题").put("type", "TASK").put("date", "2026-12-24").put("updatedAt", 100L))
        val out = McpSync.mergeById(local, remote, emptyMap())
        assertEquals(1, out.size)
        assertEquals("本地新改", out.single().title)
    }
}
