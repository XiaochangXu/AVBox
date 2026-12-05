package com.github.avbox.osc.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.avbox.osc.R
import com.github.avbox.osc.ui.base.BaseActivity
import com.github.avbox.osc.ui.components.SheetHostScaffold
import com.github.avbox.osc.ui.page.PlaySettingsScreen
import com.github.avbox.osc.ui.page.PlaySettingsViewModel
import com.github.avbox.osc.ui.page.PreferenceLanguageRow
import com.github.avbox.osc.ui.page.PreferenceSettingsScreen
import com.github.avbox.osc.ui.page.PreferenceSettingsViewModel
import com.github.avbox.osc.ui.page.ThemeSettingsScreen
import com.github.avbox.osc.ui.page.ThemeSettingsViewModel
import com.github.avbox.osc.ui.settings.AppThemeHost
import com.github.avbox.osc.util.AppLog
import com.github.avbox.osc.util.RouteTaggedActivity

class PageContainerActivity : BaseActivity(), RouteTaggedActivity {

    private var routeOrNull: PageRoute? = null

    override val routeKey: String
        get() = routeOrNull?.key.orEmpty()

    override fun shouldRefreshAutoSize(): Boolean = true

    override fun hideSysBar() {
        if (routeOrNull?.immersive == true) {
            super.hideSysBar()
        }
    }

    override fun init() {
        val route = PageRoute.fromKey(intent.getStringExtra(PageRoute.EXTRA_ROUTE))
        if (route == null) {
            AppLog.e("PageContainerActivity unknown route: " + intent.getStringExtra(PageRoute.EXTRA_ROUTE))
            finish()
            return
        }
        routeOrNull = route
        route.softInput?.let(window::setSoftInputMode)
        val searchTitle = intent.getStringExtra(PageRoute.EXTRA_SEARCH_TITLE).orEmpty()
        enableTransparentEdgeToEdge()
        findViewById<ComposeView>(R.id.compose_view).setContent {
            AppThemeHost {
                PageContent(route = route, searchTitle = searchTitle, onClose = { finish() })
            }
        }
    }
}

@Composable
private fun PageContent(route: PageRoute, searchTitle: String, onClose: () -> Unit) {
    val content: @Composable () -> Unit = {
        when (route) {
            PageRoute.SEARCH -> SearchScreen(initialQuery = searchTitle, onClose = onClose)
            PageRoute.THEME_SETTINGS -> {
                val vm: ThemeSettingsViewModel = viewModel()
                val theme by vm.theme.collectAsStateWithLifecycle()
                val glass by vm.glass.collectAsStateWithLifecycle()
                ThemeSettingsScreen(
                    theme = theme,
                    themeActions = vm.themeActions,
                    glass = glass,
                    glassActions = vm.glassActions,
                    onNavigateBack = onClose,
                )
            }
            PageRoute.PLAY_SETTINGS -> {
                val vm: PlaySettingsViewModel = viewModel()
                val musicAutoOpenPage by vm.musicAutoOpenPage.collectAsStateWithLifecycle()
                val playback by vm.playbackSettings.collectAsStateWithLifecycle()
                PlaySettingsScreen(
                    settings = playback,
                    actions = vm.playbackActions,
                    musicAutoOpenPage = musicAutoOpenPage,
                    onMusicAutoOpenPageChange = vm::setMusicAutoOpenPage,
                    onNavigateBack = onClose,
                )
            }
            PageRoute.PREFERENCE_SETTINGS -> {
                val vm: PreferenceSettingsViewModel = viewModel()
                val search by vm.searchSettings.collectAsStateWithLifecycle()
                val ui by vm.uiSettings.collectAsStateWithLifecycle()
                val danmu by vm.danmuSettings.collectAsStateWithLifecycle()
                val playback by vm.playbackSettings.collectAsStateWithLifecycle()
                PreferenceSettingsScreen(
                    ui = ui,
                    uiActions = vm.uiActions,
                    search = search,
                    danmu = danmu,
                    danmuActions = vm.danmuActions,
                    playback = playback,
                    playbackActions = vm.playbackActions,
                    onSearchThreadsChange = vm::setSearchThreads,
                    onHistoryMergeChange = vm::setHistoryMerge,
                    onNavigateBack = onClose,
                    languageRow = { PreferenceLanguageRow() },
                )
            }
        }
    }
    if (route.sheetHost) {
        SheetHostScaffold { content() }
    } else {
        content()
    }
}
