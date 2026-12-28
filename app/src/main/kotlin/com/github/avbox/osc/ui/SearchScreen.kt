@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.github.avbox.osc.ui

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.avbox.osc.ui.components.CouiPosterCard
import com.github.avbox.osc.ui.components.PosterShape
import com.github.avbox.osc.ui.components.VodCardMenuState
import com.github.avbox.osc.ui.components.couiSettingsPageColors
import com.github.avbox.osc.ui.components.rememberVodCardMenuState
import com.github.avbox.osc.ui.page.CouiEmptyState
import com.github.avbox.osc.ui.page.CouiSearchIdleContent
import com.github.avbox.osc.ui.page.CouiSearchRailFilterField
import com.github.avbox.osc.ui.page.CouiSearchRailItem
import com.github.avbox.osc.ui.page.CouiSearchResultRow
import com.github.avbox.osc.ui.page.CouiSearchSourceChip
import com.github.avbox.osc.ui.page.CouiSearchSourceHeader
import com.github.avbox.osc.ui.page.CouiVodCardMenu
import com.github.avbox.osc.ui.page.SearchSourceResult
import com.github.avbox.osc.ui.page.jumpToSearch
import com.github.avbox.osc.ui.page.openVodCardOrDetail
import com.github.avbox.osc.ui.platform.statusBarInsetsIgnoringVisibility
import com.github.avbox.osc.util.SearchLayout
import com.github.avbox.shared.ui.resources.*
import com.itos.coui.layout.Scaffold
import com.itos.coui.menu.CouiMenuItem
import com.itos.coui.menu.Menu
import com.itos.coui.menu.couiMenuAnchor
import com.itos.coui.menu.rememberCouiMenuAnchor
import com.itos.coui.theme.CouiTheme
import com.itos.coui.topappbar.CouiTopAppBarDefaults
import com.itos.coui.topappbar.TopAppBar
import com.itos.coui.topappbar.TopAppBarButton
import com.itos.coui.topappbar.TopAppBarSearch
import com.itos.coui.topappbar.rememberCouiTopAppBarSearchState
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

private const val SuggestDebounceMs = 120L

/** 搜索页的全部数据面：10 条 StateFlow 只在这里汇聚一次，页面与子区都读同一个快照。 */
@Immutable
internal data class SearchUiState(
    val results: List<SearchSourceResult> = emptyList(),
    val running: Boolean = false,
    val hotSearch: List<String> = emptyList(),
    val suggest: List<String> = emptyList(),
    val history: List<String> = emptyList(),
    val searchedTitle: String = "",
    val exactMatch: Boolean = false,
    val sitesEmpty: Boolean = false,
    val resultLayout: SearchLayout = SearchLayout.Horizontal,
    val incognito: Boolean = false,
)

@Composable
private fun searchUiState(vm: SearchViewModel): SearchUiState {
    val results by vm.results.collectAsState()
    val running by vm.running.collectAsState()
    val hotSearch by vm.hotSearch.collectAsState()
    val suggest by vm.suggest.collectAsState()
    val history by vm.searchHistory.collectAsState()
    val searchedTitle by vm.searchedTitle.collectAsState()
    val exactMatch by vm.exactMatch.collectAsState()
    val sitesEmpty by vm.sitesEmpty.collectAsState()
    val resultLayout by vm.resultLayout.collectAsState()
    val incognito by vm.incognito.collectAsState()
    return SearchUiState(
        results = results,
        running = running,
        hotSearch = hotSearch,
        suggest = suggest,
        history = history,
        searchedTitle = searchedTitle,
        exactMatch = exactMatch,
        sitesEmpty = sitesEmpty,
        resultLayout = resultLayout,
        incognito = incognito,
    )
}

@Composable
private fun rememberSearchViewModel(initialQuery: String): SearchViewModel {
    return viewModel(initializer = { SearchViewModel(initialQuery) })
}

