package com.github.avbox.desktop.node

import com.github.avbox.desktop.DesktopNodePlay
import com.sun.net.httpserver.HttpServer
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.URLDecoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

class DesktopNodeSpiderHostTest {

    private class Captured(
        val path: String,
        val method: String,
        val body: String,
        val query: String,
        val headers: Map<String, String>,
    )

    private class Stub(
        val code: Int,
        val body: String,
        val mime: String = "application/json",
        val headers: Map<String, String> = emptyMap(),
        val delayMs: Long = 0,
    )

    private lateinit var server: HttpServer

    private var port: Int = 0

    private val captured = CopyOnWriteArrayList<Captured>()

    private val stubs = ConcurrentHashMap<String, Stub>()

    @Before
    fun setUp() {
        val instance = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
        instance.createContext("/") { exchange ->
            val body = exchange.requestBody.readBytes().toString(Charsets.UTF_8)
            captured.add(
                Captured(
                    exchange.requestURI.path,
                    exchange.requestMethod,
                    body,
                    exchange.requestURI.rawQuery.orEmpty(),
                    exchange.requestHeaders.entries.associate { it.key.lowercase() to it.value.firstOrNull().orEmpty() },
                ),
            )
            val stub = stubs[exchange.requestURI.path] ?: Stub(404, """{"error":"missing"}""")
            if (stub.delayMs > 0) Thread.sleep(stub.delayMs)
            val bytes = stub.body.toByteArray(Charsets.UTF_8)
            exchange.responseHeaders.add("Content-Type", stub.mime)
            stub.headers.forEach { (name, value) -> exchange.responseHeaders.add(name, value) }
            exchange.sendResponseHeaders(stub.code, if (bytes.isEmpty()) -1 else bytes.size.toLong())
            if (bytes.isNotEmpty()) exchange.responseBody.use { it.write(bytes) }
            exchange.close()
        }
        instance.start()
        server = instance
        port = instance.address.port
    }

    @After
    fun tearDown() {
        server.stop(0)
    }

    private fun host(): DesktopNodeSpiderHost = DesktopNodeSpiderHost(DesktopNodeHttp(), { port }, "wogg")

    private fun stub(path: String, code: Int, body: String) {
        stubs[path] = Stub(code, body)
    }

    private fun last(): Captured = captured.last()

    private fun closedPort(): Int = java.net.ServerSocket(0).use { it.localPort }

    @Test
    fun homeSendsFilterFlag() {
        stub("/spider/wogg/home", 200, """{"class":[{"type_id":"1","type_name":"电影"}]}""")
        assertEquals("""{"class":[{"type_id":"1","type_name":"电影"}]}""", host().home(true))
        assertEquals("/spider/wogg/home", last().path)
        assertEquals("POST", last().method)
        assertEquals("""{"filter":true}""", last().body)
    }

    @Test
    fun categorySendsFiltersObject() {
        stub("/spider/wogg/category", 200, """{"page":3,"list":[]}""")
        val reply = host().category("2", "3", true, hashMapOf("area" to "美国"))
        assertEquals("""{"page":3,"list":[]}""", reply)
        val body = JSONObject(last().body)
        assertEquals("2", body.getString("id"))
        assertEquals(3, body.getInt("page"))
        assertTrue(body.getBoolean("filter"))
        assertEquals("美国", body.getJSONObject("filters").getString("area"))
        assertTrue("旧字段 extend 不得再下发", !body.has("extend"))
    }

    @Test
    fun categoryAlwaysSendsFiltersObject() {
        stub("/spider/wogg/category", 200, "{}")
        host().category("1", "1", true, null)
        val body = JSONObject(last().body)
        assertTrue("空筛选项也必须下发空对象，源侧会直接读 filters", body.has("filters"))
        assertEquals(0, body.getJSONObject("filters").length())
        assertTrue("旧字段 extend 不得再下发", !body.has("extend"))
    }

    @Test
    fun detailUsesFirstIdentifierOnly() {
        stub("/spider/wogg/detail", 200, """{"list":[{"vod_name":"尚公主"}]}""")
        assertEquals("""{"list":[{"vod_name":"尚公主"}]}""", host().detail(listOf("/voddetail/1.html", "/voddetail/2.html")))
        val body = JSONObject(last().body)
        assertEquals("/voddetail/1.html", body.getString("id"))
    }

