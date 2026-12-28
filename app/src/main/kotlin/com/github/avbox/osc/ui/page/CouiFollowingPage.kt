package com.github.avbox.osc.ui.page

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.avbox.osc.bean.TmdbPosterCache
import com.github.avbox.osc.ui.components.LoadState
import com.github.avbox.osc.ui.components.LoadStateOverlayData
import com.github.avbox.osc.ui.components.ProvideTmdbPosterLookup
import com.github.avbox.osc.ui.components.WeekdayRes
import com.github.avbox.osc.ui.components.couiSettingsPageColors
import com.github.avbox.osc.ui.components.motionEffectsSpec
import com.github.avbox.osc.ui.components.motionSpatialSpec
import com.github.avbox.osc.ui.platform.PlatformBackHandler
import com.github.avbox.osc.ui.platform.statusBarInsetsIgnoringVisibility
import com.github.avbox.shared.ui.resources.*
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.layout.Scaffold
import com.itos.coui.theme.CouiTheme
import com.itos.coui.theme.LocalCouiTextStyle
import com.itos.coui.topappbar.CouiTopAppBarDefaults
import com.itos.coui.topappbar.CouiTopAppBarScrollBehavior
import com.itos.coui.topappbar.LargeTopAppBar
import com.itos.coui.topappbar.TopAppBarButton
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

private sealed interface CouiFollowingDialog {
    data object ClearAll : CouiFollowingDialog
    data class DeleteSelected(val count: Int) : CouiFollowingDialog
    data class DeleteItem(val item: FollowRowModel) : CouiFollowingDialog
}

@Composable
fun CouiFollowingPage(
    state: FollowingUiState,
    actions: FollowingUiActions,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    tmdbLookup: TmdbPosterCache? = null,
    backdrop: CouiBackdrop,
) {
    val navStart = contentPadding.calculateStartPadding(LocalLayoutDirection.current)
    val navBottom = contentPadding.calculateBottomPadding()

    val listState = rememberLazyGridState()
    var dialog by remember { mutableStateOf<CouiFollowingDialog?>(null) }
    var lastDialog by remember { mutableStateOf<CouiFollowingDialog?>(null) }

    val items = state.items
    val follows = remember(items) { items.map { it.follow } }
    val visible = remember(items, state.selectedDay) { FollowListRules.visible(items, state.selectedDay) }

    val overlayData = when {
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
    LaunchedEffect(dialog) {
        if (dialog != null) lastDialog = dialog
    }

    val dark = CouiTheme.isDark
    val pageColors = couiSettingsPageColors(dark)
    val density = LocalDensity.current
    val scrollBehavior = CouiTopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        backdrop = backdrop,
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = pageColors.background,
        windowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            CouiFollowingTopBar(
                state = state,
                actions = actions,
                navStart = navStart,
                scrollBehavior = scrollBehavior,
                onDeleteSelected = { dialog = CouiFollowingDialog.DeleteSelected(state.selected.size) },
                onClearAll = { dialog = CouiFollowingDialog.ClearAll },
            )
        },
    ) { padding ->
        val currentPadding = remember(scrollBehavior, padding, density) {
            scrollBehavior.state.contentPadding(padding, density)
        }
        CouiFollowingContent(
            state = state,
            actions = actions,
            visible = visible,
            listState = listState,
            contentPadding = currentPadding,
            navStart = navStart,
            navBottom = navBottom,
            overlayData = overlayData,
            tmdbLookup = tmdbLookup,
            onRequestDelete = { dialog = CouiFollowingDialog.DeleteItem(it) },
        )
    }

    CouiFollowingDialogHost(
        dialog = dialog,
        lastDialog = lastDialog,
        onDismiss = { dialog = null },
        onConfirm = { target ->
            when (target) {
                CouiFollowingDialog.ClearAll -> actions.onClearAll()
                is CouiFollowingDialog.DeleteSelected -> actions.onDeleteSelected()
                is CouiFollowingDialog.DeleteItem -> actions.onDeleteItem(target.item.id)
            }
            dialog = null
        },
    )
}

