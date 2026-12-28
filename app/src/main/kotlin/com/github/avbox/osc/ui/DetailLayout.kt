package com.github.avbox.osc.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import coil3.Image
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import com.github.avbox.osc.player.state.PlayerUiState
import com.github.avbox.osc.ui.components.CouiEpisodeSheet
import com.github.avbox.osc.ui.components.PosterBackdrop
import com.github.avbox.osc.ui.components.RegisterOverlayBlurSuppression
import com.github.avbox.osc.ui.components.VodCardMenuState
import com.github.avbox.osc.ui.page.CouiVodCardMenu
import com.github.avbox.osc.ui.platform.noTransition
import com.github.avbox.osc.ui.platform.screenOrientationLandscape
import com.github.avbox.osc.ui.platform.statusBarInsetsIgnoringVisibility
import com.github.avbox.osc.ui.player.CastSheet
import com.github.avbox.osc.ui.player.PlayContainer
import com.github.avbox.osc.ui.player.playerSheetOrientation
import com.github.avbox.osc.ui.theme.AVBoxSubTheme
import com.github.avbox.osc.ui.theme.LocalThemeConfig
import com.github.avbox.osc.ui.theme.customScheme
import com.github.avbox.osc.ui.theme.isDark
import com.github.avbox.osc.ui.theme.isSystemDarkTheme
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.backdrop.couiBackdrop
import com.itos.coui.backdrop.rememberCouiBackdrop
import com.itos.coui.menu.ProvideCouiMenuBackdrop
import com.itos.coui.sheet.CouiSheetOrientation
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

private const val ContentSlideRatio = 0.2f
// 复位落位时飞行海报淡出的进度跨度：与 hero 同图同位置，淡出过程画面本身无变化，
// 只是把 hero 的标题 logo / 渐变平滑溶出来；起飞方向不淡入（实体交接，见 alpha 分支）。
private const val MorphPosterFadeIn = DetailHeroImageRetireProgress

private val MorphPosterArcPeak = 16.dp
private const val MorphPosterSpringPeak = 0.03f
private const val MorphPosterSpringStart = 0.72f

/**
 * 详情页布局的输入集合：状态 + 动画句柄 + 宿主。
 *
 * 只装页面已经算好的值，**不在这里放布局中间量**（`statusTop` / `inlineInset` /
 * `sourceRect` 等一律由 [DetailPageLayout] 内部按同一口径推导），避免出现两份几何来源。
 */
internal class DetailLayoutState(
    val uiState: DetailUiState,
    val host: DetailHost,
    val listState: LazyListState,
    val playMode: DetailPlayMode,
    val full: Boolean,
    val fullBox: Boolean,
    val pipMode: Boolean,
    val inTransition: Boolean,
    val enteringFullscreen: Boolean,
    val exitingFullscreen: Boolean,
    val fullscreenOrigin: DetailPlayMode,
    val flatHero: Boolean,
    val morph: Animatable<Float, AnimationVector1D>,
    val slideAnim: Animatable<Float, AnimationVector1D>,
    val backdropSource: String,
    val seed: Int?,
    val playerContainer: PlayContainer?,
    val vodMenu: VodCardMenuState,
)

/**
 * 布局回抛给页面的动作。三个写入点的状态都归页面所有：
 * 背景取色 / 海报图地址 / 卡片菜单跳搜索，布局侧只负责调用。
 */
internal class DetailLayoutActions(
    val onBackdropImage: (Image) -> Unit,
    val onBackdropPic: (String) -> Unit,
    val onVodMenuSearch: (String) -> Unit,
)

private fun slideProgressOf(layout: DetailLayoutState): () -> Float = {
    if (layout.inTransition) {
        layout.slideAnim.value.coerceIn(0f, 1f)
    } else if (layout.full) {
        1f
    } else {
        0f
    }
}

private fun fullFromInlineOf(layout: DetailLayoutState): Boolean =
    layout.fullscreenOrigin == DetailPlayMode.Inline &&
        (layout.enteringFullscreen || layout.full || layout.fullBox)

