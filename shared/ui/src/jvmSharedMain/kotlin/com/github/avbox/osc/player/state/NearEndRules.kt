package com.github.avbox.osc.player.state

object NearEndRules {

    fun shouldAdvance(positionMs: Long, durationMs: Long, skipEndSeconds: Int): Boolean {
        if (positionMs == 0L || durationMs == 0L) return false
        if (skipEndSeconds <= 0) return false
        return positionMs + skipEndSeconds * 1000L >= durationMs
    }

    fun reachedEnd(positionMs: Long, durationMs: Long): Boolean {
        if (positionMs <= 0L || durationMs <= 0L) return false
        val tolerance = minOf(END_TOLERANCE_MS, maxOf(END_TOLERANCE_MIN_MS, durationMs / 20))
        return positionMs >= durationMs - tolerance
    }

    private const val END_TOLERANCE_MS = 30_000L

    private const val END_TOLERANCE_MIN_MS = 5_000L
}
