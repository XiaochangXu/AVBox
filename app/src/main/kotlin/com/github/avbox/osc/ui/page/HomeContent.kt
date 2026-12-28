@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)

package com.github.avbox.osc.ui.page

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.material3.pulltorefresh.pullToRefresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.github.avbox.osc.R
import com.github.avbox.osc.bean.Movie
import com.github.avbox.osc.bean.MovieSort
import com.github.avbox.osc.bean.SourceBean
import com.github.avbox.osc.ui.ConfigManageActivity
import com.github.avbox.osc.ui.components.CouiTopBar
import com.github.avbox.osc.util.HomeLayout
import com.github.avbox.osc.ui.components.CouiLoadStateBox
import com.github.avbox.osc.ui.components.HeroSpotlight
import com.github.avbox.osc.ui.components.CouiPosterCard
import com.github.avbox.osc.ui.components.LoadState
import com.github.avbox.osc.ui.components.PosterShape
import com.github.avbox.osc.ui.components.ProvideTmdbPosterLookup
import com.github.avbox.osc.ui.components.SkeletonBox
import com.github.avbox.osc.ui.components.VodCardMenuState
import com.github.avbox.osc.ui.components.couiSettingsPageColors
import com.github.avbox.osc.ui.components.heroSpotlightHeight
import com.github.avbox.osc.ui.components.motionEffectsSpec
import com.github.avbox.osc.ui.theme.LocalThemeConfig
import com.github.avbox.osc.ui.theme.customScheme
import com.github.avbox.osc.ui.theme.isDark
import com.github.avbox.osc.ui.theme.isSystemDarkTheme
import com.github.avbox.shared.ui.resources.*
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.navigation.CouiNavigationBarDefaults
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText
import com.itos.coui.theme.LocalCouiTextStyle
import com.itos.coui.text.rememberCouiTextStyle
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

internal const val CapsuleLogoZoom = 1.5f

/** 顶栏订阅源胶囊：图标按 1.5 倍超采样后居中绘制。 */
@Composable
internal fun RowScope.HomeSourceCapsule(sourceName: String) {
    val context = LocalContext.current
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
    BasicText(
        text = sourceName,
        style = LocalCouiTextStyle.current,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f, fill = false),
    )
    Spacer(modifier = Modifier.width(2.dp))
    Icon(
        painter = painterResource(Res.drawable.ic_arrow_down),
        contentDescription = null,
        modifier = Modifier.size(20.dp),
    )
}

/** 竖版首页：分区网格 + 分类吸顶栏 + 下拉刷新。 */
@Composable
internal fun HomeVerticalContent(
    vm: HomeViewModel,
    sorts: List<MovieSort.SortData>,
    partitions: List<HomePartitionUi>,
    activeSortId: String?,
    sortLoadFailed: Boolean,
    sourceKey: String?,
    topPad: Dp,
    contentPadding: PaddingValues,
    navStart: Dp,
    pullState: PullToRefreshState,
    gridStates: MutableMap<String, LazyGridState>,
    onCardClick: (Movie.Video) -> Unit,
    onCardLongClick: (Movie.Video) -> Unit,
    applyFilterSelection: (String, Map<String, String>) -> Unit,
    posterShape: PosterShape = PosterShape.Portrait,
) {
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
                sourceKey = sourceKey,
                topPadding = topPad,
                underlapHeader = true,
                contentPadding = contentPadding,
                onCardClick = onCardClick,
                onCardLongClick = onCardLongClick,
                onSelectSort = { vm.ensureLoaded(it) },
                onApplyFilter = applyFilterSelection,
                onRetrySort = { vm.retrySort() },
                onRetryPartition = { sortId ->
                    vm.partitions.value.firstOrNull { it.sort.id.orEmpty() == sortId }
                        ?.let { vm.retryPartition(it) }
                },
                onLoadMore = { sortId ->
                    vm.partitions.value.firstOrNull { it.sort.id.orEmpty() == sortId }
                        ?.let { vm.loadMorePartition(it) }
                },
                gridStates = gridStates,
                showFilterChips = false,
                shapeProvider = { posterShape },
                card = { video, onClick, onLongClick, cardModifier ->
                    CouiPosterCard(
                        video = video,
                        onClick = onClick,
                        onLongClick = onLongClick,
                        modifier = cardModifier,
                        shape = posterShape,
                    )
                },
                stateError = { message, retry ->
                    CouiLoadStateBox(
                        state = LoadState.Error(),
                        emptyText = "",
                        errorText = message,
                        retryText = stringResource(Res.string.common_retry),
                        errorIconRes = Res.drawable.ic_warning,
                        onRetry = retry,
                        modifier = Modifier.fillMaxWidth().padding(top = 48.dp),
                    )
                },
                stateEmpty = { message ->
                    CouiText(
                        text = message,
                        kind = CouiTextKind.ItemSummary,
                        color = couiSettingsPageColors().summary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = 48.dp),
                    )
                },
            )
        }
        HomePullRefreshIndicator(
            state = pullState,
            isRefreshing = false,
            topPadding = topPad,
            modifier = Modifier.align(Alignment.TopCenter),
        )
    }
}

