package com.github.avbox.desktop.node

import com.github.avbox.desktop.DesktopNodeRuntime
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.util.concurrent.Callable
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit

class DesktopNodeProcessTest {

    private val root = File(System.getProperty("java.io.tmpdir"), "avbox-node-process-" + System.nanoTime())

    private lateinit var node: File

    @Before
    fun setUp() {
        node = findNode()
        assumeTrue("node 运行时不在此环境，跳过进程层用例", node.isFile)
        root.mkdirs()
    }

    @After
    fun tearDown() {
        root.deleteRecursively()
    }

    @Test(timeout = 60_000)
    fun parsesListeningLineAndKeepsPort() {
        val script = File(root, "probe.js")
        script.writeText(
            """
            const http = require('http');
            const server = http.createServer(function (req, res) { res.end('ok'); });
            server.listen(0, function () {
                console.log('CatVodSpiderios listening on http://127.0.0.1:' + server.address().port);
            });
            """.trimIndent(),
        )
        val log = File(root, "node.log")
        val process = DesktopNodeProcess(node, script, File(root, "data"), log, 0)
        try {
            val port = process.ensurePort(40_000)
            assertTrue("必须解析出监听端口", port > 0)
            assertTrue("端口就绪后必须报告运行中", process.isRunning())
            assertTrue("端口行必须落日志", log.readText(Charsets.UTF_8).contains("listening"))
            assertTrue("重复调用不得重启进程", process.ensurePort(5_000) == port)
        } finally {
            process.close()
        }
    }

    @Test(timeout = 120_000)
    fun bundleExportingStartIsBootstrapped() {
        val bootstrap = File(root, "bootstrap.js")
        val stream = requireNotNull(javaClass.classLoader.getResourceAsStream("node/bootstrap.js")) {
            "缺少 node/bootstrap.js 资源"
        }
        bootstrap.writeBytes(stream.use { it.readBytes() })
        val dir = File(root, "bundle").apply { mkdirs() }
        val script = File(dir, "index.js")
        script.writeText(
            """
            module.exports = {
                start: async function (config) {
                    const http = require('http')
                    const server = globalThis.catServerFactory(function (req, res) { res.end('ok') })
                    await new Promise(function (resolve) { server.listen(resolve) })
                }
            }
            """.trimIndent(),
        )
        val config = File(dir, "config.js").apply { writeText("module.exports = {}") }
        val process = DesktopNodeProcess(node, script, File(dir, "data"), File(root, "bundle.log"), 0, bootstrap, config)
        try {
            val port = process.ensurePort(60_000)
            assertTrue("导出 start() 的 bundle 必须能启动并报端口", port > 0)
            assertTrue("启动后必须报告运行中", process.isRunning())
        } finally {
            process.close()
        }
    }

    @Test(timeout = 60_000)
    fun stopDuringPortWaitFailsFast() {
        val script = File(root, "silent.js")
        script.writeText("setInterval(function () {}, 1000);")
        val process = DesktopNodeProcess(node, script, File(root, "data"), File(root, "node.log"), 0)
        val executor = Executors.newSingleThreadExecutor()
        try {
            val future: Future<Int> = executor.submit(Callable { process.ensurePort(45_000) })
            Thread.sleep(1_500)
            val started = System.currentTimeMillis()
            process.stop()
            var failed = false
            try {
                future.get(10, TimeUnit.SECONDS)
            } catch (expected: ExecutionException) {
                failed = true
                assertTrue("失败原因应说明未拿到端口", expected.cause?.message.orEmpty().contains("port"))
            }
            assertTrue("停止后等待必须中止", failed)
            assertTrue("必须及时返回", System.currentTimeMillis() - started < 10_000)
        } finally {
            executor.shutdownNow()
            process.close()
        }
    }

    @Test(timeout = 90_000)
    fun staleProcessUnderCacheRootIsCleanedOnStartup() {
        val cacheRoot = File(root, "cache")
        val script = File(cacheRoot, "abc123/index.js")
        script.parentFile.mkdirs()
        script.writeText(
            """
            const http = require('http');
            const server = http.createServer(function (req, res) { res.end('ok'); });
            server.listen(0, function () {
                console.log('listening on http://127.0.0.1:' + server.address().port);
            });
            """.trimIndent(),
        )
        val process = DesktopNodeProcess(node, script, File(cacheRoot, "abc123/data"), File(root, "stale.log"), 0)
        try {
            assertTrue("前置：残留进程必须已就绪", process.ensurePort(40_000) > 0)
            val source = DesktopNodeSource(
                DesktopNodeRuntime(node, cacheRoot, File(root, "logs")),
                DesktopNodeArtifacts(cacheRoot) { null },
            )
            try {
                var cleaned = false
                for (index in 0 until 20) {
                    Thread.sleep(500)
                    if (!process.isRunning()) {
                        cleaned = true
                        break
                    }
                }
                assertTrue("缓存目录下的残留 node 进程必须被清理", cleaned)
            } finally {
                source.close()
            }
        } finally {
            process.close()
        }
    }

    @Test(timeout = 90_000)
    fun stopDoesNotClearAnotherProcessPidRecord() {
        val dir = File(root, "cache/dup")
        val script = File(dir, "index.js")
        script.parentFile.mkdirs()
        script.writeText(
            """
            const http = require('http');
            const server = http.createServer(function (req, res) { res.end('ok'); });
            server.listen(0, function () {
                console.log('listening on http://127.0.0.1:' + server.address().port);
            });
            """.trimIndent(),
        )
        val pidFile = File(dir, ".pid")
        val first = DesktopNodeProcess(node, script, File(dir, "data"), File(root, "a.log"), 0)
        val second = DesktopNodeProcess(node, script, File(dir, "data"), File(root, "b.log"), 0)
        try {
            assertTrue(first.ensurePort(40_000) > 0)
            assertTrue(second.ensurePort(40_000) > 0)
            val recorded = pidFile.readLines(Charsets.UTF_8).firstOrNull()?.trim()
            assertTrue("新进程必须写入自己的 pid", recorded != null && recorded.isNotEmpty())
            first.stop()
            assertEquals(
                "停旧进程不得删掉新进程的 pid 记录",
                recorded,
                pidFile.readLines(Charsets.UTF_8).firstOrNull()?.trim(),
            )
        } finally {
            second.close()
            first.close()
        }
    }

    private fun findNode(): File {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (dir != null) {
            val candidate = File(dir, "desktop/runtime/node/node.exe")
            if (candidate.isFile) return candidate
            dir = dir.parentFile
        }
        return File("desktop/runtime/node/node.exe")
    }
}
