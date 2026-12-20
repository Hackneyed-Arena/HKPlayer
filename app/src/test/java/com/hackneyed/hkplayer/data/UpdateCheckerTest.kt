package com.hackneyed.hkplayer.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckerTest {

    @Test
    fun newerVersionsAreDetected() {
        assertTrue(UpdateChecker.isNewerVersion("1.2.0", "1.1.9"))
        assertTrue(UpdateChecker.isNewerVersion("2.0", "1.9.9"))
        assertTrue(UpdateChecker.isNewerVersion("1.0.1", "1.0"))
        assertFalse(UpdateChecker.isNewerVersion("1.0", "1.0"))
        assertFalse(UpdateChecker.isNewerVersion("1.0", "1.0.1"))
        assertFalse(UpdateChecker.isNewerVersion("0.9", "1.0"))
    }

    @Test
    fun tagsAreNormalized() {
        assertEquals("1.2.3", UpdateChecker.normalizeVersion("v1.2.3"))
        assertEquals("1.2.3", UpdateChecker.normalizeVersion("1.2.3"))
        assertEquals("1.2.3", UpdateChecker.normalizeVersion("v1.2.3-beta1"))
        assertNull(UpdateChecker.normalizeVersion("nightly"))
        assertNull(UpdateChecker.normalizeVersion(""))
    }

    @Test
    fun apkAssetMatchesTheDeviceAbi() {
        val assets = listOf(
            "app-armeabi-v7a-release.apk",
            "app-arm64-v8a-release.apk",
            "app-x86-release.apk",
            "app-x86_64-release.apk"
        )
        assertEquals(
            "app-arm64-v8a-release.apk",
            UpdateChecker.pickApkAsset(assets, listOf("arm64-v8a", "armeabi-v7a"))
        )
        assertEquals(
            "app-armeabi-v7a-release.apk",
            UpdateChecker.pickApkAsset(assets, listOf("armeabi-v7a"))
        )
        assertEquals(
            "app-x86_64-release.apk",
            UpdateChecker.pickApkAsset(assets, listOf("x86_64", "x86"))
        )
        // A 32-bit x86 device must not get the x86_64 APK just because the
        // names share a prefix.
        assertEquals(
            "app-x86-release.apk",
            UpdateChecker.pickApkAsset(assets.reversed(), listOf("x86"))
        )
        assertEquals(
            "app-universal.apk",
            UpdateChecker.pickApkAsset(listOf("app-universal.apk"), listOf("arm64-v8a"))
        )
        assertNull(UpdateChecker.pickApkAsset(listOf("notes.txt"), listOf("arm64-v8a")))
    }

    @Test
    fun apkAssetMatchesTheAppNamingConvention() {
        // Names produced at build time: HKPlayer-<version>-<abi>.apk
        val assets = listOf(
            "HKPlayer-1.0-armeabi-v7a.apk",
            "HKPlayer-1.0-arm64-v8a.apk",
            "HKPlayer-1.0-x86.apk",
            "HKPlayer-1.0-x86_64.apk"
        )
        assertEquals(
            "HKPlayer-1.0-arm64-v8a.apk",
            UpdateChecker.pickApkAsset(assets, listOf("arm64-v8a", "armeabi-v7a"))
        )
        assertEquals("HKPlayer-1.0-x86.apk", UpdateChecker.pickApkAsset(assets, listOf("x86")))
        assertEquals(
            "HKPlayer-1.0-x86_64.apk",
            UpdateChecker.pickApkAsset(assets, listOf("x86_64", "x86"))
        )
    }

    @Test
    fun changelogIsPlainText() {
        val body = """
            ## What's new

            - Fixed seeking on long movies
            * Cached thumbnails

            Center empty states
        """.trimIndent()
        assertEquals(
            listOf("Fixed seeking on long movies", "Cached thumbnails", "Center empty states"),
            UpdateChecker.changelogLines(body)
        )
    }
}
