package com.github.avbox.osc.ui.components

import kotlin.math.abs
import kotlin.math.roundToInt

fun argbToHsv(argb: Int): FloatArray {
    val r = (argb shr 16 and 0xFF) / 255f
    val g = (argb shr 8 and 0xFF) / 255f
    val b = (argb and 0xFF) / 255f
    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)
    val delta = max - min
    val h = when {
        delta == 0f -> 0f
        max == r -> 60f * (((g - b) / delta) % 6f)
        max == g -> 60f * ((b - r) / delta + 2f)
        else -> 60f * ((r - g) / delta + 4f)
    }
    return floatArrayOf(
        if (h < 0f) h + 360f else h,
        if (max == 0f) 0f else delta / max,
        max,
    )
}

fun hsvToArgb(hsv: FloatArray): Int {
    val h = if (hsv[0] >= 360f) 0f else hsv[0]
    val s = hsv[1].coerceIn(0f, 1f)
    val v = hsv[2].coerceIn(0f, 1f)
    val c = v * s
    val x = c * (1f - abs((h / 60f) % 2f - 1f))
    val m = v - c
    val red: Float
    val green: Float
    val blue: Float
    when ((h / 60f).toInt()) {
        0 -> { red = c; green = x; blue = 0f }
        1 -> { red = x; green = c; blue = 0f }
        2 -> { red = 0f; green = c; blue = x }
        3 -> { red = 0f; green = x; blue = c }
        4 -> { red = x; green = 0f; blue = c }
        else -> { red = c; green = 0f; blue = x }
    }
    val r = ((red + m) * 255f).roundToInt().coerceIn(0, 255)
    val g = ((green + m) * 255f).roundToInt().coerceIn(0, 255)
    val b = ((blue + m) * 255f).roundToInt().coerceIn(0, 255)
    return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
}
