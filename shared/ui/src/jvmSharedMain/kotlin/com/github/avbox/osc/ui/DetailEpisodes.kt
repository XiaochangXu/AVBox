package com.github.avbox.osc.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.github.avbox.osc.bean.TmdbEpisode
import com.github.avbox.osc.bean.VodInfo
import com.github.avbox.osc.util.EpisodeMatcher
import com.github.avbox.osc.ui.platform.navigationBarInsetsIgnoringVisibility
import com.github.avbox.osc.ui.components.AVBoxBottomSheet
import com.github.avbox.osc.ui.components.LocalSheetDismiss
import com.github.avbox.osc.ui.components.SheetHeightFraction
import com.github.avbox.osc.ui.components.motionSpatialSpec
import com.github.avbox.osc.ui.components.mouseDragScroll
import com.github.avbox.osc.ui.components.VodPoster
import com.github.avbox.osc.ui.theme.filterChipColors
import com.github.avbox.osc.util.TmdbImages
import com.github.avbox.shared.ui.resources.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

private val EpisodeThumbWidth = 210.dp

@Composable
internal fun EpisodeRow(
    state: DetailUiState,
    host: DetailHost,
    info: VodInfo,
    episodes: List<VodInfo.VodSeries>,
    playIndex: Int,
    currentFlag: String?,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SectionTitleIcon(painterResource(Res.drawable.ic_detail_episodes))
            Text(
                text = stringResource(Res.string.detail_episodes),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 8.dp),
            )
            PillAction(
                iconRes = if (info.reverseSort) {
                    Res.drawable.ic_episode_order_asc
                } else {
                    Res.drawable.ic_episode_reverse
                },
                text = stringResource(if (info.reverseSort) Res.string.detail_order_asc else Res.string.detail_order_desc),
                onClick = { host.onToggleReverse() },
            )
            Spacer(Modifier.width(2.dp))
            PillAction(
                iconRes = Res.drawable.ic_episode_grid_all,
                text = stringResource(Res.string.common_all),
                onClick = { host.onEpisodeSheetOpen() },
            )
        }
        val listState = rememberLazyListState()
        val seasonHint = remember(info.name, currentFlag) {
            host.seasonHintFor(info.name, currentFlag)
        }
        val episodeNumbers = remember(episodes) { episodeNumbersOf(episodes) }
        val episodeMeta = rememberEpisodeMeta(
            state,
            host,
            info.name,
            info.en,
            info.year,
            episodes.size,
            seasonHint,
            episodeNumbers,
            info.reverseSort,
        )
        val thumbnails = !episodeMeta.isNullOrEmpty()
        EpisodeListAutoScroll(listState, episodes, playIndex, currentFlag, info.reverseSort)
        val edgePadding = 16.dp
        BoxWithConstraints {
            val nameCardMaxWidth = (maxWidth - edgePadding * 2).coerceAtLeast(DetailItemMinWidth)
            LazyRow(
                state = listState,
                modifier = Modifier.mouseDragScroll(listState),
                contentPadding = PaddingValues(horizontal = edgePadding),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                itemsIndexed(episodes) { index, ep ->
                    if (thumbnails) {
                        EpisodeCard(
                            name = ep.name?.takeIf { it.isNotBlank() } ?: (index + 1).toString(),
                            episodeNumber = episodeNumbers.getOrNull(index)?.takeIf { it > 0 } ?: (index + 1),
                            episode = episodeMeta?.getOrNull(index),
                            selected = index == playIndex,
                            onClick = { host.onEpisodeClick(index) },
                        )
                    } else if (!info.pic.isNullOrBlank()) {
                        EpisodeCard(
                            name = ep.name?.takeIf { it.isNotBlank() } ?: (index + 1).toString(),
                            episodeNumber = episodeFallbackNumber(episodes.size, index, info.reverseSort),
                            episode = null,
                            coverUrl = info.pic,
                            selected = index == playIndex,
                            onClick = { host.onEpisodeClick(index) },
                        )
                    } else {
                        EpisodeNameCard(
                            name = ep.name?.takeIf { it.isNotBlank() } ?: (index + 1).toString(),
                            selected = index == playIndex,
                            onClick = { host.onEpisodeClick(index) },
                            maxWidth = nameCardMaxWidth,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun rememberEpisodeMeta(
    state: DetailUiState,
    host: DetailHost,
    name: String?,
    altName: String?,
    year: Int,
    episodeCount: Int,
    seasonHint: Int?,
    episodeNumbers: List<Int>,
    reversed: Boolean,
): List<TmdbEpisode>? {
    val enabled = !name.isNullOrBlank() && episodeCount > 0
    val sourceOrder = remember(episodeNumbers, reversed) {
        if (reversed) episodeNumbers.reversed() else episodeNumbers
    }
    val epoch by TmdbImages.configEpoch.collectAsState()
    LaunchedEffect(host, name, altName, year, episodeCount, seasonHint, sourceOrder, epoch) {
        host.ensureTmdbEpisodeMeta(name, altName, year, episodeCount, seasonHint, sourceOrder)
    }
    val meta = state.tmdbEpisodeMeta
    if (!enabled) return null
    return if (reversed) meta?.asReversed() else meta
}

@Composable
private fun EpisodeCard(
    name: String,
    episodeNumber: Int,
    episode: TmdbEpisode?,
    selected: Boolean,
    onClick: () -> Unit,
    coverUrl: String? = null,
) {
    val stillPath = episode?.stillPath.orEmpty()
    val title = episode?.name?.takeIf { it.isNotBlank() } ?: name
    Column(
        modifier = Modifier
            .width(EpisodeThumbWidth)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(12.dp))
                .background(detailCardColor())
                .then(
                    if (selected) {
                        Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp))
                    } else {
                        Modifier
                    },
                ),
        ) {
            if (stillPath.isNotEmpty()) {
                AsyncImage(
                    model = TmdbImages.stillUrl(stillPath),
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else if (!coverUrl.isNullOrBlank()) {
                VodPoster(
                    name = title,
                    pic = coverUrl,
                    resolveTmdb = false,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Text(
                text = episodeNumber.toString(),
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
                maxLines = 1,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(horizontal = 7.dp, vertical = 1.dp),
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
        )
    }
}

@Composable
private fun EpisodeNameCard(
    name: String,
    selected: Boolean,
    onClick: () -> Unit,
    maxWidth: Dp,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = modifier
            .defaultMinSize(minHeight = DetailItemHeight)
            .widthIn(min = DetailItemMinWidth, max = maxWidth)
            .detailGlass(shape)
            .then(
                if (selected) {
                    Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, shape)
                } else {
                    Modifier
                },
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = name,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            maxLines = Int.MAX_VALUE,
            softWrap = true,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun PillAction(iconRes: DrawableResource, text: String, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 8.dp),
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(start = 4.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun EpisodeSheet(state: DetailUiState, host: DetailHost, slideFromEnd: Boolean, showQuality: Boolean) {
    if (!state.episodeSheetOpen) return
    val info = state.info ?: return
    val currentFlag = info.playFlag
    val episodes = info.seriesMap?.get(currentFlag).orEmpty()
    val playIndex = info.playIndex
    val qualityOptions = state.qualityOptions
    val qualitySelected = state.qualitySelected

    val groupCount = episodeSheetGroupCount(episodes.size)
    val groups = episodeSheetGroups(episodes.size)
    AVBoxBottomSheet(
        onDismissRequest = { host.onEpisodeSheetDismiss() },
        title = if (info.name.isNullOrEmpty()) {
                stringResource(Res.string.detail_episodes)
            } else {
                stringResource(Res.string.detail_episodes_of, info.name.orEmpty())
            },
        isScrollable = false,
        slideFromEnd = slideFromEnd,
        modifier = if (slideFromEnd) {
            Modifier
        } else {
            Modifier.fillMaxHeight(SheetHeightFraction)
        },
    ) {
        key(currentFlag, playIndex, episodes.size, info.reverseSort) {
            val initialIndex = playIndex.takeIf { it in episodes.indices } ?: 0
            val pagerState = rememberPagerState(initialPage = initialIndex / groupCount) {
                groups.size.coerceAtLeast(1)
            }
            val pagerScope = rememberCoroutineScope()
            val pageAnimationSpec = motionSpatialSpec<Float>()
            val dismissAnimated = LocalSheetDismiss.current
            Column(modifier = Modifier.fillMaxWidth()) {
                if (showQuality && qualityOptions.size > 1) {
                    val qualityState = rememberLazyListState()
                    val qualityKeys = remember(qualityOptions) { qualityOptions.uniqueLazyKeys { it } }
                    LazyRow(
                        state = qualityState,
                        modifier = Modifier.mouseDragScroll(qualityState),
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        itemsIndexed(
                            qualityOptions,
                            key = { index, _ -> qualityKeys.getOrElse(index) { "__idx_$index" } },
                        ) { index, option ->
                            FilterChip(
                                selected = index == qualitySelected,
                                onClick = { host.onQualitySwitch(index) },
                                label = { Text(option) },
                                shape = RoundedCornerShape(20.dp),
                                colors = MaterialTheme.colorScheme.filterChipColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceBright,
                                ),
                                border = null,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }
                if (groups.isNotEmpty()) {
                    val selectedGroup = pagerState.targetPage
                    val groupState = rememberLazyListState(initialFirstVisibleItemIndex = selectedGroup)
                    val groupKeys = remember(groups) { groups.uniqueLazyKeys { it } }
                    LaunchedEffect(selectedGroup) {
                        val layout = snapshotFlow { groupState.layoutInfo }
                            .first { it.totalItemsCount == groups.size }
                        val visible = layout.visibleItemsInfo.any {
                            it.index == selectedGroup && it.offset >= layout.viewportStartOffset &&
                                it.offset + it.size <= layout.viewportEndOffset
                        }
                        if (!visible) groupState.animateScrollToItem(selectedGroup)
                    }
                    LazyRow(
                        state = groupState,
                        modifier = Modifier.mouseDragScroll(groupState),
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        itemsIndexed(
                            groups,
                            key = { index, _ -> groupKeys.getOrElse(index) { "__idx_$index" } },
                        ) { index, label ->
                            FilterChip(
                                selected = index == selectedGroup,
                                onClick = {
                                    pagerScope.launch {
                                        pagerState.animateScrollToPage(index, animationSpec = pageAnimationSpec)
                                    }
                                },
                                label = { Text(label) },
                                shape = RoundedCornerShape(20.dp),
                                colors = MaterialTheme.colorScheme.filterChipColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceBright,
                                ),
                                border = null,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }
                val maxNameUnits = episodeMaxNameUnits(episodes.map { it.name })
                val columnUpperBound = if (slideFromEnd) 2 else 4
                val gridModifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                BoxWithConstraints(modifier = gridModifier) {
                    val fontSizeDp = with(LocalDensity.current) { EpisodeLabelFontSize.toDp().value }
                    val columnCount = episodeGridColumns(
                        maxWidthDp = maxWidth.value,
                        fontSizeDp = fontSizeDp,
                        maxNameUnits = maxNameUnits,
                        upperBound = columnUpperBound,
                    )
                    val episodeKeys = remember(episodes) { episodes.uniqueLazyKeys { it.name.orEmpty() } }
                    HorizontalPager(
                        state = pagerState,
                        beyondViewportPageCount = groups.size,
                        userScrollEnabled = groups.isNotEmpty(),
                        modifier = Modifier.fillMaxSize(),
                    ) { page ->
                        val pageStart = page * groupCount
                        val pageEpisodes = episodes.subList(pageStart, minOf(pageStart + groupCount, episodes.size))
                        val gridState = rememberLazyGridState(
                            initialFirstVisibleItemIndex = (initialIndex - pageStart)
                                .takeIf { it in pageEpisodes.indices } ?: 0,
                        )
                        LazyVerticalGrid(
                            state = gridState,
                            columns = GridCells.Fixed(columnCount),
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                start = EpisodeGridSidePadding,
                                end = EpisodeGridSidePadding,
                                bottom = navigationBarInsetsIgnoringVisibility().asPaddingValues().calculateBottomPadding() + EpisodeGridSidePadding,
                            ),
                            horizontalArrangement = Arrangement.spacedBy(EpisodeGridSpacing),
                            verticalArrangement = Arrangement.spacedBy(EpisodeGridSpacing),
                        ) {
                            gridItemsIndexed(
                                pageEpisodes,
                                key = { index, _ -> episodeKeys.getOrElse(pageStart + index) { "__idx_${pageStart + index}" } },
                            ) { pageIndex, ep ->
                                val index = pageStart + pageIndex
                                FilterChip(
                                    selected = index == playIndex,
                                    onClick = {
                                        host.onEpisodeClick(index)
                                        dismissAnimated()
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(40.dp),
                                    label = {
                                        Text(
                                            text = ep.name?.takeIf { it.isNotBlank() } ?: (index + 1).toString(),
                                            maxLines = 1,
                                            softWrap = false,
                                            textAlign = TextAlign.Center,
                                            fontSize = EpisodeLabelFontSize,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    },
                                    horizontalArrangement = Arrangement.Start,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = MaterialTheme.colorScheme.filterChipColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceBright,
                                    ),
                                    border = null,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

internal val EpisodeLabelFontSize = 13.sp

internal val EpisodeGridSidePadding = 16.dp

internal val EpisodeGridSpacing = 8.dp

internal const val ChipHorizontalPaddingDp = 16f

internal const val ChipTextSlackDp = 16f

private const val AsciiCharWidthUnits = 0.6

internal fun episodeNameUnits(name: String): Float =
    name.sumOf { if (it.code < 0x80) AsciiCharWidthUnits else 1.0 }.toFloat()

internal fun episodeGridColumns(
    maxWidthDp: Float,
    fontSizeDp: Float,
    maxNameUnits: Float,
    upperBound: Int,
): Int {
    if (upperBound <= 1) return 1
    val contentWidth = maxWidthDp - EpisodeGridSidePadding.value * 2
    val minCellWidth =
        fontSizeDp * maxNameUnits.coerceAtLeast(1f) + ChipHorizontalPaddingDp + ChipTextSlackDp
    var columns = 1
    while (columns < upperBound) {
        val next = columns + 1
        val needed = minCellWidth * next + EpisodeGridSpacing.value * (next - 1)
        if (needed > contentWidth) break
        columns = next
    }
    return columns
}

internal fun episodeNumbersOf(episodes: List<VodInfo.VodSeries>): List<Int> =
    episodes.map { EpisodeMatcher.extractEpisodeNumber(it.name) }

fun episodeFallbackNumber(episodeCount: Int, index: Int, reversed: Boolean): Int =
    if (reversed) episodeCount - index else index + 1

fun episodeDisplayNumbers(
    episodeNumbers: List<Int>,
    episodeCount: Int,
    reversed: Boolean,
): List<Int> = List(episodeCount) { index ->
    episodeNumbers.getOrNull(index)?.takeIf { it > 0 }
        ?: episodeFallbackNumber(episodeCount, index, reversed)
}

fun episodeSheetGroupCount(episodeCount: Int): Int = when {
    episodeCount > 400 -> 120
    episodeCount > 100 -> 60
    else -> 20
}

fun episodeSheetGroups(episodeCount: Int): List<String> {
    val groupCount = episodeSheetGroupCount(episodeCount)
    if (episodeCount <= groupCount) return emptyList()
    val result = ArrayList<String>()
    var i = 0
    while (i < episodeCount) {
        val end = minOf(i + groupCount, episodeCount)
        result.add("${i + 1} - $end")
        i += groupCount
    }
    return result
}

fun episodeMaxNameUnits(names: List<String?>): Float =
    names.mapIndexed { index, name ->
        episodeNameUnits(name?.takeIf { it.isNotBlank() } ?: (index + 1).toString())
    }.maxOrNull() ?: 1f

fun episodeAutoScrollTarget(playIndex: Int, episodeCount: Int): Int? =
    if (playIndex >= 0 && episodeCount > 0) minOf(playIndex, episodeCount - 1) else null

fun episodeAutoScrollBlocked(listReplaced: Boolean, reverseChanged: Boolean): Boolean =
    reverseChanged && !listReplaced

@Composable
internal fun EpisodeListAutoScroll(
    listState: LazyListState,
    episodes: List<VodInfo.VodSeries>,
    playIndex: Int,
    currentFlag: String?,
    reverseSort: Boolean,
) {
    var prevReverseSort by remember { mutableStateOf(reverseSort) }
    var prevEpisodes by remember { mutableStateOf<List<VodInfo.VodSeries>?>(null) }
    LaunchedEffect(playIndex, currentFlag, episodes.size, reverseSort) {
        if (episodes.isEmpty()) return@LaunchedEffect
        snapshotFlow { listState.layoutInfo.totalItemsCount }.first { it > 0 }
        val listReplaced = prevEpisodes !== episodes
        prevEpisodes = episodes
        val reverseChanged = reverseSort != prevReverseSort
        prevReverseSort = reverseSort
        if (episodeAutoScrollBlocked(listReplaced, reverseChanged)) return@LaunchedEffect
        val target = episodeAutoScrollTarget(playIndex, episodes.size) ?: return@LaunchedEffect
        listState.scrollToItem(target)
    }
}
