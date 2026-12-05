package com.github.avbox.desktop

import com.github.avbox.desktop.node.DesktopNodeSource
import com.github.avbox.osc.bean.SourceBean
import com.github.avbox.osc.net.StreamProxy
import com.github.avbox.osc.sourcedata.ProxyPayload
import com.github.avbox.osc.sourcedata.SpiderHost
import com.github.avbox.osc.util.AppLog
import com.github.avbox.osc.util.ConfigDefaults
import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.KVKeys

import java.net.URLDecoder

class DesktopSpiderRouter(
    private val py: DesktopPySource?,
    private val node: DesktopNodeSource?,
    private val js: DesktopJsSource? = null,
) {

    @Volatile
    private var lastApi: String = ""

    fun spider(bean: SourceBean): SpiderHost? {
        val api = bean.api?.trim().orEmpty()
        val kind = DesktopSourceSupport.spiderKind(api)
        val host = when (kind) {
            DesktopSpiderKind.Py -> py?.get(bean)
            DesktopSpiderKind.Node -> node?.get(bean) ?: js?.get(bean)
            DesktopSpiderKind.None -> null
        }
        when {
            host != null -> lastApi = api
            kind == DesktopSpiderKind.Py && py == null ->
                AppLog.e(TAG, "CPython runtime missing for api: " + api.take(96), null)
            kind == DesktopSpiderKind.Node && node == null && js == null ->
                AppLog.e(TAG, "node/js runtime missing for api: " + api.take(96), null)
            else -> AppLog.i("$TAG unsupported source api: " + api.take(96))
        }
        return host
    }

    fun reset() {
        lastApi = ""
    }

    fun proxyLocal(params: MutableMap<String, String>): ProxyPayload? {
        val action = params["do"]
        if (action == ACTION_JS) return js?.proxyLocal(params)
        if (action == ACTION_PY) return py?.proxyLocal(params)
        if (KV.get(KVKeys.PLAYER_IS_LIVE, false)) return py?.proxyLocal(params)
        val api = resolveApi(params)
        return when (DesktopSourceSupport.spiderKind(api)) {
            DesktopSpiderKind.Py -> py?.proxyLocal(params)
            DesktopSpiderKind.Node ->
                node?.proxyLocal(params) ?: js?.proxyLocal(params) ?: proxyDirect(params)
            DesktopSpiderKind.None -> proxyDirect(params)
        }
    }

    private fun proxyDirect(params: MutableMap<String, String>): ProxyPayload? {
        try {
            val raw = params["url"] ?: return null
            val url = URLDecoder.decode(raw, "UTF-8")
            if (!url.startsWith("http://") && !url.startsWith("https://")) return null
            if (!ConfigDefaults.isVideoFormat(url)) return null
            if (!url.contains(".m3u8")) return null
            params["url"] = url
            params["go"] = "live"
            params["type"] = "m3u8"
            return proxyPayloadOf(StreamProxy.itv(params))
        } catch (th: Throwable) {
            AppLog.e(TAG, "proxy direct fallback failed", th)
            return null
        }
    }

    private fun resolveApi(params: Map<String, String>): String {
        val config = DesktopConfigStore.current()
        val siteKey = params["siteKey"]
        if (!siteKey.isNullOrEmpty()) {
            val api = config.source(siteKey)?.api?.trim().orEmpty()
            if (api.isNotEmpty()) return api
        }
        if (lastApi.isNotEmpty()) return lastApi
        return config.homeSourceBean()?.api?.trim().orEmpty()
    }

    private companion object {
        private const val TAG = "DesktopSpiderRouter"

        private const val ACTION_JS = "js"

        private const val ACTION_PY = "py"
    }
}