    @Test
    fun searchSendsKeywordQuickAndFirstPage() {
        stub("/spider/wogg/search", 200, """{"list":[]}""")
        host().search("庆余年", true)
        val body = JSONObject(last().body)
        assertEquals("庆余年", body.getString("wd"))
        assertTrue(body.getBoolean("quick"))
        assertEquals(1, body.getInt("page"))
    }

    @Test
    fun initRunsOncePerPort() {
        stub("/spider/wogg/3/init", 200, "{}")
        stub("/spider/wogg/3/home", 200, """{"class":[]}""")
        val host = host()
        host.home(true)
        host.home(true)
        assertEquals(1, captured.count { it.path == "/spider/wogg/3/init" })
    }

    @Test
    fun initIsNotRepeatedUnderConcurrency() {
        stub("/spider/wogg/3/init", 200, "{}")
        stub("/spider/wogg/3/home", 200, """{"class":[]}""")
        val host = host()
        val threads = (1..8).map { Thread { host.home(true) } }
        threads.forEach { it.start() }
        threads.forEach { it.join() }
        assertEquals("并发首个请求不得重复初始化源", 1, captured.count { it.path == "/spider/wogg/3/init" })
    }

    @Test
    fun routeQueryMergesWithSuffixQuery() {
        stub("/spider/wogg/3/proxy/x", 200, "v")
        val host = DesktopNodeSpiderHost(
            DesktopNodeHttp(),
            { port },
            "wogg",
            routePrefix = "/spider/wogg/3",
            routeQuery = "?token=abc",
        )
        host.proxyLocal(mapOf("path" to "proxy/x?y=1"))
        assertEquals("/spider/wogg/3/proxy/x", last().path)
        assertEquals("y=1&token=abc", last().query)
    }

    @Test
    fun initCarriesExtToSource() {
        stub("/spider/wogg/3/init", 200, "{}")
        stub("/spider/wogg/3/home", 200, """{"class":[]}""")
        DesktopNodeSpiderHost(DesktopNodeHttp(), { port }, "wogg", ext = """{"a":1}""").home(true)
        val body = JSONObject(captured.first { it.path == "/spider/wogg/3/init" }.body)
        assertEquals("""{"a":1}""", body.getString("ext"))
        assertEquals("""{"a":1}""", body.getString("extend"))
    }

    @Test
    fun missingInitRouteDoesNotBlockRequests() {
        stub("/spider/wogg/3/home", 200, """{"class":[]}""")
        assertEquals("""{"class":[]}""", host().home(true))
    }

    @Test
    fun missingHomeVodReturnsNull() {
        stub("/spider/wogg/homeVod", 404, """{"error":"not found"}""")
        assertNull("没有 homeVod 路由时按空处理", host().homeVideo())
        assertEquals("两个别名都要试过", "/spider/wogg/homeVideo", last().path)
        assertEquals(6, captured.size)
    }

    @Test
    fun homeVodFallsBackToHomeVideoAlias() {
        stub("/spider/wogg/3/homeVideo", 200, """{"list":[]}""")
        assertEquals("""{"list":[]}""", host().homeVideo())
        assertEquals("/spider/wogg/3/homeVideo", last().path)
    }

    @Test
    fun actionForwardsPayload() {
        stub("/spider/wogg/3/action", 200, """{"web":{}}""")
        val host = host()
        assertEquals("""{"web":{}}""", host.action("favorite"))
        assertEquals("favorite", JSONObject(last().body).getString("action"))
    }

    @Test
    fun supportGatesVideoCheck() {
        stub("/spider/wogg/3/support", 200, "true")
        val host = host()
        assertTrue("support 有响应即视为可检测", host.manualVideoCheck())
        assertTrue("clip 输出 true 才算媒体", host.isVideoFormat("http://x/a.mp4"))
        assertEquals("/spider/wogg/3/support", last().path)
    }

    @Test
    fun legacyBasesetCategoryInjectsAction() {
        stub(
            "/spider/baseset/3/category",
            200,
            """{"page":1,"list":[{"vod_id":"0.29","vod_name":"扫码配置"},{"vod_id":"1.1","vod_name":"已有","action":"1.1"}]}""",
        )
        val host = DesktopNodeSpiderHost(DesktopNodeHttp(), { port }, "baseset", routePrefix = "/spider/baseset/3")
        val json = JSONObject(requireNotNull(host.category("setting", "1", false, null)))
        val list = json.getJSONArray("list")
        assertEquals("有 vod_id 无 action 时必须补 action", "0.29", list.getJSONObject(0).getString("action"))
        assertEquals("已有 action 不得覆盖", "1.1", list.getJSONObject(1).getString("action"))
    }

