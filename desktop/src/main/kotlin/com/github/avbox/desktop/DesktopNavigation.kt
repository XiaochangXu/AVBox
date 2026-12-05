package com.github.avbox.desktop

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import com.github.avbox.osc.bean.Movie
import com.github.avbox.osc.sourcedata.SourceQueries
import com.github.avbox.osc.ui.components.motionSpatialSpec

import com.github.avbox.shared.ui.resources.Res
import com.github.avbox.shared.ui.resources.ic_tab_following
import com.github.avbox.shared.ui.resources.ic_tab_home
import com.github.avbox.shared.ui.resources.ic_tab_mine
import com.github.avbox.shared.ui.resources.ic_tab_records
import com.github.avbox.shared.ui.resources.tab_following
import com.github.avbox.shared.ui.resources.tab_home
import com.github.avbox.shared.ui.resources.tab_mine
import com.github.avbox.shared.ui.resources.tab_records
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource

internal const val RouteTransitionMs = 260

internal enum class DesktopTab(val labelRes: StringResource, val icon: DrawableResource) {
    HOME(Res.string.tab_home, Res.drawable.ic_tab_home),
    RECORDS(Res.string.tab_records, Res.drawable.ic_tab_records),
    FOLLOWING(Res.string.tab_following, Res.drawable.ic_tab_following),
    MINE(Res.string.tab_mine, Res.drawable.ic_tab_mine),
}

internal sealed interface DesktopRoute {
    data object Home : DesktopRoute
    data class Search(val initialQuery: String? = null) : DesktopRoute
    data object ThemeSettings : DesktopRoute
    data object ConfigManage : DesktopRoute
    data class SearchAll(val sourceKey: String, val sourceName: String) : DesktopRoute
    data class Detail(val vodId: String, val sourceKey: String?) : DesktopRoute
    data class Folder(val folderId: String, val title: String, val sourceKey: String?) : DesktopRoute

    data object Preference : DesktopRoute

    data object PlaySettings : DesktopRoute

    data object Logs : DesktopRoute
}

internal data class NavEntry(val id: Long, val route: DesktopRoute)

private fun routeStateKey(id: Long): String = "route_entry_$id"

internal object DesktopRouteTransition {

    var running by mutableStateOf(false)
}

internal object DesktopTags {
    const val HOME_CONTENT = "desktop_home_content"
    const val HOME_REFRESHING = "desktop_home_refreshing"
    const val RECORDS_CONTENT = "desktop_records_content"
    const val FOLLOWING_CONTENT = "desktop_following_content"
    const val MINE_CONTENT = "desktop_mine_content"
    const val SEARCH_ACTION = "desktop_search_action"
    const val SEARCH_PAGE = "desktop_search_page"
    const val THEME_SETTINGS = "desktop_theme_settings"
    const val DETAIL_CONTENT = "desktop_detail_content"
    const val NAV_BAR = "desktop_nav_bar"
    const val SOURCE_SWITCH = "desktop_source_switch"
    const val SOURCE_SHEET = "desktop_source_sheet"
    const val SOURCE_SHEET_HINT = "desktop_source_sheet_hint"
    const val HOME_EMPTY_ACTION = "desktop_home_empty_action"
    const val CONFIG_PAGE = "desktop_config_page"
    const val SEARCH_SETTINGS_ACTION = "desktop_search_settings_action"
    const val SEARCH_SETTINGS_SHEET = "desktop_search_settings_sheet"
    const val SEARCH_ALL = "desktop_search_all"
    const val FOLDER_CONTENT = "desktop_folder_content"
    const val TIP_LAYER = "desktop_tip_layer"
    const val LOG_CONTENT = "desktop_log_content"
    const val LOG_CLEAR = "desktop_log_clear"
}

internal class DesktopNavigator(initial: DesktopRoute) {

    private val routes = mutableStateListOf(NavEntry(0L, initial))

    private var nextEntryId = 1L

    private var forwardState by mutableStateOf(true)

    val forward: Boolean get() = forwardState

    val current: DesktopRoute get() = routes.last().route

    val currentEntry: NavEntry get() = routes.last()

    val depth: Int get() = routes.size

    val entryIds: Set<Long> get() = routes.map { it.id }.toSet()

    fun push(route: DesktopRoute) {
        forwardState = true
        routes.add(NavEntry(nextEntryId++, route))
    }

    fun pop(): DesktopRoute? {
        if (routes.size <= 1) return null
        forwardState = false
        return routes.removeAt(routes.lastIndex).route
    }
}

internal class DesktopAppControllers(
    val queries: SourceQueries,
    val home: DesktopHomeController,
    val library: DesktopLibraryController,
    val search: DesktopSearchController,
    val folder: DesktopFolderController,
)

internal class DesktopAppActions(
    val openSearch: (String?) -> Unit,
    val openTheme: () -> Unit,
    val openRouted: (String?, String?, String?, String?) -> Unit,
    val openCard: (Movie.Video) -> Unit,
    val longPressCard: (Movie.Video) -> Unit,
    val openSourceSheet: () -> Unit,
    val openSearchSettings: () -> Unit,
    val openPreference: () -> Unit,
    val openPlaySettings: () -> Unit,
    val openConfigManage: () -> Unit,
    val openLogs: () -> Unit,
    val pop: () -> Unit,
    val configChanged: () -> Unit,
)

