@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.github.avbox.osc.ui.page

import com.github.avbox.osc.ui.platform.PlatformToast
import android.content.Intent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.material3.pulltorefresh.pullToRefresh
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import org.jetbrains.compose.resources.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.avbox.osc.R
import com.github.avbox.osc.bean.Movie
import com.github.avbox.osc.util.SiteSearch
import com.github.avbox.osc.ui.ConfigManageActivity
import com.github.avbox.osc.ui.PartitionListActivity
import com.github.avbox.osc.ui.uniqueLazyKeys
import com.github.avbox.osc.ui.components.CouiActionCapsule
import com.github.avbox.osc.ui.components.CouiLoadStateBox
import com.github.avbox.osc.ui.WindowSize
import com.github.avbox.osc.ui.components.CouiPosterCard
import com.github.avbox.osc.ui.components.PosterShape
import com.github.avbox.osc.ui.components.CouiTopBar
import com.github.avbox.osc.ui.components.HeroSpotlight
import com.github.avbox.osc.ui.components.HomeHeroBackdrop
import com.github.avbox.osc.ui.components.LoadState
import com.github.avbox.osc.ui.components.ProvideTmdbPosterLookup
import com.github.avbox.osc.ui.components.SearchField
import com.github.avbox.osc.ui.components.SkeletonBox
import com.github.avbox.osc.ui.components.clearFocusOnDrag
import com.github.avbox.osc.ui.components.couiSettingsPageColors
import com.github.avbox.osc.ui.components.homeHeroBackdropSupported
import com.github.avbox.osc.ui.components.heroSpotlightHeight
import com.github.avbox.osc.ui.components.motionEffectsSpec
import com.github.avbox.osc.ui.components.rememberVodCardMenuState
import com.github.avbox.osc.ui.page.jumpToSearch
import com.github.avbox.osc.ui.theme.AVBoxSubTheme
import com.github.avbox.osc.ui.theme.LocalThemeConfig
import com.github.avbox.osc.ui.theme.customScheme
import com.github.avbox.osc.ui.theme.isDark
import com.github.avbox.osc.ui.theme.isSystemDarkTheme
import com.github.avbox.osc.ui.platform.statusBarInsetsIgnoringVisibility
import com.github.avbox.osc.util.HomeLayout
import com.github.avbox.shared.ui.resources.*
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.backdrop.couiBackdrop
import com.itos.coui.menu.CouiMenuItem
import com.itos.coui.menu.Menu
import com.itos.coui.menu.couiMenuAnchor
import com.itos.coui.menu.rememberCouiMenuAnchor
import com.itos.coui.navigation.CouiNavigationBarDefaults
import com.itos.coui.shape.CouiShape
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText
import com.itos.coui.theme.LocalCouiTextStyle
import com.itos.coui.topappbar.TopAppBarSurface
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.stringResource

