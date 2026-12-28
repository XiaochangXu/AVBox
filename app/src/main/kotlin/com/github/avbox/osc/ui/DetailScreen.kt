package com.github.avbox.osc.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.github.avbox.osc.ui.components.HomeBackdrop
import com.github.avbox.osc.ui.components.ImagePalette
import com.github.avbox.osc.ui.components.rememberVodCardMenuState
import com.github.avbox.osc.ui.page.jumpToSearch
import com.github.avbox.osc.ui.platform.screenOrientationLandscape
import com.github.avbox.osc.ui.theme.LocalThemeConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 详情页入口：只做状态订阅、effect 装配与布局输入打包。
 * 转场几何与视觉树在 `DetailLayout.kt`（[DetailPageLayout]），此处不写布局代码。
 */
@Composable
fun DetailScreen(activity: DetailActivity, vm: DetailViewModel) {
    val menuContext = LocalContext.current
    val pageState by vm.pageState.collectAsState()
    val full by vm.fullScreen.collectAsState()
    val playMode by vm.playMode.collectAsState()
    val fullscreenOrigin by vm.fullscreenOrigin.collectAsState()
    val rotating by vm.rotating.collectAsState()
    val playSignal by vm.playSignal.collectAsState()
    val enteringFullscreen by vm.enteringFullscreen.collectAsState()
    val exitingFullscreen by vm.exitingFullscreen.collectAsState()
    val vodMenu = rememberVodCardMenuState(
        lookupCollected = vm::isVideoCollected,
        onCollectToggle = vm::toggleVideoCollect,
    )

    val listState = rememberLazyListState()
    val heroGone by remember(listState) {
        derivedStateOf { listState.firstVisibleItemIndex > 0 }
    }
    val configuration = LocalConfiguration.current
    val flatHero = flatHeroLayout(
        configuration.smallestScreenWidthDp,
        configuration.screenWidthDp,
        configuration.screenHeightDp,
    )
    val isLandscapeNow = screenOrientationLandscape()
    val fullBox = DetailFullScreenFrame.fullBox(rotating, full, isLandscapeNow)
    val inTransition = enteringFullscreen || exitingFullscreen

    val morph = remember { Animatable(if (playMode == DetailPlayMode.Inline) 1f else 0f) }

    val container = activity.playContainer
    val pipMode = container?.uiState()?.pipMode == true
    val scope = rememberCoroutineScope()
    var backdropPic by remember { mutableStateOf("") }
    var backdropSeed by remember { mutableStateOf<Int?>(null) }
    val pendingPic = vm.pendingPicture
    val backdropSource = backdropPic.ifEmpty { pendingPic }
    val backdropSeedArgb = backdropSeed ?: HomeBackdrop.seedOf(pendingPic)
    val themeConfig = LocalThemeConfig.current
    val schemeSeed = backdropSeedArgb ?: if (flatHero) themeConfig.seedArgb else null

    val uiState = detailUiState(vm)
    val host = rememberDetailHost(
        activity = activity,
        vm = vm,
        onPosterPicture = { url -> backdropPic = url },
        onSeedColor = { argb -> if (argb != null) backdropSeed = argb },
    )

    DetailPageEffects(
        vm = vm,
        activity = activity,
        pageState = pageState,
        playMode = playMode,
        heroGone = heroGone,
        flatHero = flatHero,
        onResetBackdrop = {
            backdropPic = ""
            backdropSeed = null
        },
    )

    DetailPlaybackEffects(
        vm = vm,
        activity = activity,
        morph = morph,
        full = full,
        playSignal = playSignal,
        pipMode = pipMode,
    )

    var musicWatch by remember { mutableStateOf(false) }
    var musicArmed by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { musicWatch = true }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { musicWatch = false }
    LaunchedEffect(playSignal) {
        if (playSignal > 0) musicArmed = true
    }
    val musicAutoOpenPage by vm.musicAutoOpenPage.collectAsState()
    LaunchedEffect(musicWatch, musicArmed, musicAutoOpenPage) {
        if (!musicWatch || !musicArmed || !musicAutoOpenPage) return@LaunchedEffect
        while (musicArmed) {
            snapshotFlow { activity.playContainer?.uiState()?.playState }
                .first { activity.musicPlaybackDetected() }
            if (activity.handOffToMusicPlayer()) {
                musicArmed = false
            } else {
                delay(300)
            }
        }
    }

    val slideAnim = remember { Animatable(0f) }

    DetailTransitionEffects(
        vm = vm,
        activity = activity,
        playMode = playMode,
        full = full,
        enteringFullscreen = enteringFullscreen,
        exitingFullscreen = exitingFullscreen,
        fullscreenOrigin = fullscreenOrigin,
        pipMode = pipMode,
        flatHero = flatHero,
        listState = listState,
        morph = morph,
        slideAnim = slideAnim,
        inTransition = inTransition,
    )

    val episodeSheetVisible = remember { mutableStateOf(uiState.episodeSheetOpen) }
    LaunchedEffect(uiState.episodeSheetOpen) {
        episodeSheetVisible.value = uiState.episodeSheetOpen
    }

    DetailPageLayout(
        layout = DetailLayoutState(
            uiState = uiState,
            host = host,
            listState = listState,
            playMode = playMode,
            full = full,
            fullBox = fullBox,
            pipMode = pipMode,
            inTransition = inTransition,
            enteringFullscreen = enteringFullscreen,
            exitingFullscreen = exitingFullscreen,
            fullscreenOrigin = fullscreenOrigin,
            flatHero = flatHero,
            morph = morph,
            slideAnim = slideAnim,
            backdropSource = backdropSource,
            seed = schemeSeed,
            playerContainer = container,
            vodMenu = vodMenu,
        ),
        actions = DetailLayoutActions(
            onBackdropImage = { image ->
                scope.launch {
                    val seed = withContext(Dispatchers.Default) { ImagePalette.seedOf(image) }
                    if (seed != null && backdropSeed == null) backdropSeed = seed
                }
            },
            onBackdropPic = { backdropPic = it },
            onVodMenuSearch = {
                activity.suppressPipOnce()
                menuContext.jumpToSearch(it)
            },
        ),
        episodeSheetVisible = episodeSheetVisible,
    )
}

