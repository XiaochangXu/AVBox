package com.github.avbox.osc.api

import com.github.avbox.osc.bean.LiveChannelGroup
import com.github.avbox.osc.bean.LiveSettingGroup
import com.github.avbox.osc.bean.ParseBean
import com.github.avbox.osc.data.settings.LiveSettingsStore
import com.github.avbox.osc.net.HttpClients
import com.github.avbox.osc.sourcedata.ApiQueries
import com.github.avbox.osc.util.AdBlocker
import com.github.avbox.osc.util.AppContextHolder
import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.KVKeys
import com.github.avbox.osc.util.LocalAddress
import com.github.avbox.osc.util.VideoParseRuler
import com.github.avbox.shared.core.KeyValueStore
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.ArrayList
import java.util.Collections
import java.util.HashMap
import java.util.concurrent.Callable
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class ApiConfigSnapshotTest {

    private class RecordingStore : KeyValueStore {
        private val values = ConcurrentHashMap<String, String>()
        val writes: MutableList<String> = Collections.synchronizedList(ArrayList())
        val removals: MutableList<String> = Collections.synchronizedList(ArrayList())

        override fun encode(key: String, value: String): Boolean {
            values[key] = value
            writes.add(key)
            return true
        }

        override fun decodeString(key: String): String? = values[key]

        override fun containsKey(key: String): Boolean = values.containsKey(key)

        override fun removeValueForKey(key: String) {
            values.remove(key)
            removals.add(key)
        }

        override fun allKeys(): Array<String>? = values.keys.toTypedArray()

        fun clearLog() {
            writes.clear()
            removals.clear()
        }
    }

    private lateinit var store: RecordingStore
    private lateinit var api: ApiConfig

    @Before
    fun setUp() {
        val app = RuntimeEnvironment.getApplication()
        AppContextHolder.install(app)
        store = RecordingStore()
        KV.install(store)
        LocalAddress.provider = { "http://127.0.0.1:9978/" }
        api = ApiConfig.get()
        HttpClients.hostsProvider = { api.myHost() }
        LiveSettingsStore.setConnectTimeoutIndex(1)
        LiveSettingsStore.setShowTime(false)
        LiveSettingsStore.setShowNetSpeed(false)
        LiveSettingsStore.setChannelReverse(false)
        LiveSettingsStore.setCrossGroup(false)
        LiveSettingsStore.replaceGroupList(JsonArray())
        api.clearVodConfig()
        api.clearLiveConfigResult()
        api.clearLiveHosts()
        VideoParseRuler.clearRule()
        AdBlocker.clear()
        store.clearLog()
    }

    @After
    fun tearDown() {
        LocalAddress.provider = null
        HttpClients.myHosts = null
        HttpClients.setProxyList(null)
        com.github.catvod.net.OkHttp.reset()
        api.clearLoader()
    }

    private fun loadVod(url: String, json: String) {
        KV.put(KVKeys.API_URL, url)
        api.parseJson(url, json)
    }

    private fun vodJson(
        keys: List<String> = listOf("s1", "s2"),
        parseNames: List<String> = listOf("P1", "P2"),
        danmaku: String = "http://danmu",
        spider: String = "http://jar/main.jar",
        hosts: String = "vod.example=1.2.3.4",
        extra: String = "",
    ): String {
        val sites = keys.joinToString(",") { key ->
            val hide = if (key.contains("hid")) ",\"hide\":1" else ""
            """{"key":"$key","name":"站点$key","type":3,"api":"http://api/$key","danmaku":1$hide}"""
        }
        val parses = parseNames.joinToString(",") { name ->
            """{"name":"$name","url":"http://parse/?jx="}"""
        }
        val extraBlock = if (extra.isEmpty()) "" else ",$extra"
        return """{"spider":"$spider","danmaku":"$danmaku","flags":["qq"],"hosts":["$hosts"],"sites":[$sites],"parses":[$parses]$extraBlock}"""
    }

    private fun m3u(channel: String, url: String): String {
        return "#EXTM3U x-tvg-url=\"http://epg.example/list.xml\"\n#EXTINF:-1 group-title=\"测试\",$channel\n$url\n"
    }

    @Test
    fun parseJson_publishesConsistentStateAcrossAllLegacyEntryPoints() {
        val url = "http://vod.example/a.json"
        val json = vodJson(
            keys = listOf("s1", "hid1", "s2"),
            extra = """"rules":[{"host":"example.com","rule":["\\.mp4$"]}]""",
        )
        loadVod(url, json)

        assertEquals("s1", api.homeSourceBean().key)
        assertEquals("s1", KV.get(KVKeys.HOME_API, ""))
        assertEquals(listOf("s1", "s2"), api.switchSourceBeanList().map { it.key })
        assertEquals(listOf("s1", "hid1", "s2"), api.getSourceBeanList().map { it.key })
        assertNotNull(api.getSource("hid1"))
        assertNull(api.getSource("missing"))
        assertNull(api.getSource(null))
        assertEquals(-1, api.getSource("push_agent")!!.type)

        assertEquals(3, api.parseBeanList.size)
        assertEquals("超级解析", api.defaultParseBean!!.name)
        assertTrue(api.defaultParseBean!!.isDefault)
        assertSame(api.defaultParseBean, ApiQueries.defaultParseBean())
        assertEquals(api.parseBeanList, ApiQueries.parseBeans())
        assertEquals(listOf("qq"), api.vipParseFlags)
        assertEquals(listOf("qq"), ApiQueries.vipParseFlags())
        assertEquals("http://danmu", api.getDanmaku())
        assertEquals("http://jar/main.jar", api.getSpider())
        assertEquals("1.2.3.4", api.myHost()["vod.example"])
        assertEquals("1.2.3.4", HttpClients.myHosts?.get("vod.example"))
        assertNotNull(VideoParseRuler.getHostRules("example.com"))
        assertFalse(VideoParseRuler.getHostRules("example.com")!!.isEmpty())

        assertThrows(UnsupportedOperationException::class.java) {
            api.parseBeanList.add(ParseBean())
        }
        assertThrows(UnsupportedOperationException::class.java) {
            (api.channelGroupList as MutableList<LiveChannelGroup>).add(LiveChannelGroup())
        }
        assertThrows(UnsupportedOperationException::class.java) {
            (api.liveSettingGroupList as MutableList<LiveSettingGroup>).clear()
        }
    }

    @Test
    fun failedOrStaleVodParse_keepsOldSnapshotAndRulesCompletelyUntouched() {
        val url = "http://vod.example/a.json"
        loadVod(url, vodJson(extra = """"rules":[{"host":"example.com","rule":["\\.m3u8$"]}]"""))
        val beforeSnapshot = api.currentSnapshot()
        val beforeHome = api.homeSourceBean()
        val beforeParses = api.parseBeanList

        val invalidInputs = listOf(
            "{broken",
            "not json",
            "[]",
            "{}",
            "{\"lives\":[]}",
            "{\"sites\":{}}",
            "{\"sites\":null}",
        )
        for (bad in invalidInputs) {
            assertThrows(Throwable::class.java) { api.parseJson(url, bad) }
            assertSame(beforeSnapshot, api.currentSnapshot())
            assertSame(beforeHome, api.homeSourceBean())
            assertSame(beforeParses, api.parseBeanList)
            assertTrue(!VideoParseRuler.getHostRules("example.com").isNullOrEmpty())
        }

        KV.put(KVKeys.API_URL, "http://vod.example/newer.json")
        api.parseJson(url, "{broken")
        assertSame(beforeSnapshot, api.currentSnapshot())
        assertTrue(!VideoParseRuler.getHostRules("example.com").isNullOrEmpty())
    }

    @Test
    fun applyRefreshedConfig_throwsOnInvalidBodyAndKeepsCurrentConfigForRollback() {
        val url = "http://vod.example/refresh.json"
        loadVod(url, vodJson(keys = listOf("oldKey")))
        val before = api.currentSnapshot()

        assertThrows(Throwable::class.java) {
            api.applyRefreshedConfig(url, "{\"lives\":[]}")
        }
        assertSame(before, api.currentSnapshot())
        assertEquals("oldKey", api.homeSourceBean().key)

        api.applyRefreshedConfig(url, vodJson(keys = listOf("newKey"), danmaku = "dm2"))
        assertEquals("newKey", api.homeSourceBean().key)
        assertEquals("dm2", api.getDanmaku())
        assertNull(api.getSource("oldKey"))
    }

    @Test
    fun vodSwitch_doesNotLeakPreviousHomeOrDefaultParse() {
        val urlA = "http://vod.example/A"
        loadVod(urlA, vodJson(keys = listOf("a1", "a2"), parseNames = listOf("PA")))
        api.setSourceBean(api.getSource("a2")!!)
        val paBean = api.parseBeanList.first { it.name == "PA" }
        api.setDefaultParse(paBean)
        val oldDefaultRef = api.defaultParseBean
        assertEquals("a2", api.homeSourceBean().key)
        assertEquals("PA", api.defaultParseBean!!.name)

        val urlB = "http://vod.example/B"
        loadVod(urlB, vodJson(keys = listOf("bhid", "b1"), parseNames = listOf("PB")))

        assertEquals("b1", api.homeSourceBean().key)
        assertEquals("b1", KV.get(KVKeys.HOME_API, ""))
        assertNotSame(oldDefaultRef, api.defaultParseBean)
        assertTrue(api.parseBeanList.any { it === api.defaultParseBean })
        assertTrue(api.defaultParseBean!!.isDefault)
        assertEquals(1, api.parseBeanList.count { it.isDefault })
        assertEquals(listOf("b1"), api.switchSourceBeanList().map { it.key })
        assertTrue(api.switchSourceBeanList().none { it.key == "bhid" })

        api.setSourceBean(api.getSource("bhid")!!)
        assertEquals(listOf("bhid", "b1"), api.switchSourceBeanList().map { it.key })

        loadVod(urlB, "{\"sites\":[],\"parses\":[]}")
        assertNull(api.defaultParseBean)
        assertTrue(api.parseBeanList.isEmpty())
        assertEquals("", api.homeSourceBean().key)
        assertTrue(api.getSourceBeanList().isEmpty())
    }

    @Test
    fun setters_areCopyOnWriteAndSkipRedundantKvWrites() {
        val url = "http://vod.example/setter"
        loadVod(url, vodJson(keys = listOf("s1", "s2"), parseNames = listOf("P1", "P2")))
        val oldList = api.parseBeanList
        val oldDefault = api.defaultParseBean
        val p2 = api.parseBeanList.first { it.name == "P2" }

        api.setDefaultParse(p2)
        assertNotSame(oldList, api.parseBeanList)
        assertTrue(oldDefault!!.isDefault)
        assertEquals("超级解析", oldDefault.name)
        assertEquals("P2", api.defaultParseBean!!.name)
        assertTrue(api.defaultParseBean!!.isDefault)
        assertEquals(1, api.parseBeanList.count { it.isDefault })
        assertEquals("P2", KV.get(KVKeys.DEFAULT_PARSE, ""))

        store.clearLog()
        api.setDefaultParse(api.defaultParseBean!!)
        assertFalse(store.writes.contains(KVKeys.DEFAULT_PARSE))
        assertFalse(store.removals.contains(KVKeys.DEFAULT_PARSE))

        val home = api.homeSourceBean()
        val beforeHomeSet = api.currentSnapshot()
        api.setSourceBean(home)
        assertSame(beforeHomeSet, api.currentSnapshot())
        assertFalse(store.writes.contains(KVKeys.HOME_API))

        val beanS2 = api.getSource("s2")!!
        api.setSourceBean(beanS2)
        assertEquals("s2", api.homeSourceBean().key)
        assertEquals("s2", KV.get(KVKeys.HOME_API, ""))
        assertSame(beanS2, api.currentSnapshot().homeSource)
    }

    @Test
    fun setDefaultParse_mapsEquivalentBeanToCurrentListAndIgnoresForeignBean() {
        val url = "http://vod.example/default"
        loadVod(url, vodJson(keys = listOf("s1"), parseNames = listOf("P1", "P2")))
        val currentList = api.parseBeanList
        val currentP2 = currentList.first { it.name == "P2" }

        api.setDefaultParse(ParseBean().apply { name = "P2"; this.url = currentP2.url })
        val selected = api.defaultParseBean!!
        assertTrue(currentP2 !== selected)
        assertTrue(api.parseBeanList.any { it === selected })
        assertTrue(selected.isDefault)
        assertEquals("P2", selected.name)
        assertEquals(1, api.parseBeanList.count { it.isDefault })
        assertEquals("P2", KV.get(KVKeys.DEFAULT_PARSE, ""))

        val before = api.currentSnapshot()
        store.clearLog()
        api.setDefaultParse(ParseBean().apply { this.name = "外部"; this.url = "http://external" })
        assertSame(before, api.currentSnapshot())
        assertFalse(store.writes.contains(KVKeys.DEFAULT_PARSE))
    }

    @Test
    fun independentLive_survivesVodRefreshWhileFollowLiveReplacesIt() {
        val vodUrl = "http://vod.example/vod"
        val liveUrl = "http://live.example/live.json"
        KV.put(KVKeys.API_URL, vodUrl)
        KV.put(KVKeys.LIVE_API_URL, liveUrl)
        assertFalse(ApiConfig.isLiveFollowVod())

        val liveJson = """
            {"hosts":["live.example=9.9.9.9"],"lives":[
              {"name":"线路一","type":0,"url":"http://127.0.0.1:9978/keep1.txt"},
              {"name":"线路二","type":0,"url":"http://127.0.0.1:9978/keep2.txt"}
            ]}
        """.trimIndent()
        api.parseLiveConfigContent(liveUrl, liveJson)
        assertTrue(api.hasLiveConfigResult())
        assertEquals(7, api.liveSettingGroupList.size)
        assertEquals(2, api.liveSettingGroupList[5].liveSettingItems!!.size)
        assertEquals(2, LiveSettingsStore.current.groupList.size())
        assertEquals("9.9.9.9", api.myHost()["live.example"])

        val savedGroups = api.channelGroupList
        val savedSettings = api.liveSettingGroupList
        val vodWithEmbeddedLives = vodJson(
            extra = """"lives":[{"name":"嵌入","type":0,"url":"http://127.0.0.1:9978/embedded.txt"}]""",
        )
        loadVod(vodUrl, vodWithEmbeddedLives)

        assertEquals(savedGroups, api.channelGroupList)
        assertSame(savedGroups.first(), api.channelGroupList.first())
        assertEquals(savedSettings, api.liveSettingGroupList)
        assertSame(savedSettings.first(), api.liveSettingGroupList.first())
        assertEquals(2, LiveSettingsStore.current.groupList.size())
        assertEquals("9.9.9.9", api.myHost()["live.example"])
        assertEquals("1.2.3.4", api.myHost()["vod.example"])

        api.invalidateVodConfig()
        assertEquals(savedGroups, api.channelGroupList)
        assertSame(savedGroups.first(), api.channelGroupList.first())
        assertEquals("9.9.9.9", api.myHost()["live.example"])
        assertNull(api.myHost()["vod.example"])
        assertTrue(api.getSourceBeanList().isEmpty())

        KV.put(KVKeys.LIVE_API_URL, "")
        assertTrue(ApiConfig.isLiveFollowVod())
        val remoteEmbeddedUrl = "http://remote-live.example/embedded.txt"
        val vodWithFollowEmbeddedLives = vodJson(
            extra = "\"lives\":[{\"name\":\"嵌入\",\"type\":0,\"url\":\"$remoteEmbeddedUrl\"}]",
        )
        loadVod(vodUrl, vodWithFollowEmbeddedLives)
        assertNotSame(savedGroups, api.channelGroupList)
        val expectedProxy = "http://127.0.0.1:9978/proxy?do=live&type=txt&ext=" +
            java.util.Base64.getUrlEncoder().encodeToString(remoteEmbeddedUrl.toByteArray(Charsets.UTF_8))
        assertEquals(expectedProxy, api.channelGroupList[0].groupName)
        assertEquals(1, api.liveSettingGroupList[5].liveSettingItems!!.size)
        assertEquals(1, LiveSettingsStore.current.groupList.size())

        loadVod(vodUrl, vodJson(extra = "\"lives\":[]"))
        assertTrue(api.channelGroupList.isEmpty())
        assertEquals(0, LiveSettingsStore.current.groupList.size())
        assertEquals(7, api.liveSettingGroupList.size)
    }

    @Test
    fun liveParseFailure_keepsOldSnapshotAndClearMethodsBehaveAtomically() {
        val liveUrl = "http://live.example/keep.json"
        KV.put(KVKeys.LIVE_API_URL, liveUrl)
        api.parseLiveConfigContent(liveUrl, m3u("CCTV1", "http://a/1"))
        assertTrue(api.hasLiveConfigResult())
        val before = api.currentSnapshot()
        val groupsRef = api.channelGroupList

        assertThrows(Throwable::class.java) {
            api.parseLiveConfigContent(liveUrl, "{broken")
        }
        assertSame(before, api.currentSnapshot())
        assertSame(groupsRef, api.channelGroupList)

        api.invalidateLiveConfig()
        assertFalse(api.hasLiveConfigResult())
        assertEquals("", api.loadedLiveConfigUrl)
        assertEquals(7, api.liveSettingGroupList.size)

        api.parseLiveConfigContent(liveUrl, m3u("CCTV2", "http://a/2"))
        assertTrue(api.hasLiveConfigResult())
        api.clearLiveChannelGroups()
        assertTrue(api.channelGroupList.isEmpty())
    }

    @Test
    fun loadLiveApi_andLoadLives_keepUiContractsAndAvoidRepeatedKvWrites() {
        api.loadLiveApi(JsonObject().apply {
            addProperty("type", 1)
            addProperty("url", "http://unsupported")
            addProperty("epg", "http://old-epg")
        })
        assertTrue(api.channelGroupList.isEmpty())
        assertEquals("", KV.get(KVKeys.EPG_URL, ""))
        assertFalse(KV.contains(KVKeys.LIVE_WEB_HEADER))

        val line = JsonObject().apply {
            addProperty("type", "0")
            addProperty("url", "http://live.example/sub.txt")
            addProperty("epg", "http://epg.example/a.xml")
            addProperty("timeout", 25)
            add("header", JsonParser.parseString("""{"User-Agent":"UA","Referer":"http://r/"}"""))
        }
        api.loadLiveApi(line)
        assertEquals(1, api.channelGroupList.size)
        assertEquals("http://epg.example/a.xml", KV.get(KVKeys.EPG_URL, ""))
        val storedHeader = KV.get<HashMap<String, String>>(KVKeys.LIVE_WEB_HEADER)
        assertEquals(mapOf("User-Agent" to "UA", "Referer" to "http://r/"), storedHeader)
        assertEquals(4, LiveSettingsStore.current.connectTimeoutIndex)
        assertEquals(25, api.liveConnectTimeoutSeconds)

        store.clearLog()
        val settingsRef = api.liveSettingGroupList
        api.loadLiveApi(line)
        assertFalse(store.writes.contains(KVKeys.EPG_URL))
        assertFalse(store.writes.contains(KVKeys.LIVE_WEB_HEADER))
        assertFalse(store.removals.contains(KVKeys.LIVE_WEB_HEADER))
        assertFalse(store.writes.contains(KVKeys.LIVE_CONNECT_TIMEOUT))
        assertEquals(settingsRef, api.liveSettingGroupList)
        assertSame(settingsRef.first(), api.liveSettingGroupList.first())

        val livesArray = JsonParser.parseString(
            """[{"group":"央视","channels":[{"name":"CCTV1","urls":["http://u/1","http://u/1b"]},{"name":"CCTV2","urls":["http://u/2"]}]}]""",
        ).asJsonArray
        api.loadLives(livesArray)
        assertEquals(1, api.channelGroupList.size)
        assertEquals("央视", api.channelGroupList[0].groupName)
        assertEquals(2, api.channelGroupList[0].liveChannels!!.size)
        assertEquals(2, api.channelGroupList[0].liveChannels!![0].channelUrls!!.size)
    }

    @Test
    fun concurrentReadersAndWriters_neverSeeTornSnapshotOrSharedMutation() {
        val url = "http://vod.example/concurrent"
        val jsonA = vodJson(
            keys = listOf("a1", "a2"),
            parseNames = listOf("PA"),
            danmaku = "A",
            spider = "spiderA",
            hosts = "pair=A",
            extra = "\"lives\":[{\"name\":\"LA\",\"type\":0,\"url\":\"http://127.0.0.1:9978/a\"}]",
        )
        val jsonB = vodJson(
            keys = listOf("b1", "b2"),
            parseNames = listOf("PB"),
            danmaku = "B",
            spider = "spiderB",
            hosts = "pair=B",
            extra = "\"lives\":[{\"name\":\"LB\",\"type\":0,\"url\":\"http://127.0.0.1:9978/b\"}]",
        )
        KV.put(KVKeys.LIVE_API_URL, "")
        loadVod(url, jsonA)

        val executor = Executors.newFixedThreadPool(8)
        val startGate = CountDownLatch(1)
        val writerDone = java.util.concurrent.atomic.AtomicBoolean(false)
        val failure = AtomicReference<Throwable?>(null)
        val futures = ArrayList<java.util.concurrent.Future<*>>(8)

        repeat(6) {
            futures.add(executor.submit(Runnable {
                try {
                    startGate.await(10, TimeUnit.SECONDS)
                    while (!writerDone.get()) {
                        val snap = api.currentSnapshot()
                        if (snap.danmaku == "A") {
                            check(snap.spider == "spiderA") { "A danmaku with B spider" }
                            check(snap.vodHosts["pair"] == "A") { "A danmaku with wrong hosts" }
                            check(snap.sources.containsKey("a1") && !snap.sources.containsKey("b1")) { "A danmaku with mixed sites" }
                        } else if (snap.danmaku == "B") {
                            check(snap.spider == "spiderB") { "B danmaku with A spider" }
                            check(snap.vodHosts["pair"] == "B") { "B danmaku with wrong hosts" }
                            check(snap.sources.containsKey("b1") && !snap.sources.containsKey("a1")) { "B danmaku with mixed sites" }
                        }
                        val defaultBean = snap.defaultParse
                        if (defaultBean != null) {
                            check(defaultBean.isDefault) { "default bean missing isDefault flag" }
                            check(snap.parseBeans.any { it === defaultBean }) { "default bean not from same snapshot list" }
                        }
                        check(snap.parseBeans.count { it.isDefault } <= 1) { "multiple default parses in one snapshot" }
                        if (snap.liveSettingGroups.isNotEmpty()) {
                            check(snap.liveSettingGroups.size == 7) { "partial live setting groups" }
                        }

                        for (s in api.getSourceBeanList()) check(s.key.orEmpty().isNotEmpty())
                        for (s in api.switchSourceBeanList()) check(s.key.orEmpty().isNotEmpty())
                        api.homeSourceBean().key
                        api.myHost()
                        for (g in api.channelGroupList) g.groupName
                        for (g in api.liveSettingGroupList) g.groupName
                        for (p in api.parseBeanList) p.url
                    }
                } catch (th: Throwable) {
                    failure.compareAndSet(null, th)
                    throw th
                }
            }))
        }
        futures.add(executor.submit(Runnable {
            try {
                startGate.await(10, TimeUnit.SECONDS)
                var i = 0
                while (!writerDone.get() && !Thread.currentThread().isInterrupted && i < 80) {
                    loadVod(url, if (i % 2 == 0) jsonB else jsonA)
                    if (i % 7 == 0) {
                        try {
                            assertThrows(Throwable::class.java) { api.parseJson(url, "{broken") }
                        } catch (th: AssertionError) {
                            failure.compareAndSet(null, th)
                        }
                    }
                    i++
                }
            } catch (th: Throwable) {
                failure.compareAndSet(null, th)
                throw th
            } finally {
                writerDone.set(true)
            }
        }))
        futures.add(executor.submit(Runnable {
            try {
                startGate.await(10, TimeUnit.SECONDS)
                while (!writerDone.get()) {
                    api.refreshLiveApiHistoryItems()
                    val pb = api.parseBeanList
                    if (pb.isNotEmpty()) api.setDefaultParse(pb[pb.size - 1])
                }
            } catch (th: Throwable) {
                failure.compareAndSet(null, th)
                throw th
            }
        }))

        try {
            startGate.countDown()
            for (f in futures) f.get(45, TimeUnit.SECONDS)
            failure.get()?.let { throw AssertionError("concurrency invariant violated", it) }
        } finally {
            writerDone.set(true)
            executor.shutdownNow()
            executor.awaitTermination(10, TimeUnit.SECONDS)
        }
    }

    private class LoopbackHttpServer(private val routes: Map<String, () -> String>) {
        private val serverSocket = ServerSocket()
        private val workers = Executors.newCachedThreadPool { r -> Thread(r).apply { isDaemon = true } }
        @Volatile
        private var running = true

        fun start() {
            serverSocket.bind(InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0))
            workers.execute {
                while (running) {
                    try {
                        val socket = serverSocket.accept()
                        workers.execute { serve(socket) }
                    } catch (th: Throwable) {
                        if (!running) break
                    }
                }
            }
        }

        val port: Int
            get() = serverSocket.localPort

        fun stop() {
            running = false
            try {
                serverSocket.close()
            } catch (ignored: Throwable) {
            }
            workers.shutdownNow()
        }

        private fun serve(socket: Socket) {
            try {
                socket.soTimeout = 15_000
                val input = socket.getInputStream()
                val buffer = ByteArrayOutputStream()
                while (buffer.size() < 8192) {
                    val b = input.read()
                    if (b < 0) return
                    buffer.write(b)
                    if (buffer.toString("ISO-8859-1").endsWith("\r\n\r\n")) break
                }
                val requestLine = buffer.toString("ISO-8859-1").lineSequence().firstOrNull().orEmpty()
                val path = requestLine.split(' ').getOrNull(1).orEmpty()
                val body = routes[path]?.invoke()
                val status = if (body != null) "200 OK" else "404 Not Found"
                val payload = (body ?: "").toByteArray(Charsets.UTF_8)
                val header = ("HTTP/1.1 $status\r\nContent-Type: text/plain; charset=utf-8\r\n" +
                    "Content-Length: ${payload.size}\r\nConnection: close\r\n\r\n").toByteArray(Charsets.US_ASCII)
                val output = socket.getOutputStream()
                output.write(header)
                output.write(payload)
                output.flush()
            } catch (ignored: Throwable) {
            } finally {
                try {
                    socket.close()
                } catch (ignored: Throwable) {
                }
            }
        }
    }

    @Test
    fun inFlightLiveFetchForOldUrl_isDroppedWithoutTouchingNewLoadState() {
        val oldStarted = CountDownLatch(1)
        val oldRelease = CountDownLatch(1)
        val newStarted = CountDownLatch(1)
        val newRelease = CountDownLatch(1)

        val server = LoopbackHttpServer(
            mapOf(
                "/old" to {
                    oldStarted.countDown()
                    oldRelease.await(10, TimeUnit.SECONDS)
                    m3u("OldChannel", "http://old.example/1")
                },
                "/new" to {
                    newStarted.countDown()
                    newRelease.await(10, TimeUnit.SECONDS)
                    m3u("NewChannel", "http://new.example/1")
                },
            ),
        )
        server.start()

        val port = server.port
        val oldUrl = "http://127.0.0.1:$port/old"
        val newUrl = "http://127.0.0.1:$port/new"
        KV.put(KVKeys.API_URL, "http://127.0.0.1:$port/vod")
        KV.put(KVKeys.LIVE_API_URL, oldUrl)
        KV.put(KVKeys.EPG_URL, "http://epg-before")

        val pool = Executors.newFixedThreadPool(3)
        try {
            val oldFuture = pool.submit(Callable { runBlocking { api.loadLiveConfig(false) } })
            assertTrue("old request did not start", oldStarted.await(10, TimeUnit.SECONDS))

            KV.put(KVKeys.LIVE_API_URL, newUrl)
            val newFuture = pool.submit(Callable { runBlocking { api.loadLiveConfig(false) } })
            oldRelease.countDown()

            assertTrue("new request did not start", newStarted.await(10, TimeUnit.SECONDS))
            assertEquals("stale", oldFuture.get(10, TimeUnit.SECONDS))
            assertFalse("dropped old fetch must not populate live channels", api.hasLiveConfigResult())
            assertEquals("", api.loadedLiveConfigUrl)
            assertEquals("http://epg-before", KV.get(KVKeys.EPG_URL, ""))

            newRelease.countDown()
            assertNull(newFuture.get(10, TimeUnit.SECONDS))
            assertEquals(newUrl, api.loadedLiveConfigUrl)
            val channelNames = api.channelGroupList.flatMap { it.liveChannels.orEmpty().map { c -> c.channelName } }
            assertEquals(listOf("NewChannel"), channelNames)
        } finally {
            oldRelease.countDown()
            newRelease.countDown()
            pool.shutdownNow()
            server.stop()
            api.cancelPendingLoads()
        }
    }
}
