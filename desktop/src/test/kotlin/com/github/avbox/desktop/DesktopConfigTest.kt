package com.github.avbox.desktop

import com.github.avbox.osc.util.KV
import com.github.avbox.shared.core.PlatformEnv
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class DesktopConfigTest {

    private val root = File(System.getProperty("java.io.tmpdir"), "avbox-s5-config-" + System.nanoTime())

    private val config = """
        {
          "sites": [
            {"key": "demo", "name": "最小源", "type": 3, "api": "https://example.com/spider.py"},
            {"key": "json-src", "name": "JSON 源", "type": 0, "api": "https://example.com/api.php", "hide": 1}
          ]
        }
    """.trimIndent()

    private val catalog = """
        {"video":{"sites":[
          {"key":"nodejs_wogg","name":"玩偶|4K","type":3,"api":"/spider/wogg/3","searchable":1,"quickSearch":1,"filterable":1},
          {"key":"nodejs_push","name":"推送","type":4,"api":"/spider/push/4"},
          {"key":"nodejs_duoduo","name":"多多|4K","type":3,"api":"/spider/duoduo/3","searchable":1,"quickSearch":1,"filterable":1}
        ]}}
    """.trimIndent()

    @Before
    fun setUp() {
        DesktopPlatformEnv.install(root)
        KV.install(PlatformEnv.current().store)
        DesktopConfigStore.clear()
        DesktopConfigStore.siteCatalogProvider = null
        DesktopConfigStore.clientJsVerifier = null
        DesktopConfigStore.siteEntryDropper = null
        DesktopConfigStore.nodeStampProvider = null
    }

    @After
    fun tearDown() {
        DesktopConfigStore.siteCatalogProvider = null
        DesktopConfigStore.clientJsVerifier = null
        DesktopConfigStore.siteEntryDropper = null
        DesktopConfigStore.nodeStampProvider = null
        DesktopConfigStore.clear()
        root.deleteRecursively()
    }

    @Test
    fun parseKeepsOrderAndDefaultsHomeToFirstVisible() {
        val parsed = requireNotNull(DesktopConfig.parse(config, "test"))
        assertEquals(2, parsed.sources.size)
        assertEquals("demo", parsed.sources[0].key)
        assertEquals(3, parsed.sources[0].type)
        assertEquals("demo", parsed.homeSourceBean()?.key)
        assertNull(parsed.homeKey)
    }

    @Test
    fun preferredHomeKeyWinsWhenPresent() {
        val parsed = requireNotNull(DesktopConfig.parse(config, "test", "json-src"))
        assertEquals("json-src", parsed.homeSourceBean()?.key)

        val fallback = requireNotNull(DesktopConfig.parse(config, "test", "missing-key"))
        assertNull(fallback.homeKey)
        assertEquals("demo", fallback.homeSourceBean()?.key)
    }

    @Test
    fun parseRejectsNonVodOrBrokenInput() {
        assertNull(DesktopConfig.parse("", "x"))
        assertNull(DesktopConfig.parse("不是 json", "x"))
        assertNull(DesktopConfig.parse("""{"urls":[{"name":"仓","url":"http://a"}]}""", "x"))
        assertNull(DesktopConfig.parse("""{"sites":[]}""", "x"))
    }

    @Test
    fun parseKeepsGlobalSpider() {
        val json = """{"spider":"https://example.com/a.jpg;md5;abc","sites":[{"key":"a","name":"A","type":3,"api":"csp_A"}]}"""
        val parsed = requireNotNull(DesktopConfig.parse(json, "test"))
        assertEquals("https://example.com/a.jpg;md5;abc", parsed.spider)
        assertEquals("https://example.com/a.jpg;md5;abc", parsed.withHomeKey(null).spider)
        assertEquals("", requireNotNull(DesktopConfig.parse(config, "test")).spider)
    }

    @Test
    fun importFromFilePersistsAndReloads() {
        val file = File(root, "profile.json")
        file.writeText(config, Charsets.UTF_8)

        val imported = requireNotNull(DesktopConfigStore.importFromOrigin("file:///" + file.absolutePath.replace('\\', '/')))
        assertEquals(2, imported.sources.size)
        assertEquals("demo", DesktopConfigStore.current().sources[0].key)

        val reloaded = DesktopConfigStore.loadFromKv()
        assertEquals(2, reloaded.sources.size)
        assertEquals("demo", reloaded.source("demo")?.key)
        assertNotNull(reloaded.homeSourceBean())
    }

    @Test
    fun importFromPlainPathWorks() {
        val file = File(root, "profile2.json")
        file.writeText(config, Charsets.UTF_8)
        val imported = requireNotNull(DesktopConfigStore.importFromOrigin(file.absolutePath))
        assertEquals(2, imported.sources.size)
    }

    @Test
    fun brokenOriginKeepsPreviousConfig() {
        requireNotNull(DesktopConfigStore.importFromText(config, "first"))
        assertNull(DesktopConfigStore.importFromOrigin(File(root, "missing.json").absolutePath))
        assertEquals("应该保留上一次可用配置", 2, DesktopConfigStore.current().sources.size)
    }

    @Test
    fun jsUrlWithoutCatalogProviderFails() {
        DesktopConfigStore.siteCatalogProvider = null
        val result = DesktopConfigStore.importChecked("https://host/cat/index.js", "玩偶")
        assertTrue(result is ConfigImport.Failed)
    }

    @Test
    fun jsUrlExpandsFromCatalog() {
        DesktopConfigStore.siteCatalogProvider = { catalog }
        val result = DesktopConfigStore.importChecked("https://host/cat/index.js.md5", "源")
        assertTrue(result is ConfigImport.Ready)
        val config = DesktopConfigStore.current()
        assertEquals(3, config.sources.size)
        assertEquals("wogg", config.sources[0].key)
        assertEquals("玩偶|4K", config.sources[0].name)
        assertEquals(
            "站点必须声明 node: 路由，运行时不再探测",
            "node:https://host/cat/index.js.md5#/spider/wogg/3",
            config.sources[0].api,
        )
        assertEquals("声明 type=4 的站点也要保留", "push", config.sources[1].key)
        assertEquals("配置层 type 统一为 3", 3, config.sources[1].type)
    }

    @Test
    fun clientJsFallbackIsRejectedWhenItCannotServe() {
        DesktopConfigStore.siteCatalogProvider = {
            throw IllegalStateException("node source exited before listening (no port reported, code=0)")
        }
        DesktopConfigStore.clientJsVerifier = { _, _ -> false }
        val result = DesktopConfigStore.importChecked("https://host/lmentor/index.js", "龙腾")
        assertTrue(result is ConfigImport.Failed)
        assertTrue((result as ConfigImport.Failed).reason.contains("客户端 js"))
    }

    @Test
    fun jsUrlFallsBackToClientJsWhenNodeExits() {
        DesktopConfigStore.siteCatalogProvider = {
            throw IllegalStateException("node source exited before listening (no port reported, code=0)")
        }
        val result = DesktopConfigStore.importChecked("https://host/lmentor/index.js", "龙腾")
        assertTrue(result is ConfigImport.Ready)
        val site = DesktopConfigStore.current().sources.single()
        assertEquals("lmentor", site.key)
        assertEquals("https://host/lmentor/index.js", site.api)
        assertEquals(3, site.type)
    }

    @Test
    fun localBundleExpandsFromCatalog() {
        val dir = File(root, "bundle").apply { mkdirs() }
        File(dir, "index.js").writeText("module.exports = {start(){}}", Charsets.UTF_8)
        DesktopConfigStore.siteCatalogProvider = { catalog }
        val result = DesktopConfigStore.importChecked(dir.absolutePath, "本地源")
        assertTrue(result is ConfigImport.Ready)
        val site = DesktopConfigStore.current().sources.first()
        assertEquals("wogg", site.key)
        assertTrue("本地 bundle 也必须写 node: 路由", site.api.orEmpty().startsWith("node:"))
        assertTrue(site.api.orEmpty().endsWith("#/spider/wogg/3"))
    }

    @Test
    fun localDirectoryWithoutIndexIsRejected() {
        val dir = File(root, "broken").apply { mkdirs() }
        File(dir, "index.config.js").writeText("module.exports = {}", Charsets.UTF_8)
        val result = DesktopConfigStore.importChecked(dir.absolutePath, "本地源")
        assertTrue(result is ConfigImport.Failed)
        assertTrue((result as ConfigImport.Failed).reason.contains("node bundle"))
    }

    @Test
    fun localJsFileWithoutBundleIsRejected() {
        val file = File(root, "spider.js")
        file.writeText("module.exports = {}", Charsets.UTF_8)
        val result = DesktopConfigStore.importChecked(file.absolutePath)
        assertTrue(result is ConfigImport.Failed)
        assertTrue((result as ConfigImport.Failed).reason.contains("node bundle"))
    }

    @Test
    fun localConfigFilePointsToIndexJs() {
        val dir = File(root, "bundle2").apply { mkdirs() }
        File(dir, "index.js").writeText("module.exports = {}", Charsets.UTF_8)
        File(dir, "index.config.js").writeText("module.exports = {}", Charsets.UTF_8)
        val result = DesktopConfigStore.importChecked(File(dir, "index.config.js").absolutePath)
        assertTrue(result is ConfigImport.Failed)
        assertTrue((result as ConfigImport.Failed).reason.contains("index.js"))
    }

    @Test
    fun localPathWithHashIsRejected() {
        val dir = File(root, "hash#dir").apply { mkdirs() }
        File(dir, "index.js").writeText("module.exports = {}", Charsets.UTF_8)
        val result = DesktopConfigStore.importChecked(dir.absolutePath)
        assertTrue(result is ConfigImport.Failed)
        assertTrue((result as ConfigImport.Failed).reason.contains("#"))
    }

    @Test
    fun failedLocalCatalogDropsEntry() {
        val dir = File(root, "bundle3").apply { mkdirs() }
        File(dir, "index.js").writeText("module.exports = {}", Charsets.UTF_8)
        var dropped = ""
        DesktopConfigStore.siteEntryDropper = { dropped = it }
        DesktopConfigStore.siteCatalogProvider = {
            throw IllegalStateException("node source exited before listening (no port reported, code=0)")
        }
        try {
            val result = DesktopConfigStore.importChecked(dir.absolutePath, "本地源")
            assertTrue(result is ConfigImport.Failed)
            assertEquals("本地导入失败必须废弃 entry", dir.absolutePath, dropped)
        } finally {
            DesktopConfigStore.siteEntryDropper = null
        }
    }

    @Test
    fun localCatalogTimeoutKeepsCache() {
        val dir = File(root, "bundle4").apply { mkdirs() }
        File(dir, "index.js").writeText("module.exports = {}", Charsets.UTF_8)
        var dropped = 0
        DesktopConfigStore.siteEntryDropper = { dropped++ }
        DesktopConfigStore.siteCatalogProvider = { null }
        try {
            val result = DesktopConfigStore.importChecked(dir.absolutePath, "本地源")
            assertTrue(result is ConfigImport.Failed)
            assertTrue((result as ConfigImport.Failed).reason.contains("重试"))
            assertEquals("超时不得清缓存", 0, dropped)
        } finally {
            DesktopConfigStore.siteEntryDropper = null
        }
    }

    @Test
    fun repeatedImportOfSameTargetIsCoalesced() {
        var calls = 0
        DesktopConfigStore.siteCatalogProvider = {
            calls++
            catalog
        }
        val first = DesktopConfigStore.importChecked("https://host/cat/index.js", "源")
        val second = DesktopConfigStore.importChecked("https://host/cat/index.js", "源")
        assertTrue(first is ConfigImport.Ready)
        assertTrue(second is ConfigImport.Ready)
        assertEquals("同一目标短时间重复导入不得重跑一次", 1, calls)
    }

    @Test
    fun reimportAfterOtherConfigIsNotCoalesced() {
        var calls = 0
        DesktopConfigStore.siteCatalogProvider = {
            calls++
            catalog
        }
        DesktopConfigStore.importChecked("https://host/cat/index.js", "源A")
        DesktopConfigStore.importChecked("https://host/other/index.js", "源B")
        DesktopConfigStore.importChecked("https://host/cat/index.js", "源A")
        assertEquals("中间插入了别的配置，回到原目标必须重新导入", 3, calls)
    }

    @Test
    fun emptySearchSelectionIsNotTreatedAsAll() {
        requireNotNull(DesktopConfigStore.importFromText(config, "test"))
        DesktopConfigStore.setSearchKeys(emptySet())
        assertTrue("全不选必须真的一个都不搜", DesktopConfigStore.searchKeys().isEmpty())
        DesktopConfigStore.setSearchKeys(setOf("demo"))
        assertEquals(setOf("demo"), DesktopConfigStore.searchKeys())
    }

    @Test
    fun exactMatchSettingRoundTrips() {
        assertFalse(DesktopConfigStore.exactMatch())
        DesktopConfigStore.setExactMatch(true)
        assertTrue(DesktopConfigStore.exactMatch())
    }

    @Test
    fun missingLocalJsPathIsRejectedWithoutFetch() {
        val missing = File(root, "spider.js").absolutePath
        val result = DesktopConfigStore.importChecked(missing)
        assertTrue(result is ConfigImport.Failed)
        assertEquals("本地源文件不存在，且没有可用副本", (result as ConfigImport.Failed).reason)
    }

    @Test
    fun missingLocalPyFallsBackToPackedCopy() {
        val file = File(root, "spider.py")
        file.writeText("print(1)", Charsets.UTF_8)
        requireNotNull(DesktopLocalSource.packPyTarget(file.absolutePath))
        file.delete()
        val imported = requireNotNull(DesktopConfigStore.importFromOrigin(file.absolutePath))
        assertEquals("源文件删除后必须能用打包副本", 1, imported.sources.size)
    }

    @Test
    fun autoRefreshTargetOnlyAcceptsPlainSubscription() {
        assertTrue(DesktopConfigStore.autoRefreshable("https://host/tv"))
        assertTrue(DesktopConfigStore.autoRefreshable("http://host/tv.json"))
        assertTrue("域名里含 .py 不能当成 py 源", DesktopConfigStore.autoRefreshable("https://sub.pytv.com/tv.json"))
        assertFalse(DesktopConfigStore.autoRefreshable("https://host/spider.py"))
        assertFalse(DesktopConfigStore.autoRefreshable("https://host/spider.py?token=1"))
        assertFalse(DesktopConfigStore.autoRefreshable("https://host/cat/index.js"))
        assertFalse(DesktopConfigStore.autoRefreshable("https://host/cat/index.js?token=1"))
        assertFalse(DesktopConfigStore.autoRefreshable("https://host/cat/index.js#frag"))
        assertFalse(DesktopConfigStore.autoRefreshable("node:https://host/cat/index.js#/spider/a/3"))
        assertFalse(DesktopConfigStore.autoRefreshable("file:///tmp/a.json"))
        assertFalse(DesktopConfigStore.autoRefreshable("C:\\tv\\a.json"))
        assertFalse(DesktopConfigStore.autoRefreshable(""))
    }

    @Test
    fun refreshedBodyAppliesOnlyWhenChanged() {
        requireNotNull(DesktopConfigStore.importFromText(config, "https://host/tv"))
        assertFalse("内容未变不得重写", DesktopConfigStore.applyRefreshedBody("https://host/tv", config))
        assertEquals("内容未变时不能被当成丢弃", "https://host/tv", DesktopConfigStore.activeSubscribe())
        assertEquals(2, DesktopConfigStore.current().sources.size)

        val next = config.replace("\"json-src\"", "\"json-src2\"")
        assertTrue("站点变化必须应用", DesktopConfigStore.applyRefreshedBody("https://host/tv", next))
        assertNotNull(DesktopConfigStore.current().source("json-src2"))
        assertEquals(2, DesktopConfigStore.loadFromKv().sources.size)
        assertEquals("https://host/tv", DesktopConfigStore.activeSubscribe())
    }

    @Test
    fun refreshedBodyDropsWhenActiveSubscriptionChanged() {
        requireNotNull(DesktopConfigStore.importFromText(config, "https://host/a"))
        val next = config.replace("\"json-src\"", "\"json-src2\"")
        assertFalse(
            "fetch 期间切换了订阅，旧订阅的响应必须丢弃",
            DesktopConfigStore.applyRefreshedBody("https://host/b", next),
        )
        assertEquals("https://host/a", DesktopConfigStore.activeSubscribe())
        assertEquals(2, DesktopConfigStore.current().sources.size)
        assertNull(DesktopConfigStore.current().source("json-src2"))
    }

    @Test
    fun brokenRefreshedBodyKeepsCurrentConfig() {
        requireNotNull(DesktopConfigStore.importFromText(config, "https://host/tv"))
        assertFalse(DesktopConfigStore.applyRefreshedBody("https://host/tv", """{"sites":[]}"""))
        assertFalse(DesktopConfigStore.applyRefreshedBody("https://host/tv", "<html></html>"))
        assertEquals("坏响应不得覆盖好配置", 2, DesktopConfigStore.current().sources.size)
    }

    @Test
    fun activeRefreshSkipsNonRemoteSubscription() {
        requireNotNull(DesktopConfigStore.importFromText(config, "local-label"))
        assertNull(DesktopConfigStore.fetchActiveChangedBody())
        assertEquals(2, DesktopConfigStore.current().sources.size)
    }

    @Test
    fun nodeCatalogRefreshThrottlesByStamp() {
        val label = "https://host/cat/index.js.md5"
        requireNotNull(DesktopConfigStore.importFromText(config, label))
        val calls = AtomicInteger()
        DesktopConfigStore.nodeStampProvider = { "a".repeat(32) }
        DesktopConfigStore.siteCatalogProvider = { calls.incrementAndGet(); catalog }
        val first = DesktopConfigStore.fetchNodeCatalogChanged()
        assertNotNull("指纹变化必须触发 catalog", first)
        assertTrue("站点变化必须应用", DesktopConfigStore.applyNodeCatalogRefresh(requireNotNull(first)))
        assertEquals(1, calls.get())
        assertNull("指纹未变不得再跑 catalog", DesktopConfigStore.fetchNodeCatalogChanged())
        assertEquals("节流后不得重复请求", 1, calls.get())
        DesktopConfigStore.nodeStampProvider = { "b".repeat(32) }
        assertNotNull("指纹变化必须重新 catalog", DesktopConfigStore.fetchNodeCatalogChanged())
        assertEquals(2, calls.get())
    }

    @Test
    fun nodeCatalogRefreshAdvancesStampEvenWhenContentUnchanged() {
        val label = "https://host/cat/index.js.md5"
        val nodeBody = requireNotNull(DesktopSourceConfig.sitesFromCatalog(label, catalog))
        requireNotNull(DesktopConfigStore.importFromText(nodeBody, label))
        val calls = AtomicInteger()
        DesktopConfigStore.nodeStampProvider = { "c".repeat(32) }
        DesktopConfigStore.siteCatalogProvider = { calls.incrementAndGet(); catalog }
        val candidate = requireNotNull(DesktopConfigStore.fetchNodeCatalogChanged())
        assertFalse("内容未变不算热更新", DesktopConfigStore.applyNodeCatalogRefresh(candidate))
        assertNull("内容未变也要推进版本戳，下次启动必须节流", DesktopConfigStore.fetchNodeCatalogChanged())
        assertEquals(1, calls.get())
    }

    @Test
    fun nodeCatalogRefreshDropsWhenActiveSubscriptionChanged() {
        val label = "https://host/cat/index.js.md5"
        requireNotNull(DesktopConfigStore.importFromText(config, label))
        DesktopConfigStore.nodeStampProvider = { "d".repeat(32) }
        DesktopConfigStore.siteCatalogProvider = { catalog }
        val candidate = requireNotNull(DesktopConfigStore.fetchNodeCatalogChanged())
        requireNotNull(DesktopConfigStore.importFromText(config, "https://host/other/index.js.md5"))
        assertFalse("拉取期间切换订阅必须丢弃", DesktopConfigStore.applyNodeCatalogRefresh(candidate))
        assertEquals("https://host/other/index.js.md5", DesktopConfigStore.activeSubscribe())
        assertEquals(2, DesktopConfigStore.current().sources.size)
    }

    @Test
    fun nodeCatalogRefreshOnlyTargetsRemoteNodeSubscription() {
        DesktopConfigStore.nodeStampProvider = { "e".repeat(32) }
        val calls = AtomicInteger()
        DesktopConfigStore.siteCatalogProvider = { calls.incrementAndGet(); catalog }
        val labels = listOf(
            "https://host/tv.json",
            "https://host/spider.py",
            "file:///tmp/a.json",
            "C:\\tv\\a.json",
            "",
        )
        for (label in labels) {
            DesktopConfigStore.importFromText(config, label)
            assertNull("非远端 node 订阅不得触发 catalog: $label", DesktopConfigStore.fetchNodeCatalogChanged())
        }
        assertEquals(0, calls.get())
    }

    @Test
    fun nodeCatalogRefreshSkipsWhenStampUnavailable() {
        requireNotNull(DesktopConfigStore.importFromText(config, "https://host/cat/index.js.md5"))
        val calls = AtomicInteger()
        DesktopConfigStore.nodeStampProvider = { null }
        DesktopConfigStore.siteCatalogProvider = { calls.incrementAndGet(); catalog }
        assertNull("拿不到远端指纹不得 catalog", DesktopConfigStore.fetchNodeCatalogChanged())
        assertEquals(0, calls.get())
    }

    @Test
    fun nodeCatalogRefreshFailureKeepsConfigAndStamp() {
        val label = "https://host/cat/index.js.md5"
        requireNotNull(DesktopConfigStore.importFromText(config, label))
        DesktopConfigStore.nodeStampProvider = { "f".repeat(32) }
        DesktopConfigStore.siteCatalogProvider = { throw IllegalStateException("node source unavailable") }
        assertNull("catalog 失败不得产出候选", DesktopConfigStore.fetchNodeCatalogChanged())
        assertEquals("坏响应不得覆盖好配置", 2, DesktopConfigStore.current().sources.size)
        DesktopConfigStore.siteCatalogProvider = { catalog }
        assertNotNull("失败后指纹未推进，恢复后仍可刷新", DesktopConfigStore.fetchNodeCatalogChanged())
    }

    @Test
    fun clearResetsNodeCatalogStamp() {
        val label = "https://host/cat/index.js.md5"
        requireNotNull(DesktopConfigStore.importFromText(config, label))
        DesktopConfigStore.nodeStampProvider = { "0".repeat(32) }
        DesktopConfigStore.siteCatalogProvider = { catalog }
        val candidate = requireNotNull(DesktopConfigStore.fetchNodeCatalogChanged())
        DesktopConfigStore.applyNodeCatalogRefresh(candidate)
        assertNull(DesktopConfigStore.fetchNodeCatalogChanged())
        DesktopConfigStore.clear()
        DesktopConfigStore.importFromText(config, label)
        assertNotNull("clear 必须清掉版本戳", DesktopConfigStore.fetchNodeCatalogChanged())
    }

    @Test
    fun clearResetsEverything() {
        requireNotNull(DesktopConfigStore.importFromText(config, "first"))
        DesktopConfigStore.clear()
        assertTrue(DesktopConfigStore.current().isEmpty)
        assertTrue(DesktopConfigStore.loadFromKv().isEmpty)
    }

    @Test
    fun importCheckedReportsNonConfigContent() {
        val page = File(root, "nav.html")
        page.writeText("<!DOCTYPE html><html><body>导航</body></html>", Charsets.UTF_8)
        val result = DesktopConfigStore.importChecked(page.absolutePath)
        assertTrue("非配置内容应判 Failed: $result", result is ConfigImport.Failed)
        assertEquals("返回的是网页，不是订阅配置", (result as ConfigImport.Failed).reason)
    }

    @Test
    fun importCheckedReportsLiveSource() {
        val file = File(root, "live.m3u")
        file.writeText("#EXTM3U\n#EXTINF:-1,CCTV1\nhttp://a/1.m3u8\n", Charsets.UTF_8)
        val result = DesktopConfigStore.importChecked(file.absolutePath)
        assertTrue("直播源应判 Failed: $result", result is ConfigImport.Failed)
        assertEquals("这是直播源，不是点播订阅配置", (result as ConfigImport.Failed).reason)
    }

    @Test
    fun importCheckedReportsMissingSites() {
        val file = File(root, "nosites.json")
        file.writeText("""{"urls":[]}""", Charsets.UTF_8)
        val result = DesktopConfigStore.importChecked(file.absolutePath)
        assertTrue("缺少 sites 应判 Failed: $result", result is ConfigImport.Failed)
        assertEquals("不是有效的 TVBox 配置（缺少 sites）", (result as ConfigImport.Failed).reason)
    }

    @Test
    fun importCheckedUnpacksImageCarrier() {
        val payload = java.util.Base64.getEncoder().encodeToString(config.toByteArray(Charsets.UTF_8))
        val carrier = File(root, "carrier.bmp")
        carrier.writeText("\uFFFD\uFFFDJFIF\u0000\u0001BM" + "Ab3dE9z1**" + payload, Charsets.UTF_8)

        val result = DesktopConfigStore.importChecked(carrier.absolutePath)
        assertTrue("图种应能解包: $result", result is ConfigImport.Ready)
        assertEquals(2, (result as ConfigImport.Ready).config.sources.size)
        assertEquals(2, DesktopConfigStore.loadFromKv().sources.size)
    }

    @Test
    fun importCheckedDecodesCipherConfig() {
        val file = File(root, "sun.json")
        file.writeText(cipherCarrier(config), Charsets.UTF_8)

        val result = DesktopConfigStore.importChecked(file.absolutePath)
        assertTrue("加密配置应能解包: $result", result is ConfigImport.Ready)
        assertEquals(2, (result as ConfigImport.Ready).config.sources.size)
        assertEquals(2, DesktopConfigStore.loadFromKv().sources.size)
    }

    @Test
    fun unpackPackedKeepsPlainAndBrokenInput() {
        assertEquals(config, DesktopConfig.unpackPacked(config))
        val broken = "BM\uFFFD" + "Ab3dE9z1**" + "not-base64@@"
        assertEquals(broken, DesktopConfig.unpackPacked(broken))
    }

    @Test
    fun subscribeListUpsertsRenamesAndRemoves() {
        DesktopConfigStore.addSubscribe("", "https://a.example/tv")
        DesktopConfigStore.addSubscribe("B", "https://b.example/tv")
        assertEquals(2, DesktopConfigStore.subscribes().size)

        DesktopConfigStore.addSubscribe("A2", "https://a.example/tv")
        val renamed = DesktopConfigStore.subscribes()
        assertEquals("同名 url 应覆盖不重复", 2, renamed.size)
        assertEquals("A2", parseName(renamed, "https://a.example/tv"))

        DesktopConfigStore.renameSubscribe("https://b.example/tv", "B2", "https://b2.example/tv")
        assertEquals("B2", parseName(DesktopConfigStore.subscribes(), "https://b2.example/tv"))

        DesktopConfigStore.removeSubscribe("https://a.example/tv")
        val left = DesktopConfigStore.subscribes()
        assertEquals(1, left.size)
        assertEquals("https://b2.example/tv", parseUrl(left.first()))
    }

    private fun cipherCarrier(json: String, key: String = "1234567890123000", iv: String = "1234567890123000"): String {
        val cipher = javax.crypto.Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(
            javax.crypto.Cipher.ENCRYPT_MODE,
            javax.crypto.spec.SecretKeySpec(key.toByteArray(Charsets.UTF_8), "AES"),
            javax.crypto.spec.IvParameterSpec(iv.toByteArray(Charsets.UTF_8)),
        )
        val data = cipher.doFinal(json.toByteArray(Charsets.UTF_8)).toHex()
        return "2423" + key.take(13).toByteArray(Charsets.UTF_8).toHex() + "2324" + data + iv.take(13).toByteArray(Charsets.UTF_8).toHex()
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it.toInt() and 0xFF) }

    private fun parseName(items: List<String>, url: String): String =
        items.first { parseUrl(it) == url }.substringBefore("\t")

    private fun parseUrl(value: String): String =
        if ('\t' in value) value.substringAfter("\t") else value
}
