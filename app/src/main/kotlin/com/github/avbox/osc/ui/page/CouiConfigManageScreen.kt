package com.github.avbox.osc.ui.page

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.github.avbox.osc.ui.components.CouiCardShape
import com.github.avbox.osc.ui.components.LoadState
import com.github.avbox.osc.ui.components.LoadStateOverlayData
import com.github.avbox.osc.ui.components.clearFocusOnDrag
import com.github.avbox.osc.ui.components.couiSettingsPageColors
import com.github.avbox.osc.ui.components.motionEffectsSpec
import com.github.avbox.osc.ui.components.motionSpatialSpec
import com.github.avbox.osc.ui.platform.PlatformBackHandler
import com.github.avbox.osc.ui.platform.PlatformToast
import com.github.avbox.osc.ui.platform.navigationBarInsetsIgnoringVisibility
import com.github.avbox.osc.ui.platform.statusBarInsetsIgnoringVisibility
import com.github.avbox.osc.ui.uniqueLazyKeys
import com.github.avbox.osc.util.HistoryHelper
import com.github.avbox.shared.ui.resources.*
import com.itos.coui.checkbox.Checkbox
import com.itos.coui.checkbox.CouiCheckboxDefaults
import com.itos.coui.effect.couiButtonFeedback
import com.itos.coui.input.CouiHapticFeedback
import com.itos.coui.input.performCouiHapticFeedback
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Scaffold
import com.itos.coui.switch.CouiSwitchDefaults
import com.itos.coui.switch.Switch
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText
import com.itos.coui.theme.CouiTheme
import com.itos.coui.theme.LocalCouiTextStyle
import com.itos.coui.topappbar.CouiTopAppBarDefaults
import com.itos.coui.topappbar.LargeTopAppBar
import com.itos.coui.topappbar.TopAppBarButton
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

private val SubscribeCardHorizontalPadding = 16.dp

