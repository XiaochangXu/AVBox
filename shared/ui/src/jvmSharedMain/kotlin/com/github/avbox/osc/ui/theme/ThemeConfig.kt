package com.github.avbox.osc.ui.theme

import com.github.avbox.osc.util.DefaultThemeSeedArgb
import com.github.avbox.osc.util.ThemeMode
import com.github.avbox.osc.util.ThemeSource
import com.materialkolor.PaletteStyle

data class ThemeConfig(
    val source: Int,
    val mode: Int,
    val seedArgb: Int,
    val style: PaletteStyle,
    val pureBlack: Boolean,
)

val DefaultPaletteStyle: PaletteStyle = PaletteStyle.TonalSpot

val DefaultThemeConfig: ThemeConfig = ThemeConfig(
    source = ThemeSource.SYSTEM,
    mode = ThemeMode.FOLLOW_SYSTEM,
    seedArgb = DefaultThemeSeedArgb,
    style = DefaultPaletteStyle,
    pureBlack = false,
)

fun paletteStyleByName(name: String): PaletteStyle =
    runCatching { PaletteStyle.valueOf(name) }.getOrDefault(DefaultPaletteStyle)
