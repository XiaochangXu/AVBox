package com.github.avbox.osc.ui.page

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.avbox.osc.util.SubscribeList
import kotlinx.coroutines.launch

@Composable
fun RecordsPageHost(contentPadding: PaddingValues = PaddingValues(0.dp)) {
    val historyVm: HistoryViewModel = viewModel()
    val collectVm: CollectViewModel = viewModel()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val historyItems by historyVm.items.collectAsStateWithLifecycle()
    val historyIncognito by historyVm.incognito.collectAsStateWithLifecycle()
    val historyLoading by historyVm.loading.collectAsStateWithLifecycle()
    val episodeTotals by historyVm.episodeTotals.collectAsStateWithLifecycle()
    val playedPercents by historyVm.playedPercents.collectAsStateWithLifecycle()
    val historyPlacementAnim by historyVm.placementAnim.collectAsStateWithLifecycle()
    val historyEdit by historyVm.editMode.collectAsStateWithLifecycle()
    val historySelected by historyVm.selected.collectAsStateWithLifecycle()
    val scrollSignal by historyVm.scrollSignal.collectAsStateWithLifecycle()

    val collectItems by collectVm.items.collectAsStateWithLifecycle()
    val collectLoading by collectVm.loading.collectAsStateWithLifecycle()
    val collectPlacementAnim by collectVm.placementAnim.collectAsStateWithLifecycle()
    val collectUnavailable by collectVm.unavailableKeys.collectAsStateWithLifecycle()
    val collectColumns by collectVm.collectColumns.collectAsStateWithLifecycle()
    val collectEdit by collectVm.editMode.collectAsStateWithLifecycle()
    val collectSelected by collectVm.selected.collectAsStateWithLifecycle()

    val state = RecordsUiState(
        historyItems = historyItems,
        historyIncognito = historyIncognito,
        historyLoading = historyLoading,
        episodeTotals = episodeTotals,
        playedPercents = playedPercents,
        historyPlacementAnim = historyPlacementAnim,
        historyEdit = historyEdit,
        historySelected = historySelected,
        collectItems = collectItems,
        collectLoading = collectLoading,
        collectPlacementAnim = collectPlacementAnim,
        collectUnavailable = collectUnavailable,
        collectColumns = collectColumns,
        collectEdit = collectEdit,
        collectSelected = collectSelected,
    )

    val actions = RecordsUiActions(
        exitEdit = {
            historyVm.exitEdit()
            collectVm.exitEdit()
        },
        enterHistoryEdit = { historyVm.enterEdit() },
        enterCollectEdit = { collectVm.enterEdit() },
        toggleHistorySelected = { historyVm.toggleSelected(it) },
        toggleCollectSelected = { collectVm.toggleSelected(it) },
        pruneHistorySelection = { historyVm.pruneSelection(it) },
        pruneCollectSelection = { collectVm.pruneSelection(it) },
        deleteHistoryItems = { historyVm.deleteSelected(it) },
        deleteCollectItems = { collectVm.deleteSelected(it) },
        clearHistory = { historyVm.deleteAll() },
        clearCollect = { collectVm.deleteAll() },
        openHistoryItem = { item ->
            context.jumpToDetail(item.id, item.sourceKey, item.name, item.pic)
        },
        openCollectItem = { item ->
            val cid = item.cid.orEmpty()
            when {
                cid.isEmpty() || cid == collectVm.currentCid ->
                    context.jumpToDetail(item.vodId, item.sourceKey, item.name, item.pic, collect = true)

                SubscribeList.vodUrls().contains(cid) ->
                    scope.launch {
                        reopenViaSubscription(
                            context = context,
                            cid = cid,
                            sourceKey = item.sourceKey,
                            vodId = item.vodId,
                            name = item.name,
                            pic = item.pic,
                            collect = true,
                        )
                    }

                else -> context.jumpToSearch(item.name.orEmpty())
            }
        },
    )

    RecordsPage(
        state = state,
        actions = actions,
        contentPadding = contentPadding,
        historyLookup = historyVm,
        collectLookup = collectVm,
        scrollToTopSignal = scrollSignal,
    )
}
