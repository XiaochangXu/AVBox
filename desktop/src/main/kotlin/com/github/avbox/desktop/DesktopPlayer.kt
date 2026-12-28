package com.github.avbox.desktop

import com.github.avbox.osc.bean.VodInfo
import com.github.avbox.osc.player.core.PlayState
import com.github.avbox.osc.player.gesture.VideoGestureActions
import com.github.avbox.osc.player.gesture.VideoGestureHandler
import com.github.avbox.osc.sourcedata.SourceQueries
import com.github.avbox.osc.util.AppLog
import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.KVKeys
import com.github.avbox.osc.util.SpeedFormat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.swing.SwingUtilities

internal object DesktopPlayer {

    private const val TAG = "DesktopPlayer"

    internal val directVideoEnabled =
        System.getProperty("avbox.desktop.directVideo", "true").toBoolean()

    private val ui = DesktopPlayerUi { session?.currentDecodeHardware() ?: DesktopContentPrefs.globalDecode() }

    private var gestureBaseMs = -1L

    private val gestureActions = object : VideoGestureActions {

        override fun inPlayback(): Boolean = ui.state.playState.isInPlaybackState

        override fun onSingleTap() {
            if (ui.state.locked) return
            if (window?.wasJustActivated() != true) session?.togglePause()
            ui.controlsVisible = true
            ui.interactionTick++
        }

        override fun onDoubleTapTogglePlay() {
            exitFullscreen()
        }

        override fun onLongPressStart() = Unit

        override fun onLongPressEnd() = Unit

        override fun onSeekPreview(totalDeltaX: Float) {
            val duration = ui.durationMs
            if (duration <= 0) return
            if (gestureBaseMs < 0) gestureBaseMs = ui.positionMs
            val delta = (totalDeltaX / GESTURE_SEEK_SPAN_PX * duration).toLong()
            val target = (gestureBaseMs + delta).coerceIn(0, duration)
            ui.state.updateSeekPreviewPositionMs(target)
            ui.state.updateDragging(true)
            ui.state.updateSeekHintVisible(true)
            ui.state.updateSeekHintForward(delta >= 0)
            ui.state.updateSeekHintText(formatTime(target))
        }

        override fun onSeekCommit() {
            val target = ui.state.seekPreviewPositionMs
            session?.seekTo(target)
            ui.state.updatePosition(target.toInt())
            ui.state.updateDragging(false)
            ui.state.updateSeekHintVisible(false)
            gestureBaseMs = -1
        }

        override fun onSeekCancel() {
            ui.state.updateDragging(false)
            ui.state.updateSeekHintVisible(false)
            gestureBaseMs = -1
        }

        override fun onBrightnessSlide(totalDeltaY: Float) = Unit

        override fun onVolumeSlide(totalDeltaY: Float) {
            val next = (ui.volume - totalDeltaY / GESTURE_VOLUME_SPAN_PX * 100f).toInt().coerceIn(0, 100)
            session?.setVolume(next)
            ui.state.updateSlideHintVisible(true)
            ui.state.updateSlideHintBrightness(false)
            ui.state.updateSlideHintText("音量 " + next + "%")
        }
    }

