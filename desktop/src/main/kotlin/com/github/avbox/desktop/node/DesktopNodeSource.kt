package com.github.avbox.desktop.node

import com.github.avbox.desktop.DesktopNodeRuntime
import com.github.avbox.osc.bean.SourceBean
import com.github.avbox.osc.sourcedata.ProxyPayload
import com.github.avbox.osc.sourcedata.SpiderHost
import com.github.avbox.osc.util.AppLog
import java.io.Closeable
import java.io.File
import java.net.ServerSocket
import java.net.URI
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs

class DesktopNodeSource(
    private val runtime: DesktopNodeRuntime,
    private val artifacts: DesktopNodeArtifacts = DesktopNodeArtifacts(runtime.cacheRoot),
    private val http: DesktopNodeHttp = DesktopNodeHttp(),
    private val idleTimeoutMs: Long = IDLE_TIMEOUT_MS,
    private val backoffMs: Long = BACKOFF_MS,
    private val bridge: DesktopNodeBridge? = null,
    private val processFactory: (Layout) -> DesktopNodeProcessHandle = { layout ->
        DesktopNodeProcess(
            runtime.nodeExecutable,
            layout.script,
            layout.workingDirectory,
            layout.logFile,
            layout.port,
            layout.bootstrap,
            layout.configFile,
            bridge?.port ?: 0,
            bridge?.bridgeToken.orEmpty(),
            layout.key,
        )
    },
) : Closeable {

    private class Entry(
        val jsUrl: String,
        val dir: File,
        val sites: MutableSet<String>,
        val process: DesktopNodeProcessHandle,
    ) {
        val shape = DesktopNodeRouteShape()

        val restartLock = Any()

        @Volatile
        var generation: Int = 0

        @Volatile
        var consecutiveFailures: Int = 0

        @Volatile
        var circuitUntil: Long = 0

        @Volatile
        var accepted: Boolean = false

        @Volatile
        var rolledBack: Boolean = false

        @Volatile
        var port: Int = 0

        @Volatile
        var failures: Int = 0

        @Volatile
        var retryAt: Long = 0

        @Volatile
        var failure: String? = null

        @Volatile
        var lastUsed: Long = System.currentTimeMillis()
    }

    private val entries = ConcurrentHashMap<String, Entry>()

    private class Slot(val entry: Entry, val host: DesktopNodeSpiderHost)

    private val hosts = ConcurrentHashMap<String, Slot>()

    private val urlLocks = ConcurrentHashMap<String, Any>()

    private val closed = AtomicBoolean(false)

    private val pendingStops = ConcurrentLinkedQueue<DesktopNodeProcessHandle>()

    private val scheduler: ScheduledExecutorService = Executors.newSingleThreadScheduledExecutor { runnable ->
        Thread(runnable, "node-idle").apply { isDaemon = true }
    }

    init {
        scheduler.scheduleWithFixedDelay({ reclaim() }, RECLAIM_INTERVAL_SECONDS, RECLAIM_INTERVAL_SECONDS, TimeUnit.SECONDS)
        Thread({ cleanStaleProcesses() }, "node-stale").apply { isDaemon = true }.start()
        runCatching {
            Runtime.getRuntime().addShutdownHook(Thread({ runCatching { close() } }, "node-source-shutdown"))
        }
    }

    fun get(bean: SourceBean): SpiderHost? {
        val route = DesktopNodeRoute.parse(bean.api)
        val url = DesktopNodeArtifacts.resolve(route?.source ?: bean.api.orEmpty()) ?: return null
        val siteKey = bean.key?.takeIf { it.isNotEmpty() }
            ?: route?.key?.takeIf { it.isNotEmpty() }
            ?: return null
        val entry = ensure(url, siteKey) ?: return null
        entry.lastUsed = System.currentTimeMillis()
        entry.sites.add(siteKey)
        val slotKey = if (route != null) siteKey + "@" + url.jsUrl else siteKey
        val cached = hosts[slotKey]
        if (cached != null && cached.entry === entry) return cached.host
        val host = DesktopNodeSpiderHost(
            http,
            { entry.port },
            siteKey,
            touch = { entry.lastUsed = System.currentTimeMillis() },
            shape = entry.shape,
            routePrefix = route?.path,
            routeQuery = route?.query.orEmpty(),
            ext = bean.ext.orEmpty(),
            hooks = DesktopNodeHostHooks(
                generation = { entry.generation },
                recover = { recover(entry) },
                circuitRemainingMs = { (entry.circuitUntil - System.currentTimeMillis()).coerceAtLeast(0L) },
                onTransportFailure = { noteTransportFailure(entry) },
                onSuccess = {
                    noteSuccess(entry)
                    acceptBundle(entry)
                },
            ),
        )
        hosts[slotKey] = Slot(entry, host)
        return host
    }

    fun catalog(api: String): String? {
        val url = DesktopNodeArtifacts.resolve(api) ?: return null
        val entry = ensure(url, CATALOG_SITE_KEY) ?: throw IllegalStateException(
            entries[url.jsUrl]?.failure
                ?: ("node source unavailable: " + DesktopNodeArtifacts.maskUrl(url.jsUrl)),
        )
        entry.lastUsed = System.currentTimeMillis()
        val payload = http.get(entry.port, CATALOG_PATH, CATALOG_TIMEOUT_MS)
        if (payload.code != HTTP_OK) {
            // 超时/网络抖动也会走到这里，不能凭一次失败就把版本判死（否则会被 .rejected 永久封版）
            AppLog.e(TAG, "node catalog failed: " + api + " code=" + payload.code, null)
            return null
        }
        acceptBundle(entry)
        return String(payload.body, Charsets.UTF_8)
    }

    /** 首次成功响应后才认账；未认账的包一直保留上一版备份，便于回滚。 */
    private fun acceptBundle(entry: Entry) {
        if (entry.accepted) return
        if (!artifacts.accept(entry.dir)) return
        entry.accepted = true
    }

    /** 新包起不来时回滚：同一 md5 不再重下；只有真的恢复出上一版才允许立即重试。 */
    private fun rollbackBundle(entry: Entry): Boolean {
        if (entry.rolledBack || !artifacts.isPending(entry.dir)) return false
        val restored = artifacts.rollback(entry.dir)
        entry.rolledBack = true
        entry.port = 0
        entry.generation++
        runCatching { entry.process.stop() }
        AppLog.e(
            TAG,
            "node bundle rolled back after failure (restored=" + restored + "): " +
                DesktopNodeArtifacts.maskUrl(entry.jsUrl),
            null,
        )
        return restored
    }

    fun preload(beans: List<SourceBean>) {
        val targets = beans.mapNotNull { bean ->
            val route = DesktopNodeRoute.parse(bean.api)
            val url = DesktopNodeArtifacts.resolve(route?.source ?: bean.api.orEmpty()) ?: return@mapNotNull null
            val siteKey = route?.key?.takeIf { it.isNotEmpty() }
                ?: bean.key?.takeIf { it.isNotEmpty() }
                ?: return@mapNotNull null
            url to siteKey
        }.distinctBy { it.first.jsUrl }
        if (targets.isEmpty()) return
        for ((url, siteKey) in targets) {
            Thread {
                if (closed.get()) return@Thread
                runCatching { ensure(url, siteKey) }
            }.apply {
                name = "node-warmup"
                isDaemon = true
            }.start()
        }
    }

    fun proxyLocal(params: Map<String, String>): ProxyPayload? {
        val siteKey = params["siteKey"]?.takeIf { it.isNotEmpty() } ?: hosts.keys.firstOrNull() ?: return null
        return hosts[siteKey]?.host?.proxyLocal(params)
    }

    fun normalizeRuntimeUrl(url: String): String? {
        val uri = runCatching { URI(url) }.getOrNull() ?: return null
        if (uri.port <= 0) return null
        val active = entries.values.firstOrNull { it.port > 0 && it.port == uri.port }?.port ?: return null
        val path = uri.rawPath.orEmpty().ifEmpty { "/" }
        return URI("http", null, LOOPBACK, active, path, uri.rawQuery, null).toString()
    }

    private val pendingCacheRemoval = ConcurrentHashMap.newKeySet<String>()

    fun dropEntry(api: String?) {
        val url = resolveUrl(api) ?: return
        stopEntry(entries.remove(url.jsUrl))
    }

    fun removeCache(api: String?) {
        val url = resolveUrl(api) ?: return
        val entry = entries.remove(url.jsUrl)
        clearEntry(entry)
        if (!pendingCacheRemoval.add(url.jsUrl)) return
        Thread {
            try {
                entry?.let { runCatching { it.process.stop() } }
                synchronized(lockOf(url.jsUrl)) {
                    if (!entries.containsKey(url.jsUrl)) artifacts.remove(url)
                }
            } finally {
                pendingCacheRemoval.remove(url.jsUrl)
            }
        }.apply {
            name = "node-cache-remove"
            isDaemon = true
        }.start()
    }

    private fun resolveUrl(api: String?): DesktopNodeUrl? {
        val text = api.orEmpty()
        val route = DesktopNodeRoute.parse(text)
        return DesktopNodeArtifacts.resolve(route?.source ?: text)
    }

    private fun clearEntry(entry: Entry?) {
        if (entry == null) return
        entry.sites.forEach { siteKey ->
            hosts.remove(siteKey)
            hosts.remove(siteKey + "@" + entry.jsUrl)
        }
        pendingStops.add(entry.process)
    }

    private fun stopEntry(entry: Entry?) {
        if (entry == null) return
        clearEntry(entry)
        Thread { runCatching { entry.process.stop() } }.apply {
            name = "node-entry-stop"
            isDaemon = true
        }.start()
    }

    fun invalidate() {
        hosts.clear()
        val stale = drainEntries()
        if (stale.isEmpty()) return
        stale.forEach { entry -> pendingStops.add(entry.process) }
        Thread {
            stale.forEach { entry -> runCatching { entry.process.stop() } }
        }.apply {
            name = "node-invalidate"
            isDaemon = true
        }.start()
        AppLog.i("node sources invalidated: " + stale.size)
    }

    private fun cleanStaleProcesses() {
        val dirs = runCatching { runtime.cacheRoot.listFiles() }.getOrNull() ?: return
        var removed = 0
        for (dir in dirs) {
            if (!dir.isDirectory) continue
            val pidFile = File(dir, PID_FILE)
            if (!pidFile.isFile) continue
            val lines = runCatching { pidFile.readLines(Charsets.UTF_8) }.getOrNull().orEmpty()
            val pid = lines.getOrNull(0)?.trim()?.toLongOrNull()
            val recordedStart = lines.getOrNull(1)?.trim()?.toLongOrNull() ?: 0L
            val handle = pid?.let { value -> runCatching { ProcessHandle.of(value).orElse(null) }.getOrNull() }
            if (handle == null || !handle.isAlive) {
                runCatching { pidFile.delete() }
                continue
            }
            val command = runCatching { handle.info().command().orElse("") }.getOrDefault("")
            val executable = command.substringAfterLast('\\').substringAfterLast('/')
            val actualStart = runCatching {
                handle.info().startInstant().map { it.toEpochMilli() }.orElse(0L)
            }.getOrDefault(0L)
            val sameProcess = recordedStart <= 0 || actualStart <= 0 || abs(actualStart - recordedStart) <= START_SKEW_MS
            if (!executable.startsWith(NODE_EXECUTABLE, ignoreCase = true) || !sameProcess) {
                runCatching { pidFile.delete() }
                continue
            }
            if (runCatching { handle.destroy() }.getOrDefault(false)) removed++
            runCatching { pidFile.delete() }
        }
        if (removed > 0) AppLog.i("node stale processes cleaned: $removed")
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        scheduler.shutdownNow()
        val active = drainEntries()
        hosts.clear()
        pendingCacheRemoval.clear()
        active.forEach { entry -> runCatching { entry.process.close() } }
        while (true) {
            val pending = pendingStops.poll() ?: break
            runCatching { pending.close() }
        }
    }

    private fun ensure(url: DesktopNodeUrl, siteKey: String): Entry? {
        if (closed.get()) return null
        entries[url.jsUrl]?.let { existing ->
            return if (ready(existing, siteKey)) existing else null
        }
        val entry = synchronized(lockOf(url.jsUrl)) {
            if (closed.get()) return null
            entries[url.jsUrl] ?: createEntry(url)?.also { entries[url.jsUrl] = it }
        } ?: return null
        return if (ready(entry, siteKey)) entry else null
    }

    private fun createEntry(url: DesktopNodeUrl): Entry? {
        val layout = prepare(url) ?: return null
        return Entry(
            jsUrl = url.jsUrl,
            dir = layout.script.parentFile ?: return null,
            sites = ConcurrentHashMap.newKeySet(),
            process = processFactory(layout),
        )
    }

    private fun lockOf(url: String): Any = urlLocks.computeIfAbsent(url) { Any() }

    private fun drainEntries(): List<Entry> {
        val drained = ArrayList<Entry>()
        for (key in entries.keys.toList()) {
            entries.remove(key)?.let { drained.add(it) }
        }
        return drained
    }

    class Layout(
        val script: File,
        val workingDirectory: File,
        val logFile: File,
        val port: Int,
        val bootstrap: File?,
        val configFile: File?,
        val key: String,
    )

    private fun prepare(url: DesktopNodeUrl): Layout? {
        if (!runtime.isAvailable()) {
            AppLog.e(TAG, "node runtime missing, node sources disabled", null)
            return null
        }
        val script = artifacts.ensure(url) ?: run {
            AppLog.e(TAG, "node source unavailable: " + DesktopNodeArtifacts.maskUrl(url.jsUrl), null)
            return null
        }
        val dir = script.parentFile ?: return null
        val workingDirectory = File(dir, WORK_DIRECTORY)
        val logFile = File(runtime.logDir, "node-" + dir.name.take(12) + ".log")
        return Layout(script, workingDirectory, logFile, freePort(), bootstrapFile(), artifacts.configFile(dir), dir.name)
    }

    private fun bootstrapFile(): File? = runCatching {
        val stream = DesktopNodeSource::class.java.classLoader.getResourceAsStream(BOOTSTRAP_RESOURCE) ?: return null
        val bytes = stream.use { it.readBytes() }
        val target = File(runtime.cacheRoot, BOOTSTRAP_FILE)
        target.parentFile?.mkdirs()
        if (!target.isFile || !target.readBytes().contentEquals(bytes)) target.writeBytes(bytes)
        target
    }.getOrNull()

    private fun ready(entry: Entry, siteKey: String): Boolean {
        if (entry.port > 0 && entry.process.isRunning()) {
            if (healthy(entry)) return true
            AppLog.e(TAG, "node source unresponsive, restarting: " + DesktopNodeArtifacts.maskUrl(entry.jsUrl), null)
        }
        if (entry.failures >= MAX_FAILURES) return false
        if (System.currentTimeMillis() < entry.retryAt) return false
        val port = try {
            entry.process.ensurePort()
        } catch (th: Throwable) {
            return noteFailure(entry, th.message.orEmpty(), th)
        }
        if (port <= 0) {
            return noteFailure(entry, "node source did not report a port", null)
        }
        entry.port = port
        entry.generation++
        entry.failures = 0
        entry.retryAt = 0
        entry.failure = null
        return true
    }

    /** 闲置后复用时才探活：明确连不上才算半死，端点不存在（非 bootstrap 源）按存活处理。 */
    private fun healthy(entry: Entry): Boolean {
        if (System.currentTimeMillis() - entry.lastUsed < HEALTH_IDLE_MS) return true
        val state = http.health(entry.port, bridge?.bridgeToken.orEmpty(), HEALTH_TIMEOUT_MS)
        return state != DesktopNodeHealth.Unhealthy
    }

    /** 传输失败自愈：重启进程并让调用方重试一次；entry 已被回收时不重启。 */
    private fun recover(entry: Entry): Int = synchronized(entry.restartLock) {
        if (closed.get() || entries[entry.jsUrl] !== entry) return 0
        val port = try {
            entry.process.ensurePort()
        } catch (th: Throwable) {
            entry.port = 0
            AppLog.e(TAG, "node restart failed: " + DesktopNodeArtifacts.maskUrl(entry.jsUrl) + " -> " + th.message, th)
            return 0
        }
        if (port <= 0) {
            entry.port = 0
            return 0
        }
        entry.port = port
        entry.generation++
        AppLog.i("node source restarted: generation=" + entry.generation + " port=" + port)
        return port
    }

    private fun noteTransportFailure(entry: Entry) {
        val failures = entry.consecutiveFailures + 1
        entry.consecutiveFailures = failures
        if (failures < CIRCUIT_THRESHOLD) return
        entry.consecutiveFailures = 0
        entry.circuitUntil = System.currentTimeMillis() + CIRCUIT_OPEN_MS
        AppLog.e(
            TAG,
            "node circuit open for " + CIRCUIT_OPEN_MS + "ms: " + DesktopNodeArtifacts.maskUrl(entry.jsUrl),
            null,
        )
    }

    private fun noteSuccess(entry: Entry) {
        entry.consecutiveFailures = 0
        entry.circuitUntil = 0
    }

    private fun noteFailure(entry: Entry, message: String, error: Throwable?): Boolean {
        val fatal = message.contains(EXITED_MARK)
        if (fatal && rollbackBundle(entry)) {
            entry.failure = message
            entry.failures = 0
            entry.retryAt = 0
            AppLog.e(TAG, "node source retry with previous bundle: " + DesktopNodeArtifacts.maskUrl(entry.jsUrl), null)
            return false
        }
        entry.failure = message
        entry.failures = if (fatal) MAX_FAILURES else entry.failures + 1
        entry.retryAt = if (fatal) {
            Long.MAX_VALUE
        } else {
            System.currentTimeMillis() + (backoffMs shl (entry.failures - 1).coerceAtMost(MAX_BACKOFF_SHIFT))
        }
        val target = DesktopNodeArtifacts.maskUrl(entry.jsUrl)
        if (fatal) {
            AppLog.e(TAG, "node source exited, disabled: $target -> $message", null)
        } else {
            AppLog.e(TAG, "node start failed (" + entry.failures + "/" + MAX_FAILURES + "): $target -> $message", error)
            if (entry.failures >= MAX_FAILURES) {
                AppLog.e(TAG, "node source disabled: $target", null)
            }
        }
        return false
    }

    private fun reclaim() {
        if (closed.get()) return
        val now = System.currentTimeMillis()
        val stale = entries.entries.filter { (_, entry) ->
            now - entry.lastUsed > idleTimeoutMs
        }
        if (stale.isEmpty()) return
        for ((jsUrl, entry) in stale) {
            if (!entries.remove(jsUrl, entry)) continue
            entry.sites.forEach { siteKey ->
                hosts.remove(siteKey)
                hosts.remove(siteKey + "@" + entry.jsUrl)
            }
            pendingStops.add(entry.process)
            runCatching { entry.process.close() }
            AppLog.i("node source reclaimed: " + jsUrl)
        }
    }

    private fun freePort(): Int = try {
        ServerSocket(0).use { it.localPort }
    } catch (th: Throwable) {
        0
    }

    private companion object {

        private const val TAG = "DesktopNodeSource"

        private const val WORK_DIRECTORY = "data"

        private const val MAX_FAILURES = 3

        private const val MAX_BACKOFF_SHIFT = 4

        private const val BACKOFF_MS = 1_000L



        private const val IDLE_TIMEOUT_MS = 30L * 60 * 1000

        private const val HEALTH_IDLE_MS = 60_000L

        private const val HEALTH_TIMEOUT_MS = 1_000L

        private const val CIRCUIT_THRESHOLD = 3

        private const val CIRCUIT_OPEN_MS = 15_000L

        private const val RECLAIM_INTERVAL_SECONDS = 60L

        private const val PID_FILE = ".pid"

        private const val NODE_EXECUTABLE = "node"

        private const val START_SKEW_MS = 5_000L

        private const val CATALOG_SITE_KEY = "__catalog__"

        private const val CATALOG_PATH = "/config"

        private const val CATALOG_TIMEOUT_MS = 20_000L

        private const val HTTP_OK = 200

        private const val LOOPBACK = "127.0.0.1"

        private const val EXITED_MARK = "exited before listening"

        private const val BOOTSTRAP_RESOURCE = "node/bootstrap.js"

        private const val BOOTSTRAP_FILE = "bootstrap-v1.js"
    }
}

internal object DesktopNodeMarks {
    const val RUNTIME_MISSING = "node runtime missing"
}
