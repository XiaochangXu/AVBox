package com.github.avbox.desktop

import com.sun.jna.ptr.DoubleByReference
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.util.concurrent.TimeUnit

class MpvProbeTest {

    private lateinit var workDir: File

    @Before
    fun prepare() {
        workDir = Files.createTempDirectory("avbox-mpv-").toFile()
    }

    @After
    fun cleanup() {
        workDir.deleteRecursively()
    }

    @Test
    fun playsLocalSampleWithoutWindow() {
        Assume.assumeTrue(
            "需要 libmpv-2.dll（tools/prepare-mpv.ps1 准备，或用 AVBOX_MPV 覆盖路径）",
            MpvProbe.libraryFile() != null
        )
        val external = System.getenv("AVBOX_MPV_SAMPLE").orEmpty().takeIf { it.isNotBlank() }
        val sample = external ?: generateTone(workDir, SECONDS).absolutePath
        val mpv = MpvProbe.load()
        val handle = requireNotNull(mpv.mpv_create()) { "mpv_create 返回空指针" }
        try {
            assertEquals("--config 不被接受", 0, mpv.mpv_set_option_string(handle, "config", "no"))
            assertEquals("--terminal 不被接受", 0, mpv.mpv_set_option_string(handle, "terminal", "no"))
            assertEquals("--vo=null 不被接受", 0, mpv.mpv_set_option_string(handle, "vo", "null"))
            assertEquals("--ao=null 不被接受", 0, mpv.mpv_set_option_string(handle, "ao", "null"))
            assertEquals("mpv_initialize 返回非 0", 0, mpv.mpv_initialize(handle))
            assertEquals(
                "loadfile 命令被拒绝",
                0,
                mpv.mpv_command(handle, MpvProbe.args("loadfile", sample))
            )

            var restarted = false
            var endError = Int.MIN_VALUE
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(LOAD_TIMEOUT_SECONDS)
            while (!restarted && System.nanoTime() < deadline) {
                val event = mpv.mpv_wait_event(handle, EVENT_TIMEOUT_SECONDS) ?: break
                when (MpvProbe.eventId(event)) {
                    MpvProbe.EVENT_PLAYBACK_RESTART -> restarted = true
                    MpvProbe.EVENT_END_FILE -> endError = MpvProbe.eventError(event)
                }
            }
            assertEquals("播放未开始就结束（mpv error=$endError）", Int.MIN_VALUE, endError)
            assertTrue("${LOAD_TIMEOUT_SECONDS}s 内未收到 MPV_EVENT_PLAYBACK_RESTART", restarted)

            val duration = DoubleByReference()
            assertEquals(
                "duration 属性读取失败",
                0,
                mpv.mpv_get_property(handle, "duration", MpvProbe.FORMAT_DOUBLE, duration.pointer)
            )
            assertTrue("duration 非正: ${duration.value}", duration.value > 0.0)
            if (external == null) {
                assertEquals("生成样本时长与 duration 不一致", SECONDS.toDouble(), duration.value, 0.2)
            }
        } finally {
            mpv.mpv_terminate_destroy(handle)
        }
    }

    private fun generateTone(dir: File, seconds: Int): File {
        val sampleRate = SAMPLE_RATE
        val frames = sampleRate * seconds
        val pcm = ByteBuffer.allocate(frames * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until frames) {
            val value = (Math.sin(2.0 * Math.PI * TONE_HZ * i / sampleRate) * AMPLITUDE).toInt()
            pcm.putShort(value.toShort())
        }
        val payload = pcm.array()
        val header = ByteBuffer.allocate(WAV_HEADER_BYTES).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray(Charsets.US_ASCII))
        header.putInt(WAV_HEADER_BYTES - 8 + payload.size)
        header.put("WAVE".toByteArray(Charsets.US_ASCII))
        header.put("fmt ".toByteArray(Charsets.US_ASCII))
        header.putInt(16)
        header.putShort(1)
        header.putShort(1)
        header.putInt(sampleRate)
        header.putInt(sampleRate * 2)
        header.putShort(2)
        header.putShort(16)
        header.put("data".toByteArray(Charsets.US_ASCII))
        header.putInt(payload.size)
        val file = File(dir, "probe-tone.wav")
        file.outputStream().buffered().use { out ->
            out.write(header.array())
            out.write(payload)
        }
        return file
    }

    private companion object {
        private const val WAV_HEADER_BYTES = 44
        private const val SAMPLE_RATE = 8000
        private const val TONE_HZ = 440.0
        private const val AMPLITUDE = 8000.0
        private const val SECONDS = 2
        private const val LOAD_TIMEOUT_SECONDS = 20L
        private const val EVENT_TIMEOUT_SECONDS = 0.1
    }
}
