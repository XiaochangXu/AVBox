package com.github.avbox.osc.ui.page

import com.github.avbox.osc.ui.platform.PlatformToast
import com.github.avbox.osc.boot.AppBootstrap
import android.app.Activity
import android.content.Intent
import com.github.avbox.osc.ui.platform.PlatformBackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.rememberLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.avbox.osc.R
import com.github.avbox.osc.server.ControlManager
import com.github.avbox.osc.ui.CouiNavContract
import com.github.avbox.osc.ui.LivePlayActivity
import com.github.avbox.osc.ui.NavPageSource
import com.github.avbox.osc.ui.PageRoute
import com.github.avbox.osc.ui.components.CouiBottomBar
import com.github.avbox.osc.ui.components.CouiBottomBarAction
import com.github.avbox.osc.ui.components.CouiBottomBarItem
import com.github.avbox.osc.ui.components.LocalSheetHost
import com.github.avbox.osc.ui.components.LocalOverlayBlurSuppression
import com.github.avbox.osc.ui.components.OverlayBlurBox
import com.github.avbox.osc.ui.components.OverlayBlurSuppressionState
import com.github.avbox.osc.ui.components.SheetHost
import com.github.avbox.osc.ui.components.SheetHostState
import com.github.avbox.osc.util.ActivityStack
import com.github.avbox.shared.ui.resources.*
import com.itos.coui.backdrop.couiBackdrop
import com.itos.coui.backdrop.rememberCouiBackdrop
import com.itos.coui.theme.CouiTheme
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource

private val BottomBarMaxWidth = 420.dp

private enum class AppTab(val labelRes: StringResource, val icon: DrawableResource) {
    HOME(Res.string.tab_home, Res.drawable.ic_tab_home),
    RECORDS(Res.string.tab_records, Res.drawable.ic_tab_records),
    FOLLOWING(Res.string.tab_following, Res.drawable.ic_tab_following),
    SETTINGS(Res.string.tab_settings, Res.drawable.ic_tab_mine),
}

@Composable
fun MainScreen() {
    LaunchedEffect(Unit) { AppBootstrap.start() }
    val boot by AppBootstrap.state.collectAsState()
    Box(modifier = Modifier.fillMaxSize()) {
        MainContent()
    }
    BootErrorDialog(boot as? AppBootstrap.Boot.Error)
}

@Composable
private fun BootErrorDialog(error: AppBootstrap.Boot.Error?) {
    val dark = CouiTheme.isDark
    val visible = remember { mutableStateOf(false) }
    val message = remember { mutableStateOf("") }
    LaunchedEffect(error) {
        if (error != null) {
            message.value = error.msg
        }
        visible.value = error != null
    }
    CouiConfirmDialog(
        visible = visible.value,
        dark = dark,
        title = stringResource(Res.string.config_load_failed),
        message = message.value,
        confirmText = stringResource(Res.string.common_retry),
        dismissText = stringResource(Res.string.common_cancel),
        onConfirm = {
            visible.value = false
            AppBootstrap.retry()
        },
        onDismiss = {
            visible.value = false
            AppBootstrap.continueOffline()
        },
        onDismissRequest = {},
    )
}