@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun HomePage(
    vm: HomeViewModel,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    backdrop: CouiBackdrop,
) {
    val navStart = contentPadding.calculateStartPadding(LocalLayoutDirection.current)
    val navBottom = contentPadding.calculateBottomPadding()
    val screenHeightDp = LocalConfiguration.current.screenHeightDp
    val context = LocalContext.current
    val currentSource by vm.currentSource.collectAsStateWithLifecycle()
    val sources by vm.sources.collectAsStateWithLifecycle()
    val rec by vm.rec.collectAsStateWithLifecycle()
    val partitions by vm.partitions.collectAsStateWithLifecycle()
    val sorts by vm.sorts.collectAsStateWithLifecycle()
    val activeSortId by vm.activeSortId.collectAsStateWithLifecycle()
    val currentSort = sorts.firstOrNull { it.id == activeSortId }
    val vodMenu = rememberVodCardMenuState(
        lookupCollected = vm::isVideoCollected,
        onCollectToggle = vm::toggleVideoCollect,
    )

    val listState = rememberLazyListState()

    val pullState = rememberPullToRefreshState()

    val pageLoading by vm.pageLoading.collectAsStateWithLifecycle()
    val sortLoadFailed by vm.sortLoadFailed.collectAsStateWithLifecycle()
    val homeLayout by vm.homeLayout.collectAsStateWithLifecycle()
    val uiSettings by vm.uiSettings.collectAsStateWithLifecycle()
    val subscribes by vm.subscribeItems.collectAsStateWithLifecycle()
    val activeSubscribeIndex by vm.activeSubscribeIndex.collectAsStateWithLifecycle()
    val posterShape = if (uiSettings.landscapePoster) PosterShape.Landscape else PosterShape.Portrait
    LaunchedEffect(homeLayout) { vm.onLayoutChanged() }
    LaunchedEffect(vm) {
        vm.pageErrorEvents.collect { msg ->
            PlatformToast.show(msg, true)
        }
    }

    LaunchedEffect(vm) {
        vm.actionMessages.collect { msg ->
            PlatformToast.show(msg)
            vm.refreshPartitions()
        }
    }

    val showSourceSheet = remember { mutableStateOf(false) }
    val showSearchSettings = remember { mutableStateOf(false) }
    val filterSheetVisible = remember { mutableStateOf(false) }
    var backdropSeed by remember { mutableStateOf<Int?>(null) }
    var backdropPic by remember { mutableStateOf("") }
    val heroBackdropEnabled = homeLayout == HomeLayout.Horizontal &&
        homeHeroBackdropSupported
    val homeTheme = rememberHomeTheme(backdropSeed = backdropSeed, enabled = heroBackdropEnabled)
    val darkTheme = homeTheme.dark
    val homeScheme = homeTheme.scheme
    val backdropContainer = homeTheme.container

    val topBarInsets = statusBarInsetsIgnoringVisibility().union(WindowInsets.displayCutout)
    val homeGridStates = remember { mutableStateMapOf<String, LazyGridState>() }
    val categoryMenuVisible = remember { mutableStateOf(false) }
    val categoryMenuAnchor = rememberCouiMenuAnchor()
    val posterMenuVisible = remember { mutableStateOf(false) }
    val posterMenuAnchor = rememberCouiMenuAnchor()
    val applyFilterSelection: (String, Map<String, String>) -> Unit = { sortId, selection ->
        vm.partitions.value.firstOrNull { it.sort.id.orEmpty() == sortId }
            ?.let { vm.applyFilter(it, selection) }
    }

    AVBoxSubTheme(dark = darkTheme, colorScheme = homeScheme) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = backdropContainer,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            val headerSort = partitions.firstOrNull { it.sort.id == activeSortId }?.sort ?: currentSort
            val topBarContent: @Composable () -> Unit = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HomeTopBar(
                        backdrop = backdrop,
                        sourceName = currentSource?.name?.takeIf { it.isNotEmpty() }
                            ?: stringResource(Res.string.home_subscription_source),
                        dark = darkTheme,
                        navStart = navStart,
                        topBarInsets = topBarInsets,
                        onSourceClick = { showSourceSheet.value = true },
                        onActionClick = { showSearchSettings.value = true },
                        onSecondaryActionClick = {
                            if (sorts.isNotEmpty()) {
                                categoryMenuAnchor.open { categoryMenuVisible.value = true }
                            }
                        },
                        secondaryActionModifier = Modifier.couiMenuAnchor(categoryMenuAnchor),
                        onLeadingActionClick = {
                            vm.refreshSubscribes()
                            posterMenuAnchor.open { posterMenuVisible.value = true }
                        },
                        leadingActionModifier = Modifier.couiMenuAnchor(posterMenuAnchor),
                    )
                    if (homeLayout == HomeLayout.Vertical && sources.isNotEmpty() && !pageLoading) {
                        CouiHomeSortHeader(
                            sorts = sorts,
                            selectedId = activeSortId.orEmpty(),
                            onSelect = { vm.ensureLoaded(it) },
                            onApplyFilter = applyFilterSelection,
                            onOpenFilter = { filterSheetVisible.value = true },
                            showFilter = headerSort?.filters?.isNotEmpty() == true,
                            popupActive = headerSort?.quickFilterActive() == true,
                            sheetActive = headerSort?.sheetFilterActive() == true,
                            backdrop = backdrop,
                            dark = darkTheme,
                            startInset = navStart,
                        )
                    }
                }
            }
            if (homeLayout == HomeLayout.Vertical) {
                val density = LocalDensity.current
                val statusBarTopExtension = with(density) { topBarInsets.getTop(density).toDp() }
                TopAppBarSurface(
                    modifier = Modifier.fillMaxWidth(),
                    backdrop = backdrop,
                    referenceBlurRadius = with(density) { 30f.toDp() },
                    topExtension = { statusBarTopExtension },
                    gradientSpeed = 3f,
                    gradientColor = backdropContainer,
                    dark = darkTheme,
                ) { topBarContent() }
            } else {
                topBarContent()
            }
        },
        ) { padding ->
            val topPad = padding.calculateTopPadding()
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .couiBackdrop(backdrop)
                    .background(backdropContainer),
            ) {
            if (heroBackdropEnabled && backdropPic.isNotEmpty()) {
                HomeHeroBackdrop(pic = backdropPic, scrimColor = backdropContainer)
            }
            HomeBody(
                pageLoading = pageLoading,
                hasSources = sources.isNotEmpty(),
                onCreateSource = { ConfigManageActivity.start(context) },
            ) {
                if (homeLayout == HomeLayout.Vertical) {
                    HomeVerticalContent(
                        vm = vm,
                        sorts = sorts,
                        partitions = partitions,
                        activeSortId = activeSortId,
                        sortLoadFailed = sortLoadFailed,
                        sourceKey = currentSource?.key,
                        topPad = topPad,
                        contentPadding = contentPadding,
                        navStart = navStart,
                        pullState = pullState,
                        gridStates = homeGridStates,
                        onCardClick = { video -> handleCardClick(vm, video, context) },
                        onCardLongClick = { video -> vodMenu.show(video) },
                        applyFilterSelection = applyFilterSelection,
                        posterShape = posterShape,
                    )
                } else {
                    HomeHorizontalContent(
                        vm = vm,
                        rec = rec,
                        partitions = partitions,
                        sortLoadFailed = sortLoadFailed,
                        heroBackdropEnabled = heroBackdropEnabled,
                        posterShape = posterShape,
                        backdropContainer = backdropContainer,
                        screenHeightDp = screenHeightDp,
                        topPad = topPad,
                        navStart = navStart,
                        navBottom = navBottom,
                        listState = listState,
                        pullState = pullState,
                        onCardClick = { video -> handleCardClick(vm, video, context) },
                        onCardLongClick = { video -> vodMenu.show(video) },
                        onOpenAll = { partition -> PartitionListActivity.startForPartition(context, partition.sort) },
                        onBackdropSeed = { argb -> backdropSeed = argb },
                        onPosterPic = { pic -> backdropPic = pic },
                    )
                }
            }

            if (sources.isNotEmpty() && homeLayout == HomeLayout.Horizontal) {
                HomePullRefreshIndicator(
                    state = pullState,
                    isRefreshing = false,
                    topPadding = topPad,
                    modifier = Modifier.align(Alignment.TopCenter),
                )
            }
            }
        }
    }

    HomeOverlays(
        vm = vm,
        sources = sources,
        currentSourceKey = currentSource?.key,
        currentSort = currentSort,
        homeLayout = homeLayout,
        sourceSheetVisible = showSourceSheet,
        searchSettingsVisible = showSearchSettings,
        filterSheetVisible = filterSheetVisible,
        applyFilterSelection = applyFilterSelection,
        onDismissSourceSheet = { showSourceSheet.value = false },
        onDismissSearchSettings = { showSearchSettings.value = false },
        onDismissFilterSheet = { filterSheetVisible.value = false },
    )

    Menu(
        expanded = categoryMenuVisible.value,
        onDismissRequest = { categoryMenuVisible.value = false },
        anchor = categoryMenuAnchor,
        items = sorts.map { sort -> CouiMenuItem(value = sort, text = sort.name.orEmpty()) },
        onItemClick = { item ->
            categoryMenuVisible.value = false
            PartitionListActivity.startForPartition(context, item.value)
        },
    )
    val portraitPosterLabel = stringResource(Res.string.home_poster_portrait)
    val landscapePosterLabel = stringResource(Res.string.home_poster_landscape)
    val switchSourceLabel = stringResource(Res.string.home_switch_source)
    val posterMenuItems: List<CouiMenuItem<PosterMenuAction>> = remember(
        subscribes,
        activeSubscribeIndex,
        uiSettings.landscapePoster,
        portraitPosterLabel,
        landscapePosterLabel,
        switchSourceLabel,
    ) {
        buildList<CouiMenuItem<PosterMenuAction>> {
            add(
                CouiMenuItem(
                    value = PosterMenuAction.Layout(false),
                    text = portraitPosterLabel,
                    selected = !uiSettings.landscapePoster,
                ),
            )
            add(
                CouiMenuItem(
                    value = PosterMenuAction.Layout(true),
                    text = landscapePosterLabel,
                    selected = uiSettings.landscapePoster,
                ),
            )
            if (subscribes.isNotEmpty()) {
                add(
                    CouiMenuItem(
                        value = PosterMenuAction.Expand,
                        text = switchSourceLabel,
                        dividerBefore = true,
                        children = subscribes.mapIndexed { index, source ->
                            CouiMenuItem(
                                value = PosterMenuAction.Subscribe(source),
                                text = source.name.ifEmpty { source.url },
                                selected = index == activeSubscribeIndex,
                            )
                        },
                    ),
                )
            }
        }
    }
    Menu(
        expanded = posterMenuVisible.value,
        onDismissRequest = { posterMenuVisible.value = false },
        anchor = posterMenuAnchor,
        items = posterMenuItems,
        onItemClick = { item ->
            posterMenuVisible.value = false
            when (val action = item.value) {
                is PosterMenuAction.Layout -> vm.setLandscapePoster(action.landscape)
                is PosterMenuAction.Subscribe -> vm.switchSubscribe(action.source)
                PosterMenuAction.Expand -> Unit
            }
        },
    )
    val menuContext = LocalContext.current
    CouiVodCardMenu(vodMenu) { menuContext.jumpToSearch(it) }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun HomePullRefreshIndicator(
    state: PullToRefreshState,
    isRefreshing: Boolean,
    topPadding: Dp,
    modifier: Modifier = Modifier,
) {
    PullToRefreshDefaults.IndicatorBox(
        state = state,
        isRefreshing = isRefreshing,
        modifier = modifier
            .offset(y = topPadding)
            .size(48.dp),
        shape = RectangleShape,
        containerColor = Color.Transparent,
        elevation = 0.dp,
    ) {
        Crossfade(targetState = isRefreshing, animationSpec = motionEffectsSpec<Float>()) { refreshing ->
            if (refreshing) {
                ContainedLoadingIndicator(modifier = Modifier.size(48.dp))
            } else {
                ContainedLoadingIndicator(
                    progress = { state.distanceFraction },
                    modifier = Modifier
                        .size(48.dp)
                        .drawWithContent {
                            val progress = state.distanceFraction
                            if (progress > 1f) {
                                rotate(degrees = -(progress - 1f) * 180f) {
                                    this@drawWithContent.drawContent()
                                }
                            } else {
                                drawContent()
                            }
                        },
                )
            }
        }
    }
}

