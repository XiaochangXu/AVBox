package com.github.avbox.osc.ui.page

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.github.avbox.osc.bean.Movie
import com.github.avbox.osc.bean.SourceBean
import com.github.avbox.osc.ui.components.CouiCardShape
import com.github.avbox.osc.ui.components.CouiSettingsDivider
import com.github.avbox.osc.ui.components.CouiSettingsGroup
import com.github.avbox.osc.ui.components.CouiSettingsOptionRow
import com.github.avbox.osc.ui.components.CouiSettingsRow
import com.github.avbox.osc.ui.components.CouiSettingsSwitchRow
import com.github.avbox.osc.ui.components.CouiSheetSearchField
import com.github.avbox.osc.ui.components.VodCardMenuState
import com.github.avbox.osc.ui.components.couiSettingsPageColors
import com.github.avbox.osc.ui.components.couiSheetColors
import com.github.avbox.osc.util.HomeLayout
import com.github.avbox.osc.util.SiteSearch
import com.github.avbox.shared.ui.resources.*
import com.itos.coui.checkbox.Checkbox
import com.itos.coui.checkbox.CouiCheckboxDefaults
import com.itos.coui.dialog.CouiDialogDefaults
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.segmentbutton.SegmentedControl
import com.itos.coui.sheet.BottomSheet
import com.itos.coui.sheet.CouiSheetButton
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText
import com.itos.coui.theme.CouiTheme
import org.jetbrains.compose.resources.stringResource

private val SourceListMaxHeight = 420.dp
private val SourceSearchRowHeight = 48.dp

