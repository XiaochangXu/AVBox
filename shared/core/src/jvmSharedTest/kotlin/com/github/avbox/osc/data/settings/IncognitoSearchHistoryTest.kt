package com.github.avbox.osc.data.settings

import com.github.avbox.osc.util.HistoryHelper
import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.KVKeys
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class IncognitoSearchHistoryTest {

    private lateinit var store: InMemoryKeyValueStore

    @Before
    fun setUp() {
        store = InMemoryKeyValueStore()
        KV.install(store)
        UiSettingsStore.reloadForTest()
    }

    @Test
    fun incognitoSkipsSearchHistoryWrite() {
        UiSettingsStore.setIncognito(true)
        store.writes.clear()

        HistoryHelper.setSearchHistory("probe", UiSettingsStore.current.incognito)

        assertTrue(store.writes.none { it == KVKeys.SEARCH_HISTORY })
    }

    @Test
    fun visibleModeWritesSearchHistory() {
        UiSettingsStore.setIncognito(false)
        store.writes.clear()

        HistoryHelper.setSearchHistory("probe", UiSettingsStore.current.incognito)

        assertTrue(store.writes.contains(KVKeys.SEARCH_HISTORY))
    }
}
