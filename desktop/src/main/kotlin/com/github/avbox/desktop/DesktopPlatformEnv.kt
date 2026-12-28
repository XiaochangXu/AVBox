package com.github.avbox.desktop

import com.github.avbox.shared.core.AppFiles
import com.github.avbox.shared.core.KeyValueStore
import com.github.avbox.shared.core.Logger
import com.github.avbox.shared.core.PlatformEnv
import java.awt.GraphicsEnvironment
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Properties
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

class DesktopPlatformEnv private constructor(
    override val files: AppFiles,
    override val store: KeyValueStore,
    override val logger: Logger,
    override val smallestWidthDp: Int,
) : PlatformEnv {

    companion object {

        private const val DEFAULT_SMALLEST_WIDTH_DP = 1280

        fun install(root: File = File(System.getProperty("user.home"), ".avbox")) {
            val absoluteRoot = root.absoluteFile
            val logger = DesktopLogger(File(absoluteRoot, "logs"))
            PlatformEnv.install(
                DesktopPlatformEnv(
                    files = DesktopFiles(absoluteRoot),
                    store = PropertiesStore(File(absoluteRoot, "kv.properties")),
                    logger = logger,
                    smallestWidthDp = smallestScreenWidthDp(),
                ),
            )
        }

        private fun smallestScreenWidthDp(): Int {
            val bounds = try {
                GraphicsEnvironment.getLocalGraphicsEnvironment()
                    .defaultScreenDevice
                    .defaultConfiguration
                    .bounds
            } catch (e: Throwable) {
                null
            }
            val width = bounds?.width ?: return DEFAULT_SMALLEST_WIDTH_DP
            val height = bounds.height
            return if (width <= 0 || height <= 0) DEFAULT_SMALLEST_WIDTH_DP else minOf(width, height)
        }
    }
}

private class DesktopFiles(root: File) : AppFiles {

    override val filesDir: String = ensure(File(root, "files"))

    override val cacheDir: String = ensure(File(root, "cache"))

    override val externalFilesDir: String = ensure(File(root, "external-files"))

    override val externalCacheDir: String = ensure(File(root, "external-cache"))

    override val externalStorageRoot: String = ensure(File(root, "storage"))

    private fun ensure(dir: File): String {
        dir.mkdirs()
        return dir.absolutePath
    }
}

private class PropertiesStore(private val file: File) : KeyValueStore {

    private val properties = Properties()

    private val flushLock = Any()

    private val pending = AtomicBoolean(false)

    private val flusher = ScheduledThreadPoolExecutor(1) { runnable ->
        Thread(runnable, "desktop-kv-flush").apply { isDaemon = true }
    }

    init {
        if (file.isFile) file.inputStream().use { properties.load(it) }
        Runtime.getRuntime().addShutdownHook(Thread({ flushNow() }, "desktop-kv-flush-exit"))
    }

    override fun encode(key: String, value: String): Boolean {
        synchronized(properties) { properties.setProperty(key, value) }
        flushNow()
        return true
    }

    override fun decodeString(key: String): String? = synchronized(properties) {
        properties.getProperty(key)
    }

    override fun containsKey(key: String): Boolean = synchronized(properties) {
        properties.containsKey(key)
    }

    override fun removeValueForKey(key: String) {
        synchronized(properties) { properties.remove(key) }
        scheduleFlush()
    }

    override fun allKeys(): Array<String>? = synchronized(properties) {
        properties.stringPropertyNames().toTypedArray()
    }

    private fun scheduleFlush() {
        if (!pending.compareAndSet(false, true)) return
        runCatching {
            flusher.schedule(
                {
                    pending.set(false)
                    flushNow()
                },
                FLUSH_DELAY_MS,
                TimeUnit.MILLISECONDS,
            )
        }.onFailure { pending.set(false) }
    }

    private fun flushNow() {
        synchronized(flushLock) {
            val bytes = synchronized(properties) {
                val out = ByteArrayOutputStream()
                properties.store(out, "AVBox desktop kv")
                out.toByteArray()
            }
            runCatching {
                file.parentFile?.mkdirs()
                file.writeBytes(bytes)
            }
        }
    }

    private companion object {
        private const val FLUSH_DELAY_MS = 300L
    }
}

private class DesktopLogger(private val logDir: File) : Logger {

    private val logFile = File(logDir, "desktop.log")

    override val debug: Boolean get() = desktopDebugEnabled

    override fun i(msg: String?) = append("I", msg, null)

    override fun d(msg: String?) = append("D", msg, null)

    override fun d(tag: String?, msg: String?) = append("D", "$tag: $msg", null)

    override fun e(msg: String?) = append("E", msg, null)

    override fun e(msg: String?, tr: Throwable?) = append("E", msg, tr)

    override fun e(tag: String?, msg: String?, tr: Throwable?) = append("E", "$tag: $msg", tr)

    private fun append(level: String, message: String?, throwable: Throwable?) {
        if (level == "E") {
            if (!DesktopLog.errorEnabled()) return
        } else if (!DesktopLog.infoEnabled()) {
            return
        }
        val line = "$level ${System.currentTimeMillis()} ${message ?: ""}"
        synchronized(this) {
            System.out.println(line)
            if (throwable != null) throwable.printStackTrace()
            logDir.mkdirs()
            rotateIfNeeded()
            logFile.appendText(line + "\n")
            if (throwable != null) logFile.appendText(throwable.stackTraceToString() + "\n")
        }
    }

    private fun rotateIfNeeded() {
        if (logFile.length() < MAX_LOG_BYTES) return
        val backup = File(logDir, logFile.name + ".1")
        if (backup.exists()) backup.delete()
        logFile.renameTo(backup)
    }
}

internal val desktopDebugEnabled: Boolean
    get() = DesktopLog.infoEnabled()

private const val MAX_LOG_BYTES = 8L * 1024 * 1024
