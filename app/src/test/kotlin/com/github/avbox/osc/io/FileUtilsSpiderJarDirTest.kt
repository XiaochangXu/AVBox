package com.github.avbox.osc.io

import com.github.avbox.shared.core.AppFiles
import com.github.avbox.shared.core.KeyValueStore
import com.github.avbox.shared.core.Logger
import com.github.avbox.shared.core.PlatformEnv
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class FileUtilsSpiderJarDirTest {

    @Test
    fun spiderJarDir_isDirectlyInsideCacheDir() {
        val root = tempRoot()
        try {
            install(root)
            val dir = FileUtils.spiderJarDir()
            assertEquals(File(root, "cache/csp").absolutePath, dir.absolutePath)
            assertEquals(File(root, "cache").absolutePath, dir.parentFile?.absolutePath)
            assertTrue(dir.isDirectory)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun clearSpiderCacheFiles_removesJarUnderCacheDir() {
        val root = tempRoot()
        try {
            install(root)
            val jar = File(FileUtils.spiderJarDir(), "abc.jar")
            jar.writeText("x")
            FileUtils.clearSpiderCacheFiles()
            assertFalse(jar.exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun clearCache_removesSpiderJar() {
        val root = tempRoot()
        try {
            install(root)
            val jar = File(FileUtils.spiderJarDir(), "abc.jar")
            jar.writeText("x")
            FileUtils.clearCache()
            assertFalse(jar.exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun cacheSize_countsJarUnderCacheDir() {
        val root = tempRoot()
        try {
            install(root)
            val before = FileUtils.cacheSize()
            File(FileUtils.spiderJarDir(), "abc.jar").writeBytes(ByteArray(4096) { 1 })
            assertTrue(FileUtils.cacheSize() - before >= 4096)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun clearCache_keepsCoilImageDir() {
        val root = tempRoot()
        try {
            install(root)
            val imageDir = File(root, "cache/image").apply { mkdirs() }
            val cached = File(imageDir, "a.jpg")
            cached.writeBytes(ByteArray(1024) { 1 })
            val other = File(root, "cache/other.tmp")
            other.writeText("x")
            FileUtils.clearCache()
            assertTrue("Coil 磁盘缓存目录只能由 VodImages.clearDiskCache() 清理", cached.exists())
            assertTrue(imageDir.isDirectory)
            assertFalse(other.exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun cacheSize_countsCoilImageDir() {
        val root = tempRoot()
        try {
            install(root)
            val before = FileUtils.cacheSize()
            val imageDir = File(root, "cache/image").apply { mkdirs() }
            File(imageDir, "a.jpg").writeBytes(ByteArray(4096) { 1 })
            assertTrue(FileUtils.cacheSize() - before >= 4096)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun cacheSize_ignoresMetadataFiles() {
        val root = tempRoot()
        try {
            install(root)
            val imageDir = File(root, "cache/image").apply { mkdirs() }
            File(imageDir, "journal").writeBytes(ByteArray(8192) { 1 })
            File(root, "cache/proc_auxv").writeBytes(ByteArray(336) { 1 })
            assertEquals("journal / proc_auxv 属元数据，清缓存后仍在，不得计入体积", 0L, FileUtils.cacheSize())
        } finally {
            root.deleteRecursively()
        }
    }

    private fun tempRoot(): File =
        File(System.getProperty("java.io.tmpdir"), "avbox-spider-jar-" + System.nanoTime())

    private fun install(root: File) {
        val cache = File(root, "cache").apply { mkdirs() }
        val files = File(root, "files").apply { mkdirs() }
        PlatformEnv.install(object : PlatformEnv {
            override val files: AppFiles = object : AppFiles {
                override val filesDir: String = files.absolutePath
                override val cacheDir: String = cache.absolutePath
                override val externalFilesDir: String? = null
                override val externalCacheDir: String? = null
                override val externalStorageRoot: String = root.absolutePath
            }

            override val store: KeyValueStore = object : KeyValueStore {
                override fun encode(key: String, value: String): Boolean = true
                override fun decodeString(key: String): String? = null
                override fun containsKey(key: String): Boolean = false
                override fun removeValueForKey(key: String) {}
                override fun allKeys(): Array<String>? = null
            }

            override val logger: Logger = object : Logger {
                override val debug: Boolean = false
                override fun i(msg: String?) {}
                override fun d(msg: String?) {}
                override fun d(tag: String?, msg: String?) {}
                override fun e(msg: String?) {}
                override fun e(msg: String?, tr: Throwable?) {}
                override fun e(tag: String?, msg: String?, tr: Throwable?) {}
            }

            override val smallestWidthDp: Int = 360
        })
    }
}
