package com.github.avbox.osc.data

import com.github.avbox.osc.bean.VodInfo
import com.github.avbox.osc.data.settings.InMemoryKeyValueStore
import com.github.avbox.osc.data.settings.UiSettingsStore
import com.github.avbox.osc.util.KV
import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class PlaybackProgressTest {

    private lateinit var store: InMemoryKeyValueStore

    @Before
    fun setUp() {
        store = InMemoryKeyValueStore()
        KV.install(store)
        UiSettingsStore.reloadForTest()
        PlaybackProgress.forgetAll()
    }

    private fun vod(id: String = "vid"): VodInfo =
        VodInfo(id = id, sourceKey = "src", playFlag = "线路", playIndex = 0)

    private fun savedPercent(id: String = "vid"): Int? {
        val map: HashMap<String, String> = KV.get("playback_progress", HashMap())
        return PlaybackProgress.decodePercent(map[PlaybackProgress.key("src", id)])
    }

    @Test
    fun flush_afterEpisodeStart_rewritesSamePercent() {
        val vod = vod()
        assertTrue(PlaybackProgress.flush(vod, 1_800_000, 6_000_000))
        assertEquals(30, savedPercent())
        PlaybackProgress.onEpisodeStart(vod)
        assertNull(savedPercent())
        assertTrue(PlaybackProgress.flush(vod, 1_805_000, 6_000_000))
        assertEquals(30, savedPercent())
    }

    @Test
    fun onProgress_afterEpisodeStart_rewritesSamePercent() {
        val vod = vod()
        assertTrue(PlaybackProgress.flush(vod, 1_800_000, 6_000_000))
        assertEquals(30, savedPercent())
        PlaybackProgress.onEpisodeStart(vod)
        PlaybackProgress.onProgress(vod, 1_805_000, 6_000_000)
        awaitSavedPercent(30)
    }

    @Test
    fun forgetMany_resetsMemoOnlyForRemovedKey() {
        val vod = vod()
        val otherId = PlaybackProgress.key("src", "other")
        assertTrue(PlaybackProgress.flush(vod, 1_800_000, 6_000_000))
        assertFalse(PlaybackProgress.forgetMany(listOf(otherId)))
        assertFalse(PlaybackProgress.flush(vod, 1_805_000, 6_000_000))
        assertTrue(PlaybackProgress.forgetMany(listOf(PlaybackProgress.key("src", "vid"))))
        assertTrue(PlaybackProgress.flush(vod, 1_805_000, 6_000_000))
        assertEquals(30, savedPercent())
        assertNull(savedPercent("other"))
    }

    private fun awaitSavedPercent(expected: Int) {
        val deadline = System.currentTimeMillis() + 2_000
        while (System.currentTimeMillis() < deadline) {
            if (savedPercent() == expected) return
            Thread.sleep(10)
        }
        assertEquals(expected, savedPercent())
    }

    @Test
    fun decodePercent_readsLegacyPlainInt() {
        assertEquals(42, PlaybackProgress.decodePercent("42"))
        assertEquals(0, PlaybackProgress.decodePercent("0"))
    }

    @Test
    fun decodePercent_readsEntryPayload() {
        val raw = PlaybackProgress.encodeEntry(42, 1_200_000, 1_700_000_000_000L)
        assertEquals(42, PlaybackProgress.decodePercent(raw))
    }

    @Test
    fun encodeEntry_keepsDurationOnlyWhenKnown() {
        val withDuration = JsonParser.parseString(PlaybackProgress.encodeEntry(30, 90_000, 7L)).asJsonObject
        assertEquals(30, withDuration.get("p").asInt)
        assertEquals(90_000, withDuration.get("d").asInt)
        assertEquals(7L, withDuration.get("t").asLong)
        val withoutDuration = JsonParser.parseString(PlaybackProgress.encodeEntry(30, 0, 7L)).asJsonObject
        assertFalse(withoutDuration.has("d"))
    }

    @Test
    fun decodePercent_ignoresGarbage() {
        assertNull(PlaybackProgress.decodePercent(null))
        assertNull(PlaybackProgress.decodePercent(""))
        assertNull(PlaybackProgress.decodePercent("{}"))
        assertNull(PlaybackProgress.decodePercent("not-json"))
    }

    @Test
    fun decodeSavedAt_readsTimestampAndFallsBackForLegacy() {
        val raw = PlaybackProgress.encodeEntry(42, 90_000, 1_700_000_000_000L)
        assertEquals(1_700_000_000_000L, PlaybackProgress.decodeSavedAt(raw))
        assertEquals(0L, PlaybackProgress.decodeSavedAt("42"))
        assertEquals(0L, PlaybackProgress.decodeSavedAt("not-json"))
        assertEquals(0L, PlaybackProgress.decodeSavedAt(null))
    }

    @Test
    fun pickEvictions_dropsOldestFirstAndLegacyFirst() {
        val entries = mapOf(
            "old" to PlaybackProgress.encodeEntry(10, 1_000, 100L),
            "new" to PlaybackProgress.encodeEntry(10, 1_000, 300L),
            "mid" to PlaybackProgress.encodeEntry(10, 1_000, 200L),
            "legacy" to "55",
        )
        assertEquals(emptyList<String>(), PlaybackProgress.pickEvictions(entries, 4))
        assertEquals(listOf("legacy", "old"), PlaybackProgress.pickEvictions(entries, 2))
    }
}
