package com.github.avbox.desktop

import com.github.avbox.osc.util.AppLog
import com.sun.jna.Pointer

internal class DesktopMpvRenderHost private constructor(
    private val api: DesktopMpv.Mpv,
    private val handle: Pointer,
    onFrameReady: () -> Unit,
) {

    val sink = DesktopFrameSink()

    private var context: Pointer? = null

    private var renderThread: Thread? = null

    @Volatile
    private var running = false

    @Volatile
    private var failureLogged = false

    init {
        sink.onFrameReady = onFrameReady
    }

    fun start(): Boolean {
        val params = DesktopMpv.renderParams()
        val out = com.sun.jna.ptr.PointerByReference()
        val code = api.mpv_render_context_create(out, handle, params)
        if (code != 0) {
            AppLog.e(TAG, "mpv_render_context_create failed: $code", null)
            return false
        }
        context = out.value
        running = true
        val thread = Thread({ renderLoop(requireNotNull(out.value)) }, "mpv-render").apply {
            isDaemon = true
            priority = Thread.NORM_PRIORITY
        }
        renderThread = thread
        thread.start()
        return true
    }

    fun requestSurface(displayWidth: Int, displayHeight: Int, videoWidth: Int, videoHeight: Int) {
        sink.requestSurface(displayWidth, displayHeight, videoWidth, videoHeight)
    }

    fun close() {
        running = false
        renderThread?.let { thread -> runCatching { thread.join(1500) } }
        renderThread = null
        context?.let { ctx -> runCatching { api.mpv_render_context_free(ctx) } }
        context = null
        sink.reset()
    }

    private fun renderLoop(ctx: Pointer) {
        var lastBeatAt = 0L
        var delivered = 0L
        while (running) {
            val now = System.currentTimeMillis()
            if (now - lastBeatAt >= HEARTBEAT_MS) {
                lastBeatAt = now
                if (desktopTraceEnabled) {
                    DesktopCrashLog.trace("render alive frames=" + delivered + " " + DesktopCrashLog.memoryText())
                }
            }
            val flags = try {
                api.mpv_render_context_update(ctx)
            } catch (th: Throwable) {
                AppLog.e(TAG, "mpv_render_context_update failed", th)
                return
            }
            if ((flags and DesktopMpv.RENDER_UPDATE_FRAME) == 0L) {
                sleepQuietly(IDLE_SLEEP_MS)
                continue
            }
            val target = sink.currentTarget()
            if (target == null) {
                sleepQuietly(IDLE_SLEEP_MS)
                continue
            }
            val code = try {
                api.mpv_render_context_render(ctx, target.params)
            } catch (th: Throwable) {
                AppLog.e(TAG, "mpv_render_context_render threw", th)
                return
            }
            if (code != 0) {
                if (!failureLogged) {
                    failureLogged = true
                    AppLog.e(TAG, "mpv_render_context_render failed: $code", null)
                }
                sleepQuietly(IDLE_SLEEP_MS)
                continue
            }
            val buffer = sink.acquireBuffer()
            if (buffer == null) {
                sleepQuietly(BACKLOG_SLEEP_MS)
                continue
            }
            target.readPixels(buffer)
            java.lang.ref.Reference.reachabilityFence(target)
            sink.publish(buffer)
            delivered++
        }
    }

    private fun sleepQuietly(millis: Long) {
        try {
            Thread.sleep(millis)
        } catch (th: InterruptedException) {
            Thread.currentThread().interrupt()
        }
    }

    companion object {

        private const val TAG = "DesktopMpvRender"

        private const val IDLE_SLEEP_MS = 3L

        private const val BACKLOG_SLEEP_MS = 2L

        private const val HEARTBEAT_MS = 2_000L

        fun create(api: DesktopMpv.Mpv, handle: Pointer, onFrameReady: () -> Unit): DesktopMpvRenderHost =
            DesktopMpvRenderHost(api, handle, onFrameReady)
    }
}
