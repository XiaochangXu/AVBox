package com.github.avbox.osc.sourcedata

import com.github.avbox.osc.bean.AbsSortXml
import com.github.avbox.osc.bean.SourceBean
import java.util.LinkedHashMap
import java.util.concurrent.ConcurrentHashMap

object SourceRuntimeState {

    @JvmField
    val sortCache: MutableMap<String, AbsSortXml?> =
        object : LinkedHashMap<String, AbsSortXml?>(5, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, AbsSortXml?>): Boolean {
                return size > 5
            }
        }

    @JvmField
    val extendCache: ConcurrentHashMap<String, String> = ConcurrentHashMap()

    @JvmField
    val detailCache: DetailMemoryCache = DetailMemoryCache()

    @Volatile
    private var timeoutProvider: ((SourceBean) -> Int?)? = null

    @JvmStatic
    fun installTimeoutProvider(provider: ((SourceBean) -> Int?)?) {
        timeoutProvider = provider
    }

    @JvmStatic
    fun timeoutSeconds(bean: SourceBean): Int = timeoutProvider?.invoke(bean) ?: bean.playTimeoutSeconds()

    @JvmStatic
    fun clearRuntimeCache() {
        synchronized(sortCache) {
            sortCache.clear()
        }
        extendCache.clear()
        detailCache.clear()
    }
}
