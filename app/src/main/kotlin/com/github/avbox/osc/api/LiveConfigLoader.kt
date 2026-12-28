package com.github.avbox.osc.api

import com.github.avbox.osc.R
import com.github.avbox.osc.data.PlaybackPorts
import com.github.avbox.osc.io.FileUtils
import com.github.avbox.osc.util.AppLog

import java.util.function.Supplier

import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

internal class LiveConfigLoader(
    private val runtime: ConfigFetchRuntime,
    private val cache: ConfigCache,
    private val committer: ConfigCommitter,
    private val switcher: ConfigSourceSwitcher,
) {

    suspend fun loadLiveConfig(useCache: Boolean): String? = suspendCancellableCoroutine { cont ->
        val epoch = runtime.currentLiveEpoch()
        runtime.execute(Runnable {
            runLoadLiveConfig(useCache, object : ApiConfig.LoadConfigCallback {
                override fun success() {
                    cont.resume(null)
                }

                override fun error(msg: String?) {
                    cont.resume(msg)
                }
            }, epoch)
        })
    }

    fun parseLiveContent(apiUrl: String, content: String): Boolean {
        return parseLiveContentInternal(apiUrl, content, null, keepIfEmpty = false, epoch = null)
    }

    private fun parseLiveContentInternal(
        apiUrl: String,
        content: String,
        loadedUrl: String?,
        keepIfEmpty: Boolean,
        epoch: Long?,
    ): Boolean {
        val groupIndex = ApiConfig.liveGroupIndex
        val parsed = ConfigParser.parseLiveContent(content, groupIndex) { index ->
            ApiConfig.str(R.string.live_source_index_name, index)
        }
        return committer.applyLiveParseResult(
            parsed = parsed,
            apiUrlForLog = apiUrl,
            loadedUrl = loadedUrl,
            keepIfEmpty = keepIfEmpty,
            expectedUrl = if (loadedUrl != null) apiUrl else null,
            expectedEpoch = epoch,
        )
    }

    private fun runLoadLiveConfig(useCache: Boolean, callback: ApiConfig.LoadConfigCallback, epoch: Long) {
        if (!runtime.isLiveEpochCurrent(epoch)) {
            callback.error("stale")
            return
        }
        val apiUrl = runtime.guarded(callback, R.string.toast_live_config_parse_failed) { ApiConfig.effectiveLiveUrl() } ?: return
        if (apiUrl.isEmpty()) {
            AppLog.e("echo-live-config-fail url=empty")
            callback.error("-1")
            return
        }
        val resolvedLive = runtime.guarded(callback, R.string.toast_live_config_parse_failed) {
            ConfigParser.configUrl(apiUrl, Supplier { ApiConfig.localFileBase() })
        } ?: return
        val liveApiConfigUrl = resolvedLive.url
        val liveConfigKey = resolvedLive.key
        val liveCacheFile = runtime.guarded(callback, R.string.toast_live_config_parse_failed) { cache.file(apiUrl) } ?: return
        AppLog.i("echo-load live config " + apiUrl)
        if (useCache && liveCacheFile.exists() && LocalConfigSource.isRemote(apiUrl)) {
            try {
                val json = cache.read(liveCacheFile)
                if (switcher.switchLiveApiCollectionIfNeeded(apiUrl, json)) {
                    runLoadLiveConfig(false, callback, epoch)
                    return
                }
                switcher.clearLiveApiLinesIfUnmatched(apiUrl)
                if (parseLiveContentInternal(apiUrl, json, apiUrl, keepIfEmpty = true, epoch = epoch)) {
                    callback.success()
                    return
                }
            } catch (th: Throwable) {
                AppLog.e("ApiConfig", th)
            }
            if (runtime.isStaleLiveFetch(apiUrl, epoch)) {
                callback.error("stale")
                return
            }
        }
        runtime.fetchConfigAsync(apiUrl, liveApiConfigUrl, liveConfigKey, ConfigFetchKind.LIVE, object : ConfigFetchCallback {
            override fun success(body: String) {
                if (runtime.isStaleLiveFetch(apiUrl, epoch)) {
                    AppLog.debugI("echo-live-fetch: drop stale")
                    callback.error("stale")
                    return
                }
                try {
                    if (switcher.switchLiveApiCollectionIfNeeded(apiUrl, body)) {
                        FileUtils.saveCache(liveCacheFile, body)
                        runLoadLiveConfig(false, callback, epoch)
                        return
                    }
                    switcher.clearLiveApiLinesIfUnmatched(apiUrl)
                    if (!parseLiveContentInternal(apiUrl, body, apiUrl, keepIfEmpty = true, epoch = epoch)) {
                        AppLog.e("echo-live-config-empty-or-stale url=$apiUrl")
                        callback.error(if (runtime.isStaleLiveFetch(apiUrl, epoch)) "stale" else ApiConfig.str(R.string.toast_live_config_parse_failed))
                        return
                    }
                    try {
                        FileUtils.saveCache(liveCacheFile, body)
                    } catch (ignored: Throwable) {
                    }
                    callback.success()
                } catch (th: Throwable) {
                    AppLog.e("ApiConfig", th)
                    callback.error(ApiConfig.str(R.string.toast_live_config_parse_failed))
                }
            }

            override fun error(error: String?) {
                if (runtime.isStaleLiveFetch(apiUrl, epoch)) {
                    AppLog.debugI("echo-live-fetch: drop stale error callback")
                    callback.error("stale")
                    return
                }
                if (LocalConfigSource.isUnreadable(apiUrl)) {
                    callback.error(ApiConfig.str(R.string.toast_local_source_unreadable))
                    return
                }
                if (LocalConfigSource.isMissing(apiUrl)) {
                    callback.error(ApiConfig.str(R.string.toast_local_source_missing))
                    return
                }
                if (liveCacheFile.exists()) {
                    try {
                        val json = cache.read(liveCacheFile)
                        if (switcher.switchLiveApiCollectionIfNeeded(apiUrl, json)) {
                            runLoadLiveConfig(false, callback, epoch)
                            return
                        }
                        switcher.clearLiveApiLinesIfUnmatched(apiUrl)
                        if (parseLiveContentInternal(apiUrl, json, apiUrl, keepIfEmpty = true, epoch = epoch)) {
                            callback.success()
                            return
                        }
                    } catch (th: Throwable) {
                        AppLog.e("ApiConfig", th)
                    }
                }
                AppLog.e("echo-live-config-fail url=$apiUrl err=$error")
                callback.error(ApiConfig.str(R.string.toast_live_config_fetch_failed))
            }
        })
    }

    fun refreshLiveIfChanged() {
        val epoch = runtime.currentLiveEpoch()
        runtime.execute(Runnable {
            try {
                if (!runtime.isLiveEpochCurrent(epoch)) return@Runnable
                val liveApiUrl = ApiConfig.effectiveLiveUrl()
                if (ApiConfig.isLiveFollowVod() || !LocalConfigSource.isRemote(liveApiUrl)) {
                    AppLog.debugI("echo-live-refresh: skip follow-vod-or-local")
                    return@Runnable
                }
                val liveCacheFile = cache.fileOrNull(liveApiUrl) ?: return@Runnable
                val previous = if (liveCacheFile.exists()) cache.read(liveCacheFile) else ""
                val resolved = ConfigParser.configUrl(liveApiUrl, Supplier { ApiConfig.localFileBase() })
                runtime.fetchConfigAsync(liveApiUrl, resolved.url, resolved.key, ConfigFetchKind.LIVE_REFRESH, object : ConfigFetchCallback {
                    override fun success(body: String) {
                        try {
                            if (runtime.isStaleLiveFetch(liveApiUrl, epoch)) {
                                AppLog.debugI("echo-live-refresh: drop stale")
                                return
                            }
                            if (switcher.switchLiveApiCollectionIfNeeded(liveApiUrl, body)) {
                                FileUtils.saveCache(liveCacheFile, body)
                                return
                            }
                            if (ConfigContentDiff.isSame(body, previous)) {
                                AppLog.debugI("echo-live-refresh: unchanged")
                                return
                            }
                            FileUtils.saveCache(liveCacheFile, body)
                            if (PlaybackPorts.ports?.hasAttachedPage() == true) {
                                AppLog.debugI("echo-live-refresh: deferred, page attached")
                                return
                            }
                            val applied = try {
                                parseLiveContentInternal(liveApiUrl, body, liveApiUrl, keepIfEmpty = true, epoch = epoch)
                            } catch (th: Throwable) {
                                AppLog.e("ApiConfig", th)
                                false
                            }
                            if (!applied) {
                                AppLog.debugI("echo-live-refresh: parse failed or empty, restore old cache")
                                if (previous.isNotEmpty()) FileUtils.saveCache(liveCacheFile, previous) else liveCacheFile.delete()
                                return
                            }
                            AppLog.debugI("echo-live-refresh: changed " + previous.length + "->" + body.length)
                        } catch (th: Throwable) {
                            AppLog.e("ApiConfig", th)
                        }
                    }

                    override fun error(error: String?) {
                        AppLog.debugI("echo-live-refresh: failed " + error)
                    }
                })
            } catch (th: Throwable) {
                AppLog.debugI("echo-live-refresh: error " + th.message)
            }
        })
    }
}
