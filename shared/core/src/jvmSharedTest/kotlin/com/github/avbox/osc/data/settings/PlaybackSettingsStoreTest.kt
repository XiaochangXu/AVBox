package com.github.avbox.osc.data.settings

import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.KVKeys
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class PlaybackSettingsStoreTest {

    private lateinit var store: InMemoryKeyValueStore

    @Before
    fun setUp() {
        store = InMemoryKeyValueStore()
        KV.install(store)
        PlaybackSettingsStore.reloadForTest()
    }

    @Test
    fun defaultsComeFromEmptyStorage() {
        val current = PlaybackSettingsStore.current
        assertEquals(2, current.playType)
        assertEquals(1, current.playRender)
        assertEquals(0, current.playScale)
        assertEquals("硬解码", current.exoDecode)
        assertEquals("Standard", current.anime4kTier)
        assertEquals(KVKeys.KERNEL_PREWARM_DEFAULT, current.kernelPrewarm)
        assertFalse(current.playTunnel)
        assertFalse(current.preferAac)
        assertFalse(current.pictureInPicture)
        assertEquals(KVKeys.AUTO_SWITCH_LINE_DEFAULT, current.autoSwitchLine)
        assertEquals(KVKeys.BUFFER_TIMES_DEFAULT, current.bufferTimes)
        assertFalse(current.playCache)
        assertEquals(KVKeys.EXO_CACHE_SIZE_MB_DEFAULT, current.exoCacheSizeMb)
        assertFalse(current.preloadNextEpisode)
        assertEquals(KVKeys.PRELOAD_DURATION_DEFAULT, current.preloadDuration)
        assertFalse(current.anime4kEnabled)
        assertFalse(current.anime4kDeblur)
        assertEquals(1.00f, current.anime4kSharpen, 0f)
    }

    @Test
    fun eachSetterWritesOnlyItsOwnKey() {
        val cases: List<Pair<String, () -> Unit>> = listOf(
            KVKeys.PLAY_TYPE to { PlaybackSettingsStore.setPlayType(13) },
            KVKeys.PLAY_RENDER to { PlaybackSettingsStore.setPlayRender(0) },
            KVKeys.PLAY_SCALE to { PlaybackSettingsStore.setPlayScale(3) },
            KVKeys.EXO_DECODE to { PlaybackSettingsStore.setExoDecode("软解码") },
            KVKeys.ANIME4K_TIER to { PlaybackSettingsStore.setAnime4kTier("Ultra") },
            KVKeys.KERNEL_PREWARM to { PlaybackSettingsStore.setKernelPrewarm(false) },
            KVKeys.PLAY_TUNNEL to { PlaybackSettingsStore.setPlayTunnel(true) },
            KVKeys.PLAY_PREFER_AAC to { PlaybackSettingsStore.setPreferAac(true) },
            KVKeys.PICTURE_IN_PICTURE to { PlaybackSettingsStore.setPictureInPicture(true) },
            KVKeys.AUTO_SWITCH_LINE to { PlaybackSettingsStore.setAutoSwitchLine(false) },
            KVKeys.BUFFER_TIMES to { PlaybackSettingsStore.setBufferTimes(6) },
            KVKeys.PLAY_CACHE to { PlaybackSettingsStore.setPlayCache(true) },
            KVKeys.EXO_CACHE_SIZE_MB to { PlaybackSettingsStore.setExoCacheSizeMb(1024) },
            KVKeys.PRELOAD_NEXT_EPISODE to { PlaybackSettingsStore.setPreloadNextEpisode(true) },
            KVKeys.PRELOAD_DURATION to { PlaybackSettingsStore.setPreloadDuration(90) },
            KVKeys.ANIME4K_ENABLED to { PlaybackSettingsStore.setAnime4kEnabled(true) },
            KVKeys.ANIME4K_DEBLUR to { PlaybackSettingsStore.setAnime4kDeblur(true) },
            KVKeys.ANIME4K_SHARPEN to { PlaybackSettingsStore.setAnime4kSharpen(0.5f) },
        )
        for ((key, setter) in cases) {
            store.writes.clear()
            setter()
            assertEquals(key, store.writes.single())
        }
    }

    @Test
    fun settersPersistAndPublishSnapshot() {
        PlaybackSettingsStore.setPlayType(13)
        PlaybackSettingsStore.setPlayRender(0)
        PlaybackSettingsStore.setPlayScale(4)
        PlaybackSettingsStore.setExoDecode("软解码")
        PlaybackSettingsStore.setAnime4kTier("High")
        PlaybackSettingsStore.setKernelPrewarm(false)
        PlaybackSettingsStore.setPlayTunnel(true)
        PlaybackSettingsStore.setPreferAac(true)
        PlaybackSettingsStore.setPictureInPicture(true)
        PlaybackSettingsStore.setAutoSwitchLine(false)
        PlaybackSettingsStore.setBufferTimes(8)
        PlaybackSettingsStore.setPlayCache(true)
        PlaybackSettingsStore.setExoCacheSizeMb(2048)
        PlaybackSettingsStore.setPreloadNextEpisode(true)
        PlaybackSettingsStore.setPreloadDuration(30)
        PlaybackSettingsStore.setAnime4kEnabled(true)
        PlaybackSettingsStore.setAnime4kDeblur(true)
        PlaybackSettingsStore.setAnime4kSharpen(0.35f)

        assertEquals(13, KV.get(KVKeys.PLAY_TYPE, 0))
        assertEquals(0, KV.get(KVKeys.PLAY_RENDER, 1))
        assertEquals(4, KV.get(KVKeys.PLAY_SCALE, 0))
        assertEquals("软解码", KV.get(KVKeys.EXO_DECODE, ""))
        assertEquals("High", KV.get(KVKeys.ANIME4K_TIER, ""))
        assertFalse(KV.get(KVKeys.KERNEL_PREWARM, true))
        assertTrue(KV.get(KVKeys.PLAY_TUNNEL, false))
        assertTrue(KV.get(KVKeys.PLAY_PREFER_AAC, false))
        assertTrue(KV.get(KVKeys.PICTURE_IN_PICTURE, false))
        assertFalse(KV.get(KVKeys.AUTO_SWITCH_LINE, true))
        assertEquals(8, KV.get(KVKeys.BUFFER_TIMES, 0))
        assertTrue(KV.get(KVKeys.PLAY_CACHE, false))
        assertEquals(2048, KV.get(KVKeys.EXO_CACHE_SIZE_MB, 0))
        assertTrue(KV.get(KVKeys.PRELOAD_NEXT_EPISODE, false))
        assertEquals(30, KV.get(KVKeys.PRELOAD_DURATION, 0))
        assertTrue(KV.get(KVKeys.ANIME4K_ENABLED, false))
        assertTrue(KV.get(KVKeys.ANIME4K_DEBLUR, false))
        assertEquals(0.35f, KV.get(KVKeys.ANIME4K_SHARPEN, 0f), 0f)

        val current = PlaybackSettingsStore.current
        assertEquals(13, current.playType)
        assertEquals(0, current.playRender)
        assertEquals(4, current.playScale)
        assertEquals("软解码", current.exoDecode)
        assertEquals("High", current.anime4kTier)
        assertFalse(current.kernelPrewarm)
        assertTrue(current.playTunnel)
        assertTrue(current.preferAac)
        assertTrue(current.pictureInPicture)
        assertFalse(current.autoSwitchLine)
        assertEquals(8, current.bufferTimes)
        assertTrue(current.playCache)
        assertEquals(2048, current.exoCacheSizeMb)
        assertTrue(current.preloadNextEpisode)
        assertEquals(30, current.preloadDuration)
        assertTrue(current.anime4kEnabled)
        assertTrue(current.anime4kDeblur)
        assertEquals(0.35f, current.anime4kSharpen, 0f)
    }

    @Test
    fun pictureInPictureReloadReadsStoredValueAndDefaultsAfterStorageReset() {
        PlaybackSettingsStore.setPictureInPicture(true)
        PlaybackSettingsStore.reloadForTest()
        assertTrue(PlaybackSettingsStore.current.pictureInPicture)

        store = InMemoryKeyValueStore()
        KV.install(store)
        PlaybackSettingsStore.reloadForTest()
        assertFalse(PlaybackSettingsStore.current.pictureInPicture)
    }

    @Test
    fun anime4kSharpenClampsToUnitRange() {
        PlaybackSettingsStore.setAnime4kSharpen(2.5f)
        assertEquals(1f, KV.get(KVKeys.ANIME4K_SHARPEN, 0f), 0f)
        assertEquals(1f, PlaybackSettingsStore.current.anime4kSharpen, 0f)

        PlaybackSettingsStore.setAnime4kSharpen(-0.5f)
        assertEquals(0f, KV.get(KVKeys.ANIME4K_SHARPEN, 1f), 0f)
        assertEquals(0f, PlaybackSettingsStore.current.anime4kSharpen, 0f)
    }

    @Test
    fun storedSharpenIsClampedOnLoad() {
        KV.put(KVKeys.ANIME4K_SHARPEN, 3f)
        PlaybackSettingsStore.reloadForTest()

        assertEquals(1f, PlaybackSettingsStore.current.anime4kSharpen, 0f)
    }

    @Test
    fun normalizePlayTypeWritesDefaultWhenKeyMissing() {
        store.writes.clear()
        PlaybackSettingsStore.normalizePlayType()
        assertEquals(listOf(KVKeys.PLAY_TYPE), store.writes)
        assertEquals(2, PlaybackSettingsStore.current.playType)
    }

    @Test
    fun normalizePlayTypeKeepsSupportedValues() {
        for (supported in listOf(2, 13)) {
            KV.put(KVKeys.PLAY_TYPE, supported)
            PlaybackSettingsStore.reloadForTest()
            store.writes.clear()
            PlaybackSettingsStore.normalizePlayType()
            assertTrue(store.writes.isEmpty())
            assertEquals(supported, PlaybackSettingsStore.current.playType)
        }
    }

    @Test
    fun normalizePlayTypeRewritesUnsupportedValues() {
        for (unsupported in listOf(0, 1, 3, 12, 14)) {
            KV.put(KVKeys.PLAY_TYPE, unsupported)
            PlaybackSettingsStore.reloadForTest()
            store.writes.clear()
            PlaybackSettingsStore.normalizePlayType()
            assertEquals(listOf(KVKeys.PLAY_TYPE), store.writes)
            assertEquals(2, PlaybackSettingsStore.current.playType)
        }
    }

}
