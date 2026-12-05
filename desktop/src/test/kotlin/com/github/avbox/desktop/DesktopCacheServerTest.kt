package com.github.avbox.desktop

import com.github.avbox.osc.sourcedata.ProxyPayload
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse

class DesktopCacheServerTest {

    private val root = File(System.getProperty("java.io.tmpdir"), "avbox-cache-test-" + System.nanoTime())

    private val client: HttpClient = HttpClient.newHttpClient()

    private lateinit var server: DesktopCacheServer

    @Before
    fun setUp() {
        server = DesktopCacheServer(root, 0)
        server.start()
    }

    @After
    fun tearDown() {
        server.close()
        root.deleteRecursively()
    }

    private fun get(query: String): String {
        val request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:${server.port}/cache?$query")).GET().build()
        return client.send(request, HttpResponse.BodyHandlers.ofString()).body()
    }

    private fun post(query: String, form: String): String {
        val request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:${server.port}/cache?$query"))
            .header("Content-Type", "application/x-www-form-urlencoded")
            .POST(HttpRequest.BodyPublishers.ofString(form))
            .build()
        return client.send(request, HttpResponse.BodyHandlers.ofString()).body()
    }

    private fun form(vararg pairs: Pair<String, String>): String {
        return pairs.joinToString("&") { (key, value) ->
            URLEncoder.encode(key, "UTF-8") + "=" + URLEncoder.encode(value, "UTF-8")
        }
    }

    @Test
    fun setThenGetReturnsTheSameValue() {
        assertEquals("OK", post("do=set&key=alpha", form("value" to """{"hit":1}""")))
        assertEquals("""{"hit":1}""", get("do=get&key=alpha"))
    }

    @Test
    fun deleteClearsTheValue() {
        post("do=set&key=beta", form("value" to "v1"))
        assertEquals("OK", get("do=del&key=beta"))
        assertEquals("", get("do=get&key=beta"))
    }

    @Test
    fun ruleNamespaceKeepsKeysApart() {
        post("do=set&key=dup&rule=r1", form("value" to "one"))
        post("do=set&key=dup&rule=r2", form("value" to "two"))
        assertEquals("one", get("do=get&key=dup&rule=r1"))
        assertEquals("two", get("do=get&key=dup&rule=r2"))
        assertEquals("", get("do=get&key=dup"))
    }

    @Test
    fun unicodeValueRoundTrips() {
        post("do=set&key=中文键", form("value" to "值 value ✅"))
        assertEquals("值 value ✅", get("do=get&key=" + URLEncoder.encode("中文键", "UTF-8")))
    }

    @Test
    fun proxyEndpointServesPluginPayload() {
        server.proxy = { params ->
            assertEquals("img", params["type"])
            ProxyPayload(200, "image/jpeg", byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte()))
        }
        val request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:${server.port}/?do=py&url=abc&type=img")).GET().build()
        val response = client.send(request, HttpResponse.BodyHandlers.ofByteArray())

        assertEquals(200, response.statusCode())
        assertEquals("image/jpeg", response.headers().firstValue("Content-Type").orElse(""))
        assertEquals(3, response.body().size)
        assertEquals(0xFF.toByte(), response.body()[0])
    }

    @Test
    fun proxyEndpointReportsWhenDisabled() {
        val request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:${server.port}/?do=py&url=abc")).GET().build()
        val response = client.send(request, HttpResponse.BodyHandlers.ofString())
        assertEquals(502, response.statusCode())
    }

    @Test
    fun proxyEndpointReturns404WhenPluginFails() {
        server.proxy = { null }
        val request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:${server.port}/?do=py&url=abc&type=img")).GET().build()
        val response = client.send(request, HttpResponse.BodyHandlers.ofString())
        assertEquals(404, response.statusCode())
    }

    @Test
    fun missingKeyYieldsEmptyBody() {
        assertEquals("", get("do=get"))
        assertEquals("", get("do=del"))
    }

    @Test
    fun valuesAreStoredUnderTheConfiguredRoot() {
        post("do=set&key=file-probe", form("value" to "on-disk"))
        val files = root.listFiles().orEmpty().filter { it.isFile }
        assertTrue("缓存值必须落盘而不是只留在内存", files.isNotEmpty())
    }
}
