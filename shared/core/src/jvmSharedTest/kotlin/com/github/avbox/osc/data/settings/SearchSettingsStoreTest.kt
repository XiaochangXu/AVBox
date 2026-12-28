package com.github.avbox.osc.data.settings

import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.KVKeys
import com.github.avbox.osc.util.SearchLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SearchSettingsStoreTest {

    private lateinit var storage: InMemoryKeyValueStore

    @Before
    fun setUp() {
        storage = InMemoryKeyValueStore()
        KV.install(storage)
        SearchSettingsStore.reloadForTest()
    }

    @Test
    fun defaultsComeFromEmptyStorage() {
        val current = SearchSettingsStore.current
        assertEquals(KVKeys.SEARCH_THREADS_DEFAULT, current.searchThreads)
        assertEquals(0, current.historyNumIndex)
        assertFalse(current.historyMerge)
        assertFalse(current.exactMatch)
        assertEquals(SearchLayout.Vertical, current.resultLayout)
        assertTrue(current.sourcesForSearch.isEmpty())
        assertEquals("", current.emptySources)
    }

    @Test
    fun setterPersistsAndPublishesSnapshot() {
        SearchSettingsStore.setSearchThreads(48)
        SearchSettingsStore.setHistoryNumIndex(2)
        SearchSettingsStore.setHistoryMerge(true)
        SearchSettingsStore.setExactMatch(true)
        assertEquals(48, KV.get(KVKeys.SEARCH_THREADS, 0))
        assertEquals(2, KV.get(KVKeys.HISTORY_NUM, 0))
        assertTrue(KV.get(KVKeys.HISTORY_MERGE, false))
        assertTrue(KV.get(KVKeys.SEARCH_EXACT_MATCH, false))
        assertEquals(48, SearchSettingsStore.current.searchThreads)
        assertEquals(2, SearchSettingsStore.current.historyNumIndex)
    }

    @Test
    fun resultLayoutRoundTripsThroughStorage() {
        SearchSettingsStore.setResultLayout(SearchLayout.Horizontal)
        assertEquals("horizontal", KV.get(KVKeys.SEARCH_RESULT_LAYOUT, ""))
        SearchSettingsStore.reloadForTest()
        assertEquals(SearchLayout.Horizontal, SearchSettingsStore.current.resultLayout)

        SearchSettingsStore.setResultLayout(SearchLayout.Vertical)
        assertEquals("vertical", KV.get(KVKeys.SEARCH_RESULT_LAYOUT, ""))
        SearchSettingsStore.reloadForTest()
        assertEquals(SearchLayout.Vertical, SearchSettingsStore.current.resultLayout)
    }

    @Test
    fun unknownApiHasNoSelection() {
        assertNull(SearchSettingsStore.currentSelection("api-a"))
        assertFalse(SearchSettingsStore.isSourcesEmpty("api-a"))
        assertNull(SearchSettingsStore.currentSelection(""))
    }

    @Test
    fun selectAllRemovesEntryAndEmptyMarker() {
        SearchSettingsStore.putSourcesForSearch("api-a", setOf("s1"), setOf("s1", "s2"))
        assertEquals(setOf("s1"), SearchSettingsStore.currentSelection("api-a"))

        SearchSettingsStore.putSourcesForSearch("api-a", setOf("s1", "s2"), setOf("s1", "s2"))
        assertNull(SearchSettingsStore.currentSelection("api-a"))
        assertFalse(KV.contains(KVKeys.SOURCES_FOR_SEARCH))
        assertFalse(KV.contains(KVKeys.SEARCH_SOURCES_EMPTY))
    }

    @Test
    fun selectNoneMarksApiEmpty() {
        SearchSettingsStore.putSourcesForSearch("api-a", emptySet(), setOf("s1", "s2"))
        assertEquals(emptySet<String>(), SearchSettingsStore.currentSelection("api-a"))
        assertTrue(SearchSettingsStore.isSourcesEmpty("api-a"))
        assertFalse(KV.contains(KVKeys.SOURCES_FOR_SEARCH))
        assertTrue(KV.contains(KVKeys.SEARCH_SOURCES_EMPTY))
    }

    @Test
    fun partialSelectionOnlyAffectsCurrentApi() {
        SearchSettingsStore.putSourcesForSearch("api-a", setOf("s1"), setOf("s1", "s2"))
        SearchSettingsStore.putSourcesForSearch("api-b", setOf("s2"), setOf("s2", "s3"))
        assertEquals(setOf("s1"), SearchSettingsStore.currentSelection("api-a"))
        assertEquals(setOf("s2"), SearchSettingsStore.currentSelection("api-b"))

        SearchSettingsStore.putSourcesForSearch("api-a", setOf("s2"), setOf("s1", "s2"))
        assertEquals(setOf("s2"), SearchSettingsStore.currentSelection("api-a"))
        assertEquals(setOf("s2"), SearchSettingsStore.currentSelection("api-b"))
    }

    @Test
    fun restoringSelectionClearsEmptyMarker() {
        SearchSettingsStore.putSourcesForSearch("api-a", emptySet(), setOf("s1"))
        assertTrue(SearchSettingsStore.isSourcesEmpty("api-a"))

        SearchSettingsStore.putSourcesForSearch("api-a", setOf("s1"), setOf("s1"))
        assertFalse(SearchSettingsStore.isSourcesEmpty("api-a"))
        assertFalse(KV.contains(KVKeys.SEARCH_SOURCES_EMPTY))
    }

    @Test
    fun blankApiIsIgnored() {
        SearchSettingsStore.putSourcesForSearch("", setOf("s1"), setOf("s1", "s2"))
        assertNull(SearchSettingsStore.currentSelection(""))
        assertTrue(SearchSettingsStore.current.sourcesForSearch.isEmpty())
        assertEquals(0, storage.writes.count { it == KVKeys.SOURCES_FOR_SEARCH })
    }
}
