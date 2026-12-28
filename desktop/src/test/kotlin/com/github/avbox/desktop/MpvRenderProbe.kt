package com.github.avbox.desktop

import com.sun.jna.Memory
import com.sun.jna.Pointer
import java.awt.image.BufferedImage

internal object MpvRenderProbe {

    const val PARAM_API_TYPE = 1
    const val PARAM_SW_SIZE = 17
    const val PARAM_SW_FORMAT = 18
    const val PARAM_SW_STRIDE = 19
    const val PARAM_SW_POINTER = 20
    const val UPDATE_FRAME = 1L
    const val API_TYPE_SW = "sw"
    const val SW_FORMAT = "rgb0"

    private const val PARAM_BYTES = 16L
    private const val BYTES_PER_PIXEL = 4
    private const val SAMPLE_STEP = 3

    private val apiTypeMemory: Memory = utf8(API_TYPE_SW)

    fun createParams(): Memory = paramBlock(PARAM_API_TYPE to apiTypeMemory)

    fun utf8(text: String): Memory {
        val bytes = text.toByteArray(Charsets.UTF_8)
        val memory = Memory((bytes.size + 1).toLong())
        memory.write(0L, bytes, 0, bytes.size)
        memory.setByte(bytes.size.toLong(), 0)
        return memory
    }

    fun paramBlock(vararg entries: Pair<Int, Pointer?>): Memory {
        val memory = Memory(PARAM_BYTES * (entries.size + 1))
        entries.forEachIndexed { index, entry ->
            val base = PARAM_BYTES * index
            memory.setInt(base, entry.first)
            memory.setPointer(base + 8, entry.second)
        }
        val tail = PARAM_BYTES * entries.size
        memory.setInt(tail, 0)
        memory.setPointer(tail + 8, null)
        return memory
    }

    class SwTarget(val width: Int, val height: Int) {

        val size: Memory = Memory(8).apply {
            setInt(0L, width)
            setInt(4L, height)
        }

        val format: Memory = utf8(SW_FORMAT)

        val stride: Memory = Memory(8).apply { setLong(0L, width.toLong() * BYTES_PER_PIXEL) }

        val buffer: Memory = Memory(width.toLong() * BYTES_PER_PIXEL * height)

        val params: Memory = paramBlock(
            PARAM_SW_SIZE to size,
            PARAM_SW_FORMAT to format,
            PARAM_SW_STRIDE to stride,
            PARAM_SW_POINTER to buffer
        )

        fun strideBytes(): Int = stride.getLong(0).toInt().takeIf { it > 0 } ?: (width * BYTES_PER_PIXEL)

        fun toImage(): BufferedImage {
            val rowBytes = strideBytes()
            val image = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
            val row = IntArray(width)
            for (y in 0 until height) {
                val base = y.toLong() * rowBytes
                for (x in 0 until width) {
                    val offset = base + x.toLong() * BYTES_PER_PIXEL
                    val r = buffer.getByte(offset).toInt() and 0xFF
                    val g = buffer.getByte(offset + 1).toInt() and 0xFF
                    val b = buffer.getByte(offset + 2).toInt() and 0xFF
                    row[x] = (r shl 16) or (g shl 8) or b
                }
                image.raster.setDataElements(0, y, width, 1, row)
            }
            return image
        }
    }

    fun sampledColors(image: BufferedImage): Int {
        val colors = HashSet<Int>()
        var y = 0
        while (y < image.height) {
            var x = 0
            while (x < image.width) {
                colors += image.getRGB(x, y)
                x += SAMPLE_STEP
            }
            y += SAMPLE_STEP
        }
        return colors.size
    }
}
