package com.github.avbox.osc.ui.theme

import androidx.compose.runtime.Composable

@Composable
actual fun PlatformCouiTheme(dark: Boolean, content: @Composable () -> Unit) {
    content()
}
