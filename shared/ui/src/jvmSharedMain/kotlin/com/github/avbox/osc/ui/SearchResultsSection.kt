package com.github.avbox.osc.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.github.avbox.osc.bean.Movie
import com.github.avbox.osc.bean.TmdbPosterCache
import com.github.avbox.osc.ui.components.LoadState
import com.github.avbox.osc.ui.components.LoadStateBox
import com.github.avbox.osc.ui.components.PosterShape
import com.github.avbox.osc.ui.components.ProvideTmdbPosterLookup
import com.github.avbox.osc.ui.components.motionEffectsSpec
import com.github.avbox.osc.ui.components.motionSpatialSpec
import com.github.avbox.osc.ui.page.SearchSourceResult
import com.github.avbox.osc.util.SearchLayout
import com.github.avbox.shared.ui.resources.Res
import com.github.avbox.shared.ui.resources.ic_empty_record
import com.github.avbox.shared.ui.resources.search_no_exact_result
import com.github.avbox.shared.ui.resources.search_no_result
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.stringResource

@Composable
fun SearchEmptyBox(text: String) {
    LoadStateBox(
        state = LoadState.Empty,
        emptyText = text,
        errorText = "",
        retryText = "",
        emptyIconRes = Res.drawable.ic_empty_record,
        modifier = Modifier.fillMaxSize(),
    )
}

@Composable
fun SearchResultsSection(
    tmdbCache: TmdbPosterCache,
    results: List<SearchSourceResult>,
    running: Boolean,
    selectedSource: String?,
    onSelectSource: (String?) -> Unit,
    resultLayout: SearchLayout,
    listState: LazyListState,
    searchedTitle: String,
    exactMatch: Boolean,
    topPad: Dp,
    onCardClick: (Movie.Video) -> Unit,
    onCardLongClick: (Movie.Video) -> Unit,
    onOpenAll: (List<Movie.Video>, String) -> Unit,
    siteFilterField: (@Composable (query: String, onQueryChange: (String) -> Unit) -> Unit)? = null,
    railItem: (@Composable (name: String, selected: Boolean, onClick: () -> Unit, iconRes: DrawableResource?, modifier: Modifier) -> Unit)? = null,
    resultRow: (@Composable (video: Movie.Video, siteName: String?, onClick: () -> Unit, onLongClick: () -> Unit, modifier: Modifier) -> Unit)? = null,
    railDividerVisible: Boolean = true,
    railSpacing: Dp = 4.dp,
    resultSpacing: Dp = 10.dp,
    chip: (@Composable (name: String, selected: Boolean, onClick: () -> Unit) -> Unit)? = null,
    sourceHeader: (@Composable (name: String, onOpenAll: () -> Unit) -> Unit)? = null,
    card: (@Composable (video: Movie.Video, onClick: () -> Unit, onLongClick: () -> Unit, modifier: Modifier) -> Unit)? = null,
    shapeFor: ((String?) -> PosterShape)? = null,
) {
    val hits = SearchHits.sources(results)
    if (hits.isEmpty() && !running) {
        SearchEmptyBox(
            text = if (exactMatch) {
                stringResource(Res.string.search_no_exact_result, searchedTitle)
            } else {
                stringResource(Res.string.search_no_result, searchedTitle)
            },
        )
        return
    }
    val railState = rememberLazyListState()
    val railResultState = rememberLazyListState()
    val spatialSpec = motionSpatialSpec<IntOffset>()
    val effectsSpec = motionEffectsSpec<Float>()
    AnimatedContent(
        targetState = resultLayout,
        transitionSpec = {
            val toVertical = targetState == SearchLayout.Vertical
            (slideInHorizontally(spatialSpec) { full ->
                if (toVertical) full / 4 else -full / 4
            } + fadeIn(effectsSpec)).togetherWith(
                slideOutHorizontally(spatialSpec) { full ->
                    if (toVertical) -full / 4 else full / 4
                } + fadeOut(effectsSpec),
            )
        },
        label = "searchResultLayout",
    ) { layout ->
        if (layout == SearchLayout.Vertical) {
            ProvideTmdbPosterLookup(tmdbCache) {
                RailResults(
                    hits = hits,
                    running = running,
                    selectedSource = selectedSource,
                    onSelectSource = onSelectSource,
                    topPad = topPad,
                    railState = railState,
                    listState = railResultState,
                    onCardClick = onCardClick,
                    onCardLongClick = onCardLongClick,
                    siteFilterField = siteFilterField,
                    railItem = railItem,
                    resultRow = resultRow,
                    railDividerVisible = railDividerVisible,
                    railSpacing = railSpacing,
                    resultSpacing = resultSpacing,
                )
            }
        } else {
            ProvideTmdbPosterLookup(tmdbCache) {
                SearchListResults(
                    done = hits,
                    running = running,
                    selectedSource = selectedSource,
                    onSelectSource = onSelectSource,
                    listState = listState,
                    topPad = topPad,
                    onCardClick = onCardClick,
                    onCardLongClick = onCardLongClick,
                    onOpenAll = onOpenAll,
                    chip = chip,
                    sourceHeader = sourceHeader,
                    card = card,
                    shapeFor = shapeFor,
                )
            }
        }
    }
}
