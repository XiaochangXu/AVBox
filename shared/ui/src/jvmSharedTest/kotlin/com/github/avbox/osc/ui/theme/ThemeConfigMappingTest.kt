package com.github.avbox.osc.ui.theme

import com.github.avbox.osc.util.ThemeMode
import com.github.avbox.osc.util.ThemeSource
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamiccolor.ColorSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeConfigMappingTest {

    @Test
    fun storedStyleNameResolvesToPaletteStyle() {
        assertEquals(PaletteStyle.Vibrant, paletteStyleByName("Vibrant"))
        assertEquals(PaletteStyle.FruitSalad, paletteStyleByName("FruitSalad"))
    }

    @Test
    fun blankStyleNameFallsBackToDefault() {
        assertEquals(DefaultPaletteStyle, paletteStyleByName(""))
    }

    @Test
    fun unknownStyleNameFallsBackToDefault() {
        assertEquals(DefaultPaletteStyle, paletteStyleByName("NoSuchStyle"))
    }

    @Test
    fun storedSpecNameResolvesToVersion() {
        assertEquals(ColorSpec.SpecVersion.SPEC_2021, specVersionByName("SPEC_2021"))
        assertEquals(ColorSpec.SpecVersion.SPEC_2026, specVersionByName("SPEC_2026"))
    }

    @Test
    fun blankSpecNameFallsBackToDefault() {
        assertEquals(DefaultThemeSpecVersion, specVersionByName(""))
        assertEquals(DefaultThemeSpecVersion, specVersionByName("NoSuchSpec"))
    }

    @Test
    fun defaultConfigUsesLatestSpec() {
        assertEquals(ColorSpec.SpecVersion.SPEC_2026, DefaultThemeConfig.specVersion)
    }

    @Test
    fun defaultConfigFollowsSystemTheme() {
        assertEquals(ThemeSource.SYSTEM, DefaultThemeConfig.source)
        assertEquals(ThemeMode.FOLLOW_SYSTEM, DefaultThemeConfig.mode)
        assertFalse(DefaultThemeConfig.monet)
        assertTrue(DefaultThemeConfig.isDark(true))
        assertFalse(DefaultThemeConfig.isDark(false))
    }

    @Test
    fun explicitModeOverridesSystemTheme() {
        assertFalse(DefaultThemeConfig.copy(mode = ThemeMode.LIGHT).isDark(true))
        assertTrue(DefaultThemeConfig.copy(mode = ThemeMode.DARK).isDark(false))
    }
}
