package com.github.avbox.osc.ui.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import com.github.avbox.osc.player.state.ParamsChoice
import com.github.avbox.osc.player.state.ParamsSheetState
import com.github.avbox.osc.player.state.ParamsTab
import com.github.avbox.osc.ui.components.AVBoxBottomSheet
import com.github.avbox.osc.ui.components.CapsuleSegmentedButton
import com.github.avbox.osc.ui.components.LocalSheetDismissThen
import com.github.avbox.osc.ui.components.SegmentOption
import com.github.avbox.osc.ui.components.SegmentStyle
import com.github.avbox.shared.ui.resources.*
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

@Composable
fun PlayerParamsSheet(
    sheet: ParamsSheetState,
    decodeChoice: ParamsChoice,
    tab: ParamsTab,
    onTabSelected: (ParamsTab) -> Unit,
    osdVisible: Boolean,
    onToggleOsd: () -> Unit,
    slideFromEnd: Boolean,
    onDismiss: () -> Unit,
) {
    AVBoxBottomSheet(
        onDismissRequest = onDismiss,
        slideFromEnd = slideFromEnd,
        title = stringResource(Res.string.player_menu_more),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(
                    start = playerDim(PlayerDims.VS_30),
                    end = playerDim(PlayerDims.VS_30),
                    bottom = playerDim(PlayerDims.VS_30),
                ),
        ) {
            if (sheet.picture != null) {
                CapsuleSegmentedButton(
                    options = listOf(
                        SegmentOption(
                            label = stringResource(Res.string.player_menu_params),
                            value = ParamsTab.Playback,
                            iconPainter = painterResource(Res.drawable.player_ic_params_playback),
                        ),
                        SegmentOption(
                            label = stringResource(Res.string.player_menu_picture),
                            value = ParamsTab.Picture,
                            iconPainter = painterResource(Res.drawable.player_ic_params_picture),
                        ),
                    ),
                    selectedValue = tab,
                    onOptionSelected = onTabSelected,
                    modifier = Modifier.fillMaxWidth(),
                    style = SegmentStyle.Separated,
                    containerColor = MaterialTheme.colorScheme.surfaceBright,
                    pressMorph = true,
                )
                Spacer(Modifier.height(playerDim(PlayerDims.VS_30)))
            }
            when (tab) {
                ParamsTab.Playback -> PlaybackParams(sheet, decodeChoice, osdVisible, onToggleOsd, onDismiss)
                ParamsTab.Picture -> sheet.picture?.let { PictureParams(it) }
            }
        }
    }
}

