package com.github.avbox.osc.api

import android.util.Base64

import com.github.catvod.crawler.Spider
import com.github.avbox.osc.R
import com.github.avbox.osc.bean.LiveChannelGroup
import com.github.avbox.osc.bean.LiveSettingGroup
import com.github.avbox.osc.bean.ParseBean
import com.github.avbox.osc.bean.SourceBean
import com.github.avbox.osc.data.settings.LiveSettingsStore
import com.github.avbox.osc.net.HttpClients
import com.github.avbox.osc.net.SearchHelper
import com.github.avbox.osc.util.AES
import com.github.avbox.osc.util.KVKeys
import com.github.avbox.osc.util.HistoryHelper
import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.AppLog
import com.github.avbox.osc.util.LanguageManager
import com.github.avbox.osc.util.LocalAddress
import com.github.avbox.osc.util.RegexUtils
import com.github.avbox.osc.util.AppContextHolder
import com.google.gson.JsonArray
import com.google.gson.JsonObject

import org.json.JSONObject

import java.nio.charset.Charset
import java.util.ArrayList
import java.util.HashMap
import java.util.LinkedHashMap
import java.util.Locale

class ApiConfig private constructor() {
    internal val stateLock = Any()

    @Volatile
    private var state: ConfigSnapshot = ConfigSnapshot()

    private val emptyHome = SourceBean()
    internal val spiderLoader = SpiderLoader()
    private val proxyEntry = ProxyEntry(this, spiderLoader)
    private val warmQueue = WarmQueue(this, spiderLoader)
    private val configLoader = ConfigLoader(this)

    val liveSettingGroupList: List<LiveSettingGroup>
        get() = state.liveSettingGroups

    init {
        clearLoader()
        configLoader.replaceLiveGroupListStore(JsonArray())
        configLoader.loadDefaultConfig()
        HttpClients.hostsProvider = { myHost() }
        SearchHelper.liveSourcesProvider = { getSourceBeanList() }
    }

    internal fun currentSnapshot(): ConfigSnapshot = state

    internal fun publishSnapshot(next: ConfigSnapshot) {
        state = next
    }

    suspend fun loadConfig(useCache: Boolean): String? {
        return configLoader.loadConfig(useCache)
    }

    suspend fun loadLiveConfig(useCache: Boolean): String? {
        return configLoader.loadLiveConfig(useCache)
    }

    fun refreshConfigIfChanged(onChanged: (String, String) -> Unit) {
        configLoader.refreshIfChanged(onChanged)
    }

    fun refreshLiveConfigIfChanged() {
        configLoader.refreshLiveIfChanged()
    }

    fun applyRefreshedConfig(apiUrl: String, body: String) {
        configLoader.applyRefreshed(apiUrl, body)
    }

    fun restoreConfigCache(apiUrl: String, body: String) {
        configLoader.restoreCache(apiUrl, body)
    }

    fun hasLiveConfigResult(): Boolean {
        return state.liveGroups.isNotEmpty()
    }

    fun invalidateLiveConfig() {
        configLoader.invalidateLiveConfig()
    }

    suspend fun loadJar(useCache: Boolean, spider: String?): String? {
        return spiderLoader.loadJar(useCache, requireNotNull(spider) { "spider url missing" })
    }

    fun clearLiveConfigResult() {
        configLoader.clearLiveConfigResult()
    }

    fun cancelPendingLoads() {
        configLoader.cancelVodFetches()
        configLoader.cancelLiveFetches()
        spiderLoader.invalidateJarLoads()
    }

    fun clearVodConfig() {
        configLoader.clearVodConfig()
    }

    fun clearLiveConfig() {
        configLoader.writeStringKvIfDifferent(KVKeys.LIVE_API_URL, "")
        HistoryHelper.clearLiveApiLineList()
        clearLiveHosts()
        invalidateLiveConfig()
    }

    fun clearLiveHosts() {
        synchronized(stateLock) {
            if (state.liveHosts.isNotEmpty()) {
                state = state.copy(liveHosts = emptyMap())
            }
            HttpClients.refreshHosts()
        }
    }

