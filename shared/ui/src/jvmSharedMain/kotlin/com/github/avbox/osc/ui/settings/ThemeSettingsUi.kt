package com.github.avbox.osc.ui.settings

import com.materialkolor.PaletteStyle
import com.materialkolor.dynamiccolor.ColorSpec

data class ThemeSettingsActions(
    val setSource: (Int) -> Unit = {},
    val setMode: (Int) -> Unit = {},
    val setSeed: (Int) -> Unit = {},
    val setStyle: (PaletteStyle) -> Unit = {},
    val setSpec: (ColorSpec.SpecVersion) -> Unit = {},
    val setMonet: (Boolean) -> Unit = {},
)
