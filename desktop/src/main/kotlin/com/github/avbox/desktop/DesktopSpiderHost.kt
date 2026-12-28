package com.github.avbox.desktop

import com.github.avbox.desktop.python.PyProcessDeadException
import com.github.avbox.desktop.python.PyReply
import com.github.avbox.desktop.python.PyTimeoutException
import com.github.avbox.osc.sourcedata.ProxyPayload
import com.github.avbox.osc.sourcedata.SpiderHost
import com.github.avbox.osc.util.AppLog
import org.json.JSONObject
import java.io.Closeable

private const val OP_DETAIL = "detail"

private const val DETAIL_NO_REPLY = "源服务无响应"

class DesktopSpiderHost(
    private val process: DesktopPyProcess,
    private val siteKey: String,
    private val plugin: String,
    private val extend: String?,
    private val startName: String?,
    handle: String,
    private val requestTimeoutMs: Long = DesktopPyProcess.REQUEST_TIMEOUT_MS,
    private val proxyTimeoutMs: Long = DesktopPyProcess.PROXY_TIMEOUT_MS,
) : SpiderHost, Closeable {

    override val name: String?
        get() = startName

    override val key: String?
        get() = siteKey

    @Volatile
    private var handle: String = handle

    override fun home(filter: Boolean): String? = text("home", mapOf("filter" to filter))

    override fun homeVideo(): String? = text("homeVideo")

    override fun category(tid: String?, pg: String, filter: Boolean, extend: HashMap<String, String>?): String? =
        text("category", mapOf("tid" to tid, "page" to pg, "filter" to filter, "extend" to mapJson(extend)))

    override fun detail(ids: List<String>): String? = text("detail", mapOf("ids" to ids))

    override fun search(key: String?, quick: Boolean): String? = text("search", mapOf("wd" to key, "quick" to quick))

    override fun play(flag: String?, id: String, vipFlags: List<String>?): String? =
        text("play", mapOf("flag" to flag, "id" to id, "vipFlags" to vipFlags.orEmpty()))

    override fun live(url: String?): String? = text("live", mapOf("url" to url))

    override fun action(action: String): String? = null

    override fun proxyLocal(params: Map<String, String>?): ProxyPayload? {
        val reply = attempt("proxy", { current ->
            mapOf("handle" to current, "params" to mapJson(params))
        }, proxyTimeoutMs) ?: run {
            AppLog.e(DesktopPyProcess.TAG, "py proxy null reply: $siteKey", null)
            return null
        }
        if (!reply.ok) {
            AppLog.e(DesktopPyProcess.TAG, "py proxy rejected: $siteKey ${reply.error}", null)
            if (isHandleGone(reply)) rebuild()
            return null
        }
        val list = reply.result as? List<*> ?: return null
        val status = (list.getOrNull(0) as? Number)?.toInt() ?: 200
        val mime = list.getOrNull(1)?.toString() ?: "application/octet-stream"
        val body = when (val payload = list.getOrNull(2)) {
            null -> ByteArray(0)
            is ByteArray -> payload
            else -> payload.toString().toByteArray(Charsets.UTF_8)
        }
        val headers = (list.getOrNull(3) as? Map<*, *>)?.entries?.associate { (headerKey, headerValue) ->
            headerKey.toString() to headerValue.toString()
        }
        return ProxyPayload(status, mime, body, headers)
    }

    override fun destroy() {
        process.destroySpider(handle)
    }

    override fun close() {
        destroy()
    }

    private fun text(op: String, extra: Map<String, Any?> = emptyMap()): String? {
        val reply = invoke(op) { current ->
            val params = LinkedHashMap<String, Any?>(extra)
            params["handle"] = current
            params
        } ?: run {
            if (op == OP_DETAIL) DesktopDetailFailure.record(siteKey, DETAIL_NO_REPLY)
            return null
        }
        if (!reply.ok) {
            AppLog.d(DesktopPyProcess.TAG, "py $op failed: $siteKey ${reply.error}")
            if (op == OP_DETAIL) DesktopDetailFailure.record(siteKey, reply.error)
            return null
        }
        return reply.result as? String
    }

    private fun invoke(op: String, params: (String) -> Map<String, Any?>): PyReply? {
        val first = attempt(op, params)
        if (first != null && first.ok) return first
        val handleGone = first != null && isHandleGone(first)
        if (first != null && !handleGone) return first
        val rebuilt = rebuild()
        if (rebuilt == null) return first
        return attempt(op, params)
    }

    private fun attempt(op: String, params: (String) -> Map<String, Any?>, timeoutMs: Long = requestTimeoutMs): PyReply? {
        val current = handle
        return try {
            process.call(op, params(current), timeoutMs)
        } catch (timeout: PyTimeoutException) {
            AppLog.e(DesktopPyProcess.TAG, "py $op timeout: $siteKey", null)
            null
        } catch (dead: PyProcessDeadException) {
            AppLog.e(DesktopPyProcess.TAG, "py $op dead: $siteKey", null)
            null
        } catch (th: Throwable) {
            AppLog.e(DesktopPyProcess.TAG, "py $op error: $siteKey", th)
            null
        }
    }

    private fun rebuild(): String? {
        val started = process.startSpider(siteKey, plugin, extend) ?: return null
        handle = started.handle
        return started.handle
    }

    private fun isHandleGone(reply: PyReply): Boolean {
        return reply.error?.contains("unknown handle") == true
    }

    private fun mapJson(map: Map<String, String>?): String {
        val json = JSONObject()
        map?.forEach { (entryKey, value) ->
            json.put(entryKey, value)
        }
        return json.toString()
    }
}