@Composable
internal fun DesktopRouteHost(
    navigator: DesktopNavigator,
    controllers: DesktopAppControllers,
    actions: DesktopAppActions,
    pagerState: PagerState,
    configVersion: Int,
    navReserve: Dp,
    webRequest: DesktopWebRequest?,
    contentBackdrop: (Boolean) -> Modifier = { Modifier },
    onCloseWeb: () -> Unit,
    onTitleBarLightContentChange: (Boolean?) -> Unit = {},
    navBar: @Composable BoxScope.() -> Unit = {},
) {
    val current = navigator.current
    val currentEntry = navigator.currentEntry
    val routeStateHolder = rememberSaveableStateHolder()
    LaunchedEffect(navigator) {
        var previous = emptySet<Long>()
        snapshotFlow { navigator.entryIds }.collect { ids ->
            val removed = previous - ids
            previous = ids
            if (removed.isEmpty()) return@collect
            launch {
                delay(RouteTransitionMs * 2L + 600L)
                val live = navigator.entryIds
                (removed - live).forEach { routeStateHolder.removeState(routeStateKey(it)) }
            }
        }
    }
    val routeSpec = motionSpatialSpec<IntOffset>()
    Box(Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = currentEntry,
            transitionSpec = {
                if (navigator.forward) {
                    slideInHorizontally(routeSpec) { it } togetherWith
                        slideOutHorizontally(routeSpec) { -it / 4 }
                } else {
                    slideInHorizontally(routeSpec) { -it / 4 } togetherWith
                        slideOutHorizontally(routeSpec) { it }
                }
            },
            label = "desktopRoute",
        ) { entry ->
            val route = entry.route
            LaunchedEffect(Unit) {
                try {
                    snapshotFlow { transition.isRunning }.collect { DesktopRouteTransition.running = it }
                } finally {
                    DesktopRouteTransition.running = false
                }
            }
            routeStateHolder.SaveableStateProvider(routeStateKey(entry.id)) {
                Box(Modifier.fillMaxSize()) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .then(if (route is DesktopRoute.Detail) Modifier else Modifier.padding(top = TitleBarHeight))
                            .then(contentBackdrop(navigator.currentEntry.id == entry.id)),
                    ) {
                        when (route) {
                            DesktopRoute.Home -> Box(
                                Modifier
                                    .fillMaxSize()
                                    .padding(start = navReserve),
                            ) {
                                DesktopTabs(
                                    pagerState = pagerState,
                                    home = controllers.home,
                                    library = controllers.library,
                                    configVersion = configVersion,
                                    onOpenSearch = actions.openSearch,
                                    onOpenTheme = actions.openTheme,
                                    onOpenRouted = actions.openRouted,
                                    onOpenCard = actions.openCard,
                                    onLongPressCard = actions.longPressCard,
                                    onOpenSourceSheet = actions.openSourceSheet,
                                    onOpenSearchSettings = actions.openSearchSettings,
                                    onOpenPreference = actions.openPreference,
                                    onOpenPlaySettings = actions.openPlaySettings,
                                    onOpenLogs = actions.openLogs,
                                    onOpenConfigManage = actions.openConfigManage,
                                )
                            }

                            is DesktopRoute.Search -> DesktopSearchPage(
                                search = controllers.search,
                                initialQuery = route.initialQuery,
                                onBack = actions.pop,
                                onOpenCard = actions.openCard,
                                onLongPressCard = actions.longPressCard,
                                onOpenAll = { key, name ->
                                    navigator.push(DesktopRoute.SearchAll(key, name))
                                },
                            )

                            is DesktopRoute.SearchAll -> DesktopSearchAllPage(
                                search = controllers.search,
                                sourceKey = route.sourceKey,
                                sourceName = route.sourceName,
                                onBack = actions.pop,
                                onOpenCard = actions.openCard,
                                onLongPressCard = actions.longPressCard,
                            )

                            is DesktopRoute.Folder -> DesktopFolderPage(
                                folder = controllers.folder,
                                folderId = route.folderId,
                                title = route.title,
                                sourceKey = route.sourceKey,
                                onBack = actions.pop,
                                onOpenCard = actions.openCard,
                                onLongPressCard = actions.longPressCard,
                            )

                            DesktopRoute.ConfigManage -> DesktopConfigManagePage(
                                configVersion = configVersion,
                                onNavigateBack = actions.pop,
                                onConfigChanged = actions.configChanged,
                            )

                            DesktopRoute.ThemeSettings -> Box(
                                Modifier
                                    .fillMaxSize()
                                    .testTag(DesktopTags.THEME_SETTINGS),
                            ) {
                                DesktopThemeSettingsPage(onNavigateBack = actions.pop)
                            }

                            DesktopRoute.Preference -> DesktopPreferencePage(onBack = actions.pop)

                            DesktopRoute.PlaySettings -> DesktopPlaySettingsPage(onBack = actions.pop)

                            DesktopRoute.Logs -> DesktopLogPage(onBack = actions.pop)

                            is DesktopRoute.Detail -> DesktopDetailPage(
                                queries = controllers.queries,
                                vodId = route.vodId,
                                sourceKey = route.sourceKey,
                                onBack = actions.pop,
                                onTitleBarLightContentChange = onTitleBarLightContentChange,
                            )
                        }
                    }
                    if (route is DesktopRoute.Home) {
                        navBar()
                    }
                }
            }
        }
        if (webRequest != null) {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(top = TitleBarHeight),
            ) {
                DesktopWebPage(request = webRequest, onClose = onCloseWeb)
            }
        }
    }
}
