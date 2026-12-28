package com.github.avbox.osc.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.github.avbox.osc.bean.DanmuSearchResult
import com.github.avbox.osc.player.state.DanmuSearchSheetState
import com.github.avbox.osc.player.state.DanmuSettingSheetState
import com.github.avbox.osc.player.state.SelectDialogState
import com.github.avbox.osc.ui.components.CouiCardShape
import com.github.avbox.osc.ui.components.CouiSelectableChip
import com.github.avbox.osc.ui.components.CouiSettingsDivider
import com.github.avbox.osc.ui.components.CouiSettingsGroup
import com.github.avbox.osc.ui.components.CouiSettingsOptionRow
import com.github.avbox.osc.ui.components.CouiSettingsRow
import com.github.avbox.osc.ui.components.CouiSettingsSwitchRow
import com.github.avbox.osc.ui.components.couiSelectableChipContainer
import com.github.avbox.osc.ui.components.couiSettingsPageColors
import com.github.avbox.osc.ui.components.couiSheetColors
import com.github.avbox.osc.ui.platform.DanmuSource
import com.github.avbox.osc.ui.platform.PlatformToast
import com.github.avbox.shared.ui.resources.Res
import com.github.avbox.shared.ui.resources.danmu_alpha
import com.github.avbox.shared.ui.resources.danmu_color
import com.github.avbox.shared.ui.resources.danmu_color_random
import com.github.avbox.shared.ui.resources.danmu_display
import com.github.avbox.shared.ui.resources.danmu_lines
import com.github.avbox.shared.ui.resources.danmu_lines_value
import com.github.avbox.shared.ui.resources.danmu_online
import com.github.avbox.shared.ui.resources.danmu_search_hint
import com.github.avbox.shared.ui.resources.danmu_settings
import com.github.avbox.shared.ui.resources.danmu_size
import com.github.avbox.shared.ui.resources.danmu_size_value
import com.github.avbox.shared.ui.resources.danmu_speed
import com.github.avbox.shared.ui.resources.danmu_speed_fast
import com.github.avbox.shared.ui.resources.danmu_speed_normal
import com.github.avbox.shared.ui.resources.danmu_speed_slow
import com.github.avbox.shared.ui.resources.danmu_speed_very_slow
import com.github.avbox.shared.ui.resources.common_default
import com.github.avbox.shared.ui.resources.theme_reset
import com.github.avbox.shared.ui.resources.toast_danmu_not_found
import com.github.avbox.shared.ui.resources.toast_input_empty
import com.itos.coui.dialog.CouiDialogDefaults
import com.itos.coui.effect.couiButtonFeedback
import com.itos.coui.layout.CouiPageColors
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.sheet.BottomSheet
import com.itos.coui.sheet.CouiSheetButton
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText
import com.itos.coui.theme.CouiTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource


