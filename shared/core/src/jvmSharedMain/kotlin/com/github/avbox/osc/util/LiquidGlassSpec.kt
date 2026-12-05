package com.github.avbox.osc.util

object LiquidGlassSpec {
    const val DEFAULT_BLUR_DP = 5f

    const val DEFAULT_DISTORTION_DP = 30f

    const val DEFAULT_TRANSLUCENCY = 0.5f

    const val DEFAULT_DISPERSION = true

    val BLUR_RANGE: ClosedFloatingPointRange<Float> = 0f..40f

    val DISTORTION_RANGE: ClosedFloatingPointRange<Float> = 0f..30f

    val TRANSLUCENCY_RANGE: ClosedFloatingPointRange<Float> = 0f..1f
}
