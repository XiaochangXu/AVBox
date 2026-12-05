package com.github.avbox.desktop

import com.github.avbox.osc.data.settings.SubtitleSettingsStore
import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.KVKeys

internal object DesktopSubtitleSettings {

    const val SIZE_MIN = 20
    const val SIZE_MAX = 120
    const val SIZE_STEP = 5
    const val SIZE_DEFAULT = 55

    const val POS_MIN = 0
    const val POS_MAX = 100
    const val POS_STEP = 5
    const val POS_DEFAULT = 100

    const val DELAY_STEP_MS = 500

    const val STYLE_DEFAULT = 0
    const val STYLE_PINK = 1

    private const val COLOR_WHITE = "#FFFFFF"
    private const val COLOR_PINK = "#FFB6C1"
    private const val COLOR_BORDER = "#000000"
    private const val BORDER_SIZE = "3"
    private const val SHADOW_OFFSET = "0"

    fun size(): Int =
        runCatching { KV.get(KVKeys.DESKTOP_SUBTITLE_SIZE, SIZE_DEFAULT) }
            .getOrDefault(SIZE_DEFAULT)
            .coerceIn(SIZE_MIN, SIZE_MAX)

    fun setSize(value: Int) {
        KV.put(KVKeys.DESKTOP_SUBTITLE_SIZE, value.coerceIn(SIZE_MIN, SIZE_MAX))
    }

    fun pos(): Int =
        runCatching { KV.get(KVKeys.DESKTOP_SUBTITLE_POS, POS_DEFAULT) }
            .getOrDefault(POS_DEFAULT)
            .coerceIn(POS_MIN, POS_MAX)

    fun setPos(value: Int) {
        KV.put(KVKeys.DESKTOP_SUBTITLE_POS, value.coerceIn(POS_MIN, POS_MAX))
    }

    fun delayMs(): Int = SubtitleSettingsStore.current.timeDelay

    fun setDelayMs(value: Int) {
        SubtitleSettingsStore.setTimeDelay(value)
    }

    fun style(): Int = SubtitleSettingsStore.current.textStyle

    fun setStyle(value: Int) {
        SubtitleSettingsStore.setTextStyle(value)
    }

    fun reset() {
        KV.delete(KVKeys.DESKTOP_SUBTITLE_SIZE)
        KV.delete(KVKeys.DESKTOP_SUBTITLE_POS)
        SubtitleSettingsStore.setTimeDelay(0)
        SubtitleSettingsStore.setTextStyle(0)
    }

    fun fontSizeArg(): String = size().toString()

    fun posArg(): String = pos().toString()

    fun delayArg(): String =
        String.format(java.util.Locale.US, "%.3f", delayMs() / 1000.0)

    fun colorArg(): String = if (style() == STYLE_PINK) COLOR_PINK else COLOR_WHITE

    fun borderColorArg(): String = COLOR_BORDER

    fun borderSizeArg(): String = BORDER_SIZE

    fun shadowOffsetArg(): String = SHADOW_OFFSET
}
