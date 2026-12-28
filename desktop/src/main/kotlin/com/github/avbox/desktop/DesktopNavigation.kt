package com.github.avbox.desktop

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import com.github.avbox.osc.bean.Movie
import com.github.avbox.osc.sourcedata.SourceQueries
import com.github.avbox.osc.ui.components.motionSpatialSpec

import com.github.avbox.shared.ui.resources.Res
import com.github.avbox.shared.ui.resources.ic_apps
import com.github.avbox.shared.ui.resources.ic_settings_api
import com.github.avbox.shared.ui.resources.ic_settings_play
import com.github.avbox.shared.ui.resources.ic_settings_preference
import com.github.avbox.shared.ui.resources.ic_settings_theme
import com.github.avbox.shared.ui.resources.ic_tab_following
import com.github.avbox.shared.ui.resources.ic_tab_home
import com.github.avbox.shared.ui.resources.ic_tab_log
import com.github.avbox.shared.ui.resources.ic_tab_records
import com.github.avbox.shared.ui.resources.nav_other
import com.github.avbox.shared.ui.resources.settings_config_manage
import com.github.avbox.shared.ui.resources.settings_logs_title
import com.github.avbox.shared.ui.resources.settings_play
import com.github.avbox.shared.ui.resources.settings_preference_title
import com.github.avbox.shared.ui.resources.settings_theme
import com.github.avbox.shared.ui.resources.tab_following
import com.github.avbox.shared.ui.resources.tab_home
import com.github.avbox.shared.ui.resources.tab_records
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource

internal const val RouteTransitionMs = 260

internal enum class DesktopNavItem(
    val labelRes: StringResource,
    val icon: DrawableResource,
) {
    HOME(Res.string.tab_home, Res.drawable.ic_tab_home),
    RECORDS(Res.string.tab_records, Res.drawable.ic_tab_records),
    FOLLOWING(Res.string.tab_following, Res.drawable.ic_tab_following),
    CONFIG_MANAGE(Res.string.settings_config_manage, Res.drawable.ic_settings_api),
    THEME_SETTINGS(Res.string.settings_theme, Res.drawable.ic_settings_theme),
    PLAY_SETTINGS(Res.string.settings_play, Res.drawable.ic_settings_play),
    PREFERENCE(Res.string.settings_preference_title, Res.drawable.ic_settings_preference),
    LOGS(Res.string.settings_logs_title, Res.drawable.ic_tab_log),
    OTHER(Res.string.nav_other, Res.drawable.ic_apps),
}

internal sealed interface DesktopRoute {
    data object Home : DesktopRoute
    data class Search(val initialQuery: String? = null) : DesktopRoute
    data class SearchAll(val sourceKey: String, val sourceName: String) : DesktopRoute
    data class Detail(val vodId: String, val sourceKey: String?) : DesktopRoute
    data class Folder(val folderId: String, val title: String, val sourceKey: String?) : DesktopRoute
}

internal data class NavEntry(val id: Long, val route: DesktopRoute)

internal val DesktopRoute.isOverlay: Boolean
    get() = when (this) {
        is DesktopRoute.Detail, is DesktopRoute.Search, is DesktopRoute.SearchAll -> true
        else -> false
    }

private fun routeStateKey(id: Long): String = "route_entry_$id"

internal object DesktopRouteTransition {

    var running by mutableStateOf(false)
}

internal object DesktopTags {
    const val HOME_CONTENT = "desktop_home_content"
    const val HOME_REFRESHING = "desktop_home_refreshing"
    const val RECORDS_CONTENT = "desktop_records_content"
    const val FOLLOWING_CONTENT = "desktop_following_content"
    const val OTHER_CONTENT = "desktop_other_content"
    const val SEARCH_ACTION = "desktop_search_action"
    const val SEARCH_PAGE = "desktop_search_page"
    const val THEME_SETTINGS = "desktop_theme_settings"
    const val DETAIL_CONTENT = "desktop_detail_content"
    const val NAV_BAR = "desktop_nav_bar"
    const val NAV_ITEM_PREFIX = "desktop_nav_item_"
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

