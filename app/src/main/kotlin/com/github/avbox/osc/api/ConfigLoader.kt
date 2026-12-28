package com.github.avbox.osc.api

import com.github.avbox.osc.bean.LiveChannelGroup
import com.google.gson.JsonArray

class ConfigLoader(private val owner: ApiConfig) {
    private val runtime = ConfigFetchRuntime()
    private val cache = ConfigCache()
    private val committer = ConfigCommitter(owner, runtime)
    private val switcher = ConfigSourceSwitcher(owner)
    private val vodLoader = VodConfigLoader(runtime, cache, committer, switcher)
    private val liveLoader = LiveConfigLoader(runtime, cache, committer, switcher)

    suspend fun loadConfig(useCache: Boolean): String? = vodLoader.loadConfig(useCache)

    fun cancelVodFetches() {
        runtime.cancelVodFetches()
    }

    fun cancelLiveFetches() {
        runtime.cancelLiveFetches()
    }

    internal fun isVodFetchEpochCurrent(epoch: Long): Boolean = runtime.isVodEpochCurrent(epoch)

    internal fun isLiveFetchEpochCurrent(epoch: Long): Boolean = runtime.isLiveEpochCurrent(epoch)

    internal fun parseVodConfig(apiUrl: String, jsonStr: String, expectedEpoch: Long? = null): Boolean {
        return vodLoader.parseVodConfig(apiUrl, jsonStr, expectedEpoch)
    }

    fun loadDefaultConfig() {
        vodLoader.loadDefaultConfig()
    }

    fun refreshIfChanged(onChanged: (String, String) -> Unit) {
        vodLoader.refreshIfChanged(onChanged)
    }

    fun refreshLiveIfChanged() {
        liveLoader.refreshLiveIfChanged()
    }

    fun applyRefreshed(apiUrl: String, body: String) {
        vodLoader.applyRefreshed(apiUrl, body)
    }

    fun restoreCache(apiUrl: String, body: String) {
        vodLoader.restoreCache(apiUrl, body)
    }

    suspend fun loadLiveConfig(useCache: Boolean): String? = liveLoader.loadLiveConfig(useCache)

    internal fun parseLiveContent(apiUrl: String, content: String): Boolean {
        return liveLoader.parseLiveContent(apiUrl, content)
    }

    internal fun applyVodParseResult(apiUrl: String, parsed: ConfigParser.VodParseResult, expectedEpoch: Long? = null): Boolean {
        return committer.applyVodParseResult(apiUrl, parsed, expectedEpoch)
    }

    internal fun applyLiveParseResult(
        parsed: ConfigParser.LiveParseResult,
        apiUrlForLog: String,
        loadedUrl: String?,
        keepIfEmpty: Boolean,
        expectedUrl: String? = null,
        expectedEpoch: Long? = null,
    ): Boolean {
        return committer.applyLiveParseResult(parsed, apiUrlForLog, loadedUrl, keepIfEmpty, expectedUrl, expectedEpoch)
    }

    internal fun clearVodConfig() {
        committer.clearVodConfig()
    }

    internal fun invalidateVodConfig() {
        committer.invalidateVodConfig()
    }

    internal fun invalidateLiveConfig() {
        committer.invalidateLiveConfig()
    }

    internal fun clearLiveConfigResult() {
        committer.clearLiveConfigResult()
    }

    internal fun refreshLiveApiHistoryItems() {
        committer.refreshLiveApiHistoryItems()
    }

    internal fun applyLineSideEffectsLocked(
        updateLineKv: Boolean,
        epgUrl: String,
        liveWebHeader: Map<String, String>?,
        connectTimeoutIndex: Int?,
        spiderSpec: ConfigParser.LiveSpiderSpec?,
        candidateGroups: List<LiveChannelGroup>,
        resetCurrentSpider: Boolean,
    ): List<LiveChannelGroup> {
        return committer.applyLineSideEffectsLocked(
            updateLineKv = updateLineKv,
            epgUrl = epgUrl,
            liveWebHeader = liveWebHeader,
            connectTimeoutIndex = connectTimeoutIndex,
            spiderSpec = spiderSpec,
            candidateGroups = candidateGroups,
            resetCurrentSpider = resetCurrentSpider,
        )
    }

    internal fun writeStringKvIfDifferent(key: String, value: String) {
        committer.writeStringKvIfDifferent(key, value)
    }

    internal fun replaceLiveGroupListStore(value: JsonArray) {
        committer.replaceLiveGroupListStore(value)
    }
}
