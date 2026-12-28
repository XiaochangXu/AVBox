package com.github.avbox.osc.data.settings

import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.KVKeys
import kotlinx.coroutines.flow.StateFlow

data class PlaybackSettingsSnapshot(
    val playType: Int = 2,
    val playRender: Int = 1,
    val playScale: Int = 0,
    val exoDecode: String = "硬解码", // i18n: keep
    val anime4kTier: String = "Standard",
    val kernelPrewarm: Boolean = KVKeys.KERNEL_PREWARM_DEFAULT,
    val playTunnel: Boolean = false,
    val preferAac: Boolean = false,
    val pictureInPicture: Boolean = false,
    val autoSwitchLine: Boolean = KVKeys.AUTO_SWITCH_LINE_DEFAULT,
    val bufferTimes: Int = KVKeys.BUFFER_TIMES_DEFAULT,
    val playCache: Boolean = false,
    val exoCacheSizeMb: Int = KVKeys.EXO_CACHE_SIZE_MB_DEFAULT,
    val preloadNextEpisode: Boolean = false,
    val preloadDuration: Int = KVKeys.PRELOAD_DURATION_DEFAULT,
    val anime4kEnabled: Boolean = false,
    val anime4kDeblur: Boolean = false,
    val anime4kSharpen: Float = 1.00f,
)

object PlaybackSettingsStore {

    private val slot = SettingsSlot(load())

    val state: StateFlow<PlaybackSettingsSnapshot> = slot.state

    val current: PlaybackSettingsSnapshot
        get() = slot.current

    fun setPlayType(value: Int) =
        slot.set(
            persist = { KV.put(KVKeys.PLAY_TYPE, it.playType) },
            transform = { it.copy(playType = value) },
        )

    fun setPlayRender(value: Int) =
        slot.set(
            persist = { KV.put(KVKeys.PLAY_RENDER, it.playRender) },
            transform = { it.copy(playRender = value) },
        )

    fun setPlayScale(value: Int) =
        slot.set(
            persist = { KV.put(KVKeys.PLAY_SCALE, it.playScale) },
            transform = { it.copy(playScale = value) },
        )

    fun setExoDecode(value: String) =
        slot.set(
            persist = { KV.put(KVKeys.EXO_DECODE, it.exoDecode) },
            transform = { it.copy(exoDecode = value) },
        )

    fun setAnime4kTier(value: String) =
        slot.set(
            persist = { KV.put(KVKeys.ANIME4K_TIER, it.anime4kTier) },
            transform = { it.copy(anime4kTier = value) },
        )

    fun setKernelPrewarm(value: Boolean) =
        slot.set(
            persist = { KV.put(KVKeys.KERNEL_PREWARM, it.kernelPrewarm) },
            transform = { it.copy(kernelPrewarm = value) },
        )

    fun setPlayTunnel(value: Boolean) =
        slot.set(
            persist = { KV.put(KVKeys.PLAY_TUNNEL, it.playTunnel) },
            transform = { it.copy(playTunnel = value) },
        )

    fun setPreferAac(value: Boolean) =
        slot.set(
            persist = { KV.put(KVKeys.PLAY_PREFER_AAC, it.preferAac) },
            transform = { it.copy(preferAac = value) },
        )

    fun setPictureInPicture(value: Boolean) =
        slot.set(
            persist = { KV.put(KVKeys.PICTURE_IN_PICTURE, it.pictureInPicture) },
            transform = { it.copy(pictureInPicture = value) },
        )

    fun setAutoSwitchLine(value: Boolean) =
        slot.set(
            persist = { KV.put(KVKeys.AUTO_SWITCH_LINE, it.autoSwitchLine) },
            transform = { it.copy(autoSwitchLine = value) },
        )

    fun setBufferTimes(value: Int) =
        slot.set(
            persist = { KV.put(KVKeys.BUFFER_TIMES, it.bufferTimes) },
            transform = { it.copy(bufferTimes = value) },
        )

    fun setPlayCache(value: Boolean) =
        slot.set(
            persist = { KV.put(KVKeys.PLAY_CACHE, it.playCache) },
            transform = { it.copy(playCache = value) },
        )

