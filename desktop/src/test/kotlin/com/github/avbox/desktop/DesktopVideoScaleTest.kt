package com.github.avbox.desktop

import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.KVKeys
import com.github.avbox.shared.core.PlatformEnv
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class DesktopVideoScaleTest {

    private val root = File(System.getProperty("java.io.tmpdir"), "avbox-video-scale-" + System.nanoTime())

    @Before
    fun setUp() {
        DesktopPlatformEnv.install(root)
        KV.install(PlatformEnv.current().store)
    }

    @After
    fun tearDown() {
        root.deleteRecursively()
    }

    @Test
    fun slotsFollowAndroidOrder() {
        assertEquals(
            listOf("Default", "Ratio16x9", "Ratio4x3", "Fill", "Original", "Crop"),
            DesktopVideoScale.entries.map { it.stored },
        )
    }

    @Test
    fun originalNeverUpscalesButDownscalesLargeSources() {
        assertEquals("downscale-big", DesktopVideoScale.Original.unscaled)
        assertTrue(DesktopVideoScale.Original.keepAspect)
        assertEquals("0", DesktopVideoScale.Original.panscan)
    }

    @Test
    fun fillStretchesWhileCropZooms() {
        assertFalse(DesktopVideoScale.Fill.keepAspect)
        assertEquals("0", DesktopVideoScale.Fill.panscan)
        assertTrue(DesktopVideoScale.Crop.keepAspect)
        assertEquals("1", DesktopVideoScale.Crop.panscan)
    }

    @Test
    fun onlyOriginalTurnsOffScaling() {
        val unscaled = DesktopVideoScale.entries.filter { it.unscaled != "no" }
        assertEquals(listOf(DesktopVideoScale.Original), unscaled)
    }

    @Test
    fun parseIgnoresUnknownValues() {
        assertNull(DesktopVideoScale.parse(null))
        assertNull(DesktopVideoScale.parse(""))
        assertNull(DesktopVideoScale.parse("Bogus"))
        assertEquals(DesktopVideoScale.Original, DesktopVideoScale.parse("Original"))
        assertEquals(DesktopVideoScale.Crop, DesktopVideoScale.parse("Crop"))
    }

    @Test
    fun currentFallsBackToDefault() {
        assertEquals(DesktopVideoScale.Default, DesktopVideoScale.current())
        KV.put(KVKeys.DESKTOP_VIDEO_SCALE, "Crop")
        assertEquals(DesktopVideoScale.Crop, DesktopVideoScale.current())
        KV.put(KVKeys.DESKTOP_VIDEO_SCALE, "Bogus")
        assertEquals(DesktopVideoScale.Default, DesktopVideoScale.current())
    }
}
