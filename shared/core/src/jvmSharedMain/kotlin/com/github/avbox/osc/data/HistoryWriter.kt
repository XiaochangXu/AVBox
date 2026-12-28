package com.github.avbox.osc.data

import com.github.avbox.osc.event.UiChange
import com.github.avbox.osc.event.UiEvents

import com.github.avbox.osc.bean.VodInfo
import com.github.avbox.osc.data.settings.UiSettingsStore
import com.github.avbox.osc.util.AppLog
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlinx.coroutines.runBlocking

object HistoryWriter {

    private val writer: ExecutorService by lazy {
        Executors.newSingleThreadExecutor { runnable -> Thread(runnable, "vod-history-writer") }
    }

    fun write(sourceKey: String, info: VodInfo) {
        val snapshot = info.copy()
        writer.execute { writeNow(sourceKey, snapshot) }
    }

    fun touch(sourceKey: String?, info: VodInfo?) {
        val vod = info ?: return
        val vodId = vod.id?.takeIf { it.isNotEmpty() }
        val key = resolveWriteKey(sourceKey, vod)
        if (vodId == null || key.isEmpty()) {
            AppLog.i("echo-history touch skipped key=" + key + " id=" + vod.id)
            return
        }
        writer.execute { touchNow(key, vodId) }
    }

    fun updateData(sourceKey: String?, info: VodInfo?) {
        val vod = info ?: return
        val snapshot = vod.copy()
        writer.execute { updateDataNow(sourceKey, snapshot) }
    }

    fun applyWatchResult(result: WatchHistoryTracker.Result) {
        val vod = result.vod ?: return
        when (result.action) {
            WatchHistoryTracker.Action.WRITE -> write(result.sourceKey, vod)
            WatchHistoryTracker.Action.TOUCH -> touch(result.sourceKey, vod)
            null -> Unit
        }
    }

    internal fun resolveWriteKey(sourceKey: String?, info: VodInfo): String =
        sourceKey?.takeIf { it.isNotEmpty() } ?: info.sourceKey.orEmpty()

    internal fun prepareRecord(sourceKey: String, info: VodInfo): VodInfo {
        val playNote = info.seriesMap?.get(info.playFlag)?.getOrNull(info.playIndex)?.name ?: info.playNote.orEmpty()
        return info.copy(sourceKey = sourceKey, playNote = playNote)
    }

    private fun touchNow(sourceKey: String, vodId: String) {
        val updated = try {
            runBlocking { AppGraph.historyRepository.touchVodRecord(sourceKey, vodId) }
        } catch (th: Throwable) {
            AppLog.e("HistoryWriter", "echo-history touch failed: " + th, th)
            return
        }
        if (!updated) {
            AppLog.i("echo-history touch no-row key=" + sourceKey + "|" + vodId)
            return
        }
        AppLog.i("echo-history touch key=" + sourceKey + "|" + vodId)
        UiEvents.post(UiChange.HistoryChanged)
    }

    private fun writeNow(sourceKey: String, info: VodInfo) {
        val key = resolveWriteKey(sourceKey, info)
        if (key.isEmpty() || info.id.isNullOrEmpty()) {
            AppLog.i("echo-history write skipped key=" + key + " id=" + info.id)
            return
        }
        if (UiSettingsStore.current.incognito) return
        val record = prepareRecord(key, info)
        try {
            runBlocking { AppGraph.historyRepository.insertVodRecord(key, record) }
        } catch (th: Throwable) {
            AppLog.e("HistoryWriter", "echo-history insert failed: " + th, th)
            return
        }
        runCatching { EpisodeTotals.putFromVod(record) }
        UiEvents.post(UiChange.HistoryChanged)
    }

    private fun updateDataNow(sourceKey: String?, info: VodInfo) {
        val key = resolveWriteKey(sourceKey, info)
        if (key.isEmpty() || info.id.isNullOrEmpty() || UiSettingsStore.current.incognito) return
        try {
            runBlocking {
                AppGraph.historyRepository.updateVodRecordData(key, prepareRecord(key, info))
            }
        } catch (th: Throwable) {
            AppLog.e("HistoryWriter", "echo-history update data failed: " + th, th)
        }
    }
}
