@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.github.avbox.osc.ui.page

import com.github.avbox.osc.ui.platform.PlatformToast
import android.content.Intent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.material3.pulltorefresh.pullToRefresh
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import org.jetbrains.compose.resources.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.avbox.osc.R
import com.github.avbox.osc.bean.Movie
import com.github.avbox.osc.bean.MovieSort
import com.github.avbox.osc.util.SiteSearch
import com.github.avbox.osc.ui.ConfigManageActivity
import com.github.avbox.osc.ui.PartitionListActivity
import com.github.avbox.osc.ui.PageRoute
import com.github.avbox.osc.ui.uniqueLazyKeys
import com.github.avbox.osc.ui.components.AVBoxBottomSheet
import com.github.avbox.osc.ui.components.AVBoxOptionMenuAction
import com.github.avbox.osc.ui.components.AppTopBarScaffold
import com.github.avbox.osc.ui.components.HeroSpotlight
import com.github.avbox.osc.ui.components.HomeHeroBackdrop
import com.github.avbox.osc.ui.components.LoadState
import com.github.avbox.osc.ui.components.ProvideTmdbPosterLookup
import com.github.avbox.osc.ui.components.homeHeroBackdropSupported
import com.github.avbox.osc.ui.components.LoadStateBox
import com.github.avbox.osc.ui.components.LocalSheetDismiss
import com.github.avbox.osc.ui.components.SearchField
import com.github.avbox.osc.ui.components.SearchSettingsSheet
import com.github.avbox.osc.ui.components.SettingsCard
import com.github.avbox.osc.ui.components.SettingsCardPosition
import com.github.avbox.osc.ui.components.SettingsGroup
import com.github.avbox.osc.ui.components.SettingsOptionRow
import com.github.avbox.osc.ui.components.SettingsRow
import com.github.avbox.osc.ui.components.SkeletonBox
import com.github.avbox.osc.ui.components.VodCard
import com.github.avbox.osc.ui.components.VodCardMenu
import com.github.avbox.osc.ui.components.VodCardStyle
import com.github.avbox.osc.ui.components.clearFocusOnDrag
import com.github.avbox.osc.ui.components.glassTopBarSurface
import com.github.avbox.osc.ui.components.heroSpotlightHeight
import com.github.avbox.osc.ui.components.motionEffectsSpec
import com.github.avbox.osc.ui.components.rememberVodCardMenuState
import com.github.avbox.osc.ui.page.jumpToSearch
import com.github.avbox.osc.ui.theme.LocalThemeConfig
import com.github.avbox.osc.ui.theme.customScheme
import com.github.avbox.osc.ui.theme.isDark
import com.github.avbox.osc.ui.theme.isSystemDarkTheme
import com.github.avbox.osc.ui.theme.cardContainer
import com.github.avbox.osc.util.HomeLayout
import com.github.avbox.shared.ui.resources.*
import com.kyant.capsule.ContinuousCapsule
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.stringResource

private val HomeSourceCapsuleMaxWidth = 240.dp

private const val HomeBackdropTintBlend = 0.35f

private const val CapsuleLogoZoom = 1.5f

private val HomeTopBarControlSpacing = 8.dp

private val HomeCapsuleArrowInset = 5.dp

