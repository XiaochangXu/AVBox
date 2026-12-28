package com.github.avbox.osc.ui.page

import android.content.pm.PackageManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.github.avbox.osc.player.core.PlayerScale
import com.github.avbox.osc.player.effect.anime4k.Anime4kTier
import com.github.avbox.osc.ui.components.CouiSettingsDivider
import com.github.avbox.osc.ui.components.CouiSettingsGroup
import com.github.avbox.osc.ui.components.CouiSettingsOptionMenuRow
import com.github.avbox.osc.ui.components.CouiSettingsSliderRow
import com.github.avbox.osc.ui.components.CouiSettingsSwitchRow
import com.github.avbox.osc.ui.platform.PlaySettingsPort
import com.github.avbox.osc.ui.settings.PlaybackSettingsActions
import com.github.avbox.osc.ui.settings.PlaybackSettingsUi
import com.github.avbox.shared.ui.resources.*
import com.itos.coui.layout.CouiPageDefaults
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.stringResource

private const val DecodeHard = "硬解码" // i18n: keep
private const val DecodeSoft = "软解码" // i18n: keep

@Composable
fun CouiPlaySettingsScreen(
    settings: PlaybackSettingsUi,
    actions: PlaybackSettingsActions,
    musicAutoOpenPage: Boolean,
    onMusicAutoOpenPageChange: (Boolean) -> Unit,
    onNavigateBack: () -> Unit,
) {
    val pipSupported = LocalContext.current.packageManager.hasSystemFeature(
        PackageManager.FEATURE_PICTURE_IN_PICTURE,
    )
    var showPrewarmWarning by remember { mutableStateOf(false) }
    var sliderPreloadDuration by remember(settings.preloadDuration) { mutableIntStateOf(settings.preloadDuration) }
    var sliderCacheSize by remember(settings.exoCacheSizeMb) { mutableIntStateOf(settings.exoCacheSizeMb) }
    val playerTypes = PlaySettingsPort.playerTypes().sortedDescending()
    val currentPlayType = if (playerTypes.contains(settings.playType)) settings.playType else 2
    val playerNames = playerTypes.map { PlaySettingsPort.playerName(it) }
    val renderOptions = listOf("SurfaceView", "TextureView")
    val scales = listOf(
        PlayerScale.DEFAULT to stringResource(Res.string.common_default),
        PlayerScale.RATIO_16_9 to "16:9",
        PlayerScale.RATIO_4_3 to "4:3",
        PlayerScale.MATCH_PARENT to stringResource(Res.string.player_scale_fill),
        PlayerScale.ORIGINAL to stringResource(Res.string.player_scale_origin),
        PlayerScale.CENTER_CROP to stringResource(Res.string.player_scale_crop),
    )
    val decodeLabels = listOf(
        stringResource(Res.string.player_decode_hard),
        stringResource(Res.string.player_decode_soft),
    )
    val decodeValue = when (settings.exoDecode) {
        DecodeSoft -> decodeLabels[1]
        DecodeHard -> decodeLabels[0]
        else -> settings.exoDecode
    }
    val tiers = Anime4kTier.entries
    val tierLabels = tiers.map { stringResource(it.labelRes) }
    val tierIndex = tiers.indexOfFirst { it.name == settings.anime4kTier }.coerceAtLeast(0)
    val cacheSizeText = if (sliderCacheSize >= 1024) {
        "%.3f".format(sliderCacheSize / 1024f).trimEnd('0').trimEnd('.') + "GB"
    } else {
        "${sliderCacheSize}MB"
    }

    CouiSettingsScaffold(
        title = stringResource(Res.string.settings_play),
        onNavigateBack = onNavigateBack,
    ) {
        CouiSettingsGroup(title = stringResource(Res.string.settings_group_play_picture)) {
            CouiSettingsOptionMenuRow(
                title = stringResource(Res.string.settings_play_kernel),
                valueText = PlaySettingsPort.playerName(currentPlayType),
                options = playerNames,
                selectedIndex = playerTypes.indexOf(currentPlayType).coerceAtLeast(0),
                onSelect = { index -> actions.setPlayType(playerTypes[index]) },
            )
            CouiSettingsDivider(startIndent = CouiPageDefaults.rowPadding)
            CouiSettingsOptionMenuRow(
                title = stringResource(Res.string.settings_play_render),
                valueText = PlaySettingsPort.renderName(settings.playRender),
                options = renderOptions,
                selectedIndex = 1 - settings.playRender,
                onSelect = { index -> actions.setPlayRender(1 - index) },
            )
            CouiSettingsDivider(startIndent = CouiPageDefaults.rowPadding)
            CouiSettingsOptionMenuRow(
                title = stringResource(Res.string.settings_play_scale),
                valueText = PlaySettingsPort.scaleName(settings.playScale),
                options = scales.map { it.second },
                selectedIndex = scales.indexOfFirst { it.first == settings.playScale },
                onSelect = { index -> actions.setPlayScale(scales[index].first) },
            )
            CouiSettingsDivider(startIndent = CouiPageDefaults.rowPadding)
            CouiSettingsOptionMenuRow(
                title = stringResource(Res.string.settings_play_decode),
                valueText = decodeValue,
                enabled = currentPlayType == 2,
                options = decodeLabels,
                selectedIndex = if (settings.exoDecode == DecodeSoft) 1 else 0,
                onSelect = { index -> actions.setExoDecode(if (index == 1) DecodeSoft else DecodeHard) },
            )
            CouiSettingsDivider(startIndent = CouiPageDefaults.rowPadding)
            CouiSettingsOptionMenuRow(
                title = stringResource(Res.string.settings_play_anime4k),
                valueText = tierLabels[tierIndex],
                enabled = currentPlayType == 2,
                options = tierLabels,
                selectedIndex = tierIndex,
                onSelect = { index -> actions.setAnime4kTier(tiers[index].name) },
            )
        }

        CouiSettingsGroup(title = stringResource(Res.string.settings_group_play_behavior)) {
            CouiSettingsSwitchRow(
                title = stringResource(Res.string.settings_play_kernel_prewarm),
                subtitle = stringResource(Res.string.settings_play_kernel_prewarm_subtitle),
                checked = settings.kernelPrewarm,
                onCheckedChange = { checked ->
                    if (checked) {
                        showPrewarmWarning = true
                    } else {
                        actions.setKernelPrewarm(false)
                    }
                },
            )
            CouiSettingsDivider(startIndent = CouiPageDefaults.rowPadding)
            CouiSettingsSwitchRow(
                title = stringResource(Res.string.settings_play_tunnel),
                checked = settings.playTunnel,
                onCheckedChange = actions.setPlayTunnel,
            )
            CouiSettingsDivider(startIndent = CouiPageDefaults.rowPadding)
            CouiSettingsSwitchRow(
                title = stringResource(Res.string.settings_play_prefer_aac),
                checked = settings.preferAac,
                onCheckedChange = actions.setPreferAac,
            )
            CouiSettingsDivider(startIndent = CouiPageDefaults.rowPadding)
            CouiSettingsSwitchRow(
                title = stringResource(Res.string.settings_music_page),
                subtitle = stringResource(Res.string.settings_music_page_subtitle),
                checked = musicAutoOpenPage,
                onCheckedChange = onMusicAutoOpenPageChange,
            )
            CouiSettingsDivider(startIndent = CouiPageDefaults.rowPadding)
            CouiSettingsSwitchRow(
                title = stringResource(Res.string.settings_play_pip),
                subtitle = stringResource(Res.string.settings_play_pip_subtitle),
                checked = settings.pictureInPicture,
                enabled = pipSupported,
                onCheckedChange = actions.setPictureInPicture,
            )
        }

        CouiSettingsGroup(title = stringResource(Res.string.settings_group_preload_cache)) {
            CouiSettingsSwitchRow(
                title = stringResource(Res.string.preload_next_episode),
                subtitle = stringResource(Res.string.preload_next_episode_subtitle),
                checked = settings.preloadNextEpisode,
                onCheckedChange = actions.setPreloadNextEpisode,
            )
            CouiSettingsDivider(startIndent = CouiPageDefaults.rowPadding)
            CouiSettingsSliderRow(
                title = stringResource(Res.string.preload_duration),
                value = sliderPreloadDuration.toFloat(),
                valueText = "${sliderPreloadDuration}s",
                valueRange = 20f..120f,
                steps = 9,
                onValueChange = { sliderPreloadDuration = ((it - 20) / 10).roundToInt() * 10 + 20 },
                onValueChangeFinished = {
                    if (sliderPreloadDuration != settings.preloadDuration) {
                        actions.setPreloadDuration(sliderPreloadDuration)
                    }
                },
            )
            CouiSettingsDivider(startIndent = CouiPageDefaults.rowPadding)
            CouiSettingsSwitchRow(
                title = stringResource(Res.string.preload_play_cache),
                subtitle = stringResource(Res.string.preload_play_cache_subtitle),
                checked = settings.playCache,
                onCheckedChange = actions.setPlayCache,
            )
            CouiSettingsDivider(startIndent = CouiPageDefaults.rowPadding)
            CouiSettingsSliderRow(
                title = stringResource(Res.string.preload_cache_size),
                value = sliderCacheSize.toFloat(),
                valueText = cacheSizeText,
                valueRange = 128f..4096f,
                steps = 30,
                onValueChange = { sliderCacheSize = ((it - 128) / 128).roundToInt() * 128 + 128 },
                onValueChangeFinished = {
                    if (sliderCacheSize != settings.exoCacheSizeMb) {
                        actions.setExoCacheSizeMb(sliderCacheSize)
                    }
                },
            )
        }
    }

    CouiConfirmDialog(
        visible = showPrewarmWarning,
        title = stringResource(Res.string.dialog_kernel_prewarm_title),
        message = stringResource(Res.string.dialog_kernel_prewarm_message),
        confirmText = stringResource(Res.string.dialog_kernel_prewarm_confirm),
        dismissText = stringResource(Res.string.dialog_kernel_prewarm_cancel),
        onConfirm = {
            actions.setKernelPrewarm(true)
            showPrewarmWarning = false
        },
        onDismiss = { showPrewarmWarning = false },
    )
}
