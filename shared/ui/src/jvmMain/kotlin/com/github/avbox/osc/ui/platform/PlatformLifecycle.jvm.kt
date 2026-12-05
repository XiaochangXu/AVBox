package com.github.avbox.osc.ui.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect

@Composable
actual fun PlatformStartedEffect(key1: Any?, block: suspend () -> Unit) {
    LaunchedEffect(key1) {
        block()
    }
}
