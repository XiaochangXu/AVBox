package com.github.avbox.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import com.github.avbox.osc.player.core.PlayState
import com.github.avbox.osc.player.danmu.DanmuItem
import com.github.avbox.osc.player.state.PlayerUiState
import com.github.avbox.osc.util.PlayerTime

internal class DesktopPlayerUi(private val decodeHardware: () -> Boolean = { true }) {

    val state = PlayerUiState()

    val subtitlePanel = DesktopSubtitlePanelState()

    var frameSink: DesktopFrameSink? = null

    var directVideo: Boolean by mutableStateOf(false)

    var videoSuspended: Boolean by mutableStateOf(false)

    var firstFrameReady: Boolean by mutableStateOf(false)

    var overlaySuspended: Boolean by mutableStateOf(false)

    var windowMinimized: Boolean by mutableStateOf(false)

    var frameTick: Int by mutableStateOf(0)

    var danmuItems: List<DanmuItem> by mutableStateOf(emptyList())

    var danmuSessionOpen: Boolean by mutableStateOf(true)

    var videoScale: DesktopVideoScale by mutableStateOf(DesktopVideoScale.current())

    var title: String
        get() = state.title
        set(value) = state.updateTitle(value)

    var episode: String
        get() = state.episodeLabel
        set(value) = state.updateEpisodeLabel(value)

    var playState: PlayState by mutableStateOf(PlayState.IDLE)
        private set

    var paused: Boolean by mutableStateOf(false)

    var buffering: Boolean by mutableStateOf(false)

    var positionMs: Long by mutableStateOf(0L)

    var durationMs: Long by mutableStateOf(0L)

    var speed: Float by mutableStateOf(1f)

    var volume: Int by mutableStateOf(100)

    var controlsVisible: Boolean
        get() = state.controlsVisible
        set(value) {
            state.updateControlsVisible(value)
            state.updateTopLeftVisible(value)
            state.updateTopRightVisible(value)
            state.updateNetSpeedTopRightVisible(value)
        }

    var interactionTick: Int by mutableStateOf(0)

    var tip: String by mutableStateOf("")

    var tipError: Boolean by mutableStateOf(false)

    var tipLoading: Boolean by mutableStateOf(false)
        private set

    var fullscreen: Boolean by mutableStateOf(false)

    var live: Boolean by mutableStateOf(false)

    var videoWidth: Int by mutableStateOf(0)

    var videoHeight: Int by mutableStateOf(0)

    var audioTracks: List<DesktopMpvKernel.Track> by mutableStateOf(emptyList())

    var subtitleTracks: List<DesktopMpvKernel.Track> by mutableStateOf(emptyList())

    var resolving: Boolean by mutableStateOf(false)

    var hwdec: Boolean by mutableStateOf(runCatching { decodeHardware() }.getOrDefault(true))

    var paramsRequest: Int by mutableStateOf(0)

    var paramsHandled: Int by mutableStateOf(0)

    val tipVisible: Boolean get() = tip.isNotEmpty()

    fun pullFrame(): ImageBitmap? = frameSink?.pull()

    fun requestParams() {
        hwdec = runCatching { decodeHardware() }.getOrDefault(true)
        paramsRequest++
    }

    fun invalidateFrame() {
        frameSink?.invalidate()
    }

    val loadingVisible: Boolean
        get() = resolving || playState == PlayState.PREPARING || playState == PlayState.BUFFERING ||
            (directVideo && !firstFrameReady && playState.isInPlaybackState)

    init {
        state.updateBackVisible(true)
        controlsVisible = true
    }

    fun updatePlayState(value: PlayState) {
        playState = value
        state.updatePlayState(value)
    }

    fun applySnapshot(snapshot: DesktopMpvKernel.Snapshot) {
        positionMs = snapshot.positionMs
        durationMs = snapshot.durationMs
        paused = snapshot.paused
        buffering = snapshot.buffering
        speed = snapshot.speed
        volume = snapshot.volume
        if (snapshot.videoWidth > 0 && snapshot.videoHeight > 0) {
            videoWidth = snapshot.videoWidth
            videoHeight = snapshot.videoHeight
            state.updateVideoSize("${snapshot.videoWidth}×${snapshot.videoHeight}")
        }
        state.updatePosition(snapshot.positionMs.toInt())
        state.updateDuration(snapshot.durationMs.toInt())
        state.updateBufferedPercent(
            if (snapshot.durationMs > 0L) {
                ((snapshot.bufferedMs * 100L) / snapshot.durationMs).toInt().coerceIn(0, 100)
            } else {
                0
            },
        )
    }

    fun showSeekHint(currentMs: Long, targetMs: Long) {
        state.updateSeekHintForward(targetMs > currentMs)
        state.updateSeekHintText(PlayerTime.stringForTime(targetMs.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()))
        state.updateSeekHintVisible(true)
    }

    fun showTip(message: String, error: Boolean) {
        tip = message
        tipError = error
        tipLoading = false
        if (error) {
            state.applyTip(message, false, true)
        } else {
            state.applyTip("", false, false)
        }
    }

    fun showLoadingTip(message: String) {
        tip = message
        tipError = false
        tipLoading = true
        state.applyTip(message, true, false)
    }

    fun clearTip() {
        tip = ""
        tipError = false
        tipLoading = false
        state.applyTip("", false, false)
    }
}
