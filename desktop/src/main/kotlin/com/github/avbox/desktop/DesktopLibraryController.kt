package com.github.avbox.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.github.avbox.osc.bean.VodInfo
import com.github.avbox.osc.data.AppGraph
import com.github.avbox.osc.data.CurrentSubscription
import com.github.avbox.osc.data.EpisodeTotals
import com.github.avbox.osc.data.FollowWatched
import com.github.avbox.osc.data.HistoryRecordRef
import com.github.avbox.osc.data.PlaybackProgress
import com.github.avbox.osc.data.VodFollow
import com.github.avbox.osc.data.WatchProgressStore
import com.github.avbox.osc.event.UiChange
import com.github.avbox.osc.event.UiEvents
import com.github.avbox.osc.ui.page.CollectRowModel
import com.github.avbox.osc.ui.page.FollowEntry
import com.github.avbox.osc.ui.page.FollowRowModel
import com.github.avbox.osc.util.FollowDays
import com.github.avbox.osc.data.settings.SearchSettingsStore
import com.github.avbox.osc.data.settings.UiSettingsStore
import com.github.avbox.osc.util.HistoryHelper
import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.KVKeys
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class DesktopLibraryController(private val scope: CoroutineScope) {

    var historyItems by mutableStateOf<List<VodInfo>>(emptyList())
        private set

    var historyIncognito by mutableStateOf(false)
        private set

    var historyLoading by mutableStateOf(true)
        private set

    var historyPlacementAnim by mutableStateOf(false)
        private set

    var historyEdit by mutableStateOf(false)
        private set

    var historySelected by mutableStateOf<Set<String>>(emptySet())
        private set

    var collectItems by mutableStateOf<List<CollectRowModel>>(emptyList())
        private set

    var collectLoading by mutableStateOf(true)
        private set

    var collectPlacementAnim by mutableStateOf(false)
        private set

    var collectEdit by mutableStateOf(false)
        private set

    var collectSelected by mutableStateOf<Set<Int>>(emptySet())
        private set

    var episodeTotals by mutableStateOf<Map<String, Int>>(emptyMap())
        private set

    var playedPercents by mutableStateOf<Map<String, Int>>(emptyMap())
        private set

    var followItems by mutableStateOf<List<FollowEntry>>(emptyList())
        private set

    var followLoading by mutableStateOf(true)
        private set

    var followToday by mutableStateOf(FollowDays.todayIndex())
        private set

    var followSelectedDay by mutableStateOf<Int?>(null)
        private set

    var followEdit by mutableStateOf(false)
        private set

    var followSelected by mutableStateOf<Set<Int>>(emptySet())
        private set

    private val followEntries = MutableStateFlow<List<FollowEntry>>(emptyList())

    @Volatile
    private var followSource: List<VodFollow> = emptyList()

    private var started = false

    private var historyJob: Job? = null

    private var historyLimit = -1

    private var historyCid = ""

    private var sourceNameCache: HashMap<String, String>? = null

    fun start() {
        if (started) return
        started = true
        observeHistory()
        observeCollect()
        observeFollow()
        observePercents()
        observeHistoryChanges()
    }

    private fun observeHistory() {
        val limit = HistoryHelper.getHisNum(SearchSettingsStore.current.historyNumIndex)
        val cid = CurrentSubscription.cid()
        if (historyJob != null && historyLimit == limit && historyCid == cid) return
        historyLimit = limit
        historyCid = cid
        historyJob?.cancel()
        historyJob = scope.launch {
            AppGraph.historyRepository.observeVodRecords(cid, limit)
                .flowOn(Dispatchers.IO)
                .collect { list ->
                    val hidden = UiSettingsStore.current.incognito
                    val resolved = withContext(Dispatchers.IO) { resolveSourceNames(list) }
                    historyIncognito = hidden
                    historyItems = if (hidden) emptyList() else resolved
                    episodeTotals = if (hidden) emptyMap() else EpisodeTotals.snapshot()
                    historyLoading = false
                }
        }
    }

    private fun observeCollect() {
        scope.launch {
            AppGraph.collectRepository.observeAll()
                .flowOn(Dispatchers.IO)
                .collect { list ->
                    collectItems = list.map { collect ->
                        CollectRowModel(
                            id = collect.id,
                            cid = collect.cid,
                            vodId = collect.vodId,
                            sourceKey = collect.sourceKey,
                            name = collect.name,
                            pic = collect.pic,
                        )
                    }
                    collectLoading = false
                }
        }
    }

    private fun observeFollow() {
        scope.launch {
            AppGraph.followRepository.observeAll()
                .flowOn(Dispatchers.IO)
                .collect { list ->
                    followSource = list
                    followEntries.value = buildFollowEntries(list)
                    episodeTotals = EpisodeTotals.snapshot()
                }
        }
        scope.launch {
            combine(followEntries, FollowWatched.state) { entries, watched ->
                entries.map { entry ->
                    entry.copy(
                        watchedDays = watched[FollowWatched.ownerOf(entry.follow.sourceKey, entry.follow.vodId)].orEmpty(),
                    )
                }
            }.collect { items ->
                followItems = items
                followLoading = false
            }
        }
    }

    private suspend fun buildFollowEntries(list: List<VodFollow>): List<FollowEntry> {
        val hidden = UiSettingsStore.current.incognito
        return list.map { follow ->
            FollowEntry(
                follow = follow.toRowModel(),
                history = if (hidden) {
                    null
                } else {
                    AppGraph.historyRepository.getVodInfo(follow.sourceKey.orEmpty(), follow.vodId.orEmpty())
                },
                watchedDays = emptySet(),
            )
        }
    }

    private fun observeHistoryChanges() {
        scope.launch {
            UiEvents.changes.collect { change ->
                if (change !is UiChange.HistoryChanged) return@collect
                historyPlacementAnim = false
                observeHistory()
                refreshHistoryVisibility()
                scope.launch(Dispatchers.IO) { AppGraph.historyRepository.sweepDuplicates() }
            }
        }
    }

    private fun refreshHistoryVisibility() {
        scope.launch {
            val hidden = withContext(Dispatchers.IO) { UiSettingsStore.current.incognito }
            historyIncognito = hidden
            followEntries.value = withContext(Dispatchers.IO) { buildFollowEntries(followSource) }
            if (hidden) {
                historyItems = emptyList()
                episodeTotals = emptyMap()
                historyLoading = false
                return@launch
            }
            val limit = HistoryHelper.getHisNum(SearchSettingsStore.current.historyNumIndex)
            val list = runCatching {
                withContext(Dispatchers.IO) {
                    AppGraph.historyRepository.observeVodRecords(CurrentSubscription.cid(), limit).first()
                }
            }.getOrNull() ?: return@launch
            historyItems = resolveSourceNames(list)
            episodeTotals = EpisodeTotals.snapshot()
            historyLoading = false
        }
    }

    fun refreshSourceNames() {
        sourceNameCache = null
        historyItems = resolveSourceNames(historyItems)
        observeHistory()
    }

    private fun resolveSourceNames(list: List<VodInfo>): List<VodInfo> {
        if (list.isEmpty()) return list
        val cache = sourceNameCache ?: KV.get(KVKeys.SOURCE_NAME_CACHE, HashMap<String, String>())
            .also { sourceNameCache = it }
        val config = DesktopConfigStore.current()
        var cacheChanged = false
        val resolved = list.map { info ->
            val key = info.sourceKey.orEmpty()
            val bean = if (key.isEmpty()) null else config.source(key)
            val beanName = bean?.name?.takeIf { it.isNotEmpty() }
            if (beanName != null && cache[key] != beanName) {
                cache[key] = beanName
                cacheChanged = true
            }
            val name = when {
                key.isEmpty() -> ""
                beanName != null -> beanName
                else -> cache[key] ?: key
            }
            val unavailable = key.isNotEmpty() && bean == null
            if (info.sourceName == name && info.sourceUnavailable == unavailable) {
                info
            } else {
                info.copy(sourceName = name, sourceUnavailable = unavailable)
            }
        }
        if (cacheChanged) KV.put(KVKeys.SOURCE_NAME_CACHE, cache)
        return resolved
    }

    private fun observePercents() {
        scope.launch {
            PlaybackProgress.percents.collect { map ->
                playedPercents = if (UiSettingsStore.current.incognito) emptyMap() else map
            }
        }
    }

    fun enterHistoryEdit() {
        historyEdit = true
    }

    fun exitHistoryEdit() {
        historyEdit = false
        historySelected = emptySet()
    }

    fun toggleHistorySelected(key: String) {
        historySelected = if (key in historySelected) historySelected - key else historySelected + key
    }

    fun pruneHistorySelection(keys: Set<String>) {
        val pruned = historySelected.intersect(keys)
        if (pruned.size != historySelected.size) historySelected = pruned
        if (keys.isEmpty()) historyEdit = false
    }

    fun deleteHistoryItems(items: List<VodInfo>) {
        if (items.isEmpty()) return
        historyPlacementAnim = true
        scope.launch(Dispatchers.IO) {
            items.forEach { item ->
                AppGraph.historyRepository.deleteVodRecord(item.sourceKey, item)
            }
            clearHistoryCascade(items.map { HistoryRecordRef(it.sourceKey, it.id) })
            DesktopPlayer.invalidateContentPrefs()
        }
    }

    fun clearHistory() {
        historyPlacementAnim = false
        scope.launch(Dispatchers.IO) {
            val cid = CurrentSubscription.cid()
            val refs = runCatching {
                AppGraph.historyRepository.getVodRecordRefs(cid)
            }.getOrDefault(emptyList())
            AppGraph.historyRepository.deleteVodRecordAll(cid)
            clearHistoryCascade(refs)
            DesktopPlayer.invalidateContentPrefs()
        }
    }

    private fun clearHistoryCascade(refs: List<HistoryRecordRef>) {
        if (refs.isEmpty()) return
        val owners = refs.map { WatchProgressStore.ownerOf(it.sourceKey, it.vodId) }
        WatchProgressStore.clearOwners(owners)
        DesktopSkipMarks.clearOwners(owners)
        DesktopContentPrefs.clearAll(refs.mapNotNull { DesktopContentPrefs.key(it.sourceKey, it.vodId) })
        refs.forEach { ref ->
            val trackKey = DesktopTrackMemory.contentKey(ref.sourceKey, ref.vodId)
            DesktopTrackMemory.delete(trackKey)
            DesktopSubtitleMemory.delete(trackKey)
        }
    }

    fun enterCollectEdit() {
        collectEdit = true
    }

    fun exitCollectEdit() {
        collectEdit = false
        collectSelected = emptySet()
    }

    fun toggleCollectSelected(id: Int) {
        collectSelected = if (id in collectSelected) collectSelected - id else collectSelected + id
    }

    fun pruneCollectSelection(ids: Set<Int>) {
        val pruned = collectSelected.intersect(ids)
        if (pruned.size != collectSelected.size) collectSelected = pruned
        if (ids.isEmpty()) collectEdit = false
    }

    fun deleteCollectItems(items: List<CollectRowModel>) {
        if (items.isEmpty()) return
        collectPlacementAnim = true
        scope.launch(Dispatchers.IO) {
            items.forEach { item -> AppGraph.collectRepository.deleteVodCollect(item.id) }
        }
    }

    fun clearCollect() {
        scope.launch(Dispatchers.IO) {
            AppGraph.collectRepository.deleteVodCollectAll()
        }
    }

    fun selectFollowDay(day: Int?) {
        followSelectedDay = day
    }

    fun enterFollowEdit(id: Int? = null) {
        followEdit = true
        followSelected = if (id == null) emptySet() else setOf(id)
    }

    fun exitFollowEdit() {
        followEdit = false
        followSelected = emptySet()
    }

    fun toggleFollowSelected(id: Int) {
        followSelected = if (id in followSelected) followSelected - id else followSelected + id
    }

    fun pruneFollowSelection(ids: Set<Int>) {
        val pruned = followSelected.intersect(ids)
        if (pruned.size != followSelected.size) followSelected = pruned
        if (ids.isEmpty()) followEdit = false
    }

    fun setFollowWatched(id: Int, watched: Boolean) {
        val entry = followItems.firstOrNull { it.follow.id == id } ?: return
        val days = followSelectedDay?.let { setOf(it) } ?: FollowDays.decode(entry.follow.updateDays)
        if (days.isEmpty()) return
        val owner = FollowWatched.ownerOf(entry.follow.sourceKey, entry.follow.vodId)
        val updated = if (watched) entry.watchedDays + days else entry.watchedDays - days
        followItems = followItems.map { if (it.follow.id == id) it.copy(watchedDays = updated) else it }
        scope.launch(Dispatchers.IO) {
            val week = FollowWatched.weekStart()
            if (watched) {
                FollowWatched.mark(owner, days, week)
            } else {
                FollowWatched.clear(owner, days, week)
            }
        }
    }

    fun deleteFollowSelected() {
        val ids = followSelected.toList()
        if (ids.isEmpty()) return
        exitFollowEdit()
        scope.launch(Dispatchers.IO) {
            AppGraph.followRepository.deleteSelected(ids)
        }
    }

    fun deleteFollowItem(id: Int) {
        scope.launch(Dispatchers.IO) {
            AppGraph.followRepository.deleteSelected(listOf(id))
        }
    }

    fun clearFollows() {
        scope.launch(Dispatchers.IO) {
            val ids = AppGraph.followRepository.observeAll().first().map { it.id }
            if (ids.isNotEmpty()) AppGraph.followRepository.deleteSelected(ids)
        }
    }

    private fun VodFollow.toRowModel(): FollowRowModel = FollowRowModel(
        id = id,
        cid = cid,
        sourceKey = sourceKey,
        vodId = vodId,
        name = name,
        pic = pic,
        updateDays = updateDays,
        updateHour = updateHour,
        addedTime = addedTime,
    )
}
