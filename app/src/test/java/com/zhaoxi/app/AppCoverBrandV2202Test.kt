package com.zhaoxi.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class AppCoverBrandV2202Test {

    private fun pngSize(file: File): Pair<Int, Int> {
        assertTrue("PNG missing: ${file.path}", file.isFile && file.length() > 64)
        val head = ByteArray(24)
        file.inputStream().use { it.read(head) }
        assertEquals(0x89.toByte(), head[0])
        assertEquals(0x50.toByte(), head[1])
        assertEquals(0x4E.toByte(), head[2])
        assertEquals(0x47.toByte(), head[3])
        val w = ((head[16].toInt() and 0xFF) shl 24) or ((head[17].toInt() and 0xFF) shl 16) or
            ((head[18].toInt() and 0xFF) shl 8) or (head[19].toInt() and 0xFF)
        val h = ((head[20].toInt() and 0xFF) shl 24) or ((head[21].toInt() and 0xFF) shl 16) or
            ((head[22].toInt() and 0xFF) shl 8) or (head[23].toInt() and 0xFF)
        return w to h
    }

    @Test
    fun launcherAndSplashPngsAreSquareAndComplete() {
        val base = File("src/main/res")
        listOf(
            "drawable-nodpi/ic_launcher_full.png",
            "drawable-nodpi/ic_launcher_bg.png",
            "drawable-nodpi/ic_launcher_fg.png",
            "drawable-nodpi/ic_splash_cover.png"
        ).forEach { rel ->
            assertEquals(rel, 1024 to 1024, pngSize(File(base, rel)))
        }
        val expected = mapOf("mdpi" to 48, "hdpi" to 72, "xhdpi" to 96, "xxhdpi" to 144, "xxxhdpi" to 192)
        expected.forEach { (dpi, px) ->
            assertEquals("mipmap-$dpi square", px to px, pngSize(File(base, "mipmap-$dpi/ic_launcher.png")))
            assertEquals("mipmap-$dpi round", px to px, pngSize(File(base, "mipmap-$dpi/ic_launcher_round.png")))
        }
    }

    @Test
    fun brandSplashUsesCompactNewCoverImageAndKeepsBrandText() {
        val src = File("src/main/java/com/zhaoxi/app/ui/screens/SplashScreen.kt").readText().replace("\r\n", "\n")
        assertTrue(src.contains("painterResource(id = R.drawable.ic_launcher_full)"))
        assertTrue(src.contains(".size(164.dp)"))
        assertTrue(src.contains(".size(172.dp)"))
        assertFalse(src.contains(".size(184.dp)"))
        assertTrue(src.contains("clip(CircleShape)"))
        assertTrue(src.contains("\"朝夕\""))
        assertTrue(src.contains("\"把今天，安顿好。\""))
    }

    @Test
    fun systemSplashAndAdaptiveIconXmlWiredCorrectly() {
        val themes = File("src/main/res/values-v31/themes.xml").readText().replace("\r\n", "\n")
        assertTrue(themes.contains("@drawable/ic_splash_cover"))
        assertFalse(themes.contains("windowSplashScreenAnimatedIcon\">@drawable/ic_launcher_full"))
        val adaptive = File("src/main/res/mipmap-anydpi-v26/ic_launcher.xml").readText()
        assertTrue(adaptive.contains("@drawable/ic_launcher_bg"))
        assertTrue(adaptive.contains("@drawable/ic_launcher_fg"))
    }

    @Test
    fun versionBumpedTo2202AndIosWorkflowStillManualOnly() {
        val gradle = File("build.gradle.kts").readText().replace("\r\n", "\n")
        assertTrue(gradle.contains("versionCode = 323"))
        assertTrue(gradle.contains("versionName = \"2.29.2\""))
        val iosYml = File("../.github/workflows/ios.yml").readText().replace("\r\n", "\n")
        val onBlock = iosYml.substringAfter("on:").substringBefore("jobs:")
        assertFalse(onBlock.contains("push:"))
        assertTrue(onBlock.contains("workflow_dispatch:"))
        val webApp = File("../docs/webapp/app.js").readText()
        val iosApp = File("../ios/Zhaoxi/Web/app.js").readBytes()
        assertTrue(File("../docs/webapp/app.js").readBytes().contentEquals(iosApp))
        assertTrue(webApp.contains("const APP_VERSION='2.29.2';"))
    }
}