private fun handleCardClick(vm: HomeViewModel, video: Movie.Video, context: android.content.Context) {
    context.dispatchVodCardClick(video, onAction = { vm.handleAction(it) })
}

private sealed interface PosterMenuAction {
    data class Layout(val landscape: Boolean) : PosterMenuAction

    data class Subscribe(val source: SubscribeSource) : PosterMenuAction

    data object Expand : PosterMenuAction
}

@Composable
internal fun PartitionSection(
    title: String,
    state: HomePartitionState,
    videos: List<Movie.Video>,
    onLoadMore: () -> Unit,
    onCardClick: (Movie.Video) -> Unit,
    onCardLongClick: (Movie.Video) -> Unit,
    onOpenAll: (() -> Unit)? = null,
    onRetry: (() -> Unit)? = null,
    shape: PosterShape = PosterShape.Portrait,
    modifier: Modifier = Modifier,
) {
    val colors = couiSettingsPageColors()
    val cardWidth = WindowSize.railCardWidth(shape == PosterShape.Landscape).dp
    Column(modifier = modifier.padding(vertical = 8.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CouiText(
                text = title,
                kind = CouiTextKind.TopBar,
                color = colors.title,
                textAlign = TextAlign.Start,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (onOpenAll != null) {
                CouiSectionAllAction(onClick = onOpenAll)
            }
        }
        when (state) {
            HomePartitionState.Idle -> Unit

            HomePartitionState.Loading -> {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    userScrollEnabled = false,
                ) {
                    items(if (shape == PosterShape.Landscape) 2 else 3) {
                        SkeletonBox(
                            modifier = Modifier
                                .width(cardWidth)
                                .aspectRatio(shape.aspectRatio),
                            shape = CouiShape(16.dp, 2.5f),
                        )
                    }
                }
            }

            HomePartitionState.Empty -> CouiText(
                text = stringResource(Res.string.common_empty_content),
                kind = CouiTextKind.ItemSummary,
                color = colors.summary,
                modifier = Modifier.padding(horizontal = 16.dp),
            )

            HomePartitionState.Error -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.ic_warning),
                        contentDescription = null,
                        tint = colors.summary,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    CouiText(
                        text = stringResource(Res.string.common_load_failed_network),
                        kind = CouiTextKind.ItemSummary,
                        color = colors.summary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    CouiHomeCapsule(
                        text = stringResource(Res.string.common_retry),
                        onClick = { onRetry?.invoke() },
                    )
                }
            }

            HomePartitionState.Ready -> {
                val videoKeys = remember(videos) { videos.uniqueLazyKeys { it.id.orEmpty() } }
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    itemsIndexed(
                        videos,
                        key = { index, _ -> videoKeys.getOrElse(index) { "__idx_$index" } },
                    ) { _, video ->
                        CouiPosterCard(
                            video = video,
                            onClick = { onCardClick(video) },
                            onLongClick = { onCardLongClick(video) },
                            modifier = Modifier.width(cardWidth),
                            shape = shape,
                        )
                    }
                    item(key = "more_$title") {
                        LaunchedEffect(videos.size) { onLoadMore() }
                    }
                }
            }
        }
    }
}

@Composable
internal fun CouiHomeCapsule(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
) {
    CouiActionCapsule(
        text = text,
        onClick = onClick,
        modifier = modifier,
        contentPadding = contentPadding,
    )
}
