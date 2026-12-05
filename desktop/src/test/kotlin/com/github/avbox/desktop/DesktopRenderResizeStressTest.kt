package com.github.avbox.desktop

import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Test
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class DesktopRenderResizeStressTest {

    @Test
    fun survivesRepeatedSurfaceSwaps() {
        Assume.assumeTrue(
            "需要 libmpv-2.dll（tools/prepare-mpv.ps1 准备，或用 AVBOX_MPV 覆盖路径）",
            DesktopMpv.libraryFile() != null,
        )
        val frames = AtomicInteger()
        val kernel = DesktopMpvKernel.open(
            object : DesktopMpvKernel.Listener {

                override fun onFileLoaded() = Unit

                override fun onPlaybackRestart() = Unit

                override fun onEndFile(reason: Int, error: Int) = Unit

                override fun onTick(snapshot: DesktopMpvKernel.Snapshot) = Unit

                override fun onShutdown() = Unit
            },
        )
        assertTrue("内核创建失败", kernel != null)
        val active = requireNotNull(kernel)
        val host = active.createRenderHost { frames.incrementAndGet() }
        assertTrue("渲染宿主创建失败", host != null)
        val render = requireNotNull(host)
        try {
            render.requestSurface(SMALL_WIDTH, SMALL_HEIGHT, VIDEO_WIDTH, VIDEO_HEIGHT)
            active.load(SOURCE, emptyMap(), 0)
            val warmupDeadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20)
            while (System.nanoTime() < warmupDeadline && frames.get() < MIN_WARMUP_FRAMES) {
                render.sink.pull()
                Thread.sleep(POLL_MILLIS)
            }
            assertTrue("预热未出帧：${frames.get()}", frames.get() >= MIN_WARMUP_FRAMES)
            repeat(ROUNDS) { round ->
                val big = round % 2 == 0
                render.requestSurface(
                    if (big) BIG_WIDTH else SMALL_WIDTH,
                    if (big) BIG_HEIGHT else SMALL_HEIGHT,
                    VIDEO_WIDTH,
                    VIDEO_HEIGHT,
                )
                Thread.sleep(ROUND_PAUSE_MILLIS)
                repeat(PULL_PER_ROUND) { render.sink.pull() }
            }
            val before = frames.get()
            Thread.sleep(SETTLE_MILLIS)
            assertTrue("换尺寸后不再出帧：$before -> ${frames.get()}", frames.get() > before)
        } finally {
            render.close()
            active.close()
        }
    }

    private companion object {

        private const val SOURCE = "av://lavfi:testsrc=size=1280x720:rate=30"

        private const val VIDEO_WIDTH = 1280

        private const val VIDEO_HEIGHT = 720

        private const val BIG_WIDTH = 1920

        private const val BIG_HEIGHT = 1080

        private const val SMALL_WIDTH = 640

        private const val SMALL_HEIGHT = 360

        private const val ROUNDS = 24

        private const val ROUND_PAUSE_MILLIS = 220L

        private const val SETTLE_MILLIS = 600L

        private const val POLL_MILLIS = 50L

        private const val MIN_WARMUP_FRAMES = 5

        private const val PULL_PER_ROUND = 4
    }
}
