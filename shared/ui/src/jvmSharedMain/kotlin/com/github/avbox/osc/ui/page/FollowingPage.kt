package com.github.avbox.osc.ui.page

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.github.avbox.osc.bean.TmdbPosterCache
import com.github.avbox.osc.ui.WindowSize
import com.github.avbox.osc.ui.components.AppTopBarScaffold
import com.github.avbox.osc.ui.components.LoadState
import com.github.avbox.osc.ui.components.LoadStateOverlay
import com.github.avbox.osc.ui.components.LoadStateOverlayData
import com.github.avbox.osc.ui.components.ProvideTmdbPosterLookup
import com.github.avbox.osc.ui.components.WeekdayChip
import com.github.avbox.osc.ui.components.WeekdayRes
import com.github.avbox.osc.ui.components.motionEffectsSpec
import com.github.avbox.osc.ui.components.motionSpatialSpec
import com.github.avbox.osc.ui.platform.PlatformBackHandler
import com.github.avbox.osc.ui.uniqueLazyKeys
import com.github.avbox.osc.util.VodKeys
import com.github.avbox.shared.ui.resources.*
import org.jetbrains.compose.resources.stringResource

@Composable
fun FollowingPage(
    state: FollowingUiState,
    actions: FollowingUiActions,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    tmdbLookup: TmdbPosterCache? = null,
) {
    val navStart = contentPadding.calculateStartPadding(LocalLayoutDirection.current)
    val navBottom = contentPadding.calculateBottomPadding()
    val effectsSpec = motionEffectsSpec<Float>()
    val spatialSpec = motionSpatialSpec<Float>()

    val listState = rememberLazyGridState()
    var deleteDialog by remember { mutableStateOf(false) }
    var singleDelete by remember { mutableStateOf<FollowRowModel?>(null) }
    var clearDialog by remember { mutableStateOf(false) }

    val items = state.items
    val follows = remember(items) { items.map { it.follow } }
    val visible = remember(items, state.selectedDay) { FollowListRules.visible(items, state.selectedDay) }

    val followingOverlay = when {
        state.loading -> LoadStateOverlayData(state = LoadState.Loading)
        items.isEmpty() -> LoadStateOverlayData(
            state = LoadState.Empty,
            emptyText = stringResource(Res.string.following_empty),
            emptyIconRes = Res.drawable.ic_tab_following,
        )

        else -> null
    }

    PlatformBackHandler(enabled = state.editMode) { actions.onExitEdit() }
    LaunchedEffect(follows) { actions.onPruneSelection(follows.map { it.id }.toSet()) }
    LaunchedEffect(state.selectedDay) { if (visible.isNotEmpty()) listState.scrollToItem(0) }

    AppTopBarScaffold(
        collapseEnabled = false,
        topBarStartInset = navStart,
        titleContent = {
            Text(
                text = stringResource(Res.string.tab_following),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        },
        actions = {
            AnimatedContent(
                targetState = state.editMode,
                transitionSpec = {
                    (fadeIn(animationSpec = effectsSpec) +
                        scaleIn(initialScale = 0.8f, animationSpec = spatialSpec))
                        .togetherWith(fadeOut(animationSpec = effectsSpec))
                },
                label = "followingTopAction",
            ) { managing ->
                FollowingTopActions(
                    managing = managing,
                    canEdit = items.isNotEmpty(),
                    deleteEnabled = state.selected.isNotEmpty(),
                    onExitEdit = actions.onExitEdit,
                    onEnterEdit = actions.onEnterEdit,
                    onDeleteSelected = { deleteDialog = true },
                    onClearAll = { clearDialog = true },
                )
            }
        },
    ) { topPad, _ ->
        FollowingBody(
            state = state,
            actions = actions,
            visible = visible,
            listState = listState,
            navStart = navStart,
            navBottom = navBottom,
            topPad = topPad,
            overlay = followingOverlay,
            tmdbLookup = tmdbLookup,
            onRequestDelete = { singleDelete = it },
        )
    }

    FollowingDeleteDialogs(
        deleteSelectedVisible = deleteDialog,
        removing = singleDelete,
        clearVisible = clearDialog,
        selectedCount = state.selected.size,
        onDeleteSelected = actions.onDeleteSelected,
        onDeleteItem = actions.onDeleteItem,
        onClearAll = actions.onClearAll,
        onDismissDeleteSelected = { deleteDialog = false },
        onDismissRemoving = { singleDelete = null },
        onDismissClear = { clearDialog = false },
    )
}

@Composable
private fun FollowingTopActions(
    managing: Boolean,
    canEdit: Boolean,
    deleteEnabled: Boolean,
    onExitEdit: () -> Unit,
    onEnterEdit: (Int?) -> Unit,
    onDeleteSelected: () -> Unit,
    onClearAll: () -> Unit,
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
                enabled = deleteEnabled,
                onClick = onDeleteSelected,
            )
        } else if (canEdit) {
            ManageActionIcon(
                iconRes = Res.drawable.ic_edit,
                contentDescription = stringResource(Res.string.common_edit),
                onClick = { onEnterEdit(null) },
            )
            ManageActionIcon(
                iconRes = Res.drawable.ic_delete,
                contentDescription = stringResource(Res.string.following_clear),
                onClick = onClearAll,
            )
        }
    }
}

