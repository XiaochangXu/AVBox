package com.github.avbox.osc.ui.settings

import com.github.avbox.osc.util.SearchLayout

data class SearchSettingsUi(
    val searchThreads: Int,
    val historyMerge: Boolean,
    val historyNumIndex: Int,
    val exactMatch: Boolean,
    val resultLayout: SearchLayout,
)
