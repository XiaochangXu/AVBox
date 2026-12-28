package com.github.avbox.osc.data.settings

import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.KVKeys
import kotlinx.coroutines.flow.StateFlow

data class DanmuSettingsSnapshot(
    val open: Boolean = true,
    val maxLine: Int = 6,
    val speed: Float = 1.5f,
    val alpha: Float = 1.0f,
    val sizeScale: Float = 0.8f,
    val randomColor: Boolean = false,
    val api: String = "",
    val useDefaultApi: Boolean = false,
)

object DanmuSettingsStore {

    private val slot = SettingsSlot(load())

    val state: StateFlow<DanmuSettingsSnapshot> = slot.state

    val current: DanmuSettingsSnapshot
        get() = slot.current

    fun setOpen(value: Boolean) =
        slot.set(
            persist = { KV.put(KVKeys.DANMU_OPEN, it.open) },
            transform = { it.copy(open = value) },
        )

    fun setMaxLine(value: Int) =
        slot.set(
            persist = { KV.put(KVKeys.DANMU_MAX_LINE, it.maxLine) },
            transform = { it.copy(maxLine = value.coerceIn(MAX_LINE_MIN, MAX_LINE_MAX)) },
        )

    fun setSpeed(value: Float) =
        slot.set(
            persist = { KV.put(KVKeys.DANMU_SPEED, it.speed) },
            transform = { it.copy(speed = value) },
        )

    fun setAlpha(value: Float) =
        slot.set(
            persist = { KV.put(KVKeys.DANMU_ALPHA, it.alpha) },
            transform = { it.copy(alpha = value.coerceIn(ALPHA_MIN, ALPHA_MAX)) },
        )

    fun setSizeScale(value: Float) =
        slot.set(
            persist = { KV.put(KVKeys.DANMU_SIZE_SCALE, it.sizeScale) },
            transform = { it.copy(sizeScale = value.coerceIn(SIZE_SCALE_MIN, SIZE_SCALE_MAX)) },
        )

    fun setRandomColor(value: Boolean) =
        slot.set(
            persist = { KV.put(KVKeys.DANMU_RANDOM_COLOR, it.randomColor) },
            transform = { it.copy(randomColor = value) },
        )

    fun setApi(value: String) =
        slot.set(
            persist = {
                KV.put(KVKeys.DANMU_API, it.api)
                KV.delete(KVKeys.DANMU_API_USE_DEFAULT)
            },
            transform = { it.copy(api = value, useDefaultApi = false) },
        )

    fun reset() =
        slot.set(
            persist = {
                KV.delete(KVKeys.DANMU_SPEED)
                KV.delete(KVKeys.DANMU_SIZE_SCALE)
                KV.delete(KVKeys.DANMU_MAX_LINE)
                KV.delete(KVKeys.DANMU_ALPHA)
                KV.delete(KVKeys.DANMU_RANDOM_COLOR)
            },
            transform = {
                it.copy(
                    maxLine = DEFAULT_MAX_LINE,
                    speed = DEFAULT_SPEED,
                    alpha = DEFAULT_ALPHA,
                    sizeScale = DEFAULT_SIZE_SCALE,
                    randomColor = false,
                )
            },
        )

    internal fun reloadForTest() = slot.reload { load() }

    private fun load(): DanmuSettingsSnapshot = DanmuSettingsSnapshot(
        open = KV.get(KVKeys.DANMU_OPEN, true),
        maxLine = KV.get(KVKeys.DANMU_MAX_LINE, DEFAULT_MAX_LINE).coerceIn(MAX_LINE_MIN, MAX_LINE_MAX),
        speed = KV.get(KVKeys.DANMU_SPEED, DEFAULT_SPEED),
        alpha = KV.get(KVKeys.DANMU_ALPHA, DEFAULT_ALPHA).coerceIn(ALPHA_MIN, ALPHA_MAX),
        sizeScale = KV.get(KVKeys.DANMU_SIZE_SCALE, DEFAULT_SIZE_SCALE).coerceIn(SIZE_SCALE_MIN, SIZE_SCALE_MAX),
        randomColor = KV.get(KVKeys.DANMU_RANDOM_COLOR, false),
        api = KV.get(KVKeys.DANMU_API, ""),
        useDefaultApi = KV.get(KVKeys.DANMU_API_USE_DEFAULT, false),
    )
}

private const val DEFAULT_MAX_LINE = 6
private const val DEFAULT_SPEED = 1.5f
private const val DEFAULT_ALPHA = 1.0f
private const val DEFAULT_SIZE_SCALE = 0.8f
private const val MAX_LINE_MIN = 1
private const val MAX_LINE_MAX = 15
private const val ALPHA_MIN = 0.1f
private const val ALPHA_MAX = 1.0f
private const val SIZE_SCALE_MIN = 0.6f
private const val SIZE_SCALE_MAX = 2.0f
