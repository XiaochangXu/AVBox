package com.github.avbox.desktop

import com.github.avbox.osc.net.HttpClients
import com.github.avbox.osc.util.AppLog
import okhttp3.Request
import java.util.concurrent.TimeUnit

internal object DesktopSniffer {

    private const val FETCH_TIMEOUT_MS = 6_000L

    private const val PROBE_TIMEOUT_MS = 3_000L

    private const val PROBE_BYTES = 64

    private const val MAX_HTML_BYTES = 1_500_000

    private const val DEFAULT_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"

    sealed interface Result {
        class Hit(val url: String) : Result
        data object NoMedia : Result
        data object Unreachable : Result
    }

    fun sniff(pageUrl: String, headers: Map<String, String>): Result {
        val fetch = fetch(pageUrl, headers) ?: return Result.Unreachable
        if (fetch.selfMedia) {
            AppLog.i("echo-desktop-sniff self-media")
            return Result.Hit(pageUrl)
        }
        val html = fetch.html
        if (html != null) {
            DesktopHtmlSniffer.find(html, pageUrl)?.let { hit ->
                AppLog.i("echo-desktop-sniff html-hit: ${hit.take(96)}")
                return Result.Hit(hit)
            }
        }
        val cdp = DesktopEdgeSniffer.sniff(pageUrl, headers)
        if (cdp != null) {
            AppLog.i("echo-desktop-sniff cdp: ${cdp.take(96)}")
            return Result.Hit(cdp)
        }
        return Result.NoMedia
    }

    fun failureText(result: Result): String = when (result) {
        is Result.Hit -> ""
        Result.NoMedia -> "该线路返回的是网页或解析接口，没有可播放地址（请换线路）"
        Result.Unreachable -> "打开线路地址失败（网络或链接已失效）"
    }

    fun isHlsPlaylist(url: String, headers: Map<String, String>): Boolean {
        if (!url.startsWith("http://") && !url.startsWith("https://")) return false
        val base = HttpClients.defaultClient ?: return false
        val client = base.newBuilder().callTimeout(PROBE_TIMEOUT_MS, TimeUnit.MILLISECONDS).build()
        return try {
            val builder = Request.Builder().url(url).get()
            var hasAgent = false
            sendableHeaders(headers).forEach { (name, value) ->
                if (name.equals("User-Agent", ignoreCase = true)) hasAgent = true
                builder.header(name, value)
            }
            if (!hasAgent) builder.header("User-Agent", DEFAULT_UA)
            client.newCall(builder.build()).execute().use { response ->
                if (!response.isSuccessful) return false
                val buffer = ByteArray(PROBE_BYTES)
                var read = 0
                response.body.byteStream().use { stream ->
                    while (read < buffer.size) {
                        val step = stream.read(buffer, read, buffer.size - read)
                        if (step <= 0) break
                        read += step
                    }
                }
                String(buffer, 0, read, Charsets.UTF_8)
                    .trimStart('\uFEFF', ' ', '\t', '\r', '\n')
                    .startsWith("#EXTM3U")
            }
        } catch (th: Throwable) {
            AppLog.i("echo-desktop-hls-probe-failed: ${th.javaClass.simpleName}")
            false
        }
    }

    private fun sendableHeaders(headers: Map<String, String>): Map<String, String> {
        val filtered = LinkedHashMap<String, String>()
        headers.forEach { (name, value) ->
            if (!com.github.avbox.osc.util.HeaderGuard.isSendable(name, value)) return@forEach
            filtered[name] = value
        }
        return filtered
    }

    private class Fetch(val html: String?, val selfMedia: Boolean)

    private fun fetch(pageUrl: String, headers: Map<String, String>): Fetch? {
        val base = HttpClients.defaultClient ?: return null
        val client = base.newBuilder().callTimeout(FETCH_TIMEOUT_MS, TimeUnit.MILLISECONDS).build()
        return try {
            val builder = Request.Builder().url(pageUrl).get()
            var hasAgent = false
            sendableHeaders(headers).forEach { (name, value) ->
                if (name.equals("User-Agent", ignoreCase = true)) hasAgent = true
                builder.header(name, value)
            }
            if (!hasAgent) builder.header("User-Agent", DEFAULT_UA)
            client.newCall(builder.build()).execute().use { response ->
                if (!response.isSuccessful) return null
                val type = response.header("Content-Type").orEmpty().lowercase()
                if (type.contains("video/") || type.contains("mpegurl") || type.contains("dash+xml")) {
                    return Fetch(html = null, selfMedia = true)
                }
                if (type.contains("octet-stream") && !pageUrl.contains(".html")) {
                    return Fetch(html = null, selfMedia = true)
                }
                val buffer = ByteArray(MAX_HTML_BYTES)
                var read = 0
                response.body.byteStream().use { stream ->
                    while (read < MAX_HTML_BYTES) {
                        val step = stream.read(buffer, read, MAX_HTML_BYTES - read)
                        if (step <= 0) break
                        read += step
                    }
                }
                Fetch(html = String(buffer, 0, read, Charsets.UTF_8), selfMedia = false)
            }
        } catch (th: Throwable) {
            AppLog.i("echo-desktop-sniff fetch-failed: ${th.javaClass.simpleName}")
            null
        }
    }
}
