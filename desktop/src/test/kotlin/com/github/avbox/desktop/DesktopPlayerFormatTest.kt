package com.github.avbox.desktop

import org.junit.Assert.assertEquals
import org.junit.Test

class DesktopPlayerFormatTest {

    @Test
    fun formatsPositionUnderOneHour() {
        assertEquals("00:00", formatTime(0))
        assertEquals("01:05", formatTime(65_000))
        assertEquals("59:59", formatTime(3_599_000))
    }

    @Test
    fun formatsPositionOverOneHour() {
        assertEquals("1:01:05", formatTime(3_665_000))
    }

    @Test
    fun clampsNegativePosition() {
        assertEquals("00:00", formatTime(-5_000))
    }

    @Test
    fun formatsSpeedWithOneDecimalFallback() {
        assertEquals("1.0x", formatSpeed(1.0f))
        assertEquals("2.0x", formatSpeed(2.0f))
        assertEquals("1.25x", formatSpeed(1.25f))
        assertEquals("1.5x", formatSpeed(1.5f))
    }

    @Test
    fun capsRenderTargetToFullHd() {
        val target = MpvSwTarget.fit(3840, 2160, 3840, 2160)
        assertEquals(1920, target.width)
        assertEquals(1080, target.height)
    }

    @Test
    fun keepsSmallRenderTarget() {
        val target = MpvSwTarget.fit(640, 360, 640, 360)
        assertEquals(640, target.width)
        assertEquals(360, target.height)
        assertEquals(640 * 4, target.strideBytes())
        assertEquals(640 * 4 * 360, target.byteCount())
    }

    @Test
    fun letterboxesWideVideoIntoSquareBox() {
        val target = MpvSwTarget.fit(600, 600, 1920, 1080)
        assertEquals(600, target.width)
        assertEquals(338, target.height)
    }

    @Test
    fun letterboxesTallVideoIntoWideBox() {
        val target = MpvSwTarget.fit(640, 360, 1080, 1920)
        assertEquals(203, target.width)
        assertEquals(360, target.height)
    }

    @Test
    fun fallsBackForUnknownSize() {
        val target = MpvSwTarget.fit(0, 0, 0, 0)
        assertEquals(640, target.width)
        assertEquals(360, target.height)
    }
}
