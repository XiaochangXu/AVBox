package com.github.avbox.osc.player.danmu

import java.util.Collections

class DanmuEntry(
    val item: DanmuItem,
    val lane: Int,
    val startMs: Long,
    val durationMs: Long,
    val width: Float,
    val speed: Float,
)

class DanmuTimeline(
    private val items: List<DanmuItem>,
    private val config: Config,
    startPositionMs: Long = 0L,
) {

    data class Config(
        val maxLine: Int,
        val scrollDurationMs: Long,
        val viewportWidth: Float,
        val widthOf: (DanmuItem) -> Float,
        val fixedDurationMs: Long = FIXED_DURATION_MS,
        val gapPx: Float = GAP_PX,
    )

    private class LaneState(
        val startMs: Long,
        val durationMs: Long,
        val width: Float,
        val speed: Float,
    )

    private val laneCount = config.maxLine.coerceAtLeast(1)

    private val scrollLanes = arrayOfNulls<LaneState>(laneCount)

    private val topFreeAt = LongArray(laneCount) { Long.MIN_VALUE }

    private val active = ArrayList<DanmuEntry>()

    private val activeView: List<DanmuEntry> = Collections.unmodifiableList(active)

    private var cursor = 0

    private var started = false

    private var lastPositionMs = Long.MIN_VALUE

    private val maxDurationMs: Long = run {
        var max = maxOf(config.scrollDurationMs, config.fixedDurationMs)
        for (item in items) {
            val duration = item.special?.durationMs ?: continue
            if (duration > max) max = duration
        }
        max.coerceAtLeast(1L)
    }

    init {
        if (startPositionMs > 0L) {
            seekTo(startPositionMs)
        } else {
            resetTo(0L)
        }
    }

    fun seekTo(positionMs: Long) {
        started = true
        resetTo(positionMs)
    }

    fun activeAt(positionMs: Long): List<DanmuEntry> {
        if (!started) {
            seekTo(positionMs)
        } else if (lastPositionMs - positionMs > SEEK_BACKWARD_MS) {
            seekTo(positionMs)
        } else {
            lastPositionMs = positionMs
        }
        while (cursor < items.size && items[cursor].timeMs <= positionMs) {
            val item = items[cursor]
            cursor++
            enter(item)
        }
        var index = active.size - 1
        while (index >= 0) {
            val entry = active[index]
            if (positionMs >= entry.startMs + entry.durationMs) active.removeAt(index)
            index--
        }
        return activeView
    }

    private fun resetTo(positionMs: Long) {
        active.clear()
        scrollLanes.fill(null)
        topFreeAt.fill(Long.MIN_VALUE)
        lastPositionMs = positionMs
        val from = positionMs - maxDurationMs
        var index = 0
        while (index < items.size && items[index].timeMs < from) index++
        cursor = index
    }

    fun nextTimeMs(): Long? = if (cursor < items.size) items[cursor].timeMs else null

    fun xAt(entry: DanmuEntry, positionMs: Long): Float {
        val elapsed = (positionMs - entry.startMs).coerceAtLeast(0L).toFloat()
        return when (entry.item.mode) {
            DanmuMode.SCROLL_RL -> config.viewportWidth - entry.speed * elapsed
            DanmuMode.SCROLL_LR -> -entry.width + entry.speed * elapsed
            else -> (config.viewportWidth - entry.width) / 2f
        }
    }

    fun laneTop(lane: Int, lineHeight: Float): Float = lane * lineHeight

    private fun enter(item: DanmuItem) {
        when (item.mode) {
            DanmuMode.SCROLL_RL, DanmuMode.SCROLL_LR -> enterScroll(item)
            DanmuMode.TOP -> enterTop(item)
            DanmuMode.SPECIAL -> {
                val duration = (item.special?.durationMs ?: config.fixedDurationMs).coerceAtLeast(1L)
                active.add(DanmuEntry(item, -1, item.timeMs, duration, 0f, 0f))
            }
            DanmuMode.BOTTOM -> Unit
        }
    }

    private fun enterScroll(item: DanmuItem) {
        val duration = config.scrollDurationMs
        if (duration <= 0L || config.viewportWidth <= 0f) return
        val width = config.widthOf(item)
        if (width <= 0f) return
        val speed = (config.viewportWidth + width) / duration
        val lane = findScrollLane(item.timeMs, speed) ?: return
        scrollLanes[lane] = LaneState(item.timeMs, duration, width, speed)
        active.add(DanmuEntry(item, lane, item.timeMs, duration, width, speed))
    }

    private fun enterTop(item: DanmuItem) {
        val lane = findTopLane(item.timeMs) ?: return
        topFreeAt[lane] = item.timeMs + config.fixedDurationMs
        active.add(DanmuEntry(item, lane, item.timeMs, config.fixedDurationMs, config.widthOf(item), 0f))
    }

    private fun findScrollLane(startMs: Long, speed: Float): Int? {
        for (lane in 0 until laneCount) {
            val last = scrollLanes[lane] ?: return lane
            if (canFollow(last, startMs, speed)) return lane
        }
        return null
    }

    private fun canFollow(last: LaneState, startMs: Long, speed: Float): Boolean {
        val elapsed = startMs - last.startMs
        if (elapsed < 0L) return false
        val traveled = last.speed * elapsed
        if (traveled < last.width + config.gapPx) return false
        val remaining = last.durationMs - elapsed
        if (remaining <= 0L) return true
        if (speed <= last.speed) return true
        val gap = traveled - last.width - config.gapPx
        return gap / (speed - last.speed) >= remaining
    }

    private fun findTopLane(startMs: Long): Int? {
        for (lane in 0 until laneCount) {
            if (topFreeAt[lane] <= startMs) return lane
        }
        return null
    }

    companion object {

        const val FIXED_DURATION_MS = 3800L

        private const val GAP_PX = 8f

        private const val SEEK_BACKWARD_MS = 800L
    }
}
