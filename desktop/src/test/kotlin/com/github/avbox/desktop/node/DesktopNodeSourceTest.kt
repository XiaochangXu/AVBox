package com.github.avbox.desktop.node

import com.github.avbox.desktop.DesktopNodeRuntime
import com.github.avbox.osc.bean.SourceBean
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicInteger

class DesktopNodeSourceTest {

    private val root = File(System.getProperty("java.io.tmpdir"), "avbox-node-source-" + System.nanoTime())

    private val starts = AtomicInteger()

    private var port = 0

    @After
    fun tearDown() {
        root.deleteRecursively()
    }

    private fun runtime(withNode: Boolean = true): DesktopNodeRuntime {
        val executable = File(root, "node.exe")
        if (withNode) {
            executable.parentFile.mkdirs()
            executable.writeText("")
        }
        return DesktopNodeRuntime(executable, File(root, "cache"), File(root, "logs"))
    }

    private fun source(
        runtime: DesktopNodeRuntime,
        failure: String? = null,
        artifacts: DesktopNodeArtifacts? = null,
    ): DesktopNodeSource {
        val resolved = artifacts ?: DesktopNodeArtifacts(runtime.cacheRoot) { url ->
            if (url.endsWith(".md5")) md5(SCRIPT).toByteArray() else SCRIPT.toByteArray()
        }
        return DesktopNodeSource(
            runtime = runtime,
            artifacts = resolved,
            http = DesktopNodeHttp(),
            idleTimeoutMs = 60_000L,
            backoffMs = 0L,
            processFactory = { _ -> FakeHandle(failure) },
        )
    }

    private inner class FakeHandle(private val failure: String? = null) : DesktopNodeProcessHandle {
        override fun ensurePort(timeoutMs: Long): Int {
            starts.incrementAndGet()
            failure?.let { throw IllegalStateException(it) }
            return port
        }

        override fun isRunning(): Boolean = port > 0

        override fun stop() {
            port = 0
        }

        override fun close() {
            stop()
        }
    }

    private fun bean(): SourceBean = SourceBean().apply {
        key = "wogg"
        name = "玩偶"
        api = "https://host/cat/index.js.md5"
    }

    private fun md5(text: String): String =
        MessageDigest.getInstance("MD5").digest(text.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }

    @Test
    fun failedSourceIsDisabledAfterThreeAttempts() {
        val source = source(runtime())
        try {
            repeat(3) { assertNull(source.get(bean())) }
            assertEquals("每次失败都要真正尝试启动", 3, starts.get())
            assertNull(source.get(bean()))
            assertEquals("超过上限后不得再起进程", 3, starts.get())
        } finally {
            source.close()
        }
    }

    @Test
    fun removeCacheAcceptsNodeRoute() {
        val runtime = runtime()
        val artifacts = DesktopNodeArtifacts(runtime.cacheRoot)
        val dir = File(root, "dist").apply {
            mkdirs()
            File(this, "index.js").writeText("module.exports = {start(){}}", Charsets.UTF_8)
        }
        val cache = requireNotNull(requireNotNull(artifacts.ensureLocal(dir)).parentFile)
        val source = source(runtime, artifacts = artifacts)
        try {
            source.removeCache("node:" + dir.absolutePath + "#/spider/wogg/3")
            val deadline = System.currentTimeMillis() + 3_000L
            while (cache.isDirectory && System.currentTimeMillis() < deadline) {
                Thread.sleep(50L)
            }
            assertFalse("删除订阅必须清掉 node 缓存", cache.isDirectory)
        } finally {
            source.close()
        }
    }

    @Test
    fun dropEntryKeepsCache() {
        val runtime = runtime()
        val artifacts = DesktopNodeArtifacts(runtime.cacheRoot)
        val dir = File(root, "dist").apply {
            mkdirs()
            File(this, "index.js").writeText("module.exports = {start(){}}", Charsets.UTF_8)
        }
        val script = requireNotNull(artifacts.ensureLocal(dir))
        val source = source(runtime, artifacts = artifacts)
        try {
            source.dropEntry(dir.absolutePath)
            assertTrue("导入失败只废弃 entry，必须保留 cache", script.isFile)
        } finally {
            source.close()
        }
    }

    @Test
    fun runningSourceIsReused() {
        port = 1
        val source = source(runtime())
        try {
            assertNotNull(source.get(bean()))
            assertEquals(1, starts.get())
            assertNotNull(source.get(bean()))
            assertEquals("已就绪不得重复启动", 1, starts.get())
        } finally {
            source.close()
        }
    }

    @Test
    fun invalidateClearsFailureStateAndAllowsRetry() {
        val source = source(runtime())
        try {
            repeat(3) { assertNull(source.get(bean())) }
            assertEquals(3, starts.get())
            source.invalidate()
            assertNull(source.get(bean()))
            assertEquals("清空后必须允许重试一次", 4, starts.get())
        } finally {
            source.close()
        }
    }

    @Test
    fun missingRuntimeReturnsNullWithoutStarting() {
        val source = source(runtime(withNode = false))
        try {
            assertNull(source.get(bean()))
            assertEquals(0, starts.get())
        } finally {
            source.close()
        }
    }

    private companion object {
        private const val SCRIPT = "console.log(1)"

        private const val OLD_SCRIPT = "console.log('old')"

        private const val NEW_SCRIPT = "console.log('new')"
    }

    @Test
    fun exitedProcessIsNotRetriedAndCatalogReportsReason() {
        val message = "node source exited before listening (code=0)"
        val source = source(runtime(), failure = message)
        try {
            repeat(3) { assertNull(source.get(bean())) }
            assertEquals("进程已退出不该反复重启", 1, starts.get())
            val error = runCatching { source.catalog("https://host/cat/index.js.md5") }.exceptionOrNull()
            assertNotNull(error)
            assertEquals(message, error?.message)
        } finally {
            source.close()
        }
    }

    @Test
    fun failedStartRollsBackPendingBundle() {
        val runtime = runtime()
        val artifacts = DesktopNodeArtifacts(runtime.cacheRoot) { url ->
            if (url.endsWith(".md5")) md5(NEW_SCRIPT).toByteArray() else null
        }
        val resolved = requireNotNull(DesktopNodeArtifacts.resolve("https://host/cat/index.js.md5"))
        val dir = artifacts.directory(resolved.jsUrl).apply { mkdirs() }
        File(dir, "index.js").writeText(NEW_SCRIPT, Charsets.UTF_8)
        File(dir, ".stamp").writeText(md5(NEW_SCRIPT), Charsets.UTF_8)
        File(dir, ".pending").writeText(md5(NEW_SCRIPT), Charsets.UTF_8)
        File(dir, "previous").mkdirs()
        File(dir, "previous/index.js").writeText(OLD_SCRIPT, Charsets.UTF_8)

        val source = source(
            runtime,
            failure = "node source exited before listening (no port reported, code=1)",
            artifacts = artifacts,
        )
        try {
            assertNull(source.get(bean()))
            assertEquals("启动失败必须回滚到上一版", OLD_SCRIPT, File(dir, "index.js").readText())
            assertFalse("回滚后不得再是 pending", File(dir, ".pending").isFile)
            assertEquals("坏包指纹要记下来", md5(NEW_SCRIPT), File(dir, ".rejected").readText().trim())
        } finally {
            source.close()
        }
    }

    @Test
    fun nonNodeApiReturnsNull() {
        val source = source(runtime())
        try {
            val bean = SourceBean().apply { key = "py_demo"; api = "https://host/spider.py" }
            assertNull(source.get(bean))
            assertEquals(0, starts.get())
        } finally {
            source.close()
        }
    }
}
