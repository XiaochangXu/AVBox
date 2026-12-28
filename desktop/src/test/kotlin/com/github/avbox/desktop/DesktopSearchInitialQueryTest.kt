package com.github.avbox.desktop

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.github.avbox.osc.bean.AbsSortXml
import com.github.avbox.osc.bean.AbsXml
import com.github.avbox.osc.bean.MovieSort
import com.github.avbox.osc.bean.SourceBean
import com.github.avbox.osc.sourcedata.SourceChannel
import com.github.avbox.osc.sourcedata.SourceQueries
import com.github.avbox.osc.ui.components.SearchField
import com.github.avbox.osc.util.KV
import com.github.avbox.shared.core.PlatformEnv
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * 回归：搜索页由海报卡片进入时，关键词必须在首帧之后仍留在输入框里。
 * 旧实现把 TextFieldState 的当前文本无条件下发，首帧的旧文本会把同一帧写入的关键词冲掉，
 * 表现为「结果已出来、顶栏搜索框空白」。
 */
class DesktopSearchInitialQueryTest {

    @get:Rule
    val rule = createComposeRule()

    private val root = File(System.getProperty("java.io.tmpdir"), "avbox-search-initial-" + System.nanoTime())

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private class FakeQueries : SourceQueries {

        override val sortResult = SourceChannel<AbsSortXml?>()
        override val listResult = SourceChannel<AbsXml?>()
        override val folderResult = SourceChannel<AbsXml?>()
        override val searchResult = SourceChannel<AbsXml?>()
        override val detailResult = SourceChannel<AbsXml?>()
        override val actionResult = SourceChannel<JSONObject?>()
        override val playResult = SourceChannel<JSONObject?>()
        override val preloadResult = SourceChannel<JSONObject?>()

        override fun getSort(sourceKey: String?, withRec: Boolean) = Unit
        override fun getList(sourceKey: String?, sortData: MovieSort.SortData?, page: Int) = Unit
        override fun getFolderList(sourceKey: String?, sortData: MovieSort.SortData?, page: Int) = Unit
        override fun getDetail(sourceKey: String?, urlid: String, fallback: Boolean, requestToken: Int?) = Unit
        override fun cancelDetail() = Unit
        override fun getSearch(sourceKey: String?, wd: String?, searchToken: String?) = Unit
        override fun cancelSearch() = Unit
        override fun action(sourceKey: String?, action: String?) = Unit
        override fun getPlay(sourceKey: String?, playFlag: String?, progressKey: String?, url: String?, subtitleKey: String?) = Unit
        override fun getPlayForPreload(sourceKey: String?, playFlag: String?, progressKey: String?, url: String?, subtitleKey: String?) = Unit
        override fun cancelPlayRequest() = Unit
        override fun checkThunder(data: AbsXml, index: Int) = Unit
    }

    private val bean = SourceBean().apply {
        key = "py_demo"
        name = "演示源"
        api = "https://example.com/spider.py"
        type = 3
        searchable = 1
    }

    @Before
    fun setUp() {
        DesktopPlatformEnv.install(root)
        KV.install(PlatformEnv.current().store)
        DesktopConfigStore.clear()
    }

    @After
    fun tearDown() {
        scope.cancel()
        DesktopConfigStore.clear()
        root.deleteRecursively()
    }

    @Test
    fun searchFieldKeepsValueSetRightAfterMount() {
        val external = mutableStateOf("")
        rule.setContent {
            LaunchedEffect(Unit) { external.value = "今天是太阳雨" }
            SearchField(
                query = external.value,
                onQueryChange = { external.value = it },
                onSearch = {},
            )
        }
        rule.waitForIdle()
        assertEquals("首帧后写入的关键词不得被旧文本回写清空", "今天是太阳雨", external.value)
    }

    @Test
    fun posterEntryKeepsTitleInSearchField() {
        val queries = FakeQueries()
        val navigator = DesktopNavigator(DesktopRoute.Home)
        val home = DesktopHomeController(queries, scope, { listOf(bean) })
        val library = DesktopLibraryController(scope)
        val search = DesktopSearchController(
            queries = queries,
            scope = scope,
            sourcesProvider = { listOf(bean) },
            pickedProvider = { setOf("py_demo") },
            homeKeyProvider = { "py_demo" },
        )
        val folder = DesktopFolderController(queries, scope)
        val controllers = DesktopAppControllers(queries, home, library, search, folder)
        val actions = DesktopAppActions(
            openSearch = {},
            openTheme = {},
            openRouted = { _, _, _, _ -> },
            openCard = {},
            longPressCard = {},
            openSourceSheet = {},
            openSearchSettings = {},
            openPreference = {},
            openPlaySettings = {},
            openConfigManage = {},
            openLogs = {},
            pop = { navigator.pop() },
            configChanged = {},
        )
        rule.setContent {
            Box(Modifier.fillMaxSize()) {
                DesktopRouteHost(
                    navigator = navigator,
                    controllers = controllers,
                    actions = actions,
                    configVersion = 0,
                )
                DesktopRouteOverlay(
                    navigator = navigator,
                    controllers = controllers,
                    actions = actions,
                )
            }
        }
        rule.waitForIdle()
        rule.runOnIdle {
            // 与海报卡片兜底分支一致：先清空再带关键词进入搜索页。
            search.reset()
            navigator.push(DesktopRoute.Search("今天是太阳雨"))
        }
        rule.waitForIdle()
        assertEquals("今天是太阳雨", search.query)
        rule.onNodeWithText("今天是太阳雨").assertExists()
    }
}
