package com.github.avbox.desktop.node

import com.github.avbox.osc.util.AppLog
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.ResponseBody
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InterruptedIOException
import java.net.Proxy
import java.util.concurrent.TimeUnit

class DesktopNodeReply(
    val code: Int,
    val body: String,
    val message: String?,
    val timedOut: Boolean = false,
)

enum class DesktopNodeHealth {
    Healthy,
    Unhealthy,
    Unknown,
}

class DesktopNodePayload(
    val code: Int,
    val mime: String,
    val body: ByteArray,
    val headers: Map<String, String> = emptyMap(),
)

class DesktopNodeHttp(
    private val client: OkHttpClient = defaultClient(),
    private val maxPayloadBytes: Int = MAX_PAYLOAD_BYTES,
    private val maxJsonBytes: Int = MAX_JSON_BYTES,
) {

    fun post(port: Int, path: String, body: String, timeoutMs: Long): DesktopNodeReply {
        val request = Request.Builder()
            .url("http://127.0.0.1:" + port + path)
            .post(body.toRequestBody(JSON))
            .build()
        return try {
            derived(timeoutMs).newCall(request).execute().use { response ->
                val bytes = readLimited(response.body, maxJsonBytes)
                if (bytes == null) {
                    AppLog.e(TAG, "node response too large: " + path, null)
                    DesktopNodeReply(HTTP_TOO_LARGE, "", "response too large")
                } else {
                    val text = String(bytes, Charsets.UTF_8)
                    DesktopNodeReply(response.code, text, errorMessage(text))
                }
            }
        } catch (th: Throwable) {
            if (th is InterruptedIOException) {
                AppLog.e(TAG, "node request timeout: " + path, null)
            } else {
                AppLog.e(TAG, "node request failed: " + path, th)
            }
            DesktopNodeReply(0, "", th.message, timedOut = th is InterruptedIOException)
        }
    }

    /** 探针语义：连不上=Unhealthy，端点不存在/不匹配=Unknown（非 bootstrap 源），其余=Healthy。 */
    fun health(port: Int, token: String, timeoutMs: Long): DesktopNodeHealth {
        if (port <= 0) return DesktopNodeHealth.Unhealthy
        val builder = Request.Builder().url("http://127.0.0.1:" + port + HEALTH_PATH).get()
        if (token.isNotEmpty()) builder.header(HEALTH_TOKEN_HEADER, token)
        return try {
            derived(timeoutMs).newCall(builder.build()).execute().use { response ->
                if (response.code != HTTP_OK) return DesktopNodeHealth.Unknown
                val bytes = readLimited(response.body, HEALTH_MAX_BYTES) ?: return DesktopNodeHealth.Unknown
                val json = runCatching { JSONObject(String(bytes, Charsets.UTF_8)) }.getOrNull()
                    ?: return DesktopNodeHealth.Unknown
                if (json.optInt("value", 0) == HEALTH_VALUE) DesktopNodeHealth.Healthy else DesktopNodeHealth.Unknown
            }
        } catch (th: Throwable) {
            AppLog.d(TAG, "node health check failed: " + th.message)
            DesktopNodeHealth.Unhealthy
        }
    }

    fun get(
        port: Int,
        path: String,
        timeoutMs: Long,
        query: Map<String, String> = emptyMap(),
        headers: Map<String, String> = emptyMap(),
    ): DesktopNodePayload {
        val base = ("http://127.0.0.1:" + port + path).toHttpUrlOrNull()
        val url = if (base == null) {
            null
        } else {
            val queryBuilder = base.newBuilder()
            query.forEach { (name, value) ->
                if (base.queryParameter(name) == null) queryBuilder.addQueryParameter(name, value)
            }
            queryBuilder.build()
        }
        val builder = Request.Builder().get()
        if (url != null) builder.url(url) else builder.url("http://127.0.0.1:" + port + path)
        headers.forEach { (name, value) -> builder.header(name, value) }
        val request = builder.build()
        return try {
            derived(timeoutMs).newCall(request).execute().use { response ->
                val mime = response.header("Content-Type") ?: DEFAULT_MIME
                val bytes = readLimited(response.body, maxPayloadBytes)
                if (bytes == null) {
                    AppLog.e(TAG, "node payload too large: " + path, null)
                    DesktopNodePayload(HTTP_TOO_LARGE, mime, ByteArray(0))
                } else {
                    DesktopNodePayload(response.code, mime, bytes, passthroughHeaders(response))
                }
            }
        } catch (th: Throwable) {
            if (th is InterruptedIOException) {
                AppLog.e(TAG, "node request timeout: " + path, null)
            } else {
                AppLog.e(TAG, "node request failed: " + path, th)
            }
            DesktopNodePayload(0, DEFAULT_MIME, ByteArray(0))
        }
    }

    private fun passthroughHeaders(response: okhttp3.Response): Map<String, String> {
        val result = LinkedHashMap<String, String>()
        for (name in PASSTHROUGH_HEADERS) {
            val value = response.header(name) ?: continue
            result[name] = value
        }
        return result
    }

    private fun readLimited(body: ResponseBody, limit: Int): ByteArray? {
        val declared = body.contentLength()
        if (declared > limit) return null
        val stream = body.byteStream()
        val buffer = ByteArrayOutputStream()
        val chunk = ByteArray(CHUNK_BYTES)
        while (true) {
            val read = stream.read(chunk)
            if (read < 0) break
            if (buffer.size() + read > limit) return null
            buffer.write(chunk, 0, read)
        }
        return buffer.toByteArray()
    }

    private fun derived(timeoutMs: Long): OkHttpClient =
        client.newBuilder().callTimeout(timeoutMs, TimeUnit.MILLISECONDS).build()

    private fun errorMessage(body: String): String? {
        if (body.isEmpty()) return null
        val json = try {
            JSONObject(body)
        } catch (th: Throwable) {
            return null
        }
        return json.optString("message").takeIf { it.isNotEmpty() }
            ?: json.optString("error").takeIf { it.isNotEmpty() }
    }

    companion object {

        private const val TAG = "DesktopNodeHttp"

        private const val DEFAULT_MIME = "application/octet-stream"

        private const val HTTP_OK = 200

        private const val HTTP_TOO_LARGE = 413

        private const val MAX_PAYLOAD_BYTES = 32 * 1024 * 1024

        private const val MAX_JSON_BYTES = 8 * 1024 * 1024

        private const val CHUNK_BYTES = 64 * 1024

        private const val HEALTH_PATH = "/__catvod_health"

        private const val HEALTH_TOKEN_HEADER = "X-CatVod-Token"

        private const val HEALTH_MAX_BYTES = 4 * 1024

        private const val HEALTH_VALUE = 42

        private val PASSTHROUGH_HEADERS = listOf(
            "Content-Range", "Accept-Ranges", "ETag", "Last-Modified", "Cache-Control",
        )

        private val JSON = "application/json".toMediaTypeOrNull()

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .proxy(Proxy.NO_PROXY)
            .connectTimeout(5, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .readTimeout(65, TimeUnit.SECONDS)
            .build()
    }
}
