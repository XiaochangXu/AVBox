package com.github.avbox.osc.api

import com.github.avbox.osc.bean.LiveChannelGroup
import com.github.avbox.osc.bean.LiveSettingGroup
import com.github.avbox.osc.data.settings.LiveSettingsStore
import com.github.avbox.osc.net.HttpClients
import com.github.avbox.osc.util.AppLog
import com.github.avbox.osc.util.HistoryHelper
import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.KVKeys
import com.github.avbox.osc.util.VideoParseRuler
import com.google.gson.JsonArray

import java.util.HashMap

internal class ConfigCommitter(
    private val owner: ApiConfig,
    private val runtime: ConfigFetchRuntime,
) {

    fun applyVodParseResult(apiUrl: String, parsed: ConfigParser.VodParseResult, expectedEpoch: Long? = null): Boolean {
        synchronized(owner.stateLock) {
            if (expectedEpoch != null && !runtime.isVodEpochCurrent(expectedEpoch)) {
                AppLog.debugI("echo-switch: drop stale config epoch")
                return false
            }
            if (apiUrl != KV.get(KVKeys.API_URL, "")) {
                AppLog.debugI("echo-switch: drop stale config")
                return false
            }
            val current = owner.currentSnapshot()
            val home = ConfigParser.selectHomeSource(parsed.sources, KV.get(KVKeys.HOME_API, ""))
            val defaultSelection = ConfigParser.selectDefaultParse(parsed.parseBeans, KV.get(KVKeys.DEFAULT_PARSE, ""))
            val parseBeans = defaultSelection.first
            val defaultParse = defaultSelection.second

            owner.clearVodRuntimeLocked()
            owner.spiderLoader.jarCache = parsed.jarCache

            val embedded = parsed.embeddedLive
            val nextLiveGroups: List<LiveChannelGroup>
            val nextLiveHosts: Map<String, String>
            val nextLiveSettingGroups: List<LiveSettingGroup>
            if (embedded != null) {
                embedded.livesGroupList?.let { replaceLiveGroupListStore(it) }
                nextLiveGroups = applyLineSideEffectsLocked(
                    updateLineKv = embedded.updateLineKv,
                    epgUrl = embedded.epgUrl,
                    liveWebHeader = embedded.liveWebHeader,
                    connectTimeoutIndex = embedded.connectTimeoutIndex,
                    spiderSpec = embedded.spiderSpec,
                    candidateGroups = embedded.liveGroups,
                    resetCurrentSpider = true,
                )
                nextLiveHosts = embedded.liveHosts
                nextLiveSettingGroups = LiveSettingGroups.build(embedded.liveSettingItems5, owner.liveConfigEntries())
            } else {
                nextLiveGroups = current.liveGroups
                nextLiveHosts = current.liveHosts
                nextLiveSettingGroups = current.liveSettingGroups
            }

            if (home != null) writeStringKvIfDifferent(KVKeys.HOME_API, home.key.orEmpty())
            if (defaultParse != null) writeStringKvIfDifferent(KVKeys.DEFAULT_PARSE, defaultParse.name.orEmpty())

            owner.publishSnapshot(
                ConfigSnapshot(
                    sources = parsed.sources,
                    homeSource = home,
                    defaultParse = defaultParse,
                    parseBeans = parseBeans,
                    vipParseFlags = parsed.vipParseFlags,
                    danmaku = parsed.danmaku,
                    spider = parsed.spider,
                    vodHosts = parsed.vodHosts,
                    liveHosts = nextLiveHosts,
                    liveGroups = nextLiveGroups,
                    liveSettingGroups = nextLiveSettingGroups,
                    loadedLiveConfigUrl = current.loadedLiveConfigUrl,
                ),
            )
            HttpClients.refreshHosts()
            VideoParseRuler.clearRule()
            try {
                HttpClients.setProxyList(parsed.proxyRules)
            } catch (th: Throwable) {
                AppLog.e("ApiConfig", th)
            }
            try {
                ConfigApplier.applyHostRules(parsed.sourceJson)
            } catch (th: Throwable) {
                AppLog.e("ApiConfig", th)
            }
            try {
                ConfigApplier.applyDoh(parsed.sourceJson)
            } catch (th: Throwable) {
                AppLog.e("ApiConfig", th)
            }
            AppLog.i("echo-api-config-----------load")
            try {
                ConfigApplier.applyAds(parsed.sourceJson)
            } catch (th: Throwable) {
                AppLog.e("ApiConfig", th)
            }
            return true
        }
    }

    fun applyLiveParseResult(
        parsed: ConfigParser.LiveParseResult,
        apiUrlForLog: String,
        loadedUrl: String?,
        keepIfEmpty: Boolean,
        expectedUrl: String? = null,
        expectedEpoch: Long? = null,
    ): Boolean {
        synchronized(owner.stateLock) {
            if (expectedUrl != null && expectedUrl != ApiConfig.effectiveLiveUrl()) {
                AppLog.debugI("echo-live-switch: drop stale config")
                return false
            }
            if (expectedEpoch != null && !runtime.isLiveEpochCurrent(expectedEpoch)) {
                AppLog.debugI("echo-live-switch: drop stale epoch")
                return false
            }
            if (keepIfEmpty && parsed.liveGroups.isEmpty()) return false
            parsed.liveSpider?.let { owner.spiderLoader.liveSpider = it }
            parsed.livesGroupList?.let { replaceLiveGroupListStore(it) }
            val groups = applyLineSideEffectsLocked(
                updateLineKv = parsed.updateLineKv,
                epgUrl = parsed.epgUrl,
                liveWebHeader = parsed.liveWebHeader,
                connectTimeoutIndex = parsed.connectTimeoutIndex,
                spiderSpec = parsed.spiderSpec,
                candidateGroups = parsed.liveGroups,
                resetCurrentSpider = true,
            )
            val hasResult = groups.isNotEmpty()
            val current = owner.currentSnapshot()
            owner.publishSnapshot(
                current.copy(
                    liveGroups = groups,
                    liveHosts = parsed.liveHosts,
                    liveSettingGroups = LiveSettingGroups.build(parsed.liveSettingItems5, owner.liveConfigEntries()),
                    loadedLiveConfigUrl = if (loadedUrl != null && hasResult) loadedUrl else current.loadedLiveConfigUrl,
                ),
            )
            HttpClients.refreshHosts()
            if (parsed.isText) {
                AppLog.i("echo-live-text-config-----------load:" + apiUrlForLog)
            } else {
                AppLog.i("echo-api-live-config-----------load")
            }
            return hasResult
        }
    }

    fun clearVodConfig() {
        val followLive = ApiConfig.isLiveFollowVod()
        owner.cancelPendingLoads()
        synchronized(owner.stateLock) {
            owner.clearVodRuntimeLocked()
            if (followLive) {
                owner.spiderLoader.liveSpider = ""
                replaceLiveGroupListStore(JsonArray())
            }
            writeStringKvIfDifferent(KVKeys.API_URL, "")
            writeStringKvIfDifferent(KVKeys.HOME_API, "")
            HistoryHelper.clearApiLineList()
            if (followLive) {
                writeStringKvIfDifferent(KVKeys.LIVE_API_URL, "")
                HistoryHelper.clearLiveApiLineList()
            }
            owner.publishSnapshot(owner.currentSnapshot().cleared(followLive))
            HttpClients.refreshHosts()
        }
    }

    fun invalidateVodConfig() {
        synchronized(owner.stateLock) {
            val followLive = ApiConfig.isLiveFollowVod()
            owner.clearVodRuntimeLocked()
            if (followLive) {
                owner.spiderLoader.liveSpider = ""
                replaceLiveGroupListStore(JsonArray())
            }
            owner.publishSnapshot(owner.currentSnapshot().cleared(followLive))
            HttpClients.refreshHosts()
        }
    }

    fun invalidateLiveConfig() {
        runtime.cancelLiveFetches()
        synchronized(owner.stateLock) {
            val current = owner.currentSnapshot()
            if (current.liveGroups.isEmpty() && current.loadedLiveConfigUrl.isEmpty()) return
            owner.publishSnapshot(current.copy(liveGroups = emptyList(), loadedLiveConfigUrl = ""))
        }
    }

    fun clearLiveConfigResult() {
        synchronized(owner.stateLock) {
            owner.spiderLoader.liveSpider = ""
            owner.spiderLoader.resetCurrentLiveSpider()
            replaceLiveGroupListStore(JsonArray())
            val current = owner.currentSnapshot()
            owner.publishSnapshot(
                current.copy(
                    liveGroups = emptyList(),
                    liveSettingGroups = LiveSettingGroups.build(emptyList(), owner.liveConfigEntries()),
                    loadedLiveConfigUrl = "",
                ),
            )
        }
    }

    fun refreshLiveApiHistoryItems() {
        synchronized(owner.stateLock) {
            val current = owner.currentSnapshot()
            if (current.liveSettingGroups.size < 7) return
            val nextGroups = LiveSettingGroups.replaceItems(
                current.liveSettingGroups,
                6,
                LiveSettingGroups.buildHistoryItems(owner.liveConfigEntries()),
            )
            owner.publishSnapshot(current.copy(liveSettingGroups = nextGroups))
        }
    }

    fun applyLineSideEffectsLocked(
        updateLineKv: Boolean,
        epgUrl: String,
        liveWebHeader: Map<String, String>?,
        connectTimeoutIndex: Int?,
        spiderSpec: ConfigParser.LiveSpiderSpec?,
        candidateGroups: List<LiveChannelGroup>,
        resetCurrentSpider: Boolean,
    ): List<LiveChannelGroup> {
        if (resetCurrentSpider) owner.spiderLoader.resetCurrentLiveSpider()
        if (spiderSpec != null) {
            try {
                owner.spiderLoader.loadLiveSpider(spiderSpec.api, spiderSpec.jarUrl, spiderSpec.ext)
            } catch (th: Throwable) {
                AppLog.e("ApiConfig", th)
                if (updateLineKv) {
                    writeStringKvIfDifferent(KVKeys.EPG_URL, "")
                    writeLiveHeaderKv(null)
                }
                return emptyList()
            }
        }
        if (connectTimeoutIndex != null && LiveSettingsStore.current.connectTimeoutIndex != connectTimeoutIndex) {
            LiveSettingsStore.setConnectTimeoutIndex(connectTimeoutIndex)
        }
        if (updateLineKv) {
            writeStringKvIfDifferent(KVKeys.EPG_URL, epgUrl)
            writeLiveHeaderKv(liveWebHeader)
        }
        return candidateGroups
    }

    fun writeStringKvIfDifferent(key: String, value: String) {
        if (KV.get<String>(key) != value) KV.put(key, value)
    }

    fun replaceLiveGroupListStore(value: JsonArray) {
        val current = LiveSettingsStore.current.groupList
        if (current != value) {
            LiveSettingsStore.replaceGroupList(value.deepCopy())
        }
    }

    private fun writeLiveHeaderKv(header: Map<String, String>?) {
        if (header == null) {
            if (KV.contains(KVKeys.LIVE_WEB_HEADER)) KV.delete(KVKeys.LIVE_WEB_HEADER)
            return
        }
        val current = KV.get<HashMap<String, String>>(KVKeys.LIVE_WEB_HEADER)
        if (current != header) KV.put(KVKeys.LIVE_WEB_HEADER, HashMap(header))
    }
}