@Composable
fun SearchScreen(
    initialQuery: String = "",
    onClose: () -> Unit,
    vm: SearchViewModel = rememberSearchViewModel(initialQuery),
) {
    val context = LocalContext.current
    val activity = context as? android.app.Activity
    val focusManager = LocalFocusManager.current
    val ui = searchUiState(vm)
    var query by remember {
        mutableStateOf(initialQuery)
    }
    var selectedSource by remember { mutableStateOf<String?>(null) }
    val vodMenu = rememberVodCardMenuState(
        lookupCollected = vm::isVideoCollected,
        onCollectToggle = vm::toggleVideoCollect,
    )

    LaunchedEffect(query) {
        val t = query.trim()
        if (t.isEmpty()) {
            vm.clearSuggest()
        } else {
            if (t.length > 1) delay(SuggestDebounceMs)
            vm.fetchSuggest(t)
        }
    }

    val resultListState = rememberLazyListState()

    LaunchedEffect(ui.resultLayout) {
        selectedSource = null
    }

    fun submit(text: String) {
        val t = text.trim()
        if (t.isEmpty()) return
        query = t
        hideIme(activity)
        focusManager.clearFocus()
        selectedSource = null
        vm.search(t)
    }

    fun resetSearch() {
        query = ""
        selectedSource = null
        vm.reset()
    }

    var searchFocusPending by remember { mutableStateOf(initialQuery.isBlank()) }
    val dark = CouiTheme.isDark
    val pageColors = couiSettingsPageColors(dark)

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = pageColors.background,
        windowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            SearchTopBar(
                query = query,
                resultLayout = ui.resultLayout,
                focusPending = searchFocusPending,
                onQueryChange = { query = it },
                onSearch = { submit(query) },
                onClear = { resetSearch() },
                onFocused = { searchFocusPending = false },
                onClose = onClose,
                onSelectLayout = vm::setResultLayout,
            )
        },
    ) { padding ->
        val topPad = padding.calculateTopPadding()
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures(onTap = { focusManager.clearFocus() })
                },
        ) {
            when {
                ui.results.isEmpty() && !ui.running && ui.sitesEmpty -> SearchNoSitePane()

                ui.results.isEmpty() && !ui.running -> SearchIdlePane(
                    ui = ui,
                    query = query,
                    topPad = topPad,
                    onSearch = { submit(it) },
                    onClearHistory = { vm.clearSearchHistory() },
                    onRemoveHistory = { word -> vm.removeSearchHistory(word) },
                )

                else -> {
                    val hits = remember(ui.results) { SearchHits.sources(ui.results) }
                    if (hits.isEmpty() && !ui.running) {
                        SearchNoResultPane(exactMatch = ui.exactMatch, searchedTitle = ui.searchedTitle)
                    } else {
                        SearchResultPane(
                            ui = ui,
                            vm = vm,
                            vodMenu = vodMenu,
                            context = context,
                            focusManager = focusManager,
                            selectedSource = selectedSource,
                            onSelectSource = { selectedSource = it },
                            listState = resultListState,
                            topPad = topPad,
                        )
                    }
                }
            }
        }
    }

    CouiVodCardMenu(vodMenu) { context.jumpToSearch(it) }
}

@Composable
private fun SearchTopBar(
    query: String,
    resultLayout: SearchLayout,
    focusPending: Boolean,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onClear: () -> Unit,
    onFocused: () -> Unit,
    onClose: () -> Unit,
    onSelectLayout: (SearchLayout) -> Unit,
) {
    val searchState = rememberCouiTopAppBarSearchState(true)
    val dark = CouiTheme.isDark
    val pageColors = couiSettingsPageColors(dark)
    val topBarInsets = statusBarInsetsIgnoringVisibility().union(WindowInsets.displayCutout)
    TopAppBar(
        title = {
            TopAppBarSearch(
                state = searchState,
                query = query,
                onQueryChange = onQueryChange,
                onSearch = onSearch,
                placeholder = stringResource(Res.string.search_field_hint),
                focusPending = focusPending,
                onFocused = onFocused,
                endPadding = 0.dp,
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(Res.string.common_clear),
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .padding(end = 12.dp)
                                .clip(CircleShape)
                                .clickable { onClear() }
                                .padding(4.dp)
                                .size(18.dp),
                        )
                    }
                },
                title = {},
            )
        },
        navigationIcon = {
            TopAppBarButton(onClick = onClose) {
                Icon(
                    painter = painterResource(Res.drawable.ic_arrow_left),
                    contentDescription = stringResource(Res.string.common_back),
                    modifier = Modifier.size(24.dp),
                )
            }
        },
        actions = {
            CouiLayoutSwitchAction(
                selected = resultLayout,
                onSelect = onSelectLayout,
            )
        },
        dark = dark,
        colors = CouiTopAppBarDefaults.colors(
            backgroundColor = pageColors.background,
            titleColor = pageColors.title,
            actionIconColor = pageColors.title,
            dark = dark,
        ),
        windowInsets = topBarInsets,
    )
}

@Composable
private fun SearchNoSitePane() {
    CouiEmptyState(
        text = stringResource(Res.string.search_no_site),
        iconRes = Res.drawable.ic_empty_record,
        modifier = Modifier.fillMaxSize(),
    )
}

