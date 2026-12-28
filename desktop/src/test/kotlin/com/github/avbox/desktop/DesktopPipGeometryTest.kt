package com.github.avbox.desktop

import org.junit.Assert.assertEquals
import org.junit.Test
import java.awt.Rectangle

class DesktopPipGeometryTest {

    @Test
    fun anchoredBoundsStayInLogicalUnits() {
        val owner = Rectangle(21, 18, 1038, 627)

        val bounds = anchoredPipBounds(owner)

        assertEquals(555, bounds.x)
        assertEquals(132, bounds.y)
        assertEquals(480, bounds.width)
        assertEquals(270, bounds.height)
    }

    @Test
    fun roundedRegionUsesPhysicalPixels() {
        assertEquals(480, toPhysicalPixels(480, 1f))
        assertEquals(720, toPhysicalPixels(480, 1.5f))
        assertEquals(960, toPhysicalPixels(480, 2f))
        assertEquals(405, toPhysicalPixels(270, 1.5f))
        assertEquals(540, toPhysicalPixels(270, 2f))
    }
}
