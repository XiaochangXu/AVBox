package com.github.avbox.desktop

import com.github.avbox.osc.bean.SourceBean
import com.github.avbox.osc.net.HttpClients
import com.github.avbox.osc.util.KV
import com.github.avbox.shared.core.PlatformEnv
import com.github.catvod.crawler.js.JsHosts
import com.whl.quickjs.wrapper.QuickJsNative

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Test

import java.io.File
import java.util.HashMap

class DesktopJsSourceTest {

    @Test
    fun servesJsSourceThroughSpiderHost() {
        val root = File(System.getProperty("java.io.tmpdir"), "avbox-js-it-" + System.nanoTime())
        DesktopPlatformEnv.install(root)
        KV.install(PlatformEnv.current().store)
        HttpClients.init()
        Assume.assumeTrue("需要 tools/prepare-quickjs.ps1 准备的 QuickJS DLL", QuickJsNative.load())
        JsHosts.install(DesktopJsHost(DesktopModuleSource(), DesktopCookieStore()))
        val source = DesktopJsSource(DesktopModuleSource())
        try {
            val bean = SourceBean().apply {
                key = "probe"
                name = "probe"
                api = "assets://jssource/minimum_source.js"
            }
            val host = source.get(bean)
            assertNotNull("js 源未创建", host)
            val active = requireNotNull(host)
            val home = active.home(false)
            assertFalse("home 返回空", home.isNullOrEmpty())
            assertTrue("home 缺少分类", home.orEmpty().contains("type_id"))
            assertTrue("category 失败", active.category("1", "1", false, HashMap()).orEmpty().contains("vod_id"))
            assertTrue("detail 失败", active.detail(listOf("1")).orEmpty().contains("vod_id"))
            assertTrue("play 失败", active.play("0", "1", emptyList()).orEmpty().contains("m3u8"))
        } finally {
            source.close()
            root.deleteRecursively()
        }
    }

    @Test
    fun rejectsJarSourceOnDesktop() {
        val bean = SourceBean().apply {
            key = "probe-jar"
            api = "https://example.com/spider.js"
            jar = "https://example.com/helper.jar"
        }
        assertNull(DesktopJsSource(DesktopModuleSource()).get(bean))
    }

    @Test
    fun ignoresPySource() {
        val bean = SourceBean().apply {
            key = "probe-py"
            api = "https://example.com/spider.py"
        }
        assertNull(DesktopJsSource(DesktopModuleSource()).get(bean))
    }
}
