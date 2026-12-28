package com.github.avbox.osc.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.github.avbox.osc.ui.components.CouiBareIconAction
import com.github.avbox.osc.ui.components.CouiDetailPlayButton
import com.github.avbox.osc.ui.components.CouiDetailTopActions
import com.github.avbox.osc.ui.components.ImagePalette
import com.github.avbox.osc.ui.components.motionSpatialSpec
import com.github.avbox.osc.ui.platform.platformSmallestWidthDp
import com.github.avbox.osc.ui.platform.screenHeightDp
import com.github.avbox.osc.ui.platform.screenWidthDp
import com.github.avbox.osc.util.TmdbImages
import com.github.avbox.shared.ui.resources.*
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.backdrop.couiBackdrop
import com.itos.coui.backdrop.rememberCouiBackdrop
import com.itos.coui.shape.CouiShape
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText
import com.itos.coui.text.rememberCouiTextStyle
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource


private const val CouiHeroLogoWidthFraction = 0.85f

private const val CouiHeroFlatLogoWidthFraction = 0.42f

private const val CouiHeroFlatDescriptionWidthFraction = 0.55f

private val CouiHeroFlatPlayMaxWidth = 320.dp

private val CouiHeroFlatBottomPadding = 28.dp

private val CouiHeroContentHorizontalPadding = 16.dp

private val CouiHeroContentTopPadding = 10.dp

private val CouiHeroContentBottomPadding = 4.dp

private val CouiHeroLogoBottomPadding = 16.dp

private val CouiHeroActionSpacing = 10.dp

private val CouiHeroPlayHorizontalInset = 16.dp

private val CouiHeroButtonRowSpacing = 10.dp

private val CouiHeroPlayRowSpacing = 16.dp

private val CouiHeroMetaSpacing = 6.dp

private val CouiHeroTypeSpacing = 4.dp

private val CouiHeroMetaFontSize = 13.sp

private val CouiHeroMetaLineHeight = CouiHeroMetaFontSize * 1.1f

private val CouiHeroLogoHeight = 84.dp

private val CouiHeroFallbackTitleSize = 26.sp

private val CouiHeroRatingIconSize = 14.dp

private val CouiHeroRatingStarColor = Color(0xFFFFC107)

private val CouiHeroDescriptionSpacing = 12.dp

private const val CouiHeroDescriptionCollapsedLines = 2


private const val CouiHeroImageHeightRatio = 0.40f

private val CouiHeroImageMinHeight = 280.dp

private val CouiHeroImageMaxHeight = 460.dp

private val CouiHeroInfoUnderlap = 72.dp

private val CouiHeroLogoShiftDown = 12.dp

fun couiDetailHeroImageHeight(screenHeightDp: Int): Dp =
    (screenHeightDp * CouiHeroImageHeightRatio).dp.coerceIn(
        CouiHeroImageMinHeight,
        CouiHeroImageMaxHeight,
    )

fun couiDetailHeroImageBlockHeight(screenHeightDp: Int): Dp =
    couiDetailHeroImageHeight(screenHeightDp) + CouiHeroInfoUnderlap

@Composable
private fun Modifier.couiHeroInfoUnderlap(underlap: Dp): Modifier {
    val px = with(LocalDensity.current) { underlap.roundToPx() }
    return layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        layout(placeable.width, (placeable.height - px).coerceAtLeast(0)) {
            placeable.place(0, -px)
        }
    }
}