    @Test
    fun legacyBasesetHomeInjectsAction() {
        stub(
            "/spider/baseset/3/home",
            200,
            """{"class":[],"list":[{"vod_id":"0.29","vod_name":"扫码配置"}]}""",
        )
        val host = DesktopNodeSpiderHost(DesktopNodeHttp(), { port }, "baseset", routePrefix = "/spider/baseset/3")
        val json = JSONObject(requireNotNull(host.home(true)))
        assertEquals("0.29", json.getJSONArray("list").getJSONObject(0).getString("action"))
    }

    @Test
    fun webpageActionOpensDecodedUrl() {
        val host = DesktopNodeSpiderHost(DesktopNodeHttp(), { port }, "baseset", routePrefix = "/spider/baseset/3")
        val json = JSONObject(requireNotNull(host.action("webpage:aHR0cHM6Ly9hbS00dTIucGFnZXMuZGV2Lw")))
        assertEquals("https://am-4u2.pages.dev/", json.getJSONObject("web").getString("url"))
        assertTrue("webpage 前缀必须本地解析，不得回落到源", captured.isEmpty())
    }

    @Test
    fun legacyOpenWebsiteStillFallsBackToConfigSite() {
        stub("/spider/baseset/3/action", 404, """{"message":"not found"}""")
        stub("/spider/baseset/3/detail", 200, """{"list":[{"vod_id":"x","vod_name":"n"}]}""")
        val host = DesktopNodeSpiderHost(DesktopNodeHttp(), { port }, "baseset", routePrefix = "/spider/baseset/3")
        val json = JSONObject(requireNotNull(host.action("openInternalWebsite")))
        assertEquals("http://127.0.0.1:$port/website", json.getJSONObject("web").getString("url"))
    }

    @Test
    fun legacyBasesetActionFallsBackToDetailAndExtractsWeb() {
        stub("/spider/baseset/3/action", 404, """{"message":"Route POST:/action not found"}""")
        stub(
            "/spider/baseset/3/detail",
            200,
            """{"list":[{"vod_id":"0.29","vod_name":"扫码配置","vod_content":"手机扫码打开：http://192.168.1.9:6825/website"}]}""",
        )
        val host = DesktopNodeSpiderHost(DesktopNodeHttp(), { port }, "baseset", routePrefix = "/spider/baseset/3")
        val json = JSONObject(requireNotNull(host.action("0.29")))
        assertEquals(
            "内网地址只有回环可达，必须改写成 127.0.0.1 + 当前端口",
            "http://127.0.0.1:$port/website",
            json.getJSONObject("web").getString("url"),
        )
        assertEquals("/spider/baseset/3/detail", last().path)
    }

    @Test
    fun legacyBasesetActionFallsBackToQrUrl() {
        stub("/spider/baseset/3/action", 404, """{"message":"not found"}""")
        stub(
            "/spider/baseset/3/detail",
            200,
            """{"list":[{"vod_id":"0.29","vod_pic":"http://127.0.0.1:9/website/api/config/qr?url=http%3A%2F%2F192.168.1.9%3A6825%2Fwebsite"}]}""",
        )
        val host = DesktopNodeSpiderHost(DesktopNodeHttp(), { port }, "baseset", routePrefix = "/spider/baseset/3")
        val json = JSONObject(requireNotNull(host.action("0.29")))
        assertEquals("http://127.0.0.1:$port/website", json.getJSONObject("web").getString("url"))
    }

    @Test
    fun legacyBasesetActionWithoutUrlOpensConfigWebsite() {
        stub("/spider/baseset/3/action", 404, """{"message":"not found"}""")
        stub("/spider/baseset/3/detail", 200, """{"list":[{"vod_id":"0.29","vod_name":"扫码配置"}]}""")
        val host = DesktopNodeSpiderHost(DesktopNodeHttp(), { port }, "baseset", routePrefix = "/spider/baseset/3")
        val json = JSONObject(requireNotNull(host.action("0.29")))
        assertEquals(
            "取不到网址时必须退回配置中心网页",
            "http://127.0.0.1:$port/website",
            json.getJSONObject("web").getString("url"),
        )
    }

