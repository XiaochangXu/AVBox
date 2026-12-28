package com.github.avbox.osc.ui.platform

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.runtime.Composable

@Composable
expect fun statusBarInsetsIgnoringVisibility(): WindowInsets

@Composable
expect fun navigationBarInsetsIgnoringVisibility(): WindowInsets
