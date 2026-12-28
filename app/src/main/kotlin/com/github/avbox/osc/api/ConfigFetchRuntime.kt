package com.github.avbox.osc.api

import com.github.avbox.osc.net.HttpClients
import com.github.avbox.osc.util.AppLog
import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.KVKeys
import com.github.avbox.osc.util.PySourcePack

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.function.Supplier

internal enum class ConfigFetchKind(val key: String) {
    VOD("vod"),
    VOD_REFRESH("refresh"),
    LIVE("live"),
    LIVE_REFRESH("live_refresh"),
}

internal interface ConfigFetchCallback {
    fun success(body: String)

    fun error(error: String?)
}

internal class ConfigFetchRuntime {
    private val configLoadExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    private val activeFetches = ConcurrentHashMap<String, okhttp3.Call>()
    private val vodEpoch = LoadEpoch()
    private val liveEpoch = LoadEpoch()

    fun execute(task: Runnable) {
        configLoadExecutor.execute(task)
    }

    fun currentVodEpoch(): Long = vodEpoch.current()

    fun currentLiveEpoch(): Long = liveEpoch.current()

    fun isVodEpochCurrent(epoch: Long): Boolean = !vodEpoch.isStale(epoch)

    fun isLiveEpochCurrent(epoch: Long): Boolean = !liveEpoch.isStale(epoch)

    fun cancelVodFetches() {
        vodEpoch.next()
        cancelFetch(ConfigFetchKind.VOD)
        cancelFetch(ConfigFetchKind.VOD_REFRESH)
    }

    fun cancelLiveFetches() {
        liveEpoch.next()
        cancelFetch(ConfigFetchKind.LIVE)
        cancelFetch(ConfigFetchKind.LIVE_REFRESH)
    }

    private fun cancelFetch(kind: ConfigFetchKind) {
        val call = activeFetches.remove(kind.key) ?: return
        AppLog.debugI("echo-switch: cancel " + kind.key + " fetch")
        call.cancel()
    }

    fun isStaleVodFetch(apiUrl: String): Boolean = apiUrl != KV.get(KVKeys.API_URL, "")

    fun isStaleLiveFetch(apiUrl: String, epoch: Long): Boolean =
        apiUrl != ApiConfig.effectiveLiveUrl() || !isLiveEpochCurrent(epoch)

    fun <T> guarded(callback: ApiConfig.LoadConfigCallback, messageRes: Int, block: () -> T): T? {
        return try {
            block()
        } catch (th: Throwable) {
            AppLog.e("ApiConfig", th)
            callback.error(ApiConfig.str(messageRes).ifEmpty { th.toString() })
            null
        }
    }

    fun fetchConfigAsync(
        apiUrl: String,
        requestUrl: String,
        configKey: String?,
        kind: ConfigFetchKind,
        callback: ConfigFetchCallback,
    ) {
        configLoadExecutor.execute(Runnable {
            var result = ""
            var error: String? = ""
            var response: okhttp3.Response? = null
            var call: okhttp3.Call? = null
            try {
                val request = okhttp3.Request.Builder()
                        .url(requestUrl)
                        .build()
                var client: okhttp3.OkHttpClient? = HttpClients.defaultClient
                if (client == null) client = com.github.catvod.net.OkHttp.client()
                val configCall = client.newCall(request)
                call = configCall
                activeFetches[kind.key] = configCall
                response = configCall.execute()
                if (!response.isSuccessful) {
                    error = "HTTP " + response.code
                } else if (response.body == null) {
                    error = "empty body"
                } else {
                    result = requireNotNull(ApiConfig.FindResult(response.body.string(), configKey)) { "find result failed" }
                    val packedPy = PySourcePack.packUrl(apiUrl, result)
                    if (packedPy != null) result = packedPy
                    if (apiUrl.startsWith("clan")) {
                        result = ConfigParser.clanContentFix(ConfigParser.clanToAddress(apiUrl, Supplier { ApiConfig.localFileBase() }), result)
                    }
                    result = ConfigParser.fixContentPath(apiUrl, result, Supplier { ApiConfig.localFileBase() })
                }
            } catch (th: Throwable) {
                error = th.message
                if (error.isNullOrEmpty()) error = th.toString()
            } finally {
                val finishedCall = call
                if (finishedCall != null) activeFetches.remove(kind.key, finishedCall)
                if (response != null) SpiderLoader.closeQuietly(response.body)
            }
            val finalResult = result
            val finalError = error
            if (finalError.isNullOrEmpty()) {
                callback.success(finalResult)
            } else {
                callback.error(finalError)
            }
        })
    }
}
