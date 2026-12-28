package com.github.avbox.desktop

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.github.avbox.osc.data.AppDataManager
import com.github.avbox.osc.sourcedata.SourceQueries
import com.github.avbox.osc.ui.components.SheetHost
import com.github.avbox.osc.ui.components.SheetHostState
import com.github.avbox.osc.util.KV
import com.github.avbox.shared.core.PlatformEnv
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@Composable
private fun TestApp() {
    val host = remember { SheetHostState() }
    Box(Modifier.fillMaxSize()) {
        DesktopApp(host)
        SheetHost(host)
    }
}

class DesktopAppSmokeTest {

    @get:Rule
    val rule = createComposeRule()

    private val root = File(System.getProperty("java.io.tmpdir"), "avbox-desktop-ui-" + System.nanoTime())

    private val config = """{"sites":[
        {"key":"py_demo","name":"演示源","type":3,"api":"https://example.com/spider.py"},
        {"key":"json_src","name":"JSON 源","type":0,"api":"https://example.com/api.php"}
    ]}"""

    private val mixedConfig = """{"sites":[
        {"key":"csp_demo","name":"加固源","type":3,"api":"csp_Demo","jar":"https://example.com/spider.jar"},
        {"key":"py_demo","name":"演示源","type":3,"api":"https://example.com/spider.py"}
    ]}"""

    @Before
    fun setUp() {
        DesktopPlatformEnv.install(root)
        KV.install(PlatformEnv.current().store)
        DesktopConfigStore.clear()
        SourceQueries.install { DesktopSourceQueries() }
        val dbDir = File(PlatformEnv.current().files.filesDir, "databases")
        dbDir.mkdirs()
        AppDataManager.init(dbDir)
    }

    @After
    fun cleanUp() {
        AppDataManager.close()
        DesktopConfigStore.clear()
        root.deleteRecursively()
    }

    @Test
    fun composesShellAndOpensSearch() {
        rule.setContent { TestApp() }
        rule.waitForIdle()

        rule.onNodeWithTag(DesktopTags.NAV_BAR).assertExists()
        rule.onNodeWithTag(DesktopTags.HOME_CONTENT).assertExists()

        rule.onNodeWithTag(DesktopTags.SEARCH_ACTION).performClick()
        rule.waitForIdle()
        rule.onNodeWithTag(DesktopTags.SEARCH_PAGE).assertExists()
    }

    @Test
    fun offscreenTabPagesAreNotComposed() {
        rule.setContent { TestApp() }
        rule.waitForIdle()

        rule.onNodeWithTag(DesktopTags.HOME_CONTENT).assertExists()
        rule.onNodeWithTag(DesktopTags.RECORDS_CONTENT).assertDoesNotExist()
        rule.onNodeWithTag(DesktopTags.FOLLOWING_CONTENT).assertDoesNotExist()

        rule.onNodeWithTag(DesktopTags.NAV_ITEM_PREFIX + "RECORDS").performClick()
        rule.waitForIdle()

        rule.onNodeWithTag(DesktopTags.RECORDS_CONTENT).assertExists()
        rule.onNodeWithTag(DesktopTags.HOME_CONTENT).assertDoesNotExist()
        rule.onNodeWithTag(DesktopTags.FOLLOWING_CONTENT).assertDoesNotExist()
    }

