package com.github.avbox.osc.ui.page

import androidx.compose.animation.Crossfade
import com.github.avbox.osc.ui.components.motionEffectsSpec
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SecondaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import org.jetbrains.compose.resources.painterResource
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.avbox.osc.ui.platform.isDesktopPlatform
import com.github.avbox.osc.bean.Movie
import com.github.avbox.osc.bean.MovieSort
import com.github.avbox.osc.ui.WindowSize
import com.github.avbox.osc.ui.uniqueLazyKeys
import com.github.avbox.osc.ui.components.FilterSheet
import com.github.avbox.osc.ui.components.LoadState
import com.github.avbox.osc.ui.components.LoadStateBox
import com.github.avbox.osc.ui.components.PosterShape
import com.github.avbox.osc.ui.components.SkeletonBox
import com.github.avbox.osc.ui.components.VodCard
import com.github.avbox.osc.ui.components.VodCardStyle
import com.github.avbox.osc.ui.components.mouseDragScroll
import com.github.avbox.shared.ui.resources.*
import com.github.avbox.osc.ui.theme.continuousCapsule
import kotlinx.coroutines.flow.first
import org.jetbrains.compose.resources.stringResource

val HomeGridTabRowHeight = 48.dp

private val HomeGridHeaderTopInset = 8.dp

private val HomeTabIndicatorInset = 16.dp

private val HomeTabIndicatorHeight = 3.dp

private val HomeTabWheelStep = 64.dp

private val HomeFilterChipSpacing = 8.dp

private val HomeFilterChipFitSlack = 2.dp

private val HomeFilterChipPadding = 14.dp

private val HomeFilterChipEqualWidthMaxWidth = 600.dp

private val HomeGridItemSpacing = 16.dp

private val HomeGridContentTopPadding = 16.dp

private val HomeGridDesktopContentTopPadding = 14.dp

private const val HomeGridSkeletonCount = 18

const val HomePullIndicatorTag = "home_pull_indicator"

private val HomeDragPullThreshold = 80.dp

private val HomeDragPullIndicatorSize = 48.dp

fun shouldPrefetchNextPage(
    lastVisibleIndex: Int,
    totalItemsCount: Int,
    columns: Int,
): Boolean = totalItemsCount > 0 && lastVisibleIndex >= totalItemsCount - 1 - columns

