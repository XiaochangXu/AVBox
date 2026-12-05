package com.github.avbox.osc.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NetHooksTest {

    @Test
    fun setProxyListNotifiesClientsInvalidator() {
        var calls = 0
        HttpClients.clientsInvalidator = { calls++ }
        try {
            HttpClients.setProxyList(null)
        } finally {
            HttpClients.clientsInvalidator = null
        }
        assertEquals(1, calls)
    }

    @Test
    fun superParseProxyGoesThroughLoaderOnly() {
        assertNull(StreamProxy.proxy(mapOf("go" to "SuperParse", "flag" to "f", "url" to "u")))
        StreamProxy.superParseLoader = { flag, url -> arrayOf<Any?>(200, flag, url) }
        try {
            val result = StreamProxy.proxy(mapOf("go" to "SuperParse", "flag" to "f", "url" to "u"))
            assertEquals(200, result?.get(0))
            assertEquals("f", result?.get(1))
            assertEquals("u", result?.get(2))
        } finally {
            StreamProxy.superParseLoader = null
        }
    }
}
