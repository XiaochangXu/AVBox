package com.github.avbox.osc.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.github.avbox.osc.ui.components.PosterSize
import com.github.avbox.osc.ui.components.VodPoster
import com.github.avbox.osc.util.FollowDays
import com.github.avbox.osc.ui.components.FollowReminderSheet
import com.github.avbox.shared.ui.resources.*
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.stringResource

val HeroScrollFadeDistance = 300.dp

val DetailInlineHeaderHorizontalPadding = 16.dp

val DetailInlineHeaderVerticalPadding = 12.dp

val DetailInlinePosterWidth = 96.dp

val DetailInlinePosterHeight = 144.dp

/** 播放器滑入、头部高度收缩与飞行海报落位共用的归一终点：三者同刻停止，
 *  收尾阶段只剩原位交叉淡化，不会出现“播放器已停、下方内容还在上移”。 */
const val DetailInlineSettleProgress = 0.92f

const val DetailHeroFadeOutProgress = 0.5f

const val DetailHeroImageRetireProgress = 0.12f

private const val DetailHiddenOffsetPx = -20_000

private const val DetailInlineMotionEdgeFraction = 0.1f

fun inlineSettleProgress(progress: Float): Float {
    val t = ((progress - DetailHeroImageRetireProgress) /
        (DetailInlineSettleProgress - DetailHeroImageRetireProgress)).coerceIn(0f, 1f)
    return when {
        t < DetailInlineMotionEdgeFraction -> {
            val u = t / DetailInlineMotionEdgeFraction
            DetailInlineMotionEdgeFraction * u * u * (2f - u)
        }
        t > 1f - DetailInlineMotionEdgeFraction -> {
            val u = (1f - t) / DetailInlineMotionEdgeFraction
            1f - DetailInlineMotionEdgeFraction * u * u * (2f - u)
        }
        else -> t
    }
}

val LocalDetailPlayProgress = staticCompositionLocalOf<() -> Float> { { 0f } }

val LocalDetailHeroImage = staticCompositionLocalOf { "" }

fun heroScrollProgress(firstVisibleIndex: Int, firstVisibleOffset: Int, referencePx: Int): Float = when {
    firstVisibleIndex > 0 -> 1f
    firstVisibleIndex < 0 -> 0f
    referencePx <= 0 -> 0f
    else -> (firstVisibleOffset.toFloat() / referencePx).coerceIn(0f, 1f)
}

@Composable
internal fun DetailContent(
    state: DetailUiState,
    host: DetailHost,
    listState: LazyListState,
    topInset: Dp = 0.dp,
    inlineInset: Dp = 0.dp,
) {
    val info = state.info ?: return

    val currentFlag = info.playFlag
    val episodes = info.seriesMap?.get(currentFlag).orEmpty()
    val playIndex = info.playIndex
    val description = remember(info.des) { removeHtmlTag(info.des) }
    var followScheduleOpen by rememberSaveable { mutableStateOf(false) }

    val progress = LocalDetailPlayProgress.current
    var heroHeightPx by remember { mutableIntStateOf(0) }
    var inlineHeightPx by remember { mutableIntStateOf(0) }
    val heroActive by remember { derivedStateOf { progress() < DetailHeroFadeOutProgress } }
    val inlinePosterVisible by remember {
        derivedStateOf { progress() >= DetailInlineSettleProgress }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 32.dp),
    ) {
        item(key = "detail_header") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clipToBounds()
                    .headerMorphHeight(progress, inlineInset, { heroHeightPx }, { inlineHeightPx }),
            ) {
                DetailHero(
                    title = info.name ?: "TVBox",
                    altTitle = info.en,
                    picture = info.pic,
                    year = info.year,
                    area = info.area,
                    type = info.type,
                    note = info.note,
                    description = description,
                    collected = state.collected,
                    onPosterPic = host::onPosterPicture,
                    onSeed = host::onSeedColor,
                    onBack = host::onBack,
                    onPlay = host::onPlay,
                    onMusic = host::onMusic,
                    onCast = host::onCast,
                    onCollect = host::onCollectToggle,
                    onFollow = { followScheduleOpen = true },
                    state = state,
                    host = host,
                    rollPaused = state.fullScreen || state.playMode == DetailPlayMode.Inline,
                    topInset = topInset,
                    sourceCapsule = {
                        if (state.currentSourceName != null ||
                            state.sourceChips.isNotEmpty() ||
                            state.sourcesSearching
                        ) {
                            DetailSourceCapsule(
                                sourceChips = state.sourceChips,
                                currentSourceName = state.currentSourceName,
                                sourcesSearching = state.sourcesSearching,
                                onSourceSwitch = host::onSourceSwitch,
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .offset {
                            if (heroActive) IntOffset.Zero else IntOffset(0, DetailHiddenOffsetPx)
                        }
                        // 只在稳态或尚未测得时记录基线：转场中标题 logo 晚加载不会把进行中的
                        // 插值带偏，而 DetailPage 从全屏重建后（remember 丢失）也能重新拿回。
                        .onSizeChanged {
                            if (it.height > 0 &&
                                (progress() == 0f || progress() >= 1f || heroHeightPx == 0)
                            ) {
                                heroHeightPx = it.height
                            }
                        }
                        .graphicsLayer {
                            // 与海报淡入同步：海报不透明前 hero 保持在场，标题 logo 的可见度
                            // 约等于 1-海报alpha，会平滑地被压出去而不是一帧被盖掉。
                            alpha = (1f - progress() / DetailHeroFadeOutProgress).coerceIn(0f, 1f)
                        }
                        .drawWithContent {
                            if (progress() < DetailHeroFadeOutProgress) drawContent()
                        },
                )
                DetailInlineHeader(
                    info = info,
                    state = state,
                    description = description,
                    host = host,
                    onFollow = { followScheduleOpen = true },
                    posterUrl = LocalDetailHeroImage.current,
                    posterAlpha = if (inlinePosterVisible) 1f else 0f,
                    modifier = Modifier
                        .fillMaxWidth()
                        // 固定落在最终位置：飞行海报的落点与真实缩略图始终同坐标，
                        // 收尾/起手不会出现“两张海报错开”的残影。
                        .offset {
                            val base = inlineInset.toPx().roundToInt()
                            IntOffset(0, if (heroActive) base + DetailHiddenOffsetPx else base)
                        }
                        .onSizeChanged { inlineHeightPx = it.height }
                        .graphicsLayer {
                            alpha = ((progress() - DetailHeroFadeOutProgress) /
                                (DetailInlineSettleProgress - DetailHeroFadeOutProgress))
                                .coerceIn(0f, 1f)
                        }
                        .drawWithContent {
                            if (progress() > DetailHeroFadeOutProgress) drawContent()
                        },
                )
            }
        }

        if (episodes.isNotEmpty()) {
            item(key = "episodes") {
                EpisodeRow(state, host, info, episodes, playIndex, currentFlag)
            }
        }

        item(key = "tmdb_info") {
            TmdbCastSection(state, host, info.name, info.en, info.year)
        }

        item(key = "tmdb_genres") {
            TmdbGenreSection(state, host, info.name, info.en, info.year)
        }
    }

    if (followScheduleOpen) {
        FollowReminderSheet(
            initialDays = state.followUpdateDays?.let { FollowDays.decode(it) }?.takeIf { it.isNotEmpty() }
                ?: setOf(0),
            initialHour = state.followUpdateHour,
            onDismissRequest = { followScheduleOpen = false },
            onSave = { days, hour -> host.onFollowSave(days, hour) },
        )
    }
}

