package com.github.avbox.osc.ui.page

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.github.avbox.osc.ui.components.AVBoxAlertDialog
import com.github.avbox.osc.ui.components.AVBoxBottomSheet
import com.github.avbox.osc.ui.components.AppTopBarScaffold
import com.github.avbox.osc.ui.components.CapsuleSegmentedButton
import com.github.avbox.osc.ui.components.LoadState
import com.github.avbox.osc.ui.components.LoadStateBox
import com.github.avbox.osc.ui.components.LoadStateOverlay
import com.github.avbox.osc.ui.components.LoadStateOverlayData
import com.github.avbox.osc.ui.components.LocalSheetDismiss
import com.github.avbox.osc.ui.components.LocalSheetDismissThen
import com.github.avbox.osc.ui.components.RowLeadingIcon
import com.github.avbox.osc.ui.components.SegmentOption
import com.github.avbox.osc.ui.components.SettingsCard
import com.github.avbox.osc.ui.components.SettingsCardPosition
import com.github.avbox.osc.ui.components.SettingsGroup
import com.github.avbox.osc.ui.components.SettingsOptionRow
import com.github.avbox.osc.ui.components.SettingsSwitch
import com.github.avbox.osc.ui.components.SettingsSwitchRow
import com.github.avbox.osc.ui.components.TopBarActionBox
import com.github.avbox.osc.ui.components.clearFocusOnDrag
import com.github.avbox.osc.ui.components.motionEffectsSpec
import com.github.avbox.osc.ui.components.motionSpatialSpec
import com.github.avbox.osc.ui.components.glassSurface
import com.github.avbox.osc.ui.platform.PlatformBackHandler
import com.github.avbox.osc.ui.platform.PlatformToast
import com.github.avbox.osc.ui.theme.cardContainer
import com.github.avbox.osc.ui.uniqueLazyKeys
import com.github.avbox.osc.util.HistoryHelper
import com.github.avbox.shared.ui.resources.*
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

