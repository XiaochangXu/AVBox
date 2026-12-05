package com.github.avbox.osc.ui.platform

import coil3.Image

expect fun isBlurSupported(): Boolean

expect fun isOverlayBlurSupported(): Boolean

expect fun isLensSupported(): Boolean

expect fun imageSamplePixels(image: Image?, size: Int): IntArray?
