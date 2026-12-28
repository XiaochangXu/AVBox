package com.github.avbox.desktop

import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class DesktopFrameSinkTest {

    @Test
    fun installPixelsCopiesSourceBuffer() {
        val bitmap = Bitmap().apply {
            allocPixels(ImageInfo(1, 1, ColorType.RGBA_8888, ColorAlphaType.OPAQUE))
        }
        val pixels = byteArrayOf(0x11, 0x22, 0x33, 0x44)
        bitmap.installPixels(pixels)
        pixels[0] = 0x55
        pixels[1] = 0x66
        val color = bitmap.getColor(0, 0)
        assertEquals(0x11, color shr 16 and 0xFF)
        assertEquals(0x22, color shr 8 and 0xFF)
    }

    @Test
    fun publishThenPullReturnsFrame() {
        val sink = DesktopFrameSink()
        sink.requestSurface(SIDE, SIDE, SIDE, SIDE)
        val target = sink.currentTarget()
        assertNotNull(target)
        val buffer = sink.acquireBuffer()
        assertNotNull(buffer)
        sink.publish(requireNotNull(buffer))
        val image = sink.pull()
        assertNotNull(image)
        assertEquals(SIDE, requireNotNull(image).width)
    }

    @Test
    fun pullWithoutFrameKeepsPreviousImage() {
        val sink = DesktopFrameSink()
        sink.requestSurface(SIDE, SIDE, SIDE, SIDE)
        assertNotNull(sink.currentTarget())
        val first = sink.pull()
        assertNotNull(first)
        val second = sink.pull()
        assertNotNull(second)
        assertEquals(requireNotNull(first).width, requireNotNull(second).width)
    }

    @Test
    fun invalidateHidesPreviousFrameUntilNextPublish() {
        val sink = DesktopFrameSink()
        sink.requestSurface(SIDE, SIDE, SIDE, SIDE)
        assertNotNull(sink.currentTarget())
        val first = sink.acquireBuffer()
        assertNotNull(first)
        sink.publish(requireNotNull(first))
        assertNotNull(sink.pull())
        sink.invalidate()
        assertNull(sink.pull())
        val next = sink.acquireBuffer()
        assertNotNull(next)
        sink.publish(requireNotNull(next))
        assertNotNull(sink.pull())
    }

    @Test
    fun invalidateDropsPendingFrame() {
        val sink = DesktopFrameSink()
        sink.requestSurface(SIDE, SIDE, SIDE, SIDE)
        assertNotNull(sink.currentTarget())
        val buffer = sink.acquireBuffer()
        assertNotNull(buffer)
        sink.publish(requireNotNull(buffer))
        sink.invalidate()
        assertNull(sink.pull())
    }

    @Test
    fun resetDropsPendingFrame() {
        val sink = DesktopFrameSink()
        sink.requestSurface(SIDE, SIDE, SIDE, SIDE)
        val target = sink.currentTarget()
        assertNotNull(target)
        sink.reset()
        assertNull(sink.currentTarget())
        assertNull(sink.pull())
    }

    @Test
    fun bufferPoolIsBounded() {
        val sink = DesktopFrameSink()
        sink.requestSurface(SIDE, SIDE, SIDE, SIDE)
        assertNotNull(sink.currentTarget())
        val seen = HashSet<ByteArray>()
        repeat(POOL_PROBE) {
            val buffer = sink.acquireBuffer()
            if (buffer != null) seen.add(buffer)
        }
        assertEquals(POOL_LIMIT, seen.size)
    }

    @Test
    fun repeatedRequestWithSameSizeKeepsTarget() {
        val sink = DesktopFrameSink()
        sink.requestSurface(SIDE, SIDE, SIDE, SIDE)
        val first = sink.currentTarget()
        assertNotNull(first)
        repeat(REQUEST_PROBE) { sink.requestSurface(SIDE, SIDE, SIDE, SIDE) }
        assertSame("同尺寸重复请求不得重建帧缓冲", first, sink.currentTarget())
    }

    @Test
    fun sizeChangeRebuildsTarget() {
        val sink = DesktopFrameSink()
        sink.requestSurface(SIDE, SIDE, SIDE, SIDE)
        val first = sink.currentTarget()
        sink.requestSurface(SIDE * 2, SIDE * 2, SIDE, SIDE)
        val second = sink.currentTarget()
        assertNotSame("尺寸变化必须重建帧缓冲", first, second)
        assertEquals(SIDE * 2, requireNotNull(second).width)
    }

    private companion object {

        private const val SIDE = 64

        private const val POOL_PROBE = 12

        private const val POOL_LIMIT = 4

        private const val REQUEST_PROBE = 600
    }
}
