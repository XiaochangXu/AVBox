package com.github.avbox.osc.data.settings

import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.KVKeys
import com.google.gson.JsonArray
import kotlinx.coroutines.flow.StateFlow

data class LiveSettingsData(
    val connectTimeoutIndex: Int = 1,
    val showTime: Boolean = false,
    val showNetSpeed: Boolean = false,
    val channelReverse: Boolean = false,
    val crossGroup: Boolean = false,
    val groupList: JsonArray = JsonArray(),
)

object LiveSettingsStore {

    private val slot = SettingsSlot(load())

    val state: StateFlow<LiveSettingsData> = slot.state

    val current: LiveSettingsData
        get() = slot.current

    fun setConnectTimeoutIndex(value: Int) =
        slot.set(
            persist = { KV.put(KVKeys.LIVE_CONNECT_TIMEOUT, it.connectTimeoutIndex) },
            transform = { it.copy(connectTimeoutIndex = value) },
        )

    fun setShowTime(value: Boolean) =
        slot.set(
            persist = { KV.put(KVKeys.LIVE_SHOW_TIME, it.showTime) },
            transform = { it.copy(showTime = value) },
        )

    fun setShowNetSpeed(value: Boolean) =
        slot.set(
            persist = { KV.put(KVKeys.LIVE_SHOW_NET_SPEED, it.showNetSpeed) },
            transform = { it.copy(showNetSpeed = value) },
        )

    fun setChannelReverse(value: Boolean) =
        slot.set(
            persist = { KV.put(KVKeys.LIVE_CHANNEL_REVERSE, it.channelReverse) },
            transform = { it.copy(channelReverse = value) },
        )

    fun setCrossGroup(value: Boolean) =
        slot.set(
            persist = { KV.put(KVKeys.LIVE_CROSS_GROUP, it.crossGroup) },
            transform = { it.copy(crossGroup = value) },
        )

    fun replaceGroupList(value: JsonArray) =
        slot.set(
            persist = { KV.put(KVKeys.LIVE_GROUP_LIST, it.groupList) },
            transform = { it.copy(groupList = value) },
        )

    internal fun reloadForTest() = slot.reload { load() }

    private fun load(): LiveSettingsData = LiveSettingsData(
        connectTimeoutIndex = KV.get(KVKeys.LIVE_CONNECT_TIMEOUT, 1),
        showTime = KV.get(KVKeys.LIVE_SHOW_TIME, false),
        showNetSpeed = KV.get(KVKeys.LIVE_SHOW_NET_SPEED, false),
        channelReverse = KV.get(KVKeys.LIVE_CHANNEL_REVERSE, false),
        crossGroup = KV.get(KVKeys.LIVE_CROSS_GROUP, false),
        groupList = KV.get(KVKeys.LIVE_GROUP_LIST, JsonArray()),
    )
}
