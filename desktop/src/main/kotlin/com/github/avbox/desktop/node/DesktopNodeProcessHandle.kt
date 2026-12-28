package com.github.avbox.desktop.node

import java.io.Closeable

interface DesktopNodeProcessHandle : Closeable {

    fun ensurePort(timeoutMs: Long = DEFAULT_START_TIMEOUT_MS): Int

    fun isRunning(): Boolean

    fun stop()

    companion object {
        const val DEFAULT_START_TIMEOUT_MS = 60_000L
    }
}
