package com.github.avbox.osc.player.controller

import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Process
import android.os.SystemClock
import android.webkit.WebView
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import com.github.avbox.osc.R
import com.github.avbox.osc.data.settings.PlaybackSettingsStore
import com.github.avbox.osc.player.BasePlayerView
import com.github.avbox.osc.player.ExoPlayer
import com.github.avbox.osc.player.core.DecodeKindRule
import com.github.avbox.osc.player.core.PlayerDecodeKind
import com.github.avbox.osc.player.engine.AudioCodecChoice
import com.github.avbox.osc.player.engine.AudioDecoderLookup
import com.github.avbox.osc.player.core.PlayState
import com.github.avbox.osc.player.state.PlayerUiState
import com.github.avbox.osc.util.AppLog
import com.github.avbox.osc.player.PlayerTextFormat
import java.io.File
import java.lang.ref.WeakReference
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

private const val PSS_SAMPLE_INTERVAL_MS = 3000L
private const val ENV_CACHE_MS = 5000L

internal object InfoOsdText {

    fun refreshInfoOsd(
        context: Context,
        state: PlayerUiState,
        videoView: BasePlayerView?,
        activity: Activity?,
        speed: Long,
    ) {
        val view = videoView
        val exo = view?.mediaPlayer as? ExoPlayer
        val video = exo?.selectedVideoFormat
        val left = ArrayList<Pair<String, String>>()
        val right = ArrayList<Pair<String, String>>()

        left.add(context.getString(R.string.osd_video) to videoText(video, exo))
        left.add(context.getString(R.string.osd_decoder) to (exo?.videoDecoderName()?.takeIf { it.isNotEmpty() } ?: "-"))
        left.add(context.getString(R.string.osd_audio) to audioText(context, exo))

        exo?.sampleFrameRate()
        val throughput = runCatching {
            DefaultBandwidthMeter.getSingletonInstance(context).bitrateEstimate
        }.getOrDefault(0L)
        left.add(
            context.getString(R.string.osd_network) to
                (PlayerTextFormat.displaySpeed(speed, true) + " · " + bitrateText(throughput) + marginText(throughput, video))
        )
        left.add(context.getString(R.string.osd_memory) to memoryText(context))
        left.add(context.getString(R.string.osd_heap) to heapText())
        left.add(context.getString(R.string.osd_playback) to playbackText(context, state, exo))
        val footer = context.getString(R.string.osd_config) to configText(context, view, exo)
        left.add(
            context.getString(R.string.osd_conclusion) to
                context.getString(if (state.playState == PlayState.ERROR) R.string.osd_abnormal else R.string.osd_normal)
        )

        val now = SystemClock.elapsedRealtime()
        val cachedRight = cachedRightLines
        val sameActivity = cachedRightActivity?.get() === activity
        if (cachedRight != null && sameActivity && now - lastRightAt < ENV_CACHE_MS) {
            right.addAll(cachedRight)
        } else {
            right.add(
                context.getString(R.string.osd_device) to
                    (Build.MODEL + " / " + Build.DEVICE + " / " + (Build.SUPPORTED_ABIS.firstOrNull() ?: "-"))
            )
            right.add(context.getString(R.string.osd_system) to ("Android " + Build.VERSION.RELEASE + " / SDK " + Build.VERSION.SDK_INT))
            right.add(context.getString(R.string.osd_chip) to chipText())
            right.add(context.getString(R.string.osd_screen) to screenText(context, activity))
            right.add("WebView" to webViewText())
            right.add(context.getString(R.string.osd_network_env) to networkEnvText(context))
            cachedRightLines = right.toList()
            lastRightAt = now
            cachedRightActivity = WeakReference(activity)
        }

        state.updateInfoOsdLeft(left)
        state.updateInfoOsdRight(right)
        state.updateInfoOsdFooter(footer)
    }

