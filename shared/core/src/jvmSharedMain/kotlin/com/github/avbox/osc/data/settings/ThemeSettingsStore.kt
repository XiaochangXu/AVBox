package com.github.avbox.osc.data.settings

import com.github.avbox.osc.util.DefaultThemeSeedArgb
import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.KVKeys
import com.github.avbox.osc.util.ThemeMode
import com.github.avbox.osc.util.ThemeSource
import kotlinx.coroutines.flow.StateFlow

data class ThemeSettingsSnapshot(
    val source: Int = ThemeSource.SYSTEM,
    val mode: Int = ThemeMode.FOLLOW_SYSTEM,
    val seedArgb: Int = DefaultThemeSeedArgb,
    val styleName: String = "",
    val specName: String = "",
    val monet: Boolean = false,
) {

    fun isDark(systemDark: Boolean): Boolean = when (mode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        else -> systemDark
    }
}

object ThemeSettingsStore {

    private val slot = SettingsSlot(load())

    val state: StateFlow<ThemeSettingsSnapshot> = slot.state

    val current: ThemeSettingsSnapshot
        get() = slot.current

    fun setSource(value: Int) =
        slot.set(
            persist = { KV.put(KVKeys.THEME_SOURCE, it.source) },
            transform = { it.copy(source = value) },
        )

    fun setMode(value: Int) =
        slot.set(
            persist = { KV.put(KVKeys.THEME_MODE, it.mode) },
            transform = { it.copy(mode = value) },
        )

    fun setSeed(value: Int) =
        slot.set(
            persist = { KV.put(KVKeys.THEME_SEED, it.seedArgb) },
            transform = { it.copy(seedArgb = value) },
        )

    fun setStyle(value: String) =
        slot.set(
            persist = { KV.put(KVKeys.THEME_PALETTE_STYLE, it.styleName) },
            transform = { it.copy(styleName = value) },
        )

    fun setSpec(value: String) =
        slot.set(
            persist = { KV.put(KVKeys.THEME_SPEC, it.specName) },
            transform = { it.copy(specName = value) },
        )

    fun setMonet(value: Boolean) =
        slot.set(
            persist = { KV.put(KVKeys.THEME_MONET, it.monet) },
            transform = { it.copy(monet = value) },
        )

    internal fun reloadForTest() = slot.reload { load() }

    private fun load(): ThemeSettingsSnapshot = ThemeSettingsSnapshot(
        source = KV.get(KVKeys.THEME_SOURCE, ThemeSource.SYSTEM),
        mode = KV.get(KVKeys.THEME_MODE, ThemeMode.FOLLOW_SYSTEM),
        seedArgb = KV.get(KVKeys.THEME_SEED, DefaultThemeSeedArgb),
        styleName = KV.get(KVKeys.THEME_PALETTE_STYLE, ""),
        specName = KV.get(KVKeys.THEME_SPEC, ""),
        monet = KV.get(KVKeys.THEME_MONET, false),
    )
}
