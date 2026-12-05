@file:OptIn(ExperimentalLayoutApi::class)

package com.github.avbox.osc.ui.platform

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.runtime.Composable

@Composable
actual fun statusBarInsetsIgnoringVisibility(): WindowInsets = WindowInsets.statusBarsIgnoringVisibility

@Composable
actual fun navigationBarInsetsIgnoringVisibility(): WindowInsets = WindowInsets.navigationBarsIgnoringVisibility
