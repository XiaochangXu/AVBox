package com.github.avbox.desktop

import com.github.avbox.osc.util.KV
import com.github.avbox.shared.core.PlatformEnv
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class DesktopTrackMemoryStoreTest {

    private val root = File(System.getProperty("java.io.tmpdir"), "avbox-track-mem-" + System.nanoTime())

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
    fun saveLoadRoundTrip() {
        val key = DesktopTrackMemory.contentKey("剧圈99", "12345")
        val audio = DesktopTrackMemory.audioFingerprint("国语", "ec-3", 6)
        val video = DesktopTrackMemory.videoFingerprint("hevc", 3840, 2160)
        DesktopTrackMemory.save(key, DesktopTrackMemory.AUDIO, audio)
        DesktopTrackMemory.save(key, DesktopTrackMemory.VIDEO, video)
        assertEquals(audio, DesktopTrackMemory.load(key, DesktopTrackMemory.AUDIO))
        assertEquals(video, DesktopTrackMemory.load(key, DesktopTrackMemory.VIDEO))
        assertNull(DesktopTrackMemory.load(key, "text"))
    }

    @Test
    fun saveIgnoresUnusableFingerprint() {
        val key = DesktopTrackMemory.contentKey("src", "3")
        DesktopTrackMemory.save(key, DesktopTrackMemory.AUDIO, "A///")
        assertNull(DesktopTrackMemory.load(key, DesktopTrackMemory.AUDIO))
    }

    @Test
    fun deleteRemovesBothSlots() {
        val key = DesktopTrackMemory.contentKey("src", "1")
        DesktopTrackMemory.save(key, DesktopTrackMemory.AUDIO, "A/国语/aac/2")
        DesktopTrackMemory.save(key, DesktopTrackMemory.VIDEO, "V/h264/1920x1080")
        DesktopTrackMemory.delete(key)
        assertNull(DesktopTrackMemory.load(key, DesktopTrackMemory.AUDIO))
        assertNull(DesktopTrackMemory.load(key, DesktopTrackMemory.VIDEO))
    }

    @Test
    fun deleteAllLeavesSubtitleMemoryUntouched() {
        DesktopTrackMemory.save(DesktopTrackMemory.contentKey("src", "1"), DesktopTrackMemory.AUDIO, "A/国语/aac/2")
        DesktopTrackMemory.save(DesktopTrackMemory.contentKey("src", "2"), DesktopTrackMemory.VIDEO, "V/h264/1920x1080")
        KV.put("desktop_sub_mem_src@1", "#track:国语|")
        DesktopTrackMemory.deleteAll()
        assertNull(DesktopTrackMemory.load(DesktopTrackMemory.contentKey("src", "1"), DesktopTrackMemory.AUDIO))
        assertNull(DesktopTrackMemory.load(DesktopTrackMemory.contentKey("src", "2"), DesktopTrackMemory.VIDEO))
        assertEquals("#track:国语|", KV.get("desktop_sub_mem_src@1", ""))
    }
}
