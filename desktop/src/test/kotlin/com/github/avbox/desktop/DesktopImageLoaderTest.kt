package com.github.avbox.desktop

import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopImageLoaderTest {

    @Test
    fun doubanPosterNeedsReferer() {
        assertEquals("豆瓣图床必须带 Referer，否则 418", "https://movie.douban.com/", DesktopImageLoader.refererOf("img3.doubanio.com"))
        assertEquals("https://movie.douban.com/", DesktopImageLoader.refererOf("doubanio.com"))
    }

    @Test
    fun doubanPosterNeedsBrowserUserAgent() {
        val ua = DesktopImageLoader.userAgentFor("img3.doubanio.com").orEmpty()
        assertTrue("okhttp 默认 UA 会被豆瓣判 403，必须换浏览器 UA: $ua", ua.contains("Mozilla/5.0"))
        assertNull(DesktopImageLoader.userAgentFor("example.com"))
    }

    @Test
    fun otherHostsKeepNoExtraHeader() {
        assertNull(DesktopImageLoader.refererOf("example.com"))
        assertNull(DesktopImageLoader.refererOf("notdoubanio.com"))
    }

    @Test
    fun unwrapsDoubleEncodedImageProxy() {
        val request = Request.Builder()
            .url(
                "http://127.0.0.1:13982/imageProxy" +
                    "?url=https%253A%252F%252Fimg3.doubanio.com%252Fview%252Fp1.jpg&cache=86400",
            )
            .build()
        val unwrapped = DesktopImageLoader.unwrapBrokenImageProxy(request)
        assertEquals("https://img3.doubanio.com/view/p1.jpg", unwrapped?.url?.toString())
    }

    @Test
    fun keepsHealthyImageProxy() {
        val request = Request.Builder()
            .url("http://127.0.0.1:13982/imageProxy?url=https%3A%2F%2Fimg3.doubanio.com%2Fview%2Fp1.jpg")
            .build()
        assertNull(DesktopImageLoader.unwrapBrokenImageProxy(request))
    }

    @Test
    fun ignoresRemoteProxyHost() {
        val request = Request.Builder()
            .url("https://example.com/imageProxy?url=https%253A%252F%252Fimg3.doubanio.com%252Fp1.jpg")
            .build()
        assertNull(DesktopImageLoader.unwrapBrokenImageProxy(request))
    }

    @Test
    fun ignoresOtherLocalPaths() {
        val request = Request.Builder()
            .url("http://127.0.0.1:9978/proxy?url=https%253A%252F%252Fimg3.doubanio.com%252Fp1.jpg")
            .build()
        assertNull(DesktopImageLoader.unwrapBrokenImageProxy(request))
    }
}
