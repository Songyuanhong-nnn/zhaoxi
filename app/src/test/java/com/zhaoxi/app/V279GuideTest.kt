package com.zhaoxi.app

import com.zhaoxi.app.guide.GuideCatalog
import com.zhaoxi.app.guide.GuideGroup
import com.zhaoxi.app.guide.GuideStepId
import com.zhaoxi.app.guide.Rom
import com.zhaoxi.app.guide.RomDetector
import com.zhaoxi.app.guide.RomGuide
import com.zhaoxi.app.guide.RomIdentity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** v2.7.9：配置向导 · 机型识别 / 步骤目录 / 各系统设置页与提示。 */
class V279GuideTest {

    @Test fun detectsXiaomiHyperOsAndMiui() {
        val hyper = RomDetector.detect("Xiaomi", "Xiaomi", mapOf("ro.mi.os.version.name" to "2.0.5.0.VNCCNXM", "ro.miui.ui.version.name" to "V150"))
        assertEquals(Rom.HYPEROS, hyper.rom)
        assertTrue(hyper.displayName.contains("小米 HyperOS"))
        assertTrue(hyper.displayName.contains("2.0.5.0"))
        val miui = RomDetector.detect("Xiaomi", "Redmi", mapOf("ro.miui.ui.version.name" to "V140"))
        assertEquals(Rom.HYPEROS, miui.rom)
        assertTrue(miui.displayName.contains("MIUI"))
        assertTrue(miui.displayName.contains("140"))
        // 只有品牌也认得
        assertEquals(Rom.HYPEROS, RomDetector.detect("Xiaomi", "POCO", emptyMap()).rom)
    }

    @Test fun detectsHuaweiHarmonyAndEmui() {
        val harmony = RomDetector.detect("HUAWEI", "HUAWEI", mapOf("hw_sc.build.platform.version" to "5.0.0"))
        assertEquals(Rom.HARMONY, harmony.rom)
        assertTrue(harmony.displayName.contains("HarmonyOS"))
        val emui = RomDetector.detect("HUAWEI", "HONOR-OLD", mapOf("ro.build.version.emui" to "EmotionUI_13.0.0"))
        assertEquals(Rom.EMUI, emui.rom)
        assertTrue(emui.displayName.contains("EMUI"))
        assertTrue(emui.displayName.contains("13.0.0"))
    }

    @Test fun honorIsMagicOsNotHuawei() {
        val i = RomDetector.detect("HONOR", "HONOR", mapOf("ro.build.version.magic" to "8.0.0"))
        assertEquals(Rom.MAGICOS, i.rom)
        assertTrue(i.displayName.contains("MagicOS"))
        // 属性缺失也能靠品牌识别
        assertEquals(Rom.MAGICOS, RomDetector.detect("HONOR", "HONOR", emptyMap()).rom)
    }

    @Test fun detectsOppoFamilyAsColorOs() {
        val oppo = RomDetector.detect("OPPO", "OPPO", mapOf("ro.build.version.oplusrom" to "V15.0.1"))
        assertEquals(Rom.COLOROS, oppo.rom)
        assertTrue(oppo.displayName.startsWith("OPPO"))
        assertTrue(oppo.displayName.contains("15.0.1"))
        val oneplus = RomDetector.detect("OnePlus", "OnePlus", mapOf("ro.build.version.oplusrom" to "V14.0"))
        assertEquals(Rom.COLOROS, oneplus.rom)
        assertTrue(oneplus.displayName.startsWith("一加"))
        assertEquals(Rom.COLOROS, RomDetector.detect("realme", "realme", emptyMap()).rom)
    }

    @Test fun detectsVivoOriginOsSamsungAndStock() {
        val vivo = RomDetector.detect("vivo", "vivo", mapOf("ro.vivo.os.name" to "OriginOS", "ro.vivo.os.version" to "4.0"))
        assertEquals(Rom.ORIGINOS, vivo.rom)
        assertTrue(vivo.displayName.contains("OriginOS"))
        val iqoo = RomDetector.detect("vivo", "iQOO", emptyMap())
        assertEquals(Rom.ORIGINOS, iqoo.rom)
        assertTrue(iqoo.displayName.startsWith("iQOO"))
        val sam = RomDetector.detect("samsung", "samsung", emptyMap())
        assertEquals(Rom.ONEUI, sam.rom)
        assertTrue(sam.displayName.contains("One UI"))
        val pixel = RomDetector.detect("Google", "google", mapOf("ro.build.version.release" to "15"))
        assertEquals(Rom.STOCK, pixel.rom)
        val other = RomDetector.detect("Meizu", "meizu", mapOf("ro.build.version.release" to "13"))
        assertEquals(Rom.OTHER, other.rom)
        assertTrue(other.displayName.contains("13"))
    }

    @Test fun autostartPagesOnlyForOemSkins() {
        for (r in listOf(Rom.HYPEROS, Rom.EMUI, Rom.HARMONY, Rom.MAGICOS, Rom.COLOROS, Rom.ORIGINOS)) {
            assertTrue("$r 应有自启动页", RomGuide.autostartSpecs(r).isNotEmpty())
            assertTrue(GuideCatalog.visibleSteps(r).any { it.id == GuideStepId.AUTOSTART })
        }
        for (r in listOf(Rom.ONEUI, Rom.STOCK, Rom.OTHER)) {
            assertFalse("$r 不该出现自启动步骤", GuideCatalog.visibleSteps(r).any { it.id == GuideStepId.AUTOSTART })
        }
    }

