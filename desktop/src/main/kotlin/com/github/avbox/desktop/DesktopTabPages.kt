package com.github.avbox.desktop

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.avbox.osc.api.TmdbPoster
import com.github.avbox.osc.bean.Movie
import com.github.avbox.osc.event.UiChange
import com.github.avbox.osc.event.UiEvents
import com.github.avbox.osc.net.HttpClients
import com.github.avbox.osc.ui.components.AppTopBarScaffold
import com.github.avbox.osc.ui.components.LoadState
import com.github.avbox.osc.ui.components.LoadStateBox
import com.github.avbox.osc.ui.components.ProvideTmdbPosterLookup
import com.github.avbox.osc.ui.components.glassTopBarSurface
import com.github.avbox.osc.ui.page.FollowingPage
import com.github.avbox.osc.ui.page.HomeGridLayout
import com.github.avbox.osc.ui.page.RecordsPage
import com.github.avbox.osc.ui.page.RecordsUiActions
import com.github.avbox.osc.ui.page.RecordsUiState
import com.github.avbox.osc.ui.page.SettingsPage
import com.github.avbox.osc.ui.page.SettingsPageActions
import com.github.avbox.osc.ui.page.SettingsPageUi
import com.github.avbox.osc.ui.platform.DohOptions
import com.github.avbox.osc.ui.platform.PlatformLoadingIndicator
import com.github.avbox.osc.ui.settings.SettingsLinks
import com.github.avbox.osc.ui.theme.cardContainer
import com.github.avbox.osc.ui.theme.continuousCapsule
import com.github.avbox.osc.data.settings.SearchSettingsStore
import com.github.avbox.osc.data.settings.UiSettingsStore
import com.github.avbox.osc.util.HistoryHelper
import com.github.avbox.shared.ui.resources.Res
import com.github.avbox.shared.ui.resources.common_load_failed_network
import com.github.avbox.shared.ui.resources.common_off
import com.github.avbox.shared.ui.resources.common_retry
import com.github.avbox.shared.ui.resources.common_search
import com.github.avbox.shared.ui.resources.home_no_source
import com.github.avbox.shared.ui.resources.home_subscription_source
import com.github.avbox.shared.ui.resources.ic_arrow_down
import com.github.avbox.shared.ui.resources.ic_brand_mark
import com.github.avbox.shared.ui.resources.ic_tab_home
import com.github.avbox.shared.ui.resources.search_settings
import com.github.avbox.shared.ui.resources.settings_history_limit_value
import java.util.Properties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

internal val DesktopVersionName: String by lazy {
    val props = Properties()
    val loader = Thread.currentThread().contextClassLoader ?: ClassLoader.getSystemClassLoader()
    loader.getResourceAsStream("avbox-version.properties")?.use(props::load)
    props.getProperty("version")?.takeIf { it.isNotBlank() } ?: "dev"
}

@Composable
internal fun DesktopTabs(
    pagerState: PagerState,
    home: DesktopHomeController,
    library: DesktopLibraryController,
    configVersion: Int,
    onOpenSearch: (String?) -> Unit,
    onOpenTheme: () -> Unit,
    onOpenRouted: (String?, String?, String?, String?) -> Unit,
    onOpenCard: (Movie.Video) -> Unit,
    onLongPressCard: (Movie.Video) -> Unit,
    onOpenSourceSheet: () -> Unit,
    onOpenSearchSettings: () -> Unit,
    onOpenPreference: () -> Unit,
    onOpenPlaySettings: () -> Unit,
    onOpenLogs: () -> Unit,
    onOpenConfigManage: () -> Unit,
) {
    HorizontalPager(
        state = pagerState,
        modifier = Modifier.fillMaxSize(),
        beyondViewportPageCount = 3,
    ) { page ->
        when (DesktopTab.entries[page]) {
            DesktopTab.HOME -> DesktopHomePage(
                home = home,
                configVersion = configVersion,
                onOpenSearch = { onOpenSearch(null) },
                onOpenCard = onOpenCard,
                onLongPressCard = onLongPressCard,
                onOpenSourceSheet = onOpenSourceSheet,
                onOpenSearchSettings = onOpenSearchSettings,
            )

            DesktopTab.RECORDS -> DesktopRecordsPage(library = library, onOpenRouted = onOpenRouted)
            DesktopTab.FOLLOWING -> DesktopFollowingPage(library = library, onOpenRouted = onOpenRouted)

            DesktopTab.MINE -> DesktopSettingsPage(
                onOpenTheme = onOpenTheme,
                onOpenPreference = onOpenPreference,
                onOpenPlaySettings = onOpenPlaySettings,
                onOpenLogs = onOpenLogs,
                onOpenConfigManage = onOpenConfigManage,
            )
        }
    }
}

