package com.github.avbox.osc.data.settings

import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.KVKeys
import kotlinx.coroutines.flow.StateFlow

data class MusicSettingsSnapshot(
    val playMode: String = "",
)

object MusicSettingsStore {

    private val slot = SettingsSlot(load())

    val state: StateFlow<MusicSettingsSnapshot> = slot.state

    val current: MusicSettingsSnapshot
        get() = slot.current

    fun setPlayMode(value: String) =
        slot.set(
            persist = { KV.put(KVKeys.MUSIC_PLAY_MODE, it.playMode) },
            transform = { it.copy(playMode = value) },
        )

    internal fun reloadForTest() = slot.reload { load() }

    private fun load(): MusicSettingsSnapshot = MusicSettingsSnapshot(
        playMode = KV.get(KVKeys.MUSIC_PLAY_MODE, ""),
    )
}
