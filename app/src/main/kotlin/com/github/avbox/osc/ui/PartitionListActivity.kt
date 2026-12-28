@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.github.avbox.osc.ui

import android.content.Context
import android.content.Intent
import com.github.avbox.osc.ui.platform.PlatformToast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import org.jetbrains.compose.resources.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import com.github.avbox.osc.R
import com.github.avbox.osc.ui.base.BaseActivity
import com.github.avbox.osc.bean.Movie
import com.github.avbox.osc.bean.MovieSort
import com.github.avbox.osc.ui.components.CouiLoadStateBox
import com.github.avbox.osc.ui.components.CouiPosterCard
import com.github.avbox.osc.ui.components.LoadState
import com.github.avbox.osc.ui.components.PosterShape
import com.github.avbox.osc.ui.components.ProvideTmdbPosterLookup
import com.github.avbox.osc.ui.components.couiSettingsPageColors
import com.github.avbox.osc.ui.page.CouiFilterSheet
import com.github.avbox.osc.ui.page.CouiVodCardMenu
import com.github.avbox.osc.ui.components.rememberVodCardMenuState
import com.github.avbox.osc.ui.WindowSize
import com.github.avbox.osc.ui.page.PartitionListViewModel
import com.github.avbox.osc.ui.page.activeFilterSelection
import com.github.avbox.osc.ui.page.dispatchVodCardClick
import com.github.avbox.osc.ui.page.openVodCardOrDetail
import com.github.avbox.osc.ui.page.rememberCouiFilterDraft
import com.github.avbox.osc.ui.page.shouldPrefetchNextPage
import com.github.avbox.osc.ui.platform.statusBarInsetsIgnoringVisibility
import com.github.avbox.osc.ui.settings.AppThemeHost
import com.github.avbox.shared.ui.resources.*
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Scaffold
import com.itos.coui.overlay.CouiOverlayHost
import com.itos.coui.theme.LocalCouiTextStyle
import com.itos.coui.theme.CouiTheme
import com.itos.coui.topappbar.CouiTopAppBarDefaults
import com.itos.coui.topappbar.LargeTopAppBar
import com.itos.coui.topappbar.TopAppBarButton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.github.avbox.osc.ui.page.jumpToSearch
import org.jetbrains.compose.resources.stringResource

class PartitionListActivity : BaseActivity() {

    private val vm: PartitionListViewModel by lazy {
        ViewModelProvider(this)[PartitionListViewModel::class.java]
    }

    private var mode: String = MODE_PARTITION

