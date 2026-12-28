package com.github.avbox.osc.player.danmu

import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Test

class DanmuViewportTest {

    @Test
    fun fullContainerWhenAspectMissing() {
        assertEquals(Rect(0f, 0f, 1000f, 800f), DanmuViewport.inset(1000f, 800f, 0f))
    }

    @Test
    fun fullContainerWhenAspectInvalid() {
        assertEquals(Rect(0f, 0f, 1000f, 800f), DanmuViewport.inset(1000f, 800f, Float.NaN))
    }

    @Test
    fun fullContainerWhenAspectMatches() {
        assertEquals(Rect(0f, 0f, 1000f, 500f), DanmuViewport.inset(1000f, 500f, 2f))
    }

    @Test
    fun letterboxTopBottomForWideContent() {
        val rect = DanmuViewport.inset(1000f, 1000f, 2f)
        assertEquals(0f, rect.left, 0.01f)
        assertEquals(250f, rect.top, 0.01f)
        assertEquals(1000f, rect.right, 0.01f)
        assertEquals(750f, rect.bottom, 0.01f)
    }

    @Test
    fun letterboxLeftRightForTallContent() {
        val rect = DanmuViewport.inset(1000f, 1000f, 0.5f)
        assertEquals(250f, rect.left, 0.01f)
        assertEquals(0f, rect.top, 0.01f)
        assertEquals(750f, rect.right, 0.01f)
        assertEquals(1000f, rect.bottom, 0.01f)
    }

    @Test
    fun zeroContainerReturnsEmptyRect() {
        assertEquals(Rect.Zero, DanmuViewport.inset(0f, 1000f, 2f))
        assertEquals(Rect.Zero, DanmuViewport.inset(1000f, 0f, 2f))
    }
}
