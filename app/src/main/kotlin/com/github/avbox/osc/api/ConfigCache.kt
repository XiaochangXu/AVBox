package com.github.avbox.osc.api

import com.github.avbox.osc.io.FileUtils
import com.github.avbox.osc.util.AppContextHolder
import com.github.avbox.osc.util.MD5

import java.io.BufferedReader
import java.io.File
import java.io.FileInputStream
import java.io.InputStreamReader

internal class ConfigCache {
    fun file(apiUrl: String): File {
        val app = requireNotNull(AppContextHolder.context()) { "app instance not ready" }
        return File(app.getFilesDir().getAbsolutePath() + "/" + MD5.encode(apiUrl))
    }

    fun fileOrNull(apiUrl: String): File? {
        val app = AppContextHolder.context() ?: return null
        return File(app.getFilesDir().getAbsolutePath() + "/" + MD5.encode(apiUrl))
    }

    fun read(f: File): String {
        BufferedReader(InputStreamReader(FileInputStream(f), "UTF-8")).use { bReader ->
            val sb = StringBuilder()
            var s: String? = bReader.readLine()
            while (s != null) {
                sb.append(s + "\n")
                s = bReader.readLine()
            }
            return sb.toString()
        }
    }

    fun restore(apiUrl: String, body: String) {
        if (body.isEmpty()) return
        val target = fileOrNull(apiUrl) ?: return
        FileUtils.saveCache(target, body)
    }
}
