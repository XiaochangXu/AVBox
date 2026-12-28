package com.github.avbox.osc.ui.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import com.github.avbox.osc.player.effect.PictureEffectUnavailableReason
import com.github.avbox.osc.player.effect.PicturePreset
import com.github.avbox.osc.player.effect.PictureProfile
import com.github.avbox.osc.player.state.PictureParamsState
import com.github.avbox.shared.ui.resources.*
import java.util.Locale
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PictureParams(state: PictureParamsState) {
    var tuning by remember(state) { mutableStateOf(state.tuning) }
    DisposableEffect(Unit) {
        onDispose { state.onCompareChanged(false) }
    }
    Column(Modifier.fillMaxWidth()) {
        pictureUnavailableHintRes(state.unavailableReason)?.let { hintRes ->
            Text(
                text = stringResource(hintRes),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = playerTextSize(PlayerDims.TS_18),
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(playerDim(PlayerDims.VS_15)))
        }
        ParamsGroupHeader(Res.string.player_picture_preset, Res.drawable.player_ic_params_preset)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(playerDim(PlayerDims.VS_10)),
            verticalArrangement = Arrangement.spacedBy(playerDim(PlayerDims.VS_10)),
        ) {
            PicturePreset.entries.forEach { preset ->
                SheetButton(
                    text = stringResource(picturePresetLabelRes(preset)),
                    selected = state.preset == preset,
                    onClick = { state.onPresetSelected(preset) },
                    contentPadding = playerDim(PlayerDims.VS_20),
                    iconRes = if (preset == PicturePreset.Custom) Res.drawable.ic_edit else null,
                )
            }
        }
        Spacer(Modifier.height(playerDim(PlayerDims.VS_20)))
        ParamsGroupDivider()
        ParamsGroupHeader(Res.string.player_anime4k_title, valueText = stringResource(state.anime4kTierText))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(playerDim(PlayerDims.VS_10)),
        ) {
            SheetButton(
                text = stringResource(if (state.anime4kEnabled) Res.string.common_on else Res.string.common_off),
                selected = state.anime4kEnabled,
                onClick = { state.onAnime4kToggled(!state.anime4kEnabled) },
                contentPadding = playerDim(PlayerDims.VS_20),
                modifier = Modifier.weight(1f),
            )
            if (state.anime4kEnabled) {
                SheetButton(
                    text = stringResource(Res.string.player_anime4k_deblur),
                    selected = state.anime4kDeblur,
                    onClick = { state.onAnime4kDeblurToggled(!state.anime4kDeblur) },
                    contentPadding = playerDim(PlayerDims.VS_20),
                    modifier = Modifier.weight(1f),
                )
            }
        }
        if (state.anime4kEnabled) {
            var sharpen by remember(state) { mutableStateOf(state.anime4kSharpen) }
            PictureSlider(Res.string.player_anime4k_sharpen, sharpen, 0f..1f, "%.2f") {
                sharpen = it
                state.onAnime4kSharpenChanged(it)
            }
        }
        if (state.anime4kUnavailable) {
            Spacer(Modifier.height(playerDim(PlayerDims.VS_15)))
            Text(
                text = stringResource(Res.string.player_anime4k_unavailable),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = playerTextSize(PlayerDims.TS_18),
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(playerDim(PlayerDims.VS_20)))
        ParamsGroupDivider()
        if (state.preset.adjustable) {
            PictureTuningSpecs.forEach { spec ->
                PictureSlider(
                    spec.labelRes,
                    spec.valueOf(tuning),
                    spec.range,
                    spec.format,
                ) {
                    tuning = spec.apply(tuning, it)
                    state.onTuningChanged(tuning)
                }
            }
            ParamsGroupDivider()
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(playerDim(PlayerDims.VS_10)),
        ) {
            HoldCompareButton(state, Modifier.weight(1f))
            SheetActionButton(
                text = stringResource(Res.string.player_picture_reset),
                onClick = state.onReset,
                iconRes = Res.drawable.player_ic_params_reset,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun PictureSlider(
    labelRes: StringResource,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    format: String,
    onValueChange: (Float) -> Unit,
) {
    ParamsGroupHeader(labelRes, valueText = String.format(Locale.US, format, value))
    val sliderState = remember(range) { SliderState(value, 0, range) }
    sliderState.value = value
    Slider(
        state = sliderState,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(playerDim(PlayerDims.VS_15)))
}

@Composable
private fun HoldCompareButton(state: PictureParamsState, modifier: Modifier = Modifier) {
    var pressed by remember { mutableStateOf(false) }
    SheetButton(
        text = stringResource(Res.string.player_picture_compare),
        onClick = {},
        selected = pressed,
        onPressChange = {
            pressed = it
            state.onCompareChanged(it)
        },
        iconRes = Res.drawable.player_ic_params_compare,
        modifier = modifier,
    )
}
