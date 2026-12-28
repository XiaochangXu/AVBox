package com.github.avbox.osc.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable

@Composable
expect fun platformColorScheme(dark: Boolean, enabled: Boolean): ColorScheme?

expect fun defaultColorScheme(dark: Boolean): ColorScheme
