package com.hypericon.studio.cache

import com.hypericon.studio.model.IconMode
import com.hypericon.studio.model.IconStyleConfig
import com.hypericon.studio.model.InstalledApp
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class IconDiskCacheTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun getAndPut_returnsHitAndInvalidatesWhenVersionCodeChanges() {
        var now = 10_000L
        val cache = IconDiskCache(tempFolder.root, maxStyleDirs = 3, nowMsProvider = { now })
        val style = IconStyleConfig(mode = IconMode.DARK)

        val appV1 = InstalledApp(
            packageName = "com.example.chat",
            activityName = "com.example.chat.MainActivity",
            label = "Chat",
            versionCode = 100L,
            lastUpdateTime = 1_000L
        )
        val payloadV1 = byteArrayOf(1, 2, 3, 4, 5)

        assertNull(cache.get(appV1, style))
        cache.put(appV1, style, payloadV1)

        val hitV1 = cache.get(appV1, style)
        assertNotNull(hitV1)
        assertArrayEquals(payloadV1, hitV1)
        assertTrue(cache.cacheSizeBytes() >= payloadV1.size.toLong())

        // App updates to versionCode = 101 -> miss on v2, put v2 cleans up stale v1 file
        val appV2 = appV1.copy(versionCode = 101L, lastUpdateTime = 2_000L)
        val payloadV2 = byteArrayOf(9, 8, 7, 6)
        assertNull(cache.get(appV2, style))

        now += 1_000L
        cache.put(appV2, style, payloadV2)

        assertArrayEquals(payloadV2, cache.get(appV2, style))
        assertNull("Old versionCode entry should be cleaned up", cache.get(appV1, style))
        assertEquals(payloadV2.size.toLong(), cache.cacheSizeBytes())

        cache.clearAll()
        assertEquals(0L, cache.cacheSizeBytes())
    }

    @Test
    fun put_moreThanThreeStyles_evictsLeastRecentlyUsedStyleDirectory() {
        var now = 100_000L
        val cache = IconDiskCache(tempFolder.root, maxStyleDirs = 3, nowMsProvider = { now })
        val app = InstalledApp("com.example.app", "com.example.app.Main", "App", versionCode = 1L, lastUpdateTime = 1L)

        val style1 = IconStyleConfig(mode = IconMode.DARK)
        val style2 = IconStyleConfig(mode = IconMode.TINTED, tintHue = 10f, tintIntensity = 0.7f)
        val style3 = IconStyleConfig(mode = IconMode.TINTED, tintHue = 120f, tintIntensity = 0.7f)
        val style4 = IconStyleConfig(mode = IconMode.TINTED, tintHue = 240f, tintIntensity = 0.7f)

        cache.put(app, style1, byteArrayOf(1))
        now += 2_000L
        cache.put(app, style2, byteArrayOf(2))
        now += 2_000L
        cache.put(app, style3, byteArrayOf(3))

        // Touch style1 so style2 becomes the oldest (LRU)
        now += 2_000L
        assertNotNull(cache.get(app, style1))

        // Adding style4 must evict style2, keeping style1, style3, style4
        now += 2_000L
        cache.put(app, style4, byteArrayOf(4))

        assertEquals(3, cache.styleDirectoryCount())
        assertNotNull(cache.get(app, style1))
        assertNull("LRU style2 should have been evicted", cache.get(app, style2))
        assertNotNull(cache.get(app, style3))
        assertNotNull(cache.get(app, style4))
    }
}
