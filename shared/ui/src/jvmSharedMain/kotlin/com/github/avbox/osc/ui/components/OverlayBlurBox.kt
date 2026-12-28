package com.github.avbox.osc.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.unit.dp
import com.github.avbox.osc.ui.platform.isOverlayBlurSupported

private const val OverlayBlurRadiusDp = 22f

@Composable
fun OverlayBlurBox(
    panelCollapse: State<Float>,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val supported = isOverlayBlurSupported() &&
        LocalOverlayBlurSuppression.current?.suppressed != true
    val radius = if (supported) {
        (OverlayBlurRadiusDp * (1f - panelCollapse.value).coerceIn(0f, 1f)).dp
    } else {
        0.dp
    }
    Box(modifier = modifier.fillMaxSize().blur(radius), content = content)
}
