package com.github.avbox.desktop

import com.github.avbox.osc.net.HttpClients
import com.github.avbox.osc.util.AppLog
import com.github.avbox.osc.util.MD5
import com.github.avbox.shared.core.PlatformEnv

import okhttp3.Request

import java.io.File
import java.util.regex.Pattern

class DesktopModuleSource {

    private val urlJoin = Pattern.compile("^http.*\\.(js|txt|json)", Pattern.MULTILINE or Pattern.CASE_INSENSITIVE)

    private val reported = HashSet<String>()

    private val loader = DesktopModuleSource::class.java.classLoader

    private val cacheDir: File by lazy {
        File(PlatformEnv.current().files.cacheDir, "js-module").apply { mkdirs() }
    }

    fun load(name: String): String? {
        val normalized = normalize(name)
        AppLog.i("echo-loadModule $normalized")
        return try {
            when {
                urlJoin.matcher(normalized).find() -> loadRemote(normalized)
                normalized.startsWith("assets://") -> loadResource(normalized.substring(9))
                else -> loadResource("js/lib/$normalized") ?: unsupported(normalized)
            }
        } catch (th: Throwable) {
            AppLog.e("DesktopModuleSource", th)
            null
        }
    }

    fun cacheBytecode(name: String, bytecode: ByteArray) {
        synchronized(reported) {
            if (reported.add("bytecode:$name")) AppLog.i("module bytecode cache ignored on desktop: $name")
        }
    }

    private fun normalize(name: String): String = when {
        name.contains("gbk.js") -> "gbk.js"
        name.contains("模板.js") -> "模板.js"
        name.contains("cat.js") -> "cat.js"
        else -> name
    }

    private fun loadRemote(url: String): String? {
        val key = MD5.encode(url) ?: return null
        val file = File(cacheDir, key)
        if (file.isFile && System.currentTimeMillis() - file.lastModified() < CACHE_TTL_MS) {
            return file.readText()
        }
        val client = HttpClients.defaultClient ?: return null
        client.newCall(Request.Builder().url(url).build()).execute().use { response ->
            if (!response.isSuccessful) {
                AppLog.i("module source http ${response.code}: $url")
                return null
            }
            val body = response.body?.string() ?: return null
            file.writeText(body)
            return body
        }
    }

    private fun loadResource(path: String): String? =
        loader.getResourceAsStream(path)?.use { it.readBytes().toString(Charsets.UTF_8) }

    private fun unsupported(name: String): String? {
        synchronized(reported) {
            if (reported.add(name)) AppLog.i("module source unsupported: $name")
        }
        return null
    }

    private companion object {
        private const val CACHE_TTL_MS = 604_800_000L
    }
}
