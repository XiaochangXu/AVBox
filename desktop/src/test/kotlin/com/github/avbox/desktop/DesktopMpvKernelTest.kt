package com.github.avbox.desktop

import com.github.avbox.osc.util.KV
import com.github.avbox.shared.core.PlatformEnv
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Before
import org.junit.Test
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

class DesktopMpvKernelTest {

    private val root = File(System.getProperty("java.io.tmpdir"), "avbox-mpv-kernel-" + System.nanoTime())

    @Before
    fun setUp() {
        DesktopPlatformEnv.install(root)
        KV.install(PlatformEnv.current().store)
    }

    @After
    fun tearDown() {
        root.deleteRecursively()
    }

    @Test
    fun rendersFramesAndStopsEventThread() {
        Assume.assumeTrue(
            "需要 libmpv-2.dll（tools/prepare-mpv.ps1 准备，或用 AVBOX_MPV 覆盖路径）",
            DesktopMpv.libraryFile() != null,
        )
        val frames = AtomicInteger()
        val restarted = AtomicInteger()
        val duration = AtomicLong(0)
        val lastError = AtomicInteger(Int.MIN_VALUE)
        val lastSnapshot = AtomicReference<DesktopMpvKernel.Snapshot?>(null)
        val kernel = DesktopMpvKernel.open(
            object : DesktopMpvKernel.Listener {

                override fun onFileLoaded() = Unit

                override fun onPlaybackRestart() {
                    restarted.incrementAndGet()
                }

                override fun onEndFile(reason: Int, error: Int) {
                    lastError.set(error)
                }

                override fun onTick(snapshot: DesktopMpvKernel.Snapshot) {
                    lastSnapshot.set(snapshot)
                    if (snapshot.durationMs > 0) duration.set(snapshot.durationMs)
                }

                override fun onShutdown() = Unit
            },
            audioOnly = true,
        )
        assertTrue("内核创建失败（error=${lastError.get()}）", kernel != null)
        val active = requireNotNull(kernel)
        val host = active.createRenderHost { frames.incrementAndGet() }
        assertTrue("渲染宿主创建失败", host != null)
        javax.swing.SwingUtilities.invokeAndWait { host?.requestSurface(BOX_WIDTH, BOX_HEIGHT, BOX_WIDTH, BOX_HEIGHT) }
        try {
            active.load(SOURCE, emptyMap(), 0)
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(25)
            while (System.nanoTime() < deadline && !ready(frames, restarted, duration)) {
                Thread.sleep(POLL_MILLIS)
            }
            assertTrue("未收到 MPV_EVENT_PLAYBACK_RESTART", restarted.get() > 0)
            assertTrue("未渲染出帧：${frames.get()}", frames.get() >= MIN_FRAMES)
            assertTrue("duration 未读到正数：${duration.get()}", duration.get() > 0)
            active.setPaused(true)
            val pauseDeadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
            while (System.nanoTime() < pauseDeadline && lastSnapshot.get()?.paused != true) {
                Thread.sleep(POLL_MILLIS)
            }
            assertTrue("暂停未被内核确认", lastSnapshot.get()?.paused == true)
            assertTrue("暂停被误判成缓冲：${lastSnapshot.get()}", lastSnapshot.get()?.buffering == false)
            active.setPaused(false)
        } finally {
            host?.close()
            active.close()
        }
        val alive = Thread.getAllStackTraces().keys.any { it.name == "mpv-event-pump" && it.isAlive }
        assertTrue("mpv 事件线程未退出", !alive)
    }

    private fun ready(frames: AtomicInteger, restarted: AtomicInteger, duration: AtomicLong): Boolean =
        frames.get() >= MIN_FRAMES && restarted.get() > 0 && duration.get() > 0L

    private companion object {

        private const val SOURCE = "av://lavfi:testsrc=size=320x240:rate=30:duration=8"

        private const val MIN_FRAMES = 5

        private const val BOX_WIDTH = 320

        private const val BOX_HEIGHT = 240

        private const val POLL_MILLIS = 50L
    }
}
