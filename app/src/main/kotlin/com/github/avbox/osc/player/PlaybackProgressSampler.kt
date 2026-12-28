package com.github.avbox.osc.player

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.github.avbox.osc.data.HistoryWriter
import com.github.avbox.osc.data.PlaybackProgress
import com.github.avbox.osc.data.WatchHistoryTracker
import com.github.avbox.osc.data.WatchProgressStore
import com.github.avbox.osc.player.core.PlayState
import com.github.avbox.osc.util.AppLog

class PlaybackProgressSampler(private val host: Host) {

    interface Host {
        fun playerView(): PlayerKernelView?
        fun playbackController(): PlaybackController
        fun isLive(): Boolean
    }

    private val main = Handler(Looper.getMainLooper())

    private var ticking = false

    private val watchTracker = WatchHistoryTracker()

    private val watchTimerRunnable = Runnable { syncWatchTracker() }

    private val tickRunnable = object : Runnable {
        override fun run() {
            ticking = false
            val view = host.playerView() ?: return
            if (!ProgressSampling.keepsTicking(view.playState, host.isLive())) return
            sample()
            syncWatchTracker()
            scheduleTick()
        }
    }

    fun onPlayStateChanged(state: PlayState) {
        if (host.isLive()) {
            stop()
            syncWatchTracker()
            return
        }
        when (state) {
            PlayState.PLAYING -> {
                sample()
                scheduleTick()
            }

            PlayState.BUFFERING, PlayState.BUFFERED -> scheduleTick()

            PlayState.PAUSED, PlayState.IDLE -> {
                stop()
                flush()
            }

            PlayState.COMPLETED -> {
                stop()
                markFinished()
            }

            PlayState.PREPARING, PlayState.PREPARED, PlayState.ERROR, PlayState.START_ABORT -> stop()
        }
        syncWatchTracker()
    }

    fun onSinkSave(progressKey: String?, positionMs: Long) {
        val view = host.playerView() ?: return
        val controller = host.playbackController()
        if (ProgressSampling.switchInFlight(controller.startedProgressKey(), controller.progressKey())) {
            AppLog.i("echo-progress sink skipped: content switch in flight key=" + progressKey)
            return
        }
        WatchProgressStore.save(controller.progressOwner(), progressKey, positionMs, view.duration)
        if (positionMs <= 0) return
        val duration = view.duration
        if (duration <= 0) return
        PlaybackProgress.flush(controller.vod(), positionMs.toInt(), duration.toInt())
    }

    fun stop() {
        main.removeCallbacks(tickRunnable)
        main.removeCallbacks(watchTimerRunnable)
        ticking = false
    }

    fun flushNow() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            main.post { flushNow() }
            return
        }
        stop()
        flush()
        syncWatchTracker(forcePaused = true)
    }

    private fun syncWatchTracker(forcePaused: Boolean = false) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            main.post { syncWatchTracker(forcePaused) }
            return
        }
        val view = host.playerView()
        val controller = host.playbackController()
        val sameContent = controller.isSameStartedContent()
        val playing = !forcePaused && !host.isLive() && sameContent && view != null &&
            view.playState == PlayState.PLAYING && view.isPlaying
        val result = watchTracker.update(
            token = if (sameContent) controller.progressKey() else null,
            sourceKey = controller.sourceKey(),
            vod = if (sameContent) controller.vod() else null,
            playing = playing,
            nowMs = SystemClock.elapsedRealtime(),
        )
        HistoryWriter.applyWatchResult(result)
        main.removeCallbacks(watchTimerRunnable)
        val delay = result.nextDelayMs
        if (playing && delay != null) {
            main.postDelayed(watchTimerRunnable, delay)
        }
    }

    private fun scheduleTick() {
        if (ticking) return
        ticking = true
        main.postDelayed(tickRunnable, SAMPLE_INTERVAL_MS)
    }

    private fun sample() {
        val view = host.playerView() ?: return
        val controller = host.playbackController()
        val ready = ProgressSampling.shouldWrite(
            view.playState,
            view.isPlaying,
            host.isLive(),
            controller.isSameStartedContent(),
        )
        if (!ready) return
        val duration = view.duration
        val position = view.currentPosition
        if (duration <= 0 || position <= 0) return
        WatchProgressStore.save(controller.progressOwner(), controller.progressKey(), position, duration)
        PlaybackProgress.onProgress(controller.vod(), position.toInt(), duration.toInt())
        AppLog.i("echo-progress sample: pos=" + position + " dur=" + duration + " key=" + controller.progressKey())
    }

    private fun flush() {
        val view = host.playerView() ?: return
        val controller = host.playbackController()
        if (host.isLive() || !controller.isSameStartedContent()) return
        val duration = view.duration
        val position = view.currentPosition
        if (duration <= 0 || position <= 0) return
        WatchProgressStore.save(controller.progressOwner(), controller.progressKey(), position, duration)
        val written = PlaybackProgress.flush(controller.vod(), position.toInt(), duration.toInt())
        AppLog.i(
            "echo-progress flush: pos=" + position + " dur=" + duration
                + " written=" + written + " key=" + controller.progressKey()
        )
    }

    private fun markFinished() {
        val controller = host.playbackController()
        if (ProgressSampling.switchInFlight(controller.startedProgressKey(), controller.progressKey())) {
            AppLog.i("echo-progress finished skipped: content switch in flight")
            return
        }
        PlaybackProgress.markFinished(controller.vod())
        AppLog.i("echo-progress finished: key=" + controller.progressKey())
    }

    companion object {

        private const val SAMPLE_INTERVAL_MS = 5_000L
    }
}

object ProgressSampling {

    fun keepsTicking(state: PlayState, live: Boolean): Boolean {
        if (live) return false
        return state == PlayState.PLAYING || state == PlayState.BUFFERING || state == PlayState.BUFFERED
    }

    fun switchInFlight(startedKey: String?, progressKey: String?): Boolean {
        if (startedKey == null || progressKey == null) return false
        return startedKey != progressKey
    }

    fun sameContentRestart(startedPlaybackKey: String?, currentPlaybackKey: String?): Boolean {
        if (startedPlaybackKey.isNullOrEmpty() || currentPlaybackKey.isNullOrEmpty()) return false
        return startedPlaybackKey == currentPlaybackKey
    }

    fun restartKeepsProgress(
        userPickedLine: Boolean,
        startedPlaybackKey: String?,
        currentPlaybackKey: String?,
        refreshKeepsProgress: Boolean = false,
    ): Boolean = refreshKeepsProgress || userPickedLine || sameContentRestart(startedPlaybackKey, currentPlaybackKey)

    fun lineSwitchMigrate(
        userPickedLine: Boolean,
        startedKey: String?,
        targetKey: String?,
        position: Long,
    ): Boolean {
        if (!userPickedLine) return false
        if (startedKey.isNullOrEmpty() || targetKey.isNullOrEmpty()) return false
        if (startedKey == targetKey) return false
        return position > 0
    }

    fun shouldWrite(state: PlayState, playing: Boolean, live: Boolean, sameContent: Boolean): Boolean {
        if (live || !playing || !sameContent) return false
        return state == PlayState.PLAYING
    }
}
