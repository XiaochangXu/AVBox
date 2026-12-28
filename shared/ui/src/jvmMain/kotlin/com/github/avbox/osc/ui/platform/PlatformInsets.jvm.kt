package com.github.avbox.osc.ui.platform

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.runtime.Composable

@Composable
actual fun statusBarInsetsIgnoringVisibility(): WindowInsets = WindowInsets(0, 0, 0, 0)

@Composable
actual fun navigationBarInsetsIgnoringVisibility(): WindowInsets = WindowInsets(0, 0, 0, 0)
