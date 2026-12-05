package com.github.avbox.osc.ui.platform

import androidx.compose.runtime.Composable

@Composable
expect fun PlatformStartedEffect(key1: Any?, block: suspend () -> Unit)
