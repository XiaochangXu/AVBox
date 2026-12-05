package com.github.avbox.osc.util

object SpiderInitWatch {

    private const val WINDOW_MS = 800L

    @Volatile
    private var startAt = 0L

    @Volatile
    private var endAt = 0L

    private fun nowMs(): Long = System.nanoTime() / 1_000_000L

    fun begin() {
        startAt = nowMs()
    }

    fun end() {
        endAt = nowMs()
    }

    fun inWindow(): Boolean {
        val now = nowMs()
        return (startAt != 0L && now - startAt <= WINDOW_MS) || (endAt != 0L && now - endAt <= WINDOW_MS)
    }
}
