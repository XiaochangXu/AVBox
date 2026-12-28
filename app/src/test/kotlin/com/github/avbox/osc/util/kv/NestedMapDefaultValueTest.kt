package com.github.avbox.osc.util.kv

import com.github.avbox.osc.util.kvcodec.KVDecoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class NestedMapDefaultValueTest {

    @Test
    fun rawHashMapDefault_degradesInnerMapType() {
        val decoder = KVDecoder()
        decoder.setRegistry(KVKeySpec())
        val stored = HashMap<String, HashMap<String, String>>()
        stored["api"] = hashMapOf("site" to "1")
        val raw = decoder.encode(stored)

        val byDefault = decoder.decode("checked_sources_for_search", raw, HashMap<String, HashMap<String, String>>())
        val inner = requireNotNull((byDefault as Map<*, *>)["api"]) { "default branch inner map missing" }
        assertNotEquals("裸 HashMap 默认值下内层不应是 HashMap 的精确实现", HashMap::class.java, inner.javaClass)

        val byRegistry = decoder.decode<HashMap<String, HashMap<String, String>>?>(
            "checked_sources_for_search",
            raw,
            null,
        )
        val registered = requireNotNull((byRegistry as Map<*, *>)["api"]) { "registry branch inner map missing" }
        assertEquals("走登记表读取时内层必须是 HashMap 的精确实现", HashMap::class.java, registered.javaClass)
    }
}
