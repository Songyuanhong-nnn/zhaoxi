package com.zhaoxi.app

import com.zhaoxi.app.sync.CloudAuth
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v2.11：CET4/CET6 本地词库与云端输入净化。 */
class V2110Test {
    private fun asset(name: String): JSONArray {
        val f = listOf(File("src/main/assets/$name"), File("app/src/main/assets/$name")).firstOrNull { it.exists() }
        assertTrue("$name missing", f != null)
        return JSONArray(f!!.readText(Charsets.UTF_8))
    }

    @Test fun cetBanksLoadedAndValid() {
        val cet4 = asset("vocab_cet4.json")
        val cet6 = asset("vocab_cet6.json")
        assertTrue("CET-4 词量不足：${cet4.length()}", cet4.length() >= 2000)
        assertTrue("CET-6 词量不足：${cet6.length()}", cet6.length() >= 2000)
        for (i in 0 until 200) {
            val o = cet4.getJSONObject(i)
            assertEquals("CET-4", o.getString("deck"))
            assertTrue(o.getString("w").matches(Regex("[A-Za-z][A-Za-z'\\- ]*")))
            assertTrue(o.getString("cn").isNotBlank())
        }
        val o6 = cet6.getJSONObject(0)
        assertEquals("CET-6", o6.getString("deck"))
        val words4 = (0 until cet4.length()).map { cet4.getJSONObject(it).getString("w").lowercase() }.toSet()
        val words6 = (0 until cet6.length()).map { cet6.getJSONObject(it).getString("w").lowercase() }.toSet()
        assertTrue("CET4 与 CET6 应有区分度", words4 != words6)
        assertTrue("CET4 应含 abandon", "abandon" in words4 || "cancel" in words4)
    }

    @Test fun nicknameSanitizedAgainstMarkupAndControls() {
        assertEquals("张示例", CloudAuth.sanitizeNickname("  张示例  "))
        assertEquals("ab", CloudAuth.sanitizeNickname("<b>a</b>\u0000b"))
        assertTrue(CloudAuth.sanitizeNickname("12345678901234567890").length <= 16)
    }
}
