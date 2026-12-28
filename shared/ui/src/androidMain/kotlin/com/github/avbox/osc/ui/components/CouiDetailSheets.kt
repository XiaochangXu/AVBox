package com.github.avbox.osc.ui.components

import androidx.compose.foundation.Indication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.github.avbox.osc.bean.VodInfo
import com.github.avbox.osc.ui.DetailHost
import com.github.avbox.osc.ui.episodeMaxNameUnits
import com.github.avbox.osc.ui.episodeSheetGroupCount
import com.github.avbox.osc.ui.episodeSheetGroups
import com.github.avbox.osc.ui.DetailUiState
import com.github.avbox.osc.ui.EpisodeGridSidePadding
import com.github.avbox.osc.ui.EpisodeGridSpacing
import com.github.avbox.osc.ui.EpisodeLabelFontSize
import com.github.avbox.osc.ui.episodeGridColumns
import com.github.avbox.osc.ui.uniqueLazyKeys
import com.github.avbox.osc.ui.theme.AVBoxTheme
import com.github.avbox.shared.ui.resources.*
import com.itos.coui.dialog.CouiDialogDefaults
import com.itos.coui.effect.couiButtonFeedback
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.sheet.BottomSheet
import com.itos.coui.sheet.CouiSheetButton
import com.itos.coui.sheet.CouiSheetOrientation
import com.itos.coui.shape.CouiCapsuleShape
import com.itos.coui.shape.CouiShape
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText
import com.itos.coui.theme.CouiTheme
import com.itos.coui.theme.LocalCouiTextStyle
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

private val EpisodeChipShape = CouiShape(12.dp, 2.5f)

private const val EpisodeSheetMaxColumns = 4

@Composable
fun CouiEpisodeSheet(
    visible: MutableState<Boolean>,
    state: DetailUiState,
    host: DetailHost,
    showQuality: Boolean,
    orientation: CouiSheetOrientation = CouiSheetOrientation.Bottom,
    sheetWidth: Dp? = null,
) {
    AVBoxTheme(manageStatusBarIcons = false) {
        CouiEpisodeSheetContent(visible, state, host, showQuality, orientation, sheetWidth)
    }
}

