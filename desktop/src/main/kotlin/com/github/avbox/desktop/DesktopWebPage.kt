package com.github.avbox.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.SwingPanel
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import javafx.application.Platform
import javafx.concurrent.Worker
import javafx.embed.swing.JFXPanel
import javafx.scene.Scene
import javafx.scene.web.WebEngine
import javafx.scene.web.WebView
import kotlinx.coroutines.delay
import java.awt.BorderLayout
import javax.swing.JPanel
import javax.swing.SwingUtilities

@Composable
internal fun DesktopWebPage(request: DesktopWebRequest, onClose: () -> Unit) {
    val url = request.url
    var host by remember { mutableStateOf<JPanel?>(null) }
    var failed by remember(url) { mutableStateOf(false) }

    LaunchedEffect(url) {
        val created = runCatching {
            DesktopWebHost.attach(url) {
                host = null
                failed = true
            }
        }.getOrNull()
        if (created == null) failed = true else host = created
    }

    DisposableEffect(url) {
        onDispose { DesktopWebHost.release(url) }
    }

    LaunchedEffect(request) {
        awaitLogin(request, onClose)
    }

    Column(modifier = Modifier.fillMaxSize().background(PAGE_BACKGROUND)) {
        Row(
            modifier = Modifier.fillMaxWidth().background(BAR_BACKGROUND).padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = url,
                color = Color(0xFFB9C0CC),
                fontSize = 12.sp,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            Button(onClick = onClose) { Text("返回") }
            Button(onClick = { DesktopBrowser.open(url) }) { Text("用浏览器打开") }
        }
        Box(modifier = Modifier.fillMaxSize()) {
            val factory = remember(host) { host?.let { panel -> { panel } } }
            if (factory != null) {
                SwingPanel(
                    factory = factory,
                    modifier = Modifier.fillMaxSize(),
                )
            } else if (failed) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("内置网页视图加载失败", color = Color(0xFFE6E9EF), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        "可点右上角「用浏览器打开」，或检查 JavaFX 运行时是否完整。",
                        color = Color(0xFF9AA3B2),
                        fontSize = 13.sp,
                    )
                }
            }
        }
    }
}

private class WebHostPanel(private val onCreate: (WebHostPanel) -> Unit) : JFXPanel() {

    private var started = false

    override fun addNotify() {
        super.addNotify()
        if (started) {
            DesktopCrashLog.note("web reattach showing=" + isShowing)
            return
        }
        started = true
        DesktopCrashLog.note("web attach showing=" + isShowing)
        runCatching { Platform.runLater { onCreate(this) } }
            .onFailure { DesktopCrashLog.note("web attach broken " + it) }
    }
}

private object DesktopWebHost {

    private const val BLANK_URL = "about:blank"

    private var container: JPanel? = null

    private var engine: WebEngine? = null

    private var currentUrl: String? = null

    @Volatile
    private var failureSink: (() -> Unit)? = null

    fun attach(url: String, onFailed: () -> Unit): JPanel {
        failureSink = onFailed
        currentUrl = url
        val ready = container
        if (ready != null) {
            val active = engine
            if (active != null) {
                DesktopCrashLog.note("web reopen url=" + url)
                runOnFx { active.load(url) }
            }
            return ready
        }
        return create(url)
    }

    fun release(url: String) {
        if (currentUrl != url) return
        failureSink = null
        val active = engine ?: return
        runOnFx { active.load(BLANK_URL) }
    }

    private fun create(url: String): JPanel {
        var created: WebHostPanel? = null
        val task = Runnable { created = WebHostPanel { panel -> start(panel, url) } }
        if (SwingUtilities.isEventDispatchThread()) task.run() else SwingUtilities.invokeAndWait(task)
        val panel = requireNotNull(created) { "JavaFX 初始化失败" }
        val host = JPanel(BorderLayout())
        host.background = PAGE_BACKGROUND_AWT
        host.add(panel, BorderLayout.CENTER)
        container = host
        return host
    }

    private fun start(panel: JFXPanel, url: String) {
        runCatching {
            Platform.setImplicitExit(false)
            val view = WebView()
            view.engine.loadWorker.stateProperty().addListener { _, _, state ->
                DesktopCrashLog.note("web state=" + state + " url=" + view.engine.location)
                if (state == Worker.State.FAILED) {
                    fail(view.engine.loadWorker.exception?.message)
                }
            }
            view.engine.load(url)
            panel.scene = Scene(view)
            engine = view.engine
            DesktopCrashLog.note("web load url=" + url)
        }.onFailure { fail(it.message) }
    }

    private fun fail(message: String?) {
        DesktopCrashLog.note("web failed " + message)
        val sink = failureSink ?: return
        SwingUtilities.invokeLater { sink() }
    }

    private fun runOnFx(block: () -> Unit) {
        runCatching { Platform.runLater(block) }
            .onFailure { DesktopCrashLog.note("web fx broken " + it) }
    }
}

private suspend fun awaitLogin(request: DesktopWebRequest, onClose: () -> Unit) {
    if (request.cookies.isEmpty()) return
    delay(LOGIN_INITIAL_DELAY_MS)
    val store = DesktopCookies.store
    val baseline = request.cookies.associateWith { group ->
        val values = store.values(group.url)
        group.keys.associateWith { values[it].orEmpty() }
    }
    while (true) {
        delay(LOGIN_POLL_MS)
        val done = baseline.any { (group, initial) ->
            val current = store.values(group.url)
            group.keys.all { current[it].orEmpty().isNotEmpty() } &&
                group.keys.any { current[it].orEmpty() != initial[it].orEmpty() }
        }
        if (done) {
            DesktopCrashLog.note("web login complete url=" + request.url.takeLast(48))
            onClose()
            return
        }
    }
}

private val PAGE_BACKGROUND = Color(0xFF111318)

private val PAGE_BACKGROUND_AWT = java.awt.Color(0x11, 0x13, 0x18)

private val BAR_BACKGROUND = Color(0xFF1A1D23)

private const val LOGIN_INITIAL_DELAY_MS = 1_500L

private const val LOGIN_POLL_MS = 1_000L
