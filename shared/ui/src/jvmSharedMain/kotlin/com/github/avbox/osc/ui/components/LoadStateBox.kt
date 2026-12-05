package com.github.avbox.osc.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import org.jetbrains.compose.resources.painterResource
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.DrawableResource
import com.github.avbox.osc.ui.platform.PlatformLoadingIndicator
import kotlinx.coroutines.launch

private val EmptyIconContainerSize = 96.dp

private val EmptyIconSize = 40.dp

private const val EmptyIconEnterScale = 0.8f

private const val EmptyIconEnterRotationDeg = 360f

private val EmptyIconScaleSpec = spring<Float>(dampingRatio = 0.8f, stiffness = 24f)

private val EmptyIconRotateSpec = tween<Float>(durationMillis = 900, easing = LinearOutSlowInEasing)

sealed interface LoadState {
    data object Loading : LoadState
    data object Empty : LoadState
    data class Error(val message: String? = null) : LoadState
}

@Composable
fun LoadStateBox(
    state: LoadState,
    emptyText: String,
    errorText: String,
    retryText: String,
    modifier: Modifier = Modifier,
    onRetry: (() -> Unit)? = null,
    emptyIconRes: DrawableResource? = null,
    emptyAction: (@Composable () -> Unit)? = null,
    errorIconRes: DrawableResource? = null,
    loadingContent: @Composable () -> Unit = { PlatformLoadingIndicator(Modifier.size(64.dp)) },
) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        when (state) {
            LoadState.Loading -> loadingContent()

            LoadState.Empty -> Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                emptyIconRes?.let { EmptyIconBadge(it) }
                StateText(emptyText)
                emptyAction?.invoke()
            }

            is LoadState.Error -> Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                errorIconRes?.let { EmptyIconBadge(it) }
                StateText(state.message ?: errorText)
                if (onRetry != null) {
                    FilledTonalButton(onClick = onRetry) {
                        Text(text = retryText)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun EmptyIconBadge(iconRes: DrawableResource) {
    val effectsSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    val appear = remember { Animatable(0f) }
    val rotate = remember { Animatable(0f) }
    val fade = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        launch { fade.animateTo(1f, effectsSpec) }
        launch { appear.animateTo(1f, EmptyIconScaleSpec) }
        rotate.animateTo(1f, EmptyIconRotateSpec)
    }
    Box(
        modifier = Modifier.size(EmptyIconContainerSize),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val progress = appear.value
                    val scale = EmptyIconEnterScale + (1f - EmptyIconEnterScale) * progress
                    scaleX = scale
                    scaleY = scale
                    rotationZ = EmptyIconEnterRotationDeg * rotate.value
                    alpha = fade.value
                }
                .clip(MaterialShapes.Clover4Leaf.toShape())
                .background(MaterialTheme.colorScheme.primaryContainer),
        )
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.size(EmptyIconSize),
        )
    }
}

@Composable
private fun StateText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
