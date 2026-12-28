package com.github.avbox.osc.ui.page

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.github.avbox.osc.bean.TmdbPosterCache
import com.github.avbox.osc.bean.VodInfo
import com.github.avbox.osc.ui.components.AppTopBarScaffold
import com.github.avbox.osc.ui.components.CapsuleSegmentedButton
import com.github.avbox.osc.ui.components.LoadState
import com.github.avbox.osc.ui.components.LoadStateOverlay
import com.github.avbox.osc.ui.components.LoadStateOverlayData
import com.github.avbox.osc.ui.components.ProvideTmdbPosterLookup
import com.github.avbox.osc.ui.components.SegmentOption
import com.github.avbox.osc.ui.components.SegmentStyle
import com.github.avbox.osc.ui.components.motionEffectsSpec
import com.github.avbox.osc.ui.components.motionSpatialSpec
import com.github.avbox.osc.ui.platform.PlatformBackHandler
import com.github.avbox.shared.ui.resources.*
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

private enum class RecordsMode {
    History,
    Collect,
}

private sealed interface RecordsDialog {
    data object ClearHistory : RecordsDialog
    data object ClearCollect : RecordsDialog
    data object DeleteSelectedHistory : RecordsDialog
    data object DeleteSelectedCollect : RecordsDialog
    data class DeleteHistoryItem(val item: VodInfo) : RecordsDialog
    data class DeleteCollectItem(val item: CollectRowModel) : RecordsDialog
}

@Immutable
data class RecordsUiState(
    val historyItems: List<VodInfo> = emptyList(),
    val historyIncognito: Boolean = false,
    val historyLoading: Boolean = true,
    val episodeTotals: Map<String, Int> = emptyMap(),
    val playedPercents: Map<String, Int> = emptyMap(),
    val historyPlacementAnim: Boolean = false,
    val historyEdit: Boolean = false,
    val historySelected: Set<String> = emptySet(),
    val collectItems: List<CollectRowModel> = emptyList(),
    val collectLoading: Boolean = true,
    val collectPlacementAnim: Boolean = false,
    val collectUnavailable: Set<String> = emptySet(),
    val collectColumns: Int = 3,
    val collectEdit: Boolean = false,
    val collectSelected: Set<Int> = emptySet(),
)

@Immutable
data class RecordsUiActions(
    val exitEdit: () -> Unit,
    val enterHistoryEdit: () -> Unit,
    val enterCollectEdit: () -> Unit,
    val toggleHistorySelected: (String) -> Unit,
    val toggleCollectSelected: (Int) -> Unit,
    val pruneHistorySelection: (Set<String>) -> Unit,
    val pruneCollectSelection: (Set<Int>) -> Unit,
    val deleteHistoryItems: (List<VodInfo>) -> Unit,
    val deleteCollectItems: (List<CollectRowModel>) -> Unit,
    val clearHistory: () -> Unit,
    val clearCollect: () -> Unit,
    val openHistoryItem: (VodInfo) -> Unit,
    val openCollectItem: (CollectRowModel) -> Unit,
)

