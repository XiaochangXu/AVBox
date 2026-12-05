package com.github.avbox.desktop.node

import com.github.avbox.desktop.DesktopWebRequest
import com.github.avbox.desktop.readWebCookies
import com.github.avbox.osc.ui.platform.PlatformToast
import com.github.avbox.osc.util.AppLog
import com.github.avbox.shared.core.PlatformEnv
import fi.iki.elonen.NanoHTTPD
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.UUID

class DesktopNodeBridge : NanoHTTPD(LOOPBACK, 0) {

    private val token = UUID.randomUUID().toString().replace("-", "")

    private val profileLock = Any()

    @Volatile
    var webSink: ((DesktopWebRequest) -> Unit)? = null

    @Volatile
    var danmuSink: ((String) -> Boolean)? = null

    @Volatile
    var playInfoSink: (() -> String)? = null

    @Volatile
    var clearDanmuSink: (() -> Boolean)? = null

    @Volatile
    var normalize: (String) -> String = { it }

    val bridgeToken: String get() = token

    val port: Int get() = if (isAlive) listeningPort else 0

    fun startBridge(): Int = runCatching {
        start(START_TIMEOUT_MS, true)
        listeningPort
    }.getOrElse {
        AppLog.e(TAG, "bridge start failed", it)
        0
    }

    override fun serve(session: NanoHTTPD.IHTTPSession): NanoHTTPD.Response {
        if (session.method != NanoHTTPD.Method.POST || session.uri != MESSAGE_PATH) {
            return reply(NanoHTTPD.Response.Status.NOT_FOUND, "{}")
        }
        if (!tokenMatches(session.headers)) {
            AppLog.e(TAG, "bridge rejected: bad token", null)
            return reply(NanoHTTPD.Response.Status.FORBIDDEN, FAILURE)
        }
        val body = readBody(session)
        if (body.isEmpty()) return reply(NanoHTTPD.Response.Status.BAD_REQUEST, FAILURE)
        return reply(NanoHTTPD.Response.Status.OK, handle(body, nodeKey(session.headers)))
    }

    private fun readBody(session: NanoHTTPD.IHTTPSession): String {
        val length = headerValue(session.headers, "content-length")?.trim()?.toIntOrNull() ?: return ""
        if (length <= 0) return ""
        val buffer = ByteArray(length)
        var read = 0
        val stream = session.inputStream
        while (read < length) {
            val step = stream.read(buffer, read, length - read)
            if (step <= 0) break
            read += step
        }
        return String(buffer, 0, read, Charsets.UTF_8)
    }

    private fun headerValue(headers: Map<String, String>?, name: String): String? {
        if (headers == null) return null
        for ((key, value) in headers) {
            if (key.equals(name, ignoreCase = true)) return value
        }
        return null
    }

    private fun handle(body: String, nodeKey: String): String {
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return FAILURE
        val action = root.optString("action")
        val opt = root.optJSONObject("opt") ?: JSONObject()
        return when (action) {
            "openWeb", "openInternalWebview" -> onOpenWeb(opt)
            "toast" -> onToast(opt)
            "getPlayInfo" -> onPlayInfo()
            "danmuPush" -> onDanmuPush(opt)
            "clearDanmu" -> onClearDanmu()
            "saveProfile" -> saveProfile(nodeKey, opt)
            "queryProfile" -> readProfile(nodeKey)
            "serverStarted" -> {
                AppLog.i("$TAG node started: " + opt.optString("address"))
                SUCCESS
            }
            "nodeError" -> {
                AppLog.e(TAG, "node error: " + opt.optString("message"), null)
                SUCCESS
            }
            else -> FAILURE
        }
    }

    private fun onOpenWeb(opt: JSONObject): String {
        val raw = opt.optString("url")
        if (raw.isEmpty()) return FAILURE
        val url = runCatching { normalize(raw) }.getOrDefault(raw)
        val sink = webSink
        AppLog.i("$TAG open web: " + url.takeLast(72))
        if (sink == null) return FAILURE
        sink.invoke(
            DesktopWebRequest(
                url = url,
                mode = opt.optString("mode").takeIf { it.isNotEmpty() },
                cookies = readWebCookies(opt, url),
            ),
        )
        return SUCCESS
    }

    private fun onToast(opt: JSONObject): String {
        val text = opt.optString("text").ifEmpty { opt.optString("message") }
        if (text.isNotEmpty()) PlatformToast.show(text)
        return SUCCESS
    }