@Composable
internal fun DesktopRecordsPage(library: DesktopLibraryController, onOpenRouted: (String?, String?, String?, String?) -> Unit) {
    val uiSettings by UiSettingsStore.state.collectAsState()
    Box(
        Modifier
            .fillMaxSize()
            .testTag(DesktopTags.RECORDS_CONTENT),
    ) {
        RecordsPage(
            state = RecordsUiState(
                historyItems = library.historyItems,
                historyIncognito = library.historyIncognito,
                historyLoading = library.historyLoading,
                episodeTotals = library.episodeTotals,
                playedPercents = library.playedPercents,
                historyPlacementAnim = library.historyPlacementAnim,
                historyEdit = library.historyEdit,
                historySelected = library.historySelected,
                collectItems = library.collectItems,
                collectLoading = library.collectLoading,
                collectPlacementAnim = library.collectPlacementAnim,
                collectColumns = uiSettings.collectColumns,
                collectEdit = library.collectEdit,
                collectSelected = library.collectSelected,
            ),
            actions = RecordsUiActions(
                exitEdit = {
                    library.exitHistoryEdit()
                    library.exitCollectEdit()
                },
                enterHistoryEdit = { library.enterHistoryEdit() },
                enterCollectEdit = { library.enterCollectEdit() },
                toggleHistorySelected = { library.toggleHistorySelected(it) },
                toggleCollectSelected = { library.toggleCollectSelected(it) },
                pruneHistorySelection = { library.pruneHistorySelection(it) },
                pruneCollectSelection = { library.pruneCollectSelection(it) },
                deleteHistoryItems = { library.deleteHistoryItems(it) },
                deleteCollectItems = { library.deleteCollectItems(it) },
                clearHistory = { library.clearHistory() },
                clearCollect = { library.clearCollect() },
                openHistoryItem = { item -> onOpenRouted(null, item.id, item.sourceKey, item.name) },
                openCollectItem = { item -> onOpenRouted(item.cid, item.vodId, item.sourceKey, item.name) },
            ),
        )
    }
}

@Composable
internal fun DesktopFollowingPage(library: DesktopLibraryController, onOpenRouted: (String?, String?, String?, String?) -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .testTag(DesktopTags.FOLLOWING_CONTENT),
    ) {
        FollowingPage(
            items = library.followItems,
            loading = library.followLoading,
            today = library.followToday,
            selectedDay = library.followSelectedDay,
            editMode = library.followEdit,
            selected = library.followSelected,
            episodeTotals = library.episodeTotals,
            playedPercents = library.playedPercents,
            onSelectDay = { library.selectFollowDay(it) },
            onEnterEdit = { library.enterFollowEdit(it) },
            onExitEdit = { library.exitFollowEdit() },
            onToggleSelected = { library.toggleFollowSelected(it) },
            onPruneSelection = { library.pruneFollowSelection(it) },
            onSetWatched = { id, watched -> library.setFollowWatched(id, watched) },
            onDeleteSelected = { library.deleteFollowSelected() },
            onDeleteItem = { library.deleteFollowItem(it) },
            onClearAll = { library.clearFollows() },
            onOpenItem = { follow -> onOpenRouted(follow.cid, follow.vodId, follow.sourceKey, follow.name) },
        )
    }
}

