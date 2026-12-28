package com.github.avbox.desktop

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowDecoration
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import com.github.avbox.osc.net.HttpClients
import com.github.avbox.osc.sourcedata.SourceQueries
import com.github.avbox.osc.ui.platform.DohOptions
import com.github.avbox.osc.ui.platform.LocalPlatformBackDispatcher
import com.github.avbox.osc.ui.platform.PlatformBackDispatcher
import com.github.avbox.osc.ui.components.SheetHostState
import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.KVKeys
import com.github.avbox.osc.util.LocaleSupport
import com.github.avbox.osc.util.AppLog
import com.github.avbox.shared.core.PlatformEnv
import com.github.avbox.shared.ui.resources.Res
import com.github.avbox.shared.ui.resources.app_icon
import kotlinx.coroutines.delay
import java.io.File
import java.io.FileWriter
import java.lang.management.ManagementFactory
import java.util.Locale
import java.util.concurrent.Executors
import org.jetbrains.compose.resources.painterResource

private const val RenderProbeDelayMs = 1500L
private const val TrainingRunExitDelayMs = 10_000L
private const val TrainingRunProperty = "compose.aot.training-run"

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    Locale.setDefault(LocaleSupport.normalizeForResources(Locale.getDefault()))
    DesktopPlatformEnv.install()
    KV.install(PlatformEnv.current().store)
    // 直播入口已移除：清掉历史遗留标记，避免代理与播放端口按直播分支处理
    KV.put(KVKeys.PLAYER_IS_LIVE, false)
    DesktopLog.load()
    DesktopLanguageManager.applyProcessLocale()
    installCrashDiagnostics()
    HttpClients.init()
    DohOptions.provider = { HttpClients.dnsHttpsList }
    DesktopConfigStore.loadFromKv()
    DesktopRuntime.install()
    DesktopProxyServer.install()
    SourceQueries.install { DesktopSourceQueries() }

    application {
        val (windowState, restoredGeometry) = rememberRestoredWindowState()
        var lastFloating by remember { mutableStateOf(restoredGeometry) }
        var maximizedNow by remember { mutableStateOf(windowState.placement == WindowPlacement.Maximized) }
        LaunchedEffect(windowState) {
            snapshotFlow { Triple(maximizedNow, windowState.position, windowState.size) }
                .collect { (maximized, position, size) ->
                    if (maximized) return@collect
                    val absolute = position as? WindowPosition.Absolute
                    lastFloating = WindowGeometry(
                        x = absolute?.x?.value?.toInt() ?: lastFloating.x,
                        y = absolute?.y?.value?.toInt() ?: lastFloating.y,
                        width = size.width.value.toInt(),
                        height = size.height.value.toInt(),
                    )
                }
        }
        val closeApp: (Boolean, Boolean) -> Unit = { saveGeometry, restart ->
            DesktopCrashLog.note("main onClose")
            if (saveGeometry) DesktopWindowGeometry.save(lastFloating, maximizedNow)
            DesktopPlayer.shutdown()
            DesktopProxyServer.close()
            DesktopRuntime.close()
            if (restart) relaunchSelf()
            exitApplication()
        }
        val onClose = { closeApp(true, false) }
        var immersiveTitleBar by remember { mutableStateOf(false) }
        var titleBarLightContent by remember { mutableStateOf<Boolean?>(null) }
        Window(
            onCloseRequest = onClose,
            title = "AVBox-Desktop",
            state = windowState,
            decoration = WindowDecoration.Undecorated(8.dp),
            transparent = true,
            icon = painterResource(Res.drawable.app_icon),
        ) {
            DesktopThemeHost {
                LaunchedEffect(Unit) {
                    delay(RenderProbeDelayMs)
                    DesktopRenderDiagnostics.logOnce(window)
                }
                if (System.getProperty(TrainingRunProperty) == "true") {
                    LaunchedEffect(Unit) {
                        delay(TrainingRunExitDelayMs)
                        closeApp(false, false)
                    }
                }
                val sheetHost = remember { SheetHostState() }
                val sheetBackDispatcher = remember { PlatformBackDispatcher() }
                CompositionLocalProvider(LocalPlatformBackDispatcher provides sheetBackDispatcher) {
                    DesktopWindowFrame(
                        sheetHost = sheetHost,
                        onMaximizedChange = { maximizedNow = it },
                        onClose = onClose,
                        immersiveTitleBar = immersiveTitleBar,
                        titleBarLightContent = titleBarLightContent,
                    ) {
                        DesktopApp(
                            sheetHost = sheetHost,
                            onImmersiveTitleBarChange = { immersiveTitleBar = it },
                            onTitleBarLightContentChange = { titleBarLightContent = it },
                            onRestart = { closeApp(true, true) },
                        )
                    }
                }
            }
        }
    }
}

