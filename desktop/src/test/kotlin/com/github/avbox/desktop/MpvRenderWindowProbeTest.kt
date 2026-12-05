package com.github.avbox.desktop

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposePanel
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.sun.jna.Pointer
import com.sun.jna.ptr.PointerByReference
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Test
import java.awt.GraphicsEnvironment
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import javax.swing.JFrame
import javax.swing.JWindow
import javax.swing.SwingUtilities

class MpvRenderWindowProbeTest {

    @Test
    fun drawsFramesThroughComposeAndMeasuresThroughput() {
        Assume.assumeTrue(
            "Compose 贴图探针会开窗，置 AVBOX_MPV_RENDER_WINDOW=1 开启",
            System.getenv("AVBOX_MPV_RENDER_WINDOW") == "1"
        )
        Assume.assumeFalse("无显示器环境", GraphicsEnvironment.isHeadless())
        Assume.assumeTrue(
            "需要 libmpv-2.dll（tools/prepare-mpv.ps1 准备，或用 AVBOX_MPV 覆盖路径）",
            MpvProbe.libraryFile() != null
        )

        val frame = mutableStateOf<ImageBitmap?>(null)
        val closed = AtomicBoolean(false)
        val windowRef = java.util.concurrent.atomic.AtomicReference<JWindow>()
        SwingUtilities.invokeAndWait {
            val owner = JFrame()
            owner.isUndecorated = true
            owner.setSize(OWNER_WIDTH, OWNER_HEIGHT)
            owner.setLocation(OWNER_LEFT, OWNER_TOP)
            val window = JWindow(owner)
            val panel = ComposePanel()
            panel.setContent {
                Canvas(Modifier.fillMaxSize()) {
                    val bitmap = frame.value ?: return@Canvas
                    drawImage(
                        bitmap,
                        srcOffset = IntOffset.Zero,
                        srcSize = IntSize(bitmap.width, bitmap.height),
                        dstOffset = IntOffset.Zero,
                        dstSize = IntSize(size.width.toInt(), size.height.toInt())
                    )
                }
            }
            window.contentPane = panel
            window.setSize(SMALL_WIDTH, SMALL_HEIGHT)
            window.setLocationRelativeTo(owner)
            owner.isVisible = true
            window.isVisible = true
            owner.addWindowListener(object : WindowAdapter() {
                override fun windowClosing(event: WindowEvent) {
                    window.dispose()
                    closed.set(true)
                }
            })
            windowRef.set(window)
        }

        val mpv = MpvProbe.load()
        val handle = requireNotNull(mpv.mpv_create()) { "mpv_create 返回空指针" }
        var renderContext: Pointer? = null
        try {
            assertEquals("--config 不被接受", 0, mpv.mpv_set_option_string(handle, "config", "no"))
            assertEquals("--terminal 不被接受", 0, mpv.mpv_set_option_string(handle, "terminal", "no"))
            assertEquals("--vo=libmpv 不被接受", 0, mpv.mpv_set_option_string(handle, "vo", "libmpv"))
            assertEquals("--ao=null 不被接受", 0, mpv.mpv_set_option_string(handle, "ao", "null"))
            assertEquals("--hwdec=no 不被接受", 0, mpv.mpv_set_option_string(handle, "hwdec", "no"))
            assertEquals("mpv_initialize 返回非 0", 0, mpv.mpv_initialize(handle))
            val contextRef = PointerByReference()
            assertEquals(
                "mpv_render_context_create 返回非 0",
                0,
                mpv.mpv_render_context_create(contextRef, handle, MpvRenderProbe.createParams())
            )
            renderContext = requireNotNull(contextRef.value)
            assertEquals(0, mpv.mpv_command(handle, MpvProbe.args("loadfile", SOURCE)))

            var restarted = false
            val startDeadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(START_TIMEOUT_SECONDS)
            while (!restarted && System.nanoTime() < startDeadline) {
                val event = mpv.mpv_wait_event(handle, EVENT_TIMEOUT_SECONDS) ?: break
                if (MpvProbe.eventId(event) == MpvProbe.EVENT_PLAYBACK_RESTART) restarted = true
                mpv.mpv_render_context_update(renderContext)
            }
            assertTrue("${START_TIMEOUT_SECONDS}s 内未收到 MPV_EVENT_PLAYBACK_RESTART", restarted)

            val small = measure(mpv, handle, renderContext, SMALL_WIDTH, SMALL_HEIGHT, frame, closed)
            println(
                "小窗 ${SMALL_WIDTH}x$SMALL_HEIGHT 渲染 ${small.frames} 帧，用时 ${small.elapsedMs} ms，" +
                    "约 ${"%.1f".format(small.fps)} fps，GC ${small.gcRuns} 次，堆增 ${small.heapDeltaBytes / 1024 / 1024} MB"
            )
            val large = measure(mpv, handle, renderContext, LARGE_WIDTH, LARGE_HEIGHT, frame, closed)
            println(
                "全屏 ${LARGE_WIDTH}x$LARGE_HEIGHT 渲染 ${large.frames} 帧，用时 ${large.elapsedMs} ms，" +
                    "约 ${"%.1f".format(large.fps)} fps，GC ${large.gcRuns} 次，堆增 ${large.heapDeltaBytes / 1024 / 1024} MB"
            )

            assertTrue("小窗帧率 ${"%.1f".format(small.fps)} < $MIN_SMALL_FPS", small.fps >= MIN_SMALL_FPS)
            assertTrue("全屏帧率 ${"%.1f".format(large.fps)} < $MIN_LARGE_FPS", large.fps >= MIN_LARGE_FPS)
        } finally {
            renderContext?.let { mpv.mpv_render_context_free(it) }
            mpv.mpv_terminate_destroy(handle)
            windowRef.get()?.let { window ->
                SwingUtilities.invokeAndWait {
                    window.dispose()
                    window.owner?.dispose()
                }
            }
        }
    }