    @Test
    fun categoryLocalizesPrivatePosterHost() {
        stub(
            "/spider/baseset/3/category",
            200,
            """{"page":1,"list":[{"vod_id":"0.29","vod_pic":"http://192.168.100.6:$port/spider/baseset/3/proxy/abc"}]}""",
        )
        val host = DesktopNodeSpiderHost(DesktopNodeHttp(), { port }, "baseset", routePrefix = "/spider/baseset/3")
        val json = JSONObject(requireNotNull(host.category("setting", "1", false, null)))
        assertEquals(
            "局域网 IP 只有回环可达，海报地址必须本地化",
            "http://127.0.0.1:$port/spider/baseset/3/proxy/abc",
            json.getJSONArray("list").getJSONObject(0).getString("vod_pic"),
        )
    }

    @Test
    fun categoryKeepsEncodedProxyPathWhenLocalizing() {
        stub(
            "/spider/baseset/3/category",
            200,
            """{"page":1,"list":[{"vod_id":"1","vod_pic":"http://192.168.1.9:6825/spider/baseset/3/proxy/aHR0cHM6Ly9hbS00dTIucGFnZXMuZGV2Lw%3D%3D"}]}""",
        )
        val host = DesktopNodeSpiderHost(DesktopNodeHttp(), { port }, "baseset", routePrefix = "/spider/baseset/3")
        val json = JSONObject(requireNotNull(host.category("setting", "1", false, null)))
        assertEquals(
            "已编码的 base64 路径不得被二次编码",
            "http://127.0.0.1:$port/spider/baseset/3/proxy/aHR0cHM6Ly9hbS00dTIucGFnZXMuZGV2Lw%3D%3D",
            json.getJSONArray("list").getJSONObject(0).getString("vod_pic"),
        )
    }

    @Test
    fun actionReturnsWebPayload() {
        stub("/spider/baseset/3/action", 200, """{"web":{"url":"http://127.0.0.1:6825/website?x=1"}}""")
        val host = DesktopNodeSpiderHost(DesktopNodeHttp(), { port }, "baseset", routePrefix = "/spider/baseset/3")
        val json = JSONObject(requireNotNull(host.action("0.29")))
        assertEquals(
            "端口必须换成当前进程的，query 要保留",
            "http://127.0.0.1:$port/website?x=1",
            json.getJSONObject("web").getString("url"),
        )
    }

    @Test
    fun actionKeepsPublicWebUrl() {
        stub("/spider/baseset/3/action", 200, """{"web":{"url":"https://movie.douban.com/subject/1"}}""")
        val host = DesktopNodeSpiderHost(DesktopNodeHttp(), { port }, "baseset", routePrefix = "/spider/baseset/3")
        val json = JSONObject(requireNotNull(host.action("0.29")))
        assertEquals("公网地址不得改写", "https://movie.douban.com/subject/1", json.getJSONObject("web").getString("url"))
    }

    @Test
    fun legacyLoopbackPortIsRewrittenToRuntimePort() {
        stub("/spider/wogg/3/home", 200, """{"class":[],"proxy":"http://127.0.0.1:9978/spider/x"}""")
        val host = DesktopNodeSpiderHost(DesktopNodeHttp(), { port }, "wogg", routePrefix = "/spider/wogg/3")
        val json = requireNotNull(host.home(true))
        assertTrue("源里写死的 9978 必须改到当前端口", json.contains("http://127.0.0.1:$port/spider/x"))
    }

    @Test
    fun routeShapeIsSharedAcrossSitesOfOneSource() {
        val shape = DesktopNodeRouteShape()
        stub("/spider/a/3/home", 200, "{}")
        stub("/spider/b/3/search", 200, """{"list":[]}""")
        DesktopNodeSpiderHost(DesktopNodeHttp(), { port }, "a", shape = shape).home(true)
        DesktopNodeSpiderHost(DesktopNodeHttp(), { port }, "b", shape = shape).search("x", false)
        assertEquals("同源其他站点必须直接复用形态", "/spider/b/3/search", last().path)
        assertEquals("不得再探旧形态", 6, captured.size)
    }

    @Test
    fun playBusinessErrorReturnsNull() {
        stub("/spider/wogg/play", 500, """{"statusCode":500,"message":"还没有配置夸克 Cookie"}""")
        assertNull(host().play("夸克原画", "abc", null))
    }

