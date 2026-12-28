package com.github.avbox.osc.ui.settings

import com.github.avbox.osc.data.settings.SubtitleSettingsSnapshot
import com.github.avbox.osc.data.settings.SubtitleSettingsStore

internal fun SubtitleSettingsSnapshot.toUi(): SubtitleSettingsUi = SubtitleSettingsUi(
    textStyle = textStyle,
    textSize = textSize,
    timeDelay = timeDelay,
    exoScale = exoScale,
    exoPosition = exoPosition,
)

internal fun subtitleSettingsActions(): SubtitleSettingsActions = SubtitleSettingsActions(
    setTextStyle = SubtitleSettingsStore::setTextStyle,
    setTextSize = SubtitleSettingsStore::setTextSize,
    setTimeDelay = SubtitleSettingsStore::setTimeDelay,
    setExoScale = SubtitleSettingsStore::setExoScale,
    setExoPosition = SubtitleSettingsStore::setExoPosition,
)
