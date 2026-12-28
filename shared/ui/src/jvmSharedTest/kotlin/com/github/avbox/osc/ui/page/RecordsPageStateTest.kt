package com.github.avbox.osc.ui.page

import com.github.avbox.osc.bean.VodInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordsPageStateTest {

    private fun historyItem(id: String) = VodInfo(id = id, sourceKey = "source")

    private fun collectItem(id: Int) = CollectRowModel(
        id = id,
        cid = null,
        vodId = "vod-$id",
        sourceKey = "source",
        name = "item-$id",
        pic = "",
    )

    @Test
    fun historyEditStateUsesHistoryFields() {
        val state = RecordsUiState(
            historyItems = listOf(historyItem("1")),
            historyEdit = true,
            historySelected = setOf("source|1"),
            collectEdit = false,
            collectSelected = setOf(1, 2),
        )
        val edit = recordsEditState(state, isHistory = true)
        assertTrue(edit.editing)
        assertTrue(edit.canEdit)
        assertEquals(1, edit.selectedCount)
    }

    @Test
    fun collectEditStateUsesCollectFields() {
        val state = RecordsUiState(
            collectItems = listOf(collectItem(1)),
            historyEdit = true,
            historySelected = setOf("source|1"),
            collectEdit = true,
            collectSelected = setOf(1, 2),
        )
        val edit = recordsEditState(state, isHistory = false)
        assertTrue(edit.editing)
        assertTrue(edit.canEdit)
        assertEquals(2, edit.selectedCount)
    }

    @Test
    fun historyIncognitoCannotEdit() {
        val state = RecordsUiState(
            historyItems = listOf(historyItem("1")),
            historyIncognito = true,
        )
        val edit = recordsEditState(state, isHistory = true)
        assertFalse(edit.editing)
        assertFalse(edit.canEdit)
    }

    @Test
    fun emptyItemsCannotEdit() {
        val state = RecordsUiState()
        assertFalse(recordsEditState(state, isHistory = true).canEdit)
        assertFalse(recordsEditState(state, isHistory = false).canEdit)
    }

    @Test
    fun incognitoTakesPrecedenceOverLoadingAndEmpty() {
        val state = RecordsUiState(
            historyIncognito = true,
            historyLoading = true,
            historyItems = emptyList(),
        )
        assertEquals(RecordsEmptyKind.HistoryIncognito, recordsEmptyKind(state, isHistory = true))
    }

    @Test
    fun loadingTakesPrecedenceOverEmpty() {
        val state = RecordsUiState(historyLoading = true, historyItems = emptyList())
        assertEquals(RecordsEmptyKind.HistoryLoading, recordsEmptyKind(state, isHistory = true))

        val collect = RecordsUiState(collectLoading = true, collectItems = emptyList())
        assertEquals(RecordsEmptyKind.CollectLoading, recordsEmptyKind(collect, isHistory = false))
    }

    @Test
    fun emptyAfterLoadingFinished() {
        val state = RecordsUiState(historyLoading = false, collectLoading = false)
        assertEquals(RecordsEmptyKind.HistoryEmpty, recordsEmptyKind(state, isHistory = true))
        assertEquals(RecordsEmptyKind.CollectEmpty, recordsEmptyKind(state, isHistory = false))
    }

    @Test
    fun loadedItemsProduceNoOverlay() {
        val state = RecordsUiState(
            historyLoading = false,
            historyItems = listOf(historyItem("1")),
            collectLoading = false,
            collectItems = listOf(collectItem(1)),
        )
        assertNull(recordsEmptyKind(state, isHistory = true))
        assertNull(recordsEmptyKind(state, isHistory = false))
    }

    @Test
    fun historyIncognitoDoesNotAffectCollectOverlay() {
        val state = RecordsUiState(
            historyIncognito = true,
            historyLoading = false,
            collectLoading = false,
            collectItems = listOf(collectItem(1)),
        )
        assertNull(recordsEmptyKind(state, isHistory = false))
    }
}
