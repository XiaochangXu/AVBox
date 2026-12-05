package com.github.avbox.osc.util

import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URLEncoder

class VodPicHeadersTest {

    @Test
    fun parseSplitsUrlAndHeaders() {
        val raw = "https://img2.doubanio.com/view/photo/s_ratio_poster/public/p1.jpg" +
            "@Referer=https://api.douban.com/@User-Agent=Mozilla/5.0 (Windows NT 10.0; Win64; x64)"
        val parsed = requireNotNull(VodPicHeaders.parse(raw))
        assertEquals("https://img2.doubanio.com/view/photo/s_ratio_poster/public/p1.jpg", parsed.first)
        assertEquals("https://api.douban.com/", parsed.second["Referer"])
        assertEquals("Mozilla/5.0 (Windows NT 10.0; Win64; x64)", parsed.second["User-Agent"])
    }

    @Test
    fun parseIgnoresPlainAndDataUrls() {
        assertNull(VodPicHeaders.parse("https://img2.doubanio.com/view/photo/a.jpg"))
        assertNull(VodPicHeaders.parse("data:image/png;base64,AAA@BBB"))
    }

    @Test
    fun parseDecodesHeadersJson() {
        val json = URLEncoder.encode("{\"X-Token\":\"abc\",\"Cookie\":\"sid=1\"}", "UTF-8")
        val parsed = requireNotNull(VodPicHeaders.parse("https://a/b.jpg@Headers=$json"))
        assertEquals("https://a/b.jpg", parsed.first)
        assertEquals("abc", parsed.second["X-Token"])
        assertEquals("sid=1", parsed.second["Cookie"])
    }

    @Test
    fun rewriteAppliesUrlAndHeaders() {
        val request = Request.Builder()
            .url("https://img2.doubanio.com/a.jpg@Referer=https://api.douban.com/")
            .build()
        val rewritten = VodPicHeaders.rewrite(
            request,
            "https://img2.doubanio.com/a.jpg",
            mapOf("Referer" to "https://api.douban.com/"),
        )
        assertEquals("https://img2.doubanio.com/a.jpg", rewritten.url.toString())
        assertEquals("https://api.douban.com/", rewritten.header("Referer"))
        assertTrue(rewritten.url.toString().indexOf('@') < 0)
    }
}