    private fun onPlayInfo(): String {
        val sink = playInfoSink ?: return EMPTY_PLAY_INFO
        val body = runCatching { sink.invoke() }.getOrNull().orEmpty()
        return body.takeIf { it.isNotEmpty() } ?: EMPTY_PLAY_INFO
    }

    private fun onDanmuPush(opt: JSONObject): String {
        val url = danmuUrl(opt)
        if (url.isEmpty()) return onClearDanmu()
        val sink = danmuSink ?: return FAILURE
        val accepted = runCatching { sink.invoke(url) }.getOrDefault(false)
        AppLog.i("$TAG danmu push: " + url.takeLast(64) + " accepted=" + accepted)
        return if (accepted) SUCCESS else FAILURE
    }

    private fun onClearDanmu(): String {
        val sink = clearDanmuSink ?: return FAILURE
        val cleared = runCatching { sink.invoke() }.getOrDefault(false)
        AppLog.i("$TAG danmu clear: " + cleared)
        return if (cleared) SUCCESS else FAILURE
    }

    /** 空串与 JSON null 都是「清空」，对齐 fongmi `NodePlayback.pushDanmaku`。 */
    private fun danmuUrl(opt: JSONObject): String {
        val raw = opt.opt("url") ?: return ""
        if (raw == JSONObject.NULL) return ""
        val text = raw.toString().trim()
        return if (text.equals("null", ignoreCase = true)) "" else text
    }

    private fun profileFile(nodeKey: String): File {
        val name = nodeKey.filter { it.isLetterOrDigit() || it == '-' || it == '_' }.ifEmpty { DEFAULT_PROFILE_KEY }
        return File(File(PlatformEnv.current().files.filesDir, PROFILE_DIR), name + PROFILE_SUFFIX)
    }

    private fun readProfile(nodeKey: String): String {
        val file = runCatching { profileFile(nodeKey) }.getOrNull() ?: return EMPTY_PROFILE
        synchronized(profileLock) {
            if (!file.isFile) return EMPTY_PROFILE
            return runCatching { JSONObject(file.readText()).toString() }.getOrElse {
                AppLog.e(TAG, "profile read failed: " + file.name, it)
                EMPTY_PROFILE
            }
        }
    }

    private fun saveProfile(nodeKey: String, profile: JSONObject): String {
        val file = runCatching { profileFile(nodeKey) }.getOrNull() ?: return FAILURE
        synchronized(profileLock) {
            return runCatching {
                val dir = file.parentFile
                dir?.mkdirs()
                val temp = File(dir, file.name + ".tmp")
                temp.writeText(profile.toString())
                if (!temp.renameTo(file)) {
                    file.writeText(profile.toString())
                    temp.delete()
                }
                AppLog.i("$TAG profile saved: " + file.name + " bytes=" + file.length())
                SUCCESS
            }.getOrElse {
                AppLog.e(TAG, "profile save failed: " + file.name, it)
                FAILURE
            }
        }
    }

    private fun nodeKey(headers: Map<String, String>?): String = headerValue(headers, NODE_KEY_HEADER).orEmpty()

    private fun tokenMatches(headers: Map<String, String>?): Boolean {
        if (token.isEmpty()) return false
        val actual = headerValue(headers, TOKEN_HEADER) ?: return false
        return MessageDigest.isEqual(token.toByteArray(Charsets.UTF_8), actual.toByteArray(Charsets.UTF_8))
    }

    private fun reply(status: NanoHTTPD.Response.Status, body: String): NanoHTTPD.Response =
        newFixedLengthResponse(status, JSON_MIME, body)

    private companion object {

        private const val TAG = "DesktopNodeBridge"

        private const val LOOPBACK = "127.0.0.1"

        private const val START_TIMEOUT_MS = 2_000

        private const val MESSAGE_PATH = "/msg"

        private const val TOKEN_HEADER = "X-CatVod-Token"

        private const val NODE_KEY_HEADER = "X-AVBox-Node"

        private const val PROFILE_DIR = "node-profile"

        private const val DEFAULT_PROFILE_KEY = "default"

        private const val PROFILE_SUFFIX = ".json"

        private const val EMPTY_PROFILE = "{}"

        private const val JSON_MIME = "application/json; charset=utf-8"

        private const val SUCCESS = "{\"success\":true,\"code\":0}"

        private const val FAILURE = "{\"success\":false,\"code\":-1}"

        private const val EMPTY_PLAY_INFO =
            "{\"title\":\"\",\"episodeName\":\"\",\"fileName\":\"\",\"flag\":\"\",\"id\":\"\"," +
                "\"url\":\"\",\"key\":\"\",\"position\":0,\"duration\":0}"
    }
}
