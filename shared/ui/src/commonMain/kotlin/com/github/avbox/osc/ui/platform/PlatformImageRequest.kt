package com.github.avbox.osc.ui.platform

import androidx.compose.ui.text.PlatformTextStyle
import coil3.request.ImageRequest

expect fun ImageRequest.Builder.fadeTransition(): ImageRequest.Builder

expect fun ImageRequest.Builder.noTransition(): ImageRequest.Builder

expect fun platformTextStyleNoFontPadding(): PlatformTextStyle?
