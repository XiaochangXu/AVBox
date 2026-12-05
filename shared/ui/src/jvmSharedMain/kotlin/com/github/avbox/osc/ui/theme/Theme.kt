package com.github.avbox.osc.ui.theme

import androidx.compose.material.ripple.RippleAlpha
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.RippleConfiguration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import com.github.avbox.osc.util.ThemeSource

val LocalGlobalColorScheme = staticCompositionLocalOf<ColorScheme?> { null }

val LocalThemeConfig = staticCompositionLocalOf { DefaultThemeConfig }

val LocalGlassConfig = staticCompositionLocalOf { DefaultGlassConfig }

@Composable
fun AVBoxTheme(
    config: ThemeConfig = LocalThemeConfig.current,
    glassConfig: LiquidGlassConfig = LocalGlassConfig.current,
    manageStatusBarIcons: Boolean = true,
    content: @Composable () -> Unit,
) {
    val darkTheme = config.isDark(isSystemDarkTheme())
    val platformScheme = platformColorScheme(darkTheme, config.source != ThemeSource.CUSTOM)
    val baseScheme = resolveThemeScheme(platformScheme, config, darkTheme)
    val colorScheme = if (darkTheme && config.pureBlack) baseScheme.toPureBlack() else baseScheme

    if (manageStatusBarIcons) {
        PlatformThemeBars(isDark = darkTheme)
    }

    CompositionLocalProvider(
        LocalRippleConfiguration provides rememberRippleConfiguration(),
        LocalGlobalColorScheme provides colorScheme,
        LocalThemeConfig provides config,
        LocalGlassConfig provides glassConfig,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            motionScheme = MotionScheme.expressive(),
            typography = AVBoxTypography,
            content = content,
        )
    }
}

@Suppress("DEPRECATION")
@Composable
private fun rememberRippleConfiguration(): RippleConfiguration = remember {
    RippleConfiguration(
        rippleAlpha = RippleAlpha(
            hoveredAlpha = 2f * 0.08f,
            focusedAlpha = 2f * 0.10f,
            pressedAlpha = 2f * 0.10f,
            draggedAlpha = 2f * 0.16f,
        ),
    )
}