@Composable
internal fun CouiHomeSourceSheet(
    visible: MutableState<Boolean>,
    sources: List<SourceBean>,
    currentSourceKey: String?,
    onSelectSource: (SourceBean) -> Unit,
    onOpenConfigManage: () -> Unit,
    onDismiss: () -> Unit,
) {
    val dark = CouiTheme.isDark
    val dialogColors = CouiDialogDefaults.themeColors(dark)
    val colors = couiSettingsPageColors(dark)
    val focusManager = LocalFocusManager.current
    var query by remember { mutableStateOf("") }
    var pendingPosition by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val filtered = remember(sources, query) { SiteSearch.filter(sources, query) }
    val selectedIndex = remember(sources, currentSourceKey) {
        sources.indexOfFirst { it.key == currentSourceKey }.coerceAtLeast(0)
    }
    LaunchedEffect(visible.value) {
        if (visible.value) {
            query = ""
            pendingPosition = true
        }
    }
    LaunchedEffect(visible.value, sources, selectedIndex, pendingPosition) {
        if (visible.value && pendingPosition && sources.isNotEmpty()) {
            listState.scrollToItem(selectedIndex)
            pendingPosition = false
        }
    }
    BottomSheet(
        visible = visible,
        onDismissRequest = onDismiss,
        dark = dark,
        colors = couiSheetColors(dark),
        showDragHandle = true,
        scrollableContent = false,
        titleContent = {
            CouiText(
                text = stringResource(Res.string.home_subscription_source),
                kind = CouiTextKind.SheetTitle,
                color = dialogColors.title,
            )
        },
        leadingButton = CouiSheetButton(
            onClick = onDismiss,
            label = stringResource(Res.string.common_cancel),
            enabled = visible.value,
        ),
        trailingButton = CouiSheetButton(
            onClick = onDismiss,
            label = stringResource(Res.string.common_confirm),
            enabled = visible.value,
        ),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            CouiSheetSearchField(
                value = query,
                onValueChange = { query = it },
                hint = stringResource(Res.string.home_site_search_hint),
                dark = dark,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                height = SourceSearchRowHeight,
            )
            if (filtered.isEmpty()) {
                CouiText(
                    text = stringResource(
                        if (query.isEmpty()) Res.string.config_empty_subscribe else Res.string.home_site_search_empty,
                    ),
                    kind = CouiTextKind.ItemSummary,
                    color = dialogColors.message,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 32.dp),
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = CouiPageDefaults.horizontalMargin,
                            end = CouiPageDefaults.horizontalMargin,
                            top = CouiPageDefaults.groupSpacing,
                        )
                        .heightIn(max = SourceListMaxHeight)
                        .clip(CouiCardShape)
                        .background(colors.card),
                ) {
                    itemsIndexed(filtered) { index, bean ->
                        if (index > 0) {
                            CouiSettingsDivider(
                                startIndent = CouiPageDefaults.rowPadding,
                                endIndent = CouiPageDefaults.rowPadding,
                            )
                        }
                        CouiSettingsOptionRow(
                            title = bean.name?.takeIf { it.isNotEmpty() } ?: bean.key.orEmpty(),
                            selected = bean.key == currentSourceKey,
                            onClick = {
                                focusManager.clearFocus()
                                if (bean.key != currentSourceKey) onSelectSource(bean)
                                onDismiss()
                            },
                        )
                    }
                    item {
                        CouiSettingsDivider(
                            startIndent = CouiPageDefaults.rowPadding,
                            endIndent = CouiPageDefaults.rowPadding,
                        )
                        CouiSettingsRow(
                            title = stringResource(Res.string.settings_config_manage),
                            showChevron = true,
                            onClick = {
                                onDismiss()
                                onOpenConfigManage()
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun CouiSearchSettingsSheet(
    visible: MutableState<Boolean>,
    sources: List<SourceBean>,
    selected: Set<String>,
    onApplySelection: (Set<String>) -> Unit,
    exactMatch: Boolean,
    onExactMatchChange: (Boolean) -> Unit,
    homeLayout: HomeLayout,
    onHomeLayoutChange: (HomeLayout) -> Unit,
    onDismiss: () -> Unit,
) {
    val dark = CouiTheme.isDark
    val dialogColors = CouiDialogDefaults.themeColors(dark)
    val colors = couiSettingsPageColors(dark)
    val allKeys = remember(sources) { sources.map { it.key.orEmpty() }.toSet() }
    BottomSheet(
        visible = visible,
        onDismissRequest = onDismiss,
        dark = dark,
        colors = couiSheetColors(dark),
        showDragHandle = true,
        scrollableContent = false,
        titleContent = {
            CouiText(
                text = stringResource(Res.string.search_settings),
                kind = CouiTextKind.SheetTitle,
                color = dialogColors.title,
            )
        },
        leadingButton = CouiSheetButton(
            onClick = onDismiss,
            label = stringResource(Res.string.common_cancel),
            enabled = visible.value,
        ),
        trailingButton = CouiSheetButton(
            onClick = onDismiss,
            label = stringResource(Res.string.common_confirm),
            enabled = visible.value,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = (LocalConfiguration.current.screenHeightDp * 0.7f).dp),
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                CouiText(
                    text = stringResource(Res.string.search_home_poster),
                    kind = CouiTextKind.GroupTitle,
                    color = colors.summary,
                    textAlign = TextAlign.Start,
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, bottom = 8.dp),
                )
                SegmentedControl(
                    modifier = Modifier.fillMaxWidth(),
                    labels = listOf(
                        stringResource(Res.string.search_layout_horizontal),
                        stringResource(Res.string.search_layout_vertical),
                    ),
                    selectedIndex = if (homeLayout == HomeLayout.Vertical) 1 else 0,
                    onSelected = { index ->
                        onHomeLayoutChange(if (index == 1) HomeLayout.Vertical else HomeLayout.Horizontal)
                    },
                    dark = dark,
                    commitOnRelease = true,
                )
            }
            CouiSettingsGroup(title = null) {
                CouiSettingsSwitchRow(
                    title = stringResource(Res.string.search_exact),
                    checked = exactMatch,
                    onCheckedChange = onExactMatchChange,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 32.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    CouiText(
                        text = stringResource(Res.string.search_sites),
                        kind = CouiTextKind.ItemTitle,
                        color = colors.title,
                    )
                    CouiText(
                        text = if (selected.isEmpty()) {
                            stringResource(Res.string.search_sites_none_hint)
                        } else {
                            stringResource(Res.string.search_sites_selected_hint, selected.size, allKeys.size)
                        },
                        kind = CouiTextKind.ItemSummary,
                        color = colors.summary,
                    )
                }
                CouiTextAction(
                    text = stringResource(Res.string.common_select_all),
                    color = colors.accent,
                    onClick = { onApplySelection(allKeys) },
                )
                CouiTextAction(
                    text = stringResource(Res.string.common_invert_selection),
                    color = colors.accent,
                    onClick = { onApplySelection(allKeys - selected) },
                )
            }
            if (sources.isEmpty()) {
                CouiText(
                    text = stringResource(Res.string.search_sites_empty),
                    kind = CouiTextKind.ItemSummary,
                    color = dialogColors.message,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = CouiPageDefaults.horizontalMargin,
                            end = CouiPageDefaults.horizontalMargin,
                            top = CouiPageDefaults.categoryTopSpacing,
                            bottom = 16.dp,
                        )
                        .weight(1f, fill = false)
                        .clip(CouiCardShape)
                        .background(colors.card),
                ) {
                    itemsIndexed(sources) { index, bean ->
                        if (index > 0) {
                            CouiSettingsDivider(
                                startIndent = CouiPageDefaults.rowPadding,
                                endIndent = CouiPageDefaults.rowPadding,
                            )
                        }
                        CouiSettingsRow(
                            title = bean.displayName(),
                            onClick = { bean.toggleSelection(selected, onApplySelection) },
                            trailing = {
                                Checkbox(
                                    checked = bean.key.orEmpty() in selected,
                                    enabled = true,
                                    colors = CouiCheckboxDefaults.colors(colors.accent, dark),
                                )
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun CouiVodCardMenu(
    state: VodCardMenuState,
    onSearchSimilar: (String) -> Unit,
) {
    val dark = CouiTheme.isDark
    val dialogColors = CouiDialogDefaults.themeColors(dark)
    val visible = remember { mutableStateOf(state.menu != null) }
    var content by remember { mutableStateOf<Pair<Movie.Video, Boolean>?>(state.menu) }
    LaunchedEffect(state.menu) {
        if (state.menu != null) content = state.menu
        visible.value = state.menu != null
    }
    val entry = content ?: return
    val video = entry.first
    val collected = entry.second
    val collectLabel = stringResource(Res.string.detail_collect)
    val uncollectLabel = stringResource(Res.string.detail_uncollect)
    val searchSimilarLabel = stringResource(Res.string.vodcard_search_similar)
    val options = if (collected) listOf(uncollectLabel, searchSimilarLabel) else listOf(collectLabel, searchSimilarLabel)
    var accepted by remember { mutableStateOf(false) }
    LaunchedEffect(visible.value) {
        if (visible.value) accepted = false
    }
    BottomSheet(
        visible = visible,
        onDismissRequest = { state.menu = null },
        dark = dark,
        colors = couiSheetColors(dark),
        showDragHandle = true,
        scrollableContent = false,
        titleContent = {
            CouiText(
                text = video.name.orEmpty(),
                kind = CouiTextKind.SheetTitle,
                color = dialogColors.title,
            )
        },
        leadingButton = CouiSheetButton(
            onClick = { state.menu = null },
            label = stringResource(Res.string.common_cancel),
            enabled = visible.value,
        ),
        trailingButton = CouiSheetButton(
            onClick = { state.menu = null },
            label = stringResource(Res.string.common_confirm),
            enabled = visible.value,
        ),
    ) {
        CouiSettingsGroup(title = null) {
            options.forEachIndexed { index, option ->
                if (index > 0) {
                    CouiSettingsDivider(
                        startIndent = CouiPageDefaults.rowPadding,
                        endIndent = CouiPageDefaults.rowPadding,
                    )
                }
                CouiSettingsOptionRow(
                    title = option,
                    selected = false,
                    onClick = {
                        if (!accepted) {
                            accepted = true
                            when (option) {
                                collectLabel -> state.collect(video, true)
                                uncollectLabel -> state.collect(video, false)
                                searchSimilarLabel -> onSearchSimilar(video.name ?: "")
                            }
                            state.menu = null
                        }
                    },
                )
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun CouiTextAction(
    text: String,
    color: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
) {
    CouiText(
        text = text,
        kind = CouiTextKind.ItemSummary,
        color = color,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
    )
}

private fun SourceBean.displayName(): String = name?.takeIf { it.isNotEmpty() } ?: key.orEmpty()

private fun SourceBean.toggleSelection(selected: Set<String>, onApplySelection: (Set<String>) -> Unit) {
    val sourceKey = key.orEmpty()
    onApplySelection(if (sourceKey in selected) selected - sourceKey else selected + sourceKey)
}
