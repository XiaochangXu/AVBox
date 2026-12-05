package com.github.avbox.desktop

import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.github.avbox.osc.bean.AbsSortXml
import com.github.avbox.osc.bean.AbsXml
import com.github.avbox.osc.bean.Movie
import com.github.avbox.osc.bean.MovieSort
import com.github.avbox.osc.bean.SourceBean
import com.github.avbox.osc.bean.TmdbPosterCache
import com.github.avbox.osc.api.TmdbPoster
import com.github.avbox.osc.sourcedata.SourceQueries
import com.github.avbox.osc.sourcedata.SourceRuntimeState
import com.github.avbox.osc.ui.page.HomePartitionState
import com.github.avbox.osc.ui.page.HomePartitionUi
import com.github.avbox.osc.util.AppLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class DesktopHomeController(
    private val queries: SourceQueries,
    private val scope: CoroutineScope,
    private val sourceProvider: () -> List<SourceBean> = { DesktopConfigStore.current().sources },
) : TmdbPosterCache {

    override fun tmdbCachedPoster(name: String?, year: Int, altName: String?): String? =
        TmdbPoster.cachedPoster(name, year, altName)

    var sorts by mutableStateOf<List<MovieSort.SortData>>(emptyList())
        private set

    var partitions by mutableStateOf<Map<String, HomePartitionUi>>(emptyMap())
        private set

    var activeSortId by mutableStateOf<String?>(null)
        private set

    var sortLoadFailed by mutableStateOf(false)
        private set

    var sortLoading by mutableStateOf(false)
        private set

    var refreshing by mutableStateOf(false)
        private set

    var sourceKey by mutableStateOf<String?>(null)
        private set

    val gridStates: MutableMap<String, LazyGridState> = LinkedHashMap()

    private var sortJob: Job? = null

    private var listJob: Job? = null

    private var inFlight: ListRequest? = null

    private var queued: ListRequest? = null

    private var subscribed = false

    fun start(sourceKey: String?) {
        this.sourceKey = sourceKey
        resetContent()
        refreshing = false
        inFlight = null
        queued = null
        subscribe()
        retrySort()
    }

    fun selectHomeSource(key: String?) {
        sourceKey = key
        resetContent()
        refreshing = false
        inFlight = null
        queued = null
        retrySort()
    }

    private fun resetContent() {
        sorts = emptyList()
        partitions = emptyMap()
        activeSortId = null
        sortLoadFailed = false
        gridStates.clear()
    }

    fun refresh() {
        if (refreshing) return
        refreshing = true
        SourceRuntimeState.clearRuntimeCache()
        retrySort()
    }

    fun retrySort() {
        val key = sourceKey ?: currentSourceKey()
        if (key == null) {
            sorts = emptyList()
            partitions = emptyMap()
            sortLoadFailed = false
            refreshing = false
            return
        }
        sourceKey = key
        sortLoading = true
        sortLoadFailed = false
        queries.getSort(key, true)
    }

    fun selectSort(sortId: String) {
        AppLog.i("echo--dlg-select: id=$sortId prev=$activeSortId")
        activeSortId = sortId
        val partition = partitions[sortId]
        if (partition == null || (partition.videos.isEmpty() && partition.state != HomePartitionState.Loading)) {
            request(sortId, HomePartitionUi.FIRST_PAGE)
        }
    }

    fun loadMore(sortId: String) {
        val partition = partitions[sortId] ?: return
        if (!partition.hasMore) return
        request(sortId, partition.nextPage)
    }

    fun retryPartition(sortId: String) {
        request(sortId, HomePartitionUi.FIRST_PAGE)
    }

    fun applyFilter(sortId: String, filters: Map<String, String>) {
        AppLog.i("echo--dlg-filter: sort=$sortId sel=$filters")
        val sort = sorts.firstOrNull { it.id == sortId } ?: return
        sort.filterSelect = HashMap(filters)
        request(sortId, HomePartitionUi.FIRST_PAGE)
    }

    private fun currentSourceKey(): String? {
        val sources = sourceProvider()
        val home = DesktopConfigStore.current().homeSourceBean()
        return home?.key ?: sources.firstOrNull { !it.isHidden() }?.key ?: sources.firstOrNull()?.key
    }

    private fun subscribe() {
        if (subscribed) return
        subscribed = true
        scope.launch {
            queries.sortResult.flow.collect { onSortResult(it) }
        }
        scope.launch {
            queries.listResult.flow.collect { onListResult(it) }
        }
    }

    private fun onSortResult(sortXml: AbsSortXml?) {
        sortLoading = false
        val list = sortXml?.classes?.sortList.orEmpty()
        sortLoadFailed = list.isEmpty() && sortXml?.loadFailed == true
        sorts = list
        val rec: List<Movie.Video> = sortXml?.videoList.orEmpty()
        val next = LinkedHashMap<String, HomePartitionUi>()
        for (sort in list) {
            val videos = if (next.isEmpty() && rec.isNotEmpty()) rec else emptyList()
            next[sort.id.orEmpty()] = HomePartitionUi(
                sort = sort,
                state = if (videos.isEmpty()) HomePartitionState.Idle else HomePartitionState.Ready,
                videos = videos,
                nextPage = if (videos.isEmpty()) HomePartitionUi.FIRST_PAGE else HomePartitionUi.FIRST_PAGE + 1,
                maxPage = 0,
            )
        }
        partitions = next
        val current = activeSortId?.takeIf { id -> next.containsKey(id) }
        activeSortId = current ?: list.firstOrNull()?.id
        AppLog.i(
            "echo--desktop-sort: src=$sourceKey size=${list.size} rec=${rec.size} " +
                "ids=" + list.joinToString(",") { it.id.orEmpty() } + " active=$activeSortId",
        )
        val first = list.firstOrNull()
        if (first != null && next[first.id.orEmpty()]?.videos.isNullOrEmpty()) {
            request(first.id.orEmpty(), HomePartitionUi.FIRST_PAGE)
        } else {
            refreshing = false
        }
    }

    private fun onListResult(absXml: AbsXml?) {
        val pending = inFlight ?: run {
            AppLog.i("echo--dlg-got-stray: videos=${absXml?.movie?.videoList?.size}")
            return
        }
        inFlight = null
        AppLog.i(
            "echo--dlg-got: sort=${pending.sortId} pg=${pending.page} videos=" + (absXml?.movie?.videoList?.size ?: -1) +
                " src=" + absXml?.sourceKey + " match=" + matchesSource(absXml),
        )
        if (matchesSource(absXml)) {
            applyList(absXml, pending)
        } else {
            resetPartition(pending.sortId)
        }
        refreshing = false
        dispatchQueued()
    }

    private fun matchesSource(absXml: AbsXml?): Boolean {
        val incoming = absXml?.sourceKey ?: return true
        val current = sourceKey ?: return true
        return incoming == current
    }

    private fun applyList(absXml: AbsXml?, pending: ListRequest) {
        val sort = sorts.firstOrNull { it.id == pending.sortId } ?: return
        val videos = absXml?.movie?.videoList.orEmpty()
        val previous = partitions[pending.sortId]
        val merged = if (pending.page == HomePartitionUi.FIRST_PAGE) {
            videos
        } else {
            dedupe(previous?.videos.orEmpty() + videos)
        }
        val pageCount = absXml?.movie?.pagecount ?: 0
        val knownMax = if (pageCount > 0) pageCount else previous?.maxPage ?: 0
        val maxPage = if (pending.page > HomePartitionUi.FIRST_PAGE && videos.isEmpty()) pending.page - 1 else knownMax
        partitions = partitions + (
            pending.sortId to HomePartitionUi(
                sort = sort,
                state = if (merged.isEmpty()) HomePartitionState.Empty else HomePartitionState.Ready,
                videos = merged,
                nextPage = pending.page + 1,
                maxPage = maxPage,
            )
        )
    }

    private fun request(sortId: String, page: Int) {
        val key = sourceKey ?: return
        val sort = sorts.firstOrNull { it.id == sortId } ?: return
        if (inFlight?.sortId == sortId && inFlight?.page == page) {
            AppLog.i("echo--dlg-skip: sort=$sortId pg=$page state=inflight")
            return
        }
        if (queued?.sortId == sortId && queued?.page == page) {
            AppLog.i("echo--dlg-skip: sort=$sortId pg=$page state=queued")
            return
        }
        val previous = partitions[sortId]
        val state = if (page == HomePartitionUi.FIRST_PAGE) {
            HomePartitionState.Loading
        } else {
            previous?.state ?: HomePartitionState.Loading
        }
        partitions = partitions + (
            sortId to HomePartitionUi(
                sort = sort,
                state = state,
                videos = previous?.videos.orEmpty(),
                nextPage = previous?.nextPage ?: (page + 1),
                maxPage = previous?.maxPage ?: 0,
            )
        )
        val pending = ListRequest(sortId, page)
        if (inFlight != null) {
            AppLog.i("echo--dlg-queue: sort=$sortId pg=$page behind=${inFlight?.sortId}/${inFlight?.page}")
            val dropped = queued
            if (dropped != null && dropped.sortId != sortId) resetPartition(dropped.sortId)
            queued = pending
            return
        }
        launchList(key, sort, pending)
    }

    private fun launchList(key: String, sort: MovieSort.SortData, pending: ListRequest) {
        AppLog.i("echo--dlg-send: sort=${pending.sortId} pg=${pending.page} key=$key")
        inFlight = pending
        listJob?.cancel()
        listJob = scope.launch {
            queries.getList(key, sort, pending.page)
        }
    }

    private fun dispatchQueued() {
        val next = queued ?: return
        queued = null
        val key = sourceKey ?: return
        val sort = sorts.firstOrNull { it.id == next.sortId } ?: return
        val expected = partitions[next.sortId]?.nextPage
        if (expected != null && next.page != expected) {
            AppLog.i("echo--dlg-drop: sort=${next.sortId} pg=${next.page} next=$expected")
            return
        }
        AppLog.i("echo--dlg-next: sort=${next.sortId} pg=${next.page}")
        launchList(key, sort, next)
    }

    private fun resetPartition(sortId: String) {
        val partition = partitions[sortId] ?: return
        val state = if (partition.videos.isEmpty()) HomePartitionState.Idle else HomePartitionState.Ready
        partitions = partitions + (sortId to partition.copy(state = state))
    }

    private fun dedupe(videos: List<Movie.Video>): List<Movie.Video> {
        val seen = LinkedHashSet<String>()
        val result = ArrayList<Movie.Video>(videos.size)
        for (video in videos) {
            val id = video.id.orEmpty()
            if (id.isEmpty() || seen.add(id)) result.add(video)
        }
        return result
    }

    private data class ListRequest(val sortId: String, val page: Int)
}
