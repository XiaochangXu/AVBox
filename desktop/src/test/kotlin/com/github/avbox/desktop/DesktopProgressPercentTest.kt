package com.github.avbox.desktop

import org.junit.Assert.assertEquals
import org.junit.Test

class DesktopProgressPercentTest {

    @Test
    fun unknownDurationYieldsMinusOne() {
        assertEquals(-1, progressPercent(0, 0))
        assertEquals(-1, progressPercent(120_000, 0))
        assertEquals(-1, progressPercent(120_000, -1))
    }

    @Test
    fun reportsWholePercent() {
        assertEquals(0, progressPercent(0, 1_000))
        assertEquals(50, progressPercent(500, 1_000))
        assertEquals(99, progressPercent(999, 1_000))
        assertEquals(100, progressPercent(1_000, 1_000))
    }

    @Test
    fun keepsOverrunVisible() {
        assertEquals(120, progressPercent(1_200, 1_000))
    }

    @Test
    fun largeDurationsDoNotOverflow() {
        assertEquals(52, progressPercent(3_120_000, 6_000_000))
    }
}
