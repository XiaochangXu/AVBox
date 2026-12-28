package com.github.avbox.desktop

import com.github.avbox.osc.util.AppLog
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

internal object DesktopEdgeSniffer {

    private const val START_TIMEOUT_MS = 12_000L

    private const val SNIFF_TIMEOUT_MS = 15_000L

    private val MEDIA = Regex("""(?i)\.(m3u8|mpd|mp4|flv|mkv)(\?|$)""")

    private val VIDEO_MIME = Regex("""(?i)^(video/|audio/|application/(vnd\.apple\.mpegurl|x-mpegurl|dash\+xml|octet-stream))""")

    private val IGNORED = Regex("""(?i)\.(jpg|jpeg|png|gif|webp|svg|ico|css|js|woff2?|ttf|json)(\?|$)""")

    fun browserExecutable(): File? {
        val fromEnv = System.getenv("AVBOX_BROWSER")?.takeIf { it.isNotBlank() }?.let(::File)
        val candidates = buildList {
            fromEnv?.let { add(it) }
            add(File(System.getenv("ProgramFiles(x86)").orEmpty(), "Microsoft/Edge/Application/msedge.exe"))
            add(File(System.getenv("ProgramFiles").orEmpty(), "Microsoft/Edge/Application/msedge.exe"))
            add(File(System.getenv("LOCALAPPDATA").orEmpty(), "Microsoft/Edge/Application/msedge.exe"))
            add(File(System.getenv("ProgramFiles").orEmpty(), "Google/Chrome/Application/chrome.exe"))
            add(File(System.getenv("ProgramFiles(x86)").orEmpty(), "Google/Chrome/Application/chrome.exe"))
        }
        return candidates.firstOrNull { it.isFile }
    }

    fun sniff(pageUrl: String, headers: Map<String, String>): String? {
        val exe = browserExecutable() ?: run {
            AppLog.i("echo-desktop-sniff no-browser")
            return null
        }
        val profile = createProfile() ?: return null
        var process: Process? = null
        try {
            process = start(exe, profile) ?: return null
            val port = awaitPort(profile) ?: run {
                AppLog.i("echo-desktop-sniff no-devtools-port")
                return null
            }
            val wsUrl = pageSocket(port) ?: run {
                AppLog.i("echo-desktop-sniff no-page-target")
                return null
            }
            return capture(wsUrl, pageUrl, headers)
        } catch (th: Throwable) {
            AppLog.i("echo-desktop-sniff error: ${th.javaClass.simpleName} ${th.message.orEmpty().take(80)}")
            return null
        } finally {
            process?.let(::killTree)
            profile.deleteRecursively()
        }
    }

    private fun createProfile(): File? = try {
        val dir = File(System.getProperty("java.io.tmpdir"), "avbox-sniff-" + System.nanoTime())
        if (dir.mkdirs()) dir else null
    } catch (th: Throwable) {
        null
    }

    private fun start(exe: File, profile: File): Process? = try {
        ProcessBuilder(
            exe.absolutePath,
            "--headless=new",
            "--remote-debugging-port=0",
            "--user-data-dir=${profile.absolutePath}",
            "--no-first-run",
            "--no-default-browser-check",
            "--disable-extensions",
            "--disable-background-networking",
            "--mute-audio",
            "--autoplay-policy=no-user-gesture-required",
            "--window-size=1280,720",
            "about:blank",
        ).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start()
    } catch (th: Throwable) {
        AppLog.i("echo-desktop-sniff spawn-failed: ${th.message.orEmpty().take(64)}")
        null
    }

    private fun awaitPort(profile: File): Int? {
        val file = File(profile, "DevToolsActivePort")
        val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(START_TIMEOUT_MS)
        while (System.nanoTime() < deadline) {
            if (file.isFile) {
                val first = runCatching { file.readLines().firstOrNull() }.getOrNull()
                val port = first?.trim()?.toIntOrNull()
                if (port != null && port > 0) return port
            }
            Thread.sleep(120)
        }
        return null
    }

