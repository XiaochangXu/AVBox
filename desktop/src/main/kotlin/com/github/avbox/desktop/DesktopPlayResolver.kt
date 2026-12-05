package com.github.avbox.desktop

import com.github.avbox.osc.bean.ParseBean
import com.github.avbox.osc.net.SuperParse
import com.github.avbox.osc.player.core.PlayState
import com.github.avbox.osc.sourcedata.PlayUrlOptions
import com.github.avbox.osc.sourcedata.SourceRegistry
import com.github.avbox.osc.util.AppLog
import com.github.avbox.osc.util.ConfigDefaults
import com.github.avbox.osc.util.HeaderGuard
import com.github.avbox.osc.util.net.Http
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.net.URLEncoder
import java.util.LinkedHashMap

internal class DesktopPlayResolver(private val host: DesktopPlaybackSession) {

    fun resolveParse(
        flag: String?,
        jx: Boolean,
        playUrl: String,
        url: String,
        headers: HashMap<String, String>,
    ) {
        val config = DesktopConfigStore.current()
        val decision = DesktopParsePolicy.decide(config.parses, config.flags, flag, jx, playUrl, url)
        val bean = decision.bean
        when (decision.mode) {
            DesktopParsePolicy.Mode.Direct -> {
                AppLog.i("echo-desktop-parse fallback direct: ${url.take(64)}")
                startPlayback(flag, url, headers)
            }

            DesktopParsePolicy.Mode.Unsupported -> {
                AppLog.i("echo-desktop-parse sniff-required: ${url.take(64)}")
                startPlayback(flag, url, headers)
            }

            DesktopParsePolicy.Mode.Bean -> when (bean?.type) {
                1 -> resolveJsonParse(requireNotNull(bean), flag, url)
                2 -> resolveJsonExt(flag, requireNotNull(bean), url)
                3 -> resolveMix(flag, requireNotNull(bean), url, superParse = false)
                4 -> resolveMix(flag, requireNotNull(bean), url, superParse = true)
                else -> {
                    AppLog.i("echo-desktop-parse sniff-required: ${url.take(64)}")
                    startPlayback(flag, url, headers)
                }
            }
        }
    }

    fun failPlay(message: String) {
        AppLog.i("echo-desktop-play-failed: $message")
        host.awaitingLoad = false
        host.postToUi {
            host.ui.resolving = false
            host.ui.updatePlayState(PlayState.ERROR)
            host.ui.showTip(message, true)
        }
    }

    fun beginLoad(kernel: DesktopMpvKernel, target: String, headers: HashMap<String, String>) {
        host.resetVideoLiveNotified()
        AppLog.i("echo-desktop-play: ${target.take(96)}")
        host.playingUrl = target
        host.playing = false
        host.loadCompleted = false
        host.ui.clearTip()
        host.playbackStartedAt = System.currentTimeMillis()
        host.seekIndicatorUntil = 0L
        host.seekIndicatorMinUntil = 0L
        host.postToUi {
            host.ui.updatePlayState(PlayState.PREPARING)
            host.ui.resolving = false
        }
        val generation = host.playGeneration
        if (!DesktopMediaProbe.needsHlsProbe(target)) {
            startLoad(kernel, target, headers, false)
            return
        }
        host.scope.launch {
            val hls = DesktopSniffer.isHlsPlaylist(target, headers)
            if (generation != host.playGeneration) return@launch
            startLoad(kernel, target, headers, hls)
        }
    }

    fun firstUrl(raw: Any?): String = PlayUrlOptions.first(raw)

    fun extractHeaders(json: JSONObject): HashMap<String, String> {
        val result = HashMap<String, String>()
        for (name in listOf("header", "headers")) {
            val obj = json.optJSONObject(name) ?: continue
            for (key in obj.keys()) {
                val value = obj.optString(key)
                if (!HeaderGuard.isSendable(key, value)) continue
                result[key] = value
            }
        }
        return result
    }

