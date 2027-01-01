package com.github.avbox.desktop

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.PermanentDrawerSheet
import androidx.compose.material3.PermanentNavigationDrawer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.github.avbox.osc.bean.Movie
import com.github.avbox.osc.data.AppGraph
import com.github.avbox.osc.data.CurrentSubscription
import com.github.avbox.osc.sourcedata.SourceQueries
import com.github.avbox.osc.ui.components.LocalSheetHost
import com.github.avbox.osc.ui.components.LocalSheetSlideFromEnd
import com.github.avbox.osc.ui.components.motionSpatialSpec
import com.github.avbox.osc.ui.components.SettingsCard
import com.github.avbox.osc.ui.components.SettingsGroup
import com.github.avbox.osc.ui.components.SettingsIconBadge
import com.github.avbox.osc.ui.components.settingsCardPosition
import com.github.avbox.osc.ui.components.SheetHostState
import com.github.avbox.osc.ui.components.VodCardMenu
import com.github.avbox.osc.ui.components.rememberVodCardMenuState
import com.github.avbox.osc.ui.components.toVodInfo
import com.github.avbox.osc.ui.page.AppDisplayName
import com.github.avbox.osc.ui.platform.LocalPlatformBackDispatcher
import com.github.avbox.osc.ui.platform.PlatformToast
import com.github.avbox.osc.ui.theme.AVBoxTheme
import com.github.avbox.shared.ui.resources.Res
import com.github.avbox.shared.ui.resources.ic_brand_mark
import com.github.avbox.shared.ui.resources.detail_switching_source
import com.github.avbox.shared.ui.resources.toast_added_to_collect
import com.github.avbox.shared.ui.resources.toast_folder_data_missing
import com.github.avbox.shared.ui.resources.toast_removed_from_collect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.KeyEventDispatcher
import java.awt.KeyboardFocusManager
import java.awt.event.KeyEvent
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

private const val TipDurationMs = 2600L

internal val NavDrawerWidth = 256.dp

private val DesktopNavGroups: List<List<DesktopNavItem>> = listOf(
    listOf(DesktopNavItem.HOME, DesktopNavItem.RECORDS, DesktopNavItem.FOLLOWING),
    listOf(
        DesktopNavItem.CONFIG_MANAGE,
        DesktopNavItem.THEME_SETTINGS,
        DesktopNavItem.PLAY_SETTINGS,
        DesktopNavItem.PREFERENCE,
    ),
    listOf(DesktopNavItem.LOGS, DesktopNavItem.OTHER),
)

@Composable
private fun DesktopNavBrand() {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.surfaceBright),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(Res.drawable.ic_brand_mark),
                contentDescription = null,
                tint = Color.Unspecified,
                modifier = Modifier.requiredSize(110.dp),
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = AppDisplayName,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = "v$DesktopVersionName",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private const val TipPollMs = 200L

private const val AutoRefreshDelayMs = 4_000L

private const val AutoRefreshRetryDelayMs = 15_000L

private const val AutoRefreshMaxRetries = 3

private const val WebReopenGuardMs = 2_500L

private class WebReopenGuard {
    var url: String = ""
    var at: Long = 0L
}

