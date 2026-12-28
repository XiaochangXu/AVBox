package com.github.avbox.osc.sourcedata

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DetailMemoryCacheTest {

    private var now = 1_000L

    private fun cache(capacity: Int = 8, ttlMs: Long = 60_000L): DetailMemoryCache =
        DetailMemoryCache(ttlMs = ttlMs, capacity = capacity, clock = { now })

    @Test
    fun keyJoinsSourceAndId() {
        assertEquals("src|42", DetailMemoryCache.key("src", "42"))
        assertEquals("|42", DetailMemoryCache.key(null, "42"))
    }

    @Test
    fun hitReturnsBodyWithinTtl() {
        val cache = cache(ttlMs = 100)
        cache.put("k", "body")
        now += 100
        assertEquals("body", cache.get("k"))
    }

    @Test
    fun expiredEntryReturnsNull() {
        val cache = cache(ttlMs = 100)
        cache.put("k", "body")
        now += 101
        assertNull(cache.get("k"))
        assertEquals(0, cache.size())
    }

    @Test
    fun emptyBodyIsNotCached() {
        val cache = cache()
        cache.put("k", "")
        assertNull(cache.get("k"))
        assertEquals(0, cache.size())
    }

    @Test
    fun evictsLeastRecentlyUsed() {
        val cache = cache(capacity = 2)
        cache.put("a", "1")
        cache.put("b", "2")
        assertEquals("1", cache.get("a"))
        cache.put("c", "3")
        assertNull(cache.get("b"))
        assertEquals("1", cache.get("a"))
        assertEquals("3", cache.get("c"))
    }

    @Test
    fun invalidateDropsEntry() {
        val cache = cache()
        cache.put("k", "body")
        cache.invalidate("k")
        assertNull(cache.get("k"))
    }

    @Test
    fun clearDropsAllEntries() {
        val cache = cache()
        cache.put("a", "1")
        cache.put("b", "2")
        cache.clear()
        assertEquals(0, cache.size())
    }
}
