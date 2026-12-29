package com.zhaoxi.app

import com.zhaoxi.app.data.DiaryEntry
import com.zhaoxi.app.data.SyncMerge
import com.zhaoxi.app.data.TaskItem
import com.zhaoxi.app.data.TaskType
import com.zhaoxi.app.device.DeviceInfo
import com.zhaoxi.app.town.TownNav
import com.zhaoxi.app.ui.screens.TownScene
import com.zhaoxi.app.ui.screens.TownWorldGeometry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v2.15：设备识别、跨设备无损合并、室内寻路不撞家具、远控无副作用启动与地图搜点删除。 */
class V2150FeaturesTest {

    @Test
    fun deviceInfoRecognizesHarmonyHyperOsAndIpad() {
        val hos = DeviceInfo.osFlavor("HUAWEI", "Huawei", "Mate 60 Pro", "12", mapOf("hw_sc.build.platform.version" to "4.2.0"))
        assertTrue(hos.startsWith("HarmonyOS"))
        val miu = DeviceInfo.osFlavor("Xiaomi", "Xiaomi", "23113RKC6C", "14", mapOf("ro.mi.os.version.name" to "OS1.0"))
        assertTrue(miu.startsWith("HyperOS"))
        val oldMi = DeviceInfo.osFlavor("Redmi", "Xiaomi", "K40", "13", mapOf("ro.miui.ui.version.name" to "V14"))
        assertTrue(oldMi.contains("MIUI"))
        assertEquals("iPadOS", DeviceInfo.osFlavor("Apple", "Apple", "iPad Pro", "17", emptyMap()))
        val android = DeviceInfo.osFlavor("samsung", "Samsung", "SM-S928", "14", emptyMap())
        assertTrue(android.startsWith("Android"))
    }

    @Test
    fun syncMergeIsLosslessAcrossDevices() {
        val t1 = TaskItem(id = "a", title = "高数作业", type = TaskType.HOMEWORK, date = "2026-12-29", done = false, createdAt = 10L, updatedAt = 100L)
        val t1New = t1.copy(done = true, updatedAt = 200L)
        val t2 = TaskItem(id = "b", title = "去看电影", type = TaskType.MOVIE, date = "2026-12-29", time = "19:00", createdAt = 20L, updatedAt = 50L)
        val dupFromOther = t2.copy(id = "b-other-device", done = true, updatedAt = 60L)
        val merged = SyncMerge.mergeTasks(listOf(t1, t2), listOf(t1New, dupFromOther))
        assertEquals(2, merged.size)
        assertTrue(merged.all { it.done })

        val dOld = DiaryEntry(date = "2026-12-28", text = "短", updatedAt = 10L)
        val dNew = DiaryEntry(date = "2026-12-28", text = "更长的新内容", updatedAt = 99L)
        val dm = SyncMerge.mergeDiary(listOf(dOld), listOf(dNew))
        assertEquals(1, dm.size)
        assertEquals("更长的新内容", dm[0].text)
        assertEquals(setOf("2026-12-28", "2026-12-29"), SyncMerge.mergeCheckins(setOf("2026-12-28"), setOf("2026-12-29")))
    }

    @Test
    fun indoorPathfindingAvoidsFurnitureAndReachesAllHotspots() {
        val scenes = listOf(TownScene.WORKSHOP, TownScene.KILN, TownScene.WEAVING, TownScene.SHOP, TownScene.STAR, TownScene.CAFE_IN, TownScene.CANTEEN_IN)
        val samples = listOf("workbench", "toolwall", "lumber", "kiln", "pottery", "clay_pile", "loom", "yarn_basket", "shopkeeper", "shelf", "drawer", "telescope", "chart", "cafe_bar", "cafe_table", "canteen_window", "canteen_meal", "canteen_work", "back")
        for (sc in scenes) {
            val start = TownNav.nearestAllowedPoint(sc, 180f, 196f, 60f)
            for (hid in samples) {
                val h = com.zhaoxi.app.ui.screens.Hotspot(hid, 180f, 124f, 30f, hid, hid)
                val ap = TownWorldGeometry.approachPoint(h)
                val path = TownNav.findPath(sc, start.x, start.y, ap.x, ap.y)
                assertTrue("path should be non-empty for $sc/$hid", path.isNotEmpty())
                // 模拟角色沿路点走，验证不会走不通（每段连续可站立采样）
                var cx = start.x; var cy = start.y
                var ok = true
                for ((tx, ty) in path) {
                    val steps = 80
                    for (i in 1..steps) {
                        val x = cx + (tx - cx) * i / steps
                        val y = cy + (ty - cy) * i / steps
                        if (!TownWorldGeometry.walkable(sc, x, y)) { ok = false; break }
                    }
                    if (!ok) break
                    cx = tx; cy = ty
                }
                assertTrue("path segment crossed obstacle for $sc/$hid", ok)
            }
        }
    }

    @Test
    fun sourceGuardsForRemoteLoopMapSearchAndIndoorPlayer() {
        val rf = File("src/main/java/com/zhaoxi/app/ui/screens/RemoteFileShareScreen.kt").readText(Charsets.UTF_8)
        assertFalse("launchApp must never run inside composition condition", rf.contains("if (RemoteFileSources.launchApp("))
        assertTrue(rf.contains("RemoteFileSources.isAppInstalled("))
        val tc = File("src/main/java/com/zhaoxi/app/ui/components/TaskComponents.kt").readText(Charsets.UTF_8)
        assertFalse(tc.contains("地图搜点"))
        val tg = File("src/main/java/com/zhaoxi/app/ui/screens/TownGame.kt").readText(Charsets.UTF_8)
        assertTrue(tg.contains("室内值班居民"))
        assertTrue(tg.contains("主角 chibi（修复进屋后人物从不绘制"))
        val tn = File("src/main/java/com/zhaoxi/app/town/TownNav.kt").readText(Charsets.UTF_8)
        assertTrue(tn.contains("indoorFindPath"))
        val gh = File("src/main/java/com/zhaoxi/app/ui/screens/GameHallScreen.kt").readText(Charsets.UTF_8)
        assertTrue(gh.contains("BoxWithConstraints"))
        assertTrue(gh.contains("isWideLayout"))
        val ce = File("src/main/java/com/zhaoxi/app/sync/CloudSyncExtras.kt").readText(Charsets.UTF_8)
        assertTrue(ce.contains("feedback"))
        assertFalse("guest feedback insert must not request representation", ce.contains("Prefer\" to \"return=representation\"))"))
    }

    @Test
    fun privacyPolicyDisclosesMultiDeviceSyncAndFeedback() {
        assertEquals("v2.15.0", com.zhaoxi.app.ui.screens.PrivacyConsent.VERSION)
        val all = com.zhaoxi.app.ui.screens.PrivacyConsent.sections.joinToString("\n") { it.body }
        assertTrue(all.contains("多设备全量同步"))
        assertTrue(all.contains("owner_id"))
        assertTrue(all.contains("远程下线") || all.contains("设为下线"))
        assertTrue(all.contains("崩溃日志"))
        assertTrue(all.contains("邮箱"))
    }
}
