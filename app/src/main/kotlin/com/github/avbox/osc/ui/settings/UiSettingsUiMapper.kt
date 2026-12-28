package com.github.avbox.osc.ui.settings

import com.github.avbox.osc.data.settings.UiSettingsSnapshot
import com.github.avbox.osc.data.settings.UiSettingsStore
import com.github.avbox.osc.event.UiChange
import com.github.avbox.osc.event.UiEvents
import com.github.avbox.osc.ui.DetailPlayEntryMode

internal fun UiSettingsSnapshot.toUi(): UiSettingsUi = UiSettingsUi(
    navAnimationDisabled = navAnimationDisabled,
    navLiveHidden = navLiveHidden,
    defaultLoadLive = defaultLoadLive,
    collectColumns = collectColumns,
    hideStatusBar = hideStatusBar,
    gestureControlDisabled = gestureControlDisabled,
    incognito = incognito,
    longPressSpeed = longPressSpeed,
    musicAutoOpenPage = musicAutoOpenPage,
    detailPlayEntryMode = DetailPlayEntryMode.from(detailPlayEntryMode),
    dohIndex = dohIndex,
    landscapePoster = landscapePoster,
)

internal fun uiSettingsActions(): UiSettingsActions = UiSettingsActions(
    setNavAnimationDisabled = UiSettingsStore::setNavAnimationDisabled,
    setNavLiveHidden = UiSettingsStore::setNavLiveHidden,
    setDefaultLoadLive = UiSettingsStore::setDefaultLoadLive,
    setCollectColumns = UiSettingsStore::setCollectColumns,
    setHideStatusBar = UiSettingsStore::setHideStatusBar,
    setGestureControlDisabled = UiSettingsStore::setGestureControlDisabled,
    setIncognito = {
        UiSettingsStore.setIncognito(it)
        UiEvents.post(UiChange.HistoryChanged)
    },
    setLongPressSpeed = UiSettingsStore::setLongPressSpeed,
    setMusicAutoOpenPage = UiSettingsStore::setMusicAutoOpenPage,
    setDetailPlayEntryMode = { UiSettingsStore.setDetailPlayEntryMode(it.ordinal) },
    setDohIndex = UiSettingsStore::setDohIndex,
    setLandscapePoster = UiSettingsStore::setLandscapePoster,
)