    companion object {
        private const val EXTRA_MODE = "mode"
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_SORT = "sort_json"
        private const val EXTRA_VIDEOS = "videos_json"
        private const val EXTRA_SOURCE = "source_key"
        const val MODE_PARTITION = "partition"
        const val MODE_SEARCH = "search"
        const val MODE_FOLDER = "folder"

        fun startForPartition(context: Context, sort: MovieSort.SortData) {
            context.startActivity(Intent(context, PartitionListActivity::class.java).apply {
                putExtra(EXTRA_MODE, MODE_PARTITION)
                putExtra(EXTRA_TITLE, sort.name ?: "")
                putExtra(EXTRA_SORT, Gson().toJson(sort))
            })
        }

        fun startForFolder(context: Context, folderId: String, folderName: String, sourceKey: String?) {
            val sort = MovieSort.SortData(folderId, folderName)
            context.startActivity(Intent(context, PartitionListActivity::class.java).apply {
                putExtra(EXTRA_MODE, MODE_FOLDER)
                putExtra(EXTRA_TITLE, folderName)
                putExtra(EXTRA_SORT, Gson().toJson(sort))
                putExtra(EXTRA_SOURCE, sourceKey)
            })
        }

        fun startForSearch(context: Context, videos: List<Movie.Video>, title: String) {
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                val videosJson = Gson().toJson(videos)
                withContext(Dispatchers.Main) {
                    context.startActivity(Intent(context, PartitionListActivity::class.java).apply {
                        putExtra(EXTRA_MODE, MODE_SEARCH)
                        putExtra(EXTRA_TITLE, title)
                        putExtra(EXTRA_VIDEOS, videosJson)
                    })
                }
            }
        }
    }

    override fun shouldRefreshAutoSize(): Boolean = true

    override fun hideSysBar() {
    }

    override fun init() {
        enableTransparentEdgeToEdge()
        mode = intent.getStringExtra(EXTRA_MODE) ?: MODE_PARTITION
        openFromIntent(intent)
        val searchVideosJson = intent.getStringExtra(EXTRA_VIDEOS)
        findViewById<ComposeView>(R.id.compose_view).setContent {
            AppThemeHost {
                CouiOverlayHost(isolateSampling = false) {
                    PartitionListScreen(
                        mode = mode,
                        videosJson = searchVideosJson,
                        onBack = { finish() },
                        vm = vm,
                    )
                }
            }
        }
    }

    private fun openFromIntent(intent: Intent?) {
        val data = intent ?: return
        if (mode == MODE_SEARCH) {
            vm.setStaticTitle(data.getStringExtra(EXTRA_TITLE) ?: "")
            return
        }
        val sortJson = data.getStringExtra(EXTRA_SORT) ?: return
        vm.load(
            Gson().fromJson(sortJson, MovieSort.SortData::class.java),
            data.getStringExtra(EXTRA_SOURCE),
            data.getStringExtra(EXTRA_TITLE) ?: "",
        )
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PartitionListScreen(mode: String, videosJson: String?, onBack: () -> Unit, vm: PartitionListViewModel) {
    val context = LocalContext.current
    val filterOpen = remember { mutableStateOf(false) }
    val ui by vm.ui.collectAsState()
    val title by vm.title.collectAsState()
    val level by vm.level.collectAsState()
    val landscapePoster by vm.landscapePoster.collectAsState()
    val posterShape = if (landscapePoster) PosterShape.Landscape else PosterShape.Portrait
    val vodMenu = rememberVodCardMenuState(
        lookupCollected = vm::isVideoCollected,
        onCollectToggle = vm::toggleVideoCollect,
    )

    LaunchedEffect(vm) {
        vm.actionMessages.collect { msg ->
            PlatformToast.show(msg)
        }
    }
    val searchVideos by produceState<List<Movie.Video>>(emptyList(), videosJson) {
        val json = videosJson ?: return@produceState
        value = withContext(Dispatchers.IO) {
            val type = object : TypeToken<List<Movie.Video>>() {}.type
            Gson().fromJson<List<Movie.Video>>(json, type)
        }
    }

    val dark = CouiTheme.isDark
    val pageColors = couiSettingsPageColors(dark)
    val density = LocalDensity.current
    val scrollBehavior = CouiTopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val topBarInsets = statusBarInsetsIgnoringVisibility().union(WindowInsets.displayCutout)
    val filterActive = remember(level) { vm.sort?.activeFilterSelection()?.isNotEmpty() == true }

    Scaffold(
        modifier = Modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = pageColors.background,
        windowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            LargeTopAppBar(
                title = {
                    BasicText(
                        text = title,
                        style = LocalCouiTextStyle.current,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    TopAppBarButton(onClick = onBack) {
                        Icon(
                            painter = painterResource(Res.drawable.ic_arrow_left),
                            contentDescription = stringResource(Res.string.common_back),
                            modifier = Modifier.size(24.dp),
                        )
                    }
                },
                actions = {
                    if (mode == PartitionListActivity.MODE_PARTITION) {
                        TopAppBarButton(onClick = {
                            filterOpen.value = true
                        }) {
                            Icon(
                                painter = painterResource(Res.drawable.ic_filter),
                                contentDescription = stringResource(Res.string.common_filter),
                                tint = if (filterActive) pageColors.accent else pageColors.title,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                },
                scrollBehavior = scrollBehavior,
                dark = dark,
                windowInsets = topBarInsets.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
            )
        },
    ) { padding ->
        val contentPadding = remember(scrollBehavior, padding, density) {
            scrollBehavior.state.contentPadding(padding, density)
        }
        val gridPadding = remember(contentPadding) {
            PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = contentPadding.calculateTopPadding() + CouiPageDefaults.groupSpacing,
                bottom = 8.dp,
            )
        }
        when {
            mode == PartitionListActivity.MODE_SEARCH -> ProvideTmdbPosterLookup(vm) {
                VideoGrid(
                    videos = searchVideos,
                    onCardClick = { video -> context.openVodCardOrDetail(video) },
                    onCardLongClick = { video -> vodMenu.show(video) },
                    onLoadMore = {},
                    contentPadding = gridPadding,
                    shape = posterShape,
                )
            }

            ui.state == PartitionListViewModel.State.Loading -> CouiLoadStateBox(
                state = LoadState.Loading,
                emptyText = "",
                errorText = "",
                retryText = "",
                modifier = Modifier.fillMaxSize(),
                loadingContent = { ContainedLoadingIndicator(Modifier.size(64.dp)) },
            )

            ui.state == PartitionListViewModel.State.Empty -> CouiLoadStateBox(
                state = LoadState.Empty,
                emptyText = stringResource(Res.string.common_empty_content),
                errorText = "",
                retryText = "",
                emptyIconRes = Res.drawable.ic_empty_record,
                modifier = Modifier.fillMaxSize(),
            )

            else -> ProvideTmdbPosterLookup(vm) {
                VideoGrid(
                    videos = ui.videos,
                    onCardClick = { video -> context.dispatchVodCardClick(video, onAction = { vm.runAction(it) }) },
                    onCardLongClick = { video -> vodMenu.show(video) },
                    onLoadMore = { vm.loadMore() },
                    enableLoadMore = true,
                    contentPadding = gridPadding,
                    resetKey = level,
                    shape = posterShape,
                )
            }
        }
    }

    val menuContext = LocalContext.current
    CouiVodCardMenu(vodMenu) { menuContext.jumpToSearch(it) }

    vm.sort?.let { sort ->
        val draft = rememberCouiFilterDraft(
            sort = sort,
            visible = filterOpen.value,
            onApply = { vm.applyFilter(it) },
            onDismiss = { filterOpen.value = false },
        )
        CouiFilterSheet(
            sort = sort,
            visible = filterOpen,
            selection = draft.selection,
            onDismiss = { filterOpen.value = false },
            onSelectionChange = draft.onSelectionChange,
            onClear = draft.onClear,
            onConfirm = draft.onConfirm,
        )
    }
}

@Composable
private fun VideoGrid(
    videos: List<Movie.Video>,
    onCardClick: (Movie.Video) -> Unit,
    onCardLongClick: (Movie.Video) -> Unit,
    onLoadMore: () -> Unit = {},
    enableLoadMore: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    resetKey: Any? = null,
    shape: PosterShape = PosterShape.Portrait,
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val gridColumns = WindowSize.gridColumns(
        availableWidthDp = (maxWidth - 32.dp).value.toInt(),
        minColumns = 3,
        landscape = shape == PosterShape.Landscape,
    )
    val gridState = rememberLazyGridState()
    val videoKeys = remember(videos) { videos.uniqueLazyKeys { it.id.orEmpty() } }
    LaunchedEffect(resetKey) {
        if (resetKey != null) gridState.scrollToItem(0)
    }
    LazyVerticalGrid(
        columns = GridCells.Fixed(gridColumns),
        state = gridState,
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        itemsIndexed(videos, key = { i, _ -> videoKeys.getOrElse(i) { "__idx_$i" } }) { _, video ->
            CouiPosterCard(
                video = video,
                onClick = { onCardClick(video) },
                onLongClick = { onCardLongClick(video) },
                shape = shape,
            )
        }
        if (enableLoadMore) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                LaunchedEffect(videos.size) { onLoadMore() }
            }
        }
    }
    if (enableLoadMore) {
        LaunchedEffect(gridState, videos.size) {
            snapshotFlow { gridState.layoutInfo }
                .first { info ->
                    val last = info.visibleItemsInfo.lastOrNull()?.index ?: return@first false
                    shouldPrefetchNextPage(last, info.totalItemsCount, gridColumns)
                }
            onLoadMore()
        }
    }
    }
}
