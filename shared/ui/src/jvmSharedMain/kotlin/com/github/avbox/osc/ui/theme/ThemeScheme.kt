package com.github.avbox.osc.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import com.github.avbox.osc.util.ThemeMode
import com.github.avbox.osc.util.ThemeSource
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamicColorScheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

fun ThemeConfig.isDark(systemDark: Boolean): Boolean = when (mode) {
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
    else -> systemDark
}

fun resolveThemeScheme(platformScheme: ColorScheme?, config: ThemeConfig, dark: Boolean): ColorScheme = when {
    config.source == ThemeSource.CUSTOM -> customScheme(config.seedArgb, dark, config.style)
    platformScheme != null -> platformScheme
    dark -> darkColorScheme()
    else -> lightColorScheme()
}

private val schemeCache = ConcurrentHashMap<Triple<Int, Boolean, PaletteStyle>, ColorScheme>()

fun customScheme(seedArgb: Int, isDark: Boolean, style: PaletteStyle): ColorScheme =
    schemeCache.getOrPut(Triple(seedArgb, isDark, style)) {
        dynamicColorScheme(seedColor = Color(seedArgb), isDark = isDark, style = style)
    }

private val previewCache = ConcurrentHashMap<Pair<Int, PaletteStyle>, ColorScheme>()

suspend fun previewThemeScheme(seedArgb: Int, style: PaletteStyle): ColorScheme {
    previewCache[seedArgb to style]?.let { return it }
    return withContext(Dispatchers.Default) {
        previewCache.getOrPut(seedArgb to style) {
            dynamicColorScheme(seedColor = Color(seedArgb), isDark = false, style = style)
        }
    }
}
