package com.github.avbox.osc.data

import com.github.avbox.osc.bean.VodInfo

class WatchHistoryTracker(
    private val thresholdMs: Long = THRESHOLD_MS,
    private val touchIntervalMs: Long = TOUCH_INTERVAL_MS,
) {

    enum class Action { WRITE, TOUCH }

    data class Result(
        val action: Action? = null,
        val sourceKey: String = "",
        val vod: VodInfo? = null,
        val nextDelayMs: Long? = null,
    )

    private var token: String? = null
    private var accumulatedMs = 0L
    private var segmentStartMs = NO_SEGMENT
    private var recorded = false
    private var lastTouchAt = 0L

    @Synchronized
    fun update(
        token: String?,
        sourceKey: String?,
        vod: VodInfo?,
        playing: Boolean,
        nowMs: Long,
    ): Result {
        val resolvedKey = if (vod != null) HistoryWriter.resolveWriteKey(sourceKey, vod) else ""
        if (token.isNullOrEmpty() || vod == null || vod.id.isNullOrEmpty() || resolvedKey.isEmpty()) {
            reset()
            return Result()
        }
        if (this.token != token) {
            this.token = token
            accumulatedMs = 0L
            segmentStartMs = NO_SEGMENT
            recorded = false
            lastTouchAt = 0L
        }
        if (!playing) {
            val folded = segmentStartMs >= 0L
            if (folded) {
                accumulatedMs += (nowMs - segmentStartMs).coerceAtLeast(0L)
                segmentStartMs = NO_SEGMENT
            }
            if (folded && recorded && nowMs - lastTouchAt >= PAUSE_TOUCH_MIN_INTERVAL_MS) {
                lastTouchAt = nowMs
                return Result(action = Action.TOUCH, sourceKey = resolvedKey, vod = vod)
            }
            return Result()
        }
        if (segmentStartMs < 0L) segmentStartMs = nowMs
        val totalMs = accumulatedMs + (nowMs - segmentStartMs).coerceAtLeast(0L)
        if (!recorded) {
            if (totalMs >= thresholdMs) {
                recorded = true
                lastTouchAt = nowMs
                return Result(action = Action.WRITE, sourceKey = resolvedKey, vod = vod)
            }
            return Result(nextDelayMs = (thresholdMs - totalMs).coerceAtLeast(1L))
        }
        if (nowMs - lastTouchAt >= touchIntervalMs) {
            lastTouchAt = nowMs
            return Result(action = Action.TOUCH, sourceKey = resolvedKey, vod = vod)
        }
        return Result()
    }

    @Synchronized
    fun reset() {
        token = null
        accumulatedMs = 0L
        segmentStartMs = NO_SEGMENT
        recorded = false
        lastTouchAt = 0L
    }

    companion object {
        const val THRESHOLD_MS = 3_000L
        const val TOUCH_INTERVAL_MS = 60_000L
        private const val PAUSE_TOUCH_MIN_INTERVAL_MS = 5_000L
        private const val NO_SEGMENT = -1L
    }
}
