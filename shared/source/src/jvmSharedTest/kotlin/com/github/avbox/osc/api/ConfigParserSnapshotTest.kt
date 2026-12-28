package com.github.avbox.osc.api

import com.github.avbox.osc.bean.LiveChannelGroup
import com.github.avbox.osc.bean.ParseBean
import com.github.avbox.osc.bean.SourceBean
import com.github.avbox.osc.util.HeaderGuard
import com.github.avbox.osc.util.LocalAddress
import com.google.gson.JsonNull
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Base64

class ConfigParserSnapshotTest {

    @Before
    fun setUp() {
        LocalAddress.provider = { "http://127.0.0.1:9978/" }
    }

    @After
    fun tearDown() {
        LocalAddress.provider = null
    }

    private fun urlBase64(text: String): String =
        Base64.getUrlEncoder().encodeToString(text.toByteArray(StandardCharsets.UTF_8))

    private fun expectedLocalTxtProxy(target: String): String {
        val encoded = if (target.startsWith("http")) urlBase64(target) else target
        return "http://127.0.0.1:9978/proxy?do=live&type=txt&ext=$encoded"
    }

    private fun hiddenBean(key: String) = SourceBean().apply {
        this.key = key
        hide = 1
    }

    @Test
    fun parseVodConfig_buildsConsistentCandidatesAndSuperParse() {
        val json = """
            {
              "spider": "http://jar/a.jar",
              "jarCache": "false",
              "danmaku": "http://danmu",
              "flags": ["qq", "youku"],
              "hosts": ["vod.example=1.2.3.4", "bad"],
              "proxy": [{"name":"p1","hosts":["*"],"urls":["http://127.0.0.1:8080"]}],
              "sites": [
                {"key":"hid","name":"隐藏","type":3,"api":"http://h","hide":1},
                {"key":"dup","name":"第一","type":1,"api":"http://one"},
                {"key":"v2","type":1,"api":"http://v2"},
                {"key":"dup","name":"覆盖","type":1,"api":"http://two"},
                "bad-entry",
                {"key":"incomplete","type":1}
              ],
              "parses": [
                {"name":"P1","url":"http://p1/?url="},
                {"name":"P2","url":"http://p2/?url=","type":1}
              ]
            }
        """.trimIndent()

        val result = ConfigParser.parseVodConfig(json, includeLive = true, liveGroupIndex = 0)

        assertEquals(listOf("hid", "dup", "v2"), result.sources.keys.toList())
        assertEquals("覆盖", result.sources["dup"]!!.name)
        assertEquals("http://two", result.sources["dup"]!!.api)
        assertEquals("http://jar/a.jar", result.spider)
        assertEquals("false", result.jarCache)
        assertEquals("http://danmu", result.danmaku)
        assertEquals(listOf("qq", "youku"), result.vipParseFlags)
        assertEquals(mapOf("vod.example" to "1.2.3.4"), result.vodHosts)
        val proxyRules = result.proxyRules!!
        assertEquals(1, proxyRules.size)
        assertEquals("p1", proxyRules[0].getName())

        assertEquals(3, result.parseBeans.size)
        assertEquals("超级解析", result.parseBeans[0].name)
        assertEquals(4, result.parseBeans[0].type)
        assertTrue(result.parseBeans.all { !it.isDefault })

        val preferred = ConfigParser.selectDefaultParse(result.parseBeans, "P2")
        assertEquals("P2", preferred.second!!.name)
        assertEquals(1, preferred.first.count { it.isDefault })
        assertSame(preferred.first[2], preferred.second)
        assertTrue(result.parseBeans.all { !it.isDefault })
    }

