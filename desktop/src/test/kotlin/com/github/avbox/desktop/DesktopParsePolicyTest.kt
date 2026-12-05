package com.github.avbox.desktop

import com.github.avbox.osc.bean.ParseBean
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopParsePolicyTest {

    @Test
    fun jxFlagUsesDefaultParseBean() {
        val parses = listOf(bean("普通", "http://a", type = 1), bean("默认", "http://b", type = 4, isDefault = true))
        val decision = DesktopParsePolicy.decide(parses, emptyList(), "线路", jx = true, playUrl = "", url = PAGE)
        assertEquals(DesktopParsePolicy.Mode.Bean, decision.mode)
        assertEquals("默认", decision.bean?.name)
    }

    @Test
    fun vipFlagWithoutPlayUrlUsesDefaultBean() {
        val parses = listOf(bean("默认", "http://b", type = 4, isDefault = true))
        val decision = DesktopParsePolicy.decide(parses, listOf("线路"), "线路", jx = false, playUrl = "", url = PAGE)
        assertEquals("默认", decision.bean?.name)
    }

    @Test
    fun jsonPrefixBuildsTypeOneBean() {
        val decision = DesktopParsePolicy.decide(emptyList(), emptyList(), "线路", false, "json:http://jx/api", PAGE)
        assertEquals(DesktopParsePolicy.Mode.Bean, decision.mode)
        assertEquals(1, decision.bean?.type)
        assertEquals("http://jx/api", decision.bean?.url)
    }

    @Test
    fun parsePrefixPicksNamedBean() {
        val parses = listOf(bean("A", "http://a", type = 2), bean("B", "http://b", type = 3))
        val decision = DesktopParsePolicy.decide(parses, emptyList(), "线路", false, "parse:B", PAGE)
        assertEquals("B", decision.bean?.name)
        assertEquals(3, decision.bean?.type)
    }

    @Test
    fun sniffWithoutPlayableUrlIsUnsupported() {
        val decision = DesktopParsePolicy.decide(emptyList(), emptyList(), "线路", false, "", PAGE)
        assertEquals(DesktopParsePolicy.Mode.Unsupported, decision.mode)
        assertNull(decision.bean)
    }

    @Test
    fun sniffWithPlayableUrlFallsBackToDirect() {
        val decision = DesktopParsePolicy.decide(emptyList(), emptyList(), "线路", false, "", VIDEO)
        assertEquals(DesktopParsePolicy.Mode.Direct, decision.mode)
    }

    @Test
    fun sniffDefaultBeanFallsBackToDirectForPlayableUrl() {
        val parses = listOf(bean("嗅探", "http://wv", type = 0, isDefault = true))
        val direct = DesktopParsePolicy.decide(parses, emptyList(), "线路", jx = true, playUrl = "", url = VIDEO)
        assertEquals(DesktopParsePolicy.Mode.Direct, direct.mode)
        val unsupported = DesktopParsePolicy.decide(parses, emptyList(), "线路", jx = true, playUrl = "", url = PAGE)
        assertEquals(DesktopParsePolicy.Mode.Unsupported, unsupported.mode)
    }

    @Test
    fun unknownBeanTypeStillReachesSession() {
        val parses = listOf(bean("怪", "http://x", type = 9, isDefault = true))
        val decision = DesktopParsePolicy.decide(parses, emptyList(), "线路", jx = true, playUrl = "", url = PAGE)
        assertEquals(DesktopParsePolicy.Mode.Bean, decision.mode)
        assertTrue(decision.bean?.type == 9)
    }

    private fun bean(
        name: String,
        url: String,
        type: Int,
        isDefault: Boolean = false,
    ): ParseBean = ParseBean().apply {
        this.name = name
        this.url = url
        this.type = type
        this.isDefault = isDefault
    }

    private companion object {

        private const val PAGE = "https://site.example.com/play/123.html"

        private const val VIDEO = "https://cdn.example.com/live/index.m3u8"
    }
}
