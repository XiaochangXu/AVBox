package com.github.avbox.osc.sourcedata

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class Base64TextTest {

    @Test
    fun decodesBase64ToleratingLineBreaks() {
        assertArrayEquals("hello".toByteArray(), decodeBase64("aGVs\nbG8="))
    }

    @Test
    fun decodesUrlSafeBase64WithoutPadding() {
        val raw = byteArrayOf(-1, -2, -3)
        val encoded = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(raw)
        assertArrayEquals(raw, decodeBase64Url(encoded))
    }

    @Test
    fun encodesWithoutLineBreaks() {
        val raw = ByteArray(200) { it.toByte() }
        val text = encodeBase64(raw)
        assertFalse("encode must not wrap lines", text.contains("\n"))
        assertArrayEquals(raw, decodeBase64(text))
    }
}
