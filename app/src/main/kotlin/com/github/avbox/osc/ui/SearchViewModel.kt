package com.github.avbox.osc.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.catvod.crawler.JsLoader
import com.github.avbox.osc.api.ApiConfig
import com.github.avbox.osc.api.SearchDiscoveryApi
import com.github.avbox.osc.api.TmdbPoster
import com.github.avbox.osc.bean.AbsXml
import com.github.avbox.osc.bean.Movie
import com.github.avbox.osc.bean.TmdbPosterCache
import com.github.avbox.osc.net.SearchSettings
import com.github.avbox.osc.sourcedata.SourceQueries
import com.github.avbox.osc.ui.page.SearchResultState
import com.github.avbox.osc.ui.page.SearchSourceResult
import com.github.avbox.osc.util.KVKeys
import com.github.avbox.osc.util.HistoryHelper
import com.github.avbox.osc.data.settings.SearchSettingsStore
import com.github.avbox.osc.data.settings.UiSettingsStore
import com.github.avbox.osc.util.SearchLayout
import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.AppLog
import com.github.avbox.osc.util.UserAgentPool
import com.github.avbox.osc.api.SearchSourcesState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import com.github.avbox.osc.data.AppGraph
import com.github.avbox.osc.ui.components.toVodInfo

class SearchViewModel(initialTitle: String? = null) : ViewModel(), TmdbPosterCache {

    override fun tmdbCachedPoster(name: String?, year: Int, altName: String?): String? =
        TmdbPoster.cachedPoster(name, year, altName)

    private val _results = MutableStateFlow<List<SearchSourceResult>>(emptyList())
    val results = _results.asStateFlow()
    private val _running = MutableStateFlow(false)
    val running = _running.asStateFlow()
    private val _searchedTitle = MutableStateFlow("")
    val searchedTitle = _searchedTitle.asStateFlow()
    private val _exactMatch = MutableStateFlow(false)
    val exactMatch = _exactMatch.asStateFlow()
    private val _sitesEmpty = MutableStateFlow(false)
    val sitesEmpty = _sitesEmpty.asStateFlow()

    val resultLayout: StateFlow<SearchLayout> = SearchSettingsStore.state
        .map { it.resultLayout }
        .stateIn(viewModelScope, SharingStarted.Eagerly, SearchSettingsStore.current.resultLayout)

    fun setResultLayout(layout: SearchLayout) = SearchSettingsStore.setResultLayout(layout)

    val incognito: StateFlow<Boolean> = UiSettingsStore.state
        .map { it.incognito }
        .stateIn(viewModelScope, SharingStarted.Eagerly, UiSettingsStore.current.incognito)

    val landscapePoster: StateFlow<Boolean> = UiSettingsStore.state
        .map { it.landscapePoster }
        .stateIn(viewModelScope, SharingStarted.Eagerly, UiSettingsStore.current.landscapePoster)

    private val _hotSearch = MutableStateFlow<List<String>>(emptyList())
    val hotSearch = _hotSearch.asStateFlow()

    private val _suggest = MutableStateFlow<List<String>>(emptyList())
    val suggest = _suggest.asStateFlow()

    private val _searchHistory = MutableStateFlow<List<String>>(readSearchHistory())
    val searchHistory: StateFlow<List<String>> = _searchHistory.asStateFlow()

    fun clearSearchHistory() {
        HistoryHelper.clearSearchHistory()
        _searchHistory.value = readSearchHistory()
    }

    fun removeSearchHistory(keyword: String) {
        HistoryHelper.removeSearchHistory(keyword)
        _searchHistory.value = readSearchHistory()
    }

    private fun readSearchHistory(): List<String> = KV.get(KVKeys.SEARCH_HISTORY, ArrayList())

    suspend fun isVideoCollected(video: Movie.Video): Boolean = withContext(Dispatchers.IO) {
        AppGraph.collectRepository.isVodCollect(video.sourceKey, video.id)
    }

    fun toggleVideoCollect(video: Movie.Video, toCollect: Boolean) {
        scope.launch(Dispatchers.IO) {
            if (toCollect) {
                AppGraph.collectRepository.insertVodCollect(video.sourceKey, toVodInfo(video))
            } else {
                AppGraph.collectRepository.deleteVodCollect(video.sourceKey, toVodInfo(video))
            }
        }
    }

    private var suggestJob: Job? = null

    private var token = 0
    private var arriveSeq = 0
    private var semaphorePermits = SearchSettingsStore.current.searchThreads
    private var semaphore = Semaphore(semaphorePermits)
    private val pendingSources = java.util.concurrent.ConcurrentHashMap<String, kotlinx.coroutines.CompletableDeferred<Unit>>()
    private val scope = viewModelScope
    private val searchCaller = SourceQueries.create()

