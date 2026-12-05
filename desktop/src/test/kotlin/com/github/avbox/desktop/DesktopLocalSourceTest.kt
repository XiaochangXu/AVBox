package com.github.avbox.desktop

import com.github.avbox.osc.util.MD5
import com.github.avbox.shared.core.PlatformEnv
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

class DesktopLocalSourceTest {

    private val root = File(System.getProperty("java.io.tmpdir"), "avbox-local-source-" + System.nanoTime())

    private val packRoot: File
        get() = File(PlatformEnv.current().files.filesDir, "local-config")

    @Before
    fun setUp() {
        DesktopPlatformEnv.install(root)
    }

    @After
    fun tearDown() {
        root.deleteRecursively()
    }

    private fun packDir(name: String): File {
        val dir = File(packRoot, name)
        assertTrue("建目录失败", dir.mkdirs())
        File(dir, "spider_" + name.take(8) + ".py").writeText("print('x')")
        File(dir, "spider_" + name.take(8) + ".json").writeText("{}")
        return dir
    }

    @Test
    fun removesPackDirForApi() {
        val digest = MD5.encode("C:/source/spider_gulu.py") ?: error("md5 failed")
        val dir = packDir(digest)
        val api = "file://" + File(dir, "spider_" + digest.take(8) + ".py").absolutePath.replace('\\', '/')

        assertTrue(DesktopLocalSource.removeForApi(api))
        assertFalse("副本应被递归删除", dir.exists())
    }

    @Test
    fun removesPackDirForOriginPath() {
        val origin = File(root, "spider_origin.py").apply { writeText("print('origin')") }
        val digest = MD5.encode(origin.absolutePath) ?: error("md5 failed")
        val dir = packDir(digest)

        assertTrue(DesktopLocalSource.removeForOrigin(origin.absolutePath))
        assertFalse(dir.exists())
    }

    @Test
    fun keepsDirectoryWithIllegalPackName() {
        val dir = File(packRoot, "not-a-digest").apply { mkdirs() }
        File(dir, "spider_x.py").writeText("print('x')")
        val api = "file://" + File(dir, "spider_x.py").absolutePath.replace('\\', '/')

        assertFalse(DesktopLocalSource.removeForApi(api))
        assertTrue("非 md5 目录不得删除", dir.exists())
    }

    @Test
    fun keepsDirectoryOutsideLocalConfig() {
        val digest = MD5.encode("outside") ?: error("md5 failed")
        val dir = File(PlatformEnv.current().files.filesDir, digest).apply { mkdirs() }
        File(dir, "spider_x.py").writeText("print('x')")
        val api = "file://" + File(dir, "spider_x.py").absolutePath.replace('\\', '/')

        assertFalse(DesktopLocalSource.removeForApi(api))
        assertTrue(dir.exists())
    }

    @Test
    fun keepsPackDirWithoutSpiderFile() {
        val digest = MD5.encode("empty-pack") ?: error("md5 failed")
        val dir = File(packRoot, digest).apply { mkdirs() }
        File(dir, "readme.txt").writeText("keep")

        assertFalse(DesktopLocalSource.removeForApi("file://" + File(dir, "readme.txt").absolutePath.replace('\\', '/')))
        assertTrue(dir.exists())
    }

    @Test
    fun ignoresRemoteAndNonPyOrigins() {
        assertFalse(DesktopLocalSource.removeForOrigin("https://example.com/spider.py"))
        assertFalse(DesktopLocalSource.removeForOrigin(File(root, "config.json").absolutePath))
        assertFalse(DesktopLocalSource.removeForApi(null))
        assertFalse(DesktopLocalSource.removeForApi("https://example.com/spider.py"))
    }
}