    @Test
    fun selectHomeSource_fallsBackToFirstVisibleAndKeepsMapIdentity() {
        val result = ConfigParser.parseVodConfig(
            """{"sites":[
                {"key":"hid","type":1,"api":"a","hide":1},
                {"key":"v1","type":1,"api":"b"},
                {"key":"v2","type":1,"api":"c"}
            ]}""",
            includeLive = false,
            liveGroupIndex = 0,
        )
        assertNull(result.embeddedLive)
        assertSame(result.sources["v2"], ConfigParser.selectHomeSource(result.sources, "v2"))
        assertSame(result.sources["v1"], ConfigParser.selectHomeSource(result.sources, "missing"))
        assertSame(result.sources["v1"], ConfigParser.selectHomeSource(result.sources, ""))
        assertNull(ConfigParser.selectHomeSource(emptyMap(), "v1"))

        val allHidden = linkedMapOf("h1" to hiddenBean("h1"), "h2" to hiddenBean("h2"))
        assertSame(allHidden["h1"], ConfigParser.selectHomeSource(allHidden, null))
    }

    @Test
    fun parseVodConfig_rejectsNonVodOrMalformedRoot() {
        val badInputs = listOf(
            "",
            "not json",
            "{broken",
            "[]",
            "null",
            "{}",
            "{\"sites\":{}}",
            "{\"sites\":null}",
            "{\"lives\":[]}",
            "{\"urls\":[\"http://a\"]}",
        )
        for (input in badInputs) {
            assertThrows(Throwable::class.java) {
                ConfigParser.parseVodConfig(input, includeLive = true, liveGroupIndex = 0)
            }
        }
    }

    @Test
    fun selectDefaultParse_handlesMissingPreferenceAndEmptyParses() {
        val parsed = ConfigParser.parseVodConfig(
            "{\"sites\":[],\"parses\":[{\"name\":\"Only\",\"url\":\"http://u\"}]}",
            includeLive = false,
            liveGroupIndex = 0,
        )
        val fallback = ConfigParser.selectDefaultParse(parsed.parseBeans, "不存在")
        assertEquals("超级解析", fallback.second!!.name)
        assertSame(fallback.first[0], fallback.second)
        assertEquals(1, fallback.first.count { it.isDefault })

        val empty = ConfigParser.selectDefaultParse(emptyList(), "Only")
        assertTrue(empty.first.isEmpty())
        assertNull(empty.second)
    }

    @Test
    fun markDefaultParse_isCopyOnWriteAndLeavesOldListUntouched() {
        val a = ParseBean().apply { name = "A"; url = "http://a"; isDefault = true }
        val b = ParseBean().apply { name = "B"; url = "http://b" }
        val c = ParseBean().apply { name = "C"; url = "http://c" }
        val original = listOf(a, b, c)

        val (next, selected) = ConfigParser.markDefaultParse(original, b)
        assertNotSame(original, next)
        assertEquals(listOf(false, true, false), next.map { it.isDefault })
        assertSame(next[1], selected)
        assertEquals(true, a.isDefault)
        assertEquals(false, b.isDefault)
        assertSame(next[2], c)

        val external = ParseBean().apply { name = "X"; url = "http://x" }
        val (externalList, externalSelected) = ConfigParser.markDefaultParse(next, external)
        assertSame(next, externalList)
        assertNull(externalSelected)

        val sameContent = ParseBean().apply { name = "B"; url = "http://b" }
        val (matchedList, matchedSelected) = ConfigParser.markDefaultParse(original, sameContent)
        assertEquals(listOf(false, true, false), matchedList.map { it.isDefault })
        assertSame(matchedList[1], matchedSelected)
        assertEquals("B", matchedSelected!!.name)
        assertTrue(original[0].isDefault)
        assertFalse(original[1].isDefault)
    }