/**
 * 详情页视觉树：主题 → 三级背景/内容/播放器/覆盖层 → 侧滑集数面板。
 * 转场几何（morph 位置、slide 位移、播放器落位）全部在这里从 [DetailLayoutState] 推导。
 */
@Composable
internal fun DetailPageLayout(
    layout: DetailLayoutState,
    actions: DetailLayoutActions,
    episodeSheetVisible: MutableState<Boolean>,
) {
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    val isLandscapeNow = screenOrientationLandscape()
    val pageBackdrop = rememberCouiBackdrop()
    val flatHeroBackdrop = rememberCouiBackdrop()
    var slideWidthPx by remember { mutableFloatStateOf(0f) }

    val statusTop = with(density) { statusBarInsetsIgnoringVisibility().getTop(this).toDp() }
    // 小窗高度固定 16:9：不跟随片源比例，宽银幕/4:3 内容在容器内 letterbox。
    // 好处是进入/退出时播放器、紧凑头、缩略图与下方列表位置永远稳定，
    // 也不需要为了真实比例再做一次高度补间（那会让整页在转场后重组十来帧）。
    val playerHeight = minOf(configuration.screenWidthDp, configuration.screenHeightDp).dp * 9f / 16f
    val inlineInset = statusTop + playerHeight

    val sourceRect = DpRect(
        left = 0f,
        top = 0f,
        width = configuration.screenWidthDp.toFloat(),
        height = couiDetailHeroImageBlockHeight(configuration.screenHeightDp).value,
    )
    // 与 DetailInlineHeader 的 offset + padding 用同一套 px 取整：round(a+b) 与
    // round(a)+round(b) 在非整数 density 下会差 1px，交棒时看起来是边缘抖一下。
    val targetTop = with(density) {
        (inlineInset.roundToPx() + DetailInlineHeaderVerticalPadding.roundToPx()).toDp().value
    }
    val targetRect = DpRect(
        left = DetailInlineHeaderHorizontalPadding.value,
        top = targetTop,
        width = DetailInlinePosterWidth.value,
        height = DetailInlinePosterHeight.value,
    )

    val morphProgress: () -> Float = remember(layout.morph) {
        { layout.morph.value.coerceIn(0f, 1f) }
    }
    val playerInline = layout.playMode == DetailPlayMode.Inline && !layout.fullBox && !layout.inTransition
    val inlineFullEnter = layout.enteringFullscreen && layout.fullscreenOrigin == DetailPlayMode.Inline
    val exitPlayerBox by remember(layout.playMode, layout.fullBox, layout.inTransition) {
        derivedStateOf {
            layout.playMode == DetailPlayMode.Detail && !layout.fullBox && !layout.inTransition &&
                layout.morph.value > 0f
        }
    }
    val playerBoxActive = playerInline || exitPlayerBox || inlineFullEnter
    val sideSlideEpisodeSheet = layout.fullBox && isLandscapeNow

    val themeConfig = LocalThemeConfig.current
    val darkTheme = themeConfig.isDark(isSystemDarkTheme()) || layout.flatHero
    val colorScheme = layout.seed?.let { argb ->
        remember(argb, darkTheme, themeConfig.specVersion) {
            customScheme(argb, darkTheme, themeConfig.style, themeConfig.specVersion)
        }
    } ?: MaterialTheme.colorScheme

    AVBoxSubTheme(dark = darkTheme, colorScheme = colorScheme) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { slideWidthPx = it.width.toFloat() },
        ) {
            if (!layout.pipMode) {
                ProvideCouiMenuBackdrop(isolateContent = false) { windowModifier ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(windowModifier)
                            .background(MaterialTheme.colorScheme.surface),
                    ) {
                        DetailBackdropLayer(layout, pageBackdrop, flatHeroBackdrop, actions)
                        DetailContentPane(
                            layout = layout,
                            pageBackdrop = pageBackdrop,
                            flatHeroBackdrop = flatHeroBackdrop,
                            inlineInset = inlineInset,
                            slideWidthPx = slideWidthPx,
                            morphProgress = morphProgress,
                        )
                        if (playerBoxActive) {
                            DetailStatusScrim(statusTop = statusTop, morphProgress = morphProgress)
                        }
                    }
                    if (!sideSlideEpisodeSheet) {
                        DetailEpisodeSheet(layout, episodeSheetVisible, CouiSheetOrientation.Bottom)
                    }
                    CouiVodCardMenu(layout.vodMenu) { actions.onVodMenuSearch(it) }
                    layout.playerContainer?.uiState()?.let { PlayerCastOverlay(it, layout.fullBox) }
                }
            }

            DetailPlayerPane(
                layout = layout,
                statusTop = statusTop,
                playerHeight = playerHeight,
                slideWidthPx = slideWidthPx,
                playerBoxActive = playerBoxActive,
            )
            DetailOverlayLayer(
                layout = layout,
                sourceRect = sourceRect,
                targetRect = targetRect,
                morphProgress = morphProgress,
            )
        }

        if (!layout.pipMode && sideSlideEpisodeSheet) {
            DetailEpisodeSheet(layout, episodeSheetVisible, CouiSheetOrientation.End)
        }
    }
}