private val SubscribeCardVerticalPadding = 14.dp

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CouiConfigManageScreen(
    mode: ConfigMode,
    state: ConfigManageUiState,
    actions: ConfigManageUiActions,
    onNavigateBack: () -> Unit,
) {
    val dark = CouiTheme.isDark
    val colors = couiSettingsPageColors(dark)
    val density = LocalDensity.current
    val focusManager = LocalFocusManager.current
    val addSheet = remember { mutableStateOf(false) }
    val repoSheet = remember { mutableStateOf(false) }
    var addName by rememberSaveable { mutableStateOf("") }
    var addUrl by rememberSaveable { mutableStateOf("") }
    val scrollBehavior = CouiTopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val contentInsets = statusBarInsetsIgnoringVisibility()
        .union(navigationBarInsetsIgnoringVisibility())
        .union(WindowInsets.displayCutout)
    val isVod = mode == ConfigMode.Vod
    val isTmdb = mode == ConfigMode.Tmdb
    val currentItems = if (isVod) state.vodItems else state.liveItems
    val editing = state.editTarget

    LaunchedEffect(editing) {
        if (editing != null) {
            addName = editing.name
            addUrl = editing.url
            addSheet.value = true
        }
    }

    LaunchedEffect(state.toastEvent) {
        state.toastEvent?.let {
            PlatformToast.show(it)
            actions.clearToast()
        }
    }

    LaunchedEffect(mode) {
        actions.onModeChanged()
        repoSheet.value = false
    }

    PlatformBackHandler(enabled = state.manageMode) { actions.exitManageMode() }

    val canSwitchRepo = configCanSwitchRepo(
        isVod = isVod,
        isTmdb = isTmdb,
        activeUrl = state.activeUrl,
        liveActiveUrl = state.liveActiveUrl,
        liveApiLineMode = state.liveApiLineMode,
    )

    val repoEntries = if (isVod) HistoryHelper.getApiLines() else HistoryHelper.liveApiLines()

    val repoActiveUrl = if (isVod) state.activeUrl else state.liveActiveUrl

    val noSourceText = stringResource(Res.string.config_no_source)
    val vodBadge = remember(state.vodItems, state.activeUrl, noSourceText) {
        configActiveSubscribeName(state.vodItems, state.activeUrl, noSourceText)
    }

    val configOverlay = if (isVod && currentItems.isEmpty()) {
        LoadStateOverlayData(
            state = LoadState.Empty,
            emptyText = stringResource(Res.string.config_empty_subscribe),
            emptyIconRes = Res.drawable.ic_empty_record,
        )
    } else {
        null
    }

    Scaffold(
        modifier = Modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = colors.background,
        windowInsets = contentInsets,
        topBar = {
            LargeTopAppBar(
                title = {
                    BasicText(
                        text = stringResource(configModeTitleRes(mode)),
                        style = LocalCouiTextStyle.current,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    TopAppBarButton(
                        onClick = { if (state.manageMode) actions.exitManageMode() else onNavigateBack() },
                    ) {
                        Icon(
                            painter = painterResource(Res.drawable.ic_arrow_left),
                            contentDescription = stringResource(Res.string.common_back),
                            modifier = Modifier.size(24.dp),
                        )
                    }
                },
                actions = {
                    val effectsSpec = motionEffectsSpec<Float>()
                    val spatialSpec = motionSpatialSpec<Float>()
                    AnimatedContent(
                        targetState = state.manageMode && currentItems.isNotEmpty() && !isTmdb,
                        transitionSpec = {
                            (fadeIn(animationSpec = effectsSpec) +
                                scaleIn(initialScale = 0.8f, animationSpec = spatialSpec))
                                .togetherWith(fadeOut(animationSpec = effectsSpec))
                        },
                        label = "configTopAction",
                    ) { managing ->
                        ConfigTopActions(
                            managing = managing,
                            isVod = isVod,
                            isTmdb = isTmdb,
                            canSwitchRepo = canSwitchRepo,
                            editEnabled = state.selected.size == 1,
                            deleteEnabled = state.selected.isNotEmpty(),
                            onEdit = {
                                actions.openEdit(state.selected.firstOrNull()?.let { parseSubscribe(it) })
                            },
                            onDeleteSelected = {
                                actions.deleteSelected(if (isVod) SubscribeMode.Vod else SubscribeMode.Live)
                            },
                            onOpenRepo = { repoSheet.value = true },
                            onAdd = {
                                actions.closeEdit()
                                addName = ""
                                addUrl = ""
                                addSheet.value = true
                            },
                        )
                    }
                },
                scrollBehavior = scrollBehavior,
                windowInsets = contentInsets.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
            )
        },
    ) { padding ->
        val contentPadding = remember(scrollBehavior, padding, density) {
            scrollBehavior.state.contentPadding(padding, density)
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .consumeWindowInsets(padding),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures(onTap = { focusManager.clearFocus() })
                    },
            ) {
                if (mode == ConfigMode.Tmdb) {
                    CouiConfigTmdbContent(
                        state = state.tmdb,
                        actions = actions.tmdb,
                        testing = state.tmdbTesting,
                        contentPadding = contentPadding,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    SubscribeListPane(
                        mode = mode,
                        state = state,
                        actions = actions,
                        vodBadge = vodBadge,
                        contentPadding = contentPadding,
                        focusManager = focusManager,
                    )
                }
            }
            CouiLoadStateOverlay(
                data = configOverlay,
                modifier = Modifier.fillMaxSize().padding(contentPadding),
            )
        }
    }

    CouiRepoSwitchSheet(
        visible = repoSheet,
        entries = repoEntries,
        activeUrl = repoActiveUrl,
        dark = dark,
        onDismiss = { repoSheet.value = false },
        onSelect = { url ->
            val name = HistoryHelper.apiLineName(
                repoEntries.firstOrNull { HistoryHelper.apiLineUrl(it) == url }.orEmpty(),
            )
            actions.requestSwitch(SubscribeSource(name, url), isVod)
        },
    )

    CouiAddSourceDialog(
        visible = addSheet,
        name = addName,
        url = addUrl,
        editing = editing,
        isVod = isVod,
        dark = dark,
        onNameChange = { addName = it },
        onUrlChange = { addUrl = it },
        onClear = {
            addName = ""
            addUrl = ""
        },
        onDismiss = {
            addSheet.value = false
            actions.closeEdit()
        },
        onSave = { name, url ->
            if (editing != null) {
                actions.commitEdit(isVod, editing, name, url)
            } else {
                actions.commitAdd(isVod, name, url)
            }
            addSheet.value = false
        },
        onPickFile = actions.pickLocalFile,
    )
}

