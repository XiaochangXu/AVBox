package com.github.avbox.osc.ui.settings

import com.github.avbox.osc.data.settings.PlaybackSettingsSnapshot
import com.github.avbox.osc.data.settings.PlaybackSettingsStore
import com.github.avbox.osc.player.effect.anime4k.Anime4kTier

internal fun PlaybackSettingsSnapshot.toUi(): PlaybackSettingsUi = PlaybackSettingsUi(
    playType = playType,
    playRender = playRender,
    playScale = playScale,
    exoDecode = exoDecode,
    anime4kTier = Anime4kTier.byName(anime4kTier).name,
    kernelPrewarm = kernelPrewarm,
    playTunnel = playTunnel,
    preferAac = preferAac,
    pictureInPicture = pictureInPicture,
    autoSwitchLine = autoSwitchLine,
    bufferTimes = bufferTimes,
    playCache = playCache,
    exoCacheSizeMb = exoCacheSizeMb,
    preloadNextEpisode = preloadNextEpisode,
    preloadDuration = preloadDuration,
)

internal fun playbackSettingsActions(): PlaybackSettingsActions = PlaybackSettingsActions(
    setPlayType = PlaybackSettingsStore::setPlayType,
    setPlayRender = { render ->
        if (render == 0 && PlaybackSettingsStore.current.playTunnel) PlaybackSettingsStore.setPlayTunnel(false)
        PlaybackSettingsStore.setPlayRender(render)
    },
    setPlayScale = PlaybackSettingsStore::setPlayScale,
    setExoDecode = PlaybackSettingsStore::setExoDecode,
    setAnime4kTier = PlaybackSettingsStore::setAnime4kTier,
    setKernelPrewarm = PlaybackSettingsStore::setKernelPrewarm,
    setPlayTunnel = { enabled ->
        if (enabled && PlaybackSettingsStore.current.playRender != 1) PlaybackSettingsStore.setPlayRender(1)
        PlaybackSettingsStore.setPlayTunnel(enabled)
    },
    setPreferAac = PlaybackSettingsStore::setPreferAac,
    setPictureInPicture = PlaybackSettingsStore::setPictureInPicture,
    setAutoSwitchLine = PlaybackSettingsStore::setAutoSwitchLine,
    setBufferTimes = PlaybackSettingsStore::setBufferTimes,
    setPlayCache = PlaybackSettingsStore::setPlayCache,
    setExoCacheSizeMb = PlaybackSettingsStore::setExoCacheSizeMb,
    setPreloadNextEpisode = PlaybackSettingsStore::setPreloadNextEpisode,
    setPreloadDuration = PlaybackSettingsStore::setPreloadDuration,
)
