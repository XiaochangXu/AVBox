package com.github.avbox.osc.data.settings

import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.KVKeys
import kotlinx.coroutines.flow.StateFlow

data class SubtitleSettingsSnapshot(
    val textStyle: Int = 0,
    val textSize: Int? = null,
    val timeDelay: Int = 0,
    val exoScale: Int = 100,
    val exoPosition: Float = 0f,
) {

    fun textSizeOr(autoSize: Int): Int = textSize ?: autoSize
}

object SubtitleSettingsStore {

    private val slot = SettingsSlot(load())

    val state: StateFlow<SubtitleSettingsSnapshot> = slot.state

    val current: SubtitleSettingsSnapshot
        get() = slot.current

    fun setTextStyle(value: Int) =
        slot.set(
            persist = { KV.put(KVKeys.SUBTITLE_TEXT_STYLE, it.textStyle) },
            transform = { it.copy(textStyle = value) },
        )

    fun setTextSize(value: Int) =
        slot.set(
            persist = { KV.put(KVKeys.SUBTITLE_TEXT_SIZE, it.textSize) },
            transform = { it.copy(textSize = value) },
        )

    fun setTimeDelay(value: Int) =
        slot.set(
            persist = { KV.put(KVKeys.SUBTITLE_TIME_DELAY, it.timeDelay) },
            transform = { it.copy(timeDelay = value) },
        )

    fun setExoScale(value: Int) =
        slot.set(
            persist = { KV.put(KVKeys.SUBTITLE_EXO_SCALE, it.exoScale) },
            transform = { it.copy(exoScale = value) },
        )

    fun setExoPosition(value: Float) =
        slot.set(
            persist = { KV.put(KVKeys.SUBTITLE_EXO_POSITION, it.exoPosition) },
            transform = { it.copy(exoPosition = value) },
        )

    fun reset() =
        slot.set(
            persist = {
                KV.delete(KVKeys.SUBTITLE_TEXT_SIZE)
                KV.delete(KVKeys.SUBTITLE_TIME_DELAY)
                KV.delete(KVKeys.SUBTITLE_TEXT_STYLE)
                KV.delete(KVKeys.SUBTITLE_EXO_SCALE)
                KV.delete(KVKeys.SUBTITLE_EXO_POSITION)
            },
            transform = { SubtitleSettingsSnapshot() },
        )

    internal fun reloadForTest() = slot.reload { load() }

    private fun load(): SubtitleSettingsSnapshot = SubtitleSettingsSnapshot(
        textStyle = KV.get(KVKeys.SUBTITLE_TEXT_STYLE, 0),
        textSize = KV.get<Int>(KVKeys.SUBTITLE_TEXT_SIZE),
        timeDelay = KV.get(KVKeys.SUBTITLE_TIME_DELAY, 0),
        exoScale = KV.get(KVKeys.SUBTITLE_EXO_SCALE, 100),
        exoPosition = KV.get(KVKeys.SUBTITLE_EXO_POSITION, 0.0f),
    )
}
