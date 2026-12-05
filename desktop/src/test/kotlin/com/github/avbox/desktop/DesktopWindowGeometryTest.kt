package com.github.avbox.desktop

import com.github.avbox.osc.util.KV
import com.github.avbox.shared.core.PlatformEnv
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

class DesktopWindowGeometryTest {

    private val root = File(System.getProperty("java.io.tmpdir"), "avbox-window-" + System.nanoTime())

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
    fun saveThenLoadRestoresGeometry() {
        val geometry = WindowGeometry(120, 90, 1440, 900)
        DesktopWindowGeometry.save(geometry, maximized = false)

        val restored = DesktopWindowGeometry.load(1f)

        assertEquals(geometry, restored.geometry)
        assertFalse(restored.maximized)
    }

    @Test
    fun maximizedFlagSurvivesRestart() {
        DesktopWindowGeometry.save(WindowGeometry(120, 90, 1440, 900), maximized = true)

        assertTrue(DesktopWindowGeometry.load(1f).maximized)
    }

    @Test
    fun sizeBelowMinimumIsClamped() {
        DesktopWindowGeometry.save(WindowGeometry(100, 100, 200, 100), maximized = false)

        val restored = DesktopWindowGeometry.load(1f)

        assertTrue("宽度必须被抬到下限", restored.geometry.width >= 960)
        assertTrue("高度必须被抬到下限", restored.geometry.height >= 540)
    }

    @Test
    fun offScreenPositionFallsBackInsideScreen() {
        DesktopWindowGeometry.save(WindowGeometry(99_999, 99_999, 1280, 720), maximized = false)

        val restored = DesktopWindowGeometry.load(1f)

        assertTrue("越界位置必须回落", restored.geometry.x < 99_999)
        assertTrue("越界位置必须回落", restored.geometry.y < 99_999)
    }

    @Test
    fun firstLaunchCentersDefaultSize() {
        val restored = DesktopWindowGeometry.load(1f)

        assertEquals(1230, restored.geometry.width)
        assertEquals(780, restored.geometry.height)
        assertFalse(restored.maximized)
    }
}
