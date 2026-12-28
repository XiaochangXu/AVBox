package com.github.avbox.osc.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable

@Composable
actual fun platformColorScheme(dark: Boolean, enabled: Boolean): ColorScheme? =
    customScheme(BlueSeedArgb, dark, DefaultPaletteStyle)

actual fun defaultColorScheme(dark: Boolean): ColorScheme =
    customScheme(BlueSeedArgb, dark, DefaultPaletteStyle)