@Composable
fun CouiDanmuSettingSheet(
    payload: DanmuSettingSheetState?,
    onDismiss: () -> Unit,
) {
    CouiPlayerSheetHost(payload, onDismiss) { sheet, visible, dismiss ->
        val dark = CouiTheme.isDark
        val colors = couiSettingsPageColors(dark)
        val dialogColors = CouiDialogDefaults.themeColors(dark)
        val settings = sheet.settings()
        val scope = rememberCoroutineScope()
        var draft by remember { mutableStateOf(danmuSettingsDraft(settings)) }
        var open by remember { mutableStateOf(settings.open) }
        val postSettings: (Boolean) -> Unit = { forColor -> sheet.onSettingsApplied(forColor) }

        BottomSheet(
            visible = visible,
            onDismissRequest = dismiss,
            dark = dark,
            material = null,
            colors = couiSheetColors(dark),
            showDragHandle = true,
            orientation = playerSheetOrientation(),
            leadingButton = playerCancelButton(visible.value, dismiss),
            trailingButton = CouiSheetButton(
                onClick = {
                    sheet.onReset()
                    draft = danmuSettingsDraft(sheet.settings())
                },
                label = stringResource(Res.string.theme_reset),
                enabled = visible.value,
            ),
            titleContent = {
                CouiText(
                    text = stringResource(Res.string.danmu_settings),
                    kind = CouiTextKind.SheetTitle,
                    color = dialogColors.title,
                )
            },
        ) {
            Column(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
                CouiSettingsGroup(title = null) {
                    CouiSettingsSwitchRow(
                        title = stringResource(Res.string.danmu_display),
                        checked = open,
                        onCheckedChange = {
                            open = it
                            sheet.actions.setOpen(it)
                        },
                    )
                    CouiSettingsDivider(
                        startIndent = CouiPageDefaults.rowPadding,
                        endIndent = CouiPageDefaults.rowPadding,
                    )
                    CouiSettingsRow(
                        title = stringResource(Res.string.danmu_online),
                        showChevron = true,
                        onClick = {
                            dismiss()
                            scope.launch {
                                delay(300)
                                sheet.onOpenSearch()
                            }
                        },
                    )
                    CouiSettingsDivider(
                        startIndent = CouiPageDefaults.rowPadding,
                        endIndent = CouiPageDefaults.rowPadding,
                    )
                    CouiSettingsRow(
                        title = stringResource(Res.string.danmu_color),
                        trailing = {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CouiSelectableChip(
                                    text = stringResource(Res.string.common_default),
                                    selected = !draft.useRandomColor,
                                    onClick = {
                                        draft = draft.withRandomColor(false)
                                        sheet.actions.setRandomColor(false)
                                        postSettings(true)
                                    },
                                    containerColor = if (!draft.useRandomColor) null else couiSelectableChipContainer(dark),
                                )
                                CouiSelectableChip(
                                    text = stringResource(Res.string.danmu_color_random),
                                    selected = draft.useRandomColor,
                                    onClick = {
                                        draft = draft.withRandomColor(true)
                                        sheet.actions.setRandomColor(true)
                                        postSettings(true)
                                    },
                                    containerColor = if (draft.useRandomColor) null else couiSelectableChipContainer(dark),
                                )
                            }
                        },
                    )
                    CouiSettingsDivider(
                        startIndent = CouiPageDefaults.rowPadding,
                        endIndent = CouiPageDefaults.rowPadding,
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    ) {
                        CouiText(
                            text = stringResource(Res.string.danmu_speed),
                            kind = CouiTextKind.ItemTitle,
                            color = colors.title,
                            maxLines = 1,
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            val labels = DanmuSpeedLabelRes.map { stringResource(it) }
                            labels.forEachIndexed { index, label ->
                                CouiSelectableChip(
                                    text = label,
                                    selected = draft.speedIndex == index,
                                    onClick = {
                                        draft = draft.withSpeedIndex(index)
                                        sheet.actions.setSpeed(draft.speedValue)
                                        postSettings(false)
                                    },
                                    modifier = Modifier.weight(1f),
                                    containerColor = if (draft.speedIndex == index) null else couiSelectableChipContainer(dark),
                                )
                            }
                        }
                    }
                    CouiSettingsDivider(
                        startIndent = CouiPageDefaults.rowPadding,
                        endIndent = CouiPageDefaults.rowPadding,
                    )
                    CouiSettingsRow(
                        title = stringResource(Res.string.danmu_size),
                        trailing = {
                            CouiPlayerStepper(
                                valueText = stringResource(Res.string.danmu_size_value, draft.sizeTenths),
                                onMinus = {
                                    val next = draft.adjustSize(-1)
                                    if (next != draft) {
                                        draft = next
                                        sheet.actions.setSizeScale(next.sizeScale)
                                        postSettings(false)
                                    }
                                },
                                onPlus = {
                                    val next = draft.adjustSize(1)
                                    if (next != draft) {
                                        draft = next
                                        sheet.actions.setSizeScale(next.sizeScale)
                                        postSettings(false)
                                    }
                                },
                            )
                        },
                    )
                    CouiSettingsDivider(
                        startIndent = CouiPageDefaults.rowPadding,
                        endIndent = CouiPageDefaults.rowPadding,
                    )
                    CouiSettingsRow(
                        title = stringResource(Res.string.danmu_lines),
                        trailing = {
                            CouiPlayerStepper(
                                valueText = stringResource(Res.string.danmu_lines_value, draft.maxLine),
                                onMinus = {
                                    val next = draft.adjustLine(-1)
                                    if (next != draft) {
                                        draft = next
                                        sheet.actions.setMaxLine(next.maxLine)
                                        postSettings(false)
                                    }
                                },
                                onPlus = {
                                    val next = draft.adjustLine(1)
                                    if (next != draft) {
                                        draft = next
                                        sheet.actions.setMaxLine(next.maxLine)
                                        postSettings(false)
                                    }
                                },
                            )
                        },
                    )
                    CouiSettingsDivider(
                        startIndent = CouiPageDefaults.rowPadding,
                        endIndent = CouiPageDefaults.rowPadding,
                    )
                    CouiSettingsRow(
                        title = stringResource(Res.string.danmu_alpha),
                        trailing = {
                            CouiPlayerStepper(
                                valueText = "${draft.alphaPercent}%",
                                onMinus = {
                                    val next = draft.adjustAlpha(-10)
                                    if (next != draft) {
                                        draft = next
                                        sheet.actions.setAlpha(next.alpha)
                                        postSettings(false)
                                    }
                                },
                                onPlus = {
                                    val next = draft.adjustAlpha(10)
                                    if (next != draft) {
                                        draft = next
                                        sheet.actions.setAlpha(next.alpha)
                                        postSettings(false)
                                    }
                                },
                            )
                        },
                    )
                }
            }
        }
    }
}

