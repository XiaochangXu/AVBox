package com.github.avbox.desktop

import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.KVKeys
import com.github.avbox.shared.core.PlatformEnv
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class DesktopSkipMarksTest {

    private val root = File(System.getProperty("java.io.tmpdir"), "avbox-skip-marks-" + System.nanoTime())

    @Before
    fun setUp() {
        DesktopPlatformEnv.install(root)
        KV.install(PlatformEnv.current().store)
        DesktopSkipMarks.clearAll()
    }

    @After
    fun tearDown() {
        root.deleteRecursively()
    }

    @Test
    fun emptyKeyAndEmptyStoreYieldZero() {
        assertEquals(0, DesktopSkipMarks.startSeconds(null))
        assertEquals(0, DesktopSkipMarks.endSeconds(null))
        assertEquals(0, DesktopSkipMarks.startSeconds(""))
        assertEquals(0, DesktopSkipMarks.endSeconds("demo|1"))
    }

    @Test
    fun marksAreReadableRightAfterWrite() {
        DesktopSkipMarks.setStart("demo|1", 90)
        DesktopSkipMarks.setEnd("demo|1", 120)
        assertEquals(90, DesktopSkipMarks.startSeconds("demo|1"))
        assertEquals(120, DesktopSkipMarks.endSeconds("demo|1"))
        assertEquals(0, DesktopSkipMarks.startSeconds("demo|2"))
    }

    @Test
    fun clearingEndKeepsStart() {
        DesktopSkipMarks.setStart("demo|1", 90)
        DesktopSkipMarks.setEnd("demo|1", 120)
        DesktopSkipMarks.setEnd("demo|1", 0)
        assertEquals(90, DesktopSkipMarks.startSeconds("demo|1"))
        assertEquals(0, DesktopSkipMarks.endSeconds("demo|1"))
    }

    @Test
    fun resetDropsOnlyTargetKey() {
        DesktopSkipMarks.setEnd("demo|1", 60)
        DesktopSkipMarks.setEnd("demo|2", 30)
        DesktopSkipMarks.reset("demo|1")
        assertEquals(0, DesktopSkipMarks.endSeconds("demo|1"))
        assertEquals(30, DesktopSkipMarks.endSeconds("demo|2"))
    }

    @Test
    fun clearAllDropsEveryKeyAndStaysWritable() {
        DesktopSkipMarks.setEnd("demo|1", 60)
        DesktopSkipMarks.clearAll()
        assertEquals(0, DesktopSkipMarks.endSeconds("demo|1"))
        DesktopSkipMarks.setEnd("demo|2", 15)
        assertEquals(15, DesktopSkipMarks.endSeconds("demo|2"))
    }

    @Test
    fun clearOwnersDropsOnlyListedKeys() {
        DesktopSkipMarks.setEnd("demo|1", 60)
        DesktopSkipMarks.setEnd("demo|2", 30)
        DesktopSkipMarks.clearOwners(listOf("demo|1", null, ""))
        assertEquals(0, DesktopSkipMarks.endSeconds("demo|1"))
        assertEquals(30, DesktopSkipMarks.endSeconds("demo|2"))
    }

    @Test
    fun externalStoreWriteIsPickedUp() {
        DesktopSkipMarks.setEnd("demo|1", 60)
        KV.put(KVKeys.DESKTOP_SKIP_MARKS, "{\"demo|1\":{\"et\":11}}")
        assertEquals(11, DesktopSkipMarks.endSeconds("demo|1"))
        KV.put(KVKeys.DESKTOP_SKIP_MARKS, "")
        assertEquals(0, DesktopSkipMarks.endSeconds("demo|1"))
    }

    @Test
    fun skipRulesRejectWrongHalf() {
        assertNull(DesktopSkipRules.startSeconds(600_000, 1_000_000))
        assertNull(DesktopSkipRules.endSeconds(400_000, 1_000_000))
        assertEquals(100, DesktopSkipRules.startSeconds(100_000, 1_000_000))
        assertEquals(400, DesktopSkipRules.endSeconds(600_000, 1_000_000))
    }
}
