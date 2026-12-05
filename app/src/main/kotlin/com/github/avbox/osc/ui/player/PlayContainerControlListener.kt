package com.github.avbox.osc.ui.player

import com.github.avbox.osc.api.ApiConfig
import com.github.avbox.osc.bean.ParseBean
import com.github.avbox.osc.data.WatchProgressStore
import com.github.avbox.osc.data.settings.DanmuSettingsStore
import com.github.avbox.osc.player.controller.VodControlListener
import com.github.avbox.osc.player.state.DanmuSettingSheetState
import com.github.avbox.osc.ui.settings.danmuSettingsActions
import com.github.avbox.osc.ui.settings.toUi
import com.github.avbox.osc.util.AppLog
import org.json.JSONObject
import java.util.HashMap

class PlayContainerControlListener(private val container: PlayContainer) : VodControlListener {

    override fun showDanmuSetting() {
        if (!container.isAttached()) return
        container.playerController.getUiState().openDanmuSettingSheet(
            DanmuSettingSheetState(
                onOpenSearch = { container.openDanmuSearchSheet() },
                settings = { DanmuSettingsStore.current.toUi() },
                actions = danmuSettingsActions(),
                onReset = {
                    DanmuSettingsStore.reset()
                    container.applyDanmuSettings(false)
                },
                onSettingsApplied = { forColor -> container.applyDanmuSettings(forColor) },
            ),
        )
    }

    override fun toggleDanmu(): Boolean {
        val danmu = container.danmuLoadController ?: return false
        return danmu.toggle()
    }

    override fun showEpisodes() {
        container.pageHostRef?.showEpisodeSheet()
    }

    override fun searchDanmuUi(longClick: Boolean) {
        val vod = container.scheduler.vod()
        val series = if (vod == null) {
            null
        } else {
            container.scheduler.currentSeries(vod.playFlag, vod.playIndex)
        }
        ApiConfig.get().searchDanmuUi(
            vod?.name ?: "",
            series?.name ?: "",
            longClick,
        )
    }

    override fun playNext(rmProgress: Boolean) {
        val preProgressKey = container.scheduler.progressKey()
        val preOwner = container.scheduler.progressOwner()
        container.playNext(rmProgress)
        if (rmProgress && preProgressKey != null) {
            WatchProgressStore.clear(preOwner ?: "", preProgressKey, discard = true)
        }
    }

    override fun playPre() {
        container.playPrevious()
    }

    override fun changeParse(pb: ParseBean) {
        container.scheduler.requestParse(pb)
    }

    override fun updatePlayerCfg(
        suppressAutoSwitch: Boolean,
        suppressDecodeFallback: Boolean,
        mutate: (JSONObject) -> Unit,
    ) {
        container.scheduler.updatePlayerCfg(mutate, suppressAutoSwitch, suppressDecodeFallback)
    }

    override fun replay(replay: Boolean) {
        container.reviveEngineIfReleased()
        container.scheduler.prepareUserReplay()
        if (replay) {
            container.playViaScheduler(true)
        } else {
            container.replayCurrentAddress()
        }
    }

    override fun onNearEndProgress(positionMs: Long, durationMs: Long) {
        container.scheduler.onNearEndProgress(positionMs, durationMs)
    }

    override fun selectSubtitle() {
        try {
            container.selectMySubtitle()
        } catch (e: Exception) {
            AppLog.e("PlayContainer", e)
        }
    }

    override fun selectAudioTrack() {
        container.selectMyAudioTrack()
    }

    override fun selectVideoTrack() {
        container.selectMyVideoTrack()
    }

    override fun prepared() {
        container.initSubtitleView()
    }

    override fun clickCast() {
        container.showCastDialog()
    }

    override fun requestFullscreen() {
        container.fullscreenListener?.invoke()
    }
}