@Composable
fun DesktopApp(
    sheetHost: SheetHostState = remember { SheetHostState() },
    onImmersiveTitleBarChange: (Boolean) -> Unit = {},
    onTitleBarLightContentChange: (Boolean?) -> Unit = {},
    onRestart: () -> Unit = {},
) {
    val sheetBackDispatcher = LocalPlatformBackDispatcher.current
    CompositionLocalProvider(LocalSheetSlideFromEnd provides true, LocalSheetHost provides sheetHost) {
        AVBoxTheme {
            val navigator = remember { DesktopNavigator(DesktopRoute.Home) }
            val current = navigator.current
            val overlayParallax by animateFloatAsState(
                targetValue = if (current.isOverlay) 1f else 0f,
                animationSpec = motionSpatialSpec(),
                label = "desktopOverlayParallax",
            )
            SideEffect {
                val detail = current is DesktopRoute.Detail
                onImmersiveTitleBarChange(detail)
                if (!detail) onTitleBarLightContentChange(null)
            }
            val scope = rememberCoroutineScope()
            val queries = remember { SourceQueries.create() }
            val home = remember(queries) { DesktopHomeController(queries, scope) }
            val library = remember(scope) { DesktopLibraryController(scope) }
            val search = remember(queries, scope) { DesktopSearchController(queries, scope) }
            val folder = remember(queries, scope) { DesktopFolderController(queries, scope) }
            val controllers = remember(queries, home, library, search, folder) {
                DesktopAppControllers(queries, home, library, search, folder)
            }
            var tipMessage by remember { mutableStateOf<String?>(null) }
            var showSourceSheet by remember { mutableStateOf(false) }
            var showSearchSettings by remember { mutableStateOf(false) }
            var configVersion by remember { mutableStateOf(0) }
            var webRequest by remember { mutableStateOf<DesktopWebRequest?>(null) }
            val folderMissing = stringResource(Res.string.toast_folder_data_missing)
            val switchingSourceText = stringResource(Res.string.detail_switching_source)
            val cardMenu = rememberDesktopCardMenu(scope) { tipMessage = it }
            val dispatchCard: (Movie.Video) -> Unit = { video ->
                dispatchDesktopCard(
                    video = video,
                    queries = queries,
                    navigator = navigator,
                    search = search,
                    folderMissingText = folderMissing,
                    onTip = { tipMessage = it },
                )
            }
            val openedWeb = remember { mutableSetOf<String>() }
            val webGuard = remember { WebReopenGuard() }
            val closeWeb: () -> Unit = {
                webGuard.url = webRequest?.url.orEmpty()
                webGuard.at = System.currentTimeMillis()
                webRequest = null
            }
            val openWeb: (DesktopWebRequest, Boolean) -> Unit = { request, auto ->
                DesktopCrashLog.note("web open request auto=" + auto + " url=" + request.url.takeLast(56))
                val guarded = auto && request.url == webGuard.url &&
                    System.currentTimeMillis() - webGuard.at < WebReopenGuardMs
                if (guarded) {
                    DesktopCrashLog.note("web reopen suppressed url=" + request.url.takeLast(56))
                } else if (auto && !openedWeb.add(request.url)) {
                    DesktopCrashLog.note("web auto open skipped url=" + request.url.takeLast(56))
                } else {
                    openedWeb.add(request.url)
                    if (webRequest?.url != request.url) webRequest = request
                }
            }
            val pop: () -> Unit = {
                if (webRequest != null) {
                    closeWeb()
                } else {
                    when (val leaving = navigator.current) {
                        is DesktopRoute.Search -> search.reset()

                        is DesktopRoute.Detail -> {
                            DesktopCrashLog.trace("detail back stop player")
                            DesktopPlayer.stop()
                        }

                        else -> Unit
                    }
                    navigator.pop()
                }
            }
            var selectedNav by remember { mutableStateOf(DesktopNavItem.HOME) }
            var navSwitchTick by remember { mutableStateOf(0) }
            val selectNav: (DesktopNavItem) -> Unit = { item ->
                navSwitchTick++
                if (webRequest != null) closeWeb()
                while (navigator.current !is DesktopRoute.Home) {
                    pop()
                }
                selectedNav = item
            }
            val openRouted: (String?, String?, String?, String?) -> Unit = { cid, vodId, sourceKey, name ->
                openRoutedTarget(
                    cid = cid,
                    vodId = vodId,
                    sourceKey = sourceKey,
                    name = name,
                    scope = scope,
                    navigator = navigator,
                    home = home,
                    library = library,
                    switchingText = switchingSourceText,
                    onTip = { tipMessage = it },
                    onConfigChanged = { configVersion++ },
                )
            }
            val actions = DesktopAppActions(
                openSearch = { query -> navigator.push(DesktopRoute.Search(query)) },
                openTheme = { selectNav(DesktopNavItem.THEME_SETTINGS) },
                openRouted = openRouted,
                openCard = dispatchCard,
                longPressCard = cardMenu::show,
                openSourceSheet = { showSourceSheet = true },
                openSearchSettings = { showSearchSettings = true },
                openPreference = { selectNav(DesktopNavItem.PREFERENCE) },
                openPlaySettings = { selectNav(DesktopNavItem.PLAY_SETTINGS) },
                openConfigManage = { selectNav(DesktopNavItem.CONFIG_MANAGE) },
                openLogs = { selectNav(DesktopNavItem.LOGS) },
                pop = pop,
                configChanged = {
                    configVersion++
                    scope.launch {
                        withContext(Dispatchers.IO) { DesktopRuntime.refreshConfig() }
                        home.start(null)
                        library.refreshSourceNames()
                    }
                },
            )
            val lastAction = remember { java.util.concurrent.atomic.AtomicReference<Any?>() }
            LaunchedEffect(queries) {
                queries.actionResult.flow.collect { json ->
                    val msg = json?.optString("msg").orEmpty()
                    if (msg.isNotEmpty()) tipMessage = msg
                    if (json != null && lastAction.getAndSet(json) === json) {
                        DesktopCrashLog.note("web action replay skipped")
                        return@collect
                    }
                    val request = readNodeWeb(json) ?: return@collect
                    openWeb(request, false)
                }
            }
            LaunchedEffect(Unit) {
                DesktopRuntime.pendingWeb.collect { request ->
                    if (request == null) return@collect
                    DesktopRuntime.consumePendingWeb()
                    openWeb(request, true)
                }
            }
            LaunchedEffect(Unit) {
                while (true) {
                    PlatformToast.drain().lastOrNull()?.let { tipMessage = it }
                    delay(TipPollMs)
                }
            }
            tipMessage?.let { message ->
                LaunchedEffect(message) {
                    delay(TipDurationMs)
                    if (tipMessage == message) tipMessage = null
                }
            }
            LaunchedEffect(home) { home.start(null) }
            LaunchedEffect(Unit) {
                delay(AutoRefreshDelayMs)
                var retries = 0
                while (true) {
                    val result = withContext(Dispatchers.IO) { DesktopRuntime.autoRefreshSubscribe() }
                    when (result) {
                        DesktopRuntime.AutoRefreshResult.Changed -> {
                            configVersion++
                            withContext(Dispatchers.IO) { DesktopRuntime.refreshConfig() }
                            if (navigator.current is DesktopRoute.Home) home.start(null)
                            return@LaunchedEffect
                        }
                        DesktopRuntime.AutoRefreshResult.Unchanged -> return@LaunchedEffect
                        DesktopRuntime.AutoRefreshResult.Busy -> delay(AutoRefreshRetryDelayMs)
                        DesktopRuntime.AutoRefreshResult.Failed -> {
                            retries++
                            if (retries > AutoRefreshMaxRetries) return@LaunchedEffect
                            delay(AutoRefreshRetryDelayMs)
                        }
                    }
                }
            }
            LaunchedEffect(library) { library.start() }
            LaunchedEffect(queries) { DesktopPlayer.install(queries) }
            DisposableEffect(Unit) {
                val router = DesktopKeyDispatcher(
                    isSubtitlePanelOpen = { DesktopPlayer.isSubtitlePanelOpen() },
                    closeSubtitlePanel = { DesktopPlayer.closeSubtitlePanel() },
                    isFullscreen = { DesktopPlayer.isFullscreen() },
                    onFullscreenEscape = {
                        if (!DesktopPlayer.dismissPlayerOverlay()) {
                            DesktopCrashLog.trace("app esc exit pip fullscreen")
                            DesktopPlayer.exitFullscreen()
                        }
                    },
                    onFullscreenTogglePause = { DesktopPlayer.togglePause() },
                    onFullscreenSeek = { DesktopPlayer.seekBy(it) },
                    onEscape = {
                        val request = sheetHost.request
                        when {
                            request != null -> {
                                DesktopCrashLog.trace("app esc dismiss sheet")
                                if (sheetBackDispatcher?.dispatch() != true) {
                                    request.onDismissRequest()
                                }
                                true
                            }

                            webRequest != null -> {
                                DesktopCrashLog.trace("app esc close web")
                                closeWeb()
                                true
                            }

                            sheetBackDispatcher?.dispatch() == true -> {
                                DesktopCrashLog.trace("app esc back dispatcher")
                                true
                            }

                            navigator.depth > 1 -> {
                                DesktopCrashLog.trace("app esc pop route size=" + navigator.depth)
                                pop()
                                true
                            }

                            else -> false
                        }
                    },
                )
                router.install()
                onDispose { router.dispose() }
            }
            Box(
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surfaceContainer),
            ) {
                PermanentNavigationDrawer(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = TitleBarHeight),
                    drawerContent = {
                        PermanentDrawerSheet(
                            modifier = Modifier
                                .width(NavDrawerWidth)
                                .testTag(DesktopTags.NAV_BAR),
                            drawerShape = RectangleShape,
                            drawerContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                            drawerContentColor = MaterialTheme.colorScheme.onSurface,
                            drawerTonalElevation = 0.dp,
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .verticalScroll(rememberScrollState())
                                    .padding(horizontal = 12.dp, vertical = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp),
                            ) {
                                DesktopNavBrand()
                                DesktopNavGroups.forEach { group ->
                                    SettingsGroup(title = null) {
                                        group.forEachIndexed { index, item ->
                                            val selected = selectedNav == item
                                            SettingsCard(
                                                position = settingsCardPosition(index, group.size),
                                                color = if (selected) {
                                                    MaterialTheme.colorScheme.secondaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.surfaceBright
                                                },
                                            ) {
                                                val label = stringResource(item.labelRes)
                                                NavigationDrawerItem(
                                                    label = { Text(label) },
                                                    icon = {
                                                        SettingsIconBadge(item.icon)
                                                    },
                                                    selected = selected,
                                                    onClick = { selectNav(item) },
                                                    shape = RectangleShape,
                                                    colors = NavigationDrawerItemDefaults.colors(
                                                        selectedContainerColor = Color.Transparent,
                                                        unselectedContainerColor = Color.Transparent,
                                                    ),
                                                    modifier = Modifier
                                                        .testTag(DesktopTags.NAV_ITEM_PREFIX + item.name),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    },
                ) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                translationX = -size.width * 0.25f * overlayParallax
                            }
                            .background(MaterialTheme.colorScheme.surfaceContainer),
                    ) {
                        DesktopRouteHost(
                            navigator = navigator,
                            controllers = controllers,
                            actions = actions,
                            configVersion = configVersion,
                            selectedNav = selectedNav,
                            navSwitchTick = navSwitchTick,
                            onRestart = onRestart,
                        )
                    }
                }
                DesktopRouteOverlay(
                    navigator = navigator,
                    controllers = controllers,
                    actions = actions,
                    onTitleBarLightContentChange = onTitleBarLightContentChange,
                    navSwitchTick = navSwitchTick,
                )
                val openWebRequest = webRequest
                if (openWebRequest != null) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .padding(start = NavDrawerWidth, top = TitleBarHeight),
                    ) {
                        DesktopWebPage(
                            request = openWebRequest,
                            onClose = {
                                DesktopCrashLog.note("web close by page")
                                closeWeb()
                            },
                        )
                    }
                }
                VodCardMenu(
                    state = cardMenu,
                    onSearchSimilar = { title ->
                        search.reset()
                        navigator.push(DesktopRoute.Search(title))
                    },
                )
                tipMessage?.let { message ->
                    DesktopTip(
                        message = message,
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }
                if (showSourceSheet) {
                    DesktopSourceSheet(
                        configVersion = configVersion,
                        onDismiss = { showSourceSheet = false },
                        onSelect = { bean ->
                            showSourceSheet = false
                            DesktopConfigStore.selectHome(bean.key)
                            configVersion++
                            home.selectHomeSource(bean.key)
                            DesktopRuntime.preloadHome()
                        },
                        onSwitchSubscribe = { url ->
                            showSourceSheet = false
                            scope.launch {
                                tipMessage = switchingSourceText
                                val switched = withContext(Dispatchers.IO) {
                                    DesktopConfigStore.switchSubscribe(url)?.also {
                                        DesktopRuntime.refreshConfig()
                                    }
                                }
                                if (switched == null) {
                                    tipMessage = null
                                    showSourceSheet = true
                                    return@launch
                                }
                                configVersion++
                                home.selectHomeSource(null)
                                library.refreshSourceNames()
                            }
                        },
                        onOpenConfigManage = {
                            showSourceSheet = false
                            selectNav(DesktopNavItem.CONFIG_MANAGE)
                        },
                    )
                }
                if (showSearchSettings) {
                    DesktopSearchSettingsSheet(
                        configVersion = configVersion,
                        onDismiss = { showSearchSettings = false },
                    )
                }
            }
        }
    }
}
