package com.github.avbox.osc.ui.theme

import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.itos.coui.theme.CouiPresets

@Composable
actual fun platformColorScheme(dark: Boolean, enabled: Boolean): ColorScheme? {
    if (!enabled) return null
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
    val context = LocalContext.current
    return if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
}

actual fun defaultColorScheme(dark: Boolean): ColorScheme {
    val native = if (dark) CouiPresets.Dark else CouiPresets.Light
    val inverse = if (dark) CouiPresets.Light else CouiPresets.Dark
    val base = if (dark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = native.accent,
        onPrimary = native.onAccent,
        primaryContainer = native.container,
        onPrimaryContainer = native.onSurface,
        inversePrimary = inverse.accent,
        secondary = native.onSurfaceVariant,
        onSecondary = native.surface,
        secondaryContainer = native.container,
        onSecondaryContainer = native.onSurface,
        tertiary = native.accentOnSurface,
        onTertiary = native.onAccent,
        tertiaryContainer = native.surface,
        onTertiaryContainer = native.onSurface,
        background = native.background,
        onBackground = native.onSurface,
        surface = native.surface,
        onSurface = native.onSurface,
        surfaceVariant = native.container,
        onSurfaceVariant = native.onSurfaceVariant,
        surfaceTint = Color.Transparent,
        inverseSurface = inverse.surface,
        inverseOnSurface = inverse.onSurface,
        outline = native.onSurfaceVariant,
        outlineVariant = native.outlineVariant,
        surfaceBright = native.container,
        surfaceDim = native.background,
        surfaceContainer = native.background,
        surfaceContainerLow = native.surface,
        surfaceContainerLowest = native.background,
        surfaceContainerHigh = native.container,
        surfaceContainerHighest = native.container,
    )
}
