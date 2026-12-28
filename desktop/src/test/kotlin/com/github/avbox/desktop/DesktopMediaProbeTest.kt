package com.github.avbox.desktop

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopMediaProbeTest {

    @Test
    fun plainDetailPageNeedsGuard() {
        assertTrue(DesktopMediaProbe.needsSniffGuard("https://cabin.example.com/videos/SIRO-4300"))
    }

    @Test
    fun videoSuffixSkipsGuard() {
        assertFalse(DesktopMediaProbe.needsSniffGuard("https://cdn.example.com/live/index.m3u8"))
        assertFalse(DesktopMediaProbe.needsSniffGuard("https://cdn.example.com/movie/abc.mp4"))
    }

    @Test
    fun localProxySkipsGuard() {
        assertFalse(
            DesktopMediaProbe.needsSniffGuard(
                "http://127.0.0.1:9978/proxy?siteKey=py&do=py&url=aHR0cHM6Ly94L2Eu+bXAz",
            ),
        )
    }

    @Test
    fun loopbackNetdiskStreamSkipsGuard() {
        assertFalse(
            DesktopMediaProbe.needsSniffGuard(
                "http://127.0.0.1:6123/spider/wanou/3/proxy/quark/src/down/abc/.bin",
            ),
        )
        assertFalse(DesktopMediaProbe.needsSniffGuard("http://localhost:6467/website"))
        assertFalse(DesktopMediaProbe.needsSniffGuard("http://[::1]:9978/x"))
    }

    @Test
    fun remoteBinStillNeedsGuard() {
        assertTrue(DesktopMediaProbe.needsSniffGuard("https://cdn.example.com/down/abc/.bin"))
    }

    @Test
    fun nonHttpSkipsGuard() {
        assertFalse(DesktopMediaProbe.needsSniffGuard("/tmp/movie.mkv"))
        assertFalse(DesktopMediaProbe.needsSniffGuard("av://lavfi:testsrc=size=320x240"))
    }

    @Test
    fun realM3u8PathSkipsHlsProbe() {
        assertFalse(DesktopMediaProbe.needsHlsProbe("https://a/b/index.m3u8?token=1"))
        assertFalse(DesktopMediaProbe.needsHlsProbe("https://a/b/index.m3u8"))
    }

    @Test
    fun knownMediaSuffixSkipsHlsProbe() {
        assertFalse(DesktopMediaProbe.needsHlsProbe("https://a/v.mp4?x=1"))
        assertFalse(DesktopMediaProbe.needsHlsProbe("https://a/v.mkv"))
        assertFalse(DesktopMediaProbe.needsHlsProbe("https://a/live.flv"))
    }

    @Test
    fun m3u8InQueryTriggersHlsProbe() {
        assertTrue(
            DesktopMediaProbe.needsHlsProbe(
                "https://xfyvideochandi2.online/m.php?data=9JNpgi&xfy.m3u8",
            ),
        )
    }

    @Test
    fun extensionlessLastSegmentTriggersHlsProbe() {
        assertTrue(DesktopMediaProbe.needsHlsProbe("https://a/m3m/9f8e7d6c"))
        assertTrue(DesktopMediaProbe.needsHlsProbe("https://a/hls/abc123?t=1"))
    }

    @Test
    fun scriptPathWithOtherExtensionSkipsHlsProbe() {
        assertFalse(DesktopMediaProbe.needsHlsProbe("https://a/watch.php?id=1"))
        assertFalse(DesktopMediaProbe.needsHlsProbe("https://a/player.aspx?vod=2"))
    }

    @Test
    fun nonHttpUrlSkipsHlsProbe() {
        assertFalse(DesktopMediaProbe.needsHlsProbe("bd://1"))
        assertFalse(DesktopMediaProbe.needsHlsProbe("file:///d:/a.m3u8"))
    }
}
