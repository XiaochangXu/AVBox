package com.github.avbox.osc.ui.platform

import android.graphics.Bitmap
import android.os.Build
import coil3.Image
import coil3.toBitmap

actual fun isBlurSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

actual fun isOverlayBlurSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

actual fun isLensSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

actual fun imageSamplePixels(image: Image?, size: Int): IntArray? = runCatching {
    if (image == null || size <= 0) return null
    val raw = image.toBitmap()
    val source = if (raw.config == Bitmap.Config.HARDWARE) {
        raw.copy(Bitmap.Config.ARGB_8888, false) ?: return null
    } else {
        raw
    }
    try {
        val scaled = Bitmap.createScaledBitmap(source, size, size, false)
        try {
            val pixels = IntArray(size * size)
            scaled.getPixels(pixels, 0, size, 0, 0, size, size)
            pixels
        } finally {
            if (scaled !== source) scaled.recycle()
        }
    } finally {
        if (source !== raw) source.recycle()
    }
}.getOrNull()