/** 横版首页：Hero 大图 + 推荐分区 + 全部订阅分区列表。 */
@Composable
internal fun HomeHorizontalContent(
    vm: HomeViewModel,
    rec: HomeViewModel.Rec,
    partitions: List<HomePartitionUi>,
    sortLoadFailed: Boolean,
    heroBackdropEnabled: Boolean,
    posterShape: PosterShape = PosterShape.Portrait,
    backdropContainer: Color,
    screenHeightDp: Int,
    topPad: Dp,
    navStart: Dp,
    navBottom: Dp,
    listState: LazyListState,
    pullState: PullToRefreshState,
    onCardClick: (Movie.Video) -> Unit,
    onCardLongClick: (Movie.Video) -> Unit,
    onOpenAll: (HomePartitionUi) -> Unit,
    onBackdropSeed: (Int?) -> Unit,
    onPosterPic: (String) -> Unit,
) {
    LazyColumn(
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
                            onBackdropSeed = { argb -> onBackdropSeed(argb) },
                            onPosterPic = { pic -> onPosterPic(pic) },
                            onCardClick = onCardClick,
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
                            .background(backdropContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        CouiEmptyState(
                            text = stringResource(Res.string.home_load_timeout),
                            iconRes = Res.drawable.ic_warning,
                            modifier = Modifier.fillMaxSize(),
                            action = {
                                CouiHomeCapsule(
                                    text = stringResource(Res.string.common_retry),
                                    onClick = { vm.loadHome() },
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                                )
                            },
                        )
                    }
                }

                else -> {
                    Spacer(modifier = Modifier.height(topPad + 8.dp))
                }
            }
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
                        onCardClick = onCardClick,
                        onCardLongClick = onCardLongClick,
                        modifier = Modifier.padding(start = navStart, top = 8.dp),
                        shape = posterShape,
                    )
                }
            }
        }
        if (sortLoadFailed) {
            item(key = "sort_error") {
                CouiEmptyState(
                    text = stringResource(Res.string.common_load_failed_network),
                    iconRes = Res.drawable.ic_warning,
                    modifier = Modifier
                        .fillParentMaxWidth()
                        .padding(start = navStart, top = 24.dp, bottom = 24.dp),
                    action = {
                        CouiHomeCapsule(
                            text = stringResource(Res.string.common_retry),
                            onClick = { vm.retrySort() },
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        )
                    },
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
                    onCardClick = onCardClick,
                    onCardLongClick = onCardLongClick,
                    onOpenAll = { onOpenAll(p) },
                    onRetry = { vm.retryPartition(p) },
                    modifier = Modifier.padding(start = navStart),
                    shape = posterShape,
                )
            }
        }
    }
}

/** 首页配色：主色随 Hero 海报种子重算，容器色做过渡。 */
internal data class HomeThemeColors(
    val dark: Boolean,
    val scheme: ColorScheme,
    val container: Color,
)

@Composable
internal fun rememberHomeTheme(backdropSeed: Int?, enabled: Boolean): HomeThemeColors {
    val themeConfig = LocalThemeConfig.current
    val dark = themeConfig.isDark(isSystemDarkTheme())
    val baseScheme = MaterialTheme.colorScheme
    val seed = backdropSeed?.takeIf { enabled }
    val scheme = if (seed == null) {
        baseScheme
    } else {
        remember(seed, dark, themeConfig.specVersion) {
            customScheme(seed, dark, themeConfig.style, themeConfig.specVersion)
        }
    }
    val container by animateColorAsState(
        targetValue = if (seed == null) {
            baseScheme.surfaceContainer
        } else {
            lerp(scheme.primaryContainer, scheme.surfaceContainer, HomeBackdropTintBlend)
        },
        animationSpec = motionEffectsSpec<Color>(),
        label = "homeBackdrop",
    )
    return HomeThemeColors(dark = dark, scheme = scheme, container = container)
}

private const val HomeBackdropTintBlend = 0.35f

/** 加载态 / 无源态 / 正常内容三选一。 */
@Composable
internal fun HomeBody(
    pageLoading: Boolean,
    hasSources: Boolean,
    onCreateSource: () -> Unit,
    content: @Composable () -> Unit,
) {
    when {
        pageLoading -> {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                ContainedLoadingIndicator(Modifier.size(64.dp))
            }
        }

        !hasSources -> CouiEmptyState(
            text = stringResource(Res.string.home_no_source),
            iconRes = Res.drawable.ic_empty_record,
            modifier = Modifier.fillMaxSize(),
            action = {
                CouiHomeCapsule(
                    text = stringResource(Res.string.config_add_subscribe),
                    onClick = onCreateSource,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                )
            },
        )

        else -> content()
    }
}

