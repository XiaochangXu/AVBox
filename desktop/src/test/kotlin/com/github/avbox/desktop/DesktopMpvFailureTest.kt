package com.github.avbox.desktop

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Test

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class DesktopMpvFailureTest {

    @Test
    fun unreachableSourceReportsEndFileError() {
        Assume.assumeTrue(
            "需要 libmpv-2.dll（tools/prepare-mpv.ps1 准备，或用 AVBOX_MPV 覆盖路径）",
            DesktopMpv.libraryFile() != null,
        )
        val reason = AtomicInteger(Int.MIN_VALUE)
        val error = AtomicInteger(Int.MIN_VALUE)
        val arrived = CountDownLatch(1)
        val kernel = DesktopMpvKernel.open(
            object : DesktopMpvKernel.Listener {

                override fun onFileLoaded() = Unit

                override fun onPlaybackRestart() = Unit

                override fun onEndFile(reasonCode: Int, errorCode: Int) {
                    reason.set(reasonCode)
                    error.set(errorCode)
                    arrived.countDown()
                }

                override fun onTick(snapshot: DesktopMpvKernel.Snapshot) = Unit

                override fun onShutdown() = Unit
            },
            audioOnly = true,
        )
        assertTrue("内核创建失败", kernel != null)
        val active = requireNotNull(kernel)
        try {
            active.load(UNREACHABLE, emptyMap(), 0)
            assertTrue("未收到 END_FILE 事件", arrived.await(WAIT_SECONDS, TimeUnit.SECONDS))
            println("[mpv-fail] reason=${reason.get()} error=${error.get()}")
            assertEquals(
                "打不开的地址必须报 END_FILE_REASON_ERROR",
                DesktopMpv.END_FILE_REASON_ERROR.toLong(),
                reason.get().toLong(),
            )
        } finally {
            active.close()
        }
    }

    private companion object {

        private const val UNREACHABLE = "http://127.0.0.1:1/avbox-missing.m3u8"

        private const val WAIT_SECONDS = 20L
    }
}