@Composable
internal fun CouiDetailHero(
    title: String,
    altTitle: String?,
    picture: String?,
    year: Int,
    area: String?,
    type: String?,
    note: String?,
    description: String?,
    collected: Boolean,
    onPosterPic: (String) -> Unit,
    onSeed: (Int?) -> Unit,
    onBack: () -> Unit,
    onPlay: () -> Unit,
    onMusic: () -> Unit,
    onCast: () -> Unit,
    onCollect: () -> Unit,
    onFollow: () -> Unit,
    state: DetailUiState,
    host: DetailHost,
    rollPaused: Boolean = false,
    modifier: Modifier = Modifier,
    topInset: Dp = 0.dp,
    fallbackBackdrop: CouiBackdrop? = null,
    flatHeroBackdrop: CouiBackdrop? = null,
    sourceCapsule: (@Composable RowScope.(CouiBackdrop?) -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val playProgress = LocalDetailPlayProgress.current
    val detail = rememberTmdbDetail(state, host, title, altTitle, year)
    val ratingText = detailHeroRatingText(detail?.rating)
    val siteTypes = detailHeroTypeTokens(type).distinct()
    val tmdbGenres = detail?.genres.orEmpty()
        .map { it.trim() }
        .filter { it.isNotEmpty() }
    val metaLine = detailHeroMetaLine(note, year, area)
    val typeLine = (
        tmdbGenres + if (tmdbGenres.size < 2) siteTypes.filterNot { it in tmdbGenres } else emptyList()
    ).joinToString(DetailMetaSeparator)
    val descriptionText = detailHeroDescriptionText(detail?.overview, description)
    var descriptionExpanded by rememberSaveable(title) { mutableStateOf(false) }
    val screenHeight = screenHeightDp()
    val imageBlockHeight = couiDetailHeroImageBlockHeight(screenHeight)
    val flat = flatHeroLayout(
        platformSmallestWidthDp(),
        screenWidthDp(),
        screenHeight,
    )
    val heroBackdrop = rememberCouiBackdrop(parent = fallbackBackdrop)
    val flatBackdrop = flatHeroBackdrop ?: fallbackBackdrop
    val captionColor = detailHeroCaptionColor(flat)
    if (flat) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .heightIn(min = screenHeight.dp)
                .clipToBounds(),
        ) {
            CouiDetailTopActions(
                onBack = onBack,
                backdrop = flatBackdrop,
                topInset = topInset,
                sourceCapsule = sourceCapsule,
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
                    .padding(
                        start = CouiHeroContentHorizontalPadding,
                        end = CouiHeroContentHorizontalPadding,
                        bottom = CouiHeroFlatBottomPadding,
                    ),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                CouiDetailHeroTitle(
                    state = state,
                    host = host,
                    title = title,
                    altTitle = altTitle,
                    year = year,
                    widthFraction = CouiHeroFlatLogoWidthFraction,
                    color = captionColor,
                )
                CouiDetailHeroInfoBlock(
                    ratingText = ratingText,
                    metaLine = metaLine,
                    typeLine = typeLine,
                    descriptionText = descriptionText,
                    descriptionExpanded = descriptionExpanded,
                    onToggleDescription = { descriptionExpanded = !descriptionExpanded },
                    onPlay = onPlay,
                    collected = collected,
                    onCollect = onCollect,
                    onMusic = onMusic,
                    onCast = onCast,
                    onFollow = onFollow,
                    captionColor = captionColor,
                    backdrop = flatBackdrop,
                    flat = true,
                    modifier = Modifier.padding(top = CouiHeroContentTopPadding),
                )
            }
        }
        return
    }
    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(imageBlockHeight)
                .clipToBounds(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .couiBackdrop(heroBackdrop)
                    .drawWithContent {
                        if (playProgress() <= DetailHeroImageRetireProgress) drawContent()
                    }
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        drawRect(
                            brush = Brush.verticalGradient(
                                *DetailHeroFadeStops
                                    .map { (position, alpha) -> position to Color.White.copy(alpha = 1f - alpha) }
                                    .toTypedArray(),
                            ),
                            blendMode = BlendMode.DstIn,
                        )
                    },
            ) {
                DetailHeroPoster(
                    state = state,
                    host = host,
                    title = title,
                    altTitle = altTitle,
                    picture = picture,
                    year = year,
                    onImage = { image ->
                        scope.launch {
                            val seed = withContext(Dispatchers.Default) { ImagePalette.seedOf(image) }
                            onSeed(seed)
                        }
                    },
                    onBackdropPic = onPosterPic,
                    paused = rollPaused,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            CouiDetailTopActions(
                onBack = onBack,
                backdrop = heroBackdrop,
                sourceCapsule = sourceCapsule,
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(
                        start = CouiHeroContentHorizontalPadding,
                        end = CouiHeroContentHorizontalPadding,
                        bottom = CouiHeroLogoBottomPadding + CouiHeroInfoUnderlap - CouiHeroLogoShiftDown,
                    ),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                CouiDetailHeroTitle(
                    state = state,
                    host = host,
                    title = title,
                    altTitle = altTitle,
                    year = year,
                    widthFraction = CouiHeroLogoWidthFraction,
                    color = captionColor,
                )
            }
        }
        CouiDetailHeroInfoBlock(
            ratingText = ratingText,
            metaLine = metaLine,
            typeLine = typeLine,
            descriptionText = descriptionText,
            descriptionExpanded = descriptionExpanded,
            onToggleDescription = { descriptionExpanded = !descriptionExpanded },
            onPlay = onPlay,
            collected = collected,
            onCollect = onCollect,
            onMusic = onMusic,
            onCast = onCast,
            onFollow = onFollow,
            captionColor = captionColor,
            backdrop = heroBackdrop,
            modifier = Modifier
                .couiHeroInfoUnderlap(CouiHeroInfoUnderlap)
                .padding(
                    start = CouiHeroContentHorizontalPadding,
                    end = CouiHeroContentHorizontalPadding,
                    top = CouiHeroContentTopPadding,
                    bottom = CouiHeroContentBottomPadding,
                ),
        )
    }
}