@Composable
private fun CouiEpisodeSheetContent(
    visible: MutableState<Boolean>,
    state: DetailUiState,
    host: DetailHost,
    showQuality: Boolean,
    orientation: CouiSheetOrientation,
    sheetWidth: Dp?,
) {
    val info = state.info ?: return
    val dark = CouiTheme.isDark
    val dialogColors = CouiDialogDefaults.themeColors(dark)
    val currentFlag = info.playFlag
    val episodes = info.seriesMap?.get(currentFlag).orEmpty()
    val playIndex = info.playIndex
    val qualityOptions = state.qualityOptions
    val qualitySelected = state.qualitySelected
    val groupCount = episodeSheetGroupCount(episodes.size)
    val groups = remember(episodes) { episodeSheetGroups(episodes.size) }
    val initialIndex = playIndex.takeIf { it in episodes.indices } ?: 0
    val pageCount = groups.size.coerceAtLeast(1)
    val initialPage = (initialIndex / groupCount).coerceIn(0, pageCount - 1)
    val pagerState = rememberPagerState(initialPage = initialPage) { groups.size.coerceAtLeast(1) }
    val pagerScope = rememberCoroutineScope()
    val pageAnimationSpec = motionSpatialSpec<Float>()
    val groupListState = rememberLazyListState()
    LaunchedEffect(visible.value, currentFlag, episodes.size, initialIndex) {
        if (!visible.value) return@LaunchedEffect
        pagerState.scrollToPage(initialPage)
        groupListState.scrollToItem(initialPage)
    }
    LaunchedEffect(pagerState.currentPage) {
        groupListState.animateScrollToItem(pagerState.currentPage)
    }
    BottomSheet(
        visible = visible,
        onDismissRequest = host::onEpisodeSheetDismiss,
        dark = dark,
        material = couiSheetMaterial(orientation, dark),
        colors = couiSheetColors(dark),
        sheetHeight = if (orientation == CouiSheetOrientation.End) null
            else (LocalConfiguration.current.screenHeightDp * SheetHeightFraction).dp,
        orientation = orientation,
        sheetWidth = sheetWidth,
        showDragHandle = orientation == CouiSheetOrientation.Bottom,
        scrollableContent = false,
        titleContent = {
            CouiText(
                text = if (info.name.isNullOrEmpty()) {
                    stringResource(Res.string.detail_episodes)
                } else {
                    stringResource(Res.string.detail_episodes_of, info.name.orEmpty())
                },
                kind = CouiTextKind.SheetTitle,
                color = dialogColors.title,
            )
        },
        leadingButton = CouiSheetButton(
            onClick = host::onEpisodeSheetDismiss,
            label = stringResource(Res.string.common_cancel),
            enabled = visible.value,
        ),
        trailingButton = CouiSheetButton(
            onClick = host::onEpisodeSheetDismiss,
            label = stringResource(Res.string.common_confirm),
            enabled = visible.value,
        ),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(top = CouiPageDefaults.groupSpacing)) {
            if (showQuality && qualityOptions.size > 1) {
                val qualityKeys = remember(qualityOptions) { qualityOptions.uniqueLazyKeys { it } }
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(
                        qualityOptions,
                        key = { index, _ -> qualityKeys.getOrElse(index) { "__idx_$index" } },
                    ) { index, option ->
                        CouiSelectableChip(
                            text = option,
                            selected = index == qualitySelected,
                            onClick = { host.onQualitySwitch(index) },
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
            if (groups.isNotEmpty()) {
                val selectedGroup = pagerState.targetPage
                val groupKeys = remember(groups) { groups.uniqueLazyKeys { it } }
                LazyRow(
                    state = groupListState,
                    modifier = Modifier.mouseDragScroll(groupListState),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(
                        groups,
                        key = { index, _ -> groupKeys.getOrElse(index) { "__idx_$index" } },
                    ) { index, label ->
                        CouiSelectableChip(
                            text = label,
                            selected = index == selectedGroup,
                            shape = CouiCapsuleShape,
                            onClick = {
                                pagerScope.launch {
                                    pagerState.animateScrollToPage(index, animationSpec = pageAnimationSpec)
                                }
                            },
                        )
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
            val maxNameUnits = remember(episodes) { episodeMaxNameUnits(episodes.map { it.name }) }
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                val fontSizeDp = with(LocalDensity.current) { EpisodeLabelFontSize.toDp().value }
                val columnCount = episodeGridColumns(
                    maxWidthDp = maxWidth.value,
                    fontSizeDp = fontSizeDp,
                    maxNameUnits = maxNameUnits,
                    upperBound = EpisodeSheetMaxColumns,
                )
                val episodeKeys = remember(episodes) { episodes.uniqueLazyKeys { it.name.orEmpty() } }
                HorizontalPager(
                    state = pagerState,
                    beyondViewportPageCount = groups.size,
                    userScrollEnabled = groups.isNotEmpty(),
                    modifier = Modifier.fillMaxSize(),
                ) { page ->
                    val pageStart = page * groupCount
                    val pageEnd = minOf(pageStart + groupCount, episodes.size)
                    val pageEpisodes = if (pageStart < episodes.size) {
                        episodes.subList(pageStart, pageEnd)
                    } else {
                        emptyList()
                    }
                    val gridState = rememberLazyGridState()
                    LaunchedEffect(visible.value, currentFlag, episodes.size, initialIndex) {
                        if (!visible.value || page != initialPage) return@LaunchedEffect
                        gridState.scrollToItem(
                            (initialIndex - pageStart).coerceIn(
                                0,
                                (pageEpisodes.size - 1).coerceAtLeast(0),
                            ),
                        )
                    }
                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Fixed(columnCount),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = EpisodeGridSidePadding,
                            end = EpisodeGridSidePadding,
                            bottom = EpisodeGridSidePadding,
                        ),
                        horizontalArrangement = Arrangement.spacedBy(EpisodeGridSpacing),
                        verticalArrangement = Arrangement.spacedBy(EpisodeGridSpacing),
                    ) {
                        gridItemsIndexed(
                            pageEpisodes,
                            key = { index, _ ->
                                episodeKeys.getOrElse(pageStart + index) { "__idx_${pageStart + index}" }
                            },
                        ) { pageIndex, ep ->
                            val index = pageStart + pageIndex
                            CouiSelectableChip(
                                text = ep.name?.takeIf { it.isNotBlank() } ?: (index + 1).toString(),
                                selected = index == playIndex,
                                onClick = {
                                    host.onEpisodeClick(index)
                                    host.onEpisodeSheetDismiss()
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(40.dp),
                                shape = CouiCapsuleShape,
                                fontSize = EpisodeLabelFontSize,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CouiSelectableChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    shape: Shape = EpisodeChipShape,
    fontSize: TextUnit = EpisodeLabelFontSize,
    contentPadding: PaddingValues = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
    containerColor: Color? = null,
    contentColor: Color? = null,
    pressedContainerColor: Color? = null,
    pressedContentColor: Color? = null,
    pressFlashMs: Long = 0L,
    indication: Indication? = null,
) {
    val dark = CouiTheme.isDark
    val colors = couiSettingsPageColors(dark)
    val interaction = remember { MutableInteractionSource() }
    var pressedFlash by remember { mutableStateOf(false) }
    LaunchedEffect(interaction, pressedContainerColor, pressFlashMs) {
        if (pressedContainerColor == null || pressFlashMs <= 0L) {
            pressedFlash = false
            return@LaunchedEffect
        }
        var hideJob: Job? = null
        interaction.interactions.collect { event ->
            when (event) {
                is PressInteraction.Press -> {
                    hideJob?.cancel()
                    pressedFlash = true
                }
                is PressInteraction.Release, is PressInteraction.Cancel -> {
                    hideJob?.cancel()
                    hideJob = launch {
                        delay(pressFlashMs)
                        pressedFlash = false
                    }
                }
            }
        }
    }
    val pressedBackground = pressedContainerColor?.takeIf { pressedFlash }
    val textColor = pressedBackground?.let { pressedContentColor ?: onAccentColor(it) }
        ?: contentColor
        ?: if (selected) onAccentColor(colors.accent) else colors.title
    Box(
        modifier = modifier
            .clip(shape)
            .background(pressedBackground ?: (containerColor ?: if (selected) colors.accent else colors.card))
            .couiButtonFeedback(dark, interaction, true, pressFeedback = pressedBackground == null)
            .combinedClickable(
                interactionSource = interaction,
                indication = indication,
                enabled = true,
                role = Role.Button,
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .padding(contentPadding),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = text,
            style = LocalCouiTextStyle.current.copy(
                fontSize = fontSize,
                color = textColor,
                textAlign = TextAlign.Center,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun onAccentColor(accent: Color): Color =
    if (accent.luminance() > 0.5f) Color.Black else Color.White

@Composable
fun CouiLineSwitchSheet(
    visible: MutableState<Boolean>,
    info: VodInfo,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AVBoxTheme(manageStatusBarIcons = false) {
        CouiLineSwitchSheetContent(visible, info, onSelect, onDismiss)
    }
}

@Composable
private fun CouiLineSwitchSheetContent(
    visible: MutableState<Boolean>,
    info: VodInfo,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val dark = CouiTheme.isDark
    val colors = couiSettingsPageColors(dark)
    val dialogColors = CouiDialogDefaults.themeColors(dark)
    val lines = info.seriesFlags.orEmpty()
    if (lines.isEmpty()) return
    val current = info.playFlag
    BottomSheet(
        visible = visible,
        onDismissRequest = onDismiss,
        dark = dark,
        colors = couiSheetColors(dark),
        sheetHeight = (LocalConfiguration.current.screenHeightDp * SheetHeightFraction).dp,
        showDragHandle = true,
        scrollableContent = false,
        titleContent = {
            CouiText(
                text = stringResource(Res.string.detail_line),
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
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 16.dp),
        ) {
            CouiSettingsGroup(title = null, colors = colors) {
                lines.forEachIndexed { index, flag ->
                    if (index > 0) {
                        CouiSettingsDivider(
                            startIndent = CouiPageDefaults.rowPadding,
                            endIndent = CouiPageDefaults.rowPadding,
                        )
                    }
                    val name = flag.name.orEmpty()
                    val countText = stringResource(
                        Res.string.detail_line_video_count,
                        info.seriesMap?.get(name)?.size ?: 0,
                    )
                    CouiSettingsOptionRow(
                        title = name,
                        summary = countText,
                        selected = name == current,
                        onClick = {
                            onSelect(name)
                            onDismiss()
                        },
                    )
                }
            }
        }
    }
}

@Composable
fun CouiFollowReminderSheet(
    visible: MutableState<Boolean>,
    days: Set<Int>,
    hour: Int,
    onDaysChange: (Set<Int>) -> Unit,
    onHourChange: (Int) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    AVBoxTheme(manageStatusBarIcons = false) {
        CouiFollowReminderSheetContent(visible, days, hour, onDaysChange, onHourChange, onSave, onDismiss)
    }
}

@Composable
private fun CouiFollowReminderSheetContent(
    visible: MutableState<Boolean>,
    days: Set<Int>,
    hour: Int,
    onDaysChange: (Set<Int>) -> Unit,
    onHourChange: (Int) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    val dark = CouiTheme.isDark
    val dialogColors = CouiDialogDefaults.themeColors(dark)
    val separator = stringResource(Res.string.follow_days_separator)
    val hourOptions = remember { (0..23).map { formatReminderTime(it) } }
    val dayLabels = WeekdayRes.map { stringResource(it) }
    val timeText = formatReminderTime(hour)
    val daysText = joinedDaysText(dayLabels, days, separator)
    BottomSheet(
        visible = visible,
        onDismissRequest = onDismiss,
        dark = dark,
        colors = couiSheetColors(dark),
        showDragHandle = true,
        scrollableContent = false,
        titleContent = {
            CouiText(
                text = stringResource(Res.string.follow_sheet_title),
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
            onClick = onSave,
            label = stringResource(Res.string.common_confirm),
            enabled = visible.value,
        ),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
            CouiSettingsGroup(title = null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    WeekdayRes.forEachIndexed { index, nameRes ->
                        CouiSelectableChip(
                            text = stringResource(nameRes),
                            selected = index in days,
                            onClick = {
                                val next = if (index in days) {
                                    if (days.size > 1) days - index else days
                                } else {
                                    days + index
                                }
                                onDaysChange(next)
                            },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 2.dp, vertical = 10.dp),
                        )
                    }
                }
            }
            CouiSettingsGroup(title = null) {
                CouiSettingsOptionMenuRow(
                    title = stringResource(Res.string.follow_reminder_time),
                    options = hourOptions,
                    selectedIndex = hour,
                    onSelect = onHourChange,
                    valueText = timeText,
                )
            }
            CouiSettingsGroup(title = null) {
                CouiSettingsRow(
                    title = stringResource(Res.string.follow_summary, daysText, timeText),
                )
            }
        }
    }
}