    @Test
    fun parseVodConfig_embeddedLiveSelectionClampsIndexAndHandlesEmptyLives() {
        val json = """
            {
              "sites": [{"key":"a","type":1,"api":"http://a"}],
              "lives": [
                {"name":"一线","type":0,"url":"http://l1","epg":"http://epg1"},
                {"name":"二线","type":0,"url":"http://l2","epg":"http://epg2"}
              ]
            }
        """.trimIndent()
        val outOfRange = ConfigParser.parseVodConfig(json, includeLive = true, liveGroupIndex = 99).embeddedLive!!
        assertEquals("http://epg1", outOfRange.epgUrl)
        assertEquals(2, outOfRange.liveSettingItems5.size)
        assertEquals(1, outOfRange.liveGroups.size)
        assertEquals(expectedLocalTxtProxy("http://l1"), outOfRange.liveGroups[0].groupName)
        assertNull(outOfRange.liveSpider)
        assertEquals(2, outOfRange.livesGroupList!!.size())

        val negative = ConfigParser.parseVodConfig(json, includeLive = true, liveGroupIndex = -3).embeddedLive!!
        assertEquals("http://epg1", negative.epgUrl)

        val second = ConfigParser.parseVodConfig(json, includeLive = true, liveGroupIndex = 1).embeddedLive!!
        assertEquals("http://epg2", second.epgUrl)
        assertEquals(expectedLocalTxtProxy("http://l2"), second.liveGroups[0].groupName)

        val emptyLives = ConfigParser.parseVodConfig(
            "{\"sites\":[],\"lives\":[]}",
            includeLive = true,
            liveGroupIndex = 5,
        ).embeddedLive!!
        assertTrue(emptyLives.liveGroups.isEmpty())
        assertEquals(0, emptyLives.livesGroupList!!.size())
        assertFalse(emptyLives.updateLineKv)

        val nullLivesEntry = ConfigParser.parseVodConfig(
            "{\"sites\":[],\"lives\":[null,{\"name\":\"ok\",\"type\":0,\"url\":\"http://ok\"}]}",
            includeLive = true,
            liveGroupIndex = 0,
        ).embeddedLive!!
        assertTrue(nullLivesEntry.liveGroups.isEmpty())
    }

    @Test
    fun parseLiveLine_proxyUrlNotPollutedByLaterFieldsAndNormalizesExt() {
        val rawTarget = "http://sub.example/live.txt?a=1"
        val stdBase64 = Base64.getEncoder().encodeToString(rawTarget.toByteArray(StandardCharsets.UTF_8))
        val canonicalTargetExt = urlBase64(rawTarget)
        val jsonA = JsonObject()
        jsonA.addProperty("name", "A")
        jsonA.addProperty("url", "proxy://url=abc&ext=$stdBase64")
        jsonA.addProperty("epg", "http://epg.example/list.xml")
        jsonA.addProperty("timeout", 30)

        val resultA = ConfigParser.parseLiveLine(jsonA)
        assertEquals(1, resultA.groups.size)
        val expectedA = "http://127.0.0.1:9978/proxy?url=abc&ext=$canonicalTargetExt"
        assertEquals(expectedA, resultA.groups[0].groupName)
        assertFalse(resultA.groups[0].groupName!!.contains("epg"))
        assertEquals("http://epg.example/list.xml", resultA.epgUrl)
        assertEquals(5, resultA.connectTimeoutIndex)
        assertNull(resultA.spiderSpec)

        val encodedQueryExt = URLEncoder.encode(stdBase64, "UTF-8")
        val jsonB = JsonObject()
        jsonB.addProperty("epg", "http://epg2.example")
        jsonB.addProperty("api", "proxy://url=def&ext=$encodedQueryExt")
        jsonB.addProperty("ua", "CustomUA")
        val resultB = ConfigParser.parseLiveLine(jsonB)
        assertEquals("http://127.0.0.1:9978/proxy?url=def&ext=$canonicalTargetExt", resultB.groups[0].groupName)
        assertEquals("http://epg2.example", resultB.epgUrl)
        assertEquals(mapOf("User-Agent" to "CustomUA"), resultB.liveWebHeader)
        assertNull(resultB.connectTimeoutIndex)
    }

