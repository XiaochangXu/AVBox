package com.github.avbox.osc.ui.theme

import com.github.avbox.osc.util.ThemeMode
import com.github.avbox.osc.util.ThemeSource
import com.materialkolor.PaletteStyle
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
    fun defaultConfigFollowsSystemTheme() {
        assertEquals(ThemeSource.SYSTEM, DefaultThemeConfig.source)
        assertEquals(ThemeMode.FOLLOW_SYSTEM, DefaultThemeConfig.mode)
        assertFalse(DefaultThemeConfig.pureBlack)
        assertTrue(DefaultThemeConfig.isDark(true))
        assertFalse(DefaultThemeConfig.isDark(false))
    }

    @Test
    fun explicitModeOverridesSystemTheme() {
        assertFalse(DefaultThemeConfig.copy(mode = ThemeMode.LIGHT).isDark(true))
        assertTrue(DefaultThemeConfig.copy(mode = ThemeMode.DARK).isDark(false))
    }
}
