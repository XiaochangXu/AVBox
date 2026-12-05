package com.github.avbox.desktop

import com.github.avbox.osc.util.AppLog
import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.KVKeys
import com.sun.jna.Pointer
import com.sun.jna.ptr.DoubleByReference
import com.sun.jna.ptr.IntByReference
import com.sun.jna.ptr.LongByReference

internal class DesktopMpvKernel private constructor(
    private val api: DesktopMpv.Mpv,
    private val handle: Pointer,
    private val listener: Listener,
    hwdecEnabled: Boolean,
    private val directOutput: Boolean,
) {

    interface Listener {

        fun onFileLoaded()

        fun onPlaybackRestart()

        fun onEndFile(reason: Int, error: Int)

        fun onTick(snapshot: Snapshot)

        fun onShutdown()

        fun onTracksChanged() {}
    }

    data class Snapshot(
        val positionMs: Long,
        val durationMs: Long,
        val paused: Boolean,
        val buffering: Boolean,
        val ended: Boolean,
        val videoWidth: Int,
        val videoHeight: Int,
        val speed: Float,
        val volume: Int,
        val voConfigured: Boolean = false,
        val bufferedMs: Long = 0L,
    )

    data class Track(
        val id: Long,
        val type: String,
        val title: String,
        val lang: String,
        val codec: String,
        val selected: Boolean,
        val channels: Int = 0,
        val width: Int = 0,
        val height: Int = 0,
    )

    @Volatile
    private var running = true

    @Volatile
    private var closed = false

    @Volatile
    private var tracks: List<Track> = emptyList()

    @Volatile
    private var decoderName: String? = null

    @Volatile
    private var renderStateLogged = false

    @Volatile
    private var hardwareDecode: Boolean = hwdecEnabled

    @Volatile
    private var videoScale: DesktopVideoScale = DesktopVideoScale.current()

    private var pump: Thread? = null

    val renderHandle: Pointer get() = handle

    fun load(url: String, headers: Map<String, String>, startMs: Long, hls: Boolean = false) {
        if (closed) return
        decoderName = null
        renderStateLogged = false
        if (tracks.isNotEmpty()) {
            tracks = emptyList()
            listener.onTracksChanged()
        }
        val fields = encodeHeaders(headers)
        val agent = headers.entries.firstOrNull { it.key.equals("User-Agent", ignoreCase = true) }?.value
        AppLog.i("echo-mpv-headers: keys=" + headers.keys.joinToString(",") + " ua=" + agent.orEmpty())
        api.mpv_set_property_string(handle, "http-header-fields", fields)
        api.mpv_set_property_string(handle, "hwdec", hwdecValue())
        applyVideoScale(videoScale)
        applySubtitleStyle()
        api.mpv_set_property_string(handle, "pause", "no")
        val formatCode = api.mpv_set_property_string(handle, "demuxer-lavf-format", if (hls) "hls" else "")
        if (startMs > 0) {
            api.mpv_set_property_string(handle, "start", String.format(java.util.Locale.US, "%.3f", startMs / 1000.0))
        } else {
            api.mpv_set_property_string(handle, "start", "0")
        }
        val code = api.mpv_command(handle, DesktopMpv.args("loadfile", url))
        AppLog.i("echo-mpv-loadfile: code=$code start=${startMs}ms hls=$hls fmt=$formatCode url=$url")
    }

    fun play() {
        if (closed) return
        api.mpv_set_property_string(handle, "pause", "no")
    }

    fun pause() {
        if (closed) return
        api.mpv_set_property_string(handle, "pause", "yes")
    }

    fun setPaused(paused: Boolean) {
        if (paused) pause() else play()
    }

    fun seekTo(positionMs: Long) {
        if (closed) return
        AppLog.i("echo-mpv-seek target=${positionMs}ms")
        val target = (positionMs.coerceAtLeast(0) / 1000.0).toString()
        api.mpv_command(handle, DesktopMpv.args("seek", target, "absolute", "exact"))
    }

    fun setSpeed(speed: Float) {
        if (closed) return
        api.mpv_set_property_string(handle, "speed", String.format(java.util.Locale.US, "%.2f", speed))
    }

    fun setVolume(volume: Int) {
        if (closed) return
        api.mpv_set_property_string(handle, "volume", volume.coerceIn(0, 150).toString())
    }

    private fun applyVideoScale(scale: DesktopVideoScale) {
        if (directOutput) {
            api.mpv_set_property_string(handle, "video-unscaled", scale.unscaled)
        }
        api.mpv_set_property_string(handle, "video-aspect-override", scale.aspect)
        api.mpv_set_property_string(handle, "panscan", scale.panscan)
        api.mpv_set_property_string(handle, "keepaspect", if (scale.keepAspect) "yes" else "no")
    }

    fun setHwdec(enabled: Boolean) {
        if (closed) return
        hardwareDecode = enabled
        api.mpv_set_property_string(handle, "hwdec", hwdecValue())
        AppLog.i("echo-mpv-hwdec enabled=$enabled")
    }

    private fun hwdecValue(): String = if (hardwareDecode) HWDEC_HARDWARE else HWDEC_SOFTWARE

    fun hwdecCurrent(): String? = decoderName

    fun setVideoScale(scale: DesktopVideoScale) {
        if (closed) return
        videoScale = scale
        applyVideoScale(scale)
        AppLog.i("echo-mpv-scale current=" + scale.stored)
    }

    fun selectAudioTrack(id: Long) {
        if (closed) return
        api.mpv_set_property_string(handle, "aid", if (id <= 0) "auto" else id.toString())
        refreshTracksLater()
    }

    fun selectVideoTrack(id: Long) {
        if (closed) return
        api.mpv_set_property_string(handle, "vid", if (id <= 0) "auto" else id.toString())
        refreshTracksLater()
    }

    fun selectSubtitleTrack(id: Long) {
        if (closed) return
        api.mpv_set_property_string(handle, "sid", when {
            id < 0 -> "no"
            id == 0L -> "auto"
            else -> id.toString()
        })
        refreshTracksLater()
    }

    fun applySubtitleStyle() {
        if (closed) return
        api.mpv_set_property_string(handle, "sub-font-size", DesktopSubtitleSettings.fontSizeArg())
        api.mpv_set_property_string(handle, "sub-pos", DesktopSubtitleSettings.posArg())
        api.mpv_set_property_string(handle, "sub-delay", DesktopSubtitleSettings.delayArg())
        api.mpv_set_property_string(handle, "sub-color", DesktopSubtitleSettings.colorArg())
        api.mpv_set_property_string(handle, "sub-border-color", DesktopSubtitleSettings.borderColorArg())
        api.mpv_set_property_string(handle, "sub-border-size", DesktopSubtitleSettings.borderSizeArg())
        api.mpv_set_property_string(handle, "sub-shadow-offset", DesktopSubtitleSettings.shadowOffsetArg())
    }

    fun addSubtitleFile(path: String): Boolean {
        if (closed) return false
        val code = api.mpv_command(handle, DesktopMpv.args("sub-add", path, "select"))
        AppLog.i("echo-mpv-sub-add: code=$code file=$path")
        return code == 0
    }

    fun tracks(): List<Track> = tracks

    fun isClosed(): Boolean = closed

    fun createRenderHost(onFrameReady: () -> Unit): DesktopMpvRenderHost? {
        if (closed) return null
        val host = DesktopMpvRenderHost.create(api, handle, onFrameReady)
        if (!host.start()) {
            host.close()
            return null
        }
        return host
    }

    fun stop() {
        if (closed) return
        api.mpv_command(handle, DesktopMpv.args("stop"))
    }

    fun close() {
        if (closed) return
        closed = true
        running = false
        pump?.let { thread ->
            runCatching { thread.join(1500) }
        }
        pump = null
        runCatching { api.mpv_terminate_destroy(handle) }
    }

    private fun startPump() {
        val thread = Thread({ pumpLoop() }, "mpv-event-pump").apply {
            isDaemon = true
            priority = Thread.NORM_PRIORITY
        }
        pump = thread
        thread.start()
    }

    private fun pumpLoop() {
        var lastSampleAt = 0L
        while (running) {
            val event = try {
                api.mpv_wait_event(handle, EVENT_TIMEOUT_SECONDS)
            } catch (th: Throwable) {
                AppLog.e(TAG, "mpv_wait_event failed", th)
                break
            }
            if (event != null) {
                when (DesktopMpv.eventId(event)) {
                    DesktopMpv.EVENT_FILE_LOADED -> {
                        refreshTracksLater()
                        listener.onFileLoaded()
                    }

                    DesktopMpv.EVENT_PLAYBACK_RESTART -> {
                        refreshTracksLater()
                        logRenderState()
                        listener.onPlaybackRestart()
                    }

                    DesktopMpv.EVENT_LOG_MESSAGE -> logMpvMessage(event)

                    DesktopMpv.EVENT_END_FILE -> {
                        val reason = DesktopMpv.eventEndFileReason(event)
                        if (reason == DesktopMpv.END_FILE_REASON_EOF || reason == DesktopMpv.END_FILE_REASON_ERROR) {
                            val error = DesktopMpv.eventError(event)
                            if (reason == DesktopMpv.END_FILE_REASON_ERROR) {
                                AppLog.i("echo-mpv-end-file error: reason=$reason err=$error")
                            }
                            listener.onEndFile(reason, error)
                        } else {
                            AppLog.i("echo-mpv-end-file skip reason=$reason")
                        }
                    }

                    DesktopMpv.EVENT_SHUTDOWN -> {
                        running = false
                        listener.onShutdown()
                        return
                    }
                }
            }
            val now = System.currentTimeMillis()
            if (now - lastSampleAt >= SAMPLE_INTERVAL_MS) {
                lastSampleAt = now
                getString("hwdec-current")?.let { decoderName = it }
                listener.onTick(snapshot())
            }
        }
    }

    private fun logMpvMessage(event: Pointer) {
        val message = runCatching { DesktopMpv.eventLogMessage(event) }.getOrNull() ?: return
        if (!keepMpvLog(message)) return
        AppLog.i("echo-mpv-log [" + message.level + "] " + message.prefix + ": " + message.text.take(LOG_TEXT_MAX))
    }

    private fun keepMpvLog(message: DesktopMpv.LogMessage): Boolean {
        if (message.level == "error" || message.level == "fatal") return true
        return MPV_LOG_PREFIXES.any { message.prefix.startsWith(it) }
    }

    private fun logRenderState() {
        if (renderStateLogged) return
        renderStateLogged = true
        val vo = getString("current-vo").orEmpty()
        val primaries = getString("video-params/primaries").orEmpty()
        val gamma = getString("video-params/gamma").orEmpty()
        val peak = getDouble("video-params/sig-peak") ?: 0.0
        val hwdec = getString("hwdec-current").orEmpty()
        AppLog.i("echo-mpv-render: vo=$vo primaries=$primaries gamma=$gamma sig-peak=$peak hwdec=$hwdec")
    }

    private fun refreshTracksLater() {
        Thread {
            repeat(TRACK_REFRESH_ATTEMPTS) {
                Thread.sleep(TRACK_REFRESH_DELAY_MS)
                if (closed) return@Thread
                refreshTracks()
                if (tracks.isNotEmpty()) return@Thread
            }
        }.apply {
            name = "mpv-track-refresh"
            isDaemon = true
        }.start()
    }

    fun refreshTracks() {
        if (closed) return
        val count = getLong("track-list/count")?.toInt() ?: return
        val result = ArrayList<Track>(count)
        for (index in 0 until count) {
            val id = getLong("track-list/$index/id") ?: continue
            val type = getString("track-list/$index/type").orEmpty()
            if (type != "audio" && type != "sub" && type != "video") continue
            result.add(
                Track(
                    id = id,
                    type = type,
                    title = getString("track-list/$index/title").orEmpty(),
                    lang = getString("track-list/$index/lang").orEmpty(),
                    codec = getString("track-list/$index/codec").orEmpty(),
                    selected = getFlag("track-list/$index/selected"),
                    channels = getLong("track-list/$index/audio-channels")?.toInt() ?: 0,
                    width = getLong("track-list/$index/demux-w")?.toInt() ?: 0,
                    height = getLong("track-list/$index/demux-h")?.toInt() ?: 0,
                ),
            )
        }
        tracks = result
        listener.onTracksChanged()
    }

    fun snapshot(): Snapshot {
        val positionSec = (getDouble("time-pos") ?: 0.0).coerceAtLeast(0.0)
        val durationSec = (getDouble("duration") ?: 0.0).coerceAtLeast(0.0)
        val cachedSec = (getDouble("demuxer-cache-time") ?: positionSec)
            .coerceAtLeast(positionSec)
            .coerceAtMost(if (durationSec > 0.0) durationSec else Double.MAX_VALUE)
        return Snapshot(
            positionMs = (positionSec * 1000.0).toLong(),
            durationMs = (durationSec * 1000.0).toLong(),
            paused = getFlag("pause"),
            buffering = getFlag("paused-for-cache"),
            ended = getFlag("eof-reached"),
            videoWidth = (getLong("width") ?: 0).toInt(),
            videoHeight = (getLong("height") ?: 0).toInt(),
            speed = (getDouble("speed") ?: 1.0).toFloat(),
            volume = (getLong("volume") ?: 100).toInt(),
            voConfigured = getFlag("vo-configured"),
            bufferedMs = (cachedSec * 1000.0).toLong(),
        )
    }

    private fun getFlag(name: String): Boolean {
        val ref = IntByReference()
        val code = api.mpv_get_property(handle, name, DesktopMpv.FORMAT_FLAG, ref.pointer)
        return code == 0 && ref.value != 0
    }

    private fun getLong(name: String): Long? {
        val ref = LongByReference()
        val code = api.mpv_get_property(handle, name, DesktopMpv.FORMAT_INT64, ref.pointer)
        return if (code == 0) ref.value else null
    }

    private fun getDouble(name: String): Double? {
        val ref = DoubleByReference()
        val code = api.mpv_get_property(handle, name, DesktopMpv.FORMAT_DOUBLE, ref.pointer)
        return if (code == 0) ref.value else null
    }

    private fun getString(name: String): String? {
        val pointer = api.mpv_get_property_string(handle, name) ?: return null
        return try {
            pointer.getString(0, "UTF-8")
        } finally {
            api.mpv_free(pointer)
        }
    }

    private fun encodeHeaders(headers: Map<String, String>): String = headers.entries
        .filter { it.key.isNotBlank() && it.value.isNotBlank() }
        .joinToString(",") { (key, value) ->
            key.trim() + ": " + value.trim().replace(",", " ")
        }

    companion object {

        private const val TAG = "DesktopMpvKernel"

        private const val EVENT_TIMEOUT_SECONDS = 0.05

        private const val MPV_LOG_LEVEL = "info"

        private const val LOG_TEXT_MAX = 300

        private val MPV_LOG_PREFIXES = listOf("ffmpeg", "demux", "stream", "tls", "http", "cplayer")

        private const val SAMPLE_INTERVAL_MS = 200L

        private const val TRACK_REFRESH_DELAY_MS = 300L

        private const val TRACK_REFRESH_ATTEMPTS = 6

        @Volatile
        private var missingLogged = false

        fun open(
            listener: Listener,
            hwdec: Boolean = true,
            audioOnly: Boolean = false,
            wid: Pointer? = null,
        ): DesktopMpvKernel? {
            val api = DesktopMpv.load()
            if (api == null) {
                if (!missingLogged) {
                    missingLogged = true
                    AppLog.e(TAG, "mpv runtime missing: libmpv-2.dll not found", null)
                }
                return null
            }
            val handle = api.mpv_create() ?: run {
                AppLog.e(TAG, "mpv_create returned null", null)
                return null
            }
            val widValue = wid?.let { Pointer.nativeValue(it) }
            val options = renderOptions(widValue, hwdec, audioOnly, bufferBytes())
            val mode = if (widValue == null) "libmpv" else "direct wid=$widValue"
            val vo = options.lastOrNull { it.first == "vo" }?.second.orEmpty()
            AppLog.i(TAG + " render mode=" + mode + " vo-set=" + vo)
            for ((name, value) in options) {
                api.mpv_set_option_string(handle, name, value)
            }
            if (api.mpv_initialize(handle) != 0) {
                AppLog.e(TAG, "mpv_initialize failed", null)
                runCatching { api.mpv_terminate_destroy(handle) }
                return null
            }
            val logCode = runCatching { api.mpv_request_log_messages(handle, MPV_LOG_LEVEL) }.getOrDefault(-1)
            AppLog.i("$TAG mpv-log: level=$MPV_LOG_LEVEL code=$logCode")
            val kernel = DesktopMpvKernel(api, handle, listener, hwdec, widValue != null)
            kernel.startPump()
            AppLog.i("$TAG ready")
            return kernel
        }

        internal fun renderOptions(
            widValue: Long?,
            hwdec: Boolean,
            audioOnly: Boolean,
            maxBytes: String,
        ): List<Pair<String, String>> {
            val vo = voDriver()
            val extra = extraOptions()
            logOverrides(extra)
            return buildList {
                add("config" to "no")
                add("terminal" to "no")
                add("input-default-bindings" to "no")
                add("input-vo-keyboard" to "no")
                if (widValue == null) {
                    add("vo" to VO_LIBMPV)
                } else {
                    add("vo" to vo)
                    add("gpu-context" to "d3d11")
                    if (vo == VO_GPU_NEXT) {
                        add("target-colorspace-hint" to TARGET_COLORSPACE_HINT)
                    }
                    add("wid" to widValue.toString())
                }
                add("idle" to "yes")
                add("keep-open" to "yes")
                add("hwdec" to if (hwdec) HWDEC_HARDWARE else HWDEC_SOFTWARE)
                add("cache" to "yes")
                add("demuxer-max-bytes" to maxBytes)
                add("demuxer-max-back-bytes" to "33554432")
                if (audioOnly) {
                    add("ao" to "null")
                }
                add("audio-fallback-to-null" to "yes")
                add("ytdl" to "no")
                addAll(extra)
            }
        }

        internal fun extraOptions(): List<Pair<String, String>> =
            System.getProperty(PROPERTY_MPV_OPTIONS).orEmpty()
                .split(';')
                .mapNotNull { entry ->
                    val index = entry.indexOf('=')
                    if (index <= 0) return@mapNotNull null
                    val key = entry.substring(0, index).trim()
                    if (key.isEmpty()) null else key to entry.substring(index + 1).trim()
                }

        private fun logOverrides(options: List<Pair<String, String>>) {
            val risky = options.map { it.first }.filter { it in GUARDED_OPTIONS }
            if (risky.isEmpty()) return
            AppLog.i("echo-mpv-options override: " + risky.joinToString(","))
        }

        private fun voDriver(): String =
            System.getProperty(PROPERTY_VO).orEmpty().trim().ifEmpty { VO_GPU_NEXT }

        private val GUARDED_OPTIONS = listOf("wid", "config")

        private const val VO_GPU_NEXT = "gpu-next"

        private const val VO_LIBMPV = "libmpv"

        private const val TARGET_COLORSPACE_HINT = "auto"

        private const val PROPERTY_VO = "avbox.desktop.vo"

        private const val PROPERTY_MPV_OPTIONS = "avbox.desktop.mpvOptions"

        private const val HWDEC_HARDWARE = "auto-safe"

        private const val HWDEC_SOFTWARE = "no"

        private fun bufferBytes(): String =
            (KV.get(KVKeys.DESKTOP_BUFFER_MB, 64).coerceIn(32, 1024) * 1024L * 1024L).toString()
    }
}
