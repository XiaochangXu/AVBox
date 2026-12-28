package com.github.avbox.osc.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ImagePaletteTest {

    @Test
    fun picksWarmAreaOverBlackBannerAndRedAccent() {
        val seed = pickSeedColor(
            pixels(
                0xFF121214.toInt() to 90,
                0xFFEEE4CC.toInt() to 220,
                0xFFD6C8AC.toInt() to 140,
                0xFFC6B696.toInt() to 60,
                0xFFB42024.toInt() to 60,
            ),
        )
        assertNotNull(seed)
        val r = (seed!! shr 16) and 0xFF
        val g = (seed shr 8) and 0xFF
        val b = seed and 0xFF
        assertTrue("expect warm tone, got r=$r g=$g b=$b", r > g && g > b)
    }

    @Test
    fun returnsNullForGrayscaleOnly() {
        val seed = pickSeedColor(
            pixels(
                0xFF141414.toInt() to 200,
                0xFFF0F0F0.toInt() to 200,
                0xFF808080.toInt() to 176,
            ),
        )
        assertNull(seed)
    }

    @Test
    fun picksColoredAccentWhenDarkAreaDominates() {
        val seed = pickSeedColor(
            pixels(
                0xFF18181A.toInt() to 300,
                0xFF3C82C8.toInt() to 90,
            ),
        )
        assertNotNull(seed)
        val r = (seed!! shr 16) and 0xFF
        val b = seed and 0xFF
        assertTrue("expect blue accent, got r=$r b=$b", b > r)
    }

    @Test
    fun ignoresLargeNearWhiteArea() {
        val seed = pickSeedColor(
            pixels(
                0xFFF2EDE9.toInt() to 300,
                0xFFD6C8AC.toInt() to 120,
                0xFFB42024.toInt() to 60,
            ),
        )
        assertNotNull(seed)
        val r = (seed!! shr 16) and 0xFF
        val g = (seed shr 8) and 0xFF
        val b = seed and 0xFF
        val brightness = (r + g + b) / 3
        assertTrue("near-white area should not win, got r=$r g=$g b=$b", brightness < 220)
    }

    @Test
    fun returnsNullForEmptyInput() {
        assertNull(pickSeedColor(IntArray(0)))
    }

    @Test
    fun topLuminanceOfWhiteRowsIsOne() {
        val pixels = IntArray(24 * 24) { 0xFFFFFFFF.toInt() }
        assertEquals(1f, averageTopLuminance(pixels, 24, 2)!!, 0.001f)
    }

    @Test
    fun topLuminanceOfBlackRowsIsZero() {
        val pixels = IntArray(24 * 24) { 0xFF000000.toInt() }
        assertEquals(0f, averageTopLuminance(pixels, 24, 2)!!, 0.001f)
    }

    @Test
    fun topLuminanceOnlySamplesTopRows() {
        val pixels = IntArray(24 * 24) { index ->
            if (index < 2 * 24) 0xFFFFFFFF.toInt() else 0xFF000000.toInt()
        }
        assertEquals(1f, averageTopLuminance(pixels, 24, 2)!!, 0.001f)
    }

    @Test
    fun topLuminanceSkipsFullyTransparentPixels() {
        val pixels = IntArray(24 * 24) { 0x00000000 }
        assertNull(averageTopLuminance(pixels, 24, 2))
    }

    @Test
    fun topRowsForKeepsMinimumOfTwoRows() {
        assertEquals(2, ImagePalette.topRowsFor(0.01f))
        assertEquals(8, ImagePalette.topRowsFor(1f / 3f))
        assertEquals(24, ImagePalette.topRowsFor(1f))
    }

    private fun pixels(vararg specs: Pair<Int, Int>): IntArray =
        specs.flatMap { (argb, count) -> List(count) { argb } }.toIntArray()
}