@Composable
private fun detailUiState(vm: DetailViewModel): DetailUiState {
    val pageState by vm.pageState.collectAsState()
    val vodUi by vm.vodUi.collectAsState()
    val collected by vm.collected.collectAsState()
    val follow by vm.follow.collectAsState()
    val sourceChips by vm.sourceChips.collectAsState()
    val sourcesSearching by vm.sourcesSearching.collectAsState()
    val qualityOptions by vm.qualityOptions.collectAsState()
    val qualitySelected by vm.qualitySelected.collectAsState()
    val episodeSheet by vm.episodeSheet.collectAsState()
    val fullScreen by vm.fullScreen.collectAsState()
    val playMode by vm.playMode.collectAsState()
    val posterStyleCode by vm.tmdbPosterStyleCode.collectAsState()
    val tmdbDetail by vm.tmdbDetail.collectAsState()
    val tmdbLogoPath by vm.tmdbLogoPath.collectAsState()
    val tmdbEpisodeMeta by vm.tmdbEpisodeMeta.collectAsState()
    val heroImages by vm.tmdbHeroImages.collectAsState()
    val heroBackdrops by vm.tmdbHeroBackdrops.collectAsState()
    val posterPath by vm.tmdbPosterPath.collectAsState()
    val person by vm.tmdbPerson.collectAsState()
    return DetailUiState(
        pageState = pageState,
        info = vodUi?.info,
        collected = collected,
        followed = follow != null,
        followUpdateDays = follow?.updateDays,
        followUpdateHour = follow?.updateHour ?: 21,
        currentSourceName = vm.currentSource?.name ?: vm.firstsourceKey,
        sourceChips = sourceChips.map { DetailSourceChip(it.key, it.name) },
        sourcesSearching = sourcesSearching,
        qualityOptions = qualityOptions,
        qualitySelected = qualitySelected,
        episodeSheetOpen = episodeSheet,
        fullScreen = fullScreen,
        playMode = playMode,
        posterStyleCode = posterStyleCode,
        tmdbDetail = tmdbDetail,
        tmdbLogoPath = tmdbLogoPath,
        tmdbEpisodeMeta = tmdbEpisodeMeta,
        tmdbHeroImages = heroImages,
        tmdbHeroBackdrops = heroBackdrops,
        tmdbPosterPath = posterPath,
        tmdbPerson = person,
    )
}

