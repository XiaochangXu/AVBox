package com.github.avbox.desktop

import com.github.avbox.osc.util.KV
import com.github.avbox.shared.core.PlatformEnv
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopShellLinkTest {

    private val root = File(System.getProperty("java.io.tmpdir"), "avbox-desktop-test-" + System.nanoTime())

    @After
    fun cleanUp() {
        root.deleteRecursively()
    }

    @Test
    fun keyValueStoreRoundTrip() {
        DesktopPlatformEnv.install(root)
        KV.install(PlatformEnv.current().store)

        assertTrue(KV.put("desktop_probe_text", "值 value"))
        assertTrue(KV.put("desktop_probe_int", 42))
        assertEquals("值 value", KV.get("desktop_probe_text", ""))
        assertEquals(42, KV.get("desktop_probe_int", 0))
        assertTrue(KV.contains("desktop_probe_text"))
        assertEquals(listOf("desktop_probe_text"), KV.keys("desktop_probe_text"))

        KV.delete("desktop_probe_text")
        assertFalse(KV.contains("desktop_probe_text"))
        assertEquals("", KV.get("desktop_probe_text", ""))

        DesktopPlatformEnv.install(root)
        KV.install(PlatformEnv.current().store)
        assertEquals(42, KV.get("desktop_probe_int", 0))
    }

    @Test
    fun appFilesDirectoriesExist() {
        DesktopPlatformEnv.install(root)
        val files = PlatformEnv.current().files
        assertTrue(File(files.filesDir).isDirectory)
        assertTrue(File(files.cacheDir).isDirectory)
        assertTrue(File(files.externalStorageRoot).isDirectory)
        assertTrue(PlatformEnv.current().smallestWidthDp > 0)
    }

    @Test
    fun sourceQueriesDelegateToSharedPipeline() {
        val queries = DesktopSourceQueries()
        val impl = queries.impl
        assertSame("通道身份不符 ⇒ 桌面首页收不到任何分类", queries.sortResult, impl.sortResult)
        assertSame(queries.listResult, impl.listResult)
        assertSame(queries.searchResult, impl.searchResult)
        assertSame(queries.detailResult, impl.detailResult)
        assertSame(queries.actionResult, impl.actionResult)
        assertSame(queries.playResult, impl.playResult)
        assertSame(queries.preloadResult, impl.preloadResult)
    }

    @Test
    fun sourceQueriesWithoutRegistryEmitEmptyResults() = runBlocking {
        val queries = DesktopSourceQueries()
        queries.getSort("no-such-source", true)
        queries.getList(null, null, 0)
        queries.getSearch(null, null, null)
        queries.getDetail(null, "", false, null)
        queries.getPlay(null, null, null, null, null)
        queries.getPlayForPreload(null, null, null, null, null)
        queries.action(null, null)

        val sort = withTimeout(2000) { queries.sortResult.flow.first() }
        assertNotNull("未装 SourceRegistry 时不得崩溃，应投递空分类结果", sort)
        assertTrue("空配置下不得凭空出现分类", sort?.classes?.sortList.isNullOrEmpty())
        assertNull(withTimeout(2000) { queries.listResult.flow.first() })
        assertNotNull("搜索空结果必须是 AbsXml 而不是 null(否则 UI 停在上一轮)", withTimeout(2000) { queries.searchResult.flow.first() })
        assertNotNull(withTimeout(2000) { queries.detailResult.flow.first() })
        assertNull(withTimeout(2000) { queries.playResult.flow.first() })
        assertNull(withTimeout(2000) { queries.preloadResult.flow.first() })
        assertNull(withTimeout(2000) { queries.actionResult.flow.first() })
    }
}
