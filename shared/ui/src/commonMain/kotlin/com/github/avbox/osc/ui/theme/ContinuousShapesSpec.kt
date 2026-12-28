package com.github.avbox.osc.ui.theme

import androidx.compose.foundation.shape.CornerSize
import androidx.compose.ui.graphics.Shape

expect fun continuousRoundedRectangle(
    topStart: CornerSize,
    topEnd: CornerSize,
    bottomEnd: CornerSize,
    bottomStart: CornerSize,
): Shape

expect fun continuousRoundedRectangle(radius: CornerSize): Shape

expect fun continuousCapsule(): Shape