    fun invalidateVodConfig() {
        configLoader.invalidateVodConfig()
    }

    fun parseJson(apiUrl: String, jsonStr: String) {
        configLoader.parseVodConfig(apiUrl, jsonStr)
    }

    internal fun applyVodParseResult(apiUrl: String, parsed: ConfigParser.VodParseResult, expectedEpoch: Long? = null): Boolean {
        return configLoader.applyVodParseResult(apiUrl, parsed, expectedEpoch)
    }

    fun parseLiveConfigContent(apiUrl: String, content: String) {
        configLoader.parseLiveContent(apiUrl, content)
    }

    internal fun applyLiveParseResult(
        parsed: ConfigParser.LiveParseResult,
        apiUrlForLog: String,
        loadedUrl: String?,
        keepIfEmpty: Boolean,
        expectedUrl: String? = null,
        expectedEpoch: Long? = null,
    ): Boolean {
        return configLoader.applyLiveParseResult(parsed, apiUrlForLog, loadedUrl, keepIfEmpty, expectedUrl, expectedEpoch)
    }

    internal fun clearVodRuntimeLocked() {
        warmQueue.bumpGeneration()
        spiderLoader.clearSpiderCache()
        proxyEntry.setCurrentPlaySourceKey("")
    }

    fun refreshLiveApiHistoryItems() {
        configLoader.refreshLiveApiHistoryItems()
    }

    fun isLiveApiLineMode(): Boolean {
        return HistoryHelper.isLiveApiLineUrl(KV.get(KVKeys.LIVE_API_URL, ""))
    }

    fun liveConfigEntries(): ArrayList<String> {
        return if (HistoryHelper.isLiveApiLineUrl(KV.get(KVKeys.LIVE_API_URL, ""))) {
            HistoryHelper.liveApiLines()
        } else {
            KV.get(KVKeys.LIVE_API_HISTORY, ArrayList())
        }
    }

    fun liveConfigUrls(): ArrayList<String> {
        val urls = ArrayList<String>()
        for (entry in liveConfigEntries()) {
            val url = HistoryHelper.apiLineUrl(entry)
            if (url.isNotEmpty()) urls.add(url)
        }
        return urls
    }

    fun liveApiHistoryUrl(position: Int): String {
        val urls = liveConfigUrls()
        val index = position - 1
        if (index < 0 || index >= urls.size) return ""
        return urls[index]
    }

    fun loadLives(livesArray: JsonArray) {
        val groups = ConfigParser.parseLiveChannels(livesArray) { index ->
            str(R.string.live_source_index_name, index)
        }
        synchronized(stateLock) {
            state = state.copy(liveGroups = groups)
        }
    }

    fun loadLiveApi(livesOBJ: JsonObject) {
        AppLog.i("echo-loadLiveApi")
        val line = ConfigParser.parseLiveLine(livesOBJ)
        synchronized(stateLock) {
            val groups = configLoader.applyLineSideEffectsLocked(
                updateLineKv = line.updateLineKv,
                epgUrl = line.epgUrl,
                liveWebHeader = line.liveWebHeader,
                connectTimeoutIndex = line.connectTimeoutIndex,
                spiderSpec = line.spiderSpec,
                candidateGroups = line.groups,
                resetCurrentSpider = true,
            )
            state = state.copy(liveGroups = groups)
        }
    }

    fun setLiveJar(liveJar: String) {
        spiderLoader.setLiveJar(liveJar)
    }

    fun getSpider(): String? {
        return state.spider
    }

    fun getDanmaku(): String {
        return state.danmaku
    }

    fun getCSP(sourceBean: SourceBean): Spider {
        return spiderLoader.getCSP(sourceBean)
    }

    fun warmSearchSpiders() {
        val current = state
        warmQueue.warmSearchSpiders(ArrayList(current.sources.values), current.homeSource ?: emptyHome)
    }

    fun getPyCSP(url: String): Spider {
        return spiderLoader.getPyCSP(url)
    }

