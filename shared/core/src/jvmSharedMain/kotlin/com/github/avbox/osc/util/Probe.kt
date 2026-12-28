package com.github.avbox.osc.util

import com.github.avbox.shared.core.beginTraceSection
import com.github.avbox.shared.core.endTraceSection

import java.util.concurrent.atomic.AtomicInteger

object Probe {

    private val frameKvCalls = AtomicInteger()

    @JvmStatic
    fun <T> step(label: String, block: () -> T): T {
        if (!AppLog.debugEnabled) return block()
        val startedAt = System.nanoTime()
        val result = block()
        AppLog.i("echo-boot " + label + " dt=" + (System.nanoTime() - startedAt) / 1_000_000L + "ms")
        return result
    }

    @JvmStatic
    fun countKvCall() {
        if (!AppLog.debugEnabled) return
        frameKvCalls.incrementAndGet()
    }

    @JvmStatic
    fun measure(owner: Any, label: String, block: () -> Unit) {
        if (!AppLog.debugEnabled) {
            block()
            return
        }
        val startedAt = System.nanoTime()
        val callsBefore = frameKvCalls.get()
        try {
            block()
        } finally {
            val elapsedMs = (System.nanoTime() - startedAt) / 1000000.0
            val calls = frameKvCalls.get() - callsBefore
            AppLog.i("echo-frame kv:" + owner.javaClass.simpleName + "." + label + " dt=" + elapsedMs + "ms calls=" + calls)
        }
    }

    private inline fun <T> span(section: String, block: () -> T): T {
        if (!AppLog.debugEnabled) return block()
        beginTraceSection(section)
        try {
            return block()
        } finally {
            endTraceSection()
        }
    }

    @JvmStatic
    fun trace(section: String, block: () -> Unit) {
        span(section, block)
    }

    @JvmStatic
    fun <T> call(section: String, block: () -> T): T {
        return span(section, block)
    }
}
