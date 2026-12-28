package com.github.avbox.osc.sourcedata

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayUrlOptionsTest {

    private val netdisk = """["代理","http://127.0.0.1:9978/proxy/quark","原画","https://dl-pc.drive.quark.cn/a.mp3"]"""

    @Test
    fun firstPicksUrlSideOfPairs() {
        assertEquals("http://127.0.0.1:9978/proxy/quark", PlayUrlOptions.first(netdisk))
    }

    @Test
    fun parseKeepsNamesForLineSwitch() {
        val options = PlayUrlOptions.parse(netdisk)
        assertEquals(2, options.size)
        assertEquals(listOf("代理", "原画"), options.map { it.name })
        assertEquals("https://dl-pc.drive.quark.cn/a.mp3", options[1].url)
    }

    @Test
    fun parseAcceptsArrayInstance() {
        val array = JSONArray(netdisk)
        assertEquals("http://127.0.0.1:9978/proxy/quark", PlayUrlOptions.first(array))
        assertEquals(listOf("代理", "原画"), PlayUrlOptions.names(array))
    }

    @Test
    fun singleElementArrayKeepsItsUrl() {
        assertEquals("https://a.com/1.m3u8", PlayUrlOptions.first("""["https://a.com/1.m3u8"]"""))
    }

    @Test
    fun oddTailIsDropped() {
        val options = PlayUrlOptions.parse("""["代理","http://a","原画"]""")
        assertEquals(1, options.size)
        assertEquals("http://a", options[0].url)
    }

    @Test
    fun plainStringStaysRaw() {
        assertEquals("https://a.com/1.m3u8", PlayUrlOptions.first("https://a.com/1.m3u8"))
        assertEquals(listOf(""), PlayUrlOptions.names("https://a.com/1.m3u8"))
    }

    @Test
    fun objectFormReadsValues() {
        val raw = JSONObject("""{"values":[{"n":"4K","v":"https://a.com/4k.m3u8"}],"position":0}""")
        assertEquals("https://a.com/4k.m3u8", PlayUrlOptions.first(raw))
        assertEquals(listOf("4K"), PlayUrlOptions.names(raw))
    }

    @Test
    fun emptyInputsYieldNothing() {
        assertEquals("", PlayUrlOptions.first(null))
        assertEquals("", PlayUrlOptions.first(""))
        assertEquals("", PlayUrlOptions.first("[]"))
        assertTrue(PlayUrlOptions.parse(null).isEmpty())
    }

    @Test
    fun blankUrlOptionIsSkipped() {
        assertEquals("http://b", PlayUrlOptions.first("""["代理","","原画","http://b"]"""))
    }
}
