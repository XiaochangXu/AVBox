package com.github.avbox.desktop

import com.github.avbox.osc.bean.SourceBean
import com.github.avbox.osc.sourcedata.SpiderHost
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopSourceRegistryTest {

    private val config = requireNotNull(
        DesktopConfig.parse(
            """{"sites":[
                {"key":"demo","name":"最小源","type":3,"api":"https://example.com/spider.py"},
                {"key":"json-src","name":"JSON 源","type":0,"api":"https://example.com/api.php"}
            ]}""",
            "test",
            "json-src",
        ),
    )

    @Test
    fun readsSourcesFromConfig() {
        val registry = DesktopSourceRegistry({ null }, { config })
        assertEquals(2, registry.sourceBeans().size)
        assertEquals("demo", registry.source("demo")?.key)
        assertNull(registry.source("missing"))
        assertEquals("json-src", registry.homeSourceBean()?.key)
        assertTrue(registry.vipParseFlags().isEmpty())
        assertNull("桌面暂无 type 4 远程网关,必须显式 null", registry.remoteGateway())
    }

    @Test
    fun spiderDelegatesToTheProvider() {
        var captured: SourceBean? = null
        val bean = requireNotNull(config.source("demo"))
        val registry = DesktopSourceRegistry({ target ->
            captured = target
            null
        }, { config })

        assertNull("provider 返回 null 时 registry 只能回 null", registry.spider(bean))
        assertSame(bean, captured)
    }

    @Test
    fun providerReturningNullMeansUnsupportedPlatform() {
        val registry = DesktopSourceRegistry({ null }, { config })
        assertNull(registry.spider(requireNotNull(config.source("json-src"))))
    }

    @Test
    fun emptyConfigYieldsNoSources() {
        val registry = DesktopSourceRegistry({ null }, { DesktopConfig.EMPTY })
        assertTrue(registry.sourceBeans().isEmpty())
        assertNull(registry.homeSourceBean())
        assertNull(registry.source("demo"))
    }

    private fun unusedHost(): SpiderHost = object : SpiderHost {
        override val name: String? = null
        override val key: String? = null
        override fun home(filter: Boolean): String? = null
        override fun homeVideo(): String? = null
        override fun category(tid: String?, pg: String, filter: Boolean, extend: HashMap<String, String>?): String? = null
        override fun detail(ids: List<String>): String? = null
        override fun search(key: String?, quick: Boolean): String? = null
        override fun play(flag: String?, id: String, vipFlags: List<String>?): String? = null
    }
}
