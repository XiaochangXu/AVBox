package com.github.avbox.osc.player.engine.iso

internal fun shouldResetIsoSessionOnHlsRetry(escalatedByBdav: Boolean, error: Throwable?): Boolean =
    escalatedByBdav && throwableChainHasBdavSkip(error)

internal fun throwableChainHasBdavSkip(error: Throwable?, maxDepth: Int = 6): Boolean {
    var current = error
    var depth = 0
    while (current != null && depth < maxDepth) {
        if (current is BdavSkipException) return true
        current = current.cause
        depth++
    }
    return false
}
