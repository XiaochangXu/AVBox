package com.github.avbox.osc.player.state

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NearEndRulesTest {

    @Test
    fun disabledEtNeverAdvances() {
        assertFalse(NearEndRules.shouldAdvance(100_000L, 120_000L, 0))
        assertFalse(NearEndRules.shouldAdvance(100_000L, 120_000L, -1))
    }

    @Test
    fun zeroPositionOrDurationNeverAdvances() {
        assertFalse(NearEndRules.shouldAdvance(0L, 120_000L, 30))
        assertFalse(NearEndRules.shouldAdvance(100_000L, 0L, 30))
    }

    @Test
    fun withinWindowAdvances() {
        assertTrue(NearEndRules.shouldAdvance(110_000L, 120_000L, 30))
    }

    @Test
    fun boundaryIsInclusive() {
        assertTrue(NearEndRules.shouldAdvance(90_000L, 120_000L, 30))
    }

    @Test
    fun outsideWindowDoesNotAdvance() {
        assertFalse(NearEndRules.shouldAdvance(89_999L, 120_000L, 30))
    }

    @Test
    fun reachedEndRejectsEarlyEof() {
        assertFalse(NearEndRules.reachedEnd(145_562L, 2_949_397L))
        assertFalse(NearEndRules.reachedEnd(0L, 2_949_397L))
        assertFalse(NearEndRules.reachedEnd(100_000L, 0L))
    }

    @Test
    fun reachedEndAcceptsTailWithinTolerance() {
        assertTrue(NearEndRules.reachedEnd(2_949_397L - 30_000L, 2_949_397L))
        assertTrue(NearEndRules.reachedEnd(2_949_397L, 2_949_397L))
    }

    @Test
    fun reachedEndShrinksToleranceForShortClips() {
        assertTrue(NearEndRules.reachedEnd(114_000L, 120_000L))
        assertFalse(NearEndRules.reachedEnd(113_000L, 120_000L))
    }

    @Test
    fun reachedEndKeepsMinimumToleranceOnTinyClips() {
        assertTrue(NearEndRules.reachedEnd(55_000L, 60_000L))
        assertFalse(NearEndRules.reachedEnd(54_999L, 60_000L))
    }
}
