package com.github.avbox.osc.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import coil3.request.ImageRequest
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import com.github.avbox.osc.ui.platform.PlatformToast
import com.github.avbox.osc.ui.platform.noTransition
import com.github.avbox.osc.ui.platform.screenOrientationLandscape
import com.github.avbox.osc.ui.platform.statusBarInsetsIgnoringVisibility
import com.github.avbox.osc.player.state.PlayerUiState
import com.github.avbox.osc.ui.player.CastSheet
import com.github.avbox.osc.ui.components.HomeBackdrop
import com.github.avbox.osc.ui.components.ImagePalette
import com.github.avbox.osc.ui.components.LocalTopBarGlassBackdrop
import com.github.avbox.osc.ui.components.PosterBackdrop
import com.github.avbox.osc.ui.components.RegisterOverlayBlurSuppression
import com.github.avbox.osc.ui.components.VodCardMenu
import com.github.avbox.osc.ui.components.motionFastSpatialSpec
import com.github.avbox.osc.ui.components.motionSlowSpatialSpec
import com.github.avbox.osc.ui.components.motionSpatialSpec
import com.github.avbox.osc.ui.components.rememberVodCardMenuState
import com.github.avbox.osc.ui.theme.LocalThemeConfig
import com.github.avbox.osc.ui.theme.customScheme
import com.github.avbox.osc.ui.theme.isDark
import com.github.avbox.osc.ui.theme.isSystemDarkTheme
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import com.github.avbox.osc.ui.page.jumpToSearch

private const val ContentSlideRatio = 0.2f
// 复位落位时飞行海报淡出的进度跨度：与 hero 同图同位置，淡出过程画面本身无变化，
// 只是把 hero 的标题 logo / 渐变平滑溶出来；起飞方向不淡入（实体交接，见 alpha 分支）。
private const val MorphPosterFadeIn = DetailHeroImageRetireProgress

