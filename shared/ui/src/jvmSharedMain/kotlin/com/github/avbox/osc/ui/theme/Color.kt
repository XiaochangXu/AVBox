package com.github.avbox.osc.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.SelectableChipColors
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val ColorScheme.cardContainer: Color
    get() = surfaceBright

val SuccessGreen: Color = Color(0xFF4CAF50)

@Composable
fun ColorScheme.filterChipColors(containerColor: Color? = null): SelectableChipColors =
    FilterChipDefaults.filterChipColors(
        containerColor = containerColor ?: surfaceBright,
        selectedContainerColor = primary,
        selectedLabelColor = onPrimary,
    )
