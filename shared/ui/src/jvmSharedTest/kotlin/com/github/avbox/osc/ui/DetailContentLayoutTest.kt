package com.github.avbox.osc.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DetailContentLayoutTest {

    @Test
    fun morphHeightUsesNaturalHeightBeforeSettleStarts() {
        assertEquals(
            800,
            detailHeaderMorphHeight(settle = 0f, naturalHeight = 800, insetPx = 40f, fromPx = 500, toPx = 200),
        )
    }

    @Test
    fun morphHeightAddsInsetAndInlineHeightWhenSettled() {
        assertEquals(
            260,
            detailHeaderMorphHeight(settle = 1f, naturalHeight = 800, insetPx = 40f, fromPx = 500, toPx = 220),
        )
    }

    @Test
    fun morphHeightInterpolatesBetweenHeroAndInline() {
        assertEquals(
            370,
            detailHeaderMorphHeight(settle = 0.5f, naturalHeight = 800, insetPx = 40f, fromPx = 500, toPx = 200),
        )
    }

    @Test
    fun morphHeightNeverNegative() {
        assertEquals(
            0,
            detailHeaderMorphHeight(settle = -1f, naturalHeight = -5, insetPx = 0f, fromPx = 0, toPx = 0),
        )
    }

    @Test
    fun morphBaselineUsesMeasuredHeightWhenPositive() {
        assertEquals(500, detailMorphBaseline(measuredPx = 500, naturalHeight = 800))
    }

    @Test
    fun morphBaselineFallsBackToNaturalWhenUnmeasured() {
        assertEquals(800, detailMorphBaseline(measuredPx = 0, naturalHeight = 800))
        assertEquals(800, detailMorphBaseline(measuredPx = -1, naturalHeight = 800))
    }

    @Test
    fun heroFadeAlphaClampsAtBoundaries() {
        assertEquals(1f, detailHeroFadeAlpha(0f), 0.0001f)
        assertEquals(0.5f, detailHeroFadeAlpha(0.25f), 0.0001f)
        assertEquals(0f, detailHeroFadeAlpha(DetailHeroFadeOutProgress), 0.0001f)
        assertEquals(0f, detailHeroFadeAlpha(1f), 0.0001f)
    }

    @Test
    fun inlineHeaderAlphaStartsAtFadeOutProgressAndSettlesAtInlineProgress() {
        assertEquals(0f, detailInlineHeaderAlpha(DetailHeroFadeOutProgress), 0.0001f)
        assertEquals(1f, detailInlineHeaderAlpha(DetailInlineSettleProgress), 0.0001f)
        val mid = (DetailHeroFadeOutProgress + DetailInlineSettleProgress) / 2f
        assertEquals(0.5f, detailInlineHeaderAlpha(mid), 0.0001f)
    }

    @Test
    fun visibilityThresholdsMatchFallbackSpeeds() {
        assertTrue(detailHeroActive(0f))
        assertFalse(detailHeroActive(DetailHeroFadeOutProgress))
        assertFalse(detailInlinePosterVisible(DetailHeroFadeOutProgress))
        assertTrue(detailInlinePosterVisible(DetailInlineSettleProgress))
        assertFalse(detailInlineHeaderVisible(DetailHeroFadeOutProgress))
        assertTrue(detailInlineHeaderVisible(DetailHeroFadeOutProgress + 0.01f))
    }
}
