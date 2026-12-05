package com.github.avbox.osc.ui.page

import com.github.avbox.osc.bean.Movie

enum class SearchResultState {
    Pending,
    Done,
}

data class SearchSourceResult(
    val sourceKey: String,
    val sourceName: String,
    val state: SearchResultState,
    val videos: List<Movie.Video>,
    val arrivedAt: Int = Int.MAX_VALUE,
)