@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun HomePage(
    vm: HomeViewModel,
    contentPadding: PaddingValues = PaddingValues(0.dp),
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
    val vodMenu = rememberVodCardMenuState(
        lookupCollected = vm::isVideoCollected,
        onCollectToggle = vm::toggleVideoCollect,
    )

    val listState = rememberLazyListState()

    val pullState = rememberPullToRefreshState()

    val pageLoading by vm.pageLoading.collectAsStateWithLifecycle()
    val sortLoadFailed by vm.sortLoadFailed.collectAsStateWithLifecycle()
    val homeLayout by vm.homeLayout.collectAsStateWithLifecycle()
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

    var showSourceSheet by remember { mutableStateOf(false) }
    var showSearchSettings by remember { mutableStateOf(false) }
    var backdropSeed by remember { mutableStateOf<Int?>(null) }
    var backdropPic by remember { mutableStateOf("") }
    val heroBackdropEnabled = homeLayout == HomeLayout.Horizontal &&
        homeHeroBackdropSupported
    val themeConfig = LocalThemeConfig.current
    val darkTheme = themeConfig.isDark(isSystemDarkTheme())
    val baseScheme = MaterialTheme.colorScheme
    val backdropSeedValue = backdropSeed?.takeIf { heroBackdropEnabled }
    val homeScheme = if (backdropSeedValue == null) {
        baseScheme
    } else {
        remember(backdropSeedValue, darkTheme) {
            customScheme(backdropSeedValue, darkTheme, themeConfig.style)
        }
    }
    val backdropContainer by animateColorAsState(
        targetValue = if (backdropSeedValue == null) {
            baseScheme.surfaceContainer
        } else {
            lerp(homeScheme.primaryContainer, homeScheme.surfaceContainer, HomeBackdropTintBlend)
        },
        animationSpec = motionEffectsSpec<Color>(),
        label = "homeBackdrop",
    )

    MaterialTheme(colorScheme = homeScheme) {
        AppTopBarScaffold(
            collapseEnabled = false,
            topBarStartInset = navStart,
            topScrimEnabled = homeLayout != HomeLayout.Horizontal,
            containerColor = backdropContainer,
            titleContent = {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .widthIn(
                                max = minOf(
                                    HomeSourceCapsuleMaxWidth,
                                    maxWidth - HomeTopBarControlSpacing,
                                ),
                            )
                            .glassTopBarSurface(ContinuousCapsule, MaterialTheme.colorScheme.cardContainer)
                            .heightIn(min = 40.dp)
                            .clickable {
                                vm.refreshSubscribes()
                                showSourceSheet = true
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val capsuleLogo = remember { ContextCompat.getDrawable(context, R.drawable.ic_launcher_foreground) }
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .drawBehind {
                                    capsuleLogo?.let { drawable ->
                                        val w = size.width
                                        val h = size.height
                                        drawable.setBounds(
                                            (w / 2 - w * CapsuleLogoZoom / 2).roundToInt(),
                                            (h / 2 - h * CapsuleLogoZoom / 2).roundToInt(),
                                            (w / 2 + w * CapsuleLogoZoom / 2).roundToInt(),
                                            (h / 2 + h * CapsuleLogoZoom / 2).roundToInt(),
                                        )
                                        drawable.draw(drawContext.canvas.nativeCanvas)
                                    }
                                },
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = currentSource?.name?.takeIf { it.isNotEmpty() } ?: stringResource(Res.string.home_subscription_source),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                        Icon(
                            painter = painterResource(Res.drawable.ic_arrow_down),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            },
            actions = {
                Row(
                    modifier = Modifier
                        .height(40.dp)
                        .glassTopBarSurface(ContinuousCapsule, MaterialTheme.colorScheme.surfaceBright),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clickable { showSearchSettings = true },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(Res.drawable.ic_more_vert),
                            contentDescription = stringResource(Res.string.search_settings),
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clickable {
                                PageRoute.SEARCH.start(context)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = stringResource(Res.string.common_search),
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            },
        ) { topPad, _ ->
            if (heroBackdropEnabled && backdropPic.isNotEmpty()) {
                HomeHeroBackdrop(pic = backdropPic, scrimColor = backdropContainer)
            }
            when {
                pageLoading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        ContainedLoadingIndicator(Modifier.size(64.dp))
                    }
                }
                sources.isEmpty() -> LoadStateBox(
                    state = LoadState.Empty,
                    emptyText = stringResource(Res.string.home_no_source),
                    errorText = "",
                    retryText = "",
                    emptyIconRes = Res.drawable.ic_empty_record,
                    emptyAction = {
                        FilledTonalButton(onClick = { ConfigManageActivity.start(context) }) {
                            Text(stringResource(Res.string.config_add_subscribe))
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
                else -> {
                if (homeLayout == HomeLayout.Vertical) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        ProvideTmdbPosterLookup(vm) {
                            HomeGridLayout(
                                modifier = Modifier.pullToRefresh(
                                    isRefreshing = false,
                                    state = pullState,
                                    onRefresh = { vm.reload() },
                                ),
                                sorts = sorts,
                                partitions = partitions,
                                activeSortId = activeSortId,
                                sortLoadFailed = sortLoadFailed,
                                sourceKey = currentSource?.key,
                                topPadding = topPad,
                                contentPadding = contentPadding,
                                onCardClick = { video -> handleCardClick(vm, video, context) },
                                onCardLongClick = { video -> vodMenu.show(video) },
                                onSelectSort = { vm.ensureLoaded(it) },
                                onApplyFilter = { sortId, selection ->
                                    vm.partitions.value.firstOrNull { it.sort.id.orEmpty() == sortId }
                                        ?.let { vm.applyFilter(it, selection) }
                                },
                                onRetrySort = { vm.retrySort() },
                                onRetryPartition = { sortId ->
                                    vm.partitions.value.firstOrNull { it.sort.id.orEmpty() == sortId }
                                        ?.let { vm.retryPartition(it) }
                                },
                                onLoadMore = { sortId ->
                                    vm.partitions.value.firstOrNull { it.sort.id.orEmpty() == sortId }
                                        ?.let { vm.loadMorePartition(it) }
                                },
                            )
                        }
                        HomePullRefreshIndicator(
                            state = pullState,
                            isRefreshing = false,
                            topPadding = topPad + HomeGridTabRowHeight,
                            modifier = Modifier.align(Alignment.TopCenter),
                        )
                    }
                } else LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .pullToRefresh(
                            isRefreshing = false,
                            state = pullState,
                            onRefresh = { vm.reload() },
                        ),
                    contentPadding = PaddingValues(
                        start = 0.dp,
                        top = 0.dp,
                        bottom = 88.dp + navBottom,
                    ),
                ) {
                    item(key = "hero") {
                        when {
                            rec.state == HomePartitionState.Ready && rec.videos.isNotEmpty() -> {
                                ProvideTmdbPosterLookup(vm) {
                                    HeroSpotlight(
                                        videos = rec.videos.take(HomeViewModel.HERO_VIDEO_COUNT),
                                        backdropColor = backdropContainer,
                                        onBackdropSeed = { argb -> backdropSeed = argb },
                                        onPosterPic = { pic -> backdropPic = pic },
                                        onCardClick = { video -> handleCardClick(vm, video, context) },
                                        fadeToBackdrop = heroBackdropEnabled,
                                    )
                                }
                            }
                            rec.state == HomePartitionState.Loading -> {
                                SkeletonBox(
                                    modifier = Modifier
                                        .fillParentMaxWidth()
                                        .height(heroSpotlightHeight(screenHeightDp)),
                                )
                            }
                            rec.state == HomePartitionState.Error -> {
                                Box(
                                    modifier = Modifier
                                        .fillParentMaxWidth()
                                        .height(heroSpotlightHeight(screenHeightDp))
                                        .background(MaterialTheme.colorScheme.surfaceContainer),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    LoadStateBox(
                                        state = LoadState.Error(),
                                        emptyText = "",
                                        errorText = stringResource(Res.string.home_load_timeout),
                                        retryText = stringResource(Res.string.common_retry),
                                        errorIconRes = Res.drawable.ic_warning,
                                        onRetry = { vm.loadHome() },
                                    )
                                }
                            }
                            else -> {
                                Spacer(modifier = Modifier.height(topPad + 8.dp))
                            }
                        }
                    }
                    item(key = "cats") {
                        HomeCategoryChips(
                            sorts = sorts,
                            onOpenSort = { sort -> PartitionListActivity.startForPartition(context, sort) },
                            modifier = Modifier.padding(start = navStart),
                        )
                    }
                    if (rec.state != HomePartitionState.Empty &&
                        (rec.state == HomePartitionState.Loading ||
                            rec.videos.size > HomeViewModel.HERO_VIDEO_COUNT)
                    ) {
                        item(key = "rec") {
                            ProvideTmdbPosterLookup(vm) {
                                PartitionSection(
                                    title = stringResource(Res.string.home_recommend),
                                    state = rec.state,
                                    videos = rec.videos.drop(HomeViewModel.HERO_VIDEO_COUNT),
                                    onLoadMore = {},
                                    onCardClick = { video -> handleCardClick(vm, video, context) },
                                    onCardLongClick = { video -> vodMenu.show(video) },
                                    modifier = Modifier.padding(start = navStart),
                                )
                            }
                        }
                    }
                    if (sortLoadFailed) {
                        item(key = "sort_error") {
                            LoadStateBox(
                                state = LoadState.Error(),
                                emptyText = "",
                                errorText = stringResource(Res.string.common_load_failed_network),
                                retryText = stringResource(Res.string.common_retry),
                                errorIconRes = Res.drawable.ic_warning,
                                onRetry = { vm.retrySort() },
                                modifier = Modifier
                                    .fillParentMaxWidth()
                                    .padding(start = navStart),
                            )
                        }
                    }
                    itemsIndexed(partitions, key = { index, p -> index.toString() + "_" + p.sort.id.orEmpty() }) { _, p ->
                        ProvideTmdbPosterLookup(vm) {
                            PartitionSection(
                                title = p.sort.name ?: "",
                                state = p.state,
                                videos = p.videos,
                                onLoadMore = { vm.loadMorePartition(p) },
                                onCardClick = { video -> handleCardClick(vm, video, context) },
                                onCardLongClick = { video -> vodMenu.show(video) },
                                onOpenAll = {
                                    PartitionListActivity.startForPartition(context, p.sort)
                                },
                                onRetry = { vm.retryPartition(p) },
                                modifier = Modifier.padding(start = navStart),
                            )
                        }
                    }
                }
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

    if (showSourceSheet) {
        AVBoxBottomSheet(
            onDismissRequest = { showSourceSheet = false },
            modifier = Modifier.heightIn(max = (screenHeightDp * 0.9f).dp),
            title = stringResource(Res.string.home_subscription_source),
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            isScrollable = false,
        ) {
            val dismissAnimated = LocalSheetDismiss.current
            val keyboard = LocalSoftwareKeyboardController.current
            val focusManager = LocalFocusManager.current
            val subscribes by vm.subscribeItems.collectAsStateWithLifecycle()
            val activeSubscribeIndex by vm.activeSubscribeIndex.collectAsStateWithLifecycle()
            var query by remember { mutableStateOf("") }
            val filtered = remember(sources, query) { SiteSearch.filter(sources, query) }
            val subscribeOptions = remember(subscribes) { subscribes.map { it.name.ifEmpty { it.url } } }
            val listState = rememberLazyListState()
            val selectedIndex = filtered.indexOfFirst { it.key == currentSource?.key }
            LaunchedEffect(query.isEmpty()) {
                if (query.isEmpty() && selectedIndex > 0) listState.scrollToItem(selectedIndex)
            }
            fun switchSubscribe(item: SubscribeSource) {
                if (vm.isSubscribeDisabled(item)) {
                    PlatformToast.show(context.getString(R.string.toast_source_auto_disabled), true)
                } else {
                    dismissAnimated()
                    vm.switchSubscribe(item)
                }
            }
            SearchField(
                query = query,
                onQueryChange = { query = it },
                onSearch = { keyboard?.hide() },
                hint = stringResource(Res.string.home_site_search_hint),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                trailing = if (subscribeOptions.isEmpty()) {
                    null
                } else {
                    {
                        AVBoxOptionMenuAction(
                            options = subscribeOptions,
                            selectedIndex = activeSubscribeIndex,
                            onSelect = { index -> subscribes.getOrNull(index)?.let(::switchSubscribe) },
                            contentDescription = stringResource(Res.string.home_subscription_source),
                        )
                    }
                },
            )
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .clearFocusOnDrag(focusManager)
                    .pointerInput(focusManager) {
                        detectTapGestures(onTap = { focusManager.clearFocus() })
                    },
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
            ) {
                if (filtered.isEmpty()) {
                    item {
                        LoadStateBox(
                            state = LoadState.Empty,
                            emptyText = stringResource(
                                if (query.isEmpty()) Res.string.config_empty_subscribe else Res.string.home_site_search_empty,
                            ),
                            errorText = "",
                            retryText = "",
                            emptyIconRes = Res.drawable.ic_empty_record,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp),
                        )
                    }
                }
                itemsIndexed(filtered) { index, bean ->
                    val selected = bean.key == currentSource?.key
                    SettingsCard(
                        position = when {
                            filtered.size == 1 -> SettingsCardPosition.SINGLE
                            index == 0 -> SettingsCardPosition.FIRST
                            index == filtered.size - 1 -> SettingsCardPosition.LAST
                            else -> SettingsCardPosition.MIDDLE
                        },
                        modifier = Modifier.padding(bottom = if (index == filtered.lastIndex) 0.dp else 2.dp),
                        color = MaterialTheme.colorScheme.surfaceBright,
                    ) {
                        SettingsOptionRow(
                            title = bean.name ?: bean.key.orEmpty(),
                            selected = selected,
                            onClick = {
                                if (!selected) {
                                    vm.switchSource(bean)
                                }
                                dismissAnimated()
                            },
                        )
                    }
                }
                item {
                    SettingsGroup(title = null, modifier = Modifier.padding(top = 20.dp)) {
                        SettingsCard(
                            position = SettingsCardPosition.SINGLE,
                            color = MaterialTheme.colorScheme.surfaceBright,
                        ) {
                            SettingsRow(
                                title = stringResource(Res.string.settings_config_manage),
                                onClick = {
                                    dismissAnimated()
                                    ConfigManageActivity.start(context)
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showSearchSettings) {
        val searchSources by vm.searchSources.collectAsStateWithLifecycle()
        val searchSettings by vm.searchSettings.collectAsStateWithLifecycle()
        SearchSettingsSheet(
            sources = searchSources.sources,
            selected = searchSources.pickedKeys,
            onApplySelection = { vm.applySourceSelection(it) },
            exactMatch = searchSettings.exactMatch,
            onExactMatchChange = vm::setExactMatch,
            homeLayout = homeLayout,
            onHomeLayoutChange = vm::setHomeLayout,
            onDismiss = { showSearchSettings = false },
        )
    }

    val menuContext = LocalContext.current
    VodCardMenu(vodMenu) { menuContext.jumpToSearch(it) }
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

@Composable
private fun PartitionSection(
    title: String,
    state: HomePartitionState,
    videos: List<Movie.Video>,
    onLoadMore: () -> Unit,
    onCardClick: (Movie.Video) -> Unit,
    onCardLongClick: (Movie.Video) -> Unit,
    onOpenAll: (() -> Unit)? = null,
    onRetry: (() -> Unit)? = null,
    cardWidth: Dp = 110.dp,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.padding(vertical = 8.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            if (onOpenAll != null) {
                HomeCapsule(
                    text = stringResource(Res.string.common_all),
                    onClick = onOpenAll,
                    trailingArrow = true,
                )
            }
        }
        when (state) {
            HomePartitionState.Idle -> Unit

            HomePartitionState.Loading -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    repeat(3) {
                        SkeletonBox(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(2f / 3f)
                                .clip(RoundedCornerShape(16.dp)),
                            shape = RoundedCornerShape(16.dp),
                        )
                    }
                }
            }

            HomePartitionState.Empty -> Text(
                text = stringResource(Res.string.common_empty_content),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(Res.string.common_load_failed_network),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { onRetry?.invoke() }) {
                        Text(text = stringResource(Res.string.common_retry))
                    }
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
                        VodCard(
                            video = video,
                            onClick = { onCardClick(video) },
                            onLongClick = { onCardLongClick(video) },
                            modifier = Modifier.width(cardWidth),
                            style = VodCardStyle.Stacked,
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
private fun HomeCategoryChips(
    sorts: List<MovieSort.SortData>,
    onOpenSort: (MovieSort.SortData) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (sorts.isEmpty()) return
    Column(modifier = modifier.padding(top = 24.dp, bottom = 12.dp)) {
        Text(
            text = stringResource(Res.string.home_all_categories),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(sorts) { sort ->
                HomeCapsule(
                    text = sort.name ?: "",
                    onClick = { onOpenSort(sort) },
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun HomeCapsule(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
    trailingArrow: Boolean = false,
    fontWeight: FontWeight = FontWeight.Medium,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.7f))
            .clickable(onClick = onClick)
            .padding(contentPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = fontWeight,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
        if (trailingArrow) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .size(18.dp)
                    .offset(x = HomeCapsuleArrowInset),
            )
        }
    }
}
