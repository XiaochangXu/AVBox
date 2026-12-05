package com.github.avbox.osc.player.danmu

import kotlin.math.abs

class DanmuClock(
    private val trackGainPerSecond: Double = TRACK_GAIN_PER_SECOND,
    private val hardDriftMs: Double = HARD_DRIFT_MS,
) {

    private var basePositionMs = 0L

    private var baseNanos = 0L

    private var baseSpeed = 1f

    private var baseValid = false

    private var advancing = false

    private var frozenMs = 0L

    private var correctionMs = 0.0

    private var lastFrameNanos = 0L

    private var lastValueMs = 0L

    fun sample(positionMs: Long, advancing: Boolean, speed: Float, frameNanos: Long): Long {
        if (!advancing) {
            if (this.advancing) frozenMs = (extrapolatedAt(frameNanos) + correctionMs).toLong()
            this.advancing = false
            baseValid = false
            correctionMs = 0.0
            lastFrameNanos = frameNanos
            lastValueMs = frozenMs
            return frozenMs
        }
        if (!this.advancing || !baseValid) {
            rebase(positionMs, frameNanos, speed)
        } else if (speed != baseSpeed) {
            retune(frameNanos, speed)
        }
        this.advancing = true
        val extrapolated = extrapolatedAt(frameNanos)
        trackDrift(positionMs, frameNanos, extrapolated)
        lastFrameNanos = frameNanos
        return advanceTo((extrapolated + correctionMs).toLong().coerceAtLeast(0L))
    }

    fun positionAt(frameNanos: Long): Long {
        if (!baseValid) return frozenMs
        return advanceTo((extrapolatedAt(frameNanos) + correctionMs).toLong().coerceAtLeast(0L))
    }

    fun seek(positionMs: Long, frameNanos: Long) {
        basePositionMs = positionMs.coerceAtLeast(0L)
        baseNanos = frameNanos
        baseValid = true
        advancing = true
        frozenMs = basePositionMs
        correctionMs = 0.0
        lastFrameNanos = frameNanos
        lastValueMs = basePositionMs
    }

    fun reset() {
        basePositionMs = 0L
        baseNanos = 0L
        baseSpeed = 1f
        baseValid = false
        advancing = false
        frozenMs = 0L
        correctionMs = 0.0
        lastFrameNanos = 0L
        lastValueMs = 0L
    }

    private fun advanceTo(valueMs: Long): Long {
        val next = if (valueMs > lastValueMs) valueMs else lastValueMs
        lastValueMs = next
        return next
    }

    private fun extrapolatedAt(frameNanos: Long): Long {
        if (!baseValid) return frozenMs
        val elapsedMs = (frameNanos - baseNanos) / 1_000_000.0
        return (basePositionMs + elapsedMs * baseSpeed).toLong()
    }

    private fun rebase(positionMs: Long, frameNanos: Long, speed: Float, resetMonotonic: Boolean = true) {
        basePositionMs = positionMs
        baseNanos = frameNanos
        baseSpeed = speed
        baseValid = true
        lastFrameNanos = frameNanos
        correctionMs = 0.0
        if (resetMonotonic) lastValueMs = positionMs
    }

    private fun retune(frameNanos: Long, speed: Float) {
        basePositionMs = extrapolatedAt(frameNanos)
        baseNanos = frameNanos
        baseSpeed = speed
        baseValid = true
        lastFrameNanos = frameNanos
    }

    private fun trackDrift(actualMs: Long, frameNanos: Long, extrapolated: Long) {
        if (lastFrameNanos == 0L) return
        if (actualMs <= 0L) return
        val drift = actualMs - (extrapolated + correctionMs)
        if (abs(drift) > hardDriftMs) {
            rebase(actualMs, frameNanos, baseSpeed, false)
            return
        }
        val deltaSeconds = ((frameNanos - lastFrameNanos) / 1_000_000_000.0).coerceAtMost(0.1)
        correctionMs += drift * trackGainPerSecond * deltaSeconds
    }

    companion object {

        private const val TRACK_GAIN_PER_SECOND = 0.3

        private const val HARD_DRIFT_MS = 2000.0
    }
}