@Composable
private fun MainContent() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(pageCount = { AppTab.entries.size })
    val homeViewModel: HomeViewModel = viewModel()

    LaunchedEffect(Unit) {
        if (homeViewModel.defaultLiveLaunched) return@LaunchedEffect
        AppBootstrap.state.collect { boot ->
            if (boot is AppBootstrap.Boot.Ready && !homeViewModel.defaultLiveLaunched) {
                homeViewModel.markDefaultLiveLaunched()
                if (homeViewModel.uiSettings.value.defaultLoadLive) {
                    context.startActivity(Intent(context, LivePlayActivity::class.java))
                }
            }
        }
    }

    LaunchedEffect(pagerState) {
        withFrameNanos { }
        withFrameNanos { }
        pagerState.scrollBy(1f)
        pagerState.scrollBy(-1f)
    }

    PlatformBackHandler {
        if (homeViewModel.onBackPressedOnce()) {
            ActivityStack.getInstance().finishAllActivity()
            ControlManager.get().stopServer()
            (context as? Activity)?.finishAffinity()
        } else {
            PlatformToast.show(context.getString(R.string.toast_press_again_to_exit))
        }
    }

    val sheetHost = remember { SheetHostState() }
    val overlayBlurSuppression = remember { OverlayBlurSuppressionState() }
    val uiSettings by homeViewModel.uiSettings.collectAsStateWithLifecycle()
    val navAnimationEnabled = CouiNavContract.pageChangeIsAnimated(uiSettings.navAnimationDisabled)
    val navLiveHidden = uiSettings.navLiveHidden

    val selectTab: (Int) -> Unit = { index ->
        scope.launch {
            if (navAnimationEnabled) {
                pagerState.animateScrollToPage(index)
            } else {
                pagerState.scrollToPage(index)
            }
        }
    }
    val navBackdrop = rememberCouiBackdrop(diagnosticName = "main-nav", isolateWhenIdle = false)
    val homeBackdrop = rememberCouiBackdrop(diagnosticName = "main-home")
    val recordsBackdrop = rememberCouiBackdrop(diagnosticName = "main-records")
    val followingBackdrop = rememberCouiBackdrop(diagnosticName = "main-following")
    val settingsBackdrop = rememberCouiBackdrop(diagnosticName = "main-settings")
    val transitioning = pagerState.isScrollInProgress || pagerState.currentPage != pagerState.targetPage
    val pageBackdrop = when (pagerState.targetPage) {
        AppTab.HOME.ordinal -> homeBackdrop
        AppTab.RECORDS.ordinal -> recordsBackdrop
        AppTab.FOLLOWING.ordinal -> followingBackdrop
        else -> settingsBackdrop
    }
    val navSource = CouiNavContract.navPageSource(
        isHome = pagerState.targetPage == AppTab.HOME.ordinal,
        transitioning = transitioning,
        targetRecorded = pageBackdrop.isRecorded,
    )
    SideEffect {
        homeBackdrop.setRecordingPaused(transitioning)
        recordsBackdrop.setRecordingPaused(transitioning)
        followingBackdrop.setRecordingPaused(transitioning)
        settingsBackdrop.setRecordingPaused(transitioning)
    }
    val tabLabels = AppTab.entries.map { stringResource(it.labelRes) }
    val liveActionLabel = stringResource(Res.string.common_live)
    val liveIcon = vectorResource(Res.drawable.ic_live_fab)
    val searchLabel = stringResource(Res.string.common_search)
    val pageItems = AppTab.entries.mapIndexed { index, tab ->
        CouiBottomBarItem(title = tabLabels[index], icon = vectorResource(tab.icon))
    }
    val liveItem = CouiBottomBarItem(title = liveActionLabel, icon = liveIcon)
    val openLive: () -> Unit = remember(context) {
        { context.startActivity(Intent(context, LivePlayActivity::class.java)) }
    }
    val openSearch: () -> Unit = remember(context) {
        { PageRoute.SEARCH.start(context) }
    }
    CompositionLocalProvider(
        LocalSheetHost provides sheetHost,
        LocalOverlayBlurSuppression provides overlayBlurSuppression,
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            OverlayBlurBox(panelCollapse = sheetHost.panelCollapse) {
                Scaffold(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                    bottomBar = {
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center,
                        ) {
                            val navState = CouiNavContract.navBarState(
                                page = pagerState.targetPage,
                                pageCount = AppTab.entries.size,
                                navLiveHidden = navLiveHidden,
                            )
                            CouiBottomBar(
                                modifier = Modifier.widthIn(max = BottomBarMaxWidth),
                                items = if (navState.liveVisible) {
                                    pageItems.take(navState.liveIndex) + liveItem +
                                        pageItems.drop(navState.liveIndex)
                                } else {
                                    pageItems
                                },
                                selectedIndex = navState.selectedIndex,
                                dragSkipIndex = CouiNavContract.dragSkipIndex(navState),
                                onSelection = { index ->
                                    val page = CouiNavContract.pageForItemIndex(
                                        index = index,
                                        pageCount = AppTab.entries.size,
                                        liveVisible = navState.liveVisible,
                                    )
                                    if (page != null) selectTab(page) else openLive()
                                },
                                backdrop = when (navSource) {
                                    NavPageSource.TRANSITION -> navBackdrop
                                    NavPageSource.HOME -> homeBackdrop
                                    NavPageSource.PAGE -> pageBackdrop
                                },
                                action = CouiBottomBarAction(
                                    icon = Icons.Filled.Search,
                                    contentDescription = searchLabel,
                                    onClick = openSearch,
                                ),
                            )
                        }
                    },
                ) { innerPadding ->
                    val pageContentPadding = PaddingValues(bottom = innerPadding.calculateBottomPadding())
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(
                                if (navSource == NavPageSource.TRANSITION) Modifier.couiBackdrop(navBackdrop)
                                else Modifier
                            )
                            .background(MaterialTheme.colorScheme.surfaceContainer),
                    ) {
                        HorizontalPager(
                            state = pagerState,
                            userScrollEnabled = navAnimationEnabled,
                            beyondViewportPageCount = 3,
                            modifier = Modifier.fillMaxSize(),
                        ) { page ->
                            val pageLifecycleOwner = rememberLifecycleOwner(
                                maxLifecycle = if (page == pagerState.targetPage) {
                                    Lifecycle.State.RESUMED
                                } else {
                                    Lifecycle.State.STARTED
                                }
                            )
                            CompositionLocalProvider(LocalLifecycleOwner provides pageLifecycleOwner) {
                                when (AppTab.entries[page]) {
                                    AppTab.HOME -> HomePage(homeViewModel, pageContentPadding, backdrop = homeBackdrop)
                                    AppTab.RECORDS -> RecordsPageHost(pageContentPadding, recordsBackdrop)
                                    AppTab.FOLLOWING -> FollowingPageHost(pageContentPadding, followingBackdrop)
                                    AppTab.SETTINGS -> SettingsPageHost(pageContentPadding, settingsBackdrop)
                                }
                            }
                        }
                    }
                }
            }
            SheetHost(sheetHost)
        }
    }
}
