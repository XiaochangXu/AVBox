package com.github.avbox.osc.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.github.avbox.osc.ui.components.CouiSettingsDivider
import com.github.avbox.osc.ui.components.CouiSettingsGroup
import com.github.avbox.osc.ui.components.CouiSettingsOptionRow
import com.github.avbox.osc.ui.components.CouiSettingsSwitchRow
import com.github.avbox.osc.ui.components.SheetHeightFraction
import com.github.avbox.osc.ui.components.couiSettingsPageColors
import com.github.avbox.osc.ui.components.couiSheetColors
import com.github.avbox.shared.ui.resources.*
import com.itos.coui.dialog.CouiDialogDefaults
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.sheet.BottomSheet
import com.itos.coui.sheet.CouiSheetButton
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText
import com.itos.coui.theme.CouiTheme
import java.util.Date
import org.jetbrains.compose.resources.stringResource

private val LiveSettingsSheetMaxHeight = 560.dp

@Composable
internal fun CouiEpgSheet(
    visible: MutableState<Boolean>,
    epg: LiveEpgUi,
    onDismiss: () -> Unit,
    onRowClicked: (Int) -> Boolean,
) {
    val dark = CouiTheme.isDark
    val dialogColors = CouiDialogDefaults.themeColors(dark)
    val colors = couiSettingsPageColors(dark)
    val listState = rememberLazyListState()
    LaunchedEffect(visible.value) {
        if (visible.value) listState.scrollToItem(0)
    }
    val channelName = epg.channelName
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
                text = if (channelName.isEmpty()) {
                    stringResource(Res.string.live_epg)
                } else {
                    stringResource(Res.string.live_epg_of, channelName)
                },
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
        val epgList = epg.epgList
        if (epgList.isEmpty()) {
            CouiText(
                text = stringResource(Res.string.live_epg_empty),
                kind = CouiTextKind.ItemSummary,
                color = dialogColors.message,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 32.dp),
            )
        } else {
            val canCatchup = epg.canCatchup
            val now = Date()
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(top = CouiPageDefaults.groupSpacing, bottom = 16.dp),
            ) {
                itemsIndexed(epgList) { index, item ->
                    val isNow = item.startdateTime != null && item.enddateTime != null &&
                        !now.before(item.startdateTime) && !now.after(item.enddateTime)
                    val rowClickable = item.startdateTime != null && !now.before(item.startdateTime) &&
                        (canCatchup || (item.enddateTime != null && !now.after(item.enddateTime)))
                    val selected = index == epg.lookBackIndex
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = rowClickable) {
                                if (onRowClicked(index)) onDismiss()
                            }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CouiText(
                            text = item.start + "-" + item.end,
                            kind = CouiTextKind.ItemSummary,
                            color = colors.summary,
                        )
                        Spacer(Modifier.width(12.dp))
                        CouiText(
                            text = item.title.orEmpty(),
                            kind = CouiTextKind.ItemTitle,
                            color = when {
                                selected -> colors.accent
                                isNow -> colors.title
                                rowClickable -> colors.title
                                else -> colors.disabled
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        when {
                            selected -> CouiText(
                                text = stringResource(Res.string.live_replaying),
                                kind = CouiTextKind.ItemSummary,
                                color = colors.accent,
                            )
                            isNow -> CouiText(
                                text = stringResource(Res.string.live_now_playing),
                                kind = CouiTextKind.ItemSummary,
                                color = colors.accent,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun CouiLiveSettingsSheet(
    visible: MutableState<Boolean>,
    settings: LiveSettingsUi,
    onDismiss: () -> Unit,
    onItemClick: (Int, Int) -> Unit,
    onItemLongClick: (Int) -> Unit,
) {
    val dark = CouiTheme.isDark
    val dialogColors = CouiDialogDefaults.themeColors(dark)
    val listState = rememberLazyListState()
    LaunchedEffect(visible.value) {
        if (visible.value) listState.scrollToItem(0)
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
                text = stringResource(Res.string.live_settings),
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
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxWidth().heightIn(max = LiveSettingsSheetMaxHeight),
            contentPadding = PaddingValues(bottom = 16.dp),
        ) {
            settings.groups.forEach { group ->
                item(key = "sg" + group.groupIndex) {
                    CouiSettingsGroup(
                        title = if (group.longPressDelete) {
                            stringResource(Res.string.live_group_long_press_delete, group.title)
                        } else {
                            group.title
                        },
                    ) {
                        group.items.forEachIndexed { index, item ->
                            if (index > 0) {
                                CouiSettingsDivider(
                                    startIndent = CouiPageDefaults.rowPadding,
                                    endIndent = CouiPageDefaults.rowPadding,
                                )
                            }
                            if (group.switchRow) {
                                CouiSettingsSwitchRow(
                                    title = item.title,
                                    checked = item.checked,
                                    onCheckedChange = { onItemClick(group.groupIndex, item.itemIndex) },
                                )
                            } else {
                                CouiSettingsOptionRow(
                                    title = item.title,
                                    selected = item.selected,
                                    onClick = { onItemClick(group.groupIndex, item.itemIndex) },
                                    onLongClick = if (group.groupIndex == LiveSettingsSnapshot.CONFIG_GROUP_INDEX && item.itemIndex > 0) {
                                        { onItemLongClick(item.itemIndex - 1) }
                                    } else {
                                        null
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
