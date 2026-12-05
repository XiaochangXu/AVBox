package com.github.avbox.osc.player

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.Surface
import android.view.SurfaceHolder
import androidx.media3.common.Effect
import androidx.media3.common.Format
import androidx.media3.common.Player
import androidx.media3.common.text.Cue
import com.github.avbox.osc.data.settings.PlaybackSettingsStore
import com.github.avbox.osc.player.core.CodecPreferences
import com.github.avbox.osc.player.core.KernelPlayer
import com.github.avbox.osc.player.core.PlayState
import com.github.avbox.osc.player.core.PlaybackStateMachine
import com.github.avbox.osc.player.core.PlayerDecodeKind
import com.github.avbox.osc.player.core.TrackInfo
import com.github.avbox.osc.player.core.TrackInfoBean
import com.github.avbox.osc.player.core.VideoCodecObserver
import com.github.avbox.osc.player.core.deriveKernelPlayState
import com.github.avbox.osc.player.engine.AudioCodecChoice
import com.github.avbox.osc.player.engine.PlayerEngine
import com.github.avbox.osc.player.engine.PlayerEngineConfig
import com.github.avbox.osc.player.effect.PictureEffectHost
import com.github.avbox.osc.player.effect.PictureEffects
import com.github.avbox.osc.util.KVKeys
import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.AppLog
import kotlinx.coroutines.flow.StateFlow

class ExoPlayer(context: Context) : KernelPlayer(), PictureEffectHost {

    private val appContext: Context = context.applicationContext

    private var engine: PlayerEngine? = null

    val stateMachine = PlaybackStateMachine()

    private val mainHandler = Handler(Looper.getMainLooper())

    override val playState: PlayState
        get() = stateMachine.currentState

    override val stateFlow: StateFlow<PlayState>
        get() = stateMachine.state

    private var onCuesListener: OnCuesListener? = null

    private var useDiskCacheFlag = false

    var videoCodecObserver: VideoCodecObserver? = null

    private var contentKeyValue = ""

    private var awaitingPrepared = false

    private var pendingSpeed: Float? = null

    override fun initPlayer() {
        val settings = PlaybackSettingsStore.current
        val config = PlayerEngineConfig(
            bufferTimes = bufferTimes(),
            tunnelingRequested = settings.playTunnel,
            surfaceRender = settings.playRender == 1,
            preferAac = settings.preferAac,
            dynamicScheduling = KV.get(
                KVKeys.EXO_VIDEO_DYNAMIC_SCHEDULING,
                KVKeys.EXO_VIDEO_DYNAMIC_SCHEDULING_DEFAULT,
            ),
            playbackLooper = if (PreloadManagerHolder.enabled()) PreloadManagerHolder.preloadLooper() else null,
            preloadTargetChecker = { url, headers -> PreloadManagerHolder.isPreloadTargetUrl(url, headers) },
            playCacheEnabled = { PlaybackSettingsStore.current.playCache },
            videoCodecObserver = videoCodecObserver,
        )
        val newEngine = PlayerEngine(appContext, config)
        engine = newEngine
        newEngine.useDiskCache = useDiskCacheFlag
        newEngine.setContentKey(contentKeyValue)
        pendingSpeed?.let { newEngine.setSpeed(it) }
        newEngine.videoSizeListener = PlayerEngine.VideoSizeListener { width, height, rotation ->
            playerEventListener?.onVideoSizeChanged(width, height)
            if (rotation > 0) {
                playerEventListener?.onInfo(MEDIA_INFO_VIDEO_ROTATION_CHANGED, rotation)
            }
        }
        newEngine.playbackStateListener = { state -> dispatchPlaybackState(state) }
        newEngine.kernelSignalListener = { dispatchKernelSignal() }
        newEngine.retryAsHlsListener = { awaitingPrepared = true }
        newEngine.addErrorListener { _, _ ->
            stateMachine.onError()
            playerEventListener?.onError()
        }
        newEngine.setOnCuesListener { cues -> onCuesListener?.onCues(cues) }
        AppLog.i("echo-m7b-engine-bridge-ready")
    }

    override fun setDataSource(path: String, headers: Map<String, String>?) {
        stateMachine.onContentReplaced()
        engine?.setDataSource(path, headers, KV.get(KVKeys.PLAYER_IS_LIVE, false))
    }

    fun reportedVideoSize(): IntArray? {
        val size = engine?.reportedVideoSize ?: return null
        if (size.width <= 0 || size.height <= 0) return null
        return intArrayOf(size.width, size.height)
    }

