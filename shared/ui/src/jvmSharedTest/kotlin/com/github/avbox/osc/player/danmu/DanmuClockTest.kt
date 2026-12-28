package com.github.avbox.osc.player.danmu

import org.junit.Assert.assertEquals
import org.junit.Test

class DanmuClockTest {

    private val second = 1_000_000_000L

    @Test
    fun advancesAtNormalSpeed() {
        val clock = DanmuClock()
        assertEquals(0L, clock.sample(0L, true, 1f, second))
        assertEquals(1000L, clock.sample(1000L, true, 1f, 2 * second))
        assertEquals(2000L, clock.sample(2000L, true, 1f, 3 * second))
    }

    @Test
    fun advancesAtDoubleSpeed() {
        val clock = DanmuClock()
        assertEquals(0L, clock.sample(0L, true, 2f, second))
        assertEquals(2000L, clock.sample(2000L, true, 2f, 2 * second))
    }

    @Test
    fun pauseFreezesAtExtrapolatedPosition() {
        val clock = DanmuClock()
        clock.sample(0L, true, 1f, second)
        clock.sample(1000L, true, 1f, 2 * second)
        assertEquals(2000L, clock.sample(2000L, false, 1f, 3 * second))
        assertEquals(2000L, clock.sample(2000L, false, 1f, 4 * second))
    }

    @Test
    fun resumeContinuesFromFrozenPosition() {
        val clock = DanmuClock()
        clock.sample(0L, true, 1f, second)
        clock.sample(2000L, false, 1f, 2 * second)
        assertEquals(2000L, clock.sample(2000L, true, 1f, 3 * second))
        assertEquals(3000L, clock.sample(3000L, true, 1f, 4 * second))
    }

    @Test
    fun driftIsCorrectedGradually() {
        val clock = DanmuClock()
        clock.sample(0L, true, 1f, second)
        assertEquals(1015L, clock.sample(1500L, true, 1f, 2 * second))
    }

    @Test
    fun hardDriftRebases() {
        val clock = DanmuClock()
        clock.sample(0L, true, 1f, second)
        clock.sample(5000L, true, 1f, 2 * second)
        assertEquals(5000L, clock.positionAt(2 * second))
        assertEquals(6000L, clock.sample(6000L, true, 1f, 3 * second))
    }

    @Test
    fun speedChangeRetunesAtCurrentPosition() {
        val clock = DanmuClock()
        clock.sample(0L, true, 1f, second)
        assertEquals(1000L, clock.sample(1000L, true, 2f, 2 * second))
        assertEquals(3000L, clock.sample(3000L, true, 2f, 3 * second))
    }

    @Test
    fun seekSetsNewBase() {
        val clock = DanmuClock()
        clock.sample(0L, true, 1f, second)
        clock.seek(30_000L, 2 * second)
        assertEquals(30_000L, clock.positionAt(2 * second))
        assertEquals(31_000L, clock.positionAt(3 * second))
    }

    @Test
    fun positionAtWithoutBaseReturnsFrozen() {
        val clock = DanmuClock()
        assertEquals(0L, clock.positionAt(second))
    }

    @Test
    fun resetClearsState() {
        val clock = DanmuClock()
        clock.sample(0L, true, 2f, second)
        clock.reset()
        assertEquals(0L, clock.sample(0L, true, 1f, second))
    }
}
