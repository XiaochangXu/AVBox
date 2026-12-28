package com.github.avbox.desktop.python

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PyWireTest {

    @Test
    fun nonUtf8BytesSurviveTheB64Envelope() {
        val bytes = byteArrayOf(0xFF.toByte(), 0x00, 0xFE.toByte(), 0x80.toByte())
        val line = PyWire.encodeLine(mapOf("payload" to bytes))
        assertTrue("二进制必须走 \$b64 信封", line.contains("\$b64"))

        val decoded = PyWire.decodeLine(line)
        assertArrayEquals(bytes, decoded["payload"] as ByteArray)
    }

    @Test
    fun nestedContainersAreEncodedRecursively() {
        val request = mapOf(
            "id" to 7,
            "op" to "proxy",
            "params" to mapOf("do" to "get", "bin" to byteArrayOf(1, 2, 3)),
            "list" to listOf("a", null, 2),
        )
        val decoded = PyWire.decodeLine(PyWire.encodeLine(request))

        assertEquals(7, decoded["id"])
        assertEquals("proxy", decoded["op"])
        @Suppress("UNCHECKED_CAST")
        val params = decoded["params"] as Map<String, Any?>
        assertEquals("get", params["do"])
        assertArrayEquals(byteArrayOf(1, 2, 3), params["bin"] as ByteArray)
        @Suppress("UNCHECKED_CAST")
        val list = decoded["list"] as List<Any?>
        assertEquals("a", list[0])
        assertNull(list[1])
        assertEquals(2, list[2])
    }

    @Test
    fun plainJsonObjectsDoNotBecomeBytes() {
        val decoded = PyWire.decodeLine("""{"id":1,"ok":true,"result":{"a":"b"}}""")
        assertEquals(true, decoded["ok"])
        @Suppress("UNCHECKED_CAST")
        val result = decoded["result"] as Map<String, Any?>
        assertEquals("b", result["a"])
    }
}
