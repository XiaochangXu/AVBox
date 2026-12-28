package com.github.avbox.osc.ui.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import com.github.avbox.shared.core.PlatformEnv

fun platformSmallestWidthDp(): Int =
    if (PlatformEnv.isInstalled()) PlatformEnv.current().smallestWidthDp else 0

expect fun playerSheetEndMaxWidth(): Dp

expect fun isDesktopPlatform(): Boolean

@Composable
expect fun screenOrientationLandscape(): Boolean
