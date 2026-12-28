package com.github.avbox.desktop

import com.github.avbox.osc.bean.SourceBean
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Before
import org.junit.Test
import java.io.File

class DesktopPyProcessIntegrationTest {

    private var process: DesktopPyProcess? = null

    private var source: DesktopPySource? = null

    private var root: File? = null

    private lateinit var pluginUrl: String

    @Before
    fun setUp() {
        val base = DesktopPyRuntime.fromEnvironment()
        Assume.assumeTrue("需要 tools/prepare-python.ps1 准备好的 CPython 运行时", base.isAvailable())

        val repo = base.runnerScript.parentFile.parentFile.parentFile.parentFile
        val plugin = File(repo, "desktop/src/test/resources/pysource/minimum_source.py")
        Assume.assumeTrue("自造最小源缺失", plugin.isFile)
        pluginUrl = "file:///" + plugin.absolutePath.replace('\\', '/')

        val workspace = File(System.getProperty("java.io.tmpdir"), "avbox-s4-it-" + System.nanoTime())
        root = workspace
        val runtime = DesktopPyRuntime(
            base.pythonExecutable,
            base.runnerScript,
            base.workingDirectory,
            File(workspace, "plugin"),
            File(workspace, "pycache"),
            File(workspace, "cache"),
        )
        val created = runtime.createProcess { emptyList() }
        process = created
        source = DesktopPySource(created)
    }

    @After
    fun tearDown() {
        runCatching { source?.close() }
        root?.deleteRecursively()
    }

    private fun bean(): SourceBean {
        val bean = SourceBean()
        bean.key = "demo"
        bean.name = "demo"
        bean.api = pluginUrl
        bean.type = 3
        return bean
    }

    private fun host(): com.github.avbox.osc.sourcedata.SpiderHost {
        return requireNotNull(source?.get(bean())) { "自造源必须能建起 py 宿主" }
    }

    @Test
    fun homeSurvivesProcessKill() {
        val host = host()
        val first = requireNotNull(host.home(true)) { "首次 home 必须成功" }
        assertTrue("home 必须回分类", first.contains("电影"))
        assertTrue("缓存三件套必须打通", first.contains("\"cacheHit\": {\"hit\": 1}"))

        process?.kill()
        val second = requireNotNull(host.home(true)) { "杀进程后下一个请求必须自动重启并成功" }
        assertTrue("自动重启后仍要出分类", second.contains("电影"))
    }

    @Test
    fun hundredHomesKeepSingleHandle() {
        val host = host()
        repeat(100) { index ->
            val payload = requireNotNull(host.home(true)) { "第 $index 次 home 失败" }
            assertTrue(payload.contains("cacheHit"))
        }
        assertEquals("100 次 home 后 py 侧只应剩 1 个句柄", 1, process?.handleCount())
    }

    @Test
    fun fiftyStartDestroyRoundsReturnToZero() {
        val active = requireNotNull(process)
        repeat(50) {
            val started = requireNotNull(active.startSpider("demo", pluginUrl, "")) { "第 $it 轮 start 失败" }
            active.destroySpider(started.handle)
        }
        assertEquals("50 轮 start/destroy 后句柄必须回到 0", 0, active.handleCount())
    }

    @Test
    fun categoryAndHomeVideoRoundTrip() {
        val host = host()
        val homeVideo = requireNotNull(host.homeVideo()) { "homeVideo 必须成功" }
        assertTrue(homeVideo.contains("推荐一"))

        val category = requireNotNull(host.category("1", "2", true, hashMapOf("f" to "1"))) { "category 必须成功" }
        assertNotNull(category)
        assertTrue("分类 id 应该带 page", category.contains("1-2"))
    }
}
