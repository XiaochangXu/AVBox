package com.github.avbox.osc.ui

import android.content.Intent
import android.content.res.Configuration
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.avbox.osc.R
import com.github.avbox.osc.api.ApiConfig
import com.github.avbox.osc.bean.SourceBean
import com.github.avbox.osc.bean.AbsXml
import com.github.avbox.osc.bean.Movie
import com.github.avbox.osc.bean.VodInfo
import com.github.avbox.osc.data.AppGraph
import com.github.avbox.osc.data.HistoryWriter
import com.github.avbox.osc.data.VodFollow
import com.github.avbox.osc.net.SearchHelper
import com.github.avbox.osc.player.PlaybackEngine
import com.github.avbox.osc.player.PlaybackService
import com.github.avbox.osc.player.PlaybackSession
import com.github.avbox.osc.sourcedata.SourceQueries
import com.github.avbox.osc.util.AppContextHolder
import com.github.avbox.osc.api.DetailTmdbLoader
import com.github.avbox.osc.api.TmdbApi
import com.github.avbox.osc.api.TmdbPoster
import com.github.avbox.osc.bean.TmdbPosterCache
import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.KVKeys
import com.github.avbox.osc.ui.platform.platformSmallestWidthDp
import com.github.avbox.osc.data.settings.UiSettingsStore
import com.github.avbox.osc.util.TmdbImages
import com.github.avbox.osc.util.AppLog
import com.github.avbox.osc.util.EpisodeMatcher
import com.github.avbox.osc.util.LanguageManager
import com.github.avbox.osc.sourcedata.Thunder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.github.avbox.osc.ui.components.toVodInfo
import org.json.JSONObject

class DetailViewModel : ViewModel(), TmdbPosterCache {

    val musicAutoOpenPage: StateFlow<Boolean> = UiSettingsStore.state
        .map { it.musicAutoOpenPage }
        .stateIn(viewModelScope, SharingStarted.Eagerly, UiSettingsStore.current.musicAutoOpenPage)

    val tmdbPosterStyleCode: StateFlow<Int> = TmdbImages.configEpoch
        .map { KV.get(KVKeys.TMDB_POSTER_STYLE, 0) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, KV.get(KVKeys.TMDB_POSTER_STYLE, 0))

    override fun tmdbCachedPoster(name: String?, year: Int, altName: String?): String? =
        TmdbPoster.cachedPoster(name, year, altName)

    private fun str(resId: Int, vararg args: Any): String {
        val context = AppContextHolder.context() ?: return ""
        return LanguageManager.localized(context).getString(resId, *args)
    }

    data class SourceChip(val key: String, val name: String)

    private val _pageState = MutableStateFlow<DetailPageState>(DetailPageState.Loading)
    val pageState = _pageState.asStateFlow()

    data class VodUiSnapshot(val rev: Int, val info: VodInfo)

    private val _vodUi = MutableStateFlow<VodUiSnapshot?>(null)
    val vodUi: StateFlow<VodUiSnapshot?> = _vodUi.asStateFlow()
    private val _collected = MutableStateFlow(false)
    val collected = _collected.asStateFlow()
    private val _follow = MutableStateFlow<VodFollow?>(null)
    val follow = _follow.asStateFlow()

    private val tmdb = DetailTmdbLoader(viewModelScope)

    val tmdbDetail = tmdb.detail
    val tmdbLogoPath = tmdb.logoPath
    val tmdbEpisodeMeta = tmdb.episodeMeta
    val tmdbHeroImages = tmdb.heroImages
    val tmdbHeroBackdrops = tmdb.heroBackdrops
    val tmdbPerson = tmdb.person
    val tmdbPosterPath = tmdb.posterPath

    fun seasonHintFor(name: String?, flag: String?): Int? = tmdb.seasonHintFor(name, flag)

    fun ensureTmdbDetail(name: String?, altName: String?, year: Int) {
        tmdb.ensureDetail(name, altName, year)
    }