    private fun pageSocket(port: Int): String? {
        val client = OkHttpClient.Builder()
            .callTimeout(5, TimeUnit.SECONDS)
            .build()
        val request = Request.Builder().url("http://127.0.0.1:$port/json/list").build()
        return try {
            client.newCall(request).execute().use { response: Response ->
                val body = response.body.string()
                val array = org.json.JSONArray(body)
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    if (item.optString("type") != "page") continue
                    val url = item.optString("webSocketDebuggerUrl")
                    if (url.isNotEmpty()) return url
                }
                null
            }
        } catch (th: Throwable) {
            null
        }
    }

    private fun capture(wsUrl: String, pageUrl: String, headers: Map<String, String>): String? {
        val client = OkHttpClient.Builder()
            .pingInterval(20, TimeUnit.SECONDS)
            .build()
        val found = AtomicReference<String?>(null)
        val done = CountDownLatch(1)
        val socket = client.newWebSocket(
            Request.Builder().url(wsUrl).build(),
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    send(webSocket, 1, "Network.enable", null)
                    send(webSocket, 2, "Page.enable", null)
                    val extra = JSONObject()
                    val headerObject = JSONObject()
                    headers.forEach { (name, value) ->
                        if (name.isEmpty() || value.isEmpty()) return@forEach
                        headerObject.put(name, value)
                    }
                    extra.put("headers", headerObject)
                    send(webSocket, 3, "Network.setExtraHTTPHeaders", extra)
                    val ua = headers.entries.firstOrNull { it.key.equals("User-Agent", ignoreCase = true) }?.value
                    if (!ua.isNullOrEmpty()) {
                        send(webSocket, 4, "Emulation.setUserAgentOverride", JSONObject().put("userAgent", ua))
                    }
                    val navigate = JSONObject().put("url", pageUrl)
                    send(webSocket, 5, "Page.navigate", navigate)
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    if (found.get() != null) return
                    val hit = parseHit(text) ?: return
                    if (found.compareAndSet(null, hit)) done.countDown()
                }

                override fun onFailure(webSocket: WebSocket, th: Throwable, response: Response?) {
                    done.countDown()
                }
            },
        )
        try {
            done.await(SNIFF_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        } catch (th: InterruptedException) {
            Thread.currentThread().interrupt()
        }
        runCatching {
            socket.close(1000, "done")
            client.dispatcher.executorService.shutdown()
        }
        val result = found.get()
        if (result != null) AppLog.i("echo-desktop-sniff cdp-hit")
        return result
    }

    private fun send(socket: WebSocket, id: Int, method: String, params: JSONObject?) {
        val message = JSONObject().put("id", id).put("method", method)
        if (params != null) message.put("params", params)
        socket.send(message.toString())
    }

    private fun parseHit(text: String): String? {
        val root = runCatching { JSONObject(text) }.getOrNull() ?: return null
        val params = root.optJSONObject("params") ?: return null
        when (root.optString("method")) {
            "Network.requestWillBeSent" -> {
                val request = params.optJSONObject("request") ?: return null
                return accept(request.optString("url"))
            }

            "Network.responseReceived" -> {
                val response = params.optJSONObject("response") ?: return null
                val mime = response.optString("mimeType")
                if (!VIDEO_MIME.containsMatchIn(mime)) return null
                val url = response.optString("url")
                if (!url.startsWith("http://") && !url.startsWith("https://")) return null
                if (mime.contains("octet-stream") && IGNORED.containsMatchIn(url)) return null
                return url
            }
        }
        return null
    }

    private fun accept(url: String): String? {
        if (url.isEmpty()) return null
        if (!url.startsWith("http://") && !url.startsWith("https://")) return null
        if (IGNORED.containsMatchIn(url)) return null
        if (!MEDIA.containsMatchIn(url) && !url.contains("video/tos")) return null
        if (url.contains(".ts") && !url.contains(".m3u8")) return null
        return url
    }

    private fun killTree(process: Process) {
        runCatching {
            process.descendants().use { stream -> stream.forEach { it.destroyForcibly() } }
        }
        process.destroyForcibly()
        runCatching { process.waitFor(2, TimeUnit.SECONDS) }
    }
}