private fun Modifier.headerMorphHeight(
    progress: () -> Float,
    inset: Dp,
    heroHeightPx: () -> Int,
    inlineHeightPx: () -> Int,
): Modifier = layout { measurable, constraints ->
    val settle = inlineSettleProgress(progress())
    val childConstraints = Constraints(
        minWidth = 0,
        maxWidth = constraints.maxWidth,
        minHeight = 0,
        maxHeight = Constraints.Infinity,
    )
    val natural = measurable.measure(childConstraints)
    val insetPx = inset.toPx() * settle
    val from = heroHeightPx().takeIf { it > 0 } ?: natural.height
    val to = inlineHeightPx().takeIf { it > 0 } ?: natural.height
    val height = when {
        settle <= 0f -> natural.height
        settle >= 1f -> (inset.toPx() + to).roundToInt()
        else -> (insetPx + from + (to - from) * settle).roundToInt()
    }.coerceAtLeast(0)
    val width = if (constraints.maxWidth == Constraints.Infinity) natural.width else constraints.maxWidth
    layout(width, height) {
        natural.place(0, 0)
    }
}

@Composable
private fun DetailInlineHeader(
    info: com.github.avbox.osc.bean.VodInfo,
    state: DetailUiState,
    description: String?,
    host: DetailHost,
    onFollow: () -> Unit,
    posterUrl: String,
    posterAlpha: Float,
    modifier: Modifier = Modifier,
) {
    val meta = listOfNotNull(
        info.note?.trim().takeIf { !it.isNullOrEmpty() },
        info.year.takeIf { it > 0 }?.toString(),
        info.area?.trim().takeIf { !it.isNullOrEmpty() },
    ).joinToString(" · ")
    val posterShape = RoundedCornerShape(10.dp)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                horizontal = DetailInlineHeaderHorizontalPadding,
                vertical = DetailInlineHeaderVerticalPadding,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(verticalAlignment = Alignment.Top) {
            VodPoster(
                name = info.name,
                pic = posterUrl.ifEmpty { info.pic },
                year = info.year,
                altName = info.en,
                size = PosterSize.THUMB,
                modifier = Modifier
                    .width(DetailInlinePosterWidth)
                    .height(DetailInlinePosterHeight)
                    .graphicsLayer { alpha = posterAlpha }
                    .shadow(2.dp, posterShape)
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
                        posterShape,
                    )
                    .clip(posterShape),
            )
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = info.name ?: "TVBox",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (meta.isNotEmpty()) {
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                if (!description.isNullOrEmpty()) {
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        }
        DetailActionRow(
            onMusic = host::onMusic,
            onCast = host::onCast,
            onFollow = onFollow,
            modifier = Modifier.padding(top = 12.dp),
        )
    }
}
