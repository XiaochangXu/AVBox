package com.github.avbox.desktop

import fi.iki.elonen.NanoHTTPD
import org.junit.Assert.assertEquals
import org.junit.Assume
import org.junit.Test

class DesktopEdgeSnifferProbeTest {

    @Test
    fun capturesMediaRequestedByScript() {
        Assume.assumeTrue(
            "会启动系统浏览器进程，置 AVBOX_SNIFF_PROBE=1 开启",
            System.getenv("AVBOX_SNIFF_PROBE") == "1",
        )
        Assume.assumeTrue("本机没有可用的 Edge/Chrome", DesktopEdgeSniffer.browserExecutable() != null)
        val server = SniffServer()
        server.start(NanoHTTPD.SOCKET_READ_TIMEOUT, true)
        try {
            val origin = "http://127.0.0.1:${server.listeningPort}"
            val hit = DesktopEdgeSniffer.sniff("$origin/page", emptyMap())
            println("sniff hit=$hit")
            assertEquals("$origin/live/hls-nosuffix", hit)
        } finally {
            server.stop()
        }
    }

    private class SniffServer : NanoHTTPD(0) {

        override fun serve(session: IHTTPSession): Response {
            val path = session.uri.orEmpty()
            return when {
                path.endsWith("/page") -> newFixedLengthResponse(
                    Response.Status.OK,
                    "text/html",
                    """
                        <html><body><div id="p"></div>
                        <script>
                          fetch('/api/play').then(r => r.json()).then(j => { fetch(j.media); });
                        </script>
                        </body></html>
                    """.trimIndent(),
                )

                path.endsWith("/api/play") -> newFixedLengthResponse(
                    Response.Status.OK,
                    "application/json",
                    """{"media":"/live/hls-nosuffix"}""",
                )

                path.endsWith("/live/hls-nosuffix") -> newFixedLengthResponse(
                    Response.Status.OK,
                    "application/vnd.apple.mpegurl",
                    "#EXTM3U\n#EXT-X-VERSION:3\n",
                )

                else -> newFixedLengthResponse(Response.Status.NOT_FOUND, "text/plain", "nope")
            }
        }
    }
}