    fun ensureTmdbLogo(title: String?, altTitle: String?, year: Int) {
        tmdb.ensureLogo(title, altTitle, year)
    }

    fun ensureTmdbEpisodeMeta(
        name: String?,
        altName: String?,
        year: Int,
        episodeCount: Int,
        seasonHint: Int?,
        sourceOrder: List<Int>,
    ) {
        tmdb.ensureEpisodeMeta(name, altName, year, episodeCount, seasonHint, sourceOrder)
    }

    fun ensureTmdbHeroImages(title: String?, altTitle: String?, year: Int) {
        tmdb.ensureHeroImages(title, altTitle, year)
    }

    fun ensureTmdbHeroBackdrops(title: String?, altTitle: String?, year: Int) {
        tmdb.ensureHeroBackdrops(title, altTitle, year)
    }

    fun ensureTmdbPerson(id: Int) {
        tmdb.ensurePerson(id)
    }

    fun ensureTmdbPosterPath(title: String?, altTitle: String?, year: Int) {
        tmdb.ensurePosterPath(title, altTitle, year)
    }

    private val _qualityOptions = MutableStateFlow<List<String>>(emptyList())
    val qualityOptions = _qualityOptions.asStateFlow()
    private val _qualitySelected = MutableStateFlow(0)
    val qualitySelected = _qualitySelected.asStateFlow()
    private val _episodeSheet = MutableStateFlow(false)
    val episodeSheet = _episodeSheet.asStateFlow()
    private val _toastEvent = MutableSharedFlow<String>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val toastEvent: SharedFlow<String> = _toastEvent.asSharedFlow()

    private val _finishEvent = MutableSharedFlow<Unit>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val finishEvent: SharedFlow<Unit> = _finishEvent.asSharedFlow()

    private val playbackMode = DetailPlaybackModeController(
        scope = viewModelScope,
        pageState = { _pageState.value },
        loadingText = { str(R.string.detail_content_not_ready) },
        emptyText = { str(R.string.detail_empty_source) },
        noPlayableText = { str(R.string.detail_no_playable_content) },
        entryPreference = { effectiveEntryPreference() },
        toast = { _toastEvent.tryEmit(it) },
        cancelPendingParse = { Thunder.cancelPendingParse() },
    )
    val fullScreen = playbackMode.fullScreen
    val playMode = playbackMode.playMode
    val fullscreenOrigin: StateFlow<DetailPlayMode> = playbackMode.fullscreenOrigin
    val rotating: StateFlow<Boolean> = playbackMode.rotating
    val enteringFullscreen = playbackMode.enteringFullscreen
    val exitingFullscreen = playbackMode.exitingFullscreen
    val playSignal = playbackMode.playSignal

    private val playbackCommandChannel = Channel<PlaybackCommand>(Channel.BUFFERED)
    val playbackCommands: Flow<PlaybackCommand> = playbackCommandChannel.receiveAsFlow()

    var vodInfo: VodInfo? = null; private set
    var vodId = ""; private set
    var sourceKey = ""; private set
    var firstsourceKey = ""; private set

    val currentSource: SourceBean? get() = ApiConfig.get().getSource(firstsourceKey)

    private var manualLineSwitchPending = false

    private var manualLineSwitchTargetIndex = -1

    private var vodName = ""
    private var vodPicture = ""
    private var fromCollect = false

    val pendingPicture: String get() = vodPicture

    private val sourceViewModel = SourceQueries.create()
    private val navStack = DetailNavStack()
    private val searchCaller = SourceQueries.create()
    private val sourceDirectory: DetailSourceDirectory = object : DetailSourceDirectory {
        override fun searchSources(): List<DetailSearchSource> {
            val checked = SearchHelper.getSourcesForSearch()
            val home = ApiConfig.get().homeSourceBean()
            return ApiConfig.get().getSourceBeanList()
                .filter { it.isSearchable() && it.isQuickSearch() && (checked == null || checked.containsKey(it.key)) }
                .sortedBy { it.key != home.key }
                .map { bean ->
                    val key = bean.key.orEmpty()
                    DetailSearchSource(key, bean.name ?: key, bean.isChangeable())
                }
        }

        override fun source(key: String): DetailSearchSource? =
            ApiConfig.get().getSource(key)?.let { bean ->
                DetailSearchSource(key, bean.name ?: key, bean.isChangeable())
            }
    }

