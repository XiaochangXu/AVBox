package com.github.avbox.osc.ui.components

import coil3.Image
import com.github.avbox.osc.ui.platform.imageSamplePixels
import com.materialkolor.quantize.QuantizerCelebi
import com.materialkolor.score.Score
import kotlin.math.roundToInt

private const val SAMPLE_SIZE = 24
private const val MAX_QUANTIZED_COLORS = 128
private const val TOP_ROWS_MIN = 2

internal fun pickSeedColor(pixels: IntArray): Int? {
    if (pixels.isEmpty()) return null
    val quantized = QuantizerCelebi.quantize(pixels, MAX_QUANTIZED_COLORS)
    if (quantized.isEmpty()) return null
    return Score.score(quantized, 1, 0, true).firstOrNull()?.takeIf { it != 0 }
}

internal fun averageTopLuminance(pixels: IntArray, sampleSize: Int, rows: Int): Float? {
    if (sampleSize <= 0) return null
    val usableRows = rows.coerceIn(1, sampleSize)
    val limit = usableRows * sampleSize
    if (pixels.size < limit) return null
    var sum = 0.0
    var count = 0
    for (index in 0 until limit) {
        val pixel = pixels[index]
        if (((pixel ushr 24) and 0xFF) == 0) continue
        val r = (pixel shr 16) and 0xFF
        val g = (pixel shr 8) and 0xFF
        val b = pixel and 0xFF
        sum += 0.2126 * r + 0.7152 * g + 0.0722 * b
        count++
    }
    if (count == 0) return null
    return (sum / count / 255.0).toFloat()
}

data class ImagePaletteSample(val seedArgb: Int?, val topLuminance: Float?)

object ImagePalette {

    fun seedOf(image: Image?): Int? = runCatching {
        val pixels = imageSamplePixels(image, SAMPLE_SIZE) ?: return null
        pickSeedColor(pixels)
    }.getOrNull()

    fun sampleOf(image: Image?, topRows: Int): ImagePaletteSample? = runCatching {
        val pixels = imageSamplePixels(image, SAMPLE_SIZE) ?: return null
        ImagePaletteSample(pickSeedColor(pixels), averageTopLuminance(pixels, SAMPLE_SIZE, topRows))
    }.getOrNull()

    fun topRowsFor(heightFraction: Float): Int =
        (heightFraction * SAMPLE_SIZE).roundToInt().coerceIn(TOP_ROWS_MIN, SAMPLE_SIZE)
}
