package com.github.avbox.osc.util

object PlayerTime {

    @JvmStatic
    fun stringForTime(timeMs: Int): String {
        var ms = timeMs
        if (ms < 0) ms = 0
        val totalSeconds = ms / 1000
        val seconds = totalSeconds % 60
        val minutes = (totalSeconds / 60) % 60
        val hours = totalSeconds / 3600
        return if (hours > 0) {
            "$hours:${two(minutes)}:${two(seconds)}"
        } else {
            "${two(minutes)}:${two(seconds)}"
        }
    }

    private fun two(value: Int): String = value.toString().padStart(2, '0')
}
