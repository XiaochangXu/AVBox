package com.github.avbox.osc.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.avbox.osc.player.effect.PictureEffectUnavailableReason
import com.github.avbox.osc.player.effect.PicturePreset
import com.github.avbox.osc.player.effect.PictureProfile
import com.github.avbox.osc.player.state.ParamsChoice
import com.github.avbox.osc.player.state.ParamsSheetState
import com.github.avbox.osc.player.state.ParamsTab
import com.github.avbox.osc.player.state.PictureParamsState
import com.github.avbox.osc.ui.components.CouiCardShape
import com.github.avbox.osc.ui.components.CouiSelectableChip
import com.github.avbox.osc.ui.components.couiOnAccent
import com.github.avbox.osc.ui.components.CouiSettingsDivider
import com.github.avbox.osc.ui.components.CouiSettingsGroup
import com.github.avbox.osc.ui.components.CouiSettingsRow
import com.github.avbox.osc.ui.components.CouiSettingsSliderRow
import com.github.avbox.osc.ui.components.CouiSettingsSwitchRow
import com.github.avbox.osc.ui.components.couiSelectableChipContainer
import com.github.avbox.osc.ui.components.couiSettingsPageColors
import com.github.avbox.osc.ui.components.couiSheetColors
import com.github.avbox.shared.ui.resources.*
import com.itos.coui.dialog.CouiDialogDefaults
import com.itos.coui.effect.couiButtonFeedback
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.segmentbutton.SegmentedControl
import com.itos.coui.sheet.BottomSheet
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText
import com.itos.coui.theme.CouiTheme
import java.util.Locale
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

private const val PictureActionPressFlashMs = 150L

@Composable
fun CouiPlayerParamsSheet(
    payload: ParamsSheetState?,
    decodeChoice: ParamsChoice,
    tab: ParamsTab,
    onTabSelected: (ParamsTab) -> Unit,
    osdVisible: Boolean,
    onToggleOsd: () -> Unit,
    onDismiss: () -> Unit,
) {
    CouiPlayerSheetHost(payload, onDismiss, resetOnNewPayload = false) { sheet, visible, dismiss ->
        val dark = CouiTheme.isDark
        val dialogColors = CouiDialogDefaults.themeColors(dark)
        val scrollState = rememberScrollState()
        LaunchedEffect(visible.value) {
            if (visible.value) {
                scrollState.scrollTo(0)
            } else {
                sheet.picture?.onCompareChanged(false)
            }
        }
        BottomSheet(
            visible = visible,
            onDismissRequest = dismiss,
            dark = dark,
            material = null,
            colors = couiSheetColors(dark),
            showDragHandle = true,
            scrollableContent = false,
            sheetHeight = playerSheetHeight(0.9f),
            orientation = playerSheetOrientation(),
            leadingButton = playerCancelButton(visible.value, dismiss),
            trailingButton = playerConfirmButton(visible.value, dismiss),
            titleContent = {
                CouiText(
                    text = stringResource(Res.string.player_menu_more),
                    kind = CouiTextKind.SheetTitle,
                    color = dialogColors.title,
                )
            },
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(scrollState)
                    .padding(bottom = 16.dp),
            ) {
                if (sheet.picture != null) {
                    SegmentedControl(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = CouiPageDefaults.groupSpacing)
                            .padding(horizontal = CouiPageDefaults.horizontalMargin),
                        labels = listOf(
                            stringResource(Res.string.player_menu_params),
                            stringResource(Res.string.player_menu_picture),
                        ),
                        selectedIndex = if (tab == ParamsTab.Picture) 1 else 0,
                        onSelected = { onTabSelected(if (it == 1) ParamsTab.Picture else ParamsTab.Playback) },
                        commitOnRelease = true,
                    )
                }
                when (tab) {
                    ParamsTab.Playback -> CouiPlaybackParams(
                        sheet = sheet,
                        decodeChoice = decodeChoice,
                        osdVisible = osdVisible,
                        onToggleOsd = onToggleOsd,
                    )
                    ParamsTab.Picture -> sheet.picture?.let { CouiPictureParams(it) }
                }
            }
        }
    }
}

