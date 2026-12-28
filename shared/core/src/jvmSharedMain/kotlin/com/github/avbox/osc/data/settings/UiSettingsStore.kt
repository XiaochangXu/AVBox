package com.github.avbox.osc.data.settings

import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.KVKeys
import kotlinx.coroutines.flow.StateFlow

data class UiSettingsSnapshot(
    val navAnimationDisabled: Boolean = false,
    val navLiveHidden: Boolean = false,
    val defaultLoadLive: Boolean = false,
    val collectColumns: Int = 3,
    val hideStatusBar: Boolean = false,
    val gestureControlDisabled: Boolean = false,
    val incognito: Boolean = false,
    val longPressSpeed: Int = KVKeys.LONG_PRESS_SPEED_DEFAULT,
    val musicAutoOpenPage: Boolean = true,
    val detailPlayEntryMode: Int = 0,
    val dohIndex: Int = 0,
    val landscapePoster: Boolean = false,
)

object UiSettingsStore {

    private val slot = SettingsSlot(load())

    val state: StateFlow<UiSettingsSnapshot> = slot.state

    val current: UiSettingsSnapshot
        get() = slot.current

    fun setNavAnimationDisabled(value: Boolean) =
        slot.set(
            persist = { KV.put(KVKeys.NAV_ANIMATION_DISABLED, it.navAnimationDisabled) },
            transform = { it.copy(navAnimationDisabled = value) },
        )

    fun setNavLiveHidden(value: Boolean) =
        slot.set(
            persist = { KV.put(KVKeys.NAV_LIVE_HIDDEN, it.navLiveHidden) },
            transform = { it.copy(navLiveHidden = value) },
        )

    fun setDefaultLoadLive(value: Boolean) =
        slot.set(
            persist = { KV.put(KVKeys.DEFAULT_LOAD_LIVE, it.defaultLoadLive) },
            transform = { it.copy(defaultLoadLive = value) },
        )

    fun setCollectColumns(value: Int) =
        slot.set(
            persist = { KV.put(KVKeys.COLLECT_COLUMNS, it.collectColumns) },
            transform = { it.copy(collectColumns = value) },
        )

    fun setHideStatusBar(value: Boolean) =
        slot.set(
            persist = { KV.put(KVKeys.HIDE_STATUS_BAR, it.hideStatusBar) },
            transform = { it.copy(hideStatusBar = value) },
        )

    fun setGestureControlDisabled(value: Boolean) =
        slot.set(
            persist = { KV.put(KVKeys.GESTURE_CONTROL_DISABLED, it.gestureControlDisabled) },
            transform = { it.copy(gestureControlDisabled = value) },
        )

    fun setIncognito(value: Boolean) =
        slot.set(
            persist = { KV.put(KVKeys.INCOGNITO, it.incognito) },
            transform = { it.copy(incognito = value) },
        )

    fun setLongPressSpeed(value: Int) =
        slot.set(
            persist = { KV.put(KVKeys.LONG_PRESS_SPEED, it.longPressSpeed) },
            transform = { it.copy(longPressSpeed = value) },
        )

    fun setMusicAutoOpenPage(value: Boolean) =
        slot.set(
            persist = { KV.put(KVKeys.MUSIC_AUTO_OPEN_PAGE, it.musicAutoOpenPage) },
            transform = { it.copy(musicAutoOpenPage = value) },
        )

    fun setDetailPlayEntryMode(value: Int) =
        slot.set(
            persist = { KV.put(KVKeys.DETAIL_PLAY_MODE, it.detailPlayEntryMode) },
            transform = { it.copy(detailPlayEntryMode = value) },
        )

    fun setDohIndex(value: Int) =
        slot.set(
            persist = { KV.put(KVKeys.DOH_URL, it.dohIndex) },
            transform = { it.copy(dohIndex = value) },
        )

    fun setLandscapePoster(value: Boolean) =
        slot.set(
            persist = { KV.put(KVKeys.LANDSCAPE_POSTER, it.landscapePoster) },
            transform = { it.copy(landscapePoster = value) },
        )

    internal fun reloadForTest() = slot.reload { load() }

    private fun load(): UiSettingsSnapshot = UiSettingsSnapshot(
        navAnimationDisabled = KV.get(KVKeys.NAV_ANIMATION_DISABLED, false),
        navLiveHidden = KV.get(KVKeys.NAV_LIVE_HIDDEN, false),
        defaultLoadLive = KV.get(KVKeys.DEFAULT_LOAD_LIVE, false),
        collectColumns = KV.get(KVKeys.COLLECT_COLUMNS, 3),
        hideStatusBar = KV.get(KVKeys.HIDE_STATUS_BAR, false),
        gestureControlDisabled = KV.get(KVKeys.GESTURE_CONTROL_DISABLED, false),
        incognito = KV.get(KVKeys.INCOGNITO, false),
        longPressSpeed = KV.get(KVKeys.LONG_PRESS_SPEED, KVKeys.LONG_PRESS_SPEED_DEFAULT),
        musicAutoOpenPage = KV.get(KVKeys.MUSIC_AUTO_OPEN_PAGE, true),
        detailPlayEntryMode = KV.get(KVKeys.DETAIL_PLAY_MODE, 0),
        dohIndex = KV.get(KVKeys.DOH_URL, 0),
        landscapePoster = KV.get(KVKeys.LANDSCAPE_POSTER, false),
    )
}
