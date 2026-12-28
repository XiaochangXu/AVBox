package com.github.avbox.desktop

import com.github.avbox.osc.bean.VodInfo
import com.github.avbox.osc.data.AppGraph
import com.github.avbox.osc.data.HistoryWriter
import com.github.avbox.osc.data.PlaybackProgress
import com.github.avbox.osc.data.WatchHistoryTracker
import com.github.avbox.osc.data.WatchProgressStore
import com.github.avbox.osc.util.AppLog
import com.github.avbox.osc.util.MD5

internal class DesktopProgressReporter(private val host: DesktopPlaybackSession) {

    @Volatile
    private var lastSaveAt = 0L

    private val watchTracker = WatchHistoryTracker()

    fun reset() {
        lastSaveAt = 0
        watchTracker.reset()
    }

    fun progressKey(sourceKey: String?, vod: VodInfo, series: VodInfo.VodSeries): String =
        (sourceKey ?: "") + (vod.id ?: "") + (vod.playFlag ?: "") + vod.playIndex + (series.name ?: "")

    fun skipKey(sourceKey: String?, vod: VodInfo): String? {
        val id = vod.id.orEmpty()
        val key = sourceKey ?: vod.sourceKey.orEmpty()
        if (id.isEmpty() || key.isEmpty()) return null
        return key + "|" + id
    }

    suspend fun readSaved(key: String?): Long {
        if (key.isNullOrEmpty()) return 0L
        return try {
            val cached = WatchProgressStore.submitAndAwait {
                AppGraph.cacheRepository.get(MD5.string2MD5(key))
            }
            AppLog.d(TAG, "echo-progress read saved=$cached")
            (cached as? Long) ?: 0L
        } catch (th: Throwable) {
            AppLog.e(TAG, "read saved progress failed", th)
            0L
        }
    }

    fun maybeSave(snapshot: DesktopMpvKernel.Snapshot) {
        val playing = !host.liveMode && host.loadCompleted && !host.skipEndHandled &&
            !host.progressSuspended && host.playing && !snapshot.paused && !snapshot.buffering && !snapshot.ended
        syncWatchHistory(playing)
        if (host.liveMode || !host.loadCompleted || host.skipEndHandled || host.progressSuspended) return
        if (snapshot.positionMs <= 0 || snapshot.durationMs <= 0) return
        val now = System.currentTimeMillis()
        if (now - lastSaveAt < SAVE_INTERVAL_MS) return
        lastSaveAt = now
        WatchProgressStore.noteDuration(owner(), snapshot.durationMs)
        PlaybackProgress.onProgress(host.vod, snapshot.positionMs.toInt(), snapshot.durationMs.toInt())
        WatchProgressStore.save(owner(), host.progressKey, snapshot.positionMs, snapshot.durationMs)
    }

    fun flush(positionMs: Long, durationMs: Long) {
        syncWatchHistory(playing = false)
        if (host.liveMode || host.vod == null || host.progressSuspended) return
        AppLog.d(TAG, "echo-progress flush pos=$positionMs dur=$durationMs end=${isPlayedToEnd(positionMs, durationMs)}")
        if (positionMs <= 0) return
        WatchProgressStore.noteDuration(owner(), durationMs)
        if (isPlayedToEnd(positionMs, durationMs)) {
            finish(durationMs)
            return
        }
        PlaybackProgress.flush(host.vod, positionMs.toInt(), durationMs.toInt())
        WatchProgressStore.save(owner(), host.progressKey, positionMs, durationMs)
    }

    fun owner(): String? = WatchProgressStore.ownerOf(host.vod)

    private fun syncWatchHistory(playing: Boolean) {
        val result = watchTracker.update(
            token = host.progressKey,
            sourceKey = host.sourceKey ?: host.vod?.sourceKey.orEmpty(),
            vod = host.vod,
            playing = playing,
            nowMs = System.nanoTime() / 1_000_000L,
        )
        HistoryWriter.applyWatchResult(result)
    }

    private fun finish(durationMs: Long) {
        AppLog.d(TAG, "echo-progress finish dur=$durationMs")
        if (durationMs > 0) {
            PlaybackProgress.flush(host.vod, durationMs.toInt(), durationMs.toInt())
        }
        WatchProgressStore.clear(owner(), host.progressKey)
        host.lastPositionMs = 0
    }

    private fun isPlayedToEnd(positionMs: Long, durationMs: Long): Boolean =
        durationMs > 0 && positionMs >= durationMs - RESUME_END_GUARD_MS

    private companion object {

        private const val TAG = "DesktopPlayback"

        private const val SAVE_INTERVAL_MS = 5_000L
    }
}
