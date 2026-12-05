package com.github.avbox.osc.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.github.avbox.osc.bean.Movie
import com.github.avbox.osc.bean.VodInfo
import com.github.avbox.shared.ui.resources.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

@Stable
class VodCardMenuState internal constructor(
    private val scope: CoroutineScope,
    private val lookupCollected: suspend (Movie.Video) -> Boolean,
    private val onCollectToggle: (Movie.Video, Boolean) -> Unit,
) {

    var menu by mutableStateOf<Pair<Movie.Video, Boolean>?>(null)

    fun show(video: Movie.Video) {
        scope.launch {
            menu = video to lookupCollected(video)
        }
    }

    fun collect(video: Movie.Video, toCollect: Boolean) {
        onCollectToggle(video, toCollect)
    }
}

@Composable
fun rememberVodCardMenuState(
    lookupCollected: suspend (Movie.Video) -> Boolean,
    onCollectToggle: (Movie.Video, Boolean) -> Unit,
): VodCardMenuState {
    val scope = rememberCoroutineScope()
    return remember(scope) { VodCardMenuState(scope, lookupCollected, onCollectToggle) }
}

@Composable
fun VodCardMenu(state: VodCardMenuState, onSearchSimilar: (String) -> Unit) {
    state.menu?.let { (video, collected) ->
        val collectLabel = stringResource(Res.string.detail_collect)
        val uncollectLabel = stringResource(Res.string.detail_uncollect)
        val searchSimilarLabel = stringResource(Res.string.vodcard_search_similar)
        AVBoxOptionSheet(
            onDismissRequest = { state.menu = null },
            title = video.name,
            options = if (collected) {
                listOf(uncollectLabel, searchSimilarLabel)
            } else {
                listOf(collectLabel, searchSimilarLabel)
            },
            selected = null,
            onSelect = { option ->
                when (option) {
                    collectLabel -> state.collect(video, true)
                    uncollectLabel -> state.collect(video, false)
                    searchSimilarLabel -> onSearchSimilar(video.name ?: "")
                }
            },
        )
    }
}

fun toVodInfo(video: Movie.Video): VodInfo {
    return VodInfo(id = video.id, name = video.name, pic = video.pic, sourceKey = video.sourceKey)
}
