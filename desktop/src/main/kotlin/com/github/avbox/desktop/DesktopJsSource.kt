package com.github.avbox.desktop

import com.github.avbox.osc.bean.SourceBean
import com.github.avbox.osc.sourcedata.ProxyPayload
import com.github.avbox.osc.sourcedata.SpiderHost
import com.github.avbox.osc.util.AppLog
import com.github.catvod.crawler.js.JsSpiderCore
import com.whl.quickjs.wrapper.QuickJsNative

import java.io.Closeable
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

class DesktopJsSource(
    private val modules: DesktopModuleSource,
) : Closeable {

    private val hosts = ConcurrentHashMap<String, SpiderHost>()

    private val rejected = ConcurrentHashMap.newKeySet<String>()

    private val generation = AtomicLong(0)

    private val createLock = Any()

    @Volatile
    private var lastKey: String? = null

    fun generation(): Long = generation.get()

    fun invalidate() {
        generation.incrementAndGet()
        rejected.clear()
        val stale = ArrayList(hosts.values)
        hosts.clear()
        for (host in stale) {
            try {
                host.cancel()
            } catch (th: Throwable) {
                AppLog.e(TAG, "cancel js host failed", th)
            }
            try {
                host.destroy()
            } catch (th: Throwable) {
                AppLog.e(TAG, "destroy js host failed", th)
            }
        }
    }

    fun get(bean: SourceBean): SpiderHost? {
        val api = bean.api?.trim().orEmpty()
        if (!isJsSource(api)) return null
        if (!bean.jar.isNullOrEmpty()) {
            AppLog.i("js source needs jar, unsupported on desktop: ${bean.key}")
            return null
        }
        if (!QuickJsNative.isLoaded()) {
            AppLog.i("quickjs native missing, js source disabled: $api")
            return null
        }
        val siteKey = bean.key
        if (siteKey.isNullOrEmpty()) return null

        val startGeneration = generation.get()
        hosts[siteKey]?.let { host ->
            if (generation.get() == startGeneration) {
                lastKey = siteKey
                return host
            }
            hosts.remove(siteKey)
            destroyQuietly(host)
        }
        if (rejected.contains(siteKey)) return null
        if (needsBytecodeProbe(api) && !QuickJsBytecodeProbe.verify(siteKey, api, bean.ext)) {
            rejected.add(siteKey)
            AppLog.i("js bytecode rejected: $api")
            return null
        }

        synchronized(createLock) {
            hosts[siteKey]?.let { existing ->
                if (generation.get() == startGeneration) {
                    lastKey = siteKey
                    return existing
                }
            }
            if (rejected.contains(siteKey)) return null
            val host = try {
                create(siteKey, api, bean.ext)
            } catch (th: Throwable) {
                AppLog.e(TAG, "js source unavailable: $siteKey", th)
                null
            } ?: return null
            if (generation.get() != startGeneration) {
                destroyQuietly(host)
                return null
            }
            lastKey = siteKey
            hosts[siteKey] = host
            AppLog.i("js source ready: $siteKey")
            return host
        }
    }

    fun verify(api: String, siteKey: String): Boolean {
        val bean = SourceBean().apply {
            key = siteKey
            this.api = api
            type = 3
            searchable = 1
        }
        val host = get(bean) ?: return false
        return runCatching { host.home(false) }.getOrNull() != null
    }

    fun proxyLocal(params: Map<String, String>): ProxyPayload? {
        val key = lastKey ?: hosts.keys.firstOrNull() ?: return null
        val host = hosts[key] ?: return null
        return host.proxyLocal(params)
    }

    override fun close() {
        invalidate()
    }

    private fun create(siteKey: String, api: String, extend: String?): SpiderHost {
        val core = JsSpiderCore(siteKey, api, null)
        core.siteKey = siteKey
        core.init(extend)
        return DesktopJsSpiderHost(core, siteKey)
    }

    private fun needsBytecodeProbe(api: String): Boolean {
        val content = modules.load(api) ?: return false
        return content.startsWith("//bb") || content.startsWith("//DRPY")
    }

    private fun destroyQuietly(host: SpiderHost) {
        try {
            host.destroy()
        } catch (th: Throwable) {
            AppLog.e(TAG, "destroy stale js host failed", th)
        }
    }

    private fun isJsSource(api: String): Boolean = api.endsWith(".js") || api.contains(".js?")

    private companion object {
        private const val TAG = "DesktopJsSource"
    }
}