private fun relaunchSelf() {
    val exe = ProcessHandle.current().info().command().orElse(null)
    if (exe.isNullOrEmpty()) {
        AppLog.e("DesktopRestart", "current process executable unavailable", null)
        return
    }
    try {
        val builder = ProcessBuilder(relaunchCommand(exe))
            .directory(File(System.getProperty("user.dir") ?: "."))
        if (System.console()?.isTerminal() == true) {
            builder.inheritIO()
        } else {
            builder.redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .redirectError(ProcessBuilder.Redirect.DISCARD)
        }
        builder.start()
    } catch (th: Throwable) {
        AppLog.e("DesktopRestart", "relaunch failed", th)
    }
}

private fun relaunchCommand(exe: String): List<String> {
    val name = File(exe).name.lowercase()
    if (!name.startsWith("java")) return listOf(exe)
    val main = System.getProperty("sun.java.command")?.substringBefore(' ')?.takeIf { it.isNotBlank() }
        ?: return listOf(exe)
    val classpath = System.getProperty("java.class.path").orEmpty()
    val args = mutableListOf(exe)
    ManagementFactory.getRuntimeMXBean().inputArguments.forEach { args.add(it) }
    if (classpath.isNotEmpty()) {
        args.add("-cp")
        args.add(classpath)
    }
    args.add(main)
    return args
}

private fun installCrashDiagnostics() {
    DesktopCrashLog.note("install")
    Thread.setDefaultUncaughtExceptionHandler { thread, error ->
        DesktopCrashLog.crash("uncaught in " + thread.name + ": " + error)
        AppLog.e("DesktopCrash: uncaught in " + thread.name, error)
    }
    Runtime.getRuntime().addShutdownHook(
        Thread({
            DesktopCrashLog.note("jvm shutting down")
        }, "desktop-shutdown-log"),
    )
}

internal object DesktopCrashLog {

    private val file: File by lazy {
        File(PlatformEnv.current().files.filesDir, "crash.log")
    }

    private val writer: java.util.concurrent.ExecutorService by lazy {
        Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "desktop-trace-writer").apply { isDaemon = true }
        }
    }

    private val lock = Any()

    private var lastMessage: String? = null

    private var lastWriteAt = 0L

    private var repeatCount = 0

    fun note(message: String) {
        if (!DesktopLog.errorEnabled()) return
        write(message)
    }

    fun crash(message: String) {
        write(message)
    }

    fun trace(message: String) {
        if (!DesktopLog.traceEnabled()) return
        write(message)
    }

    fun traceAsync(message: String) {
        if (!DesktopLog.traceEnabled()) return
        writer.execute { write(message) }
    }

    fun memoryText(): String {
        val runtime = Runtime.getRuntime()
        val heap = (runtime.totalMemory() - runtime.freeMemory()) shr 20
        val proc = runCatching {
            val bean = ManagementFactory.getOperatingSystemMXBean()
            (bean as? com.sun.management.OperatingSystemMXBean)?.committedVirtualMemorySize?.shr(20) ?: 0L
        }.getOrDefault(0L)
        return "heap=" + heap + "M proc=" + proc + "M"
    }

    private fun write(message: String) {
        try {
            synchronized(lock) {
                val now = System.currentTimeMillis()
                if (message == lastMessage && now - lastWriteAt < REPEAT_WINDOW_MS) {
                    repeatCount++
                    return
                }
                val repeats = if (message == lastMessage) repeatCount else 0
                println("echo-crash: " + message)
                file.parentFile?.mkdirs()
                rotateIfNeeded()
                val text = if (repeats > 0) message + " (x" + (repeats + 1) + ")" else message
                FileWriter(file, true).use { writer ->
                    writer.write(now.toString() + " " + Thread.currentThread().name + " " + text + "\n")
                    writer.flush()
                }
                lastMessage = message
                lastWriteAt = now
                repeatCount = 0
            }
        } catch (th: Throwable) {
            System.err.println("echo-crash-log-failed: " + th)
        }
    }

    private fun rotateIfNeeded() {
        if (file.length() < MAX_CRASH_BYTES) return
        val backup = File(file.parentFile, file.name + ".1")
        if (backup.exists()) backup.delete()
        file.renameTo(backup)
    }

    private const val MAX_CRASH_BYTES = 8L * 1024 * 1024

    private const val REPEAT_WINDOW_MS = 5_000L
}

internal val desktopTraceEnabled: Boolean
    get() = DesktopLog.traceEnabled()
