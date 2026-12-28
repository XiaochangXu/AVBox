package com.github.avbox.desktop.node

import com.github.avbox.osc.util.AppLog
import java.io.File
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

class DesktopNodeProcess(
    private val nodeExecutable: File,
    private val script: File,
    private val workingDirectory: File,
    private val logFile: File,
    private val preferredPort: Int,
    private val bootstrap: File? = null,
    private val configFile: File? = null,
    private val bridgePort: Int = 0,
    private val bridgeToken: String = "",
    private val nodeKey: String = "",
) : DesktopNodeProcessHandle {

    private val startLock = Any()

    private val stateLock = Any()

    private var process: Process? = null

    private var queue: LinkedBlockingQueue<String>? = null

    private val pidFile: File = File(workingDirectory.parentFile, PID_FILE)

    @Volatile
    private var port: Int = 0

    @Volatile
    private var closed: Boolean = false

    override fun isRunning(): Boolean = synchronized(stateLock) { process?.isAlive == true && port > 0 }

    override fun ensurePort(timeoutMs: Long): Int = synchronized(startLock) {
        check(!closed) { "node process closed" }
        synchronized(stateLock) {
            if (port > 0 && process?.isAlive == true) return port
        }
        var failure: IllegalStateException? = null
        for (mode in modes()) {
            val started = synchronized(stateLock) {
                stopLocked()
                workingDirectory.mkdirs()
                val freshQueue = LinkedBlockingQueue<String>()
                val child = launch(freshQueue, mode)
                process = child
                queue = freshQueue
                child to freshQueue
            }
            val detected = awaitPort(started.first, started.second, timeoutMs)
            if (detected > 0) {
                synchronized(stateLock) {
                    if (process === started.first) {
                        port = detected
                        AppLog.i("node process ready: port=" + detected + " script=" + script.name + " mode=" + mode.label)
                        return detected
                    }
                }
                return 0
            }
            val exited = !started.first.isAlive
            val code = if (exited) runCatching { started.first.exitValue() }.getOrNull() else null
            val tail = tailOf(started.second)
            stopIf(started.first)
            failure = IllegalStateException(
                if (exited) {
                    val kind = if (code == 0 && tail.isEmpty()) "（" + classifyScript() + "）" else ""
                    "node source exited before listening (no port reported, code=" + (code ?: -1) + ")" + kind + tail
                } else {
                    "node source did not report a port within " + timeoutMs + "ms" + tail
                },
            )
            if (!exited) break
        }
        throw failure ?: IllegalStateException("node source did not report a port within " + timeoutMs + "ms")
    }

    private fun modes(): List<Mode> = if (bootstrap != null) listOf(Mode.Bundle, Mode.Plain) else listOf(Mode.Plain)

    override fun stop() {
        synchronized(stateLock) { stopLocked() }
    }

    override fun close() {
        closed = true
        stop()
    }

    private fun launch(queue: LinkedBlockingQueue<String>, mode: Mode): Process {
        val command = if (mode == Mode.Bundle) {
            listOf(
                nodeExecutable.absolutePath,
                requireNotNull(bootstrap) { "bootstrap missing" }.absolutePath,
                script.absolutePath,
                configFile?.absolutePath.orEmpty(),
                workingDirectory.absolutePath,
                bridgePort.toString(),
                bridgeToken,
                nodeKey,
            )
        } else {
            listOf(nodeExecutable.absolutePath, script.absolutePath)
        }
        val builder = ProcessBuilder(command)
            .directory(workingDirectory)
            .redirectErrorStream(true)
        val env = builder.environment()
        val inherited = HashMap<String, String>(env)
        env.clear()
        for (name in PASSTHROUGH) {
            inherited[name]?.let { env[name] = it }
        }
        inherited.forEach { (name, value) -> if (name.startsWith("AVBOX_")) env[name] = value }
        if (preferredPort > 0) env["PORT"] = preferredPort.toString()
        val started = builder.start()
        startPump(started, queue)
        writePid(started)
        AppLog.i(
            "node process started: pid=" + started.pid() + " port=" + preferredPort +
                " cwd=" + workingDirectory.name + " mode=" + mode.label,
        )
        return started
    }

    private fun writePid(started: Process) {
        runCatching {
            val startedAt = started.toHandle().info().startInstant().map { it.toEpochMilli() }.orElse(0L)
            pidFile.parentFile?.mkdirs()
            pidFile.writeText(started.pid().toString() + "\n" + startedAt + "\n", Charsets.UTF_8)
        }
    }

    private fun startPump(started: Process, queue: LinkedBlockingQueue<String>) {
        val thread = Thread({
            try {
                started.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                    while (true) {
                        val line = reader.readLine() ?: break
                        append(line)
                        queue.offer(line)
                    }
                }
            } catch (th: Throwable) {
                append("pump stopped: " + th.message)
            }
        }, "node-pump")
        thread.isDaemon = true
        thread.start()
    }

    private fun append(line: String) {
        try {
            logFile.parentFile?.mkdirs()
            if (logFile.length() > MAX_LOG_BYTES) {
                logFile.writeText("log truncated at " + System.currentTimeMillis() + "\n", Charsets.UTF_8)
            }
            logFile.appendText(line + "\n", Charsets.UTF_8)
        } catch (th: Throwable) {
            AppLog.d(TAG, "node log write failed: " + th.message)
        }
    }

    private fun awaitPort(started: Process, queue: LinkedBlockingQueue<String>, timeoutMs: Long): Int {
        val deadline = System.nanoTime() + timeoutMs * 1_000_000L
        while (true) {
            if (!started.isAlive) return 0
            val remaining = (deadline - System.nanoTime()) / 1_000_000L
            if (remaining <= 0) return 0
            val line = try {
                queue.poll(minOf(remaining, POLL_SLICE_MS), TimeUnit.MILLISECONDS)
            } catch (interrupted: InterruptedException) {
                null
            }
            if (line == null) continue
            val match = PORT_PATTERN.find(line) ?: continue
            val value = match.groupValues.getOrNull(1)?.toIntOrNull() ?: continue
            if (value in 1..65535) return value
        }
    }

    private fun classifyScript(): String = runCatching {
        val text = script.inputStream().use { input ->
            String(input.readNBytes(SNIFF_BYTES), Charsets.UTF_8)
        }
        classify(text)
    }.getOrDefault(UNKNOWN_SCRIPT)

    private fun tailOf(queue: LinkedBlockingQueue<String>): String {
        val lines = ArrayList<String>()
        while (lines.size < TAIL_LINES) {
            val line = queue.poll() ?: break
            if (line.isNotBlank()) lines.add(line.trim())
        }
        if (lines.isEmpty()) return ""
        return ": " + lines.joinToString(" | ").take(TAIL_CHARS)
    }

    private fun clearPid(expected: Long) {
        runCatching {
            if (!pidFile.isFile) return
            val stored = pidFile.readLines(Charsets.UTF_8).getOrNull(0)?.trim()?.toLongOrNull()
            if (stored == expected) pidFile.delete()
        }
    }

    private fun stopIf(started: Process) {
        synchronized(stateLock) {
            if (process === started) stopLocked()
        }
    }

    private fun stopLocked() {
        val active = process
        process = null
        queue = null
        port = 0
        if (active == null) return
        clearPid(active.pid())
        runCatching { active.descendants().forEach { it.destroy() } }
        runCatching { active.destroy() }
        if (!runCatching { active.waitFor(STOP_WAIT_MS, TimeUnit.MILLISECONDS) }.getOrDefault(false)) {
            runCatching { active.descendants().forEach { it.destroyForcibly() } }
            runCatching { active.destroyForcibly() }
        }
        AppLog.i("node process stopped: pid=" + active.pid())
    }

    private enum class Mode(val label: String) {
        Bundle("bundle"),
        Plain("plain"),
    }

    companion object {

        internal const val UNKNOWN_SCRIPT = "该 js 可能不是 node 服务端型"

        private const val SNIFF_BYTES = 64 * 1024

        internal fun classify(head: String): String = when {
            head.contains("websiteBundle") -> "该 js 是网页资源包（websiteBundle），不是 node 服务端源"
            head.contains("cat-boot.log") || head.contains("__catpawExportKeys") ->
                "该 js 是 CatVod 客户端模块，需要内置 JS 引擎，桌面版已移除该能力"
            head.contains("var rule") || head.contains("rule = {") ->
                "该 js 是 drpy 客户端规则，桌面版已移除客户端 js 能力"
            else -> UNKNOWN_SCRIPT
        }

        private const val TAG = "DesktopNodeProcess"

        private const val PID_FILE = ".pid"

        private const val MAX_LOG_BYTES = 8L * 1024 * 1024

        private const val STOP_WAIT_MS = 2_000L

        private const val POLL_SLICE_MS = 500L

        private const val TAIL_LINES = 3

        private const val TAIL_CHARS = 240

        private val PORT_PATTERN = Regex("listening (?:at|on) https?://[^\\s:]+:(\\d+)")

        private val PASSTHROUGH = listOf(
            "PATH",
            "PATHEXT",
            "SYSTEMROOT",
            "SYSTEMDRIVE",
            "WINDIR",
            "COMSPEC",
            "OS",
            "TEMP",
            "TMP",
            "USERPROFILE",
            "APPDATA",
            "LOCALAPPDATA",
            "NUMBER_OF_PROCESSORS",
        )
    }
}
