package com.github.avbox.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.github.avbox.osc.api.DetailTmdbLoader
import com.github.avbox.osc.bean.AbsXml
import com.github.avbox.osc.bean.Movie
import com.github.avbox.osc.bean.VodInfo
import com.github.avbox.osc.data.AppGraph
import com.github.avbox.osc.sourcedata.SourceQueries
import com.github.avbox.osc.ui.DetailPageState
import com.github.avbox.osc.ui.DetailResponseGuard
import com.github.avbox.osc.ui.DetailUiState
import com.github.avbox.osc.util.AppLog
import com.github.avbox.osc.util.FollowDays
import com.github.avbox.osc.data.settings.UiSettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicInteger

class DesktopDetailController(
    private val queries: SourceQueries,
    private val scope: CoroutineScope,
) {

    var page by mutableStateOf(DetailUiState())
        private set

    private val tmdb = DetailTmdbLoader(scope)

    val tmdbDetail = tmdb.detail
    val tmdbLogoPath: StateFlow<String?> = tmdb.logoPath
    val tmdbEpisodeMeta = tmdb.episodeMeta
    val tmdbHeroImages = tmdb.heroImages
    val tmdbHeroBackdrops = tmdb.heroBackdrops
    val tmdbPerson = tmdb.person
    val tmdbPosterPath = tmdb.posterPath

    private var vodId = ""
    private var sourceKey: String? = null
    private var requestToken = 0
    private var started = false
    private var collectJob: Job? = null
    private var timeoutJob: Job? = null

    fun start(vodId: String, sourceKey: String?) {
        val sameTarget = started && this.vodId == vodId && this.sourceKey == sourceKey
        val loading = page.pageState == DetailPageState.Loading
        if (sameTarget && (page.info != null || loading)) return
        AppLog.i(
            "echo-detail-start: id=$vodId key=$sourceKey same=$sameTarget loading=$loading " +
                "hasInfo=${page.info != null} hash=${System.identityHashCode(this)} " +
                "from=${callerOfStart()}",
        )
        this.vodId = vodId
        this.sourceKey = sourceKey
        if (!started) {
            started = true
            scope.launch {
                queries.detailResult.flow.collect { data ->
                    if (DetailResponseGuard.isCurrent(requestToken, data?.detailToken)) onDetailResult(data)
                }
            }
        }
        load()
    }

    fun syncPlaying(playing: VodInfo) {
        val info = page.info ?: return
        if (playing.id != info.id) return
        val playingSource = playing.sourceKey
        val routeSource = info.sourceKey ?: sourceKey
        if (!playingSource.isNullOrEmpty() && !routeSource.isNullOrEmpty() && playingSource != routeSource) return
        if (playing.playFlag != info.playFlag) return
        if (playing.playIndex == info.playIndex) return
        AppLog.i("echo-detail-sync-playing: id=${playing.id} index=${playing.playIndex}")
        page = page.copy(info = info.copy(playIndex = playing.playIndex))
    }

    private fun callerOfStart(): String {
        val frame = Throwable().stackTrace.getOrNull(2) ?: return "-"
        return frame.className.substringAfterLast('.') + "." + frame.methodName + ":" + frame.lineNumber
    }

    fun stop() {
        timeoutJob?.cancel()
        timeoutJob = null
        queries.cancelDetail()
    }

    fun ensureDetail(name: String?, altName: String?, year: Int) {
        tmdb.ensureDetail(name, altName, year)
    }

    fun ensureLogo(title: String?, altTitle: String?, year: Int) {
        tmdb.ensureLogo(title, altTitle, year)
    }

    fun ensureEpisodeMeta(
        name: String?,
        altName: String?,
        year: Int,
        episodeCount: Int,
        seasonHint: Int?,
        episodeNumbers: List<Int>,
    ) {
        tmdb.ensureEpisodeMeta(name, altName, year, episodeCount, seasonHint, episodeNumbers)
    }

    fun ensureHeroImages(title: String?, altTitle: String?, year: Int) {
        tmdb.ensureHeroImages(title, altTitle, year)
    }

    fun ensureHeroBackdrops(title: String?, altTitle: String?, year: Int) {
        tmdb.ensureHeroBackdrops(title, altTitle, year)
    }

    fun ensurePerson(id: Int) {
        tmdb.ensurePerson(id)
    }

    fun ensurePosterPath(title: String?, altTitle: String?, year: Int) {
        tmdb.ensurePosterPath(title, altTitle, year)
    }

    fun seasonHintFor(name: String?, flag: String?): Int? = tmdb.seasonHintFor(name, flag)

    fun openEpisodeSheet() {
        page = page.copy(episodeSheetOpen = true)
    }

    fun dismissEpisodeSheet() {
        page = page.copy(episodeSheetOpen = false)
    }

    fun selectFlag(flag: String) {
        val info = page.info ?: return
        if (info.playFlag == flag) return
        page = page.copy(info = info.copy(playFlag = flag, playIndex = 0))
    }

    fun selectEpisode(index: Int) {
        val info = page.info ?: return
        val next = info.copy(playIndex = index.coerceAtLeast(0))
        page = page.copy(info = next)
        DesktopPlayer.play(next.sourceKey ?: sourceKey, next)
    }

    fun toggleReverse() {
        val info = page.info ?: return
        val list = info.seriesMap?.get(info.playFlag) ?: return
        if (list.size <= 1) return
        val map = LinkedHashMap<String?, MutableList<VodInfo.VodSeries>>()
        for ((flag, items) in info.seriesMap.orEmpty()) {
            map[flag] = ArrayList(items).also { it.reverse() }
        }
        val reverse = !info.reverseSort
        val index = info.playIndex.coerceIn(0, list.size - 1)
        AppLog.i("echo-detail reverse: id=$vodId flag=${info.playFlag} size=${list.size} to=$reverse index=$index")
        page = page.copy(
            info = info.copy(
                seriesMap = map,
                reverseSort = reverse,
                playIndex = (list.size - 1) - index,
            ),
        )
    }

    fun requestPlay() {
        val info = page.info ?: return
        val key = info.sourceKey ?: sourceKey
        AppLog.i("echo--desktop-detail-play: id=$vodId key=$key index=${info.playIndex}")
        DesktopPlayer.play(key, info)
    }

    fun toggleCollect() {
        val info = page.info ?: return
        val key = info.sourceKey ?: sourceKey
        val collected = page.collected
        page = page.copy(collected = !collected)
        scope.launch(Dispatchers.IO) {
            if (collected) {
                AppGraph.collectRepository.deleteVodCollect(key, info)
            } else {
                AppGraph.collectRepository.insertVodCollect(key, info)
            }
        }
    }

    fun saveFollow(days: Set<Int>, hour: Int) {
        val info = page.info ?: return
        val key = info.sourceKey ?: sourceKey
        page = page.copy(
            followed = days.isNotEmpty(),
            followUpdateDays = FollowDays.encode(days),
            followUpdateHour = hour,
        )
        scope.launch(Dispatchers.IO) {
            AppGraph.followRepository.upsert(key, info, days, hour)
        }
    }

    private fun load() {
        collectJob?.cancel()
        timeoutJob?.cancel()
        DesktopDetailFailure.clear()
        requestToken = DetailTokenSeq.incrementAndGet()
        page = DetailUiState(pageState = DetailPageState.Loading)
        queries.getDetail(sourceKey, vodId, false, requestToken)
        timeoutJob = scope.launch {
            var waited = 0L
            while (waited < DetailTimeoutMs) {
                delay(TickMs)
                if (page.pageState != DetailPageState.Loading) return@launch
                waited += TickMs
            }
            if (page.pageState == DetailPageState.Loading) {
                AppLog.i("echo--desktop-detail-timeout: id=$vodId key=$sourceKey budget=$DetailTimeoutMs")
                page = page.copy(
                    pageState = DetailPageState.Empty(DesktopDetailFailure.consume(sourceKey) ?: DetailTimeoutMessage),
                )
            }
        }
    }

    private fun onDetailResult(absXml: AbsXml?) {
        if (absXml != null && !absXml.sourceKey.isNullOrEmpty() && absXml.sourceKey != sourceKey && sourceKey != null) {
            return
        }
        timeoutJob?.cancel()
        timeoutJob = null
        val videoList = absXml?.movie?.videoList
        if (videoList.isNullOrEmpty()) {
            val message = absXml?.msg ?: DesktopDetailFailure.consume(sourceKey)
            AppLog.i("echo--desktop-detail-empty: id=$vodId key=$sourceKey msg=$message")
            page = page.copy(pageState = DetailPageState.Empty(message))
            return
        }
        val video = videoList[0]
        val key = video.sourceKey ?: sourceKey
        val token = requestToken
        collectJob?.cancel()
        collectJob = scope.launch {
            val record = withContext(Dispatchers.IO) {
                if (UiSettingsStore.current.incognito) null else AppGraph.historyRepository.getVodInfo(key.orEmpty(), vodId)
            }
            val collect = withContext(Dispatchers.IO) {
                AppGraph.collectRepository.isVodCollect(key, vodId)
            }
            val follow = withContext(Dispatchers.IO) {
                AppGraph.followRepository.find(key, vodId)
            }
            if (token != requestToken) return@launch
            val info = buildDetailInfo(video, vodId, record, key)
            val playingList = info.seriesMap?.get(info.playFlag)
            AppLog.i(
                "echo--desktop-detail-ready: id=$vodId key=$key flags=${info.seriesFlags?.size} " +
                    "flag=${info.playFlag} index=${info.playIndex} episodes=${playingList?.size} " +
                    "pic=${info.pic}",
            )
            page = page.copy(
                pageState = DetailPageState.Ready,
                info = info,
                collected = collect,
                followed = follow != null,
                followUpdateDays = follow?.updateDays,
                followUpdateHour = follow?.updateHour ?: 21,
                currentSourceName = DesktopConfigStore.current().source(key)?.name ?: key,
            )
        }
    }

    private companion object {
        const val TickMs = 1_000L

        const val DetailTimeoutMs = 20_000L

        const val DetailTimeoutMessage = "源响应超时，请稍后重试"
    }
}

private val DetailTokenSeq = AtomicInteger(0)

internal fun buildDetailInfo(video: Movie.Video, vodId: String, record: VodInfo?, key: String?): VodInfo {
    video.id = vodId
    if (video.name.isNullOrEmpty()) video.name = "TVBox"
    var info = VodInfo.fromVideo(video).copy(sourceKey = key)
    info = if (record != null) {
        info.copy(
            playIndex = maxOf(record.playIndex, 0),
            playFlag = record.playFlag,
            playerCfg = record.playerCfg,
            reverseSort = record.reverseSort,
        )
    } else {
        info.copy(playIndex = 0, playFlag = null, playerCfg = "", reverseSort = false)
    }
    if (info.reverseSort) info.reverse()
    if (info.playFlag == null || info.seriesMap?.containsKey(info.playFlag) != true) {
        info = info.copy(playFlag = info.seriesMap?.keys?.firstOrNull())
    }
    val list = info.seriesMap?.get(info.playFlag)
    if (!list.isNullOrEmpty()) {
        info = info.copy(playIndex = info.playIndex.coerceIn(0, list.size - 1))
    }
    return info
}