@Composable
internal fun DesktopSettingsPage(
    onOpenTheme: () -> Unit,
    onOpenPreference: () -> Unit,
    onOpenPlaySettings: () -> Unit,
    onOpenLogs: () -> Unit,
    onOpenConfigManage: () -> Unit,
) {
    val offLabel = stringResource(Res.string.common_off)
    val searchConfig by SearchSettingsStore.state.collectAsState()
    val uiConfig by UiSettingsStore.state.collectAsState()
    val scope = rememberCoroutineScope()
    val historyLimitOptions = listOf(0, 1, 2).map {
        stringResource(Res.string.settings_history_limit_value, HistoryHelper.getHisNum(it))
    }
    val historyIndex = searchConfig.historyNumIndex.coerceIn(0, historyLimitOptions.lastIndex)
    val dohNames = DohOptions.provider()
    val dohOptions = remember(dohNames, offLabel) {
        if (dohNames.isEmpty()) listOf(offLabel) else dohNames.mapIndexed { index, name -> if (index == 0) offLabel else name }
    }
    var cacheSizeText by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        cacheSizeText = withContext(Dispatchers.IO) { DesktopCacheCleaner.format(DesktopCacheCleaner.size()) }
    }
    Box(
        Modifier
            .fillMaxSize()
            .testTag(DesktopTags.MINE_CONTENT),
    ) {
        SettingsPage(
            ui = SettingsPageUi(
                versionName = DesktopVersionName,
                appIcon = painterResource(Res.drawable.ic_brand_mark),
                cacheSizeText = cacheSizeText,
                historyLimitLabel = historyLimitOptions[historyIndex],
                historyLimitOptions = historyLimitOptions,
                historyNumIndex = historyIndex,
                dohOptions = dohOptions,
                dohIndex = uiConfig.dohIndex.coerceIn(0, dohOptions.lastIndex),
            ),
            actions = SettingsPageActions(
                openConfigManage = onOpenConfigManage,
                openTheme = onOpenTheme,
                openPlaySettings = onOpenPlaySettings,
                openPreference = onOpenPreference,
                openLogs = onOpenLogs,
                openGithub = { DesktopBrowser.open(SettingsLinks.GITHUB_REPO) },
                setDefaultLoadLive = {},
                setHistoryLimit = { index ->
                    SearchSettingsStore.setHistoryNumIndex(index)
                    UiEvents.post(UiChange.HistoryChanged)
                },
                setDohIndex = { index ->
                    UiSettingsStore.setDohIndex(index)
                    HttpClients.reloadDoh()
                },
                clearCache = { onCleared ->
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            DesktopCacheCleaner.clear()
                            TmdbPoster.clearCachedPosters()
                        }
                        cacheSizeText = withContext(Dispatchers.IO) { DesktopCacheCleaner.format(DesktopCacheCleaner.size()) }
                        onCleared()
                    }
                },
            ),
            showLive = false,
        )
    }
}

