package com.github.avbox.osc.ui.platform

import androidx.compose.ui.text.PlatformTextStyle
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.request.transitionFactory
import coil3.transition.Transition

actual fun ImageRequest.Builder.fadeTransition(): ImageRequest.Builder = crossfade(true)

actual fun ImageRequest.Builder.noTransition(): ImageRequest.Builder =
    transitionFactory(Transition.Factory.NONE)

actual fun platformTextStyleNoFontPadding(): PlatformTextStyle? =
    PlatformTextStyle(includeFontPadding = false)
