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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.github.avbox.osc.ui.DetailPlayEntryMode
import com.github.avbox.osc.ui.platform.platformSmallestWidthDp
import com.github.avbox.osc.ui.platform.screenOrientationLandscape
import com.github.avbox.osc.ui.components.AppTopBarScaffold
import com.github.avbox.osc.ui.components.SettingsCard
import com.github.avbox.osc.ui.components.SettingsCardPosition
import com.github.avbox.osc.ui.components.SettingsGroup
import com.github.avbox.osc.ui.components.SettingsOptionMenuRow
import com.github.avbox.osc.ui.components.SettingsRow
import com.github.avbox.osc.ui.components.SettingsSliderRow
import com.github.avbox.osc.ui.components.SettingsSwitchRow
import com.github.avbox.osc.ui.components.TopBarActionBox
import com.github.avbox.osc.ui.settings.DanmuSettingsActions
import com.github.avbox.osc.ui.settings.DanmuSettingsUi
import com.github.avbox.osc.ui.settings.PlaybackSettingsActions
import com.github.avbox.osc.ui.settings.PlaybackSettingsUi
import com.github.avbox.osc.ui.settings.SearchSettingsUi
import com.github.avbox.osc.ui.settings.UiSettingsActions
import com.github.avbox.osc.ui.settings.UiSettingsUi
import com.github.avbox.shared.ui.resources.*
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.stringResource