    @Test
    fun nonOverlayPagesStayRightOfFixedDrawerAndSearchCoversDrawer() {
        rule.setContent { TestApp() }
        rule.waitForIdle()

        val rootBounds = rule.onRoot().getBoundsInRoot()
        val navBefore = rule.onNodeWithTag(DesktopTags.NAV_BAR).getBoundsInRoot()
        val homeBounds = rule.onNodeWithTag(DesktopTags.HOME_CONTENT).getBoundsInRoot()
        assertTrue("首页内容不得压到左侧导航栏", homeBounds.left >= navBefore.right - 1.dp)
        assertTrue("右侧内容不得超出窗口右边缘", homeBounds.right <= rootBounds.right + 1.dp)

        rule.onNodeWithTag(DesktopTags.NAV_ITEM_PREFIX + "FOLLOWING").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag(DesktopTags.NAV_ITEM_PREFIX + "FOLLOWING").assertIsSelected()
        val followingBounds = rule.onNodeWithTag(DesktopTags.FOLLOWING_CONTENT).getBoundsInRoot()
        assertTrue("切换标签后内容仍不得压到左侧导航栏", followingBounds.left >= navBefore.right - 1.dp)

        rule.onNodeWithTag(DesktopTags.NAV_ITEM_PREFIX + "HOME").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag(DesktopTags.SEARCH_ACTION).performClick()
        rule.waitForIdle()

        val navOnSearch = rule.onNodeWithTag(DesktopTags.NAV_BAR).getBoundsInRoot()
        val searchBounds = rule.onNodeWithTag(DesktopTags.SEARCH_PAGE).getBoundsInRoot()
        assertEquals("搜索覆盖层不改变导航抽屉自身布局", navBefore, navOnSearch)
        assertTrue("搜索页应像详情页一样覆盖到窗口左侧", searchBounds.left <= rootBounds.left + 1.dp)
        assertTrue("搜索页应覆盖导航栏宽度", searchBounds.left < navOnSearch.right - 1.dp)
        assertTrue("搜索页不得超出窗口右边缘", searchBounds.right <= rootBounds.right + 1.dp)
    }

    @Test
    fun navigatorContentEntrySkipsOverlayRoutes() {
        val navigator = DesktopNavigator(DesktopRoute.Home)
        assertEquals(DesktopRoute.Home, navigator.contentEntry.route)
        navigator.push(DesktopRoute.Detail("vod-1", "src"))
        assertTrue(navigator.current is DesktopRoute.Detail)
        assertEquals("详情覆盖期间右侧宿主仍停留在底层非覆盖页", DesktopRoute.Home, navigator.contentEntry.route)
        navigator.push(DesktopRoute.Search(null))
        assertEquals("搜索页作为覆盖层时底层宿主仍停留在基础页", DesktopRoute.Home, navigator.contentEntry.route)
        navigator.push(DesktopRoute.SearchAll("src", "源"))
        assertEquals("搜索全部与搜索页同属覆盖层，底层宿主保持不变", DesktopRoute.Home, navigator.contentEntry.route)
        assertTrue(navigator.current is DesktopRoute.SearchAll)
    }

    @Test
    fun settingsEntriesAreTopLevelInDrawerAndOtherHoldsRemainingItems() {
        rule.setContent { TestApp() }
        rule.waitForIdle()

        rule.onNodeWithTag(DesktopTags.NAV_ITEM_PREFIX + "MINE").assertDoesNotExist()

        rule.onNodeWithTag(DesktopTags.NAV_ITEM_PREFIX + "CONFIG_MANAGE").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag(DesktopTags.CONFIG_PAGE).assertExists()
        rule.onNodeWithTag(DesktopTags.NAV_ITEM_PREFIX + "CONFIG_MANAGE").assertIsSelected()

        rule.onNodeWithTag(DesktopTags.NAV_ITEM_PREFIX + "HOME").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag(DesktopTags.HOME_CONTENT).assertExists()
        rule.onNodeWithTag(DesktopTags.CONFIG_PAGE).assertDoesNotExist()

        rule.onNodeWithTag(DesktopTags.NAV_ITEM_PREFIX + "CONFIG_MANAGE").performClick()
        rule.waitForIdle()

        rule.onNodeWithTag(DesktopTags.NAV_ITEM_PREFIX + "OTHER").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag(DesktopTags.OTHER_CONTENT).assertExists()
        rule.onNodeWithTag(DesktopTags.CONFIG_PAGE).assertDoesNotExist()
        rule.onNodeWithTag(DesktopTags.NAV_ITEM_PREFIX + "OTHER").assertIsSelected()
        rule.onNodeWithText("DOH").assertDoesNotExist()

        rule.onNodeWithTag(DesktopTags.NAV_ITEM_PREFIX + "PREFERENCE").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag(DesktopTags.OTHER_CONTENT).assertDoesNotExist()
        rule.onNodeWithTag(DesktopTags.NAV_ITEM_PREFIX + "PREFERENCE").assertIsSelected()
        rule.onNodeWithText("DOH").assertExists()

        rule.onNodeWithTag(DesktopTags.NAV_ITEM_PREFIX + "LOGS").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag(DesktopTags.LOG_CONTENT).assertExists()
        rule.onNodeWithTag(DesktopTags.OTHER_CONTENT).assertDoesNotExist()
    }

