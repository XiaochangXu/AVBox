package com.github.avbox.desktop

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DesktopSkipRulesTest {

    @Test
    fun startTakenInFirstHalf() {
        assertEquals(10, DesktopSkipRules.startSeconds(10_000, 100_000))
    }

    @Test
    fun startIgnoredInSecondHalf() {
        assertNull(DesktopSkipRules.startSeconds(60_000, 100_000))
    }

    @Test
    fun startAcceptedAtHalfPoint() {
        assertEquals(50, DesktopSkipRules.startSeconds(50_000, 100_000))
    }

    @Test
    fun endTakenInSecondHalf() {
        assertEquals(10, DesktopSkipRules.endSeconds(90_000, 100_000))
    }

    @Test
    fun endIgnoredInFirstHalf() {
        assertNull(DesktopSkipRules.endSeconds(40_000, 100_000))
    }

    @Test
    fun endIgnoredWithoutDuration() {
        assertNull(DesktopSkipRules.endSeconds(10_000, 0))
    }

    @Test
    fun endAtLastFrameClearsMark() {
        assertEquals(0, DesktopSkipRules.endSeconds(100_000, 100_000))
    }
}
