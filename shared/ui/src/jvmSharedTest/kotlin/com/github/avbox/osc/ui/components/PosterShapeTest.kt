package com.github.avbox.osc.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class PosterShapeTest {

    @Test
    fun aspectRatio_keepsPortraitAtTwoThirdsAndLandscapeAtThreeHalves() {
        assertEquals(2f / 3f, PosterShape.Portrait.aspectRatio, 0.0001f)
        assertEquals(3f / 2f, PosterShape.Landscape.aspectRatio, 0.0001f)
    }

    @Test
    fun entries_coverOnlyPortraitAndLandscape() {
        assertEquals(listOf(PosterShape.Portrait, PosterShape.Landscape), PosterShape.entries)
    }
}