    companion object {
        private val SEARCH_SEQ = java.util.concurrent.atomic.AtomicInteger(0)

        private const val SEARCH_TIMEOUT_MS = 30_000L
    }

    init {
        scope.launch {
            searchCaller.searchResult.flow.collect { onSearchResult(it) }
        }
        fetchHotSearch()
        SearchSourcesState.refresh()
        val initial = initialTitle?.trim().orEmpty()
        if (initial.isNotEmpty()) {
            search(initial)
        }
    }

    override fun onCleared() {
        try {
            searchCaller.cancelSearch()
        } catch (ignored: Throwable) {
            AppLog.d("SearchViewModel", "cancel search requests failed")
        }
    }

    private fun fetchHotSearch() {
        scope.launch { _hotSearch.value = SearchDiscoveryApi.hotSearch(UserAgentPool.random()) }
    }

    fun fetchSuggest(text: String) {
        suggestJob?.cancel()
        suggestJob = scope.launch { _suggest.value = SearchDiscoveryApi.suggest(text) }
    }

    fun clearSuggest() {
        suggestJob?.cancel()
        _suggest.value = emptyList()
    }

    private fun cancelInFlight() {
        try {
            JsLoader.stopAll()
        } catch (ignored: Throwable) {
            AppLog.d("SearchViewModel", "JsLoader.stopAll failed")
        }
        try {
            searchCaller.cancelSearch()
        } catch (ignored: Throwable) {
            AppLog.d("SearchViewModel", "cancel search requests failed")
        }
        for (entry in pendingSources) {
            entry.value.complete(Unit)
        }
        pendingSources.clear()
    }

    fun reset() {
        token = SEARCH_SEQ.incrementAndGet()
        cancelInFlight()
        clearSuggest()
        _results.value = emptyList()
        _running.value = false
        _searchedTitle.value = ""
        _exactMatch.value = false
        _sitesEmpty.value = false
    }

    fun search(title: String) {
        val t = title.trim()
        if (t.isEmpty()) return
        val configured = SearchSettingsStore.current.searchThreads
        if (configured != semaphorePermits) {
            semaphorePermits = configured
            semaphore = Semaphore(configured)
        }
        token = SEARCH_SEQ.incrementAndGet()
        val myToken = token
        val tokenStr = myToken.toString()
        _searchedTitle.value = t
        _exactMatch.value = SearchSettingsStore.current.exactMatch
        HistoryHelper.setSearchHistory(t, UiSettingsStore.current.incognito)
        _searchHistory.value = readSearchHistory()
        clearSuggest()
        cancelInFlight()
        val home = ApiConfig.get().homeSourceBean()
        val picked = SearchSourcesState.state.value.pickedKeys
        val sources = ApiConfig.get().getSourceBeanList()
            .filter { it.isSearchable() && picked.contains(it.key) }
            .sortedBy { it.key != home.key }
        arriveSeq = 0
        _results.value = sources.map { SearchSourceResult(it.key.orEmpty(), it.name.orEmpty(), SearchResultState.Pending, emptyList()) }
        _sitesEmpty.value = sources.isEmpty()
        if (sources.isEmpty()) {
            _running.value = false
            return
        }
        _running.value = true
        scope.launch {
            coroutineScope {
                sources.map { bean ->
                    async {
                        semaphore.withPermit {
                            if (myToken != token) return@async
                            val done = kotlinx.coroutines.CompletableDeferred<Unit>()
                            pendingSources[bean.key.orEmpty()] = done
                            try {
                                withTimeoutOrNull(SEARCH_TIMEOUT_MS) {
                                    searchCaller.getSearch(bean.key, t, tokenStr)
                                    done.await()
                                }
                            } finally {
                                pendingSources.remove(bean.key, done)
                            }
                        }
                    }
                }.awaitAll()
            }
            if (myToken == token) _running.value = false
        }
    }

    private fun onSearchResult(data: AbsXml?) {
        val data = data ?: return
        val myToken = token
        if (data.searchToken != myToken.toString()) return
        val sourceKey = data.sourceKey ?: return
        if (_results.value.none { it.sourceKey == sourceKey }) return
        pendingSources.remove(sourceKey)?.complete(Unit)
        val videos = data.movie?.videoList.orEmpty()
            .filter { !_exactMatch.value || SearchSettings.isExactMatch(it.name, _searchedTitle.value) }
            .sortedByDescending { it.name?.trim() == _searchedTitle.value }
        updateResult(sourceKey, videos)
    }

    private fun updateResult(sourceKey: String, videos: List<Movie.Video>) {
        _results.value = _results.value.map {
            if (it.sourceKey == sourceKey) {
                SearchSourceResult(sourceKey, it.sourceName, SearchResultState.Done, videos, ++arriveSeq)
            } else {
                it
            }
        }
    }
}