    @Test
    fun playPassesThroughPayload() {
        stub("/spider/wogg/play", 200, """{"parse":0,"url":"http://127.0.0.1:9988/spider/wogg/proxy/quark/x"}""")
        assertEquals(
            """{"parse":0,"url":"http://127.0.0.1:9988/spider/wogg/proxy/quark/x"}""",
            host().play("夸克原画", "abc", null),
        )
        val body = JSONObject(last().body)
        assertEquals("夸克原画", body.getString("flag"))
        assertEquals("abc", body.getString("id"))
        assertEquals(0, body.getJSONArray("flags").length())
    }

    @Test
    fun playRecordsPlayInfoForBridge() {
        stub("/spider/wogg/play", 200, """{"url":"x"}""")
        DesktopNodePlay.clear()
        try {
            host().play("夸克原画", "abc", null)
            assertEquals(
                "播放前必须记下 flag/id 供 getPlayInfo 反查",
                "夸克原画" to "abc",
                DesktopNodePlay.current(),
            )
        } finally {
            DesktopNodePlay.clear()
        }
    }

    @Test
    fun playSendsVipFlags() {
        stub("/spider/wogg/play", 200, """{"url":"x"}""")
        host().play("夸克", "abc", listOf("qq", "youku"))
        assertEquals("youku", JSONObject(last().body).getJSONArray("flags").getString(1))
    }

    @Test
    fun transportFailureRestartsAndRetries() {
        stub("/spider/wogg/3/home", 200, """{"class":[]}""")
        var current = closedPort()
        var recoveries = 0
        val host = DesktopNodeSpiderHost(
            DesktopNodeHttp(),
            { current },
            "wogg",
            routePrefix = "/spider/wogg/3",
            hooks = DesktopNodeHostHooks(
                recover = {
                    recoveries++
                    current = port
                    port
                },
            ),
        )
        assertEquals("""{"class":[]}""", host.home(true))
        assertEquals("传输失败必须重启并重试", 1, recoveries)
    }

    @Test
    fun recoveredRetryKeepsProbingRouteShape() {
        stub("/spider/wogg/home", 200, """{"class":[]}""")
        var current = closedPort()
        var recoveries = 0
        val shape = DesktopNodeRouteShape()
        val host = DesktopNodeSpiderHost(
            DesktopNodeHttp(),
            { current },
            "wogg",
            shape = shape,
            hooks = DesktopNodeHostHooks(
                recover = {
                    recoveries++
                    current = port
                    port
                },
            ),
        )
        assertEquals("""{"class":[]}""", host.home(true))
        assertEquals("重试拿到 404 时不得把形态钉成错误版本", false, shape.versioned)
        assertEquals("换形态时必须复用恢复后的端口，不能二次重启", 1, recoveries)
    }

    @Test
    fun timeoutDoesNotRestartRuntime() {
        stubs["/spider/wogg/3/category"] = Stub(200, "{}", delayMs = 400)
        var recoveries = 0
        val host = DesktopNodeSpiderHost(
            DesktopNodeHttp(),
            { port },
            "wogg",
            requestTimeoutMs = 120,
            hooks = DesktopNodeHostHooks(
                recover = {
                    recoveries++
                    port
                },
            ),
        )
        assertNull("超时必须直接失败", host.category("1", "1", false, null))
        assertEquals("超时不得触发重启", 0, recoveries)
    }

    @Test
    fun healthProbeDistinguishesStates() {
        val http = DesktopNodeHttp()
        assertEquals(
            "连不上必须判死",
            DesktopNodeHealth.Unhealthy,
            http.health(closedPort(), "", 500),
        )
        assertEquals(
            "端点不存在（plain 源）按存活处理",
            DesktopNodeHealth.Unknown,
            http.health(port, "", 500),
        )
        stubs["/__catvod_health"] = Stub(200, """{"value":42,"pid":1}""")
        assertEquals(DesktopNodeHealth.Healthy, http.health(port, "t", 500))
        stubs["/__catvod_health"] = Stub(200, """{"value":1}""")
        assertEquals("值不符不得判活", DesktopNodeHealth.Unknown, http.health(port, "t", 500))
    }

    @Test
    fun openCircuitSkipsRequests() {
        val host = DesktopNodeSpiderHost(
            DesktopNodeHttp(),
            { port },
            "wogg",
            hooks = DesktopNodeHostHooks(circuitRemainingMs = { 5_000L }),
        )
        assertNull(host.home(true))
        assertTrue("熔断期不得发任何请求", captured.isEmpty())
    }

