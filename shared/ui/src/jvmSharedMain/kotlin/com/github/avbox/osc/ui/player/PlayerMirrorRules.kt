package com.github.avbox.osc.ui.player

import com.github.avbox.osc.player.effect.PictureEffectUnavailableReason
import com.github.avbox.osc.player.effect.PicturePreset
import com.github.avbox.osc.player.effect.PictureProfile
import com.github.avbox.osc.ui.settings.DanmuSettingsUi
import com.github.avbox.shared.ui.resources.*
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.StringResource

val DanmuSpeedPresets: List<Float> = listOf(2.4f, 1.8f, 1.5f, 1.0f)

val DanmuSpeedLabelRes: List<StringResource> = listOf(
    Res.string.danmu_speed_very_slow,
    Res.string.danmu_speed_slow,
    Res.string.danmu_speed_normal,
    Res.string.danmu_speed_fast,
)

data class DanmuSettingsDraft(
    val useRandomColor: Boolean,
    val speedIndex: Int,
    val sizeTenths: Int,
    val maxLine: Int,
    val alphaPercent: Int,
) {
    val speedValue: Float get() = DanmuSpeedPresets[speedIndex]
    val sizeScale: Float get() = sizeTenths / 10f
    val alpha: Float get() = alphaPercent / 100f
}

fun danmuSettingsDraft(settings: DanmuSettingsUi): DanmuSettingsDraft = DanmuSettingsDraft(
    useRandomColor = settings.randomColor,
    speedIndex = DanmuSpeedPresets.indexOf(settings.speed).coerceAtLeast(0),
    sizeTenths = Math.round(settings.sizeScale * 10),
    maxLine = settings.maxLine,
    alphaPercent = Math.round(settings.alpha * 100),
)

fun DanmuSettingsDraft.withRandomColor(randomColor: Boolean): DanmuSettingsDraft =
    copy(useRandomColor = randomColor)

fun DanmuSettingsDraft.withSpeedIndex(index: Int): DanmuSettingsDraft =
    copy(speedIndex = index.coerceIn(0, DanmuSpeedPresets.lastIndex))

fun DanmuSettingsDraft.adjustSize(delta: Int): DanmuSettingsDraft =
    copy(sizeTenths = (sizeTenths + delta).coerceIn(6, 20))

fun DanmuSettingsDraft.adjustLine(delta: Int): DanmuSettingsDraft =
    copy(maxLine = (maxLine + delta).coerceIn(1, 15))

fun DanmuSettingsDraft.adjustAlpha(delta: Int): DanmuSettingsDraft =
    copy(alphaPercent = (alphaPercent + delta).coerceIn(10, 100))

fun picturePresetLabelRes(preset: PicturePreset): StringResource = when (preset) {
    PicturePreset.Original -> Res.string.player_scale_origin
    PicturePreset.Natural -> Res.string.player_picture_preset_natural
    PicturePreset.Vivid -> Res.string.player_picture_preset_vivid
    PicturePreset.Clear -> Res.string.player_picture_preset_clear
    PicturePreset.Bright -> Res.string.player_picture_preset_bright
    PicturePreset.Cinema -> Res.string.player_picture_preset_cinema
    PicturePreset.Soft -> Res.string.player_picture_preset_soft
    PicturePreset.Warm -> Res.string.player_picture_preset_warm
    PicturePreset.Cool -> Res.string.player_picture_preset_cool
    PicturePreset.Comfort -> Res.string.player_picture_preset_comfort
    PicturePreset.Anime -> Res.string.player_picture_preset_anime
    PicturePreset.Sport -> Res.string.player_picture_preset_sport
    PicturePreset.Game -> Res.string.player_picture_preset_game
    PicturePreset.Custom -> Res.string.player_picture_preset_custom
}

fun pictureUnavailableHintRes(reason: PictureEffectUnavailableReason): StringResource? = when (reason) {
    PictureEffectUnavailableReason.None -> null
    PictureEffectUnavailableReason.Tunneling -> Res.string.player_picture_unavailable_tunnel
    PictureEffectUnavailableReason.Hdr -> Res.string.player_picture_unavailable_hdr
    PictureEffectUnavailableReason.DecoderUnsupported -> Res.string.player_picture_unavailable_decoder
}

