package com.github.avbox.desktop

import com.sun.jna.Pointer
import com.sun.jna.ptr.LongByReference
import com.sun.jna.ptr.PointerByReference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Test
import java.io.File
import java.util.concurrent.TimeUnit
import javax.imageio.ImageIO

class MpvRenderProbeTest {

    @Test
    fun rendersFramesIntoMemory() {
        Assume.assumeTrue(
            "需要 libmpv-2.dll（tools/prepare-mpv.ps1 准备，或用 AVBOX_MPV 覆盖路径）",
            MpvProbe.libraryFile() != null
        )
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
                "mpv_render_context_create 返回非 0（sw 渲染上下文创建失败）",
                0,
                mpv.mpv_render_context_create(contextRef, handle, MpvRenderProbe.createParams())
            )
            renderContext = requireNotNull(contextRef.value) { "mpv_render_context_create 未写出上下文指针" }
            assertEquals(
                "loadfile 命令被拒绝",
                0,
                mpv.mpv_command(handle, MpvProbe.args("loadfile", SOURCE))
            )

            var restarted = false
            var fileLoaded = false
            var endError = Int.MIN_VALUE
            val startDeadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(START_TIMEOUT_SECONDS)
            while (!restarted && System.nanoTime() < startDeadline) {
                val event = mpv.mpv_wait_event(handle, EVENT_TIMEOUT_SECONDS) ?: break
                when (MpvProbe.eventId(event)) {
                    MpvProbe.EVENT_PLAYBACK_RESTART -> restarted = true
                    MpvProbe.EVENT_FILE_LOADED -> fileLoaded = true
                    MpvProbe.EVENT_END_FILE -> endError = MpvProbe.eventError(event)
                }
                mpv.mpv_render_context_update(renderContext)
            }
            Assume.assumeTrue(
                "当前 libmpv 不支持 lavfi 源（mpv error=$endError），跳过而非失败",
                endError == Int.MIN_VALUE || fileLoaded
            )
            assertTrue("${START_TIMEOUT_SECONDS}s 内未收到 MPV_EVENT_PLAYBACK_RESTART", restarted)

            var width = 0
            var height = 0
            val sizeDeadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(SIZE_TIMEOUT_SECONDS)
            while (width <= 0 && System.nanoTime() < sizeDeadline) {
                width = readLongOrNull(mpv, handle, "width")?.toInt() ?: 0
                height = readLongOrNull(mpv, handle, "height")?.toInt() ?: 0
                if (width <= 0) {
                    mpv.mpv_render_context_update(renderContext)
                    mpv.mpv_wait_event(handle, EVENT_TIMEOUT_SECONDS)
                    Thread.sleep(POLL_MILLIS)
                }
            }
            assertTrue("${SIZE_TIMEOUT_SECONDS}s 内未读到视频尺寸：${width}x$height", width > 0 && height > 0)

            val target = MpvRenderProbe.SwTarget(width, height)
            var frames = 0
            val renderDeadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(RENDER_TIMEOUT_SECONDS)
            while (frames < MIN_FRAMES && System.nanoTime() < renderDeadline) {
                val flags = mpv.mpv_render_context_update(renderContext)
                if ((flags and MpvRenderProbe.UPDATE_FRAME) != 0L) {
                    val code = mpv.mpv_render_context_render(renderContext, target.params)
                    assertEquals("mpv_render_context_render 返回非 0（$code）", 0, code)
                    frames++
                } else {
                    Thread.sleep(POLL_MILLIS)
                }
                mpv.mpv_wait_event(handle, EVENT_TIMEOUT_SECONDS)
            }
            assertTrue("${RENDER_TIMEOUT_SECONDS}s 内没有渲染出任何帧", frames > 0)

            val stride = target.strideBytes()
            println("视频尺寸=${width}x$height 渲染帧数=$frames stride=$stride（每像素 $BYTES_PER_PIXEL B）")
            assertTrue("stride 小于 width*4：$stride < ${width * BYTES_PER_PIXEL}", stride >= width * BYTES_PER_PIXEL)

            val image = target.toImage()
            val colors = MpvRenderProbe.sampledColors(image)
            println("抽样颜色数=$colors")
            assertTrue("渲染结果近乎单色（颜色数=$colors），帧可能为空或黑屏", colors > MIN_DISTINCT_COLORS)

            val output = File(OUTPUT_PATH)
            output.parentFile?.mkdirs()
            ImageIO.write(image, "png", output)
            println("抽帧已写入 ${output.absolutePath}（${output.length()} B）")
        } finally {
            renderContext?.let { mpv.mpv_render_context_free(it) }
            mpv.mpv_terminate_destroy(handle)
        }
    }

    private fun readLongOrNull(mpv: MpvProbe.Mpv, handle: Pointer, name: String): Long? {
        val value = LongByReference()
        val code = mpv.mpv_get_property(handle, name, MpvProbe.FORMAT_INT64, value.pointer)
        return if (code == 0) value.value else null
    }

    private companion object {
        private const val SOURCE = "av://lavfi:testsrc=size=320x240:rate=30:duration=5"
        private const val OUTPUT_PATH = "build/mpv-probe/frame.png"
        private const val BYTES_PER_PIXEL = 4
        private const val START_TIMEOUT_SECONDS = 20L
        private const val SIZE_TIMEOUT_SECONDS = 10L
        private const val RENDER_TIMEOUT_SECONDS = 20L
        private const val EVENT_TIMEOUT_SECONDS = 0.05
        private const val POLL_MILLIS = 5L
        private const val MIN_FRAMES = 5
        private const val MIN_DISTINCT_COLORS = 20
    }
}