    fun getJsCSP(url: String): Spider {
        return spiderLoader.getJsCSP(url)
    }

    fun getLiveCSP(url: String): Spider {
        return spiderLoader.getLiveCSP(url)
    }

    fun searchDanmuUi(name: String, episode: String, longClick: Boolean) {
        spiderLoader.searchDanmuUi(name, episode, longClick)
    }

    fun hasDanmuSearchUi(): Boolean {
        return spiderLoader.hasDanmuSearchUi()
    }

    val liveConnectTimeoutSeconds: Int
        get() = (LiveSettingsStore.current.connectTimeoutIndex + 1) * 5

    fun proxyLocal(param: MutableMap<String, String>): Array<Any?>? {
        return proxyEntry.proxyLocal(param)
    }

    fun setCurrentPlaySourceKey(sourceKey: String?) {
        proxyEntry.setCurrentPlaySourceKey(sourceKey)
    }

    fun jsonExt(key: String, jxs: LinkedHashMap<String, String>, url: String): JSONObject? {
        return spiderLoader.jsonExt(key, jxs, url)
    }

    fun jsonExtMix(flag: String, key: String, name: String, jxs: LinkedHashMap<String, HashMap<String, String>>, url: String): JSONObject? {
        return spiderLoader.jsonExtMix(flag, key, name, jxs, url)
    }

    interface LoadConfigCallback {
        fun success()

        fun error(msg: String?)

    }

    internal var defaultParseBean: ParseBean?
        get() = state.defaultParse
        set(value) {
            synchronized(stateLock) {
                if (state.defaultParse !== value) state = state.copy(defaultParse = value)
            }
        }

    var parseBeanList: MutableList<ParseBean>
        get() = state.parseBeans
        set(value) {
            synchronized(stateLock) {
                if (state.parseBeans !== value) state = state.copy(parseBeans = value)
            }
        }

    internal var vipParseFlags: MutableList<String>?
        get() = state.vipParseFlags
        set(value) {
            synchronized(stateLock) {
                val next = value ?: emptyList()
                if (state.vipParseFlags !== next) state = state.copy(vipParseFlags = next)
            }
        }

    var loadedLiveConfigUrl: String
        get() = state.loadedLiveConfigUrl
        set(value) {
            synchronized(stateLock) {
                if (state.loadedLiveConfigUrl != value) state = state.copy(loadedLiveConfigUrl = value)
            }
        }

    fun getSource(key: String?): SourceBean? {
        if (key == null) return null
        val current = state
        val found = current.sources[key]
        if (found != null) return found
        if ("push_agent" == key) {
            val sourceBean = SourceBean()
            sourceBean.key = "push_agent"
            sourceBean.name = str(R.string.source_push_agent)
            sourceBean.type = -1
            return sourceBean
        }
        return null
    }

    fun setSourceBean(sourceBean: SourceBean) {
        synchronized(stateLock) {
            configLoader.writeStringKvIfDifferent(KVKeys.HOME_API, sourceBean.key.orEmpty())
            if (state.homeSource !== sourceBean) state = state.copy(homeSource = sourceBean)
        }
    }

    fun setDefaultParse(parseBean: ParseBean) {
        synchronized(stateLock) {
            val marked = ConfigParser.markDefaultParse(state.parseBeans, parseBean)
            val selected = marked.second ?: return
            configLoader.writeStringKvIfDifferent(KVKeys.DEFAULT_PARSE, selected.name.orEmpty())
            state = state.copy(parseBeans = marked.first, defaultParse = selected)
        }
    }

    fun getSourceBeanList(): List<SourceBean> {
        return ArrayList(state.sources.values)
    }

    fun switchSourceBeanList(): List<SourceBean> {
        val current = state
        val filteredList = ArrayList<SourceBean>()
        val homeKey = (current.homeSource ?: emptyHome).key
        for (bean in current.sources.values) {
            if (bean.isHidden() && bean.key != homeKey) continue
            filteredList.add(bean)
        }
        return filteredList
    }