@Composable
private fun DetailEpisodeSheet(
    layout: DetailLayoutState,
    visible: MutableState<Boolean>,
    orientation: CouiSheetOrientation,
) {
    CouiEpisodeSheet(
        visible = visible,
        state = layout.uiState,
        host = layout.host,
        showQuality = layout.full,
        orientation = orientation,
    )
}

@Composable
private fun DetailBackdropLayer(
    layout: DetailLayoutState,
    pageBackdrop: CouiBackdrop,
    flatHeroBackdrop: CouiBackdrop,
    actions: DetailLayoutActions,
) {
    if (layout.flatHero) {
        DetailFlatBackdrop(
            state = layout.uiState,
            host = layout.host,
            listState = layout.listState,
            layerModifier = Modifier.couiBackdrop(pageBackdrop),
            heroLayerModifier = Modifier.couiBackdrop(flatHeroBackdrop),
            onImage = actions.onBackdropImage,
            onBackdropPic = actions.onBackdropPic,
        )
    } else {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .couiBackdrop(pageBackdrop)
                .background(MaterialTheme.colorScheme.surface),
        ) {
            PosterBackdrop(
                pic = layout.backdropSource,
                onImage = actions.onBackdropImage,
            )
        }
    }
}

@Composable
private fun DetailContentPane(
    layout: DetailLayoutState,
    pageBackdrop: CouiBackdrop,
    flatHeroBackdrop: CouiBackdrop,
    inlineInset: Dp,
    slideWidthPx: Float,
    morphProgress: () -> Float,
) {
    val slideProgress = slideProgressOf(layout)
    val fullFromInline = fullFromInlineOf(layout)
    val morphImage = layout.backdropSource.ifEmpty { layout.uiState.info?.pic.orEmpty() }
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
                },
            ),
    ) {
        CompositionLocalProvider(
            LocalDetailPlayProgress provides morphProgress,
            LocalDetailHeroImage provides morphImage,
        ) {
            CouiDetailPage(
                state = layout.uiState,
                host = layout.host,
                listState = layout.listState,
                inlineInset = inlineInset,
                detailSeed = layout.seed,
                fallbackBackdrop = pageBackdrop,
                flatHeroBackdrop = flatHeroBackdrop,
                modifier = Modifier.drawWithContent {
                    if (!layout.fullBox || layout.exitingFullscreen) drawContent()
                },
            )
        }
    }
}