    private val sourceHost: DetailSourceHost = object : DetailSourceHost {
        override fun content() = DetailSourceContent(
            vodId = vodId,
            sourceKey = sourceKey,
            firstSourceKey = firstsourceKey,
            vodName = vodName,
            vodPicture = vodPicture,
            info = vodInfo,
            fullScreen = fullScreen.value,
        )

        override fun loadDetail(vodId: String, sourceKey: String) =
            loadCoordinator.load(vodId, sourceKey)

        override fun loadFallbackCandidate(vodId: String, sourceKey: String) =
            loadCoordinator.loadFallbackCandidate(vodId, sourceKey)

        override fun cancelFallbackRequest() = loadCoordinator.cancelRequest()

        override fun cancelDetailRetry() = loadCoordinator.cancelRetry()

        override fun clearDetailRetryTarget() = loadCoordinator.clearRetryTarget()

        override fun stopPlaybackForSourceSwitch() {
            sendCommand(PlaybackCommand.StopForSourceSwitch(str(R.string.detail_switching_source)))
        }

        override fun updateCandidateDisplay(name: String?, picture: String?) {
            vodName = name ?: vodName
            vodPicture = picture ?: vodPicture
        }

        override fun restoreStash(stash: DetailSourceStash) {
            loadCoordinator.bumpRequestToken()
            publishVodInfo(stash.info)
            vodId = stash.vodId
            sourceKey = stash.sourceKey
            firstsourceKey = stash.firstSourceKey
            vodName = stash.vodName
            vodPicture = stash.vodPicture
        }

        override fun finishRollback(wasPlaying: Boolean) {
            _pageState.value = DetailPageState.Ready
            bumpRevision()
            applyPlaybackEntry(DetailPlaybackEntry.SwitchRollback, resumable = wasPlaying)
        }

        override fun notify(notice: DetailSourceNotice) {
            val message = when (notice) {
                is DetailSourceNotice.CandidateSwitched ->
                    str(R.string.detail_switch_site, notice.sourceName)

                is DetailSourceNotice.SwitchFailed ->
                    if (notice.reason.isNullOrEmpty()) {
                        str(R.string.detail_switch_failed)
                    } else {
                        str(R.string.detail_switch_failed_reason, notice.reason)
                    }

                is DetailSourceNotice.SourceMessage -> notice.message
            }
            _toastEvent.tryEmit(message)
        }

        override fun enterEmpty(msg: String?) = this@DetailViewModel.enterEmpty(msg)

        override fun isPageReady(): Boolean = _pageState.value == DetailPageState.Ready

        override fun retryDetailOnce(reason: String): Boolean =
            loadCoordinator.retryDetailOnce(reason)

        override fun restorePreviousTarget(reason: String?): Boolean =
            fallbackToPreviousTarget(reason)

        override fun logEmptyDetail() {
            AppLog.i("echo-detail-empty key=$sourceKey id=$vodId name=$vodName")
        }

        override fun finishWithSourceMessage(msg: String) {
            AppLog.i("echo-detail-finish reason=source-msg msg=$msg key=$sourceKey id=$vodId")
            _toastEvent.tryEmit(msg)
            _finishEvent.tryEmit(Unit)
        }
    }

    private val sourceSwitcher: DetailSourceSwitchCoordinator = DetailSourceSwitchCoordinator(
        scope = viewModelScope,
        search = createSearchGateway(searchCaller),
        directory = sourceDirectory,
        host = sourceHost,
        nextSearchGeneration = { SEARCH_SEQ.incrementAndGet() },
    )
    val sourceChips = sourceSwitcher.sourceChips
    val sourcesSearching = sourceSwitcher.sourcesSearching

