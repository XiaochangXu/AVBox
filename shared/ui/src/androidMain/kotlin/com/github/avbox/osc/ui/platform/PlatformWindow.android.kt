package com.github.avbox.osc.ui.platform

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

actual fun playerSheetEndMaxWidth(): Dp = 640.dp

actual fun isDesktopPlatform(): Boolean = false

@Composable
actual fun screenWidthDp(): Int = LocalConfiguration.current.screenWidthDp

@Composable
actual fun screenHeightDp(): Int = LocalConfiguration.current.screenHeightDp

@Composable
actual fun screenOrientationLandscape(): Boolean {
    val configuration = LocalConfiguration.current
    val view = LocalView.current
    val root = view.rootView
    val container = LocalWindowInfo.current.containerSize
    return when {
        root.width > 0 && root.height > 0 && root.width != root.height -> root.width > root.height
        view.width > 0 && view.height > 0 && view.width != view.height -> view.width > view.height
        container.width > 0 && container.height > 0 -> container.width > container.height
        else -> configuration.orientation != Configuration.ORIENTATION_PORTRAIT
    }
}
