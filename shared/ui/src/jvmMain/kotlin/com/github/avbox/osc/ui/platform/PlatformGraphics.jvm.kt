package com.github.avbox.osc.ui.platform

import coil3.Image
import com.kyant.backdrop.isRenderEffectSupported
import com.kyant.backdrop.isRuntimeShaderSupported
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo

actual fun isBlurSupported(): Boolean = isRenderEffectSupported()

actual fun isOverlayBlurSupported(): Boolean = false

actual fun isLensSupported(): Boolean = isRuntimeShaderSupported()

actual fun imageSamplePixels(image: Image?, size: Int): IntArray? = runCatching {
    if (image == null || size <= 0) return null
    val info = ImageInfo(size, size, ColorType.RGBA_8888, ColorAlphaType.UNPREMUL)
    val bitmap = Bitmap()
    if (!bitmap.allocPixels(info)) return null
    val canvas = Canvas(bitmap)
    if (image.width <= 0 || image.height <= 0) return null
    canvas.scale(size.toFloat() / image.width, size.toFloat() / image.height)
    image.draw(canvas)
    val bytes = bitmap.readPixels(info, size * 4) ?: return null
    val pixels = IntArray(size * size)
    var offset = 0
    for (index in pixels.indices) {
        val r = bytes[offset].toInt() and 0xFF
        val g = bytes[offset + 1].toInt() and 0xFF
        val b = bytes[offset + 2].toInt() and 0xFF
        val a = bytes[offset + 3].toInt() and 0xFF
        pixels[index] = (a shl 24) or (r shl 16) or (g shl 8) or b
        offset += 4
    }
    pixels
}.getOrNull()