    private val detailLoadHost: DetailLoadHost = object : DetailLoadHost {
        override fun target() = DetailLoadTarget(
            vodId = vodId,
            sourceKey = sourceKey,
            vodName = vodName,
            vodPicture = vodPicture,
            info = vodInfo,
        )

        override fun assignTarget(vodId: String, sourceKey: String) {
            this@DetailViewModel.vodId = vodId
            this@DetailViewModel.sourceKey = sourceKey
            firstsourceKey = sourceKey
        }

        override fun refreshCollectState(sourceKey: String, vodId: String) {
            this@DetailViewModel.refreshCollectState(sourceKey, vodId)
        }

        override fun publishVodInfo(info: VodInfo?) {
            this@DetailViewModel.publishVodInfo(info)
        }

        override fun setPageState(state: DetailPageState) {
            _pageState.value = state
        }

        override fun bumpRevision() {
            this@DetailViewModel.bumpRevision()
        }

        override fun updateSourceKey(sourceKey: String) {
            this@DetailViewModel.sourceKey = sourceKey
        }

        override fun updateVodName(name: String?) {
            vodName = name ?: vodName
        }

        override fun toast(message: String) {
            _toastEvent.tryEmit(message)
        }
    }

    private val loadCoordinator: DetailLoadCoordinator = DetailLoadCoordinator(
        scope = viewModelScope,
        gateway = object : DetailLoadGateway {
            override val results = sourceViewModel.detailResult.flow

            override fun getDetail(sourceKey: String, vodId: String, fallback: Boolean, requestToken: Int) {
                sourceViewModel.getDetail(sourceKey, vodId, fallback, requestToken)
            }

            override fun invalidateDetail(sourceKey: String, vodId: String) {
                sourceViewModel.invalidateDetail(sourceKey, vodId)
            }

            override fun cancelDetail() {
                sourceViewModel.cancelDetail()
            }
        },
        directory = sourceDirectory,
        history = object : DetailHistoryGateway {
            override suspend fun read(sourceKey: String, vodId: String): VodInfo? =
                if (UiSettingsStore.current.incognito) null else AppGraph.historyRepository.getVodInfo(sourceKey, vodId)
        },
        source = sourceSwitcher,
        host = detailLoadHost,
        noPlayableText = { str(R.string.detail_no_playable_content) },
    )

    private val playbackEnginePort: DetailPlaybackEnginePort = object : DetailPlaybackEnginePort {
        override fun peekEngine(): Any? = PlaybackService.peek()

        override fun controllerOf(engine: Any): DetailPlaybackControllerPort? {
            val controller = (engine as? PlaybackEngine)?.controller() ?: return null
            return object : DetailPlaybackControllerPort {
                override val selection: Flow<Any?> = controller.selection
                override val quality: Flow<JSONObject?> = controller.quality
                override val persistedPlayerCfg: Flow<String?> = controller.persistedPlayerCfg

                override fun vod(): VodInfo? = controller.vod()
            }
        }
    }

    private val playbackHistory: DetailPlaybackSyncHistory = object : DetailPlaybackSyncHistory {
        override fun updateRecord(sourceKey: String, info: VodInfo) {
            HistoryWriter.updateData(sourceKey, info)
        }
    }

    private val playbackSyncHost: DetailPlaybackSyncHost = object : DetailPlaybackSyncHost {
        override fun info(): VodInfo? = vodInfo

        override fun sourceKey(): String = this@DetailViewModel.sourceKey

        override fun vodId(): String = this@DetailViewModel.vodId

        override fun qualityOptions(): List<String> = _qualityOptions.value

        override fun commitVodInfo(info: VodInfo) {
            this@DetailViewModel.commitVodInfo(info)
        }

        override fun setQualityOptions(options: List<String>) {
            _qualityOptions.value = options
        }

        override fun setQualitySelected(position: Int) {
            _qualitySelected.value = position
        }

        override fun consumeManualLineSwitch(): Boolean =
            this@DetailViewModel.consumeManualLineSwitch()
    }

