package com.github.avbox.osc.ui.page

import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import com.github.avbox.osc.ui.DetailPlayEntryMode
import com.github.avbox.osc.ui.components.CouiSettingsDivider
import com.github.avbox.osc.ui.components.CouiSettingsGroup
import com.github.avbox.osc.ui.components.CouiSettingsOptionMenuRow
import com.github.avbox.osc.ui.components.CouiSettingsRow
import com.github.avbox.osc.ui.components.CouiSettingsSliderRow
import com.github.avbox.osc.ui.components.CouiSettingsSwitchRow
import com.github.avbox.osc.ui.components.couiSettingsPageColors
import com.github.avbox.osc.ui.platform.platformSmallestWidthDp
import com.github.avbox.osc.ui.platform.screenOrientationLandscape
import com.github.avbox.osc.ui.settings.DanmuSettingsActions
import com.github.avbox.osc.ui.settings.DanmuSettingsUi
import com.github.avbox.osc.ui.settings.PlaybackSettingsActions
import com.github.avbox.osc.ui.settings.PlaybackSettingsUi
import com.github.avbox.osc.ui.settings.SearchSettingsUi
import com.github.avbox.osc.ui.settings.UiSettingsActions
import com.github.avbox.osc.ui.settings.UiSettingsUi
import com.github.avbox.shared.ui.resources.*
import com.itos.coui.dialog.CouiDialogAction
import com.itos.coui.dialog.InputDialog
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.theme.CouiTheme
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.stringResource