    private fun videoText(format: Format?, exo: ExoPlayer?): String {
        if (format == null) return "-"
        val parts = ArrayList<String>()
        parts.add(videoCodecName(format))
        if (format.width > 0 && format.height > 0) parts.add(format.width.toString() + "x" + format.height)
        val fps = frameRateText(format, exo)
        if (fps.isNotEmpty()) parts.add(fps)
        val bitrate = bitrateText(format.bitrate.toLong())
        if (bitrate.isNotEmpty()) parts.add(bitrate)
        val codecs = format.codecs
        if (!codecs.isNullOrEmpty()) parts.add(codecs)
        return parts.joinToString(" · ")
    }

    private fun frameRateText(format: Format, exo: ExoPlayer?): String {
        if (format.frameRate > 0f) return format.frameRate.toInt().toString() + "fps"
        val measured = exo?.measuredFrameRate() ?: 0f
        if (measured <= 0f) return ""
        return String.format(Locale.US, "%.1ffps", measured)
    }

    private fun videoCodecName(format: Format): String = when (format.sampleMimeType) {
        MimeTypes.VIDEO_H264 -> "H.264"
        MimeTypes.VIDEO_H265 -> "H.265"
        MimeTypes.VIDEO_AV1 -> "AV1"
        MimeTypes.VIDEO_VP9 -> "VP9"
        MimeTypes.VIDEO_MP4V -> "MPEG-4"
        else -> format.sampleMimeType?.substringAfter('/')?.uppercase(Locale.US) ?: "-"
    }

    private fun audioText(context: Context, exo: ExoPlayer?): String {
        val format = exo?.selectedAudioFormat
        if (format == null) return "-"
        val parts = ArrayList<String>()
        val codecs = format.codecs
        parts.add(if (!codecs.isNullOrEmpty()) codecs else format.sampleMimeType?.substringAfter('/')?.uppercase(Locale.US) ?: "-")
        val probe = probeAudioCodec(format, exo)
        if (probe != null) {
            parts.add(decodeKindText(context, DecodeKindRule.kindOf(probe.choice.name, probe.choice.hardwareAccelerated, probe.choice.softwareOnly)))
            parts.add(probe.choice.name)
        }
        if (format.channelCount > 0) parts.add(format.channelCount.toString() + ".0")
        if (format.sampleRate > 0) {
            val khz = format.sampleRate / 1000f
            parts.add((if (khz % 1f == 0f) khz.toInt().toString() else String.format(Locale.US, "%.1f", khz)) + "kHz")
        }
        logAudioCodec(format, exo)
        return parts.joinToString(" · ")
    }

    private fun decodeKindText(context: Context, kind: PlayerDecodeKind): String = when (kind) {
        PlayerDecodeKind.HARDWARE -> context.getString(R.string.player_decode_hard)
        PlayerDecodeKind.SOFTWARE -> context.getString(R.string.player_decode_soft)
        PlayerDecodeKind.UNKNOWN -> "-"
    }

    private class AudioProbe(val choice: AudioCodecChoice, val source: String)

    private var lastLoggedAudioKey: String? = null

    private fun probeAudioCodec(format: Format, exo: ExoPlayer?): AudioProbe? {
        val live = exo?.audioCodecChoice()
        if (live != null) return AudioProbe(live, "live")
        val guess = AudioDecoderLookup.guessChoice(format) ?: return null
        return AudioProbe(guess.first, if (guess.second) "extension" else "predicted")
    }

    private fun logAudioCodec(format: Format, exo: ExoPlayer?) {
        val probe = probeAudioCodec(format, exo) ?: return
        val choice = probe.choice
        val key = probe.source + "|" + choice.name + "|" + choice.hardwareAccelerated + "|" + choice.softwareOnly
        if (key == lastLoggedAudioKey) return
        lastLoggedAudioKey = key
        AppLog.i(
            "echo-player-audio-codec: source=${probe.source} mime=${format.sampleMimeType} name=${choice.name}" +
                " hw=${choice.hardwareAccelerated} swOnly=${choice.softwareOnly}" +
                " kind=${DecodeKindRule.kindOf(choice.name, choice.hardwareAccelerated, choice.softwareOnly)}" +
                " renderer=${exo?.audioRendererName() ?: "-"}",
        )
    }

