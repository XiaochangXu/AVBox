package com.github.avbox.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.github.avbox.osc.api.TmdbPoster
import com.github.avbox.osc.bean.AbsXml
import com.github.avbox.osc.bean.Movie
import com.github.avbox.osc.bean.MovieSort
import com.github.avbox.osc.bean.TmdbPosterCache
import com.github.avbox.osc.sourcedata.SourceQueries
import com.github.avbox.osc.util.AppLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal enum class DesktopFolderState { Loading, Ready, Empty, Error }

internal class DesktopFolderController(
    private val queries: SourceQueries,
    private val scope: CoroutineScope,
) : TmdbPosterCache {

    override fun tmdbCachedPoster(name: String?, year: Int, altName: String?): String? =
        TmdbPoster.cachedPoster(name, year, altName)

    var title by mutableStateOf("")
        private set

    var videos by mutableStateOf<List<Movie.Video>>(emptyList())
        private set

    var state by mutableStateOf(DesktopFolderState.Loading)
        private set

    var loadingMore by mutableStateOf(false)
        private set

    var hasMore by mutableStateOf(false)
        private set

    private var folderId = ""

    private var sourceKey: String? = null

    private var nextPage = FIRST_PAGE

    private var maxPage = 0

    private var inFlight = false

    private var generation = 0

    private var timeoutJob: Job? = null

    private var subscribed = false

    fun open(id: String, folderTitle: String, key: String?) {
        subscribe()
        folderId = id
        title = folderTitle
        sourceKey = key ?: DesktopConfigStore.current().homeSourceBean()?.key
        generation++
        videos = emptyList()
        hasMore = false
        loadingMore = false
        nextPage = FIRST_PAGE
        maxPage = 0
        request(FIRST_PAGE)
    }

    fun retry() {
        if (folderId.isEmpty()) return
        videos = emptyList()
        nextPage = FIRST_PAGE
        request(FIRST_PAGE)
    }

    fun loadMore() {
        if (loadingMore || !hasMore || folderId.isEmpty()) return
        request(nextPage)
    }

    private fun subscribe() {
        if (subscribed) return
        subscribed = true
        scope.launch {
            queries.folderResult.flow.collect { onResult(it) }
        }
    }

    private fun request(page: Int) {
        val id = folderId
        if (id.isEmpty()) return
        val token = generation
        inFlight = true
        timeoutJob?.cancel()
        if (page == FIRST_PAGE) {
            state = DesktopFolderState.Loading
        } else {
            loadingMore = true
        }
        AppLog.i("echo--desktop-folder-request: id=$id key=$sourceKey pg=$page title=$title")
        queries.getFolderList(sourceKey, MovieSort.SortData(id, title), page)
        timeoutJob = scope.launch {
            delay(REQUEST_TIMEOUT_MS)
            if (token != generation || !inFlight) return@launch
            inFlight = false
            loadingMore = false
            AppLog.i("echo--desktop-folder-timeout: id=$id key=$sourceKey pg=$page")
            state = if (videos.isEmpty()) DesktopFolderState.Error else DesktopFolderState.Ready
        }
    }

    private fun onResult(absXml: AbsXml?) {
        if (!inFlight) return
        inFlight = false
        timeoutJob?.cancel()
        timeoutJob = null
        loadingMore = false
        val incoming = absXml?.movie?.videoList.orEmpty()
        val page = nextPage
        val merged = if (page == FIRST_PAGE) incoming else dedupe(videos + incoming)
        maxPage = absXml?.movie?.pagecount ?: 0
        videos = merged
        nextPage = page + 1
        hasMore = incoming.isNotEmpty() && (maxPage <= 0 || page + 1 < maxPage)
        state = if (merged.isEmpty()) DesktopFolderState.Empty else DesktopFolderState.Ready
        AppLog.i(
            "echo--desktop-folder-ready: id=$folderId pg=$page videos=${merged.size} " +
                "max=$maxPage hasMore=$hasMore",
        )
    }

    private fun dedupe(list: List<Movie.Video>): List<Movie.Video> {
        val seen = LinkedHashSet<String>()
        val result = ArrayList<Movie.Video>(list.size)
        for (video in list) {
            val id = video.id.orEmpty()
            if (id.isEmpty() || seen.add(id)) result.add(video)
        }
        return result
    }

    private companion object {

        private const val FIRST_PAGE = 0

        private const val REQUEST_TIMEOUT_MS = 30_000L
    }
}
