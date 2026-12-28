package com.github.avbox.osc.data.settings

import com.github.avbox.osc.util.HomeLayout
import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.KVKeys
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class HomeSettingsStoreTest {

    private lateinit var store: InMemoryKeyValueStore

    @Before
    fun setUp() {
        store = InMemoryKeyValueStore()
        KV.install(store)
        HomeSettingsStore.reloadForTest()
    }

    @Test
    fun defaultLayoutFallsBackToViewport() {
        assertEquals(HomeLayout.Horizontal, HomeSettingsStore.current.layout)
    }

    @Test
    fun setLayoutPersistsStoredLiteralAndPublishes() {
        HomeSettingsStore.setLayout(HomeLayout.Vertical)

        assertEquals("vertical", KV.get(KVKeys.HOME_LAYOUT, ""))
        assertEquals(HomeLayout.Vertical, HomeSettingsStore.current.layout)
        assertEquals(listOf(KVKeys.HOME_LAYOUT), store.writes)

        HomeSettingsStore.setLayout(HomeLayout.Horizontal)

        assertEquals("horizontal", KV.get(KVKeys.HOME_LAYOUT, ""))
        assertEquals(HomeLayout.Horizontal, HomeSettingsStore.current.layout)
    }

    @Test
    fun storedLayoutRoundTripsThroughStorage() {
        KV.put(KVKeys.HOME_LAYOUT, "vertical")
        HomeSettingsStore.reloadForTest()

        assertEquals(HomeLayout.Vertical, HomeSettingsStore.current.layout)
    }

}