    private fun bitrateText(bps: Long): String {
        if (bps <= 0) return ""
        return String.format(Locale.US, "%.1fMbps", bps / 1000000f)
    }

    private fun marginText(throughput: Long, format: Format?): String {
        val bitrate = format?.bitrate ?: 0
        if (throughput <= 0 || bitrate <= 0) return ""
        return " · x" + String.format(Locale.US, "%.2f", throughput.toFloat() / bitrate)
    }

    private fun playbackText(context: Context, state: PlayerUiState, exo: ExoPlayer?): String {
        val parts = ArrayList<String>()
        parts.add(context.getString(playStateRes(state)))
        parts.add(timeText(state.position) + " / " + timeText(state.duration))
        parts.add(context.getString(R.string.osd_dropped_frames, exo?.droppedFrames() ?: 0L))
        parts.add(context.getString(R.string.osd_rebuffer, exo?.rebufferCount() ?: 0))
        return parts.joinToString(" · ")
    }

    private fun playStateRes(state: PlayerUiState): Int = when (state.playState) {
        PlayState.BUFFERING -> R.string.osd_state_buffering
        PlayState.PLAYING -> R.string.osd_state_playing
        PlayState.PAUSED -> R.string.osd_state_paused
        PlayState.COMPLETED -> R.string.osd_state_ended
        PlayState.ERROR -> R.string.osd_abnormal
        else -> R.string.osd_state_ready
    }

    private fun timeText(millis: Int): String {
        if (millis <= 0) return "00:00"
        val seconds = millis / 1000
        return String.format(Locale.US, "%02d:%02d", seconds / 60, seconds % 60)
    }

    private fun configText(context: Context, videoView: BasePlayerView?, exo: ExoPlayer?): String {
        val parts = ArrayList<String>()
        parts.add(context.getString(R.string.player_exo))
        parts.add(decodeKindText(context, exo?.videoDecodeKind() ?: PlayerDecodeKind.UNKNOWN))
        parts.add(if (videoView?.renderIsSurface == true) "Surface" else "Texture")
        parts.add(context.getString(R.string.osd_tunnel) + " " + onOffText(context, exo?.isTunnelingEnabled == true))
        parts.add(context.getString(R.string.osd_frame_rate_match) + " " + onOffText(context, false))
        parts.add(context.getString(R.string.osd_preload) + " " + onOffText(context, PlaybackSettingsStore.current.preloadNextEpisode))
        parts.add(context.getString(R.string.osd_cache) + " " + onOffText(context, PlaybackSettingsStore.current.playCache))
        return parts.joinToString(" · ")
    }

    private fun onOffText(context: Context, on: Boolean): String = context.getString(if (on) R.string.common_on else R.string.common_off)

    private fun chipText(): String {
        val parts = ArrayList<String>()
        if (Build.VERSION.SDK_INT >= 31) {
            Build.SOC_MODEL?.takeIf { it.isNotBlank() }?.let { parts.add(it) }
        }
        Build.HARDWARE?.takeIf { it.isNotBlank() }?.let { parts.add(it) }
        Build.BOARD?.takeIf { it.isNotBlank() }?.let { parts.add(it) }
        return if (parts.isEmpty()) "-" else parts.joinToString(" / ")
    }

    @Suppress("DEPRECATION")
    private fun screenText(context: Context, activity: Activity?): String {
        val display = activity?.windowManager?.defaultDisplay ?: return "-"
        val parts = ArrayList<String>()
        val mode = display?.mode
        if (mode != null) {
            parts.add(mode.physicalWidth.toString() + "x" + mode.physicalHeight)
        } else {
            parts.add(context.resources.displayMetrics.widthPixels.toString() + "x" + context.resources.displayMetrics.heightPixels)
        }
        parts.add(String.format(Locale.US, "%.0fHz", display.refreshRate))
        return parts.joinToString(" · ")
    }

