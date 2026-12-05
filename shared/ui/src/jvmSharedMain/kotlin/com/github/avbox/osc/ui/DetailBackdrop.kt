package com.github.avbox.osc.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import coil3.Image
import com.github.avbox.osc.ui.components.HeroImageSizes
import com.github.avbox.osc.ui.components.PosterSize

val FlatPageScrimStops = arrayOf(
    0f to Color.Black.copy(alpha = 0.02f),
    0.45f to Color.Black.copy(alpha = 0.14f),
    0.75f to Color.Black.copy(alpha = 0.42f),
    1f to Color.Black.copy(alpha = 0.60f),
)

private const val FlatScrollScrimAlpha = 0.45f

private val FlatBackgroundSizes = HeroImageSizes(poster = PosterSize.FULL, backdrop = PosterSize.FULL)

@Composable
fun FlatScrollScrim(progress: () -> Float) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind {
                drawRect(
                    color = Color.Black,
                    alpha = FlatScrollScrimAlpha * progress().coerceIn(0f, 1f),
                )
            },
    )
}

@Composable
fun rememberHeroScrollProgress(listState: LazyListState): () -> Float {
    val heroFadePx = with(LocalDensity.current) { HeroScrollFadeDistance.roundToPx() }
    val progress = remember(listState, heroFadePx) {
        derivedStateOf {
            heroScrollProgress(
                listState.firstVisibleItemIndex,
                listState.firstVisibleItemScrollOffset,
                heroFadePx,
            )
        }
    }
    return remember(progress) { { progress.value } }
}

@Composable
fun DetailFlatBackdrop(
    state: DetailUiState,
    host: DetailHost,
    listState: LazyListState,
    modifier: Modifier = Modifier,
    layerModifier: Modifier = Modifier,
    onImage: (Image) -> Unit = {},
    onBackdropPic: (String) -> Unit = {},
    onCurrentImage: (Image) -> Unit = {},
) {
    val info = state.info ?: return
    val heroProgress = rememberHeroScrollProgress(listState)
    Box(modifier = modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxSize().then(layerModifier)) {
            DetailHeroPoster(
                state = state,
                host = host,
                title = info.name ?: "TVBox",
                altTitle = info.en,
                picture = info.pic,
                year = info.year,
                onImage = onImage,
                onBackdropPic = onBackdropPic,
                paused = state.fullScreen,
                forceBackdrop = true,
                sizesOverride = FlatBackgroundSizes,
                onCurrentImage = onCurrentImage,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(*FlatPageScrimStops)),
            )
        }
        FlatScrollScrim(progress = heroProgress)
    }
}
