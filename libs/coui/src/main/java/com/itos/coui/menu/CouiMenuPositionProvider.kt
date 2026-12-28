package com.itos.coui.menu

import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/** 布局锚点沿用 AndroidX Below，触点锚点横向居中并避开窗口边缘。 */
internal class CouiMenuPositionProvider(offset: DpOffset, density: Density) {
    private val offsetX = with(density) { offset.x.roundToPx() }
    private val offsetY = with(density) { offset.y.roundToPx() }
    private val horizontalMargin = with(density) { 8.dp.roundToPx() }
    private val verticalMargin = with(density) { 48.dp.roundToPx() }
    private val editorAnchorGap = with(density) { 8.dp.toPx().toInt() }

    fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize,
        layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
        val rtl = layoutDirection == LayoutDirection.Rtl
        val width = popupContentSize.width
        val height = popupContentSize.height
        val xCandidates = intArrayOf(
            if (rtl) anchorBounds.right - width else anchorBounds.left,
            if (rtl) anchorBounds.left else anchorBounds.right - width,
            if (anchorBounds.center.x < windowSize.width / 2) 0 else windowSize.width - width,
        )
        val yCandidates = intArrayOf(
            anchorBounds.bottom,
            anchorBounds.top - height,
            anchorBounds.top - Alignment.CenterVertically.align(0, height),
            if (anchorBounds.center.y < windowSize.height / 2) 0 else windowSize.height - height,
        )
        return IntOffset(
            position(xCandidates, offsetX * if (rtl) -1 else 1, width, windowSize.width, horizontalMargin),
            position(yCandidates, offsetY, height, windowSize.height, verticalMargin),
        )
    }

    fun calculateTouchX(
        touchX: Int,
        windowWidth: Int,
        visibleBounds: IntRect,
        layoutDirection: LayoutDirection,
        menuWidth: Int,
    ): Int {
        val minLeft = maxOf(visibleBounds.left, horizontalMargin)
        val maxLeft = minOf(visibleBounds.right, windowWidth - horizontalMargin) - menuWidth
        if (maxLeft < minLeft) return visibleBounds.center.x - menuWidth / 2

        val horizontalOffset = if (layoutDirection == LayoutDirection.Rtl) -offsetX else offsetX
        return (touchX - menuWidth / 2 + horizontalOffset).coerceIn(minLeft, maxLeft)
    }

    fun calculateEditorButtonPosition(
        anchor: IntRect,
        frame: IntRect,
        menu: IntSize,
        layoutDirection: LayoutDirection = LayoutDirection.Ltr,
    ): IntOffset {
        val rtl = layoutDirection == LayoutDirection.Rtl
        val baseX = if (menu.width > frame.width) frame.center.x - menu.width / 2
            else (anchor.center.x - menu.width / 2).coerceIn(frame.left, frame.right - menu.width)
        val maxX = (frame.right - menu.width).coerceAtLeast(frame.left)
        val x = (baseX + if (rtl) -offsetX else offsetX).coerceIn(frame.left, maxX)
        val below = maxOf(frame.top, anchor.bottom + editorAnchorGap)
        val above = minOf(frame.bottom, anchor.top - editorAnchorGap) - menu.height
        val baseY = when {
            below + menu.height <= frame.bottom -> below
            above >= frame.top -> above
            else -> frame.top
        }
        val maxY = (frame.bottom - menu.height).coerceAtLeast(frame.top)
        val y = (baseY + offsetY).coerceIn(frame.top, maxY)
        return IntOffset(x, y)
    }

    private fun position(candidates: IntArray, offset: Int, size: Int, window: Int, margin: Int): Int {
        for (candidate in candidates) {
            val value = candidate + offset
            if (value >= margin && value + size <= window - margin) return value
        }
        return if (size >= window - 2 * margin) Alignment.CenterVertically.align(size, window)
        else (candidates.last() + offset).coerceIn(margin, window - margin - size)
    }
}
