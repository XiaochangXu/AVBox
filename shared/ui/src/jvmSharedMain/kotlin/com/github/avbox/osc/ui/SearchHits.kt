package com.github.avbox.osc.ui

import com.github.avbox.osc.ui.page.SearchSourceResult

object SearchHits {

    fun sources(results: List<SearchSourceResult>): List<SearchSourceResult> =
        results.filter { it.videos.isNotEmpty() }.sortedBy { it.arrivedAt }
}