@Composable
internal fun DesktopHomePage(
    home: DesktopHomeController,
    configVersion: Int,
    onOpenSearch: () -> Unit,
    onOpenCard: (Movie.Video) -> Unit,
    onLongPressCard: (Movie.Video) -> Unit,
    onOpenSourceSheet: () -> Unit,
    onOpenSearchSettings: () -> Unit,
) {
    AppTopBarScaffold(
        collapseEnabled = false,
        titleContent = {
            SubscriptionCapsule(
                label = currentSourceName(configVersion),
                onClick = onOpenSourceSheet,
            )
        },
        actions = {
            Row(
                modifier = Modifier
                    .height(40.dp)
                    .glassTopBarSurface(continuousCapsule(), MaterialTheme.colorScheme.surfaceBright),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clickable(onClick = onOpenSearchSettings)
                        .testTag(DesktopTags.SEARCH_SETTINGS_ACTION),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = stringResource(Res.string.search_settings),
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clickable(onClick = onOpenSearch)
                        .testTag(DesktopTags.SEARCH_ACTION),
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
        Box(
            Modifier
                .fillMaxSize()
                .testTag(DesktopTags.HOME_CONTENT),
        ) {
            if (home.refreshing) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .testTag(DesktopTags.HOME_REFRESHING),
                    contentAlignment = Alignment.Center,
                ) {
                    PlatformLoadingIndicator(Modifier.size(64.dp))
                }
            } else if (home.sorts.isEmpty()) {
                val unsupported = remember(configVersion) {
                    DesktopSourceSupport.unsupportedDetail(DesktopConfigStore.current().homeSourceBean())
                }
                if (unsupported != null) {
                    UnsupportedHomeState(
                        sourceName = currentSourceName(configVersion),
                        reason = unsupported,
                        onOpenSourceSheet = onOpenSourceSheet,
                    )
                } else {
                    val state = when {
                        home.sortLoading -> LoadState.Loading
                        home.sortLoadFailed -> LoadState.Error()
                        else -> LoadState.Empty
                    }
                    LoadStateBox(
                        state = state,
                        emptyText = stringResource(Res.string.home_no_source),
                        errorText = stringResource(Res.string.common_load_failed_network),
                        retryText = stringResource(Res.string.common_retry),
                        onRetry = home::retrySort,
                        emptyAction = if (state == LoadState.Empty) {
                            {
                                TextButton(
                                    onClick = onOpenSourceSheet,
                                    modifier = Modifier.testTag(DesktopTags.HOME_EMPTY_ACTION),
                                ) {
                                    Text(stringResource(Res.string.home_subscription_source))
                                }
                            }
                        } else {
                            null
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            } else {
                ProvideTmdbPosterLookup(home) {
                    HomeGridLayout(
                        sorts = home.sorts,
                        partitions = remember(home.partitions) { home.partitions.values.toList() },
                        activeSortId = home.activeSortId,
                        sortLoadFailed = home.sortLoadFailed,
                        sourceKey = home.sourceKey,
                        topPadding = topPad,
                        contentPadding = PaddingValues(0.dp),
                        onCardClick = onOpenCard,
                        onCardLongClick = onLongPressCard,
                        onSelectSort = home::selectSort,
                        onApplyFilter = home::applyFilter,
                        onRetrySort = home::retrySort,
                        onRetryPartition = home::retryPartition,
                        onLoadMore = home::loadMore,
                        pullRefreshing = home.refreshing,
                        onPullRefresh = home::refresh,
                        gridStates = home.gridStates,
                    )
                }
            }
        }
    }
}

@Composable
private fun UnsupportedHomeState(
    sourceName: String,
    reason: String,
    onOpenSourceSheet: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = sourceName,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = reason,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = onOpenSourceSheet,
            modifier = Modifier.testTag(DesktopTags.HOME_EMPTY_ACTION),
        ) {
            Text(stringResource(Res.string.home_subscription_source))
        }
    }
}

@Composable
private fun SubscriptionCapsule(label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .widthIn(max = 320.dp)
            .heightIn(min = 40.dp)
            .glassTopBarSurface(continuousCapsule(), MaterialTheme.colorScheme.cardContainer)
            .clickable(onClick = onClick)
            .testTag(DesktopTags.SOURCE_SWITCH)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(Res.drawable.ic_tab_home),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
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

@Composable
internal fun currentSourceName(configVersion: Int): String {
    val config = remember(configVersion) { DesktopConfigStore.current() }
    val name = config.homeSourceBean()?.name.orEmpty()
    return name.ifEmpty { stringResource(Res.string.home_subscription_source) }
}
