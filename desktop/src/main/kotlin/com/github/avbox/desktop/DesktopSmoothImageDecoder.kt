package com.github.avbox.desktop

import coil3.ImageLoader
import coil3.annotation.ExperimentalCoilApi
import coil3.asImage
import coil3.decode.DecodeResult
import coil3.decode.DecodeUtils
import coil3.decode.Decoder
import coil3.decode.ImageSource
import coil3.fetch.SourceFetchResult
import coil3.request.Options
import coil3.request.maxBitmapSize
import coil3.size.Precision
import coil3.util.IntPair
import okio.use
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.Image
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode

internal class DesktopSmoothImageDecoder(
    private val source: ImageSource,
    private val options: Options,
) : Decoder {

    override suspend fun decode(): DecodeResult {
        val image = Image.makeFromEncoded(source.source().use { it.readByteArray() })
        try {
            val target = scaledSize(image.width, image.height)
            if (target.first == image.width && target.second == image.height) {
                return DecodeResult(Bitmap.makeFromImage(image).asImage(), false)
            }
            val bitmap = Bitmap()
            bitmap.allocN32Pixels(target.first, target.second)
            Canvas(bitmap).use { canvas ->
                canvas.drawImageRect(
                    image,
                    Rect.makeWH(image.width.toFloat(), image.height.toFloat()),
                    Rect.makeWH(target.first.toFloat(), target.second.toFloat()),
                    SamplingMode.MITCHELL,
                    null,
                    false,
                )
            }
            bitmap.setImmutable()
            return DecodeResult(bitmap.asImage(), true)
        } finally {
            image.close()
        }
    }

    @OptIn(ExperimentalCoilApi::class)
    private fun scaledSize(srcWidth: Int, srcHeight: Int): IntPair {
        val dst = DecodeUtils.computeDstSize(
            srcWidth,
            srcHeight,
            options.size,
            options.scale,
            options.maxBitmapSize,
        )
        var multiplier = DecodeUtils.computeSizeMultiplier(
            srcWidth,
            srcHeight,
            dst.first,
            dst.second,
            options.scale,
            options.maxBitmapSize,
        )
        if (options.precision == Precision.INEXACT) multiplier = multiplier.coerceAtMost(1.0)
        return IntPair(
            (multiplier * srcWidth).toInt().coerceAtLeast(1),
            (multiplier * srcHeight).toInt().coerceAtLeast(1),
        )
    }

    class Factory : Decoder.Factory {

        override fun create(result: SourceFetchResult, options: Options, imageLoader: ImageLoader): Decoder? =
            if (result.source.isStaticStillImage()) DesktopSmoothImageDecoder(result.source, options) else null
    }
}

private fun ImageSource.isStaticStillImage(): Boolean {
    val header = runCatching { source().peek().use { it.readByteArray(HEADER_BYTES) } }.getOrNull() ?: return false
    if (header.size >= 3 && header[0] == JPEG_MAGIC_0 && header[1] == JPEG_MAGIC_1) return true
    return header.size >= 8 && header[0] == PNG_MAGIC_0 && header[1] == PNG_MAGIC_1 &&
        header[2] == PNG_MAGIC_2 && header[3] == PNG_MAGIC_3
}

private const val HEADER_BYTES = 16L

private val JPEG_MAGIC_0 = 0xFF.toByte()

private val JPEG_MAGIC_1 = 0xD8.toByte()

private val PNG_MAGIC_0 = 0x89.toByte()

private val PNG_MAGIC_1 = 0x50.toByte()

private val PNG_MAGIC_2 = 0x4E.toByte()

private val PNG_MAGIC_3 = 0x47.toByte()
