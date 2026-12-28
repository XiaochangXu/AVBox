package com.github.avbox.desktop

import com.github.avbox.osc.data.settings.DanmuSettingsSnapshot
import com.github.avbox.osc.data.settings.DanmuSettingsStore
import com.github.avbox.osc.ui.settings.DanmuSettingsActions
import com.github.avbox.osc.ui.settings.DanmuSettingsUi

internal fun DanmuSettingsSnapshot.toDesktopUi(): DanmuSettingsUi = DanmuSettingsUi(
    open = open,
    maxLine = maxLine,
    speed = speed,
    alpha = alpha,
    sizeScale = sizeScale,
    randomColor = randomColor,
    api = api,
)

internal fun desktopDanmuSettingsActions(): DanmuSettingsActions = DanmuSettingsActions(
    setOpen = DanmuSettingsStore::setOpen,
    setMaxLine = DanmuSettingsStore::setMaxLine,
    setSpeed = DanmuSettingsStore::setSpeed,
    setAlpha = DanmuSettingsStore::setAlpha,
    setSizeScale = DanmuSettingsStore::setSizeScale,
    setRandomColor = DanmuSettingsStore::setRandomColor,
    setApi = DanmuSettingsStore::setApi,
)
