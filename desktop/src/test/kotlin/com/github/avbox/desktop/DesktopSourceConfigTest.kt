package com.github.avbox.desktop

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopSourceConfigTest {

    private fun site(url: String, name: String = "") = requireNotNull(
        DesktopConfig.parse(requireNotNull(DesktopSourceConfig.singleSite(url, name)), "test"),
    ).sources[0]

    @Test
    fun jsUrlBecomesSingleSiteConfig() {
        val bean = site("https://host/cat/index.js")
        assertEquals("https://host/cat/index.js", bean.api)
        assertEquals(3, bean.type)
        assertEquals(1, bean.searchable)
        assertEquals(60, bean.timeout)
        assertNull("单站 js 源必须被判为可用", DesktopSourceSupport.unsupportedLabel(bean))
    }

    @Test
    fun md5UrlKeepsApiAndFallsBackToParentName() {
        val bean = site("https://9280.kstore.vip/cat/index.js.md5")
        assertEquals("https://9280.kstore.vip/cat/index.js.md5", bean.api)
        assertEquals("index 属通用名，取上级目录", "cat", bean.name)
    }

    @Test
    fun givenNameWins() {
        assertEquals("玩偶", site("https://host/cat/index.js.md5", "玩偶").name)
    }

    @Test
    fun queryIsPreserved() {
        val bean = site("https://host/rule/x.js?token=1")
        assertEquals("https://host/rule/x.js?token=1", bean.api)
        assertEquals("x", bean.name)
    }

    @Test
    fun pyUrlUsesPyKeyPrefix() {
        val bean = site("https://host/spider_gulu.py")
        assertTrue(bean.key.orEmpty().startsWith("py_"))
        assertEquals("spider_gulu", bean.name)
    }

    @Test
    fun nonSpiderTargetIsNotWrapped() {
        assertNull(DesktopSourceConfig.singleSite("https://host/config.json", ""))
        assertNull(DesktopSourceConfig.singleSite("https://host/api.php/provide/vod", ""))
        assertNull(DesktopSourceConfig.singleSite("C:/tmp/spider.js", ""))
    }

    @Test
    fun clientJsSiteUsesParentNameWhenFileIsGeneric() {
        val json = requireNotNull(
            DesktopConfig.parse(
                DesktopSourceConfig.clientJsSite("https://host/lmentor/index.js", ""),
                "test",
            ),
        )
        val bean = json.sources.single()
        assertEquals("index 属通用名，key 取上级目录", "lmentor", bean.key)
        assertEquals("https://host/lmentor/index.js", bean.api)
        assertEquals(3, bean.type)
        assertNull(DesktopSourceSupport.unsupportedLabel(bean))
    }

    @Test
    fun clientJsSiteKeepsFileNameWhenSpecific() {
        val bean = requireNotNull(
            DesktopConfig.parse(
                DesktopSourceConfig.clientJsSite("https://host/rules/heimuer.js.md5", ""),
                "test",
            ),
        ).sources.single()
        assertEquals("heimuer", bean.key)
        assertEquals("heimuer", bean.name)
    }

    @Test
    fun catalogSkipsDisabledSites() {
        val catalog = """
            {"video":{"sites":[
              {"key":"a","name":"开","api":"/spider/a/3","enable":1},
              {"key":"b","name":"关","api":"/spider/b/3","enable":false},
              {"key":"c","name":"关2","api":"/spider/c/3","enable":0}
            ]}}
        """.trimIndent()
        val parsed = requireNotNull(DesktopConfig.parse(requireNotNull(DesktopSourceConfig.sitesFromCatalog("https://h/cat/index.js", catalog)), "t"))
        assertEquals(listOf("a"), parsed.sources.map { it.key })
    }

    @Test
    fun catalogExpandsToSitesWithRouteKeys() {
        val json = requireNotNull(DesktopSourceConfig.sitesFromCatalog("https://host/cat/index.js.md5", CATALOG))
        val config = requireNotNull(DesktopConfig.parse(json, "test"))
        assertEquals("只丢没有 /spider 路由的站点，声明类型不参与过滤", 3, config.sources.size)
        val wogg = config.sources.first { it.name == "玩偶|4K" }
        assertEquals("wogg", wogg.key)
        assertEquals(
            "node: 前缀 + bundle 地址 + 显式路由，避免运行时探测",
            "node:https://host/cat/index.js.md5#/spider/wogg/3",
            wogg.api,
        )
        assertEquals("路由 key 必须能解析回来", "wogg", com.github.avbox.desktop.node.DesktopNodeRoute.parse(wogg.api)?.key)
        assertEquals(3, wogg.type)
        assertNull(DesktopSourceSupport.unsupportedLabel(wogg))
        assertEquals("indexs 需保留", 1, config.sources.first { it.name == "豆瓣|首页" }.indexs)
    }

    @Test
    fun catalogKeepsSitesWithoutDeclaringSpiderType() {
        val config = requireNotNull(
            DesktopConfig.parse(
                requireNotNull(DesktopSourceConfig.sitesFromCatalog("https://h/cat/index.js", CATALOG)),
                "t",
            ),
        )
        val push = config.sources.first { it.name == "推送" }
        assertEquals("声明 type=4 的站点必须保留", "push", push.key)
        assertEquals("配置层 type 统一为 3", 3, push.type)
        assertEquals(
            "路由段按源自己声明的类型走",
            "node:https://h/cat/index.js#/spider/push/4",
            push.api,
        )
        assertEquals("站点自定义字段必须透传", 1, push.playerType)
    }

    @Test
    fun catalogPassesThroughAllSiteFields() {
        val config = requireNotNull(
            DesktopConfig.parse(
                requireNotNull(DesktopSourceConfig.sitesFromCatalog("https://h/cat/index.js", CATALOG)),
                "t",
            ),
        )
        val douban = config.sources.first { it.name == "豆瓣|首页" }
        assertEquals("categories 不得被白名单裁掉", listOf("电影", "剧集"), douban.categories)
        assertEquals("changeable 不得被白名单裁掉", 0, douban.changeable)
        assertEquals("源没写 timeout 时要给 node 源的默认值", 60, douban.timeout)
    }

    @Test
    fun catalogKeepsSourceRouteSegmentAndExt() {
        val catalog = """
            {"video":{"sites":[
              {"key":"nodejs_legacy","name":"旧形态","type":3,"api":"/spider/legacy/1"},
              {"key":"nodejs_baseset","name":"配置","type":3,"api":"/spider/baseset/3","ext":"{\"a\":1}"}
            ]}}
        """.trimIndent()
        val config = requireNotNull(
            DesktopConfig.parse(requireNotNull(DesktopSourceConfig.sitesFromCatalog("https://h/cat/index.js", catalog)), "t"),
        )
        val legacy = config.sources.first { it.key == "legacy" }
        assertEquals("源自己声明的路由段必须原样保留", "node:https://h/cat/index.js#/spider/legacy/1", legacy.api)
        assertEquals("配置层 type 统一为 3", 3, legacy.type)
        val cfg = config.sources.first { it.key == "baseset" }
        assertEquals("key 取站点自己的 key（去 nodejs_ 前缀）", "baseset", cfg.key)
        assertEquals("站点 ext 必须透传到宿主", "{\"a\":1}", cfg.ext)
    }

    @Test
    fun catalogUnwrapsDataEnvelopeAndKeepsVideoExtras() {
        val catalog = """
            {"data":{"video":{
              "sites":[{"key":"nodejs_a","name":"A","type":3,"api":"/spider/a/3"}],
              "parses":[{"name":"jx","type":1,"url":"https://jx/x"}],
              "flags":["qq"]
            }}}
        """.trimIndent()
        val config = requireNotNull(
            DesktopConfig.parse(requireNotNull(DesktopSourceConfig.sitesFromCatalog("https://h/cat/index.js", catalog)), "t"),
        )
        assertEquals(listOf("a"), config.sources.map { it.key })
        assertEquals("video 里的解析规则不得丢", 1, config.parses.size)
        assertEquals("video 里的 flags 不得丢", listOf("qq"), config.flags)
    }

    @Test
    fun catalogDropsRuntimeDanmuSearchUrlButKeepsOtherExtras() {
        val catalog = """
            {"video":{
              "danmuSearchUrl":"http://127.0.0.1:6447/danmusearch",
              "parses":[{"name":"jx","type":1,"url":"https://jx/x"}],
              "flags":["qq"],
              "sites":[{"key":"nodejs_a","name":"A","type":3,"api":"/spider/a/3"}]
            }}
        """.trimIndent()
        val body = requireNotNull(DesktopSourceConfig.sitesFromCatalog("https://h/cat/index.js", catalog))
        val obj = JSONObject(body)
        assertFalse("本地随机端口弹幕地址不得写入配置正文", obj.has("danmuSearchUrl"))
        assertEquals(1, obj.getJSONArray("parses").length())
        assertEquals(1, obj.getJSONArray("flags").length())
        val withOtherPort = requireNotNull(
            DesktopSourceConfig.sitesFromCatalog(
                "https://h/cat/index.js",
                catalog.replace("6447", "6736"),
            ),
        )
        assertEquals(body, withOtherPort)
    }

    @Test
    fun catalogKeepsSubRouteSitesWithUniqueKeys() {
        val catalog = """
            {"video":{"sites":[
              {"key":"nodejs_alist_a","name":"A","type":3,"api":"/spider/alist-video/3/server/acc_a"},
              {"key":"nodejs_alist_b","name":"B","type":3,"api":"/spider/alist-video/3/server/acc_b"},
              {"key":"nodejs_emby_1","name":"E","type":3,"api":"/spider/emby/3/server/srv1"}
            ]}}
        """.trimIndent()
        val config = requireNotNull(
            DesktopConfig.parse(requireNotNull(DesktopSourceConfig.sitesFromCatalog("https://h/cat/index.js", catalog)), "t"),
        )
        assertEquals(
            "多账号同 spider 的站点必须都保留且 key 唯一",
            listOf("alist_a", "alist_b", "emby_1"),
            config.sources.map { it.key },
        )
        assertEquals(
            "子路径必须完整带进路由",
            "node:https://h/cat/index.js#/spider/alist-video/3/server/acc_b",
            config.sources[1].api,
        )
        assertNull(DesktopSourceSupport.unsupportedLabel(config.sources[1]))
    }

    @Test
    fun catalogToleratesNullAndNonScalarFields() {
        val catalog = """
            {"video":{"sites":[
              {"key":"nodejs_a","name":null,"type":3,"api":"/spider/a/3"},
              {"key":null,"name":{},"type":3,"api":"/spider/b/3"}
            ]}}
        """.trimIndent()
        val config = requireNotNull(
            DesktopConfig.parse(requireNotNull(DesktopSourceConfig.sitesFromCatalog("https://h/cat/index.js", catalog)), "t"),
        )
        assertEquals("null key 必须回落到路由段", listOf("a", "b"), config.sources.map { it.key })
        assertEquals("null/对象 name 必须回落到 key", listOf("a", "b"), config.sources.map { it.name })
    }

    @Test
    fun catalogWithoutUsableSitesIsNull() {
        assertNull(DesktopSourceConfig.sitesFromCatalog("https://host/a.js", "{}"))
        assertNull(DesktopSourceConfig.sitesFromCatalog("https://host/a.js", "不是 json"))
        assertNull(DesktopSourceConfig.sitesFromCatalog("https://host/a.js", NO_SITES))
    }

    @Test
    fun keyIsStableAndUnique() {
        val first = DesktopSourceConfig.keyOf("https://host/a.js")
        assertEquals(first, DesktopSourceConfig.keyOf("https://host/a.js"))
        assertNotEquals(first, DesktopSourceConfig.keyOf("https://host/b.js"))
    }

    private companion object {

        private val CATALOG = """
            {"video":{"sites":[
              {"key":"nodejs_wogg","name":"玩偶|4K","type":3,"api":"/spider/wogg/3","searchable":1,"quickSearch":1,"filterable":1},
              {"key":"nodejs_douban","name":"豆瓣|首页","type":3,"indexs":1,"api":"/spider/douban/3","categories":["电影","剧集"],"changeable":0},
              {"key":"nodejs_push","name":"推送","type":4,"api":"/spider/push/4","playerType":1},
              {"key":"broken","name":"坏","type":3,"api":"csp_X"}
            ]}}
        """.trimIndent()

        private val NO_SITES =
            """{"video":{"sites":[{"key":"broken","name":"坏","api":"csp_X"}]}}"""
    }
}
