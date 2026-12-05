package com.github.avbox.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.github.avbox.osc.bean.Movie
import com.github.avbox.osc.data.AppGraph
import com.github.avbox.osc.data.CurrentSubscription
import com.github.avbox.osc.sourcedata.SourceQueries
import com.github.avbox.osc.ui.components.LocalSheetHost
import com.github.avbox.osc.ui.components.LocalSheetSlideFromEnd
import com.github.avbox.osc.ui.components.SheetHostState
import com.github.avbox.osc.ui.components.VodCardMenu
import com.github.avbox.osc.ui.components.rememberVodCardMenuState
import com.github.avbox.osc.ui.components.toVodInfo
import com.github.avbox.osc.ui.navbar.FloatingNavBar
import com.github.avbox.osc.ui.navbar.GlassTabItem
import com.github.avbox.osc.ui.navbar.NavAxis
import com.github.avbox.osc.ui.navbar.NavMetrics
import com.github.avbox.osc.ui.platform.LocalPlatformBackDispatcher
import com.github.avbox.osc.ui.platform.PlatformToast
import com.github.avbox.osc.ui.theme.AVBoxTheme
import com.github.avbox.osc.ui.theme.LocalGlassConfig
import com.github.avbox.shared.ui.resources.Res
import com.github.avbox.shared.ui.resources.detail_switching_source
import com.github.avbox.shared.ui.resources.toast_added_to_collect
import com.github.avbox.shared.ui.resources.toast_folder_data_missing
import com.github.avbox.shared.ui.resources.toast_removed_from_collect
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.KeyEventDispatcher
import java.awt.KeyboardFocusManager
import java.awt.event.KeyEvent
import org.jetbrains.compose.resources.stringResource

private const val PIP_KEY_SEEK_MS = 10_000L

private const val TipDurationMs = 2600L

private const val TipPollMs = 200L

