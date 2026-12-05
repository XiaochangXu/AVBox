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

class DesktopContentPrefsTest {

    private val root = File(System.getProperty("java.io.tmpdir"), "avbox-content-prefs-" + System.nanoTime())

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
    fun keyNeedsSourceAndVodId() {
        assertNull(DesktopContentPrefs.key(null, "42"))
        assertNull(DesktopContentPrefs.key("demo", null))
        assertNull(DesktopContentPrefs.key("", ""))
        assertEquals("demo|42", DesktopContentPrefs.key("demo", "42"))
    }

    @Test
    fun decodeAndSpeedHaveNoValueBeforeAnyWrite() {
        assertNull(DesktopContentPrefs.decode("demo|1"))
        assertNull(DesktopContentPrefs.speed("demo|1"))
        assertNull(DesktopContentPrefs.scale("demo|1"))
        assertNull(DesktopContentPrefs.decode(null))
        assertNull(DesktopContentPrefs.speed(null))
        assertNull(DesktopContentPrefs.scale(null))
    }

    @Test
    fun storesScalePerSourceAndVod() {
        DesktopContentPrefs.setScale("demo|1", DesktopVideoScale.Original)
        DesktopContentPrefs.setScale("demo|2", DesktopVideoScale.Crop)

        assertEquals(DesktopVideoScale.Original, DesktopContentPrefs.scale("demo|1"))
        assertEquals(DesktopVideoScale.Crop, DesktopContentPrefs.scale("demo|2"))
        assertNull(DesktopContentPrefs.scale("other|1"))
    }

    @Test
    fun scaleIsIndependentFromDecodeAndSpeed() {
        DesktopContentPrefs.setDecode("demo|1", false)
        DesktopContentPrefs.setSpeed("demo|1", 1.5f)
        assertNull(DesktopContentPrefs.scale("demo|1"))

        DesktopContentPrefs.setScale("demo|1", DesktopVideoScale.Ratio4x3)
        assertEquals(DesktopVideoScale.Ratio4x3, DesktopContentPrefs.scale("demo|1"))
        assertEquals(false, DesktopContentPrefs.decode("demo|1"))
        assertEquals(1.5f, DesktopContentPrefs.speed("demo|1") ?: 0f, 0.0001f)
    }

    @Test
    fun unknownStoredScaleDegradesToNoValue() {
        KV.put(KVKeys.DESKTOP_CONTENT_PREFS, "{\"demo|1\":{\"sc\":\"Bogus\"}}")
        assertNull(DesktopContentPrefs.scale("demo|1"))
    }

    @Test
    fun clearListedKeysDropsOnlyThoseEntries() {
        DesktopContentPrefs.setDecode("demo|1", false)
        DesktopContentPrefs.setScale("demo|2", DesktopVideoScale.Crop)
        DesktopContentPrefs.setDecode("demo|3", true)

        DesktopContentPrefs.clearAll(listOf("demo|1", "demo|2", "missing|9", ""))

        assertNull(DesktopContentPrefs.decode("demo|1"))
        assertNull(DesktopContentPrefs.scale("demo|2"))
        assertEquals(true, DesktopContentPrefs.decode("demo|3"))
    }

    @Test
    fun clearListedKeysIgnoresEmptyInput() {
        DesktopContentPrefs.setDecode("demo|1", false)
        DesktopContentPrefs.clearAll(emptyList())
        assertEquals(false, DesktopContentPrefs.decode("demo|1"))
    }

    @Test
    fun hasFlagsTrackOnlyExplicitFields() {
        assertFalse(DesktopContentPrefs.hasDecode("demo|1"))
        assertFalse(DesktopContentPrefs.hasScale("demo|1"))

        DesktopContentPrefs.setDecode("demo|1", false)
        assertTrue(DesktopContentPrefs.hasDecode("demo|1"))
        assertFalse(DesktopContentPrefs.hasScale("demo|1"))

        DesktopContentPrefs.setScale("demo|1", DesktopVideoScale.Crop)
        assertTrue(DesktopContentPrefs.hasScale("demo|1"))

        assertFalse(DesktopContentPrefs.hasDecode("other|1"))
        assertFalse(DesktopContentPrefs.hasScale(null))
    }

