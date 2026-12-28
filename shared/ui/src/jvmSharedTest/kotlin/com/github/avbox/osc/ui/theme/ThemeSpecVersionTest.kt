package com.github.avbox.osc.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamiccolor.ColorSpec
import com.materialkolor.material3.dynamicColorScheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Test

class ThemeSpecVersionTest {

    private val seed = 0xFF208040.toInt()

    private val supportedSpecs = listOf(ColorSpec.SpecVersion.SPEC_2026, ColorSpec.SpecVersion.SPEC_2021)

    @Test
    fun defaultSpecIsLatest() {
        assertEquals(ColorSpec.SpecVersion.SPEC_2026, DefaultThemeSpecVersion)
    }

    @Test
    fun defaultSpecIsNotUpstreamDefault() {
        assertNotEquals(ColorSpec.SpecVersion.Default, DefaultThemeSpecVersion)
    }

    @Test
    fun customSchemeFollowsRequestedSpec() {
        supportedSpecs.forEach { version ->
            assertEquals(signature(schemeOf(version)), signature(customScheme(seed, false, PaletteStyle.TonalSpot, version)))
        }
    }

    @Test
    fun defaultCustomSchemeUsesDefaultSpec() {
        assertEquals(
            signature(schemeOf(DefaultThemeSpecVersion)),
            signature(customScheme(seed, false, PaletteStyle.TonalSpot)),
        )
    }

    @Test
    fun previewSchemeFollowsRequestedSpec() = runBlocking {
        supportedSpecs.forEach { version ->
            assertEquals(signature(schemeOf(version)), signature(previewThemeScheme(seed, PaletteStyle.TonalSpot, version)))
        }
    }

    @Test
    fun schemeCacheSeparatesSpecs() {
        val latest = customScheme(seed, false, PaletteStyle.TonalSpot, ColorSpec.SpecVersion.SPEC_2026)
        val legacy = customScheme(seed, false, PaletteStyle.TonalSpot, ColorSpec.SpecVersion.SPEC_2021)

        assertNotSame(latest, legacy)
        assertSame(latest, customScheme(seed, false, PaletteStyle.TonalSpot, ColorSpec.SpecVersion.SPEC_2026))
    }

    private fun schemeOf(version: ColorSpec.SpecVersion) =
        dynamicColorScheme(
            seedColor = Color(seed),
            isDark = false,
            style = PaletteStyle.TonalSpot,
            specVersion = version,
        )

    private fun signature(scheme: ColorScheme): List<Color> = listOf(
        scheme.primary,
        scheme.onPrimary,
        scheme.primaryContainer,
        scheme.onPrimaryContainer,
        scheme.inversePrimary,
        scheme.secondary,
        scheme.onSecondary,
        scheme.secondaryContainer,
        scheme.onSecondaryContainer,
        scheme.tertiary,
        scheme.onTertiary,
        scheme.tertiaryContainer,
        scheme.onTertiaryContainer,
        scheme.background,
        scheme.onBackground,
        scheme.surface,
        scheme.onSurface,
        scheme.surfaceVariant,
        scheme.onSurfaceVariant,
        scheme.surfaceTint,
        scheme.inverseSurface,
        scheme.inverseOnSurface,
        scheme.error,
        scheme.onError,
        scheme.errorContainer,
        scheme.onErrorContainer,
        scheme.outline,
        scheme.outlineVariant,
        scheme.scrim,
        scheme.surfaceBright,
        scheme.surfaceDim,
        scheme.surfaceContainer,
        scheme.surfaceContainerHigh,
        scheme.surfaceContainerHighest,
        scheme.surfaceContainerLow,
        scheme.surfaceContainerLowest,
        scheme.primaryFixed,
        scheme.primaryFixedDim,
        scheme.onPrimaryFixed,
        scheme.onPrimaryFixedVariant,
        scheme.secondaryFixed,
        scheme.secondaryFixedDim,
        scheme.onSecondaryFixed,
        scheme.onSecondaryFixedVariant,
        scheme.tertiaryFixed,
        scheme.tertiaryFixedDim,
        scheme.onTertiaryFixed,
        scheme.onTertiaryFixedVariant,
    )
}
