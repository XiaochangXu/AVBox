package com.github.avbox.osc.ui

import com.github.avbox.osc.bean.VodInfo
import com.github.avbox.osc.player.PlaybackSession
import com.github.avbox.osc.sourcedata.PlayUrlOptions
import com.github.avbox.osc.util.AppLog
import com.github.avbox.osc.util.EpisodeMatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject

internal interface DetailPlaybackControllerPort {
    val selection: Flow<Any?>
    val quality: Flow<JSONObject?>
    val persistedPlayerCfg: Flow<String?>

    fun vod(): VodInfo?
}

internal interface DetailPlaybackEnginePort {
    fun peekEngine(): Any?

    fun controllerOf(engine: Any): DetailPlaybackControllerPort?
}

internal interface DetailPlaybackSyncHistory {
    fun updateRecord(sourceKey: String, info: VodInfo)
}

internal interface DetailPlaybackSyncHost {
    fun info(): VodInfo?

    fun sourceKey(): String

    fun vodId(): String

    fun qualityOptions(): List<String>

    fun commitVodInfo(info: VodInfo)

    fun setQualityOptions(options: List<String>)

    fun setQualitySelected(position: Int)

    fun consumeManualLineSwitch(): Boolean
}

internal class DetailPlaybackSyncCoordinator(
    private val scope: CoroutineScope,
    private val engineSource: DetailPlaybackEnginePort,
    private val history: DetailPlaybackSyncHistory,
    private val host: DetailPlaybackSyncHost,
) {

    private var engineStateJob: Job? = null

    init {
        observeEngineState()
    }

    fun preparePlaySession(): PlaybackSession? {
        val info = host.info() ?: return null
        val list = info.seriesMap?.get(info.playFlag) ?: return null
        if (list.isEmpty()) return null
        val preview = info.copy(
            playNote = playNoteOf(info, info.playFlag, info.playIndex),
            seriesFlags = copySeriesFlags(info.seriesFlags),
            seriesMap = copySeriesMap(info.seriesMap),
        )
        return PlaybackSession(preview, host.sourceKey(), host.consumeManualLineSwitch())
    }

    fun syncEpisodeAfterMusicReturn() {
        val info = host.info() ?: return
        val playing = peekController()?.vod() ?: return
        if (playing.id != info.id) return
        if (playing.playFlag == info.playFlag && playing.playIndex == info.playIndex) return
        syncPlayingVodInfo(playing)
    }

    private fun peekController(): DetailPlaybackControllerPort? =
        engineSource.peekEngine()?.let { engineSource.controllerOf(it) }

    private fun observeEngineState() {
        if (engineStateJob?.isActive == true) return
        engineStateJob = scope.launch {
            while (isActive) {
                val engine = engineSource.peekEngine()
                val controller = engine?.let { engineSource.controllerOf(it) }
                if (engine == null || controller == null) {
                    delay(IDLE_POLL_MS)
                    continue
                }
                val subscriptions = launch {
                    launch {
                        controller.selection.collect {
                            val playing = controller.vod() ?: return@collect
                            syncPlayingVodInfo(playing)
                        }
                    }
                    launch {
                        controller.quality.collect { result ->
                            val playing = controller.vod() ?: return@collect
                            val info = host.info() ?: return@collect
                            if (playing.id != info.id || playing.sourceKey != info.sourceKey) return@collect
                            updateQualityOptions(result)
                        }
                    }
                    launch {
                        controller.persistedPlayerCfg.collect { cfg ->
                            val playing = controller.vod() ?: return@collect
                            val info = host.info() ?: return@collect
                            if (playing.id != info.id || playing.sourceKey != info.sourceKey) return@collect
                            if (cfg != null && info.playerCfg != cfg) {
                                val updated = info.copy(
                                    playerCfg = cfg,
                                    playNote = playNoteOf(info, info.playFlag, info.playIndex),
                                )
                                host.commitVodInfo(updated)
                                history.updateRecord(host.sourceKey(), updated)
                            }
                        }
                    }
                }
                while (isActive && engineSource.peekEngine() === engine) delay(ENGINE_WATCH_MS)
                subscriptions.cancel()
            }
        }
    }

    private fun updateQualityOptions(result: JSONObject?) {
        val options = PlayUrlOptions.names(result?.opt("url"))
        if (options == host.qualityOptions()) return
        host.setQualityOptions(options)
        host.setQualitySelected(0)
    }

    private fun syncPlayingVodInfo(playing: VodInfo) {
        val info = host.info() ?: return
        if (playing.id != info.id || playing.sourceKey != info.sourceKey) return
        val newFlag = playing.playFlag
        if (newFlag.isNullOrEmpty() || info.seriesMap?.containsKey(newFlag) != true) return
        val newList = info.seriesMap?.get(newFlag) ?: return
        if (newList.isEmpty()) return
        val playingList = playing.seriesMap?.get(newFlag)
        val playingSeries = playingList?.getOrNull(playing.playIndex.coerceIn(0, playingList.size - 1))
        val newIndex = EpisodeMatcher.sameEpisodeIndex(playingSeries, newList, playing.playIndex)
        val cfg = playing.playerCfg ?: info.playerCfg
        host.commitVodInfo(
            info.copy(
                playFlag = newFlag,
                playIndex = newIndex,
                playerCfg = cfg,
                playNote = playNoteOf(info, newFlag, newIndex),
            ),
        )
        AppLog.i("echo-detail sync -> $newFlag/$newIndex")
    }

    private fun playNoteOf(info: VodInfo, flag: String?, index: Int): String {
        return try {
            info.seriesMap?.get(flag)?.get(index)?.name ?: ""
        } catch (_: Throwable) {
            ""
        }
    }

    private fun copySeriesFlags(flags: ArrayList<VodInfo.VodSeriesFlag>?): ArrayList<VodInfo.VodSeriesFlag>? {
        if (flags == null) return null
        val copy = ArrayList<VodInfo.VodSeriesFlag>(flags.size)
        for (flag in flags) {
            copy.add(VodInfo.VodSeriesFlag(flag.name))
        }
        return copy
    }

    private fun copySeriesMap(
        map: LinkedHashMap<String?, MutableList<VodInfo.VodSeries>>?,
    ): LinkedHashMap<String?, MutableList<VodInfo.VodSeries>>? {
        if (map == null) return null
        val copy = LinkedHashMap<String?, MutableList<VodInfo.VodSeries>>()
        for ((flag, list) in map) {
            val items = ArrayList<VodInfo.VodSeries>(list.size)
            for (series in list) {
                items.add(VodInfo.VodSeries(series.name, series.url))
            }
            copy[flag] = items
        }
        return copy
    }

    companion object {
        private const val IDLE_POLL_MS = 250L
        private const val ENGINE_WATCH_MS = 500L
    }
}
