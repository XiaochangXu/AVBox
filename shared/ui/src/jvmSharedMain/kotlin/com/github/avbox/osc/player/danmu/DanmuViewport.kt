package com.github.avbox.osc.player.danmu

import androidx.compose.ui.geometry.Rect

object DanmuViewport {

    fun inset(containerWidth: Float, containerHeight: Float, aspect: Float): Rect {
        if (containerWidth <= 0f || containerHeight <= 0f) return Rect.Zero
        if (!aspect.isFinite() || aspect <= 0f) {
            return Rect(0f, 0f, containerWidth, containerHeight)
        }
        val containerAspect = containerWidth / containerHeight
        if (containerAspect > aspect) {
            val width = containerHeight * aspect
            val left = (containerWidth - width) / 2f
            return Rect(left, 0f, left + width, containerHeight)
        }
        val height = containerWidth / aspect
        val top = (containerHeight - height) / 2f
        return Rect(0f, top, containerWidth, top + height)
    }
}