@Composable
fun RecordsPage(
    state: RecordsUiState,
    actions: RecordsUiActions,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    historyLookup: TmdbPosterCache? = null,
    collectLookup: TmdbPosterCache? = null,
    scrollToTopSignal: Int = 0,
) {
    val navStart = contentPadding.calculateStartPadding(LocalLayoutDirection.current)
    val navBottom = contentPadding.calculateBottomPadding()
    val effectsSpec = motionEffectsSpec<Float>()
    val spatialSpec = motionSpatialSpec<Float>()
    val slideSpec = motionSpatialSpec<IntOffset>()

    var mode by rememberSaveable { mutableStateOf(RecordsMode.History) }
    var dialog by remember { mutableStateOf<RecordsDialog?>(null) }

    val historyListState = rememberLazyGridState()
    val collectListState = rememberLazyGridState()

    val isHistory = mode == RecordsMode.History
    val editState = recordsEditState(state, isHistory)
    val editing = editState.editing
    val canEdit = editState.canEdit
    val selectedCount = editState.selectedCount

    val overlayData = recordsOverlayData(state, isHistory)

    PlatformBackHandler(enabled = editing) { actions.exitEdit() }

    LaunchedEffect(mode) {
        actions.exitEdit()
        dialog = null
    }

    LaunchedEffect(state.historyItems) {
        actions.pruneHistorySelection(state.historyItems.map { historyKey(it) }.toSet())
    }

    LaunchedEffect(state.collectItems) {
        actions.pruneCollectSelection(state.collectItems.map { it.id }.toSet())
    }

    var historyScrollPending by remember { mutableStateOf(false) }

    LaunchedEffect(scrollToTopSignal) {
        if (scrollToTopSignal > 0) historyScrollPending = true
    }

    LaunchedEffect(mode, historyScrollPending) {
        if (mode == RecordsMode.History && historyScrollPending) {
            historyScrollPending = false
            if (state.historyItems.isNotEmpty()) historyListState.animateScrollToItem(0)
        }
    }

    AppTopBarScaffold(
        collapseEnabled = false,
        topBarStartInset = navStart,
        titleContent = {
            Text(
                text = stringResource(Res.string.tab_records),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        },
        actions = {
            AnimatedContent(
                targetState = editing && canEdit,
                transitionSpec = {
                    (fadeIn(animationSpec = effectsSpec) +
                        scaleIn(initialScale = 0.8f, animationSpec = spatialSpec))
                        .togetherWith(fadeOut(animationSpec = effectsSpec))
                },
                label = "recordsTopAction",
            ) { managing ->
                RecordsTopActions(
                    managing = managing,
                    canEdit = canEdit,
                    isHistory = isHistory,
                    selectedCount = selectedCount,
                    onExitEdit = actions.exitEdit,
                    onDeleteSelected = {
                        dialog = if (isHistory) {
                            RecordsDialog.DeleteSelectedHistory
                        } else {
                            RecordsDialog.DeleteSelectedCollect
                        }
                    },
                    onEnterEdit = {
                        if (isHistory) actions.enterHistoryEdit() else actions.enterCollectEdit()
                    },
                    onClear = {
                        dialog = if (isHistory) RecordsDialog.ClearHistory else RecordsDialog.ClearCollect
                    },
                )
            }
        },
    ) { topPad, _ ->
        Column(modifier = Modifier.fillMaxSize()) {
            RecordsModeTabs(
                mode = mode,
                onSelect = { mode = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 24.dp + navStart, end = 24.dp, top = topPad + 8.dp),
            )
            AnimatedContent(
                targetState = mode,
                transitionSpec = {
                    val toRight = targetState == RecordsMode.Collect
                    (
                        slideInHorizontally(slideSpec) { full ->
                            if (toRight) full / 4 else -full / 4
                        } + fadeIn(effectsSpec)
                        ).togetherWith(
                        slideOutHorizontally(slideSpec) { full ->
                            if (toRight) -full / 4 else full / 4
                        } + fadeOut(effectsSpec)
                    )
                },
                label = "recordsSegment",
            ) { m ->
                when (m) {
                    RecordsMode.History -> {
                        val body: @Composable () -> Unit = {
                            HistoryTab(
                                items = state.historyItems,
                                loading = state.historyLoading,
                                episodeTotals = state.episodeTotals,
                                playedPercents = state.playedPercents,
                                incognito = state.historyIncognito,
                                placementAnim = state.historyPlacementAnim,
                                listState = historyListState,
                                editMode = state.historyEdit,
                                selected = state.historySelected,
                                onToggleSelected = actions.toggleHistorySelected,
                                onRequestDelete = { dialog = RecordsDialog.DeleteHistoryItem(it) },
                                onOpenItem = actions.openHistoryItem,
                                navStart = navStart,
                                navBottom = navBottom,
                            )
                        }
                        if (historyLookup != null) {
                            ProvideTmdbPosterLookup(historyLookup) { body() }
                        } else {
                            body()
                        }
                    }

                    RecordsMode.Collect -> {
                        val body: @Composable () -> Unit = {
                            CollectTab(
                                items = state.collectItems,
                                loading = state.collectLoading,
                                placementAnim = state.collectPlacementAnim,
                                unavailableKeys = state.collectUnavailable,
                                columns = state.collectColumns,
                                listState = collectListState,
                                editMode = state.collectEdit,
                                selected = state.collectSelected,
                                onToggleSelected = actions.toggleCollectSelected,
                                onRequestDelete = { dialog = RecordsDialog.DeleteCollectItem(it) },
                                onOpenItem = actions.openCollectItem,
                                navStart = navStart,
                                navBottom = navBottom,
                            )
                        }
                        if (collectLookup != null) {
                            ProvideTmdbPosterLookup(collectLookup) { body() }
                        } else {
                            body()
                        }
                    }
                }
            }
        }
        LoadStateOverlay(
            data = overlayData,
            modifier = Modifier.fillMaxSize(),
        )
    }

    RecordsDeleteDialog(
        dialog = dialog,
        state = state,
        actions = actions,
        onDismiss = { dialog = null },
    )
}

@Composable
private fun recordsOverlayData(state: RecordsUiState, isHistory: Boolean): LoadStateOverlayData? =
    when (recordsEmptyKind(state, isHistory)) {
        RecordsEmptyKind.HistoryIncognito -> LoadStateOverlayData(
            state = LoadState.Empty,
            emptyText = stringResource(Res.string.history_incognito),
            emptyIconRes = Res.drawable.ic_empty_record,
        )

        RecordsEmptyKind.HistoryLoading -> LoadStateOverlayData(state = LoadState.Loading)

        RecordsEmptyKind.HistoryEmpty -> LoadStateOverlayData(
            state = LoadState.Empty,
            emptyText = stringResource(Res.string.history_empty),
            emptyIconRes = Res.drawable.ic_empty_record,
        )

        RecordsEmptyKind.CollectLoading -> LoadStateOverlayData(state = LoadState.Loading)

        RecordsEmptyKind.CollectEmpty -> LoadStateOverlayData(
            state = LoadState.Empty,
            emptyText = stringResource(Res.string.collect_empty),
            emptyIconRes = Res.drawable.ic_empty_record,
        )

        null -> null
    }

@Composable
private fun RecordsTopActions(
    managing: Boolean,
    canEdit: Boolean,
    isHistory: Boolean,
    selectedCount: Int,
    onExitEdit: () -> Unit,
    onDeleteSelected: () -> Unit,
    onEnterEdit: () -> Unit,
    onClear: () -> Unit,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (managing) {
            ManageActionIcon(
                iconRes = Res.drawable.ic_check,
                contentDescription = stringResource(Res.string.common_done),
                onClick = onExitEdit,
            )
            ManageActionIcon(
                iconRes = Res.drawable.ic_delete,
                contentDescription = stringResource(Res.string.common_delete_selected),
                enabled = selectedCount > 0,
                onClick = onDeleteSelected,
            )
        } else if (canEdit) {
            ManageActionIcon(
                iconRes = Res.drawable.ic_edit,
                contentDescription = stringResource(Res.string.common_edit),
                onClick = onEnterEdit,
            )
            ManageActionIcon(
                iconRes = Res.drawable.ic_delete,
                contentDescription = if (isHistory) {
                    stringResource(Res.string.history_clear)
                } else {
                    stringResource(Res.string.collect_clear)
                },
                onClick = onClear,
            )
        }
    }
}