    @Test fun oemComponentsTargetRightSystemApps() {
        assertTrue(RomGuide.autostartSpecs(Rom.HYPEROS).any { it.pkg == "com.miui.securitycenter" && it.cls.contains("AutoStart") })
        assertTrue(RomGuide.autostartSpecs(Rom.HARMONY).any { it.pkg == "com.huawei.systemmanager" && it.cls.contains("StartupNormalAppList") })
        assertTrue(RomGuide.autostartSpecs(Rom.MAGICOS).any { it.pkg == "com.hihonor.systemmanager" && it.cls.contains("Startup") })
        assertTrue(RomGuide.autostartSpecs(Rom.COLOROS).any { it.pkg.contains("safecenter") && it.cls.contains("StartupAppList") })
        assertTrue(RomGuide.autostartSpecs(Rom.ORIGINOS).any { it.pkg == "com.iqoo.secure" || it.pkg == "com.vivo.permissionmanager" })
        // 原生 / 三星没有直跳组件
        assertTrue(RomGuide.autostartSpecs(Rom.STOCK).isEmpty())
        assertTrue(RomGuide.autostartSpecs(Rom.ONEUI).isEmpty())
    }

    @Test fun tipsAreRomSpecificAndNonBlankForEveryStepAndRom() {
        for (rom in Rom.values()) {
            for (id in GuideStepId.values()) {
                assertTrue("空提示 $rom/$id zh", RomGuide.tip(id, rom, true).isNotBlank())
                assertTrue("empty tip $rom/$id en", RomGuide.tip(id, rom, false).isNotBlank())
            }
        }
        // 关键机型的关键词要落到提示里
        assertTrue(RomGuide.tip(GuideStepId.BATTERY, Rom.HYPEROS, true).contains("省电策略"))
        assertTrue(RomGuide.tip(GuideStepId.BATTERY, Rom.ORIGINOS, true).contains("后台耗电"))
        assertTrue(RomGuide.tip(GuideStepId.BATTERY, Rom.ONEUI, true).contains("不受限制"))
        assertTrue(RomGuide.tip(GuideStepId.AUTOSTART, Rom.HARMONY, true).contains("应用启动管理"))
        assertTrue(RomGuide.tip(GuideStepId.AUTOSTART, Rom.HYPEROS, true).contains("自启动管理"))
        assertTrue(RomGuide.tip(GuideStepId.ACCESSIBILITY, Rom.COLOROS, true).contains("无障碍"))
        assertTrue(RomGuide.tip(GuideStepId.ACCESSIBILITY, Rom.HARMONY, true).contains("辅助功能"))
        assertTrue(RomGuide.tip(GuideStepId.ACCESSIBILITY, Rom.STOCK, true).contains("无障碍"))
        // 中英文不同
        assertFalse(RomGuide.tip(GuideStepId.OVERLAY, Rom.STOCK, true) == RomGuide.tip(GuideStepId.OVERLAY, Rom.STOCK, false))
    }

    @Test fun catalogOrderAndGroups() {
        val visible = GuideCatalog.visibleSteps(Rom.HYPEROS)
        assertEquals("悬浮引导必须排第一（后面几步靠它浮卡）", GuideStepId.OVERLAY, visible.first().id)
        assertEquals(10, visible.size)
        assertEquals(9, GuideCatalog.visibleSteps(Rom.STOCK).size)
        assertTrue(visible.filter { it.group == GuideGroup.IN_APP }.map { it.id } == listOf(GuideStepId.AI_CONFIG, GuideStepId.MCP_SYNC))
        assertEquals(GuideGroup.SYSTEM, GuideCatalog.specOf(GuideStepId.AUTOSTART).group)
        assertEquals(10, GuideCatalog.visibleSteps(Rom.HYPEROS).size)
        // 每步都有标题 / 说明（中英）
        for (id in GuideStepId.values()) {
            assertTrue(GuideCatalog.title(id, true).isNotBlank() && GuideCatalog.title(id, false).isNotBlank())
            assertTrue(GuideCatalog.desc(id, true).isNotBlank() && GuideCatalog.desc(id, false).isNotBlank())
        }
    }

    @Test fun cardCaptionShowsPositionAndRomName() {
        val rom = RomIdentity(Rom.COLOROS, "OPPO ColorOS 15.0.1")
        val cap = GuideCatalog.cardCaption(rom, GuideStepId.NOTIFICATIONS, true)
        assertTrue(cap.contains("配置引导"))
        assertTrue(cap.contains("3/10"))
        assertTrue(cap.contains("OPPO ColorOS 15.0.1"))
        val en = GuideCatalog.cardCaption(rom, GuideStepId.NOTIFICATIONS, false)
        assertTrue(en.contains("Setup guide"))
        assertNotNull(GuideCatalog.indexIn(Rom.STOCK, GuideStepId.AUTOSTART).takeIf { it == -1 })
    }
}
