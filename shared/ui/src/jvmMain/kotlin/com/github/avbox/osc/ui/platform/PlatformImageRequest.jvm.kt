package com.github.avbox.osc.ui.platform

import androidx.compose.ui.text.PlatformTextStyle
import coil3.request.ImageRequest
import coil3.request.crossfade

actual fun ImageRequest.Builder.fadeTransition(): ImageRequest.Builder = crossfade(200)

actual fun ImageRequest.Builder.noTransition(): ImageRequest.Builder = this

actual fun platformTextStyleNoFontPadding(): PlatformTextStyle? = null
