package com.github.avbox.desktop

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopTrackMemoryTest {

    @Test
    fun contentKey_isSourcePlusVodId() {
        assertEquals("csp_abc@12345", DesktopTrackMemory.contentKey("csp_abc", "12345"))
    }

    @Test
    fun contentKey_emptyWhenMissingPart() {
        assertEquals("", DesktopTrackMemory.contentKey(null, "1"))
        assertEquals("", DesktopTrackMemory.contentKey("src", ""))
        assertEquals("", DesktopTrackMemory.contentKey("  ", "  "))
    }

    @Test
    fun audioFingerprint_carriesLanguageCodecAndChannels() {
        assertEquals("A/国语/ec-3/6", DesktopTrackMemory.audioFingerprint("国语", "EC-3", 6))
        assertEquals("A/国语/aac/", DesktopTrackMemory.audioFingerprint("国语", "AAC", 0))
    }

    @Test
    fun videoFingerprint_carriesCodecAndResolution() {
        assertEquals("V/h264/1920x1080", DesktopTrackMemory.videoFingerprint("H264", 1920, 1080))
        assertEquals("V/h264/", DesktopTrackMemory.videoFingerprint("h264", 0, 0))
    }

    @Test
    fun usable_rejectsDegenerateFingerprint() {
        assertFalse(DesktopTrackMemory.usable(null))
        assertFalse(DesktopTrackMemory.usable("A"))
        assertFalse(DesktopTrackMemory.usable(DesktopTrackMemory.audioFingerprint("", "", 0)))
        assertFalse(DesktopTrackMemory.usable(DesktopTrackMemory.videoFingerprint("", 0, 0)))
        assertTrue(DesktopTrackMemory.usable(DesktopTrackMemory.audioFingerprint("", "aac", 0)))
        assertTrue(DesktopTrackMemory.usable(DesktopTrackMemory.videoFingerprint("h264", 1920, 1080)))
    }

    @Test
    fun pick_exactMatchWins() {
        val remembered = DesktopTrackMemory.audioFingerprint("国语", "ec-3", 6)
        val available = listOf(
            DesktopTrackMemory.audioFingerprint("国语", "aac", 2),
            remembered,
            DesktopTrackMemory.audioFingerprint("粤语", "aac", 2),
        )
        assertEquals(1, DesktopTrackMemory.pick(available, remembered))
    }

    @Test
    fun pick_languageFallbackWhenCodecChanged() {
        val remembered = DesktopTrackMemory.audioFingerprint("国语", "ec-3", 6)
        val available = listOf(
            DesktopTrackMemory.audioFingerprint("英语", "aac", 2),
            DesktopTrackMemory.audioFingerprint("国语", "aac", 2),
        )
        assertEquals(1, DesktopTrackMemory.pick(available, remembered))
    }

    @Test
    fun pick_ambiguousLanguageReturnsMiss() {
        val remembered = DesktopTrackMemory.audioFingerprint("国语", "ec-3", 6)
        val available = listOf(
            DesktopTrackMemory.audioFingerprint("国语", "aac", 2),
            DesktopTrackMemory.audioFingerprint("国语", "ec-3", 2),
        )
        assertEquals(-1, DesktopTrackMemory.pick(available, remembered))
    }

    @Test
    fun pick_missWhenNothingMatches() {
        val remembered = DesktopTrackMemory.audioFingerprint("国语", "ec-3", 6)
        val available = listOf(DesktopTrackMemory.audioFingerprint("英语", "aac", 2))
        assertEquals(-1, DesktopTrackMemory.pick(available, remembered))
        assertEquals(-1, DesktopTrackMemory.pick(available, null))
        assertEquals(-1, DesktopTrackMemory.pick(emptyList(), remembered))
    }

    @Test
    fun pick_videoByResolution() {
        val remembered = DesktopTrackMemory.videoFingerprint("h264", 1920, 1080)
        val available = listOf(
            DesktopTrackMemory.videoFingerprint("h264", 1280, 720),
            DesktopTrackMemory.videoFingerprint("h264", 1920, 1080),
        )
        assertEquals(1, DesktopTrackMemory.pick(available, remembered))
    }

    @Test
    fun slotRejectsUnknownValues() {
        assertNull(DesktopTrackMemory.load("csp_abc@12345", "text"))
        assertNull(DesktopTrackMemory.load("csp_abc@12345", ""))
    }

    @Test
    fun pick_videoFallsBackByUniqueCodec() {
        val remembered = DesktopTrackMemory.videoFingerprint("hevc", 3840, 2160)
        val available = listOf(
            DesktopTrackMemory.videoFingerprint("h264", 1920, 1080),
            DesktopTrackMemory.videoFingerprint("hevc", 1920, 1080),
        )
        assertEquals(1, DesktopTrackMemory.pick(available, remembered))
    }
}