    private val playbackSync: DetailPlaybackSyncCoordinator = DetailPlaybackSyncCoordinator(
        scope = viewModelScope,
        engineSource = playbackEnginePort,
        history = playbackHistory,
        host = playbackSyncHost,
    )

    fun initFromIntent(intent: Intent?) {
        if (vodId.isNotEmpty()) return
        val target = parseTarget(intent) ?: return
        navStack.push(target)
        applyTarget(target)
    }

    fun pushTargetFromIntent(intent: Intent?) {
        val target = parseTarget(intent) ?: return
        if (!navStack.push(target)) return
        applyTarget(target)
    }

    fun backToPreviousTarget(): Boolean {
        val previous = navStack.pop() ?: return false
        applyTarget(previous)
        return true
    }

    private fun parseTarget(intent: Intent?): DetailNavStack.Target? {
        val bundle = intent?.extras ?: return null
        return DetailNavStack.Target(
            vodId = bundle.getString("id", "").orEmpty(),
            sourceKey = bundle.getString("sourceKey", "").orEmpty(),
            title = bundle.getString("title", "").orEmpty(),
            picture = bundle.getString("picture", "").orEmpty(),
            fromCollect = bundle.getBoolean("collect", false),
        )
    }

    private fun applyTarget(target: DetailNavStack.Target) {
        cancelInFlightContent()
        resetContentState()
        sendCommand(PlaybackCommand.StopForContentSwitch)
        sendCommand(PlaybackCommand.SetEpisodeSheetOpen(false))
        fromCollect = target.fromCollect
        vodName = target.title
        vodPicture = target.picture
        loadCoordinator.load(target.vodId, target.sourceKey)
        AppLog.i("echo-detail-open collect=$fromCollect key=$sourceKey id=$vodId")
        if (vodName.isNotEmpty()) sourceSwitcher.startSourceSearch()
    }

    private fun cancelInFlightContent() {
        sourceSwitcher.cancelInFlightContent()
    }

    private fun resetContentState() {
        publishVodInfo(null)
        firstsourceKey = ""
        manualLineSwitchPending = false
        _collected.value = false
        _follow.value = null
        _qualityOptions.value = emptyList()
        _qualitySelected.value = 0
        _episodeSheet.value = false
        _pageState.value = DetailPageState.Loading
        sourceSwitcher.resetContentState()
    }

    fun onFullScreenToggleRequested(requested: Boolean, facts: DetailPlaybackFacts): DetailPlayMode =
        playbackMode.onFullScreenToggleRequested(requested, facts)

    fun collapseInline(): Boolean = playbackMode.collapseInline()

    fun resetPlayMode() = playbackMode.reset()

    private fun effectiveEntryPreference(): DetailPlayEntryMode {
        val preference = DetailPlayEntryMode.from(UiSettingsStore.current.detailPlayEntryMode)
        if (preference != DetailPlayEntryMode.Inline) return DetailPlayEntryMode.Fullscreen
        val context = AppContextHolder.context() ?: return DetailPlayEntryMode.Fullscreen
        val portrait = context.resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT
        return DetailInlineGate.effectivePreference(preference, platformSmallestWidthDp(), portrait)
    }

    fun settleRotation() = playbackMode.settleRotation()

    fun bumpRevision() {
        _vodUi.update { it?.copy(rev = it.rev + 1) }
    }

    private fun commitVodInfo(info: VodInfo) {
        vodInfo = info
        _vodUi.update { it?.copy(info = info, rev = it.rev + 1) }
    }

    private fun publishVodInfo(info: VodInfo?) {
        vodInfo = info
        _vodUi.value = info?.let { VodUiSnapshot(0, it) }
    }

