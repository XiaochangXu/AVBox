package com.github.avbox.osc.ui.components

import androidx.compose.foundation.shape.CornerSize
import androidx.compose.material3.ButtonShapes
import com.github.avbox.osc.ui.theme.continuousCapsule
import com.github.avbox.osc.ui.theme.continuousRoundedRectangle

val PressMorphButtonShapes = ButtonShapes(
    shape = continuousCapsule(),
    pressedShape = continuousRoundedRectangle(CornerSize(PressMorphCornerRadius)),
)
