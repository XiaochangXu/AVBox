package com.github.avbox.osc.ui.page

data class RecordsEditState(
    val editing: Boolean,
    val canEdit: Boolean,
    val selectedCount: Int,
)

enum class RecordsEmptyKind {
    HistoryIncognito,
    HistoryLoading,
    HistoryEmpty,
    CollectLoading,
    CollectEmpty,
}

fun recordsEditState(state: RecordsUiState, isHistory: Boolean): RecordsEditState {
    val editing = if (isHistory) state.historyEdit else state.collectEdit
    val canEdit = if (isHistory) {
        !state.historyIncognito && state.historyItems.isNotEmpty()
    } else {
        state.collectItems.isNotEmpty()
    }
    val selectedCount = if (isHistory) state.historySelected.size else state.collectSelected.size
    return RecordsEditState(editing, canEdit, selectedCount)
}

fun recordsEmptyKind(state: RecordsUiState, isHistory: Boolean): RecordsEmptyKind? = when {
    isHistory && state.historyIncognito -> RecordsEmptyKind.HistoryIncognito
    isHistory && state.historyLoading -> RecordsEmptyKind.HistoryLoading
    isHistory && state.historyItems.isEmpty() -> RecordsEmptyKind.HistoryEmpty
    !isHistory && state.collectLoading -> RecordsEmptyKind.CollectLoading
    !isHistory && state.collectItems.isEmpty() -> RecordsEmptyKind.CollectEmpty
    else -> null
}
