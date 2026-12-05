package com.github.avbox.desktop

import com.github.avbox.osc.sourcedata.ProxyPayload
import com.github.avbox.osc.util.AppLog
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.io.Closeable
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.URLDecoder
import java.security.MessageDigest
import java.util.concurrent.Executors

class DesktopCacheServer(
    private val root: File,
    private val preferredPort: Int = DEFAULT_PORT,
) : Closeable {

    private val lock = Any()

    private val proxyCacheLock = Any()

    private val proxyCache = object : LinkedHashMap<String, ProxyPayload>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ProxyPayload>): Boolean = size > PROXY_CACHE_ENTRIES
    }

    private var server: HttpServer? = null

    @Volatile
    var port: Int = 0
        private set

    @Volatile
    var proxy: ((Map<String, String>) -> ProxyPayload?)? = null

    fun start(): Int {
        if (server != null) return port
        root.mkdirs()
        val bindAddress = InetSocketAddress(InetAddress.getLoopbackAddress(), preferredPort)
        val instance = try {
            HttpServer.create(bindAddress, 0)
        } catch (th: Exception) {
            HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
        }
        instance.createContext("/cache") { exchange -> handle(exchange) }
        instance.createContext("/") { exchange -> handleProxy(exchange) }
        instance.executor = Executors.newFixedThreadPool(SERVER_THREADS) { runnable ->
            Thread(runnable, "desktop-cache").apply { isDaemon = true }
        }
        instance.start()
        server = instance
        port = instance.address.port
        return port
    }

    fun baseUrl(): String = "http://127.0.0.1:$port"

    override fun close() {
        server?.stop(0)
        server = null
    }

    private fun handleProxy(exchange: HttpExchange) {
        try {
            val provider = proxy
            if (provider == null) {
                respondPlain(exchange, 502, "proxy disabled")
                return
            }
            val params = LinkedHashMap<String, String>()
            parseQuery(exchange.requestURI.rawQuery, params)
            if (exchange.requestMethod.equals("POST", ignoreCase = true)) {
                parseForm(exchange.requestBody.readBytes().toString(Charsets.UTF_8), params)
            }
            val cacheKey = proxyCacheKey(params)
            val cached = cacheGet(cacheKey)
            val payload = cached ?: try {
                provider(params)?.also { fresh ->
                    if (fresh.status in 200..299 && fresh.body.isNotEmpty()) cachePut(cacheKey, fresh)
                }
            } catch (th: Throwable) {
                AppLog.e(TAG, "proxy dispatch failed", th)
                null
            }
            if (payload == null) {
                AppLog.i("echo--proxy-miss: " + params.entries.joinToString("&") { it.key + "=" + it.value.take(120) })
                respondPlain(exchange, 404, "")
                return
            }
            if (payload.status >= 400) {
                val head = runCatching {
                    payload.body.decodeToString(0, minOf(payload.body.size, 400))
                        .take(200)
                        .replace('\n', ' ')
                        .replace('\r', ' ')
                }.getOrDefault("")
                AppLog.d(TAG, "proxy " + payload.status + " " + payload.body.size + "B cache=" + (cached != null) + " body=" + head)
            }
            val mime = payload.mime.ifEmpty { "application/octet-stream" }
            exchange.responseHeaders.add("Content-Type", mime)
            payload.headers?.forEach { (name, value) ->
                if (name.isNotEmpty() && value.isNotEmpty()) exchange.responseHeaders.add(name, value)
            }
            if (payload.body.isNotEmpty()) exchange.responseHeaders.add("Cache-Control", "public, max-age=3600")
            val status = payload.status.coerceIn(100, 599)
            if (payload.body.isEmpty()) {
                exchange.sendResponseHeaders(status, -1)
                return
            }
            exchange.sendResponseHeaders(status, payload.body.size.toLong())
            try {
                exchange.responseBody.use { it.write(payload.body) }
            } catch (aborted: java.io.IOException) {
                AppLog.d(TAG, "proxy client aborted")
            }
        } catch (th: Throwable) {
            AppLog.e(TAG, "proxy response failed", th)
        } finally {
            exchange.close()
        }
    }

    private fun proxyCacheKey(params: Map<String, String>): String {
        val sorted = params.entries.sortedBy { it.key }
        return sorted.joinToString("&") { it.key + "=" + it.value }
    }

    private fun cacheGet(key: String): ProxyPayload? {
        synchronized(proxyCacheLock) { return proxyCache[key] }
    }

    private fun cachePut(key: String, payload: ProxyPayload) {
        synchronized(proxyCacheLock) {
            proxyCache[key] = payload
        }
    }

    private fun respondPlain(exchange: HttpExchange, status: Int, body: String) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        exchange.responseHeaders.add("Content-Type", "text/plain; charset=utf-8")
        exchange.sendResponseHeaders(status, if (bytes.isEmpty()) -1 else bytes.size.toLong())
        if (bytes.isNotEmpty()) exchange.responseBody.use { it.write(bytes) }
    }

    private fun handle(exchange: HttpExchange) {
        try {
            val params = HashMap<String, String>()
            parseQuery(exchange.requestURI.rawQuery, params)
            if (exchange.requestMethod.equals("POST", ignoreCase = true)) {
                parseForm(exchange.requestBody.readBytes().toString(Charsets.UTF_8), params)
            }
            val action = params["do"]
            val key = params["key"]
            if (key.isNullOrEmpty()) {
                respond(exchange, "")
                return
            }
            val cacheKey = cacheKey(params["rule"], key)
            when (action) {
                "get" -> respond(exchange, read(cacheKey))
                "set" -> {
                    write(cacheKey, params["value"] ?: "")
                    respond(exchange, "OK")
                }
                "del" -> {
                    delete(cacheKey)
                    respond(exchange, "OK")
                }
                else -> respond(exchange, "OK")
            }
        } catch (th: Throwable) {
            try {
                respond(exchange, "OK")
            } catch (ignored: Throwable) {
                exchange.close()
            }
        } finally {
            exchange.close()
        }
    }

    private fun respond(exchange: HttpExchange, body: String) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        exchange.responseHeaders.add("Content-Type", "text/plain; charset=utf-8")
        exchange.sendResponseHeaders(200, bytes.size.toLong())
        exchange.responseBody.use { it.write(bytes) }
    }

    private fun cacheKey(rule: String?, key: String): String {
        return "cache_" + (if (rule.isNullOrEmpty()) "" else rule + "_") + key
    }

    private fun fileOf(cacheKey: String): File {
        val digest = MessageDigest.getInstance("SHA-256").digest(cacheKey.toByteArray(Charsets.UTF_8))
        val name = digest.joinToString("") { "%02x".format(it) }
        return File(root, name)
    }

    private fun read(cacheKey: String): String {
        synchronized(lock) {
            val file = fileOf(cacheKey)
            if (!file.isFile) return ""
            return try {
                file.readText(Charsets.UTF_8)
            } catch (th: Throwable) {
                ""
            }
        }
    }

    private fun write(cacheKey: String, value: String) {
        synchronized(lock) {
            val target = fileOf(cacheKey)
            val tmp = File(target.parentFile, target.name + ".tmp")
            tmp.writeText(value, Charsets.UTF_8)
            if (!tmp.renameTo(target)) {
                target.delete()
                tmp.renameTo(target)
            }
        }
    }

    private fun delete(cacheKey: String) {
        synchronized(lock) {
            fileOf(cacheKey).delete()
        }
    }

    private fun parseQuery(rawQuery: String?, params: HashMap<String, String>) {
        if (rawQuery.isNullOrEmpty()) return
        for (pair in rawQuery.split("&")) {
            if (pair.isEmpty()) continue
            val index = pair.indexOf('=')
            if (index < 0) {
                params[decode(pair)] = ""
            } else {
                params[decode(pair.substring(0, index))] = decode(pair.substring(index + 1))
            }
        }
    }

    private fun parseForm(body: String, params: HashMap<String, String>) {
        if (body.isEmpty()) return
        for (pair in body.split("&")) {
            if (pair.isEmpty()) continue
            val index = pair.indexOf('=')
            if (index < 0) {
                params[decode(pair)] = ""
            } else {
                params[decode(pair.substring(0, index))] = decode(pair.substring(index + 1))
            }
        }
    }

    private fun decode(text: String): String {
        return try {
            URLDecoder.decode(text, "UTF-8")
        } catch (th: Throwable) {
            text
        }
    }

    companion object {
        const val DEFAULT_PORT = 9978
        private const val SERVER_THREADS = 8
        private const val PROXY_CACHE_ENTRIES = 128
        private const val TAG = "DesktopCacheServer"
    }
}