    @Test
    fun speedAloneDoesNotPinDecodeOrScale() {
        DesktopContentPrefs.setSpeed("demo|1", 1.5f)
        assertFalse(DesktopContentPrefs.hasDecode("demo|1"))
        assertFalse(DesktopContentPrefs.hasScale("demo|1"))
    }

    @Test
    fun storesDecodeAndSpeedPerSourceAndVod() {
        DesktopContentPrefs.setDecode("demo|1", false)
        DesktopContentPrefs.setSpeed("demo|1", 1.25f)
        DesktopContentPrefs.setDecode("demo|2", true)
        DesktopContentPrefs.setSpeed("demo|2", 2f)

        assertEquals(false, DesktopContentPrefs.decode("demo|1"))
        assertEquals(1.25f, DesktopContentPrefs.speed("demo|1") ?: 0f, 0.0001f)
        assertEquals(true, DesktopContentPrefs.decode("demo|2"))
        assertEquals(2f, DesktopContentPrefs.speed("demo|2") ?: 0f, 0.0001f)
        assertNull(DesktopContentPrefs.decode("other|1"))
        assertNull(DesktopContentPrefs.speed("other|1"))
    }

    @Test
    fun decodeAndSpeedAreIndependentFields() {
        DesktopContentPrefs.setSpeed("demo|1", 1.5f)
        assertNull(DesktopContentPrefs.decode("demo|1"))
        DesktopContentPrefs.setDecode("demo|1", false)
        assertEquals(1.5f, DesktopContentPrefs.speed("demo|1") ?: 0f, 0.0001f)
        assertEquals(false, DesktopContentPrefs.decode("demo|1"))
    }

    @Test
    fun rejectsInvalidSpeed() {
        DesktopContentPrefs.setSpeed("demo|1", 0f)
        DesktopContentPrefs.setSpeed("demo|1", -1f)
        DesktopContentPrefs.setSpeed("demo|1", Float.NaN)
        assertNull(DesktopContentPrefs.speed("demo|1"))
    }

    @Test
    fun clearRemovesOnlyTargetContent() {
        DesktopContentPrefs.setDecode("demo|1", false)
        DesktopContentPrefs.setSpeed("demo|1", 1.5f)
        DesktopContentPrefs.setScale("demo|1", DesktopVideoScale.Fill)
        DesktopContentPrefs.setDecode("demo|2", true)
        DesktopContentPrefs.setScale("demo|2", DesktopVideoScale.Crop)

        DesktopContentPrefs.clear("demo|1")

        assertNull(DesktopContentPrefs.decode("demo|1"))
        assertNull(DesktopContentPrefs.speed("demo|1"))
        assertNull(DesktopContentPrefs.scale("demo|1"))
        assertEquals(true, DesktopContentPrefs.decode("demo|2"))
        assertEquals(DesktopVideoScale.Crop, DesktopContentPrefs.scale("demo|2"))
    }

    @Test
    fun clearAllRemovesEveryContent() {
        DesktopContentPrefs.setDecode("demo|1", false)
        DesktopContentPrefs.setSpeed("demo|2", 2f)
        DesktopContentPrefs.setScale("demo|3", DesktopVideoScale.Original)

        DesktopContentPrefs.clearAll()

        assertNull(DesktopContentPrefs.decode("demo|1"))
        assertNull(DesktopContentPrefs.speed("demo|2"))
        assertNull(DesktopContentPrefs.scale("demo|3"))
    }

    @Test
    fun ignoresWriteWithoutKey() {
        DesktopContentPrefs.setDecode(null, false)
        DesktopContentPrefs.setSpeed("", 2f)
        assertNull(DesktopContentPrefs.decode(""))
        assertNull(DesktopContentPrefs.speed(null))
    }

    @Test
    fun globalDecodeReadsSharedKey() {
        assertEquals(true, DesktopContentPrefs.globalDecode())
        KV.put(KVKeys.DESKTOP_HWDEC, false)
        assertEquals(false, DesktopContentPrefs.globalDecode())
    }
}