/** 首页顶栏：订阅源胶囊 + 搜索设置 + 全部分类。 */
@Composable
internal fun HomeTopBar(
    backdrop: CouiBackdrop,
    sourceName: String,
    dark: Boolean,
    navStart: Dp,
    topBarInsets: WindowInsets,
    onSourceClick: () -> Unit,
    onActionClick: () -> Unit,
    onSecondaryActionClick: () -> Unit,
    secondaryActionModifier: Modifier,
    onLeadingActionClick: () -> Unit,
    leadingActionModifier: Modifier,
) {
    CouiTopBar(
        backdrop = backdrop,
        onSourceClick = onSourceClick,
        onActionClick = onActionClick,
        modifier = Modifier
            .padding(start = navStart)
            .windowInsetsPadding(topBarInsets),
        dark = dark,
        material = CouiNavigationBarDefaults.material(dark),
        sourceContent = { HomeSourceCapsule(sourceName) },
        actionContent = {
            Icon(
                painter = painterResource(Res.drawable.ic_settings_preference),
                contentDescription = stringResource(Res.string.search_settings),
                modifier = Modifier.size(24.dp),
            )
        },
        onSecondaryActionClick = onSecondaryActionClick,
        secondaryActionContent = {
            Icon(
                painter = painterResource(Res.drawable.ic_apps),
                contentDescription = stringResource(Res.string.home_all_categories),
                modifier = Modifier.size(24.dp),
            )
        },
        secondaryActionModifier = secondaryActionModifier,
        onLeadingActionClick = onLeadingActionClick,
        leadingActionModifier = leadingActionModifier,
        leadingActionContent = {
            Icon(
                painter = painterResource(Res.drawable.ic_interests),
                contentDescription = stringResource(Res.string.search_home_poster),
                modifier = Modifier.size(24.dp),
            )
        },
    )
}

/** 首页三个浮层：源面板、搜索设置、筛选面板。分类菜单由页面持有（依赖 anchor）。 */
@Composable
internal fun HomeOverlays(
    vm: HomeViewModel,
    sources: List<SourceBean>,
    currentSourceKey: String?,
    currentSort: MovieSort.SortData?,
    homeLayout: HomeLayout,
    sourceSheetVisible: MutableState<Boolean>,
    searchSettingsVisible: MutableState<Boolean>,
    filterSheetVisible: MutableState<Boolean>,
    applyFilterSelection: (String, Map<String, String>) -> Unit,
    onDismissSourceSheet: () -> Unit,
    onDismissSearchSettings: () -> Unit,
    onDismissFilterSheet: () -> Unit,
) {
    val context = LocalContext.current
    val searchSources by vm.searchSources.collectAsStateWithLifecycle()
    val searchSettings by vm.searchSettings.collectAsStateWithLifecycle()

    CouiHomeSourceSheet(
        visible = sourceSheetVisible,
        sources = sources,
        currentSourceKey = currentSourceKey,
        onSelectSource = { vm.switchSource(it) },
        onOpenConfigManage = { ConfigManageActivity.start(context) },
        onDismiss = onDismissSourceSheet,
    )
    CouiSearchSettingsSheet(
        visible = searchSettingsVisible,
        sources = searchSources.sources,
        selected = searchSources.pickedKeys,
        onApplySelection = { vm.applySourceSelection(it) },
        exactMatch = searchSettings.exactMatch,
        onExactMatchChange = vm::setExactMatch,
        homeLayout = homeLayout,
        onHomeLayoutChange = vm::setHomeLayout,
        onDismiss = onDismissSearchSettings,
    )
    if (homeLayout == HomeLayout.Vertical && currentSort != null) {
        val sheetExcludedKeys = setOfNotNull(currentSort.quickFilter()?.key)
        val draft = rememberCouiFilterDraft(
            sort = currentSort,
            visible = filterSheetVisible.value,
            retainedKeys = sheetExcludedKeys,
            onApply = { applyFilterSelection(currentSort.id.orEmpty(), it) },
            onDismiss = onDismissFilterSheet,
        )
        CouiFilterSheet(
            sort = currentSort,
            visible = filterSheetVisible,
            selection = draft.selection,
            excludedKeys = sheetExcludedKeys,
            onDismiss = onDismissFilterSheet,
            onSelectionChange = draft.onSelectionChange,
            onClear = draft.onClear,
            onConfirm = draft.onConfirm,
        )
    }
}