    val contentEntry: NavEntry get() = routes.lastOrNull { !it.route.isOverlay } ?: routes.first()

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

private class SecondaryPaneTarget(val id: Long, val entry: NavEntry?, val instant: Boolean) {
    override fun equals(other: Any?): Boolean = other is SecondaryPaneTarget && other.id == id

    override fun hashCode(): Int = id.hashCode()
}

@Composable
private fun rememberInstantNavFlag(navSwitchTick: Int): Boolean {
    val lastTick = remember { intArrayOf(navSwitchTick) }
    val instant = navSwitchTick != lastTick[0]
    lastTick[0] = navSwitchTick
    return instant
}

@Composable
private fun rememberRouteStateHolder(navigator: DesktopNavigator): SaveableStateHolder {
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
    return routeStateHolder
}

@Composable
internal fun DesktopRouteHost(
    navigator: DesktopNavigator,
    controllers: DesktopAppControllers,
    actions: DesktopAppActions,
    configVersion: Int,
    selectedNav: DesktopNavItem = DesktopNavItem.HOME,
    navSwitchTick: Int = 0,
    onRestart: () -> Unit = {},
) {
    val currentEntry = navigator.contentEntry
    val routeStateHolder = rememberRouteStateHolder(navigator)
    val instant = rememberInstantNavFlag(navSwitchTick)
    val routeSpec = motionSpatialSpec<IntOffset>()
    Box(Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = SecondaryPaneTarget(currentEntry.id, currentEntry, instant),
            transitionSpec = {
                val transform = if (targetState.instant) {
                    EnterTransition.None togetherWith ExitTransition.None
                } else if (navigator.forward) {
                    slideInHorizontally(routeSpec) { it } togetherWith
                        slideOutHorizontally(routeSpec) { -it / 4 }
                } else {
                    slideInHorizontally(routeSpec) { -it / 4 } togetherWith
                        slideOutHorizontally(routeSpec) { it }
                }
                transform.using(null)
            },
            label = "desktopSecondaryPane",
        ) { paneTarget ->
            val entry = paneTarget.entry ?: currentEntry
            LaunchedEffect(Unit) {
                try {
                    snapshotFlow { transition.isRunning }.collect { DesktopRouteTransition.running = it }
                } finally {
                    DesktopRouteTransition.running = false
                }
            }
            routeStateHolder.SaveableStateProvider(routeStateKey(entry.id)) {
                Box(Modifier.fillMaxSize()) {
                    when (val route = entry.route) {
                        DesktopRoute.Home -> when (selectedNav) {
                            DesktopNavItem.HOME -> DesktopHomePage(
                                home = controllers.home,
                                configVersion = configVersion,
                                onOpenSearch = { actions.openSearch(null) },
                                onOpenCard = actions.openCard,
                                onLongPressCard = actions.longPressCard,
                                onOpenSourceSheet = actions.openSourceSheet,
                                onOpenSearchSettings = actions.openSearchSettings,
                            )

                            DesktopNavItem.RECORDS -> DesktopRecordsPage(
                                library = controllers.library,
                                onOpenRouted = actions.openRouted,
                            )

                            DesktopNavItem.FOLLOWING -> DesktopFollowingPage(
                                library = controllers.library,
                                onOpenRouted = actions.openRouted,
                            )

                            DesktopNavItem.CONFIG_MANAGE -> DesktopConfigManagePage(
                                configVersion = configVersion,
                                onConfigChanged = actions.configChanged,
                            )

                            DesktopNavItem.THEME_SETTINGS -> Box(
                                Modifier
                                    .fillMaxSize()
                                    .testTag(DesktopTags.THEME_SETTINGS),
                            ) {
                                DesktopThemeSettingsPage()
                            }

                            DesktopNavItem.PLAY_SETTINGS -> DesktopPlaySettingsPage()

                            DesktopNavItem.PREFERENCE -> DesktopPreferencePage(onRestart = onRestart)

                            DesktopNavItem.LOGS -> DesktopLogPage()

                            DesktopNavItem.OTHER -> DesktopOtherSettingsPage()
                        }

                        is DesktopRoute.Folder -> DesktopFolderPage(
                            folder = controllers.folder,
                            folderId = route.folderId,
                            title = route.title,
                            sourceKey = route.sourceKey,
                            onBack = actions.pop,
                            onOpenCard = actions.openCard,
                            onLongPressCard = actions.longPressCard,
                        )

                        is DesktopRoute.Detail,
                        is DesktopRoute.Search,
                        is DesktopRoute.SearchAll -> Unit
                    }
                }
            }
        }
    }
}

