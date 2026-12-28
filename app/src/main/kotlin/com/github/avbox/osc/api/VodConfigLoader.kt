package com.github.avbox.osc.api

import com.github.avbox.osc.R
import com.github.avbox.osc.io.FileUtils
import com.github.avbox.osc.util.AdBlocker
import com.github.avbox.osc.util.AppLog
import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.KVKeys

import java.util.function.Supplier

import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

internal class VodConfigLoader(
    private val runtime: ConfigFetchRuntime,
    private val cache: ConfigCache,
    private val committer: ConfigCommitter,
    private val switcher: ConfigSourceSwitcher,
) {

    suspend fun loadConfig(useCache: Boolean): String? = suspendCancellableCoroutine { cont ->
        val epoch = runtime.currentVodEpoch()
        runtime.execute(Runnable {
            runLoadConfig(useCache, object : ApiConfig.LoadConfigCallback {
                override fun success() {
                    cont.resume(null)
                }

                override fun error(msg: String?) {
                    cont.resume(msg)
                }
            }, epoch)
        })
    }

    private fun runLoadConfig(useCache: Boolean, callback: ApiConfig.LoadConfigCallback, epoch: Long) {
        if (!runtime.isVodEpochCurrent(epoch)) {
            callback.error("stale")
            return
        }
        val apiUrl = runtime.guarded(callback, R.string.toast_config_parse_failed) { KV.get(KVKeys.API_URL, "") } ?: return
        if (apiUrl.isEmpty()) {
            callback.error("-1")
            return
        }
        val cacheFile = runtime.guarded(callback, R.string.toast_config_parse_failed) { cache.file(apiUrl) } ?: return
        if (useCache && cacheFile.exists() && LocalConfigSource.isRemote(apiUrl)) {
            try {
                val json = cache.read(cacheFile)
                if (switcher.switchApiCollectionIfNeeded(apiUrl, json)) {
                    runLoadConfig(false, callback, epoch)
                    return
                }
                switcher.clearApiLinesIfUnmatched(apiUrl)
                if (parseVodConfig(apiUrl, json, epoch)) {
                    callback.success()
                    return
                }
                callback.error("stale")
                return
            } catch (th: Throwable) {
                AppLog.e("ApiConfig", th)
            }
        }
        val resolved = runtime.guarded(callback, R.string.toast_config_parse_failed) {
            ConfigParser.configUrl(apiUrl, Supplier { ApiConfig.localFileBase() })
        } ?: return
        val configUrl = resolved.url
        val configKey = resolved.key

        runtime.fetchConfigAsync(apiUrl, configUrl, configKey, ConfigFetchKind.VOD, object : ConfigFetchCallback {
            override fun success(body: String) {
                if (runtime.isStaleVodFetch(apiUrl) || !runtime.isVodEpochCurrent(epoch)) {
                    AppLog.debugI("echo-switch: drop stale config fetch")
                    callback.error("stale")
                    return
                }
                try {
                    if (switcher.switchApiCollectionIfNeeded(apiUrl, body)) {
                        FileUtils.saveCache(cacheFile, body)
                        runLoadConfig(false, callback, epoch)
                        return
                    }
                    switcher.clearApiLinesIfUnmatched(apiUrl)
                    if (!parseVodConfig(apiUrl, body, epoch)) {
                        callback.error("stale")
                        return
                    }
                    FileUtils.saveCache(cacheFile, body)
                    callback.success()
                } catch (th: Throwable) {
                    AppLog.e("ApiConfig", th)
                    callback.error(ApiConfig.str(R.string.toast_config_parse_failed))
                }
            }

            override fun error(error: String?) {
                if (runtime.isStaleVodFetch(apiUrl) || !runtime.isVodEpochCurrent(epoch)) {
                    AppLog.debugI("echo-switch: drop stale config fetch")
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
                if (cacheFile.exists()) {
                    try {
                        val json = cache.read(cacheFile)
                        if (switcher.switchApiCollectionIfNeeded(apiUrl, json)) {
                            runLoadConfig(false, callback, epoch)
                            return
                        }
                        switcher.clearApiLinesIfUnmatched(apiUrl)
                        if (parseVodConfig(apiUrl, json, epoch)) {
                            callback.success()
                            return
                        }
                    } catch (th: Throwable) {
                        AppLog.e("ApiConfig", th)
                    }
                }
                callback.error(ApiConfig.str(R.string.toast_config_fetch_failed, error))
            }
        })
    }

    fun parseVodConfig(apiUrl: String, jsonStr: String, expectedEpoch: Long? = null): Boolean {
        if (apiUrl != KV.get(KVKeys.API_URL, "")) {
            AppLog.debugI("echo-switch: drop stale config")
            return false
        }
        if (expectedEpoch != null && !runtime.isVodEpochCurrent(expectedEpoch)) return false
        val includeLive = ApiConfig.isLiveFollowVod() || apiUrl == KV.get(KVKeys.LIVE_API_URL, "")
        val groupIndex = ApiConfig.liveGroupIndex
        val parsed = ConfigParser.parseVodConfig(jsonStr, includeLive, groupIndex)
        AppLog.i("echo-apiurl:" + apiUrl)
        return committer.applyVodParseResult(apiUrl, parsed, expectedEpoch)
    }

    fun loadDefaultConfig() {
        val adHosts = ConfigParser.parseDefaultAdHosts(FileUtils.asOpen("default_config.json"))
        if (AdBlocker.isEmpty()) {
            for (host in adHosts) {
                if (host.isNotEmpty()) AdBlocker.addAdHost(host)
            }
        }
        AppLog.i("echo-default-config-----------load")
    }

    fun refreshIfChanged(onChanged: (String, String) -> Unit) {
        val epoch = runtime.currentVodEpoch()
        runtime.execute(Runnable {
            try {
                if (!runtime.isVodEpochCurrent(epoch)) return@Runnable
                val apiUrl = KV.get(KVKeys.API_URL, "")
                if (!LocalConfigSource.isRemote(apiUrl)) {
                    AppLog.debugI("echo-config-refresh: skip local")
                    return@Runnable
                }
                val cacheFile = cache.fileOrNull(apiUrl) ?: return@Runnable
                val previous = if (cacheFile.exists()) cache.read(cacheFile) else ""
                val resolved = ConfigParser.configUrl(apiUrl, Supplier { ApiConfig.localFileBase() })
                runtime.fetchConfigAsync(apiUrl, resolved.url, resolved.key, ConfigFetchKind.VOD_REFRESH, object : ConfigFetchCallback {
                    override fun success(body: String) {
                        if (runtime.isStaleVodFetch(apiUrl) || !runtime.isVodEpochCurrent(epoch)) {
                            AppLog.debugI("echo-config-refresh: drop stale")
                            return
                        }
                        if (ConfigContentDiff.isSame(body, previous)) {
                            AppLog.debugI("echo-config-refresh: unchanged")
                            return
                        }
                        AppLog.debugI("echo-config-refresh: changed " + previous.length + "->" + body.length)
                        FileUtils.saveCache(cacheFile, body)
                        onChanged(body, previous)
                    }

                    override fun error(error: String?) {
                        AppLog.debugI("echo-config-refresh: failed " + error)
                    }
                })
            } catch (th: Throwable) {
                AppLog.debugI("echo-config-refresh: error " + th.message)
            }
        })
    }

    fun applyRefreshed(apiUrl: String, body: String) {
        switcher.clearApiLinesIfUnmatched(apiUrl)
        parseVodConfig(apiUrl, body)
    }

    fun restoreCache(apiUrl: String, body: String) {
        cache.restore(apiUrl, body)
    }
}