@Composable
fun CouiPreferenceSettingsScreen(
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
) {
    val dark = CouiTheme.isDark
    var sliderSpeed by remember(ui.longPressSpeed) { mutableIntStateOf(ui.longPressSpeed) }
    var sliderBuffer by remember(playback.bufferTimes) { mutableIntStateOf(playback.bufferTimes) }
    var sliderThreads by remember(search.searchThreads) { mutableIntStateOf(search.searchThreads) }
    var danmuApiVisible by rememberSaveable { mutableStateOf(false) }
    val danmuState = rememberTextFieldState()
    val detailPlayAvailable = platformSmallestWidthDp() < 600 && !screenOrientationLandscape()
    val columnsOptions = listOf(
        stringResource(Res.string.settings_collect_columns_three),
        stringResource(Res.string.settings_collect_columns_two),
    )
    val columnsIndex = if (ui.collectColumns == 3) 0 else 1
    val inlineSelected = ui.detailPlayEntryMode == DetailPlayEntryMode.Inline
    val detailPlayOptions = listOf(
        stringResource(Res.string.settings_detail_play_fullscreen),
        stringResource(Res.string.settings_detail_play_inline),
    )

    CouiSettingsScaffold(
        title = stringResource(Res.string.settings_preference_title),
        onNavigateBack = onNavigateBack,
    ) {
        CouiSettingsGroup(title = stringResource(Res.string.settings_group_language_layout)) {
            CouiPreferenceLanguageRow()
            CouiSettingsDivider(startIndent = CouiPageDefaults.rowPadding)
            CouiSettingsOptionMenuRow(
                title = stringResource(Res.string.settings_collect_columns),
                valueText = columnsOptions[columnsIndex],
                options = columnsOptions,
                selectedIndex = columnsIndex,
                onSelect = { index -> uiActions.setCollectColumns(if (index == 0) 3 else 2) },
            )
            if (detailPlayAvailable) {
                CouiSettingsDivider(startIndent = CouiPageDefaults.rowPadding)
                CouiSettingsOptionMenuRow(
                    title = stringResource(Res.string.settings_detail_play),
                    valueText = detailPlayOptions[if (inlineSelected) 1 else 0],
                    options = detailPlayOptions,
                    selectedIndex = if (inlineSelected) 1 else 0,
                    onSelect = { index ->
                        uiActions.setDetailPlayEntryMode(
                            if (index == 1) DetailPlayEntryMode.Inline else DetailPlayEntryMode.Fullscreen,
                        )
                    },
                )
            }
        }

        CouiSettingsGroup(title = stringResource(Res.string.settings_group_privacy)) {
            CouiSettingsSwitchRow(
                title = stringResource(Res.string.settings_history_merge),
                checked = search.historyMerge,
                onCheckedChange = onHistoryMergeChange,
            )
            CouiSettingsDivider(startIndent = CouiPageDefaults.rowPadding)
            CouiSettingsSwitchRow(
                title = stringResource(Res.string.settings_incognito),
                checked = ui.incognito,
                onCheckedChange = uiActions.setIncognito,
            )
            CouiSettingsDivider(startIndent = CouiPageDefaults.rowPadding)
            CouiSettingsSwitchRow(
                title = stringResource(Res.string.settings_hide_status_bar),
                subtitle = stringResource(Res.string.settings_hide_status_bar_subtitle),
                checked = ui.hideStatusBar,
                onCheckedChange = uiActions.setHideStatusBar,
            )
            CouiSettingsDivider(startIndent = CouiPageDefaults.rowPadding)
            CouiSettingsSwitchRow(
                title = stringResource(Res.string.settings_nav_live_hidden),
                checked = ui.navLiveHidden,
                onCheckedChange = uiActions.setNavLiveHidden,
            )
            CouiSettingsDivider(startIndent = CouiPageDefaults.rowPadding)
            CouiSettingsSwitchRow(
                title = stringResource(Res.string.settings_gesture_disable),
                subtitle = stringResource(Res.string.settings_gesture_disable_subtitle),
                checked = ui.gestureControlDisabled,
                onCheckedChange = uiActions.setGestureControlDisabled,
            )
            CouiSettingsDivider(startIndent = CouiPageDefaults.rowPadding)
            CouiSettingsSwitchRow(
                title = stringResource(Res.string.settings_nav_animation_disable),
                checked = ui.navAnimationDisabled,
                onCheckedChange = uiActions.setNavAnimationDisabled,
            )
        }

        CouiSettingsGroup(title = stringResource(Res.string.settings_group_danmaku)) {
            CouiSettingsSwitchRow(
                title = stringResource(Res.string.settings_danmu_switch),
                checked = danmu.open,
                onCheckedChange = danmuActions.setOpen,
            )
            CouiSettingsDivider(startIndent = CouiPageDefaults.rowPadding)
            CouiSettingsRow(
                title = stringResource(Res.string.settings_danmu_api),
                valueText = stringResource(
                    if (danmu.api.isEmpty()) Res.string.common_not_set else Res.string.common_set,
                ),
                showChevron = true,
                onClick = {
                    danmuState.edit {
                        replace(0, length, danmu.api)
                        selection = TextRange(danmu.api.length)
                    }
                    danmuApiVisible = true
                },
            )
        }

        CouiSettingsGroup(title = stringResource(Res.string.settings_group_play_search)) {
            CouiSettingsSwitchRow(
                title = stringResource(Res.string.settings_auto_switch_line),
                checked = playback.autoSwitchLine,
                onCheckedChange = playbackActions.setAutoSwitchLine,
            )
            CouiSettingsDivider(startIndent = CouiPageDefaults.rowPadding)
            CouiSettingsSliderRow(
                title = stringResource(Res.string.settings_long_press_speed),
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
            CouiSettingsDivider(startIndent = CouiPageDefaults.rowPadding)
            CouiSettingsSliderRow(
                title = stringResource(Res.string.settings_buffer_time),
                value = sliderBuffer.toFloat(),
                valueText = "${sliderBuffer}x",
                valueRange = 1f..10f,
                steps = 8,
                onValueChange = { sliderBuffer = (it - 1).roundToInt() + 1 },
                onValueChangeFinished = {
                    if (sliderBuffer != playback.bufferTimes) {
                        playbackActions.setBufferTimes(sliderBuffer)
                    }
                },
            )
            CouiSettingsDivider(startIndent = CouiPageDefaults.rowPadding)
            CouiSettingsSliderRow(
                title = stringResource(Res.string.settings_search_threads),
                value = sliderThreads.toFloat(),
                valueText = sliderThreads.toString(),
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

    val dialogPresentation = rememberCouiDialogPresentation(dark)
    InputDialog(
        state = danmuState,
        visible = danmuApiVisible,
        onDismissRequest = { danmuApiVisible = false },
        dark = dark,
        title = stringResource(Res.string.settings_danmu_api),
        placeholder = stringResource(Res.string.dialog_api_url_hint),
        clearContentDescription = stringResource(Res.string.common_clear),
        confirmAction = couiPrimaryDialogAction(
            text = stringResource(Res.string.common_confirm),
            accent = couiSettingsPageColors(dark).accent,
            onClick = {
                danmuActions.setApi(danmuState.text.trim().toString())
                danmuApiVisible = false
            },
        ),
        dismissAction = CouiDialogAction(
            text = stringResource(Res.string.common_cancel),
            onClick = { danmuApiVisible = false },
        ),
        material = dialogPresentation.material,
        backdrop = dialogPresentation.backdrop,
    )
}