    fun setExoCacheSizeMb(value: Int) =
        slot.set(
            persist = { KV.put(KVKeys.EXO_CACHE_SIZE_MB, it.exoCacheSizeMb) },
            transform = { it.copy(exoCacheSizeMb = value) },
        )

    fun setPreloadNextEpisode(value: Boolean) =
        slot.set(
            persist = { KV.put(KVKeys.PRELOAD_NEXT_EPISODE, it.preloadNextEpisode) },
            transform = { it.copy(preloadNextEpisode = value) },
        )

    fun setPreloadDuration(value: Int) =
        slot.set(
            persist = { KV.put(KVKeys.PRELOAD_DURATION, it.preloadDuration) },
            transform = { it.copy(preloadDuration = value) },
        )

    fun setAnime4kEnabled(value: Boolean) =
        slot.set(
            persist = { KV.put(KVKeys.ANIME4K_ENABLED, it.anime4kEnabled) },
            transform = { it.copy(anime4kEnabled = value) },
        )

    fun setAnime4kDeblur(value: Boolean) =
        slot.set(
            persist = { KV.put(KVKeys.ANIME4K_DEBLUR, it.anime4kDeblur) },
            transform = { it.copy(anime4kDeblur = value) },
        )

    fun setAnime4kSharpen(value: Float) =
        slot.set(
            persist = { KV.put(KVKeys.ANIME4K_SHARPEN, it.anime4kSharpen) },
            transform = { it.copy(anime4kSharpen = value.coerceIn(0f, 1f)) },
        )

    fun normalizePlayType() {
        val stored = KV.get<Int>(KVKeys.PLAY_TYPE)
        if (stored == 2 || stored == 13) return
        slot.set(
            persist = { KV.put(KVKeys.PLAY_TYPE, it.playType) },
            transform = { it.copy(playType = 2) },
        )
    }

    internal fun reloadForTest() = slot.reload { load() }

    private fun load(): PlaybackSettingsSnapshot = PlaybackSettingsSnapshot(
        playType = KV.get(KVKeys.PLAY_TYPE, 2),
        playRender = KV.get(KVKeys.PLAY_RENDER, 1),
        playScale = KV.get(KVKeys.PLAY_SCALE, 0),
        exoDecode = KV.get(KVKeys.EXO_DECODE, "硬解码"), // i18n: keep
        anime4kTier = KV.get(KVKeys.ANIME4K_TIER, "Standard"),
        kernelPrewarm = KV.get(KVKeys.KERNEL_PREWARM, KVKeys.KERNEL_PREWARM_DEFAULT),
        playTunnel = KV.get(KVKeys.PLAY_TUNNEL, false),
        preferAac = KV.get(KVKeys.PLAY_PREFER_AAC, false),
        pictureInPicture = KV.get(KVKeys.PICTURE_IN_PICTURE, false),
        autoSwitchLine = KV.get(KVKeys.AUTO_SWITCH_LINE, KVKeys.AUTO_SWITCH_LINE_DEFAULT),
        bufferTimes = KV.get(KVKeys.BUFFER_TIMES, KVKeys.BUFFER_TIMES_DEFAULT),
        playCache = KV.get(KVKeys.PLAY_CACHE, false),
        exoCacheSizeMb = KV.get(KVKeys.EXO_CACHE_SIZE_MB, KVKeys.EXO_CACHE_SIZE_MB_DEFAULT),
        preloadNextEpisode = KV.get(KVKeys.PRELOAD_NEXT_EPISODE, false),
        preloadDuration = KV.get(KVKeys.PRELOAD_DURATION, KVKeys.PRELOAD_DURATION_DEFAULT),
        anime4kEnabled = KV.get(KVKeys.ANIME4K_ENABLED, false),
        anime4kDeblur = KV.get(KVKeys.ANIME4K_DEBLUR, false),
        anime4kSharpen = KV.get(KVKeys.ANIME4K_SHARPEN, 1.00f).coerceIn(0f, 1f),
    )
}