@OptIn(ExperimentalMaterial3Api::class)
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
    LaunchedEffect(heroGone, flatHero, playMode) {
        activity.setStatusBarIconsLight(heroGone && !flatHero && playMode != DetailPlayMode.Inline)
    }

    val isLandscapeNow = screenOrientationLandscape()
    val fullBox = DetailFullScreenFrame.fullBox(rotating, full, isLandscapeNow)
    val inTransition = enteringFullscreen || exitingFullscreen
    val inlineFullEnter = enteringFullscreen && fullscreenOrigin == DetailPlayMode.Inline
    val fullFromInline = fullscreenOrigin == DetailPlayMode.Inline && (enteringFullscreen || full || fullBox)
    val playerInline = playMode == DetailPlayMode.Inline && !fullBox && !inTransition
    val statusTop = with(LocalDensity.current) { statusBarInsetsIgnoringVisibility().getTop(this).toDp() }

    val morph = remember { Animatable(if (playMode == DetailPlayMode.Inline) 1f else 0f) }
    val morphProgress: () -> Float = remember(morph) { { morph.value.coerceIn(0f, 1f) } }
    var lastPlayMode by remember { mutableStateOf(playMode) }

    // 小窗高度固定 16:9：不跟随片源比例，宽银幕/4:3 内容在容器内 letterbox。
    // 好处是进入/退出时播放器、紧凑头、缩略图与下方列表位置永远稳定，
    // 也不需要为了真实比例再做一次高度补间（那会让整页在转场后重组十来帧）。
    val playerHeight = minOf(configuration.screenWidthDp, configuration.screenHeightDp).dp * 9f / 16f
    val inlineInset = statusTop + playerHeight
    val exitPlayerBox by remember(playMode, fullBox, inTransition) {
        derivedStateOf {
            playMode == DetailPlayMode.Detail && !fullBox && !inTransition && morph.value > 0f
        }
    }
    val playerBoxActive = playerInline || exitPlayerBox || inlineFullEnter
    val inlineInsetPx = with(LocalDensity.current) { inlineInset.toPx() }
    // 播放器块跟随海报一起下移落位；收起时沿同一曲线向上滑出画面。
    // 与海报落位、头部高度收缩共用同一归一终点，三者同刻停止。
    val playerSlideOffset: () -> IntOffset = remember(inlineInsetPx, morph) {
        {
            val slide = inlineSettleProgress(morph.value)
            IntOffset(0, -(inlineInsetPx * (1f - slide)).roundToInt())
        }
    }

    val sourceRect = DpRect(
        left = 0f,
        top = 0f,
        width = configuration.screenWidthDp.toFloat(),
        height = detailHeroImageHeight(configuration.screenHeightDp).value,
    )
    // 与 DetailInlineHeader 的 offset + padding 用同一套 px 取整：round(a+b) 与
    // round(a)+round(b) 在非整数 density 下会差 1px，交棒时看起来是边缘抖一下。
    val targetTop = with(LocalDensity.current) {
        (inlineInset.roundToPx() + DetailInlineHeaderVerticalPadding.roundToPx()).toDp().value
    }
    val targetRect = DpRect(
        left = DetailInlineHeaderHorizontalPadding.value,
        top = targetTop,
        width = DetailInlinePosterWidth.value,
        height = DetailInlinePosterHeight.value,
    )
    var slideWidthPx by remember { mutableFloatStateOf(0f) }

    val container = activity.playContainer
    val scope = rememberCoroutineScope()
    var backdropPic by remember { mutableStateOf("") }
    var backdropSeed by remember { mutableStateOf<Int?>(null) }
    val pendingPic = vm.pendingPicture
    val backdropSource = backdropPic.ifEmpty { pendingPic }
    val backdropSeedArgb = backdropSeed ?: HomeBackdrop.seedOf(pendingPic)
    val themeConfig = LocalThemeConfig.current
    val darkTheme = themeConfig.isDark(isSystemDarkTheme()) || flatHero
    val schemeSeed = backdropSeedArgb ?: if (flatHero) themeConfig.seedArgb else null
    val colorScheme = schemeSeed?.let { argb ->
        remember(argb, darkTheme) {
            customScheme(argb, darkTheme, themeConfig.style)
        }
    } ?: MaterialTheme.colorScheme

    val uiState = detailUiState(vm)
    val morphImage = backdropSource.ifEmpty { uiState.info?.pic.orEmpty() }
    // 显隐判定只在跨越端点时变化，不会因每帧进度变化而整页重组。
    // Inline 稳态（morph=1）也保持组合（alpha=0 不参与绘制、无输入处理不挡触摸）：
    // 退出小窗时 morph 离开 1 的第一帧是真缩略图与飞行海报的同帧双切，飞行海报
    // 若此刻才重组、位图尚未就绪会出现“海报先消失再出现”的空窗；常驻组合保证
    // 接管那一帧一定有画。
    val morphVisible by remember(playMode, flatHero, morphImage) {
        derivedStateOf {
            !flatHero && morphImage.isNotEmpty() && when (playMode) {
                DetailPlayMode.Inline -> true
                DetailPlayMode.Detail -> morph.value > 0f
                DetailPlayMode.Fullscreen -> false
            }
        }
    }
    val host = rememberDetailHost(
        activity = activity,
        vm = vm,
        onPosterPicture = { url -> backdropPic = url },
        onSeedColor = { argb -> if (argb != null) backdropSeed = argb },
    )
    val fastSpatialSpec = motionFastSpatialSpec<Float>()
    val spatialSpec = motionSpatialSpec<Float>()
    val slowSpatialSpec = motionSlowSpatialSpec<Float>()

    LaunchedEffect(pageState) {
        if (pageState is DetailPageState.Loading) {
            backdropPic = ""
            backdropSeed = null
        }
    }

    LaunchedEffect(pageState) {
        if (pageState is DetailPageState.Ready) {
            withFrameNanos { }
            withFrameNanos { }
            activity.preheatWebView()
        }
    }

    // 小窗起播时先让海报/播放器把落位动画走完，再初始化播放器与起播。
    // PlayContainer 的 inflate 与 setData 都在主线程，若和转场同帧执行会直接吞掉首帧。
    // 等 0.92 而不是 1：玩家/头部/海报在这个点已经全部到达终态（剩余只是弹簧尾巴，
    // 画面不再变化），可少等约 80ms，且 init 抢占主线程时不会造成可见卡顿。
    // 返回 false 表示落位途中已被取消（通常用户按了返回），本次不应再起播。
    suspend fun awaitInlineLanding(): Boolean {
        if (vm.playMode.value != DetailPlayMode.Inline) return true
        snapshotFlow { morph.value }.first { it >= DetailInlineSettleProgress }
        return vm.playMode.value != DetailPlayMode.Detail
    }

    LaunchedEffect(full, playSignal) {
        if (activity.playContainer == null && (full || playSignal > 0)) {
            if (!awaitInlineLanding()) return@LaunchedEffect
            activity.ensurePlayContainer()
        }
    }

    LaunchedEffect(playMode) {
        activity.applyPlayMode()
        val from = lastPlayMode
        lastPlayMode = playMode
        val atTop = listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
        val animate = atTop && !flatHero
        when {
            playMode == DetailPlayMode.Inline && morph.value < 1f -> {
                if (from == DetailPlayMode.Detail && !atTop) listState.scrollToItem(0)
                if (animate) {
                    morph.animateTo(
                        targetValue = 1f,
                        animationSpec = slowSpatialSpec,
                    )
                } else {
                    morph.snapTo(1f)
                }
            }

            playMode == DetailPlayMode.Detail && morph.value > 0f -> {
                if (from == DetailPlayMode.Inline && !atTop) listState.scrollToItem(0)
                if (animate) {
                    morph.animateTo(
                        targetValue = 0f,
                        animationSpec = spatialSpec,
                    )
                } else {
                    morph.snapTo(0f)
                }
            }

            playMode == DetailPlayMode.Fullscreen -> {
                val target = if (from == DetailPlayMode.Inline) 1f else 0f
                if (morph.value != target) {
                    morph.animateTo(target, fastSpatialSpec)
                }
            }
        }
    }

    LaunchedEffect(vm) {
        vm.playbackCommands.collect { command ->
            val c = activity.playContainer ?: return@collect
            when (command) {
                is PlaybackCommand.StopForContentSwitch -> {
                    c.stopForContentSwitch()
                    vm.collapseInline()
                }
                is PlaybackCommand.StopForSourceSwitch -> c.stopForSourceSwitch(command.tip)
                is PlaybackCommand.ClearSourceSwitchTip -> c.clearSourceSwitchTip()
                is PlaybackCommand.SetEpisodeSheetOpen -> c.setEpisodeSheetOpen(command.open)
                is PlaybackCommand.SelectQuality -> c.selectQuality(command.position)
            }
        }
    }

    LaunchedEffect(playSignal) {
        if (playSignal > 0) {
            if (!awaitInlineLanding()) return@LaunchedEffect
            activity.playCurrent()
        }
    }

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

    fun slideProgress(): Float = if (inTransition) slideAnim.value.coerceIn(0f, 1f) else if (full) 1f else 0f

    LaunchedEffect(playMode, full, exitingFullscreen) {
        if (playMode == DetailPlayMode.Inline && !full && !exitingFullscreen) slideAnim.snapTo(0f)
    }

    LaunchedEffect(enteringFullscreen, exitingFullscreen) {
        when {
            exitingFullscreen -> {
                slideAnim.animateTo(0f, slowSpatialSpec)
                try {
                    vm.onExitSlideFinished()
                } finally {
                    activity.settleRotationAfterExit()
                }
            }

            enteringFullscreen -> {
                activity.settleRotationAfterExit()
                slideAnim.animateTo(1f, slowSpatialSpec)
                vm.onEntrySlideFinished()
            }
        }
    }

    LaunchedEffect(inTransition, container) {
        activity.setPlayerTouchBlocked(inTransition)
    }

    LaunchedEffect(full) {
        if (fullscreenOrigin != DetailPlayMode.Inline) activity.applyFullscreen(full)
    }

    LaunchedEffect(full, enteringFullscreen) {
        if (fullscreenOrigin == DetailPlayMode.Inline) {
            activity.applyFullscreen(full || enteringFullscreen)
        }
    }

    LaunchedEffect(Unit) {
        vm.toastEvent.collect { message ->
            PlatformToast.show(message)
        }
    }

    LaunchedEffect(Unit) {
        vm.finishEvent.collect {
            activity.finish()
        }
    }

    val pageBackdrop = rememberLayerBackdrop(onDraw = { drawContent() })
    MaterialTheme(colorScheme = colorScheme) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { slideWidthPx = it.width.toFloat() }
                .background(MaterialTheme.colorScheme.surface),
        ) {
            if (flatHero) {
                DetailFlatBackdrop(
                    state = uiState,
                    host = host,
                    listState = listState,
                    layerModifier = Modifier.layerBackdrop(pageBackdrop),
                    onImage = { image ->
                        scope.launch {
                            val seed = withContext(Dispatchers.Default) { ImagePalette.seedOf(image) }
                            if (seed != null && backdropSeed == null) backdropSeed = seed
                        }
                    },
                    onBackdropPic = { backdropPic = it },
                )
            } else {
                PosterBackdrop(
                    pic = backdropSource,
                    onImage = { image ->
                        scope.launch {
                            val seed = withContext(Dispatchers.Default) { ImagePalette.seedOf(image) }
                            if (seed != null && backdropSeed == null) backdropSeed = seed
                        }
                    },
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .offset {
                        val x = if (fullFromInline) 0f else -slideProgress() * slideWidthPx * ContentSlideRatio
                        IntOffset(x.toInt(), 0)
                    }
                    .then(
                        if (fullFromInline) {
                            Modifier.graphicsLayer { alpha = (1f - slideProgress()).coerceIn(0f, 1f) }
                        } else {
                            Modifier
                        }
                    ),
            ) {
                CompositionLocalProvider(
                    LocalTopBarGlassBackdrop provides pageBackdrop,
                    LocalDetailPlayProgress provides morphProgress,
                    LocalDetailHeroImage provides morphImage,
                ) {
                    DetailPage(
                        state = uiState,
                        host = host,
                        listState = listState,
                        inlineInset = inlineInset,
                        detailSeed = schemeSeed,
                        modifier = Modifier.drawWithContent {
                            if (!fullBox || exitingFullscreen) drawContent()
                        },
                    )
                }
            }

            val playerContainer = container
            // 容器被延后创建时先用黑底占位：播放器区域仍随海报同节奏滑入/退出，不会等视图就绪后突然出现。
            if (playerBoxActive || playerContainer != null) {
                Box(
                    modifier = if (playerBoxActive) {
                        Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .padding(top = statusTop)
                            .height(playerHeight)
                            .offset { playerSlideOffset() }
                    } else {
                        Modifier
                            .fillMaxSize()
                            .offset {
                                val x = if (fullFromInline) 0f else (1f - slideProgress()) * slideWidthPx
                                IntOffset(x.toInt(), 0)
                            }
                    }.background(Color.Black),
                ) {
                    if (playerContainer != null) {
                        if (playerBoxActive || fullBox || inTransition || full) {
                            RegisterOverlayBlurSuppression()
                        }
                        AndroidView(
                            factory = { playerContainer },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }

            if (playerBoxActive) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(statusTop)
                        .drawBehind {
                            val t = inlineSettleProgress(morphProgress())
                            val eased = t * t * (3f - 2f * t)
                            if (eased <= 0f) return@drawBehind
                            val soft = 1f - eased
                            val drawnHeight = size.height * eased
                            drawRect(
                                brush = Brush.verticalGradient(
                                    *arrayOf(
                                        0f to Color.Black.copy(alpha = eased),
                                        (1f - 0.4f * soft) to Color.Black.copy(alpha = eased),
                                        1f to Color.Black.copy(alpha = eased * (1f - 0.45f * soft)),
                                    ),
                                ),
                                size = Size(size.width, drawnHeight),
                            )
                        },
                )
            }

            container?.uiState()?.let { PlayerCastOverlay(it) }

            if (morphVisible) {
                DetailMorphPoster(
                    progress = morphProgress,
                    source = sourceRect,
                    target = targetRect,
                    imageUrl = morphImage,
                    entering = playMode == DetailPlayMode.Inline,
                )
            }

            if (inTransition) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    awaitPointerEvent().changes.forEach { it.consume() }
                                }
                            }
                        },
                )
            }
        }

        EpisodeSheet(uiState, host, slideFromEnd = fullBox && isLandscapeNow, showQuality = full)
        VodCardMenu(vodMenu) { menuContext.jumpToSearch(it) }
    }
}