@Composable
fun PreferenceSettingsScreen(
    ui: UiSettingsUi,
    uiActions: UiSettingsActions,
    search: SearchSettingsUi,
    danmu: DanmuSettingsUi,
    danmuActions: DanmuSettingsActions,
    playback: PlaybackSettingsUi,
    playbackActions: PlaybackSettingsActions,
    onSearchThreadsChange: (Int) -> Unit,
    onHistoryMergeChange: (Boolean) -> Unit,
    onNavigateBack: () -> Unit,
    languageRow: @Composable () -> Unit = {},
) {
    val playbackConfig = playback
    val danmuConfig = danmu
    var sliderSpeed by remember(ui.longPressSpeed) { mutableStateOf(ui.longPressSpeed) }
    var sliderBuffer by remember(playbackConfig.bufferTimes) { mutableStateOf(playbackConfig.bufferTimes) }
    var sliderThreads by remember(search.searchThreads) { mutableStateOf(search.searchThreads) }
    var danmuApiDialog by remember { mutableStateOf(false) }
    val detailPlayAvailable = platformSmallestWidthDp() < 600 && !screenOrientationLandscape()

    val listState = rememberScrollState()
    AppTopBarScaffold(
        titleContent = {
            Text(
                text = stringResource(Res.string.settings_preference_title),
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

            SettingsGroup(title = stringResource(Res.string.settings_group_language_layout)) {
                SettingsCard(SettingsCardPosition.FIRST) {
                    languageRow()
                }
                SettingsCard(
                    if (detailPlayAvailable) SettingsCardPosition.MIDDLE else SettingsCardPosition.LAST,
                ) {
                    CollectColumnsRow(
                        columns = ui.collectColumns,
                        onSelect = uiActions.setCollectColumns,
                    )
                }
                if (detailPlayAvailable) {
                    SettingsCard(SettingsCardPosition.LAST) {
                        val inlineSelected = ui.detailPlayEntryMode == DetailPlayEntryMode.Inline
                        SettingsOptionMenuRow(
                            title = stringResource(Res.string.settings_detail_play),
                            leadingIconRes = Res.drawable.ic_pref_detail_play,
                            valueText = stringResource(
                                if (inlineSelected) {
                                    Res.string.settings_detail_play_inline
                                } else {
                                    Res.string.settings_detail_play_fullscreen
                                },
                            ),
                            options = listOf(
                                stringResource(Res.string.settings_detail_play_fullscreen),
                                stringResource(Res.string.settings_detail_play_inline),
                            ),
                            selectedIndex = if (inlineSelected) 1 else 0,
                            onSelect = { index ->
                                uiActions.setDetailPlayEntryMode(
                                    if (index == 1) DetailPlayEntryMode.Inline else DetailPlayEntryMode.Fullscreen,
                                )
                            },
                        )
                    }
                }
            }

            Spacer(Modifier.height(28.dp))

            SettingsGroup(title = stringResource(Res.string.settings_group_privacy)) {
                SettingsCard(SettingsCardPosition.FIRST) {
                    SettingsSwitchRow(
                        title = stringResource(Res.string.settings_history_merge),
                        leadingIconRes = Res.drawable.ic_pref_history_merge,
                        checked = search.historyMerge,
                        onCheckedChange = onHistoryMergeChange,
                    )
                }
                SettingsCard(SettingsCardPosition.MIDDLE) {
                    SettingsSwitchRow(
                        title = stringResource(Res.string.settings_incognito),
                        leadingIconRes = Res.drawable.ic_pref_incognito,
                        checked = ui.incognito,
                        onCheckedChange = uiActions.setIncognito,
                    )
                }
                SettingsCard(SettingsCardPosition.MIDDLE) {
                    SettingsSwitchRow(
                        title = stringResource(Res.string.settings_hide_status_bar),
                        leadingIconRes = Res.drawable.ic_pref_hide_status_bar,
                        subtitle = stringResource(Res.string.settings_hide_status_bar_subtitle),
                        checked = ui.hideStatusBar,
                        onCheckedChange = uiActions.setHideStatusBar,
                    )
                }
                SettingsCard(SettingsCardPosition.MIDDLE) {
                    SettingsSwitchRow(
                        title = stringResource(Res.string.settings_gesture_disable),
                        leadingIconRes = Res.drawable.ic_pref_gesture,
                        subtitle = stringResource(Res.string.settings_gesture_disable_subtitle),
                        checked = ui.gestureControlDisabled,
                        onCheckedChange = uiActions.setGestureControlDisabled,
                    )
                }
                SettingsCard(SettingsCardPosition.MIDDLE) {
                    SettingsSwitchRow(
                        title = stringResource(Res.string.settings_nav_animation_disable),
                        leadingIconRes = Res.drawable.ic_pref_nav_animation,
                        checked = ui.navAnimationDisabled,
                        onCheckedChange = uiActions.setNavAnimationDisabled,
                    )
                }
                SettingsCard(SettingsCardPosition.LAST) {
                    SettingsSwitchRow(
                        title = stringResource(Res.string.settings_nav_live_hidden),
                        leadingIconRes = Res.drawable.ic_pref_nav_live_hidden,
                        checked = ui.navLiveHidden,
                        onCheckedChange = uiActions.setNavLiveHidden,
                    )
                }
            }

            Spacer(Modifier.height(28.dp))

            SettingsGroup(title = stringResource(Res.string.settings_group_play_search)) {
                SettingsCard(SettingsCardPosition.FIRST) {
                    SettingsSwitchRow(
                        title = stringResource(Res.string.settings_auto_switch_line),
                        leadingIconRes = Res.drawable.ic_pref_auto_switch_line,
                        checked = playbackConfig.autoSwitchLine,
                        onCheckedChange = playbackActions.setAutoSwitchLine,
                    )
                }
                SettingsCard(SettingsCardPosition.MIDDLE) {
                    SettingsSwitchRow(
                        title = stringResource(Res.string.settings_danmu_switch),
                        leadingIconRes = Res.drawable.ic_pref_danmu,
                        checked = danmuConfig.open,
                        onCheckedChange = danmuActions.setOpen,
                    )
                }
                SettingsCard(SettingsCardPosition.MIDDLE) {
                    SettingsRow(
                        title = stringResource(Res.string.settings_danmu_api),
                        leadingIconRes = Res.drawable.ic_pref_danmu_api,
                        valueText = stringResource(if (danmuConfig.api.isEmpty()) Res.string.common_not_set else Res.string.common_set),
                        onClick = { danmuApiDialog = true },
                    )
                }
                SettingsCard(SettingsCardPosition.MIDDLE) {
                    SettingsSliderRow(
                        title = stringResource(Res.string.settings_long_press_speed),
                        leadingIconRes = Res.drawable.ic_pref_long_press_speed,
                        value = sliderSpeed.toFloat(),
                        valueText = "${sliderSpeed}x",
                        valueRange = 2f..10f,
                        steps = 7,
                        onValueChange = { sliderSpeed = (it - 2).roundToInt() + 2 },
                        onValueChangeFinished = {
                            if (sliderSpeed != ui.longPressSpeed) {
                                uiActions.setLongPressSpeed(sliderSpeed)
                            }
                        },
                    )
                }
                SettingsCard(SettingsCardPosition.MIDDLE) {
                    SettingsSliderRow(
                        title = stringResource(Res.string.settings_buffer_time),
                        leadingIconRes = Res.drawable.ic_pref_buffer_time,
                        value = sliderBuffer.toFloat(),
                        valueText = "${sliderBuffer}x",
                        valueRange = 1f..10f,
                        steps = 8,
                        onValueChange = { sliderBuffer = (it - 1).roundToInt() + 1 },
                        onValueChangeFinished = {
                            if (sliderBuffer != playbackConfig.bufferTimes) {
                                playbackActions.setBufferTimes(sliderBuffer)
                            }
                        },
                    )
                }
                SettingsCard(SettingsCardPosition.LAST) {
                    SettingsSliderRow(
                        title = stringResource(Res.string.settings_search_threads),
                        leadingIconRes = Res.drawable.ic_pref_search_threads,
                        value = sliderThreads.toFloat(),
                        valueText = "$sliderThreads",
                        valueRange = 16f..64f,
                        steps = 2,
                        onValueChange = { sliderThreads = ((it - 16) / 16).roundToInt() * 16 + 16 },
                        onValueChangeFinished = {
                            if (sliderThreads != search.searchThreads) {
                                onSearchThreadsChange(sliderThreads)
                            }
                        },
                    )
                }
            }

            Spacer(Modifier.height(64.dp))
        }
    }

    if (danmuApiDialog) {
        TextEditDialog(
            title = stringResource(Res.string.settings_danmu_api),
            initialText = danmuConfig.api,
            onDismiss = { danmuApiDialog = false },
            onConfirm = { text ->
                danmuActions.setApi(text)
                danmuApiDialog = false
            },
        )
    }
}

@Composable
private fun CollectColumnsRow(columns: Int, onSelect: (Int) -> Unit) {
    val options = listOf(
        stringResource(Res.string.settings_collect_columns_three),
        stringResource(Res.string.settings_collect_columns_two),
    )
    val selectedIndex = if (columns == 3) 0 else 1
    SettingsOptionMenuRow(
        title = stringResource(Res.string.settings_collect_columns),
        leadingIconRes = Res.drawable.ic_pref_collect_columns,
        valueText = options[selectedIndex],
        options = options,
        selectedIndex = selectedIndex,
        onSelect = { idx -> onSelect(if (idx == 0) 3 else 2) },
    )
}