@Composable
fun CouiDanmuSearchSheet(
    payload: DanmuSearchSheetState?,
    onDismiss: () -> Unit,
) {
    CouiPlayerSheetHost(payload, onDismiss) { sheet, visible, dismiss ->
        val dark = CouiTheme.isDark
        val scope = rememberCoroutineScope()
        val listState = rememberLazyListState()
        val emptyTip = stringResource(Res.string.toast_input_empty)
        val notFoundTip = stringResource(Res.string.toast_danmu_not_found)
        var word by remember { mutableStateOf(sheet.searchWord) }
        var results by remember { mutableStateOf(emptyList<DanmuSearchResult>()) }
        var loading by remember { mutableStateOf(false) }

        val search: (String) -> Unit = { raw ->
            val w = raw.trim()
            if (w.isEmpty()) {
                PlatformToast.show(emptyTip)
            } else {
                loading = true
                results = emptyList()
                scope.launch {
                    val outcome = DanmuSource.search(w, sheet.episode)
                    val list = outcome.getOrNull()
                    if (list == null) {
                        loading = false
                        results = emptyList()
                        outcome.exceptionOrNull()?.message?.let { PlatformToast.show(it) }
                        return@launch
                    }
                    loading = false
                    results = list
                    if (list.isEmpty()) {
                        PlatformToast.show(notFoundTip)
                    }
                }
            }
        }

        LaunchedEffect(Unit) {
            if (sheet.searchWord.isNotBlank()) search(sheet.searchWord)
        }
        LaunchedEffect(visible.value) {
            if (!visible.value) DanmuSource.cancel()
        }
        DisposableEffect(Unit) {
            onDispose { DanmuSource.cancel() }
        }

        CouiPlayerSearchSheet(
            visible = visible,
            dismiss = dismiss,
            dark = dark,
            title = stringResource(Res.string.danmu_online),
            hint = stringResource(Res.string.danmu_search_hint),
            word = word,
            onWordChange = { word = it },
            onSearch = { search(word) },
            loading = loading,
            items = results,
            listState = listState,
            sheetHeightFraction = 0.72f,
            itemTitle = { item -> item.name },
            onItemClick = { item ->
                loading = true
                scope.launch {
                    val outcome = DanmuSource.load(item)
                    val danmu = outcome.getOrNull()
                    if (danmu == null) {
                        loading = false
                        outcome.exceptionOrNull()?.message?.let { PlatformToast.show(it) }
                        return@launch
                    }
                    dismiss()
                    sheet.onLoad(danmu)
                }
            },
        )
    }
}

@Composable
fun CouiPlayerSelectSheet(
    payload: SelectDialogState?,
    onDismiss: () -> Unit,
) {
    CouiPlayerSheetHost(payload, onDismiss) { sheet, visible, dismiss ->
        val dark = CouiTheme.isDark
        val colors = couiSettingsPageColors(dark)
        val dialogColors = CouiDialogDefaults.themeColors(dark)
        val listState = rememberLazyListState()
        LaunchedEffect(visible.value) {
            if (visible.value) listState.scrollToItem(0)
        }
        BottomSheet(
            visible = visible,
            onDismissRequest = dismiss,
            dark = dark,
            material = null,
            colors = couiSheetColors(dark),
            showDragHandle = true,
            scrollableContent = false,
            sheetHeight = playerSheetHeight(0.6f),
            orientation = playerSheetOrientation(),
            leadingButton = playerCancelButton(visible.value, dismiss),
            trailingButton = playerConfirmButton(visible.value, dismiss),
            titleContent = {
                CouiText(
                    text = sheet.tip,
                    kind = CouiTextKind.SheetTitle,
                    color = dialogColors.title,
                )
            },
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        top = CouiPageDefaults.groupSpacing,
                        start = CouiPageDefaults.horizontalMargin,
                        end = CouiPageDefaults.horizontalMargin,
                        bottom = 16.dp,
                    )
                    .clip(CouiCardShape)
                    .background(colors.card),
            ) {
                itemsIndexed(sheet.items) { index, text ->
                    if (index > 0) {
                        CouiSettingsDivider(
                            startIndent = CouiPageDefaults.rowPadding,
                            endIndent = CouiPageDefaults.rowPadding,
                        )
                    }
                    val split = text.indexOf(' ')
                    val tail = if (split > 0) text.substring(split + 1).trim() else ""
                    CouiSettingsOptionRow(
                        title = if (split > 0) text.take(split) else text,
                        summary = tail.takeIf { it.isNotEmpty() },
                        selected = index == sheet.defaultIndex,
                        onClick = {
                            if (index != sheet.defaultIndex) {
                                sheet.onSelected(index)
                                dismiss()
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
fun CouiPlayerStepper(
    valueText: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dark = CouiTheme.isDark
    val colors = couiSettingsPageColors(dark)
    Row(
        modifier = modifier.width(150.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CouiPlayerStepButton(text = "-", colors = colors, onClick = onMinus)
        CouiText(
            text = valueText,
            kind = CouiTextKind.ItemValue,
            color = colors.title,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f),
        )
        CouiPlayerStepButton(text = "+", colors = colors, onClick = onPlus)
    }
}

@Composable
private fun CouiPlayerStepButton(
    text: String,
    colors: CouiPageColors,
    onClick: () -> Unit,
) {
    val dark = CouiTheme.isDark
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(CouiCardShape)
            .background(colors.background)
            .couiButtonFeedback(dark, interaction, true)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        CouiText(
            text = text,
            kind = CouiTextKind.ItemValue,
            color = colors.title,
        )
    }
}