@Composable
private fun CouiPlaybackParams(
    sheet: ParamsSheetState,
    decodeChoice: ParamsChoice,
    osdVisible: Boolean,
    onToggleOsd: () -> Unit,
) {
    if (sheet.player.options.size > 1) {
        CouiParamsChoiceGroup(
            label = stringResource(Res.string.player_params_player),
            choice = sheet.player,
        )
    }
    CouiParamsChoiceGroup(
        label = stringResource(Res.string.settings_play_decode),
        choice = decodeChoice,
    )
    CouiParamsSliderGroup(
        label = stringResource(Res.string.player_params_speed),
        choice = sheet.speed,
    )
    CouiParamsChoiceGroup(
        label = stringResource(Res.string.live_group_scale),
        choice = sheet.scale,
    )
    CouiSettingsGroup(title = null) {
        CouiSettingsSwitchRow(
            title = stringResource(Res.string.player_info),
            checked = osdVisible,
            onCheckedChange = { onToggleOsd() },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CouiParamsChoiceGroup(
    label: String,
    choice: ParamsChoice,
) {
    CouiSettingsGroup(title = null) {
        CouiSettingsRow(title = label)
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            choice.options.forEachIndexed { index, option ->
                CouiSelectableChip(
                    text = option,
                    selected = index == choice.selected,
                    onClick = { choice.onSelect(index) },
                    containerColor = if (index == choice.selected) null else couiSelectableChipContainer(),
                )
            }
        }
    }
}

@Composable
private fun CouiParamsSliderGroup(
    label: String,
    choice: ParamsChoice,
) {
    if (choice.options.isEmpty()) return
    if (choice.options.size == 1) {
        CouiSettingsGroup(title = null) {
            CouiSettingsRow(
                title = label,
                valueText = choice.options.first(),
            )
        }
        return
    }
    val optionCount = choice.options.size
    var index by remember(choice) { mutableFloatStateOf(choice.selected.toFloat()) }
    val stop = paramsSliderIndex(index, optionCount)
    CouiSettingsGroup(title = null) {
        CouiSettingsSliderRow(
            title = label,
            value = index,
            onValueChange = { index = it },
            onValueChangeFinished = { choice.onSelect(paramsSliderIndex(index, optionCount)) },
            valueRange = paramsSliderRange(optionCount),
            steps = paramsSliderSteps(optionCount),
            valueText = choice.options[stop],
        )
    }
}

@Composable
private fun CouiPictureParams(state: PictureParamsState) {
    val dark = CouiTheme.isDark
    val colors = couiSettingsPageColors(dark)
    var tuning by remember(state) { mutableStateOf(state.tuning) }
    DisposableEffect(Unit) {
        onDispose { state.onCompareChanged(false) }
    }
    pictureUnavailableHintRes(state.unavailableReason)?.let { hintRes ->
        CouiText(
            text = stringResource(hintRes),
            kind = CouiTextKind.ItemSummary,
            color = colors.summary,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
        )
    }
    CouiPicturePresetGroup(state)
    CouiPictureAnime4kGroup(state)
    if (state.preset.adjustable) {
        PictureTuningSpecs.forEach { spec ->
            CouiTuningSlider(
                label = stringResource(spec.labelRes),
                value = spec.valueOf(tuning),
                range = spec.range,
                format = spec.format,
            ) {
                tuning = spec.apply(tuning, it)
                state.onTuningChanged(tuning)
            }
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        CouiHoldChip(
            text = stringResource(Res.string.player_picture_compare),
            onPressed = state.onCompareChanged,
            modifier = Modifier.weight(1f),
        )
        CouiSelectableChip(
            text = stringResource(Res.string.player_picture_reset),
            selected = false,
            onClick = state.onReset,
            shape = CouiCardShape,
            fontSize = 14.sp,
            pressedContainerColor = colors.accent,
            pressFlashMs = PictureActionPressFlashMs,
            modifier = Modifier
                .weight(1f)
                .height(40.dp),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CouiPicturePresetGroup(state: PictureParamsState) {
    CouiSettingsGroup(title = null) {
        CouiSettingsRow(
            title = stringResource(Res.string.player_picture_preset),
        )
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PicturePreset.entries.forEach { preset ->
                CouiSelectableChip(
                    text = stringResource(picturePresetLabelRes(preset)),
                    selected = state.preset == preset,
                    onClick = { state.onPresetSelected(preset) },
                    containerColor = if (state.preset == preset) null else couiSelectableChipContainer(),
                )
            }
        }
    }
}

@Composable
private fun CouiPictureAnime4kGroup(state: PictureParamsState) {
    val colors = couiSettingsPageColors()
    CouiSettingsGroup(title = null) {
        CouiSettingsSwitchRow(
            title = stringResource(Res.string.player_anime4k_title),
            subtitle = stringResource(state.anime4kTierText),
            checked = state.anime4kEnabled,
            onCheckedChange = { state.onAnime4kToggled(it) },
        )
        if (state.anime4kEnabled) {
            CouiSettingsDivider(
                startIndent = CouiPageDefaults.rowPadding,
                endIndent = CouiPageDefaults.rowPadding,
            )
            CouiSettingsSwitchRow(
                title = stringResource(Res.string.player_anime4k_deblur),
                checked = state.anime4kDeblur,
                onCheckedChange = { state.onAnime4kDeblurToggled(it) },
            )
            CouiSettingsDivider(
                startIndent = CouiPageDefaults.rowPadding,
                endIndent = CouiPageDefaults.rowPadding,
            )
            var sharpen by remember(state) { mutableStateOf(state.anime4kSharpen) }
            CouiSettingsSliderRow(
                title = stringResource(Res.string.player_anime4k_sharpen),
                value = sharpen,
                onValueChange = {
                    sharpen = it
                    state.onAnime4kSharpenChanged(it)
                },
                onValueChangeFinished = {},
                valueRange = 0f..1f,
                valueText = String.format(Locale.US, "%.2f", sharpen),
            )
        }
        if (state.anime4kUnavailable) {
            CouiText(
                text = stringResource(Res.string.player_anime4k_unavailable),
                kind = CouiTextKind.ItemSummary,
                color = colors.summary,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun CouiTuningSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    format: String,
    onValueChange: (Float) -> Unit,
) {
    CouiSettingsGroup(title = null) {
        CouiSettingsSliderRow(
            title = label,
            value = value,
            onValueChange = onValueChange,
            onValueChangeFinished = {},
            valueRange = range,
            valueText = String.format(Locale.US, format, value),
        )
    }
}

@Composable
private fun CouiHoldChip(
    text: String,
    onPressed: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dark = CouiTheme.isDark
    val colors = couiSettingsPageColors(dark)
    val interaction = remember { MutableInteractionSource() }
    var pressed by remember { mutableStateOf(false) }
    Box(
        modifier = modifier
            .height(40.dp)
            .clip(CouiCardShape)
            .background(if (pressed) colors.accent else colors.card)
            .couiButtonFeedback(dark, interaction, true)
            .pointerInput(onPressed) {
                detectTapGestures(
                    onPress = {
                        pressed = true
                        onPressed(true)
                        tryAwaitRelease()
                        pressed = false
                        onPressed(false)
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        CouiText(
            text = text,
            kind = CouiTextKind.ItemValue,
            color = if (pressed) couiOnAccent(colors.accent) else colors.title,
        )
    }
}
