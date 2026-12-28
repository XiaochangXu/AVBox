package com.github.avbox.osc.ui.theme

import com.github.avbox.osc.util.DefaultThemeSeedArgb
import com.github.avbox.osc.util.ThemeMode
import com.github.avbox.osc.util.ThemeSource
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamiccolor.ColorSpec

data class ThemeConfig(
    val source: Int,
    val mode: Int,
    val seedArgb: Int,
    val style: PaletteStyle,
    val monet: Boolean = false,
    val specVersion: ColorSpec.SpecVersion = DefaultThemeSpecVersion,
)

val DefaultPaletteStyle: PaletteStyle = PaletteStyle.TonalSpot

val DefaultThemeSpecVersion: ColorSpec.SpecVersion = ColorSpec.SpecVersion.SPEC_2026

val DefaultThemeConfig: ThemeConfig = ThemeConfig(
    source = ThemeSource.SYSTEM,
    mode = ThemeMode.FOLLOW_SYSTEM,
    seedArgb = DefaultThemeSeedArgb,
    style = DefaultPaletteStyle,
    monet = false,
)

fun paletteStyleByName(name: String): PaletteStyle =
    PaletteStyle.fromNameOrNull(name) ?: DefaultPaletteStyle

fun specVersionByName(name: String): ColorSpec.SpecVersion =
    ColorSpec.SpecVersion.entries.firstOrNull { it.name == name } ?: DefaultThemeSpecVersion
