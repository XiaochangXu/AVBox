package com.github.avbox.osc.ui.page

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.avbox.osc.util.SubscribeList
import com.itos.coui.backdrop.CouiBackdrop
import kotlinx.coroutines.launch

@Composable
fun FollowingPageHost(contentPadding: PaddingValues = PaddingValues(0.dp), backdrop: CouiBackdrop) {
    val vm: FollowingViewModel = viewModel()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val items by vm.items.collectAsStateWithLifecycle()
    val loading by vm.loading.collectAsStateWithLifecycle()
    val selectedDay by vm.selectedDay.collectAsStateWithLifecycle()
    val editMode by vm.editMode.collectAsStateWithLifecycle()
    val selected by vm.selected.collectAsStateWithLifecycle()
    val episodeTotals by vm.episodeTotals.collectAsStateWithLifecycle()
    val playedPercents by vm.playedPercents.collectAsStateWithLifecycle()
    val today by vm.today.collectAsStateWithLifecycle()

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refresh() }

    CouiFollowingPage(
        state = FollowingUiState(
            items = items,
            loading = loading,
            today = today,
            selectedDay = selectedDay,
            editMode = editMode,
            selected = selected,
            episodeTotals = episodeTotals,
            playedPercents = playedPercents,
        ),
        actions = FollowingUiActions(
            onSelectDay = { vm.selectDay(it) },
            onEnterEdit = { vm.enterEdit(it) },
            onExitEdit = { vm.exitEdit() },
            onToggleSelected = { vm.toggleSelected(it) },
            onPruneSelection = { vm.pruneSelection(it) },
            onSetWatched = { id, watched -> vm.setWatched(id, watched) },
            onDeleteSelected = { vm.deleteSelected() },
            onDeleteItem = { vm.delete(it) },
            onClearAll = { vm.clearAll() },
            onOpenItem = { follow ->
                val cid = follow.cid.orEmpty()
                when {
                    cid.isEmpty() || cid == vm.currentCid ->
                        context.jumpToDetail(follow.vodId, follow.sourceKey, follow.name, follow.pic)

                    SubscribeList.vodUrls().contains(cid) ->
                        scope.launch {
                            reopenViaSubscription(
                                context = context,
                                cid = cid,
                                sourceKey = follow.sourceKey,
                                vodId = follow.vodId,
                                name = follow.name,
                                pic = follow.pic,
                            )
                        }

                    else -> context.jumpToSearch(follow.name.orEmpty())
                }
            },
        ),
        contentPadding = contentPadding,
        tmdbLookup = vm,
        backdrop = backdrop,
    )
}
