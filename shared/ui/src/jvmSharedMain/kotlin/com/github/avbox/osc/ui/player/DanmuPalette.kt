package com.github.avbox.osc.ui.player

internal object DanmuPalette {

    private val COLORS = arrayOf(
        "#ffffff", "#70f3ff", "#44cef6", "#3eede7", "#00e079", "#2edfa3",
        "#bce672", "#fff143", "#ffa631", "#ff7500", "#ff4e20", "#ff2d51",
        "#ef7a82", "#ff0097", "#b0a4e3", "#4b5cc4",
    )

    fun seededColor(seed: Int): Int {
        val index = (seed and Int.MAX_VALUE) % COLORS.size
        return parseHexColor(COLORS[index])
    }

    private fun parseHexColor(hex: String): Int {
        val value = hex.removePrefix("#").toLongOrNull(16) ?: 0L
        return (0xFF000000L or (value and 0xFFFFFFL)).toInt()
    }
}