@Composable
internal fun DesktopRouteOverlay(
    navigator: DesktopNavigator,
    controllers: DesktopAppControllers,
    actions: DesktopAppActions,
    onTitleBarLightContentChange: (Boolean?) -> Unit = {},
    navSwitchTick: Int = 0,
) {
    val overlayEntry = navigator.currentEntry.takeIf { it.route.isOverlay }
    val routeStateHolder = rememberRouteStateHolder(navigator)
    val instant = rememberInstantNavFlag(navSwitchTick)
    val routeSpec = motionSpatialSpec<IntOffset>()
    AnimatedContent(
        targetState = SecondaryPaneTarget(overlayEntry?.id ?: -1L, overlayEntry, instant),
        transitionSpec = {
            val transform = if (targetState.instant) {
                EnterTransition.None togetherWith ExitTransition.None
            } else if (navigator.forward) {
                slideInHorizontally(routeSpec) { it } togetherWith
                    slideOutHorizontally(routeSpec) { -it / 4 }
            } else {
                slideInHorizontally(routeSpec) { -it / 4 } togetherWith
                    slideOutHorizontally(routeSpec) { it }
            }
            transform.using(null)
        },
        label = "desktopRouteOverlay",
    ) { paneTarget ->
        LaunchedEffect(Unit) {
            try {
                snapshotFlow { transition.isRunning }.collect { DesktopRouteTransition.running = it }
            } finally {
                DesktopRouteTransition.running = false
            }
        }
        val entry = paneTarget.entry
        val route = entry?.route
        if (entry != null && route != null) {
            routeStateHolder.SaveableStateProvider(routeStateKey(entry.id)) {
                when (route) {
                    is DesktopRoute.Detail -> Box(
                        Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.surface),
                    ) {
                        DesktopDetailPage(
                            queries = controllers.queries,
                            vodId = route.vodId,
                            sourceKey = route.sourceKey,
                            onBack = actions.pop,
                            onTitleBarLightContentChange = onTitleBarLightContentChange,
                        )
                    }

                    is DesktopRoute.Search -> Box(
                        Modifier
                            .fillMaxSize()
                            .padding(top = TitleBarHeight)
                            .background(MaterialTheme.colorScheme.surfaceContainer),
                    ) {
                        DesktopSearchPage(
                            search = controllers.search,
                            initialQuery = route.initialQuery,
                            onBack = actions.pop,
                            onOpenCard = actions.openCard,
                            onLongPressCard = actions.longPressCard,
                            onOpenAll = { key, name ->
                                navigator.push(DesktopRoute.SearchAll(key, name))
                            },
                        )
                    }

                    is DesktopRoute.SearchAll -> Box(
                        Modifier
                            .fillMaxSize()
                            .padding(top = TitleBarHeight)
                            .background(MaterialTheme.colorScheme.surfaceContainer),
                    ) {
                        DesktopSearchAllPage(
                            search = controllers.search,
                            sourceKey = route.sourceKey,
                            sourceName = route.sourceName,
                            onBack = actions.pop,
                            onOpenCard = actions.openCard,
                            onLongPressCard = actions.longPressCard,
                        )
                    }

                    else -> Unit
                }
            }
        }
    }
}
