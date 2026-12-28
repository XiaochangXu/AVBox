package com.github.avbox.desktop

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

class DesktopDanmakuPickTest {

    @Test
    fun prefersTopLevelDanmaku() {
        val json = JSONObject("""{"danmaku":"http://a/x.xml","extra":{"danmaku":"http://b/y.xml"}}""")
        assertEquals("http://a/x.xml", pickDanmaku(json))
    }

    @Test
    fun fallsBackToExtraDanmaku() {
        val json = JSONObject("""{"url":"http://v/1.m3u8","extra":{"danmaku":"http://b/y.xml"}}""")
        assertEquals("http://b/y.xml", pickDanmaku(json))
    }

    @Test
    fun emptyWhenNoDanmaku() {
        assertEquals("", pickDanmaku(JSONObject("""{"url":"http://v/1.m3u8"}""")))
        assertEquals("", pickDanmaku(JSONObject("""{"extra":{}}""")))
        assertEquals("", pickDanmaku(JSONObject("""{"extra":null}""")))
    }

    @Test
    fun trimsWhitespace() {
        val json = JSONObject("""{"extra":{"danmaku":"  http://b/y.xml  "}}""")
        assertEquals("http://b/y.xml", pickDanmaku(json))
    }
}
