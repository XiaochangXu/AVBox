package com.github.avbox.desktop

import com.github.avbox.desktop.python.PyClient
import com.github.avbox.desktop.python.PyProcess
import com.github.avbox.desktop.python.PyProcessDeadException
import com.github.avbox.desktop.python.PyReply
import com.github.avbox.desktop.python.PyTimeoutException
import com.github.avbox.osc.util.AppLog
import java.io.Closeable
import java.io.File
import java.util.concurrent.atomic.AtomicLong

fun interface PyProcessLauncher {
    fun launch(): PyProcess
}

class PyStartResult(
    val handle: String,
    val name: String?,
    val dependences: List<String>,
)

class DesktopPyProcess(
    private val launcher: PyProcessLauncher,
    private val pluginCacheDir: File,
    private val pluginRoot: File,
    private val sitesProvider: () -> List<Map<String, Any?>>,
    private val cacheServer: DesktopCacheServer,
    private val startTimeoutMs: Long = START_TIMEOUT_MS,
) : Closeable {

    private val lock = Any()

    private val generation = AtomicLong(0)

    private var client: PyClient? = null

    fun generation(): Long = generation.get()

    fun isRunning(): Boolean = synchronized(lock) { client != null }

    fun proxyBaseUrl(): String = cacheServer.baseUrl()

    fun localServer(): DesktopCacheServer = cacheServer

    fun ensureStarted(): PyClient = synchronized(lock) { ensureClientLocked() }

    fun restart(): PyClient = synchronized(lock) {
        closeClientLocked()
        ensureClientLocked()
    }

    fun kill() {
        synchronized(lock) { closeClientLocked() }
    }

    fun call(op: String, params: Map<String, Any?>, timeoutMs: Long = REQUEST_TIMEOUT_MS): PyReply {
        if (op != OP_PROXY) AppLog.d(TAG, "py call: $op timeout=${timeoutMs}ms")
        val active = ensureStarted()
        try {
            return active.call(op, params, timeoutMs)
        } catch (dead: PyProcessDeadException) {
            kill()
            throw dead
        } catch (timeout: PyTimeoutException) {
            if (op != OP_PROXY) kill()
            throw timeout
        }
    }

    fun startSpider(key: String, plugin: String, extend: String?): PyStartResult? {
        ensureStarted()
        val params = mapOf(
            "key" to key,
            "plugin" to plugin,
            "extend" to (extend ?: ""),
            "cache" to pluginCacheDir.absolutePath,
            "plugin_root" to pluginRoot.absolutePath,
            "proxy" to proxyBaseUrl(),
        )
        val reply = try {
            call("start", params, startTimeoutMs)
        } catch (th: InterruptedException) {
            AppLog.i("py start interrupted: $key")
            Thread.currentThread().interrupt()
            return null
        } catch (th: Exception) {
            AppLog.e(TAG, "py start failed: $key", th)
            return null
        }
        if (!reply.ok) {
            AppLog.e(TAG, "py start rejected: $key ${reply.error}", null)
            return null
        }
        val result = reply.result as? Map<*, *>
        val handle = result?.get("handle") as? String
        if (handle.isNullOrEmpty()) {
            AppLog.e(TAG, "py start returned no handle: $key", null)
            return null
        }
        val name = (result["name"] as? String)?.takeIf { it.isNotEmpty() }
        val dependences = (result["dependences"] as? List<*>)?.mapNotNull { it?.toString() }.orEmpty()
        AppLog.d(TAG, "py start ok: $key -> $handle name=" + name.orEmpty() + " proxy=" + proxyBaseUrl())
        return PyStartResult(handle, name, dependences)
    }

    fun destroySpider(handle: String) {
        if (!isRunning()) return
        runCatching { call("destroy", mapOf("handle" to handle), DESTROY_TIMEOUT_MS) }
    }

    fun refreshConfig() {
        synchronized(lock) {
            val active = client ?: return
            sendConfig(active)
        }
    }

    fun handleCount(): Int? {
        val reply = try {
            call("ping", emptyMap(), PING_TIMEOUT_MS)
        } catch (th: Throwable) {
            return null
        }
        if (!reply.ok) return null
        val result = reply.result as? Map<*, *> ?: return null
        return (result["handles"] as? Number)?.toInt()
    }

    override fun close() {
        synchronized(lock) {
            closeClientLocked()
            cacheServer.close()
        }
    }

    private fun ensureClientLocked(): PyClient {
        val existing = client
        if (existing != null) return existing
        val port = cacheServer.start()
        pluginCacheDir.mkdirs()
        pluginRoot.mkdirs()
        val process = launcher.launch()
        val fresh = PyClient(process)
        client = fresh
        generation.incrementAndGet()
        AppLog.i("py process started, cache port=$port dir=" + pluginCacheDir.absolutePath)
        sendConfig(fresh)
        return fresh
    }

    private fun sendConfig(active: PyClient) {
        val sites = try {
            sitesProvider()
        } catch (th: Throwable) {
            AppLog.e(TAG, "site list unavailable", th)
            emptyList()
        }
        val params = mapOf(
            "sites" to sites,
            "plugin_root" to pluginRoot.absolutePath,
        )
        val reply = try {
            active.call("config", params, CONFIG_TIMEOUT_MS)
        } catch (th: InterruptedException) {
            AppLog.i("py config interrupted")
            Thread.currentThread().interrupt()
            return
        } catch (th: Throwable) {
            AppLog.e(TAG, "py config failed", th)
            return
        }
        if (!reply.ok) AppLog.e(TAG, "py config rejected: ${reply.error}", null)
    }

    private fun closeClientLocked() {
        val active = client ?: return
        client = null
        runCatching { active.close() }
    }

    companion object {

        const val TAG = "DesktopPy"

        const val REQUEST_TIMEOUT_MS = 20_000L

        const val OP_PROXY = "proxy"

        const val PROXY_TIMEOUT_MS = 25_000L

        private const val START_TIMEOUT_MS = 60_000L

        private const val CONFIG_TIMEOUT_MS = 10_000L

        private const val DESTROY_TIMEOUT_MS = 5_000L

        private const val PING_TIMEOUT_MS = 5_000L
    }
}
