package com.zhaoxi.app

import com.zhaoxi.app.data.astro.AstroCatalog
import com.zhaoxi.app.rocket.StarshipTextureCatalog
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class V2261TexturePackTest {

    private fun assetFile(rel: String): File = File("src/main/assets/" + rel)

    private fun readSrc(rel: String): String {
        val p = if (rel.startsWith("app/")) rel.removePrefix("app/") else rel
        return File(p).readText(Charsets.UTF_8).replace("\r\n", "\n")
    }

    private fun pngDimensions(f: File): Pair<Int, Int> {
        val b = f.readBytes()
        assertTrue("文件必须带 PNG 魔数签名: ${f.name}", b.size > 33 && b[0] == 0x89.toByte() && b[1] == 'P'.code.toByte() && b[2] == 'N'.code.toByte() && b[3] == 'G'.code.toByte())
        val w = ((b[16].toInt() and 0xFF) shl 24) or ((b[17].toInt() and 0xFF) shl 16) or ((b[18].toInt() and 0xFF) shl 8) or (b[19].toInt() and 0xFF)
        val h = ((b[20].toInt() and 0xFF) shl 24) or ((b[21].toInt() and 0xFF) shl 16) or ((b[22].toInt() and 0xFF) shl 8) or (b[23].toInt() and 0xFF)
        return Pair(w, h)
    }

    @Test
    fun all63ExpectedTexturesExistOnDiskWithValidPngHeadersAndDimensions() {
        val paths = StarshipTextureCatalog.expectedTexturePaths()
        assertEquals("期望贴图总数必须与独立素材包一致", StarshipTextureCatalog.EXPECTED_FILE_COUNT, paths.size)
        for (rel in paths) {
            val f = assetFile(rel)
            assertTrue("贴图文件缺失: $rel", f.exists() && f.isFile)
            assertTrue("贴图文件过小疑似空壳: $rel (${f.length()} B)", f.length() > 400L)
            val (w, h) = pngDimensions(f)
            assertTrue("贴图尺寸必须为正且在合理纹理范围: $rel ($w x $h)", w in 32..2048 && h in 32..2048)
        }
        assertEquals(Pair(256, 680), pngDimensions(assetFile(StarshipTextureCatalog.rocketHull("liuying"))))
        assertEquals(Pair(256, 256), pngDimensions(assetFile(StarshipTextureCatalog.body("tianhe"))))
        assertEquals(Pair(768, 912), pngDimensions(assetFile(StarshipTextureCatalog.TICKET_BG)))
        assertEquals(Pair(160, 100), pngDimensions(assetFile(StarshipTextureCatalog.SEAT_BUSINESS)))
    }

    private fun expectedRelSet(): Set<String> =
        StarshipTextureCatalog.expectedTexturePaths().map { it.removePrefix(StarshipTextureCatalog.ROOT) }.toSet()

    @Test
    fun manifestMatchesDiskFilesExactlyWithoutOrphans() {
        val manifestFile = assetFile(StarshipTextureCatalog.ROOT + "manifest.json")
        assertTrue("manifest.json 必须存在于独立贴图文件夹根目录", manifestFile.exists())
        val raw = manifestFile.readText(Charsets.UTF_8)
        val listed = Regex("\"path\"\\s*:\\s*\"([^\"]+)\"").findAll(raw).map { it.groupValues[1] }.toSet()
        assertEquals("manifest 的短路径需与期望贴图集合完全一致", expectedRelSet(), listed)
        val mCount = Regex("\"count\"\\s*:\\s*(\\d+)").find(raw)!!.groupValues[1].toInt()
        assertEquals(mCount, listed.size)

        val rootDir = assetFile(StarshipTextureCatalog.ROOT)
        val diskRel = rootDir.walkTopDown().filter { it.isFile && it.extension.equals("png", ignoreCase = true) }
            .map { it.relativeTo(rootDir).invariantSeparatorsPath }
            .toSet()
        val expectedRel = StarshipTextureCatalog.expectedTexturePaths().map { it.removePrefix(StarshipTextureCatalog.ROOT) }.toSet()
        assertEquals(expectedRel, diskRel)
    }

    @Test
    fun all36DestinationsHaveDedicatedDistinctBodyTextures() {
        val dests = AstroCatalog.destinations
        assertEquals(36, dests.size)
        val paths = dests.map { StarshipTextureCatalog.body(it.id) }
        assertEquals("每个目的地必须使用各自独立的贴图路径", paths.size, paths.toSet().size)
        for (p in paths) assertTrue(assetFile(p).exists())
        val kinds = AstroCatalog.DestKind.values().map { StarshipTextureCatalog.kindFallback(it) }
        assertEquals(5, kinds.toSet().size)
        kinds.forEach { assertTrue(assetFile(it).exists()) }
    }

    @Test
    fun fourRocketsAndFourBoostersHaveSeparateHullAndBoosterTextures() {
        val hulls = StarshipTextureCatalog.ROCKET_IDS.map { StarshipTextureCatalog.rocketHull(it) }
        assertEquals(4, hulls.toSet().size)
        hulls.forEach { assertTrue(assetFile(it).exists()) }
        val optPaths = StarshipTextureCatalog.BOOSTER_IDS.map { StarshipTextureCatalog.boosterOptionIcon(it) }
        assertEquals(4, optPaths.toSet().size)
        optPaths.forEach { assertTrue(assetFile(it).exists()) }

        assertEquals(StarshipTextureCatalog.boosterUnit("b_solo"), StarshipTextureCatalog.boosterUnitForCount(0))
        assertEquals(StarshipTextureCatalog.boosterUnit("b_dual"), StarshipTextureCatalog.boosterUnitForCount(2))
        assertEquals(StarshipTextureCatalog.boosterUnit("b_quad"), StarshipTextureCatalog.boosterUnitForCount(4))
        assertEquals(StarshipTextureCatalog.boosterUnit("b_heavy"), StarshipTextureCatalog.boosterUnitForCount(6))

        assertEquals(StarshipTextureCatalog.rocketHull("liuying"), StarshipTextureCatalog.rocketHull("unknown_rocket"))
        assertEquals(StarshipTextureCatalog.boosterOptionIcon("b_solo"), StarshipTextureCatalog.boosterOptionIcon("bogus"))
    }

    @Test
    fun seatsSafetyIconsAndUiTexturesAllIndependentFiles() {
        val seatBiz = StarshipTextureCatalog.seat(true)
        val seatEco = StarshipTextureCatalog.seat(false)
        assertNotEquals(seatBiz, seatEco)
        assertTrue(assetFile(seatBiz).exists() && assetFile(seatEco).exists())
        val safety = (0..3).map { StarshipTextureCatalog.safety(it) }
        assertEquals(4, safety.toSet().size)
        safety.forEach { assertTrue(assetFile(it).exists()) }
        assertEquals(StarshipTextureCatalog.safety(3), StarshipTextureCatalog.safety(99))
        for (u in listOf(StarshipTextureCatalog.TICKET_BG, StarshipTextureCatalog.PLUME_FLAME, StarshipTextureCatalog.PARACHUTE_CANOPY, StarshipTextureCatalog.ARRIVED_BADGE)) {
            assertTrue(assetFile(u).exists())
        }
    }

    @Test
    fun starshipUiWiredToLoadTexturesInsteadOfEmojisAndFallbackSafely() {
        val pre = readSrc("app/src/main/java/com/zhaoxi/app/ui/screens/StarshipPreFlightViews.kt")
        assertFalse("目的地列表不应再用 emoji 代替天体贴图", pre.contains("Text(destEmoji(d.kind)"))
        assertTrue(pre.contains("StarshipBodyIcon(d,"))
        assertTrue(pre.contains("StarshipBoosterOptionIcon(b.id"))
        assertTrue(pre.contains("rememberStarshipTexture(StarshipTextureCatalog.rocketHull(model.id))"))
        assertTrue(pre.contains("StarshipTextureCatalog.TICKET_BG") && pre.contains("ticketBgTex"))

        val voy = readSrc("app/src/main/java/com/zhaoxi/app/ui/screens/StarshipVoyageView.kt")
        assertTrue(voy.contains("drawTextureCentered(destTex") && voy.contains("drawTextureKeepAspect(boosterTex"))
        assertTrue(voy.contains("StarshipTextureCatalog.PARACHUTE_CANOPY"))

        val safety = readSrc("app/src/main/java/com/zhaoxi/app/ui/screens/StarshipSafetyAnimView.kt")
        assertTrue(safety.contains("StarshipTextureCatalog.safety(stepIdx)") && safety.contains("ColorFilter.tint"))
        assertFalse("安检动画页继续禁止打钩符号", safety.contains("\u2713"))

        val ign = readSrc("app/src/main/java/com/zhaoxi/app/ui/screens/StarshipIgnitionView.kt")
        assertTrue(ign.contains("StarshipTextureCatalog.PLUME_FLAME"))

        val panel = readSrc("app/src/main/java/com/zhaoxi/app/ui/screens/StarshipFocusPanel.kt")
        val resultCardIdx = panel.indexOf("private fun StageResultCard(")
        val resultCard = panel.substring(resultCardIdx, resultCardIdx + 1500)
        assertTrue(resultCard.contains("StarshipBodyIcon(dest"))
        assertFalse(resultCard.contains("\uD83D\uDEF0"))

        val loader = readSrc("app/src/main/java/com/zhaoxi/app/ui/screens/StarshipTextures.kt")
        assertTrue(loader.contains("ctx.applicationContext.assets.open(path)") && loader.contains("BitmapFactory.decodeStream"))
        assertTrue("贴图读取异常必须捕获返回 null 保证回退不崩溃", loader.contains("catch (_: Throwable)"))
    }

    @Test
    fun textureAssetsAndNewKotlinCodeContainZeroPersonalInformation() {
        val bad = listOf("songyuanhong", "宋沅鸿", "1912250058", "淮安", "huaian", "banana", "崇文", "弘文", "第一人民医院")
        val rootDir = assetFile(StarshipTextureCatalog.ROOT)
        assertTrue(rootDir.isDirectory)
        val mf = rootDir.resolve("manifest.json").readText(Charsets.UTF_8).lowercase()
        for (w in bad) assertFalse("贴图 manifest 不得包含个人信息: $w", mf.contains(w.lowercase()))
        for (rel in listOf(
            "app/src/main/java/com/zhaoxi/app/rocket/StarshipTextureCatalog.kt",
            "app/src/main/java/com/zhaoxi/app/ui/screens/StarshipTextures.kt"
        )) {
            val txt = readSrc(rel).lowercase()
            for (w in bad) assertFalse("$rel 不得包含个人信息: $w", txt.contains(w.lowercase()))
        }
    }
}
