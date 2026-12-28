package com.github.avbox.osc.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfigDefaultsTest {

    @Test
    fun detectsVideoUrlWithExtension() {
        assertTrue(ConfigDefaults.isVideoFormat("http://a.example.com/vod/x.m3u8"))
        assertTrue(ConfigDefaults.isVideoFormat("http://a.example.com/vod/x.mp4?k=1"))
    }

    @Test
    fun rejectsUrlWithoutPath() {
        assertFalse(ConfigDefaults.isVideoFormat("http://a.example.com"))
        assertFalse(ConfigDefaults.isVideoFormat("http://a.example.com?k=1"))
        assertFalse(ConfigDefaults.isVideoFormat(""))
    }

    @Test
    fun rejectsNonVideoPath() {
        assertFalse(ConfigDefaults.isVideoFormat("http://a.example.com/vod/index.html"))
    }

    @Test
    fun rejectsOpaqueAndSchemelessValues() {
        assertFalse(ConfigDefaults.isVideoFormat("mailto:a@b.example.com"))
        assertFalse(ConfigDefaults.isVideoFormat("file:/sdcard/x.m3u8"))
        assertFalse(ConfigDefaults.isVideoFormat("abc"))
        assertFalse(ConfigDefaults.isVideoFormat("abc/def.m3u8"))
    }

    @Test
    fun replacesProxySchemeWithLocalAddress() {
        LocalAddress.provider = { "http://127.0.0.1:9978/" }
        assertEquals("http://127.0.0.1:9978/proxy?url=x", ConfigDefaults.checkReplaceProxy("proxy://url=x"))
        assertEquals("https://a.example.com/x", ConfigDefaults.checkReplaceProxy("https://a.example.com/x"))
        LocalAddress.provider = null
    }

}
