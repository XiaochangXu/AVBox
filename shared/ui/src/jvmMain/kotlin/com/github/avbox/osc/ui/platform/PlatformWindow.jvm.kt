package com.github.avbox.osc.ui.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp

actual fun playerSheetEndMaxWidth(): Dp = Dp.Infinity

actual fun isDesktopPlatform(): Boolean = true

@Composable
actual fun screenWidthDp(): Int {
    val widthPx = LocalWindowInfo.current.containerSize.width
    return with(LocalDensity.current) { widthPx.toDp().value.toInt() }
}

@Composable
actual fun screenHeightDp(): Int {
    val heightPx = LocalWindowInfo.current.containerSize.height
    return with(LocalDensity.current) { heightPx.toDp().value.toInt() }
}

@Composable
actual fun screenOrientationLandscape(): Boolean = screenWidthDp() > screenHeightDp()