@Composable
private fun CouiFollowingTopBar(
    state: FollowingUiState,
    actions: FollowingUiActions,
    navStart: Dp,
    scrollBehavior: CouiTopAppBarScrollBehavior,
    onDeleteSelected: () -> Unit,
    onClearAll: () -> Unit,
) {
    val effectsSpec = motionEffectsSpec<Float>()
    val spatialSpec = motionSpatialSpec<Float>()
    val dark = CouiTheme.isDark
    val pageColors = couiSettingsPageColors(dark)
    val topBarInsets = statusBarInsetsIgnoringVisibility().union(WindowInsets.displayCutout)
    val canEdit = state.items.isNotEmpty()

    LargeTopAppBar(
        modifier = Modifier.padding(start = navStart),
        title = {
            BasicText(
                text = stringResource(Res.string.tab_following),
                style = LocalCouiTextStyle.current,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        actions = {
            AnimatedContent(
                targetState = state.editMode && canEdit,
                transitionSpec = {
                    (fadeIn(animationSpec = effectsSpec) +
                        scaleIn(initialScale = 0.8f, animationSpec = spatialSpec))
                        .togetherWith(fadeOut(animationSpec = effectsSpec))
                },
                label = "followingTopAction",
            ) { managing ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (managing) {
                        TopAppBarButton(onClick = actions.onExitEdit) {
                            Icon(
                                painter = painterResource(Res.drawable.ic_check),
                                contentDescription = stringResource(Res.string.common_done),
                                modifier = Modifier.size(24.dp),
                            )
                        }
                        TopAppBarButton(
                            onClick = onDeleteSelected,
                            enabled = state.selected.isNotEmpty(),
                        ) {
                            Icon(
                                painter = painterResource(Res.drawable.ic_delete),
                                contentDescription = stringResource(Res.string.common_delete_selected),
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    } else if (canEdit) {
                        TopAppBarButton(onClick = { actions.onEnterEdit(null) }) {
                            Icon(
                                painter = painterResource(Res.drawable.ic_edit),
                                contentDescription = stringResource(Res.string.common_edit),
                                modifier = Modifier.size(24.dp),
                            )
                        }
                        TopAppBarButton(onClick = onClearAll) {
                            Icon(
                                painter = painterResource(Res.drawable.ic_delete),
                                contentDescription = stringResource(Res.string.following_clear),
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                }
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
    )
}

@Composable
private fun CouiFollowingContent(
    state: FollowingUiState,
    actions: FollowingUiActions,
    visible: List<FollowEntry>,
    listState: LazyGridState,
    contentPadding: PaddingValues,
    navStart: Dp,
    navBottom: Dp,
    overlayData: LoadStateOverlayData?,
    tmdbLookup: TmdbPosterCache?,
    onRequestDelete: (FollowRowModel) -> Unit,
) {
    val items = state.items
    // 取成局部量：FollowingUiState 在 shared/ui，跨模块的 public 属性无法智能转型。
    val currentDay = state.selectedDay
    val dayLabels = WeekdayRes.map { stringResource(it) }
    val weekLabel = stringResource(Res.string.following_week)
    val sectionText = if (currentDay == null) {
        stringResource(Res.string.following_section_week, visible.size)
    } else {
        stringResource(Res.string.following_section_day, dayLabels[currentDay], visible.size)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        val body: @Composable () -> Unit = {
            CouiFollowGrid(
                visible = visible,
                episodeTotals = state.episodeTotals,
                playedPercents = state.playedPercents,
                today = state.today,
                selectedDay = state.selectedDay,
                editMode = state.editMode,
                selected = state.selected,
                listState = listState,
                contentPadding = contentPadding,
                navStart = navStart,
                navBottom = navBottom,
                dayEmptyText = stringResource(Res.string.following_day_empty),
                weekLabel = weekLabel,
                allowDayEmpty = !state.loading && items.isNotEmpty(),
                header = {
                    if (items.isNotEmpty()) {
                        CouiFollowingHeader(
                            items = items,
                            today = state.today,
                            selectedDay = state.selectedDay,
                            dayLabels = dayLabels,
                            weekLabel = weekLabel,
                            sectionText = sectionText,
                            onSelectDay = actions.onSelectDay,
                        )
                    }
                },
                onSelectDay = actions.onSelectDay,
                onToggleSelected = actions.onToggleSelected,
                onRequestDelete = onRequestDelete,
                onOpenItem = actions.onOpenItem,
                onWatchedChange = actions.onSetWatched,
            )
        }
        if (tmdbLookup != null) {
            ProvideTmdbPosterLookup(tmdbLookup) { body() }
        } else {
            body()
        }
        CouiLoadStateOverlay(
            data = overlayData,
            modifier = Modifier
                .fillMaxSize()
                .padding(remember(contentPadding) { CouiTopOnlyPadding(contentPadding) }),
        )
    }
}

@Composable
private fun CouiFollowingDialogHost(
    dialog: CouiFollowingDialog?,
    lastDialog: CouiFollowingDialog?,
    onDismiss: () -> Unit,
    onConfirm: (CouiFollowingDialog) -> Unit,
) {
    val activeDialog = dialog ?: lastDialog
    CouiConfirmDialog(
        visible = dialog != null,
        onDismissRequest = onDismiss,
        title = when (activeDialog) {
            null -> null
            CouiFollowingDialog.ClearAll -> stringResource(Res.string.following_clear)
            is CouiFollowingDialog.DeleteSelected -> stringResource(Res.string.common_delete_selected)
            is CouiFollowingDialog.DeleteItem -> stringResource(Res.string.common_delete)
        },
        message = when (activeDialog) {
            null -> null
            CouiFollowingDialog.ClearAll -> stringResource(Res.string.following_clear_message)
            is CouiFollowingDialog.DeleteSelected -> stringResource(
                Res.string.following_delete_selected_message,
                activeDialog.count,
            )

            is CouiFollowingDialog.DeleteItem -> stringResource(
                Res.string.following_remove_message,
                activeDialog.item.name.orEmpty(),
            )
        },
        confirmText = stringResource(Res.string.common_delete),
        dismissText = stringResource(Res.string.common_cancel),
        onConfirm = { activeDialog?.let(onConfirm) },
        onDismiss = onDismiss,
    )
}
