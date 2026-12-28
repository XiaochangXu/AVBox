package com.github.avbox.osc.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import com.github.avbox.osc.ui.theme.cardContainer

@Composable
actual fun phoneMockupColors(): PhoneMockupColors {
    val scheme = MaterialTheme.colorScheme
    return PhoneMockupColors(
        background = scheme.surfaceContainer,
        card = scheme.cardContainer,
        accent = scheme.primary,
        onCard = scheme.onSurfaceVariant,
    )
}
