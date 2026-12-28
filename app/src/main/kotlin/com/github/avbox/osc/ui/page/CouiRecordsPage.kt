package com.github.avbox.osc.ui.page

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.github.avbox.osc.bean.TmdbPosterCache
import com.github.avbox.osc.bean.VodInfo
import com.github.avbox.osc.ui.components.LoadState
import com.github.avbox.osc.ui.components.LoadStateOverlayData
import com.github.avbox.osc.ui.components.ProvideTmdbPosterLookup
import com.github.avbox.osc.ui.components.couiSettingsPageColors
import com.github.avbox.osc.ui.components.motionEffectsSpec
import com.github.avbox.osc.ui.components.motionSpatialSpec
import com.github.avbox.osc.ui.platform.PlatformBackHandler
import com.github.avbox.osc.ui.platform.statusBarInsetsIgnoringVisibility
import com.github.avbox.shared.ui.resources.*
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.dialog.CouiDialogMaterial
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Scaffold
import com.itos.coui.segmentbutton.CouiSegmentedControlDefaults
import com.itos.coui.segmentbutton.SegmentedControl
import com.itos.coui.theme.CouiTheme
import com.itos.coui.theme.LocalCouiTextStyle
import com.itos.coui.topappbar.CouiTopAppBarDefaults
import com.itos.coui.topappbar.LargeTopAppBar
import com.itos.coui.topappbar.TopAppBarButton
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

private enum class CouiRecordsMode {
    History,
    Collect,
}

private val RecordsModeSelectorTopGap = CouiPageDefaults.groupSpacing

private val RecordsModeSelectorBottomGap = 12.dp

private sealed interface CouiRecordsDialog {
    data object ClearHistory : CouiRecordsDialog
    data object ClearCollect : CouiRecordsDialog
    data class DeleteSelectedHistory(val count: Int) : CouiRecordsDialog
    data class DeleteSelectedCollect(val count: Int) : CouiRecordsDialog
    data class DeleteHistoryItem(val item: VodInfo) : CouiRecordsDialog
    data class DeleteCollectItem(val item: CollectRowModel) : CouiRecordsDialog
}

