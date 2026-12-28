package com.github.avbox.osc.ui.page

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.github.avbox.osc.bean.MovieSort

internal fun MovieSort.SortData.activeFilterSelection(): Map<String, String> =
    filters.mapNotNull { filter ->
        val key = filter.key.orEmpty()
        val value = filterSelect[key] ?: return@mapNotNull null
        if (filter.values.orEmpty().containsKey(value)) key to value else null
    }.toMap()

internal fun MovieSort.SortData.quickFilter(): MovieSort.SortFilter? =
    filters.firstOrNull { !it.values.isNullOrEmpty() && it.key != null }

internal fun MovieSort.SortData.quickFilterActive(): Boolean {
    val key = quickFilter()?.key ?: return false
    return activeFilterSelection().containsKey(key)
}

internal fun MovieSort.SortData.sheetFilterActive(): Boolean {
    val quickKey = quickFilter()?.key
    return activeFilterSelection().keys.any { it != quickKey }
}

internal class CouiFilterDraft(
    val selection: Map<String, String>,
    val onSelectionChange: (Map<String, String>) -> Unit,
    val onClear: () -> Unit,
    val onConfirm: () -> Unit,
)

@Composable
internal fun rememberCouiFilterDraft(
    sort: MovieSort.SortData?,
    visible: Boolean,
    retainedKeys: Set<String> = emptySet(),
    onApply: (Map<String, String>) -> Unit,
    onDismiss: () -> Unit,
): CouiFilterDraft {
    var selection by remember(visible, sort?.id) {
        mutableStateOf(sort?.activeFilterSelection().orEmpty())
    }
    return CouiFilterDraft(
        selection = selection,
        onSelectionChange = { selection = it },
        onClear = {
            val kept = selection.filterKeys { it in retainedKeys }
            selection = kept
            onApply(kept)
            onDismiss()
        },
        onConfirm = {
            onApply(selection)
            onDismiss()
        },
    )
}