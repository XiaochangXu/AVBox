package com.github.avbox.osc.player.engine.iso

import java.io.IOException
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BdavRetryDecisionTest {

    @Test
    fun notEscalatedByBdav_neverResets() {
        assertFalse(shouldResetIsoSessionOnHlsRetry(false, BdavSkipException()))
        assertFalse(shouldResetIsoSessionOnHlsRetry(false, IOException("network")))
        assertFalse(shouldResetIsoSessionOnHlsRetry(false, null))
    }

    @Test
    fun escalatedAndProbeMiss_resets() {
        assertTrue(shouldResetIsoSessionOnHlsRetry(true, BdavSkipException()))
    }

    @Test
    fun escalatedButRealBdavIoJitter_keepsSession() {
        assertFalse(shouldResetIsoSessionOnHlsRetry(true, IOException("connection reset")))
        assertFalse(shouldResetIsoSessionOnHlsRetry(true, IOException("bdav probe failed")))
        assertFalse(shouldResetIsoSessionOnHlsRetry(true, null))
    }

    @Test
    fun nestedCause_isDetected() {
        val wrapped = IOException("source error", IOException("wrap", BdavSkipException()))
        assertTrue(shouldResetIsoSessionOnHlsRetry(true, wrapped))
    }

    @Test
    fun causeLookupIsBounded() {
        var throwable: Throwable = BdavSkipException()
        repeat(6) { throwable = IOException("wrap", throwable) }
        assertFalse(throwableChainHasBdavSkip(throwable))
        assertTrue(throwableChainHasBdavSkip(throwable, maxDepth = 8))
    }
}
