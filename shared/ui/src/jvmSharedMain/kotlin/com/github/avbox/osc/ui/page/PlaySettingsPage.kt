package com.github.avbox.osc.ui.page

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.github.avbox.osc.player.core.PlayerScale
import com.github.avbox.osc.player.effect.anime4k.Anime4kTier
import com.github.avbox.osc.ui.components.AVBoxAlertDialog
import com.github.avbox.osc.ui.components.AppTopBarScaffold
import com.github.avbox.osc.ui.components.LocalSheetDismiss
import com.github.avbox.osc.ui.components.LocalSheetDismissThen
import com.github.avbox.osc.ui.components.SettingsCard
import com.github.avbox.osc.ui.components.SettingsCardPosition
import com.github.avbox.osc.ui.components.SettingsGroup
import com.github.avbox.osc.ui.components.SettingsOptionMenuRow
import com.github.avbox.osc.ui.components.SettingsSliderRow
import com.github.avbox.osc.ui.components.SettingsSwitchRow
import com.github.avbox.osc.ui.components.TopBarActionBox
import com.github.avbox.osc.ui.platform.PlaySettingsPort
import com.github.avbox.osc.ui.settings.PlaybackSettingsActions
import com.github.avbox.osc.ui.settings.PlaybackSettingsUi
import com.github.avbox.shared.ui.resources.*
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.stringResource

private const val DecodeHard = "硬解码" // i18n: keep
private const val DecodeSoft = "软解码" // i18n: keep

