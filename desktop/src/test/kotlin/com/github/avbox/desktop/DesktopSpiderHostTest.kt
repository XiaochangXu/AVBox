package com.github.avbox.desktop

import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

class DesktopSpiderHostTest {

    private val root = File(System.getProperty("java.io.tmpdir"), "avbox-s4-host-" + System.nanoTime())

    private lateinit var launcher: FakeLauncher

    private lateinit var process: DesktopPyProcess

    private val plugin = "file:///fake/spider.py"

    @Before
    fun setUp() {
        launcher = FakeLauncher()
        process = DesktopPyProcess(
            launcher,
            File(root, "py"),
            File(root, "plugin"),
            { emptyList() },
            DesktopCacheServer(File(root, "cache"), 0),
        )
    }

    @After
    fun tearDown() {
        runCatching { process.close() }
        root.deleteRecursively()
    }

    private fun newHost(
        timeoutMs: Long = DesktopPyProcess.REQUEST_TIMEOUT_MS,
        proxyTimeoutMs: Long = DesktopPyProcess.PROXY_TIMEOUT_MS,
    ): DesktopSpiderHost {
        val started = requireNotNull(process.startSpider("demo", plugin, "")) { "py start failed" }
        return DesktopSpiderHost(process, "demo", plugin, "", started.name, started.handle, timeoutMs, proxyTimeoutMs)
    }

    @Test
    fun proxyTimeoutKeepsProcessAndSpiderAlive() {
        val host = newHost(timeoutMs = 200, proxyTimeoutMs = 200)
        try {
            launcher.latest().hangOps.add("proxy")
            assertNull("proxy 超时只允许本次失败", host.proxyLocal(mapOf("url" to "x")))
            assertTrue("proxy 超时不得杀进程", process.isRunning())
            assertEquals("proxy 超时不得重建 spider", 1, launcher.latest().startCount)

            launcher.latest().hangOps.remove("proxy")
            assertEquals("同一进程后续请求必须照常", launcher.latest().homeReply, host.home(true))
        } finally {
            host.close()
        }
    }

    @Test
    fun homeRoundTripReturnsPluginPayload() {
        val host = newHost()
        try {
            assertEquals(launcher.latest().homeReply, host.home(true))
            assertTrue("filter 必须透传", launcher.latest().requests.last().getBoolean("filter"))
            assertEquals("假源", host.name)
            assertEquals("demo", host.key)
        } finally {
            host.close()
        }
    }

    @Test
    fun unknownHandleRebuildsOnceAndRetries() {
        val host = newHost()
        try {
            assertEquals(1, launcher.latest().startCount)
            launcher.latest().handles.clear()

            assertEquals("句柄失效必须重建后重试成功", launcher.latest().homeReply, host.home(true))
            assertEquals("只重建一次", 2, launcher.latest().startCount)
        } finally {
            host.close()
        }
    }

    @Test
    fun timeoutKillsProcessAndRetriesOnFreshProcess() {
        val host = newHost(timeoutMs = 400)
        try {
            assertEquals(1, launcher.instances.size)
            launcher.latest().hangOps.add("home")

            assertEquals("超时必须杀进程并用新进程重试成功", launcher.latest().homeReply, host.home(true))
            assertEquals("旧进程被杀后必须重新 spawn", 2, launcher.instances.size)
            assertFalse("被杀的那个实例不得再被使用", launcher.instances[0].alive)
        } finally {
            host.close()
        }
    }

    @Test
    fun deadProcessIsRestartedOnNextRequest() {
        val host = newHost()
        try {
            launcher.latest().die()

            assertEquals("子进程崩溃后下一个请求必须自动重启并成功", launcher.latest().homeReply, host.home(true))
            assertEquals(2, launcher.instances.size)
        } finally {
            host.close()
        }
    }

    @Test
    fun proxyBodyKeepsBinaryBytesAndHeaders() {
        val host = newHost()
        try {
            val payload = requireNotNull(host.proxyLocal(mapOf("do" to "get"))) { "proxy payload missing" }
            assertEquals(200, payload.status)
            assertEquals("application/octet-stream", payload.mime)
            assertArrayEquals(byteArrayOf(0, 1, 2), payload.body)
            assertEquals("1", payload.headers?.get("x-probe"))
        } finally {
            host.close()
        }
    }

    @Test
    fun categorySendsExtendAsJsonString() {
        val host = newHost()
        try {
            host.category("1", "2", true, hashMapOf("f" to "1"))
            val request = launcher.latest().requests.last()
            assertEquals("category", request.getString("op"))
            assertEquals("1", request.getString("tid"))
            assertEquals("2", request.getString("page"))
            assertEquals("""{"f":"1"}""", request.getString("extend"))
        } finally {
            host.close()
        }
    }

    @Test
    fun destroyReleasesTheHandle() {
        val host = newHost()
        host.destroy()
        assertTrue(launcher.latest().ops().contains("destroy"))
        assertTrue("destroy 后 py 侧不得再留句柄", launcher.latest().handles.isEmpty())
    }

    @Test
    fun actionIsUnsupportedLikeAndroid() {
        val host = newHost()
        try {
            assertNull("Android 侧 PythonSpider 未实现 action,桌面保持一致", host.action("x"))
        } finally {
            host.close()
        }
    }
}