    fun homeSourceBean(): SourceBean {
        return state.homeSource ?: emptyHome
    }

    val channelGroupList: List<LiveChannelGroup>
        get() = state.liveGroups

    fun myHost(): MutableMap<String, String> {
        val current = state
        val merged = HashMap<String, String>()
        merged.putAll(current.liveHosts)
        merged.putAll(current.vodHosts)
        return merged
    }

    fun clearJarLoader() {
        spiderLoader.clearJarLoader()
    }

    fun clearLiveChannelGroups() {
        synchronized(stateLock) {
            if (state.liveGroups.isNotEmpty()) state = state.copy(liveGroups = emptyList())
        }
    }

    fun clearLoader() {
        spiderLoader.clearLoader()
    }

    fun clearSpiderCache() {
        spiderLoader.clearSpiderCache()
    }

    companion object {
        @Volatile
        private var instance: ApiConfig? = null

        @JvmStatic
        fun get(): ApiConfig {
            if (instance == null) {
                synchronized(ApiConfig::class.java) {
                    if (instance == null) {
                        instance = ApiConfig()
                    }
                }
            }
            return requireNotNull(instance) { "api config instance missing" }
        }

        @JvmStatic
        fun FindResult(json: String, configKey: String?): String? {
            var out: String? = json
            var content = json
            try {
                if (AES.isJson(content)) return content
                val pattern = RegexUtils.getPattern("[A-Za-z0-9]{8}\\*\\*")
                val matcher = pattern.matcher(content)
                if (matcher.find()) {
                    content = content.substring(content.indexOf(matcher.group()) + 10)
                    content = String(Base64.decode(content, Base64.DEFAULT), Charset.defaultCharset())
                }
                content = content.trim { it <= ' ' }
                if (content.startsWith("2423")) {
                    content = content.replace(Regex("\\s+"), "")
                    val data = content.substring(content.indexOf("2324") + 4, content.length - 26)
                    content = String(AES.toBytes(content), Charset.defaultCharset()).lowercase(Locale.getDefault())
                    val key = AES.rightPadding(content.substring(content.indexOf("\$#") + 2, content.indexOf("#\$")), "0", 16)
                    val iv = AES.rightPadding(content.substring(content.length - 13), "0", 16)
                    out = AES.CBC(data, key, iv)
                } else if (configKey != null && !AES.isJson(content)) {
                    out = AES.ECB(content, configKey)
                } else {
                    out = content
                }
            } catch (e: Exception) {
                AppLog.e("ApiConfig", e)
            }
            return out
        }

        @JvmStatic
        fun localFileBase(): String {
            return LocalAddress.get()
        }

        @JvmStatic
        fun effectiveLiveUrl(): String {
            val liveApiUrl = KV.get(KVKeys.LIVE_API_URL, "")
            return if (liveApiUrl.isEmpty()) KV.get(KVKeys.API_URL, "") else liveApiUrl
        }

        @JvmStatic
        fun isLiveFollowVod(): Boolean {
            val liveApiUrl = KV.get(KVKeys.LIVE_API_URL, "")
            if (liveApiUrl.isEmpty()) {
                return true
            }
            return liveApiUrl == KV.get(KVKeys.API_URL, "")
        }

        @JvmStatic
        fun str(resId: Int, vararg args: Any?): String {
            val app = AppContextHolder.context()
            return if (app == null) "" else LanguageManager.localized(app).getString(resId, *args)
        }

        @JvmStatic
        fun liveGroupIndexKey(): String {
            val liveApiUrl = KV.get(KVKeys.LIVE_API_URL, "")
            if (liveApiUrl.isEmpty()) {
                return KVKeys.LIVE_GROUP_INDEX
            }
            return KVKeys.LIVE_GROUP_INDEX + "_" + liveApiUrl
        }

        @JvmStatic
        var liveGroupIndex: Int
            get() = KV.get(liveGroupIndexKey(), 0)
            set(value) {
                if (KV.get(liveGroupIndexKey(), 0) != value) KV.put(liveGroupIndexKey(), value)
            }
    }
}
