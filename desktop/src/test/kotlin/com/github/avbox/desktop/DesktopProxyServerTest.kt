package com.github.avbox.desktop

import com.github.avbox.osc.server.ControlManager
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.util.Base64

class DesktopProxyServerTest {

    private val client: HttpClient = HttpClient.newHttpClient()

    @Before
    fun setUp() {
        DesktopProxyServer.install()
    }

    @After
    fun tearDown() {
        DesktopProxyServer.close()
    }

    @Test
    fun checkActionConfirmsPortIsAlive() {
        val port = ControlManager.get().startedPort()
        assertTrue("端口必须落在 9978-9999，实际 $port", port in 9978..9999)
        val request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:$port/proxy?do=ck")).GET().build()
        val response = client.send(request, HttpResponse.BodyHandlers.ofString())
        assertEquals(200, response.statusCode())
        assertEquals("ok", response.body())
    }

    @Test
    fun checkActionAnswersOnRootPathToo() {
        val port = ControlManager.get().startedPort()
        val request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:$port/?do=ck")).GET().build()
        val response = client.send(request, HttpResponse.BodyHandlers.ofString())
        assertEquals(200, response.statusCode())
        assertEquals("ok", response.body())
    }

    @Test
    fun dashSlotServesDashManifest() {
        val port = ControlManager.get().startedPort()
        val mpd = "<MPD><Period id=\"p0\"/></MPD>"
        DesktopProxyServer.setDashData(Base64.getMimeEncoder().encodeToString(mpd.toByteArray()))
        val request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:$port/dash/proxy.mpd")).GET().build()
        val response = client.send(request, HttpResponse.BodyHandlers.ofString())
        assertEquals(200, response.statusCode())
        assertEquals("application/dash+xml", response.headers().firstValue("Content-Type").orElse(""))
        assertEquals(mpd, response.body())
    }

    @Test
    fun dashSlotReturns404WhenEmpty() {
        val port = ControlManager.get().startedPort()
        val request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:$port/dash/proxy.mpd")).GET().build()
        val response = client.send(request, HttpResponse.BodyHandlers.ofString())
        assertEquals(404, response.statusCode())
    }

    @Test
    fun superParseGoServesHtmlFromSharedLoader() {
        val port = ControlManager.get().startedPort()
        val encoded = URLEncoder.encode(
            Base64.getUrlEncoder().encodeToString("http://a/v.mp4".toByteArray()),
            "UTF-8",
        )
        val request = HttpRequest.newBuilder(
            URI.create("http://127.0.0.1:$port/proxy?go=SuperParse&flag=f&url=$encoded"),
        ).GET().build()
        val response = client.send(request, HttpResponse.BodyHandlers.ofString())
        assertEquals(200, response.statusCode())
        assertTrue(response.body().contains("http://a/v.mp4"))
    }

}
