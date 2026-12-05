package com.github.avbox.desktop.node

import com.github.avbox.desktop.DesktopPlatformEnv
import com.github.avbox.desktop.DesktopWebRequest
import com.github.avbox.osc.ui.platform.PlatformToast
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class DesktopNodeBridgeTest {

    private val client = OkHttpClient.Builder().callTimeout(5, TimeUnit.SECONDS).build()

    @Test
    fun acceptsOpenWebWithToken() {
        val bridge = DesktopNodeBridge()
        assertTrue("bridge 必须能监听", bridge.startBridge() > 0)
        val requests = CopyOnWriteArrayList<DesktopWebRequest>()
        bridge.webSink = { requests.add(it) }
        bridge.normalize = { url -> url.replace("192.168.1.9", "127.0.0.1") }
        try {
            val reply = post(
                bridge.port,
                bridge.bridgeToken,
                """{"action":"openInternalWebview","opt":{"url":"http://192.168.1.9:14708/website",""" +
                    """"cookie":[{"url":"http://127.0.0.1:14708/","keys":["sid","token"]}]}}""",
            )
            assertEquals("带 token 的消息必须成功", 200, reply.first)
            assertTrue("成功响应必须带 success", reply.second.contains("\"success\":true"))
            val request = requests.single()
            assertEquals("地址必须交给宿主归一化", "http://127.0.0.1:14708/website", request.url)
            assertEquals(listOf("sid", "token"), request.cookies.single().keys)
        } finally {
            bridge.stop()
        }
    }

    @Test
    fun rejectsMessageWithoutToken() {
        val bridge = DesktopNodeBridge()
        assertTrue("bridge 必须能监听", bridge.startBridge() > 0)
        val requests = CopyOnWriteArrayList<DesktopWebRequest>()
        bridge.webSink = { requests.add(it) }
        try {
            val reply = post(bridge.port, null, """{"action":"openWeb","opt":{"url":"http://127.0.0.1:1/x"}}""")
            assertEquals("缺 token 必须拒绝", 403, reply.first)
            assertTrue("拒绝时不得投递网页请求", requests.isEmpty())
        } finally {
            bridge.stop()
        }
    }

    @Test
    fun ignoresUnknownAction() {
        val bridge = DesktopNodeBridge()
        assertTrue("bridge 必须能监听", bridge.startBridge() > 0)
        try {
            val reply = post(bridge.port, bridge.bridgeToken, """{"action":"somethingElse","opt":{}}""")
            assertEquals(200, reply.first)
            assertTrue("未知 action 返回失败体", reply.second.contains("\"success\":false"))
        } finally {
            bridge.stop()
        }
    }

    @Test
    fun keepsProfileAcrossQuery() {
        withBridge { bridge, root ->
            val saved = post(
                bridge.port,
                bridge.bridgeToken,
                """{"action":"saveProfile","opt":{"success":true,"code":0,"quark":{"cookie":"a=1"}}}""",
                "bundle-a",
            )
            assertEquals(200, saved.first)
            assertTrue("保存必须成功", saved.second.contains("\"success\":true"))

            val query = post(bridge.port, bridge.bridgeToken, """{"action":"queryProfile","opt":{}}""", "bundle-a")
            assertEquals(200, query.first)
            val profile = JSONObject(query.second)
            assertEquals("a=1", profile.getJSONObject("quark").getString("cookie"))
            assertTrue("落盘文件必须存在", File(root, "files/node-profile/bundle-a.json").isFile)
        }
    }

    @Test
    fun emptyProfileWhenNothingSaved() {
        withBridge { bridge, _ ->
            val query = post(bridge.port, bridge.bridgeToken, """{"action":"queryProfile","opt":{}}""", "bundle-b")
            assertEquals(200, query.first)
            assertEquals("没存过必须回空对象而不是失败体", 0, JSONObject(query.second).length())
        }
    }

    @Test
    fun keepsProfilesApartByNodeKey() {
        withBridge { bridge, _ ->
            post(bridge.port, bridge.bridgeToken, """{"action":"saveProfile","opt":{"tag":"a"}}""", "bundle-a")
            post(bridge.port, bridge.bridgeToken, """{"action":"saveProfile","opt":{"tag":"b"}}""", "bundle-b")
            val a = post(bridge.port, bridge.bridgeToken, """{"action":"queryProfile","opt":{}}""", "bundle-a")
            val b = post(bridge.port, bridge.bridgeToken, """{"action":"queryProfile","opt":{}}""", "bundle-b")
            assertEquals("a", JSONObject(a.second).getString("tag"))
            assertEquals("b", JSONObject(b.second).getString("tag"))
        }
    }

    @Test
    fun pushesDanmakuToSink() {
        withBridge { bridge, _ ->
            val urls = CopyOnWriteArrayList<String>()
            bridge.danmuSink = { url -> urls.add(url); true }
            val reply = post(
                bridge.port,
                bridge.bridgeToken,
                """{"action":"danmuPush","opt":{"url":"http://127.0.0.1:1/danmu.xml"}}""",
            )
            assertEquals(200, reply.first)
            assertTrue("推送成功必须回 success", reply.second.contains("\"success\":true"))
            assertEquals("http://127.0.0.1:1/danmu.xml", urls.single())
        }
    }

    @Test
    fun rejectsDanmuPushWithoutPlayer() {
        withBridge { bridge, _ ->
            val reply = post(
                bridge.port,
                bridge.bridgeToken,
                """{"action":"danmuPush","opt":{"url":"http://127.0.0.1:1/danmu.xml"}}""",
            )
            assertEquals(200, reply.first)
            assertTrue("没有播放会话必须回失败体", reply.second.contains("\"success\":false"))
        }
    }

    @Test
    fun returnsPlayInfoFromSink() {
        withBridge { bridge, _ ->
            bridge.playInfoSink = {
                """{"title":"剧名","episodeName":"第1集","fileName":"1.mp4","flag":"线路A","id":"ep-1"}"""
            }
            val reply = post(bridge.port, bridge.bridgeToken, """{"action":"getPlayInfo","opt":{}}""")
            assertEquals(200, reply.first)
            val info = JSONObject(reply.second)
            assertEquals("剧名", info.getString("title"))
            assertEquals("第1集", info.getString("episodeName"))
            assertEquals("线路A", info.getString("flag"))
        }
    }

    @Test
    fun returnsBlankPlayInfoWithoutPlayer() {
        withBridge { bridge, _ ->
            val reply = post(bridge.port, bridge.bridgeToken, """{"action":"getPlayInfo","opt":{}}""")
            assertEquals(200, reply.first)
            val info = JSONObject(reply.second)
            assertEquals("没播放时必须回空字段而不是失败体", "", info.getString("title"))
            assertEquals(0L, info.getLong("position"))
            assertFalse(reply.second.contains("\"success\":false"))
        }
    }

    @Test
    fun emptyDanmuUrlClearsDanmaku() {
        withBridge { bridge, _ ->
            val cleared = AtomicInteger()
            bridge.clearDanmuSink = { cleared.incrementAndGet() > 0 }
            val pushed = CopyOnWriteArrayList<String>()
            bridge.danmuSink = { url -> pushed.add(url); true }

            val empty = post(bridge.port, bridge.bridgeToken, """{"action":"danmuPush","opt":{"url":""}}""")
            assertTrue("空 url 必须当成清空并成功", empty.second.contains("\"success\":true"))

            val nullUrl = post(bridge.port, bridge.bridgeToken, """{"action":"danmuPush","opt":{"url":null}}""")
            assertTrue("null url 必须当成清空并成功", nullUrl.second.contains("\"success\":true"))

            val explicit = post(bridge.port, bridge.bridgeToken, """{"action":"clearDanmu","opt":{}}""")
            assertTrue("clearDanmu 必须落到宿主", explicit.second.contains("\"success\":true"))

            assertEquals("三次清空都要生效", 3, cleared.get())
            assertTrue("空 url 不得当成弹幕地址推送", pushed.isEmpty())
        }
    }

    @Test
    fun decodesUtf8BodyWithoutCharset() {
        withBridge { bridge, _ ->
            PlatformToast.drain()
            val message = "通过 内置弹幕 - 解析到 43347 条弹幕"
            val reply = post(
                bridge.port,
                bridge.bridgeToken,
                """{"action":"toast","opt":{"message":"$message","duration":3}}""",
                contentType = "application/json",
            )
            assertEquals(200, reply.first)
            assertEquals(message, PlatformToast.drain().single())
        }
    }

    @Test
    fun keepsChineseInProfile() {
        withBridge { bridge, _ ->
            val profile = """{"sites":[{"name":"玩偶","key":"wanou"}]}"""
            post(
                bridge.port,
                bridge.bridgeToken,
                """{"action":"saveProfile","opt":$profile}""",
                "cn",
                "application/json",
            )
            val query = post(
                bridge.port,
                bridge.bridgeToken,
                """{"action":"queryProfile","opt":{}}""",
                "cn",
                "application/json",
            )
            val name = JSONObject(query.second).getJSONArray("sites").getJSONObject(0).getString("name")
            assertEquals("玩偶", name)
        }
    }

    private fun withBridge(block: (DesktopNodeBridge, File) -> Unit) {
        val root = File(System.getProperty("java.io.tmpdir"), "avbox-node-bridge-" + System.nanoTime())
        DesktopPlatformEnv.install(root)
        val bridge = DesktopNodeBridge()
        assertTrue("bridge 必须能监听", bridge.startBridge() > 0)
        try {
            block(bridge, root)
        } finally {
            bridge.stop()
            root.deleteRecursively()
        }
    }

    private fun post(
        port: Int,
        token: String?,
        body: String,
        nodeKey: String? = null,
        contentType: String = "application/json; charset=utf-8",
    ): Pair<Int, String> {
        val builder = Request.Builder()
            .url("http://127.0.0.1:$port/msg")
            .post(body.toRequestBody(contentType.toMediaType()))
        if (token != null) builder.header("X-CatVod-Token", token)
        if (nodeKey != null) builder.header("X-AVBox-Node", nodeKey)
        client.newCall(builder.build()).execute().use { response ->
            return response.code to response.body?.string().orEmpty()
        }
    }
}