    @Test
    fun parseLiveLine_unsupportedAndNullFieldsAreHandledDeterministically() {
        val unsupported = ConfigParser.parseLiveLine(
            JsonObject().apply {
                addProperty("type", 1)
                addProperty("url", "http://a")
                addProperty("epg", "http://e")
            },
        )
        assertTrue(unsupported.groups.isEmpty())
        assertTrue(unsupported.updateLineKv)
        assertEquals("", unsupported.epgUrl)
        assertNull(unsupported.liveWebHeader)

        val nullEpg = ConfigParser.parseLiveLine(
            JsonObject().apply {
                addProperty("type", 0)
                addProperty("url", "http://a.tv/list")
                add("epg", JsonNull.INSTANCE)
                addProperty("timeout", 1)
            },
        )
        assertEquals(1, nullEpg.groups.size)
        assertEquals("", nullEpg.epgUrl)
        assertEquals(0, nullEpg.connectTimeoutIndex)
        assertEquals(expectedLocalTxtProxy("http://a.tv/list"), nullEpg.groups[0].groupName)

        val alreadyLocal = ConfigParser.parseLiveLine(
            JsonObject().apply {
                addProperty("url", "http://127.0.0.1:9978/custom?x=1")
            },
        )
        assertEquals("http://127.0.0.1:9978/custom?x=1", alreadyLocal.groups[0].groupName)
    }

    @Test
    fun parseLiveLine_headersAndUaPassHeaderGuard() {
        val json = JsonObject().apply {
            addProperty("type", "0")
            addProperty("url", "http://a.tv")
            addProperty("timeout", 100)
            add("header", JsonParser.parseString(
                """{"Referer":"http://ok","User-Agent":"ua","X-Cn":"中文值","中文名":"v","Bad\u0001Name":"v","Empty":"","Num":5}""",
            ))
        }
        val parsed = ConfigParser.parseLiveLine(json)
        val header = parsed.liveWebHeader!!
        assertEquals("http://ok", header["Referer"])
        assertEquals("ua", header["User-Agent"])
        assertEquals("", header["Empty"])
        assertEquals("5", header["Num"])
        assertEquals(4, header.size)
        assertTrue(header.all { HeaderGuard.isSendable(it.key, it.value) })
        assertEquals(5, parsed.connectTimeoutIndex)

        val onlyBadHeaders = ConfigParser.parseLiveLine(
            JsonObject().apply {
                addProperty("type", "0")
                addProperty("url", "http://a.tv")
                add("header", JsonParser.parseString("""{"中文名":"x"}"""))
            },
        )
        assertTrue(onlyBadHeaders.liveWebHeader!!.isEmpty())

        val badUa = ConfigParser.parseLiveLine(
            JsonObject().apply {
                addProperty("type", "0")
                addProperty("url", "http://a.tv")
                addProperty("ua", "中文UA\r\nInjected: 1")
            },
        )
        assertNull(badUa.liveWebHeader)
    }

    @Test
    fun parseLiveContent_dispatchesJsonTextAndMalformedInputs() {
        val wrappedJson = "// 注释\n" + """
            {"spider":"http://live.jar","hosts":["live.example=5.6.7.8"],"lives":[
              {"name":"L1","type":0,"url":"http://127.0.0.1:9978/direct.txt","timeout":10}
            ]}
        """.trimIndent() + "\n尾巴"
        val fromJson = ConfigParser.parseLiveContent(wrappedJson, 0) { "src$it" }
        assertFalse(fromJson.isText)
        assertEquals("http://live.jar", fromJson.liveSpider)
        assertEquals(mapOf("live.example" to "5.6.7.8"), fromJson.liveHosts)
        assertEquals(1, fromJson.liveGroups.size)
        assertEquals("http://127.0.0.1:9978/direct.txt", fromJson.liveGroups[0].groupName)
        assertEquals("L1", fromJson.liveSettingItems5[0].itemName)
        assertEquals(1, fromJson.connectTimeoutIndex)

        val m3u = "\uFEFF#EXTM3U x-tvg-url=\"http://epg.tv/guide.xml\"\n" +
            "#EXTINF:-1 group-title=\"央视\",CCTV1\nhttp://live.tv/1.m3u8\n" +
            "#EXTINF:-1 group-title=\"央视\",CCTV2\nhttp://live.tv/2.m3u8\n"
        val fromText = ConfigParser.parseLiveContent(m3u, 0) { "源$it" }
        assertTrue(fromText.isText)
        assertEquals("", fromText.liveSpider)
        assertEquals("http://epg.tv/guide.xml", fromText.epgUrl)
        assertNull(fromText.liveWebHeader)
        assertTrue(fromText.liveHosts.isEmpty())
        assertEquals(0, fromText.livesGroupList!!.size())
        assertTrue(fromText.liveSettingItems5.isEmpty())
        assertEquals(1, fromText.liveGroups.size)
        val group: LiveChannelGroup = fromText.liveGroups[0]
        assertEquals("央视", group.groupName)
        assertEquals(2, group.liveChannels!!.size)
        assertEquals("CCTV1", group.liveChannels!![0].channelName)
        assertEquals(listOf("http://live.tv/1.m3u8"), group.liveChannels!![0].channelUrls)

        assertThrows(Throwable::class.java) {
            ConfigParser.parseLiveContent("{ 这不是合法 JSON", 0) { "s$it" }
        }

        val emptyObject = ConfigParser.parseLiveContent("{}", 0) { "s$it" }
        assertTrue(emptyObject.liveGroups.isEmpty())
        assertFalse(emptyObject.updateLineKv)
        assertNull(emptyObject.livesGroupList)
    }

