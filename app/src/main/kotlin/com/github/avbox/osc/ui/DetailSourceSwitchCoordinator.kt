package com.github.avbox.osc.ui

import com.github.avbox.osc.bean.AbsXml
import com.github.avbox.osc.bean.Movie
import com.github.avbox.osc.bean.VodInfo
import com.github.avbox.osc.util.EpisodeMatcher
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull

internal data class DetailSearchSource(
    val key: String,
    val name: String,
    val changeable: Boolean,
)

internal interface DetailSourceDirectory {
    fun searchSources(): List<DetailSearchSource>

    fun source(key: String): DetailSearchSource?
}

internal interface DetailSearchGateway {
    val results: Flow<AbsXml?>

    fun getSearch(sourceKey: String, title: String, token: String)

    fun cancelSearch()
}

internal data class DetailSourceContent(
    val vodId: String,
    val sourceKey: String,
    val firstSourceKey: String,
    val vodName: String,
    val vodPicture: String,
    val info: VodInfo?,
    val fullScreen: Boolean,
)

internal data class DetailSourceStash(
    val info: VodInfo,
    val vodId: String,
    val sourceKey: String,
    val firstSourceKey: String,
    val vodName: String,
    val vodPicture: String,
    val wasPlaying: Boolean,
)

internal sealed interface DetailSourceNotice {
    data class CandidateSwitched(val sourceName: String) : DetailSourceNotice

    data class SwitchFailed(val reason: String?) : DetailSourceNotice

    data class SourceMessage(val message: String) : DetailSourceNotice
}

internal interface DetailSourceHost {
    fun content(): DetailSourceContent

    fun loadDetail(vodId: String, sourceKey: String)

    fun loadFallbackCandidate(vodId: String, sourceKey: String)

    fun cancelFallbackRequest()

    fun cancelDetailRetry()

    fun clearDetailRetryTarget()

    fun stopPlaybackForSourceSwitch()

    fun updateCandidateDisplay(name: String?, picture: String?)

    fun restoreStash(stash: DetailSourceStash)

    fun finishRollback(wasPlaying: Boolean)

    fun notify(notice: DetailSourceNotice)

    fun enterEmpty(msg: String? = null)

    fun isPageReady(): Boolean

    fun retryDetailOnce(reason: String): Boolean

    fun restorePreviousTarget(reason: String?): Boolean

    fun logEmptyDetail()

    fun finishWithSourceMessage(msg: String)
}

