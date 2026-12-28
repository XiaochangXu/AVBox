package com.github.avbox.osc.sourcedata

import java.util.LinkedHashMap

class DetailMemoryCache(
    private val ttlMs: Long = DEFAULT_TTL_MS,
    private val capacity: Int = DEFAULT_CAPACITY,
    private val clock: () -> Long = { System.currentTimeMillis() },
) {

    private class Entry(val body: String, val at: Long)

    private val entries = object : LinkedHashMap<String, Entry>(capacity, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Entry>): Boolean =
            size > capacity
    }

    @Synchronized
    fun get(key: String): String? {
        val entry = entries[key] ?: return null
        if (clock() - entry.at > ttlMs) {
            entries.remove(key)
            return null
        }
        return entry.body
    }

    @Synchronized
    fun put(key: String, body: String) {
        if (body.isEmpty()) return
        entries[key] = Entry(body, clock())
    }

    @Synchronized
    fun invalidate(key: String) {
        entries.remove(key)
    }

    @Synchronized
    fun clear() {
        entries.clear()
    }

    @Synchronized
    fun size(): Int = entries.size

    companion object {
        const val DEFAULT_TTL_MS = 60_000L
        const val DEFAULT_CAPACITY = 8

        fun key(sourceKey: String?, urlid: String): String = sourceKey.orEmpty() + "|" + urlid
    }
}
