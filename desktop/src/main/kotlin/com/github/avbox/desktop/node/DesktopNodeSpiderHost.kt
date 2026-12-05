package com.github.avbox.desktop.node

import com.github.avbox.desktop.DesktopDetailFailure
import com.github.avbox.desktop.DesktopNodePlay
import com.github.avbox.desktop.DesktopPlayFailure
import com.github.avbox.osc.sourcedata.ProxyPayload
import com.github.avbox.osc.sourcedata.SpiderHost
import com.github.avbox.osc.util.AppLog
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.net.URLDecoder
import java.util.Base64

class DesktopNodeRouteShape {
    @Volatile
    var versioned: Boolean? = null
}

/** 宿主侧回调：进程代次、重启自愈、熔断与失败计数，全部由 `DesktopNodeSource` 按 entry 维护。 */
class DesktopNodeHostHooks(
    val generation: () -> Int = { 0 },
    val recover: () -> Int = { 0 },
    val circuitRemainingMs: () -> Long = { 0 },
    val onTransportFailure: () -> Unit = {},
    val onSuccess: () -> Unit = {},
)

class DesktopNodeSpiderHost(
    private val http: DesktopNodeHttp,
    private val port: () -> Int,
    private val siteKey: String,
    private val startName: String? = null,
    private val requestTimeoutMs: Long = REQUEST_TIMEOUT_MS,
    private val touch: () -> Unit = {},
    private val shape: DesktopNodeRouteShape = DesktopNodeRouteShape(),
    private val routePrefix: String? = null,
    private val routeQuery: String = "",
    private val ext: String = "",
    private val hooks: DesktopNodeHostHooks = DesktopNodeHostHooks(),
) : SpiderHost {

    override val name: String?
        get() = startName

    override val key: String?
        get() = siteKey

    @Volatile
    private var videoCheck: Boolean? = null

    private val legacyConfig: Boolean =
        (routePrefix ?: "/spider/$siteKey/3").substringBefore('?') == LEGACY_ROUTE

    @Volatile
    private var initializedPort: Int = 0

    @Volatile
    private var initializedGeneration: Int = NO_GENERATION

    private val initLock = Any()

    override fun home(filter: Boolean): String? =
        withLegacyActions(normalizeMedia(text("home", JSONObject().put("filter", filter), FAST_TIMEOUT_MS)))

    override fun homeVideo(): String? {
        val reply = request("homeVod", JSONObject(), FAST_TIMEOUT_MS) ?: return null
        if (reply.code != HTTP_NOT_FOUND) return withLegacyActions(normalizeMedia(payload(reply, "homeVod")))
        val alias = request("homeVideo", JSONObject(), FAST_TIMEOUT_MS) ?: return null
        if (alias.code == HTTP_NOT_FOUND) {
            AppLog.d(TAG, "node homeVod absent: " + siteKey)
            return null
        }
        return withLegacyActions(normalizeMedia(payload(alias, "homeVod")))
    }

    override fun category(tid: String?, pg: String, filter: Boolean, extend: HashMap<String, String>?): String? {
        val filters = JSONObject()
        extend?.forEach { (extraKey, extraValue) -> filters.put(extraKey, extraValue) }
        val body = JSONObject()
            .put("id", tid.orEmpty())
            .put("page", pg.toIntOrNull() ?: 1)
            .put("filter", filter)
            .put("filters", filters)
        return withLegacyActions(normalizeMedia(text("category", body, requestTimeoutMs)))
    }

    override fun detail(ids: List<String>): String? =
        normalizeMedia(text("detail", JSONObject().put("id", ids.firstOrNull().orEmpty()), requestTimeoutMs))

    override fun search(key: String?, quick: Boolean): String? =
        normalizeMedia(text("search", JSONObject().put("wd", key.orEmpty()).put("quick", quick).put("page", 1), requestTimeoutMs))

    override fun play(flag: String?, id: String, vipFlags: List<String>?): String? {
        DesktopNodePlay.record(flag, id)
        val body = JSONObject()
            .put("flag", flag.orEmpty())
            .put("id", id)
            .put("flags", JSONArray(vipFlags ?: emptyList<String>()))
        val reply = request("play", body, PLAY_TIMEOUT_MS) ?: return null
        if (reply.code != HTTP_OK) {
            AppLog.e(TAG, "node play failed: " + siteKey + " " + reply.code + " " + reply.message.orEmpty(), null)
            DesktopPlayFailure.record(siteKey, reply.message)
            return null
        }
        return rewriteLoopback(reply.body).takeIf { it.isNotEmpty() }
    }

    override fun live(url: String?): String? =
        text("live", JSONObject().put("url", url.orEmpty()), FAST_TIMEOUT_MS)

    override fun action(action: String): String? {
        webActionUrl(action)?.let { return it }
        val reply = request("action", JSONObject().put("action", action), FAST_TIMEOUT_MS)
        if (reply != null && reply.code == HTTP_OK && reply.body.isNotEmpty()) return localizeWeb(rewriteLoopback(reply.body))
        if (!legacyConfig) return null
        val detail = text("detail", JSONObject().put("id", action), REQUEST_TIMEOUT_MS) ?: return null
        legacyWeb(detail)?.let { return it }
        val siteUrl = websiteUrl() ?: return detail
        return JSONObject().put("web", JSONObject().put("url", siteUrl)).toString()
    }

    private fun webActionUrl(action: String): String? {
        if (!action.startsWith(WEB_ACTION_PREFIX, ignoreCase = true)) return null
        val raw = action.substring(WEB_ACTION_PREFIX.length).trim()
        if (raw.isEmpty()) return null
        val decoded = decodeBase64(raw)?.trim().orEmpty()
        val url = decoded.ifEmpty { raw }
        if (!url.startsWith("http://") && !url.startsWith("https://")) return null
        return JSONObject().put("web", JSONObject().put("url", localize(url) ?: url)).toString()
    }

    private fun decodeBase64(text: String): String? {
        val padded = text + "=".repeat((4 - text.length % 4) % 4)
        return runCatching { String(Base64.getDecoder().decode(padded), Charsets.UTF_8) }
            .recoverCatching { String(Base64.getUrlDecoder().decode(padded), Charsets.UTF_8) }
            .getOrNull()
    }

    private fun websiteUrl(): String? {
        val active = port()
        if (active <= 0) return null
        return "http://$LOOPBACK:$active/website"
    }

    /** node 只绑 127.0.0.1：端口与运行时一致或宿主为内网地址时，改回回环地址。 */
    private fun localizeWeb(json: String): String {
        val root = runCatching { JSONObject(json) }.getOrNull() ?: return json
        val web = root.optJSONObject("web") ?: return json
        val localized = localize(web.optString("url")) ?: return json
        web.put("url", localized)
        return root.toString()
    }

    private fun normalizeMedia(json: String?): String? {
        if (json.isNullOrEmpty()) return json
        val root = runCatching { JSONObject(json) }.getOrNull() ?: return json
        val list = root.optJSONArray("list") ?: return json
        var changed = false
        for (index in 0 until list.length()) {
            val item = list.optJSONObject(index) ?: continue
            val localized = localize(item.optString("vod_pic")) ?: continue
            item.put("vod_pic", localized)
            changed = true
        }
        return if (changed) root.toString() else json
    }

    private fun rewriteLoopback(text: String): String {
        if (text.isEmpty()) return text
        val active = port()
        if (active <= 0 || active == LEGACY_PORT) return text
        return LOOPBACK_PATTERN.replace(text, "http://$LOOPBACK:$active")
    }

    private fun localize(url: String?): String? {
        if (url.isNullOrEmpty()) return null
        val uri = runCatching { URI(url) }.getOrNull() ?: return null
        val active = port()
        if (active <= 0 || !shouldLocalize(uri, active)) return null
        val path = uri.rawPath.orEmpty().ifEmpty { "/" }
        val query = uri.rawQuery?.let { "?" + it }.orEmpty()
        return "http://" + LOOPBACK + ":" + active + path + query
    }

    private fun shouldLocalize(uri: URI, active: Int): Boolean {
        if (uri.port == active) return true
        val host = uri.host.orEmpty()
        return host == "localhost" || host.startsWith("127.") || host.startsWith("192.168.") ||
            host.startsWith("10.") || PRIVATE_172.matches(host)
    }

    /** baseset 的“配置中心”没有 /action 路由，只能从 detail 文案或二维码里取出网页地址。 */
    private fun legacyWeb(detail: String): String? {
        val root = runCatching { JSONObject(detail) }.getOrNull() ?: return null
        val item = root.optJSONArray("list")?.optJSONObject(0) ?: return null
        val raw = extractUrl(item.optString("vod_content")) ?: extractPicUrl(item.optString("vod_pic")) ?: return null
        val url = localize(raw) ?: raw
        return JSONObject().put("web", JSONObject().put("url", url)).toString()
    }

    private fun extractUrl(text: String): String? =
        URL_PATTERN.find(text)?.value?.trimEnd('.', ',', '。', '，', ')', '）')

    private fun extractPicUrl(pic: String): String? {
        val raw = pic.substringAfter("url=", "").substringBefore('&')
        if (raw.isEmpty()) return null
        return runCatching { URLDecoder.decode(raw, "UTF-8") }
            .getOrNull()
            ?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
    }

    private fun withLegacyActions(json: String?): String? {
        if (json.isNullOrEmpty() || !legacyConfig) return json
        val root = runCatching { JSONObject(json) }.getOrNull() ?: return json
        val list = root.optJSONArray("list") ?: return json
        var changed = false
        for (index in 0 until list.length()) {
            val item = list.optJSONObject(index) ?: continue
            if (item.has("action")) continue
            val id = item.optString("vod_id")
            if (id.isEmpty()) continue
            item.put("action", id)
            changed = true
        }
        return if (changed) root.toString() else json
    }

    override fun manualVideoCheck(): Boolean {
        videoCheck?.let { return it }
        val supported = !support("").isNullOrEmpty()
        videoCheck = supported
        return supported
    }

    override fun isVideoFormat(url: String?): Boolean {
        if (!manualVideoCheck()) return false
        val body = support(url.orEmpty())
        if (body.isNullOrEmpty()) {
            videoCheck = false
            return false
        }
        return body.trim().equals("true", ignoreCase = true)
    }

    private fun support(clip: String): String? {
        val reply = request("support", JSONObject().put("clip", clip), FAST_TIMEOUT_MS) ?: return null
        return if (reply.code == HTTP_OK) reply.body else null
    }

    override fun proxyLocal(params: Map<String, String>?): ProxyPayload? {
        val source = params ?: return null
        val explicit = source["path"]?.trim().orEmpty()
        val provider = source["provider"].orEmpty()
        val session = source["sessionId"].orEmpty()
        touch()
        val suffix = proxySuffix(explicit, provider, session)
        val active = port()
        if (active <= 0) return null
        ensureInit()
        val query = source.filterKeys { it.lowercase() !in PROXY_CONTROL }
        val headers = LinkedHashMap<String, String>()
        for (name in PROXY_HEADERS) {
            val value = source.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value ?: continue
            headers[name] = value
        }
        var payload = http.get(active, proxyPath(explicit, shape.versioned != false, suffix), PROXY_TIMEOUT_MS, query, headers)
        if (payload.code == HTTP_NOT_FOUND && shape.versioned == null && explicit.isEmpty()) {
            payload = http.get(active, proxyPath(explicit, false, suffix), PROXY_TIMEOUT_MS, query, headers)
        }
        if (payload.code !in HTTP_OK..HTTP_MAX_OK) return null
        return ProxyPayload(payload.code, payload.mime, payload.body, payload.headers.ifEmpty { null })
    }

    /** 与 fongmi `NodeClient.proxyRequest` 一致：没有 path 且没有 provider/session 时回落 `<route>/proxy`。 */
    private fun proxySuffix(explicit: String, provider: String, session: String): String = when {
        explicit.isNotEmpty() -> explicit.trimStart('/')
        provider.isNotEmpty() && session.isNotEmpty() -> "proxy/" + provider + "/" + session
        else -> "proxy"
    }

    private fun proxyPath(explicit: String, shape: Boolean, suffix: String): String =
        if (explicit.startsWith("/")) explicit else route(shape, suffix)

    /** 进程重启后必须重放 `/init`：端口可能被复用，所以按代次判断而不是按端口。 */
    private fun ensureInit() {
        val active = port()
        if (active <= 0) return
        val generation = hooks.generation()
        if (initializedGeneration == generation && initializedPort == active) return
        synchronized(initLock) {
            if (initializedGeneration == generation && initializedPort == active) return
            val body = JSONObject().put("ext", ext).put("extend", ext)
            val candidates = if (routePrefix != null) {
                listOf(route(shape.versioned != false, "init"))
            } else {
                listOf("/spider/$siteKey/3/init", "/spider/$siteKey/init")
            }
            for (path in candidates) {
                val reply = http.post(active, path, body.toString(), FAST_TIMEOUT_MS)
                if (reply.code == HTTP_OK) {
                    initializedPort = active
                    initializedGeneration = generation
                    return
                }
                if (reply.code != HTTP_NOT_FOUND) {
                    AppLog.d(TAG, "node init deferred: " + siteKey + " " + reply.code)
                    return
                }
            }
            initializedPort = active
            initializedGeneration = generation
        }
    }

    private fun text(op: String, body: JSONObject, timeoutMs: Long): String? =
        payload(request(op, body, timeoutMs), op)

    private fun payload(reply: DesktopNodeReply?, op: String): String? {
        if (reply == null) {
            if (op == OP_DETAIL) DesktopDetailFailure.record(siteKey, DETAIL_NO_REPLY)
            return null
        }
        if (reply.code != HTTP_OK) {
            AppLog.e(TAG, "node " + op + " failed: " + siteKey + " " + reply.code + " " + reply.message.orEmpty(), null)
            if (op == OP_DETAIL) DesktopDetailFailure.record(siteKey, reply.message)
            return null
        }
        return rewriteLoopback(reply.body).takeIf { it.isNotEmpty() }
    }

    private fun request(op: String, body: JSONObject, timeoutMs: Long): DesktopNodeReply? {
        val active = port()
        if (active <= 0) {
            AppLog.e(TAG, "node source not ready: " + siteKey, null)
            return null
        }
        val circuit = hooks.circuitRemainingMs()
        if (circuit > 0) {
            AppLog.e(TAG, "node circuit open (" + circuit + "ms): " + siteKey, null)
            return null
        }
        touch()
        ensureInit()
        val plan = when {
            routePrefix != null -> listOf(true)
            shape.versioned == true -> listOf(true)
            shape.versioned == false -> listOf(false)
            else -> listOf(true, false)
        }
        var last: DesktopNodeReply? = null
        for (candidate in plan) {
            // 自愈换过进程后端口会变，每个候选都要重新取，不能复用循环外那个
            val target = port()
            if (target <= 0) return last
            val first = http.post(target, route(candidate, op), body.toString(), timeoutMs)
            val reply = if (first.code == TRANSPORT_FAILURE) {
                retryAfterRecovery(op, candidate, body, timeoutMs, first)
            } else {
                first
            }
            if (reply.code == TRANSPORT_FAILURE) return reply
            if (reply.code == HTTP_NOT_FOUND) {
                last = reply
                if (shape.versioned != null) return reply
                continue
            }
            if (shape.versioned == null) shape.versioned = candidate
            hooks.onSuccess()
            return reply
        }
        return last
    }

    /**
     * 与 fongmi `NodeClient.request` 一致：超时只报错（不重启，避免慢源被当死人），
     * 其余传输失败重启进程并重放 init 后重试一次。重试拿到 404 时交回外层继续探测路由形态。
     */
    private fun retryAfterRecovery(
        op: String,
        candidate: Boolean,
        body: JSONObject,
        timeoutMs: Long,
        first: DesktopNodeReply,
    ): DesktopNodeReply {
        hooks.onTransportFailure()
        if (first.timedOut) {
            AppLog.e(TAG, "node " + op + " timed out: " + siteKey, null)
            return first
        }
        val recovered = hooks.recover()
        if (recovered <= 0) {
            AppLog.e(TAG, "node " + op + " failed, restart skipped: " + siteKey, null)
            return first
        }
        AppLog.i("node " + op + " retried after restart: " + siteKey + " port=" + recovered)
        ensureInit()
        val retry = http.post(recovered, route(candidate, op), body.toString(), timeoutMs)
        if (retry.code == TRANSPORT_FAILURE) hooks.onTransportFailure()
        return retry
    }

    private fun route(shape: Boolean, suffix: String): String {
        routePrefix?.let { return joinRoute(it.trimEnd('/') + "/" + suffix) }
        val base = if (shape) "/spider/$siteKey/3/$suffix" else "/spider/$siteKey/$suffix"
        return joinRoute(base)
    }

    private fun joinRoute(path: String): String {
        if (routeQuery.isEmpty()) return path
        return if (path.contains('?')) path + "&" + routeQuery.trimStart('?') else path + routeQuery
    }

    private companion object {

        private const val TAG = "DesktopNodeHost"

        private const val REQUEST_TIMEOUT_MS = 45_000L

        private const val FAST_TIMEOUT_MS = 15_000L

        private const val PLAY_TIMEOUT_MS = 60_000L

        private const val PROXY_TIMEOUT_MS = 60_000L

        private const val HTTP_OK = 200

        private const val HTTP_NOT_FOUND = 404

        private const val TRANSPORT_FAILURE = 0

        private const val NO_GENERATION = Int.MIN_VALUE

        private const val HTTP_MAX_OK = 299

        private const val OP_HOME = "home"

        private const val OP_DETAIL = "detail"

        private const val DETAIL_NO_REPLY = "源服务无响应"

        private const val LEGACY_ROUTE = "/spider/baseset/3"

        private const val WEB_ACTION_PREFIX = "webpage:"

        private const val LEGACY_PORT = 9978

        private const val LOOPBACK = "127.0.0.1"

        private val URL_PATTERN = Regex("https?://[^\\s\"'，。；)）]+")

        private val LOOPBACK_PATTERN = Regex("http://(?:127\\.0\\.0\\.1|localhost):9978(?=[/?#|$\\s\"']|$)")

        private val PRIVATE_172 = Regex("^172\\.(1[6-9]|2\\d|3[0-1])\\..*")

        /** 与 fongmi `NodeClient.isProxyControl` 对齐；`provider`/`sessionId` 是桌面端自带参数，只进路径不进 query。 */
        private val PROXY_CONTROL = setOf(
            "sitekey", "provider", "sessionid", "path", "remote-addr",
            "range", "user-agent", "referer", "origin",
        )

        private val PROXY_HEADERS = listOf("Range", "User-Agent", "Referer", "Origin")
    }
}
