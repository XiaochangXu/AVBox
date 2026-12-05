package com.github.avbox.desktop

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DesktopHtmlSnifferTest {

    private val page = "https://demo.example.com/videos/1234"

    @Test
    fun readsHlsUrlVariable() {
        val html = """
            <script>
              var hlsUrl = "https://cdn.example.com/m3m/abcdef0123456789/index.m3u8";
              player.load(hlsUrl);
            </script>
        """.trimIndent()
        assertEquals("https://cdn.example.com/m3m/abcdef0123456789/index.m3u8", DesktopHtmlSniffer.find(html, page))
    }

    @Test
    fun readsVariableWithoutSuffix() {
        val html = """<script>var hlsUrl = "https://cdn.example.com/m3m/abcdef0123456789";</script>"""
        assertEquals("https://cdn.example.com/m3m/abcdef0123456789", DesktopHtmlSniffer.find(html, page))
    }

    @Test
    fun readsJsonUrlField() {
        val html = """<script>window.__DATA__ = {"url":"https://v.example.net/movie/abc.mp4","poster":"x.jpg"};</script>"""
        assertEquals("https://v.example.net/movie/abc.mp4", DesktopHtmlSniffer.find(html, page))
    }

    @Test
    fun readsEscapedJson() {
        val html = """{"source":"https:\/\/v.example.net\/live\/a.m3u8"}"""
        assertEquals("https://v.example.net/live/a.m3u8", DesktopHtmlSniffer.find(html, page))
    }

    @Test
    fun readsBarePlaylistLink() {
        val html = """<div>fallback https://v.example.net/live/stream_1080.m3u8?token=abcdefghij</div>"""
        assertEquals("https://v.example.net/live/stream_1080.m3u8?token=abcdefghij", DesktopHtmlSniffer.find(html, page))
    }

    @Test
    fun ignoresPosterImages() {
        val html = """
            <video data-src="https://cdn.example.com/md-204/cover/abc.jpg" poster="p.jpg"></video>
            <script>var hlsUrl = "https://cdn.example.com/m3m/abcdef0123456789/index.m3u8";</script>
        """.trimIndent()
        assertEquals("https://cdn.example.com/m3m/abcdef0123456789/index.m3u8", DesktopHtmlSniffer.find(html, page))
    }

    @Test
    fun prefersPlaylistOverProgressive() {
        val html = """
            <script>
              var mp4 = "https://cdn.example.com/vod/whole_movie_file.mp4";
              var hlsUrl = "https://cdn.example.com/live/index.m3u8";
            </script>
        """.trimIndent()
        assertEquals("https://cdn.example.com/live/index.m3u8", DesktopHtmlSniffer.find(html, page))
    }

    @Test
    fun resolvesRelativePath() {
        assertEquals("https://demo.example.com/x/a.m3u8", DesktopHtmlSniffer.absoluteOf("/x/a.m3u8", page))
        assertEquals("https://other.example.org/a.m3u8", DesktopHtmlSniffer.absoluteOf("https://other.example.org/a.m3u8", page))
        assertEquals("https://demo.example.com/a.m3u8", DesktopHtmlSniffer.absoluteOf("../a.m3u8", page))
        assertEquals("https://demo.example.com/videos/relative/path.m3u8", DesktopHtmlSniffer.absoluteOf("relative/path.m3u8", page))
    }

    @Test
    fun returnsNullForPlainPage() {
        assertNull(DesktopHtmlSniffer.find("<html><body>no media here</body></html>", page))
    }
}
