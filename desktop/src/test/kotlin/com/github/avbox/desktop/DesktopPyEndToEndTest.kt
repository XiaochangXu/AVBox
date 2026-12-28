package com.github.avbox.desktop

import com.github.avbox.osc.sourcedata.SourceQueriesImpl
import com.github.avbox.osc.sourcedata.SourceRegistry
import com.github.avbox.osc.sourcedata.SourceRuntimeState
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
import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Before
import org.junit.Test

class DesktopPyEndToEndTest {

    private var workspace: File? = null

    private var py: DesktopPySource? = null

    @Before
    fun setUp() {
        val base = DesktopPyRuntime.fromEnvironment()
        Assume.assumeTrue("需要 tools/prepare-python.ps1 准备好的 CPython 运行时", base.isAvailable())

        val repo = base.runnerScript.parentFile.parentFile.parentFile.parentFile
        val plugin = File(repo, "desktop/src/test/resources/pysource/minimum_source.py")
        Assume.assumeTrue("自造最小源缺失", plugin.isFile)

        val temp = File(System.getProperty("java.io.tmpdir"), "avbox-s5-e2e-" + System.nanoTime())
        workspace = temp
        DesktopPlatformEnv.install(temp)
        KV.install(PlatformEnv.current().store)
        DesktopConfigStore.clear()

        val pluginUrl = "file:///" + plugin.absolutePath.replace('\\', '/')
        val config = """{"sites":[{"key":"demo","name":"最小源","type":3,"api":"$pluginUrl"}]}"""
        assertNotNull("配置必须能解析", DesktopConfigStore.importFromText(config, "e2e"))

        val runtime = DesktopPyRuntime(
            base.pythonExecutable,
            base.runnerScript,
            base.workingDirectory,
            File(temp, "plugin"),
            File(temp, "pycache"),
            File(temp, "cache"),
        )
        val created = DesktopPySource(runtime.createProcess { sites() })
        py = created
        SourceRegistry.install { DesktopSourceRegistry({ bean -> created.get(bean) }) }
        SourceRuntimeState.clearRuntimeCache()
    }

    @After
    fun tearDown() {
        runCatching { py?.close() }
        py = null
        DesktopConfigStore.clear()
        SourceRuntimeState.clearRuntimeCache()
        workspace?.deleteRecursively()
    }

    private fun sites(): List<Map<String, Any?>> {
        return DesktopConfigStore.current().sources.map { site ->
            mapOf<String, Any?>("api" to site.api, "key" to site.key, "ext" to site.ext)
        }
    }

    @Test
    fun pySourceFeedsHomeAndCategoryThroughTheRealPipeline() {
        val queries = SourceQueriesImpl()

        queries.getSort("demo", true)
        val sortXml = runBlocking {
            withTimeout(60_000) {
                queries.sortResult.flow.first { it?.classes?.sortList?.isNotEmpty() == true }
            }
        }
        val sorts = requireNotNull(sortXml?.classes?.sortList)
        assertEquals("py 源 home 必须解析出分类", 2, sorts.size)
        assertEquals("电影", sorts[0].name)

        val first = sorts[0]
        queries.getList("demo", first, 1)
        val listXml = runBlocking {
            withTimeout(30_000) {
                queries.listResult.flow.first { it?.movie?.videoList?.isNotEmpty() == true }
            }
        }
        val videos = requireNotNull(listXml?.movie?.videoList)
        assertEquals("点进分类必须出列表", 1, videos.size)
        assertEquals("1-1", videos[0].id)

        assertEquals("整条链路只应留 1 个 py 句柄", 1, py?.process()?.handleCount())
    }

    @Test
    fun pySourceFeedsDetailAndPlayThroughTheRealPipeline() {
        val queries = SourceQueriesImpl()

        queries.getDetail("demo", "1", false, null)
        val detail = runBlocking {
            withTimeout(30_000) {
                queries.detailResult.flow.first { it?.movie?.videoList?.isNotEmpty() == true }
            }
        }
        val videos = requireNotNull(detail?.movie?.videoList)
        assertEquals(1, videos.size)
        assertEquals("1", videos[0].id)

        queries.getPlay("demo", "0", null, "1", null)
        val play = runBlocking {
            withTimeout(30_000) {
                queries.playResult.flow.first { it != null }
            }
        }
        val result = requireNotNull(play)
        assertEquals(0, result.optInt("parse", -1))
        assertTrue("play url 必须回填", result.optString("url").isNotEmpty())
    }

    @Test
    fun localPackedPyStartsWithFileApi() {
        val workspace = requireNotNull(workspace)
        val pyFile = File(workspace, "local_pack.py").apply {
            writeText(
                "from base.spider import Spider\n" +
                    "class Spider(Spider):\n" +
                    "    def init(self, extend=''):\n" +
                    "        pass\n" +
                    "    def homeContent(self, filter):\n" +
                    "        return {'class': []}\n",
            )
        }
        val configPath = requireNotNull(DesktopLocalSource.packPyTarget(pyFile.absolutePath))
        val config = requireNotNull(DesktopConfig.parse(File(configPath).readText(), "local"))
        val bean = config.sources.first()
        assertTrue(bean.api.orEmpty().startsWith("file://"))

        val host = requireNotNull(py).get(bean)
        assertNotNull("本地打包的 py 必须能被 py 进程启动", host)
        assertTrue("本地源启动后应有句柄", (py?.process()?.handleCount() ?: 0) >= 1)
    }

    @Test
    fun closingTheWindowStopsTheChildProcess() {
        val queries = SourceQueriesImpl()
        queries.getSort("demo", true)
        runBlocking {
            withTimeout(60_000) {
                queries.sortResult.flow.first { it?.classes?.sortList?.isNotEmpty() == true }
            }
        }
        val process = requireNotNull(py).process()
        assertTrue("跑过一次请求后子进程必须在位", process.isRunning())

        requireNotNull(py).close()
        py = null

        assertFalse("关闭窗口后子进程必须退出", process.isRunning())
    }
}