@Composable
private fun CouiDetailHeroInfoBlock(
    ratingText: String?,
    metaLine: String,
    typeLine: String,
    descriptionText: String?,
    descriptionExpanded: Boolean,
    onToggleDescription: () -> Unit,
    onPlay: () -> Unit,
    collected: Boolean,
    onCollect: () -> Unit,
    onMusic: () -> Unit,
    onCast: () -> Unit,
    onFollow: () -> Unit,
    captionColor: Color,
    backdrop: CouiBackdrop?,
    flat: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = motionSpatialSpec<IntSize>())
            .clipToBounds(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (ratingText != null) {
            CouiDetailHeroRatingLine(rating = ratingText, color = captionColor)
        }
        if (metaLine.isNotEmpty()) {
            CouiDetailHeroMetaLine(
                text = metaLine,
                color = captionColor,
                maxLines = 1,
                modifier = Modifier.padding(top = CouiHeroMetaSpacing),
            )
        }
        if (typeLine.isNotEmpty()) {
            CouiDetailHeroMetaLine(
                text = typeLine,
                color = captionColor,
                maxLines = 2,
                modifier = Modifier.padding(top = CouiHeroTypeSpacing),
            )
        }
        CouiDetailPlayButton(
            onClick = onPlay,
            backdrop = backdrop,
            modifier = Modifier
                .padding(
                    start = CouiHeroPlayHorizontalInset,
                    end = CouiHeroPlayHorizontalInset,
                    top = CouiHeroActionSpacing,
                )
                .widthIn(max = if (flat) CouiHeroFlatPlayMaxWidth else Dp.Unspecified)
                .fillMaxWidth(),
        )
        Row(
            modifier = Modifier.padding(top = CouiHeroButtonRowSpacing),
            horizontalArrangement = Arrangement.spacedBy(CouiHeroPlayRowSpacing),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CouiBareIconAction(
                iconRes = Res.drawable.ic_detail_music_player,
                contentDescription = stringResource(Res.string.detail_music_player),
                tint = captionColor,
                onClick = onMusic,
            )
            CouiBareIconAction(
                iconRes = Res.drawable.ic_detail_cast,
                contentDescription = stringResource(Res.string.common_cast),
                tint = captionColor,
                onClick = onCast,
            )
            CouiBareIconAction(
                iconRes = Res.drawable.ic_tab_following,
                contentDescription = stringResource(Res.string.tab_following),
                tint = captionColor,
                onClick = onFollow,
            )
            CouiBareIconAction(
                iconRes = if (collected) Res.drawable.ic_tab_collect_filled else Res.drawable.ic_tab_collect,
                contentDescription = stringResource(
                    if (collected) Res.string.detail_uncollect else Res.string.detail_collect,
                ),
                tint = captionColor,
                onClick = onCollect,
            )
        }
        if (!descriptionText.isNullOrEmpty()) {
            CouiDetailHeroDescription(
                text = descriptionText,
                expanded = descriptionExpanded,
                onToggle = onToggleDescription,
                color = captionColor,
                flat = flat,
            )
        }
    }
}

@Composable
private fun CouiDetailHeroTitle(
    state: DetailUiState,
    host: DetailHost,
    title: String,
    altTitle: String?,
    year: Int,
    widthFraction: Float,
    color: Color,
) {
    val logo = rememberDetailLogoPresentation(state, host, title, altTitle, year)
    when (logo.mode) {
        DetailLogoMode.Hidden -> Unit
        DetailLogoMode.FallbackText -> CouiDetailHeroTitleText(title, color)
        DetailLogoMode.Image -> {
            Box(
                modifier = Modifier
                    .fillMaxWidth(widthFraction)
                    .height(CouiHeroLogoHeight),
                contentAlignment = Alignment.Center,
            ) {
                AsyncImage(
                    model = TmdbImages.logoUrl(logo.logoPath),
                    contentDescription = title,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

@Composable
private fun CouiDetailHeroTitleText(title: String, color: Color) {
    BasicText(
        text = title,
        style = rememberCouiTextStyle(CouiTextKind.HomeTitle).copy(
            fontSize = CouiHeroFallbackTitleSize,
            color = color,
            textAlign = TextAlign.Center,
        ),
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun CouiDetailHeroRatingLine(rating: String, color: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(Res.drawable.ic_tab_collect_filled),
            contentDescription = null,
            tint = CouiHeroRatingStarColor,
            modifier = Modifier.size(CouiHeroRatingIconSize),
        )
        CouiText(
            text = rating,
            kind = CouiTextKind.ItemTitle,
            color = color,
            maxLines = 1,
            modifier = Modifier.padding(start = 4.dp),
        )
    }
}

@Composable
private fun CouiDetailHeroMetaLine(
    text: String,
    color: Color,
    maxLines: Int,
    modifier: Modifier = Modifier,
) {
    BasicText(
        text = text,
        style = rememberCouiTextStyle(CouiTextKind.ItemTitle).copy(
            fontSize = CouiHeroMetaFontSize,
            lineHeight = CouiHeroMetaLineHeight,
            color = color,
            textAlign = TextAlign.Center,
        ),
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
private fun CouiDetailHeroDescription(
    text: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    color: Color,
    flat: Boolean,
) {
    CouiText(
        text = text,
        kind = CouiTextKind.ItemSummary,
        color = color,
        textAlign = if (flat) TextAlign.Center else TextAlign.Start,
        maxLines = if (expanded) Int.MAX_VALUE else CouiHeroDescriptionCollapsedLines,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .fillMaxWidth(if (flat) CouiHeroFlatDescriptionWidthFraction else 1f)
            .padding(top = CouiHeroDescriptionSpacing)
            .clip(CouiShape(8.dp, 2.5f))
            .clickable(onClick = onToggle),
    )
}