    override fun prepareAsync() {
        val current = engine ?: return
        PictureEffects.onPrepare(this, current.isTunnelingEnabled)
        current.setStartPosition(startPosition)
        if (!current.prepare()) return
        awaitingPrepared = true
        stateMachine.onPrepareRequested()
        markStartPositionApplied()
    }

    override fun start(): Boolean {
        val current = engine ?: return false
        if (!stateMachine.currentState.isInPlaybackState) return false
        current.start()
        stateMachine.onPlayRequested()
        return true
    }

    override fun pause(): Boolean {
        val current = engine ?: return false
        if (!stateMachine.currentState.isInPlaybackState) return false
        if (!current.isPlaying) return false
        current.pause()
        stateMachine.onPauseRequested()
        return true
    }

    override fun stop(): Boolean {
        val current = engine ?: return false
        if (stateMachine.currentState == PlayState.PAUSED) return false
        current.stop()
        stateMachine.onStopRequested()
        return true
    }

    override fun abortStart() {
        stateMachine.onStartAborted()
    }

    fun stopForFrameClear() {
        engine?.stop()
    }

    override fun reset() {
        awaitingPrepared = false
        engine?.reset()
        stateMachine.onReset()
    }

    override fun release() {
        PictureEffects.onPlayerReleased(this)
        engine?.release()
        engine = null
        awaitingPrepared = false
        stateMachine.onReset()
    }

    override fun keepRenderViewOnReset(): Boolean = true

    override fun resetTrackSelection() {
        engine?.resetTrackSelection()
    }

    override fun seekTo(time: Long) {
        if (stateMachine.currentState == PlayState.PAUSED) {
            stateMachine.onSeekWhilePaused()
        }
        engine?.seekTo(time)
    }

    override val isPlaying: Boolean get() = engine?.isPlaying ?: false

    override val currentPosition: Long get() = engine?.currentPosition ?: 0L

    override val duration: Long get() = engine?.duration ?: 0L

    override val bufferedPercentage: Int get() = engine?.bufferedPercentage ?: 0

    override val tcpSpeed: Long get() = engine?.tcpSpeed ?: 0L

    override val speed: Float get() = engine?.speed ?: pendingSpeed ?: 1f

    override fun setSpeed(speed: Float) {
        pendingSpeed = speed
        engine?.setSpeed(speed)
    }

    override fun setSurface(surface: Surface?) {
        engine?.setVideoSurface(surface)
    }

    override fun setDisplay(holder: SurfaceHolder?) {
        engine?.setDisplay(holder)
    }

    override fun clearDisplay() {
        engine?.clearVideoOutput()
    }

    override fun detachVideoSurface() {
        engine?.detachVideoSurface()
    }

    override fun setVolume(leftVolume: Float, rightVolume: Float) {
        engine?.setVolume(leftVolume, rightVolume)
    }

    override fun setLooping(isLooping: Boolean) {
        engine?.setLooping(isLooping)
    }

    override fun setOptions() {
        engine?.setOptions()
    }

    private fun dispatchPlaybackState(state: Int) {
        if (awaitingPrepared) {
            if (state == Player.STATE_READY) {
                awaitingPrepared = false
                stateMachine.onPrepared()
                stateMachine.onRenderingStart()
                val listener = playerEventListener ?: return
                listener.onPrepared()
                listener.onInfo(MEDIA_INFO_RENDERING_START, 0)
            }
            return
        }
        when (state) {
            Player.STATE_BUFFERING -> {
                stateMachine.onBufferingStart()
                playerEventListener?.onInfo(MEDIA_INFO_BUFFERING_START, engine?.bufferedPercentage ?: 0)
            }

            Player.STATE_READY -> {
                stateMachine.onBufferingEnd(engine?.kernelIsPlaying == true)
                playerEventListener?.onInfo(MEDIA_INFO_BUFFERING_END, engine?.bufferedPercentage ?: 0)
            }

            Player.STATE_ENDED -> {
                stateMachine.onCompletion()
                playerEventListener?.onCompletion()
            }
        }
    }

