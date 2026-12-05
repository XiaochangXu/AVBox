package com.github.avbox.desktop

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import com.sun.jna.Pointer
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import javax.swing.SwingUtilities

internal class DesktopFrameSink {

    @Volatile
    private var surface: RenderSurface? = null

    @Volatile
    private var stale = false

    private val requested = AtomicReference<MpvSwTarget?>(null)

    private val pending = AtomicReference<ByteArray?>(null)

    private val idle = ConcurrentLinkedQueue<ByteArray>()

    private val allocated = AtomicInteger()

    private val scheduled = AtomicBoolean(false)

    private var pulls = 0

    var onFrameReady: () -> Unit = {}

    fun requestSurface(displayWidth: Int, displayHeight: Int, videoWidth: Int, videoHeight: Int) {
        if (displayWidth <= 0 || displayHeight <= 0) return
        val size = MpvSwTarget.fitSize(displayWidth, displayHeight, videoWidth, videoHeight)
        val current = surface
        if (current != null && current.target.width == size.width && current.target.height == size.height) return
        val queued = requested.get()
        if (queued != null && queued.width == size.width && queued.height == size.height) return
        DesktopCrashLog.trace("render queue " + size.width + "x" + size.height + " " + DesktopCrashLog.memoryText())
        requested.set(MpvSwTarget(size.width, size.height))
    }

    fun currentTarget(): MpvSwTarget? {
        requested.getAndSet(null)?.let { next ->
            surface = RenderSurface(next)
            idle.clear()
            allocated.set(0)
            DesktopCrashLog.note("render surface " + next.width + "x" + next.height)
        }
        return surface?.target
    }

    fun acquireBuffer(): ByteArray? {
        val target = surface?.target ?: return null
        val need = target.byteCount()
        while (true) {
            val buffer = idle.poll() ?: break
            if (buffer.size == need) return buffer
        }
        if (allocated.get() >= MAX_BUFFERS) return null
        val created = ByteArray(need)
        allocated.incrementAndGet()
        DesktopCrashLog.trace("frame buffer alloc=" + allocated.get() + " need=" + need + " " + DesktopCrashLog.memoryText())
        return created
    }

    fun publish(buffer: ByteArray) {
        stale = false
        pending.getAndSet(buffer)?.let { dropped -> recycle(dropped) }
        notifyReady()
    }

    fun invalidate() {
        stale = true
        pending.getAndSet(null)?.let { dropped -> recycle(dropped) }
        notifyReady()
    }

    fun pull(): ImageBitmap? {
        if (stale) return null
        val current = surface ?: return null
        val buffer = pending.getAndSet(null) ?: return current.image
        if (buffer.size == current.target.byteCount()) {
            current.write(buffer)
        }
        recycle(buffer)
        pulls++
        if (pulls % PULL_SAMPLE_INTERVAL == 0) {
            DesktopCrashLog.trace("frame pull n=" + pulls + " " + DesktopCrashLog.memoryText())
        }
        return current.image
    }

    fun reset() {
        requested.set(null)
        pending.set(null)
        surface = null
        stale = false
        idle.clear()
        allocated.set(0)
    }

    private fun recycle(buffer: ByteArray) {
        val need = surface?.target?.byteCount() ?: return
        if (buffer.size == need) idle.offer(buffer)
    }

    private fun notifyReady() {
        if (!scheduled.compareAndSet(false, true)) return
        SwingUtilities.invokeLater {
            scheduled.set(false)
            onFrameReady()
        }
    }

    private class RenderSurface(val target: MpvSwTarget) {

        private val frameInfo = ImageInfo(target.width, target.height, ColorType.RGB_888X, ColorAlphaType.OPAQUE)

        private val bitmap = Bitmap().apply { allocPixels(frameInfo) }

        private val pixelAddress: Long = bitmap.peekPixels()?.addr ?: 0L

        val image: ImageBitmap = bitmap.asComposeImageBitmap()

        fun write(pixels: ByteArray) {
            if (pixelAddress == 0L) return
            Pointer(pixelAddress).write(0, pixels, 0, minOf(pixels.size, target.byteCount()))
            bitmap.notifyPixelsChanged()
        }
    }

    private companion object {

        private const val MAX_BUFFERS = 4

        private const val PULL_SAMPLE_INTERVAL = 60
    }
}