enum class PictureTuningField {
    Saturation,
    Contrast,
    Brightness,
    Gamma,
    Hue,
    Temperature,
    Sharpness,
    ShadowLift,
}

data class PictureTuningSpec(
    val field: PictureTuningField,
    val labelRes: StringResource,
    val range: ClosedFloatingPointRange<Float>,
    val format: String,
) {
    fun valueOf(profile: PictureProfile): Float = when (field) {
        PictureTuningField.Saturation -> profile.saturation
        PictureTuningField.Contrast -> profile.contrast
        PictureTuningField.Brightness -> profile.brightness
        PictureTuningField.Gamma -> profile.gamma
        PictureTuningField.Hue -> profile.hue
        PictureTuningField.Temperature -> profile.temperature
        PictureTuningField.Sharpness -> profile.sharpness
        PictureTuningField.ShadowLift -> profile.shadowLift
    }

    fun apply(profile: PictureProfile, value: Float): PictureProfile = when (field) {
        PictureTuningField.Saturation -> profile.copy(saturation = value)
        PictureTuningField.Contrast -> profile.copy(contrast = value)
        PictureTuningField.Brightness -> profile.copy(brightness = value)
        PictureTuningField.Gamma -> profile.copy(gamma = value)
        PictureTuningField.Hue -> profile.copy(hue = value)
        PictureTuningField.Temperature -> profile.copy(temperature = value)
        PictureTuningField.Sharpness -> profile.copy(sharpness = value)
        PictureTuningField.ShadowLift -> profile.copy(shadowLift = value)
    }
}

val PictureTuningSpecs: List<PictureTuningSpec> = listOf(
    PictureTuningSpec(
        PictureTuningField.Saturation,
        Res.string.player_picture_saturation,
        PictureProfile.MIN_SATURATION..PictureProfile.MAX_SATURATION,
        "%.2f",
    ),
    PictureTuningSpec(
        PictureTuningField.Contrast,
        Res.string.player_picture_contrast,
        PictureProfile.MIN_CONTRAST..PictureProfile.MAX_CONTRAST,
        "%.2f",
    ),
    PictureTuningSpec(
        PictureTuningField.Brightness,
        Res.string.player_picture_brightness,
        PictureProfile.MIN_BRIGHTNESS..PictureProfile.MAX_BRIGHTNESS,
        "%+.3f",
    ),
    PictureTuningSpec(
        PictureTuningField.Gamma,
        Res.string.player_picture_gamma,
        PictureProfile.MIN_GAMMA..PictureProfile.MAX_GAMMA,
        "%.2f",
    ),
    PictureTuningSpec(
        PictureTuningField.Hue,
        Res.string.player_picture_hue,
        PictureProfile.MIN_HUE..PictureProfile.MAX_HUE,
        "%+.0f",
    ),
    PictureTuningSpec(
        PictureTuningField.Temperature,
        Res.string.player_picture_temperature,
        PictureProfile.MIN_TEMPERATURE..PictureProfile.MAX_TEMPERATURE,
        "%+.0f",
    ),
    PictureTuningSpec(
        PictureTuningField.Sharpness,
        Res.string.player_picture_sharpness,
        PictureProfile.MIN_SHARPNESS..PictureProfile.MAX_SHARPNESS,
        "%.2f",
    ),
    PictureTuningSpec(
        PictureTuningField.ShadowLift,
        Res.string.player_picture_shadow,
        PictureProfile.MIN_SHADOW_LIFT..PictureProfile.MAX_SHADOW_LIFT,
        "%.2f",
    ),
)

fun paramsSliderSteps(optionCount: Int): Int = (optionCount - 2).coerceAtLeast(0)

fun paramsSliderRange(optionCount: Int): ClosedFloatingPointRange<Float> =
    0f..(optionCount - 1).coerceAtLeast(0).toFloat()

fun paramsSliderIndex(value: Float, optionCount: Int): Int =
    if (optionCount <= 0) 0 else value.roundToInt().coerceIn(0, optionCount - 1)

fun playerTopBarVisible(topLeftVisible: Boolean, topRightVisible: Boolean, previewMode: Boolean): Boolean =
    topLeftVisible || (topRightVisible && !previewMode)

fun playerGestureSessionBlocked(overlayPanelOpen: Boolean, width: Int, height: Int): Boolean =
    overlayPanelOpen || width <= 0 || height <= 0