    private fun measure(
        mpv: MpvProbe.Mpv,
        handle: Pointer,
        renderContext: Pointer,
        width: Int,
        height: Int,
        frame: androidx.compose.runtime.MutableState<ImageBitmap?>,
        closed: AtomicBoolean,
    ): Result {
        val target = MpvRenderProbe.SwTarget(width, height)
        val info = ImageInfo(width, height, ColorType.RGB_888X, ColorAlphaType.OPAQUE)
        val strideBytes = target.strideBytes()
        var frames = 0
        val gcBefore = gcCount()
        val heapBefore = usedHeapBytes()
        val started = System.nanoTime()
        val deadline = started + TimeUnit.MILLISECONDS.toNanos(MEASURE_MILLIS)
        while (System.nanoTime() < deadline && !closed.get()) {
            val flags = mpv.mpv_render_context_update(renderContext)
            if ((flags and MpvRenderProbe.UPDATE_FRAME) != 0L) {
                val code = mpv.mpv_render_context_render(renderContext, target.params)
                assertEquals("mpv_render_context_render 返回非 0（$code）", 0, code)
                val pixels = target.buffer.getByteArray(0L, strideBytes * height)
                val bitmap = Image.makeRaster(info, pixels, strideBytes).toComposeImageBitmap()
                frame.value = bitmap
                frames++
            } else {
                Thread.sleep(POLL_MILLIS)
            }
            mpv.mpv_wait_event(handle, EVENT_TIMEOUT_SECONDS)
        }
        val elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started)
        System.gc()
        return Result(frames, elapsedMs, gcCount() - gcBefore, usedHeapBytes() - heapBefore)
    }

    private fun gcCount(): Long = java.lang.management.ManagementFactory
        .getGarbageCollectorMXBeans()
        .sumOf { it.collectionCount.toLong() }

    private fun usedHeapBytes(): Long {
        val runtime = Runtime.getRuntime()
        return runtime.totalMemory() - runtime.freeMemory()
    }

    private data class Result(
        val frames: Int,
        val elapsedMs: Long,
        val gcRuns: Long,
        val heapDeltaBytes: Long,
    ) {
        val fps: Double get() = if (elapsedMs <= 0) 0.0 else frames * 1000.0 / elapsedMs
    }

    private companion object {
        private const val SOURCE = "av://lavfi:testsrc=size=1920x1080:rate=30:duration=120"
        private const val SMALL_WIDTH = 640
        private const val SMALL_HEIGHT = 360
        private const val LARGE_WIDTH = 1920
        private const val LARGE_HEIGHT = 1080
        private const val OWNER_WIDTH = 900
        private const val OWNER_HEIGHT = 560
        private const val OWNER_LEFT = 80
        private const val OWNER_TOP = 80
        private const val START_TIMEOUT_SECONDS = 20L
        private const val EVENT_TIMEOUT_SECONDS = 0.01
        private const val MEASURE_MILLIS = 10_000L
        private const val POLL_MILLIS = 2L
        private const val MIN_SMALL_FPS = 25.0
        private const val MIN_LARGE_FPS = 24.0
    }
}
