package com.github.avbox.osc.ui.theme

import androidx.compose.foundation.shape.CornerSize
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedCornerStyle
import com.kyant.shapes.UnevenRoundedRectangle

private class ContinuousRect(
    private val topStart: CornerSize,
    private val topEnd: CornerSize,
    private val bottomEnd: CornerSize,
    private val bottomStart: CornerSize,
) : Shape {

    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        return UnevenRoundedRectangle(
            topStart = cornerDp(topStart, size, density),
            topEnd = cornerDp(topEnd, size, density),
            bottomEnd = cornerDp(bottomEnd, size, density),
            bottomStart = cornerDp(bottomStart, size, density),
            style = RoundedCornerStyle.Continuous,
        ).createOutline(size, layoutDirection, density)
    }

    private fun cornerDp(corner: CornerSize, size: Size, density: Density): Dp =
        with(density) { corner.toPx(size, density).toDp() }
}

actual fun continuousRoundedRectangle(
    topStart: CornerSize,
    topEnd: CornerSize,
    bottomEnd: CornerSize,
    bottomStart: CornerSize,
): Shape = ContinuousRect(topStart, topEnd, bottomEnd, bottomStart)

actual fun continuousRoundedRectangle(radius: CornerSize): Shape =
    ContinuousRect(radius, radius, radius, radius)

actual fun continuousCapsule(): Shape = Capsule(RoundedCornerStyle.Continuous)