private fun badgeText(name: String, url: String, emptyText: String): String = when {
    name.isNotEmpty() -> name
    url.isEmpty() -> emptyText
    else -> url.substringAfter("://").substringBefore('/').ifEmpty { url }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ConfigManageScreen(
    state: ConfigManageUiState,
    actions: ConfigManageUiActions,
    onNavigateBack: () -> Unit,
    showLive: Boolean = true,
) {
    var rawMode by rememberSaveable { mutableStateOf(ConfigMode.Vod) }
    val mode = if (showLive || rawMode != ConfigMode.Live) rawMode else ConfigMode.Vod
    var addDialogOpen by remember { mutableStateOf(false) }
    var repoSheetOpen by remember { mutableStateOf(false) }

    val isVod = mode == ConfigMode.Vod
    val isTmdb = mode == ConfigMode.Tmdb
    val currentItems = if (isVod) state.vodItems else state.liveItems

    val configOverlay = if (isVod && currentItems.isEmpty()) {
        LoadStateOverlayData(
            state = LoadState.Empty,
            emptyText = stringResource(Res.string.config_empty_subscribe),
            emptyIconRes = Res.drawable.ic_empty_record,
        )
    } else {
        null
    }

    LaunchedEffect(state.toastEvent) {
        state.toastEvent?.let {
            PlatformToast.show(it)
            actions.clearToast()
        }
    }

    LaunchedEffect(mode) {
        actions.onModeChanged()
        repoSheetOpen = false
    }

    PlatformBackHandler(enabled = state.manageMode) { actions.exitManageMode() }

    val canSwitchRepo = !isTmdb && if (isVod) {
        HistoryHelper.isApiLineUrl(state.activeUrl)
    } else {
        state.liveApiLineMode && HistoryHelper.isLiveApiLineUrl(state.liveActiveUrl)
    }

    val repoEntries = if (isVod) HistoryHelper.getApiLines() else HistoryHelper.liveApiLines()

    val repoActiveUrl = if (isVod) state.activeUrl else state.liveActiveUrl

    val focusManager = LocalFocusManager.current

    val noSourceText = stringResource(Res.string.config_no_source)
    val vodBadge = remember(state.vodItems, state.activeUrl, noSourceText) {
        badgeText(
            state.vodItems.firstOrNull { parseSubscribe(it).url == state.activeUrl }
                ?.let { parseSubscribe(it).name }.orEmpty(),
            state.activeUrl,
            noSourceText,
        )
    }
    AppTopBarScaffold(
        titleContent = {
            Text(
                text = stringResource(Res.string.settings_config_manage),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        },
        navigationIcon = {
            TopBarActionBox(
                Res.drawable.ic_arrow_left,
                stringResource(Res.string.common_back),
                onClick = { if (state.manageMode) actions.exitManageMode() else onNavigateBack() },
            )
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
                if (managing) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ManageActionIcon(
                            iconRes = Res.drawable.ic_edit,
                            contentDescription = stringResource(Res.string.common_edit),
                            enabled = state.selected.size == 1,
                            onClick = {
                                actions.openEdit(state.selected.firstOrNull()?.let { parseSubscribe(it) })
                            },
                        )
                        ManageActionIcon(
                            iconRes = Res.drawable.ic_delete,
                            contentDescription = stringResource(Res.string.common_delete),
                            enabled = state.selected.isNotEmpty(),
                            onClick = {
                                actions.deleteSelected(
                                    if (isVod) SubscribeMode.Vod else SubscribeMode.Live,
                                )
                            },
                        )
                    }
                } else {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (!isTmdb) {
                            if (canSwitchRepo) {
                                TopBarActionBox(
                                    iconRes = Res.drawable.ic_switch_repo,
                                    contentDescription = stringResource(Res.string.config_switch_repo),
                                    onClick = { repoSheetOpen = true },
                                )
                            }
                            TopBarActionBox(
                                iconRes = Res.drawable.ic_subscribe_add,
                                contentDescription = if (isVod) {
                                    stringResource(Res.string.config_add_subscribe)
                                } else {
                                    stringResource(Res.string.config_add_live_source)
                                },
                                onClick = { addDialogOpen = true },
                            )
                        }
                    }
                }
            }
        },
    ) { topPad, _ ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures(onTap = { focusManager.clearFocus() })
                },
        ) {
            CapsuleSegmentedButton(
                options = buildList {
                    add(
                        SegmentOption(
                            label = stringResource(Res.string.common_vod),
                            value = ConfigMode.Vod,
                            iconPainter = painterResource(Res.drawable.ic_config_vod),
                        ),
                    )
                    add(
                        SegmentOption(
                            label = stringResource(Res.string.common_tmdb),
                            value = ConfigMode.Tmdb,
                            iconPainter = painterResource(Res.drawable.ic_config_tmdb),
                        ),
                    )
                    if (showLive) {
                        add(
                            SegmentOption(
                                label = stringResource(Res.string.common_live),
                                value = ConfigMode.Live,
                                iconPainter = painterResource(Res.drawable.ic_config_live),
                            ),
                        )
                    }
                },
                selectedValue = mode,
                onOptionSelected = { rawMode = it },
                containerColor = MaterialTheme.colorScheme.surfaceBright,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = topPad + 8.dp),
            )
            val segmentSpatialSpec = motionSpatialSpec<IntOffset>()
            val segmentEffectsSpec = motionEffectsSpec<Float>()
            AnimatedContent(
                targetState = mode,
                transitionSpec = {
                    val toRight = targetState.ordinal > initialState.ordinal
                    (
                        slideInHorizontally(segmentSpatialSpec) { full ->
                            if (toRight) full / 4 else -full / 4
                        } + fadeIn(segmentEffectsSpec)
                        ).togetherWith(
                        slideOutHorizontally(segmentSpatialSpec) { full ->
                            if (toRight) -full / 4 else full / 4
                        } + fadeOut(segmentEffectsSpec)
                    )
                },
                label = "configSegment",
            ) { m ->
                val vodMode = m == ConfigMode.Vod
                val configItems = if (vodMode) state.vodItems else state.liveItems
                if (m == ConfigMode.Tmdb) {
                    ConfigTmdbScreen(
                        state = state.tmdb,
                        actions = actions.tmdb,
                        testing = state.tmdbTesting,
                    )
                } else if (configItems.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        if (!vodMode) {
                            FollowVodCard(
                                checked = state.liveFollow,
                                subtitle = if (state.activeUrl.isEmpty()) {
                                    stringResource(Res.string.config_no_vod_source)
                                } else {
                                    stringResource(Res.string.config_current_vod_source, vodBadge)
                                },
                                onFollow = { actions.followLiveNow() },
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .padding(start = 16.dp, end = 16.dp, top = 24.dp),
                            )
                        }
                    }
                } else {
                    val ordered = remember(
                        configItems,
                        state.activeUrl,
                        state.liveActiveUrl,
                        state.liveFollow,
                        vodMode,
                    ) {
                        configItems.sortedByDescending {
                            val url = parseSubscribe(it).url
                            if (vodMode) url == state.activeUrl
                            else !state.liveFollow && url == state.liveActiveUrl
                        }
                    }
                    val orderedKeys = remember(ordered) { ordered.uniqueLazyKeys { "${m.name}#$it" } }
                    LazyColumn(
                        state = rememberLazyListState(),
                        modifier = Modifier
                            .fillMaxSize()
                            .clearFocusOnDrag(focusManager),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 24.dp,
                            bottom = 8.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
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
                        itemsIndexed(ordered, key = { index, _ -> orderedKeys.getOrElse(index) { "__idx_$index" } }) { _, value ->
                            val item = parseSubscribe(value)
                            val inUse = if (vodMode) {
                                item.url == state.activeUrl ||
                                    HistoryHelper.isApiLineSourceOf(item.url, state.activeUrl)
                            } else {
                                !state.liveFollow && (
                                    item.url == state.liveActiveUrl ||
                                        HistoryHelper.isLiveApiLineSourceOf(item.url, state.liveActiveUrl)
                                    )
                            }
                            SubscribeCard(
                                modifier = Modifier.animateItem(
                                    fadeInSpec = motionEffectsSpec(),
                                    placementSpec = motionSpatialSpec(),
                                    fadeOutSpec = motionEffectsSpec(),
                                ),
                                item = item,
                                active = inUse,
                                disabled = item.url in state.disabledUrls,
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
            }
        }
        LoadStateOverlay(
            data = configOverlay,
            modifier = Modifier.fillMaxSize(),
        )
    }

    val editing = state.editTarget
    if (addDialogOpen || editing != null) {
        AddSubscribeDialog(
            title = if (editing != null) {
                if (isVod) stringResource(Res.string.config_edit_subscribe) else stringResource(Res.string.config_edit_live_source)
            } else {
                if (isVod) stringResource(Res.string.config_add_subscribe) else stringResource(Res.string.config_add_live_source)
            },
            urlSupportingText = if (isVod) "" else stringResource(Res.string.config_live_source_hint),
            initialName = editing?.name.orEmpty(),
            initialUrl = editing?.url.orEmpty(),
            onDismiss = {
                addDialogOpen = false
                actions.closeEdit()
            },
            onSave = { name, url ->
                if (editing != null) {
                    actions.commitEdit(isVod, editing, name, url)
                } else {
                    actions.commitAdd(isVod, name, url)
                }
                addDialogOpen = false
            },
            onPickFile = actions.pickLocalFile,
        )
    }

    val pending = state.pendingSwitch
    if (pending != null) {
        AVBoxAlertDialog(
            onDismissRequest = { actions.cancelPendingSwitch() },
            title = { Text(stringResource(Res.string.dialog_source_disabled_title)) },
            text = {
                Text(stringResource(Res.string.dialog_source_disabled_message, pending.item.name))
            },
            confirmButton = {
                val dismissThen = LocalSheetDismissThen.current
                TextButton(onClick = { dismissThen { actions.enableAndSwitch() } }) {
                    Text(stringResource(Res.string.dialog_source_disabled_confirm))
                }
            },
            dismissButton = {
                val dismissAnimated = LocalSheetDismiss.current
                TextButton(onClick = { dismissAnimated() }) { Text(stringResource(Res.string.common_cancel)) }
            },
        )
    }

    if (repoSheetOpen) {
        RepoSwitchSheet(
            entries = repoEntries,
            activeUrl = repoActiveUrl,
            disabledUrls = state.disabledUrls,
            onDismiss = { repoSheetOpen = false },
            onSelect = { url ->
                val name = HistoryHelper.apiLineName(
                    repoEntries.firstOrNull { HistoryHelper.apiLineUrl(it) == url }.orEmpty(),
                )
                actions.requestSwitch(SubscribeSource(name, url), isVod)
            },
        )
    }
}

