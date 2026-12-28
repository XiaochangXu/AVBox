package com.github.avbox.desktop

import com.github.avbox.osc.bean.VodInfo
import com.github.avbox.osc.data.PlaybackDataPorts
import com.github.avbox.osc.data.PlaybackPorts
import com.github.avbox.osc.util.AppLog
import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.KVKeys

object DesktopPlaybackPorts {

    private const val TAG = "DesktopPlaybackPorts"

    @Volatile
    private var vod: VodInfo? = null

    @Volatile
    private var attachedPage: Boolean = false

    fun install() {
        PlaybackPorts.ports = object : PlaybackDataPorts {

            override fun currentVod(): VodInfo? = vod

            override fun isLiveMode(): Boolean = KV.get(KVKeys.PLAYER_IS_LIVE, false)

            override fun hasAttachedPage(): Boolean = attachedPage

            override fun discardStartedContentOf(owners: List<String>) {
                AppLog.i("$TAG discard started content skipped: owners=" + owners.size)
            }

            override fun onProgressKeysCleared(keys: List<String>) {
                AppLog.i("$TAG progress keys cleared skipped: keys=" + keys.size)
            }
        }
        AppLog.i("$TAG installed")
    }

    fun updatePlayback(current: VodInfo?, attached: Boolean) {
        vod = current
        attachedPage = attached
    }

    fun close() {
        PlaybackPorts.ports = null
        vod = null
        attachedPage = false
    }
}
