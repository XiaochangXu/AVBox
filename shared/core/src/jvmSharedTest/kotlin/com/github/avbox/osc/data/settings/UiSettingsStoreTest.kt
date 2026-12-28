package com.github.avbox.osc.data.settings

import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.KVKeys
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class UiSettingsStoreTest {

    @Before
    fun setUp() {
        KV.install(InMemoryKeyValueStore())
        UiSettingsStore.reloadForTest()
    }

    @Test
    fun defaultsComeFromEmptyStorage() {
        val current = UiSettingsStore.current
        assertFalse(current.navAnimationDisabled)
        assertFalse(current.navLiveHidden)
        assertFalse(current.defaultLoadLive)
        assertEquals(3, current.collectColumns)
        assertFalse(current.hideStatusBar)
        assertFalse(current.gestureControlDisabled)
        assertFalse(current.incognito)
        assertEquals(KVKeys.LONG_PRESS_SPEED_DEFAULT, current.longPressSpeed)
        assertTrue(current.musicAutoOpenPage)
        assertEquals(0, current.detailPlayEntryMode)
        assertEquals(0, current.dohIndex)
    }

    @Test
    fun settersPersistAndPublishSnapshot() {
        UiSettingsStore.setNavAnimationDisabled(true)
        UiSettingsStore.setNavLiveHidden(true)
        UiSettingsStore.setDefaultLoadLive(true)
        UiSettingsStore.setCollectColumns(2)
        UiSettingsStore.setHideStatusBar(true)
        UiSettingsStore.setGestureControlDisabled(true)
        UiSettingsStore.setIncognito(true)
        UiSettingsStore.setLongPressSpeed(7)
        UiSettingsStore.setMusicAutoOpenPage(false)
        UiSettingsStore.setDetailPlayEntryMode(1)
        UiSettingsStore.setDohIndex(4)

        assertTrue(KV.get(KVKeys.NAV_ANIMATION_DISABLED, false))
        assertTrue(KV.get(KVKeys.NAV_LIVE_HIDDEN, false))
        assertTrue(KV.get(KVKeys.DEFAULT_LOAD_LIVE, false))
        assertEquals(2, KV.get(KVKeys.COLLECT_COLUMNS, 0))
        assertTrue(KV.get(KVKeys.HIDE_STATUS_BAR, false))
        assertTrue(KV.get(KVKeys.GESTURE_CONTROL_DISABLED, false))
        assertTrue(KV.get(KVKeys.INCOGNITO, false))
        assertEquals(7, KV.get(KVKeys.LONG_PRESS_SPEED, 0))
        assertFalse(KV.get(KVKeys.MUSIC_AUTO_OPEN_PAGE, true))
        assertEquals(1, KV.get(KVKeys.DETAIL_PLAY_MODE, 0))
        assertEquals(4, KV.get(KVKeys.DOH_URL, 0))

        val current = UiSettingsStore.current
        assertEquals(2, current.collectColumns)
        assertEquals(7, current.longPressSpeed)
        assertFalse(current.musicAutoOpenPage)
        assertEquals(1, current.detailPlayEntryMode)
        assertEquals(4, current.dohIndex)
    }

    @Test
    fun detailPlayEntryModeRoundTripsThroughStorage() {
        UiSettingsStore.setDetailPlayEntryMode(1)
        UiSettingsStore.reloadForTest()
        assertEquals(1, UiSettingsStore.current.detailPlayEntryMode)

        UiSettingsStore.setDetailPlayEntryMode(0)
        UiSettingsStore.reloadForTest()
        assertEquals(0, UiSettingsStore.current.detailPlayEntryMode)
    }

    @Test
    fun dohIndexRoundTripsThroughStorage() {
        UiSettingsStore.setDohIndex(3)
        UiSettingsStore.reloadForTest()
        assertEquals(3, UiSettingsStore.current.dohIndex)
    }

}
