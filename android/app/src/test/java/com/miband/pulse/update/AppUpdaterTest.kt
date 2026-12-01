package com.miband.pulse.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdaterTest {

    @Test
    fun `parseManifestJson decodes mirrors sha256 and releaseHistory`() {
        val raw = """
            {
              "versionCode": 5,
              "versionName": "1.4.0",
              "forceUpdate": true,
              "sha256": "ABCDEF0123456789",
              "repoUrl": "https://github.com/LEFTX1/miband-obs-live",
              "changelog": "最新更新",
              "releaseHistory": [
                { "versionCode": 5, "versionName": "1.4.0", "notes": "支持双向推流" },
                { "versionCode": 4, "versionName": "1.3.0", "notes": "修复广播提前开启适配" },
                { "versionCode": 2, "versionName": "1.1.0", "notes": "初版云更新" }
              ],
              "apkMirrors": [
                "https://ghfast.top/https://example.com/app.apk",
                "https://example.com/app.apk"
              ],
              "fallbackPageUrl": "https://github.com/LEFTX1/miband-obs-live/releases"
            }
        """.trimIndent()

        val manifest = AppUpdater.parseManifestJson(raw)
        assertEquals(5L, manifest.versionCode)
        assertEquals("1.4.0", manifest.versionName)
        assertTrue(manifest.forceUpdate)
        assertEquals("abcdef0123456789", manifest.sha256)
        assertEquals(2, manifest.apkMirrors.size)
        assertEquals(3, manifest.releaseHistory.size)

        // User jumping from v2 -> v5 gets merged notes for v5 and v4 only (not v2)
        val merged = manifest.buildMergedSummary(currentVersionCode = 2L)
        assertEquals(2, merged.skippedCount)
        assertTrue(merged.mergedChangelog.contains("【v1.4.0】"))
        assertTrue(merged.mergedChangelog.contains("【v1.3.0】"))
        assertFalse(merged.mergedChangelog.contains("【v1.1.0】"))
    }
}
