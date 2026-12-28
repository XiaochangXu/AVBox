package com.github.avbox.osc.ui.settings

import com.github.avbox.osc.data.settings.SearchSettingsSnapshot

internal fun SearchSettingsSnapshot.toUi(): SearchSettingsUi = SearchSettingsUi(
    searchThreads = searchThreads,
    historyMerge = historyMerge,
    historyNumIndex = historyNumIndex,
    exactMatch = exactMatch,
    resultLayout = resultLayout,
)