    private fun webViewText(): String {
        if (Build.VERSION.SDK_INT < 26) return "-"
        return WebView.getCurrentWebViewPackage()?.versionName ?: "-"
    }

    private val memoryExecutor by lazy {
        Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "echo-osd-mem").apply { isDaemon = true }
        }
    }
    private val memorySampling = AtomicBoolean(false)

    @Volatile
    private var cachedPssKb = 0L
    private var lastPssSampleAt = 0L

    private var cachedRightLines: List<Pair<String, String>>? = null
    private var lastRightAt = 0L
    private var cachedRightActivity: WeakReference<Activity>? = null

    private fun memoryText(context: Context): String {
        val now = SystemClock.elapsedRealtime()
        if (now - lastPssSampleAt >= PSS_SAMPLE_INTERVAL_MS && memorySampling.compareAndSet(false, true)) {
            lastPssSampleAt = now
            memoryExecutor.execute {
                try {
                    readPssKb(context)?.let { cachedPssKb = it }
                } finally {
                    memorySampling.set(false)
                }
            }
        }
        val pss = cachedPssKb
        if (pss <= 0L) return "-"
        return String.format(Locale.US, "%.0fMB", pss / 1024f)
    }

    private fun readPssKb(context: Context): Long? = readSelfPssKb() ?: processPssKb(context)

    private fun readSelfPssKb(): Long? = runCatching {
        File("/proc/self/smaps_rollup").useLines { lines ->
            lines.firstOrNull { it.startsWith("Pss:") }
                ?.filter { it.isDigit() }
                ?.toLongOrNull()
                ?.takeIf { it > 0 }
        }
    }.getOrNull()

    private fun processPssKb(context: Context): Long? {
        val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return null
        val pss = runCatching {
            manager.getProcessMemoryInfo(intArrayOf(Process.myPid())).firstOrNull()?.totalPss ?: 0
        }.getOrDefault(0)
        return if (pss > 0) pss.toLong() else null
    }

    private fun heapText(): String {
        val runtime = Runtime.getRuntime()
        val max = runtime.maxMemory() / 1048576L
        if (max <= 0) return "-"
        val used = (runtime.totalMemory() - runtime.freeMemory()) / 1048576L
        return used.toString() + "/" + max + "MB"
    }

    private fun networkEnvText(context: Context): String {
        val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return "-"
        val network = manager.activeNetwork ?: return "offline"
        val capabilities = manager.getNetworkCapabilities(network) ?: return "offline"
        val type = when {
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "WiFi"
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> "Other"
        }
        val validated = if (capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) "validated" else "unvalidated"
        return type + " / " + validated + (if (manager.isActiveNetworkMetered) " metered" else " unmetered")
    }

    fun readNetType(context: Context, state: PlayerUiState) {
        state.updateNetType(netTypeText(context))
    }

    private fun netTypeText(context: Context): String {
        val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return ""
        val active = manager.activeNetwork ?: return ""
        val capabilities = manager.getNetworkCapabilities(active) ?: return ""
        return when {
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "WiFi"
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ->
                context.getString(R.string.net_type_ethernet)
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ->
                context.getString(R.string.net_type_mobile)
            else -> ""
        }
    }

    fun readBattery(context: Context, state: PlayerUiState) {
        runCatching {
            val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
                ?: return
            val level = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            state.updateBatteryPercent(if (level in 0..100) level else -1)
            val status = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_STATUS)
            state.updateBatteryCharging(
                status == BatteryManager.BATTERY_STATUS_CHARGING ||
                    status == BatteryManager.BATTERY_STATUS_FULL,
            )
        }
    }
}
