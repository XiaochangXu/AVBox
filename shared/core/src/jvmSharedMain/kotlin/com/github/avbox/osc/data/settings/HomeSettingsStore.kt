package com.github.avbox.osc.data.settings

import com.github.avbox.osc.util.HomeLayout
import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.KVKeys
import com.github.avbox.osc.util.VALUE_LAYOUT_HORIZONTAL
import com.github.avbox.osc.util.VALUE_LAYOUT_VERTICAL
import com.github.avbox.osc.util.resolveHomeLayoutVertical
import com.github.avbox.shared.core.PlatformEnv
import kotlinx.coroutines.flow.StateFlow

data class HomeSettingsSnapshot(
    val layout: HomeLayout = HomeLayout.Horizontal,
)

object HomeSettingsStore {

    private val slot = SettingsSlot(load())

    val state: StateFlow<HomeSettingsSnapshot> = slot.state

    val current: HomeSettingsSnapshot
        get() = slot.current

    fun setLayout(value: HomeLayout) =
        slot.set(
            persist = {
                KV.put(
                    KVKeys.HOME_LAYOUT,
                    if (it.layout == HomeLayout.Vertical) VALUE_LAYOUT_VERTICAL else VALUE_LAYOUT_HORIZONTAL,
                )
            },
            transform = { it.copy(layout = value) },
        )

    internal fun reloadForTest() = slot.reload { load() }

    private fun load(): HomeSettingsSnapshot = HomeSettingsSnapshot(
        layout = if (resolveHomeLayoutVertical(KV.get(KVKeys.HOME_LAYOUT, ""), currentSmallestWidthDp())) {
            HomeLayout.Vertical
        } else {
            HomeLayout.Horizontal
        },
    )

    private fun currentSmallestWidthDp(): Int =
        if (PlatformEnv.isInstalled()) PlatformEnv.current().smallestWidthDp else 0
}
