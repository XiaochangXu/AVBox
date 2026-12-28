package com.github.avbox.desktop

import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Test

class DesktopSnifferLiveProbeTest {

    @Test
    fun sniffsRealPage() {
        val target = System.getenv("AVBOX_SNIFF_URL").orEmpty()
        Assume.assumeTrue(
            "置 AVBOX_SNIFF_URL=<详情页地址> 开启真实站点嗅探探针",
            target.startsWith("http"),
        )
        val origin = runCatching {
            val uri = java.net.URI(target)
            "${uri.scheme}://${uri.authority}/"
        }.getOrDefault(target)
        val headers = mapOf(
            "User-Agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36",
            "Referer" to origin,
        )
        val start = System.currentTimeMillis()
        val hit = DesktopSniffer.sniff(target, headers)
        println("sniff ${System.currentTimeMillis() - start}ms hit=$hit")
        assertTrue("未嗅探到播放地址", hit is DesktopSniffer.Result.Hit)
    }
}
