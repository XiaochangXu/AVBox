package com.github.avbox.desktop.python

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PyClientTest {

    @Test
    fun repliesAreCorrelatedByIdAndDecoded() {
        val process = FakePyProcess { request -> listOf(replyTo(request, "pong")) }
        val client = PyClient(process)
        try {
            val reply = client.call("ping")

            assertTrue(reply.ok)
            assertEquals("pong", reply.result)
            assertTrue("请求必须带 op", process.written.single().contains("\"op\":\"ping\""))
        } finally {
            client.close()
        }
    }

    @Test
    fun staleRepliesWithForeignIdsAreSkipped() {
        val process = FakePyProcess { request ->
            listOf(
                replyTo(org.json.JSONObject(request.toString()).put("rid", request.getInt("rid") + 500), "stale"),
                replyTo(request, "fresh"),
            )
        }
        val client = PyClient(process)
        try {
            val reply = client.call("home", mapOf("handle" to "h1"))

            assertEquals("fresh", reply.result)
        } finally {
            client.close()
        }
    }

    @Test
    fun failedRepliesExposeErrorText() {
        val process = FakePyProcess { request ->
            listOf(replyTo(request, null, ok = false, error = "unknown handle: h9"))
        }
        val client = PyClient(process)
        try {
            val reply = client.call("home", mapOf("handle" to "h9"))

            assertFalse(reply.ok)
            assertEquals("unknown handle: h9", reply.error)
        } finally {
            client.close()
        }
    }

    @Test
    fun binaryResultIsDecodedFromB64Envelope() {
        val process = FakePyProcess { request ->
            listOf("""{"rid":${request.getInt("rid")},"ok":true,"result":{"${PyWire.B64_KEY}":"/wD+gA=="}}""")
        }
        val client = PyClient(process)
        try {
            val reply = client.call("proxy")

            assertArrayEquals(
                byteArrayOf(0xFF.toByte(), 0x00, 0xFE.toByte(), 0x80.toByte()),
                reply.result as ByteArray,
            )
        } finally {
            client.close()
        }
    }

    @Test
    fun byteArrayParamsGoOutAsB64() {
        val process = FakePyProcess { request -> listOf(replyTo(request, "ok")) }
        val client = PyClient(process)
        try {
            client.call("proxy", mapOf("params" to byteArrayOf(0x00, 0xFF.toByte())))
            assertTrue(process.written.single().contains("\$b64"))
        } finally {
            client.close()
        }
    }

    @Test(expected = PyTimeoutException::class)
    fun missingReplyTimesOut() {
        val process = FakePyProcess { emptyList() }
        val client = PyClient(process)
        try {
            client.call("home", timeoutMs = 150)
        } finally {
            client.close()
        }
    }

    @Test(expected = PyProcessDeadException::class)
    fun closedStreamFailsFast() {
        val process = FakePyProcess { emptyList() }
        val client = PyClient(process)
        try {
            process.endStream()
            Thread.sleep(50)
            client.call("home", timeoutMs = 500)
        } finally {
            client.close()
        }
    }

    @Test
    fun playParamNamedIdSurvivesTheEnvelope() {
        val process = FakePyProcess { request -> listOf(replyTo(request, request.toString())) }
        val client = PyClient(process)
        try {
            val playId = "xfy-abc/def@38@仙逆@1"
            val reply = client.call("play", mapOf("flag" to "新咕噜4K", "id" to playId))
            val echoed = org.json.JSONObject(reply.result as String)
            assertEquals(playId, echoed.optString("id"))
            assertTrue("信封 id 必须是独立键", echoed.optInt("rid") > 0)
        } finally {
            client.close()
        }
    }
}
