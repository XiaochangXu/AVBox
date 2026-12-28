package com.github.avbox.osc.player.danmu

import kotlin.math.sqrt

data class DanmuSpecialFrame(
    val x: Float,
    val y: Float,
    val alpha: Float,
    val rotateZ: Float,
    val rotateY: Float,
)

object DanmuMotion {

    fun frame(motion: SpecialMotion, elapsedMs: Long, scaleX: Float, scaleY: Float): DanmuSpecialFrame {
        val elapsed = elapsedMs.coerceAtLeast(0L)
        val alpha = alphaAt(motion, elapsed)
        val eased = progressAt(motion, elapsed)
        val path = motion.path
        val rawX: Float
        val rawY: Float
        if (path == null || path.size < 2) {
            rawX = motion.beginX + (motion.endX - motion.beginX) * eased
            rawY = motion.beginY + (motion.endY - motion.beginY) * eased
        } else {
            val point = pointOnPath(path, eased)
            rawX = point.first
            rawY = point.second
        }
        return DanmuSpecialFrame(
            x = rawX * scaleX,
            y = rawY * scaleY,
            alpha = alpha.coerceIn(0f, 1f),
            rotateZ = motion.rotateZ,
            rotateY = motion.rotateY,
        )
    }

    private fun alphaAt(motion: SpecialMotion, elapsedMs: Long): Float {
        if (motion.durationMs <= 0L || elapsedMs >= motion.durationMs) return motion.endAlpha
        val fraction = elapsedMs.toFloat() / motion.durationMs
        return motion.beginAlpha + (motion.endAlpha - motion.beginAlpha) * fraction
    }

    private fun progressAt(motion: SpecialMotion, elapsedMs: Long): Float {
        if (motion.translationDurationMs <= 0L) return 1f
        val moving = (elapsedMs - motion.translationDelayMs).coerceAtLeast(0L)
        if (moving >= motion.translationDurationMs) return 1f
        val fraction = moving.toFloat() / motion.translationDurationMs
        return if (motion.quadraticEaseOut) 1f - (1f - fraction) * (1f - fraction) else fraction
    }

    private fun pointOnPath(points: List<Pair<Float, Float>>, progress: Float): Pair<Float, Float> {
        var total = 0f
        for (index in 1 until points.size) {
            total += distance(points[index - 1], points[index])
        }
        if (total <= 0f) return points.first()
        val target = total * progress
        var walked = 0f
        for (index in 1 until points.size) {
            val from = points[index - 1]
            val to = points[index]
            val segment = distance(from, to)
            if (walked + segment >= target) {
                val fraction = if (segment <= 0f) 0f else (target - walked) / segment
                return from.first + (to.first - from.first) * fraction to
                    from.second + (to.second - from.second) * fraction
            }
            walked += segment
        }
        return points.last()
    }

    private fun distance(a: Pair<Float, Float>, b: Pair<Float, Float>): Float {
        val dx = b.first - a.first
        val dy = b.second - a.second
        return sqrt(dx * dx + dy * dy)
    }
}
