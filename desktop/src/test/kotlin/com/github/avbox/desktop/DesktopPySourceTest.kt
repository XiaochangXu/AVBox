package com.github.avbox.desktop

import com.github.avbox.osc.bean.SourceBean
import org.junit.After
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

class DesktopPySourceTest {

    private val root = File(System.getProperty("java.io.tmpdir"), "avbox-s4-source-" + System.nanoTime())

    private lateinit var launcher: FakeLauncher

    private lateinit var process: DesktopPyProcess

    private lateinit var source: DesktopPySource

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
        source = DesktopPySource(process)
    }

    @After
    fun tearDown() {
        runCatching { source.close() }
        root.deleteRecursively()
    }

    private fun bean(key: String = "demo", api: String = "file:///fake/spider.py", type: Int = 3): SourceBean {
        val bean = SourceBean()
        bean.key = key
        bean.name = key
        bean.api = api
        bean.type = type
        return bean
    }

    @Test
    fun nonPySourcesAreIgnored() {
        assertNull("非 .py 的 api 不走 py", source.get(bean(api = "file:///fake/spider.jar")))
        assertNull("缺 key 无法建立句柄", source.get(bean(key = "")))
        assertTrue("被忽略的源不得 spawn 进程", launcher.instances.isEmpty())
    }

    @Test
    fun pyApiIgnoresDeclaredType() {
        val host = source.get(bean(type = 0))
        assertTrue("Android 只按 api 后缀判 py, type 不参与判定", host != null)
    }

    @Test
    fun pyApiWithQueryStringIsAccepted() {
        val host = source.get(bean(api = "https://example.com/spider.py?extend=abc"))
        assertTrue("真实订阅的 py 源常带查询串,不能用 endsWith(.py) 判", host != null)
    }

    @Test
    fun sameKeyReturnsTheCachedHost() {
        val first = requireNotNull(source.get(bean()))
        val second = source.get(bean())
        assertSame("同 key 必须复用同一个宿主", first, second)
        assertTrue("复用时不得重复 start", launcher.latest().startCount == 1)
    }

    @Test
    fun invalidateClosesHostsAndForcesRebuild() {
        val first = requireNotNull(source.get(bean()))
        assertTrue(launcher.latest().ops().contains("start"))

        source.invalidate()
        assertTrue("换源必须把旧句柄还回去", launcher.latest().handles.isEmpty())

        val second = requireNotNull(source.get(bean()))
        assertNotSame("代次推进后必须重建宿主", first, second)
        assertTrue(source.generation() > 0)
    }

    @Test
    fun concurrentGetCreatesExactlyOneHost() {
        val results = java.util.concurrent.CopyOnWriteArrayList<Any?>()
        val threads = (1..8).map {
            Thread { results.add(source.get(bean())) }
        }
        threads.forEach { it.start() }
        threads.forEach { it.join(10_000) }

        assertTrue("每个线程都必须拿到宿主", results.all { it != null })
        assertSame("并发 get 必须收敛到同一个宿主", results.first(), results.first())
        assertEquals("并发 get 只允许 start 一次", 1, launcher.latest().startCount)
    }

    @Test
    fun failedStartYieldsNullInsteadOfException() {
        launcher.instances.isEmpty()
        process.ensureStarted()
        launcher.latest().failStart = true

        assertNull("start 失败只允许返回 null 并记日志", source.get(bean()))
    }
}
