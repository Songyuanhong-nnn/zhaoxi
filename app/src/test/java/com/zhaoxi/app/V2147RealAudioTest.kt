package com.zhaoxi.app

import com.zhaoxi.app.focus.NOISE_PRESETS
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest

/** v2.14.8：多 part 白噪音资产与来源/授权清单可溯源校验（不冒称 CC0、防退回代码合成）。 */
class V2147RealAudioTest {

    private fun sha256(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        return md.digest(file.readBytes()).joinToString("") { "%02x".format(it) }
    }

    @Test
    fun all11PresetsHaveMultiPartRealAudioMatchingProvenance() {
        assertEquals(11, NOISE_PRESETS.size)
        val ids = NOISE_PRESETS.map { it.id }.toSet()
        assertFalse("电视雪花白噪已按用户要求移除", "white" in ids)
        assertFalse("风扇白噪已按用户要求移除", "pink" in ids)
        assertFalse(File("src/main/res/raw/noise_white.ogg").exists())
        assertFalse(File("src/main/res/raw/noise_pink_1.ogg").exists())
        val sourcesFile = File("src/main/assets/noise_sources.json")
        assertTrue("必须附带 noise_sources.json 来源清单", sourcesFile.exists())
        val root = JSONObject(sourcesFile.readText(Charsets.UTF_8))
        val arr = root.getJSONArray("items")
        val byId = HashMap<String, JSONObject>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            byId[o.getString("id")] = o
        }
        assertEquals(11, byId.size)
        for (p in NOISE_PRESETS) {
            val o = byId[p.id] ?: error("来源清单缺少 ${p.id}")
            assertTrue(o.getString("author").isNotBlank())
            assertTrue(o.getString("sourcePage").startsWith("https://"))
            val parts = o.getJSONArray("parts")
            assertEquals("音色 ${p.id} 应有 3 个 parts", 3, parts.length())
            assertFalse("用户自备导入音色不得虚标整包 CC0", o.getString("license").startsWith("CC0"))
            for (j in 0 until parts.length()) {
                val po = parts.getJSONObject(j)
                val ogg = File("src/main/res/raw/${po.getString("resName")}.ogg")
                assertTrue("缺少内置真实录音 ${ogg.name}", ogg.exists())
                assertTrue("录音文件过小 ${ogg.name}", ogg.length() > 80_000L)
                assertEquals("SHA-256 不符：${ogg.name}", po.getString("outputSha256"), sha256(ogg))
                assertTrue(po.getString("sourcePage").startsWith("https://"))
                assertTrue(po.getString("author").isNotBlank())
            }
        }
        // 前几个环境白噪音已做暖色低通柔化并标清低沉听感
        assertTrue(NOISE_PRESETS.take(6).all { it.descZh.contains("低沉") || it.descZh.contains("柔") || it.descZh.contains("浑厚") })
        assertTrue(byId["rain"]!!.getJSONArray("parts").getJSONObject(0).has("lowPassHz"))
    }

    @Test
    fun shuffleBagNeverRepeatsConsecutivePartsAcrossRefill() {
        val picker = com.zhaoxi.app.focus.NoisePartPicker(3, kotlin.random.Random(42))
        var prev = -1
        val seenInFirstBag = HashSet<Int>()
        repeat(300) { i ->
            val n = picker.next()
            assertTrue(n in 0..2)
            assertTrue("连续两次抽到同一 part ($n) at $i", n != prev)
            if (i < 3) seenInFirstBag.add(n)
            prev = n
        }
        assertEquals(3, seenInFirstBag.size)
    }
}