    internal fun onPlayRequested(entry: DetailPlaybackEntry) {
        playbackMode.onPlayRequested(entry) {
            val list = vodInfo?.seriesMap?.get(vodInfo?.playFlag)
            !list.isNullOrEmpty()
        }
    }

    internal fun applyPlaybackEntry(entry: DetailPlaybackEntry, resumable: Boolean = false) =
        playbackMode.applyPlaybackEntry(entry, resumable)

    fun onEntrySlideFinished() = playbackMode.onEntrySlideFinished()

    fun markRotationPending(pending: Boolean) = playbackMode.markRotationPending(pending)

    fun onExitSlideFinished() = playbackMode.onExitSlideFinished()

    fun cancelEntrySlide() = playbackMode.cancelEntrySlide()

    private fun consumeManualLineSwitch(): Boolean {
        val pending = manualLineSwitchPending
        manualLineSwitchPending = false
        return pending
    }

    fun showEpisodeSheet() {
        _episodeSheet.value = true
        sendCommand(PlaybackCommand.SetEpisodeSheetOpen(true))
    }

    fun dismissEpisodeSheet() {
        _episodeSheet.value = false
        sendCommand(PlaybackCommand.SetEpisodeSheetOpen(false))
    }

    private fun refreshCollectState(key: String, vid: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val isCollected = try {
                AppGraph.collectRepository.isVodCollect(key, vid)
            } catch (th: Throwable) {
                AppLog.e("DetailViewModel", "collect state read failed: " + th, th)
                return@launch
            }
            val followRecord = try {
                AppGraph.followRepository.find(key, vid)
            } catch (th: Throwable) {
                AppLog.e("DetailViewModel", "follow state read failed: " + th, th)
                return@launch
            }
            withContext(Dispatchers.Main) {
                if (sourceKey != key || vodId != vid) return@withContext
                _collected.value = isCollected
                _follow.value = followRecord
            }
        }
    }

    fun retry() {
        if (vodId.isEmpty()) return
        loadCoordinator.retry()
        sourceSwitcher.retrySearchIfNeeded()
    }

    fun onDetailResult(absXml: AbsXml?) = loadCoordinator.onDetailResult(absXml)

    private fun fallbackToPreviousTarget(reason: String?): Boolean {
        val previous = navStack.pop() ?: return false
        applyTarget(previous)
        if (!reason.isNullOrEmpty()) _toastEvent.tryEmit(reason)
        return true
    }

    fun switchSource(video: Movie.Video) = sourceSwitcher.switchSource(video)

    private fun enterEmpty(msg: String? = null) {
        sendCommand(PlaybackCommand.ClearSourceSwitchTip)
        AppLog.i("echo-detail-empty-state msg=$msg key=$sourceKey id=$vodId")
        _pageState.value = DetailPageState.Empty(msg)
    }

    fun candidateForKey(key: String): Movie.Video? = sourceSwitcher.candidateForKey(key)

    fun startFallbackAfterLinesExhausted(): Boolean = sourceSwitcher.startFallbackAfterLinesExhausted()

    fun destroyEngine() {
        sourceSwitcher.destroy()
        Thunder.cancelPendingParse()
    }

    fun onEpisodeClick(position: Int) {
        val info = vodInfo ?: return
        val list = info.seriesMap?.get(info.playFlag) ?: return
        if (position < 0 || position >= list.size) return
        if (position != manualLineSwitchTargetIndex) manualLineSwitchPending = false
        commitVodInfo(info.copy(playIndex = position))
        onPlayRequested(DetailPlaybackEntry.Episode)
    }

    fun onFlagClick(flagName: String) {
        val info = vodInfo ?: return
        if (info.playFlag == flagName) return
        val oldList = info.seriesMap?.get(info.playFlag)
        val currentIndex = info.playIndex.coerceAtLeast(0)
        val currentSeries = oldList?.getOrNull(currentIndex)
        val newList = info.seriesMap?.get(flagName)
        val newIndex = if (newList != null && newList.isNotEmpty()) {
            EpisodeMatcher.sameEpisodeIndex(currentSeries, newList, currentIndex)
        } else {
            info.playIndex
        }
        manualLineSwitchPending = true
        manualLineSwitchTargetIndex = newIndex
        _qualityOptions.value = emptyList()
        _qualitySelected.value = 0
        commitVodInfo(info.copy(playFlag = flagName, playIndex = newIndex))
    }

    fun toggleReverse() {
        val info = vodInfo ?: return
        val list = info.seriesMap?.get(info.playFlag) ?: return
        if (list.size <= 1) return
        info.reverse()
        commitVodInfo(info.copy(reverseSort = !info.reverseSort, playIndex = (list.size - 1) - info.playIndex))
    }

    fun toggleCollect() {
        val info = vodInfo ?: return
        val key = sourceKey
        if (_collected.value) {
            viewModelScope.launch(Dispatchers.IO) {
                try {
                    AppGraph.collectRepository.deleteVodCollect(key, info)
                } catch (th: Throwable) {
                    AppLog.e("DetailViewModel", "collect delete failed: " + th, th)
                }
            }
            _toastEvent.tryEmit(str(R.string.toast_removed_from_collect))
        } else {
            viewModelScope.launch(Dispatchers.IO) {
                try {
                    AppGraph.collectRepository.insertVodCollect(key, info)
                } catch (th: Throwable) {
                    AppLog.e("DetailViewModel", "collect insert failed: " + th, th)
                }
            }
            _toastEvent.tryEmit(str(R.string.toast_added_to_collect))
        }
        _collected.value = !_collected.value
    }

    fun saveFollow(days: Set<Int>, hour: Int) {
        val info = vodInfo ?: return
        val key = sourceKey
        val vid = vodId
        viewModelScope.launch(Dispatchers.IO) {
            try {
                AppGraph.followRepository.upsert(key, info, days, hour)
                val record = AppGraph.followRepository.find(key, vid)
                withContext(Dispatchers.Main) { _follow.value = record }
            } catch (th: Throwable) {
                AppLog.e("DetailViewModel", "follow save failed: " + th, th)
            }
        }
        _toastEvent.tryEmit(str(R.string.toast_follow_saved))
    }

    fun switchQuality(position: Int) {
        sendCommand(PlaybackCommand.SelectQuality(position))
    }

    fun onQualitySelectionAccepted(position: Int) {
        _qualitySelected.value = position
    }

    private fun sendCommand(command: PlaybackCommand) {
        playbackCommandChannel.trySend(command)
    }

    fun syncEpisodeAfterMusicReturn() = playbackSync.syncEpisodeAfterMusicReturn()

    suspend fun isVideoCollected(video: Movie.Video): Boolean = withContext(Dispatchers.IO) {
        AppGraph.collectRepository.isVodCollect(video.sourceKey, video.id)
    }

    fun toggleVideoCollect(video: Movie.Video, toCollect: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            if (toCollect) {
                AppGraph.collectRepository.insertVodCollect(video.sourceKey, toVodInfo(video))
            } else {
                AppGraph.collectRepository.deleteVodCollect(video.sourceKey, toVodInfo(video))
            }
        }
    }

    fun preparePlaySession(): PlaybackSession? = playbackSync.preparePlaySession()

    override fun onCleared() {
        destroyEngine()
        super.onCleared()
    }

    companion object {
        private val SEARCH_SEQ = java.util.concurrent.atomic.AtomicInteger(0)

        internal fun isSourceErrorMsg(msg: String?): Boolean = DetailLoadCoordinator.isSourceErrorMsg(msg)

        internal fun createSearchGateway(searchSource: SourceQueries): DetailSearchGateway =
            object : DetailSearchGateway {
                override val results: Flow<AbsXml?> = searchSource.searchResult.flow

                override fun getSearch(sourceKey: String, title: String, token: String) {
                    searchSource.getSearch(sourceKey, title, token)
                }

                override fun cancelSearch() {
                    searchSource.cancelSearch()
                }
            }
    }
}
