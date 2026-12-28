package com.github.avbox.osc.ui.theme

import androidx.compose.foundation.shape.CornerSize
import androidx.compose.material3.ButtonShapes
import androidx.compose.ui.unit.dp

val PressMorphCornerRadius = 8.dp

val PressMorphButtonShapes = ButtonShapes(
    shape = continuousCapsule(),
    pressedShape = continuousRoundedRectangle(CornerSize(PressMorphCornerRadius)),
)