    @Test
    fun initReplaysWhenRuntimeGenerationChanges() {
        stub("/spider/wogg/3/init", 200, "{}")
        stub("/spider/wogg/3/home", 200, """{"class":[]}""")
        var generation = 0
        val host = DesktopNodeSpiderHost(
            DesktopNodeHttp(),
            { port },
            "wogg",
            routePrefix = "/spider/wogg/3",
            hooks = DesktopNodeHostHooks(generation = { generation }),
        )
        host.home(true)
        assertEquals(1, captured.count { it.path.endsWith("/init") })
        host.home(true)
        assertEquals("同一代次不得重复 init", 1, captured.count { it.path.endsWith("/init") })
        generation = 1
        host.home(true)
        assertEquals("进程重启后必须重放 init", 2, captured.count { it.path.endsWith("/init") })
    }

    @Test
    fun failedResponseReturnsNull() {
        stub("/spider/wogg/home", 500, """{"message":"boom"}""")
        assertNull(host().home(true))
    }

    @Test
    fun proxyWithoutPathFallsBackToRouteProxy() {
        stub("/spider/wogg/3/proxy", 200, "v")
        val payload = host().proxyLocal(mapOf("siteKey" to "wogg", "url" to "abc"))
        assertEquals("没有 path 时必须回落到 <route>/proxy", 200, payload?.status)
        assertEquals("/spider/wogg/3/proxy", last().path)
    }

    @Test
    fun proxyForwardsNonControlParams() {
        stub("/spider/wogg/3/proxy", 200, "v")
        host().proxyLocal(
            mapOf(
                "path" to "proxy",
                "do" to "danmu",
                "type" to "m3u8",
                "from" to "catvod",
                "url" to "abc",
            ),
        )
        val query = last().query
        assertTrue("do 不是控制键，必须透传", query.contains("do=danmu"))
        assertTrue("type 不是控制键，必须透传", query.contains("type=m3u8"))
        assertTrue("from 不是控制键，必须透传", query.contains("from=catvod"))
    }

    @Test
    fun proxyForwardsBinaryPayload() {
        stub("/spider/wogg/proxy/quark/session-1", 200, "video-bytes")
        val payload = host().proxyLocal(mapOf("provider" to "quark", "sessionId" to "session-1"))
        assertEquals(200, payload?.status)
        assertEquals("video-bytes", payload?.body?.toString(Charsets.UTF_8))
        assertEquals("/spider/wogg/proxy/quark/session-1", last().path)
        assertEquals("GET", last().method)
    }

    @Test
    fun proxyForwardsPlaybackQueryAndHeaders() {
        stub("/spider/wogg/proxy/quark/s1", 200, "v")
        host().proxyLocal(
            mapOf(
                "provider" to "quark",
                "sessionId" to "s1",
                "url" to "aHR0cA==",
                "siteKey" to "wogg",
                "Range" to "bytes=0-1023",
                "Referer" to "http://x/",
            ),
        )
        val call = last()
        val query = URLDecoder.decode(call.query, "UTF-8")
        assertTrue("播放参数必须透传成 query", query.contains("url=aHR0cA=="))
        assertTrue("控制参数不得透传", !query.contains("siteKey"))
        assertTrue("provider 已在路径里，不得重复", !query.contains("provider="))
        assertEquals("范围请求必须透传", "bytes=0-1023", call.headers["range"])
        assertEquals("防盗链头必须透传", "http://x/", call.headers["referer"])
    }

    @Test
    fun proxyPassesThroughRangeHeadersFromSource() {
        stubs["/spider/wogg/proxy/quark/s3"] = Stub(
            code = 206,
            body = "part",
            mime = "video/mp4",
            headers = mapOf("Content-Range" to "bytes 0-3/100", "Accept-Ranges" to "bytes"),
        )
        val payload = host().proxyLocal(mapOf("provider" to "quark", "sessionId" to "s3"))
        assertEquals(206, payload?.status)
        assertEquals("bytes 0-3/100", payload?.headers?.get("Content-Range"))
        assertEquals("bytes", payload?.headers?.get("Accept-Ranges"))
    }