@Composable
private fun rememberDetailHost(
    activity: DetailActivity,
    vm: DetailViewModel,
    onPosterPicture: (String) -> Unit,
    onSeedColor: (Int?) -> Unit,
): DetailHost = remember(activity, vm) {
    object : DetailHost {
        override fun onBack() {
            activity.onBackPressedDispatcher.onBackPressed()
        }

        override fun onPlay() {
            vm.onPlayRequested(DetailPlaybackEntry.PlayCapsule)
        }

        override fun onMusic() {
            activity.openMusicPlayer()
        }

        override fun onCast() {
            activity.openCast()
        }

        override fun onCollectToggle() {
            vm.toggleCollect()
        }

        override fun onFollowSave(days: Set<Int>, hour: Int) {
            vm.saveFollow(days, hour)
        }

        override fun onEpisodeClick(index: Int) {
            vm.onEpisodeClick(index)
        }

        override fun onEpisodeSheetOpen() {
            vm.showEpisodeSheet()
        }

        override fun onEpisodeSheetDismiss() {
            vm.dismissEpisodeSheet()
        }

        override fun onFlagClick(flag: String) {
            vm.onFlagClick(flag)
        }

        override fun onQualitySwitch(index: Int) {
            vm.switchQuality(index)
        }

        override fun onSourceSwitch(sourceKey: String) {
            vm.candidateForKey(sourceKey)?.let { vm.switchSource(it) }
        }

        override fun onToggleReverse() {
            vm.toggleReverse()
        }

        override fun onPosterPicture(url: String) {
            onPosterPicture.invoke(url)
        }

        override fun onSeedColor(argb: Int?) {
            onSeedColor.invoke(argb)
        }

        override fun seasonHintFor(name: String?, flag: String?): Int? = vm.seasonHintFor(name, flag)

        override fun ensureTmdbDetail(name: String?, altName: String?, year: Int) {
            vm.ensureTmdbDetail(name, altName, year)
        }

        override fun ensureTmdbLogo(title: String?, altTitle: String?, year: Int) {
            vm.ensureTmdbLogo(title, altTitle, year)
        }

        override fun ensureTmdbEpisodeMeta(
            name: String?,
            altName: String?,
            year: Int,
            episodeCount: Int,
            seasonHint: Int?,
            episodeNumbers: List<Int>,
        ) {
            vm.ensureTmdbEpisodeMeta(name, altName, year, episodeCount, seasonHint, episodeNumbers)
        }

        override fun ensureTmdbHeroImages(title: String?, altTitle: String?, year: Int) {
            vm.ensureTmdbHeroImages(title, altTitle, year)
        }

        override fun ensureTmdbHeroBackdrops(title: String?, altTitle: String?, year: Int) {
            vm.ensureTmdbHeroBackdrops(title, altTitle, year)
        }

        override fun ensureTmdbPerson(id: Int) {
            vm.ensureTmdbPerson(id)
        }

        override fun ensureTmdbPosterPath(title: String?, altTitle: String?, year: Int) {
            vm.ensureTmdbPosterPath(title, altTitle, year)
        }
    }
}
