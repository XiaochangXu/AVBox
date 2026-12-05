package com.github.avbox.desktop

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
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
                onNavigateBack = {},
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
