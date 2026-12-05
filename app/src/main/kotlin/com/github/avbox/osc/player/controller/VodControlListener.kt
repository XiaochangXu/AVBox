package com.github.avbox.osc.player.controller

import com.github.avbox.osc.bean.ParseBean

import org.json.JSONObject

import java.util.HashMap

interface VodControlListener {
    fun playNext(rmProgress: Boolean)

    fun playPre()

    fun prepared()

    fun changeParse(pb: ParseBean)

    fun updatePlayerCfg(
        suppressAutoSwitch: Boolean = false,
        suppressDecodeFallback: Boolean = false,
        mutate: (JSONObject) -> Unit,
    )

    fun replay(replay: Boolean)

    fun onNearEndProgress(positionMs: Long, durationMs: Long)

    fun selectSubtitle()

    fun selectAudioTrack()

    fun selectVideoTrack()

    fun showDanmuSetting()

    fun showEpisodes()

    fun toggleDanmu(): Boolean

    fun searchDanmuUi(longClick: Boolean)

    fun clickCast()

    fun requestFullscreen() = Unit
}
