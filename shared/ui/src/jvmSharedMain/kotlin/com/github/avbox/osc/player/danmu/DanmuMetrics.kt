package com.github.avbox.osc.player.danmu

import androidx.compose.ui.geometry.Rect
import kotlin.math.max
import kotlin.math.min

object DanmuMetrics {

    const val BASE_FONT_SP = 24f

    data class Spec(
        val viewport: Rect,
        val topInset: Float,
        val usableWidth: Float,
        val usableHeight: Float,
        val fontPx: Float,
        val lineHeight: Float,
    )

    fun compute(
        containerWidth: Float,
        containerHeight: Float,
        contentAspect: Float,
        horizontalMarginPx: Float,
        topInsetMaxPx: Float,
        bottomInsetMaxPx: Float,
        baseFontPx: Float,
        sizeScale: Float,
        maxLine: Int,
    ): Spec {
        val viewport = Rect(0f, 0f, containerWidth, containerHeight)
        if (containerWidth <= 0f || containerHeight <= 0f) {
            return Spec(viewport, 0f, 0f, 0f, 0f, 0f)
        }
        val content = DanmuViewport.inset(containerWidth, containerHeight, contentAspect)
        val contentHeight = if (content.height > 0f) content.height else containerHeight
        val topInset = min(topInsetMaxPx, containerHeight * TOP_INSET_RATIO)
        val bottomInset = min(bottomInsetMaxPx, containerHeight * BOTTOM_INSET_RATIO)
        val usableWidth = (containerWidth - horizontalMarginPx * 2f).coerceAtLeast(0f)
        val usableHeight = (containerHeight - topInset - bottomInset).coerceAtLeast(0f)
        if (usableHeight <= MIN_USABLE_PX) {
            return Spec(viewport, topInset, usableWidth, usableHeight, 0f, 0f)
        }
        val scale = if (sizeScale.isFinite() && sizeScale > 0f) sizeScale else 1f
        val desired = max(baseFontPx, 0f) * scale
        val fontPx = min(desired, contentHeight * MAX_FONT_RATIO).coerceAtMost(usableHeight)
        val lineHeight = if (maxLine > 0) {
            min(fontPx * LINE_HEIGHT_RATIO, usableHeight / maxLine)
        } else {
            fontPx * LINE_HEIGHT_RATIO
        }
        return Spec(viewport, topInset, usableWidth, usableHeight, fontPx, lineHeight)
    }

    private const val LINE_HEIGHT_RATIO = 1.35f

    private const val TOP_INSET_RATIO = 0.12f

    private const val BOTTOM_INSET_RATIO = 0.15f

    private const val MAX_FONT_RATIO = 0.14f

    private const val MIN_USABLE_PX = 1f
}