@Composable
private fun RepoSwitchSheet(
    entries: List<String>,
    activeUrl: String,
    disabledUrls: Set<String>,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
) {
    val dismissAnimated = LocalSheetDismiss.current
    var accepted by remember { mutableStateOf(false) }
    AVBoxBottomSheet(
        onDismissRequest = onDismiss,
        title = stringResource(Res.string.config_switch_repo),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        SettingsGroup(
            title = null,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
        ) {
            entries.forEachIndexed { index, entry ->
                val url = HistoryHelper.apiLineUrl(entry)
                SettingsCard(
                    position = when {
                        entries.size <= 1 -> SettingsCardPosition.SINGLE
                        index == 0 -> SettingsCardPosition.FIRST
                        index == entries.size - 1 -> SettingsCardPosition.LAST
                        else -> SettingsCardPosition.MIDDLE
                    },
                    color = MaterialTheme.colorScheme.surfaceBright,
                ) {
                    SettingsOptionRow(
                        title = HistoryHelper.apiLineName(entry),
                        selected = url == activeUrl,
                        onClick = onClick@{
                            if (accepted) return@onClick
                            accepted = true
                            if (url.isNotEmpty() && url != activeUrl) onSelect(url)
                            dismissAnimated()
                        },
                        trailing = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (url in disabledUrls) {
                                    DisabledSourceTag()
                                    Spacer(Modifier.width(8.dp))
                                }
                                Text(
                                    text = url,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.widthIn(max = 180.dp),
                                )
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun FollowVodCard(
    checked: Boolean,
    subtitle: String,
    onFollow: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SettingsCard(position = SettingsCardPosition.SINGLE, modifier = modifier) {
        SettingsSwitchRow(
            title = stringResource(Res.string.live_follow_vod_source),
            leadingIconRes = Res.drawable.ic_subscribe_source,
            subtitle = subtitle,
            subtitleMaxLines = 1,
            checked = checked,
            onCheckedChange = { next -> if (next) onFollow() },
            modifier = Modifier.padding(vertical = 6.dp),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SubscribeCard(
    item: SubscribeSource,
    active: Boolean,
    disabled: Boolean,
    manageMode: Boolean,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onCheckedChange: (Boolean) -> Unit,
) {
    val shape = RoundedCornerShape(28.dp)
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        color = MaterialTheme.colorScheme.cardContainer,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .combinedClickable(onClick = onClick, onLongClick = onLongClick)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RowLeadingIcon(Res.drawable.ic_subscribe_source, enabled = true)
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (disabled) {
                        Spacer(Modifier.width(8.dp))
                        DisabledSourceTag()
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = item.url,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                    Checkbox(checked = selected, onCheckedChange = { onClick() })
                } else {
                    SettingsSwitch(checked = active, onCheckedChange = onCheckedChange)
                }
            }
        }
    }
}

@Composable
private fun DisabledSourceTag() {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.errorContainer,
    ) {
        Text(
            text = stringResource(Res.string.config_source_disabled_tag),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun AddSubscribeDialog(
    title: String,
    urlSupportingText: String,
    initialName: String,
    initialUrl: String,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit,
    onPickFile: (onPicked: (name: String, api: String) -> Unit) -> Unit,
) {
    var name by remember { mutableStateOf(initialName) }
    var url by remember { mutableStateOf(initialUrl) }
    val urlHint: (@Composable () -> Unit)? = if (urlSupportingText.isEmpty()) {
        null
    } else {
        {
            Text(
                text = urlSupportingText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    AVBoxAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .glassSurface(CircleShape, MaterialTheme.colorScheme.surfaceBright)
                        .clickable {
                            onPickFile { pickedName, pickedApi ->
                                url = pickedApi
                                if (name.isBlank()) name = pickedName
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.ic_file_choose),
                        contentDescription = stringResource(Res.string.config_pick_local),
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text(stringResource(Res.string.config_field_name)) },
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text(stringResource(Res.string.config_field_url)) },
                    supportingText = urlHint,
                )
            }
        },
        confirmButton = {
            val dismissThen = LocalSheetDismissThen.current
            TextButton(
                onClick = { dismissThen { onSave(name.trim(), url.trim()) } },
                enabled = url.isNotBlank(),
            ) { Text(stringResource(Res.string.common_save)) }
        },
    )
}