private const val AutoRefreshDelayMs = 4_000L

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
) {
    val sheetBackDispatcher = LocalPlatformBackDispatcher.current
    CompositionLocalProvider(LocalSheetSlideFromEnd provides true, LocalSheetHost provides sheetHost) {
        AVBoxTheme {
            val navigator = remember { DesktopNavigator(DesktopRoute.Home) }
            val current = navigator.current
            SideEffect {
                val detail = current is DesktopRoute.Detail
                onImmersiveTitleBarChange(detail)
                if (!detail) onTitleBarLightContentChange(null)
            }
            val pagerState = rememberPagerState(pageCount = { DesktopTab.entries.size })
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
            val addedToCollect = stringResource(Res.string.toast_added_to_collect)
            val removedFromCollect = stringResource(Res.string.toast_removed_from_collect)
            val folderMissing = stringResource(Res.string.toast_folder_data_missing)
            val switchingSourceText = stringResource(Res.string.detail_switching_source)
            val cardMenu = rememberVodCardMenuState(
                lookupCollected = { video ->
                    withContext(Dispatchers.IO) { AppGraph.collectRepository.isVodCollect(video.sourceKey, video.id) }
                },
                onCollectToggle = { video, toCollect ->
                    scope.launch(Dispatchers.IO) {
                        val info = toVodInfo(video)
                        if (toCollect) {
                            AppGraph.collectRepository.insertVodCollect(video.sourceKey, info)
                        } else {
                            AppGraph.collectRepository.deleteVodCollect(video.sourceKey, info)
                        }
                    }
                    tipMessage = if (toCollect) addedToCollect else removedFromCollect
                },
            )
            val dispatchCard: (Movie.Video) -> Unit = { video ->
                DesktopCrashLog.note("card dispatch key=" + video.sourceKey + " id=" + video.id)
                when (val target = resolveDesktopCardTarget(video)) {
                    is DesktopCardTarget.Action -> queries.action(video.sourceKey, target.action)

                    is DesktopCardTarget.Folder -> {
                        val folderId = target.video.id.orEmpty()
                        if (folderId.isEmpty()) {
                            tipMessage = folderMissing
                        } else {
                            navigator.push(DesktopRoute.Folder(folderId, target.video.name.orEmpty(), target.video.sourceKey))
                        }
                    }

                    is DesktopCardTarget.Search -> {
                        search.reset()
                        navigator.push(DesktopRoute.Search(target.title))
                    }

                    is DesktopCardTarget.Detail -> {
                        navigator.push(DesktopRoute.Detail(target.video.id.orEmpty(), target.video.sourceKey))
                    }
                }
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
            val openRouted: (String?, String?, String?, String?) -> Unit = { cid, vodId, sourceKey, name ->
                if (!vodId.isNullOrEmpty()) {
                    val currentCid = CurrentSubscription.cid()
                    val targetCid = cid?.takeIf { it.isNotEmpty() }
                    when {
                        targetCid != null && targetCid != currentCid -> {
                            if (targetCid !in DesktopConfigStore.subscribes()) {
                                navigator.push(DesktopRoute.Search(name))
                            } else {
                                scope.launch {
                                    tipMessage = switchingSourceText
                                    val switched = withContext(Dispatchers.IO) {
                                        DesktopConfigStore.switchSubscribe(targetCid)?.also {
                                            DesktopRuntime.refreshConfig()
                                        }
                                    }
                                    if (switched == null) {
                                        navigator.push(DesktopRoute.Search(name))
                                        return@launch
                                    }
                                    configVersion++
                                    home.selectHomeSource(null)
                                    library.refreshSourceNames()
                                    if (sourceKey.isNullOrEmpty() || DesktopConfigStore.current().source(sourceKey) != null) {
                                        navigator.push(DesktopRoute.Detail(vodId, sourceKey))
                                    } else {
                                        navigator.push(DesktopRoute.Search(name))
                                    }
                                }
                            }
                        }

                        sourceKey.isNullOrEmpty() || DesktopConfigStore.current().source(sourceKey) != null -> {
                            navigator.push(DesktopRoute.Detail(vodId, sourceKey))
                        }

                        else -> {
                            navigator.push(DesktopRoute.Search(name))
                        }
                    }
                }
            }
            val actions = DesktopAppActions(
                openSearch = { query -> navigator.push(DesktopRoute.Search(query)) },
                openTheme = { navigator.push(DesktopRoute.ThemeSettings) },
                openRouted = openRouted,
                openCard = dispatchCard,
                longPressCard = cardMenu::show,
                openSourceSheet = { showSourceSheet = true },
                openSearchSettings = { showSearchSettings = true },
                openPreference = { navigator.push(DesktopRoute.Preference) },
                openPlaySettings = { navigator.push(DesktopRoute.PlaySettings) },
                openConfigManage = { navigator.push(DesktopRoute.ConfigManage) },
                openLogs = { navigator.push(DesktopRoute.Logs) },
                pop = pop,
                configChanged = {
                    configVersion++
                    scope.launch {
                        withContext(Dispatchers.IO) { DesktopRuntime.refreshConfig() }
                        home.start(null)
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
                val refreshed = withContext(Dispatchers.IO) { DesktopRuntime.autoRefreshSubscribe() }
                if (!refreshed) return@LaunchedEffect
                configVersion++
                withContext(Dispatchers.IO) { DesktopRuntime.refreshConfig() }
                if (navigator.current is DesktopRoute.Home) home.start(null)
            }
            LaunchedEffect(library) { library.start() }
            LaunchedEffect(queries) { DesktopPlayer.install(queries) }
            DisposableEffect(Unit) {
                val manager = KeyboardFocusManager.getCurrentKeyboardFocusManager()
                val dispatcher = KeyEventDispatcher { event ->
                    if (event.id != KeyEvent.KEY_PRESSED) {
                        false
                    } else if (event.keyCode == KeyEvent.VK_ESCAPE && DesktopPlayer.isSubtitlePanelOpen()) {
                        DesktopPlayer.closeSubtitlePanel()
                        true
                    } else if (DesktopPlayer.isFullscreen()) {
                        when (event.keyCode) {
                            KeyEvent.VK_ESCAPE -> {
                                if (!DesktopPlayer.dismissPlayerOverlay()) {
                                    DesktopCrashLog.trace("app esc exit pip fullscreen")
                                    DesktopPlayer.exitFullscreen()
                                }
                                true
                            }

                            KeyEvent.VK_SPACE -> {
                                DesktopPlayer.togglePause()
                                true
                            }

                            KeyEvent.VK_LEFT -> {
                                DesktopPlayer.seekBy(-PIP_KEY_SEEK_MS)
                                true
                            }

                            KeyEvent.VK_RIGHT -> {
                                DesktopPlayer.seekBy(PIP_KEY_SEEK_MS)
                                true
                            }

                            else -> false
                        }
                    } else if (event.keyCode == KeyEvent.VK_ESCAPE) {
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
                    } else {
                        false
                    }
                }
                manager.addKeyEventDispatcher(dispatcher)
                onDispose { manager.removeKeyEventDispatcher(dispatcher) }
            }
            val tabLabels = DesktopTab.entries.map { stringResource(it.labelRes) }
            val tabs = remember(tabLabels) {
                DesktopTab.entries.mapIndexed { index, tab -> GlassTabItem(tab.icon, tabLabels[index]) }
            }
            val backdropColor = MaterialTheme.colorScheme.surfaceContainer
            val backdropOnDraw: ContentDrawScope.() -> Unit = remember(backdropColor) {
                {
                    drawRect(backdropColor)
                    drawContent()
                }
            }
            val backdrop = rememberLayerBackdrop(onDraw = backdropOnDraw)
            val config = LocalGlassConfig.current
            val density = LocalDensity.current
            val bandExtent = NavMetrics.BAND_EXTENT_DP.dp
            val navReserve = NavMetrics.reserveDp(true, NavAxis.Vertical).dp
            val backdropBounds: (Size) -> Rect? = remember(density, bandExtent) {
                { size -> Rect(0f, 0f, with(density) { bandExtent.toPx() }, size.height) }
            }
            val routeBackdrop: (Boolean) -> Modifier =
                remember(backdrop, backdropBounds, config.navbarEnabled) {
                    { active ->
                        if (config.navbarEnabled) {
                            Modifier.layerBackdrop(backdrop, backdropBounds) { !active }
                        } else {
                            Modifier
                        }
                    }
                }

            Box(
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surfaceContainer),
            ) {
                DesktopRouteHost(
                    navigator = navigator,
                    controllers = controllers,
                    actions = actions,
                    pagerState = pagerState,
                    configVersion = configVersion,
                    navReserve = navReserve,
                    webRequest = webRequest,
                    contentBackdrop = routeBackdrop,
                    onTitleBarLightContentChange = onTitleBarLightContentChange,
                    onCloseWeb = {
                        DesktopCrashLog.note("web close by page")
                        closeWeb()
                    },
                    navBar = {
                        FloatingNavBar(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .padding(vertical = 16.dp)
                                .padding(start = NavMetrics.MARGIN_DP.dp)
                                .testTag(DesktopTags.NAV_BAR),
                            backdrop = backdrop,
                            axis = NavAxis.Vertical,
                            selectedTabIndex = { pagerState.targetPage },
                            onTabSelected = { index ->
                                scope.launch { pagerState.animateScrollToPage(index) }
                            },
                            tabs = tabs,
                            config = config,
                            solidContainerColor = MaterialTheme.colorScheme.surfaceBright,
                        )
                    },
                )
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
                            navigator.push(DesktopRoute.ConfigManage)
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