internal class DetailSourceSwitchCoordinator(
    private val scope: CoroutineScope,
    private val search: DetailSearchGateway,
    private val directory: DetailSourceDirectory,
    private val host: DetailSourceHost,
    private val nextSearchGeneration: () -> Int,
) : DetailLoadSourcePort {

    private val _sourceChips = MutableStateFlow<List<DetailViewModel.SourceChip>>(emptyList())
    val sourceChips = _sourceChips.asStateFlow()
    private val _sourcesSearching = MutableStateFlow(false)
    val sourcesSearching = _sourcesSearching.asStateFlow()

    private var searchJob: Job? = null
    private var searchToken = 0
    private var searchTitle = ""
    private val fallbackCandidates = ArrayList<Movie.Video>()
    private val candidateKeys = HashSet<String>()
    private val triedKeys = HashSet<String>()
    private val usedSourceKeys = HashSet<String>()
    private val semaphore = Semaphore(SOURCE_SEARCH_CONCURRENCY)
    private val pendingSearchDone = ConcurrentHashMap<String, CompletableDeferred<Unit>>()
    private var fallbackKeepCurrentDetail = false
    private var fallbackLoadingCandidate = false
    private var fallbackActive = false
    private var fallbackAutoSwitch = false
    private var fallbackEpisode: VodInfo.VodSeries? = null
    private var fallbackEpisodeIndex = -1
    private var detailTimeoutScheduled = false
    private var detailTimeoutJob: Job? = null
    private var switchSnapshot: DetailSourceStash? = null

    init {
        scope.launch {
            search.results.collect { onSearchResult(it) }
        }
    }

    override fun onLoadStarted(sourceKey: String) {
        usedSourceKeys.add(sourceKey)
    }

    fun cancelInFlightContent() {
        searchJob?.cancel()
        searchJob = null
        search.cancelSearch()
        pendingSearchDone.values.forEach { it.complete(Unit) }
        pendingSearchDone.clear()
        cancelDetailTimeout()
        searchToken = nextSearchGeneration()
    }

    fun resetContentState() {
        switchSnapshot = null
        searchTitle = ""
        _sourcesSearching.value = false
        fallbackEpisode = null
        fallbackEpisodeIndex = -1
        usedSourceKeys.clear()
        host.clearDetailRetryTarget()
        resetEngineState(keepChips = false)
    }

    override fun onDetailUnavailable() {
        if (fallbackActive) {
            fallbackLoadingCandidate = false
            loadNextFallbackCandidate()
            return
        }
        val content = host.content()
        if (content.vodName.isNotEmpty() && !_sourcesSearching.value) startSourceSearch()
        val staleSource = directory.source(content.sourceKey) == null
        if (!(staleSource && startFallbackIfNeeded(auto = true))) {
            if (!rollbackManualSwitch()) host.enterEmpty()
        }
    }

    override fun shouldIgnoreDetailResult(): Boolean = fallbackActive && !fallbackLoadingCandidate

    override fun onCandidateDetailAccepted() {
        val wasFallback = fallbackLoadingCandidate
        if (fallbackLoadingCandidate) {
            fallbackLoadingCandidate = false
            cancelDetailTimeout()
        }
        if (wasFallback) {
            val key = host.content().sourceKey
            host.notify(DetailSourceNotice.CandidateSwitched(directory.source(key)?.name ?: key))
        }
    }

    override fun onDetailSourceError(msg: String?): Boolean {
        if (rollbackManualSwitch(msg)) return true
        if (msg != null) host.notify(DetailSourceNotice.SourceMessage(msg))
        host.enterEmpty(msg)
        return true
    }

    override fun resetForBuiltDetail() {
        resetEngineState(keepChips = true)
    }

    override fun onDetailContentReady(info: VodInfo, hasPlayable: Boolean) {
        if (searchTitle.isEmpty() && !info.name.isNullOrEmpty()) {
            searchTitle = info.name.orEmpty().trim()
            startSourceSearch()
        }
        if (hasPlayable) switchSnapshot = null
    }

    override fun onDetailResultEmpty(msg: String?, sourceError: Boolean) {
        if (fallbackLoadingCandidate) {
            if (host.retryDetailOnce("empty-candidate")) return
            fallbackLoadingCandidate = false
            cancelDetailTimeout()
            loadNextFallbackCandidate()
            return
        }
        if (sourceError) {
            if (rollbackManualSwitch(msg)) return
            if (host.restorePreviousTarget(msg)) return
            resetEngineState(keepChips = false)
            host.finishWithSourceMessage(msg.orEmpty())
            return
        }
        if (host.retryDetailOnce("empty-detail")) return
        if (fallbackActive) {
            fallbackLoadingCandidate = false
            loadNextFallbackCandidate()
        } else {
            host.logEmptyDetail()
            if (!rollbackManualSwitch()) host.enterEmpty()
        }
    }

    fun retrySearchIfNeeded() {
        if (searchTitle.isNotEmpty() && !_sourcesSearching.value) startSourceSearch()
    }

    fun candidateForKey(key: String): Movie.Video? =
        synchronized(fallbackCandidates) { fallbackCandidates.firstOrNull { it.sourceKey == key } }

    fun switchSource(video: Movie.Video) {
        val content = host.content()
        if (content.info != null) {
            if (switchSnapshot == null) {
                switchSnapshot = DetailSourceStash(
                    info = content.info,
                    vodId = content.vodId,
                    sourceKey = content.sourceKey,
                    firstSourceKey = content.firstSourceKey,
                    vodName = content.vodName,
                    vodPicture = content.vodPicture,
                    wasPlaying = content.fullScreen,
                )
            }
            host.stopPlaybackForSourceSwitch()
        }
        captureFallbackEpisode()
        host.clearDetailRetryTarget()
        usedSourceKeys.add(video.sourceKey.orEmpty())
        host.updateCandidateDisplay(video.name, video.pic)
        resetEngineState(keepChips = true)
        host.loadDetail(video.id.orEmpty(), video.sourceKey.orEmpty())
    }

    fun startFallbackAfterLinesExhausted(): Boolean =
        startFallbackIfNeeded(auto = true, fromLinesExhausted = true)

    override fun restoredSelection(info: VodInfo): Pair<String?, Int> {
        val episode = fallbackEpisode
        if (episode == null || fallbackEpisodeIndex < 0 || info.seriesMap == null) {
            return info.playFlag to info.playIndex
        }
        val preferredFlag = info.playFlag
        val preferredList = info.seriesMap?.get(preferredFlag)
        var matched = findMatchingEpisodeIndex(episode, preferredList)
        if (matched >= 0) {
            return preferredFlag to matched
        }
        for (flag in info.seriesFlags.orEmpty()) {
            if (flag.name.isNullOrEmpty() || flag.name == preferredFlag) continue
            matched = findMatchingEpisodeIndex(episode, info.seriesMap?.get(flag.name))
            if (matched >= 0) {
                return flag.name to matched
            }
        }
        if (preferredList != null && preferredList.isNotEmpty()) {
            return preferredFlag to fallbackEpisodeIndex.coerceIn(0, preferredList.size - 1)
        }
        return preferredFlag to info.playIndex
    }

    fun destroy() {
        cancelDetailTimeout()
        host.cancelFallbackRequest()
        search.cancelSearch()
    }

    fun startSourceSearch() {
        val title = searchTitle.ifEmpty { host.content().vodName.trim() }
        if (title.isEmpty()) return
        if (_sourcesSearching.value && searchTitle == title) return
        searchTitle = title
        searchToken = nextSearchGeneration()
        val myToken = searchToken
        val tokenStr = "detail_$myToken"
        val sources = directory.searchSources()
        _sourcesSearching.value = sources.isNotEmpty()
        if (sources.isEmpty()) return
        searchJob = scope.launch {
            withTimeoutOrNull(SOURCE_SEARCH_GLOBAL_TIMEOUT_MS) {
                coroutineScope {
                    sources.map { bean ->
                        async {
                            semaphore.withPermit {
                                val done = CompletableDeferred<Unit>()
                                pendingSearchDone.put(bean.key, done)?.complete(Unit)
                                try {
                                    withTimeoutOrNull(SOURCE_SEARCH_TIMEOUT_MS) {
                                        search.getSearch(bean.key, title, tokenStr)
                                        done.await()
                                    }
                                } finally {
                                    pendingSearchDone.remove(bean.key)
                                }
                            }
                        }
                    }.awaitAll()
                }
            }
            if (tokenStr == currentTokenStr()) {
                _sourcesSearching.value = false
                if (fallbackActive && fallbackAutoSwitch && !fallbackLoadingCandidate) loadNextFallbackCandidate()
            }
        }
    }

    private fun onSearchResult(data: AbsXml?) {
        val info = data ?: return
        if (info.searchToken != currentTokenStr()) return
        pendingSearchDone.remove(info.sourceKey)?.complete(Unit)
        val currentSource = host.content().sourceKey
        val videos = info.movie?.videoList.orEmpty()
        val fresh = videos.filter {
            !it.id.isNullOrEmpty() && it.name?.trim() == searchTitle &&
                !usedSourceKeys.contains(it.sourceKey) &&
                it.sourceKey != currentSource
        }.filter { candidateKeys.add(candidateKey(it)) }
        if (fresh.isNotEmpty()) {
            synchronized(fallbackCandidates) { fallbackCandidates.addAll(fresh) }
            publishSourceChips()
            if (fallbackActive && fallbackAutoSwitch && !fallbackLoadingCandidate) loadNextFallbackCandidate()
        }
    }

    private fun currentTokenStr(): String = "detail_$searchToken"

    private fun publishSourceChips() {
        val currentSource = host.content().sourceKey
        val candidates = synchronized(fallbackCandidates) { fallbackCandidates.toList() }
        _sourceChips.value = candidates
            .filter { !usedSourceKeys.contains(it.sourceKey) && it.sourceKey != currentSource }
            .map { video ->
                val key = video.sourceKey.orEmpty()
                DetailViewModel.SourceChip(key, directory.source(key)?.name ?: key)
            }
            .distinctBy { it.key }
    }

    private fun rollbackManualSwitch(reason: String? = null): Boolean {
        val snapshot = switchSnapshot ?: return false
        if (snapshot.info.seriesMap?.get(snapshot.info.playFlag).isNullOrEmpty()) return false
        switchSnapshot = null
        host.restoreStash(snapshot)
        resetEngineState(keepChips = true)
        host.notify(DetailSourceNotice.SwitchFailed(reason))
        host.finishRollback(snapshot.wasPlaying)
        return true
    }

    private fun startFallbackIfNeeded(auto: Boolean, fromLinesExhausted: Boolean = false): Boolean {
        val content = host.content()
        val currentSource = directory.source(content.sourceKey)
        if (currentSource != null && !currentSource.changeable) return false
        if (fallbackActive) return true
        val title = (if (content.info?.name.isNullOrEmpty()) content.vodName else content.info?.name)
            .orEmpty().trim()
        if (title.isEmpty()) return false
        fallbackKeepCurrentDetail = fromLinesExhausted &&
            content.info != null &&
            !content.info?.seriesMap.isNullOrEmpty()
        captureFallbackEpisode()
        searchTitle = title
        usedSourceKeys.add(content.sourceKey)
        fallbackActive = true
        fallbackAutoSwitch = auto
        triedKeys.add(candidateKey(content.sourceKey, content.vodId))
        loadNextFallbackCandidate()
        return fallbackActive
    }

    private fun loadNextFallbackCandidate() {
        while (true) {
            val video = synchronized(fallbackCandidates) {
                val index = fallbackCandidates.indexOfFirst { isAutoSwitchable(it.sourceKey.orEmpty()) }
                if (index < 0) null else fallbackCandidates.removeAt(index)
            } ?: break
            val cKey = candidateKey(video)
            if (usedSourceKeys.contains(video.sourceKey) || !triedKeys.add(cKey)) continue
            fallbackLoadingCandidate = true
            fallbackActive = true
            fallbackAutoSwitch = true
            usedSourceKeys.add(video.sourceKey.orEmpty())
            host.updateCandidateDisplay(video.name, video.pic)
            publishSourceChips()
            scheduleDetailTimeout()
            host.loadFallbackCandidate(video.id.orEmpty(), video.sourceKey.orEmpty())
            return
        }
        publishSourceChips()
        if (!_sourcesSearching.value) finishFallbackWithoutResult()
    }

    private fun isAutoSwitchable(key: String): Boolean {
        if (key.isEmpty()) return false
        val source = directory.source(key) ?: return false
        return source.changeable
    }

    private fun finishFallbackWithoutResult() {
        val keep = fallbackKeepCurrentDetail
        resetEngineState(keepChips = true)
        if (!keep && rollbackManualSwitch()) return
        if (!keep && !host.isPageReady()) host.enterEmpty()
    }

    private fun scheduleDetailTimeout() {
        if (detailTimeoutScheduled) return
        detailTimeoutScheduled = true
        detailTimeoutJob = scope.launch {
            delay(DETAIL_FALLBACK_DETAIL_TIMEOUT_MS)
            detailTimeoutScheduled = false
            if (fallbackLoadingCandidate) {
                fallbackLoadingCandidate = false
                host.cancelFallbackRequest()
                loadNextFallbackCandidate()
            }
        }
    }

    private fun cancelDetailTimeout() {
        detailTimeoutScheduled = false
        detailTimeoutJob?.cancel()
        detailTimeoutJob = null
        host.cancelDetailRetry()
    }

    private fun captureFallbackEpisode() {
        val info = host.content().info
        fallbackEpisode = null
        fallbackEpisodeIndex = -1
        if (info?.seriesMap == null || info.playFlag.isNullOrEmpty()) return
        val list = info.seriesMap?.get(info.playFlag) ?: return
        if (list.isEmpty()) return
        fallbackEpisodeIndex = info.playIndex.coerceIn(0, list.size - 1)
        fallbackEpisode = list[fallbackEpisodeIndex]
    }

    private fun resetEngineState(keepChips: Boolean) {
        fallbackActive = false
        fallbackAutoSwitch = false
        fallbackKeepCurrentDetail = false
        fallbackLoadingCandidate = false
        detailTimeoutScheduled = false
        cancelDetailTimeout()
        triedKeys.clear()
        if (!keepChips) {
            synchronized(fallbackCandidates) { fallbackCandidates.clear() }
            candidateKeys.clear()
        }
        publishSourceChips()
    }

    private fun candidateKey(video: Movie.Video): String =
        (video.sourceKey ?: "") + "|" + (video.id ?: "")

    private fun candidateKey(key: String, id: String): String = "$key|$id"

    private fun findMatchingEpisodeIndex(
        current: VodInfo.VodSeries?,
        target: List<VodInfo.VodSeries>?,
    ): Int {
        if (target.isNullOrEmpty()) return -1
        if (target.size == 1) return 0
        if (current == null || current.name.isNullOrBlank()) return -1
        val currentEpisode = EpisodeMatcher.extractEpisodeNumber(current.name)
        var matched = -1
        var best = 0
        target.forEachIndexed { i, series ->
            val score = EpisodeMatcher.episodeMatchScore(current.name, currentEpisode, series.name)
            if (score > best) {
                best = score
                matched = i
            }
        }
        return matched
    }

    companion object {
        private const val DETAIL_FALLBACK_DETAIL_TIMEOUT_MS = 6000L
        private const val SOURCE_SEARCH_TIMEOUT_MS = 12_000L
        private const val SOURCE_SEARCH_GLOBAL_TIMEOUT_MS = 35_000L
        private const val SOURCE_SEARCH_CONCURRENCY = 6
    }
}