@Composable
private fun DetailStatusScrim(statusTop: Dp, morphProgress: () -> Float) {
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

@Composable
private fun BoxScope.DetailPlayerPane(
    layout: DetailLayoutState,
    statusTop: Dp,
    playerHeight: Dp,
    slideWidthPx: Float,
    playerBoxActive: Boolean,
) {
    val playerContainer = layout.playerContainer
    val inlineInsetPx = with(LocalDensity.current) { (statusTop + playerHeight).toPx() }
    // 播放器块跟随海报一起下移落位；收起时沿同一曲线向上滑出画面。
    // 与海报落位、头部高度收缩共用同一归一终点，三者同刻停止。
    val playerSlideOffset: () -> IntOffset = remember(inlineInsetPx, layout.morph) {
        {
            val slide = inlineSettleProgress(layout.morph.value)
            IntOffset(0, -(inlineInsetPx * (1f - slide)).roundToInt())
        }
    }
    val slideProgress = slideProgressOf(layout)
    val fullFromInline = fullFromInlineOf(layout)
    // 容器被延后创建时先用黑底占位：播放器区域仍随海报同节奏滑入/退出，不会等视图就绪后突然出现。
    if (layout.pipMode || playerBoxActive || playerContainer != null) {
        Box(
            modifier = when {
                layout.pipMode -> Modifier
                    .fillMaxSize()
                    .background(Color.Black)

                playerBoxActive -> Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(top = statusTop)
                    .height(playerHeight)
                    .offset { playerSlideOffset() }
                    .background(Color.Black)

                else -> Modifier
                    .fillMaxSize()
                    .offset {
                        val x = if (fullFromInline) 0f else (1f - slideProgress()) * slideWidthPx
                        IntOffset(x.toInt(), 0)
                    }
                    .background(Color.Black)
            },
        ) {
            if (playerContainer != null) {
                if (layout.pipMode || playerBoxActive || layout.fullBox || layout.inTransition || layout.full) {
                    RegisterOverlayBlurSuppression()
                }
                AndroidView(
                    factory = { playerContainer },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

@Composable
private fun DetailOverlayLayer(
    layout: DetailLayoutState,
    sourceRect: DpRect,
    targetRect: DpRect,
    morphProgress: () -> Float,
) {
    val morphImage = layout.backdropSource.ifEmpty { layout.uiState.info?.pic.orEmpty() }
    // 显隐判定只在跨越端点时变化，不会因每帧进度变化而整页重组。
    // Inline 稳态（morph=1）也保持组合（alpha=0 不参与绘制、无输入处理不挡触摸）：
    // 退出小窗时 morph 离开 1 的第一帧是真缩略图与飞行海报的同帧双切，飞行海报
    // 若此刻才重组、位图尚未就绪会出现“海报先消失再出现”的空窗；常驻组合保证
    // 接管那一帧一定有画。
    val morphVisible by remember(layout.playMode, layout.flatHero, morphImage, layout.pipMode) {
        derivedStateOf {
            !layout.pipMode && !layout.flatHero && morphImage.isNotEmpty() && when (layout.playMode) {
                DetailPlayMode.Inline -> true
                DetailPlayMode.Detail -> layout.morph.value > 0f
                DetailPlayMode.Fullscreen -> false
            }
        }
    }
    if (morphVisible) {
        DetailMorphPoster(
            progress = morphProgress,
            source = sourceRect,
            target = targetRect,
            imageUrl = morphImage,
            entering = layout.playMode == DetailPlayMode.Inline,
        )
    }
    if (layout.inTransition && !layout.pipMode) {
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

private data class DpRect(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
)

private fun lerpFloat(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction

private fun morphPosterSpring(settle: Float): Float {
    if (settle <= MorphPosterSpringStart || settle >= DetailInlineSettleProgress) return 0f
    val t = (settle - MorphPosterSpringStart) / (DetailInlineSettleProgress - MorphPosterSpringStart)
    return MorphPosterSpringPeak * sin(PI * t).toFloat()
}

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
                val arc = MorphPosterArcPeak.value * 4f * p * (1f - p)
                val widthPx = lerpFloat(source.width, target.width, p).dp.roundToPx()
                val heightPx = lerpFloat(source.height, target.height, p).dp.roundToPx()
                val leftPx = (lerpFloat(source.left, target.left, p) + arc).dp.roundToPx()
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
                val spring = morphPosterSpring(inlineSettleProgress(p))
                scaleX = 1f + spring
                scaleY = 1f + spring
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
private fun PlayerCastOverlay(state: PlayerUiState, fullBox: Boolean) {
    CastSheet(
        payload = state.castSheet,
        onDismiss = state::dismissCastSheet,
        // 详情页未进播放全屏一律底部弹出；全屏后横屏侧滑、竖屏底部。
        orientation = if (fullBox) playerSheetOrientation() else CouiSheetOrientation.Bottom,
    )
}