@Composable
private fun FollowingBody(
    state: FollowingUiState,
    actions: FollowingUiActions,
    visible: List<FollowEntry>,
    listState: LazyGridState,
    navStart: Dp,
    navBottom: Dp,
    topPad: Dp,
    overlay: LoadStateOverlayData?,
    tmdbLookup: TmdbPosterCache?,
    onRequestDelete: (FollowRowModel) -> Unit,
) {
    val effectsSpec = motionEffectsSpec<Float>()
    val placementSpec = motionSpatialSpec<IntOffset>()
    val items = state.items
    val dayLabels = WeekdayRes.map { stringResource(it) }

    Column(modifier = Modifier.fillMaxSize()) {
        if (items.isNotEmpty()) {
            WeekdayFilterBar(
                topPad = topPad,
                navStart = navStart,
                items = items,
                today = state.today,
                selectedDay = state.selectedDay,
                onSelectDay = actions.onSelectDay,
            )
            val currentDay = state.selectedDay
            Text(
                text = if (currentDay == null) {
                    stringResource(Res.string.following_section_week, visible.size)
                } else {
                    stringResource(Res.string.following_section_day, dayLabels[currentDay], visible.size)
                },
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 24.dp + navStart, end = 24.dp, top = 12.dp, bottom = 4.dp),
            )
        }
        when {
            state.loading -> Box(modifier = Modifier.fillMaxSize())

            items.isEmpty() -> Box(modifier = Modifier.fillMaxSize())

            visible.isEmpty() -> Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = stringResource(Res.string.following_day_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(onClick = { actions.onSelectDay(null) }) {
                    Text(stringResource(Res.string.following_view_week))
                }
            }

            else -> BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val columns = WindowSize.rowColumns((maxWidth - 48.dp - navStart).value.toInt(), 3)
                val itemKeys = remember(visible) { visible.uniqueLazyKeys { it.follow.id.toString() } }
                val body: @Composable () -> Unit = {
                    LazyVerticalGrid(
                        state = listState,
                        columns = GridCells.Fixed(columns),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 24.dp + navStart,
                            end = 24.dp,
                            top = 8.dp,
                            bottom = 8.dp + navBottom,
                        ),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        itemsIndexed(visible, key = { index, _ -> itemKeys.getOrElse(index) { "__idx_$index" } }) { _, entry ->
                            val follow = entry.follow
                            FollowRow(
                                follow = follow,
                                history = entry.history,
                                totalEpisodes = state.episodeTotals[VodKeys.of(follow.sourceKey, follow.vodId)],
                                playedPercent = state.playedPercents[VodKeys.of(follow.sourceKey, follow.vodId)],
                                watched = FollowListRules.isWatched(entry, state.selectedDay),
                                editMode = state.editMode,
                                selected = follow.id in state.selected,
                                selectedDay = state.selectedDay,
                                today = state.today,
                                modifier = Modifier.animateItem(
                                    fadeInSpec = effectsSpec,
                                    placementSpec = placementSpec,
                                    fadeOutSpec = effectsSpec,
                                ),
                                onClick = {
                                    if (state.editMode) {
                                        actions.onToggleSelected(follow.id)
                                    } else {
                                        actions.onOpenItem(follow)
                                    }
                                },
                                onLongClick = {
                                    if (state.editMode) actions.onToggleSelected(follow.id) else onRequestDelete(follow)
                                },
                                onWatchedChange = { actions.onSetWatched(follow.id, it) },
                            )
                        }
                    }
                }
                if (tmdbLookup != null) {
                    ProvideTmdbPosterLookup(tmdbLookup) { body() }
                } else {
                    body()
                }
            }
        }
    }
    LoadStateOverlay(
        data = overlay,
        modifier = Modifier.fillMaxSize(),
    )
}

@Composable
private fun FollowingDeleteDialogs(
    deleteSelectedVisible: Boolean,
    removing: FollowRowModel?,
    clearVisible: Boolean,
    selectedCount: Int,
    onDeleteSelected: () -> Unit,
    onDeleteItem: (Int) -> Unit,
    onClearAll: () -> Unit,
    onDismissDeleteSelected: () -> Unit,
    onDismissRemoving: () -> Unit,
    onDismissClear: () -> Unit,
) {
    if (deleteSelectedVisible) {
        ConfirmDeleteDialog(
            title = stringResource(Res.string.common_delete_selected),
            text = stringResource(Res.string.following_delete_selected_message, selectedCount),
            onConfirm = {
                onDeleteSelected()
                onDismissDeleteSelected()
            },
            onDismiss = onDismissDeleteSelected,
        )
    }

    if (removing != null) {
        ConfirmDeleteDialog(
            title = stringResource(Res.string.common_delete),
            text = stringResource(Res.string.following_remove_message, removing.name.orEmpty()),
            onConfirm = {
                onDeleteItem(removing.id)
                onDismissRemoving()
            },
            onDismiss = onDismissRemoving,
        )
    }

    if (clearVisible) {
        ConfirmDeleteDialog(
            title = stringResource(Res.string.following_clear),
            text = stringResource(Res.string.following_clear_message),
            onConfirm = {
                onClearAll()
                onDismissClear()
            },
            onDismiss = onDismissClear,
        )
    }
}

@Composable
private fun WeekdayFilterBar(
    topPad: Dp,
    navStart: Dp,
    items: List<FollowEntry>,
    today: Int,
    selectedDay: Int?,
    onSelectDay: (Int?) -> Unit,
) {
    val counts = remember(items) { FollowListRules.dayCounts(items) }
    val labels = WeekdayRes.map { stringResource(it) }
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 24.dp + navStart, end = 24.dp, top = topPad + 8.dp),
    ) {
        WeekdayChip(
            label = stringResource(Res.string.following_week),
            selected = selectedDay == null,
            onClick = { onSelectDay(null) },
            modifier = Modifier.weight(1f),
        )
        labels.forEachIndexed { index, label ->
            WeekdayChip(
                label = label,
                selected = selectedDay == index,
                badgeCount = counts[index] ?: 0,
                todayOutline = index == today,
                onClick = { onSelectDay(index) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}