    @Test
    fun parseLiveLine_spiderApiBuildsSpecWithExt() {
        val json = JsonObject().apply {
            addProperty("api", "csp_Live.py")
            addProperty("type", "3")
            addProperty("jar", "http://jar/live.jar")
            add("ext", JsonParser.parseString("""{"k":"v"}"""))
        }
        val line = ConfigParser.parseLiveLine(json)
        assertEquals(1, line.groups.size)
        val spec = line.spiderSpec!!
        assertEquals("csp_Live.py", spec.api)
        assertEquals("http://jar/live.jar", spec.jarUrl)
        assertEquals("""{"k":"v"}""", spec.ext)

        val inferred = ConfigParser.parseLiveLine(JsonObject().apply {
            addProperty("api", "https://x/live.js")
        })
        assertEquals("https://x/live.js", inferred.spiderSpec!!.api)
        assertTrue(inferred.groups[0].groupName!!.startsWith("http://127.0.0.1:9978/proxy?do=live&type=txt&ext="))
    }

    @Test
    fun miscParsers_keepContractsAndDefaultAdHostsSafe() {
        assertEquals(listOf("a.com", "b.com"), ConfigParser.parseDefaultAdHosts("""{"ads":["a.com","b.com"]}"""))
        assertEquals(listOf("a.com", "b.com"), ConfigParser.parseDefaultAdHosts("""{"ads":["a.com","b.com",null]}"""))
        assertTrue(ConfigParser.parseDefaultAdHosts("bad").isEmpty())
        assertTrue(ConfigParser.parseDefaultAdHosts("{}").isEmpty())

        val items = ConfigParser.parseLiveSettingItems(JsonParser.parseString("""[1,null,{"name":{}}]""").asJsonArray)
        assertEquals(3, items.size)
        assertEquals("线路1", items[0].itemName)
        assertEquals("线路2", items[1].itemName)
        assertEquals("线路3", items[2].itemName)
        assertEquals(listOf(0, 1, 2), items.map { it.itemIndex })

        val hosts = ConfigParser.parseHosts(JsonParser.parseString("""["a=1",1,{},"b=2=3"]""").asJsonArray)
        assertEquals(2, hosts.size)
        assertEquals("1", hosts["a"])
        assertEquals("2=3", hosts["b"])

        val withProxy = ConfigParser.parseVodConfig(
            """{"sites":[],"proxy":[{"name":"p"}]}""",
            includeLive = false,
            liveGroupIndex = 0,
        )
        assertEquals(1, withProxy.proxyRules!!.size)
        assertNull(ConfigParser.parseVodConfig("""{"sites":[]}""", false, 0).proxyRules)
    }
}