@Composable
fun PlaySettingsScreen(
    settings: PlaybackSettingsUi,
    actions: PlaybackSettingsActions,
    musicAutoOpenPage: Boolean,
    onMusicAutoOpenPageChange: (Boolean) -> Unit,
    onNavigateBack: () -> Unit,
) {
    val config = settings
    var showPrewarmWarning by remember { mutableStateOf(false) }
    var sliderPreloadDuration by remember(config.preloadDuration) { mutableStateOf(config.preloadDuration) }
    var sliderCacheSize by remember(config.exoCacheSizeMb) { mutableStateOf(config.exoCacheSizeMb) }

    val listState = rememberScrollState()
    AppTopBarScaffold(
        titleContent = {
            Text(
                text = stringResource(Res.string.settings_play),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        },
        navigationIcon = {
            TopBarActionBox(Res.drawable.ic_arrow_left, stringResource(Res.string.common_back), onClick = onNavigateBack)
        },
    ) { topPad, _ ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(listState)
                .padding(horizontal = 16.dp)
                .padding(bottom = 8.dp),
        ) {
            Spacer(Modifier.height(topPad + 8.dp))

            val playerTypes = PlaySettingsPort.playerTypes().sortedDescending()
            val currentPlayType = if (playerTypes.contains(config.playType)) config.playType else 2
            SettingsGroup(title = stringResource(Res.string.settings_group_play_picture)) {
                SettingsCard(SettingsCardPosition.FIRST) {
                    SettingsOptionMenuRow(
                        title = stringResource(Res.string.settings_play_kernel),
                        leadingIconRes = Res.drawable.ic_play_kernel,
                        valueText = PlaySettingsPort.playerName(currentPlayType),
                        options = playerTypes.map { PlaySettingsPort.playerName(it) },
                        selectedIndex = playerTypes.indexOf(currentPlayType).coerceAtLeast(0),
                        onSelect = { idx -> actions.setPlayType(playerTypes[idx]) },
                    )
                }
                SettingsCard(SettingsCardPosition.MIDDLE) {
                    SettingsOptionMenuRow(
                        title = stringResource(Res.string.settings_play_render),
                        leadingIconRes = Res.drawable.ic_play_render,
                        valueText = PlaySettingsPort.renderName(config.playRender),
                        options = listOf("SurfaceView", "TextureView"),
                        selectedIndex = 1 - config.playRender,
                        onSelect = { idx -> actions.setPlayRender(1 - idx) },
                    )
                }
                SettingsCard(SettingsCardPosition.MIDDLE) {
                    val scales = listOf(
                        PlayerScale.DEFAULT to stringResource(Res.string.common_default),
                        PlayerScale.RATIO_16_9 to "16:9",
                        PlayerScale.RATIO_4_3 to "4:3",
                        PlayerScale.MATCH_PARENT to stringResource(Res.string.player_scale_fill),
                        PlayerScale.ORIGINAL to stringResource(Res.string.player_scale_origin),
                        PlayerScale.CENTER_CROP to stringResource(Res.string.player_scale_crop),
                    )
                    SettingsOptionMenuRow(
                        title = stringResource(Res.string.settings_play_scale),
                        leadingIconRes = Res.drawable.ic_play_scale,
                        valueText = PlaySettingsPort.scaleName(config.playScale),
                        options = scales.map { it.second },
                        selectedIndex = scales.indexOfFirst { it.first == config.playScale },
                        onSelect = { idx -> actions.setPlayScale(scales[idx].first) },
                    )
                }
                SettingsCard(SettingsCardPosition.MIDDLE) {
                    val codec = config.exoDecode
                    val decodeLabels = listOf(
                        stringResource(Res.string.player_decode_hard),
                        stringResource(Res.string.player_decode_soft),
                    )
                    SettingsOptionMenuRow(
                        title = stringResource(Res.string.settings_play_decode),
                        leadingIconRes = Res.drawable.ic_play_decode,
                        valueText = when (codec) {
                            DecodeSoft -> decodeLabels[1]
                            DecodeHard -> decodeLabels[0]
                            else -> codec
                        },
                        enabled = currentPlayType == 2,
                        options = decodeLabels,
                        selectedIndex = if (codec == DecodeSoft) 1 else 0,
                        onSelect = { idx -> actions.setExoDecode(if (idx == 1) DecodeSoft else DecodeHard) },
                    )
                }
                SettingsCard(SettingsCardPosition.LAST) {
                    val tiers = Anime4kTier.entries
                    val labels = tiers.map { stringResource(it.labelRes) }
                    val selected = tiers.indexOfFirst { it.name == config.anime4kTier }.coerceAtLeast(0)
                    SettingsOptionMenuRow(
                        title = stringResource(Res.string.settings_play_anime4k),
                        leadingIconRes = Res.drawable.ic_play_anime4k,
                        valueText = labels[selected],
                        enabled = currentPlayType == 2,
                        options = labels,
                        selectedIndex = selected,
                        onSelect = { idx -> actions.setAnime4kTier(tiers[idx].name) },
                    )
                }
            }

            Spacer(Modifier.height(28.dp))

            SettingsGroup(title = stringResource(Res.string.settings_group_play_behavior)) {
                SettingsCard(SettingsCardPosition.FIRST) {
                    SettingsSwitchRow(
                        title = stringResource(Res.string.settings_play_kernel_prewarm),
                        leadingIconRes = Res.drawable.ic_play_prewarm,
                        subtitle = stringResource(Res.string.settings_play_kernel_prewarm_subtitle),
                        checked = config.kernelPrewarm,
                        onCheckedChange = { checked ->
                            if (checked) {
                                showPrewarmWarning = true
                            } else {
                                actions.setKernelPrewarm(false)
                            }
                        },
                    )
                }
                SettingsCard(SettingsCardPosition.MIDDLE) {
                    SettingsSwitchRow(
                        title = stringResource(Res.string.settings_play_tunnel),
                        leadingIconRes = Res.drawable.ic_play_tunnel,
                        checked = config.playTunnel,
                        onCheckedChange = actions.setPlayTunnel,
                    )
                }
                SettingsCard(SettingsCardPosition.MIDDLE) {
                    SettingsSwitchRow(
                        title = stringResource(Res.string.settings_play_prefer_aac),
                        leadingIconRes = Res.drawable.ic_play_aac,
                        checked = config.preferAac,
                        onCheckedChange = actions.setPreferAac,
                    )
                }
                SettingsCard(SettingsCardPosition.LAST) {
                    SettingsSwitchRow(
                        title = stringResource(Res.string.settings_music_page),
                        leadingIconRes = Res.drawable.ic_music_page,
                        subtitle = stringResource(Res.string.settings_music_page_subtitle),
                        checked = musicAutoOpenPage,
                        onCheckedChange = onMusicAutoOpenPageChange,
                    )
                }
            }

            Spacer(Modifier.height(28.dp))

            SettingsGroup(title = stringResource(Res.string.settings_group_preload_cache)) {
                SettingsCard(SettingsCardPosition.FIRST) {
                    SettingsSwitchRow(
                        title = stringResource(Res.string.preload_next_episode),
                        leadingIconRes = Res.drawable.ic_preload_next,
                        subtitle = stringResource(Res.string.preload_next_episode_subtitle),
                        checked = config.preloadNextEpisode,
                        onCheckedChange = actions.setPreloadNextEpisode,
                    )
                }
                SettingsCard(SettingsCardPosition.MIDDLE) {
                    SettingsSliderRow(
                        title = stringResource(Res.string.preload_duration),
                        leadingIconRes = Res.drawable.ic_preload_duration,
                        value = sliderPreloadDuration.toFloat(),
                        valueText = "${sliderPreloadDuration}s",
                        valueRange = 20f..120f,
                        steps = 9,
                        onValueChange = { sliderPreloadDuration = ((it - 20) / 10).roundToInt() * 10 + 20 },
                        onValueChangeFinished = {
                            if (sliderPreloadDuration != config.preloadDuration) {
                                actions.setPreloadDuration(sliderPreloadDuration)
                            }
                        },
                    )
                }
                SettingsCard(SettingsCardPosition.MIDDLE) {
                    SettingsSwitchRow(
                        title = stringResource(Res.string.preload_play_cache),
                        leadingIconRes = Res.drawable.ic_play_cache,
                        subtitle = stringResource(Res.string.preload_play_cache_subtitle),
                        checked = config.playCache,
                        onCheckedChange = actions.setPlayCache,
                    )
                }
                SettingsCard(SettingsCardPosition.LAST) {
                    SettingsSliderRow(
                        title = stringResource(Res.string.preload_cache_size),
                        leadingIconRes = Res.drawable.ic_cache_size,
                        value = sliderCacheSize.toFloat(),
                        valueText = if (sliderCacheSize >= 1024) {
                            "%.3f".format(sliderCacheSize / 1024f).trimEnd('0').trimEnd('.') + "GB"
                        } else {
                            "${sliderCacheSize}MB"
                        },
                        valueRange = 128f..4096f,
                        steps = 30,
                        onValueChange = { sliderCacheSize = ((it - 128) / 128).roundToInt() * 128 + 128 },
                        onValueChangeFinished = {
                            if (sliderCacheSize != config.exoCacheSizeMb) {
                                actions.setExoCacheSizeMb(sliderCacheSize)
                            }
                        },
                    )
                }
            }

            Spacer(Modifier.height(64.dp))
        }
    }

    if (showPrewarmWarning) {
        AVBoxAlertDialog(
            onDismissRequest = { showPrewarmWarning = false },
            title = { Text(stringResource(Res.string.dialog_kernel_prewarm_title)) },
            text = { Text(stringResource(Res.string.dialog_kernel_prewarm_message)) },
            dismissButton = {
                val dismiss = LocalSheetDismiss.current
                TextButton(onClick = { dismiss() }) {
                    Text(stringResource(Res.string.dialog_kernel_prewarm_cancel))
                }
            },
            confirmButton = {
                val dismissThen = LocalSheetDismissThen.current
                TextButton(onClick = {
                    dismissThen {
                        actions.setKernelPrewarm(true)
                        showPrewarmWarning = false
                    }
                }) {
                    Text(stringResource(Res.string.dialog_kernel_prewarm_confirm))
                }
            },
        )
    }
}