    @Test
    fun capsuleOpensSourceSheetInsteadOfImport() {
        requireNotNull(DesktopConfigStore.importFromText(config, "test"))
        rule.setContent { TestApp() }
        rule.waitForIdle()

        rule.onNodeWithTag(DesktopTags.SOURCE_SWITCH).performClick()
        rule.waitForIdle()

        rule.onNodeWithTag(DesktopTags.SOURCE_SHEET).assertExists()
        rule.onNodeWithText("JSON 源").assertExists()
    }

    @Test
    fun overflowOpensSearchSiteSettings() {
        requireNotNull(DesktopConfigStore.importFromText(config, "test"))
        rule.setContent { TestApp() }
        rule.waitForIdle()

        rule.onNodeWithTag(DesktopTags.SEARCH_SETTINGS_ACTION).performClick()
        rule.waitForIdle()

        rule.onNodeWithTag(DesktopTags.SEARCH_SETTINGS_SHEET).assertExists()
    }

    @Test
    fun configManagePageUsesTheTabletLayout() {
        requireNotNull(DesktopConfigStore.importFromText(config, "test"))
        rule.setContent {
            DesktopConfigManagePage(
                configVersion = 0,
                onConfigChanged = {},
            )
        }
        rule.waitForIdle()

        rule.onNodeWithTag(DesktopTags.CONFIG_PAGE).assertExists()
        rule.onNodeWithText("test").assertExists()
    }

    @Test
    fun sourceSheetLabelsUnsupportedJarSource() {
        requireNotNull(DesktopConfigStore.importFromText(mixedConfig, "test"))
        rule.setContent { TestApp() }
        rule.waitForIdle()

        rule.onNodeWithTag(DesktopTags.SOURCE_SWITCH).performClick()
        rule.waitForIdle()
        rule.onNodeWithText(DesktopSourceSupport.JAR_LABEL).assertExists()

        rule.onNode(hasText(DesktopSourceSupport.JAR_LABEL) and hasClickAction()).performClick()
        rule.waitForIdle()
        rule.onNodeWithTag(DesktopTags.SOURCE_SHEET_HINT).assertExists()
    }

    @Test
    fun homeShowsUnsupportedSourceHint() {
        requireNotNull(DesktopConfigStore.importFromText(mixedConfig, "test"))
        DesktopConfigStore.selectHome("csp_demo")
        rule.setContent { TestApp() }
        rule.waitForIdle()

        rule.onNodeWithText(DesktopSourceSupport.JAR_DETAIL).assertExists()
        rule.onNodeWithTag(DesktopTags.HOME_EMPTY_ACTION).assertExists()
    }

    @Test
    fun configPageIsNotReachableFromHomeControls() {
        requireNotNull(DesktopConfigStore.importFromText(config, "test"))
        rule.setContent { TestApp() }
        rule.waitForIdle()

        assertEquals(
            "首页不得直接进入配置管理,导入入口只在配置管理二级页",
            0,
            rule.onAllNodes(hasTestTag(DesktopTags.CONFIG_PAGE)).fetchSemanticsNodes().size,
        )
    }
}