@Composable
private fun SearchNoResultPane(exactMatch: Boolean, searchedTitle: String) {
    CouiEmptyState(
        text = if (exactMatch) {
            stringResource(Res.string.search_no_exact_result, searchedTitle)
        } else {
            stringResource(Res.string.search_no_result, searchedTitle)
        },
        iconRes = Res.drawable.ic_empty_record,
        modifier = Modifier.fillMaxSize(),
    )
}

@Composable
private fun SearchIdlePane(
    ui: SearchUiState,
    query: String,
    topPad: Dp,
    onSearch: (String) -> Unit,
    onClearHistory: () -> Unit,
    onRemoveHistory: (String) -> Unit,
) {
    CouiSearchIdleContent(
        history = ui.history,
        hotSearch = ui.hotSearch,
        suggest = ui.suggest,
        query = query,
        topPad = topPad,
        incognito = ui.incognito,
        onSearch = onSearch,
        onClearHistory = onClearHistory,
        onRemoveHistory = onRemoveHistory,
    )
}

@Composable
private fun SearchResultPane(
    ui: SearchUiState,
    vm: SearchViewModel,
    vodMenu: VodCardMenuState,
    context: Context,
    focusManager: FocusManager,
    selectedSource: String?,
    onSelectSource: (String?) -> Unit,
    listState: LazyListState,
    topPad: Dp,
) {
    val landscapePoster by vm.landscapePoster.collectAsState()
    val posterShape = if (landscapePoster) PosterShape.Landscape else PosterShape.Portrait
    SearchResultsSection(
        tmdbCache = vm,
        results = ui.results,
        running = ui.running,
        selectedSource = selectedSource,
        onSelectSource = {
            focusManager.clearFocus()
            onSelectSource(it)
        },
        resultLayout = ui.resultLayout,
        listState = listState,
        searchedTitle = ui.searchedTitle,
        exactMatch = ui.exactMatch,
        topPad = topPad,
        onCardClick = {
            focusManager.clearFocus()
            context.openVodCardOrDetail(it)
        },
        onCardLongClick = { vodMenu.show(it) },
        onOpenAll = { videos, name ->
            PartitionListActivity.startForSearch(context, videos, name)
        },
        siteFilterField = { siteQuery, onSiteQueryChange ->
            CouiSearchRailFilterField(
                query = siteQuery,
                onQueryChange = onSiteQueryChange,
            )
        },
        railItem = { name, selected, onClick, iconRes, itemModifier ->
            CouiSearchRailItem(
                name = name,
                selected = selected,
                onClick = onClick,
                modifier = itemModifier,
                iconRes = iconRes,
            )
        },
        resultRow = { video, siteName, onClick, onLongClick, itemModifier ->
            CouiSearchResultRow(
                video = video,
                siteName = siteName,
                onClick = onClick,
                onLongClick = onLongClick,
                modifier = itemModifier,
            )
        },
        railDividerVisible = false,
        railSpacing = 12.dp,
        resultSpacing = 12.dp,
        chip = { name, selected, onClick ->
            CouiSearchSourceChip(name = name, selected = selected, onClick = onClick)
        },
        sourceHeader = { name, onOpenAll ->
            CouiSearchSourceHeader(name = name, onOpenAll = onOpenAll)
        },
        card = { video, onClick, onLongClick, itemModifier ->
            CouiPosterCard(
                video = video,
                onClick = onClick,
                onLongClick = onLongClick,
                modifier = itemModifier,
                shape = posterShape,
            )
        },
        shapeFor = { posterShape },
    )
}

@Composable
private fun CouiLayoutSwitchAction(
    selected: SearchLayout,
    onSelect: (SearchLayout) -> Unit,
) {
    val anchor = rememberCouiMenuAnchor()
    var expanded by remember { mutableStateOf(false) }
    TopAppBarButton(
        onClick = { anchor.open { expanded = true } },
        modifier = Modifier.couiMenuAnchor(anchor),
    ) {
        Icon(
            painter = painterResource(Res.drawable.ic_more_vert),
            contentDescription = stringResource(Res.string.search_result_layout),
            modifier = Modifier.size(24.dp),
        )
    }
    Menu(
        expanded = expanded,
        onDismissRequest = { expanded = false },
        items = listOf(
            CouiMenuItem(
                SearchLayout.Horizontal,
                stringResource(Res.string.search_result_layout_horizontal),
                selected = selected == SearchLayout.Horizontal,
            ),
            CouiMenuItem(
                SearchLayout.Vertical,
                stringResource(Res.string.search_result_layout_vertical),
                selected = selected == SearchLayout.Vertical,
            ),
        ),
        onItemClick = { item ->
            expanded = false
            onSelect(item.value)
        },
        anchor = anchor,
    )
}