@Composable
fun CouiRecordsPage(
    state: RecordsUiState,
    actions: RecordsUiActions,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    historyLookup: TmdbPosterCache? = null,
    collectLookup: TmdbPosterCache? = null,
    backdrop: CouiBackdrop,
) {
    val navStart = contentPadding.calculateStartPadding(LocalLayoutDirection.current)
    val navBottom = contentPadding.calculateBottomPadding()
    val effectsSpec = motionEffectsSpec<Float>()
    val spatialSpec = motionSpatialSpec<Float>()
    val slideSpec = motionSpatialSpec<IntOffset>()

    var mode by rememberSaveable { mutableStateOf(CouiRecordsMode.History) }
    var dialog by remember { mutableStateOf<CouiRecordsDialog?>(null) }
    var lastDialog by remember { mutableStateOf<CouiRecordsDialog?>(null) }

    val historyListState = rememberLazyGridState()
    val collectListState = rememberLazyGridState()

    val isHistory = mode == CouiRecordsMode.History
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

    LaunchedEffect(dialog) {
        if (dialog != null) lastDialog = dialog
    }

    val historyFirstKey = state.historyItems.firstOrNull()?.let(::historyKey)
    val collectFirstKey = state.collectItems.firstOrNull()?.id
    var lastHistoryFirstKey by remember { mutableStateOf(historyFirstKey) }
    var lastCollectFirstKey by remember { mutableStateOf(collectFirstKey) }

    SideEffect {
        if (isHistory) {
            if (historyFirstKey != null && historyFirstKey != lastHistoryFirstKey &&
                historyListState.firstVisibleItemIndex == 0 &&
                historyListState.firstVisibleItemScrollOffset == 0
            ) {
                historyListState.requestScrollToItem(0)
            }
            lastHistoryFirstKey = historyFirstKey
        } else {
            if (collectFirstKey != null && collectFirstKey != lastCollectFirstKey &&
                collectListState.firstVisibleItemIndex == 0 &&
                collectListState.firstVisibleItemScrollOffset == 0
            ) {
                collectListState.requestScrollToItem(0)
            }
            lastCollectFirstKey = collectFirstKey
        }
    }

    val dark = CouiTheme.isDark
    val pageColors = couiSettingsPageColors(dark)
    val density = LocalDensity.current
    val scrollBehavior = CouiTopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val topBarInsets = statusBarInsetsIgnoringVisibility().union(WindowInsets.displayCutout)

    Scaffold(
        backdrop = backdrop,
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = pageColors.background,
        windowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Column(modifier = Modifier.fillMaxWidth()) {
                LargeTopAppBar(
                    modifier = Modifier.padding(start = navStart),
                    title = {
                        BasicText(
                            text = stringResource(Res.string.tab_records),
                            style = LocalCouiTextStyle.current,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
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
                                        CouiRecordsDialog.DeleteSelectedHistory(state.historySelected.size)
                                    } else {
                                        CouiRecordsDialog.DeleteSelectedCollect(state.collectSelected.size)
                                    }
                                },
                                onEnterEdit = {
                                    if (isHistory) actions.enterHistoryEdit() else actions.enterCollectEdit()
                                },
                                onClear = {
                                    dialog = if (isHistory) {
                                        CouiRecordsDialog.ClearHistory
                                    } else {
                                        CouiRecordsDialog.ClearCollect
                                    }
                                },
                            )
                        }
                    },
                    scrollBehavior = scrollBehavior,
                    dark = dark,
                    colors = CouiTopAppBarDefaults.colors(
                        backgroundColor = pageColors.background,
                        titleColor = pageColors.title,
                        actionIconColor = pageColors.title,
                        dark = dark,
                    ),
                    windowInsets = topBarInsets,
                    bottomExtension = RecordsModeSelectorTopGap +
                        CouiSegmentedControlDefaults.height +
                        RecordsModeSelectorBottomGap,
                )
                SegmentedControl(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = 16.dp + navStart,
                            end = 16.dp,
                            top = RecordsModeSelectorTopGap,
                            bottom = RecordsModeSelectorBottomGap,
                        ),
                    labels = listOf(
                        stringResource(Res.string.history_title),
                        stringResource(Res.string.common_collect),
                    ),
                    selectedIndex = if (isHistory) 0 else 1,
                    onSelected = { index ->
                        mode = if (index == 0) CouiRecordsMode.History else CouiRecordsMode.Collect
                    },
                    backdrop = backdrop,
                    dark = dark,
                    commitOnRelease = true,
                )
            }
        },
    ) { padding ->
        val currentPadding = remember(scrollBehavior, padding, density) {
            scrollBehavior.state.contentPadding(padding, density)
        }
        Box(modifier = Modifier.fillMaxSize()) {
            AnimatedContent(
                targetState = mode,
                modifier = Modifier.fillMaxSize(),
                transitionSpec = {
                    val toRight = targetState == CouiRecordsMode.Collect
                    (
                        slideInHorizontally(slideSpec) { full ->
                            if (toRight) full / 4 else -full / 4
                        } + fadeIn(animationSpec = effectsSpec)
                        ).togetherWith(
                        slideOutHorizontally(slideSpec) { full ->
                            if (toRight) -full / 4 else full / 4
                        } + fadeOut(animationSpec = effectsSpec)
                    )
                },
                label = "recordsSegment",
            ) { m ->
                when (m) {
                    CouiRecordsMode.History -> HistoryPane(
                        state = state,
                        actions = actions,
                        listState = historyListState,
                        contentPadding = currentPadding,
                        navStart = navStart,
                        navBottom = navBottom,
                        lookup = historyLookup,
                        onRequestDelete = { dialog = CouiRecordsDialog.DeleteHistoryItem(it) },
                    )

                    CouiRecordsMode.Collect -> CollectPane(
                        state = state,
                        actions = actions,
                        listState = collectListState,
                        contentPadding = currentPadding,
                        navStart = navStart,
                        navBottom = navBottom,
                        lookup = collectLookup,
                        onRequestDelete = { dialog = CouiRecordsDialog.DeleteCollectItem(it) },
                    )
                }
            }
            CouiLoadStateOverlay(
                data = overlayData,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(remember(currentPadding) { CouiTopOnlyPadding(currentPadding) }),
            )
        }
    }

    RecordsDeleteDialog(
        dialog = dialog,
        lastDialog = lastDialog,
        state = state,
        actions = actions,
        dark = dark,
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
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (managing) {
            TopAppBarButton(onClick = onExitEdit) {
                Icon(
                    painter = painterResource(Res.drawable.ic_check),
                    contentDescription = stringResource(Res.string.common_done),
                    modifier = Modifier.size(24.dp),
                )
            }
            TopAppBarButton(onClick = onDeleteSelected, enabled = selectedCount > 0) {
                Icon(
                    painter = painterResource(Res.drawable.ic_delete),
                    contentDescription = stringResource(Res.string.common_delete_selected),
                    modifier = Modifier.size(24.dp),
                )
            }
        } else if (canEdit) {
            TopAppBarButton(onClick = onEnterEdit) {
                Icon(
                    painter = painterResource(Res.drawable.ic_edit),
                    contentDescription = stringResource(Res.string.common_edit),
                    modifier = Modifier.size(24.dp),
                )
            }
            TopAppBarButton(onClick = onClear) {
                Icon(
                    painter = painterResource(Res.drawable.ic_delete),
                    contentDescription = if (isHistory) {
                        stringResource(Res.string.history_clear)
                    } else {
                        stringResource(Res.string.collect_clear)
                    },
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}

@Composable
private fun HistoryPane(
    state: RecordsUiState,
    actions: RecordsUiActions,
    listState: LazyGridState,
    contentPadding: PaddingValues,
    navStart: Dp,
    navBottom: Dp,
    lookup: TmdbPosterCache?,
    onRequestDelete: (VodInfo) -> Unit,
) {
    if (state.historyLoading || state.historyIncognito) return
    val body: @Composable () -> Unit = {
        CouiRecordsHistoryGrid(
            items = state.historyItems,
            episodeTotals = state.episodeTotals,
            playedPercents = state.playedPercents,
            placementAnim = state.historyPlacementAnim,
            listState = listState,
            editMode = state.historyEdit,
            selected = state.historySelected,
            onToggleSelected = actions.toggleHistorySelected,
            onRequestDelete = onRequestDelete,
            onOpenItem = actions.openHistoryItem,
            contentPadding = contentPadding,
            navStart = navStart,
            navBottom = navBottom,
        )
    }
    if (lookup != null) {
        ProvideTmdbPosterLookup(lookup) { body() }
    } else {
        body()
    }
}

@Composable
private fun CollectPane(
    state: RecordsUiState,
    actions: RecordsUiActions,
    listState: LazyGridState,
    contentPadding: PaddingValues,
    navStart: Dp,
    navBottom: Dp,
    lookup: TmdbPosterCache?,
    onRequestDelete: (CollectRowModel) -> Unit,
) {
    if (state.collectLoading) return
    val body: @Composable () -> Unit = {
        CouiRecordsCollectGrid(
            items = state.collectItems,
            placementAnim = state.collectPlacementAnim,
            unavailableKeys = state.collectUnavailable,
            columns = state.collectColumns,
            listState = listState,
            editMode = state.collectEdit,
            selected = state.collectSelected,
            onToggleSelected = actions.toggleCollectSelected,
            onRequestDelete = onRequestDelete,
            onOpenItem = actions.openCollectItem,
            contentPadding = contentPadding,
            navStart = navStart,
            navBottom = navBottom,
        )
    }
    if (lookup != null) {
        ProvideTmdbPosterLookup(lookup) { body() }
    } else {
        body()
    }
}

@Composable
private fun RecordsDeleteDialog(
    dialog: CouiRecordsDialog?,
    lastDialog: CouiRecordsDialog?,
    state: RecordsUiState,
    actions: RecordsUiActions,
    dark: Boolean,
    onDismiss: () -> Unit,
) {
    val active = dialog ?: lastDialog
    CouiConfirmDialog(
        visible = dialog != null,
        onDismissRequest = onDismiss,
        dark = dark,
        title = when (active) {
            null -> null
            CouiRecordsDialog.ClearHistory -> stringResource(Res.string.history_clear)
            CouiRecordsDialog.ClearCollect -> stringResource(Res.string.collect_clear)
            is CouiRecordsDialog.DeleteSelectedHistory -> stringResource(Res.string.common_delete_selected)
            is CouiRecordsDialog.DeleteSelectedCollect -> stringResource(Res.string.common_delete_selected)
            is CouiRecordsDialog.DeleteHistoryItem -> stringResource(Res.string.history_delete_title)
            is CouiRecordsDialog.DeleteCollectItem -> stringResource(Res.string.detail_uncollect)
        },
        message = when (active) {
            null -> null
            CouiRecordsDialog.ClearHistory -> stringResource(Res.string.history_clear_message)
            CouiRecordsDialog.ClearCollect -> stringResource(Res.string.collect_clear_message)
            is CouiRecordsDialog.DeleteSelectedHistory -> stringResource(
                Res.string.history_delete_selected_message,
                active.count,
            )

            is CouiRecordsDialog.DeleteSelectedCollect -> stringResource(
                Res.string.collect_delete_selected_message,
                active.count,
            )

            is CouiRecordsDialog.DeleteHistoryItem -> stringResource(
                Res.string.history_delete_message,
                active.item.name ?: stringResource(Res.string.common_unnamed),
            )

            is CouiRecordsDialog.DeleteCollectItem -> stringResource(
                Res.string.collect_uncollect_message,
                active.item.name ?: stringResource(Res.string.common_unnamed),
            )
        },
        confirmText = stringResource(Res.string.common_delete),
        dismissText = stringResource(Res.string.common_cancel),
        onConfirm = {
            when (active) {
                null -> Unit
                CouiRecordsDialog.ClearHistory -> actions.clearHistory()
                CouiRecordsDialog.ClearCollect -> actions.clearCollect()
                is CouiRecordsDialog.DeleteSelectedHistory -> {
                    val targets = state.historyItems.filter { historyKey(it) in state.historySelected }
                    actions.deleteHistoryItems(targets)
                    actions.exitEdit()
                }

                is CouiRecordsDialog.DeleteSelectedCollect -> {
                    val targets = state.collectItems.filter { it.id in state.collectSelected }
                    actions.deleteCollectItems(targets)
                    actions.exitEdit()
                }

                is CouiRecordsDialog.DeleteHistoryItem -> actions.deleteHistoryItems(listOf(active.item))
                is CouiRecordsDialog.DeleteCollectItem -> actions.deleteCollectItems(listOf(active.item))
            }
            onDismiss()
        },
        onDismiss = onDismiss,
    )
}
