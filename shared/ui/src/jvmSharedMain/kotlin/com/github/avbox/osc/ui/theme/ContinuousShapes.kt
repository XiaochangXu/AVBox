package com.github.avbox.osc.ui.theme

import androidx.compose.foundation.shape.CornerSize
import androidx.compose.ui.unit.dp

val ContinuousSheetTop = continuousRoundedRectangle(
    topStart = CornerSize(36.dp),
    topEnd = CornerSize(36.dp),
    bottomEnd = CornerSize(0.dp),
    bottomStart = CornerSize(0.dp),
)

val ContinuousSheetStart = continuousRoundedRectangle(
    topStart = CornerSize(36.dp),
    topEnd = CornerSize(0.dp),
    bottomEnd = CornerSize(0.dp),
    bottomStart = CornerSize(36.dp),
)

val ContinuousDialog = continuousRoundedRectangle(CornerSize(32.dp))

val ContinuousMenuContainer = continuousRoundedRectangle(CornerSize(22.dp))

val ContinuousMenuItem = continuousRoundedRectangle(CornerSize(18.dp))

val ContinuousPlayerPanel = continuousRoundedRectangle(CornerSize(32.dp))
