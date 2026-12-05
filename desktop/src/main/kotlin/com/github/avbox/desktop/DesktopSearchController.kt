package com.github.avbox.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.github.avbox.osc.api.SearchDiscoveryApi
import com.github.avbox.osc.api.TmdbPoster
import com.github.avbox.osc.bean.AbsXml
import com.github.avbox.osc.bean.SourceBean
import com.github.avbox.osc.bean.TmdbPosterCache
import com.github.avbox.osc.sourcedata.SourceQueries
import com.github.avbox.osc.ui.page.SearchResultState
import com.github.avbox.osc.ui.page.SearchSourceResult
import com.github.avbox.osc.data.settings.SearchSettingsStore
import com.github.avbox.osc.data.settings.UiSettingsStore
import com.github.avbox.osc.util.HistoryHelper
import com.github.avbox.osc.util.AppLog
import com.github.avbox.osc.util.KV
import com.github.avbox.osc.net.SearchSettings
import com.github.avbox.osc.util.KVKeys
import com.github.avbox.osc.util.SearchLayout
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.ArrayList

internal class DesktopSearchController(
    private val queries: SourceQueries,
    private val scope: CoroutineScope,
    private val sourcesProvider: () -> List<SourceBean> = { DesktopConfigStore.current().sources },
    private val pickedProvider: () -> Set<String> = { DesktopConfigStore.searchKeys() },
    private val homeKeyProvider: () -> String? = { DesktopConfigStore.current().homeSourceBean()?.key },
) : TmdbPosterCache {

    override fun tmdbCachedPoster(name: String?, year: Int, altName: String?): String? =
        TmdbPoster.cachedPoster(name, year, altName)

    var query by mutableStateOf("")

    var running by mutableStateOf(false)
        private set

    var searchedTitle by mutableStateOf("")
        private set

    var results by mutableStateOf<List<SearchSourceResult>>(emptyList())
        private set

    var history by mutableStateOf<List<String>>(emptyList())
        private set

    var sitesEmpty by mutableStateOf(false)
        private set

    var exactMatch by mutableStateOf(false)
        private set

    var hotSearch by mutableStateOf<List<String>>(emptyList())
        private set

    var suggest by mutableStateOf<List<String>>(emptyList())
        private set

    var resultLayout by mutableStateOf(SearchSettingsStore.current.resultLayout)
        private set

    var selectedSource by mutableStateOf<String?>(null)
        private set

    private var generation = 0

    private var suggestJob: Job? = null

    private var arriveSeq = 0

    private val pendingSources = ArrayDeque<SourceBean>()

    private val inFlightSources = HashMap<String, Long>()

    private var searchKeyword = ""

    private var searchToken = ""

    private var pumpJob: Job? = null

    private var started = false

    private var timeoutJob: Job? = null

    fun start() {
        if (started) return
        started = true
        history = readHistory()
        scope.launch {
            queries.searchResult.flow.collect { data -> onResult(data) }
        }
        scope.launch { hotSearch = SearchDiscoveryApi.hotSearch() }
    }

    fun reset() {
        generation++
        timeoutJob?.cancel()
        timeoutJob = null
        pumpJob?.cancel()
        pumpJob = null
        pendingSources.clear()
        inFlightSources.clear()
        clearSuggest()
        queries.cancelSearch()
        query = ""
        searchedTitle = ""
        exactMatch = false
        sitesEmpty = false
        running = false
        results = emptyList()
        selectedSource = null
    }

    fun selectLayout(layout: SearchLayout) {
        resultLayout = layout
        SearchSettingsStore.setResultLayout(layout)
        selectedSource = null
    }

    fun selectSource(key: String?) {
        selectedSource = key
    }

    fun fetchSuggest(text: String) {
        suggestJob?.cancel()
        if (text.isBlank()) {
            suggest = emptyList()
            return
        }
        suggestJob = scope.launch { suggest = SearchDiscoveryApi.suggest(text) }
    }

    fun clearSuggest() {
        suggestJob?.cancel()
        suggest = emptyList()
    }

    fun search(title: String) {
        val keyword = title.trim()
        if (keyword.isEmpty()) return
        query = keyword
        selectedSource = null
        generation++
        val token = generation.toString()
        searchedTitle = keyword
        exactMatch = DesktopConfigStore.exactMatch()
        HistoryHelper.setSearchHistory(keyword, UiSettingsStore.current.incognito)
        history = readHistory()
        clearSuggest()
        queries.cancelSearch()
        val picked = pickedProvider()
        val homeKey = homeKeyProvider()
        val sources = sourcesProvider()
            .filter { it.isSearchable() && picked.contains(it.key) }
            .filter { DesktopSourceSupport.unsupportedLabel(it) == null }
            .sortedBy { it.key != homeKey }
        arriveSeq = 0
        results = sources.map {
            SearchSourceResult(it.key.orEmpty(), it.name.orEmpty(), SearchResultState.Pending, emptyList())
        }
        AppLog.i("echo--search-start: keyword=$keyword sources=" + sources.size + " picked=" + picked.size)
        sitesEmpty = sources.isEmpty()
        running = sources.isNotEmpty()
        timeoutJob?.cancel()
        timeoutJob = null
        pumpJob?.cancel()
        pumpJob = null
        pendingSources.clear()
        inFlightSources.clear()
        if (sources.isEmpty()) return
        pendingSources.addAll(sources)
        searchKeyword = keyword
        searchToken = token
        pumpJob = scope.launch {
            while (isActive && (pendingSources.isNotEmpty() || inFlightSources.isNotEmpty())) {
                pumpSearch()
                delay(SEARCH_PUMP_MS)
            }
        }
        timeoutJob = scope.launch {
            delay(SEARCH_TIMEOUT_MS)
            if (generation.toString() != token) return@launch
            pendingSources.clear()
            inFlightSources.clear()
            pumpJob?.cancel()
            pumpJob = null
            results = results.map {
                if (it.state == SearchResultState.Pending) {
                    it.copy(state = SearchResultState.Done, arrivedAt = ++arriveSeq)
                } else {
                    it
                }
            }
            AppLog.i("echo--search-timeout: pending=" + results.count { it.videos.isEmpty() } + "/" + results.size)
            running = false
        }
    }

    private fun pumpSearch() {
        releaseExpiredSlots()
        val limit = SearchSettingsStore.current.searchThreads.coerceAtLeast(1)
        while (inFlightSources.size < limit) {
            val bean = pendingSources.removeFirstOrNull() ?: return
            val key = bean.key.orEmpty()
            inFlightSources[key] = System.nanoTime()
            queries.getSearch(bean.key, searchKeyword, searchToken)
        }
    }

    private fun releaseExpiredSlots() {
        val now = System.nanoTime()
        inFlightSources.entries
            .filter { now - it.value > SLOT_TIMEOUT_NS }
            .map { it.key }
            .forEach { inFlightSources.remove(it) }
    }

    fun clearHistory() {
        HistoryHelper.clearSearchHistory()
        history = readHistory()
    }

    fun removeHistory(keyword: String) {
        HistoryHelper.removeSearchHistory(keyword)
        history = readHistory()
    }

    private fun onResult(data: AbsXml?) {
        val token = data?.searchToken ?: return
        if (token != generation.toString()) return
        val sourceKey = data.sourceKey ?: return
        inFlightSources.remove(sourceKey)
        val index = results.indexOfFirst { it.sourceKey == sourceKey }
        if (index < 0) return
        val videos = data.movie?.videoList.orEmpty()
            .filter { !exactMatch || SearchSettings.isExactMatch(it.name, searchedTitle) }
            .sortedByDescending { it.name?.trim() == searchedTitle }
        results = results.toMutableList().also { list ->
            val old = list[index]
            list[index] = SearchSourceResult(
                sourceKey = sourceKey,
                sourceName = old.sourceName,
                state = SearchResultState.Done,
                videos = videos,
                arrivedAt = ++arriveSeq,
            )
        }
        AppLog.i("echo--search-hit: src=" + data.sourceKey + " name=" + results[index].sourceName + " videos=" + videos.size)
        if (results.none { it.state == SearchResultState.Pending }) {
            running = false
            timeoutJob?.cancel()
            timeoutJob = null
        }
    }

    private fun readHistory(): List<String> = KV.get(KVKeys.SEARCH_HISTORY, ArrayList<String>())

    private companion object {
        private const val SEARCH_TIMEOUT_MS = 35_000L
        private const val SEARCH_PUMP_MS = 400L
        private const val SLOT_TIMEOUT_MS = 12_000L
        private const val SLOT_TIMEOUT_NS = SLOT_TIMEOUT_MS * 1_000_000L
    }
}
