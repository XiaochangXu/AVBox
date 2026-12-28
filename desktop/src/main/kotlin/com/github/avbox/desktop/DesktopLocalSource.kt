package com.github.avbox.desktop

import com.github.avbox.osc.util.AppLog
import com.github.avbox.osc.util.MD5
import com.github.avbox.osc.util.PySourcePack
import com.github.avbox.shared.core.PlatformEnv
import java.io.File
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

internal object DesktopLocalSource {

    private const val TAG = "DesktopLocalSource"

    fun packPyTarget(origin: String): String? {
        val file = localFile(origin) ?: return null
        if (!file.isFile || !file.name.lowercase().endsWith(".py")) return null
        val digest = MD5.encode(file.absolutePath) ?: return null
        val dir = File(rootDir(), digest)
        if (!dir.isDirectory && !dir.mkdirs()) return null
        val pyFile = File(dir, "spider_" + digest.take(8) + ".py")
        return try {
            if (pyFile.absolutePath != file.absolutePath) file.copyTo(pyFile, overwrite = true)
            val api = "file://" + pyFile.absolutePath.replace('\\', '/')
            val name = file.name.substringBeforeLast('.').ifBlank { file.name }
            val json = PySourcePack.packLocalFile(api, name, "py_" + digest.take(8))
            val configFile = File(dir, "spider_" + digest.take(8) + ".json")
            configFile.writeText(json, StandardCharsets.UTF_8)
            AppLog.i("$TAG packed py source: " + configFile.absolutePath + " api=" + api)
            configFile.absolutePath
        } catch (th: Throwable) {
            AppLog.e(TAG, th)
            null
        }
    }

    fun existingPyPack(origin: String): String? {
        val file = localFile(origin) ?: return null
        if (!file.name.lowercase().endsWith(".py")) return null
        val digest = MD5.encode(file.absolutePath) ?: return null
        val configFile = File(File(rootDir(), digest), "spider_" + digest.take(8) + ".json")
        if (!configFile.isFile) return null
        AppLog.i("$TAG reuse py pack: " + configFile.absolutePath)
        return configFile.absolutePath
    }

    fun removeForOrigin(origin: String): Boolean {
        val file = localFile(origin) ?: return false
        if (!file.name.lowercase().endsWith(".py")) return false
        val digest = MD5.encode(file.absolutePath) ?: return false
        return deletePack(File(rootDir(), digest))
    }

    fun removeForApi(api: String?): Boolean {
        val text = api?.trim().orEmpty()
        if (!text.startsWith("file://")) return false
        val file = fileFromFileUrl(text) ?: return false
        val dir = file.absoluteFile.parentFile ?: return false
        return deletePack(dir)
    }

    private fun deletePack(dir: File): Boolean {
        val root = rootDir().absoluteFile
        val target = dir.absoluteFile
        if (target.parentFile != root) return false
        if (!isPackName(target.name)) return false
        if (!target.isDirectory) return false
        val hasSpider = target.listFiles()?.any { it.isFile && it.name.startsWith("spider_") } == true
        if (!hasSpider) return false
        val removed = target.deleteRecursively()
        AppLog.i("$TAG remove pack: " + target.absolutePath + " ok=" + removed)
        return removed
    }

    private fun rootDir(): File = File(PlatformEnv.current().files.filesDir, "local-config")

    private fun isPackName(name: String): Boolean =
        name.length == 32 && name.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }

    private fun localFile(origin: String): File? {
        val text = origin.trim()
        if (text.isEmpty()) return null
        return when {
            text.startsWith("file://") -> fileFromFileUrl(text)
            text.contains("://") -> null
            else -> File(text)
        }
    }

    private fun fileFromFileUrl(text: String): File? {
        val body = text.removePrefix("file://").removePrefix("/")
        if (body.isEmpty()) return null
        return try {
            File(URLDecoder.decode(body, "UTF-8"))
        } catch (th: Throwable) {
            null
        }
    }
}
