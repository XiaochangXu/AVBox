package com.github.avbox.osc.ui.theme

import androidx.compose.foundation.shape.CornerSize
import androidx.compose.ui.graphics.Shape
import com.kyant.capsule.ContinuousCapsule
import com.kyant.capsule.ContinuousRoundedRectangle

actual fun continuousRoundedRectangle(
    topStart: CornerSize,
    topEnd: CornerSize,
    bottomEnd: CornerSize,
    bottomStart: CornerSize,
): Shape = ContinuousRoundedRectangle(
    topStart = topStart,
    topEnd = topEnd,
    bottomEnd = bottomEnd,
    bottomStart = bottomStart,
)

actual fun continuousRoundedRectangle(radius: CornerSize): Shape = ContinuousRoundedRectangle(radius)

actual fun continuousCapsule(): Shape = ContinuousCapsule()
