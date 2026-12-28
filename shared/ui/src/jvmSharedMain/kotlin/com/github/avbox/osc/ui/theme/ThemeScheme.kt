package com.github.avbox.osc.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import com.github.avbox.osc.util.ThemeMode
import com.github.avbox.osc.util.ThemeSource
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamiccolor.ColorSpec
import com.materialkolor.material3.dynamicColorScheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

fun ThemeConfig.isDark(systemDark: Boolean): Boolean = when (mode) {
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
    else -> systemDark
}

fun resolveThemeScheme(platformScheme: ColorScheme?, config: ThemeConfig, dark: Boolean): ColorScheme = when {
    config.source == ThemeSource.CUSTOM -> customScheme(config.seedArgb, dark, config.style, config.specVersion)
    platformScheme != null -> platformScheme
    else -> defaultColorScheme(dark)
}

private data class SchemeKey(
    val seedArgb: Int,
    val isDark: Boolean,
    val style: PaletteStyle,
    val specVersion: ColorSpec.SpecVersion,
)

private val schemeCache = ConcurrentHashMap<SchemeKey, ColorScheme>()

fun customScheme(
    seedArgb: Int,
    isDark: Boolean,
    style: PaletteStyle,
    specVersion: ColorSpec.SpecVersion = DefaultThemeSpecVersion,
): ColorScheme =
    schemeCache.getOrPut(SchemeKey(seedArgb, isDark, style, specVersion)) {
        dynamicColorScheme(
            seedColor = Color(seedArgb),
            isDark = isDark,
            style = style,
            specVersion = specVersion,
        )
    }

private data class PreviewKey(
    val seedArgb: Int,
    val style: PaletteStyle,
    val specVersion: ColorSpec.SpecVersion,
)

private val previewCache = ConcurrentHashMap<PreviewKey, ColorScheme>()

suspend fun previewThemeScheme(
    seedArgb: Int,
    style: PaletteStyle,
    specVersion: ColorSpec.SpecVersion = DefaultThemeSpecVersion,
): ColorScheme {
    val key = PreviewKey(seedArgb, style, specVersion)
    previewCache[key]?.let { return it }
    return withContext(Dispatchers.Default) {
        previewCache.getOrPut(key) {
            dynamicColorScheme(
                seedColor = Color(seedArgb),
                isDark = false,
                style = style,
                specVersion = specVersion,
            )
        }
    }
}