@Composable
fun HomeGridLayout(
    modifier: Modifier = Modifier,
    sorts: List<MovieSort.SortData>,
    partitions: List<HomePartitionUi>,
    activeSortId: String?,
    sortLoadFailed: Boolean,
    sourceKey: String?,
    topPadding: Dp,
    underlapHeader: Boolean = false,
    contentPadding: PaddingValues,
    onCardClick: (Movie.Video) -> Unit,
    onCardLongClick: (Movie.Video) -> Unit,
    onSelectSort: (String) -> Unit,
    onApplyFilter: (String, Map<String, String>) -> Unit,
    onRetrySort: () -> Unit,
    onRetryPartition: (String) -> Unit,
    onLoadMore: (String) -> Unit,
    pullRefreshing: Boolean = false,
    onPullRefresh: (() -> Unit)? = null,
    gridStates: MutableMap<String, LazyGridState>? = null,
    tabHeader: (@Composable (
        sorts: List<MovieSort.SortData>,
        selectedId: String,
        onSelect: (String) -> Unit,
        startInset: Dp,
        showFilter: Boolean,
        onOpenFilter: () -> Unit,
    ) -> Unit)? = null,
    showFilterChips: Boolean = true,
    filterSheet: @Composable (
        visible: MutableState<Boolean>,
        sort: MovieSort.SortData,
        close: () -> Unit,
        onApply: (Map<String, String>) -> Unit,
    ) -> Unit = { visible, sheetSort, close, onApply ->
        if (visible.value) {
            FilterSheet(
                sort = sheetSort,
                onDismiss = close,
                onConfirm = onApply,
            )
        }
    },
    card: (@Composable (video: Movie.Video, onClick: () -> Unit, onLongClick: () -> Unit, modifier: Modifier) -> Unit)? = null,
    shapeProvider: ((String?) -> PosterShape)? = null,
    stateError: @Composable (message: String, onRetry: (() -> Unit)?) -> Unit = { message, retry ->
        LoadStateBox(
            state = LoadState.Error(),
            emptyText = "",
            errorText = message,
            retryText = stringResource(Res.string.common_retry),
            errorIconRes = Res.drawable.ic_warning,
            onRetry = retry,
            modifier = Modifier.fillMaxWidth().padding(top = 48.dp),
        )
    },
    stateEmpty: @Composable (message: String) -> Unit = { message -> HomeGridHint(text = message) },
) {
    val titleMeasurer = rememberTextMeasurer()
    val titleStyle = MaterialTheme.typography.titleSmall
    val density = LocalDensity.current
    val titleLine = remember(titleMeasurer, density, titleStyle) {
        with(density) { titleMeasurer.measure("M", style = titleStyle).size.height.toDp() }
    }

    val selectedSortId = activeSortId.orEmpty()
    val filterOpen = remember { mutableStateOf(false) }
    val fallbackGridStates = remember(sourceKey) { mutableMapOf<String, LazyGridState>() }
    val resolvedGridStates = gridStates ?: fallbackGridStates

    val partition = partitions.firstOrNull { it.sort.id == selectedSortId }
    val sort = partition?.sort ?: sorts.firstOrNull { it.id == selectedSortId }
    val navStart = contentPadding.calculateStartPadding(LocalLayoutDirection.current)

    val pullEnabled = onPullRefresh != null
    var pullProgress by remember(pullEnabled) { mutableStateOf(0f) }
    val headerTop = if (underlapHeader) topPadding else (topPadding - HomeGridHeaderTopInset).coerceAtLeast(0.dp)
    val contentTop = if (underlapHeader) HomeGridContentTopPadding else HomeGridDesktopContentTopPadding

    Box(modifier = modifier.fillMaxSize()) {
        val header: @Composable () -> Unit = {
            if (tabHeader == null) {
                HomeSortTabRow(
                    sorts = sorts,
                    selectedId = selectedSortId,
                    onSelect = onSelectSort,
                    showFilter = sort?.filters?.isNotEmpty() == true,
                    onFilter = { filterOpen.value = true },
                    startInset = navStart,
                )
            } else {
                tabHeader(
                    sorts,
                    selectedSortId,
                    onSelectSort,
                    navStart,
                    sort?.filters?.isNotEmpty() == true,
                    { filterOpen.value = true },
                )
            }
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(if (underlapHeader) Modifier else Modifier.padding(top = headerTop)),
        ) {
            if (!underlapHeader) header()
            Crossfade(
                targetState = selectedSortId,
                animationSpec = motionEffectsSpec<Float>(),
                modifier = if (underlapHeader) {
                    Modifier.fillMaxSize()
                } else {
                    Modifier.fillMaxWidth().weight(1f)
                },
                label = "homeGridTab",
            ) { tabId ->
            val tabPartition = partitions.firstOrNull { it.sort.id == tabId }
            val tabSort = tabPartition?.sort ?: sorts.firstOrNull { it.id == tabId }
            val tabGridState = resolvedGridStates.getOrPut(tabId) { LazyGridState() }
            val partitionVideos = tabPartition?.videos.orEmpty()
            val videoKeys = remember(partitionVideos) { partitionVideos.uniqueLazyKeys { it.id.orEmpty() } }
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val shape = shapeProvider?.invoke(sourceKey) ?: PosterShape.Portrait
            val horizontalPadding = if (isDesktopPlatform()) 24.dp else 16.dp
            val gridColumns = WindowSize.gridColumns(
                availableWidthDp = (maxWidth - horizontalPadding * 2 - navStart).value.toInt(),
                minColumns = 3,
                landscape = shape == PosterShape.Landscape,
            )
            LazyVerticalGrid(
                columns = GridCells.Fixed(gridColumns),
                state = tabGridState,
                modifier = Modifier
                    .fillMaxSize()
                    .dragPullRefresh(
                        gridState = tabGridState,
                        enabled = pullEnabled,
                        refreshing = pullRefreshing,
                        onProgress = { pullProgress = it },
                        onTrigger = { onPullRefresh?.invoke() },
                    ),
                contentPadding = PaddingValues(
                    start = horizontalPadding + navStart,
                    end = horizontalPadding,
                    top = if (underlapHeader) topPadding + contentTop else contentTop,
                    bottom = 88.dp + contentPadding.calculateBottomPadding(),
                ),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(HomeGridItemSpacing),
            ) {
                if (showFilterChips && tabSort != null && tabSort.filters.isNotEmpty()) {
                    item(key = "chips_${tabSort.id}_${tabSort.filterSelect.hashCode()}", span = { GridItemSpan(maxLineSpan) }) {
                        Box {
                            HomeFilterChipsRow(sort = tabSort) { selection ->
                                onApplyFilter(tabId, selection)
                            }
                        }
                    }
                }
                when (tabPartition?.state) {
                    null -> if (sorts.isEmpty()) {
                        item(key = "no_sort", span = { GridItemSpan(maxLineSpan) }) {
                            if (sortLoadFailed) {
                                stateError(
                                    stringResource(Res.string.common_load_failed_network),
                                    onRetrySort,
                                )
                            } else {
                                stateEmpty(stringResource(Res.string.common_empty_content))
                            }
                        }
                    } else {
                        items(HomeGridSkeletonCount) { HomeGridSkeleton(titleLine, shape) }
                    }

                    HomePartitionState.Idle, HomePartitionState.Loading -> items(HomeGridSkeletonCount) {
                        HomeGridSkeleton(titleLine, shape)
                    }

                    HomePartitionState.Empty -> item(
                        key = "empty_$tabId",
                        span = { GridItemSpan(maxLineSpan) },
                    ) {
                        stateEmpty(stringResource(Res.string.common_empty_content))
                    }

                    HomePartitionState.Error -> item(
                        key = "error_$tabId",
                        span = { GridItemSpan(maxLineSpan) },
                    ) {
                        stateError(
                            stringResource(Res.string.common_load_failed_network),
                            { onRetryPartition(tabId) },
                        )
                    }

                    HomePartitionState.Ready -> {
                        val videos = tabPartition.videos
                        itemsIndexed(
                            videos,
                            key = { index, _ -> videoKeys.getOrElse(index) { "__idx_$index" } },
                        ) { _, video ->
                            if (card == null) {
                                VodCard(
                                    video = video,
                                    onClick = { onCardClick(video) },
                                    onLongClick = { onCardLongClick(video) },
                                    style = VodCardStyle.Stacked,
                                )
                            } else {
                                card(video, { onCardClick(video) }, { onCardLongClick(video) }, Modifier)
                            }
                        }
                        item(key = "more_$tabId", span = { GridItemSpan(maxLineSpan) }) {
                            LaunchedEffect(videos.size) {
                                if (tabPartition.hasMore) onLoadMore(tabId)
                            }
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = stringResource(
                    if (tabPartition.hasMore) Res.string.common_loading_more else Res.string.common_no_more,
                ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
            if (tabPartition?.state == HomePartitionState.Ready) {
                LaunchedEffect(tabGridState, tabId, tabPartition.videos.size) {
                    snapshotFlow { tabGridState.layoutInfo }
                        .first { info ->
                            val last = info.visibleItemsInfo.lastOrNull()?.index ?: return@first false
                            shouldPrefetchNextPage(last, info.totalItemsCount, gridColumns)
                        }
                    onLoadMore(tabId)
                }
            }
            }
            }
        }
        if (pullEnabled && !pullRefreshing) {
            HomeDragPullIndicator(
                progress = { pullProgress },
                topPadding = if (underlapHeader) topPadding else headerTop + HomeGridTabRowHeight,
                modifier = Modifier.align(Alignment.TopCenter),
            )
        }
    }

    sort?.let {
        filterSheet(filterOpen, it, { filterOpen.value = false }) { selection ->
            onApplyFilter(selectedSortId, selection)
        }
    }
}

@Composable
private fun HomeGridSkeleton(titleLine: Dp, shape: PosterShape = PosterShape.Portrait) {
    Column {
        SkeletonBox(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(shape.aspectRatio)
                .clip(RoundedCornerShape(16.dp)),
            shape = RoundedCornerShape(16.dp),
        )
        Spacer(modifier = Modifier.height(6.dp + titleLine))
    }
}

@Composable
private fun HomeGridHint(text: String, onRetry: (() -> Unit)? = null) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (onRetry != null) {
            TextButton(onClick = onRetry) {
                Text(text = stringResource(Res.string.common_retry))
            }
        }
    }
}

@Composable
private fun HomeSortTabRow(
    sorts: List<MovieSort.SortData>,
    selectedId: String,
    onSelect: (String) -> Unit,
    showFilter: Boolean,
    onFilter: () -> Unit,
    startInset: Dp,
) {
    if (sorts.isEmpty()) {
        Spacer(modifier = Modifier.fillMaxWidth().height(HomeGridTabRowHeight))
        return
    }
    val selectedIndex = sorts.indexOfFirst { it.id == selectedId }.coerceAtLeast(0)
    val tabScrollState = rememberScrollState()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(HomeGridTabRowHeight)
            .padding(start = startInset),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SecondaryScrollableTabRow(
            selectedTabIndex = selectedIndex,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .horizontalWheelScroll(tabScrollState)
                .mouseDragScroll(tabScrollState),
            scrollState = tabScrollState,
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.primary,
            edgePadding = if (isDesktopPlatform()) 24.dp else 16.dp,
            divider = {},
            indicator = {
                Box(
                    modifier = Modifier
                        .tabIndicatorOffset(selectedIndex)
                        .fillMaxWidth()
                        .padding(horizontal = HomeTabIndicatorInset)
                        .height(HomeTabIndicatorHeight)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                )
            },
        ) {
            sorts.forEach { item ->
                Tab(
                    selected = item.id == selectedId,
                    onClick = { onSelect(item.id.orEmpty()) },
                    text = {
                        Text(
                            text = item.name ?: "",
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    selectedContentColor = MaterialTheme.colorScheme.primary,
                    unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (showFilter) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onFilter),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(Res.drawable.ic_filter),
                    contentDescription = stringResource(Res.string.common_filter),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
    }
}

private fun Modifier.horizontalWheelScroll(state: ScrollState): Modifier = pointerInput(state) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            if (event.type != PointerEventType.Scroll) continue
            val change = event.changes.firstOrNull() ?: continue
            val delta = change.scrollDelta
            if (delta.x != 0f || delta.y == 0f) continue
            state.dispatchRawDelta(delta.y * HomeTabWheelStep.toPx())
            change.consume()
        }
    }
}

private fun Modifier.dragPullRefresh(
    gridState: LazyGridState,
    enabled: Boolean,
    refreshing: Boolean,
    onProgress: (Float) -> Unit,
    onTrigger: () -> Unit,
): Modifier {
    if (!enabled) return this
    return pointerInput(gridState, enabled, refreshing) {
        val thresholdPx = HomeDragPullThreshold.toPx()
        awaitPointerEventScope {
            while (true) {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                if (refreshing || gridState.canScrollBackward) continue
                var pulled = 0f
                var triggered = false
                while (true) {
                    val change = awaitPointerEvent(PointerEventPass.Initial)
                        .changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) {
                        triggered = pulled >= thresholdPx
                        break
                    }
                    val next = (pulled + change.positionChange().y).coerceAtLeast(0f)
                    if (next == pulled) continue
                    pulled = next
                    onProgress((pulled / thresholdPx).coerceIn(0f, 1f))
                    change.consume()
                }
                onProgress(0f)
                if (triggered) {
                    onTrigger()
                    return@awaitPointerEventScope
                }
            }
        }
    }
}

@Composable
private fun HomeDragPullIndicator(
    progress: () -> Float,
    topPadding: Dp,
    modifier: Modifier = Modifier,
) {
    val fraction = progress().coerceIn(0f, 1f)
    if (fraction <= 0f) return
    Box(
        modifier = modifier
            .offset(y = topPadding - HomeDragPullIndicatorSize * (1f - fraction))
            .size(HomeDragPullIndicatorSize)
            .alpha(fraction)
            .testTag(HomePullIndicatorTag),
        contentAlignment = Alignment.Center,
    ) {
        ContainedLoadingIndicator(
            progress = { fraction },
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun HomeFilterChipsRow(sort: MovieSort.SortData, onPick: (Map<String, String>) -> Unit) {
    val filter = sort.filters.firstOrNull() ?: return
    val entries = remember(filter) { filter.values.orEmpty().entries.toList() }
    val selectedKey = sort.filterSelect[filter.key]
    val style = MaterialTheme.typography.labelLarge
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()

    fun pick(entry: Map.Entry<String, String>) {
        val next = HashMap(sort.filterSelect)
        if (selectedKey == entry.key) {
            next.remove(filter.key)
        } else {
            next[filter.key] = entry.key
        }
        onPick(next)
    }

    val neededWidth = remember(entries, measurer, density, style) {
        entries.fold(0.dp) { acc, entry ->
            acc + with(density) { measurer.measure(entry.value, style).size.width.toDp() } +
                HomeFilterChipPadding * 2 + HomeFilterChipSpacing
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        if (maxWidth <= HomeFilterChipEqualWidthMaxWidth &&
            neededWidth - HomeFilterChipSpacing + HomeFilterChipFitSlack <= maxWidth
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(HomeFilterChipSpacing),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                entries.forEach { entry ->
                    HomeFilterChip(
                        text = entry.value,
                        selected = selectedKey == entry.key,
                        onClick = { pick(entry) },
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                    )
                }
            }
        } else {
            val chipState = rememberLazyListState()
            LazyRow(
                state = chipState,
                modifier = Modifier
                    .fillMaxWidth()
                    .mouseDragScroll(chipState),
                horizontalArrangement = Arrangement.spacedBy(HomeFilterChipSpacing),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items(entries, key = { it.key }) { entry ->
                    HomeFilterChip(
                        text = entry.value,
                        selected = selectedKey == entry.key,
                        onClick = { pick(entry) },
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeFilterChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    textAlign: TextAlign? = null,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = if (selected) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = textAlign,
        modifier = modifier
            .clip(continuousCapsule())
            .background(
                if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.surfaceBright
                }
            )
            .clickable(onClick = onClick)
            .padding(horizontal = HomeFilterChipPadding, vertical = 7.dp),
    )
}
