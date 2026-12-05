package com.github.avbox.osc.ui.page

import com.github.avbox.osc.bean.Movie
import com.github.avbox.osc.bean.MovieSort

sealed interface HomePartitionState {
    data object Idle : HomePartitionState
    data object Loading : HomePartitionState
    data object Empty : HomePartitionState
    data object Ready : HomePartitionState
    data object Error : HomePartitionState
}

data class HomePartitionUi(
    val sort: MovieSort.SortData,
    val state: HomePartitionState,
    val videos: List<Movie.Video>,
    val nextPage: Int,
    val maxPage: Int,
) {

    val hasMore: Boolean get() = !(maxPage > 0 && nextPage > maxPage)

    companion object {
        const val FIRST_PAGE = 1
    }
}