    private val gestureHandler = VideoGestureHandler(
        gestureActions,
        doubleTapTimeoutMs = DESKTOP_DOUBLE_TAP_TIMEOUT_MS,
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val subtitleController = DesktopSubtitleController(ui.subtitlePanel, scope) { path ->
        session?.setSubtitleFile(path)
    }

    private val playerActions = DesktopPlayerActions(
        ui = ui,
        subtitleController = subtitleController,
        session = { session },
        onToggleFullscreen = { window?.setFullscreen(!ui.fullscreen) },
        onCloseWindow = { stop() },
    )

    init {
        scope.launch {
            while (isActive) {
                delay(NET_SPEED_INTERVAL_MS)
                val bytesPerSecond = DesktopNetSpeed.sample()
                val topRight = SpeedFormat.displaySpeed(bytesPerSecond, true)
                val center = SpeedFormat.displaySpeed(bytesPerSecond, false)
                SwingUtilities.invokeLater {
                    ui.state.updateNetSpeedTopRight(topRight)
                    ui.state.updateNetSpeedCenter(center)
                }
            }
        }
    }

    private var queries: SourceQueries? = null

    private var session: DesktopPlaybackSession? = null

    private var window: DesktopPipWindow? = null

    fun install(queries: SourceQueries) {
        this.queries = queries
    }

    fun play(sourceKey: String?, vod: VodInfo) {
        val source = queries ?: run {
            AppLog.e(TAG, "source queries not installed", null)
            return
        }
        val active = session ?: DesktopPlaybackSession(
            ui = ui,
            queries = source,
            scope = scope,
            directVideo = directVideoEnabled,
            videoHwnd = { window?.videoHwnd() },
            videoLive = { window?.videoLive() },
        ).also { created ->
            created.start()
            session = created
        }
        ui.videoSuspended = true
        ui.danmuSessionOpen = true
        ensureWindow().show()
        active.play(sourceKey, vod)
    }

    fun playLive(url: String, headers: Map<String, String>, title: String) {
        val source = queries ?: run {
            AppLog.e(TAG, "source queries not installed", null)
            return
        }
        if (url.isEmpty()) return
        val active = session ?: DesktopPlaybackSession(
            ui = ui,
            queries = source,
            scope = scope,
            directVideo = directVideoEnabled,
            videoHwnd = { window?.videoHwnd() },
            videoLive = { window?.videoLive() },
        ).also { created ->
            created.start()
            session = created
        }
        ui.videoSuspended = true
        ui.danmuSessionOpen = true
        ensureWindow().show()
        active.playLive(url, headers, title)
    }

    fun playingVod(): VodInfo? = ui.state.sessionVod

    fun nodePlayInfo(): String = session?.nodePlayInfo()?.toString().orEmpty()

    fun pushDanmaku(url: String): Boolean {
        val active = session ?: return false
        active.loadDanmaku(url, "node")
        return true
    }

    fun clearDanmaku(): Boolean {
        val active = session ?: return false
        active.postToUi { active.clearDanmaku() }
        return true
    }

    fun dismissPlayerOverlay(): Boolean = window?.dismissOverlay() == true

    fun playEpisode(index: Int) {
        session?.playEpisode(index)
    }

    fun setEpisodeSheetOpen(open: Boolean) {
        ui.state.episodeSheetOpen = open
    }

    fun setPipOverlaySuspended(suspended: Boolean) {
        window?.setOverlaySuspended(suspended)
    }

    fun isFullscreen(): Boolean = ui.fullscreen && window?.isShowing() == true

    fun isBusy(): Boolean =
        ui.resolving || ui.state.playState.isInPlaybackState || ui.state.playState == PlayState.PREPARING

    fun exitFullscreen() {
        window?.setFullscreen(false)
        ui.subtitlePanel.sheetOpen = false
        ui.state.clearOverlays()
    }

    fun togglePause() {
        session?.togglePause()
        ui.controlsVisible = true
        ui.interactionTick++
    }

    fun seekBy(deltaMs: Long) {
        session?.seekBy(deltaMs)
    }

    fun close() {
        DesktopCrashLog.note("player close")
        subtitleController.close()
        ui.subtitlePanel.sheetOpen = false
        ui.state.clearOverlays()
        window?.dispose()
        window = null
        session?.close()
        session = null
        ui.frameSink = null
        ui.directVideo = false
        ui.danmuSessionOpen = true
        ui.overlaySuspended = false
    }

    fun shutdown() {
        DesktopCrashLog.note("player shutdown")
        close()
        scope.cancel()
    }

    fun stop() {
        DesktopCrashLog.note("player stop")
        session?.stop()
        window?.hide()
        subtitleController.close()
        ui.subtitlePanel.sheetOpen = false
        ui.state.clearOverlays()
    }

    fun setHwdec(enabled: Boolean) {
        ui.hwdec = enabled
        val active = session
        if (active == null) {
            KV.put(KVKeys.DESKTOP_HWDEC, enabled)
        } else {
            active.setHwdec(enabled)
        }
        AppLog.i("echo-player-hwdec enabled=$enabled")
    }

    fun invalidateContentPrefs() {
        SwingUtilities.invokeLater { session?.invalidatePrefs() }
    }

    fun setVideoScale(target: DesktopVideoScale) {
        ui.videoScale = target
        val active = session
        if (active == null) {
            KV.put(KVKeys.DESKTOP_VIDEO_SCALE, target.stored)
        } else {
            active.setVideoScale(target)
        }
        AppLog.i("echo-player-scale selected=" + target.stored)
    }

    fun setGlobalDecode(enabled: Boolean) {
        KV.put(KVKeys.DESKTOP_HWDEC, enabled)
        val active = session
        if (active == null) {
            ui.hwdec = enabled
        } else {
            active.applyGlobalDecode(enabled)
        }
        AppLog.i("echo-player-hwdec-global stored=$enabled")
    }

    fun setGlobalVideoScale(target: DesktopVideoScale) {
        KV.put(KVKeys.DESKTOP_VIDEO_SCALE, target.stored)
        val active = session
        if (active == null) {
            ui.videoScale = target
        } else {
            active.applyGlobalVideoScale(target)
        }
        AppLog.i("echo-player-scale-global stored=" + target.stored)
    }

    fun setSpeed(speed: Float) {
        ui.speed = speed
        session?.setSpeed(speed)
    }

    fun skipStartText(): String = session?.skipStartText().orEmpty()

    fun skipEndText(): String = session?.skipEndText().orEmpty()

    fun isSubtitlePanelOpen(): Boolean = ui.subtitlePanel.open || ui.subtitlePanel.sheetOpen

    fun closeSubtitlePanel() {
        val panel = ui.subtitlePanel
        val dismiss = panel.sheetDismiss
        if (panel.sheetOpen && dismiss != null) {
            dismiss()
        } else {
            panel.sheetOpen = false
        }
        subtitleController.close()
    }

    private fun ensureWindow(): DesktopPipWindow {
        window?.let { return it }
        val created = DesktopPipWindow(ui, actions) {
            DesktopPipContent(ui, actions, playerActions, gestureHandler, subtitleController, playerActions)
        }
        window = created
        return created
    }

    private val actions = object : DesktopPipWindow.Actions {

        override fun wasJustActivated(): Boolean = window?.wasJustActivated() == true

        override fun onPlayPause() {
            session?.togglePause()
        }

        override fun onSeek(positionMs: Long) {
            session?.seekTo(positionMs)
        }

        override fun onSeekStep(deltaMs: Long) {
            session?.seekBy(deltaMs)
        }

        override fun onVolumeChange(value: Int) {
            session?.setVolume(value)
        }

        override fun onCycleAudio() {
            session?.cycleAudio()
        }

        override fun onCycleSubtitle() {
            session?.cycleSubtitle()
        }

        override fun onCycleSpeed() {
            session?.cycleSpeed()
        }

        override fun onToggleFullscreen() {
            val current = window ?: return
            val next = !ui.fullscreen
            current.setFullscreen(next)
            if (!next) {
                ui.subtitlePanel.sheetOpen = false
                ui.state.clearOverlays()
            }
        }

        override fun onSurfaceSize(width: Int, height: Int) {
            session?.updateSurfaceSize(width, height)
        }

        override fun onClose() {
            stop()
        }

        override fun onDismissOverlay(): Boolean {
            val state = ui.state
            if (state.episodeSheetOpen) {
                setEpisodeSheetOpen(false)
                return true
            }
            if (state.selectDialog != null) {
                state.dismissSelectDialog()
                return true
            }
            if (state.paramsSheet != null) {
                state.dismissParamsSheet()
                return true
            }
            if (state.danmuSearchSheet != null) {
                state.dismissDanmuSearchSheet()
                return true
            }
            if (state.danmuSettingSheet != null) {
                state.dismissDanmuSettingSheet()
                return true
            }
            if (state.subtitleSearchSheet != null) {
                state.dismissSubtitleSearchSheet()
                return true
            }
            if (state.subtitleSheet != null) {
                state.dismissSubtitleSheet()
                return true
            }
            if (state.castSheet != null) {
                state.dismissCastSheet()
                return true
            }
            if (ui.subtitlePanel.sheetOpen) {
                closeSubtitlePanel()
                return true
            }
            if (!ui.subtitlePanel.open) return false
            subtitleController.close()
            return true
        }
    }

    private const val GESTURE_SEEK_SPAN_PX = 480f

    private const val GESTURE_VOLUME_SPAN_PX = 4f

    private const val NET_SPEED_INTERVAL_MS = 1_000L
}

// Windows 默认双击间隔 500ms；Compose Desktop 固定 300ms 会把正常双击判成两次单击
internal const val DESKTOP_DOUBLE_TAP_TIMEOUT_MS = 500L
