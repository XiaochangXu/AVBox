package com.github.avbox.desktop

import com.github.avbox.shared.core.PlatformEnv
import java.io.File
import java.util.Locale

internal object DesktopCacheCleaner {

    private val keepNames = setOf("node", "dohcache")

    private const val KIB = 1024L

    private const val MIB = KIB * 1024

    private const val GIB = MIB * 1024

    fun size(): Long {
        val root = File(PlatformEnv.current().files.cacheDir)
        val children = root.listFiles() ?: return DesktopImageLoader.legacyDiskCacheSize()
        return children.filterNot { it.name in keepNames }.sumOf { sizeOf(it) } +
            DesktopImageLoader.legacyDiskCacheSize()
    }

    fun clear() {
        DesktopImageLoader.clearDiskCache()
        val root = File(PlatformEnv.current().files.cacheDir)
        (root.listFiles() ?: return).filterNot { it.name in keepNames }.forEach { clearContent(it) }
    }

    fun format(bytes: Long): String = when {
        bytes <= 0L -> "0KB"
        bytes < MIB -> maxOf(1L, bytes / KIB).toString() + "KB"
        bytes < GIB -> String.format(Locale.US, "%.1fMB", bytes / MIB.toDouble())
        else -> String.format(Locale.US, "%.2fGB", bytes / GIB.toDouble())
    }

    private fun sizeOf(file: File): Long {
        if (file.isFile) return file.length()
        val children = file.listFiles() ?: return 0L
        return children.sumOf { sizeOf(it) }
    }

    private fun clearContent(file: File) {
        if (file.isDirectory) {
            file.listFiles()?.forEach { clearContent(it) }
            return
        }
        runCatching { file.delete() }
    }
}
