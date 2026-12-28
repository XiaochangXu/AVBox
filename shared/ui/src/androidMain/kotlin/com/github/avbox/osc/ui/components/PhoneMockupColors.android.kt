package com.github.avbox.osc.ui.components

import androidx.compose.runtime.Composable
import com.itos.coui.theme.CouiTheme

@Composable
actual fun phoneMockupColors(): PhoneMockupColors {
    val scheme = CouiTheme.colorScheme
    return PhoneMockupColors(
        background = scheme.background,
        card = scheme.card,
        accent = scheme.accent,
        onCard = scheme.onSurfaceVariant,
    )
}
