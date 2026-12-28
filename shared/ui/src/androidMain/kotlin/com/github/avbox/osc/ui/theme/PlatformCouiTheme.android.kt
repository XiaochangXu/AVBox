package com.github.avbox.osc.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import com.itos.coui.theme.LocalCouiDarkTheme

@Composable
actual fun PlatformCouiTheme(dark: Boolean, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalCouiDarkTheme provides dark, content = content)
}