private data class DpRect(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
)

private fun lerpFloat(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction

@Composable
private fun DetailMorphPoster(
    progress: () -> Float,
    source: DpRect,
    target: DpRect,
    imageUrl: String,
    entering: Boolean,
) {
    val density = LocalDensity.current
    val context = LocalPlatformContext.current
    val sourceWidthPx = with(density) { source.width.dp.roundToPx() }
    val sourceHeightPx = with(density) { source.height.dp.roundToPx() }
    val heroRequest = remember(context, imageUrl, sourceWidthPx, sourceHeightPx) {
        ImageRequest.Builder(context)
            .data(imageUrl)
            .size(sourceWidthPx, sourceHeightPx)
            .noTransition()
            .build()
    }

    Box(
        modifier = Modifier
            .layout { measurable, constraints ->
                // 落位终点与播放器滑入、头部收缩共用同一常量：三者同刻到达。
                val p = inlineSettleProgress(progress())
                val widthPx = lerpFloat(source.width, target.width, p).dp.roundToPx()
                val heightPx = lerpFloat(source.height, target.height, p).dp.roundToPx()
                val leftPx = lerpFloat(source.left, target.left, p).dp.roundToPx()
                val topPx = lerpFloat(source.top, target.top, p).dp.roundToPx()
                val placeable = measurable.measure(Constraints.fixed(widthPx, heightPx))
                val nodeWidth = if (constraints.maxWidth == Constraints.Infinity) widthPx else constraints.maxWidth
                val nodeHeight = if (constraints.maxHeight == Constraints.Infinity) heightPx else constraints.maxHeight
                layout(nodeWidth, nodeHeight) {
                    placeable.place(leftPx, topPx)
                }
            }
            .graphicsLayer {
                val p = progress().coerceIn(0f, 1f)
                alpha = when {
                    p >= DetailInlineSettleProgress -> 0f
                    entering -> 1f
                    else -> (p / MorphPosterFadeIn).coerceIn(0f, 1f)
                }
                clip = true
                shape = RoundedCornerShape(10.dp * inlineSettleProgress(p))
                compositingStrategy = if (p < DetailHeroFadeOutProgress) {
                    CompositingStrategy.Offscreen
                } else {
                    CompositingStrategy.Auto
                }
            }
            .drawWithContent {
                drawContent()
                val fade = (1f - progress() / DetailHeroFadeOutProgress).coerceIn(0f, 1f)
                if (fade > 0f) {
                    drawRect(
                        brush = Brush.verticalGradient(
                            *DetailHeroFadeStops
                                .map { (position, value) -> position to Color.White.copy(alpha = 1f - value) }
                                .toTypedArray(),
                        ),
                        alpha = fade,
                        blendMode = BlendMode.DstIn,
                    )
                }
            },
    ) {
        AsyncImage(
            model = heroRequest,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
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

@Composable
private fun PlayerCastOverlay(state: PlayerUiState) {
    state.castSheet?.let { sheet ->
        CastSheet(sheet) { state.dismissCastSheet() }
    }
}

