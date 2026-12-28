package com.github.avbox.desktop

import org.junit.Assert.assertEquals
import org.junit.Test

class ResumePositionTest {

    @Test
    fun noResumeWhenNothingSaved() {
        assertEquals(0L, clampResumePosition(0L, DURATION))
    }

    @Test
    fun resumesMidVideo() {
        assertEquals(MID, clampResumePosition(MID, DURATION))
    }

    @Test
    fun ignoresResumeAtEnd() {
        assertEquals(0L, clampResumePosition(DURATION, DURATION))
    }

    @Test
    fun ignoresResumeInsideEndGuard() {
        assertEquals(0L, clampResumePosition(DURATION - 1_000L, DURATION))
    }

    @Test
    fun resumesJustOutsideEndGuard() {
        val saved = DURATION - RESUME_END_GUARD_MS - 1L
        assertEquals(saved, clampResumePosition(saved, DURATION))
    }

    @Test
    fun keepsSavedWhenDurationUnknown() {
        assertEquals(MID, clampResumePosition(MID, 0L))
    }

    private companion object {

        private const val DURATION = 14_543_073L

        private const val MID = 3_600_000L
    }
}