    @Test
    fun proxyDoesNotDuplicateQueryAlreadyInPath() {
        stub("/spider/wogg/proxy/x", 200, "v")
        val host = DesktopNodeSpiderHost(DesktopNodeHttp(), { port }, "wogg", routePrefix = "/spider/wogg/3")
        host.proxyLocal(mapOf("path" to "proxy/x?url=fromPath", "url" to "fromParams"))
        assertEquals("path 里已有的参数不得被 params 覆盖成两份", "url=fromPath", last().query)
    }

    @Test
    fun proxyUsesExplicitPathWhenSourceProvidesOne() {
        stub("/spider/wogg/proxy/quark/s2", 200, "v")
        val payload = host().proxyLocal(mapOf("path" to "/spider/wogg/proxy/quark/s2", "url" to "abc"))
        assertEquals(200, payload?.status)
        assertEquals("/spider/wogg/proxy/quark/s2", last().path)
        assertTrue("path 属控制参数，不得再作为 query 下发", !last().query.contains("path="))
    }

    @Test
    fun liveRouteIsForwarded() {
        stub("/spider/wogg/live", 200, """{"channels":[]}""")
        assertEquals("""{"channels":[]}""", host().live("http://x/live.txt"))
        assertEquals("http://x/live.txt", JSONObject(last().body).getString("url"))
    }

    @Test
    fun missingLiveRouteReturnsNull() {
        assertNull("没有 live 路由时按空处理", host().live("http://x/live.txt"))
        assertEquals("只允许探测一次形态", 4, captured.size)
    }

    @Test
    fun oversizedProxyPayloadIsRejected() {
        stubs["/spider/wogg/proxy/quark/s1"] = Stub(200, "x".repeat(64))
        val host = DesktopNodeSpiderHost(DesktopNodeHttp(maxPayloadBytes = 16), { port }, "wogg")
        assertNull("超过上限的代理响应必须放弃而不是读进内存", host.proxyLocal(mapOf("provider" to "quark", "sessionId" to "s1")))
    }

    @Test
    fun oversizedJsonResponseIsRejected() {
        stub("/spider/wogg/home", 200, "x".repeat(64))
        val host = DesktopNodeSpiderHost(DesktopNodeHttp(maxJsonBytes = 16), { port }, "wogg")
        assertNull("超过上限的 JSON 响应必须放弃而不是读进内存", host.home(true))
    }

    @Test
    fun homePrefersVersionedRouteAndLocksIt() {
        stub("/spider/wogg/3/home", 200, """{"class":[]}""")
        stub("/spider/wogg/3/category", 200, """{"page":1,"list":[]}""")
        val host = host()
        assertEquals("""{"class":[]}""", host.home(true))
        assertEquals("/spider/wogg/3/home", last().path)
        host.category("1", "1", true, null)
        assertEquals("确定的形态不得每次重探", "/spider/wogg/3/category", last().path)
    }

    @Test
    fun explicitRouteSkipsShapeProbe() {
        stub("/spider/wogg/3/home", 200, """{"class":[]}""")
        val host = DesktopNodeSpiderHost(DesktopNodeHttp(), { port }, "wogg", routePrefix = "/spider/wogg/3")
        assertEquals("""{"class":[]}""", host.home(true))
        assertEquals("声明式路由不得再探测形态", 2, captured.size)
        assertEquals("/spider/wogg/3/home", last().path)
    }

    @Test
    fun explicitRouteKeepsSourceQuery() {
        stub("/spider/wogg/3/home", 200, """{"class":[]}""")
        val host = DesktopNodeSpiderHost(
            DesktopNodeHttp(),
            { port },
            "wogg",
            routePrefix = "/spider/wogg/3",
            routeQuery = "?token=abc",
        )
        host.home(true)
        assertEquals("/spider/wogg/3/home", last().path)
        assertEquals("token=abc", last().query)
    }

    @Test
    fun homeFallsBackToLegacyRoute() {
        stub("/spider/wogg/home", 200, """{"class":[]}""")
        assertEquals("""{"class":[]}""", host().home(true))
        assertEquals("先探新版形态", "/spider/wogg/3/home", captured.first { it.path.endsWith("/home") }.path)
        assertEquals("/spider/wogg/home", last().path)
    }

    @Test
    fun unreachablePortReturnsNull() {
        val host = DesktopNodeSpiderHost(DesktopNodeHttp(), { 1 }, "wogg")
        assertNull(host.home(true))
    }
}