    private fun resolveJsonParse(bean: ParseBean, flag: String?, url: String) {
        val base = bean.url.orEmpty()
        if (base.isEmpty()) {
            failPlay("解析接口为空")
            return
        }
        val generation = host.playGeneration
        val extHeaders = parseExtHeaders(bean.ext)
        host.scope.launch {
            host.ui.resolving = true
            val target = base + encodeUrl(url)
            val body = try {
                Http.get(target) {
                    for ((key, value) in extHeaders) headers(key, value)
                }
            } catch (th: Throwable) {
                AppLog.e(TAG, "json parse request failed", th)
                null
            }
            if (generation != host.playGeneration) return@launch
            val parsed = body?.let { runCatching { parsePlayJson(it) }.getOrNull() }
            if (parsed == null || parsed.first.isEmpty()) {
                failPlay("解析失败")
                return@launch
            }
            if (parsed.second == 1) {
                failPlay("本平台不支持嗅探解析")
            } else {
                startPlayback(flag, parsed.first, parsed.third)
            }
        }
    }

    private fun resolveJsonExt(flag: String?, bean: ParseBean, url: String) {
        val generation = host.playGeneration
        val config = DesktopConfigStore.current()
        val key = bean.url.orEmpty()
        val jxs = LinkedHashMap<String, String>()
        for (item in config.parses) {
            if (item.type != 1) continue
            val name = item.name ?: continue
            val mix = item.mixUrl() ?: continue
            jxs[name] = mix
        }
        host.scope.launch {
            val sourceBean = config.source(host.sourceKey)
            val spider = sourceBean?.let { SourceRegistry.get().spider(it) }
            val result = try {
                spider?.jsonExt(key, jxs, url)
            } catch (th: Throwable) {
                AppLog.e(TAG, "jsonExt failed", th)
                null
            }
            if (generation != host.playGeneration) return@launch
            val target = result?.optString("url", "").orEmpty()
            if (target.isEmpty()) {
                failPlay("解析失败")
                return@launch
            }
            startPlayback(flag, target, extractHeaders(result ?: JSONObject()))
        }
    }

    private fun resolveMix(flag: String?, bean: ParseBean, url: String, superParse: Boolean) {
        val generation = host.playGeneration
        val config = DesktopConfigStore.current()
        val jxs = LinkedHashMap<String, HashMap<String, String>>()
        for (item in config.parses) {
            val name = item.name ?: continue
            val data = HashMap<String, String>()
            item.url?.let { data["url"] = it }
            data["type"] = item.type.toString()
            item.ext?.let { data["ext"] = it }
            jxs[name] = data
        }
        host.scope.launch {
            val result = try {
                if (superParse) {
                    SuperParse.parse(jxs, (flag ?: "") + PARSE_FLAG_SUFFIX, url)
                } else {
                    val sourceBean = config.source(host.sourceKey)
                    val spider = sourceBean?.let { SourceRegistry.get().spider(it) }
                    val key = bean.url.orEmpty()
                    spider?.jsonExtMix(
                        (flag ?: "") + PARSE_FLAG_SUFFIX,
                        key,
                        bean.name.orEmpty(),
                        jxs,
                        url,
                    )
                }
            } catch (th: Throwable) {
                AppLog.e(TAG, "mix parse failed", th)
                null
            }
            if (generation != host.playGeneration) return@launch
            val target = result?.optString("url", "").orEmpty()
            if (target.isEmpty()) {
                failPlay("解析失败")
                return@launch
            }
            if (result?.optInt("parse", 0) == 1) {
                failPlay("本平台不支持嗅探解析")
                return@launch
            }
            startPlayback(flag, target, extractHeaders(result ?: JSONObject()))
        }
    }

