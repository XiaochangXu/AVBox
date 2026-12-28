package com.github.avbox.desktop

import java.util.concurrent.atomic.AtomicReference

internal object DesktopDetailFailure {

    private const val MAX_AGE_MS = 120_000L

    private class Entry(val siteKey: String, val message: String, val at: Long)

    private val entry = AtomicReference<Entry?>(null)

    fun record(siteKey: String?, message: String?) {
        val key = siteKey.orEmpty()
        val text = message.orEmpty().trim()
        if (key.isEmpty() || text.isEmpty()) return
        entry.set(Entry(key, text, System.currentTimeMillis()))
    }

    fun consume(siteKey: String?): String? {
        val current = entry.get() ?: return null
        if (!siteKey.isNullOrEmpty() && current.siteKey != siteKey) return null
        if (System.currentTimeMillis() - current.at > MAX_AGE_MS) {
            entry.compareAndSet(current, null)
            return null
        }
        return if (entry.compareAndSet(current, null)) current.message else null
    }

    fun clear() {
        entry.set(null)
    }
}
