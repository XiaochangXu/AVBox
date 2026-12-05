package com.github.avbox.desktop

import com.github.avbox.osc.bean.VodInfo
import com.github.avbox.osc.data.AppGraph
import com.github.avbox.osc.data.HistoryWriter
import com.github.avbox.osc.data.PlaybackProgress
import com.github.avbox.osc.data.WatchProgressStore
import com.github.avbox.osc.util.AppLog
import com.github.avbox.osc.util.MD5

internal class DesktopProgressReporter(private val host: DesktopPlaybackSession) {

    @Volatile
    private var lastSaveAt = 0L

    @Volatile
    private var historySyncedKey = ""

    fun reset() {
        lastSaveAt = 0
        historySyncedKey = ""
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
        if (host.liveMode || !host.loadCompleted || host.skipEndHandled || host.progressSuspended) return
        if (snapshot.positionMs <= 0 || snapshot.durationMs <= 0) return
        val now = System.currentTimeMillis()
        if (now - lastSaveAt < SAVE_INTERVAL_MS) return
        lastSaveAt = now
        WatchProgressStore.noteDuration(owner(), snapshot.durationMs)
        PlaybackProgress.onProgress(host.vod, snapshot.positionMs.toInt(), snapshot.durationMs.toInt())
        WatchProgressStore.save(owner(), host.progressKey, snapshot.positionMs, snapshot.durationMs)
        noteHistory()
    }

    fun flush(positionMs: Long, durationMs: Long) {
        if (host.liveMode || host.vod == null || host.progressSuspended) return
        AppLog.d(TAG, "echo-progress flush pos=$positionMs dur=$durationMs end=${isPlayedToEnd(positionMs, durationMs)}")
        if (positionMs <= 0) return
        if (!noteHistory()) touchHistory()
        WatchProgressStore.noteDuration(owner(), durationMs)
        if (isPlayedToEnd(positionMs, durationMs)) {
            finish(durationMs)
            return
        }
        PlaybackProgress.flush(host.vod, positionMs.toInt(), durationMs.toInt())
        WatchProgressStore.save(owner(), host.progressKey, positionMs, durationMs)
    }

    fun owner(): String? = WatchProgressStore.ownerOf(host.vod)

    private fun finish(durationMs: Long) {
        AppLog.d(TAG, "echo-progress finish dur=$durationMs")
        if (durationMs > 0) {
            PlaybackProgress.flush(host.vod, durationMs.toInt(), durationMs.toInt())
        }
        WatchProgressStore.clear(owner(), host.progressKey)
        host.lastPositionMs = 0
    }

    private fun noteHistory(): Boolean {
        val info = host.vod ?: return false
        val key = host.progressKey ?: return false
        if (historySyncedKey == key) return false
        historySyncedKey = key
        AppLog.i("echo-history write key=$key playNote=${playNoteOf(info)}")
        HistoryWriter.write(host.sourceKey ?: info.sourceKey.orEmpty(), info.copy(playNote = playNoteOf(info)))
        return true
    }

    private fun touchHistory() {
        val info = host.vod ?: return
        HistoryWriter.touch(host.sourceKey ?: info.sourceKey.orEmpty(), info)
    }

    private fun playNoteOf(info: VodInfo): String =
        info.seriesMap?.get(info.playFlag)?.getOrNull(info.playIndex)?.name.orEmpty()

    private fun isPlayedToEnd(positionMs: Long, durationMs: Long): Boolean =
        durationMs > 0 && positionMs >= durationMs - RESUME_END_GUARD_MS

    private companion object {

        private const val TAG = "DesktopPlayback"

        private const val SAVE_INTERVAL_MS = 5_000L
    }
}