    fun startPlayback(flag: String?, url: String, headers: HashMap<String, String>) {
        val kernel = host.kernel ?: run {
            failPlay("缺少播放内核")
            return
        }
        val target = attachSiteKey(url)
        val generation = host.playGeneration
        if (!DesktopMediaProbe.needsSniffGuard(target)) {
            beginLoad(kernel, target, headers)
            return
        }
        host.scope.launch {
            val sniffed = DesktopSniffer.sniff(target, headers)
            if (generation != host.playGeneration) return@launch
            when (sniffed) {
                is DesktopSniffer.Result.Hit -> beginLoad(kernel, sniffed.url, withReferer(headers, target))
                DesktopSniffer.Result.NoMedia -> {
                    AppLog.i("echo-desktop-sniff-miss: ${target.take(96)}")
                    failPlay(DesktopSniffer.failureText(sniffed))
                }
                DesktopSniffer.Result.Unreachable -> {
                    AppLog.i("echo-desktop-sniff-unreachable: ${target.take(96)}")
                    failPlay(DesktopSniffer.failureText(sniffed))
                }
            }
        }
    }

    private fun withReferer(headers: HashMap<String, String>, pageUrl: String): HashMap<String, String> {
        val copy = HashMap(headers)
        val hasReferer = copy.keys.any { it.equals("Referer", ignoreCase = true) }
        if (!hasReferer) copy["Referer"] = pageUrl
        return copy
    }

    private fun startLoad(
        kernel: DesktopMpvKernel,
        target: String,
        headers: HashMap<String, String>,
        hls: Boolean,
    ) {
        kernel.load(target, headers, host.lastPositionMs, hls)
        kernel.setVolume(host.ui.volume)
        kernel.setSpeed(host.ui.speed)
        if (host.ui.paused) kernel.pause()
        host.playWhenReady = !host.ui.paused
        host.progressSuspended = false
        startLoadTimeout(kernel, target)
    }

    private fun startLoadTimeout(kernel: DesktopMpvKernel, target: String) {
        host.loadTimeoutJob?.cancel()
        val generation = host.playGeneration
        host.loadTimeoutJob = host.scope.launch {
            delay(LOAD_TIMEOUT_MS)
            if (generation != host.playGeneration || host.loadCompleted) return@launch
            AppLog.i("echo-desktop-load-timeout: ${target.take(96)}")
            runCatching { kernel.stop() }
            failPlay("媒体打开失败（链接可能已失效）")
        }
    }

    private fun attachSiteKey(url: String): String {
        val sourceKey = host.sourceKey ?: return url
        return com.github.avbox.osc.server.ProxySiteKey.attach(url, sourceKey)
    }

    private fun parseExtHeaders(ext: String?): HashMap<String, String> {
        val result = HashMap<String, String>()
        if (ext.isNullOrBlank()) return result
        val json = runCatching { JSONObject(ext) }.getOrNull() ?: return result
        return extractHeaders(json)
    }

    private fun parsePlayJson(body: String): Triple<String, Int, HashMap<String, String>>? {
        val root = JSONObject(body)
        val data = root.optJSONObject("data") ?: root
        var url = data.optString("url", root.optString("url", ""))
        if (url.startsWith("//")) url = "http:$url"
        if (url.startsWith("video://")) url = url.substring(8)
        url = ConfigDefaults.checkReplaceProxy(url)
        if (!url.startsWith("http") && !url.startsWith("data:")) return null
        val parse = if (data.optInt("parse", root.optInt("parse", 0)) == 1) 1 else 0
        val headers = extractHeaders(root)
        headers.putAll(extractHeaders(data))
        val ua = data.optString("user-agent", root.optString("user-agent", "")).trim()
        if (ua.isNotEmpty()) headers["User-Agent"] = ua
        val referer = data.optString("referer", root.optString("referer", "")).trim()
        if (referer.isNotEmpty()) headers["Referer"] = referer
        return Triple(url, parse, headers)
    }

    private fun encodeUrl(url: String): String = try {
        URLEncoder.encode(url, "UTF-8")
    } catch (th: Throwable) {
        url
    }

    private companion object {

        private const val TAG = "DesktopPlayback"

        private const val PARSE_FLAG_SUFFIX = "123"

        private const val LOAD_TIMEOUT_MS = 15_000L
    }
}
