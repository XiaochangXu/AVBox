package com.github.avbox.desktop

import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.KVKeys

internal enum class DesktopVideoScale(
    val stored: String,
    val aspect: String,
    val panscan: String,
    val keepAspect: Boolean,
    val unscaled: String = "no",
) {
    Default("Default", "-1", "0", true),
    Ratio16x9("Ratio16x9", "16:9", "0", true),
    Ratio4x3("Ratio4x3", "4:3", "0", true),
    Fill("Fill", "-1", "0", false),
    Original("Original", "-1", "0", true, "downscale-big"),
    Crop("Crop", "-1", "1", true),
    ;

    companion object {

        fun parse(stored: String?): DesktopVideoScale? = entries.firstOrNull { it.stored == stored }

        fun current(): DesktopVideoScale {
            val stored = runCatching { KV.get(KVKeys.DESKTOP_VIDEO_SCALE, Default.stored) }
                .getOrDefault(Default.stored)
            return parse(stored) ?: Default
        }
    }
}
