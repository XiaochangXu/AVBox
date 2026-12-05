package com.github.avbox.osc.data.settings

import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.KVKeys
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class MusicSettingsStoreTest {

    private lateinit var store: InMemoryKeyValueStore

    @Before
    fun setUp() {
        store = InMemoryKeyValueStore()
        KV.install(store)
        MusicSettingsStore.reloadForTest()
    }

    @Test
    fun emptyStorageFallsBackToEmptyMode() {
        assertEquals("", MusicSettingsStore.current.playMode)
    }

    @Test
    fun setPlayModePersistsAndPublishes() {
        MusicSettingsStore.setPlayMode("SINGLE")

        assertEquals("SINGLE", KV.get(KVKeys.MUSIC_PLAY_MODE, ""))
        assertEquals("SINGLE", MusicSettingsStore.current.playMode)
        assertEquals(listOf(KVKeys.MUSIC_PLAY_MODE), store.writes)
    }

}
