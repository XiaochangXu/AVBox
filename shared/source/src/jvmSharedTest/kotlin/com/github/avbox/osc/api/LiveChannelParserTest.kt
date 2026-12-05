package com.github.avbox.osc.api

import com.google.gson.Gson
import com.google.gson.JsonArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveChannelParserTest {

    private fun parse(text: String, sourceName: (Int) -> String = { "源$it" }) =
        LiveChannelParser.parse(GSON.fromJson(text, JsonArray::class.java), sourceName)

    @Test
    fun splitsGroupPasswordAndKeepsIndices() {
        val groups = parse(
            """
            [
              {"group":"央视_CCTV","channels":[{"name":"CCTV1","urls":["http://a/1.m3u8"]}]},
              {"group":"卫视","channels":[{"name":"湖南卫视","urls":["http://b/1.m3u8"]}]}
            ]
            """.trimIndent(),
        )
        assertEquals(2, groups.size)
        assertEquals("央视", groups[0].groupName)
        assertEquals("CCTV", groups[0].groupPassword)
        assertEquals("卫视", groups[1].groupName)
        assertEquals("", groups[1].groupPassword)
        assertEquals(0, groups[0].groupIndex)
        assertEquals(1, groups[1].groupIndex)
    }

    @Test
    fun numbersChannelsAcrossGroups() {
        val groups = parse(
            """
            [
              {"group":"A","channels":[{"name":"c1","urls":["http://a/1"]},{"name":"c2","urls":["http://a/2"]}]},
              {"group":"B","channels":[{"name":"c3","urls":["http://b/1"]}]}
            ]
            """.trimIndent(),
        )
        assertEquals(1, groups[0].liveChannels?.get(0)?.channelNum)
        assertEquals(2, groups[0].liveChannels?.get(1)?.channelNum)
        assertEquals(3, groups[1].liveChannels?.get(0)?.channelNum)
        assertEquals(0, groups[1].liveChannels?.get(0)?.channelIndex)
    }

    @Test
    fun keepsInlineSourceNamesAndFallsBackToFormatter() {
        val groups = parse(
            """
            [{"group":"A","channels":[{"name":"c1","urls":["http://a/1${'$'}高清","http://a/2"]}]}]
            """.trimIndent(),
        ) { "源$it" }
        val channel = groups[0].liveChannels?.get(0)
        assertEquals(listOf("高清", "源2"), channel?.channelSourceNames)
        assertEquals(listOf("http://a/1", "http://a/2"), channel?.channelUrls)
        assertEquals(2, channel?.sourceNum)
    }

    @Test
    fun mergesDuplicateChannelNamesAndAppendsUrls() {
        val groups = parse(
            """
            [{"group":"A","channels":[
              {"name":"c1","urls":["http://a/1"]},
              {"name":"c1","urls":["http://a/1","http://a/2"]}
            ]}]
            """.trimIndent(),
        )
        val channels = groups[0].liveChannels.orEmpty()
        assertEquals(1, channels.size)
        assertEquals(listOf("http://a/1", "http://a/2"), channels[0].channelUrls)
        assertEquals(0, channels[0].channelIndex)
    }

    @Test
    fun skipsChannelsWithoutUrls() {
        val groups = parse(
            """
            [{"group":"A","channels":[{"name":"empty","urls":[]},{"name":"ok","urls":["http://a/1"]}]}]
            """.trimIndent(),
        )
        val channels = groups[0].liveChannels.orEmpty()
        assertEquals(1, channels.size)
        assertEquals("ok", channels[0].channelName)
    }

    @Test
    fun dropsUnsendableHeaders() {
        val groups = parse(
            """
            [{"group":"A","channels":[{"name":"c1","urls":["http://a/1"],"header":{"User-Agent":"ok","X-Foo":"中文"}}]}]
            """.trimIndent(),
        )
        val headers = groups[0].liveChannels?.get(0)?.channelHeader.orEmpty()
        assertTrue(headers.containsKey("User-Agent"))
        assertEquals(1, headers.size)
    }

    @Test
    fun mergesHeaderAndRefererIntoChannelHeaders() {
        val groups = parse(
            """
            [{"group":"A","channels":[{"name":"c1","urls":["http://a/1"],"ua":"UA/1","referer":"http://ref"}]}]
            """.trimIndent(),
        )
        val headers = groups[0].liveChannels?.get(0)?.headers.orEmpty()
        assertEquals("UA/1", headers["User-Agent"])
        assertEquals("http://ref", headers["Referer"])
    }

    @Test
    fun keepsEmptyGroupWhenAllChannelsSkipped() {
        val groups = parse("""[{"group":"A","channels":[{"name":"x","urls":[]}]}]""")
        assertEquals(1, groups.size)
        assertEquals(0, groups[0].liveChannels?.size)
    }

    private companion object {
        private val GSON = Gson()
    }
}
