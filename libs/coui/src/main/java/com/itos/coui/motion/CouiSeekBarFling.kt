package com.itos.coui.motion

import android.view.Choreographer
import kotlin.math.abs

/** COUI SeekBar 单轴惯性。歌曲条启用原厂边界约束，普通 Slider 自行处理端点。 */
internal class CouiSeekBarFling {
    private var frame: Choreographer.FrameCallback? = null

    fun start(
        position: Float,
        velocity: Float,
        frameSeconds: Float,
        endPosition: Float? = null,
        onFrame: (position: Float, velocity: Float) -> Boolean,
        onEnd: () -> Unit,
    ) {
        cancel()
        val choreographer = Choreographer.getInstance()
        var x = position
        var speed = velocity
        val damping = 1f / (1f + 15f * frameSeconds)
        val edge = endPosition?.let { EdgeConstraint(it, position, velocity, frameSeconds) }
        val callback = object : Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                speed *= damping
                val next = x + speed * frameSeconds
                x = edge?.advance(x, next, damping) ?: next
                val keepGoing = onFrame(x, speed)
                if (frame !== this) return
                if (keepGoing && (abs(speed) >= 0.1f || edge != null && abs(edge.target - x) >= 0.1f)) {
                    choreographer.postFrameCallback(this)
                } else {
                    frame = null
                    onEnd()
                }
            }
        }
        frame = callback
        choreographer.postFrameCallback(callback)
    }

    fun cancel() {
        frame?.let { Choreographer.getInstance().removeFrameCallback(it) }
        frame = null
    }

    // 原厂碰撞模式 4 使用同位置的两个物体。主物体决定越界，下一帧取辅助物体的约束解。
    private class EdgeConstraint(
        private val end: Float,
        position: Float,
        private var velocity: Float,
        private val dt: Float,
    ) {
        private val omega = 2.8f * 6.2831855f
        private val stiffnessStep = dt * omega * omega
        private val inverseMassTerm = 1f / (1f + dt * (2f * omega + stiffnessStep))
        private var outside = false
        var target = position
            private set

        fun advance(position: Float, freePosition: Float, damping: Float): Float {
            // 单位质量、单轴和临界阻尼下，原厂软约束的冲量方程可直接求解。
            velocity = (velocity * damping - stiffnessStep * (position - target)) * inverseMassTerm
            val next = if (outside) position + velocity * dt else freePosition
            if (!outside) target = freePosition.coerceIn(0f, end)
            outside = freePosition < 0f || freePosition > end
            return next
        }
    }
}
