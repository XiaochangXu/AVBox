package com.github.avbox.desktop

import com.github.avbox.osc.util.ConfigDefaults

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SharedCoreLinkTest {

    @Test
    fun linksSharedCoreOnDesktopJvm() {
        assertTrue(ConfigDefaults.isVideoFormat("http://a.example.com/vod/x.m3u8"))
        assertFalse(ConfigDefaults.isVideoFormat("http://a.example.com"))
    }
}
