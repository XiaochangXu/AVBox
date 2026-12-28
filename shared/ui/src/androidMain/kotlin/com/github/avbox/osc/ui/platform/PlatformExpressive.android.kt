@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.github.avbox.osc.ui.platform

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import com.github.avbox.osc.ui.theme.PressMorphButtonShapes

@Composable
actual fun PlatformLoadingIndicator(modifier: Modifier) {
    ContainedLoadingIndicator(modifier)
}

@Composable
actual fun PlatformLinearProgress(modifier: Modifier) {
    LinearWavyProgressIndicator(modifier)
}

@Composable
actual fun cookieCornerShape(): Shape = MaterialShapes.Cookie7Sided.toShape()

@Composable
actual fun appBadgeShape(): Shape = MaterialShapes.Cookie12Sided.toShape()

@Composable
actual fun PlatformMorphButton(
    onClick: () -> Unit,
    modifier: Modifier,
    contentPadding: PaddingValues,
    interactionSource: MutableInteractionSource?,
    containerColor: Color?,
    content: @Composable RowScope.() -> Unit,
) {
    Button(
        onClick = onClick,
        modifier = modifier,
        shapes = PressMorphButtonShapes,
        contentPadding = contentPadding,
        interactionSource = interactionSource,
        colors = containerColor?.let { ButtonDefaults.buttonColors(containerColor = it) }
            ?: ButtonDefaults.buttonColors(),
        content = content,
    )
}
