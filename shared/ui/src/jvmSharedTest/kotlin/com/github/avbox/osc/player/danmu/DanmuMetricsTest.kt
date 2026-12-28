package com.github.avbox.osc.player.danmu

import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Test

class DanmuMetricsTest {

    @Test
    fun fontIsEqualInPortraitAndLandscape() {
        val landscape = compute(containerWidth = 1920f, containerHeight = 1080f, contentAspect = 2.39f)
        val portrait = compute(containerWidth = 1080f, containerHeight = 1920f, contentAspect = 2.39f)
        assertEquals(42f, landscape.fontPx, 0.01f)
        assertEquals(42f, portrait.fontPx, 0.01f)
    }

    @Test
    fun viewportAlwaysCoversContainer() {
        val spec = compute(containerWidth = 1080f, containerHeight = 1920f, contentAspect = 2.39f)
        assertEquals(Rect(0f, 0f, 1080f, 1920f), spec.viewport)
        assertEquals(1080f, spec.usableWidth, 0.01f)
    }

    @Test
    fun fontCappedBySmallContentHeight() {
        val spec = compute(containerWidth = 1000f, containerHeight = 1000f, contentAspect = 10f)
        assertEquals(14f, spec.fontPx, 0.01f)
    }

    @Test
    fun fontNeverExceedsUsableHeight() {
        val spec = compute(containerWidth = 1000f, containerHeight = 30f, contentAspect = 0f)
        assertEquals(4.2f, spec.fontPx, 0.01f)
    }

    @Test
    fun sizeScaleAppliedToFont() {
        val spec = compute(containerWidth = 1000f, containerHeight = 900f, sizeScale = 1.5f)
        assertEquals(63f, spec.fontPx, 0.01f)
    }

    @Test
    fun insetsStayFixedOnTallContainer() {
        val spec = compute(
            containerWidth = 1920f,
            containerHeight = 1080f,
            contentAspect = 2.39f,
            topInsetMaxPx = 50f,
            bottomInsetMaxPx = 60f,
        )
        assertEquals(50f, spec.topInset, 0.01f)
        assertEquals(1080f - 110f, spec.usableHeight, 0.01f)
    }

    @Test
    fun insetsClampedOnTinyContainer() {
        val spec = compute(
            containerWidth = 1000f,
            containerHeight = 100f,
            topInsetMaxPx = 50f,
            bottomInsetMaxPx = 60f,
        )
        assertEquals(12f, spec.topInset, 0.01f)
        assertEquals(73f, spec.usableHeight, 0.01f)
    }

    @Test
    fun lineHeightKeepsMaxLineInsideContainer() {
        val spec = compute(containerWidth = 1000f, containerHeight = 900f, maxLine = 30)
        assertEquals(30f, spec.lineHeight, 0.01f)
    }

    @Test
    fun emptyContainerYieldsNoFont() {
        val spec = compute(containerWidth = 0f, containerHeight = 0f)
        assertEquals(0f, spec.fontPx, 0.01f)
        assertEquals(0f, spec.lineHeight, 0.01f)
        assertEquals(0f, spec.usableHeight, 0.01f)
    }

    private fun compute(
        containerWidth: Float,
        containerHeight: Float,
        contentAspect: Float = 0f,
        horizontalMarginPx: Float = 0f,
        topInsetMaxPx: Float = 0f,
        bottomInsetMaxPx: Float = 0f,
        baseFontPx: Float = 42f,
        sizeScale: Float = 1f,
        maxLine: Int = 0,
    ): DanmuMetrics.Spec = DanmuMetrics.compute(
        containerWidth = containerWidth,
        containerHeight = containerHeight,
        contentAspect = contentAspect,
        horizontalMarginPx = horizontalMarginPx,
        topInsetMaxPx = topInsetMaxPx,
        bottomInsetMaxPx = bottomInsetMaxPx,
        baseFontPx = baseFontPx,
        sizeScale = sizeScale,
        maxLine = maxLine,
    )
}