@Composable
private fun PlaybackParams(
    sheet: ParamsSheetState,
    decodeChoice: ParamsChoice,
    osdVisible: Boolean,
    onToggleOsd: () -> Unit,
    onDismiss: () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        ParamsChoiceGroup(Res.string.player_params_player, sheet.player, Res.drawable.player_ic_params_player)
        ParamsGroupDivider()
        ParamsChoiceGroup(Res.string.settings_play_decode, decodeChoice, Res.drawable.player_ic_params_decode)
        ParamsGroupDivider()
        ParamsSliderGroup(Res.string.player_params_speed, sheet.speed, Res.drawable.player_ic_params_speed)
        ParamsGroupDivider()
        ParamsTimeGroup(sheet)
        ParamsGroupDivider()
        ParamsChoiceGroup(Res.string.live_group_scale, sheet.scale, Res.drawable.player_ic_params_scale)
        ParamsGroupDivider()
        SheetButton(
            text = stringResource(Res.string.player_info),
            iconRes = Res.drawable.ic_settings_about,
            selected = osdVisible,
            onClick = onToggleOsd,
            modifier = Modifier.fillMaxWidth(),
        )
        sheet.onSearchDanmu?.let { onSearch ->
            Spacer(Modifier.height(playerDim(PlayerDims.VS_30)))
            val dismissThen = LocalSheetDismissThen.current
            SheetButton(
                text = stringResource(Res.string.player_menu_search_danmu),
                iconRes = Res.drawable.player_ic_menu_danmu,
                onClick = {
                    dismissThen {
                        onSearch()
                        onDismiss()
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ParamsChoiceGroup(
    labelRes: StringResource,
    choice: ParamsChoice,
    iconRes: DrawableResource? = null,
) {
    ParamsGroupHeader(labelRes, iconRes)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(playerDim(PlayerDims.VS_10)),
        verticalArrangement = Arrangement.spacedBy(playerDim(PlayerDims.VS_10)),
    ) {
        choice.options.forEachIndexed { index, option ->
            SheetButton(
                text = option,
                selected = index == choice.selected,
                onClick = { choice.onSelect(index) },
                contentPadding = playerDim(PlayerDims.VS_20),
            )
        }
    }
}

@Composable
fun ParamsGroupHeader(
    labelRes: StringResource,
    iconRes: DrawableResource? = null,
    valueText: String? = null,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (iconRes != null) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(playerDim(PlayerDims.VS_24)),
            )
            Spacer(Modifier.width(playerDim(PlayerDims.VS_10)))
        }
        Text(
            text = stringResource(labelRes),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = playerTextSize(PlayerDims.TS_22),
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
        )
        valueText?.let {
            Text(
                text = it,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = playerTextSize(PlayerDims.TS_22),
                fontWeight = FontWeight.Medium,
            )
        }
    }
    Spacer(Modifier.height(playerDim(PlayerDims.VS_10)))
}

@Composable
fun ParamsGroupDivider() {
    Spacer(Modifier.height(playerDim(PlayerDims.VS_15)))
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Spacer(Modifier.height(playerDim(PlayerDims.VS_15)))
}

@Composable
private fun ParamsSliderGroup(
    labelRes: StringResource,
    choice: ParamsChoice,
    iconRes: DrawableResource? = null,
) {
    var index by remember(choice) { mutableFloatStateOf(choice.selected.toFloat()) }
    val stop = index.roundToInt().coerceIn(choice.options.indices)
    ParamsGroupHeader(labelRes, iconRes, choice.options[stop])
    val sliderSteps = choice.options.size - 2
    val sliderRange = 0f..(choice.options.size - 1).toFloat()
    val sliderState = remember(sliderSteps, sliderRange) { SliderState(index, sliderSteps, sliderRange) }
    sliderState.value = index
    Slider(
        state = sliderState,
        onValueChange = { index = it },
        onValueChangeFinished = { choice.onSelect(index.roundToInt().coerceIn(choice.options.indices)) },
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun ParamsTimeGroup(sheet: ParamsSheetState) {
    ParamsGroupHeader(Res.string.player_params_time, Res.drawable.player_ic_params_time)
    val startActive = sheet.timeStartText.isNotEmpty()
    val endActive = sheet.timeEndText.isNotEmpty()
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(playerDim(PlayerDims.VS_10)),
    ) {
        SheetButton(
            text = timeMarkText(sheet.timeStartText, Res.string.player_time_start, Res.string.player_params_set_start),
            iconRes = Res.drawable.player_ic_params_time_start,
            selected = startActive,
            onClick = sheet.onSetTimeStart,
            modifier = Modifier.weight(1f),
        )
        SheetButton(
            text = timeMarkText(sheet.timeEndText, Res.string.player_time_end, Res.string.player_params_set_end),
            iconRes = Res.drawable.player_ic_params_time_end,
            selected = endActive,
            onClick = sheet.onSetTimeEnd,
            modifier = Modifier.weight(1f),
        )
        SheetActionButton(
            text = stringResource(Res.string.common_clear),
            iconRes = Res.drawable.ic_delete,
            onClick = sheet.onResetTime,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun timeMarkText(time: String, labelRes: StringResource, setRes: StringResource): String =
    if (time.isEmpty()) stringResource(setRes) else "${stringResource(labelRes)} $time"
