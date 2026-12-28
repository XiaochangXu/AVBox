package com.github.avbox.osc.player.danmu

import org.junit.Assert.assertEquals
import org.junit.Test

class DanmuMotionTest {

    private fun motion(
        beginX: Float = 0f,
        beginY: Float = 0f,
        endX: Float = 0f,
        endY: Float = 0f,
        beginAlpha: Float = 1f,
        endAlpha: Float = 1f,
        durationMs: Long = 1000L,
        translationDurationMs: Long = 1000L,
        translationDelayMs: Long = 0L,
        rotateZ: Float = 0f,
        rotateY: Float = 0f,
        quadraticEaseOut: Boolean = false,
        path: List<Pair<Float, Float>>? = null,
    ) = SpecialMotion(
        beginX = beginX,
        beginY = beginY,
        endX = endX,
        endY = endY,
        beginAlpha = beginAlpha,
        endAlpha = endAlpha,
        durationMs = durationMs,
        translationDurationMs = translationDurationMs,
        translationDelayMs = translationDelayMs,
        rotateZ = rotateZ,
        rotateY = rotateY,
        quadraticEaseOut = quadraticEaseOut,
        path = path,
    )

    @Test
    fun alphaInterpolatesLinearly() {
        val frame = DanmuMotion.frame(motion(beginAlpha = 0f, endAlpha = 1f), 500L, 1f, 1f)
        assertEquals(0.5f, frame.alpha, 0.001f)
    }

    @Test
    fun alphaHoldsEndAfterDuration() {
        val frame = DanmuMotion.frame(motion(beginAlpha = 0.2f, endAlpha = 0.9f), 4000L, 1f, 1f)
        assertEquals(0.9f, frame.alpha, 0.001f)
    }

    @Test
    fun positionInterpolatesLinearly() {
        val frame = DanmuMotion.frame(motion(endX = 100f), 500L, 1f, 1f)
        assertEquals(50f, frame.x, 0.001f)
    }

    @Test
    fun translationDelayHoldsStartPosition() {
        val frame = DanmuMotion.frame(
            motion(endX = 100f, translationDelayMs = 500L),
            200L,
            1f,
            1f,
        )
        assertEquals(0f, frame.x, 0.001f)
    }

    @Test
    fun translationStopsAtDuration() {
        val frame = DanmuMotion.frame(
            motion(endX = 100f, translationDurationMs = 400L),
            800L,
            1f,
            1f,
        )
        assertEquals(100f, frame.x, 0.001f)
    }

    @Test
    fun quadraticEaseOutEasesPosition() {
        val frame = DanmuMotion.frame(
            motion(endX = 100f, quadraticEaseOut = true),
            500L,
            1f,
            1f,
        )
        assertEquals(75f, frame.x, 0.001f)
    }

    @Test
    fun pathOverridesLinearEndpoints() {
        val frame = DanmuMotion.frame(
            motion(endX = 999f, path = listOf(0f to 0f, 100f to 0f)),
            500L,
            1f,
            1f,
        )
        assertEquals(50f, frame.x, 0.001f)
    }

    @Test
    fun pathInterpolatesAcrossSegments() {
        val frame = DanmuMotion.frame(
            motion(path = listOf(0f to 0f, 10f to 0f, 10f to 10f)),
            750L,
            1f,
            1f,
        )
        assertEquals(10f, frame.x, 0.001f)
        assertEquals(5f, frame.y, 0.001f)
    }

    @Test
    fun singlePointPathFallsBackToLinear() {
        val frame = DanmuMotion.frame(
            motion(endX = 100f, path = listOf(3f to 4f)),
            500L,
            1f,
            1f,
        )
        assertEquals(50f, frame.x, 0.001f)
    }

    @Test
    fun scaleAppliedToPosition() {
        val frame = DanmuMotion.frame(
            motion(beginX = 10f, beginY = 20f, endX = 10f, endY = 20f),
            500L,
            2f,
            3f,
        )
        assertEquals(20f, frame.x, 0.001f)
        assertEquals(60f, frame.y, 0.001f)
    }

    @Test
    fun rotationPassedThrough() {
        val frame = DanmuMotion.frame(motion(rotateZ = 45f, rotateY = 30f), 0L, 1f, 1f)
        assertEquals(45f, frame.rotateZ, 0.001f)
        assertEquals(30f, frame.rotateY, 0.001f)
    }

    @Test
    fun negativeElapsedClampsToStart() {
        val frame = DanmuMotion.frame(motion(beginAlpha = 0.1f, endAlpha = 0.5f), -500L, 1f, 1f)
        assertEquals(0.1f, frame.alpha, 0.001f)
    }
}