@Composable
private fun RecordsModeTabs(
    mode: RecordsMode,
    onSelect: (RecordsMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    CapsuleSegmentedButton(
        options = listOf(
            SegmentOption(
                label = stringResource(Res.string.history_title),
                value = RecordsMode.History,
                iconPainter = painterResource(Res.drawable.ic_tab_history),
            ),
            SegmentOption(
                label = stringResource(Res.string.common_collect),
                value = RecordsMode.Collect,
                iconPainter = painterResource(Res.drawable.ic_tab_collect),
            ),
        ),
        selectedValue = mode,
        onOptionSelected = onSelect,
        style = SegmentStyle.Track,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        pressMorph = true,
        modifier = modifier,
    )
}

@Composable
private fun RecordsDeleteDialog(
    dialog: RecordsDialog?,
    state: RecordsUiState,
    actions: RecordsUiActions,
    onDismiss: () -> Unit,
) {
    when (val current = dialog) {
        null -> Unit

        RecordsDialog.ClearHistory -> ConfirmDeleteDialog(
            title = stringResource(Res.string.history_clear),
            text = stringResource(Res.string.history_clear_message),
            onConfirm = { actions.clearHistory() },
            onDismiss = onDismiss,
        )

        RecordsDialog.ClearCollect -> ConfirmDeleteDialog(
            title = stringResource(Res.string.collect_clear),
            text = stringResource(Res.string.collect_clear_message),
            onConfirm = { actions.clearCollect() },
            onDismiss = onDismiss,
        )

        RecordsDialog.DeleteSelectedHistory -> ConfirmDeleteDialog(
            title = stringResource(Res.string.common_delete_selected),
            text = stringResource(Res.string.history_delete_selected_message, state.historySelected.size),
            onConfirm = {
                val targets = state.historyItems.filter { historyKey(it) in state.historySelected }
                actions.deleteHistoryItems(targets)
                actions.exitEdit()
            },
            onDismiss = onDismiss,
        )

        RecordsDialog.DeleteSelectedCollect -> ConfirmDeleteDialog(
            title = stringResource(Res.string.common_delete_selected),
            text = stringResource(Res.string.collect_delete_selected_message, state.collectSelected.size),
            onConfirm = {
                val targets = state.collectItems.filter { it.id in state.collectSelected }
                actions.deleteCollectItems(targets)
                actions.exitEdit()
            },
            onDismiss = onDismiss,
        )

        is RecordsDialog.DeleteHistoryItem -> ConfirmDeleteDialog(
            title = stringResource(Res.string.history_delete_title),
            text = stringResource(
                Res.string.history_delete_message,
                current.item.name ?: stringResource(Res.string.common_unnamed),
            ),
            onConfirm = { actions.deleteHistoryItems(listOf(current.item)) },
            onDismiss = onDismiss,
        )

        is RecordsDialog.DeleteCollectItem -> ConfirmDeleteDialog(
            title = stringResource(Res.string.detail_uncollect),
            text = stringResource(
                Res.string.collect_uncollect_message,
                current.item.name ?: stringResource(Res.string.common_unnamed),
            ),
            onConfirm = { actions.deleteCollectItems(listOf(current.item)) },
            onDismiss = onDismiss,
        )
    }
}
