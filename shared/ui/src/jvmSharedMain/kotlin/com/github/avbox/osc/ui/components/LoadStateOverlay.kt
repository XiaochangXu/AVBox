package com.github.avbox.osc.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.DrawableResource

@Immutable
data class LoadStateOverlayData(
    val state: LoadState,
    val emptyText: String = "",
    val emptyIconRes: DrawableResource? = null,
) {
    val contentKey: Any
        get() = when (val s = state) {
            LoadState.Loading -> "loading"
            LoadState.Empty -> "empty:$emptyText"
            is LoadState.Error -> "error:${s.message}"
        }
}

@Composable
fun LoadStateOverlay(
    data: LoadStateOverlayData?,
    modifier: Modifier = Modifier,
) {
    val effectsSpec = motionEffectsSpec<Float>()
    AnimatedContent(
        targetState = data,
        modifier = modifier,
        transitionSpec = {
            fadeIn(animationSpec = effectsSpec) togetherWith fadeOut(animationSpec = effectsSpec)
        },
        contentKey = { it?.contentKey },
        label = "loadStateOverlay",
    ) { current ->
        if (current != null) {
            LoadStateBox(
                state = current.state,
                emptyText = current.emptyText,
                errorText = "",
                retryText = "",
                emptyIconRes = current.emptyIconRes,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}