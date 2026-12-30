package com.zhaoxi.app

import com.zhaoxi.app.update.UpdateChecker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckerTest {

    private val sample = """
    {
      "tag_name": "v1.0.2",
      "name": "Zhaoxi v1.0.2 · 朝夕正式版",
      "body": "## 更新\n- 修复若干问题\n- 新增徽章折叠",
      "html_url": "https://github.com/example/zhaoxi/releases/tag/v1.0.2",
      "draft": false,
      "prerelease": false,
      "published_at": "2026-12-23T00:00:00Z",
      "assets": [
        {"name": "checksums.txt", "size": 300, "browser_download_url": "https://github.com/example/zhaoxi/releases/download/v1.0.2/checksums.txt"},
        {"name": "zhaoxi-v1.0.2.apk", "size": 3011222, "digest": "sha256:ab12cd34ef56ab12cd34ef56ab12cd34ef56ab12cd34ef56ab12cd34ef56ab12", "browser_download_url": "https://github.com/example/zhaoxi/releases/download/v1.0.2/zhaoxi-v1.0.2.apk"}
      ]
    }
    """.trimIndent()

    @Test fun versionCompareNumeric() {
        assertTrue(UpdateChecker.compareVersions("v1.0.1", "1.0.0") > 0)
        assertTrue(UpdateChecker.compareVersions("1.10.0", "1.9.9") > 0)
        assertTrue(UpdateChecker.compareVersions("2.0", "1.9.9") > 0)
        assertEquals(0, UpdateChecker.compareVersions("v1.0.1", "1.0.1"))
        assertTrue(UpdateChecker.compareVersions("1.0.1", "1.0.2") < 0)
        assertTrue(UpdateChecker.compareVersions("1.0.1-beta", "1.0.1") == 0)
    }

    @Test fun newerOnlyWhenLatestGreater() {
        assertTrue(UpdateChecker.isNewer("v1.0.1", "1.0.0"))
        assertFalse(UpdateChecker.isNewer("v1.0.0", "1.0.0"))
        assertFalse(UpdateChecker.isNewer("v0.9.9", "1.0.0"))
    }

    @Test fun parseReleasePicksApkAsset() {
        val rel = UpdateChecker.parseRelease(sample)
        assertNotNull(rel)
        rel!!
        assertEquals("v1.0.2", rel.tag)
        assertEquals("1.0.2", rel.version)
        assertEquals(3011222L, rel.apkSize)
        assertTrue(rel.apkUrl.endsWith("zhaoxi-v1.0.2.apk"))
        assertEquals("ab12cd34ef56ab12cd34ef56ab12cd34ef56ab12cd34ef56ab12cd34ef56ab12", rel.apkSha256)
        assertTrue(rel.notes.contains("修复若干问题"))

        // v2.18.0 加固：按本机 ABI 选包，不受 Release 资产上传顺序影响；不传 ABI 保持取第一个（兼容 Matrix 下载器）
        val multiAbi = """
        {
          "tag_name": "v2.18.0",
          "draft": false,
          "prerelease": false,
          "assets": [
            {"name": "zhaoxi-v2.18.0.x86_64.apk", "size": 34902490, "browser_download_url": "https://github.com/example/zhaoxi/releases/download/v2.18.0/zhaoxi-v2.18.0.x86_64.apk"},
            {"name": "zhaoxi-v2.18.0.apk", "size": 34340912, "browser_download_url": "https://github.com/example/zhaoxi/releases/download/v2.18.0/zhaoxi-v2.18.0.apk"},
            {"name": "zhaoxi-v2.18.0-arm64.apk", "size": 34340913, "browser_download_url": "https://github.com/example/zhaoxi/releases/download/v2.18.0/zhaoxi-v2.18.0-arm64.apk"}
          ]
        }
        """.trimIndent()
        val armAbis = listOf("arm64-v8a", "armeabi-v7a", "armeabi")
        val x86Abis = listOf("x86_64")
        assertEquals("https://github.com/example/zhaoxi/releases/download/v2.18.0/zhaoxi-v2.18.0-arm64.apk", UpdateChecker.parseRelease(multiAbi, armAbis)!!.apkUrl)
        assertEquals("https://github.com/example/zhaoxi/releases/download/v2.18.0/zhaoxi-v2.18.0.apk", UpdateChecker.parseRelease(multiAbi.replace("zhaoxi-v2.18.0-arm64.apk", "zhaoxi-v2.18.0-arm64.apk.bak"), armAbis)!!.apkUrl)
        assertEquals("https://github.com/example/zhaoxi/releases/download/v2.18.0/zhaoxi-v2.18.0.x86_64.apk", UpdateChecker.parseRelease(multiAbi, x86Abis)!!.apkUrl)
        assertEquals("https://github.com/example/zhaoxi/releases/download/v2.18.0/zhaoxi-v2.18.0.x86_64.apk", UpdateChecker.parseRelease(multiAbi)!!.apkUrl)
        assertEquals(10_000, UpdateChecker.apkAbiMatchScore("zhaoxi-arm64-v8a.apk", armAbis))
        assertTrue(UpdateChecker.apkAbiMatchScore("zhaoxi-x86_64.apk", armAbis) < 0)
    }

    @Test fun autoCheckScheduleHonorsIntervalAndClockRollback() {
        val hour = 60 * 60 * 1000L
        assertTrue(UpdateChecker.isCheckDue(0L, 1_000L))
        assertTrue(UpdateChecker.isCheckDue(1_000L, 1_000L + UpdateChecker.AUTO_CHECK_INTERVAL_MS))
        assertFalse(UpdateChecker.isCheckDue(1_000L, 1_000L + hour))
        assertTrue(UpdateChecker.isCheckDue(5_000L, 4_000L))
    }

    @Test fun parseReleaseRejectsDraftAndMissingApk() {
        assertNull(UpdateChecker.parseRelease(sample.replace("\"draft\": false", "\"draft\": true")))
        assertNull(UpdateChecker.parseRelease(sample.replace("zhaoxi-v1.0.2.apk", "zhaoxi-v1.0.2.zip")))
        assertNull(UpdateChecker.parseRelease("not json"))
    }
}