@Composable
private fun ConfigTopActions(
    managing: Boolean,
    isVod: Boolean,
    isTmdb: Boolean,
    canSwitchRepo: Boolean,
    editEnabled: Boolean,
    deleteEnabled: Boolean,
    onEdit: () -> Unit,
    onDeleteSelected: () -> Unit,
    onOpenRepo: () -> Unit,
    onAdd: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (managing) {
            TopAppBarButton(onClick = onEdit, enabled = editEnabled) {
                Icon(
                    painter = painterResource(Res.drawable.ic_edit),
                    contentDescription = stringResource(Res.string.common_edit),
                    modifier = Modifier.size(24.dp),
                )
            }
            TopAppBarButton(onClick = onDeleteSelected, enabled = deleteEnabled) {
                Icon(
                    painter = painterResource(Res.drawable.ic_delete),
                    contentDescription = stringResource(Res.string.common_delete),
                    modifier = Modifier.size(24.dp),
                )
            }
        } else if (!isTmdb) {
            if (canSwitchRepo) {
                TopAppBarButton(
                    onClick = onOpenRepo,
                    text = true,
                    modifier = Modifier.padding(horizontal = 4.dp),
                ) {
                    BasicText(
                        text = stringResource(Res.string.config_switch_repo),
                        style = LocalCouiTextStyle.current.copy(
                            color = CouiTheme.contentColor,
                            textAlign = TextAlign.Center,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            TopAppBarButton(onClick = onAdd) {
                Icon(
                    painter = painterResource(Res.drawable.ic_subscribe_add),
                    contentDescription = if (isVod) {
                        stringResource(Res.string.config_add_subscribe)
                    } else {
                        stringResource(Res.string.config_add_live_source)
                    },
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SubscribeListPane(
    mode: ConfigMode,
    state: ConfigManageUiState,
    actions: ConfigManageUiActions,
    vodBadge: String,
    contentPadding: PaddingValues,
    focusManager: FocusManager,
) {
    val vodMode = mode == ConfigMode.Vod
    val configItems = if (vodMode) state.vodItems else state.liveItems
    if (configItems.isEmpty()) {
        LazyColumn(
            state = rememberLazyListState(),
            modifier = Modifier
                .fillMaxSize()
                .clearFocusOnDrag(focusManager),
            contentPadding = remember(contentPadding) {
                ConfigListPadding(contentPadding)
            },
        ) {
            if (!vodMode) {
                item(key = "Live#follow") {
                    FollowVodCard(
                        checked = state.liveFollow,
                        subtitle = if (state.activeUrl.isEmpty()) {
                            stringResource(Res.string.config_no_vod_source)
                        } else {
                            stringResource(Res.string.config_current_vod_source, vodBadge)
                        },
                        onFollow = { actions.followLiveNow() },
                    )
                }
            }
        }
        return
    }

    val ordered = remember(
        configItems,
        state.activeUrl,
        state.liveActiveUrl,
        state.liveFollow,
        vodMode,
    ) {
        configOrderSubscribes(
            items = configItems,
            vodMode = vodMode,
            activeUrl = state.activeUrl,
            liveActiveUrl = state.liveActiveUrl,
            liveFollow = state.liveFollow,
        )
    }
    val orderedKeys = remember(ordered) { ordered.uniqueLazyKeys { "${mode.name}#$it" } }
    LazyColumn(
        state = rememberLazyListState(),
        modifier = Modifier
            .fillMaxSize()
            .clearFocusOnDrag(focusManager),
        contentPadding = remember(contentPadding) {
            ConfigListPadding(contentPadding)
        },
        verticalArrangement = Arrangement.spacedBy(CouiPageDefaults.groupSpacing),
    ) {
        if (!vodMode) {
            item(key = "Live#follow") {
                FollowVodCard(
                    checked = state.liveFollow,
                    subtitle = if (state.activeUrl.isEmpty()) {
                        stringResource(Res.string.config_no_vod_source)
                    } else {
                        stringResource(Res.string.config_current_vod_source, vodBadge)
                    },
                    onFollow = { actions.followLiveNow() },
                    modifier = Modifier.animateItem(
                        fadeInSpec = motionEffectsSpec(),
                        placementSpec = motionSpatialSpec(),
                        fadeOutSpec = motionEffectsSpec(),
                    ),
                )
            }
        }
        itemsIndexed(
            ordered,
            key = { index, _ -> orderedKeys.getOrElse(index) { "__idx_$index" } },
        ) { _, value ->
            val item = parseSubscribe(value)
            val inUse = configSubscribeInUse(
                url = item.url,
                vodMode = vodMode,
                activeUrl = state.activeUrl,
                liveActiveUrl = state.liveActiveUrl,
                liveFollow = state.liveFollow,
            )
            CouiSubscribeCard(
                modifier = Modifier.animateItem(
                    fadeInSpec = motionEffectsSpec(),
                    placementSpec = motionSpatialSpec(),
                    fadeOutSpec = motionEffectsSpec(),
                ),
                item = item,
                active = inUse,
                manageMode = state.manageMode,
                selected = value in state.selected,
                onClick = {
                    if (state.manageMode) {
                        actions.toggleSelected(value)
                    } else {
                        actions.requestSwitch(item, vodMode)
                    }
                },
                onLongClick = {
                    actions.longPressSelect(value)
                },
                onCheckedChange = { checked ->
                    if (checked) {
                        actions.requestSwitch(item, vodMode)
                    } else if (!vodMode) {
                        actions.followLiveNow()
                    }
                },
            )
        }
    }
}

private class ConfigListPadding(
    private val inner: PaddingValues,
) : PaddingValues {
    override fun calculateTopPadding(): Dp = inner.calculateTopPadding() + CouiPageDefaults.groupSpacing

    override fun calculateBottomPadding(): Dp = inner.calculateBottomPadding() + CouiPageDefaults.groupSpacing

    override fun calculateLeftPadding(layoutDirection: LayoutDirection): Dp = 16.dp

    override fun calculateRightPadding(layoutDirection: LayoutDirection): Dp = 16.dp
}

@Composable
private fun FollowVodCard(
    checked: Boolean,
    subtitle: String,
    onFollow: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dark = CouiTheme.isDark
    val colors = couiSettingsPageColors(dark)
    val source = remember { MutableInteractionSource() }
    val view = LocalView.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(CouiCardShape)
            .background(colors.card)
            .couiButtonFeedback(dark, source, true, list = true)
            .toggleable(checked, source, null, true, Role.Switch) { next ->
                view.performCouiHapticFeedback(CouiHapticFeedback.Switch)
                if (next) onFollow()
            }
            .padding(
                horizontal = SubscribeCardHorizontalPadding,
                vertical = SubscribeCardVerticalPadding,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            CouiText(
                text = stringResource(Res.string.live_follow_vod_source),
                kind = CouiTextKind.ItemTitle,
                color = colors.title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(CouiPageDefaults.summarySpacing))
            CouiText(
                text = subtitle,
                kind = CouiTextKind.ItemSummary,
                color = colors.summary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = null,
            dark = dark,
            colors = CouiSwitchDefaults.colors(colors.accent, dark),
            interactionSource = source,
            onDragCheckedChange = { next -> if (next) onFollow() },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CouiSubscribeCard(
    item: SubscribeSource,
    active: Boolean,
    manageMode: Boolean,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onCheckedChange: (Boolean) -> Unit,
) {
    val dark = CouiTheme.isDark
    val colors = couiSettingsPageColors(dark)
    val source = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(CouiCardShape)
            .background(colors.card)
            .couiButtonFeedback(dark, source, true, list = true)
            .combinedClickable(
                interactionSource = source,
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .padding(
                horizontal = SubscribeCardHorizontalPadding,
                vertical = SubscribeCardVerticalPadding,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CouiText(
                    text = item.name,
                    kind = CouiTextKind.ItemTitle,
                    color = colors.title,
                    modifier = Modifier.weight(1f, fill = false),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(CouiPageDefaults.summarySpacing))
            CouiText(
                text = item.url,
                kind = CouiTextKind.ItemSummary,
                color = colors.summary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(12.dp))
        val rowSpatialSpec = motionSpatialSpec<Float>()
        val rowEffectsSpec = motionEffectsSpec<Float>()
        AnimatedContent(
            targetState = manageMode,
            transitionSpec = {
                (fadeIn(animationSpec = rowEffectsSpec) +
                    scaleIn(initialScale = 0.7f, animationSpec = rowSpatialSpec))
                    .togetherWith(fadeOut(animationSpec = rowEffectsSpec))
            },
            label = "configRowControl",
        ) { managing ->
            if (managing) {
                Checkbox(
                    checked = selected,
                    enabled = true,
                    colors = CouiCheckboxDefaults.colors(colors.accent, dark),
                )
            } else {
                Switch(
                    checked = active,
                    onCheckedChange = onCheckedChange,
                    dark = dark,
                    colors = CouiSwitchDefaults.colors(colors.accent, dark),
                )
            }
        }
    }
}
