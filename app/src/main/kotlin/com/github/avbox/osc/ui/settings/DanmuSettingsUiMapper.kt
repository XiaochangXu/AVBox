package com.github.avbox.osc.ui.settings

import com.github.avbox.osc.data.settings.DanmuSettingsSnapshot
import com.github.avbox.osc.data.settings.DanmuSettingsStore

internal fun DanmuSettingsSnapshot.toUi(): DanmuSettingsUi = DanmuSettingsUi(
    open = open,
    maxLine = maxLine,
    speed = speed,
    alpha = alpha,
    sizeScale = sizeScale,
    randomColor = randomColor,
    api = api,
)

internal fun danmuSettingsActions(): DanmuSettingsActions = DanmuSettingsActions(
    setOpen = DanmuSettingsStore::setOpen,
    setMaxLine = DanmuSettingsStore::setMaxLine,
    setSpeed = DanmuSettingsStore::setSpeed,
    setAlpha = DanmuSettingsStore::setAlpha,
    setSizeScale = DanmuSettingsStore::setSizeScale,
    setRandomColor = DanmuSettingsStore::setRandomColor,
    setApi = DanmuSettingsStore::setApi,
)
