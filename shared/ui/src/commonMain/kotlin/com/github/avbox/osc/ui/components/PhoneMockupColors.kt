package com.github.avbox.osc.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

data class PhoneMockupColors(
    val background: Color,
    val card: Color,
    val accent: Color,
    val onCard: Color,
)

@Composable
expect fun phoneMockupColors(): PhoneMockupColors
