package com.github.avbox.osc.data.settings

import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.KVKeys
import com.github.avbox.osc.util.LiquidGlassSpec
import com.github.avbox.osc.util.liquidGlassDefaultEnabled
import kotlinx.coroutines.flow.StateFlow

data class GlassSettingsSnapshot(
    val navbarEnabled: Boolean = liquidGlassDefaultEnabled,
    val controlsEnabled: Boolean = liquidGlassDefaultEnabled,
    val blurDp: Float = LiquidGlassSpec.DEFAULT_BLUR_DP,
    val distortionDp: Float = LiquidGlassSpec.DEFAULT_DISTORTION_DP,
    val translucency: Float = LiquidGlassSpec.DEFAULT_TRANSLUCENCY,
    val dispersion: Boolean = LiquidGlassSpec.DEFAULT_DISPERSION,
)

object GlassSettingsStore {

    private val slot = SettingsSlot(load())

    val state: StateFlow<GlassSettingsSnapshot> = slot.state

    val current: GlassSettingsSnapshot
        get() = slot.current

    fun setNavbarEnabled(value: Boolean) =
        slot.set(
            persist = { KV.put(KVKeys.LIQUID_GLASS_NAVBAR, it.navbarEnabled) },
            transform = { it.copy(navbarEnabled = value) },
        )

    fun setControlsEnabled(value: Boolean) =
        slot.set(
            persist = { KV.put(KVKeys.LIQUID_GLASS_CONTROLS, it.controlsEnabled) },
            transform = { it.copy(controlsEnabled = value) },
        )

    fun setBlurDp(value: Float) =
        slot.set(
            persist = { KV.put(KVKeys.LIQUID_GLASS_BLUR, it.blurDp) },
            transform = { it.copy(blurDp = clampBlur(value)) },
        )

    fun setDistortionDp(value: Float) =
        slot.set(
            persist = { KV.put(KVKeys.LIQUID_GLASS_DISTORTION, it.distortionDp) },
            transform = { it.copy(distortionDp = clampDistortion(value)) },
        )

    fun setTranslucency(value: Float) =
        slot.set(
            persist = { KV.put(KVKeys.LIQUID_GLASS_TRANSLUCENCY, it.translucency) },
            transform = { it.copy(translucency = clampTranslucency(value)) },
        )

    fun setDispersion(value: Boolean) =
        slot.set(
            persist = { KV.put(KVKeys.LIQUID_GLASS_DISPERSION, it.dispersion) },
            transform = { it.copy(dispersion = value) },
        )

    fun restoreDefaults() =
        slot.set(
            persist = {
                KV.put(KVKeys.LIQUID_GLASS_BLUR, it.blurDp)
                KV.put(KVKeys.LIQUID_GLASS_DISTORTION, it.distortionDp)
                KV.put(KVKeys.LIQUID_GLASS_TRANSLUCENCY, it.translucency)
                KV.put(KVKeys.LIQUID_GLASS_DISPERSION, it.dispersion)
            },
            transform = {
                it.copy(
                    blurDp = LiquidGlassSpec.DEFAULT_BLUR_DP,
                    distortionDp = LiquidGlassSpec.DEFAULT_DISTORTION_DP,
                    translucency = LiquidGlassSpec.DEFAULT_TRANSLUCENCY,
                    dispersion = LiquidGlassSpec.DEFAULT_DISPERSION,
                )
            },
        )

    internal fun reloadForTest() = slot.reload { load() }

    private fun load(): GlassSettingsSnapshot = GlassSettingsSnapshot(
        navbarEnabled = KV.get(KVKeys.LIQUID_GLASS_NAVBAR, liquidGlassDefaultEnabled),
        controlsEnabled = KV.get(KVKeys.LIQUID_GLASS_CONTROLS, liquidGlassDefaultEnabled),
        blurDp = clampBlur(KV.get(KVKeys.LIQUID_GLASS_BLUR, LiquidGlassSpec.DEFAULT_BLUR_DP)),
        distortionDp = clampDistortion(KV.get(KVKeys.LIQUID_GLASS_DISTORTION, LiquidGlassSpec.DEFAULT_DISTORTION_DP)),
        translucency = clampTranslucency(KV.get(KVKeys.LIQUID_GLASS_TRANSLUCENCY, LiquidGlassSpec.DEFAULT_TRANSLUCENCY)),
        dispersion = KV.get(KVKeys.LIQUID_GLASS_DISPERSION, LiquidGlassSpec.DEFAULT_DISPERSION),
    )

    private fun clampBlur(value: Float): Float = value.coerceIn(
        LiquidGlassSpec.BLUR_RANGE.start,
        LiquidGlassSpec.BLUR_RANGE.endInclusive,
    )

    private fun clampDistortion(value: Float): Float = value.coerceIn(
        LiquidGlassSpec.DISTORTION_RANGE.start,
        LiquidGlassSpec.DISTORTION_RANGE.endInclusive,
    )

    private fun clampTranslucency(value: Float): Float = value.coerceIn(
        LiquidGlassSpec.TRANSLUCENCY_RANGE.start,
        LiquidGlassSpec.TRANSLUCENCY_RANGE.endInclusive,
    )
}
