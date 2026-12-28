package com.github.avbox.osc.ui.theme

import androidx.compose.runtime.Composable

@Composable
expect fun PlatformCouiTheme(dark: Boolean, content: @Composable () -> Unit)