    private fun dispatchKernelSignal() {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            alignKernelPlayState()
        } else {
            mainHandler.post { alignKernelPlayState() }
        }
    }

    private fun alignKernelPlayState() {
        if (awaitingPrepared) return
        when (stateMachine.currentState) {
            PlayState.IDLE, PlayState.START_ABORT, PlayState.ERROR -> return
            else -> Unit
        }
        val current = engine ?: return
        val next = deriveKernelPlayState(
            current.kernelPlayback,
            current.kernelPlayWhenReady,
            current.kernelIsPlaying,
            current.kernelSuppressed,
        ) ?: return
        if (stateMachine.alignWithKernel(next)) {
            playerEventListener?.onKernelPlayStateChanged()
        }
    }

    fun setContentKey(key: String?) {
        contentKeyValue = key ?: ""
        engine?.setContentKey(contentKeyValue)
    }

    fun setUseDiskCache(enabled: Boolean) {
        useDiskCacheFlag = enabled
        engine?.useDiskCache = enabled
    }

    fun notifyVideoOutputResolution(width: Int, height: Int) {
        engine?.notifyVideoOutputResolution(width, height)
    }

    override fun redrawVideoFrame() {
        engine?.redrawVideoFrame()
    }

    override fun applyVideoEffects(effects: List<Effect>) {
        engine?.applyVideoEffects(effects)
    }

    override fun isPictureEffectsActive(): Boolean = engine?.isPictureEffectsActive ?: false

    override fun isPictureHdrSource(): Boolean = engine?.isPictureHdrSource ?: false

    val isTunnelingEnabled: Boolean
        get() = engine?.isTunnelingEnabled ?: false

    override fun getTrackInfo(): TrackInfo = engine?.getTrackInfo() ?: TrackInfo()

    override fun setTrack(track: TrackInfoBean?) {
        engine?.setTrack(track)
    }

    fun selectTrack(track: TrackInfoBean?) {
        engine?.selectTrack(track)
    }

    fun restoreTracks() {
        engine?.restoreTracks()
    }

    fun loadDefaultSubtitleTrack() {
        engine?.loadDefaultSubtitleTrack()
    }

    fun ensureSubtitleTrackSelected() {
        engine?.ensureSubtitleTrackSelected()
    }

    fun setOnCuesListener(listener: OnCuesListener?) {
        onCuesListener = listener
        engine?.setOnCuesListener(listener?.let { target -> { cues -> target.onCues(cues) } })
    }

    fun setInternalSubtitleDelay(milliseconds: Int) {
        engine?.setInternalSubtitleDelay(milliseconds)
    }

    fun droppedFrames(): Long = engine?.droppedFrames ?: 0L

    fun rebufferCount(): Int = engine?.rebufferCount ?: 0

    fun videoDecoderName(): String = engine?.videoDecoderName ?: ""

    fun videoDecodeKind(): PlayerDecodeKind = engine?.videoDecodeKind ?: PlayerDecodeKind.UNKNOWN

    fun audioCodecChoice(): AudioCodecChoice? = engine?.audioCodecChoice

    fun audioRendererName(): String? = engine?.audioRendererName

    fun measuredFrameRate(): Float = engine?.measuredFrameRate ?: 0f

    fun sampleFrameRate() {
        engine?.sampleFrameRate()
    }

    fun setFrameRateTracking(enabled: Boolean) {
        engine?.setFrameRateTracking(enabled)
    }

    val selectedVideoFormat: Format?
        get() = engine?.getSelectedVideoFormat()

    val selectedAudioFormat: Format?
        get() = engine?.getSelectedAudioFormat()

    fun lastErrorKind(): Int = engine?.lastErrorKind ?: ERROR_KIND_UNKNOWN

    fun lastErrorTrackKind(): Int = engine?.lastErrorTrackKind ?: ERROR_TRACK_UNKNOWN

    fun lastErrorFormatId(): String? = engine?.lastErrorFormatId

    fun lastErrorCodeName(): String? = engine?.lastErrorCodeName

    fun lastErrorHttpStatus(): Int = engine?.lastErrorHttpStatus ?: 0

    fun lastErrorExceedsDecodeCapability(): Boolean = engine?.lastErrorExceedsDecodeCapability ?: false

    fun lastErrorTenBitFormat(): Boolean = engine?.lastErrorTenBitFormat ?: false

    private fun bufferTimes(): Int =
        PlaybackSettingsStore.current.bufferTimes.coerceIn(1, 10)

    @JvmSuppressWildcards
    fun interface OnCuesListener {
        fun onCues(cues: List<Cue>)
    }

    companion object {

        const val ERROR_KIND_UNKNOWN = 0
        const val ERROR_KIND_NETWORK = 1
        const val ERROR_KIND_DECODE = 2

        const val ERROR_TRACK_UNKNOWN = 0
        const val ERROR_TRACK_AUDIO = 1
        const val ERROR_TRACK_VIDEO = 2

        @JvmStatic
        fun setPreferSoftwareDecode(prefer: Boolean) {
            CodecPreferences.preferSoftwareDecode = prefer
        }

        @JvmStatic
        fun isPreferSoftwareDecode(): Boolean = CodecPreferences.preferSoftwareDecode
    }
}
