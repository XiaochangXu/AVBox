package com.github.avbox.osc.ui.settings

data class PlaybackSettingsUi(
    val playType: Int = 2,
    val playRender: Int = 1,
    val playScale: Int = 0,
    val exoDecode: String = "",
    val anime4kTier: String = "",
    val kernelPrewarm: Boolean = true,
    val playTunnel: Boolean = false,
    val preferAac: Boolean = false,
    val pictureInPicture: Boolean = false,
    val autoSwitchLine: Boolean = true,
    val bufferTimes: Int = 3,
    val playCache: Boolean = false,
    val exoCacheSizeMb: Int = 512,
    val preloadNextEpisode: Boolean = false,
    val preloadDuration: Int = 60,
)

data class PlaybackSettingsActions(
    val setPlayType: (Int) -> Unit = {},
    val setPlayRender: (Int) -> Unit = {},
    val setPlayScale: (Int) -> Unit = {},
    val setExoDecode: (String) -> Unit = {},
    val setAnime4kTier: (String) -> Unit = {},
    val setKernelPrewarm: (Boolean) -> Unit = {},
    val setPlayTunnel: (Boolean) -> Unit = {},
    val setPreferAac: (Boolean) -> Unit = {},
    val setPictureInPicture: (Boolean) -> Unit = {},
    val setAutoSwitchLine: (Boolean) -> Unit = {},
    val setBufferTimes: (Int) -> Unit = {},
    val setPlayCache: (Boolean) -> Unit = {},
    val setExoCacheSizeMb: (Int) -> Unit = {},
    val setPreloadNextEpisode: (Boolean) -> Unit = {},
    val setPreloadDuration: (Int) -> Unit = {},
)
